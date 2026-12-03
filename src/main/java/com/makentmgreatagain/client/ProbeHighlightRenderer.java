package com.makentmgreatagain.client;

import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.OpenGlHelper;
import net.minecraft.client.renderer.Tessellator;
import net.minecraft.entity.EntityLivingBase;
import net.minecraftforge.client.event.RenderWorldLastEvent;
import org.lwjgl.opengl.GL11;

/**
 * 投送探头目标格子的世界标红闪烁高亮（客户端，持续指定毫秒后自动消失）。
 */
@SideOnly(Side.CLIENT)
public class ProbeHighlightRenderer {

	private static boolean active = false;
	private static int targetDim;
	private static int targetX, targetY, targetZ;
	private static long startMs;
	private static long expireMs;

	public static void highlight(int dim, int x, int y, int z, long durationMs) {
		long now = Minecraft.getSystemTime();
		targetDim = dim;
		targetX = x;
		targetY = y;
		targetZ = z;
		startMs = now;
		expireMs = now + Math.max(500L, durationMs);
		active = true;
	}

	@SubscribeEvent
	public void onRenderWorldLast(RenderWorldLastEvent event) {
		if(!active) return;
		Minecraft mc = Minecraft.getMinecraft();
		if(mc.theWorld == null || mc.renderViewEntity == null) {
			active = false;
			return;
		}
		long now = Minecraft.getSystemTime();
		if(now >= expireMs || mc.theWorld.provider.dimensionId != targetDim) {
			active = false;
			return;
		}

		EntityLivingBase cam = mc.renderViewEntity;
		double cx = cam.lastTickPosX + (cam.posX - cam.lastTickPosX) * event.partialTicks;
		double cy = cam.lastTickPosY + (cam.posY - cam.lastTickPosY) * event.partialTicks;
		double cz = cam.lastTickPosZ + (cam.posZ - cam.lastTickPosZ) * event.partialTicks;

		// 闪烁脉冲：约 3Hz 呼吸闪烁，最后 0.4s 平滑淡出
		double elapsed = (now - startMs) * 0.001D;
		double remain = (expireMs - now) * 0.001D;
		float pulse = 0.45F + 0.55F * (float) (0.5D + 0.5D * Math.sin(elapsed * 18.0D));
		float fade = remain < 0.4D ? (float) (remain / 0.4D) : 1.0F;
		float fillAlpha = 0.34F * pulse * fade;
		float lineAlpha = 0.95F * pulse * fade;

		double x0 = targetX - cx - 0.01D;
		double y0 = targetY - cy - 0.01D;
		double z0 = targetZ - cz - 0.01D;
		double x1 = targetX - cx + 1.01D;
		double y1 = targetY - cy + 1.01D;
		double z1 = targetZ - cz + 1.01D;

		GL11.glPushAttrib(GL11.GL_ALL_ATTRIB_BITS);
		GL11.glPushMatrix();
		GL11.glDisable(GL11.GL_TEXTURE_2D);
		GL11.glDisable(GL11.GL_LIGHTING);
		GL11.glDisable(GL11.GL_DEPTH_TEST);
		GL11.glDisable(GL11.GL_CULL_FACE);
		GL11.glDepthMask(false);
		GL11.glEnable(GL11.GL_BLEND);
		OpenGlHelper.glBlendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA, 1, 0);

		// 1. 半透明红色填充盒
		Tessellator t = Tessellator.instance;
		t.startDrawingQuads();
		t.setColorRGBA_F(1.0F, 0.12F, 0.12F, fillAlpha);
		// Bottom / Top
		t.addVertex(x0, y0, z0); t.addVertex(x1, y0, z0); t.addVertex(x1, y0, z1); t.addVertex(x0, y0, z1);
		t.addVertex(x0, y1, z1); t.addVertex(x1, y1, z1); t.addVertex(x1, y1, z0); t.addVertex(x0, y1, z0);
		// North / South
		t.addVertex(x0, y0, z0); t.addVertex(x0, y1, z0); t.addVertex(x1, y1, z0); t.addVertex(x1, y0, z0);
		t.addVertex(x1, y0, z1); t.addVertex(x1, y1, z1); t.addVertex(x0, y1, z1); t.addVertex(x0, y0, z1);
		// West / East
		t.addVertex(x0, y0, z1); t.addVertex(x0, y1, z1); t.addVertex(x0, y1, z0); t.addVertex(x0, y0, z0);
		t.addVertex(x1, y0, z0); t.addVertex(x1, y1, z0); t.addVertex(x1, y1, z1); t.addVertex(x1, y0, z1);
		t.draw();

		// 2. 高亮红边框
		GL11.glLineWidth(2.5F);
		t.startDrawing(GL11.GL_LINES);
		t.setColorRGBA_F(1.0F, 0.2F, 0.2F, lineAlpha);
		// Bottom 4 edges
		t.addVertex(x0, y0, z0); t.addVertex(x1, y0, z0);
		t.addVertex(x1, y0, z0); t.addVertex(x1, y0, z1);
		t.addVertex(x1, y0, z1); t.addVertex(x0, y0, z1);
		t.addVertex(x0, y0, z1); t.addVertex(x0, y0, z0);
		// Top 4 edges
		t.addVertex(x0, y1, z0); t.addVertex(x1, y1, z0);
		t.addVertex(x1, y1, z0); t.addVertex(x1, y1, z1);
		t.addVertex(x1, y1, z1); t.addVertex(x0, y1, z1);
		t.addVertex(x0, y1, z1); t.addVertex(x0, y1, z0);
		// Vertical 4 edges
		t.addVertex(x0, y0, z0); t.addVertex(x0, y1, z0);
		t.addVertex(x1, y0, z0); t.addVertex(x1, y1, z0);
		t.addVertex(x1, y0, z1); t.addVertex(x1, y1, z1);
		t.addVertex(x0, y0, z1); t.addVertex(x0, y1, z1);
		t.draw();

		GL11.glPopMatrix();
		GL11.glPopAttrib();
		GL11.glColor4f(1F, 1F, 1F, 1F);
	}
}
