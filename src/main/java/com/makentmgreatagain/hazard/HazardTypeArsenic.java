package com.makentmgreatagain.hazard;

import java.util.List;

import com.hbm.hazard.modifier.HazardModifier;
import com.hbm.hazard.type.HazardTypeBase;
import com.hbm.util.ArmorRegistry;
import com.hbm.util.ArmorRegistry.HazardClass;
import com.hbm.util.ArmorUtil;
import com.hbm.util.i18n.I18nUtil;
import com.makentmgreatagain.init.ModItems;

import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import cpw.mods.fml.common.gameevent.TickEvent;
import cpw.mods.fml.common.gameevent.TickEvent.Phase;
import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.item.EntityItem;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.potion.Potion;
import net.minecraft.potion.PotionEffect;
import net.minecraft.util.EnumChatFormatting;

/**
 * 白砷粉尘暴露危害类型：
 * <ul>
 *   <li>与 HBM 煤粉一致，检查头部防尘保护 {@link HazardClass#PARTICLE_COARSE}；</li>
 *   <li>未佩戴防尘盔甲/防毒面具时：在背包/物品栏持续持有 5 秒后持续施加中毒 III；直接拿在手上持续 5 秒后持续施加凋零 III + 中毒 III；</li>
 *   <li>已防尘时：清零暴露计时并按煤粉同款逻辑缓慢消耗防毒面具滤芯耐久。</li>
 * </ul>
 */
public class HazardTypeArsenic extends HazardTypeBase {

	public static final HazardTypeArsenic INSTANCE = new HazardTypeArsenic();

	/** 暴露触发阈值：5 秒 = 100 ticks */
	private static final int EXPOSURE_THRESHOLD_TICKS = 100;
	/** 单次刷新持续时间（略大于刷新检查窗口，避免每 tick 重置药水计时器） */
	private static final int POTION_DURATION_TICKS = 45;
	private static final int POTION_REFRESH_THRESHOLD = 20;

	private static final String TAG_INV_TICKS = "mnga.arsenic.invTicks";
	private static final String TAG_HELD_TICKS = "mnga.arsenic.heldTicks";

	private HazardTypeArsenic() {}

	@Override
	public void onUpdate(EntityLivingBase target, float level, ItemStack stack) {
		if(target == null || target.worldObj == null || target.worldObj.isRemote) return;
		if(stack == null) return;
		if(ArmorRegistry.hasProtection(target, 3, HazardClass.PARTICLE_COARSE)) {
			if(target.getRNG().nextInt(Math.max(65 - stack.stackSize, 1)) == 0) {
				ArmorUtil.damageGasMaskFilter(target, (int) Math.max(1.0F, level));
			}
		}
	}

	@Override
	public void updateEntity(EntityItem item, float level) { }

	@Override
	@SideOnly(Side.CLIENT)
	@SuppressWarnings({ "rawtypes", "unchecked" })
	public void addHazardInformation(EntityPlayer player, List list, float level, ItemStack stack, List<HazardModifier> modifiers) {
		list.add(EnumChatFormatting.DARK_GRAY + "[" + I18nUtil.resolveKey("mnga.trait.arsenic") + "]");
	}

	@SubscribeEvent
	public void onPlayerTick(TickEvent.PlayerTickEvent event) {
		if(event.phase != Phase.END) return;
		EntityPlayer player = event.player;
		if(player == null || player.worldObj == null || player.worldObj.isRemote || player.isDead) return;
		if(ModItems.arsenic_trioxide == null) return;

		NBTTagCompound ed = player.getEntityData();
		if(player.capabilities.isCreativeMode) {
			resetExposure(ed);
			return;
		}

		boolean hasInInv = false;
		ItemStack[] main = player.inventory.mainInventory;
		for(int i = 0; i < main.length; i++) {
			if(main[i] != null && main[i].getItem() == ModItems.arsenic_trioxide) {
				hasInInv = true;
				break;
			}
		}

		if(!hasInInv || ArmorRegistry.hasProtection(player, 3, HazardClass.PARTICLE_COARSE)) {
			resetExposure(ed);
			return;
		}

		ItemStack held = player.getCurrentEquippedItem();
		boolean isHeld = held != null && held.getItem() == ModItems.arsenic_trioxide;

		int invTicks = Math.min(EXPOSURE_THRESHOLD_TICKS, ed.getInteger(TAG_INV_TICKS) + 1);
		ed.setInteger(TAG_INV_TICKS, invTicks);

		int heldTicks = isHeld ? Math.min(EXPOSURE_THRESHOLD_TICKS, ed.getInteger(TAG_HELD_TICKS) + 1) : 0;
		ed.setInteger(TAG_HELD_TICKS, heldTicks);

		if(heldTicks >= EXPOSURE_THRESHOLD_TICKS) {
			ensureContinuousPotion(player, Potion.wither.id, 2);
			ensureContinuousPotion(player, Potion.poison.id, 2);
		} else if(invTicks >= EXPOSURE_THRESHOLD_TICKS) {
			ensureContinuousPotion(player, Potion.poison.id, 2);
		}
	}

	private static void resetExposure(NBTTagCompound ed) {
		if(ed.getInteger(TAG_INV_TICKS) != 0) ed.setInteger(TAG_INV_TICKS, 0);
		if(ed.getInteger(TAG_HELD_TICKS) != 0) ed.setInteger(TAG_HELD_TICKS, 0);
	}

	private static void ensureContinuousPotion(EntityPlayer player, int potionId, int amplifier) {
		if(potionId < 0 || potionId >= Potion.potionTypes.length || Potion.potionTypes[potionId] == null) return;
		PotionEffect cur = player.getActivePotionEffect(Potion.potionTypes[potionId]);
		if(cur == null || cur.getAmplifier() < amplifier || cur.getDuration() <= POTION_REFRESH_THRESHOLD) {
			if(cur != null && cur.getAmplifier() != amplifier) {
				if(cur.getAmplifier() > amplifier) return;
				player.removePotionEffect(potionId);
			}
			player.addPotionEffect(new PotionEffect(potionId, POTION_DURATION_TICKS, amplifier));
		}
	}
}
