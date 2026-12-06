package com.makentmgreatagain.brew;

import com.hbm.blocks.ModBlocks;
import com.hbm.blocks.generic.BlockNTMFlower.EnumFlowerType;
import com.hbm.blocks.generic.BlockTallPlant.EnumTallFlower;
import com.hbm.inventory.fluid.FluidType;
import com.hbm.inventory.fluid.Fluids;
import com.hbm.items.ItemEnums.EnumPlantType;
import com.hbm.items.ModItems;
import com.hbm.potion.HbmPotion;
import com.makentmgreatagain.brew.BrewData.BrewEffect;
import com.makentmgreatagain.init.ModFluids;
import com.makentmgreatagain.init.ModTarkovFood;

import net.minecraft.init.Blocks;
import net.minecraft.init.Items;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.potion.Potion;

/**
 * 工业酿造机：风味自由协同加成 + 10 款隐藏传奇特调配方。
 *
 * <p>设计原则：绝不限制玩家自由混搭，任何组合都能酿出合理成品；
 * 当玩家自由探索出经典搭配或隐藏传奇组合时，额外赋予专属传奇酒名、高分奖励、风味词条与特色效果！</p>
 */
public final class BrewLegendary {

	private BrewLegendary() {}

	public static void applySynergiesAndLegends(FluidType baseFluid, ItemStack[] ingredients, ItemStack catalyst, BrewData out) {
		// ---- 1. 自由混搭风味协同（鼓励多维度自由创意搭配）----
		boolean hasSweet = hasAnyItem(ingredients, Items.sugar, ModTarkovFood.get("pack_sugar"), ModTarkovFood.get("can_condensed_milk"), Items.milk_bucket, ModItems.cotton_candy);
		boolean hasCocoa = hasItemMeta(ingredients, Items.dye, 3) || hasAnyItem(ingredients, ModTarkovFood.get("bar_alyonka"));
		boolean hasIce = hasAnyItem(ingredients, Items.snowball, Item.getItemFromBlock(Blocks.ice), Item.getItemFromBlock(Blocks.packed_ice))
				|| out.agingMode == BrewData.AGING_CRYO;
		boolean hasSalt = hasAnyItem(ingredients, com.makentmgreatagain.init.ModItems.powder_salt);
		boolean hasFruit = hasAnyItem(ingredients, Items.apple, Items.golden_apple, Items.melon, ModItems.lemon) || isFluid(baseFluid, ModFluids.FRUIT_MUST);
		boolean hasCoffee = hasAnyItem(ingredients, ModItems.coffee, ModItems.coffee_radium) || baseFluid == Fluids.MUG || baseFluid == Fluids.MUG_HOT;
		boolean hasOakOrCharcoal = hasAnyItem(ingredients, Item.getItemFromBlock(Blocks.log), Item.getItemFromBlock(Blocks.planks))
				|| hasItemMeta(ingredients, Items.coal, 1)
				|| BrewRegistry.isNaturalAgingWood(catalyst);

		Item flowerItem = ModBlocks.plant_flower != null ? Item.getItemFromBlock(ModBlocks.plant_flower) : null;
		Item tallItem = ModBlocks.plant_tall != null ? Item.getItemFromBlock(ModBlocks.plant_tall) : null;
		Item mushItem = ModBlocks.mush != null ? Item.getItemFromBlock(ModBlocks.mush) : null;
		boolean hasWeed = hasItemMeta(ingredients, flowerItem, EnumFlowerType.WEED.ordinal())
				|| hasItemMeta(ingredients, tallItem, EnumTallFlower.WEED.ordinal());
		boolean hasTobacco = hasItemMeta(ingredients, flowerItem, EnumFlowerType.TOBACCO.ordinal())
				|| hasItemMeta(ingredients, ModItems.plant_item, EnumPlantType.TOBACCO.ordinal())
				|| hasAnyItem(ingredients, ModItems.cigarette);
		boolean hasFoxglove = hasItemMeta(ingredients, flowerItem, EnumFlowerType.FOXGLOVE.ordinal());
		boolean hasNightshade = hasItemMeta(ingredients, flowerItem, EnumFlowerType.NIGHTSHADE.ordinal());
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

		// ---- 2. 10 款隐藏传奇秘酿（满足条件即升格为传说名酒！）----

		// 传奇 1：切尔诺贝利之泪（重水基底 + 钴/铀料 + 伽马速陈 + 核子特调）
		if((baseFluid == Fluids.HEAVYWATER || baseFluid == Fluids.HEAVYWATER_HOT)
				&& hasAnyItem(ingredients, ModItems.powder_cobalt, ModItems.powder_uranium, ModItems.powder_plutonium)
				&& (out.agingMode == BrewData.AGING_GAMMA || out.agingMode == BrewData.AGING_OVERDOSE)
				&& out.routeId == BrewData.ROUTE_NUCLEAR) {
			applyLegend(out, "切尔诺贝利之泪", 0x2CE6FF, 0x38F2FF, 18.0F, true, false, "冰蓝绝唱", "电离悲歌");
			out.cleanseRad = Math.max(out.cleanseRad, 35.0F);
			addOrUpgradeEffect(out, Potion.nightVision.id, 20 * 240, 0);
			addOrUpgradeEffect(out, Potion.damageBoost.id, 20 * 180, 1);
			if(HbmPotion.radx != null) addOrUpgradeEffect(out, HbmPotion.radx.id, 20 * 240, 0);
			return;
		}

		// 传奇 2：量子香槟（核子糖浆或乙醇 + 量子/星耀核子可乐 + 糖/萤石）
		if((isFluid(baseFluid, ModFluids.NUKA_SYRUP) || baseFluid == Fluids.ETHANOL)
				&& hasAnyItem(ingredients, ModItems.bottle_quantum, ModItems.bottle_sparkle)
				&& (hasSweet || hasAnyItem(ingredients, Items.glowstone_dust))) {
			applyLegend(out, "量子香槟", 0x33EBFF, 0x66F5FF, 18.0F, true, false, "星耀气泡", "量子微醺");
			out.xpBonus = Math.max(out.xpBonus, 45);
			addOrUpgradeEffect(out, Potion.moveSpeed.id, 20 * 240, 1);
			addOrUpgradeEffect(out, Potion.digSpeed.id, 20 * 240, 1);
			return;
		}

		// 传奇 3：野火生命之水（野火基底或野火碎片 + 烈焰粉 + 高温精馏）
		if((baseFluid == Fluids.BALEFIRE || hasAnyItem(ingredients, ModItems.egg_balefire_shard))
				&& hasAnyItem(ingredients, Items.blaze_powder, Items.magma_cream)
				&& out.routeId == BrewData.ROUTE_DISTILL) {
			applyLegend(out, "野火生命之水", 0x6CFF38, 0x99FF55, 20.0F, true, true, "绿焰生命水", "96度烈魂");
			out.abv = Math.max(out.abv, 96.0F);
			addOrUpgradeEffect(out, Potion.fireResistance.id, 20 * 300, 0);
			addOrUpgradeEffect(out, Potion.damageBoost.id, 20 * 180, 2);
			return;
		}

		// 传奇 4：曼巴特调 · 24号（任意基底 + 耐摔合金锭/粒 + 咖啡或核子可乐）
		if(hasAnyItem(ingredients, com.makentmgreatagain.init.ModItems.ingot_helicopter, com.makentmgreatagain.init.ModItems.nugget_helicopter)
				&& (hasCoffee || hasAnyItem(ingredients, ModItems.bottle_nuka, ModItems.bottle_quantum))) {
			applyLegend(out, "曼巴特调 · 24号", 0x8D38FF, 0xFFD24D, 22.0F, true, false, "紫金荣光", "曼巴精神");
			out.xpBonus = Math.max(out.xpBonus, 24);
			addOrUpgradeEffect(out, Potion.jump.id, 20 * 240, 2);
			addOrUpgradeEffect(out, Potion.moveSpeed.id, 20 * 240, 1);
			addOrUpgradeEffect(out, Potion.resistance.id, 20 * 180, 1);
			return;
		}

		// 传奇 5：波尔多百年红酒（果酒原醪 + 苹果/金苹果 + 橡木自然深陈 + 低温精酿）
		if(isFluid(baseFluid, ModFluids.FRUIT_MUST)
				&& hasAnyItem(ingredients, Items.apple, Items.golden_apple)
				&& hasOakOrCharcoal && out.agingMode == BrewData.AGING_NATURAL
				&& out.routeId == BrewData.ROUTE_CRAFT) {
			applyLegend(out, "波尔多传世红酒", 0x7A1128, 0xFFD24D, 18.0F, false, false, "红宝石挂杯", "庄园橡木");
			out.residualRad = 0.0F;
			addOrUpgradeEffect(out, Potion.regeneration.id, 20 * 120, 1);
			addOrUpgradeEffect(out, Potion.resistance.id, 20 * 240, 0);
			return;
		}

		// 传奇 6：高地单麦威士忌（麦芽汁 + 小麦/面包 + 橡木/木炭 + 高温精馏）
		if(isFluid(baseFluid, ModFluids.MALT_WORT)
				&& hasAnyItem(ingredients, Items.wheat, Items.bread, ModTarkovFood.get("bread_baguette"))
				&& hasOakOrCharcoal && out.routeId == BrewData.ROUTE_DISTILL) {
			applyLegend(out, "高地单麦威士忌", 0xC97622, 0xE6B84C, 17.0F, false, false, "泥煤烟熏", "单桶麦芽");
			addOrUpgradeEffect(out, Potion.damageBoost.id, 20 * 180, 1);
			addOrUpgradeEffect(out, Potion.resistance.id, 20 * 180, 0);
			return;
		}

		// 传奇 7：废土战地圣水（抗辐宁 + 金苹果/幽灵泪 + 药理萃取）
		if(hasAnyItem(ingredients, ModItems.radaway)
				&& hasAnyItem(ingredients, Items.golden_apple, Items.ghast_tear)
				&& out.routeId == BrewData.ROUTE_PHARMA) {
			applyLegend(out, "废土战地圣水", 0xFFB84D, 0xFFE680, 18.0F, false, false, "战地灵药", "清辐回春");
			out.cleanseRad = Math.max(out.cleanseRad, 150.0F);
			out.residualRad = 0.0F;
			addOrUpgradeEffect(out, Potion.regeneration.id, 20 * 150, 1);
			if(HbmPotion.radx != null) addOrUpgradeEffect(out, HbmPotion.radx.id, 20 * 300, 0);
			return;
		}

		// 传奇 8：异星暮光甘露（异星发酵液 + X晶体 + 经验液/地狱疣/末影珍珠）
		if(isFluid(baseFluid, ModFluids.XEN_NECTAR)
				&& hasAnyItem(ingredients, com.makentmgreatagain.init.ModItems.crystal_xen, com.makentmgreatagain.init.ModItems.crystal_xen_unstable)) {
			applyLegend(out, "异星暮光甘露", 0x7A5CFF, 0xC77DFF, 20.0F, true, false, "异界极光", "星尘回甘");
			out.xpBonus = Math.max(out.xpBonus, 120);
			addOrUpgradeEffect(out, Potion.nightVision.id, 20 * 300, 0);
			addOrUpgradeEffect(out, Potion.digSpeed.id, 20 * 240, 1);
			addOrUpgradeEffect(out, Potion.jump.id, 20 * 240, 1);
			return;
		}

		// 传奇 9：诺文斯克月光私酒（乙醇/水 + 土豆 + 糖/方糖 + 木炭 + 高温精馏）
		if((baseFluid == Fluids.ETHANOL || baseFluid == Fluids.WATER)
				&& hasAnyItem(ingredients, Items.potato, Items.baked_potato)
				&& hasSweet && hasOakOrCharcoal
				&& out.routeId == BrewData.ROUTE_DISTILL) {
			applyLegend(out, "诺文斯克月光私酒", 0xE6F4FA, 0xB8E2F2, 16.0F, false, true, "六次精馏", "藏身处私酿");
			out.abv = 79.0F;
			addOrUpgradeEffect(out, Potion.damageBoost.id, 20 * 180, 1);
			addOrUpgradeEffect(out, Potion.resistance.id, 20 * 180, 0);
			return;
		}

		// 传奇 10（经典可查）：古法百草陶瓮酒（毛地黄/草药膏 + 石桶/黑曜石窖藏 + 药理萃取）
		if((hasFoxglove || hasAnyItem(ingredients, ModItems.pill_herbal))
				&& hasStoneVessel
				&& out.routeId == BrewData.ROUTE_PHARMA) {
			applyLegend(out, "古法百草陶瓮酒", 0x5FB86A, 0xD4B56A, 17.0F, false, false, "石瓮百草", "强心回春");
			out.residualRad = 0.0F;
			out.cleanseRad = Math.max(out.cleanseRad, 60.0F);
			addOrUpgradeEffect(out, Potion.regeneration.id, 20 * 210, 1);
			addOrUpgradeEffect(out, Potion.resistance.id, 20 * 240, 0);
			return;
		}

		// 传奇 11（经典可查）：镉柳净辐青酿（富镉芥子柳 + 铅盾桶或抗辐宁）
		if(hasMustardWillow && (hasLeadVessel || hasAnyItem(ingredients, ModItems.radaway, ModItems.radx))) {
			applyLegend(out, "镉柳净辐青酿", 0x3AC29E, 0x80F2D4, 17.0F, false, false, "富镉柳韵", "铅盾清辐");
			out.residualRad = 0.0F;
			out.cleanseRad = Math.max(out.cleanseRad, 120.0F);
			if(HbmPotion.radx != null) addOrUpgradeEffect(out, HbmPotion.radx.id, 20 * 360, 0);
			addOrUpgradeEffect(out, Potion.resistance.id, 20 * 240, 1);
			return;
		}

		// 传奇 12（隐藏彩蛋）：翡翠飞叶苦艾酒（大麻 + 颠茄 + 石桶/冰窖 + 药理萃取）
		if(hasWeed && hasNightshade
				&& (hasStoneVessel || out.agingMode == BrewData.AGING_CRYO)
				&& out.routeId == BrewData.ROUTE_PHARMA) {
			applyLegend(out, "翡翠飞叶苦艾酒", 0x38D96C, 0xA8FF78, 20.0F, true, false, "绿精灵", "飘逸隐踪");
			out.abv = Math.max(out.abv, 68.0F);
			addOrUpgradeEffect(out, Potion.invisibility.id, 20 * 240, 0);
			addOrUpgradeEffect(out, Potion.nightVision.id, 20 * 240, 0);
			addOrUpgradeEffect(out, Potion.jump.id, 20 * 240, 1);
			addOrUpgradeEffect(out, Potion.resistance.id, 20 * 240, 1);
			return;
		}

		// 传奇 13（隐藏彩蛋）：废土烟枪重泥煤（烟草/烟叶/香烟 + 发光真菌 + 木桶陈酿 + 高温精馏）
		if(hasTobacco && hasGlowMush && hasOakOrCharcoal && out.routeId == BrewData.ROUTE_DISTILL) {
			applyLegend(out, "废土烟枪重泥煤", 0x8F5A24, 0x62FF7A, 19.0F, true, true, "焦烟核菌", "老兵烈魂");
			out.abv = Math.max(out.abv, 64.0F);
			addOrUpgradeEffect(out, Potion.damageBoost.id, 20 * 240, 1);
			addOrUpgradeEffect(out, Potion.resistance.id, 20 * 240, 1);
			addOrUpgradeEffect(out, Potion.nightVision.id, 20 * 240, 0);
			return;
		}

		// 传奇 14（隐藏彩蛋）：切伦科夫临界鸡尾酒（任意基底 + 辐照过载变异 + 核子特调）
		if(out.agingMode == BrewData.AGING_OVERDOSE && out.routeId == BrewData.ROUTE_NUCLEAR) {
			applyLegend(out, "切伦科夫临界鸡尾酒", 0x1CC8FF, 0x5CF2FF, 16.0F, true, true, "临界蓝闪", "狂暴超频");
			addOrUpgradeEffect(out, Potion.damageBoost.id, 20 * 180, 2);
			addOrUpgradeEffect(out, Potion.moveSpeed.id, 20 * 180, 1);
			addOrUpgradeEffect(out, Potion.resistance.id, 20 * 180, 1);
		}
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
			float scoreAdd, boolean cherenkov, boolean ignite, String tag1, String tag2) {
		out.autoName = name;
		out.color = color;
		out.cherenkovGlow = cherenkov;
		if(ignite) out.igniteBurp = true;
		// 传奇加成保留较大随机起伏空间（避免传奇酒也无脑 S+，约 72 ~ 100，高配好发挥才登顶 S+）
		float scaledAdd = Math.min(7.5F, scoreAdd * 0.38F);
		out.score = Math.max(72.0F, Math.min(100.0F, Math.round((out.score + scaledAdd) * 10.0F) / 10.0F));
		out.sealColor = sealColor;
		out.flavorTags.clear();
		out.flavorTags.add("★ 传说秘酿");
		if(tag1 != null) out.flavorTags.add(tag1);
		if(tag2 != null) out.flavorTags.add(tag2);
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
