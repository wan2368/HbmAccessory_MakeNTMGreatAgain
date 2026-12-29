package com.makentmgreatagain.client;

import java.awt.Color;

import org.lwjgl.opengl.GL11;

import com.hbm.blocks.BlockDummyable;
import com.hbm.render.item.ItemRenderBase;
import com.hbm.render.tileentity.IItemRendererProvider;
import com.hbm.render.util.BeamPronter;
import com.hbm.render.util.BeamPronter.EnumBeamType;
import com.hbm.render.util.BeamPronter.EnumWaveType;
import com.makentmgreatagain.init.ModBlocks;
import com.makentmgreatagain.tileentity.TileEntityPhasedArrayLaserMiner;
import com.makentmgreatagain.tileentity.TileEntityPhasedArrayLaserMiner.LaserTier;

import net.minecraft.client.renderer.OpenGlHelper;
import net.minecraft.client.renderer.tileentity.TileEntitySpecialRenderer;
import net.minecraft.item.Item;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.Vec3;
import net.minecraftforge.client.IItemRenderer;
import net.minecraftforge.client.model.IModelCustom;

/**
 * 相控阵激光采矿机（7×4×7）动态渲染器：
 * <ul>
 *   <li>井口 4 夹块转环（{@code rotor_focus}）逆时针旋转，转速随六档晶体与加速档平滑升降并带阻尼刹停；</li>
 *   <li>顶部绞车卷筒（{@code B_Winch_Reel}）与牵引缆（{@code carriage_lines}）同步放缆，
 *       将 0.988 格宽的 {@code Guard_05} 发射头沿 1×1 竖井真实下放到当前作业层；</li>
 *   <li>中央晶体（{@code crystal_lens}）按六档波段（含可见光动态彩虹与航天版 X 射线暖金白）实时染色自发光，
 *       外层 {@code glass_chamber} 半透明包裹；</li>
 *   <li>竖井下钻垂直脉冲束、切换水平采掘横向充能闪光、以及世界坐标系下 1~8 束点对点并发相控阵激光束。</li>
 * </ul>
 */
public class RenderPhasedArrayLaserMiner extends TileEntitySpecialRenderer implements IItemRendererProvider {

	private static final String[] DYNAMIC_PARTS = new String[] {
		"rotor_focus",
		"B_Winch_Reel",
		"carriage_lines",
		"carriage_optics",
		"Guard_05",
		"crystal_lens",
		"glass_chamber",
		"beam_halo",
		"beam_core"
	};

	@Override
	public void renderTileEntityAt(TileEntity tile, double x, double y, double z, float interp) {
		if(!(tile instanceof TileEntityPhasedArrayLaserMiner)) {
			renderStaticFallback(tile, x, y, z);
			return;
		}
		TileEntityPhasedArrayLaserMiner miner = (TileEntityPhasedArrayLaserMiner) tile;
		IModelCustom model = AddonModels.phasedArrayLaserMinerModel();
		LaserTier tier = miner.getCurrentTier();

		boolean isWorking = (miner.status == TileEntityPhasedArrayLaserMiner.STATUS_DRILLING_SHAFT
				|| miner.status == TileEntityPhasedArrayLaserMiner.STATUS_MINING_LAYER);
		long worldTime = miner.getWorldObj() != null ? miner.getWorldObj().getTotalWorldTime() : 0L;
		float animTime = worldTime + interp;

		// 计算当前晶体主色与高光芯色（T2 可见光采用原版 FEL 动态彩虹渐变）
		int primaryRgb = resolveLivePrimaryColor(tier, animTime);
		int coreRgb = tier.rainbow ? 0xFFFFFF : tier.coreColor;

		float interpRotor = lerpAngle(miner.prevRotorAngle, miner.rotorAngle, interp);
		float interpWinch = lerpAngle(miner.prevWinchAngle, miner.winchAngle, interp);
		float interpDepth = miner.prevEmitterDepth + (miner.emitterDepth - miner.prevEmitterDepth) * interp;

		// 将 crystal_lens 中心 (Y=1.03) 精准对齐到 currentY 格中心（开采时头部保持稳固不抖动）
		float emitterDrop = (interpDepth <= 0.001F) ? 0.0F : (interpDepth + Math.min(0.53F, interpDepth * 0.53F));

		// ==================== 第一段：按方块朝向渲染机体与机械动画 ====================
		GL11.glPushMatrix();
		GL11.glTranslated(x + 0.5D, y, z + 0.5D);
		GL11.glEnable(GL11.GL_LIGHTING);
		GL11.glEnable(GL11.GL_CULL_FACE);
		GL11.glShadeModel(GL11.GL_FLAT);
		bindTexture(AddonModels.phased_array_laser_miner_tex);
		GL11.glEnable(GL11.GL_ALPHA_TEST);
		GL11.glAlphaFunc(GL11.GL_GREATER, 0.1F);
		GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);

		switch(tile.getBlockMetadata() - BlockDummyable.offset) {
		case 2: GL11.glRotatef(270F, 0F, 1F, 0F); break; // NORTH (rot=EAST)
		case 3: GL11.glRotatef(90F, 0F, 1F, 0F); break;  // SOUTH (rot=WEST)
		case 4: GL11.glRotatef(0F, 0F, 1F, 0F); break;   // WEST  (rot=NORTH)
		case 5: GL11.glRotatef(180F, 0F, 1F, 0F); break; // EAST  (rot=SOUTH)
		}

		// 1. 静态外框与辅机
		model.renderAllExcept(DYNAMIC_PARTS);

		// 2. 井口 4 夹块转环（逆时针公转）
		GL11.glPushMatrix();
		GL11.glRotatef(interpRotor, 0.0F, 1.0F, 0.0F);
		model.renderPart("rotor_focus");
		GL11.glPopMatrix();

		// 3. 顶部绞车卷筒（随放缆/收缆绕 X 轴转动）
		GL11.glPushMatrix();
		GL11.glTranslated(0.0D, 3.835D, -0.135D);
		GL11.glRotatef(interpWinch, 1.0F, 0.0F, 0.0F);
		GL11.glTranslated(0.0D, -3.835D, 0.135D);
		model.renderPart("B_Winch_Reel");
		GL11.glPopMatrix();

		// 4. 牵引缆绳与中央灰杆（三根统一长度 0.4375，锚定顶部 Y=2.8125 向下等比拉伸，任意深度均严丝合缝插入发射头顶盖）
		GL11.glPushMatrix();
		float lineScaleY = (0.4375F + Math.max(0.0F, emitterDrop)) / 0.4375F;
		GL11.glTranslated(0.0D, 2.8125D, 0.0D);
		GL11.glScalef(1.0F, lineScaleY, 1.0F);
		GL11.glTranslated(0.0D, -2.8125D, 0.0D);
		model.renderPart("carriage_lines");
		GL11.glPopMatrix();

		// 5. 中央发射头（carriage_optics + Guard_05 + 自发光 crystal_lens + 半透明 glass_chamber）
		GL11.glPushMatrix();
		GL11.glTranslated(0.0D, -emitterDrop, 0.0D);
		model.renderPart("carriage_optics");
		model.renderPart("Guard_05");

		// 5a. 激光晶体染色与自发光（未插晶体时不渲染）
		if(tier != TileEntityPhasedArrayLaserMiner.TIER_NONE) {
			float prevLx = OpenGlHelper.lastBrightnessX;
			float prevLy = OpenGlHelper.lastBrightnessY;
			GL11.glDisable(GL11.GL_LIGHTING);
			OpenGlHelper.setLightmapTextureCoords(OpenGlHelper.lightmapTexUnit, 240.0F, 240.0F);

			float pulse = isWorking
					? (0.90F + 0.10F * (float) Math.sin(animTime * 0.65F))
					: (0.55F + 0.15F * (float) Math.sin(animTime * 0.12F));
			float cr = ((primaryRgb >> 16) & 0xFF) / 255.0F;
			float cg = ((primaryRgb >> 8) & 0xFF) / 255.0F;
			float cb = (primaryRgb & 0xFF) / 255.0F;
			GL11.glColor4f(
					Math.min(1.0F, cr * (0.4F + 0.8F * pulse)),
					Math.min(1.0F, cg * (0.4F + 0.8F * pulse)),
					Math.min(1.0F, cb * (0.4F + 0.8F * pulse)),
					1.0F);
			model.renderPart("crystal_lens");

			// 5b. 竖井下钻时的喷嘴垂直脉冲光柱
			if(isWorking && (miner.verticalBeamTicks > 0 || miner.status == TileEntityPhasedArrayLaserMiner.STATUS_DRILLING_SHAFT)) {
				renderNozzleVerticalBeam(model, primaryRgb, coreRgb, animTime);
			}

			OpenGlHelper.setLightmapTextureCoords(OpenGlHelper.lightmapTexUnit, prevLx, prevLy);
			GL11.glEnable(GL11.GL_LIGHTING);
			GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
		}

		// 5c. 半透明玻璃罩（最后绘制，透出内部发光晶体）
		GL11.glEnable(GL11.GL_BLEND);
		GL11.glBlendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA);
		GL11.glDepthMask(false);
		if(tier != TileEntityPhasedArrayLaserMiner.TIER_NONE) {
			float gr = 0.75F + 0.25F * (((primaryRgb >> 16) & 0xFF) / 255.0F);
			float gg = 0.75F + 0.25F * (((primaryRgb >> 8) & 0xFF) / 255.0F);
			float gb = 0.75F + 0.25F * ((primaryRgb & 0xFF) / 255.0F);
			GL11.glColor4f(gr, gg, gb, 0.42F);
		} else {
			GL11.glColor4f(0.85F, 0.90F, 0.95F, 0.38F);
		}
		model.renderPart("glass_chamber");
		GL11.glDepthMask(true);
		GL11.glDisable(GL11.GL_BLEND);
		GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);

		GL11.glPopMatrix(); // end emitter head
		GL11.glPopMatrix(); // end rotated body

		// ==================== 第二段：世界坐标系激光特效（不受方块旋转影响） ====================
		if(tier != TileEntityPhasedArrayLaserMiner.TIER_NONE && isWorking) {
			double originY = 1.03D - emitterDrop;

			// 同心圆点对点并发相控阵激光束（1~4 束，按极坐标平滑扫掠无瞬移）
			renderPointToPointBeams(miner, tier, x + 0.5D, y, z + 0.5D, originY, primaryRgb, animTime, worldTime, interp);
		}
	}

	/** 机内喷嘴垂直下钻光柱（加法混合 + 高频脉动缩放）。 */
	private void renderNozzleVerticalBeam(IModelCustom model, int primaryRgb, int coreRgb, float animTime) {
		float pr = ((primaryRgb >> 16) & 0xFF) / 255.0F;
		float pg = ((primaryRgb >> 8) & 0xFF) / 255.0F;
		float pb = (primaryRgb & 0xFF) / 255.0F;
		float cr = ((coreRgb >> 16) & 0xFF) / 255.0F;
		float cg = ((coreRgb >> 8) & 0xFF) / 255.0F;
		float cb = (coreRgb & 0xFF) / 255.0F;
		float widthPulse = 0.95F + 0.25F * (float) Math.sin(animTime * 2.1F);

		GL11.glEnable(GL11.GL_BLEND);
		GL11.glBlendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE);
		GL11.glDepthMask(false);
		GL11.glDisable(GL11.GL_CULL_FACE);

		GL11.glPushMatrix();
		// 锚定喷嘴口 Y=0.344 向下拉长约 1.6 格穿透中心目标石块
		GL11.glTranslated(0.0D, 0.344D, 0.0D);
		GL11.glScalef(widthPulse, 4.6F, widthPulse);
		GL11.glTranslated(0.0D, -0.344D, 0.0D);

		GL11.glColor4f(pr, pg, pb, 0.55F);
		model.renderPart("beam_halo");

		GL11.glColor4f(cr, cg, cb, 0.95F);
		model.renderPart("beam_core");
		GL11.glPopMatrix();

		GL11.glEnable(GL11.GL_CULL_FACE);
		GL11.glDepthMask(true);
		GL11.glDisable(GL11.GL_BLEND);
	}

	/** 渲染世界坐标系下从井底发射头到 1~4 个白名单矿点的平滑扫掠相控阵激光束。 */
	private void renderPointToPointBeams(TileEntityPhasedArrayLaserMiner miner, LaserTier tier,
			double cx, double baseY, double cz, double originLocalY, int primaryRgb, float animTime, long worldTime, float interp) {

		// BeamPronter 采用加法混合且双层叠加，外层用饱和深色调避免过曝成纯白
		int outerRgb = resolveBeamOuterColor(tier, animTime);
		int innerRgb = primaryRgb;

		boolean anyVisible = false;
		for(int i = 0; i < TileEntityPhasedArrayLaserMiner.MAX_BEAMS; i++) {
			float alpha = miner.prevBeamAlpha[i] + (miner.curBeamAlpha[i] - miner.prevBeamAlpha[i]) * interp;
			if(alpha > 0.03F) { anyVisible = true; break; }
		}
		if(!anyVisible) return;

		GL11.glPushMatrix();
		GL11.glTranslated(cx, baseY + originLocalY, cz);

		float prevLx = OpenGlHelper.lastBrightnessX;
		float prevLy = OpenGlHelper.lastBrightnessY;
		OpenGlHelper.setLightmapTextureCoords(OpenGlHelper.lightmapTexUnit, 240.0F, 240.0F);

		for(int i = 0; i < TileEntityPhasedArrayLaserMiner.MAX_BEAMS; i++) {
			float alpha = miner.prevBeamAlpha[i] + (miner.curBeamAlpha[i] - miner.prevBeamAlpha[i]) * interp;
			if(alpha <= 0.03F) continue;

			float yaw = lerpRad(miner.prevBeamYaw[i], miner.curBeamYaw[i], interp);
			float dist = miner.prevBeamDist[i] + (miner.curBeamDist[i] - miner.prevBeamDist[i]) * interp;
			float targetRelY = miner.prevBeamY[i] + (miner.curBeamY[i] - miner.prevBeamY[i]) * interp;

			double vx = Math.sin(yaw) * dist;
			double vy = targetRelY - originLocalY;
			double vz = Math.cos(yaw) * dist;
			double len = Math.sqrt(vx * vx + vy * vy + vz * vz);
			if(len < 0.15D) continue;

			Vec3 vec = Vec3.createVectorHelper(vx, vy, vz);
			float progFactor = 0.88F + 0.30F * (miner.activeBeamProgress[i] / 100.0F);
			float outerThick = 0.068F * alpha * progFactor;
			float coreThick = 0.026F * alpha * progFactor;

			// 饱和主色外晕光束
			BeamPronter.prontBeamwithDepth(vec, EnumWaveType.SPIRAL, EnumBeamType.SOLID,
					outerRgb, outerRgb, 0, 1, 0.0F, 2, outerThick);
			// 纤细高亮内芯
			BeamPronter.prontBeamwithDepth(vec, EnumWaveType.SPIRAL, EnumBeamType.SOLID,
					innerRgb, innerRgb, 0, 1, 0.0F, 2, coreThick);

			// T3~T6 叠加高速下旋螺旋能量丝
			if(tier.spiral) {
				int segs = Math.max(4, Math.min(28, (int) (len * 0.7D)));
				BeamPronter.prontBeamwithDepth(vec, EnumWaveType.SPIRAL, EnumBeamType.SOLID,
						outerRgb, outerRgb, (int) ((worldTime * 3 + i * 7) % 360), segs, 0.14F * alpha, 2, 0.032F * alpha);
			}
			// T6 迪伽马叠加高频抖动电弧束
			if(tier.chaotic) {
				int segs = Math.max(4, Math.min(24, (int) (len * 0.5D)));
				BeamPronter.prontBeamwithDepth(vec, EnumWaveType.RANDOM, EnumBeamType.SOLID,
						0xB00000, 0xFF2020, (int) ((worldTime + i * 13) % 1000), segs, 0.12F * alpha, 2, 0.040F * alpha);
			}
		}

		OpenGlHelper.setLightmapTextureCoords(OpenGlHelper.lightmapTexUnit, prevLx, prevLy);
		GL11.glPopMatrix();
	}

	private static int resolveBeamOuterColor(LaserTier tier, float animTime) {
		if(tier == TileEntityPhasedArrayLaserMiner.TIER_NONE) return 0x333333;
		if(tier.rainbow) {
			return Color.HSBtoRGB((animTime / 50.0F) % 1.0F, 0.85F, 0.35F) & 0xFFFFFF;
		}
		String key = tier.waveKey;
		if("IR".equals(key)) return 0x990C0C;
		if("UV".equals(key)) return 0x0A38B8;
		if("XRAY".equals(key)) return 0xA88A38;
		if("GAMMA".equals(key)) return 0x5C08A0;
		if("DRX".equals(key)) return 0xB80404;
		return tier.primaryColor;
	}

	private static float lerpRad(float prev, float cur, float interp) {
		float diff = cur - prev;
		while(diff > (float) Math.PI) diff -= (float) (Math.PI * 2.0D);
		while(diff < -(float) Math.PI) diff += (float) (Math.PI * 2.0D);
		return prev + diff * interp;
	}

	private static int resolveLivePrimaryColor(LaserTier tier, float animTime) {
		if(tier == TileEntityPhasedArrayLaserMiner.TIER_NONE) return 0x555555;
		if(tier.rainbow) {
			return Color.HSBtoRGB((animTime / 50.0F) % 1.0F, 0.85F, 1.0F) & 0xFFFFFF;
		}
		return tier.primaryColor;
	}

	private static float lerpAngle(float prev, float cur, float interp) {
		float diff = cur - prev;
		if(diff < -180.0F) diff += 360.0F;
		else if(diff > 180.0F) diff -= 360.0F;
		return prev + diff * interp;
	}

	private void renderStaticFallback(TileEntity tile, double x, double y, double z) {
		GL11.glPushMatrix();
		GL11.glTranslated(x + 0.5D, y, z + 0.5D);
		GL11.glEnable(GL11.GL_LIGHTING);
		GL11.glEnable(GL11.GL_CULL_FACE);
		renderItemPreviewModel();
		GL11.glPopMatrix();
	}

	private void renderItemPreviewModel() {
		IModelCustom model = AddonModels.phasedArrayLaserMinerModel();
		GL11.glShadeModel(GL11.GL_FLAT);
		bindTexture(AddonModels.phased_array_laser_miner_tex);
		GL11.glEnable(GL11.GL_ALPHA_TEST);
		GL11.glAlphaFunc(GL11.GL_GREATER, 0.1F);
		GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
		model.renderAllExcept("beam_halo", "beam_core", "glass_chamber");

		GL11.glEnable(GL11.GL_BLEND);
		GL11.glBlendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA);
		GL11.glDepthMask(false);
		GL11.glColor4f(0.80F, 0.90F, 0.95F, 0.40F);
		model.renderPart("glass_chamber");
		GL11.glDepthMask(true);
		GL11.glDisable(GL11.GL_BLEND);
		GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
	}

	@Override
	public Item getItemForRenderer() {
		return Item.getItemFromBlock(ModBlocks.phased_array_laser_miner);
	}

	@Override
	public IItemRenderer getRenderer() {
		return new ItemRenderBase() {
			@Override
			public void renderInventory() {
				GL11.glTranslated(0.0D, 0.10D, 0.0D);
				GL11.glScaled(1.90D, 1.90D, 1.90D);
			}

			@Override
			public void renderCommon() {
				GL11.glPushMatrix();
				GL11.glEnable(GL11.GL_CULL_FACE);
				GL11.glRotated(180.0D, 0.0D, 1.0D, 0.0D);
				GL11.glScaled(0.75D, 0.75D, 0.75D);
				GL11.glTranslated(0.0D, -1.5D, 0.0D);
				renderItemPreviewModel();
				GL11.glPopMatrix();
			}
		};
	}
}
