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
 *   <li>若泛洪超出最大容量 ({@link #MAX_SEALED_VOLUME} 格) 或触及世界顶底，立即判为气密泄漏并记录首个溢出坐标。</li>
 * </ul>
 */
public final class EuropaCleanRoomManager {

	/** 单台正压空气洗涤机可稳定维持的最大密闭洁净体积（格），覆盖整座孤台全部连通舱室。 */
	public static final int MAX_SEALED_VOLUME = 4096;

	private static final int[][] DIRS = new int[][] {
		{ 1, 0, 0 }, { -1, 0, 0 },
		{ 0, 1, 0 }, { 0, -1, 0 },
		{ 0, 0, 1 }, { 0, 0, -1 }
	};

	/** 单个洁净室的动态雾霾记录（cells = 室内气密格集合，hazeLevel: 0.0 洁净 ~ 1.0 充满雾霾）。 */
	private static final class CleanZone {
		final Set<Long> cells;
		float hazeLevel;

		CleanZone(Set<Long> cells, float hazeLevel) {
			this.cells = cells;
			this.hazeLevel = hazeLevel;
		}
	}

	/** 无洗涤机但仍保持严密气密的残留洁净室（拆掉洗涤机或重进存档后继续保压，仅在漏气时才缓慢渗入 Eeloo大气）。 */
	private static final class ResidualZone {
		final long key;
		final int seedX, seedY, seedZ;
		Set<Long> cells;
		float hazeLevel;
		boolean sealed;
		boolean needsInitialScan;

		ResidualZone(long key, int seedX, int seedY, int seedZ, Set<Long> cells, float hazeLevel, boolean needsInitialScan) {
			this.key = key;
			this.seedX = seedX;
			this.seedY = seedY;
			this.seedZ = seedZ;
			this.cells = cells != null ? cells : Collections.<Long>emptySet();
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
		public final Set<Long> cells;
		public final int leakX;
		public final int leakY;
		public final int leakZ;

		public SealResult(boolean sealed, Set<Long> cells, int leakX, int leakY, int leakZ) {
			this.sealed = sealed;
			this.cells = cells;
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
	public static void registerCleanRoom(World world, int coreX, int coreY, int coreZ, Set<Long> cells, float hazeLevel) {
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
	public static void updateRoomHaze(World world, int coreX, int coreY, int coreZ, Set<Long> fallbackCells, float hazeLevel) {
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
	public static void preserveSealedZone(World world, int seedX, int seedY, int seedZ, Set<Long> cells, float hazeLevel) {
		if(world == null || world.isRemote || world.provider == null) return;
		if(cells == null || cells.isEmpty() || hazeLevel >= 0.95F) return;
		int dim = world.provider.dimensionId;
		long key = packPos(seedX, seedY, seedZ);
		float clamped = hazeLevel < 0.0F ? 0.0F : (hazeLevel > 1.0F ? 1.0F : hazeLevel);
		Set<Long> copy = new HashSet<Long>(cells);
		copy.add(key);

		synchronized(CLEAN_ZONES) {
			Map<Long, ResidualZone> dimMap = RESIDUAL_ZONES.get(dim);
			if(dimMap == null) {
				dimMap = new HashMap<Long, ResidualZone>();
				RESIDUAL_ZONES.put(dim, dimMap);
			}
			dimMap.put(key, new ResidualZone(key, seedX, seedY, seedZ, copy, clamped, false));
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
	public static void preservePartitionedSubRooms(World world, Set<Long> oldCells, Set<Long> newCells, float hazeLevel) {
		if(world == null || world.isRemote || world.provider == null) return;
		if(oldCells == null || oldCells.isEmpty() || newCells == null || hazeLevel >= 0.95F) return;
		if(newCells.size() >= oldCells.size()) return;

		Set<Long> handled = null;
		int maxSubRooms = 4; // 防止极端情况下反复泛洪拖慢单 tick
		int preserved = 0;

		for(Long packedObj : oldCells) {
			if(preserved >= maxSubRooms) break;
			long packed = packedObj.longValue();
			if(newCells.contains(packed)) continue;
			if(handled != null && handled.contains(packed)) continue;

			int sx = unpackX(packed);
			int sy = unpackY(packed);
			int sz = unpackZ(packed);
			if(!world.blockExists(sx, sy, sz)) continue;
			if(isAirtightBarrier(world, sx, sy, sz)) continue;
			// 若已被其他洗涤机或已有残留气密室覆盖，则无需重复登记
			if(getAtmosphereHaze(world, sx, sy, sz) <= hazeLevel + 0.05F) continue;

			SealResult sub = evaluateSealedVolumeFromPoint(world, sx, sy, sz);
			if(sub.sealed && sub.cells != null && !sub.cells.isEmpty()) {
				preserveSealedZone(world, sx, sy, sz, sub.cells, hazeLevel);
				if(handled == null) handled = new HashSet<Long>(sub.cells.size());
				handled.addAll(sub.cells);
				preserved++;
			} else {
				// 该子空间已经对外开口漏气，记下首个点后避免在同批无谓重扫
				if(handled == null) handled = new HashSet<Long>(16);
				handled.add(packed);
				preserved++;
			}
		}
	}

	/** 当新放置/运行中的洗涤机接管已有残留洁净室时，合并其当前雾霾值并移除重复残留记录。 */
	public static float absorbResidualZonesInCells(World world, Set<Long> scrubberCells) {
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
					boolean overlap = scrubberCells.contains(rz.key);
					if(!overlap && rz.cells != null && !rz.cells.isEmpty()) {
						for(Long c : rz.cells) {
							if(scrubberCells.contains(c)) {
								overlap = true;
								break;
							}
						}
					}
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
					dimMap.put(key, new ResidualZone(key, e[0], e[1], e[2], Collections.<Long>emptySet(), haze, true));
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
	 * 每 20 tick 复检无洗涤机的残留洁净室：
	 * <ul>
	 *   <li>房间仍然严格气密：保持当前洁净度不变（不变成 Eeloo大气），维持航天版可呼吸大气场；</li>
	 *   <li>门被打开或墙/玻璃破损漏气：撤销航天版可呼吸场，室外 Eeloo大气以 0.004/t (0.08/s) 缓慢渗入直至充满。</li>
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
		boolean recheckNow = ((world.getTotalWorldTime() % 40L) == 0L);

		for(int i = 0; i < snapshot.size(); i++) {
			ResidualZone rz = snapshot.get(i);
			if(!world.blockExists(rz.seedX, rz.seedY, rz.seedZ)) continue;

			if(recheckNow || rz.needsInitialScan) {
				rz.needsInitialScan = false;
				Set<Long> prevCells = rz.cells;
				SealResult res = evaluateSealedVolumeFromPoint(world, rz.seedX, rz.seedY, rz.seedZ);
				rz.sealed = res.sealed;
				if(res.sealed) {
					rz.cells = res.cells;
					if(prevCells != null && res.cells.size() < prevCells.size()) {
						preservePartitionedSubRooms(world, prevCells, res.cells, rz.hazeLevel);
					}
				}
			}

			if(rz.sealed) {
				if(rz.hazeLevel < 0.35F) {
					EuropaSpaceCompat.registerResidualAtmosphere(world, rz.key, rz.seedX, rz.seedY, rz.seedZ);
				}
			} else {
				EuropaSpaceCompat.unregisterResidualAtmosphere(world, rz.key);
				rz.hazeLevel = Math.min(1.0F, rz.hazeLevel + 0.08F);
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

	/** 从室内单个透气坐标发起 6 向严格气密泛洪，用于无洗涤机密闭室的气密复检。 */
	public static SealResult evaluateSealedVolumeFromPoint(World world, int seedX, int seedY, int seedZ) {
		if(world == null || world.isRemote) {
			return new SealResult(false, Collections.<Long>emptySet(), seedX, seedY, seedZ);
		}
		ArrayDeque<int[]> queue = new ArrayDeque<int[]>();
		Set<Long> visited = new HashSet<Long>(512);
		trySeed(world, seedX, seedY, seedZ, queue, visited);
		if(queue.isEmpty()) {
			// 若原种子格被玩家摆了实心方块，从其 6 邻格中找一个室内透气格作为种子
			for(int[] d : DIRS) {
				trySeed(world, seedX + d[0], seedY + d[1], seedZ + d[2], queue, visited);
				if(!queue.isEmpty()) break;
			}
		}
		if(queue.isEmpty()) {
			return new SealResult(false, Collections.<Long>emptySet(), seedX, seedY, seedZ);
		}

		while(!queue.isEmpty()) {
			int[] cur = queue.poll();
			int cx = cur[0], cy = cur[1], cz = cur[2];
			if(cy <= 1 || cy >= 253) {
				return new SealResult(false, Collections.<Long>emptySet(), cx, cy, cz);
			}
			for(int[] d : DIRS) {
				int nx = cx + d[0];
				int ny = cy + d[1];
				int nz = cz + d[2];
				long packed = packPos(nx, ny, nz);
				if(visited.contains(packed)) continue;
				if(isAirtightBarrier(world, nx, ny, nz)) continue;

				visited.add(packed);
				if(visited.size() > MAX_SEALED_VOLUME) {
					return new SealResult(false, Collections.<Long>emptySet(), nx, ny, nz);
				}
				queue.add(new int[] { nx, ny, nz });
			}
		}
		return new SealResult(true, visited, seedX, seedY, seedZ);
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
		long p0 = packPos(x, y, z);
		long p1 = packPos(x, y + 1, z);
		float minHaze = 1.0F;
		synchronized(CLEAN_ZONES) {
			Map<Long, CleanZone> dimMap = CLEAN_ZONES.get(dim);
			if(dimMap != null && !dimMap.isEmpty()) {
				for(CleanZone zone : dimMap.values()) {
					if(zone.cells.contains(p0) || zone.cells.contains(p1)) {
						if(zone.hazeLevel < minHaze) {
							minHaze = zone.hazeLevel;
						}
					}
				}
			}
			Map<Long, ResidualZone> resMap = RESIDUAL_ZONES.get(dim);
			if(resMap != null && !resMap.isEmpty()) {
				for(ResidualZone rz : resMap.values()) {
					if(rz.cells.contains(p0) || rz.cells.contains(p1)) {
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

		// 1) HBM 电动气密门（sliding_seal_door / qe_sliding_door / round_airlock_door 等）：仅完全关闭时气密
		if(b instanceof BlockDoorGeneric) {
			BlockDoorGeneric doorBlock = (BlockDoorGeneric) b;
			int[] core = doorBlock.findCore(world, x, y, z);
			if(core != null) {
				TileEntity te = world.getTileEntity(core[0], core[1], core[2]);
				if(te instanceof TileEntityDoorGeneric) {
					return ((TileEntityDoorGeneric) te).state == TileEntityDoorGeneric.STATE_CLOSED;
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
	 * 从正压空气洗涤机 2×3×2 机体的出风口周围发起 6 向严格气密泛洪搜索。
	 */
	public static SealResult evaluateSealedVolume(World world, int coreX, int coreY, int coreZ, ForgeDirection dir) {
		if(world == null || world.isRemote) {
			return new SealResult(false, Collections.<Long>emptySet(), coreX, coreY, coreZ);
		}

		// 计算 2×3×2 机体底部 4 格覆盖范围，在顶面(coreY + 3)及四周寻找出风种子点
		ForgeDirection rot = dir.getRotation(ForgeDirection.UP);
		int[][] footprint = new int[][] {
			{ coreX, coreZ },
			{ coreX - dir.offsetX, coreZ - dir.offsetZ },
			{ coreX + rot.offsetX, coreZ + rot.offsetZ },
			{ coreX - dir.offsetX + rot.offsetX, coreZ - dir.offsetZ + rot.offsetZ }
		};

		ArrayDeque<int[]> queue = new ArrayDeque<int[]>();
		Set<Long> visited = new HashSet<Long>(512);

		// 优先从顶部出风口 (coreY + 3) 播撒种子
		for(int[] fp : footprint) {
			trySeed(world, fp[0], coreY + 3, fp[1], queue, visited);
		}
		// 若天花板紧贴机器顶部，回退从机器中上部四侧紧邻透气格播撒种子
		if(queue.isEmpty()) {
			for(int[] fp : footprint) {
				for(int dy = 1; dy <= 2; dy++) {
					for(int[] d : DIRS) {
						if(d[1] != 0) continue;
						trySeed(world, fp[0] + d[0], coreY + dy, fp[1] + d[2], queue, visited);
					}
				}
			}
		}

		if(queue.isEmpty()) {
			return new SealResult(false, Collections.<Long>emptySet(), coreX, coreY + 3, coreZ);
		}

		while(!queue.isEmpty()) {
			int[] cur = queue.poll();
			int cx = cur[0], cy = cur[1], cz = cur[2];

			if(cy <= 1 || cy >= 253) {
				return new SealResult(false, Collections.<Long>emptySet(), cx, cy, cz);
			}

			for(int[] d : DIRS) {
				int nx = cx + d[0];
				int ny = cy + d[1];
				int nz = cz + d[2];
				long packed = packPos(nx, ny, nz);
				if(visited.contains(packed)) continue;
				if(isAirtightBarrier(world, nx, ny, nz)) continue;

				visited.add(packed);
				if(visited.size() > MAX_SEALED_VOLUME) {
					return new SealResult(false, Collections.<Long>emptySet(), nx, ny, nz);
				}
				queue.add(new int[] { nx, ny, nz });
			}
		}

		// 将洗涤机自身 2×3×2 格也纳入洁净集合，防止玩家紧贴机身时边缘误判
		for(int[] fp : footprint) {
			for(int dy = 0; dy <= 2; dy++) {
				visited.add(packPos(fp[0], coreY + dy, fp[1]));
			}
		}
		return new SealResult(true, visited, coreX, coreY, coreZ);
	}

	private static void trySeed(World world, int x, int y, int z, ArrayDeque<int[]> queue, Set<Long> visited) {
		if(y <= 1 || y >= 253) return;
		if(isAirtightBarrier(world, x, y, z)) return;
		long packed = packPos(x, y, z);
		if(visited.add(packed)) {
			queue.add(new int[] { x, y, z });
		}
	}
}
