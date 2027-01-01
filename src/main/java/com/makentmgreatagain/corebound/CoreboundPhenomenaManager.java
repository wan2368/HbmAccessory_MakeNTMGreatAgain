package com.makentmgreatagain.corebound;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.UUID;

import com.hbm.blocks.BlockDummyable;
import com.hbm.blocks.ModBlocks;
import com.hbm.items.ModItems;
import com.hbm.util.ArmorUtil;
import com.makentmgreatagain.europa.EuropaCleanRoomManager;
import com.makentmgreatagain.europa.EuropaRoomAtmosphere;
import com.makentmgreatagain.europa.EuropaSpaceCompat;

import net.minecraft.block.Block;
import net.minecraft.block.BlockGlass;
import net.minecraft.block.BlockStainedGlass;
import net.minecraft.block.material.Material;
import net.minecraft.entity.item.EntityFallingBlock;
import net.minecraft.entity.item.EntityItem;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.init.Blocks;
import net.minecraft.init.Items;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.util.AxisAlignedBB;
import net.minecraft.util.DamageSource;
import net.minecraft.util.MathHelper;
import net.minecraft.world.World;
import net.minecraft.world.WorldServer;
import net.minecraft.world.chunk.Chunk;

/**
 * 「地心失联：落日七号（Corebound）」深地自然现象统一引擎（纯服务端状态 + 双端确定性热液周期）：
 * <ul>
 *   <li><b>1. 深地构造地震</b>：每 18~30 分钟一次，与外核地磁暴强制错峰；15s P 波前兆 → 12~18s S 波强震 → 5 分钟裂隙释气 ×2 红利与洞壁析矿；严保所有机器/TE/箱子/强化块/耐火砖；</li>
 *   <li><b>2. 深层掘进岩爆（L2–L4）</b>：4 格内有钢脚手架/强化金属块/绝热耐火砖/船壳 100% 免疫；无支护低概率触发 1.5s 预警 → 局部冲击与崩裂，暴露 1~3 块富矿；</li>
 *   <li><b>3. 超临界热液喷涌（L2 黑烟囱）</b>：零 TE 确定性循环，3s 嘶鸣前兆 → 8s 垂直高温蒸汽矿灰柱；盖上实体方块/强化块/机器即可封口；玩家在场时喷完析出 1~2 份热液矿粉（带周边实体上限防卡服）；</li>
 *   <li><b>4. 高压瓦斯突涌（L1/L3）</b>：挖开高压含气岩偶发喷气冲退；4 格内有火把/明火/岩浆或温度 >180℃ 触发小规模爆破闪燃（炸碎 1~2 格天然软岩，绝不伤机器/强化块）；安全泄压激活 30s 局部岩气采集脉冲；</li>
 *   <li><b>5. 外核对流热涌（L4）</b>：每 25~35 分钟一次，20s 前兆 → 90~120s 热涌；仅 L4 生效（室外 +45℃、窑炉地热红利翻倍、退潮岸边析晶，绝不生成流动岩浆）。</li>
 * </ul>
 */
public final class CoreboundPhenomenaManager {

	// 构造地震阶段
	public static final byte QUAKE_CALM       = 0;
	public static final byte QUAKE_P_WAVE     = 1;
	public static final byte QUAKE_MAIN_SHOCK = 2;

	// L4 外核对流热涌阶段
	public static final byte UPWELL_CALM   = 0;
	public static final byte UPWELL_WARN   = 1;
	public static final byte UPWELL_ACTIVE = 2;

	// L2 黑烟囱确定性喷发阶段（双端共享）
	public static final int VENT_IDLE     = 0;
	public static final int VENT_PRELUDE  = 1;
	public static final int VENT_ERUPTING = 2;

	// 周期常量（tick）
	private static final int QUAKE_COOLDOWN_MIN     = 20 * 60 * 18;
	private static final int QUAKE_COOLDOWN_MAX     = 20 * 60 * 30;

	private static final int UPWELL_WARN_TICKS      = 20 * 20;
	private static final int UPWELL_ACTIVE_MIN      = 20 * 90;
	private static final int UPWELL_ACTIVE_MAX      = 20 * 120;
	private static final int UPWELL_COOLDOWN_MIN    = 20 * 60 * 25;
	private static final int UPWELL_COOLDOWN_MAX    = 20 * 60 * 35;

	private static final int ROCKBURST_WARN_TICKS   = 30; // 1.5s 预警
	private static final long ROCKBURST_COOLDOWN    = 20L * 45L;
	private static final long BLOWOUT_COOLDOWN      = 20L * 25L;
	private static final int SAFE_VENT_PULSE_TICKS  = 20 * 30; // 30s 局部高压采集脉冲

	/** 防坍塌支护最低抗爆门槛（严格对齐 HBM/Threx 显示的 getExplosionResistance(null) > 15）。 */
	public static final float SHORING_MIN_BLAST_RES = 15.0F;
	/** 地震悬空自承重安全抗爆门槛（抗爆 <= 25 且底部悬空在地震期全实体下坠坍塌）。 */
	public static final float QUAKE_OVERHANG_SAFE_BLAST_RES = 25.0F;
	/** 单根着地抗爆 > 15 承重柱可托护的同层水平最大跨度（3 格 → 柱距 ≤ 6 格稳固）。 */
	public static final int SHORING_HORIZONTAL_SPAN = 3;
	private static final int MAX_GLOBAL_PENDING_COLLAPSES = 240;
	private static final int MAX_ACTIVE_FALLING_NEARBY = 24;
	private static final int MAX_FALLING_SPAWN_PER_TICK = 8;
	/** 每 4 tick 合批释放一批到期坍塌块，让客户端把同子区块的多次方块变更合并为 1 次网格重建（室内 FPS 优化）。 */
	private static final long COLLAPSE_BATCH_MASK = 3L;
	/** 每 tick 最多发送 2 处坍塌预警烟雾粒子包，避免大面积预警期间粒子与网络包洪泛。 */
	private static final int MAX_WARNING_CUES_PER_TICK = 2;
	private static final int QUAKE_SCAN_RADIUS_XZ = 14;
	private static final int QUAKE_SCAN_COLS_TOTAL = (QUAKE_SCAN_RADIUS_XZ * 2 + 1) * (QUAKE_SCAN_RADIUS_XZ * 2 + 1); // 841 = 29*29
	private static final int QUAKE_SCAN_PERM_STEP = 31; // 质数且与 841 互素

	private static final class DimQuakeState {
		byte phase = QUAKE_CALM;
		int ticksLeft = 20 * 60 * 16; // 新档首震约 16 分钟后（与 18 分钟地磁暴错峰）
		float intensity = 1.00F;      // 本次地震随机强度：0.40(1.0级)~2.00(5.0级)
		int pendingMainTicks = 20 * 15;
		int pendingFissureTicks = 20 * 60 * 5;
		int fissureBonusTicks = 0;
		int quakeId = 0;
		final Map<UUID, Integer> lastBreachQuake = new HashMap<UUID, Integer>();
		final Map<UUID, Integer> looseRockCount = new HashMap<UUID, Integer>();
		/** 天然地心岩顶坍塌配额计数（与人造/普通脆弱悬空块分账，杜绝洞顶抢光配额导致浮空泥土不塌）。 */
		final Map<UUID, Integer> overhangCollapseCount = new HashMap<UUID, Integer>();
		/** 非天然脆弱悬空块（泥土/圆石/木板/玻璃等）独立配额计数。 */
		final Map<UUID, Integer> fragileOverhangCount = new HashMap<UUID, Integer>();
		final Map<UUID, Integer> scanCursor = new HashMap<UUID, Integer>();
		final Map<UUID, Long> fallingFloodPauseUntil = new HashMap<UUID, Long>();
	}

	private static final class PendingCollapse {
		final int dimId;
		final int x, y, z;
		/** 0 = 原始塌方根块（到期时按震级与空腔规模触发向上/向侧严厉连锁）；>= 1 = 连锁跟随块（禁止无限递归）。 */
		final byte chainDepth;
		final boolean allowChain;
		final float quakeLevel; // 1.0 ~ 5.0 级
		int ticksLeft;

		PendingCollapse(int dimId, int x, int y, int z, int ticksLeft, byte chainDepth, boolean allowChain, float quakeLevel) {
			this.dimId = dimId;
			this.x = x;
			this.y = y;
			this.z = z;
			this.ticksLeft = ticksLeft;
			this.chainDepth = chainDepth;
			this.allowChain = allowChain;
			this.quakeLevel = quakeLevel;
		}
	}

	private static final class DimUpwellState {
		byte phase = UPWELL_CALM;
		int ticksLeft = 20 * 60 * 22;
	}

	private static final class PendingRockburst {
		final int dimId;
		final int x, y, z;
		final int layer;
		int ticksLeft;

		PendingRockburst(int dimId, int x, int y, int z, int layer, int ticksLeft) {
			this.dimId = dimId;
			this.x = x;
			this.y = y;
			this.z = z;
			this.layer = layer;
			this.ticksLeft = ticksLeft;
		}
	}

	private static final class GasPulseZone {
		final int dimId;
		final int x, y, z;
		int ticksLeft;

		GasPulseZone(int dimId, int x, int y, int z, int ticksLeft) {
			this.dimId = dimId;
			this.x = x;
			this.y = y;
			this.z = z;
			this.ticksLeft = ticksLeft;
		}
	}

	private static final Map<Integer, DimQuakeState> QUAKE_BY_DIM = new HashMap<Integer, DimQuakeState>();
	private static final Map<Integer, DimUpwellState> UPWELL_BY_DIM = new HashMap<Integer, DimUpwellState>();
	private static final List<PendingRockburst> PENDING_ROCKBURSTS = new ArrayList<PendingRockburst>();
	private static final Map<Long, PendingCollapse> PENDING_COLLAPSES = new HashMap<Long, PendingCollapse>();
	private static final List<GasPulseZone> SAFE_GAS_PULSES = new ArrayList<GasPulseZone>();
	private static final Map<UUID, Long> ROCKBURST_LAST_TICK = new HashMap<UUID, Long>();
	private static final Map<UUID, Long> BLOWOUT_LAST_TICK = new HashMap<UUID, Long>();
	private static final Map<Long, Long> VENT_LAST_DROP_CYCLE = new HashMap<Long, Long>();
	private static final Random RAND = new Random();

	private CoreboundPhenomenaManager() {}

	public static void clearAll() {
		QUAKE_BY_DIM.clear();
		UPWELL_BY_DIM.clear();
		PENDING_ROCKBURSTS.clear();
		PENDING_COLLAPSES.clear();
		SAFE_GAS_PULSES.clear();
		ROCKBURST_LAST_TICK.clear();
		BLOWOUT_LAST_TICK.clear();
		VENT_LAST_DROP_CYCLE.clear();
	}

	public static void clearDimension(int dimId) {
		QUAKE_BY_DIM.remove(Integer.valueOf(dimId));
		UPWELL_BY_DIM.remove(Integer.valueOf(dimId));
		Iterator<PendingRockburst> rit = PENDING_ROCKBURSTS.iterator();
		while(rit.hasNext()) {
			if(rit.next().dimId == dimId) rit.remove();
		}
		Iterator<PendingCollapse> cit = PENDING_COLLAPSES.values().iterator();
		while(cit.hasNext()) {
			if(cit.next().dimId == dimId) cit.remove();
		}
		Iterator<GasPulseZone> git = SAFE_GAS_PULSES.iterator();
		while(git.hasNext()) {
			if(git.next().dimId == dimId) git.remove();
		}
		if(dimId == 0) {
			VENT_LAST_DROP_CYCLE.clear();
		}
	}

	public static void onPlayerRemoved(UUID uid) {
		if(uid == null) return;
		ROCKBURST_LAST_TICK.remove(uid);
		BLOWOUT_LAST_TICK.remove(uid);
		for(DimQuakeState st : QUAKE_BY_DIM.values()) {
			if(st != null) {
				st.lastBreachQuake.remove(uid);
				st.looseRockCount.remove(uid);
				st.overhangCollapseCount.remove(uid);
				st.fragileOverhangCount.remove(uid);
				st.scanCursor.remove(uid);
				st.fallingFloodPauseUntil.remove(uid);
			}
		}
	}

	private static long packPos(int x, int y, int z) {
		return (((long) (x & 0x3FFFFFF)) << 38) | (((long) (y & 0xFFF)) << 26) | ((long) (z & 0x3FFFFFF));
	}

	// =========================================================================
	// 公开状态查询 & 管理员强制控制接口
	// =========================================================================

	private static DimQuakeState getOrCreateQuake(World world) {
		int dim = world.provider.dimensionId;
		DimQuakeState st = QUAKE_BY_DIM.get(Integer.valueOf(dim));
		if(st == null) {
			st = new DimQuakeState();
			QUAKE_BY_DIM.put(Integer.valueOf(dim), st);
		}
		return st;
	}

	private static DimUpwellState getOrCreateUpwell(World world) {
		int dim = world.provider.dimensionId;
		DimUpwellState st = UPWELL_BY_DIM.get(Integer.valueOf(dim));
		if(st == null) {
			st = new DimUpwellState();
			UPWELL_BY_DIM.put(Integer.valueOf(dim), st);
		}
		return st;
	}

	public static byte getQuakePhase(World world) {
		if(world == null || world.provider == null) return QUAKE_CALM;
		DimQuakeState st = QUAKE_BY_DIM.get(Integer.valueOf(world.provider.dimensionId));
		return st == null ? QUAKE_CALM : st.phase;
	}

	public static boolean isQuakeActiveOrWarning(World world) {
		return getQuakePhase(world) != QUAKE_CALM;
	}

	public static int getQuakeSecondsLeft(World world) {
		if(world == null || world.provider == null) return 0;
		DimQuakeState st = QUAKE_BY_DIM.get(Integer.valueOf(world.provider.dimensionId));
		return st == null ? 0 : Math.max(0, st.ticksLeft / 20);
	}

	public static float getQuakeIntensity(World world) {
		if(world == null || world.provider == null) return 0.0F;
		DimQuakeState st = QUAKE_BY_DIM.get(Integer.valueOf(world.provider.dimensionId));
		return (st == null || st.phase == QUAKE_CALM) ? 0.0F : st.intensity;
	}

	/** 压缩为 1 字节同步值（0..200 对应 0.00..2.00 强度）。 */
	public static byte getQuakeIntensityByte(World world) {
		float v = MathHelper.clamp_float(getQuakeIntensity(world), 0.0F, 2.0F);
		return (byte) MathHelper.clamp_int(Math.round(v * 100.0F), 0, 200);
	}

	/** 将内部强度（0.40~2.00）线性换算为 1.0 ~ 5.0 级震级。 */
	public static float computeSimulatedMagnitude(float intensity) {
		if(intensity <= 0.05F) return 0.0F;
		return MathHelper.clamp_float(intensity / 0.40F, 1.0F, 5.0F);
	}

	/** 独立均匀随机生成一次地震：震级 1.0~5.0 级完全随机，主震时长 7~30 秒完全随机。 */
	private static int rollRandomQuakeProfile(DimQuakeState st) {
		float level = 1.0F + RAND.nextFloat() * 4.0F; // 1.0 ~ 5.0 级随机
		st.intensity = level * 0.40F;                 // 0.40 ~ 2.00
		int pWaveSec = 8 + RAND.nextInt(9);           // 8 ~ 16 秒前兆
		int mainSec = 7 + RAND.nextInt(24);           // 7 ~ 30 秒主震完全随机
		int fissureSec = 150 + Math.round((level - 1.0F) * 60.0F) + RAND.nextInt(61); // 2.5 ~ 7.5 分钟红利
		st.pendingMainTicks = mainSec * 20;
		st.pendingFissureTicks = fissureSec * 20;
		return pWaveSec * 20;
	}

	public static int getFissureBonusSecondsLeft(World world) {
		if(world == null || world.provider == null) return 0;
		DimQuakeState st = QUAKE_BY_DIM.get(Integer.valueOf(world.provider.dimensionId));
		return st == null ? 0 : Math.max(0, st.fissureBonusTicks / 20);
	}

	public static boolean isFissureBonusActive(World world) {
		if(world == null || world.provider == null) return false;
		DimQuakeState st = QUAKE_BY_DIM.get(Integer.valueOf(world.provider.dimensionId));
		return st != null && st.fissureBonusTicks > 0;
	}

	public static byte getUpwellingPhase(World world) {
		if(world == null || world.provider == null) return UPWELL_CALM;
		DimUpwellState st = UPWELL_BY_DIM.get(Integer.valueOf(world.provider.dimensionId));
		return st == null ? UPWELL_CALM : st.phase;
	}

	public static int getUpwellingSecondsLeft(World world) {
		if(world == null || world.provider == null) return 0;
		DimUpwellState st = UPWELL_BY_DIM.get(Integer.valueOf(world.provider.dimensionId));
		return st == null ? 0 : Math.max(0, st.ticksLeft / 20);
	}

	public static boolean isUpwellingActiveAtY(World world, int y) {
		return y <= CoreboundMode.L4_MAX_Y && getUpwellingPhase(world) == UPWELL_ACTIVE;
	}

	/** 计算室外多用途大气采集机的地心岩气倍率（震后 5 分钟裂隙红利或瓦斯安全泄压 30s 局部脉冲均可触发 ×2，不叠加超 2×）。 */
	public static float getOutdoorRockGasIntakeMultiplier(World world, int x, int y, int z) {
		if(world == null || world.isRemote || !CoreboundMode.isCoreboundWorld(world)) return 1.0F;
		if(isFissureBonusActive(world)) return 2.0F;
		int dim = world.provider.dimensionId;
		for(int i = 0; i < SAFE_GAS_PULSES.size(); i++) {
			GasPulseZone zne = SAFE_GAS_PULSES.get(i);
			if(zne.dimId != dim) continue;
			int dx = x - zne.x;
			int dy = y - zne.y;
			int dz = z - zne.z;
			if(dx * dx + dy * dy + dz * dz <= 144) { // 12 格半径
				return 2.0F;
			}
		}
		return 1.0F;
	}

	public static void forceQuakeState(World world, byte phase, int durationSeconds) {
		forceQuakeState(world, phase, durationSeconds, -1.0F);
	}

	/** 强制切换地震阶段；durationSeconds<=0 或 intensity<=0 时自动随机抽取 1~5 级与 7~30 秒时长。 */
	public static void forceQuakeState(World world, byte phase, int durationSeconds, float intensity) {
		if(world == null || world.isRemote || world.provider == null) return;
		DimQuakeState st = getOrCreateQuake(world);
		st.phase = phase;
		if(phase == QUAKE_P_WAVE) {
			int rolledP = rollRandomQuakeProfile(st);
			if(intensity > 0.05F) {
				st.intensity = MathHelper.clamp_float(intensity, 0.40F, 2.00F);
			}
			st.ticksLeft = durationSeconds > 0 ? Math.max(20, durationSeconds * 20) : rolledP;
		} else if(phase == QUAKE_MAIN_SHOCK) {
			rollRandomQuakeProfile(st);
			if(intensity > 0.05F) {
				st.intensity = MathHelper.clamp_float(intensity, 0.40F, 2.00F);
			}
			st.quakeId++;
			st.looseRockCount.clear();
			st.overhangCollapseCount.clear();
			st.fragileOverhangCount.clear();
			st.scanCursor.clear();
			st.fallingFloodPauseUntil.clear();
			st.ticksLeft = durationSeconds > 0 ? Math.max(20, durationSeconds * 20) : st.pendingMainTicks;
		} else {
			st.ticksLeft = QUAKE_COOLDOWN_MIN + RAND.nextInt(QUAKE_COOLDOWN_MAX - QUAKE_COOLDOWN_MIN + 1);
		}
	}

	public static void forceFissureBonus(World world, int durationSeconds) {
		if(world == null || world.isRemote || world.provider == null) return;
		DimQuakeState st = getOrCreateQuake(world);
		st.fissureBonusTicks = Math.max(0, durationSeconds * 20);
	}

	public static void forceUpwellingState(World world, byte phase, int durationSeconds) {
		if(world == null || world.isRemote || world.provider == null) return;
		DimUpwellState st = getOrCreateUpwell(world);
		st.phase = phase;
		if(phase == UPWELL_WARN || phase == UPWELL_ACTIVE) {
			st.ticksLeft = Math.max(20, durationSeconds * 20);
		} else {
			st.ticksLeft = UPWELL_COOLDOWN_MIN + RAND.nextInt(UPWELL_COOLDOWN_MAX - UPWELL_COOLDOWN_MIN + 1);
		}
	}

	// =========================================================================
	// 严格资产保护白名单 & 地质块分类（绝不伤机器/箱子/储罐/强化块/耐火砖/船壳）
	// =========================================================================

	public static boolean isProtectedFromPhenomena(World world, int x, int y, int z) {
		if(world == null || y <= CoreboundMode.FLOOR_BEDROCK_MAX_Y || y >= CoreboundMode.CEILING_BEDROCK_MIN_Y) {
			return true;
		}
		if(!isChunkLoadedFast(world, x >> 4, z >> 4)) return true;
		Block b = world.getBlock(x, y, z);
		if(b == null || b == Blocks.air || b == Blocks.bedrock
				|| b == CoreboundBlocks.ceiling_bedrock || b == CoreboundBlocks.core_bedrock) {
			return true;
		}
		if(b.getBlockHardness(world, x, y, z) < 0.0F) return true;
		if(world.getTileEntity(x, y, z) != null) return true;
		if(b instanceof BlockDummyable) return true;
		if(b instanceof CoreboundBlocks.BlockCoreboundReinforcedCT) return true;
		if(b == CoreboundBlocks.thermal_brick || b == CoreboundBlocks.wreck_hull
				|| CoreboundBlocks.isSinterCeramicBlock(b) || ModBlocks.steel_scaffold == b) {
			return true;
		}
		// 严防损坏各类门/气闸/管道/线缆/储罐/金属装甲
		String regName = b.getUnlocalizedName();
		if(regName != null) {
			String lower = regName.toLowerCase(java.util.Locale.ROOT);
			if(lower.contains("machine") || lower.contains("crate") || lower.contains("tank")
					|| lower.contains("door") || lower.contains("cable") || lower.contains("duct")
					|| lower.contains("pipe") || lower.contains("battery") || lower.contains("reinforced")
					|| lower.contains("steel") || lower.contains("concrete") || lower.contains("vault")) {
				return true;
			}
		}
		return false;
	}

	public static boolean isNaturalSoftCoreboundRock(Block b) {
		return b == CoreboundBlocks.vesicular_rock
				|| b == CoreboundBlocks.sublimate_rock
				|| b == CoreboundBlocks.evaporite_rock
				|| b == CoreboundBlocks.ringwoodite_rock
				|| b == CoreboundBlocks.gas_cavity_rock
				|| b == CoreboundBlocks.silicate_slag
				|| b == CoreboundBlocks.graphite_shale
				|| b == CoreboundBlocks.mantle_basalt;
	}

	/** 读取方块原生抗爆数值（与 HBM ItemBlockBlastInfo / ItemBlockThrex 显示值 100% 一致）。 */
	public static float getBlockBlastResistance(Block b) {
		if(b == null || b == Blocks.air) return 0.0F;
		return b.getExplosionResistance(null);
	}

	/** 判断方块是否属于野外天然生成的地心岩层/矿脉/基岩（防止天然洞壁自我判定为人工支护）。 */
	public static boolean isNaturalCoreboundGeoBlock(Block b) {
		if(b == null) return false;
		return b == CoreboundBlocks.ceiling_bedrock
				|| b == CoreboundBlocks.core_bedrock
				|| b == CoreboundBlocks.vesicular_rock
				|| b == CoreboundBlocks.sublimate_rock
				|| b == CoreboundBlocks.evaporite_rock
				|| b == CoreboundBlocks.ringwoodite_rock
				|| b == CoreboundBlocks.ringwoodite_crystal
				|| b == CoreboundBlocks.supercritical_vent
				|| b == CoreboundBlocks.silicate_slag
				|| b == CoreboundBlocks.gas_cavity_rock
				|| b == CoreboundBlocks.graphite_shale
				|| b == CoreboundBlocks.heavy_metal_vein
				|| b == CoreboundBlocks.pitchblende_vein
				|| b == CoreboundBlocks.mantle_basalt
				|| b == CoreboundBlocks.stress_obsidian
				|| b == CoreboundBlocks.volcanic_crystal_ore
				|| b == CoreboundBlocks.sublimate_cluster
				|| b == CoreboundBlocks.ringwoodite_spire
				|| b == CoreboundBlocks.shale_spike
				|| b == CoreboundBlocks.ember_spire;
	}

	/**
	 * 抗爆防坍塌支护判定：严格采用方块自带抗爆性，仅抗爆 &gt; 15 的非天然结构方块（如混凝土、加固石、黑曜石、
	 * 落日七号强化金属块、绝热耐火砖、船壳装甲、Threx 等）可防止岩爆与周边悬空坍塌。
	 */
	public static boolean isShoringBlock(Block b) {
		if(b == null || b == Blocks.air || b == Blocks.bedrock || isNaturalCoreboundGeoBlock(b)) {
			return false;
		}
		return getBlockBlastResistance(b) > SHORING_MIN_BLAST_RES;
	}

	private static boolean isFlimsyCabinWall(World world, int x, int y, int z) {
		if(isProtectedFromPhenomena(world, x, y, z)) return false;
		Block b = world.getBlock(x, y, z);
		if(b == null || b == Blocks.air) return false;
		// 严禁把室内工作台、书架、耕地等生活/功能方块当成简陋外墙震裂
		if(b == Blocks.crafting_table || b == Blocks.bookshelf || b == Blocks.farmland) return false;
		if(b == Blocks.dirt || b == Blocks.grass || b == Blocks.planks || b == Blocks.log || b == Blocks.log2
				|| b == Blocks.cobblestone || b == Blocks.sand || b == Blocks.gravel
				|| b == Blocks.glass || b == Blocks.stained_glass
				|| b == Blocks.glass_pane || b == Blocks.stained_glass_pane) {
			return true;
		}
		Material mat = b.getMaterial();
		return mat == Material.wood || mat == Material.ground || mat == Material.sand;
	}

	private static Block pickDepthRichOre(int layer, Random rand) {
		if(layer == 1) {
			return rand.nextInt(100) < 55 ? CoreboundBlocks.sublimate_rock : CoreboundBlocks.evaporite_rock;
		} else if(layer == 2) {
			return rand.nextInt(100) < 65 ? CoreboundBlocks.ringwoodite_crystal : CoreboundBlocks.silicate_slag;
		} else if(layer == 3) {
			return rand.nextInt(100) < 55 ? CoreboundBlocks.heavy_metal_vein : CoreboundBlocks.pitchblende_vein;
		} else {
			return rand.nextInt(100) < 70 ? CoreboundBlocks.volcanic_crystal_ore : CoreboundBlocks.stress_obsidian;
		}
	}

	// =========================================================================
	// 服务端主 Tick（地震 + 外核热涌 + 岩爆延迟引爆 + L2 热液喷涌 + 安全泄压脉冲）
	// =========================================================================

	public static void tickWorldPhenomena(World world) {
		if(!CoreboundMode.isServerSaveActive()) return;
		if(world == null || world.isRemote || !CoreboundMode.isCoreboundWorld(world)) return;

		long wt = world.getTotalWorldTime();
		tickQuakeStateMachine(world, wt);
		tickUpwellingStateMachine(world);
		tickPendingRockbursts(world);
		tickPendingCollapses(world);
		tickSafeGasPulses();

		// 与 CoreboundEventHandler 的 %4/%10/%20 任务错峰，避免 wt%20==0 扎堆峰值
		if((wt % 5L) == 2L) {
			tickVentPlumeHazards(world, wt);
		}
		if((wt % 20L) == 17L) {
			tickVentPrecipitateCondensation(world, wt);
		}
	}

	// ---- 1. 深地构造地震状态机 ----

	private static void tickQuakeStateMachine(World world, long wt) {
		DimQuakeState st = getOrCreateQuake(world);
		if(st.fissureBonusTicks > 0) {
			st.fissureBonusTicks--;
		}

		st.ticksLeft--;
		if(st.phase == QUAKE_MAIN_SHOCK) {
			// 每 tick 对在线玩家周边执行极轻量确定性切片扫掠（~0.7s 扫全 21x21x11，绝不漏掉浮空弱块）
			tickQuakeOverhangScanner(world, st);
			if((wt % 20L) == 0L) {
				applyMainShockWorldEffects(world, st);
			}
		}

		if(st.ticksLeft > 0) return;

		if(st.phase == QUAKE_CALM) {
			// 强制与外核地磁暴错峰：地磁暴预警/活跃期不触发地震，顺延 60 秒
			if(CoreboundEnvironmentManager.getStormPhase(world) != CoreboundEnvironmentManager.STORM_CALM) {
				st.ticksLeft = 20 * 60;
				return;
			}
			st.phase = QUAKE_P_WAVE;
			st.ticksLeft = rollRandomQuakeProfile(st);
		} else if(st.phase == QUAKE_P_WAVE) {
			st.phase = QUAKE_MAIN_SHOCK;
			st.quakeId++;
			st.looseRockCount.clear();
			st.overhangCollapseCount.clear();
			st.fragileOverhangCount.clear();
			st.scanCursor.clear();
			st.fallingFloodPauseUntil.clear();
			st.ticksLeft = Math.max(20 * 6, st.pendingMainTicks);
		} else {
			// 主震结束：按本轮震级发放对应时长的裂隙释气红利 + 洞壁析出富矿
			float finishedIntensity = st.intensity;
			st.phase = QUAKE_CALM;
			st.fissureBonusTicks = Math.max(20 * 120, st.pendingFissureTicks);
			st.ticksLeft = QUAKE_COOLDOWN_MIN + RAND.nextInt(QUAKE_COOLDOWN_MAX - QUAKE_COOLDOWN_MIN + 1);
			spawnPostQuakeExposedOres(world, finishedIntensity);
		}
	}

	@SuppressWarnings("unchecked")
	private static void applyMainShockWorldEffects(World world, DimQuakeState st) {
		List<EntityPlayer> players = world.playerEntities;
		if(players == null || players.isEmpty()) return;

		for(int i = 0; i < players.size(); i++) {
			EntityPlayer p = players.get(i);
			if(p == null || !p.isEntityAlive()) continue;

			int px = MathHelper.floor_double(p.posX);
			int py = MathHelper.floor_double(p.posY);
			int pz = MathHelper.floor_double(p.posZ);
			EuropaCleanRoomManager.RoomBoundsView roomView = EuropaCleanRoomManager.getRoomAndBoundsAt(
					world, px, MathHelper.floor_double(p.posY + p.getEyeHeight()), pz);
			boolean inRoom = (roomView != null && roomView.atmosphere != null);

			// 1) 轻微脚步颠簸（按本轮 1~5 级随机震级缩放，气密室内减弱 30%，创造/飞行不受干扰）
			float qLevel = computeSimulatedMagnitude(st.intensity);
			float qInt = MathHelper.clamp_float(st.intensity, 0.40F, 2.00F);
			if(!p.capabilities.isCreativeMode && !p.capabilities.isFlying && p.onGround) {
				double scale = (inRoom ? 0.70D : 1.00D) * qInt;
				double jx = (RAND.nextDouble() - 0.5D) * 0.16D * scale;
				double jz = (RAND.nextDouble() - 0.5D) * 0.16D * scale;
				p.motionX += jx;
				p.motionZ += jz;
				p.velocityChanged = true;
			}

			// 2) 未支护天然空腔松动落石（仅室外洞穴触发；密闭室内/落日七号舱内跳过，避免震落舱外看不见的岩块反复触发室内子区块网格重建）
			UUID uid = p.getUniqueID();
			if(!inRoom && !CoreboundBaseBuilder.isInsideIntactHull(px, py + 1, pz)) {
				int maxDrops = 2 + Math.round(qLevel * 1.4F);
				int dropped = st.looseRockCount.containsKey(uid) ? st.looseRockCount.get(uid).intValue() : 0;
				if(dropped < maxDrops && RAND.nextFloat() < Math.min(0.85F, 0.25F + qLevel * 0.12F)) {
					if(tryDropCavernLooseRock(world, px, py, pz)) {
						st.looseRockCount.put(uid, Integer.valueOf(dropped + 1));
					}
				}
			}

			// 3) 简陋气密舱（泥土/木板/普通玻璃）偶发震裂 1 格微漏点（按 1~5 级缩放概率，强化块/金属/耐火砖/TE 100% 免疫）
			if(inRoom) {
				Integer prevBreach = st.lastBreachQuake.get(uid);
				float breachChance = Math.min(0.45F, 0.06F + (qLevel - 1.0F) * 0.09F);
				if((prevBreach == null || prevBreach.intValue() != st.quakeId) && RAND.nextFloat() < breachChance) {
					if(tryCrackSingleFlimsyWall(world, px, py, pz, roomView)) {
						st.lastBreachQuake.put(uid, Integer.valueOf(st.quakeId));
					}
				}
			}
		}
	}

	private static final int[][] HORIZ_DIRS = new int[][] {
		{ 1, 0 }, { -1, 0 }, { 0, 1 }, { 0, -1 }
	};

	/** 判断给定非天然结构块是否属于底部实心着地的抗爆 &gt; 15 承重锚点（防止浮空强化块凭空托举浮空泥土）。 */
	private static boolean isGroundedShoringAnchor(World world, int x, int y, int z, Block b) {
		if(y <= 1 || y >= 254) return false;
		// 情况 A：本块自身是抗爆 > 15 的非天然结构块，且其正下方直接有实心承托（落地墙/落地柱/船壳结构柱）
		if(isShoringBlock(b)) {
			Block below = world.getBlock(x, y - 1, z);
			if(below != null && below != Blocks.air && !below.getMaterial().isLiquid() && below.getMaterial().isSolid()) {
				return true;
			}
		}
		// 情况 B：本块正下方顶着一根实心着地的抗爆 > 15 承重柱（柱顶直接托住顶板块）
		Block below = world.getBlock(x, y - 1, z);
		if(isShoringBlock(below) && y >= 3) {
			Block below2 = world.getBlock(x, y - 2, z);
			if(below2 != null && below2 != Blocks.air && !below2.getMaterial().isLiquid() && below2.getMaterial().isSolid()) {
				return true;
			}
		}
		return false;
	}

	/**
	 * 零 GC 同层水平传力校验（最多 3 格 BFS，最多访问 25 格）：
	 * 仅当悬空块能沿同一高度相连的实心方块横向 ≤ 3 格连到「着地的抗爆 &gt; 15 承重柱/墙」时，才判定为已被有效托护。
	 * 纯浮空孤立块（即便悬浮在强化舱室正中）因水平无连结，必定返回 false！
	 */
	public static boolean isSupportedByLoadPath(World world, int x, int y, int z,
			int ignoreX, int ignoreY, int ignoreZ) {
		if(y <= 1 || y >= 254) return true;
		// 栈上微型原始数组 BFS（零对象分配，单次仅 1~2 微秒）
		int[] qx = new int[32];
		int[] qz = new int[32];
		int[] qd = new int[32];
		boolean[] visited = new boolean[49]; // 7x7 覆盖半径 3 全部格子，偏移 +3

		int head = 0, tail = 0;
		qx[tail] = x; qz[tail] = z; qd[tail] = 0; tail++;
		visited[3 * 7 + 3] = true;

		while(head < tail) {
			int cx = qx[head];
			int cz = qz[head];
			int cd = qd[head];
			head++;

			if(cd > 0) {
				Block cb = world.getBlock(cx, y, cz);
				if(isGroundedShoringAnchor(world, cx, y, cz, cb)) {
					return true;
				}
			}
			if(cd >= SHORING_HORIZONTAL_SPAN) continue;

			for(int d = 0; d < 4; d++) {
				int nx = cx + HORIZ_DIRS[d][0];
				int nz = cz + HORIZ_DIRS[d][1];
				int rx = (nx - x) + 3;
				int rz = (nz - z) + 3;
				if(rx < 0 || rx >= 7 || rz < 0 || rz >= 7) continue;
				int vIdx = rx * 7 + rz;
				if(visited[vIdx]) continue;
				visited[vIdx] = true;

				if(nx == ignoreX && y == ignoreY && nz == ignoreZ) continue;
				if(!isChunkLoadedFast(world, nx >> 4, nz >> 4)) continue;
				Block nb = world.getBlock(nx, y, nz);
				if(nb == null || nb == Blocks.air || nb.getMaterial().isLiquid() || !nb.getMaterial().isSolid()) {
					continue;
				}
				if(tail < 32) {
					qx[tail] = nx; qz[tail] = nz; qd[tail] = cd + 1; tail++;
				}
			}
		}
		return false;
	}

	private static boolean isCollapsibleBlockCore(World world, int x, int y, int z) {
		if(y <= CoreboundMode.FLOOR_BEDROCK_MAX_Y + 1 || y >= CoreboundMode.CEILING_BEDROCK_MIN_Y - 1) return false;
		if(!isChunkLoadedFast(world, x >> 4, z >> 4)) return false;
		if(isProtectedFromPhenomena(world, x, y, z)) return false;

		Block b = world.getBlock(x, y, z);
		if(b == null || b == Blocks.air || b.getMaterial().isLiquid()) return false;
		// 严保工作台、书架、照明灯、功能/相变冷源块与非完整装饰件（火把/梯子/告示牌/顶灯/铁栅栏等）
		if(b == Blocks.crafting_table || b == Blocks.bookshelf || b == Blocks.redstone_lamp
				|| b == Blocks.lit_redstone_lamp || b == Blocks.glowstone || b == Blocks.jukebox
				|| b == Blocks.anvil || b == Blocks.enchanting_table || b == Blocks.farmland
				|| b == CoreboundBlocks.dry_ice) {
			return false;
		}
		boolean isStructuralCube = (b.isOpaqueCube() && b.renderAsNormalBlock())
				|| (b instanceof BlockGlass) || (b instanceof BlockStainedGlass);
		if(!isStructuralCube) return false;

		// 核心规则：仅抗爆 <= 25 的方块会坍塌；> 25 自承重稳固
		return getBlockBlastResistance(b) <= QUAKE_OVERHANG_SAFE_BLAST_RES;
	}

	private static boolean isOverhangCollapseCandidate(World world, int x, int y, int z,
			boolean ignoreUndersideCheck, int ignoreX, int ignoreY, int ignoreZ) {
		if(!isCollapsibleBlockCore(world, x, y, z)) return false;
		if(!ignoreUndersideCheck && !world.isAirBlock(x, y - 1, z)) return false;
		// 真实水平传力校验：同层 3 格内连到着地抗爆 > 15 承重柱才受托护；纯浮空块 100% 不豁免
		return !isSupportedByLoadPath(world, x, y, z, ignoreX, ignoreY, ignoreZ);
	}

	/** 轻量测算某顶板正下方空腔的水平净跨度（4 向各最多探 6 格，O(24)），空腔越宽阔返回值越高。 */
	private static int measureCavitySpanScore(World world, int x, int airY, int z) {
		if(airY <= 2 || airY >= 253) return 1;
		int px = 0, nx = 0, pz = 0, nz = 0;
		for(int s = 1; s <= 6; s++) {
			if(!isChunkLoadedFast(world, (x + s) >> 4, z >> 4) || !world.isAirBlock(x + s, airY, z)) break;
			px++;
		}
		for(int s = 1; s <= 6; s++) {
			if(!isChunkLoadedFast(world, (x - s) >> 4, z >> 4) || !world.isAirBlock(x - s, airY, z)) break;
			nx++;
		}
		for(int s = 1; s <= 6; s++) {
			if(!isChunkLoadedFast(world, x >> 4, (z + s) >> 4) || !world.isAirBlock(x, airY, z + s)) break;
			pz++;
		}
		for(int s = 1; s <= 6; s++) {
			if(!isChunkLoadedFast(world, x >> 4, (z - s) >> 4) || !world.isAirBlock(x, airY, z - s)) break;
			nz++;
		}
		int spanX = px + nx + 1;
		int spanZ = pz + nz + 1;
		int minSpan = Math.min(spanX, spanZ);
		int maxSpan = Math.max(spanX, spanZ);
		return minSpan + (maxSpan >> 1);
	}

	/**
	 * 地震主震期每 tick 确定性分片扫掠（单玩家每 tick 仅扫 32 列 × 11 层，约 0.7 秒全覆盖 21×21×11）：
	 * <ul>
	 *   <li>双轨独立配额：非天然脆弱悬空块（泥土/圆石/木板/玻璃等，单震上限 48 格）与天然洞顶岩层（弱 16 / 中 28 / 强 44 格）完全分账，
	 *       彻底杜绝大片洞顶瞬间抢光配额导致玩家面前的浮空泥土桥漏检；</li>
	 *   <li>多人服全服每 tick 硬顶 64 列 + 全局队列 192 + 周边掉落物 ≥ 56 冻结 2 秒，稳保 20 TPS。</li>
	 * </ul>
	 */
	@SuppressWarnings("unchecked")
	private static void tickQuakeOverhangScanner(World world, DimQuakeState st) {
		if(PENDING_COLLAPSES.size() >= MAX_GLOBAL_PENDING_COLLAPSES) return;
		List<EntityPlayer> players = world.playerEntities;
		if(players == null || players.isEmpty()) return;

		int dim = world.provider.dimensionId;
		long wt = world.getTotalWorldTime();
		float qLevel = computeSimulatedMagnitude(st.intensity); // 1.0 ~ 5.0 级
		// 仅保留地震坍塌，但大幅提高严厉度并按 1~5 级梯度拉满压迫感
		int maxNaturalPerPlayer = Math.round(24.0F + (qLevel - 1.0F) * 24.0F);  // 1级=24, 3级=72, 5级=120
		int maxFragilePerPlayer = Math.round(64.0F + (qLevel - 1.0F) * 16.0F);  // 1级=64, 5级=128
		// 坍塌预警延迟按震级收紧：1级 2.0~6.5s，5级 1.0~3.8s
		int minDelayTicks = Math.max(20, Math.round(42.0F - (qLevel - 1.0F) * 5.5F));
		int maxDelayTicks = Math.max(minDelayTicks + 20, Math.round(135.0F - (qLevel - 1.0F) * 15.0F));
		int perTickQueueCap = (qLevel >= 3.5F) ? 8 : 6;
		// 多人服总扫掠预算硬限流：单 tick 全服最多扫 96 列，保证多人服仍稳 20 TPS
		int colsPerTick = Math.max(8, Math.min(48, 96 / Math.max(1, players.size())));

		for(int pi = 0; pi < players.size(); pi++) {
			if(PENDING_COLLAPSES.size() >= MAX_GLOBAL_PENDING_COLLAPSES) return;
			EntityPlayer p = players.get(pi);
			if(p == null || !p.isEntityAlive()) continue;

			UUID uid = p.getUniqueID();
			int natUsed = st.overhangCollapseCount.containsKey(uid) ? st.overhangCollapseCount.get(uid).intValue() : 0;
			int fragUsed = st.fragileOverhangCount.containsKey(uid) ? st.fragileOverhangCount.get(uid).intValue() : 0;
			if(natUsed >= maxNaturalPerPlayer && fragUsed >= maxFragilePerPlayer) continue;

			Long pauseUntil = st.fallingFloodPauseUntil.get(uid);
			if(pauseUntil != null && wt < pauseUntil.longValue()) continue;

			int px = MathHelper.floor_double(p.posX);
			int py = MathHelper.floor_double(p.posY);
			int pz = MathHelper.floor_double(p.posZ);
			int eyeY = MathHelper.floor_double(p.posY + p.getEyeHeight());
			EuropaCleanRoomManager.RoomBoundsView roomView = EuropaCleanRoomManager.getRoomAndBoundsAt(world, px, eyeY, pz);
			boolean inSealedRoom = (roomView != null && roomView.cells != null && !roomView.cells.isEmpty());
			boolean inHull = CoreboundBaseBuilder.isInsideIntactHull(px, eyeY, pz);
			int warningEmittedThisTick = 0;

			// 性能硬闸：每 20 tick 查一次周边 24 格活跃下坠方块数，达上限时暂停 1 秒不继续入队（全程零掉落物实体）
			if(((wt + pi) % 20L) == 0L) {
				AxisAlignedBB box = AxisAlignedBB.getBoundingBox(
						px - 24.0D, Math.max(0.0D, py - 16.0D), pz - 24.0D,
						px + 25.0D, Math.min(255.0D, py + 16.0D), pz + 25.0D);
				List<EntityFallingBlock> activeFalling = world.getEntitiesWithinAABB(EntityFallingBlock.class, box);
				if(activeFalling != null && activeFalling.size() >= MAX_ACTIVE_FALLING_NEARBY) {
					st.fallingFloodPauseUntil.put(uid, Long.valueOf(wt + 20L));
					continue;
				}
			}

			int cursor = st.scanCursor.containsKey(uid) ? st.scanCursor.get(uid).intValue() : (pi * 53);
			int yMin = Math.max(CoreboundMode.FLOOR_BEDROCK_MAX_Y + 2, py - 3);
			int yMax = Math.min(CoreboundMode.CEILING_BEDROCK_MIN_Y - 2, py + 11);
			int side = QUAKE_SCAN_RADIUS_XZ * 2 + 1;
			int natAdded = 0;
			int fragAdded = 0;

			Chunk cachedCh = null;
			int cachedCx = Integer.MIN_VALUE, cachedCz = Integer.MIN_VALUE;

			for(int step = 0; step < colsPerTick && (natAdded + fragAdded) < perTickQueueCap; step++) {
				if(PENDING_COLLAPSES.size() >= MAX_GLOBAL_PENDING_COLLAPSES) break;
				if(natUsed >= maxNaturalPerPlayer && fragUsed >= maxFragilePerPlayer) break;
				// 步长 31（与 841 互素）伪随机打散列序，让坍塌自然分散而不是一排排像割草机扫过去
				int perm = (cursor * QUAKE_SCAN_PERM_STEP) % QUAKE_SCAN_COLS_TOTAL;
				cursor = (cursor + 1) % QUAKE_SCAN_COLS_TOTAL;
				int tx = px + (perm % side) - QUAKE_SCAN_RADIUS_XZ;
				int tz = pz + (perm / side) - QUAKE_SCAN_RADIUS_XZ;
				int cx = tx >> 4, cz = tz >> 4;
				if(cx != cachedCx || cz != cachedCz) {
					if(!isChunkLoadedFast(world, cx, cz)) {
						cachedCh = null;
						cachedCx = cx; cachedCz = cz;
						continue;
					}
					cachedCh = world.getChunkFromChunkCoords(cx, cz);
					cachedCx = cx; cachedCz = cz;
				}
				if(cachedCh == null) continue;
				int lx = tx & 15, lz = tz & 15;

				for(int ty = yMin; ty <= yMax; ty++) {
					// 极速 O(1) 预过滤：必须下方空气且当前格非空气，一口剪掉 95%+ 无关格
					if(cachedCh.getBlock(lx, ty - 1, lz) != Blocks.air) continue;
					Block b = cachedCh.getBlock(lx, ty, lz);
					if(b == null || b == Blocks.air) continue;

					boolean isNat = isNaturalCoreboundGeoBlock(b);
					if(isNat && natUsed >= maxNaturalPerPlayer) continue;
					if(!isNat && fragUsed >= maxFragilePerPlayer) continue;
					// 室内 FPS 关键优化：处于密闭室内时，只检查属于本房间内部空间的悬空块（室内浮空泥土桥照塌，
					// 但彻底跳过隔着实心舱壁/墙体之外的洞穴岩壁，杜绝无意义的室内重型子区块网格重建）；
					// 未封门但在落日七号主舱内时同样跳过舱壳外的天然洞壁
					if(inSealedRoom && !roomView.cells.contains(tx, ty - 1, tz)) continue;
					if(!inSealedRoom && inHull && isNat && !CoreboundBaseBuilder.isInsideIntactHull(tx, ty - 1, tz)) continue;

					long key = packPos(tx, ty, tz);
					if(PENDING_COLLAPSES.containsKey(Long.valueOf(key))) continue;
					if(!isOverhangCollapseCandidate(world, tx, ty, tz, false, Integer.MIN_VALUE, Integer.MIN_VALUE, Integer.MIN_VALUE)) {
						continue;
					}

					int delay = minDelayTicks + RAND.nextInt(maxDelayTicks - minDelayTicks + 1);
					PENDING_COLLAPSES.put(Long.valueOf(key),
							new PendingCollapse(dim, tx, ty, tz, delay, (byte) 0, true, qLevel));
					if(warningEmittedThisTick < MAX_WARNING_CUES_PER_TICK) {
						emitCollapseWarningCue(world, tx, ty, tz, 0.55F);
						warningEmittedThisTick++;
					}
					if(isNat) {
						natUsed++;
						natAdded++;
					} else {
						fragUsed++;
						fragAdded++;
					}
					break; // 每列先排最底层悬空块，上方岩层与相连悬空桥由连锁机制按空腔规模整片拉下
				}
			}
			st.scanCursor.put(uid, Integer.valueOf(cursor));
			if(natAdded > 0) {
				st.overhangCollapseCount.put(uid, Integer.valueOf(natUsed));
			}
			if(fragAdded > 0) {
				st.fragileOverhangCount.put(uid, Integer.valueOf(fragUsed));
			}
		}
	}

	private static void emitCollapseWarningCue(World world, int x, int y, int z, float vol) {
		world.playSoundEffect(x + 0.5D, y + 0.5D, z + 0.5D, "dig.stone", vol, 1.30F + RAND.nextFloat() * 0.25F);
		if(world instanceof WorldServer) {
			((WorldServer) world).func_147487_a("smoke", x + 0.5D, y - 0.05D, z + 0.5D, 3, 0.30D, 0.05D, 0.30D, 0.012D);
		}
	}

	private static void tickPendingCollapses(World world) {
		if(PENDING_COLLAPSES.isEmpty()) return;
		int dim = world.provider.dimensionId;
		boolean batchReleaseTick = ((world.getTotalWorldTime() & COLLAPSE_BATCH_MASK) == 0L);
		int spawnedFallingThisTick = 0;
		int warningEmittedThisTick = 0;
		List<PendingCollapse> chainToAdd = null;

		Iterator<PendingCollapse> it = PENDING_COLLAPSES.values().iterator();
		while(it.hasNext()) {
			PendingCollapse pc = it.next();
			if(pc == null || pc.dimId != dim) continue;
			if(pc.ticksLeft > 0) {
				pc.ticksLeft--;
			}

			if(pc.ticksLeft > 0) {
				if((pc.ticksLeft % 20) == 0) {
					if(!isChunkLoadedFast(world, pc.x >> 4, pc.z >> 4)
							|| (pc.chainDepth == 0
									? !isOverhangCollapseCandidate(world, pc.x, pc.y, pc.z, false, Integer.MIN_VALUE, Integer.MIN_VALUE, Integer.MIN_VALUE)
									: !isCollapsibleBlockCore(world, pc.x, pc.y, pc.z))) {
						it.remove();
						continue;
					}
					if(warningEmittedThisTick < MAX_WARNING_CUES_PER_TICK) {
						emitCollapseWarningCue(world, pc.x, pc.y, pc.z, 0.38F);
						warningEmittedThisTick++;
					}
				}
				continue;
			}

			// 合批节拍释放：非合批 tick 或本批配额已满时稍候 ≤3 tick，与邻块同帧合批坍塌以大幅减少客户端子区块重编次数
			if(!batchReleaseTick || spawnedFallingThisTick >= MAX_FALLING_SPAWN_PER_TICK) {
				continue;
			}

			it.remove();
			// 到期最终复核：根块若在 2~8s 内已被垫底或补了 >15 承重柱，则自动取消坍塌；连锁上层块仅需下方已被掏空且本身非受保护
			boolean valid = (pc.chainDepth == 0)
					? isOverhangCollapseCandidate(world, pc.x, pc.y, pc.z, false, Integer.MIN_VALUE, Integer.MIN_VALUE, Integer.MIN_VALUE)
					: (isCollapsibleBlockCore(world, pc.x, pc.y, pc.z) && world.isAirBlock(pc.x, pc.y - 1, pc.z));
			if(!valid) continue;

			// 根块坍塌时，按下方空腔跨度与本轮震级排布向上与向侧严厉连锁岩层（空腔越大/震级越高拉下越多，硬顶防无限递归）
			if(pc.allowChain && pc.chainDepth == 0 && PENDING_COLLAPSES.size() < MAX_GLOBAL_PENDING_COLLAPSES) {
				if(chainToAdd == null) chainToAdd = new ArrayList<PendingCollapse>(16);
				collectChainCollapseBlocks(world, dim, pc.x, pc.y, pc.z, pc.quakeLevel, chainToAdd);
			}

			if(executeSingleBlockCollapse(world, pc.x, pc.y, pc.z, true)) {
				spawnedFallingThisTick++;
			}
		}

		if(chainToAdd != null && !chainToAdd.isEmpty()) {
			for(int i = 0; i < chainToAdd.size(); i++) {
				if(PENDING_COLLAPSES.size() >= MAX_GLOBAL_PENDING_COLLAPSES) break;
				PendingCollapse next = chainToAdd.get(i);
				long k = packPos(next.x, next.y, next.z);
				if(!PENDING_COLLAPSES.containsKey(Long.valueOf(k))) {
					PENDING_COLLAPSES.put(Long.valueOf(k), next);
				}
			}
		}
	}

	/**
	 * 连锁扩口与连片悬空桥多米诺坍塌排布（只由根块触发一次，严格 chainDepth=1 杜绝雪崩递归）：
	 * <ul>
	 *   <li>正上方压着的可塌岩层按空腔跨度逐层拉下（2~5 层，每层延迟 +4 tick 自下而上依次砸落）；</li>
	 *   <li>同层相连的无支护悬空桥/岩顶通过零 GC 邻接 BFS 连片拉塌（单次最多追加 6~22 格，大空腔真实砸出大片塌坑，
	 *       浮空泥土桥会像多米诺骨牌一样整段崩落不留浮空碎渣）。</li>
	 * </ul>
	 */
	private static void collectChainCollapseBlocks(World world, int dim, int x, int y, int z,
			float quakeLevel, List<PendingCollapse> out) {
		int spanScore = measureCavitySpanScore(world, x, y - 1, z);
		int levelBonusLayers = (quakeLevel >= 4.0F) ? 2 : (quakeLevel >= 2.5F ? 1 : 0);
		int maxUpLayers = Math.min(7, ((spanScore >= 9) ? 5 : (spanScore >= 6 ? 4 : (spanScore >= 3 ? 3 : 2))) + levelBonusLayers);
		int baseLateral = (spanScore >= 10) ? 24 : (spanScore >= 7 ? 18 : (spanScore >= 4 ? 12 : 8));
		int lateralBudget = Math.min(38, Math.round(baseLateral * (0.85F + quakeLevel * 0.22F)));
		int maxRadius = (quakeLevel >= 3.5F || spanScore >= 8) ? 5 : 4;

		// 1) 正上方岩层自下而上逐层砸落
		for(int dy = 1; dy <= maxUpLayers; dy++) {
			int uy = y + dy;
			if(!isCollapsibleBlockCore(world, x, uy, z)) break;
			if(isSupportedByLoadPath(world, x, uy, z, x, y, z)) break;
			out.add(new PendingCollapse(dim, x, uy, z, 3 * dy, (byte) 1, false, quakeLevel));
		}

		// 2) 同层连通 BFS 扩散：沿相连的无支护悬空顶板/浮空桥逐格多米诺拉塌（连片自然、零浮空碎渣）
		int[] qx = new int[64];
		int[] qz = new int[64];
		int[] qd = new int[64];
		boolean[] vis = new boolean[121]; // 11x11 覆盖 [-5..+5]，偏移 +5
		int head = 0, tail = 0;
		qx[tail] = x; qz[tail] = z; qd[tail] = 0; tail++;
		vis[5 * 11 + 5] = true;

		int added = 0;
		while(head < tail && added < lateralBudget) {
			int cx = qx[head];
			int cz = qz[head];
			int cd = qd[head];
			head++;

			if(cd >= maxRadius) continue;
			for(int d = 0; d < 4 && added < lateralBudget; d++) {
				int nx = cx + HORIZ_DIRS[d][0];
				int nz = cz + HORIZ_DIRS[d][1];
				int rx = (nx - x) + 5;
				int rz = (nz - z) + 5;
				if(rx < 0 || rx >= 11 || rz < 0 || rz >= 11) continue;
				int vIdx = rx * 11 + rz;
				if(vis[vIdx]) continue;
				vis[vIdx] = true;

				if(!isOverhangCollapseCandidate(world, nx, y, nz, false, x, y, z)) continue;
				int stagger = 3 * (cd + 1) + RAND.nextInt(8);
				out.add(new PendingCollapse(dim, nx, y, nz, stagger, (byte) 1, false, quakeLevel));
				added++;

				// 连带拉下该格正上方 1~4 层可塌岩层（随距中心距离递减，自然形成穹顶塌坑）
				int sideUp = Math.max(1, maxUpLayers - cd - 1);
				for(int dy = 1; dy <= sideUp && added < lateralBudget; dy++) {
					if(!isCollapsibleBlockCore(world, nx, y + dy, nz)) break;
					out.add(new PendingCollapse(dim, nx, y + dy, nz, stagger + 3 * dy, (byte) 1, false, quakeLevel));
					added++;
				}

				if(tail < 64) {
					qx[tail] = nx; qz[tail] = nz; qd[tail] = cd + 1; tail++;
				}
			}
		}
	}

	/**
	 * 执行单格纯下坠实体坍塌（零 EntityItem 掉落物生成，严格同屏并发下坠实体硬上限保护）：
	 * <ul>
	 *   <li>生成原生 {@link EntityFallingBlock}（开启下坠砸伤，落地实心堆成实体块；落到不可替换的机器/管道/铁栅栏上直接消散不生成掉落物且绝不吞设备）；</li>
	 *   <li>若周边 24 格活跃下坠方块已达上限或本 tick 配额已满，直接跳过本次坍塌保留原块，绝不退化刷掉落物卡服。</li>
	 * </ul>
	 * @return true 表示成功生成了下坠方块
	 */
	@SuppressWarnings("unchecked")
	private static boolean executeSingleBlockCollapse(World world, int x, int y, int z, boolean allowEntity) {
		if(!allowEntity) return false;
		Block b = world.getBlock(x, y, z);
		if(b == null || b == Blocks.air) return false;
		int meta = world.getBlockMetadata(x, y, z);

		AxisAlignedBB box = AxisAlignedBB.getBoundingBox(
				x - 24.0D, Math.max(0.0D, y - 24.0D), z - 24.0D,
				x + 25.0D, Math.min(255.0D, y + 24.0D), z + 25.0D);
		List<EntityFallingBlock> activeFalling = world.getEntitiesWithinAABB(EntityFallingBlock.class, box);
		if(activeFalling != null && activeFalling.size() >= MAX_ACTIVE_FALLING_NEARBY) {
			return false;
		}

		world.setBlockToAir(x, y, z);
		String snd = (b.getMaterial() == Material.glass) ? "dig.glass"
				: (b.getMaterial() == Material.wood ? "dig.wood" : "dig.stone");
		world.playSoundEffect(x + 0.5D, y + 0.5D, z + 0.5D, snd, 0.85F, 0.65F + RAND.nextFloat() * 0.20F);
		if(world instanceof WorldServer) {
			((WorldServer) world).func_147487_a("smoke",
					x + 0.5D, y + 0.25D, z + 0.5D, 6, 0.35D, 0.25D, 0.35D, 0.025D);
		}

		EntityFallingBlock falling = new EntityFallingBlock(world, x + 0.5D, y + 0.5D, z + 0.5D, b, meta);
		falling.field_145812_b = 1; // 跳过 tick-0 同格自毁校验（本方法已原子清空原格）
		falling.field_145813_c = false; // 严禁生成掉落物实体防卡服；砸中空地堆实心块，砸中机器/管道/铁栅栏安全消散绝不吞设备
		falling.func_145806_a(true); // 开启真实落石砸伤（受护甲减免）
		world.spawnEntityInWorld(falling);
		return true;
	}

	@SuppressWarnings("unchecked")
	private static boolean tryDropCavernLooseRock(World world, int px, int py, int pz) {
		AxisAlignedBB box = AxisAlignedBB.getBoundingBox(
				px - 24.0D, Math.max(0.0D, py - 16.0D), pz - 24.0D,
				px + 25.0D, Math.min(255.0D, py + 16.0D), pz + 25.0D);
		List<EntityFallingBlock> activeFalling = world.getEntitiesWithinAABB(EntityFallingBlock.class, box);
		if(activeFalling != null && activeFalling.size() >= MAX_ACTIVE_FALLING_NEARBY) return false;

		for(int attempt = 0; attempt < 10; attempt++) {
			int tx = px + RAND.nextInt(17) - 8;
			int ty = py + 3 + RAND.nextInt(7);
			int tz = pz + RAND.nextInt(17) - 8;
			if(ty <= CoreboundMode.FLOOR_BEDROCK_MAX_Y + 2 || ty >= CoreboundMode.CEILING_BEDROCK_MIN_Y - 1) continue;
			if(!isChunkLoadedFast(world, tx >> 4, tz >> 4)) continue;
			if(!world.isAirBlock(tx, ty - 1, tz)) continue;
			if(isProtectedFromPhenomena(world, tx, ty, tz)) continue;
			Block b = world.getBlock(tx, ty, tz);
			if(!isNaturalSoftCoreboundRock(b)) continue;
			if(isSupportedByLoadPath(world, tx, ty, tz, Integer.MIN_VALUE, Integer.MIN_VALUE, Integer.MIN_VALUE)) continue;

			// 松落 1 块完整实体岩石直接下砸堆积（30% 夹带对应深度富矿实体块，全程零掉落物）
			int layer = CoreboundMode.getLayerAtY(ty);
			Block fallBlock = RAND.nextFloat() < 0.30F ? pickDepthRichOre(layer, RAND) : b;
			world.setBlockToAir(tx, ty, tz);
			EntityFallingBlock falling = new EntityFallingBlock(world, tx + 0.5D, ty + 0.5D, tz + 0.5D, fallBlock, 0);
			falling.field_145812_b = 1;
			falling.field_145813_c = false;
			falling.func_145806_a(true);
			world.spawnEntityInWorld(falling);
			world.playSoundEffect(tx + 0.5D, ty + 0.5D, tz + 0.5D, "dig.stone", 0.9F, 0.55F + RAND.nextFloat() * 0.15F);
			if(world instanceof WorldServer) {
				((WorldServer) world).func_147487_a("smoke", tx + 0.5D, ty + 0.1D, tz + 0.5D, 8, 0.35D, 0.2D, 0.35D, 0.02D);
			}
			return true;
		}
		return false;
	}

	private static boolean tryCrackSingleFlimsyWall(World world, int px, int py, int pz,
			EuropaCleanRoomManager.RoomBoundsView view) {
		if(view == null || view.cells == null) return false;
		int minY = Math.max(6, view.minY);
		int maxY = Math.min(249, view.maxY + 1);
		int spanY = Math.max(1, maxY - minY + 1);

		for(int attempt = 0; attempt < 36; attempt++) {
			int wx = px + RAND.nextInt(17) - 8;
			int wy = minY + RAND.nextInt(spanY);
			int wz = pz + RAND.nextInt(17) - 8;

			// 严格校验房间体素边界：目标格必须在室内体素之外、至少有一面紧贴室内空气（构成真正外墙），
			// 且另一侧接触室外非房间格（绝不误砸加固舱内的装饰/农田泥土或舱外无关建筑）
			if(view.cells.contains(wx, wy, wz)) continue;
			if(!isFlimsyCabinWall(world, wx, wy, wz)) continue;
			boolean touchesRoomInterior = false;
			boolean touchesOutside = false;
			for(int d = 0; d < ADJACENT_DIRS.length; d++) {
				int nx = wx + ADJACENT_DIRS[d][0];
				int ny = wy + ADJACENT_DIRS[d][1];
				int nz = wz + ADJACENT_DIRS[d][2];
				if(view.cells.contains(nx, ny, nz)) {
					touchesRoomInterior = true;
				} else if(ny > 1 && ny < 254 && isChunkLoadedFast(world, nx >> 4, nz >> 4) && world.isAirBlock(nx, ny, nz)) {
					touchesOutside = true;
				}
			}
			if(!touchesRoomInterior || !touchesOutside) continue;

			Block b = world.getBlock(wx, wy, wz);
			int meta = world.getBlockMetadata(wx, wy, wz);
			world.setBlockToAir(wx, wy, wz);
			b.dropBlockAsItem(world, wx, wy, wz, meta, 0);
			world.playSoundEffect(wx + 0.5D, wy + 0.5D, wz + 0.5D,
					b.getMaterial() == Material.glass ? "dig.glass" : "dig.wood", 1.0F, 0.75F);
			if(world instanceof WorldServer) {
				((WorldServer) world).func_147487_a("largesmoke", wx + 0.5D, wy + 0.5D, wz + 0.5D, 6, 0.3D, 0.3D, 0.3D, 0.02D);
			}
			return true;
		}
		return false;
	}

	@SuppressWarnings("unchecked")
	private static void spawnPostQuakeExposedOres(World world, float intensity) {
		List<EntityPlayer> players = world.playerEntities;
		if(players == null || players.isEmpty()) return;

		for(int i = 0; i < players.size(); i++) {
			EntityPlayer p = players.get(i);
			if(p == null) continue;
			int px = MathHelper.floor_double(p.posX);
			int py = MathHelper.floor_double(p.posY);
			int pz = MathHelper.floor_double(p.posZ);
			int targetCount = intensity >= 1.10F ? (2 + RAND.nextInt(3))
					: (intensity >= 0.70F ? (1 + RAND.nextInt(3)) : 1);
			int placed = 0;

			for(int attempt = 0; attempt < 28 && placed < targetCount; attempt++) {
				int tx = px + RAND.nextInt(25) - 12;
				int ty = py + RAND.nextInt(11) - 4;
				int tz = pz + RAND.nextInt(25) - 12;
				if(ty <= CoreboundMode.FLOOR_BEDROCK_MAX_Y + 1 || ty >= CoreboundMode.CEILING_BEDROCK_MIN_Y - 1) continue;
				if(!isChunkLoadedFast(world, tx >> 4, tz >> 4)) continue;
				if(isProtectedFromPhenomena(world, tx, ty, tz)) continue;
				Block b = world.getBlock(tx, ty, tz);
				if(!isNaturalSoftCoreboundRock(b)) continue;
				if(!hasAdjacentAir(world, tx, ty, tz)) continue;

				Block ore = pickDepthRichOre(CoreboundMode.getLayerAtY(ty), RAND);
				if(ore != null && ore != b) {
					world.setBlock(tx, ty, tz, ore, 0, 3);
					if(world instanceof WorldServer) {
						((WorldServer) world).func_147487_a("happyVillager", tx + 0.5D, ty + 0.5D, tz + 0.5D, 4, 0.4D, 0.4D, 0.4D, 0.02D);
					}
					placed++;
				}
			}
		}
	}

	// ---- 2. L4 外核对流热涌状态机 ----

	private static void tickUpwellingStateMachine(World world) {
		DimUpwellState st = getOrCreateUpwell(world);
		st.ticksLeft--;
		if(st.ticksLeft > 0) return;

		if(st.phase == UPWELL_CALM) {
			st.phase = UPWELL_WARN;
			st.ticksLeft = UPWELL_WARN_TICKS;
		} else if(st.phase == UPWELL_WARN) {
			st.phase = UPWELL_ACTIVE;
			st.ticksLeft = UPWELL_ACTIVE_MIN + RAND.nextInt(UPWELL_ACTIVE_MAX - UPWELL_ACTIVE_MIN + 1);
		} else {
			st.phase = UPWELL_CALM;
			st.ticksLeft = UPWELL_COOLDOWN_MIN + RAND.nextInt(UPWELL_COOLDOWN_MAX - UPWELL_COOLDOWN_MIN + 1);
			spawnPostUpwellingShoreCrystals(world);
		}
	}

	@SuppressWarnings("unchecked")
	private static void spawnPostUpwellingShoreCrystals(World world) {
		List<EntityPlayer> players = world.playerEntities;
		if(players == null || players.isEmpty()) return;

		for(int i = 0; i < players.size(); i++) {
			EntityPlayer p = players.get(i);
			if(p == null || p.posY > CoreboundMode.L4_MAX_Y + 8) continue;
			int px = MathHelper.floor_double(p.posX);
			int py = MathHelper.floor_double(p.posY);
			int pz = MathHelper.floor_double(p.posZ);
			int target = 1 + RAND.nextInt(2); // 1~2 块火山凝晶岩/应力黑曜石壳
			int placed = 0;

			for(int attempt = 0; attempt < 36 && placed < target; attempt++) {
				int tx = px + RAND.nextInt(29) - 14;
				int ty = MathHelper.clamp_int(py + RAND.nextInt(15) - 7, 6, CoreboundMode.L4_MAX_Y);
				int tz = pz + RAND.nextInt(29) - 14;
				if(!isChunkLoadedFast(world, tx >> 4, tz >> 4)) continue;
				if(isProtectedFromPhenomena(world, tx, ty, tz)) continue;
				Block b = world.getBlock(tx, ty, tz);
				if(b != CoreboundBlocks.mantle_basalt) continue;
				if(!hasAdjacentLava(world, tx, ty, tz) || !hasAdjacentAir(world, tx, ty, tz)) continue;

				Block crystal = RAND.nextFloat() < 0.65F ? CoreboundBlocks.volcanic_crystal_ore : CoreboundBlocks.stress_obsidian;
				world.setBlock(tx, ty, tz, crystal, 0, 3);
				world.playSoundEffect(tx + 0.5D, ty + 0.5D, tz + 0.5D, "random.glass", 0.7F, 0.75F + RAND.nextFloat() * 0.25F);
				if(world instanceof WorldServer) {
					((WorldServer) world).func_147487_a("flame", tx + 0.5D, ty + 0.8D, tz + 0.5D, 8, 0.35D, 0.35D, 0.35D, 0.03D);
				}
				placed++;
			}
		}
	}

	// ---- 3. 深层掘进岩爆（L2–L4） & 4. 高压瓦斯突涌（L1/L3） ----

	/** 供 {@link CoreboundEventHandler} 在方块挖掘完成时调用。 */
	public static void onNaturalBlockBroken(World world, EntityPlayer player, int x, int y, int z, Block block) {
		if(!CoreboundMode.isServerSaveActive()) return;
		if(world == null || world.isRemote || player == null || player.capabilities.isCreativeMode) return;
		if(!CoreboundMode.isCoreboundWorld(world)) return;

		// A) L1/L3 高压瓦斯突涌判定
		if(isGasPocketHostBlock(block, y)) {
			tryTriggerGasBlowout(world, player, x, y, z, block);
		}

		// B) L2–L4 深层掘进岩爆判定（Y < 175）；非地震普通掘进坍塌已移除，坍塌仅由深地构造地震触发
		if(y <= CoreboundMode.L2_MAX_Y && isNaturalSoftCoreboundRock(block)) {
			tryScheduleRockburst(world, player, x, y, z);
		}
	}

	public static boolean isGasPocketHostBlock(Block block, int y) {
		if(block == CoreboundBlocks.gas_cavity_rock) return true;
		if(block == CoreboundBlocks.vesicular_rock && y >= 175) return true;
		return block == CoreboundBlocks.graphite_shale && y >= 48 && y <= 109;
	}

	/**
	 * 确定性气囊坐标判定（使用双端一致固定盐值，不依赖 MC 1.7.10 客户端恒为 0L 的 world.getSeed()）：
	 * 确保客户端手持遥测仪/大气分析仪听到的高频漏气位与服务端真实气囊 100% 重合。
	 */
	public static boolean isDeterministicGasPocket(int x, int y, int z, Block block) {
		if(!isGasPocketHostBlock(block, y)) return false;
		long h = 0x5EEDC0DE77B19A3DL ^ (x * 341873128712L) ^ (y * 132897987541L) ^ (z * 42317861L);
		h = (h ^ (h >>> 27)) * 0x94D049BB133111EBL;
		int bucket = (int) ((h >>> 40) & 0x3FFL); // 0..1023
		if(block == CoreboundBlocks.gas_cavity_rock) return bucket < 110; // ~10.7%
		return bucket < 36; // ~3.5%
	}

	private static void tryTriggerGasBlowout(World world, EntityPlayer player, int x, int y, int z, Block block) {
		if(!isDeterministicGasPocket(x, y, z, block)) return;
		long now = world.getTotalWorldTime();
		UUID uid = player.getUniqueID();
		Long last = BLOWOUT_LAST_TICK.get(uid);
		if(last != null && now - last.longValue() < BLOWOUT_COOLDOWN) return;
		BLOWOUT_LAST_TICK.put(uid, Long.valueOf(now));

		triggerGasBlowoutAt(world, player, x, y, z);
	}

	/** 立即在指定坐标触发一次高压瓦斯突涌（亦供管理员调试命令直测）。 */
	public static void triggerGasBlowoutAt(World world, EntityPlayer player, int x, int y, int z) {
		if(world == null || world.isRemote) return;
		double cx = x + 0.5D, cy = y + 0.5D, cz = z + 0.5D;
		world.playSoundEffect(cx, cy, cz, "random.fizz", 1.2F, 0.52F + RAND.nextFloat() * 0.12F);
		if(world instanceof WorldServer) {
			((WorldServer) world).func_147487_a("cloud", cx, cy, cz, 18, 0.65D, 0.55D, 0.65D, 0.08D);
			((WorldServer) world).func_147487_a("largesmoke", cx, cy, cz, 14, 0.55D, 0.45D, 0.55D, 0.06D);
		}

		// 冲退附近玩家
		if(player != null && !player.capabilities.isCreativeMode) {
			double dx = player.posX - cx;
			double dz = player.posZ - cz;
			double dist = Math.sqrt(dx * dx + dz * dz);
			if(dist < 0.15D) { dx = 0.0D; dz = 1.0D; dist = 1.0D; }
			player.motionX += (dx / dist) * 0.85D;
			player.motionY = Math.max(player.motionY, 0.28D);
			player.motionZ += (dz / dist) * 0.85D;
			player.velocityChanged = true;
		}

		// 检测 4 格内明火/火把/岩浆或温度 >180℃ → 小规模爆破闪燃（绝不伤机器/箱子/强化块）
		boolean ignited = hasOpenFlameWithin(world, player, x, y, z, 4)
				|| CoreboundThermalEngine.queryEffectiveTempC(world, x, y, z) > CoreboundThermalEngine.AUTO_IGNITE_TEMP_C;

		if(ignited) {
			world.playSoundEffect(cx, cy, cz, "random.explode", 1.15F, 1.25F + RAND.nextFloat() * 0.15F);
			if(world instanceof WorldServer) {
				((WorldServer) world).func_147487_a("largeexplode", cx, cy, cz, 2, 0.4D, 0.4D, 0.4D, 0.0D);
				((WorldServer) world).func_147487_a("flame", cx, cy, cz, 28, 0.9D, 0.8D, 0.9D, 0.09D);
			}
			// 对半径 4.5 格内的玩家造成闪燃伤害与额外冲击（防热服/HEV 大幅减伤）
			@SuppressWarnings("unchecked")
			List<EntityPlayer> near = world.getEntitiesWithinAABB(EntityPlayer.class,
					AxisAlignedBB.getBoundingBox(cx - 4.5D, cy - 3.5D, cz - 4.5D, cx + 4.5D, cy + 3.5D, cz + 4.5D));
			for(int i = 0; i < near.size(); i++) {
				EntityPlayer np = near.get(i);
				if(np == null || np.capabilities.isCreativeMode) continue;
				boolean heatProof = ArmorUtil.checkForAsbestos(np) || EuropaSpaceCompat.hasSpaceThermalProtection(np);
				float dmg = heatProof ? 1.5F : 4.5F;
				np.attackEntityFrom(DamageSource.onFire, dmg);
				if(!heatProof) np.setFire(3);
			}
			// 小规模爆破：仅炸碎 1~2 格相邻天然软岩（严守保护白名单）
			shatterAdjacentNaturalSoftRocks(world, x, y, z, 1 + RAND.nextInt(2));
		} else {
			// 安全泄压：激活 30 秒局部高压岩气采集脉冲 + 掉 1 份煤粉/硫粉
			if(SAFE_GAS_PULSES.size() < 32) {
				SAFE_GAS_PULSES.add(new GasPulseZone(world.provider.dimensionId, x, y, z, SAFE_VENT_PULSE_TICKS));
			}
			Item bonusDust = (RAND.nextFloat() < 0.60F) ? ModItems.powder_coal : ModItems.sulfur;
			if(bonusDust != null) {
				EntityItem ei = new EntityItem(world, cx, cy, cz, new ItemStack(bonusDust, 1));
				ei.delayBeforeCanPickup = 8;
				world.spawnEntityInWorld(ei);
			}
		}
	}

	private static boolean hasOpenFlameWithin(World world, EntityPlayer player, int x, int y, int z, int radius) {
		// 检查玩家手持火把/打火石
		if(player != null && player.getHeldItem() != null) {
			Item held = player.getHeldItem().getItem();
			if(held == Item.getItemFromBlock(Blocks.torch) || held == Items.flint_and_steel || held == Items.fire_charge) {
				return true;
			}
		}
		for(int dx = -radius; dx <= radius; dx++) {
			for(int dy = -radius; dy <= radius; dy++) {
				int wy = y + dy;
				if(wy < 1 || wy > 254) continue;
				for(int dz = -radius; dz <= radius; dz++) {
					int wx = x + dx;
					int wz = z + dz;
					if(!isChunkLoadedFast(world, wx >> 4, wz >> 4)) continue;
					Block b = world.getBlock(wx, wy, wz);
					if(b == Blocks.torch || b == Blocks.fire || CoreboundBlocks.isCoreboundMoltenFluid(b)) {
						return true;
					}
				}
			}
		}
		return false;
	}

	private static void tryScheduleRockburst(World world, EntityPlayer player, int x, int y, int z) {
		long now = world.getTotalWorldTime();
		UUID uid = player.getUniqueID();
		Long last = ROCKBURST_LAST_TICK.get(uid);
		if(last != null && now - last.longValue() < ROCKBURST_COOLDOWN) return;

		int layer = CoreboundMode.getLayerAtY(y);
		float chance = (layer == 2) ? 0.035F : (layer == 3 ? 0.050F : 0.065F);
		if(RAND.nextFloat() >= chance) return;

		// 4 格半径内只要存在任意支护方块（钢脚手架 / 7 种强化金属块 / 绝热耐火砖 / 船壳）即 100% 免疫
		if(hasShoringWithin(world, x, y, z, 4)) return;

		ROCKBURST_LAST_TICK.put(uid, Long.valueOf(now));
		scheduleRockburstAt(world, x, y, z);
	}

	/** 立即预约 1.5s 后的局部岩爆（亦供管理员调试命令直测）。 */
	public static void scheduleRockburstAt(World world, int x, int y, int z) {
		if(world == null || world.isRemote || PENDING_ROCKBURSTS.size() >= 16) return;
		int layer = CoreboundMode.getLayerAtY(y);
		PENDING_ROCKBURSTS.add(new PendingRockburst(world.provider.dimensionId, x, y, z, layer, ROCKBURST_WARN_TICKS));
		world.playSoundEffect(x + 0.5D, y + 0.5D, z + 0.5D, "dig.stone", 1.1F, 1.55F);
		if(world instanceof WorldServer) {
			((WorldServer) world).func_147487_a("smoke", x + 0.5D, y + 0.5D, z + 0.5D, 10, 0.45D, 0.45D, 0.45D, 0.03D);
		}
	}

	private static void tickPendingRockbursts(World world) {
		if(PENDING_ROCKBURSTS.isEmpty()) return;
		int dim = world.provider.dimensionId;
		Iterator<PendingRockburst> it = PENDING_ROCKBURSTS.iterator();
		while(it.hasNext()) {
			PendingRockburst rb = it.next();
			if(rb.dimId != dim) continue;
			rb.ticksLeft--;
			if(rb.ticksLeft == 15) {
				world.playSoundEffect(rb.x + 0.5D, rb.y + 0.5D, rb.z + 0.5D, "dig.stone", 1.2F, 1.80F);
				if(world instanceof WorldServer) {
					((WorldServer) world).func_147487_a("largesmoke", rb.x + 0.5D, rb.y + 0.5D, rb.z + 0.5D, 8, 0.5D, 0.5D, 0.5D, 0.04D);
				}
			} else if(rb.ticksLeft <= 0) {
				it.remove();
				detonateRockburst(world, rb);
			}
		}
	}

	private static void detonateRockburst(World world, PendingRockburst rb) {
		if(!isChunkLoadedFast(world, rb.x >> 4, rb.z >> 4)) return;
		double cx = rb.x + 0.5D, cy = rb.y + 0.5D, cz = rb.z + 0.5D;
		world.playSoundEffect(cx, cy, cz, "random.explode", 0.85F, 0.72F + RAND.nextFloat() * 0.18F);
		world.playSoundEffect(cx, cy, cz, "dig.stone", 1.3F, 0.48F);
		if(world instanceof WorldServer) {
			((WorldServer) world).func_147487_a("largesmoke", cx, cy, cz, 16, 0.8D, 0.8D, 0.8D, 0.05D);
			((WorldServer) world).func_147487_a("crit", cx, cy, cz, 20, 0.9D, 0.9D, 0.9D, 0.15D);
		}

		// 局部碎片冲击：小额击退 + 护甲可减免伤害（fallingBlock 受护甲减免）
		float dmg = (rb.layer == 2) ? 3.5F : (rb.layer == 3 ? 4.5F : 5.5F);
		@SuppressWarnings("unchecked")
		List<EntityPlayer> near = world.getEntitiesWithinAABB(EntityPlayer.class,
				AxisAlignedBB.getBoundingBox(cx - 4.0D, cy - 3.5D, cz - 4.0D, cx + 4.0D, cy + 3.5D, cz + 4.0D));
		for(int i = 0; i < near.size(); i++) {
			EntityPlayer p = near.get(i);
			if(p == null || p.capabilities.isCreativeMode) continue;
			double dx = p.posX - cx;
			double dz = p.posZ - cz;
			double dist = Math.sqrt(dx * dx + dz * dz);
			if(dist < 0.15D) { dx = 0.0D; dz = 1.0D; dist = 1.0D; }
			p.motionX += (dx / dist) * 0.65D;
			p.motionY = Math.max(p.motionY, 0.24D);
			p.motionZ += (dz / dist) * 0.65D;
			p.velocityChanged = true;
			p.attackEntityFrom(DamageSource.fallingBlock, dmg);
		}

		// 崩开周边 1~2 格天然软岩，并在新暴露的围岩面上析出 1~3 块对应深度富矿
		shatterAdjacentNaturalSoftRocks(world, rb.x, rb.y, rb.z, 1 + RAND.nextInt(2));
		int oreGoal = 1 + RAND.nextInt(3);
		int placed = 0;
		for(int attempt = 0; attempt < 20 && placed < oreGoal; attempt++) {
			int ox = rb.x + RAND.nextInt(5) - 2;
			int oy = rb.y + RAND.nextInt(5) - 2;
			int oz = rb.z + RAND.nextInt(5) - 2;
			if(isProtectedFromPhenomena(world, ox, oy, oz)) continue;
			Block b = world.getBlock(ox, oy, oz);
			if(!isNaturalSoftCoreboundRock(b)) continue;
			if(!hasAdjacentAir(world, ox, oy, oz)) continue;
			Block ore = pickDepthRichOre(rb.layer, RAND);
			if(ore != null && ore != b) {
				world.setBlock(ox, oy, oz, ore, 0, 3);
				placed++;
			}
		}
	}

	private static void shatterAdjacentNaturalSoftRocks(World world, int cx, int cy, int cz, int count) {
		int broken = 0;
		for(int attempt = 0; attempt < 16 && broken < count; attempt++) {
			int tx = cx + RAND.nextInt(3) - 1;
			int ty = cy + RAND.nextInt(3) - 1;
			int tz = cz + RAND.nextInt(3) - 1;
			if(tx == cx && ty == cy && tz == cz) continue;
			if(isProtectedFromPhenomena(world, tx, ty, tz)) continue;
			Block b = world.getBlock(tx, ty, tz);
			if(!isNaturalSoftCoreboundRock(b)) continue;
			int meta = world.getBlockMetadata(tx, ty, tz);
			world.setBlockToAir(tx, ty, tz);
			b.dropBlockAsItem(world, tx, ty, tz, meta, 0);
			broken++;
		}
	}

	private static void tickSafeGasPulses() {
		if(SAFE_GAS_PULSES.isEmpty()) return;
		Iterator<GasPulseZone> it = SAFE_GAS_PULSES.iterator();
		while(it.hasNext()) {
			GasPulseZone z = it.next();
			z.ticksLeft--;
			if(z.ticksLeft <= 0) it.remove();
		}
	}

	// ---- 5. L2 超临界热液黑烟囱确定性间歇喷发（零 TE，双端一致） ----

	/**
	 * 基于世界时间与水平坐标的确定性黑烟囱喷发状态机（客户端粒子与服务端伤害/析出 100% 同步，零 TE）：
	 * <ul>
	 *   <li>每个烟囱周期 46~61 秒，前 3 秒嘶鸣前兆（{@link #VENT_PRELUDE}），随后 8 秒垂直高压喷发（{@link #VENT_ERUPTING}），其余时间静息；</li>
	 *   <li>返回 {@link #VENT_IDLE} / {@link #VENT_PRELUDE} / {@link #VENT_ERUPTING}。</li>
	 * </ul>
	 */
	public static int getVentEruptionPhase(long worldTime, int x, int z) {
		long sec = worldTime / 20L;
		int h = (x * 73856093) ^ (z * 19349663);
		int cycleLen = 46 + (Math.abs(h) & 15); // 46..61 秒
		int offset = Math.abs(h >>> 4) % cycleLen;
		int pos = (int) ((sec + offset) % cycleLen);
		if(pos < 3) return VENT_PRELUDE;
		if(pos < 11) return VENT_ERUPTING;
		return VENT_IDLE;
	}

	/** 返回当前喷发周期编号（用于每次喷发结束最多析出一次矿粉）。 */
	public static long getVentCycleIndex(long worldTime, int x, int z) {
		long sec = worldTime / 20L;
		int h = (x * 73856093) ^ (z * 19349663);
		int cycleLen = 46 + (Math.abs(h) & 15);
		int offset = Math.abs(h >>> 4) % cycleLen;
		return (sec + offset) / cycleLen;
	}

	/** 烟囱正上方被实心方块（强化金属块/绝热耐火砖/机器等）封堵时即压死封口，不喷发。 */
	public static boolean isVentCapped(World world, int x, int y, int z) {
		if(world == null || y >= 254) return true;
		Block above = world.getBlock(x, y + 1, z);
		if(above == null || above == Blocks.air) return false;
		if(world.getTileEntity(x, y + 1, z) != null) return true;
		return above.getMaterial().isSolid();
	}

	/** 玩家正下方 1~10 格直列检测（每名 L2 玩家仅 O(10) 开销）：命中正在喷发的敞口黑烟囱时强灼伤 + 向上击飞。 */
	@SuppressWarnings("unchecked")
	private static void tickVentPlumeHazards(World world, long wt) {
		List<EntityPlayer> players = world.playerEntities;
		if(players == null || players.isEmpty()) return;

		for(int i = 0; i < players.size(); i++) {
			EntityPlayer p = players.get(i);
			if(p == null || !p.isEntityAlive()) continue;
			if(p.posY < 98.0D || p.posY > 186.0D) continue; // 仅 L2 周边

			int px = MathHelper.floor_double(p.posX);
			int py = MathHelper.floor_double(p.posY);
			int pz = MathHelper.floor_double(p.posZ);

			for(int dy = 1; dy <= 10; dy++) {
				int vy = py - dy;
				if(vy <= 5) break;
				Block b = world.getBlock(px, vy, pz);
				if(b == CoreboundBlocks.supercritical_vent) {
					if(!isVentCapped(world, px, vy, pz) && getVentEruptionPhase(wt, px, pz) == VENT_ERUPTING) {
						if(!p.capabilities.isCreativeMode) {
							p.motionY = Math.max(p.motionY, 0.56D);
							p.fallDistance = 0.0F;
							p.velocityChanged = true;
							// 外层在 (wt % 5 == 2) 调度，此处判断 (wt % 10 == 2) 精确达成每 0.5 秒一次烫伤与嘶鸣
							if((wt % 10L) == 2L) {
								boolean heatProof = ArmorUtil.checkForAsbestos(p) || EuropaSpaceCompat.hasSpaceThermalProtection(p);
								float dmg = heatProof ? 0.5F : (ArmorUtil.checkForHazmat(p) ? 1.5F : 3.0F);
								p.attackEntityFrom(DamageSource.onFire, dmg);
								world.playSoundAtEntity(p, "random.fizz", 0.7F, 1.35F);
							}
						}
					}
					break;
				}
				if(b != Blocks.air && b.getMaterial().isSolid()) {
					break; // 中间有实体阻挡，喷柱被截断
				}
			}
		}
	}

	/** 玩家在 L2 附近活动时，敞口黑烟囱在每次喷发收尾瞬间于周边定量析出 1~2 份热液矿粉（严格实体上限防卡服）。 */
	@SuppressWarnings("unchecked")
	private static void tickVentPrecipitateCondensation(World world, long wt) {
		List<EntityPlayer> players = world.playerEntities;
		if(players == null || players.isEmpty()) return;

		for(int i = 0; i < players.size(); i++) {
			EntityPlayer p = players.get(i);
			if(p == null || p.posY < 102.0D || p.posY > 182.0D) continue;
			int px = MathHelper.floor_double(p.posX);
			int py = MathHelper.floor_double(p.posY);
			int pz = MathHelper.floor_double(p.posZ);

			for(int dx = -10; dx <= 10; dx++) {
				for(int dz = -10; dz <= 10; dz++) {
					int vx = px + dx;
					int vz = pz + dz;
					// 先按水平坐标零成本过滤：只检查正处于喷发结束前 1 秒的坐标列
					int h = (vx * 73856093) ^ (vz * 19349663);
					int cycleLen = 46 + (Math.abs(h) & 15);
					int offset = Math.abs(h >>> 4) % cycleLen;
					int pos = (int) (((wt / 20L) + offset) % cycleLen);
					if(pos != 10) continue; // 精准命中喷发最后 1 秒，剪掉 98% 方块读取！

					if(!isChunkLoadedFast(world, vx >> 4, vz >> 4)) continue;
					for(int dy = -5; dy <= 5; dy++) {
						int vy = py + dy;
						if(vy < 100 || vy > 180) continue;
						if(world.getBlock(vx, vy, vz) != CoreboundBlocks.supercritical_vent) continue;
						if(isVentCapped(world, vx, vy, vz)) continue;

						long key = (((long) (vx & 0x3FFFFFF)) << 38) | (((long) (vy & 0xFFF)) << 26) | ((long) (vz & 0x3FFFFFF));
						long cycleId = getVentCycleIndex(wt, vx, vz);
						Long prev = VENT_LAST_DROP_CYCLE.get(Long.valueOf(key));
						if(prev != null && prev.longValue() == cycleId) continue;
						if(VENT_LAST_DROP_CYCLE.size() > 256) VENT_LAST_DROP_CYCLE.clear();
						VENT_LAST_DROP_CYCLE.put(Long.valueOf(key), Long.valueOf(cycleId));

						// 周边 6 格掉落物上限保护（>=12 直接跳过，彻底防挂机刷物品卡服）
						AxisAlignedBB box = AxisAlignedBB.getBoundingBox(
								vx - 6.0D, vy - 3.0D, vz - 6.0D, vx + 7.0D, vy + 6.0D, vz + 7.0D);
						List<EntityItem> nearbyItems = world.getEntitiesWithinAABB(EntityItem.class, box);
						if(nearbyItems != null && nearbyItems.size() >= 12) continue;

						int drops = 1 + RAND.nextInt(2);
						for(int d = 0; d < drops; d++) {
							Item item = pickVentPrecipitateItem();
							if(item == null) continue;
							EntityItem ei = new EntityItem(world,
									vx + 0.5D + (RAND.nextDouble() - 0.5D) * 0.6D,
									vy + 1.25D,
									vz + 0.5D + (RAND.nextDouble() - 0.5D) * 0.6D,
									new ItemStack(item, 1));
							ei.motionX = (RAND.nextDouble() - 0.5D) * 0.16D;
							ei.motionY = 0.22D + RAND.nextDouble() * 0.10D;
							ei.motionZ = (RAND.nextDouble() - 0.5D) * 0.16D;
							ei.delayBeforeCanPickup = 12;
							world.spawnEntityInWorld(ei);
						}
					}
				}
			}
		}
	}

	private static Item pickVentPrecipitateItem() {
		float r = RAND.nextFloat();
		if(r < 0.55F && CoreboundBlocks.vent_precipitate != null) return CoreboundBlocks.vent_precipitate;
		if(r < 0.80F && ModItems.sulfur != null) return ModItems.sulfur;
		return CoreboundBlocks.sublimate_dust != null ? CoreboundBlocks.sublimate_dust : CoreboundBlocks.vent_precipitate;
	}

	// =========================================================================
	// 几何辅助函数
	// =========================================================================

	public static boolean hasShoringWithin(World world, int x, int y, int z, int radius) {
		for(int dx = -radius; dx <= radius; dx++) {
			for(int dy = -radius; dy <= radius; dy++) {
				int wy = y + dy;
				if(wy < 1 || wy > 254) continue;
				for(int dz = -radius; dz <= radius; dz++) {
					int wx = x + dx;
					int wz = z + dz;
					if(!isChunkLoadedFast(world, wx >> 4, wz >> 4)) continue;
					if(isShoringBlock(world.getBlock(wx, wy, wz))) {
						return true;
					}
				}
			}
		}
		return false;
	}

	private static final int[][] ADJACENT_DIRS = new int[][] {
		{ 1, 0, 0 }, { -1, 0, 0 }, { 0, 1, 0 }, { 0, -1, 0 }, { 0, 0, 1 }, { 0, 0, -1 }
	};

	private static boolean hasAdjacentAir(World world, int x, int y, int z) {
		for(int i = 0; i < ADJACENT_DIRS.length; i++) {
			int nx = x + ADJACENT_DIRS[i][0];
			int ny = y + ADJACENT_DIRS[i][1];
			int nz = z + ADJACENT_DIRS[i][2];
			if(ny < 1 || ny > 254) continue;
			if(!isChunkLoadedFast(world, nx >> 4, nz >> 4)) continue;
			if(world.isAirBlock(nx, ny, nz)) return true;
		}
		return false;
	}

	private static boolean hasAdjacentLava(World world, int x, int y, int z) {
		for(int i = 0; i < ADJACENT_DIRS.length; i++) {
			int nx = x + ADJACENT_DIRS[i][0];
			int ny = y + ADJACENT_DIRS[i][1];
			int nz = z + ADJACENT_DIRS[i][2];
			if(ny < 1 || ny > 254) continue;
			if(!isChunkLoadedFast(world, nx >> 4, nz >> 4)) continue;
			Block b = world.getBlock(nx, ny, nz);
			if(CoreboundBlocks.isCoreboundMoltenFluid(b)) return true;
		}
		return false;
	}

	private static boolean isChunkLoadedFast(World world, int cx, int cz) {
		if(world instanceof WorldServer) {
			return ((WorldServer) world).theChunkProviderServer.chunkExists(cx, cz);
		}
		return world.blockExists(cx << 4, 64, cz << 4);
	}
}
