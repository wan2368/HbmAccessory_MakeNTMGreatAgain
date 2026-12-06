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

/**
 * 工业酿造机（Industrial Brewer）3D 渲染器，沿用旧版催化重整装置（1.0.27_X4775）的 OBJ、UV 与朝向变换。
 */
public class RenderIndustrialBrewer extends TileEntitySpecialRenderer implements IItemRendererProvider {

	@Override
	public void renderTileEntityAt(TileEntity tile, double x, double y, double z, float interp) {
		GL11.glPushMatrix();
		GL11.glTranslated(x + 0.5D, y, z + 0.5D);
		GL11.glEnable(GL11.GL_LIGHTING);
		GL11.glDisable(GL11.GL_CULL_FACE);

		switch(tile.getBlockMetadata() - BlockDummyable.offset) {
		case 2: GL11.glRotatef(90.0F, 0.0F, 1.0F, 0.0F); break;
		case 4: GL11.glRotatef(180.0F, 0.0F, 1.0F, 0.0F); break;
		case 3: GL11.glRotatef(270.0F, 0.0F, 1.0F, 0.0F); break;
		case 5: GL11.glRotatef(0.0F, 0.0F, 1.0F, 0.0F); break;
		}

		GL11.glShadeModel(GL11.GL_SMOOTH);
		bindTexture(AddonModels.industrial_brewer_tex);
		AddonModels.industrialBrewerModel().renderAll();
		GL11.glShadeModel(GL11.GL_FLAT);

		GL11.glEnable(GL11.GL_CULL_FACE);
		GL11.glPopMatrix();
	}

	@Override
	public Item getItemForRenderer() {
		return Item.getItemFromBlock(ModBlocks.machine_industrial_brewer);
	}

	@Override
	public IItemRenderer getRenderer() {
		return new ItemRenderBase() {
			@Override
			public void renderInventory() {
				GL11.glTranslated(0.0D, -3.0D, 0.0D);
				GL11.glScaled(3.5D, 3.5D, 3.5D);
			}

			@Override
			public void renderCommon() {
				GL11.glScaled(0.5D, 0.5D, 0.5D);
				GL11.glShadeModel(GL11.GL_SMOOTH);
				bindTexture(AddonModels.industrial_brewer_tex);
				AddonModels.industrialBrewerModel().renderAll();
				GL11.glShadeModel(GL11.GL_FLAT);
			}
		};
	}
}
