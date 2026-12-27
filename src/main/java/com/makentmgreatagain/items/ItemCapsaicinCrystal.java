package com.makentmgreatagain.items;

import com.makentmgreatagain.MakeNTMGreatAgain;
import com.makentmgreatagain.ModCreativeTabs;

import net.minecraft.item.EnumRarity;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;

/**
 * 辣椒素晶体：从核子魔鬼椒经结晶器提取的高纯生物热能晶粒，
 * 可用于工业搅拌机提质柴油、化工厂合成烈焰粉与红磷粉、装配机灌装桶装凝固汽油B，以及制作辣酱与防身辣椒喷雾罐。
 */
public class ItemCapsaicinCrystal extends Item {

	public ItemCapsaicinCrystal() {
		this.setUnlocalizedName("capsaicin_crystal");
		this.setTextureName(MakeNTMGreatAgain.MODID + ":capsaicin_crystal");
		this.setCreativeTab(ModCreativeTabs.TAB_RESOURCES);
	}

	@Override
	public EnumRarity getRarity(ItemStack stack) {
		return EnumRarity.uncommon;
	}
}
