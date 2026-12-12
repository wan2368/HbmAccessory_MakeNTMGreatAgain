package com.makentmgreatagain.europa;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Set;

import com.hbm.inventory.FluidStack;
import com.hbm.inventory.OreDictManager;
import com.hbm.inventory.RecipesCommon.AStack;
import com.hbm.inventory.RecipesCommon.ComparableStack;
import com.hbm.inventory.RecipesCommon.OreDictStack;
import com.hbm.inventory.fluid.FluidType;
import com.hbm.inventory.fluid.Fluids;
import com.hbm.inventory.recipes.ChemicalPlantRecipes;
import com.hbm.inventory.recipes.PressRecipes;
import com.hbm.inventory.recipes.ShredderRecipes;
import com.hbm.inventory.recipes.loader.GenericRecipe;
import com.hbm.inventory.recipes.loader.GenericRecipes;
import com.hbm.items.ItemEnums.EnumCokeType;
import com.hbm.items.ModItems;
import com.hbm.items.machine.ItemStamp.StampType;
import com.hbm.util.Tuple.Pair;
import com.makentmgreatagain.MakeNTMGreatAgain;
import com.makentmgreatagain.init.ModFluids;

import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;
import net.minecraftforge.oredict.OreDictionary;

/**
 * 「欧罗巴失联」存档绑定配方管理器（单人存档与多人服务器通用）：
 * <ul>
 *   <li>仅当当前存档在创建界面选用了 {@code europa_lost} 世界类型时才挂载本批无石油/无煤炭专属配方；</li>
 *   <li>切回普通存档、断开服务器或停服时立即完整卸载并恢复原配方表，保证普通存档零污染；</li>
 *   <li>包含：木炭粉碎出 5 小撮煤粉、煤焦/石油焦粉碎出煤粉、压石墨出钻石、生橡胶硫化、Eeloo大气冷捕集氟石粉、氢氟酸+石灰石/钙粉制氟石粉、木馏油/沼气前期制聚合物。</li>
 * </ul>
 */
public final class EuropaSaveRecipeController {

	private static final ItemStack SENTINEL_ABSENT = new ItemStack(Items.coal, 0, 0);

	private static volatile boolean active = false;
	private static boolean installed = false;

	/** 记录挂载粉碎机配方前的原始值，卸载时精准还原。 */
	private static final Map<ComparableStack, ItemStack> SHREDDER_BACKUP = new HashMap<ComparableStack, ItemStack>();
	/** 记录挂载的压机配方键，卸载时精准移除。 */
	private static final List<Pair<AStack, StampType>> ADDED_PRESS_KEYS = new ArrayList<Pair<AStack, StampType>>();
	/** 记录挂载的化工厂配方 ID，卸载时精准移除。 */
	private static final Set<String> ADDED_CHEM_IDS = new HashSet<String>();

	public static final String CHEM_BIORUBBER_VULCANIZE = "mnga.europa.chem.biorubber_vulcanize";
	public static final String CHEM_ACID_SILT_WASH      = "mnga.europa.chem.acid_silt_wash";
	public static final String CHEM_EELOO_AIR_CAPTURE   = "mnga.europa.chem.eeloo_air_capture";
	public static final String CHEM_EELOO_AIR_SI_S      = "mnga.europa.chem.eeloo_air_silicon_sulfur";
	public static final String CHEM_SIF4_SULFURIC       = "mnga.europa.chem.sif4_sulfuric";
	public static final String CHEM_HF_LIMESTONE        = "mnga.europa.chem.hf_limestone_fluorite";
	public static final String CHEM_HF_CALCIUM          = "mnga.europa.chem.hf_calcium_fluorite";
	public static final String CHEM_POLYMER_WOODOIL     = "mnga.europa.chem.polymer_woodoil";
	public static final String CHEM_POLYMER_BIOGAS      = "mnga.europa.chem.polymer_biogas";

	private EuropaSaveRecipeController() {}

	public static boolean isActive() {
		return active;
	}

	/** 启用或关闭欧罗巴存档专属配方（幂等安全，可由服务端世界加载、停服、客户端同步包与断连事件调用）。 */
	public static synchronized void setActive(boolean enable) {
		active = enable;
		if(enable) {
			if(!installed) {
				installAll();
			}
		} else {
			if(installed) {
				uninstallAll();
			}
		}
	}

	/** HBM 配方热重载 ({@code /ntmreload}) 后回调：若正处于欧罗巴存档，立即补挂专属配方。 */
	public static synchronized void onRecipesReloaded(String recipeClassName) {
		if(!active) {
			installed = false;
			SHREDDER_BACKUP.clear();
			ADDED_PRESS_KEYS.clear();
			ADDED_CHEM_IDS.clear();
			return;
		}
		if("ShredderRecipes".equals(recipeClassName)) {
			SHREDDER_BACKUP.clear();
			installShredderRecipes();
			installed = true;
		} else if("PressRecipes".equals(recipeClassName)) {
			ADDED_PRESS_KEYS.clear();
			installPressRecipes();
			installed = true;
		} else if("ChemicalPlantRecipes".equals(recipeClassName)) {
			ADDED_CHEM_IDS.clear();
			installChemRecipes();
			installed = true;
		}
	}

	private static void installAll() {
		installShredderRecipes();
		installPressRecipes();
		installChemRecipes();
		try { com.makentmgreatagain.recipes.LargeChemicalFactoryRecipes.invalidate(); } catch(Throwable ignored) {}
		installed = true;
		MakeNTMGreatAgain.LOG.info("[EuropaLost] Activated save-bound Europa exclusive recipes.");
	}

	private static void uninstallAll() {
		uninstallShredderRecipes();
		uninstallPressRecipes();
		uninstallChemRecipes();
		try { com.makentmgreatagain.recipes.LargeChemicalFactoryRecipes.invalidate(); } catch(Throwable ignored) {}
		installed = false;
		MakeNTMGreatAgain.LOG.info("[EuropaLost] Deactivated save-bound Europa exclusive recipes.");
	}

	// =========================================================================
	// 1. 粉碎机：木炭 → 5 小撮煤粉；煤焦 / 石油焦 → 煤粉（移除褐煤焦炭配方）
	// =========================================================================

	private static void installShredderRecipes() {
		if(ModItems.powder_coal_tiny != null) {
			ItemStack tinyCoal5 = new ItemStack(ModItems.powder_coal_tiny, 5);
			putShredderOverride(new ComparableStack(Items.coal, 1, 1), tinyCoal5); // 原版木炭
			for(String oreName : new String[] { "charcoal", "itemCharcoal", "coalCharcoal" }) {
				List<ItemStack> matches = OreDictionary.getOres(oreName);
				if(matches == null) continue;
				for(ItemStack s : matches) {
					if(s != null && s.getItem() != null) {
						putShredderOverride(new ComparableStack(s).makeSingular(), tinyCoal5);
					}
				}
			}
		}

		if(ModItems.powder_coal != null && ModItems.coke != null) {
			ItemStack coalDust = new ItemStack(ModItems.powder_coal, 1);
			putShredderOverride(new ComparableStack(ModItems.coke, 1, EnumCokeType.COAL.ordinal()), coalDust);
			putShredderOverride(new ComparableStack(ModItems.coke, 1, EnumCokeType.PETROLEUM.ordinal()), coalDust);
		}
		ShredderRecipes.neiShredderRecipes = null;
	}

	private static void putShredderOverride(ComparableStack key, ItemStack output) {
		if(!SHREDDER_BACKUP.containsKey(key)) {
			ItemStack prev = ShredderRecipes.shredderRecipes.get(key);
			SHREDDER_BACKUP.put(key, prev != null ? prev.copy() : SENTINEL_ABSENT);
		}
		ShredderRecipes.shredderRecipes.put(key, output.copy());
	}

	private static void uninstallShredderRecipes() {
		if(SHREDDER_BACKUP.isEmpty()) return;
		for(Map.Entry<ComparableStack, ItemStack> e : SHREDDER_BACKUP.entrySet()) {
			if(e.getValue() == SENTINEL_ABSENT) {
				ShredderRecipes.shredderRecipes.remove(e.getKey());
			} else {
				ShredderRecipes.shredderRecipes.put(e.getKey(), e.getValue());
			}
		}
		SHREDDER_BACKUP.clear();
		ShredderRecipes.neiShredderRecipes = null;
	}

	// =========================================================================
	// 2. 压机 (平板模具)：石墨块 → 钻石
	// =========================================================================

	private static void installPressRecipes() {
		if(com.hbm.blocks.ModBlocks.block_graphite == null) return;
		Pair<AStack, StampType> key = new Pair<AStack, StampType>(
				new ComparableStack(com.hbm.blocks.ModBlocks.block_graphite), StampType.FLAT);
		if(!PressRecipes.recipes.containsKey(key)) {
			PressRecipes.recipes.put(key, new ItemStack(Items.diamond, 1));
			ADDED_PRESS_KEYS.add(key);
		}
	}

	private static void uninstallPressRecipes() {
		if(ADDED_PRESS_KEYS.isEmpty()) return;
		for(int i = 0; i < ADDED_PRESS_KEYS.size(); i++) {
			PressRecipes.recipes.remove(ADDED_PRESS_KEYS.get(i));
		}
		ADDED_PRESS_KEYS.clear();
	}

	// =========================================================================
	// 3. 化工厂：生橡胶硫化 / Eeloo大气捕氟 / HF制氟石粉 / 木馏油&沼气制聚合物
	// =========================================================================

	private static void installChemRecipes() {
		ChemicalPlantRecipes inst = ChemicalPlantRecipes.INSTANCE;
		if(inst == null) return;

		FluidType eelooAir = (ModFluids.EELOO_AIR != null && ModFluids.EELOO_AIR.type != null)
				? ModFluids.EELOO_AIR.type : Fluids.NONE;
		FluidType sif4 = (ModFluids.SILICON_TETRAFLUORIDE != null && ModFluids.SILICON_TETRAFLUORIDE.type != null)
				? ModFluids.SILICON_TETRAFLUORIDE.type : Fluids.NONE;
		FluidType hf = (ModFluids.HYDROFLUORIC_ACID != null && ModFluids.HYDROFLUORIC_ACID.type != null)
				? ModFluids.HYDROFLUORIC_ACID.type : Fluids.NONE;

		// 3a. 乳胶硫化：2 乳胶锭 + 1 硫粉 + 500 mB 蒸汽 → 2 橡胶锭 + 5 mB 低压蒸汽（闭环水循环）
		if(ModItems.ingot_biorubber != null && ModItems.ingot_rubber != null) {
			registerChem(inst, CHEM_BIORUBBER_VULCANIZE, new GenericRecipe(CHEM_BIORUBBER_VULCANIZE)
					.setupNamed(80, 150)
					.setIcon(ModItems.ingot_rubber)
					.inputItems(
							new ComparableStack(ModItems.ingot_biorubber, 2),
							new OreDictStack(OreDictManager.S.dust(), 1))
					.inputFluids(new FluidStack(Fluids.STEAM, 500))
					.outputItems(new ItemStack(ModItems.ingot_rubber, 2))
					.outputFluids(new FluidStack(Fluids.SPENTSTEAM, 5)));
		}

		// 3a2. 酸蚀淤泥碱洗：1 酸蚀淤泥 + 500 mB 碱液 → 1000 mB 水 + 2 沙子
		if(com.makentmgreatagain.init.ModBlocks.acid_silt != null) {
			registerChem(inst, CHEM_ACID_SILT_WASH, new GenericRecipe(CHEM_ACID_SILT_WASH)
					.setupNamed(80, 150)
					.setIcon(net.minecraft.init.Blocks.sand)
					.inputItems(new ComparableStack(com.makentmgreatagain.init.ModBlocks.acid_silt, 1))
					.inputFluids(new FluidStack(Fluids.LYE, 500))
					.outputItems(new ItemStack(net.minecraft.init.Blocks.sand, 2))
					.outputFluids(new FluidStack(Fluids.WATER, 1_000)));
		}

		// 3b. Eeloo大气冷捕集：1000 mB Eeloo大气 + 500 mB 水 + 2 石灰石粉 → 1 氟石粉 + 1 钙粉 + 500 mB 二氧化碳
		if(eelooAir != Fluids.NONE && ModItems.fluorite != null && ModItems.powder_limestone != null && ModItems.powder_calcium != null) {
			registerChem(inst, CHEM_EELOO_AIR_CAPTURE, new GenericRecipe(CHEM_EELOO_AIR_CAPTURE)
					.setupNamed(100, 150)
					.setIcon(ModItems.fluorite)
					.inputItems(new ComparableStack(ModItems.powder_limestone, 2))
					.inputFluids(
							new FluidStack(eelooAir, 1_000),
							new FluidStack(Fluids.WATER, 500))
					.outputItems(
							new ItemStack(ModItems.fluorite, 1),
							new ItemStack(ModItems.powder_calcium, 1))
					.outputFluids(new FluidStack(Fluids.CARBONDIOXIDE, 500)));
		}

		// 3b1. Eeloo大气直提硅硫（低产直出线）：2000 mB Eeloo大气 → 1 硅晶 + 1 硫粉
		if(eelooAir != Fluids.NONE && ModItems.ingot_silicon != null && ModItems.sulfur != null) {
			registerChem(inst, CHEM_EELOO_AIR_SI_S, new GenericRecipe(CHEM_EELOO_AIR_SI_S)
					.setupNamed(160, 300)
					.setIcon(ModItems.ingot_silicon)
					.inputFluids(new FluidStack(eelooAir, 2_000))
					.outputItems(
							new ItemStack(ModItems.ingot_silicon, 1),
							new ItemStack(ModItems.sulfur, 1)));
		}

		// 3b2. 四氟化硅酸解：1000 mB 四氟化硅 + 1000 mB 硫酸 → 1600 mB 氢氟酸 + 4 硅晶
		if(sif4 != Fluids.NONE && hf != Fluids.NONE && ModItems.ingot_silicon != null) {
			registerChem(inst, CHEM_SIF4_SULFURIC, new GenericRecipe(CHEM_SIF4_SULFURIC)
					.setupNamed(100, 200)
					.setIcon(ModItems.ingot_silicon)
					.inputFluids(
							new FluidStack(sif4, 1_000),
							new FluidStack(Fluids.SULFURIC_ACID, 1_000))
					.outputItems(new ItemStack(ModItems.ingot_silicon, 4))
					.outputFluids(new FluidStack(hf, 1_600)));
		}

		// 3c. 氢氟酸 + 石灰石粉 → 氟石粉：2 石灰石粉 + 1000 mB 氢氟酸 → 2 氟石粉 + 500 mB 水 + 500 mB 二氧化碳
		if(hf != Fluids.NONE && ModItems.fluorite != null && ModItems.powder_limestone != null) {
			registerChem(inst, CHEM_HF_LIMESTONE, new GenericRecipe(CHEM_HF_LIMESTONE)
					.setupNamed(80, 150)
					.setIcon(ModItems.fluorite)
					.inputItems(new ComparableStack(ModItems.powder_limestone, 2))
					.inputFluids(new FluidStack(hf, 1_000))
					.outputItems(new ItemStack(ModItems.fluorite, 2))
					.outputFluids(
							new FluidStack(Fluids.WATER, 500),
							new FluidStack(Fluids.CARBONDIOXIDE, 500)));
		}

		// 3d. 氢氟酸 + 钙粉 → 氟石粉：2 钙粉 + 1000 mB 氢氟酸 → 2 氟石粉 + 500 mB 氢气
		if(hf != Fluids.NONE && ModItems.fluorite != null && ModItems.powder_calcium != null) {
			registerChem(inst, CHEM_HF_CALCIUM, new GenericRecipe(CHEM_HF_CALCIUM)
					.setupNamed(80, 150)
					.setIcon(ModItems.fluorite)
					.inputItems(new ComparableStack(ModItems.powder_calcium, 2))
					.inputFluids(new FluidStack(hf, 1_000))
					.outputItems(new ItemStack(ModItems.fluorite, 2))
					.outputFluids(new FluidStack(Fluids.HYDROGEN, 500)));
		}

		// 3e. 无石油前期聚合物 (木馏油线)：2 煤粉 + 1 氟石粉 + 1000 mB 木馏油 → 2 聚合物锭
		if(ModItems.ingot_polymer != null) {
			registerChem(inst, CHEM_POLYMER_WOODOIL, new GenericRecipe(CHEM_POLYMER_WOODOIL)
					.setupNamed(100, 150)
					.setIcon(ModItems.ingot_polymer)
					.inputItems(
							new OreDictStack(OreDictManager.COAL.dust(), 2),
							new OreDictStack(OreDictManager.F.dust(), 1))
					.inputFluids(new FluidStack(Fluids.WOODOIL, 1_000))
					.outputItems(new ItemStack(ModItems.ingot_polymer, 2)));

			// 3f. 无石油前期聚合物 (沼气线)：2 煤粉 + 1 氟石粉 + 1000 mB 沼气 → 2 聚合物锭
			registerChem(inst, CHEM_POLYMER_BIOGAS, new GenericRecipe(CHEM_POLYMER_BIOGAS)
					.setupNamed(100, 150)
					.setIcon(ModItems.ingot_polymer)
					.inputItems(
							new OreDictStack(OreDictManager.COAL.dust(), 2),
							new OreDictStack(OreDictManager.F.dust(), 1))
					.inputFluids(new FluidStack(Fluids.BIOGAS, 1_000))
					.outputItems(new ItemStack(ModItems.ingot_polymer, 2)));
		}
	}

	private static void registerChem(ChemicalPlantRecipes inst, String id, GenericRecipe rec) {
		if(inst.recipeNameMap.containsKey(id)) return;
		inst.register(rec);
		ADDED_CHEM_IDS.add(id);
	}

	private static void uninstallChemRecipes() {
		if(ADDED_CHEM_IDS.isEmpty()) return;
		ChemicalPlantRecipes inst = ChemicalPlantRecipes.INSTANCE;
		if(inst != null) {
			for(String id : ADDED_CHEM_IDS) {
				GenericRecipe removed = inst.recipeNameMap.remove(id);
				GenericRecipes.nameToRecipeGlobal.remove(id);
				if(removed != null) {
					inst.recipeOrderedList.remove(removed);
				}
			}
		}
		ADDED_CHEM_IDS.clear();
	}
}
