package com.makentmgreatagain.client;

import java.nio.FloatBuffer;

import org.lwjgl.BufferUtils;
import org.lwjgl.opengl.GL11;

import com.makentmgreatagain.MakeNTMGreatAgain;
import com.makentmgreatagain.europa.entity.EntityEuropaFlier;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import net.minecraft.client.model.ModelBase;
import net.minecraft.client.renderer.OpenGlHelper;
import net.minecraft.client.renderer.entity.RenderLiving;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.util.ResourceLocation;

/**
 * 欧罗巴原生飞行生物渲染器（与 {@link RenderEuropaFish} 同架构：实心主通道 + 严格状态隔离自发光荧光层 + 飞行压坡/俯仰姿态）。
 */
@SideOnly(Side.CLIENT)
public class RenderEuropaFlier extends RenderLiving {

	/** 供加色自发光层 (GL_ONE, GL_ONE) 使用的纯黑雾色缓冲：防止雾色被加色叠加导致远距鸟类/生物变成发光白影。 */
	public static final FloatBuffer BLACK_FOG_COLOR = createBlackFogBuffer();

	private static FloatBuffer createBlackFogBuffer() {
		FloatBuffer buf = BufferUtils.createFloatBuffer(4);
		buf.put(0.0F).put(0.0F).put(0.0F).put(0.0F);
		buf.flip();
		return buf;
	}

	private final ResourceLocation baseTexture;
	private final ResourceLocation glowTexture;
	private final float modelScale;

	public RenderEuropaFlier(ModelBase model, String textureBaseName, float shadowSize, float modelScale) {
		super(model, shadowSize);
		this.baseTexture = new ResourceLocation(MakeNTMGreatAgain.MODID, "textures/entity/" + textureBaseName + ".png");
		this.glowTexture = new ResourceLocation(MakeNTMGreatAgain.MODID, "textures/entity/" + textureBaseName + "_glow.png");
		this.modelScale = modelScale;
	}

	@Override
	protected ResourceLocation getEntityTexture(Entity entity) {
		return this.baseTexture;
	}

	@Override
	protected void preRenderCallback(EntityLivingBase entity, float partialTicks) {
		if(this.modelScale != 1.0F) {
			GL11.glScalef(this.modelScale, this.modelScale, this.modelScale);
		}
	}

	@Override
	protected void rotateCorpse(EntityLivingBase entity, float ageInTicks, float rotationYaw, float partialTicks) {
		super.rotateCorpse(entity, ageInTicks, rotationYaw, partialTicks);
		if(entity instanceof EntityEuropaFlier) {
			EntityEuropaFlier bird = (EntityEuropaFlier) entity;
			if(!bird.isPerched()) {
				float pitch = bird.prevFlightPitch + (bird.flightPitch - bird.prevFlightPitch) * partialTicks;
				float roll = bird.prevBankRoll + (bird.bankRoll - bird.prevBankRoll) * partialTicks;
				GL11.glTranslatef(0.0F, bird.height * 0.5F, 0.0F);
				if(Math.abs(pitch) > 0.1F) {
					GL11.glRotatef(pitch, 1.0F, 0.0F, 0.0F);
				}
				if(Math.abs(roll) > 0.1F) {
					GL11.glRotatef(roll, 0.0F, 0.0F, 1.0F);
				}
				GL11.glTranslatef(0.0F, -bird.height * 0.5F, 0.0F);
			}
		}
	}

	@Override
	protected void renderModel(EntityLivingBase entity, float limbSwing, float limbSwingAmount, float ageInTicks,
			float netHeadYaw, float headPitch, float scale) {
		super.renderModel(entity, limbSwing, limbSwingAmount, ageInTicks, netHeadYaw, headPitch, scale);

		if(this.glowTexture == null || entity.isInvisible()) return;

		float savedLightX = OpenGlHelper.lastBrightnessX;
		float savedLightY = OpenGlHelper.lastBrightnessY;

		GL11.glPushAttrib(GL11.GL_ENABLE_BIT | GL11.GL_COLOR_BUFFER_BIT | GL11.GL_DEPTH_BUFFER_BIT | GL11.GL_POLYGON_BIT | GL11.GL_FOG_BIT);
		try {
			this.bindTexture(this.glowTexture);
			// 加色混合 (GL_ONE, GL_ONE) 必须将雾色设为纯黑 (0,0,0,0)，否则背景黑像素会被雾色染亮并叠加成 2x 发光白影
			GL11.glFog(GL11.GL_FOG_COLOR, BLACK_FOG_COLOR);
			GL11.glEnable(GL11.GL_BLEND);
			GL11.glDisable(GL11.GL_ALPHA_TEST);
			GL11.glBlendFunc(GL11.GL_ONE, GL11.GL_ONE);
			GL11.glDepthMask(false);
			GL11.glDisable(GL11.GL_LIGHTING);
			GL11.glEnable(GL11.GL_POLYGON_OFFSET_FILL);
			GL11.glPolygonOffset(-1.0F, -1.0F);
			OpenGlHelper.setLightmapTextureCoords(OpenGlHelper.lightmapTexUnit, 240.0F, 240.0F);
			GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);

			this.mainModel.render(entity, limbSwing, limbSwingAmount, ageInTicks, netHeadYaw, headPitch, scale);
		} finally {
			OpenGlHelper.setLightmapTextureCoords(OpenGlHelper.lightmapTexUnit, savedLightX, savedLightY);
			GL11.glPopAttrib();
			this.bindTexture(this.getEntityTexture(entity));
		}
	}
}
