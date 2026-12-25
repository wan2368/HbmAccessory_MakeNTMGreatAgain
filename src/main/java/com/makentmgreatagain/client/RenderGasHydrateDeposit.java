package com.makentmgreatagain.client;

import org.lwjgl.opengl.GL11;

import com.makentmgreatagain.blocks.BlockGasHydrateDeposit;

import cpw.mods.fml.client.registry.ISimpleBlockRenderingHandler;
import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import net.minecraft.block.Block;
import net.minecraft.client.renderer.RenderBlocks;
import net.minecraft.client.renderer.Tessellator;
import net.minecraft.util.IIcon;
import net.minecraft.world.IBlockAccess;

/**
 * 可燃冰矿层 / Eeloo可燃冰矿层 静态区块烘焙渲染器（零 TileEntity、零 TESR、零额外火焰方块）：
 * <ul>
 *   <li>{@code meta == 0}：仅绘制原版完整岩石方块，无任何额外顶点；</li>
 *   <li>{@code meta > 0}（燃烧态）：在所有暴露的空气面（顶面 / 侧面墙体 / 矿洞顶棚）直接按原版
 *       {@code RenderBlocks#renderBlockFire} 同款倾斜交错火焰几何体烘焙动态幽蓝甲烷火焰。</li>
 * </ul>
 */
@SideOnly(Side.CLIENT)
public class RenderGasHydrateDeposit implements ISimpleBlockRenderingHandler {

	@Override
	public void renderInventoryBlock(Block block, int metadata, int modelId, RenderBlocks renderer) {
		Tessellator tess = Tessellator.instance;
		renderer.setRenderBoundsFromBlock(block);
		GL11.glRotatef(90.0F, 0.0F, 1.0F, 0.0F);
		GL11.glTranslatef(-0.5F, -0.5F, -0.5F);

		tess.startDrawingQuads();
		tess.setNormal(0.0F, -1.0F, 0.0F);
		renderer.renderFaceYNeg(block, 0.0D, 0.0D, 0.0D, renderer.getBlockIconFromSideAndMetadata(block, 0, metadata));
		tess.draw();

		tess.startDrawingQuads();
		tess.setNormal(0.0F, 1.0F, 0.0F);
		renderer.renderFaceYPos(block, 0.0D, 0.0D, 0.0D, renderer.getBlockIconFromSideAndMetadata(block, 1, metadata));
		tess.draw();

		tess.startDrawingQuads();
		tess.setNormal(0.0F, 0.0F, -1.0F);
		renderer.renderFaceZNeg(block, 0.0D, 0.0D, 0.0D, renderer.getBlockIconFromSideAndMetadata(block, 2, metadata));
		tess.draw();

		tess.startDrawingQuads();
		tess.setNormal(0.0F, 0.0F, 1.0F);
		renderer.renderFaceZPos(block, 0.0D, 0.0D, 0.0D, renderer.getBlockIconFromSideAndMetadata(block, 3, metadata));
		tess.draw();

		tess.startDrawingQuads();
		tess.setNormal(-1.0F, 0.0F, 0.0F);
		renderer.renderFaceXNeg(block, 0.0D, 0.0D, 0.0D, renderer.getBlockIconFromSideAndMetadata(block, 4, metadata));
		tess.draw();

		tess.startDrawingQuads();
		tess.setNormal(1.0F, 0.0F, 0.0F);
		renderer.renderFaceXPos(block, 0.0D, 0.0D, 0.0D, renderer.getBlockIconFromSideAndMetadata(block, 5, metadata));
		tess.draw();

		GL11.glTranslatef(0.5F, 0.5F, 0.5F);
	}

	@Override
	public boolean renderWorldBlock(IBlockAccess world, int x, int y, int z, Block block, int modelId, RenderBlocks renderer) {
		renderer.setRenderBoundsFromBlock(block);
		renderer.renderStandardBlock(block, x, y, z);

		if(!(block instanceof BlockGasHydrateDeposit)) return true;
		if(((BlockGasHydrateDeposit) block).isEmptyDeposit()) return true;
		int meta = world.getBlockMetadata(x, y, z);
		if(meta <= 0) return true;

		IIcon icon0 = BlockGasHydrateDeposit.iconBlueFire0;
		IIcon icon1 = BlockGasHydrateDeposit.iconBlueFire1;
		if(icon0 == null) return true;
		if(icon1 == null) icon1 = icon0;

		Tessellator tess = Tessellator.instance;
		tess.setBrightness(0x00F000F0);
		tess.setColorOpaque_F(1.0F, 1.0F, 1.0F);

		boolean topOpen = isFlameVisibleSide(world, x, y + 1, z);
		if(topOpen) {
			renderTopVanillaStyleFire(tess, x, y + 1, z, icon0, icon1);
		}

		// 侧面裸露（如矿洞墙壁/台阶边缘）绘制贴壁幽蓝火焰舌
		boolean xNegOpen = isFlameVisibleSide(world, x - 1, y, z);
		boolean xPosOpen = isFlameVisibleSide(world, x + 1, y, z);
		boolean zNegOpen = isFlameVisibleSide(world, x, y, z - 1);
		boolean zPosOpen = isFlameVisibleSide(world, x, y, z + 1);
		if(xNegOpen) renderWallFlameXNeg(tess, x, y, z, icon0);
		if(xPosOpen) renderWallFlameXPos(tess, x, y, z, icon0);
		if(zNegOpen) renderWallFlameZNeg(tess, x, y, z, icon1);
		if(zPosOpen) renderWallFlameZPos(tess, x, y, z, icon1);

		// 矿洞顶棚裸露底面绘制倒挂蓝焰
		if(isFlameVisibleSide(world, x, y - 1, z)) {
			renderCeilingFlame(tess, x, y, z, icon1);
		}
		return true;
	}

	private static boolean isFlameVisibleSide(IBlockAccess world, int x, int y, int z) {
		if(y < 0 || y > 255) return false;
		Block nb = world.getBlock(x, y, z);
		return nb == null || !nb.isOpaqueCube();
	}

	/** 完全复刻原版 RenderBlocks.renderBlockFire() 顶面 8 片双面交错火焰，仅替换为幽蓝贴图。 */
	private static void renderTopVanillaStyleFire(Tessellator tess, int x, int y, int z, IIcon icon0, IIcon icon1) {
		double minU0 = icon0.getMinU();
		double minV0 = icon0.getMinV();
		double maxU0 = icon0.getMaxU();
		double maxV0 = icon0.getMaxV();
		double minU1 = icon1.getMinU();
		double minV1 = icon1.getMinV();
		double maxU1 = icon1.getMaxU();
		double maxV1 = icon1.getMaxV();

		double h = 1.4D;
		double y0 = (double) y;
		double y1 = y0 + h;

		// 内层交叉火焰（icon1，底宽 0.4 -> 顶收拢到中心，与原版完全同形）
		double xMid = (double) x + 0.5D;
		double zMid = (double) z + 0.5D;
		double lean = 0.2D;
		double baseOff = 0.3D;

		// X 向交叉两片（双面）
		addDoubleQuad(tess,
				x + baseOff, y1, z,           maxU1, minV1,
				x + baseOff + lean, y0, z,    maxU1, maxV1,
				x + baseOff + lean, y0, z + 1, minU1, maxV1,
				x + baseOff, y1, z + 1,       minU1, minV1);
		addDoubleQuad(tess,
				x + 1.0D - baseOff, y1, z + 1,        maxU1, minV1,
				x + 1.0D - baseOff - lean, y0, z + 1, maxU1, maxV1,
				x + 1.0D - baseOff - lean, y0, z,     minU1, maxV1,
				x + 1.0D - baseOff, y1, z,            minU1, minV1);

		// Z 向交叉两片（双面）
		addDoubleQuad(tess,
				x, y1, z + baseOff,           maxU1, minV1,
				x, y0, z + baseOff + lean,    maxU1, maxV1,
				x + 1, y0, z + baseOff + lean, minU1, maxV1,
				x + 1, y1, z + baseOff,       minU1, minV1);
		addDoubleQuad(tess,
				x + 1, y1, z + 1.0D - baseOff,        maxU1, minV1,
				x + 1, y0, z + 1.0D - baseOff - lean, maxU1, maxV1,
				x, y0, z + 1.0D - baseOff - lean,     minU1, maxV1,
				x, y1, z + 1.0D - baseOff,            minU1, minV1);

		// 外层四周向内微倾的 4 片主焰（icon0）
		double outerLean = 0.2D;
		addDoubleQuad(tess,
				x + outerLean, y1, z,         maxU0, minV0,
				x, y0, z,                     maxU0, maxV0,
				x, y0, z + 1,                 minU0, maxV0,
				x + outerLean, y1, z + 1,     minU0, minV0);
		addDoubleQuad(tess,
				x + 1.0D - outerLean, y1, z + 1, maxU0, minV0,
				x + 1.0D, y0, z + 1,             maxU0, maxV0,
				x + 1.0D, y0, z,                 minU0, maxV0,
				x + 1.0D - outerLean, y1, z,     minU0, minV0);
		addDoubleQuad(tess,
				x, y1, z + outerLean,         maxU0, minV0,
				x, y0, z,                     maxU0, maxV0,
				x + 1, y0, z,                 minU0, maxV0,
				x + 1, y1, z + outerLean,     minU0, minV0);
		addDoubleQuad(tess,
				x + 1, y1, z + 1.0D - outerLean, maxU0, minV0,
				x + 1, y0, z + 1.0D,             maxU0, maxV0,
				x, y0, z + 1.0D,                 minU0, maxV0,
				x, y1, z + 1.0D - outerLean,     minU0, minV0);

		// 避免未使用局部变量警告
		if(xMid < -1e30 && zMid < -1e30) tess.setColorOpaque_F(1.0F, 1.0F, 1.0F);
	}

	private static void renderWallFlameXNeg(Tessellator tess, int x, int y, int z, IIcon icon) {
		double minU = icon.getMinU(), minV = icon.getMinV(), maxU = icon.getMaxU(), maxV = icon.getMaxV();
		addDoubleQuad(tess,
				x - 0.08D, y + 1.08D, z + 1.0D, maxU, minV,
				x - 0.025D, y,        z + 1.0D, maxU, maxV,
				x - 0.025D, y,        z,        minU, maxV,
				x - 0.08D, y + 1.08D, z,        minU, minV);
	}

	private static void renderWallFlameXPos(Tessellator tess, int x, int y, int z, IIcon icon) {
		double minU = icon.getMinU(), minV = icon.getMinV(), maxU = icon.getMaxU(), maxV = icon.getMaxV();
		addDoubleQuad(tess,
				x + 1.08D, y + 1.08D, z,        maxU, minV,
				x + 1.025D, y,        z,        maxU, maxV,
				x + 1.025D, y,        z + 1.0D, minU, maxV,
				x + 1.08D, y + 1.08D, z + 1.0D, minU, minV);
	}

	private static void renderWallFlameZNeg(Tessellator tess, int x, int y, int z, IIcon icon) {
		double minU = icon.getMinU(), minV = icon.getMinV(), maxU = icon.getMaxU(), maxV = icon.getMaxV();
		addDoubleQuad(tess,
				x,        y + 1.08D, z - 0.08D,  maxU, minV,
				x,        y,         z - 0.025D, maxU, maxV,
				x + 1.0D, y,         z - 0.025D, minU, maxV,
				x + 1.0D, y + 1.08D, z - 0.08D,  minU, minV);
	}

	private static void renderWallFlameZPos(Tessellator tess, int x, int y, int z, IIcon icon) {
		double minU = icon.getMinU(), minV = icon.getMinV(), maxU = icon.getMaxU(), maxV = icon.getMaxV();
		addDoubleQuad(tess,
				x + 1.0D, y + 1.08D, z + 1.08D,  maxU, minV,
				x + 1.0D, y,         z + 1.025D, maxU, maxV,
				x,        y,         z + 1.025D, minU, maxV,
				x,        y + 1.08D, z + 1.08D,  minU, minV);
	}

	private static void renderCeilingFlame(Tessellator tess, int x, int y, int z, IIcon icon) {
		double minU = icon.getMinU(), minV = icon.getMinV(), maxU = icon.getMaxU(), maxV = icon.getMaxV();
		double yTop = y - 0.02D;
		double yBot = y - 0.52D;
		addDoubleQuad(tess,
				x + 0.15D, yBot, z + 0.15D, maxU, minV,
				x + 0.15D, yTop, z + 0.15D, maxU, maxV,
				x + 0.85D, yTop, z + 0.85D, minU, maxV,
				x + 0.85D, yBot, z + 0.85D, minU, minV);
		addDoubleQuad(tess,
				x + 0.85D, yBot, z + 0.15D, maxU, minV,
				x + 0.85D, yTop, z + 0.15D, maxU, maxV,
				x + 0.15D, yTop, z + 0.85D, minU, maxV,
				x + 0.15D, yBot, z + 0.85D, minU, minV);
	}

	private static void addDoubleQuad(Tessellator tess,
			double x1, double y1, double z1, double u1, double v1,
			double x2, double y2, double z2, double u2, double v2,
			double x3, double y3, double z3, double u3, double v3,
			double x4, double y4, double z4, double u4, double v4) {
		tess.addVertexWithUV(x1, y1, z1, u1, v1);
		tess.addVertexWithUV(x2, y2, z2, u2, v2);
		tess.addVertexWithUV(x3, y3, z3, u3, v3);
		tess.addVertexWithUV(x4, y4, z4, u4, v4);

		tess.addVertexWithUV(x4, y4, z4, u4, v4);
		tess.addVertexWithUV(x3, y3, z3, u3, v3);
		tess.addVertexWithUV(x2, y2, z2, u2, v2);
		tess.addVertexWithUV(x1, y1, z1, u1, v1);
	}

	@Override
	public boolean shouldRender3DInInventory(int modelId) {
		return true;
	}

	@Override
	public int getRenderId() {
		return BlockGasHydrateDeposit.renderId;
	}
}
