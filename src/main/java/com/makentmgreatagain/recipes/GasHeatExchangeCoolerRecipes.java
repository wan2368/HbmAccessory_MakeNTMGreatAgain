package com.makentmgreatagain.recipes;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import com.hbm.inventory.fluid.FluidType;
import com.hbm.inventory.fluid.Fluids;
import com.makentmgreatagain.corebound.CoreboundBlocks;

import net.minecraft.init.Blocks;
import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;

/**
 * 气体吸收冷却塔（Gas Heat Exchange Cooler）配方表（一次仅执行单条配方，流体与物品不可混放）：
 * <ul>
 *   <li><b>流体换热</b>：冷四氟甲烷→四氟甲烷(≥45°C)、冷却液→热冷却液(≥45°C)、水→蒸汽(≥100°C)；</li>
 *   <li><b>固态冷源</b>（≥45°C）：雪球/冰/浮冰→水、干冰块→二氧化碳（输出至右罐）；</li>
 *   <li><b>高温吸热烘干/煅烧</b>（≥120°C~180°C）：粘土球→红砖、圆石→石头、沙子→玻璃、石灰石粉→钙粉（输出至右槽）。</li>
 * </ul>
 */
public final class GasHeatExchangeCoolerRecipes {

	/** 机器全局最低可启动环境温度（°C）。 */
	public static final float MIN_OPERATING_TEMP_C = 45.0F;

	public static final class FluidCoolantEntry {
		public final FluidType input;
		public final int baseInputPerTick;
		public final FluidType output;
		public final int baseOutputPerTick;
		public final float minTempC;
		public final float fullScaleSpanC;
		public final long powerPerTick;
		public final float minIndoorCoolingC;
		public final float maxIndoorCoolingC;
		public final float minOutdoorCoolingC;
		public final float maxOutdoorCoolingC;

		public FluidCoolantEntry(FluidType input, int baseInputPerTick, FluidType output, int baseOutputPerTick,
				float minTempC, float fullScaleSpanC, long powerPerTick,
				float minIndoorCoolingC, float maxIndoorCoolingC,
				float minOutdoorCoolingC, float maxOutdoorCoolingC) {
			this.input = input;
			this.baseInputPerTick = Math.max(1, baseInputPerTick);
			this.output = output != null ? output : Fluids.NONE;
			this.baseOutputPerTick = Math.max(0, baseOutputPerTick);
			this.minTempC = Math.max(MIN_OPERATING_TEMP_C, minTempC);
			this.fullScaleSpanC = Math.max(20.0F, fullScaleSpanC);
			this.powerPerTick = powerPerTick;
			this.minIndoorCoolingC = minIndoorCoolingC;
			this.maxIndoorCoolingC = maxIndoorCoolingC;
			this.minOutdoorCoolingC = minOutdoorCoolingC;
			this.maxOutdoorCoolingC = maxOutdoorCoolingC;
		}

		public float evalTempFraction(float envTempC) {
			if(envTempC < minTempC) return 0.0F;
			float f = (envTempC - minTempC) / fullScaleSpanC;
			if(f < 0.0F) return 0.0F;
			return f > 1.0F ? 1.0F : f;
		}

		public float evalRateMultiplier(float envTempC) {
			return 1.0F + evalTempFraction(envTempC) * 2.0F;
		}

		public float evalIndoorCoolingC(float envTempC) {
			float f = evalTempFraction(envTempC);
			return minIndoorCoolingC + (maxIndoorCoolingC - minIndoorCoolingC) * f;
		}

		public float evalOutdoorCoolingC(float envTempC) {
			float f = evalTempFraction(envTempC);
			return minOutdoorCoolingC + (maxOutdoorCoolingC - minOutdoorCoolingC) * f;
		}
	}

	public static final class SolidCoolantEntry {
		public final ItemStack input;
		public final ItemStack output;       // 物品产出（与 fluidOutput 二选一）
		public final FluidType fluidOutput;  // 融化/升华流体产出（雪球/冰/浮冰→水，干冰块→二氧化碳）
		public final int fluidOutputMb;
		public final float minTempC;
		public final float fullScaleSpanC;
		public final int baseDurationTicks;
		public final long powerPerTick;
		public final float minIndoorCoolingC;
		public final float maxIndoorCoolingC;
		public final float minOutdoorCoolingC;
		public final float maxOutdoorCoolingC;

		public SolidCoolantEntry(ItemStack input, ItemStack output, FluidType fluidOutput, int fluidOutputMb,
				float minTempC, float fullScaleSpanC, int baseDurationTicks, long powerPerTick,
				float minIndoorCoolingC, float maxIndoorCoolingC,
				float minOutdoorCoolingC, float maxOutdoorCoolingC) {
			this.input = input;
			this.output = output;
			this.fluidOutput = fluidOutput != null ? fluidOutput : Fluids.NONE;
			this.fluidOutputMb = Math.max(0, fluidOutputMb);
			this.minTempC = Math.max(MIN_OPERATING_TEMP_C, minTempC);
			this.fullScaleSpanC = Math.max(20.0F, fullScaleSpanC);
			this.baseDurationTicks = Math.max(20, baseDurationTicks);
			this.powerPerTick = powerPerTick;
			this.minIndoorCoolingC = minIndoorCoolingC;
			this.maxIndoorCoolingC = maxIndoorCoolingC;
			this.minOutdoorCoolingC = minOutdoorCoolingC;
			this.maxOutdoorCoolingC = maxOutdoorCoolingC;
		}

		public boolean matches(ItemStack stack) {
			if(stack == null || input == null) return false;
			if(stack.getItem() != input.getItem()) return false;
			return input.getItemDamage() == 32767 || stack.getItemDamage() == input.getItemDamage();
		}

		public float evalTempFraction(float envTempC) {
			if(envTempC < minTempC) return 0.0F;
			float f = (envTempC - minTempC) / fullScaleSpanC;
			if(f < 0.0F) return 0.0F;
			return f > 1.0F ? 1.0F : f;
		}

		public float evalSpeedMultiplier(float envTempC) {
			return 1.0F + evalTempFraction(envTempC) * 1.5F;
		}

		public float evalIndoorCoolingC(float envTempC) {
			float f = evalTempFraction(envTempC);
			return minIndoorCoolingC + (maxIndoorCoolingC - minIndoorCoolingC) * f;
		}

		public float evalOutdoorCoolingC(float envTempC) {
			float f = evalTempFraction(envTempC);
			return minOutdoorCoolingC + (maxOutdoorCoolingC - minOutdoorCoolingC) * f;
		}
	}

	private static final List<FluidCoolantEntry> FLUID_ENTRIES = new ArrayList<FluidCoolantEntry>();
	private static final List<SolidCoolantEntry> SOLID_ENTRIES = new ArrayList<SolidCoolantEntry>();
	private static boolean initialized = false;

	private GasHeatExchangeCoolerRecipes() {}

	public static void init() {
		FLUID_ENTRIES.clear();
		SOLID_ENTRIES.clear();

		// ---- 一、流体 → 流体（左罐 → 右罐，严格遵循环境温度门槛） ----
		// 1) 冷四氟甲烷 -> 四氟甲烷（≥45°C）
		addFluid(Fluids.PERFLUOROMETHYL_COLD, 10, Fluids.PERFLUOROMETHYL, 10,
				45.0F, 120.0F, 5_000L, 75.0F, 135.0F, 50.0F, 85.0F);
		// 2) 冷却液 -> 热冷却液（≥45°C；60°C 慢速换热，150°C 满速换热）
		addFluid(Fluids.COOLANT, 10, Fluids.COOLANT_HOT, 10,
				45.0F, 105.0F, 2_000L, 30.0F, 55.0F, 20.0F, 35.0F);
		// 3) 水 -> 蒸汽（≥100°C；1:100 严格对齐 HBM FT_Heatable，60°C 放水无效）
		addFluid(Fluids.WATER, 2, Fluids.STEAM, 200,
				100.0F, 100.0F, 1_000L, 18.0F, 34.0F, 12.0F, 22.0F);

		// ---- 二、固态冷源（≥45°C 起生效，融化/升华输出对应水或二氧化碳至右罐） ----
		SOLID_ENTRIES.add(new SolidCoolantEntry(
				new ItemStack(Items.snowball, 1), null, Fluids.WATER, 250,
				45.0F, 90.0F, 80, 800L, 10.0F, 16.0F, 6.0F, 10.0F));
		SOLID_ENTRIES.add(new SolidCoolantEntry(
				new ItemStack(Blocks.ice, 1), null, Fluids.WATER, 1_000,
				45.0F, 90.0F, 180, 1_000L, 12.0F, 20.0F, 8.0F, 14.0F));
		SOLID_ENTRIES.add(new SolidCoolantEntry(
				new ItemStack(Blocks.packed_ice, 1), null, Fluids.WATER, 1_000,
				45.0F, 100.0F, 280, 1_200L, 16.0F, 28.0F, 11.0F, 18.0F));
		if(CoreboundBlocks.dry_ice != null) {
			SOLID_ENTRIES.add(new SolidCoolantEntry(
					new ItemStack(CoreboundBlocks.dry_ice, 1), null, Fluids.CARBONDIOXIDE, 1_000,
					45.0F, 110.0F, 360, 1_800L, 30.0F, 48.0F, 20.0F, 32.0F));
		}

		// ---- 三、高温吸热烘干 / 脱水煅烧（≥120°C~180°C，纯物品 → 物品） ----
		SOLID_ENTRIES.add(new SolidCoolantEntry(
				new ItemStack(Items.clay_ball, 1), new ItemStack(Items.brick, 1), Fluids.NONE, 0,
				120.0F, 100.0F, 100, 1_000L, 14.0F, 24.0F, 10.0F, 16.0F));
		SOLID_ENTRIES.add(new SolidCoolantEntry(
				new ItemStack(Blocks.cobblestone, 1), new ItemStack(Blocks.stone, 1), Fluids.NONE, 0,
				150.0F, 110.0F, 120, 1_200L, 18.0F, 30.0F, 12.0F, 20.0F));
		SOLID_ENTRIES.add(new SolidCoolantEntry(
				new ItemStack(Blocks.sand, 1), new ItemStack(Blocks.glass, 1), Fluids.NONE, 0,
				150.0F, 110.0F, 120, 1_200L, 18.0F, 30.0F, 12.0F, 20.0F));
		SOLID_ENTRIES.add(new SolidCoolantEntry(
				new ItemStack(com.hbm.items.ModItems.powder_limestone, 1),
				new ItemStack(com.hbm.items.ModItems.powder_calcium, 1), Fluids.NONE, 0,
				180.0F, 120.0F, 140, 1_500L, 22.0F, 36.0F, 15.0F, 24.0F));

		initialized = true;
	}

	private static void ensureInit() {
		if(!initialized) init();
	}

	private static void addFluid(FluidType in, int inRate, FluidType out, int outRate,
			float minTempC, float spanC, long power,
			float minInC, float maxInC, float minOutC, float maxOutC) {
		if(in == null || in == Fluids.NONE || out == null || out == Fluids.NONE) return;
		FLUID_ENTRIES.add(new FluidCoolantEntry(in, inRate, out, outRate, minTempC, spanC, power, minInC, maxInC, minOutC, maxOutC));
	}

	public static FluidCoolantEntry matchFluid(FluidType type) {
		ensureInit();
		if(type == null || type == Fluids.NONE) return null;
		for(int i = 0; i < FLUID_ENTRIES.size(); i++) {
			FluidCoolantEntry e = FLUID_ENTRIES.get(i);
			if(e.input == type) return e;
		}
		return null;
	}

	public static SolidCoolantEntry matchSolid(ItemStack stack) {
		ensureInit();
		if(stack == null || stack.getItem() == null) return null;
		for(int i = 0; i < SOLID_ENTRIES.size(); i++) {
			SolidCoolantEntry e = SOLID_ENTRIES.get(i);
			if(e.matches(stack)) return e;
		}
		return null;
	}

	public static boolean isSupportedFluid(FluidType type) {
		return matchFluid(type) != null;
	}

	public static boolean isSupportedSolid(ItemStack stack) {
		return matchSolid(stack) != null;
	}

	public static List<FluidCoolantEntry> getFluidEntries() {
		ensureInit();
		return Collections.unmodifiableList(FLUID_ENTRIES);
	}

	public static List<SolidCoolantEntry> getSolidEntries() {
		ensureInit();
		return Collections.unmodifiableList(SOLID_ENTRIES);
	}
}
