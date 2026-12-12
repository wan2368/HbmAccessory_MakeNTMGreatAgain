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
 * 尾气处理装置渲染器（11 宽 × 12 高 × 12 长，模型 {@code exhaust_so2.obj}，贴图 {@code exhaust_so2.png}）。
 *
 * <p>原始 OBJ 坐标：{@code X∈[0, 12]}（气流沿 +X）、{@code Y∈[0, 12]}、{@code Z∈[-3.5, +7.438]}。
 * 经 {@code T(0, 0, +0.5) * R_y(-90°) * T(-6, 0, 0)} 对齐朝南基准：
 * <ul>
 *   <li>5×5 进气口精准贴合 {@code z=-5} 北面；5×5 排口精准贴合 {@code z=+6} 南面；</li>
 *   <li>4 处流体管道法兰精准贴合 {@code x=+3} 东面（{@code y=0, z∈{-3,-2,0,+1}}）。</li>
 * </ul></p>
 */
public class RenderExhaustTreatmentUnit extends TileEntitySpecialRenderer implements IItemRendererProvider {

	@Override
	public void renderTileEntityAt(TileEntity tile, double x, double y, double z, float interp) {
		GL11.glPushMatrix();
		GL11.glTranslated(x + 0.5D, y, z + 0.5D);
		GL11.glEnable(GL11.GL_LIGHTING);
		GL11.glDisable(GL11.GL_CULL_FACE);

		switch(tile.getBlockMetadata() - BlockDummyable.offset) {
		case 2: GL11.glRotatef(180F, 0F, 1F, 0F); break; // 北
		case 3: GL11.glRotatef(0F, 0F, 1F, 0F); break;   // 南
		case 4: GL11.glRotatef(270F, 0F, 1F, 0F); break; // 西
		case 5: GL11.glRotatef(90F, 0F, 1F, 0F); break;  // 东
		}

		renderModel();

		GL11.glEnable(GL11.GL_CULL_FACE);
		GL11.glPopMatrix();
	}

	private void renderModel() {
		GL11.glPushMatrix();
		GL11.glTranslated(0.0D, 0.0D, 0.5D);
		GL11.glRotatef(-90F, 0F, 1F, 0F);
		GL11.glTranslated(-6.0D, 0.0D, 0.0D);
		GL11.glEnable(GL11.GL_ALPHA_TEST);
		GL11.glAlphaFunc(GL11.GL_GREATER, 0.1F);
		GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);

		IModelCustom model = AddonModels.exhaustTreatmentModel();
		bindTexture(AddonModels.exhaust_treatment_tex);
		GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_WRAP_S, GL11.GL_REPEAT);
		GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_WRAP_T, GL11.GL_REPEAT);
		GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MIN_FILTER, GL11.GL_NEAREST);
		GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MAG_FILTER, GL11.GL_NEAREST);
		model.renderAll();

		GL11.glPopMatrix();
	}

	@Override
	public Item getItemForRenderer() {
		return Item.getItemFromBlock(ModBlocks.exhaust_treatment_unit);
	}

	@Override
	public IItemRenderer getRenderer() {
		return new ItemRenderBase() {
			@Override
			public void renderInventory() {
				// 11×12×12 整体居中进 16×16 物品槽
				GL11.glTranslated(0.0, -3.2, 0.0);
				GL11.glScaled(0.95, 0.95, 0.95);
			}
			@Override
			public void renderNonInv() {
				GL11.glScaled(0.28, 0.28, 0.28);
				GL11.glTranslated(2.0, 0.0, -0.5);
			}
			@Override
			public void renderCommon() {
				GL11.glDisable(GL11.GL_CULL_FACE);
				GL11.glTranslated(2.0, 0.0, -0.5);
				renderModel();
				GL11.glEnable(GL11.GL_CULL_FACE);
			}
		};
	}
}
