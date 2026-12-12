package com.makentmgreatagain.europa;

import org.lwjgl.opengl.GL11;

import com.hbm.render.item.ItemRenderBase;
import com.makentmgreatagain.client.AddonModels;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import net.minecraft.client.renderer.tileentity.TileEntitySpecialRenderer;
import net.minecraft.tileentity.TileEntity;
import net.minecraftforge.client.IItemRenderer;

/**
 * 「正压空气洗涤机」TESR 渲染器与物品栏 3D 渲染器（参考航天版大气排放器 2×3×2 机箱 + 旋转风叶）。
 */
@SideOnly(Side.CLIENT)
public class RenderPositiveAirScrubber extends TileEntitySpecialRenderer {

	@Override
	public void renderTileEntityAt(TileEntity tileEntity, double x, double y, double z, float partialTicks) {
		if(!(tileEntity instanceof TileEntityPositiveAirScrubber)) return;
		TileEntityPositiveAirScrubber scrubber = (TileEntityPositiveAirScrubber) tileEntity;

		GL11.glPushMatrix();
		GL11.glTranslated(x + 0.5D, y, z + 0.5D);
		GL11.glEnable(GL11.GL_LIGHTING);
		GL11.glDisable(GL11.GL_CULL_FACE);

		switch(tileEntity.getBlockMetadata() - 10) {
			case 2: GL11.glRotatef(90.0F, 0.0F, 1.0F, 0.0F); break;
			case 4: GL11.glRotatef(180.0F, 0.0F, 1.0F, 0.0F); break;
			case 3: GL11.glRotatef(270.0F, 0.0F, 1.0F, 0.0F); break;
			case 5: GL11.glRotatef(0.0F, 0.0F, 1.0F, 0.0F); break;
			default: break;
		}
		GL11.glTranslated(-0.5D, 0.0D, 0.5D);

		bindTexture(AddonModels.air_scrubber_tex);
		AddonModels.airScrubberModel().renderPart("Base");

		float rot = scrubber.prevFan + (scrubber.fan - scrubber.prevFan) * partialTicks;
		GL11.glPushMatrix();
		GL11.glRotatef(-rot, 0.0F, 1.0F, 0.0F);
		AddonModels.airScrubberModel().renderPart("Fan");
		GL11.glPopMatrix();

		GL11.glEnable(GL11.GL_CULL_FACE);
		GL11.glPopMatrix();
	}

	public IItemRenderer getRenderer() {
		return new ItemRenderBase() {
			@Override
			public void renderInventory() {
				GL11.glScaled(4.0D, 4.0D, 4.0D);
				GL11.glTranslated(0.0D, -1.0D, 0.0D);
			}

			@Override
			public void renderCommon() {
				bindTexture(AddonModels.air_scrubber_tex);
				AddonModels.airScrubberModel().renderAll();
			}
		};
	}
}
