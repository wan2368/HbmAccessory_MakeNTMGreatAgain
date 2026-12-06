package com.makentmgreatagain.blocks;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import com.hbm.blocks.BlockDummyable;
import com.hbm.blocks.ILookOverlay;
import com.hbm.blocks.ITooltipProvider;
import com.hbm.util.i18n.I18nUtil;
import com.makentmgreatagain.tileentity.TileEntityHotGasDuct;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import net.minecraft.block.material.Material;
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemStack;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.AxisAlignedBB;
import net.minecraft.util.EnumChatFormatting;
import net.minecraft.util.MovingObjectPosition;
import net.minecraft.util.Vec3;
import net.minecraft.world.World;
import net.minecraftforge.client.event.RenderGameOverlayEvent.Pre;
import net.minecraftforge.common.util.ForgeDirection;

/**
 * 5×5×5 全连接余热管道（自动在 11 种直管/弯头/三通/四通/竖管形态间切换）。
 */
public class BlockHotGasDuct extends BlockDummyable implements ILookOverlay, ITooltipProvider {

	public BlockHotGasDuct() {
		super(Material.iron);
	}

	@Override
	public int[] getDimensions() {
		// 5×5×5 正方模数：x∈[-2..2], y∈[0..4], z∈[-2..2]
		return new int[] {4, 0, 2, 2, 2, 2};
	}

	@Override
	public int getOffset() {
		return 2;
	}

	/** 管道标准截面尺寸（与 hot_gas_ducts/*.obj 实模一致：4×4 内腔 [-2,2]×[0.5,4.5]，外钢壳 ±2.25、顶 4.75） */
	private static final double DUCT_WALL_IN = 2.00D;
	private static final double DUCT_WALL_OUT = 2.25D;
	private static final double DUCT_FLOOR_TOP = 0.50D;
	private static final double DUCT_CEIL_BOT = 4.50D;
	private static final double DUCT_CEIL_TOP = 4.75D;

	/** 90° 弯头 1/4 圆弧截面参数（圆心位于内转角 (a=+2.5, b=+2.5)，与实模内弧 0.50 / 外弧 4.50~4.75 一致） */
	private static final double ELBOW_R_IN_MAX = 0.54D;
	private static final double ELBOW_R_OUT_MIN = 4.50D;
	private static final double ELBOW_R_OUT_MAX = 4.82D;
	private static final int ELBOW_SUBDIV = 4;

	/**
	 * 收集单格 (x, y, z) 的动态碰撞箱列表：
	 * <ul>
	 *   <li>非弯头形态（直管/竖管/三通/四通/五通/六通）：按精确 0.25 格厚外钢壳（内腔严格 4×4：[-2,+2]×[0.5,4.5]，
	 *       顶板平高 [4.5,4.75] 贯通出口与接缝，底板 [0.0,0.5] 平步走入）裁剪到当前格并合并共面碰撞箱，
	 *       彻底消除管内侧壁/转角凸出阻塞与出口头顶下挂方块；</li>
	 *   <li>90° 圆弧弯头（水平/上弯/下弯 12 种朝向）：按 1/4 圆弧实模曲率（内径 0.50 / 外径 4.50~4.75）
	 *       与 0.25 格厚侧壁生成 4×4 细分碰撞箱并合并，内部 4×4 弯道与两端口无缝平齐。</li>
	 * </ul>
	 */
	private void collectCellBoxes(World world, int x, int y, int z, List<AxisAlignedBB> out) {
		int[] core = this.findCore(world, x, y, z);
		if(core == null) {
			out.add(AxisAlignedBB.getBoundingBox(x, y, z, x + 1.0D, y + 1.0D, z + 1.0D));
			return;
		}
		TileEntity te = world.getTileEntity(core[0], core[1], core[2]);
		if(!(te instanceof TileEntityHotGasDuct)) {
			out.add(AxisAlignedBB.getBoundingBox(x, y, z, x + 1.0D, y + 1.0D, z + 1.0D));
			return;
		}

		int openMask = ((TileEntityHotGasDuct) te).getEffectiveOpenMask();
		int rx = x - core[0];
		int ry = y - core[1];
		int rz = z - core[2];

		// ---- 精确处理 3 类 90° 圆弧弯头（含内圈 (-1,-1)/(-1,0)/(0,-1) 处外弧钢壁，必须在 3×3×3 空腔短路前判断） ----
		if(Integer.bitCount(openMask) == 2) {
			ForgeDirection[] pair = extractTwoDirs(openMask);
			if(pair != null && pair[0] != pair[1].getOpposite()) {
				collectElbowCellBoxes(x, y, z, rx, ry, rz, pair[0], pair[1], out);
				return;
			}
		}

		// 非弯头形态：中心 3×3×3 内部走廊永远为空（实际也是真实空气格）
		if(Math.abs(rx) <= 1 && ry >= 1 && ry <= 3 && Math.abs(rz) <= 1) {
			return;
		}

		// ---- 非弯头形态：统一 4×4 净空 + 0.25 格薄钢壳精确裁剪 ----
		collectShellCellBoxes(x, y, z, rx, ry, rz, openMask, out);
	}

	/**
	 * 非弯头管道单格碰撞箱：以管道局部连续坐标 [-2.5,2.5]×[0,5]×[-2.5,2.5] 构建 6 面外壳与各敞开口套筒，
	 * 精确裁剪到当前单元 [rx-0.5, rx+0.5]×[ry, ry+1]×[rz-0.5, rz+0.5] 并合并相邻/重叠盒。
	 */
	private static void collectShellCellBoxes(int x, int y, int z, int rx, int ry, int rz,
			int openMask, List<AxisAlignedBB> out) {
		boolean openN = (openMask & TileEntityHotGasDuct.BIT_N) != 0;
		boolean openS = (openMask & TileEntityHotGasDuct.BIT_S) != 0;
		boolean openE = (openMask & TileEntityHotGasDuct.BIT_E) != 0;
		boolean openW = (openMask & TileEntityHotGasDuct.BIT_W) != 0;
		boolean openU = (openMask & TileEntityHotGasDuct.BIT_U) != 0;
		boolean openD = (openMask & TileEntityHotGasDuct.BIT_D) != 0;

		double cx0 = rx - 0.5D;
		double cy0 = ry;
		double cz0 = rz - 0.5D;

		// 1) 中央壳体 6 个封闭面（位于 [-2.25, +2.25] × [0.00, 4.75] × [-2.25, +2.25]）
		if(!openW) addClippedBox(out, x, y, z, cx0, cy0, cz0, -DUCT_WALL_OUT, 0.0D, -DUCT_WALL_OUT, -DUCT_WALL_IN, DUCT_CEIL_TOP, DUCT_WALL_OUT);
		if(!openE) addClippedBox(out, x, y, z, cx0, cy0, cz0, DUCT_WALL_IN, 0.0D, -DUCT_WALL_OUT, DUCT_WALL_OUT, DUCT_CEIL_TOP, DUCT_WALL_OUT);
		if(!openN) addClippedBox(out, x, y, z, cx0, cy0, cz0, -DUCT_WALL_OUT, 0.0D, -DUCT_WALL_OUT, DUCT_WALL_OUT, DUCT_CEIL_TOP, -DUCT_WALL_IN);
		if(!openS) addClippedBox(out, x, y, z, cx0, cy0, cz0, -DUCT_WALL_OUT, 0.0D, DUCT_WALL_IN, DUCT_WALL_OUT, DUCT_CEIL_TOP, DUCT_WALL_OUT);
		if(!openD) addClippedBox(out, x, y, z, cx0, cy0, cz0, -DUCT_WALL_OUT, 0.0D, -DUCT_WALL_OUT, DUCT_WALL_OUT, DUCT_FLOOR_TOP, DUCT_WALL_OUT);
		if(!openU) addClippedBox(out, x, y, z, cx0, cy0, cz0, -DUCT_WALL_OUT, DUCT_CEIL_BOT, -DUCT_WALL_OUT, DUCT_WALL_OUT, DUCT_CEIL_TOP, DUCT_WALL_OUT);

		// 2) 各敞开端口的 4 边外框套筒（严格围在 4×4 净空外侧，底板 [0,0.5] 与顶板 [4.5,4.75] 出口平高无下挂）
		if(openW) {
			addClippedBox(out, x, y, z, cx0, cy0, cz0, -2.5D, 0.0D, -DUCT_WALL_OUT, -DUCT_WALL_IN, DUCT_FLOOR_TOP, DUCT_WALL_OUT);
			addClippedBox(out, x, y, z, cx0, cy0, cz0, -2.5D, DUCT_CEIL_BOT, -DUCT_WALL_OUT, -DUCT_WALL_IN, DUCT_CEIL_TOP, DUCT_WALL_OUT);
			addClippedBox(out, x, y, z, cx0, cy0, cz0, -2.5D, 0.0D, -DUCT_WALL_OUT, -DUCT_WALL_IN, DUCT_CEIL_TOP, -DUCT_WALL_IN);
			addClippedBox(out, x, y, z, cx0, cy0, cz0, -2.5D, 0.0D, DUCT_WALL_IN, -DUCT_WALL_IN, DUCT_CEIL_TOP, DUCT_WALL_OUT);
		}
		if(openE) {
			addClippedBox(out, x, y, z, cx0, cy0, cz0, DUCT_WALL_IN, 0.0D, -DUCT_WALL_OUT, 2.5D, DUCT_FLOOR_TOP, DUCT_WALL_OUT);
			addClippedBox(out, x, y, z, cx0, cy0, cz0, DUCT_WALL_IN, DUCT_CEIL_BOT, -DUCT_WALL_OUT, 2.5D, DUCT_CEIL_TOP, DUCT_WALL_OUT);
			addClippedBox(out, x, y, z, cx0, cy0, cz0, DUCT_WALL_IN, 0.0D, -DUCT_WALL_OUT, 2.5D, DUCT_CEIL_TOP, -DUCT_WALL_IN);
			addClippedBox(out, x, y, z, cx0, cy0, cz0, DUCT_WALL_IN, 0.0D, DUCT_WALL_IN, 2.5D, DUCT_CEIL_TOP, DUCT_WALL_OUT);
		}
		if(openN) {
			addClippedBox(out, x, y, z, cx0, cy0, cz0, -DUCT_WALL_OUT, 0.0D, -2.5D, DUCT_WALL_OUT, DUCT_FLOOR_TOP, -DUCT_WALL_IN);
			addClippedBox(out, x, y, z, cx0, cy0, cz0, -DUCT_WALL_OUT, DUCT_CEIL_BOT, -2.5D, DUCT_WALL_OUT, DUCT_CEIL_TOP, -DUCT_WALL_IN);
			addClippedBox(out, x, y, z, cx0, cy0, cz0, -DUCT_WALL_OUT, 0.0D, -2.5D, -DUCT_WALL_IN, DUCT_CEIL_TOP, -DUCT_WALL_IN);
			addClippedBox(out, x, y, z, cx0, cy0, cz0, DUCT_WALL_IN, 0.0D, -2.5D, DUCT_WALL_OUT, DUCT_CEIL_TOP, -DUCT_WALL_IN);
		}
		if(openS) {
			addClippedBox(out, x, y, z, cx0, cy0, cz0, -DUCT_WALL_OUT, 0.0D, DUCT_WALL_IN, DUCT_WALL_OUT, DUCT_FLOOR_TOP, 2.5D);
			addClippedBox(out, x, y, z, cx0, cy0, cz0, -DUCT_WALL_OUT, DUCT_CEIL_BOT, DUCT_WALL_IN, DUCT_WALL_OUT, DUCT_CEIL_TOP, 2.5D);
			addClippedBox(out, x, y, z, cx0, cy0, cz0, -DUCT_WALL_OUT, 0.0D, DUCT_WALL_IN, -DUCT_WALL_IN, DUCT_CEIL_TOP, 2.5D);
			addClippedBox(out, x, y, z, cx0, cy0, cz0, DUCT_WALL_IN, 0.0D, DUCT_WALL_IN, DUCT_WALL_OUT, DUCT_CEIL_TOP, 2.5D);
		}
		if(openU) {
			addClippedBox(out, x, y, z, cx0, cy0, cz0, -DUCT_WALL_OUT, DUCT_CEIL_BOT, -DUCT_WALL_OUT, -DUCT_WALL_IN, 5.0D, DUCT_WALL_OUT);
			addClippedBox(out, x, y, z, cx0, cy0, cz0, DUCT_WALL_IN, DUCT_CEIL_BOT, -DUCT_WALL_OUT, DUCT_WALL_OUT, 5.0D, DUCT_WALL_OUT);
			addClippedBox(out, x, y, z, cx0, cy0, cz0, -DUCT_WALL_OUT, DUCT_CEIL_BOT, -DUCT_WALL_OUT, DUCT_WALL_OUT, 5.0D, -DUCT_WALL_IN);
			addClippedBox(out, x, y, z, cx0, cy0, cz0, -DUCT_WALL_OUT, DUCT_CEIL_BOT, DUCT_WALL_IN, DUCT_WALL_OUT, 5.0D, DUCT_WALL_OUT);
		}
		if(openD) {
			addClippedBox(out, x, y, z, cx0, cy0, cz0, -DUCT_WALL_OUT, 0.0D, -DUCT_WALL_OUT, -DUCT_WALL_IN, DUCT_FLOOR_TOP, DUCT_WALL_OUT);
			addClippedBox(out, x, y, z, cx0, cy0, cz0, DUCT_WALL_IN, 0.0D, -DUCT_WALL_OUT, DUCT_WALL_OUT, DUCT_FLOOR_TOP, DUCT_WALL_OUT);
			addClippedBox(out, x, y, z, cx0, cy0, cz0, -DUCT_WALL_OUT, 0.0D, -DUCT_WALL_OUT, DUCT_WALL_OUT, DUCT_FLOOR_TOP, -DUCT_WALL_IN);
			addClippedBox(out, x, y, z, cx0, cy0, cz0, -DUCT_WALL_OUT, 0.0D, DUCT_WALL_IN, DUCT_WALL_OUT, DUCT_FLOOR_TOP, DUCT_WALL_OUT);
		}

		mergeAlignedBoxes(out);
	}

	private static void addClippedBox(List<AxisAlignedBB> out, int x, int y, int z,
			double cx0, double cy0, double cz0,
			double bx0, double by0, double bz0, double bx1, double by1, double bz1) {
		double ix0 = Math.max(cx0, bx0);
		double ix1 = Math.min(cx0 + 1.0D, bx1);
		if(ix1 - ix0 <= 1.0E-5D) return;
		double iy0 = Math.max(cy0, by0);
		double iy1 = Math.min(cy0 + 1.0D, by1);
		if(iy1 - iy0 <= 1.0E-5D) return;
		double iz0 = Math.max(cz0, bz0);
		double iz1 = Math.min(cz0 + 1.0D, bz1);
		if(iz1 - iz0 <= 1.0E-5D) return;

		out.add(AxisAlignedBB.getBoundingBox(
				x + (ix0 - cx0), y + (iy0 - cy0), z + (iz0 - cz0),
				x + (ix1 - cx0), y + (iy1 - cy0), z + (iz1 - cz0)));
	}

	/** 合并同格内包含或共面相邻/重叠的碰撞箱，避免接缝微抖与冗余碰撞盒。 */
	private static void mergeAlignedBoxes(List<AxisAlignedBB> boxes) {
		final double eps = 1.0E-5D;
		boolean changed = true;
		while(changed && boxes.size() > 1) {
			changed = false;
			outer:
			for(int i = 0; i < boxes.size(); i++) {
				AxisAlignedBB a = boxes.get(i);
				for(int j = i + 1; j < boxes.size(); j++) {
					AxisAlignedBB b = boxes.get(j);
					// 完全包含去重
					if(a.minX <= b.minX + eps && a.maxX >= b.maxX - eps
							&& a.minY <= b.minY + eps && a.maxY >= b.maxY - eps
							&& a.minZ <= b.minZ + eps && a.maxZ >= b.maxZ - eps) {
						boxes.remove(j);
						changed = true;
						break outer;
					}
					if(b.minX <= a.minX + eps && b.maxX >= a.maxX - eps
							&& b.minY <= a.minY + eps && b.maxY >= a.maxY - eps
							&& b.minZ <= a.minZ + eps && b.maxZ >= a.maxZ - eps) {
						boxes.remove(i);
						changed = true;
						break outer;
					}
					boolean sameX = Math.abs(a.minX - b.minX) <= eps && Math.abs(a.maxX - b.maxX) <= eps;
					boolean sameY = Math.abs(a.minY - b.minY) <= eps && Math.abs(a.maxY - b.maxY) <= eps;
					boolean sameZ = Math.abs(a.minZ - b.minZ) <= eps && Math.abs(a.maxZ - b.maxZ) <= eps;

					if(sameY && sameZ && a.minX <= b.maxX + eps && b.minX <= a.maxX + eps) {
						boxes.set(i, AxisAlignedBB.getBoundingBox(
								Math.min(a.minX, b.minX), a.minY, a.minZ,
								Math.max(a.maxX, b.maxX), a.maxY, a.maxZ));
						boxes.remove(j);
						changed = true;
						break outer;
					}
					if(sameX && sameZ && a.minY <= b.maxY + eps && b.minY <= a.maxY + eps) {
						boxes.set(i, AxisAlignedBB.getBoundingBox(
								a.minX, Math.min(a.minY, b.minY), a.minZ,
								a.maxX, Math.max(a.maxY, b.maxY), a.maxZ));
						boxes.remove(j);
						changed = true;
						break outer;
					}
					if(sameX && sameY && a.minZ <= b.maxZ + eps && b.minZ <= a.maxZ + eps) {
						boxes.set(i, AxisAlignedBB.getBoundingBox(
								a.minX, a.minY, Math.min(a.minZ, b.minZ),
								a.maxX, a.maxY, Math.max(a.maxZ, b.maxZ)));
						boxes.remove(j);
						changed = true;
						break outer;
					}
				}
			}
		}
	}

	private static ForgeDirection[] extractTwoDirs(int mask) {
		ForgeDirection first = null;
		ForgeDirection second = null;
		ForgeDirection[] dirs = new ForgeDirection[] {
			ForgeDirection.NORTH, ForgeDirection.SOUTH, ForgeDirection.EAST,
			ForgeDirection.WEST, ForgeDirection.UP, ForgeDirection.DOWN
		};
		for(ForgeDirection d : dirs) {
			if((mask & TileEntityHotGasDuct.bitForDir(d)) != 0) {
				if(first == null) first = d;
				else { second = d; break; }
			}
		}
		if(first == null || second == null) return null;
		return new ForgeDirection[] { first, second };
	}

	/**
	 * 90° 弯头精确圆弧碰撞（同时覆盖水平弯头、水平转上弯头、水平转下弯头全部 12 种形态）：
	 * 将单元格投影到两个开口方向 (a, b) ∈ [-2..2]×[-2..2]，以 (2.5, 2.5) 为圆心计算半径 r：
	 * <ul>
	 *   <li>整格位于 r &gt; 4.82：弯道外侧纯空气，0 个碰撞箱；</li>
	 *   <li>整格位于 0.54 &lt; r &lt; 4.50：纯内部弯曲通道，O(1) 返回空腔、平齐底/顶板或 0.25 格厚侧壁；</li>
	 *   <li>跨圆弧壁面格：按 4×4（0.25 格）细分并合并，精确贴合 1/4 圆弧钢壁与内转角柱。</li>
	 * </ul>
	 */
	private void collectElbowCellBoxes(int x, int y, int z, int rx, int ry, int rz,
			ForgeDirection d1, ForgeDirection d2, List<AxisAlignedBB> out) {

		boolean horizElbow = (d1.offsetY == 0 && d2.offsetY == 0);
		ForgeDirection axisA;
		ForgeDirection axisB;
		ForgeDirection axisC;
		int a;
		int b;
		// 第三轴区间：[boreC0, boreC1] 为内部通孔在第三轴的实体（若 >= 则为空腔），[wallC0, wallC1] 为弯弧壁面在第三轴的范围
		double boreC0 = 1.0D, boreC1 = 0.0D;
		double wallC0 = 0.0D, wallC1 = 1.0D;

		if(horizElbow) {
			axisA = d1;
			axisB = d2;
			axisC = ForgeDirection.UP;
			a = rx * axisA.offsetX + rz * axisA.offsetZ;
			b = rx * axisB.offsetX + rz * axisB.offsetZ;
			if(ry == 0) {
				boreC0 = 0.0D;
				boreC1 = 0.5D;
				wallC0 = 0.0D;
				wallC1 = 1.0D;
			} else if(ry == 4) {
				boreC0 = 0.5D;
				boreC1 = 0.75D;
				wallC0 = 0.0D;
				wallC1 = 0.75D;
			}
		} else {
			axisA = (d1.offsetY == 0) ? d1 : d2;
			axisB = (d1.offsetY != 0) ? d1 : d2;
			axisC = axisA.getRotation(ForgeDirection.UP);
			a = rx * axisA.offsetX + rz * axisA.offsetZ;
			b = (axisB == ForgeDirection.UP) ? (ry - 2) : (2 - ry);
			int lat = rx * axisC.offsetX + rz * axisC.offsetZ;
			if(lat == -2) {
				boreC0 = 0.25D;
				boreC1 = 0.50D;
				wallC0 = 0.25D;
				wallC1 = 1.00D;
			} else if(lat == 2) {
				boreC0 = 0.50D;
				boreC1 = 0.75D;
				wallC0 = 0.00D;
				wallC1 = 0.75D;
			}
		}

		// 快速 O(1) 判定整格是否完全位于外侧空气或完全位于内部通道
		double daMin = Math.max(0.0D, 2.0D - a);
		double daMax = 3.0D - a;
		double dbMin = Math.max(0.0D, 2.0D - b);
		double dbMax = 3.0D - b;
		double rMin2 = daMin * daMin + dbMin * dbMin;
		double rMax2 = daMax * daMax + dbMax * dbMax;

		if(rMin2 >= ELBOW_R_OUT_MAX * ELBOW_R_OUT_MAX) {
			return;
		}
		if(rMin2 >= ELBOW_R_IN_MAX * ELBOW_R_IN_MAX && rMax2 <= ELBOW_R_OUT_MIN * ELBOW_R_OUT_MIN) {
			if(boreC1 > boreC0) {
				addElbowBox(x, y, z, axisA, axisB, axisC, 0.0D, 1.0D, 0.0D, 1.0D, boreC0, boreC1, out);
			}
			return;
		}

		// 跨圆弧壁面格：按 4×4（0.25 格）细分并合并连续区间（st: 0=空，1=弧壁，2=通道底/顶/薄侧壁）
		double step = 1.0D / ELBOW_SUBDIV;
		for(int j = 0; j < ELBOW_SUBDIV; j++) {
			double v0 = j * step;
			double v1 = (j + 1) * step;
			double coordB = (b - 0.5D) + (j + 0.5D) * step;
			double db = 2.5D - coordB;

			int runState = 0;
			int runStart = 0;
			for(int i = 0; i <= ELBOW_SUBDIV; i++) {
				int st = 0;
				if(i < ELBOW_SUBDIV) {
					double coordA = (a - 0.5D) + (i + 0.5D) * step;
					double da = 2.5D - coordA;
					double r = Math.sqrt(da * da + db * db);
					if(r > ELBOW_R_OUT_MAX) {
						st = 0;
					} else if(r >= ELBOW_R_OUT_MIN || r <= ELBOW_R_IN_MAX) {
						st = 1;
					} else if(boreC1 > boreC0) {
						st = 2;
					}
				}
				if(st != runState) {
					if(runState == 1) {
						addElbowBox(x, y, z, axisA, axisB, axisC, runStart * step, i * step, v0, v1, wallC0, wallC1, out);
					} else if(runState == 2) {
						addElbowBox(x, y, z, axisA, axisB, axisC, runStart * step, i * step, v0, v1, boreC0, boreC1, out);
					}
					runState = st;
					runStart = i;
				}
			}
		}

		mergeAlignedBoxes(out);
	}

	/** 将弯头格内局部区间 [u0,u1]×[v0,v1]×[w0,w1]（沿 axisA, axisB, axisC 方向）转换为世界坐标 AABB。 */
	private static void addElbowBox(int x, int y, int z,
			ForgeDirection axisA, ForgeDirection axisB, ForgeDirection axisC,
			double u0, double u1, double v0, double v1, double w0, double w1,
			List<AxisAlignedBB> out) {
		double minX = 0.0D, maxX = 1.0D;
		double minY = 0.0D, maxY = 1.0D;
		double minZ = 0.0D, maxZ = 1.0D;

		if(axisA.offsetX > 0) { minX = u0; maxX = u1; }
		else if(axisA.offsetX < 0) { minX = 1.0D - u1; maxX = 1.0D - u0; }
		else if(axisA.offsetZ > 0) { minZ = u0; maxZ = u1; }
		else if(axisA.offsetZ < 0) { minZ = 1.0D - u1; maxZ = 1.0D - u0; }
		else if(axisA.offsetY > 0) { minY = u0; maxY = u1; }
		else if(axisA.offsetY < 0) { minY = 1.0D - u1; maxY = 1.0D - u0; }

		if(axisB.offsetX > 0) { minX = v0; maxX = v1; }
		else if(axisB.offsetX < 0) { minX = 1.0D - v1; maxX = 1.0D - v0; }
		else if(axisB.offsetZ > 0) { minZ = v0; maxZ = v1; }
		else if(axisB.offsetZ < 0) { minZ = 1.0D - v1; maxZ = 1.0D - v0; }
		else if(axisB.offsetY > 0) { minY = v0; maxY = v1; }
		else if(axisB.offsetY < 0) { minY = 1.0D - v1; maxY = 1.0D - v0; }

		if(axisC.offsetX > 0) { minX = w0; maxX = w1; }
		else if(axisC.offsetX < 0) { minX = 1.0D - w1; maxX = 1.0D - w0; }
		else if(axisC.offsetZ > 0) { minZ = w0; maxZ = w1; }
		else if(axisC.offsetZ < 0) { minZ = 1.0D - w1; maxZ = 1.0D - w0; }
		else if(axisC.offsetY > 0) { minY = w0; maxY = w1; }
		else if(axisC.offsetY < 0) { minY = 1.0D - w1; maxY = 1.0D - w0; }

		out.add(AxisAlignedBB.getBoundingBox(
				x + minX, y + minY, z + minZ,
				x + maxX, y + maxY, z + maxZ));
	}

	private AxisAlignedBB getCellUnionBox(World world, int x, int y, int z) {
		List<AxisAlignedBB> boxes = new ArrayList<AxisAlignedBB>(6);
		collectCellBoxes(world, x, y, z, boxes);
		if(boxes.isEmpty()) return null;
		AxisAlignedBB first = boxes.get(0);
		double minX = first.minX, minY = first.minY, minZ = first.minZ;
		double maxX = first.maxX, maxY = first.maxY, maxZ = first.maxZ;
		for(int i = 1; i < boxes.size(); i++) {
			AxisAlignedBB b = boxes.get(i);
			if(b.minX < minX) minX = b.minX;
			if(b.minY < minY) minY = b.minY;
			if(b.minZ < minZ) minZ = b.minZ;
			if(b.maxX > maxX) maxX = b.maxX;
			if(b.maxY > maxY) maxY = b.maxY;
			if(b.maxZ > maxZ) maxZ = b.maxZ;
		}
		return AxisAlignedBB.getBoundingBox(minX, minY, minZ, maxX, maxY, maxZ);
	}

	@Override
	public AxisAlignedBB getCollisionBoundingBoxFromPool(World world, int x, int y, int z) {
		return getCellUnionBox(world, x, y, z);
	}

	@Override
	@SideOnly(Side.CLIENT)
	public AxisAlignedBB getSelectedBoundingBoxFromPool(World world, int x, int y, int z) {
		AxisAlignedBB box = getCellUnionBox(world, x, y, z);
		return box != null ? box : AxisAlignedBB.getBoundingBox(x, y, z, x, y, z);
	}

	@SuppressWarnings({ "rawtypes", "unchecked" })
	@Override
	public void addCollisionBoxesToList(World world, int x, int y, int z, AxisAlignedBB entityBounding, List list, Entity entity) {
		List<AxisAlignedBB> boxes = new ArrayList<AxisAlignedBB>(6);
		collectCellBoxes(world, x, y, z, boxes);
		for(int i = 0; i < boxes.size(); i++) {
			AxisAlignedBB box = boxes.get(i);
			if(box.intersectsWith(entityBounding)) {
				list.add(box);
			}
		}
	}

	@Override
	public MovingObjectPosition collisionRayTrace(World world, int x, int y, int z, Vec3 startVec, Vec3 endVec) {
		List<AxisAlignedBB> boxes = new ArrayList<AxisAlignedBB>(6);
		collectCellBoxes(world, x, y, z, boxes);
		if(boxes.isEmpty()) return null;

		MovingObjectPosition best = null;
		double bestDistSq = Double.MAX_VALUE;
		for(int i = 0; i < boxes.size(); i++) {
			MovingObjectPosition hit = boxes.get(i).calculateIntercept(startVec, endVec);
			if(hit != null && hit.hitVec != null) {
				double d2 = startVec.squareDistanceTo(hit.hitVec);
				if(d2 < bestDistSq) {
					bestDistSq = d2;
					best = hit;
				}
			}
		}
		if(best == null) return null;
		return new MovingObjectPosition(x, y, z, best.sideHit, best.hitVec);
	}

	@Override
	public TileEntity createNewTileEntity(World world, int meta) {
		if(meta >= 12) return new TileEntityHotGasDuct();
		return null;
	}

	/**
	 * 仅在 5×5×5 外壳（97 个占位格）写入绕壳生成树元数据，内部 3×3×3 空腔（27 格）保留为真实空气，
	 * 允许玩家在管道内部自由摆放/拆除任意方块且不会破坏管道多方块结构。
	 */
	public static void fillHollowShell(World world, int cx, int cy, int cz, BlockHotGasDuct block) {
		BlockDummyable.safeRem = true;
		try {
			for(int rx = -2; rx <= 2; rx++) {
				for(int ry = 0; ry <= 4; ry++) {
					for(int rz = -2; rz <= 2; rz++) {
						if(rx == 0 && ry == 0 && rz == 0) continue;

						// 内部 3×3×3 保持真实空气，不放置占位格
						if(Math.abs(rx) <= 1 && ry >= 1 && ry <= 3 && Math.abs(rz) <= 1) {
							if(world.getBlock(cx + rx, cy + ry, cz + rz) == block) {
								world.setBlockToAir(cx + rx, cy + ry, cz + rz);
							}
							continue;
						}

						int meta;
						if(ry == 0) {
							// 底层全部沿 y=0 指向核心 (0,0,0)
							if(rx < 0) meta = ForgeDirection.WEST.ordinal();
							else if(rx > 0) meta = ForgeDirection.EAST.ordinal();
							else if(rz < 0) meta = ForgeDirection.NORTH.ordinal();
							else meta = ForgeDirection.SOUTH.ordinal();
						} else if(ry == 4 && Math.abs(rx) <= 1 && Math.abs(rz) <= 1) {
							// 顶盖中央 3×3 水平指向 +X 侧壁 (rx=+2)，再顺外侧壁垂直落到 y=0
							meta = ForgeDirection.WEST.ordinal();
						} else {
							// 四周外侧壁（ry=1..3）与顶盖外圈（ry=4）全部垂直向下指向 y-1
							meta = ForgeDirection.UP.ordinal();
						}
						world.setBlock(cx + rx, cy + ry, cz + rz, block, meta, 3);
					}
				}
			}
		} finally {
			BlockDummyable.safeRem = false;
		}
	}

	/** 判断世界点 (px, py, pz) 是否落在本格管道钢壁碰撞箱内（含 pad 缓冲，防止粒子穿墙/穿弯头）。 */
	public boolean isPointInsideWall(World world, int bx, int by, int bz, double px, double py, double pz, double pad) {
		List<AxisAlignedBB> boxes = new ArrayList<AxisAlignedBB>(6);
		collectCellBoxes(world, bx, by, bz, boxes);
		for(int i = 0; i < boxes.size(); i++) {
			AxisAlignedBB box = boxes.get(i);
			if(px >= box.minX - pad && px <= box.maxX + pad
					&& py >= box.minY - pad && py <= box.maxY + pad
					&& pz >= box.minZ - pad && pz <= box.maxZ + pad) {
				return true;
			}
		}
		return false;
	}

	/**
	 * 同步 3×3×3 内腔中的 90° 弯头外弧壁占位格：
	 * <ul>
	 *   <li>当管道处于 90° 弯头形态时，外弧钢壁 r∈[4.50,4.82] 穿过内圈 (a,b)∈{(-1,-1),(-1,0),(0,-1)}，
	 *       自动写入指向外侧外壳的占位格以提供完整弯道碰撞（不覆盖玩家放置的非空气方块）；</li>
	 *   <li>当管道切换为直管/三通/四通等非弯头形态时，自动清理内圈残留的占位格恢复自由空气。</li>
	 * </ul>
	 */
	public static void syncElbowInnerWall(World world, int cx, int cy, int cz, BlockHotGasDuct block, int openMask) {
		if(world == null || world.isRemote) return;
		ForgeDirection[] pair = (Integer.bitCount(openMask) == 2) ? extractTwoDirs(openMask) : null;
		boolean isElbow = (pair != null && pair[0] != pair[1].getOpposite());
		boolean horizElbow = isElbow && pair[0].offsetY == 0 && pair[1].offsetY == 0;
		ForgeDirection axisA = null;
		ForgeDirection axisB = null;
		if(isElbow) {
			if(horizElbow) {
				axisA = pair[0];
				axisB = pair[1];
			} else {
				axisA = (pair[0].offsetY == 0) ? pair[0] : pair[1];
				axisB = (pair[0].offsetY != 0) ? pair[0] : pair[1];
			}
		}

		BlockDummyable.safeRem = true;
		try {
			for(int rx = -1; rx <= 1; rx++) {
				for(int ry = 1; ry <= 3; ry++) {
					for(int rz = -1; rz <= 1; rz++) {
						int wx = cx + rx;
						int wy = cy + ry;
						int wz = cz + rz;
						boolean needsWall = false;
						int targetMeta = 0;

						if(isElbow) {
							int a = rx * axisA.offsetX + rz * axisA.offsetZ;
							int b = horizElbow
									? (rx * axisB.offsetX + rz * axisB.offsetZ)
									: ((axisB == ForgeDirection.UP) ? (ry - 2) : (2 - ry));
							if((a == -1 && b == -1) || (a == -1 && b == 0)) {
								needsWall = true;
								// findCore 沿 meta 反方向步进，设为 axisA 可直接一步指向 a=-2 外壳
								targetMeta = axisA.ordinal();
							} else if(a == 0 && b == -1) {
								needsWall = true;
								// 设为 axisB 可直接一步指向 b=-2 外壳（水平外壳或顶/底壳）
								targetMeta = axisB.ordinal();
							}
						}

						net.minecraft.block.Block cur = world.getBlock(wx, wy, wz);
						if(needsWall) {
							if(cur == block) {
								if(world.getBlockMetadata(wx, wy, wz) != targetMeta) {
									world.setBlockMetadataWithNotify(wx, wy, wz, targetMeta, 3);
								}
							} else if(cur.isAir(world, wx, wy, wz)) {
								world.setBlock(wx, wy, wz, block, targetMeta, 3);
							}
						} else if(cur == block) {
							world.setBlockToAir(wx, wy, wz);
						}
					}
				}
			}
		} finally {
			BlockDummyable.safeRem = false;
		}
	}

	@Override
	public void fillSpace(World world, int x, int y, int z, ForgeDirection dir, int o) {
		int cx = x + dir.offsetX * o;
		int cy = y + dir.offsetY * o;
		int cz = z + dir.offsetZ * o;
		fillHollowShell(world, cx, cy, cz, this);
		TileEntity te = world.getTileEntity(cx, cy, cz);
		if(te instanceof TileEntityHotGasDuct) {
			TileEntityHotGasDuct duct = (TileEntityHotGasDuct) te;
			duct.defaultAxis = (byte) ((dir == ForgeDirection.EAST || dir == ForgeDirection.WEST) ? 1 : 0);
			duct.connMask = duct.computeConnectionMask();
			syncElbowInnerWall(world, cx, cy, cz, this, duct.getEffectiveOpenMask());
			duct.markDirty();
		}
		world.markBlockForUpdate(cx, cy, cz);
	}

	/** 供 {@link com.makentmgreatagain.items.ItemBlockHotGasDuct} 精确按目标核心坐标吸附放置 5×5×5 管道。 */
	public boolean tryPlaceAtCore(World world, int cx, int cy, int cz, ForgeDirection dir) {
		int[] dim = getDimensions();
		if(!com.hbm.handler.MultiblockHandlerXR.checkSpace(world, cx, cy, cz, dim, cx, cy, cz, dir)) {
			return false;
		}
		// 检查核心格自身也可替换
		if(!world.getBlock(cx, cy, cz).isReplaceable(world, cx, cy, cz)) {
			return false;
		}
		BlockDummyable.safeRem = true;
		world.setBlock(cx, cy, cz, this, dir.ordinal() + offset, 3);
		BlockDummyable.safeRem = false;
		fillHollowShell(world, cx, cy, cz, this);

		TileEntity te = world.getTileEntity(cx, cy, cz);
		if(te instanceof TileEntityHotGasDuct) {
			TileEntityHotGasDuct duct = (TileEntityHotGasDuct) te;
			duct.defaultAxis = (byte) ((dir == ForgeDirection.EAST || dir == ForgeDirection.WEST) ? 1 : 0);
			duct.connMask = duct.computeConnectionMask();
			syncElbowInnerWall(world, cx, cy, cz, this, duct.getEffectiveOpenMask());
			duct.markDirty();
		}
		world.markBlockForUpdate(cx, cy, cz);
		return true;
	}

	@Override
	public boolean onBlockActivated(World world, int x, int y, int z, EntityPlayer player,
			int side, float hitX, float hitY, float hitZ) {
		return false;
	}

	@Override
	@SideOnly(Side.CLIENT)
	public void addInformation(ItemStack stack, EntityPlayer player, List list, boolean ext) {
		list.add(EnumChatFormatting.GRAY + I18nUtil.resolveKey("mnga.hot_gas_duct.desc.size"));
		list.add(EnumChatFormatting.AQUA + I18nUtil.resolveKey("mnga.hot_gas_duct.desc.connect"));
		list.add(EnumChatFormatting.YELLOW + I18nUtil.resolveKey("mnga.hot_gas_duct.desc.snap"));
	}

	@Override
	@SideOnly(Side.CLIENT)
	public void printHook(Pre event, World world, int x, int y, int z) {
		int[] pos = this.findCore(world, x, y, z);
		if(pos == null) return;

		TileEntity te = world.getTileEntity(pos[0], pos[1], pos[2]);
		if(!(te instanceof TileEntityHotGasDuct)) return;

		TileEntityHotGasDuct duct = (TileEntityHotGasDuct) te;
		List<String> text = new ArrayList<String>();
		text.add(EnumChatFormatting.GOLD + I18nUtil.resolveKey("mnga.hot_gas_duct.hud.flow",
				String.format(Locale.ROOT, "%.1f", duct.nodeFlowKgS),
				String.format(Locale.ROOT, "%.1f", duct.nodeTempC),
				String.format(Locale.ROOT, "%.1f", duct.wallTempC)));
		text.add(EnumChatFormatting.AQUA + I18nUtil.resolveKey("mnga.hot_gas_duct.hud.pressure",
				String.format(Locale.ROOT, "%+.3f", duct.nodeGaugeKPa),
				String.format(Locale.ROOT, "%.3f", duct.nodeDensity)));
		if(duct.openAreaFraction < 0.995F) {
			int openPct = Math.round(duct.openAreaFraction * 100.0F);
			EnumChatFormatting clr = openPct <= 0 ? EnumChatFormatting.RED : EnumChatFormatting.YELLOW;
			text.add(clr + I18nUtil.resolveKey("mnga.hot_gas_duct.hud.constriction", openPct));
		}
		text.add(EnumChatFormatting.GRAY + I18nUtil.resolveKey("mnga.hot_gas_duct.hud.nodes",
				duct.networkDuctCount, duct.networkSourceCount, duct.networkSinkCount));

		ILookOverlay.printGeneric(event, I18nUtil.resolveKey(getUnlocalizedName() + ".name"), 0xffff00, 0x404000, text);
	}
}
