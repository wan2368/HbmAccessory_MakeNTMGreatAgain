package com.makentmgreatagain.client;

import com.makentmgreatagain.blocks.BlockHotGasDuct;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import net.minecraft.block.Block;
import net.minecraft.client.particle.EntitySmokeFX;
import net.minecraft.util.MathHelper;
import net.minecraft.world.World;

/**
 * 工业燃气轮机排气热气浪粒子（仅客户端渲染）：
 * 使用与 MC/HBM 一致的像素烟团图集，以低透明度热雾气浪与微弱热偏色表现高速尾流，
 * 并随飞行距离受空气阻力减速、微弱热浮力上扬、柔和淡入淡出。
 */
@SideOnly(Side.CLIENT)
public class ParticleGasTurbineExhaust extends EntitySmokeFX {

	private final float baseScale;
	private final float maxAlpha;
	private final float startR;
	private final float startG;
	private final float startB;
	private final double dirX;
	private final double dirZ;
	private final boolean intakeMode;

	public ParticleGasTurbineExhaust(World world, double x, double y, double z,
			double mX, double mY, double mZ, float scale, float heatRatio, float maxAlpha, int maxAge, boolean intakeMode) {
		super(world, x, y, z, mX, mY, mZ, scale);
		this.baseScale = scale;
		this.maxAlpha = maxAlpha;
		this.noClip = true;
		this.particleMaxAge = Math.max(6, maxAge);
		this.motionX = mX;
		this.motionY = mY;
		this.motionZ = mZ;
		this.dirX = mX;
		this.dirZ = mZ;
		this.intakeMode = intakeMode;

		// 配色克制不抢眼：进气端为微弱冷空气雾丝，排气端随预热呈现冷灰雾→暖琥珀热气
		float shade = 0.90F + rand.nextFloat() * 0.10F;
		if(intakeMode) {
			this.startR = 0.82F * shade;
			this.startG = 0.88F * shade;
			this.startB = 0.94F * shade;
		} else if(heatRatio > 0.75F) {
			float hot = (heatRatio - 0.75F) / 0.25F;
			this.startR = (0.86F + 0.09F * hot) * shade;
			this.startG = (0.81F - 0.05F * hot) * shade;
			this.startB = (0.75F - 0.14F * hot) * shade;
		} else {
			this.startR = (0.76F + 0.10F * heatRatio) * shade;
			this.startG = (0.79F + 0.02F * heatRatio) * shade;
			this.startB = (0.83F - 0.08F * heatRatio) * shade;
		}

		updateVisuals();
	}

	@Override
	public void onUpdate() {
		double prevX = this.posX;
		double prevY = this.posY;
		double prevZ = this.posZ;
		double vx = this.motionX;
		double vy = this.motionY;
		double vz = this.motionZ;

		super.onUpdate();

		if(!intakeMode && this.worldObj != null) {
			// 同时检测中点与终点，防止高速粒子跨过 0.25 格厚管道钢壁或 90° 弯头外弧穿模
			if(hitsBarrier(0.5D * (prevX + this.posX), 0.5D * (prevY + this.posY), 0.5D * (prevZ + this.posZ))
					|| hitsBarrier(this.posX, this.posY, this.posZ)) {
				this.setDead();
				return;
			}
		}

		if(intakeMode) {
			this.motionX = vx * 1.03D;
			this.motionZ = vz * 1.03D;
			this.motionY = vy * 0.96D;
		} else {
			// 保留水平高速喷射衰减与温和热浮力上扬，避免原版 EntitySmokeFX 直接抬高过多导致贴近喷口就飞天
			this.motionX = vx * 0.91D;
			this.motionZ = vz * 0.91D;
			this.motionY = Math.min(0.11D, vy * 0.94D + 0.0045D);

			if(Math.abs(dirX) + Math.abs(dirZ) > 0.05D && this.particleAge > 4) {
				this.motionX += (rand.nextDouble() - 0.5D) * 0.008D;
				this.motionZ += (rand.nextDouble() - 0.5D) * 0.008D;
			}
		}

		updateVisuals();
	}

	private boolean hitsBarrier(double px, double py, double pz) {
		int bx = MathHelper.floor_double(px);
		int by = MathHelper.floor_double(py);
		int bz = MathHelper.floor_double(pz);
		Block blk = this.worldObj.getBlock(bx, by, bz);
		if(blk.isOpaqueCube()) return true;
		if(blk instanceof BlockHotGasDuct) {
			return ((BlockHotGasDuct) blk).isPointInsideWall(this.worldObj, bx, by, bz, px, py, pz, 0.08D);
		}
		return false;
	}

	private void updateVisuals() {
		float t = (float) this.particleAge / (float) Math.max(1, this.particleMaxAge);

		if(intakeMode) {
			this.particleRed = startR;
			this.particleGreen = startG;
			this.particleBlue = startB;
			this.particleScale = this.baseScale * (1.05F - 0.35F * t);
			if(t < 0.25F) {
				this.particleAlpha = (t / 0.25F) * this.maxAlpha;
			} else if(t > 0.55F) {
				this.particleAlpha = ((1.0F - t) / 0.45F) * this.maxAlpha;
			} else {
				this.particleAlpha = this.maxAlpha;
			}
		} else {
			// 随距离降温并混入环境雾色
			this.particleRed = startR * (1.0F - 0.22F * t);
			this.particleGreen = startG * (1.0F - 0.14F * t);
			this.particleBlue = startB * (1.0F - 0.06F * t);
			this.particleScale = this.baseScale * (0.85F + 0.85F * t);
			if(t < 0.15F) {
				this.particleAlpha = (t / 0.15F) * this.maxAlpha;
			} else if(t > 0.50F) {
				this.particleAlpha = ((1.0F - t) / 0.50F) * this.maxAlpha;
			} else {
				this.particleAlpha = this.maxAlpha;
			}
		}
		if(this.particleAlpha < 0.01F) this.particleAlpha = 0.01F;
	}
}
