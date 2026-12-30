package com.makentmgreatagain.compat.nei;

import static codechicken.lib.gui.GuiDraw.drawString;
import static codechicken.lib.gui.GuiDraw.drawTexturedModalRect;

import java.awt.Rectangle;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import org.lwjgl.opengl.GL11;

import net.minecraft.client.gui.Gui;

import com.hbm.inventory.FluidStack;
import com.hbm.inventory.fluid.FluidType;
import com.hbm.inventory.fluid.Fluids;
import com.hbm.items.ModItems;
import com.hbm.items.machine.ItemFluidIcon;
import com.hbm.lib.RefStrings;
import com.hbm.util.i18n.I18nUtil;
import com.makentmgreatagain.init.ModBlocks;
import com.makentmgreatagain.init.ModFluids;
import com.makentmgreatagain.recipes.GasCollectionTowerRecipes;
import com.makentmgreatagain.recipes.GasCollectionTowerRecipes.FluidAbsorptionRecipe;
import com.makentmgreatagain.recipes.GasCollectionTowerRecipes.SolidAbsorptionRecipe;

import codechicken.nei.NEIServerUtils;
import codechicken.nei.PositionedStack;
import codechicken.nei.recipe.TemplateRecipeHandler;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;

/**
 * 大气反应吸收塔 NEI 配方页：
 * 顶部以带色标工业横条清晰标明所需室外大气与星球，下方采用 HBM 标准居中对称布局（原料+大气图标 → 机器 → 产物）。
 */
public class GasCollectionTowerHandler extends TemplateRecipeHandler {

	public static final String KEY = "makentmgreatagain.gas_collection_tower";
	private static final int PILL_X    = 74;
	private static final int PILL_Y    = 20;
	private static final int MACHINE_X = PILL_X + 1;  // 75（与 HBM NEIUniversalHandler 完全居中对齐）
	private static final int MACHINE_Y = PILL_Y + 17; // 37
	private static final int SLOT_Y    = PILL_Y + 10; // 30

	public class TowerCachedRecipe extends TemplateRecipeHandler.CachedRecipe {
		public final PositionedStack[] inputs;
		public final PositionedStack output;
		public final PositionedStack machine;
		public final int envType;
		public final String envLabel;

		public TowerCachedRecipe(FluidAbsorptionRecipe r) {
			FluidType envFluid = resolveEnvironmentFluid(r.envType);
			List<PositionedStack> inList = new ArrayList<PositionedStack>(2);
			if(envFluid != null && envFluid != Fluids.NONE) {
				inList.add(new PositionedStack(ItemFluidIcon.make(r.fluidInput), 30, SLOT_Y));
				inList.add(new PositionedStack(ItemFluidIcon.make(envFluid, 0), 48, SLOT_Y));
			} else {
				inList.add(new PositionedStack(ItemFluidIcon.make(r.fluidInput), 48, SLOT_Y));
			}
			this.inputs = inList.toArray(new PositionedStack[inList.size()]);
			this.output = new PositionedStack(ItemFluidIcon.make(r.fluidOutput), 102, SLOT_Y);
			this.machine = new PositionedStack(new ItemStack(ModBlocks.machine_gas_collection_tower), MACHINE_X, MACHINE_Y);
			this.envType = r.envType;
			this.envLabel = I18nUtil.resolveKey(r.envLangKey);
		}

		public TowerCachedRecipe(SolidAbsorptionRecipe r) {
			FluidType envFluid = resolveEnvironmentFluid(r.envType);
			List<PositionedStack> inList = new ArrayList<PositionedStack>(2);
			if(envFluid != null && envFluid != Fluids.NONE) {
				inList.add(new PositionedStack(r.itemInput.copy(), 30, SLOT_Y));
				inList.add(new PositionedStack(ItemFluidIcon.make(envFluid, 0), 48, SLOT_Y));
			} else {
				inList.add(new PositionedStack(r.itemInput.copy(), 48, SLOT_Y));
			}
			this.inputs = inList.toArray(new PositionedStack[inList.size()]);
			this.output = new PositionedStack(r.itemOutput.copy(), 102, SLOT_Y);
			this.machine = new PositionedStack(new ItemStack(ModBlocks.machine_gas_collection_tower), MACHINE_X, MACHINE_Y);
			this.envType = r.envType;
			this.envLabel = I18nUtil.resolveKey(r.envLangKey);
		}

		@Override
		public List<PositionedStack> getIngredients() {
			return Arrays.asList(this.inputs);
		}

		@Override
		public PositionedStack getResult() {
			return null;
		}

		@Override
		public List<PositionedStack> getOtherStacks() {
			return Arrays.asList(this.output, this.machine);
		}
	}

	private static FluidType resolveEnvironmentFluid(int envType) {
		switch(envType) {
		case GasCollectionTowerRecipes.ENV_COREBOUND_ROCK_GAS:
			return (ModFluids.COREBOUND_ROCK_GAS != null && ModFluids.COREBOUND_ROCK_GAS.type != null)
					? ModFluids.COREBOUND_ROCK_GAS.type : Fluids.CARBONDIOXIDE;
		case GasCollectionTowerRecipes.ENV_EUROPA_EELOO_AIR:
			return (ModFluids.EELOO_AIR != null && ModFluids.EELOO_AIR.type != null)
					? ModFluids.EELOO_AIR.type : Fluids.CARBONDIOXIDE;
		case GasCollectionTowerRecipes.ENV_OXYGENATED_AIR:
			return Fluids.AIR;
		case GasCollectionTowerRecipes.ENV_NITROGEN_AIR: {
			FluidType n2 = (ModFluids.NITROGEN != null && ModFluids.NITROGEN.type != null)
					? ModFluids.NITROGEN.type : Fluids.fromName("NITROGEN");
			return (n2 != null && n2 != Fluids.NONE) ? n2 : Fluids.AIR;
		}
		case GasCollectionTowerRecipes.ENV_CO2_RICH:
			return Fluids.CARBONDIOXIDE;
		case GasCollectionTowerRecipes.ENV_EVE_ACIDIC: {
			FluidType eve = Fluids.fromName("EVEAIR");
			return (eve != null && eve != Fluids.NONE) ? eve : Fluids.SOURGAS;
		}
		case GasCollectionTowerRecipes.ENV_TEKTO_HYDROCARBON: {
			FluidType tekto = Fluids.fromName("TEKTOAIR");
			return (tekto != null && tekto != Fluids.NONE) ? tekto : Fluids.GAS;
		}
		default:
			return Fluids.NONE;
		}
	}

	private static boolean isMachine(ItemStack stack) {
		return stack != null && ModBlocks.machine_gas_collection_tower != null
				&& stack.getItem() == Item.getItemFromBlock(ModBlocks.machine_gas_collection_tower);
	}

	private static boolean sameFluidType(FluidType type, ItemStack stack) {
		if(type == null || type == Fluids.NONE || stack == null || stack.getItem() != ModItems.fluid_icon) return false;
		return Fluids.fromID(stack.getItemDamage()) == type;
	}

	private static boolean sameFluid(FluidStack fs, ItemStack stack) {
		return fs != null && sameFluidType(fs.type, stack);
	}

	private void buildAll() {
		arecipes.clear();
		for(FluidAbsorptionRecipe r : GasCollectionTowerRecipes.getFluidRecipes()) {
			arecipes.add(new TowerCachedRecipe(r));
		}
		for(SolidAbsorptionRecipe r : GasCollectionTowerRecipes.getSolidRecipes()) {
			arecipes.add(new TowerCachedRecipe(r));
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
		if(result == null) return;
		for(FluidAbsorptionRecipe r : GasCollectionTowerRecipes.getFluidRecipes()) {
			if(sameFluid(r.fluidOutput, result)) arecipes.add(new TowerCachedRecipe(r));
		}
		for(SolidAbsorptionRecipe r : GasCollectionTowerRecipes.getSolidRecipes()) {
			if(NEIServerUtils.areStacksSameTypeCrafting(r.itemOutput, result)) arecipes.add(new TowerCachedRecipe(r));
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
		if(ingredient == null) return;
		if(isMachine(ingredient)) {
			buildAll();
			return;
		}
		for(FluidAbsorptionRecipe r : GasCollectionTowerRecipes.getFluidRecipes()) {
			if(sameFluid(r.fluidInput, ingredient)
					|| sameFluidType(resolveEnvironmentFluid(r.envType), ingredient)) {
				arecipes.add(new TowerCachedRecipe(r));
			}
		}
		for(SolidAbsorptionRecipe r : GasCollectionTowerRecipes.getSolidRecipes()) {
			if(NEIServerUtils.areStacksSameTypeCrafting(r.itemInput, ingredient)
					|| sameFluidType(resolveEnvironmentFluid(r.envType), ingredient)) {
				arecipes.add(new TowerCachedRecipe(r));
			}
		}
	}

	@Override
	public String getRecipeName() {
		return ModBlocks.machine_gas_collection_tower != null
				? ModBlocks.machine_gas_collection_tower.getLocalizedName()
				: "Gas Collection Tower";
	}

	@Override
	public void loadTransferRects() {
		transferRects.add(new RecipeTransferRect(new Rectangle(147, 1, 18, 18), KEY));
	}

	@Override
	public String getGuiTexture() {
		return RefStrings.MODID + ":textures/gui/nei/gui_nei.png";
	}

	private static int resolveEnvAccentColor(int envType) {
		switch(envType) {
		case GasCollectionTowerRecipes.ENV_COREBOUND_ROCK_GAS: return 0xFFD07428; // 落日七号 · 琥珀橙
		case GasCollectionTowerRecipes.ENV_EUROPA_EELOO_AIR:   return 0xFF7CB846; // 欧罗巴 · 酸雾绿
		case GasCollectionTowerRecipes.ENV_OXYGENATED_AIR:     return 0xFF3A8FD4; // 含氧大气 · 晴空蓝
		case GasCollectionTowerRecipes.ENV_NITROGEN_AIR:       return 0xFF5A7FA8; // 富氮大气 · 钢蓝
		case GasCollectionTowerRecipes.ENV_CO2_RICH:           return 0xFFC85A3A; // Duna · 铁锈红
		case GasCollectionTowerRecipes.ENV_EVE_ACIDIC:         return 0xFF9B59B6; // Eve · 硫酸紫
		case GasCollectionTowerRecipes.ENV_TEKTO_HYDROCARBON:  return 0xFF2AA198; // Tekto · 烃青
		default:                                               return 0xFF777777;
		}
	}

	@Override
	public void drawBackground(int recipe) {
		super.drawBackground(recipe);
		TowerCachedRecipe rec = (TowerCachedRecipe) this.arecipes.get(recipe);
		for(PositionedStack p : rec.inputs) {
			drawTexturedModalRect(p.relx - 1, p.rely - 1, 5, 87, 18, 18);
		}
		drawTexturedModalRect(rec.output.relx - 1, rec.output.rely - 1, 5, 87, 18, 18);
		drawTexturedModalRect(PILL_X, PILL_Y, 59, 87, 18, 36);
	}

	@Override
	public void drawExtras(int recipe) {
		TowerCachedRecipe rec = (TowerCachedRecipe) this.arecipes.get(recipe);
		// 顶部简洁大气身份条（避开右上角 [147,1] 蓝图按钮）
		Gui.drawRect(6, 3, 144, 15, 0x20000000);
		Gui.drawRect(6, 3, 8, 15, resolveEnvAccentColor(rec.envType));
		drawString(rec.envLabel, 11, 5, 0x262626, false);
		// 底部极细分隔线，让同页两条配方层次分明
		Gui.drawRect(6, 61, 160, 62, 0x22000000);
		GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
	}
}
