package com.makentmgreatagain.client;

import com.makentmgreatagain.blocks.BlockElectricFence;

import cpw.mods.fml.client.registry.ISimpleBlockRenderingHandler;
import net.minecraft.block.Block;
import net.minecraft.client.renderer.RenderBlocks;
import net.minecraft.world.IBlockAccess;

/**
 * 高压电铁丝网渲染器（沿用 HBM RenderFence 十字薄网片 + 转角细柱架构）。
 */
public class RenderElectricFence implements ISimpleBlockRenderingHandler {

	@Override
	public void renderInventoryBlock(Block block, int metadata, int modelId, RenderBlocks renderer) {
	}

	@Override
	public boolean renderWorldBlock(IBlockAccess world, int x, int y, int z, Block block, int modelId, RenderBlocks renderer) {
		if(!(block instanceof BlockElectricFence)) return false;
		BlockElectricFence fence = (BlockElectricFence) block;

		boolean xNeg = fence.canConnectFenceTo(world, x - 1, y, z);
		boolean xPos = fence.canConnectFenceTo(world, x + 1, y, z);
		boolean zNeg = fence.canConnectFenceTo(world, x, y, z - 1);
		boolean zPos = fence.canConnectFenceTo(world, x, y, z + 1);

		boolean hasX = xNeg || xPos;
		boolean hasZ = zNeg || zPos;

		boolean straightX = !hasZ && xNeg && xPos;
		boolean straightZ = !hasX && zNeg && zPos;
		boolean showPost = !straightX && !straightZ;

		if(!hasX && !hasZ) {
			hasX = true;
		}

		float f = 0.4375F;
		float f1 = 0.5625F;
		float f4 = xNeg ? 0.0F : f;
		float f5 = xPos ? 1.0F : f1;
		float f6 = zNeg ? 0.0F : f;
		float f7 = zPos ? 1.0F : f1;

		renderer.field_152631_f = true;

		if(hasX) {
			renderer.setRenderBounds(f4, 0.0D, 0.5D, f5, 1.0D, 0.5D);
			renderer.renderStandardBlock(fence, x, y, z);
		}
		if(hasZ) {
			renderer.setRenderBounds(0.5D, 0.0D, f6, 0.5D, 1.0D, f7);
			renderer.renderStandardBlock(fence, x, y, z);
		}
		if(showPost) {
			renderer.setOverrideBlockTexture(fence.iconPost);
			renderer.setRenderBounds(0.40625D, 0.0D, 0.40625D, 0.59375D, 1.0D, 0.59375D);
			renderer.renderStandardBlock(fence, x, y, z);
			renderer.clearOverrideBlockTexture();
		}

		renderer.field_152631_f = false;
		fence.setBlockBoundsBasedOnState(world, x, y, z);
		return true;
	}

	@Override
	public boolean shouldRender3DInInventory(int modelId) {
		return false;
	}

	@Override
	public int getRenderId() {
		return BlockElectricFence.renderID;
	}
}
