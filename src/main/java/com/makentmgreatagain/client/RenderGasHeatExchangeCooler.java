package com.makentmgreatagain.client;

import org.lwjgl.opengl.GL11;

import com.hbm.blocks.BlockDummyable;
import com.hbm.render.item.ItemRenderBase;
import com.hbm.render.tileentity.IItemRendererProvider;
import com.makentmgreatagain.init.ModBlocks;
import com.makentmgreatagain.tileentity.TileEntityGasHeatExchangeCooler;

import net.minecraft.client.renderer.tileentity.TileEntitySpecialRenderer;
import net.minecraft.item.Item;
import net.minecraft.tileentity.TileEntity;
import net.minecraftforge.client.IItemRenderer;

/**
 * 气体吸收冷却塔（2×2×2）3D 渲染器：
 * <ul>
 *   <li>与原版 2×2 {@code RenderFurnaceIron} 完全同口径旋转与 (-0.5, 0, -0.5) 居中偏移；</li>
 *   <li>运转时驱动顶置风扇 {@code Fan_A} 绕模型中心轴平滑旋转。</li>
 * </ul>
 */
public class RenderGasHeatExchangeCooler extends TileEntitySpecialRenderer implements IItemRendererProvider {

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

		float fanAngle = 0F;
		if(tile instanceof TileEntityGasHeatExchangeCooler) {
			TileEntityGasHeatExchangeCooler cooler = (TileEntityGasHeatExchangeCooler) tile;
			fanAngle = cooler.prevFanSpin + (cooler.fanSpin - cooler.prevFanSpin) * interp;
		}

		renderMachine(fanAngle);

		GL11.glEnable(GL11.GL_CULL_FACE);
		GL11.glPopMatrix();
	}

	private void renderMachine(float fanAngle) {
		GL11.glShadeModel(GL11.GL_SMOOTH);
		bindTexture(AddonModels.gas_heat_exchange_cooler_tex);

		AddonModels.gasHeatExchangeCoolerModel().renderAllExcept("Fan_A");

		// Fan_A 为 5 叶叶轮，轮毂真实轴心严格位于 (0, 0)（不可用非对称 5 叶包围盒中点，否则偏心晃动）
		GL11.glPushMatrix();
		GL11.glRotatef(fanAngle, 0F, 1F, 0F);
		AddonModels.gasHeatExchangeCoolerModel().renderPart("Fan_A");
		GL11.glPopMatrix();

		GL11.glShadeModel(GL11.GL_FLAT);
	}

	@Override
	public Item getItemForRenderer() {
		return Item.getItemFromBlock(ModBlocks.machine_gas_heat_exchange_cooler);
	}

	@Override
	public IItemRenderer getRenderer() {
		return new ItemRenderBase() {
			@Override
			public void renderInventory() {
				GL11.glTranslated(0, -2.5, 0);
				GL11.glScaled(4.2, 4.2, 4.2);
			}

			@Override
			public void renderCommon() {
				GL11.glDisable(GL11.GL_CULL_FACE);
				RenderGasHeatExchangeCooler.this.renderMachine(0F);
				GL11.glEnable(GL11.GL_CULL_FACE);
			}
		};
	}
}
