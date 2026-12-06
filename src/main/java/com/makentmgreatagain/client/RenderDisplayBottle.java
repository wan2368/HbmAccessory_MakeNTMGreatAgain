package com.makentmgreatagain.client;

import org.lwjgl.opengl.GL11;

import com.makentmgreatagain.brew.BrewData;
import com.makentmgreatagain.tileentity.TileEntityDisplayBottle;

import net.minecraft.client.renderer.OpenGlHelper;
import net.minecraft.client.renderer.Tessellator;
import net.minecraft.client.renderer.tileentity.TileEntitySpecialRenderer;
import net.minecraft.tileentity.TileEntity;

/**
 * 桌面 3D 展示酒瓶 TESR：支持单格错落渲染 1~4 瓶酒，每瓶独立渲染酒液染色、评级封蜡、酒标与切伦科夫辉光。
 */
public class RenderDisplayBottle extends TileEntitySpecialRenderer {

	private static final int SEGMENTS = 12;
	/** 酒瓶等比放大至接近 1 格高（原高 0.655 × 1.44 ≈ 0.94 格，视觉更饱满） */
	private static final float SCALE_XZ = 1.38F;
	private static final float SCALE_Y = 1.44F;

	@Override
	public void renderTileEntityAt(TileEntity tile, double x, double y, double z, float interp) {
		if(!(tile instanceof TileEntityDisplayBottle)) return;
		TileEntityDisplayBottle te = (TileEntityDisplayBottle) tile;
		int count = te.getCount();
		if(count <= 0) return;

		GL11.glPushMatrix();
		GL11.glTranslated(x + 0.5D, y, z + 0.5D);
		GL11.glDisable(GL11.GL_TEXTURE_2D);
		GL11.glEnable(GL11.GL_LIGHTING);
		GL11.glEnable(GL11.GL_BLEND);
		GL11.glBlendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA);
		GL11.glDisable(GL11.GL_CULL_FACE);

		for(int i = 0; i < count; i++) {
			GL11.glPushMatrix();
			GL11.glTranslated(te.getOffsetX(i), 0.0D, te.getOffsetZ(i));
			GL11.glRotatef(-te.getYawAt(i), 0.0F, 1.0F, 0.0F);
			GL11.glScalef(SCALE_XZ, SCALE_Y, SCALE_XZ);
			renderSingleBottle(te.getBrewDataAt(i));
			GL11.glPopMatrix();
		}

		GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
		GL11.glEnable(GL11.GL_CULL_FACE);
		GL11.glDisable(GL11.GL_BLEND);
		GL11.glEnable(GL11.GL_TEXTURE_2D);
		GL11.glPopMatrix();
	}

	private static void renderSingleBottle(BrewData data) {
		// 1. 内部酒液
		if(data != null) {
			float r = ((data.color >> 16) & 0xFF) / 255.0F;
			float g = ((data.color >> 8) & 0xFF) / 255.0F;
			float b = (data.color & 0xFF) / 255.0F;

			if(data.cherenkovGlow) {
				float prevX = OpenGlHelper.lastBrightnessX;
				float prevY = OpenGlHelper.lastBrightnessY;
				GL11.glDisable(GL11.GL_LIGHTING);
				OpenGlHelper.setLightmapTextureCoords(OpenGlHelper.lightmapTexUnit, 240.0F, 240.0F);
				GL11.glColor4f(Math.min(1.0F, r * 0.85F + 0.15F), Math.min(1.0F, g * 0.90F + 0.20F), Math.min(1.0F, b * 0.90F + 0.25F), 0.92F);
				drawFrustum(0.025D, 0.34D, 0.118D, 0.118D, true, true);
				drawFrustum(0.34D, 0.42D, 0.118D, 0.068D, false, true);
				OpenGlHelper.setLightmapTextureCoords(OpenGlHelper.lightmapTexUnit, prevX, prevY);
				GL11.glEnable(GL11.GL_LIGHTING);
			} else {
				GL11.glColor4f(r, g, b, 0.90F);
				drawFrustum(0.025D, 0.34D, 0.118D, 0.118D, true, true);
				drawFrustum(0.34D, 0.42D, 0.118D, 0.068D, false, true);
			}
		}

		// 2. 封蜡瓶盖与正面酒标
		if(data != null) {
			float sr = ((data.sealColor >> 16) & 0xFF) / 255.0F;
			float sg = ((data.sealColor >> 8) & 0xFF) / 255.0F;
			float sb = (data.sealColor & 0xFF) / 255.0F;
			GL11.glColor4f(sr, sg, sb, 0.98F);
			drawFrustum(0.565D, 0.655D, 0.056D, 0.054D, true, true);
			drawLabelBand(0.12D, 0.30D, 0.146D, sr, sg, sb);
		} else {
			GL11.glColor4f(0.55F, 0.42F, 0.28F, 0.90F);
			drawFrustum(0.58D, 0.64D, 0.044D, 0.042D, true, true);
		}

		// 3. 外层半透明玻璃瓶体
		GL11.glDepthMask(false);
		GL11.glColor4f(0.84F, 0.93F, 0.96F, 0.34F);
		drawFrustum(0.002D, 0.025D, 0.142D, 0.142D, true, false);
		drawFrustum(0.025D, 0.365D, 0.142D, 0.142D, false, false);
		drawFrustum(0.365D, 0.470D, 0.142D, 0.054D, false, false);
		drawFrustum(0.470D, 0.600D, 0.054D, 0.050D, false, false);
		drawFrustum(0.600D, 0.625D, 0.058D, 0.058D, true, true);
		GL11.glDepthMask(true);
	}

	private static void drawFrustum(double y0, double y1, double r0, double r1, boolean capBottom, boolean capTop) {
		Tessellator t = Tessellator.instance;
		t.startDrawing(GL11.GL_QUAD_STRIP);
		for(int i = 0; i <= SEGMENTS; i++) {
			double a = (i % SEGMENTS) * (Math.PI * 2.0D / SEGMENTS);
			double cos = Math.cos(a);
			double sin = Math.sin(a);
			t.setNormal((float) cos, 0.15F, (float) sin);
			t.addVertex(cos * r0, y0, sin * r0);
			t.addVertex(cos * r1, y1, sin * r1);
		}
		t.draw();

		if(capTop && r1 > 0.001D) {
			t.startDrawing(GL11.GL_TRIANGLE_FAN);
			t.setNormal(0.0F, 1.0F, 0.0F);
			t.addVertex(0.0D, y1, 0.0D);
			for(int i = 0; i <= SEGMENTS; i++) {
				double a = (i % SEGMENTS) * (Math.PI * 2.0D / SEGMENTS);
				t.addVertex(Math.cos(a) * r1, y1, Math.sin(a) * r1);
			}
			t.draw();
		}
		if(capBottom && r0 > 0.001D) {
			t.startDrawing(GL11.GL_TRIANGLE_FAN);
			t.setNormal(0.0F, -1.0F, 0.0F);
			t.addVertex(0.0D, y0, 0.0D);
			for(int i = SEGMENTS; i >= 0; i--) {
				double a = (i % SEGMENTS) * (Math.PI * 2.0D / SEGMENTS);
				t.addVertex(Math.cos(a) * r0, y0, Math.sin(a) * r0);
			}
			t.draw();
		}
	}

	private static void drawLabelBand(double y0, double y1, double radius, float sr, float sg, float sb) {
		int arcSteps = 4;
		double halfArc = Math.PI * 0.36D;
		double startA = Math.PI * 0.5D - halfArc;

		GL11.glColor4f(0.94F, 0.91F, 0.82F, 0.96F);
		drawArcStrip(y0 + 0.02D, y1 - 0.02D, radius, startA, halfArc * 2.0D, arcSteps);

		GL11.glColor4f(sr, sg, sb, 0.98F);
		drawArcStrip(y0, y0 + 0.02D, radius + 0.001D, startA, halfArc * 2.0D, arcSteps);
		drawArcStrip(y1 - 0.02D, y1, radius + 0.001D, startA, halfArc * 2.0D, arcSteps);
	}

	private static void drawArcStrip(double y0, double y1, double r, double startA, double spanA, int steps) {
		Tessellator t = Tessellator.instance;
		t.startDrawing(GL11.GL_QUAD_STRIP);
		for(int i = 0; i <= steps; i++) {
			double a = startA + spanA * i / (double) steps;
			double cos = Math.cos(a);
			double sin = Math.sin(a);
			t.setNormal((float) cos, 0.0F, (float) sin);
			t.addVertex(cos * r, y0, sin * r);
			t.addVertex(cos * r, y1, sin * r);
		}
		t.draw();
	}
}
