package com.makentmgreatagain.compat.nei;

import static codechicken.lib.gui.GuiDraw.drawTexturedModalRect;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import com.hbm.blocks.generic.BlockNTMFlower.EnumFlowerType;
import com.hbm.lib.RefStrings;
import com.hbm.util.i18n.I18nUtil;
import com.makentmgreatagain.compat.SpaceFloraCompat;
import com.makentmgreatagain.init.ModItems;
import com.makentmgreatagain.tileentity.TileEntityIndustrialCultivationStation;

import codechicken.nei.NEIServerUtils;
import codechicken.nei.PositionedStack;
import codechicken.nei.recipe.TemplateRecipeHandler;
import net.minecraft.init.Blocks;
import net.minecraft.init.Items;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;

/**
 * 工业种植站的 NEI 配方页。
 *
 * <p>展示「一株作物种子 -> 一次自动收获的产出」：
 * <ul>
 * <li>机器图标居中（75, 31），背后是 HBM 标准竖箭头；</li>
 * <li>左边是作物槽里的种子（48, 24）；</li>
 * <li>右边是输出槽里的产物（102, 24）。</li>
 * </ul>
 *
 * <p>页面里不写字、也不注册 RecipeTransferRect：机器 GUI 上不要出现 NEI 的配方按钮。</p>
 *
 * <p>注意：下面的产出表必须与
 * {@code TileEntityIndustrialCultivationStation#computeHarvestDrops} 保持一致，
 * 那边改动时这里要同步。</p>
 */
public class IndustrialCultivationStationHandler extends TemplateRecipeHandler {

	public static final String KEY = "makentmgreatagain.industrial_cultivation_station";

	private static final int MACHINE_X = 75;
	private static final int MACHINE_Y = 31;
	private static final int ARROW_X = 74;
	private static final int ARROW_Y = 14;

	/** 一条配方：常规（1 种子 -> 1 产物）或金坷垃巨型催熟（种子 + 金坷垃 -> 1~3 产物） */
	private static final class CropRecipe {
		public final ItemStack[] inputs;
		public final ItemStack[] outputs;

		CropRecipe(ItemStack seed, ItemStack output) {
			this.inputs = new ItemStack[] { seed };
			this.outputs = new ItemStack[] { output };
		}

		CropRecipe(ItemStack[] inputs, ItemStack[] outputs) {
			this.inputs = inputs;
			this.outputs = outputs;
		}
	}

	public class CultivationCachedRecipe extends CachedRecipe {

		public final CropRecipe recipe;
		public final PositionedStack machine;
		public final PositionedStack[] inputs;
		public final PositionedStack[] outputs;

		public CultivationCachedRecipe(CropRecipe recipe) {
			this.recipe = recipe;
			this.machine = new PositionedStack(new ItemStack(com.makentmgreatagain.init.ModBlocks.industrial_cultivation_station), MACHINE_X, MACHINE_Y);

			int[][] inPos = getInputSlotPositions(recipe.inputs.length);
			this.inputs = new PositionedStack[recipe.inputs.length];
			for(int i = 0; i < recipe.inputs.length; i++) {
				this.inputs[i] = new PositionedStack(recipe.inputs[i].copy(), inPos[i][0], inPos[i][1]);
			}

			int[][] outPos = getOutputSlotPositions(recipe.outputs.length);
			this.outputs = new PositionedStack[recipe.outputs.length];
			for(int i = 0; i < recipe.outputs.length; i++) {
				this.outputs[i] = new PositionedStack(recipe.outputs[i].copy(), outPos[i][0], outPos[i][1]);
			}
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
			List<PositionedStack> other = new ArrayList<PositionedStack>(this.outputs.length + 1);
			other.addAll(Arrays.asList(this.outputs));
			other.add(this.machine);
			return other;
		}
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

	/* ---- 建表与查询 ---- */

	/**
	 * 工业种植站支持的作物表（常规种植 + 金坷垃巨型催熟）。
	 *
	 * <p>顺序与 {@code computeHarvestDrops} / {@code getJinkelaGiantBaseDrops} 一致，便于对照维护。</p>
	 */
	private static List<CropRecipe> baseRecipes() {
		List<CropRecipe> list = new ArrayList<CropRecipe>();

		// 1. 常规基础产出（不含肥料 / 二氧化碳加成）
		list.add(new CropRecipe(new ItemStack(Items.wheat_seeds), new ItemStack(Items.wheat, 2)));
		list.add(new CropRecipe(new ItemStack(Items.carrot), new ItemStack(Items.carrot, 3)));
		list.add(new CropRecipe(new ItemStack(Items.potato), new ItemStack(Items.potato, 3)));
		list.add(new CropRecipe(new ItemStack(Items.melon_seeds), new ItemStack(Items.melon, 4)));
		list.add(new CropRecipe(new ItemStack(Items.pumpkin_seeds), new ItemStack(Blocks.pumpkin, 1)));
		list.add(new CropRecipe(new ItemStack(Items.reeds), new ItemStack(Items.reeds, 3)));
		list.add(new CropRecipe(new ItemStack(Items.nether_wart), new ItemStack(Items.nether_wart, 3)));
		list.add(new CropRecipe(new ItemStack(Items.dye, 1, 3), new ItemStack(Items.dye, 3, 3)));	// 可可豆

		// 仙人掌与蘑菇
		list.add(new CropRecipe(new ItemStack(Blocks.cactus), new ItemStack(Blocks.cactus, 2)));
		list.add(new CropRecipe(new ItemStack(Blocks.brown_mushroom), new ItemStack(Blocks.brown_mushroom, 2)));
		list.add(new CropRecipe(new ItemStack(Blocks.red_mushroom), new ItemStack(Blocks.red_mushroom, 2)));

		// HBM 大麻（WEED）、毛地黄（FOXGLOVE）、烟草（TOBACCO）、颠茄（NIGHTSHADE）
		list.add(new CropRecipe(new ItemStack(com.hbm.blocks.ModBlocks.plant_flower, 1, EnumFlowerType.WEED.ordinal()),
				new ItemStack(com.hbm.blocks.ModBlocks.plant_flower, 2, EnumFlowerType.WEED.ordinal())));
		list.add(new CropRecipe(new ItemStack(com.hbm.blocks.ModBlocks.plant_flower, 1, EnumFlowerType.FOXGLOVE.ordinal()),
				new ItemStack(com.hbm.blocks.ModBlocks.plant_flower, 2, EnumFlowerType.FOXGLOVE.ordinal())));
		list.add(new CropRecipe(new ItemStack(com.hbm.blocks.ModBlocks.plant_flower, 1, EnumFlowerType.TOBACCO.ordinal()),
				new ItemStack(com.hbm.blocks.ModBlocks.plant_flower, 2, EnumFlowerType.TOBACCO.ordinal())));
		list.add(new CropRecipe(new ItemStack(com.hbm.blocks.ModBlocks.plant_flower, 1, EnumFlowerType.NIGHTSHADE.ordinal()),
				new ItemStack(com.hbm.blocks.ModBlocks.plant_flower, 2, EnumFlowerType.NIGHTSHADE.ordinal())));

		// 原版向日葵：一株只掉 1 个自身，不产种子
		list.add(new CropRecipe(new ItemStack(Blocks.double_plant, 1, 0), new ItemStack(Blocks.double_plant, 1, 0)));

		// 核子魔鬼椒（果实 & 野生丛）：常规产出核子魔鬼椒 ×3
		if(ModItems.nuclear_chili != null) {
			list.add(new CropRecipe(new ItemStack(ModItems.nuclear_chili, 1), new ItemStack(ModItems.nuclear_chili, 3)));
			if(com.makentmgreatagain.init.ModBlocks.wild_nuclear_chili != null) {
				list.add(new CropRecipe(
						new ItemStack(com.makentmgreatagain.init.ModBlocks.wild_nuclear_chili, 1),
						new ItemStack(ModItems.nuclear_chili, 3)));
			}
		}

		// 航天版薄荷（薄荷叶 & 野薄荷）：常规产出薄荷叶 ×3（原版环境自动跳过）
		if(SpaceFloraCompat.hasMint() && SpaceFloraCompat.getMintLeaves() != null) {
			Item mintLeaves = SpaceFloraCompat.getMintLeaves();
			list.add(new CropRecipe(new ItemStack(mintLeaves, 1), new ItemStack(mintLeaves, 3)));
			int mintMeta = SpaceFloraCompat.getMintFlowerMeta();
			if(mintMeta >= 0) {
				list.add(new CropRecipe(
						new ItemStack(com.hbm.blocks.ModBlocks.plant_flower, 1, mintMeta),
						new ItemStack(mintLeaves, 3)));
			}
		}

		// 2. 金坷垃巨型催熟产出（直接复用 TileEntityIndustrialCultivationStation#getJinkelaGiantBaseDrops 保证严格同步）
		if(ModItems.jinkela != null) {
			List<ItemStack> giantSeeds = new ArrayList<ItemStack>(Arrays.asList(
				new ItemStack(com.hbm.blocks.ModBlocks.plant_flower, 1, EnumFlowerType.WEED.ordinal()),
				new ItemStack(com.hbm.blocks.ModBlocks.plant_flower, 1, EnumFlowerType.FOXGLOVE.ordinal()),
				new ItemStack(com.hbm.blocks.ModBlocks.plant_flower, 1, EnumFlowerType.TOBACCO.ordinal()),
				new ItemStack(com.hbm.blocks.ModBlocks.plant_flower, 1, EnumFlowerType.NIGHTSHADE.ordinal()),
				new ItemStack(Blocks.red_mushroom),
				new ItemStack(Blocks.brown_mushroom),
				new ItemStack(Items.reeds),
				new ItemStack(Blocks.cactus),
				new ItemStack(Items.melon_seeds),
				new ItemStack(Items.pumpkin_seeds)
			));
			if(ModItems.nuclear_chili != null) {
				giantSeeds.add(new ItemStack(ModItems.nuclear_chili, 1));
				if(com.makentmgreatagain.init.ModBlocks.wild_nuclear_chili != null) {
					giantSeeds.add(new ItemStack(com.makentmgreatagain.init.ModBlocks.wild_nuclear_chili, 1));
				}
			}
			if(SpaceFloraCompat.hasMint() && SpaceFloraCompat.getMintLeaves() != null) {
				giantSeeds.add(new ItemStack(SpaceFloraCompat.getMintLeaves(), 1));
				int mintMeta = SpaceFloraCompat.getMintFlowerMeta();
				if(mintMeta >= 0) {
					giantSeeds.add(new ItemStack(com.hbm.blocks.ModBlocks.plant_flower, 1, mintMeta));
				}
			}
			ItemStack jinkela = new ItemStack(ModItems.jinkela, 1);
			for(ItemStack seed : giantSeeds) {
				List<ItemStack> drops = TileEntityIndustrialCultivationStation.getJinkelaGiantBaseDrops(seed);
				if(drops != null && !drops.isEmpty()) {
					list.add(new CropRecipe(
							new ItemStack[] { seed, jinkela.copy() },
							drops.toArray(new ItemStack[drops.size()])));
				}
			}
		}

		return list;
	}

	private void buildAll() {
		arecipes.clear();
		for(CropRecipe recipe : baseRecipes()) {
			arecipes.add(new CultivationCachedRecipe(recipe));
		}
	}

	private void buildByOutput(ItemStack result) {
		arecipes.clear();
		if(result == null) return;

		if(isMachine(result)) {
			buildAll();
			return;
		}

		for(CropRecipe recipe : baseRecipes()) {
			for(ItemStack out : recipe.outputs) {
				if(NEIServerUtils.areStacksSameTypeCrafting(out, result)) {
					arecipes.add(new CultivationCachedRecipe(recipe));
					break;
				}
			}
		}
	}

	private void buildByInput(ItemStack ingredient) {
		arecipes.clear();
		if(ingredient == null) return;

		if(isMachine(ingredient)) {
			buildAll();
			return;
		}

		for(CropRecipe recipe : baseRecipes()) {
			for(ItemStack in : recipe.inputs) {
				if(NEIServerUtils.areStacksSameTypeCrafting(in, ingredient)) {
					arecipes.add(new CultivationCachedRecipe(recipe));
					break;
				}
			}
		}
	}

	private static boolean isMachine(ItemStack stack) {
		return stack != null && stack.getItem() == Item.getItemFromBlock(com.makentmgreatagain.init.ModBlocks.industrial_cultivation_station);
	}

	/* ---- NEI 回调 ---- */

	@Override
	public void loadCraftingRecipes(String outputId, Object... results) {
		if(KEY.equals(outputId)) {
			buildAll();
		} else {
			super.loadCraftingRecipes(outputId, results);
		}
	}

	@Override
	public void loadCraftingRecipes(ItemStack result) {
		buildByOutput(result);
	}

	@Override
	public void loadUsageRecipes(String inputId, Object... ingredients) {
		if(KEY.equals(inputId)) {
			buildAll();
		} else {
			super.loadUsageRecipes(inputId, ingredients);
		}
	}

	@Override
	public void loadUsageRecipes(ItemStack ingredient) {
		buildByInput(ingredient);
	}

	/* ---- 渲染 ---- */

	@Override
	public String getRecipeName() {
		return I18nUtil.resolveKey("nei.industrial_cultivation_station.name");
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
	public int recipiesPerPage() {
		return 2;
	}

	@Override
	public void drawBackground(int recipe) {
		super.drawBackground(recipe);

		CultivationCachedRecipe rec = (CultivationCachedRecipe) arecipes.get(recipe);

		for(PositionedStack in : rec.inputs) {
			drawSlot(in.relx, in.rely);
		}
		for(PositionedStack out : rec.outputs) {
			drawSlot(out.relx, out.rely);
		}
		drawSlot(MACHINE_X, MACHINE_Y);

		// HBM 标准竖向向下箭头
		drawTexturedModalRect(ARROW_X, ARROW_Y, 59, 87, 18, 36);
	}

	private static void drawSlot(int x, int y) {
		drawTexturedModalRect(x - 1, y - 1, 5, 87, 18, 18);
	}
}
