package com.makentmgreatagain.europa;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Set;

import com.hbm.blocks.BlockDummyable;
import com.hbm.blocks.generic.BlockDoorGeneric;
import com.hbm.blocks.generic.BlockGrate;
import com.hbm.blocks.generic.BlockNTMGlassCT;
import com.hbm.tileentity.TileEntityDoorGeneric;
import com.makentmgreatagain.blocks.BlockErbiumGlass;

import net.minecraft.block.Block;
import net.minecraft.block.BlockDoor;
import net.minecraft.block.BlockFence;
import net.minecraft.block.BlockGlass;
import net.minecraft.block.BlockStainedGlass;
import net.minecraft.block.BlockTrapDoor;
import net.minecraft.block.material.Material;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.world.World;
import net.minecraft.world.WorldSavedData;
import net.minecraft.world.WorldServer;
import net.minecraft.world.chunk.Chunk;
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
 *   <li>单台洗涤机最大支持 <b>48×48×48</b>（{@link #MAX_SEALED_VOLUME} 格）密闭空间，超出跨度或触及世界顶底即判为气密泄漏。</li>
 * </ul>
 */
public final class EuropaCleanRoomManager {

	/** 单台正压空气洗涤机可覆盖的最大三维跨度（48×48×48 格）。 */
	public static final int MAX_SPAN = 48;
	/** 单台正压空气洗涤机可稳定维持的最大密闭洁净体积（48×48×48 = 110,592 格）。 */
	public static final int MAX_SEALED_VOLUME = MAX_SPAN * MAX_SPAN * MAX_SPAN;

	private static final int GRID_HALF = MAX_SPAN - 1;       // 47
	private static final int GRID_DIM  = MAX_SPAN * 2 - 1;   // 95
	private static final int GRID_SIZE = GRID_DIM * GRID_DIM * GRID_DIM;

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

	/** 复用无装箱 BFS 缓冲区（按线程隔离，仅清理本次触碰的位图槽，避免 48³ 扫描产生 GC 抖动）。 */
	private static final class BfsScratch {
		final long[] visitedBits = new long[(GRID_SIZE + 63) >>> 6];
		final int[] queue = new int[MAX_SEALED_VOLUME + 64];
	}

	private static final ThreadLocal<BfsScratch> SCRATCH = new ThreadLocal<BfsScratch>() {
		@Override
		protected BfsScratch initialValue() {
			return new BfsScratch();
		}
	};

	/** 单个洁净室的动态雾霾记录（cells = 室内气密格集合，hazeLevel: 0.0 洁净 ~ 1.0 充满雾霾）。 */
	private static final class CleanZone {
		final CleanCellVolume cells;
		float hazeLevel;

		CleanZone(CleanCellVolume cells, float hazeLevel) {
			this.cells = cells;
			this.hazeLevel = hazeLevel;
		}
	}

	/** 无洗涤机但仍保持严密气密的残留洁净室（拆掉洗涤机或重进存档后继续保压，仅在漏气时才缓慢渗入 Eeloo大气）。 */
	private static final class ResidualZone {
		final long key;
		final int seedX, seedY, seedZ;
		CleanCellVolume cells;
		float hazeLevel;
		boolean sealed;
		boolean needsInitialScan;

		ResidualZone(long key, int seedX, int seedY, int seedZ, CleanCellVolume cells, float hazeLevel, boolean needsInitialScan) {
			this.key = key;
			this.seedX = seedX;
			this.seedY = seedY;
			this.seedZ = seedZ;
			this.cells = cells != null ? cells : CleanCellVolume.EMPTY;
			this.hazeLevel = hazeLevel;
			this.sealed = true;
			this.needsInitialScan = needsInitialScan;
		}
	}

	/** 持久化残留气密洁净室列表，避免退出重进存档后已拆洗涤机的密闭舱室重置为 Eeloo大气。 */
	public static final class ResidualZonesSavedData extends WorldSavedData {
		private static final String DATA_NAME = "mnga_europa_sealed_rooms";
		final List<int[]> entries = new ArrayList<int[]>(); // [x, y, z, hazeMilli]

		public ResidualZonesSavedData(String name) {
			super(name);
		}

		@Override
		public void readFromNBT(NBTTagCompound nbt) {
			entries.clear();
			NBTTagList list = nbt.getTagList("rooms", Constants.NBT.TAG_COMPOUND);
			for(int i = 0; i < list.tagCount(); i++) {
				NBTTagCompound tag = list.getCompoundTagAt(i);
				entries.add(new int[] {
						tag.getInteger("x"),
						tag.getInteger("y"),
						tag.getInteger("z"),
						tag.getInteger("haze")
				});
			}
		}

		@Override
		public void writeToNBT(NBTTagCompound nbt) {
			NBTTagList list = new NBTTagList();
			for(int[] e : entries) {
				NBTTagCompound tag = new NBTTagCompound();
				tag.setInteger("x", e[0]);
				tag.setInteger("y", e[1]);
				tag.setInteger("z", e[2]);
				tag.setInteger("haze", e[3]);
				list.appendTag(tag);
			}
			nbt.setTag("rooms", list);
		}
	}

	/** dimId -> (packedScrubberCorePos -> CleanZone) */
	private static final Map<Integer, Map<Long, CleanZone>> CLEAN_ZONES = new HashMap<Integer, Map<Long, CleanZone>>();
	/** dimId -> (packedSeedPos -> ResidualZone) */
	private static final Map<Integer, Map<Long, ResidualZone>> RESIDUAL_ZONES = new HashMap<Integer, Map<Long, ResidualZone>>();

	private EuropaCleanRoomManager() {}

	public static final class SealResult {
		public final boolean sealed;
		public final CleanCellVolume cells;
		public final int leakX;
		public final int leakY;
		public final int leakZ;

		public SealResult(boolean sealed, CleanCellVolume cells, int leakX, int leakY, int leakZ) {
			this.sealed = sealed;
			this.cells = cells != null ? cells : CleanCellVolume.EMPTY;
			this.leakX = leakX;
			this.leakY = leakY;
			this.leakZ = leakZ;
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

	/** 注册或刷新某台正压空气洗涤机所维持的密封空腔及其当前雾霾浓度 (0.0=洁净, 1.0=充满雾霾)。 */
	public static void registerCleanRoom(World world, int coreX, int coreY, int coreZ, CleanCellVolume cells, float hazeLevel) {
		if(world == null || world.isRemote || world.provider == null) return;
		int dim = world.provider.dimensionId;
		long key = packPos(coreX, coreY, coreZ);
		float clamped = hazeLevel < 0.0F ? 0.0F : (hazeLevel > 1.0F ? 1.0F : hazeLevel);
		synchronized(CLEAN_ZONES) {
			Map<Long, CleanZone> dimMap = CLEAN_ZONES.get(dim);
			if(cells == null || cells.isEmpty()) {
				if(dimMap != null) dimMap.remove(key);
				return;
			}
			if(dimMap == null) {
				dimMap = new HashMap<Long, CleanZone>();
				CLEAN_ZONES.put(dim, dimMap);
			}
			dimMap.put(key, new CleanZone(cells, clamped));
		}
	}

	/** 仅更新已注册房间的雾霾浓度，避免每 tick 重建 CleanZone 对象。 */
	public static void updateRoomHaze(World world, int coreX, int coreY, int coreZ, CleanCellVolume fallbackCells, float hazeLevel) {
		if(world == null || world.isRemote || world.provider == null) return;
		int dim = world.provider.dimensionId;
		long key = packPos(coreX, coreY, coreZ);
		float clamped = hazeLevel < 0.0F ? 0.0F : (hazeLevel > 1.0F ? 1.0F : hazeLevel);
		synchronized(CLEAN_ZONES) {
			Map<Long, CleanZone> dimMap = CLEAN_ZONES.get(dim);
			CleanZone zone = dimMap != null ? dimMap.get(key) : null;
			if(zone != null) {
				zone.hazeLevel = clamped;
			} else if(fallbackCells != null && !fallbackCells.isEmpty()) {
				if(dimMap == null) {
					dimMap = new HashMap<Long, CleanZone>();
					CLEAN_ZONES.put(dim, dimMap);
				}
				dimMap.put(key, new CleanZone(fallbackCells, clamped));
			}
		}
	}

	/** 注销某台洗涤机（拆毁、卸载或室内已被室外雾霾完全充满时调用）。 */
	public static void unregisterCleanRoom(World world, int coreX, int coreY, int coreZ) {
		registerCleanRoom(world, coreX, coreY, coreZ, null, 1.0F);
	}

	/** 世界卸载时清理缓存，避免跨存档残留。 */
	public static void clearDimension(World world) {
		if(world == null || world.provider == null) return;
		int dim = world.provider.dimensionId;
		synchronized(CLEAN_ZONES) {
			CLEAN_ZONES.remove(dim);
			RESIDUAL_ZONES.remove(dim);
		}
		EuropaSpaceCompat.clearResidualAtmospheres(dim);
	}

	/** 将已净化的严密室内空间转交为无洗涤机残留洁净室，拆掉洗涤机后只要房间仍密封就不会变成 Eeloo大气。 */
	public static void preserveSealedZone(World world, int seedX, int seedY, int seedZ, CleanCellVolume cells, float hazeLevel) {
		if(world == null || world.isRemote || world.provider == null) return;
		if(cells == null || cells.isEmpty() || hazeLevel >= 0.95F) return;
		int dim = world.provider.dimensionId;
		long key = packPos(seedX, seedY, seedZ);
		float clamped = hazeLevel < 0.0F ? 0.0F : (hazeLevel > 1.0F ? 1.0F : hazeLevel);

		synchronized(CLEAN_ZONES) {
			Map<Long, ResidualZone> dimMap = RESIDUAL_ZONES.get(dim);
			if(dimMap == null) {
				dimMap = new HashMap<Long, ResidualZone>();
				RESIDUAL_ZONES.put(dim, dimMap);
			}
			dimMap.put(key, new ResidualZone(key, seedX, seedY, seedZ, cells, clamped, false));
		}
		if(clamped < 0.35F) {
			EuropaSpaceCompat.registerResidualAtmosphere(world, key, seedX, seedY, seedZ);
		}
		saveResidualZones(world);
	}

	/**
	 * 当玩家关闭室内隔断门/气闸内门导致原本连通的洁净空间被切分缩小（{@code oldCells -> newCells}）时，
	 * 检查脱离出来的子空间（例如双门均已关闭的气闸过渡舱）是否依然严格密封：
	 * 若依然密封，则立即将其无缝转交为残留气密室并继承当前洁净度，彻底修复关上气闸内门后密闭气闸凭空刷出室外毒雾的问题。
	 */
	public static void preservePartitionedSubRooms(World world, CleanCellVolume oldCells, CleanCellVolume newCells, float hazeLevel) {
		if(world == null || world.isRemote || world.provider == null) return;
		if(oldCells == null || oldCells.isEmpty() || newCells == null || hazeLevel >= 0.95F) return;
		if(newCells.size() >= oldCells.size()) return;

		List<CleanCellVolume> handled = null;
		int maxSubRooms = 4; // 防止极端情况下反复泛洪拖慢单 tick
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
					// 若已被其他洗涤机或已有残留气密室覆盖，则无需重复登记
					if(getAtmosphereHaze(world, sx, sy, sz) <= hazeLevel + 0.05F) continue;

					SealResult sub = evaluateSealedVolumeFromPoint(world, sx, sy, sz);
					if(sub.sealed && sub.cells != null && !sub.cells.isEmpty()) {
						preserveSealedZone(world, sx, sy, sz, sub.cells, hazeLevel);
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

	/** 当新放置/运行中的洗涤机接管已有残留洁净室时，合并其当前雾霾值并移除重复残留记录。 */
	public static float absorbResidualZonesInCells(World world, CleanCellVolume scrubberCells) {
		if(world == null || world.isRemote || world.provider == null || scrubberCells == null || scrubberCells.isEmpty()) {
			return 1.0F;
		}
		int dim = world.provider.dimensionId;
		float bestHaze = 1.0F;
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
						if(rz.hazeLevel < bestHaze) bestHaze = rz.hazeLevel;
						if(removedKeys == null) removedKeys = new ArrayList<Long>(2);
						removedKeys.add(entry.getKey());
						it.remove();
					}
				}
			}
		}
		if(removedKeys != null) {
			for(Long k : removedKeys) {
				EuropaSpaceCompat.unregisterResidualAtmosphere(world, k.longValue());
			}
			saveResidualZones(world);
		}
		return bestHaze;
	}

	/** 世界加载时恢复已保存的无洗涤机密闭洁净室。 */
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
			for(int[] e : data.entries) {
				long key = packPos(e[0], e[1], e[2]);
				float haze = Math.max(0.0F, Math.min(1.0F, e[3] / 1000.0F));
				if(!dimMap.containsKey(key)) {
					dimMap.put(key, new ResidualZone(key, e[0], e[1], e[2], CleanCellVolume.EMPTY, haze, true));
				}
			}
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
		synchronized(CLEAN_ZONES) {
			Map<Long, ResidualZone> dimMap = RESIDUAL_ZONES.get(dim);
			if(dimMap != null) {
				for(ResidualZone rz : dimMap.values()) {
					if(rz.hazeLevel < 0.99F) {
						data.entries.add(new int[] { rz.seedX, rz.seedY, rz.seedZ, Math.round(rz.hazeLevel * 1000.0F) });
					}
				}
			}
		}
		data.markDirty();
	}

	/**
	 * 每 10 tick (0.5 秒) 复检无洗涤机的残留洁净室，与洗涤机同频响应气闸开关门：
	 * <ul>
	 *   <li>房间仍然严格气密：保持当前洁净度不变（不变成 Eeloo大气），维持航天版可呼吸大气场；</li>
	 *   <li>门被打开或墙/玻璃破损漏气：撤销航天版可呼吸场，室外 Eeloo大气以 0.04/0.5s (0.08/s) 缓慢渗入直至充满；关门后立刻停止渗入。</li>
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

		for(int i = 0; i < snapshot.size(); i++) {
			ResidualZone rz = snapshot.get(i);
			if(!world.blockExists(rz.seedX, rz.seedY, rz.seedZ)) continue;

			rz.needsInitialScan = false;
			CleanCellVolume prevCells = rz.cells;
			SealResult res = evaluateSealedVolumeFromPoint(world, rz.seedX, rz.seedY, rz.seedZ);
			rz.sealed = res.sealed;
			if(res.sealed) {
				rz.cells = res.cells;
				if(prevCells != null && res.cells.size() < prevCells.size()) {
					preservePartitionedSubRooms(world, prevCells, res.cells, rz.hazeLevel);
				}
			}

			if(rz.sealed) {
				if(rz.hazeLevel < 0.35F) {
					EuropaSpaceCompat.registerResidualAtmosphere(world, rz.key, rz.seedX, rz.seedY, rz.seedZ);
				}
			} else {
				EuropaSpaceCompat.unregisterResidualAtmosphere(world, rz.key);
				rz.hazeLevel = Math.min(1.0F, rz.hazeLevel + 0.04F);
				dirty = true;
				if(rz.hazeLevel >= 0.99F) {
					synchronized(CLEAN_ZONES) {
						Map<Long, ResidualZone> dimMap = RESIDUAL_ZONES.get(dim);
						if(dimMap != null) dimMap.remove(rz.key);
					}
				}
			}
		}

		if(dirty) {
			saveResidualZones(world);
		}
	}

	/** 从室内单个透气坐标发起 6 向严格气密泛洪（最大 48×48×48），用于无洗涤机密闭室的气密复检。 */
	public static SealResult evaluateSealedVolumeFromPoint(World world, int seedX, int seedY, int seedZ) {
		if(world == null || world.isRemote) {
			return new SealResult(false, CleanCellVolume.EMPTY, seedX, seedY, seedZ);
		}
		int sx = seedX, sy = seedY, sz = seedZ;
		if(sy <= 1 || sy >= 253 || isAirtightBarrier(world, sx, sy, sz)) {
			boolean found = false;
			for(int[] d : DIRS) {
				int nx = seedX + d[0], ny = seedY + d[1], nz = seedZ + d[2];
				if(ny > 1 && ny < 253 && !isAirtightBarrier(world, nx, ny, nz)) {
					sx = nx; sy = ny; sz = nz;
					found = true;
					break;
				}
			}
			if(!found) {
				return new SealResult(false, CleanCellVolume.EMPTY, seedX, seedY, seedZ);
			}
		}
		return runFastBfs(world, sx, sy, sz, new int[][] { { sx, sy, sz } }, null, 0);
	}

	/**
	 * O(1) 查询给定坐标当前的大气雾霾浓度：
	 * <ul>
	 *   <li>{@code 0.0F}：完全净化后的正压洁净室；</li>
	 *   <li>{@code 0.0F ~ 1.0F}：正在缓慢被室外雾霾填充，或正被洗涤机缓慢净化中的过渡空间；</li>
	 *   <li>{@code 1.0F}：室外或未封闭已完全充满雾霾的区域。</li>
	 * </ul>
	 */
	public static float getAtmosphereHaze(World world, int x, int y, int z) {
		if(world == null || world.provider == null) return 1.0F;
		int dim = world.provider.dimensionId;
		float minHaze = 1.0F;
		synchronized(CLEAN_ZONES) {
			Map<Long, CleanZone> dimMap = CLEAN_ZONES.get(dim);
			if(dimMap != null && !dimMap.isEmpty()) {
				for(CleanZone zone : dimMap.values()) {
					if(zone.cells.contains(x, y, z) || zone.cells.contains(x, y + 1, z)) {
						if(zone.hazeLevel < minHaze) {
							minHaze = zone.hazeLevel;
						}
					}
				}
			}
			Map<Long, ResidualZone> resMap = RESIDUAL_ZONES.get(dim);
			if(resMap != null && !resMap.isEmpty()) {
				for(ResidualZone rz : resMap.values()) {
					if(rz.cells.contains(x, y, z) || rz.cells.contains(x, y + 1, z)) {
						if(rz.hazeLevel < minHaze) {
							minHaze = rz.hazeLevel;
						}
					}
				}
			}
		}
		return minHaze;
	}

	/** O(1) 判定给定坐标当前是否处于安全可呼吸的正压洁净空气中（雾霾浓度低于 35% 即安全）。 */
	public static boolean isInCleanRoom(World world, int x, int y, int z) {
		return getAtmosphereHaze(world, x, y, z) < 0.35F;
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
				TileEntity te = world.getTileEntity(core[0], core[1], core[2]);
				if(te instanceof TileEntityDoorGeneric) {
					byte st = ((TileEntityDoorGeneric) te).state;
					return st == TileEntityDoorGeneric.STATE_CLOSED || st == TileEntityDoorGeneric.STATE_CLOSING;
				}
			}
			return false;
		}

		// 2) 原版门与活板门：关闭时视为阻断，开启时漏气
		if(b instanceof BlockDoor) {
			return !((BlockDoor) b).func_150015_f(world, x, y, z);
		}
		if(b instanceof BlockTrapDoor) {
			return !BlockTrapDoor.func_150118_d(world.getBlockMetadata(x, y, z));
		}

		// 3) 各类密封透明玻璃（本附属铒玻璃、HBM 硼/铅玻璃、原版玻璃与染色玻璃）均严格气密
		if(b instanceof BlockErbiumGlass || b instanceof BlockNTMGlassCT
				|| b instanceof BlockGlass || b instanceof BlockStainedGlass) {
			return true;
		}

		// 4) 洗涤机自身占位外壳不透漏
		if(b instanceof BlockPositiveAirScrubber) {
			return true;
		}

		// 5) 其他非完整多方块/钢格栅/栅栏/液体/树叶一律视为透气空间
		if(b instanceof BlockDummyable || b instanceof BlockGrate || b instanceof BlockFence) {
			return false;
		}

		Material mat = b.getMaterial();
		if(mat == null || mat.isLiquid() || !mat.isSolid() || mat == Material.leaves) {
			return false;
		}

		// 6) 普通完整立方体实心方块（混凝土、砖、钢块、木板、泥土、石头、箱子等）严格气密
		return b.isOpaqueCube() && b.renderAsNormalBlock();
	}

	/**
	 * 从正压空气洗涤机 2×3×2 机体的出风口周围发起 6 向严格气密泛洪搜索（最大 48×48×48 格）。
	 */
	public static SealResult evaluateSealedVolume(World world, int coreX, int coreY, int coreZ, ForgeDirection dir) {
		if(world == null || world.isRemote) {
			return new SealResult(false, CleanCellVolume.EMPTY, coreX, coreY, coreZ);
		}

		// 计算 2×3×2 机体底部 4 格覆盖范围，在顶面(coreY + 3)及四周寻找出风种子点
		ForgeDirection rot = dir.getRotation(ForgeDirection.UP);
		int[][] footprint = new int[][] {
			{ coreX, coreZ },
			{ coreX - dir.offsetX, coreZ - dir.offsetZ },
			{ coreX + rot.offsetX, coreZ + rot.offsetZ },
			{ coreX - dir.offsetX + rot.offsetX, coreZ - dir.offsetZ + rot.offsetZ }
		};

		List<int[]> seeds = new ArrayList<int[]>(8);
		for(int[] fp : footprint) {
			int sy = coreY + 3;
			if(sy > 1 && sy < 253 && !isAirtightBarrier(world, fp[0], sy, fp[1])) {
				seeds.add(new int[] { fp[0], sy, fp[1] });
			}
		}
		if(seeds.isEmpty()) {
			for(int[] fp : footprint) {
				for(int dy = 1; dy <= 2; dy++) {
					int sy = coreY + dy;
					if(sy <= 1 || sy >= 253) continue;
					for(int[] d : DIRS) {
						if(d[1] != 0) continue;
						int sx = fp[0] + d[0], sz = fp[1] + d[2];
						if(!isAirtightBarrier(world, sx, sy, sz)) {
							seeds.add(new int[] { sx, sy, sz });
						}
					}
				}
			}
		}
		if(seeds.isEmpty()) {
			return new SealResult(false, CleanCellVolume.EMPTY, coreX, coreY + 3, coreZ);
		}
		int[][] seedArr = seeds.toArray(new int[seeds.size()][]);
		return runFastBfs(world, coreX, coreY, coreZ, seedArr, footprint, coreY);
	}

	/** 区块缓存版气密屏障检测，大幅降低 48×48×48 大房间泛洪时的区块哈希查询开销。 */
	private static boolean isAirtightBarrierCached(World world, int x, int y, int z,
			Chunk[] chunkRef, int[] chunkPos) {
		if(y <= 0 || y >= 255) return false;
		int cx = x >> 4;
		int cz = z >> 4;
		Chunk ch = chunkRef[0];
		if(ch == null || chunkPos[0] != cx || chunkPos[1] != cz) {
			if(world instanceof WorldServer) {
				if(!((WorldServer) world).theChunkProviderServer.chunkExists(cx, cz)) {
					return true;
				}
			}
			ch = world.getChunkFromChunkCoords(cx, cz);
			chunkRef[0] = ch;
			chunkPos[0] = cx;
			chunkPos[1] = cz;
		}
		Block b = ch.getBlock(x & 15, y, z & 15);
		if(b == null || b.isAir(world, x, y, z)) return false;

		if(b instanceof BlockDoorGeneric) {
			BlockDoorGeneric doorBlock = (BlockDoorGeneric) b;
			int[] core = doorBlock.findCore(world, x, y, z);
			if(core != null) {
				TileEntity te = world.getTileEntity(core[0], core[1], core[2]);
				if(te instanceof TileEntityDoorGeneric) {
					byte st = ((TileEntityDoorGeneric) te).state;
					return st == TileEntityDoorGeneric.STATE_CLOSED || st == TileEntityDoorGeneric.STATE_CLOSING;
				}
			}
			return false;
		}
		if(b instanceof BlockDoor) {
			return !((BlockDoor) b).func_150015_f(world, x, y, z);
		}
		if(b instanceof BlockTrapDoor) {
			return !BlockTrapDoor.func_150118_d(ch.getBlockMetadata(x & 15, y, z & 15));
		}
		if(b instanceof BlockErbiumGlass || b instanceof BlockNTMGlassCT
				|| b instanceof BlockGlass || b instanceof BlockStainedGlass) {
			return true;
		}
		if(b instanceof BlockPositiveAirScrubber) {
			return true;
		}
		if(b instanceof BlockDummyable || b instanceof BlockGrate || b instanceof BlockFence) {
			return false;
		}
		Material mat = b.getMaterial();
		if(mat == null || mat.isLiquid() || !mat.isSolid() || mat == Material.leaves) {
			return false;
		}
		return b.isOpaqueCube() && b.renderAsNormalBlock();
	}

	/** 零装箱、位图驱动的高速 6 向泛洪：严格限制房间三维跨度 <= 48×48×48 且总格数 <= 110,592。 */
	private static SealResult runFastBfs(World world, int anchorX, int anchorY, int anchorZ,
			int[][] seeds, int[][] scrubberFootprint, int scrubberBaseY) {
		BfsScratch sc = SCRATCH.get();
		long[] vis = sc.visitedBits;
		int[] queue = sc.queue;

		int originX = seeds[0][0];
		int originY = seeds[0][1];
		int originZ = seeds[0][2];

		int minX = originX, maxX = originX;
		int minY = originY, maxY = originY;
		int minZ = originZ, maxZ = originZ;

		int head = 0;
		int tail = 0;
		Chunk[] chunkRef = new Chunk[1];
		int[] chunkPos = new int[] { Integer.MIN_VALUE, Integer.MIN_VALUE };

		try {
			for(int i = 0; i < seeds.length; i++) {
				int sx = seeds[i][0], sy = seeds[i][1], sz = seeds[i][2];
				int rdx = sx - originX + GRID_HALF;
				int rdy = sy - originY + GRID_HALF;
				int rdz = sz - originZ + GRID_HALF;
				if(rdx < 0 || rdx >= GRID_DIM || rdy < 0 || rdy >= GRID_DIM || rdz < 0 || rdz >= GRID_DIM) continue;
				int bitIdx = (rdy * GRID_DIM + rdz) * GRID_DIM + rdx;
				long mask = 1L << (bitIdx & 63);
				if((vis[bitIdx >>> 6] & mask) != 0L) continue;
				vis[bitIdx >>> 6] |= mask;
				queue[tail++] = (rdx) | (rdy << 7) | (rdz << 14);
				if(sx < minX) minX = sx;
				if(sx > maxX) maxX = sx;
				if(sy < minY) minY = sy;
				if(sy > maxY) maxY = sy;
				if(sz < minZ) minZ = sz;
				if(sz > maxZ) maxZ = sz;
			}

			while(head < tail) {
				int packed = queue[head++];
				int cdx = packed & 0x7F;
				int cdy = (packed >>> 7) & 0x7F;
				int cdz = (packed >>> 14) & 0x7F;
				int cx = originX + cdx - GRID_HALF;
				int cy = originY + cdy - GRID_HALF;
				int cz = originZ + cdz - GRID_HALF;

				if(cy <= 1 || cy >= 253) {
					return new SealResult(false, CleanCellVolume.EMPTY, cx, cy, cz);
				}

				for(int d = 0; d < 6; d++) {
					int nx = cx + DIRS[d][0];
					int ny = cy + DIRS[d][1];
					int nz = cz + DIRS[d][2];
					int ndx = cdx + DIRS[d][0];
					int ndy = cdy + DIRS[d][1];
					int ndz = cdz + DIRS[d][2];

					// 跨度超出 48×48×48 → 视为未封闭/超限泄漏
					int nMinX = nx < minX ? nx : minX;
					int nMaxX = nx > maxX ? nx : maxX;
					int nMinY = ny < minY ? ny : minY;
					int nMaxY = ny > maxY ? ny : maxY;
					int nMinZ = nz < minZ ? nz : minZ;
					int nMaxZ = nz > maxZ ? nz : maxZ;
					if((nMaxX - nMinX + 1) > MAX_SPAN
							|| (nMaxY - nMinY + 1) > MAX_SPAN
							|| (nMaxZ - nMinZ + 1) > MAX_SPAN
							|| ndx < 0 || ndx >= GRID_DIM
							|| ndy < 0 || ndy >= GRID_DIM
							|| ndz < 0 || ndz >= GRID_DIM) {
						return new SealResult(false, CleanCellVolume.EMPTY, nx, ny, nz);
					}

					int bitIdx = (ndy * GRID_DIM + ndz) * GRID_DIM + ndx;
					long mask = 1L << (bitIdx & 63);
					if((vis[bitIdx >>> 6] & mask) != 0L) continue;
					if(isAirtightBarrierCached(world, nx, ny, nz, chunkRef, chunkPos)) continue;

					vis[bitIdx >>> 6] |= mask;
					if(tail >= MAX_SEALED_VOLUME) {
						return new SealResult(false, CleanCellVolume.EMPTY, nx, ny, nz);
					}
					queue[tail++] = (ndx) | (ndy << 7) | (ndz << 14);
					minX = nMinX; maxX = nMaxX;
					minY = nMinY; maxY = nMaxY;
					minZ = nMinZ; maxZ = nMaxZ;
				}
			}

			// 将洗涤机自身 2×3×2 格一并纳入紧凑位图，防止玩家紧贴机身边缘误判
			int boxMinX = minX, boxMaxX = maxX;
			int boxMinY = minY, boxMaxY = maxY;
			int boxMinZ = minZ, boxMaxZ = maxZ;
			if(scrubberFootprint != null) {
				for(int[] fp : scrubberFootprint) {
					if(fp[0] < boxMinX) boxMinX = fp[0];
					if(fp[0] > boxMaxX) boxMaxX = fp[0];
					if(fp[1] < boxMinZ) boxMinZ = fp[1];
					if(fp[1] > boxMaxZ) boxMaxZ = fp[1];
				}
				if(scrubberBaseY < boxMinY) boxMinY = scrubberBaseY;
				if(scrubberBaseY + 2 > boxMaxY) boxMaxY = scrubberBaseY + 2;
			}

			int sizeX = boxMaxX - boxMinX + 1;
			int sizeY = boxMaxY - boxMinY + 1;
			int sizeZ = boxMaxZ - boxMinZ + 1;
			long[] tightBits = new long[((sizeX * sizeY * sizeZ) + 63) >>> 6];
			int totalCount = 0;

			for(int i = 0; i < tail; i++) {
				int p = queue[i];
				int wx = originX + (p & 0x7F) - GRID_HALF;
				int wy = originY + ((p >>> 7) & 0x7F) - GRID_HALF;
				int wz = originZ + ((p >>> 14) & 0x7F) - GRID_HALF;
				int idx = ((wy - boxMinY) * sizeZ + (wz - boxMinZ)) * sizeX + (wx - boxMinX);
				long m = 1L << (idx & 63);
				if((tightBits[idx >>> 6] & m) == 0L) {
					tightBits[idx >>> 6] |= m;
					totalCount++;
				}
			}
			if(scrubberFootprint != null) {
				for(int[] fp : scrubberFootprint) {
					for(int dy = 0; dy <= 2; dy++) {
						int wx = fp[0], wy = scrubberBaseY + dy, wz = fp[1];
						int idx = ((wy - boxMinY) * sizeZ + (wz - boxMinZ)) * sizeX + (wx - boxMinX);
						long m = 1L << (idx & 63);
						if((tightBits[idx >>> 6] & m) == 0L) {
							tightBits[idx >>> 6] |= m;
							totalCount++;
						}
					}
				}
			}

			CleanCellVolume vol = new CleanCellVolume(boxMinX, boxMinY, boxMinZ, sizeX, sizeY, sizeZ, tightBits, totalCount);
			return new SealResult(true, vol, anchorX, anchorY, anchorZ);
		} finally {
			// 仅清零本次 BFS 触碰的位图槽，耗时与房间格数线性相关（毫秒级以下）
			for(int i = 0; i < tail; i++) {
				int p = queue[i];
				int rdx = p & 0x7F;
				int rdy = (p >>> 7) & 0x7F;
				int rdz = (p >>> 14) & 0x7F;
				int bitIdx = (rdy * GRID_DIM + rdz) * GRID_DIM + rdx;
				vis[bitIdx >>> 6] = 0L;
			}
		}
	}
}
