package com.makentmgreatagain.client;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import net.minecraft.client.particle.EntitySmokeFX;
import net.minecraft.world.World;

/**
 * 大型火力发电站烟囱专用烟羽粒子（仅客户端渲染）：
 * 仿照 HBM 高架火炬 {@code ParticleGasFlame} 的粒子形态，改为浓淡渐变的工业煤烟配色，
 * 上升更平缓、烟柱更高，并带平滑淡入与淡出效果。
 */
@SideOnly(Side.CLIENT)
public class ParticleThermalSmoke extends EntitySmokeFX {

	private final float baseScale;
	private final float colorMod;
	private final float maxAlpha;

	public ParticleThermalSmoke(World world, double x, double y, double z, double mX, double mY, double mZ, float scale) {
		super(world, x, y, z, mX, mY, mZ, scale);
		this.baseScale = scale;
		this.colorMod = 0.80F + rand.nextFloat() * 0.20F;
		this.maxAlpha = 0.82F;
		this.noClip = true;
		this.particleScale = scale;
		// 较慢上升速度 + 较长生命周期 -> 与高架火炬同款像素云团，但更慢更高
		this.particleMaxAge = 95 + rand.nextInt(30);
		this.motionX = mX;
		this.motionY = mY;
		this.motionZ = mZ;
		updateVisuals();
	}

	@Override
	public void onUpdate() {
		double prevMo = this.motionY;
		// 必须调用 super.onUpdate() 驱动 EntitySmokeFX 的 8 帧像素烟团贴图动画（7 -> 0）
		super.onUpdate();
		this.motionY = prevMo;

		this.motionX *= 0.82D;
		if(this.motionY < 0.19D) {
			this.motionY += 0.0012D;
		}
		this.motionZ *= 0.82D;

		updateVisuals();
	}

	private void updateVisuals() {
		float t = (float) this.particleAge / (float) Math.max(1, this.particleMaxAge);

		// 烟雾配色：底部深炭灰 -> 上升逐渐转为柔和浅灰
		float gray = (0.26F + 0.40F * t) * this.colorMod;
		if(gray > 0.85F) gray = 0.85F;
		this.particleRed = gray;
		this.particleGreen = gray;
		this.particleBlue = gray * 1.02F;

		// 保持与 ParticleGasFlame 一致的大块像素云团尺寸，并随升空略微舒展
		this.particleScale = this.baseScale * (0.90F + 0.35F * t);

		// 平滑淡入（前 15%）与淡出（后 35%）
		if(t < 0.15F) {
			this.particleAlpha = (t / 0.15F) * this.maxAlpha;
		} else if(t > 0.65F) {
			this.particleAlpha = ((1.0F - t) / 0.35F) * this.maxAlpha;
		} else {
			this.particleAlpha = this.maxAlpha;
		}
		if(this.particleAlpha < 0.01F) this.particleAlpha = 0.01F;
	}
}
