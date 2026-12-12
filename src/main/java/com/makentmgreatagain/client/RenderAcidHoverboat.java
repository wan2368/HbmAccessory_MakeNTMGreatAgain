package com.makentmgreatagain.client;

import org.lwjgl.opengl.GL11;

import com.makentmgreatagain.europa.EntityAcidHoverboat;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import net.minecraft.client.renderer.Tessellator;
import net.minecraft.client.renderer.entity.Render;
import net.minecraft.entity.Entity;
import net.minecraft.util.ResourceLocation;

/**
 * 欧罗巴「耐酸钛铅气垫船」HBM 工业风格多部件 3D 渲染器：
 * <ul>
 *   <li>底层厚重黑胶耐酸气垫围裙；</li>
 *   <li>铅钛装甲船体 + 工业黄黑警示侧条 + 前倾船艏防浪板；</li>
 *   <li>开放式工业驾驶舱、倾斜青色挡风罩与仪表台；</li>
 *   <li>尾部双导管风扇推进器（带随油门实时旋转的金属桨叶）。</li>
 * </ul>
 */
@SideOnly(Side.CLIENT)
public class RenderAcidHoverboat extends Render {

	private static final ResourceLocation WHITE_TEX = new ResourceLocation("textures/misc/white.png");

	@Override
	protected ResourceLocation getEntityTexture(Entity entity) {
		return WHITE_TEX;
	}

	@Override
	public void doRender(Entity entity, double x, double y, double z, float yaw, float partialTicks) {
		if(!(entity instanceof EntityAcidHoverboat)) return;
		EntityAcidHoverboat boat = (EntityAcidHoverboat) entity;

		float interpYaw = boat.prevRotationYaw + (boat.rotationYaw - boat.prevRotationYaw) * partialTicks;
		float interpPitch = boat.prevRotationPitch + (boat.rotationPitch - boat.prevRotationPitch) * partialTicks;
		float fanDeg = boat.getInterpolatedFanAngle(partialTicks);

		GL11.glPushMatrix();
		GL11.glTranslated(x, y, z);
		// Minecraft 实体航向：yaw=0 朝 +Z
		GL11.glRotatef(-interpYaw, 0.0F, 1.0F, 0.0F);
		GL11.glRotatef(interpPitch, 1.0F, 0.0F, 0.0F);

		GL11.glDisable(GL11.GL_TEXTURE_2D);
		GL11.glDisable(GL11.GL_CULL_FACE);

		// 1. 底层黑色耐酸橡胶气垫围裙（充气双层倒角感）
		drawBox(-0.88D, 0.00D, -1.25D, 0.88D, 0.22D, 1.25D, 0.14F, 0.15F, 0.17F);
		drawBox(-0.92D, 0.06D, -1.12D, 0.92D, 0.20D, 1.12D, 0.18F, 0.19F, 0.22F);
		// 船艏斜收橡胶前裙
		drawBox(-0.72D, 0.02D, 1.22D, 0.72D, 0.22D, 1.44D, 0.16F, 0.17F, 0.19F);

		// 2. 铅钛耐酸主甲板与船壳
		drawBox(-0.80D, 0.22D, -1.16D, 0.80D, 0.42D, 1.18D, 0.46F, 0.51F, 0.56F);
		// 船艏装甲楔形防浪鼻
		drawBox(-0.66D, 0.22D, 1.18D, 0.66D, 0.40D, 1.42D, 0.40F, 0.45F, 0.50F);
		drawBox(-0.50D, 0.26D, 1.42D, 0.50D, 0.38D, 1.54D, 0.34F, 0.38F, 0.43F);

		// 3. 左右舷墙与黄黑工业警示防撞条
		drawBox(-0.82D, 0.42D, -0.95D, -0.66D, 0.62D, 0.95D, 0.38F, 0.42F, 0.47F);
		drawBox( 0.66D, 0.42D, -0.95D,  0.82D, 0.62D, 0.95D, 0.38F, 0.42F, 0.47F);
		// 警示黄条纹分段
		for(int s = 0; s < 4; s++) {
			double zs = -0.82D + s * 0.46D;
			drawBox(-0.835D, 0.27D, zs, -0.80D, 0.37D, zs + 0.24D, 0.88F, 0.72F, 0.16F);
			drawBox( 0.80D,  0.27D, zs,  0.835D, 0.37D, zs + 0.24D, 0.88F, 0.72F, 0.16F);
		}

		// 4. 驾驶台、座椅与挡风玻璃
		drawBox(-0.56D, 0.42D, 0.62D, 0.56D, 0.66D, 0.96D, 0.30F, 0.34F, 0.38F);
		// 仪表盘青绿指示屏
		drawBox(-0.32D, 0.54D, 0.59D, 0.32D, 0.64D, 0.63D, 0.25F, 0.78F, 0.72F);
		// 驾驶座背垫
		drawBox(-0.34D, 0.42D, -0.44D, 0.34D, 0.74D, -0.30D, 0.22F, 0.23F, 0.25F);
		// 前倾透明青蓝防酸挡风罩
		GL11.glEnable(GL11.GL_BLEND);
		GL11.glBlendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA);
		drawBoxAlpha(-0.54D, 0.66D, 0.74D, 0.54D, 0.92D, 0.80D, 0.45F, 0.84F, 0.92F, 0.62F);
		GL11.glDisable(GL11.GL_BLEND);

		// 5. 尾部双导管工业推进风扇（左右各一具）
		drawFanDuct(-0.42D, 0.76D, -1.04D, fanDeg);
		drawFanDuct( 0.42D, 0.76D, -1.04D, -fanDeg);
		// 风扇底座支架
		drawBox(-0.68D, 0.42D, -1.16D, 0.68D, 0.50D, -0.84D, 0.26F, 0.29F, 0.33F);

		GL11.glEnable(GL11.GL_CULL_FACE);
		GL11.glEnable(GL11.GL_TEXTURE_2D);
		GL11.glPopMatrix();
	}

	private static void drawFanDuct(double cx, double cy, double cz, float bladeAngle) {
		double r = 0.28D;
		double t = 0.055D;
		double halfLen = 0.16D;
		// 方形工业导风罩四壁
		drawBox(cx - r, cy + r - t, cz - halfLen, cx + r, cy + r, cz + halfLen, 0.32F, 0.36F, 0.41F);
		drawBox(cx - r, cy - r, cz - halfLen, cx + r, cy - r + t, cz + halfLen, 0.28F, 0.32F, 0.36F);
		drawBox(cx - r, cy - r + t, cz - halfLen, cx - r + t, cy + r - t, cz + halfLen, 0.30F, 0.34F, 0.39F);
		drawBox(cx + r - t, cy - r + t, cz - halfLen, cx + r, cy + r - t, cz + halfLen, 0.30F, 0.34F, 0.39F);
		// 中央尾舵片
		drawBox(cx - 0.025D, cy - r + 0.05D, cz - halfLen - 0.14D, cx + 0.025D, cy + r - 0.05D, cz - halfLen, 0.85F, 0.68F, 0.15F);

		// 旋转金属桨叶
		GL11.glPushMatrix();
		GL11.glTranslated(cx, cy, cz);
		GL11.glRotatef(bladeAngle, 0.0F, 0.0F, 1.0F);
		drawBox(-0.20D, -0.032D, -0.025D, 0.20D, 0.032D, 0.025D, 0.72F, 0.76F, 0.80F);
		drawBox(-0.032D, -0.20D, -0.025D, 0.032D, 0.20D, 0.025D, 0.72F, 0.76F, 0.80F);
		drawBox(-0.06D, -0.06D, -0.06D, 0.06D, 0.06D, 0.06D, 0.22F, 0.24F, 0.27F);
		GL11.glPopMatrix();
	}

	private static void drawBox(double x0, double y0, double z0, double x1, double y1, double z1,
			float r, float g, float b) {
		drawBoxAlpha(x0, y0, z0, x1, y1, z1, r, g, b, 1.0F);
	}

	private static void drawBoxAlpha(double x0, double y0, double z0, double x1, double y1, double z1,
			float r, float g, float b, float a) {
		Tessellator t = Tessellator.instance;
		t.startDrawingQuads();
		// 顶面 (+Y) 最亮
		t.setColorRGBA_F(r, g, b, a);
		t.setNormal(0.0F, 1.0F, 0.0F);
		t.addVertex(x0, y1, z1); t.addVertex(x1, y1, z1); t.addVertex(x1, y1, z0); t.addVertex(x0, y1, z0);
		// 底面 (-Y) 暗部
		t.setColorRGBA_F(r * 0.60F, g * 0.60F, b * 0.60F, a);
		t.setNormal(0.0F, -1.0F, 0.0F);
		t.addVertex(x0, y0, z0); t.addVertex(x1, y0, z0); t.addVertex(x1, y0, z1); t.addVertex(x0, y0, z1);
		// 左右侧面 (X)
		t.setColorRGBA_F(r * 0.80F, g * 0.80F, b * 0.80F, a);
		t.setNormal(-1.0F, 0.0F, 0.0F);
		t.addVertex(x0, y0, z0); t.addVertex(x0, y0, z1); t.addVertex(x0, y1, z1); t.addVertex(x0, y1, z0);
		t.setNormal(1.0F, 0.0F, 0.0F);
		t.addVertex(x1, y0, z1); t.addVertex(x1, y0, z0); t.addVertex(x1, y1, z0); t.addVertex(x1, y1, z1);
		// 前后端面 (Z)
		t.setColorRGBA_F(r * 0.90F, g * 0.90F, b * 0.90F, a);
		t.setNormal(0.0F, 0.0F, 1.0F);
		t.addVertex(x0, y0, z1); t.addVertex(x1, y0, z1); t.addVertex(x1, y1, z1); t.addVertex(x0, y1, z1);
		t.setNormal(0.0F, 0.0F, -1.0F);
		t.addVertex(x1, y0, z0); t.addVertex(x0, y0, z0); t.addVertex(x0, y1, z0); t.addVertex(x1, y1, z0);
		t.draw();
	}
}
