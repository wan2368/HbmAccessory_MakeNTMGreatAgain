package com.makentmgreatagain.brew;

import java.util.Random;

import com.hbm.blocks.ModBlocks;
import com.hbm.blocks.generic.BlockNTMFlower.EnumFlowerType;
import com.hbm.blocks.generic.BlockTallPlant.EnumTallFlower;
import com.hbm.inventory.fluid.FluidType;
import com.hbm.inventory.fluid.Fluids;
import com.hbm.items.ItemEnums.EnumPlantType;
import com.hbm.items.ModItems;
import com.hbm.items.food.ItemConserve;
import com.hbm.potion.HbmPotion;
import com.makentmgreatagain.blocks.BlockBrewVat.VatMaterial;
import com.makentmgreatagain.brew.BrewData.BrewEffect;
import com.makentmgreatagain.init.ModFluids;
import com.makentmgreatagain.init.ModTarkovFood;

import net.minecraft.init.Blocks;
import net.minecraft.init.Items;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.potion.Potion;
import net.minecraftforge.fluids.FluidContainerRegistry;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fluids.IFluidContainerItem;

/**
 * 工业酿造机：风味自由协同加成 + 10 款隐藏传奇特调配方。
 *
 * <p>设计原则：绝不限制玩家自由混搭，任何组合都能酿出合理成品；
 * 当玩家自由探索出经典搭配或隐藏传奇组合时，额外赋予专属传奇酒名、高分奖励、风味词条与特色效果！</p>
 */
public final class BrewLegendary {

	private BrewLegendary() {}

	public static void applySynergiesAndLegends(FluidType baseFluid, ItemStack[] ingredients, ItemStack catalyst, BrewData out) {
		applySynergiesAndLegends(baseFluid, ingredients, catalyst, out, null, false, 1.0F, 0, 72.0F);
	}

	public static void applySynergiesAndLegends(FluidType baseFluid, ItemStack[] ingredients, ItemStack catalyst,
			BrewData out, Random rand, boolean scorched) {
		applySynergiesAndLegends(baseFluid, ingredients, catalyst, out, rand, scorched, 1.0F, 0, 72.0F);
	}

	public static void applySynergiesAndLegends(FluidType baseFluid, ItemStack[] ingredients, ItemStack catalyst,
			BrewData out, Random rand, boolean scorched,
			float tierDurMult, int tierAmpPenalty, float tierFloor) {
		applySynergiesAndLegends(baseFluid, ingredients, catalyst, out, rand, scorched,
				tierDurMult, tierAmpPenalty, tierFloor, false);
	}

	public static void applySynergiesAndLegends(FluidType baseFluid, ItemStack[] ingredients, ItemStack catalyst,
			BrewData out, Random rand, boolean scorched,
			float tierDurMult, int tierAmpPenalty, float tierFloor, boolean hasOtherFluids) {
		boolean isGrainSpirit = isFluid(baseFluid, ModFluids.GRAIN_SPIRIT);
		boolean isFruitBrandy = isFluid(baseFluid, ModFluids.FRUIT_BRANDY);
		boolean isNukaDist = isFluid(baseFluid, ModFluids.NUKA_DISTILLATE);
		boolean isXenEssence = isFluid(baseFluid, ModFluids.XEN_ESSENCE);
		boolean isMaltAny = isGrainSpirit || isFluid(baseFluid, ModFluids.MALT_WORT);
		boolean isFruitAny = isFruitBrandy || isFluid(baseFluid, ModFluids.FRUIT_MUST);
		boolean isNukaAny = isNukaDist || isFluid(baseFluid, ModFluids.NUKA_SYRUP);
		boolean isXenAny = isXenEssence || isFluid(baseFluid, ModFluids.XEN_NECTAR);
		boolean isBasicLiquid = (baseFluid == Fluids.WATER || baseFluid == Fluids.ETHANOL);
		boolean hasAroma = hasAnyItem(ingredients, com.makentmgreatagain.init.ModItems.aroma_concentrate);
		// ---- 1. 自由混搭风味协同（鼓励多维度自由创意搭配）----
		boolean hasSugarSweet = hasAnyItem(ingredients, Items.sugar, ModTarkovFood.get("pack_sugar"), ModTarkovFood.get("can_condensed_milk"), ModItems.cotton_candy);
		boolean hasMilk = hasAnyItem(ingredients, Items.milk_bucket, ModTarkovFood.get("can_condensed_milk"));
		boolean hasSweet = hasSugarSweet || hasMilk;
		boolean hasCocoa = hasItemMeta(ingredients, Items.dye, 3) || hasAnyItem(ingredients, ModTarkovFood.get("bar_alyonka"));
		boolean hasIce = hasAnyItem(ingredients, Items.snowball, Item.getItemFromBlock(Blocks.ice), Item.getItemFromBlock(Blocks.packed_ice))
				|| out.agingMode == BrewData.AGING_CRYO;
		boolean hasSalt = hasAnyItem(ingredients, com.makentmgreatagain.init.ModItems.powder_salt);
		boolean hasFruit = hasAnyItem(ingredients, Items.apple, Items.golden_apple, Items.melon, ModItems.lemon) || isFruitAny;
		boolean hasCoffee = hasAnyItem(ingredients, ModItems.coffee, ModItems.coffee_radium) || baseFluid == Fluids.MUG || baseFluid == Fluids.MUG_HOT;
		boolean hasCharcoal = hasItemMeta(ingredients, Items.coal, 1)
				|| (catalyst != null && catalyst.getItem() == Items.coal && catalyst.getItemDamage() == 1);
		boolean hasOakOrCharcoal = hasAnyItem(ingredients, Item.getItemFromBlock(Blocks.log), Item.getItemFromBlock(Blocks.planks))
				|| hasCharcoal
				|| BrewRegistry.isNaturalAgingWood(catalyst);
		boolean hasWheat = hasAnyItem(ingredients, Items.wheat);
		boolean hasPotato = hasAnyItem(ingredients, Items.potato, Items.baked_potato);
		boolean hasClayOrBrick = hasAnyItem(ingredients, Items.clay_ball, Items.brick);
		boolean hasReeds = hasAnyItem(ingredients, Items.reeds);
		boolean hasCactus = hasAnyItem(ingredients, Item.getItemFromBlock(Blocks.cactus));
		boolean hasDandelion = hasAnyItem(ingredients, Item.getItemFromBlock(Blocks.yellow_flower));
		boolean hasSunflower = hasItemMeta(ingredients, Item.getItemFromBlock(Blocks.double_plant), 0);
		boolean hasPoppy = hasAnyItem(ingredients, Item.getItemFromBlock(Blocks.red_flower));
		boolean hasSpruce = hasItemMeta(ingredients, Item.getItemFromBlock(Blocks.sapling), 1);
		boolean hasFern = hasItemMeta(ingredients, Item.getItemFromBlock(Blocks.tallgrass), 2);
		boolean hasPurpleDye = hasItemMeta(ingredients, Items.dye, 5);
		FluidType estradiolFluid = getHbmFluidSafe("ESTRADIOL");
		boolean hasEstradiol = (estradiolFluid != null && baseFluid == estradiolFluid)
				|| hasAnyItem(ingredients, ModItems.pill_red);

		Item flowerItem = ModBlocks.plant_flower != null ? Item.getItemFromBlock(ModBlocks.plant_flower) : null;
		Item tallItem = ModBlocks.plant_tall != null ? Item.getItemFromBlock(ModBlocks.plant_tall) : null;
		Item mushItem = ModBlocks.mush != null ? Item.getItemFromBlock(ModBlocks.mush) : null;
		boolean hasWeed = hasItemMeta(ingredients, flowerItem, EnumFlowerType.WEED.ordinal())
				|| hasItemMeta(ingredients, tallItem, EnumTallFlower.WEED.ordinal());
		boolean hasTobacco = hasItemMeta(ingredients, flowerItem, EnumFlowerType.TOBACCO.ordinal())
				|| hasItemMeta(ingredients, ModItems.plant_item, EnumPlantType.TOBACCO.ordinal())
				|| hasAnyItem(ingredients, ModItems.cigarette);
		boolean hasFoxglove = hasItemMeta(ingredients, flowerItem, EnumFlowerType.FOXGLOVE.ordinal());
		boolean hasMustardWillow = hasItemMeta(ingredients, ModItems.plant_item, EnumPlantType.MUSTARDWILLOW.ordinal())
				|| hasItemMeta(ingredients, flowerItem, EnumFlowerType.CD0.ordinal())
				|| hasItemMeta(ingredients, flowerItem, EnumFlowerType.CD1.ordinal())
				|| hasItemMeta(ingredients, tallItem, EnumTallFlower.CD2.ordinal())
				|| hasItemMeta(ingredients, tallItem, EnumTallFlower.CD3.ordinal())
				|| hasItemMeta(ingredients, tallItem, EnumTallFlower.CD4.ordinal());
		boolean hasGlowMush = hasAnyItem(ingredients, mushItem);
		boolean hasLemon = hasAnyItem(ingredients, ModItems.lemon);
		boolean hasStoneVessel = out.agingMode == BrewData.AGING_STONE;
		boolean hasLeadVessel = out.agingMode == BrewData.AGING_LEAD;

		if(hasCocoa && hasSweet) {
			addBonus(out, 6.0F, "丝绒奶巧");
		}
		if(hasIce && out.abv >= 25.0F) {
			addBonus(out, 5.0F, "冰火交融");
			out.spicy = Math.max(0, out.spicy - 10);
		}
		if(hasSalt && hasFruit) {
			addBonus(out, 5.0F, "海盐果韵");
		}
		if(hasCoffee && out.abv >= 20.0F) {
			addBonus(out, 6.0F, "爱尔兰咖香");
		}
		if(hasTobacco && hasOakOrCharcoal) {
			addBonus(out, 6.0F, "重泥煤烟熏");
		}
		if(hasWeed && hasSweet) {
			addBonus(out, 6.0F, "草本飞云");
		}
		if(hasMustardWillow && (hasLeadVessel || hasAnyItem(ingredients, ModItems.radaway, ModItems.radx))) {
			addBonus(out, 7.0F, "镉铅净滤");
			out.cleanseRad += 25.0F;
		}
		if(hasLemon && out.agingMode == BrewData.AGING_CRYO) {
			addBonus(out, 6.0F, "冰柠冷萃");
		}
		if(hasFoxglove && hasStoneVessel) {
			addBonus(out, 7.0F, "古法草药瓮");
		}
		if(hasAnyItem(ingredients, ModItems.meltdown_tool) && hasNuclearFuel(ingredients)) {
			addBonus(out, 8.0F, "堆芯正空泡");
			out.cherenkovGlow = true;
			out.igniteBurp = true;
			out.residualRad = Math.max(out.residualRad, 3.6F);
			if(out.specialTrait == BrewData.TRAIT_NONE) {
				out.specialTrait = BrewData.TRAIT_RAD_PULSE;
			}
		}

		// ---- 2. 10 款隐藏传奇秘酿（满足条件即升格为传说名酒！）----

		// 传奇 1：切尔诺贝利之泪（重水/异星精华基底 + 钴/铀料 + 伽马速陈 + 核子特调）
		if((baseFluid == Fluids.HEAVYWATER || baseFluid == Fluids.HEAVYWATER_HOT || isXenEssence)
				&& hasAnyItem(ingredients, ModItems.powder_cobalt, ModItems.powder_uranium, ModItems.powder_plutonium)
				&& (out.agingMode == BrewData.AGING_GAMMA || out.agingMode == BrewData.AGING_OVERDOSE)
				&& out.routeId == BrewData.ROUTE_NUCLEAR) {
			applyLegend(out, "切尔诺贝利之泪", 0x2CE6FF, 0x38F2FF, 18.0F, tierFloor, true, false, "冰蓝绝唱", "电离悲歌");
			out.cleanseRad = Math.max(out.cleanseRad, 35.0F);
			addScaledEffect(out, Potion.nightVision.id, 20 * 240, 0, tierDurMult, tierAmpPenalty);
			addScaledEffect(out, Potion.damageBoost.id, 20 * 180, 1, tierDurMult, tierAmpPenalty);
			if(HbmPotion.radx != null) addScaledEffect(out, HbmPotion.radx.id, 20 * 240, 0, tierDurMult, tierAmpPenalty);
			return;
		}

		// 传奇 2：量子香槟（核子精馏液/核子糖浆/乙醇/水 + 量子/星耀核子可乐 + 糖/萤石）
		if((isNukaAny || isBasicLiquid)
				&& hasAnyItem(ingredients, ModItems.bottle_quantum, ModItems.bottle_sparkle)
				&& (hasSweet || hasAnyItem(ingredients, Items.glowstone_dust))) {
			applyLegend(out, "量子香槟", 0x33EBFF, 0x66F5FF, 18.0F, tierFloor, true, false, "星耀气泡", "量子微醺");
			out.xpBonus = Math.max(out.xpBonus, 45);
			addScaledEffect(out, Potion.moveSpeed.id, 20 * 240, 1, tierDurMult, tierAmpPenalty);
			addScaledEffect(out, Potion.digSpeed.id, 20 * 240, 1, tierDurMult, tierAmpPenalty);
			return;
		}

		// 传奇 3：野火生命之水（野火基底或野火碎片 + 烈焰粉 + 高温精馏）
		if((baseFluid == Fluids.BALEFIRE || hasAnyItem(ingredients, ModItems.egg_balefire_shard))
				&& hasAnyItem(ingredients, Items.blaze_powder, Items.magma_cream)
				&& out.routeId == BrewData.ROUTE_DISTILL) {
			applyLegend(out, "野火生命之水", 0x6CFF38, 0x99FF55, 20.0F, tierFloor, true, true, "绿焰生命水", "96度烈魂");
			out.abv = Math.max(out.abv, 96.0F);
			addScaledEffect(out, Potion.fireResistance.id, 20 * 300, 0, tierDurMult, tierAmpPenalty);
			addScaledEffect(out, Potion.damageBoost.id, 20 * 180, 2, tierDurMult, tierAmpPenalty);
			return;
		}

		// 传奇 3B：地狱椒烈酒（谷物酒心/麦芽汁/乙醇/水 + 核子魔鬼椒/辣椒素晶体 + 糖或烈焰粉）
		boolean hasNuclearChili = hasAnyItem(ingredients,
				com.makentmgreatagain.init.ModItems.nuclear_chili,
				com.makentmgreatagain.init.ModItems.capsaicin_crystal);
		if((isMaltAny || isBasicLiquid) && hasNuclearChili
				&& (hasSweet || hasAnyItem(ingredients, Items.blaze_powder, com.makentmgreatagain.init.ModItems.capsaicin_crystal))) {
			applyLegend(out, "地狱椒烈酒", 0xD93014, 0xFF8C1A, 18.0F, tierFloor, true, false, "灼喉辛辣", "魔鬼椒魂");
			out.abv = Math.max(out.abv, 62.0F);
			out.spicy = 100;
			addScaledEffect(out, Potion.fireResistance.id, 20 * 240, 0, tierDurMult, tierAmpPenalty);
			addScaledEffect(out, Potion.damageBoost.id, 20 * 180, 1, tierDurMult, tierAmpPenalty);
			addScaledEffect(out, Potion.moveSpeed.id, 20 * 180, 0, tierDurMult, tierAmpPenalty);
			return;
		}

		// 传奇 4：曼巴特调 · 24号（任意基底 + 耐摔合金锭/粒 + 咖啡或核子可乐）
		if(hasAnyItem(ingredients, com.makentmgreatagain.init.ModItems.ingot_helicopter, com.makentmgreatagain.init.ModItems.nugget_helicopter)
				&& (hasCoffee || hasAnyItem(ingredients, ModItems.bottle_nuka, ModItems.bottle_quantum))) {
			applyLegend(out, "曼巴特调 · 24号", 0x8D38FF, 0xFFD24D, 22.0F, tierFloor, true, false, "紫金荣光", "曼巴精神");
			out.xpBonus = Math.max(out.xpBonus, 24);
			addScaledEffect(out, Potion.jump.id, 20 * 240, 2, tierDurMult, tierAmpPenalty);
			addScaledEffect(out, Potion.moveSpeed.id, 20 * 240, 1, tierDurMult, tierAmpPenalty);
			addScaledEffect(out, Potion.resistance.id, 20 * 180, 1, tierDurMult, tierAmpPenalty);
			return;
		}

		// 传奇 5A：白鸦葡萄园 · 白狼特酿（果香原液/果酒原醪/水/乙醇 + 苹果/金苹果 + 骨头 + 橡木自然陈酿 + 低温精酿；须先于波尔多传世红酒判定）
		if((isFruitAny || isBasicLiquid)
				&& hasAnyItem(ingredients, Items.apple, Items.golden_apple)
				&& hasAnyItem(ingredients, Items.bone)
				&& hasOakOrCharcoal && out.agingMode == BrewData.AGING_NATURAL
				&& out.routeId == BrewData.ROUTE_CRAFT) {
			applyLegend(out, "白鸦葡萄园 · 白狼特酿", 0x6E0E24, 0xE6C255, 20.0F, tierFloor, false, false, "白鸦庄园", "陶森特夕阳");
			out.abv = 14.0F;
			out.antiDizzy = true;
			out.restoreFood = Math.max(out.restoreFood, 6);
			out.residualRad = 0.0F;
			addScaledEffect(out, Potion.regeneration.id, 20 * 150, 1, tierDurMult, tierAmpPenalty);
			addScaledEffect(out, Potion.field_76444_x.id, 20 * 240, 1, tierDurMult, tierAmpPenalty);
			addScaledEffect(out, Potion.resistance.id, 20 * 240, 0, tierDurMult, tierAmpPenalty);
			return;
		}

		// 传奇 5B：猎魔人 12 种经典魔药（药理萃取路线优先匹配，与常规酒零冲突）
		if(applyWitcherPotions(baseFluid, isBasicLiquid, ingredients, out, tierDurMult, tierAmpPenalty, tierFloor,
				hasSugarSweet, hasMilk, hasCocoa, hasIce, hasCoffee, hasOakOrCharcoal, hasFoxglove)) {
			return;
		}

		// 传奇 5：波尔多百年红酒（果香原液/果酒原醪/水/乙醇 + 苹果/金苹果 + 橡木自然深陈 + 低温精酿）
		if((isFruitAny || isBasicLiquid)
				&& hasAnyItem(ingredients, Items.apple, Items.golden_apple)
				&& hasOakOrCharcoal && out.agingMode == BrewData.AGING_NATURAL
				&& out.routeId == BrewData.ROUTE_CRAFT) {
			applyLegend(out, "波尔多传世红酒", 0x7A1128, 0xFFD24D, 18.0F, tierFloor, false, false, "红宝石挂杯", "庄园橡木");
			out.residualRad = 0.0F;
			addScaledEffect(out, Potion.regeneration.id, 20 * 120, 1, tierDurMult, tierAmpPenalty);
			addScaledEffect(out, Potion.resistance.id, 20 * 240, 0, tierDurMult, tierAmpPenalty);
			return;
		}

		// 名酒 1：茅台系列（谷物酒心/麦芽汁/乙醇/水 + 小麦 + 黏土球/红砖 + 高温蒸馏；谷物酒心+石瓮大幅压低假酒率、易出飞天茅台）
		if((isMaltAny || isBasicLiquid)
				&& hasWheat && hasClayOrBrick
				&& out.routeId == BrewData.ROUTE_DISTILL) {
			applyMaotaiTierOrCounterfeit(baseFluid, out, hasStoneVessel, hasAroma, rand, scorched, tierDurMult, tierAmpPenalty);
			return;
		}

		// 名酒 2：五粮液（谷物酒心/麦芽汁/水/乙醇 + 小麦 + 土豆/烤土豆 + 高温蒸馏）
		if((isMaltAny || isBasicLiquid)
				&& hasWheat && hasPotato && !hasClayOrBrick
				&& out.routeId == BrewData.ROUTE_DISTILL) {
			applyFamous(out, "五粮液", 0xF2EFE4, 0xFFD24D, 16.0F, tierFloor, 52.0F, "浓香典范", "五谷谐调");
			out.residualRad = 0.0F;
			addScaledEffect(out, Potion.damageBoost.id, 20 * 210, 0, tierDurMult, tierAmpPenalty);
			addScaledEffect(out, Potion.digSpeed.id, 20 * 210, 0, tierDurMult, tierAmpPenalty);
			addScaledEffect(out, Potion.resistance.id, 20 * 180, 0, tierDurMult, tierAmpPenalty);
			return;
		}

		// 传奇 6：高地单麦威士忌（谷物酒心/麦芽汁 + 小麦/面包，或普通水/乙醇 + 面包 + 橡木/木炭 + 高温精馏）
		boolean hasBreadOnly = hasAnyItem(ingredients, Items.bread, ModTarkovFood.get("bread_baguette"));
		if(((isMaltAny && (hasWheat || hasBreadOnly)) || (isBasicLiquid && hasBreadOnly))
				&& hasOakOrCharcoal && out.routeId == BrewData.ROUTE_DISTILL) {
			applyLegend(out, "高地单麦威士忌", 0xC97622, 0xE6B84C, 17.0F, tierFloor, false, false, "泥煤烟熏", "单桶麦芽");
			addScaledEffect(out, Potion.damageBoost.id, 20 * 180, 1, tierDurMult, tierAmpPenalty);
			addScaledEffect(out, Potion.resistance.id, 20 * 180, 0, tierDurMult, tierAmpPenalty);
			return;
		}

		// 传奇 7：废土战地圣水（抗辐宁 + 金苹果/幽灵泪 + 药理萃取）
		if(hasAnyItem(ingredients, ModItems.radaway)
				&& hasAnyItem(ingredients, Items.golden_apple, Items.ghast_tear)
				&& out.routeId == BrewData.ROUTE_PHARMA) {
			applyLegend(out, "废土战地圣水", 0xFFB84D, 0xFFE680, 18.0F, tierFloor, false, false, "战地灵药", "清辐回春");
			out.cleanseRad = Math.max(out.cleanseRad, 150.0F);
			out.residualRad = 0.0F;
			addScaledEffect(out, Potion.regeneration.id, 20 * 150, 1, tierDurMult, tierAmpPenalty);
			if(HbmPotion.radx != null) addScaledEffect(out, HbmPotion.radx.id, 20 * 300, 0, tierDurMult, tierAmpPenalty);
			return;
		}

		// 传奇 8：异星暮光甘露（异星精华液/异星发酵液/水/乙醇 + X晶体）
		if((isXenAny || isBasicLiquid)
				&& hasAnyItem(ingredients, com.makentmgreatagain.init.ModItems.crystal_xen, com.makentmgreatagain.init.ModItems.crystal_xen_unstable)) {
			applyLegend(out, "异星暮光甘露", 0x7A5CFF, 0xC77DFF, 20.0F, tierFloor, true, false, "异界极光", "星尘回甘");
			out.xpBonus = Math.max(out.xpBonus, 120);
			addScaledEffect(out, Potion.nightVision.id, 20 * 300, 0, tierDurMult, tierAmpPenalty);
			addScaledEffect(out, Potion.digSpeed.id, 20 * 240, 1, tierDurMult, tierAmpPenalty);
			addScaledEffect(out, Potion.jump.id, 20 * 240, 1, tierDurMult, tierAmpPenalty);
			return;
		}

		// 传奇 9：诺文斯克月光私酒（谷物酒心/乙醇/水 + 土豆 + 糖/方糖 + 木炭 + 高温精馏）
		if((isGrainSpirit || isBasicLiquid)
				&& hasAnyItem(ingredients, Items.potato, Items.baked_potato)
				&& hasSweet && hasOakOrCharcoal
				&& out.routeId == BrewData.ROUTE_DISTILL) {
			applyLegend(out, "诺文斯克月光私酒", 0xE6F4FA, 0xB8E2F2, 16.0F, tierFloor, false, true, "六次精馏", "藏身处私酿");
			out.abv = 79.0F;
			addScaledEffect(out, Potion.damageBoost.id, 20 * 180, 1, tierDurMult, tierAmpPenalty);
			addScaledEffect(out, Potion.resistance.id, 20 * 180, 0, tierDurMult, tierAmpPenalty);
			return;
		}

		// 传奇 10（经典可查）：古法百草陶瓮酒（毛地黄/草药膏 + 石桶/黑曜石窖藏 + 药理萃取）
		if((hasFoxglove || hasAnyItem(ingredients, ModItems.pill_herbal))
				&& hasStoneVessel
				&& out.routeId == BrewData.ROUTE_PHARMA) {
			applyLegend(out, "古法百草陶瓮酒", 0x5FB86A, 0xD4B56A, 17.0F, tierFloor, false, false, "石瓮百草", "强心回春");
			out.residualRad = 0.0F;
			out.cleanseRad = Math.max(out.cleanseRad, 60.0F);
			addScaledEffect(out, Potion.regeneration.id, 20 * 210, 1, tierDurMult, tierAmpPenalty);
			addScaledEffect(out, Potion.resistance.id, 20 * 240, 0, tierDurMult, tierAmpPenalty);
			return;
		}

		// 传奇 11（经典可查）：镉柳净辐青酿（富镉芥子柳 + 铅盾桶或抗辐宁）
		if(hasMustardWillow && (hasLeadVessel || hasAnyItem(ingredients, ModItems.radaway, ModItems.radx))) {
			applyLegend(out, "镉柳净辐青酿", 0x3AC29E, 0x80F2D4, 17.0F, tierFloor, false, false, "富镉柳韵", "铅盾清辐");
			out.residualRad = 0.0F;
			out.cleanseRad = Math.max(out.cleanseRad, 120.0F);
			if(HbmPotion.radx != null) addScaledEffect(out, HbmPotion.radx.id, 20 * 360, 0, tierDurMult, tierAmpPenalty);
			addScaledEffect(out, Potion.resistance.id, 20 * 240, 1, tierDurMult, tierAmpPenalty);
			return;
		}

		// 传奇 12（隐藏彩蛋）：翡翠飞叶苦艾酒（大麻 + 石桶/冰窖 + 药理萃取）
		if(hasWeed
				&& (hasStoneVessel || out.agingMode == BrewData.AGING_CRYO)
				&& out.routeId == BrewData.ROUTE_PHARMA) {
			applyLegend(out, "翡翠飞叶苦艾酒", 0x38D96C, 0xA8FF78, 20.0F, tierFloor, true, false, "绿精灵", "飘逸隐踪");
			out.abv = Math.max(out.abv, 68.0F);
			addScaledEffect(out, Potion.invisibility.id, 20 * 240, 0, tierDurMult, tierAmpPenalty);
			addScaledEffect(out, Potion.nightVision.id, 20 * 240, 0, tierDurMult, tierAmpPenalty);
			addScaledEffect(out, Potion.jump.id, 20 * 240, 1, tierDurMult, tierAmpPenalty);
			addScaledEffect(out, Potion.resistance.id, 20 * 240, 1, tierDurMult, tierAmpPenalty);
			return;
		}

		// 传奇 13（隐藏彩蛋）：废土烟枪重泥煤（烟草/烟叶/香烟 + 发光真菌 + 木桶陈酿 + 高温精馏）
		if(hasTobacco && hasGlowMush && hasOakOrCharcoal && out.routeId == BrewData.ROUTE_DISTILL) {
			applyLegend(out, "废土烟枪重泥煤", 0x8F5A24, 0x62FF7A, 19.0F, tierFloor, true, true, "焦烟核菌", "老兵烈魂");
			out.abv = Math.max(out.abv, 64.0F);
			addScaledEffect(out, Potion.damageBoost.id, 20 * 240, 1, tierDurMult, tierAmpPenalty);
			addScaledEffect(out, Potion.resistance.id, 20 * 240, 1, tierDurMult, tierAmpPenalty);
			addScaledEffect(out, Potion.nightVision.id, 20 * 240, 0, tierDurMult, tierAmpPenalty);
			return;
		}

		// 传奇 / 专属特调：「快速衰变」（超重核废混液 / 衰变μ子气 任一或多种 + Tx-388/镅-241/镭-226/枯竭铅靶丸/快子胶囊 任一或多种）
		if(isRapidDecayCombo(baseFluid, ingredients)) {
			out.autoName = "快速衰变";
			out.color = 0x39FF4A;
			out.sealColor = 0x26E645;
			out.cherenkovGlow = true;
			out.igniteBurp = false;
			out.abv = 38.8F;
			out.score = Math.max(tierFloor, Math.min(100.0F, Math.round((out.score + 18.0F) * 10.0F) / 10.0F));
			out.antiDizzy = true;
			out.instantHeal = 0.0F;
			out.restoreFood = 0;
			out.cureDebuffs = false;
			out.specialTrait = BrewData.TRAIT_NONE;
			out.residualRad = 200.0F;
			out.cleanseRad = 0.0F;
			out.hazRadiation = 0.0F;
			out.hazHot = 0.0F;
			out.sweet = 10;
			out.sour = 34;
			out.bitter = 42;
			out.spicy = 58;
			out.flavorTags.clear();
			out.flavorTags.add("★ 传说秘酿");
			out.flavorTags.add("荧光绿衰变");
			out.flavorTags.add("乌鸦封标");
			out.effects.clear();
			out.effects.add(new BrewEffect(Potion.moveSpeed.id, 20 * 60 * 30, 2)); // 速度 III · 30 分钟
			out.effects.add(new BrewEffect(Potion.digSpeed.id, 20 * 60 * 30, 5));  // 急迫 VI · 30 分钟
			return;
		}

		// 传奇 14（隐藏彩蛋）：切伦科夫临界鸡尾酒（任意基底 + 辐照过载变异 + 核子特调）
		if(out.agingMode == BrewData.AGING_OVERDOSE && out.routeId == BrewData.ROUTE_NUCLEAR) {
			applyLegend(out, "切伦科夫临界鸡尾酒", 0x1CC8FF, 0x5CF2FF, 16.0F, tierFloor, true, true, "临界蓝闪", "狂暴超频");
			addScaledEffect(out, Potion.damageBoost.id, 20 * 180, 2, tierDurMult, tierAmpPenalty);
			addScaledEffect(out, Potion.moveSpeed.id, 20 * 180, 1, tierDurMult, tierAmpPenalty);
			addScaledEffect(out, Potion.resistance.id, 20 * 180, 1, tierDurMult, tierAmpPenalty);
			return;
		}

		// ---- 3. 国内外经典名酒（与上述 14 款废土传奇及彼此均互不冲突，全部支持直酿/原醪/精馏三阶梯）----

		// 名酒 3：汾酒（谷物酒心/麦芽汁/水/乙醇 + 小麦 + 蒲公英 + 铜釜蒸馏 + 高温蒸馏）
		if((isMaltAny || isBasicLiquid)
				&& hasWheat && hasDandelion
				&& out.agingMode == BrewData.AGING_COPPER
				&& out.routeId == BrewData.ROUTE_DISTILL) {
			applyFamous(out, "汾酒", 0xEDF5F7, 0x78D4E6, 15.0F, tierFloor, 48.0F, "清香纯正", "一清到底");
			out.antiDizzy = true;
			addScaledEffect(out, Potion.moveSpeed.id, 20 * 210, 0, tierDurMult, tierAmpPenalty);
			addScaledEffect(out, Potion.nightVision.id, 20 * 240, 0, tierDurMult, tierAmpPenalty);
			return;
		}

		// 名酒 4：绍兴女儿红（谷物酒心/麦芽汁/水/乙醇 + 小麦 + 黏土球/红砖 + 石瓮窖藏 + 低温发酵）
		if((isMaltAny || isBasicLiquid)
				&& hasWheat && hasClayOrBrick && hasStoneVessel
				&& out.routeId == BrewData.ROUTE_CRAFT) {
			applyFamous(out, "绍兴女儿红", 0xB86A24, 0xD93B3B, 16.0F, tierFloor, 16.0F, "坛藏黄酒", "温润醇厚");
			out.restoreFood = Math.max(out.restoreFood, 5);
			out.cleanseRad = Math.max(out.cleanseRad, 25.0F);
			out.residualRad = 0.0F;
			addScaledEffect(out, Potion.regeneration.id, 20 * 180, 0, tierDurMult, tierAmpPenalty);
			return;
		}

		// 名酒 5：桂花陈酒（果香原液/果酒原醪/水/乙醇 + 蒲公英/向日葵 + 糖 + 低温发酵）
		if((isFruitAny || isBasicLiquid)
				&& (hasDandelion || hasSunflower) && hasSugarSweet
				&& out.routeId == BrewData.ROUTE_CRAFT) {
			applyFamous(out, "桂花陈酒", 0xE8B938, 0xFFE066, 15.0F, tierFloor, 18.0F, "金桂幽香", "清甜绵柔");
			addScaledEffect(out, Potion.moveSpeed.id, 20 * 180, 0, tierDurMult, tierAmpPenalty);
			addScaledEffect(out, Potion.jump.id, 20 * 180, 0, tierDurMult, tierAmpPenalty);
			addScaledEffect(out, Potion.regeneration.id, 20 * 120, 0, tierDurMult, tierAmpPenalty);
			return;
		}

		// 名酒 6：草原奶酒（谷物酒心/水/乙醇 + 牛奶桶 + 糖 + 高温蒸馏）
		if((isGrainSpirit || isBasicLiquid)
				&& hasMilk && hasSugarSweet
				&& out.routeId == BrewData.ROUTE_DISTILL) {
			applyFamous(out, "草原奶酒", 0xF4EFE2, 0x8FD4E8, 15.0F, tierFloor, 38.0F, "奶香凛冽", "草原豪情");
			out.cureDebuffs = true;
			addScaledEffect(out, Potion.resistance.id, 20 * 210, 0, tierDurMult, tierAmpPenalty);
			addScaledEffect(out, Potion.fireResistance.id, 20 * 180, 0, tierDurMult, tierAmpPenalty);
			return;
		}

		// 名酒 7：日本清酒（谷物酒心/麦芽汁/水/乙醇 + 小麦 + 雪球或冰窖冷萃 + 低温发酵）
		if((isMaltAny || isBasicLiquid)
				&& hasWheat && hasIce
				&& out.routeId == BrewData.ROUTE_CRAFT) {
			applyFamous(out, "日本清酒", 0xEFF3F5, 0xC8E4F0, 15.0F, tierFloor, 16.0F, "淡丽辛口", "冰泉米酿");
			out.antiDizzy = true;
			addScaledEffect(out, Potion.moveSpeed.id, 20 * 180, 0, tierDurMult, tierAmpPenalty);
			addScaledEffect(out, Potion.digSpeed.id, 20 * 180, 0, tierDurMult, tierAmpPenalty);
			return;
		}

		// 名酒 8：梅酒（果香原液/果酒原醪/水/乙醇 + 苹果 + 糖 + 低温发酵，不含橡木）
		if((isFruitAny || isBasicLiquid)
				&& hasAnyItem(ingredients, Items.apple) && hasSugarSweet && !hasOakOrCharcoal
				&& out.routeId == BrewData.ROUTE_CRAFT) {
			applyFamous(out, "梅酒", 0xD99A32, 0xF0C05A, 15.0F, tierFloor, 14.0F, "青梅酸甜", "果韵清雅");
			out.restoreFood = Math.max(out.restoreFood, 4);
			addScaledEffect(out, Potion.regeneration.id, 20 * 150, 0, tierDurMult, tierAmpPenalty);
			addScaledEffect(out, Potion.moveSpeed.id, 20 * 150, 0, tierDurMult, tierAmpPenalty);
			return;
		}

		// 名酒 9：真露烧酒（谷物酒心/水/乙醇 + 土豆 + 木炭 + 低温发酵）
		if((isGrainSpirit || isBasicLiquid)
				&& hasPotato && hasCharcoal
				&& out.routeId == BrewData.ROUTE_CRAFT) {
			applyFamous(out, "真露烧酒", 0xE8F6FA, 0x4CC98A, 14.0F, tierFloor, 20.0F, "竹炭净滤", "清爽易饮");
			out.antiDizzy = true;
			out.cleanseRad = Math.max(out.cleanseRad, 20.0F);
			addScaledEffect(out, Potion.moveSpeed.id, 20 * 180, 0, tierDurMult, tierAmpPenalty);
			return;
		}

		// 名酒 10：俄罗斯伏特加（谷物酒心/乙醇/水 + 土豆 + 雪球或冰窖冷萃 + 高温蒸馏）
		if((isGrainSpirit || isBasicLiquid)
				&& hasPotato && hasIce
				&& out.routeId == BrewData.ROUTE_DISTILL) {
			applyFamous(out, "俄罗斯伏特加", 0xE2F2FA, 0x8CD4F5, 16.0F, tierFloor, 40.0F, "极寒冽净", "战斗民族");
			out.cleanseRad = Math.max(out.cleanseRad, 30.0F);
			addScaledEffect(out, Potion.resistance.id, 20 * 180, 1, tierDurMult, tierAmpPenalty);
			addScaledEffect(out, Potion.damageBoost.id, 20 * 180, 0, tierDurMult, tierAmpPenalty);
			return;
		}

		// 名酒 11：干邑白兰地（果香原液/果酒原醪/水/乙醇 + 苹果/金苹果 + 橡木桶或铜釜 + 高温蒸馏）
		if((isFruitAny || isBasicLiquid)
				&& hasAnyItem(ingredients, Items.apple, Items.golden_apple)
				&& (out.agingMode == BrewData.AGING_NATURAL || out.agingMode == BrewData.AGING_COPPER || hasOakOrCharcoal)
				&& out.routeId == BrewData.ROUTE_DISTILL) {
			applyFamous(out, "干邑白兰地", 0xA8531E, 0xE6B84C, 17.0F, tierFloor, 42.0F, "生命之水", "橡木果香");
			out.residualRad = 0.0F;
			addScaledEffect(out, Potion.regeneration.id, 20 * 150, 1, tierDurMult, tierAmpPenalty);
			addScaledEffect(out, Potion.resistance.id, 20 * 240, 0, tierDurMult, tierAmpPenalty);
			return;
		}

		// 名酒 12：伦敦干金酒（谷物酒心/乙醇/水 + 云杉树苗 + 高温蒸馏）
		if((isGrainSpirit || isBasicLiquid)
				&& hasSpruce
				&& out.routeId == BrewData.ROUTE_DISTILL) {
			applyFamous(out, "伦敦干金酒", 0xE3F2EC, 0x78C8A8, 15.0F, tierFloor, 45.0F, "杜松清香", "干冽通透");
			out.antiDizzy = true;
			addScaledEffect(out, Potion.nightVision.id, 20 * 240, 0, tierDurMult, tierAmpPenalty);
			addScaledEffect(out, Potion.moveSpeed.id, 20 * 210, 0, tierDurMult, tierAmpPenalty);
			return;
		}

		// 名酒 13：野格利口酒（异星精华/谷物酒心/麦芽汁/乙醇/水 + 蕨或虞美人 + 糖 + 药理萃取）
		if((isXenEssence || isMaltAny || isBasicLiquid)
				&& (hasFern || hasPoppy) && hasSugarSweet
				&& out.routeId == BrewData.ROUTE_PHARMA) {
			applyFamous(out, "野格利口酒", 0x3E2314, 0xE87A24, 16.0F, tierFloor, 35.0F, "56味草本", "冰饮绝配");
			addScaledEffect(out, Potion.damageBoost.id, 20 * 180, 0, tierDurMult, tierAmpPenalty);
			addScaledEffect(out, Potion.resistance.id, 20 * 210, 0, tierDurMult, tierAmpPenalty);
			addScaledEffect(out, Potion.regeneration.id, 20 * 120, 0, tierDurMult, tierAmpPenalty);
			return;
		}

		// 名酒 14：百利甜酒（核子精馏液/谷物酒心/麦芽汁/乙醇/水 + 牛奶桶 + 可可豆/阿廖卡 + 低温发酵）
		if((isNukaDist || isMaltAny || isBasicLiquid)
				&& hasMilk && hasCocoa
				&& out.routeId == BrewData.ROUTE_CRAFT) {
			applyFamous(out, "百利甜酒", 0xC7A27A, 0xE8C89E, 15.0F, tierFloor, 17.0F, "丝绒奶香", "可可甜润");
			out.restoreFood = Math.max(out.restoreFood, 4);
			out.cureDebuffs = true;
			addScaledEffect(out, Potion.regeneration.id, 20 * 150, 0, tierDurMult, tierAmpPenalty);
			return;
		}

		// 名酒 15：慕尼黑黑啤（谷物酒心/麦芽汁/水/乙醇 + 小麦 + 可可豆/阿廖卡 + 低温发酵）
		if((isMaltAny || isBasicLiquid)
				&& hasWheat && hasCocoa
				&& out.routeId == BrewData.ROUTE_CRAFT) {
			applyFamous(out, "慕尼黑黑啤", 0x4A2A16, 0xD49B38, 15.0F, tierFloor, 6.0F, "焦香麦芽", "绵密黑泡");
			out.restoreFood = Math.max(out.restoreFood, 6);
			addScaledEffect(out, Potion.digSpeed.id, 20 * 210, 0, tierDurMult, tierAmpPenalty);
			addScaledEffect(out, Potion.resistance.id, 20 * 180, 0, tierDurMult, tierAmpPenalty);
			return;
		}

		// 名酒 16：龙舌兰酒（谷物酒心/水/乙醇 + 仙人掌 + 高温蒸馏）
		if((isGrainSpirit || isBasicLiquid)
				&& hasCactus
				&& out.routeId == BrewData.ROUTE_DISTILL) {
			applyFamous(out, "龙舌兰酒", 0xE3C45B, 0xF2B830, 15.0F, tierFloor, 40.0F, "荒漠烈焰", "盐柠绝配");
			addScaledEffect(out, Potion.moveSpeed.id, 20 * 150, 1, tierDurMult, tierAmpPenalty);
			addScaledEffect(out, Potion.damageBoost.id, 20 * 180, 0, tierDurMult, tierAmpPenalty);
			addScaledEffect(out, Potion.fireResistance.id, 20 * 180, 0, tierDurMult, tierAmpPenalty);
			return;
		}

		// 名酒 17：黑朗姆酒（核子精馏液/核子糖浆/水/乙醇 + 甘蔗 + 糖 + 高温蒸馏）
		if((isNukaAny || isBasicLiquid)
				&& hasReeds && hasSugarSweet
				&& out.routeId == BrewData.ROUTE_DISTILL) {
			applyFamous(out, "黑朗姆酒", 0x6E3514, 0xD9963B, 15.0F, tierFloor, 43.0F, "加勒比焦糖", "航海烈魂");
			addScaledEffect(out, Potion.waterBreathing.id, 20 * 300, 0, tierDurMult, tierAmpPenalty);
			addScaledEffect(out, Potion.damageBoost.id, 20 * 180, 0, tierDurMult, tierAmpPenalty);
			addScaledEffect(out, Potion.moveSpeed.id, 20 * 180, 0, tierDurMult, tierAmpPenalty);
			return;
		}

		// 名酒 18：波本威士忌（核子精馏液/乙醇/水 + 小麦 + 橡木/木炭 + 高温蒸馏）
		if((isNukaDist || isBasicLiquid)
				&& hasWheat && hasOakOrCharcoal && !hasClayOrBrick
				&& out.routeId == BrewData.ROUTE_DISTILL) {
			applyFamous(out, "波本威士忌", 0xBA661E, 0xE09C3B, 16.0F, tierFloor, 45.0F, "焦炭橡木", "美式醇烈");
			addScaledEffect(out, Potion.damageBoost.id, 20 * 150, 1, tierDurMult, tierAmpPenalty);
			addScaledEffect(out, Potion.fireResistance.id, 20 * 180, 0, tierDurMult, tierAmpPenalty);
			addScaledEffect(out, Potion.resistance.id, 20 * 180, 0, tierDurMult, tierAmpPenalty);
			return;
		}

		// 名酒 19：扎啤（雌二醇溶液/红色药丸 + 糖类物质 + 紫色染料 + 低温发酵）
		if(hasEstradiol && hasSugarSweet && hasPurpleDye
				&& out.routeId == BrewData.ROUTE_CRAFT) {
			applyFamous(out, "扎啤", 0x6E2C9E, 0xD4B65E, 16.0F, tierFloor, 5.5F, "紫韵扎啤", "绵密冰泡");
			out.restoreFood = Math.max(out.restoreFood, 5);
			out.antiDizzy = true;
			out.residualRad = 0.0F;
			Potion astolfization = getHbmPotionSafe("astolfization");
			if(astolfization != null) {
				for(int i = out.effects.size() - 1; i >= 0; i--) {
					if(out.effects.get(i).potionId == astolfization.id) {
						out.effects.remove(i);
					}
				}
			}
			addScaledEffect(out, Potion.moveSpeed.id, 20 * 180, 0, tierDurMult, tierAmpPenalty);
			addScaledEffect(out, Potion.jump.id, 20 * 180, 0, tierDurMult, tierAmpPenalty);
			addScaledEffect(out, Potion.regeneration.id, 20 * 120, 0, tierDurMult, tierAmpPenalty);
			Potion estradiol = getHbmPotionSafe("estradiol");
			if(estradiol != null) {
				addScaledEffect(out, estradiol.id, 20 * 300, 0, tierDurMult, tierAmpPenalty);
			}
			return;
		}

		// 名酒 20 / 彩蛋：「9号套餐」Big Smoke（热原油 + 糖 + 熟鸡肉/鸡块/炸鸡罐头至少 2 种，酒桶可全放 4 种）
		if(isBigSmokeCombo(baseFluid, ingredients)) {
			out.autoName = "9号套餐";
			out.color = 0x2C150A;
			out.sealColor = 0x1E8C2E;
			out.cherenkovGlow = false;
			out.igniteBurp = false;
			out.abv = 9.0F;
			out.score = Math.max(tierFloor, Math.min(100.0F, Math.round((out.score + 16.0F) * 10.0F) / 10.0F));
			out.antiDizzy = true;
			out.residualRad = 0.0F;
			out.hazHot = 0.0F;
			out.sweet = 78;
			out.sour = 8;
			out.bitter = 6;
			out.spicy = 12;
			out.flavorTags.clear();
			out.flavorTags.add("Big Smoke");
			out.flavorTags.add("两份九号");
			out.flavorTags.add("可乐炸鸡");
			out.effects.clear();
			out.effects.add(new BrewEffect(Potion.field_76443_y.id, 20 * 1800, 0));
			out.effects.add(new BrewEffect(Potion.moveSlowdown.id, 20 * 60, 0));
			out.effects.add(new BrewEffect(Potion.weakness.id, 20 * 60, 0));
			return;
		}

		// 名酒 21 / 彩蛋：「铀子厨特调」（洗矿废水/采矿废液 + 铀坯料 + 电离粒子 + 铁剑）
		if(isYuzusoftCombo(baseFluid, ingredients)) {
			out.autoName = "铀子厨特调";
			out.color = 0x8CE88C;
			out.sealColor = 0x5AD268;
			out.cherenkovGlow = false;
			out.igniteBurp = false;
			out.abv = 18.0F;
			out.score = Math.max(tierFloor, Math.min(100.0F, Math.round((out.score + 16.0F) * 10.0F) / 10.0F));
			out.residualRad = 0.721F;
			out.cleanseRad = 0.0F;
			out.flavorTags.clear();
			out.flavorTags.add("柚子厨");
			out.flavorTags.add("Ciallo～");
			out.flavorTags.add("0.721 rad");
			out.effects.clear();
			out.effects.add(new BrewEffect(Potion.moveSpeed.id, 20 * 180, 1));
			out.effects.add(new BrewEffect(Potion.weakness.id, 20 * 180, 0));
			out.effects.add(new BrewEffect(Potion.digSlowdown.id, 20 * 180, 0));
			return;
		}

		// 常规/工业特酿：「无水乙醇」（仅使用乙醇基底，允许添加固体物品，但混入其他流体时不可制作）
		if(!hasOtherFluids && isAnhydrousEthanolCombo(baseFluid, ingredients)) {
			out.autoName = "无水乙醇";
			out.abv = 99.5F;
			out.igniteBurp = true;
			out.color = 0xE6F7FF;
			out.score = Math.max(tierFloor, Math.min(100.0F, Math.round((out.score + 12.0F) * 10.0F) / 10.0F));
			out.sealColor = BrewData.computeSealColor(out.score, out.cherenkovGlow);
			if(out.flavorTags.size() >= 4) out.flavorTags.remove(out.flavorTags.size() - 1);
			if(!out.flavorTags.contains("99.5°纯醇")) out.flavorTags.add(0, "99.5°纯醇");
			if(out.flavorTags.size() < 4 && !out.flavorTags.contains("高纯脱水")) out.flavorTags.add("高纯脱水");
			return;
		}

		// ---- 2B. 12 款经典无酒精饮品 / 神水（全收录创造标签栏与 NEI） ----
		if(applyClassicNonAlcoholicDrinks(baseFluid, ingredients, out, tierDurMult, tierAmpPenalty, tierFloor)) {
			return;
		}

		// ---- 3. 8 组 HBM 奇葩物品特调彩蛋（酒桶 & 工业酿造机通用） ----
		applyWeirdItemEasterEggs(ingredients, out, tierDurMult, tierAmpPenalty, tierFloor);
	}

	/** 判断是否命中含毒/放射性原料的经典无酒精神水（Radithor 镭水 / 恒河圣水），豁免随机工业垃圾覆盖。 */
	public static boolean isGuaranteedNonAlcDrinkCombo(FluidType baseFluid, ItemStack[] ingredients) {
		if(ingredients == null || ingredients.length == 0) return false;
		if(baseFluid == Fluids.WATER && hasAnyItem(ingredients,
				ModItems.powder_ra226, ModItems.nugget_ra226, ModItems.ingot_ra226,
				ModItems.billet_ra226, ModItems.pellet_rtg_radium)) {
			return true;
		}
		if((baseFluid == Fluids.SLOP || baseFluid == Fluids.WATER)
				&& hasAnyItem(ingredients, Items.rotten_flesh)
				&& hasAnyItem(ingredients, Items.poisonous_potato, Items.spider_eye)) {
			return true;
		}
		return false;
	}

	/** 判断配料中是否含有原版或模组树叶（含 BlockLeavesBase）；when jungleOnly=true 仅匹配丛林树叶。 */
	private static boolean hasLeavesItem(ItemStack[] ingredients, boolean jungleOnly) {
		if(ingredients == null) return false;
		for(int i = 0; i < ingredients.length; i++) {
			ItemStack st = ingredients[i];
			if(st == null || st.getItem() == null) continue;
			if(st.getItem() instanceof net.minecraft.item.ItemBlock) {
				net.minecraft.block.Block b = net.minecraft.block.Block.getBlockFromItem(st.getItem());
				if(b instanceof net.minecraft.block.BlockLeavesBase) {
					if(!jungleOnly) return true;
					if(b == Blocks.leaves && (st.getItemDamage() & 3) == 3) return true;
				}
			}
		}
		return false;
	}

	/** 12 款经典无酒精饮品 / 历史神水 / 国民梗饮（工业酿造机与 5 种酒桶通用，0 配方冲突）。 */
	private static boolean applyClassicNonAlcoholicDrinks(FluidType baseFluid, ItemStack[] ingredients,
			BrewData out, float tierDurMult, int tierAmpPenalty, float tierFloor) {
		if(ingredients == null || ingredients.length == 0 || out == null) return false;

		boolean isWater = (baseFluid == Fluids.WATER);
		boolean hasSugar = hasAnyItem(ingredients, Items.sugar, ModTarkovFood.get("pack_sugar"), ModItems.cotton_candy);
		boolean hasMilk = hasAnyItem(ingredients, Items.milk_bucket, ModTarkovFood.get("can_condensed_milk"));
		boolean hasCocoa = hasItemMeta(ingredients, Items.dye, 3) || hasAnyItem(ingredients, ModTarkovFood.get("bar_alyonka"));
		boolean hasLeaves = hasLeavesItem(ingredients, false);
		boolean hasJungleLeaves = hasLeavesItem(ingredients, true);
		boolean hasApple = hasAnyItem(ingredients, Items.apple, Items.golden_apple);
		boolean hasIceOrSnow = hasAnyItem(ingredients, Items.snowball,
				Item.getItemFromBlock(Blocks.ice), Item.getItemFromBlock(Blocks.packed_ice))
				|| out.agingMode == BrewData.AGING_CRYO;
		boolean hasBread = hasAnyItem(ingredients, Items.bread, ModTarkovFood.get("bread_baguette"));
		Item flowerItem = ModBlocks.plant_flower != null ? Item.getItemFromBlock(ModBlocks.plant_flower) : null;
		Item tallItem = ModBlocks.plant_tall != null ? Item.getItemFromBlock(ModBlocks.plant_tall) : null;
		boolean hasNightshade = hasItemMeta(ingredients, flowerItem, EnumFlowerType.NIGHTSHADE.ordinal());
		boolean hasWeed = hasItemMeta(ingredients, flowerItem, EnumFlowerType.WEED.ordinal())
				|| hasItemMeta(ingredients, tallItem, EnumTallFlower.WEED.ordinal());
		boolean hasFoxglove = hasItemMeta(ingredients, flowerItem, EnumFlowerType.FOXGLOVE.ordinal());
		boolean hasGrassOrFern = hasAnyItem(ingredients, Item.getItemFromBlock(Blocks.tallgrass));

		// 1. Radithor 镭水（水 + 镭-226 粉/粒/锭/坯料/靶丸）
		if(isWater && hasAnyItem(ingredients, ModItems.powder_ra226, ModItems.nugget_ra226,
				ModItems.ingot_ra226, ModItems.billet_ra226, ModItems.pellet_rtg_radium)) {
			out.autoName = "Radithor 镭水";
			out.abv = 0.0F;
			out.color = 0x72FF9C;
			out.sealColor = 0x52FF6B;
			out.cherenkovGlow = true;
			out.antiDizzy = true;
			out.residualRad = 80.0F;
			out.cleanseRad = 0.0F;
			out.score = Math.max(76.0F, Math.min(92.0F, out.score + 10.0F));
			out.sweet = 18; out.sour = 10; out.bitter = 22; out.spicy = 28;
			setShortTags(out, "百年保健神水", "铅棺严选");
			out.effects.clear();
			addScaledEffect(out, Potion.moveSpeed.id, 20 * 180, 1, tierDurMult, tierAmpPenalty);
			addScaledEffect(out, Potion.digSpeed.id, 20 * 180, 1, tierDurMult, tierAmpPenalty);
			addScaledEffect(out, Potion.damageBoost.id, 20 * 150, 0, tierDurMult, tierAmpPenalty);
			out.effects.add(new BrewEffect(Potion.weakness.id, 20 * 45, 0));
			out.effects.add(new BrewEffect(Potion.confusion.id, 20 * 18, 0));
			return true;
		}

		// 2. 恒河圣水（洗矿废水或水 + 腐肉 + 毒马铃薯/蜘蛛眼）
		if((baseFluid == Fluids.SLOP || isWater)
				&& hasAnyItem(ingredients, Items.rotten_flesh)
				&& hasAnyItem(ingredients, Items.poisonous_potato, Items.spider_eye)) {
			out.autoName = "恒河圣水";
			out.abv = 0.0F;
			out.color = 0x8F763B;
			out.sealColor = 0xC8A24A;
			out.xpBonus = Math.max(out.xpBonus, 120);
			out.score = Math.max(66.0F, Math.min(88.0F, out.score + 8.0F));
			out.sweet = 4; out.sour = 74; out.bitter = 82; out.spicy = 24;
			setShortTags(out, "免疫副本", "灵魂净化");
			out.effects.clear();
			out.effects.add(new BrewEffect(Potion.poison.id, 20 * 14, 0));
			out.effects.add(new BrewEffect(Potion.hunger.id, 20 * 30, 1));
			out.effects.add(new BrewEffect(Potion.confusion.id, 20 * 18, 0));
			addScaledEffect(out, Potion.regeneration.id, 20 * 45, 0, tierDurMult, tierAmpPenalty);
			addScaledEffect(out, Potion.resistance.id, 20 * 120, 0, tierDurMult, tierAmpPenalty);
			return true;
		}

		// 3. 1886 古法药房可乐（水 + 糖 + 可可豆 + 大麻/毛地黄/百草膏/地狱疣）
		if(isWater && hasSugar && hasCocoa
				&& (hasWeed || hasFoxglove || hasAnyItem(ingredients, ModItems.pill_herbal, Items.nether_wart))) {
			out.autoName = "1886古法药房可乐";
			out.abv = 0.0F;
			out.color = 0x3D1E10;
			out.sealColor = 0xD93B3B;
			out.antiDizzy = true;
			out.cellarFlags |= BrewData.CELLAR_BIT_SPARKLING;
			out.score = Math.max(Math.min(82.0F, tierFloor), Math.min(94.0F, out.score + 12.0F));
			out.sweet = 82; out.sour = 18; out.bitter = 24; out.spicy = 16;
			setShortTags(out, "1886原版配方", "药房提神剂");
			out.effects.clear();
			addScaledEffect(out, Potion.moveSpeed.id, 20 * 210, 1, tierDurMult, tierAmpPenalty);
			addScaledEffect(out, Potion.digSpeed.id, 20 * 180, 0, tierDurMult, tierAmpPenalty);
			out.effects.add(new BrewEffect(Potion.confusion.id, 20 * 8, 0));
			return true;
		}

		// 4. 昏睡红茶（水 + 树叶 + 糖 + 颠茄/安神药/镇静药/蜘蛛眼）——必须先于冰红茶/东方树叶判定
		if(isWater && hasLeaves && hasSugar
				&& (hasNightshade || hasAnyItem(ingredients, ModItems.fmn, ModItems.xanax, Items.spider_eye))) {
			out.autoName = "昏睡红茶";
			out.abv = 0.0F;
			out.color = 0x9C3E18;
			out.sealColor = 0x6E2610;
			out.score = Math.max(72.0F, Math.min(90.0F, out.score + 8.0F));
			out.sweet = 76; out.sour = 8; out.bitter = 14; out.spicy = 4;
			setShortTags(out, "红茶可以吗", "喝完就睡");
			out.effects.clear();
			out.effects.add(new BrewEffect(Potion.moveSlowdown.id, 20 * 35, 2));
			out.effects.add(new BrewEffect(Potion.blindness.id, 20 * 20, 0));
			out.effects.add(new BrewEffect(Potion.confusion.id, 20 * 25, 0));
			addScaledEffect(out, Potion.resistance.id, 20 * 90, 0, tierDurMult, tierAmpPenalty);
			return true;
		}

		// 5. 冰红茶（水 + 树叶 + 糖 + 苹果，或 水 + 树叶 + 糖 + 雪球/冰块/冰酒桶）
		if(isWater && hasLeaves && hasSugar && (hasApple || hasIceOrSnow)) {
			out.autoName = "冰红茶";
			out.abv = 0.0F;
			out.color = 0xB84A18;
			out.sealColor = 0xF5B82E;
			out.extinguishFire = true;
			out.antiDizzy = true;
			out.restoreFood = Math.max(out.restoreFood, 4);
			out.score = Math.max(Math.min(82.0F, tierFloor), Math.min(94.0F, out.score + 12.0F));
			out.sweet = 74; out.sour = 28; out.bitter = 14; out.spicy = 2;
			setShortTags(out, "冰力十足", "再来一瓶");
			out.effects.clear();
			addScaledEffect(out, Potion.moveSpeed.id, 20 * 240, 0, tierDurMult, tierAmpPenalty);
			addScaledEffect(out, Potion.digSpeed.id, 20 * 240, 0, tierDurMult, tierAmpPenalty);
			return true;
		}

		// 6. 东方树叶（水 + 树叶，且不加糖/苹果/牛奶）
		if(isWater && hasLeaves && !hasSugar && !hasApple && !hasMilk) {
			out.autoName = "东方树叶";
			out.abv = 0.0F;
			out.color = 0xB8D47A;
			out.sealColor = 0x62A84C;
			out.antiDizzy = true;
			out.cureDebuffs = true;
			out.score = Math.max(Math.min(82.0F, tierFloor), Math.min(95.0F, out.score + 13.0F));
			out.sweet = 0; out.sour = 8; out.bitter = 68; out.spicy = 0;
			setShortTags(out, "0糖真茶", "曾经爱答不理");
			out.effects.clear();
			addScaledEffect(out, Potion.resistance.id, 20 * 210, 0, tierDurMult, tierAmpPenalty);
			addScaledEffect(out, Potion.regeneration.id, 20 * 60, 0, tierDurMult, tierAmpPenalty);
			return true;
		}

		// 7. 崂山白花蛇草水（水或二氧化碳 + 杂草/蕨草，不加糖，避免与野格利口酒冲突）
		if((isWater || baseFluid == Fluids.CARBONDIOXIDE) && hasGrassOrFern && !hasSugar) {
			out.autoName = "崂山白花蛇草水";
			out.abv = 0.0F;
			out.color = 0xD2F0E8;
			out.sealColor = 0x45B8A8;
			out.antiDizzy = true;
			out.cureDebuffs = true;
			out.cleanseRad = Math.max(out.cleanseRad, 65.0F);
			out.cellarFlags |= BrewData.CELLAR_BIT_SPARKLING;
			out.score = Math.max(70.0F, Math.min(92.0F, out.score + 10.0F));
			out.sweet = 2; out.sour = 32; out.bitter = 78; out.spicy = 10;
			setShortTags(out, "旧凉席风味", "解酒神水");
			out.effects.clear();
			out.effects.add(new BrewEffect(Potion.confusion.id, 20 * 10, 0));
			addScaledEffect(out, Potion.resistance.id, 20 * 180, 0, tierDurMult, tierAmpPenalty);
			return true;
		}

		// 8. 老北京豆汁儿（播种浆料或水 + 小麦种子）
		if((baseFluid == Fluids.SEEDSLURRY || isWater) && hasAnyItem(ingredients, Items.wheat_seeds)) {
			out.autoName = "老北京豆汁儿";
			out.abv = 0.0F;
			out.color = 0x8F9A78;
			out.sealColor = 0x6E7858;
			out.restoreFood = Math.max(out.restoreFood, 12);
			out.score = Math.max(68.0F, Math.min(90.0F, out.score + 9.0F));
			out.sweet = 4; out.sour = 100; out.bitter = 42; out.spicy = 6;
			setShortTags(out, "地道酸爽", "配焦圈绝佳");
			out.effects.clear();
			out.effects.add(new BrewEffect(Potion.confusion.id, 20 * 12, 0));
			addScaledEffect(out, Potion.resistance.id, 20 * 180, 0, tierDurMult, tierAmpPenalty);
			addScaledEffect(out, Potion.field_76434_w.id, 20 * 180, 0, tierDurMult, tierAmpPenalty);
			return true;
		}

		// 9. 秋林格瓦斯（水 + 面包 + 糖，非蒸馏路线，避免与高地单麦威士忌冲突）
		if(isWater && hasBread && hasSugar && out.routeId != BrewData.ROUTE_DISTILL) {
			out.autoName = "秋林格瓦斯";
			out.abv = 0.5F;
			out.color = 0xB86E22;
			out.sealColor = 0xE6B84C;
			out.antiDizzy = true;
			out.restoreFood = Math.max(out.restoreFood, 10);
			out.cellarFlags |= BrewData.CELLAR_BIT_SPARKLING;
			out.score = Math.max(Math.min(82.0F, tierFloor), Math.min(94.0F, out.score + 12.0F));
			out.sweet = 62; out.sour = 34; out.bitter = 16; out.spicy = 4;
			setShortTags(out, "液体大列巴", "面包发酵汽水");
			out.effects.clear();
			addScaledEffect(out, Potion.regeneration.id, 20 * 60, 0, tierDurMult, tierAmpPenalty);
			addScaledEffect(out, Potion.moveSpeed.id, 20 * 150, 0, tierDurMult, tierAmpPenalty);
			return true;
		}

		// 10. 红色尖叫（水 + 红石 + 糖）
		if(isWater && hasAnyItem(ingredients, Items.redstone) && hasSugar) {
			out.autoName = "红色尖叫";
			out.abv = 0.0F;
			out.color = 0xD92B2B;
			out.sealColor = 0xFF4545;
			out.antiDizzy = true;
			out.score = Math.max(72.0F, Math.min(91.0F, out.score + 10.0F));
			out.sweet = 34; out.sour = 42; out.bitter = 54; out.spicy = 38;
			setShortTags(out, "稀释风油精", "直冲天灵盖");
			out.effects.clear();
			out.effects.add(new BrewEffect(Potion.confusion.id, 20 * 6, 0));
			addScaledEffect(out, Potion.moveSpeed.id, 20 * 210, 1, tierDurMult, tierAmpPenalty);
			addScaledEffect(out, Potion.digSpeed.id, 20 * 210, 1, tierDurMult, tierAmpPenalty);
			return true;
		}

		// 11. 椰树牌椰汁（水 + 牛奶/炼乳 + 糖 + 西瓜片/丛林树叶，非蒸馏）——先于旺仔牛奶判定
		if(isWater && hasMilk && hasSugar && out.routeId != BrewData.ROUTE_DISTILL
				&& (hasAnyItem(ingredients, Items.melon) || hasJungleLeaves)) {
			out.autoName = "椰树牌椰汁";
			out.abv = 0.0F;
			out.color = 0xFAFAFA;
			out.sealColor = 0xFFCC00;
			out.antiDizzy = true;
			out.restoreFood = Math.max(out.restoreFood, 10);
			out.score = Math.max(Math.min(82.0F, tierFloor), Math.min(94.0F, out.score + 12.0F));
			out.sweet = 80; out.sour = 2; out.bitter = 0; out.spicy = 0;
			setShortTags(out, "从小喝到大", "白白嫩嫩");
			out.effects.clear();
			addScaledEffect(out, Potion.field_76434_w.id, 20 * 210, 0, tierDurMult, tierAmpPenalty);
			addScaledEffect(out, Potion.resistance.id, 20 * 180, 0, tierDurMult, tierAmpPenalty);
			return true;
		}

		// 12. 旺仔牛奶（水 + 牛奶/炼乳 + 糖，低温精酿且不含可可/蒸馏，避免与百利甜酒/草原奶酒冲突）
		if(isWater && hasMilk && hasSugar && !hasCocoa && out.routeId == BrewData.ROUTE_CRAFT) {
			out.autoName = "旺仔牛奶";
			out.abv = 0.0F;
			out.color = 0xFFFDF5;
			out.sealColor = 0xE62E2E;
			out.antiDizzy = true;
			out.restoreFood = Math.max(out.restoreFood, 10);
			out.score = Math.max(Math.min(82.0F, tierFloor), Math.min(94.0F, out.score + 12.0F));
			out.sweet = 92; out.sour = 2; out.bitter = 0; out.spicy = 0;
			setShortTags(out, "再看就把你喝掉", "复原乳浓甜");
			out.effects.clear();
			addScaledEffect(out, Potion.regeneration.id, 20 * 80, 0, tierDurMult, tierAmpPenalty);
			addScaledEffect(out, Potion.resistance.id, 20 * 180, 0, tierDurMult, tierAmpPenalty);
			return true;
		}

		return false;
	}

	/**
	 * 《巫师 3》12 种经典猎魔人魔药配方匹配（全部与既有名酒/饮品零冲突）：
	 * 燕子 / 猫 / 雷霆 / 白蜂蜜 / 金莺 / 暴风雪 / 白拉法达煎药 / 黑血 / 马里波森林 / 满月 / 黄褐色猫头鹰 / 虎鲸。
	 */
	private static boolean applyWitcherPotions(FluidType baseFluid, boolean isBasicLiquid,
			ItemStack[] ingredients, BrewData out,
			float tierDurMult, int tierAmpPenalty, float tierFloor,
			boolean hasSugarSweet, boolean hasMilk, boolean hasCocoa, boolean hasIce,
			boolean hasCoffee, boolean hasOakOrCharcoal, boolean hasFoxglove) {
		if(!isBasicLiquid) return false;
		if(out.routeId != BrewData.ROUTE_PHARMA && out.routeId != BrewData.ROUTE_CRAFT) return false;

		boolean hasFeather = hasAnyItem(ingredients, Items.feather);
		boolean hasRawFish = hasItemMeta(ingredients, Items.fish, 0);
		boolean hasGlowstone = hasAnyItem(ingredients, Items.glowstone_dust);
		boolean hasRedstone = hasAnyItem(ingredients, Items.redstone);
		boolean hasBlaze = hasAnyItem(ingredients, Items.blaze_powder);
		boolean hasBone = hasAnyItem(ingredients, Items.bone);
		boolean hasLapis = hasItemMeta(ingredients, Items.dye, 4);
		boolean hasSaplingOrLeaf = hasAnyItem(ingredients,
				Item.getItemFromBlock(Blocks.sapling),
				Item.getItemFromBlock(Blocks.leaves),
				Item.getItemFromBlock(Blocks.leaves2));

		// 1. 白蜂蜜（严格限定药理萃取路线，避免与低温精酿的旺仔牛奶冲突）
		if(baseFluid == Fluids.WATER && out.routeId == BrewData.ROUTE_PHARMA
				&& hasSugarSweet && (hasMilk || hasAnyItem(ingredients, ModItems.pill_herbal))) {
			out.autoName = "白蜂蜜";
			out.abv = 0.0F;
			out.color = 0xF5F0DC;
			out.sealColor = 0xFFFFFF;
			out.antiDizzy = true;
			out.cureDebuffs = true;
			out.cleanseRad = Math.max(out.cleanseRad, 45.0F);
			out.score = Math.max(Math.min(86.0F, tierFloor), Math.min(95.0F, out.score + 14.0F));
			out.sweet = 64; out.sour = 6; out.bitter = 4; out.spicy = 0;
			setShortTags(out, "猎魔人魔药", "全清洗毒");
			out.effects.clear();
			return true;
		}

		// 2. 燕子（水/乙醇 + 羽毛 + 毛地黄/红蘑菇）
		if(hasFeather && (hasFoxglove || hasAnyItem(ingredients, Item.getItemFromBlock(Blocks.red_mushroom)))) {
			applyLegend(out, "燕子", 0xC91C22, 0xF54C52, 16.0F, tierFloor, true, false, "猎魔人魔药", "迅捷愈合");
			out.abv = 32.0F;
			out.effects.clear();
			addScaledEffect(out, Potion.regeneration.id, 20 * 180, 1, tierDurMult, tierAmpPenalty);
			out.effects.add(new BrewEffect(Potion.confusion.id, 20 * 6, 0));
			return true;
		}

		// 3. 猫（水/乙醇 + 生鱼 + 萤石粉）
		if(hasRawFish && hasGlowstone) {
			applyLegend(out, "猫", 0x262930, 0xE6C84C, 15.0F, tierFloor, true, false, "猎魔人魔药", "暗夜猫瞳");
			out.abv = 28.0F;
			out.effects.clear();
			addScaledEffect(out, Potion.nightVision.id, 20 * 360, 0, tierDurMult, tierAmpPenalty);
			addScaledEffect(out, Potion.moveSpeed.id, 20 * 240, 0, tierDurMult, tierAmpPenalty);
			return true;
		}

		// 4. 虎鲸（水/乙醇 + 生鱼 + 青金石）
		if(hasRawFish && hasLapis) {
			applyLegend(out, "虎鲸", 0x1A689E, 0x5CE0F5, 15.0F, tierFloor, true, false, "猎魔人魔药", "深海潜行");
			out.abv = 28.0F;
			out.effects.clear();
			addScaledEffect(out, Potion.waterBreathing.id, 20 * 360, 0, tierDurMult, tierAmpPenalty);
			addScaledEffect(out, Potion.nightVision.id, 20 * 360, 0, tierDurMult, tierAmpPenalty);
			return true;
		}

		// 5. 雷霆（水/乙醇 + 红石 + 烈焰粉）
		if(hasRedstone && hasBlaze) {
			applyLegend(out, "雷霆", 0x2462CC, 0x66C7FF, 16.0F, tierFloor, true, false, "猎魔人魔药", "雷霆破甲");
			out.abv = 38.0F;
			out.effects.clear();
			addScaledEffect(out, Potion.damageBoost.id, 20 * 210, 1, tierDurMult, tierAmpPenalty);
			addScaledEffect(out, Potion.digSpeed.id, 20 * 210, 0, tierDurMult, tierAmpPenalty);
			return true;
		}

		// 6. 金莺（水/乙醇 + 蜘蛛眼/毒马铃薯 + 金粒/金锭）
		if(hasAnyItem(ingredients, Items.spider_eye, Items.poisonous_potato)
				&& hasAnyItem(ingredients, Items.gold_nugget, Items.gold_ingot)) {
			applyLegend(out, "金莺", 0xE0A824, 0xFFE066, 15.0F, tierFloor, true, false, "猎魔人魔药", "百毒不侵");
			out.abv = 30.0F;
			out.cureDebuffs = true;
			out.cleanseRad = Math.max(out.cleanseRad, 35.0F);
			out.effects.clear();
			addScaledEffect(out, Potion.resistance.id, 20 * 240, 0, tierDurMult, tierAmpPenalty);
			return true;
		}

		// 7. 暴风雪（水/乙醇 + 雪球/冰 + 红石，不含糖以免与红色尖叫冲突）
		if(hasIce && hasRedstone && !hasSugarSweet) {
			applyLegend(out, "暴风雪", 0x62C8F5, 0xC4F0FF, 16.0F, tierFloor, true, false, "猎魔人魔药", "子弹时间");
			out.abv = 34.0F;
			out.extinguishFire = true;
			out.effects.clear();
			addScaledEffect(out, Potion.moveSpeed.id, 20 * 210, 2, tierDurMult, tierAmpPenalty);
			addScaledEffect(out, Potion.digSpeed.id, 20 * 210, 1, tierDurMult, tierAmpPenalty);
			addScaledEffect(out, Potion.jump.id, 20 * 210, 0, tierDurMult, tierAmpPenalty);
			return true;
		}

		// 8. 白拉法达煎药（药理萃取：水/乙醇 + 金苹果 + 糖，不含奶与橡木）
		if(out.routeId == BrewData.ROUTE_PHARMA
				&& hasAnyItem(ingredients, Items.golden_apple) && hasSugarSweet && !hasMilk && !hasOakOrCharcoal) {
			applyLegend(out, "白拉法达煎药", 0xE6D8C5, 0xFF6E59, 17.0F, tierFloor, true, false, "猎魔人魔药", "急救续命");
			out.abv = 36.0F;
			out.instantHeal = Math.max(out.instantHeal, 14.0F);
			out.effects.clear();
			addScaledEffect(out, Potion.field_76444_x.id, 20 * 210, 2, tierDurMult, tierAmpPenalty);
			return true;
		}

		// 9. 黑血（水/乙醇 + 腐肉 + 地狱疣）
		if(hasAnyItem(ingredients, Items.rotten_flesh) && hasAnyItem(ingredients, Items.nether_wart)) {
			applyLegend(out, "黑血", 0x1E1420, 0x8F182C, 16.0F, tierFloor, true, false, "猎魔人魔药", "毒血反噬");
			out.abv = 40.0F;
			out.effects.clear();
			addScaledEffect(out, Potion.resistance.id, 20 * 240, 1, tierDurMult, tierAmpPenalty);
			addScaledEffect(out, Potion.damageBoost.id, 20 * 240, 0, tierDurMult, tierAmpPenalty);
			addScaledEffect(out, Potion.field_76434_w.id, 20 * 240, 0, tierDurMult, tierAmpPenalty);
			return true;
		}

		// 10. 马里波森林（水/乙醇 + 树苗/树叶 + 烈焰粉）
		if(hasSaplingOrLeaf && hasBlaze) {
			applyLegend(out, "马里波森林", 0x248A3D, 0x62E67C, 16.0F, tierFloor, true, false, "猎魔人魔药", "肾上腺激增");
			out.abv = 34.0F;
			out.effects.clear();
			addScaledEffect(out, Potion.damageBoost.id, 20 * 240, 0, tierDurMult, tierAmpPenalty);
			addScaledEffect(out, Potion.digSpeed.id, 20 * 240, 1, tierDurMult, tierAmpPenalty);
			addScaledEffect(out, Potion.regeneration.id, 20 * 180, 0, tierDurMult, tierAmpPenalty);
			return true;
		}

		// 11. 满月（水/乙醇 + 萤石粉 + 骨头）
		if(hasGlowstone && hasBone) {
			applyLegend(out, "满月", 0x3A2E66, 0xD8D4FF, 16.0F, tierFloor, true, false, "猎魔人魔药", "血量倍增");
			out.abv = 32.0F;
			out.effects.clear();
			addScaledEffect(out, Potion.field_76434_w.id, 20 * 300, 2, tierDurMult, tierAmpPenalty);
			addScaledEffect(out, Potion.resistance.id, 20 * 240, 0, tierDurMult, tierAmpPenalty);
			return true;
		}

		// 12. 黄褐色猫头鹰（水/乙醇 + 羽毛 + 咖啡/可可豆）
		if(hasFeather && (hasCoffee || hasCocoa)) {
			applyLegend(out, "黄褐色猫头鹰", 0xA86B24, 0xF0B24C, 15.0F, tierFloor, true, false, "猎魔人魔药", "活力涌泉");
			out.abv = 30.0F;
			out.restoreFood = Math.max(out.restoreFood, 8);
			out.effects.clear();
			addScaledEffect(out, Potion.digSpeed.id, 20 * 270, 1, tierDurMult, tierAmpPenalty);
			addScaledEffect(out, Potion.moveSpeed.id, 20 * 270, 0, tierDurMult, tierAmpPenalty);
			return true;
		}

		return false;
	}

	/**
	 * 桶酿专属混液饮品「可口可乐」：任意酒桶内 水 + 二氧化碳 各占 40%~60%（无其他流体/牛奶），
	 * 投入 糖 + 可可豆（且不含大麻/毛地黄/百草膏/地狱疣，以免与 1886 古法药房可乐冲突）。
	 */
	public static boolean tryApplyCocaColaVat(ItemStack[] ingredients, boolean isIceVat, BrewData out) {
		if(ingredients == null || ingredients.length == 0 || out == null) return false;
		boolean hasSugar = hasAnyItem(ingredients, Items.sugar, ModTarkovFood.get("pack_sugar"), ModItems.cotton_candy);
		boolean hasCocoa = hasItemMeta(ingredients, Items.dye, 3) || hasAnyItem(ingredients, ModTarkovFood.get("bar_alyonka"));
		if(!hasSugar || !hasCocoa) return false;

		Item flowerItem = ModBlocks.plant_flower != null ? Item.getItemFromBlock(ModBlocks.plant_flower) : null;
		Item tallItem = ModBlocks.plant_tall != null ? Item.getItemFromBlock(ModBlocks.plant_tall) : null;
		boolean hasApothecaryHerb = hasItemMeta(ingredients, flowerItem, EnumFlowerType.WEED.ordinal())
				|| hasItemMeta(ingredients, tallItem, EnumTallFlower.WEED.ordinal())
				|| hasItemMeta(ingredients, flowerItem, EnumFlowerType.FOXGLOVE.ordinal())
				|| hasAnyItem(ingredients, ModItems.pill_herbal, Items.nether_wart);
		if(hasApothecaryHerb) return false;

		out.autoName = "可口可乐";
		out.abv = 0.0F;
		out.color = 0x2E150A;
		out.sealColor = 0xE61C1C;
		out.antiDizzy = true;
		out.restoreFood = Math.max(out.restoreFood, 4);
		out.cellarFlags |= BrewData.CELLAR_BIT_SPARKLING;
		if(isIceVat || out.agingMode == BrewData.AGING_CRYO) {
			out.extinguishFire = true;
		}
		out.score = Math.max(86.0F, Math.min(94.0F, out.score + 12.0F));
		out.sweet = 86;
		out.sour = 20;
		out.bitter = 14;
		out.spicy = 12;
		setShortTags(out, "肥宅快乐水", "经典原味");
		out.effects.clear();
		out.effects.add(new BrewEffect(Potion.moveSpeed.id, 20 * 210, 0));
		out.effects.add(new BrewEffect(Potion.digSpeed.id, 20 * 210, 0));
		return true;
	}

	/** 8 组 HBM 奇葩物品彩蛋（16色蜡笔 / 布林博士珍藏 / 程序猿早餐 / 金属薄饼 / 军粮 / 600年小蛋糕 / 肥宅快乐水 / 能量饮料）。 */
	private static void applyWeirdItemEasterEggs(ItemStack[] ingredients, BrewData out,
			float tierDurMult, int tierAmpPenalty, float tierFloor) {
		if(ingredients == null || ingredients.length == 0 || out == null) return;

		// 1. 任意颜色蜡笔 → 陆战队豪华套餐酒（按蜡笔颜色染色）
		ItemStack crayonStack = findFirstItem(ingredients, ModItems.crayon);
		if(crayonStack != null) {
			int col = resolveCrayonColor(crayonStack.getItemDamage());
			out.autoName = "陆战队豪华套餐酒";
			out.color = col;
			out.sealColor = col;
			out.abv = Math.max(18.0F, Math.min(48.0F, out.abv + 12.0F));
			out.score = Math.max(Math.min(78.0F, tierFloor), Math.min(92.0F, out.score + 10.0F));
			out.restoreFood = Math.max(out.restoreFood, 8);
			out.sweet = Math.max(out.sweet, 45);
			out.bitter = Math.max(out.bitter, 30);
			setShortTags(out, "蜡质醇厚", "马润特供");
			addScaledEffect(out, Potion.damageBoost.id, 20 * 150, 1, tierDurMult, tierAmpPenalty);
			addScaledEffect(out, Potion.resistance.id, 20 * 150, 0, tierDurMult, tierAmpPenalty);
			out.effects.add(new BrewEffect(Potion.confusion.id, 20 * 12, 0));
			return;
		}

		// 2. 布林博士的私人珍藏 → 十七号城市忘忧水
		if(hasAnyItem(ingredients, ModItems.can_breen)) {
			out.autoName = "十七号城市忘忧水";
			out.color = 0x7EC8E3;
			out.sealColor = 0x5BA8C9;
			out.abv = Math.min(12.0F, Math.max(2.0F, out.abv * 0.4F));
			out.score = Math.max(Math.min(76.0F, tierFloor), Math.min(91.0F, out.score + 10.0F));
			out.antiDizzy = true;
			setShortTags(out, "别喝这水", "联合军配给");
			addScaledEffect(out, Potion.nightVision.id, 20 * 240, 0, tierDurMult, tierAmpPenalty);
			addScaledEffect(out, Potion.resistance.id, 20 * 180, 0, tierDurMult, tierAmpPenalty);
			out.effects.add(new BrewEffect(Potion.confusion.id, 20 * 15, 0));
			return;
		}

		// 3. 程序猿专属早餐 → 死循环提神特调
		if(hasAnyItem(ingredients, ModItems.loop_stew)) {
			out.autoName = "死循环提神特调";
			out.color = 0xE6A832;
			out.sealColor = 0xFFD24D;
			out.abv = Math.max(8.0F, Math.min(35.0F, out.abv));
			out.score = Math.max(Math.min(82.0F, tierFloor), Math.min(94.0F, out.score + 12.0F));
			out.antiDizzy = true;
			out.restoreFood = Math.max(out.restoreFood, 10);
			setShortTags(out, "while(true)", "永不困倦");
			addScaledEffect(out, Potion.digSpeed.id, 20 * 300, 1, tierDurMult, tierAmpPenalty);
			addScaledEffect(out, Potion.moveSpeed.id, 20 * 240, 1, tierDurMult, tierAmpPenalty);
			addScaledEffect(out, Potion.nightVision.id, 20 * 300, 0, tierDurMult, tierAmpPenalty);
			return;
		}

		// 4. 用废金属、螺栓和宝石粉做成的薄饼 → 铁胃压路机特酿
		if(hasAnyItem(ingredients, ModItems.pancake)) {
			out.autoName = "铁胃压路机特酿";
			out.color = 0x8F8A7E;
			out.sealColor = 0xC8A86B;
			out.abv = Math.max(25.0F, out.abv);
			out.score = Math.max(Math.min(80.0F, tierFloor), Math.min(93.0F, out.score + 11.0F));
			out.antiDizzy = true;
			out.restoreFood = Math.max(out.restoreFood, 16);
			out.specialTrait = BrewData.TRAIT_IRON_STOMACH;
			setShortTags(out, "嘎嘣脆铁屑", "钢铁胃袋");
			addScaledEffect(out, Potion.resistance.id, 20 * 210, 1, tierDurMult, tierAmpPenalty);
			out.effects.add(new BrewEffect(Potion.moveSlowdown.id, 20 * 40, 0));
			return;
		}

		// 5. 完全不脏牌军粮 → 战地罐头糊糊酒
		if(hasAnyItem(ingredients, ModItems.definitelyfood)) {
			out.autoName = "战地罐头糊糊酒";
			out.color = 0x8C7B4B;
			out.sealColor = 0x6E6440;
			out.abv = Math.max(14.0F, Math.min(45.0F, out.abv));
			out.score = Math.max(58.0F, Math.min(86.0F, out.score + 6.0F));
			out.restoreFood = Math.max(out.restoreFood, 14);
			setShortTags(out, "完全不脏", "管饱顶饿");
			addScaledEffect(out, Potion.resistance.id, 20 * 180, 0, tierDurMult, tierAmpPenalty);
			out.effects.add(new BrewEffect(Potion.confusion.id, 20 * 10, 0));
			return;
		}

		// 6. 小蛋糕（600年前就过期了！）→ 六百年防腐剂琼浆
		if(hasAnyItem(ingredients, ModItems.twinkie)) {
			out.autoName = "六百年防腐剂琼浆";
			out.color = 0xFFE48F;
			out.sealColor = 0xF5C542;
			out.abv = Math.max(6.0F, Math.min(28.0F, out.abv));
			out.score = Math.max(Math.min(80.0F, tierFloor), Math.min(93.0F, out.score + 11.0F));
			out.sweet = 95;
			out.cureDebuffs = true;
			out.restoreFood = Math.max(out.restoreFood, 8);
			setShortTags(out, "过期六百年", "奇迹防腐");
			addScaledEffect(out, Potion.regeneration.id, 20 * 120, 1, tierDurMult, tierAmpPenalty);
			addScaledEffect(out, Potion.resistance.id, 20 * 180, 0, tierDurMult, tierAmpPenalty);
			return;
		}

		// 7. 白事 + '糖博士'软饮料 或 超频DeliriumXT → 快乐肥宅核聚变
		if(hasAnyItem(ingredients, ModItems.can_bepis)
				&& hasAnyItem(ingredients, ModItems.can_mrsugar, ModItems.can_overcharge)) {
			out.autoName = "快乐肥宅核聚变";
			out.color = 0x3D6BFF;
			out.sealColor = 0xFF4D6D;
			out.abv = Math.min(18.0F, Math.max(3.0F, out.abv * 0.5F));
			out.score = Math.max(Math.min(82.0F, tierFloor), Math.min(94.0F, out.score + 12.0F));
			out.sweet = 100;
			out.cellarFlags |= BrewData.CELLAR_BIT_SPARKLING;
			setShortTags(out, "碳酸核聚变", "快乐翻倍");
			addScaledEffect(out, Potion.moveSpeed.id, 20 * 210, 1, tierDurMult, tierAmpPenalty);
			addScaledEffect(out, Potion.digSpeed.id, 20 * 210, 1, tierDurMult, tierAmpPenalty);
			addScaledEffect(out, Potion.jump.id, 20 * 180, 1, tierDurMult, tierAmpPenalty);
			return;
		}

		// 8. '红色炸弹'能量饮料 / “智慧”能量饮料 / '生物'能量饮料 → 网吧通宵续命水
		if(hasAnyItem(ingredients, ModItems.can_redbomb, ModItems.can_smart, ModItems.can_creature)) {
			out.autoName = "网吧通宵续命水";
			out.color = 0x4CE678;
			out.sealColor = 0xFF5252;
			out.abv = Math.max(6.0F, Math.min(26.0F, out.abv));
			out.score = Math.max(Math.min(78.0F, tierFloor), Math.min(91.0F, out.score + 9.0F));
			out.antiDizzy = true;
			out.xpBonus = Math.max(out.xpBonus, 35);
			setShortTags(out, "牛磺酸拉满", "通宵续命");
			addScaledEffect(out, Potion.digSpeed.id, 20 * 210, 1, tierDurMult, tierAmpPenalty);
			addScaledEffect(out, Potion.moveSpeed.id, 20 * 210, 1, tierDurMult, tierAmpPenalty);
		}
	}

	/**
	 * 酒桶“纯流体不投料发酵”奇葩彩蛋（28 组 HBM/原版/欧罗巴特色流体覆盖）。
	 * 仅在桶内未混装多种流体且未投入固体原料时调用，完全复用既有 BrewData 字段。
	 */
	public static boolean applyPureFluidVatEasterEgg(FluidType primary, VatMaterial mat,
			boolean isPureMilk, BrewData out, Random rand) {
		if(out == null) return false;

		// 1. 纯牛奶 → 草原老酸奶 / 冰酒桶：冰镇奶昔
		if(isPureMilk) {
			if(mat == VatMaterial.ICE) {
				out.autoName = "冰镇奶昔";
				out.color = 0xF5F8FF;
				out.abv = 0.0F;
				out.score = 72.0F;
				out.sweet = 78; out.sour = 8; out.bitter = 0; out.spicy = 0;
				out.extinguishFire = true;
				out.antiDizzy = true;
				out.cureDebuffs = true;
				out.restoreFood = Math.max(out.restoreFood, 6);
				setShortTags(out, "冰凉绵密", "零度奶昔");
				addPureEffect(out, Potion.fireResistance.id, 20 * 120, 0);
				addPureEffect(out, Potion.moveSpeed.id, 20 * 90, 0);
			} else {
				out.autoName = "草原老酸奶";
				out.color = 0xF5F0DC;
				out.abv = 2.5F;
				out.score = 68.0F;
				out.sweet = 42; out.sour = 58; out.bitter = 4; out.spicy = 0;
				out.antiDizzy = true;
				out.cureDebuffs = true;
				out.restoreFood = Math.max(out.restoreFood, 8);
				setShortTags(out, "浓稠发酵乳", "酸甜解腻");
				addPureEffect(out, Potion.regeneration.id, 20 * 35, 0);
			}
			out.sealColor = BrewData.computeSealColor(out.score, out.cherenkovGlow);
			return true;
		}

		if(primary == null || primary == Fluids.NONE) return false;

		// 2. 纯水（按 5 种酒桶材质分化出 5 款特色“水”）
		if(primary == Fluids.WATER) {
			out.abv = 0.0F;
			out.residualRad = 0.0F;
			if(mat == VatMaterial.WOOD) {
				out.autoName = "陈年洗桶水";
				out.color = 0xA8966E;
				out.score = 32.0F;
				out.sweet = 4; out.sour = 18; out.bitter = 44; out.spicy = 0;
				out.antiDizzy = true;
				setShortTags(out, "木屑余味", "刷锅浓汤");
				out.effects.clear();
				addPureEffect(out, Potion.confusion.id, 20 * 12, 0);
			} else if(mat == VatMaterial.BRICK) {
				out.autoName = "百年凉白开";
				out.color = 0xC8EAF8;
				out.score = 66.0F;
				out.sweet = 12; out.sour = 4; out.bitter = 0; out.spicy = 0;
				out.antiDizzy = true;
				out.instantHeal = Math.max(out.instantHeal, 3.0F);
				setShortTags(out, "多喝热水", "心理安慰");
				out.effects.clear();
				addPureEffect(out, Potion.regeneration.id, 20 * 25, 0);
			} else if(mat == VatMaterial.ICE) {
				out.autoName = "82年冰川矿泉水";
				out.color = 0xB8F0FF;
				out.score = 74.0F;
				out.sweet = 18; out.sour = 6; out.bitter = 0; out.spicy = 0;
				out.extinguishFire = true;
				out.antiDizzy = true;
				setShortTags(out, "阿尔卑斯冰泉", "贵在包装");
				out.effects.clear();
				addPureEffect(out, Potion.moveSpeed.id, 20 * 90, 0);
				addPureEffect(out, Potion.fireResistance.id, 20 * 90, 0);
			} else if(mat == VatMaterial.LEAD) {
				out.autoName = "古罗马铅管甜水";
				out.color = 0x8E9BA8;
				out.score = 44.0F;
				out.sweet = 92; out.sour = 6; out.bitter = 14; out.spicy = 0;
				setShortTags(out, "乙酸铅回甜", "元老院严选");
				out.effects.clear();
				addPureEffect(out, Potion.moveSlowdown.id, 20 * 45, 0);
				addPureEffect(out, Potion.confusion.id, 20 * 20, 0);
			} else if(mat == VatMaterial.NETHERRACK) {
				out.autoName = "100°C滚烫开水";
				out.color = 0xE6F4FA;
				out.score = 52.0F;
				out.sweet = 6; out.sour = 4; out.bitter = 4; out.spicy = 72;
				out.igniteBurp = true;
				out.restoreFood = Math.max(out.restoreFood, 4);
				setShortTags(out, "烫嘴警告", "直饮自负");
				out.effects.clear();
				addPureEffect(out, Potion.harm.id, 20, 0);
				addPureEffect(out, Potion.fireResistance.id, 20 * 60, 0);
			}
			out.sealColor = BrewData.computeSealColor(out.score, out.cherenkovGlow);
			return true;
		}

		// 3. Mug牌树根饮料 / 热的Mug牌树根饮料
		if(primary == Fluids.MUG || primary == Fluids.MUG_HOT) {
			if(mat == VatMaterial.ICE) {
				out.autoName = "双倍冰镇树根沙士";
				out.color = 0x4E2C18;
				out.abv = 4.0F;
				out.score = 78.0F;
				out.sweet = 34; out.sour = 8; out.bitter = 58; out.spicy = 12;
				out.antiDizzy = true;
				out.extinguishFire = true;
				out.cellarFlags |= BrewData.CELLAR_BIT_SPARKLING;
				setShortTags(out, "冰镇沙士", "双倍提神");
				addPureEffect(out, Potion.digSpeed.id, 20 * 180, 1);
				addPureEffect(out, Potion.moveSpeed.id, 20 * 180, 1);
			} else {
				out.autoName = "陈年树根啤酒";
				out.color = 0x5C341C;
				out.abv = 7.5F;
				out.score = 72.0F;
				out.sweet = 30; out.sour = 10; out.bitter = 48; out.spicy = 16;
				out.antiDizzy = true;
				setShortTags(out, "浓郁草根", "绵密泡沫");
				addPureEffect(out, Potion.moveSpeed.id, 20 * 150, 0);
			}
			out.sealColor = BrewData.computeSealColor(out.score, out.cherenkovGlow);
			return true;
		}

		// 4. 蛋溶解液（砖缸→松花皮蛋原浆，地狱岩→温泉溏心蛋汤，其余→臭鸡蛋生化水）
		if(primary == Fluids.EGG) {
			out.abv = 1.0F;
			if(mat == VatMaterial.BRICK) {
				out.autoName = "松花皮蛋原浆";
				out.color = 0x566348;
				out.score = 70.0F;
				out.sweet = 12; out.sour = 22; out.bitter = 38; out.spicy = 18;
				out.restoreFood = Math.max(out.restoreFood, 10);
				setShortTags(out, "氨味回甘", "百年松花");
				addPureEffect(out, Potion.resistance.id, 20 * 120, 0);
			} else if(mat == VatMaterial.NETHERRACK) {
				out.autoName = "温泉溏心蛋汤";
				out.color = 0xE6B94C;
				out.score = 74.0F;
				out.sweet = 24; out.sour = 8; out.bitter = 6; out.spicy = 16;
				out.restoreFood = Math.max(out.restoreFood, 12);
				out.instantHeal = Math.max(out.instantHeal, 4.0F);
				setShortTags(out, "丝滑溏心", "高蛋白补给");
				addPureEffect(out, Potion.regeneration.id, 20 * 40, 0);
			} else {
				out.autoName = "臭鸡蛋生化水";
				out.color = 0x8F8A3B;
				out.score = 22.0F;
				out.sweet = 0; out.sour = 75; out.bitter = 68; out.spicy = 24;
				setShortTags(out, "硫化氢直冲", "生化武器");
				addPureEffect(out, Potion.confusion.id, 20 * 25, 0);
				addPureEffect(out, Potion.poison.id, 20 * 12, 0);
			}
			out.sealColor = BrewData.computeSealColor(out.score, out.cherenkovGlow);
			return true;
		}

		// 5. 胆固醇溶液 → 动脉硬化特饮
		if(primary == Fluids.CHOLESTEROL) {
			out.autoName = "动脉硬化特饮";
			out.color = 0xE0D6A8;
			out.abv = 3.0F;
			out.score = 56.0F;
			out.sweet = 68; out.sour = 6; out.bitter = 14; out.spicy = 4;
			out.restoreFood = Math.max(out.restoreFood, 14);
			setShortTags(out, "高脂浓稠", "血管警报");
			addPureEffect(out, Potion.field_76434_w.id, 20 * 180, 0);
			addPureEffect(out, Potion.moveSlowdown.id, 20 * 60, 1);
			out.sealColor = BrewData.computeSealColor(out.score, out.cherenkovGlow);
			return true;
		}

		// 6. 水银 → 秦始皇长生不老仙丹
		if(primary == Fluids.MERCURY) {
			out.autoName = "秦始皇长生不老仙丹";
			out.color = 0xD0D8E0;
			out.abv = 12.0F;
			out.score = 62.0F;
			out.sweet = 8; out.sour = 18; out.bitter = 55; out.spicy = 32;
			setShortTags(out, "水银成仙", "方士严选");
			addPureEffect(out, Potion.resistance.id, 20 * 180, 1);
			addPureEffect(out, Potion.regeneration.id, 20 * 60, 0);
			addPureEffect(out, Potion.poison.id, 20 * 25, 1);
			addPureEffect(out, Potion.moveSlowdown.id, 20 * 45, 1);
			out.sealColor = 0xE6EEF5;
			return true;
		}

		// 7. 液态铅 / 高温液态铅 → 重金属硬汉奶昔
		if(primary == Fluids.LEAD || primary == Fluids.LEAD_HOT) {
			out.autoName = "重金属硬汉奶昔";
			out.color = 0x5B6270;
			out.abv = 16.0F;
			out.score = 54.0F;
			out.sweet = 12; out.sour = 10; out.bitter = 72; out.spicy = 30;
			out.antiDizzy = true;
			out.cleanseRad = Math.max(out.cleanseRad, 35.0F);
			out.specialTrait = BrewData.TRAIT_IRON_STOMACH;
			setShortTags(out, "吞铅如泥", "防辐护胃");
			addPureEffect(out, Potion.resistance.id, 20 * 180, 1);
			addPureEffect(out, Potion.moveSlowdown.id, 20 * 60, 2);
			out.sealColor = 0x7A8499;
			return true;
		}

		// 8. 液态钠 / 高温液态钠 → 遇水升天汽水
		if(primary == Fluids.SODIUM || primary == Fluids.SODIUM_HOT) {
			out.autoName = "遇水升天汽水";
			out.color = 0xE8C8D4;
			out.abv = 48.0F;
			out.score = 46.0F;
			out.sweet = 4; out.sour = 14; out.bitter = 42; out.spicy = 92;
			out.igniteBurp = true;
			out.hazHydro = Math.max(out.hazHydro, 4.0F);
			out.cellarFlags |= BrewData.CELLAR_BIT_SPARKLING;
			setShortTags(out, "严禁兑水", "剧烈放热");
			addPureEffect(out, Potion.fireResistance.id, 20 * 120, 0);
			out.sealColor = 0xFF7B45;
			return true;
		}

		// 9. 硝酸甘油 → 一口上天烈酒
		if(primary == Fluids.NITROGLYCERIN) {
			out.autoName = "一口上天烈酒";
			out.color = 0xA8C8BE;
			out.abv = 88.0F;
			out.score = 58.0F;
			out.sweet = 24; out.sour = 12; out.bitter = 28; out.spicy = 96;
			out.igniteBurp = true;
			out.hazExplosive = Math.max(out.hazExplosive, 8.0F);
			setShortTags(out, "诺贝尔同款", "轻拿轻放");
			addPureEffect(out, Potion.moveSpeed.id, 20 * 120, 2);
			addPureEffect(out, Potion.damageBoost.id, 20 * 90, 1);
			out.sealColor = 0xFF4524;
			return true;
		}

		// 10. Pn(III) 钽铁溶液（PAIN）→ 纯粹的痛苦
		if(primary == Fluids.PAIN) {
			out.autoName = "纯粹的痛苦";
			out.color = 0x938541;
			out.abv = 66.6F;
			out.score = 48.0F;
			out.sweet = 0; out.sour = 92; out.bitter = 96; out.spicy = 88;
			out.xpBonus = Math.max(out.xpBonus, 90);
			setShortTags(out, "PAIN", "痛彻心扉");
			addPureEffect(out, Potion.wither.id, 20 * 12, 1);
			addPureEffect(out, Potion.confusion.id, 20 * 25, 0);
			addPureEffect(out, Potion.damageBoost.id, 20 * 150, 2);
			out.sealColor = 0x6E1A1A;
			return true;
		}

		// 11. 润滑油 → 丝滑顺肠剂
		if(primary == Fluids.LUBRICANT) {
			out.autoName = "丝滑顺肠剂";
			out.color = 0xC8A832;
			out.abv = 6.0F;
			out.score = 34.0F;
			out.sweet = 6; out.sour = 12; out.bitter = 64; out.spicy = 14;
			setShortTags(out, "零摩擦顺滑", "一泻千里");
			addPureEffect(out, Potion.moveSpeed.id, 20 * 120, 2);
			addPureEffect(out, Potion.hunger.id, 20 * 40, 2);
			addPureEffect(out, Potion.confusion.id, 20 * 15, 0);
			out.sealColor = BrewData.computeSealColor(out.score, out.cherenkovGlow);
			return true;
		}

		// 12. 过氧化氢 → 工业双氧水漱口液
		if(primary == Fluids.PEROXIDE) {
			out.autoName = "工业双氧水漱口液";
			out.color = 0xFFF7B8;
			out.abv = 8.0F;
			out.score = 42.0F;
			out.sweet = 0; out.sour = 78; out.bitter = 58; out.spicy = 42;
			out.cellarFlags |= BrewData.CELLAR_BIT_SPARKLING;
			out.cureDebuffs = true;
			setShortTags(out, "泡沫狂涌", "强氧化清口");
			addPureEffect(out, Potion.harm.id, 20, 0);
			out.sealColor = BrewData.computeSealColor(out.score, out.cherenkovGlow);
			return true;
		}

		// 13. 重水 / 高温重水 → 切伦科夫纯净水
		if(primary == Fluids.HEAVYWATER || primary == Fluids.HEAVYWATER_HOT) {
			out.autoName = "切伦科夫纯净水";
			out.color = 0x39C8FF;
			out.abv = 0.0F;
			out.score = 72.0F;
			out.sweet = 14; out.sour = 8; out.bitter = 10; out.spicy = 12;
			out.cherenkovGlow = true;
			out.antiDizzy = true;
			out.residualRad = Math.max(out.residualRad, 2.5F);
			setShortTags(out, "氧化氘原液", "微蓝夜光");
			addPureEffect(out, Potion.nightVision.id, 20 * 240, 0);
			out.sealColor = 0x3BD8FF;
			return true;
		}

		// 14. 液态核废料 → 大象脚原汁
		if(primary == Fluids.WASTEFLUID) {
			out.autoName = "大象脚原汁";
			out.color = 0x5C5214;
			out.abv = 55.0F;
			out.score = 30.0F;
			out.sweet = 0; out.sour = 64; out.bitter = 86; out.spicy = 78;
			out.cherenkovGlow = true;
			out.residualRad = Math.max(out.residualRad, 45.0F);
			out.hazRadiation = Math.max(out.hazRadiation, 15.0F);
			out.xpBonus = Math.max(out.xpBonus, 55);
			setShortTags(out, "核废浓浆", "300秒致死");
			addPureEffect(out, Potion.damageBoost.id, 20 * 120, 2);
			addPureEffect(out, Potion.wither.id, 20 * 10, 0);
			out.sealColor = 0x62FF4D;
			return true;
		}

		// 15. 毒泥浆 → 瓦兹堆底老汤
		if(primary == Fluids.WATZ) {
			out.autoName = "瓦兹堆底老汤";
			out.color = 0x6E8C38;
			out.abv = 44.0F;
			out.score = 36.0F;
			out.sweet = 0; out.sour = 82; out.bitter = 80; out.spicy = 66;
			out.cherenkovGlow = true;
			out.residualRad = Math.max(out.residualRad, 24.0F);
			out.xpBonus = Math.max(out.xpBonus, 65);
			setShortTags(out, "毒泥发酵", "瓦兹特供");
			addPureEffect(out, Potion.damageBoost.id, 20 * 150, 2);
			addPureEffect(out, Potion.poison.id, 20 * 20, 1);
			out.sealColor = 0x7CFF3B;
			return true;
		}

		// 16. 洗矿废水 → 核电厂下水道浓汤
		if(primary == Fluids.SLOP) {
			out.autoName = "核电厂下水道浓汤";
			out.color = 0x5A633C;
			out.abv = 9.0F;
			out.score = 18.0F;
			out.sweet = 0; out.sour = 58; out.bitter = 88; out.spicy = 32;
			setShortTags(out, "成分成谜", "下水道老汤");
			addPureEffect(out, Potion.confusion.id, 20 * 25, 0);
			addPureEffect(out, Potion.hunger.id, 20 * 35, 1);
			out.sealColor = 0x5C5540;
			return true;
		}

		// 17. 欧罗巴酸雨 / 含汞硫混酸 / 氟氯混酸 → 欧罗巴老陈酸
		if(isFluid(primary, ModFluids.ACID_RAIN)
				|| isFluid(primary, ModFluids.ACID_RAIN_HEAVY)
				|| isFluid(primary, ModFluids.ACID_RAIN_HALIDE)) {
			out.autoName = "欧罗巴老陈酸";
			out.color = 0x7CD442;
			out.abv = 14.0F;
			out.score = 40.0F;
			out.sweet = 0; out.sour = 100; out.bitter = 52; out.spicy = 48;
			setShortTags(out, "露天接酸", "酸到掉牙");
			addPureEffect(out, Potion.harm.id, 20, 0);
			addPureEffect(out, Potion.confusion.id, 20 * 18, 0);
			addPureEffect(out, Potion.digSpeed.id, 20 * 120, 1);
			out.sealColor = 0x7CD442;
			return true;
		}

		// 18. NITAN 超级燃料 → NITAN百倍推进剂烈酒；原油/汽油/柴油/煤油/喷气燃料 → 98号含铅老司机特饮
		if(primary == Fluids.NITAN) {
			out.autoName = "NITAN百倍推进剂烈酒";
			out.color = 0xB82CFF;
			out.abv = 92.0F;
			out.score = 72.0F;
			out.sweet = 12; out.sour = 14; out.bitter = 24; out.spicy = 94;
			out.cherenkovGlow = true;
			out.igniteBurp = true;
			out.specialTrait = BrewData.TRAIT_THERMAL_SHOCK;
			setShortTags(out, "百倍辛烷", "喷气起步");
			addPureEffect(out, Potion.moveSpeed.id, 20 * 180, 2);
			addPureEffect(out, Potion.fireResistance.id, 20 * 180, 0);
			out.sealColor = 0xD85CFF;
			return true;
		}
		if(primary == Fluids.OIL || primary == Fluids.OIL_DS || primary == Fluids.CRACKOIL
				|| primary == Fluids.GASOLINE || primary == Fluids.GASOLINE_LEADED
				|| primary == Fluids.DIESEL || primary == Fluids.KEROSENE || primary == Fluids.KEROSENE_REFORM
				|| primary == Fluids.PETROIL || primary == Fluids.PETROIL_LEADED) {
			out.autoName = "98号含铅老司机特饮";
			out.color = 0x4A3820;
			out.abv = 62.0F;
			out.score = 38.0F;
			out.sweet = 2; out.sour = 16; out.bitter = 68; out.spicy = 84;
			out.igniteBurp = true;
			out.specialTrait = BrewData.TRAIT_THERMAL_SHOCK;
			setShortTags(out, "辛烷值98", "尾气呛喉");
			addPureEffect(out, Potion.moveSpeed.id, 20 * 120, 1);
			addPureEffect(out, Potion.fireResistance.id, 20 * 120, 0);
			addPureEffect(out, Potion.confusion.id, 20 * 18, 0);
			out.sealColor = 0x8F6832;
			return true;
		}

		// 19. 富勒烯溶液 → 巴基球碳素能量饮
		if(primary == Fluids.FULLERENE) {
			out.autoName = "巴基球碳素能量饮";
			out.color = 0x3A2E4D;
			out.abv = 22.0F;
			out.score = 76.0F;
			out.sweet = 18; out.sour = 16; out.bitter = 42; out.spicy = 24;
			out.restoreFood = Math.max(out.restoreFood, 6);
			setShortTags(out, "C60碳素", "黑金能量");
			addPureEffect(out, Potion.resistance.id, 20 * 180, 1);
			addPureEffect(out, Potion.digSpeed.id, 20 * 180, 1);
			out.sealColor = 0xE6B84C;
			return true;
		}

		// 20. 绿色液体（SALIENT）→ 生命营养原浆
		if(primary == Fluids.SALIENT) {
			out.autoName = "生命营养原浆";
			out.color = 0x8CE6B8;
			out.abv = 1.5F;
			out.score = 74.0F;
			out.sweet = 22; out.sour = 16; out.bitter = 8; out.spicy = 0;
			out.antiDizzy = true;
			out.restoreFood = Math.max(out.restoreFood, 8);
			out.instantHeal = Math.max(out.instantHeal, 4.0F);
			setShortTags(out, "生理平衡", "医疗营养");
			addPureEffect(out, Potion.regeneration.id, 20 * 60, 0);
			out.sealColor = BrewData.computeSealColor(out.score, out.cherenkovGlow);
			return true;
		}

		// 21. 雌二醇溶液 → 甜心粉雾特饮
		FluidType estradiol = getHbmFluidSafe("ESTRADIOL");
		if(estradiol != null && primary == estradiol) {
			out.autoName = "甜心粉雾特饮";
			out.color = 0xF5A8E8;
			out.abv = 6.5F;
			out.score = 74.0F;
			out.sweet = 76; out.sour = 12; out.bitter = 2; out.spicy = 0;
			out.antiDizzy = true;
			setShortTags(out, "粉雾微甜", "轻盈丝绒");
			addPureEffect(out, Potion.moveSpeed.id, 20 * 150, 0);
			addPureEffect(out, Potion.jump.id, 20 * 150, 0);
			out.sealColor = 0xFF8CE8;
			return true;
		}

		// 22. 盐水 / 海水 / 浓缩海水 → 老咸鱼卤水
		if(isFluid(primary, ModFluids.SALT_WATER)
				|| isFluid(primary, ModFluids.SEA_WATER)
				|| isFluid(primary, ModFluids.SALT_SEA_WATER)) {
			out.autoName = "老咸鱼卤水";
			out.color = 0x2E8BB8;
			out.abv = 0.0F;
			out.score = 36.0F;
			out.sweet = 0; out.sour = 24; out.bitter = 68; out.spicy = 18;
			setShortTags(out, "咸到发苦", "大西洋原卤");
			addPureEffect(out, Potion.waterBreathing.id, 20 * 180, 0);
			addPureEffect(out, Potion.hunger.id, 20 * 35, 1);
			out.sealColor = BrewData.computeSealColor(out.score, out.cherenkovGlow);
			return true;
		}

		// 23. 血 / 热的血 → 82年血库特酿
		if(primary == Fluids.BLOOD || primary == Fluids.BLOOD_HOT) {
			out.autoName = "82年血库特酿";
			out.color = 0x8F1119;
			out.abv = 15.0F;
			out.score = 64.0F;
			out.sweet = 8; out.sour = 18; out.bitter = 36; out.spicy = 26;
			out.instantHeal = Math.max(out.instantHeal, 4.0F);
			setShortTags(out, "猩红挂杯", "铁锈腥烈");
			addPureEffect(out, Potion.damageBoost.id, 20 * 150, 1);
			out.sealColor = 0xC81D25;
			return true;
		}

		// 24. 经验汁 → 液态学识原浆
		if(primary == Fluids.XPJUICE) {
			out.autoName = "液态学识原浆";
			out.color = 0x62F55B;
			out.abv = 11.0F;
			out.score = 76.0F;
			out.sweet = 34; out.sour = 18; out.bitter = 8; out.spicy = 6;
			out.cherenkovGlow = true;
			out.xpBonus = Math.max(out.xpBonus, 85);
			setShortTags(out, "翡翠经验", "醍醐灌顶");
			addPureEffect(out, Potion.digSpeed.id, 20 * 180, 0);
			out.sealColor = 0x62F55B;
			return true;
		}

		// 25. 末影果汁 → 虚空冷凝露
		if(primary == Fluids.ENDERJUICE) {
			out.autoName = "虚空冷凝露";
			out.color = 0x1E8F7A;
			out.abv = 24.0F;
			out.score = 76.0F;
			out.sweet = 24; out.sour = 18; out.bitter = 22; out.spicy = 24;
			out.cherenkovGlow = true;
			out.specialTrait = BrewData.TRAIT_PHASE_BLINK;
			setShortTags(out, "虚空折跃", "末影余韵");
			addPureEffect(out, Potion.nightVision.id, 20 * 240, 0);
			out.sealColor = 0x2CE6B8;
			return true;
		}

		// 26. 异虫信息素 / 增强异虫信息素 → 雕虫女王香水
		if(primary == Fluids.PHEROMONE || primary == Fluids.PHEROMONE_M) {
			out.autoName = "雕虫女王香水";
			out.color = primary == Fluids.PHEROMONE_M ? 0x9F4DFF : 0x6BFF4D;
			out.abv = 28.0F;
			out.score = 62.0F;
			out.sweet = 22; out.sour = 24; out.bitter = 28; out.spicy = 44;
			setShortTags(out, "虫群狂躁", "危险香气");
			addPureEffect(out, Potion.damageBoost.id, 20 * 180, primary == Fluids.PHEROMONE_M ? 2 : 1);
			out.sealColor = out.color;
			return true;
		}

		// 27. 星流浆 → 恒星聚变鸡尾酒
		if(primary == Fluids.STELLAR_FLUX) {
			out.autoName = "恒星聚变鸡尾酒";
			out.color = 0xE34CFF;
			out.abv = 78.0F;
			out.score = 84.0F;
			out.sweet = 26; out.sour = 22; out.bitter = 14; out.spicy = 86;
			out.cherenkovGlow = true;
			out.igniteBurp = true;
			out.xpBonus = Math.max(out.xpBonus, 110);
			setShortTags(out, "星尘聚变", "璀璨灼喉");
			addPureEffect(out, Potion.digSpeed.id, 20 * 210, 1);
			addPureEffect(out, Potion.fireResistance.id, 20 * 240, 0);
			out.sealColor = 0xFF8CFF;
			return true;
		}

		// 28. 冷凝胶 / 冷四氟甲烷 → 零下两百度冰沙
		if(primary == Fluids.CRYOGEL || primary == Fluids.PERFLUOROMETHYL_COLD) {
			out.autoName = "零下两百度冰沙";
			out.color = 0x4CF5FF;
			out.abv = 12.0F;
			out.score = 74.0F;
			out.sweet = 28; out.sour = 16; out.bitter = 6; out.spicy = 0;
			out.extinguishFire = true;
			out.specialTrait = BrewData.TRAIT_CRYO_NOVA;
			setShortTags(out, "超低温冰沙", "透心凉");
			addPureEffect(out, Potion.fireResistance.id, 20 * 240, 0);
			addPureEffect(out, Potion.moveSlowdown.id, 20 * 4, 0);
			out.sealColor = 0x5CE1E6;
			return true;
		}

		return false;
	}

	private static ItemStack findFirstItem(ItemStack[] ingredients, Item target) {
		if(ingredients == null || target == null) return null;
		for(int i = 0; i < ingredients.length; i++) {
			ItemStack st = ingredients[i];
			if(st != null && st.getItem() == target) return st;
		}
		return null;
	}

	private static int resolveCrayonColor(int meta) {
		int[] palette = new int[] {
			0x2B2B2B, 0xC83232, 0x3B8C3B, 0x7A4B2A,
			0x3258C8, 0x8A38C8, 0x389CB8, 0xA8A8A8,
			0x686868, 0xF28CB8, 0x62D942, 0xF2D43B,
			0x6BB8F2, 0xD94CD9, 0xF28C2B, 0xF2F2F2
		};
		return palette[Math.abs(meta) % palette.length];
	}

	private static void setShortTags(BrewData out, String t1, String t2) {
		out.flavorTags.clear();
		if(t1 != null && t1.length() > 0) out.flavorTags.add(t1);
		if(t2 != null && t2.length() > 0) out.flavorTags.add(t2);
	}

	private static void addPureEffect(BrewData out, int potionId, int dur, int amp) {
		if(potionId < 0 || potionId >= Potion.potionTypes.length || Potion.potionTypes[potionId] == null) return;
		int cleanAmp = BrewData.isSingleLevelPotion(potionId) ? 0 : Math.max(0, Math.min(3, amp));
		for(int i = 0; i < out.effects.size(); i++) {
			BrewEffect cur = out.effects.get(i);
			if(cur.potionId == potionId) {
				out.effects.set(i, new BrewEffect(potionId, Math.max(cur.durationTicks, dur), Math.max(cur.amplifier, cleanAmp)));
				return;
			}
		}
		if(out.effects.size() < 6) {
			out.effects.add(new BrewEffect(potionId, dur, cleanAmp));
		}
	}

	/** 判断是否满足「无水乙醇」条件：基底必须为乙醇，允许固体配料，但禁止任何其他流体容器或成品酒复酿混入。 */
	public static boolean isAnhydrousEthanolCombo(FluidType baseFluid, ItemStack[] ingredients) {
		if(baseFluid != Fluids.ETHANOL) return false;
		if(ingredients == null) return true;
		for(int i = 0; i < ingredients.length; i++) {
			ItemStack st = ingredients[i];
			if(st == null || st.getItem() == null) continue;
			Item it = st.getItem();
			if(it == Items.water_bucket || it == Items.milk_bucket || it == Items.lava_bucket) {
				return false;
			}
			if(com.makentmgreatagain.items.ItemIndustrialBottle.isFilled(st)) {
				return false;
			}
			if(it instanceof IFluidContainerItem) {
				FluidStack fs = ((IFluidContainerItem) it).getFluid(st);
				if(fs != null && fs.amount > 0) return false;
			}
			FluidStack regFs = FluidContainerRegistry.getFluidForFilledItem(st);
			if(regFs != null && regFs.amount > 0) {
				return false;
			}
		}
		return true;
	}

	/** 判断流体是否属于「快速衰变」配方允许的核废/衰变流体（超重核废混液、衰变μ子气）。 */
	public static boolean isRapidDecayFluid(FluidType fluid) {
		return isFluid(fluid, ModFluids.TRANSURANIC_WASTE_MIX)
				|| isFluid(fluid, ModFluids.DECAY_MUON_VAPOR);
	}

	/** 判断单个固体原料是否属于「快速衰变」配方允许的 5 种物品之一。 */
	public static boolean isRapidDecayItem(ItemStack st) {
		if(st == null || st.getItem() == null) return false;
		Item it = st.getItem();
		if(it == com.makentmgreatagain.init.ModItems.pellet_tc388
				|| it == ModItems.pellet_rtg_americium
				|| it == ModItems.pellet_rtg_radium
				|| it == com.makentmgreatagain.init.ModItems.tachyon_capsule) {
			return true;
		}
		return it == ModItems.pellet_rtg_depleted
				&& st.getItemDamage() == com.hbm.items.machine.ItemRTGPelletDepleted.DepletedRTGMaterial.LEAD.ordinal();
	}

	/** 判断是否满足「快速衰变」配方（超重核废混液/衰变μ子气 任意一种或多种 + 指定靶丸/快子胶囊 任意一种或多种）。 */
	public static boolean isRapidDecayCombo(FluidType baseFluid, ItemStack[] ingredients) {
		if(!isRapidDecayFluid(baseFluid) || ingredients == null) {
			return false;
		}
		for(int i = 0; i < ingredients.length; i++) {
			if(isRapidDecayItem(ingredients[i])) {
				return true;
			}
		}
		return false;
	}

	/** 判断是否满足「铀子厨特调」配方（洗矿废水/采矿废液 + 铀坯料 + 电离粒子 + 铁剑）。 */
	public static boolean isYuzusoftCombo(FluidType baseFluid, ItemStack[] ingredients) {
		if(baseFluid == null || baseFluid != Fluids.SLOP) {
			return false;
		}
		return hasAnyItem(ingredients, ModItems.billet_uranium)
				&& hasAnyItem(ingredients, ModItems.pellet_charged)
				&& hasAnyItem(ingredients, Items.iron_sword);
	}

	/** 判断是否满足「9号套餐」Big Smoke 配方（热原油 + 糖 + 熟鸡肉/鸡块/炸鸡罐头至少 2 种）。 */
	public static boolean isBigSmokeCombo(FluidType baseFluid, ItemStack[] ingredients) {
		if(baseFluid == null || (baseFluid != Fluids.HOTOIL && baseFluid != Fluids.HOTOIL_DS)) {
			return false;
		}
		boolean hasSugar = hasAnyItem(ingredients, Items.sugar, ModTarkovFood.get("pack_sugar"), ModItems.cotton_candy);
		if(!hasSugar) return false;
		int chickenKinds = 0;
		if(hasAnyItem(ingredients, Items.cooked_chicken)) chickenKinds++;
		if(hasAnyItem(ingredients, ModItems.nugget)) chickenKinds++;
		if(hasItemMeta(ingredients, ModItems.canned_conserve, ItemConserve.EnumFoodType.FRIED.ordinal())) chickenKinds++;
		return chickenKinds >= 2;
	}

	private static final String[] MAOTAI_FAKE_NAMES = new String[] {
			"飞大茅台",
			"茅台内供特供酒",
			"茅台镇散装假酒",
			"勾兑酱香酒精水"
	};

	/**
	 * 茅台品质分级与假酒判定：
	 * <ul>
	 *   <li>使用精馏塔产出的「谷物酒心」+ 石瓮窖藏时假酒率压低至 4%~10%，高分稳定冲出「飞天茅台」；</li>
	 *   <li>使用麦芽汁或普通水/乙醇亦可酿出，但假酒率更高、均分偏低（仍保留概率出高品阶）。</li>
	 * </ul>
	 */
	private static void applyMaotaiTierOrCounterfeit(FluidType baseFluid, BrewData out,
			boolean hasStoneVessel, boolean hasAroma, Random rand, boolean scorched,
			float tierDurMult, int tierAmpPenalty) {
		boolean isSpirit = isFluid(baseFluid, ModFluids.GRAIN_SPIRIT);
		boolean isMalt = isSpirit || isFluid(baseFluid, ModFluids.MALT_WORT);

		// 1) 假酒概率检定（仅真实灌瓶时触发；GUI 预览 rand==null 稳定展示预期正品档位）
		if(rand != null) {
			float fakeChance;
			if(isSpirit && hasStoneVessel && !scorched && out.score >= 82.0F) {
				fakeChance = hasAroma ? 0.03F : 0.06F;
			} else if(isMalt && hasStoneVessel && !scorched && out.score >= 85.0F) {
				fakeChance = hasAroma ? 0.08F : 0.14F;
			} else if(isMalt && hasStoneVessel && !scorched && out.score >= 70.0F) {
				fakeChance = 0.28F;
			} else {
				fakeChance = 0.56F;
				if(!isMalt) fakeChance += (baseFluid == Fluids.WATER ? 0.16F : 0.08F);
				if(!hasStoneVessel) fakeChance += 0.10F;
				if(scorched) fakeChance += 0.14F;
				if(hasAroma) fakeChance -= 0.10F;
				if(fakeChance > 0.82F) fakeChance = 0.82F;
				if(fakeChance < 0.04F) fakeChance = 0.04F;
			}
			if(rand.nextFloat() < fakeChance) {
				String fakeName = MAOTAI_FAKE_NAMES[rand.nextInt(MAOTAI_FAKE_NAMES.length)];
				out.autoName = fakeName;
				out.color = 0xDFDEC6;
				out.sealColor = 0x9E8E72;
				out.cherenkovGlow = false;
				out.igniteBurp = false;
				out.abv = 52.0F;
				out.score = Math.round((26.0F + rand.nextFloat() * 19.0F) * 10.0F) / 10.0F;
				out.antiDizzy = false;
				out.flavorTags.clear();
				out.flavorTags.add("高仿假酒");
				out.flavorTags.add("酒精勾兑");
				out.flavorTags.add("入口辣喉");
				out.effects.clear();
				out.effects.add(new BrewEffect(Potion.confusion.id, 20 * 8, 0));
				out.effects.add(new BrewEffect(Potion.moveSlowdown.id, 20 * 10, 0));
				return;
			}
		}

		// 2) 正品茅台：按原料阶梯与石瓮工艺划分 4 个品质档位
		float craftBonus = (isSpirit ? 7.0F : (isMalt ? 4.0F : 0.0F)) + (hasStoneVessel ? 5.0F : 0.0F);
		float floor = isSpirit ? 72.0F : (isMalt ? 62.0F : 48.0F);
		float finalScore = Math.max(floor, Math.min(100.0F, Math.round((out.score + craftBonus) * 10.0F) / 10.0F));
		out.score = finalScore;
		out.cherenkovGlow = false;
		out.residualRad = 0.0F;

		if(finalScore >= 88.0F && hasStoneVessel && (isMalt || hasAroma)) {
			// 顶配：飞天茅台
			out.autoName = "飞天茅台";
			out.color = 0xF7F1DE;
			out.sealColor = 0xFFCC22;
			out.abv = 53.0F;
			out.antiDizzy = true;
			out.flavorTags.clear();
			out.flavorTags.add("★ 传说秘酿");
			out.flavorTags.add("53度酱香");
			out.flavorTags.add("空杯留香");
			addScaledEffect(out, Potion.resistance.id, 20 * 240, 1, tierDurMult, tierAmpPenalty);
			addScaledEffect(out, Potion.regeneration.id, 20 * 150, 1, tierDurMult, tierAmpPenalty);
			addScaledEffect(out, Potion.damageBoost.id, 20 * 240, 0, tierDurMult, tierAmpPenalty);
			addScaledEffect(out, Potion.field_76443_y.id, 80, 0, tierDurMult, tierAmpPenalty);
		} else if(finalScore >= 80.0F && (isMalt || hasStoneVessel)) {
			// 高阶：茅台王子酒
			out.autoName = "茅台王子酒";
			out.color = 0xF0E9D2;
			out.sealColor = 0xE6B84C;
			out.abv = 53.0F;
			out.flavorTags.clear();
			out.flavorTags.add("★ 名酒传承");
			out.flavorTags.add("酱香醇厚");
			out.flavorTags.add("回味悠长");
			addScaledEffect(out, Potion.regeneration.id, 20 * 180, 0, tierDurMult, tierAmpPenalty);
			addScaledEffect(out, Potion.resistance.id, 20 * 210, 0, tierDurMult, tierAmpPenalty);
			addScaledEffect(out, Potion.damageBoost.id, 20 * 180, 0, tierDurMult, tierAmpPenalty);
		} else if(finalScore >= 70.0F) {
			// 入门：茅台迎宾酒
			out.autoName = "茅台迎宾酒";
			out.color = 0xEAE3CC;
			out.sealColor = 0xCFA554;
			out.abv = 53.0F;
			out.flavorTags.clear();
			out.flavorTags.add("★ 名酒传承");
			out.flavorTags.add("入门酱香");
			out.flavorTags.add("绵柔顺口");
			addScaledEffect(out, Potion.regeneration.id, 20 * 120, 0, tierDurMult, tierAmpPenalty);
			addScaledEffect(out, Potion.resistance.id, 20 * 150, 0, tierDurMult, tierAmpPenalty);
		} else {
			// 基础镇产：茅台镇老酒
			out.autoName = "茅台镇老酒";
			out.color = 0xE0D9C4;
			out.sealColor = 0xB0925C;
			out.abv = 52.0F;
			out.flavorTags.clear();
			out.flavorTags.add("★ 名酒传承");
			out.flavorTags.add("镇产酱香");
			out.flavorTags.add("微焦粮香");
			addScaledEffect(out, Potion.damageBoost.id, 20 * 120, 0, tierDurMult, tierAmpPenalty);
			addScaledEffect(out, Potion.resistance.id, 20 * 120, 0, tierDurMult, tierAmpPenalty);
		}
	}

	private static void applyFamous(BrewData out, String name, int color, int sealColor,
			float scoreAdd, float minFloor, float targetAbv, String tag1, String tag2) {
		out.autoName = name;
		out.color = color;
		out.cherenkovGlow = false;
		out.abv = targetAbv;
		float scaledAdd = Math.min(7.5F, scoreAdd * 0.38F);
		out.score = Math.max(minFloor, Math.min(100.0F, Math.round((out.score + scaledAdd) * 10.0F) / 10.0F));
		out.sealColor = sealColor;
		out.flavorTags.clear();
		out.flavorTags.add("★ 名酒传承");
		if(tag1 != null) out.flavorTags.add(tag1);
		if(tag2 != null) out.flavorTags.add(tag2);
	}

	private static void addBonus(BrewData out, float scoreAdd, String tag) {
		out.score = Math.min(100.0F, Math.round((out.score + scoreAdd) * 10.0F) / 10.0F);
		if(tag != null && !out.flavorTags.contains(tag)) {
			if(out.flavorTags.size() >= 4) out.flavorTags.remove(out.flavorTags.size() - 1);
			out.flavorTags.add(0, tag);
		}
		out.sealColor = BrewData.computeSealColor(out.score, out.cherenkovGlow);
	}

	private static void applyLegend(BrewData out, String name, int color, int sealColor,
			float scoreAdd, float minFloor, boolean cherenkov, boolean ignite, String tag1, String tag2) {
		out.autoName = name;
		out.color = color;
		out.cherenkovGlow = cherenkov;
		if(ignite) out.igniteBurp = true;
		float scaledAdd = Math.min(7.5F, scoreAdd * 0.38F);
		out.score = Math.max(minFloor, Math.min(100.0F, Math.round((out.score + scaledAdd) * 10.0F) / 10.0F));
		out.sealColor = sealColor;
		out.flavorTags.clear();
		out.flavorTags.add("★ 传说秘酿");
		if(tag1 != null) out.flavorTags.add(tag1);
		if(tag2 != null) out.flavorTags.add(tag2);
	}

	private static void addScaledEffect(BrewData out, int potionId, int dur, int amp,
			float tierDurMult, int tierAmpPenalty) {
		int scaledDur = Math.max(60, Math.min(20 * 720, Math.round(dur * tierDurMult)));
		int scaledAmp = BrewData.isSingleLevelPotion(potionId) ? 0 : Math.max(0, amp - tierAmpPenalty);
		addOrUpgradeEffect(out, potionId, scaledDur, scaledAmp);
	}

	private static void addOrUpgradeEffect(BrewData out, int potionId, int dur, int amp) {
		for(int i = 0; i < out.effects.size(); i++) {
			BrewEffect e = out.effects.get(i);
			if(e.potionId == potionId) {
				out.effects.set(i, new BrewEffect(potionId, Math.max(e.durationTicks, dur), Math.max(e.amplifier, amp)));
				return;
			}
		}
		if(out.effects.size() >= 6) out.effects.remove(out.effects.size() - 1);
		out.effects.add(new BrewEffect(potionId, dur, amp));
	}

	private static boolean isFluid(FluidType actual, ModFluids.FluidDef def) {
		return actual != null && def != null && def.type != null && actual == def.type;
	}

	private static Potion getHbmPotionSafe(String fieldName) {
		try {
			java.lang.reflect.Field f = HbmPotion.class.getField(fieldName);
			Object val = f.get(null);
			return (val instanceof Potion) ? (Potion) val : null;
		} catch(Throwable ignored) {
			return null;
		}
	}

	private static FluidType getHbmFluidSafe(String fieldName) {
		try {
			java.lang.reflect.Field f = Fluids.class.getField(fieldName);
			Object val = f.get(null);
			return (val instanceof FluidType) ? (FluidType) val : null;
		} catch(Throwable ignored) {
			return null;
		}
	}

	private static boolean hasNuclearFuel(ItemStack[] ings) {
		if(ings == null) return false;
		for(int i = 0; i < ings.length; i++) {
			ItemStack st = ings[i];
			if(st != null && st.getItem() != null && BrewRegistry.isNuclearFuelItem(st.getItem())) {
				return true;
			}
		}
		return false;
	}

	private static boolean hasAnyItem(ItemStack[] ings, Item... targets) {
		if(ings == null || targets == null) return false;
		for(int i = 0; i < ings.length; i++) {
			if(ings[i] == null || ings[i].getItem() == null) continue;
			Item it = ings[i].getItem();
			for(int j = 0; j < targets.length; j++) {
				if(targets[j] != null && it == targets[j]) return true;
			}
		}
		return false;
	}

	private static boolean hasItemMeta(ItemStack[] ings, Item target, int meta) {
		if(ings == null || target == null) return false;
		for(int i = 0; i < ings.length; i++) {
			if(ings[i] != null && ings[i].getItem() == target && ings[i].getItemDamage() == meta) return true;
		}
		return false;
	}
}
