package com.makentmgreatagain.client;

import org.lwjgl.opengl.GL11;

import com.hbm.blocks.BlockDummyable;
import com.hbm.render.item.ItemRenderBase;
import com.hbm.render.tileentity.IItemRendererProvider;
import com.makentmgreatagain.init.ModBlocks;
import com.makentmgreatagain.tileentity.TileEntityIndustrialGasTurbine;

import net.minecraft.client.renderer.tileentity.TileEntitySpecialRenderer;
import net.minecraft.item.Item;
import net.minecraft.tileentity.TileEntity;
import net.minecraftforge.client.IItemRenderer;
import net.minecraftforge.client.model.IModelCustom;

/**
 * 工业燃气轮机渲染器（纯外观，4×13×4）。
 *
 * <p>模型来自 {@code industial_gas_turbine.blend}：Y 轴向上、1 单位 = 1 格，
 * 底面在 y=0，长度沿 Z 轴 ±6.5，宽度沿 X 轴 [-1.5, 2.5]。
 * 因此渲染锚点就是核心格底面中心，不需要额外平移；只有朝向旋转。</p>
 *
 * <p>旋转表沿用本体 {@code RenderIndustrialTurbine}（同样是以「朝南」为模型的默认朝向）：
 * 南 0° / 北 180° / 东 90° / 西 270°。</p>
 */
public class RenderIndustrialGasTurbine extends TileEntitySpecialRenderer implements IItemRendererProvider {

	@Override
	public void renderTileEntityAt(TileEntity tile, double x, double y, double z, float interp) {

		GL11.glPushMatrix();
		GL11.glTranslated(x + 0.5D, y, z + 0.5D);
		GL11.glEnable(GL11.GL_LIGHTING);
		// 复杂工业组件含滤网/导流叶等薄片结构，关闭背面剔除避免透视缺面，渲染结束恢复
		GL11.glDisable(GL11.GL_CULL_FACE);

		switch(tile.getBlockMetadata() - BlockDummyable.offset) {
		case 2: GL11.glRotatef(180F, 0F, 1F, 0F); break;	// 北
		case 3: GL11.glRotatef(0F, 0F, 1F, 0F); break;		// 南
		case 4: GL11.glRotatef(270F, 0F, 1F, 0F); break;	// 西
		case 5: GL11.glRotatef(90F, 0F, 1F, 0F); break;		// 东
		}

		float angle = 0F;
		if(tile instanceof TileEntityIndustrialGasTurbine) {
			TileEntityIndustrialGasTurbine te = (TileEntityIndustrialGasTurbine) tile;
			angle = te.lastRotorAngle + (te.rotorAngle - te.lastRotorAngle) * interp;
		}

		renderWorldModel(angle);

		GL11.glEnable(GL11.GL_CULL_FACE);
		GL11.glPopMatrix();
	}

	private void renderWorldModel(float rotorAngle) {
		bindTexture(AddonModels.industrial_gas_turbine_tex);
		IModelCustom model = AddonModels.industrialGasTurbineModel();
		model.renderAllExcept("part_24");

		GL11.glPushMatrix();
		GL11.glTranslated(0.0D, 2.5D, 0.0D);
		GL11.glRotatef(rotorAngle, 0F, 0F, 1F);
		GL11.glTranslated(0.0D, -2.5D, 0.0D);
		model.renderPart("part_24");
		GL11.glPopMatrix();
	}

	private void renderModel() {
		bindTexture(AddonModels.industrial_gas_turbine_tex);
		AddonModels.industrialGasTurbineModel().renderAll();
	}

	@Override
	public Item getItemForRenderer() {
		return Item.getItemFromBlock(ModBlocks.industrial_gas_turbine);
	}

	@Override
	public IItemRenderer getRenderer() {
		return new ItemRenderBase() {
			@Override
			public void renderInventory() {
				// 18 格长、5 格宽、5 格高：等轴测投影严格居中至物品栏 (8, 8)（约 13.8×10.5 px）
				GL11.glTranslated(0.0, 0.22, -0.79);
				GL11.glScaled(0.90, 0.90, 0.90);
			}
			@Override
			public void renderNonInv() {
				// 放大掉落物与手持尺寸，并按模型 Z 中心 (+0.5) 回中
				GL11.glScaled(0.36, 0.36, 0.36);
				GL11.glTranslated(0.0, 0.0, -0.5);
			}
			@Override
			public void renderCommon() {
				GL11.glDisable(GL11.GL_CULL_FACE);
				renderModel();
				GL11.glEnable(GL11.GL_CULL_FACE);
			}
		};
	}
}
