package com.makentmgreatagain.tileentity;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

import com.hbm.blocks.BlockDummyable;
import com.hbm.blocks.generic.BlockOre;
import com.hbm.interfaces.IControlReceiver;
import com.hbm.inventory.UpgradeManagerNT;
import com.hbm.inventory.fluid.FluidType;
import com.hbm.inventory.fluid.Fluids;
import com.hbm.inventory.fluid.tank.FluidTank;
import com.hbm.inventory.recipes.ShredderRecipes;
import com.hbm.items.ModItems;
import com.hbm.items.machine.ItemFELCrystal;
import com.hbm.items.machine.ItemMachineUpgrade;
import com.hbm.items.machine.ItemMachineUpgrade.UpgradeType;
import com.hbm.lib.Library;
import com.hbm.tileentity.IUpgradeInfoProvider;
import com.hbm.tileentity.TileEntityMachineBase;
import com.hbm.tileentity.TilePort.PortDef;
import com.hbm.tileentity.machine.storage.TileEntityCrateBase;
import com.hbm.util.ContaminationUtil;
import com.hbm.util.ContaminationUtil.ContaminationType;
import com.hbm.util.ContaminationUtil.HazardType;
import com.hbm.util.InventoryUtil;
import com.makentmgreatagain.blocks.BlockPhasedArrayLaserMiner;
import com.makentmgreatagain.blocks.BlockSinteredStone;
import com.makentmgreatagain.init.ModBlocks;
import com.makentmgreatagain.init.ModFluids;
import com.makentmgreatagain.items.ItemParallelUpgrade;

import api.hbm.energymk2.IEnergyReceiverMK2;
import api.hbm.fluidmk2.IFluidStandardTransceiverMK2;
import api.hbm.redstoneoverradio.IRORValueProvider;
import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import io.netty.buffer.ByteBuf;
import net.minecraft.block.Block;
import net.minecraft.block.BlockLog;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.init.Blocks;
import net.minecraft.inventory.IInventory;
import net.minecraft.item.Item;
import net.minecraft.item.ItemBlock;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;
import net.minecraft.potion.Potion;
import net.minecraft.potion.PotionEffect;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.tileentity.TileEntityChest;
import net.minecraft.tileentity.TileEntityHopper;
import net.minecraft.util.AxisAlignedBB;
import net.minecraft.util.EnumChatFormatting;
import net.minecraft.util.Vec3;
import net.minecraft.world.World;
import net.minecraftforge.common.util.ForgeDirection;
import net.minecraftforge.oredict.OreDictionary;

/**
 * 相控阵激光采矿机核心方块实体（7×4×7 多方块，5 个外沿端口）。
 *
 * <p>核心机制：</p>
 * <ul>
 *   <li>槽位布局（25 格）：{@code 0}=电池，{@code 1}=激光晶体，{@code 2..3}=机器升级，{@code 4..24}=21 格输出缓存；</li>
 *   <li>4 条流体槽：{@code 0}=冷却水输入，{@code 1}=低压蒸汽输出，{@code 2..3}=双路动态采掘副产流体输出；</li>
 *   <li>5 枚原版大型采矿钻机风格开关：挖掘、粉碎、填充（烧结石井壁）、连锁挖矿、精准采集；</li>
 *   <li>纯 5 槽白名单（禁用黑名单，全空拒启），支持精确方块与矿辞（*）两种匹配规则；</li>
 *   <li>六档 HBM 激光晶体（含航天版 {@code 铁-砷-野火晶体 / X射线}，按波长名零硬依赖兼容）；</li>
 *   <li>两阶段开采：竖井下钻 + 井壁烧结石护壁 → 同心圆逐圈、顺时针点对点并发激光精准采掘（仅扫已加载区块，零实体掉落）。</li>
 * </ul>
 */
public class TileEntityPhasedArrayLaserMiner extends TileEntityMachineBase
		implements IEnergyReceiverMK2, IFluidStandardTransceiverMK2, IControlReceiver, IUpgradeInfoProvider, IRORValueProvider {

	public static final int SLOT_BATTERY = 0;
	public static final int SLOT_CRYSTAL = 1;
	public static final int SLOT_UPGRADE_0 = 2;
	public static final int SLOT_UPGRADE_1 = 3;
	public static final int SLOT_UPGRADE_2 = 4;
	public static final int SLOT_OUT_START = 5;
	public static final int SLOT_OUT_END = 25;
	public static final int TOTAL_SLOTS = 26;
	private static final int SLOT_SCHEMA_VER = 2;

	public static final int MAX_WHITELIST = 5;
	public static final int MAX_BEAMS = 4;
	public static final long MAX_POWER = 500_000_000L;

	// 运行状态码
	public static final byte STATUS_IDLE = 0;
	public static final byte STATUS_DRILLING_SHAFT = 1;
	public static final byte STATUS_MINING_LAYER = 2;
	public static final byte STATUS_DONE = 3;
	public static final byte STATUS_NO_CRYSTAL = 4;
	public static final byte STATUS_NO_FILTER = 5;
	public static final byte STATUS_NO_POWER = 6;
	public static final byte STATUS_NO_COOLANT = 7;
	public static final byte STATUS_OUTPUT_FULL = 8;

	// ==================== 六档激光晶体规格（支持原版 5 档 + 航天版 XRAY） ====================
	public static final class LaserTier {
		public final int index;
		public final String waveKey;
		public final int maxRadius;
		public final int baseInterval;
		public final int baseConcurrent;
		public final long basePowerPerTick;
		public final int baseWaterPerTick;
		public final float rotorDegPerTick;
		public final int primaryColor;
		public final int coreColor;
		public final boolean rainbow;
		public final boolean spiral;
		public final boolean chaotic;

		LaserTier(int index, String waveKey, int maxRadius, int baseInterval, int baseConcurrent,
				long basePowerPerTick, int baseWaterPerTick, float rotorDegPerTick,
				int primaryColor, int coreColor, boolean rainbow, boolean spiral, boolean chaotic) {
			this.index = index;
			this.waveKey = waveKey;
			this.maxRadius = maxRadius;
			this.baseInterval = baseInterval;
			this.baseConcurrent = baseConcurrent;
			this.basePowerPerTick = basePowerPerTick;
			this.baseWaterPerTick = baseWaterPerTick;
			this.rotorDegPerTick = rotorDegPerTick;
			this.primaryColor = primaryColor;
			this.coreColor = coreColor;
			this.rainbow = rainbow;
			this.spiral = spiral;
			this.chaotic = chaotic;
		}
	}

	public static final LaserTier TIER_NONE = new LaserTier(0, "NULL", 0, 20, 0, 0L, 0, 0F, 0x555555, 0x888888, false, false, false);
	public static final LaserTier TIER_IR = new LaserTier(1, "IR", 16, 10, 1, 25_000L, 50, 6.75F, 0xCC2222, 0xFFCCCC, false, false, false);
	public static final LaserTier TIER_VISIBLE = new LaserTier(2, "VISIBLE", 28, 5, 1, 80_000L, 120, 8.80F, 0x28E870, 0xE8FFF0, true, false, false);
	public static final LaserTier TIER_UV = new LaserTier(3, "UV", 40, 4, 1, 300_000L, 300, 11.50F, 0x00D8FF, 0xE0F8FF, false, true, false);
	public static final LaserTier TIER_XRAY = new LaserTier(4, "XRAY", 52, 3, 1, 500_000L, 500, 14.80F, 0xF8E6A7, 0xFFFDF0, false, true, false);
	public static final LaserTier TIER_GAMMA = new LaserTier(5, "GAMMA", 64, 3, 1, 1_000_000L, 800, 18.90F, 0xDF20FF, 0xFCE0FF, false, true, false);
	public static final LaserTier TIER_DRX = new LaserTier(6, "DRX", 80, 2, 1, 10_000_000L, 1_500, 24.30F, 0xFF0808, 0xFFD0D0, false, true, true);

	private static final LaserTier[] ALL_TIERS = new LaserTier[] {
		TIER_NONE, TIER_IR, TIER_VISIBLE, TIER_UV, TIER_XRAY, TIER_GAMMA, TIER_DRX
	};

	public static LaserTier tierByIndex(int idx) {
		if(idx < 0 || idx >= ALL_TIERS.length) return TIER_NONE;
		return ALL_TIERS[idx];
	}

	public static LaserTier resolveTier(ItemStack stack) {
		if(stack == null || stack.getItem() == null) return TIER_NONE;
		if(!(stack.getItem() instanceof ItemFELCrystal)) return TIER_NONE;
		ItemFELCrystal crystal = (ItemFELCrystal) stack.getItem();
		if(crystal.wavelength == null) return TIER_NONE;
		String name = crystal.wavelength.name();
		if("IR".equals(name)) return TIER_IR;
		if("VISIBLE".equals(name)) return TIER_VISIBLE;
		if("UV".equals(name)) return TIER_UV;
		if("XRAY".equals(name)) return TIER_XRAY;
		if("GAMMA".equals(name)) return TIER_GAMMA;
		if("DRX".equals(name)) return TIER_DRX;
		return TIER_NONE;
	}

	// ==================== 5 槽纯白名单数据结构 ====================
	public static final class WhitelistEntry {
		public ItemStack sample;
		public boolean matchOreDict;
		private transient int[] cachedOreIds;

		public WhitelistEntry(ItemStack sample, boolean matchOreDict) {
			this.sample = sample != null ? sample.copy() : null;
			if(this.sample != null) this.sample.stackSize = 1;
			this.matchOreDict = matchOreDict;
		}

		public int[] getOreIds() {
			if(cachedOreIds == null) {
				if(sample != null && sample.getItem() != null) {
					cachedOreIds = OreDictionary.getOreIDs(sample);
				} else {
					cachedOreIds = new int[0];
				}
			}
			return cachedOreIds;
		}

		public boolean matchesBlock(Block block, int meta) {
			if(sample == null || sample.getItem() == null || block == null) return false;
			Item blockItem = Item.getItemFromBlock(block);
			if(blockItem == null) return false;

			if(blockItem == sample.getItem()) {
				int sDmg = sample.getItemDamage();
				if(sDmg == OreDictionary.WILDCARD_VALUE || sDmg == meta) {
					return true;
				}
				// 兼容航天版 BlockOre / BlockOreFluid（meta 仅编码星球岩石背景：0=ORBIT, 1=KERBIN/主世界, 2..10=外星，同为同一种矿石）
				if(block instanceof BlockOre) {
					return true;
				}
				// 兼容原木摆放朝向位（低 2 位为树种，高 2 位为方向）
				if(block instanceof BlockLog && (sDmg & 3) == (meta & 3)) {
					return true;
				}
				// 兼容原版红石矿点亮态
				if((block == Blocks.lit_redstone_ore && sample.getItem() == Item.getItemFromBlock(Blocks.redstone_ore))
						|| (block == Blocks.redstone_ore && sample.getItem() == Item.getItemFromBlock(Blocks.lit_redstone_ore))) {
					return true;
				}
			}

			if(matchOreDict) {
				int[] targetIds = getOreIds();
				if(targetIds.length == 0) return false;
				ItemStack candidate = new ItemStack(blockItem, 1, meta);
				int[] candIds = OreDictionary.getOreIDs(candidate);
				if(candIds == null || candIds.length == 0) return false;
				for(int i = 0; i < targetIds.length; i++) {
					for(int j = 0; j < candIds.length; j++) {
						if(targetIds[i] == candIds[j]) return true;
					}
				}
			}
			return false;
		}

		public NBTTagCompound writeToNBT() {
			NBTTagCompound tag = new NBTTagCompound();
			if(sample != null) {
				NBTTagCompound itemTag = new NBTTagCompound();
				sample.writeToNBT(itemTag);
				tag.setTag("item", itemTag);
			}
			tag.setBoolean("ore", matchOreDict);
			return tag;
		}

		public static WhitelistEntry readFromNBT(NBTTagCompound tag) {
			if(tag == null || !tag.hasKey("item")) return null;
			ItemStack st = ItemStack.loadItemStackFromNBT(tag.getCompoundTag("item"));
			if(st == null || st.getItem() == null) return null;
			return new WhitelistEntry(st, tag.getBoolean("ore"));
		}
	}

	// ==================== 预计算同心圆环偏移表（按顺时针排序，全局复用） ====================
	private static final short[][][] RING_CACHE = new short[85][][];

	private static short[][] getRingOffsets(int r) {
		if(r <= 0 || r >= RING_CACHE.length) return new short[0][0];
		short[][] cached = RING_CACHE[r];
		if(cached != null) return cached;

		int r2 = r * r;
		int prev2 = (r - 1) * (r - 1);
		List<int[]> pts = new ArrayList<int[]>();
		for(int dx = -r; dx <= r; dx++) {
			for(int dz = -r; dz <= r; dz++) {
				int d2 = dx * dx + dz * dz;
				if(d2 > prev2 && d2 <= r2) {
					// 注：烧结石井壁由 canSafelyBreak 自动保护，关闭填充开关时四周 4 格可正常采掘
					pts.add(new int[] { dx, dz });
				}
			}
		}
		Collections.sort(pts, new Comparator<int[]>() {
			@Override
			public int compare(int[] a, int[] b) {
				// 顺时针方位角（从正北 dz=-1 起顺时针旋转）
				double angA = Math.atan2(a[0], -a[1]);
				if(angA < 0) angA += Math.PI * 2.0D;
				double angB = Math.atan2(b[0], -b[1]);
				if(angB < 0) angB += Math.PI * 2.0D;
				return Double.compare(angA, angB);
			}
		});
		short[][] arr = new short[pts.size()][2];
		for(int i = 0; i < pts.size(); i++) {
			arr[i][0] = (short) pts.get(i)[0];
			arr[i][1] = (short) pts.get(i)[1];
		}
		RING_CACHE[r] = arr;
		return arr;
	}

	// ==================== 副产流体封装 ====================
	private static final class ByproductFluid {
		final FluidType type;
		final int amount;
		ByproductFluid(FluidType type, int amount) {
			this.type = type;
			this.amount = amount;
		}
	}

	private static ByproductFluid resolveByproductFluid(Block block, int meta) {
		if(block == null) return null;
		if(block == com.hbm.blocks.ModBlocks.ore_oil) {
			return new ByproductFluid(Fluids.OIL, 500);
		}
		if(block == com.hbm.blocks.ModBlocks.ore_oil_sand) {
			return new ByproductFluid(Fluids.OIL, 250);
		}
		if((block == ModBlocks.ore_gas_hydrate || block == ModBlocks.ore_gas_hydrate_eeloo)
				&& ModFluids.METHANE_HYDRATE_MIX != null && ModFluids.METHANE_HYDRATE_MIX.type != null) {
			return new ByproductFluid(ModFluids.METHANE_HYDRATE_MIX.type, 500);
		}
		String uname = block.getUnlocalizedName();
		if(uname != null) {
			String lower = uname.toLowerCase(Locale.ROOT);
			if(lower.contains("ore_gas")) {
				return new ByproductFluid(Fluids.GAS, 500);
			}
		}
		return null;
	}

	// ==================== 核心状态字段 ====================
	public long power = 0L;
	/** 0=冷却水输入, 1=低压蒸汽输出, 2=副产流体0输出, 3=副产流体1输出 */
	public FluidTank[] tanks;
	public UpgradeManagerNT upgradeManager = new UpgradeManagerNT();

	/** 5 枚原版大型采矿钻机风格开关 */
	public boolean enableDrill = false;
	public boolean enableCrusher = false;
	public boolean enableWalling = true;
	public boolean enableVeinMiner = false;
	public boolean enableSilkTouch = false;

	/** 纯 5 槽白名单 */
	public final List<WhitelistEntry> whitelist = new ArrayList<WhitelistEntry>(MAX_WHITELIST);
	/** O(1) 白名单 (blockId<<4|meta) -> boolean 命中缓存，避免扫描循环高频分配 ItemStack 与查 OreDict */
	private final HashMap<Integer, Boolean> whitelistMatchCache = new HashMap<Integer, Boolean>(128);
	/** 客户端上次收到的紧凑白名单指纹（零 NBT 分配去重） */
	private int lastWlCount = -1;
	private final int[] lastWlIds = new int[MAX_WHITELIST];
	private final short[] lastWlMetas = new short[MAX_WHITELIST];
	private final boolean[] lastWlOres = new boolean[MAX_WHITELIST];
	/** 服务端当前生效并发数（同步给客户端 GUI 展示） */
	public int syncedConcurrent = 1;

	// 采掘进度状态（持久化）
	public byte status = STATUS_IDLE;
	public int currentY = -1;
	public int currentRing = 1;
	public int currentRingCursor = 0;
	public int shaftClearedY = -1;
	public long totalMined = 0L;
	public int tierIndex = 0;

	// 服务端运行期临时态
	private int cycleCounter = 0;
	private int ejectCooldown = 0;
	private final ArrayDeque<int[]> veinQueue = new ArrayDeque<int[]>();
	private PortDef[] cachedPorts = null;

	// 客户端视觉同步状态
	public float emitterDepth = 0.0F;       // 发射头当前下探深度（格数，0=地面机舱内，正数=向下伸入井内）
	public float prevEmitterDepth = 0.0F;
	public float targetEmitterDepth = 0.0F; // 服务端权威目标深度
	public float rotorAngle = 0.0F;
	public float prevRotorAngle = 0.0F;
	public float rotorSpeed = 0.0F;         // 当前角速度（deg/tick，带惯性阻尼）
	public float winchAngle = 0.0F;
	public float prevWinchAngle = 0.0F;
	public int verticalBeamTicks = 0;       // 竖井下钻垂直爆射剩余 tick
	public int horizontalFlashTicks = 0;    // 进入水平采掘时的横向充能闪光剩余 tick
	public int activeBeamCount = 0;
	/** 客户端渲染用的当前并发点对点激光目标（相对核心偏移 dx, dy, dz，最多 MAX_BEAMS 组） */
	public final int[] activeBeamDx = new int[MAX_BEAMS];
	public final int[] activeBeamDy = new int[MAX_BEAMS];
	public final int[] activeBeamDz = new int[MAX_BEAMS];

	/** 客户端极坐标平滑扫掠插值状态（防止激光瞬移，按圆弧平滑转动） */
	public final float[] curBeamYaw = new float[MAX_BEAMS];
	public final float[] prevBeamYaw = new float[MAX_BEAMS];
	public final float[] curBeamDist = new float[MAX_BEAMS];
	public final float[] prevBeamDist = new float[MAX_BEAMS];
	public final float[] curBeamY = new float[MAX_BEAMS];
	public final float[] prevBeamY = new float[MAX_BEAMS];
	public final float[] curBeamAlpha = new float[MAX_BEAMS];
	public final float[] prevBeamAlpha = new float[MAX_BEAMS];
	public final boolean[] beamInitialized = new boolean[MAX_BEAMS];

	private AxisAlignedBB renderBB = null;

	public TileEntityPhasedArrayLaserMiner() {
		super(TOTAL_SLOTS);
		this.tanks = new FluidTank[4];
		this.tanks[0] = new FluidTank(Fluids.WATER, 64_000);
		this.tanks[1] = new FluidTank(Fluids.SPENTSTEAM, 64_000);
		this.tanks[2] = new FluidTank(Fluids.NONE, 32_000);
		this.tanks[3] = new FluidTank(Fluids.NONE, 32_000);
	}

	@Override
	public String getName() {
		return "container.phased_array_laser_miner";
	}

	public LaserTier getCurrentTier() {
		if(worldObj != null && worldObj.isRemote) {
			return tierByIndex(this.tierIndex);
		}
		return resolveTier(slots[SLOT_CRYSTAL]);
	}

	public int getMaxRadius() {
		return getCurrentTier().maxRadius;
	}

	public String getStatusLangKey() {
		switch(status) {
		case STATUS_DRILLING_SHAFT: return "mnga.laser_miner.status.shaft";
		case STATUS_MINING_LAYER:   return "mnga.laser_miner.status.mining";
		case STATUS_DONE:           return "mnga.laser_miner.status.done";
		case STATUS_NO_CRYSTAL:     return "mnga.laser_miner.status.no_crystal";
		case STATUS_NO_FILTER:      return "mnga.laser_miner.status.no_filter";
		case STATUS_NO_POWER:       return "mnga.laser_miner.status.no_power";
		case STATUS_NO_COOLANT:     return "mnga.laser_miner.status.no_coolant";
		case STATUS_OUTPUT_FULL:    return "mnga.laser_miner.status.output_full";
		default:                    return "mnga.laser_miner.status.idle";
		}
	}

	/** 统计 3 个升级槽中的并行升级总加成（无并行升级 = 1 束；1/2/3 级分别 +1/+2/+3，最高 4 束）。 */
	public int getEffectiveConcurrent(LaserTier tier) {
		if(tier == TIER_NONE) return 0;
		if(worldObj != null && worldObj.isRemote) {
			return Math.max(1, Math.min(MAX_BEAMS, this.syncedConcurrent));
		}
		int bonus = 0;
		for(int i = SLOT_UPGRADE_0; i <= SLOT_UPGRADE_2; i++) {
			ItemStack st = slots[i];
			if(st != null && st.getItem() instanceof ItemParallelUpgrade) {
				bonus += ((ItemParallelUpgrade) st.getItem()).parallelTier;
			}
		}
		return Math.min(MAX_BEAMS, 1 + bonus);
	}

	public long getEffectivePowerPerTick(LaserTier tier) {
		if(tier == TIER_NONE) return 0L;
		if(worldObj != null && worldObj.isRemote) {
			upgradeManager.checkSlots(this, slots, SLOT_UPGRADE_0, SLOT_UPGRADE_2);
		}
		int speedLv = upgradeManager.getLevel(UpgradeType.SPEED);
		int powerLv = upgradeManager.getLevel(UpgradeType.POWER);
		int overLv = upgradeManager.getLevel(UpgradeType.OVERDRIVE);
		int parallel = getEffectiveConcurrent(tier);
		double mult = 1.0D + speedLv * 0.35D + overLv * 0.55D - powerLv * 0.18D;
		if(parallel > 1) mult *= (parallel * 1.25D);
		if(enableSilkTouch) mult *= 2.5D;
		if(enableCrusher && !enableSilkTouch) mult *= 1.25D;
		if(mult < 0.35D) mult = 0.35D;
		return Math.max(1000L, Math.round(tier.basePowerPerTick * mult));
	}

	public int getEffectiveWaterPerTick(LaserTier tier) {
		if(tier == TIER_NONE) return 0;
		if(worldObj != null && worldObj.isRemote) {
			upgradeManager.checkSlots(this, slots, SLOT_UPGRADE_0, SLOT_UPGRADE_2);
		}
		int speedLv = upgradeManager.getLevel(UpgradeType.SPEED);
		int overLv = upgradeManager.getLevel(UpgradeType.OVERDRIVE);
		int parallel = getEffectiveConcurrent(tier);
		double mult = 1.0D + speedLv * 0.25D + overLv * 0.35D;
		if(parallel > 1) mult *= (parallel * 1.15D);
		return Math.max(10, (int) Math.round(tier.baseWaterPerTick * mult));
	}

	private int getEffectiveInterval(LaserTier tier) {
		int speedLv = upgradeManager.getLevel(UpgradeType.SPEED);
		int overLv = upgradeManager.getLevel(UpgradeType.OVERDRIVE);
		int interval = tier.baseInterval - speedLv * 2 - overLv * 2;
		return Math.max(1, interval);
	}

	public PortDef[] getPorts() {
		if(cachedPorts == null) {
			ForgeDirection dir = ForgeDirection.getOrientation(this.getBlockMetadata() - BlockDummyable.offset);
			List<int[]> offsets = BlockPhasedArrayLaserMiner.getPortOffsets(dir);
			cachedPorts = new PortDef[offsets.size()];
			for(int i = 0; i < offsets.size(); i++) {
				int[] p = offsets.get(i);
				cachedPorts[i] = PortDef.make(xCoord + p[0], yCoord + p[1], zCoord + p[2], ForgeDirection.getOrientation(p[3]));
			}
		}
		return cachedPorts;
	}

	@Override
	public void updateEntity() {
		if(!worldObj.isRemote) {
			// 端口与充放电
			this.setupAllPorts(getPorts());
			this.updatePortPIFIFO();
			this.power = Library.chargeTEFromItems(slots, SLOT_BATTERY, this.power, MAX_POWER);

			// 更新 3 格升级与晶体档位
			upgradeManager.checkSlots(this, slots, SLOT_UPGRADE_0, SLOT_UPGRADE_2);
			LaserTier tier = resolveTier(slots[SLOT_CRYSTAL]);
			this.tierIndex = tier.index;
			this.syncedConcurrent = getEffectiveConcurrent(tier);

			// 定期自动向外部容器弹出输出物
			if(++ejectCooldown >= 5) {
				ejectCooldown = 0;
				ejectOutputsToAdjacent();
			}

			// 衰减脉冲计时
			if(verticalBeamTicks > 0) verticalBeamTicks--;
			if(horizontalFlashTicks > 0) horizontalFlashTicks--;

			// 状态判定
			if(!enableDrill) {
				this.status = STATUS_IDLE;
				this.activeBeamCount = 0;
				this.targetEmitterDepth = 0.0F;
				this.networkPackNT(128);
				return;
			}

			if(tier == TIER_NONE) {
				this.status = STATUS_NO_CRYSTAL;
				this.activeBeamCount = 0;
				this.targetEmitterDepth = 0.0F;
				this.networkPackNT(128);
				return;
			}

			// 纯白名单：5 格全空直接拒绝启动
			if(whitelist.isEmpty()) {
				this.status = STATUS_NO_FILTER;
				this.activeBeamCount = 0;
				this.targetEmitterDepth = 0.0F;
				this.networkPackNT(128);
				return;
			}

			// 检查输出空间
			if(isOutputInventoryFull()) {
				this.status = STATUS_OUTPUT_FULL;
				this.activeBeamCount = 0;
				this.networkPackNT(128);
				return;
			}

			// 检查能源与水冷闭环（水 → 低压蒸汽 1:1）
			long powerCost = getEffectivePowerPerTick(tier);
			int waterCost = getEffectiveWaterPerTick(tier);
			if(this.power < powerCost) {
				this.status = STATUS_NO_POWER;
				this.activeBeamCount = 0;
				this.networkPackNT(128);
				return;
			}
			if(this.tanks[0].getTankType() != Fluids.WATER
					|| this.tanks[0].getFill() < waterCost
					|| this.tanks[1].getFill() + waterCost > this.tanks[1].getMaxFill()) {
				this.status = STATUS_NO_COOLANT;
				this.activeBeamCount = 0;
				this.networkPackNT(128);
				return;
			}

			// 初始化起始工作层
			if(currentY < 1 || currentY >= yCoord) {
				if(this.status == STATUS_DONE) {
					this.activeBeamCount = 0;
					this.targetEmitterDepth = 0.0F;
					this.networkPackNT(128);
					return;
				}
				currentY = yCoord - 1;
				shaftClearedY = yCoord;
				currentRing = 1;
				currentRingCursor = 0;
				veinQueue.clear();
			}

			// 扣除本 tick 运行功耗与水冷消耗
			this.power -= powerCost;
			this.tanks[0].setFill(this.tanks[0].getFill() - waterCost);
			this.tanks[1].setFill(this.tanks[1].getFill() + waterCost);

			// 阶段一：竖井下钻至当前工作层（并在下方留 1 格喷嘴净空）
			int requiredShaftBottom = Math.max(1, currentY - 1);
			if(shaftClearedY > requiredShaftBottom) {
				this.status = STATUS_DRILLING_SHAFT;
				this.activeBeamCount = 0;
				this.targetEmitterDepth = Math.max(0.0F, (float) (yCoord - shaftClearedY));

				int shaftDelay = Math.max(3, getEffectiveInterval(tier) + 2);
				if(++cycleCounter >= shaftDelay) {
					cycleCounter = 0;
					int nextY = shaftClearedY - 1;
					if(!drillShaftStep(nextY)) {
						// 触底不可破坏（如基岩），结束开采
						this.status = STATUS_DONE;
						this.activeBeamCount = 0;
						this.targetEmitterDepth = 0.0F;
					} else {
						shaftClearedY = nextY;
						verticalBeamTicks = 8;
						this.targetEmitterDepth = Math.max(0.0F, (float) (yCoord - currentY));
					}
					this.markDirty();
				}
				applyLaserHazardsToEntities(tier, true);
				this.networkPackNT(128);
				return;
			}

			// 阶段二：同心圆逐圈 · 点对点水平采掘（无矿空层以 O(1) 缓存每 tick 快速扫过 1024 格，不发呆）
			this.status = STATUS_MINING_LAYER;
			this.targetEmitterDepth = Math.max(0.0F, (float) (yCoord - currentY));

			int interval = getEffectiveInterval(tier);
			int concurrent = getEffectiveConcurrent(tier);
			if(cycleCounter > 0) {
				cycleCounter--;
			}
			if(cycleCounter <= 0) {
				boolean minedAny = stepHorizontalMining(tier, concurrent);
				if(minedAny) {
					cycleCounter = interval;
				}
				this.markDirty();
			}

			applyLaserHazardsToEntities(tier, false);
			this.networkPackNT(128);
		} else {
			// ==================== 客户端平滑插值动画 ====================
			this.prevRotorAngle = this.rotorAngle;
			this.prevEmitterDepth = this.emitterDepth;
			this.prevWinchAngle = this.winchAngle;

			LaserTier tier = tierByIndex(this.tierIndex);
			boolean active = (this.status == STATUS_DRILLING_SHAFT || this.status == STATUS_MINING_LAYER);
			float targetSpeed = active ? tier.rotorDegPerTick : 0.0F;
			// 惯性阻尼加速/刹停
			this.rotorSpeed += (targetSpeed - this.rotorSpeed) * 0.10F;
			if(!active && Math.abs(this.rotorSpeed) < 0.05F) this.rotorSpeed = 0.0F;
			this.rotorAngle = (this.rotorAngle + this.rotorSpeed) % 360.0F;

			// 发射头沿竖井平滑下放/收回，并同步驱动顶部绞车卷筒转动
			float diff = this.targetEmitterDepth - this.emitterDepth;
			if(Math.abs(diff) > 0.005F) {
				float maxStep = active ? 0.16F : 0.25F;
				float step = Math.max(-maxStep, Math.min(maxStep, diff * 0.22F));
				this.emitterDepth += step;
				this.winchAngle = (this.winchAngle + step * 180.0F) % 360.0F;
			} else {
				this.emitterDepth = this.targetEmitterDepth;
			}

			// 水平点对点激光束极坐标平滑扫掠（圆弧平滑过渡 + 渐显渐隐，无瞬移感）
			updateClientSmoothBeams(active);

			// 运行期间客户端轻量粒子
			if(active && worldObj != null) {
				spawnClientLaserParticles(tier);
			}
		}
	}

	/** 客户端极坐标平滑更新 1~8 束水平激光的方位角、径向距离、高度与透明度。 */
	@SideOnly(Side.CLIENT)
	private void updateClientSmoothBeams(boolean active) {
		int count = active ? Math.min(MAX_BEAMS, this.activeBeamCount) : 0;
		for(int i = 0; i < MAX_BEAMS; i++) {
			prevBeamYaw[i] = curBeamYaw[i];
			prevBeamDist[i] = curBeamDist[i];
			prevBeamY[i] = curBeamY[i];
			prevBeamAlpha[i] = curBeamAlpha[i];

			if(i < count) {
				float tx = activeBeamDx[i];
				float ty = activeBeamDy[i] + 0.5F;
				float tz = activeBeamDz[i];
				float tYaw = (float) Math.atan2(tx, tz);
				float tDist = (float) Math.sqrt(tx * tx + tz * tz);

				if(!beamInitialized[i] || curBeamAlpha[i] <= 0.02F) {
					curBeamYaw[i] = tYaw;
					prevBeamYaw[i] = tYaw;
					curBeamDist[i] = tDist;
					prevBeamDist[i] = tDist;
					curBeamY[i] = ty;
					prevBeamY[i] = ty;
					beamInitialized[i] = true;
				} else {
					float dYaw = tYaw - curBeamYaw[i];
					while(dYaw > (float) Math.PI) dYaw -= (float) (Math.PI * 2.0D);
					while(dYaw < -(float) Math.PI) dYaw += (float) (Math.PI * 2.0D);
					// 限制单 tick 最大角速度，让大跨度切换也呈平滑扫掠而非瞬移
					float maxYawStep = 0.42F;
					float yawStep = Math.max(-maxYawStep, Math.min(maxYawStep, dYaw * 0.34F));
					curBeamYaw[i] += yawStep;
					curBeamDist[i] += (tDist - curBeamDist[i]) * 0.32F;
					curBeamY[i] += (ty - curBeamY[i]) * 0.35F;
				}
				curBeamAlpha[i] = Math.min(1.0F, curBeamAlpha[i] + 0.35F);
			} else {
				curBeamAlpha[i] = Math.max(0.0F, curBeamAlpha[i] - 0.20F);
				if(curBeamAlpha[i] <= 0.01F) {
					beamInitialized[i] = false;
				}
			}
		}
	}

	/**
	 * 激光照射到生物/玩家时触发与 FEL 相同类型、但强度翻倍的效果（高性能分层检测）：
	 * <ul>
	 *   <li>玩家：每 tick 直接遍历 {@code worldObj.playerEntities} 做精准 3D 线段求交（O(玩家数)，零区块扫描）；</li>
	 *   <li>非玩家生物：每 4 tick（5 Hz）按单束紧致射线包围盒检测，彻底杜绝大半径合并框每刻遍历 121 区块的性能隐患。</li>
	 * </ul>
	 */
	private void applyLaserHazardsToEntities(LaserTier tier, boolean drillingShaft) {
		if(worldObj == null || tier == TIER_NONE) return;

		double ox = xCoord + 0.5D;
		double oy = (currentY > 0 ? currentY : (yCoord - 1)) + 0.5D;
		double oz = zCoord + 0.5D;

		// 收集本 tick 所有活跃激光线段端点（最多 1 竖 + 4 水平）
		int beamN = 0;
		double[] endX = new double[MAX_BEAMS + 1];
		double[] endY = new double[MAX_BEAMS + 1];
		double[] endZ = new double[MAX_BEAMS + 1];

		if(drillingShaft || verticalBeamTicks > 0) {
			endX[beamN] = ox;
			endY[beamN] = Math.max(0.5D, (shaftClearedY > 0 ? shaftClearedY : currentY) - 1.2D);
			endZ[beamN] = oz;
			beamN++;
		}
		int count = Math.min(MAX_BEAMS, activeBeamCount);
		for(int i = 0; i < count; i++) {
			endX[beamN] = xCoord + activeBeamDx[i] + 0.5D;
			endY[beamN] = yCoord + activeBeamDy[i] + 0.5D;
			endZ[beamN] = zCoord + activeBeamDz[i] + 0.5D;
			beamN++;
		}
		if(beamN == 0) return;

		Vec3 startVec = Vec3.createVectorHelper(ox, oy, oz);

		// 1. 玩家通道：直接遍历 playerEntities（零区块查表，每 tick 精确响应）
		@SuppressWarnings("unchecked")
		List<EntityPlayer> players = worldObj.playerEntities;
		if(players != null && !players.isEmpty()) {
			double maxDistSq = (tier.maxRadius + 6.0D) * (tier.maxRadius + 6.0D);
			for(int p = 0; p < players.size(); p++) {
				EntityPlayer pl = players.get(p);
				if(pl == null || pl.isDead || pl.boundingBox == null) continue;
				double dx = pl.posX - ox;
				double dz = pl.posZ - oz;
				if(dx * dx + dz * dz > maxDistSq) continue;
				if(pl.posY > yCoord + 2.0D) continue;

				AxisAlignedBB hitBox = pl.boundingBox.expand(0.25D, 0.25D, 0.25D);
				for(int b = 0; b < beamN; b++) {
					Vec3 endVec = Vec3.createVectorHelper(endX[b], endY[b], endZ[b]);
					if(hitBox.isVecInside(startVec) || hitBox.isVecInside(endVec)
							|| hitBox.calculateIntercept(startVec, endVec) != null) {
						applyDoubledFELHit(pl, tier, 1.0F);
						break;
					}
				}
			}
		}

		// 2. 非玩家生物通道：每 4 tick 按单束紧致包围盒分段检测（剂量 ×4 保真，区块扫描量降 95%+）
		if((worldObj.getTotalWorldTime() & 3L) != 0L) return;
		Set<Integer> hitMobIds = null;
		for(int b = 0; b < beamN; b++) {
			double ex = endX[b], ey = endY[b], ez = endZ[b];
			AxisAlignedBB segBox = AxisAlignedBB.getBoundingBox(
					Math.min(ox, ex) - 0.6D, Math.min(oy, ey) - 0.6D, Math.min(oz, ez) - 0.6D,
					Math.max(ox, ex) + 0.6D, Math.max(oy, ey) + 0.6D, Math.max(oz, ez) + 0.6D);
			@SuppressWarnings("unchecked")
			List<EntityLivingBase> mobs = worldObj.getEntitiesWithinAABB(EntityLivingBase.class, segBox);
			if(mobs == null || mobs.isEmpty()) continue;

			Vec3 endVec = Vec3.createVectorHelper(ex, ey, ez);
			for(int m = 0; m < mobs.size(); m++) {
				EntityLivingBase mob = mobs.get(m);
				if(mob == null || mob.isDead || mob instanceof EntityPlayer || mob.boundingBox == null) continue;
				if(hitMobIds != null && hitMobIds.contains(Integer.valueOf(mob.getEntityId()))) continue;
				AxisAlignedBB hitBox = mob.boundingBox.expand(0.25D, 0.25D, 0.25D);
				if(hitBox.isVecInside(startVec) || hitBox.isVecInside(endVec)
						|| hitBox.calculateIntercept(startVec, endVec) != null) {
					applyDoubledFELHit(mob, tier, 4.0F);
					if(hitMobIds == null) hitMobIds = new HashSet<Integer>();
					hitMobIds.add(Integer.valueOf(mob.getEntityId()));
				}
			}
		}
	}

	private static void applyDoubledFELHit(EntityLivingBase entity, LaserTier tier, float tickScale) {
		String key = tier.waveKey;
		if("VISIBLE".equals(key)) {
			entity.addPotionEffect(new PotionEffect(Potion.blindness.id, 60 * 60 * 65536, 1));
			entity.setFire(20);
		} else if("IR".equals(key) || "UV".equals(key)) {
			entity.setFire(20);
		} else if("XRAY".equals(key)) {
			entity.setFire(20);
			ContaminationUtil.contaminate(entity, HazardType.RADIATION, ContaminationType.CREATIVE, 20.0F * tickScale);
		} else if("GAMMA".equals(key)) {
			ContaminationUtil.contaminate(entity, HazardType.RADIATION, ContaminationType.CREATIVE, 50.0F * tickScale);
		} else if("DRX".equals(key)) {
			ContaminationUtil.applyDigammaData(entity, 0.2F * tickScale);
		}
	}

	/** 竖井单格下钻 + 四周 4 格烧结石护壁。 */
	private boolean drillShaftStep(int y) {
		if(y <= 0 || y >= yCoord) return false;
		if(!isChunkLoaded(xCoord, zCoord)) return false;

		Block center = worldObj.getBlock(xCoord, y, zCoord);
		int centerMeta = worldObj.getBlockMetadata(xCoord, y, zCoord);

		// 中心若是不可破坏方块（如基岩）或带 TileEntity，停止下钻
		if(!center.isAir(worldObj, xCoord, y, zCoord) && !center.getMaterial().isLiquid()) {
			if(!canSafelyBreak(xCoord, y, zCoord, center, centerMeta)) {
				return false;
			}
			// 若竖井正中恰好是白名单矿物，照常回收产物；否则直接气化开井（若开启了白名单不污染缓存）
			if(matchesWhitelist(center, centerMeta)) {
				collectBlockOutputs(xCoord, y, zCoord, center, centerMeta);
			}
			worldObj.setBlockToAir(xCoord, y, zCoord);
		} else if(center.getMaterial().isLiquid()) {
			worldObj.setBlockToAir(xCoord, y, zCoord);
		}

		// 填充开关开启：将中心四周 4 格烧结为炽热烧结石（封水/封岩浆/封酸海）
		if(enableWalling && ModBlocks.sintered_stone != null) {
			int[][] cardinals = new int[][] { { 1, 0 }, { -1, 0 }, { 0, 1 }, { 0, -1 } };
			for(int i = 0; i < cardinals.length; i++) {
				int wx = xCoord + cardinals[i][0];
				int wz = zCoord + cardinals[i][1];
				if(!isChunkLoaded(wx, wz)) continue;
				Block wb = worldObj.getBlock(wx, y, wz);
				int wm = worldObj.getBlockMetadata(wx, y, wz);
				if(wb == ModBlocks.sintered_stone) continue;
				if(isProtectedBlock(wx, y, wz, wb, wm)) continue;

				// 烧结前如果井壁原本是白名单目标矿，先把矿收回，不白烧掉玩家宝贝
				if(!wb.isAir(worldObj, wx, y, wz) && !wb.getMaterial().isLiquid() && matchesWhitelist(wb, wm)) {
					collectBlockOutputs(wx, y, wz, wb, wm);
				}
				BlockSinteredStone.placeHot(worldObj, wx, y, wz, ModBlocks.sintered_stone);
			}
		}

		worldObj.playSoundEffect(xCoord + 0.5D, y + 0.5D, zCoord + 0.5D, "hbm:block.laser", 0.35F, 0.9F + worldObj.rand.nextFloat() * 0.2F);
		return true;
	}

	/** 阶段二：按同心圆环逐圈分片扫描，并执行本周期点对点并发采掘；返回本 tick 是否实际采掘到目标。 */
	private boolean stepHorizontalMining(LaserTier tier, int concurrent) {
		int maxR = tier.maxRadius;
		int maxR2 = maxR * maxR;
		int found = 0;
		int scanQuota = 1024; // 依托 O(1) 白名单缓存，单 tick 扫 1024 格空岩耗时 < 0.04 ms，迅速掠过无矿层

		// 1. 先消费连锁挖矿队列
		while(found < concurrent && !veinQueue.isEmpty()) {
			int[] pos = veinQueue.poll();
			int tx = pos[0], ty = pos[1], tz = pos[2];
			if(!isChunkLoaded(tx, tz)) continue;
			Block b = worldObj.getBlock(tx, ty, tz);
			int m = worldObj.getBlockMetadata(tx, ty, tz);
			if(!canSafelyBreak(tx, ty, tz, b, m) || !matchesWhitelist(b, m)) continue;

			mineSingleTarget(tx, ty, tz, b, m);
			activeBeamDx[found] = tx - xCoord;
			activeBeamDy[found] = ty - yCoord;
			activeBeamDz[found] = tz - zCoord;
			found++;
		}

		// 2. 按同心圆环由内向外顺时针扫描当前层
		while(found < concurrent && scanQuota > 0 && currentRing <= maxR) {
			short[][] ring = getRingOffsets(currentRing);
			if(currentRingCursor >= ring.length) {
				currentRing++;
				currentRingCursor = 0;
				continue;
			}
			int dx = ring[currentRingCursor][0];
			int dz = ring[currentRingCursor][1];
			currentRingCursor++;
			scanQuota--;

			int tx = xCoord + dx;
			int tz = zCoord + dz;
			if(!isChunkLoaded(tx, tz)) continue;

			Block b = worldObj.getBlock(tx, currentY, tz);
			if(b.isAir(worldObj, tx, currentY, tz) || b.getMaterial().isLiquid()) continue;
			int m = worldObj.getBlockMetadata(tx, currentY, tz);
			if(!canSafelyBreak(tx, currentY, tz, b, m)) continue;
			if(!matchesWhitelist(b, m)) continue;

			mineSingleTarget(tx, currentY, tz, b, m);
			activeBeamDx[found] = dx;
			activeBeamDy[found] = currentY - yCoord;
			activeBeamDz[found] = dz;
			found++;

			if(enableVeinMiner && veinQueue.size() < 64) {
				enqueueConnectedVein(tx, currentY, tz, b, m, maxR2);
			}
		}

		this.activeBeamCount = found;

		// 3. 当前层全部圆环与连锁队列清空后，推进到下一层 currentY - 1
		if(currentRing > maxR && veinQueue.isEmpty()) {
			if(currentY > 1) {
				currentY--;
				currentRing = 1;
				currentRingCursor = 0;
			} else {
				this.status = STATUS_DONE;
				this.activeBeamCount = 0;
				this.targetEmitterDepth = 0.0F;
			}
		}
		return found > 0;
	}

	/** 有界 BFS 连锁收集同种矿脉（不跨未加载区块，不碰井壁护壁，严格受最大半径约束）。 */
	private void enqueueConnectedVein(int sx, int sy, int sz, Block targetBlock, int targetMeta, int maxR2) {
		Set<Long> visited = new HashSet<Long>();
		ArrayDeque<int[]> bfs = new ArrayDeque<int[]>();
		bfs.add(new int[] { sx, sy, sz });
		visited.add(packRel(sx - xCoord, sy, sz - zCoord));

		int added = 0;
		int limit = Math.min(48, 64 - veinQueue.size());
		int[][] dirs = new int[][] {
			{ 1, 0, 0 }, { -1, 0, 0 }, { 0, 1, 0 }, { 0, -1, 0 }, { 0, 0, 1 }, { 0, 0, -1 }
		};

		while(!bfs.isEmpty() && added < limit) {
			int[] cur = bfs.poll();
			for(int i = 0; i < dirs.length && added < limit; i++) {
				int nx = cur[0] + dirs[i][0];
				int ny = cur[1] + dirs[i][1];
				int nz = cur[2] + dirs[i][2];
				if(ny < 1 || ny >= yCoord) continue;
				int dx = nx - xCoord;
				int dz = nz - zCoord;
				int d2 = dx * dx + dz * dz;
				if(d2 == 0 || d2 > maxR2) continue;
				long key = packRel(dx, ny, dz);
				if(!visited.add(key)) continue;
				if(!isChunkLoaded(nx, nz)) continue;

				Block nb = worldObj.getBlock(nx, ny, nz);
				int nm = worldObj.getBlockMetadata(nx, ny, nz);
				boolean same = (nb == targetBlock && nm == targetMeta)
						|| (nb == Blocks.lit_redstone_ore && targetBlock == Blocks.redstone_ore)
						|| (nb == Blocks.redstone_ore && targetBlock == Blocks.lit_redstone_ore);
				if(!same) continue;
				if(!canSafelyBreak(nx, ny, nz, nb, nm)) continue;

				veinQueue.add(new int[] { nx, ny, nz });
				bfs.add(new int[] { nx, ny, nz });
				added++;
			}
		}
	}

	private static long packRel(int dx, int y, int dz) {
		return (((long) (dx & 0xFFFF)) << 32) | (((long) (y & 0xFFFF)) << 16) | (dz & 0xFFFFL);
	}

	private void mineSingleTarget(int tx, int ty, int tz, Block block, int meta) {
		collectBlockOutputs(tx, ty, tz, block, meta);
		worldObj.setBlockToAir(tx, ty, tz);
		this.totalMined++;

		if(hasScreamUpgrade()) {
			worldObj.playSoundEffect(tx + 0.5D, ty + 0.5D, tz + 0.5D, "hbm:block.screm", 1.5F, 1.0F);
		}
	}

	private void collectBlockOutputs(int tx, int ty, int tz, Block block, int meta) {
		// 1. 优先判定流体副产（如油岩 → 原油，装得下则转流体，不掉废块）
		ByproductFluid bp = resolveByproductFluid(block, meta);
		if(bp != null && tryInsertByproductFluid(bp.type, bp.amount)) {
			return;
		}

		// 2. 精准采集模式（优先级高于粉碎与时运）
		if(enableSilkTouch) {
			Block dropBlock = (block == Blocks.lit_redstone_ore) ? Blocks.redstone_ore : block;
			Item item = Item.getItemFromBlock(dropBlock);
			if(item != null) {
				insertOutputStack(new ItemStack(item, 1, meta));
			}
			return;
		}

		// 3. 粉碎开关开启：尝试 HBM 粉碎机配方
		if(enableCrusher) {
			Block srcBlock = (block == Blocks.lit_redstone_ore) ? Blocks.redstone_ore : block;
			Item item = Item.getItemFromBlock(srcBlock);
			if(item != null) {
				ItemStack crushed = ShredderRecipes.getShredderResult(new ItemStack(item, 1, meta));
				if(crushed != null && crushed.getItem() != null && crushed.getItem() != ModItems.scrap) {
					insertOutputStack(crushed.copy());
					return;
				}
			}
		}

		// 4. 标准掉落（兼容时运升级）
		int fortune = upgradeManager.getLevel(UpgradeType.FORTUNE);
		ArrayList<ItemStack> drops = block.getDrops(worldObj, tx, ty, tz, meta, fortune);
		if(drops != null) {
			for(int i = 0; i < drops.size(); i++) {
				ItemStack st = drops.get(i);
				if(st != null && st.stackSize > 0) {
					insertOutputStack(st.copy());
				}
			}
		}
	}

	private boolean tryInsertByproductFluid(FluidType type, int amount) {
		if(type == null || type == Fluids.NONE || amount <= 0) return false;
		// 先找同流体槽
		for(int i = 2; i <= 3; i++) {
			if(tanks[i].getTankType() == type && tanks[i].getFill() + amount <= tanks[i].getMaxFill()) {
				tanks[i].setFill(tanks[i].getFill() + amount);
				return true;
			}
		}
		// 再找空槽绑定
		for(int i = 2; i <= 3; i++) {
			if(tanks[i].getFill() == 0) {
				tanks[i].setTankType(type);
				tanks[i].setFill(Math.min(amount, tanks[i].getMaxFill()));
				return true;
			}
		}
		return false;
	}

	private void insertOutputStack(ItemStack stack) {
		if(stack == null || stack.stackSize <= 0) return;
		InventoryUtil.tryAddItemToInventory(slots, SLOT_OUT_START, SLOT_OUT_END, stack);
	}

	private boolean isOutputInventoryFull() {
		for(int i = SLOT_OUT_START; i <= SLOT_OUT_END; i++) {
			if(slots[i] == null) return false;
		}
		return true;
	}

	/** 仅允许向真正储物容器自动弹出输出物（箱子/漏斗/HBM 板条箱与保险箱），绝不误塞入流体罐/电池/代理块。 */
	private static boolean isAllowedOutputContainer(TileEntity adj) {
		return adj instanceof TileEntityChest
				|| adj instanceof TileEntityHopper
				|| adj instanceof TileEntityCrateBase;
	}

	/** 从 5 个外沿端口向外邻接储物容器自动弹出输出物。 */
	private void ejectOutputsToAdjacent() {
		ForgeDirection dir = ForgeDirection.getOrientation(this.getBlockMetadata() - BlockDummyable.offset);
		List<int[]> ports = BlockPhasedArrayLaserMiner.getPortOffsets(dir);
		for(int p = 0; p < ports.size(); p++) {
			int[] po = ports.get(p);
			ForgeDirection outDir = ForgeDirection.getOrientation(po[3]);
			int ax = xCoord + po[0] + outDir.offsetX;
			int ay = yCoord + po[1] + outDir.offsetY;
			int az = zCoord + po[2] + outDir.offsetZ;
			if(!isChunkLoaded(ax, az)) continue;
			TileEntity adj = worldObj.getTileEntity(ax, ay, az);
			if(!isAllowedOutputContainer(adj)) continue;
			IInventory inv = (IInventory) adj;
			for(int s = SLOT_OUT_START; s <= SLOT_OUT_END; s++) {
				if(slots[s] == null) continue;
				int prev = slots[s].stackSize;
				slots[s] = InventoryUtil.tryAddItemToInventory(inv, 0, inv.getSizeInventory() - 1, slots[s]);
				if(slots[s] == null || slots[s].stackSize < prev) {
					this.markDirty();
					break;
				}
			}
		}
	}

	private boolean hasScreamUpgrade() {
		for(int i = SLOT_UPGRADE_0; i <= SLOT_UPGRADE_2; i++) {
			if(slots[i] != null && slots[i].getItem() == ModItems.upgrade_screm) return true;
		}
		return false;
	}

	private boolean isChunkLoaded(int x, int z) {
		return worldObj != null && worldObj.getChunkProvider().chunkExists(x >> 4, z >> 4);
	}

	/** 严禁覆盖/破坏方块判定（基岩、基岩矿、不可破坏块、带 TileEntity 方块、多方块本体）。 */
	private boolean isProtectedBlock(int x, int y, int z, Block block, int meta) {
		if(block == null) return true;
		if(block == Blocks.bedrock) return true;
		if(block instanceof BlockDummyable) return true;
		if(block == ModBlocks.phased_array_laser_miner) return true;
		if(block == com.hbm.blocks.ModBlocks.ore_bedrock || block == com.hbm.blocks.ModBlocks.ore_bedrock_oil) return true;
		String uname = block.getUnlocalizedName();
		if(uname != null && uname.toLowerCase(Locale.ROOT).contains("ore_bedrock")) return true;
		if(!block.isAir(worldObj, x, y, z) && !block.getMaterial().isLiquid()) {
			if(block.getBlockHardness(worldObj, x, y, z) < 0.0F) return true;
		}
		if(worldObj.getTileEntity(x, y, z) != null) return true;
		return false;
	}

	private boolean canSafelyBreak(int x, int y, int z, Block block, int meta) {
		if(block == null || block.isAir(worldObj, x, y, z) || block.getMaterial().isLiquid()) return false;
		if(block == ModBlocks.sintered_stone) return false;
		return !isProtectedBlock(x, y, z, block, meta);
	}

	/** O(1) 缓存白名单匹配，彻底消除扫描循环中的 ItemStack 分配与 OreDictionary 查询开销。 */
	public boolean matchesWhitelist(Block block, int meta) {
		if(block == null || whitelist.isEmpty()) return false;
		int key = (Block.getIdFromBlock(block) << 4) | (meta & 15);
		Boolean cached = whitelistMatchCache.get(Integer.valueOf(key));
		if(cached != null) return cached.booleanValue();

		boolean hit = false;
		for(int i = 0; i < whitelist.size(); i++) {
			if(whitelist.get(i).matchesBlock(block, meta)) {
				hit = true;
				break;
			}
		}
		if(whitelistMatchCache.size() < 512) {
			whitelistMatchCache.put(Integer.valueOf(key), Boolean.valueOf(hit));
		}
		return hit;
	}

	private void invalidateWhitelistCache() {
		whitelistMatchCache.clear();
	}

	@SideOnly(Side.CLIENT)
	private void spawnClientLaserParticles(LaserTier tier) {
		if(worldObj.rand.nextInt(3) == 0) {
			double wellY = yCoord + 0.15D;
			double ang = worldObj.rand.nextDouble() * Math.PI * 2.0D;
			double rad = 0.25D + worldObj.rand.nextDouble() * 0.25D;
			worldObj.spawnParticle("smoke",
					xCoord + 0.5D + Math.cos(ang) * rad,
					wellY,
					zCoord + 0.5D + Math.sin(ang) * rad,
					0.0D, 0.03D, 0.0D);
		}
		// 迪伽马档位井口逸出电火花
		if(tier.chaotic && worldObj.rand.nextInt(2) == 0) {
			double ang = worldObj.rand.nextDouble() * Math.PI * 2.0D;
			worldObj.spawnParticle("reddust",
					xCoord + 0.5D + Math.cos(ang) * 0.45D,
					yCoord + 0.35D,
					zCoord + 0.5D + Math.sin(ang) * 0.45D,
					1.0D, 0.05D, 0.05D);
		}
		// 命中点热火星粒子
		if(activeBeamCount > 0 && worldObj.rand.nextInt(2) == 0) {
			int idx = worldObj.rand.nextInt(activeBeamCount);
			double bx = xCoord + activeBeamDx[idx] + 0.5D;
			double by = yCoord + activeBeamDy[idx] + 0.5D;
			double bz = zCoord + activeBeamDz[idx] + 0.5D;
			worldObj.spawnParticle("flame", bx, by, bz,
					(worldObj.rand.nextDouble() - 0.5D) * 0.08D,
					0.05D,
					(worldObj.rand.nextDouble() - 0.5D) * 0.08D);
		}
	}

	// ==================== 槽位权限与自动输运 ====================
	@Override
	public boolean isItemValidForSlot(int slot, ItemStack stack) {
		if(stack == null || stack.getItem() == null) return false;
		if(slot == SLOT_CRYSTAL) {
			return resolveTier(stack) != TIER_NONE;
		}
		if(slot >= SLOT_UPGRADE_0 && slot <= SLOT_UPGRADE_2) {
			return stack.getItem() instanceof ItemMachineUpgrade || stack.getItem() == ModItems.upgrade_screm;
		}
		if(slot == SLOT_BATTERY) {
			return true;
		}
		return false;
	}

	@Override
	public int[] getAccessibleSlotsFromSide(int side) {
		int[] out = new int[SLOT_OUT_END - SLOT_OUT_START + 1];
		for(int i = 0; i < out.length; i++) out[i] = SLOT_OUT_START + i;
		return out;
	}

	@Override
	public boolean canExtractItem(int slot, ItemStack stack, int side) {
		return slot >= SLOT_OUT_START && slot <= SLOT_OUT_END;
	}

	@Override
	public boolean canInsertItem(int slot, ItemStack stack, int side) {
		return false;
	}

	// ==================== 网络控制与同步 ====================
	@Override
	public boolean hasPermission(EntityPlayer player) {
		return this.isUseableByPlayer(player);
	}

	@Override
	public void receiveControl(EntityPlayer player, NBTTagCompound data) {
		if(data == null) return;
		boolean dirty = false;

		if(data.hasKey("toggleSwitch")) {
			int sw = data.getInteger("toggleSwitch");
			switch(sw) {
			case 0:
				enableDrill = !enableDrill;
				if(enableDrill && status == STATUS_DONE) {
					resetScanState();
				}
				dirty = true;
				break;
			case 1: enableCrusher = !enableCrusher; dirty = true; break;
			case 2: enableWalling = !enableWalling; dirty = true; break;
			case 3: enableVeinMiner = !enableVeinMiner; dirty = true; break;
			case 4: enableSilkTouch = !enableSilkTouch; dirty = true; break;
			default: break;
			}
		}

		if(data.hasKey("addWhitelist")) {
			ItemStack st = ItemStack.loadItemStackFromNBT(data.getCompoundTag("addWhitelist"));
			boolean ore = data.getBoolean("oreDict");
			if(st != null && st.getItem() instanceof ItemBlock) {
				st.stackSize = 1;
				int existing = findWhitelistIndex(st);
				if(existing >= 0) {
					whitelist.get(existing).matchOreDict = ore;
					invalidateWhitelistCache();
					dirty = true;
				} else if(whitelist.size() < MAX_WHITELIST) {
					boolean wasEmpty = whitelist.isEmpty();
					whitelist.add(new WhitelistEntry(st, ore));
					invalidateWhitelistCache();
					if(status == STATUS_DONE || wasEmpty) resetScanState();
					dirty = true;
				}
			}
		}

		if(data.hasKey("removeWhitelist")) {
			int idx = data.getInteger("removeWhitelist");
			if(idx >= 0 && idx < whitelist.size()) {
				whitelist.remove(idx);
				invalidateWhitelistCache();
				dirty = true;
			}
		}

		if(data.hasKey("toggleWhitelistOre")) {
			int idx = data.getInteger("toggleWhitelistOre");
			if(idx >= 0 && idx < whitelist.size()) {
				WhitelistEntry e = whitelist.get(idx);
				e.matchOreDict = !e.matchOreDict;
				invalidateWhitelistCache();
				dirty = true;
			}
		}

		if(data.getBoolean("clearWhitelist")) {
			if(!whitelist.isEmpty()) {
				whitelist.clear();
				invalidateWhitelistCache();
				dirty = true;
			}
		}

		if(data.getBoolean("resetScan")) {
			resetScanState();
			dirty = true;
		}

		if(dirty) {
			this.markDirty();
			this.networkPackNT(128);
		}
	}

	private int findWhitelistIndex(ItemStack st) {
		for(int i = 0; i < whitelist.size(); i++) {
			ItemStack s = whitelist.get(i).sample;
			if(s != null && s.getItem() == st.getItem() && s.getItemDamage() == st.getItemDamage()) {
				return i;
			}
		}
		return -1;
	}

	private void resetScanState() {
		this.currentY = yCoord - 1;
		this.shaftClearedY = yCoord;
		this.currentRing = 1;
		this.currentRingCursor = 0;
		this.veinQueue.clear();
		this.activeBeamCount = 0;
		if(this.status == STATUS_DONE) {
			this.status = STATUS_IDLE;
		}
	}

	@Override
	public void serialize(ByteBuf buf) {
		super.serialize(buf);
		buf.writeLong(this.power);
		buf.writeByte(this.status);
		buf.writeByte(this.tierIndex);
		buf.writeByte(this.syncedConcurrent);
		buf.writeInt(this.currentY);
		buf.writeInt(this.currentRing);
		buf.writeLong(this.totalMined);
		buf.writeFloat(this.targetEmitterDepth);
		buf.writeByte(this.verticalBeamTicks);
		buf.writeByte(this.horizontalFlashTicks);

		int flags = (enableDrill ? 1 : 0)
				| (enableCrusher ? 2 : 0)
				| (enableWalling ? 4 : 0)
				| (enableVeinMiner ? 8 : 0)
				| (enableSilkTouch ? 16 : 0);
		buf.writeByte(flags);

		for(int i = 0; i < tanks.length; i++) {
			tanks[i].serialize(buf);
		}

		// 紧凑零 NBT 白名单同步：仅 7 字节/槽（int id + short meta + bool ore），彻底消除 20Hz NBT 分配
		int wlCount = Math.min(MAX_WHITELIST, whitelist.size());
		buf.writeByte(wlCount);
		for(int i = 0; i < wlCount; i++) {
			WhitelistEntry e = whitelist.get(i);
			int itemId = (e.sample != null && e.sample.getItem() != null) ? Item.getIdFromItem(e.sample.getItem()) : -1;
			short dmg = (e.sample != null) ? (short) e.sample.getItemDamage() : 0;
			buf.writeInt(itemId);
			buf.writeShort(dmg);
			buf.writeBoolean(e.matchOreDict);
		}

		// 同步当前点对点并发激光目标
		int bCount = Math.min(MAX_BEAMS, activeBeamCount);
		buf.writeByte(bCount);
		for(int i = 0; i < bCount; i++) {
			buf.writeShort(activeBeamDx[i]);
			buf.writeShort(activeBeamDy[i]);
			buf.writeShort(activeBeamDz[i]);
		}
	}

	@Override
	public void deserialize(ByteBuf buf) {
		super.deserialize(buf);
		this.power = buf.readLong();
		this.status = buf.readByte();
		this.tierIndex = buf.readByte();
		this.syncedConcurrent = buf.readByte();
		this.currentY = buf.readInt();
		this.currentRing = buf.readInt();
		this.totalMined = buf.readLong();
		this.targetEmitterDepth = buf.readFloat();
		this.verticalBeamTicks = buf.readByte();
		this.horizontalFlashTicks = buf.readByte();

		int flags = buf.readByte();
		this.enableDrill = (flags & 1) != 0;
		this.enableCrusher = (flags & 2) != 0;
		this.enableWalling = (flags & 4) != 0;
		this.enableVeinMiner = (flags & 8) != 0;
		this.enableSilkTouch = (flags & 16) != 0;

		for(int i = 0; i < tanks.length; i++) {
			tanks[i].deserialize(buf);
		}

		int wlCount = Math.min(MAX_WHITELIST, Math.max(0, (int) buf.readByte()));
		boolean wlChanged = (wlCount != lastWlCount);
		int[] tmpIds = new int[wlCount];
		short[] tmpMetas = new short[wlCount];
		boolean[] tmpOres = new boolean[wlCount];
		for(int i = 0; i < wlCount; i++) {
			tmpIds[i] = buf.readInt();
			tmpMetas[i] = buf.readShort();
			tmpOres[i] = buf.readBoolean();
			if(!wlChanged && (tmpIds[i] != lastWlIds[i] || tmpMetas[i] != lastWlMetas[i] || tmpOres[i] != lastWlOres[i])) {
				wlChanged = true;
			}
		}
		if(wlChanged) {
			whitelist.clear();
			lastWlCount = wlCount;
			for(int i = 0; i < wlCount; i++) {
				lastWlIds[i] = tmpIds[i];
				lastWlMetas[i] = tmpMetas[i];
				lastWlOres[i] = tmpOres[i];
				Item item = tmpIds[i] >= 0 ? Item.getItemById(tmpIds[i]) : null;
				if(item != null) {
					whitelist.add(new WhitelistEntry(new ItemStack(item, 1, tmpMetas[i] & 0xFFFF), tmpOres[i]));
				}
			}
			invalidateWhitelistCache();
		}

		this.activeBeamCount = Math.min(MAX_BEAMS, Math.max(0, (int) buf.readByte()));
		for(int i = 0; i < this.activeBeamCount; i++) {
			activeBeamDx[i] = buf.readShort();
			activeBeamDy[i] = buf.readShort();
			activeBeamDz[i] = buf.readShort();
		}
	}

	@Override
	public void readFromNBT(NBTTagCompound nbt) {
		super.readFromNBT(nbt);
		// 旧版 25 槽存档自动平滑迁移至 26 槽（原 4..24 输出顺移到 5..25，腾出第 3 个升级槽位 4）
		if(nbt.getInteger("mngaLaserSlotVer") < SLOT_SCHEMA_VER) {
			for(int i = SLOT_OUT_END; i >= SLOT_OUT_START; i--) {
				slots[i] = slots[i - 1];
			}
			slots[SLOT_UPGRADE_2] = null;
		}
		this.power = nbt.getLong("power");
		this.enableDrill = nbt.getBoolean("enableDrill");
		this.enableCrusher = nbt.getBoolean("enableCrusher");
		this.enableWalling = nbt.hasKey("enableWalling") ? nbt.getBoolean("enableWalling") : true;
		this.enableVeinMiner = nbt.getBoolean("enableVeinMiner");
		this.enableSilkTouch = nbt.getBoolean("enableSilkTouch");
		this.status = nbt.getByte("status");
		this.currentY = nbt.hasKey("currentY") ? nbt.getInteger("currentY") : -1;
		this.shaftClearedY = nbt.hasKey("shaftClearedY") ? nbt.getInteger("shaftClearedY") : -1;
		this.currentRing = Math.max(1, nbt.getInteger("currentRing"));
		this.currentRingCursor = Math.max(0, nbt.getInteger("currentRingCursor"));
		this.totalMined = nbt.getLong("totalMined");

		for(int i = 0; i < tanks.length; i++) {
			tanks[i].readFromNBT(nbt, "t" + i);
		}
		// 确保水冷槽类型固定
		if(tanks[0].getTankType() != Fluids.WATER) {
			tanks[0].setTankType(Fluids.WATER);
			tanks[0].setFill(0);
		}
		if(tanks[1].getTankType() != Fluids.SPENTSTEAM) {
			tanks[1].setTankType(Fluids.SPENTSTEAM);
			tanks[1].setFill(0);
		}

		whitelist.clear();
		NBTTagList wlTag = nbt.getTagList("whitelist", 10);
		for(int i = 0; i < wlTag.tagCount() && whitelist.size() < MAX_WHITELIST; i++) {
			WhitelistEntry e = WhitelistEntry.readFromNBT(wlTag.getCompoundTagAt(i));
			if(e != null) whitelist.add(e);
		}
		invalidateWhitelistCache();
	}

	@Override
	public void writeToNBT(NBTTagCompound nbt) {
		super.writeToNBT(nbt);
		nbt.setInteger("mngaLaserSlotVer", SLOT_SCHEMA_VER);
		nbt.setLong("power", power);
		nbt.setBoolean("enableDrill", enableDrill);
		nbt.setBoolean("enableCrusher", enableCrusher);
		nbt.setBoolean("enableWalling", enableWalling);
		nbt.setBoolean("enableVeinMiner", enableVeinMiner);
		nbt.setBoolean("enableSilkTouch", enableSilkTouch);
		nbt.setByte("status", status);
		nbt.setInteger("currentY", currentY);
		nbt.setInteger("shaftClearedY", shaftClearedY);
		nbt.setInteger("currentRing", currentRing);
		nbt.setInteger("currentRingCursor", currentRingCursor);
		nbt.setLong("totalMined", totalMined);

		for(int i = 0; i < tanks.length; i++) {
			tanks[i].writeToNBT(nbt, "t" + i);
		}

		NBTTagList wlTag = new NBTTagList();
		for(int i = 0; i < whitelist.size(); i++) {
			wlTag.appendTag(whitelist.get(i).writeToNBT());
		}
		nbt.setTag("whitelist", wlTag);
	}

	// ==================== 能源 / 流体 / 升级 / ROR 接口 ====================
	@Override
	public long getPower() {
		return this.power;
	}

	@Override
	public void setPower(long power) {
		this.power = power;
	}

	@Override
	public long getMaxPower() {
		return MAX_POWER;
	}

	@Override
	public FluidTank[] getReceivingTanks() {
		return new FluidTank[] { tanks[0] };
	}

	@Override
	public FluidTank[] getSendingTanks() {
		return new FluidTank[] { tanks[1], tanks[2], tanks[3] };
	}

	@Override
	public FluidTank[] getAllTanks() {
		return tanks;
	}

	@Override
	public boolean canProvideInfo(UpgradeType type, int level, boolean extendedInfo) {
		return type == UpgradeType.SPEED
				|| type == UpgradeType.POWER
				|| type == UpgradeType.OVERDRIVE
				|| type == UpgradeType.FORTUNE;
	}

	@Override
	public void provideInfo(UpgradeType type, int level, List<String> info, boolean extendedInfo) {
		info.add(IUpgradeInfoProvider.getStandardLabel(ModBlocks.phased_array_laser_miner));
		if(type == UpgradeType.SPEED) {
			info.add(EnumChatFormatting.GREEN + "采掘周期 -" + (level * 2) + " tick");
			info.add(EnumChatFormatting.RED + "耗电 +" + (level * 35) + "% / 耗水 +" + (level * 25) + "%");
		} else if(type == UpgradeType.POWER) {
			info.add(EnumChatFormatting.GREEN + "耗电 -" + (level * 18) + "%");
		} else if(type == UpgradeType.OVERDRIVE) {
			info.add(EnumChatFormatting.GREEN + "采掘周期 -" + (level * 2) + " tick (高倍率加速)");
			info.add(EnumChatFormatting.RED + "耗电 +" + (level * 55) + "% / 耗水 +" + (level * 35) + "%");
		} else if(type == UpgradeType.FORTUNE) {
			info.add(EnumChatFormatting.GREEN + "时运等级 +" + level + " (非精准采集时生效)");
		}
	}

	@Override
	public HashMap<UpgradeType, Integer> getValidUpgrades() {
		HashMap<UpgradeType, Integer> upgrades = new HashMap<UpgradeType, Integer>();
		upgrades.put(UpgradeType.SPEED, 3);
		upgrades.put(UpgradeType.POWER, 3);
		upgrades.put(UpgradeType.OVERDRIVE, 3);
		upgrades.put(UpgradeType.FORTUNE, 3);
		return upgrades;
	}

	@Override
	public String[] getFunctionInfo() {
		return new String[] {
			PREFIX_VALUE + "power",
			PREFIX_VALUE + "status",
			PREFIX_VALUE + "depth",
			PREFIX_VALUE + "mined"
		};
	}

	@Override
	public String provideRORValue(String name) {
		if((PREFIX_VALUE + "power").equals(name)) return "" + power;
		if((PREFIX_VALUE + "status").equals(name)) return "" + status;
		if((PREFIX_VALUE + "depth").equals(name)) return "" + currentY;
		if((PREFIX_VALUE + "mined").equals(name)) return "" + totalMined;
		return null;
	}

	// ==================== 渲染包围盒（向下覆盖整个竖井与水平光束区域，防视锥裁剪消失） ====================
	@Override
	@SideOnly(Side.CLIENT)
	public AxisAlignedBB getRenderBoundingBox() {
		if(renderBB == null) {
			renderBB = AxisAlignedBB.getBoundingBox(
					xCoord - 84, 0, zCoord - 84,
					xCoord + 85, yCoord + 6, zCoord + 85);
		}
		return renderBB;
	}

	@Override
	@SideOnly(Side.CLIENT)
	public double getMaxRenderDistanceSquared() {
		return 65536.0D;
	}
}
