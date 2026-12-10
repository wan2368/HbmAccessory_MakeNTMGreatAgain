package com.makentmgreatagain.brew;

import com.makentmgreatagain.items.ItemIndustrialBottle;

import net.minecraft.init.Items;
import net.minecraft.inventory.InventoryCrafting;
import net.minecraft.item.ItemStack;
import net.minecraft.item.crafting.IRecipe;
import net.minecraft.world.World;

/**
 * 盲盒贴标无序配方：任意成品酒瓶 + 1 张纸 = 贴上空白封条的「无标酒瓶」（保留全部真实属性，喝完揭晓真身）。
 */
public class RecipeBlindBottle implements IRecipe {

	@Override
	public boolean matches(InventoryCrafting inv, World world) {
		ItemStack bottle = null;
		boolean hasPaper = false;
		for(int i = 0; i < inv.getSizeInventory(); i++) {
			ItemStack st = inv.getStackInSlot(i);
			if(st == null) continue;
			if(ItemIndustrialBottle.isFilled(st)) {
				if(bottle != null) return false;
				BrewData d = BrewData.fromStack(st);
				if(d == null || d.blindLabel) return false;
				bottle = st;
			} else if(st.getItem() == Items.paper) {
				if(hasPaper) return false;
				hasPaper = true;
			} else {
				return false;
			}
		}
		return bottle != null && hasPaper;
	}

	@Override
	public ItemStack getCraftingResult(InventoryCrafting inv) {
		for(int i = 0; i < inv.getSizeInventory(); i++) {
			ItemStack st = inv.getStackInSlot(i);
			if(ItemIndustrialBottle.isFilled(st)) {
				BrewData d = BrewData.fromStack(st);
				if(d == null) return null;
				BrewData copy = d.copy();
				copy.blindLabel = true;
				ItemStack out = ItemIndustrialBottle.createFilled(copy);
				if(st.hasTagCompound() && st.stackTagCompound.hasKey("decayTimer") && out.hasTagCompound()) {
					out.stackTagCompound.setInteger("decayTimer", st.stackTagCompound.getInteger("decayTimer"));
				}
				return out;
			}
		}
		return null;
	}

	@Override
	public int getRecipeSize() {
		return 2;
	}

	@Override
	public ItemStack getRecipeOutput() {
		return ItemIndustrialBottle.createEmpty(1);
	}
}
