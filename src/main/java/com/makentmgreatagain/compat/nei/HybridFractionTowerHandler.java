package com.makentmgreatagain.compat.nei;

import static codechicken.lib.gui.GuiDraw.drawTexturedModalRect;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;

import com.hbm.inventory.FluidStack;
import com.hbm.inventory.fluid.FluidType;
import com.hbm.inventory.recipes.CrackingRecipes;
import com.hbm.inventory.recipes.FractionRecipes;
import com.hbm.items.ModItems;
import com.hbm.items.machine.ItemFluidIcon;
import com.hbm.lib.RefStrings;
import com.hbm.util.Tuple.Pair;
import com.hbm.util.i18n.I18nUtil;
import com.makentmgreatagain.init.ModBlocks;
import com.makentmgreatagain.recipes.HybridFractionRecipes;

import codechicken.nei.PositionedStack;
import codechicken.nei.recipe.TemplateRecipeHandler;
import net.minecraft.item.ItemStack;

/**
 * 混合催化分馏塔的 NEI 页。
 *
 * <p>三路数据全部收进来：</p>
 * <ol>
 *   <li>{@link HybridFractionRecipes#RECIPES} —— 本附属的自定义配方（可带催化剂、最多 4 流体 + 1 物品）；</li>
 *   <li>{@link FractionRecipes#fractions} —— 原版分馏表，所有往这张表里注册过的配方（含其他附属）都会出现，不需要催化剂；</li>
 *   <li>{@link CrackingRecipes#cracking} —— 催化裂化，<b>需要催化剂</b>，页面里放原版催化转换器。</li>
 * </ol>
 *
 * <p><b>辐射裂解室的那张表不在页面里</b>：它按 100 mB 进料写死，塞进本机 1000 mB 的周期会串位；
 * 而且除了「水 → 过氧化氢 + 氢」之外，其余条目都是裂化表的副本，本来就已经由第 3 路收进来了。
 * 水那一条已经按本机周期写进 {@link HybridFractionRecipes}（CMB 催化），走第 1 路显示。</p>
 *
 * <pre>
 *  无催化剂：  [进1]      →      [出1] [出2]
 *              [进2]    [机器]   [出3] [出4] [物5]
 *
 *  有催化剂：  [进1]    [催化]   [出1] [出2] [出3]
 *              [进2]    [机器]   [出4] [出5]
 * </pre>
 *
 * <p>仅绘制实际存在的槽位（不再用「没有东西」占位）；左右输入/输出与中间催化/机器槽按两行（y=13 / y=31）严格对齐。
 * 分馏 / 裂化的数值按本机每个周期（1000 mB 进料）折算，所以产出是原表的 10 倍。</p>
 */
public class HybridFractionTowerHandler extends TemplateRecipeHandler {

	public static final String KEY = "makentmgreatagain.hybrid_fraction_tower";

	/** 每周期进料量，原版分馏表是按 100 mB 定义的，这里放大 10 倍 */
	private static final int CYCLE_INPUT = 1_000;
	private static final int CYCLE_FACTOR = 10;

	private static final int CENTER_X = 75;
	private static final int ROW1_Y = 15;
	private static final int ROW2_Y = 33;
	private static final int MID_Y = 24;

	private static final int CATALYST_X = CENTER_X;
	private static final int CATALYST_Y = 10;
	private static final int MACHINE_X = CENTER_X;
	private static final int MACHINE_Y = 31;

	public class TowerRecipe extends CachedRecipe {

		public final PositionedStack machine;
		/** null = 不需要催化剂（居中上格显示短箭头） */
		public final PositionedStack catalyst;
		public final PositionedStack[] inputs;
		public final PositionedStack[] outputs;

		public TowerRecipe(Object cat, FluidStack i1, FluidStack i2, ItemStack[] out, ItemStack result) {

			// cat 既可以是单个 ItemStack，也可以是 ItemStack[]；null 表示不需要催化剂
			this.catalyst = (cat == null) ? null : new PositionedStack(cat, CATALYST_X, CATALYST_Y);
			this.machine = new PositionedStack(
					new ItemStack(ModBlocks.machine_hybrid_catalytic_fraction_tower),
					MACHINE_X, this.catalyst != null ? MACHINE_Y + 7 : MACHINE_Y);

			List<ItemStack> inContent = new ArrayList<ItemStack>(2);
			ItemStack icon1 = icon(i1);
			ItemStack icon2 = icon(i2);
			if(icon1 != null) inContent.add(icon1);
			if(icon2 != null) inContent.add(icon2);

			List<ItemStack> outContent = new ArrayList<ItemStack>(5);
			if(out != null) {
				for(int i = 0; i < out.length; i++) {
					if(out[i] != null) outContent.add(out[i]);
				}
			}
			if(result != null) outContent.add(result.copy());

			boolean twoRow = outContent.size() >= 4;

			int[][] inPos = getInputPositions(inContent.size(), twoRow);
			this.inputs = new PositionedStack[inContent.size()];
			for(int i = 0; i < inContent.size(); i++) {
				this.inputs[i] = new PositionedStack(inContent.get(i), inPos[i][0], inPos[i][1]);
			}

			int[][] outPos = getOutputPositions(outContent.size());
			this.outputs = new PositionedStack[outContent.size()];
			for(int i = 0; i < outContent.size(); i++) {
				this.outputs[i] = new PositionedStack(outContent.get(i), outPos[i][0], outPos[i][1]);
			}
		}

		@Override
		public List<PositionedStack> getIngredients() {
			List<PositionedStack> in = new ArrayList<PositionedStack>(this.inputs.length + 2);
			in.add(machine);
			if(catalyst != null) in.add(catalyst);
			in.addAll(Arrays.asList(this.inputs));
			// 必须走 getCycledIngredients，NEI 才会轮换 —— 它不会自己动：
			// TemplateRecipeHandler 只维护 cycleticks，真正切换显示的是这个调用，
			// 由它按 cycleticks / 20（= 1 秒）给每个栈换一个 permutation。
			// 少了这一句，数组型催化剂（铂配方 = 铂 + CMB）就会永远停在第一个元素上。
			return getCycledIngredients(cycleticks / 20, in);
		}

		@Override
		public PositionedStack getResult() {
			return this.outputs.length > 0 ? this.outputs[0] : null;
		}

		@Override
		public List<PositionedStack> getOtherStacks() {
			if(this.outputs.length <= 1) return java.util.Collections.emptyList();
			List<PositionedStack> rest = new ArrayList<PositionedStack>(this.outputs.length - 1);
			for(int i = 1; i < this.outputs.length; i++) {
				rest.add(this.outputs[i]);
			}
			return rest;
		}
	}

	/** 左侧输入槽坐标：单行时水平排列在 y=24 对齐中间箭头，双行时竖排在 y=15 / y=33 与右侧双行对齐。 */
	private static int[][] getInputPositions(int count, boolean twoRow) {
		if(count <= 1) {
			return new int[][] { { 48, MID_Y } };
		}
		return twoRow
				? new int[][] { { 48, ROW1_Y }, { 48, ROW2_Y } }
				: new int[][] { { 30, MID_Y }, { 48, MID_Y } };
	}

	/** 右侧输出槽坐标：1~3 格单行居中 y=24，4~5 格双行 y=15 / y=33，与左侧严格对齐。 */
	private static int[][] getOutputPositions(int count) {
		switch(count) {
		case 0:
			return new int[0][];
		case 1:
			return new int[][] { { 102, MID_Y } };
		case 2:
			return new int[][] { { 102, MID_Y }, { 120, MID_Y } };
		case 3:
			return new int[][] { { 102, MID_Y }, { 120, MID_Y }, { 138, MID_Y } };
		case 4:
			return new int[][] { { 102, ROW1_Y }, { 120, ROW1_Y }, { 102, ROW2_Y }, { 120, ROW2_Y } };
		default:
			return new int[][] { { 102, ROW1_Y }, { 120, ROW1_Y }, { 138, ROW1_Y }, { 102, ROW2_Y }, { 120, ROW2_Y } };
		}
	}

	/* ---- 收集配方 ---- */

	private void buildAll() {

		arecipes.clear();

		// 1) 本附属自定义配方
		for(HybridFractionRecipes.Recipe recipe : HybridFractionRecipes.RECIPES) {

			ItemStack[] out = {
				icon(recipe.out[0]), icon(recipe.out[1]), icon(recipe.out[2]), icon(recipe.out[3])
			};

			arecipes.add(new TowerRecipe(
				catalystsFor(HybridFractionRecipes.catalystTier(recipe.catalyst)),
				recipe.in1, recipe.in2, out, recipe.item));
		}

		// 2) 原版分馏表（含所有往这张表注册过的配方）
		for(Map.Entry<FluidType, Pair<FluidStack, FluidStack>> entry : FractionRecipes.fractions.entrySet()) {

			if(entry.getKey() == null || entry.getValue() == null) continue;

			ItemStack[] out = {
				icon(scale(entry.getValue().getKey())), icon(scale(entry.getValue().getValue())), null, null
			};

			arecipes.add(new TowerRecipe(catalystsFor(0), new FluidStack(entry.getKey(), CYCLE_INPUT), null, out, null));
		}

		// 3) 催化裂化，需要催化剂。本机只借用裂化塔的产物表：
		//    不吃蒸汽、也不副产低压蒸汽（原版裂化塔是 100mB 进料 + 200mB 蒸汽 → 馏分 + 2mB 低压蒸汽）
		Object crackingCatalysts = catalystsFor(1);

		for(Map.Entry<FluidType, Pair<FluidStack, FluidStack>> entry : CrackingRecipes.cracking.entrySet()) {

			if(entry.getKey() == null || entry.getValue() == null) continue;

			ItemStack[] out = {
				icon(scale(entry.getValue().getKey())),
				icon(scale(entry.getValue().getValue())),
				null,
				null
			};

			arecipes.add(new TowerRecipe(crackingCatalysts, new FluidStack(entry.getKey(), CYCLE_INPUT), null, out, null));
		}
	}

	/** 流体图标；空气体（NONE）返回 null，由调用方替换成「没有东西！」 */
	private static ItemStack icon(FluidStack stack) {

		if(stack == null || stack.type == null || stack.type == com.hbm.inventory.fluid.Fluids.NONE) return null;

		return ItemFluidIcon.make(stack.type, stack.fill);
	}

	/**
	 * 能跑某项配方（要求 {@code need} 级）的所有催化剂。
	 *
	 * <p>等级高的兼容等级低的，所以返回的是 need 级及以上的列表；
	 * NEI 会把数组里的图标按 1 秒一个循环闪烁。不需要催化剂时返回 null。</p>
	 */
	private static Object catalystsFor(int need) {

		if(need <= 0) return null;

		List<ItemStack> list = new ArrayList<ItemStack>();

		if(need <= 1) list.add(new ItemStack(ModItems.catalytic_converter));
		if(need <= 2) list.add(new ItemStack(com.makentmgreatagain.init.ModItems.platinum_converter));
		if(need <= 3) list.add(new ItemStack(com.makentmgreatagain.init.ModItems.cmb_converter));

		return list.isEmpty() ? null : list.toArray(new ItemStack[list.size()]);
	}

	private static FluidStack scale(FluidStack stack) {

		if(stack == null || stack.type == null || stack.type == com.hbm.inventory.fluid.Fluids.NONE) return null;

		return new FluidStack(stack.type, stack.fill * CYCLE_FACTOR);
	}

	/* ---- 查询匹配 ---- */

	private static boolean isMachine(ItemStack stack) {
		return stack != null && stack.getItem() == net.minecraft.item.Item.getItemFromBlock(ModBlocks.machine_hybrid_catalytic_fraction_tower);
	}

	private static boolean isCatalyst(ItemStack stack) {

		if(stack == null) return false;

		net.minecraft.item.Item item = stack.getItem();

		return item == ModItems.catalytic_converter
			|| item == com.makentmgreatagain.init.ModItems.platinum_converter
			|| item == com.makentmgreatagain.init.ModItems.cmb_converter;
	}

	/** 流体图标对应的流体；不是流体图标返回 null */
	private static FluidType fluidTypeOf(ItemStack stack) {

		if(stack == null || stack.getItem() != ModItems.fluid_icon) return null;

		FluidType type = com.hbm.inventory.fluid.Fluids.fromID(stack.getItemDamage());
		return type == null || type == com.hbm.inventory.fluid.Fluids.NONE ? null : type;
	}

	private static boolean sameItem(ItemStack a, ItemStack b) {

		if(a == null || b == null) return false;
		if(a.getItem() != b.getItem()) return false;
		return !a.getHasSubtypes() || a.getItemDamage() == b.getItemDamage();
	}

	private static boolean sameFluid(FluidStack fluid, ItemStack stack) {

		FluidType type = fluidTypeOf(stack);
		return fluid != null && type != null && fluid.type == type;
	}

	/** 自定义配方是否产出这个物品/流体图标 */
	private static boolean produces(HybridFractionRecipes.Recipe recipe, ItemStack stack) {

		if(stack == null) return false;
		if(recipe.item != null && sameItem(recipe.item, stack)) return true;

		for(int i = 0; i < 4; i++) {
			if(sameFluid(recipe.out[i], stack)) return true;
		}

		return false;
	}

	/** 自定义配方是否吃这个物品/流体图标 */
	private static boolean consumes(HybridFractionRecipes.Recipe recipe, ItemStack stack) {
		return sameFluid(recipe.in1, stack) || sameFluid(recipe.in2, stack);
	}

	/** 原版分馏/裂化的一对产物里有没有该流体 */
	private static boolean containsFluid(Pair<FluidStack, FluidStack> pair, FluidType type) {

		if(pair == null || type == null) return false;

		FluidStack a = pair.getKey();
		FluidStack b = pair.getValue();

		return (a != null && a.type == type) || (b != null && b.type == type);
	}

	/** 按单个物品/流体图标筛配方：crafting=true 查产物，false 查原料 */
	private void buildMatching(ItemStack stack, boolean crafting) {

		arecipes.clear();
		if(stack == null) return;

		// 1) 本附属自定义配方
		for(HybridFractionRecipes.Recipe recipe : HybridFractionRecipes.RECIPES) {

			boolean match = crafting ? produces(recipe, stack) : consumes(recipe, stack);
			if(!match) continue;

			ItemStack[] out = {
				icon(recipe.out[0]), icon(recipe.out[1]), icon(recipe.out[2]), icon(recipe.out[3])
			};

			arecipes.add(new TowerRecipe(
				catalystsFor(HybridFractionRecipes.catalystTier(recipe.catalyst)),
				recipe.in1, recipe.in2, out, recipe.item));
		}

		FluidType type = fluidTypeOf(stack);
		if(type == null) return;

		// 2) 原版分馏表
		for(Map.Entry<FluidType, Pair<FluidStack, FluidStack>> entry : FractionRecipes.fractions.entrySet()) {

			if(entry.getKey() == null || entry.getValue() == null) continue;

			boolean match = crafting ? containsFluid(entry.getValue(), type) : entry.getKey() == type;
			if(!match) continue;

			ItemStack[] out = {
				icon(scale(entry.getValue().getKey())), icon(scale(entry.getValue().getValue())), null, null
			};

			arecipes.add(new TowerRecipe(catalystsFor(0), new FluidStack(entry.getKey(), CYCLE_INPUT), null, out, null));
		}

		// 3) 催化裂化
		Object crackingCatalysts = catalystsFor(1);

		for(Map.Entry<FluidType, Pair<FluidStack, FluidStack>> entry : CrackingRecipes.cracking.entrySet()) {

			if(entry.getKey() == null || entry.getValue() == null) continue;

			boolean match = crafting ? containsFluid(entry.getValue(), type) : entry.getKey() == type;
			if(!match) continue;

			ItemStack[] out = {
				icon(scale(entry.getValue().getKey())), icon(scale(entry.getValue().getValue())), null, null
			};

			arecipes.add(new TowerRecipe(crackingCatalysts, new FluidStack(entry.getKey(), CYCLE_INPUT), null, out, null));
		}
	}

	/* ---- NEI 入口 ---- */

	@Override
	public void loadCraftingRecipes(String outputId, Object... results) {
		if(KEY.equals(outputId)) {
			buildAll();
		} else if(results != null && results.length > 0 && results[0] instanceof ItemStack) {
			buildMatching((ItemStack) results[0], true);
		} else {
			super.loadCraftingRecipes(outputId, results);
		}
	}

	@Override
	public void loadCraftingRecipes(ItemStack result) {
		buildMatching(result, true);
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

		// 机器本体、催化剂：这台机器能跑的全部配方
		if(isMachine(ingredient) || isCatalyst(ingredient)) {
			buildAll();
			return;
		}

		// 进料（包括自定义配方和原版分馏/裂化）
		buildMatching(ingredient, false);
	}

	/* ---- 绘制 ---- */

	@Override
	public String getRecipeName() {
		return I18nUtil.resolveKey("nei.hybrid_fraction_tower.name");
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

		TowerRecipe rec = (TowerRecipe) this.arecipes.get(recipe);

		// 左侧输入槽
		for(PositionedStack pos : rec.inputs) {
			drawSlot(pos.relx, pos.rely);
		}

		// 中间：有催化剂时画圆角长竖框（上催化 + 中箭头 + 下机器，与大型催化化工厂一致）；无催化剂时画短竖框（上箭头 + 下机器）
		if(rec.catalyst != null) {
			drawTexturedModalRect(CENTER_X - 1, 7, 77, 87, 18, 50);
		} else {
			drawTexturedModalRect(CENTER_X - 1, 14, 59, 87, 18, 36);
		}

		// 右侧输出槽
		for(PositionedStack pos : rec.outputs) {
			drawSlot(pos.relx, pos.rely);
		}
	}

	private static void drawSlot(int x, int y) {
		drawTexturedModalRect(x - 1, y - 1, 5, 87, 18, 18);
	}
}
