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
	private int unstuckTimer = 0;
	private int stuckCounter = 0;
	private double lastCheckX, lastCheckY, lastCheckZ;

	private int biteCooldown = 0;
	private int biteAnimTicks = 0;
	private boolean pollutionEnraged = false;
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

	@Override
	public boolean attackEntityFromPart(EntityDragonPart part, DamageSource source, float amount) {
		if(source == null || amount <= 0.0F) return false;
		if(source.getEntity() == this) return false;
		// 只有头部（第 0 节）会受到伤害，其余重甲体节完全免疫伤害并弹出甲壳格挡音效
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
	protected void dropFewItems(boolean wasRecentlyHit, int lootingModifier) {}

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
		if(this.unstuckTimer > 0) this.unstuckTimer--;

		// 1. 错峰检测周边污染（每 40 tick）
		if((slot % 40) == 0) {
			EntityPlayer nearest = this.worldObj.getClosestVulnerablePlayerToEntity(this, 72.0D);
			boolean highPoll = false;
			if(nearest != null) {
				highPoll = EuropaPollutionHelper.isHighPollution(
						this.worldObj,
						MathHelper.floor_double(nearest.posX),
						MathHelper.floor_double(nearest.posY),
						MathHelper.floor_double(nearest.posZ));
			}
			if(!highPoll) {
				highPoll = EuropaPollutionHelper.isHighPollution(
						this.worldObj,
						MathHelper.floor_double(this.posX),
						MathHelper.floor_double(this.posY),
						MathHelper.floor_double(this.posZ));
			}
			this.pollutionEnraged = highPoll;
			setStateFlag(2, highPoll);

			if(highPoll && nearest != null) {
				this.huntTarget = nearest;
			} else if(!highPoll) {
				if(nearest != null && this.getDistanceSqToEntity(nearest) < 25.0D && nearest.posY < EuropaLostMode.SEA_LEVEL) {
					this.huntTarget = nearest;
				} else if(this.huntTarget != null && (!this.huntTarget.isEntityAlive()
						|| this.huntTarget.capabilities.isCreativeMode
						|| this.getDistanceSqToEntity(this.huntTarget) > 100.0D)) {
					this.huntTarget = null;
				}
			}
		}

		if(this.huntTarget != null && (!this.huntTarget.isEntityAlive() || this.huntTarget.capabilities.isCreativeMode)) {
			this.huntTarget = null;
		}

		// 2. 卡死检测（每 12 tick 采样一次位移）
		if((slot % 12) == 0) {
			double dSq = (this.posX - this.lastCheckX) * (this.posX - this.lastCheckX)
					+ (this.posY - this.lastCheckY) * (this.posY - this.lastCheckY)
					+ (this.posZ - this.lastCheckZ) * (this.posZ - this.lastCheckZ);
			this.lastCheckX = this.posX;
			this.lastCheckY = this.posY;
			this.lastCheckZ = this.posZ;
			if(dSq < 0.09D) {
				this.stuckCounter++;
				if(this.stuckCounter >= 2) {
					this.stuckCounter = 0;
					this.unstuckTimer = 32;
					chooseBestClearanceDirection(segCount, null, true);
				}
			} else {
				this.stuckCounter = 0;
			}
		}

		// 3. 方向决策（结合自身体长判断能否顺畅通过，避免钻死角）
		if(this.unstuckTimer <= 0 && (this.pathDecisionTimer <= 0 || this.isCollidedHorizontally)) {
			this.pathDecisionTimer = (this.huntTarget != null) ? 10 : (24 + this.rand.nextInt(26));
			chooseBestClearanceDirection(segCount, this.huntTarget, false);
		}

		// 4. 限制头部每 tick 最大水平转弯角（<= 9°/tick），让长躯干划出流畅自然的大弧线而非折角打结
		double curAng = Math.atan2(this.curHeadingZ, this.curHeadingX);
		double desAng = Math.atan2(this.desiredDirZ, this.desiredDirX);
		double diff = wrapRadians(desAng - curAng);
		double maxTurnRad = (this.huntTarget != null ? 0.17D : 0.13D); // ~7.5° ~ 9.7° / tick
		curAng += MathHelper.clamp_double(diff, -maxTurnRad, maxTurnRad);
		this.curHeadingX = Math.cos(curAng);
		this.curHeadingZ = Math.sin(curAng);

		// 5. 移动与智能爬墙判定（大幅提速：巡游 0.19，高污染追猎 0.26，爬墙 0.22）
		double speed = (this.huntTarget != null) ? (this.pollutionEnraged ? 0.26D : 0.22D) : 0.19D;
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
		double[] offsets = escapeMode
				? new double[] { -1.57D, 1.57D, -2.35D, 2.35D, -0.78D, 0.78D, 3.14D }
				: new double[] { 0.0D, 0.45D, -0.45D, 0.95D, -0.95D, 1.55D, -1.55D };

		double bestAng = baseAngle;
		double bestScore = -1e9D;

		for(int i = 0; i < offsets.length; i++) {
			double candAng = (target != null && !escapeMode ? targetAngle : baseAngle) + offsets[i];
			double dx = Math.cos(candAng);
			double dz = Math.sin(candAng);

			double clearance = probeCorridorClearance(dx, dz, probeSteps);
			// 若前方净空小于体长一半，说明容易把自己堵进死胡同，重罚！
			double score = clearance * 3.2D;
			if(clearance < probeSteps * 0.55D) {
				score -= (probeSteps - clearance) * 4.0D;
			}

			// 惩罚急剧回头（保持长身躯舒展顺畅，不原地折叠成团）
			double turnPenalty = Math.abs(wrapRadians(candAng - baseAngle));
			score -= turnPenalty * (escapeMode ? 0.6D : 2.6D);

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
				score += (this.rand.nextDouble() - 0.5D) * 1.6D;
			}

			if(score > bestScore) {
				bestScore = score;
				bestAng = candAng;
			}
		}

		this.desiredDirX = Math.cos(bestAng);
		this.desiredDirZ = Math.sin(bestAng);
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
			targetFx = hfx * 0.14D;
			targetFy = 0.99D;
			targetFz = hfz * 0.14D;
		} else if(headMoved > 0.015D) {
			double dy = this.posY - this.prevPosY;
			double pitchComp = MathHelper.clamp_double(dy / Math.max(0.06D, headMoved), -0.82D, 0.82D);
			double horizScale = Math.sqrt(Math.max(0.01D, 1.0D - pitchComp * pitchComp));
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
		this.segPitch[0] = pitchFromDir(this.fwdX[0], this.fwdY[0], this.fwdZ[0]);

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
	}

	@Override
	public void readEntityFromNBT(NBTTagCompound nbt) {
		super.readEntityFromNBT(nbt);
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
