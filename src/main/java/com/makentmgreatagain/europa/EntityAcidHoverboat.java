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
	private static final int DW_STEER = 18;

	private int posRotIncrements;
	private double interpX;
	private double interpY;
	private double interpZ;
	private double interpYaw;
	private double interpPitch;
	@SideOnly(Side.CLIENT)
	private double serverVelX;
	@SideOnly(Side.CLIENT)
	private double serverVelY;
	@SideOnly(Side.CLIENT)
	private double serverVelZ;
	private double speedMultiplier = 0.07D;
	private float fanAngle;
	private float prevFanAngle;
	private float steerAngle;
	private float prevSteerAngle;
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
		this.dataWatcher.addObject(DW_STEER, Float.valueOf(0.0F));
	}

	public float getFanSpeed() {
		return this.dataWatcher.getWatchableObjectFloat(DW_FAN_SPEED);
	}

	public float getSteerSync() {
		return this.dataWatcher.getWatchableObjectFloat(DW_STEER);
	}

	@SideOnly(Side.CLIENT)
	public float getInterpolatedFanAngle(float partialTicks) {
		return this.prevFanAngle + (this.fanAngle - this.prevFanAngle) * partialTicks;
	}

	@SideOnly(Side.CLIENT)
	public float getInterpolatedSteer(float partialTicks) {
		return this.prevSteerAngle + (this.steerAngle - this.prevSteerAngle) * partialTicks;
	}

	@Override
	public AxisAlignedBB getCollisionBox(Entity other) {
		// 不与酸海鸥发生实体碰撞，防止停肩或伴飞的宠物海鸥撞在气垫船碰撞箱上卡住或顶偏船体
		if(other instanceof com.makentmgreatagain.europa.entity.EntityAcidPetrel) {
			return null;
		}
		return other.boundingBox;
	}

	@Override
	public void applyEntityCollision(Entity other) {
		if(other instanceof com.makentmgreatagain.europa.entity.EntityAcidPetrel) {
			return;
		}
		super.applyEntityCollision(other);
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
			// 对齐驾驶舱座椅中心（ModelAcidHoverboat 坐垫位于 Z = -6..+2 像素，中心约 -0.10 格）
			double offFwd = -0.10D;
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

	private boolean isLocalPilot() {
		return this.worldObj != null && this.worldObj.isRemote
				&& this.riddenByEntity != null
				&& com.makentmgreatagain.MakeNTMGreatAgain.proxy != null
				&& com.makentmgreatagain.MakeNTMGreatAgain.proxy.isLocalPlayer(this.riddenByEntity);
	}

	@Override
	@SideOnly(Side.CLIENT)
	public void setVelocity(double x, double y, double z) {
		this.serverVelX = x;
		this.serverVelY = y;
		this.serverVelZ = z;
		// 本地玩家亲自驾驶时不让滞后 1~2 tick 的服务端速度包覆写本地预测速度
		if(!isLocalPilot()) {
			this.motionX = x;
			this.motionY = y;
			this.motionZ = z;
		}
	}

	@Override
	@SideOnly(Side.CLIENT)
	public void setPositionAndRotation2(double x, double y, double z, float yaw, float pitch, int incr) {
		if(isLocalPilot()) {
			double dx = x - this.posX;
			double dy = y - this.posY;
			double dz = z - this.posZ;
			// 对齐原版 EntityBoat：本地驾驶时忽略正常 1~2 tick 网络延迟偏差，防止拉扯抖动
			if(dx * dx + dy * dy + dz * dz <= 1.25D) {
				return;
			}
			this.posRotIncrements = 3;
		} else {
			this.posRotIncrements = Math.max(1, incr);
		}
		this.interpX = x;
		this.interpY = y;
		this.interpZ = z;
		this.interpYaw = yaw;
		this.interpPitch = pitch;
		if(!isLocalPilot()) {
			this.motionX = this.serverVelX;
			this.motionY = this.serverVelY;
			this.motionZ = this.serverVelZ;
		}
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
		this.prevSteerAngle = this.steerAngle;

		if(this.worldObj.isRemote && !isLocalPilot()) {
			float fSpd = getFanSpeed();
			this.fanAngle += 8.0F + fSpd * 34.0F;
			float targetSteer = getSteerSync();
			this.steerAngle += (targetSteer - this.steerAngle) * 0.35F;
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
			return;
		}

		// ---- 与原版 1.7.10 船一致的操控手感（鼠标朝向 + WASD 推进，速度平滑爬坡，碰撞不碎裂） ----
		double waterTop = sampleWaterSurfaceY();
		boolean overLiquid = (waterTop > 0.0D);

		double prevSpeed = Math.sqrt(this.motionX * this.motionX + this.motionZ * this.motionZ);
		float forwardInput = 0.0F;
		if(this.riddenByEntity instanceof EntityLivingBase) {
			EntityLivingBase driver = (EntityLivingBase) this.riddenByEntity;
			forwardInput = driver.moveForward;
			float driveYaw = driver.rotationYaw + -driver.moveStrafing * 90.0F;
			double rad = (double) driveYaw * Math.PI / 180.0D;
			double thrust = overLiquid ? 0.05D : 0.032D;
			this.motionX += -Math.sin(rad) * this.speedMultiplier * (double) forwardInput * thrust;
			this.motionZ += Math.cos(rad) * this.speedMultiplier * (double) forwardInput * thrust;
		}

		// 速度上限与原版船同款加速曲线（水上高速顺滑，陆地平稳低速登岸）
		double maxSpeed = overLiquid ? 0.50D : 0.26D;
		double curSpeed = Math.sqrt(this.motionX * this.motionX + this.motionZ * this.motionZ);
		if(curSpeed > maxSpeed) {
			double scale = maxSpeed / curSpeed;
			this.motionX *= scale;
			this.motionZ *= scale;
			curSpeed = maxSpeed;
		}

		if(curSpeed > prevSpeed && this.speedMultiplier < maxSpeed) {
			this.speedMultiplier += (maxSpeed - this.speedMultiplier) / 35.0D;
			if(this.speedMultiplier > maxSpeed) {
				this.speedMultiplier = maxSpeed;
			}
		} else {
			this.speedMultiplier -= (this.speedMultiplier - 0.07D) / 35.0D;
			if(this.speedMultiplier < 0.07D) {
				this.speedMultiplier = 0.07D;
			}
		}

		// 气垫垂直浮力（悬浮于酸海液面之上 +0.14 格，确保乘员不受液面溅蚀）
		if(overLiquid) {
			double targetY = waterTop + 0.14D;
			double diff = targetY - this.posY;
			this.motionY += diff * 0.28D;
			this.motionY *= 0.65D;
		} else {
			this.motionY -= 0.045D;
			if(this.motionY < -0.55D) this.motionY = -0.55D;
			if(this.onGround) {
				this.motionX *= 0.80D;
				this.motionZ *= 0.80D;
			}
		}

		this.moveEntity(this.motionX, this.motionY, this.motionZ);
		if(this.onGround && !overLiquid) {
			this.motionY = 0.0D;
		}

		// 仅在出现真实大幅偏差（撞墙/被卡住）时平滑纠偏，平时完全由本地预测驱动
		if(this.worldObj.isRemote && this.posRotIncrements > 0) {
			double nx = this.posX + (this.interpX - this.posX) / (double) this.posRotIncrements;
			double ny = this.posY + (this.interpY - this.posY) / (double) this.posRotIncrements;
			double nz = this.posZ + (this.interpZ - this.posZ) / (double) this.posRotIncrements;
			this.posRotIncrements--;
			this.setPosition(nx, ny, nz);
		}

		// 水面滑行阻尼（贴近原版船 0.99 惯性滑行）
		double drag = overLiquid ? 0.985D : 0.88D;
		this.motionX *= drag;
		this.motionZ *= drag;

		// 船体航向自动对齐实际运动方向（与原版船一致，每 tick 最多转 20°）
		double moveDx = this.posX - this.prevPosX;
		double moveDz = this.posZ - this.prevPosZ;
		double yawDelta = 0.0D;
		if(moveDx * moveDx + moveDz * moveDz > 0.001D) {
			double targetYaw = Math.atan2(-moveDx, moveDz) * 180.0D / Math.PI;
			yawDelta = MathHelper.wrapAngleTo180_double(targetYaw - (double) this.rotationYaw);
			if(yawDelta > 20.0D) yawDelta = 20.0D;
			if(yawDelta < -20.0D) yawDelta = -20.0D;
			this.rotationYaw = (float) ((double) this.rotationYaw + yawDelta);
		}

		// 加速轻微仰角、风扇转速与联动尾舵角
		float targetPitch = (float) MathHelper.clamp_double(-forwardInput * curSpeed * 4.5D, -3.0D, 2.0D);
		this.rotationPitch += (targetPitch - this.rotationPitch) * 0.25F;
		this.setRotation(this.rotationYaw, this.rotationPitch);

		float fanVal = (this.riddenByEntity != null) ? (0.35F + (float) (curSpeed / maxSpeed) * 0.95F) : 0.0F;
		float steerVal = MathHelper.clamp_float((float) yawDelta / 14.0F, -1.0F, 1.0F);
		this.fanAngle += 8.0F + fanVal * 34.0F;
		this.steerAngle += (steerVal - this.steerAngle) * 0.40F;

		if(!this.worldObj.isRemote) {
			this.dataWatcher.updateObject(DW_FAN_SPEED, Float.valueOf(fanVal));
			this.dataWatcher.updateObject(DW_STEER, Float.valueOf(steerVal));

			// 柔和的低频工业风机巡航音效
			if(this.riddenByEntity != null && curSpeed > 0.12D) {
				this.soundTicker++;
				if(this.soundTicker >= 18) {
					this.soundTicker = 0;
					this.worldObj.playSoundAtEntity(this, "minecart.base", 0.18F, 0.55F + (float) (curSpeed * 0.55D));
				}
			}
		} else if(fanVal > 0.15F && (this.ticksExisted & 1) == 0) {
			// 行驶时左右双排气管排出轻微工业尾烟（精确对齐新排气管口）
			double rad = Math.toRadians(this.rotationYaw);
			double side = ((this.ticksExisted & 2) == 0) ? 0.56D : -0.56D;
			double bx = this.posX + Math.sin(rad) * 0.63D + Math.cos(rad) * side;
			double bz = this.posZ - Math.cos(rad) * 0.63D + Math.sin(rad) * side;
			this.worldObj.spawnParticle("smoke",
					bx + (this.rand.nextDouble() - 0.5D) * 0.08D,
					this.posY + 0.96D,
					bz + (this.rand.nextDouble() - 0.5D) * 0.08D,
					Math.sin(rad) * 0.07D, 0.035D, -Math.cos(rad) * 0.07D);
		}

		this.fallDistance = 0.0F;
		// 注意：切勿在此手动调用 updateRiderPosition()！
		// MC 1.7.10 World.updateEntityWithOptionalForce 会在本方法返回后立即更新乘员：
		// 先保存乘员上一 tick 的 lastTickPos/prevPos，再通过 updateRidden() 调用 updateRiderPosition()。
		// 若提前覆写乘员位置，会导致乘员与船体差 1 tick 插值，高速行驶时玩家视觉向前滑出座椅撞进控制台。
	}

	@Override
	protected void readEntityFromNBT(NBTTagCompound nbt) {
	}

	@Override
	protected void writeEntityToNBT(NBTTagCompound nbt) {
	}
}
