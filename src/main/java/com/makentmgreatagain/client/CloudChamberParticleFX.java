package com.makentmgreatagain.client;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import net.minecraft.client.particle.EntityFX;
import net.minecraft.world.World;

/**
 * 威尔逊云室高亮蓝色电离径迹粒子（全亮渲染，暗处依然清晰可见）。
 *
 * <p>独立为顶级类而不是 {@code BlockXenCrystal} 的内部类：否则专用服务端对
 * {@code BlockXenCrystal} 的其他内部类（如 TileEntity / ItemBlock）做反射检查时，
 * JVM 解析 {@code InnerClasses} 表会触碰 {@code @SideOnly(Side.CLIENT)} 内部类而崩服。</p>
 */
@SideOnly(Side.CLIENT)
public class CloudChamberParticleFX extends EntityFX {

	public CloudChamberParticleFX(World world, double x, double y, double z,
			double vx, double vy, double vz, int maxAge) {
		super(world, x, y, z, 0.0D, 0.0D, 0.0D);
		this.motionX = vx;
		this.motionY = vy;
		this.motionZ = vz;
		this.noClip = true;
		this.particleScale = 0.35F + world.rand.nextFloat() * 0.15F;
		this.particleMaxAge = Math.max(4, maxAge);
		this.particleRed = 0.25F;
		this.particleGreen = 0.85F;
		this.particleBlue = 1.00F;
		this.particleAlpha = 0.95F;
		this.setParticleTextureIndex(0);
	}

	@Override
	public int getBrightnessForRender(float partialTicks) {
		return 15728880;
	}

	@Override
	public void onUpdate() {
		this.prevPosX = this.posX;
		this.prevPosY = this.posY;
		this.prevPosZ = this.posZ;
		if(this.particleAge++ >= this.particleMaxAge) {
			this.setDead();
			return;
		}
		this.moveEntity(this.motionX, this.motionY, this.motionZ);
		this.motionX *= 0.94D;
		this.motionY *= 0.94D;
		this.motionZ *= 0.94D;
		this.particleAlpha = Math.max(0.0F, 0.95F * (1.0F - (float) this.particleAge / (float) this.particleMaxAge));
	}
}
