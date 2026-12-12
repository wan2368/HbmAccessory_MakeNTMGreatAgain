package com.makentmgreatagain.europa;

import com.makentmgreatagain.init.ModBlocks;
import com.makentmgreatagain.init.ModItems;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import net.minecraft.block.Block;
import net.minecraft.block.material.Material;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.AxisAlignedBB;
import net.minecraft.util.DamageSource;
import net.minecraft.util.MathHelper;
import net.minecraft.world.World;

/**
 * 欧罗巴「耐酸钛铅气垫船」载具实体：
 * <ul>
 *   <li>完全免疫酸腐核海水与火焰腐蚀，乘员高踞气垫之上，跨海航行不触发海水蚀甲；</li>
 *   <li>可在酸腐核海水 / 普通水面高速巡航（~12.4 m/s），亦可低速登岸滑行、撞岸绝不碎裂；</li>
 *   <li>玩家右键登船/下船；左键敲击优先直接收回玩家物品栏，避免落入酸海被销毁。</li>
 * </ul>
 */
public class EntityAcidHoverboat extends Entity {

	private static final int DW_FAN_SPEED = 17;

	private int posRotIncrements;
	private double interpX;
	private double interpY;
	private double interpZ;
	private double interpYaw;
	private double interpPitch;
	private float yawVelocity;
	private float fanAngle;
	private float prevFanAngle;
	private int soundTicker;

	public EntityAcidHoverboat(World world) {
		super(world);
		this.preventEntitySpawning = true;
		this.setSize(1.65F, 0.72F);
		this.yOffset = 0.0F;
		this.stepHeight = 0.65F;
		this.isImmuneToFire = true;
	}

	public EntityAcidHoverboat(World world, double x, double y, double z) {
		this(world);
		this.setPosition(x, y, z);
		this.prevPosX = x;
		this.prevPosY = y;
		this.prevPosZ = z;
	}

	@Override
	protected boolean canTriggerWalking() {
		return false;
	}

	@Override
	protected void entityInit() {
		this.dataWatcher.addObject(DW_FAN_SPEED, Float.valueOf(0.0F));
	}

	public float getFanSpeed() {
		return this.dataWatcher.getWatchableObjectFloat(DW_FAN_SPEED);
	}

	@SideOnly(Side.CLIENT)
	public float getInterpolatedFanAngle(float partialTicks) {
		return this.prevFanAngle + (this.fanAngle - this.prevFanAngle) * partialTicks;
	}

	@Override
	public AxisAlignedBB getCollisionBox(Entity other) {
		return other.boundingBox;
	}

	@Override
	public AxisAlignedBB getBoundingBox() {
		return this.boundingBox;
	}

	@Override
	public boolean canBePushed() {
		return true;
	}

	@Override
	public boolean canBeCollidedWith() {
		return !this.isDead;
	}

	@Override
	public double getMountedYOffset() {
		// 驾驶位明显高出酸腐核海水液面，确保乘员不受液面溅蚀
		return 0.42D;
	}

	@Override
	public void updateRiderPosition() {
		if(this.riddenByEntity != null) {
			double rad = Math.toRadians(this.rotationYaw);
			double offFwd = 0.12D;
			double rx = this.posX - Math.sin(rad) * offFwd;
			double rz = this.posZ + Math.cos(rad) * offFwd;
			this.riddenByEntity.setPosition(rx, this.posY + this.getMountedYOffset() + this.riddenByEntity.getYOffset(), rz);
		}
	}

	@Override
	public boolean interactFirst(EntityPlayer player) {
		if(this.riddenByEntity != null && this.riddenByEntity instanceof EntityPlayer && this.riddenByEntity != player) {
			return true;
		}
		if(!this.worldObj.isRemote) {
			player.mountEntity(this);
		}
		return true;
	}

	@Override
	public boolean attackEntityFrom(DamageSource source, float amount) {
		if(this.isEntityInvulnerable() || this.isDead) return false;
		// 完全免疫酸腐核海水、火焰、熔岩与溺水伤害
		if(source == BlockAcidNuclearSeawater.DMG_ACID_SEA
				|| source == DamageSource.inFire
				|| source == DamageSource.onFire
				|| source == DamageSource.lava
				|| source == DamageSource.drown
				|| source == DamageSource.fall) {
			return false;
		}
		if(this.worldObj.isRemote) return true;

		Entity attacker = source.getEntity();
		if(attacker instanceof EntityPlayer) {
			EntityPlayer player = (EntityPlayer) attacker;
			// 仅在空船或玩家潜行左键时整船回收，防止驾驶中误敲掉船
			if(this.riddenByEntity != null && !player.isSneaking()) {
				return false;
			}
			if(this.riddenByEntity != null) {
				this.riddenByEntity.mountEntity(null);
			}
			if(!player.capabilities.isCreativeMode && ModItems.acid_hoverboat != null) {
				ItemStack item = new ItemStack(ModItems.acid_hoverboat, 1);
				// 优先直接收进玩家背包，避免掉落到酸腐核海水中被静默销毁
				if(!player.inventory.addItemStackToInventory(item)) {
					this.entityDropItem(item, 0.5F);
				} else {
					player.inventory.markDirty();
					if(player.inventoryContainer != null) {
						player.inventoryContainer.detectAndSendChanges();
					}
				}
			}
			this.worldObj.playSoundAtEntity(this, "random.pop", 0.75F, 0.9F);
			this.setDead();
			return true;
		}
		return false;
	}

	@Override
	@SideOnly(Side.CLIENT)
	public void setPositionAndRotation2(double x, double y, double z, float yaw, float pitch, int incr) {
		this.interpX = x;
		this.interpY = y;
		this.interpZ = z;
		this.interpYaw = yaw;
		this.interpPitch = pitch;
		this.posRotIncrements = Math.max(1, incr);
	}

	private boolean isHoverLiquid(Block b) {
		if(b == null) return false;
		if(ModBlocks.acid_nuclear_seawater != null && b == ModBlocks.acid_nuclear_seawater) return true;
		return b.getMaterial() == Material.water;
	}

	/** 采样船底多点液面高度，返回 -1 表示下方无液面（陆地/冰面滑行）。 */
	private double sampleWaterSurfaceY() {
		double bestY = -1.0D;
		double[] ox = new double[] { 0.0D, -0.65D, 0.65D, -0.65D, 0.65D };
		double[] oz = new double[] { 0.0D, -0.85D, -0.85D, 0.85D, 0.85D };
		int baseY = MathHelper.floor_double(this.posY);

		for(int i = 0; i < ox.length; i++) {
			int bx = MathHelper.floor_double(this.posX + ox[i]);
			int bz = MathHelper.floor_double(this.posZ + oz[i]);
			for(int dy = 1; dy >= -1; dy--) {
				int by = baseY + dy;
				if(by < 1 || by > 254) continue;
				Block b = this.worldObj.getBlock(bx, by, bz);
				if(isHoverLiquid(b)) {
					double top = by + 1.0D;
					if(top > bestY) bestY = top;
					break;
				}
			}
		}
		return bestY;
	}

	@Override
	public void onUpdate() {
		super.onUpdate();
		this.prevPosX = this.posX;
		this.prevPosY = this.posY;
		this.prevPosZ = this.posZ;
		this.prevRotationYaw = this.rotationYaw;
		this.prevRotationPitch = this.rotationPitch;
		this.prevFanAngle = this.fanAngle;

		if(this.worldObj.isRemote) {
			float fSpd = getFanSpeed();
			this.fanAngle += 8.0F + fSpd * 34.0F;
			if(this.posRotIncrements > 0) {
				double nx = this.posX + (this.interpX - this.posX) / (double) this.posRotIncrements;
				double ny = this.posY + (this.interpY - this.posY) / (double) this.posRotIncrements;
				double nz = this.posZ + (this.interpZ - this.posZ) / (double) this.posRotIncrements;
				double dyaw = MathHelper.wrapAngleTo180_double(this.interpYaw - (double) this.rotationYaw);
				this.rotationYaw = (float) ((double) this.rotationYaw + dyaw / (double) this.posRotIncrements);
				this.rotationPitch = (float) ((double) this.rotationPitch + (this.interpPitch - (double) this.rotationPitch) / (double) this.posRotIncrements);
				this.posRotIncrements--;
				this.setPosition(nx, ny, nz);
				this.setRotation(this.rotationYaw, this.rotationPitch);
			}
			// 行驶时尾部气垫推进器排出轻量气雾与贴水气垫飞沫
			if(fSpd > 0.15F && (this.ticksExisted & 1) == 0) {
				double rad = Math.toRadians(this.rotationYaw);
				double bx = this.posX + Math.sin(rad) * 1.25D;
				double bz = this.posZ - Math.cos(rad) * 1.25D;
				this.worldObj.spawnParticle("smoke",
						bx + (this.rand.nextDouble() - 0.5D) * 0.45D,
						this.posY + 0.42D,
						bz + (this.rand.nextDouble() - 0.5D) * 0.45D,
						Math.sin(rad) * 0.12D, 0.02D, -Math.cos(rad) * 0.12D);
			}
			return;
		}

		// ---- 服务端物理模拟（稳定、丝滑、永不碰碎） ----
		double waterTop = sampleWaterSurfaceY();
		boolean overLiquid = (waterTop > 0.0D);

		float forwardInput = 0.0F;
		float strafeInput = 0.0F;
		if(this.riddenByEntity instanceof EntityLivingBase) {
			EntityLivingBase driver = (EntityLivingBase) this.riddenByEntity;
			forwardInput = driver.moveForward;
			strafeInput = driver.moveStrafing;
		}

		// 1. 灵敏平滑转向（A/D 转向，带惯性阻尼）
		if(Math.abs(strafeInput) > 0.05F) {
			this.yawVelocity -= strafeInput * 1.45F;
		}
		this.yawVelocity *= 0.72F;
		if(this.yawVelocity > 6.5F) this.yawVelocity = 6.5F;
		if(this.yawVelocity < -6.5F) this.yawVelocity = -6.5F;
		this.rotationYaw += this.yawVelocity;

		// 2. 气垫推进与限速（水上 ~12.4 m/s 高速跨海，陆地/冰面平稳低速滑行登岸）
		double rad = Math.toRadians(this.rotationYaw);
		double dirX = -Math.sin(rad);
		double dirZ = Math.cos(rad);
		double accel = overLiquid ? 0.052D : 0.026D;
		double maxSpeed = overLiquid ? 0.62D : 0.28D;

		if(forwardInput > 0.05F) {
			this.motionX += dirX * accel * forwardInput;
			this.motionZ += dirZ * accel * forwardInput;
		} else if(forwardInput < -0.05F) {
			this.motionX += dirX * (accel * 0.55D) * forwardInput;
			this.motionZ += dirZ * (accel * 0.55D) * forwardInput;
		}

		// 轻微侧向纠偏（既有气垫船漂移手感，又不会失控打滑）
		double curSpeed = Math.sqrt(this.motionX * this.motionX + this.motionZ * this.motionZ);
		if(curSpeed > 0.02D && Math.abs(forwardInput) > 0.05F) {
			double align = overLiquid ? 0.14D : 0.18D;
			double targetVx = dirX * curSpeed * (forwardInput >= 0.0F ? 1.0D : -1.0D);
			double targetVz = dirZ * curSpeed * (forwardInput >= 0.0F ? 1.0D : -1.0D);
			this.motionX += (targetVx - this.motionX) * align;
			this.motionZ += (targetVz - this.motionZ) * align;
		}

		// 水面/地面阻力与最高巡航速度封顶
		double drag = overLiquid ? 0.925D : 0.86D;
		this.motionX *= drag;
		this.motionZ *= drag;
		curSpeed = Math.sqrt(this.motionX * this.motionX + this.motionZ * this.motionZ);
		if(curSpeed > maxSpeed) {
			double s = maxSpeed / curSpeed;
			this.motionX *= s;
			this.motionZ *= s;
			curSpeed = maxSpeed;
		}

		// 3. 气垫垂直浮力（悬浮于酸海液面之上 +0.16 格，稳定平滑无抖动）
		if(overLiquid) {
			double targetY = waterTop + 0.14D;
			double diff = targetY - this.posY;
			this.motionY += diff * 0.28D;
			this.motionY *= 0.65D;
		} else {
			this.motionY -= 0.045D;
			if(this.motionY < -0.55D) this.motionY = -0.55D;
		}

		this.moveEntity(this.motionX, this.motionY, this.motionZ);
		if(this.onGround && !overLiquid) {
			this.motionY = 0.0D;
		}

		// 4. 加速仰角与尾部风扇转速同步
		float targetPitch = (float) MathHelper.clamp_double(-forwardInput * curSpeed * 9.0D, -6.5D, 4.5D);
		this.rotationPitch += (targetPitch - this.rotationPitch) * 0.25F;
		float fanVal = (this.riddenByEntity != null) ? (0.35F + (float) (curSpeed / maxSpeed) * 0.95F) : 0.0F;
		this.dataWatcher.updateObject(DW_FAN_SPEED, Float.valueOf(fanVal));
		this.fanAngle += 8.0F + fanVal * 34.0F;

		// 柔和的低频工业风机巡航音效
		if(this.riddenByEntity != null && curSpeed > 0.12D) {
			this.soundTicker++;
			if(this.soundTicker >= 18) {
				this.soundTicker = 0;
				this.worldObj.playSoundAtEntity(this, "minecart.base", 0.18F, 0.55F + (float) (curSpeed * 0.55D));
			}
		}

		this.fallDistance = 0.0F;
		this.updateRiderPosition();
	}

	@Override
	protected void readEntityFromNBT(NBTTagCompound nbt) {
	}

	@Override
	protected void writeEntityToNBT(NBTTagCompound nbt) {
	}
}
