package com.makentmgreatagain.europa;

import java.util.List;

import com.makentmgreatagain.init.ModBlocks;

import cpw.mods.fml.common.registry.IEntityAdditionalSpawnData;
import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import io.netty.buffer.ByteBuf;
import net.minecraft.block.Block;
import net.minecraft.block.BlockLiquid;
import net.minecraft.block.material.Material;
import net.minecraft.enchantment.EnchantmentHelper;
import net.minecraft.entity.Entity;
import net.minecraft.entity.item.EntityItem;
import net.minecraft.entity.item.EntityXPOrb;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.projectile.EntityFishHook;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.stats.StatList;
import net.minecraft.util.AxisAlignedBB;
import net.minecraft.util.DamageSource;
import net.minecraft.util.MathHelper;
import net.minecraft.util.MovingObjectPosition;
import net.minecraft.util.Vec3;
import net.minecraft.world.World;
import net.minecraft.world.WorldServer;
import net.minecraftforge.common.FishingHooks;
import net.minecraftforge.fluids.BlockFluidBase;

/**
 * 耐酸钓竿专用浮标实体：
 * <ul>
 *   <li>继承 {@link EntityFishHook} 并实现 {@link IEntityAdditionalSpawnData} + DataWatcher 同步垂钓者 ID，
 *       天然挂接 {@code EntityPlayer.fishEntity}，专用服多人联机下即使晚进视野也能准确渲染钓线与抛竿图标；</li>
 *   <li>按方块实际液面高度（兼容 Forge {@link BlockFluidBase} 与原版 {@link BlockLiquid}）精确吃水漂浮，
 *       彻底避免在「酸腐核海水」上悬空，且咬钩瞬间服务端同步下拽 + 广播标志位；</li>
 *   <li>在普通水体中完全走原版钓鱼节奏与 {@link FishingHooks} 战利品表；
 *       在「酸腐核海水」中执行连片海体校验（&ge;24 格，不足则静默不咬钩）、快捷栏 0~8 定向鱼饵加成、
 *       酸雨/暴风协同加速、暴风 ~8% 活鱼拽出及重打捞风味战利品表。</li>
 * </ul>
 */
public class EntityAcidFishHook extends EntityFishHook implements IEntityAdditionalSpawnData {

	/** DataWatcher 20: bit0=在水中, bit1=位于酸腐核海水, bit2=正在咬钩, bit3=已检测到快捷栏鱼饵 */
	private static final int DW_STATE_FLAGS = 20;
	/** DataWatcher 21: 垂钓者实体 ID（多人服延迟进视野也能自动解析垂钓者并画出钓线） */
	private static final int DW_ANGLER_ID = 21;

	private static final int FLAG_IN_WATER = 1;
	private static final int FLAG_IN_ACID_SEA = 2;
	private static final int FLAG_CATCHING = 4;
	private static final int FLAG_HAS_BAIT = 8;

	private int xTileHook = -1;
	private int yTileHook = -1;
	private int zTileHook = -1;
	private Block inTileHook;
	private boolean inGroundHook;
	private int ticksInGroundHook;
	private int ticksInAirHook;
	private int ticksCatchableHook;
	private int ticksCaughtDelayHook;
	private int ticksCatchableDelayHook;
	private float fishApproachAngleHook;

	/** 服务端缓存：当前是否处于水中/酸腐核海水，以及最近一次连片海体校验结果。 */
	private boolean wasInLiquidServer;
	private boolean inAcidSeaHook;
	private boolean connectedAcidSeaCached;
	private int lastSeaCheckX = Integer.MIN_VALUE;
	private int lastSeaCheckY = Integer.MIN_VALUE;
	private int lastSeaCheckZ = Integer.MIN_VALUE;
	private int seaCheckCooldown;

	/** 客户端插值状态（服务端单一权威位置，绝不回灌过期抛投速度导致浮标弹飞出水面）。 */
	private int posRotIncrementsHook;
	private double targetXHook;
	private double targetYHook;
	private double targetZHook;
	private double targetYawHook;
	private double targetPitchHook;
	/** 客户端咬钩下沉视觉平滑因子（0.0 = 正常漂浮，1.0 = 咬钩急沉入水）。 */
	public float clientDipProgress;
	public float prevClientDipProgress;

	public EntityAcidFishHook(World world) {
		super(world);
	}

	public EntityAcidFishHook(World world, EntityPlayer angler) {
		super(world, angler);
		if(angler != null && !world.isRemote) {
			this.dataWatcher.updateObject(DW_ANGLER_ID, Integer.valueOf(angler.getEntityId()));
		}
	}

	@Override
	protected void entityInit() {
		super.entityInit();
		this.dataWatcher.addObject(DW_STATE_FLAGS, Byte.valueOf((byte) 0));
		this.dataWatcher.addObject(DW_ANGLER_ID, Integer.valueOf(-1));
	}

	private void setStateFlags(boolean inWater, boolean inAcid, boolean catching, boolean hasBait) {
		byte next = 0;
		if(inWater) next |= FLAG_IN_WATER;
		if(inAcid) next |= FLAG_IN_ACID_SEA;
		if(catching) next |= FLAG_CATCHING;
		if(hasBait) next |= FLAG_HAS_BAIT;
		if(this.dataWatcher.getWatchableObjectByte(DW_STATE_FLAGS) != next) {
			this.dataWatcher.updateObject(DW_STATE_FLAGS, Byte.valueOf(next));
		}
	}

	public boolean isInWaterClient() {
		return (this.dataWatcher.getWatchableObjectByte(DW_STATE_FLAGS) & FLAG_IN_WATER) != 0;
	}

	public boolean isInAcidSeaClient() {
		return (this.dataWatcher.getWatchableObjectByte(DW_STATE_FLAGS) & FLAG_IN_ACID_SEA) != 0;
	}

	public boolean isCatchingClient() {
		return (this.dataWatcher.getWatchableObjectByte(DW_STATE_FLAGS) & FLAG_CATCHING) != 0;
	}

	public boolean hasBaitClient() {
		return (this.dataWatcher.getWatchableObjectByte(DW_STATE_FLAGS) & FLAG_HAS_BAIT) != 0;
	}

	/** 客户端安全解析垂钓者实体（覆盖多人服进视野时序晚于 EntitySpawnMessage 的情况）。 */
	public EntityPlayer resolveAnglerClient() {
		if(this.field_146042_b != null && !this.field_146042_b.isDead) {
			return this.field_146042_b;
		}
		if(this.worldObj == null) return null;
		int anglerId = this.dataWatcher.getWatchableObjectInt(DW_ANGLER_ID);
		if(anglerId >= 0) {
			Entity e = this.worldObj.getEntityByID(anglerId);
			if(e instanceof EntityPlayer && !e.isDead) {
				this.field_146042_b = (EntityPlayer) e;
				if(this.field_146042_b.fishEntity == null || this.field_146042_b.fishEntity.isDead) {
					this.field_146042_b.fishEntity = this;
				}
				return this.field_146042_b;
			}
		}
		return null;
	}

	@Override
	public void writeSpawnData(ByteBuf buffer) {
		int anglerId = (this.field_146042_b != null) ? this.field_146042_b.getEntityId() : -1;
		buffer.writeInt(anglerId);
		buffer.writeFloat((float) this.motionX);
		buffer.writeFloat((float) this.motionY);
		buffer.writeFloat((float) this.motionZ);
	}

	@Override
	public void readSpawnData(ByteBuf additionalData) {
		int anglerId = additionalData.readInt();
		float mx = additionalData.readFloat();
		float my = additionalData.readFloat();
		float mz = additionalData.readFloat();
		if(anglerId >= 0) {
			this.dataWatcher.updateObject(DW_ANGLER_ID, Integer.valueOf(anglerId));
			if(this.worldObj != null) {
				Entity e = this.worldObj.getEntityByID(anglerId);
				if(e instanceof EntityPlayer) {
					this.field_146042_b = (EntityPlayer) e;
					this.field_146042_b.fishEntity = this;
				}
			}
		}
		this.motionX = mx;
		this.motionY = my;
		this.motionZ = mz;
	}

	@Override
	@SideOnly(Side.CLIENT)
	public void setPositionAndRotation2(double x, double y, double z, float yaw, float pitch, int steps) {
		this.targetXHook = x;
		this.targetYHook = y;
		this.targetZHook = z;
		this.targetYawHook = yaw;
		this.targetPitchHook = pitch;
		this.posRotIncrementsHook = Math.max(1, steps);
	}

	@Override
	@SideOnly(Side.CLIENT)
	public void setVelocity(double vx, double vy, double vz) {
		this.motionX = vx;
		this.motionY = vy;
		this.motionZ = vz;
	}

	/**
	 * 精确采样当前所在格（含上下 1 格）的真实渲染液面 Y 坐标；不在水中时返回 {@link Double#NaN}。
	 * <ul>
	 *   <li>Forge {@link BlockFluidBase}（含「酸腐核海水」）：源方块液面高度为 {@code y + quantaPct * 0.875}；</li>
	 *   <li>原版 {@link BlockLiquid}：源方块液面高度为 {@code y + 1 - BlockLiquid.getLiquidHeightPercent(meta)}（即 {@code y + 8/9}）。</li>
	 * </ul>
	 */
	private double sampleExactLiquidSurfaceY() {
		if(this.worldObj == null) return Double.NaN;
		int bx = MathHelper.floor_double(this.posX);
		int by = MathHelper.floor_double(this.posY);
		int bz = MathHelper.floor_double(this.posZ);

		for(int checkY = by + 1; checkY >= by - 2; checkY--) {
			if(checkY < 1 || checkY > 254) continue;
			if(!this.worldObj.blockExists(bx, checkY, bz)) continue;
			Block b = this.worldObj.getBlock(bx, checkY, bz);
			if(b == null || b.getMaterial() != Material.water) continue;

			// 若上方紧邻一格仍是水体，说明当前仍处水下，返回该水体格顶面继续上浮
			Block above = (checkY < 254) ? this.worldObj.getBlock(bx, checkY + 1, bz) : null;
			if(above != null && above.getMaterial() == Material.water) {
				return (double) (checkY + 1);
			}

			if(b instanceof BlockFluidBase) {
				float pct = ((BlockFluidBase) b).getQuantaPercentage(this.worldObj, bx, checkY, bz);
				if(pct <= 0.0F) pct = 0.125F;
				return (double) checkY + (double) pct * 0.875D;
			}
			int meta = this.worldObj.getBlockMetadata(bx, checkY, bz);
			float drop = BlockLiquid.getLiquidHeightPercent(meta);
			return (double) (checkY + 1) - (double) drop;
		}
		return Double.NaN;
	}

	private boolean detectAcidSeawaterAtHook() {
		Block acid = ModBlocks.acid_nuclear_seawater;
		if(acid == null || this.worldObj == null) return false;
		int bx = MathHelper.floor_double(this.posX);
		int by = MathHelper.floor_double(this.posY);
		int bz = MathHelper.floor_double(this.posZ);
		if(this.worldObj.getBlock(bx, by, bz) == acid) return true;
		int byLow = MathHelper.floor_double(this.posY - 0.25D);
		if(byLow != by && this.worldObj.getBlock(bx, byLow, bz) == acid) return true;
		return false;
	}

	private boolean checkConnectedAcidSeaCached(int bx, int by, int bz) {
		boolean moved = (Math.abs(bx - this.lastSeaCheckX) > 2
				|| Math.abs(by - this.lastSeaCheckY) > 1
				|| Math.abs(bz - this.lastSeaCheckZ) > 2);
		if(moved || this.seaCheckCooldown <= 0) {
			this.connectedAcidSeaCached = AcidSeaFishingLoot.hasConnectedAcidSea(
					this.worldObj, bx, by, bz, AcidSeaFishingLoot.MIN_CONNECTED_ACID_SEA);
			this.lastSeaCheckX = bx;
			this.lastSeaCheckY = by;
			this.lastSeaCheckZ = bz;
			this.seaCheckCooldown = 40;
		} else {
			this.seaCheckCooldown--;
		}
		return this.connectedAcidSeaCached;
	}

	@Override
	@SuppressWarnings("rawtypes")
	public void onUpdate() {
		// 绕过 EntityFishHook.onUpdate() 中对 Items.fishing_rod 的硬编码自毁，直接执行基类 Entity.onEntityUpdate()
		this.onEntityUpdate();

		if(this.worldObj.isRemote) {
			resolveAnglerClient();
			this.prevClientDipProgress = this.clientDipProgress;
			float targetDip = isCatchingClient() ? 1.0F : 0.0F;
			float rate = isCatchingClient() ? 0.55F : 0.22F;
			this.clientDipProgress += (targetDip - this.clientDipProgress) * rate;

			// 客户端落水后彻底锁定在本地真实液面吃水线，杜绝同步量化死区或残留抛投速度导致浮标悬空
			if(isInWaterClient()) {
				double nx = this.posX;
				double ny = this.posY;
				double nz = this.posZ;
				if(this.posRotIncrementsHook > 0) {
					nx = this.posX + (this.targetXHook - this.posX) / (double) this.posRotIncrementsHook;
					ny = this.posY + (this.targetYHook - this.posY) / (double) this.posRotIncrementsHook;
					nz = this.posZ + (this.targetZHook - this.posZ) / (double) this.posRotIncrementsHook;
					double dYaw = MathHelper.wrapAngleTo180_double(this.targetYawHook - (double) this.rotationYaw);
					this.rotationYaw = (float) ((double) this.rotationYaw + dYaw / (double) this.posRotIncrementsHook);
					this.rotationPitch = (float) ((double) this.rotationPitch + (this.targetPitchHook - (double) this.rotationPitch) / (double) this.posRotIncrementsHook);
					--this.posRotIncrementsHook;
				}
				double localSurf = sampleExactLiquidSurfaceY();
				if(!Double.isNaN(localSurf)) {
					double waterLineY = localSurf - 0.06D;
					if(ny > waterLineY + 0.02D) {
						ny = waterLineY;
					} else {
						ny += (waterLineY - ny) * 0.45D;
					}
				}
				this.motionX = 0.0D;
				this.motionY = 0.0D;
				this.motionZ = 0.0D;
				this.setPosition(nx, ny, nz);
				this.setRotation(this.rotationYaw, this.rotationPitch);
				if(isInAcidSeaClient() && this.rand.nextInt(40) == 0) {
					double py = !Double.isNaN(localSurf) ? (localSurf + 0.02D) : (this.posY + 0.04D);
					this.worldObj.spawnParticle("reddust",
							this.posX + (this.rand.nextDouble() - 0.5D) * 0.24D,
							py,
							this.posZ + (this.rand.nextDouble() - 0.5D) * 0.24D,
							0.56D, 0.78D, 0.28D);
				}
				return;
			}

			// 空中飞行或挂地阶段：优先平滑插值服务端坐标，插值间隙仅做轻量视觉飞行（绝不私自置 inGroundHook）
			if(this.posRotIncrementsHook > 0) {
				double nx = this.posX + (this.targetXHook - this.posX) / (double) this.posRotIncrementsHook;
				double ny = this.posY + (this.targetYHook - this.posY) / (double) this.posRotIncrementsHook;
				double nz = this.posZ + (this.targetZHook - this.posZ) / (double) this.posRotIncrementsHook;
				double dYaw = MathHelper.wrapAngleTo180_double(this.targetYawHook - (double) this.rotationYaw);
				this.rotationYaw = (float) ((double) this.rotationYaw + dYaw / (double) this.posRotIncrementsHook);
				this.rotationPitch = (float) ((double) this.rotationPitch + (this.targetPitchHook - (double) this.rotationPitch) / (double) this.posRotIncrementsHook);
				--this.posRotIncrementsHook;
				this.setPosition(nx, ny, nz);
				this.setRotation(this.rotationYaw, this.rotationPitch);
				return;
			}

			this.moveEntity(this.motionX, this.motionY, this.motionZ);
			double localSurf = sampleExactLiquidSurfaceY();
			if(!Double.isNaN(localSurf) && this.posY <= localSurf + 0.04D) {
				this.posY = localSurf - 0.06D;
				this.motionX *= 0.6D;
				this.motionY = 0.0D;
				this.motionZ *= 0.6D;
				this.setPosition(this.posX, this.posY, this.posZ);
			} else {
				float drag = (this.onGround || this.isCollidedHorizontally) ? 0.5F : 0.92F;
				this.motionY -= 0.04D;
				this.motionX *= (double) drag;
				this.motionY *= (double) drag;
				this.motionZ *= (double) drag;
				this.setPosition(this.posX, this.posY, this.posZ);
			}
			return;
		}

		if(!this.worldObj.isRemote) {
			if(this.field_146042_b == null || this.field_146042_b.isDead || !this.field_146042_b.isEntityAlive()) {
				this.setDead();
				return;
			}
			ItemStack held = this.field_146042_b.getCurrentEquippedItem();
			if(held == null || !(held.getItem() instanceof ItemAcidFishingRod)
					|| this.getDistanceSqToEntity(this.field_146042_b) > 1024.0D) {
				this.setDead();
				return;
			}
			if(this.field_146043_c != null) {
				if(!this.field_146043_c.isDead) {
					this.posX = this.field_146043_c.posX;
					this.posY = this.field_146043_c.boundingBox.minY + (double) this.field_146043_c.height * 0.8D;
					this.posZ = this.field_146043_c.posZ;
					return;
				}
				this.field_146043_c = null;
			}
		}

		if(this.field_146044_a > 0) {
			--this.field_146044_a;
		}

		if(this.inGroundHook) {
			if(this.worldObj.getBlock(this.xTileHook, this.yTileHook, this.zTileHook) == this.inTileHook) {
				++this.ticksInGroundHook;
				if(this.ticksInGroundHook == 1200) {
					this.setDead();
				}
				return;
			}
			this.inGroundHook = false;
			this.motionX *= (double) (this.rand.nextFloat() * 0.2F);
			this.motionY *= (double) (this.rand.nextFloat() * 0.2F);
			this.motionZ *= (double) (this.rand.nextFloat() * 0.2F);
			this.ticksInGroundHook = 0;
			this.ticksInAirHook = 0;
		} else {
			++this.ticksInAirHook;
		}

		Vec3 vecStart = Vec3.createVectorHelper(this.posX, this.posY, this.posZ);
		Vec3 vecEnd = Vec3.createVectorHelper(this.posX + this.motionX, this.posY + this.motionY, this.posZ + this.motionZ);
		MovingObjectPosition mop = this.worldObj.rayTraceBlocks(vecStart, vecEnd);
		vecStart = Vec3.createVectorHelper(this.posX, this.posY, this.posZ);
		vecEnd = Vec3.createVectorHelper(this.posX + this.motionX, this.posY + this.motionY, this.posZ + this.motionZ);
		if(mop != null) {
			vecEnd = Vec3.createVectorHelper(mop.hitVec.xCoord, mop.hitVec.yCoord, mop.hitVec.zCoord);
		}

		Entity hitEntity = null;
		List entities = this.worldObj.getEntitiesWithinAABBExcludingEntity(this,
				this.boundingBox.addCoord(this.motionX, this.motionY, this.motionZ).expand(1.0D, 1.0D, 1.0D));
		double minDist = 0.0D;
		Entity anglerMount = (this.field_146042_b != null) ? this.field_146042_b.ridingEntity : null;
		for(int i = 0; i < entities.size(); i++) {
			Entity candidate = (Entity) entities.get(i);
			// 乘坐在耐酸气垫船等载具上抛竿时，起手 10 tick 内豁免自身坐骑碰撞，防止刚出手就勾住脚下气垫船
			if(candidate == anglerMount && this.ticksInAirHook < 10) continue;
			if(candidate.canBeCollidedWith() && (candidate != this.field_146042_b || this.ticksInAirHook >= 5)) {
				float pad = 0.3F;
				AxisAlignedBB bb = candidate.boundingBox.expand((double) pad, (double) pad, (double) pad);
				MovingObjectPosition intercept = bb.calculateIntercept(vecStart, vecEnd);
				if(intercept != null) {
					double d = vecStart.distanceTo(intercept.hitVec);
					if(d < minDist || minDist == 0.0D) {
						hitEntity = candidate;
						minDist = d;
					}
				}
			}
		}

		if(hitEntity != null) {
			mop = new MovingObjectPosition(hitEntity);
		}

		if(mop != null) {
			if(mop.entityHit != null) {
				if(mop.entityHit.attackEntityFrom(DamageSource.causeThrownDamage(this, this.field_146042_b), 0.0F)) {
					this.field_146043_c = mop.entityHit;
				}
			} else {
				this.xTileHook = mop.blockX;
				this.yTileHook = mop.blockY;
				this.zTileHook = mop.blockZ;
				this.inTileHook = this.worldObj.getBlock(this.xTileHook, this.yTileHook, this.zTileHook);
				this.inGroundHook = true;
			}
		}

		if(!this.inGroundHook) {
			this.moveEntity(this.motionX, this.motionY, this.motionZ);
			float horiz = MathHelper.sqrt_double(this.motionX * this.motionX + this.motionZ * this.motionZ);
			this.rotationYaw = (float) (Math.atan2(this.motionX, this.motionZ) * 180.0D / Math.PI);
			this.rotationPitch = (float) (Math.atan2(this.motionY, (double) horiz) * 180.0D / Math.PI);

			while(this.rotationPitch - this.prevRotationPitch < -180.0F) this.prevRotationPitch -= 360.0F;
			while(this.rotationPitch - this.prevRotationPitch >= 180.0F) this.prevRotationPitch += 360.0F;
			while(this.rotationYaw - this.prevRotationYaw < -180.0F) this.prevRotationYaw -= 360.0F;
			while(this.rotationYaw - this.prevRotationYaw >= 180.0F) this.prevRotationYaw += 360.0F;

			this.rotationPitch = this.prevRotationPitch + (this.rotationPitch - this.prevRotationPitch) * 0.2F;
			this.rotationYaw = this.prevRotationYaw + (this.rotationYaw - this.prevRotationYaw) * 0.2F;

			double liquidSurfaceY = sampleExactLiquidSurfaceY();
			boolean inLiquid = !Double.isNaN(liquidSurfaceY) && (this.posY <= liquidSurfaceY + 0.08D);

			boolean nowInAcid = inLiquid && detectAcidSeawaterAtHook();
			if(nowInAcid != this.inAcidSeaHook) {
				// 切换水体类型时重置计时状态，避免原版水与酸海串台
				this.inAcidSeaHook = nowInAcid;
				this.ticksCatchableHook = 0;
				this.ticksCaughtDelayHook = 0;
				this.ticksCatchableDelayHook = 0;
				this.seaCheckCooldown = 0;
			}

			int baitType = nowInAcid ? AcidSeaFishingLoot.scanHotbarBait(this.field_146042_b) : AcidSeaFishingLoot.BAIT_NONE;

			if(inLiquid) {
				tickFishingServer((WorldServer) this.worldObj, nowInAcid, baitType, liquidSurfaceY);
			}
			setStateFlags(inLiquid, nowInAcid, this.ticksCatchableHook > 0, baitType != AcidSeaFishingLoot.BAIT_NONE);

			if(inLiquid) {
				// 精确贴合真实渲染液面：配重底壳完全浸入液面下，冷光浮囊半浸水线；严禁反弹跃出液面
				boolean biting = (this.ticksCatchableHook > 0);
				double targetY = biting ? (liquidSurfaceY - 0.24D) : (liquidSurfaceY - 0.06D);
				double diff = targetY - this.posY;
				this.motionY += MathHelper.clamp_double(diff * 0.28D, -0.09D, 0.09D);
				this.motionY *= 0.70D;
				this.motionX *= 0.76D;
				this.motionZ *= 0.76D;
				if(!biting && this.posY > liquidSurfaceY - 0.04D) {
					this.posY = liquidSurfaceY - 0.06D;
					if(this.motionY > 0.0D) this.motionY = 0.0D;
				}
				if(Math.abs(this.motionX) < 0.003D) this.motionX = 0.0D;
				if(Math.abs(this.motionY) < 0.003D) this.motionY = 0.0D;
				if(Math.abs(this.motionZ) < 0.003D) this.motionZ = 0.0D;
				if(!this.wasInLiquidServer) {
					// 入水首刻立刻下发速度/静止同步，消除空中残留惯性
					this.velocityChanged = true;
				}
			} else {
				float drag = (this.onGround || this.isCollidedHorizontally) ? 0.5F : 0.92F;
				this.motionY -= 0.04D;
				this.motionX *= (double) drag;
				this.motionY *= (double) drag;
				this.motionZ *= (double) drag;
			}
			this.wasInLiquidServer = inLiquid;
			this.setPosition(this.posX, this.posY, this.posZ);
		}
	}

	private void tickFishingServer(WorldServer worldServer, boolean inAcidSea, int baitType, double surfaceY) {
		int bx = MathHelper.floor_double(this.posX);
		int by = MathHelper.floor_double(surfaceY - 0.20D);
		int bz = MathHelper.floor_double(this.posZ);

		if(inAcidSea) {
			// 连片酸腐核海水不足 24 格时，静默浮在水面永不咬钩（不发聊天刷屏）
			if(!checkConnectedAcidSeaCached(bx, by, bz)) {
				this.ticksCatchableHook = 0;
				this.ticksCaughtDelayHook = 0;
				this.ticksCatchableDelayHook = 0;
				return;
			}
		}

		int speed = 1;
		if(this.rand.nextFloat() < 0.25F && this.worldObj.canLightningStrikeAt(bx, by + 1, bz)) {
			speed++;
		}
		if(inAcidSea) {
			if(EuropaStormManager.isStormActive(this.worldObj) && this.rand.nextFloat() < 0.35F) {
				speed++;
			}
			if(baitType != AcidSeaFishingLoot.BAIT_NONE && this.rand.nextFloat() < 0.35F) {
				speed++;
			}
		}
		if(this.rand.nextFloat() < 0.5F && !this.worldObj.canBlockSeeTheSky(bx, by + 1, bz)) {
			speed--;
		}
		if(speed < 0) speed = 0;

		String acidSplashParticle = (inAcidSea && ModBlocks.acid_nuclear_seawater != null)
				? ("blockdust_" + Block.getIdFromBlock(ModBlocks.acid_nuclear_seawater) + "_0")
				: null;

		if(this.ticksCatchableHook > 0) {
			--this.ticksCatchableHook;
			if(this.ticksCatchableHook <= 0) {
				this.ticksCaughtDelayHook = 0;
				this.ticksCatchableDelayHook = 0;
			} else if((this.ticksCatchableHook & 3) == 0) {
				// 咬钩期间持续溅起水花/酸海液滴，提示玩家起钩窗口仍在
				if(inAcidSea) {
					if(acidSplashParticle != null) {
						worldServer.func_147487_a(acidSplashParticle, this.posX, surfaceY + 0.04D, this.posZ, 4, 0.14D, 0.04D, 0.14D, 0.09D);
					}
					worldServer.func_147487_a("reddust",
							this.posX + (this.rand.nextDouble() - 0.5D) * 0.28D,
							surfaceY + 0.05D,
							this.posZ + (this.rand.nextDouble() - 0.5D) * 0.28D,
							0, 0.68D, 0.88D, 0.34D, 1.0D);
				} else {
					worldServer.func_147487_a("splash", this.posX, surfaceY + 0.03D, this.posZ, 4, 0.16D, 0.04D, 0.16D, 0.08D);
				}
			}
		} else if(this.ticksCatchableDelayHook > 0) {
			this.ticksCatchableDelayHook -= speed;
			if(this.ticksCatchableDelayHook <= 0) {
				// 咬钩瞬间强制向下猛拽 + 立刻触发网络速度/状态同步，保证多人服立即可见下沉
				this.motionY = -0.34D;
				this.velocityChanged = true;
				this.playSound("random.splash", 0.45F, 1.0F + (this.rand.nextFloat() - this.rand.nextFloat()) * 0.4F);
				if(inAcidSea) {
					this.playSound("random.fizz", 0.35F, 1.25F + this.rand.nextFloat() * 0.3F);
					if(acidSplashParticle != null) {
						worldServer.func_147487_a(acidSplashParticle, this.posX, surfaceY + 0.05D, this.posZ, 16, 0.22D, 0.06D, 0.22D, 0.14D);
					}
					for(int p = 0; p < 5; p++) {
						worldServer.func_147487_a("reddust",
								this.posX + (this.rand.nextDouble() - 0.5D) * 0.40D,
								surfaceY + 0.06D + this.rand.nextDouble() * 0.08D,
								this.posZ + (this.rand.nextDouble() - 0.5D) * 0.40D,
								0, 0.66D, 0.88D, 0.32D, 1.0D);
					}
					worldServer.func_147487_a("smoke", this.posX, surfaceY + 0.05D, this.posZ, 3, 0.15D, 0.04D, 0.15D, 0.015D);
				} else {
					worldServer.func_147487_a("splash", this.posX, surfaceY + 0.03D, this.posZ, 12, 0.22D, 0.05D, 0.22D, 0.12D);
					worldServer.func_147487_a("wake", this.posX, surfaceY + 0.02D, this.posZ, 8, 0.25D, 0.0D, 0.25D, 0.18D);
					// bubble 粒子必须在液体方块内部生成，否则原版 EntityBubbleFX 首刻即自毁
					worldServer.func_147487_a("bubble", this.posX, surfaceY - 0.20D, this.posZ, 6, 0.18D, 0.05D, 0.18D, 0.10D);
				}
				this.ticksCatchableHook = MathHelper.getRandomIntegerInRange(this.rand, inAcidSea ? 18 : 12, inAcidSea ? 38 : 30);
			} else {
				// 鱼影向浮标游近：酸海使用酸绿泡沫轨迹 + 核海水液滴，普通水域沿用原版蓝色 wake/splash
				this.fishApproachAngleHook = (float) ((double) this.fishApproachAngleHook + this.rand.nextGaussian() * 4.0D);
				float rad = this.fishApproachAngleHook * 0.017453292F;
				float sin = MathHelper.sin(rad);
				float cos = MathHelper.cos(rad);
				double px = this.posX + (double) (sin * (float) this.ticksCatchableDelayHook * 0.1F);
				double pz = this.posZ + (double) (cos * (float) this.ticksCatchableDelayHook * 0.1F);

				if(inAcidSea) {
					if(acidSplashParticle != null && this.rand.nextFloat() < 0.45F) {
						worldServer.func_147487_a(acidSplashParticle, px, surfaceY + 0.03D, pz, 2, 0.06D, 0.02D, 0.06D, 0.05D);
					}
					worldServer.func_147487_a("reddust", px, surfaceY + 0.03D, pz, 0, 0.58D, 0.80D, 0.28D, 1.0D);
					if(this.rand.nextFloat() < 0.35F) {
						worldServer.func_147487_a("reddust",
								px + (double) (cos * 0.10F), surfaceY + 0.03D, pz - (double) (sin * 0.10F),
								0, 0.72D, 0.88D, 0.36D, 1.0D);
					}
				} else {
					if(this.rand.nextFloat() < 0.25F) {
						worldServer.func_147487_a("splash", px, surfaceY + 0.03D, pz, 2, 0.08D, 0.02D, 0.08D, 0.04D);
					}
					float vx = sin * 0.04F;
					float vz = cos * 0.04F;
					worldServer.func_147487_a("wake", px, surfaceY + 0.02D, pz, 0, (double) vz, 0.01D, (double) (-vx), 1.0D);
					worldServer.func_147487_a("wake", px, surfaceY + 0.02D, pz, 0, (double) (-vz), 0.01D, (double) vx, 1.0D);
				}
			}
		} else if(this.ticksCaughtDelayHook > 0) {
			this.ticksCaughtDelayHook -= speed;
			float splashChance = 0.15F;
			if(this.ticksCaughtDelayHook < 20) {
				splashChance += (float) (20 - this.ticksCaughtDelayHook) * 0.05F;
			} else if(this.ticksCaughtDelayHook < 40) {
				splashChance += (float) (40 - this.ticksCaughtDelayHook) * 0.02F;
			} else if(this.ticksCaughtDelayHook < 60) {
				splashChance += (float) (60 - this.ticksCaughtDelayHook) * 0.01F;
			}

			if(this.rand.nextFloat() < splashChance) {
				float ang = MathHelper.randomFloatClamp(this.rand, 0.0F, 360.0F) * 0.017453292F;
				float dist = MathHelper.randomFloatClamp(this.rand, 25.0F, 60.0F);
				double px = this.posX + (double) (MathHelper.sin(ang) * dist * 0.1F);
				double pz = this.posZ + (double) (MathHelper.cos(ang) * dist * 0.1F);
				if(inAcidSea) {
					if(acidSplashParticle != null) {
						worldServer.func_147487_a(acidSplashParticle, px, surfaceY + 0.03D, pz, 2 + this.rand.nextInt(2), 0.08D, 0.02D, 0.08D, 0.05D);
					}
					if(this.rand.nextFloat() < 0.45F) {
						worldServer.func_147487_a("reddust", px, surfaceY + 0.04D, pz, 0, 0.60D, 0.80D, 0.30D, 1.0D);
					}
				} else {
					worldServer.func_147487_a("splash", px, surfaceY + 0.02D, pz, 2 + this.rand.nextInt(2), 0.1D, 0.0D, 0.1D, 0.0D);
				}
			}

			if(this.ticksCaughtDelayHook <= 0) {
				this.fishApproachAngleHook = MathHelper.randomFloatClamp(this.rand, 0.0F, 360.0F);
				this.ticksCatchableDelayHook = MathHelper.getRandomIntegerInRange(this.rand, 20, 80);
			}
		} else {
			int maxWait = inAcidSea ? 800 : 900;
			int wait = MathHelper.getRandomIntegerInRange(this.rand, 100, maxWait);
			int lure = EnchantmentHelper.func_151387_h(this.field_146042_b);
			wait -= lure * 20 * 5;
			if(inAcidSea && baitType != AcidSeaFishingLoot.BAIT_NONE) {
				wait = (int) (wait * 0.85F);
			}
			if(wait < 40) wait = 40;
			this.ticksCaughtDelayHook = wait;
		}

		if(this.ticksCatchableHook > 0) {
			this.motionY -= (double) (this.rand.nextFloat() * this.rand.nextFloat() * this.rand.nextFloat()) * 0.15D;
		}
	}

	@Override
	public int func_146034_e() {
		if(this.worldObj.isRemote) {
			return 0;
		}

		int dmg = 0;

		if(this.field_146043_c != null) {
			double dx = this.field_146042_b.posX - this.posX;
			double dy = this.field_146042_b.posY - this.posY;
			double dz = this.field_146042_b.posZ - this.posZ;
			double dist = (double) MathHelper.sqrt_double(dx * dx + dy * dy + dz * dz);
			double s = 0.1D;
			this.field_146043_c.motionX += dx * s;
			this.field_146043_c.motionY += dy * s + (double) MathHelper.sqrt_double(dist) * 0.08D;
			this.field_146043_c.motionZ += dz * s;
			dmg = 3;
		} else if(this.ticksCatchableHook > 0 && this.field_146042_b != null) {
			if(this.inAcidSeaHook) {
				int bx = MathHelper.floor_double(this.posX);
				int by = MathHelper.floor_double(this.posY - 0.15D);
				int bz = MathHelper.floor_double(this.posZ);
				if(AcidSeaFishingLoot.hasConnectedAcidSea(this.worldObj, bx, by, bz, AcidSeaFishingLoot.MIN_CONNECTED_ACID_SEA)) {
					int usedBait = AcidSeaFishingLoot.consumeHotbarBait(this.field_146042_b);
					boolean storm = EuropaStormManager.isStormActive(this.worldObj);

					// 暴风彩蛋：~8% 概率直接把活鱼从酸海里拽向玩家，并解锁隐藏成就「姜太公钓鱼」
					if(storm && this.rand.nextFloat() < AcidSeaFishingLoot.STORM_LIVE_FISH_CHANCE
							&& AcidSeaFishingLoot.spawnLiveEuropaFish(this.worldObj, this.posX, this.posY, this.posZ,
									this.field_146042_b, usedBait)) {
						this.field_146042_b.worldObj.spawnEntityInWorld(new EntityXPOrb(
								this.field_146042_b.worldObj,
								this.field_146042_b.posX,
								this.field_146042_b.posY + 0.5D,
								this.field_146042_b.posZ + 0.5D,
								2 + this.rand.nextInt(5)));
						this.field_146042_b.addStat(StatList.fishCaughtStat, 1);
						dmg = 1;
					} else {
						int luck = EnchantmentHelper.func_151386_g(this.field_146042_b);
						ItemStack loot = AcidSeaFishingLoot.rollAcidSeaLoot(
								this.worldObj, bx, by, bz, this.field_146042_b, luck, storm, usedBait);
						launchCaughtItem(loot, 0.35D, 0.11D);
						this.field_146042_b.addStat(StatList.fishCaughtStat, 1);
						dmg = 1;
					}
				}
			} else {
				// 普通水体：完全沿用原版 / Forge 战利品池与统计
				float roll = this.worldObj.rand.nextFloat();
				int luck = EnchantmentHelper.func_151386_g(this.field_146042_b);
				int lure = EnchantmentHelper.func_151387_h(this.field_146042_b);
				ItemStack loot = FishingHooks.getRandomFishable(this.rand, roll, luck, lure);
				FishingHooks.FishableCategory cat = FishingHooks.getFishableCategory(roll, luck, lure);
				if(cat == FishingHooks.FishableCategory.JUNK) {
					this.field_146042_b.addStat(StatList.field_151183_A, 1);
				} else if(cat == FishingHooks.FishableCategory.TREASURE) {
					this.field_146042_b.addStat(StatList.field_151184_B, 1);
				} else {
					this.field_146042_b.addStat(StatList.fishCaughtStat, 1);
				}
				if(loot != null) {
					launchCaughtItem(loot, 0.0D, 0.08D);
				}
				dmg = 1;
			}
		}

		if(this.inGroundHook) {
			dmg = 2;
		}

		this.setDead();
		return dmg;
	}

	private void launchCaughtItem(ItemStack loot, double spawnYOffset, double arcLift) {
		if(loot == null || loot.getItem() == null || this.field_146042_b == null) return;
		EntityItem itemEntity = new EntityItem(this.worldObj, this.posX, this.posY + spawnYOffset, this.posZ, loot);
		double dx = this.field_146042_b.posX - this.posX;
		double dy = this.field_146042_b.posY - (this.posY + spawnYOffset);
		double dz = this.field_146042_b.posZ - this.posZ;
		double dist = (double) MathHelper.sqrt_double(dx * dx + dy * dy + dz * dz);
		double s = 0.1D;
		itemEntity.motionX = dx * s;
		itemEntity.motionY = dy * s + (double) MathHelper.sqrt_double(dist) * arcLift;
		itemEntity.motionZ = dz * s;
		this.worldObj.spawnEntityInWorld(itemEntity);
		this.field_146042_b.worldObj.spawnEntityInWorld(new EntityXPOrb(
				this.field_146042_b.worldObj,
				this.field_146042_b.posX,
				this.field_146042_b.posY + 0.5D,
				this.field_146042_b.posZ + 0.5D,
				this.rand.nextInt(6) + 1));
	}

	@Override
	public void writeEntityToNBT(NBTTagCompound tag) {
		tag.setShort("xTile", (short) this.xTileHook);
		tag.setShort("yTile", (short) this.yTileHook);
		tag.setShort("zTile", (short) this.zTileHook);
		tag.setByte("inTile", (byte) Block.getIdFromBlock(this.inTileHook));
		tag.setByte("shake", (byte) this.field_146044_a);
		tag.setByte("inGround", (byte) (this.inGroundHook ? 1 : 0));
	}

	@Override
	public void readEntityFromNBT(NBTTagCompound tag) {
		this.xTileHook = tag.getShort("xTile");
		this.yTileHook = tag.getShort("yTile");
		this.zTileHook = tag.getShort("zTile");
		this.inTileHook = Block.getBlockById(tag.getByte("inTile") & 255);
		this.field_146044_a = tag.getByte("shake") & 255;
		this.inGroundHook = tag.getByte("inGround") == 1;
	}

	@Override
	public void setDead() {
		// 仅当玩家当前鱼漂确为本实例时清空，避免重复覆盖新抛出的鱼漂
		if(this.field_146042_b != null && this.field_146042_b.fishEntity == this) {
			this.field_146042_b.fishEntity = null;
		}
		this.isDead = true;
	}
}
