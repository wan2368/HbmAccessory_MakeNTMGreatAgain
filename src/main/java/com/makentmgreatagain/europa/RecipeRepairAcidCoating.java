package com.makentmgreatagain.europa;

import com.makentmgreatagain.init.ModItems;

import net.minecraft.inventory.InventoryCrafting;
import net.minecraft.item.ItemStack;
import net.minecraft.item.crafting.IRecipe;
import net.minecraft.world.World;

/**
 * 工作台无序修复「耐酸防腐覆层插件」：
 * 1 枚未满耐酸防腐覆层插件 + 1~3 张「耐酸鱼膜」→ 每张鱼膜恢复 5 分钟（300 秒）浸泡余量，上限 15 分钟。
 */
public class RecipeRepairAcidCoating implements IRecipe {

	public static final int SECONDS_PER_MEMBRANE = 300;

	@Override
	public boolean matches(InventoryCrafting inv, World world) {
		if(ModItems.acid_proof_coating == null || ModItems.acid_fish_membrane == null) return false;
		ItemStack coating = null;
		int membranes = 0;

		for(int i = 0; i < inv.getSizeInventory(); i++) {
			ItemStack st = inv.getStackInSlot(i);
			if(st == null) continue;
			if(st.getItem() == ModItems.acid_proof_coating) {
				if(coating != null) return false;
				coating = st;
			} else if(st.getItem() == ModItems.acid_fish_membrane) {
				membranes++;
				if(membranes > 6) return false;
			} else {
				return false;
			}
		}

		if(coating == null || membranes <= 0) return false;
		return ItemAcidProofMod.getRemainingSeconds(coating) < ItemAcidProofMod.MAX_IMMERSION_SECONDS;
	}

	@Override
	public ItemStack getCraftingResult(InventoryCrafting inv) {
		ItemStack coating = null;
		int membranes = 0;
		for(int i = 0; i < inv.getSizeInventory(); i++) {
			ItemStack st = inv.getStackInSlot(i);
			if(st == null) continue;
			if(st.getItem() == ModItems.acid_proof_coating) {
				coating = st;
			} else if(st.getItem() == ModItems.acid_fish_membrane) {
				membranes++;
			}
		}
		if(coating == null || membranes <= 0) return null;

		ItemStack out = coating.copy();
		out.stackSize = 1;
		int cur = ItemAcidProofMod.getRemainingSeconds(out);
		ItemAcidProofMod.setRemainingSeconds(out, Math.min(ItemAcidProofMod.MAX_IMMERSION_SECONDS, cur + membranes * SECONDS_PER_MEMBRANE));
		return out;
	}

	@Override
	public int getRecipeSize() {
		return 5;
	}

	@Override
	public ItemStack getRecipeOutput() {
		return ItemAcidProofMod.createFull();
	}
}
