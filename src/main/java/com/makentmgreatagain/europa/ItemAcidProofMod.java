package com.makentmgreatagain.europa;

import java.util.List;

import com.hbm.handler.ArmorModHandler;
import com.hbm.items.armor.ItemArmorMod;
import com.makentmgreatagain.MakeNTMGreatAgain;
import com.makentmgreatagain.ModCreativeTabs;
import com.makentmgreatagain.init.ModItems;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.ChatComponentTranslation;
import net.minecraft.util.EnumChatFormatting;
import net.minecraft.util.StatCollector;

/**
 * 「耐酸防腐覆层插件」(Acid-Proof Marine Cladding Mod)：
 * <ul>
 *   <li>安装于任意胸甲的 <b>覆甲层 ({@link ArmorModHandler#cladding})</b> 插槽，与胸甲/头盔 PLSS 互不冲突；</li>
 *   <li>玩家必须<strong>穿戴全套 4 件护甲</strong>且胸甲装有本插件，方可潜入酸腐核海水作业而不被强酸腐蚀护甲；</li>
 *   <li>单枚插件支持累计在酸腐核海水中浸泡 <b>1 小时（3600 秒）</b>，耗尽后失效损毁。</li>
 * </ul>
 */
public class ItemAcidProofMod extends ItemArmorMod {

	/** 单枚插件可在酸腐核海水中累计浸泡 1 小时（3600 秒）。 */
	public static final int MAX_IMMERSION_SECONDS = 3600;
	private static final String TAG_REMAINING_SEC = "acid_time";

	public ItemAcidProofMod() {
		super(ArmorModHandler.cladding, false, true, false, false);
		setUnlocalizedName("acid_proof_coating");
		setTextureName(MakeNTMGreatAgain.MODID + ":acid_proof_coating");
		setCreativeTab(ModCreativeTabs.TAB_GEAR);
		setMaxStackSize(1);
	}

	public static ItemStack createFull() {
		if(ModItems.acid_proof_coating == null) return null;
		ItemStack stack = new ItemStack(ModItems.acid_proof_coating, 1, 0);
		setRemainingSeconds(stack, MAX_IMMERSION_SECONDS);
		return stack;
	}

	public static int getRemainingSeconds(ItemStack stack) {
		if(stack == null) return 0;
		if(stack.stackTagCompound == null || !stack.stackTagCompound.hasKey(TAG_REMAINING_SEC)) {
			return MAX_IMMERSION_SECONDS;
		}
		return Math.max(0, Math.min(MAX_IMMERSION_SECONDS, stack.stackTagCompound.getInteger(TAG_REMAINING_SEC)));
	}

	public static void setRemainingSeconds(ItemStack stack, int seconds) {
		if(stack == null) return;
		if(stack.stackTagCompound == null) {
			stack.stackTagCompound = new NBTTagCompound();
		}
		stack.stackTagCompound.setInteger(TAG_REMAINING_SEC, Math.max(0, Math.min(MAX_IMMERSION_SECONDS, seconds)));
	}

	/** 校验玩家是否穿戴了完整 4 件护甲（头盔 + 胸甲 + 护腿 + 靴子）。 */
	public static boolean hasFullArmorSet(EntityPlayer player) {
		if(player == null || player.inventory == null || player.inventory.armorInventory == null) return false;
		for(int i = 0; i < 4; i++) {
			if(player.inventory.armorInventory[i] == null) return false;
		}
		return true;
	}

	/** 获取胸甲覆甲槽中已安装的耐酸防腐插件（未安装返回 null）。 */
	public static ItemStack getInstalledMod(EntityPlayer player) {
		if(player == null || player.inventory == null) return null;
		ItemStack chest = player.inventory.armorInventory[2];
		if(chest == null) return null;
		try {
			ItemStack mod = ArmorModHandler.pryMod(chest, ArmorModHandler.cladding);
			if(mod != null && mod.getItem() instanceof ItemAcidProofMod) {
				return mod;
			}
		} catch(Throwable ignored) {}
		return null;
	}

	/**
	 * 玩家身处酸腐核海水中时每秒（20 tick）调用一次：
	 * <ul>
	 *   <li>穿戴全套 4 件护甲且胸甲装有有效插件 → 扣除 1 秒浸泡余量，返回 {@code true}（免疫海水腐蚀）；</li>
	 *   <li>未穿全套护甲或缺少有效插件 → 返回 {@code false}（护甲开始被强酸腐蚀）。</li>
	 * </ul>
	 */
	public static boolean consumeImmersionSecond(EntityPlayer player) {
		if(!hasFullArmorSet(player)) return false;
		ItemStack chest = player.inventory.armorInventory[2];
		ItemStack mod = getInstalledMod(player);
		if(chest == null || mod == null) return false;

		int rem = getRemainingSeconds(mod);
		if(rem <= 0) {
			ArmorModHandler.removeMod(chest, ArmorModHandler.cladding);
			return false;
		}

		int next = rem - 1;
		if(next <= 0) {
			ArmorModHandler.removeMod(chest, ArmorModHandler.cladding);
			if(player.worldObj != null && !player.worldObj.isRemote) {
				player.worldObj.playSoundAtEntity(player, "random.break", 0.85F, 0.9F);
				player.worldObj.playSoundAtEntity(player, "random.fizz", 0.8F, 0.8F);
				ChatComponentTranslation msg = new ChatComponentTranslation("mnga.europa.acid_coating.depleted");
				msg.getChatStyle().setColor(EnumChatFormatting.RED);
				player.addChatComponentMessage(msg);
			}
		} else {
			setRemainingSeconds(mod, next);
			ArmorModHandler.applyMod(chest, mod);
			// 剩余 5 分钟与 1 分钟时给一次轻提醒
			if((next == 300 || next == 60) && player.worldObj != null && !player.worldObj.isRemote) {
				ChatComponentTranslation msg = new ChatComponentTranslation(
						"mnga.europa.acid_coating.low", Integer.valueOf(next / 60));
				msg.getChatStyle().setColor(EnumChatFormatting.YELLOW);
				player.addChatComponentMessage(msg);
			}
		}
		return true;
	}

	/** 额外削减胸甲耐酸防腐覆层的浸泡余量（例如被裂渊硝鳗硅晶尖牙咬破护甲覆层时调用）。 */
	public static boolean drainExtraSeconds(EntityPlayer player, int seconds) {
		if(seconds <= 0 || !hasFullArmorSet(player)) return false;
		ItemStack chest = player.inventory.armorInventory[2];
		ItemStack mod = getInstalledMod(player);
		if(chest == null || mod == null) return false;

		int rem = getRemainingSeconds(mod);
		if(rem <= 0) {
			ArmorModHandler.removeMod(chest, ArmorModHandler.cladding);
			return false;
		}
		int next = rem - seconds;
		if(next <= 0) {
			ArmorModHandler.removeMod(chest, ArmorModHandler.cladding);
			if(player.worldObj != null && !player.worldObj.isRemote) {
				player.worldObj.playSoundAtEntity(player, "random.break", 0.85F, 0.9F);
				ChatComponentTranslation msg = new ChatComponentTranslation("mnga.europa.acid_coating.depleted");
				msg.getChatStyle().setColor(EnumChatFormatting.RED);
				player.addChatComponentMessage(msg);
			}
		} else {
			setRemainingSeconds(mod, next);
			ArmorModHandler.applyMod(chest, mod);
		}
		return true;
	}

	public static String formatDuration(int seconds) {
		int s = Math.max(0, seconds);
		int mins = s / 60;
		int secs = s % 60;
		return String.format("%02dm %02ds", Integer.valueOf(mins), Integer.valueOf(secs));
	}

	@Override
	public boolean showDurabilityBar(ItemStack stack) {
		return getRemainingSeconds(stack) < MAX_IMMERSION_SECONDS;
	}

	@Override
	public double getDurabilityForDisplay(ItemStack stack) {
		return 1.0D - ((double) getRemainingSeconds(stack) / (double) MAX_IMMERSION_SECONDS);
	}

	@Override
	@SideOnly(Side.CLIENT)
	@SuppressWarnings({ "rawtypes", "unchecked" })
	public void addInformation(ItemStack stack, EntityPlayer player, List list, boolean ext) {
		int rem = getRemainingSeconds(stack);
		EnumChatFormatting col = rem > 600 ? EnumChatFormatting.AQUA
				: (rem > 180 ? EnumChatFormatting.YELLOW : EnumChatFormatting.RED);
		list.add(col + StatCollector.translateToLocalFormatted(
				"item.acid_proof_coating.time", formatDuration(rem), formatDuration(MAX_IMMERSION_SECONDS)));
		list.add(EnumChatFormatting.GRAY + StatCollector.translateToLocal("item.acid_proof_coating.desc1"));
		list.add("");
		super.addInformation(stack, player, list, ext);
	}

	@Override
	@SideOnly(Side.CLIENT)
	@SuppressWarnings({ "rawtypes", "unchecked" })
	public void addDesc(List list, ItemStack stack, ItemStack armor) {
		int rem = getRemainingSeconds(stack);
		EnumChatFormatting col = rem > 600 ? EnumChatFormatting.AQUA
				: (rem > 180 ? EnumChatFormatting.YELLOW : EnumChatFormatting.RED);
		list.add(col + "  " + stack.getDisplayName() + " (" + formatDuration(rem) + ")");
	}
}
