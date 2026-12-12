package com.makentmgreatagain.client;

import org.lwjgl.opengl.GL11;

import com.makentmgreatagain.europa.BlockSilicateStalactite;

import cpw.mods.fml.client.registry.ISimpleBlockRenderingHandler;
import net.minecraft.block.Block;
import net.minecraft.client.renderer.RenderBlocks;
import net.minecraft.client.renderer.Tessellator;
import net.minecraft.util.IIcon;
import net.minecraft.world.IBlockAccess;

/**
 * 硅酸盐钟乳柱阶梯倒悬圆锥 3D 渲染器（ISBRH，零 TileEntity 开销）：
 * <ul>
 *   <li>{@code meta = 2 (BASE)}：宽厚顶座无缝咬合拱底，向下逐级收束；</li>
 *   <li>{@code meta = 1 (MIDDLE)}：两级收束钟乳柱中段；</li>
 *   <li>{@code meta = 0 (TIP)}：三级锐化滴尖，倒悬成真实钟乳石群轮廓。</li>
 * </ul>
 */
public class RenderSilicateStalactite implements ISimpleBlockRenderingHandler {

	@Override
	public void renderInventoryBlock(Block block, int metadata, int modelId, RenderBlocks renderer) {
		Tessellator tess = Tessellator.instance;
		IIcon icon = block.getIcon(0, 0);
		GL11.glTranslatef(-0.5F, -0.5F, -0.5F);

		// 物品栏展示一根完整倒悬钟乳柱（上宽下尖）
		renderer.setRenderBounds(0.1875D, 0.6875D, 0.1875D, 0.8125D, 1.0D, 0.8125D);
		renderInvBox(block, renderer, tess, icon);
		renderer.setRenderBounds(0.28125D, 0.3125D, 0.28125D, 0.71875D, 0.6875D, 0.71875D);
		renderInvBox(block, renderer, tess, icon);
		renderer.setRenderBounds(0.375D, 0.0625D, 0.375D, 0.625D, 0.3125D, 0.625D);
		renderInvBox(block, renderer, tess, icon);

		GL11.glTranslatef(0.5F, 0.5F, 0.5F);
	}

	private static void renderInvBox(Block block, RenderBlocks renderer, Tessellator tess, IIcon icon) {
		tess.startDrawingQuads();
		tess.setNormal(0.0F, -1.0F, 0.0F); renderer.renderFaceYNeg(block, 0, 0, 0, icon);
		tess.setNormal(0.0F, 1.0F, 0.0F);  renderer.renderFaceYPos(block, 0, 0, 0, icon);
		tess.setNormal(0.0F, 0.0F, -1.0F); renderer.renderFaceZNeg(block, 0, 0, 0, icon);
		tess.setNormal(0.0F, 0.0F, 1.0F);  renderer.renderFaceZPos(block, 0, 0, 0, icon);
		tess.setNormal(-1.0F, 0.0F, 0.0F); renderer.renderFaceXNeg(block, 0, 0, 0, icon);
		tess.setNormal(1.0F, 0.0F, 0.0F);  renderer.renderFaceXPos(block, 0, 0, 0, icon);
		tess.draw();
	}

	@Override
	public boolean renderWorldBlock(IBlockAccess world, int x, int y, int z, Block block, int modelId, RenderBlocks renderer) {
		int meta = world.getBlockMetadata(x, y, z);

		if(meta == BlockSilicateStalactite.PART_BASE) {
			// 顶座：贴紧上方拱底 (1..15) -> (2.5..13.5) -> (3..13)
			renderer.setRenderBounds(0.0625D, 0.625D, 0.0625D, 0.9375D, 1.0D, 0.9375D);
			renderer.renderStandardBlock(block, x, y, z);
			renderer.setRenderBounds(0.15625D, 0.25D, 0.15625D, 0.84375D, 0.625D, 0.84375D);
			renderer.renderStandardBlock(block, x, y, z);
			renderer.setRenderBounds(0.1875D, 0.0D, 0.1875D, 0.8125D, 0.25D, 0.8125D);
			renderer.renderStandardBlock(block, x, y, z);
		} else if(meta == BlockSilicateStalactite.PART_MIDDLE) {
			// 中柱：平滑过渡 (3..13) -> (4..12)
			renderer.setRenderBounds(0.1875D, 0.5D, 0.1875D, 0.8125D, 1.0D, 0.8125D);
			renderer.renderStandardBlock(block, x, y, z);
			renderer.setRenderBounds(0.25D, 0.0D, 0.25D, 0.75D, 0.5D, 0.75D);
			renderer.renderStandardBlock(block, x, y, z);
		} else {
			// 底尖：三级收尖 (4..12) -> (5.5..10.5) -> (7..9)
			renderer.setRenderBounds(0.25D, 0.625D, 0.25D, 0.75D, 1.0D, 0.75D);
			renderer.renderStandardBlock(block, x, y, z);
			renderer.setRenderBounds(0.34375D, 0.25D, 0.34375D, 0.65625D, 0.625D, 0.65625D);
			renderer.renderStandardBlock(block, x, y, z);
			renderer.setRenderBounds(0.4375D, 0.0D, 0.4375D, 0.5625D, 0.25D, 0.5625D);
			renderer.renderStandardBlock(block, x, y, z);
		}

		renderer.setRenderBounds(0.0D, 0.0D, 0.0D, 1.0D, 1.0D, 1.0D);
		return true;
	}

	@Override
	public boolean shouldRender3DInInventory(int modelId) {
		return true;
	}

	@Override
	public int getRenderId() {
		return BlockSilicateStalactite.renderID;
	}
}
