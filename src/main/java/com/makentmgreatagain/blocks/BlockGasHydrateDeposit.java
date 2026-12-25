package com.makentmgreatagain.blocks;

import java.util.List;
import java.util.Random;
import java.util.concurrent.ConcurrentHashMap;

import com.makentmgreatagain.MakeNTMGreatAgain;
import com.makentmgreatagain.europa.EuropaCleanRoomManager;
import com.makentmgreatagain.europa.EuropaRoomAtmosphere;
import com.makentmgreatagain.europa.EuropaSpaceCompat;
import com.makentmgreatagain.europa.PlanetAtmosphereProfile;
import com.makentmgreatagain.init.ModBlocks;
import com.makentmgreatagain.init.ModItems;

import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import cpw.mods.fml.common.gameevent.TickEvent;
import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import net.minecraft.block.Block;
import net.minecraft.block.material.Material;
import net.minecraft.client.renderer.texture.IIconRegister;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.item.EntityItem;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.projectile.EntityFireball;
import net.minecraft.init.Blocks;
import net.minecraft.init.Items;
import net.minecraft.item.Item;
import net.minecraft.item.ItemFireball;
import net.minecraft.item.ItemFlintAndSteel;
import net.minecraft.item.ItemStack;
import net.minecraft.util.AxisAlignedBB;
import net.minecraft.util.DamageSource;
import net.minecraft.util.IIcon;
import net.minecraft.util.MathHelper;
import net.minecraft.world.EnumSkyBlock;
import net.minecraft.world.IBlockAccess;
import net.minecraft.world.World;
import net.minecraft.world.WorldServer;
import net.minecraftforge.event.world.WorldEvent;

/**
 * 可燃冰矿层 / 枯竭可燃冰矿层（对标 HBM 原版石油矿 {@code ore_oil} / {@code ore_oil_empty}）。
 *
 * <p>活跃矿层不可精准采集，需就地由「地下开采钻」通入蒸汽热融抽采出「水」与「可燃冰混合物」；
 * 采空后转化为枯竭可燃冰矿层，钻机仍可通过枯竭矿层向周围连通脉体继续抽采。</p>
 *
 * <p>隐藏属性（零 TileEntity，纯 4-bit Metadata {@code 1..15} 稀疏状态机）：
 * 活跃矿层遇任意类型明火、岩浆、火焰弹、着火实体/火矢或手持打火石等点燃后进入幽蓝甲烷燃烧态，
 * 持续 4~7 分钟（按 {@code 50 mB/s} 消耗氧气并产出等量二氧化碳，富氧加速、无氧/遇水/封闭窒息熄灭），
 * 缓慢沿矿脉蔓延（可直接引燃相邻矿层，也可隔 1 块枯竭可燃冰矿层引燃后方/斜向矿层；
 * 被枯竭可燃冰矿层包裹时可静默地下阴燃且无可见火焰/光照/网络包开销，一旦挖开暴露即刻显现蓝焰），
 * 彻底燃尽后原地转化为枯竭可燃冰矿层（Eeloo 变体转化为枯竭Eeloo可燃冰矿层）。</p>
 */
public class BlockGasHydrateDeposit extends Block {

	public static int renderId = 0;

	@SideOnly(Side.CLIENT)
	public static IIcon iconBlueFire0;
	@SideOnly(Side.CLIENT)
	public static IIcon iconBlueFire1;
	@SideOnly(Side.CLIENT)
	public static IIcon iconBlueFlameParticle;

	/** 15 档燃烧倒计时：暴露明火每 100 tick（5 秒）心跳一次，全封闭地下阴燃每 200 tick（10 秒）心跳一次，期望总时长均为 ~4~7 分钟。 */
	private static final int MAX_BURN_STAGE = 15;
	private static final int BURN_TICK_INTERVAL = 100;
	private static final int ENCLOSED_BURN_TICK_INTERVAL = 200;
	private static final float BASE_DECAY_CHANCE = 0.21F;
	private static final float ENCLOSED_DECAY_CHANCE = 0.42F;
	/** 单块可燃冰矿层基础耗氧/产 CO2 速率（mB/s）：50 mB/s（40~60 mB/s 中位值）。 */
	private static final float O2_CONSUME_MB_PER_SEC = 50.0F;
	private static final float O2_CONSUME_PER_HEARTBEAT = O2_CONSUME_MB_PER_SEC * (BURN_TICK_INTERVAL / 20.0F);
	/** 每次心跳抽检相邻块并蔓延的概率（隔 1 块枯竭层引燃另乘以导通系数，防止瞬爆）。 */
	private static final float SPREAD_CHANCE = 0.20F;
	private static final float ENCLOSED_SPREAD_CHANCE = 0.36F;
	private static final float SPREAD_THROUGH_DEPLETED_MUL = 0.75F;
	/** 幽蓝甲烷火焰接触伤害：原版火焰（1.0F）的两倍（2.0F = 1 颗心/次）。 */
	private static final float BLUE_FLAME_LIVING_DAMAGE = 2.0F;
	/** 掉落物灼烧伤害：原版 EntityItem 满血 5 点，每 5 tick 结算一次，约 0.25~0.5 秒焚毁。 */
	private static final float BLUE_FLAME_ITEM_DAMAGE = 3.0F;
	/** 按维度记录最近一次检测到暴露燃烧的可燃冰世界刻，用于无暴露燃火维度跳过生物全身扫描。 */
	private static final ConcurrentHashMap<Integer, Long> ACTIVE_BURN_DIM_TICKS = new ConcurrentHashMap<Integer, Long>();
	private static final long ACTIVE_BURN_WINDOW_TICKS = 300L;
	/** 按维度节流密闭舱室 BFS 激活（每维度每 40 tick 最多 1 次，避免大面积矿脉燃烧引发 BFS 风暴）。 */
	private static final ConcurrentHashMap<Integer, Long> LAST_ROOM_ACTIVATE_TICKS = new ConcurrentHashMap<Integer, Long>();
	private static final long ROOM_ACTIVATE_COOLDOWN_TICKS = 40L;

	private static final int[][] FACE_OFFSETS = {
		{ 0,  1,  0 },
		{ 1,  0,  0 },
		{ -1, 0,  0 },
		{ 0,  0,  1 },
		{ 0,  0, -1 },
		{ 0, -1,  0 }
	};

	private final boolean empty;
	private final boolean eeloo;

	public BlockGasHydrateDeposit(boolean empty, boolean eeloo) {
		super(Material.rock);
		this.empty = empty;
		this.eeloo = eeloo;
		this.setStepSound(soundTypeStone);
		this.setHardness(empty ? 2.0F : 3.0F);
		this.setResistance(empty ? 6.0F : 10.0F);
		this.setHarvestLevel("pickaxe", 1);
		if(!empty) {
			this.setTickRandomly(true);
		}
	}

	public boolean isEmptyDeposit() {
		return empty;
	}

	public boolean isEelooVariant() {
		return eeloo;
	}

	@Override
	public int getRenderType() {
		return (!this.empty && renderId != 0) ? renderId : 0;
	}

	@Override
	public int getLightValue(IBlockAccess world, int x, int y, int z) {
		// 仅当至少一面暴露在非不透明空间时发光；全封闭地下阴燃返回 0，彻底消除隐藏块光照重算
		if(!this.empty && world != null && world.getBlockMetadata(x, y, z) > 0
				&& hasExposedAirFace(world, x, y, z)) {
			return 14;
		}
		return 0;
	}

	@Override
	@SideOnly(Side.CLIENT)
	public void registerBlockIcons(IIconRegister reg) {
		super.registerBlockIcons(reg);
		if(!this.empty) {
			iconBlueFire0 = reg.registerIcon(MakeNTMGreatAgain.MODID + ":blue_fire_layer_0");
			iconBlueFire1 = reg.registerIcon(MakeNTMGreatAgain.MODID + ":blue_fire_layer_1");
			iconBlueFlameParticle = reg.registerIcon(MakeNTMGreatAgain.MODID + ":blue_flame_particle");
		}
	}

	@Override
	public boolean canSilkHarvest() {
		// 活跃矿层禁止精准采集搬运刷矿，枯竭岩层允许正常采集
		return empty;
	}

	@Override
	public Item getItemDropped(int meta, Random rand, int fortune) {
		if(empty) {
			if(eeloo && ModBlocks.eeloo_cobblestone != null) {
				return Item.getItemFromBlock(ModBlocks.eeloo_cobblestone);
			}
			return Item.getItemFromBlock(Blocks.cobblestone);
		}
		// 直接用镐子挖掉活跃矿层：掉落可燃雪球
		return ModItems.flammable_snowball;
	}

	@Override
	public int quantityDropped(Random rand) {
		return empty ? 1 : (2 + rand.nextInt(3));
	}

	@Override
	public int quantityDroppedWithBonus(int fortune, Random rand) {
		if(empty || fortune <= 0) return quantityDropped(rand);
		int extra = rand.nextInt(fortune + 2) - 1;
		return quantityDropped(rand) + Math.max(0, extra);
	}

	/* ========================== 隐藏属性：多源点燃与燃烧心跳 ========================== */

	@Override
	public boolean onBlockActivated(World world, int x, int y, int z, EntityPlayer player,
			int side, float hitX, float hitY, float hitZ) {
		if(this.empty || player == null) return false;
		ItemStack held = player.getCurrentEquippedItem();
		if(!isIgnitionItem(held)) return false;

		int meta = world.getBlockMetadata(x, y, z);
		if(meta > 0) {
			// 已在燃烧：吃掉右键事件避免在上方再叠一层原版橙火
			return true;
		}
		if(world.isRemote) {
			return true;
		}

		if(tryIgnite(world, x, y, z, true)) {
			if(!player.capabilities.isCreativeMode) {
				if(held.getItem() == Items.flint_and_steel || held.getItem() instanceof ItemFlintAndSteel) {
					held.damageItem(1, player);
				} else if(held.getItem() == Items.fire_charge || held.getItem() instanceof ItemFireball) {
					held.stackSize--;
					if(held.stackSize <= 0) {
						player.inventory.setInventorySlotContents(player.inventory.currentItem, null);
					}
				}
			}
		} else {
			world.playSoundEffect(x + 0.5D, y + 0.5D, z + 0.5D, "random.click", 0.45F, 0.75F);
		}
		return true;
	}

	@Override
	public void onBlockAdded(World world, int x, int y, int z) {
		if(world.isRemote || this.empty) return;
		if(world.getBlockMetadata(x, y, z) == 0 && hasIgnitingNeighbor(world, x, y, z)) {
			tryIgnite(world, x, y, z, true);
		}
	}

	@Override
	public void onNeighborBlockChange(World world, int x, int y, int z, Block neighbor) {
		if(world.isRemote || this.empty) return;
		int meta = world.getBlockMetadata(x, y, z);
		if(meta <= 0) {
			if(isIgnitingBlock(neighbor) || hasIgnitingNeighbor(world, x, y, z)) {
				tryIgnite(world, x, y, z, true);
			}
		} else {
			int[] openOff = findExposedAirOffset(world, x, y, z);
			if(hasWaterNeighbor(world, x, y, z)) {
				extinguish(world, x, y, z, true, openOff != null);
				return;
			}
			if(openOff == null) {
				if(!hasDepletedHydrateNeighbor(world, x, y, z)) {
					extinguish(world, x, y, z, false, false);
				} else if(world.getSavedLightValue(EnumSkyBlock.Block, x, y, z) > 0) {
					// 从暴露转为全封闭阴燃时刷新掉旧光源
					world.func_147451_t(x, y, z);
				}
				return;
			}
			// 原本地下全封闭阴燃的块一旦被玩家挖开暴露，立刻补发更新包、刷新光照并唤醒蓝焰伤害检测
			markWorldBurning(world);
			if(world.getSavedLightValue(EnumSkyBlock.Block, x, y, z) < 14) {
				world.markBlockForUpdate(x, y, z);
				world.func_147451_t(x, y, z);
			}
			// 若有喷火器/燃烧弹在顶面继续刷原版橙火，清理之以保持纯幽蓝火焰观感
			if(y < 255 && world.getBlock(x, y + 1, z) == Blocks.fire) {
				world.setBlockToAir(x, y + 1, z);
			}
		}
	}

	@Override
	public void onEntityWalking(World world, int x, int y, int z, Entity entity) {
		handleEntityTouch(world, x, y, z, entity);
	}

	@Override
	public void onEntityCollidedWithBlock(World world, int x, int y, int z, Entity entity) {
		handleEntityTouch(world, x, y, z, entity);
	}

	private void handleEntityTouch(World world, int x, int y, int z, Entity entity) {
		if(world.isRemote || this.empty || entity == null) return;
		int meta = world.getBlockMetadata(x, y, z);
		if(meta <= 0) {
			if(entity.isBurning() || entity instanceof EntityFireball) {
				tryIgnite(world, x, y, z, true);
			}
		} else {
			markWorldBurning(world);
			applyBlueFlameDamage(world, entity);
		}
	}

	/** 标记当前维度存在活跃燃烧的可燃冰矿层。 */
	public static void markWorldBurning(World world) {
		if(world == null || world.isRemote || world.provider == null) return;
		ACTIVE_BURN_DIM_TICKS.put(Integer.valueOf(world.provider.dimensionId), Long.valueOf(world.getTotalWorldTime()));
	}

	private static boolean isWorldBurningActive(World world) {
		if(world == null || world.provider == null) return false;
		Long last = ACTIVE_BURN_DIM_TICKS.get(Integer.valueOf(world.provider.dimensionId));
		if(last == null) return false;
		long diff = world.getTotalWorldTime() - last.longValue();
		return diff >= 0L && diff <= ACTIVE_BURN_WINDOW_TICKS;
	}

	/** 对接触幽蓝火焰的生物或掉落物施加伤害（生物为原版火焰 2 倍，掉落物快速烧毁）。 */
	public static void applyBlueFlameDamage(World world, Entity entity) {
		if(world == null || world.isRemote || entity == null || entity.isDead || entity.isImmuneToFire()) return;

		if(entity instanceof EntityItem) {
			EntityItem item = (EntityItem) entity;
			item.setFire(2);
			item.attackEntityFrom(DamageSource.inFire, BLUE_FLAME_ITEM_DAMAGE);
			if(item.isDead) {
				world.playSoundEffect(item.posX, item.posY + 0.1D, item.posZ,
						"random.fizz", 0.35F, 1.5F + world.rand.nextFloat() * 0.4F);
				if(world instanceof WorldServer) {
					((WorldServer) world).func_147487_a("smoke",
							item.posX, item.posY + 0.15D, item.posZ, 4, 0.12D, 0.08D, 0.12D, 0.02D);
				}
			}
			return;
		}

		if(entity instanceof EntityLivingBase) {
			if(entity instanceof EntityPlayer && ((EntityPlayer) entity).capabilities.disableDamage) {
				return;
			}
			entity.setFire(8);
			entity.attackEntityFrom(DamageSource.inFire, BLUE_FLAME_LIVING_DAMAGE);
		}
	}

	private static boolean isBurningDeposit(World world, int x, int y, int z) {
		if(y < 0 || y > 255 || !world.blockExists(x, y, z)) return false;
		Block b = world.getBlock(x, y, z);
		return b instanceof BlockGasHydrateDeposit
				&& !((BlockGasHydrateDeposit) b).isEmptyDeposit()
				&& world.getBlockMetadata(x, y, z) > 0;
	}

	private static boolean isFlameSpaceOpen(World world, int x, int y, int z) {
		if(y < 0 || y > 255 || !world.blockExists(x, y, z)) return false;
		Block b = world.getBlock(x, y, z);
		return b == null || !b.isOpaqueCube();
	}

	private static boolean intersectsBox(AxisAlignedBB bb,
			double minX, double minY, double minZ, double maxX, double maxY, double maxZ) {
		return bb.maxX > minX && bb.minX < maxX
				&& bb.maxY > minY && bb.minY < maxY
				&& bb.maxZ > minZ && bb.minZ < maxZ;
	}

	/** 精确判断实体包围盒是否接触指定燃烧可燃冰块任意裸露面（顶面 / 四侧壁 / 顶棚倒焰）的幽蓝火焰。 */
	private static boolean isAABBInBlockBlueFlame(World world, int bx, int by, int bz, AxisAlignedBB bb) {
		// 顶面主焰（(bx, by + 1, bz) 空气格内，高度与原版/渲染一致）
		if(by < 255 && isFlameSpaceOpen(world, bx, by + 1, bz)
				&& intersectsBox(bb, bx, by + 0.98D, bz, bx + 1.0D, by + 2.05D, bz + 1.0D)) {
			return true;
		}
		// 四侧贴壁蓝焰（仅当对应侧面非不透明实体阻挡时生效）
		if(isFlameSpaceOpen(world, bx - 1, by, bz)
				&& intersectsBox(bb, bx - 0.14D, by, bz, bx + 0.02D, by + 1.08D, bz + 1.0D)) {
			return true;
		}
		if(isFlameSpaceOpen(world, bx + 1, by, bz)
				&& intersectsBox(bb, bx + 0.98D, by, bz, bx + 1.14D, by + 1.08D, bz + 1.0D)) {
			return true;
		}
		if(isFlameSpaceOpen(world, bx, by, bz - 1)
				&& intersectsBox(bb, bx, by, bz - 0.14D, bx + 1.0D, by + 1.08D, bz + 0.02D)) {
			return true;
		}
		if(isFlameSpaceOpen(world, bx, by, bz + 1)
				&& intersectsBox(bb, bx, by, bz + 0.98D, bx + 1.0D, by + 1.08D, bz + 1.14D)) {
			return true;
		}
		// 矿洞顶棚倒挂蓝焰
		if(by > 0 && isFlameSpaceOpen(world, bx, by - 1, bz)
				&& intersectsBox(bb, bx + 0.05D, by - 0.52D, bz + 0.05D, bx + 0.95D, by + 0.02D, bz + 0.95D)) {
			return true;
		}
		return false;
	}

	private static boolean isEntityInAnyBlueFlame(World world, Entity entity) {
		AxisAlignedBB bb = entity.boundingBox;
		if(bb == null) return false;

		int minX = MathHelper.floor_double(bb.minX - 0.14D);
		int maxX = MathHelper.floor_double(bb.maxX + 0.14D);
		int minY = Math.max(0, MathHelper.floor_double(bb.minY - 1.05D));
		int maxY = Math.min(255, MathHelper.floor_double(bb.maxY + 0.52D));
		int minZ = MathHelper.floor_double(bb.minZ - 0.14D);
		int maxZ = MathHelper.floor_double(bb.maxZ + 0.14D);

		for(int bx = minX; bx <= maxX; bx++) {
			for(int bz = minZ; bz <= maxZ; bz++) {
				for(int by = minY; by <= maxY; by++) {
					if(isBurningDeposit(world, bx, by, bz) && isAABBInBlockBlueFlame(world, bx, by, bz, bb)) {
						return true;
					}
				}
			}
		}
		return false;
	}

	/**
	 * 轻量级服务端火焰接触处理器（零 TileEntity）：
	 * <ul>
	 *   <li>弥补 MC 1.7.10 中 {@code EntityItem} 无法触发 {@code onEntityWalking}、以及实体静止站立/贴壁接触蓝焰的问题；</li>
	 *   <li>每 5 tick（0.25 秒）统一结算一次，在无燃烧可燃冰的维度跳过生物全检以保持零性能负担。</li>
	 * </ul>
	 */
	public static class FlameDamageHandler {

		@SubscribeEvent
		public void onWorldLoad(WorldEvent.Load event) {
			if(event == null || event.world == null || event.world.isRemote) return;
			// 世界加载后给 15 秒窗口，确保存档内已燃烧的可燃冰在首次 updateTick 前即可立即灼伤生物与物品
			markWorldBurning(event.world);
		}

		@SubscribeEvent
		public void onWorldUnload(WorldEvent.Unload event) {
			if(event == null || event.world == null || event.world.isRemote || event.world.provider == null) return;
			Integer dimKey = Integer.valueOf(event.world.provider.dimensionId);
			ACTIVE_BURN_DIM_TICKS.remove(dimKey);
			LAST_ROOM_ACTIVATE_TICKS.remove(dimKey);
		}

		@SubscribeEvent
		@SuppressWarnings("rawtypes")
		public void onWorldTick(TickEvent.WorldTickEvent event) {
			if(event == null || event.phase != TickEvent.Phase.END || event.world == null || event.world.isRemote) {
				return;
			}
			World world = event.world;
			if((world.getTotalWorldTime() % 5L) != 0L) {
				return;
			}
			List loaded = world.loadedEntityList;
			if(loaded == null || loaded.isEmpty()) {
				return;
			}

			boolean dimActive = isWorldBurningActive(world);
			int count = loaded.size();
			for(int i = 0; i < count; i++) {
				Object obj = loaded.get(i);
				if(!(obj instanceof Entity)) continue;
				Entity entity = (Entity) obj;
				if(entity.isDead || entity.isImmuneToFire()) continue;

				if(entity instanceof EntityItem) {
					AxisAlignedBB bb = entity.boundingBox;
					if(bb == null) continue;
					// 先做 O(1) 脚下方块快检：即便维度尚未激活也能在落到蓝焰顶面瞬间烧毁并唤醒维度标记
					int ix = MathHelper.floor_double(entity.posX);
					int iy = MathHelper.floor_double(bb.minY - 0.05D);
					int iz = MathHelper.floor_double(entity.posZ);
					if(isBurningDeposit(world, ix, iy, iz) && isAABBInBlockBlueFlame(world, ix, iy, iz, bb)) {
						markWorldBurning(world);
						dimActive = true;
						applyBlueFlameDamage(world, entity);
					} else if(dimActive && isEntityInAnyBlueFlame(world, entity)) {
						applyBlueFlameDamage(world, entity);
					}
				} else if(dimActive && entity instanceof EntityLivingBase) {
					if(entity instanceof EntityPlayer && ((EntityPlayer) entity).capabilities.disableDamage) {
						continue;
					}
					if(isEntityInAnyBlueFlame(world, entity)) {
						applyBlueFlameDamage(world, entity);
					}
				}
			}
		}
	}

	/** 尝试点燃当前活跃可燃冰矿层（需至少一面暴露空气、无水淋、且当前大气氧分压允许燃烧）。 */
	public boolean tryIgnite(World world, int x, int y, int z, boolean playSound) {
		return tryIgnite(world, x, y, z, playSound, false);
	}

	/**
	 * 内部点燃入口：支持脉体蔓延点燃被枯竭可燃冰矿层包围的地下矿块（全封闭时静默阴燃，不发同步包与光照更新）。
	 */
	private boolean tryIgnite(World world, int x, int y, int z, boolean playSound, boolean allowEnclosedByDepleted) {
		if(world == null || world.isRemote || this.empty) return false;
		if(world.getBlockMetadata(x, y, z) > 0) return false;

		int[] openOff = findExposedAirOffset(world, x, y, z);
		boolean exposed = (openOff != null);
		if(!exposed) {
			if(!allowEnclosedByDepleted || !hasDepletedHydrateNeighbor(world, x, y, z)) {
				return false;
			}
		}
		if(hasWaterNeighbor(world, x, y, z) || (exposed && isRainingDirectlyOn(world, x, y, z))) {
			return false;
		}

		if(exposed) {
			int ax = x + openOff[0];
			int ay = y + openOff[1];
			int az = z + openOff[2];
			if(!canBurnInAtmosphere(world, x, y, z, ax, ay, az, true)) {
				return false;
			}
			world.setBlockMetadataWithNotify(x, y, z, MAX_BURN_STAGE, 3);
			markWorldBurning(world);
			if(y < 255 && world.getBlock(x, y + 1, z) == Blocks.fire) {
				world.setBlockToAir(x, y + 1, z);
			}
			world.scheduleBlockUpdate(x, y, z, this, BURN_TICK_INTERVAL);
			if(playSound) {
				world.playSoundEffect(x + 0.5D, y + 0.5D, z + 0.5D, "fire.ignite", 0.9F, 0.95F + world.rand.nextFloat() * 0.2F);
			}
			com.makentmgreatagain.init.ModAchievements.unlockNearby(world, x + 0.5D, y + 0.5D, z + 0.5D, 16.0D,
					com.makentmgreatagain.init.ModAchievements.snow_country);
		} else {
			if(!canSmolderEnclosedInAtmosphere(world, x, y, z)) {
				return false;
			}
			// 全封闭地下阴燃：flag=0 仅写服务端元数据，不发客户端同步包、不触发区块重建与光照重算
			world.setBlockMetadataWithNotify(x, y, z, MAX_BURN_STAGE, 0);
			world.scheduleBlockUpdate(x, y, z, this, ENCLOSED_BURN_TICK_INTERVAL);
		}
		return true;
	}

	@Override
	public void updateTick(World world, int x, int y, int z, Random rand) {
		if(world.isRemote || this.empty) return;
		int meta = world.getBlockMetadata(x, y, z);
		if(meta <= 0) {
			if(hasIgnitingNeighbor(world, x, y, z)) {
				tryIgnite(world, x, y, z, true, false);
			}
			return;
		}

		int[] openOff = findExposedAirOffset(world, x, y, z);
		boolean exposed = (openOff != null);
		if(!exposed && !hasDepletedHydrateNeighbor(world, x, y, z)) {
			extinguish(world, x, y, z, false, false);
			return;
		}
		if(hasWaterNeighbor(world, x, y, z) || (exposed && isRainingDirectlyOn(world, x, y, z))) {
			extinguish(world, x, y, z, exposed, exposed);
			return;
		}

		float o2Mul;
		if(exposed) {
			markWorldBurning(world);
			if(y < 255 && world.getBlock(x, y + 1, z) == Blocks.fire) {
				world.setBlockToAir(x, y + 1, z);
			}
			int ax = x + openOff[0];
			int ay = y + openOff[1];
			int az = z + openOff[2];
			o2Mul = consumeAtmosphereAndGetSpeedMul(world, x, y, z, ax, ay, az);
		} else {
			o2Mul = consumeEnclosedAtmosphereAndGetSpeedMul(world, x, y, z);
		}
		if(o2Mul <= 0.0F) {
			extinguish(world, x, y, z, exposed, exposed);
			return;
		}

		// 缓慢沿矿脉蔓延：直接引燃相邻活跃矿层，或隔最多 1 块枯竭可燃冰矿层引燃后方/斜向矿层
		float spreadChance = exposed ? SPREAD_CHANCE : ENCLOSED_SPREAD_CHANCE;
		if(rand.nextFloat() < spreadChance) {
			trySpreadToNeighbor(world, x, y, z, rand);
		}

		float baseDecay = exposed ? BASE_DECAY_CHANCE : ENCLOSED_DECAY_CHANCE;
		float decayChance = Math.min(0.92F, baseDecay * o2Mul);
		if(rand.nextFloat() < decayChance) {
			if(meta <= 1) {
				Block depleted = resolveBurnoutDepletedBlock();
				// 暴露块用 flag=3 通知客户端并消除光源；全封闭块用 flag=2 仅同步最终方块而不级联邻居
				world.setBlock(x, y, z, depleted, 0, exposed ? 3 : 2);
				if(exposed) {
					int ax = x + openOff[0];
					int ay = y + openOff[1];
					int az = z + openOff[2];
					world.playSoundEffect(x + 0.5D, y + 0.5D, z + 0.5D, "random.fizz", 0.45F, 1.25F + rand.nextFloat() * 0.2F);
					if(world instanceof WorldServer) {
						((WorldServer) world).func_147487_a("largesmoke",
								ax + 0.5D, ay + 0.25D, az + 0.5D, 4, 0.25D, 0.15D, 0.25D, 0.01D);
					}
				}
				return;
			}
			// 降档期间客户端观感（meta > 0）完全不变：flag=0 仅服务端推进，省去 93% 网络包与区块重建
			world.setBlockMetadataWithNotify(x, y, z, meta - 1, 0);
		}

		world.scheduleBlockUpdate(x, y, z, this, exposed ? BURN_TICK_INTERVAL : ENCLOSED_BURN_TICK_INTERVAL);
	}

	/**
	 * 抽检 1 个随机相邻面：
	 * <ul>
	 *   <li>若是未燃活跃可燃冰矿层，直接引燃；</li>
	 *   <li>若是枯竭可燃冰矿层 / 枯竭Eeloo可燃冰矿层，穿过该枯竭层再探 1 步（涵盖直穿 1 格与经枯竭层斜穿），
	 *       最多隔绝 1 块枯竭层引燃另一侧活跃可燃冰矿层。</li>
	 * </ul>
	 */
	private static void trySpreadToNeighbor(World world, int x, int y, int z, Random rand) {
		int dir1 = rand.nextInt(FACE_OFFSETS.length);
		int nx = x + FACE_OFFSETS[dir1][0];
		int ny = y + FACE_OFFSETS[dir1][1];
		int nz = z + FACE_OFFSETS[dir1][2];
		if(ny <= 0 || ny >= 255 || !world.blockExists(nx, ny, nz)) return;

		Block nb = world.getBlock(nx, ny, nz);
		if(!(nb instanceof BlockGasHydrateDeposit)) return;
		BlockGasHydrateDeposit dep = (BlockGasHydrateDeposit) nb;
		if(!dep.isEmptyDeposit()) {
			if(world.getBlockMetadata(nx, ny, nz) == 0) {
				dep.tryIgnite(world, nx, ny, nz, false, true);
			}
			return;
		}

		// 穿过 1 块枯竭可燃冰矿层继续引燃（不跨越第 2 块枯竭层）
		if(rand.nextFloat() >= SPREAD_THROUGH_DEPLETED_MUL) return;
		int start = rand.nextInt(FACE_OFFSETS.length);
		for(int i = 0; i < FACE_OFFSETS.length; i++) {
			int idx = (start + i) % FACE_OFFSETS.length;
			int tx = nx + FACE_OFFSETS[idx][0];
			int ty = ny + FACE_OFFSETS[idx][1];
			int tz = nz + FACE_OFFSETS[idx][2];
			if(tx == x && ty == y && tz == z) continue;
			if(ty <= 0 || ty >= 255 || !world.blockExists(tx, ty, tz)) continue;
			Block tb = world.getBlock(tx, ty, tz);
			if(tb instanceof BlockGasHydrateDeposit && !((BlockGasHydrateDeposit) tb).isEmptyDeposit()
					&& world.getBlockMetadata(tx, ty, tz) == 0) {
				((BlockGasHydrateDeposit) tb).tryIgnite(world, tx, ty, tz, false, true);
				return;
			}
		}
	}

	private Block resolveBurnoutDepletedBlock() {
		if(this.eeloo && ModBlocks.ore_gas_hydrate_eeloo_empty != null) {
			return ModBlocks.ore_gas_hydrate_eeloo_empty;
		}
		if(ModBlocks.ore_gas_hydrate_empty != null) {
			return ModBlocks.ore_gas_hydrate_empty;
		}
		return Blocks.cobblestone;
	}

	private void extinguish(World world, int x, int y, int z, boolean playFizz, boolean syncClient) {
		world.setBlockMetadataWithNotify(x, y, z, 0, syncClient ? 3 : 0);
		if(!syncClient && world.getSavedLightValue(EnumSkyBlock.Block, x, y, z) > 0) {
			world.func_147451_t(x, y, z);
		}
		if(playFizz) {
			world.playSoundEffect(x + 0.5D, y + 0.5D, z + 0.5D, "random.fizz", 0.40F, 1.4F + world.rand.nextFloat() * 0.2F);
			if(world instanceof WorldServer) {
				((WorldServer) world).func_147487_a("smoke",
						x + 0.5D, y + 1.1D, z + 0.5D, 5, 0.25D, 0.1D, 0.25D, 0.02D);
			}
		}
	}

	/** 维度级节流的密闭舱室激活探测，避免大规模燃烧在开放矿洞反复触发 BFS 洪水填充。 */
	private static EuropaRoomAtmosphere tryActivateRoomThrottled(World world, int bx, int by, int bz) {
		if(world == null || world.provider == null) return null;
		Integer dimKey = Integer.valueOf(world.provider.dimensionId);
		long now = world.getTotalWorldTime();
		Long prev = LAST_ROOM_ACTIVATE_TICKS.get(dimKey);
		if(prev != null && now - prev.longValue() < ROOM_ACTIVATE_COOLDOWN_TICKS) {
			return null;
		}
		LAST_ROOM_ACTIVATE_TICKS.put(dimKey, Long.valueOf(now));
		return EuropaCleanRoomManager.tryActivateRoomForMachine(world, bx, by, bz, 2, 160L);
	}

	/**
	 * 点燃瞬间判定氧气环境（并在密闭空间按需激活多组分气池 + 触发室内可燃气闪燃检查）。
	 */
	private static boolean canBurnInAtmosphere(World world, int bx, int by, int bz,
			int ax, int ay, int az, boolean triggerFlashover) {
		if(!EuropaCleanRoomManager.isMultiGasSystemEnabled(world)) {
			return true;
		}
		EuropaRoomAtmosphere room = EuropaCleanRoomManager.getRoomAtmosphereAt(world, ax, ay, az);
		if(room == null) {
			room = tryActivateRoomThrottled(world, bx, by, bz);
		}
		if(room != null) {
			if(triggerFlashover) {
				EuropaCleanRoomManager.tryTriggerImmediateIgnitionAt(world, ax, ay, az);
			}
			return room.isAcidMistCleared()
					&& room.getO2Kpa() >= EuropaRoomAtmosphere.O2_MILD_LOW_KPA
					&& room.getCO2Kpa() < EuropaRoomAtmosphere.CO2_SEVERE_KPA;
		}
		return hasOutdoorBreathableOxygen(world, ax, ay, az);
	}

	/**
	 * 全封闭地下阴燃的氧环境判定（绝不触发 BFS 扫描，仅做 O(1) 气池探测或星球大气判定）。
	 */
	private static boolean canSmolderEnclosedInAtmosphere(World world, int bx, int by, int bz) {
		if(!EuropaCleanRoomManager.isMultiGasSystemEnabled(world)) {
			return true;
		}
		EuropaRoomAtmosphere nearbyRoom = findNearbyActiveRoomThroughDepleted(world, bx, by, bz);
		if(nearbyRoom != null) {
			return nearbyRoom.isAcidMistCleared()
					&& nearbyRoom.getO2Kpa() >= EuropaRoomAtmosphere.O2_MILD_LOW_KPA
					&& nearbyRoom.getCO2Kpa() < EuropaRoomAtmosphere.CO2_SEVERE_KPA;
		}
		return hasOutdoorBreathableOxygen(world, bx, by, bz);
	}

	/**
	 * 每 5 秒燃烧心跳（暴露明火）：校验氧气、按 50 mB/s 耗氧产二氧化碳，并返回当前富氧燃烧加速倍率（<=0 表示缺氧/高 CO2 熄灭）。
	 */
	private static float consumeAtmosphereAndGetSpeedMul(World world, int bx, int by, int bz,
			int ax, int ay, int az) {
		if(!EuropaCleanRoomManager.isMultiGasSystemEnabled(world)) {
			return 1.0F;
		}
		EuropaRoomAtmosphere room = EuropaCleanRoomManager.getRoomAtmosphereAt(world, ax, ay, az);
		if(room == null) {
			room = tryActivateRoomThrottled(world, bx, by, bz);
		}
		if(room != null) {
			if(!room.isAcidMistCleared()
					|| room.getO2Kpa() < EuropaRoomAtmosphere.O2_MILD_LOW_KPA
					|| room.getCO2Kpa() >= EuropaRoomAtmosphere.CO2_SEVERE_KPA) {
				return 0.0F;
			}
			float o2Mul = room.getCombustionO2Multiplier();
			room.consumeOxygenProduceCO2(O2_CONSUME_PER_HEARTBEAT * o2Mul, false);
			return o2Mul;
		}
		return hasOutdoorBreathableOxygen(world, ax, ay, az) ? 1.0F : 0.0F;
	}

	/**
	 * 每 10 秒燃烧心跳（全封闭地下阴燃）：绝不触发 BFS，若紧邻密闭气池（隔 1 块枯竭层）则缓慢耗氧产 CO2，否则按星球大气判氧。
	 */
	private static float consumeEnclosedAtmosphereAndGetSpeedMul(World world, int bx, int by, int bz) {
		if(!EuropaCleanRoomManager.isMultiGasSystemEnabled(world)) {
			return 1.0F;
		}
		EuropaRoomAtmosphere nearbyRoom = findNearbyActiveRoomThroughDepleted(world, bx, by, bz);
		if(nearbyRoom != null) {
			if(!nearbyRoom.isAcidMistCleared()
					|| nearbyRoom.getO2Kpa() < EuropaRoomAtmosphere.O2_MILD_LOW_KPA
					|| nearbyRoom.getCO2Kpa() >= EuropaRoomAtmosphere.CO2_SEVERE_KPA) {
				return 0.0F;
			}
			float o2Mul = nearbyRoom.getCombustionO2Multiplier();
			// 地下阴燃每 10 秒一次，耗氧量与 5 秒暴露块持平（等效 25 mB/s 慢速渗透耗氧）
			nearbyRoom.consumeOxygenProduceCO2(O2_CONSUME_PER_HEARTBEAT * o2Mul, false);
			return o2Mul;
		}
		return hasOutdoorBreathableOxygen(world, bx, by, bz) ? 1.0F : 0.0F;
	}

	/** O(1) 检查相邻枯竭层外侧是否紧邻已激活的密闭气池（支持加压舱内墙壁后方阴燃的拟真耗氧）。 */
	private static EuropaRoomAtmosphere findNearbyActiveRoomThroughDepleted(World world, int bx, int by, int bz) {
		for(int i = 0; i < FACE_OFFSETS.length; i++) {
			int dx = FACE_OFFSETS[i][0];
			int dy = FACE_OFFSETS[i][1];
			int dz = FACE_OFFSETS[i][2];
			int nx = bx + dx;
			int ny = by + dy;
			int nz = bz + dz;
			if(ny < 0 || ny > 255 || !world.blockExists(nx, ny, nz)) continue;
			Block nb = world.getBlock(nx, ny, nz);
			if(nb instanceof BlockGasHydrateDeposit && ((BlockGasHydrateDeposit) nb).isEmptyDeposit()) {
				int ax = nx + dx;
				int ay = ny + dy;
				int az = nz + dz;
				if(ay >= 0 && ay <= 255 && world.blockExists(ax, ay, az)) {
					EuropaRoomAtmosphere room = EuropaCleanRoomManager.getRoomAtmosphereAt(world, ax, ay, az);
					if(room != null) return room;
				}
			}
		}
		return null;
	}

	private static boolean hasOutdoorBreathableOxygen(World world, int ax, int ay, int az) {
		if(EuropaSpaceCompat.isBreathableBySpaceModAt(world, ax, ay, az)) {
			return true;
		}
		PlanetAtmosphereProfile profile = PlanetAtmosphereProfile.forWorld(world);
		if(profile == null || profile.isEuropa || profile.isVacuumWorld) {
			return false;
		}
		float o2Kpa = profile.o2Atm * EuropaRoomAtmosphere.STD_ATM_KPA;
		float co2Kpa = profile.co2Atm * EuropaRoomAtmosphere.STD_ATM_KPA;
		return o2Kpa >= EuropaRoomAtmosphere.O2_MILD_LOW_KPA
				&& co2Kpa < EuropaRoomAtmosphere.CO2_SEVERE_KPA;
	}

	private static boolean isIgnitionItem(ItemStack stack) {
		if(stack == null || stack.getItem() == null) return false;
		Item item = stack.getItem();
		if(item == Items.flint_and_steel || item == Items.fire_charge
				|| item instanceof ItemFlintAndSteel || item instanceof ItemFireball) {
			return true;
		}
		String unloc = item.getUnlocalizedName(stack);
		if(unloc != null) {
			String lower = unloc.toLowerCase();
			if(lower.contains("flint") || lower.contains("lighter") || lower.contains("match")) {
				return true;
			}
		}
		return false;
	}

	private static boolean isIgnitingBlock(Block b) {
		if(b == null || b == Blocks.air) return false;
		if(b == Blocks.fire || b == Blocks.lava || b == Blocks.flowing_lava) return true;
		if(com.hbm.blocks.ModBlocks.balefire != null && b == com.hbm.blocks.ModBlocks.balefire) return true;
		if(com.hbm.blocks.ModBlocks.fire_digamma != null && b == com.hbm.blocks.ModBlocks.fire_digamma) return true;
		Material mat = b.getMaterial();
		return mat == Material.fire || mat == Material.lava;
	}

	private static boolean hasIgnitingNeighbor(World world, int x, int y, int z) {
		for(int i = 0; i < FACE_OFFSETS.length; i++) {
			int nx = x + FACE_OFFSETS[i][0];
			int ny = y + FACE_OFFSETS[i][1];
			int nz = z + FACE_OFFSETS[i][2];
			if(ny < 0 || ny > 255 || !world.blockExists(nx, ny, nz)) continue;
			if(isIgnitingBlock(world.getBlock(nx, ny, nz))) return true;
		}
		return false;
	}

	private static boolean hasWaterNeighbor(World world, int x, int y, int z) {
		for(int i = 0; i < FACE_OFFSETS.length; i++) {
			int nx = x + FACE_OFFSETS[i][0];
			int ny = y + FACE_OFFSETS[i][1];
			int nz = z + FACE_OFFSETS[i][2];
			if(ny < 0 || ny > 255 || !world.blockExists(nx, ny, nz)) continue;
			Block b = world.getBlock(nx, ny, nz);
			if(b != null && b.getMaterial() == Material.water) return true;
		}
		return false;
	}

	private static boolean isRainingDirectlyOn(World world, int x, int y, int z) {
		if(y >= 255 || !world.isRaining()) return false;
		return world.canLightningStrikeAt(x, y + 1, z);
	}

	/** 优先取顶面，再取四侧与底面，返回首个非不透明的空气/可燃接触面偏移；全被实体封死返回 null。 */
	private static int[] findExposedAirOffset(World world, int x, int y, int z) {
		for(int i = 0; i < FACE_OFFSETS.length; i++) {
			int nx = x + FACE_OFFSETS[i][0];
			int ny = y + FACE_OFFSETS[i][1];
			int nz = z + FACE_OFFSETS[i][2];
			if(ny < 0 || ny > 255 || !world.blockExists(nx, ny, nz)) continue;
			Block b = world.getBlock(nx, ny, nz);
			if(b == null || !b.isOpaqueCube()) {
				return FACE_OFFSETS[i];
			}
		}
		return null;
	}

	/** IBlockAccess 通用版暴露面判定（供客户端光照与粒子快速早退）。 */
	private static boolean hasExposedAirFace(IBlockAccess world, int x, int y, int z) {
		for(int i = 0; i < FACE_OFFSETS.length; i++) {
			int nx = x + FACE_OFFSETS[i][0];
			int ny = y + FACE_OFFSETS[i][1];
			int nz = z + FACE_OFFSETS[i][2];
			if(ny < 0 || ny > 255) continue;
			Block b = world.getBlock(nx, ny, nz);
			if(b == null || !b.isOpaqueCube()) {
				return true;
			}
		}
		return false;
	}

	/** 检查六面是否存在至少一块枯竭可燃冰矿层 / 枯竭Eeloo可燃冰矿层（多孔透气维持地下阴燃）。 */
	private static boolean hasDepletedHydrateNeighbor(World world, int x, int y, int z) {
		for(int i = 0; i < FACE_OFFSETS.length; i++) {
			int nx = x + FACE_OFFSETS[i][0];
			int ny = y + FACE_OFFSETS[i][1];
			int nz = z + FACE_OFFSETS[i][2];
			if(ny < 0 || ny > 255 || !world.blockExists(nx, ny, nz)) continue;
			Block b = world.getBlock(nx, ny, nz);
			if(b instanceof BlockGasHydrateDeposit && ((BlockGasHydrateDeposit) b).isEmptyDeposit()) {
				return true;
			}
		}
		return false;
	}

	/* ========================== 客户端原版同款火效（蓝色火焰 + 烟雾 + 噼啪音效） ========================== */

	@Override
	@SideOnly(Side.CLIENT)
	public void randomDisplayTick(World world, int x, int y, int z, Random rand) {
		if(this.empty || world.getBlockMetadata(x, y, z) <= 0) return;
		if(!hasExposedAirFace(world, x, y, z)) return;

		if(rand.nextInt(24) == 0) {
			world.playSound((double) ((float) x + 0.5F), (double) ((float) y + 0.5F), (double) ((float) z + 0.5F),
					"fire.fire", 1.0F + rand.nextFloat(), rand.nextFloat() * 0.7F + 0.3F, false);
		}

		boolean topOpen = (y < 255 && !world.getBlock(x, y + 1, z).isOpaqueCube());
		if(topOpen) {
			// 与原版 BlockFire 同款烟雾密度 + 幽蓝火苗粒子
			for(int i = 0; i < 2; i++) {
				double sx = (double) x + rand.nextDouble();
				double sy = (double) (y + 1) + rand.nextDouble() * 0.5D + 0.45D;
				double sz = (double) z + rand.nextDouble();
				world.spawnParticle("largesmoke", sx, sy, sz, 0.0D, 0.0D, 0.0D);
			}
			for(int i = 0; i < 2; i++) {
				double fx = (double) x + 0.12D + rand.nextDouble() * 0.76D;
				double fy = (double) (y + 1) + 0.08D + rand.nextDouble() * 0.45D;
				double fz = (double) z + 0.12D + rand.nextDouble() * 0.76D;
				MakeNTMGreatAgain.proxy.spawnBlueFlame(world, fx, fy, fz, 0.0D, 0.025D + rand.nextDouble() * 0.02D, 0.0D);
			}
		} else {
			// 墙壁/顶棚裸露时从对应开放面冒出蓝火与黑烟
			for(int i = 1; i < FACE_OFFSETS.length; i++) {
				int nx = x + FACE_OFFSETS[i][0];
				int ny = y + FACE_OFFSETS[i][1];
				int nz = z + FACE_OFFSETS[i][2];
				if(ny < 0 || ny > 255 || world.getBlock(nx, ny, nz).isOpaqueCube()) continue;
				if(rand.nextInt(2) == 0) {
					double px = x + 0.5D + FACE_OFFSETS[i][0] * 0.58D + (FACE_OFFSETS[i][0] == 0 ? (rand.nextDouble() - 0.5D) * 0.7D : 0.0D);
					double py = y + 0.5D + FACE_OFFSETS[i][1] * 0.58D + (FACE_OFFSETS[i][1] == 0 ? (rand.nextDouble() - 0.5D) * 0.7D : 0.0D);
					double pz = z + 0.5D + FACE_OFFSETS[i][2] * 0.58D + (FACE_OFFSETS[i][2] == 0 ? (rand.nextDouble() - 0.5D) * 0.7D : 0.0D);
					world.spawnParticle("smoke", px, py, pz, 0.0D, 0.03D, 0.0D);
					MakeNTMGreatAgain.proxy.spawnBlueFlame(world, px, py, pz, 0.0D, 0.02D, 0.0D);
				}
			}
		}
	}
}
