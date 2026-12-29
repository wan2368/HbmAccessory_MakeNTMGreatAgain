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
import com.hbm.inventory.recipes.ReformingRecipes;
import com.hbm.inventory.recipes.RockMillRecipes;
import com.hbm.inventory.recipes.ShredderRecipes;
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
import com.hbm.util.Tuple.Pair;
import com.hbm.util.Tuple.Triplet;
import com.makentmgreatagain.MakeNTMGreatAgain;
import com.makentmgreatagain.europa.ItemEuropaPLSS;
import com.makentmgreatagain.init.ModFluids;
import com.makentmgreatagain.recipes.LargeCentrifugeRecipes;
import com.makentmgreatagain.recipes.LargeChemicalFactoryRecipes;

import net.minecraft.block.Block;
import net.minecraft.init.Blocks;
import net.minecraft.init.Items;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.crafting.CraftingManager;
import net.minecraft.item.crafting.FurnaceRecipes;
import net.minecraft.item.crafting.IRecipe;
import net.minecraftforge.oredict.ShapedOreRecipe;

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

	private static volatile boolean active = false;
	private static boolean installed = false;

	private static final List<IRecipe> ADDED_CRAFTING = new ArrayList<IRecipe>();
	private static final List<IRecipe> HIDDEN_CRAFTING = new ArrayList<IRecipe>();
	private static final List<AnvilConstructionRecipe> ADDED_ANVIL = new ArrayList<AnvilConstructionRecipe>();
	private static final List<AnvilConstructionRecipe> HIDDEN_ANVIL = new ArrayList<AnvilConstructionRecipe>();
	private static final List<GenericRecipe> HIDDEN_ASSEMBLY = new ArrayList<GenericRecipe>();
	private static final List<ItemStack> ADDED_SMELTING = new ArrayList<ItemStack>();
	private static final Map<ComparableStack, ItemStack> SHREDDER_BACKUP = new HashMap<ComparableStack, ItemStack>();
	private static final Set<String> ADDED_ROCKMILL_IDS = new HashSet<String>();
	private static final Map<Object, Pair<ItemStack, FluidStack>> COMBINATION_BACKUP = new HashMap<Object, Pair<ItemStack, FluidStack>>();
	private static final Map<FluidType, Pair<FluidStack, FluidStack>> FRACTION_BACKUP = new HashMap<FluidType, Pair<FluidStack, FluidStack>>();
	private static final Map<FluidType, List<MixerRecipes.MixerRecipe>> ADDED_MIXER = new HashMap<FluidType, List<MixerRecipes.MixerRecipe>>();
	private static final Map<Object, FluidStack> LIQUEFACTION_BACKUP = new HashMap<Object, FluidStack>();
	private static final Set<String> ADDED_BLAST_IDS = new HashSet<String>();
	private static final Set<String> ADDED_CHEM_IDS = new HashSet<String>();
	private static final List<GenericRecipe> HIDDEN_CHEM = new ArrayList<GenericRecipe>();
	private static final Map<AStack, ItemStack[]> CENTRIFUGE_BACKUP = new HashMap<AStack, ItemStack[]>();
	private static final List<Pair<AStack, FluidType>> ADDED_CRYSTALLIZER_KEYS = new ArrayList<Pair<AStack, FluidType>>();
	private static final Map<FluidType, Triplet<FluidStack, FluidStack, FluidStack>> REFORMING_BACKUP =
			new HashMap<FluidType, Triplet<FluidStack, FluidStack, FluidStack>>();
	private static final Map<FluidType, Triplet<FluidStack, FluidStack, FluidStack>> HYDROTREATING_BACKUP =
			new HashMap<FluidType, Triplet<FluidStack, FluidStack, FluidStack>>();

	private CoreboundSaveRecipeController() {}

	/** 当前活跃存档是否处于「落日七号」专属隔离模式。 */
	public static boolean isActive() {
		return active;
	}

	/** 幂等启用或彻底卸载「落日七号」存档专属配方层。 */
	public static synchronized void setActive(boolean enable) {
		active = enable;
		if(enable && !installed) {
			installCoreboundRecipes();
			installed = true;
			invalidateDerivedAndNEI();
			MakeNTMGreatAgain.LOG.info("[Corebound] Activated save-isolated Corebound Phase 1-2 recipe layer.");
		} else if(!enable && installed) {
			uninstallCoreboundRecipes();
			installed = false;
			invalidateDerivedAndNEI();
			MakeNTMGreatAgain.LOG.info("[Corebound] Deactivated save-isolated Corebound recipe layer (normal saves untouched).");
		}
	}

	/** 供 HBM 配方热重载（{@code /ntmreload}）回调：非落日七号存档恒为 no-op。 */
	public static synchronized void onRecipesReloaded(String recipeClassName) {
		if(!active) return;
		if("AnvilRecipes".equals(recipeClassName)) {
			ADDED_ANVIL.clear();
			HIDDEN_ANVIL.clear();
			installAnvilRecipes();
			hideTier1AnvilPumps();
		} else if("AssemblyMachineRecipes".equals(recipeClassName)) {
			HIDDEN_ASSEMBLY.clear();
			hideTier1AssemblyPumps();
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
		} else {
			return;
		}
		installed = true;
		invalidateDerivedAndNEI();
	}

	private static void installCoreboundRecipes() {
		installCoreboundCraftingRecipes();
		hideTier1CraftingIntakes();
		installAnvilRecipes();
		hideTier1AnvilPumps();
		hideTier1AssemblyPumps();
		installSmeltingRecipes();
		installShredderRecipes();
		installRockMillRecipes();
		installCombinationRecipes();
		installFractionRecipes();
		installMixerRecipes();
		installLiquefactionRecipes();
		installBlastFurnaceRecipes();
		installChemicalPlantRecipes();
		hideTier1ChemAirRecipes();
		installCentrifugeRecipes();
		installCrystallizerUpgradeRecipes();
		installReformingUpgradeRecipes();
		installHydrotreatingUpgradeRecipes();
	}

	private static void uninstallCoreboundRecipes() {
		uninstallCoreboundCraftingRecipes();
		restoreTier1CraftingIntakes();
		uninstallAnvilRecipes();
		restoreTier1AnvilPumps();
		restoreTier1AssemblyPumps();
		uninstallSmeltingRecipes();
		uninstallShredderRecipes();
		uninstallRockMillRecipes();
		uninstallCombinationRecipes();
		uninstallFractionRecipes();
		uninstallMixerRecipes();
		uninstallLiquefactionRecipes();
		uninstallBlastFurnaceRecipes();
		uninstallChemicalPlantRecipes();
		restoreTier1ChemAirRecipes();
		uninstallCentrifugeRecipes();
		uninstallCrystallizerUpgradeRecipes();
		uninstallReformingUpgradeRecipes();
		uninstallHydrotreatingUpgradeRecipes();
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

	/** 档位 1 必关：隐藏原版「空气进气机」与航天版「air_vent」工作台合成（退出落日七号存档即完整还原）。 */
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
		if(banned.isEmpty()) return;

		List<IRecipe> list = CraftingManager.getInstance().getRecipeList();
		if(list == null) return;
		Iterator<IRecipe> it = list.iterator();
		while(it.hasNext()) {
			IRecipe rec = it.next();
			if(rec == null) continue;
			ItemStack out = rec.getRecipeOutput();
			if(out != null && banned.contains(out.getItem())) {
				HIDDEN_CRAFTING.add(rec);
				it.remove();
			}
		}
	}

	@SuppressWarnings("unchecked")
	private static void restoreTier1CraftingIntakes() {
		if(HIDDEN_CRAFTING.isEmpty()) return;
		List<IRecipe> list = CraftingManager.getInstance().getRecipeList();
		if(list != null) {
			for(IRecipe rec : HIDDEN_CRAFTING) {
				if(rec != null && !list.contains(rec)) {
					list.add(rec);
				}
			}
		}
		HIDDEN_CRAFTING.clear();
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

		Iterator<AnvilConstructionRecipe> it = AnvilRecipes.constructionRecipes.iterator();
		while(it.hasNext()) {
			AnvilConstructionRecipe rec = it.next();
			if(rec == null || rec.output == null) continue;
			boolean match = false;
			for(AnvilOutput ao : rec.output) {
				if(ao != null && ao.stack != null && banned.contains(ao.stack.getItem())) {
					match = true;
					break;
				}
			}
			if(match) {
				HIDDEN_ANVIL.add(rec);
				it.remove();
			}
		}
	}

	private static void restoreTier1AnvilPumps() {
		if(HIDDEN_ANVIL.isEmpty()) return;
		if(AnvilRecipes.constructionRecipes != null) {
			for(AnvilConstructionRecipe rec : HIDDEN_ANVIL) {
				if(rec != null && !AnvilRecipes.constructionRecipes.contains(rec)) {
					AnvilRecipes.constructionRecipes.add(rec);
				}
			}
		}
		HIDDEN_ANVIL.clear();
	}

	/** 档位 1 必关：隐藏附属「环境泵」装配配方，防止沙漠群系凭空抽水/流体。 */
	private static void hideTier1AssemblyPumps() {
		GenericRecipe existing = AssemblyMachineRecipes.INSTANCE.recipeNameMap.remove("makentmgreatagain.environmentPump");
		if(existing != null) {
			AssemblyMachineRecipes.INSTANCE.recipeOrderedList.remove(existing);
			HIDDEN_ASSEMBLY.add(existing);
		}
	}

	private static void restoreTier1AssemblyPumps() {
		if(HIDDEN_ASSEMBLY.isEmpty()) return;
		for(GenericRecipe rec : HIDDEN_ASSEMBLY) {
			if(rec != null && !AssemblyMachineRecipes.INSTANCE.recipeNameMap.containsKey(rec.getInternalName())) {
				AssemblyMachineRecipes.INSTANCE.register(rec);
			}
		}
		HIDDEN_ASSEMBLY.clear();
	}

	/** 档位 1 必关：隐藏原版化工厂 4 条依赖地表空气（Fluids.AIR）的制氧/提氙/制硝酸配方。 */
	private static void hideTier1ChemAirRecipes() {
		String[] airIds = new String[] { "chem.oxygen", "chem.xenon", "chem.xenonoxy", "chem.birkeland" };
		for(String id : airIds) {
			GenericRecipe existing = ChemicalPlantRecipes.INSTANCE.recipeNameMap.remove(id);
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
							new ChanceOutput(new ItemStack(ModItems.niter, 1), 0.55F),
							new ChanceOutputMulti(
									new ChanceOutput(new ItemStack(ModItems.fluorite, 1), 53),
									new ChanceOutput(new ItemStack(ModItems.powder_chlorocalcite, 1), 47))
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

		// ---- D. L3 液固界带三大矿岩「石磨」干/湿磨线（石墨/大宗钨与稀土/铀钍核燃料，保留原版石磨配方不删） ----
		if(CoreboundBlocks.graphite_shale != null && ModItems.powder_coal != null
				&& ModItems.coke != null && ModItems.sulfur != null && ModItems.ingot_graphite != null) {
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
							new ChanceOutput(new ItemStack(ModItems.ingot_graphite, 1), 0.60F),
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
							new ChanceOutput(new ItemStack(ModItems.powder_tungsten, 1), 0.85F),
							new ChanceOutput(new ItemStack(ModItems.powder_cobalt, 1), 0.55F),
							new ChanceOutputMulti(
									new ChanceOutput(new ItemStack(ModItems.powder_lanthanium, 1), 35),
									new ChanceOutput(new ItemStack(ModItems.powder_neodymium, 1), 35),
									new ChanceOutput(new ItemStack(ModItems.powder_zirconium, 1), 30))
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
		// L1 热蚀凝华岩焙烧：免化工厂前期即得凝华矿粉 + 二氧化硫
		if(CoreboundBlocks.sublimate_rock != null && CoreboundBlocks.sublimate_dust != null && so2 != null) {
			putCombination(new ComparableStack(CoreboundBlocks.sublimate_rock),
					new Pair<ItemStack, FluidStack>(new ItemStack(CoreboundBlocks.sublimate_dust, 1), new FluidStack(so2, 250)));
		}
		// L2 高压瓦斯蚀岩干馏：一炉双收煤焦炭 + 天然气
		if(CoreboundBlocks.gas_cavity_rock != null && ModItems.coke != null) {
			putCombination(new ComparableStack(CoreboundBlocks.gas_cavity_rock),
					new Pair<ItemStack, FluidStack>(new ItemStack(ModItems.coke, 1, EnumCokeType.COAL.ordinal()),
							new FluidStack(Fluids.GAS, 600)));
		}
		// L3 深地石墨页岩干馏：直接出石墨锭 + 合成气
		if(CoreboundBlocks.graphite_shale != null && ModItems.ingot_graphite != null) {
			putCombination(new ComparableStack(CoreboundBlocks.graphite_shale),
					new Pair<ItemStack, FluidStack>(new ItemStack(ModItems.ingot_graphite, 1),
							new FluidStack(Fluids.SYNGAS, 400)));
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
	// 4c. 分馏塔（FractionRecipes，Tier 1 免电连续塔，替代化工厂承担地心岩气基础分离）
	// =========================================================================

	private static void installFractionRecipes() {
		if(FractionRecipes.fractions == null) return;
		FluidType rockGas = (ModFluids.COREBOUND_ROCK_GAS != null && ModFluids.COREBOUND_ROCK_GAS.type != null)
				? ModFluids.COREBOUND_ROCK_GAS.type : null;
		FluidType so2 = (ModFluids.SULFUR_DIOXIDE != null && ModFluids.SULFUR_DIOXIDE.type != null)
				? ModFluids.SULFUR_DIOXIDE.type : null;
		if(rockGas != null && so2 != null) {
			if(!FRACTION_BACKUP.containsKey(rockGas)) {
				Pair<FluidStack, FluidStack> prev = FractionRecipes.fractions.get(rockGas);
				FRACTION_BACKUP.put(rockGas, prev != null ? prev : SENTINEL_FRACTION_ABSENT);
			}
			FractionRecipes.fractions.put(rockGas,
					new Pair<FluidStack, FluidStack>(new FluidStack(Fluids.CARBONDIOXIDE, 60), new FluidStack(so2, 40)));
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
					1_800, 90, new FluidStack(so2, 400), null, new ComparableStack(CoreboundBlocks.ringwoodite_dust, 2)));
		}
	}

	private static void appendMixer(FluidType outType, MixerRecipes.MixerRecipe rec) {
		MixerRecipes.MixerRecipe[] existing = MixerRecipes.recipes.get(outType);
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
		// 2) 热液重金属沉淀 ×1 + 硫酸 300 → Desh混合物 ×2（较化工厂 2→2 直接翻倍且更省酸）
		if(ModItems.powder_desh_mix != null) {
			ComparableStack inKey = new ComparableStack(CoreboundBlocks.vent_precipitate);
			Pair<AStack, FluidType> pk = new Pair<AStack, FluidType>(inKey, Fluids.SULFURIC_ACID);
			if(!map.containsKey(pk)) {
				CrystallizerRecipes.registerRecipe(inKey,
						new CrystallizerRecipes.CrystallizerRecipe(new ItemStack(ModItems.powder_desh_mix, 2), 140).prod(0.10F),
						new FluidStack(Fluids.SULFURIC_ACID, 300));
				ADDED_CRYSTALLIZER_KEYS.add(pk);
			}
		}
	}

	private static void uninstallCrystallizerUpgradeRecipes() {
		if(ADDED_CRYSTALLIZER_KEYS.isEmpty()) return;
		Map<Pair<AStack, FluidType>, CrystallizerRecipes.CrystallizerRecipe> map = getCrystallizerMap();
		if(map != null) {
			for(Pair<AStack, FluidType> k : ADDED_CRYSTALLIZER_KEYS) map.remove(k);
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
			putLiquefaction(new ComparableStack(CoreboundBlocks.gas_cavity_rock), new FluidStack(Fluids.GAS, 1_000));
		}
		if(ModItems.cinnebar != null) {
			ComparableStack key = new ComparableStack(ModItems.cinnebar);
			if(!LiquefactionRecipes.recipes.containsKey(key)) {
				putLiquefaction(key, new FluidStack(Fluids.MERCURY, 100));
			}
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
		// L3 深地石墨页岩高炉烧结：大宗石墨锭与电极碳源
		if(CoreboundBlocks.graphite_shale != null && ModItems.ingot_graphite != null) {
			if(ModItems.coke != null) {
				GenericRecipeNoPower g1 = (GenericRecipeNoPower) new GenericRecipeNoPower("mnga.corebound.blast.shale_graphite_coke")
						.setDuration(500)
						.inputItems(new ComparableStack(CoreboundBlocks.graphite_shale, 2),
								new ComparableStack(ModItems.coke, 1, EnumCokeType.COAL.ordinal()))
						.outputItems(new ItemStack(ModItems.ingot_graphite, 2));
				regBlast(g1);
			}
			GenericRecipeNoPower g2 = (GenericRecipeNoPower) new GenericRecipeNoPower("mnga.corebound.blast.shale_graphite_charcoal")
					.setDuration(500)
					.inputItems(new ComparableStack(CoreboundBlocks.graphite_shale, 2), new ComparableStack(Items.coal, 1, 1))
					.outputItems(new ItemStack(ModItems.ingot_graphite, 2));
			regBlast(g2);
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

		// 1a) 二氧化硫氧化制硫酸（兜底线；工业搅拌机亦有同配比免化工厂线，绝不卡线）
		if(so2 != null) {
			regChem(new GenericRecipe("mnga.corebound.chem.so2_sulfuric").setup(60, 200)
					.inputFluids(new FluidStack(so2, 500), new FluidStack(Fluids.PEROXIDE, 500))
					.outputFluids(new FluidStack(Fluids.SULFURIC_ACID, 1_000))
					.setIconToFirstIngredient());
		}

		// 1b) 含水林伍德石粉 OH⁻ 酸促质子化脱羟（Phase 1-2 化工厂闭环：H⁺ 中和晶格 OH⁻ 释放结构水 + 铁硅残渣）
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
			// 7) 热液酸浸提 Desh 混合物：热液重金属沉淀 ×2 + 硫酸 400 → Desh混合物 ×2 + 钛粉 ×1 + 金粉 ×1
			if(ModItems.powder_desh_mix != null && ModItems.powder_titanium != null && ModItems.powder_gold != null) {
				regChem(new GenericRecipe("mnga.corebound.chem.precipitate_desh_mix").setup(140, 800)
						.inputItems(new ComparableStack(CoreboundBlocks.vent_precipitate, 2))
						.inputFluids(new FluidStack(Fluids.SULFURIC_ACID, 400))
						.outputItems(
								new ItemStack(ModItems.powder_desh_mix, 2),
								new ItemStack(ModItems.powder_titanium, 1),
								new ItemStack(ModItems.powder_gold, 1))
						.setIconToFirstIngredient());
			}
		}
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
		if(CoreboundBlocks.vent_precipitate != null && ModItems.powder_gold != null
				&& ModItems.powder_titanium != null && ModItems.powder_cobalt != null && ModItems.cinnebar != null) {
			ComparableStack key = new ComparableStack(CoreboundBlocks.vent_precipitate);
			if(!CENTRIFUGE_BACKUP.containsKey(key)) {
				ItemStack[] prev = CentrifugeRecipes.recipes.get(key);
				CENTRIFUGE_BACKUP.put(key, prev != null ? prev : SENTINEL_CENTRIFUGE_ABSENT);
			}
			CentrifugeRecipes.recipes.put(key, new ItemStack[] {
					new ItemStack(ModItems.powder_gold, 1),
					new ItemStack(ModItems.powder_titanium, 1),
					new ItemStack(ModItems.powder_cobalt, 1),
					new ItemStack(ModItems.cinnebar, 1)
			});
		}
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
		if(existing != null) {
			registry.recipeOrderedList.remove(existing);
		}
	}
}
