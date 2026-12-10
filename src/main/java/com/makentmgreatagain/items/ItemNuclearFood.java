package com.makentmgreatagain.items;

import java.util.List;
import java.util.UUID;

import com.google.common.collect.Multimap;
import com.hbm.blocks.ModBlocks;
import com.hbm.util.ContaminationUtil;
import com.hbm.util.ContaminationUtil.ContaminationType;
import com.hbm.util.ContaminationUtil.HazardType;
import com.makentmgreatagain.ModCreativeTabs;
import com.makentmgreatagain.brew.BrewDrunkHandler;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import net.minecraft.block.Block;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.SharedMonsterAttributes;
import net.minecraft.entity.ai.attributes.AttributeModifier;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.EnumAction;
import net.minecraft.item.EnumRarity;
import net.minecraft.item.ItemFood;
import net.minecraft.item.ItemStack;
import net.minecraft.potion.Potion;
import net.minecraft.potion.PotionEffect;
import net.minecraft.util.AxisAlignedBB;
import net.minecraft.util.ChatComponentTranslation;
import net.minecraft.util.EnumChatFormatting;
import net.minecraft.util.MathHelper;
import net.minecraft.util.StatCollector;
import net.minecraft.util.Vec3;
import net.minecraft.world.World;
import net.minecraft.world.WorldServer;

/**
 * HBM 核材料风味特色食物集合：
 * <ul>
 *   <li>{@link Kind#BALEFIRE_WAFFLE}：野火华夫饼（满饱食 + 5 分钟防火 + 朝前方喷吐真·野火 {@link ModBlocks#balefire}）；</li>
 *   <li>{@link Kind#BALEFIRE_BURGER}：野火汉堡（满血满饱食 + 力量 III + 防火 + 10 秒绿焰粒子环绕，不烧方块）；</li>
 *   <li>{@link Kind#NEUTRONIUM_HARDTACK}：凝聚态中子素压缩饼干（5 秒啃完 + 10 分钟不掉饥饿 + 15 秒无法跳跃且不减速 + 可当重锤敲人）；</li>
 *   <li>{@link Kind#DEMON_CORE_MACARON}：恶魔核心马卡龙（背包无辐射；10% 概率螺丝刀滑手闪蓝光释放 5 格强辐射，90% 概率高额增益）。</li>
 * </ul>
 */
public class ItemNuclearFood extends ItemFood {

	private static final UUID HARDTACK_DAMAGE_UUID =
			UUID.fromString("4c9b8d21-6e3a-4f10-9a77-18b4e3c20512");

	public enum Kind {
		BALEFIRE_WAFFLE("balefire_waffle", 20, 1.2F, 32, EnumRarity.epic, true, 0.0F),
		BALEFIRE_BURGER("balefire_burger", 20, 1.4F, 32, EnumRarity.rare, true, 0.0F),
		NEUTRONIUM_HARDTACK("neutronium_hardtack", 0, 0.0F, 0, EnumRarity.epic, false, 67.0F),
		DEMON_CORE_MACARON("demon_core_macaron", 8, 0.8F, 24, EnumRarity.rare, true, 0.0F);

		public final String id;
		public final int heal;
		public final float saturation;
		public final int eatTicks;
		public final EnumRarity rarity;
		public final boolean alwaysEdible;
		public final float attackDamage;

		Kind(String id, int heal, float saturation, int eatTicks, EnumRarity rarity, boolean alwaysEdible, float attackDamage) {
			this.id = id;
			this.heal = heal;
			this.saturation = saturation;
			this.eatTicks = eatTicks;
			this.rarity = rarity;
			this.alwaysEdible = alwaysEdible;
			this.attackDamage = attackDamage;
		}
	}

	public final Kind kind;

	public ItemNuclearFood(Kind kind) {
		super(kind.heal, kind.saturation, false);
		this.kind = kind;
		setUnlocalizedName(kind.id);
		setTextureName("makentmgreatagain:" + kind.id);
		setCreativeTab(ModCreativeTabs.TAB_FOOD);
		if(kind.alwaysEdible) {
			setAlwaysEdible();
		}
		if(kind.attackDamage > 0.0F) {
			setFull3D();
		}
	}

	@Override
	public int getMaxItemUseDuration(ItemStack stack) {
		return kind.eatTicks;
	}

	@Override
	public EnumAction getItemUseAction(ItemStack stack) {
		if(kind == Kind.NEUTRONIUM_HARDTACK) {
			return EnumAction.none;
		}
		return super.getItemUseAction(stack);
	}

	@Override
	public ItemStack onItemRightClick(ItemStack stack, World world, EntityPlayer player) {
		if(kind == Kind.NEUTRONIUM_HARDTACK) {
			return stack;
		}
		return super.onItemRightClick(stack, world, player);
	}

	@Override
	public EnumRarity getRarity(ItemStack stack) {
		return kind.rarity;
	}

	@Override
	@SuppressWarnings({ "rawtypes", "unchecked" })
	public Multimap getAttributeModifiers(ItemStack stack) {
		Multimap map = super.getAttributeModifiers(stack);
		if(kind.attackDamage > 0.0F) {
			map.put(SharedMonsterAttributes.attackDamage.getAttributeUnlocalizedName(),
					new AttributeModifier(HARDTACK_DAMAGE_UUID, "Neutronium hardtack mass",
							kind.attackDamage - 1.0D, 0));
		}
		return map;
	}

	@Override
	public boolean hitEntity(ItemStack stack, EntityLivingBase target, EntityLivingBase attacker) {
		if(kind == Kind.NEUTRONIUM_HARDTACK && target != null && attacker != null) {
			double dx = target.posX - attacker.posX;
			double dz = target.posZ - attacker.posZ;
			double len = Math.sqrt(dx * dx + dz * dz);
			if(len > 1e-4D) {
				target.motionX += (dx / len) * 1.15D;
				target.motionZ += (dz / len) * 1.15D;
				target.motionY += 0.35D;
				target.velocityChanged = true;
			}
			if(!target.worldObj.isRemote) {
				// 震慑效果：强力减速 + 虚弱 + 眩晕反胃（5 秒）
				target.addPotionEffect(new PotionEffect(Potion.moveSlowdown.id, 20 * 5, 10));
				target.addPotionEffect(new PotionEffect(Potion.weakness.id, 20 * 5, 10));
				target.addPotionEffect(new PotionEffect(Potion.confusion.id, 20 * 5, 0));
			}
			target.worldObj.playSoundAtEntity(target, "random.anvil_land", 0.5F, 0.7F);
		}
		return super.hitEntity(stack, target, attacker);
	}

	@Override
	protected void onFoodEaten(ItemStack stack, World world, EntityPlayer player) {
		super.onFoodEaten(stack, world, player);
		if(world.isRemote || player == null) return;

		switch(kind) {
		case BALEFIRE_WAFFLE:
			handleBalefireWaffle(world, player);
			break;
		case BALEFIRE_BURGER:
			handleBalefireBurger(world, player);
			break;
		case NEUTRONIUM_HARDTACK:
			handleNeutroniumHardtack(world, player);
			break;
		case DEMON_CORE_MACARON:
			handleDemonCoreMacaron(world, player);
			break;
		}
	}

	/** 野火华夫饼：5 分钟防火，并严格朝 3D 视线方向远距离喷吐绿色 HBM 野火与绿色粒子流。 */
	@SuppressWarnings("unchecked")
	private static void handleBalefireWaffle(World world, EntityPlayer player) {
		player.addPotionEffect(new PotionEffect(Potion.fireResistance.id, 20 * 300, 0));
		world.playSoundAtEntity(player, "mob.ghast.fireball", 0.9F, 0.85F + world.rand.nextFloat() * 0.25F);

		Vec3 look = player.getLookVec();
		double eyeX = player.posX;
		double eyeY = player.posY + player.getEyeHeight() - 0.15D;
		double eyeZ = player.posZ;

		// 构建与 3D 视线正交的右向量与上向量，确保任何俯仰角下锥形喷吐方向都严格跟随视角
		double rightX = -look.zCoord;
		double rightZ = look.xCoord;
		double rLen = Math.sqrt(rightX * rightX + rightZ * rightZ);
		if(rLen > 1e-4D) {
			rightX /= rLen;
			rightZ /= rLen;
		} else {
			rightX = 1.0D;
			rightZ = 0.0D;
		}

		// 沿 3D 视线前方 2 ~ 11 格锥形扇面生成真正的 HBM 绿色野火
		for(int step = 2; step <= 11; step++) {
			double spread = step * 0.22D;
			for(int lat = -1; lat <= 1; lat++) {
				if(step <= 3 && lat != 0) continue;
				double tx = eyeX + look.xCoord * step + rightX * (lat * spread);
				double ty = eyeY + look.yCoord * step;
				double tz = eyeZ + look.zCoord * step + rightZ * (lat * spread);
				int bx = MathHelper.floor_double(tx);
				int by = MathHelper.floor_double(ty);
				int bz = MathHelper.floor_double(tz);

				// 沿视角落点附近寻找可附着燃烧的空气位（优先视线高度，向下兼顾地面）
				for(int dy = 1; dy >= -3; dy--) {
					int py = by + dy;
					if(py <= 0 || py >= 255) continue;
					if(canPlaceBalefireAt(world, bx, py, bz)) {
						world.setBlock(bx, py, bz, ModBlocks.balefire, 0, 3);
						break;
					}
				}
			}
		}

		// 前方 11.5 格 3D 视锥内活体目标点燃并施加短暂剧毒/绿焰灼烧
		AxisAlignedBB box = AxisAlignedBB.getBoundingBox(
				eyeX - 11.5D, eyeY - 11.5D, eyeZ - 11.5D,
				eyeX + 11.5D, eyeY + 11.5D, eyeZ + 11.5D);
		List<EntityLivingBase> list = world.getEntitiesWithinAABB(EntityLivingBase.class, box);
		for(int i = 0; i < list.size(); i++) {
			EntityLivingBase e = list.get(i);
			if(e == null || e == player) continue;
			double dx = e.posX - eyeX;
			double dy = (e.posY + e.height * 0.5D) - eyeY;
			double dz = e.posZ - eyeZ;
			double dist = Math.sqrt(dx * dx + dy * dy + dz * dz);
			if(dist > 0.2D && dist <= 11.5D) {
				double dot = (dx * look.xCoord + dy * look.yCoord + dz * look.zCoord) / dist;
				if(dot > 0.65D) {
					e.setFire(10);
				}
			}
		}

		// 纯绿色粒子流沿 3D 视线方向射出（移除橙色 flame 粒子）
		if(world instanceof WorldServer) {
			WorldServer ws = (WorldServer) world;
			for(double d = 1.4D; d <= 10.5D; d += 1.3D) {
				double px = eyeX + look.xCoord * d;
				double py = eyeY + look.yCoord * d;
				double pz = eyeZ + look.zCoord * d;
				double jitter = 0.12D + d * 0.08D;
				ws.func_147487_a("happyVillager", px, py, pz, 8, jitter, jitter * 0.6D, jitter, 0.04D);
			}
		}
	}

	private static boolean canPlaceBalefireAt(World world, int x, int y, int z) {
		Block cur = world.getBlock(x, y, z);
		if(cur == null) return false;
		if(!cur.isAir(world, x, y, z) && !cur.isReplaceable(world, x, y, z)) return false;
		if(cur.getMaterial() != null && cur.getMaterial().isLiquid()) return false;
		return ModBlocks.balefire != null && ModBlocks.balefire.canPlaceBlockAt(world, x, y, z);
	}

	/** 野火汉堡：满血 + 力量 III + 防火 + 10 秒绿焰粒子环绕（不烧任何方块）。 */
	private static void handleBalefireBurger(World world, EntityPlayer player) {
		player.heal(player.getMaxHealth());
		player.addPotionEffect(new PotionEffect(Potion.damageBoost.id, 20 * 120, 2));
		player.addPotionEffect(new PotionEffect(Potion.fireResistance.id, 20 * 180, 0));
		BrewDrunkHandler.applyBalefireAura(player, 20 * 10);
		if(world instanceof WorldServer) {
			((WorldServer) world).func_147487_a("happyVillager",
					player.posX, player.posY + 1.0D, player.posZ, 18, 0.55D, 0.7D, 0.55D, 0.04D);
		}
	}

	/** 凝聚态中子素压缩饼干：饱食与饱和拉满 + 10 分钟不掉饥饿 + 15 秒无法跳跃（无减速）。 */
	private static void handleNeutroniumHardtack(World world, EntityPlayer player) {
		player.getFoodStats().addStats(20, 2.0F);
		BrewDrunkHandler.applyNeutroniumHardtackEffects(player, 20 * 15, 20 * 600);
		world.playSoundAtEntity(player, "random.anvil_land", 0.35F, 0.55F);
	}

	/** 恶魔核心马卡龙：10% 概率螺丝刀滑手触发瞬发蓝光强辐射（防护服可挡），90% 概率强力增益。 */
	@SuppressWarnings("unchecked")
	private static void handleDemonCoreMacaron(World world, EntityPlayer player) {
		if(world.rand.nextFloat() < 0.10F) {
			world.playSoundAtEntity(player, "random.anvil_land", 0.7F, 1.45F);
			world.playSoundAtEntity(player, "hbm:weapon.sparkShoot", 0.9F, 1.15F);
			player.addChatMessage(new ChatComponentTranslation("mnga.food.demon_core.slip"));

			AxisAlignedBB box = AxisAlignedBB.getBoundingBox(
					player.posX - 5.0D, player.posY - 5.0D, player.posZ - 5.0D,
					player.posX + 5.0D, player.posY + 5.0D, player.posZ + 5.0D);
			List<EntityLivingBase> targets = world.getEntitiesWithinAABB(EntityLivingBase.class, box);
			for(int i = 0; i < targets.size(); i++) {
				EntityLivingBase e = targets.get(i);
				if(e == null) continue;
				double dist = e.getDistanceToEntity(player);
				if(dist <= 5.0D) {
					float factor = (float) Math.max(0.25D, 1.0D - dist / 6.0D);
					// ContaminationType.CREATIVE 遵循防护服/动力甲屏蔽减免
					ContaminationUtil.contaminate(e, HazardType.RADIATION, ContaminationType.CREATIVE, 600.0F * factor);
					if(e == player) {
						e.addPotionEffect(new PotionEffect(Potion.blindness.id, 40, 0));
					}
				}
			}
			if(world instanceof WorldServer) {
				WorldServer ws = (WorldServer) world;
				ws.func_147487_a("magicCrit", player.posX, player.posY + 1.0D, player.posZ, 45, 1.6D, 1.1D, 1.6D, 0.18D);
				ws.func_147487_a("instantSpell", player.posX, player.posY + 1.0D, player.posZ, 30, 1.4D, 1.0D, 1.4D, 0.12D);
			}
		} else {
			player.addPotionEffect(new PotionEffect(Potion.resistance.id, 20 * 150, 2));
			player.addPotionEffect(new PotionEffect(Potion.damageBoost.id, 20 * 150, 2));
			player.addPotionEffect(new PotionEffect(Potion.regeneration.id, 20 * 20, 1));
		}
	}

	@Override
	@SideOnly(Side.CLIENT)
	@SuppressWarnings({ "rawtypes", "unchecked" })
	public void addInformation(ItemStack stack, EntityPlayer player, List list, boolean adv) {
		String key = "item." + kind.id + ".desc";
		if(StatCollector.canTranslate(key)) {
			list.add(EnumChatFormatting.GRAY + StatCollector.translateToLocal(key));
		}
	}
}
