package com.makentmgreatagain.corebound;

import java.util.Random;

import com.hbm.util.ArmorUtil;
import com.makentmgreatagain.MakeNTMGreatAgain;
import com.makentmgreatagain.europa.EuropaSpaceCompat;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import net.minecraft.block.material.Material;
import net.minecraft.client.renderer.texture.IIconRegister;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.item.EntityItem;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.DamageSource;
import net.minecraft.util.IIcon;
import net.minecraft.world.IBlockAccess;
import net.minecraft.world.World;
import net.minecraftforge.fluids.BlockFluidClassic;
import net.minecraftforge.fluids.Fluid;

/**
 * 「熔融铁镍流体（Molten Iron-Nickel Alloy）」世界流体方块：
 * <ul>
 *   <li>取代「落日七号」L4 外核海与 L3 深层熔池的原版岩浆，还原真实地球液态铁镍外核；</li>
 *   <li>采用 {@link Material#lava} 物理阻尼与短流距高粘度（4 格流距、35 tick 步频），既杜绝区块边界流体蔓延卡服，也防原版刷石机逃课；</li>
 *   <li>白炽 15 级自发光 + 低开销对流金属色带，视觉上区别于下界岩浆；</li>
 *   <li>严禁普通铁桶舀取（由 {@link CoreboundEventHandler} 拦截），必须使用「环境地下泵」通电并注入「冷凝胶」进行深地外核开采。</li>
 * </ul>
 */
public class BlockCoreboundIronNickel extends BlockFluidClassic {

	private static final String TAG_LAST_BURN_TICK = "mnga_fe_ni_burn";

	@SideOnly(Side.CLIENT)
	private IIcon stillIcon;
	@SideOnly(Side.CLIENT)
	private IIcon flowIcon;

	public BlockCoreboundIronNickel(Fluid fluid) {
		super(fluid, Material.lava);
		setBlockName("corebound_iron_nickel");
		setLightLevel(1.0F);
		setLightOpacity(0);
		setQuantaPerBlock(4);
	}

	@Override
	public int tickRate(World world) {
		return 35; // 高密度液态铁镍粘稠缓流，保护多人服流体更新性能
	}

	@Override
	@SideOnly(Side.CLIENT)
	public void registerBlockIcons(IIconRegister reg) {
		stillIcon = reg.registerIcon(MakeNTMGreatAgain.MODID + ":corebound/corebound_iron_nickel_still");
		flowIcon = reg.registerIcon(MakeNTMGreatAgain.MODID + ":corebound/corebound_iron_nickel_flow");
		if(getFluid() != null) {
			getFluid().setIcons(stillIcon, flowIcon);
		}
	}

	@Override
	@SideOnly(Side.CLIENT)
	public IIcon getIcon(int side, int meta) {
		return (side == 0 || side == 1) ? stillIcon : flowIcon;
	}

	/** 轻量 O(1) 暗铜深红热对流色带，低饱和压暗防视觉疲劳且消除大面积海面重复感。 */
	@Override
	@SideOnly(Side.CLIENT)
	public int colorMultiplier(IBlockAccess world, int x, int y, int z) {
		double u = (x * 0.78D + z * 0.62D) / 28.0D;
		double v = (-x * 0.62D + z * 0.78D) / 28.0D;
		double wave = 0.5D + 0.5D * Math.sin(u * 2.0D + Math.cos(v * 1.7D));
		int r = 236 + (int) Math.round(wave * 18.0D);
		int g = 216 + (int) Math.round(wave * 20.0D);
		int b = 208 + (int) Math.round(wave * 18.0D);
		return (r << 16) | (g << 8) | b;
	}

	@Override
	public boolean canDisplace(IBlockAccess world, int x, int y, int z) {
		if(world.getBlock(x, y, z).getMaterial().isLiquid()) return false;
		return super.canDisplace(world, x, y, z);
	}

	@Override
	public boolean displaceIfPossible(World world, int x, int y, int z) {
		if(world.getBlock(x, y, z).getMaterial().isLiquid()) return false;
		return super.displaceIfPossible(world, x, y, z);
	}

	@Override
	public void onEntityCollidedWithBlock(World world, int x, int y, int z, Entity entity) {
		if(world == null || world.isRemote || entity == null || entity.isDead) return;
		// 孤品玫瑰与免疫火焰神器实体绝不烧毁
		if(entity instanceof ItemSunsetRose.EntitySunsetRoseItem
				|| entity instanceof com.makentmgreatagain.herosword.EntityItemHeroSword) {
			return;
		}
		if(entity instanceof EntityItem) {
			entity.attackEntityFrom(DamageSource.lava, 10.0F);
			return;
		}
		if(entity instanceof EntityPlayer && ((EntityPlayer) entity).capabilities.isCreativeMode) {
			return;
		}

		long now = world.getTotalWorldTime();
		NBTTagCompound ed = entity.getEntityData();
		if(now - ed.getLong(TAG_LAST_BURN_TICK) < 10L) return;
		ed.setLong(TAG_LAST_BURN_TICK, now);

		if(entity instanceof EntityLivingBase) {
			EntityLivingBase living = (EntityLivingBase) entity;
			boolean thermalSuit = (living instanceof EntityPlayer)
					&& (ArmorUtil.checkForAsbestos((EntityPlayer) living)
							|| EuropaSpaceCompat.hasSpaceThermalProtection((EntityPlayer) living));
			float dmg = thermalSuit ? 2.0F : 5.0F;
			living.setFire(thermalSuit ? 3 : 6);
			living.attackEntityFrom(DamageSource.lava, dmg);
		} else {
			entity.setFire(6);
			entity.attackEntityFrom(DamageSource.lava, 5.0F);
		}
	}

	@Override
	@SideOnly(Side.CLIENT)
	public void randomDisplayTick(World world, int x, int y, int z, Random rand) {
		if(world.isAirBlock(x, y + 1, z)) {
			if(rand.nextInt(45) == 0) {
				double px = x + rand.nextDouble();
				double py = y + 0.95D;
				double pz = z + rand.nextDouble();
				world.spawnParticle("lava", px, py, pz, 0.0D, 0.02D, 0.0D);
				if(rand.nextInt(3) == 0) {
					world.playSound(px, py, pz, "liquid.lavapop", 0.18F + rand.nextFloat() * 0.12F,
							0.82F + rand.nextFloat() * 0.20F, false);
				}
			} else if(rand.nextInt(26) == 0) {
				world.spawnParticle("flame",
						x + rand.nextDouble(), y + 0.92D, z + rand.nextDouble(),
						0.0D, 0.04D, 0.0D);
			}
		}
	}
}
