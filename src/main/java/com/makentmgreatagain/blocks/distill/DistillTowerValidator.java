package com.makentmgreatagain.blocks.distill;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Queue;
import java.util.Set;

import com.hbm.util.fauxpointtwelve.BlockPos;
import com.makentmgreatagain.init.ModBlocks;

import net.minecraft.block.Block;
import net.minecraft.init.Blocks;
import net.minecraft.util.ChatComponentTranslation;
import net.minecraft.util.IChatComponent;
import net.minecraft.world.World;
import net.minecraftforge.common.util.ForgeDirection;

/**
 * 模块化精馏塔的规整长方体/正方体校验器（与电池矩阵同一套严苛几何规则）：
 * <ul>
 *   <li>外形必须为规整的正方体或长方体，长宽 ≥ 3 格、总高 ≥ 5 格（塔腔净高 ≥ 3 格），上限 32×48×32 且总体积 ≤ 4096 格；</li>
 *   <li>六个外表面必须全部由外壳、观察窗、接口或唯一控制器严密封闭，不允许缺口或异形凸出；</li>
 *   <li>控制器与接口均不可放在棱或角上（只能嵌入某个外表面的中央区域），且控制器必须位于侧面并朝向塔外；</li>
 *   <li>严格内部腔体仅允许放置 6 种精馏内部构件或保留空气（蒸汽空腔），不可混入外壳或杂方块；</li>
 *   <li>校验失败时返回精准本地化错误与全部异常坐标（供控制器绘制 3 秒红框）。</li>
 * </ul>
 */
public final class DistillTowerValidator {

	public static final int MAX_TOTAL_BLOCKS = 4096;
	public static final int MAX_SPAN_XZ = 32;
	public static final int MAX_SPAN_Y = 48;
	public static final int MIN_INTERIOR_HEIGHT = 3;
	public static final int MIN_TOTAL_HEIGHT = MIN_INTERIOR_HEIGHT + 2;

	private DistillTowerValidator() {}

	public static final class ValidationResult {
		public IChatComponent error;
		public final List<int[]> badPositions = new ArrayList<int[]>();
		/** 外壳层（含外壳、观察窗、接口；不含控制器本身） */
		public final Map<BlockPos, Block> shellBlocks = new HashMap<BlockPos, Block>();
		/** 内部核心构件 */
		public final Map<BlockPos, DistillCoreType> coreBlocks = new HashMap<BlockPos, DistillCoreType>();
		/** 所有端口坐标 */
		public final List<BlockPos> ports = new ArrayList<BlockPos>();
		public DistillTowerStats stats;
	}

	public static boolean isBoundaryBlock(Block b) {
		return b == ModBlocks.distill_casing
				|| b == ModBlocks.distill_glass
				|| b == ModBlocks.distill_port
				|| b == ModBlocks.distill_controller;
	}

	public static DistillCoreType getCoreType(Block b) {
		if(b instanceof BlockDistillCore) {
			return ((BlockDistillCore) b).coreType;
		}
		return null;
	}

	private static boolean isStructurePart(Block b) {
		return isBoundaryBlock(b) || getCoreType(b) != null;
	}

	/**
	 * 两段式规整长方体校验（仿电池矩阵 {@code BlockBatteryArrayController.detect}）：
	 * ① 从控制器出发连通收集所有精馏塔构件，确定唯一外接包围盒；
	 * ② 逐格检查包围盒六面外壳（禁缺口、禁杂块、禁边角接口/控制器）与内部腔体（仅允许核心构件与空气）。
	 */
	public static ValidationResult validate(World world, int cx, int cy, int cz, ForgeDirection backDir) {
		ValidationResult res = new ValidationResult();
		BlockPos ctrlPos = new BlockPos(cx, cy, cz);

		// ---- ① 连通收集结构方块，确定外接包围盒 ----
		Queue<BlockPos> queue = new ArrayDeque<BlockPos>();
		Set<BlockPos> visited = new HashSet<BlockPos>();
		queue.add(ctrlPos);
		visited.add(ctrlPos);

		int minX = cx, maxX = cx;
		int minY = cy, maxY = cy;
		int minZ = cz, maxZ = cz;
		int partCount = 0;

		while(!queue.isEmpty()) {
			BlockPos cur = queue.poll();
			int px = cur.getX(), py = cur.getY(), pz = cur.getZ();
			Block b = world.getBlock(px, py, pz);
			if(!isStructurePart(b)) continue;

			if(b == ModBlocks.distill_controller && !cur.equals(ctrlPos)) {
				res.error = new ChatComponentTranslation("mnga.distill.err.multiple_controllers");
				res.badPositions.add(new int[] { px, py, pz });
				return res;
			}

			partCount++;
			if(partCount > MAX_TOTAL_BLOCKS) {
				res.error = new ChatComponentTranslation("mnga.distill.err.too_large", MAX_TOTAL_BLOCKS);
				res.badPositions.add(new int[] { px, py, pz });
				return res;
			}

			minX = Math.min(minX, px); maxX = Math.max(maxX, px);
			minY = Math.min(minY, py); maxY = Math.max(maxY, py);
			minZ = Math.min(minZ, pz); maxZ = Math.max(maxZ, pz);

			if((maxX - minX + 1) > MAX_SPAN_XZ || (maxZ - minZ + 1) > MAX_SPAN_XZ || (maxY - minY + 1) > MAX_SPAN_Y) {
				res.error = new ChatComponentTranslation("mnga.distill.err.too_large_dim",
						MAX_SPAN_XZ, MAX_SPAN_Y, MAX_SPAN_XZ);
				res.badPositions.add(new int[] { px, py, pz });
				return res;
			}

			for(ForgeDirection d : ForgeDirection.VALID_DIRECTIONS) {
				int nx = px + d.offsetX, ny = py + d.offsetY, nz = pz + d.offsetZ;
				if(ny < 0 || ny > 255) continue;
				BlockPos np = new BlockPos(nx, ny, nz);
				if(visited.add(np)) {
					if(isStructurePart(world.getBlock(nx, ny, nz))) {
						queue.add(np);
					}
				}
			}
		}

		int sx = maxX - minX + 1;
		int sy = maxY - minY + 1;
		int sz = maxZ - minZ + 1;

		if(sx < 3 || sz < 3 || sy < MIN_TOTAL_HEIGHT) {
			res.error = new ChatComponentTranslation("mnga.distill.err.too_small",
					3, MIN_TOTAL_HEIGHT, 3, sx, sy, sz);
			res.badPositions.add(new int[] { cx, cy, cz });
			return res;
		}
		if((long) sx * (long) sy * (long) sz > MAX_TOTAL_BLOCKS) {
			res.error = new ChatComponentTranslation("mnga.distill.err.too_large", MAX_TOTAL_BLOCKS);
			res.badPositions.add(new int[] { cx, cy, cz });
			return res;
		}

		// ---- ② 严格正方体/长方体逐格校验 ----
		IChatComponent firstErr = null;
		int airCount = 0;

		for(int x = minX; x <= maxX; x++) {
			for(int y = minY; y <= maxY; y++) {
				for(int z = minZ; z <= maxZ; z++) {
					int faces = (x == minX || x == maxX ? 1 : 0)
							+ (y == minY || y == maxY ? 1 : 0)
							+ (z == minZ || z == maxZ ? 1 : 0);
					boolean surface = faces > 0;
					Block b = world.getBlock(x, y, z);

					if(x == cx && y == cy && z == cz) {
						continue;
					}

					if(b == ModBlocks.distill_controller) {
						res.badPositions.add(new int[] { x, y, z });
						if(firstErr == null) {
							firstErr = new ChatComponentTranslation("mnga.distill.err.multiple_controllers");
						}
						continue;
					}

					if(surface) {
						if(b == ModBlocks.distill_casing || b == ModBlocks.distill_glass || b == ModBlocks.distill_port) {
							if(b == ModBlocks.distill_port && faces != 1) {
								res.badPositions.add(new int[] { x, y, z });
								if(firstErr == null) {
									firstErr = new ChatComponentTranslation("mnga.distill.err.port_on_edge",
											x - minX, y - minY, z - minZ);
								}
							} else {
								BlockPos bp = new BlockPos(x, y, z);
								res.shellBlocks.put(bp, b);
								if(b == ModBlocks.distill_port) {
									res.ports.add(bp);
								}
							}
						} else {
							res.badPositions.add(new int[] { x, y, z });
							if(firstErr == null) {
								firstErr = (b == Blocks.air)
										? new ChatComponentTranslation("mnga.distill.err.casing_gap", sx, sy, sz)
										: new ChatComponentTranslation("mnga.distill.err.casing_invalid", sx, sy, sz);
							}
						}
					} else {
						DistillCoreType ct = getCoreType(b);
						if(ct != null) {
							res.coreBlocks.put(new BlockPos(x, y, z), ct);
						} else if(b == Blocks.air) {
							airCount++;
						} else {
							res.badPositions.add(new int[] { x, y, z });
							if(firstErr == null) {
								firstErr = new ChatComponentTranslation("mnga.distill.err.interior_invalid");
							}
						}
					}
				}
			}
		}

		if(firstErr != null) {
			res.error = firstErr;
			return res;
		}

		// 控制器必须在某个侧面的中央区域（不能在棱/角或内部），且背面正对内部腔体
		int ctrlFaces = (cx == minX || cx == maxX ? 1 : 0)
				+ (cy == minY || cy == maxY ? 1 : 0)
				+ (cz == minZ || cz == maxZ ? 1 : 0);
		if(ctrlFaces != 1) {
			res.error = new ChatComponentTranslation("mnga.distill.err.controller_on_edge");
			res.badPositions.add(new int[] { cx, cy, cz });
			return res;
		}
		int bx = cx + backDir.offsetX;
		int by = cy + backDir.offsetY;
		int bz = cz + backDir.offsetZ;
		if(bx <= minX || bx >= maxX || by <= minY || by >= maxY || bz <= minZ || bz >= maxZ) {
			res.error = new ChatComponentTranslation("mnga.distill.err.controller_facing");
			res.badPositions.add(new int[] { cx, cy, cz });
			return res;
		}

		// ---- ③ 功能构件与端口完整性校验 ----
		boolean hasReboiler = false;
		boolean hasTray = false;
		boolean hasCondenser = false;
		for(DistillCoreType t : res.coreBlocks.values()) {
			if(t == DistillCoreType.REBOILER) hasReboiler = true;
			else if(t == DistillCoreType.TRAY) hasTray = true;
			else if(t == DistillCoreType.CONDENSER) hasCondenser = true;
		}

		if(!hasReboiler) {
			res.error = new ChatComponentTranslation("mnga.distill.err.need_reboiler");
			res.badPositions.add(new int[] { cx, cy, cz });
			return res;
		}
		if(!hasTray) {
			res.error = new ChatComponentTranslation("mnga.distill.err.need_tray");
			res.badPositions.add(new int[] { cx, cy, cz });
			return res;
		}
		if(!hasCondenser) {
			res.error = new ChatComponentTranslation("mnga.distill.err.need_condenser");
			res.badPositions.add(new int[] { cx, cy, cz });
			return res;
		}
		if(res.ports.isEmpty()) {
			res.error = new ChatComponentTranslation("mnga.distill.err.need_port");
			res.badPositions.add(new int[] { cx, cy, cz });
			return res;
		}

		int minIntY = minY + 1;
		int maxIntY = maxY - 1;
		res.stats = DistillTowerStats.compute(
				sx, sy, sz,
				minIntY, maxIntY, airCount, res.ports.size(), res.coreBlocks);
		res.stats.minY = minY;
		return res;
	}
}
