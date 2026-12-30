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
 * 气体收集塔（2×6×2）3D 渲染器：
 * 与原版 2×2 {@code RenderFurnaceIron} 同口径旋转与 (-0.5, 0, -0.5) 居中偏移。
 */
public class RenderGasCollectionTower extends TileEntitySpecialRenderer implements IItemRendererProvider {

	@Override
	public void renderTileEntityAt(TileEntity tile, double x, double y, double z, float interp) {
		GL11.glPushMatrix();
		GL11.glTranslated(x + 0.5D, y, z + 0.5D);
		GL11.glEnable(GL11.GL_LIGHTING);
		GL11.glDisable(GL11.GL_CULL_FACE);

		switch(tile.getBlockMetadata() - BlockDummyable.offset) {
		case 3: GL11.glRotatef(0F, 0F, 1F, 0F); break;
		case 5: GL11.glRotatef(90F, 0F, 1F, 0F); break;
		case 2: GL11.glRotatef(180F, 0F, 1F, 0F); break;
		case 4: GL11.glRotatef(270F, 0F, 1F, 0F); break;
		}
		GL11.glTranslated(-0.5D, 0D, -0.5D);

		renderMachine();

		GL11.glEnable(GL11.GL_CULL_FACE);
		GL11.glPopMatrix();
	}

	private void renderMachine() {
		GL11.glShadeModel(GL11.GL_SMOOTH);
		bindTexture(AddonModels.gas_collection_tower_tex);
		AddonModels.gasCollectionTowerModel().renderAll();
		GL11.glShadeModel(GL11.GL_FLAT);
	}

	@Override
	public Item getItemForRenderer() {
		return Item.getItemFromBlock(ModBlocks.machine_gas_collection_tower);
	}

	@Override
	public IItemRenderer getRenderer() {
		return new ItemRenderBase() {
			@Override
			public void renderInventory() {
				GL11.glTranslated(0, -4.5, 0);
				GL11.glScaled(2.0, 2.0, 2.0);
			}

			@Override
			public void renderCommon() {
				GL11.glDisable(GL11.GL_CULL_FACE);
				RenderGasCollectionTower.this.renderMachine();
				GL11.glEnable(GL11.GL_CULL_FACE);
			}
		};
	}
}
