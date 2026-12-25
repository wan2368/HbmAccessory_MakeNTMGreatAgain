package com.makentmgreatagain.client;

import com.makentmgreatagain.blocks.BlockGasHydrateDeposit;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import net.minecraft.client.particle.EntityFX;
import net.minecraft.client.renderer.Tessellator;
import net.minecraft.util.IIcon;
import net.minecraft.world.World;

/**
 * 可燃冰矿层专用幽蓝甲烷火焰粒子（仅客户端渲染）：
 * 物理、尺寸衰减与全亮行为完全对齐原版 {@code EntityFlameFX}，使用独立甲烷蓝贴图避免橙色正片叠底发绿。
 */
@SideOnly(Side.CLIENT)
public class ParticleBlueFlame extends EntityFX {

	private final float flameScale;

	public ParticleBlueFlame(World world, double x, double y, double z, double mX, double mY, double mZ) {
		super(world, x, y, z, mX, mY, mZ);
		this.motionX = this.motionX * 0.01D + mX;
		this.motionY = this.motionY * 0.01D + mY;
		this.motionZ = this.motionZ * 0.01D + mZ;
		this.posX += (double) ((this.rand.nextFloat() - this.rand.nextFloat()) * 0.05F);
		this.posY += (double) ((this.rand.nextFloat() - this.rand.nextFloat()) * 0.05F);
		this.posZ += (double) ((this.rand.nextFloat() - this.rand.nextFloat()) * 0.05F);
		this.flameScale = this.particleScale * (0.95F + this.rand.nextFloat() * 0.35F);
		this.particleRed = 1.0F;
		this.particleGreen = 1.0F;
		this.particleBlue = 1.0F;
		this.particleMaxAge = (int) (8.0D / (Math.random() * 0.8D + 0.2D)) + 4;
		this.noClip = true;

		IIcon icon = BlockGasHydrateDeposit.iconBlueFlameParticle;
		if(icon == null) icon = BlockGasHydrateDeposit.iconBlueFire0;
		if(icon != null) {
			this.setParticleIcon(icon);
		}
	}

	@Override
	public int getFXLayer() {
		return 1;
	}

	@Override
	public void renderParticle(Tessellator tess, float partialTicks, float rotX, float rotXZ, float rotZ, float rotYZ, float rotXY) {
		if(this.particleIcon == null) return;
		float f = ((float) this.particleAge + partialTicks) / (float) Math.max(1, this.particleMaxAge);
		this.particleScale = this.flameScale * (1.0F - f * f * 0.5F);
		super.renderParticle(tess, partialTicks, rotX, rotXZ, rotZ, rotYZ, rotXY);
	}

	@Override
	public int getBrightnessForRender(float partialTicks) {
		return 0x00F000F0;
	}

	@Override
	public float getBrightness(float partialTicks) {
		return 1.0F;
	}

	@Override
	public void onUpdate() {
		this.prevPosX = this.posX;
		this.prevPosY = this.posY;
		this.prevPosZ = this.posZ;
		if(this.particleAge++ >= this.particleMaxAge) {
			this.setDead();
		}
		this.moveEntity(this.motionX, this.motionY, this.motionZ);
		this.motionX *= 0.96D;
		this.motionY *= 0.96D;
		this.motionZ *= 0.96D;
		if(this.onGround) {
			this.motionX *= 0.7D;
			this.motionZ *= 0.7D;
		}
	}
}
