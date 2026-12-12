package com.makentmgreatagain.client;

import org.lwjgl.opengl.GL11;

import com.makentmgreatagain.europa.BlockHydrothermalVent;

import cpw.mods.fml.client.registry.ISimpleBlockRenderingHandler;
import net.minecraft.block.Block;
import net.minecraft.client.renderer.RenderBlocks;
import net.minecraft.client.renderer.Tessellator;
import net.minecraft.util.IIcon;
import net.minecraft.world.IBlockAccess;

/**
 * 玄武岩风格热液喷口阶梯火山烟囱渲染器（ISBRH，零 TileEntity 开销）：
 * <ul>
 *   <li>底层宽大玄武岩基座（0..16 × 0..7 × 0..16），与周围 HBM 玄武岩无缝咬合；</li>
 *   <li>中层收口玄武岩锥台（2..14 × 7..12 × 2..14），呈现天然火山岩喷气锥轮廓；</li>
 *   <li>顶层中空喷口岩唇（3.5..12.5 × 12..16 × 3.5..12.5）+ 下凹灼热硫质喉口底板，
 *       搭配 HBM 玄武岩柱理贴图，在火山口与玄武岩斜坡上完全融为一体。</li>
 * </ul>
 */
public class RenderHydrothermalVent implements ISimpleBlockRenderingHandler {

	@Override
	public void renderInventoryBlock(Block block, int metadata, int modelId, RenderBlocks renderer) {
		if(!(block instanceof BlockHydrothermalVent)) return;
		BlockHydrothermalVent vent = (BlockHydrothermalVent) block;
		Tessellator tess = Tessellator.instance;
		GL11.glTranslatef(-0.5F, -0.5F, -0.5F);

		IIcon side = vent.getVentSideIcon();
		IIcon rim = vent.getBasaltRimIcon();
		IIcon throat = vent.getVentThroatIcon();

		// 1. 底层玄武岩基座 (0..16, 0..7, 0..16)
		renderer.setRenderBounds(0.0D, 0.0D, 0.0D, 1.0D, 0.4375D, 1.0D);
		renderInvBox(block, renderer, tess, rim, rim, side);

		// 2. 中层收口玄武岩锥台 (2..14, 7..12, 2..14)
		renderer.setRenderBounds(0.125D, 0.4375D, 0.125D, 0.875D, 0.75D, 0.875D);
		renderInvBox(block, renderer, tess, rim, rim, side);

		// 3. 顶层 4 面火山喷口岩唇 (3..13, 12..16, 3..13，中空喉口 5..11)
		renderer.setRenderBounds(0.1875D, 0.75D, 0.1875D, 0.8125D, 1.0D, 0.3125D);
		renderInvBox(block, renderer, tess, rim, rim, side);
		renderer.setRenderBounds(0.1875D, 0.75D, 0.6875D, 0.8125D, 1.0D, 0.8125D);
		renderInvBox(block, renderer, tess, rim, rim, side);
		renderer.setRenderBounds(0.1875D, 0.75D, 0.3125D, 0.3125D, 1.0D, 0.6875D);
		renderInvBox(block, renderer, tess, rim, rim, side);
		renderer.setRenderBounds(0.6875D, 0.75D, 0.3125D, 0.8125D, 1.0D, 0.6875D);
		renderInvBox(block, renderer, tess, rim, rim, side);

		// 4. 下凹灼热火山喉口底板 (5..11, 12..13.5, 5..11)
		renderer.setRenderBounds(0.3125D, 0.75D, 0.3125D, 0.6875D, 0.84375D, 0.6875D);
		renderInvBox(block, renderer, tess, rim, throat, side);

		GL11.glTranslatef(0.5F, 0.5F, 0.5F);
	}

	private static void renderInvBox(Block block, RenderBlocks renderer, Tessellator tess,
			IIcon bottom, IIcon top, IIcon side) {
		tess.startDrawingQuads();
		tess.setNormal(0.0F, -1.0F, 0.0F); renderer.renderFaceYNeg(block, 0, 0, 0, bottom);
		tess.setNormal(0.0F, 1.0F, 0.0F);  renderer.renderFaceYPos(block, 0, 0, 0, top);
		tess.setNormal(0.0F, 0.0F, -1.0F); renderer.renderFaceZNeg(block, 0, 0, 0, side);
		tess.setNormal(0.0F, 0.0F, 1.0F);  renderer.renderFaceZPos(block, 0, 0, 0, side);
		tess.setNormal(-1.0F, 0.0F, 0.0F); renderer.renderFaceXNeg(block, 0, 0, 0, side);
		tess.setNormal(1.0F, 0.0F, 0.0F);  renderer.renderFaceXPos(block, 0, 0, 0, side);
		tess.draw();
	}

	@Override
	public boolean renderWorldBlock(IBlockAccess world, int x, int y, int z, Block block, int modelId, RenderBlocks renderer) {
		if(!(block instanceof BlockHydrothermalVent)) return false;
		BlockHydrothermalVent vent = (BlockHydrothermalVent) block;

		// 1. 底层满宽玄武岩基座：侧面玄武岩柱理、顶面玄武岩顶纹，与相邻玄武岩地形无缝咬合
		vent.setRenderPart(BlockHydrothermalVent.PART_BASALT);
		renderer.setRenderBounds(0.0D, 0.0D, 0.0D, 1.0D, 0.4375D, 1.0D);
		renderer.renderStandardBlock(vent, x, y, z);

		// 2. 中层收口玄武岩锥台
		renderer.setRenderBounds(0.125D, 0.4375D, 0.125D, 0.875D, 0.75D, 0.875D);
		renderer.renderStandardBlock(vent, x, y, z);

		// 3. 顶层 4 面中空喷口岩唇
		renderer.setRenderBounds(0.1875D, 0.75D, 0.1875D, 0.8125D, 1.0D, 0.3125D);
		renderer.renderStandardBlock(vent, x, y, z);
		renderer.setRenderBounds(0.1875D, 0.75D, 0.6875D, 0.8125D, 1.0D, 0.8125D);
		renderer.renderStandardBlock(vent, x, y, z);
		renderer.setRenderBounds(0.1875D, 0.75D, 0.3125D, 0.3125D, 1.0D, 0.6875D);
		renderer.renderStandardBlock(vent, x, y, z);
		renderer.setRenderBounds(0.6875D, 0.75D, 0.3125D, 0.8125D, 1.0D, 0.6875D);
		renderer.renderStandardBlock(vent, x, y, z);

		// 4. 下凹灼热火山喉口底板（顶面渲染硫质炽热裂口贴图）
		vent.setRenderPart(BlockHydrothermalVent.PART_THROAT);
		renderer.setRenderBounds(0.3125D, 0.75D, 0.3125D, 0.6875D, 0.84375D, 0.6875D);
		renderer.renderStandardBlock(vent, x, y, z);

		vent.setRenderPart(BlockHydrothermalVent.PART_THROAT);
		renderer.setRenderBounds(0.0D, 0.0D, 0.0D, 1.0D, 1.0D, 1.0D);
		return true;
	}

	@Override
	public boolean shouldRender3DInInventory(int modelId) {
		return true;
	}

	@Override
	public int getRenderId() {
		return BlockHydrothermalVent.renderID;
	}
}
