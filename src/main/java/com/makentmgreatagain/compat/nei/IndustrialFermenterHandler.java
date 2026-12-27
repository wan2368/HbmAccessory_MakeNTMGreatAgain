package com.makentmgreatagain.compat.nei;

import static codechicken.lib.gui.GuiDraw.drawTexturedModalRect;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import com.hbm.inventory.FluidStack;
import com.hbm.inventory.fluid.FluidType;
import com.hbm.inventory.fluid.Fluids;
import com.hbm.items.ModItems;
import com.hbm.items.machine.ItemFluidIcon;
import com.hbm.lib.RefStrings;
import com.makentmgreatagain.init.ModBlocks;
import com.makentmgreatagain.recipes.IndustrialFermenterRecipes;
import com.makentmgreatagain.recipes.IndustrialFermenterRecipes.FermenterRecipe;

import codechicken.nei.NEIServerUtils;
import codechicken.nei.PositionedStack;
import codechicken.nei.recipe.TemplateRecipeHandler;
import net.minecraft.init.Blocks;
import net.minecraft.init.Items;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraftforge.oredict.OreDictionary;

/**
 * 工业发酵器（Industrial Fermenter）的 NEI 配方页。
 *
 * <p>布局沿用 HBM 通用配方页：左边输入（最多 1 固体 + 1 流体）、中间机器、右边输出（最多 2 固体 + 2 流体），
 * 右下角显示基础耗时与基础耗电。</p>
 */
public class IndustrialFermenterHandler extends TemplateRecipeHandler {

	public static final String KEY = "makentmgreatagain.industrial_fermenter";

	private static final int MACHINE_X = 75;
	private static final int MACHINE_Y = 31;

	public class FermenterCachedRecipe extends TemplateRecipeHandler.CachedRecipe {

		public final FermenterRecipe recipe;
		public final PositionedStack[] input;
		public final PositionedStack[] output;
		public final PositionedStack machine;

		public FermenterCachedRecipe(FermenterRecipe recipe) {
			this.recipe = recipe;

			List<Object> inItems = new ArrayList<Object>(2);
			if(recipe.solidOre != null) {
				// 矿辞输入：把所有注册物品一次性塞进同一个 PositionedStack，NEI 会自行轮播
				ItemStack[] oreInputs = recipe.getDisplaySolidInputs();
				inItems.add(oreInputs.length > 0 ? oreInputs : new ItemStack[] { new ItemStack(Blocks.leaves, recipe.solidOreCount) });
			} else if(recipe.solidInput != null) {
				inItems.add(expandForNEI(recipe.solidInput));
			}
			if(recipe.fluidInput != null) inItems.add(ItemFluidIcon.make(recipe.fluidInput));

			int[][] inPos = getInputSlotPositions(inItems.size());
			this.input = new PositionedStack[inItems.size()];
			for(int i = 0; i < inItems.size(); i++) {
				this.input[i] = new PositionedStack(inItems.get(i), inPos[i][0], inPos[i][1]);
			}

			List<ItemStack> outItems = new ArrayList<ItemStack>(4);
			if(recipe.solidOut1 != null) outItems.add(recipe.solidOut1.copy());
			if(recipe.solidOut2 != null) outItems.add(recipe.solidOut2.copy());
			if(recipe.fluidOut1 != null) outItems.add(ItemFluidIcon.make(recipe.fluidOut1));
			if(recipe.fluidOut2 != null) outItems.add(ItemFluidIcon.make(recipe.fluidOut2));

			int[][] outPos = getOutputSlotPositions(outItems.size());
			this.output = new PositionedStack[outItems.size()];
			for(int i = 0; i < outItems.size(); i++) {
				this.output[i] = new PositionedStack(outItems.get(i), outPos[i][0], outPos[i][1]);
			}

			this.machine = new PositionedStack(new ItemStack(ModBlocks.machine_industrial_fermenter), MACHINE_X, MACHINE_Y);
		}

		@Override
		public List<PositionedStack> getIngredients() {
			return getCycledIngredients(cycleticks / 20, Arrays.asList(this.input));
		}

		@Override
		public PositionedStack getResult() {
			return null;
		}

		@Override
		public List<PositionedStack> getOtherStacks() {
			List<PositionedStack> other = new ArrayList<PositionedStack>(this.output.length + 1);
			other.addAll(Arrays.asList(this.output));
			other.add(this.machine);
			return getCycledIngredients(cycleticks / 20, other);
		}
	}

	/** 将通配符 meta 的物品展开为 NEI 可轮播的具体子项，避免显示紫黑缺贴图。 */
	private static Object expandForNEI(ItemStack stack) {
		if(stack.getItemDamage() != OreDictionary.WILDCARD_VALUE) {
			return stack.copy();
		}
		Item item = stack.getItem();
		int count = stack.stackSize;
		if(item == Items.fish) {
			return Arrays.asList(
					new ItemStack(Items.fish, count, 0),
					new ItemStack(Items.fish, count, 1),
					new ItemStack(Items.fish, count, 2),
					new ItemStack(Items.fish, count, 3));
		}
		if(item == Item.getItemFromBlock(Blocks.log)) {
			return Arrays.asList(
					new ItemStack(Blocks.log, count, 0),
					new ItemStack(Blocks.log, count, 1),
					new ItemStack(Blocks.log, count, 2),
					new ItemStack(Blocks.log, count, 3));
		}
		return new ItemStack(item, count, 0);
	}

	private static int[][] getInputSlotPositions(int count) {
		if(count == 1) return new int[][] { { 48, 24 } };
		return new int[][] { { 30, 24 }, { 48, 24 } };
	}

	private static int[][] getOutputSlotPositions(int count) {
		switch(count) {
		case 1: return new int[][] { { 102, 24 } };
		case 2: return new int[][] { { 102, 24 }, { 120, 24 } };
		case 3: return new int[][] { { 102, 24 }, { 120, 24 }, { 138, 24 } };
		default: return new int[][] { { 102, 15 }, { 120, 15 }, { 102, 33 }, { 120, 33 } };
		}
	}

	private static boolean isMachine(ItemStack stack) {
		return stack != null && stack.getItem() == Item.getItemFromBlock(ModBlocks.machine_industrial_fermenter);
	}

	private static boolean sameSolid(ItemStack recipeStack, ItemStack query) {
		if(recipeStack == null || query == null) return false;
		if(recipeStack.getItemDamage() == OreDictionary.WILDCARD_VALUE) {
			return recipeStack.getItem() == query.getItem();
		}
		return NEIServerUtils.areStacksSameTypeCrafting(recipeStack, query);
	}

	private static boolean sameFluid(FluidStack fluid, ItemStack stack) {
		if(fluid == null || stack == null || stack.getItem() != ModItems.fluid_icon) return false;
		FluidType type = Fluids.fromID(stack.getItemDamage());
		return type != null && fluid.type == type;
	}

	private static boolean produces(FermenterRecipe r, ItemStack stack) {
		if(sameSolid(r.solidOut1, stack)) return true;
		if(sameSolid(r.solidOut2, stack)) return true;
		if(sameFluid(r.fluidOut1, stack)) return true;
		if(sameFluid(r.fluidOut2, stack)) return true;
		return false;
	}

	/** 矿辞输入：按 oreID 判断查询物品是否属于该矿辞（树叶等跨模组物品）。 */
	private static boolean sameOre(String oreName, ItemStack stack) {
		if(oreName == null || stack == null || stack.getItem() == null) return false;
		int target = OreDictionary.getOreID(oreName);
		if(target < 0) return false;
		for(int id : OreDictionary.getOreIDs(stack)) {
			if(id == target) return true;
		}
		return false;
	}

	private static boolean consumes(FermenterRecipe r, ItemStack stack) {
		if(sameSolid(r.solidInput, stack)) return true;
		if(sameOre(r.solidOre, stack)) return true;
		if(sameFluid(r.fluidInput, stack)) return true;
		return false;
	}

	private void buildAll() {
		arecipes.clear();
		for(FermenterRecipe r : IndustrialFermenterRecipes.getAll()) {
			arecipes.add(new FermenterCachedRecipe(r));
		}
	}

	@Override
	public void loadCraftingRecipes(String outputId, Object... results) {
		if(KEY.equals(outputId)) {
			buildAll();
		} else if(results != null && results.length > 0 && results[0] instanceof ItemStack) {
			loadCraftingRecipes((ItemStack) results[0]);
		} else {
			super.loadCraftingRecipes(outputId, results);
		}
	}

	@Override
	public void loadCraftingRecipes(ItemStack result) {
		arecipes.clear();
		if(result == null) return;
		for(FermenterRecipe r : IndustrialFermenterRecipes.getAll()) {
			if(produces(r, result)) arecipes.add(new FermenterCachedRecipe(r));
		}
	}

	@Override
	public void loadUsageRecipes(String inputId, Object... ingredients) {
		if(KEY.equals(inputId)) {
			buildAll();
		} else if(ingredients != null && ingredients.length > 0 && ingredients[0] instanceof ItemStack) {
			loadUsageRecipes((ItemStack) ingredients[0]);
		} else {
			super.loadUsageRecipes(inputId, ingredients);
		}
	}

	@Override
	public void loadUsageRecipes(ItemStack ingredient) {
		arecipes.clear();
		if(ingredient == null) return;
		if(isMachine(ingredient)) {
			buildAll();
			return;
		}
		for(FermenterRecipe r : IndustrialFermenterRecipes.getAll()) {
			if(consumes(r, ingredient)) arecipes.add(new FermenterCachedRecipe(r));
		}
	}

	@Override
	public String getRecipeName() {
		return ModBlocks.machine_industrial_fermenter.getLocalizedName();
	}

	@Override
	public void loadTransferRects() {
		transferRects.add(new RecipeTransferRect(new java.awt.Rectangle(147, 1, 18, 18), KEY));
	}

	@Override
	public String getGuiTexture() {
		return RefStrings.MODID + ":textures/gui/nei/gui_nei.png";
	}

	@Override
	public void drawBackground(int recipe) {
		super.drawBackground(recipe);
		FermenterCachedRecipe rec = (FermenterCachedRecipe) this.arecipes.get(recipe);
		for(PositionedStack pos : rec.input) drawSlot(pos.relx, pos.rely);
		for(PositionedStack pos : rec.output) drawSlot(pos.relx, pos.rely);
		drawTexturedModalRect(74, 14, 59, 87, 18, 36);
	}

	private static void drawSlot(int x, int y) {
		drawTexturedModalRect(x - 1, y - 1, 5, 87, 18, 18);
	}
}
