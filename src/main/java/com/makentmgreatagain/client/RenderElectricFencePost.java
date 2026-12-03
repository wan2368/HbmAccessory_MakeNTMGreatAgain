package com.makentmgreatagain.client;

import org.lwjgl.opengl.GL11;

import com.makentmgreatagain.blocks.BlockElectricFence;
import com.makentmgreatagain.blocks.BlockElectricFencePost;
import com.makentmgreatagain.init.ModBlocks;

import cpw.mods.fml.client.registry.ISimpleBlockRenderingHandler;
import net.minecraft.block.Block;
import net.minecraft.client.renderer.RenderBlocks;
import net.minecraft.client.renderer.Tessellator;
import net.minecraft.world.IBlockAccess;

/**
 * 高压电网供电柱渲染器（贴合 HBM 8×8 接线柱比例）：
 * 紧凑重钢立柱（6×16×6）+ 底层法兰底座（8×2×8）+ 顶层绝缘帽（7×2×7），
 * 并向相邻的 {@link BlockElectricFence} 渲染无缝衔接网片，彻底消除柱网缝隙。
 */
public class RenderElectricFencePost implements ISimpleBlockRenderingHandler {

	@Override
	public void renderInventoryBlock(Block block, int metadata, int modelId, RenderBlocks renderer) {
		Tessellator tess = Tessellator.instance;
		GL11.glTranslatef(-0.5F, -0.5F, -0.5F);

		// 底层法兰底座 (8×2×8)
		renderer.setRenderBounds(0.25D, 0.0D, 0.25D, 0.75D, 0.125D, 0.75D);
		renderInvBox(block, metadata, renderer, tess);

		// 主钢柱 (6×16×6)
		renderer.setRenderBounds(0.3125D, 0.0D, 0.3125D, 0.6875D, 1.0D, 0.6875D);
		renderInvBox(block, metadata, renderer, tess);

		// 顶层绝缘帽 (7×2×7)
		renderer.setRenderBounds(0.28125D, 0.875D, 0.28125D, 0.71875D, 1.0D, 0.71875D);
		renderInvBox(block, metadata, renderer, tess);

		GL11.glTranslatef(0.5F, 0.5F, 0.5F);
	}

	private static void renderInvBox(Block block, int meta, RenderBlocks renderer, Tessellator tess) {
		tess.startDrawingQuads();
		tess.setNormal(0.0F, -1.0F, 0.0F); renderer.renderFaceYNeg(block, 0, 0, 0, block.getIcon(0, meta));
		tess.setNormal(0.0F, 1.0F, 0.0F);  renderer.renderFaceYPos(block, 0, 0, 0, block.getIcon(1, meta));
		tess.setNormal(0.0F, 0.0F, -1.0F); renderer.renderFaceZNeg(block, 0, 0, 0, block.getIcon(2, meta));
		tess.setNormal(0.0F, 0.0F, 1.0F);  renderer.renderFaceZPos(block, 0, 0, 0, block.getIcon(3, meta));
		tess.setNormal(-1.0F, 0.0F, 0.0F); renderer.renderFaceXNeg(block, 0, 0, 0, block.getIcon(4, meta));
		tess.setNormal(1.0F, 0.0F, 0.0F);  renderer.renderFaceXPos(block, 0, 0, 0, block.getIcon(5, meta));
		tess.draw();
	}

	@Override
	public boolean renderWorldBlock(IBlockAccess world, int x, int y, int z, Block block, int modelId, RenderBlocks renderer) {
		if(!(block instanceof BlockElectricFencePost)) return false;
		BlockElectricFencePost post = (BlockElectricFencePost) block;
		int meta = world.getBlockMetadata(x, y, z);

		boolean hasBelow = post.isStackedOnPost(world, x, y, z);
		boolean hasAbove = world.getBlock(x, y + 1, z) == post;

		// 1. 主钢柱 (6×16×6)
		renderer.setRenderBounds(0.3125D, 0.0D, 0.3125D, 0.6875D, 1.0D, 0.6875D);
		renderer.renderStandardBlock(post, x, y, z);

		// 2. 底层法兰底座 (8×2×8，仅最底层柱显示，与下方 HBM 电缆对齐)
		if(!hasBelow) {
			renderer.setRenderBounds(0.25D, 0.0D, 0.25D, 0.75D, 0.125D, 0.75D);
			renderer.renderStandardBlock(post, x, y, z);
		}

		// 3. 顶层绝缘帽 (7×2×7，仅最顶层柱显示)
		if(!hasAbove) {
			renderer.setRenderBounds(0.28125D, 0.875D, 0.28125D, 0.71875D, 1.0D, 0.71875D);
			renderer.renderStandardBlock(post, x, y, z);
		}

		// 4. 向相邻高压电铁丝网渲染无缝衔接网片，直接插入钢柱侧面消除空隙
		boolean xNeg = world.getBlock(x - 1, y, z) == ModBlocks.electric_fence;
		boolean xPos = world.getBlock(x + 1, y, z) == ModBlocks.electric_fence;
		boolean zNeg = world.getBlock(x, y, z - 1) == ModBlocks.electric_fence;
		boolean zPos = world.getBlock(x, y, z + 1) == ModBlocks.electric_fence;

		if((xNeg || xPos || zNeg || zPos) && ModBlocks.electric_fence instanceof BlockElectricFence) {
			BlockElectricFence fence = (BlockElectricFence) ModBlocks.electric_fence;
			renderer.field_152631_f = true;
			if(xNeg) {
				boolean on = world.getBlockMetadata(x - 1, y, z) > 0;
				renderer.setOverrideBlockTexture(on ? fence.iconOn : fence.getIcon(2, 0));
				renderer.setRenderBounds(0.0D, 0.0D, 0.5D, 0.3125D, 1.0D, 0.5D);
				renderer.renderStandardBlock(post, x, y, z);
			}
			if(xPos) {
				boolean on = world.getBlockMetadata(x + 1, y, z) > 0;
				renderer.setOverrideBlockTexture(on ? fence.iconOn : fence.getIcon(2, 0));
				renderer.setRenderBounds(0.6875D, 0.0D, 0.5D, 1.0D, 1.0D, 0.5D);
				renderer.renderStandardBlock(post, x, y, z);
			}
			if(zNeg) {
				boolean on = world.getBlockMetadata(x, y, z - 1) > 0;
				renderer.setOverrideBlockTexture(on ? fence.iconOn : fence.getIcon(2, 0));
				renderer.setRenderBounds(0.5D, 0.0D, 0.0D, 0.5D, 1.0D, 0.3125D);
				renderer.renderStandardBlock(post, x, y, z);
			}
			if(zPos) {
				boolean on = world.getBlockMetadata(x, y, z + 1) > 0;
				renderer.setOverrideBlockTexture(on ? fence.iconOn : fence.getIcon(2, 0));
				renderer.setRenderBounds(0.5D, 0.0D, 0.6875D, 0.5D, 1.0D, 1.0D);
				renderer.renderStandardBlock(post, x, y, z);
			}
			renderer.field_152631_f = false;
			renderer.clearOverrideBlockTexture();
		}

		post.setBlockBounds(0.3125F, 0.0F, 0.3125F, 0.6875F, 1.0F, 0.6875F);
		return true;
	}

	@Override
	public boolean shouldRender3DInInventory(int modelId) {
		return true;
	}

	@Override
	public int getRenderId() {
		return BlockElectricFencePost.renderID;
	}
}
