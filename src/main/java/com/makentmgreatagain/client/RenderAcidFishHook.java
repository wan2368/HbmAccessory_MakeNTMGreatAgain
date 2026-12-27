package com.makentmgreatagain.client;

import java.nio.FloatBuffer;

import org.lwjgl.BufferUtils;
import org.lwjgl.opengl.GL11;

import com.makentmgreatagain.europa.EntityAcidFishHook;
import com.makentmgreatagain.europa.ItemAcidFishingRod;

import cpw.mods.fml.common.eventhandler.EventPriority;
import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import net.minecraft.block.material.Material;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.ActiveRenderInfo;
import net.minecraft.client.renderer.OpenGlHelper;
import net.minecraft.client.renderer.Tessellator;
import net.minecraft.client.renderer.entity.Render;
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.projectile.EntityFishHook;
import net.minecraft.item.ItemStack;
import net.minecraft.util.MathHelper;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.Vec3;
import net.minecraftforge.client.event.RenderPlayerEvent;

/**
 * 耐酸钓竿浮标与耐酸聚合物钓线渲染器：
 * <ul>
 *   <li>3D 微型工业浮标以吃水线为基准渲染：暗铅配重半浸液面下，全亮冷光青绿浮囊贴水发光；
 *       在水中呈现柔和自然起伏与微晃，咬钩时明显急沉入水并伴随高频抖动；</li>
 *   <li>第一人称钓线按玩家当前实时 FOV（含疾跑动态 FOV 缩放）对固定 70&deg; 手部渲染空间做精确透视换算，
 *       确保 70&deg;~110&deg; 全广角下钓线始终紧贴右手竿尖不悬空分离；</li>
 *   <li>采用真实重力垂链线（向下垂弧），即使浮标高于玩家也不会违背重力向上反弓。</li>
 * </ul>
 */
@SideOnly(Side.CLIENT)
public class RenderAcidFishHook extends Render {

	private static final double HAND_TAN_HALF_FOV = Math.tan(Math.toRadians(35.0D)); // 1.7.10 renderHand 固定 70°
	private static final double HAND_TAN_HALF_FOV_WATER = Math.tan(Math.toRadians(30.0D)); // 水下 renderHand 60°
	private static final FloatBuffer PROJ_BUF = BufferUtils.createFloatBuffer(16);

	@Override
	public void doRender(Entity entity, double x, double y, double z, float yaw, float partialTicks) {
		if(!(entity instanceof EntityAcidFishHook)) return;
		EntityAcidFishHook hook = (EntityAcidFishHook) entity;

		boolean inWater = hook.isInWaterClient();
		boolean inAcid = hook.isInAcidSeaClient();
		boolean catching = hook.isCatchingClient();
		float animTime = hook.ticksExisted + partialTicks;
		float dip = hook.prevClientDipProgress + (hook.clientDipProgress - hook.prevClientDipProgress) * partialTicks;
		float pulse = 0.85F + 0.15F * MathHelper.sin(animTime * (catching ? 0.70F : 0.22F));

		// 水面自然起伏 + 咬钩明显急沉入水
		double bobY = 0.0D;
		float tiltX = 0.0F;
		float tiltZ = 0.0F;
		if(inWater) {
			bobY = MathHelper.sin(animTime * 0.16F) * 0.015D;
			tiltX = MathHelper.sin(animTime * 0.13F) * 3.0F;
			tiltZ = MathHelper.cos(animTime * 0.11F) * 3.0F;
		}
		if(dip > 0.001F) {
			bobY -= (double) dip * 0.15D;
			bobY += MathHelper.sin(animTime * 1.45F) * 0.024D * (double) dip;
			tiltX += MathHelper.sin(animTime * 1.25F) * 11.0F * dip;
			tiltZ += MathHelper.cos(animTime * 1.35F) * 11.0F * dip;
		}

		GL11.glPushMatrix();
		GL11.glTranslated(x, y + bobY, z);
		if(tiltX != 0.0F) GL11.glRotatef(tiltX, 1.0F, 0.0F, 0.0F);
		if(tiltZ != 0.0F) GL11.glRotatef(tiltZ, 0.0F, 0.0F, 1.0F);
		GL11.glDisable(GL11.GL_TEXTURE_2D);
		GL11.glDisable(GL11.GL_LIGHTING);
		GL11.glDisable(GL11.GL_CULL_FACE);

		// 1. 下半暗铅配重底壳（y - 0.12 .. y + 0.00，半浸入液面下）
		drawBox(-0.070D, -0.12D, -0.070D, 0.070D, 0.00D, 0.070D, 0.18F, 0.21F, 0.24F);
		// 2. 顶部暗钢标杆与挂环（y + 0.10 .. y + 0.18）
		drawBox(-0.028D, 0.10D, -0.028D, 0.028D, 0.18D, 0.028D, 0.34F, 0.39F, 0.43F);

		// 3. 中段冷光浮囊（y + 0.00 .. y + 0.10，压在水线上全亮发光）
		float prevLmX = OpenGlHelper.lastBrightnessX;
		float prevLmY = OpenGlHelper.lastBrightnessY;
		OpenGlHelper.setLightmapTextureCoords(OpenGlHelper.lightmapTexUnit, 240.0F, 240.0F);
		if(catching) {
			drawBox(-0.088D, 0.00D, -0.088D, 0.088D, 0.10D, 0.088D, 0.55F * pulse, 1.00F, 0.72F * pulse);
		} else if(inAcid) {
			drawBox(-0.084D, 0.00D, -0.084D, 0.084D, 0.10D, 0.084D, 0.24F * pulse, 0.96F * pulse, 0.68F * pulse);
		} else {
			drawBox(-0.080D, 0.00D, -0.080D, 0.080D, 0.10D, 0.080D, 0.18F, 0.72F, 0.62F);
		}
		OpenGlHelper.setLightmapTextureCoords(OpenGlHelper.lightmapTexUnit, prevLmX, prevLmY);

		GL11.glEnable(GL11.GL_CULL_FACE);
		GL11.glEnable(GL11.GL_LIGHTING);
		GL11.glEnable(GL11.GL_TEXTURE_2D);
		GL11.glPopMatrix();

		// 4. 绘制耐酸聚合物钓线（多人服自动通过 DataWatcher 延迟解析垂钓者）
		EntityPlayer angler = hook.resolveAnglerClient();
		if(angler != null) {
			Minecraft mc = Minecraft.getMinecraft();
			boolean isFirstPersonSelf = (this.renderManager.options.thirdPersonView == 0 && angler == mc.thePlayer);

			double ax;
			double ay;
			double az;
			if(isFirstPersonSelf) {
				// 直接读取当前 OpenGL 投影矩阵 [5] = cot(实际世界FOV/2)，精确涵盖广角/飞行/疾跑/水下与全部模组动态 FOV；
				// 同时计入 EntityRenderer.orientCamera 的 -0.1F Z 轴偏移，使钓线严丝合缝锁死在右手竿尖像素上。
				PROJ_BUF.clear();
				GL11.glGetFloat(GL11.GL_PROJECTION_MATRIX, PROJ_BUF);
				float projY = PROJ_BUF.get(5);
				double worldTan = (projY > 0.05F)
						? (1.0D / (double) projY)
						: Math.tan(Math.toRadians(MathHelper.clamp_float(mc.gameSettings.fovSetting, 30.0F, 150.0F) * 0.5D));
				boolean eyesInWater = (mc.theWorld != null
						&& ActiveRenderInfo.getBlockAtEntityViewpoint(mc.theWorld, angler, partialTicks).getMaterial() == Material.water);
				double handTan = eyesInWater ? HAND_TAN_HALF_FOV_WATER : HAND_TAN_HALF_FOV;
				double fovScale = worldTan / handTan;

				float swing = angler.getSwingProgress(partialTicks);
				float swingSin = MathHelper.sin(MathHelper.sqrt_float(swing) * (float) Math.PI);
				Vec3 tip = Vec3.createVectorHelper(-0.54D * fovScale, -0.012D * fovScale, 0.80D);
				tip.rotateAroundX(-(angler.prevRotationPitch + (angler.rotationPitch - angler.prevRotationPitch) * partialTicks) * (float) Math.PI / 180.0F);
				tip.rotateAroundY(-(angler.prevRotationYaw + (angler.rotationYaw - angler.prevRotationYaw) * partialTicks) * (float) Math.PI / 180.0F);
				tip.rotateAroundY(swingSin * 0.5F);
				tip.rotateAroundX(-swingSin * 0.7F);

				ax = angler.prevPosX + (angler.posX - angler.prevPosX) * (double) partialTicks + tip.xCoord;
				ay = angler.prevPosY + (angler.posY - angler.prevPosY) * (double) partialTicks + tip.yCoord;
				az = angler.prevPosZ + (angler.posZ - angler.prevPosZ) * (double) partialTicks + tip.zCoord;
			} else {
				double eyeOffset = (angler == mc.thePlayer) ? 0.0D : (double) angler.getEyeHeight();
				float bodyYaw = (angler.prevRenderYawOffset + (angler.renderYawOffset - angler.prevRenderYawOffset) * partialTicks) * (float) Math.PI / 180.0F;
				double sinY = (double) MathHelper.sin(bodyYaw);
				double cosY = (double) MathHelper.cos(bodyYaw);
				ax = angler.prevPosX + (angler.posX - angler.prevPosX) * (double) partialTicks - cosY * 0.35D - sinY * 0.85D;
				ay = angler.prevPosY + eyeOffset + (angler.posY - angler.prevPosY) * (double) partialTicks - 0.45D;
				az = angler.prevPosZ + (angler.posZ - angler.prevPosZ) * (double) partialTicks - sinY * 0.35D + cosY * 0.85D;
			}

			// 钓线浮标端精确绑在暗钢顶针最顶端（随漂浮与咬钩下沉实时联动）
			double attachOffsetY = bobY + 0.17D;
			double hx = hook.prevPosX + (hook.posX - hook.prevPosX) * (double) partialTicks;
			double hy = hook.prevPosY + (hook.posY - hook.prevPosY) * (double) partialTicks + attachOffsetY;
			double hz = hook.prevPosZ + (hook.posZ - hook.prevPosZ) * (double) partialTicks;
			double dx = ax - hx;
			double dy = ay - hy;
			double dz = az - hz;

			// 真实重力垂链线（始终向下自然垂弧，咬钩时绷紧拉直，绝不向上反弓）
			double horizDist = Math.sqrt(dx * dx + dz * dz);
			double sag = Math.min(0.45D, horizDist * 0.032D) * (1.0D - 0.72D * (double) dip);

			GL11.glDisable(GL11.GL_TEXTURE_2D);
			GL11.glDisable(GL11.GL_LIGHTING);
			GL11.glLineWidth(1.5F);
			Tessellator tess = Tessellator.instance;
			tess.startDrawing(GL11.GL_LINE_STRIP);
			if(catching) {
				tess.setColorOpaque_I(0x55E8B0);
			} else if(inAcid) {
				tess.setColorOpaque_I(0x2F5E5B);
			} else {
				tess.setColorOpaque_I(0x222A30);
			}
			int segs = 16;
			for(int i = 0; i <= segs; i++) {
				double t = (double) i / (double) segs;
				double sagDrop = sag * 4.0D * t * (1.0D - t);
				tess.addVertex(
						x + dx * t,
						y + attachOffsetY + dy * t - sagDrop,
						z + dz * t);
			}
			tess.draw();
			GL11.glLineWidth(1.0F);
			GL11.glEnable(GL11.GL_LIGHTING);
			GL11.glEnable(GL11.GL_TEXTURE_2D);
		}
	}

	private static void drawBox(double x0, double y0, double z0, double x1, double y1, double z1,
			float r, float g, float b) {
		Tessellator t = Tessellator.instance;
		t.startDrawingQuads();
		// 顶面
		t.setColorOpaque_F(r, g, b);
		t.addVertex(x0, y1, z0); t.addVertex(x0, y1, z1); t.addVertex(x1, y1, z1); t.addVertex(x1, y1, z0);
		// 底面
		t.setColorOpaque_F(r * 0.65F, g * 0.65F, b * 0.65F);
		t.addVertex(x0, y0, z0); t.addVertex(x1, y0, z0); t.addVertex(x1, y0, z1); t.addVertex(x0, y0, z1);
		// 北/南面
		t.setColorOpaque_F(r * 0.85F, g * 0.85F, b * 0.85F);
		t.addVertex(x0, y0, z0); t.addVertex(x0, y1, z0); t.addVertex(x1, y1, z0); t.addVertex(x1, y0, z0);
		t.addVertex(x0, y0, z1); t.addVertex(x1, y0, z1); t.addVertex(x1, y1, z1); t.addVertex(x0, y1, z1);
		// 西/东面
		t.setColorOpaque_F(r * 0.78F, g * 0.78F, b * 0.78F);
		t.addVertex(x0, y0, z0); t.addVertex(x0, y0, z1); t.addVertex(x0, y1, z1); t.addVertex(x0, y1, z0);
		t.addVertex(x1, y0, z0); t.addVertex(x1, y1, z0); t.addVertex(x1, y1, z1); t.addVertex(x1, y0, z1);
		t.draw();
	}

	@Override
	protected ResourceLocation getEntityTexture(Entity entity) {
		return null;
	}

	/**
	 * 第三人称防木棍替换守卫：
	 * 原版 1.7.10 {@code RenderPlayer.renderEquippedItems} 只要检测到 {@code player.fishEntity != null}
	 * 就会硬编码把玩家手持物品替换成原版木棍 ({@code Items.stick})。
	 * 本守卫在 Specials.Pre 临时暂存并置空 {@code fishEntity}，同时打开 {@link ItemAcidFishingRod#renderingCastThirdPerson}，
	 * 让第三人称（含多人联机中观察队友）完整渲染出真实耐酸钓竿抛竿贴图与附魔光效，随后在 Specials.Post 立即复原。
	 */
	@SideOnly(Side.CLIENT)
	public static final class ThirdPersonRodGuard {
		private EntityPlayer stashedPlayer;
		private EntityFishHook stashedHook;

		@SubscribeEvent(priority = EventPriority.LOWEST)
		public void onSpecialsPre(RenderPlayerEvent.Specials.Pre event) {
			if(event == null || event.entityPlayer == null) return;
			EntityPlayer p = event.entityPlayer;
			if(p.fishEntity instanceof EntityAcidFishHook) {
				ItemStack held = (p.inventory != null) ? p.inventory.getCurrentItem() : null;
				if(held != null && held.getItem() instanceof ItemAcidFishingRod) {
					this.stashedPlayer = p;
					this.stashedHook = p.fishEntity;
					p.fishEntity = null;
					ItemAcidFishingRod.renderingCastThirdPerson = true;
				}
			}
		}

		@SubscribeEvent(priority = EventPriority.HIGHEST)
		public void onSpecialsPost(RenderPlayerEvent.Specials.Post event) {
			restore();
		}

		@SubscribeEvent(priority = EventPriority.HIGHEST)
		public void onRenderPlayerPost(RenderPlayerEvent.Post event) {
			restore();
		}

		private void restore() {
			if(this.stashedPlayer != null) {
				if(this.stashedPlayer.fishEntity == null) {
					this.stashedPlayer.fishEntity = this.stashedHook;
				}
				this.stashedPlayer = null;
				this.stashedHook = null;
			}
			ItemAcidFishingRod.renderingCastThirdPerson = false;
		}
	}
}
