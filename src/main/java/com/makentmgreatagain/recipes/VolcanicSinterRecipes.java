package com.makentmgreatagain.recipes;

import com.hbm.inventory.FluidStack;
import com.hbm.inventory.RecipesCommon.ComparableStack;
import com.hbm.inventory.fluid.FluidType;
import com.hbm.inventory.fluid.Fluids;
import com.hbm.inventory.recipes.CentrifugeRecipes;
import com.hbm.inventory.recipes.ChemicalPlantRecipes;
import com.hbm.inventory.recipes.PyroOvenRecipes;
import com.hbm.inventory.recipes.ShredderRecipes;
import com.hbm.inventory.recipes.loader.GenericRecipe;
import com.hbm.inventory.recipes.loader.GenericRecipes;
import com.makentmgreatagain.MakeNTMGreatAgain;
import com.makentmgreatagain.init.ModBlocks;
import com.makentmgreatagain.init.ModFluids;
import com.makentmgreatagain.init.ModItems;

import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;

/**
 * 火山凝晶矿（不在地下生成，由欧罗巴火山口熔岩持续涌出并凝固结壳）三条湿法化工支线：
 * <ul>
 *   <li><b>L0 粉碎机</b>：1 火山凝晶矿 → 2 火山凝晶矿粉（禁止熔炉直烧）；</li>
 *   <li><b>支线 1 · 常规硫酸线</b>：1 火山凝晶矿粉酸浸 → 硅镁纤维滤饼（石棉粉/青金石粉/方钠石）+ 火山酸浸母液 → 萤钽共沉泥（萤石粉/纯钽铁矿/铌粉）；</li>
 *   <li><b>支线 2 · 硫酰氯（SO2Cl2）氯化挥发线</b>：1 火山凝晶矿粉无水线提取红磷粉 + 氯化铁 + 烈焰粉 + 二氧化硫；水封线提取白磷锭 + 氯化铁 + 烈焰粉 + 二氧化硫；</li>
 *   <li><b>支线 3 · 氟磺酸（HSO3F）超酸深度溶蚀线（大型催化化工厂独占，65 kTU）</b>：1 火山凝晶矿粉提取火山宝石 + 稀土镉富集泥（离心分选镉粉 + 钕/镧/铈稀土，不含钍）。</li>
 * </ul>
 */
public final class VolcanicSinterRecipes {

	private static final long POWER_LEACH = 500L;
	private static final long POWER_PRECIP = 700L;
	private static final long POWER_WASH = 450L;
	private static final long POWER_CHLORINATION = 750L;
	private static final long POWER_SUPERACID = 1_000L;
	private static final int HEAT_SUPERACID = 65_000;

	private VolcanicSinterRecipes() {}

	public static void addShredderRecipes() {
		boolean changed = false;
		if(ModBlocks.ore_volcanic_sinter != null && ModItems.powder_volcanic_sinter != null) {
			ShredderRecipes.setRecipe(ModBlocks.ore_volcanic_sinter, new ItemStack(ModItems.powder_volcanic_sinter, 2));
			changed = true;
		}
		// 硅酸盐钟乳柱粉碎：1 硅酸盐钟乳柱 → 2 石英粉
		if(ModBlocks.silicate_stalactite != null && com.hbm.items.ModItems.powder_quartz != null) {
			ShredderRecipes.setRecipe(ModBlocks.silicate_stalactite, new ItemStack(com.hbm.items.ModItems.powder_quartz, 2));
			changed = true;
		}
		// 星辉凝核矿基础粉碎：1 星辉凝核矿 → 1 星辉晶体（熔炉烧炼得 2 星辉锭）
		if(ModBlocks.ore_starmetal_nucleus != null && com.hbm.items.ModItems.crystal_starmetal != null) {
			ShredderRecipes.setRecipe(ModBlocks.ore_starmetal_nucleus, new ItemStack(com.hbm.items.ModItems.crystal_starmetal, 1));
			changed = true;
		}
		if(changed) {
			ShredderRecipes.neiShredderRecipes = null;
		}
	}

	public static void addChemicalPlantRecipes() {
		FluidType liquor = addonFluid(ModFluids.VOLCANIC_LEACH_LIQUOR);
		FluidType hf = addonFluid(ModFluids.HYDROFLUORIC_ACID);
		if(ModItems.powder_volcanic_sinter == null || ModItems.volcanic_fiber_cake == null
				|| ModItems.volcanic_glow_precipitate == null || liquor == Fluids.NONE) {
			return;
		}

		// L1. 硫酸酸浸：1 火山凝晶矿粉 + 500 硫酸 + 500 水 → 2 硅镁纤维滤饼 + 1000 火山酸浸母液
		if(!has(ChemicalPlantRecipes.INSTANCE, "makentmgreatagain.volcanic.leach_water")) {
			RecipeRegistrar.add(ChemicalPlantRecipes.INSTANCE, new GenericRecipe("makentmgreatagain.volcanic.leach_water")
					.setupNamed(160, POWER_LEACH)
					.setIcon(com.hbm.items.ModItems.fluid_icon, liquor.getID())
					.inputItems(new ComparableStack(ModItems.powder_volcanic_sinter, 1))
					.inputFluids(
							new FluidStack(Fluids.SULFURIC_ACID, 500),
							new FluidStack(Fluids.WATER, 500))
					.outputItems(new ItemStack(ModItems.volcanic_fiber_cake, 2))
					.outputFluids(new FluidStack(liquor, 1_000)));
		}

		// L2A. 纤维滤饼碱洗：2 硅镁纤维滤饼 + 500 碱液 → 4 石棉粉 + 2 青金石粉 + 1 方钠石
		if(com.hbm.items.ModItems.powder_asbestos != null && com.hbm.items.ModItems.powder_lapis != null
				&& com.hbm.items.ModItems.gem_sodalite != null
				&& !has(ChemicalPlantRecipes.INSTANCE, "makentmgreatagain.volcanic.fiber_wash")) {
			RecipeRegistrar.add(ChemicalPlantRecipes.INSTANCE, new GenericRecipe("makentmgreatagain.volcanic.fiber_wash")
					.setupNamed(120, POWER_WASH)
					.setIcon(com.hbm.items.ModItems.powder_asbestos)
					.inputItems(new ComparableStack(ModItems.volcanic_fiber_cake, 2))
					.inputFluids(new FluidStack(Fluids.LYE, 500))
					.outputItems(
							new ItemStack(com.hbm.items.ModItems.powder_asbestos, 4),
							new ItemStack(com.hbm.items.ModItems.powder_lapis, 2),
							new ItemStack(com.hbm.items.ModItems.gem_sodalite, 1)));
		}

		// L2B-1. 氟化共沉：2000 火山酸浸母液 + 500 氢氟酸 → 4 萤钽共沉泥
		if(hf != Fluids.NONE && !has(ChemicalPlantRecipes.INSTANCE, "makentmgreatagain.volcanic.precip_hf")) {
			RecipeRegistrar.add(ChemicalPlantRecipes.INSTANCE, new GenericRecipe("makentmgreatagain.volcanic.precip_hf")
					.setupNamed(180, POWER_PRECIP)
					.setIcon(ModItems.volcanic_glow_precipitate)
					.inputFluids(
							new FluidStack(liquor, 2_000),
							new FluidStack(hf, 500))
					.outputItems(new ItemStack(ModItems.volcanic_glow_precipitate, 4)));
		}

		// L2B-2. 碱液共沉（前期无 HF 替代线）：2000 火山酸浸母液 + 500 碱液 → 3 萤钽共沉泥
		if(!has(ChemicalPlantRecipes.INSTANCE, "makentmgreatagain.volcanic.precip_lye")) {
			RecipeRegistrar.add(ChemicalPlantRecipes.INSTANCE, new GenericRecipe("makentmgreatagain.volcanic.precip_lye")
					.setupNamed(180, POWER_PRECIP)
					.setIcon(ModItems.volcanic_glow_precipitate)
					.inputFluids(
							new FluidStack(liquor, 2_000),
							new FluidStack(Fluids.LYE, 500))
					.outputItems(new ItemStack(ModItems.volcanic_glow_precipitate, 3)));
		}

		// ==================== 支线 2：海水馏分 · 硫酰氯 (SO2Cl2) 氯化挥发线 ====================
		FluidType so2cl2 = addonFluid(ModFluids.SULFURYL_CHLORIDE);
		FluidType so2 = addonFluid(ModFluids.SULFUR_DIOXIDE);
		if(so2cl2 != Fluids.NONE && so2 != Fluids.NONE
				&& com.hbm.items.ModItems.powder_fire != null
				&& com.hbm.items.ModItems.powder_molysite != null) {
			// L2-Cl1. 无水硫酰氯氯化挥发：1 火山凝晶矿粉 + 1000 硫酰氯 → 3 红磷粉 + 2 氯化铁 + 2 烈焰粉 + 600 二氧化硫
			if(!has(ChemicalPlantRecipes.INSTANCE, "makentmgreatagain.volcanic.chlorination")) {
				RecipeRegistrar.add(ChemicalPlantRecipes.INSTANCE, new GenericRecipe("makentmgreatagain.volcanic.chlorination")
						.setupNamed(180, POWER_CHLORINATION)
						.setIcon(com.hbm.items.ModItems.powder_fire)
						.inputItems(new ComparableStack(ModItems.powder_volcanic_sinter, 1))
						.inputFluids(new FluidStack(so2cl2, 1_000))
						.outputItems(
								new ItemStack(com.hbm.items.ModItems.powder_fire, 3),
								new ItemStack(com.hbm.items.ModItems.powder_molysite, 2),
								new ItemStack(Items.blaze_powder, 2))
						.outputFluids(new FluidStack(so2, 600)));
			}

			// L2-Cl2. 硫酰氯水封提白磷：1 火山凝晶矿粉 + 1000 硫酰氯 + 500 水 → 2 白磷锭 + 2 氯化铁 + 1 烈焰粉 + 500 二氧化硫
			if(com.hbm.items.ModItems.ingot_phosphorus != null
					&& !has(ChemicalPlantRecipes.INSTANCE, "makentmgreatagain.volcanic.white_phosphorus")) {
				RecipeRegistrar.add(ChemicalPlantRecipes.INSTANCE, new GenericRecipe("makentmgreatagain.volcanic.white_phosphorus")
						.setupNamed(200, POWER_CHLORINATION)
						.setIcon(com.hbm.items.ModItems.ingot_phosphorus)
						.inputItems(new ComparableStack(ModItems.powder_volcanic_sinter, 1))
						.inputFluids(
								new FluidStack(so2cl2, 1_000),
								new FluidStack(Fluids.WATER, 500))
						.outputItems(
								new ItemStack(com.hbm.items.ModItems.ingot_phosphorus, 2),
								new ItemStack(com.hbm.items.ModItems.powder_molysite, 2),
								new ItemStack(Items.blaze_powder, 1))
						.outputFluids(new FluidStack(so2, 500)));
			}
		}

		// ==================== 支线 3：超酸 · 氟磺酸 (HSO3F) 深度溶蚀线（大型催化化工厂独占，65 kTU，不含钍） ====================
		FluidType hso3f = addonFluid(ModFluids.FLUOROSULFURIC_ACID);
		if(hso3f != Fluids.NONE && com.hbm.items.ModItems.gem_volcanic != null && ModItems.volcanic_rare_sludge != null) {
			String superacidId = "makentmgreatagain.volcanic.superacid_dissolve";
			if(!LargeChemicalFactoryRecipes.hasExclusive(superacidId)) {
				HeatChemicalRecipe superacid = new HeatChemicalRecipe(superacidId, HEAT_SUPERACID);
				superacid.setupNamed(220, POWER_SUPERACID)
						.setIcon(com.hbm.items.ModItems.gem_volcanic)
						.inputItems(new ComparableStack(ModItems.powder_volcanic_sinter, 1))
						.inputFluids(new FluidStack(hso3f, 1_000))
						.outputItems(
								new ItemStack(com.hbm.items.ModItems.gem_volcanic, 1),
								new ItemStack(ModItems.volcanic_rare_sludge, 2));
				LargeChemicalFactoryRecipes.registerExclusive(superacid);
				LargeChemicalFactoryRecipes.invalidate();
			}
		}
		// 星辉凝核矿超酸高温精炼（大型催化化工厂 65 kTU）：1 星辉凝核矿 + 500 mB 氟磺酸 → 2 星辉晶体 + 1 火山凝晶矿粉
		if(hso3f != Fluids.NONE && ModBlocks.ore_starmetal_nucleus != null
				&& com.hbm.items.ModItems.crystal_starmetal != null && ModItems.powder_volcanic_sinter != null) {
			String starmetalId = "makentmgreatagain.volcanic.starmetal_refine";
			if(!LargeChemicalFactoryRecipes.hasExclusive(starmetalId)) {
				HeatChemicalRecipe starmetal = new HeatChemicalRecipe(starmetalId, HEAT_SUPERACID);
				starmetal.setupNamed(200, POWER_SUPERACID)
						.setIcon(com.hbm.items.ModItems.crystal_starmetal)
						.inputItems(new ComparableStack(ModBlocks.ore_starmetal_nucleus, 1))
						.inputFluids(new FluidStack(hso3f, 500))
						.outputItems(
								new ItemStack(com.hbm.items.ModItems.crystal_starmetal, 2),
								new ItemStack(ModItems.powder_volcanic_sinter, 1));
				LargeChemicalFactoryRecipes.registerExclusive(starmetal);
				LargeChemicalFactoryRecipes.invalidate();
			}
		}

		// ==================== 酸蚀巨拱 · 硅酸盐钟乳柱化工厂硫酸酸解 ====================
		// 2 硅酸盐钟乳柱 + 500 硫酸 → 4 下界石英 + 2 硼砂 + 2 氟石粉
		if(ModBlocks.silicate_stalactite != null
				&& com.hbm.items.ModItems.powder_borax != null
				&& com.hbm.items.ModItems.fluorite != null
				&& !has(ChemicalPlantRecipes.INSTANCE, "makentmgreatagain.chem.silicate_stalactite")) {
			RecipeRegistrar.add(ChemicalPlantRecipes.INSTANCE, new GenericRecipe("makentmgreatagain.chem.silicate_stalactite")
					.setupNamed(120, 400L)
					.setIcon(Items.quartz)
					.inputItems(new ComparableStack(ModBlocks.silicate_stalactite, 2))
					.inputFluids(new FluidStack(Fluids.SULFURIC_ACID, 500))
					.outputItems(
							new ItemStack(Items.quartz, 4),
							new ItemStack(com.hbm.items.ModItems.powder_borax, 2),
							new ItemStack(com.hbm.items.ModItems.fluorite, 2)));
		}
	}

	public static void addCentrifugeRecipes() {
		if(ModItems.volcanic_glow_precipitate != null
				&& com.hbm.items.ModItems.powder_coltan != null
				&& com.hbm.items.ModItems.powder_niobium != null) {
			ComparableStack key = new ComparableStack(ModItems.volcanic_glow_precipitate);
			if(!CentrifugeRecipes.recipes.containsKey(key)) {
				CentrifugeRecipes.recipes.put(key, new ItemStack[] {
						new ItemStack(Items.glowstone_dust, 3),
						new ItemStack(com.hbm.items.ModItems.powder_coltan, 1),
						new ItemStack(com.hbm.items.ModItems.powder_niobium, 1)
				});
			}
		}

		// 稀土镉富集泥离心分选（不含钍）：1 稀土镉富集泥 → 1 镉粉 + 3 小撮钕粉 + 3 小撮镧粉 + 3 小撮铈粉
		if(ModItems.volcanic_rare_sludge != null
				&& com.hbm.items.ModItems.powder_cadmium != null
				&& com.hbm.items.ModItems.powder_neodymium_tiny != null
				&& com.hbm.items.ModItems.powder_lanthanium_tiny != null
				&& com.hbm.items.ModItems.powder_cerium_tiny != null) {
			ComparableStack rareKey = new ComparableStack(ModItems.volcanic_rare_sludge);
			if(!CentrifugeRecipes.recipes.containsKey(rareKey)) {
				CentrifugeRecipes.recipes.put(rareKey, new ItemStack[] {
						new ItemStack(com.hbm.items.ModItems.powder_cadmium, 1),
						new ItemStack(com.hbm.items.ModItems.powder_neodymium_tiny, 3),
						new ItemStack(com.hbm.items.ModItems.powder_lanthanium_tiny, 3),
						new ItemStack(com.hbm.items.ModItems.powder_cerium_tiny, 3)
				});
			}
		}

		// 硅酸盐钟乳柱离心分选：1 硅酸盐钟乳柱 → 2 石英粉 + 1 钙粉 + 2 小撮锂粉 + 2 小撮硼粉
		if(ModBlocks.silicate_stalactite != null
				&& com.hbm.items.ModItems.powder_quartz != null
				&& com.hbm.items.ModItems.powder_calcium != null
				&& com.hbm.items.ModItems.powder_lithium_tiny != null
				&& com.hbm.items.ModItems.powder_boron_tiny != null) {
			ComparableStack stalKey = new ComparableStack(ModBlocks.silicate_stalactite);
			if(!CentrifugeRecipes.recipes.containsKey(stalKey)) {
				CentrifugeRecipes.recipes.put(stalKey, new ItemStack[] {
						new ItemStack(com.hbm.items.ModItems.powder_quartz, 2),
						new ItemStack(com.hbm.items.ModItems.powder_calcium, 1),
						new ItemStack(com.hbm.items.ModItems.powder_lithium_tiny, 2),
						new ItemStack(com.hbm.items.ModItems.powder_boron_tiny, 2)
				});
			}
		}
	}

	public static void addPyroOvenRecipes() {
		// 硅镁纤维滤饼蒸汽解纤：4 硅镁纤维滤饼 + 1000 蒸汽 → 6 石棉粉 + 1000 水
		if(ModItems.volcanic_fiber_cake != null && com.hbm.items.ModItems.powder_asbestos != null
				&& !hasPyroInput(ModItems.volcanic_fiber_cake)) {
			PyroOvenRecipes.PyroOvenRecipe r = new PyroOvenRecipes.PyroOvenRecipe(180);
			com.makentmgreatagain.compat.HBMVersionCompat.pyroIn(r, new ComparableStack(ModItems.volcanic_fiber_cake, 4));
			com.makentmgreatagain.compat.HBMVersionCompat.pyroIn(r, new FluidStack(Fluids.STEAM, 1_000));
			r.out(new ItemStack(com.hbm.items.ModItems.powder_asbestos, 6))
					.out(new FluidStack(Fluids.WATER, 1_000));
			PyroOvenRecipes.recipes.add(r);
		}

		// 萤钽共沉泥氢还原高产萤石：4 萤钽共沉泥 + 1000 氢气 → 16 萤石粉 + 1000 蒸汽
		if(ModItems.volcanic_glow_precipitate != null && !hasPyroInput(ModItems.volcanic_glow_precipitate)) {
			PyroOvenRecipes.PyroOvenRecipe r = new PyroOvenRecipes.PyroOvenRecipe(220);
			com.makentmgreatagain.compat.HBMVersionCompat.pyroIn(r, new ComparableStack(ModItems.volcanic_glow_precipitate, 4));
			com.makentmgreatagain.compat.HBMVersionCompat.pyroIn(r, new FluidStack(Fluids.HYDROGEN, 1_000));
			r.out(new ItemStack(Items.glowstone_dust, 16))
					.out(new FluidStack(Fluids.STEAM, 1_000));
			PyroOvenRecipes.recipes.add(r);
		}
		MakeNTMGreatAgain.LOG.info("[火山凝晶矿] 湿法与热解闭环配方注入完成");
	}

	private static FluidType addonFluid(ModFluids.FluidDef def) {
		return (def != null && def.type != null) ? def.type : Fluids.NONE;
	}

	private static boolean has(GenericRecipes<?> table, String name) {
		return table != null && table.recipeNameMap != null && table.recipeNameMap.containsKey(name);
	}

	private static boolean hasPyroInput(net.minecraft.item.Item item) {
		for(PyroOvenRecipes.PyroOvenRecipe r : PyroOvenRecipes.recipes) {
			if(r.inputItem instanceof ComparableStack && ((ComparableStack) r.inputItem).item == item) {
				return true;
			}
		}
		return false;
	}
}
