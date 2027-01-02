package com.makentmgreatagain.europa;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Set;

import com.hbm.blocks.BlockDummyable;
import com.hbm.blocks.generic.BlockDoorGeneric;
import com.hbm.blocks.generic.BlockGrate;
import com.hbm.blocks.generic.BlockMush;
import com.hbm.blocks.generic.BlockNTMFlower;
import com.hbm.blocks.generic.BlockNTMGlass;
import com.hbm.blocks.generic.BlockNTMGlassCT;
import com.hbm.blocks.generic.BlockNTMGlassPane;
import com.hbm.blocks.generic.BlockTallPlant;
import com.hbm.handler.MultiblockHandlerXR;
import com.hbm.lib.ModDamageSource;
import com.hbm.tileentity.TileEntityDoorGeneric;
import com.hbm.tileentity.machine.TileEntityDiFurnace;
import com.hbm.tileentity.machine.TileEntityFireboxBase;
import com.hbm.tileentity.machine.TileEntityFurnaceBrick;
import com.hbm.tileentity.machine.TileEntityFurnaceIron;
import com.hbm.tileentity.machine.TileEntityHeaterOilburner;
import com.hbm.tileentity.machine.TileEntityMachineArcFurnaceLarge;
import com.hbm.tileentity.machine.TileEntityMachineArcWelder;
import com.hbm.tileentity.machine.TileEntityMachineWoodBurner;
import com.hbm.tileentity.machine.oil.TileEntityMachineGasFlare;
import com.hbm.util.ContaminationUtil;
import com.hbm.util.ContaminationUtil.ContaminationType;
import com.hbm.util.ContaminationUtil.HazardType;
import com.makentmgreatagain.blocks.BlockAlexandriteGlassPane;
import com.makentmgreatagain.blocks.BlockAlexandritePhaseBrick;
import com.makentmgreatagain.blocks.BlockErbiumGlass;
import com.makentmgreatagain.corebound.CoreboundBlocks;
import com.makentmgreatagain.corebound.CoreboundEnvironmentManager;
import com.makentmgreatagain.corebound.CoreboundMode;
import com.makentmgreatagain.corebound.CoreboundRoomPhysics;
import com.makentmgreatagain.hook.EuropaPollutionHook;
import com.makentmgreatagain.init.ModBlocks;

import net.minecraft.block.Block;
import net.minecraft.block.BlockCactus;
import net.minecraft.block.BlockCocoa;
import net.minecraft.block.BlockCrops;
import net.minecraft.block.BlockDoor;
import net.minecraft.block.BlockDoublePlant;
import net.minecraft.block.BlockFence;
import net.minecraft.block.BlockFlower;
import net.minecraft.block.BlockGlass;
import net.minecraft.block.BlockGrass;
import net.minecraft.block.BlockMushroom;
import net.minecraft.block.BlockMycelium;
import net.minecraft.block.BlockNetherWart;
import net.minecraft.block.BlockReed;
import net.minecraft.block.BlockSapling;
import net.minecraft.block.BlockStainedGlass;
import net.minecraft.block.BlockStem;
import net.minecraft.block.BlockTallGrass;
import net.minecraft.block.BlockTrapDoor;
import net.minecraft.block.IGrowable;
import net.minecraft.block.material.Material;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.EnumCreatureAttribute;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.init.Blocks;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;
import net.minecraft.potion.Potion;
import net.minecraft.potion.PotionEffect;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.tileentity.TileEntityFurnace;
import net.minecraft.util.AxisAlignedBB;
import net.minecraft.util.ChatComponentTranslation;
import net.minecraft.util.DamageSource;
import net.minecraft.util.EnumChatFormatting;
import net.minecraft.util.MathHelper;
import net.minecraft.world.World;
import net.minecraft.world.WorldSavedData;
import net.minecraft.world.WorldServer;
import net.minecraft.world.chunk.Chunk;
import net.minecraftforge.common.IPlantable;
import net.minecraftforge.common.util.Constants;
import net.minecraftforge.common.util.ForgeDirection;

/**
 * 「欧罗巴失联」严密气密洁净室空间管理器与 6 向有限泛洪检测器。
 *
 * <p>严格气密原则（无空气幕捷径）：</p>
 * <ul>
 *   <li>完整实心方块、玻璃（含铒玻璃/硼玻璃/铅玻璃/原版玻璃）视为气密屏障；</li>
 *   <li>HBM 电动气密门 ({@link BlockDoorGeneric}) 与原版门/活板门仅在<strong>完全关闭</strong>时气密，打开即放行气体；</li>
 *   <li>钢格栅、栅栏、楼梯、床、农作物、灯具、标牌等非完整方块视为室内透气空间；</li>
 *   <li>单台洗涤机以自身 2×3×2 碰撞体积为中心，向前后左右上下各扩展 <b>48 格</b>（最大 98×99×98，{@link #MAX_SEALED_VOLUME} 格），超出范围或触及世界顶底即判为气密泄漏。</li>
 * </ul>
 */
public final class EuropaCleanRoomManager {

	/** 单台正压空气洗涤机 6 向泛洪的最大搜索边界半径（48 格）。 */
	public static final int RANGE_RADIUS = 48;
	/** 单舱室任意单轴允许的最大跨度（48 格，超限即判为空间过大，强制用隔墙与气闸门分舱）。 */
	public static final int MAX_ROOM_SPAN = 48;
	private static final int MAX_GRID_XZ = 2 + RANGE_RADIUS * 2; // 98
	private static final int MAX_GRID_Y  = 3 + RANGE_RADIUS * 2; // 99
	/** 单台正压空气洗涤机可稳定维持的最大密闭洁净体积（48×48×48 = 110,592 格；兼顾大型工业厂房与零装箱位图高速 BFS）。 */
	public static final int MAX_SEALED_VOLUME = MAX_ROOM_SPAN * MAX_ROOM_SPAN * MAX_ROOM_SPAN;

	/** 单次 tickResidualZones 最多执行的完整拓扑 BFS 次数（超额房间顺延下轮公平轮询，气池与室温照常结算不断档）。 */
	private static final int MAX_RESIDUAL_BFS_PER_TICK = 2;
	private static int residualScanCursor = 0;

	/** 不可变区块级房间空间索引快照条目：无锁、非房间覆盖区块 O(1) 秒返 null，房间变更时惰性重建。 */
	private static final class RoomIndexEntry {
		final EuropaRoomAtmosphere atmosphere;
		final CleanCellVolume cells;
		final int minY;
		final int maxY;

		RoomIndexEntry(EuropaRoomAtmosphere atmosphere, CleanCellVolume cells) {
			this.atmosphere = atmosphere;
			this.cells = cells;
			this.minY = cells.minY;
			this.maxY = cells.minY + Math.max(0, cells.sizeY - 1);
		}
	}

	private static final java.util.concurrent.ConcurrentHashMap<Integer, Map<Long, RoomIndexEntry[]>> SPATIAL_INDEX_BY_DIM =
			new java.util.concurrent.ConcurrentHashMap<Integer, Map<Long, RoomIndexEntry[]>>();

	private static long packChunkKey(int cx, int cz) {
		return (((long) cx) << 32) | (cz & 0xFFFFFFFFL);
	}

	private static void invalidateSpatialIndex(int dim) {
		SPATIAL_INDEX_BY_DIM.remove(Integer.valueOf(dim));
	}

	private static void indexEntryToChunks(Map<Long, List<RoomIndexEntry>> map, RoomIndexEntry entry) {
		CleanCellVolume c = entry.cells;
		int minCx = c.minX >> 4;
		int maxCx = (c.minX + Math.max(0, c.sizeX - 1)) >> 4;
		int minCz = c.minZ >> 4;
		int maxCz = (c.minZ + Math.max(0, c.sizeZ - 1)) >> 4;
		for(int cx = minCx; cx <= maxCx; cx++) {
			for(int cz = minCz; cz <= maxCz; cz++) {
				Long ck = Long.valueOf(packChunkKey(cx, cz));
				List<RoomIndexEntry> bucket = map.get(ck);
				if(bucket == null) {
					bucket = new ArrayList<RoomIndexEntry>(2);
					map.put(ck, bucket);
				}
				bucket.add(entry);
			}
		}
	}

	private static Map<Long, RoomIndexEntry[]> getSpatialIndex(int dim) {
		Integer key = Integer.valueOf(dim);
		Map<Long, RoomIndexEntry[]> idx = SPATIAL_INDEX_BY_DIM.get(key);
		if(idx != null) return idx;
		synchronized(CLEAN_ZONES) {
			idx = SPATIAL_INDEX_BY_DIM.get(key);
			if(idx != null) return idx;
			Map<Long, List<RoomIndexEntry>> temp = new HashMap<Long, List<RoomIndexEntry>>();
			Map<Long, CleanZone> cMap = CLEAN_ZONES.get(dim);
			if(cMap != null && !cMap.isEmpty()) {
				for(CleanZone zone : cMap.values()) {
					if(zone == null || zone.atmosphere == null || zone.cells == null || zone.cells.isEmpty()) continue;
					indexEntryToChunks(temp, new RoomIndexEntry(zone.atmosphere, zone.cells));
				}
			}
			Map<Long, ResidualZone> rMap = RESIDUAL_ZONES.get(dim);
			if(rMap != null && !rMap.isEmpty()) {
				for(ResidualZone rz : rMap.values()) {
					if(rz == null || rz.atmosphere == null || rz.cells == null || rz.cells.isEmpty()) continue;
					indexEntryToChunks(temp, new RoomIndexEntry(rz.atmosphere, rz.cells));
				}
			}
			if(temp.isEmpty()) {
				idx = java.util.Collections.emptyMap();
			} else {
				Map<Long, RoomIndexEntry[]> built = new HashMap<Long, RoomIndexEntry[]>(temp.size() * 2);
				for(Map.Entry<Long, List<RoomIndexEntry>> e : temp.entrySet()) {
					List<RoomIndexEntry> list = e.getValue();
					built.put(e.getKey(), list.toArray(new RoomIndexEntry[list.size()]));
				}
				idx = built;
			}
			SPATIAL_INDEX_BY_DIM.put(key, idx);
			return idx;
		}
	}

	private static final int GRID_SIZE = MAX_GRID_XZ * MAX_GRID_Y * MAX_GRID_XZ;

	private static final int[][] DIRS = new int[][] {
		{ 1, 0, 0 }, { -1, 0, 0 },
		{ 0, 1, 0 }, { 0, -1, 0 },
		{ 0, 0, 1 }, { 0, 0, -1 }
	};

	/** 紧凑位图化的密闭三维体素集合：满 48×48×48 仅占 ~13.8 KB，O(1) 无装箱查询。 */
	public static final class CleanCellVolume {
		public static final CleanCellVolume EMPTY = new CleanCellVolume(0, 0, 0, 0, 0, 0, new long[0], 0);

		final int minX, minY, minZ;
		final int sizeX, sizeY, sizeZ;
		final long[] bits;
		final int count;

		CleanCellVolume(int minX, int minY, int minZ, int sizeX, int sizeY, int sizeZ, long[] bits, int count) {
			this.minX = minX;
			this.minY = minY;
			this.minZ = minZ;
			this.sizeX = sizeX;
			this.sizeY = sizeY;
			this.sizeZ = sizeZ;
			this.bits = bits;
			this.count = count;
		}

		public int size() {
			return count;
		}

		public boolean isEmpty() {
			return count <= 0;
		}

		public int getMinX() { return minX; }
		public int getMinY() { return minY; }
		public int getMinZ() { return minZ; }
		public int getSizeX() { return sizeX; }
		public int getSizeY() { return sizeY; }
		public int getSizeZ() { return sizeZ; }
		public int getTotalBBoxCells() { return sizeX * sizeY * sizeZ; }

		/** O(1) 本地偏移查询（不越界、无装箱）。 */
		public boolean containsLocal(int dx, int dy, int dz) {
			if(dx < 0 || dx >= sizeX || dy < 0 || dy >= sizeY || dz < 0 || dz >= sizeZ) return false;
			int idx = (dy * sizeZ + dz) * sizeX + dx;
			return (bits[idx >>> 6] & (1L << (idx & 63))) != 0L;
		}

		/** O(1) 按线性位图下标判断该体素是否属于本密闭室。 */
		public boolean containsIndex(int idx) {
			if(idx < 0 || idx >= sizeX * sizeY * sizeZ) return false;
			return (bits[idx >>> 6] & (1L << (idx & 63))) != 0L;
		}

		/** 该室内格是否紧贴地面（正下方不在本密闭室内）。 */
		public boolean isFloorLocal(int dx, int dy, int dz) {
			return !containsLocal(dx, dy - 1, dz);
		}

		/** 该室内格是否紧贴天花板（正上方不在本密闭室内）。 */
		public boolean isCeilingLocal(int dx, int dy, int dz) {
			return !containsLocal(dx, dy + 1, dz);
		}

		/** 该室内格是否紧贴四向墙面（任一水平邻格不在本密闭室内）。 */
		public boolean isWallLocal(int dx, int dy, int dz) {
			return !containsLocal(dx - 1, dy, dz)
					|| !containsLocal(dx + 1, dy, dz)
					|| !containsLocal(dx, dy, dz - 1)
					|| !containsLocal(dx, dy, dz + 1);
		}

		/** 返回体素包围盒到给定原点的最大切比雪夫距离（用于航天版 AtmosphereBlob 半径收敛）。 */
		public int getMaxDistanceFrom(int ox, int oy, int oz) {
			if(isEmpty()) return 0;
			int maxDx = Math.max(Math.abs(minX - ox), Math.abs((minX + sizeX - 1) - ox));
			int maxDy = Math.max(Math.abs(minY - oy), Math.abs((minY + sizeY - 1) - oy));
			int maxDz = Math.max(Math.abs(minZ - oz), Math.abs((minZ + sizeZ - 1) - oz));
			return Math.max(maxDx, Math.max(maxDy, maxDz));
		}

		public boolean contains(int x, int y, int z) {
			int dx = x - minX;
			if(dx < 0 || dx >= sizeX) return false;
			int dy = y - minY;
			if(dy < 0 || dy >= sizeY) return false;
			int dz = z - minZ;
			if(dz < 0 || dz >= sizeZ) return false;
			int idx = (dy * sizeZ + dz) * sizeX + dx;
			return (bits[idx >>> 6] & (1L << (idx & 63))) != 0L;
		}

		public boolean overlaps(CleanCellVolume other) {
			if(other == null || this.isEmpty() || other.isEmpty()) return false;
			int x0 = Math.max(this.minX, other.minX);
			int x1 = Math.min(this.minX + this.sizeX - 1, other.minX + other.sizeX - 1);
			if(x0 > x1) return false;
			int y0 = Math.max(this.minY, other.minY);
			int y1 = Math.min(this.minY + this.sizeY - 1, other.minY + other.sizeY - 1);
			if(y0 > y1) return false;
			int z0 = Math.max(this.minZ, other.minZ);
			int z1 = Math.min(this.minZ + this.sizeZ - 1, other.minZ + other.sizeZ - 1);
			if(z0 > z1) return false;
			for(int y = y0; y <= y1; y++) {
				for(int z = z0; z <= z1; z++) {
					for(int x = x0; x <= x1; x++) {
						if(this.contains(x, y, z) && other.contains(x, y, z)) return true;
					}
				}
			}
			return false;
		}
	}

	/** 复用无装箱 BFS 缓冲区（按线程隔离，仅清理本次触碰的位图槽，避免大范围扫描产生 GC 抖动）。 */
	private static final class BfsScratch {
		final long[] visitedBits = new long[(GRID_SIZE + 63) >>> 6];
		final int[] queue = new int[MAX_SEALED_VOLUME + 64];
		final int[] parent = new int[MAX_SEALED_VOLUME + 64];
		final short[] colTopBarrierY = new short[MAX_GRID_XZ * MAX_GRID_XZ];
		final int[] touchedCols = new int[MAX_GRID_XZ * MAX_GRID_XZ];

		BfsScratch() {
			java.util.Arrays.fill(colTopBarrierY, Short.MIN_VALUE);
		}
	}

	private static final ThreadLocal<BfsScratch> SCRATCH = new ThreadLocal<BfsScratch>() {
		@Override
		protected BfsScratch initialValue() {
			return new BfsScratch();
		}
	};

	/** 单个洁净室的动态气池记录（cells = 室内气密格集合，atmosphere = 房间级 O(1) 混匀人造大气气池）。 */
	private static final class CleanZone {
		final long coreKey;
		CleanCellVolume cells;
		EuropaRoomAtmosphere atmosphere;

		CleanZone(long coreKey, CleanCellVolume cells, EuropaRoomAtmosphere atmosphere) {
			this.coreKey = coreKey;
			this.cells = cells;
			this.atmosphere = atmosphere;
		}
	}

	/** 无洗涤机但仍保持严密气密的残留洁净室（拆掉洗涤机、关气闸门分舱或重进存档后继续保留气池，仅在破口时按 5%-15%/s 缓慢泄压）。 */
	private static final class ResidualZone {
		final long key;
		final int seedX, seedY, seedZ;
		CleanCellVolume cells;
		EuropaRoomAtmosphere atmosphere;
		boolean sealed;
		boolean needsInitialScan;
		int tickParity;
		int unloadedSkipCycles;
		int unloadedBackoff;
		int breachSkipCycles;
		int breachBackoffCycles;
		int lastBreachCount;
		int lastLeakX, lastLeakY, lastLeakZ;
		int depressurizeSaveCounter;

		ResidualZone(long key, int seedX, int seedY, int seedZ, CleanCellVolume cells, EuropaRoomAtmosphere atmosphere, boolean needsInitialScan) {
			this.key = key;
			this.seedX = seedX;
			this.seedY = seedY;
			this.seedZ = seedZ;
			this.cells = cells != null ? cells : CleanCellVolume.EMPTY;
			this.atmosphere = atmosphere != null ? atmosphere : new EuropaRoomAtmosphere(Math.max(1, this.cells.size()), 0.0F);
			this.sealed = true;
			this.needsInitialScan = needsInitialScan;
			this.tickParity = 0;
			this.unloadedSkipCycles = 0;
			this.unloadedBackoff = 4;
			this.breachSkipCycles = 0;
			this.breachBackoffCycles = 4;
			this.lastBreachCount = 1;
			this.lastLeakX = seedX;
			this.lastLeakY = seedY;
			this.lastLeakZ = seedZ;
			this.depressurizeSaveCounter = 0;
		}
	}

	/** 持久化残留气密洁净室列表（含房间级气池 NBT），避免退出重进存档后已拆洗涤机的密闭舱室重置。 */
	public static final class ResidualZonesSavedData extends WorldSavedData {
		private static final String DATA_NAME = "mnga_europa_sealed_rooms";
		static final class SavedEntry {
			final int x, y, z, hazeMilli;
			final NBTTagCompound gasPoolNbt;
			SavedEntry(int x, int y, int z, int hazeMilli, NBTTagCompound gasPoolNbt) {
				this.x = x; this.y = y; this.z = z;
				this.hazeMilli = hazeMilli;
				this.gasPoolNbt = gasPoolNbt;
			}
		}
		final List<SavedEntry> entries = new ArrayList<SavedEntry>();

		public ResidualZonesSavedData(String name) {
			super(name);
		}

		@Override
		public void readFromNBT(NBTTagCompound nbt) {
			entries.clear();
			NBTTagList list = nbt.getTagList("rooms", Constants.NBT.TAG_COMPOUND);
			for(int i = 0; i < list.tagCount(); i++) {
				NBTTagCompound tag = list.getCompoundTagAt(i);
				NBTTagCompound gasNbt = tag.hasKey("gas", Constants.NBT.TAG_COMPOUND) ? tag.getCompoundTag("gas") : null;
				entries.add(new SavedEntry(
						tag.getInteger("x"),
						tag.getInteger("y"),
						tag.getInteger("z"),
						tag.getInteger("haze"),
						gasNbt));
			}
		}

		@Override
		public void writeToNBT(NBTTagCompound nbt) {
			NBTTagList list = new NBTTagList();
			for(SavedEntry e : entries) {
				NBTTagCompound tag = new NBTTagCompound();
				tag.setInteger("x", e.x);
				tag.setInteger("y", e.y);
				tag.setInteger("z", e.z);
				tag.setInteger("haze", e.hazeMilli);
				if(e.gasPoolNbt != null) {
					tag.setTag("gas", e.gasPoolNbt);
				}
				list.appendTag(tag);
			}
			nbt.setTag("rooms", list);
		}
	}

	/** dimId -> (packedScrubberCorePos -> CleanZone) */
	private static final Map<Integer, Map<Long, CleanZone>> CLEAN_ZONES = new HashMap<Integer, Map<Long, CleanZone>>();
	/** dimId -> (packedSeedPos -> ResidualZone) */
	private static final Map<Integer, Map<Long, ResidualZone>> RESIDUAL_ZONES = new HashMap<Integer, Map<Long, ResidualZone>>();
	/** 室外/未密闭区域按需建室负缓存（dimId -> (coarsePos4x4x4 -> [expireTick, lastCd])），支持指数退避防通室外反复 BFS。 */
	private static final Map<Integer, Map<Long, long[]>> FAILED_ACTIVATE_COOLDOWN = new HashMap<Integer, Map<Long, long[]>>();
	private static final int MAX_ON_DEMAND_BFS_PER_TICK = 1;
	private static final long FAILED_ACTIVATE_COOLDOWN_TICKS = 100L;
	private static final long FAILED_ACTIVATE_MAX_COOLDOWN_TICKS = 400L;
	private static long lastActivateBudgetTick = Long.MIN_VALUE;
	private static int activateBfsUsedThisTick = 0;

	/** 判断给定维度是否启用多组分密闭室大气系统（欧罗巴/落日七号全版本启用，航天版全维度含地球均启用）。 */
	public static boolean isMultiGasSystemEnabled(World world) {
		if(world == null || world.provider == null) return false;
		return EuropaLostMode.isEuropaWorld(world) || CoreboundMode.isCoreboundWorld(world) || EuropaSpaceCompat.isSpaceModLoaded();
	}

	/** O(1) 判断指定维度当前是否存在任何活跃的多组分密闭室（零锁开销快速短路非活跃维度）。 */
	public static boolean hasAnyRoomsInDimension(int dim) {
		synchronized(CLEAN_ZONES) {
			Map<Long, CleanZone> cm = CLEAN_ZONES.get(dim);
			if(cm != null && !cm.isEmpty()) return true;
			Map<Long, ResidualZone> rm = RESIDUAL_ZONES.get(dim);
			return rm != null && !rm.isEmpty();
		}
	}

	/**
	 * 获取坐标处已存在的密闭室气池；若尚未建室且处于支持多组分大气的世界，则按需触发一次轻量级密闭泛洪并初始化为当前星球真实背景大气。
	 * <p>内置四重性能防线：O(1) 现存房命中 -> O(1) 露天见天直拒 -> 5 秒粗粒度负缓存 -> 每刻至多 2 次按需 BFS 预算。</p>
	 */
	public static EuropaRoomAtmosphere getOrActivateRoomAt(World world, int x, int y, int z) {
		if(world == null || world.isRemote || world.provider == null) return null;
		EuropaRoomAtmosphere existing = getRoomAtmosphereAt(world, x, y, z);
		if(existing != null) return existing;
		return tryActivateRoomAt(world, x, y, z);
	}

	/** 按需在指定坐标探测并激活一个无洗涤机多组分密闭室（默认失败负缓存 5 秒）。 */
	public static EuropaRoomAtmosphere tryActivateRoomAt(World world, int x, int y, int z) {
		return tryActivateRoomAt(world, x, y, z, FAILED_ACTIVATE_COOLDOWN_TICKS);
	}

	/** 按需在机器上方/周边寻找首个非气密空气格并尝试激活密闭室（仅当 100% 严格六向密闭时才会建池）。 */
	public static EuropaRoomAtmosphere tryActivateRoomForMachine(World world, int x, int y, int z,
			int maxDy, long failCooldownTicks) {
		if(world == null || world.isRemote || world.provider == null) return null;
		if(!isMultiGasSystemEnabled(world)) return null;
		int probeY = y;
		int clampedDy = Math.max(0, Math.min(6, maxDy));
		for(int dy = 1; dy <= clampedDy; dy++) {
			int cy = y + dy;
			if(cy >= 253) break;
			if(world.blockExists(x, cy, z) && !isAirtightBarrier(world, x, cy, z)) {
				probeY = cy;
				break;
			}
		}
		return tryActivateRoomAt(world, x, probeY, z, failCooldownTicks);
	}

	/** 按需在指定坐标探测并激活一个无洗涤机多组分密闭室（仅由排/抽气设备、排液管、通风口、室内燃烧与排烟触发，必须 100% 严格密闭）。 */
	public static EuropaRoomAtmosphere tryActivateRoomAt(World world, int x, int y, int z, long failCooldownTicks) {
		if(world == null || world.isRemote || world.provider == null) return null;
		if(!isMultiGasSystemEnabled(world)) return null;
		if(y <= 1 || y >= 253 || !world.blockExists(x, y, z)) return null;

		EuropaRoomAtmosphere existing = getRoomAtmosphereAt(world, x, y, z);
		if(existing != null) return existing;

		// 快速露天剪枝：正上方直接见天且非气密顶板则必定不密闭，零 BFS 直接返回（落日七号顶板为基岩故跳过）
		int checkSkyY = Math.min(255, y + 1);
		if(!CoreboundMode.isCoreboundWorld(world)
				&& !isAirtightBarrier(world, x, checkSkyY, z)
				&& world.canBlockSeeTheSky(x, checkSkyY, z)) {
			return null;
		}

		int dim = world.provider.dimensionId;
		long now = world.getTotalWorldTime();
		long coarseKey = packPos(x >> 2, y >> 2, z >> 2);

		synchronized(FAILED_ACTIVATE_COOLDOWN) {
			Map<Long, long[]> dimCool = FAILED_ACTIVATE_COOLDOWN.get(Integer.valueOf(dim));
			if(dimCool != null) {
				long[] entry = dimCool.get(Long.valueOf(coarseKey));
				if(entry != null && now < entry[0]) {
					return null;
				}
			}
			if(now != lastActivateBudgetTick) {
				lastActivateBudgetTick = now;
				activateBfsUsedThisTick = 0;
			}
			if(activateBfsUsedThisTick >= MAX_ON_DEMAND_BFS_PER_TICK) {
				return null;
			}
			activateBfsUsedThisTick++;
		}

		// 按需建室仅需裁定是否严格六向密闭，失败时走快速短路（跳过破口红框路径回溯）
		SealResult res = evaluateSealedVolumeFromPointFast(world, x, y, z);
		if(!res.sealed || res.cells == null || res.cells.isEmpty()) {
			synchronized(FAILED_ACTIVATE_COOLDOWN) {
				Map<Long, long[]> dimCool = FAILED_ACTIVATE_COOLDOWN.get(Integer.valueOf(dim));
				if(dimCool == null) {
					dimCool = new HashMap<Long, long[]>();
					FAILED_ACTIVATE_COOLDOWN.put(Integer.valueOf(dim), dimCool);
				} else if(dimCool.size() >= 512) {
					dimCool.clear();
				}
				long baseCd = Math.max(40L, failCooldownTicks);
				long cd;
				if(res.isUnloaded()) {
					cd = 40L;
				} else {
					long[] prev = dimCool.get(Long.valueOf(coarseKey));
					if(prev != null && now - prev[0] <= 200L) {
						cd = Math.min(FAILED_ACTIVATE_MAX_COOLDOWN_TICKS, Math.max(baseCd, prev[1] * 2L));
					} else {
						cd = baseCd;
					}
				}
				dimCool.put(Long.valueOf(coarseKey), new long[] { now + cd, cd });
			}
			return null;
		}
		synchronized(FAILED_ACTIVATE_COOLDOWN) {
			Map<Long, long[]> dimCool = FAILED_ACTIVATE_COOLDOWN.get(Integer.valueOf(dim));
			if(dimCool != null) {
				dimCool.remove(Long.valueOf(coarseKey));
			}
		}

		// 选择室内真正透气格作为种子坐标，防止机器方块本身被拆换导致残留锚点失效
		int seedX = x, seedY = y, seedZ = z;
		if(!res.cells.contains(seedX, seedY, seedZ)) {
			for(int[] d : DIRS) {
				if(res.cells.contains(x + d[0], y + d[1], z + d[2])) {
					seedX = x + d[0];
					seedY = y + d[1];
					seedZ = z + d[2];
					break;
				}
			}
		}

		PlanetAtmosphereProfile outdoor = PlanetAtmosphereProfile.forWorld(world);
		EuropaRoomAtmosphere atm = new EuropaRoomAtmosphere(res.cells.size(), outdoor);
		atm.setStatus(EuropaRoomAtmosphere.STATUS_SEALED, 0);
		if(CoreboundMode.isCoreboundWorld(world)) {
			CoreboundRoomPhysics.tickRoomThermalSecond(world, res.cells, atm, 0);
		}
		long key = packPos(seedX, seedY, seedZ);

		synchronized(CLEAN_ZONES) {
			// 二次去重检查：若此时已有重叠房间，直接复用权威实例不重复建室
			Map<Long, CleanZone> cMap = CLEAN_ZONES.get(dim);
			if(cMap != null) {
				for(CleanZone cz : cMap.values()) {
					if(cz != null && cz.atmosphere != null && cz.cells != null && cz.cells.overlaps(res.cells)) {
						return cz.atmosphere;
					}
				}
			}
			Map<Long, ResidualZone> rMap = RESIDUAL_ZONES.get(dim);
			if(rMap != null) {
				for(ResidualZone rz : rMap.values()) {
					if(rz != null && rz.atmosphere != null && rz.cells != null && rz.cells.overlaps(res.cells)) {
						return rz.atmosphere;
					}
				}
			} else {
				rMap = new HashMap<Long, ResidualZone>();
				RESIDUAL_ZONES.put(dim, rMap);
			}
			rMap.put(Long.valueOf(key), new ResidualZone(key, seedX, seedY, seedZ, res.cells, atm, false));
			invalidateSpatialIndex(dim);
		}

		if(outdoor.isEuropa && atm.isCompliantCleanRoom()) {
			int blobRadius = Math.max(4, Math.min(24, res.cells.getMaxDistanceFrom(seedX, seedY, seedZ) + 2));
			EuropaSpaceCompat.registerResidualAtmosphere(world, key, seedX, seedY, seedZ, blobRadius);
		}
		saveResidualZones(world);
		return atm;
	}

	private EuropaCleanRoomManager() {}

	public static final class SealResult {
		public static final int FAIL_NONE = 0;
		public static final int FAIL_LEAK = 1;
		public static final int FAIL_OVERSIZED = 2;
		public static final int FAIL_UNLOADED = 3;
		public static final int FAIL_OUTDOOR = 4;
		public static final int FAIL_SOLID = 5;

		public final boolean sealed;
		public final int failReason;
		public final CleanCellVolume cells;
		public final int leakX;
		public final int leakY;
		public final int leakZ;
		/** 未密闭时的具体漏气方块坐标集合 [x0, y0, z0, x1, y1, z1, ...]（单破口最多 24 格，多破口扫描最多 48 格）。 */
		public final int[] leakBlocks;
		/** 识别到的独立破口处数（常规单破口为 1，手持多点扫描最多 4 处）。 */
		public final int breachSiteCount;

		public SealResult(boolean sealed, CleanCellVolume cells, int leakX, int leakY, int leakZ) {
			this(sealed, sealed ? FAIL_NONE : FAIL_LEAK, cells, leakX, leakY, leakZ,
					sealed ? new int[0] : new int[] { leakX, leakY, leakZ }, sealed ? 0 : 1);
		}

		public SealResult(boolean sealed, CleanCellVolume cells, int leakX, int leakY, int leakZ, int[] leakBlocks) {
			this(sealed, sealed ? FAIL_NONE : FAIL_LEAK, cells, leakX, leakY, leakZ, leakBlocks, sealed ? 0 : 1);
		}

		public SealResult(boolean sealed, int failReason, CleanCellVolume cells, int leakX, int leakY, int leakZ, int[] leakBlocks) {
			this(sealed, failReason, cells, leakX, leakY, leakZ, leakBlocks,
					(sealed || failReason == FAIL_UNLOADED || failReason == FAIL_OUTDOOR || failReason == FAIL_SOLID) ? 0 : 1);
		}

		public SealResult(boolean sealed, int failReason, CleanCellVolume cells, int leakX, int leakY, int leakZ,
				int[] leakBlocks, int breachSiteCount) {
			this.sealed = sealed;
			this.failReason = sealed ? FAIL_NONE : failReason;
			this.cells = cells != null ? cells : CleanCellVolume.EMPTY;
			this.leakX = leakX;
			this.leakY = leakY;
			this.leakZ = leakZ;
			if(sealed || this.failReason == FAIL_UNLOADED || this.failReason == FAIL_OUTDOOR || this.failReason == FAIL_SOLID) {
				this.leakBlocks = new int[0];
				this.breachSiteCount = 0;
			} else if(leakBlocks != null && leakBlocks.length >= 3) {
				this.leakBlocks = leakBlocks;
				this.breachSiteCount = Math.max(1, breachSiteCount);
			} else if(this.failReason == FAIL_OVERSIZED) {
				// 单体超大开放厅若无真实咽喉分舱口，不伪造半空单格红框误导玩家
				this.leakBlocks = new int[0];
				this.breachSiteCount = 0;
			} else {
				this.leakBlocks = new int[] { leakX, leakY, leakZ };
				this.breachSiteCount = 1;
			}
		}

		public boolean isOversized() {
			return !sealed && failReason == FAIL_OVERSIZED;
		}

		public boolean isUnloaded() {
			return !sealed && failReason == FAIL_UNLOADED;
		}

		public boolean isOutdoor() {
			return !sealed && failReason == FAIL_OUTDOOR;
		}

		public boolean isSolidBlocked() {
			return !sealed && failReason == FAIL_SOLID;
		}

		public int getBreachBlockCount() {
			if(sealed || failReason == FAIL_UNLOADED || failReason == FAIL_OUTDOOR || failReason == FAIL_SOLID) return 0;
			return Math.max(1, leakBlocks.length / 3);
		}
	}

	/** 将三维整数坐标无碰撞打包为 long (X/Z ±33,554,431, Y 0..4095)。 */
	public static long packPos(int x, int y, int z) {
		long lx = ((long) x) & 0x3FFFFFFL;
		long lz = ((long) z) & 0x3FFFFFFL;
		long ly = ((long) y) & 0xFFFL;
		return (lx << 38) | (lz << 12) | ly;
	}

	public static int unpackX(long packed) {
		return (int) (packed >> 38);
	}

	public static int unpackZ(long packed) {
		return (int) ((packed << 26) >> 38);
	}

	public static int unpackY(long packed) {
		return (int) (packed & 0xFFFL);
	}

	/** 注册或刷新某台正压空气洗涤机所维持的密封空腔及房间气池；同一未超限舱室内的多台洗涤机自动共享同一个权威气池实例。 */
	public static EuropaRoomAtmosphere registerCleanRoom(World world, int coreX, int coreY, int coreZ,
			CleanCellVolume cells, EuropaRoomAtmosphere atmosphere) {
		if(world == null || world.isRemote || world.provider == null) return atmosphere;
		int dim = world.provider.dimensionId;
		long key = packPos(coreX, coreY, coreZ);
		synchronized(CLEAN_ZONES) {
			Map<Long, CleanZone> dimMap = CLEAN_ZONES.get(dim);
			if(cells == null || cells.isEmpty()) {
				if(dimMap != null && dimMap.remove(key) != null) invalidateSpatialIndex(dim);
				return atmosphere;
			}
			if(dimMap == null) {
				dimMap = new HashMap<Long, CleanZone>();
				CLEAN_ZONES.put(dim, dimMap);
			}
			EuropaRoomAtmosphere canonical = atmosphere;
			// 若当前洗涤机曾与另一台洗涤机共享气池，但隔墙/关门后两者空间已不再重叠，必须按当前空间拆出独立拷贝，
			// 防止分舱后两室共用同一气池对象导致体积反复缩放、每 2 秒被灌满原始大气或漏气/密闭互相打架
			if(canonical != null) {
				boolean sharedWithNonOverlapping = false;
				for(CleanZone existing : dimMap.values()) {
					if(existing.coreKey != key && existing.atmosphere == canonical
							&& (existing.cells == null || !existing.cells.overlaps(cells))) {
						sharedWithNonOverlapping = true;
						break;
					}
				}
				if(sharedWithNonOverlapping) {
					canonical = canonical.copyScaledToVolume(cells.size());
				}
			}
			// 若同一密封舱室内已有其他洗涤机在运转，共享并物理合并为同一个权威房间气池
			for(CleanZone existing : dimMap.values()) {
				if(existing.coreKey != key && existing.cells.overlaps(cells) && existing.atmosphere != null) {
					if(canonical == null) {
						canonical = existing.atmosphere;
					} else if(existing.atmosphere != canonical) {
						canonical.absorbFrom(existing.atmosphere);
						existing.atmosphere = canonical;
					}
				}
			}
			if(canonical == null) {
				return null;
			}
			dimMap.put(key, new CleanZone(key, cells, canonical));
			invalidateSpatialIndex(dim);
			return canonical;
		}
	}

	/**
	 * 当某台洗涤机检测到失密转入泄压态时，若仍有其他洗涤机持有同一个 {@link EuropaRoomAtmosphere} 实例，
	 * 立即按当前空间拆出独立拷贝供本洗涤机单独泄压，防止一侧隔间破口把已关门隔离的另一间密闭舱室连带拖入泄压/重灌死循环。
	 */
	public static EuropaRoomAtmosphere detachSharedAtmosphereOnUnseal(World world, int coreX, int coreY, int coreZ,
			CleanCellVolume lastCells, EuropaRoomAtmosphere atmosphere) {
		if(world == null || world.isRemote || world.provider == null || atmosphere == null) return atmosphere;
		int dim = world.provider.dimensionId;
		long key = packPos(coreX, coreY, coreZ);
		synchronized(CLEAN_ZONES) {
			Map<Long, CleanZone> dimMap = CLEAN_ZONES.get(dim);
			if(dimMap == null || dimMap.isEmpty()) return atmosphere;
			boolean sharedWithOther = false;
			for(CleanZone existing : dimMap.values()) {
				if(existing.coreKey != key && existing.atmosphere == atmosphere) {
					sharedWithOther = true;
					break;
				}
			}
			if(!sharedWithOther) return atmosphere;
			int vol = (lastCells != null && !lastCells.isEmpty()) ? lastCells.size() : Math.max(1, atmosphere.getVolume());
			EuropaRoomAtmosphere detached = atmosphere.copyScaledToVolume(vol);
			if(lastCells != null && !lastCells.isEmpty()) {
				dimMap.put(key, new CleanZone(key, lastCells, detached));
				invalidateSpatialIndex(dim);
			}
			return detached;
		}
	}

	/** 兼容旧版雾霾单值接口。 */
	public static void registerCleanRoom(World world, int coreX, int coreY, int coreZ, CleanCellVolume cells, float hazeLevel) {
		if(cells == null || cells.isEmpty()) {
			unregisterCleanRoom(world, coreX, coreY, coreZ);
			return;
		}
		EuropaRoomAtmosphere atm = new EuropaRoomAtmosphere(cells.size(), hazeLevel);
		atm.setStatus(EuropaRoomAtmosphere.STATUS_SEALED, 0);
		registerCleanRoom(world, coreX, coreY, coreZ, cells, atm);
	}

	/** 刷新已注册洗涤机关联的气池引用（避免每 tick 重建 CleanZone；若已被其他洗涤机合并则返回最新权威实例）。 */
	public static EuropaRoomAtmosphere updateRoomAtmosphere(World world, int coreX, int coreY, int coreZ,
			CleanCellVolume fallbackCells, EuropaRoomAtmosphere atmosphere) {
		if(world == null || world.isRemote || world.provider == null || atmosphere == null) return atmosphere;
		int dim = world.provider.dimensionId;
		long key = packPos(coreX, coreY, coreZ);
		synchronized(CLEAN_ZONES) {
			Map<Long, CleanZone> dimMap = CLEAN_ZONES.get(dim);
			CleanZone zone = dimMap != null ? dimMap.get(key) : null;
			if(zone != null) {
				if(zone.atmosphere != null && zone.atmosphere != atmosphere) {
					return zone.atmosphere;
				}
				zone.atmosphere = atmosphere;
				invalidateSpatialIndex(dim);
				return atmosphere;
			} else if(fallbackCells != null && !fallbackCells.isEmpty()) {
				if(dimMap == null) {
					dimMap = new HashMap<Long, CleanZone>();
					CLEAN_ZONES.put(dim, dimMap);
				}
				dimMap.put(key, new CleanZone(key, fallbackCells, atmosphere));
				invalidateSpatialIndex(dim);
			}
		}
		return atmosphere;
	}

	/** 注销某台洗涤机（拆毁、卸载或泄压彻底耗尽并充满室外酸雾时调用）。 */
	public static void unregisterCleanRoom(World world, int coreX, int coreY, int coreZ) {
		if(world == null || world.isRemote || world.provider == null) return;
		int dim = world.provider.dimensionId;
		long key = packPos(coreX, coreY, coreZ);
		synchronized(CLEAN_ZONES) {
			Map<Long, CleanZone> dimMap = CLEAN_ZONES.get(dim);
			if(dimMap != null && dimMap.remove(key) != null) invalidateSpatialIndex(dim);
		}
	}

	/** 停服时彻底清空全部维度的气密室与空间索引缓存，防止单人切档或热重启残留。 */
	public static void clearAll() {
		synchronized(CLEAN_ZONES) {
			CLEAN_ZONES.clear();
			RESIDUAL_ZONES.clear();
			SPATIAL_INDEX_BY_DIM.clear();
		}
		synchronized(FAILED_ACTIVATE_COOLDOWN) {
			FAILED_ACTIVATE_COOLDOWN.clear();
		}
		PlanetAtmosphereProfile.clearAll();
		ItemAtmosphereDetector.clearAllServerState();
	}

	/** 世界卸载时清理缓存，避免跨存档残留。 */
	public static void clearDimension(World world) {
		if(world == null || world.provider == null) return;
		int dim = world.provider.dimensionId;
		synchronized(CLEAN_ZONES) {
			CLEAN_ZONES.remove(dim);
			RESIDUAL_ZONES.remove(dim);
			invalidateSpatialIndex(dim);
		}
		synchronized(FAILED_ACTIVATE_COOLDOWN) {
			FAILED_ACTIVATE_COOLDOWN.remove(Integer.valueOf(dim));
		}
		PlanetAtmosphereProfile.clearDimension(dim);
		EuropaSpaceCompat.clearResidualAtmospheres(dim);
	}

	/** 将已净化的严密室内空间（含其精确气池）转交为无洗涤机残留洁净室。 */
	public static void preserveSealedZone(World world, int seedX, int seedY, int seedZ,
			CleanCellVolume cells, EuropaRoomAtmosphere atmosphere) {
		if(world == null || world.isRemote || world.provider == null) return;
		if(cells == null || cells.isEmpty() || atmosphere == null) return;
		if(atmosphere.getEffectiveHaze() >= 0.95F && !atmosphere.hasSignificantNonRawGases()) return;
		int dim = world.provider.dimensionId;
		long key = packPos(seedX, seedY, seedZ);
		EuropaRoomAtmosphere copy = atmosphere.copyScaledToVolume(cells.size());
		copy.setStatus(EuropaRoomAtmosphere.STATUS_SEALED, 0);

		synchronized(CLEAN_ZONES) {
			Map<Long, ResidualZone> dimMap = RESIDUAL_ZONES.get(dim);
			if(dimMap == null) {
				dimMap = new HashMap<Long, ResidualZone>();
				RESIDUAL_ZONES.put(dim, dimMap);
			}
			dimMap.put(key, new ResidualZone(key, seedX, seedY, seedZ, cells, copy, false));
			invalidateSpatialIndex(dim);
		}
		if(copy.isCompliantCleanRoom()) {
			int blobRadius = Math.max(4, Math.min(24, cells.getMaxDistanceFrom(seedX, seedY, seedZ) + 2));
			EuropaSpaceCompat.registerResidualAtmosphere(world, key, seedX, seedY, seedZ, blobRadius);
		}
		saveResidualZones(world);
	}

	/** 兼容旧版雾霾单值重载（供开局基地生成器等调用）。 */
	public static void preserveSealedZone(World world, int seedX, int seedY, int seedZ, CleanCellVolume cells, float hazeLevel) {
		if(cells == null || cells.isEmpty()) return;
		EuropaRoomAtmosphere atm = new EuropaRoomAtmosphere(cells.size(), hazeLevel);
		atm.setStatus(EuropaRoomAtmosphere.STATUS_SEALED, 0);
		preserveSealedZone(world, seedX, seedY, seedZ, cells, atm);
	}

	/**
	 * 当玩家关闭室内隔断门/气闸内门导致原本连通的洁净空间被切分缩小（{@code oldCells -> newCells}）时，
	 * 检查脱离出来的子空间是否依然严格密封：若依然密封，则按体积等比继承原气池并转交为独立残留舱室。
	 */
	public static void preservePartitionedSubRooms(World world, CleanCellVolume oldCells, CleanCellVolume newCells,
			EuropaRoomAtmosphere sourceAtmosphere) {
		if(world == null || world.isRemote || world.provider == null) return;
		if(oldCells == null || oldCells.isEmpty() || newCells == null || sourceAtmosphere == null) return;
		if(sourceAtmosphere.getEffectiveHaze() >= 0.95F && !sourceAtmosphere.hasSignificantNonRawGases()) return;
		if(newCells.size() >= oldCells.size()) return;
		// 仅减少 1~4 格（例如放置机器/家具或门扇占位）不可能是独立分舱，跳过整盒遍历
		if((oldCells.size() - newCells.size()) <= 4) return;

		float sourceHaze = sourceAtmosphere.getEffectiveHaze();
		List<CleanCellVolume> handled = null;
		// 限制单 tick 分舱泛洪上限为 2 次，防止大房间同时切分造成瞬时主线程卡顿
		int maxSubRooms = 2;
		int preserved = 0;

		for(int dy = 0; dy < oldCells.sizeY && preserved < maxSubRooms; dy++) {
			int sy = oldCells.minY + dy;
			for(int dz = 0; dz < oldCells.sizeZ && preserved < maxSubRooms; dz++) {
				int sz = oldCells.minZ + dz;
				for(int dx = 0; dx < oldCells.sizeX && preserved < maxSubRooms; dx++) {
					int sx = oldCells.minX + dx;
					if(!oldCells.contains(sx, sy, sz)) continue;
					if(newCells.contains(sx, sy, sz)) continue;
					if(handled != null) {
						boolean seen = false;
						for(int h = 0; h < handled.size(); h++) {
							if(handled.get(h).contains(sx, sy, sz)) {
								seen = true;
								break;
							}
						}
						if(seen) continue;
					}
					if(!world.blockExists(sx, sy, sz)) continue;
					if(isAirtightBarrier(world, sx, sy, sz)) continue;
					if(getAtmosphereHaze(world, sx, sy, sz) <= sourceHaze + 0.05F) continue;

					SealResult sub = evaluateSealedVolumeFromPoint(world, sx, sy, sz);
					if(sub.sealed && sub.cells != null && !sub.cells.isEmpty()) {
						preserveSealedZone(world, sx, sy, sz, sub.cells, sourceAtmosphere);
						if(handled == null) handled = new ArrayList<CleanCellVolume>(4);
						handled.add(sub.cells);
						preserved++;
					} else {
						preserved++;
					}
				}
			}
		}
	}

	/** 当新放置/运行中的洗涤机接管已有残留洁净室时，物理守恒合并其气池（含全部氧气/CO2/烟尘/蒸汽/杂气）并移除重复残留记录。 */
	public static EuropaRoomAtmosphere absorbResidualZonesInCells(World world, CleanCellVolume scrubberCells, EuropaRoomAtmosphere target) {
		if(world == null || world.isRemote || world.provider == null || scrubberCells == null || scrubberCells.isEmpty()) {
			return target;
		}
		int dim = world.provider.dimensionId;
		List<Long> removedKeys = null;
		synchronized(CLEAN_ZONES) {
			Map<Long, ResidualZone> dimMap = RESIDUAL_ZONES.get(dim);
			if(dimMap != null && !dimMap.isEmpty()) {
				Iterator<Map.Entry<Long, ResidualZone>> it = dimMap.entrySet().iterator();
				while(it.hasNext()) {
					Map.Entry<Long, ResidualZone> entry = it.next();
					ResidualZone rz = entry.getValue();
					boolean overlap = scrubberCells.contains(rz.seedX, rz.seedY, rz.seedZ)
							|| scrubberCells.overlaps(rz.cells);
					if(overlap) {
						if(rz.atmosphere != null) {
							if(target == null) {
								target = rz.atmosphere;
							} else if(rz.atmosphere != target) {
								target.absorbFrom(rz.atmosphere);
							}
						}
						if(removedKeys == null) removedKeys = new ArrayList<Long>(2);
						removedKeys.add(entry.getKey());
						it.remove();
					}
				}
			}
			if(removedKeys != null) invalidateSpatialIndex(dim);
		}
		if(removedKeys != null) {
			for(Long k : removedKeys) {
				EuropaSpaceCompat.unregisterResidualAtmosphere(world, k.longValue());
			}
			saveResidualZones(world);
		}
		return target;
	}

	/** 世界加载时恢复已保存的无洗涤机密闭洁净室及其气池。 */
	public static void loadResidualZones(World world) {
		if(world == null || world.isRemote || world.provider == null || world.perWorldStorage == null) return;
		ResidualZonesSavedData data = (ResidualZonesSavedData) world.perWorldStorage.loadData(
				ResidualZonesSavedData.class, ResidualZonesSavedData.DATA_NAME);
		if(data == null || data.entries.isEmpty()) return;

		int dim = world.provider.dimensionId;
		synchronized(CLEAN_ZONES) {
			Map<Long, ResidualZone> dimMap = RESIDUAL_ZONES.get(dim);
			if(dimMap == null) {
				dimMap = new HashMap<Long, ResidualZone>();
				RESIDUAL_ZONES.put(dim, dimMap);
			}
			for(ResidualZonesSavedData.SavedEntry e : data.entries) {
				long key = packPos(e.x, e.y, e.z);
				if(!dimMap.containsKey(key)) {
					float haze = Math.max(0.0F, Math.min(1.0F, e.hazeMilli / 1000.0F));
					EuropaRoomAtmosphere atm = new EuropaRoomAtmosphere(1, haze);
					if(e.gasPoolNbt != null) {
						atm.readFromNBT(e.gasPoolNbt);
					}
					atm.setStatus(EuropaRoomAtmosphere.STATUS_SEALED, 0);
					dimMap.put(key, new ResidualZone(key, e.x, e.y, e.z, CleanCellVolume.EMPTY, atm, true));
				}
			}
			invalidateSpatialIndex(dim);
		}
	}

	private static void saveResidualZones(World world) {
		if(world == null || world.isRemote || world.provider == null || world.perWorldStorage == null) return;
		ResidualZonesSavedData data = (ResidualZonesSavedData) world.perWorldStorage.loadData(
				ResidualZonesSavedData.class, ResidualZonesSavedData.DATA_NAME);
		if(data == null) {
			data = new ResidualZonesSavedData(ResidualZonesSavedData.DATA_NAME);
			world.perWorldStorage.setData(ResidualZonesSavedData.DATA_NAME, data);
		}
		data.entries.clear();
		int dim = world.provider.dimensionId;
		boolean isCorebound = CoreboundMode.isCoreboundWorld(world);
		synchronized(CLEAN_ZONES) {
			Map<Long, ResidualZone> dimMap = RESIDUAL_ZONES.get(dim);
			if(dimMap != null) {
				for(ResidualZone rz : dimMap.values()) {
					if(rz.atmosphere != null && (rz.atmosphere.getEffectiveHaze() < 0.99F
							|| rz.atmosphere.hasSignificantNonRawGases()
							|| (isCorebound && (rz.sealed || rz.atmosphere.hasDynamicTemp())))) {
						data.entries.add(new ResidualZonesSavedData.SavedEntry(
								rz.seedX, rz.seedY, rz.seedZ,
								Math.round(rz.atmosphere.getEffectiveHaze() * 1000.0F),
								rz.atmosphere.writeToNBT()));
					}
				}
			}
		}
		data.markDirty();
	}

	/**
	 * 每 10 tick (0.5 秒) 复检无洗涤机的残留洁净室，每 20 tick (1 秒) 执行一次气池/泄压结算：
	 * <ul>
	 *   <li>房间仍然严格气密：保持气池不变、自然衰减水蒸气，维持航天版可呼吸大气场；</li>
	 *   <li>门被打开或墙体破损：保留气池并转入泄压换气态（按缺口数 5%–15%/s 排空并同步写室外污染，绝不瞬间清空）。</li>
	 * </ul>
	 */
	public static void tickResidualZones(World world) {
		if(world == null || world.isRemote || world.provider == null) return;
		int dim = world.provider.dimensionId;
		List<ResidualZone> snapshot;
		synchronized(CLEAN_ZONES) {
			Map<Long, ResidualZone> dimMap = RESIDUAL_ZONES.get(dim);
			if(dimMap == null || dimMap.isEmpty()) return;
			snapshot = new ArrayList<ResidualZone>(dimMap.values());
		}

		boolean dirty = false;
		boolean isCorebound = CoreboundMode.isCoreboundWorld(world);
		Set<Long> absorbedKeys = new HashSet<Long>();
		int snapSize = snapshot.size();
		int startIdx = (snapSize > 0) ? (residualScanCursor % snapSize) : 0;
		int residualBfsUsed = 0;
		int firstDeferredIdx = -1;

		for(int step = 0; step < snapSize; step++) {
			int i = (startIdx + step) % snapSize;
			ResidualZone rz = snapshot.get(i);
			if(absorbedKeys.contains(Long.valueOf(rz.key))) continue;
			synchronized(CLEAN_ZONES) {
				Map<Long, ResidualZone> liveMap = RESIDUAL_ZONES.get(dim);
				if(liveMap == null || liveMap.get(Long.valueOf(rz.key)) != rz) continue;
			}
			if(!world.blockExists(rz.seedX, rz.seedY, rz.seedZ)) continue;

			rz.tickParity++;
			boolean settleSecond = (rz.tickParity % 2 == 0);
			if(rz.unloadedSkipCycles > 0) {
				rz.unloadedSkipCycles--;
				continue;
			}

			boolean firstScan = rz.needsInitialScan;
			PlanetAtmosphereProfile outdoor = PlanetAtmosphereProfile.forWorld(world);
			// 已验证密闭的残留舱室错峰降频复检拓扑（有人附近 40 tick / 无人 80 tick），中间周期照常 1 Hz 结算气池与动态室温，杜绝多人服集中 BFS 尖峰
			if(!firstScan && rz.sealed && rz.cells != null && !rz.cells.isEmpty()) {
				boolean nearPlayer = hasPlayerNearBox(world,
						rz.cells.minX, rz.cells.minX + rz.cells.sizeX - 1,
						rz.cells.minZ, rz.cells.minZ + rz.cells.sizeZ - 1, 64.0D);
				int scanMod = nearPlayer ? 4 : 8;
				int stagger = (int) (Math.abs(rz.key) % scanMod);
				if(((rz.tickParity + stagger) % scanMod) != 0) {
					if(settleSecond && rz.atmosphere != null) {
						rz.atmosphere.tickPassiveSecond();
						if(isCorebound) {
							CoreboundRoomPhysics.tickRoomThermalSecond(world, rz.cells, rz.atmosphere, rz.tickParity / 2);
							if((rz.tickParity % 120) == 0) dirty = true;
						}
					}
					continue;
				}
			}
			// 已确认破口泄压中的残留舱室做指数退避拓扑复检（2s -> 4s -> 8s），中间照常每秒结算泄压换气，彻底杜绝通室外时每 0.5 秒全图 BFS
			if(!firstScan && !rz.sealed && rz.breachSkipCycles > 0) {
				rz.breachSkipCycles--;
				if(settleSecond && rz.atmosphere != null) {
					float[] ventedPoll = rz.atmosphere.tickDepressurizeSecond(Math.max(1, rz.lastBreachCount), outdoor);
					emitVentedPollutionOutdoors(world, rz.lastLeakX, rz.lastLeakY, rz.lastLeakZ, ventedPoll);
					if(isCorebound) {
						rz.atmosphere.setCachedThermalParams(0.05F, 0.0F);
						rz.atmosphere.stepDynamicTempSecond(CoreboundEnvironmentManager.computeOutdoorTempC(rz.seedY));
					}
					if(rz.atmosphere.isFullyFlushedToOutdoor(outdoor)) {
						synchronized(CLEAN_ZONES) {
							Map<Long, ResidualZone> dimMap = RESIDUAL_ZONES.get(dim);
							if(dimMap != null) dimMap.remove(rz.key);
							invalidateSpatialIndex(dim);
						}
						dirty = true;
					} else if(++rz.depressurizeSaveCounter >= 5) {
						rz.depressurizeSaveCounter = 0;
						dirty = true;
					}
				}
				continue;
			}
			// 单 tick 全服 BFS 预算闸门：最多 2 间残留室同时跑拓扑泛洪，其余顺延下轮公平轮询，气池与室温照常结算不断档
			if(!firstScan && residualBfsUsed >= MAX_RESIDUAL_BFS_PER_TICK) {
				if(firstDeferredIdx < 0) firstDeferredIdx = i;
				if(settleSecond && rz.atmosphere != null) {
					if(rz.sealed) {
						rz.atmosphere.tickPassiveSecond();
						if(isCorebound && rz.cells != null && !rz.cells.isEmpty()) {
							CoreboundRoomPhysics.tickRoomThermalSecond(world, rz.cells, rz.atmosphere, rz.tickParity / 2);
							if((rz.tickParity % 120) == 0) dirty = true;
						}
					} else {
						float[] ventedPoll = rz.atmosphere.tickDepressurizeSecond(Math.max(1, rz.lastBreachCount), outdoor);
						emitVentedPollutionOutdoors(world, rz.lastLeakX, rz.lastLeakY, rz.lastLeakZ, ventedPoll);
						if(isCorebound) {
							rz.atmosphere.setCachedThermalParams(0.05F, 0.0F);
							rz.atmosphere.stepDynamicTempSecond(CoreboundEnvironmentManager.computeOutdoorTempC(rz.seedY));
						}
						if(rz.atmosphere.isFullyFlushedToOutdoor(outdoor)) {
							synchronized(CLEAN_ZONES) {
								Map<Long, ResidualZone> dimMap = RESIDUAL_ZONES.get(dim);
								if(dimMap != null) dimMap.remove(rz.key);
								invalidateSpatialIndex(dim);
							}
							dirty = true;
						}
					}
				}
				continue;
			}
			residualBfsUsed++;
			rz.needsInitialScan = false;

			CleanCellVolume prevCells = rz.cells;
			boolean wasSealed = rz.sealed;
			SealResult res = evaluateSealedVolumeFromPoint(world, rz.seedX, rz.seedY, rz.seedZ);
			if(res.isUnloaded()) {
				rz.unloadedSkipCycles = rz.unloadedBackoff;
				rz.unloadedBackoff = Math.min(20, rz.unloadedBackoff * 2);
				continue;
			}
			rz.unloadedBackoff = 4;
			rz.unloadedSkipCycles = 0;
			rz.sealed = res.sealed;
			if(res.sealed) {
				// 关键守恒步骤：拆墙连通其他舱室时，先在 adaptVolume 之前检测并物理合并所有重叠的洗涤机 CleanZone 或其他 ResidualZone，
				// 防止先按扩容体积强行塞入假室外大气（如欧罗巴大气）造成竞态污染！
				boolean mergedIntoCleanZone = false;
				synchronized(CLEAN_ZONES) {
					Map<Long, CleanZone> cMap = CLEAN_ZONES.get(dim);
					CleanZone primaryClean = null;
					if(cMap != null && !cMap.isEmpty()) {
						for(CleanZone cz : cMap.values()) {
							if(cz != null && cz.atmosphere != null && cz.cells != null && cz.cells.overlaps(res.cells)) {
								if(primaryClean == null) {
									primaryClean = cz;
								} else if(cz.atmosphere != primaryClean.atmosphere) {
									primaryClean.atmosphere.absorbFrom(cz.atmosphere);
									cz.atmosphere = primaryClean.atmosphere;
								}
							}
						}
					}
					Map<Long, ResidualZone> rMap = RESIDUAL_ZONES.get(dim);
					if(primaryClean != null) {
						// 本残留室已与洗涤机主室打通：把所有重叠残留室按合并前真实体积并入洗涤机主气池并移除残留记录
						if(rMap != null) {
							Iterator<Map.Entry<Long, ResidualZone>> rit = rMap.entrySet().iterator();
							while(rit.hasNext()) {
								Map.Entry<Long, ResidualZone> re = rit.next();
								ResidualZone other = re.getValue();
								if(other == rz || (other != null && (res.cells.contains(other.seedX, other.seedY, other.seedZ)
										|| (other.cells != null && other.cells.overlaps(res.cells))))) {
									if(other.atmosphere != null && other.atmosphere != primaryClean.atmosphere) {
										primaryClean.atmosphere.absorbFrom(other.atmosphere);
									}
									absorbedKeys.add(re.getKey());
									rit.remove();
								}
							}
						}
						primaryClean.atmosphere.adaptVolume(res.cells.size(), outdoor);
						primaryClean.atmosphere.setStatus(EuropaRoomAtmosphere.STATUS_SEALED, 0);
						for(CleanZone cz : cMap.values()) {
							if(cz != null && cz.atmosphere == primaryClean.atmosphere
									&& (cz == primaryClean || (cz.cells != null && cz.cells.overlaps(res.cells)))) {
								cz.cells = res.cells;
							}
						}
						mergedIntoCleanZone = true;
						invalidateSpatialIndex(dim);
						dirty = true;
					} else if(rMap != null && rMap.size() > 1) {
						// 无洗涤机但连通了其他残留室：先全部按合并前真实体积守恒合并至 rz，再执行 adaptVolume
						Iterator<Map.Entry<Long, ResidualZone>> rit = rMap.entrySet().iterator();
						while(rit.hasNext()) {
							Map.Entry<Long, ResidualZone> re = rit.next();
							ResidualZone other = re.getValue();
							if(other == null || other == rz) continue;
							if(res.cells.contains(other.seedX, other.seedY, other.seedZ)
									|| (other.cells != null && other.cells.overlaps(res.cells))) {
								if(other.atmosphere != null && other.atmosphere != rz.atmosphere) {
									rz.atmosphere.absorbFrom(other.atmosphere);
								}
								absorbedKeys.add(re.getKey());
								rit.remove();
								invalidateSpatialIndex(dim);
								dirty = true;
							}
						}
					}
				}
				if(mergedIntoCleanZone) {
					continue;
				}

				rz.breachSkipCycles = 0;
				rz.breachBackoffCycles = 4;
				rz.depressurizeSaveCounter = 0;
				rz.cells = res.cells;
				invalidateSpatialIndex(dim);
				if(firstScan && rz.atmosphere.getVolume() <= 1) {
					rz.atmosphere = outdoor.isEuropa
							? new EuropaRoomAtmosphere(res.cells.size(), rz.atmosphere.getEffectiveHaze())
							: new EuropaRoomAtmosphere(res.cells.size(), outdoor);
				} else {
					rz.atmosphere.adaptVolume(res.cells.size(), outdoor);
				}
				rz.atmosphere.setStatus(EuropaRoomAtmosphere.STATUS_SEALED, 0);
				if(prevCells != null && !prevCells.isEmpty() && res.cells.size() < prevCells.size()) {
					preservePartitionedSubRooms(world, prevCells, res.cells, rz.atmosphere);
				}
				if(settleSecond) {
					rz.atmosphere.tickPassiveSecond();
					if(isCorebound) {
						CoreboundRoomPhysics.tickRoomThermalSecond(world, rz.cells, rz.atmosphere, rz.tickParity / 2);
					}
				}
			} else {
				if(isCorebound && wasSealed && !firstScan && prevCells != null) {
					CoreboundRoomPhysics.triggerPressureSurge(world, prevCells, rz.atmosphere, res.leakX, res.leakY, res.leakZ);
				}
				int breaches = Math.max(1, res.getBreachBlockCount());
				rz.lastBreachCount = breaches;
				rz.lastLeakX = res.leakX;
				rz.lastLeakY = res.leakY;
				rz.lastLeakZ = res.leakZ;
				rz.breachSkipCycles = rz.breachBackoffCycles;
				rz.breachBackoffCycles = Math.min(16, rz.breachBackoffCycles * 2);
				rz.atmosphere.setStatus(EuropaRoomAtmosphere.STATUS_DEPRESSURIZING, breaches);
				if(settleSecond) {
					float[] ventedPoll = rz.atmosphere.tickDepressurizeSecond(breaches, outdoor);
					emitVentedPollutionOutdoors(world, res.leakX, res.leakY, res.leakZ, ventedPoll);
					if(isCorebound) {
						rz.atmosphere.setCachedThermalParams(0.05F, 0.0F);
						rz.atmosphere.stepDynamicTempSecond(CoreboundEnvironmentManager.computeOutdoorTempC(rz.seedY));
					}
					if(rz.atmosphere.isFullyFlushedToOutdoor(outdoor)) {
						synchronized(CLEAN_ZONES) {
							Map<Long, ResidualZone> dimMap = RESIDUAL_ZONES.get(dim);
							if(dimMap != null) dimMap.remove(rz.key);
							invalidateSpatialIndex(dim);
						}
						dirty = true;
					} else if(++rz.depressurizeSaveCounter >= 5) {
						rz.depressurizeSaveCounter = 0;
						dirty = true;
					}
				}
			}
		}

		if(snapSize > 0) {
			residualScanCursor = ((firstDeferredIdx >= 0) ? firstDeferredIdx : (startIdx + 1)) & 0x7FFFFFFF;
		}
		if(dirty) {
			saveResidualZones(world);
		}
	}

	/** 判断给定世界方块是否属于可受室内二氧化碳气肥促生长的作物/植栽（排除草皮、花卉、欧罗巴酸海原生植物与密闭工业种植站）。 */
	public static boolean isCo2BoostableCrop(Block b) {
		if(b == null || b == Blocks.air || !b.getTickRandomly()) return false;
		if(b instanceof BlockGrass || b instanceof BlockMycelium
				|| b instanceof BlockTallGrass || b instanceof BlockDoublePlant
				|| b instanceof BlockFlower) {
			return false;
		}
		if(b instanceof BlockCalcifiedBoneReed || b instanceof BlockPitcherSpore
				|| b instanceof BlockSilicaThornFern) {
			return false;
		}
		if(b instanceof BlockCrops
				|| b instanceof BlockSapling
				|| b instanceof BlockStem
				|| b instanceof BlockReed
				|| b instanceof BlockCactus
				|| b instanceof BlockNetherWart
				|| b instanceof BlockCocoa
				|| b instanceof BlockMushroom
				|| b instanceof BlockNTMFlower
				|| b instanceof BlockTallPlant
				|| b instanceof BlockMush) {
			return true;
		}
		return (b instanceof IGrowable) || (b instanceof IPlantable);
	}

	private static boolean hasPlayerNearBox(World world, int minX, int maxX, int minZ, int maxZ, double pad) {
		List players = world.playerEntities;
		if(players == null || players.isEmpty()) return false;
		double x0 = minX - pad;
		double x1 = maxX + 1.0D + pad;
		double z0 = minZ - pad;
		double z1 = maxZ + 1.0D + pad;
		for(int i = 0; i < players.size(); i++) {
			Object o = players.get(i);
			if(!(o instanceof EntityPlayer)) continue;
			EntityPlayer p = (EntityPlayer) o;
			if(p.posX >= x0 && p.posX <= x1 && p.posZ >= z0 && p.posZ <= z1) {
				return true;
			}
		}
		return false;
	}

	/**
	 * 隐藏机制（每 4 tick 服务端调用）：
	 * <ul>
	 *   <li>正常无毒气室内按 CO2 分压（2/5/10/15 kPa -> +50%/+100%/+150%/+250%）等价补发原版随机生长刻；</li>
	 *   <li>若室内存在中重度毒气/强腐蚀气，则自动压制作物生长加成；重度毒/酸气将使室内世界作物逐步枯萎（工业种植站与欧罗巴原生植物不受影响）。</li>
	 * </ul>
	 */
	public static void tickCo2CropBoost(World world) {
		if(world == null || world.isRemote || world.provider == null) return;
		if(world.playerEntities == null || world.playerEntities.isEmpty()) return;

		int dim = world.provider.dimensionId;
		List<CleanCellVolume> cellList = null;
		List<Float> bonusList = null;
		List<Boolean> witherList = null;
		List<Boolean> freezeDropList = null;

		synchronized(CLEAN_ZONES) {
			IdentityHashMap<EuropaRoomAtmosphere, Boolean> seenAtm = new IdentityHashMap<EuropaRoomAtmosphere, Boolean>();
			Map<Long, CleanZone> dimMap = CLEAN_ZONES.get(dim);
			if(dimMap != null && !dimMap.isEmpty()) {
				for(CleanZone zone : dimMap.values()) {
					if(zone == null || zone.cells == null || zone.cells.isEmpty() || zone.atmosphere == null) continue;
					if(seenAtm.put(zone.atmosphere, Boolean.TRUE) != null) continue;
					if(!zone.atmosphere.isAcidMistCleared()) continue;
					EuropaRoomAtmosphere.HazardSummary hz = zone.atmosphere.computeHazardSummary();
					boolean wither = hz.hasCropWitherHazard();
					float bonus = hz.hasCropSuppressHazard() ? 0.0F
							: EuropaRoomAtmosphere.getCo2CropGrowthBonus(zone.atmosphere.getCO2Kpa());
					if(bonus <= 0.0F && !wither) continue;
					if(cellList == null) {
						cellList = new ArrayList<CleanCellVolume>(4);
						bonusList = new ArrayList<Float>(4);
						witherList = new ArrayList<Boolean>(4);
						freezeDropList = new ArrayList<Boolean>(4);
					}
					cellList.add(zone.cells);
					bonusList.add(Float.valueOf(bonus));
					witherList.add(Boolean.valueOf(wither));
					freezeDropList.add(Boolean.FALSE);
				}
			}
			Map<Long, ResidualZone> resMap = RESIDUAL_ZONES.get(dim);
			boolean isCorebound = CoreboundMode.isCoreboundWorld(world);
			if(resMap != null && !resMap.isEmpty()) {
				for(ResidualZone rz : resMap.values()) {
					if(rz == null || rz.cells == null || rz.cells.isEmpty() || rz.atmosphere == null) continue;
					if(seenAtm.put(rz.atmosphere, Boolean.TRUE) != null) continue;
					if(!rz.atmosphere.isAcidMistCleared()) continue;
					EuropaRoomAtmosphere.HazardSummary hz = rz.atmosphere.computeHazardSummary();
					boolean wither = hz.hasCropWitherHazard();
					boolean freezeDrop = false;
					float bonus = hz.hasCropSuppressHazard() ? 0.0F
							: EuropaRoomAtmosphere.getCo2CropGrowthBonus(rz.atmosphere.getCO2Kpa());
					// 落日七号水培温控：0°C 作物直接冻落、>45°C 生长减速、>65°C 高温枯萎（非落日七号存档零影响）
					if(isCorebound) {
						float roomTemp = rz.atmosphere.getDynamicTempC(
								com.makentmgreatagain.corebound.CoreboundEnvironmentManager.computeOutdoorTempC(rz.seedY));
						if(roomTemp <= com.makentmgreatagain.corebound.CoreboundThermalEngine.FREEZE_TEMP_C) {
							freezeDrop = true;
							wither = false;
							bonus = 0.0F;
						} else if(roomTemp > com.makentmgreatagain.corebound.CoreboundThermalEngine.CROP_WITHER_TEMP_C) {
							wither = true;
							bonus = 0.0F;
						} else if(roomTemp > com.makentmgreatagain.corebound.CoreboundThermalEngine.CROP_SLOW_TEMP_C) {
							bonus *= 0.5F;
						}
					}
					if(bonus <= 0.0F && !wither && !freezeDrop) continue;
					if(cellList == null) {
						cellList = new ArrayList<CleanCellVolume>(4);
						bonusList = new ArrayList<Float>(4);
						witherList = new ArrayList<Boolean>(4);
						freezeDropList = new ArrayList<Boolean>(4);
					}
					cellList.add(rz.cells);
					bonusList.add(Float.valueOf(bonus));
					witherList.add(Boolean.valueOf(wither));
					freezeDropList.add(Boolean.valueOf(freezeDrop));
				}
			}
		}

		if(cellList == null || cellList.isEmpty()) return;

		Chunk[] chunkRef = new Chunk[1];
		int[] chunkPos = new int[] { Integer.MIN_VALUE, Integer.MIN_VALUE };

		for(int i = 0; i < cellList.size(); i++) {
			CleanCellVolume cells = cellList.get(i);
			float bonus = bonusList.get(i).floatValue();
			boolean wither = witherList.get(i).booleanValue();
			boolean freezeDrop = freezeDropList.get(i).booleanValue();
			if(cells.sizeX <= 0 || cells.sizeY <= 0 || cells.sizeZ <= 0) continue;
			if(!hasPlayerNearBox(world, cells.minX, cells.minX + cells.sizeX - 1,
					cells.minZ, cells.minZ + cells.sizeZ - 1, 128.0D)) {
				continue;
			}

			double boxVol = (double) cells.sizeX * (double) cells.sizeY * (double) cells.sizeZ;
			if(freezeDrop) {
				double expected = boxVol * (8.0D / 4096.0D);
				int samples = (int) expected;
				if(world.rand.nextDouble() < (expected - samples)) samples++;
				if(samples > 64) samples = 64;
				for(int s = 0; s < samples; s++) {
					int rx = cells.minX + world.rand.nextInt(cells.sizeX);
					int ry = cells.minY + world.rand.nextInt(cells.sizeY);
					int rz = cells.minZ + world.rand.nextInt(cells.sizeZ);
					if(ry <= 0 || ry >= 255 || !cells.contains(rx, ry, rz)) continue;
					Chunk ch = getLoadedChunkCached(world, rx, rz, chunkRef, chunkPos);
					if(ch == null) continue;
					Block b = ch.getBlock(rx & 15, ry, rz & 15);
					if(!isCo2BoostableCrop(b)) continue;
					world.func_147480_a(rx, ry, rz, true);
					if(world instanceof WorldServer) {
						((WorldServer) world).func_147487_a("cloud", rx + 0.5D, ry + 0.4D, rz + 0.5D, 3, 0.2D, 0.15D, 0.2D, 0.015D);
					}
				}
				continue;
			}
			if(wither) {
				double expected = boxVol * (4.0D / 4096.0D);
				int samples = (int) expected;
				if(world.rand.nextDouble() < (expected - samples)) samples++;
				if(samples > 64) samples = 64;
				for(int s = 0; s < samples; s++) {
					int rx = cells.minX + world.rand.nextInt(cells.sizeX);
					int ry = cells.minY + world.rand.nextInt(cells.sizeY);
					int rz = cells.minZ + world.rand.nextInt(cells.sizeZ);
					if(ry <= 0 || ry >= 255 || !cells.contains(rx, ry, rz)) continue;
					Chunk ch = getLoadedChunkCached(world, rx, rz, chunkRef, chunkPos);
					if(ch == null) continue;
					Block b = ch.getBlock(rx & 15, ry, rz & 15);
					if(!isCo2BoostableCrop(b)) continue;
					int meta = ch.getBlockMetadata(rx & 15, ry, rz & 15);
					if((b instanceof BlockCrops || b instanceof BlockStem || b instanceof BlockNetherWart) && meta > 0) {
						world.setBlockMetadataWithNotify(rx, ry, rz, meta - 1, 2);
					} else {
						world.setBlockToAir(rx, ry, rz);
					}
					if(world instanceof WorldServer) {
						((WorldServer) world).func_147487_a("smoke", rx + 0.5D, ry + 0.4D, rz + 0.5D, 3, 0.2D, 0.15D, 0.2D, 0.01D);
					}
					world.playSoundEffect(rx + 0.5D, ry + 0.5D, rz + 0.5D, "random.fizz", 0.22F, 1.3F);
				}
				continue;
			}

			double expected = boxVol * (12.0D / 4096.0D) * (double) bonus;
			int samples = (int) expected;
			if(world.rand.nextDouble() < (expected - samples)) {
				samples++;
			}
			if(samples <= 0) continue;
			if(samples > 820) samples = 820;

			for(int s = 0; s < samples; s++) {
				int rx = cells.minX + world.rand.nextInt(cells.sizeX);
				int ry = cells.minY + world.rand.nextInt(cells.sizeY);
				int rz = cells.minZ + world.rand.nextInt(cells.sizeZ);
				if(ry <= 0 || ry >= 255) continue;
				if(!cells.contains(rx, ry, rz)) continue;
				Chunk ch = getLoadedChunkCached(world, rx, rz, chunkRef, chunkPos);
				if(ch == null) continue;
				Block b = ch.getBlock(rx & 15, ry, rz & 15);
				if(!isCo2BoostableCrop(b)) continue;
				try {
					b.updateTick(world, rx, ry, rz, world.rand);
				} catch(Throwable ignored) {}
			}
		}
	}

	/**
	 * 每秒（20 ticks）服务端驱动：
	 * <ol>
	 *   <li>欧罗巴洁净室内非玩家生物受毒气/腐蚀气/放射气影响（排除欧罗巴原生耐酸生物）；</li>
	 *   <li>室内可燃气体（&ge; 4.0 kPa 且 O2 &ge; 12.0 kPa）遇明火或运行中的燃烧/电弧设备触发室内闪燃（不炸毁方块/机器）。</li>
	 * </ol>
	 */
	@SuppressWarnings("unchecked")
	public static void tickIndoorHazardEntitiesAndFlashover(World world) {
		if(world == null || world.isRemote || world.provider == null) return;
		if(!isMultiGasSystemEnabled(world)) return;
		if(world.playerEntities == null || world.playerEntities.isEmpty()) return;

		int dim = world.provider.dimensionId;
		List<CleanCellVolume> cellList = null;
		List<EuropaRoomAtmosphere> atmList = null;

		synchronized(CLEAN_ZONES) {
			IdentityHashMap<EuropaRoomAtmosphere, Boolean> seen = new IdentityHashMap<EuropaRoomAtmosphere, Boolean>();
			Map<Long, CleanZone> dimMap = CLEAN_ZONES.get(dim);
			if(dimMap != null && !dimMap.isEmpty()) {
				for(CleanZone z : dimMap.values()) {
					if(z == null || z.cells == null || z.cells.isEmpty() || z.atmosphere == null) continue;
					if(seen.put(z.atmosphere, Boolean.TRUE) != null) continue;
					if(!z.atmosphere.isAcidMistCleared()) continue;
					if(cellList == null) {
						cellList = new ArrayList<CleanCellVolume>(4);
						atmList = new ArrayList<EuropaRoomAtmosphere>(4);
					}
					cellList.add(z.cells);
					atmList.add(z.atmosphere);
				}
			}
			Map<Long, ResidualZone> resMap = RESIDUAL_ZONES.get(dim);
			if(resMap != null && !resMap.isEmpty()) {
				for(ResidualZone rz : resMap.values()) {
					if(rz == null || rz.cells == null || rz.cells.isEmpty() || rz.atmosphere == null) continue;
					if(seen.put(rz.atmosphere, Boolean.TRUE) != null) continue;
					if(!rz.atmosphere.isAcidMistCleared()) continue;
					if(cellList == null) {
						cellList = new ArrayList<CleanCellVolume>(4);
						atmList = new ArrayList<EuropaRoomAtmosphere>(4);
					}
					cellList.add(rz.cells);
					atmList.add(rz.atmosphere);
				}
			}
		}

		if(cellList == null || cellList.isEmpty()) return;
		long now = world.getTotalWorldTime();
		Chunk[] chunkRef = new Chunk[1];
		int[] chunkPos = new int[] { Integer.MIN_VALUE, Integer.MIN_VALUE };

		for(int i = 0; i < cellList.size(); i++) {
			CleanCellVolume cells = cellList.get(i);
			EuropaRoomAtmosphere atm = atmList.get(i);
			if(cells.sizeX <= 0 || cells.sizeY <= 0 || cells.sizeZ <= 0) continue;
			if(!hasPlayerNearBox(world, cells.minX, cells.minX + cells.sizeX - 1,
					cells.minZ, cells.minZ + cells.sizeZ - 1, 64.0D)) {
				continue;
			}

			EuropaRoomAtmosphere.HazardSummary hz = atm.computeHazardSummary();
			boolean anyBioHazard = hz.hasToxicAlert() || hz.hasCorrosiveAlert() || hz.hasRadAlert();
			boolean coreboundFlash = CoreboundMode.isCoreboundWorld(world)
					&& (hz.flammableKpa * CoreboundRoomPhysics.STRAT_BOOST) >= EuropaRoomAtmosphere.FLAMMABLE_FLASHOVER_KPA;
			boolean checkFlash = (hz.hasFlammableAlert() || coreboundFlash)
					&& atm.getO2Kpa() >= EuropaRoomAtmosphere.FLAMMABLE_MIN_O2_KPA
					&& atm.canTriggerFlashover(now);
			if(!anyBioHazard && !checkFlash) continue;

			AxisAlignedBB aabb = AxisAlignedBB.getBoundingBox(
					cells.minX, cells.minY, cells.minZ,
					cells.minX + cells.sizeX, cells.minY + cells.sizeY, cells.minZ + cells.sizeZ);

			if(anyBioHazard) {
				List<EntityLivingBase> living = world.getEntitiesWithinAABB(EntityLivingBase.class, aabb);
				for(int j = 0; j < living.size(); j++) {
					EntityLivingBase ent = living.get(j);
					if(ent == null || ent.isDead || ent instanceof EntityPlayer) continue;
					if(EuropaSpaceCompat.isNativeEuropaBreather(ent)) continue;
					int ex = MathHelper.floor_double(ent.posX);
					int ey = MathHelper.floor_double(ent.posY + ent.getEyeHeight() * 0.5D);
					int ez = MathHelper.floor_double(ent.posZ);
					if(!cells.contains(ex, ey, ez)) continue;

					if(hz.hasToxicAlert() && ent.getCreatureAttribute() != EnumCreatureAttribute.UNDEAD) {
						if(hz.toxinKpa >= EuropaRoomAtmosphere.TOXIN_MILD_KPA) {
							float dmg = hz.toxinKpa >= EuropaRoomAtmosphere.TOXIN_LETHAL_KPA ? 3.5F
									: (hz.toxinKpa >= EuropaRoomAtmosphere.TOXIN_DANGER_KPA ? 2.0F : 0.8F);
							ent.attackEntityFrom(ModDamageSource.cloud, dmg);
							ent.addPotionEffect(new PotionEffect(Potion.poison.id, 60, hz.toxinKpa >= EuropaRoomAtmosphere.TOXIN_DANGER_KPA ? 1 : 0));
						} else if(hz.poisonKpa >= EuropaRoomAtmosphere.POISON_MILD_KPA) {
							ent.addPotionEffect(new PotionEffect(Potion.poison.id, 60, hz.poisonKpa >= EuropaRoomAtmosphere.POISON_MODERATE_KPA ? 1 : 0));
							if(hz.poisonKpa >= EuropaRoomAtmosphere.POISON_MODERATE_KPA) {
								ent.attackEntityFrom(EuropaLostEventHandler.DMG_TOXIC_GAS, hz.poisonKpa >= EuropaRoomAtmosphere.POISON_SEVERE_KPA ? 2.0F : 1.0F);
							}
						}
					}
					if(hz.hasCorrosiveAlert()) {
						float cDmg = hz.strongCorrosiveKpa >= 1.0F ? 2.5F
								: (hz.strongCorrosiveKpa >= EuropaRoomAtmosphere.CORROSIVE_STRONG_MILD_KPA ? 1.2F : 0.6F);
						ent.attackEntityFrom(EuropaLostEventHandler.DMG_ACID_MIST, cDmg);
					}
					if(hz.hasRadAlert()) {
						ContaminationUtil.contaminate(ent, HazardType.RADIATION, ContaminationType.CREATIVE, hz.radPerSec);
					}
				}
			}

			if(checkFlash) {
				int[] ignPos = findActiveIgnitionSource(world, cells, chunkRef, chunkPos, now);
				if(ignPos != null) {
					executeRoomFlashover(world, cells, atm, ignPos[0], ignPos[1], ignPos[2], now);
				}
			}
		}
	}

	/**
	 * 玩家在室内使用打火石、火焰弹、岩浆桶或直接放置火/岩浆方块时立即触发一次闪燃判定，
	 * 不必等待周期巡检抽样。不炸毁任何方块/机器，仅产生范围灼烧、点燃实体、火焰/黑烟爆发及二氧化碳+烟雾。
	 */
	public static boolean tryTriggerImmediateIgnitionAt(World world, int x, int y, int z) {
		if(world == null || world.isRemote || world.provider == null) return false;
		if(!isMultiGasSystemEnabled(world)) return false;
		int dim = world.provider.dimensionId;
		CleanCellVolume matchedCells = null;
		EuropaRoomAtmosphere matchedAtm = null;

		synchronized(CLEAN_ZONES) {
			Map<Long, CleanZone> dimMap = CLEAN_ZONES.get(dim);
			if(dimMap != null && !dimMap.isEmpty()) {
				for(CleanZone zone : dimMap.values()) {
					if(zone == null || zone.cells == null || zone.cells.isEmpty() || zone.atmosphere == null) continue;
					if(zone.cells.contains(x, y, z) || zone.cells.contains(x, y + 1, z)) {
						if(matchedAtm == null
								|| (zone.atmosphere.getStatus() == EuropaRoomAtmosphere.STATUS_SEALED
										&& matchedAtm.getStatus() != EuropaRoomAtmosphere.STATUS_SEALED)) {
							matchedCells = zone.cells;
							matchedAtm = zone.atmosphere;
						}
					}
				}
			}
			Map<Long, ResidualZone> resMap = RESIDUAL_ZONES.get(dim);
			if(resMap != null && !resMap.isEmpty()) {
				for(ResidualZone rz : resMap.values()) {
					if(rz == null || rz.cells == null || rz.cells.isEmpty() || rz.atmosphere == null) continue;
					if(rz.cells.contains(x, y, z) || rz.cells.contains(x, y + 1, z)) {
						if(matchedAtm == null
								|| (rz.atmosphere.getStatus() == EuropaRoomAtmosphere.STATUS_SEALED
										&& matchedAtm.getStatus() != EuropaRoomAtmosphere.STATUS_SEALED)) {
							matchedCells = rz.cells;
							matchedAtm = rz.atmosphere;
						}
					}
				}
			}
		}

		if(matchedCells == null || matchedAtm == null) return false;
		if(!matchedAtm.isAcidMistCleared()) return false;
		long now = world.getTotalWorldTime();
		if(matchedAtm.getO2Kpa() < EuropaRoomAtmosphere.FLAMMABLE_MIN_O2_KPA) return false;
		if(!matchedAtm.canTriggerFlashover(now)) return false;
		EuropaRoomAtmosphere.HazardSummary hz = matchedAtm.computeHazardSummary();
		boolean coreboundFlash = CoreboundMode.isCoreboundWorld(world)
				&& (hz.flammableKpa * CoreboundRoomPhysics.STRAT_BOOST) >= EuropaRoomAtmosphere.FLAMMABLE_FLASHOVER_KPA;
		if(!hz.hasFlammableAlert() && !coreboundFlash) return false;

		return executeRoomFlashover(world, matchedCells, matchedAtm, x, y, z, now);
	}

	@SuppressWarnings("unchecked")
	private static boolean executeRoomFlashover(World world, CleanCellVolume cells, EuropaRoomAtmosphere atm,
			int ignX, int ignY, int ignZ, long now) {
		float burnedKpa = atm.triggerFlammableFlashover(now);
		if(burnedKpa <= 0.2F) return false;

		double ix = ignX + 0.5D;
		double iy = ignY + 0.6D;
		double iz = ignZ + 0.5D;
		world.playSoundEffect(ix, iy, iz, "random.explode", 1.35F, 1.15F);
		world.playSoundEffect(ix, iy, iz, "mob.ghast.fireball", 1.20F, 0.85F);
		if(world instanceof WorldServer) {
			WorldServer ws = (WorldServer) world;
			ws.func_147487_a("flame", ix, iy, iz, 32, 1.5D, 0.9D, 1.5D, 0.14D);
			ws.func_147487_a("largesmoke", ix, iy, iz, 24, 1.7D, 1.0D, 1.7D, 0.06D);
			for(int s = 0; s < 8; s++) {
				int rx = cells.minX + world.rand.nextInt(cells.sizeX);
				int ry = cells.minY + world.rand.nextInt(cells.sizeY);
				int rz = cells.minZ + world.rand.nextInt(cells.sizeZ);
				if(cells.contains(rx, ry, rz)) {
					ws.func_147487_a("flame", rx + 0.5D, ry + 0.5D, rz + 0.5D, 14, 0.9D, 0.6D, 0.9D, 0.09D);
					ws.func_147487_a("largesmoke", rx + 0.5D, ry + 0.7D, rz + 0.5D, 10, 0.8D, 0.6D, 0.8D, 0.04D);
				}
			}
		}

		AxisAlignedBB aabb = AxisAlignedBB.getBoundingBox(
				cells.minX, cells.minY, cells.minZ,
				cells.minX + cells.sizeX, cells.minY + cells.sizeY, cells.minZ + cells.sizeZ);
		float searDmg = Math.min(8.0F, 2.5F + burnedKpa * 0.35F);
		List<EntityLivingBase> roomEnts = world.getEntitiesWithinAABB(EntityLivingBase.class, aabb);
		for(int j = 0; j < roomEnts.size(); j++) {
			EntityLivingBase ent = roomEnts.get(j);
			if(ent == null || ent.isDead) continue;
			int ex = MathHelper.floor_double(ent.posX);
			int ey = MathHelper.floor_double(ent.posY + ent.getEyeHeight() * 0.5D);
			int ez = MathHelper.floor_double(ent.posZ);
			if(!cells.contains(ex, ey, ez)) continue;
			if(world instanceof WorldServer && ent instanceof EntityPlayer) {
				WorldServer ws = (WorldServer) world;
				ws.func_147487_a("flame", ent.posX, ent.posY + 1.0D, ent.posZ, 18, 1.2D, 0.8D, 1.2D, 0.11D);
				ws.func_147487_a("largesmoke", ent.posX, ent.posY + 1.2D, ent.posZ, 12, 1.2D, 0.8D, 1.2D, 0.05D);
			}
			if(ent instanceof EntityPlayer) {
				EntityPlayer p = (EntityPlayer) ent;
				ChatComponentTranslation msg = new ChatComponentTranslation("mnga.europa.gas.flashover");
				msg.getChatStyle().setColor(EnumChatFormatting.RED);
				p.addChatComponentMessage(msg);
				if(p.capabilities.isCreativeMode) continue;
			}
			ent.attackEntityFrom(DamageSource.onFire, searDmg);
			ent.setFire(3);
		}
		return true;
	}

	/** 检查洁净室内是否存在活跃明火、熔岩或正在燃烧/拉弧的工业设备（仅查覆盖区块 TE 表，绝不扫全图、不强制加载区块）。 */
	private static int[] findActiveIgnitionSource(World world, CleanCellVolume cells,
			Chunk[] chunkRef, int[] chunkPos, long now) {
		int minX = cells.minX - 1, maxX = cells.minX + cells.sizeX;
		int minY = cells.minY - 1, maxY = cells.minY + cells.sizeY;
		int minZ = cells.minZ - 1, maxZ = cells.minZ + cells.sizeZ;
		int minCx = minX >> 4, maxCx = maxX >> 4;
		int minCz = minZ >> 4, maxCz = maxZ >> 4;
		for(int cx = minCx; cx <= maxCx; cx++) {
			for(int cz = minCz; cz <= maxCz; cz++) {
				Chunk ch = getLoadedChunkCached(world, cx << 4, cz << 4, chunkRef, chunkPos);
				if(ch == null || ch.chunkTileEntityMap == null || ch.chunkTileEntityMap.isEmpty()) continue;
				for(Object o : ch.chunkTileEntityMap.values()) {
					if(!(o instanceof TileEntity)) continue;
					TileEntity te = (TileEntity) o;
					if(te.isInvalid()) continue;
					int tx = te.xCoord, ty = te.yCoord, tz = te.zCoord;
					if(tx < minX || tx > maxX || ty < minY || ty > maxY || tz < minZ || tz > maxZ) continue;
					if(!cells.contains(tx, ty, tz) && !cells.contains(tx, ty + 1, tz)) continue;
					if(isActiveIgnitionTile(te)) {
						return new int[] { tx, ty, tz };
					}
				}
			}
		}

		// 1) 确定性近距扫描：优先扫室内或贴近室内的每位玩家周围 ±6 格（Y: -3..+4），确保玩家面前的明火 1 秒内必定被捕获
		int cMaxX = cells.minX + cells.sizeX - 1;
		int cMaxY = cells.minY + cells.sizeY - 1;
		int cMaxZ = cells.minZ + cells.sizeZ - 1;
		List players = world.playerEntities;
		if(players != null && !players.isEmpty()) {
			for(int pIdx = 0; pIdx < players.size(); pIdx++) {
				Object po = players.get(pIdx);
				if(!(po instanceof EntityPlayer)) continue;
				EntityPlayer p = (EntityPlayer) po;
				int px = MathHelper.floor_double(p.posX);
				int py = MathHelper.floor_double(p.posY);
				int pz = MathHelper.floor_double(p.posZ);
				if(px < cells.minX - 6 || px > cMaxX + 6
						|| py < cells.minY - 4 || py > cMaxY + 4
						|| pz < cells.minZ - 6 || pz > cMaxZ + 6) {
					continue;
				}
				int x0 = Math.max(cells.minX, px - 6);
				int x1 = Math.min(cMaxX, px + 6);
				int y0 = Math.max(Math.max(1, cells.minY), py - 3);
				int y1 = Math.min(Math.min(254, cMaxY), py + 4);
				int z0 = Math.max(cells.minZ, pz - 6);
				int z1 = Math.min(cMaxZ, pz + 6);
				for(int bx = x0; bx <= x1; bx++) {
					for(int bz = z0; bz <= z1; bz++) {
						Chunk ch = getLoadedChunkCached(world, bx, bz, chunkRef, chunkPos);
						if(ch == null) continue;
						int lx = bx & 15;
						int lz = bz & 15;
						for(int by = y0; by <= y1; by++) {
							if(!cells.contains(bx, by, bz)) continue;
							Block b = ch.getBlock(lx, by, lz);
							if(b == Blocks.fire || b == Blocks.lava || b == Blocks.flowing_lava) {
								return new int[] { bx, by, bz };
							}
						}
					}
				}
			}
		}

		// 2) 全屋确定性轮转分片扫描（每秒扫 256 格包围盒体素），确保远离玩家的角落火源/岩浆也会被可靠扫到
		long totalBox = (long) cells.sizeX * (long) cells.sizeY * (long) cells.sizeZ;
		if(totalBox > 0L) {
			int planeXZ = cells.sizeX * cells.sizeZ;
			int steps = (int) Math.min(256L, totalBox);
			long start = ((now / 20L) * 256L) % totalBox;
			for(int s = 0; s < steps; s++) {
				int idx = (int) ((start + s) % totalBox);
				int dy = idx / planeXZ;
				int rem = idx - dy * planeXZ;
				int dz = rem / cells.sizeX;
				int dx = rem - dz * cells.sizeX;
				int rx = cells.minX + dx;
				int ry = cells.minY + dy;
				int rz = cells.minZ + dz;
				if(ry <= 0 || ry >= 255 || !cells.contains(rx, ry, rz)) continue;
				Chunk ch = getLoadedChunkCached(world, rx, rz, chunkRef, chunkPos);
				if(ch == null) continue;
				Block b = ch.getBlock(rx & 15, ry, rz & 15);
				if(b == Blocks.fire || b == Blocks.lava || b == Blocks.flowing_lava) {
					return new int[] { rx, ry, rz };
				}
			}
		}
		return null;
	}

	private static boolean isActiveIgnitionTile(TileEntity te) {
		if(te instanceof TileEntityFurnace) return ((TileEntityFurnace) te).furnaceBurnTime > 0;
		if(te instanceof TileEntityFireboxBase) return ((TileEntityFireboxBase) te).wasOn;
		if(te instanceof TileEntityHeaterOilburner) {
			TileEntityHeaterOilburner ob = (TileEntityHeaterOilburner) te;
			return ob.isOn && ob.tank != null && ob.tank.getFill() > 0;
		}
		if(te instanceof TileEntityMachineWoodBurner) {
			TileEntityMachineWoodBurner wb = (TileEntityMachineWoodBurner) te;
			return wb.isOn && (wb.burnTime > 0 || (wb.liquidBurn && wb.tank != null && wb.tank.getFill() > 0));
		}
		if(te instanceof TileEntityMachineGasFlare) {
			TileEntityMachineGasFlare gf = (TileEntityMachineGasFlare) te;
			return gf.isOn && gf.doesBurn && gf.tank != null && gf.tank.getFill() > 0;
		}
		if(te instanceof TileEntityDiFurnace) return ((TileEntityDiFurnace) te).isProcessing();
		if(te instanceof TileEntityFurnaceBrick) return ((TileEntityFurnaceBrick) te).burnTime > 0;
		if(te instanceof TileEntityFurnaceIron) return ((TileEntityFurnaceIron) te).burnTime > 0;
		if(te instanceof TileEntityMachineArcWelder) return ((TileEntityMachineArcWelder) te).progress > 0;
		if(te instanceof TileEntityMachineArcFurnaceLarge) return ((TileEntityMachineArcFurnaceLarge) te).isProgressing;
		return false;
	}

	/** 将泄压排出的带污染杂气按比例写入欧罗巴维度室外 PollutionHandler（绕过室内分流拦截）。 */
	public static void emitVentedPollutionOutdoors(World world, int x, int y, int z, float[] sootHeavyPoison) {
		if(world == null || world.isRemote || sootHeavyPoison == null || sootHeavyPoison.length < 3) return;
		if(sootHeavyPoison[0] > 0.001F) {
			EuropaPollutionHook.incrementOutdoorPollutionDirect(world, x, y, z,
					com.hbm.handler.pollution.PollutionHandler.PollutionType.SOOT, sootHeavyPoison[0]);
		}
		if(sootHeavyPoison[1] > 0.001F) {
			EuropaPollutionHook.incrementOutdoorPollutionDirect(world, x, y, z,
					com.hbm.handler.pollution.PollutionHandler.PollutionType.HEAVYMETAL, sootHeavyPoison[1]);
		}
		if(sootHeavyPoison[2] > 0.001F) {
			EuropaPollutionHook.incrementOutdoorPollutionDirect(world, x, y, z,
					com.hbm.handler.pollution.PollutionHandler.PollutionType.POISON, sootHeavyPoison[2]);
		}
	}

	/** 漏气点成因分类码（供手持大气分析仪输出精准排障建议）。 */
	public static final int LEAK_REASON_AIR              = 0; // 缺口/空气
	public static final int LEAK_REASON_OPEN_DOOR        = 1; // 未关闭的门/活板门/重型气密门
	public static final int LEAK_REASON_LOW_PRESSURE_MAT = 2; // 落日七号 L3–L4 墙体材质耐压不足（玻璃/木板/泥土等）
	public static final int LEAK_REASON_NON_AIRTIGHT     = 3; // 非气密透风方块（格栅/半砖/栅栏/管道/机器外壳等）

	/** 诊断某个漏气方块的具体成因，便于玩家立刻对症封堵。 */
	public static int diagnoseLeakBlockReason(World world, int x, int y, int z) {
		if(world == null || y < 0 || y > 255 || !isChunkLoaded(world, x, z)) return LEAK_REASON_AIR;
		Block b = world.getBlock(x, y, z);
		if(b == null || b.isAir(world, x, y, z)) return LEAK_REASON_AIR;
		if(b instanceof BlockDoorGeneric || b instanceof BlockDoor || b instanceof BlockTrapDoor) {
			return LEAK_REASON_OPEN_DOOR;
		}
		if(CoreboundMode.isCoreboundWorld(world) && y < 110) {
			boolean glassLike = (b instanceof BlockGlass || b instanceof BlockStainedGlass);
			Material mat = b.getMaterial();
			boolean solidCube = mat != null && !mat.isLiquid() && mat.isSolid() && mat != Material.leaves
					&& b.isOpaqueCube() && b.renderAsNormalBlock();
			if((glassLike || solidCube) && !CoreboundRoomPhysics.isPressureRatedBarrier(world, b, x, y, z)) {
				return LEAK_REASON_LOW_PRESSURE_MAT;
			}
		}
		return LEAK_REASON_NON_AIRTIGHT;
	}

	/**
	 * 手持大气分析仪专用：高精度、高性能腔体气密性扫描（零装箱位图 BFS + 露天 O(1) 短路 + 多破口并发定位 + 地心岩层精准识别）。
	 */
	public static SealResult scanAirtightnessDetailed(World world, int eyeX, int eyeY, int eyeZ) {
		if(world == null || world.isRemote) {
			return new SealResult(false, SealResult.FAIL_OUTDOOR, CleanCellVolume.EMPTY, eyeX, eyeY, eyeZ, null, 0);
		}
		if(!isChunkLoaded(world, eyeX, eyeZ)) {
			return new SealResult(false, SealResult.FAIL_UNLOADED, CleanCellVolume.EMPTY, eyeX, eyeY, eyeZ, null, 0);
		}
		int sx = eyeX, sy = eyeY, sz = eyeZ;
		if(sy <= 1 || sy >= 253 || isAirtightBarrier(world, sx, sy, sz)) {
			// 先尝试玩家脚部高度，再尝试 6 向邻格，全部为实心则直接 O(1) 返回 FAIL_SOLID
			if(eyeY - 1 > 1 && eyeY - 1 < 253 && !isAirtightBarrier(world, eyeX, eyeY - 1, eyeZ)) {
				sy = eyeY - 1;
			} else {
				boolean found = false;
				boolean unloaded = false;
				for(int[] d : DIRS) {
					int nx = eyeX + d[0], ny = eyeY + d[1], nz = eyeZ + d[2];
					if(!isChunkLoaded(world, nx, nz)) {
						unloaded = true;
						continue;
					}
					if(ny > 1 && ny < 253 && !isAirtightBarrier(world, nx, ny, nz)) {
						sx = nx; sy = ny; sz = nz;
						found = true;
						break;
					}
				}
				if(!found) {
					return new SealResult(false, unloaded ? SealResult.FAIL_UNLOADED : SealResult.FAIL_SOLID,
							CleanCellVolume.EMPTY, eyeX, eyeY, eyeZ, null, 0);
				}
			}
		}
		return runFastBfs(world, sx, sy, sz, new int[][] { { sx, sy, sz } },
				sx, sy, sz, sx, sy, sz, false, false, true);
	}

	/** 从室内单个透气坐标发起 6 向严格气密泛洪（以该点为中心前后左右上下各 48 格），用于无洗涤机密闭室的气密复检。 */
	public static SealResult evaluateSealedVolumeFromPoint(World world, int seedX, int seedY, int seedZ) {
		return evaluateSealedVolumeFromPointInternal(world, seedX, seedY, seedZ, false);
	}

	/** 按需激活专用快速泛洪：一旦触及露天天空或越界立即短路失败，跳过破口红框回溯与平面扩展。 */
	private static SealResult evaluateSealedVolumeFromPointFast(World world, int seedX, int seedY, int seedZ) {
		return evaluateSealedVolumeFromPointInternal(world, seedX, seedY, seedZ, true);
	}

	private static SealResult evaluateSealedVolumeFromPointInternal(World world, int seedX, int seedY, int seedZ, boolean fastFailOnly) {
		if(world == null || world.isRemote) {
			return new SealResult(false, CleanCellVolume.EMPTY, seedX, seedY, seedZ);
		}
		if(!isChunkLoaded(world, seedX, seedZ)) {
			return new SealResult(false, SealResult.FAIL_UNLOADED, CleanCellVolume.EMPTY, seedX, seedY, seedZ, null);
		}
		int sx = seedX, sy = seedY, sz = seedZ;
		if(sy <= 1 || sy >= 253 || isAirtightBarrier(world, sx, sy, sz)) {
			boolean found = false;
			boolean unloaded = false;
			for(int[] d : DIRS) {
				int nx = seedX + d[0], ny = seedY + d[1], nz = seedZ + d[2];
				if(!isChunkLoaded(world, nx, nz)) {
					unloaded = true;
					continue;
				}
				if(ny > 1 && ny < 253 && !isAirtightBarrier(world, nx, ny, nz)) {
					sx = nx; sy = ny; sz = nz;
					found = true;
					break;
				}
			}
			if(!found) {
				if(unloaded) {
					return new SealResult(false, SealResult.FAIL_UNLOADED, CleanCellVolume.EMPTY, seedX, seedY, seedZ, null);
				}
				return new SealResult(false, CleanCellVolume.EMPTY, seedX, seedY, seedZ);
			}
		}
		return runFastBfs(world, sx, sy, sz, new int[][] { { sx, sy, sz } },
				seedX, seedY, seedZ, seedX, seedY, seedZ, false, fastFailOnly);
	}

	/**
	 * 轻量零装箱未密闭腔体容积测定（与气密性采用同一套阻挡规则与 {@link BfsScratch} 位图，绝不分配堆内存）：
	 * <ul>
	 *   <li>先执行 O(1) 六轴开阔跨度预检（单轴 > 32 格立刻返回 -1，耗时 < 0.03 ms）；</li>
	 *   <li>再在 ±24 格内做限容 6 向 BFS，一旦容积超过 {@code maxVolume} 或外泄至大洞窟/未加载区立刻返回 -1（判定空间过大，直接向环境空气散热）；</li>
	 *   <li>若成功收敛于 {@code maxVolume} 之内，返回精确腔体格数（供半封闭小室/窄矿道按容积缓慢蓄热）。</li>
	 * </ul>
	 *
	 * @return {@code >0} 半封闭腔体格数；{@code 0} 原点周围全实心；{@code -1} 空间过大/开阔，直接向空气散热
	 */
	public static int measureUnsealedCavityVolume(World world, int originX, int originY, int originZ, int maxVolume) {
		if(world == null || world.isRemote) return -1;
		int limit = Math.max(16, Math.min(maxVolume, Math.min(2048, MAX_SEALED_VOLUME)));
		if(!isChunkLoaded(world, originX, originZ)) return -1;

		// 优先取机器正上方一格或本体/6邻格中的首个透气格作为起点
		int sx = originX, sy = originY + 1, sz = originZ;
		if(sy <= 1 || sy >= 253 || isAirtightBarrier(world, sx, sy, sz)) {
			if(originY > 1 && originY < 253 && !isAirtightBarrier(world, originX, originY, originZ)) {
				sy = originY;
			} else {
				boolean found = false;
				for(int[] d : DIRS) {
					int nx = originX + d[0], ny = originY + d[1], nz = originZ + d[2];
					if(ny <= 1 || ny >= 253) continue;
					if(!isChunkLoaded(world, nx, nz)) return -1;
					if(!isAirtightBarrier(world, nx, ny, nz)) {
						sx = nx; sy = ny; sz = nz;
						found = true;
						break;
					}
				}
				if(!found) return 0;
			}
		}

		final int RADIUS = 24;
		final int MAX_SPAN = 32;
		final int DIM = RADIUS * 2 + 1; // 49; 49^3 = 117,649 << GRID_SIZE (912,673)
		Chunk[] chunkRef = new Chunk[1];
		int[] chunkPos = new int[] { Integer.MIN_VALUE, Integer.MIN_VALUE };

		// 1) 六轴开阔跨度 O(1) 快筛
		int[] raySteps = new int[6];
		for(int d = 0; d < 6; d++) {
			int rx = sx, ry = sy, rz = sz;
			int dx = DIRS[d][0], dy = DIRS[d][1], dz = DIRS[d][2];
			int steps = 0;
			while(steps < MAX_SPAN) {
				rx += dx; ry += dy; rz += dz;
				steps++;
				if(ry <= 1 || ry >= 253) return -1;
				int cState = checkCellCached(world, rx, ry, rz, chunkRef, chunkPos);
				if(cState == CELL_BARRIER) {
					steps--;
					break;
				}
				if(cState == CELL_UNLOADED) return -1;
			}
			raySteps[d] = steps;
		}
		if(raySteps[0] + raySteps[1] + 1 > MAX_SPAN
				|| raySteps[2] + raySteps[3] + 1 > MAX_SPAN
				|| raySteps[4] + raySteps[5] + 1 > MAX_SPAN) {
			return -1;
		}

		// 2) 复用 ThreadLocal 位图执行限容 BFS（finally 严格按 queue[0..tail-1] 清零，零脏位零 GC）
		BfsScratch sc = SCRATCH.get();
		long[] vis = sc.visitedBits;
		int[] queue = sc.queue;
		int boundMinX = sx - RADIUS;
		int boundMinY = sy - RADIUS;
		int boundMinZ = sz - RADIUS;
		int head = 0;
		int tail = 0;

		try {
			int startIdx = (RADIUS * DIM + RADIUS) * DIM + RADIUS;
			if((startIdx >>> 6) >= vis.length) return -1;
			vis[startIdx >>> 6] |= (1L << (startIdx & 63));
			queue[tail++] = startIdx;

			while(head < tail) {
				int cur = queue[head++];
				int lz = cur % DIM;
				int tmp = cur / DIM;
				int ly = tmp % DIM;
				int lx = tmp / DIM;
				int cx = boundMinX + lx;
				int cy = boundMinY + ly;
				int cz = boundMinZ + lz;

				for(int d = 0; d < 6; d++) {
					int nlx = lx + DIRS[d][0];
					int nly = ly + DIRS[d][1];
					int nlz = lz + DIRS[d][2];
					int nx = cx + DIRS[d][0];
					int ny = cy + DIRS[d][1];
					int nz = cz + DIRS[d][2];
					if(ny <= 1 || ny >= 253) return -1;
					if(nlx < 0 || nlx >= DIM || nly < 0 || nly >= DIM || nlz < 0 || nlz >= DIM) {
						int edgeState = checkCellCached(world, nx, ny, nz, chunkRef, chunkPos);
						if(edgeState == CELL_BARRIER) continue;
						return -1;
					}
					int nIdx = (nlx * DIM + nly) * DIM + nlz;
					int word = nIdx >>> 6;
					long mask = 1L << (nIdx & 63);
					if((vis[word] & mask) != 0L) continue;

					int cState = checkCellCached(world, nx, ny, nz, chunkRef, chunkPos);
					if(cState == CELL_BARRIER) continue;
					if(cState == CELL_UNLOADED) return -1;

					if(tail >= limit) return -1;
					vis[word] |= mask;
					queue[tail++] = nIdx;
				}
			}
			return tail;
		} finally {
			for(int i = 0; i < tail; i++) {
				int qIdx = queue[i];
				vis[qIdx >>> 6] &= ~(1L << (qIdx & 63));
			}
		}
	}

	/**
	 * 严格单格 O(1) 查询：仅匹配精确包含 {@code (x, y, z)} 本格的气池，绝不跨 {@code y+1}/{@code y+2} 穿透楼板或隔墙。
	 * 专供排液管、储罐等气体释放口定位所属空间使用。
	 */
	public static EuropaRoomAtmosphere getRoomAtmosphereExactCell(World world, int x, int y, int z) {
		if(world == null || world.provider == null) return null;
		int dim = world.provider.dimensionId;
		Map<Long, RoomIndexEntry[]> idx = getSpatialIndex(dim);
		if(idx.isEmpty()) return null;
		RoomIndexEntry[] entries = idx.get(Long.valueOf(packChunkKey(x >> 4, z >> 4)));
		if(entries == null) return null;
		EuropaRoomAtmosphere best = null;
		for(int i = 0; i < entries.length; i++) {
			RoomIndexEntry e = entries[i];
			if(y < e.minY || y > e.maxY) continue;
			if(e.cells.contains(x, y, z)) {
				if(best == null
						|| (e.atmosphere.getStatus() == EuropaRoomAtmosphere.STATUS_SEALED
								&& best.getStatus() != EuropaRoomAtmosphere.STATUS_SEALED)
						|| e.atmosphere.getEffectiveHaze() < best.getEffectiveHaze()) {
					best = e.atmosphere;
				}
			}
		}
		return best;
	}

	/** O(1) 获取指定气池对应的密闭三维体素位图（供室内蒸汽贴面凝水与满水回压检测使用，零重新 BFS）。 */
	public static CleanCellVolume getRoomVolumeForAtmosphere(World world, EuropaRoomAtmosphere target) {
		if(world == null || world.provider == null || target == null) return null;
		int dim = world.provider.dimensionId;
		synchronized(CLEAN_ZONES) {
			Map<Long, CleanZone> dimMap = CLEAN_ZONES.get(dim);
			if(dimMap != null && !dimMap.isEmpty()) {
				for(CleanZone zone : dimMap.values()) {
					if(zone != null && zone.atmosphere == target && zone.cells != null && !zone.cells.isEmpty()) {
						return zone.cells;
					}
				}
			}
			Map<Long, ResidualZone> resMap = RESIDUAL_ZONES.get(dim);
			if(resMap != null && !resMap.isEmpty()) {
				for(ResidualZone rz : resMap.values()) {
					if(rz != null && rz.atmosphere == target && rz.cells != null && !rz.cells.isEmpty()) {
						return rz.cells;
					}
				}
			}
		}
		return null;
	}

	/** 单次加锁返回密闭室气池及其垂直边界 [minY, maxY] 与体素集合，供落日七号三档气体分层与热源诊断 O(1) 采样。 */
	public static final class RoomBoundsView {
		public final EuropaRoomAtmosphere atmosphere;
		public final CleanCellVolume cells;
		public final int minY;
		public final int maxY;

		RoomBoundsView(EuropaRoomAtmosphere atmosphere, CleanCellVolume cells, int minY, int maxY) {
			this.atmosphere = atmosphere;
			this.cells = cells;
			this.minY = minY;
			this.maxY = maxY;
		}
	}

	/** O(1) 无锁区块索引查询给定坐标所属密闭室气池及垂直跨度（不存在时返回 {@code null}）。 */
	public static RoomBoundsView getRoomAndBoundsAt(World world, int x, int y, int z) {
		if(world == null || world.provider == null) return null;
		int dim = world.provider.dimensionId;
		Map<Long, RoomIndexEntry[]> idx = getSpatialIndex(dim);
		if(idx.isEmpty()) return null;
		RoomIndexEntry[] entries = idx.get(Long.valueOf(packChunkKey(x >> 4, z >> 4)));
		if(entries == null) return null;
		RoomIndexEntry best = null;
		for(int i = 0; i < entries.length; i++) {
			RoomIndexEntry e = entries[i];
			if((y + 1) < e.minY || y > e.maxY) continue;
			if(e.cells.contains(x, y, z) || e.cells.contains(x, y + 1, z)) {
				if(best == null
						|| (e.atmosphere.getStatus() == EuropaRoomAtmosphere.STATUS_SEALED
								&& best.atmosphere.getStatus() != EuropaRoomAtmosphere.STATUS_SEALED)
						|| e.atmosphere.getEffectiveHaze() < best.atmosphere.getEffectiveHaze()) {
					best = e;
				}
			}
		}
		return best != null ? new RoomBoundsView(best.atmosphere, best.cells, best.minY, best.maxY) : null;
	}

	/** O(1) 获取给定坐标所属洁净室（含泄压中房间）的混匀气池对象；位于室外或超限未建压空间时返回 {@code null}。 */
	public static EuropaRoomAtmosphere getRoomAtmosphereAt(World world, int x, int y, int z) {
		if(world == null || world.provider == null) return null;
		int dim = world.provider.dimensionId;
		EuropaRoomAtmosphere best = findRoomAtmosphereDirect(dim, x, y, z);
		if(best != null) return best;

		// 玩家穿行正压风幕气流格时，无痕继承相邻洁净室气池（落日七号禁用正压风幕，直接跳过 2 次 getBlock）
		if(!com.makentmgreatagain.corebound.CoreboundMode.isCoreboundWorld(world)
				&& y >= 0 && y <= 254 && world.blockExists(x, y, z)) {
			Block b0 = world.getBlock(x, y, z);
			Block b1 = world.getBlock(x, y + 1, z);
			if(b0 instanceof BlockAirCurtainField || b1 instanceof BlockAirCurtainField) {
				for(int d = 0; d < 6; d++) {
					EuropaRoomAtmosphere adj = findRoomAtmosphereDirect(dim,
							x + DIRS[d][0], y + DIRS[d][1], z + DIRS[d][2]);
					if(adj == null) continue;
					if(best == null
							|| (adj.getStatus() == EuropaRoomAtmosphere.STATUS_SEALED
									&& best.getStatus() != EuropaRoomAtmosphere.STATUS_SEALED)
							|| adj.getEffectiveHaze() < best.getEffectiveHaze()) {
						best = adj;
					}
				}
			}
		}
		return best;
	}

	private static EuropaRoomAtmosphere findRoomAtmosphereDirect(int dim, int x, int y, int z) {
		Map<Long, RoomIndexEntry[]> idx = getSpatialIndex(dim);
		if(idx.isEmpty()) return null;
		RoomIndexEntry[] entries = idx.get(Long.valueOf(packChunkKey(x >> 4, z >> 4)));
		if(entries == null) return null;
		EuropaRoomAtmosphere best = null;
		for(int i = 0; i < entries.length; i++) {
			RoomIndexEntry e = entries[i];
			if((y + 1) < e.minY || y > e.maxY) continue;
			if(e.cells.contains(x, y, z) || e.cells.contains(x, y + 1, z)) {
				if(best == null
						|| (e.atmosphere.getStatus() == EuropaRoomAtmosphere.STATUS_SEALED
								&& best.getStatus() != EuropaRoomAtmosphere.STATUS_SEALED)
						|| e.atmosphere.getEffectiveHaze() < best.getEffectiveHaze()) {
					best = e.atmosphere;
				}
			}
		}
		return best;
	}

	/** O(1) 无锁区块索引查询竖列 y..y+maxDy 所属的洁净室气池，供多方块/高大机器环境检测复用。 */
	public static EuropaRoomAtmosphere getRoomAtmosphereAtColumn(World world, int x, int y, int z, int maxDy) {
		if(world == null || world.provider == null) return null;
		int dim = world.provider.dimensionId;
		int clampedDy = Math.max(0, maxDy);
		EuropaRoomAtmosphere best = null;
		Map<Long, RoomIndexEntry[]> idx = getSpatialIndex(dim);
		if(!idx.isEmpty()) {
			RoomIndexEntry[] entries = idx.get(Long.valueOf(packChunkKey(x >> 4, z >> 4)));
			if(entries != null) {
				for(int i = 0; i < entries.length; i++) {
					RoomIndexEntry e = entries[i];
					if((y + clampedDy + 1) < e.minY || y > e.maxY) continue;
					boolean hit = false;
					for(int dy = 0; dy <= clampedDy + 1; dy++) {
						if(e.cells.contains(x, y + dy, z)) {
							hit = true;
							break;
						}
					}
					if(hit) {
						if(best == null
								|| (e.atmosphere.getStatus() == EuropaRoomAtmosphere.STATUS_SEALED
										&& best.getStatus() != EuropaRoomAtmosphere.STATUS_SEALED)
								|| e.atmosphere.getEffectiveHaze() < best.getEffectiveHaze()) {
							best = e.atmosphere;
						}
					}
				}
			}
		}
		if(best != null) return best;
		if(!com.makentmgreatagain.corebound.CoreboundMode.isCoreboundWorld(world)
				&& y >= 0 && y <= 254 && world.blockExists(x, y, z)) {
			Block b0 = world.getBlock(x, y, z);
			Block b1 = world.getBlock(x, y + 1, z);
			if(b0 instanceof BlockAirCurtainField || b1 instanceof BlockAirCurtainField) {
				for(int d = 0; d < 6; d++) {
					EuropaRoomAtmosphere adj = findRoomAtmosphereDirect(dim,
							x + DIRS[d][0], y + DIRS[d][1], z + DIRS[d][2]);
					if(adj == null) continue;
					if(best == null
							|| (adj.getStatus() == EuropaRoomAtmosphere.STATUS_SEALED
									&& best.getStatus() != EuropaRoomAtmosphere.STATUS_SEALED)
							|| adj.getEffectiveHaze() < best.getEffectiveHaze()) {
						best = adj;
					}
				}
			}
		}
		return best;
	}

	/**
	 * O(1) 查询给定坐标当前的大气雾霾浓度：
	 * <ul>
	 *   <li>{@code 0.0F}：完全净化后的正压洁净室；</li>
	 *   <li>{@code 0.0F ~ 1.0F}：正在缓慢泄压倒灌，或正被洗涤机净化中的过渡空间；</li>
	 *   <li>{@code 1.0F}：室外或未封闭已完全充满雾霾的区域。</li>
	 * </ul>
	 */
	public static float getAtmosphereHaze(World world, int x, int y, int z) {
		EuropaRoomAtmosphere atm = getRoomAtmosphereAt(world, x, y, z);
		return atm != null ? atm.getEffectiveHaze() : 1.0F;
	}

	/** O(1) 判定给定坐标当前是否处于达标正压洁净室（气密、未超限且原始酸雾占比 < 35%）。 */
	public static boolean isInCompliantCleanRoom(World world, int x, int y, int z) {
		EuropaRoomAtmosphere atm = getRoomAtmosphereAt(world, x, y, z);
		return atm != null && atm.isCompliantCleanRoom();
	}

	/** O(1) 判定给定坐标当前是否处于安全正压洁净空气中（严格要求密闭且原始酸雾低于 35%）。 */
	public static boolean isInCleanRoom(World world, int x, int y, int z) {
		return isInCompliantCleanRoom(world, x, y, z);
	}

	/** 判定某格方块是否构成严格气密屏障。 */
	public static boolean isAirtightBarrier(World world, int x, int y, int z) {
		if(y <= 0 || y >= 255) return false;
		if(world instanceof WorldServer) {
			if(!((WorldServer) world).theChunkProviderServer.chunkExists(x >> 4, z >> 4)) {
				return true;
			}
		}

		Block b = world.getBlock(x, y, z);
		if(b == null || b.isAir(world, x, y, z)) return false;

		// 1) HBM 电动气密门（sliding_seal_door / qe_sliding_door / round_airlock_door 等）：关闭或正在合拢时即视为气密，防止关内门紧接开外门 1 秒动画空窗漏空整座主舱
		if(b instanceof BlockDoorGeneric) {
			BlockDoorGeneric doorBlock = (BlockDoorGeneric) b;
			int[] core = doorBlock.findCore(world, x, y, z);
			if(core != null) {
				if(!isChunkLoaded(world, core[0], core[2])) {
					return true;
				}
				TileEntity te = world.getTileEntity(core[0], core[1], core[2]);
				if(te instanceof TileEntityDoorGeneric) {
					byte st = ((TileEntityDoorGeneric) te).state;
					return st == TileEntityDoorGeneric.STATE_CLOSED || st == TileEntityDoorGeneric.STATE_CLOSING;
				}
			}
			return false;
		}

		boolean corebound = CoreboundMode.isCoreboundWorld(world);

		// 2) 原版门与活板门：关闭时视为阻断，开启时漏气（落日七号深地高压下拒绝原版木门与木活板门，仅铁质可密封）
		if(b instanceof BlockDoor) {
			if(corebound && b.getMaterial() != Material.iron) return false;
			return !((BlockDoor) b).func_150015_f(world, x, y, z);
		}
		if(b instanceof BlockTrapDoor) {
			if(corebound && b.getMaterial() != Material.iron) return false;
			return !BlockTrapDoor.func_150118_d(world.getBlockMetadata(x, y, z));
		}

		// 3) 各类密封透明玻璃（本附属铒玻璃/亚历山大变色玻璃及玻璃板、HBM 硼/铅玻璃、原版玻璃与染色玻璃）均严格气密；落日七号 L3–L4 校验耐压等级
		if(b instanceof BlockErbiumGlass || b instanceof BlockNTMGlass || b instanceof BlockNTMGlassCT
				|| b instanceof BlockNTMGlassPane
				|| b instanceof BlockAlexandriteGlassPane
				|| b instanceof com.makentmgreatagain.blocks.BlockErbiumGlassPane
				|| b instanceof BlockGlass || b instanceof BlockStainedGlass) {
			return !corebound || CoreboundRoomPhysics.isPressureRatedBarrier(world, b, x, y, z);
		}

		// 3b) 光敏相变砖：实心晶脉态严格气密，虚化可穿行态视为开放
		if(b instanceof BlockAlexandritePhaseBrick) {
			return !BlockAlexandritePhaseBrick.isGhostMeta(world.getBlockMetadata(x, y, z));
		}

		// 4) 洗涤机自身占位外壳与正压工业风幕（发生器/气流帘）均构成严格气密屏障
		if(b instanceof BlockPositiveAirScrubber
				|| b instanceof BlockAirCurtainEmitter
				|| b instanceof BlockAirCurtainField
				|| b instanceof com.makentmgreatagain.blocks.BlockZircaloyGrate) {
			return true;
		}

		// 4b) HBM 排液管（MachineDrain）尾部完整核心方块（meta >= 12）为实心 1×1×1 穿墙接管箱，严格气密；前段 2 格圆管占位块保持透气
		if(b instanceof com.hbm.blocks.machine.MachineDrain) {
			return world.getBlockMetadata(x, y, z) >= 12;
		}

		// 5) 其他非完整多方块/钢格栅/栅栏/液体/树叶一律视为透气空间
		if(b instanceof BlockDummyable || b instanceof BlockGrate || b instanceof BlockFence) {
			return false;
		}

		Material mat = b.getMaterial();
		if(mat == null || mat.isLiquid() || !mat.isSolid() || mat == Material.leaves) {
			return false;
		}

		// 6) 普通完整立方体实心方块（混凝土、砖、钢块、木板、泥土、石头、箱子等）严格气密；落日七号 L3–L4 校验墙体耐压门槛
		if(b.isOpaqueCube() && b.renderAsNormalBlock()) {
			return !corebound || CoreboundRoomPhysics.isPressureRatedBarrier(world, b, x, y, z);
		}
		return false;
	}

	/**
	 * 计算正压空气洗涤机 2×3×2 碰撞体积占据的方块闭区间：
	 * {@code [bodyMinX, bodyMinY, bodyMinZ, bodyMaxX, bodyMaxY, bodyMaxZ]}。
	 */
	public static int[] computeMachineBodyBounds(int coreX, int coreY, int coreZ, ForgeDirection dir) {
		ForgeDirection safeDir = (dir == ForgeDirection.NORTH || dir == ForgeDirection.SOUTH
				|| dir == ForgeDirection.EAST || dir == ForgeDirection.WEST) ? dir : ForgeDirection.SOUTH;
		int[] rot = MultiblockHandlerXR.rotate(BlockPositiveAirScrubber.DIMENSIONS, safeDir);
		return new int[] {
			coreX - rot[4], coreY - rot[1], coreZ - rot[2],
			coreX + rot[5], coreY + rot[0], coreZ + rot[3]
		};
	}

	/**
	 * 计算正压空气洗涤机以自身 2×3×2 碰撞体积为中心、前后左右上下各扩展 48 格的作用范围闭区间：
	 * {@code [rangeMinX, rangeMinY, rangeMinZ, rangeMaxX, rangeMaxY, rangeMaxZ]}。
	 */
	public static int[] computeScrubberRangeBounds(int coreX, int coreY, int coreZ, ForgeDirection dir) {
		int[] body = computeMachineBodyBounds(coreX, coreY, coreZ, dir);
		return new int[] {
			body[0] - RANGE_RADIUS, body[1] - RANGE_RADIUS, body[2] - RANGE_RADIUS,
			body[3] + RANGE_RADIUS, body[4] + RANGE_RADIUS, body[5] + RANGE_RADIUS
		};
	}

	private static final int CELL_OPEN = 0;
	private static final int CELL_BARRIER = 1;
	private static final int CELL_UNLOADED = 2;

	private static boolean isChunkLoaded(World world, int x, int z) {
		if(world == null) return false;
		int cx = x >> 4;
		int cz = z >> 4;
		if(world instanceof WorldServer) {
			return ((WorldServer) world).theChunkProviderServer.chunkExists(cx, cz);
		}
		return world.blockExists(x, 64, z);
	}

	/**
	 * 从正压空气洗涤机 2×3×2 机体的出风口周围发起 6 向严格气密泛洪搜索（以机体碰撞体积为中心，前后左右上下各 48 格）。
	 */
	public static SealResult evaluateSealedVolume(World world, int coreX, int coreY, int coreZ, ForgeDirection dir) {
		if(world == null || world.isRemote) {
			return new SealResult(false, CleanCellVolume.EMPTY, coreX, coreY, coreZ);
		}

		int[] body = computeMachineBodyBounds(coreX, coreY, coreZ, dir);
		int bodyMinX = body[0], bodyMinY = body[1], bodyMinZ = body[2];
		int bodyMaxX = body[3], bodyMaxY = body[4], bodyMaxZ = body[5];

		List<int[]> seeds = new ArrayList<int[]>(8);
		boolean seedHitUnloaded = false;
		int topY = bodyMaxY + 1;
		if(topY > 1 && topY < 253) {
			for(int fx = bodyMinX; fx <= bodyMaxX; fx++) {
				for(int fz = bodyMinZ; fz <= bodyMaxZ; fz++) {
					if(!isChunkLoaded(world, fx, fz)) {
						seedHitUnloaded = true;
						continue;
					}
					if(!isAirtightBarrier(world, fx, topY, fz)) {
						seeds.add(new int[] { fx, topY, fz });
					}
				}
			}
		}
		if(seeds.isEmpty()) {
			for(int fx = bodyMinX; fx <= bodyMaxX; fx++) {
				for(int fz = bodyMinZ; fz <= bodyMaxZ; fz++) {
					for(int sy = bodyMinY + 1; sy <= bodyMaxY; sy++) {
						if(sy <= 1 || sy >= 253) continue;
						for(int[] d : DIRS) {
							if(d[1] != 0) continue;
							int sx = fx + d[0], sz = fz + d[2];
							if(sx >= bodyMinX && sx <= bodyMaxX && sz >= bodyMinZ && sz <= bodyMaxZ) continue;
							if(!isChunkLoaded(world, sx, sz)) {
								seedHitUnloaded = true;
								continue;
							}
							if(!isAirtightBarrier(world, sx, sy, sz)) {
								seeds.add(new int[] { sx, sy, sz });
							}
						}
					}
				}
			}
		}
		if(seeds.isEmpty()) {
			if(seedHitUnloaded) {
				return new SealResult(false, SealResult.FAIL_UNLOADED, CleanCellVolume.EMPTY, coreX, bodyMaxY + 1, coreZ, null);
			}
			return new SealResult(false, CleanCellVolume.EMPTY, coreX, bodyMaxY + 1, coreZ);
		}
		int[][] seedArr = seeds.toArray(new int[seeds.size()][]);
		return runFastBfs(world, coreX, coreY, coreZ, seedArr,
				bodyMinX, bodyMinY, bodyMinZ, bodyMaxX, bodyMaxY, bodyMaxZ, true, false);
	}

	private static Chunk getLoadedChunkCached(World world, int x, int z, Chunk[] chunkRef, int[] chunkPos) {
		int cx = x >> 4;
		int cz = z >> 4;
		Chunk ch = chunkRef[0];
		if(ch != null && chunkPos[0] == cx && chunkPos[1] == cz) {
			return ch;
		}
		if(!isChunkLoaded(world, x, z)) {
			return null;
		}
		ch = world.getChunkFromChunkCoords(cx, cz);
		chunkRef[0] = ch;
		chunkPos[0] = cx;
		chunkPos[1] = cz;
		return ch;
	}

	private static Block getBlockSafeCached(World world, int x, int y, int z,
			Chunk[] chunkRef, int[] chunkPos, boolean[] unloadedOut) {
		if(y < 0 || y > 255) return null;
		Chunk ch = getLoadedChunkCached(world, x, z, chunkRef, chunkPos);
		if(ch == null) {
			if(unloadedOut != null) unloadedOut[0] = true;
			return null;
		}
		return ch.getBlock(x & 15, y, z & 15);
	}

	private static boolean isBlockAirtight(World world, Chunk ch, int x, int y, int z, Block b) {
		if(b == null || b.isAir(world, x, y, z)) return false;

		if(b instanceof BlockDoorGeneric) {
			BlockDoorGeneric doorBlock = (BlockDoorGeneric) b;
			int[] core = doorBlock.findCore(world, x, y, z);
			if(core != null) {
				if(!isChunkLoaded(world, core[0], core[2])) {
					return true;
				}
				TileEntity te = world.getTileEntity(core[0], core[1], core[2]);
				if(te instanceof TileEntityDoorGeneric) {
					byte st = ((TileEntityDoorGeneric) te).state;
					return st == TileEntityDoorGeneric.STATE_CLOSED || st == TileEntityDoorGeneric.STATE_CLOSING;
				}
			}
			return false;
		}
		boolean corebound = CoreboundMode.isCoreboundWorld(world);
		if(b instanceof BlockDoor) {
			if(corebound && b.getMaterial() != Material.iron) return false;
			return !((BlockDoor) b).func_150015_f(world, x, y, z);
		}
		if(b instanceof BlockTrapDoor) {
			if(corebound && b.getMaterial() != Material.iron) return false;
			int meta = ch != null ? ch.getBlockMetadata(x & 15, y, z & 15) : world.getBlockMetadata(x, y, z);
			return !BlockTrapDoor.func_150118_d(meta);
		}
		if(b instanceof BlockErbiumGlass || b instanceof BlockNTMGlass || b instanceof BlockNTMGlassCT
				|| b instanceof BlockNTMGlassPane
				|| b instanceof BlockAlexandriteGlassPane
				|| b instanceof com.makentmgreatagain.blocks.BlockErbiumGlassPane
				|| b instanceof BlockGlass || b instanceof BlockStainedGlass) {
			return !corebound || CoreboundRoomPhysics.isPressureRatedBarrier(world, b, x, y, z);
		}
		if(b instanceof BlockAlexandritePhaseBrick) {
			int meta = ch != null ? ch.getBlockMetadata(x & 15, y, z & 15) : world.getBlockMetadata(x, y, z);
			return !BlockAlexandritePhaseBrick.isGhostMeta(meta);
		}
		if(b instanceof BlockPositiveAirScrubber
				|| b instanceof BlockAirCurtainEmitter
				|| b instanceof BlockAirCurtainField
				|| b instanceof com.makentmgreatagain.blocks.BlockZircaloyGrate) {
			return true;
		}
		if(b instanceof com.hbm.blocks.machine.MachineDrain) {
			int meta = ch != null ? ch.getBlockMetadata(x & 15, y, z & 15) : world.getBlockMetadata(x, y, z);
			return meta >= 12;
		}
		if(b instanceof BlockDummyable || b instanceof BlockGrate || b instanceof BlockFence) {
			return false;
		}
		Material mat = b.getMaterial();
		if(mat == null || mat.isLiquid() || !mat.isSolid() || mat == Material.leaves) {
			return false;
		}
		if(b.isOpaqueCube() && b.renderAsNormalBlock()) {
			return !corebound || CoreboundRoomPhysics.isPressureRatedBarrier(world, b, x, y, z);
		}
		return false;
	}

	/** 区块缓存版三态气密屏障检测：显式区分开放空间、气密屏障与未加载区块。 */
	private static int checkCellCached(World world, int x, int y, int z, Chunk[] chunkRef, int[] chunkPos) {
		if(y <= 0 || y >= 255) return CELL_OPEN;
		Chunk ch = getLoadedChunkCached(world, x, z, chunkRef, chunkPos);
		if(ch == null) {
			return CELL_UNLOADED;
		}
		Block b = ch.getBlock(x & 15, y, z & 15);
		return isBlockAirtight(world, ch, x, y, z, b) ? CELL_BARRIER : CELL_OPEN;
	}

	/** 区块缓存版气密屏障检测，大幅降低 48×48×48 大房间泛洪时的区块哈希查询开销。 */
	private static boolean isAirtightBarrierCached(World world, int x, int y, int z,
			Chunk[] chunkRef, int[] chunkPos) {
		return checkCellCached(world, x, y, z, chunkRef, chunkPos) == CELL_BARRIER;
	}

	/** 判断给定坐标上方是否直通真实露天天空（排除玻璃顶温室误判，并在未加载区块时标记 unloadedOut）。 */
	private static boolean hasClearOpenSkyCached(World world, int x, int y, int z,
			Chunk[] chunkRef, int[] chunkPos, boolean[] unloadedOut) {
		if(world == null || y <= 1 || y >= 253) return true;
		Chunk ch = getLoadedChunkCached(world, x, z, chunkRef, chunkPos);
		if(ch == null) {
			if(unloadedOut != null) unloadedOut[0] = true;
			return false;
		}
		int lx = x & 15;
		int lz = z & 15;
		if(!ch.canBlockSeeTheSky(lx, y, lz)) return false;
		int topY = Math.min(254, ch.getTopFilledSegment() + 15);
		for(int yy = y + 1; yy <= topY; yy++) {
			Block above = ch.getBlock(lx, yy, lz);
			if(above != null && isBlockAirtight(world, ch, x, yy, z, above)) {
				return false;
			}
		}
		return true;
	}

	/** 判断方块是否为欧罗巴天然岩层/洞穴/矿脉/地质流体（区分建筑材料与外部自然地形）。 */
	private static boolean isNaturalEuropaBlock(Block b) {
		if(b == null) return false;
		if(b == Blocks.stone || b == Blocks.bedrock || b == Blocks.gravel || b == Blocks.dirt
				|| b == Blocks.obsidian || b == Blocks.lava || b == Blocks.flowing_lava
				|| b == Blocks.ice || b == Blocks.packed_ice || b == Blocks.snow
				|| b == Blocks.water || b == Blocks.flowing_water) {
			return true;
		}
		if(b == ModBlocks.eeloo_rock || b == ModBlocks.corroded_seabed_rock || b == ModBlocks.acid_silt
				|| b == ModBlocks.haloniter_rock || b == ModBlocks.eeloo_porous_rock
				|| b == ModBlocks.ore_gas_hydrate_eeloo || b == ModBlocks.ore_gas_hydrate_eeloo_empty
				|| b == ModBlocks.silicate_stalactite || b == ModBlocks.eeloo_hbm_ore
				|| b == ModBlocks.eeloo_hbm_cluster || b == ModBlocks.eeloo_ore_alexandrite
				|| b == ModBlocks.ore_blue_asbestos || b == ModBlocks.ore_pyrochlore
				|| b == ModBlocks.ore_leadzinc_eeloo || b == ModBlocks.ore_refractory_gold_eeloo
				|| b == ModBlocks.ore_scheelite_eeloo || b == ModBlocks.hydrothermal_vent
				|| b == ModBlocks.acid_nuclear_seawater) {
			return true;
		}
		if(b == com.hbm.blocks.ModBlocks.basalt || b == com.hbm.blocks.ModBlocks.stone_gneiss
				|| b == com.hbm.blocks.ModBlocks.stone_depth || b == com.hbm.blocks.ModBlocks.stone_resource
				|| b == com.hbm.blocks.ModBlocks.stone_porous
				|| b == com.hbm.blocks.ModBlocks.sellafield_slaked) {
			return true;
		}
		// 落日七号（Corebound）四层天然地心岩体/矿脉/基岩/流体（严格排除 thermal_brick、wreck_hull、硅华洁净舱建材套与强化船体装甲等人造建材）
		if(b == CoreboundBlocks.ceiling_bedrock || b == CoreboundBlocks.core_bedrock
				|| b == CoreboundBlocks.vesicular_rock || b == CoreboundBlocks.sublimate_rock
				|| b == CoreboundBlocks.evaporite_rock || b == CoreboundBlocks.ringwoodite_rock
				|| b == CoreboundBlocks.ringwoodite_crystal || b == CoreboundBlocks.supercritical_vent
				|| b == CoreboundBlocks.silicate_slag || b == CoreboundBlocks.gas_cavity_rock
				|| b == CoreboundBlocks.sinter_terrace
				|| b == CoreboundBlocks.graphite_shale || b == CoreboundBlocks.heavy_metal_vein
				|| b == CoreboundBlocks.pitchblende_vein
				|| b == CoreboundBlocks.mantle_basalt
				|| b == CoreboundBlocks.stress_obsidian || b == CoreboundBlocks.volcanic_crystal_ore
				|| b == CoreboundBlocks.iron_nickel_fluid
				|| b instanceof CoreboundBlocks.BlockCoreboundSpike
				|| b == ModBlocks.core_fissure || b == ModBlocks.xen_crystal_cluster
				|| b == ModBlocks.ore_starmetal_nucleus) {
			return true;
		}
		String uname = b.getUnlocalizedName();
		if(uname != null && (uname.startsWith("tile.ore_") || uname.startsWith("tile.cluster_") || uname.startsWith("tile.ore."))) {
			return true;
		}
		return false;
	}

	private static boolean isNaturalLiquidOrCaveHazard(Block b) {
		if(b == null) return false;
		return b == ModBlocks.acid_nuclear_seawater || b == ModBlocks.silicate_stalactite
				|| b == Blocks.lava || b == Blocks.flowing_lava
				|| b == Blocks.water || b == Blocks.flowing_water
				|| b == CoreboundBlocks.iron_nickel_fluid
				|| b instanceof CoreboundBlocks.BlockCoreboundSpike;
	}

	/** 零装箱、位图驱动的高速 6 向泛洪：严格限制房间落于机器碰撞体积前后左右上下各 48 格之内。 */
	private static SealResult runFastBfs(World world, int anchorX, int anchorY, int anchorZ,
			int[][] seeds,
			int bodyMinX, int bodyMinY, int bodyMinZ,
			int bodyMaxX, int bodyMaxY, int bodyMaxZ,
			boolean includeBody, boolean fastFailOnly) {
		return runFastBfs(world, anchorX, anchorY, anchorZ, seeds,
				bodyMinX, bodyMinY, bodyMinZ, bodyMaxX, bodyMaxY, bodyMaxZ,
				includeBody, fastFailOnly, false);
	}

	/**
	 * 零装箱、位图驱动的高速 6 向泛洪核心实现。
	 *
	 * @param multiBreach {@code true} 时启用手持分析仪高精度多破口模式：首个露天漏点命中后在严格预算（≤4096 步）内继续
	 *                    在室内搜索其余独立漏点（最多 4 处 / 48 格），且原点露天直接 O(1) 识别为室外或正上方顶洞。
	 */
	private static SealResult runFastBfs(World world, int anchorX, int anchorY, int anchorZ,
			int[][] seeds,
			int bodyMinX, int bodyMinY, int bodyMinZ,
			int bodyMaxX, int bodyMaxY, int bodyMaxZ,
			boolean includeBody, boolean fastFailOnly, boolean multiBreach) {
		BfsScratch sc = SCRATCH.get();
		long[] vis = sc.visitedBits;
		int[] queue = sc.queue;
		int[] parent = sc.parent;
		short[] colTopBarrierY = sc.colTopBarrierY;
		int[] touchedCols = sc.touchedCols;
		int[] touchedColCountRef = new int[] { 0 };

		int boundMinX = bodyMinX - RANGE_RADIUS;
		int boundMinY = bodyMinY - RANGE_RADIUS;
		int boundMinZ = bodyMinZ - RANGE_RADIUS;
		int boundMaxX = bodyMaxX + RANGE_RADIUS;
		int boundMaxY = bodyMaxY + RANGE_RADIUS;
		int boundMaxZ = bodyMaxZ + RANGE_RADIUS;
		int gridDimX = boundMaxX - boundMinX + 1;
		int gridDimY = boundMaxY - boundMinY + 1;
		int gridDimZ = boundMaxZ - boundMinZ + 1;

		int minX = seeds[0][0], maxX = seeds[0][0];
		int minY = seeds[0][1], maxY = seeds[0][1];
		int minZ = seeds[0][2], maxZ = seeds[0][2];

		int head = 0;
		int tail = 0;
		Chunk[] chunkRef = new Chunk[1];
		int[] chunkPos = new int[] { Integer.MIN_VALUE, Integer.MIN_VALUE };
		boolean unloadedHit = false;

		// 多破口采集状态（仅 multiBreach == true 且命中露天破口时按需分配，常规调用零开销）
		final int MAX_MULTI_SITES = 4;
		final int MAX_MULTI_BLOCKS = 48;
		final int MULTI_POST_BREACH_POP_BUDGET = 4096;
		int multiSiteCount = 0;
		int multiPrimaryX = anchorX, multiPrimaryY = anchorY, multiPrimaryZ = anchorZ;
		int[] multiSiteCenters = null;
		int[] multiBlocks = null;
		int multiBlockCount = 0;
		Set<Long> multiSeenBlocks = null;
		Set<Long> multiSeenSky = null;
		int remainingBudgetAfterBreach = -1;

		try {
			// 先将起点入队并执行 O(1) 露天检测：玩家在露天室外或顶洞正下方时立刻判定，绝不误入下方跨度超限分支
			for(int i = 0; i < seeds.length; i++) {
				int sx = seeds[i][0], sy = seeds[i][1], sz = seeds[i][2];
				if(sx < boundMinX || sx > boundMaxX || sy < boundMinY || sy > boundMaxY || sz < boundMinZ || sz > boundMaxZ) continue;
				if(!isChunkLoaded(world, sx, sz)) {
					unloadedHit = true;
					continue;
				}
				int rdx = sx - boundMinX;
				int rdy = sy - boundMinY;
				int rdz = sz - boundMinZ;
				int bitIdx = (rdy * gridDimZ + rdz) * gridDimX + rdx;
				long mask = 1L << (bitIdx & 63);
				if((vis[bitIdx >>> 6] & mask) != 0L) continue;
				vis[bitIdx >>> 6] |= mask;
				parent[tail] = -1;
				queue[tail++] = (rdx) | (rdy << 7) | (rdz << 14);
				if(sx < minX) minX = sx;
				if(sx > maxX) maxX = sx;
				if(sy < minY) minY = sy;
				if(sy > maxY) maxY = sy;
				if(sz < minZ) minZ = sz;
				if(sz > maxZ) maxZ = sz;

				int colIdx = rdz * gridDimX + rdx;
				int skyState = checkColumnSkyExposedCached(world, sx, sy, sz, colIdx,
						colTopBarrierY, touchedCols, touchedColCountRef, chunkRef, chunkPos);
				if(skyState < 0) {
					unloadedHit = true;
				} else if(skyState > 0) {
					if(fastFailOnly) {
						return new SealResult(false, SealResult.FAIL_LEAK, CleanCellVolume.EMPTY, sx, sy, sz, null);
					}
					if(multiBreach) {
						// 玩家正上方若存在真实屋顶破洞（horizAdj >= 2 && slabAdj >= 1）则标红顶洞；否则处于完全露天室外，O(1) 秒返！
						SealResult roofCheck = buildBreachAtSkyCell(world, queue, parent, -1, sx, sy, sz,
								boundMinX, boundMinY, boundMinZ, chunkRef, chunkPos);
						if(roofCheck.leakY > sy) {
							return roofCheck;
						}
						return new SealResult(false, SealResult.FAIL_OUTDOOR, CleanCellVolume.EMPTY, sx, sy, sz, null, 0);
					}
					return buildBreachAtSkyCell(world, queue, parent, -1, sx, sy, sz,
							boundMinX, boundMinY, boundMinZ, chunkRef, chunkPos);
				}
			}

			// 快速 6 向直线轴跨度预检（最多 294 次查块，< 0.05 ms）：
			// 1) 若射线直通露天天空（非多破口模式）或触及世界顶底，直接快返真实漏口；
			// 2) 若任一轴无露天开放跨度 > MAX_ROOM_SPAN(48)，直接省去数万格 3D BFS（若射线已穿出露天则交由 BFS 精确定位门窗洞口，绝不把穿门望天误判成超限）。
			int rayOriginX = seeds[0][0], rayOriginY = seeds[0][1], rayOriginZ = seeds[0][2];
			int[] raySteps = new int[6];
			boolean[] raySawSky = new boolean[6];
			for(int d = 0; d < 6; d++) {
				int rx = rayOriginX, ry = rayOriginY, rz = rayOriginZ;
				int dx = DIRS[d][0], dy = DIRS[d][1], dz = DIRS[d][2];
				int steps = 0;
				while(steps < MAX_ROOM_SPAN) {
					rx += dx; ry += dy; rz += dz;
					steps++;
					if(ry <= 1 || ry >= 253) {
						if(!multiBreach) {
							if(fastFailOnly) {
								return new SealResult(false, SealResult.FAIL_LEAK, CleanCellVolume.EMPTY, rx, ry, rz, null);
							}
							return buildBreachFromRay(world, rayOriginX, rayOriginY, rayOriginZ, dx, dy, dz, steps,
									chunkRef, chunkPos, false, unloadedHit);
						}
						raySawSky[d] = true;
						break;
					}
					int cState = checkCellCached(world, rx, ry, rz, chunkRef, chunkPos);
					if(cState == CELL_BARRIER) {
						steps--; // 碰壁格不计入开放跨度
						break;
					}
					if(cState == CELL_UNLOADED) {
						steps--;
						unloadedHit = true;
						break;
					}
					// 常规模式（非多破口）向上外其他方向越界且直通露天天空时快返
					if(!multiBreach && dy != 1 && (rx < boundMinX || rx > boundMaxX
							|| ry < boundMinY || ry > boundMaxY
							|| rz < boundMinZ || rz > boundMaxZ)) {
						boolean[] rayUnloaded = new boolean[1];
						if(hasClearOpenSkyCached(world, rx, ry, rz, chunkRef, chunkPos, rayUnloaded)) {
							if(fastFailOnly) {
								return new SealResult(false, SealResult.FAIL_LEAK, CleanCellVolume.EMPTY, rx, ry, rz, null);
							}
							return buildBreachFromRay(world, rayOriginX, rayOriginY, rayOriginZ, dx, dy, dz, steps,
									chunkRef, chunkPos, false, unloadedHit);
						}
						if(rayUnloaded[0]) {
							unloadedHit = true;
						}
						break;
					}
				}
				raySteps[d] = steps;
				if(steps > 0 && !raySawSky[d]) {
					boolean[] tipUnloaded = new boolean[1];
					if(hasClearOpenSkyCached(world, rayOriginX + dx * steps, rayOriginY + dy * steps, rayOriginZ + dz * steps,
							chunkRef, chunkPos, tipUnloaded)) {
						raySawSky[d] = true;
					} else if(tipUnloaded[0]) {
						unloadedHit = true;
					}
				}
			}

			// 轴线总开放跨度检验：仅对未穿出露天的轴做超限早退（穿出门窗望天时交给 BFS 精准标出所有门窗破口）
			int spanX = raySteps[0] + raySteps[1] + 1;
			int spanY = raySteps[2] + raySteps[3] + 1;
			int spanZ = raySteps[4] + raySteps[5] + 1;
			boolean overX = (spanX > MAX_ROOM_SPAN) && (fastFailOnly || (!raySawSky[0] && !raySawSky[1]));
			boolean overY = (spanY > MAX_ROOM_SPAN) && (fastFailOnly || (!raySawSky[2] && !raySawSky[3]));
			boolean overZ = (spanZ > MAX_ROOM_SPAN) && (fastFailOnly || (!raySawSky[4] && !raySawSky[5]));
			if(overX || overY || overZ) {
				int bestDir = -1;
				int bestLen = -1;
				if(overX) {
					if(raySteps[0] > bestLen) { bestLen = raySteps[0]; bestDir = 0; }
					if(raySteps[1] > bestLen) { bestLen = raySteps[1]; bestDir = 1; }
				}
				if(overY) {
					if(raySteps[2] > bestLen) { bestLen = raySteps[2]; bestDir = 2; }
					if(raySteps[3] > bestLen) { bestLen = raySteps[3]; bestDir = 3; }
				}
				if(overZ) {
					if(raySteps[4] > bestLen) { bestLen = raySteps[4]; bestDir = 4; }
					if(raySteps[5] > bestLen) { bestLen = raySteps[5]; bestDir = 5; }
				}
				if(bestDir >= 0 && bestLen > 0) {
					int dx = DIRS[bestDir][0], dy = DIRS[bestDir][1], dz = DIRS[bestDir][2];
					if(fastFailOnly) {
						return new SealResult(false, unloadedHit ? SealResult.FAIL_UNLOADED : SealResult.FAIL_OVERSIZED,
								CleanCellVolume.EMPTY,
								rayOriginX + dx * bestLen, rayOriginY + dy * bestLen, rayOriginZ + dz * bestLen, null);
					}
					return buildBreachFromRay(world, rayOriginX, rayOriginY, rayOriginZ, dx, dy, dz, bestLen,
							chunkRef, chunkPos, true, unloadedHit);
				}
			}

			while(head < tail) {
				if(remainingBudgetAfterBreach == 0) {
					break;
				}
				if(remainingBudgetAfterBreach > 0) {
					remainingBudgetAfterBreach--;
				}
				int curIdx = head;
				int packed = queue[head++];
				int cdx = packed & 0x7F;
				int cdy = (packed >>> 7) & 0x7F;
				int cdz = (packed >>> 14) & 0x7F;
				int cx = boundMinX + cdx;
				int cy = boundMinY + cdy;
				int cz = boundMinZ + cdz;

				if(cy <= 1 || cy >= 253) {
					if(multiSiteCount > 0) break;
					if(fastFailOnly) {
						return new SealResult(false, SealResult.FAIL_LEAK, CleanCellVolume.EMPTY, cx, cy, cz, null);
					}
					return buildBreachFromBfs(world, queue, parent, curIdx, cx, cy, cz,
							boundMinX, boundMinY, boundMinZ, chunkRef, chunkPos, false, false, unloadedHit);
				}

				for(int d = 0; d < 6; d++) {
					int nx = cx + DIRS[d][0];
					int ny = cy + DIRS[d][1];
					int nz = cz + DIRS[d][2];
					if(ny <= 1 || ny >= 253) {
						if(multiSiteCount > 0) {
							remainingBudgetAfterBreach = 0;
							break;
						}
						if(fastFailOnly) {
							return new SealResult(false, SealResult.FAIL_LEAK, CleanCellVolume.EMPTY, nx, ny, nz, null);
						}
						return buildBreachFromBfs(world, queue, parent, curIdx, nx, ny, nz,
								boundMinX, boundMinY, boundMinZ, chunkRef, chunkPos, false, false, unloadedHit);
					}

					// 触及 48 格搜索边界：由完整路径分析区分真超限、地下洞穴漏气、露天漏气与未加载边界
					if(nx < boundMinX || nx > boundMaxX
							|| ny < boundMinY || ny > boundMaxY
							|| nz < boundMinZ || nz > boundMaxZ) {
						int bState = checkCellCached(world, nx, ny, nz, chunkRef, chunkPos);
						if(bState == CELL_BARRIER) continue;
						if(bState == CELL_UNLOADED) {
							unloadedHit = true;
							continue;
						}
						if(multiSiteCount > 0) {
							remainingBudgetAfterBreach = 0;
							break;
						}
						if(fastFailOnly) {
							return new SealResult(false, unloadedHit ? SealResult.FAIL_UNLOADED : SealResult.FAIL_OVERSIZED,
									CleanCellVolume.EMPTY, nx, ny, nz, null);
						}
						return buildBreachFromBfs(world, queue, parent, curIdx, nx, ny, nz,
								boundMinX, boundMinY, boundMinZ, chunkRef, chunkPos, true, false, unloadedHit);
					}

					int ndx = nx - boundMinX;
					int ndy = ny - boundMinY;
					int ndz = nz - boundMinZ;
					int bitIdx = (ndy * gridDimZ + ndz) * gridDimX + ndx;
					long mask = 1L << (bitIdx & 63);
					if((vis[bitIdx >>> 6] & mask) != 0L) continue;
					int nState = checkCellCached(world, nx, ny, nz, chunkRef, chunkPos);
					if(nState == CELL_BARRIER) continue;
					if(nState == CELL_UNLOADED) {
						unloadedHit = true;
						continue;
					}

					// 关键优化与精准定位：一旦触及首个头顶无任何气密遮挡的直通天空格，绝不将其入队漫游至室外；
					// 手持多破口模式下记录该破口并在有限室内预算内继续搜寻其余独立漏点（最多 4 处）。
					int colIdx = ndz * gridDimX + ndx;
					int skyState = checkColumnSkyExposedCached(world, nx, ny, nz, colIdx,
							colTopBarrierY, touchedCols, touchedColCountRef, chunkRef, chunkPos);
					if(skyState < 0) {
						unloadedHit = true;
						continue;
					}
					if(skyState > 0) {
						if(fastFailOnly) {
							return new SealResult(false, SealResult.FAIL_LEAK, CleanCellVolume.EMPTY, nx, ny, nz, null);
						}
						if(!multiBreach) {
							return buildBreachAtSkyCell(world, queue, parent, curIdx, nx, ny, nz,
									boundMinX, boundMinY, boundMinZ, chunkRef, chunkPos);
						}
						// 使用独立集合去重天空格，绝不污染线程复用 vis[] 位图（确保 finally 100% 零残留）
						if(multiSeenSky == null) {
							multiSeenSky = new HashSet<Long>(32);
						}
						if(!multiSeenSky.add(Long.valueOf(packPos(nx, ny, nz)))) {
							continue;
						}
						SealResult single = buildBreachAtSkyCell(world, queue, parent, curIdx, nx, ny, nz,
								boundMinX, boundMinY, boundMinZ, chunkRef, chunkPos);
						if(multiSiteCenters == null) {
							multiSiteCenters = new int[MAX_MULTI_SITES * 3];
							multiBlocks = new int[MAX_MULTI_BLOCKS * 3];
							multiSeenBlocks = new HashSet<Long>(64);
						}
						boolean duplicateSite = false;
						for(int s = 0; s < multiSiteCount; s++) {
							int dist = Math.abs(single.leakX - multiSiteCenters[s * 3])
									+ Math.abs(single.leakY - multiSiteCenters[s * 3 + 1])
									+ Math.abs(single.leakZ - multiSiteCenters[s * 3 + 2]);
							if(dist <= 5) {
								duplicateSite = true;
								break;
							}
						}
						if(!duplicateSite && multiSiteCount < MAX_MULTI_SITES) {
							if(multiSiteCount == 0) {
								multiPrimaryX = single.leakX;
								multiPrimaryY = single.leakY;
								multiPrimaryZ = single.leakZ;
								remainingBudgetAfterBreach = MULTI_POST_BREACH_POP_BUDGET;
							}
							multiSiteCenters[multiSiteCount * 3]     = single.leakX;
							multiSiteCenters[multiSiteCount * 3 + 1] = single.leakY;
							multiSiteCenters[multiSiteCount * 3 + 2] = single.leakZ;
							multiSiteCount++;
						}
						int[] sb = single.leakBlocks;
						if(sb != null) {
							for(int k = 0; k + 2 < sb.length && multiBlockCount < MAX_MULTI_BLOCKS; k += 3) {
								long pk = packPos(sb[k], sb[k + 1], sb[k + 2]);
								if(multiSeenBlocks.add(Long.valueOf(pk))) {
									multiBlocks[multiBlockCount * 3]     = sb[k];
									multiBlocks[multiBlockCount * 3 + 1] = sb[k + 1];
									multiBlocks[multiBlockCount * 3 + 2] = sb[k + 2];
									multiBlockCount++;
								}
							}
						}
						if(multiSiteCount >= MAX_MULTI_SITES || multiBlockCount >= MAX_MULTI_BLOCKS) {
							remainingBudgetAfterBreach = 0;
							break;
						}
						continue;
					}

					vis[bitIdx >>> 6] |= mask;
					if(tail >= MAX_SEALED_VOLUME) {
						if(multiSiteCount > 0) {
							remainingBudgetAfterBreach = 0;
							break;
						}
						if(fastFailOnly) {
							return new SealResult(false, unloadedHit ? SealResult.FAIL_UNLOADED : SealResult.FAIL_OVERSIZED,
									CleanCellVolume.EMPTY, nx, ny, nz, null);
						}
						return buildBreachFromBfs(world, queue, parent, curIdx, nx, ny, nz,
								boundMinX, boundMinY, boundMinZ, chunkRef, chunkPos, true, true, unloadedHit);
					}
					parent[tail] = curIdx;
					queue[tail++] = (ndx) | (ndy << 7) | (ndz << 14);
					if(nx < minX) minX = nx;
					if(nx > maxX) maxX = nx;
					if(ny < minY) minY = ny;
					if(ny > maxY) maxY = ny;
					if(nz < minZ) minZ = nz;
					if(nz > maxZ) maxZ = nz;
					// 任意单轴跨度超过 48 格（48×48×48 上限）：中止泛洪并交由路径分析精准裁定超限或漏气
					if((maxX - minX + 1) > MAX_ROOM_SPAN
							|| (maxY - minY + 1) > MAX_ROOM_SPAN
							|| (maxZ - minZ + 1) > MAX_ROOM_SPAN) {
						if(multiSiteCount > 0) {
							remainingBudgetAfterBreach = 0;
							break;
						}
						if(fastFailOnly) {
							return new SealResult(false, unloadedHit ? SealResult.FAIL_UNLOADED : SealResult.FAIL_OVERSIZED,
									CleanCellVolume.EMPTY, nx, ny, nz, null);
						}
						return buildBreachFromBfs(world, queue, parent, curIdx, nx, ny, nz,
								boundMinX, boundMinY, boundMinZ, chunkRef, chunkPos, true, false, unloadedHit);
					}
				}
			}

			if(multiSiteCount > 0) {
				int[] trimmed = new int[multiBlockCount * 3];
				System.arraycopy(multiBlocks, 0, trimmed, 0, trimmed.length);
				return new SealResult(false, SealResult.FAIL_LEAK, CleanCellVolume.EMPTY,
						multiPrimaryX, multiPrimaryY, multiPrimaryZ, trimmed, multiSiteCount);
			}

			if(unloadedHit) {
				return new SealResult(false, SealResult.FAIL_UNLOADED, CleanCellVolume.EMPTY,
						anchorX, anchorY, anchorZ, null);
			}

			// 将洗涤机自身 2×3×2 格一并纳入紧凑位图，防止玩家紧贴机身边缘误判
			int boxMinX = minX, boxMaxX = maxX;
			int boxMinY = minY, boxMaxY = maxY;
			int boxMinZ = minZ, boxMaxZ = maxZ;
			if(includeBody) {
				if(bodyMinX < boxMinX) boxMinX = bodyMinX;
				if(bodyMaxX > boxMaxX) boxMaxX = bodyMaxX;
				if(bodyMinY < boxMinY) boxMinY = bodyMinY;
				if(bodyMaxY > boxMaxY) boxMaxY = bodyMaxY;
				if(bodyMinZ < boxMinZ) boxMinZ = bodyMinZ;
				if(bodyMaxZ > boxMaxZ) boxMaxZ = bodyMaxZ;
			}

			int sizeX = boxMaxX - boxMinX + 1;
			int sizeY = boxMaxY - boxMinY + 1;
			int sizeZ = boxMaxZ - boxMinZ + 1;
			long[] tightBits = new long[((sizeX * sizeY * sizeZ) + 63) >>> 6];
			int totalCount = 0;

			for(int i = 0; i < tail; i++) {
				int p = queue[i];
				int wx = boundMinX + (p & 0x7F);
				int wy = boundMinY + ((p >>> 7) & 0x7F);
				int wz = boundMinZ + ((p >>> 14) & 0x7F);
				int idx = ((wy - boxMinY) * sizeZ + (wz - boxMinZ)) * sizeX + (wx - boxMinX);
				long m = 1L << (idx & 63);
				if((tightBits[idx >>> 6] & m) == 0L) {
					tightBits[idx >>> 6] |= m;
					totalCount++;
				}
			}
			if(includeBody) {
				for(int wx = bodyMinX; wx <= bodyMaxX; wx++) {
					for(int wy = bodyMinY; wy <= bodyMaxY; wy++) {
						for(int wz = bodyMinZ; wz <= bodyMaxZ; wz++) {
							int idx = ((wy - boxMinY) * sizeZ + (wz - boxMinZ)) * sizeX + (wx - boxMinX);
							long m = 1L << (idx & 63);
							if((tightBits[idx >>> 6] & m) == 0L) {
								tightBits[idx >>> 6] |= m;
								totalCount++;
							}
						}
					}
				}
			}

			CleanCellVolume vol = new CleanCellVolume(boxMinX, boxMinY, boxMinZ, sizeX, sizeY, sizeZ, tightBits, totalCount);
			return new SealResult(true, vol, anchorX, anchorY, anchorZ);
		} finally {
			// 仅清零本次 BFS 触碰的位图槽与列高度缓存，耗时与房间格数线性相关
			for(int i = 0; i < tail; i++) {
				int p = queue[i];
				int rdx = p & 0x7F;
				int rdy = (p >>> 7) & 0x7F;
				int rdz = (p >>> 14) & 0x7F;
				int bitIdx = (rdy * gridDimZ + rdz) * gridDimX + rdx;
				vis[bitIdx >>> 6] = 0L;
			}
			int touchedColCount = touchedColCountRef[0];
			for(int i = 0; i < touchedColCount; i++) {
				colTopBarrierY[touchedCols[i]] = Short.MIN_VALUE;
			}
		}
	}

	/**
	 * 列级气密顶盖快速判定（1=露天直通天空, 0=头顶存在气密遮挡, -1=区块未加载）：
	 * 利用区块高度表 + 1000+y 下界缓存 + ExtendedBlockStorage 空段跳过，绝大多数实心屋顶列仅需 1 次查块。
	 */
	private static int checkColumnSkyExposedCached(World world, int x, int y, int z,
			int colIdx, short[] colTopBarrierY, int[] touchedCols, int[] touchedColCountRef,
			Chunk[] chunkRef, int[] chunkPos) {
		short cached = colTopBarrierY[colIdx];
		if(cached == Short.MIN_VALUE) {
			Chunk ch = getLoadedChunkCached(world, x, z, chunkRef, chunkPos);
			if(ch == null) {
				colTopBarrierY[colIdx] = -2;
				touchedCols[touchedColCountRef[0]++] = colIdx;
				return -1;
			}
			int lx = x & 15;
			int lz = z & 15;
			int hm = ch.getHeightValue(lx, lz);
			if(hm > 0 && (hm - 1) >= y) {
				int roofY = hm - 1;
				Block rb = ch.getBlock(lx, roofY, lz);
				if(rb != null && isBlockAirtight(world, ch, x, roofY, z, rb)) {
					colTopBarrierY[colIdx] = (short) (1000 + roofY);
					touchedCols[touchedColCountRef[0]++] = colIdx;
					return 0;
				}
			}
			short exact = computeColumnTopAirtightY(world, ch, x, z, 0);
			colTopBarrierY[colIdx] = exact;
			touchedCols[touchedColCountRef[0]++] = colIdx;
			return (y > exact) ? 1 : 0;
		}
		if(cached == -2) {
			return -1;
		}
		if(cached >= 1000) {
			int lowerBound = cached - 1000;
			if(y <= lowerBound) {
				return 0;
			}
			Chunk ch = getLoadedChunkCached(world, x, z, chunkRef, chunkPos);
			if(ch == null) {
				colTopBarrierY[colIdx] = -2;
				return -1;
			}
			short above = computeColumnTopAirtightY(world, ch, x, z, lowerBound + 1);
			short exact = (above >= 0) ? above : (short) lowerBound;
			colTopBarrierY[colIdx] = exact;
			return (y > exact) ? 1 : 0;
		}
		return (y > cached) ? 1 : 0;
	}

	/** 计算列 (x, z) 在 [minY..topY] 中最高气密方块的 Y 坐标（-1 表示无气密方块），跳过空 ExtendedBlockStorage 段。 */
	private static short computeColumnTopAirtightY(World world, Chunk ch, int x, int z, int minY) {
		if(ch == null) return -2;
		int lx = x & 15;
		int lz = z & 15;
		int topY = Math.min(254, ch.getTopFilledSegment() + 15);
		if(topY < minY) return -1;
		net.minecraft.world.chunk.storage.ExtendedBlockStorage[] storages = ch.getBlockStorageArray();
		int minSec = Math.max(0, minY >> 4);
		for(int sec = topY >> 4; sec >= minSec; sec--) {
			net.minecraft.world.chunk.storage.ExtendedBlockStorage ebs = (storages != null && sec < storages.length) ? storages[sec] : null;
			if(ebs == null || ebs.isEmpty()) continue;
			int yHi = Math.min(topY, (sec << 4) + 15);
			int yLo = Math.max(minY, sec << 4);
			for(int yy = yHi; yy >= yLo; yy--) {
				Block b = ch.getBlock(lx, yy, lz);
				if(b != null && isBlockAirtight(world, ch, x, yy, z, b)) {
					return (short) yy;
				}
			}
		}
		return -1;
	}

	/**
	 * 评估路径节点 {@code (x, y, z)} 垂直于行进方向 {@code (sdx, sdy, sdz)} 截面上的门洞/破口几何特征（零堆分配）：
	 * <p>打包返回 {@code bit[0..2]=frameAdj, bit[3..5]=trueFrame, bit[6]=oppositePinched, bit[7]=trueOppositePinched}。</p>
	 * <ul>
	 *   <li>只有相对两侧同时为气密墙（如左+右或上+下）或三面包围（{@code frameAdj >= 3}），才视为真实门洞/咽喉；</li>
	 *   <li>普通的室内“地板+单侧机器/墙角/木板”L 型邻接（{@code frameAdj == 2} 且无对向夹逼）严格判为非门洞，彻底杜绝室内误标红框。</li>
	 * </ul>
	 */
	private static int evalCrossSectionAperture(World world, int x, int y, int z,
			int sdx, int sdy, int sdz, Chunk[] chunkRef, int[] chunkPos) {
		int ax0, ay0, az0, bx0, by0, bz0;
		if(sdx != 0) {
			ax0 = 0; ay0 = 1; az0 = 0;
			bx0 = 0; by0 = 0; bz0 = 1;
		} else if(sdy != 0) {
			ax0 = 1; ay0 = 0; az0 = 0;
			bx0 = 0; by0 = 0; bz0 = 1;
		} else {
			ax0 = 1; ay0 = 0; az0 = 0;
			bx0 = 0; by0 = 1; bz0 = 0;
		}

		boolean aPos = checkCellCached(world, x + ax0, y + ay0, z + az0, chunkRef, chunkPos) == CELL_BARRIER;
		boolean aNeg = checkCellCached(world, x - ax0, y - ay0, z - az0, chunkRef, chunkPos) == CELL_BARRIER;
		boolean bPos = checkCellCached(world, x + bx0, y + by0, z + bz0, chunkRef, chunkPos) == CELL_BARRIER;
		boolean bNeg = checkCellCached(world, x - bx0, y - by0, z - bz0, chunkRef, chunkPos) == CELL_BARRIER;

		int fa = (aPos ? 1 : 0) + (aNeg ? 1 : 0) + (bPos ? 1 : 0) + (bNeg ? 1 : 0);
		boolean aPosT = aPos && (checkCellCached(world, x + ax0 - sdx, y + ay0 - sdy, z + az0 - sdz, chunkRef, chunkPos) == CELL_OPEN
				|| checkCellCached(world, x + ax0 + sdx, y + ay0 + sdy, z + az0 + sdz, chunkRef, chunkPos) == CELL_OPEN);
		boolean aNegT = aNeg && (checkCellCached(world, x - ax0 - sdx, y - ay0 - sdy, z - az0 - sdz, chunkRef, chunkPos) == CELL_OPEN
				|| checkCellCached(world, x - ax0 + sdx, y - ay0 + sdy, z - az0 + sdz, chunkRef, chunkPos) == CELL_OPEN);
		boolean bPosT = bPos && (checkCellCached(world, x + bx0 - sdx, y + by0 - sdy, z + bz0 - sdz, chunkRef, chunkPos) == CELL_OPEN
				|| checkCellCached(world, x + bx0 + sdx, y + by0 + sdy, z + bz0 + sdz, chunkRef, chunkPos) == CELL_OPEN);
		boolean bNegT = bNeg && (checkCellCached(world, x - bx0 - sdx, y - by0 - sdy, z - bz0 - sdz, chunkRef, chunkPos) == CELL_OPEN
				|| checkCellCached(world, x - bx0 + sdx, y - by0 + sdy, z - bz0 + sdz, chunkRef, chunkPos) == CELL_OPEN);

		int tf = (aPosT ? 1 : 0) + (aNegT ? 1 : 0) + (bPosT ? 1 : 0) + (bNegT ? 1 : 0);
		boolean oppPinched = (aPos && aNeg) || (bPos && bNeg);
		boolean trueOppPinched = (aPosT && aNegT) || (bPosT && bNegT);
		return (fa & 7) | ((tf & 7) << 3) | (oppPinched ? 64 : 0) | (trueOppPinched ? 128 : 0);
	}

	/**
	 * 从 BFS 首次触及的直通天空格 {@code (skyX, skyY, skyZ)} 精准定位唯一真实的墙/门窗破口或屋顶洞：
	 * <ul>
	 *   <li>因为 BFS 从不将天空格入队，{@code px[depth-2]} 必然处于屋顶遮挡之内，{@code px[depth-1]=skyCell} 必然是首个跃出至露天的位置；</li>
	 *   <li>仅在近端屋檐窗口（最多回看 5 步）内优先匹配<strong>具备对向夹逼（左+右 / 上+下）或三面框体</strong>的真实穿墙洞口，
	 *       绝不把室内普通“地板+单侧机器/墙角”L 角误标成破口；</li>
	 *   <li>若为宽大门洞（中央格无对向夹逼），直接锁定在室内→室外跃迁阈值格，不倒退进室内乱标；</li>
	 *   <li>若路径未穿过真实墙洞且正上方存在真实屋顶板洞口，则标定屋顶洞。</li>
	 * </ul>
	 */
	private static SealResult buildBreachAtSkyCell(World world,
			int[] queue, int[] parent, int parentIdx, int skyX, int skyY, int skyZ,
			int boundMinX, int boundMinY, int boundMinZ,
			Chunk[] chunkRef, int[] chunkPos) {
		// 1) 回溯从洗涤机到首个天空格的最短路径（不含室外漫游段）
		int depth = 1;
		int walk = parentIdx;
		while(walk >= 0 && depth < 1024) {
			depth++;
			walk = parent[walk];
		}
		int[] px = new int[depth];
		int[] py = new int[depth];
		int[] pz = new int[depth];
		px[depth - 1] = skyX;
		py[depth - 1] = skyY;
		pz[depth - 1] = skyZ;
		walk = parentIdx;
		for(int i = depth - 2; i >= 0 && walk >= 0; i--) {
			int p = queue[walk];
			px[i] = boundMinX + (p & 0x7F);
			py[i] = boundMinY + ((p >>> 7) & 0x7F);
			pz[i] = boundMinZ + ((p >>> 14) & 0x7F);
			walk = parent[walk];
		}

		// 2) 评估路径上每一步的对向夹逼门洞特征（严格排除室内 L 型墙角/机器旁）
		int bestPortalIdx = -1;
		int bestPortalScore = 0;
		int bestPortalFrameAdj = 0;

		if(depth > 1) {
			int[] frameAdjArr = new int[depth];
			int[] trueFrameArr = new int[depth];
			boolean[] realApertureArr = new boolean[depth];
			boolean[] truePortalArr = new boolean[depth];
			for(int i = 1; i < depth; i++) {
				int sdx = px[i] - px[i - 1];
				int sdy = py[i] - py[i - 1];
				int sdz = pz[i] - pz[i - 1];
				int ap = evalCrossSectionAperture(world, px[i], py[i], pz[i], sdx, sdy, sdz, chunkRef, chunkPos);
				int fa = ap & 7;
				int tf = (ap >>> 3) & 7;
				boolean opp = (ap & 64) != 0;
				boolean trueOpp = (ap & 128) != 0;
				frameAdjArr[i] = fa;
				trueFrameArr[i] = tf;
				realApertureArr[i] = opp || (fa >= 3);
				truePortalArr[i] = trueOpp || (fa >= 3 && tf >= 2) || (opp && tf >= 1);
			}

			// 仅在紧邻露天出口的屋檐外挑窗口内（最多回看 5 步）寻找真实对向夹逼的穿墙洞口
			int windowStart = Math.max(1, depth - 5);
			for(int i = depth - 1; i >= windowStart; i--) {
				if(!truePortalArr[i]) continue;
				int fa = frameAdjArr[i];
				int tf = trueFrameArr[i];
				boolean isExitDrop = (i == depth - 1) || (frameAdjArr[i + 1] < fa);
				int score = tf * 22 + fa * 12 + (isExitDrop ? 8 : 0);
				if(i < depth - 1 && (tf > trueFrameArr[depth - 1] || fa > frameAdjArr[depth - 1])) {
					score += 10;
				}
				if(score > bestPortalScore) {
					bestPortalScore = score;
					bestPortalIdx = i;
					bestPortalFrameAdj = fa;
				}
			}

			// 仅当屋檐窗口完全无真门洞时，向后检查是否存在明显的穿墙收口（要求严格对向夹逼且出洞后立刻开阔）
			if(bestPortalIdx < 0) {
				for(int i = windowStart - 1; i >= 1; i--) {
					if(truePortalArr[i] && (i + 1 >= depth || !realApertureArr[i + 1])) {
						bestPortalIdx = i;
						bestPortalFrameAdj = frameAdjArr[i];
						break;
					}
				}
			}
		}

		// 3) 扫描正上方是否存在真正的屋顶破洞（要求该层至少紧贴 1 块上下开放的水平顶板，排除室外垂直立墙拐角）
		int bestCeilY = -1;
		int bestCeilAdj = 0;
		int bestCeilSlabAdj = 0;
		int maxScanY = Math.min(253, skyY + MAX_ROOM_SPAN);
		for(int ty = skyY; ty <= maxScanY; ty++) {
			if(checkCellCached(world, skyX, ty, skyZ, chunkRef, chunkPos) != CELL_OPEN) break;
			int horizAdj = 0;
			int slabAdj = 0;
			for(int d = 0; d < 6; d++) {
				if(DIRS[d][1] != 0) continue;
				int nx = skyX + DIRS[d][0], nz = skyZ + DIRS[d][2];
				if(checkCellCached(world, nx, ty, nz, chunkRef, chunkPos) == CELL_BARRIER) {
					horizAdj++;
					// 真正屋顶板方块下方应为室内空气（或上方直面露天空气且下方为室内空气）
					if(checkCellCached(world, nx, ty - 1, nz, chunkRef, chunkPos) == CELL_OPEN) {
						slabAdj++;
					}
				}
			}
			if(horizAdj >= 2 && slabAdj >= 1 && (slabAdj > bestCeilSlabAdj || (slabAdj == bestCeilSlabAdj && horizAdj > bestCeilAdj))) {
				bestCeilAdj = horizAdj;
				bestCeilSlabAdj = slabAdj;
				bestCeilY = ty;
				if(horizAdj == 4 && slabAdj >= 2) break;
			}
		}

		// 4) 综合裁决：
		//    - 若路径上命中真实对向夹逼穿墙洞口（尤其是严格位于 skyCell 之前的墙洞），优先标定该墙洞；
		//    - 若无墙洞且上方存在真实屋顶破洞，标定屋顶洞；
		//    - 否则（例如宽敞 5×5 敞开大门直接通室外），直接锁定在室内→室外跃迁阈值 skyCell 本身，绝不退回室内误标机器旁墙角。
		boolean hasWallPortalBeforeSky = (bestPortalIdx >= 1 && bestPortalIdx < depth - 1);
		if(bestCeilY > skyY && bestCeilAdj >= 2 && bestCeilSlabAdj >= 1
				&& !hasWallPortalBeforeSky
				&& (bestPortalIdx < 0 || bestCeilAdj > bestPortalFrameAdj)) {
			return expandBreachInPlane(world, skyX, bestCeilY, skyZ, 0, 1, 0, chunkRef, chunkPos);
		}

		if(bestPortalIdx >= 1) {
			int bx = px[bestPortalIdx], by = py[bestPortalIdx], bz = pz[bestPortalIdx];
			int sdx = bx - px[bestPortalIdx - 1];
			int sdy = by - py[bestPortalIdx - 1];
			int sdz = bz - pz[bestPortalIdx - 1];
			return expandBreachInPlane(world, bx, by, bz, sdx, sdy, sdz, chunkRef, chunkPos);
		}

		if(bestCeilY >= skyY && bestCeilAdj >= 2 && bestCeilSlabAdj >= 1) {
			return expandBreachInPlane(world, skyX, bestCeilY, skyZ, 0, 1, 0, chunkRef, chunkPos);
		}
		if(depth > 1) {
			int sdx = px[depth - 1] - px[depth - 2];
			int sdy = py[depth - 1] - py[depth - 2];
			int sdz = pz[depth - 1] - pz[depth - 2];
			return expandBreachInPlane(world, skyX, skyY, skyZ, sdx, sdy, sdz, chunkRef, chunkPos);
		}
		return new SealResult(false, SealResult.FAIL_LEAK, CleanCellVolume.EMPTY,
				skyX, skyY, skyZ, new int[] { skyX, skyY, skyZ });
	}

	/** 从直线射线逃逸路径构造真实缺口结果。 */
	private static SealResult buildBreachFromRay(World world,
			int ox, int oy, int oz, int dx, int dy, int dz, int steps,
			Chunk[] chunkRef, int[] chunkPos, boolean hitBoundary, boolean unloadedHit) {
		int len = steps + 1;
		int[] px = new int[len];
		int[] py = new int[len];
		int[] pz = new int[len];
		for(int i = 0; i < len; i++) {
			px[i] = ox + dx * i;
			py[i] = oy + dy * i;
			pz[i] = oz + dz * i;
		}
		return locateBreachOnPath(world, px, py, pz, len, chunkRef, chunkPos, hitBoundary, false, unloadedHit);
	}

	/** 从 BFS 最短逃逸路径回溯并构造真实缺口或超限结果。 */
	private static SealResult buildBreachFromBfs(World world,
			int[] queue, int[] parent, int lastIdx, int escapeX, int escapeY, int escapeZ,
			int boundMinX, int boundMinY, int boundMinZ,
			Chunk[] chunkRef, int[] chunkPos, boolean hitBoundary, boolean exceededVolume, boolean unloadedHit) {
		int depth = 1; // 包含最后的 escape 点
		int walk = lastIdx;
		while(walk >= 0 && depth < 1024) {
			depth++;
			walk = parent[walk];
		}
		int[] px = new int[depth];
		int[] py = new int[depth];
		int[] pz = new int[depth];
		px[depth - 1] = escapeX;
		py[depth - 1] = escapeY;
		pz[depth - 1] = escapeZ;
		walk = lastIdx;
		for(int i = depth - 2; i >= 0 && walk >= 0; i--) {
			int p = queue[walk];
			px[i] = boundMinX + (p & 0x7F);
			py[i] = boundMinY + ((p >>> 7) & 0x7F);
			pz[i] = boundMinZ + ((p >>> 14) & 0x7F);
			walk = parent[walk];
		}
		return locateBreachOnPath(world, px, py, pz, depth, chunkRef, chunkPos, hitBoundary, exceededVolume, unloadedHit);
	}

	/**
	 * 沿最短逃逸路径识别真实漏气破口、未加载边界或「超限 48 格/110,592 格需分舱」：
	 * <ul>
	 *   <li>若路径或边界触及未加载区块（且未确认直通露天漏口），返回 {@link SealResult#FAIL_UNLOADED}，避免误判超限；</li>
	 *   <li>若因触及 48 格边界或超过 110,592 格上限而终止，且路径未露露天天空时，进一步检测是否已通往外部自然地形/地下开放洞穴：
	 *       通往自然洞穴/外部岩层优先判定 {@link SealResult#FAIL_LEAK} 并标出通口位置，仅对真正的封闭超大建筑空间判定 {@link SealResult#FAIL_OVERSIZED}；</li>
	 *   <li>否则按墙/门/顶破口判定 {@link SealResult#FAIL_LEAK} 并展开相连缺口方块（最多 24 格）供高亮与泄压速率计算。</li>
	 * </ul>
	 */
	private static SealResult locateBreachOnPath(World world,
			int[] px, int[] py, int[] pz, int len,
			Chunk[] chunkRef, int[] chunkPos, boolean hitBoundary, boolean exceededVolume, boolean unloadedHit) {
		if(len <= 0) {
			return new SealResult(false, SealResult.FAIL_LEAK, CleanCellVolume.EMPTY, 0, 64, 0, null);
		}
		boolean[] pathUnloaded = new boolean[] { unloadedHit };
		int[] frameAdjArr = new int[len];
		int[] trueFrameArr = new int[len];
		boolean[] realApertureArr = new boolean[len];
		boolean[] truePortalArr = new boolean[len];
		int[] artAdjArr = new int[len];

		int lastStrongIdx = -1;
		int lastWeakIdx = -1;
		int lastBuiltFrameIdx = -1;
		int lastBuiltWeakIdx = -1;
		int lastBuiltAdjIdx = -1;
		int bestTruePortalIdx = -1;
		int bestTruePortalScore = 0;
		int firstSkyIdx = -1;
		boolean sawArtificialWallOrCeil = false;
		boolean sawNaturalHazard = false;

		boolean prevSeesSky = hasClearOpenSkyCached(world, px[0], py[0], pz[0], chunkRef, chunkPos, pathUnloaded);
		boolean anySeesSky = prevSeesSky;
		int openSkyStreak = 0;
		int effectiveLen = len;

		for(int i = 0; i < len; i++) {
			int x = px[i], y = py[i], z = pz[i];
			int sdx = (i >= 1) ? (x - px[i - 1]) : 0;
			int sdy = (i >= 1) ? (y - py[i - 1]) : 0;
			int sdz = (i >= 1) ? (z - pz[i - 1]) : 0;

			int frameAdj = 0;
			int trueFrame = 0;
			boolean realAperture = false;
			boolean truePortal = false;
			if(i >= 1) {
				int ap = evalCrossSectionAperture(world, x, y, z, sdx, sdy, sdz, chunkRef, chunkPos);
				frameAdj = ap & 7;
				trueFrame = (ap >>> 3) & 7;
				boolean opp = (ap & 64) != 0;
				boolean trueOpp = (ap & 128) != 0;
				realAperture = opp || (frameAdj >= 3);
				truePortal = trueOpp || (frameAdj >= 3 && trueFrame >= 2) || (opp && trueFrame >= 1);
			}

			int totalAdj = 0;
			int artAdj = 0;
			for(int d = 0; d < 6; d++) {
				int ddx = DIRS[d][0], ddy = DIRS[d][1], ddz = DIRS[d][2];
				int nx = x + ddx, ny = y + ddy, nz = z + ddz;
				Block nb = getBlockSafeCached(world, nx, ny, nz, chunkRef, chunkPos, pathUnloaded);
				if(nb != null) {
					Chunk nCh = getLoadedChunkCached(world, nx, nz, chunkRef, chunkPos);
					if(isBlockAirtight(world, nCh, nx, ny, nz, nb)) {
						totalAdj++;
						if(!isNaturalEuropaBlock(nb) && !(nb instanceof BlockPositiveAirScrubber)) {
							artAdj++;
							if(ddy >= 0) {
								sawArtificialWallOrCeil = true;
							}
						}
					} else if(isNaturalLiquidOrCaveHazard(nb)) {
						sawNaturalHazard = true;
					}
				}
			}

			frameAdjArr[i] = frameAdj;
			trueFrameArr[i] = trueFrame;
			realApertureArr[i] = realAperture;
			truePortalArr[i] = truePortal;
			artAdjArr[i] = artAdj;
			if(artAdj > 0) {
				lastBuiltAdjIdx = i;
			}

			if(i >= 1) {
				boolean seesSky = hasClearOpenSkyCached(world, x, y, z, chunkRef, chunkPos, pathUnloaded);
				if(seesSky) {
					anySeesSky = true;
					if(!prevSeesSky && firstSkyIdx < 0) {
						firstSkyIdx = i;
					}
				}
				prevSeesSky = seesSky;

				if(firstSkyIdx < 0 || i <= firstSkyIdx || (sdy > 0 && i <= firstSkyIdx + 2)) {
					if(realAperture) {
						lastStrongIdx = i;
						if(artAdj > 0) {
							lastBuiltFrameIdx = i;
						}
					} else if(frameAdj >= 1) {
						lastWeakIdx = i;
						if(artAdj > 0) {
							lastBuiltWeakIdx = i;
						}
					}
				}

				if(firstSkyIdx >= 0 && i >= firstSkyIdx + 2 && (sdy <= 0 || !realAperture)) {
					effectiveLen = i + 1;
					break;
				}
				if(seesSky && totalAdj == 0) {
					openSkyStreak++;
					if(openSkyStreak >= 3) {
						effectiveLen = i + 1;
						break;
					}
				} else {
					openSkyStreak = 0;
				}
			}
		}

		int lastBuiltTransitionIdx = -1;
		int lastStrongTransitionIdx = -1;
		int firstEntryPortalIdx = -1;
		int lastBuiltEntryPortalIdx = -1;
		boolean enteredNaturalTunnel = false;
		for(int i = 1; i < effectiveLen; i++) {
			int fa = frameAdjArr[i];
			int tf = trueFrameArr[i];
			boolean realAp = realApertureArr[i];
			boolean truePort = truePortalArr[i];
			boolean prevRealAp = realApertureArr[i - 1];
			// 仅当截面存在真实对向夹逼（左+右或上+下）或三面框体，且前驱非狭口时，才认作厚壁隧道口或穿墙门洞
			if(truePort && !prevRealAp) {
				if(firstEntryPortalIdx < 0) {
					firstEntryPortalIdx = i;
					if(artAdjArr[i] == 0) {
						enteredNaturalTunnel = true;
					}
				}
				if(artAdjArr[i] > 0 && !enteredNaturalTunnel) {
					lastBuiltEntryPortalIdx = i;
				}
			}
			if(i <= effectiveLen - 3) {
				boolean dropsAfter = !realApertureArr[i + 1] || (i + 2 < effectiveLen && !realApertureArr[i + 2]);
				if(truePort && dropsAfter) {
					int portalScore = tf * 25 + fa * 10 + (artAdjArr[i] > 0 ? 18 : 0);
					if(portalScore >= bestTruePortalScore) {
						bestTruePortalScore = portalScore;
						bestTruePortalIdx = i;
					}
				}
				if(realAp && dropsAfter) {
					lastStrongTransitionIdx = i;
					if(artAdjArr[i] > 0) {
						lastBuiltTransitionIdx = i;
					}
				}
			}
		}
		int chosenEntryPortalIdx = (lastBuiltEntryPortalIdx >= 1) ? lastBuiltEntryPortalIdx : firstEntryPortalIdx;

		int caveBreachIdx = -1;
		if((exceededVolume || hitBoundary) && !anySeesSky) {
			if(pathUnloaded[0]) {
				int ex = px[len - 1], ey = py[len - 1], ez = pz[len - 1];
				return new SealResult(false, SealResult.FAIL_UNLOADED, CleanCellVolume.EMPTY,
						ex, ey, ez, null);
			}

			int ex = px[len - 1], ey = py[len - 1], ez = pz[len - 1];
			// 扩大至 64 格垂直探底，完整覆盖落日七号 52 格高 L3 深渊峡谷与 L4 地幔穹窿
			int floorEndY = Math.max(0, ey - 64);
			Block floorEndBlock = null;
			for(int yy = ey - 1; yy >= Math.max(0, ey - 64); yy--) {
				Block fb = getBlockSafeCached(world, ex, yy, ez, chunkRef, chunkPos, pathUnloaded);
				if(fb != null && !fb.isAir(world, ex, yy, ez)) {
					floorEndBlock = fb;
					floorEndY = yy;
					break;
				}
			}

			Chunk endChunk = getLoadedChunkCached(world, ex, ez, chunkRef, chunkPos);
			if(endChunk == null) pathUnloaded[0] = true;
			if(pathUnloaded[0]) {
				return new SealResult(false, SealResult.FAIL_UNLOADED, CleanCellVolume.EMPTY,
						ex, ey, ez, null);
			}

			int ceilEndY = 254;
			Block ceilEndBlock = null;
			int topCheck = Math.min(254, endChunk.getTopFilledSegment() + 15);
			for(int yy = ey + 1; yy <= topCheck; yy++) {
				Block cb = endChunk.getBlock(ex & 15, yy, ez & 15);
				if(cb != null && isBlockAirtight(world, endChunk, ex, yy, ez, cb)) {
					ceilEndBlock = cb;
					ceilEndY = yy;
					break;
				}
			}

			if(ceilEndBlock == null) {
				// 逃逸末端头顶实际无任何遮挡（直通天空）
				anySeesSky = true;
				if(firstSkyIdx < 0) firstSkyIdx = len - 1;
			} else {
				boolean endFloorNat = isNaturalEuropaBlock(floorEndBlock);
				boolean endCeilNat = isNaturalEuropaBlock(ceilEndBlock);
				boolean noArtAtEnd = (artAdjArr[len - 1] == 0) && (len < 2 || artAdjArr[len - 2] == 0);
				int preferredPortalIdx = (chosenEntryPortalIdx >= 1) ? chosenEntryPortalIdx : bestTruePortalIdx;

				// 仅当逃逸末端真实进入无人工围护的天然开放洞穴（顶底皆天然且末端无人工建筑）时，才按洞穴漏气/室外裁定；
				// 绝不把仅顶板或局部地面为天然岩石的地下人工基地误判成「气密泄漏」！
				if(endFloorNat && endCeilNat && noArtAtEnd) {
					boolean hasGenuinePortal = (preferredPortalIdx >= 1)
							|| (lastBuiltTransitionIdx >= 1)
							|| (lastStrongTransitionIdx >= 1);
					boolean hasBuiltEnclosure = sawArtificialWallOrCeil
							|| (lastBuiltFrameIdx >= 0)
							|| (lastBuiltWeakIdx >= 1 && lastBuiltWeakIdx <= len - 3);
					if(hasGenuinePortal || hasBuiltEnclosure) {
						// 优先锁死离房间最近的真实对向夹逼洞口，彻底杜绝标到 48 格外的尽头或室内机器旁 L 角
						if(chosenEntryPortalIdx >= 1) caveBreachIdx = chosenEntryPortalIdx;
						else if(bestTruePortalIdx >= 1) caveBreachIdx = bestTruePortalIdx;
						else if(lastBuiltTransitionIdx >= 0) caveBreachIdx = lastBuiltTransitionIdx;
						else if(lastBuiltFrameIdx >= 0) caveBreachIdx = lastBuiltFrameIdx;
						else if(lastStrongTransitionIdx >= 0) caveBreachIdx = lastStrongTransitionIdx;
						else if(lastBuiltWeakIdx >= 0 && lastBuiltWeakIdx <= len - 3) caveBreachIdx = lastBuiltWeakIdx;
						else if(lastBuiltAdjIdx >= 0 && lastBuiltAdjIdx <= len - 3) caveBreachIdx = lastBuiltAdjIdx;
						else if(lastStrongIdx >= 0) caveBreachIdx = lastStrongIdx;
						else caveBreachIdx = Math.min(len - 1, 1);
					} else {
						// 纯天然大型开放洞穴（无人工围护墙、无穿墙窄洞口）：干净返回室外开放空间，不画假红框
						return new SealResult(false, SealResult.FAIL_OUTDOOR, CleanCellVolume.EMPTY,
								ex, ey, ez, null, 0);
					}
				}

				if(caveBreachIdx < 0) {
					// 真正超限的多连舱人工建筑：仅当路径经过真实对向夹逼的咽喉门洞/通道口时标红该咽喉口；
					// 若为单体超大开放厂房（无分舱咽喉口），传空 leakBlocks 不在半空乱画假红框！
					if(preferredPortalIdx >= 1) {
						int pbx = px[preferredPortalIdx];
						int pby = py[preferredPortalIdx];
						int pbz = pz[preferredPortalIdx];
						return expandBreachInPlane(world, pbx, pby, pbz,
								pbx - px[preferredPortalIdx - 1],
								pby - py[preferredPortalIdx - 1],
								pbz - pz[preferredPortalIdx - 1],
								chunkRef, chunkPos, SealResult.FAIL_OVERSIZED);
					}
					return new SealResult(false, SealResult.FAIL_OVERSIZED, CleanCellVolume.EMPTY,
							ex, ey, ez, null, 0);
				}
			}
		}

		int breachIdx;
		boolean expandInPlane = true;
		if(caveBreachIdx >= 0) {
			breachIdx = caveBreachIdx;
			expandInPlane = breachIdx > 0;
		} else if(lastStrongIdx >= 0) {
			breachIdx = lastStrongIdx;
		} else if(firstSkyIdx >= 0) {
			breachIdx = firstSkyIdx;
		} else if(lastWeakIdx >= 0) {
			breachIdx = lastWeakIdx;
		} else if(!hasClearOpenSkyCached(world, px[len - 1], py[len - 1], pz[len - 1], chunkRef, chunkPos, pathUnloaded)) {
			int ex = px[len - 1], ey = py[len - 1], ez = pz[len - 1];
			if(pathUnloaded[0]) {
				return new SealResult(false, SealResult.FAIL_UNLOADED, CleanCellVolume.EMPTY,
						ex, ey, ez, null);
			}
			return new SealResult(false, SealResult.FAIL_OVERSIZED, CleanCellVolume.EMPTY,
					ex, ey, ez, null, 0);
		} else {
			breachIdx = 0;
			expandInPlane = false;
		}

		int bx = px[breachIdx];
		int by = py[breachIdx];
		int bz = pz[breachIdx];
		if(!expandInPlane || breachIdx <= 0) {
			return new SealResult(false, SealResult.FAIL_LEAK, CleanCellVolume.EMPTY, bx, by, bz, new int[] { bx, by, bz });
		}

		int sdx = bx - px[breachIdx - 1];
		int sdy = by - py[breachIdx - 1];
		int sdz = bz - pz[breachIdx - 1];
		return expandBreachInPlane(world, bx, by, bz, sdx, sdy, sdz, chunkRef, chunkPos);
	}

	/**
	 * 在破口所处平面内扩展相连漏气方块（如 1×2 气密门、2×2 电动门、2×3 破窗、屋顶缺口等），最多高亮 24 格：
	 * 严格要求扩展格同时满足：(1) 自身开放；(2) 穿越方向 {@code ±step} 两侧均为开放空间（真穿墙/穿顶）；
	 * (3) 仅在缺口所在平面 4 邻格内至少紧贴 1 个气密框体（彻底杜绝沿实心屋顶或外墙拉出一条假红带）。
	 */
	private static SealResult expandBreachInPlane(World world,
			int bx, int by, int bz, int sdx, int sdy, int sdz,
			Chunk[] chunkRef, int[] chunkPos) {
		return expandBreachInPlane(world, bx, by, bz, sdx, sdy, sdz, chunkRef, chunkPos, SealResult.FAIL_LEAK);
	}

	private static SealResult expandBreachInPlane(World world,
			int bx, int by, int bz, int sdx, int sdy, int sdz,
			Chunk[] chunkRef, int[] chunkPos, int failReason) {
		int[][] planeDirs = new int[4][3];
		int pdCount = 0;
		for(int d = 0; d < 6; d++) {
			if(DIRS[d][0] * sdx + DIRS[d][1] * sdy + DIRS[d][2] * sdz == 0) {
				planeDirs[pdCount++] = DIRS[d];
			}
		}

		final int MAX_BREACH_BLOCKS = 24;
		int[] cxArr = new int[MAX_BREACH_BLOCKS];
		int[] cyArr = new int[MAX_BREACH_BLOCKS];
		int[] czArr = new int[MAX_BREACH_BLOCKS];
		Set<Long> seen = new HashSet<Long>(32);
		cxArr[0] = bx; cyArr[0] = by; czArr[0] = bz;
		seen.add(Long.valueOf(packPos(bx, by, bz)));
		int cHead = 0, cTail = 1;

		while(cHead < cTail && cTail < MAX_BREACH_BLOCKS) {
			int ux = cxArr[cHead], uy = cyArr[cHead], uz = czArr[cHead];
			cHead++;
			for(int p = 0; p < pdCount && cTail < MAX_BREACH_BLOCKS; p++) {
				int vx = ux + planeDirs[p][0];
				int vy = uy + planeDirs[p][1];
				int vz = uz + planeDirs[p][2];
				if(vy <= 1 || vy >= 253) continue;
				if(Math.abs(vx - bx) + Math.abs(vy - by) + Math.abs(vz - bz) > 4) continue;
				long pk = packPos(vx, vy, vz);
				if(seen.contains(Long.valueOf(pk))) continue;
				if(checkCellCached(world, vx, vy, vz, chunkRef, chunkPos) != CELL_OPEN) continue;
				// 要求穿越方向两侧均非实心墙体，确保该格确实是穿透墙面/屋顶的洞口而非贴在墙外的空气
				if(checkCellCached(world, vx - sdx, vy - sdy, vz - sdz, chunkRef, chunkPos) != CELL_OPEN) continue;
				if(checkCellCached(world, vx + sdx, vy + sdy, vz + sdz, chunkRef, chunkPos) != CELL_OPEN) continue;
				// 仅统计「真实位于缺口平面内的框体方块」（其穿越轴 ±step 至少一侧开放），
				// 彻底杜绝屋顶检测沿室外垂直玻璃墙拉出一排浮空假红框
				int trueFrameAdj = 0;
				for(int q = 0; q < pdCount; q++) {
					int fx = vx + planeDirs[q][0], fy = vy + planeDirs[q][1], fz = vz + planeDirs[q][2];
					if(checkCellCached(world, fx, fy, fz, chunkRef, chunkPos) == CELL_BARRIER) {
						if(checkCellCached(world, fx - sdx, fy - sdy, fz - sdz, chunkRef, chunkPos) == CELL_OPEN
								|| checkCellCached(world, fx + sdx, fy + sdy, fz + sdz, chunkRef, chunkPos) == CELL_OPEN) {
							trueFrameAdj++;
						}
					}
				}
				if(trueFrameAdj < 1) continue;
				seen.add(Long.valueOf(pk));
				cxArr[cTail] = vx;
				cyArr[cTail] = vy;
				czArr[cTail] = vz;
				cTail++;
			}
		}

		int[] flat = new int[cTail * 3];
		for(int i = 0; i < cTail; i++) {
			flat[i * 3]     = cxArr[i];
			flat[i * 3 + 1] = cyArr[i];
			flat[i * 3 + 2] = czArr[i];
		}
		return new SealResult(false, failReason, CleanCellVolume.EMPTY, bx, by, bz, flat);
	}
}
