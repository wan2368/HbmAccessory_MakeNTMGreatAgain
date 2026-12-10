package com.makentmgreatagain.client;

import org.lwjgl.opengl.GL11;

import com.makentmgreatagain.blocks.distill.BlockDistillCore;
import com.makentmgreatagain.blocks.distill.BlockDistillShellCore;
import com.makentmgreatagain.blocks.distill.DistillCoreType;

import cpw.mods.fml.client.registry.ISimpleBlockRenderingHandler;
import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import net.minecraft.block.Block;
import net.minecraft.client.renderer.RenderBlocks;
import net.minecraft.client.renderer.Tessellator;
import net.minecraft.util.IIcon;
import net.minecraft.world.IBlockAccess;

/**
 * 模块化精馏塔 6 种内部构件的 3D 镂空工业模型渲染器（ISBRH 区块烘焙，零 TESR 性能开销）：
 * <ul>
 *   <li>严格拆分全部子几何体，消除所有共面重叠与 Z-fighting 闪烁；</li>
 *   <li>支持六方向同类构件连接（联箱、筛板、散热翅片、铜网催化床、铅滤箍带与抽气汇流管自动横向/纵向无缝贯通），
 *       成片摆放时自然组合为一体化的塔内化工总成。</li>
 * </ul>
 */
@SideOnly(Side.CLIENT)
public class RenderDistillCore implements ISimpleBlockRenderingHandler {

	private static final double P = 1.0D / 16.0D;

	@Override
	public int getRenderId() {
		return BlockDistillShellCore.RENDER_ID;
	}

	@Override
	public boolean shouldRender3DInInventory(int modelId) {
		return true;
	}

	private static int resolveCoreMeta(Block block, int meta) {
		if(block instanceof BlockDistillCore) {
			return ((BlockDistillCore) block).coreType.meta;
		}
		if(block instanceof BlockDistillShellCore) {
			return Math.max(0, Math.min(DistillCoreType.values().length - 1, meta));
		}
		return -1;
	}

	private static boolean isSameCore(IBlockAccess world, int x, int y, int z, int targetCoreMeta) {
		if(world == null) return false;
		Block nb = world.getBlock(x, y, z);
		int m = resolveCoreMeta(nb, world.getBlockMetadata(x, y, z));
		return m == targetCoreMeta;
	}

	@Override
	public void renderInventoryBlock(Block block, int metadata, int modelId, RenderBlocks renderer) {
		int coreMeta = resolveCoreMeta(block, metadata);
		if(coreMeta < 0) coreMeta = 0;
		GL11.glPushMatrix();
		GL11.glTranslatef(-0.5F, -0.5F, -0.5F);
		renderCoreModel(block, coreMeta, 0, 0, 0, renderer, true,
				false, false, false, false, false, false);
		GL11.glPopMatrix();
		renderer.clearOverrideBlockTexture();
		renderer.setRenderBounds(0.0D, 0.0D, 0.0D, 1.0D, 1.0D, 1.0D);
	}

	@Override
	public boolean renderWorldBlock(IBlockAccess world, int x, int y, int z, Block block,
			int modelId, RenderBlocks renderer) {
		int meta = world.getBlockMetadata(x, y, z);
		int coreMeta = resolveCoreMeta(block, meta);
		if(coreMeta < 0) coreMeta = 0;

		boolean connN = isSameCore(world, x, y, z - 1, coreMeta);
		boolean connS = isSameCore(world, x, y, z + 1, coreMeta);
		boolean connW = isSameCore(world, x - 1, y, z, coreMeta);
		boolean connE = isSameCore(world, x + 1, y, z, coreMeta);
		boolean connUp = isSameCore(world, x, y + 1, z, coreMeta);
		boolean connDown = isSameCore(world, x, y - 1, z, coreMeta);

		renderCoreModel(block, coreMeta, x, y, z, renderer, false,
				connN, connS, connW, connE, connUp, connDown);
		renderer.clearOverrideBlockTexture();
		renderer.setRenderBounds(0.0D, 0.0D, 0.0D, 1.0D, 1.0D, 1.0D);
		return true;
	}

	private static void renderBox(Block block, int x, int y, int z, RenderBlocks r, boolean inv,
			double x0, double y0, double z0, double x1, double y1, double z1, IIcon icon) {
		if(x1 <= x0 || y1 <= y0 || z1 <= z0) return;
		if(icon == null) icon = block.getBlockTextureFromSide(0);
		r.setRenderBounds(x0 * P, y0 * P, z0 * P, x1 * P, y1 * P, z1 * P);
		if(inv) {
			Tessellator tess = Tessellator.instance;
			tess.startDrawingQuads();
			tess.setNormal(0.0F, -1.0F, 0.0F);
			r.renderFaceYNeg(block, 0.0D, 0.0D, 0.0D, icon);
			tess.setNormal(0.0F, 1.0F, 0.0F);
			r.renderFaceYPos(block, 0.0D, 0.0D, 0.0D, icon);
			tess.setNormal(0.0F, 0.0F, -1.0F);
			r.renderFaceZNeg(block, 0.0D, 0.0D, 0.0D, icon);
			tess.setNormal(0.0F, 0.0F, 1.0F);
			r.renderFaceZPos(block, 0.0D, 0.0D, 0.0D, icon);
			tess.setNormal(-1.0F, 0.0F, 0.0F);
			r.renderFaceXNeg(block, 0.0D, 0.0D, 0.0D, icon);
			tess.setNormal(1.0F, 0.0F, 0.0F);
			r.renderFaceXPos(block, 0.0D, 0.0D, 0.0D, icon);
			tess.draw();
		} else {
			r.setOverrideBlockTexture(icon);
			r.renderStandardBlock(block, x, y, z);
		}
	}

	/** 绘制一段非重叠八角阶梯铅滤筒（中芯 + 四侧贴片，严格不重叠）。 */
	private static void renderOctaLeadBand(Block block, int x, int y, int z, RenderBlocks r, boolean inv,
			double yA, double yB, IIcon lead) {
		renderBox(block, x, y, z, r, inv,  4,   yA,  4,   12,   yB, 12,   lead);
		renderBox(block, x, y, z, r, inv,  2.5, yA,  4,    4,   yB, 12,   lead);
		renderBox(block, x, y, z, r, inv, 12,   yA,  4,   13.5, yB, 12,   lead);
		renderBox(block, x, y, z, r, inv,  4,   yA,  2.5, 12,   yB,  4,   lead);
		renderBox(block, x, y, z, r, inv,  4,   yA, 12,   12,   yB, 13.5, lead);
	}

	/** 绘制 4 根冷凝立管的某一段垂直区间（与散热翅片严格错开，零重叠）。 */
	private static void renderCondenserTubes(Block block, int x, int y, int z, RenderBlocks r, boolean inv,
			double yA, double yB, IIcon tube) {
		renderBox(block, x, y, z, r, inv,  2.5, yA,  2.5,  5.5, yB,  5.5, tube);
		renderBox(block, x, y, z, r, inv, 10.5, yA,  2.5, 13.5, yB,  5.5, tube);
		renderBox(block, x, y, z, r, inv,  2.5, yA, 10.5,  5.5, yB, 13.5, tube);
		renderBox(block, x, y, z, r, inv, 10.5, yA, 10.5, 13.5, yB, 13.5, tube);
	}

	private static void renderCoreModel(Block block, int coreMeta, int x, int y, int z, RenderBlocks r, boolean inv,
			boolean connN, boolean connS, boolean connW, boolean connE, boolean connUp, boolean connDown) {
		IIcon steelLight = BlockDistillShellCore.texSteelLight;
		IIcon steelBase  = BlockDistillShellCore.texSteelBase;
		IIcon steelDark  = BlockDistillShellCore.texSteelDark;
		IIcon copper     = BlockDistillShellCore.texCopper;
		IIcon copperCoil = BlockDistillShellCore.texCopperCoil;
		IIcon copperMesh = BlockDistillShellCore.texCopperMesh;
		IIcon lead       = BlockDistillShellCore.texLead;
		IIcon leadFilter = BlockDistillShellCore.texLeadFilter;
		IIcon condCyan   = BlockDistillShellCore.texCondCyan;
		IIcon condTube   = BlockDistillShellCore.texCondTube;
		IIcon trayDeck   = BlockDistillShellCore.texTrayDeck;
		IIcon vacFace    = BlockDistillShellCore.texVacFace;

		switch(coreMeta) {
		case 0: { // REBOILER — 联箱横向贯通 + 4 根纵向贯通铜管 + 无重叠支撑拉筋与汇流管
			double x0 = connW ? 0 : 1, x1 = connE ? 16 : 15;
			double z0 = connN ? 0 : 1, z1 = connS ? 16 : 15;
			double yBot = connDown ? 0 : 2.5;
			double yTop = connUp ? 16 : 13.5;

			if(!connDown) renderBox(block, x, y, z, r, inv, x0, 0, z0, x1, 2.5, z1, steelDark);
			if(!connUp)   renderBox(block, x, y, z, r, inv, x0, 13.5, z0, x1, 16, z1, steelBase);

			// 4 根独立立体铜加热管
			renderBox(block, x, y, z, r, inv,  2, yBot,  2,  6, yTop,  6, copper);
			renderBox(block, x, y, z, r, inv, 10, yBot,  2, 14, yTop,  6, copper);
			renderBox(block, x, y, z, r, inv,  2, yBot, 10,  6, yTop, 14, copper);
			renderBox(block, x, y, z, r, inv, 10, yBot, 10, 14, yTop, 14, copper);

			// 中央红铜热核（严格落在 6.5..9.5，与四周铜管与拉筋零重叠）
			renderBox(block, x, y, z, r, inv,  6.5, 6.5, 6.5, 9.5, 9.5, 9.5, copperCoil);
			// 四道管间支撑拉筋（只跨越 6..10 间隙，不穿透铜管与热核）
			renderBox(block, x, y, z, r, inv,  6, 7.5,  3.5, 10, 8.5,  4.5, steelDark);
			renderBox(block, x, y, z, r, inv,  6, 7.5, 11.5, 10, 8.5, 12.5, steelDark);
			renderBox(block, x, y, z, r, inv,  3.5, 7.5, 6,  4.5, 8.5, 10, steelDark);
			renderBox(block, x, y, z, r, inv, 11.5, 7.5, 6, 12.5, 8.5, 10, steelDark);

			// 横向同类再沸器联管（将相邻再沸器熔合为整片多管锅炉组）
			if(connW) {
				renderBox(block, x, y, z, r, inv, 0, 7,  3, 2, 9,  5, copperCoil);
				renderBox(block, x, y, z, r, inv, 0, 7, 11, 2, 9, 13, copperCoil);
			}
			if(connE) {
				renderBox(block, x, y, z, r, inv, 14, 7,  3, 16, 9,  5, copperCoil);
				renderBox(block, x, y, z, r, inv, 14, 7, 11, 16, 9, 13, copperCoil);
			}
			if(connN) {
				renderBox(block, x, y, z, r, inv,  3, 7, 0,  5, 9, 2, copperCoil);
				renderBox(block, x, y, z, r, inv, 11, 7, 0, 13, 9, 2, copperCoil);
			}
			if(connS) {
				renderBox(block, x, y, z, r, inv,  3, 7, 14,  5, 9, 16, copperCoil);
				renderBox(block, x, y, z, r, inv, 11, 7, 14, 13, 9, 16, copperCoil);
			}
			break;
		}

		case 1: { // TRAY — 筛板横向连成整块大塔盘 + 仅外角留立柱（分段零重叠）+ 泡罩帽 + 贯穿降液管
			double x0 = connW ? 0 : 1, x1 = connE ? 16 : 15;
			double z0 = connN ? 0 : 1, z1 = connS ? 16 : 15;

			// 上下两层水平筛板（相邻塔盘无缝拼接成大面积整盘）
			renderBox(block, x, y, z, r, inv, x0,  3,   z0, x1,  4.5, z1, trayDeck);
			renderBox(block, x, y, z, r, inv, x0, 11,   z0, x1, 12.5, z1, trayDeck);

			// 仅在真正外角保留角拉杆，且在塔板间严格分段避免重叠闪烁
			double[][] corners = new double[][] {
				{ (!connN && !connW) ? 1 : 0,  1,    1    },
				{ (!connN && !connE) ? 1 : 0, 13.5,  1    },
				{ (!connS && !connW) ? 1 : 0,  1,   13.5  },
				{ (!connS && !connE) ? 1 : 0, 13.5, 13.5  }
			};
			for(int i = 0; i < corners.length; i++) {
				if(corners[i][0] > 0.5D) {
					double cx = corners[i][1], cz = corners[i][2];
					renderBox(block, x, y, z, r, inv, cx,  0,   cz, cx + 1.5,  3,   cz + 1.5, steelBase);
					renderBox(block, x, y, z, r, inv, cx,  4.5, cz, cx + 1.5, 11,   cz + 1.5, steelBase);
					renderBox(block, x, y, z, r, inv, cx, 12.5, cz, cx + 1.5, 16,   cz + 1.5, steelBase);
				}
			}

			// 下层 4 枚立体泡罩帽
			renderBox(block, x, y, z, r, inv,  3.5,  4.5,  3.5,  6.5,  6.2,  6.5, steelLight);
			renderBox(block, x, y, z, r, inv,  9.5,  4.5,  3.5, 12.5,  6.2,  6.5, steelLight);
			renderBox(block, x, y, z, r, inv,  3.5,  4.5,  9.5,  6.5,  6.2, 12.5, steelLight);
			renderBox(block, x, y, z, r, inv,  9.5,  4.5,  9.5, 12.5,  6.2, 12.5, steelLight);
			// 上层 4 枚立体泡罩帽
			renderBox(block, x, y, z, r, inv,  3.5, 12.5,  3.5,  6.5, 14.2,  6.5, steelLight);
			renderBox(block, x, y, z, r, inv,  9.5, 12.5,  3.5, 12.5, 14.2,  6.5, steelLight);
			renderBox(block, x, y, z, r, inv,  3.5, 12.5,  9.5,  6.5, 14.2, 12.5, steelLight);
			renderBox(block, x, y, z, r, inv,  9.5, 12.5,  9.5, 12.5, 14.2, 12.5, steelLight);

			// 中央降液回流管（上下连贯，严格不穿透筛板）
			renderBox(block, x, y, z, r, inv, 7, 4.5, 7, 9, 11, 9, steelDark);
			if(connDown) renderBox(block, x, y, z, r, inv, 7, 0,    7, 9, 3,  9, steelDark);
			if(connUp)   renderBox(block, x, y, z, r, inv, 7, 12.5, 7, 9, 16, 9, steelDark);
			break;
		}

		case 2: { // COPPER_PACKING — 端环与催化翼横纵无缝衔接 + 严格非重叠角柱与十字翼
			double x0 = connW ? 0 : 0.5, x1 = connE ? 16 : 15.5;
			double z0 = connN ? 0 : 0.5, z1 = connS ? 16 : 15.5;
			double yBot = connDown ? 0 : 1.5;
			double yTop = connUp ? 16 : 14.5;

			if(!connDown) renderBox(block, x, y, z, r, inv, x0, 0, z0, x1, 1.5, z1, steelBase);
			if(!connUp)   renderBox(block, x, y, z, r, inv, x0, 14.5, z0, x1, 16, z1, steelBase);

			// 仅外角保留立柱（严格介于 yBot..yTop，零重叠）
			if(!connN && !connW) renderBox(block, x, y, z, r, inv,  0.5, yBot,  0.5,  2,   yTop,  2,   steelDark);
			if(!connN && !connE) renderBox(block, x, y, z, r, inv, 14,   yBot,  0.5, 15.5, yTop,  2,   steelDark);
			if(!connS && !connW) renderBox(block, x, y, z, r, inv,  0.5, yBot, 14,    2,   yTop, 15.5, steelDark);
			if(!connS && !connE) renderBox(block, x, y, z, r, inv, 14,   yBot, 14,   15.5, yTop, 15.5, steelDark);

			// 中央铜网柱芯
			renderBox(block, x, y, z, r, inv, 3, yBot, 3, 13, yTop, 13, copperMesh);

			// 四向非重叠催化折流翼（相邻时向外延展至 0/16 与邻居合为整片催化床）
			double wy0 = yBot + (connDown ? 0 : 0.5);
			double wy1 = yTop - (connUp ? 0 : 0.5);
			renderBox(block, x, y, z, r, inv, connW ? 0 : 1.5, wy0, 6.5,  3,               wy1, 9.5, copper);
			renderBox(block, x, y, z, r, inv, 13,              wy0, 6.5, connE ? 16 : 14.5, wy1, 9.5, copper);
			renderBox(block, x, y, z, r, inv, 6.5, wy0, connN ? 0 : 1.5,  9.5, wy1,  3,               copper);
			renderBox(block, x, y, z, r, inv, 6.5, wy0, 13,               9.5, wy1, connS ? 16 : 14.5, copper);
			break;
		}

		case 3: { // LEAD_PACKING — 三段式无重叠八角铅筒 + 横向贯通双箍带 + 纵向贯通滤筒
			double yBot = connDown ? 0 : 1;
			double yTop = connUp ? 16 : 15;
			double sx0 = connW ? 0 : 2, sx1 = connE ? 16 : 14;
			double sz0 = connN ? 0 : 2, sz1 = connS ? 16 : 14;

			if(!connDown) renderBox(block, x, y, z, r, inv, 4.5,  0, 4.5, 11.5,  1, 11.5, leadFilter);
			if(!connUp)   renderBox(block, x, y, z, r, inv, 4.5, 15, 4.5, 11.5, 16, 11.5, leadFilter);

			// 铅筒在双箍带 (4..5.5, 10.5..12) 之间严格切分为三段，零重叠！
			renderOctaLeadBand(block, x, y, z, r, inv, yBot,  4.0,  lead);
			renderOctaLeadBand(block, x, y, z, r, inv,  5.5, 10.5,  lead);
			renderOctaLeadBand(block, x, y, z, r, inv, 12.0,  yTop, lead);

			// 双道横向贯通重钢箍带
			renderBox(block, x, y, z, r, inv, sx0,  4.0, sz0, sx1,  5.5, sz1, steelDark);
			renderBox(block, x, y, z, r, inv, sx0, 10.5, sz0, sx1, 12.0, sz1, steelDark);
			break;
		}

		case 4: { // CONDENSER — 上下青灰联箱与 3 层薄散热翅片横向无缝连成一体 + 4 根分段冷却立管零重叠
			double x0 = connW ? 0 : 1, x1 = connE ? 16 : 15;
			double z0 = connN ? 0 : 1, z1 = connS ? 16 : 15;
			double yBot = connDown ? 0 : 2.5;
			double yTop = connUp ? 16 : 13.5;

			if(!connDown) renderBox(block, x, y, z, r, inv, x0, 0, z0, x1, 2.5, z1, condCyan);
			if(!connUp)   renderBox(block, x, y, z, r, inv, x0, 13.5, z0, x1, 16, z1, condCyan);

			// 3 层薄铝钢水平散热翅片（横向与相邻冷凝器无缝拼成大片散热阵）
			double fx0 = connW ? 0 : 1.5, fx1 = connE ? 16 : 14.5;
			double fz0 = connN ? 0 : 1.5, fz1 = connS ? 16 : 14.5;
			renderBox(block, x, y, z, r, inv, fx0,  5.0, fz0, fx1,  5.8, fz1, steelLight);
			renderBox(block, x, y, z, r, inv, fx0,  7.6, fz0, fx1,  8.4, fz1, steelLight);
			renderBox(block, x, y, z, r, inv, fx0, 10.2, fz0, fx1, 11.0, fz1, steelLight);

			// 4 根冷却立管在翅片间隙严格分段，彻底消除重叠闪烁
			renderCondenserTubes(block, x, y, z, r, inv, yBot,  5.0,  condTube);
			renderCondenserTubes(block, x, y, z, r, inv,  5.8,  7.6,  condTube);
			renderCondenserTubes(block, x, y, z, r, inv,  8.4, 10.2,  condTube);
			renderCondenserTubes(block, x, y, z, r, inv, 11.0,  yTop, condTube);
			break;
		}

		case 5: // VACUUM — 无重叠底座/泵体/前后仪表贴片/立管法兰 + 横向抽气汇流管连接
		default: {
			double bx0 = connW ? 0 : 1.5, bx1 = connE ? 16 : 14.5;
			double bz0 = connN ? 0 : 1.5, bz1 = connS ? 16 : 14.5;
			renderBox(block, x, y, z, r, inv, bx0, 0, bz0, bx1, 2, bz1, steelDark);
			// 支撑脚
			renderBox(block, x, y, z, r, inv,  3, 2, 4,  5, 3, 12, steelDark);
			renderBox(block, x, y, z, r, inv, 11, 2, 4, 13, 3, 12, steelDark);
			// 卧式真空泵主体
			renderBox(block, x, y, z, r, inv, 2.5, 3, 3.5, 14, 11, 12.5, steelBase);
			// 前后齐平外挂仪表散热薄板（严格不穿透主体 3.5..12.5）
			renderBox(block, x, y, z, r, inv, 3.5, 4,  3.0, 13, 10,  3.5, vacFace);
			renderBox(block, x, y, z, r, inv, 3.5, 4, 12.5, 13, 10, 13.0, vacFace);
			// 左侧电机端盖（严格在 1.0..2.5，不穿透主体）
			renderBox(block, x, y, z, r, inv, 1.0, 4,  4.5, 2.5, 10, 11.5, condCyan);
			// 顶置抽气立管与法兰盘（严格分段零重叠）
			renderBox(block, x, y, z, r, inv, 6,   11,   6,   10,   13.5, 10,   steelLight);
			renderBox(block, x, y, z, r, inv, 4.5, 13.5, 4.5, 11.5, 15.0, 11.5, steelDark);
			renderBox(block, x, y, z, r, inv, 6,   15.0, 6,   10,   16.0, 10,   steelLight);
			// 横向同类真空泵汇流连管
			if(connW) renderBox(block, x, y, z, r, inv,  0,   6,  7,  1.0, 8,  9, steelLight);
			if(connE) renderBox(block, x, y, z, r, inv, 14,   6,  7, 16.0, 8,  9, steelLight);
			if(connN) renderBox(block, x, y, z, r, inv,  7,   6,  0,  9.0, 8,  3, steelLight);
			if(connS) renderBox(block, x, y, z, r, inv,  7,   6, 13,  9.0, 8, 16, steelLight);
			break;
		}
		}
	}
}
