package com.makentmgreatagain.europa;

import java.util.Random;

import org.lwjgl.opengl.GL11;

import com.makentmgreatagain.MakeNTMGreatAgain;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.WorldClient;
import net.minecraft.client.renderer.OpenGlHelper;
import net.minecraft.client.renderer.Tessellator;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.util.MathHelper;
import net.minecraft.util.ResourceLocation;
import net.minecraftforge.client.IRenderHandler;

/**
 * 欧罗巴「绿色酸雨」专属天气渲染器：
 * <ul>
 *   <li>接管原版 {@code EntityRenderer.renderRainSnow}，彻底替换原版蓝色雨水与白雪；</li>
 *   <li>使用毒绿酸雨纹理 ({@code textures/environment/acid_rain.png})，配合淡绿偏青染色与距离平滑衰减；</li>
 *   <li>在原版主世界欧罗巴与航天版 Eeloo 维度均自动生效，离开欧罗巴维度立即卸载恢复原版天气。</li>
 * </ul>
 */
@SideOnly(Side.CLIENT)
public final class EuropaAcidRainRenderer extends IRenderHandler {

	public static final EuropaAcidRainRenderer INSTANCE = new EuropaAcidRainRenderer();

	/** 挂载在 WorldProvider 上用于屏蔽原版蓝雨的空渲染器；实际绿雨在 RenderWorldLastEvent（晚于 Pass 1 海面渲染）绘制，彻底杜绝海面盖住雨幕。 */
	public static final IRenderHandler SUPPRESS_VANILLA = new IRenderHandler() {
		@Override
		@SideOnly(Side.CLIENT)
		public void render(float partialTicks, WorldClient world, Minecraft mc) {
			// 仅接管并屏蔽原版蓝雨/白雪，实际绘制由 EuropaClientHandler.onRenderWorldLast 在全部透明海面之后执行
		}
	};

	private static final ResourceLocation TEX_ACID_RAIN =
			new ResourceLocation(MakeNTMGreatAgain.MODID, "textures/environment/acid_rain.png");

	private final float[] rainXCoords = new float[1024];
	private final float[] rainYCoords = new float[1024];
	private final Random random = new Random();
	private int rendererUpdateCount = 0;
	/** 单调递增的雨丝滚动相位（按当前风速平滑积分，杜绝 speedMult 波动导致雨滴倒流或频闪）。 */
	private float rainScroll = 0.0F;
	private float prevRainScroll = 0.0F;

	private EuropaAcidRainRenderer() {
		for(int z = 0; z < 32; ++z) {
			for(int x = 0; x < 32; ++x) {
				float dx = (float) (x - 16);
				float dz = (float) (z - 16);
				float dist = MathHelper.sqrt_float(dx * dx + dz * dz);
				if(dist > 0.001F) {
					this.rainXCoords[z << 5 | x] = -dz / dist;
					this.rainYCoords[z << 5 | x] = dx / dist;
				} else {
					this.rainXCoords[z << 5 | x] = 0.0F;
					this.rainYCoords[z << 5 | x] = 0.0F;
				}
			}
		}
	}

	public void tick(float windFactor) {
		this.rendererUpdateCount++;
		this.prevRainScroll = this.rainScroll;
		float gust = 1.0F + 0.16F * MathHelper.sin(this.rendererUpdateCount * 0.08F);
		// 平静每 tick 下落 ~0.09 周期，风暴下加速至 ~0.23 周期（顺风凌厉斜劈）
		this.rainScroll += 0.092F * (1.0F + windFactor * 1.45F * gust);
		if(this.rainScroll > 1000.0F) {
			this.rainScroll -= 1000.0F;
			this.prevRainScroll -= 1000.0F;
		}
	}

	@Override
	public void render(float partialTicks, WorldClient world, Minecraft mc) {
		if(world == null || mc == null || mc.renderViewEntity == null) return;
		float rainStrength = world.getRainStrength(partialTicks);
		if(rainStrength <= 0.0F) return;

		EntityLivingBase view = mc.renderViewEntity;
		float fC = ChunkProviderEuropaLost.getVolcanoRainFactor(world, view.posX, view.posZ);
		float fE = ChunkProviderEuropaLost.getVolcanoRainFactor(world, view.posX + 10.0D, view.posZ);
		float fW = ChunkProviderEuropaLost.getVolcanoRainFactor(world, view.posX - 10.0D, view.posZ);
		float fS = ChunkProviderEuropaLost.getVolcanoRainFactor(world, view.posX, view.posZ + 10.0D);
		float fN = ChunkProviderEuropaLost.getVolcanoRainFactor(world, view.posX, view.posZ - 10.0D);
		if(fC <= 0.01F && fE <= 0.01F && fW <= 0.01F && fS <= 0.01F && fN <= 0.01F) return;
		boolean checkVolcanoFade = (fC < 0.99F || fE < 0.99F || fW < 0.99F || fS < 0.99F || fN < 0.99F);

		mc.entityRenderer.enableLightmap((double) partialTicks);

		int camX = MathHelper.floor_double(view.posX);
		int camY = MathHelper.floor_double(view.posY);
		int camZ = MathHelper.floor_double(view.posZ);

		Tessellator tess = Tessellator.instance;
		GL11.glPushAttrib(GL11.GL_ENABLE_BIT | GL11.GL_COLOR_BUFFER_BIT | GL11.GL_DEPTH_BUFFER_BIT | GL11.GL_POLYGON_BIT | GL11.GL_TEXTURE_BIT);
		try {
			// 在 RenderWorldLastEvent 中（严格晚于 Pass 1 酸腐核海面）开启深度测试但不写深度、暂关 GL_FOG，
			// 屋顶/建筑仍正常遮挡雨幕，而远海半透明表面绝不会再把雨幕盖成横向空白断层
			GL11.glEnable(GL11.GL_TEXTURE_2D);
			GL11.glEnable(GL11.GL_DEPTH_TEST);
			GL11.glDisable(GL11.GL_FOG);
			GL11.glDisable(GL11.GL_LIGHTING);
			GL11.glDisable(GL11.GL_CULL_FACE);
			GL11.glNormal3f(0.0F, 1.0F, 0.0F);
			GL11.glEnable(GL11.GL_BLEND);
			OpenGlHelper.glBlendFunc(770, 771, 1, 0);
			GL11.glEnable(GL11.GL_ALPHA_TEST);
			GL11.glAlphaFunc(GL11.GL_GREATER, 0.04F);
			GL11.glDepthMask(false);
			GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);

			double interpX = view.lastTickPosX + (view.posX - view.lastTickPosX) * (double) partialTicks;
			double interpY = view.lastTickPosY + (view.posY - view.lastTickPosY) * (double) partialTicks;
			double interpZ = view.lastTickPosZ + (view.posZ - view.lastTickPosZ) * (double) partialTicks;
			int floorY = MathHelper.floor_double(interpY);

			int radius = mc.gameSettings.fancyGraphics ? 9 : 5;
			mc.getTextureManager().bindTexture(TEX_ACID_RAIN);
			GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_WRAP_S, GL11.GL_REPEAT);
			GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_WRAP_T, GL11.GL_REPEAT);
			GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MIN_FILTER, GL11.GL_LINEAR);
			GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MAG_FILTER, GL11.GL_LINEAR);

			float windFactor = EuropaClientHandler.getEffectiveWindFactor();
			float windAngle = EuropaClientHandler.getStormWindAngle();
			float gust = 1.0F + 0.14F * MathHelper.sin(((float) this.rendererUpdateCount + partialTicks) * 0.08F);
			double wx = Math.cos(windAngle);
			double wz = Math.sin(windAngle);
			double maxUvSlant = 0.48D * (double) windFactor * (double) gust;
			double geoTilt = 0.16D * (double) windFactor * (double) gust;
			float interpScroll = this.prevRainScroll + (this.rainScroll - this.prevRainScroll) * partialTicks;

			tess.setTranslation(-interpX, -interpY, -interpZ);
			tess.startDrawingQuads();

			int vertDown = radius + 2;
			int vertUp = radius + 4;
			float rCol = 0.72F - windFactor * 0.06F;
			float gCol = 1.00F;
			float bCol = 0.50F - windFactor * 0.10F;
			float strengthAlpha = rainStrength * (0.78F + windFactor * 0.18F);

			for(int bz = camZ - radius; bz <= camZ + radius; ++bz) {
				for(int bx = camX - radius; bx <= camX + radius; ++bx) {
					if(bx == camX && bz == camZ) continue;
					double ddx = (double) ((float) bx + 0.5F) - view.posX;
					double ddz = (double) ((float) bz + 0.5F) - view.posZ;
					float distRatio = MathHelper.sqrt_double(ddx * ddx + ddz * ddz) / (float) radius;
					if(distRatio > 1.0F) continue;

					float volRain = checkVolcanoFade
							? ChunkProviderEuropaLost.getVolcanoRainFactor(world, bx + 0.5D, bz + 0.5D)
							: 1.0F;
					if(volRain <= 0.01F) continue;

					int idx = (bz - camZ + 16) * 32 + bx - camX + 16;
					float unitOffX = this.rainXCoords[idx];
					float unitOffZ = this.rainYCoords[idx];
					float offX = unitOffX * 0.5F;
					float offZ = unitOffZ * 0.5F;

					int precipY = world.getPrecipitationHeight(bx, bz);
					int yMin = camY - vertDown;
					int yMax = camY + vertUp;
					if(yMin < precipY) {
						yMin = precipY;
					}
					if(yMax < precipY) {
						yMax = precipY;
					}
					if(yMin >= yMax) continue;

					int lightY = precipY < floorY ? floorY : precipY;

					int h = bx * bx * 3121 + bx * 45238971 ^ bz * bz * 418711 + bz * 13761;
					this.random.setSeed((long) h);
					float phaseOffset = this.random.nextFloat();
					float colSpeed = 0.85F + this.random.nextFloat() * 0.30F;
					float vScroll = interpScroll * colSpeed + phaseOffset;
					vScroll -= MathHelper.floor_float(vScroll);

					float alpha = ((1.0F - distRatio * distRatio) * 0.52F + 0.48F) * strengthAlpha * volRain;

					double topDy = (double) yMax - interpY;
					double botDy = (double) yMin - interpY;
					double topShiftX = -wx * geoTilt * topDy;
					double topShiftZ = -wz * geoTilt * topDy;
					double botShiftX = -wx * geoTilt * botDy;
					double botShiftZ = -wz * geoTilt * botDy;

					double dirDot = wx * (double) unitOffX + wz * (double) unitOffZ;
					double uShear = dirDot * maxUvSlant;
					double uBot = uShear * botDy;
					double uTop = uShear * topDy;
					double vScale = 0.25D * Math.sqrt(1.0D + uShear * uShear + geoTilt * geoTilt);

					tess.setBrightness(world.getLightBrightnessForSkyBlocks(bx, lightY, bz, 0));
					tess.setColorRGBA_F(rCol, gCol, bCol, alpha);

					tess.addVertexWithUV((double) bx - offX + 0.5D + botShiftX, (double) yMin, (double) bz - offZ + 0.5D + botShiftZ,
							0.0D + uBot, (double) yMin * vScale + (double) vScroll);
					tess.addVertexWithUV((double) bx + offX + 0.5D + botShiftX, (double) yMin, (double) bz + offZ + 0.5D + botShiftZ,
							1.0D + uBot, (double) yMin * vScale + (double) vScroll);
					tess.addVertexWithUV((double) bx + offX + 0.5D + topShiftX, (double) yMax, (double) bz + offZ + 0.5D + topShiftZ,
							1.0D + uTop, (double) yMax * vScale + (double) vScroll);
					tess.addVertexWithUV((double) bx - offX + 0.5D + topShiftX, (double) yMax, (double) bz - offZ + 0.5D + topShiftZ,
							0.0D + uTop, (double) yMax * vScale + (double) vScroll);
				}
			}

			tess.draw();
			tess.setTranslation(0.0D, 0.0D, 0.0D);
		} finally {
			GL11.glPopAttrib();
			GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
			mc.entityRenderer.disableLightmap((double) partialTicks);
		}
	}
}
