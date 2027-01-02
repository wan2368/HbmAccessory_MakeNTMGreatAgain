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
 * 气体吸收冷却塔（Gas Heat Exchange Cooler）配方表：
 * 回归纯粹的环境吸热制冷机，所有冷媒严格绑定最低启动温度（minStartTempC）与最低可降至温度（minFloorTempC）。
 * <ul>
 *   <li><b>流体换热</b>：水→蒸汽(≥105°C/底线100°C)、冷却液→热冷却液(≥40°C/底线30°C)、
 *       四氟甲烷→热四氟甲烷(≥30°C/底线20°C)、冷四氟甲烷→四氟甲烷(≥10°C/底线0°C)；</li>
 *   <li><b>固态相变冷源</b>：雪球/冰/浮冰→水、干冰块→二氧化碳（底线0°C，输出至右罐）。</li>
 * </ul>
 */
public final class GasHeatExchangeCoolerRecipes {

	/** 机器全局最低可启动环境温度（°C）。 */
	public static final float MIN_OPERATING_TEMP_C = 10.0F;

	public static final class FluidCoolantEntry {
		public final FluidType input;
		public final int baseInputPerTick;
		public final FluidType output;
		public final int baseOutputPerTick;
		public final float minStartTempC;
		public final float minTempC; // 与 minStartTempC 等价，保留兼容
		public final float minFloorTempC;
		/** 最高耐受工作温度上限（°C；<=0 表示全温区无上限）。 */
		public final float maxOperatingTempC;
		public final float fullScaleSpanC;
		public final long powerPerTick;
		public final float minIndoorCoolingC;
		public final float maxIndoorCoolingC;
		public final float minOutdoorCoolingC;
		public final float maxOutdoorCoolingC;

		public FluidCoolantEntry(FluidType input, int baseInputPerTick, FluidType output, int baseOutputPerTick,
				float minStartTempC, float minFloorTempC, float maxOperatingTempC, float fullScaleSpanC, long powerPerTick,
				float minIndoorCoolingC, float maxIndoorCoolingC,
				float minOutdoorCoolingC, float maxOutdoorCoolingC) {
			this.input = input;
			this.baseInputPerTick = Math.max(1, baseInputPerTick);
			this.output = output != null ? output : Fluids.NONE;
			this.baseOutputPerTick = Math.max(0, baseOutputPerTick);
			this.minStartTempC = Math.max(MIN_OPERATING_TEMP_C, minStartTempC);
			this.minTempC = this.minStartTempC;
			this.minFloorTempC = Math.min(this.minStartTempC, minFloorTempC);
			this.maxOperatingTempC = maxOperatingTempC > 0.0F ? Math.max(this.minStartTempC + 10.0F, maxOperatingTempC) : 0.0F;
			this.fullScaleSpanC = Math.max(20.0F, fullScaleSpanC);
			this.powerPerTick = powerPerTick;
			this.minIndoorCoolingC = minIndoorCoolingC;
			this.maxIndoorCoolingC = maxIndoorCoolingC;
			this.minOutdoorCoolingC = minOutdoorCoolingC;
			this.maxOutdoorCoolingC = maxOutdoorCoolingC;
		}

		public boolean isOverMaxTemp(float envTempC, boolean currentlyRunning) {
			if(maxOperatingTempC <= 0.0F) return false;
			return envTempC > (currentlyRunning ? (maxOperatingTempC + 3.0F) : maxOperatingTempC);
		}

		public float evalTempFraction(float envTempC) {
			if(envTempC <= minStartTempC) return 0.0F;
			float f = (envTempC - minStartTempC) / fullScaleSpanC;
			if(f < 0.0F) return 0.0F;
			return f > 1.0F ? 1.0F : f;
		}

		/** 转化速率倍率（与当前环境温度实时挂钩：趋近底线平缓降至 0.35x，高温升至 3.0x）。 */
		public float evalRateMultiplier(float envTempC) {
			if(envTempC >= minStartTempC) {
				return 1.0F + evalTempFraction(envTempC) * 2.0F;
			}
			float span = Math.max(1.0F, minStartTempC - minFloorTempC);
			float u = (envTempC - minFloorTempC) / span;
			if(u < 0.0F) u = 0.0F;
			else if(u > 1.0F) u = 1.0F;
			return 0.35F + 0.65F * u;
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
		public final ItemStack output;       // 预留兼容（当前均为流体相变输出）
		public final FluidType fluidOutput;  // 融化/升华流体产出（雪球/冰/浮冰→水，干冰块→二氧化碳）
		public final int fluidOutputMb;
		public final float minStartTempC;
		public final float minTempC; // 与 minStartTempC 等价，保留兼容
		public final float minFloorTempC;
		/** 最高耐受工作温度上限（°C；<=0 表示全温区无上限）。 */
		public final float maxOperatingTempC;
		public final float fullScaleSpanC;
		public final int baseDurationTicks;
		public final long powerPerTick;
		public final float minIndoorCoolingC;
		public final float maxIndoorCoolingC;
		public final float minOutdoorCoolingC;
		public final float maxOutdoorCoolingC;

		public SolidCoolantEntry(ItemStack input, ItemStack output, FluidType fluidOutput, int fluidOutputMb,
				float minStartTempC, float minFloorTempC, float maxOperatingTempC, float fullScaleSpanC, int baseDurationTicks, long powerPerTick,
				float minIndoorCoolingC, float maxIndoorCoolingC,
				float minOutdoorCoolingC, float maxOutdoorCoolingC) {
			this.input = input;
			this.output = output;
			this.fluidOutput = fluidOutput != null ? fluidOutput : Fluids.NONE;
			this.fluidOutputMb = Math.max(0, fluidOutputMb);
			this.minStartTempC = Math.max(MIN_OPERATING_TEMP_C, minStartTempC);
			this.minTempC = this.minStartTempC;
			this.minFloorTempC = Math.min(this.minStartTempC, minFloorTempC);
			this.maxOperatingTempC = maxOperatingTempC > 0.0F ? Math.max(this.minStartTempC + 10.0F, maxOperatingTempC) : 0.0F;
			this.fullScaleSpanC = Math.max(20.0F, fullScaleSpanC);
			this.baseDurationTicks = Math.max(20, baseDurationTicks);
			this.powerPerTick = powerPerTick;
			this.minIndoorCoolingC = minIndoorCoolingC;
			this.maxIndoorCoolingC = maxIndoorCoolingC;
			this.minOutdoorCoolingC = minOutdoorCoolingC;
			this.maxOutdoorCoolingC = maxOutdoorCoolingC;
		}

		public boolean isOverMaxTemp(float envTempC, boolean currentlyRunning) {
			if(maxOperatingTempC <= 0.0F) return false;
			return envTempC > (currentlyRunning ? (maxOperatingTempC + 3.0F) : maxOperatingTempC);
		}

		public boolean matches(ItemStack stack) {
			if(stack == null || input == null) return false;
			if(stack.getItem() != input.getItem()) return false;
			return input.getItemDamage() == 32767 || stack.getItemDamage() == input.getItemDamage();
		}

		public float evalTempFraction(float envTempC) {
			if(envTempC <= minStartTempC) return 0.0F;
			float f = (envTempC - minStartTempC) / fullScaleSpanC;
			if(f < 0.0F) return 0.0F;
			return f > 1.0F ? 1.0F : f;
		}

		/** 固态相变转化速率倍率（与当前环境温度实时挂钩：趋近底线平缓降至 0.35x，高温升至 2.5x）。 */
		public float evalSpeedMultiplier(float envTempC) {
			if(envTempC >= minStartTempC) {
				return 1.0F + evalTempFraction(envTempC) * 1.5F;
			}
			float span = Math.max(1.0F, minStartTempC - minFloorTempC);
			float u = (envTempC - minFloorTempC) / span;
			if(u < 0.0F) u = 0.0F;
			else if(u > 1.0F) u = 1.0F;
			return 0.35F + 0.65F * u;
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

		// ---- 一、流体轨（4 档梯度，左罐 → 右罐，严格遵循物理启动门槛、制冷底线与耐热上限） ----
		// 1) 水 -> 蒸汽（100°C 沸腾：≥105°C 启动，底线 100°C，上限 260°C）
		addFluid(Fluids.WATER, 2, Fluids.STEAM, 200,
				105.0F, 100.0F, 260.0F, 100.0F, 1_000L, 18.0F, 34.0F, 12.0F, 22.0F);
		// 2) 冷却液 -> 热冷却液（液冷：≥40°C 启动，底线 30°C，上限 180°C）
		addFluid(Fluids.COOLANT, 10, Fluids.COOLANT_HOT, 10,
				40.0F, 30.0F, 180.0F, 105.0F, 2_000L, 30.0F, 55.0F, 20.0F, 35.0F);
		// 3) 四氟甲烷 -> 热四氟甲烷（高沸热媒：≥30°C 启动，底线 20°C，上限 350°C）
		addFluid(Fluids.PERFLUOROMETHYL, 10, Fluids.PERFLUOROMETHYL_HOT, 10,
				30.0F, 20.0F, 350.0F, 110.0F, 3_500L, 45.0F, 85.0F, 30.0F, 55.0F);
		// 4) 冷四氟甲烷 -> 四氟甲烷（深冷终极冷媒：≥10°C 启动，底线锁定 0°C，全温区无上限）
		addFluid(Fluids.PERFLUOROMETHYL_COLD, 10, Fluids.PERFLUOROMETHYL, 10,
				10.0F, 0.0F, 0.0F, 120.0F, 5_000L, 75.0F, 135.0F, 50.0F, 85.0F);

		// ---- 二、物品轨（纯相变冷源，左槽 → 右罐流体输出，附耐热上限） ----
		SOLID_ENTRIES.add(new SolidCoolantEntry(
				new ItemStack(Items.snowball, 1), null, Fluids.WATER, 250,
				25.0F, 15.0F, 100.0F, 90.0F, 80, 800L, 10.0F, 16.0F, 6.0F, 10.0F));
		SOLID_ENTRIES.add(new SolidCoolantEntry(
				new ItemStack(Blocks.ice, 1), null, Fluids.WATER, 1_000,
				20.0F, 10.0F, 120.0F, 90.0F, 180, 1_000L, 12.0F, 20.0F, 8.0F, 14.0F));
		SOLID_ENTRIES.add(new SolidCoolantEntry(
				new ItemStack(Blocks.packed_ice, 1), null, Fluids.WATER, 1_000,
				15.0F, 5.0F, 150.0F, 100.0F, 280, 1_200L, 16.0F, 28.0F, 11.0F, 18.0F));
		if(CoreboundBlocks.dry_ice != null) {
			SOLID_ENTRIES.add(new SolidCoolantEntry(
					new ItemStack(CoreboundBlocks.dry_ice, 1), null, Fluids.CARBONDIOXIDE, 1_000,
					10.0F, 0.0F, 220.0F, 110.0F, 360, 1_800L, 30.0F, 48.0F, 20.0F, 32.0F));
		}

		initialized = true;
	}

	private static void ensureInit() {
		if(!initialized) init();
	}

	private static void addFluid(FluidType in, int inRate, FluidType out, int outRate,
			float minStartTempC, float minFloorTempC, float maxOperatingTempC, float spanC, long power,
			float minInC, float maxInC, float minOutC, float maxOutC) {
		if(in == null || in == Fluids.NONE || out == null || out == Fluids.NONE) return;
		FLUID_ENTRIES.add(new FluidCoolantEntry(
				in, inRate, out, outRate, minStartTempC, minFloorTempC, maxOperatingTempC, spanC, power, minInC, maxInC, minOutC, maxOutC));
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
