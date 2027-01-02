package com.makentmgreatagain.compat.nei;

import static codechicken.lib.gui.GuiDraw.drawString;
import static codechicken.lib.gui.GuiDraw.drawTexturedModalRect;

import java.awt.Rectangle;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;

import com.hbm.inventory.FluidStack;
import com.hbm.inventory.fluid.FluidType;
import com.hbm.inventory.fluid.Fluids;
import com.hbm.items.ModItems;
import com.hbm.items.machine.ItemFluidIcon;
import com.hbm.lib.RefStrings;
import com.hbm.util.i18n.I18nUtil;
import com.makentmgreatagain.init.ModBlocks;
import com.makentmgreatagain.recipes.GasHeatExchangeCoolerRecipes;
import com.makentmgreatagain.recipes.GasHeatExchangeCoolerRecipes.FluidCoolantEntry;
import com.makentmgreatagain.recipes.GasHeatExchangeCoolerRecipes.SolidCoolantEntry;

import codechicken.nei.NEIServerUtils;
import codechicken.nei.PositionedStack;
import codechicken.nei.recipe.TemplateRecipeHandler;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;

/** 气体吸收冷却塔 NEI 配方页：严格展示「流体→流体」与「物品→物品」两套独立轨道及其最低工作环境温度。 */
public class GasHeatExchangeCoolerHandler extends TemplateRecipeHandler {

	public static final String KEY = "makentmgreatagain.gas_heat_exchange_cooler";
	private static final int MACHINE_X = 66;
	private static final int MACHINE_Y = 31;

	public class CoolerCachedRecipe extends TemplateRecipeHandler.CachedRecipe {
		public final PositionedStack input;
		public final PositionedStack output; // 可为 null
		public final PositionedStack machine;
		public final String coolingLine;
		public final String headerLine;

		public CoolerCachedRecipe(FluidCoolantEntry e) {
			this.input = new PositionedStack(ItemFluidIcon.make(new FluidStack(e.input, e.baseInputPerTick * 20)), 30, 24);
			this.output = (e.output != null && e.output != Fluids.NONE && e.baseOutputPerTick > 0)
					? new PositionedStack(ItemFluidIcon.make(new FluidStack(e.output, e.baseOutputPerTick * 20)), 110, 24)
					: null;
			this.machine = new PositionedStack(new ItemStack(ModBlocks.machine_gas_heat_exchange_cooler), MACHINE_X, MACHINE_Y);
			this.headerLine = e.maxOperatingTempC > 0.0F
					? I18nUtil.resolveKey("nei.gas_cooler.temp_req_max_fmt",
							Math.round(e.minStartTempC), Math.round(e.minFloorTempC), Math.round(e.maxOperatingTempC))
					: I18nUtil.resolveKey("nei.gas_cooler.temp_req_inf_fmt",
							Math.round(e.minStartTempC), Math.round(e.minFloorTempC));
			this.coolingLine = I18nUtil.resolveKey("nei.gas_cooler.cooling_range_fmt",
					Math.round(e.minIndoorCoolingC), Math.round(e.maxIndoorCoolingC),
					String.format(Locale.US, "%,d", e.powerPerTick));
		}

		public CoolerCachedRecipe(SolidCoolantEntry e) {
			this.input = new PositionedStack(e.input.copy(), 30, 24);
			if(e.fluidOutput != null && e.fluidOutput != Fluids.NONE && e.fluidOutputMb > 0) {
				this.output = new PositionedStack(ItemFluidIcon.make(new FluidStack(e.fluidOutput, e.fluidOutputMb)), 110, 24);
			} else if(e.output != null) {
				this.output = new PositionedStack(e.output.copy(), 110, 24);
			} else {
				this.output = null;
			}
			this.machine = new PositionedStack(new ItemStack(ModBlocks.machine_gas_heat_exchange_cooler), MACHINE_X, MACHINE_Y);
			this.headerLine = e.maxOperatingTempC > 0.0F
					? I18nUtil.resolveKey("nei.gas_cooler.temp_req_max_fmt",
							Math.round(e.minStartTempC), Math.round(e.minFloorTempC), Math.round(e.maxOperatingTempC))
					: I18nUtil.resolveKey("nei.gas_cooler.temp_req_inf_fmt",
							Math.round(e.minStartTempC), Math.round(e.minFloorTempC));
			this.coolingLine = I18nUtil.resolveKey("nei.gas_cooler.cooling_range_fmt",
					Math.round(e.minIndoorCoolingC), Math.round(e.maxIndoorCoolingC),
					String.format(Locale.US, "%,d", e.powerPerTick));
		}

		@Override
		public List<PositionedStack> getIngredients() {
			return Arrays.asList(this.input);
		}

		@Override
		public PositionedStack getResult() {
			return null;
		}

		@Override
		public List<PositionedStack> getOtherStacks() {
			List<PositionedStack> list = new ArrayList<PositionedStack>(2);
			if(this.output != null) list.add(this.output);
			list.add(this.machine);
			return list;
		}
	}

	private static boolean isMachine(ItemStack stack) {
		return stack != null && ModBlocks.machine_gas_heat_exchange_cooler != null
				&& stack.getItem() == Item.getItemFromBlock(ModBlocks.machine_gas_heat_exchange_cooler);
	}

	private static boolean sameFluid(FluidType type, ItemStack stack) {
		if(type == null || type == Fluids.NONE || stack == null || stack.getItem() != ModItems.fluid_icon) return false;
		return Fluids.fromID(stack.getItemDamage()) == type;
	}

	private static boolean isCoreboundRecipeVisible() {
		return com.makentmgreatagain.corebound.CoreboundSaveRecipeController.isActive();
	}

	private void buildAll() {
		arecipes.clear();
		if(!isCoreboundRecipeVisible()) return;
		for(FluidCoolantEntry e : GasHeatExchangeCoolerRecipes.getFluidEntries()) {
			arecipes.add(new CoolerCachedRecipe(e));
		}
		for(SolidCoolantEntry e : GasHeatExchangeCoolerRecipes.getSolidEntries()) {
			arecipes.add(new CoolerCachedRecipe(e));
		}
	}

	@Override
	public void loadCraftingRecipes(String outputId, Object... results) {
		if(KEY.equals(outputId)) buildAll();
		else if(results != null && results.length > 0 && results[0] instanceof ItemStack) loadCraftingRecipes((ItemStack) results[0]);
		else super.loadCraftingRecipes(outputId, results);
	}

	@Override
	public void loadCraftingRecipes(ItemStack result) {
		arecipes.clear();
		if(!isCoreboundRecipeVisible() || result == null) return;
		for(FluidCoolantEntry e : GasHeatExchangeCoolerRecipes.getFluidEntries()) {
			if(sameFluid(e.output, result)) arecipes.add(new CoolerCachedRecipe(e));
		}
		for(SolidCoolantEntry e : GasHeatExchangeCoolerRecipes.getSolidEntries()) {
			if(sameFluid(e.fluidOutput, result)
					|| (e.output != null && NEIServerUtils.areStacksSameTypeCrafting(e.output, result))) {
				arecipes.add(new CoolerCachedRecipe(e));
			}
		}
	}

	@Override
	public void loadUsageRecipes(String inputId, Object... ingredients) {
		if(KEY.equals(inputId)) buildAll();
		else if(ingredients != null && ingredients.length > 0 && ingredients[0] instanceof ItemStack) loadUsageRecipes((ItemStack) ingredients[0]);
		else super.loadUsageRecipes(inputId, ingredients);
	}

	@Override
	public void loadUsageRecipes(ItemStack ingredient) {
		arecipes.clear();
		if(!isCoreboundRecipeVisible() || ingredient == null) return;
		if(isMachine(ingredient)) {
			buildAll();
			return;
		}
		for(FluidCoolantEntry e : GasHeatExchangeCoolerRecipes.getFluidEntries()) {
			if(sameFluid(e.input, ingredient)) arecipes.add(new CoolerCachedRecipe(e));
		}
		for(SolidCoolantEntry e : GasHeatExchangeCoolerRecipes.getSolidEntries()) {
			if(NEIServerUtils.areStacksSameTypeCrafting(e.input, ingredient)) arecipes.add(new CoolerCachedRecipe(e));
		}
	}

	@Override
	public String getRecipeName() {
		return ModBlocks.machine_gas_heat_exchange_cooler != null
				? ModBlocks.machine_gas_heat_exchange_cooler.getLocalizedName()
				: "Gas Heat Exchange Cooler";
	}

	@Override
	public void loadTransferRects() {
		transferRects.add(new RecipeTransferRect(new Rectangle(147, 1, 18, 18), KEY));
	}

	@Override
	public String getGuiTexture() {
		return RefStrings.MODID + ":textures/gui/nei/gui_nei.png";
	}

	@Override
	public void drawBackground(int recipe) {
		super.drawBackground(recipe);
		CoolerCachedRecipe rec = (CoolerCachedRecipe) this.arecipes.get(recipe);
		drawTexturedModalRect(rec.input.relx - 1, rec.input.rely - 1, 5, 87, 18, 18);
		if(rec.output != null) {
			drawTexturedModalRect(rec.output.relx - 1, rec.output.rely - 1, 5, 87, 18, 18);
		}
		drawTexturedModalRect(MACHINE_X - 1, 14, 59, 87, 18, 36);
	}

	@Override
	public void drawExtras(int recipe) {
		CoolerCachedRecipe rec = (CoolerCachedRecipe) this.arecipes.get(recipe);
		drawString(rec.headerLine, 8, 4, 0x904010, false);
		drawString(rec.coolingLine, 8, 52, 0x006688, false);
	}
}
