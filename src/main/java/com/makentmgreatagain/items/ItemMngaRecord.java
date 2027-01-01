package com.makentmgreatagain.items;

import java.util.List;

import com.makentmgreatagain.MakeNTMGreatAgain;
import com.makentmgreatagain.ModCreativeTabs;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.EnumRarity;
import net.minecraft.item.ItemRecord;
import net.minecraft.item.ItemStack;
import net.minecraft.util.EnumChatFormatting;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.StatCollector;

/**
 * 附属自定义音乐唱片（可直接放入原版唱片机播放对应的流式 OGG 音轨）。
 */
public class ItemMngaRecord extends ItemRecord {

	private final String localKey;
	private final String soundEventName;
	private final String unlockHintKey;

	public ItemMngaRecord(String recordKey, String soundEventName, String unlockHintKey) {
		// 写入原版 ItemRecord 静态表时加 modid 前缀，彻底避免与其他外星/音乐模组唱片键冲突
		super(MakeNTMGreatAgain.MODID + "." + recordKey);
		this.localKey = recordKey;
		this.soundEventName = soundEventName;
		this.unlockHintKey = unlockHintKey;
		setUnlocalizedName("record_" + recordKey);
		setTextureName(MakeNTMGreatAgain.MODID + ":record_" + recordKey);
		setCreativeTab(ModCreativeTabs.TAB_GEAR);
	}

	@Override
	public ResourceLocation getRecordResource(String name) {
		return new ResourceLocation(MakeNTMGreatAgain.MODID, this.soundEventName);
	}

	@Override
	@SideOnly(Side.CLIENT)
	public String getRecordNameLocal() {
		return StatCollector.translateToLocal("item.record." + this.localKey + ".desc");
	}

	@Override
	@SideOnly(Side.CLIENT)
	@SuppressWarnings({ "rawtypes", "unchecked" })
	public void addInformation(ItemStack stack, EntityPlayer player, List list, boolean ext) {
		list.add(this.getRecordNameLocal());
		if(this.unlockHintKey != null && !this.unlockHintKey.isEmpty()) {
			String hint = StatCollector.translateToLocal(this.unlockHintKey);
			if(hint != null && !hint.isEmpty() && !hint.equals(this.unlockHintKey)) {
				list.add(EnumChatFormatting.DARK_GRAY + hint);
			}
		}
	}

	@Override
	public EnumRarity getRarity(ItemStack stack) {
		return EnumRarity.rare;
	}
}
