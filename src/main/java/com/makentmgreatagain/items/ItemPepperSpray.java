package com.makentmgreatagain.items;

import java.util.List;

import com.hbm.util.ArmorRegistry;
import com.hbm.util.ArmorRegistry.HazardClass;
import com.makentmgreatagain.MakeNTMGreatAgain;
import com.makentmgreatagain.ModCreativeTabs;
import com.makentmgreatagain.init.ModItems;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.EnumRarity;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.potion.Potion;
import net.minecraft.potion.PotionEffect;
import net.minecraft.util.AxisAlignedBB;
import net.minecraft.util.DamageSource;
import net.minecraft.util.EnumChatFormatting;
import net.minecraft.util.MovingObjectPosition;
import net.minecraft.util.StatCollector;
import net.minecraft.util.Vec3;
import net.minecraft.world.World;
import net.minecraft.world.WorldServer;

/**
 * 军用辣椒喷雾罐（HBM 真实防化联动）：
 * <ul>
 *   <li>24 次喷射耐久，铁砧可用辣椒素晶体补装；</li>
 *   <li>右键喷出扇形橙红辣椒素喷雾，对 6.5 格内无视线遮挡的怪物与玩家施加失明 4s + 缓慢 II 5s + 轻微击退（对敌对生物附带微伤，对玩家零致死伤害）；</li>
 *   <li>严格通过 HBM {@link ArmorRegistry} 校验头盔防化等级：佩戴有效防毒面具或密闭宇航头盔的玩家直接免疫！</li>
 * </ul>
 */
public class ItemPepperSpray extends Item {

	public static final int MAX_USES = 24;
	private static final int COOLDOWN_TICKS = 12;
	private static final double SPRAY_RANGE = 6.5D;
	private static final double MIN_CONE_DOT = 0.55D;

	public ItemPepperSpray() {
		this.setMaxStackSize(1);
		this.setMaxDamage(MAX_USES);
		this.setUnlocalizedName("pepper_spray");
		this.setTextureName(MakeNTMGreatAgain.MODID + ":pepper_spray");
		this.setCreativeTab(ModCreativeTabs.TAB_GEAR);
	}

	@Override
	public EnumRarity getRarity(ItemStack stack) {
		return EnumRarity.uncommon;
	}

	@Override
	public boolean getIsRepairable(ItemStack toRepair, ItemStack repair) {
		if(repair != null && ModItems.capsaicin_crystal != null && repair.getItem() == ModItems.capsaicin_crystal) {
			return true;
		}
		return super.getIsRepairable(toRepair, repair);
	}

	@Override
	@SuppressWarnings("unchecked")
	public ItemStack onItemRightClick(ItemStack stack, World world, EntityPlayer player) {
		if(world == null || player == null) return stack;
		if(world.isRemote) {
			player.swingItem();
			return stack;
		}

		long now = world.getTotalWorldTime();
		NBTTagCompound tag = stack.getTagCompound();
		if(tag == null) {
			tag = new NBTTagCompound();
			stack.setTagCompound(tag);
		}
		long nextReady = tag.getLong("mnga_spray_cd");
		if(now < nextReady) {
			return stack;
		}
		tag.setLong("mnga_spray_cd", now + COOLDOWN_TICKS);

		Vec3 look = player.getLookVec();
		double eyeX = player.posX;
		double eyeY = player.posY + player.getEyeHeight() - 0.10D;
		double eyeZ = player.posZ;

		// 服务端喷射音效与扇形橙红辣雾粒子
		world.playSoundAtEntity(player, "random.fizz", 0.90F, 1.45F + world.rand.nextFloat() * 0.25F);
		if(world instanceof WorldServer) {
			WorldServer ws = (WorldServer) world;
			for(int step = 1; step <= 6; step++) {
				double d = 0.95D * step;
				double spread = 0.14D + 0.11D * step;
				double px = eyeX + look.xCoord * d;
				double py = eyeY + look.yCoord * d;
				double pz = eyeZ + look.zCoord * d;
				ws.func_147487_a("smoke", px, py, pz, 4, spread, spread * 0.65D, spread, 0.025D);
				ws.func_147487_a("flame", px, py, pz, 2, spread * 0.8D, spread * 0.55D, spread * 0.8D, 0.015D);
			}
		}

		AxisAlignedBB box = player.boundingBox.expand(SPRAY_RANGE, SPRAY_RANGE, SPRAY_RANGE);
		List<EntityLivingBase> targets = world.getEntitiesWithinAABB(EntityLivingBase.class, box);
		for(int i = 0; i < targets.size(); i++) {
			EntityLivingBase target = targets.get(i);
			if(target == null || target == player || target.isDead) continue;
			if(target instanceof EntityPlayer && ((EntityPlayer) target).capabilities.isCreativeMode) continue;

			double tx = target.posX;
			double ty = target.posY + target.height * 0.65D;
			double tz = target.posZ;
			double dx = tx - eyeX;
			double dy = ty - eyeY;
			double dz = tz - eyeZ;
			double distSq = dx * dx + dy * dy + dz * dz;
			if(distSq > SPRAY_RANGE * SPRAY_RANGE || distSq < 1.0E-4D) continue;

			double dist = Math.sqrt(distSq);
			double dot = (dx * look.xCoord + dy * look.yCoord + dz * look.zCoord) / dist;
			if(dot < MIN_CONE_DOT) continue;

			// 墙体遮挡检测：喷雾绝不穿实心墙
			Vec3 startVec = Vec3.createVectorHelper(eyeX, eyeY, eyeZ);
			Vec3 endVec = Vec3.createVectorHelper(tx, ty, tz);
			MovingObjectPosition hit = world.rayTraceBlocks(startVec, endVec, false);
			if(hit != null) continue;

			// HBM 防化联动：佩戴有效防毒面具或密闭宇航头盔直接免疫
			if(hasGasMaskProtection(target)) {
				continue;
			}

			target.addPotionEffect(new PotionEffect(Potion.blindness.id, 20 * 4, 0));
			target.addPotionEffect(new PotionEffect(Potion.moveSlowdown.id, 20 * 5, 1));

			// 轻微击退
			double horiz = Math.sqrt(dx * dx + dz * dz);
			if(horiz > 1.0E-4D) {
				target.motionX += (dx / horiz) * 0.36D;
				target.motionZ += (dz / horiz) * 0.36D;
				target.motionY = Math.max(target.motionY, 0.14D);
				target.velocityChanged = true;
			}

			// 对怪物造成轻微灼痛伤害；对其他玩家仅施加控场与视觉效果，零致死伤害
			if(!(target instanceof EntityPlayer)) {
				target.attackEntityFrom(DamageSource.causePlayerDamage(player), 1.5F);
			}
		}

		player.swingItem();
		if(!player.capabilities.isCreativeMode) {
			stack.damageItem(1, player);
		}
		return stack;
	}

	private static boolean hasGasMaskProtection(EntityLivingBase entity) {
		try {
			return ArmorRegistry.hasAnyProtection(entity, 3,
					HazardClass.GAS_LUNG,
					HazardClass.GAS_BLISTERING,
					HazardClass.PARTICLE_FINE);
		} catch(Throwable ignored) {
			return false;
		}
	}

	@Override
	@SideOnly(Side.CLIENT)
	@SuppressWarnings({ "rawtypes", "unchecked" })
	public void addInformation(ItemStack stack, EntityPlayer player, List list, boolean adv) {
		list.add(EnumChatFormatting.GRAY + StatCollector.translateToLocal("item.pepper_spray.desc2"));
	}
}
