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
		float radius;
		float radiusSq;
		float maxCoolingC;
		long expireTick;

		LocalCoolerEntry(int dimId, int x, int y, int z, float radius, float maxCoolingC, long expireTick) {
			this.dimId = dimId;
			this.x = x;
			this.y = y;
			this.z = z;
			this.radius = radius;
			this.radiusSq = radius * radius;
			this.maxCoolingC = maxCoolingC;
			this.expireTick = expireTick;
		}
	}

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
	/** 室外局地主动制冷气泡表（预留给制冷机在非密闭区形成局地低温罩，上限 128 台，3 秒无心跳自动过期）。 */
	private static final Map<Long, LocalCoolerEntry> LOCAL_COOLERS = new HashMap<Long, LocalCoolerEntry>();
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
		}
	}

	/** 区块卸载回调：立即清理已卸载区块的过热缓存条目，杜绝内存泄漏。 */
	public static void onChunkUnload(int dimId, int cx, int cz) {
		if(dimId != 0) return;
		if(PAUSED_BY_CHUNK.isEmpty() && LOCKED_BY_CHUNK.isEmpty()) return;
		Long cKey = Long.valueOf(packChunk(cx, cz));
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
	 * 计算指定坐标处的真实室外环境温度（°C）：
	 * <ul>
	 *   <li>纵深基底温梯（L1 38~62 / L2 62~125 / L3 125~245 / L4 245~520°C）；</li>
	 *   <li>外核地磁暴活跃期焦耳热浪（L2 +10 / L3 +30 / L4 +55°C）；</li>
	 *   <li>周边 6 格内岩浆海/超临界黑烟囱/炽热熔渣的局地热辐射叠加（最高 +75°C，零强制加载区块）。</li>
	 * </ul>
	 */
	public static float computeLocalOutdoorTempC(World world, int x, int y, int z) {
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
	 * 供室外主动制冷机每秒上报一次局地冷源脉冲（3 秒无续租自动失效，零 TE 拆毁残留风险）。
	 */
	public static void registerOutdoorCoolerPulse(World world, int x, int y, int z, float radius, float maxCoolingC) {
		if(!CoreboundMode.isServerSaveActive() || world == null || world.isRemote) return;
		if(!CoreboundMode.isCoreboundWorld(world)) return;
		if(radius < 1.0F || maxCoolingC <= 0.0F) return;
		float clampedR = Math.min(24.0F, radius);
		float clampedCool = Math.min(180.0F, maxCoolingC);
		long key = packPos(x, y, z);
		long expire = world.getTotalWorldTime() + 60L;
		LocalCoolerEntry ex = LOCAL_COOLERS.get(Long.valueOf(key));
		if(ex != null) {
			ex.radius = clampedR;
			ex.radiusSq = clampedR * clampedR;
			ex.maxCoolingC = clampedCool;
			ex.expireTick = expire;
			return;
		}
		if(LOCAL_COOLERS.size() >= 128) return;
		LOCAL_COOLERS.put(Long.valueOf(key), new LocalCoolerEntry(
				world.provider.dimensionId, x, y, z, clampedR, clampedCool, expire));
	}

	private static float sampleOutdoorCoolerReduction(World world, int x, int y, int z) {
		int dim = world.provider.dimensionId;
		long now = world.getTotalWorldTime();
		float total = 0.0F;
		for(LocalCoolerEntry e : LOCAL_COOLERS.values()) {
			if(e == null || e.dimId != dim || now > e.expireTick) continue;
			float dx = x - e.x;
			float dy = y - e.y;
			float dz = z - e.z;
			float distSq = dx * dx + dy * dy + dz * dz;
			if(distSq >= e.radiusSq) continue;
			float falloff = 1.0F - (float) Math.sqrt(distSq) / e.radius;
			float shield = computeOutdoorThermalTransmission(world, x, y, z, e.x, e.y, e.z);
			total += e.maxCoolingC * falloff * shield;
			if(total >= 180.0F) return 180.0F;
		}
		return total;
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

	private static void pruneExpiredOutdoorCoolers(World world) {
		if(LOCAL_COOLERS.isEmpty()) return;
		long now = world.getTotalWorldTime();
		Iterator<LocalCoolerEntry> it = LOCAL_COOLERS.values().iterator();
		while(it.hasNext()) {
			LocalCoolerEntry e = it.next();
			if(e == null || now > e.expireTick) it.remove();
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

	/** 查询世界某坐标当前的有效环境温度（密闭室内读动态室温并叠加高挑舱室垂直温梯，室外读综合岩温）。 */
	public static float queryEffectiveTempC(World world, int x, int y, int z) {
		float localOut = computeLocalOutdoorTempC(world, x, y, z);
		EuropaCleanRoomManager.RoomBoundsView view = EuropaCleanRoomManager.getRoomAndBoundsAt(world, x, y, z);
		if(view != null && view.atmosphere != null) {
			return CoreboundRoomPhysics.sampleRoomTempAtHeight(view.atmosphere, y, view.minY, view.maxY, localOut);
		}
		return localOut;
	}

	// =========================================================================
	// 2. 机器热态周期步进（每 10 tick = 0.5 秒运行一次，仅覆盖玩家周边 ≤4 区块）
	// =========================================================================

	@SuppressWarnings("unchecked")
	public static void tickWorldMachines(World world) {
		if(!CoreboundMode.isServerSaveActive()) return;
		if(world == null || world.isRemote || !CoreboundMode.isCoreboundWorld(world)) return;
		List<EntityPlayer> players = world.playerEntities;
		if(players == null || players.isEmpty()) return;

		cycleCount++;
		Set<Long> visitedChunks = new HashSet<Long>(64);
		boolean stateChanged = false;
		List<TileEntity> bannedLoopholes = null;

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
						if(updateChunkBucket(PAUSED_BY_CHUNK, cKey, null)) stateChanged = true;
						if(updateChunkBucket(LOCKED_BY_CHUNK, cKey, null)) stateChanged = true;
						continue;
					}

					Set<Long> chunkPaused = null;
					Set<Long> chunkLocked = null;

					// 仅读取区块 TE 列表，破坏操作全部延后至循环外执行避免 CME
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
						if(kind == 0) continue; // 白名单秒滤 90%+ 管道/电缆/箱子/装饰块

						int tx = te.xCoord, ty = te.yCoord, tz = te.zCoord;
						// L1 室外最高 ~62°C，且房间内只有在房间动态温 ≥80°C 时才需处理；快速跳过低温区域
						EuropaCleanRoomManager.RoomBoundsView rView = EuropaCleanRoomManager.getRoomAndBoundsAt(world, tx, ty, tz);
						float tempC;
						if(rView != null && rView.atmosphere != null) {
							tempC = CoreboundRoomPhysics.sampleRoomTempAtHeight(
									rView.atmosphere, ty, rView.minY, rView.maxY,
									CoreboundEnvironmentManager.computeOutdoorTempC(ty));
						} else {
							if(ty >= 215 && kind == 1) continue; // 高层 L1 极难触及 80°C，快速跳过提速
							tempC = computeLocalOutdoorTempC(world, tx, ty, tz);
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
			}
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
		if(bannedLoopholes != null) {
			for(int i = 0; i < bannedLoopholes.size(); i++) {
				removeBannedLoopholeTile(world, bannedLoopholes.get(i));
			}
		}

		// 3) 同步推进高温环境世界交互（冰/易燃建材/炸药热敏队列 + 错峰推进室内相变冷源与 ≥150°C 地面煎烤生食）
		tickHotWatchBlocks(world);
		if((cycleCount % 20) == 0) {
			pruneExpiredOutdoorCoolers(world);
		}
		if((cycleCount % 2) == 0) {
			tickIndoorColdBlocks(world);
		} else {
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
		if(tempC < WATER_BOIL_TEMP_C) return false;

		emitSteamVaporization(world, tx, ty, tz, 1000.0F, 30.0F);
		if(!player.capabilities.isCreativeMode) {
			player.inventory.setInventorySlotContents(player.inventory.currentItem, new ItemStack(Items.bucket));
			player.inventoryContainer.detectAndSendChanges();
		}
		return true;
	}

	/** 拦截对流体表面（如 L4 熔岩海）触发 RIGHT_CLICK_AIR 的水桶倾倒，防止绕过 ≥100°C 高温汽化。 */
	public static boolean tryVaporizeWaterBucketInAir(World world, EntityPlayer player, ItemStack held) {
		if(!CoreboundMode.isServerSaveActive() || world == null || world.isRemote || player == null || held == null) return false;
		if(!CoreboundMode.isCoreboundWorld(world) || held.getItem() != Items.water_bucket) return false;

		Vec3 start = Vec3.createVectorHelper(player.posX, player.posY + player.getEyeHeight(), player.posZ);
		Vec3 look = player.getLookVec();
		Vec3 end = start.addVector(look.xCoord * 5.0D, look.yCoord * 5.0D, look.zCoord * 5.0D);
		MovingObjectPosition hit = world.rayTraceBlocks(start, end, true);
		int tx, ty, tz;
		if(hit != null && hit.typeOfHit == MovingObjectPosition.MovingObjectType.BLOCK) {
			tx = hit.blockX;
			ty = hit.blockY;
			tz = hit.blockZ;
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
		if(tempC < WATER_BOIL_TEMP_C) return false;

		emitSteamVaporization(world, tx, ty, tz, 1000.0F, 30.0F);
		if(!player.capabilities.isCreativeMode) {
			player.inventory.setInventorySlotContents(player.inventory.currentItem, new ItemStack(Items.bucket));
			player.inventoryContainer.detectAndSendChanges();
		}
		return true;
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
		if(INDOOR_COLD_BLOCKS.size() >= 256) return;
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
			if(!isChunkLoadedFast(world, e.x >> 4, e.z >> 4)) continue;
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
		} else if(te instanceof TileEntityMachinePrecAss) {
			TileEntityMachinePrecAss pa = (TileEntityMachinePrecAss) te;
			if(pa.assemblerModule != null && pa.assemblerModule.progress > 0.02D) {
				pa.assemblerModule.progress = Math.max(0.0D, pa.assemblerModule.progress - 0.04D * dragFrac);
			}
		} else if(te instanceof TileEntityMachineCentrifuge) {
			TileEntityMachineCentrifuge c = (TileEntityMachineCentrifuge) te;
			if(c.progress > 4) {
				c.progress = Math.max(0, c.progress - (int) Math.round(10.0D * dragFrac));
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
