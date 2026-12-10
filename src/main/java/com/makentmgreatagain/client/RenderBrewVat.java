package com.makentmgreatagain.client;

import org.lwjgl.opengl.GL11;

import com.makentmgreatagain.MakeNTMGreatAgain;
import com.makentmgreatagain.blocks.BlockBrewVat;
import com.makentmgreatagain.blocks.BlockBrewVat.VatMaterial;
import com.makentmgreatagain.tileentity.TileEntityBrewVat;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.OpenGlHelper;
import net.minecraft.client.renderer.Tessellator;
import net.minecraft.client.renderer.texture.TextureMap;
import net.minecraft.client.renderer.tileentity.TileEntitySpecialRenderer;
import net.minecraft.item.ItemStack;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.IIcon;
import net.minecraft.util.ResourceLocation;
import net.minecraftforge.client.IItemRenderer;

/**
 * 敞口酿酒大桶/大缸 3D 渲染器（木/砖/铅/冰/地狱岩 5 种材质）：
 * <ul>
 *   <li>直接复用 Minecraft 原版橡木板/红砖/冰块/地狱岩与 HBM 原生铅块图集 {@link IIcon}，1:1 像素 UV 映射；</li>
 *   <li>桶内液体采用基于 16×16 麦芽汁流体纹理的灰度质感贴图叠加实时酒色（非纯色块）；</li>
 *   <li>投入桶内的配料/发酵微泡以更小像素在液面自由随机游动。</li>
 * </ul>
 */
public class RenderBrewVat extends TileEntitySpecialRenderer {

	private static final ResourceLocation TEX_LIQUID = new ResourceLocation(
			MakeNTMGreatAgain.MODID, "textures/blocks/brew_vat_liquid.png");

	@Override
	public void renderTileEntityAt(TileEntity tile, double x, double y, double z, float interp) {
		if(!(tile instanceof TileEntityBrewVat)) return;
		TileEntityBrewVat te = (TileEntityBrewVat) tile;

		GL11.glPushMatrix();
		GL11.glTranslated(x, y, z);
		boolean glow = (te.liquorData != null && te.liquorData.cherenkovGlow) || te.mashGlow;
		boolean fermenting = te.state == TileEntityBrewVat.STATE_FERMENTING;
		int solidCount = te.state == TileEntityBrewVat.STATE_LIQUOR ? te.infusedSolids : te.mashIngredients.size();
		long time = te.getWorldObj() != null ? te.getWorldObj().getTotalWorldTime() : 0L;
		int seed = (te.xCoord * 73856093) ^ (te.yCoord * 19349663) ^ (te.zCoord * 83492791);
		renderVat(te.getVatMaterial(), te.fillMb, te.liquidColor, glow, fermenting, solidCount, te.sealed, time, interp, seed);
		GL11.glPopMatrix();
	}

	public IItemRenderer getItemRenderer(final VatMaterial mat) {
		return new IItemRenderer() {
			@Override
			public boolean handleRenderType(ItemStack item, ItemRenderType type) {
				return true;
			}

			@Override
			public boolean shouldUseRenderHelper(ItemRenderType type, ItemStack item, ItemRendererHelper helper) {
				return true;
			}

			@Override
			public void renderItem(ItemRenderType type, ItemStack item, Object... data) {
				GL11.glPushMatrix();
				if(type == ItemRenderType.ENTITY || type == ItemRenderType.INVENTORY) {
					GL11.glTranslatef(-0.5F, -0.5F, -0.5F);
				}
				renderVat(mat, 0, 0xD99A3B, false, false, 0, false, 0L, 0.0F, 0);
				GL11.glPopMatrix();
			}
		};
	}

	private static void renderVat(VatMaterial mat, int fillMb, int color, boolean cherenkov,
			boolean fermenting, int solidCount, boolean sealed, long worldTime, float interp, int seed) {
		IIcon icon = BlockBrewVat.getNativeMaterialIcon(mat, 2);
		if(icon == null) return;

		Minecraft.getMinecraft().getTextureManager().bindTexture(TextureMap.locationBlocksTexture);
		GL11.glEnable(GL11.GL_TEXTURE_2D);
		GL11.glEnable(GL11.GL_LIGHTING);

		boolean icy = (mat == VatMaterial.ICE);
		if(icy) {
			GL11.glEnable(GL11.GL_BLEND);
			GL11.glBlendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA);
			GL11.glColor4f(1.0F, 1.0F, 1.0F, 0.85F);
		} else {
			GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
		}

		// 1. 16×16×16 精确像素坐标的敞口大缸（2px 厚四壁 + 3px 厚底板）
		drawBoxExactUV(icon,  0, 0,  0, 16, 16,  2);
		drawBoxExactUV(icon,  0, 0, 14, 16, 16, 16);
		drawBoxExactUV(icon,  0, 0,  2,  2, 16, 14);
		drawBoxExactUV(icon, 14, 0,  2, 16, 16, 14);
		drawBoxExactUV(icon,  2, 0,  2, 14,  3, 14);

		// 1B. 同材质内嵌式桶盖 + 齐平提手（严格使用完全相同的原生 IIcon 与 1:1 像素 UV，绝不割裂）
		if(sealed && !icy) {
			drawBoxExactUV(icon, 2, 13, 2, 14, 15, 14);
			drawBoxExactUV(icon, 6, 15, 7, 10, 16,  9);
		}

		if(icy) {
			GL11.glDisable(GL11.GL_BLEND);
		}

		// 2. 桶内 16×16 麦芽汁质感流体表面 + 实时混合酒色（不透明桶盖上后隐藏内部，冰桶半透明盖下仍可见）
		if(fillMb > 0 && (!sealed || icy)) {
			double frac = Math.max(0.05D, Math.min(1.0D, fillMb / (double) TileEntityBrewVat.MAX_CAPACITY));
			double maxLiqPx = sealed ? 12.6D : 14.7D;
			double liqY = (3.5D + frac * (maxLiqPx - 3.5D)) / 16.0D;

			float r = ((color >> 16) & 0xFF) / 255.0F;
			float g = ((color >> 8) & 0xFF) / 255.0F;
			float b = (color & 0xFF) / 255.0F;

			Minecraft.getMinecraft().getTextureManager().bindTexture(TEX_LIQUID);
			GL11.glEnable(GL11.GL_BLEND);
			GL11.glBlendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA);

			double tSec = ((worldTime % 24000L) + interp) * 0.05D;
			double uvShift = (tSec * 0.015D) % 1.0D;

			if(cherenkov) {
				float prevX = OpenGlHelper.lastBrightnessX;
				float prevY = OpenGlHelper.lastBrightnessY;
				GL11.glDisable(GL11.GL_LIGHTING);
				OpenGlHelper.setLightmapTextureCoords(OpenGlHelper.lightmapTexUnit, 240.0F, 240.0F);
				GL11.glColor4f(Math.min(1.0F, r * 0.88F + 0.12F), Math.min(1.0F, g * 0.92F + 0.14F), Math.min(1.0F, b * 0.92F + 0.18F), 0.94F);
				drawTexturedLiquidQuad(liqY, uvShift);
				OpenGlHelper.setLightmapTextureCoords(OpenGlHelper.lightmapTexUnit, prevX, prevY);
				GL11.glEnable(GL11.GL_LIGHTING);
			} else {
				GL11.glColor4f(r, g, b, 0.94F);
				drawTexturedLiquidQuad(liqY, uvShift);
			}

			// 3. 缩小的细碎漂浮料粒/气泡（按多频拟随机轨迹平滑游动，绝非机械绕圈）
			if(fermenting || solidCount > 0) {
				GL11.glDisable(GL11.GL_TEXTURE_2D);
				int specks = fermenting ? 7 : Math.min(8, solidCount + 2);
				for(int k = 0; k < specks; k++) {
					int h = hashInt(seed + k * 0x9E3779B9);
					double p1 = ((h & 0xFF) / 255.0D) * Math.PI * 2.0D;
					double p2 = (((h >> 8) & 0xFF) / 255.0D) * Math.PI * 2.0D;
					double p3 = (((h >> 16) & 0xFF) / 255.0D) * Math.PI * 2.0D;
					double p4 = (((h >> 24) & 0xFF) / 255.0D) * Math.PI * 2.0D;

					double fx1 = 0.23D + (k % 5) * 0.067D;
					double fx2 = 0.41D + (k % 3) * 0.091D;
					double fz1 = 0.19D + (k % 4) * 0.073D;
					double fz2 = 0.37D + (k % 6) * 0.059D;

					double wx = 0.62D * Math.sin(tSec * fx1 + p1) + 0.38D * Math.cos(tSec * fx2 + p2);
					double wz = 0.62D * Math.cos(tSec * fz1 + p3) + 0.38D * Math.sin(tSec * fz2 + p4);
					double sx = 0.5D + wx * 0.29D;
					double sz = 0.5D + wz * 0.29D;
					// 缩小为精致细碎像素 (0.011 .. 0.017)
					double half = fermenting ? (0.011D + (k % 3) * 0.0025D) : (0.012D + (k % 3) * 0.0028D);
					double shade = 0.48D + (k % 4) * 0.06D;

					if(fermenting && (k & 1) == 0) {
						GL11.glColor4f(Math.min(1.0F, r * 0.65F + 0.35F), Math.min(1.0F, g * 0.65F + 0.35F), Math.min(1.0F, b * 0.65F + 0.35F), 0.80F);
					} else {
						GL11.glColor4f((float) (r * shade), (float) (g * shade), (float) (b * shade), 0.88F);
					}
					drawFlatQuad(sx - half, liqY + 0.003D, sz - half, sx + half, sz + half);
				}
				GL11.glEnable(GL11.GL_TEXTURE_2D);
			}

			GL11.glDisable(GL11.GL_BLEND);
		}

		// 冰桶半透明盖在液面之后绘制，保证透过冰盖能看到里面酒液颜色
		if(sealed && icy) {
			Minecraft.getMinecraft().getTextureManager().bindTexture(TextureMap.locationBlocksTexture);
			GL11.glEnable(GL11.GL_TEXTURE_2D);
			GL11.glEnable(GL11.GL_BLEND);
			GL11.glBlendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA);
			GL11.glColor4f(1.0F, 1.0F, 1.0F, 0.82F);
			drawBoxExactUV(icon, 2, 13, 2, 14, 15, 14);
			drawBoxExactUV(icon, 6, 15, 7, 10, 16,  9);
			GL11.glDisable(GL11.GL_BLEND);
		}

		GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
	}

	private static int hashInt(int v) {
		v ^= (v >>> 16);
		v *= 0x7feb352d;
		v ^= (v >>> 15);
		v *= 0x846ca68b;
		v ^= (v >>> 16);
		return v;
	}

	private static void drawTexturedLiquidQuad(double y, double shift) {
		double min = 2.02D / 16.0D;
		double max = 13.98D / 16.0D;
		double u0 = shift;
		double u1 = shift + 0.75D;
		double v0 = shift * 0.5D;
		double v1 = v0 + 0.75D;
		Tessellator t = Tessellator.instance;
		t.startDrawingQuads();
		t.setNormal(0.0F, 1.0F, 0.0F);
		t.addVertexWithUV(min, y, max, u0, v1);
		t.addVertexWithUV(max, y, max, u1, v1);
		t.addVertexWithUV(max, y, min, u1, v0);
		t.addVertexWithUV(min, y, min, u0, v0);
		t.draw();
	}

	private static void drawFlatQuad(double x0, double y, double z0, double x1, double z1) {
		Tessellator t = Tessellator.instance;
		t.startDrawingQuads();
		t.setNormal(0.0F, 1.0F, 0.0F);
		t.addVertex(x0, y, z1);
		t.addVertex(x1, y, z1);
		t.addVertex(x1, y, z0);
		t.addVertex(x0, y, z0);
		t.draw();
	}

	/**
	 * 按 0..16 像素坐标绘制立方体，每个面自动映射原生 1:1 像素 UV，完全避免方块纹理拉伸。
	 */
	private static void drawBoxExactUV(IIcon icon, double px0, double py0, double pz0,
			double px1, double py1, double pz1) {
		double x0 = px0 / 16.0D, y0 = py0 / 16.0D, z0 = pz0 / 16.0D;
		double x1 = px1 / 16.0D, y1 = py1 / 16.0D, z1 = pz1 / 16.0D;

		double uX0 = icon.getInterpolatedU(px0);
		double uX1 = icon.getInterpolatedU(px1);
		double uZ0 = icon.getInterpolatedU(pz0);
		double uZ1 = icon.getInterpolatedU(pz1);
		double vY0 = icon.getInterpolatedV(16.0D - py1);
		double vY1 = icon.getInterpolatedV(16.0D - py0);
		double vZ0 = icon.getInterpolatedV(pz0);
		double vZ1 = icon.getInterpolatedV(pz1);

		Tessellator t = Tessellator.instance;
		t.startDrawingQuads();

		// 北 (-Z)
		t.setNormal(0.0F, 0.0F, -1.0F);
		t.addVertexWithUV(x1, y0, z0, uX0, vY1);
		t.addVertexWithUV(x0, y0, z0, uX1, vY1);
		t.addVertexWithUV(x0, y1, z0, uX1, vY0);
		t.addVertexWithUV(x1, y1, z0, uX0, vY0);

		// 南 (+Z)
		t.setNormal(0.0F, 0.0F, 1.0F);
		t.addVertexWithUV(x0, y0, z1, uX0, vY1);
		t.addVertexWithUV(x1, y0, z1, uX1, vY1);
		t.addVertexWithUV(x1, y1, z1, uX1, vY0);
		t.addVertexWithUV(x0, y1, z1, uX0, vY0);

		// 西 (-X)
		t.setNormal(-1.0F, 0.0F, 0.0F);
		t.addVertexWithUV(x0, y0, z0, uZ0, vY1);
		t.addVertexWithUV(x0, y0, z1, uZ1, vY1);
		t.addVertexWithUV(x0, y1, z1, uZ1, vY0);
		t.addVertexWithUV(x0, y1, z0, uZ0, vY0);

		// 东 (+X)
		t.setNormal(1.0F, 0.0F, 0.0F);
		t.addVertexWithUV(x1, y0, z1, uZ0, vY1);
		t.addVertexWithUV(x1, y0, z0, uZ1, vY1);
		t.addVertexWithUV(x1, y1, z0, uZ1, vY0);
		t.addVertexWithUV(x1, y1, z1, uZ0, vY0);

		// 顶 (+Y)
		t.setNormal(0.0F, 1.0F, 0.0F);
		t.addVertexWithUV(x0, y1, z1, uX0, vZ1);
		t.addVertexWithUV(x1, y1, z1, uX1, vZ1);
		t.addVertexWithUV(x1, y1, z0, uX1, vZ0);
		t.addVertexWithUV(x0, y1, z0, uX0, vZ0);

		// 底 (-Y)
		t.setNormal(0.0F, -1.0F, 0.0F);
		t.addVertexWithUV(x0, y0, z0, uX0, vZ0);
		t.addVertexWithUV(x1, y0, z0, uX1, vZ0);
		t.addVertexWithUV(x1, y0, z1, uX1, vZ1);
		t.addVertexWithUV(x0, y0, z1, uX0, vZ1);

		t.draw();
	}
}
