package com.makentmgreatagain.recipes;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import com.hbm.inventory.FluidStack;
import com.hbm.inventory.fluid.FluidType;
import com.hbm.inventory.fluid.Fluids;
import com.makentmgreatagain.corebound.CoreboundBlocks;
import com.makentmgreatagain.corebound.CoreboundMode;
import com.makentmgreatagain.europa.EuropaRoomAtmosphere;
import com.makentmgreatagain.init.ModFluids;
import com.makentmgreatagain.init.ModItems;

import net.minecraft.item.ItemStack;
import net.minecraft.world.World;

/**
 * 大气反应吸收塔（Atmospheric Reaction Absorption Tower）配方表：
 * 收口为「落日七号（Corebound）」专属设备，仅在落日七号室外高压无氧地心岩气中运行。
 * <ul>
 *   <li><b>纯流体→流体（7 条湿法轨，左罐→右罐）</b>：含硫吸收制酸与 CO₂ 有机串联；</li>
 *   <li><b>纯物品→物品（5 条干法轨，左槽→右槽）</b>：钙基脱硫、凝华析硫、炭黑沉积、林伍德提纯石英；</li>
 *   <li>非落日七号世界或密闭室内均拒不运行；流体与物品混放立即双轨停机。</li>
 * </ul>
 */
public final class GasCollectionTowerRecipes {

	public static final int ENV_COREBOUND_ROCK_GAS = 1;

	/** 纯流体 → 流体湿法吸收配方（严格零物品输入输出）。 */
	public static final class FluidAbsorptionRecipe {
		public final String id;
		public final int envType;
		public final String envLangKey;
		public final FluidStack fluidInput;
		public final FluidStack fluidOutput;
		public final int durationTicks;
		public final long powerPerTick;

		public FluidAbsorptionRecipe(String id, int envType, String envLangKey,
				FluidStack fluidInput, FluidStack fluidOutput,
				int durationTicks, long powerPerTick) {
			this.id = id;
			this.envType = envType;
			this.envLangKey = envLangKey;
			this.fluidInput = fluidInput;
			this.fluidOutput = fluidOutput;
			this.durationTicks = Math.max(10, durationTicks);
			this.powerPerTick = powerPerTick;
		}
	}

	/** 纯物品 → 物品干法吸附配方（严格零流体输入输出）。 */
	public static final class SolidAbsorptionRecipe {
		public final String id;
		public final int envType;
		public final String envLangKey;
		public final ItemStack itemInput;
		public final ItemStack itemOutput;
		public final int durationTicks;
		public final long powerPerTick;

		public SolidAbsorptionRecipe(String id, int envType, String envLangKey,
				ItemStack itemInput, ItemStack itemOutput,
				int durationTicks, long powerPerTick) {
			this.id = id;
			this.envType = envType;
			this.envLangKey = envLangKey;
			this.itemInput = itemInput;
			this.itemOutput = itemOutput;
			this.durationTicks = Math.max(10, durationTicks);
			this.powerPerTick = powerPerTick;
		}

		public boolean matchesInput(ItemStack stack) {
			if(stack == null || itemInput == null || stack.getItem() != itemInput.getItem()) return false;
			if(itemInput.getItemDamage() != 32767 && stack.getItemDamage() != itemInput.getItemDamage()) return false;
			return stack.stackSize >= itemInput.stackSize;
		}
	}

	private static final String ENV_LANG_COREBOUND = "nei.gas_collection_tower.env.corebound";
	private static final List<FluidAbsorptionRecipe> FLUID_RECIPES = new ArrayList<FluidAbsorptionRecipe>();
	private static final List<SolidAbsorptionRecipe> SOLID_RECIPES = new ArrayList<SolidAbsorptionRecipe>();
	private static boolean initialized = false;

	private GasCollectionTowerRecipes() {}

	private static FluidType fluidOf(ModFluids.FluidDef def) {
		return (def != null && def.type != null) ? def.type : Fluids.NONE;
	}

	private static void addFluidRecipe(String id, FluidType inType, int inMb,
			FluidType outType, int outMb, int durationTicks, long powerPerTick) {
		if(inType == null || inType == Fluids.NONE || outType == null || outType == Fluids.NONE) return;
		FLUID_RECIPES.add(new FluidAbsorptionRecipe(
				id, ENV_COREBOUND_ROCK_GAS, ENV_LANG_COREBOUND,
				new FluidStack(inType, inMb), new FluidStack(outType, outMb),
				durationTicks, powerPerTick));
	}

	public static void init() {
		FLUID_RECIPES.clear();
		SOLID_RECIPES.clear();

		FluidType so2      = fluidOf(ModFluids.SULFUR_DIOXIDE);
		FluidType sulfite  = fluidOf(ModFluids.SODIUM_SULPHITE);
		FluidType methanol = fluidOf(ModFluids.METHANOL);
		FluidType acetic   = fluidOf(ModFluids.ACETIC_ACID);

		// ---- 一、湿法轨（7 条纯流体 → 流体，输入流体 100% 互斥零冲突） ----
		addFluidRecipe("corebound_water_so2",         Fluids.WATER,    500, so2,                 250, 60, 1_500L);
		addFluidRecipe("corebound_peroxide_sulfuric", Fluids.PEROXIDE, 500, Fluids.SULFURIC_ACID, 500, 40, 2_500L);
		addFluidRecipe("corebound_lye_sulfite",       Fluids.LYE,      500, sulfite,             500, 50, 2_000L);
		addFluidRecipe("corebound_h2_syngas",         Fluids.HYDROGEN, 500, Fluids.SYNGAS,       600, 40, 2_500L);
		addFluidRecipe("corebound_gas_reform",        Fluids.GAS,      400, Fluids.REFORMGAS,    600, 40, 2_500L);
		addFluidRecipe("corebound_syngas_methanol",   Fluids.SYNGAS,   500, methanol,            400, 50, 2_500L);
		addFluidRecipe("corebound_methanol_acetic",   methanol,        500, acetic,              500, 50, 2_500L);

		// ---- 二、干法轨（5 条纯物品 → 物品，输入物品 100% 互斥零冲突） ----
		if(ModItems.gypsum != null) {
			SOLID_RECIPES.add(new SolidAbsorptionRecipe(
					"corebound_dry_gypsum", ENV_COREBOUND_ROCK_GAS, ENV_LANG_COREBOUND,
					new ItemStack(com.hbm.items.ModItems.powder_limestone, 1), new ItemStack(ModItems.gypsum, 2),
					50, 2_000L));
			SOLID_RECIPES.add(new SolidAbsorptionRecipe(
					"corebound_dry_calcium_gypsum", ENV_COREBOUND_ROCK_GAS, ENV_LANG_COREBOUND,
					new ItemStack(com.hbm.items.ModItems.powder_calcium, 1), new ItemStack(ModItems.gypsum, 3),
					50, 2_000L));
		}
		if(CoreboundBlocks.sublimate_dust != null) {
			SOLID_RECIPES.add(new SolidAbsorptionRecipe(
					"corebound_dry_sublimate_sulfur", ENV_COREBOUND_ROCK_GAS, ENV_LANG_COREBOUND,
					new ItemStack(CoreboundBlocks.sublimate_dust, 1), new ItemStack(com.hbm.items.ModItems.sulfur, 2),
					50, 2_000L));
		}
		if(ModItems.carbon_black_pure != null) {
			SOLID_RECIPES.add(new SolidAbsorptionRecipe(
					"corebound_dry_carbon_black", ENV_COREBOUND_ROCK_GAS, ENV_LANG_COREBOUND,
					new ItemStack(com.hbm.items.ModItems.powder_coal, 1), new ItemStack(ModItems.carbon_black_pure, 1),
					60, 2_500L));
		}
		if(CoreboundBlocks.ringwoodite_dust != null) {
			SOLID_RECIPES.add(new SolidAbsorptionRecipe(
					"corebound_dry_ringwoodite_quartz", ENV_COREBOUND_ROCK_GAS, ENV_LANG_COREBOUND,
					new ItemStack(CoreboundBlocks.ringwoodite_dust, 2), new ItemStack(com.hbm.items.ModItems.powder_quartz, 3),
					50, 2_000L));
		}

		initialized = true;
	}

	private static void ensureInit() {
		if(!initialized) init();
	}

	public static List<FluidAbsorptionRecipe> getFluidRecipes() {
		ensureInit();
		return Collections.unmodifiableList(FLUID_RECIPES);
	}

	public static List<SolidAbsorptionRecipe> getSolidRecipes() {
		ensureInit();
		return Collections.unmodifiableList(SOLID_RECIPES);
	}

	public static boolean isKnownSolvent(FluidType type) {
		ensureInit();
		if(type == null || type == Fluids.NONE) return false;
		for(int i = 0; i < FLUID_RECIPES.size(); i++) {
			FluidAbsorptionRecipe r = FLUID_RECIPES.get(i);
			if(r.fluidInput != null && r.fluidInput.type == type) return true;
		}
		return false;
	}

	public static boolean isKnownSolidReagent(ItemStack stack) {
		ensureInit();
		if(stack == null || stack.getItem() == null) return false;
		for(int i = 0; i < SOLID_RECIPES.size(); i++) {
			SolidAbsorptionRecipe r = SOLID_RECIPES.get(i);
			if(r.itemInput != null && r.itemInput.getItem() == stack.getItem()
					&& (r.itemInput.getItemDamage() == net.minecraftforge.oredict.OreDictionary.WILDCARD_VALUE
							|| r.itemInput.getItemDamage() == stack.getItemDamage())) {
				return true;
			}
		}
		return false;
	}

	/** 仅在「落日七号」室外自然高压岩气环境中生效（非落日七号世界或密闭室内一律拒绝运行）。 */
	public static boolean matchesEnvironment(int envType, World world, EuropaRoomAtmosphere room) {
		if(world == null || world.provider == null) return false;
		if(room != null && room.getStatus() == EuropaRoomAtmosphere.STATUS_SEALED) {
			return false;
		}
		return envType == ENV_COREBOUND_ROCK_GAS && CoreboundMode.isCoreboundWorld(world);
	}

	/** 仅按输入流体查找当前室外环境匹配的配方（忽略当前液量，用于自动预设右罐产物类型）。 */
	public static FluidAbsorptionRecipe findMatchingFluidTypeOnly(World world, EuropaRoomAtmosphere room, FluidType solventType) {
		ensureInit();
		if(solventType == null || solventType == Fluids.NONE) return null;
		for(int i = 0; i < FLUID_RECIPES.size(); i++) {
			FluidAbsorptionRecipe r = FLUID_RECIPES.get(i);
			if(r.fluidInput == null || r.fluidInput.type != solventType) continue;
			if(matchesEnvironment(r.envType, world, room)) return r;
		}
		return null;
	}

	public static FluidAbsorptionRecipe findMatchingFluid(World world, EuropaRoomAtmosphere room,
			FluidType solventType, int solventFill) {
		ensureInit();
		if(solventType == null || solventType == Fluids.NONE || solventFill <= 0) return null;
		for(int i = 0; i < FLUID_RECIPES.size(); i++) {
			FluidAbsorptionRecipe r = FLUID_RECIPES.get(i);
			if(r.fluidInput == null || r.fluidInput.type != solventType) continue;
			if(solventFill < r.fluidInput.fill) continue;
			if(matchesEnvironment(r.envType, world, room)) return r;
		}
		return null;
	}

	public static SolidAbsorptionRecipe findMatchingSolid(World world, EuropaRoomAtmosphere room, ItemStack solidSlot) {
		ensureInit();
		if(solidSlot == null || solidSlot.getItem() == null) return null;
		for(int i = 0; i < SOLID_RECIPES.size(); i++) {
			SolidAbsorptionRecipe r = SOLID_RECIPES.get(i);
			if(!r.matchesInput(solidSlot)) continue;
			if(matchesEnvironment(r.envType, world, room)) return r;
		}
		return null;
	}
}
