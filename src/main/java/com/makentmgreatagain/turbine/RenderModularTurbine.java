package com.makentmgreatagain.turbine;

import java.util.HashSet;
import java.util.Set;

import org.lwjgl.opengl.GL11;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import net.minecraft.client.renderer.OpenGlHelper;
import net.minecraft.client.renderer.Tessellator;
import net.minecraft.client.renderer.tileentity.TileEntitySpecialRenderer;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.ResourceLocation;
import net.minecraftforge.common.util.ForgeDirection;

/**
 * 模块化蒸汽涡轮 HBM 原生风格全动态 3D 渲染器（支持逐层可变奇数外截面与居中奇数叶片芯）。
 *
 * <ul>
 *   <li>无杂色 16×16px/格平色装甲板 + 2px 铆钉，严格按物理尺寸映射 UV；</li>
 *   <li>前窄后宽 / 前宽后窄变径结构自动生成阶梯过渡法兰环，严密无透视缝隙；</li>
 *   <li>利维坦式按列映射冰青细分隔条曲面玻璃天窗 + 4 象限 HBM 蒸汽压力表；</li>
 *   <li>紧凑 8×8 HBM 流体圆孔与橙芯电源插座，与端墙一一对齐零重叠；</li>
 *   <li>每级转子半径严格对应真实叶片芯边长（空腔层裸轴、1×1 迷你叶轮、3×3+ 渐扩叶片），配合按蒸汽色与流量变化的螺旋粒子流。</li>
 * </ul>
 */
@SideOnly(Side.CLIENT)
public class RenderModularTurbine extends TileEntitySpecialRenderer {

	private static final ResourceLocation[] SHELL_TEX = {
		new ResourceLocation("makentmgreatagain", "textures/models/turbine/mturbine_shell_steel.png"),
		new ResourceLocation("makentmgreatagain", "textures/models/turbine/mturbine_shell_durasteel.png"),
		new ResourceLocation("makentmgreatagain", "textures/models/turbine/mturbine_shell_zircaloy_ti.png")
	};
	private static final ResourceLocation TEX_FLANGE     = new ResourceLocation("makentmgreatagain", "textures/models/turbine/mturbine_flange.png");
	private static final ResourceLocation TEX_BLADE      = new ResourceLocation("makentmgreatagain", "textures/models/turbine/mturbine_blade_3d.png");
	private static final ResourceLocation TEX_HAZARD     = new ResourceLocation("makentmgreatagain", "textures/models/turbine/mturbine_hazard.png");
	private static final ResourceLocation TEX_GLASS      = new ResourceLocation("makentmgreatagain", "textures/models/turbine/mturbine_glass_3d.png");
	private static final ResourceLocation TEX_GAUGE      = new ResourceLocation("makentmgreatagain", "textures/models/turbine/mturbine_gauge.png");
	private static final ResourceLocation TEX_LOUVER     = new ResourceLocation("makentmgreatagain", "textures/models/turbine/mturbine_louver.png");
	private static final ResourceLocation TEX_PORT_POWER = new ResourceLocation("makentmgreatagain", "textures/models/turbine/mturbine_port_power_3d.png");
	private static final ResourceLocation TEX_PORT_FLUID = new ResourceLocation("makentmgreatagain", "textures/models/turbine/mturbine_port_fluid_3d.png");
	private static final ResourceLocation TEX_STEAM_PUFF = new ResourceLocation("makentmgreatagain", "textures/models/turbine/mturbine_steam_puff.png");

	private static final int[] BLADE_RGB = {
		0xD2D8DE, // 0: 钢
		0xE2EEF8, // 1: 钛
		0x8BB2A6, // 2: 高速钢
		0x8FD2CA, // 3: 锆钛合金
		0x969CE2  // 4: CMB 钢
	};

	private static final int[] STATOR_ACCENT_RGB = {
		0xD6823E, // 0: 铜
		0xE4BE46, // 1: 金
		0x5E62C0  // 2: BSCCO 超导（精确对齐 HBM Mats.MAT_BSCCO 靛蓝紫色）
	};

	@Override
	public void renderTileEntityAt(TileEntity te, double x, double y, double z, float partialTicks) {
		if(!(te instanceof TileEntityModularTurbineCore)) return;
		TileEntityModularTurbineCore core = (TileEntityModularTurbineCore) te;
		if(!core.formed || core.diameter < ModularTurbineMath.MIN_DIAMETER || core.length < 3) return;

		ForgeDirection axis = ForgeDirection.getOrientation(core.axisDirOrd);
		if(axis != ForgeDirection.EAST && axis != ForgeDirection.SOUTH) {
			axis = ForgeDirection.EAST;
		}
		final int uSign = (axis == ForgeDirection.EAST) ? -1 : 1;

		int sMin = -core.negLen;
		int sMax = core.posLen;
		int innerMinS = sMin + 1;
		int innerMaxS = sMax - 1;
		if(innerMinS > innerMaxS) return;
		int sliceCount = innerMaxS - innerMinS + 1;

		int fallbackR = Math.max(1, (core.diameter - 1) / 2);
		int endR0 = core.endOuterR0 >= 1 ? core.endOuterR0 : fallbackR;
		int endR1 = core.endOuterR1 >= 1 ? core.endOuterR1 : fallbackR;
		int[] sliceRs = new int[sliceCount];
		int maxR = Math.max(endR0, endR1);
		int minR = Math.min(endR0, endR1);
		for(int i = 0; i < sliceCount; i++) {
			int sr = (core.sliceOuterR != null && i < core.sliceOuterR.length && core.sliceOuterR[i] >= 1)
					? core.sliceOuterR[i] : fallbackR;
			sliceRs[i] = sr;
			if(sr > maxR) maxR = sr;
			if(sr < minR) minR = sr;
		}

		// 统一拼接全机逐层半径表 [endR0, sliceRs[0..sliceCount-1], endR1]，用于变径过渡防对撞与高架钢支腿规划
		int totalSlices = sliceCount + 2;
		int[] allRInt = new int[totalSlices];
		double[] allOuterR = new double[totalSlices];
		allRInt[0] = endR0;
		allOuterR[0] = endR0 + 0.44D;
		for(int i = 0; i < sliceCount; i++) {
			allRInt[i + 1] = sliceRs[i];
			allOuterR[i + 1] = sliceRs[i] + 0.44D;
		}
		allRInt[totalSlices - 1] = endR1;
		allOuterR[totalSlices - 1] = endR1 + 0.44D;

		double endOuterR0 = allOuterR[0];
		double endOuterR1 = allOuterR[totalSlices - 1];
		double[] outerRs = new double[sliceCount];
		double[] innerRs = new double[sliceCount];
		for(int i = 0; i < sliceCount; i++) {
			outerRs[i] = allOuterR[i + 1];
			double wallT = Math.max(0.12D, Math.min(0.20D, outerRs[i] * 0.08D));
			innerRs[i] = outerRs[i] - wallT;
		}

		double[] winInsetNeg = new double[sliceCount];
		double[] winInsetPos = new double[sliceCount];

		double shaftR = Math.max(0.14D, Math.min(0.56D, (minR + 0.24D) * 0.22D));
		double hubR = shaftR * 1.56D;
		int segs = maxR >= 3 ? 32 : 24;

		int casMeta = Math.max(0, Math.min(SHELL_TEX.length - 1, core.dominantCasingMeta));
		int statorMeta = Math.max(0, Math.min(STATOR_ACCENT_RGB.length - 1, core.getStatorMeta()));
		float angle = core.prevRotorAngle + (core.rotorAngle - core.prevRotorAngle) * partialTicks;

		Set<Integer> windowSet = buildWindowSet(core.windowCoords);
		boolean[] winFlags = new boolean[sliceCount * segs];
		for(int sIdx = 0; sIdx < sliceCount; sIdx++) {
			int s = innerMinS + sIdx;
			int rHere = sliceRs[sIdx];
			for(int i = 0; i < segs; i++) {
				double midA = (i + 0.5D) * (2.0D * Math.PI / segs);
				int bu = mapAngleToBoundary(Math.cos(midA), Math.sin(midA), rHere, true);
				int bv = mapAngleToBoundary(Math.cos(midA), Math.sin(midA), rHere, false);
				winFlags[sIdx * segs + i] = windowSet.contains(packCoord(s, bu, bv));
			}
		}

		GL11.glPushMatrix();
		GL11.glTranslated(x + 0.5D, y + 0.5D, z + 0.5D);
		if(axis == ForgeDirection.EAST) {
			GL11.glRotatef(90.0F, 0.0F, 1.0F, 0.0F);
		}

		GL11.glEnable(GL11.GL_TEXTURE_2D);
		GL11.glDisable(GL11.GL_CULL_FACE);
		GL11.glEnable(GL11.GL_LIGHTING);
		GL11.glEnable(GL11.GL_NORMALIZE);
		GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);

		float prevLX = OpenGlHelper.lastBrightnessX;
		float prevLY = OpenGlHelper.lastBrightnessY;
		int light = core.getWorldObj().getLightBrightnessForSkyBlocks(core.xCoord, core.yCoord + maxR, core.zCoord, 0);
		int lx = Math.max(155, light % 65536);
		int ly = Math.max(155, light / 65536);
		OpenGlHelper.setLightmapTextureCoords(OpenGlHelper.lightmapTexUnit, (float) lx, (float) ly);

		Tessellator tess = Tessellator.instance;

		// =====================================================================
		// PASS 1: 贴合主底座 + 窄段工业钢支腿落地框架、变径机身、自适应过渡罩/阶梯法兰、端盖与端口
		// =====================================================================
		GL11.glShadeModel(GL11.GL_FLAT);
		bindTexture(TEX_FLANGE);
		drawSlicePedestal(tess, endR0, endOuterR0, sMin - 0.50D + 0.02D, sMin + 0.50D);
		for(int sIdx = 0; sIdx < sliceCount; sIdx++) {
			int s = innerMinS + sIdx;
			drawSlicePedestal(tess, sliceRs[sIdx], outerRs[sIdx], s - 0.50D, s + 0.50D);
		}
		drawSlicePedestal(tess, endR1, endOuterR1, sMax - 0.50D, sMax + 0.50D - 0.02D);
		// 方案 A：窄截面悬空底座下方自动延伸重型 H 型钢立柱与纵梁框架落至整机最大地面高度，中间留空供管线穿过
		drawElevatedSupportFrames(tess, sMin, allRInt, maxR);

		// 主外壳（每层按真实 outerRs[sIdx] 绘制，16px/格无缝闭合）
		GL11.glShadeModel(GL11.GL_SMOOTH);
		bindTexture(SHELL_TEX[casMeta]);
		drawVariableBarrel(tess, innerMinS, sliceCount, segs, outerRs, innerRs, winFlags, uSign);

		// 自适应变径过渡：1 格双侧夹腰自动切换为厚重阶梯法兰+三角加强肋（彻底杜绝 >< 双锥对撞），多格段绘制限长锥形扩压罩
		for(int b = 0; b < totalSlices - 1; b++) {
			double bz = sMin + b + 0.50D;
			double intrusion = drawAdaptiveTransitionIfNeeded(tess, bz, b, allRInt, allOuterR, segs, casMeta);
			if(intrusion > 0.0D) {
				if(allRInt[b] < allRInt[b + 1]) {
					int targetSlice = b - 1;
					if(targetSlice >= 0 && targetSlice < sliceCount) {
						winInsetPos[targetSlice] = Math.max(winInsetPos[targetSlice], intrusion);
					}
				} else if(allRInt[b] > allRInt[b + 1]) {
					int targetSlice = b;
					if(targetSlice >= 0 && targetSlice < sliceCount) {
						winInsetNeg[targetSlice] = Math.max(winInsetNeg[targetSlice], intrusion);
					}
				}
			}
		}
		GL11.glShadeModel(GL11.GL_FLAT);
		bindTexture(TEX_FLANGE);

		// 外加强筋（在观察窗、底座及已有变径法兰交界处自动裁断，避免重叠穿模）
		double zBarrel0 = innerMinS - 0.50D;
		double zBarrel1 = innerMaxS + 0.50D;
		if(endR0 == sliceRs[0]) {
			drawOuterRib(tess, outerRs[0] + 0.002D, outerRs[0] + 0.048D, zBarrel0, zBarrel0 + 0.09D, segs, -sliceRs[0] - 0.02D, winFlags, 0, segs, false);
		}
		if(endR1 == sliceRs[sliceCount - 1]) {
			drawOuterRib(tess, outerRs[sliceCount - 1] + 0.002D, outerRs[sliceCount - 1] + 0.048D, zBarrel1 - 0.09D, zBarrel1, segs, -sliceRs[sliceCount - 1] - 0.02D, winFlags, sliceCount - 1, segs, false);
		}
		for(int sIdx = 0; sIdx < sliceCount - 1; sIdx++) {
			if(sliceRs[sIdx] != sliceRs[sIdx + 1]) continue;
			double rz = innerMinS + sIdx + 0.50D;
			double rSame = outerRs[sIdx];
			double cutY = -sliceRs[sIdx] - 0.02D;
			drawOuterRib(tess, rSame + 0.002D, rSame + 0.040D, rz - 0.045D, rz + 0.045D, segs, cutY, winFlags, sIdx, segs, true);
		}

		// 防爆观察窗 3D 钢制压条与全周玻璃承压纵梁骨架（杜绝全玻璃窄段看起来像外壳凭空消失、转子裸转）
		drawWindowStructuralCage(tess, innerMinS, sliceCount, segs, sliceRs, outerRs, winFlags, winInsetNeg, winInsetPos, uSign);

		// 观察窗开口四周黄黑警示边框（相邻层半径变化时自动封闭大径侧边缘，避免悬空或穿出锥面）
		bindTexture(TEX_HAZARD);
		drawWindowFrames(tess, innerMinS, sliceCount, segs, endR0, endR1, sliceRs, outerRs, winFlags, uSign);

		// 两端重型端墙 + 散热百叶 + 定子导条 + 定子中心 HBM 4 象限蒸汽压力表（自动避让端口绝不遮挡）
		drawEndCap(tess, sMin, -1, endOuterR0, shaftR, casMeta, statorMeta, core, uSign);
		drawEndCap(tess, sMax, +1, endOuterR1, shaftR, casMeta, statorMeta, core, uSign);

		// 端口法兰（紧凑 8×8 HBM 流体圆孔 / 橙芯电源插座）
		drawPortFittings(tess, core.portCoords, sMin, sMax, endR0, endR1, zBarrel0, zBarrel1, uSign);

		// =====================================================================
		// PASS 2: 逐层真实尺寸叶片转子（满铺紧贴内壁、空腔裸轴、居中欠铺按比例缩径）
		// =====================================================================
		OpenGlHelper.setLightmapTextureCoords(OpenGlHelper.lightmapTexUnit, (float) Math.max(210, lx), (float) Math.max(210, ly));
		drawInteriorRotor(tess, core.sliceMats, core.sliceBladeR, sliceRs, outerRs, innerRs, innerMinS, sliceCount, shaftR, hubR, angle);
		OpenGlHelper.setLightmapTextureCoords(OpenGlHelper.lightmapTexUnit, (float) lx, (float) ly);

		// =====================================================================
		// PASS 3: 严格限界且同步转速的蒸汽粒子流 + 利维坦按列映射曲面玻璃天窗
		// =====================================================================
		GL11.glEnable(GL11.GL_BLEND);
		GL11.glBlendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA);
		GL11.glDepthMask(false);

		if(core.lastSteamUsed > 0 || core.spin > 0.05D) {
			OpenGlHelper.setLightmapTextureCoords(OpenGlHelper.lightmapTexUnit, 220.0F, 220.0F);
			bindTexture(TEX_STEAM_PUFF);
			drawSteamFlowParticles(tess, core, innerMinS, sliceCount, innerRs, shaftR, partialTicks);
			OpenGlHelper.setLightmapTextureCoords(OpenGlHelper.lightmapTexUnit, (float) lx, (float) ly);
		}

		GL11.glShadeModel(GL11.GL_SMOOTH);
		bindTexture(TEX_GLASS);
		drawWindowGlass(tess, innerMinS, sliceCount, segs, outerRs, winFlags, uSign);
		GL11.glDepthMask(true);
		GL11.glDisable(GL11.GL_BLEND);

		OpenGlHelper.setLightmapTextureCoords(OpenGlHelper.lightmapTexUnit, prevLX, prevLY);
		GL11.glShadeModel(GL11.GL_FLAT);
		GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
		GL11.glEnable(GL11.GL_CULL_FACE);
		GL11.glPopMatrix();
	}

	private static int packCoord(int s, int u, int v) {
		return ((s & 0xFF) << 16) | ((u & 0xFF) << 8) | (v & 0xFF);
	}

	private static Set<Integer> buildWindowSet(byte[] coords) {
		Set<Integer> set = new HashSet<Integer>();
		if(coords == null) return set;
		for(int i = 0; i + 2 < coords.length; i += 3) {
			set.add(Integer.valueOf(packCoord(coords[i], coords[i + 1], coords[i + 2])));
		}
		return set;
	}

	private static int mapAngleToBoundary(double cos, double sin, int r, boolean returnU) {
		double m = Math.max(Math.abs(cos), Math.abs(sin));
		if(m < 1.0e-6D) return 0;
		double scale = r / m;
		int val = (int) Math.round((returnU ? cos : sin) * scale);
		return Math.max(-r, Math.min(r, val));
	}

	/** 为每一层生成低矮封闭、贴合本层半径的实心托座；较窄段下方保持留空供玩家自由搭建支架与管线。 */
	private void drawSlicePedestal(Tessellator tess, int r, double outerR, double z0, double z1) {
		double yBot = -r - 0.50D;
		double yLip = yBot + 0.14D;
		double ySlabTop = Math.min(-outerR + 0.004D, yBot + 0.30D);
		double ySideStart = Math.max(yLip, ySlabTop);
		double yShoulder = Math.min(-r - 0.02D, -outerR * 0.68D);
		if(yShoulder < ySideStart + 0.18D) yShoulder = ySideStart + 0.18D;

		double wBase = r + 0.46D;
		double wStep = r + 0.42D;
		drawBoxScaledUV(tess, -wBase, yBot, z0, wBase, yLip, z1, 0.58F, 0.57F, 0.56F);
		if(ySlabTop > yLip + 0.01D) {
			drawBoxScaledUV(tess, -wStep, yLip, z0, wStep, ySlabTop, z1, 0.70F, 0.70F, 0.72F);
		}

		double hugR = outerR - 0.07D;
		double xInTop = barrelXAtY(hugR, yShoulder);
		double chamfer = Math.max(0.14D, Math.min(0.28D, (yShoulder - ySideStart) * 0.40D));
		double xOuterTop = Math.max(xInTop + 0.06D, wStep - chamfer);
		if(yShoulder > ySideStart + 0.04D) {
			drawCurvedHugSideWall(tess, hugR, wStep, xOuterTop, ySideStart, yShoulder, z0, z1, true);
			drawCurvedHugSideWall(tess, hugR, wStep, xOuterTop, ySideStart, yShoulder, z0, z1, false);
		}
	}

	/**
	 * 方案 A（工业门架钢支腿）：对所有半径小于整机最大半径 {@code maxR} 的悬空连续窄段，
	 * 在两侧边缘下方延伸重型 H 型钢立柱、地脚锚板与顶纵梁落至统一地面高度 {@code -maxR - 0.50}，
	 * 中央保持宽敞镂空，既彻底消除底座悬空违和感，又允许下方自由走管线与电缆。
	 */
	private void drawElevatedSupportFrames(Tessellator tess, int sMin, int[] allRInt, int maxR) {
		double groundY = -maxR - 0.50D;
		int total = allRInt.length;
		int idx = 0;
		while(idx < total) {
			int r = allRInt[idx];
			if(r >= maxR) {
				idx++;
				continue;
			}
			int end = idx;
			while(end + 1 < total && allRInt[end + 1] == r) {
				end++;
			}

			double yTop = -r - 0.50D;
			double dropH = yTop - groundY;
			if(dropH > 0.08D) {
				double z0 = sMin + idx - 0.50D + (idx == 0 ? 0.02D : 0.0D);
				double z1 = sMin + end + 0.50D - (end == total - 1 ? 0.02D : 0.0D);
				int runLen = end - idx + 1;
				double wBase = r + 0.46D;
				double legX = Math.max(0.50D, wBase - 0.22D);

				// 1) 底座左右边缘正下方两条连续纵梁底轨，把整段窄机座锁成一体
				double girderH = Math.min(0.12D, dropH * 0.25D);
				double yGirderBot = yTop - girderH;
				for(int side = -1; side <= 1; side += 2) {
					double lx = side * legX;
					drawBoxScaledUV(tess, lx - 0.13D, yGirderBot, z0 + 0.01D,
							lx + 0.13D, yTop + 0.005D, z1 - 0.01D, 0.54F, 0.55F, 0.58F);
				}

				// 2) 计算立柱沿轴向的合理落点（1 格居中 1 对，2~3 格首尾 2 对，更长每 ~3 格加中间柱）
				int legPairs = (runLen == 1) ? 1 : Math.max(2, (runLen + 2) / 3);
				double[] legZs = new double[legPairs];
				if(legPairs == 1) {
					legZs[0] = (z0 + z1) * 0.5D;
				} else {
					double zFirst = z0 + 0.26D;
					double zLast = z1 - 0.26D;
					if(zLast <= zFirst + 0.05D) {
						legPairs = 1;
						legZs = new double[] { (z0 + z1) * 0.5D };
					} else {
						for(int k = 0; k < legPairs; k++) {
							legZs[k] = zFirst + (zLast - zFirst) * (k / (double) (legPairs - 1));
						}
					}
				}

				double footH = Math.min(0.13D, dropH * 0.22D);
				double capH = Math.min(0.10D, dropH * 0.18D);
				double yColBot = groundY + footH;
				double yColTop = yGirderBot;

				for(int k = 0; k < legPairs; k++) {
					double lz = legZs[k];
					// 高位横向联系梁（紧贴底座下沿，绝不挡住下方走管净空）
					if(dropH >= 0.65D) {
						double tieBot = Math.max(yColBot + 0.55D, yGirderBot - 0.09D);
						if(tieBot < yTop - 0.02D) {
							drawBoxScaledUV(tess, -legX + 0.10D, tieBot, lz - 0.065D,
									legX - 0.10D, yTop - 0.02D, lz + 0.065D, 0.60F, 0.61F, 0.64F);
						}
					}

					for(int side = -1; side <= 1; side += 2) {
						double lx = side * legX;
						// 地脚锚板（紧贴地面草坪/基座平面）
						drawBoxScaledUV(tess, lx - 0.21D, groundY, lz - 0.21D,
								lx + 0.21D, yColBot, lz + 0.21D, 0.48F, 0.49F, 0.52F);
						// H 型钢立柱本体（腹板 + 前后双翼缘，立体工业钢构轮廓）
						if(yColTop > yColBot + 0.02D) {
							drawBoxScaledUV(tess, lx - 0.065D, yColBot, lz - 0.09D,
									lx + 0.065D, yColTop, lz + 0.09D, 0.62F, 0.63F, 0.66F);
							drawBoxScaledUV(tess, lx - 0.125D, yColBot, lz - 0.125D,
									lx + 0.125D, yColTop, lz - 0.065D, 0.72F, 0.73F, 0.76F);
							drawBoxScaledUV(tess, lx - 0.125D, yColBot, lz + 0.065D,
									lx + 0.125D, yColTop, lz + 0.125D, 0.72F, 0.73F, 0.76F);
						}
						// 顶部柱头加强套箍
						if(yColTop - capH > yColBot + 0.04D) {
							drawBoxScaledUV(tess, lx - 0.165D, yColTop - capH, lz - 0.165D,
									lx + 0.165D, yColTop + 0.004D, lz + 0.165D, 0.56F, 0.57F, 0.60F);
						}
					}
				}

				// 3) 高度 >= 1.8 格且有多对立柱时，仅在左右外侧柱列间加一道中腰纵向钢拉杆，中央通道保持 100% 畅通
				if(legPairs >= 2 && dropH >= 1.8D) {
					double braceY = groundY + dropH * 0.46D;
					for(int side = -1; side <= 1; side += 2) {
						double lx = side * legX;
						drawBoxScaledUV(tess, lx - 0.055D, braceY - 0.055D, legZs[0] + 0.10D,
								lx + 0.055D, braceY + 0.055D, legZs[legPairs - 1] - 0.10D, 0.64F, 0.65F, 0.68F);
					}
				}
			}

			idx = end + 1;
		}
	}

	private static double barrelXAtY(double rad, double y) {
		double rem = rad * rad - y * y;
		return rem > 0.0D ? Math.sqrt(rem) : 0.0D;
	}

	private void drawCurvedHugSideWall(Tessellator tess, double outerR, double xBotOutAbs, double xTopOutAbs,
			double yBot, double yTop, double z0, double z1, boolean isLeft) {
		double sgn = isLeft ? -1.0D : 1.0D;
		int bands = 6;
		double dz = Math.max(0.05D, z1 - z0);
		double totalDy = Math.max(0.05D, yTop - yBot);
		double slopeX = sgn * (xTopOutAbs - xBotOutAbs);
		double slopeLen = Math.sqrt(slopeX * slopeX + totalDy * totalDy);
		float nSx = (float) ((isLeft ? -totalDy : totalDy) / slopeLen);
		float nSy = (float) (Math.abs(slopeX) / slopeLen);

		tess.startDrawingQuads();
		for(int i = 0; i < bands; i++) {
			double t0 = i / (double) bands;
			double t1 = (i + 1) / (double) bands;
			double ya = yBot + totalDy * t0;
			double yb = yBot + totalDy * t1;
			double xOutA = sgn * (xBotOutAbs + (xTopOutAbs - xBotOutAbs) * t0);
			double xOutB = sgn * (xBotOutAbs + (xTopOutAbs - xBotOutAbs) * t1);
			double xInA = sgn * Math.min(Math.abs(xOutA), barrelXAtY(outerR, ya));
			double xInB = sgn * Math.min(Math.abs(xOutB), barrelXAtY(outerR, yb));
			double minA = Math.min(xOutA, xInA), maxA = Math.max(xOutA, xInA);
			double minB = Math.min(xOutB, xInB), maxB = Math.max(xOutB, xInB);

			tess.setColorOpaque_F(0.76F, 0.76F, 0.78F);
			tess.setNormal(0.0F, 0.0F, -1.0F);
			tess.addVertexWithUV(minA, ya, z0, 0, t0);
			tess.addVertexWithUV(maxA, ya, z0, maxA - minA, t0);
			tess.addVertexWithUV(maxB, yb, z0, maxB - minB, t1);
			tess.addVertexWithUV(minB, yb, z0, 0, t1);

			tess.setNormal(0.0F, 0.0F, 1.0F);
			tess.addVertexWithUV(maxA, ya, z1, maxA - minA, t0);
			tess.addVertexWithUV(minA, ya, z1, 0, t0);
			tess.addVertexWithUV(minB, yb, z1, 0, t1);
			tess.addVertexWithUV(maxB, yb, z1, maxB - minB, t1);

			tess.setColorOpaque_F(0.84F, 0.84F, 0.86F);
			tess.setNormal(nSx, nSy, 0.0F);
			tess.addVertexWithUV(xOutA, ya, z0, 0, t0);
			tess.addVertexWithUV(xOutA, ya, z1, dz, t0);
			tess.addVertexWithUV(xOutB, yb, z1, dz, t1);
			tess.addVertexWithUV(xOutB, yb, z0, 0, t1);

			tess.setColorOpaque_F(0.68F, 0.68F, 0.70F);
			tess.setNormal(-nSx, nSy, 0.0F);
			tess.addVertexWithUV(xInB, yb, z0, 0, t1);
			tess.addVertexWithUV(xInB, yb, z1, dz, t1);
			tess.addVertexWithUV(xInA, ya, z1, dz, t0);
			tess.addVertexWithUV(xInA, ya, z0, 0, t0);
		}
		double xInTop = sgn * Math.min(xTopOutAbs, barrelXAtY(outerR, yTop));
		double xOutTop = sgn * xTopOutAbs;
		double minTop = Math.min(xOutTop, xInTop), maxTop = Math.max(xOutTop, xInTop);
		if(maxTop - minTop > 0.01D) {
			tess.setColorOpaque_F(0.88F, 0.88F, 0.90F);
			tess.setNormal(0.0F, 1.0F, 0.0F);
			tess.addVertexWithUV(minTop, yTop, z1, 0, dz);
			tess.addVertexWithUV(maxTop, yTop, z1, maxTop - minTop, dz);
			tess.addVertexWithUV(maxTop, yTop, z0, maxTop - minTop, 0);
			tess.addVertexWithUV(minTop, yTop, z0, 0, 0);
		}
		tess.draw();
	}

	private void drawVariableBarrel(Tessellator tess, int innerMinS, int sliceCount, int segs,
			double[] outerRs, double[] innerRs, boolean[] winFlags, int uSign) {
		double step = (2.0D * Math.PI) / segs;
		tess.startDrawingQuads();
		for(int sIdx = 0; sIdx < sliceCount; sIdx++) {
			int s = innerMinS + sIdx;
			double outerR = outerRs[sIdx];
			double innerR = innerRs[sIdx];
			int circTiles = Math.max(4, (int) Math.round(2.0D * Math.PI * outerR));
			double z0 = s - 0.50D;
			double z1 = s + 0.50D;
			for(int i = 0; i < segs; i++) {
				if(winFlags[sIdx * segs + i]) continue;
				double a0 = i * step;
				double a1 = (i + 1) * step;
				double x0 = uSign * Math.cos(a0), y0 = Math.sin(a0);
				double x1 = uSign * Math.cos(a1), y1 = Math.sin(a1);
				double u0 = (i / (double) segs) * circTiles;
				double u1 = ((i + 1) / (double) segs) * circTiles;

				tess.setColorOpaque_F(1.0F, 1.0F, 1.0F);
				tess.setNormal((float) x0, (float) y0, 0.0F);
				tess.addVertexWithUV(x0 * outerR, y0 * outerR, z0, u0, 0.0D);
				tess.addVertexWithUV(x0 * outerR, y0 * outerR, z1, u0, 1.0D);
				tess.setNormal((float) x1, (float) y1, 0.0F);
				tess.addVertexWithUV(x1 * outerR, y1 * outerR, z1, u1, 1.0D);
				tess.addVertexWithUV(x1 * outerR, y1 * outerR, z0, u1, 0.0D);

				tess.setColorOpaque_F(0.46F, 0.48F, 0.52F);
				tess.setNormal((float) -x0, (float) -y0, 0.0F);
				tess.addVertexWithUV(x0 * innerR, y0 * innerR, z1, u0, 1.0D);
				tess.addVertexWithUV(x0 * innerR, y0 * innerR, z0, u0, 0.0D);
				tess.setNormal((float) -x1, (float) -y1, 0.0F);
				tess.addVertexWithUV(x1 * innerR, y1 * innerR, z0, u1, 0.0D);
				tess.addVertexWithUV(x1 * innerR, y1 * innerR, z1, u1, 1.0D);

				int prevI = (i + segs - 1) % segs;
				int nextI = (i + 1) % segs;
				if(winFlags[sIdx * segs + prevI]) {
					tess.setColorOpaque_F(0.68F, 0.70F, 0.74F);
					tess.setNormal((float) (uSign * Math.sin(a0)), (float) -Math.cos(a0), 0.0F);
					tess.addVertexWithUV(x0 * innerR, y0 * innerR, z0, 0.0D, 0.0D);
					tess.addVertexWithUV(x0 * innerR, y0 * innerR, z1, 1.0D, 0.0D);
					tess.addVertexWithUV(x0 * outerR, y0 * outerR, z1, 1.0D, 0.2D);
					tess.addVertexWithUV(x0 * outerR, y0 * outerR, z0, 0.0D, 0.2D);
				}
				if(winFlags[sIdx * segs + nextI]) {
					tess.setColorOpaque_F(0.68F, 0.70F, 0.74F);
					tess.setNormal((float) (-uSign * Math.sin(a1)), (float) Math.cos(a1), 0.0F);
					tess.addVertexWithUV(x1 * outerR, y1 * outerR, z0, 0.0D, 0.0D);
					tess.addVertexWithUV(x1 * outerR, y1 * outerR, z1, 1.0D, 0.0D);
					tess.addVertexWithUV(x1 * innerR, y1 * innerR, z1, 1.0D, 0.2D);
					tess.addVertexWithUV(x1 * innerR, y1 * innerR, z0, 0.0D, 0.2D);
				}
			}
		}
		tess.draw();
	}

	/**
	 * 自适应变径过渡绘制，返回本过渡结构伸入小径段内部的轴向深度（供观察窗钢骨避让）：
	 * <ul>
	 *   <li><b>1 格窄夹腰（两侧皆为更大截面）</b>：改画厚重阶梯法兰盘 + 小径紧固领圈 + 放射状三角钢肋，
	 *       单侧侵入严格控制在 0.34 格以内，彻底根除双锥对撞穿模成的“沙漏 (`><`)”；</li>
	 *   <li><b>常规单侧变径 / 多格渐扩</b>：绘制按可用空间严格限长的 3D 铆钉锥形扩压罩 + 双法兰 + 加强筋，
	 *       绝不与对面变径过渡或相邻端盖冲突。</li>
	 * </ul>
	 */
	private double drawAdaptiveTransitionIfNeeded(Tessellator tess, double z, int boundaryIdx,
			int[] allRInt, double[] allOuterR, int segs, int casMeta) {
		double rA = allOuterR[boundaryIdx];
		double rB = allOuterR[boundaryIdx + 1];
		double diff = Math.abs(rA - rB);
		if(diff < 0.05D) return 0.0D;

		boolean expandToPos = (rB > rA);
		int smallIdx = expandToPos ? boundaryIdx : (boundaryIdx + 1);
		int smallRInt = allRInt[smallIdx];
		int total = allRInt.length;

		// 统计小径侧连续同径段长度 runLen，以及该段另一端是否同样挨着更粗截面
		int runStart = smallIdx;
		while(runStart > 0 && allRInt[runStart - 1] == smallRInt) runStart--;
		int runEnd = smallIdx;
		while(runEnd + 1 < total && allRInt[runEnd + 1] == smallRInt) runEnd++;
		int runLen = runEnd - runStart + 1;

		boolean farSideLarger = expandToPos
				? (runStart > 0 && allRInt[runStart - 1] > smallRInt)
				: (runEnd + 1 < total && allRInt[runEnd + 1] > smallRInt);
		boolean smallIsEndcap = (smallIdx == 0 || smallIdx == total - 1);

		double rSmall = Math.min(rA, rB);
		double rBig = Math.max(rA, rB);
		double innerSmall = Math.max(0.15D, rSmall - 0.16D);

		// 情况 A：1 格窄段被两侧粗截面夹心 -> 绘制厚重阶梯密封法兰 + 紧固短领 + 放射状三角钢肋（零对撞、零沙漏）
		if(runLen == 1 && farSideLarger) {
			double flangeThick = 0.105D;
			double collarThick = 0.075D;
			double gussetDepth = 0.22D;
			double zFlange0, zFlange1, zWall, zCollar0, zCollar1, zGussetTip;
			if(expandToPos) {
				zFlange1 = z - 0.004D;
				zFlange0 = zFlange1 - flangeThick;
				zWall = zFlange0;
				zCollar1 = zWall;
				zCollar0 = zWall - collarThick;
				zGussetTip = zWall - gussetDepth;
			} else {
				zFlange0 = z + 0.004D;
				zFlange1 = zFlange0 + flangeThick;
				zWall = zFlange1;
				zCollar0 = zWall;
				zCollar1 = zWall + collarThick;
				zGussetTip = zWall + gussetDepth;
			}

			GL11.glShadeModel(GL11.GL_FLAT);
			bindTexture(TEX_FLANGE);
			// 厚重大径密封隔板环
			drawOuterRib(tess, innerSmall, rBig + 0.055D, zFlange0, zFlange1, segs, -1.0e6D, null, 0, segs, false);
			// 小径端紧固领圈
			drawOuterRib(tess, rSmall - 0.02D, rSmall + 0.068D, zCollar0, zCollar1, segs, -1.0e6D, null, 0, segs, false);
			// 放射状重型三角钢支撑肋（严格收在 0.33 格内，两头之间保留 > 0.34 格清晰圆柱颈部）
			drawSteppedFlangeGussets(tess, zWall, zGussetTip, rSmall + 0.015D, rSmall + 0.072D, rBig + 0.02D,
					rBig >= 3.8D ? 12 : 8);
			return 0.004D + flangeThick + gussetDepth;
		}

		// 情况 B：常规单侧变径或多格渐扩 -> 按可用轴向空间严格夹紧长度的铆钉锥形扩压罩
		double flangeThick = 0.09D;
		double smallFlangeThick = 0.07D;
		double maxBudget;
		if(smallIsEndcap && runLen == 1) {
			maxBudget = 0.50D;
		} else if(farSideLarger) {
			maxBudget = runLen * 0.50D - 0.12D;
		} else {
			maxBudget = runLen - 0.26D;
		}
		double desiredCone = Math.min(0.56D, Math.max(0.26D, diff * 0.34D));
		double coneLen = Math.min(desiredCone, Math.max(0.14D, maxBudget - flangeThick - smallFlangeThick - 0.004D));

		double zFlange0, zFlange1, zSmall, zConeBig;
		if(expandToPos) {
			zFlange1 = z - 0.004D;
			zFlange0 = zFlange1 - flangeThick;
			zConeBig = zFlange0;
			zSmall   = zConeBig - coneLen;
		} else {
			zFlange0 = z + 0.004D;
			zFlange1 = zFlange0 + flangeThick;
			zConeBig = zFlange1;
			zSmall   = zConeBig + coneLen;
		}
		double z0 = Math.min(zSmall, zConeBig);
		double z1 = Math.max(zSmall, zConeBig);
		double rad0 = (z0 == zSmall) ? rSmall + 0.03D : rBig + 0.03D;
		double rad1 = (z1 == zSmall) ? rSmall + 0.03D : rBig + 0.03D;

		// 1) 主铆钉锥台过渡壳
		GL11.glShadeModel(GL11.GL_SMOOTH);
		bindTexture(SHELL_TEX[casMeta]);
		drawTaperedCylinder(tess, rad0, rad1, z0, z1, segs, 0.96F, 0.96F, 0.98F);
		drawTaperedCylinder(tess, rad0 - 0.14D, rad1 - 0.14D, z0, z1, segs, 0.45F, 0.47F, 0.50F);

		// 2) 大径端加厚密封端环 + 小径端固定法兰环
		GL11.glShadeModel(GL11.GL_FLAT);
		bindTexture(TEX_FLANGE);
		drawOuterRib(tess, innerSmall, rBig + 0.055D, zFlange0, zFlange1, segs, -1.0e6D, null, 0, segs, false);
		double sf0 = expandToPos ? (zSmall - smallFlangeThick) : zSmall;
		double sf1 = expandToPos ? zSmall : (zSmall + smallFlangeThick);
		drawOuterRib(tess, rSmall - 0.02D, rSmall + 0.075D, sf0, sf1, segs, -1.0e6D, null, 0, segs, false);

		// 3) 放射状重型钢制加强筋（严格夹在小法兰与大法兰之间）
		int ribCount = rBig >= 3.8D ? 12 : 8;
		double halfW = 0.072D;
		double outOff = 0.052D;
		tess.startDrawingQuads();
		for(int k = 0; k < ribCount; k++) {
			double ang = (k * 2.0D * Math.PI) / ribCount;
			double ca = Math.cos(ang), sa = Math.sin(ang);
			double tx = -sa * halfW, ty = ca * halfW;
			double ri0 = rad0, ro0 = rad0 + outOff;
			double ri1 = rad1, ro1 = rad1 + outOff;

			tess.setColorOpaque_F(0.86F, 0.88F, 0.90F);
			tess.setNormal((float) ca, (float) sa, 0.0F);
			tess.addVertexWithUV(ca * ro0 - tx, sa * ro0 - ty, z0, 0, 0);
			tess.addVertexWithUV(ca * ro0 + tx, sa * ro0 + ty, z0, 0.25D, 0);
			tess.addVertexWithUV(ca * ro1 + tx, sa * ro1 + ty, z1, 0.25D, 1);
			tess.addVertexWithUV(ca * ro1 - tx, sa * ro1 - ty, z1, 0, 1);
			tess.setColorOpaque_F(0.66F, 0.68F, 0.72F);
			tess.setNormal((float) -sa, (float) ca, 0.0F);
			tess.addVertexWithUV(ca * ri0 + tx, sa * ri0 + ty, z0, 0, 0);
			tess.addVertexWithUV(ca * ro0 + tx, sa * ro0 + ty, z0, 0.25D, 0);
			tess.addVertexWithUV(ca * ro1 + tx, sa * ro1 + ty, z1, 0.25D, 1);
			tess.addVertexWithUV(ca * ri1 + tx, sa * ri1 + ty, z1, 0, 1);
			tess.setNormal((float) sa, (float) -ca, 0.0F);
			tess.addVertexWithUV(ca * ro0 - tx, sa * ro0 - ty, z0, 0.25D, 0);
			tess.addVertexWithUV(ca * ri0 - tx, sa * ri0 - ty, z0, 0, 0);
			tess.addVertexWithUV(ca * ri1 - tx, sa * ri1 - ty, z1, 0, 1);
			tess.addVertexWithUV(ca * ro1 - tx, sa * ro1 - ty, z1, 0.25D, 1);
		}
		tess.draw();

		return 0.004D + flangeThick + coneLen + smallFlangeThick;
	}

	/** 为 1 格夹腰阶梯法兰绘制放射状梯形钢支撑肋（代替对撞尖锥）。 */
	private void drawSteppedFlangeGussets(Tessellator tess, double zWall, double zTip,
			double rInner, double rTip, double rOuter, int ribCount) {
		double halfW = 0.052D;
		double dzSign = (zTip >= zWall) ? 1.0D : -1.0D;
		double dr = rOuter - rTip;
		double dz = Math.abs(zTip - zWall);
		double hyp = Math.max(0.01D, Math.sqrt(dr * dr + dz * dz));
		double nrSlope = dz / hyp;
		double nzSlope = dzSign * (dr / hyp);

		tess.startDrawingQuads();
		for(int k = 0; k < ribCount; k++) {
			double ang = (k * 2.0D * Math.PI) / ribCount;
			double ca = Math.cos(ang), sa = Math.sin(ang);
			double tx = -sa * halfW, ty = ca * halfW;

			// 顶斜边（从大径法兰斜撑至小径领圈）
			tess.setColorOpaque_F(0.86F, 0.88F, 0.90F);
			tess.setNormal((float) (ca * nrSlope), (float) (sa * nrSlope), (float) nzSlope);
			tess.addVertexWithUV(ca * rOuter - tx, sa * rOuter - ty, zWall, 0.0D, 0.0D);
			tess.addVertexWithUV(ca * rOuter + tx, sa * rOuter + ty, zWall, 0.25D, 0.0D);
			tess.addVertexWithUV(ca * rTip + tx, sa * rTip + ty, zTip, 0.25D, 1.0D);
			tess.addVertexWithUV(ca * rTip - tx, sa * rTip - ty, zTip, 0.0D, 1.0D);

			// 两侧腹板
			tess.setColorOpaque_F(0.66F, 0.68F, 0.72F);
			tess.setNormal((float) -sa, (float) ca, 0.0F);
			tess.addVertexWithUV(ca * rInner + tx, sa * rInner + ty, zWall, 0.0D, 0.0D);
			tess.addVertexWithUV(ca * rOuter + tx, sa * rOuter + ty, zWall, 0.5D, 0.0D);
			tess.addVertexWithUV(ca * rTip + tx, sa * rTip + ty, zTip, 0.25D, 0.5D);
			tess.addVertexWithUV(ca * rInner + tx, sa * rInner + ty, zTip, 0.0D, 0.5D);

			tess.setNormal((float) sa, (float) -ca, 0.0F);
			tess.addVertexWithUV(ca * rOuter - tx, sa * rOuter - ty, zWall, 0.5D, 0.0D);
			tess.addVertexWithUV(ca * rInner - tx, sa * rInner - ty, zWall, 0.0D, 0.0D);
			tess.addVertexWithUV(ca * rInner - tx, sa * rInner - ty, zTip, 0.0D, 0.5D);
			tess.addVertexWithUV(ca * rTip - tx, sa * rTip - ty, zTip, 0.25D, 0.5D);
		}
		tess.draw();
	}

	private void drawOuterRib(Tessellator tess, double rIn, double rOut, double z0, double z1, int segs,
			double cutY, boolean[] winFlags, int sIdx, int stride, boolean checkNext) {
		double step = (2.0D * Math.PI) / segs;
		int circTiles = Math.max(4, (int) Math.round(2.0D * Math.PI * rOut));
		tess.startDrawingQuads();
		for(int i = 0; i < segs; i++) {
			if(winFlags != null) {
				boolean curWin = winFlags[sIdx * stride + i];
				boolean nxtWin = checkNext && ((sIdx + 1) * stride + i < winFlags.length) && winFlags[(sIdx + 1) * stride + i];
				if(curWin || nxtWin) continue;
			}
			double a0 = i * step, a1 = (i + 1) * step;
			double c0 = Math.cos(a0), s0 = Math.sin(a0);
			double c1 = Math.cos(a1), s1 = Math.sin(a1);
			if(s0 * rOut < cutY && s1 * rOut < cutY) continue;
			double mx = (c0 + c1) * 0.5D, my = (s0 + s1) * 0.5D;
			double u0 = (i / (double) segs) * circTiles;
			double u1 = ((i + 1) / (double) segs) * circTiles;

			tess.setColorOpaque_F(0.95F, 0.95F, 0.98F);
			tess.setNormal((float) mx, (float) my, 0.0F);
			tess.addVertexWithUV(c0 * rOut, s0 * rOut, z0, u0, 0.0D);
			tess.addVertexWithUV(c0 * rOut, s0 * rOut, z1, u0, 1.0D);
			tess.addVertexWithUV(c1 * rOut, s1 * rOut, z1, u1, 1.0D);
			tess.addVertexWithUV(c1 * rOut, s1 * rOut, z0, u1, 0.0D);

			tess.setColorOpaque_F(0.75F, 0.77F, 0.80F);
			tess.setNormal(0.0F, 0.0F, -1.0F);
			tess.addVertexWithUV(c0 * rIn, s0 * rIn, z0, u0, 0.0D);
			tess.addVertexWithUV(c0 * rOut, s0 * rOut, z0, u0, 0.25D);
			tess.addVertexWithUV(c1 * rOut, s1 * rOut, z0, u1, 0.25D);
			tess.addVertexWithUV(c1 * rIn, s1 * rIn, z0, u1, 0.0D);

			tess.setNormal(0.0F, 0.0F, 1.0F);
			tess.addVertexWithUV(c0 * rOut, s0 * rOut, z1, u0, 0.25D);
			tess.addVertexWithUV(c0 * rIn, s0 * rIn, z1, u0, 0.0D);
			tess.addVertexWithUV(c1 * rIn, s1 * rIn, z1, u1, 0.0D);
			tess.addVertexWithUV(c1 * rOut, s1 * rOut, z1, u1, 0.25D);
		}
		tess.draw();
	}

	/**
	 * 为防爆观察窗绘制 3D 工业钢制压条与承压纵梁骨架：
	 * <ul>
	 *   <li>同径连续玻璃窗的层间交界处绘制细环向钢箍压条，替代易隐身的透明拼缝；</li>
	 *   <li>当玻璃绕过 4 个 45° 斜角或顶部脊线（例如整圈玻璃窄段）时，自动保留细长纵向钢骨龙骨，
	 *       确保机身轮廓连贯承压、绝不出现“外壳凭空断掉、转子半空裸转”的违和感。</li>
	 * </ul>
	 */
	private void drawWindowStructuralCage(Tessellator tess, int innerMinS, int sliceCount, int segs,
			int[] sliceRs, double[] outerRs, boolean[] winFlags,
			double[] winInsetNeg, double[] winInsetPos, int uSign) {
		double step = (2.0D * Math.PI) / segs;

		// 1) 同径相邻玻璃层交界处的细 3D 环向钢箍压条
		tess.startDrawingQuads();
		for(int sIdx = 0; sIdx < sliceCount - 1; sIdx++) {
			if(sliceRs[sIdx] != sliceRs[sIdx + 1]) continue;
			double rz = innerMinS + sIdx + 0.50D;
			double outerR = outerRs[sIdx];
			double rIn = outerR - 0.058D;
			double rOut = outerR + 0.015D;
			double cutY = -sliceRs[sIdx] - 0.02D;
			double z0 = rz - 0.032D;
			double z1 = rz + 0.032D;

			for(int i = 0; i < segs; i++) {
				if(!winFlags[sIdx * segs + i] || !winFlags[(sIdx + 1) * segs + i]) continue;
				double a0 = i * step, a1 = (i + 1) * step;
				double x0 = uSign * Math.cos(a0), y0 = Math.sin(a0);
				double x1 = uSign * Math.cos(a1), y1 = Math.sin(a1);
				if(y0 * rOut < cutY && y1 * rOut < cutY) continue;
				double mx = (x0 + x1) * 0.5D, my = (y0 + y1) * 0.5D;

				tess.setColorOpaque_F(0.76F, 0.78F, 0.82F);
				tess.setNormal((float) mx, (float) my, 0.0F);
				tess.addVertexWithUV(x0 * rOut, y0 * rOut, z0, 0.0D, 0.0D);
				tess.addVertexWithUV(x0 * rOut, y0 * rOut, z1, 0.0D, 0.25D);
				tess.addVertexWithUV(x1 * rOut, y1 * rOut, z1, 0.5D, 0.25D);
				tess.addVertexWithUV(x1 * rOut, y1 * rOut, z0, 0.5D, 0.0D);

				tess.setColorOpaque_F(0.60F, 0.62F, 0.66F);
				tess.setNormal(0.0F, 0.0F, -1.0F);
				tess.addVertexWithUV(x0 * rIn, y0 * rIn, z0, 0.0D, 0.0D);
				tess.addVertexWithUV(x0 * rOut, y0 * rOut, z0, 0.0D, 0.2D);
				tess.addVertexWithUV(x1 * rOut, y1 * rOut, z0, 0.5D, 0.2D);
				tess.addVertexWithUV(x1 * rIn, y1 * rIn, z0, 0.5D, 0.0D);

				tess.setNormal(0.0F, 0.0F, 1.0F);
				tess.addVertexWithUV(x0 * rOut, y0 * rOut, z1, 0.0D, 0.2D);
				tess.addVertexWithUV(x0 * rIn, y0 * rIn, z1, 0.0D, 0.0D);
				tess.addVertexWithUV(x1 * rIn, y1 * rIn, z1, 0.5D, 0.0D);
				tess.addVertexWithUV(x1 * rOut, y1 * rOut, z1, 0.5D, 0.2D);
			}
		}

		// 2) 4 条斜角 (45°/135°/225°/315°) + 顶脊 (90°) 承压纵梁：仅当左右相邻两段均为玻璃窗时显现，避免与黄黑框重叠
		double[] spineAngles = {
			0.25D * Math.PI,
			0.50D * Math.PI,
			0.75D * Math.PI,
			1.25D * Math.PI,
			1.75D * Math.PI
		};
		for(int sIdx = 0; sIdx < sliceCount; sIdx++) {
			int s = innerMinS + sIdx;
			double outerR = outerRs[sIdx];
			double rIn = outerR - 0.064D;
			double rOut = outerR + 0.018D;
			double cutY = -sliceRs[sIdx] - 0.02D;
			double z0 = (s - 0.50D) + Math.min(0.95D, Math.max(0.0D, winInsetNeg[sIdx] - 0.02D));
			double z1 = (s + 0.50D) - Math.min(0.95D, Math.max(0.0D, winInsetPos[sIdx] - 0.02D));
			if(z1 <= z0 + 0.04D) continue;
			double dz = z1 - z0;
			double halfW = 0.048D;

			for(int k = 0; k < spineAngles.length; k++) {
				double ang = spineAngles[k];
				int segIdx = ((int) Math.floor((ang / (2.0D * Math.PI)) * segs)) % segs;
				if(segIdx < 0) segIdx += segs;
				int prevSeg = (segIdx + segs - 1) % segs;
				if(!winFlags[sIdx * segs + segIdx] || !winFlags[sIdx * segs + prevSeg]) continue;

				double ca = uSign * Math.cos(ang), sa = Math.sin(ang);
				if(sa * rOut < cutY) continue;
				double tx = -sa * halfW, ty = ca * halfW;

				// 纵梁外顶面
				tess.setColorOpaque_F(0.76F, 0.78F, 0.82F);
				tess.setNormal((float) ca, (float) sa, 0.0F);
				tess.addVertexWithUV(ca * rOut - tx, sa * rOut - ty, z0, 0.0D, 0.0D);
				tess.addVertexWithUV(ca * rOut + tx, sa * rOut + ty, z0, 0.2D, 0.0D);
				tess.addVertexWithUV(ca * rOut + tx, sa * rOut + ty, z1, 0.2D, dz);
				tess.addVertexWithUV(ca * rOut - tx, sa * rOut - ty, z1, 0.0D, dz);

				// 纵梁内底面
				tess.setColorOpaque_F(0.50F, 0.52F, 0.56F);
				tess.setNormal((float) -ca, (float) -sa, 0.0F);
				tess.addVertexWithUV(ca * rIn + tx, sa * rIn + ty, z0, 0.2D, 0.0D);
				tess.addVertexWithUV(ca * rIn - tx, sa * rIn - ty, z0, 0.0D, 0.0D);
				tess.addVertexWithUV(ca * rIn - tx, sa * rIn - ty, z1, 0.0D, dz);
				tess.addVertexWithUV(ca * rIn + tx, sa * rIn + ty, z1, 0.2D, dz);

				// 纵梁两侧壁
				tess.setColorOpaque_F(0.62F, 0.64F, 0.68F);
				tess.setNormal((float) -sa, (float) ca, 0.0F);
				tess.addVertexWithUV(ca * rIn + tx, sa * rIn + ty, z0, 0.0D, 0.0D);
				tess.addVertexWithUV(ca * rOut + tx, sa * rOut + ty, z0, 0.2D, 0.0D);
				tess.addVertexWithUV(ca * rOut + tx, sa * rOut + ty, z1, 0.2D, dz);
				tess.addVertexWithUV(ca * rIn + tx, sa * rIn + ty, z1, 0.0D, dz);

				tess.setNormal((float) sa, (float) -ca, 0.0F);
				tess.addVertexWithUV(ca * rOut - tx, sa * rOut - ty, z0, 0.2D, 0.0D);
				tess.addVertexWithUV(ca * rIn - tx, sa * rIn - ty, z0, 0.0D, 0.0D);
				tess.addVertexWithUV(ca * rIn - tx, sa * rIn - ty, z1, 0.0D, dz);
				tess.addVertexWithUV(ca * rOut - tx, sa * rOut - ty, z1, 0.2D, dz);
			}
		}
		tess.draw();
	}

	private void drawWindowFrames(Tessellator tess, int innerMinS, int sliceCount, int segs,
			int endR0, int endR1, int[] sliceRs, double[] outerRs, boolean[] winFlags, int uSign) {
		double step = (2.0D * Math.PI) / segs;
		tess.startDrawingQuads();
		for(int sIdx = 0; sIdx < sliceCount; sIdx++) {
			int s = innerMinS + sIdx;
			int rCur = sliceRs[sIdx];
			int rPrev = (sIdx == 0) ? endR0 : sliceRs[sIdx - 1];
			int rNext = (sIdx == sliceCount - 1) ? endR1 : sliceRs[sIdx + 1];
			double outerR = outerRs[sIdx];
			double rIn = outerR - 0.025D;
			double rOut = outerR + 0.032D;
			double z0 = s - 0.50D;
			double z1 = s + 0.50D;
			for(int i = 0; i < segs; i++) {
				if(!winFlags[sIdx * segs + i]) continue;
				double a0 = i * step;
				double a1 = (i + 1) * step;
				int prevI = (i + segs - 1) % segs;
				int nextI = (i + 1) % segs;
				if(!winFlags[sIdx * segs + prevI]) {
					drawArcStrip(tess, a0, a0 + step * 0.22D, z0, z1, rIn, rOut, uSign, 1.0D);
				}
				if(!winFlags[sIdx * segs + nextI]) {
					drawArcStrip(tess, a1 - step * 0.22D, a1, z0, z1, rIn, rOut, uSign, 1.0D);
				}
				// 负侧边：若前一层比本层更粗，过渡锥/小法兰已紧固收口，不画易穿出锥面的黄黑条；
				// 若前一层更细、同径非玻璃或已达端墙，则严密封闭黄黑边框
				boolean needNegCap = (rPrev < rCur)
						|| (rPrev == rCur && (sIdx == 0 || !winFlags[(sIdx - 1) * segs + i]));
				if(needNegCap) {
					drawArcStrip(tess, a0, a1, z0, z0 + 0.09D, rIn, rOut, uSign, 0.5D);
				}
				boolean needPosCap = (rNext < rCur)
						|| (rNext == rCur && (sIdx == sliceCount - 1 || !winFlags[(sIdx + 1) * segs + i]));
				if(needPosCap) {
					drawArcStrip(tess, a0, a1, z1 - 0.09D, z1, rIn, rOut, uSign, 0.5D);
				}
			}
		}
		tess.draw();
	}

	private void drawArcStrip(Tessellator tess, double a0, double a1, double z0, double z1,
			double rIn, double rOut, int uSign, double uSpan) {
		double x0 = uSign * Math.cos(a0), y0 = Math.sin(a0);
		double x1 = uSign * Math.cos(a1), y1 = Math.sin(a1);
		tess.setColorOpaque_F(1.0F, 1.0F, 1.0F);
		tess.setNormal((float) ((x0 + x1) * 0.5D), (float) ((y0 + y1) * 0.5D), 0.0F);
		tess.addVertexWithUV(x0 * rOut, y0 * rOut, z0, 0.0D, 0.0D);
		tess.addVertexWithUV(x0 * rOut, y0 * rOut, z1, uSpan, 0.0D);
		tess.addVertexWithUV(x1 * rOut, y1 * rOut, z1, uSpan, 0.5D);
		tess.addVertexWithUV(x1 * rOut, y1 * rOut, z0, 0.0D, 0.5D);
		tess.setNormal(0.0F, 0.0F, -1.0F);
		tess.addVertexWithUV(x0 * rIn, y0 * rIn, z0, 0.0D, 0.0D);
		tess.addVertexWithUV(x0 * rOut, y0 * rOut, z0, 0.0D, 0.5D);
		tess.addVertexWithUV(x1 * rOut, y1 * rOut, z0, uSpan, 0.5D);
		tess.addVertexWithUV(x1 * rIn, y1 * rIn, z0, uSpan, 0.0D);
		tess.setNormal(0.0F, 0.0F, 1.0F);
		tess.addVertexWithUV(x0 * rOut, y0 * rOut, z1, 0.0D, 0.5D);
		tess.addVertexWithUV(x0 * rIn, y0 * rIn, z1, 0.0D, 0.0D);
		tess.addVertexWithUV(x1 * rIn, y1 * rIn, z1, uSpan, 0.0D);
		tess.addVertexWithUV(x1 * rOut, y1 * rOut, z1, uSpan, 0.5D);
	}

	/** 严格限界在内腔之内、且流速/涡旋同步真实转速的轴向蒸汽粒子流。 */
	private void drawSteamFlowParticles(Tessellator tess, TileEntityModularTurbineCore core,
			int innerMinS, int sliceCount, double[] innerRs, double shaftR, float partialTicks) {
		int fluidColor = core.tanks[0].getTankType().getColor();
		float fr = ((fluidColor >> 16) & 0xFF) / 255.0F;
		float fg = ((fluidColor >> 8) & 0xFF) / 255.0F;
		float fb = (fluidColor & 0xFF) / 255.0F;

		boolean statorAtNeg = (core.negLen == 0);
		double zStart = statorAtNeg ? (innerMinS - 0.25D) : (innerMinS + sliceCount - 0.75D);
		double zEnd   = statorAtNeg ? (innerMinS + sliceCount - 0.75D) : (innerMinS - 0.25D);
		double innerLen = Math.max(1.0D, sliceCount);

		double steamRate = core.lastSteamUsed > 0 ? core.lastSteamUsed : core.spin * 60.0D;
		double flowFactor = Math.min(1.0D, Math.log10(1.0D + steamRate * 0.05D) / 3.0D);
		int count = Math.min(140, Math.max(10, (int) Math.round(innerLen * (2.2D + flowFactor * 6.5D))));

		// 使用逐 tick 累加的 steamPhase，保证转速变化时蒸汽粒子平滑加减速、绝不倒流跳跃
		double phase = core.prevSteamPhase + (core.steamPhase - core.prevSteamPhase) * partialTicks;
		double rotorRad = Math.toRadians(core.prevRotorAngle + (core.rotorAngle - core.prevRotorAngle) * partialTicks);
		float baseAlpha = (float) (0.16D + flowFactor * 0.34D);

		GL11.glDisable(GL11.GL_LIGHTING);
		tess.startDrawingQuads();
		for(int i = 0; i < count; i++) {
			double seedA = Math.sin(i * 12.9898D) * 43758.5453D; seedA -= Math.floor(seedA);
			double seedR = Math.sin(i * 78.233D) * 24634.6345D;  seedR -= Math.floor(seedR);
			double seedT = Math.sin(i * 39.425D) * 19283.4123D;  seedT -= Math.floor(seedT);

			double progress = (seedT + (phase * (0.88D + seedA * 0.24D)) / innerLen) % 1.0D;
			double pz = zStart + (zEnd - zStart) * progress;

			// 关键防溢出：取粒子前后覆盖范围 [floor, ceil] 内的最小内壁半径，杜绝变径处粒子漏出外壳！
			int i0 = Math.max(0, Math.min(sliceCount - 1, (int) Math.floor(pz - innerMinS)));
			int i1 = Math.max(0, Math.min(sliceCount - 1, (int) Math.ceil(pz - innerMinS)));
			double safeInnerR = Math.min(innerRs[i0], innerRs[i1]) - 0.16D;
			double maxPuff = Math.max(0.10D, Math.min(0.32D, safeInnerR * 0.14D));
			double s = maxPuff * (0.78D + progress * 0.32D);

			double rMin = Math.min(safeInnerR - s - 0.04D, shaftR * 1.25D);
			double rMax = safeInnerR - s - 0.06D;
			if(rMax <= rMin) continue;

			double pr = rMin + (rMax - rMin) * Math.sqrt(seedR);
			double swirl = seedA * Math.PI * 2.0D + progress * 2.4D + rotorRad * 0.25D;
			double px = Math.cos(swirl) * pr;
			double py = Math.sin(swirl) * pr;

			float fade = 1.0F;
			if(progress < 0.14D) fade = (float) (progress / 0.14D);
			else if(progress > 0.82D) fade = (float) ((1.0D - progress) / 0.18D);
			float alpha = baseAlpha * fade;
			if(alpha < 0.02F) continue;

			tess.setColorRGBA_F(fr, fg, fb, alpha);
			tess.addVertexWithUV(px, py - s, pz - s, 0.0D, 1.0D);
			tess.addVertexWithUV(px, py + s, pz - s, 0.0D, 0.0D);
			tess.addVertexWithUV(px, py + s, pz + s, 1.0D, 0.0D);
			tess.addVertexWithUV(px, py - s, pz + s, 1.0D, 1.0D);

			tess.addVertexWithUV(px - s, py, pz - s, 0.0D, 1.0D);
			tess.addVertexWithUV(px + s, py, pz - s, 0.0D, 0.0D);
			tess.addVertexWithUV(px + s, py, pz + s, 1.0D, 0.0D);
			tess.addVertexWithUV(px - s, py, pz + s, 1.0D, 1.0D);
		}
		tess.draw();
		GL11.glEnable(GL11.GL_LIGHTING);
	}

	private void drawWindowGlass(Tessellator tess, int innerMinS, int sliceCount, int segs,
			double[] outerRs, boolean[] winFlags, int uSign) {
		double step = (2.0D * Math.PI) / segs;
		tess.startDrawingQuads();
		for(int sIdx = 0; sIdx < sliceCount; sIdx++) {
			int s = innerMinS + sIdx;
			double glassR = outerRs[sIdx] - 0.035D;
			int arcTiles = Math.max(1, (int) Math.round(glassR * 0.65D));
			double z0 = s - 0.50D;
			double z1 = s + 0.50D;
			for(int i = 0; i < segs; i++) {
				if(!winFlags[sIdx * segs + i]) continue;
				double a0 = i * step;
				double a1 = (i + 1) * step;
				double x0 = uSign * Math.cos(a0), y0 = Math.sin(a0);
				double x1 = uSign * Math.cos(a1), y1 = Math.sin(a1);
				double v0 = (i / (double) segs) * (Math.PI * 2.0D * arcTiles * 0.35D);
				double v1 = ((i + 1) / (double) segs) * (Math.PI * 2.0D * arcTiles * 0.35D);
				tess.setColorRGBA_F(1.0F, 1.0F, 1.0F, 1.0F);
				tess.setNormal((float) ((x0 + x1) * 0.5D), (float) ((y0 + y1) * 0.5D), 0.0F);
				tess.addVertexWithUV(x0 * glassR, y0 * glassR, z0, 0.0D, v0);
				tess.addVertexWithUV(x0 * glassR, y0 * glassR, z1, 1.0D, v0);
				tess.addVertexWithUV(x1 * glassR, y1 * glassR, z1, 1.0D, v1);
				tess.addVertexWithUV(x1 * glassR, y1 * glassR, z0, 0.0D, v1);
			}
		}
		tess.draw();
	}

	private static boolean isEndCapRectOccupiedByPort(byte[] portCoords, int s, int uSign,
			double minX, double maxX, double minY, double maxY) {
		if(portCoords == null || portCoords.length < 4) return false;
		final double pad = 0.34D;
		for(int i = 0; i + 3 < portCoords.length; i += 4) {
			if(portCoords[i] != s) continue;
			double px = uSign * portCoords[i + 1];
			double py = portCoords[i + 2];
			if(px + pad >= minX && px - pad <= maxX && py + pad >= minY && py - pad <= maxY) {
				return true;
			}
		}
		return false;
	}

	private void drawEndCap(Tessellator tess, int s, int dir, double outerR, double shaftR,
			int casMeta, int statorMeta, TileEntityModularTurbineCore core, int uSign) {
		double zIn = s - dir * 0.50D;
		double zOut = s + dir * 0.42D;
		double zFace = s + dir * 0.46D;
		boolean isStatorEnd = (s == 0);

		bindTexture(SHELL_TEX[casMeta]);
		GL11.glShadeModel(GL11.GL_SMOOTH);
		drawTaperedCylinder(tess, outerR + 0.02D, outerR - 0.06D, zIn, zOut, 24, 1.0F, 1.0F, 1.0F);
		GL11.glShadeModel(GL11.GL_FLAT);
		drawCapDisc(tess, outerR + 0.02D, zIn, -dir, 24, 0.56F, 0.58F, 0.62F);
		drawCapDisc(tess, outerR - 0.06D, zOut, dir, 24, 0.94F, 0.94F, 0.96F);

		int acc = STATOR_ACCENT_RGB[statorMeta];
		float ar = ((acc >> 16) & 0xFF) / 255.0F;
		float ag = ((acc >> 8) & 0xFF) / 255.0F;
		float ab = (acc & 0xFF) / 255.0F;

		// 中心鼓包严格收敛在 <= 0.62 格以内（紧邻定子四侧的接口边缘在 0.70 格），确保任意端口排布均零重叠
		bindTexture(TEX_FLANGE);
		double domeR = Math.min(0.62D, Math.max(Math.min(0.56D, shaftR * 2.1D), Math.min(0.62D, outerR * 0.34D)));
		if(isStatorEnd) {
			domeR = Math.min(0.62D, Math.max(0.48D, outerR * 0.34D));
		}
		GL11.glShadeModel(GL11.GL_SMOOTH);
		drawTaperedCylinder(tess, domeR, domeR * 0.84D, zOut, zFace, 24, 0.82F, 0.83F, 0.86F);
		GL11.glShadeModel(GL11.GL_FLAT);
		drawCapDisc(tess, domeR * 0.84D, zFace, dir, 24, 0.72F, 0.74F, 0.78F);

		// 定子端：在绝对不会被接口占用的中心鼓包 (0, 0) 外圈镶嵌定子材质色环，正中嵌入 4 象限蒸汽指示表
		if(isStatorEnd) {
			double ringOuter = domeR + 0.045D;
			double ringInner = domeR * 0.84D;
			double zRingOut = zOut + dir * 0.028D;
			GL11.glShadeModel(GL11.GL_SMOOTH);
			drawTaperedCylinder(tess, ringOuter, ringOuter - 0.015D, zOut, zRingOut, 24, ar, ag, ab);
			GL11.glShadeModel(GL11.GL_FLAT);
			double step = (2.0D * Math.PI) / 24;
			tess.startDrawingQuads();
			tess.setColorOpaque_F(ar, ag, ab);
			tess.setNormal(0.0F, 0.0F, (float) dir);
			for(int i = 0; i < 24; i++) {
				double a0 = i * step, a1 = (i + 1) * step;
				double c0 = Math.cos(a0), s0 = Math.sin(a0);
				double c1 = Math.cos(a1), s1 = Math.sin(a1);
				tess.addVertexWithUV(c0 * ringInner, s0 * ringInner, zRingOut, 0.0D, 0.0D);
				tess.addVertexWithUV(c0 * (ringOuter - 0.015D), s0 * (ringOuter - 0.015D), zRingOut, 0.2D, 0.0D);
				tess.addVertexWithUV(c1 * (ringOuter - 0.015D), s1 * (ringOuter - 0.015D), zRingOut, 0.2D, 0.2D);
				tess.addVertexWithUV(c1 * ringInner, s1 * ringInner, zRingOut, 0.0D, 0.2D);
			}
			tess.draw();

			double gSize = Math.min(0.43D, Math.max(0.28D, domeR * 0.68D));
			double gz = zFace + dir * 0.012D;
			bindTexture(TEX_GAUGE);
			GL11.glEnable(GL11.GL_ALPHA_TEST);
			drawQuadZ(tess, -gSize, -gSize, gSize, gSize, gz, dir, 1.0F, 1.0F, 1.0F);
			GL11.glDisable(GL11.GL_ALPHA_TEST);

			float needleDeg = 135.0F - (core.getSteamTier() * 90.0F);
			GL11.glPushMatrix();
			GL11.glTranslated(0.0D, 0.0D, gz + dir * 0.012D);
			GL11.glRotatef(needleDeg, 0.0F, 0.0F, 1.0F);
			GL11.glDisable(GL11.GL_TEXTURE_2D);
			tess.startDrawingQuads();
			tess.setColorOpaque_F(0.88F, 0.14F, 0.12F);
			tess.setNormal(0.0F, 0.0F, dir);
			double nw = gSize * 0.13D;
			tess.addVertex(-nw, -gSize * 0.12D, 0.0D);
			tess.addVertex(nw, -gSize * 0.12D, 0.0D);
			tess.addVertex(0.0D, gSize * 0.72D, 0.0D);
			tess.addVertex(-0.001D, gSize * 0.72D, 0.0D);
			tess.draw();
			GL11.glEnable(GL11.GL_TEXTURE_2D);
			GL11.glPopMatrix();
		}

		// 散热百叶：若玩家在该位置安装了进/排汽接口则自动避让不绘制
		bindTexture(TEX_LOUVER);
		double ventW = Math.max(0.28D, Math.min(0.68D, outerR * 0.20D));
		double ventH = Math.max(0.40D, Math.min(1.25D, outerR * 0.38D));
		double ventX = Math.max(domeR + ventW * 0.65D + 0.14D, outerR * 0.52D);
		if(ventX + ventW * 0.5D < outerR - 0.22D) {
			double vz = zOut + dir * 0.015D;
			if(!isEndCapRectOccupiedByPort(core.portCoords, s, uSign,
					-ventX - ventW * 0.5D, -ventX + ventW * 0.5D, -ventH * 0.5D, ventH * 0.5D)) {
				drawQuadZ(tess, -ventX - ventW * 0.5D, -ventH * 0.5D, -ventX + ventW * 0.5D, ventH * 0.5D, vz, dir, 1.0F, 1.0F, 1.0F);
			}
			if(!isEndCapRectOccupiedByPort(core.portCoords, s, uSign,
					ventX - ventW * 0.5D, ventX + ventW * 0.5D, -ventH * 0.5D, ventH * 0.5D)) {
				drawQuadZ(tess, ventX - ventW * 0.5D, -ventH * 0.5D, ventX + ventW * 0.5D, ventH * 0.5D, vz, dir, 1.0F, 1.0F, 1.0F);
			}
		}

		// 对端（供电口端）顶部装饰导条：同样自动避让排汽接口
		if(!isStatorEnd) {
			bindTexture(TEX_FLANGE);
			double stripY = domeR + 0.24D;
			if(stripY + 0.16D < outerR - 0.24D) {
				double stripH = Math.min(0.40D, outerR - stripY - 0.24D);
				double sz0 = Math.min(zOut + dir * 0.004D, zOut + dir * 0.036D);
				double sz1 = Math.max(zOut + dir * 0.004D, zOut + dir * 0.036D);
				for(int k = -1; k <= 1; k++) {
					double sx = k * Math.max(0.36D, domeR * 0.62D);
					if(!isEndCapRectOccupiedByPort(core.portCoords, s, uSign,
							sx - 0.08D, sx + 0.08D, stripY, stripY + stripH)) {
						drawBoxScaledUV(tess, sx - 0.08D, stripY, sz0, sx + 0.08D, stripY + stripH, sz1, ar, ag, ab);
					}
				}
			}
		}
	}

	private void drawPortFittings(Tessellator tess, byte[] coords, int sMin, int sMax, int endR0, int endR1,
			double zBarrel0, double zBarrel1, int uSign) {
		if(coords == null || coords.length < 4) return;
		for(int i = 0; i + 3 < coords.length; i += 4) {
			int ps = coords[i];
			int pu = coords[i + 1];
			int pv = coords[i + 2];
			int pm = coords[i + 3];
			double px = uSign * pu;
			double py = pv;
			double pz = ps;

			float ar, ag, ab;
			if(pm == 0) { ar = 0.85F; ag = 0.58F; ab = 0.34F; }
			else if(pm == 1) { ar = 0.56F; ag = 0.60F; ab = 0.72F; }
			else { ar = 0.92F; ag = 0.74F; ab = 0.22F; }

			int rEnd = (ps == sMax) ? endR1 : endR0;
			double outerR = rEnd + 0.44D;
			if(Math.abs(pu) == rEnd && ps != sMin && ps != sMax) {
				double sideDir = (pu > 0 ? 1.0D : -1.0D) * uSign;
				double faceX = px + sideDir * 0.495D;
				double backX = faceX - sideDir * 0.10D;
				double innerX = Math.copySign(Math.max(0.15D, barrelXAtY(outerR, py) - 0.10D), sideDir);
				drawPortStubX(tess, faceX, backX, innerX, sideDir, py, pz, pm, ar, ag, ab);
			}
			if(Math.abs(pv) == rEnd && ps != sMin && ps != sMax) {
				double sideDir = pv > 0 ? 1.0D : -1.0D;
				double faceY = py + sideDir * 0.495D;
				double backY = faceY - sideDir * 0.10D;
				double innerY = Math.copySign(Math.max(0.15D, barrelXAtY(outerR, px) - 0.10D), sideDir);
				drawPortStubY(tess, px, faceY, backY, innerY, sideDir, pz, pm, ar, ag, ab);
			}
			if(ps == sMin || ps == sMax) {
				double endDir = (ps == sMax) ? 1.0D : -1.0D;
				double faceZ = pz + endDir * 0.495D;
				double backZ = faceZ - endDir * 0.10D;
				double innerZ = (ps == sMax) ? zBarrel1 - 0.06D : zBarrel0 + 0.06D;
				drawPortStubZ(tess, px, py, faceZ, backZ, innerZ, endDir, pm, ar, ag, ab);
			}
		}
	}

	private void drawPortStubX(Tessellator tess, double faceX, double backX, double innerX, double dir,
			double cy, double cz, int pm, float ar, float ag, float ab) {
		bindTexture(TEX_FLANGE);
		double f = pm == 2 ? 0.24D : 0.30D;
		float bc = pm == 2 ? 0.56F : 1.00F;
		drawBoxScaledUV(tess, Math.min(backX, faceX), cy - f, cz - f, Math.max(backX, faceX), cy + f, cz + f, bc, bc, bc);
		if((dir > 0 && innerX < backX) || (dir < 0 && innerX > backX)) {
			double p = pm == 2 ? 0.16D : 0.20D;
			drawBoxScaledUV(tess, Math.min(innerX, backX), cy - p, cz - p, Math.max(innerX, backX), cy + p, cz + p, ar, ag, ab);
		}
		bindTexture(pm == 2 ? TEX_PORT_POWER : TEX_PORT_FLUID);
		drawPortFaceX(tess, faceX + dir * 0.004D, dir, cy, cz, f);
	}

	private void drawPortStubY(Tessellator tess, double cx, double faceY, double backY, double innerY, double dir,
			double cz, int pm, float ar, float ag, float ab) {
		bindTexture(TEX_FLANGE);
		double f = pm == 2 ? 0.24D : 0.30D;
		float bc = pm == 2 ? 0.56F : 1.00F;
		drawBoxScaledUV(tess, cx - f, Math.min(backY, faceY), cz - f, cx + f, Math.max(backY, faceY), cz + f, bc, bc, bc);
		if((dir > 0 && innerY < backY) || (dir < 0 && innerY > backY)) {
			double p = pm == 2 ? 0.16D : 0.20D;
			drawBoxScaledUV(tess, cx - p, Math.min(innerY, backY), cz - p, cx + p, Math.max(innerY, backY), cz + p, ar, ag, ab);
		}
		bindTexture(pm == 2 ? TEX_PORT_POWER : TEX_PORT_FLUID);
		drawPortFaceY(tess, cx, faceY + dir * 0.004D, dir, cz, f);
	}

	private void drawPortStubZ(Tessellator tess, double cx, double cy, double faceZ, double backZ, double innerZ, double dir,
			int pm, float ar, float ag, float ab) {
		bindTexture(TEX_FLANGE);
		double f = pm == 2 ? 0.24D : 0.30D;
		float bc = pm == 2 ? 0.56F : 1.00F;
		drawBoxScaledUV(tess, cx - f, cy - f, Math.min(backZ, faceZ), cx + f, cy + f, Math.max(backZ, faceZ), bc, bc, bc);
		if((dir > 0 && innerZ < backZ) || (dir < 0 && innerZ > backZ)) {
			double p = pm == 2 ? 0.16D : 0.20D;
			drawBoxScaledUV(tess, cx - p, cy - p, Math.min(innerZ, backZ), cx + p, cy + p, Math.max(innerZ, backZ), ar, ag, ab);
		}
		bindTexture(pm == 2 ? TEX_PORT_POWER : TEX_PORT_FLUID);
		drawQuadZ(tess, cx - f, cy - f, cx + f, cy + f, faceZ + dir * 0.004D, dir, 1.0F, 1.0F, 1.0F);
	}

	private void drawPortFaceX(Tessellator tess, double x, double nx, double cy, double cz, double s) {
		tess.startDrawingQuads();
		tess.setColorOpaque_F(1.0F, 1.0F, 1.0F);
		tess.setNormal((float) nx, 0.0F, 0.0F);
		tess.addVertexWithUV(x, cy - s, cz - s, 0.0D, 1.0D);
		tess.addVertexWithUV(x, cy + s, cz - s, 0.0D, 0.0D);
		tess.addVertexWithUV(x, cy + s, cz + s, 1.0D, 0.0D);
		tess.addVertexWithUV(x, cy - s, cz + s, 1.0D, 1.0D);
		tess.draw();
	}

	private void drawPortFaceY(Tessellator tess, double cx, double y, double ny, double cz, double s) {
		tess.startDrawingQuads();
		tess.setColorOpaque_F(1.0F, 1.0F, 1.0F);
		tess.setNormal(0.0F, (float) ny, 0.0F);
		tess.addVertexWithUV(cx - s, y, cz - s, 0.0D, 0.0D);
		tess.addVertexWithUV(cx + s, y, cz - s, 1.0D, 0.0D);
		tess.addVertexWithUV(cx + s, y, cz + s, 1.0D, 1.0D);
		tess.addVertexWithUV(cx - s, y, cz + s, 0.0D, 1.0D);
		tess.draw();
	}

	/** 逐层真实叶片半径与材质渲染（满铺时紧贴对应截面内壁，留约 0.05 格叶顶间隙；欠铺时按比例缩小直观呈现叶顶漏汽）。 */
	private void drawInteriorRotor(Tessellator tess, byte[] mats, byte[] bladeRs, int[] sliceRs,
			double[] outerRs, double[] innerRs, int innerMinS, int sliceCount, double shaftR, double hubR, float angle) {
		bindTexture(TEX_FLANGE);
		for(int sIdx = 0; sIdx < sliceCount - 1; sIdx++) {
			int matA = (mats != null && sIdx < mats.length) ? mats[sIdx] : -1;
			int matB = (mats != null && sIdx + 1 < mats.length) ? mats[sIdx + 1] : -1;
			if(matA >= 0 && matB >= 0) {
				double vz = innerMinS + sIdx + 0.50D;
				drawOuterRib(tess, shaftR * 1.05D, hubR * 1.15D, vz - 0.06D, vz + 0.06D, 20, -1.0e6D, null, 0, 20, false);
			}
		}

		GL11.glPushMatrix();
		GL11.glRotatef(angle, 0.0F, 0.0F, 1.0F);

		GL11.glShadeModel(GL11.GL_SMOOTH);
		double shaftZ0 = innerMinS - 0.52D;
		double shaftZ1 = innerMinS + sliceCount - 0.48D;
		drawTaperedCylinder(tess, shaftR, shaftR, shaftZ0, shaftZ1, 20, 0.60F, 0.62F, 0.66F);
		drawTaperedCylinder(tess, shaftR * 1.24D, shaftR * 1.24D, shaftZ0, shaftZ0 + 0.14D, 20, 0.46F, 0.48F, 0.52F);
		drawTaperedCylinder(tess, shaftR * 1.24D, shaftR * 1.24D, shaftZ1 - 0.14D, shaftZ1, 20, 0.46F, 0.48F, 0.52F);

		for(int sIdx = 0; sIdx < sliceCount; sIdx++) {
			int mat = (mats != null && sIdx < mats.length) ? mats[sIdx] : -1;
			int maxBladeR = Math.max(0, sliceRs[sIdx] - 1);
			int bR = (bladeRs != null && sIdx < bladeRs.length) ? bladeRs[sIdx] : maxBladeR;
			if(mat < 0 || mat >= BLADE_RGB.length || bR < 0) continue; // 纯空腔层保留光滑主轴

			int s = innerMinS + sIdx;
			int rgb = BLADE_RGB[mat];
			float br = ((rgb >> 16) & 0xFF) / 255.0F;
			float bg = ((rgb >> 8) & 0xFF) / 255.0F;
			float bb = (rgb & 0xFF) / 255.0F;

			// 满铺叶片叶尖直接贴合本层真实内壁半径（保留 0.05~0.18 格防穿壳安全余量，覆盖 3×3 的 1×1 叶片乃至 15×15 全尺寸）
			double fullTipR = Math.min(innerRs[sIdx] - 0.05D, outerRs[sIdx] - 0.18D);
			double stageMaxR;
			if(bR >= maxBladeR) {
				stageMaxR = fullTipR;
			} else {
				double fillFrac = (double) (bR + 1) / (double) (maxBladeR + 1);
				stageMaxR = Math.max(hubR + 0.24D, fullTipR * fillFrac);
			}
			double rLocalHub = Math.max(hubR, Math.min(stageMaxR * 0.44D, shaftR * 1.65D + stageMaxR * 0.14D));
			int bladeCount = Math.max(14, Math.min(36, (int) Math.round(stageMaxR * 8.5D + 4.0D)));

			GL11.glPushMatrix();
			GL11.glRotatef((sIdx * 17.0F) % 360.0F, 0.0F, 0.0F, 1.0F);

			bindTexture(TEX_FLANGE);
			GL11.glShadeModel(GL11.GL_SMOOTH);
			drawTaperedCylinder(tess, rLocalHub * 0.90D, rLocalHub * 0.90D, s - 0.30D, s + 0.30D, 20, br * 0.66F, bg * 0.66F, bb * 0.66F);
			drawTaperedCylinder(tess, rLocalHub, rLocalHub, s - 0.22D, s + 0.22D, 20, br * 0.84F, bg * 0.84F, bb * 0.84F);

			GL11.glShadeModel(GL11.GL_FLAT);
			bindTexture(TEX_BLADE);
			double rRoot = rLocalHub * 0.92D;
			double rTip = Math.max(rRoot + 0.16D, stageMaxR);
			double rMid = rRoot + (rTip - rRoot) * 0.55D;

			double cScale = stageMaxR < 0.85D ? 0.72D : 1.0D;
			double cRoot = 0.30D * cScale;
			double cMid  = 0.38D * cScale;
			double cTip  = 0.36D * cScale;

			double tRoot = Math.toRadians(24.0D);
			double tMid  = Math.toRadians(42.0D);
			double tTip  = Math.toRadians(56.0D);
			double thick = Math.max(0.022D, Math.min(0.048D, (rTip - rRoot) * 0.036D));

			for(int b = 0; b < bladeCount; b++) {
				double ang = (b * 2.0D * Math.PI) / bladeCount;
				GL11.glPushMatrix();
				GL11.glRotated(Math.toDegrees(ang), 0.0D, 0.0D, 1.0D);
				tess.startDrawingQuads();
				drawTexturedAirfoilSpan(tess, s, rRoot, rMid, cRoot, cMid, tRoot, tMid, thick, 0.0D, 0.55D, br, bg, bb);
				drawTexturedAirfoilSpan(tess, s, rMid, rTip, cMid, cTip, tMid, tTip, thick * 0.78D, 0.55D, 1.0D, br, bg, bb);
				tess.draw();
				GL11.glPopMatrix();
			}

			GL11.glPopMatrix();
		}

		GL11.glPopMatrix();
	}

	private void drawTexturedAirfoilSpan(Tessellator tess, double zC, double r0, double r1,
			double c0, double c1, double t0, double t1, double halfThick, double v0, double v1,
			float cr, float cg, float cb) {
		double s0 = Math.sin(t0), co0 = Math.cos(t0);
		double s1 = Math.sin(t1), co1 = Math.cos(t1);

		double l0x = -c0 * s0, l0z = zC - c0 * co0;
		double tr0x =  c0 * s0, tr0z = zC + c0 * co0;
		double l1x = -c1 * s1, l1z = zC - c1 * co1;
		double tr1x =  c1 * s1, tr1z = zC + c1 * co1;

		double n0x = co0, n0z = -s0;
		double n1x = co1, n1z = -s1;

		tess.setColorOpaque_F(cr, cg, cb);
		tess.setNormal((float) ((n0x + n1x) * 0.5D), 0.0F, (float) ((n0z + n1z) * 0.5D));
		tess.addVertexWithUV(l0x + n0x * halfThick, r0, l0z + n0z * halfThick, 0.0D, v0);
		tess.addVertexWithUV(tr0x + n0x * halfThick, r0, tr0z + n0z * halfThick, 1.0D, v0);
		tess.addVertexWithUV(tr1x + n1x * halfThick, r1, tr1z + n1z * halfThick, 1.0D, v1);
		tess.addVertexWithUV(l1x + n1x * halfThick, r1, l1z + n1z * halfThick, 0.0D, v1);

		tess.setColorOpaque_F(cr * 0.82F, cg * 0.82F, cb * 0.82F);
		tess.setNormal((float) (-(n0x + n1x) * 0.5D), 0.0F, (float) (-(n0z + n1z) * 0.5D));
		tess.addVertexWithUV(tr0x - n0x * halfThick, r0, tr0z - n0z * halfThick, 1.0D, v0);
		tess.addVertexWithUV(l0x - n0x * halfThick, r0, l0z - n0z * halfThick, 0.0D, v0);
		tess.addVertexWithUV(l1x - n1x * halfThick, r1, l1z - n1z * halfThick, 0.0D, v1);
		tess.addVertexWithUV(tr1x - n1x * halfThick, r1, tr1z - n1z * halfThick, 1.0D, v1);

		tess.setColorOpaque_F(Math.min(1.0F, cr * 1.12F), Math.min(1.0F, cg * 1.12F), Math.min(1.0F, cb * 1.12F));
		tess.setNormal((float) -s0, 0.0F, (float) -co0);
		tess.addVertexWithUV(l0x - n0x * halfThick, r0, l0z - n0z * halfThick, 0.05D, v0);
		tess.addVertexWithUV(l0x + n0x * halfThick, r0, l0z + n0z * halfThick, 0.12D, v0);
		tess.addVertexWithUV(l1x + n1x * halfThick, r1, l1z + n1z * halfThick, 0.12D, v1);
		tess.addVertexWithUV(l1x - n1x * halfThick, r1, l1z - n1z * halfThick, 0.05D, v1);

		tess.setColorOpaque_F(cr * 0.68F, cg * 0.68F, cb * 0.68F);
		tess.setNormal((float) s0, 0.0F, (float) co0);
		tess.addVertexWithUV(tr0x + n0x * halfThick, r0, tr0z + n0z * halfThick, 0.90D, v0);
		tess.addVertexWithUV(tr0x - n0x * halfThick, r0, tr0z - n0z * halfThick, 0.98D, v0);
		tess.addVertexWithUV(tr1x - n1x * halfThick, r1, tr1z - n1z * halfThick, 0.98D, v1);
		tess.addVertexWithUV(tr1x + n1x * halfThick, r1, tr1z + n1z * halfThick, 0.90D, v1);
	}

	private void drawTaperedCylinder(Tessellator tess, double r0, double r1, double z0, double z1,
			int segs, float cr, float cg, float cb) {
		double step = (2.0D * Math.PI) / segs;
		double zSpan = Math.max(0.1D, Math.abs(z1 - z0));
		int circTiles = Math.max(2, (int) Math.round(2.0D * Math.PI * Math.max(r0, r1)));
		tess.startDrawingQuads();
		tess.setColorOpaque_F(cr, cg, cb);
		for(int i = 0; i < segs; i++) {
			double a0 = i * step, a1 = (i + 1) * step;
			double c0 = Math.cos(a0), s0 = Math.sin(a0);
			double c1 = Math.cos(a1), s1 = Math.sin(a1);
			double u0 = (i / (double) segs) * circTiles;
			double u1 = ((i + 1) / (double) segs) * circTiles;
			tess.setNormal((float) c0, (float) s0, 0.0F);
			tess.addVertexWithUV(c0 * r0, s0 * r0, z0, u0, 0.0D);
			tess.addVertexWithUV(c0 * r1, s0 * r1, z1, u0, zSpan);
			tess.setNormal((float) c1, (float) s1, 0.0F);
			tess.addVertexWithUV(c1 * r1, s1 * r1, z1, u1, zSpan);
			tess.addVertexWithUV(c1 * r0, s1 * r0, z0, u1, 0.0D);
		}
		tess.draw();
	}

	private void drawCapDisc(Tessellator tess, double rad, double z, double nz, int segs, float cr, float cg, float cb) {
		double step = (2.0D * Math.PI) / segs;
		tess.startDrawing(GL11.GL_TRIANGLES);
		tess.setColorOpaque_F(cr, cg, cb);
		tess.setNormal(0.0F, 0.0F, (float) nz);
		for(int i = 0; i < segs; i++) {
			double a0 = i * step, a1 = (i + 1) * step;
			double c0 = Math.cos(a0), s0 = Math.sin(a0);
			double c1 = Math.cos(a1), s1 = Math.sin(a1);
			tess.addVertexWithUV(0.0D, 0.0D, z, 0.5D, 0.5D);
			tess.addVertexWithUV(c0 * rad, s0 * rad, z, 0.5D + c0 * rad, 0.5D + s0 * rad);
			tess.addVertexWithUV(c1 * rad, s1 * rad, z, 0.5D + c1 * rad, 0.5D + s1 * rad);
		}
		tess.draw();
	}

	private void drawQuadZ(Tessellator tess, double x0, double y0, double x1, double y1, double z, double nz,
			float cr, float cg, float cb) {
		tess.startDrawingQuads();
		tess.setColorOpaque_F(cr, cg, cb);
		tess.setNormal(0.0F, 0.0F, (float) nz);
		tess.addVertexWithUV(x0, y0, z, 0.0D, 1.0D);
		tess.addVertexWithUV(x1, y0, z, 1.0D, 1.0D);
		tess.addVertexWithUV(x1, y1, z, 1.0D, 0.0D);
		tess.addVertexWithUV(x0, y1, z, 0.0D, 0.0D);
		tess.draw();
	}

	private void drawBoxScaledUV(Tessellator tess, double x0, double y0, double z0,
			double x1, double y1, double z1, float cr, float cg, float cb) {
		double dx = Math.max(0.05D, x1 - x0);
		double dy = Math.max(0.05D, y1 - y0);
		double dz = Math.max(0.05D, z1 - z0);
		tess.startDrawingQuads();
		tess.setColorOpaque_F(cr, cg, cb);
		tess.setNormal(0.0F, -1.0F, 0.0F);
		tess.addVertexWithUV(x0, y0, z0, 0, 0); tess.addVertexWithUV(x1, y0, z0, dx, 0);
		tess.addVertexWithUV(x1, y0, z1, dx, dz); tess.addVertexWithUV(x0, y0, z1, 0, dz);
		tess.setNormal(0.0F, 1.0F, 0.0F);
		tess.addVertexWithUV(x0, y1, z1, 0, dz); tess.addVertexWithUV(x1, y1, z1, dx, dz);
		tess.addVertexWithUV(x1, y1, z0, dx, 0); tess.addVertexWithUV(x0, y1, z0, 0, 0);
		tess.setNormal(0.0F, 0.0F, -1.0F);
		tess.addVertexWithUV(x0, y0, z0, 0, 0); tess.addVertexWithUV(x0, y1, z0, 0, dy);
		tess.addVertexWithUV(x1, y1, z0, dx, dy); tess.addVertexWithUV(x1, y0, z0, dx, 0);
		tess.setNormal(0.0F, 0.0F, 1.0F);
		tess.addVertexWithUV(x1, y0, z1, dx, 0); tess.addVertexWithUV(x1, y1, z1, dx, dy);
		tess.addVertexWithUV(x0, y1, z1, 0, dy); tess.addVertexWithUV(x0, y0, z1, 0, 0);
		tess.setNormal(-1.0F, 0.0F, 0.0F);
		tess.addVertexWithUV(x0, y0, z1, 0, 0); tess.addVertexWithUV(x0, y1, z1, 0, dy);
		tess.addVertexWithUV(x0, y1, z0, dz, dy); tess.addVertexWithUV(x0, y0, z0, dz, 0);
		tess.setNormal(1.0F, 0.0F, 0.0F);
		tess.addVertexWithUV(x1, y0, z0, 0, 0); tess.addVertexWithUV(x1, y1, z0, 0, dy);
		tess.addVertexWithUV(x1, y1, z1, dz, dy); tess.addVertexWithUV(x1, y0, z1, dz, 0);
		tess.draw();
	}
}
