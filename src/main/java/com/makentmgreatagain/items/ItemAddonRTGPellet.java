package com.makentmgreatagain.items;

import com.hbm.items.machine.ItemRTGPellet;
import com.hbm.items.machine.ItemRTGPelletDepleted.DepletedRTGMaterial;

import net.minecraft.item.EnumRarity;
import net.minecraft.item.ItemStack;

/**
 * 附属自定义 RTG 靶丸：继承 HBM {@link ItemRTGPellet}，支持衰变为任意自定义的枯竭靶丸 {@link ItemStack}，
 * 并保持与原版 RTG 及快子诱导核跃迁系统的 100% 兼容。
 */
public class ItemAddonRTGPellet extends ItemRTGPellet {

	private ItemStack customDecayItem;
	private EnumRarity customRarity = EnumRarity.common;

	public ItemAddonRTGPellet(int heatIn) {
		super(heatIn);
	}

	public ItemAddonRTGPellet setCustomDecay(ItemStack decayStack, long life) {
		this.customDecayItem = decayStack != null ? decayStack.copy() : null;
		// 调用父类 setDecays 以置位 doesDecay=true 并设置 lifespan
		super.setDecays(DepletedRTGMaterial.LEAD, life);
		return this;
	}

	public ItemAddonRTGPellet setRarity(EnumRarity rarity) {
		this.customRarity = rarity != null ? rarity : EnumRarity.common;
		return this;
	}

	@Override
	public ItemStack getDecayItem() {
		if(this.customDecayItem != null) {
			return this.customDecayItem.copy();
		}
		return super.getDecayItem();
	}

	@Override
	public EnumRarity getRarity(ItemStack stack) {
		return this.customRarity;
	}
}
