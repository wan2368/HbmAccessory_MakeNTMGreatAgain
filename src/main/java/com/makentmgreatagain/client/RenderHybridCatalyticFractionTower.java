package com.makentmgreatagain.client;

import org.lwjgl.opengl.GL11;

import com.hbm.blocks.BlockDummyable;
import com.hbm.render.item.ItemRenderBase;
import com.hbm.render.tileentity.IItemRendererProvider;
import com.makentmgreatagain.init.ModBlocks;

import net.minecraft.client.renderer.tileentity.TileEntitySpecialRenderer;
import net.minecraft.item.Item;
import net.minecraft.tileentity.TileEntity;
import net.minecraftforge.client.IItemRenderer;
import net.minecraftforge.client.model.IModelCustom;

/**
 * 混合催化分馏塔渲染器（4×9×32 双塔催化重整装置）。
 *
 * <p>模型原点位于核心格底面中心（未旋转基准对应 {@code dir == EAST, rot == NORTH}），
 * 按核心 metadata 旋转 4 个朝向，并按 42 个材质分组逐组绑定原像素贴图（{@code GL_NEAREST} + Alpha 裁切）。</p>
 */
public class RenderHybridCatalyticFractionTower extends TileEntitySpecialRenderer implements IItemRendererProvider {

	@Override
	public void renderTileEntityAt(TileEntity tile, double x, double y, double z, float interp) {
		GL11.glPushMatrix();
		GL11.glTranslated(x + 0.5D, y, z + 0.5D);
		GL11.glEnable(GL11.GL_LIGHTING);

		// 与 BlockDummyable.getAABBRotationOffset (rot = dir.getRotation(UP)) 严格对齐：
		// WEST->rot=NORTH(0°), NORTH->rot=EAST(-90°), EAST->rot=SOUTH(180°), SOUTH->rot=WEST(+90°)
		switch(tile.getBlockMetadata() - BlockDummyable.offset) {
		case 4: GL11.glRotatef(0F, 0F, 1F, 0F); break;    // WEST（基准未旋转）
		case 2: GL11.glRotatef(-90F, 0F, 1F, 0F); break;  // NORTH
		case 5: GL11.glRotatef(180F, 0F, 1F, 0F); break;  // EAST
		case 3: GL11.glRotatef(90F, 0F, 1F, 0F); break;   // SOUTH
		}

		renderCommon();

		GL11.glPopMatrix();
	}

	private void renderCommon() {
		GL11.glDisable(GL11.GL_CULL_FACE);
		GL11.glEnable(GL11.GL_ALPHA_TEST);
		GL11.glAlphaFunc(GL11.GL_GREATER, 0.1F);
		GL11.glShadeModel(GL11.GL_FLAT);
		GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);

		IModelCustom model = AddonModels.hybridCatalyticFractionTowerModel();
		for(AddonModels.HcftPart part : AddonModels.hcft_parts) {
			bindTexture(part.texture);
			GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MIN_FILTER, GL11.GL_NEAREST);
			GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MAG_FILTER, GL11.GL_NEAREST);
			model.renderPart(part.group);
		}

		GL11.glEnable(GL11.GL_CULL_FACE);
	}

	@Override
	public Item getItemForRenderer() {
		return Item.getItemFromBlock(ModBlocks.machine_hybrid_catalytic_fraction_tower);
	}

	@Override
	public IItemRenderer getRenderer() {
		return new ItemRenderBase() {
			@Override
			public void renderInventory() {
				// 4×9×32 巨型双塔：居中缩放填满 16×16 物品格
				GL11.glTranslated(0.0D, -5.05D, 0.0D);
				GL11.glScaled(0.48D, 0.48D, 0.48D);
			}

			@Override
			public void renderNonInv() {
				GL11.glTranslated(0.0D, -0.5D, 0.0D);
				GL11.glScaled(0.14D, 0.14D, 0.14D);
			}

			@Override
			public void renderCommon() {
				RenderHybridCatalyticFractionTower.this.renderCommon();
			}
		};
	}
}
