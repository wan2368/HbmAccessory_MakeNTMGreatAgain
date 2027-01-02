package com.makentmgreatagain.corebound;

import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Set;

import com.hbm.inventory.FluidStack;
import com.hbm.inventory.RecipesCommon.AStack;
import com.hbm.inventory.RecipesCommon.ComparableStack;
import com.hbm.inventory.fluid.FluidType;
import com.hbm.inventory.fluid.Fluids;
import com.hbm.inventory.material.MaterialShapes;
import com.hbm.inventory.material.Mats;
import com.hbm.inventory.material.Mats.MaterialStack;
import com.hbm.inventory.recipes.ArcFurnaceRecipes;
import com.hbm.inventory.recipes.ArcFurnaceRecipes.ArcFurnaceRecipe;
import com.hbm.inventory.recipes.AssemblyMachineRecipes;
import com.hbm.inventory.recipes.BlastFurnaceRecipesNT;
import com.hbm.inventory.recipes.CentrifugeRecipes;
import com.hbm.inventory.recipes.ChemicalPlantRecipes;
import com.hbm.inventory.recipes.CombinationRecipes;
import com.hbm.inventory.recipes.CrystallizerRecipes;
import com.hbm.inventory.recipes.FractionRecipes;
import com.hbm.inventory.recipes.GenericRecipeNoPower;
import com.hbm.inventory.recipes.HydrotreatingRecipes;
import com.hbm.inventory.recipes.LiquefactionRecipes;
import com.hbm.inventory.recipes.MixerRecipes;
import com.hbm.inventory.recipes.PrecAssRecipes;
import com.hbm.inventory.recipes.PressRecipes;
import com.hbm.inventory.recipes.PyroOvenRecipes;
import com.hbm.inventory.recipes.PyroOvenRecipes.PyroOvenRecipe;
import com.hbm.inventory.recipes.ReformingRecipes;
import com.hbm.inventory.recipes.RockMillRecipes;
import com.hbm.inventory.recipes.SILEXRecipes;
import com.hbm.inventory.recipes.SILEXRecipes.SILEXRecipe;
import com.hbm.inventory.recipes.ShredderRecipes;
import com.hbm.inventory.recipes.SolidificationRecipes;
import com.hbm.inventory.recipes.anvil.AnvilRecipes;
import com.hbm.inventory.recipes.anvil.AnvilRecipes.AnvilConstructionRecipe;
import com.hbm.inventory.recipes.anvil.AnvilRecipes.AnvilOutput;
import com.hbm.inventory.recipes.anvil.AnvilRecipes.OverlayType;
import com.hbm.inventory.recipes.loader.GenericRecipe;
import com.hbm.inventory.recipes.loader.GenericRecipes;
import com.hbm.inventory.recipes.loader.GenericRecipes.ChanceOutput;
import com.hbm.inventory.recipes.loader.GenericRecipes.ChanceOutputMulti;
import com.hbm.items.ItemEnums.EnumCokeType;
import com.hbm.items.ModItems;
import com.hbm.items.machine.ItemCircuit.EnumCircuitType;
import com.hbm.items.machine.ItemFELCrystal.EnumWavelengths;
import com.hbm.items.machine.ItemStamp.StampType;
import com.hbm.util.Tuple.Pair;
import com.hbm.util.Tuple.Triplet;
import com.makentmgreatagain.MakeNTMGreatAgain;
import com.makentmgreatagain.europa.ItemEuropaPLSS;
import com.makentmgreatagain.init.ModFluids;
import com.makentmgreatagain.recipes.AcidOreWasherRecipes;
import com.makentmgreatagain.recipes.HeatChemicalRecipe;
import com.makentmgreatagain.recipes.LargeCentrifugeRecipes;
import com.makentmgreatagain.recipes.LargeChemicalFactoryRecipes;
import com.makentmgreatagain.recipes.UndergroundDrillRecipes;

import net.minecraft.block.Block;
import net.minecraft.init.Blocks;
import net.minecraft.init.Items;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.crafting.CraftingManager;
import net.minecraft.item.crafting.FurnaceRecipes;
import net.minecraft.item.crafting.IRecipe;
import net.minecraftforge.oredict.OreDictionary;
import net.minecraftforge.oredict.ShapedOreRecipe;
import net.minecraftforge.oredict.ShapelessOreRecipe;

/**
 * 「地心失联：落日七号（Corebound）」存档级专属配方与机制隔离控制器（Phase 1 → Tier 2 做出 {@code Desh锭}）。
 *
 * <p>隔离铁律：
 * <ul>
 *   <li>默认严格关闭（{@code active = false}），普通单人档、普通多人服、欧罗巴存档与航天版存档零加载、零修改、零残留；</li>
 *   <li>仅在服务端加载 {@code corebound} 世界类型存档（或客户端收到服务端权威同步包）时激活；</li>
 *   <li>在停服（{@code FMLServerStoppedEvent}）、客户端断连（{@code ClientDisconnectionFromServerEvent}）或切入非落日七号存档时立即彻底卸载还原并刷新 NEI。</li>
 * </ul></p>
 */
public final class CoreboundSaveRecipeController {

	private static final ItemStack SENTINEL_ITEM_ABSENT = new ItemStack(Items.coal, 0, 0);
	private static final FluidStack SENTINEL_FLUID_ABSENT = new FluidStack(Fluids.NONE, 0);
	private static final ItemStack[] SENTINEL_CENTRIFUGE_ABSENT = new ItemStack[0];
	private static final Pair<ItemStack, FluidStack> SENTINEL_COMBO_ABSENT = new Pair<ItemStack, FluidStack>(null, null);
	private static final Pair<FluidStack, FluidStack> SENTINEL_FRACTION_ABSENT = new Pair<FluidStack, FluidStack>(null, null);
	private static final Triplet<FluidStack, FluidStack, FluidStack> SENTINEL_TRIPLET_ABSENT =
			new Triplet<FluidStack, FluidStack, FluidStack>(null, null, null);
	private static final Pair<Integer, ItemStack> SENTINEL_SOLID_ABSENT =
			new Pair<Integer, ItemStack>(Integer.valueOf(0), null);
	private static final SILEXRecipe SENTINEL_SILEX_ABSENT = new SILEXRecipe(0, 1, EnumWavelengths.VISIBLE);

	private static volatile boolean active = false;
	private static boolean installed = false;
	private static boolean vanillaRecipesInstalled = false;

	private static final class HiddenAnvilEntry {
		final int originalIndex;
		final AnvilConstructionRecipe recipe;

		HiddenAnvilEntry(int originalIndex, AnvilConstructionRecipe recipe) {
			this.originalIndex = originalIndex;
			this.recipe = recipe;
		}
	}

	private static final List<IRecipe> ADDED_CRAFTING = new ArrayList<IRecipe>();
	private static final List<IRecipe> HIDDEN_CRAFTING_INTAKES = new ArrayList<IRecipe>();
	private static final List<IRecipe> HIDDEN_CRAFTING_ROCKETS = new ArrayList<IRecipe>();
	private static final Set<String> RELOADED_IN_CURRENT_INIT = new HashSet<String>();
	private static final List<AnvilConstructionRecipe> ADDED_ANVIL = new ArrayList<AnvilConstructionRecipe>();
	private static final List<HiddenAnvilEntry> HIDDEN_ANVIL = new ArrayList<HiddenAnvilEntry>();
	private static final List<GenericRecipe> HIDDEN_ASSEMBLY = new ArrayList<GenericRecipe>();
	private static final Set<String> ADDED_ASSEMBLY_IDS = new HashSet<String>();
	private static final List<GenericRecipe> HIDDEN_PRECASS = new ArrayList<GenericRecipe>();
	private static final List<ItemStack> ADDED_SMELTING = new ArrayList<ItemStack>();
	private static final Map<ComparableStack, ItemStack> SHREDDER_BACKUP = new HashMap<ComparableStack, ItemStack>();
	private static final Set<String> ADDED_ROCKMILL_IDS = new HashSet<String>();
	private static final Map<Object, Pair<ItemStack, FluidStack>> COMBINATION_BACKUP = new HashMap<Object, Pair<ItemStack, FluidStack>>();
	private static final Map<FluidType, Pair<FluidStack, FluidStack>> FRACTION_BACKUP = new HashMap<FluidType, Pair<FluidStack, FluidStack>>();
	private static final Map<FluidType, List<MixerRecipes.MixerRecipe>> ADDED_MIXER = new HashMap<FluidType, List<MixerRecipes.MixerRecipe>>();
	private static final Map<Object, FluidStack> LIQUEFACTION_BACKUP = new HashMap<Object, FluidStack>();
	private static final Set<String> ADDED_BLAST_IDS = new HashSet<String>();
	private static final Set<String> ADDED_CHEM_IDS = new HashSet<String>();
	private static final Set<String> ADDED_LARGE_CHEM_IDS = new HashSet<String>();
	private static final List<GenericRecipe> HIDDEN_CHEM = new ArrayList<GenericRecipe>();
	private static final Map<AStack, ItemStack[]> CENTRIFUGE_BACKUP = new HashMap<AStack, ItemStack[]>();
	private static final List<Pair<AStack, FluidType>> ADDED_CRYSTALLIZER_KEYS = new ArrayList<Pair<AStack, FluidType>>();
	private static final Map<FluidType, Triplet<FluidStack, FluidStack, FluidStack>> REFORMING_BACKUP =
			new HashMap<FluidType, Triplet<FluidStack, FluidStack, FluidStack>>();
	private static final Map<FluidType, Triplet<FluidStack, FluidStack, FluidStack>> HYDROTREATING_BACKUP =
			new HashMap<FluidType, Triplet<FluidStack, FluidStack, FluidStack>>();
	private static final Map<FluidType, Pair<Integer, ItemStack>> SOLIDIFICATION_BACKUP =
			new HashMap<FluidType, Pair<Integer, ItemStack>>();
	private static final List<Pair<AStack, ArcFurnaceRecipe>> ADDED_ARC_FURNACE =
			new ArrayList<Pair<AStack, ArcFurnaceRecipe>>();
	private static final List<ComparableStack> ADDED_ARC_SOLID_KEYS = new ArrayList<ComparableStack>();
	private static final List<ComparableStack> ADDED_ARC_LIQUID_KEYS = new ArrayList<ComparableStack>();
	private static final List<PyroOvenRecipe> ADDED_PYRO_OVEN = new ArrayList<PyroOvenRecipe>();
	private static final Map<Object, SILEXRecipe> SILEX_BACKUP = new HashMap<Object, SILEXRecipe>();
	private static final Map<Pair<AStack, StampType>, ItemStack> PRESS_BACKUP =
			new HashMap<Pair<AStack, StampType>, ItemStack>();

	private CoreboundSaveRecipeController() {}

	/** 当前活跃存档是否处于「落日七号」专属隔离模式。 */
	public static boolean isActive() {
		return active;
	}

	/** 幂等启用或彻底卸载「落日七号」存档专属配方层。 */
	public static synchronized void setActive(boolean enable) {
		active = enable;
		RELOADED_IN_CURRENT_INIT.clear();
		boolean changed = false;
		if(enable) {
			// 先联动卸载航天版下默认挂载的欧罗巴 Tier 2 内容层，杜绝航天版落日七号串味与双套工作台配方冲突
			com.makentmgreatagain.europa.EuropaSaveRecipeController.syncContentForCoreboundToggle(false);
			if(!vanillaRecipesInstalled) {
				installCoreboundCraftingRecipes();
				hideTier1CraftingIntakes();
				installSmeltingRecipes();
				vanillaRecipesInstalled = true;
				changed = true;
			}
			if(!installed) {
				installHbmMachineRecipesAndHides();
				installLargeChemicalRecipes();
				AcidOreWasherRecipes.setCoreboundRecipesEnabled(true);
				UndergroundDrillRecipes.rebuild();
				com.makentmgreatagain.recipes.AnvilAssemblyTemplates.register();
				installed = true;
				changed = true;
			}
			if(changed) {
				invalidateDerivedAndNEI();
				MakeNTMGreatAgain.LOG.info("[Corebound] Activated save-isolated Corebound Phase 1-2 recipe layer.");
			}
		} else {
			if(vanillaRecipesInstalled) {
				uninstallCoreboundCraftingRecipes();
				restoreTier1CraftingIntakes();
				uninstallSmeltingRecipes();
				vanillaRecipesInstalled = false;
				changed = true;
			}
			if(installed) {
				uninstallHbmMachineRecipesAndRestores();
				AcidOreWasherRecipes.setCoreboundRecipesEnabled(false);
				UndergroundDrillRecipes.rebuild();
				com.makentmgreatagain.recipes.AnvilAssemblyTemplates.register();
				installed = false;
				changed = true;
			}
			// 退出落日七号后，若处于航天版则自动恢复欧罗巴 Tier 2 内容层
			com.makentmgreatagain.europa.EuropaSaveRecipeController.syncContentForCoreboundToggle(false);
			if(changed) {
				invalidateDerivedAndNEI();
				MakeNTMGreatAgain.LOG.info("[Corebound] Deactivated save-isolated Corebound recipe layer (normal saves untouched).");
			}
		}
	}

	/**
	 * 供 {@link com.makentmgreatagain.hook.RecipeSyncFallbackHook} 在调用 {@code SerializableRecipe.initialize()}
	 * 之前同步激活标记与原版工作台/熔炉配方，避免先改 HBM 配方表再被整表清空重建的重复开销与竞态。
	 */
	public static synchronized void prepareActiveForRebuild(boolean enable) {
		active = enable;
		RELOADED_IN_CURRENT_INIT.clear();
		if(enable) {
			com.makentmgreatagain.europa.EuropaSaveRecipeController.syncContentForCoreboundToggle(true);
			if(!vanillaRecipesInstalled) {
				installCoreboundCraftingRecipes();
				hideTier1CraftingIntakes();
				installSmeltingRecipes();
				vanillaRecipesInstalled = true;
			}
		} else {
			if(vanillaRecipesInstalled) {
				uninstallCoreboundCraftingRecipes();
				restoreTier1CraftingIntakes();
				uninstallSmeltingRecipes();
				vanillaRecipesInstalled = false;
			}
			com.makentmgreatagain.europa.EuropaSaveRecipeController.syncContentForCoreboundToggle(true);
		}
		installed = false;
	}

	/**
	 * 供 {@link com.makentmgreatagain.hook.RecipeSyncFallbackHook#afterInitialize()} 在每次
	 * {@code SerializableRecipe.initialize()}（{@code /ntmreload}、多人服同步包、自定义 JSON 重载）结束后统一补齐。
	 *
	 * <p>对于本次 {@code initialize()} 期间已通过 {@link #onRecipesReloaded(String)} 安装并建好原始备份/隐藏列表的表，
	 * 严格跳过不重复写入（防止清空 tracking 后二次覆盖导致铁砧/搅拌机配方重复、原版禁用配方丢失或跨档串配方）；
	 * 仅对未被回调覆盖的表（自定义 JSON 跳过监听器或未单挂监听的表）按需清旧表并补挂。</p>
	 */
	public static synchronized void reapplyAfterFullInitialize() {
		if(!active) {
			RELOADED_IN_CURRENT_INIT.clear();
			clearHbmMachineTracking();
			uninstallLargeChemicalRecipes();
			AcidOreWasherRecipes.setCoreboundRecipesEnabled(false);
			UndergroundDrillRecipes.rebuild();
			installed = false;
			return;
		}
		if(!RELOADED_IN_CURRENT_INIT.contains("AnvilRecipes")) {
			ADDED_ANVIL.clear();
			HIDDEN_ANVIL.clear();
			installAnvilRecipes();
			hideTier1AnvilPumps();
		}
		if(!RELOADED_IN_CURRENT_INIT.contains("AssemblyMachineRecipes")) {
			HIDDEN_ASSEMBLY.clear();
			ADDED_ASSEMBLY_IDS.clear();
			hideCoreboundBlockedAssemblyRecipes();
			installCoreboundAssemblyRecipes();
		}
		if(!RELOADED_IN_CURRENT_INIT.contains("PrecAssRecipes")) {
			HIDDEN_PRECASS.clear();
			hideCoreboundBlockedPrecAssRecipes();
		}
		if(!RELOADED_IN_CURRENT_INIT.contains("ShredderRecipes")) {
			SHREDDER_BACKUP.clear();
			installShredderRecipes();
		}
		if(!RELOADED_IN_CURRENT_INIT.contains("RockMillRecipes")) {
			ADDED_ROCKMILL_IDS.clear();
			installRockMillRecipes();
		}
		if(!RELOADED_IN_CURRENT_INIT.contains("CombinationRecipes")) {
			COMBINATION_BACKUP.clear();
			installCombinationRecipes();
		}
		if(!RELOADED_IN_CURRENT_INIT.contains("FractionRecipes")) {
			FRACTION_BACKUP.clear();
			installFractionRecipes();
		}
		if(!RELOADED_IN_CURRENT_INIT.contains("MixerRecipes")) {
			ADDED_MIXER.clear();
			installMixerRecipes();
		}
		if(!RELOADED_IN_CURRENT_INIT.contains("LiquefactionRecipes")) {
			LIQUEFACTION_BACKUP.clear();
			installLiquefactionRecipes();
		}
		if(!RELOADED_IN_CURRENT_INIT.contains("SolidificationRecipes")) {
			SOLIDIFICATION_BACKUP.clear();
			installSolidificationRecipes();
		}
		if(!RELOADED_IN_CURRENT_INIT.contains("BlastFurnaceRecipesNT")) {
			ADDED_BLAST_IDS.clear();
			installBlastFurnaceRecipes();
		}
		if(!RELOADED_IN_CURRENT_INIT.contains("ChemicalPlantRecipes")) {
			ADDED_CHEM_IDS.clear();
			HIDDEN_CHEM.clear();
			installChemicalPlantRecipes();
			hideTier1ChemAirRecipes();
		}
		if(!RELOADED_IN_CURRENT_INIT.contains("CentrifugeRecipes")) {
			CENTRIFUGE_BACKUP.clear();
			installCentrifugeRecipes();
		}
		if(!RELOADED_IN_CURRENT_INIT.contains("CrystallizerRecipes")) {
			ADDED_CRYSTALLIZER_KEYS.clear();
			installCrystallizerUpgradeRecipes();
		}
		if(!RELOADED_IN_CURRENT_INIT.contains("ReformingRecipes")) {
			REFORMING_BACKUP.clear();
			installReformingUpgradeRecipes();
		}
		if(!RELOADED_IN_CURRENT_INIT.contains("HydrotreatingRecipes")) {
			HYDROTREATING_BACKUP.clear();
			installHydrotreatingUpgradeRecipes();
		}
		if(!RELOADED_IN_CURRENT_INIT.contains("ArcFurnaceRecipes")) {
			ADDED_ARC_FURNACE.clear();
			ADDED_ARC_SOLID_KEYS.clear();
			ADDED_ARC_LIQUID_KEYS.clear();
			installArcFurnaceRecipes();
		}
		if(!RELOADED_IN_CURRENT_INIT.contains("PyroOvenRecipes")) {
			ADDED_PYRO_OVEN.clear();
			installPyroOvenRecipes();
		}
		if(!RELOADED_IN_CURRENT_INIT.contains("SILEXRecipes")) {
			SILEX_BACKUP.clear();
			installSilexRecipes();
		}
		if(!RELOADED_IN_CURRENT_INIT.contains("PressRecipes")) {
			PRESS_BACKUP.clear();
			installPressRecipes();
		}
		RELOADED_IN_CURRENT_INIT.clear();
		installLargeChemicalRecipes();
		AcidOreWasherRecipes.setCoreboundRecipesEnabled(true);
		UndergroundDrillRecipes.rebuild();
		installed = true;
	}

	private static void clearHbmMachineTracking() {
		ADDED_ANVIL.clear();
		HIDDEN_ANVIL.clear();
		HIDDEN_ASSEMBLY.clear();
		ADDED_ASSEMBLY_IDS.clear();
		HIDDEN_PRECASS.clear();
		SHREDDER_BACKUP.clear();
		ADDED_ROCKMILL_IDS.clear();
		COMBINATION_BACKUP.clear();
		FRACTION_BACKUP.clear();
		ADDED_MIXER.clear();
		LIQUEFACTION_BACKUP.clear();
		ADDED_BLAST_IDS.clear();
		ADDED_CHEM_IDS.clear();
		HIDDEN_CHEM.clear();
		CENTRIFUGE_BACKUP.clear();
		ADDED_CRYSTALLIZER_KEYS.clear();
		REFORMING_BACKUP.clear();
		HYDROTREATING_BACKUP.clear();
		SOLIDIFICATION_BACKUP.clear();
		ADDED_ARC_FURNACE.clear();
		ADDED_ARC_SOLID_KEYS.clear();
		ADDED_ARC_LIQUID_KEYS.clear();
		ADDED_PYRO_OVEN.clear();
		SILEX_BACKUP.clear();
		PRESS_BACKUP.clear();
	}

	private static void installHbmMachineRecipesAndHides() {
		installAnvilRecipes();
		hideTier1AnvilPumps();
		hideCoreboundBlockedAssemblyRecipes();
		installCoreboundAssemblyRecipes();
		hideCoreboundBlockedPrecAssRecipes();
		installShredderRecipes();
		installRockMillRecipes();
		installCombinationRecipes();
		installFractionRecipes();
		installMixerRecipes();
		installLiquefactionRecipes();
		installSolidificationRecipes();
		installBlastFurnaceRecipes();
		installChemicalPlantRecipes();
		hideTier1ChemAirRecipes();
		installCentrifugeRecipes();
		installCrystallizerUpgradeRecipes();
		installReformingUpgradeRecipes();
		installHydrotreatingUpgradeRecipes();
		installArcFurnaceRecipes();
		installPyroOvenRecipes();
		installSilexRecipes();
		installPressRecipes();
	}

	/** 供 HBM 配方热重载（{@code /ntmreload}）回调：非落日七号存档恒为 no-op（最终 NEI 刷新由 RecipeSyncFallbackHook 统一执行一次）。 */
	public static synchronized void onRecipesReloaded(String recipeClassName) {
		if(!active) return;
		// 注意：AnvilRecipes 刻意不在此处提前注入，统一由 reapplyAfterFullInitialize() 在 ForgeSword 与 MNGAMetals
		// 之后追加至 constructionRecipes 尾部，确保专用服务端与多人客户端铁砧配方下标严格一致。
		if("AssemblyMachineRecipes".equals(recipeClassName)) {
			HIDDEN_ASSEMBLY.clear();
			ADDED_ASSEMBLY_IDS.clear();
			hideCoreboundBlockedAssemblyRecipes();
			installCoreboundAssemblyRecipes();
		} else if("PrecAssRecipes".equals(recipeClassName)) {
			HIDDEN_PRECASS.clear();
			hideCoreboundBlockedPrecAssRecipes();
		} else if("ShredderRecipes".equals(recipeClassName)) {
			SHREDDER_BACKUP.clear();
			installShredderRecipes();
		} else if("RockMillRecipes".equals(recipeClassName)) {
			ADDED_ROCKMILL_IDS.clear();
			installRockMillRecipes();
		} else if("CombinationRecipes".equals(recipeClassName)) {
			COMBINATION_BACKUP.clear();
			installCombinationRecipes();
		} else if("FractionRecipes".equals(recipeClassName)) {
			FRACTION_BACKUP.clear();
			installFractionRecipes();
		} else if("MixerRecipes".equals(recipeClassName)) {
			ADDED_MIXER.clear();
			installMixerRecipes();
		} else if("LiquefactionRecipes".equals(recipeClassName)) {
			LIQUEFACTION_BACKUP.clear();
			installLiquefactionRecipes();
		} else if("BlastFurnaceRecipesNT".equals(recipeClassName)) {
			ADDED_BLAST_IDS.clear();
			installBlastFurnaceRecipes();
		} else if("ChemicalPlantRecipes".equals(recipeClassName)) {
			ADDED_CHEM_IDS.clear();
			HIDDEN_CHEM.clear();
			installChemicalPlantRecipes();
			hideTier1ChemAirRecipes();
		} else if("CentrifugeRecipes".equals(recipeClassName)) {
			CENTRIFUGE_BACKUP.clear();
			installCentrifugeRecipes();
		} else if("CrystallizerRecipes".equals(recipeClassName)) {
			ADDED_CRYSTALLIZER_KEYS.clear();
			installCrystallizerUpgradeRecipes();
		} else if("ReformingRecipes".equals(recipeClassName)) {
			REFORMING_BACKUP.clear();
			installReformingUpgradeRecipes();
		} else if("HydrotreatingRecipes".equals(recipeClassName)) {
			HYDROTREATING_BACKUP.clear();
			installHydrotreatingUpgradeRecipes();
		} else if("SolidificationRecipes".equals(recipeClassName)) {
			SOLIDIFICATION_BACKUP.clear();
			installSolidificationRecipes();
		} else if("ArcFurnaceRecipes".equals(recipeClassName)) {
			ADDED_ARC_FURNACE.clear();
			ADDED_ARC_SOLID_KEYS.clear();
			ADDED_ARC_LIQUID_KEYS.clear();
			installArcFurnaceRecipes();
		} else if("PyroOvenRecipes".equals(recipeClassName)) {
			ADDED_PYRO_OVEN.clear();
			installPyroOvenRecipes();
		} else if("SILEXRecipes".equals(recipeClassName)) {
			SILEX_BACKUP.clear();
			installSilexRecipes();
		} else if("PressRecipes".equals(recipeClassName)) {
			PRESS_BACKUP.clear();
			installPressRecipes();
		} else {
			return;
		}
		RELOADED_IN_CURRENT_INIT.add(recipeClassName);
		installed = true;
	}

	private static void uninstallHbmMachineRecipesAndRestores() {
		uninstallAnvilRecipes();
		restoreTier1AnvilPumps();
		uninstallCoreboundAssemblyRecipes();
		restoreCoreboundBlockedAssemblyRecipes();
		restoreCoreboundBlockedPrecAssRecipes();
		uninstallShredderRecipes();
		uninstallRockMillRecipes();
		uninstallCombinationRecipes();
		uninstallFractionRecipes();
		uninstallMixerRecipes();
		uninstallLiquefactionRecipes();
		uninstallSolidificationRecipes();
		uninstallBlastFurnaceRecipes();
		uninstallChemicalPlantRecipes();
		uninstallLargeChemicalRecipes();
		restoreTier1ChemAirRecipes();
		uninstallCentrifugeRecipes();
		uninstallCrystallizerUpgradeRecipes();
		uninstallReformingUpgradeRecipes();
		uninstallHydrotreatingUpgradeRecipes();
		uninstallArcFurnaceRecipes();
		uninstallPyroOvenRecipes();
		uninstallSilexRecipes();
		uninstallPressRecipes();
	}

	private static void invalidateDerivedAndNEI() {
		try { LargeChemicalFactoryRecipes.invalidate(); } catch(Throwable ignored) {}
		try { LargeCentrifugeRecipes.invalidateVanillaCache(); } catch(Throwable ignored) {}
		try {
			if(MakeNTMGreatAgain.proxy != null) {
				MakeNTMGreatAgain.proxy.refreshNEIRecipes();
			}
		} catch(Throwable ignored) {}
	}

	// =========================================================================
	// 0. 落日七号专属可合成维生/监测设备与绝热砖 + 档位 1 必关白嫖配方动态隐藏（退出即还原）
	// =========================================================================

	@SuppressWarnings("unchecked")
	private static void installCoreboundCraftingRecipes() {
		List<IRecipe> list = CraftingManager.getInstance().getRecipeList();
		if(list == null) return;

		// 1) 多用途大气采集机（落日七号专用：不依赖欧罗巴防腐件，用钢格栅/铜线圈/马达/钢罐/橡胶锭）
		if(com.makentmgreatagain.init.ModBlocks.machine_selective_intake != null
				&& com.hbm.blocks.ModBlocks.steel_grate != null
				&& ModItems.coil_copper != null && ModItems.motor != null && ModItems.tank_steel != null) {
			addCrafting(list, new ShapedOreRecipe(
					new ItemStack(com.makentmgreatagain.init.ModBlocks.machine_selective_intake, 1),
					"GGG", "CMC", "RTR",
					'G', com.hbm.blocks.ModBlocks.steel_grate,
					'C', ModItems.coil_copper,
					'M', ModItems.motor,
					'R', "ingotRubber",
					'T', ModItems.tank_steel));
		}

		// 2) 可调节通风口（落日七号专用：不依赖欧罗巴防腐罐，用钢板/铁栏杆/钢罐/橡胶锭/发射器）
		if(com.makentmgreatagain.init.ModBlocks.machine_adjustable_vent != null && ModItems.tank_steel != null) {
			addCrafting(list, new ShapedOreRecipe(
					new ItemStack(com.makentmgreatagain.init.ModBlocks.machine_adjustable_vent, 1),
					"SGS", "STS", "RDR",
					'S', "plateSteel",
					'G', Blocks.iron_bars,
					'T', ModItems.tank_steel,
					'R', "ingotRubber",
					'D', Blocks.dispenser));
		}

		// 3) PLSS 个人生命支持系统（仅在未检测到航天版原生 PLSS 时为落日七号开放）
		if(com.makentmgreatagain.init.ModItems.europa_plss != null
				&& !ItemEuropaPLSS.hasNativeSpacePlss()
				&& ModItems.tank_steel != null && ModItems.circuit != null) {
			addCrafting(list, new ShapedOreRecipe(
					new ItemStack(com.makentmgreatagain.init.ModItems.europa_plss, 1),
					"AA", "TC", "RR",
					'A', "plateAluminum",
					'T', ModItems.tank_steel,
					'C', new ItemStack(ModItems.circuit, 1, EnumCircuitType.BASIC.ordinal()),
					'R', "ingotRubber"));
		}

		// 4) 随身大气分析仪
		if(com.makentmgreatagain.init.ModItems.atmosphere_detector != null && ModItems.circuit != null) {
			addCrafting(list, new ShapedOreRecipe(
					new ItemStack(com.makentmgreatagain.init.ModItems.atmosphere_detector, 1),
					" W ", "SGS", "RCR",
					'W', "wireFineCopper",
					'S', "plateSteel",
					'G', "paneGlass",
					'R', "dustRedstone",
					'C', new ItemStack(ModItems.circuit, 1, EnumCircuitType.BASIC.ordinal())));
		}

		// 5) 深地环境遥测仪
		if(CoreboundBlocks.telemetry_meter != null && ModItems.circuit != null) {
			addCrafting(list, new ShapedOreRecipe(
					new ItemStack(CoreboundBlocks.telemetry_meter, 1),
					" W ", "SGS", "PCP",
					'W', "wireFineCopper",
					'S', "plateSteel",
					'G', "paneGlass",
					'P', "plateCopper",
					'C', new ItemStack(ModItems.circuit, 1, EnumCircuitType.BASIC.ordinal())));
		}

		// 6) 热源探测仪
		if(CoreboundBlocks.thermal_scanner != null && ModItems.circuit != null && ModItems.ingot_red_copper != null) {
			addCrafting(list, new ShapedOreRecipe(
					new ItemStack(CoreboundBlocks.thermal_scanner, 1),
					" K ", "SGS", "RCR",
					'K', ModItems.ingot_red_copper,
					'S', "plateSteel",
					'G', "paneGlass",
					'R', "dustRedstone",
					'C', new ItemStack(ModItems.circuit, 1, EnumCircuitType.BASIC.ordinal())));
		}

		// 7) 绝热耐火砖 ×4（下探 L2~L4 建隔热密闭基地必需建材）
		if(CoreboundBlocks.thermal_brick != null && ModItems.ingot_firebrick != null && ModItems.powder_limestone != null) {
			addCrafting(list, new ShapedOreRecipe(
					new ItemStack(CoreboundBlocks.thermal_brick, 4),
					"FLF", "LSL", "FLF",
					'F', ModItems.ingot_firebrick,
					'L', ModItems.powder_limestone,
					'S', "plateSteel"));
		}

		// 8) 落日七号专属工作台简易堆肥：1× 泥土 + 2× 砂砾 + 2× 生物质 → 2× 泥土（防丢土卡死工业种植站）
		if(ModItems.biomass != null) {
			addCrafting(list, new ShapelessOreRecipe(
					new ItemStack(Blocks.dirt, 2),
					new ItemStack(Blocks.dirt, 1),
					new ItemStack(Blocks.gravel, 1),
					new ItemStack(Blocks.gravel, 1),
					new ItemStack(ModItems.biomass, 1),
					new ItemStack(ModItems.biomass, 1)));
		}

		// 9) 硅华陶瓷洁净舱建材套（仅落日七号存档可用：78% 隔热、L3/L4 耐压、抗地震坍塌）
		if(CoreboundBlocks.sinter_terrace != null && CoreboundBlocks.sinter_brick != null) {
			// 4× 热液硅华阶岩 → 4× 硅华陶瓷砖
			addCrafting(list, new ShapedOreRecipe(
					new ItemStack(CoreboundBlocks.sinter_brick, 4),
					"SS", "SS",
					'S', CoreboundBlocks.sinter_terrace));

			// 硅华陶瓷砖衍生结构件：楼梯、台阶、围墙
			if(CoreboundBlocks.sinter_brick_stairs != null) {
				addCrafting(list, new ShapedOreRecipe(
						new ItemStack(CoreboundBlocks.sinter_brick_stairs, 4),
						"B  ", "BB ", "BBB",
						'B', CoreboundBlocks.sinter_brick));
			}
			if(CoreboundBlocks.sinter_brick_slab != null) {
				addCrafting(list, new ShapedOreRecipe(
						new ItemStack(CoreboundBlocks.sinter_brick_slab, 6),
						"BBB",
						'B', CoreboundBlocks.sinter_brick));
				addCrafting(list, new ShapedOreRecipe(
						new ItemStack(CoreboundBlocks.sinter_brick, 1),
						"S", "S",
						'S', CoreboundBlocks.sinter_brick_slab));
			}
			if(CoreboundBlocks.sinter_brick_wall != null) {
				addCrafting(list, new ShapedOreRecipe(
						new ItemStack(CoreboundBlocks.sinter_brick_wall, 6),
						"BBB", "BBB",
						'B', CoreboundBlocks.sinter_brick));
			}

			// 无损 4 块互转环：硅华陶瓷砖 → 抛光硅华洁净板 → 硅华防滑地砖 → 硅华陶瓷砖
			if(CoreboundBlocks.sinter_panel != null && CoreboundBlocks.sinter_tile != null) {
				addCrafting(list, new ShapedOreRecipe(
						new ItemStack(CoreboundBlocks.sinter_panel, 4),
						"BB", "BB",
						'B', CoreboundBlocks.sinter_brick));
				addCrafting(list, new ShapedOreRecipe(
						new ItemStack(CoreboundBlocks.sinter_tile, 4),
						"PP", "PP",
						'P', CoreboundBlocks.sinter_panel));
				addCrafting(list, new ShapedOreRecipe(
						new ItemStack(CoreboundBlocks.sinter_brick, 4),
						"TT", "TT",
						'T', CoreboundBlocks.sinter_tile));
			}

			// 2× 硅华陶瓷砖（竖摆）↔ 2× 硅华承重立柱
			if(CoreboundBlocks.sinter_pillar != null) {
				addCrafting(list, new ShapedOreRecipe(
						new ItemStack(CoreboundBlocks.sinter_pillar, 2),
						"B", "B",
						'B', CoreboundBlocks.sinter_brick));
				addCrafting(list, new ShapelessOreRecipe(
						new ItemStack(CoreboundBlocks.sinter_brick, 1),
						new ItemStack(CoreboundBlocks.sinter_pillar, 1)));
			}

			// 4× 硅华陶瓷砖 + 光源（含水林伍德石 / 萤石粉 / 火把）→ 4× 硅华暖光嵌灯砖
			if(CoreboundBlocks.sinter_lamp != null) {
				if(CoreboundBlocks.ringwoodite_crystal != null) {
					addCrafting(list, new ShapedOreRecipe(
							new ItemStack(CoreboundBlocks.sinter_lamp, 4),
							" B ", "BLB", " B ",
							'B', CoreboundBlocks.sinter_brick,
							'L', CoreboundBlocks.ringwoodite_crystal));
				}
				addCrafting(list, new ShapedOreRecipe(
						new ItemStack(CoreboundBlocks.sinter_lamp, 4),
						" B ", "BLB", " B ",
						'B', CoreboundBlocks.sinter_brick,
						'L', Items.glowstone_dust));
				addCrafting(list, new ShapedOreRecipe(
						new ItemStack(CoreboundBlocks.sinter_lamp, 4),
						" B ", "BLB", " B ",
						'B', CoreboundBlocks.sinter_brick,
						'L', Blocks.torch));
			}
		}
	}

	private static void addCrafting(List<IRecipe> list, IRecipe rec) {
		list.add(rec);
		ADDED_CRAFTING.add(rec);
	}

	@SuppressWarnings("unchecked")
	private static void uninstallCoreboundCraftingRecipes() {
		if(ADDED_CRAFTING.isEmpty()) return;
		List<IRecipe> list = CraftingManager.getInstance().getRecipeList();
		if(list != null) {
			list.removeAll(ADDED_CRAFTING);
		}
		ADDED_CRAFTING.clear();
	}

	/** 判断物品是否属于航天版自定义火箭/轨道火箭/发射台组件（落日七号存档内禁止制作与使用）。 */
	public static boolean isBlockedRocketItem(Item item) {
		if(item == null) return false;
		String unloc = item.getUnlocalizedName();
		String reg = Item.itemRegistry.getNameForObject(item);
		return matchesBlockedRocketName(unloc) || matchesBlockedRocketName(reg);
	}

	/** 判断方块是否属于航天版火箭装配台/火箭发射台/联盟号发射台等火箭发射与装配设施。 */
	public static boolean isBlockedRocketBlock(Block block) {
		if(block == null) return false;
		if(block == com.hbm.blocks.ModBlocks.soyuz_launcher || block == com.hbm.blocks.ModBlocks.sat_dock) return true;
		String unloc = block.getUnlocalizedName();
		String reg = Block.blockRegistry.getNameForObject(block);
		if(matchesBlockedRocketName(unloc) || matchesBlockedRocketName(reg)) return true;
		Item it = Item.getItemFromBlock(block);
		return it != null && isBlockedRocketItem(it);
	}

	private static boolean matchesBlockedRocketName(String raw) {
		if(raw == null || raw.isEmpty()) return false;
		String s = raw.toLowerCase(java.util.Locale.ENGLISH);
		// 仅拦截航天版火箭系统与本体运载/轨道火箭相关组件，绝不误伤手持火箭筒/炮弹或常规材料
		return s.contains("rocket_assembly")
				|| s.contains("launchpad_rocket")
				|| s.contains("launch_pad_rocket")
				|| s.contains("pad_rocket")
				|| s.contains("rocket_pad")
				|| s.contains("rocket_custom")
				|| s.contains("custom_rocket")
				|| s.contains("space_rocket")
				|| s.contains("rocket_stage")
				|| s.contains("rocket_thruster")
				|| s.contains("rocket_fuselage")
				|| s.contains("rocket_cone")
				|| s.contains("rocket_tank")
				|| s.contains("rocket_capsule")
				|| s.contains("rocket_transporter")
				|| s.contains("transporter_rocket")
				|| s.contains("part_thruster")
				|| s.contains("part_fuselage")
				|| s.contains("part_cone")
				|| s.contains("part_fins")
				|| s.contains("part_fuel_tank")
				|| s.contains("part_capsule")
				|| s.contains("part_command")
				|| s.contains("soyuz_launcher")
				|| s.contains("soyuz_lander")
				|| s.contains("missile_carrier")
				|| s.contains("missile_shuttle")
				|| s.contains("orbital_station")
				|| s.contains("station_core")
				|| s.contains("sat_dock")
				|| s.contains("warp_core")
				|| s.contains("drive_core");
	}

	/** 档位 1 必关：隐藏原版「空气进气机」、航天版「air_vent」及航天版火箭组件工作台合成（退出落日七号存档即完整还原）。 */
	@SuppressWarnings("unchecked")
	private static void hideTier1CraftingIntakes() {
		Set<Item> banned = new HashSet<Item>();
		if(com.hbm.blocks.ModBlocks.machine_intake != null) {
			Item it = Item.getItemFromBlock(com.hbm.blocks.ModBlocks.machine_intake);
			if(it != null) banned.add(it);
		}
		try {
			Field fAirVent = com.hbm.blocks.ModBlocks.class.getField("air_vent");
			Object val = fAirVent.get(null);
			if(val instanceof Block) {
				Item it = Item.getItemFromBlock((Block) val);
				if(it != null) banned.add(it);
			}
		} catch(Throwable ignored) {}

		List<IRecipe> list = CraftingManager.getInstance().getRecipeList();
		if(list == null) return;
		Iterator<IRecipe> it = list.iterator();
		while(it.hasNext()) {
			IRecipe rec = it.next();
			if(rec == null) continue;
			ItemStack out = rec.getRecipeOutput();
			if(out == null || out.getItem() == null) continue;
			if(banned.contains(out.getItem())) {
				HIDDEN_CRAFTING_INTAKES.add(rec);
				it.remove();
			} else if(isBlockedRocketItem(out.getItem())) {
				HIDDEN_CRAFTING_ROCKETS.add(rec);
				it.remove();
			}
		}
	}

	@SuppressWarnings("unchecked")
	private static void restoreTier1CraftingIntakes() {
		List<IRecipe> list = CraftingManager.getInstance().getRecipeList();
		if(!HIDDEN_CRAFTING_INTAKES.isEmpty()) {
			// 若欧罗巴失联配方层当前处于激活态，不强行还原共同禁用的空气进气机/通风口，避免跨模式串味
			if(!com.makentmgreatagain.europa.EuropaSaveRecipeController.isActive() && list != null) {
				for(IRecipe rec : HIDDEN_CRAFTING_INTAKES) {
					if(rec != null && !list.contains(rec)) {
						list.add(rec);
					}
				}
			}
			HIDDEN_CRAFTING_INTAKES.clear();
		}
		if(!HIDDEN_CRAFTING_ROCKETS.isEmpty()) {
			// 火箭组件合成仅在落日七号禁用，切换至欧罗巴或普通档时必须无条件还原
			if(list != null) {
				for(IRecipe rec : HIDDEN_CRAFTING_ROCKETS) {
					if(rec != null && !list.contains(rec)) {
						list.add(rec);
					}
				}
			}
			HIDDEN_CRAFTING_ROCKETS.clear();
		}
	}

	/** 档位 1 必关：隐藏原版铁砧「蒸汽抽水机」「电动抽水机」，防止铺泥土白嫖无限地下水绕过含水林伍德石。 */
	private static void hideTier1AnvilPumps() {
		if(AnvilRecipes.constructionRecipes == null) return;
		Set<Item> banned = new HashSet<Item>();
		if(com.hbm.blocks.ModBlocks.pump_steam != null) {
			Item it = Item.getItemFromBlock(com.hbm.blocks.ModBlocks.pump_steam);
			if(it != null) banned.add(it);
		}
		if(com.hbm.blocks.ModBlocks.pump_electric != null) {
			Item it = Item.getItemFromBlock(com.hbm.blocks.ModBlocks.pump_electric);
			if(it != null) banned.add(it);
		}
		if(banned.isEmpty()) return;

		int originalIdx = 0;
		Iterator<AnvilConstructionRecipe> it = AnvilRecipes.constructionRecipes.iterator();
		while(it.hasNext()) {
			AnvilConstructionRecipe rec = it.next();
			int curIdx = originalIdx++;
			if(rec == null || rec.output == null) continue;
			boolean match = false;
			for(AnvilOutput ao : rec.output) {
				if(ao != null && ao.stack != null && ao.stack.getItem() != null
						&& (banned.contains(ao.stack.getItem()) || isBlockedRocketItem(ao.stack.getItem()))) {
					match = true;
					break;
				}
			}
			if(match) {
				HIDDEN_ANVIL.add(new HiddenAnvilEntry(curIdx, rec));
				it.remove();
			}
		}
	}

	private static void restoreTier1AnvilPumps() {
		if(HIDDEN_ANVIL.isEmpty()) return;
		if(AnvilRecipes.constructionRecipes != null) {
			// 按原始下标升序插回，确保退出落日七号存档后 constructionRecipes 列表顺序完整复原
			for(HiddenAnvilEntry entry : HIDDEN_ANVIL) {
				if(entry == null || entry.recipe == null || entry.recipe.output == null || entry.recipe.output.isEmpty()) continue;
				AnvilConstructionRecipe rec = entry.recipe;
				Item targetItem = (rec.output.get(0) != null && rec.output.get(0).stack != null)
						? rec.output.get(0).stack.getItem() : null;
				if(targetItem != null && anvilAlreadyHasOutputItem(targetItem)) continue;
				if(!AnvilRecipes.constructionRecipes.contains(rec)) {
					int insertAt = Math.max(0, Math.min(entry.originalIndex, AnvilRecipes.constructionRecipes.size()));
					AnvilRecipes.constructionRecipes.add(insertAt, rec);
				}
			}
		}
		HIDDEN_ANVIL.clear();
	}

	private static boolean anvilAlreadyHasOutputItem(Item item) {
		if(item == null || AnvilRecipes.constructionRecipes == null) return false;
		for(AnvilConstructionRecipe r : AnvilRecipes.constructionRecipes) {
			if(r == null || r.output == null) continue;
			for(AnvilOutput ao : r.output) {
				if(ao != null && ao.stack != null && ao.stack.getItem() == item) {
					return true;
				}
			}
		}
		return false;
	}

	private static boolean recipeOutputsBlockedRocket(GenericRecipe rec) {
		if(rec == null || rec.outputItem == null) return false;
		for(int i = 0; i < rec.outputItem.length; i++) {
			if(rec.outputItem[i] == null) continue;
			ItemStack[] outs = rec.outputItem[i].getAllPossibilities();
			if(outs == null) continue;
			for(int j = 0; j < outs.length; j++) {
				if(outs[j] != null && outs[j].getItem() != null && isBlockedRocketItem(outs[j].getItem())) {
					return true;
				}
			}
		}
		return false;
	}

	/** 落日七号存档内禁用航天版与本体运载火箭相关装配机配方（退出存档即完整还原）。 */
	private static void hideCoreboundBlockedAssemblyRecipes() {
		if(AssemblyMachineRecipes.INSTANCE == null || AssemblyMachineRecipes.INSTANCE.recipeOrderedList == null) return;
		List<GenericRecipe> toHide = new ArrayList<GenericRecipe>();
		for(GenericRecipe rec : AssemblyMachineRecipes.INSTANCE.recipeOrderedList) {
			if(recipeOutputsBlockedRocket(rec)) {
				toHide.add(rec);
			}
		}
		for(GenericRecipe rec : toHide) {
			String id = rec.getInternalName();
			AssemblyMachineRecipes.INSTANCE.recipeNameMap.remove(id);
			GenericRecipes.nameToRecipeGlobal.remove(id);
			AssemblyMachineRecipes.INSTANCE.recipeOrderedList.remove(rec);
			HIDDEN_ASSEMBLY.add(rec);
		}
	}

	private static void restoreCoreboundBlockedAssemblyRecipes() {
		if(HIDDEN_ASSEMBLY.isEmpty()) return;
		for(GenericRecipe rec : HIDDEN_ASSEMBLY) {
			if(rec != null && !AssemblyMachineRecipes.INSTANCE.recipeNameMap.containsKey(rec.getInternalName())) {
				AssemblyMachineRecipes.INSTANCE.register(rec);
			}
		}
		HIDDEN_ASSEMBLY.clear();
	}

	/** 落日七号存档专属装配机配方：气体吸收冷却塔（2×2×2）与大气反应吸收塔（2×6×2），退出落日七号存档即卸载还原。 */
	private static void installCoreboundAssemblyRecipes() {
		if(AssemblyMachineRecipes.INSTANCE == null) return;
		boolean expensive = com.hbm.config.GeneralConfig.enableExpensiveMode;

		// 1. 气体吸收冷却塔（2×2×2）：导热翅片 + 盘管 + 隔热 + 风冷
		if(com.makentmgreatagain.init.ModBlocks.machine_gas_heat_exchange_cooler != null) {
			String coolerKey = "makentmgreatagain.ass.gas_heat_exchange_cooler";
			removeGeneric(AssemblyMachineRecipes.INSTANCE, coolerKey);
			ItemStack thermalNormal = (CoreboundBlocks.thermal_brick != null)
					? new ItemStack(CoreboundBlocks.thermal_brick, 4)
					: new ItemStack(ModItems.ingot_firebrick, 4);
			ItemStack thermalExpensive = (CoreboundBlocks.thermal_brick != null)
					? new ItemStack(CoreboundBlocks.thermal_brick, 8)
					: new ItemStack(ModItems.ingot_firebrick, 8);
			GenericRecipe coolerRecipe = new GenericRecipe(coolerKey)
					.setup(400, 500L)
					.outputItems(new ItemStack(com.makentmgreatagain.init.ModBlocks.machine_gas_heat_exchange_cooler, 1))
					.inputItems(
							new com.hbm.inventory.RecipesCommon.OreDictStack(com.hbm.inventory.OreDictManager.STEEL.plate(), 12),
							new ComparableStack(ModItems.plate_copper, 8),
							new ComparableStack(ModItems.plate_aluminium, 6),
							new ComparableStack(thermalNormal),
							new com.hbm.inventory.RecipesCommon.OreDictStack(com.hbm.inventory.OreDictManager.STEEL.shell(), 4),
							new ComparableStack(ModItems.motor, 2),
							new ComparableStack(ModItems.circuit, 2, EnumCircuitType.ANALOG));
			if(expensive) {
				coolerRecipe.inputItems(
						new com.hbm.inventory.RecipesCommon.OreDictStack(com.hbm.inventory.OreDictManager.STEEL.plate(), 24),
						new ComparableStack(ModItems.plate_copper, 16),
						new ComparableStack(ModItems.plate_aluminium, 12),
						new ComparableStack(thermalExpensive),
						new com.hbm.inventory.RecipesCommon.OreDictStack(com.hbm.inventory.OreDictManager.STEEL.shell(), 8),
						new ComparableStack(ModItems.motor, 4),
						new ComparableStack(ModItems.circuit, 2, EnumCircuitType.BASIC));
			}
			AssemblyMachineRecipes.INSTANCE.register(coolerRecipe);
			ADDED_ASSEMBLY_IDS.add(coolerKey);
		}

		// 2. 大气反应吸收塔（2×6×2）：铅衬防酸 + 橡胶密封 + 聚合物填料 + 高压塔罐
		if(com.makentmgreatagain.init.ModBlocks.machine_gas_collection_tower != null) {
			String towerKey = "makentmgreatagain.ass.gas_collection_tower";
			removeGeneric(AssemblyMachineRecipes.INSTANCE, towerKey);
			GenericRecipe towerRecipe = new GenericRecipe(towerKey)
					.setup(500, 800L)
					.outputItems(new ItemStack(com.makentmgreatagain.init.ModBlocks.machine_gas_collection_tower, 1))
					.inputItems(
							new com.hbm.inventory.RecipesCommon.OreDictStack(com.hbm.inventory.OreDictManager.STEEL.plate(), 16),
							new com.hbm.inventory.RecipesCommon.OreDictStack(com.hbm.inventory.OreDictManager.PB.plate(), 12),
							new com.hbm.inventory.RecipesCommon.OreDictStack(com.hbm.inventory.OreDictManager.RUBBER.ingot(), 8),
							new ComparableStack(ModItems.ingot_polymer, 4),
							new ComparableStack(ModItems.coil_copper, 6),
							new ComparableStack(ModItems.tank_steel, 4),
							new ComparableStack(ModItems.circuit, 2, EnumCircuitType.BASIC));
			if(expensive) {
				towerRecipe.inputItems(
						new com.hbm.inventory.RecipesCommon.OreDictStack(com.hbm.inventory.OreDictManager.STEEL.plate(), 32),
						new com.hbm.inventory.RecipesCommon.OreDictStack(com.hbm.inventory.OreDictManager.PB.plate(), 24),
						new com.hbm.inventory.RecipesCommon.OreDictStack(com.hbm.inventory.OreDictManager.RUBBER.ingot(), 16),
						new ComparableStack(ModItems.ingot_polymer, 8),
						new ComparableStack(ModItems.coil_copper, 12),
						new ComparableStack(ModItems.tank_steel, 6),
						new ComparableStack(ModItems.circuit, 2, EnumCircuitType.ADVANCED));
			}
			AssemblyMachineRecipes.INSTANCE.register(towerRecipe);
			ADDED_ASSEMBLY_IDS.add(towerKey);
		}
	}

	private static void uninstallCoreboundAssemblyRecipes() {
		if(ADDED_ASSEMBLY_IDS.isEmpty()) return;
		if(AssemblyMachineRecipes.INSTANCE != null) {
			for(String id : ADDED_ASSEMBLY_IDS) {
				removeGeneric(AssemblyMachineRecipes.INSTANCE, id);
			}
		}
		ADDED_ASSEMBLY_IDS.clear();
	}

	/** 落日七号存档内禁用航天版与本体运载火箭相关精密装配机配方（退出存档即完整还原）。 */
	private static void hideCoreboundBlockedPrecAssRecipes() {
		if(PrecAssRecipes.INSTANCE == null || PrecAssRecipes.INSTANCE.recipeOrderedList == null) return;
		List<GenericRecipe> toHide = new ArrayList<GenericRecipe>();
		for(GenericRecipe rec : PrecAssRecipes.INSTANCE.recipeOrderedList) {
			if(recipeOutputsBlockedRocket(rec)) {
				toHide.add(rec);
			}
		}
		for(GenericRecipe rec : toHide) {
			String id = rec.getInternalName();
			PrecAssRecipes.INSTANCE.recipeNameMap.remove(id);
			GenericRecipes.nameToRecipeGlobal.remove(id);
			PrecAssRecipes.INSTANCE.recipeOrderedList.remove(rec);
			HIDDEN_PRECASS.add(rec);
		}
	}

	private static void restoreCoreboundBlockedPrecAssRecipes() {
		if(HIDDEN_PRECASS.isEmpty()) return;
		for(GenericRecipe rec : HIDDEN_PRECASS) {
			if(rec != null && !PrecAssRecipes.INSTANCE.recipeNameMap.containsKey(rec.getInternalName())) {
				PrecAssRecipes.INSTANCE.register(rec);
			}
		}
		HIDDEN_PRECASS.clear();
	}

	/** 档位 1 必关：隐藏原版化工厂 4 条依赖地表空气（Fluids.AIR）的制氧/提氙/制硝酸配方。 */
	private static void hideTier1ChemAirRecipes() {
		String[] airIds = new String[] { "chem.oxygen", "chem.xenon", "chem.xenonoxy", "chem.birkeland" };
		for(String id : airIds) {
			GenericRecipe existing = ChemicalPlantRecipes.INSTANCE.recipeNameMap.remove(id);
			GenericRecipes.nameToRecipeGlobal.remove(id);
			if(existing != null) {
				ChemicalPlantRecipes.INSTANCE.recipeOrderedList.remove(existing);
				HIDDEN_CHEM.add(existing);
			}
		}
	}

	private static void restoreTier1ChemAirRecipes() {
		if(HIDDEN_CHEM.isEmpty()) return;
		for(GenericRecipe rec : HIDDEN_CHEM) {
			if(rec != null && !ChemicalPlantRecipes.INSTANCE.recipeNameMap.containsKey(rec.getInternalName())) {
				ChemicalPlantRecipes.INSTANCE.register(rec);
			}
		}
		HIDDEN_CHEM.clear();
	}

	// =========================================================================
	// 1. 铁砧 / 钢砧（AnvilRecipes）：七大强化金属块 1 锭 ↔ 2 强化块 构造与原版风回收
	// =========================================================================

	private static void installAnvilRecipes() {
		if(AnvilRecipes.constructionRecipes == null) return;
		if(!ADDED_ANVIL.isEmpty()) {
			AnvilRecipes.constructionRecipes.removeAll(ADDED_ANVIL);
			ADDED_ANVIL.clear();
		}
		addAnvilReinforcedPair(CoreboundBlocks.reinforced_tungsten,   ModItems.ingot_tungsten,   2);
		addAnvilReinforcedPair(CoreboundBlocks.reinforced_titanium,   ModItems.ingot_titanium,   2);
		addAnvilReinforcedPair(CoreboundBlocks.reinforced_steel,      ModItems.ingot_steel,      1);
		addAnvilReinforcedPair(CoreboundBlocks.reinforced_lead,       ModItems.ingot_lead,       1);
		addAnvilReinforcedPair(CoreboundBlocks.reinforced_aluminium,  ModItems.ingot_aluminium,  1);
		addAnvilReinforcedPair(CoreboundBlocks.reinforced_red_copper, ModItems.ingot_red_copper, 1);

		// 深地碳钢装甲块：1 钢锭 + 1 煤粉/木炭 → 2 深地碳钢装甲块；回收 2 块 → 1 钢锭
		if(CoreboundBlocks.carbon_steel_armor != null && ModItems.ingot_steel != null) {
			if(ModItems.powder_coal != null) {
				AnvilConstructionRecipe buildCoal = new AnvilConstructionRecipe(
						new AStack[] { new ComparableStack(ModItems.ingot_steel, 1), new ComparableStack(ModItems.powder_coal, 1) },
						new AnvilOutput(new ItemStack(CoreboundBlocks.carbon_steel_armor, 2)))
						.setTier(1)
						.setOverlay(OverlayType.CONSTRUCTION);
				AnvilRecipes.constructionRecipes.add(buildCoal);
				ADDED_ANVIL.add(buildCoal);
			}
			AnvilConstructionRecipe buildCharcoal = new AnvilConstructionRecipe(
					new AStack[] { new ComparableStack(ModItems.ingot_steel, 1), new ComparableStack(Items.coal, 1, 1) },
					new AnvilOutput(new ItemStack(CoreboundBlocks.carbon_steel_armor, 2)))
					.setTier(1)
					.setOverlay(OverlayType.CONSTRUCTION);
			AnvilConstructionRecipe recycleCarbon = new AnvilConstructionRecipe(
					new ComparableStack(CoreboundBlocks.carbon_steel_armor, 2),
					new AnvilOutput[] { new AnvilOutput(new ItemStack(ModItems.ingot_steel, 1)) })
					.setTier(1)
					.setOverlay(OverlayType.RECYCLING);
			AnvilRecipes.constructionRecipes.add(buildCharcoal);
			AnvilRecipes.constructionRecipes.add(recycleCarbon);
			ADDED_ANVIL.add(buildCharcoal);
			ADDED_ANVIL.add(recycleCarbon);
		}

		// 落日七号破损装甲回收：2 块 → 1 高速钢锭 + 1 钛锭（钢砧 Tier 1 拆解）
		if(CoreboundBlocks.wreck_hull != null && ModItems.ingot_dura_steel != null && ModItems.ingot_titanium != null) {
			AnvilConstructionRecipe recycleWreck = new AnvilConstructionRecipe(
					new ComparableStack(CoreboundBlocks.wreck_hull, 2),
					new AnvilOutput[] {
							new AnvilOutput(new ItemStack(ModItems.ingot_dura_steel, 1)),
							new AnvilOutput(new ItemStack(ModItems.ingot_titanium, 1))
					})
					.setTier(1)
					.setOverlay(OverlayType.RECYCLING);
			AnvilRecipes.constructionRecipes.add(recycleWreck);
			ADDED_ANVIL.add(recycleWreck);
		}
	}

	private static void addAnvilReinforcedPair(Block reinforcedBlock, Item ingotItem, int tier) {
		if(reinforcedBlock == null || ingotItem == null) return;
		// 构造：1 金属锭 → 2 强化金属块（对齐原版 deco_* 1→4 构造逻辑，高一倍单块含金量）
		AnvilConstructionRecipe build = new AnvilConstructionRecipe(
				new ComparableStack(ingotItem, 1),
				new AnvilOutput(new ItemStack(reinforcedBlock, 2)))
				.setTier(tier)
				.setOverlay(OverlayType.CONSTRUCTION);
		// 回收：2 强化金属块 → 1 金属锭（对齐原版 deco_* 4→1 铁砧回收逻辑，严格 0.5 锭/块且绝无刷物品漏洞）
		AnvilConstructionRecipe recycle = new AnvilConstructionRecipe(
				new ComparableStack(reinforcedBlock, 2),
				new AnvilOutput[] { new AnvilOutput(new ItemStack(ingotItem, 1)) })
				.setTier(tier)
				.setOverlay(OverlayType.RECYCLING);
		AnvilRecipes.constructionRecipes.add(build);
		AnvilRecipes.constructionRecipes.add(recycle);
		ADDED_ANVIL.add(build);
		ADDED_ANVIL.add(recycle);
	}

	private static void uninstallAnvilRecipes() {
		if(ADDED_ANVIL.isEmpty()) return;
		if(AnvilRecipes.constructionRecipes != null) {
			AnvilRecipes.constructionRecipes.removeAll(ADDED_ANVIL);
		}
		ADDED_ANVIL.clear();
	}

	// =========================================================================
	// 2. 电炉 / 熔炉（FurnaceRecipes，严格 1 物品 → 1 物品）
	// =========================================================================

	private static void installSmeltingRecipes() {
		if(CoreboundBlocks.vesicular_rock != null) {
			addSmelting(new ItemStack(CoreboundBlocks.vesicular_rock, 1), new ItemStack(Blocks.stone, 1), 0.1F);
		}
		if(CoreboundBlocks.sublimate_dust != null) {
			addSmelting(new ItemStack(CoreboundBlocks.sublimate_dust, 1), new ItemStack(Items.redstone, 1), 0.2F);
		}
		if(CoreboundBlocks.sublimate_cluster != null && ModItems.sulfur != null) {
			addSmelting(new ItemStack(CoreboundBlocks.sublimate_cluster, 1), new ItemStack(ModItems.sulfur, 1), 0.1F);
		}
	}

	private static void addSmelting(ItemStack in, ItemStack out, float xp) {
		FurnaceRecipes.smelting().func_151394_a(in, out, xp);
		ADDED_SMELTING.add(in.copy());
	}

	@SuppressWarnings("unchecked")
	private static void uninstallSmeltingRecipes() {
		if(ADDED_SMELTING.isEmpty()) return;
		Map<ItemStack, ItemStack> map = (Map<ItemStack, ItemStack>) FurnaceRecipes.smelting().getSmeltingList();
		if(map != null) {
			Iterator<Map.Entry<ItemStack, ItemStack>> it = map.entrySet().iterator();
			while(it.hasNext()) {
				Map.Entry<ItemStack, ItemStack> e = it.next();
				ItemStack k = e.getKey();
				if(k == null) continue;
				for(int i = 0; i < ADDED_SMELTING.size(); i++) {
					ItemStack target = ADDED_SMELTING.get(i);
					if(k.getItem() == target.getItem() && k.getItemDamage() == target.getItemDamage()) {
						it.remove();
						break;
					}
				}
			}
		}
		ADDED_SMELTING.clear();
	}

	// =========================================================================
	// 3. 粉碎机（ShredderRecipes，严格 1 物品 → 1 物品，前期基础保底线）
	// =========================================================================

	private static void installShredderRecipes() {
		if(ShredderRecipes.shredderRecipes == null) return;
		if(CoreboundBlocks.vesicular_rock != null) {
			putShredder(new ComparableStack(CoreboundBlocks.vesicular_rock), new ItemStack(Blocks.gravel, 1));
		}
		if(CoreboundBlocks.sublimate_rock != null && CoreboundBlocks.sublimate_dust != null) {
			putShredder(new ComparableStack(CoreboundBlocks.sublimate_rock), new ItemStack(CoreboundBlocks.sublimate_dust, 1));
		}
		if(CoreboundBlocks.evaporite_rock != null && ModItems.powder_limestone != null) {
			putShredder(new ComparableStack(CoreboundBlocks.evaporite_rock), new ItemStack(ModItems.powder_limestone, 1));
		}
		if(CoreboundBlocks.ringwoodite_rock != null) {
			putShredder(new ComparableStack(CoreboundBlocks.ringwoodite_rock), new ItemStack(Blocks.sand, 1));
		}
		if(CoreboundBlocks.ringwoodite_crystal != null && CoreboundBlocks.ringwoodite_dust != null) {
			putShredder(new ComparableStack(CoreboundBlocks.ringwoodite_crystal), new ItemStack(CoreboundBlocks.ringwoodite_dust, 1));
		}
		if(CoreboundBlocks.gas_cavity_rock != null && ModItems.powder_coal != null) {
			putShredder(new ComparableStack(CoreboundBlocks.gas_cavity_rock), new ItemStack(ModItems.powder_coal, 1));
		}
		if(CoreboundBlocks.silicate_slag != null && ModItems.powder_quartz != null) {
			putShredder(new ComparableStack(CoreboundBlocks.silicate_slag), new ItemStack(ModItems.powder_quartz, 1));
		}
		if(CoreboundBlocks.graphite_shale != null && ModItems.powder_coal != null) {
			putShredder(new ComparableStack(CoreboundBlocks.graphite_shale), new ItemStack(ModItems.powder_coal, 2));
		}
		ShredderRecipes.neiShredderRecipes = null;
	}

	private static void putShredder(ComparableStack key, ItemStack out) {
		if(!SHREDDER_BACKUP.containsKey(key)) {
			ItemStack prev = ShredderRecipes.shredderRecipes.get(key);
			SHREDDER_BACKUP.put(key, prev != null ? prev.copy() : SENTINEL_ITEM_ABSENT);
		}
		ShredderRecipes.shredderRecipes.put(key, out.copy());
	}

	private static void uninstallShredderRecipes() {
		if(SHREDDER_BACKUP.isEmpty()) return;
		if(ShredderRecipes.shredderRecipes != null) {
			for(Map.Entry<ComparableStack, ItemStack> e : SHREDDER_BACKUP.entrySet()) {
				if(e.getValue() == SENTINEL_ITEM_ABSENT) {
					ShredderRecipes.shredderRecipes.remove(e.getKey());
				} else {
					ShredderRecipes.shredderRecipes.put(e.getKey(), e.getValue());
				}
			}
			ShredderRecipes.neiShredderRecipes = null;
		}
		SHREDDER_BACKUP.clear();
	}

	// =========================================================================
	// 4. 石磨（RockMillRecipes）：L1–L2 地心岩石干磨（0 水耗救急）+ 湿磨（耗水高产 + 胶体）
	// =========================================================================

	private static void installRockMillRecipes() {
		final int power = 25;
		final int duraDry = 140;
		final int duraWet = 100;

		// ---- A. 干磨路线（0 水耗，适合前期水资源紧张时过渡，产出偏低） ----
		if(CoreboundBlocks.vesicular_rock != null && ModItems.powder_iron != null && ModItems.nugget_silicon != null) {
			regRockMill(new GenericRecipe("mnga.corebound.rock.vesicular.dry").setup(duraDry, power)
					.inputItems(new ComparableStack(CoreboundBlocks.vesicular_rock, 1))
					.outputItems(
							new ChanceOutput(new ItemStack(Blocks.gravel, 1), 0.85F),
							new ChanceOutput(new ItemStack(ModItems.powder_iron, 1), 0.15F),
							new ChanceOutput(new ItemStack(ModItems.nugget_silicon, 1), 0.10F)
					).setIconToFirstIngredient());
		}

		if(CoreboundBlocks.sublimate_rock != null && ModItems.powder_copper != null && ModItems.powder_lead != null) {
			regRockMill(new GenericRecipe("mnga.corebound.rock.sublimate.dry").setup(duraDry, power)
					.inputItems(new ComparableStack(CoreboundBlocks.sublimate_rock, 1))
					.outputItems(
							new ChanceOutput(new ItemStack(Items.redstone, 1), 0.60F),
							new ChanceOutput(new ItemStack(ModItems.powder_copper, 1), 0.45F),
							new ChanceOutput(new ItemStack(ModItems.powder_lead, 1), 0.25F)
					).setIconToFirstIngredient());
		}

		if(CoreboundBlocks.evaporite_rock != null && ModItems.powder_limestone != null && ModItems.niter != null) {
			regRockMill(new GenericRecipe("mnga.corebound.rock.evaporite.dry").setup(duraDry, power)
					.inputItems(new ComparableStack(CoreboundBlocks.evaporite_rock, 1))
					.outputItems(
							new ChanceOutput(new ItemStack(ModItems.powder_limestone, 1), 0.80F),
							new ChanceOutput(new ItemStack(ModItems.niter, 1), 0.20F)
					).setIconToFirstIngredient());
		}

		if(CoreboundBlocks.ringwoodite_rock != null && ModItems.powder_iron != null && ModItems.powder_aluminium != null) {
			regRockMill(new GenericRecipe("mnga.corebound.rock.ringwoodite.dry").setup(duraDry, power)
					.inputItems(new ComparableStack(CoreboundBlocks.ringwoodite_rock, 1))
					.outputItems(
							new ChanceOutput(new ItemStack(Blocks.sand, 1), 0.70F),
							new ChanceOutput(new ItemStack(ModItems.powder_iron, 1), 0.30F),
							new ChanceOutput(new ItemStack(ModItems.powder_aluminium, 1), 0.20F)
					).setIconToFirstIngredient());
		}

		if(CoreboundBlocks.gas_cavity_rock != null && ModItems.powder_coal != null && ModItems.sulfur != null) {
			regRockMill(new GenericRecipe("mnga.corebound.rock.gascavity.dry").setup(duraDry, power)
					.inputItems(new ComparableStack(CoreboundBlocks.gas_cavity_rock, 1))
					.outputItems(
							new ChanceOutput(new ItemStack(ModItems.powder_coal, 1), 0.80F),
							new ChanceOutput(new ItemStack(ModItems.sulfur, 1), 0.25F)
					).setIconToFirstIngredient());
		}

		// ---- B. 湿磨路线（消耗水 250 mB → 产胶体 250 mB，全面增产并副产稀有盐/氟/氯/硅） ----
		if(CoreboundBlocks.vesicular_rock != null && ModItems.powder_iron != null
				&& ModItems.powder_copper != null && ModItems.powder_aluminium != null) {
			regRockMill(new GenericRecipe("mnga.corebound.rock.vesicular.wet").setup(duraWet, power)
					.inputItems(new ComparableStack(CoreboundBlocks.vesicular_rock, 1))
					.inputFluids(new FluidStack(Fluids.WATER, 250))
					.outputFluids(new FluidStack(Fluids.COLLOID, 250))
					.outputItems(
							new ChanceOutput(new ItemStack(Blocks.sand, 1), 1.0F),
							new ChanceOutput(new ItemStack(ModItems.powder_iron, 1), 0.45F),
							new ChanceOutputMulti(
									new ChanceOutput(new ItemStack(ModItems.powder_copper, 1), 58),
									new ChanceOutput(new ItemStack(ModItems.powder_aluminium, 1), 42))
					).setIconToFirstIngredient());
		}

		if(CoreboundBlocks.sublimate_rock != null && ModItems.powder_copper != null
				&& ModItems.powder_lead != null && ModItems.sulfur != null) {
			regRockMill(new GenericRecipe("mnga.corebound.rock.sublimate.wet").setup(duraWet, power)
					.inputItems(new ComparableStack(CoreboundBlocks.sublimate_rock, 1))
					.inputFluids(new FluidStack(Fluids.WATER, 250))
					.outputFluids(new FluidStack(Fluids.COLLOID, 250))
					.outputItems(
							new ChanceOutput(new ItemStack(Items.redstone, 1), 1.0F),
							new ChanceOutput(new ItemStack(ModItems.powder_copper, 1), 0.85F),
							new ChanceOutputMulti(
									new ChanceOutput(new ItemStack(ModItems.powder_lead, 1), 55),
									new ChanceOutput(new ItemStack(ModItems.sulfur, 1), 45))
					).setIconToFirstIngredient());
		}

		if(CoreboundBlocks.evaporite_rock != null && ModItems.powder_limestone != null
				&& ModItems.niter != null && ModItems.fluorite != null && ModItems.powder_chlorocalcite != null) {
			regRockMill(new GenericRecipe("mnga.corebound.rock.evaporite.wet").setup(duraWet, power)
					.inputItems(new ComparableStack(CoreboundBlocks.evaporite_rock, 1))
					.inputFluids(new FluidStack(Fluids.WATER, 250))
					.outputFluids(new FluidStack(Fluids.COLLOID, 250))
					.outputItems(
							new ChanceOutput(new ItemStack(ModItems.powder_limestone, 1), 1.0F),
							new ChanceOutput(new ItemStack(ModItems.niter, 1), 0.35F),
							new ChanceOutputMulti(
									new ChanceOutput(new ItemStack(ModItems.fluorite, 1), 0.65F, 54),
									new ChanceOutput(new ItemStack(ModItems.powder_chlorocalcite, 1), 0.65F, 46))
					).setIconToFirstIngredient());
		}

		if(CoreboundBlocks.silicate_slag != null && ModItems.powder_quartz != null
				&& ModItems.nugget_silicon != null && ModItems.powder_iron != null) {
			regRockMill(new GenericRecipe("mnga.corebound.rock.slag.wet").setup(duraWet, power)
					.inputItems(new ComparableStack(CoreboundBlocks.silicate_slag, 1))
					.inputFluids(new FluidStack(Fluids.WATER, 250))
					.outputFluids(new FluidStack(Fluids.COLLOID, 250))
					.outputItems(
							new ChanceOutput(new ItemStack(ModItems.powder_quartz, 1), 0.70F),
							new ChanceOutput(new ItemStack(ModItems.nugget_silicon, 2), 0.65F),
							new ChanceOutput(new ItemStack(ModItems.powder_iron, 1), 0.35F)
					).setIconToFirstIngredient());
		}

		// ---- C. 含水林伍德石磨粉（暴露晶格 OH⁻ 供化工厂酸促脱羟，禁止直接液化白嫖水） ----
		if(CoreboundBlocks.ringwoodite_crystal != null && CoreboundBlocks.ringwoodite_dust != null && ModItems.powder_quartz != null) {
			regRockMill(new GenericRecipe("mnga.corebound.rock.ringwoodite_crystal.dry").setup(duraDry, power)
					.inputItems(new ComparableStack(CoreboundBlocks.ringwoodite_crystal, 1))
					.outputItems(
							new ChanceOutput(new ItemStack(CoreboundBlocks.ringwoodite_dust, 1), 0.90F),
							new ChanceOutput(new ItemStack(ModItems.powder_quartz, 1), 0.20F)
					).setIconToFirstIngredient());

			regRockMill(new GenericRecipe("mnga.corebound.rock.ringwoodite_crystal.wet").setup(duraWet, power)
					.inputItems(new ComparableStack(CoreboundBlocks.ringwoodite_crystal, 1))
					.inputFluids(new FluidStack(Fluids.WATER, 250))
					.outputFluids(new FluidStack(Fluids.COLLOID, 250))
					.outputItems(
							new ChanceOutput(new ItemStack(CoreboundBlocks.ringwoodite_dust, 1), 1.0F),
							new ChanceOutput(new ItemStack(CoreboundBlocks.ringwoodite_dust, 1), 0.85F),
							new ChanceOutput(new ItemStack(ModItems.powder_quartz, 1), 0.40F)
					).setIconToFirstIngredient());
		}

		// ---- D. L3 液固界带三大矿岩「石磨」干/湿磨线（前期低效保底，成品锭与大宗稀土让位给高炉与洗矿机） ----
		if(CoreboundBlocks.graphite_shale != null && ModItems.powder_coal != null
				&& ModItems.coke != null && ModItems.sulfur != null
				&& com.makentmgreatagain.init.ModItems.powder_graphite != null) {
			regRockMill(new GenericRecipe("mnga.corebound.rock.graphite_shale.dry").setup(duraDry, power)
					.inputItems(new ComparableStack(CoreboundBlocks.graphite_shale, 1))
					.outputItems(
							new ChanceOutput(new ItemStack(ModItems.powder_coal, 1), 0.90F),
							new ChanceOutput(new ItemStack(ModItems.coke, 1, EnumCokeType.COAL.ordinal()), 0.35F),
							new ChanceOutput(new ItemStack(ModItems.sulfur, 1), 0.25F)
					).setIconToFirstIngredient());

			regRockMill(new GenericRecipe("mnga.corebound.rock.graphite_shale.wet").setup(duraWet, power)
					.inputItems(new ComparableStack(CoreboundBlocks.graphite_shale, 1))
					.inputFluids(new FluidStack(Fluids.WATER, 250))
					.outputFluids(new FluidStack(Fluids.COLLOID, 250))
					.outputItems(
							new ChanceOutput(new ItemStack(com.makentmgreatagain.init.ModItems.powder_graphite, 1), 0.80F),
							new ChanceOutput(new ItemStack(ModItems.coke, 1, EnumCokeType.COAL.ordinal()), 0.85F),
							new ChanceOutput(new ItemStack(ModItems.sulfur, 1), 0.40F)
					).setIconToFirstIngredient());
		}

		if(CoreboundBlocks.heavy_metal_vein != null && ModItems.powder_tungsten != null
				&& ModItems.powder_lead != null && ModItems.powder_cobalt != null
				&& ModItems.powder_lanthanium != null && ModItems.powder_neodymium != null && ModItems.powder_zirconium != null) {
			regRockMill(new GenericRecipe("mnga.corebound.rock.heavy_metal.dry").setup(duraDry, power)
					.inputItems(new ComparableStack(CoreboundBlocks.heavy_metal_vein, 1))
					.outputItems(
							new ChanceOutput(new ItemStack(ModItems.powder_tungsten, 1), 0.45F),
							new ChanceOutput(new ItemStack(ModItems.powder_lead, 1), 0.55F),
							new ChanceOutput(new ItemStack(ModItems.powder_cobalt, 1), 0.25F)
					).setIconToFirstIngredient());

			regRockMill(new GenericRecipe("mnga.corebound.rock.heavy_metal.wet").setup(duraWet, power)
					.inputItems(new ComparableStack(CoreboundBlocks.heavy_metal_vein, 1))
					.inputFluids(new FluidStack(Fluids.WATER, 250))
					.outputFluids(new FluidStack(Fluids.COLLOID, 250))
					.outputItems(
							new ChanceOutput(new ItemStack(ModItems.powder_tungsten, 1), 0.70F),
							new ChanceOutput(new ItemStack(ModItems.powder_cobalt, 1), 0.45F),
							new ChanceOutputMulti(
									new ChanceOutput(new ItemStack(ModItems.powder_lanthanium, 1), 0.15F, 35),
									new ChanceOutput(new ItemStack(ModItems.powder_neodymium, 1), 0.15F, 35),
									new ChanceOutput(new ItemStack(ModItems.powder_zirconium, 1), 0.15F, 30))
					).setIconToFirstIngredient());
		}

		if(CoreboundBlocks.pitchblende_vein != null && ModItems.powder_uranium != null
				&& ModItems.powder_thorium != null && ModItems.powder_lead != null && ModItems.powder_ra226 != null) {
			regRockMill(new GenericRecipe("mnga.corebound.rock.pitchblende.dry").setup(duraDry, power)
					.inputItems(new ComparableStack(CoreboundBlocks.pitchblende_vein, 1))
					.outputItems(
							new ChanceOutput(new ItemStack(ModItems.powder_uranium, 1), 0.40F),
							new ChanceOutput(new ItemStack(ModItems.powder_thorium, 1), 0.40F),
							new ChanceOutput(new ItemStack(ModItems.powder_lead, 1), 0.35F)
					).setIconToFirstIngredient());

			regRockMill(new GenericRecipe("mnga.corebound.rock.pitchblende.wet").setup(duraWet, power)
					.inputItems(new ComparableStack(CoreboundBlocks.pitchblende_vein, 1))
					.inputFluids(new FluidStack(Fluids.WATER, 250))
					.outputFluids(new FluidStack(Fluids.COLLOID, 250))
					.outputItems(
							new ChanceOutput(new ItemStack(ModItems.powder_uranium, 1), 0.80F),
							new ChanceOutput(new ItemStack(ModItems.powder_thorium, 1), 0.80F),
							new ChanceOutput(new ItemStack(ModItems.powder_ra226, 1), 0.30F)
					).setIconToFirstIngredient());
		}

		// ---- E. L4 地幔玄武岩「石磨」干/湿磨线（大宗石棉粉 + 硼砂 + 铍/硼补给） ----
		if(CoreboundBlocks.mantle_basalt != null && ModItems.powder_asbestos != null
				&& ModItems.powder_quartz != null && ModItems.powder_iron != null) {
			regRockMill(new GenericRecipe("mnga.corebound.rock.mantle_basalt.dry").setup(duraDry, power)
					.inputItems(new ComparableStack(CoreboundBlocks.mantle_basalt, 1))
					.outputItems(
							new ChanceOutput(new ItemStack(ModItems.powder_asbestos, 1), 0.40F),
							new ChanceOutput(new ItemStack(ModItems.powder_quartz, 1), 0.40F),
							new ChanceOutput(new ItemStack(ModItems.powder_iron, 1), 0.30F)
					).setIconToFirstIngredient());

			if(ModItems.powder_borax != null && ModItems.powder_beryllium != null && ModItems.powder_boron != null) {
				regRockMill(new GenericRecipe("mnga.corebound.rock.mantle_basalt.wet").setup(duraWet, power)
						.inputItems(new ComparableStack(CoreboundBlocks.mantle_basalt, 1))
						.inputFluids(new FluidStack(Fluids.WATER, 250))
						.outputFluids(new FluidStack(Fluids.COLLOID, 250))
						.outputItems(
								new ChanceOutput(new ItemStack(ModItems.powder_asbestos, 1), 0.85F),
								new ChanceOutput(new ItemStack(ModItems.powder_borax, 1), 0.45F),
								new ChanceOutputMulti(
										new ChanceOutput(new ItemStack(ModItems.powder_beryllium, 1), 50),
										new ChanceOutput(new ItemStack(ModItems.powder_boron, 1), 50))
						).setIconToFirstIngredient());
			}
		}
	}

	private static void regRockMill(GenericRecipe rec) {
		String id = rec.getInternalName();
		removeGeneric(RockMillRecipes.INSTANCE, id);
		RockMillRecipes.INSTANCE.register(rec);
		ADDED_ROCKMILL_IDS.add(id);
	}

	private static void uninstallRockMillRecipes() {
		for(String id : ADDED_ROCKMILL_IDS) {
			removeGeneric(RockMillRecipes.INSTANCE, id);
		}
		ADDED_ROCKMILL_IDS.clear();
	}

	// =========================================================================
	// 4b. 复式炼焦炉（CombinationRecipes，Tier 1 免电干馏/焙烧，1 物品 → 1 物品 + 1 流体）
	// =========================================================================

	private static void installCombinationRecipes() {
		if(CombinationRecipes.recipes == null) return;
		FluidType so2 = (ModFluids.SULFUR_DIOXIDE != null && ModFluids.SULFUR_DIOXIDE.type != null)
				? ModFluids.SULFUR_DIOXIDE.type : null;
		// L1 热蚀凝华岩免电焙烧脱硫：专出红石 + 二氧化硫（与粉碎机出凝华矿粉错开定位）
		if(CoreboundBlocks.sublimate_rock != null && so2 != null) {
			putCombination(new ComparableStack(CoreboundBlocks.sublimate_rock),
					new Pair<ItemStack, FluidStack>(new ItemStack(Items.redstone, 1), new FluidStack(so2, 300)));
		}
		// L2 高压瓦斯蚀岩免电干馏：前期低效保底，产煤焦炭 + 少量天然气（大宗天然气让位地下钻井）
		if(CoreboundBlocks.gas_cavity_rock != null && ModItems.coke != null) {
			putCombination(new ComparableStack(CoreboundBlocks.gas_cavity_rock),
					new Pair<ItemStack, FluidStack>(new ItemStack(ModItems.coke, 1, EnumCokeType.COAL.ordinal()),
							new FluidStack(Fluids.GAS, 250)));
		}
		// L3 深地石墨页岩免电干馏：只出粗石墨粉 + 合成气（成品石墨锭让位给高炉）
		if(CoreboundBlocks.graphite_shale != null && com.makentmgreatagain.init.ModItems.powder_graphite != null) {
			putCombination(new ComparableStack(CoreboundBlocks.graphite_shale),
					new Pair<ItemStack, FluidStack>(new ItemStack(com.makentmgreatagain.init.ModItems.powder_graphite, 1),
							new FluidStack(Fluids.SYNGAS, 300)));
		}
		// L3 斜裂石墨断片免电干馏：零星石墨锭（无副产流体）
		if(CoreboundBlocks.shale_spike != null && ModItems.ingot_graphite != null) {
			putCombination(new ComparableStack(CoreboundBlocks.shale_spike),
					new Pair<ItemStack, FluidStack>(new ItemStack(ModItems.ingot_graphite, 1), null));
		}
		// L4 地幔玄武岩免电热解：只出石棉粉 + 二氧化硫（成品石棉板需自行烧制）
		if(CoreboundBlocks.mantle_basalt != null && ModItems.powder_asbestos != null && so2 != null) {
			putCombination(new ComparableStack(CoreboundBlocks.mantle_basalt),
					new Pair<ItemStack, FluidStack>(new ItemStack(ModItems.powder_asbestos, 1), new FluidStack(so2, 150)));
		}
	}

	private static void putCombination(ComparableStack key, Pair<ItemStack, FluidStack> out) {
		if(!COMBINATION_BACKUP.containsKey(key)) {
			Pair<ItemStack, FluidStack> prev = CombinationRecipes.recipes.get(key);
			COMBINATION_BACKUP.put(key, prev != null ? prev : SENTINEL_COMBO_ABSENT);
		}
		CombinationRecipes.recipes.put(key, out);
	}

	private static void uninstallCombinationRecipes() {
		if(COMBINATION_BACKUP.isEmpty()) return;
		if(CombinationRecipes.recipes != null) {
			for(Map.Entry<Object, Pair<ItemStack, FluidStack>> e : COMBINATION_BACKUP.entrySet()) {
				if(e.getValue() == SENTINEL_COMBO_ABSENT) {
					CombinationRecipes.recipes.remove(e.getKey());
				} else {
					CombinationRecipes.recipes.put(e.getKey(), e.getValue());
				}
			}
		}
		COMBINATION_BACKUP.clear();
	}

	// =========================================================================
	// 4c. 分馏塔（FractionRecipes，Tier 1 免电连续塔：地心岩气两级分馏脱硫并拆分液氮与二氧化碳）
	// =========================================================================

	private static void installFractionRecipes() {
		if(FractionRecipes.fractions == null) return;
		FluidType rockGas = (ModFluids.COREBOUND_ROCK_GAS != null && ModFluids.COREBOUND_ROCK_GAS.type != null)
				? ModFluids.COREBOUND_ROCK_GAS.type : null;
		FluidType desulfurizedGas = (ModFluids.DESULFURIZED_ROCK_GAS != null && ModFluids.DESULFURIZED_ROCK_GAS.type != null)
				? ModFluids.DESULFURIZED_ROCK_GAS.type : null;
		FluidType so2 = (ModFluids.SULFUR_DIOXIDE != null && ModFluids.SULFUR_DIOXIDE.type != null)
				? ModFluids.SULFUR_DIOXIDE.type : null;
		FluidType nitrogen = (ModFluids.NITROGEN != null && ModFluids.NITROGEN.type != null)
				? ModFluids.NITROGEN.type : null;

		// 一级分馏：地心岩气 100 → 脱硫岩气 75 + 二氧化硫 25
		if(rockGas != null && desulfurizedGas != null && so2 != null) {
			if(!FRACTION_BACKUP.containsKey(rockGas)) {
				Pair<FluidStack, FluidStack> prev = FractionRecipes.fractions.get(rockGas);
				FRACTION_BACKUP.put(rockGas, prev != null ? prev : SENTINEL_FRACTION_ABSENT);
			}
			FractionRecipes.fractions.put(rockGas,
					new Pair<FluidStack, FluidStack>(new FluidStack(desulfurizedGas, 75), new FluidStack(so2, 25)));
		}

		// 二级分馏：脱硫岩气 100 → 液氮 65 + 二氧化碳 35（严格对齐地心室外 65% N₂ / 35% CO₂ 大气设定）
		if(desulfurizedGas != null && nitrogen != null && Fluids.CARBONDIOXIDE != null) {
			if(!FRACTION_BACKUP.containsKey(desulfurizedGas)) {
				Pair<FluidStack, FluidStack> prev = FractionRecipes.fractions.get(desulfurizedGas);
				FRACTION_BACKUP.put(desulfurizedGas, prev != null ? prev : SENTINEL_FRACTION_ABSENT);
			}
			FractionRecipes.fractions.put(desulfurizedGas,
					new Pair<FluidStack, FluidStack>(new FluidStack(nitrogen, 65), new FluidStack(Fluids.CARBONDIOXIDE, 35)));
		}
	}

	private static void uninstallFractionRecipes() {
		if(FRACTION_BACKUP.isEmpty()) return;
		if(FractionRecipes.fractions != null) {
			for(Map.Entry<FluidType, Pair<FluidStack, FluidStack>> e : FRACTION_BACKUP.entrySet()) {
				if(e.getValue() == SENTINEL_FRACTION_ABSENT) {
					FractionRecipes.fractions.remove(e.getKey());
				} else {
					FractionRecipes.fractions.put(e.getKey(), e.getValue());
				}
			}
		}
		FRACTION_BACKUP.clear();
	}

	// =========================================================================
	// 4d. 工业搅拌机（MixerRecipes，并行简化线：混制硫酸 / 林伍德石粉速溶纯水，不卡主线）
	// =========================================================================

	private static final class CoreboundMixerRecipe extends MixerRecipes.MixerRecipe {
		CoreboundMixerRecipe(int output, int processTime, FluidStack in1, FluidStack in2, AStack solid) {
			super(output, processTime);
			if(in1 != null) this.setStack1(in1);
			if(in2 != null) this.setStack2(in2);
			if(solid != null) this.setSolid(solid);
		}
	}

	private static void installMixerRecipes() {
		if(MixerRecipes.recipes == null) return;
		FluidType so2 = (ModFluids.SULFUR_DIOXIDE != null && ModFluids.SULFUR_DIOXIDE.type != null)
				? ModFluids.SULFUR_DIOXIDE.type : null;
		if(so2 == null) return;

		appendMixer(Fluids.SULFURIC_ACID, new CoreboundMixerRecipe(
				1_000, 60, new FluidStack(so2, 500), new FluidStack(Fluids.PEROXIDE, 500), null));

		if(CoreboundBlocks.ringwoodite_dust != null) {
			appendMixer(Fluids.WATER, new CoreboundMixerRecipe(
					1_000, 90, new FluidStack(so2, 400), null, new ComparableStack(CoreboundBlocks.ringwoodite_dust, 2)));
		}
		// L1 凝华盐屑垂锥速溶：+ 水 200 → 硫酸 200（前期零星应急补酸）
		if(CoreboundBlocks.sublimate_cluster != null) {
			appendMixer(Fluids.SULFURIC_ACID, new CoreboundMixerRecipe(
					200, 50, new FluidStack(Fluids.WATER, 200), null, new ComparableStack(CoreboundBlocks.sublimate_cluster, 1)));
		}
		// L2 幽蓝林伍德晶刺速溶：免磨粉 + 二氧化硫 200 → 水 350（野外拾荒应急补水）
		if(CoreboundBlocks.ringwoodite_spire != null) {
			appendMixer(Fluids.WATER, new CoreboundMixerRecipe(
					350, 60, new FluidStack(so2, 200), null, new ComparableStack(CoreboundBlocks.ringwoodite_spire, 1)));
		}
	}

	private static void appendMixer(FluidType outType, MixerRecipes.MixerRecipe rec) {
		MixerRecipes.MixerRecipe[] existing = MixerRecipes.recipes.get(outType);
		if(existing != null) {
			for(int i = 0; i < existing.length; i++) {
				MixerRecipes.MixerRecipe cur = existing[i];
				if(cur instanceof CoreboundMixerRecipe && cur.output == rec.output
						&& cur.processTime == rec.processTime
						&& ((cur.solidInput == null && rec.solidInput == null)
								|| (cur.solidInput != null && cur.solidInput.equals(rec.solidInput)))) {
					return;
				}
			}
		}
		int baseLen = existing != null ? existing.length : 0;
		MixerRecipes.MixerRecipe[] merged = new MixerRecipes.MixerRecipe[baseLen + 1];
		if(baseLen > 0) System.arraycopy(existing, 0, merged, 0, baseLen);
		merged[baseLen] = rec;
		MixerRecipes.recipes.put(outType, merged);

		List<MixerRecipes.MixerRecipe> tracked = ADDED_MIXER.get(outType);
		if(tracked == null) {
			tracked = new ArrayList<MixerRecipes.MixerRecipe>(2);
			ADDED_MIXER.put(outType, tracked);
		}
		tracked.add(rec);
	}

	private static void uninstallMixerRecipes() {
		if(ADDED_MIXER.isEmpty()) return;
		if(MixerRecipes.recipes != null) {
			for(Map.Entry<FluidType, List<MixerRecipes.MixerRecipe>> e : ADDED_MIXER.entrySet()) {
				FluidType key = e.getKey();
				MixerRecipes.MixerRecipe[] cur = MixerRecipes.recipes.get(key);
				if(cur == null) continue;
				IdentityHashMap<MixerRecipes.MixerRecipe, Boolean> toRemove =
						new IdentityHashMap<MixerRecipes.MixerRecipe, Boolean>();
				for(MixerRecipes.MixerRecipe r : e.getValue()) toRemove.put(r, Boolean.TRUE);
				List<MixerRecipes.MixerRecipe> kept = new ArrayList<MixerRecipes.MixerRecipe>(cur.length);
				for(MixerRecipes.MixerRecipe r : cur) {
					if(!toRemove.containsKey(r)) kept.add(r);
				}
				if(kept.isEmpty()) MixerRecipes.recipes.remove(key);
				else MixerRecipes.recipes.put(key, kept.toArray(new MixerRecipes.MixerRecipe[kept.size()]));
			}
		}
		ADDED_MIXER.clear();
	}

	// =========================================================================
	// 9. Post-Desh & 后期专业大机提产升级（纯可选高产福利，绝不卡主线）
	//    - 矿物酸化器（需 Desh）：黑烟囱/沉淀翻倍酸浸
	//    - 催化重整器（后期）：地心岩气三路全组分榨干（多出一股天然气）
	//    - 加氢装置（后期）：费托催化加氢合成原油高产版（+65% 转化率）
	// =========================================================================

	@SuppressWarnings("unchecked")
	private static Map<Pair<AStack, FluidType>, CrystallizerRecipes.CrystallizerRecipe> getCrystallizerMap() {
		try {
			Field f = CrystallizerRecipes.class.getDeclaredField("recipes");
			f.setAccessible(true);
			return (Map<Pair<AStack, FluidType>, CrystallizerRecipes.CrystallizerRecipe>) f.get(null);
		} catch(Throwable ex) {
			MakeNTMGreatAgain.LOG.error("[Corebound] Failed to access CrystallizerRecipes.recipes", ex);
			return null;
		}
	}

	private static void installCrystallizerUpgradeRecipes() {
		Map<Pair<AStack, FluidType>, CrystallizerRecipes.CrystallizerRecipe> map = getCrystallizerMap();
		if(map == null || CoreboundBlocks.vent_precipitate == null) return;

		// 1) 超临界热液黑烟囱 + 硫酸 500 → 热液重金属沉淀 ×4（较化工厂 ×2 直接翻倍）
		if(CoreboundBlocks.supercritical_vent != null) {
			ComparableStack inKey = new ComparableStack(CoreboundBlocks.supercritical_vent);
			Pair<AStack, FluidType> pk = new Pair<AStack, FluidType>(inKey, Fluids.SULFURIC_ACID);
			if(!map.containsKey(pk)) {
				CrystallizerRecipes.registerRecipe(inKey,
						new CrystallizerRecipes.CrystallizerRecipe(new ItemStack(CoreboundBlocks.vent_precipitate, 4), 120).prod(0.10F),
						new FluidStack(Fluids.SULFURIC_ACID, 500));
				ADDED_CRYSTALLIZER_KEYS.add(pk);
			}
		}
		// 2) 热液重金属沉淀 ×1 + 硝酸 300 → Desh混合物 ×2（较化工厂 2→2 直接翻倍且更省酸）
		if(ModItems.powder_desh_mix != null) {
			ComparableStack inKey = new ComparableStack(CoreboundBlocks.vent_precipitate);
			Pair<AStack, FluidType> pk = new Pair<AStack, FluidType>(inKey, Fluids.NITRIC_ACID);
			if(!map.containsKey(pk)) {
				CrystallizerRecipes.registerRecipe(inKey,
						new CrystallizerRecipes.CrystallizerRecipe(new ItemStack(ModItems.powder_desh_mix, 2), 140).prod(0.10F),
						new FluidStack(Fluids.NITRIC_ACID, 300));
				ADDED_CRYSTALLIZER_KEYS.add(pk);
			}
		}
		// 3) L4 火山凝晶岩 + 硝酸 500 → 稀土晶体 ×1（较化工厂 2→1 直接省一半矿并带 15% 附产）
		if(CoreboundBlocks.volcanic_crystal_ore != null && ModItems.crystal_rare != null) {
			ComparableStack inKey = new ComparableStack(CoreboundBlocks.volcanic_crystal_ore);
			Pair<AStack, FluidType> pk = new Pair<AStack, FluidType>(inKey, Fluids.NITRIC_ACID);
			if(!map.containsKey(pk)) {
				CrystallizerRecipes.registerRecipe(inKey,
						new CrystallizerRecipes.CrystallizerRecipe(new ItemStack(ModItems.crystal_rare, 1), 160).prod(0.15F),
						new FluidStack(Fluids.NITRIC_ACID, 500));
				ADDED_CRYSTALLIZER_KEYS.add(pk);
			}
		}
		// 4) L4 应力黑曜石壳 + 硫酸 500 → 铍晶体 ×1（对接原版电解机熔盐电解线）
		if(CoreboundBlocks.stress_obsidian != null && ModItems.crystal_beryllium != null) {
			ComparableStack inKey = new ComparableStack(CoreboundBlocks.stress_obsidian);
			Pair<AStack, FluidType> pk = new Pair<AStack, FluidType>(inKey, Fluids.SULFURIC_ACID);
			if(!map.containsKey(pk)) {
				CrystallizerRecipes.registerRecipe(inKey,
						new CrystallizerRecipes.CrystallizerRecipe(new ItemStack(ModItems.crystal_beryllium, 1), 160).prod(0.10F),
						new FluidStack(Fluids.SULFURIC_ACID, 500));
				ADDED_CRYSTALLIZER_KEYS.add(pk);
			}
		}
		// 5) C1：L2 后钙钛矿岩 + 碱液 500 → 青金石晶体 ×1（HBM 原生离心机出青金石粉×8 + 钴粉×1 + 方钠石×2）
		if(CoreboundBlocks.ringwoodite_rock != null && ModItems.crystal_lapis != null && Fluids.LYE != null) {
			ComparableStack inKey = new ComparableStack(CoreboundBlocks.ringwoodite_rock);
			Pair<AStack, FluidType> pk = new Pair<AStack, FluidType>(inKey, Fluids.LYE);
			if(!map.containsKey(pk)) {
				CrystallizerRecipes.registerRecipe(inKey,
						new CrystallizerRecipes.CrystallizerRecipe(new ItemStack(ModItems.crystal_lapis, 1), 160).prod(0.10F),
						new FluidStack(Fluids.LYE, 500));
				ADDED_CRYSTALLIZER_KEYS.add(pk);
			}
		}
		// 6) C2/C3：L3 深地重晶脉岩 → 硫酸出钨晶体 / 硝酸出钴晶体（对接 HBM 电解机与离心机增产线）
		if(CoreboundBlocks.heavy_metal_vein != null) {
			if(ModItems.crystal_tungsten != null) {
				ComparableStack inKey = new ComparableStack(CoreboundBlocks.heavy_metal_vein);
				Pair<AStack, FluidType> pk = new Pair<AStack, FluidType>(inKey, Fluids.SULFURIC_ACID);
				if(!map.containsKey(pk)) {
					CrystallizerRecipes.registerRecipe(inKey,
							new CrystallizerRecipes.CrystallizerRecipe(new ItemStack(ModItems.crystal_tungsten, 1), 180).prod(0.10F),
							new FluidStack(Fluids.SULFURIC_ACID, 500));
					ADDED_CRYSTALLIZER_KEYS.add(pk);
				}
			}
			if(ModItems.crystal_cobalt != null) {
				ComparableStack inKey = new ComparableStack(CoreboundBlocks.heavy_metal_vein);
				Pair<AStack, FluidType> pk = new Pair<AStack, FluidType>(inKey, Fluids.NITRIC_ACID);
				if(!map.containsKey(pk)) {
					CrystallizerRecipes.registerRecipe(inKey,
							new CrystallizerRecipes.CrystallizerRecipe(new ItemStack(ModItems.crystal_cobalt, 1), 180).prod(0.10F),
							new FluidStack(Fluids.NITRIC_ACID, 500));
					ADDED_CRYSTALLIZER_KEYS.add(pk);
				}
			}
		}
		// 7) C4/C5：L3 地幔沥青铀钍脉 → 硫酸出铀晶体 / 硝酸出钍晶体
		if(CoreboundBlocks.pitchblende_vein != null) {
			if(ModItems.crystal_uranium != null) {
				ComparableStack inKey = new ComparableStack(CoreboundBlocks.pitchblende_vein);
				Pair<AStack, FluidType> pk = new Pair<AStack, FluidType>(inKey, Fluids.SULFURIC_ACID);
				if(!map.containsKey(pk)) {
					CrystallizerRecipes.registerRecipe(inKey,
							new CrystallizerRecipes.CrystallizerRecipe(new ItemStack(ModItems.crystal_uranium, 1), 180).prod(0.10F),
							new FluidStack(Fluids.SULFURIC_ACID, 500));
					ADDED_CRYSTALLIZER_KEYS.add(pk);
				}
			}
			if(ModItems.crystal_thorium != null) {
				ComparableStack inKey = new ComparableStack(CoreboundBlocks.pitchblende_vein);
				Pair<AStack, FluidType> pk = new Pair<AStack, FluidType>(inKey, Fluids.NITRIC_ACID);
				if(!map.containsKey(pk)) {
					CrystallizerRecipes.registerRecipe(inKey,
							new CrystallizerRecipes.CrystallizerRecipe(new ItemStack(ModItems.crystal_thorium, 1), 180).prod(0.10F),
							new FluidStack(Fluids.NITRIC_ACID, 500));
					ADDED_CRYSTALLIZER_KEYS.add(pk);
				}
			}
		}
		// 8) 地幔玄武岩 ×4 + 有机溶剂 500 mB → 硼砂 ×4（中后期硼砂量产线）
		if(CoreboundBlocks.mantle_basalt != null && ModItems.powder_borax != null && Fluids.SOLVENT != null) {
			ComparableStack inKey = new ComparableStack(CoreboundBlocks.mantle_basalt);
			Pair<AStack, FluidType> pk = new Pair<AStack, FluidType>(inKey, Fluids.SOLVENT);
			if(!map.containsKey(pk)) {
				CrystallizerRecipes.registerRecipe(inKey,
						new CrystallizerRecipes.CrystallizerRecipe(new ItemStack(ModItems.powder_borax, 4), 200).setReq(4).prod(0.10F),
						new FluidStack(Fluids.SOLVENT, 500));
				ADDED_CRYSTALLIZER_KEYS.add(pk);
			}
		}
	}

	@SuppressWarnings("unchecked")
	private static Map<AStack, Integer> getCrystallizerAmountsMap() {
		try {
			Field f = CrystallizerRecipes.class.getDeclaredField("amounts");
			f.setAccessible(true);
			return (Map<AStack, Integer>) f.get(null);
		} catch(Throwable ignored) {
			return null;
		}
	}

	private static void uninstallCrystallizerUpgradeRecipes() {
		if(ADDED_CRYSTALLIZER_KEYS.isEmpty()) return;
		Map<Pair<AStack, FluidType>, CrystallizerRecipes.CrystallizerRecipe> map = getCrystallizerMap();
		Map<AStack, Integer> amounts = getCrystallizerAmountsMap();
		for(Pair<AStack, FluidType> k : ADDED_CRYSTALLIZER_KEYS) {
			if(map != null) map.remove(k);
			if(amounts != null && k != null && k.getKey() != null) amounts.remove(k.getKey());
		}
		ADDED_CRYSTALLIZER_KEYS.clear();
	}

	private static void installReformingUpgradeRecipes() {
		if(ReformingRecipes.recipes == null) return;
		FluidType rockGas = (ModFluids.COREBOUND_ROCK_GAS != null && ModFluids.COREBOUND_ROCK_GAS.type != null)
				? ModFluids.COREBOUND_ROCK_GAS.type : null;
		FluidType so2 = (ModFluids.SULFUR_DIOXIDE != null && ModFluids.SULFUR_DIOXIDE.type != null)
				? ModFluids.SULFUR_DIOXIDE.type : null;
		if(rockGas != null && so2 != null) {
			if(!REFORMING_BACKUP.containsKey(rockGas)) {
				Triplet<FluidStack, FluidStack, FluidStack> prev = ReformingRecipes.recipes.get(rockGas);
				REFORMING_BACKUP.put(rockGas, prev != null ? prev : SENTINEL_TRIPLET_ABSENT);
			}
			// 催化重整器（后期升级）：地心岩气 100 → 二氧化碳 50 + 二氧化硫 35 + 天然气 35
			ReformingRecipes.recipes.put(rockGas, new Triplet<FluidStack, FluidStack, FluidStack>(
					new FluidStack(Fluids.CARBONDIOXIDE, 50),
					new FluidStack(so2, 35),
					new FluidStack(Fluids.GAS, 35)));
		}
	}

	private static void uninstallReformingUpgradeRecipes() {
		if(REFORMING_BACKUP.isEmpty()) return;
		if(ReformingRecipes.recipes != null) {
			for(Map.Entry<FluidType, Triplet<FluidStack, FluidStack, FluidStack>> e : REFORMING_BACKUP.entrySet()) {
				if(e.getValue() == SENTINEL_TRIPLET_ABSENT) ReformingRecipes.recipes.remove(e.getKey());
				else ReformingRecipes.recipes.put(e.getKey(), e.getValue());
			}
		}
		REFORMING_BACKUP.clear();
	}

	private static void installHydrotreatingUpgradeRecipes() {
		if(HydrotreatingRecipes.recipes == null) return;
		if(!HYDROTREATING_BACKUP.containsKey(Fluids.SYNGAS)) {
			Triplet<FluidStack, FluidStack, FluidStack> prev = HydrotreatingRecipes.recipes.get(Fluids.SYNGAS);
			HYDROTREATING_BACKUP.put(Fluids.SYNGAS, prev != null ? prev : SENTINEL_TRIPLET_ABSENT);
		}
		// 加氢装置（后期升级）：费托加氢合成原油高效版 —— 合成气 100 + 液氢 50 → 原油 110 + 水 40（比化工厂转化率高 65%+）
		HydrotreatingRecipes.recipes.put(Fluids.SYNGAS, new Triplet<FluidStack, FluidStack, FluidStack>(
				new FluidStack(Fluids.HYDROGEN, 50, 1),
				new FluidStack(Fluids.OIL, 110),
				new FluidStack(Fluids.WATER, 40)));
	}

	private static void uninstallHydrotreatingUpgradeRecipes() {
		if(HYDROTREATING_BACKUP.isEmpty()) return;
		if(HydrotreatingRecipes.recipes != null) {
			for(Map.Entry<FluidType, Triplet<FluidStack, FluidStack, FluidStack>> e : HYDROTREATING_BACKUP.entrySet()) {
				if(e.getValue() == SENTINEL_TRIPLET_ABSENT) HydrotreatingRecipes.recipes.remove(e.getKey());
				else HydrotreatingRecipes.recipes.put(e.getKey(), e.getValue());
			}
		}
		HYDROTREATING_BACKUP.clear();
	}

	// =========================================================================
	// 5. 工业液化机（LiquefactionRecipes，严格 1 物品 → 1 流体）
	// =========================================================================

	private static void installLiquefactionRecipes() {
		if(LiquefactionRecipes.recipes == null) return;
		// 注：含水林伍德石内部封存的是晶格羟基 OH⁻，严禁直接液化机白嫖出水；改由磨粉 + 化工厂酸促质子化脱羟释放结构水
		if(CoreboundBlocks.gas_cavity_rock != null) {
			putLiquefaction(new ComparableStack(CoreboundBlocks.gas_cavity_rock), new FluidStack(Fluids.GAS, 400));
		}
		if(ModItems.cinnebar != null) {
			ComparableStack key = new ComparableStack(ModItems.cinnebar);
			if(!LiquefactionRecipes.recipes.containsKey(key)) {
				putLiquefaction(key, new FluidStack(Fluids.MERCURY, 100));
			}
		}
		// L4 地幔玄武岩 / 炽裂熔渣泡液化产岩浆（稳定热流体源）
		if(CoreboundBlocks.mantle_basalt != null) {
			putLiquefaction(new ComparableStack(CoreboundBlocks.mantle_basalt), new FluidStack(Fluids.LAVA, 500));
		}
		if(CoreboundBlocks.ember_spire != null) {
			putLiquefaction(new ComparableStack(CoreboundBlocks.ember_spire), new FluidStack(Fluids.LAVA, 350));
		}
	}

	private static void putLiquefaction(ComparableStack key, FluidStack out) {
		if(!LIQUEFACTION_BACKUP.containsKey(key)) {
			FluidStack prev = LiquefactionRecipes.recipes.get(key);
			LIQUEFACTION_BACKUP.put(key, prev != null ? prev : SENTINEL_FLUID_ABSENT);
		}
		LiquefactionRecipes.recipes.put(key, out);
	}

	private static void uninstallLiquefactionRecipes() {
		if(LIQUEFACTION_BACKUP.isEmpty()) return;
		if(LiquefactionRecipes.recipes != null) {
			for(Map.Entry<Object, FluidStack> e : LIQUEFACTION_BACKUP.entrySet()) {
				if(e.getValue() == SENTINEL_FLUID_ABSENT) {
					LiquefactionRecipes.recipes.remove(e.getKey());
				} else {
					LiquefactionRecipes.recipes.put(e.getKey(), e.getValue());
				}
			}
		}
		LIQUEFACTION_BACKUP.clear();
	}

	// =========================================================================
	// 5b. 工业固化机（SolidificationRecipes）：二氧化碳 2,000 mB → 干冰块 ×1（前期过剩 CO₂ 转相变冷源）
	// =========================================================================

	private static void installSolidificationRecipes() {
		if(SolidificationRecipes.recipes == null || CoreboundBlocks.dry_ice == null) return;
		if(!SOLIDIFICATION_BACKUP.containsKey(Fluids.CARBONDIOXIDE)) {
			Pair<Integer, ItemStack> prev = SolidificationRecipes.recipes.get(Fluids.CARBONDIOXIDE);
			SOLIDIFICATION_BACKUP.put(Fluids.CARBONDIOXIDE, prev != null ? prev : SENTINEL_SOLID_ABSENT);
		}
		SolidificationRecipes.recipes.put(Fluids.CARBONDIOXIDE,
				new Pair<Integer, ItemStack>(Integer.valueOf(2_000), new ItemStack(CoreboundBlocks.dry_ice, 1)));

		// 熔融铁镍流体急冷铸锭（基础铁回收线）：1,000 mB → 铁锭 ×3
		FluidType feNi = (ModFluids.COREBOUND_IRON_NICKEL != null && ModFluids.COREBOUND_IRON_NICKEL.type != null)
				? ModFluids.COREBOUND_IRON_NICKEL.type : null;
		if(feNi != null) {
			if(!SOLIDIFICATION_BACKUP.containsKey(feNi)) {
				Pair<Integer, ItemStack> prev = SolidificationRecipes.recipes.get(feNi);
				SOLIDIFICATION_BACKUP.put(feNi, prev != null ? prev : SENTINEL_SOLID_ABSENT);
			}
			SolidificationRecipes.recipes.put(feNi,
					new Pair<Integer, ItemStack>(Integer.valueOf(1_000), new ItemStack(Items.iron_ingot, 3)));
		}
	}

	private static void uninstallSolidificationRecipes() {
		if(SOLIDIFICATION_BACKUP.isEmpty()) return;
		if(SolidificationRecipes.recipes != null) {
			for(Map.Entry<FluidType, Pair<Integer, ItemStack>> e : SOLIDIFICATION_BACKUP.entrySet()) {
				if(e.getValue() == SENTINEL_SOLID_ABSENT) {
					SolidificationRecipes.recipes.remove(e.getKey());
				} else {
					SolidificationRecipes.recipes.put(e.getKey(), e.getValue());
				}
			}
		}
		SOLIDIFICATION_BACKUP.clear();
	}

	// =========================================================================
	// 6. 高炉（BlastFurnaceRecipesNT，2 物品 → 1 物品）：炽热硅盐熔渣碳热产硅
	// =========================================================================

	private static void installBlastFurnaceRecipes() {
		if(CoreboundBlocks.silicate_slag != null && ModItems.nugget_silicon != null) {
			if(ModItems.powder_coal != null) {
				GenericRecipeNoPower r1 = (GenericRecipeNoPower) new GenericRecipeNoPower("mnga.corebound.blast.slag_silicon_coal")
						.setDuration(400)
						.inputItems(new ComparableStack(CoreboundBlocks.silicate_slag, 1), new ComparableStack(ModItems.powder_coal, 1))
						.outputItems(new ItemStack(ModItems.nugget_silicon, 3));
				regBlast(r1);
			}
			GenericRecipeNoPower r2 = (GenericRecipeNoPower) new GenericRecipeNoPower("mnga.corebound.blast.slag_silicon_charcoal")
					.setDuration(400)
					.inputItems(new ComparableStack(CoreboundBlocks.silicate_slag, 1), new ComparableStack(Items.coal, 1, 1))
					.outputItems(new ItemStack(ModItems.nugget_silicon, 3));
			regBlast(r2);
		}
		// L3 深地石墨页岩高炉烧结：2 块 + 焦炭/木炭 → 3 石墨锭（高于免电炼焦炉粗粉线，扭转倒挂）
		if(CoreboundBlocks.graphite_shale != null && ModItems.ingot_graphite != null) {
			if(ModItems.coke != null) {
				GenericRecipeNoPower g1 = (GenericRecipeNoPower) new GenericRecipeNoPower("mnga.corebound.blast.shale_graphite_coke")
						.setDuration(500)
						.inputItems(new ComparableStack(CoreboundBlocks.graphite_shale, 2),
								new ComparableStack(ModItems.coke, 1, EnumCokeType.COAL.ordinal()))
						.outputItems(new ItemStack(ModItems.ingot_graphite, 3));
				regBlast(g1);
			}
			GenericRecipeNoPower g2 = (GenericRecipeNoPower) new GenericRecipeNoPower("mnga.corebound.blast.shale_graphite_charcoal")
					.setDuration(500)
					.inputItems(new ComparableStack(CoreboundBlocks.graphite_shale, 2), new ComparableStack(Items.coal, 1, 1))
					.outputItems(new ItemStack(ModItems.ingot_graphite, 3));
			regBlast(g2);
		}
		// L2 幽蓝林伍德晶刺无水热脱羟：+ 煤粉 → 硅粒 ×2
		if(CoreboundBlocks.ringwoodite_spire != null && ModItems.powder_coal != null && ModItems.nugget_silicon != null) {
			GenericRecipeNoPower rSpire = (GenericRecipeNoPower) new GenericRecipeNoPower("mnga.corebound.blast.ringwoodite_spire_silicon")
					.setDuration(300)
					.inputItems(new ComparableStack(CoreboundBlocks.ringwoodite_spire, 1), new ComparableStack(ModItems.powder_coal, 1))
					.outputItems(new ItemStack(ModItems.nugget_silicon, 2));
			regBlast(rSpire);
		}
	}

	private static void regBlast(GenericRecipeNoPower rec) {
		String id = rec.getInternalName();
		removeGeneric(BlastFurnaceRecipesNT.INSTANCE, id);
		BlastFurnaceRecipesNT.INSTANCE.register(rec);
		ADDED_BLAST_IDS.add(id);
	}

	private static void uninstallBlastFurnaceRecipes() {
		for(String id : ADDED_BLAST_IDS) {
			removeGeneric(BlastFurnaceRecipesNT.INSTANCE, id);
		}
		ADDED_BLAST_IDS.clear();
	}

	// =========================================================================
	// 7. 化工厂（ChemicalPlantRecipes，严格 <=3 输入/输出物品与 <=3 输入/输出流体）
	// =========================================================================

	private static void installChemicalPlantRecipes() {
		FluidType so2 = (ModFluids.SULFUR_DIOXIDE != null && ModFluids.SULFUR_DIOXIDE.type != null)
				? ModFluids.SULFUR_DIOXIDE.type : null;

		// 1b) 含水林伍德石粉 OH⁻ 酸促质子化脱羟（Phase 1-2 化工厂闭环：H⁺ 中和晶格 OH⁻ 释放结构水 + 铁硅残渣；SO2+H2O2 制硫酸统一收归工业搅拌机与吸收塔去重）
		if(CoreboundBlocks.ringwoodite_dust != null && ModItems.powder_iron != null && ModItems.nugget_silicon != null) {
			// 二氧化硫路线（直连「地心岩气」分离产出的二氧化硫）：林伍德石粉 ×2 + 二氧化硫 400 → 水 1800 + 铁粉 ×1 + 硅粒 ×2 + 硫粉 ×1
			if(so2 != null && ModItems.sulfur != null) {
				regChem(new GenericRecipe("mnga.corebound.chem.ringwoodite_so2_water").setup(100, 400)
						.inputItems(new ComparableStack(CoreboundBlocks.ringwoodite_dust, 2))
						.inputFluids(new FluidStack(so2, 400))
						.outputFluids(new FluidStack(Fluids.WATER, 1_800))
						.outputItems(
								new ItemStack(ModItems.powder_iron, 1),
								new ItemStack(ModItems.nugget_silicon, 2),
								new ItemStack(ModItems.sulfur, 1))
						.setIconToFirstIngredient());
			}
			// 硫酸高产路线（强酸彻底中和晶格 OH⁻）：林伍德石粉 ×2 + 硫酸 400 → 水 2400 + 铁粉 ×2 + 硅粒 ×3
			regChem(new GenericRecipe("mnga.corebound.chem.ringwoodite_h2so4_water").setup(100, 450)
					.inputItems(new ComparableStack(CoreboundBlocks.ringwoodite_dust, 2))
					.inputFluids(new FluidStack(Fluids.SULFURIC_ACID, 400))
					.outputFluids(new FluidStack(Fluids.WATER, 2_400))
					.outputItems(
							new ItemStack(ModItems.powder_iron, 2),
							new ItemStack(ModItems.nugget_silicon, 3))
					.setIconToFirstIngredient());
		}

		// 2) 无油橡胶硫化：乳胶 ×2 + 二氧化硫 200 → 橡胶锭 ×2
		if(ModItems.ball_resin != null && ModItems.ingot_rubber != null && so2 != null) {
			regChem(new GenericRecipe("mnga.corebound.chem.rubber_vulcanize").setup(60, 200)
					.inputItems(new ComparableStack(ModItems.ball_resin, 2))
					.inputFluids(new FluidStack(so2, 200))
					.outputItems(new ItemStack(ModItems.ingot_rubber, 2))
					.setIconToFirstIngredient());
		}

		// 3) 地下煤粉气化：煤粉 ×2 + 蒸汽 1000 → 合成气 1500 + 煤焦炭 ×1
		if(ModItems.powder_coal != null && ModItems.coke != null) {
			regChem(new GenericRecipe("mnga.corebound.chem.coal_gasification").setup(100, 400)
					.inputItems(new ComparableStack(ModItems.powder_coal, 2))
					.inputFluids(new FluidStack(Fluids.STEAM, 1_000))
					.outputFluids(new FluidStack(Fluids.SYNGAS, 1_500))
					.outputItems(new ItemStack(ModItems.coke, 1, EnumCokeType.COAL.ordinal()))
					.setIconToFirstIngredient());
		}

		// 4) 费托无油合成烃（严格 3 流体输出）：合成气 1500 + 天然气 500 → 石油气 700 + 不饱和烃 400 + 轻油 600
		regChem(new GenericRecipe("mnga.corebound.chem.fischer_tropsch_oilfree").setup(120, 600)
				.inputFluids(new FluidStack(Fluids.SYNGAS, 1_500), new FluidStack(Fluids.GAS, 500))
				.outputFluids(
						new FluidStack(Fluids.PETROLEUM, 700),
						new FluidStack(Fluids.UNSATURATEDS, 400),
						new FluidStack(Fluids.LIGHTOIL, 600))
				.setIconToFirstIngredient());

		// 5) 费托芳烃支线：合成气 1200 + 石油气 400 → 芳香烃 500 + 轻油 400 + 水 300
		regChem(new GenericRecipe("mnga.corebound.chem.fischer_tropsch_aromatics").setup(100, 500)
				.inputFluids(new FluidStack(Fluids.SYNGAS, 1_200), new FluidStack(Fluids.PETROLEUM, 400))
				.outputFluids(
						new FluidStack(Fluids.AROMATICS, 500),
						new FluidStack(Fluids.LIGHTOIL, 400),
						new FluidStack(Fluids.WATER, 300))
				.setIconToFirstIngredient());

		// 5b) 费托加氢合成原油（消化电解制氧副产的液氢，彻底打通无天然石油下全套 HBM 炼油/分馏/裂解/减压树！）
		regChem(new GenericRecipe("mnga.corebound.chem.fischer_tropsch_crude").setup(120, 600)
				.inputFluids(new FluidStack(Fluids.SYNGAS, 1_500), new FluidStack(Fluids.HYDROGEN, 1_000))
				.outputFluids(
						new FluidStack(Fluids.OIL, 1_000),
						new FluidStack(Fluids.WATER, 500))
				.setIconToFirstIngredient());

		// 6) 热液重金属沉淀获取（捕集罩机器未加前的过渡酸浸）：黑烟囱 / 硅盐熔渣 + 硫酸 → 热液重金属沉淀
		if(CoreboundBlocks.vent_precipitate != null) {
			if(CoreboundBlocks.supercritical_vent != null && ModItems.sulfur != null) {
				regChem(new GenericRecipe("mnga.corebound.chem.vent_leach").setup(120, 500)
						.inputItems(new ComparableStack(CoreboundBlocks.supercritical_vent, 1))
						.inputFluids(new FluidStack(Fluids.SULFURIC_ACID, 500))
						.outputItems(
								new ItemStack(CoreboundBlocks.vent_precipitate, 2),
								new ItemStack(ModItems.sulfur, 1))
						.outputFluids(new FluidStack(Fluids.WATER, 500))
						.setIconToFirstIngredient());
			}
			if(CoreboundBlocks.silicate_slag != null && ModItems.nugget_silicon != null) {
				regChem(new GenericRecipe("mnga.corebound.chem.slag_leach").setup(100, 400)
						.inputItems(new ComparableStack(CoreboundBlocks.silicate_slag, 2))
						.inputFluids(new FluidStack(Fluids.SULFURIC_ACID, 400))
						.outputItems(
								new ItemStack(CoreboundBlocks.vent_precipitate, 1),
								new ItemStack(ModItems.nugget_silicon, 2))
						.outputFluids(new FluidStack(Fluids.WATER, 400))
						.setIconToFirstIngredient());
			}
			// 7a) 热液硝浸提 Desh 混合物：热液重金属沉淀 ×2 + 硝酸 400 → Desh混合物 ×2 + 钛粉 ×1 + 金粉 ×1
			if(ModItems.powder_desh_mix != null && ModItems.powder_titanium != null && ModItems.powder_gold != null) {
				regChem(new GenericRecipe("mnga.corebound.chem.precipitate_desh_mix").setup(140, 800)
						.inputItems(new ComparableStack(CoreboundBlocks.vent_precipitate, 2))
						.inputFluids(new FluidStack(Fluids.NITRIC_ACID, 400))
						.outputItems(
								new ItemStack(ModItems.powder_desh_mix, 2),
								new ItemStack(ModItems.powder_titanium, 1),
								new ItemStack(ModItems.powder_gold, 1))
						.setIconToFirstIngredient());
			}
			// 7b) 热液硫汞直出 DeshReady 混合物：热液重金属沉淀 ×2 + 硫酸 500 + 水银 500 → DeshReady混合物 ×2 + 钛粉 ×2 + 金粉 ×2
			if(ModItems.powder_desh_ready != null && ModItems.powder_titanium != null && ModItems.powder_gold != null) {
				regChem(new GenericRecipe("mnga.corebound.chem.precipitate_desh_ready").setup(160, 1_000)
						.inputItems(new ComparableStack(CoreboundBlocks.vent_precipitate, 2))
						.inputFluids(
								new FluidStack(Fluids.SULFURIC_ACID, 500),
								new FluidStack(Fluids.MERCURY, 500))
						.outputItems(
								new ItemStack(ModItems.powder_desh_ready, 2),
								new ItemStack(ModItems.powder_titanium, 2),
								new ItemStack(ModItems.powder_gold, 2))
						.setIcon(new ItemStack(ModItems.powder_desh_ready, 1)));
			}
		}

		// 8) L4 火山凝晶岩强酸溶壳：×2 + 硝酸 600 → 稀土晶体 ×1 + 硫粉 ×2 + 岩浆 250（绝不走粉碎机直出火山宝石）
		if(CoreboundBlocks.volcanic_crystal_ore != null && ModItems.crystal_rare != null && ModItems.sulfur != null) {
			regChem(new GenericRecipe("mnga.corebound.chem.volcanic_crystal_nitric").setup(160, 1_000)
					.inputItems(new ComparableStack(CoreboundBlocks.volcanic_crystal_ore, 2))
					.inputFluids(new FluidStack(Fluids.NITRIC_ACID, 600))
					.outputItems(
							new ItemStack(ModItems.crystal_rare, 1),
							new ItemStack(ModItems.sulfur, 2))
					.outputFluids(new FluidStack(Fluids.LAVA, 250))
					.setIconToFirstIngredient());
		}

		// 9) L4 应力黑曜石壳氟硝混酸压浸：×2 + 氟石粉 ×1 + 硝酸 500 → 钻石粉 ×1 + 铍粉 ×1 + 锂粉 ×1
		if(CoreboundBlocks.stress_obsidian != null && ModItems.fluorite != null
				&& ModItems.powder_diamond != null && ModItems.powder_beryllium != null && ModItems.powder_lithium != null) {
			regChem(new GenericRecipe("mnga.corebound.chem.stress_obsidian_leach").setup(180, 1_200)
					.inputItems(
							new ComparableStack(CoreboundBlocks.stress_obsidian, 2),
							new ComparableStack(ModItems.fluorite, 1))
					.inputFluids(new FluidStack(Fluids.NITRIC_ACID, 500))
					.outputItems(
							new ItemStack(ModItems.powder_diamond, 1),
							new ItemStack(ModItems.powder_beryllium, 1),
							new ItemStack(ModItems.powder_lithium, 1))
					.setIconToFirstIngredient());
		}

		// 10) L4 熔融铁镍外核流体精炼（严格仅产 铁 / 镍[航天版动态挂接] / 钴 / 铂）
		FluidType feNi = (ModFluids.COREBOUND_IRON_NICKEL != null && ModFluids.COREBOUND_IRON_NICKEL.type != null)
				? ModFluids.COREBOUND_IRON_NICKEL.type : null;
		Item platPowder = com.makentmgreatagain.init.ModItems.powder_platinum;
		if(feNi != null && ModItems.powder_iron != null && ModItems.powder_cobalt != null && platPowder != null) {
			// 10a) 通用酸浸精炼（铁 + 钴 + 铂）
			regChem(new GenericRecipe("mnga.corebound.chem.iron_nickel_refine").setup(160, 1_200)
					.inputFluids(
							new FluidStack(feNi, 1_000),
							new FluidStack(Fluids.SULFURIC_ACID, 500))
					.outputItems(
							new ItemStack(ModItems.powder_iron, 3),
							new ItemStack(ModItems.powder_cobalt, 2),
							new ItemStack(platPowder, 1))
					.outputFluids(new FluidStack(Fluids.STEAM, 500))
					.setIconToFirstIngredient());

			// 10b) 航天版含镍分离线（运行时检测矿辞 dustNickel/ingotNickel，有镍自动挂接，零硬依赖）
			ItemStack nickelOut = resolveSpaceNickelOutput(2);
			FluidType crudePlat = (ModFluids.CRUDE_PLATINUM != null && ModFluids.CRUDE_PLATINUM.type != null)
					? ModFluids.CRUDE_PLATINUM.type : null;
			if(nickelOut != null) {
				GenericRecipe niRec = new GenericRecipe("mnga.corebound.chem.iron_nickel_space_refine").setup(180, 1_500)
						.inputFluids(
								new FluidStack(feNi, 1_000),
								new FluidStack(Fluids.NITRIC_ACID, 500))
						.outputItems(
								new ItemStack(ModItems.powder_iron, 2),
								nickelOut,
								new ItemStack(ModItems.powder_cobalt, 1));
				if(crudePlat != null) {
					niRec.outputFluids(new FluidStack(crudePlat, 250));
				}
				niRec.setIconToFirstIngredient();
				regChem(niRec);
			}
		}
		// 11) H1 人工群青合成（青金石 / 青金石粉 / 方钠石工业量产线，不靠纯挖矿）
		if(ModItems.powder_aluminium != null && ModItems.powder_quartz != null && ModItems.sulfur != null
				&& ModItems.powder_lapis != null && ModItems.gem_sodalite != null && Fluids.LYE != null) {
			regChem(new GenericRecipe("mnga.corebound.chem.lapis_ultramarine").setup(140, 600)
					.inputItems(
							new ComparableStack(ModItems.powder_aluminium, 2),
							new ComparableStack(ModItems.powder_quartz, 2),
							new ComparableStack(ModItems.sulfur, 2))
					.inputFluids(new FluidStack(Fluids.LYE, 500))
					.outputItems(
							new ItemStack(Items.dye, 4, 4),
							new ItemStack(ModItems.powder_lapis, 2),
							new ItemStack(ModItems.gem_sodalite, 1))
					.setIcon(new ItemStack(Items.dye, 1, 4)));
		}
	}

	// =========================================================================
	// 7b. 大型催化化工厂（LargeChemicalFactoryRecipes 独占，退出落日七号存档即卸载）
	// =========================================================================

	private static void installLargeChemicalRecipes() {
		uninstallLargeChemicalRecipes();

		FluidType reformSolvent = (ModFluids.REFORM_SOLVENT != null && ModFluids.REFORM_SOLVENT.type != null)
				? ModFluids.REFORM_SOLVENT.type : null;
		FluidType feNi = (ModFluids.COREBOUND_IRON_NICKEL != null && ModFluids.COREBOUND_IRON_NICKEL.type != null)
				? ModFluids.COREBOUND_IRON_NICKEL.type : null;
		FluidType coreSlurry = (ModFluids.CORE_SLURRY != null && ModFluids.CORE_SLURRY.type != null)
				? ModFluids.CORE_SLURRY.type : null;
		FluidType so2 = (ModFluids.SULFUR_DIOXIDE != null && ModFluids.SULFUR_DIOXIDE.type != null)
				? ModFluids.SULFUR_DIOXIDE.type : null;

		// H2：L4 火山凝晶岩深度萃取（L4 唯一稳定产出稀土精矿 + 重砂精矿 + 火山宝石，使用精制萃矿剂+硝酸杜绝欧罗巴氟磺酸死锁）
		if(CoreboundBlocks.volcanic_crystal_ore != null && reformSolvent != null && Fluids.NITRIC_ACID != null
				&& com.makentmgreatagain.init.ModItems.rare_earth_concentrate != null
				&& com.makentmgreatagain.init.ModItems.heavy_sand_concentrate != null
				&& ModItems.gem_volcanic != null) {
			HeatChemicalRecipe h2 = new HeatChemicalRecipe("mnga.corebound.lchem.volcanic_concentrates", 80_000, 2);
			h2.setupNamed(200, 15_000L)
					.setIcon(com.makentmgreatagain.init.ModItems.rare_earth_concentrate)
					.inputItems(new ComparableStack(CoreboundBlocks.volcanic_crystal_ore, 2))
					.inputFluids(
							new FluidStack(reformSolvent, 800),
							new FluidStack(Fluids.NITRIC_ACID, 400))
					.outputItems(
							new ItemStack(com.makentmgreatagain.init.ModItems.rare_earth_concentrate, 2),
							new ItemStack(com.makentmgreatagain.init.ModItems.heavy_sand_concentrate, 2),
							new ItemStack(ModItems.gem_volcanic, 1))
					.outputFluids(new FluidStack(Fluids.WATER, 300));
			regLargeChem(h2);
		}

		// H3：熔融铁镍流体低效过渡合成高密度地核原浆（4:1 流体消耗 + 火山岩 + 铅粉 + 350k TU，仅作地核开采机前置桥接）
		if(CoreboundBlocks.volcanic_crystal_ore != null && ModItems.powder_lead != null
				&& feNi != null && coreSlurry != null && so2 != null) {
			HeatChemicalRecipe h3 = new HeatChemicalRecipe("mnga.corebound.lchem.iron_nickel_to_slurry", 350_000, 2);
			h3.setupNamed(200, 40_000L)
					.setIcon(com.hbm.items.machine.ItemFluidIcon.make(coreSlurry, 500))
					.inputItems(
							new ComparableStack(CoreboundBlocks.volcanic_crystal_ore, 1),
							new ComparableStack(ModItems.powder_lead, 2))
					.inputFluids(new FluidStack(feNi, 2_000))
					.outputFluids(
							new FluidStack(coreSlurry, 500),
							new FluidStack(so2, 200));
			regLargeChem(h3);
		}

		// H4：地心经验汁高能合成（解决无刷怪塔时地核熔岩开采机槽 0 人造X晶体酸化卡口，并赋予青金石粉终局用途）
		if(ModItems.powder_lapis != null && ModItems.gem_volcanic != null
				&& Fluids.PEROXIDE != null && Fluids.HEAVYWATER != null && Fluids.XPJUICE != null) {
			HeatChemicalRecipe h4 = new HeatChemicalRecipe("mnga.corebound.lchem.xpjuice_synth", 120_000, 1);
			h4.setupNamed(200, 20_000L)
					.setIcon(com.hbm.items.machine.ItemFluidIcon.make(Fluids.XPJUICE, 1_000))
					.inputItems(
							new ComparableStack(ModItems.powder_lapis, 4),
							new ComparableStack(ModItems.gem_volcanic, 1))
					.inputFluids(
							new FluidStack(Fluids.PEROXIDE, 500),
							new FluidStack(Fluids.HEAVYWATER, 500))
					.outputFluids(new FluidStack(Fluids.XPJUICE, 1_000));
			regLargeChem(h4);
		}

		// H5：人工高热荧光合成（落日七号专属萤石粉产线，逆推本体焦炉萤石→硫+氯逻辑，解锁能量粉 / Threx锭 / 仿星器 / Spark粉）
		if(ModItems.sulfur != null && ModItems.powder_fire != null && ModItems.powder_gold != null
				&& Fluids.CHLORINE != null && Fluids.PEROXIDE != null && Fluids.WATER != null) {
			HeatChemicalRecipe h5 = new HeatChemicalRecipe("mnga.corebound.lchem.glowstone_synth", 240_000, 2);
			h5.setupNamed(200, 25_000L)
					.setIcon(Items.glowstone_dust)
					.inputItems(
							new ComparableStack(ModItems.sulfur, 4),
							new ComparableStack(ModItems.powder_fire, 2),
							new ComparableStack(ModItems.powder_gold, 2))
					.inputFluids(
							new FluidStack(Fluids.CHLORINE, 500),
							new FluidStack(Fluids.PEROXIDE, 500))
					.outputItems(new ItemStack(Items.glowstone_dust, 4))
					.outputFluids(new FluidStack(Fluids.WATER, 250));
			regLargeChem(h5);
		}

		// H6：核废料酸溶提取裂变氙气（落日七号专属，强制先运转 ZIRNOX / RBMK 获取裂变废料才能解锁 ICF激光器闪光管）
		if(ModItems.nuclear_waste != null && Fluids.NITRIC_ACID != null
				&& Fluids.XENON != null && Fluids.WASTEFLUID != null) {
			HeatChemicalRecipe h6 = new HeatChemicalRecipe("mnga.corebound.lchem.nuclear_waste_xenon", 180_000, 2);
			h6.setupNamed(240, 30_000L)
					.setIcon(com.hbm.items.machine.ItemFluidIcon.make(Fluids.XENON, 500))
					.inputItems(new ComparableStack(ModItems.nuclear_waste, 4))
					.inputFluids(new FluidStack(Fluids.NITRIC_ACID, 1_000))
					.outputFluids(
							new FluidStack(Fluids.XENON, 500),
							new FluidStack(Fluids.WASTEFLUID, 500));
			regLargeChem(h6);
		}
	}

	private static void regLargeChem(GenericRecipe rec) {
		String id = rec.getInternalName();
		LargeChemicalFactoryRecipes.registerExclusive(rec);
		ADDED_LARGE_CHEM_IDS.add(id);
	}

	private static void uninstallLargeChemicalRecipes() {
		if(ADDED_LARGE_CHEM_IDS.isEmpty()) return;
		for(String id : ADDED_LARGE_CHEM_IDS) {
			LargeChemicalFactoryRecipes.unregisterExclusive(id);
		}
		ADDED_LARGE_CHEM_IDS.clear();
	}
	private static ItemStack resolveSpaceNickelOutput(int count) {
		String[] keys = new String[] { "dustNickel", "ingotNickel" };
		for(int i = 0; i < keys.length; i++) {
			List<ItemStack> ores = OreDictionary.getOres(keys[i]);
			if(ores != null && !ores.isEmpty()) {
				for(int j = 0; j < ores.size(); j++) {
					ItemStack st = ores.get(j);
					if(st != null && st.getItem() != null) {
						ItemStack out = st.copy();
						out.stackSize = count;
						if(out.getItemDamage() == OreDictionary.WILDCARD_VALUE) out.setItemDamage(0);
						return out;
					}
				}
			}
		}
		return null;
	}

	private static void regChem(GenericRecipe rec) {
		String id = rec.getInternalName();
		removeGeneric(ChemicalPlantRecipes.INSTANCE, id);
		ChemicalPlantRecipes.INSTANCE.register(rec);
		ADDED_CHEM_IDS.add(id);
	}

	private static void uninstallChemicalPlantRecipes() {
		for(String id : ADDED_CHEM_IDS) {
			removeGeneric(ChemicalPlantRecipes.INSTANCE, id);
		}
		ADDED_CHEM_IDS.clear();
	}

	// =========================================================================
	// 8. 离心机（CentrifugeRecipes，严格 1 物品 → 最多 4 物品）
	// =========================================================================

	private static void installCentrifugeRecipes() {
		if(CentrifugeRecipes.recipes == null) return;
		if(CoreboundBlocks.vent_precipitate != null && ModItems.powder_gold != null && ModItems.cinnebar != null) {
			ComparableStack key = new ComparableStack(CoreboundBlocks.vent_precipitate);
			if(!CENTRIFUGE_BACKUP.containsKey(key)) {
				ItemStack[] prev = CentrifugeRecipes.recipes.get(key);
				CENTRIFUGE_BACKUP.put(key, prev != null ? prev : SENTINEL_CENTRIFUGE_ABSENT);
			}
			// 免酸粗分选：仅保底金粉 + 朱砂（水银前体），钛粉/钴粉回归洗矿机与化工厂酸浸
			CentrifugeRecipes.recipes.put(key, new ItemStack[] {
					new ItemStack(ModItems.powder_gold, 1),
					new ItemStack(ModItems.cinnebar, 1)
			});
		}
		// L4 炽裂熔渣泡离心分选：红磷粉 + 硅粒（锂粉回归石墨页岩洗矿与应力黑曜石壳压浸）
		if(CoreboundBlocks.ember_spire != null && ModItems.powder_fire != null && ModItems.nugget_silicon != null) {
			ComparableStack key = new ComparableStack(CoreboundBlocks.ember_spire);
			if(!CENTRIFUGE_BACKUP.containsKey(key)) {
				ItemStack[] prev = CentrifugeRecipes.recipes.get(key);
				CENTRIFUGE_BACKUP.put(key, prev != null ? prev : SENTINEL_CENTRIFUGE_ABSENT);
			}
			CentrifugeRecipes.recipes.put(key, new ItemStack[] {
					new ItemStack(ModItems.powder_fire, 1),
					new ItemStack(ModItems.nugget_silicon, 1)
			});
		}
	}

	// =========================================================================
	// 10. 大型电弧炉（ArcFurnaceRecipes）：火山宝石重结晶 + 极压硬壳/破损装甲液相重熔
	// =========================================================================

	private static void installArcFurnaceRecipes() {
		if(ArcFurnaceRecipes.recipeList == null) return;
		// 1) 火山凝晶岩：纯液相直熔 钴 + 钛 + 铌（火山宝石严格锁回大化工厂 H2 与终局 SILEX，禁止电弧炉免酸白嫖）
		if(CoreboundBlocks.volcanic_crystal_ore != null) {
			registerArc(new ComparableStack(CoreboundBlocks.volcanic_crystal_ore),
					new ArcFurnaceRecipe().fluid(
							new MaterialStack(Mats.MAT_COBALT, MaterialShapes.INGOT.q(1)),
							new MaterialStack(Mats.MAT_TITANIUM, MaterialShapes.INGOT.q(1)),
							new MaterialStack(Mats.MAT_NIOBIUM, MaterialShapes.INGOT.q(1))));
		}
		// 2) 应力黑曜石壳：液相熔出 钨（1 锭）+ 铍（1 锭），不再反超 L3 重晶脉岩
		if(CoreboundBlocks.stress_obsidian != null) {
			registerArc(new ComparableStack(CoreboundBlocks.stress_obsidian),
					new ArcFurnaceRecipe().fluid(
							new MaterialStack(Mats.MAT_TUNGSTEN, MaterialShapes.INGOT.q(1)),
							new MaterialStack(Mats.MAT_BERYLLIUM, MaterialShapes.INGOT.q(1))));
		}
		// 3) 落日七号破损装甲：液相回炉熔出 高速钢（半锭）+ 钛（半锭），与钢砧 2→1+1 严格守恒
		if(CoreboundBlocks.wreck_hull != null) {
			registerArc(new ComparableStack(CoreboundBlocks.wreck_hull),
					new ArcFurnaceRecipe().fluid(
							new MaterialStack(Mats.MAT_DURA, MaterialShapes.INGOT.q(1, 2)),
							new MaterialStack(Mats.MAT_TITANIUM, MaterialShapes.INGOT.q(1, 2))));
		}
		// 4) A1：L3 深地重晶脉岩液相直熔 → 熔融钨 1.5 锭 + 熔融钴 1 锭 + 熔融铅 1 锭
		if(CoreboundBlocks.heavy_metal_vein != null) {
			registerArc(new ComparableStack(CoreboundBlocks.heavy_metal_vein),
					new ArcFurnaceRecipe().fluid(
							new MaterialStack(Mats.MAT_TUNGSTEN, MaterialShapes.INGOT.q(3, 2)),
							new MaterialStack(Mats.MAT_COBALT, MaterialShapes.INGOT.q(1)),
							new MaterialStack(Mats.MAT_LEAD, MaterialShapes.INGOT.q(1))));
		}
		// 5) A2：L3 地幔沥青铀钍脉液相直熔 → 熔融铀 1.5 锭 + 熔融钍 1.5 锭 + 熔融铅 1 锭
		if(CoreboundBlocks.pitchblende_vein != null) {
			registerArc(new ComparableStack(CoreboundBlocks.pitchblende_vein),
					new ArcFurnaceRecipe().fluid(
							new MaterialStack(Mats.MAT_URANIUM, MaterialShapes.INGOT.q(3, 2)),
							new MaterialStack(Mats.MAT_THORIUM, MaterialShapes.INGOT.q(3, 2)),
							new MaterialStack(Mats.MAT_LEAD, MaterialShapes.INGOT.q(1))));
		}
		ArcFurnaceRecipes.fastCacheSolid.clear();
		ArcFurnaceRecipes.fastCacheLiquid.clear();
	}

	private static void registerArc(ComparableStack key, ArcFurnaceRecipe recipe) {
		if(recipe.solidOutput != null && ArcFurnaceRecipes.occupiedSolid.contains(key)) return;
		if(recipe.fluidOutput != null && ArcFurnaceRecipes.occupiedLiquid.contains(key)) return;
		Pair<AStack, ArcFurnaceRecipe> entry = new Pair<AStack, ArcFurnaceRecipe>(key, recipe);
		ArcFurnaceRecipes.recipeList.add(entry);
		ADDED_ARC_FURNACE.add(entry);
		if(recipe.solidOutput != null) {
			ArcFurnaceRecipes.occupiedSolid.add(key);
			ADDED_ARC_SOLID_KEYS.add(key);
		}
		if(recipe.fluidOutput != null) {
			ArcFurnaceRecipes.occupiedLiquid.add(key);
			ADDED_ARC_LIQUID_KEYS.add(key);
		}
	}

	private static void uninstallArcFurnaceRecipes() {
		if(ADDED_ARC_FURNACE.isEmpty()) return;
		if(ArcFurnaceRecipes.recipeList != null) {
			ArcFurnaceRecipes.recipeList.removeAll(ADDED_ARC_FURNACE);
		}
		ArcFurnaceRecipes.occupiedSolid.removeAll(ADDED_ARC_SOLID_KEYS);
		ArcFurnaceRecipes.occupiedLiquid.removeAll(ADDED_ARC_LIQUID_KEYS);
		ArcFurnaceRecipes.fastCacheSolid.clear();
		ArcFurnaceRecipes.fastCacheLiquid.clear();
		ADDED_ARC_FURNACE.clear();
		ADDED_ARC_SOLID_KEYS.clear();
		ADDED_ARC_LIQUID_KEYS.clear();
	}

	// =========================================================================
	// 11. 热解炉（PyroOvenRecipes）：高温氯化剥离钻石粉 + 过氧化氢焙烧提钽
	// =========================================================================

	private static void installPyroOvenRecipes() {
		if(PyroOvenRecipes.recipes == null) return;
		if(CoreboundBlocks.stress_obsidian != null && ModItems.powder_diamond != null) {
			PyroOvenRecipe rec = new PyroOvenRecipe(200)
					.in(new ComparableStack(CoreboundBlocks.stress_obsidian, 2))
					.in(new FluidStack(Fluids.CHLORINE, 600))
					.out(new ItemStack(ModItems.powder_diamond, 1));
			PyroOvenRecipes.recipes.add(rec);
			ADDED_PYRO_OVEN.add(rec);
		}
		if(CoreboundBlocks.volcanic_crystal_ore != null && ModItems.powder_tantalium != null) {
			PyroOvenRecipe rec = new PyroOvenRecipe(200)
					.in(new ComparableStack(CoreboundBlocks.volcanic_crystal_ore, 1))
					.in(new FluidStack(Fluids.PEROXIDE, 500))
					.out(new ItemStack(ModItems.powder_tantalium, 1))
					.out(new FluidStack(Fluids.STEAM, 500));
			PyroOvenRecipes.recipes.add(rec);
			ADDED_PYRO_OVEN.add(rec);
		}
		// 熔融铁镍流体热解氯化富集铂与钴（1,000 mB + 氯方解石 ×1 → 铂粉 ×2 + 钴料液 500 mB）
		FluidType feNi = (ModFluids.COREBOUND_IRON_NICKEL != null && ModFluids.COREBOUND_IRON_NICKEL.type != null)
				? ModFluids.COREBOUND_IRON_NICKEL.type : null;
		FluidType coLiq = (ModFluids.COBALT_LIQUOR != null && ModFluids.COBALT_LIQUOR.type != null)
				? ModFluids.COBALT_LIQUOR.type : null;
		Item platPowder = com.makentmgreatagain.init.ModItems.powder_platinum;
		if(feNi != null && coLiq != null && ModItems.powder_chlorocalcite != null && platPowder != null) {
			PyroOvenRecipe rec = new PyroOvenRecipe(220)
					.in(new FluidStack(feNi, 1_000))
					.in(new ComparableStack(ModItems.powder_chlorocalcite, 1))
					.out(new ItemStack(platPowder, 2))
					.out(new FluidStack(coLiq, 500));
			PyroOvenRecipes.recipes.add(rec);
			ADDED_PYRO_OVEN.add(rec);
		}
		// 高压气孔岩拜耳法高温碱溶提铝（接棒 W1 补 T2-T3 大宗铝粉线）：×2 + 碱液 400 → 铝粉 ×3 + 蒸汽 400
		if(CoreboundBlocks.vesicular_rock != null && ModItems.powder_aluminium != null && Fluids.LYE != null) {
			PyroOvenRecipe rec = new PyroOvenRecipe(180)
					.in(new ComparableStack(CoreboundBlocks.vesicular_rock, 2))
					.in(new FluidStack(Fluids.LYE, 400))
					.out(new ItemStack(ModItems.powder_aluminium, 3))
					.out(new FluidStack(Fluids.STEAM, 400));
			PyroOvenRecipes.recipes.add(rec);
			ADDED_PYRO_OVEN.add(rec);
		}
		// 地幔沥青铀钍脉硝解提钍精矿（接棒 W7 对接附属钍线）：×1 + 硝酸 400 → 钍精矿 ×2 + 蒸汽 400
		if(CoreboundBlocks.pitchblende_vein != null && com.makentmgreatagain.init.ModItems.thorium_concentrate != null
				&& Fluids.NITRIC_ACID != null) {
			PyroOvenRecipe rec = new PyroOvenRecipe(200)
					.in(new ComparableStack(CoreboundBlocks.pitchblende_vein, 1))
					.in(new FluidStack(Fluids.NITRIC_ACID, 400))
					.out(new ItemStack(com.makentmgreatagain.init.ModItems.thorium_concentrate, 2))
					.out(new FluidStack(Fluids.STEAM, 400));
			PyroOvenRecipes.recipes.add(rec);
			ADDED_PYRO_OVEN.add(rec);
		}
	}

	private static void uninstallPyroOvenRecipes() {
		if(ADDED_PYRO_OVEN.isEmpty()) return;
		if(PyroOvenRecipes.recipes != null) {
			PyroOvenRecipes.recipes.removeAll(ADDED_PYRO_OVEN);
		}
		ADDED_PYRO_OVEN.clear();
	}

	// =========================================================================
	// 11b. SILEX 激光分离（SILEXRecipes，严格存档隔离、纯提产/分选捷径绝不卡原路线）
	// =========================================================================

	@SuppressWarnings("unchecked")
	private static HashMap<Object, SILEXRecipe> getSilexMap() {
		try {
			Field f = SILEXRecipes.class.getDeclaredField("recipes");
			f.setAccessible(true);
			return (HashMap<Object, SILEXRecipe>) f.get(null);
		} catch(Throwable ex) {
			MakeNTMGreatAgain.LOG.error("[Corebound] Failed to access SILEXRecipes.recipes", ex);
			return null;
		}
	}

	private static void putSilex(HashMap<Object, SILEXRecipe> map, ComparableStack key, SILEXRecipe rec) {
		if(!SILEX_BACKUP.containsKey(key)) {
			SILEXRecipe prev = map.get(key);
			SILEX_BACKUP.put(key, prev != null ? prev : SENTINEL_SILEX_ABSENT);
		}
		map.put(key, rec);
	}

	private static void installSilexRecipes() {
		HashMap<Object, SILEXRecipe> map = getSilexMap();
		if(map == null) return;

		// 1) 地幔沥青铀钍脉（UV 紫外激光，4 次分选/块）：直富集 U-235 粒 / 钍粉 / 钍精矿 / 镭-226 / 铅粉
		if(CoreboundBlocks.pitchblende_vein != null && ModItems.nugget_u235 != null && ModItems.powder_thorium != null
				&& com.makentmgreatagain.init.ModItems.thorium_concentrate != null
				&& ModItems.powder_ra226 != null && ModItems.powder_lead != null) {
			putSilex(map, new ComparableStack(CoreboundBlocks.pitchblende_vein),
					new SILEXRecipe(400, 100, EnumWavelengths.UV)
							.addOut(new ItemStack(ModItems.nugget_u235, 2), 20)
							.addOut(new ItemStack(ModItems.powder_thorium, 1), 30)
							.addOut(new ItemStack(com.makentmgreatagain.init.ModItems.thorium_concentrate, 1), 25)
							.addOut(new ItemStack(ModItems.powder_ra226, 1), 15)
							.addOut(new ItemStack(ModItems.powder_lead, 1), 10));
		}

		// 2) 火山凝晶岩（GAMMA 伽马激光，4 次分选/块）：终局无酸耗精矿裂解（稀土精矿 / 重砂精矿 / 火山宝石 / 钽粉）
		if(CoreboundBlocks.volcanic_crystal_ore != null
				&& com.makentmgreatagain.init.ModItems.rare_earth_concentrate != null
				&& com.makentmgreatagain.init.ModItems.heavy_sand_concentrate != null
				&& ModItems.gem_volcanic != null && ModItems.powder_tantalium != null) {
			putSilex(map, new ComparableStack(CoreboundBlocks.volcanic_crystal_ore),
					new SILEXRecipe(400, 100, EnumWavelengths.GAMMA)
							.addOut(new ItemStack(com.makentmgreatagain.init.ModItems.rare_earth_concentrate, 1), 30)
							.addOut(new ItemStack(com.makentmgreatagain.init.ModItems.heavy_sand_concentrate, 1), 30)
							.addOut(new ItemStack(ModItems.gem_volcanic, 1), 20)
							.addOut(new ItemStack(ModItems.powder_tantalium, 1), 20));
		}

		// 3) 热液重金属沉淀（VISIBLE 可见光，2 次分选/份）：免酸损分选 Desh混合物 / 钛粉 / 金粉 / 朱砂（收率低于酸化器，避免白嫖）
		if(CoreboundBlocks.vent_precipitate != null && ModItems.powder_desh_mix != null
				&& ModItems.powder_titanium != null && ModItems.powder_gold != null && ModItems.cinnebar != null) {
			putSilex(map, new ComparableStack(CoreboundBlocks.vent_precipitate),
					new SILEXRecipe(200, 100, EnumWavelengths.VISIBLE)
							.addOut(new ItemStack(ModItems.powder_desh_mix, 1), 30)
							.addOut(new ItemStack(ModItems.powder_titanium, 1), 25)
							.addOut(new ItemStack(ModItems.powder_gold, 1), 25)
							.addOut(new ItemStack(ModItems.cinnebar, 1), 20));
		}
	}

	private static void uninstallSilexRecipes() {
		if(SILEX_BACKUP.isEmpty()) return;
		HashMap<Object, SILEXRecipe> map = getSilexMap();
		if(map != null) {
			for(Map.Entry<Object, SILEXRecipe> e : SILEX_BACKUP.entrySet()) {
				if(e.getValue() == SENTINEL_SILEX_ABSENT) {
					map.remove(e.getKey());
				} else {
					map.put(e.getKey(), e.getValue());
				}
			}
		}
		SILEX_BACKUP.clear();
	}

	// =========================================================================
	// 12. 锻压机（PressRecipes）：斜裂石墨断片平板压粉
	// =========================================================================

	private static void installPressRecipes() {
		if(PressRecipes.recipes == null) return;
		if(CoreboundBlocks.shale_spike != null && ModItems.powder_coal != null) {
			Pair<AStack, StampType> key = new Pair<AStack, StampType>(
					new ComparableStack(CoreboundBlocks.shale_spike, 1), StampType.FLAT);
			if(!PRESS_BACKUP.containsKey(key)) {
				ItemStack prev = PressRecipes.recipes.get(key);
				PRESS_BACKUP.put(key, prev != null ? prev.copy() : SENTINEL_ITEM_ABSENT);
			}
			PressRecipes.recipes.put(key, new ItemStack(ModItems.powder_coal, 2));
		}
	}

	private static void uninstallPressRecipes() {
		if(PRESS_BACKUP.isEmpty()) return;
		if(PressRecipes.recipes != null) {
			for(Map.Entry<Pair<AStack, StampType>, ItemStack> e : PRESS_BACKUP.entrySet()) {
				if(e.getValue() == SENTINEL_ITEM_ABSENT) {
					PressRecipes.recipes.remove(e.getKey());
				} else {
					PressRecipes.recipes.put(e.getKey(), e.getValue());
				}
			}
		}
		PRESS_BACKUP.clear();
	}

	private static void uninstallCentrifugeRecipes() {
		if(CENTRIFUGE_BACKUP.isEmpty()) return;
		if(CentrifugeRecipes.recipes != null) {
			for(Map.Entry<AStack, ItemStack[]> e : CENTRIFUGE_BACKUP.entrySet()) {
				if(e.getValue() == SENTINEL_CENTRIFUGE_ABSENT) {
					CentrifugeRecipes.recipes.remove(e.getKey());
				} else {
					CentrifugeRecipes.recipes.put(e.getKey(), e.getValue());
				}
			}
		}
		CENTRIFUGE_BACKUP.clear();
	}

	private static <T extends GenericRecipe> void removeGeneric(GenericRecipes<T> registry, String name) {
		if(registry == null || name == null) return;
		T existing = registry.recipeNameMap.remove(name);
		GenericRecipes.nameToRecipeGlobal.remove(name);
		if(existing != null) {
			registry.recipeOrderedList.remove(existing);
		}
	}
}
