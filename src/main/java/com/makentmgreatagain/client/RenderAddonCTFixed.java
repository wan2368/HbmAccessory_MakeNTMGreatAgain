package com.makentmgreatagain.client;

import com.hbm.render.block.ct.CT;
import com.hbm.render.block.ct.CTContext;
import com.hbm.render.block.ct.RenderBlocksCT;

import cpw.mods.fml.client.registry.ISimpleBlockRenderingHandler;
import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import net.minecraft.block.Block;
import net.minecraft.client.renderer.RenderBlocks;
import net.minecraft.world.IBlockAccess;

/**
 * 附属侧无侵入修复 HBM {@link CT#renderID} 顶面全黑 Bug：
 * <p>
 * 在 {@code ClientProxy.postInit}（晚于 HBM 注册）通过 Forge 官方
 * {@code RenderingRegistry.registerBlockHandler} 接管 {@link CT#renderID}，
 * 渲染前为 {@link RenderBlocksCT#instance} 补齐 {@code setRenderBoundsFromBlock(block)}，
 * 避免 {@code renderMaxY == 0.0D} 导致顶面采样方块内部亮度(0)而全黑。
 * 完全位于附属包内，不修改任何 {@code com.hbm.*} 原版源码，且同步修复精馏塔与原版 PWR。
 * </p>
 */
@SideOnly(Side.CLIENT)
public class RenderAddonCTFixed implements ISimpleBlockRenderingHandler {

	@Override
	public void renderInventoryBlock(Block block, int metadata, int modelId, RenderBlocks renderer) {
		RenderBlocksCT.instance.renderBlockAsItem(block, metadata, 1.0F);
	}

	@Override
	public boolean renderWorldBlock(IBlockAccess world, int x, int y, int z, Block block,
			int modelId, RenderBlocks renderer) {
		RenderBlocksCT rbct = RenderBlocksCT.instance;
		rbct.prepWorld(world);
		rbct.setRenderBoundsFromBlock(block);

		CTContext.loadContext(world, x, y, z, block);
		rbct.renderStandardBlock(block, x, y, z);
		CTContext.dropContext();
		return true;
	}

	@Override
	public boolean shouldRender3DInInventory(int modelId) {
		return true;
	}

	@Override
	public int getRenderId() {
		return CT.renderID;
	}
}
