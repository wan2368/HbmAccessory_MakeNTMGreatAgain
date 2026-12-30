package com.makentmgreatagain.recipes;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import com.hbm.inventory.FluidStack;
import com.hbm.inventory.fluid.FluidType;
import com.hbm.inventory.fluid.Fluids;
import com.hbm.inventory.fluid.trait.FT_Corrosive;
import com.hbm.inventory.fluid.trait.FT_Flammable;
import com.makentmgreatagain.corebound.CoreboundMode;
import com.makentmgreatagain.europa.EuropaLostMode;
import com.makentmgreatagain.europa.EuropaRoomAtmosphere;
import com.makentmgreatagain.europa.PlanetAtmosphereProfile;
import com.makentmgreatagain.init.HBMCompat;
import com.makentmgreatagain.init.ModFluids;
import com.makentmgreatagain.init.ModItems;

import net.minecraft.init.Blocks;
import net.minecraft.item.ItemStack;
import net.minecraft.world.World;

/**
 * 大气反应吸收塔（Atmospheric Reaction Absorption Tower）严格室外分轨配方表：
 * <ul>
 *   <li><b>纯室外自然大气生效</b>：彻底禁止在密闭室内触发反应，杜绝跨星球逃课；</li>
 *   <li><b>纯流体→流体（左罐→右罐，不沾物品）</b>：投入反应流体直接吸收所在星球室外大气合成新流体；</li>
 *   <li><b>纯物品→物品（左槽→右槽，不沾流体）</b>：投入固体原料直接与所在星球室外大气发生气固反应；</li>
 *   <li>流体与物品混放时双轨停机；任意输出（右罐/右槽）已满时立即停机并保留进度。</li>
 * </ul>
 */
public final class GasCollectionTowerRecipes {

	public static final int ENV_COREBOUND_ROCK_GAS = 1;
	public static final int ENV_EUROPA_EELOO_AIR   = 2;
	public static final int ENV_OXYGENATED_AIR     = 3;
	public static final int ENV_NITROGEN_AIR       = 4;
	public static final int ENV_CO2_RICH           = 5;
	public static final int ENV_EVE_ACIDIC         = 6;
	public static final int ENV_TEKTO_HYDROCARBON  = 7;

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

	private static final List<FluidAbsorptionRecipe> FLUID_RECIPES = new ArrayList<FluidAbsorptionRecipe>();
	private static final List<SolidAbsorptionRecipe> SOLID_RECIPES = new ArrayList<SolidAbsorptionRecipe>();
	private static boolean initialized = false;

	private GasCollectionTowerRecipes() {}

	private static FluidType fluidOf(ModFluids.FluidDef def) {
		return (def != null && def.type != null) ? def.type : Fluids.NONE;
	}

	private static void addFluidRecipe(String id, int envType, String envLangKey,
			FluidType inType, int inMb, FluidType outType, int outMb, int durationTicks, long powerPerTick) {
		if(inType == null || inType == Fluids.NONE || outType == null || outType == Fluids.NONE) return;
		FLUID_RECIPES.add(new FluidAbsorptionRecipe(
				id, envType, envLangKey,
				new FluidStack(inType, inMb), new FluidStack(outType, outMb),
				durationTicks, powerPerTick));
	}

	public static void init() {
		FLUID_RECIPES.clear();
		SOLID_RECIPES.clear();

		FluidType ammonia = fluidOf(ModFluids.AMMONIA);
		FluidType methanol = fluidOf(ModFluids.METHANOL);
		FluidType propOx = fluidOf(ModFluids.PROPYLENE_OXIDE);
		FluidType hf = fluidOf(ModFluids.HYDROFLUORIC_ACID);
		FluidType hso3f = fluidOf(ModFluids.FLUOROSULFURIC_ACID);
		FluidType propane = fluidOf(ModFluids.PROPANE);

		// ---- 一、纯流体 → 流体（左罐 → 右罐，严格零物品、化学自洽、零水/冷却液充数） ----
		// 1) 地球 / 含氮与含氧大气（主世界、Laythe 等）
		addFluidRecipe("earth_n2_ammonia", ENV_NITROGEN_AIR, "nei.gas_collection_tower.env.nitrogen",
				Fluids.HYDROGEN, 500, ammonia, 500, 40, 2_500L);
		addFluidRecipe("earth_o2_nitric", ENV_OXYGENATED_AIR, "nei.gas_collection_tower.env.oxygenated",
				ammonia, 500, Fluids.NITRIC_ACID, 500, 40, 2_500L);
		addFluidRecipe("earth_o2_methanol", ENV_OXYGENATED_AIR, "nei.gas_collection_tower.env.oxygenated",
				Fluids.GAS, 500, methanol, 500, 40, 2_500L);
		addFluidRecipe("earth_o2_propylene_oxide", ENV_OXYGENATED_AIR, "nei.gas_collection_tower.env.oxygenated",
				Fluids.PETROLEUM, 500, propOx, 400, 40, 2_500L);

		// 2) 落日七号 · 地心岩气（无氧高压：N₂ + CO₂ + 含硫组分）
		addFluidRecipe("corebound_peroxide_sulfuric", ENV_COREBOUND_ROCK_GAS, "nei.gas_collection_tower.env.corebound",
				Fluids.PEROXIDE, 500, Fluids.SULFURIC_ACID, 500, 40, 2_500L);
		addFluidRecipe("corebound_h2_syngas", ENV_COREBOUND_ROCK_GAS, "nei.gas_collection_tower.env.corebound",
				Fluids.HYDROGEN, 500, Fluids.SYNGAS, 600, 40, 2_500L);
		addFluidRecipe("corebound_gas_reform", ENV_COREBOUND_ROCK_GAS, "nei.gas_collection_tower.env.corebound",
				Fluids.GAS, 400, Fluids.REFORMGAS, 600, 40, 2_500L);

		// 3) 欧罗巴 · Eeloo空气（富氟/硫/硅酸雾）
		addFluidRecipe("europa_h2_hf", ENV_EUROPA_EELOO_AIR, "nei.gas_collection_tower.env.europa",
				Fluids.HYDROGEN, 400, hf, 400, 40, 2_500L);
		addFluidRecipe("europa_sulfuric_hso3f", ENV_EUROPA_EELOO_AIR, "nei.gas_collection_tower.env.europa",
				Fluids.SULFURIC_ACID, 500, hso3f, 500, 40, 2_500L);

		// 4) 航天版 Duna / 富二氧化碳大气（萨巴蒂尔制甲烷 & 干重整制合成气）
		addFluidRecipe("duna_sabatier_gas", ENV_CO2_RICH, "nei.gas_collection_tower.env.co2",
				Fluids.HYDROGEN, 600, Fluids.GAS, 400, 40, 2_500L);
		addFluidRecipe("duna_dry_reforming_syngas", ENV_CO2_RICH, "nei.gas_collection_tower.env.co2",
				Fluids.GAS, 400, Fluids.SYNGAS, 600, 40, 2_500L);

		// 5) 航天版 Eve / 酸性含硫大气
		addFluidRecipe("eve_peroxide_sulfuric", ENV_EVE_ACIDIC, "nei.gas_collection_tower.env.eve",
				Fluids.PEROXIDE, 500, Fluids.SULFURIC_ACID, 600, 40, 2_500L);
		addFluidRecipe("eve_gas_sourgas", ENV_EVE_ACIDIC, "nei.gas_collection_tower.env.eve",
				Fluids.GAS, 400, Fluids.SOURGAS, 600, 40, 2_500L);

		// 6) 航天版 Tekto / 烃类大气
		addFluidRecipe("tekto_h2_propane", ENV_TEKTO_HYDROCARBON, "nei.gas_collection_tower.env.tekto",
				Fluids.HYDROGEN, 400, propane, 500, 40, 2_500L);

		// ---- 二、纯物品 → 物品（左槽 → 右槽，严格零流体） ----
		// 1) 地球 / 含氧大气 · 铁粉大气氧化
		if(ModItems.powder_oxidate_iron != null) {
			SOLID_RECIPES.add(new SolidAbsorptionRecipe(
					"earth_dry_iron_oxide", ENV_OXYGENATED_AIR, "nei.gas_collection_tower.env.oxygenated",
					new ItemStack(com.hbm.items.ModItems.powder_iron, 1), new ItemStack(ModItems.powder_oxidate_iron, 1),
					50, 2_000L));
		}

		// 2) 落日七号 · 地心岩气干法固硫
		if(ModItems.gypsum != null) {
			SOLID_RECIPES.add(new SolidAbsorptionRecipe(
					"corebound_dry_gypsum", ENV_COREBOUND_ROCK_GAS, "nei.gas_collection_tower.env.corebound",
					new ItemStack(com.hbm.items.ModItems.powder_limestone, 1), new ItemStack(ModItems.gypsum, 2),
					50, 2_000L));
		}
		SOLID_RECIPES.add(new SolidAbsorptionRecipe(
				"corebound_dry_sulfur", ENV_COREBOUND_ROCK_GAS, "nei.gas_collection_tower.env.corebound",
				new ItemStack(com.hbm.items.ModItems.powder_coal, 1), new ItemStack(com.hbm.items.ModItems.sulfur, 1),
				50, 2_000L));

		// 3) 欧罗巴 · Eeloo空气干法吸氟 / 蚀刻提纯石英
		SOLID_RECIPES.add(new SolidAbsorptionRecipe(
				"europa_dry_fluorite", ENV_EUROPA_EELOO_AIR, "nei.gas_collection_tower.env.europa",
				new ItemStack(com.hbm.items.ModItems.powder_limestone, 1), new ItemStack(com.hbm.items.ModItems.fluorite, 1),
				50, 2_000L));
		SOLID_RECIPES.add(new SolidAbsorptionRecipe(
				"europa_dry_quartz", ENV_EUROPA_EELOO_AIR, "nei.gas_collection_tower.env.europa",
				new ItemStack(Blocks.sand, 1), new ItemStack(com.hbm.items.ModItems.powder_quartz, 1),
				50, 2_000L));

		// 4) 航天版 Duna / 富二氧化碳大气 · 钙粉碳酸化制石灰石粉
		SOLID_RECIPES.add(new SolidAbsorptionRecipe(
				"duna_dry_limestone", ENV_CO2_RICH, "nei.gas_collection_tower.env.co2",
				new ItemStack(com.hbm.items.ModItems.powder_calcium, 1), new ItemStack(com.hbm.items.ModItems.powder_limestone, 1),
				50, 2_000L));

		// 5) 航天版 Eve / 酸性含硫大气 · 干法固硫制石膏
		if(ModItems.gypsum != null) {
			SOLID_RECIPES.add(new SolidAbsorptionRecipe(
					"eve_dry_gypsum", ENV_EVE_ACIDIC, "nei.gas_collection_tower.env.eve",
					new ItemStack(com.hbm.items.ModItems.powder_limestone, 1), new ItemStack(ModItems.gypsum, 2),
					50, 2_000L));
		}

		// 6) 航天版 Tekto / 烃类大气 · 气相沉积提纯高纯炭黑
		if(ModItems.carbon_black_pure != null) {
			SOLID_RECIPES.add(new SolidAbsorptionRecipe(
					"tekto_dry_carbon_black", ENV_TEKTO_HYDROCARBON, "nei.gas_collection_tower.env.tekto",
					new ItemStack(com.hbm.items.ModItems.powder_coal, 1), new ItemStack(ModItems.carbon_black_pure, 1),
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
			if(r.itemInput != null && r.itemInput.getItem() == stack.getItem()) return true;
		}
		return false;
	}

	/** 严格校验当前所在室外自然环境大气是否真实含有该配方所需气体（密闭室内、真空世界与下界/末地均拒绝运行）。 */
	public static boolean matchesEnvironment(int envType, World world, EuropaRoomAtmosphere room) {
		if(world == null || world.provider == null) return false;
		// 仅限室外自然大气生效，严禁在密闭室内逃课
		if(room != null && room.getStatus() == EuropaRoomAtmosphere.STATUS_SEALED) {
			return false;
		}

		if(CoreboundMode.isCoreboundWorld(world)) {
			return envType == ENV_COREBOUND_ROCK_GAS;
		}
		if(EuropaLostMode.isEuropaWorld(world)) {
			return envType == ENV_EUROPA_EELOO_AIR;
		}

		// 非航天版下界 (-1) / 末地 (1) 无地球常规含氧/含氮大气，直接拒绝
		int dim = world.provider.dimensionId;
		if(!com.makentmgreatagain.europa.EuropaSpaceCompat.isSpaceModLoaded() && dim != 0) {
			return false;
		}

		PlanetAtmosphereProfile prof = PlanetAtmosphereProfile.forWorld(world);
		if(prof.isVacuumWorld || prof.outdoorPressureKpa < 5.0F) return false;

		switch(envType) {
		case ENV_COREBOUND_ROCK_GAS:
			return false;
		case ENV_EUROPA_EELOO_AIR:
			return prof.isEuropa || prof.rawEelooAtm >= 0.05F;
		case ENV_OXYGENATED_AIR:
			return prof.o2Atm >= 0.10F;
		case ENV_NITROGEN_AIR:
			if(prof.o2Atm >= 0.10F && prof.outdoorPressureKpa >= 50.0F) return true;
			for(String k : prof.otherGasAtms.keySet()) {
				if(PlanetAtmosphereProfile.isNitrogenGasKey(k)) return true;
			}
			return false;
		case ENV_CO2_RICH:
			if(prof.co2Atm >= 0.05F) return true;
			for(String k : prof.otherGasAtms.keySet()) {
				if(k != null && k.toUpperCase(java.util.Locale.US).contains("DUNA")) return true;
			}
			return false;
		case ENV_EVE_ACIDIC:
			for(String k : prof.otherGasAtms.keySet()) {
				if(k == null) continue;
				String u = k.toUpperCase(java.util.Locale.US);
				if(u.contains("EVE") || u.contains("SOUR") || u.contains("SULFUR")) return true;
				FluidType ft = Fluids.fromName(k);
				if(ft != null && ft.hasTrait(FT_Corrosive.class)) return true;
			}
			return false;
		case ENV_TEKTO_HYDROCARBON:
			for(String k : prof.otherGasAtms.keySet()) {
				if(k == null) continue;
				String u = k.toUpperCase(java.util.Locale.US);
				if(u.contains("TEKTO") || u.contains("CHLOROMETHANE") || u.contains("HYDROCARBON") || u.contains("METHANE")) {
					return true;
				}
				FluidType ft = Fluids.fromName(k);
				if(ft != null && ft.hasTrait(FT_Flammable.class)) return true;
			}
			return false;
		default:
			return false;
		}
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
