package com.makentmgreatagain.client;

import org.lwjgl.opengl.GL11;

import com.hbm.blocks.BlockDummyable;
import com.hbm.render.item.ItemRenderBase;
import com.hbm.render.tileentity.IItemRendererProvider;
import com.makentmgreatagain.init.ModBlocks;
import com.makentmgreatagain.tileentity.TileEntityElectricBlastFurnace;

import net.minecraft.client.renderer.OpenGlHelper;
import net.minecraft.client.renderer.Tessellator;
import net.minecraft.client.renderer.tileentity.TileEntitySpecialRenderer;
import net.minecraft.item.Item;
import net.minecraft.tileentity.TileEntity;
import net.minecraftforge.client.IItemRenderer;

/**
 * 电力高炉渲染器。
 *
 * <p>模型原点在 5×5 足迹的底面中心，相对核心方块只需要平移到格子中心。</p>
 *
 * <p>模型正面（控制面板 / 炉门 / 铭牌）在模型 +Z 方向，而基类的朝向表里
 * {@code dir} 与玩家视线相反，所以正面朝玩家的角度是：
 * NORTH=0°、WEST=90°、SOUTH=180°、EAST=270°。</p>
 */
public class RenderElectricBlastFurnace extends TileEntitySpecialRenderer implements IItemRendererProvider {

	@Override
	public void renderTileEntityAt(TileEntity tile, double x, double y, double z, float interp) {

		GL11.glPushMatrix();
		GL11.glTranslated(x + 0.5D, y, z + 0.5D);
		GL11.glEnable(GL11.GL_LIGHTING);

		switch(tile.getBlockMetadata() - BlockDummyable.offset) {
		case 3: GL11.glRotatef(180F, 0F, 1F, 0F); break;
		case 4: GL11.glRotatef(90F, 0F, 1F, 0F); break;
		case 5: GL11.glRotatef(270F, 0F, 1F, 0F); break;
		default: break;
		}

		renderCommon();

		if(tile instanceof TileEntityElectricBlastFurnace) {
			renderThermalVentGlow((TileEntityElectricBlastFurnace) tile, interp);
		}

		GL11.glPopMatrix();
	}

	/**
	 * 炉顶料口（bell，Y=7.00，内腔约 [-0.36, +0.36]）自发光热熔核心与柔和上升热晕渲染：
	 * 随炉温 0→600k TU 由暗红渐变为炽橙、满温呼吸脉动白炽金；顶口被堵时自动收起上方热晕绝不穿模。
	 */
	private void renderThermalVentGlow(TileEntityElectricBlastFurnace ebf, float interp) {
		float ratio = Math.max(0.0F, Math.min(1.0F, ebf.heat / (float) TileEntityElectricBlastFurnace.MAX_HEAT));
		if(ratio < 0.12F) return;

		double t = (ebf.getWorldObj() != null ? (ebf.getWorldObj().getTotalWorldTime() + interp) : 0.0D);
		float pulse = 0.90F + 0.10F * (float) Math.sin(t * (ebf.heatingUp ? 0.16D : 0.08D));

		// 黑体热辐射色带：暗红 → 炽橙 → 白炽金
		float r, g, b;
		if(ratio < 0.50F) {
			float k = (ratio - 0.12F) / 0.38F;
			r = 0.65F + 0.35F * k;
			g = 0.08F + 0.22F * k;
			b = 0.02F + 0.04F * k;
		} else if(ratio < 0.90F) {
			float k = (ratio - 0.50F) / 0.40F;
			r = 1.00F;
			g = 0.30F + 0.36F * k;
			b = 0.06F + 0.12F * k;
		} else {
			float k = (ratio - 0.90F) / 0.10F;
			r = 1.00F;
			g = 0.66F + 0.24F * k;
			b = 0.18F + 0.36F * k;
		}
		if(!ebf.heatingUp) {
			// 断电散热阶段色温略显沉郁余烬感
			g *= 0.82F;
			b *= 0.72F;
		}

		float coreAlpha = Math.min(0.95F, (0.28F + 0.68F * ratio) * pulse);
		float prevLightX = OpenGlHelper.lastBrightnessX;
		float prevLightY = OpenGlHelper.lastBrightnessY;

		GL11.glPushAttrib(GL11.GL_ENABLE_BIT | GL11.GL_COLOR_BUFFER_BIT | GL11.GL_DEPTH_BUFFER_BIT);
		GL11.glDisable(GL11.GL_TEXTURE_2D);
		GL11.glDisable(GL11.GL_LIGHTING);
		GL11.glDisable(GL11.GL_CULL_FACE);
		GL11.glEnable(GL11.GL_BLEND);
		GL11.glBlendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE);
		GL11.glDepthMask(false);
		OpenGlHelper.setLightmapTextureCoords(OpenGlHelper.lightmapTexUnit, 240F, 240F);

		Tessellator tess = Tessellator.instance;

		// 1. 炉口内腔外圈炽红辉光平面（Y = 7.004，严格嵌在 bell 边框 [-0.36, +0.36] 内）
		tess.startDrawingQuads();
		tess.setColorRGBA_F(r, g, b, coreAlpha);
		tess.addVertex(-0.36D, 7.004D, -0.36D);
		tess.addVertex(-0.36D, 7.004D,  0.36D);
		tess.addVertex( 0.36D, 7.004D,  0.36D);
		tess.addVertex( 0.36D, 7.004D, -0.36D);
		tess.draw();

		// 2. 炉口核心白炽中心平面（Y = 7.007，增强中心熔融层次感）
		float innerAlpha = Math.min(0.95F, coreAlpha * 0.78F);
		tess.startDrawingQuads();
		tess.setColorRGBA_F(1.0F, Math.min(1.0F, g + 0.24F), Math.min(1.0F, b + 0.28F), innerAlpha);
		tess.addVertex(-0.22D, 7.007D, -0.22D);
		tess.addVertex(-0.22D, 7.007D,  0.22D);
		tess.addVertex( 0.22D, 7.007D,  0.22D);
		tess.addVertex( 0.22D, 7.007D, -0.22D);
		tess.draw();

		OpenGlHelper.setLightmapTextureCoords(OpenGlHelper.lightmapTexUnit, prevLightX, prevLightY);
		GL11.glPopAttrib();
		GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
	}

	private void renderCommon() {
		GL11.glDisable(GL11.GL_CULL_FACE);
		GL11.glShadeModel(GL11.GL_SMOOTH);

		bindTexture(AddonModels.electric_blast_furnace_tex);
		AddonModels.electricBlastFurnaceModel().renderAll();

		GL11.glShadeModel(GL11.GL_FLAT);
		GL11.glEnable(GL11.GL_CULL_FACE);
	}

	@Override
	public Item getItemForRenderer() {
		return Item.getItemFromBlock(ModBlocks.machine_electric_blast_furnace);
	}

	@Override
	public IItemRenderer getRenderer() {
		return new ItemRenderBase() {
			public void renderInventory() {
				// 5×5×7，物品栏显示再放大 15%（1.35 × 1.15）
				GL11.glTranslated(0, -1.5, 0);
				GL11.glScaled(1.5525, 1.5525, 1.5525);
			}
			public void renderCommon() {
				RenderElectricBlastFurnace.this.renderCommon();
			}
		};
	}
}
