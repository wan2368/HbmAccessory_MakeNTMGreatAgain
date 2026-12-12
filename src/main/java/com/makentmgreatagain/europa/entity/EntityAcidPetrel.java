package com.makentmgreatagain.europa.entity;

import com.makentmgreatagain.europa.EuropaLostMode;
import com.makentmgreatagain.europa.EuropaStormManager;

import net.minecraft.block.Block;
import net.minecraft.entity.SharedMonsterAttributes;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.util.DamageSource;
import net.minecraft.util.MathHelper;
import net.minecraft.world.World;

/**
 * 「氟羽酸鸥」(Acid Petrel)：
 * <ul>
 *   <li>生态位：适应欧罗巴 -25°C 酸雾大气的无害长翼掠海鸟，高速滑翔盘旋；</li>
 *   <li>行为：以敏捷优雅的滑翔速度在海面与基地上空盘旋，主动寻觅院子甲板、屋顶或栏杆平稳降落收翅停栖；
 *       玩家跑近、受击或酸雾暴来袭时会迅捷振翅腾空。</li>
 * </ul>
 */
public class EntityAcidPetrel extends EntityEuropaFlier {

	private static final int STATE_SOARING = 0;
	private static final int STATE_APPROACHING_PERCH = 1;
	private static final int STATE_PERCHED = 2;

	private int aiState = STATE_SOARING;
	private double orbitCenterX;
	private double orbitCenterY;
	private double orbitCenterZ;
	private double orbitRadius = 14.0D;
	private double orbitAngle;
	private double orbitDir = 1.0D;

	private int perchX;
	private int perchY;
	private int perchZ;
	private int stateTimer = 140;
	private int glideCycle;

	public EntityAcidPetrel(World world) {
		super(world);
		this.setSize(0.62F, 0.55F);
		this.experienceValue = 1;
		if(world != null) {
			this.orbitAngle = world.rand.nextDouble() * Math.PI * 2.0D;
			this.orbitDir = world.rand.nextBoolean() ? 1.0D : -1.0D;
			this.orbitRadius = 11.0D + world.rand.nextDouble() * 9.0D;
		}
	}

	@Override
	protected void applyEntityAttributes() {
		super.applyEntityAttributes();
		this.getEntityAttribute(SharedMonsterAttributes.maxHealth).setBaseValue(10.0D);
		this.getEntityAttribute(SharedMonsterAttributes.movementSpeed).setBaseValue(0.42D);
	}

	@Override
	protected float getFlapSpeed() {
		return 0.44F;
	}

	@Override
	public boolean attackEntityFrom(DamageSource source, float amount) {
		boolean hit = super.attackEntityFrom(source, amount);
		if(hit && !this.worldObj.isRemote) {
			takeOffFrightened();
		}
		return hit;
	}

	private void takeOffFrightened() {
		this.aiState = STATE_SOARING;
		setFlightFlag(1, false);
		setFlightFlag(2, false);
		this.stateTimer = 160 + this.rand.nextInt(140);
		this.motionY = 0.44D;
		double ang = this.rand.nextDouble() * Math.PI * 2.0D;
		this.motionX = Math.cos(ang) * 0.42D;
		this.motionZ = Math.sin(ang) * 0.42D;
		this.orbitCenterX = this.posX;
		this.orbitCenterY = Math.max(this.posY + 10.0D, EuropaLostMode.SEA_LEVEL + 13.0D);
		this.orbitCenterZ = this.posZ;
	}

	@Override
	protected void updateFlightBehavior() {
		if(this.orbitCenterY < 1.0D) {
			this.orbitCenterX = this.posX;
			this.orbitCenterY = Math.max(this.posY + 5.0D, EuropaLostMode.SEA_LEVEL + 13.0D);
			this.orbitCenterZ = this.posZ;
		}

		// 1. 停栖在院子/甲板/屋顶上（低频检测，零卡顿）
		if(this.aiState == STATE_PERCHED) {
			setFlightFlag(1, true);
			setFlightFlag(2, false);

			if(((this.ticksExisted + this.getEntityId()) & 7) == 0) {
				Block under = this.worldObj.getBlock(
						MathHelper.floor_double(this.posX),
						MathHelper.floor_double(this.posY - 0.3D),
						MathHelper.floor_double(this.posZ));
				if(under == null || !under.getMaterial().isSolid() || isWindStormNow()) {
					takeOffFrightened();
					return;
				}
				EntityPlayer near = this.worldObj.getClosestPlayerToEntity(this, 3.8D);
				if(near != null && !near.isSneaking() && !near.capabilities.isCreativeMode) {
					takeOffFrightened();
					return;
				}
			}

			if((this.ticksExisted % 40) == 0 && this.rand.nextInt(2) == 0) {
				this.rotationYawHead = this.renderYawOffset + (this.rand.nextFloat() - 0.5F) * 70.0F;
			}
			if(this.onGround && (this.ticksExisted % 80) == 0 && this.rand.nextInt(3) == 0) {
				this.motionY = 0.14D;
				this.worldObj.playSoundAtEntity(this, "mob.chicken.say", 0.20F, 1.70F + this.rand.nextFloat() * 0.20F);
			}

			this.stateTimer--;
			if(this.stateTimer <= 0) {
				takeOffFrightened();
			}
			return;
		}

		setFlightFlag(1, false);

		// 2. 俯冲滑降至目标停栖点
		if(this.aiState == STATE_APPROACHING_PERCH) {
			this.stateTimer--;
			if(this.stateTimer <= 0 || (((this.ticksExisted + this.getEntityId()) & 15) == 0 && !isValidPerchBlock(this.perchX, this.perchY, this.perchZ))) {
				this.aiState = STATE_SOARING;
				this.stateTimer = 120 + this.rand.nextInt(100);
				return;
			}

			double tx = this.perchX + 0.5D;
			double ty = this.perchY + 1.02D;
			double tz = this.perchZ + 0.5D;
			double distSq = this.getDistanceSq(tx, ty, tz);
			if(distSq < 0.65D) {
				this.aiState = STATE_PERCHED;
				this.setPosition(tx, this.perchY + 1.0D, tz);
				this.motionX = 0.0D;
				this.motionY = 0.0D;
				this.motionZ = 0.0D;
				setFlightFlag(1, true);
				setFlightFlag(2, false);
				this.stateTimer = 180 + this.rand.nextInt(260);
				return;
			}
			// 远距高速滑降，近距柔和减速拍翼着陆
			boolean braking = distSq < 12.0D;
			setFlightFlag(2, !braking && this.motionY < -0.02D);
			double approachSpeed = braking ? 0.20D : 0.42D;
			steerFlyToward(tx, ty, tz, approachSpeed, braking ? 0.28D : 0.18D);
			return;
		}

		// 3. 高速优雅盘旋滑翔（约原速度 1.8 倍，流畅掠海与绕基地盘旋）
		this.glideCycle++;
		boolean gliding = (this.glideCycle % 95) > 30 && this.motionY <= 0.08D;
		setFlightFlag(2, gliding);

		if(((this.ticksExisted + this.getEntityId()) % 60) == 0) {
			EntityPlayer p = this.worldObj.getClosestPlayerToEntity(this, 48.0D);
			if(p != null) {
				this.orbitCenterX += (p.posX - this.orbitCenterX) * 0.40D;
				this.orbitCenterZ += (p.posZ - this.orbitCenterZ) * 0.40D;
				double baseY = Math.max(p.posY + 9.0D, EuropaLostMode.SEA_LEVEL + 11.0D);
				this.orbitCenterY = Math.min(baseY + 9.0D, Math.max(baseY, this.orbitCenterY));
			}
		}

		this.orbitAngle += 0.048D * this.orbitDir;
		double tx = this.orbitCenterX + Math.cos(this.orbitAngle) * this.orbitRadius;
		double tz = this.orbitCenterZ + Math.sin(this.orbitAngle) * this.orbitRadius;
		double ty = this.orbitCenterY + Math.sin(this.orbitAngle * 2.0D) * 2.6D;

		steerFlyToward(tx, ty, tz, gliding ? 0.40D : 0.46D, 0.15D);

		if(this.isCollidedHorizontally) {
			this.orbitDir = -this.orbitDir;
			this.motionY += 0.18D;
		}

		this.stateTimer--;
		if(this.stateTimer <= 0 && !isWindStormNow()) {
			if(tryPickPerchSpot()) {
				this.aiState = STATE_APPROACHING_PERCH;
				this.stateTimer = 160;
			} else {
				this.stateTimer = 80 + this.rand.nextInt(80);
			}
		}
	}

	private boolean isWindStormNow() {
		if(this.worldObj == null || !EuropaLostMode.isEuropaWorld(this.worldObj)) return false;
		EuropaStormManager.StormData data = EuropaStormManager.getData(this.worldObj);
		return data != null && data.state == EuropaStormManager.STATE_STORM;
	}

	private boolean tryPickPerchSpot() {
		int cx = MathHelper.floor_double(this.posX);
		int cz = MathHelper.floor_double(this.posZ);
		EntityPlayer near = this.worldObj.getClosestPlayerToEntity(this, 40.0D);
		if(near != null && this.rand.nextInt(4) != 0) {
			cx = MathHelper.floor_double(near.posX);
			cz = MathHelper.floor_double(near.posZ);
		}

		int minY = EuropaLostMode.SEA_LEVEL;
		for(int attempt = 0; attempt < 12; attempt++) {
			int rx = cx + this.rand.nextInt(25) - 12;
			int rz = cz + this.rand.nextInt(25) - 12;
			if(!this.worldObj.blockExists(rx, minY, rz)) continue;
			int topY = this.worldObj.getTopSolidOrLiquidBlock(rx, rz) - 1;
			if(topY < minY || topY > 140) continue;
			if(isValidPerchBlock(rx, topY, rz)) {
				this.perchX = rx;
				this.perchY = topY;
				this.perchZ = rz;
				return true;
			}
		}
		return false;
	}

	private boolean isValidPerchBlock(int x, int y, int z) {
		Block b = this.worldObj.getBlock(x, y, z);
		if(b == null || !b.getMaterial().isSolid() || b.getMaterial().isLiquid()) return false;
		return this.worldObj.isAirBlock(x, y + 1, z) && this.worldObj.isAirBlock(x, y + 2, z);
	}

	@Override
	protected String getLivingSound() {
		return "mob.bat.idle";
	}

	@Override
	protected String getHurtSound() {
		return "mob.chicken.hurt";
	}

	@Override
	protected String getDeathSound() {
		return "mob.chicken.hurt";
	}

	@Override
	protected float getSoundPitch() {
		return 1.50F + this.rand.nextFloat() * 0.20F;
	}
}
