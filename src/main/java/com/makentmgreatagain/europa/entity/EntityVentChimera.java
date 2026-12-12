package com.makentmgreatagain.europa.entity;

import com.makentmgreatagain.europa.EuropaLostMode;
import com.makentmgreatagain.europa.TileEntityHydrothermalVent;

import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.SharedMonsterAttributes;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.util.DamageSource;
import net.minecraft.world.World;

/**
 * 「熔壳热液鱼」(Vent-Scale Chimera)：
 * <ul>
 *   <li>生态位：海底火山玄武岩与热液喷口外围的重甲嗜热古鱼，无眼感热、头背覆暗金属硫化铁甲板、甲缝透橘红热光；</li>
 *   <li>行为：完全免疫岩浆/火焰与热液喷口射流；铁硫重甲使常规物理伤害减半并伴随金属碰撞音；
 *       平时领地意识低、慢速巡逻，被激怒后会低头高速顶撞目标造成高额击退。</li>
 * </ul>
 */
public class EntityVentChimera extends EntityEuropaFish {

	private EntityLivingBase angerTarget;
	private int angerTimer;
	private int ramCooldown;

	public EntityVentChimera(World world) {
		super(world);
		this.setSize(1.15F, 0.85F);
		this.isImmuneToFire = true;
		this.experienceValue = 6;
	}

	@Override
	protected void applyEntityAttributes() {
		super.applyEntityAttributes();
		this.getEntityAttribute(SharedMonsterAttributes.maxHealth).setBaseValue(40.0D);
		this.getEntityAttribute(SharedMonsterAttributes.movementSpeed).setBaseValue(0.20D);
		this.getEntityAttribute(SharedMonsterAttributes.knockbackResistance).setBaseValue(0.75D);
	}

	@Override
	protected double getCruiseSpeed() {
		return 0.08D;
	}

	@Override
	protected double getBurstSpeed() {
		return 0.22D;
	}

	@Override
	protected int getPreferredMinY() {
		return 22;
	}

	@Override
	protected int getPreferredMaxY() {
		return EuropaLostMode.SEA_LEVEL - 4;
	}

	@Override
	protected double getTurnResponsiveness() {
		return 0.12D;
	}

	@Override
	protected float getBaseTailFrequency() {
		return 0.18F;
	}

	/** 熔壳热液鱼原生栖息环境：酸腐核海水中靠近海底火山玄武岩/热液喷口/岩浆热源处（由近到远快速扫描，遇热源立即返回）。 */
	@Override
	public boolean isInNativeHabitat() {
		if(!isInAcidSeawater()) return false;
		int cx = net.minecraft.util.MathHelper.floor_double(this.posX);
		int cy = net.minecraft.util.MathHelper.floor_double(this.posY);
		int cz = net.minecraft.util.MathHelper.floor_double(this.posZ);
		int[] rings = new int[] { 0, 5, -5, 11, -11, 16, -16 };
		for(int ix = 0; ix < rings.length; ix++) {
			int dx = rings[ix];
			for(int iz = 0; iz < rings.length; iz++) {
				int dz = rings[iz];
				for(int dy = -6; dy <= 6; dy += 6) {
					int ty = cy + dy;
					if(ty < 4 || ty > 128) continue;
					net.minecraft.block.Block b = this.worldObj.getBlock(cx + dx, ty, cz + dz);
					if(b == net.minecraft.init.Blocks.lava || b == net.minecraft.init.Blocks.flowing_lava) return true;
					if(com.hbm.blocks.ModBlocks.basalt != null && b == com.hbm.blocks.ModBlocks.basalt) return true;
					if(com.makentmgreatagain.init.ModBlocks.hydrothermal_vent != null && b == com.makentmgreatagain.init.ModBlocks.hydrothermal_vent) return true;
					if(com.makentmgreatagain.init.ModBlocks.ore_volcanic_sinter != null && b == com.makentmgreatagain.init.ModBlocks.ore_volcanic_sinter) return true;
					if(com.makentmgreatagain.init.ModBlocks.volcano_magma_vent != null && b == com.makentmgreatagain.init.ModBlocks.volcano_magma_vent) return true;
				}
			}
		}
		return false;
	}

	@Override
	public boolean attackEntityFrom(DamageSource source, float amount) {
		if(source != null) {
			if(source.isFireDamage() || source == TileEntityHydrothermalVent.DMG_HYDROTHERMAL_JET) {
				return false;
			}
			// 铁硫重甲物理减伤 50%（不含虚空/溺水/绝对伤害）
			if(!source.isDamageAbsolute() && !source.isUnblockable() && source != DamageSource.drown) {
				amount *= 0.5F;
				if(!this.worldObj.isRemote && amount > 0.0F) {
					this.worldObj.playSoundAtEntity(this, "random.anvil_land", 0.35F, 1.45F + this.rand.nextFloat() * 0.25F);
				}
			}
		}

		boolean hit = super.attackEntityFrom(source, amount);
		if(hit && !this.worldObj.isRemote && source != null) {
			Entity src = source.getEntity();
			if(src instanceof EntityLivingBase && !(src instanceof EntityVentChimera)) {
				this.angerTarget = (EntityLivingBase) src;
				this.angerTimer = 260; // 13 秒激怒顶撞
			}
		}
		return hit;
	}

	@Override
	protected double updateAquaticBehavior() {
		if(this.ramCooldown > 0) this.ramCooldown--;

		if(this.angerTimer > 0 && this.angerTarget != null) {
			this.angerTimer--;
			if(!this.angerTarget.isEntityAlive()
					|| (this.angerTarget instanceof EntityPlayer && ((EntityPlayer) this.angerTarget).capabilities.isCreativeMode)
					|| this.getDistanceSqToEntity(this.angerTarget) > 324.0D) {
				this.angerTarget = null;
				this.angerTimer = 0;
			}
		}

		if(this.angerTarget != null && this.angerTimer > 0) {
			setStateFlag(1, true);
			steerToward(
					this.angerTarget.posX,
					this.angerTarget.posY + this.angerTarget.height * 0.5D,
					this.angerTarget.posZ,
					0.65D);

			double reach = (this.width + this.angerTarget.width) * 0.72D + 0.75D;
			if(this.ramCooldown <= 0 && this.getDistanceSqToEntity(this.angerTarget) <= reach * reach) {
				this.ramCooldown = 40; // 2 秒顶撞冷却
				this.attackAnimTicks = 12;
				setStateFlag(2, true);
				if(this.angerTarget.attackEntityFrom(DamageSource.causeMobDamage(this), 7.0F)) {
					double dx = this.angerTarget.posX - this.posX;
					double dz = this.angerTarget.posZ - this.posZ;
					double d = Math.max(0.1D, Math.sqrt(dx * dx + dz * dz));
					this.angerTarget.motionX += (dx / d) * 0.95D;
					this.angerTarget.motionY += 0.28D;
					this.angerTarget.motionZ += (dz / d) * 0.95D;
					this.worldObj.playSoundAtEntity(this, "mob.irongolem.hit", 0.85F, 0.75F);
				}
			}
			return getBurstSpeed();
		}

		setStateFlag(1, false);
		tickRandomCruise(55, 130, 0.30D);
		return getCruiseSpeed();
	}

	@Override
	protected void dropFewItems(boolean wasRecentlyHit, int lootingModifier) {
		if(com.makentmgreatagain.init.ModItems.magma_iron_scale != null) {
			int scales = 1 + this.rand.nextInt(2 + Math.max(0, lootingModifier));
			this.dropItem(com.makentmgreatagain.init.ModItems.magma_iron_scale, scales);
		}
	}
}
