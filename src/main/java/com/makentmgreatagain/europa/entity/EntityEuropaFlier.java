package com.makentmgreatagain.europa.entity;

import com.makentmgreatagain.europa.EuropaLostMode;
import com.makentmgreatagain.init.ModBlocks;

import net.minecraft.block.Block;
import net.minecraft.entity.EntityFlying;
import net.minecraft.item.Item;
import net.minecraft.util.MathHelper;
import net.minecraft.world.World;

/**
 * 欧罗巴失联原生飞行生物公共基类：
 * <ul>
 *   <li>天然免疫欧罗巴有毒大气、强风酸雾暴侵蚀与摔落伤害；</li>
 *   <li>支持平滑三维滑翔/扑翼、机身压坡倾角（bankRoll）、俯仰角以及着陆收翅停栖姿态；</li>
 *   <li>当前阶段不产生任何掉落物。</li>
 * </ul>
 */
public abstract class EntityEuropaFlier extends EntityFlying {

	/** DataWatcher 16: bit 0 = 停落收翅, bit 1 = 滑翔展翅, bit 2 = 啄击/攻击前冲 */
	protected static final int DW_FLIGHT_FLAGS = 16;

	public float wingPhase;
	public float prevWingPhase;
	public float bankRoll;
	public float prevBankRoll;
	public float flightPitch;
	public float prevFlightPitch;
	public float perchBlend;
	public float prevPerchBlend;
	public float glideBlend;
	public float prevGlideBlend;

	protected int peckAnimTicks;

	public EntityEuropaFlier(World world) {
		super(world);
	}

	@Override
	protected void entityInit() {
		super.entityInit();
		this.dataWatcher.addObject(DW_FLIGHT_FLAGS, Byte.valueOf((byte) 0));
	}

	protected void setFlightFlag(int mask, boolean val) {
		byte cur = this.dataWatcher.getWatchableObjectByte(DW_FLIGHT_FLAGS);
		byte next = val ? (byte) (cur | mask) : (byte) (cur & ~mask);
		if(next != cur) {
			this.dataWatcher.updateObject(DW_FLIGHT_FLAGS, Byte.valueOf(next));
		}
	}

	public boolean getFlightFlag(int mask) {
		return (this.dataWatcher.getWatchableObjectByte(DW_FLIGHT_FLAGS) & mask) != 0;
	}

	public boolean isPerched() {
		return getFlightFlag(1);
	}

	public boolean isGliding() {
		return getFlightFlag(2);
	}

	public boolean isPeckingVisual() {
		return getFlightFlag(4);
	}

	@Override
	protected Item getDropItem() {
		return null;
	}

	@Override
	protected void dropFewItems(boolean wasRecentlyHit, int lootingModifier) {
		// 暂不做掉落物
	}

	@Override
	protected void dropRareDrop(int par1) {
		// 暂不做掉落物
	}

	protected abstract void updateFlightBehavior();

	protected float getFlapSpeed() {
		return 0.42F;
	}

	@Override
	public void onLivingUpdate() {
		super.onLivingUpdate();

		if(this.peckAnimTicks > 0) {
			this.peckAnimTicks--;
			if(!this.worldObj.isRemote && this.peckAnimTicks == 0) {
				setFlightFlag(4, false);
			}
		}

		if(!this.worldObj.isRemote) {
			this.fallDistance = 0.0F;
			updateFlightBehavior();

			// 防止飞入酸腐核海水或岩浆：贴近液面立即拉升
			if(!isPerched()) {
				int bx = MathHelper.floor_double(this.posX);
				int by = MathHelper.floor_double(this.posY - 0.6D);
				int bz = MathHelper.floor_double(this.posZ);
				Block below = this.worldObj.getBlock(bx, by, bz);
				Block at = this.worldObj.getBlock(bx, MathHelper.floor_double(this.posY), bz);
				if((below != null && below.getMaterial().isLiquid())
						|| (at != null && at.getMaterial().isLiquid())
						|| (ModBlocks.acid_nuclear_seawater != null && below == ModBlocks.acid_nuclear_seawater)) {
					this.motionY = Math.max(this.motionY + 0.14D, 0.24D);
				}
			}
		}

		// 客户端同步扑翼、收翅过渡、滑翔过渡、机身压坡与俯仰动画
		this.prevWingPhase = this.wingPhase;
		this.prevBankRoll = this.bankRoll;
		this.prevFlightPitch = this.flightPitch;
		this.prevPerchBlend = this.perchBlend;
		this.prevGlideBlend = this.glideBlend;

		boolean perched = isPerched();
		boolean gliding = isGliding();
		this.perchBlend += ((perched ? 1.0F : 0.0F) - this.perchBlend) * 0.28F;
		this.glideBlend += (((!perched && gliding) ? 1.0F : 0.0F) - this.glideBlend) * 0.16F;
		if(!perched) {
			double hSpeed = Math.sqrt(this.motionX * this.motionX + this.motionZ * this.motionZ);
			float rate = gliding ? 0.05F : (getFlapSpeed() + (float) Math.min(0.40D, hSpeed * 0.75D));
			this.wingPhase += rate;

			float targetPitch = 0.0F;
			if(hSpeed > 0.02D) {
				targetPitch = (float) (-Math.atan2(this.motionY, Math.max(0.04D, hSpeed)) * (180.0D / Math.PI));
				targetPitch = MathHelper.clamp_float(targetPitch, -36.0F, 36.0F);
			}
			this.flightPitch += (targetPitch - this.flightPitch) * 0.20F;

			if(hSpeed > 0.02D) {
				float desiredYaw = (float) (Math.atan2(this.motionZ, this.motionX) * (180.0D / Math.PI)) - 90.0F;
				float yawDelta = MathHelper.wrapAngleTo180_float(desiredYaw - this.renderYawOffset);
				if(this.worldObj.isRemote) {
					this.renderYawOffset += yawDelta * 0.24F;
					this.rotationYawHead = this.renderYawOffset;
				}
				float targetRoll = MathHelper.clamp_float(-yawDelta * 1.4F, -32.0F, 32.0F);
				this.bankRoll += (targetRoll - this.bankRoll) * 0.16F;
			} else {
				this.bankRoll *= 0.85F;
			}
		} else {
			this.flightPitch *= 0.75F;
			this.bankRoll *= 0.75F;
		}
	}

	@Override
	public void moveEntityWithHeading(float strafe, float forward) {
		if(isPerched()) {
			// 停栖地面时启用正常站立重力，稳稳落在方块上不漂移
			this.motionX *= 0.55D;
			this.motionZ *= 0.55D;
			this.motionY -= 0.08D;
			this.moveEntity(this.motionX, this.motionY, this.motionZ);
			if(this.onGround) {
				this.motionY = 0.0D;
			}
		} else {
			// 三维平滑飞行阻力
			this.moveEntity(this.motionX, this.motionY, this.motionZ);
			this.motionX *= 0.91D;
			this.motionY *= 0.89D;
			this.motionZ *= 0.91D;
		}
	}

	protected void steerFlyToward(double tx, double ty, double tz, double speed, double accel) {
		double dx = tx - this.posX;
		double dy = ty - this.posY;
		double dz = tz - this.posZ;
		double len = Math.sqrt(dx * dx + dy * dy + dz * dz);
		if(len < 0.001D) return;
		double vx = (dx / len) * speed;
		double vy = (dy / len) * speed;
		double vz = (dz / len) * speed;
		this.motionX += (vx - this.motionX) * accel;
		this.motionY += (vy - this.motionY) * accel;
		this.motionZ += (vz - this.motionZ) * accel;
		faceDirection(this.motionX, this.motionZ, 18.0F);
	}

	protected void faceDirection(double dx, double dz, float maxTurn) {
		if(dx * dx + dz * dz < 0.0002D) return;
		float targetYaw = (float) (Math.atan2(dz, dx) * (180.0D / Math.PI)) - 90.0F;
		float delta = MathHelper.wrapAngleTo180_float(targetYaw - this.rotationYaw);
		this.rotationYaw += MathHelper.clamp_float(delta, -maxTurn, maxTurn);
		this.renderYawOffset = this.rotationYaw;
		this.rotationYawHead = this.rotationYaw;
	}

	@Override
	protected void updateEntityActionState() {
		// 完全由自定义三维飞行状态机驱动
	}

	@Override
	public boolean getCanSpawnHere() {
		return this.posY >= EuropaLostMode.SEA_LEVEL + 4 && this.worldObj.checkNoEntityCollision(this.boundingBox);
	}

	@Override
	protected boolean canDespawn() {
		return true;
	}

	@Override
	protected float getSoundVolume() {
		return 0.50F;
	}
}
