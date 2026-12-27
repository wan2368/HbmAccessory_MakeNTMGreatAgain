package com.makentmgreatagain.recipes;

import com.hbm.blocks.generic.BlockNTMFlower.EnumFlowerType;
import com.hbm.inventory.FluidStack;
import com.hbm.inventory.RecipesCommon.AStack;
import com.hbm.inventory.RecipesCommon.ComparableStack;
import com.hbm.inventory.fluid.FluidType;
import com.hbm.inventory.fluid.Fluids;
import com.hbm.inventory.recipes.AssemblyMachineRecipes;
import com.hbm.inventory.recipes.ChemicalPlantRecipes;
import com.hbm.inventory.recipes.CrystallizerRecipes;
import com.hbm.inventory.recipes.LiquefactionRecipes;
import com.hbm.inventory.recipes.MixerRecipes;
import com.hbm.inventory.recipes.ShredderRecipes;
import com.hbm.inventory.recipes.loader.GenericRecipe;
import com.hbm.inventory.recipes.loader.GenericRecipes;
import com.hbm.items.ItemEnums.EnumPlantType;
import com.makentmgreatagain.MakeNTMGreatAgain;
import com.makentmgreatagain.blocks.BlockGiantHbmFlora;
import com.makentmgreatagain.compat.SpaceFloraCompat;
import com.makentmgreatagain.init.ModBlocks;
import com.makentmgreatagain.init.ModFluids;
import com.makentmgreatagain.init.ModItems;

import cpw.mods.fml.common.IFuelHandler;
import cpw.mods.fml.common.registry.GameRegistry;
import net.minecraft.block.Block;
import net.minecraft.init.Items;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;

/**
 * 金坷垃巨型 HBM 植物（大麻 / 芥子柳 / 毛地黄 / 烟草 / 颠茄）完整工业加工链：
 * <ul>
 *   <li><b>粉碎机（Shredder）</b>：11 种巨型茎干/叶簇/花冠随时拆回高倍原版 HBM 植株、柳叶、烟叶或毒粉；</li>
 *   <li><b>液化机（Liquefier）</b>：直接抽提浓缩乙醇、木油、生命液、经验液、沼气与胶体；</li>
 *   <li><b>结晶器 / 酸化器（Crystallizer）</b>：巨型芥子柳高倍浸镉、颠茄浓缩毒粉、发光花蕊醇提百草丸；</li>
 *   <li><b>化工厂 &amp; 大型催化化工厂（Chemical Plant）</b>：
 *       大麻无油制聚合物与生物燃料；芥子柳深土重金属富集浸出（主产镉 + 微量铅/锂/铜，严格不产金防永动机）；
 *       毛地黄花茎/紫铃瓣/发光花蕊批量生产治疗针、强效消辐宁与超级治疗针；
 *       烟草批量制烟与高产氨氮肥闭环；颠茄制抗毒针（阿托品药理）、毒针与光气毒气；</li>
 *   <li><b>炉子燃料（IFuelHandler）</b>：5 种巨型木质茎干提供 600~1200 tick 燃烧热值。</li>
 * </ul>
 */
public final class GiantFloraRecipes {

	private static boolean fuelRegistered = false;

	private GiantFloraRecipes() {}

	private static ItemStack stem(int meta, int count) {
		return new ItemStack(ModBlocks.giant_plant_stem, count, meta);
	}

	private static ItemStack canopy(int meta, int count) {
		return new ItemStack(ModBlocks.giant_plant_canopy, count, meta);
	}

	private static ComparableStack stemKey(int meta) {
		return new ComparableStack(ModBlocks.giant_plant_stem, 1, meta);
	}

	private static ComparableStack canopyKey(int meta) {
		return new ComparableStack(ModBlocks.giant_plant_canopy, 1, meta);
	}

	private static ComparableStack stemIn(int meta, int count) {
		return new ComparableStack(ModBlocks.giant_plant_stem, count, meta);
	}

	private static ComparableStack canopyIn(int meta, int count) {
		return new ComparableStack(ModBlocks.giant_plant_canopy, count, meta);
	}

	private static boolean ready() {
		return ModBlocks.giant_plant_stem != null && ModBlocks.giant_plant_canopy != null;
	}

	private static boolean has(GenericRecipes<?> holder, String name) {
		return holder != null && holder.recipeNameMap.containsKey(name);
	}

	private static FluidType safeFluid(FluidType ft) {
		return ft != null ? ft : Fluids.NONE;
	}

	// ==================== 1. 粉碎机（随时拆回高倍 HBM 原版植株/产物） ====================

	public static void addShredderRecipes() {
		if(!ready()) return;
		Block hbmFlower = com.hbm.blocks.ModBlocks.plant_flower;
		Item hbmPlantItem = com.hbm.items.ModItems.plant_item;
		if(hbmFlower == null || hbmPlantItem == null) return;

		// 大麻
		ShredderRecipes.setRecipe(stemKey(BlockGiantHbmFlora.STEM_HEMP),
				new ItemStack(hbmFlower, 6, EnumFlowerType.WEED.ordinal()));
		ShredderRecipes.setRecipe(canopyKey(BlockGiantHbmFlora.CANOPY_HEMP),
				new ItemStack(hbmFlower, 3, EnumFlowerType.WEED.ordinal()));

		// 芥子柳
		ShredderRecipes.setRecipe(stemKey(BlockGiantHbmFlora.STEM_WILLOW),
				new ItemStack(hbmPlantItem, 6, EnumPlantType.MUSTARDWILLOW.ordinal()));
		ShredderRecipes.setRecipe(canopyKey(BlockGiantHbmFlora.CANOPY_WILLOW),
				new ItemStack(hbmPlantItem, 3, EnumPlantType.MUSTARDWILLOW.ordinal()));

		// 毛地黄
		ShredderRecipes.setRecipe(stemKey(BlockGiantHbmFlora.STEM_FOXGLOVE),
				new ItemStack(hbmFlower, 5, EnumFlowerType.FOXGLOVE.ordinal()));
		ShredderRecipes.setRecipe(canopyKey(BlockGiantHbmFlora.CANOPY_FOXGLOVE_PETAL),
				new ItemStack(hbmFlower, 3, EnumFlowerType.FOXGLOVE.ordinal()));
		ShredderRecipes.setRecipe(canopyKey(BlockGiantHbmFlora.CANOPY_FOXGLOVE_STAMEN),
				new ItemStack(hbmFlower, 8, EnumFlowerType.FOXGLOVE.ordinal()));

		// 烟草
		ShredderRecipes.setRecipe(stemKey(BlockGiantHbmFlora.STEM_TOBACCO),
				new ItemStack(hbmFlower, 5, EnumFlowerType.TOBACCO.ordinal()));
		ShredderRecipes.setRecipe(canopyKey(BlockGiantHbmFlora.CANOPY_TOBACCO),
				new ItemStack(hbmPlantItem, 4, EnumPlantType.TOBACCO.ordinal()));

		// 颠茄
		ShredderRecipes.setRecipe(stemKey(BlockGiantHbmFlora.STEM_NIGHTSHADE),
				new ItemStack(hbmFlower, 5, EnumFlowerType.NIGHTSHADE.ordinal()));
		if(com.hbm.items.ModItems.powder_poison != null) {
			ShredderRecipes.setRecipe(canopyKey(BlockGiantHbmFlora.CANOPY_NIGHTSHADE),
					new ItemStack(com.hbm.items.ModItems.powder_poison, 3));
		}

		// 航天版巨型薄荷 → 高倍拆回薄荷叶
		if(SpaceFloraCompat.hasMint() && SpaceFloraCompat.getMintLeaves() != null) {
			ShredderRecipes.setRecipe(stemKey(BlockGiantHbmFlora.STEM_MINT),
					new ItemStack(SpaceFloraCompat.getMintLeaves(), 5));
			ShredderRecipes.setRecipe(canopyKey(BlockGiantHbmFlora.CANOPY_MINT),
					new ItemStack(SpaceFloraCompat.getMintLeaves(), 3));
		}

		// 巨型核子魔鬼椒 → 高倍拆回核子魔鬼椒
		if(ModItems.nuclear_chili != null) {
			ShredderRecipes.setRecipe(stemKey(BlockGiantHbmFlora.STEM_CHILI),
					new ItemStack(ModItems.nuclear_chili, 5));
			ShredderRecipes.setRecipe(canopyKey(BlockGiantHbmFlora.CANOPY_CHILI),
					new ItemStack(ModItems.nuclear_chili, 3));
		}

		ShredderRecipes.neiShredderRecipes = null;
	}

	// ==================== 2. 液化机（高浓缩流体直抽） ====================

	public static void addLiquefactionRecipes() {
		if(!ready() || LiquefactionRecipes.recipes == null) return;

		putLiquefy(stemKey(BlockGiantHbmFlora.STEM_HEMP),            new FluidStack(Fluids.ETHANOL, 600));
		putLiquefy(canopyKey(BlockGiantHbmFlora.CANOPY_HEMP),        new FluidStack(Fluids.ETHANOL, 300));
		putLiquefy(stemKey(BlockGiantHbmFlora.STEM_WILLOW),          new FluidStack(Fluids.WOODOIL, 400));
		putLiquefy(canopyKey(BlockGiantHbmFlora.CANOPY_WILLOW),      new FluidStack(Fluids.ETHANOL, 200));
		putLiquefy(stemKey(BlockGiantHbmFlora.STEM_FOXGLOVE),        new FluidStack(Fluids.SALIENT, 300));
		putLiquefy(canopyKey(BlockGiantHbmFlora.CANOPY_FOXGLOVE_PETAL),  new FluidStack(Fluids.SALIENT, 250));
		putLiquefy(canopyKey(BlockGiantHbmFlora.CANOPY_FOXGLOVE_STAMEN), new FluidStack(Fluids.XPJUICE, 800));
		putLiquefy(stemKey(BlockGiantHbmFlora.STEM_TOBACCO),         new FluidStack(Fluids.WOODOIL, 400));
		putLiquefy(canopyKey(BlockGiantHbmFlora.CANOPY_TOBACCO),     new FluidStack(Fluids.ETHANOL, 350));
		putLiquefy(stemKey(BlockGiantHbmFlora.STEM_NIGHTSHADE),      new FluidStack(Fluids.BIOGAS, 350));
		putLiquefy(canopyKey(BlockGiantHbmFlora.CANOPY_NIGHTSHADE),  new FluidStack(Fluids.COLLOID, 300));
		if(SpaceFloraCompat.hasMint()) {
			if(Fluids.CRYOGEL != null) {
				putLiquefy(stemKey(BlockGiantHbmFlora.STEM_MINT),    new FluidStack(Fluids.CRYOGEL, 250));
			}
			if(Fluids.COOLANT != null) {
				putLiquefy(canopyKey(BlockGiantHbmFlora.CANOPY_MINT), new FluidStack(Fluids.COOLANT, 400));
			}
		}
		// 巨型核子魔鬼椒 → 柴油 / 生物燃料
		if(Fluids.DIESEL != null) {
			putLiquefy(stemKey(BlockGiantHbmFlora.STEM_CHILI),   new FluidStack(Fluids.DIESEL, 300));
		}
		if(Fluids.BIOFUEL != null) {
			putLiquefy(canopyKey(BlockGiantHbmFlora.CANOPY_CHILI), new FluidStack(Fluids.BIOFUEL, 450));
		}
	}

	private static void putLiquefy(ComparableStack key, FluidStack out) {
		if(!LiquefactionRecipes.recipes.containsKey(key)) {
			LiquefactionRecipes.recipes.put(key, out);
		}
	}

	// ==================== 3. 结晶器 / 酸化器（高效浸镉 / 浓毒 / 草药浓缩） ====================

	public static void addCrystallizerRecipes() {
		if(!ready()) return;

		// 2×巨型芥子柳赤干 + 500 mB 高性能溶剂 → 3×镉粉
		if(com.hbm.items.ModItems.powder_cadmium != null) {
			CrystallizerRecipes.registerRecipe(
					stemKey(BlockGiantHbmFlora.STEM_WILLOW),
					new CrystallizerRecipes.CrystallizerRecipe(new ItemStack(com.hbm.items.ModItems.powder_cadmium, 3), 160).setReq(2),
					new FluidStack(Fluids.RADIOSOLVENT, 500));

			// 4×巨型芥子柳垂叶 + 500 mB 高性能溶剂 → 2×镉粉
			CrystallizerRecipes.registerRecipe(
					canopyKey(BlockGiantHbmFlora.CANOPY_WILLOW),
					new CrystallizerRecipes.CrystallizerRecipe(new ItemStack(com.hbm.items.ModItems.powder_cadmium, 2), 140).setReq(4),
					new FluidStack(Fluids.RADIOSOLVENT, 500));
		}

		// 2×巨型颠茄毒茎 + 500 mB 硫酸 → 6×毒粉
		if(com.hbm.items.ModItems.powder_poison != null) {
			CrystallizerRecipes.registerRecipe(
					stemKey(BlockGiantHbmFlora.STEM_NIGHTSHADE),
					new CrystallizerRecipes.CrystallizerRecipe(new ItemStack(com.hbm.items.ModItems.powder_poison, 6), 140).setReq(2),
					new FluidStack(Fluids.SULFURIC_ACID, 500));
		}

		// 1×巨型毛地黄花蕊 + 500 mB 乙醇 → 2×草药丸
		if(com.hbm.items.ModItems.pill_herbal != null) {
			CrystallizerRecipes.registerRecipe(
					canopyKey(BlockGiantHbmFlora.CANOPY_FOXGLOVE_STAMEN),
					new CrystallizerRecipes.CrystallizerRecipe(new ItemStack(com.hbm.items.ModItems.pill_herbal, 2), 120).setReq(1),
					new FluidStack(Fluids.ETHANOL, 500));
		}

		// 核子魔鬼椒 & 巨型魔鬼椒 → 结晶器提取辣椒素晶体
		if(ModItems.capsaicin_crystal != null && Fluids.ETHANOL != null) {
			if(ModItems.nuclear_chili != null) {
				CrystallizerRecipes.registerRecipe(
						new ComparableStack(ModItems.nuclear_chili),
						new CrystallizerRecipes.CrystallizerRecipe(new ItemStack(ModItems.capsaicin_crystal, 2), 120).setReq(4),
						new FluidStack(Fluids.ETHANOL, 500));
			}
			CrystallizerRecipes.registerRecipe(
					stemKey(BlockGiantHbmFlora.STEM_CHILI),
					new CrystallizerRecipes.CrystallizerRecipe(new ItemStack(ModItems.capsaicin_crystal, 5), 140).setReq(2),
					new FluidStack(Fluids.ETHANOL, 500));
			CrystallizerRecipes.registerRecipe(
					canopyKey(BlockGiantHbmFlora.CANOPY_CHILI),
					new CrystallizerRecipes.CrystallizerRecipe(new ItemStack(ModItems.capsaicin_crystal, 4), 140).setReq(4),
					new FluidStack(Fluids.ETHANOL, 500));
		}
	}

	// ==================== 3B. 工业搅拌机（辣椒素晶体提质柴油） ====================

	private static class ChiliMixerRecipe extends MixerRecipes.MixerRecipe {
		ChiliMixerRecipe(int output, int processTime) {
			super(output, processTime);
		}
	}

	public static void addMixerRecipes() {
		if(ModItems.capsaicin_crystal == null) return;
		if(Fluids.DIESEL == null || Fluids.ETHANOL == null || Fluids.DIESEL_REFORM == null) return;

		// 柴油 1,000 mB + 乙醇 500 mB + 辣椒素晶体 ×2 → 高十六烷值柴油 1,250 mB
		ChiliMixerRecipe r = new ChiliMixerRecipe(1250, 100);
		r.input1 = new FluidStack(Fluids.DIESEL, 1000);
		r.input2 = new FluidStack(Fluids.ETHANOL, 500);
		r.solidInput = new ComparableStack(ModItems.capsaicin_crystal, 2);

		MixerRecipes.MixerRecipe[] existing = MixerRecipes.getOutput(Fluids.DIESEL_REFORM);
		if(existing != null) {
			for(MixerRecipes.MixerRecipe cur : existing) {
				if(cur != null && cur.output == r.output
						&& sameFluid(cur.input1, r.input1)
						&& sameFluid(cur.input2, r.input2)
						&& sameSolid(cur.solidInput, r.solidInput)) {
					return;
				}
			}
			MixerRecipes.MixerRecipe[] merged = new MixerRecipes.MixerRecipe[existing.length + 1];
			System.arraycopy(existing, 0, merged, 0, existing.length);
			merged[existing.length] = r;
			MixerRecipes.register(Fluids.DIESEL_REFORM, merged);
		} else {
			MixerRecipes.register(Fluids.DIESEL_REFORM, r);
		}
	}

	private static boolean sameFluid(FluidStack a, FluidStack b) {
		if(a == null || b == null) return a == b;
		return a.type == b.type && a.fill == b.fill;
	}

	private static boolean sameSolid(AStack a, AStack b) {
		if(a == null || b == null) return a == b;
		return a.equals(b);
	}

	// ==================== 3C. 装配机（军工凝固汽油灌装） ====================

	public static void addAssemblyRecipes() {
		if(AssemblyMachineRecipes.INSTANCE == null) return;
		if(ModItems.capsaicin_crystal == null
				|| com.hbm.items.ModItems.canister_empty == null
				|| com.hbm.items.ModItems.canister_napalm == null
				|| Fluids.DIESEL == null) return;

		final String name = "makentmgreatagain.ass.capsaicin_napalm";
		if(has(AssemblyMachineRecipes.INSTANCE, name)) return;

		RecipeRegistrar.add(AssemblyMachineRecipes.INSTANCE, new GenericRecipe(name)
				.setup(100, 500L)
				.setIcon(com.hbm.items.ModItems.canister_napalm)
				.inputItems(
						new ComparableStack(ModItems.capsaicin_crystal, 2),
						new ComparableStack(com.hbm.items.ModItems.canister_empty, 1))
				.inputFluids(new FluidStack(Fluids.DIESEL, 500))
				.outputItems(new ItemStack(com.hbm.items.ModItems.canister_napalm, 1)));
	}

	// ==================== 3D. 工作台（核子红油辣酱 / 军用辣椒喷雾罐） ====================

	public static void addWorkbenchRecipes() {
		if(ModItems.nuclear_chili_sauce != null && ModItems.nuclear_chili != null && ModItems.capsaicin_crystal != null) {
			GameRegistry.addShapelessRecipe(new ItemStack(ModItems.nuclear_chili_sauce, 1),
					ModItems.nuclear_chili, ModItems.nuclear_chili, ModItems.nuclear_chili, ModItems.nuclear_chili,
					ModItems.capsaicin_crystal, Items.sugar, Items.glass_bottle);
		}
		if(ModItems.pepper_spray != null && ModItems.capsaicin_crystal != null
				&& com.hbm.items.ModItems.plate_steel != null) {
			GameRegistry.addShapedRecipe(new ItemStack(ModItems.pepper_spray, 1),
					" I ",
					"SCS",
					"CCC",
					'I', Items.iron_ingot,
					'S', com.hbm.items.ModItems.plate_steel,
					'C', ModItems.capsaicin_crystal);
		}
	}

	// ==================== 4. 化工厂（同步大型催化化工厂：五株独门高阶精炼线） ====================

	public static void addChemicalPlantRecipes() {
		if(!ready() || ChemicalPlantRecipes.INSTANCE == null) return;
		boolean addedAny = false;

		// 4.1 巨型大麻纤维茎 → 无油生物聚合物（塑料粉）+ 沼气
		if(com.hbm.items.ModItems.powder_polymer != null
				&& !has(ChemicalPlantRecipes.INSTANCE, "makentmgreatagain.chem.giant_hemp_polymer")) {
			RecipeRegistrar.add(ChemicalPlantRecipes.INSTANCE, new GenericRecipe("makentmgreatagain.chem.giant_hemp_polymer")
					.setupNamed(140, 450L)
					.setIcon(com.hbm.items.ModItems.powder_polymer)
					.inputItems(stemIn(BlockGiantHbmFlora.STEM_HEMP, 4))
					.inputFluids(
							new FluidStack(Fluids.ETHANOL, 500),
							new FluidStack(Fluids.SULFURIC_ACID, 500))
					.outputItems(new ItemStack(com.hbm.items.ModItems.powder_polymer, 6))
					.outputFluids(new FluidStack(Fluids.BIOGAS, 500)));
			addedAny = true;
		}

		// 4.2 巨型大麻叶簇 → 浓缩生物燃料 + 压缩生物质
		if(com.hbm.items.ModItems.biomass_compressed != null
				&& !has(ChemicalPlantRecipes.INSTANCE, "makentmgreatagain.chem.giant_hemp_biofuel")) {
			RecipeRegistrar.add(ChemicalPlantRecipes.INSTANCE, new GenericRecipe("makentmgreatagain.chem.giant_hemp_biofuel")
					.setupNamed(120, 350L)
					.setIcon(com.hbm.items.ModItems.biomass_compressed)
					.inputItems(canopyIn(BlockGiantHbmFlora.CANOPY_HEMP, 8))
					.inputFluids(new FluidStack(Fluids.ETHANOL, 500))
					.outputItems(new ItemStack(com.hbm.items.ModItems.biomass_compressed, 4))
					.outputFluids(new FluidStack(Fluids.BIOFUEL, 1500)));
			addedAny = true;
		}

		// 4.3 巨型芥子柳赤干 → 深土重金属富集浸出（主产 8 镉粉 + 2 铅粉 + 1 锂粉 + 1 铜粉，绝不产金防永动机）
		if(com.hbm.items.ModItems.powder_cadmium != null
				&& com.hbm.items.ModItems.powder_lead != null
				&& com.hbm.items.ModItems.powder_lithium != null
				&& com.hbm.items.ModItems.powder_copper != null
				&& !has(ChemicalPlantRecipes.INSTANCE, "makentmgreatagain.chem.giant_willow_leach")) {
			RecipeRegistrar.add(ChemicalPlantRecipes.INSTANCE, new GenericRecipe("makentmgreatagain.chem.giant_willow_leach")
					.setupNamed(180, 600L)
					.setIcon(com.hbm.items.ModItems.powder_cadmium)
					.inputItems(stemIn(BlockGiantHbmFlora.STEM_WILLOW, 4))
					.inputFluids(
							new FluidStack(Fluids.RADIOSOLVENT, 500),
							new FluidStack(Fluids.SULFURIC_ACID, 500))
					.outputItems(
							new ItemStack(com.hbm.items.ModItems.powder_cadmium, 8),
							new ItemStack(com.hbm.items.ModItems.powder_lead, 2),
							new ItemStack(com.hbm.items.ModItems.powder_lithium, 1),
							new ItemStack(com.hbm.items.ModItems.powder_copper, 1)));
			addedAny = true;
		}

		// 4.4 巨型芥子柳垂叶 → 高倍溶剂浸镉 + 铅粉 + 乙醇回收
		if(com.hbm.items.ModItems.powder_cadmium != null
				&& com.hbm.items.ModItems.powder_lead != null
				&& !has(ChemicalPlantRecipes.INSTANCE, "makentmgreatagain.chem.giant_willow_leaf_leach")) {
			RecipeRegistrar.add(ChemicalPlantRecipes.INSTANCE, new GenericRecipe("makentmgreatagain.chem.giant_willow_leaf_leach")
					.setupNamed(140, 450L)
					.setIcon(com.hbm.items.ModItems.powder_cadmium)
					.inputItems(canopyIn(BlockGiantHbmFlora.CANOPY_WILLOW, 8))
					.inputFluids(new FluidStack(Fluids.RADIOSOLVENT, 500))
					.outputItems(
							new ItemStack(com.hbm.items.ModItems.powder_cadmium, 6),
							new ItemStack(com.hbm.items.ModItems.powder_lead, 1))
					.outputFluids(new FluidStack(Fluids.ETHANOL, 500)));
			addedAny = true;
		}

		// 4.5 巨型毛地黄花茎 + 紫铃瓣 → 批量工业治疗针 + 草药丸
		if(com.hbm.items.ModItems.syringe_metal_empty != null
				&& com.hbm.items.ModItems.syringe_metal_stimpak != null
				&& com.hbm.items.ModItems.pill_herbal != null
				&& !has(ChemicalPlantRecipes.INSTANCE, "makentmgreatagain.chem.giant_foxglove_stimpak")) {
			RecipeRegistrar.add(ChemicalPlantRecipes.INSTANCE, new GenericRecipe("makentmgreatagain.chem.giant_foxglove_stimpak")
					.setup(120, 350L)
					.setIcon(com.hbm.items.ModItems.syringe_metal_stimpak)
					.inputItems(
							stemIn(BlockGiantHbmFlora.STEM_FOXGLOVE, 2),
							canopyIn(BlockGiantHbmFlora.CANOPY_FOXGLOVE_PETAL, 4),
							new ComparableStack(com.hbm.items.ModItems.syringe_metal_empty, 4))
					.inputFluids(new FluidStack(Fluids.ETHANOL, 500))
					.outputItems(
							new ItemStack(com.hbm.items.ModItems.syringe_metal_stimpak, 4),
							new ItemStack(com.hbm.items.ModItems.pill_herbal, 2)));
			addedAny = true;
		}

		// 4.6 巨型毛地黄发光花蕊 + 紫铃瓣 → 强效消辐宁倍增合成（2 消辐宁 → 4 强效消辐宁）
		if(com.hbm.items.ModItems.radaway != null
				&& com.hbm.items.ModItems.radaway_strong != null
				&& !has(ChemicalPlantRecipes.INSTANCE, "makentmgreatagain.chem.giant_foxglove_radaway_strong")) {
			RecipeRegistrar.add(ChemicalPlantRecipes.INSTANCE, new GenericRecipe("makentmgreatagain.chem.giant_foxglove_radaway_strong")
					.setup(140, 450L)
					.setIcon(com.hbm.items.ModItems.radaway_strong)
					.inputItems(
							canopyIn(BlockGiantHbmFlora.CANOPY_FOXGLOVE_STAMEN, 1),
							canopyIn(BlockGiantHbmFlora.CANOPY_FOXGLOVE_PETAL, 4),
							new ComparableStack(com.hbm.items.ModItems.radaway, 2))
					.inputFluids(new FluidStack(Fluids.WATER, 500))
					.outputItems(new ItemStack(com.hbm.items.ModItems.radaway_strong, 4)));
			addedAny = true;
		}

		// 4.7 巨型毛地黄发光花蕊 → 批量超级治疗针（2 治疗针 → 4 超级治疗针）
		if(com.hbm.items.ModItems.syringe_metal_stimpak != null
				&& com.hbm.items.ModItems.syringe_metal_super != null
				&& com.hbm.items.ModItems.plate_steel != null
				&& !has(ChemicalPlantRecipes.INSTANCE, "makentmgreatagain.chem.giant_foxglove_super_stimpak")) {
			RecipeRegistrar.add(ChemicalPlantRecipes.INSTANCE, new GenericRecipe("makentmgreatagain.chem.giant_foxglove_super_stimpak")
					.setup(160, 500L)
					.setIcon(com.hbm.items.ModItems.syringe_metal_super)
					.inputItems(
							canopyIn(BlockGiantHbmFlora.CANOPY_FOXGLOVE_STAMEN, 2),
							new ComparableStack(com.hbm.items.ModItems.syringe_metal_stimpak, 2),
							new ComparableStack(com.hbm.items.ModItems.plate_steel, 2))
					.inputFluids(new FluidStack(Fluids.SALIENT, 500))
					.outputItems(new ItemStack(com.hbm.items.ModItems.syringe_metal_super, 4)));
			addedAny = true;
		}

		// 4.8 巨型烟草阔叶 → 批量卷制 64 支核子香烟
		if(com.hbm.items.ModItems.cigarette != null
				&& com.hbm.items.ModItems.ingot_asbestos != null
				&& com.hbm.items.ModItems.nugget_polonium != null
				&& !has(ChemicalPlantRecipes.INSTANCE, "makentmgreatagain.chem.giant_tobacco_cigs")) {
			RecipeRegistrar.add(ChemicalPlantRecipes.INSTANCE, new GenericRecipe("makentmgreatagain.chem.giant_tobacco_cigs")
					.setup(100, 300L)
					.setIcon(com.hbm.items.ModItems.cigarette)
					.inputItems(
							canopyIn(BlockGiantHbmFlora.CANOPY_TOBACCO, 4),
							new ComparableStack(com.hbm.items.ModItems.ingot_asbestos, 1),
							new ComparableStack(com.hbm.items.ModItems.nugget_polonium, 1))
					.inputFluids(new FluidStack(Fluids.WOODOIL, 250))
					.outputItems(new ItemStack(com.hbm.items.ModItems.cigarette, 64)));
			addedAny = true;
		}

		// 4.9 巨型烟草主茎 → 化工氨氮肥回收 + 木油
		FluidType ammonia = safeFluid(ModFluids.AMMONIA != null ? ModFluids.AMMONIA.type : null);
		if(ammonia != Fluids.NONE
				&& com.hbm.items.ModItems.powder_fertilizer != null
				&& !has(ChemicalPlantRecipes.INSTANCE, "makentmgreatagain.chem.giant_tobacco_ammonia")) {
			RecipeRegistrar.add(ChemicalPlantRecipes.INSTANCE, new GenericRecipe("makentmgreatagain.chem.giant_tobacco_ammonia")
					.setupNamed(120, 350L)
					.setIcon(com.hbm.items.ModItems.powder_fertilizer)
					.inputItems(stemIn(BlockGiantHbmFlora.STEM_TOBACCO, 4))
					.inputFluids(new FluidStack(Fluids.WATER, 1000))
					.outputItems(new ItemStack(com.hbm.items.ModItems.powder_fertilizer, 6))
					.outputFluids(
							new FluidStack(ammonia, 1200),
							new FluidStack(Fluids.WOODOIL, 600)));
			addedAny = true;
		}

		// 4.10 巨型颠茄（阿托品药理）→ 批量解毒针 + 毒粉副产
		if(com.hbm.items.ModItems.syringe_empty != null
				&& com.hbm.items.ModItems.syringe_antidote != null
				&& com.hbm.items.ModItems.powder_poison != null
				&& !has(ChemicalPlantRecipes.INSTANCE, "makentmgreatagain.chem.giant_nightshade_antidote")) {
			RecipeRegistrar.add(ChemicalPlantRecipes.INSTANCE, new GenericRecipe("makentmgreatagain.chem.giant_nightshade_antidote")
					.setup(120, 350L)
					.setIcon(com.hbm.items.ModItems.syringe_antidote)
					.inputItems(
							stemIn(BlockGiantHbmFlora.STEM_NIGHTSHADE, 2),
							canopyIn(BlockGiantHbmFlora.CANOPY_NIGHTSHADE, 4),
							new ComparableStack(com.hbm.items.ModItems.syringe_empty, 6))
					.inputFluids(new FluidStack(Fluids.WATER, 500))
					.outputItems(
							new ItemStack(com.hbm.items.ModItems.syringe_antidote, 6),
							new ItemStack(com.hbm.items.ModItems.powder_poison, 2)));
			addedAny = true;
		}

		// 4.11 巨型颠茄毒花簇 → 光气毒剂（可用于毒气弹 / 化学喷射器）+ 毒粉
		if(Fluids.PHOSGENE != null && Fluids.CHLORINE != null
				&& com.hbm.items.ModItems.powder_poison != null
				&& !has(ChemicalPlantRecipes.INSTANCE, "makentmgreatagain.chem.giant_nightshade_phosgene")) {
			RecipeRegistrar.add(ChemicalPlantRecipes.INSTANCE, new GenericRecipe("makentmgreatagain.chem.giant_nightshade_phosgene")
					.setupNamed(140, 450L)
					.setIcon(com.hbm.items.ModItems.powder_poison)
					.inputItems(canopyIn(BlockGiantHbmFlora.CANOPY_NIGHTSHADE, 4))
					.inputFluids(
							new FluidStack(Fluids.CHLORINE, 500),
							new FluidStack(Fluids.ETHANOL, 250))
					.outputItems(new ItemStack(com.hbm.items.ModItems.powder_poison, 4))
					.outputFluids(new FluidStack(Fluids.PHOSGENE, 1000)));
			addedAny = true;
		}

		// 4.12 巨型颠茄毒花簇 → 批量剧毒注射器 + 毒粉
		if(com.hbm.items.ModItems.syringe_empty != null
				&& com.hbm.items.ModItems.syringe_poison != null
				&& com.hbm.items.ModItems.powder_poison != null
				&& !has(ChemicalPlantRecipes.INSTANCE, "makentmgreatagain.chem.giant_nightshade_poison_syringe")) {
			RecipeRegistrar.add(ChemicalPlantRecipes.INSTANCE, new GenericRecipe("makentmgreatagain.chem.giant_nightshade_poison_syringe")
					.setup(120, 350L)
					.setIcon(com.hbm.items.ModItems.syringe_poison)
					.inputItems(
							canopyIn(BlockGiantHbmFlora.CANOPY_NIGHTSHADE, 2),
							new ComparableStack(com.hbm.items.ModItems.syringe_empty, 4))
					.inputFluids(new FluidStack(Fluids.SULFURIC_ACID, 250))
					.outputItems(
							new ItemStack(com.hbm.items.ModItems.syringe_poison, 4),
							new ItemStack(com.hbm.items.ModItems.powder_poison, 4)));
			addedAny = true;
		}

		// 4.13 航天版巨型薄荷 → 蒸汽蒸馏提纯薄荷醇晶体 + 冷却液
		Item menthol = SpaceFloraCompat.getIngotMenthol();
		if(SpaceFloraCompat.hasMint() && menthol != null
				&& Fluids.STEAM != null && Fluids.COOLANT != null
				&& !has(ChemicalPlantRecipes.INSTANCE, "makentmgreatagain.chem.giant_mint_menthol")) {
			RecipeRegistrar.add(ChemicalPlantRecipes.INSTANCE, new GenericRecipe("makentmgreatagain.chem.giant_mint_menthol")
					.setupNamed(120, 400L)
					.setIcon(menthol)
					.inputItems(
							stemIn(BlockGiantHbmFlora.STEM_MINT, 2),
							canopyIn(BlockGiantHbmFlora.CANOPY_MINT, 4))
					.inputFluids(new FluidStack(Fluids.STEAM, 500))
					.outputItems(new ItemStack(menthol, 6))
					.outputFluids(new FluidStack(Fluids.COOLANT, 250)));
			addedAny = true;
		}

		// 4.14 核子魔鬼椒唯一化工厂配方：辣椒素热化制烈焰粉 + 红磷粉
		if(ModItems.capsaicin_crystal != null
				&& com.hbm.items.ModItems.sulfur != null
				&& com.hbm.items.ModItems.powder_coal != null
				&& com.hbm.items.ModItems.powder_fire != null
				&& Fluids.STEAM != null
				&& !has(ChemicalPlantRecipes.INSTANCE, "makentmgreatagain.chem.capsaicin_blaze")) {
			RecipeRegistrar.add(ChemicalPlantRecipes.INSTANCE, new GenericRecipe("makentmgreatagain.chem.capsaicin_blaze")
					.setupNamed(120, 400L)
					.setIcon(Items.blaze_powder)
					.inputItems(
							new ComparableStack(ModItems.capsaicin_crystal, 2),
							new ComparableStack(com.hbm.items.ModItems.sulfur, 2),
							new ComparableStack(com.hbm.items.ModItems.powder_coal, 2))
					.inputFluids(new FluidStack(Fluids.STEAM, 250))
					.outputItems(
							new ItemStack(Items.blaze_powder, 4),
							new ItemStack(com.hbm.items.ModItems.powder_fire, 1)));
			addedAny = true;
		}

		if(addedAny) {
			LargeChemicalFactoryRecipes.invalidate();
		}
	}

	// ==================== 5. 炉子燃料热值注册（仅注册一次） ====================

	public static void registerFuelHandler() {
		if(fuelRegistered || !ready()) return;
		fuelRegistered = true;

		final Item stemItem = Item.getItemFromBlock(ModBlocks.giant_plant_stem);
		final Item canopyItem = Item.getItemFromBlock(ModBlocks.giant_plant_canopy);

		GameRegistry.registerFuelHandler(new IFuelHandler() {
			@Override
			public int getBurnTime(ItemStack fuel) {
				if(fuel == null || fuel.getItem() == null) return 0;
				Item item = fuel.getItem();
				if(item == stemItem) {
					int meta = fuel.getItemDamage();
					if(meta == BlockGiantHbmFlora.STEM_WILLOW) return 1200;
					if(meta == BlockGiantHbmFlora.STEM_HEMP || meta == BlockGiantHbmFlora.STEM_TOBACCO) return 800;
					return 600;
				}
				if(item == canopyItem) {
					return 150;
				}
				return 0;
			}
		});
		MakeNTMGreatAgain.LOG.info("GiantFloraRecipes: registered fuel handler for giant HBM plant stems/canopies.");
	}
}
