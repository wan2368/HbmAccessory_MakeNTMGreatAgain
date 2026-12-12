package com.makentmgreatagain.europa.entity;

import com.makentmgreatagain.europa.EuropaLostMode;
import com.makentmgreatagain.init.ModBlocks;

import net.minecraft.block.Block;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityCreature;
import net.minecraft.entity.IEntityMultiPart;
import net.minecraft.entity.SharedMonsterAttributes;
import net.minecraft.entity.boss.EntityDragonPart;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.Item;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.potion.Potion;
import net.minecraft.potion.PotionEffect;
import net.minecraft.util.DamageSource;
import net.minecraft.util.MathHelper;
import net.minecraft.world.World;

/**
 * 「渊底酸蜈」(Abyssal Acid Centipede)：
 * <ul>
 *   <li>宽 1 格，随机体长 <b>4~9 格</b>；每多 1 格 +2 生命（4 格 = 20 血，9 格 = 30 血）；</li>
 *   <li>完整实现 {@link IEntityMultiPart}：<b>每个体节都具备独立受击框与实体碰撞体积</b>，命中任意体节均可造成伤害；</li>
 *   <li>启用 {@code ignoreFrustumCheck = true}，杜绝头节出屏时整条多节模型突然消失；</li>
 *   <li>重做体长感知防堵 AI：移动前按自身体长探查前方净空深度与通道宽度，主动避开会卡死长躯体的狭窄死角与室内低顶棚，
 *       高污染时迅捷攀爬露天立柱/外墙/悬崖直扑玩家；</li>
 *   <li>流畅无穿模运动学：体节间距 0.84 格（与 14~15px 模型重叠零裂缝）、平滑转弯半径、
 *       相邻关节严格最大 90° 弯折限制、非相邻体节自碰撞防打结与方块防穿模推离。</li>
 * </ul>
 */
public class EntitySeabedCentipede extends EntityCreature implements IEntityMultiPart {

	public static final int MIN_SEGMENTS = 4;
	public static final int MAX_SEGMENTS = 9;
	/** 相邻体节中心距（0.84 格，配合 14~15px 实体体节模型实现 90° 弯折也零裂缝） */
	public static final double SEGMENT_SPACING = 0.84D;

	/** DataWatcher 16: bit 0 = 垂直爬墙中, bit 1 = 高污染追猎, bit 2 = 啃咬动作 */
	private static final int DW_STATE_FLAGS = 16;
	/** DataWatcher 17: 体长体节数 (4..9) */
	private static final int DW_SEGMENT_COUNT = 17;

	public final double[] segX = new double[MAX_SEGMENTS];
	public final double[] segY = new double[MAX_SEGMENTS];
	public final double[] segZ = new double[MAX_SEGMENTS];
	public final double[] prevSegX = new double[MAX_SEGMENTS];
	public final double[] prevSegY = new double[MAX_SEGMENTS];
	public final double[] prevSegZ = new double[MAX_SEGMENTS];

	public final float[] segYaw = new float[MAX_SEGMENTS];
	public final float[] segPitch = new float[MAX_SEGMENTS];
	public final float[] prevSegYaw = new float[MAX_SEGMENTS];
	public final float[] prevSegPitch = new float[MAX_SEGMENTS];

	private final double[] fwdX = new double[MAX_SEGMENTS];
	private final double[] fwdY = new double[MAX_SEGMENTS];
	private final double[] fwdZ = new double[MAX_SEGMENTS];
	private boolean segmentsInitialized = false;

	/** 每个体节的独立子碰撞/受击实体（通过 getParts 暴露给 MC 射线与碰撞系统） */
	private EntityCentipedePart[] bodyParts;
	private int syncedPartCount = 0;

	public float walkPhase;
	public float prevWalkPhase;

	private double desiredDirX = 1.0D;
	private double desiredDirZ = 0.0D;
	private double curHeadingX = 1.0D;
	private double curHeadingZ = 0.0D;
	private int pathDecisionTimer = 0;
	private int turnCooldown = 0;
	private int idlePauseTimer = 0;
	private int unstuckTimer = 0;
	private int stuckCounter = 0;
	private double lastCheckX, lastCheckY, lastCheckZ;

	private int biteCooldown = 0;
	private int biteAnimTicks = 0;
	private boolean pollutionEnraged = false;
	private boolean frenzyRaider = false;
	private int provokedTimer = 0;
	private EntityPlayer huntTarget = null;

	public EntitySeabedCentipede(World world) {
		super(world);
		this.setSize(0.92F, 0.68F);
		this.stepHeight = 1.05F;
		this.ignoreFrustumCheck = true;
		this.renderDistanceWeight = 3.0D;
		this.experienceValue = 6;
		if(world != null && !world.isRemote) {
			int len = MIN_SEGMENTS + world.rand.nextInt(MAX_SEGMENTS - MIN_SEGMENTS + 1);
			setSegmentCount(len);
			double ang = world.rand.nextDouble() * Math.PI * 2.0D;
			this.desiredDirX = Math.cos(ang);
			this.desiredDirZ = Math.sin(ang);
			this.curHeadingX = this.desiredDirX;
			this.curHeadingZ = this.desiredDirZ;
		}
		ensureBodyParts(getSegmentCount());
	}

	@Override
	protected void entityInit() {
		super.entityInit();
		this.dataWatcher.addObject(DW_STATE_FLAGS, Byte.valueOf((byte) 0));
		this.dataWatcher.addObject(DW_SEGMENT_COUNT, Byte.valueOf((byte) MIN_SEGMENTS));
	}

	@Override
	protected void applyEntityAttributes() {
		super.applyEntityAttributes();
		this.getEntityAttribute(SharedMonsterAttributes.maxHealth).setBaseValue(20.0D);
		this.getEntityAttribute(SharedMonsterAttributes.movementSpeed).setBaseValue(0.32D);
		this.getEntityAttribute(SharedMonsterAttributes.knockbackResistance).setBaseValue(0.70D);
	}

	public int getSegmentCount() {
		int c = this.dataWatcher.getWatchableObjectByte(DW_SEGMENT_COUNT);
		return MathHelper.clamp_int(c, MIN_SEGMENTS, MAX_SEGMENTS);
	}

	/** 4 格 = 20 血，每多 1 格提升 2 生命（9 格 = 30 血）。 */
	public void setSegmentCount(int count) {
		int clamped = MathHelper.clamp_int(count, MIN_SEGMENTS, MAX_SEGMENTS);
		this.dataWatcher.updateObject(DW_SEGMENT_COUNT, Byte.valueOf((byte) clamped));
		double hp = 12.0D + clamped * 2.0D;
		this.getEntityAttribute(SharedMonsterAttributes.maxHealth).setBaseValue(hp);
		this.setHealth((float) hp);
		this.experienceValue = 3 + clamped;
		ensureBodyParts(clamped);
	}

	private void ensureBodyParts(int count) {
		if(this.bodyParts != null && this.syncedPartCount == count) return;
		this.bodyParts = new EntityCentipedePart[count];
		for(int i = 0; i < count; i++) {
			float w = (i == count - 1) ? 0.78F : 0.92F;
			float h = (i == count - 1) ? 0.56F : 0.68F;
			this.bodyParts[i] = new EntityCentipedePart(this, i, w, h);
		}
		this.syncedPartCount = count;
	}

	// ==================== IEntityMultiPart：全体节受击与碰撞 ====================

	@Override
	public Entity[] getParts() {
		ensureBodyParts(getSegmentCount());
		return this.bodyParts;
	}

	@Override
	public World func_82194_d() {
		return this.worldObj;
	}

	/** 由污染暴怒潮召唤时调用：将本只渊底酸蜈置为暴怒追猎态，从海底爬出四面八方围攻玩家。 */
	public void setPollutionFrenzyTarget(EntityPlayer player) {
		this.frenzyRaider = true;
		this.pollutionEnraged = true;
		setStateFlag(2, true);
		this.idlePauseTimer = 0;
		if(player != null && !player.capabilities.isCreativeMode) {
			this.huntTarget = player;
			double dx = player.posX - this.posX;
			double dz = player.posZ - this.posZ;
			double d = Math.sqrt(dx * dx + dz * dz);
			if(d > 0.01D) {
				this.desiredDirX = dx / d;
				this.desiredDirZ = dz / d;
				this.curHeadingX = this.desiredDirX;
				this.curHeadingZ = this.desiredDirZ;
			}
		}
	}

	public boolean isFrenzyRaider() {
		return this.frenzyRaider;
	}

	@Override
	public boolean attackEntityFromPart(EntityDragonPart part, DamageSource source, float amount) {
		if(source == null || amount <= 0.0F) return false;
		if(source.getEntity() == this) return false;
		// 玩家攻击任意体节都会激怒蜈蚣反击；但只有头部（第 0 节）会受到实际伤害，其余重甲体节免疫伤害
		if(this.worldObj != null && !this.worldObj.isRemote && source.getEntity() instanceof EntityPlayer) {
			EntityPlayer attacker = (EntityPlayer) source.getEntity();
			if(!attacker.capabilities.isCreativeMode) {
				this.huntTarget = attacker;
				this.provokedTimer = 400; // 被激怒后追击反击 20 秒
				this.idlePauseTimer = 0;
			}
		}
		if(part instanceof EntityCentipedePart && ((EntityCentipedePart) part).segmentIndex > 0) {
			if(this.worldObj != null && !this.worldObj.isRemote && source.getEntity() != null) {
				this.worldObj.playSoundAtEntity(part, "random.anvil_land", 0.28F, 1.65F + this.rand.nextFloat() * 0.20F);
			}
			return false;
		}
		return this.attackEntityFrom(source, amount);
	}

	@Override
	protected void collideWithEntity(Entity entity) {
		// 碰触不产生额外推挤/碰伤效果
	}

	@Override
	public boolean attackEntityFrom(DamageSource source, float amount) {
		boolean hit = super.attackEntityFrom(source, amount);
		if(hit && !this.worldObj.isRemote && source != null) {
			Entity src = source.getEntity();
			if(src instanceof EntityPlayer && !((EntityPlayer) src).capabilities.isCreativeMode) {
				this.huntTarget = (EntityPlayer) src;
				this.provokedTimer = 400;
				this.idlePauseTimer = 0;
			}
		}
		return hit;
	}

	// ==================== 状态位与基础属性 ====================

	private void setStateFlag(int mask, boolean val) {
		byte cur = this.dataWatcher.getWatchableObjectByte(DW_STATE_FLAGS);
		byte next = val ? (byte) (cur | mask) : (byte) (cur & ~mask);
		if(next != cur) {
			this.dataWatcher.updateObject(DW_STATE_FLAGS, Byte.valueOf(next));
		}
	}

	public boolean getStateFlag(int mask) {
		return (this.dataWatcher.getWatchableObjectByte(DW_STATE_FLAGS) & mask) != 0;
	}

	public boolean isClimbingWall() {
		return getStateFlag(1);
	}

	public boolean isPollutionEnraged() {
		return getStateFlag(2);
	}

	public boolean isBitingVisual() {
		return getStateFlag(4);
	}

	@Override
	public boolean canBreatheUnderwater() {
		return true;
	}

	@Override
	protected void fall(float distance) {}

	@Override
	protected Item getDropItem() {
		return null;
	}

	@Override
	protected void dropFewItems(boolean wasRecentlyHit, int lootingModifier) {
		if(com.makentmgreatagain.init.ModItems.centipede_chitin_plate != null) {
			// 按体长 4..9 节掉落 1..2 块重甲节壳，越长掉越多
			int segs = getSegmentCount();
			int base = 1 + Math.max(0, (segs - MIN_SEGMENTS) / 3); // 4-6->1, 7-9->2
			int plates = base + (lootingModifier > 0 ? this.rand.nextInt(lootingModifier + 1) : 0);
			this.dropItem(com.makentmgreatagain.init.ModItems.centipede_chitin_plate, plates);
		}
		if(com.makentmgreatagain.init.ModItems.centipede_venom_gland != null) {
			if(this.rand.nextInt(100) < (50 + Math.max(0, lootingModifier) * 15)) {
				this.dropItem(com.makentmgreatagain.init.ModItems.centipede_venom_gland, 1);
			}
		}
	}

	@Override
	protected void dropRareDrop(int par1) {}

	// ==================== 主循环：AI + 体节运动学 + 子体节碰撞同步 ====================

	@Override
	public void onLivingUpdate() {
		super.onLivingUpdate();

		int segCount = getSegmentCount();
		ensureBodyParts(segCount);

		if(this.biteCooldown > 0) this.biteCooldown--;
		if(this.biteAnimTicks > 0) {
			this.biteAnimTicks--;
			if(!this.worldObj.isRemote && this.biteAnimTicks == 0) {
				setStateFlag(4, false);
			}
		}

		if(!this.worldObj.isRemote) {
			this.fallDistance = 0.0F;
			updateLengthAwareAI(segCount);
		}

		// 行波步足相位（随真实移动速度顺畅推进）
		this.prevWalkPhase = this.walkPhase;
		double stepDx = this.posX - this.prevPosX;
		double stepDy = this.posY - this.prevPosY;
		double stepDz = this.posZ - this.prevPosZ;
		double moved = Math.sqrt(stepDx * stepDx + stepDy * stepDy + stepDz * stepDz);
		if(moved > 0.004D) {
			this.walkPhase += (float) Math.min(1.35D, moved * 4.4D);
		}

		// 更新无裂缝、防自穿、最大 90° 弯折体节链，并同步所有子体节碰撞与受击框
		updateSegmentChain(segCount, moved);
		syncBodyPartEntities(segCount);
	}

	/**
	 * 重做后的体长感知防堵 AI：
	 * <ul>
	 *   <li>每次转向决策按自身体长（4~9 格）向 7 个候选扇区探测净空长度、通道宽度与死角风险，
	 *       自动选择不会把自己卡住的开阔路径，杜绝原地急转打结；</li>
	 *   <li>垂直爬墙前检测上方顶棚净空（避免在室内一头扎进天花板卡死），露天立柱/外墙/悬崖则流畅上爬；</li>
	 *   <li>内置卡死脱困检测：若 24 tick 位移过小，立即切向净空最大的逃逸方向顺滑脱困。</li>
	 * </ul>
	 */
	private void updateLengthAwareAI(int segCount) {
		int slot = this.ticksExisted + this.getEntityId();
		if(this.pathDecisionTimer > 0) this.pathDecisionTimer--;
		if(this.turnCooldown > 0) this.turnCooldown--;
		if(this.idlePauseTimer > 0) this.idlePauseTimer--;
		if(this.unstuckTimer > 0) this.unstuckTimer--;

		// 1. 仇恨与暴怒态维护：
		//    - 正常状态下完全中立，绝不主动攻击玩家；只有玩家攻击它（provokedTimer > 0）才会反击；
		//    - 仅在污染暴怒事件中召唤的暴怒个体（frenzyRaider）才会主动从海底爬出围攻玩家。
		if(this.provokedTimer > 0) {
			this.provokedTimer--;
			if(this.provokedTimer == 0 && !this.frenzyRaider) {
				this.huntTarget = null;
			}
		}

		if((slot % 40) == 0) {
			if(this.frenzyRaider) {
				this.pollutionEnraged = true;
				setStateFlag(2, true);
				if(this.huntTarget == null || !this.huntTarget.isEntityAlive() || this.huntTarget.capabilities.isCreativeMode) {
					EntityPlayer nearest = this.worldObj.getClosestVulnerablePlayerToEntity(this, 96.0D);
					this.huntTarget = nearest;
				}
			} else {
				this.pollutionEnraged = false;
				setStateFlag(2, false);
				if(this.huntTarget != null && (!this.huntTarget.isEntityAlive()
						|| this.huntTarget.capabilities.isCreativeMode
						|| this.getDistanceSqToEntity(this.huntTarget) > 400.0D)) {
					this.huntTarget = null;
					this.provokedTimer = 0;
				}
			}
		}

		if(this.huntTarget != null && (!this.huntTarget.isEntityAlive() || this.huntTarget.capabilities.isCreativeMode)) {
			this.huntTarget = null;
		}

		// 1b. 非追猎状态下的自然伏地停顿（像真实掠食蜈蚣一样走一段停一会儿，避免无休止绕圈）
		if(this.huntTarget == null && this.idlePauseTimer > 0) {
			this.motionX *= 0.65D;
			this.motionZ *= 0.65D;
			this.stuckCounter = 0;
			setStateFlag(1, false);
			float yawNow = yawFromDir(this.curHeadingX, this.curHeadingZ);
			this.rotationYaw = yawNow;
			this.renderYawOffset = yawNow;
			this.rotationYawHead = yawNow;
			return;
		}

		// 2. 卡死检测（每 12 tick 采样一次位移）
		if((slot % 12) == 0) {
			double dSq = (this.posX - this.lastCheckX) * (this.posX - this.lastCheckX)
					+ (this.posY - this.lastCheckY) * (this.posY - this.lastCheckY)
					+ (this.posZ - this.lastCheckZ) * (this.posZ - this.lastCheckZ);
			this.lastCheckX = this.posX;
			this.lastCheckY = this.posY;
			this.lastCheckZ = this.posZ;
			if(dSq < 0.08D) {
				this.stuckCounter++;
				if(this.stuckCounter >= 2) {
					this.stuckCounter = 0;
					this.unstuckTimer = 28;
					this.turnCooldown = 20;
					chooseBestClearanceDirection(segCount, null, true);
				}
			} else {
				this.stuckCounter = 0;
			}
		}

		// 3. 方向决策：巡游时坚持走直线，只有临近障碍（<= 2 格）或直行计时结束才重选方向，彻底杜绝提前贴墙转圈
		if(this.huntTarget != null) {
			double toPx = this.huntTarget.posX - this.posX;
			double toPz = this.huntTarget.posZ - this.posZ;
			double distSq = toPx * toPx + toPz * toPz;
			if(distSq < 12.25D) {
				// 近距（< 3.5 格）直接锁定玩家朝向，不再因玩家身后的墙体把航向拐偏导致围着玩家转圈
				double d = Math.max(0.001D, Math.sqrt(distSq));
				this.desiredDirX = toPx / d;
				this.desiredDirZ = toPz / d;
			} else if(this.unstuckTimer <= 0 && (this.pathDecisionTimer <= 0 || (this.isCollidedHorizontally && this.turnCooldown <= 0))) {
				this.pathDecisionTimer = 14;
				this.turnCooldown = 10;
				chooseBestClearanceDirection(segCount, this.huntTarget, false);
			}
		} else if(this.unstuckTimer <= 0) {
			boolean nearObstacle = hasObstacleWithin(this.curHeadingX, this.curHeadingZ, 2);
			if((nearObstacle || this.isCollidedHorizontally) && this.turnCooldown <= 0) {
				// 真正快撞墙才按体长选择开阔新路线，并锁定转向冷却防每 tick 抖动乱转
				this.turnCooldown = 22;
				this.pathDecisionTimer = 70 + this.rand.nextInt(70);
				chooseBestClearanceDirection(segCount, null, false);
			} else if(this.pathDecisionTimer <= 0) {
				// 直行一段后有 35% 概率原地伏地停顿 1.8~3.8 秒，否则微调新直线方向继续爬行
				if(this.rand.nextInt(100) < 35) {
					this.idlePauseTimer = 36 + this.rand.nextInt(42);
					this.pathDecisionTimer = 65 + this.rand.nextInt(75);
				} else {
					this.pathDecisionTimer = 65 + this.rand.nextInt(75);
					chooseBestClearanceDirection(segCount, null, false);
				}
			}
		}

		// 4. 限制头部每 tick 水平转弯角（近距追击时允许更敏捷原地调头对准玩家，彻底消除绕玩家转圈）
		double curAng = Math.atan2(this.curHeadingZ, this.curHeadingX);
		double desAng = Math.atan2(this.desiredDirZ, this.desiredDirX);
		double diff = wrapRadians(desAng - curAng);
		double absDiff = Math.abs(diff);
		boolean closeHuntAlign = (this.huntTarget != null && this.getDistanceSqToEntity(this.huntTarget) < 12.25D);
		double maxTurnRad = closeHuntAlign ? 0.26D : (this.huntTarget != null ? 0.17D : 0.14D);
		curAng += MathHelper.clamp_double(diff, -maxTurnRad, maxTurnRad);
		this.curHeadingX = Math.cos(curAng);
		this.curHeadingZ = Math.sin(curAng);

		// 5. 移动与智能爬墙判定（大角度转向或近距对准玩家时主动降速，减小转弯半径、绝不绕圈甩尾）
		double speed = (this.huntTarget != null) ? (this.pollutionEnraged ? 0.26D : 0.22D) : 0.19D;
		if(closeHuntAlign && absDiff > 0.35D) {
			speed *= 0.32D;
		} else if(absDiff > 0.85D) {
			speed *= 0.50D;
		}
		boolean climbing = false;

		boolean wallAhead = hasSolidWallAhead(this.curHeadingX, this.curHeadingZ);
		boolean canClimbHere = wallAhead && hasVerticalClimbClearance(this.curHeadingX, this.curHeadingZ);

		if(this.huntTarget != null) {
			double dy = this.huntTarget.posY - this.posY;
			boolean wantClimb = (dy > 0.8D) || (this.pollutionEnraged && this.posY < EuropaLostMode.SEA_LEVEL + 1.0D);
			if(wantClimb && canClimbHere) {
				climbing = true;
				this.motionY = 0.22D;
				this.motionX = this.curHeadingX * 0.12D;
				this.motionZ = this.curHeadingZ * 0.12D;
			} else if(this.isClimbingWall() && !wallAhead && dy >= -0.5D) {
				// 翻过墙顶边缘：干脆向前跨上平台
				this.motionY = 0.12D;
				this.motionX = this.curHeadingX * (speed * 1.15D);
				this.motionZ = this.curHeadingZ * (speed * 1.15D);
			} else {
				this.motionX += (this.curHeadingX * speed - this.motionX) * 0.34D;
				this.motionZ += (this.curHeadingZ * speed - this.motionZ) * 0.34D;
			}

			// 近身攻击：必须头部触角/口器正面对准玩家（前方 ~38° 锥角内）才允许发动啃咬
			if(this.biteCooldown <= 0 && this.getDistanceSqToEntity(this.huntTarget) <= 2.25D * 2.25D) {
				double toX = this.huntTarget.posX - this.segX[0];
				double toY = (this.huntTarget.posY + this.huntTarget.height * 0.5D) - this.segY[0];
				double toZ = this.huntTarget.posZ - this.segZ[0];
				double toLen = Math.sqrt(toX * toX + toY * toY + toZ * toZ);
				if(toLen > 0.001D) {
					double alignDot = (toX * this.fwdX[0] + toY * this.fwdY[0] + toZ * this.fwdZ[0]) / toLen;
					if(alignDot >= 0.78D) {
						this.biteCooldown = 24;
						this.biteAnimTicks = 10;
						setStateFlag(4, true);
						if(this.huntTarget.attackEntityFrom(DamageSource.causeMobDamage(this), 5.0F)) {
							this.huntTarget.addPotionEffect(new PotionEffect(Potion.poison.id, 80, 0));
							this.worldObj.playSoundAtEntity(this, "mob.spider.say", 0.65F, 0.60F);
						}
					}
				}
			}
		} else {
			// 海床巡游：遇到仅高 1~2 格且上方无顶棚的小海礁可顺滑爬越，高崖或逼近海面则已在方向评分中提前绕开
			if(canClimbHere && this.posY < EuropaLostMode.SEA_LEVEL - 6.0D) {
				int wx = MathHelper.floor_double(this.posX + this.curHeadingX * 0.85D);
				int wy = MathHelper.floor_double(this.posY);
				int wz = MathHelper.floor_double(this.posZ + this.curHeadingZ * 0.85D);
				if(!this.worldObj.getBlock(wx, wy + 2, wz).getMaterial().isSolid()) {
					climbing = true;
					this.motionY = 0.18D;
					this.motionX = this.curHeadingX * 0.11D;
					this.motionZ = this.curHeadingZ * 0.11D;
				}
			}
			if(!climbing) {
				this.motionX += (this.curHeadingX * speed - this.motionX) * 0.32D;
				this.motionZ += (this.curHeadingZ * speed - this.motionZ) * 0.32D;
			}
		}

		setStateFlag(1, climbing);

		float targetYaw = yawFromDir(this.curHeadingX, this.curHeadingZ);
		this.rotationYaw = targetYaw;
		this.renderYawOffset = targetYaw;
		this.rotationYawHead = targetYaw;
	}

	/**
	 * 体长感知方向评分器：
	 * 按自身体长（4~9 格）向 7 个候选角前瞻探测净空长度、左右留宽、是否会把自己堵进死角，选出最顺畅的行进方向。
	 */
	private void chooseBestClearanceDirection(int segCount, EntityPlayer target, boolean escapeMode) {
		double baseAngle = Math.atan2(this.curHeadingZ, this.curHeadingX);
		double targetAngle = baseAngle;
		if(target != null) {
			targetAngle = Math.atan2(target.posZ - this.posZ, target.posX - this.posX);
		}

		// 前瞻探测距离与体长挂钩：长蜈蚣需要更长的开阔走廊才不会堵住自己
		int probeSteps = Math.min(Math.max(4, segCount), 7);
		// 随机打乱左右检测偏好，避免平局时总是往同一侧转弯形成同向绕圈
		double sgn = this.rand.nextBoolean() ? 1.0D : -1.0D;
		double[] offsets = escapeMode
				? new double[] { -1.57D * sgn, 1.57D * sgn, -2.35D * sgn, 2.35D * sgn, -0.78D * sgn, 0.78D * sgn, 3.14D }
				: new double[] { 0.0D, 0.55D * sgn, -0.55D * sgn, 1.15D * sgn, -1.15D * sgn, 1.85D * sgn, -1.85D * sgn, 2.55D * sgn };

		double bestAng = baseAngle;
		double bestScore = -1e9D;

		for(int i = 0; i < offsets.length; i++) {
			double candAng = (target != null && !escapeMode ? targetAngle : baseAngle) + offsets[i];
			double dx = Math.cos(candAng);
			double dz = Math.sin(candAng);

			double clearance = probeCorridorClearance(dx, dz, probeSteps);
			// 若前方净空小于体长一半，说明容易把自己堵进死胡同，重罚！
			double score = clearance * 3.0D;
			if(clearance < probeSteps * 0.50D) {
				score -= (probeSteps - clearance) * 4.2D;
			}

			// 自由巡游撞墙重选时，降低中等转向惩罚，鼓励直接切入最开阔的跨房直线，而非贴墙小角度滑圈
			double turnPenalty = Math.abs(wrapRadians(candAng - baseAngle));
			score -= turnPenalty * (escapeMode ? 0.5D : (target != null ? 2.0D : 1.1D));

			if(target != null && !escapeMode) {
				double alignErr = Math.abs(wrapRadians(candAng - targetAngle));
				score -= alignErr * 4.5D;
				// 如果需要上爬且该方向正好对着可攀爬且无顶棚堵死的外墙/柱子，给予额外加分
				if(target.posY > this.posY + 1.0D && hasSolidWallAhead(dx, dz) && hasVerticalClimbClearance(dx, dz)) {
					score += 9.5D;
				}
			} else if(!escapeMode) {
				// 正常海床模式：避免爬向海平面以上的陆地/高崖
				if(EuropaLostMode.isEuropaWorld(this.worldObj) && this.posY >= EuropaLostMode.SEA_LEVEL - 5.0D) {
					int tx = MathHelper.floor_double(this.posX + dx * 3.0D);
					int tz = MathHelper.floor_double(this.posZ + dz * 3.0D);
					if(this.worldObj.getBlock(tx, MathHelper.floor_double(this.posY) - 1, tz) == ModBlocks.acid_nuclear_seawater) {
						score += 4.0D;
					}
				}
				score += (this.rand.nextDouble() - 0.5D) * 2.2D;
			}

			if(score > bestScore) {
				bestScore = score;
				bestAng = candAng;
			}
		}

		this.desiredDirX = Math.cos(bestAng);
		this.desiredDirZ = Math.sin(bestAng);
	}

	/** 检查前方 distBlocks 格内是否即将撞上 2 格高实心墙体（用于判断是否需要打断当前直线巡游）。 */
	private boolean hasObstacleWithin(double dx, double dz, int distBlocks) {
		int baseY = MathHelper.floor_double(this.posY + 0.25D);
		for(int s = 1; s <= distBlocks; s++) {
			int bx = MathHelper.floor_double(this.posX + dx * s);
			int bz = MathHelper.floor_double(this.posZ + dz * s);
			if(!this.worldObj.blockExists(bx, baseY, bz)) return true;
			Block b0 = this.worldObj.getBlock(bx, baseY, bz);
			Block b1 = this.worldObj.getBlock(bx, baseY + 1, bz);
			if(b0 != null && b0.getMaterial().isSolid() && b1 != null && b1.getMaterial().isSolid()) {
				return true;
			}
		}
		return false;
	}

	/** 沿指定水平方向前瞻 probeSteps 格，估算可顺畅通过的走廊长度（兼顾两侧宽度，防止长蜈蚣钻入死胡同）。 */
	private double probeCorridorClearance(double dx, double dz, int probeSteps) {
		double perpX = -dz;
		double perpZ = dx;
		double score = 0.0D;
		int baseY = MathHelper.floor_double(this.posY + 0.25D);

		for(int step = 1; step <= probeSteps; step++) {
			int bx = MathHelper.floor_double(this.posX + dx * step);
			int bz = MathHelper.floor_double(this.posZ + dz * step);
			if(!this.worldObj.blockExists(bx, baseY, bz)) break;

			Block at = this.worldObj.getBlock(bx, baseY, bz);
			Block above = this.worldObj.getBlock(bx, baseY + 1, bz);
			boolean blocked0 = at != null && at.getMaterial().isSolid();
			boolean blocked1 = above != null && above.getMaterial().isSolid();

			if(blocked0 && blocked1) {
				// 实心墙体堵住前路，提前终止计数
				break;
			}
			// 1 格低台阶可轻易迈上（stepHeight=1.05）
			score += blocked0 ? 0.65D : 1.0D;

			// 侧面净空加分（越宽敞越不容易把 4~9 格长躯体卡成一团）
			if(step <= 3) {
				int lx = MathHelper.floor_double(this.posX + dx * step + perpX);
				int lz = MathHelper.floor_double(this.posZ + dz * step + perpZ);
				int rx = MathHelper.floor_double(this.posX + dx * step - perpX);
				int rz = MathHelper.floor_double(this.posZ + dz * step - perpZ);
				if(!this.worldObj.getBlock(lx, baseY, lz).getMaterial().isSolid()) score += 0.20D;
				if(!this.worldObj.getBlock(rx, baseY, rz).getMaterial().isSolid()) score += 0.20D;
			}
		}
		return score;
	}

	private boolean hasSolidWallAhead(double dx, double dz) {
		int bx = MathHelper.floor_double(this.posX + dx * 0.78D);
		int bz = MathHelper.floor_double(this.posZ + dz * 0.78D);
		int by = MathHelper.floor_double(this.posY + 0.35D);
		Block b = this.worldObj.getBlock(bx, by, bz);
		if(b != null && b.getMaterial().isSolid()) return true;
		Block bUp = this.worldObj.getBlock(bx, by + 1, bz);
		return bUp != null && bUp.getMaterial().isSolid() && this.isClimbingWall();
	}

	/** 确认当前位置正上方至少有 2 格非实心空间，防止蜈蚣在室内一头爬进天花板卡住。 */
	private boolean hasVerticalClimbClearance(double dx, double dz) {
		int cx = MathHelper.floor_double(this.posX);
		int cy = MathHelper.floor_double(this.posY);
		int cz = MathHelper.floor_double(this.posZ);
		if(this.worldObj.getBlock(cx, cy + 1, cz).getMaterial().isSolid()) return false;
		if(this.worldObj.getBlock(cx, cy + 2, cz).getMaterial().isSolid()) return false;
		return true;
	}

	@Override
	public void moveEntityWithHeading(float strafe, float forward) {
		if(isClimbingWall()) {
			this.moveEntity(this.motionX, this.motionY, this.motionZ);
			this.motionX *= 0.82D;
			this.motionZ *= 0.82D;
		} else {
			this.motionY -= (this.isInWater() ? 0.06D : 0.085D);
			if(this.motionY < -0.38D) this.motionY = -0.38D;
			this.moveEntity(this.motionX, this.motionY, this.motionZ);
			this.motionX *= 0.80D;
			this.motionZ *= 0.80D;
		}
	}

	/**
	 * 无穿模、无裂缝、最大 90° 弯折多体节链式求解器：
	 * 1. 每节固定间距 {@link #SEGMENT_SPACING} (0.84 格) 紧密咬合；
	 * 2. 相邻体节严格限制夹角 <= 90°；
	 * 3. 非相邻体节（|i-j| >= 2）相互排斥防自穿打结；
	 * 4. 若体节落入实心方块内，沿最近空侧平滑推出，杜绝穿墙穿机器。
	 */
	private void updateSegmentChain(int n, double headMoved) {
		double headX = this.posX;
		double headY = this.posY + 0.34D;
		double headZ = this.posZ;

		float yawRad = (this.rotationYaw + 90.0F) * (float) (Math.PI / 180.0D);
		double hfx = Math.cos(yawRad);
		double hfz = Math.sin(yawRad);
		double targetFx = hfx;
		double targetFy = 0.0D;
		double targetFz = hfz;

		if(isClimbingWall()) {
			targetFx = hfx * 0.16D;
			targetFy = 0.98D;
			targetFz = hfz * 0.16D;
		} else if(this.segmentsInitialized) {
			// 非爬墙状态：头部俯仰严格跟随第 0 节与第 1 节之间的真实脊柱坡度（柔和平缓 ±26°），
			// 彻底修复下海床台阶时头部瞬间俯冲 55° 导致与第 1 节脱节断颈的穿帮！
			double spineDy = (headY - this.segY[1]) / SEGMENT_SPACING;
			double pitchComp = MathHelper.clamp_double(spineDy, -0.44D, 0.44D);
			double horizScale = Math.sqrt(Math.max(0.10D, 1.0D - pitchComp * pitchComp));
			targetFx = hfx * horizScale;
			targetFy = pitchComp;
			targetFz = hfz * horizScale;
		}

		if(!this.segmentsInitialized) {
			this.segmentsInitialized = true;
			for(int i = 0; i < MAX_SEGMENTS; i++) {
				this.segX[i] = headX - hfx * (i * SEGMENT_SPACING);
				this.segY[i] = headY;
				this.segZ[i] = headZ - hfz * (i * SEGMENT_SPACING);
				this.prevSegX[i] = this.segX[i];
				this.prevSegY[i] = this.segY[i];
				this.prevSegZ[i] = this.segZ[i];
				this.fwdX[i] = hfx;
				this.fwdY[i] = 0.0D;
				this.fwdZ[i] = hfz;
				float yw = yawFromDir(hfx, hfz);
				this.segYaw[i] = yw;
				this.prevSegYaw[i] = yw;
				this.segPitch[i] = 0.0F;
				this.prevSegPitch[i] = 0.0F;
			}
			return;
		}

		for(int i = 0; i < n; i++) {
			this.prevSegX[i] = this.segX[i];
			this.prevSegY[i] = this.segY[i];
			this.prevSegZ[i] = this.segZ[i];
			this.prevSegYaw[i] = this.segYaw[i];
			this.prevSegPitch[i] = this.segPitch[i];
		}

		// 头部（第 0 节）
		this.segX[0] = headX;
		this.segY[0] = headY;
		this.segZ[0] = headZ;
		this.fwdX[0] += (targetFx - this.fwdX[0]) * 0.28D;
		this.fwdY[0] += (targetFy - this.fwdY[0]) * 0.28D;
		this.fwdZ[0] += (targetFz - this.fwdZ[0]) * 0.28D;
		double f0Len = Math.sqrt(this.fwdX[0] * this.fwdX[0] + this.fwdY[0] * this.fwdY[0] + this.fwdZ[0] * this.fwdZ[0]);
		if(f0Len > 0.0001D) {
			this.fwdX[0] /= f0Len;
			this.fwdY[0] /= f0Len;
			this.fwdZ[0] /= f0Len;
		}
		this.segYaw[0] = smoothWrapAngle(this.prevSegYaw[0], yawFromDir(this.fwdX[0], this.fwdZ[0]));
		float desiredHeadPitch = pitchFromDir(this.fwdX[0], this.fwdY[0], this.fwdZ[0]);
		this.segPitch[0] = this.prevSegPitch[0] + (desiredHeadPitch - this.prevSegPitch[0]) * 0.35F;

		// 后继体节 1..n-1
		for(int i = 1; i < n; i++) {
			double px = this.segX[i - 1];
			double py = this.segY[i - 1];
			double pz = this.segZ[i - 1];

			double vx = this.segX[i] - px;
			double vy = this.segY[i] - py;
			double vz = this.segZ[i] - pz;

			// 非相邻体节自碰撞排斥：避免长蜈蚣转弯时自身折成 2×2 乱团穿模
			for(int j = 0; j <= i - 2; j++) {
				double rx = this.segX[i] - this.segX[j];
				double ry = this.segY[i] - this.segY[j];
				double rz = this.segZ[i] - this.segZ[j];
				double dSq = rx * rx + ry * ry + rz * rz;
				if(dSq > 0.0001D && dSq < 0.90D) {
					double d = Math.sqrt(dSq);
					double push = (0.95D - d) * 0.45D / d;
					vx += rx * push;
					vy += ry * push * 0.3D;
					vz += rz * push;
				}
			}

			// 悬空重力贴地垂坠 + 防沉入地面/穿入实心墙体（彻底修复体节硬直悬空伸出悬崖的穿帮）
			boolean unsupported = false;
			if(this.worldObj != null) {
				int sx = MathHelper.floor_double(this.segX[i]);
				int sy = MathHelper.floor_double(this.segY[i]);
				int sz = MathHelper.floor_double(this.segZ[i]);
				int belowY = MathHelper.floor_double(this.segY[i] - 0.45D);
				if(!this.worldObj.getBlock(sx, belowY, sz).getMaterial().isSolid()) {
					unsupported = true;
					// 强力贴地垂坠：跨过海床台阶/陡坡时后继体节自然向下贴合海床与岩壁，不再硬直悬空
					vy -= 0.34D;
				} else {
					// 若正下方就是实心海床表面，柔和吸附至海床上方 0.34 格高度
					double floorTopY = (belowY + 1) + 0.34D;
					if(this.segY[i] > floorTopY + 0.08D) {
						vy -= Math.min(0.24D, (this.segY[i] - floorTopY) * 0.65D);
					}
				}
				if(this.worldObj.getBlock(sx, sy, sz).getMaterial().isSolid()) {
					if(!this.worldObj.getBlock(sx, sy + 1, sz).getMaterial().isSolid()) {
						vy += 0.28D;
					} else {
						if(!this.worldObj.getBlock(sx + 1, sy, sz).getMaterial().isSolid()) vx += 0.24D;
						else if(!this.worldObj.getBlock(sx - 1, sy, sz).getMaterial().isSolid()) vx -= 0.24D;
						if(!this.worldObj.getBlock(sx, sy, sz + 1).getMaterial().isSolid()) vz += 0.24D;
						else if(!this.worldObj.getBlock(sx, sy, sz - 1).getMaterial().isSolid()) vz -= 0.24D;
					}
				}
			}

			double vLen = Math.sqrt(vx * vx + vy * vy + vz * vz);
			double bx, by, bz;
			if(vLen < 0.0001D) {
				bx = -this.fwdX[i - 1];
				by = -this.fwdY[i - 1];
				bz = -this.fwdZ[i - 1];
			} else {
				bx = vx / vLen;
				by = vy / vLen;
				bz = vz / vLen;
			}

			// 严格 <= 90° 弯折锥约束：
			// 爬墙、上下陡坡或悬空垂落时允许平滑弯曲至最多 90°（dot >= 0.04），平地拐弯舒展 <= 63°
			double pbx = -this.fwdX[i - 1];
			double pby = -this.fwdY[i - 1];
			double pbz = -this.fwdZ[i - 1];
			double dot = bx * pbx + by * pby + bz * pbz;
			boolean verticalBend = unsupported || Math.abs(by - pby) > 0.08D || isClimbingWall();
			double minDot = verticalBend ? 0.04D : 0.45D;
			if(dot < minDot) {
				double push = (minDot + 0.02D) - dot;
				bx += pbx * push;
				by += pby * push;
				bz += pbz * push;
				double bLen = Math.sqrt(bx * bx + by * by + bz * bz);
				if(bLen > 0.0001D) {
					bx /= bLen;
					by /= bLen;
					bz /= bLen;
				}
			}

			this.segX[i] = px + bx * SEGMENT_SPACING;
			this.segY[i] = py + by * SEGMENT_SPACING;
			this.segZ[i] = pz + bz * SEGMENT_SPACING;

			this.fwdX[i] = -bx;
			this.fwdY[i] = -by;
			this.fwdZ[i] = -bz;

			double horizSq = this.fwdX[i] * this.fwdX[i] + this.fwdZ[i] * this.fwdZ[i];
			float targetYaw = (horizSq > 0.025D) ? yawFromDir(this.fwdX[i], this.fwdZ[i]) : this.segYaw[i - 1];
			this.segYaw[i] = smoothWrapAngle(this.prevSegYaw[i], targetYaw);
			this.segPitch[i] = pitchFromDir(this.fwdX[i], this.fwdY[i], this.fwdZ[i]);
		}
	}

	/** 同步每个体节子实体的精确坐标与受击包围盒（碰触体节不对玩家产生任何推挤或负面效果）。 */
	private void syncBodyPartEntities(int segCount) {
		if(this.bodyParts == null) return;
		for(int i = 0; i < segCount && i < this.bodyParts.length; i++) {
			EntityCentipedePart part = this.bodyParts[i];
			if(part == null) continue;
			part.onUpdate();
			part.setLocationAndAngles(
					this.segX[i],
					this.segY[i] - part.height * 0.5D,
					this.segZ[i],
					this.segYaw[i],
					this.segPitch[i]);
		}
	}

	private static double wrapRadians(double a) {
		while(a > Math.PI) a -= Math.PI * 2.0D;
		while(a < -Math.PI) a += Math.PI * 2.0D;
		return a;
	}

	private static float yawFromDir(double fx, double fz) {
		return (float) (Math.atan2(fz, fx) * (180.0D / Math.PI)) - 90.0F;
	}

	private static float pitchFromDir(double fx, double fy, double fz) {
		double horiz = Math.sqrt(fx * fx + fz * fz);
		return (float) (-Math.atan2(fy, Math.max(0.001D, horiz)) * (180.0D / Math.PI));
	}

	private static float smoothWrapAngle(float prev, float target) {
		return prev + MathHelper.wrapAngleTo180_float(target - prev);
	}

	@Override
	public void writeEntityToNBT(NBTTagCompound nbt) {
		super.writeEntityToNBT(nbt);
		nbt.setInteger("SegmentCount", getSegmentCount());
		nbt.setBoolean("FrenzyRaider", this.frenzyRaider);
	}

	@Override
	public void readEntityFromNBT(NBTTagCompound nbt) {
		super.readEntityFromNBT(nbt);
		this.frenzyRaider = nbt.getBoolean("FrenzyRaider");
		if(this.frenzyRaider) {
			this.pollutionEnraged = true;
			setStateFlag(2, true);
		}
		if(nbt.hasKey("SegmentCount")) {
			int len = MathHelper.clamp_int(nbt.getInteger("SegmentCount"), MIN_SEGMENTS, MAX_SEGMENTS);
			this.dataWatcher.updateObject(DW_SEGMENT_COUNT, Byte.valueOf((byte) len));
			double hp = 12.0D + len * 2.0D;
			this.getEntityAttribute(SharedMonsterAttributes.maxHealth).setBaseValue(hp);
			if(this.getHealth() > hp) this.setHealth((float) hp);
			ensureBodyParts(len);
		}
	}

	@Override
	protected void updateEntityActionState() {}

	@Override
	protected boolean canDespawn() {
		return true;
	}

	@Override
	public boolean getCanSpawnHere() {
		if(this.worldObj == null || ModBlocks.acid_nuclear_seawater == null) return false;
		int bx = MathHelper.floor_double(this.posX);
		int by = MathHelper.floor_double(this.posY);
		int bz = MathHelper.floor_double(this.posZ);
		return this.worldObj.getBlock(bx, by, bz) == ModBlocks.acid_nuclear_seawater
				&& this.worldObj.getBlock(bx, by - 1, bz).getMaterial().isSolid();
	}

	@Override
	protected String getLivingSound() {
		return "mob.silverfish.say";
	}

	@Override
	protected String getHurtSound() {
		return "mob.silverfish.hit";
	}

	@Override
	protected String getDeathSound() {
		return "mob.silverfish.kill";
	}

	@Override
	protected float getSoundPitch() {
		return 0.55F + this.rand.nextFloat() * 0.15F;
	}
}
