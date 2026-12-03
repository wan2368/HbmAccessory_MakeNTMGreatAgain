package com.makentmgreatagain.recipes;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import com.hbm.inventory.FluidStack;
import com.hbm.inventory.fluid.FluidType;
import com.hbm.inventory.fluid.Fluids;
import com.hbm.inventory.fluid.tank.FluidTank;
import com.hbm.items.ModItems;
import com.makentmgreatagain.init.ModFluids;

import net.minecraft.init.Blocks;
import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;
import net.minecraftforge.oredict.OreDictionary;

/**
 * 工业发酵器（Industrial Fermenter）配方注册表。
 *
 * <p>支持三类输入形态，按优先级自动匹配（避免通用配方遮挡复合配方）：</p>
 * <ol>
 *   <li><b>固体 + 流体</b>（最优先）</li>
 *   <li><b>纯固体</b>（{@code fluidInput == null}）</li>
 *   <li><b>纯流体</b>（{@code solidInput == null}）</li>
 * </ol>
 * <p>每条配方最多可同时产出 <b>2 种固体 + 2 种流体</b>（其中 {@code fluidOut1} 写入主输出罐并驱动 3D 正面视窗液色与液位）。</p>
 */
public final class IndustrialFermenterRecipes {

	public static final class FermenterRecipe {
		public final ItemStack solidInput;   // 可为 null（纯流体配方）
		public final FluidStack fluidInput;  // 可为 null（纯固体配方）
		public final ItemStack solidOut1;    // 可为 null
		public final ItemStack solidOut2;    // 可为 null
		public final FluidStack fluidOut1;   // 可为 null（主输出流体，联动 3D 视窗）
		public final FluidStack fluidOut2;   // 可为 null（副输出流体）
		public final int duration;           // 基础耗时（ticks）
		public final long powerPerTick;      // 基础耗电（HE/t）

		public FermenterRecipe(ItemStack solidInput, FluidStack fluidInput,
				ItemStack solidOut1, ItemStack solidOut2,
				FluidStack fluidOut1, FluidStack fluidOut2,
				int duration, long powerPerTick) {
			this.solidInput = solidInput;
			this.fluidInput = fluidInput;
			this.solidOut1 = solidOut1;
			this.solidOut2 = solidOut2;
			this.fluidOut1 = fluidOut1;
			this.fluidOut2 = fluidOut2;
			this.duration = Math.max(1, duration);
			this.powerPerTick = Math.max(0L, powerPerTick);
		}

		public boolean isSolidAndFluid() { return solidInput != null && fluidInput != null; }
		public boolean isSolidOnly()     { return solidInput != null && fluidInput == null; }
		public boolean isFluidOnly()     { return solidInput == null && fluidInput != null; }
	}

	private static final List<FermenterRecipe> RECIPES = new ArrayList<FermenterRecipe>();
	private static boolean initialized = false;

	private IndustrialFermenterRecipes() {}

	public static void init() {
		if(initialized) return;
		initialized = true;
		RECIPES.clear();

		// ==================== 1. 植物油 & 鱼油线 ====================
		// 向日葵 + 水 → 葵花油 + 沼气 + 生物质
		add(new ItemStack(Blocks.double_plant, 4, 0), new FluidStack(Fluids.WATER, 250),
				new ItemStack(ModItems.biomass, 1), null,
				new FluidStack(Fluids.SUNFLOWEROIL, 450), new FluidStack(Fluids.BIOGAS, 150),
				100, 120L);
		// 向日葵（纯固体）→ 葵花油 + 生物质
		add(new ItemStack(Blocks.double_plant, 4, 0), null,
				new ItemStack(ModItems.biomass, 1), null,
				new FluidStack(Fluids.SUNFLOWEROIL, 250), null,
				120, 100L);

		// 小麦种子 + 水 → 葵花油 + 二氧化碳 + 生物质
		add(new ItemStack(Items.wheat_seeds, 8), new FluidStack(Fluids.WATER, 250),
				new ItemStack(ModItems.biomass, 1), null,
				new FluidStack(Fluids.SUNFLOWEROIL, 300), new FluidStack(Fluids.CARBONDIOXIDE, 150),
				100, 120L);
		// 小麦种子（纯固体）→ 种子浆 + 生物质
		add(new ItemStack(Items.wheat_seeds, 8), null,
				new ItemStack(ModItems.biomass, 1), null,
				new FluidStack(Fluids.SEEDSLURRY, 300), null,
				100, 100L);

		// 南瓜种子 + 水 → 葵花油 + 二氧化碳 + 生物质
		add(new ItemStack(Items.pumpkin_seeds, 8), new FluidStack(Fluids.WATER, 250),
				new ItemStack(ModItems.biomass, 1), null,
				new FluidStack(Fluids.SUNFLOWEROIL, 300), new FluidStack(Fluids.CARBONDIOXIDE, 150),
				100, 120L);
		// 南瓜种子（纯固体）→ 种子浆 + 生物质
		add(new ItemStack(Items.pumpkin_seeds, 8), null,
				new ItemStack(ModItems.biomass, 1), null,
				new FluidStack(Fluids.SEEDSLURRY, 300), null,
				100, 100L);

		// 西瓜种子 + 水 → 葵花油 + 二氧化碳 + 生物质
		add(new ItemStack(Items.melon_seeds, 8), new FluidStack(Fluids.WATER, 250),
				new ItemStack(ModItems.biomass, 1), null,
				new FluidStack(Fluids.SUNFLOWEROIL, 300), new FluidStack(Fluids.CARBONDIOXIDE, 150),
				100, 120L);
		// 西瓜种子（纯固体）→ 种子浆 + 生物质
		add(new ItemStack(Items.melon_seeds, 8), null,
				new ItemStack(ModItems.biomass, 1), null,
				new FluidStack(Fluids.SEEDSLURRY, 300), null,
				100, 100L);

		// 鱼 + 水 → 鱼油 + 沼气 + 骨粉（每条鱼 150 mB 鱼油）
		add(new ItemStack(Items.fish, 1, OreDictionary.WILDCARD_VALUE), new FluidStack(Fluids.WATER, 100),
				new ItemStack(Items.dye, 1, 15), null,
				new FluidStack(Fluids.FISHOIL, 150), new FluidStack(Fluids.BIOGAS, 50),
				60, 120L);
		// 鱼（纯固体）→ 鱼油（每条鱼 150 mB 鱼油）
		add(new ItemStack(Items.fish, 1, OreDictionary.WILDCARD_VALUE), null,
				null, null,
				new FluidStack(Fluids.FISHOIL, 150), null,
				60, 100L);

		// ==================== 2. 糖醇、乙酸 & 生物柴油线 ====================
		// 糖 + 水 → 乙醇 + 二氧化碳
		add(new ItemStack(Items.sugar, 4), new FluidStack(Fluids.WATER, 500),
				null, null,
				new FluidStack(Fluids.ETHANOL, 600), new FluidStack(Fluids.CARBONDIOXIDE, 300),
				100, 120L);
		// 甘蔗 + 水 → 乙醇 + 二氧化碳 + 生物质
		add(new ItemStack(Items.reeds, 4), new FluidStack(Fluids.WATER, 500),
				new ItemStack(ModItems.biomass, 1), null,
				new FluidStack(Fluids.ETHANOL, 500), new FluidStack(Fluids.CARBONDIOXIDE, 250),
				120, 140L);
		// 小麦 + 水 → 乙醇 + 二氧化碳 + 生物质
		add(new ItemStack(Items.wheat, 4), new FluidStack(Fluids.WATER, 500),
				new ItemStack(ModItems.biomass, 1), null,
				new FluidStack(Fluids.ETHANOL, 450), new FluidStack(Fluids.CARBONDIOXIDE, 250),
				120, 140L);
		// 苹果 + 水 → 乙醇 + 二氧化碳 + 生物质
		add(new ItemStack(Items.apple, 4), new FluidStack(Fluids.WATER, 500),
				new ItemStack(ModItems.biomass, 1), null,
				new FluidStack(Fluids.ETHANOL, 500), new FluidStack(Fluids.CARBONDIOXIDE, 200),
				120, 140L);
		// 马铃薯 + 水 → 乙醇 + 二氧化碳 + 生物质
		add(new ItemStack(Items.potato, 4), new FluidStack(Fluids.WATER, 500),
				new ItemStack(ModItems.biomass, 1), null,
				new FluidStack(Fluids.ETHANOL, 450), new FluidStack(Fluids.CARBONDIOXIDE, 200),
				120, 140L);
		// 西瓜片 + 水 → 乙醇 + 二氧化碳 + 生物质
		add(new ItemStack(Items.melon, 8), new FluidStack(Fluids.WATER, 250),
				new ItemStack(ModItems.biomass, 1), null,
				new FluidStack(Fluids.ETHANOL, 400), new FluidStack(Fluids.CARBONDIOXIDE, 200),
				100, 120L);

		// 乙醇（纯流体）→ 乙酸 + 二氧化碳
		if(ModFluids.ACETIC_ACID.type != null) {
			add(null, new FluidStack(Fluids.ETHANOL, 1000),
					null, null,
					new FluidStack(ModFluids.ACETIC_ACID.type, 800), new FluidStack(Fluids.CARBONDIOXIDE, 200),
					140, 180L);
		}
		// 葵花油（纯流体）→ 生物燃料 + 甘油
		if(ModFluids.GLYCEROL.type != null) {
			add(null, new FluidStack(Fluids.SUNFLOWEROIL, 1000),
					null, null,
					new FluidStack(Fluids.BIOFUEL, 750), new FluidStack(ModFluids.GLYCEROL.type, 250),
					160, 200L);
			// 鱼油（纯流体）→ 生物燃料 + 甘油
			add(null, new FluidStack(Fluids.FISHOIL, 1000),
					null, null,
					new FluidStack(Fluids.BIOFUEL, 700), new FluidStack(ModFluids.GLYCEROL.type, 250),
					160, 200L);
		}

		// ==================== 3. 厌氧沼气、生物原油 & 木浆线 ====================
		// 生物质（纯固体）→ 沼气 + 乙醇 + 灰烬
		add(new ItemStack(ModItems.biomass, 4), null,
				new ItemStack(ModItems.powder_ash, 1), null,
				new FluidStack(Fluids.BIOGAS, 450), new FluidStack(Fluids.ETHANOL, 200),
				120, 120L);
		// 压缩生物质 + 水 → 生物原油 + 沼气 + 肥料
		if(ModFluids.BIO_CRUDE.type != null) {
			add(new ItemStack(ModItems.biomass_compressed, 2), new FluidStack(Fluids.WATER, 500),
					new ItemStack(ModItems.powder_fertilizer, 1), null,
					new FluidStack(ModFluids.BIO_CRUDE.type, 500), new FluidStack(Fluids.BIOGAS, 300),
					160, 200L);
		}
		// 锯末 + 硫酸 → 木浆 + 甲醇
		if(ModFluids.WOOD_MASH.type != null && ModFluids.METHANOL.type != null) {
			add(new ItemStack(ModItems.powder_sawdust, 4), new FluidStack(Fluids.SULFURIC_ACID, 250),
					null, null,
					new FluidStack(ModFluids.WOOD_MASH.type, 500), new FluidStack(ModFluids.METHANOL.type, 250),
					140, 180L);
		}

		// ==================== 4. 动物 / 虫族非植物有机发酵线 ====================
		// 腐肉 + 水 → 氨 + 沼气 + 骨粉
		if(ModFluids.AMMONIA.type != null) {
			add(new ItemStack(Items.rotten_flesh, 4), new FluidStack(Fluids.WATER, 500),
					new ItemStack(Items.dye, 1, 15), null,
					new FluidStack(ModFluids.AMMONIA.type, 400), new FluidStack(Fluids.BIOGAS, 400),
					120, 150L);
		}
		// 雕虫肉 + 水 → 血液 + 沼气 + 骨粉
		add(new ItemStack(ModItems.glyphid_meat, 2), new FluidStack(Fluids.WATER, 500),
				new ItemStack(Items.dye, 1, 15), null,
				new FluidStack(Fluids.BLOOD, 500), new FluidStack(Fluids.BIOGAS, 300),
				140, 180L);

		// ==================== 5. 菌类 & 特殊发酵线 ====================
		// 红蘑菇 + 水 → 乙醇 + 经验液 + 生物质
		add(new ItemStack(Blocks.red_mushroom, 4), new FluidStack(Fluids.WATER, 500),
				new ItemStack(ModItems.biomass, 1), null,
				new FluidStack(Fluids.ETHANOL, 400), new FluidStack(Fluids.XPJUICE, 150),
				140, 160L);
		// 棕蘑菇 + 水 → 乙醇 + 经验液 + 生物质
		add(new ItemStack(Blocks.brown_mushroom, 4), new FluidStack(Fluids.WATER, 500),
				new ItemStack(ModItems.biomass, 1), null,
				new FluidStack(Fluids.ETHANOL, 400), new FluidStack(Fluids.XPJUICE, 150),
				140, 160L);
		// 地狱疣 + 水 → 乙醇 + 经验液
		add(new ItemStack(Items.nether_wart, 4), new FluidStack(Fluids.WATER, 500),
				null, null,
				new FluidStack(Fluids.ETHANOL, 500), new FluidStack(Fluids.XPJUICE, 300),
				140, 180L);
		// 原木 + 水 → 6×锯末 + 1250 mB 木油
		add(new ItemStack(Blocks.log, 4, OreDictionary.WILDCARD_VALUE), new FluidStack(Fluids.WATER, 500),
				new ItemStack(ModItems.powder_sawdust, 6), null,
				new FluidStack(Fluids.WOODOIL, 1250), null,
				160, 160L);
		// 毒马铃薯 + 水 → 胶体 + 沼气 + 肥料
		add(new ItemStack(Items.poisonous_potato, 4), new FluidStack(Fluids.WATER, 500),
				new ItemStack(ModItems.powder_fertilizer, 2), null,
				new FluidStack(Fluids.COLLOID, 400), new FluidStack(Fluids.BIOGAS, 300),
				120, 150L);

		// ==================== 6. 纯流体二次精炼发酵线 ====================
		// 种子浆（纯流体）→ 葵花油 + 沼气 + 生物质
		add(null, new FluidStack(Fluids.SEEDSLURRY, 1000),
				new ItemStack(ModItems.biomass, 1), null,
				new FluidStack(Fluids.SUNFLOWEROIL, 650), new FluidStack(Fluids.BIOGAS, 350),
				140, 160L);
		// 血液（纯流体）→ 胶体 + 氨
		if(ModFluids.AMMONIA.type != null) {
			add(null, new FluidStack(Fluids.BLOOD, 1000),
					null, null,
					new FluidStack(Fluids.COLLOID, 600), new FluidStack(ModFluids.AMMONIA.type, 400),
					140, 180L);
		}
	}

	public static void add(ItemStack solidIn, FluidStack fluidIn,
			ItemStack solidOut1, ItemStack solidOut2,
			FluidStack fluidOut1, FluidStack fluidOut2,
			int duration, long powerPerTick) {
		RECIPES.add(new FermenterRecipe(solidIn, fluidIn, solidOut1, solidOut2, fluidOut1, fluidOut2, duration, powerPerTick));
	}

	public static List<FermenterRecipe> getAll() {
		if(!initialized) init();
		return Collections.unmodifiableList(RECIPES);
	}

	/** 按 固体+流体 → 纯固体 → 纯流体 优先级自动匹配当前配方 */
	public static FermenterRecipe match(ItemStack solidIn, FluidTank fluidInTank) {
		if(!initialized) init();

		// 1. 优先匹配「固体 + 流体」
		for(FermenterRecipe r : RECIPES) {
			if(r.isSolidAndFluid() && matchesSolid(r.solidInput, solidIn) && matchesFluid(r.fluidInput, fluidInTank)) {
				return r;
			}
		}
		// 2. 其次匹配「纯固体」
		for(FermenterRecipe r : RECIPES) {
			if(r.isSolidOnly() && matchesSolid(r.solidInput, solidIn)) {
				return r;
			}
		}
		// 3. 最后匹配「纯流体」
		for(FermenterRecipe r : RECIPES) {
			if(r.isFluidOnly() && matchesFluid(r.fluidInput, fluidInTank)) {
				return r;
			}
		}
		return null;
	}

	private static boolean matchesSolid(ItemStack req, ItemStack have) {
		if(req == null) return true;
		if(have == null || have.stackSize < req.stackSize) return false;
		if(have.getItem() != req.getItem()) return false;
		int reqMeta = req.getItemDamage();
		return reqMeta == OreDictionary.WILDCARD_VALUE || have.getItemDamage() == reqMeta;
	}

	private static boolean matchesFluid(FluidStack req, FluidTank tank) {
		if(req == null) return true;
		if(tank == null) return false;
		FluidType type = tank.getTankType();
		return type != null && type == req.type && tank.getFill() >= req.fill;
	}
}
