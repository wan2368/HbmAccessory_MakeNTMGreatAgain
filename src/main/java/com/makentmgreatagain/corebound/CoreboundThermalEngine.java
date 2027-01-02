package com.makentmgreatagain.corebound;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Set;

import com.hbm.blocks.BlockDummyable;
import com.hbm.inventory.fluid.Fluids;
import com.hbm.tileentity.machine.TileEntityCondenser;
import com.hbm.tileentity.machine.TileEntityCrucible;
import com.hbm.tileentity.machine.TileEntityDiFurnace;
import com.hbm.tileentity.machine.TileEntityElectrolyser;
import com.hbm.tileentity.machine.TileEntityFireboxBase;
import com.hbm.tileentity.machine.TileEntityFurnaceBrick;
import com.hbm.tileentity.machine.TileEntityFurnaceCombination;
import com.hbm.tileentity.machine.TileEntityFurnaceIron;
import com.hbm.tileentity.machine.TileEntityMachineArcFurnaceLarge;
import com.hbm.tileentity.machine.TileEntityMachineArcWelder;
import com.hbm.tileentity.machine.TileEntityMachineAssemblyFactory;
import com.hbm.tileentity.machine.TileEntityMachineAssemblyMachine;
import com.hbm.tileentity.machine.TileEntityMachineCentrifuge;
import com.hbm.tileentity.machine.TileEntityMachineChemicalFactory;
import com.hbm.tileentity.machine.TileEntityMachineChemicalPlant;
import com.hbm.tileentity.machine.TileEntityMachineCrystallizer;
import com.hbm.tileentity.machine.TileEntityMachineElectricFurnace;
import com.hbm.tileentity.machine.TileEntityMachineGasCent;
import com.hbm.tileentity.machine.TileEntityMachineMixer;
import com.hbm.tileentity.machine.TileEntityMachinePUREX;
import com.hbm.tileentity.machine.TileEntityMachinePrecAss;
import com.hbm.tileentity.machine.TileEntityMachineRotaryFurnace;
import com.hbm.tileentity.machine.TileEntityMachineSolderingStation;
import com.hbm.tileentity.machine.storage.TileEntityBatteryBase;
import com.hbm.tileentity.machine.storage.TileEntityBatterySocket;
import com.hbm.tileentity.machine.storage.TileEntityMachineBattery;
import com.makentmgreatagain.europa.EuropaCleanRoomManager;
import com.makentmgreatagain.europa.EuropaRoomAtmosphere;
import com.makentmgreatagain.tileentity.TileEntityAcidOreWasher;
import com.makentmgreatagain.tileentity.TileEntityAdvancedAutocrafter;
import com.makentmgreatagain.tileentity.TileEntityElectrolyzerReborn;
import com.makentmgreatagain.tileentity.TileEntityLargeCatalyticChemicalFactory;
import com.makentmgreatagain.tileentity.TileEntityLargeCentrifuge;

import net.minecraft.block.Block;
import net.minecraft.block.BlockDoor;
import net.minecraft.block.BlockTrapDoor;
import net.minecraft.block.material.Material;
import net.minecraft.entity.item.EntityItem;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.init.Blocks;
import net.minecraft.init.Items;
import net.minecraft.item.ItemFood;
import net.minecraft.item.ItemStack;
import net.minecraft.item.crafting.FurnaceRecipes;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.tileentity.TileEntityFurnace;
import net.minecraft.util.AxisAlignedBB;
import net.minecraft.util.DamageSource;
import net.minecraft.util.MathHelper;
import net.minecraft.util.MovingObjectPosition;
import net.minecraft.util.Vec3;
import net.minecraft.world.World;
import net.minecraft.world.WorldServer;
import net.minecraft.world.chunk.Chunk;

/**
 * 「地心失联：落日七号（Corebound）」专属热力学环境与机器热效应引擎。
 *
 * <p>严格隔离与性能承诺：
 * <ul>
 *   <li>三道隔离闸：仅在 {@link CoreboundMode#isServerSaveActive()} 且 {@link CoreboundMode#isCoreboundWorld(World)} 为真时运行，
 *       普通存档、欧罗巴存档、航天版非落日维度零触碰、0.000 ms 开销；</li>
 *   <li>零全服扫描：每 10 tick 仅遍历在线玩家周围 ≤4 区块的 {@link Chunk#chunkTileEntityMap}，白名单秒滤管道/箱子/装饰块；</li>
 *   <li>三档精密机热阈（无烧毁破坏）：<b>80°C 起降效</b>、<b>150°C 过热安全停机</b>、<b>220°C 彻底过热锁定</b>（停机并切断电力/流体/自动化物品接口，仅保留玩家手动取放，降温自动恢复）；</li>
 *   <li>冶金/热工炉窑地热红利：环境 ≥100°C 时提供 +15% ~ +35% 预热提速与燃料延燃红利。</li>
 * </ul></p>
 */
public final class CoreboundThermalEngine {

	public static final float DERATE_TEMP_C       = 80.0F;
	public static final float OVERHEAT_PAUSE_C    = 150.0F;
	public static final float OVERHEAT_LOCK_C     = 220.0F;
	public static final float GEOTHERMAL_BONUS_C  = 100.0F;
	public static final float AUTO_IGNITE_TEMP_C  = 180.0F;
	public static final float TNT_COOKOFF_TEMP_C  = 220.0F;
	public static final float FLOOR_COOK_TEMP_C   = 150.0F;
	public static final float WATER_BOIL_TEMP_C   = 100.0F;
	public static final float FREEZE_TEMP_C       = 0.5F;
	public static final float ICE_MELT_TEMP_C     = 30.0F;
	public static final float CROP_SLOW_TEMP_C    = 45.0F;
	public static final float CROP_WITHER_TEMP_C  = 65.0F;

	private static final byte WATCH_ICE_MELT       = 1;
	private static final byte WATCH_FLAMMABLE_CHAR = 2;
	private static final byte WATCH_TNT_COOKOFF    = 3;

	private static final class HotWatchEntry {
		final int dimId;
		final int x, y, z;
		final byte kind;
		int halfSecondsLeft;

		HotWatchEntry(int dimId, int x, int y, int z, byte kind, int halfSecondsLeft) {
			this.dimId = dimId;
			this.x = x;
			this.y = y;
			this.z = z;
			this.kind = kind;
			this.halfSecondsLeft = halfSecondsLeft;
		}
	}

	private static final class ColdBlockEntry {
		final int dimId;
		final int x, y, z;
		final byte kind; // 1=干冰块, 2=浮冰, 3=冰
		final float maxBudget;
		float remainingBudget;

		ColdBlockEntry(int dimId, int x, int y, int z, byte kind, float maxBudget) {
			this.dimId = dimId;
			this.x = x;
			this.y = y;
			this.z = z;
			this.kind = kind;
			this.maxBudget = maxBudget;
			this.remainingBudget = maxBudget;
		}
	}

	private static final class LocalCoolerEntry {
		final int dimId;
		final int x, y, z;
		boolean indoor;
		float targetRadius;
		float currentRadius;
		float targetCoolingC;
		float currentCoolingC;
		float minFloorTempC;
		long expireTick;

		LocalCoolerEntry(int dimId, int x, int y, int z, boolean indoor, float targetRadius,
				float targetCoolingC, float minFloorTempC, long expireTick) {
			this.dimId = dimId;
			this.x = x;
			this.y = y;
			this.z = z;
			this.indoor = indoor;
			this.targetRadius = targetRadius;
			this.currentRadius = Math.min(targetRadius, 2.5F);
			this.targetCoolingC = targetCoolingC;
			this.currentCoolingC = targetCoolingC * 0.25F;
			this.minFloorTempC = minFloorTempC;
			this.expireTick = expireTick;
		}
	}

	/** 区块级活跃热源轻量快照（TTL=20 tick），将密集区热辐射查询从 O(N^2) 压到 O(H)，彻底杜绝同区块堆机器掉 TPS。 */
	private static final class ChunkHeatSnapshot {
		long tick;
		int count;
		final int[] xs = new int[48];
		final int[] ys = new int[48];
		final int[] zs = new int[48];
		final float[] hus = new float[48];
	}

	/** 未密闭小/中腔体（≤1200 格）内活跃热源的慢速蓄热追踪条目（大洞穴/开阔地判定为 -1 直接散热，不蓄热）。 */
	private static final class UnsealedHeatEntry {
		final int dimId;
		final int x, y, z;
		int cavityVol; // >0 半封闭腔容积；<=0 开阔空气直接散热
		float radius;
		float radiusSq;
		float currentDeltaC;
		float targetDeltaC;
		long lastMeasureTick;
		long expireTick;

		UnsealedHeatEntry(int dimId, int x, int y, int z) {
			this.dimId = dimId;
			this.x = x;
			this.y = y;
			this.z = z;
			this.cavityVol = -1;
			this.lastMeasureTick = Long.MIN_VALUE;
		}
	}

	private static final int MAX_UNSEALED_CAVITY_VOL = 1200;
	private static final long UNSEALED_REMEASURE_TICKS = 100L; // 每 5 秒错峰复测一次非密闭空间大小
	private static final long UNSEALED_EXPIRE_TICKS = 120L;    // 停机/离开 6 秒后平滑衰减移除

	/** 按区块分桶记录 ≥150°C 停机与 ≥220°C 锁死机器坐标（防玩家走出 4 区块或挂区块加载器时逃课解锁；区块卸载即清）。 */
	private static final Map<Long, Set<Long>> PAUSED_BY_CHUNK = new HashMap<Long, Set<Long>>();
	private static final Map<Long, Set<Long>> LOCKED_BY_CHUNK = new HashMap<Long, Set<Long>>();
	/** 供 ASM Hook O(1) 无锁快查的扁平快照（仅在分桶内容变化时重建，零常态 GC）。 */
	private static volatile Set<Long> OVERHEAT_PAUSED_POS = java.util.Collections.emptySet();
	private static volatile Set<Long> OVERHEAT_LOCKED_POS = java.util.Collections.emptySet();
	/** 轻量高温方块交互观察队列（冰块融化 / 易燃物阴燃碳化 / 炸药高温热敏失稳；上限 64 条，零全图扫描）。 */
	private static final List<HotWatchEntry> HOT_WATCH_BLOCKS = new ArrayList<HotWatchEntry>();
	/** 室内消耗型相变冷源追踪表（干冰块 / 冰 / 浮冰，上限 256 条，零房间全扫描开销）。 */
	private static final Map<Long, ColdBlockEntry> INDOOR_COLD_BLOCKS = new HashMap<Long, ColdBlockEntry>();
	/** 室外/室内局地主动制冷冷羽表（支持平滑扩散半径与渐变强度，上限 128 台，停机自动渐弱移除）。 */
	private static final Map<Long, LocalCoolerEntry> LOCAL_COOLERS = new HashMap<Long, LocalCoolerEntry>();
	/** 非密闭小腔体活跃热源追踪表（上限 128 台，每 5 秒错峰测容，按容积慢速蓄热）。 */
	private static final Map<Long, UnsealedHeatEntry> UNSEALED_CAVITY_HEAT = new HashMap<Long, UnsealedHeatEntry>();
	/** 按区块缓存活跃热源坐标与热负荷（区块卸载即清，杜绝密集工厂区 O(N^2) 扫描）。 */
	private static final Map<Long, ChunkHeatSnapshot> CHUNK_HEAT_CACHE = new HashMap<Long, ChunkHeatSnapshot>();
	/** 零 GC 复用热循环容器（仅在服务端主线程 tickWorldMachines 内复用，每轮 clear）。 */
	private static final Set<Long> REUSED_VISITED_CHUNKS = new HashSet<Long>(64);
	private static final Map<Long, Float> REUSED_HOTSPOT_CACHE = new HashMap<Long, Float>(64);
	private static final List<Chunk> REUSED_ACTIVE_CHUNKS = new ArrayList<Chunk>(32);
	private static final List<Long> REUSED_ACTIVE_CHUNK_KEYS = new ArrayList<Long>(32);
	/** 活跃期降效周期奇偶标记。 */
	private static int cycleCount = 0;

	private CoreboundThermalEngine() {}

	public static void clearAll() {
		PAUSED_BY_CHUNK.clear();
		LOCKED_BY_CHUNK.clear();
		OVERHEAT_PAUSED_POS = java.util.Collections.emptySet();
		OVERHEAT_LOCKED_POS = java.util.Collections.emptySet();
		HOT_WATCH_BLOCKS.clear();
		INDOOR_COLD_BLOCKS.clear();
		LOCAL_COOLERS.clear();
		UNSEALED_CAVITY_HEAT.clear();
		CHUNK_HEAT_CACHE.clear();
		REUSED_VISITED_CHUNKS.clear();
		REUSED_HOTSPOT_CACHE.clear();
		REUSED_ACTIVE_CHUNKS.clear();
		REUSED_ACTIVE_CHUNK_KEYS.clear();
		cycleCount = 0;
	}

	public static void clearDimension(int dimId) {
		// 仅保留简单清空策略（落日七号仅激活 dim=0）
		if(dimId == 0) {
			PAUSED_BY_CHUNK.clear();
			LOCKED_BY_CHUNK.clear();
			OVERHEAT_PAUSED_POS = java.util.Collections.emptySet();
			OVERHEAT_LOCKED_POS = java.util.Collections.emptySet();
			HOT_WATCH_BLOCKS.clear();
			INDOOR_COLD_BLOCKS.clear();
			LOCAL_COOLERS.clear();
			UNSEALED_CAVITY_HEAT.clear();
			CHUNK_HEAT_CACHE.clear();
		}
	}

	/** 区块卸载回调：立即清理已卸载区块的过热、热源缓存、半封闭热源、相变冷块与局地冷羽，杜绝内存泄漏与 512 上限饱和。 */
	public static void onChunkUnload(int dimId, int cx, int cz) {
		if(dimId != 0) return;
		Long cKey = Long.valueOf(packChunk(cx, cz));
		CHUNK_HEAT_CACHE.remove(cKey);
		if(!UNSEALED_CAVITY_HEAT.isEmpty()) {
			Iterator<UnsealedHeatEntry> it = UNSEALED_CAVITY_HEAT.values().iterator();
			while(it.hasNext()) {
				UnsealedHeatEntry e = it.next();
				if(e == null || ((e.x >> 4) == cx && (e.z >> 4) == cz)) {
					it.remove();
				}
			}
		}
		if(!INDOOR_COLD_BLOCKS.isEmpty()) {
			Iterator<ColdBlockEntry> it = INDOOR_COLD_BLOCKS.values().iterator();
			while(it.hasNext()) {
				ColdBlockEntry e = it.next();
				if(e == null || (e.dimId == dimId && (e.x >> 4) == cx && (e.z >> 4) == cz)) {
					it.remove();
				}
			}
		}
		if(!LOCAL_COOLERS.isEmpty()) {
			Iterator<LocalCoolerEntry> it = LOCAL_COOLERS.values().iterator();
			while(it.hasNext()) {
				LocalCoolerEntry e = it.next();
				if(e == null || (e.dimId == dimId && (e.x >> 4) == cx && (e.z >> 4) == cz)) {
					it.remove();
				}
			}
		}
		if(PAUSED_BY_CHUNK.isEmpty() && LOCKED_BY_CHUNK.isEmpty()) return;
		boolean changed = false;
		if(PAUSED_BY_CHUNK.remove(cKey) != null) changed = true;
		if(LOCKED_BY_CHUNK.remove(cKey) != null) changed = true;
		if(changed) rebuildOverheatSnapshots();
	}

	private static long packChunk(int cx, int cz) {
		return (((long) cx) << 32) | (cz & 0xFFFFFFFFL);
	}

	private static int unpackX(long pk) {
		return (int) ((pk << 0) >> 38);
	}

	private static int unpackY(long pk) {
		return (int) ((pk >> 26) & 0xFFFL);
	}

	private static int unpackZ(long pk) {
		return (int) ((pk << 38) >> 38);
	}

	private static void rebuildOverheatSnapshots() {
		if(PAUSED_BY_CHUNK.isEmpty()) {
			OVERHEAT_PAUSED_POS = java.util.Collections.emptySet();
		} else {
			Set<Long> flat = new HashSet<Long>();
			for(Set<Long> s : PAUSED_BY_CHUNK.values()) {
				if(s != null) flat.addAll(s);
			}
			OVERHEAT_PAUSED_POS = flat.isEmpty() ? java.util.Collections.<Long>emptySet() : flat;
		}
		if(LOCKED_BY_CHUNK.isEmpty()) {
			OVERHEAT_LOCKED_POS = java.util.Collections.emptySet();
		} else {
			Set<Long> flat = new HashSet<Long>();
			for(Set<Long> s : LOCKED_BY_CHUNK.values()) {
				if(s != null) flat.addAll(s);
			}
			OVERHEAT_LOCKED_POS = flat.isEmpty() ? java.util.Collections.<Long>emptySet() : flat;
		}
	}

	private static boolean updateChunkBucket(Map<Long, Set<Long>> map, Long cKey, Set<Long> nextSet) {
		Set<Long> prev = map.get(cKey);
		if(nextSet == null || nextSet.isEmpty()) {
			if(prev != null) {
				map.remove(cKey);
				return true;
			}
			return false;
		}
		if(prev != null && prev.equals(nextSet)) return false;
		map.put(cKey, nextSet);
		return true;
	}

	/** O(1) 快筛：当前世界是否存在至少一台 ≥220°C 过热锁定机器。 */
	public static boolean hasAnyOverheatLocked() {
		return !OVERHEAT_LOCKED_POS.isEmpty();
	}

	/** O(1) 查询指定核心 TE 是否处于 ≥150°C 过热停机态（含 ≥220°C 锁定态）。 */
	public static boolean isMachineOverheatPaused(TileEntity te) {
		if(!CoreboundMode.isServerSaveActive() || te == null || te.getWorldObj() == null || te.getWorldObj().isRemote) return false;
		Set<Long> set = OVERHEAT_PAUSED_POS;
		if(set.isEmpty() || !CoreboundMode.isCoreboundWorld(te.getWorldObj())) return false;
		return set.contains(Long.valueOf(packPos(te.xCoord, te.yCoord, te.zCoord)));
	}

	/** O(1) 查询指定核心 TE 是否处于 ≥220°C 彻底过热锁定态（已切断电/液/自动化物品接口）。 */
	public static boolean isMachineOverheatLocked(TileEntity te) {
		if(!CoreboundMode.isServerSaveActive() || te == null || te.getWorldObj() == null || te.getWorldObj().isRemote) return false;
		Set<Long> set = OVERHEAT_LOCKED_POS;
		if(set.isEmpty() || !CoreboundMode.isCoreboundWorld(te.getWorldObj())) return false;
		return set.contains(Long.valueOf(packPos(te.xCoord, te.yCoord, te.zCoord)));
	}

	private static long packPos(int x, int y, int z) {
		return (((long) (x & 0x3FFFFFF)) << 38) | (((long) (y & 0xFFF)) << 26) | ((long) (z & 0x3FFFFFF));
	}

	// =========================================================================
	// 1. 室外综合环境温度（深度基底 + 外核地磁暴热浪 + 局地岩浆/黑烟囱/熔渣热辐射）
	// =========================================================================

	/**
	 * 计算指定坐标处的纯地质室外环境基准温度（°C，不含非密闭机器辐射，专供密闭舱外壁隔热计算避免重复计热）：
	 * <ul>
	 *   <li>纵深基底温梯（L1 38~62 / L2 62~125 / L3 125~245 / L4 245~520°C）；</li>
	 *   <li>外核地磁暴活跃期焦耳热浪（L2 +10 / L3 +30 / L4 +55°C）与 L4 对流热涌（+45°C）；</li>
	 *   <li>周边 6 格内岩浆海/超临界黑烟囱/炽热熔渣的局地热辐射叠加（最高 +75°C，零强制加载区块）。</li>
	 * </ul>
	 */
	public static float computeBaseOutdoorTempC(World world, int x, int y, int z) {
		float base = CoreboundEnvironmentManager.computeOutdoorTempC(y)
				+ CoreboundEnvironmentManager.computeHorizontalThermalAnomalyC(x, y, z);
		if(base < 20.0F) base = 20.0F;
		if(world == null) return base;

		// 地磁暴活跃期深层涡流热浪 + L4 外核对流热涌（仅 L4 额外 +45°C）
		if(!world.isRemote) {
			int layer = CoreboundMode.getLayerAtY(y);
			if(CoreboundEnvironmentManager.getStormPhase(world) == CoreboundEnvironmentManager.STORM_ACTIVE) {
				if(layer == 4) base += 55.0F;
				else if(layer == 3) base += 30.0F;
				else if(layer == 2) base += 10.0F;
			}
			if(layer == 4 && CoreboundPhenomenaManager.getUpwellingPhase(world) == CoreboundPhenomenaManager.UPWELL_ACTIVE) {
				base += 45.0F;
			}
		}

		// 轻量 19 点交叉热点抽样（距自身 2~6 格，仅查已加载区块，单次开销 < 2 微秒）
		float hotspot = sampleLocalHotspotBonus(world, x, y, z);
		float combined = base + hotspot;

		// 室外局地主动制冷气泡（O(k) 轻量线性衰减扣减，最低不破 16°C）
		if(!world.isRemote && !LOCAL_COOLERS.isEmpty()) {
			float cool = sampleOutdoorCoolerReduction(world, x, y, z);
			if(cool > 0.0F && combined > 16.0F) {
				combined = Math.max(16.0F, combined - cool);
			}
		}
		return combined;
	}

	/**
	 * 计算非密闭区域指定坐标处的综合真实温度（°C）：
	 * 地质基准温 + 半封闭小腔体慢速蓄热（≤1200 格） + 开阔地热源机器周围 1~2 格近距辐射（大洞穴自动向空气散热）。
	 */
	public static float computeLocalOutdoorTempC(World world, int x, int y, int z) {
		float combined = computeBaseOutdoorTempC(world, x, y, z);
		if(world == null) return combined;

		float cavityHeat = (!world.isRemote && !UNSEALED_CAVITY_HEAT.isEmpty())
				? sampleUnsealedCavityHeatC(world, x, y, z) : 0.0F;
		float nearRad = sampleNearbyMachineRadiation(world, x, y, z);
		if(cavityHeat > 0.0F || nearRad > 0.0F) {
			// 半封闭腔内避免与自身近距辐射双倍叠加，开阔区（cavityHeat=0）则完整保留 1~2 格近距余热
			float extra = Math.max(cavityHeat + nearRad * 0.35F, nearRad);
			if(extra > 110.0F) extra = 110.0F;
			combined += extra;
		}
		return combined;
	}

	/** 当 CHUNK_HEAT_CACHE 超过 2048 区块时，先清理超时条目再仅驱逐最旧一批，避免 7+ 分散玩家同时在线时全表 clear 引发 O(N^2) 颠簸。 */
	private static void trimChunkHeatCache(long now) {
		if(CHUNK_HEAT_CACHE.size() < 2048) return;
		Iterator<Map.Entry<Long, ChunkHeatSnapshot>> it = CHUNK_HEAT_CACHE.entrySet().iterator();
		while(it.hasNext()) {
			ChunkHeatSnapshot s = it.next().getValue();
			if(s == null || now < s.tick || (now - s.tick) > 100L) {
				it.remove();
			}
		}
		if(CHUNK_HEAT_CACHE.size() < 2048) return;
		int drop = CHUNK_HEAT_CACHE.size() - 1536;
		Iterator<Long> kit = CHUNK_HEAT_CACHE.keySet().iterator();
		while(kit.hasNext() && drop > 0) {
			kit.next();
			kit.remove();
			drop--;
		}
	}

	/** 读取或惰性构建单区块活跃热源快照（TTL = 20 tick，单区块上限 48 个活跃热源，跳过所有代理与冷机）。 */
	@SuppressWarnings("unchecked")
	private static ChunkHeatSnapshot getOrBuildChunkHeatSnapshot(World world, int cx, int cz) {
		Long cKey = Long.valueOf(packChunk(cx, cz));
		long now = world.getTotalWorldTime();
		ChunkHeatSnapshot snap = CHUNK_HEAT_CACHE.get(cKey);
		if(snap != null && (now - snap.tick) <= 20L && now >= snap.tick) {
			return snap;
		}
		if(!isChunkLoadedFast(world, cx, cz)) return null;
		Chunk ch = world.getChunkFromChunkCoords(cx, cz);
		if(snap == null) {
			trimChunkHeatCache(now);
			snap = new ChunkHeatSnapshot();
			CHUNK_HEAT_CACHE.put(cKey, snap);
		}
		snap.tick = now;
		snap.count = 0;
		if(ch == null || ch.chunkTileEntityMap == null || ch.chunkTileEntityMap.isEmpty()) {
			return snap;
		}
		Collection<TileEntity> tes = ch.chunkTileEntityMap.values();
		for(TileEntity te : tes) {
			if(te == null || te.isInvalid()) continue;
			float hu = CoreboundRoomPhysics.evaluateTileHeatUnits(te);
			if(hu <= 0.0F) continue;
			int idx = snap.count;
			if(idx < snap.xs.length) {
				snap.xs[idx] = te.xCoord;
				snap.ys[idx] = te.yCoord;
				snap.zs[idx] = te.zCoord;
				snap.hus[idx] = hu;
				snap.count = idx + 1;
			}
		}
		return snap;
	}

	/** 基于区块热源快照计算 1~2 格近距机器热辐射（O(H) 纯原始数组循环，密集工厂零卡顿）。 */
	private static float sampleNearbyMachineRadiation(World world, int x, int y, int z) {
		int minCx = (x - 2) >> 4;
		int maxCx = (x + 2) >> 4;
		int minCz = (z - 2) >> 4;
		int maxCz = (z + 2) >> 4;
		float total = 0.0F;
		for(int cx = minCx; cx <= maxCx; cx++) {
			for(int cz = minCz; cz <= maxCz; cz++) {
				ChunkHeatSnapshot snap = getOrBuildChunkHeatSnapshot(world, cx, cz);
				if(snap == null || snap.count <= 0) continue;
				for(int i = 0; i < snap.count; i++) {
					int dx = snap.xs[i] - x;
					int dy = snap.ys[i] - y;
					int dz = snap.zs[i] - z;
					if(dx < -2 || dx > 2 || dy < -2 || dy > 2 || dz < -2 || dz > 2) continue;
					int distSq = dx * dx + dy * dy + dz * dz;
					if(distSq == 0 || distSq > 6) continue;
					float hu = snap.hus[i];
					float raw = (distSq <= 2) ? Math.min(45.0F, hu * 1.25F) : Math.min(22.0F, hu * 0.55F);
					float trans = computeOutdoorThermalTransmission(world, x, y, z, snap.xs[i], snap.ys[i], snap.zs[i]);
					total += raw * trans;
					if(total >= 55.0F) return 55.0F;
				}
			}
		}
		return total;
	}

	/** 室内局地活跃热源辐射晕（半径 5 格，平滑二次衰减 + 墙体遮挡，令炉旁显著热于远角，O(H) 极速）。 */
	private static float sampleIndoorHeatHalo(World world, int x, int y, int z) {
		int minCx = (x - 5) >> 4;
		int maxCx = (x + 5) >> 4;
		int minCz = (z - 5) >> 4;
		int maxCz = (z + 5) >> 4;
		float total = 0.0F;
		for(int cx = minCx; cx <= maxCx; cx++) {
			for(int cz = minCz; cz <= maxCz; cz++) {
				ChunkHeatSnapshot snap = getOrBuildChunkHeatSnapshot(world, cx, cz);
				if(snap == null || snap.count <= 0) continue;
				for(int i = 0; i < snap.count; i++) {
					int dx = snap.xs[i] - x;
					int dy = snap.ys[i] - y;
					int dz = snap.zs[i] - z;
					if(dx < -5 || dx > 5 || dy < -4 || dy > 4 || dz < -5 || dz > 5) continue;
					int distSq = dx * dx + dy * dy + dz * dz;
					if(distSq == 0 || distSq > 25) continue;
					float dist = (float) Math.sqrt(distSq);
					float u = 1.0F - (dist / 5.5F);
					if(u <= 0.0F) continue;
					float trans = computeOutdoorThermalTransmission(world, x, y, z, snap.xs[i], snap.ys[i], snap.zs[i]);
					if(trans <= 0.12F) continue;
					float peak = Math.min(26.0F, 3.0F + snap.hus[i] * 0.85F);
					total += peak * u * u * trans;
					if(total >= 36.0F) return 36.0F;
				}
			}
		}
		return total;
	}

	/** 室内局地相变冷块（干冰/冰/浮冰）近距冷晕（半径 5 格，平滑衰减，O(k)）。 */
	private static float sampleIndoorColdBlockHalo(World world, int x, int y, int z) {
		if(INDOOR_COLD_BLOCKS.isEmpty() || world.provider == null) return 0.0F;
		int dim = world.provider.dimensionId;
		float total = 0.0F;
		for(ColdBlockEntry e : INDOOR_COLD_BLOCKS.values()) {
			if(e == null || e.dimId != dim) continue;
			int dx = x - e.x;
			int dy = y - e.y;
			int dz = z - e.z;
			if(dx < -5 || dx > 5 || dy < -4 || dy > 4 || dz < -5 || dz > 5) continue;
			int distSq = dx * dx + dy * dy + dz * dz;
			if(distSq > 25) continue;
			float u = 1.0F - ((float) Math.sqrt(distSq) / 5.5F);
			if(u <= 0.0F) continue;
			float peak = (e.kind == 1) ? 9.0F : (e.kind == 2 ? 7.0F : 4.5F);
			total += peak * u * u;
			if(total >= 14.0F) return 14.0F;
		}
		return total;
	}

	/** O(k) 汇总当前坐标受周边半封闭小腔体（≤1200 格）内运行热源的缓变蓄热升温（穿透实墙按墙材隔热率大幅衰减）。 */
	private static float sampleUnsealedCavityHeatC(World world, int x, int y, int z) {
		if(world.provider == null || UNSEALED_CAVITY_HEAT.isEmpty()) return 0.0F;
		int dim = world.provider.dimensionId;
		float total = 0.0F;
		for(UnsealedHeatEntry e : UNSEALED_CAVITY_HEAT.values()) {
			if(e == null || e.dimId != dim || e.cavityVol <= 0 || e.currentDeltaC <= 0.15F) continue;
			float dx = x - e.x;
			float dy = y - e.y;
			float dz = z - e.z;
			float distSq = dx * dx + dy * dy + dz * dz;
			if(distSq > e.radiusSq) continue;
			// 距离衰减（腔内柔和递减）+ 墙体遮挡透射（防止隔墙串热）
			float falloff = 1.0F - ((float) Math.sqrt(distSq) / (e.radius * 1.15F));
			if(falloff < 0.25F) falloff = 0.25F;
			float trans = computeOutdoorThermalTransmission(world, x, y, z, e.x, e.y, e.z);
			if(trans <= 0.10F) continue;
			total += e.currentDeltaC * falloff * trans;
			if(total >= 90.0F) return 90.0F;
		}
		return total;
	}

	/** 每 0.5 秒推进单台非密闭活跃热源的空间测容（每 5 秒错峰复测，硬限单次 tick 最多测 4 台）与慢速容积蓄热。 */
	private static void updateUnsealedHeatSource(World world, int x, int y, int z, float heatUnits, int[] bfsBudgetRef) {
		if(world == null || world.provider == null || heatUnits <= 0.0F) return;
		long key = packPos(x, y, z);
		long now = world.getTotalWorldTime();
		UnsealedHeatEntry e = UNSEALED_CAVITY_HEAT.get(Long.valueOf(key));
		if(e == null) {
			if(UNSEALED_CAVITY_HEAT.size() >= 128) return;
			e = new UnsealedHeatEntry(world.provider.dimensionId, x, y, z);
			UNSEALED_CAVITY_HEAT.put(Long.valueOf(key), e);
		}
		e.expireTick = now + UNSEALED_EXPIRE_TICKS;

		int stagger = Math.abs((x * 31) ^ (y * 17) ^ z) % 20;
		boolean needMeasure = (e.lastMeasureTick == Long.MIN_VALUE)
				|| (now - e.lastMeasureTick >= UNSEALED_REMEASURE_TICKS + stagger);
		if(needMeasure && bfsBudgetRef[0] > 0) {
			bfsBudgetRef[0]--;
			e.lastMeasureTick = now;
			int vol = EuropaCleanRoomManager.measureUnsealedCavityVolume(world, x, y, z, MAX_UNSEALED_CAVITY_VOL);
			e.cavityVol = vol;
			if(vol > 0) {
				float r = (float) Math.cbrt((double) vol) * 0.95F;
				if(r < 3.5F) r = 3.5F;
				else if(r > 10.5F) r = 10.5F;
				e.radius = r;
				e.radiusSq = r * r;
			} else {
				e.radius = 0.0F;
				e.radiusSq = 0.0F;
			}
		}

		if(e.cavityVol > 0) {
			float volScale = Math.max(1.0F, e.cavityVol / 96.0F);
			// 未密闭但空间不大：因存在通气孔道，稳态蓄热按密闭室的 60% 折算
			e.targetDeltaC = Math.min(90.0F, (heatUnits / volScale) * 0.60F);
			float inertiaPerSec = 0.058F / (1.0F + (float) Math.pow(Math.max(0, e.cavityVol - 48) / 140.0D, 0.55D));
			if(inertiaPerSec < 0.012F) inertiaPerSec = 0.012F;
			else if(inertiaPerSec > 0.058F) inertiaPerSec = 0.058F;
			// 每 0.5 秒步进一次
			e.currentDeltaC += (e.targetDeltaC - e.currentDeltaC) * (inertiaPerSec * 0.5F);
		} else {
			// 空间过大：直接向大环境空气散热，快速清零腔体蓄热（仅保留 1~2 格近距辐射）
			e.targetDeltaC = 0.0F;
			e.currentDeltaC *= 0.65F;
			if(e.currentDeltaC < 0.1F) e.currentDeltaC = 0.0F;
		}
	}

	/** 衰减并清理已停机或远离玩家的非密闭热源条目，防止内存滞留。 */
	private static void tickAndPruneUnsealedHeat(World world) {
		if(UNSEALED_CAVITY_HEAT.isEmpty()) return;
		long now = world.getTotalWorldTime();
		Iterator<UnsealedHeatEntry> it = UNSEALED_CAVITY_HEAT.values().iterator();
		while(it.hasNext()) {
			UnsealedHeatEntry e = it.next();
			if(e == null) {
				it.remove();
				continue;
			}
			// 超过 1 秒未被本轮扫描续期：说明机器停机或被封入密闭室，平滑降温散热直至归零移除
			if(e.expireTick - now < UNSEALED_EXPIRE_TICKS - 20L) {
				e.targetDeltaC = 0.0F;
				e.currentDeltaC *= 0.80F;
				if(e.currentDeltaC < 0.15F || now > e.expireTick) {
					it.remove();
				}
			}
		}
	}

	/** 供热源探测仪 O(k) 收集指定密闭舱内的活跃相变冷源块（干冰/冰/浮冰，零方块扫描）。 */
	public static int[] collectIndoorColdBlocksInVolume(World world, EuropaCleanRoomManager.CleanCellVolume cells, int maxCount) {
		if(world == null || world.provider == null || cells == null || cells.isEmpty() || INDOOR_COLD_BLOCKS.isEmpty() || maxCount <= 0) {
			return new int[0];
		}
		int dim = world.provider.dimensionId;
		int cap = Math.min(maxCount, INDOOR_COLD_BLOCKS.size());
		int[] tmp = new int[cap * 3];
		int count = 0;
		for(ColdBlockEntry e : INDOOR_COLD_BLOCKS.values()) {
			if(e == null || e.dimId != dim) continue;
			if(!cells.contains(e.x, e.y, e.z)) continue;
			tmp[count * 3]     = e.x;
			tmp[count * 3 + 1] = e.y;
			tmp[count * 3 + 2] = e.z;
			count++;
			if(count >= cap) break;
		}
		if(count == 0) return new int[0];
		int[] out = new int[count * 3];
		System.arraycopy(tmp, 0, out, 0, count * 3);
		return out;
	}

	/**
	 * 供室外主动制冷机每秒上报一次局地冷源脉冲（兼容旧调用，默认底线 16°C）。
	 */
	public static void registerOutdoorCoolerPulse(World world, int x, int y, int z, float radius, float maxCoolingC) {
		registerLocalCoolerPulseInternal(world, x, y, z, false, radius, maxCoolingC, 16.0F);
	}

	/**
	 * 供室外主动制冷机每秒上报一次带制冷底线的局地冷源脉冲。
	 */
	public static void registerOutdoorCoolerPulse(World world, int x, int y, int z,
			float radius, float maxCoolingC, float minFloorTempC) {
		registerLocalCoolerPulseInternal(world, x, y, z, false, radius, maxCoolingC, minFloorTempC);
	}

	/**
	 * 供室内主动制冷机每秒上报一次局地冷羽脉冲（兼容旧调用，默认底线 16°C）。
	 */
	public static void registerIndoorCoolerPulse(World world, int x, int y, int z, float radius, float localPlumeC) {
		registerLocalCoolerPulseInternal(world, x, y, z, true, radius, localPlumeC, 16.0F);
	}

	/**
	 * 供室内主动制冷机每秒上报一次带制冷底线的局地冷羽脉冲。
	 */
	public static void registerIndoorCoolerPulse(World world, int x, int y, int z,
			float radius, float localPlumeC, float minFloorTempC) {
		registerLocalCoolerPulseInternal(world, x, y, z, true, radius, localPlumeC, minFloorTempC);
	}

	private static void registerLocalCoolerPulseInternal(World world, int x, int y, int z,
			boolean indoor, float radius, float maxCoolingC, float minFloorTempC) {
		if(!CoreboundMode.isServerSaveActive() || world == null || world.isRemote) return;
		if(!CoreboundMode.isCoreboundWorld(world)) return;
		if(radius < 1.0F || maxCoolingC <= 0.0F) return;
		float clampedR = Math.min(24.0F, radius);
		float clampedCool = Math.min(indoor ? 32.0F : 180.0F, maxCoolingC);
		float clampedFloor = Math.max(0.0F, minFloorTempC);
		long key = packPos(x, y, z);
		long expire = world.getTotalWorldTime() + 60L;
		LocalCoolerEntry ex = LOCAL_COOLERS.get(Long.valueOf(key));
		if(ex != null) {
			ex.indoor = indoor;
			ex.targetRadius = clampedR;
			ex.targetCoolingC = clampedCool;
			ex.minFloorTempC = clampedFloor;
			ex.expireTick = expire;
			return;
		}
		if(LOCAL_COOLERS.size() >= 128) return;
		LOCAL_COOLERS.put(Long.valueOf(key), new LocalCoolerEntry(
				world.provider.dimensionId, x, y, z, indoor, clampedR, clampedCool, clampedFloor, expire));
	}

	/**
	 * 统一查询密闭室内某精确坐标的真实温度（°C）：
	 * 整房动态热平衡基准 + 高挑室垂直梯度 + 室内制冷机渐进冷羽 + 干冰近距冷晕 + 运行炉窑近距热晕 + 靠墙/角落外壁渗热微差。
	 * 全程 O(k)+O(H) 零方块泛洪、零 GC，单次耗时 &lt; 3 微秒。
	 */
	public static float queryRoomTempAt(World world, int x, int y, int z,
			EuropaCleanRoomManager.RoomBoundsView view, float fallbackOutdoorC) {
		return queryRoomTempAtExcludingCooler(world, x, y, z, view, fallbackOutdoorC,
				Integer.MIN_VALUE, Integer.MIN_VALUE, Integer.MIN_VALUE);
	}

	private static float queryRoomTempAtExcludingCooler(World world, int x, int y, int z,
			EuropaCleanRoomManager.RoomBoundsView view, float fallbackOutdoorC,
			int exCoolX, int exCoolY, int exCoolZ) {
		if(view == null || view.atmosphere == null) return fallbackOutdoorC;
		float bulkTemp = CoreboundRoomPhysics.sampleRoomTempAtHeight(
				view.atmosphere, y, view.minY, view.maxY, fallbackOutdoorC);
		if(world == null || world.isRemote) return bulkTemp;

		float delta = 0.0F;
		// 1) 室内主动制冷机渐进冷羽（靠近出风口更凉，向四角平滑递减；隔实墙不串冷）
		if(!LOCAL_COOLERS.isEmpty()) {
			float plume = sampleLocalCoolerReduction(world, x, y, z, true, exCoolX, exCoolY, exCoolZ);
			if(plume > 0.0F) delta -= Math.min(28.0F, plume);
		}
		// 2) 室内干冰/冰近距冷晕
		if(!INDOOR_COLD_BLOCKS.isEmpty()) {
			delta -= sampleIndoorColdBlockHalo(world, x, y, z);
		}
		// 3) 室内运行中炉窑/产热机近距热晕
		delta += sampleIndoorHeatHalo(world, x, y, z);

		// 4) 靠外墙/房间四角自然微温差（利用内存位集 CleanCellVolume 4 次 O(1) 判邻，零世界读块）
		if(view.cells != null && fallbackOutdoorC > bulkTemp + 3.0F) {
			int wallSides = 0;
			if(!view.cells.contains(x + 1, y, z)) wallSides++;
			if(!view.cells.contains(x - 1, y, z)) wallSides++;
			if(!view.cells.contains(x, y, z + 1)) wallSides++;
			if(!view.cells.contains(x, y, z - 1)) wallSides++;
			if(wallSides > 0) {
				float leakFactor = Math.max(0.08F, 1.0F - view.atmosphere.getCachedInsulation());
				float cornerWarm = (fallbackOutdoorC - bulkTemp) * leakFactor * 0.14F * wallSides;
				if(cornerWarm > 9.0F) cornerWarm = 9.0F;
				delta += cornerWarm;
			}
		}

		float res = bulkTemp + delta;
		float minFloor = Math.max(0.0F, (!LOCAL_COOLERS.isEmpty())
				? getLowestLocalCoolerFloor(world, x, y, z, true, exCoolX, exCoolY, exCoolZ) : 16.0F);
		if(bulkTemp <= 0.05F && delta <= 0.0F) return 0.0F;
		return res < minFloor ? minFloor : res;
	}

	/**
	 * 供主/室外主动吸热冷却塔读取“不含自身冷羽/冷罩”的真实进气环境温度（°C）：
	 * 避免冷却塔把自己刚吹出的局地冷风扣回自身进气口造成启停闪烁。
	 */
	public static float queryAmbientIntakeTempC(World world, int x, int y, int z,
			int excludeCoolerX, int excludeCoolerY, int excludeCoolerZ) {
		if(world == null) return 22.0F;
		if(!CoreboundMode.isCoreboundWorld(world)) {
			// 非落日七号维度：下界 160°C；主世界/外星默认 22°C + 周边 6 格岩浆/火焰热点
			float base = (world.provider != null && world.provider.dimensionId == -1) ? 160.0F : 22.0F;
			return base + sampleLocalHotspotBonus(world, x, y, z);
		}
		EuropaCleanRoomManager.RoomBoundsView view = EuropaCleanRoomManager.getRoomAndBoundsAt(world, x, y, z);
		if(view != null && view.atmosphere != null) {
			float fallbackOut = computeBaseOutdoorTempC(world, x, y, z);
			return queryRoomTempAtExcludingCooler(world, x, y, z, view, fallbackOut,
					excludeCoolerX, excludeCoolerY, excludeCoolerZ);
		}
		// 非密闭区：计算地质基底 + 热点 + 半封闭腔/邻机辐射，排除指定坐标自身的冷罩
		float base = CoreboundEnvironmentManager.computeOutdoorTempC(y)
				+ CoreboundEnvironmentManager.computeHorizontalThermalAnomalyC(x, y, z);
		if(base < 20.0F) base = 20.0F;
		if(!world.isRemote) {
			int layer = CoreboundMode.getLayerAtY(y);
			if(CoreboundEnvironmentManager.getStormPhase(world) == CoreboundEnvironmentManager.STORM_ACTIVE) {
				if(layer == 4) base += 55.0F;
				else if(layer == 3) base += 30.0F;
				else if(layer == 2) base += 10.0F;
			}
			if(layer == 4 && CoreboundPhenomenaManager.getUpwellingPhase(world) == CoreboundPhenomenaManager.UPWELL_ACTIVE) {
				base += 45.0F;
			}
		}
		float combined = base + sampleLocalHotspotBonus(world, x, y, z);
		if(!world.isRemote && !LOCAL_COOLERS.isEmpty()) {
			float cool = sampleLocalCoolerReduction(world, x, y, z, false, excludeCoolerX, excludeCoolerY, excludeCoolerZ);
			float minFloor = getLowestLocalCoolerFloor(world, x, y, z, false, excludeCoolerX, excludeCoolerY, excludeCoolerZ);
			if(cool > 0.0F && combined > minFloor) {
				combined = Math.max(minFloor, combined - cool);
			}
		}
		float cavityHeat = (!world.isRemote && !UNSEALED_CAVITY_HEAT.isEmpty())
				? sampleUnsealedCavityHeatC(world, x, y, z) : 0.0F;
		float nearRad = sampleNearbyMachineRadiation(world, x, y, z);
		if(cavityHeat > 0.0F || nearRad > 0.0F) {
			float extra = Math.max(cavityHeat + nearRad * 0.35F, nearRad);
			if(extra > 110.0F) extra = 110.0F;
			combined += extra;
		}
		return combined;
	}

	private static float sampleOutdoorCoolerReduction(World world, int x, int y, int z) {
		return sampleLocalCoolerReduction(world, x, y, z, false, Integer.MIN_VALUE, Integer.MIN_VALUE, Integer.MIN_VALUE);
	}

	private static float sampleLocalCoolerReduction(World world, int x, int y, int z, boolean wantIndoor,
			int exX, int exY, int exZ) {
		if(world.provider == null || LOCAL_COOLERS.isEmpty()) return 0.0F;
		int dim = world.provider.dimensionId;
		float total = 0.0F;
		float cap = wantIndoor ? 32.0F : 180.0F;
		for(LocalCoolerEntry e : LOCAL_COOLERS.values()) {
			if(e == null || e.dimId != dim || e.indoor != wantIndoor) continue;
			if(e.currentCoolingC <= 0.1F || e.currentRadius <= 0.5F) continue;
			if(e.x == exX && e.y == exY && e.z == exZ) continue;
			float dx = x - e.x;
			float dy = y - e.y;
			float dz = z - e.z;
			float distSq = dx * dx + dy * dy + dz * dz;
			float rSq = e.currentRadius * e.currentRadius;
			if(distSq >= rSq) continue;
			float u = 1.0F - ((float) Math.sqrt(distSq) / e.currentRadius);
			// 室内冷羽采用二次柔和衰减（机旁集中凉、远角平缓过渡），室外冷罩采用线性衰减
			float falloff = wantIndoor ? (u * u) : u;
			float shield = computeOutdoorThermalTransmission(world, x, y, z, e.x, e.y, e.z);
			total += e.currentCoolingC * falloff * shield;
			if(total >= cap) return cap;
		}
		return total;
	}

	/** 返回覆盖指定坐标的活跃冷源中最低制冷底线（未命中时默认 16°C）。 */
	private static float getLowestLocalCoolerFloor(World world, int x, int y, int z, boolean wantIndoor,
			int exX, int exY, int exZ) {
		if(world == null || world.provider == null || LOCAL_COOLERS.isEmpty()) return 16.0F;
		int dim = world.provider.dimensionId;
		float lowest = 16.0F;
		for(LocalCoolerEntry e : LOCAL_COOLERS.values()) {
			if(e == null || e.dimId != dim || e.indoor != wantIndoor) continue;
			if(e.currentCoolingC <= 0.1F || e.currentRadius <= 0.5F) continue;
			if(e.x == exX && e.y == exY && e.z == exZ) continue;
			float dx = x - e.x;
			float dy = y - e.y;
			float dz = z - e.z;
			if(dx * dx + dy * dy + dz * dz >= e.currentRadius * e.currentRadius) continue;
			if(e.minFloorTempC < lowest) lowest = e.minFloorTempC;
		}
		return lowest;
	}

	/**
	 * 轻量零分配整数射线阻挡透射率 [0.05 .. 1.0]：
	 * 室外热点辐射（黑烟囱/熔融铁镍海/熔渣）与室外制冷气泡穿越实心墙体时按墙材隔热率大幅衰减
	 * （绝热耐火砖单层挡 85%，石/金属挡 35%~61%；钢格栅/透明窗/空气几乎不挡）。
	 */
	private static float computeOutdoorThermalTransmission(World world, int x0, int y0, int z0, int x1, int y1, int z1) {
		int adx = Math.abs(x1 - x0);
		int ady = Math.abs(y1 - y0);
		int adz = Math.abs(z1 - z0);
		int maxAxis = Math.max(adx, Math.max(ady, adz));
		if(maxAxis <= 1) return 1.0F;
		int steps = Math.min(8, maxAxis);
		float trans = 1.0F;
		int prevX = x0, prevY = y0, prevZ = z0;
		for(int s = 1; s < steps; s++) {
			int ix = x0 + ((x1 - x0) * s) / steps;
			int iy = y0 + ((y1 - y0) * s) / steps;
			int iz = z0 + ((z1 - z0) * s) / steps;
			if(ix == prevX && iy == prevY && iz == prevZ) continue;
			if(ix == x1 && iy == y1 && iz == z1) break;
			prevX = ix; prevY = iy; prevZ = iz;
			if(iy < 1 || iy > 254) continue;
			if(!isChunkLoadedFast(world, ix >> 4, iz >> 4)) continue;
			Block b = world.getBlock(ix, iy, iz);
			if(b == null || b == Blocks.air || !b.isOpaqueCube()) continue;
			float ins = CoreboundRoomPhysics.evaluateBlockInsulation(b);
			float blockRatio = (ins >= 0.88F) ? 0.85F : Math.min(0.68F, ins * 0.78F);
			trans *= (1.0F - blockRatio);
			if(trans <= 0.06F) return 0.05F;
		}
		return trans < 0.05F ? 0.05F : trans;
	}

	/** 每 0.5 秒平滑推进局地冷羽扩散半径与冷量强度（开启渐扩、停机渐收，彻底消除瞬变跳温）。 */
	private static void tickAndPruneLocalCoolers(World world) {
		if(LOCAL_COOLERS.isEmpty()) return;
		long now = world.getTotalWorldTime();
		Iterator<LocalCoolerEntry> it = LOCAL_COOLERS.values().iterator();
		while(it.hasNext()) {
			LocalCoolerEntry e = it.next();
			if(e == null) {
				it.remove();
				continue;
			}
			if(now <= e.expireTick) {
				// 运行中：冷风半径约 6~8 秒从 2.5 格平稳铺展至目标半径，冷量同步平滑抬升
				e.currentRadius += (e.targetRadius - e.currentRadius) * 0.16F;
				e.currentCoolingC += (e.targetCoolingC - e.currentCoolingC) * 0.22F;
			} else {
				// 停机/断租：平缓回暖消散后清理，绝不硬跳
				e.currentCoolingC *= 0.72F;
				e.currentRadius *= 0.90F;
				if(e.currentCoolingC < 0.15F || now > e.expireTick + 120L) {
					it.remove();
				}
			}
		}
	}

	/** 19 点交叉热点静态偏移表（零 GC 分配）。 */
	private static final int[][] HOTSPOT_OFFSETS = new int[][] {
		{ 0, -1, 0 }, { 0, -2, 0 }, { 0, -4, 0 }, { 0, 2, 0 },
		{ 2, 0, 0 }, { -2, 0, 0 }, { 0, 0, 2 }, { 0, 0, -2 },
		{ 4, -1, 0 }, { -4, -1, 0 }, { 0, -1, 4 }, { 0, -1, -4 },
		{ 3, 1, 3 }, { -3, 1, -3 }, { 3, 1, -3 }, { -3, 1, 3 },
		{ 6, -2, 0 }, { -6, -2, 0 }, { 0, -2, 6 }
	};

	private static float sampleLocalHotspotBonus(World world, int x, int y, int z) {
		float bonus = 0.0F;
		for(int i = 0; i < HOTSPOT_OFFSETS.length; i++) {
			int wx = x + HOTSPOT_OFFSETS[i][0];
			int wy = y + HOTSPOT_OFFSETS[i][1];
			int wz = z + HOTSPOT_OFFSETS[i][2];
			if(wy < 1 || wy > 254) continue;
			if(!isChunkLoadedFast(world, wx >> 4, wz >> 4)) continue;
			Block b = world.getBlock(wx, wy, wz);
			float raw = 0.0F;
			if(CoreboundBlocks.iron_nickel_fluid != null && b == CoreboundBlocks.iron_nickel_fluid) {
				raw = (i < 8) ? 22.0F : 11.0F;
			} else if(b == Blocks.lava || b == Blocks.flowing_lava) {
				raw = (i < 8) ? 20.0F : 10.0F;
			} else if(b == CoreboundBlocks.supercritical_vent) {
				boolean erupting = !CoreboundPhenomenaManager.isVentCapped(world, wx, wy, wz)
						&& CoreboundPhenomenaManager.getVentEruptionPhase(world.getTotalWorldTime(), wx, wz) == CoreboundPhenomenaManager.VENT_ERUPTING;
				if(erupting) {
					raw = (i < 8) ? 42.0F : 22.0F;
				} else {
					raw = (i < 8) ? 18.0F : 9.0F;
				}
			} else if(b == CoreboundBlocks.silicate_slag) {
				raw = (i < 8) ? 8.0F : 4.0F;
			}
			if(raw > 0.0F) {
				bonus += raw * computeOutdoorThermalTransmission(world, x, y, z, wx, wy, wz);
				if(bonus >= 75.0F) return 75.0F;
			}
		}
		return bonus;
	}

	/** 查询世界某坐标当前的有效环境温度（密闭室内读动态室温+空间冷热场梯度，室外读综合岩温）。 */
	public static float queryEffectiveTempC(World world, int x, int y, int z) {
		EuropaCleanRoomManager.RoomBoundsView view = EuropaCleanRoomManager.getRoomAndBoundsAt(world, x, y, z);
		if(view != null && view.atmosphere != null) {
			float baseOut = computeBaseOutdoorTempC(world, x, y, z);
			return queryRoomTempAt(world, x, y, z, view, baseOut);
		}
		return computeLocalOutdoorTempC(world, x, y, z);
	}

	/** 室外粗网格热点缓存辅助：供 tickWorldMachines 内密集室外机器 O(1) 复用 4×4×4 格网的 19 点热点评估。 */
	private static float computeLocalOutdoorTempFast(World world, int x, int y, int z, Map<Long, Float> hotspotGridCache) {
		float base = CoreboundEnvironmentManager.computeOutdoorTempC(y)
				+ CoreboundEnvironmentManager.computeHorizontalThermalAnomalyC(x, y, z);
		if(base < 20.0F) base = 20.0F;
		int layer = CoreboundMode.getLayerAtY(y);
		if(CoreboundEnvironmentManager.getStormPhase(world) == CoreboundEnvironmentManager.STORM_ACTIVE) {
			if(layer == 4) base += 55.0F;
			else if(layer == 3) base += 30.0F;
			else if(layer == 2) base += 10.0F;
		}
		if(layer == 4 && CoreboundPhenomenaManager.getUpwellingPhase(world) == CoreboundPhenomenaManager.UPWELL_ACTIVE) {
			base += 45.0F;
		}
		Long cellKey = Long.valueOf(packPos(x >> 2, y >> 2, z >> 2));
		Float cachedHot = hotspotGridCache.get(cellKey);
		float hotspot;
		if(cachedHot != null) {
			hotspot = cachedHot.floatValue();
		} else {
			hotspot = sampleLocalHotspotBonus(world, x, y, z);
			hotspotGridCache.put(cellKey, Float.valueOf(hotspot));
		}
		float combined = base + hotspot;
		if(!LOCAL_COOLERS.isEmpty()) {
			float cool = sampleOutdoorCoolerReduction(world, x, y, z);
			if(cool > 0.0F && combined > 16.0F) {
				combined = Math.max(16.0F, combined - cool);
			}
		}
		float cavityHeat = !UNSEALED_CAVITY_HEAT.isEmpty() ? sampleUnsealedCavityHeatC(world, x, y, z) : 0.0F;
		float nearRad = sampleNearbyMachineRadiation(world, x, y, z);
		if(cavityHeat > 0.0F || nearRad > 0.0F) {
			float extra = Math.max(cavityHeat + nearRad * 0.35F, nearRad);
			if(extra > 110.0F) extra = 110.0F;
			combined += extra;
		}
		return combined;
	}

	// =========================================================================
	// 2. 机器热态周期步进（每 10 tick = 0.5 秒运行一次，仅覆盖玩家周边 ≤4 区块）
	// =========================================================================

	@SuppressWarnings("unchecked")
	public static void tickWorldMachines(World world) {
		if(!CoreboundMode.isServerSaveActive()) return;
		if(world == null || world.isRemote || !CoreboundMode.isCoreboundWorld(world)) return;
		List<EntityPlayer> players = world.playerEntities;
		boolean hasPlayers = (players != null && !players.isEmpty());
		// 若主世界无玩家在线，仍需推进已锁定/过热/冷源/热监控区块（兼容区块加载器基地降温解锁，避免挂死）；若无任何状态则秒退
		if(!hasPlayers && PAUSED_BY_CHUNK.isEmpty() && LOCKED_BY_CHUNK.isEmpty()
				&& HOT_WATCH_BLOCKS.isEmpty() && INDOOR_COLD_BLOCKS.isEmpty()
				&& LOCAL_COOLERS.isEmpty() && UNSEALED_CAVITY_HEAT.isEmpty()) {
			return;
		}

		cycleCount++;
		long now = world.getTotalWorldTime();
		Set<Long> visitedChunks = REUSED_VISITED_CHUNKS;
		Map<Long, Float> cycleHotspotCache = REUSED_HOTSPOT_CACHE;
		List<Chunk> activeChunks = REUSED_ACTIVE_CHUNKS;
		List<Long> activeChunkKeys = REUSED_ACTIVE_CHUNK_KEYS;
		visitedChunks.clear();
		cycleHotspotCache.clear();
		activeChunks.clear();
		activeChunkKeys.clear();
		boolean stateChanged = false;
		List<TileEntity> bannedLoopholes = null;
		int[] unsealedBfsBudget = new int[] { 4 }; // 每次 0.5s 周期最多执行 4 次限容测容，硬封顶 CPU 开销

		if(hasPlayers) {
			for(int pi = 0; pi < players.size(); pi++) {
				EntityPlayer p = players.get(pi);
				if(p == null) continue;
				int pcx = MathHelper.floor_double(p.posX) >> 4;
				int pcz = MathHelper.floor_double(p.posZ) >> 4;

				for(int dx = -4; dx <= 4; dx++) {
					for(int dz = -4; dz <= 4; dz++) {
						int cx = pcx + dx;
						int cz = pcz + dz;
						Long cKey = Long.valueOf(packChunk(cx, cz));
						if(!visitedChunks.add(cKey)) continue;
						if(!isChunkLoadedFast(world, cx, cz)) continue;

						Chunk ch = world.getChunkFromChunkCoords(cx, cz);
						if(ch == null || ch.chunkTileEntityMap == null || ch.chunkTileEntityMap.isEmpty()) {
							CHUNK_HEAT_CACHE.remove(cKey);
							if(updateChunkBucket(PAUSED_BY_CHUNK, cKey, null)) stateChanged = true;
							if(updateChunkBucket(LOCKED_BY_CHUNK, cKey, null)) stateChanged = true;
							continue;
						}

						// Pass 1：单次遍历刷新区块热源快照（跳过 95%+ 哑元代理/管道/冷机）
						ChunkHeatSnapshot snap = CHUNK_HEAT_CACHE.get(cKey);
						if(snap == null) {
							trimChunkHeatCache(now);
							snap = new ChunkHeatSnapshot();
							CHUNK_HEAT_CACHE.put(cKey, snap);
						}
						snap.tick = now;
						snap.count = 0;
						Collection<TileEntity> rawTes = ch.chunkTileEntityMap.values();
						for(Object obj : rawTes) {
							if(!(obj instanceof TileEntity)) continue;
							TileEntity te = (TileEntity) obj;
							if(te.isInvalid()) continue;
							float hu = CoreboundRoomPhysics.evaluateTileHeatUnits(te);
							if(hu > 0.0F && snap.count < snap.xs.length) {
								int idx = snap.count;
								snap.xs[idx] = te.xCoord;
								snap.ys[idx] = te.yCoord;
								snap.zs[idx] = te.zCoord;
								snap.hus[idx] = hu;
								snap.count = idx + 1;
							}
						}

						activeChunks.add(ch);
						activeChunkKeys.add(cKey);
					}
				}
			}
		}

		// Pass 2：按最新区块快照执行 O(N) 机器过热评估与半封闭热源步进
		for(int ci = 0; ci < activeChunks.size(); ci++) {
			Chunk ch = activeChunks.get(ci);
			Long cKey = activeChunkKeys.get(ci);
			Set<Long> chunkPaused = null;
			Set<Long> chunkLocked = null;

			Collection<TileEntity> rawTes = ch.chunkTileEntityMap.values();
			for(Object obj : rawTes) {
				if(!(obj instanceof TileEntity)) continue;
				TileEntity te = (TileEntity) obj;
				if(te.isInvalid()) continue;

				// 运行时兜底：拦截绕过 PlaceEvent（如自动放置器/指令/投影）偷渡进落日七号的禁用白嫖抽水/进气机
				if((cycleCount % 4) == 0 && isBannedCoreboundLoopholeBlock(ch.getBlock(te.xCoord & 15, te.yCoord, te.zCoord & 15))) {
					if(bannedLoopholes == null) bannedLoopholes = new ArrayList<TileEntity>(2);
					bannedLoopholes.add(te);
					continue;
				}

				int kind = classifyMachineThermalKind(te);
				float heatUnits = CoreboundRoomPhysics.evaluateTileHeatUnits(te);
				if(kind == 0 && heatUnits <= 0.0F) continue; // 白名单秒滤 90%+ 管道/电缆/箱子/装饰块

				int tx = te.xCoord, ty = te.yCoord, tz = te.zCoord;
				EuropaCleanRoomManager.RoomBoundsView rView = EuropaCleanRoomManager.getRoomAndBoundsAt(world, tx, ty, tz);

				// 非密闭活跃热源：错峰测定腔体容积（≤1200 格缓变蓄热，太大直接向空气散热仅留 1~2 格近距余热）
				if(heatUnits > 0.0F && rView == null) {
					updateUnsealedHeatSource(world, tx, ty, tz, heatUnits, unsealedBfsBudget);
				}
				if(kind == 0) continue;

				float tempC;
				if(rView != null && rView.atmosphere != null) {
					tempC = queryRoomTempAt(world, tx, ty, tz, rView,
							CoreboundEnvironmentManager.computeOutdoorTempC(ty));
				} else {
					tempC = computeLocalOutdoorTempFast(world, tx, ty, tz, cycleHotspotCache);
				}

				if(kind == 1) {
					// 精密/电子/化工/储能/冷凝类（方案 A，绝不烧毁）：80°C 降效 / 150°C 停机 / 220°C 停机并切断电/液/自动化物品接口
					if(tempC >= OVERHEAT_LOCK_C) {
						applySensitiveOverheatPause(te);
						Long pk = Long.valueOf(packPos(tx, ty, tz));
						if(chunkPaused == null) chunkPaused = new HashSet<Long>(4);
						if(chunkLocked == null) chunkLocked = new HashSet<Long>(4);
						chunkPaused.add(pk);
						chunkLocked.add(pk);
						if((cycleCount % 3) == 0 && world instanceof WorldServer) {
							((WorldServer) world).func_147487_a("flame",
									tx + 0.5D, ty + 1.05D, tz + 0.5D, 2, 0.28D, 0.18D, 0.28D, 0.01D);
							((WorldServer) world).func_147487_a("largesmoke",
									tx + 0.5D, ty + 1.15D, tz + 0.5D, 3, 0.25D, 0.2D, 0.25D, 0.02D);
						}
					} else if(tempC >= OVERHEAT_PAUSE_C) {
						applySensitiveOverheatPause(te);
						if(chunkPaused == null) chunkPaused = new HashSet<Long>(4);
						chunkPaused.add(Long.valueOf(packPos(tx, ty, tz)));
						if((cycleCount % 3) == 0 && world instanceof WorldServer) {
							((WorldServer) world).func_147487_a("largesmoke",
									tx + 0.5D, ty + 1.1D, tz + 0.5D, 2, 0.25D, 0.15D, 0.25D, 0.015D);
						}
					} else if(tempC >= DERATE_TEMP_C) {
						applySensitiveDerating(te, tempC);
						if((cycleCount % 6) == 0 && world instanceof WorldServer) {
							((WorldServer) world).func_147487_a("smoke",
									tx + 0.5D, ty + 1.05D, tz + 0.5D, 1, 0.2D, 0.1D, 0.2D, 0.01D);
						}
					}
				} else if(kind == 2 && tempC >= GEOTHERMAL_BONUS_C) {
					// 冶金/热工炉窑地热预热红利（≥100°C: +15% ~ +35% 提速与延燃）
					applyGeothermalFurnaceBonus(te, tempC);
				}
			}

			if(updateChunkBucket(PAUSED_BY_CHUNK, cKey, chunkPaused)) stateChanged = true;
			if(updateChunkBucket(LOCKED_BY_CHUNK, cKey, chunkLocked)) stateChanged = true;
		}

		// 防区块加载器/走远逃课：每 2 秒仅复检“已离开玩家 ±4 区块但仍处于加载态”的含过热机器区块，
		// 已卸载区块直接清理，已降温/被拆除的机器自动解锁，仍在高温区的机器继续严格保持锁定！
		if((cycleCount % 4) == 0 && (!PAUSED_BY_CHUNK.isEmpty() || !LOCKED_BY_CHUNK.isEmpty())) {
			Set<Long> trackedChunks = new HashSet<Long>(PAUSED_BY_CHUNK.keySet());
			trackedChunks.addAll(LOCKED_BY_CHUNK.keySet());
			for(Long cKey : trackedChunks) {
				if(visitedChunks.contains(cKey)) continue;
				int cx = (int) (cKey.longValue() >> 32);
				int cz = (int) cKey.longValue();
				if(!isChunkLoadedFast(world, cx, cz)) {
					if(updateChunkBucket(PAUSED_BY_CHUNK, cKey, null)) stateChanged = true;
					if(updateChunkBucket(LOCKED_BY_CHUNK, cKey, null)) stateChanged = true;
					continue;
				}
				Set<Long> candidatePos = new HashSet<Long>();
				Set<Long> prevP = PAUSED_BY_CHUNK.get(cKey);
				Set<Long> prevL = LOCKED_BY_CHUNK.get(cKey);
				if(prevP != null) candidatePos.addAll(prevP);
				if(prevL != null) candidatePos.addAll(prevL);

				Set<Long> keepPaused = null;
				Set<Long> keepLocked = null;
				for(Long pk : candidatePos) {
					int tx = unpackX(pk.longValue());
					int ty = unpackY(pk.longValue());
					int tz = unpackZ(pk.longValue());
					TileEntity te = world.getTileEntity(tx, ty, tz);
					if(te == null || te.isInvalid() || classifyMachineThermalKind(te) != 1) continue;
					float tempC = queryEffectiveTempC(world, tx, ty, tz);
					if(tempC >= OVERHEAT_LOCK_C) {
						applySensitiveOverheatPause(te);
						if(keepPaused == null) keepPaused = new HashSet<Long>(4);
						if(keepLocked == null) keepLocked = new HashSet<Long>(4);
						keepPaused.add(pk);
						keepLocked.add(pk);
					} else if(tempC >= OVERHEAT_PAUSE_C) {
						applySensitiveOverheatPause(te);
						if(keepPaused == null) keepPaused = new HashSet<Long>(4);
						keepPaused.add(pk);
					}
				}
				if(updateChunkBucket(PAUSED_BY_CHUNK, cKey, keepPaused)) stateChanged = true;
				if(updateChunkBucket(LOCKED_BY_CHUNK, cKey, keepLocked)) stateChanged = true;
			}
		}

		if(stateChanged) {
			rebuildOverheatSnapshots();
		}

		// 清理通过非玩家放置渠道偷渡的禁用白嫖抽水/进气机（无损掉落方块，不吞物品）
		REUSED_ACTIVE_CHUNKS.clear();
		REUSED_ACTIVE_CHUNK_KEYS.clear();
		if(bannedLoopholes != null) {
			for(int i = 0; i < bannedLoopholes.size(); i++) {
				removeBannedLoopholeTile(world, bannedLoopholes.get(i));
			}
		}

		// 3) 同步推进高温环境世界交互（冰/易燃建材/炸药热敏队列 + 局地冷羽平滑扩散 + 错峰推进室内相变冷源、非密闭腔体衰减与 ≥150°C 地面煎烤生食）
		tickHotWatchBlocks(world);
		tickAndPruneUnsealedHeat(world);
		tickAndPruneLocalCoolers(world);
		if((cycleCount % 2) == 0) {
			tickIndoorColdBlocks(world);
		} else if(hasPlayers) {
			tickHotFloorFoodCooking(world, players);
		}
	}

	private static Block cachedAirVentBlock;
	private static boolean airVentProbed = false;

	public static Block getSpaceAirVentBlock() {
		if(!airVentProbed) {
			airVentProbed = true;
			try {
				java.lang.reflect.Field f = com.hbm.blocks.ModBlocks.class.getField("air_vent");
				Object val = f.get(null);
				if(val instanceof Block) cachedAirVentBlock = (Block) val;
			} catch(Throwable ignored) {}
		}
		return cachedAirVentBlock;
	}

	public static boolean isBannedCoreboundLoopholeBlock(Block b) {
		if(b == null) return false;
		// 注：环境地下泵已解除禁令，专门用于 L4 外核海输入冷凝胶开采熔融铁镍流体（L1-L3 自动禁止白嫖地下水/沥青）
		if(b == com.hbm.blocks.ModBlocks.machine_intake
				|| b == com.hbm.blocks.ModBlocks.pump_steam
				|| b == com.hbm.blocks.ModBlocks.pump_electric
				|| b instanceof com.makentmgreatagain.europa.BlockPositiveAirScrubber
				|| b instanceof com.makentmgreatagain.europa.BlockAirCurtainEmitter) {
			return true;
		}
		Block av = getSpaceAirVentBlock();
		return av != null && b == av;
	}

	private static void removeBannedLoopholeTile(World world, TileEntity te) {
		if(world == null || te == null || te.isInvalid()) return;
		int x = te.xCoord, y = te.yCoord, z = te.zCoord;
		if(!isChunkLoadedFast(world, x >> 4, z >> 4)) return;
		Block cur = world.getBlock(x, y, z);
		if(!isBannedCoreboundLoopholeBlock(cur)) return;
		int meta = world.getBlockMetadata(x, y, z);
		boolean prevSafe = BlockDummyable.safeRem;
		try {
			BlockDummyable.safeRem = false;
			world.setBlockToAir(x, y, z);
		} finally {
			BlockDummyable.safeRem = prevSafe;
		}
		cur.dropBlockAsItem(world, x, y, z, meta, 0);
		if(world instanceof WorldServer) {
			((WorldServer) world).func_147487_a("smoke", x + 0.5D, y + 0.6D, z + 0.5D, 8, 0.3D, 0.3D, 0.3D, 0.02D);
		}
	}

	// =========================================================================
	// 3. 高温环境与世界交互（水/冰汽化回灌蒸汽、易燃建材烤焦、炸药热敏、地面煎烤）
	// =========================================================================

	/**
	 * 右键倒水桶拦截：环境 ≥100°C 时瞬间沸腾汽化；若处于气密舱内，真实注入 1000 mB 水蒸气并提供应急蒸发降温。
	 * @return true 表示已发生高温汽化并由本方法接管消耗水桶（调用方取消原版放水事件）。
	 */
	public static boolean tryVaporizeWaterBucket(World world, EntityPlayer player,
			int clickX, int clickY, int clickZ, int face, ItemStack held) {
		if(!CoreboundMode.isServerSaveActive() || world == null || world.isRemote || player == null || held == null) return false;
		if(!CoreboundMode.isCoreboundWorld(world) || held.getItem() != Items.water_bucket) return false;

		// 未潜行右键容器/机器/工作台/门/拉杆时优先放行原版交互，避免想开箱子却把水桶蒸干
		if(!player.isSneaking() && isInteractiveBlock(world, clickX, clickY, clickZ)) {
			return false;
		}

		int tx = clickX, ty = clickY, tz = clickZ;
		switch(face) {
		case 0: ty--; break;
		case 1: ty++; break;
		case 2: tz--; break;
		case 3: tz++; break;
		case 4: tx--; break;
		case 5: tx++; break;
		default: break;
		}
		if(ty < 1 || ty > 254) return false;
		float tempC = queryEffectiveTempC(world, tx, ty, tz);
		if(tempC >= WATER_BOIL_TEMP_C) {
			emitSteamVaporization(world, tx, ty, tz, 1000.0F, 30.0F);
			if(!player.capabilities.isCreativeMode) {
				player.inventory.setInventorySlotContents(player.inventory.currentItem, new ItemStack(Items.bucket));
				player.inventoryContainer.detectAndSendChanges();
			}
			return true;
		}
		if(tempC <= FREEZE_TEMP_C && EuropaCleanRoomManager.getRoomAtmosphereAt(world, tx, ty, tz) != null) {
			if(tryFreezeWaterAt(world, player, tx, ty, tz, face, held)) {
				if(!player.capabilities.isCreativeMode) {
					player.inventory.setInventorySlotContents(player.inventory.currentItem, new ItemStack(Items.bucket));
					player.inventoryContainer.detectAndSendChanges();
				}
				return true;
			}
		}
		return false;
	}

	/** 拦截对流体表面（如 L4 熔岩海）触发 RIGHT_CLICK_AIR 的水桶倾倒，防止绕过 ≥100°C 高温汽化或 0°C 冰冻。 */
	public static boolean tryVaporizeWaterBucketInAir(World world, EntityPlayer player, ItemStack held) {
		if(!CoreboundMode.isServerSaveActive() || world == null || world.isRemote || player == null || held == null) return false;
		if(!CoreboundMode.isCoreboundWorld(world) || held.getItem() != Items.water_bucket) return false;

		Vec3 start = Vec3.createVectorHelper(player.posX, player.posY + player.getEyeHeight(), player.posZ);
		Vec3 look = player.getLookVec();
		Vec3 end = start.addVector(look.xCoord * 5.0D, look.yCoord * 5.0D, look.zCoord * 5.0D);
		MovingObjectPosition hit = world.rayTraceBlocks(start, end, true);
		int tx, ty, tz;
		int hitFace = 1;
		if(hit != null && hit.typeOfHit == MovingObjectPosition.MovingObjectType.BLOCK) {
			tx = hit.blockX;
			ty = hit.blockY;
			tz = hit.blockZ;
			hitFace = hit.sideHit;
			if(!player.isSneaking() && isInteractiveBlock(world, tx, ty, tz)) return false;
			switch(hit.sideHit) {
			case 0: ty--; break;
			case 1: ty++; break;
			case 2: tz--; break;
			case 3: tz++; break;
			case 4: tx--; break;
			case 5: tx++; break;
			default: break;
			}
		} else {
			tx = MathHelper.floor_double(player.posX);
			ty = MathHelper.floor_double(player.posY + 0.5D);
			tz = MathHelper.floor_double(player.posZ);
		}
		if(ty < 1 || ty > 254) return false;
		float tempC = queryEffectiveTempC(world, tx, ty, tz);
		if(tempC >= WATER_BOIL_TEMP_C) {
			emitSteamVaporization(world, tx, ty, tz, 1000.0F, 30.0F);
			if(!player.capabilities.isCreativeMode) {
				player.inventory.setInventorySlotContents(player.inventory.currentItem, new ItemStack(Items.bucket));
				player.inventoryContainer.detectAndSendChanges();
			}
			return true;
		}
		if(tempC <= FREEZE_TEMP_C && EuropaCleanRoomManager.getRoomAtmosphereAt(world, tx, ty, tz) != null) {
			if(tryFreezeWaterAt(world, player, tx, ty, tz, hitFace, held)) {
				if(!player.capabilities.isCreativeMode) {
					player.inventory.setInventorySlotContents(player.inventory.currentItem, new ItemStack(Items.bucket));
					player.inventoryContainer.detectAndSendChanges();
				}
				return true;
			}
		}
		return false;
	}

	/** 0°C 密闭室内倒水直接凝结成冰（严格检查可替换性、无 TE 与玩家编辑权限，保障多人服安全）。 */
	private static boolean tryFreezeWaterAt(World world, EntityPlayer player, int x, int y, int z, int face, ItemStack held) {
		if(world == null || y < 1 || y > 254 || !isChunkLoadedFast(world, x >> 4, z >> 4)) return false;
		if(player != null && !player.canPlayerEdit(x, y, z, face, held)) return false;
		if(world.getTileEntity(x, y, z) != null) return false;
		Block cur = world.getBlock(x, y, z);
		if(cur != null && cur != Blocks.air && !cur.isReplaceable(world, x, y, z)
				&& cur != Blocks.water && cur != Blocks.flowing_water) {
			return false;
		}
		world.setBlock(x, y, z, Blocks.ice, 0, 3);
		registerColdBlock(world, x, y, z, Blocks.ice);
		emitWaterFreezeFx(world, x, y, z);
		return true;
	}

	private static void emitWaterFreezeFx(World world, int x, int y, int z) {
		world.playSoundEffect(x + 0.5D, y + 0.5D, z + 0.5D, "dig.glass", 0.75F, 1.25F);
		if(world instanceof WorldServer) {
			((WorldServer) world).func_147487_a("cloud", x + 0.5D, y + 0.65D, z + 0.5D, 10, 0.35D, 0.3D, 0.35D, 0.025D);
		}
	}

	private static boolean isInteractiveBlock(World world, int x, int y, int z) {
		if(world.getTileEntity(x, y, z) != null) return true;
		Block b = world.getBlock(x, y, z);
		if(b == null) return false;
		return b == Blocks.crafting_table || b == Blocks.anvil || b == Blocks.lever
				|| b == Blocks.wooden_button || b == Blocks.stone_button
				|| b instanceof BlockDoor || b instanceof BlockTrapDoor || b instanceof BlockDummyable;
	}

	/** 方块放置时的高温环境反应（水/冰/雪相变、≥180°C 易燃建材阴燃烤焦、≥220°C 炸药热敏失稳）。 */
	public static void onBlockPlacedInHeat(World world, int x, int y, int z, Block placed) {
		if(!CoreboundMode.isServerSaveActive() || world == null || world.isRemote || placed == null) return;
		if(!CoreboundMode.isCoreboundWorld(world)) return;
		if(world.getTileEntity(x, y, z) != null) return; // 绝不烧毁任何带 TileEntity 的木箱/机器/储罐

		float tempC = queryEffectiveTempC(world, x, y, z);

		// 1) 干冰块 & 水 / 冰 / 雪高温相变（密闭舱内的干冰/冰/浮冰转入相变冷源慢速吸热队列，不秒融）
		if(placed == CoreboundBlocks.dry_ice) {
			registerColdBlock(world, x, y, z, placed);
			return;
		}
		if(placed == Blocks.water || placed == Blocks.flowing_water) {
			if(tempC >= WATER_BOIL_TEMP_C) {
				world.setBlockToAir(x, y, z);
				emitSteamVaporization(world, x, y, z, 1000.0F, 30.0F);
			} else if(tempC <= FREEZE_TEMP_C && EuropaCleanRoomManager.getRoomAtmosphereAt(world, x, y, z) != null) {
				world.setBlock(x, y, z, Blocks.ice, 0, 3);
				registerColdBlock(world, x, y, z, Blocks.ice);
				emitWaterFreezeFx(world, x, y, z);
			}
			return;
		}
		if(placed == Blocks.ice || placed == Blocks.packed_ice) {
			if(EuropaCleanRoomManager.getRoomAtmosphereAt(world, x, y, z) != null) {
				registerColdBlock(world, x, y, z, placed);
				return;
			}
			if(tempC >= WATER_BOIL_TEMP_C) {
				world.setBlockToAir(x, y, z);
				emitSteamVaporization(world, x, y, z, 600.0F, 18.0F);
			} else if(tempC >= ICE_MELT_TEMP_C) {
				enqueueHotWatch(world.provider.dimensionId, x, y, z, WATCH_ICE_MELT, 6);
				world.playSoundEffect(x + 0.5D, y + 0.5D, z + 0.5D, "random.fizz", 0.45F, 1.35F);
			}
			return;
		}
		if(placed == Blocks.snow || placed == Blocks.snow_layer) {
			if(tempC >= WATER_BOIL_TEMP_C) {
				world.setBlockToAir(x, y, z);
				emitSteamVaporization(world, x, y, z, 600.0F, 18.0F);
			} else if(tempC >= ICE_MELT_TEMP_C) {
				enqueueHotWatch(world.provider.dimensionId, x, y, z, WATCH_ICE_MELT, 6);
				world.playSoundEffect(x + 0.5D, y + 0.5D, z + 0.5D, "random.fizz", 0.45F, 1.35F);
			}
			return;
		}

		// 2) ≥220°C 炸药 / TNT 高温热敏失稳（3.5s 嘶鸣预警，及时挖走可避免殉爆）
		if(tempC >= TNT_COOKOFF_TEMP_C && isHeatSensitiveExplosive(placed)) {
			enqueueHotWatch(world.provider.dimensionId, x, y, z, WATCH_TNT_COOKOFF, 7);
			world.playSoundEffect(x + 0.5D, y + 0.5D, z + 0.5D, "game.tnt.primed", 1.0F, 1.25F);
			if(world instanceof WorldServer) {
				((WorldServer) world).func_147487_a("smoke", x + 0.5D, y + 1.05D, z + 0.5D, 8, 0.25D, 0.2D, 0.25D, 0.02D);
			}
			return;
		}

		// 3) ≥180°C 易燃建材高温烤焦阴燃（绝不碰强化块/机器/箱子）
		if(tempC >= AUTO_IGNITE_TEMP_C && isFlammableNonTileBlock(world, x, y, z, placed)) {
			enqueueHotWatch(world.provider.dimensionId, x, y, z, WATCH_FLAMMABLE_CHAR, 8 + (x & 3));
			world.playSoundEffect(x + 0.5D, y + 0.5D, z + 0.5D, "random.fizz", 0.35F, 0.9F);
			if(world instanceof WorldServer) {
				((WorldServer) world).func_147487_a("smoke", x + 0.5D, y + 0.9D, z + 0.5D, 6, 0.3D, 0.2D, 0.3D, 0.02D);
			}
		}
	}

	private static void emitSteamVaporization(World world, int x, int y, int z, float steamMb, float coolDeltaC) {
		world.playSoundEffect(x + 0.5D, y + 0.5D, z + 0.5D, "random.fizz", 1.0F, 1.8F);
		if(world instanceof WorldServer) {
			((WorldServer) world).func_147487_a("cloud", x + 0.5D, y + 0.5D, z + 0.5D, 16, 0.45D, 0.45D, 0.45D, 0.05D);
			((WorldServer) world).func_147487_a("largesmoke", x + 0.5D, y + 0.6D, z + 0.5D, 8, 0.35D, 0.35D, 0.35D, 0.04D);
		}
		EuropaRoomAtmosphere room = EuropaCleanRoomManager.getRoomAtmosphereAt(world, x, y, z);
		if(room != null) {
			room.injectVentGasUnlimited(Fluids.STEAM, steamMb);
			room.applyActiveCoolingDelta(coolDeltaC);
		}
	}

	/** 注册室内/场地消耗型相变冷源块（干冰块 / 浮冰 / 冰）；供放置事件、randomTick 与房间首次重载扫描复用。 */
	public static void registerColdBlock(World world, int x, int y, int z, Block block) {
		if(!CoreboundMode.isServerSaveActive() || world == null || world.isRemote || block == null) return;
		if(!CoreboundMode.isCoreboundWorld(world)) return;
		byte kind = classifyColdBlockKind(block);
		if(kind == 0) return;
		long key = packPos(x, y, z);
		if(INDOOR_COLD_BLOCKS.containsKey(Long.valueOf(key))) return;
		if(INDOOR_COLD_BLOCKS.size() >= 512) return;
		// 基准寿命预算：干冰 200（约 3~5 分钟）、浮冰 170（约 3~4 分钟）、冰 120（约 2~3 分钟），越热烧越快
		float budget = (kind == 1) ? 200.0F : (kind == 2 ? 170.0F : 120.0F);
		INDOOR_COLD_BLOCKS.put(Long.valueOf(key), new ColdBlockEntry(world.provider.dimensionId, x, y, z, kind, budget));
	}

	private static byte classifyColdBlockKind(Block b) {
		if(b == CoreboundBlocks.dry_ice) return 1;
		if(b == Blocks.packed_ice) return 2;
		if(b == Blocks.ice) return 3;
		return 0;
	}

	/** 1 Hz 推进所有已登记的消耗型相变冷源（干冰块 -12°C / 浮冰 -10°C / 冰 -6°C，单舱叠加封顶 -45°C）。 */
	private static void tickIndoorColdBlocks(World world) {
		if(INDOOR_COLD_BLOCKS.isEmpty()) return;
		int dim = world.provider.dimensionId;
		IdentityHashMap<EuropaRoomAtmosphere, Float> roomRawCool = new IdentityHashMap<EuropaRoomAtmosphere, Float>();
		IdentityHashMap<EuropaRoomAtmosphere, Integer> roomCellCount = new IdentityHashMap<EuropaRoomAtmosphere, Integer>();

		Iterator<Map.Entry<Long, ColdBlockEntry>> it = INDOOR_COLD_BLOCKS.entrySet().iterator();
		while(it.hasNext()) {
			ColdBlockEntry e = it.next().getValue();
			if(e == null || e.dimId != dim) continue;
			if(!isChunkLoadedFast(world, e.x >> 4, e.z >> 4)) {
				// 区块已卸载则立即淘汰释放配额，区块重新加载后由干冰 updateTick 与房间重检自动补登
				it.remove();
				continue;
			}
			Block cur = world.getBlock(e.x, e.y, e.z);
			if(classifyColdBlockKind(cur) != e.kind) {
				it.remove();
				continue;
			}

			EuropaCleanRoomManager.RoomBoundsView view = EuropaCleanRoomManager.getRoomAndBoundsAt(world, e.x, e.y, e.z);
			if(view == null || view.atmosphere == null) {
				// 放在室外：干冰/冰暴露在高温地层中会快速升华/融化（约 15~25 秒）
				float outTemp = computeLocalOutdoorTempC(world, e.x, e.y, e.z);
				e.remainingBudget -= Math.max(4.0F, outTemp / 12.0F);
				if((cycleCount % 4) == 0 && world instanceof WorldServer) {
					((WorldServer) world).func_147487_a("cloud", e.x + 0.5D, e.y + 0.9D, e.z + 0.5D, 3, 0.3D, 0.2D, 0.3D, 0.02D);
				}
				if(e.remainingBudget <= 0.0F) {
					it.remove();
					world.setBlockToAir(e.x, e.y, e.z);
					world.playSoundEffect(e.x + 0.5D, e.y + 0.5D, e.z + 0.5D, "random.fizz", 0.55F, 1.45F);
					if(world instanceof WorldServer) {
						((WorldServer) world).func_147487_a("cloud", e.x + 0.5D, e.y + 0.5D, e.z + 0.5D, 10, 0.4D, 0.35D, 0.4D, 0.03D);
					}
				}
				continue;
			}

			EuropaRoomAtmosphere room = view.atmosphere;
			float outdoorTemp = computeLocalOutdoorTempC(world, e.x, e.y, e.z);
			float roomTempC = room.getDynamicTempC(outdoorTemp);

			// 0°C 密闭室内：冰与浮冰不再融化消耗（升温后自动恢复相变吸热融化）
			if((e.kind == 2 || e.kind == 3) && roomTempC <= FREEZE_TEMP_C) {
				continue;
			}

			// 累加本舱相变吸热冷量
			float blockCool = (e.kind == 1) ? 12.0F : (e.kind == 2 ? 10.0F : 6.0F);
			Float prevCool = roomRawCool.get(room);
			roomRawCool.put(room, Float.valueOf((prevCool != null ? prevCool.floatValue() : 0.0F) + blockCool));
			if(view.cells != null) {
				roomCellCount.put(room, Integer.valueOf(Math.max(1, view.cells.size())));
			}

			// 按当前室温计算消耗速率（20°C 慢耗 0.35/s，50°C 约 0.78/s → ~4 分钟，100°C 约 1.5/s → ~2.2 分钟）
			float burnRate = MathHelper.clamp_float(0.35F + Math.max(0.0F, roomTempC - 20.0F) / 70.0F, 0.35F, 2.4F);
			float actualConsumed = Math.min(e.remainingBudget, burnRate);
			e.remainingBudget -= actualConsumed;

			// 干冰块干式升华时按消耗比例向舱室缓释总计 2,000 mB 二氧化碳（沉底需底抽）
			if(e.kind == 1 && actualConsumed > 0.0F) {
				float co2Release = 2000.0F * (actualConsumed / e.maxBudget);
				room.injectVentGasUnlimited(Fluids.CARBONDIOXIDE, co2Release);
			}

			if((cycleCount % 6) == 0 && world instanceof WorldServer) {
				((WorldServer) world).func_147487_a("cloud", e.x + 0.5D, e.y + 0.95D, e.z + 0.5D, 2, 0.25D, 0.15D, 0.25D, 0.01D);
			}

			if(e.remainingBudget <= 0.0F) {
				it.remove();
				world.setBlockToAir(e.x, e.y, e.z);
				if(e.kind == 1) {
					// 干冰彻底升华：干爽白雾，零积水
					world.playSoundEffect(e.x + 0.5D, e.y + 0.5D, e.z + 0.5D, "random.fizz", 0.45F, 1.65F);
					if(world instanceof WorldServer) {
						((WorldServer) world).func_147487_a("cloud", e.x + 0.5D, e.y + 0.5D, e.z + 0.5D, 12, 0.4D, 0.35D, 0.4D, 0.025D);
					}
				} else if(roomTempC >= WATER_BOIL_TEMP_C) {
					// 冰/浮冰在 ≥100°C 舱内汽化为水蒸气
					emitSteamVaporization(world, e.x, e.y, e.z, 600.0F, 15.0F);
				} else {
					// 常规温和融化消散（不弄脏地板淹机器）
					world.playSoundEffect(e.x + 0.5D, e.y + 0.5D, e.z + 0.5D, "liquid.splash", 0.35F, 1.25F);
					if(world instanceof WorldServer) {
						((WorldServer) world).func_147487_a("splash", e.x + 0.5D, e.y + 0.5D, e.z + 0.5D, 8, 0.35D, 0.25D, 0.35D, 0.02D);
					}
				}
			}
		}

		// 将聚合后的相变冷量写入各房间（按房间体积稀释，严格封顶 45°C 不抢制冷机主力定位）
		for(Map.Entry<EuropaRoomAtmosphere, Float> re : roomRawCool.entrySet()) {
			EuropaRoomAtmosphere room = re.getKey();
			float raw = re.getValue().floatValue();
			Integer cc = roomCellCount.get(room);
			float volScale = Math.max(1.0F, (cc != null ? cc.intValue() : 96) / 96.0F);
			room.setPhaseChangeCoolingC(Math.min(45.0F, raw / volScale));
		}
	}

	private static boolean isIceOrSnowBlock(Block b) {
		return b == Blocks.ice || b == Blocks.packed_ice || b == Blocks.snow || b == Blocks.snow_layer;
	}

	private static boolean isHeatSensitiveExplosive(Block b) {
		if(b == Blocks.tnt) return true;
		String name = b.getUnlocalizedName();
		if(name == null) return false;
		String lower = name.toLowerCase(java.util.Locale.ROOT);
		if(lower.contains("machine") || lower.contains("crate") || lower.contains("ore")) return false;
		return lower.contains("tnt") || lower.contains("det_cord") || lower.contains("semtex")
				|| lower.contains("c4") || lower.contains("dynamite") || lower.contains("charge_");
	}

	private static boolean isFlammableNonTileBlock(World world, int x, int y, int z, Block b) {
		if(b == Blocks.crafting_table) return false; // 保护工作台，不因无 TE 被误烧
		if(CoreboundPhenomenaManager.isProtectedFromPhenomena(world, x, y, z)) return false;
		if(b == Blocks.hay_block || b == Blocks.bookshelf || b == Blocks.carpet || b == Blocks.wool
				|| b == Blocks.planks || b == Blocks.log || b == Blocks.log2
				|| b == Blocks.leaves || b == Blocks.leaves2 || b == Blocks.wooden_slab || b == Blocks.double_wooden_slab) {
			return true;
		}
		Material m = b.getMaterial();
		return m == Material.wood || m == Material.cloth || m == Material.leaves || m == Material.plants || m == Material.vine;
	}

	private static void enqueueHotWatch(int dimId, int x, int y, int z, byte kind, int halfSeconds) {
		for(int i = 0; i < HOT_WATCH_BLOCKS.size(); i++) {
			HotWatchEntry e = HOT_WATCH_BLOCKS.get(i);
			if(e.dimId == dimId && e.x == x && e.y == y && e.z == z) {
				e.halfSecondsLeft = Math.min(e.halfSecondsLeft, halfSeconds);
				return;
			}
		}
		if(HOT_WATCH_BLOCKS.size() >= 64) {
			// 优先淘汰最早的非炸药条目，防止用木板/冰块刷满队列顶掉正在倒计时的炸药预警
			int evictIdx = 0;
			for(int i = 0; i < HOT_WATCH_BLOCKS.size(); i++) {
				if(HOT_WATCH_BLOCKS.get(i).kind != WATCH_TNT_COOKOFF) {
					evictIdx = i;
					break;
				}
			}
			HOT_WATCH_BLOCKS.remove(evictIdx);
		}
		HOT_WATCH_BLOCKS.add(new HotWatchEntry(dimId, x, y, z, kind, halfSeconds));
	}

	private static void tickHotWatchBlocks(World world) {
		if(HOT_WATCH_BLOCKS.isEmpty()) return;
		int dim = world.provider.dimensionId;
		Iterator<HotWatchEntry> it = HOT_WATCH_BLOCKS.iterator();
		while(it.hasNext()) {
			HotWatchEntry e = it.next();
			if(e.dimId != dim) continue;
			if(!isChunkLoadedFast(world, e.x >> 4, e.z >> 4)) {
				it.remove();
				continue;
			}
			Block cur = world.getBlock(e.x, e.y, e.z);
			if(cur == null || cur == Blocks.air || world.getTileEntity(e.x, e.y, e.z) != null
					|| CoreboundPhenomenaManager.isProtectedFromPhenomena(world, e.x, e.y, e.z)) {
				it.remove();
				continue;
			}
			// 严格复核当前格方块类型是否仍与入队类型一致，杜绝玩家替换为强化块或多方块机器哑元格后被到期误删！
			if(e.kind == WATCH_ICE_MELT && !isIceOrSnowBlock(cur)) { it.remove(); continue; }
			if(e.kind == WATCH_FLAMMABLE_CHAR && !isFlammableNonTileBlock(world, e.x, e.y, e.z, cur)) { it.remove(); continue; }
			if(e.kind == WATCH_TNT_COOKOFF && !isHeatSensitiveExplosive(cur)) { it.remove(); continue; }

			float tempC = queryEffectiveTempC(world, e.x, e.y, e.z);
			e.halfSecondsLeft--;

			if(e.kind == WATCH_ICE_MELT) {
				if(tempC < ICE_MELT_TEMP_C) { it.remove(); continue; }
				if(world instanceof WorldServer) {
					((WorldServer) world).func_147487_a("smoke", e.x + 0.5D, e.y + 0.9D, e.z + 0.5D, 3, 0.3D, 0.2D, 0.3D, 0.02D);
				}
				if(e.halfSecondsLeft <= 0) {
					it.remove();
					if(tempC >= WATER_BOIL_TEMP_C || cur == Blocks.snow || cur == Blocks.snow_layer) {
						world.setBlockToAir(e.x, e.y, e.z);
						emitSteamVaporization(world, e.x, e.y, e.z, 500.0F, 12.0F);
					} else {
						world.setBlock(e.x, e.y, e.z, Blocks.flowing_water, 0, 3);
					}
				}
			} else if(e.kind == WATCH_FLAMMABLE_CHAR) {
				if(tempC < AUTO_IGNITE_TEMP_C) { it.remove(); continue; }
				if(world instanceof WorldServer) {
					((WorldServer) world).func_147487_a("largesmoke", e.x + 0.5D, e.y + 1.0D, e.z + 0.5D, 3, 0.35D, 0.25D, 0.35D, 0.02D);
					if(e.halfSecondsLeft <= 3) {
						((WorldServer) world).func_147487_a("flame", e.x + 0.5D, e.y + 0.9D, e.z + 0.5D, 4, 0.35D, 0.3D, 0.35D, 0.02D);
					}
				}
				if(e.halfSecondsLeft <= 0) {
					it.remove();
					boolean woodCharcoal = (cur == Blocks.log || cur == Blocks.log2 || cur == Blocks.planks);
					world.setBlockToAir(e.x, e.y, e.z);
					world.playSoundEffect(e.x + 0.5D, e.y + 0.5D, e.z + 0.5D, "fire.ignite", 0.9F, 0.85F);
					if(world instanceof WorldServer) {
						((WorldServer) world).func_147487_a("flame", e.x + 0.5D, e.y + 0.5D, e.z + 0.5D, 14, 0.45D, 0.45D, 0.45D, 0.04D);
					}
					if(woodCharcoal) {
						EntityItem charcoal = new EntityItem(world, e.x + 0.5D, e.y + 0.4D, e.z + 0.5D, new ItemStack(Items.coal, 1, 1));
						charcoal.delayBeforeCanPickup = 10;
						world.spawnEntityInWorld(charcoal);
					}
				}
			} else if(e.kind == WATCH_TNT_COOKOFF) {
				if(tempC < TNT_COOKOFF_TEMP_C) { it.remove(); continue; }
				if(world instanceof WorldServer) {
					((WorldServer) world).func_147487_a("flame", e.x + 0.5D, e.y + 1.05D, e.z + 0.5D, 5, 0.25D, 0.2D, 0.25D, 0.03D);
					((WorldServer) world).func_147487_a("largesmoke", e.x + 0.5D, e.y + 1.1D, e.z + 0.5D, 4, 0.25D, 0.2D, 0.25D, 0.02D);
				}
				if(e.halfSecondsLeft == 3) {
					world.playSoundEffect(e.x + 0.5D, e.y + 0.5D, e.z + 0.5D, "game.tnt.primed", 1.1F, 1.45F);
				}
				if(e.halfSecondsLeft <= 0) {
					it.remove();
					world.setBlockToAir(e.x, e.y, e.z);
					// 统一采用不毁机器/箱子/强化块的高温热解爆燃（严防无火 TNT 拆家漏洞）
					world.playSoundEffect(e.x + 0.5D, e.y + 0.5D, e.z + 0.5D, "random.explode", 1.25F, 1.10F);
					if(world instanceof WorldServer) {
						((WorldServer) world).func_147487_a("largeexplode", e.x + 0.5D, e.y + 0.5D, e.z + 0.5D, 3, 0.5D, 0.5D, 0.5D, 0.0D);
						((WorldServer) world).func_147487_a("flame", e.x + 0.5D, e.y + 0.5D, e.z + 0.5D, 28, 1.0D, 0.8D, 1.0D, 0.09D);
					}
					@SuppressWarnings("unchecked")
					List<EntityPlayer> near = world.getEntitiesWithinAABB(EntityPlayer.class,
							AxisAlignedBB.getBoundingBox(e.x - 4.5D, e.y - 3.5D, e.z - 4.5D, e.x + 5.5D, e.y + 4.5D, e.z + 5.5D));
					for(int i = 0; i < near.size(); i++) {
						EntityPlayer np = near.get(i);
						if(np == null || np.capabilities.isCreativeMode) continue;
						double dx = np.posX - (e.x + 0.5D);
						double dz = np.posZ - (e.z + 0.5D);
						double dist = Math.sqrt(dx * dx + dz * dz);
						if(dist < 0.15D) { dx = 0.0D; dz = 1.0D; dist = 1.0D; }
						np.motionX += (dx / dist) * 0.75D;
						np.motionY = Math.max(np.motionY, 0.35D);
						np.motionZ += (dz / dist) * 0.75D;
						np.velocityChanged = true;
						np.attackEntityFrom(DamageSource.onFire, 6.0F);
						np.setFire(4);
					}
				}
			}
		}
	}

	/** 高温地面煎烤（≥150°C，每 1 秒执行一次）：O(1) ItemFood 前置快筛杜绝扫全服熔炼表，掉落在炽热地面上的生食 3 秒烤熟。 */
	@SuppressWarnings("unchecked")
	private static void tickHotFloorFoodCooking(World world, List<EntityPlayer> players) {
		Set<Integer> seenItemIds = new HashSet<Integer>(16);
		for(int pi = 0; pi < players.size(); pi++) {
			EntityPlayer p = players.get(pi);
			if(p == null) continue;
			AxisAlignedBB box = AxisAlignedBB.getBoundingBox(
					p.posX - 14.0D, p.posY - 8.0D, p.posZ - 14.0D,
					p.posX + 14.0D, p.posY + 8.0D, p.posZ + 14.0D);
			List<EntityItem> items = world.getEntitiesWithinAABB(EntityItem.class, box);
			if(items == null || items.isEmpty()) continue;

			for(int i = 0; i < items.size(); i++) {
				EntityItem ei = items.get(i);
				if(ei == null || ei.isDead || !ei.onGround) continue;
				if(!seenItemIds.add(Integer.valueOf(ei.getEntityId()))) continue;

				ItemStack stack = ei.getEntityItem();
				if(stack == null || stack.stackSize <= 0) continue;
				// O(1) 类型快筛：99.9% 的矿石/碎岩/粉体/零件在此 1 纳秒短路，绝不扫全服 FurnaceRecipes
				if(!(stack.getItem() instanceof ItemFood)) continue;

				ItemStack result = FurnaceRecipes.smelting().getSmeltingResult(stack);
				if(result == null || !(result.getItem() instanceof ItemFood)) continue;

				int ix = MathHelper.floor_double(ei.posX);
				int iy = MathHelper.floor_double(ei.posY);
				int iz = MathHelper.floor_double(ei.posZ);
				if(!isChunkLoadedFast(world, ix >> 4, iz >> 4)) continue;
				float tempC = queryEffectiveTempC(world, ix, iy, iz);
				// 炽热硅盐熔渣表面即使在 L2 也足够烫熟生食
				Block floor = (iy > 1) ? world.getBlock(ix, iy - 1, iz) : null;
				if(tempC < FLOOR_COOK_TEMP_C && floor != CoreboundBlocks.silicate_slag) continue;

				NBTTagCompound tag = ei.getEntityData();
				int prog = tag.getInteger("mnga_floor_cook") + 1;
				if(world instanceof WorldServer) {
					((WorldServer) world).func_147487_a("smoke", ei.posX, ei.posY + 0.25D, ei.posZ, 2, 0.12D, 0.08D, 0.12D, 0.015D);
				}
				if(prog == 1 || prog == 2) {
					world.playSoundEffect(ei.posX, ei.posY, ei.posZ, "random.fizz", 0.35F, 1.55F);
				}
				if(prog >= 3) {
					ItemStack cooked = result.copy();
					cooked.stackSize = Math.min(cooked.getMaxStackSize(), stack.stackSize * Math.max(1, result.stackSize));
					ei.setEntityItemStack(cooked);
					tag.removeTag("mnga_floor_cook");
					world.playSoundEffect(ei.posX, ei.posY, ei.posZ, "random.fizz", 0.65F, 1.85F);
					if(world instanceof WorldServer) {
						((WorldServer) world).func_147487_a("flame", ei.posX, ei.posY + 0.25D, ei.posZ, 4, 0.15D, 0.10D, 0.15D, 0.02D);
					}
				} else {
					tag.setInteger("mnga_floor_cook", prog);
				}
			}
		}
	}

	/**
	 * 返回机器热分类：
	 * <ul>
	 *   <li>{@code 1} = 精密/电子/化工/储能/冷凝类（80°C 降效 / 150°C 停机 / 220°C 锁定并切断电/液/自动化物品接口，绝不烧毁）；</li>
	 *   <li>{@code 2} = 冶金/热工炉窑类（耐高温不锁死，≥100°C 享地热预热红利）；</li>
	 *   <li>{@code 0} = 忽略/耐热机械（管道、储罐、箱子、大气采集机、通风口、石磨、粉碎机、RTG）。</li>
	 * </ul>
	 */
	private static int classifyMachineThermalKind(TileEntity te) {
		if(te instanceof TileEntityMachineChemicalPlant
				|| te instanceof TileEntityMachineChemicalFactory
				|| te instanceof TileEntityMachineAssemblyMachine
				|| te instanceof TileEntityMachineAssemblyFactory
				|| te instanceof TileEntityMachinePrecAss
				|| te instanceof TileEntityMachinePUREX
				|| te instanceof TileEntityMachineCentrifuge
				|| te instanceof TileEntityMachineGasCent
				|| te instanceof TileEntityMachineMixer
				|| te instanceof TileEntityMachineCrystallizer
				|| te instanceof TileEntityMachineSolderingStation
				|| te instanceof TileEntityMachineArcWelder
				|| te instanceof TileEntityElectrolyser
				|| te instanceof TileEntityElectrolyzerReborn
				|| te instanceof TileEntityLargeCatalyticChemicalFactory
				|| te instanceof TileEntityLargeCentrifuge
				|| te instanceof TileEntityAcidOreWasher
				|| te instanceof TileEntityAdvancedAutocrafter
				|| te instanceof TileEntityBatteryBase
				|| te instanceof TileEntityMachineBattery
				|| te instanceof TileEntityCondenser) {
			return 1;
		}
		if(te instanceof TileEntityDiFurnace
				|| te instanceof TileEntityFurnaceCombination
				|| te instanceof TileEntityMachineElectricFurnace
				|| te instanceof TileEntityCrucible
				|| te instanceof TileEntityMachineRotaryFurnace
				|| te instanceof TileEntityMachineArcFurnaceLarge
				|| te instanceof TileEntityFurnaceBrick
				|| te instanceof TileEntityFurnaceIron
				|| te instanceof TileEntityFireboxBase
				|| te instanceof TileEntityFurnace) {
			return 2;
		}
		return 0;
	}

	/** 80°C ~ 149°C：精密/电子/储能类过热降效（有效加工速度降 ~25%~40%，电池出现热自放电）。 */
	private static void applySensitiveDerating(TileEntity te, float tempC) {
		float sev = MathHelper.clamp_float((tempC - DERATE_TEMP_C) / (OVERHEAT_PAUSE_C - DERATE_TEMP_C), 0.0F, 1.0F);
		double dragFrac = 0.25D + sev * 0.15D; // 25% ~ 40% 效率折损

		if(te instanceof TileEntityMachineChemicalPlant) {
			TileEntityMachineChemicalPlant cp = (TileEntityMachineChemicalPlant) te;
			if(cp.chemplantModule != null && cp.chemplantModule.progress > 0.02D) {
				cp.chemplantModule.progress = Math.max(0.0D, cp.chemplantModule.progress - 0.04D * dragFrac);
			}
		} else if(te instanceof TileEntityMachineChemicalFactory) {
			TileEntityMachineChemicalFactory cf = (TileEntityMachineChemicalFactory) te;
			if(cf.chemplantModule != null) {
				for(int i = 0; i < cf.chemplantModule.length; i++) {
					if(cf.chemplantModule[i] != null && cf.chemplantModule[i].progress > 0.02D) {
						cf.chemplantModule[i].progress = Math.max(0.0D, cf.chemplantModule[i].progress - 0.04D * dragFrac);
					}
				}
			}
		} else if(te instanceof TileEntityMachineAssemblyMachine) {
			TileEntityMachineAssemblyMachine am = (TileEntityMachineAssemblyMachine) te;
			if(am.assemblerModule != null && am.assemblerModule.progress > 0.02D) {
				am.assemblerModule.progress = Math.max(0.0D, am.assemblerModule.progress - 0.04D * dragFrac);
			}
		} else if(te instanceof TileEntityMachineAssemblyFactory) {
			TileEntityMachineAssemblyFactory af = (TileEntityMachineAssemblyFactory) te;
			if(af.assemblerModule != null) {
				for(int i = 0; i < af.assemblerModule.length; i++) {
					if(af.assemblerModule[i] != null && af.assemblerModule[i].progress > 0.02D) {
						af.assemblerModule[i].progress = Math.max(0.0D, af.assemblerModule[i].progress - 0.04D * dragFrac);
					}
				}
			}
		} else if(te instanceof TileEntityMachinePrecAss) {
			TileEntityMachinePrecAss pa = (TileEntityMachinePrecAss) te;
			if(pa.assemblerModule != null && pa.assemblerModule.progress > 0.02D) {
				pa.assemblerModule.progress = Math.max(0.0D, pa.assemblerModule.progress - 0.04D * dragFrac);
			}
		} else if(te instanceof TileEntityMachinePUREX) {
			TileEntityMachinePUREX px = (TileEntityMachinePUREX) te;
			if(px.purexModule != null && px.purexModule.progress > 0.02D) {
				px.purexModule.progress = Math.max(0.0D, px.purexModule.progress - 0.04D * dragFrac);
			}
		} else if(te instanceof TileEntityMachineCentrifuge) {
			TileEntityMachineCentrifuge c = (TileEntityMachineCentrifuge) te;
			if(c.progress > 4) {
				c.progress = Math.max(0, c.progress - (int) Math.round(10.0D * dragFrac));
			}
		} else if(te instanceof TileEntityMachineGasCent) {
			TileEntityMachineGasCent gc = (TileEntityMachineGasCent) te;
			if(gc.progress > 4) {
				gc.progress = Math.max(0, gc.progress - (int) Math.round(10.0D * dragFrac));
			}
		} else if(te instanceof TileEntityMachineMixer) {
			TileEntityMachineMixer mx = (TileEntityMachineMixer) te;
			if(mx.progress > 4) {
				mx.progress = Math.max(0, mx.progress - (int) Math.round(10.0D * dragFrac));
			}
		} else if(te instanceof TileEntityMachineCrystallizer) {
			TileEntityMachineCrystallizer cr = (TileEntityMachineCrystallizer) te;
			if(cr.progress > 4) {
				cr.progress = (short) Math.max(0, cr.progress - (int) Math.round(10.0D * dragFrac));
			}
		} else if(te instanceof TileEntityMachineSolderingStation) {
			TileEntityMachineSolderingStation ss = (TileEntityMachineSolderingStation) te;
			if(ss.progress > 4) {
				ss.progress = Math.max(0, ss.progress - (int) Math.round(10.0D * dragFrac));
			}
		} else if(te instanceof TileEntityMachineArcWelder) {
			TileEntityMachineArcWelder aw = (TileEntityMachineArcWelder) te;
			if(aw.progress > 4) {
				aw.progress = Math.max(0, aw.progress - (int) Math.round(10.0D * dragFrac));
			}
		} else if(te instanceof TileEntityElectrolyser) {
			TileEntityElectrolyser el = (TileEntityElectrolyser) te;
			if(el.progressFluid > 4) el.progressFluid = Math.max(0, el.progressFluid - (int) Math.round(10.0D * dragFrac));
			if(el.progressOre > 4) el.progressOre = Math.max(0, el.progressOre - (int) Math.round(10.0D * dragFrac));
		} else if(te instanceof TileEntityElectrolyzerReborn) {
			TileEntityElectrolyzerReborn er = (TileEntityElectrolyzerReborn) te;
			if(er.progress > 4) {
				er.progress = Math.max(0, er.progress - (int) Math.round(10.0D * dragFrac));
			}
		} else if(te instanceof TileEntityAcidOreWasher) {
			TileEntityAcidOreWasher aw = (TileEntityAcidOreWasher) te;
			if(aw.progress > 4.0F) {
				aw.progress = Math.max(0.0F, aw.progress - (float) (10.0D * dragFrac));
			}
		} else if(te instanceof TileEntityBatterySocket) {
			// 超级电容插槽 getPower() 含 scPowerMult 波动倍率，必须读取真实物品底仓电量后再扣减，绝不误把折算值回写蒸发 90% 电量
			TileEntityBatterySocket sock = (TileEntityBatterySocket) te;
			long realCur = TileEntityBatterySocket.powerFromStack(sock.slots[0]);
			if(realCur > 0L) {
				long loss = Math.max(50L, Math.round(realCur * (0.0004D + sev * 0.0004D)));
				sock.setPower(Math.max(0L, realCur - loss));
			}
		} else if(te instanceof TileEntityBatteryBase) {
			// 高温电池轻微热自放电（每 0.5 秒损失 ~0.04%~0.08% 电量）
			TileEntityBatteryBase bat = (TileEntityBatteryBase) te;
			long cur = bat.getPower();
			if(cur > 0L) {
				long loss = Math.max(50L, Math.round(cur * (0.0004D + sev * 0.0004D)));
				bat.setPower(Math.max(0L, cur - loss));
			}
		} else if(te instanceof TileEntityMachineBattery) {
			TileEntityMachineBattery bat = (TileEntityMachineBattery) te;
			long cur = bat.getPower();
			if(cur > 0L) {
				long loss = Math.max(50L, Math.round(cur * (0.0004D + sev * 0.0004D)));
				bat.setPower(Math.max(0L, cur - loss));
			}
		}
	}

	/** ≥150°C：热保护暂停运转（冻结加工进度不消耗成品，降温后自动恢复；≥220°C 同时由 ASM Hook 切断电/液/自动化物品接口）。 */
	private static void applySensitiveOverheatPause(TileEntity te) {
		if(te instanceof TileEntityMachineChemicalPlant) {
			TileEntityMachineChemicalPlant cp = (TileEntityMachineChemicalPlant) te;
			if(cp.chemplantModule != null) cp.chemplantModule.progress = 0.0D;
		} else if(te instanceof TileEntityMachineChemicalFactory) {
			TileEntityMachineChemicalFactory cf = (TileEntityMachineChemicalFactory) te;
			if(cf.chemplantModule != null) {
				for(int i = 0; i < cf.chemplantModule.length; i++) {
					if(cf.chemplantModule[i] != null) cf.chemplantModule[i].progress = 0.0D;
				}
			}
		} else if(te instanceof TileEntityMachineAssemblyMachine) {
			TileEntityMachineAssemblyMachine am = (TileEntityMachineAssemblyMachine) te;
			if(am.assemblerModule != null) am.assemblerModule.progress = 0.0D;
		} else if(te instanceof TileEntityMachineAssemblyFactory) {
			TileEntityMachineAssemblyFactory af = (TileEntityMachineAssemblyFactory) te;
			if(af.assemblerModule != null) {
				for(int i = 0; i < af.assemblerModule.length; i++) {
					if(af.assemblerModule[i] != null) af.assemblerModule[i].progress = 0.0D;
				}
			}
		} else if(te instanceof TileEntityMachinePrecAss) {
			TileEntityMachinePrecAss pa = (TileEntityMachinePrecAss) te;
			if(pa.assemblerModule != null) pa.assemblerModule.progress = 0.0D;
		} else if(te instanceof TileEntityMachinePUREX) {
			TileEntityMachinePUREX px = (TileEntityMachinePUREX) te;
			if(px.purexModule != null) px.purexModule.progress = 0.0D;
		} else if(te instanceof TileEntityMachineCentrifuge) {
			((TileEntityMachineCentrifuge) te).progress = 0;
		} else if(te instanceof TileEntityElectrolyser) {
			TileEntityElectrolyser el = (TileEntityElectrolyser) te;
			el.progressFluid = 0;
			el.progressOre = 0;
		} else if(te instanceof TileEntityElectrolyzerReborn) {
			((TileEntityElectrolyzerReborn) te).progress = 0;
		} else if(te instanceof TileEntityAcidOreWasher) {
			((TileEntityAcidOreWasher) te).progress = 0.0F;
		} else if(te instanceof TileEntityBatterySocket) {
			TileEntityBatterySocket sock = (TileEntityBatterySocket) te;
			long realCur = TileEntityBatterySocket.powerFromStack(sock.slots[0]);
			if(realCur > 0L) {
				sock.setPower(Math.max(0L, realCur - Math.max(200L, Math.round(realCur * 0.0025D))));
			}
		} else if(te instanceof TileEntityBatteryBase) {
			TileEntityBatteryBase bat = (TileEntityBatteryBase) te;
			long cur = bat.getPower();
			if(cur > 0L) {
				bat.setPower(Math.max(0L, cur - Math.max(200L, Math.round(cur * 0.0025D))));
			}
		} else if(te instanceof TileEntityMachineBattery) {
			TileEntityMachineBattery bat = (TileEntityMachineBattery) te;
			long cur = bat.getPower();
			if(cur > 0L) {
				bat.setPower(Math.max(0L, cur - Math.max(200L, Math.round(cur * 0.0025D))));
			}
		}
	}

	/** ≥100°C：冶金/热工炉窑地热预热红利（+15% ~ +35% 进度加速与燃料延燃；L4 外核对流热涌期翻倍）。 */
	private static void applyGeothermalFurnaceBonus(TileEntity te, float tempC) {
		float t = MathHelper.clamp_float((tempC - GEOTHERMAL_BONUS_C) / 150.0F, 0.0F, 1.0F);
		float bonusRate = 0.15F + t * 0.20F; // 15% .. 35%
		if(te.getWorldObj() != null && CoreboundPhenomenaManager.isUpwellingActiveAtY(te.getWorldObj(), te.yCoord)) {
			bonusRate *= 2.0F; // L4 外核对流热涌期地热红利翻倍
		}
		int extraTicks = Math.max(1, Math.round(10.0F * bonusRate)); // 每 10 tick 补 2~7 tick 进度

		if(te instanceof TileEntityDiFurnace) {
			TileEntityDiFurnace df = (TileEntityDiFurnace) te;
			if(df.progress > 0 && df.progress < 395) {
				df.progress = Math.min(395, df.progress + extraTicks);
			}
			if(df.fuel > 0 && (cycleCount % 3) == 0) {
				df.fuel += 1; // 延燃省燃料
			}
		} else if(te instanceof TileEntityFurnaceCombination) {
			TileEntityFurnaceCombination fc = (TileEntityFurnaceCombination) te;
			if(fc.heat < 4500 && tempC >= 120.0F) {
				fc.heat = Math.min(4500, fc.heat + Math.round(40.0F * (1.0F + t)));
			}
			if(fc.wasOn && fc.progress > 0 && fc.progress < TileEntityFurnaceCombination.processTime - 120) {
				fc.progress += Math.round(180.0F * bonusRate);
			}
		} else if(te instanceof TileEntityMachineElectricFurnace) {
			TileEntityMachineElectricFurnace ef = (TileEntityMachineElectricFurnace) te;
			if(ef.progress > 0 && ef.progress < 95) {
				ef.progress = Math.min(95, ef.progress + extraTicks);
			}
		} else if(te instanceof TileEntityCrucible) {
			TileEntityCrucible cr = (TileEntityCrucible) te;
			int ambientHeatCap = Math.min(TileEntityCrucible.maxHeat / 3, Math.round(tempC * 65.0F));
			if(cr.heat < ambientHeatCap) {
				cr.heat = Math.min(ambientHeatCap, cr.heat + Math.round(120.0F * (1.0F + t)));
			}
		} else if(te instanceof TileEntityMachineRotaryFurnace) {
			TileEntityMachineRotaryFurnace rf = (TileEntityMachineRotaryFurnace) te;
			if(rf.isProgressing && rf.progress > 0.0F && rf.progress < 0.96F) {
				rf.progress = Math.min(0.96F, rf.progress + 0.015F * bonusRate);
			}
			if(rf.burnTime > 0 && (cycleCount % 2) == 0) {
				rf.burnTime += extraTicks;
			}
		} else if(te instanceof TileEntityMachineArcFurnaceLarge) {
			TileEntityMachineArcFurnaceLarge af = (TileEntityMachineArcFurnaceLarge) te;
			if(af.isProgressing && af.progress > 0.0F && af.progress < 0.96F) {
				af.progress = Math.min(0.96F, af.progress + 0.018F * bonusRate);
			}
		} else if(te instanceof TileEntityFurnaceBrick) {
			TileEntityFurnaceBrick fb = (TileEntityFurnaceBrick) te;
			if(fb.burnTime > 0 && (cycleCount % 2) == 0) fb.burnTime += extraTicks;
		} else if(te instanceof TileEntityFurnaceIron) {
			TileEntityFurnaceIron fi = (TileEntityFurnaceIron) te;
			if(fi.burnTime > 0 && (cycleCount % 2) == 0) fi.burnTime += extraTicks;
		} else if(te instanceof TileEntityFireboxBase) {
			TileEntityFireboxBase fbx = (TileEntityFireboxBase) te;
			if(fbx.burnTime > 0 && (cycleCount % 2) == 0) fbx.burnTime += extraTicks;
		} else if(te instanceof TileEntityFurnace) {
			TileEntityFurnace vf = (TileEntityFurnace) te;
			if(vf.furnaceBurnTime > 0 && (cycleCount % 2) == 0) vf.furnaceBurnTime += extraTicks;
			if(vf.furnaceCookTime > 0 && vf.furnaceCookTime < 194) {
				vf.furnaceCookTime = Math.min(194, vf.furnaceCookTime + extraTicks);
			}
		}
	}

	private static boolean isChunkLoadedFast(World world, int cx, int cz) {
		if(world instanceof WorldServer) {
			return ((WorldServer) world).theChunkProviderServer.chunkExists(cx, cz);
		}
		return world.blockExists(cx << 4, 64, cz << 4);
	}
}
