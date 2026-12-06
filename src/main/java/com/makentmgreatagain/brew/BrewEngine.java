package com.makentmgreatagain.brew;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;

import com.hbm.inventory.fluid.FluidType;
import com.hbm.inventory.fluid.Fluids;
import com.makentmgreatagain.brew.BrewData.BrewEffect;
import com.makentmgreatagain.brew.BrewRegistry.FluidProfile;
import com.makentmgreatagain.brew.BrewRegistry.IngredientProfile;
import com.makentmgreatagain.items.ItemIndustrialBottle;

import net.minecraft.item.ItemStack;
import net.minecraft.potion.Potion;

/**
 * 工业酿造机核心配方、风味、辐射催陈与品酒评分计算引擎（纯逻辑无副作用，支持实时预览与最终结算）。
 */
public final class BrewEngine {

	private BrewEngine() {}

	/** 各酿造路线的最佳控温区间（°C）：{最低最佳, 最高最佳, 焦糊阈值}。 */
	public static double[] getRouteTempWindow(int routeId) {
		switch(routeId) {
		case BrewData.ROUTE_DISTILL: return new double[] { 95.0D, 125.0D, 145.0D };
		case BrewData.ROUTE_PHARMA:  return new double[] { 80.0D, 105.0D, 130.0D };
		case BrewData.ROUTE_NUCLEAR: return new double[] { 110.0D, 150.0D, 172.0D };
		default:                     return new double[] { 65.0D, 85.0D, 115.0D };
		}
	}

	/** 基础酿造耗时（ticks，再次放慢一倍），受 4 挡陈酿旋钮影响：0=即酿(16~22s), 1=轻陈, 2=标准, 3=深度(52~72s)。 */
	public static int getBrewDurationTicks(int routeId, int agingTier) {
		int base;
		switch(routeId) {
		case BrewData.ROUTE_DISTILL: base = 360; break;
		case BrewData.ROUTE_PHARMA:  base = 400; break;
		case BrewData.ROUTE_NUCLEAR: base = 440; break;
		default:                     base = 320; break;
		}
		switch(agingTier) {
		case 1: return (int) (base * 1.55D);
		case 2: return (int) (base * 2.35D);
		case 3: return (int) (base * 3.30D);
		default: return base;
		}
	}

	/** 确定性预览入口（供 GUI 实时属性水滴格与 NEI 展示使用，无随机闪烁）。 */
	public static BrewData evaluate(FluidType baseFluid, ItemStack[] ingredients, ItemStack catalyst,
			int routeId, double avgTempC, double maxTempC, int agingTier,
			String customName, String brewerName, int batchNumber, long worldDay) {
		return evaluate(baseFluid, ingredients, catalyst, routeId, avgTempC, maxTempC, agingTier,
				customName, brewerName, batchNumber, worldDay, null);
	}

	/**
	 * 根据基底流体、最多 3 个配料槽、陈酿/器皿槽、路线、温控表现、陈酿挡位生成完整成品酒数据。
	 * 当传入非空 {@code rand}（实际成瓶结算）时，会叠加真实的批次发酵随机波动（风味、度数、年份与品酒评分）。
	 */
	public static BrewData evaluate(FluidType baseFluid, ItemStack[] ingredients, ItemStack catalyst,
			int routeId, double avgTempC, double maxTempC, int agingTier,
			String customName, String brewerName, int batchNumber, long worldDay, Random rand) {

		BrewRegistry.init();
		FluidProfile fp = BrewRegistry.resolveFluid(baseFluid != null ? baseFluid : Fluids.WATER);

		List<IngredientProfile> ingList = new ArrayList<IngredientProfile>(3);
		List<ItemStack> ingStacks = new ArrayList<ItemStack>(3);
		List<Float> ingWeights = new ArrayList<Float>(3);
		Map<String, Integer> seenCounts = new HashMap<String, Integer>(4);
		int duplicateCount = 0;
		int blendedBottleCount = 0;
		int maxChildDepth = -1;

		if(ingredients != null) {
			for(int i = 0; i < ingredients.length; i++) {
				ItemStack st = ingredients[i];
				IngredientProfile ip = BrewRegistry.resolveIngredient(st);
				if(ip != null) {
					boolean isFilledBottle = ItemIndustrialBottle.isFilled(st);
					String sig = isFilledBottle
							? ("BOTTLE#" + i)
							: (net.minecraft.item.Item.getIdFromItem(st.getItem()) + ":" + st.getItemDamage());
					Integer prev = seenCounts.get(sig);
					int occ = prev == null ? 1 : (prev.intValue() + 1);
					seenCounts.put(sig, Integer.valueOf(occ));
					float w = occ == 1 ? 1.0F : (occ == 2 ? 0.50F : 0.25F);
					if(occ > 1) duplicateCount++;
					if(isFilledBottle) {
						blendedBottleCount++;
						BrewData child = BrewData.fromStack(st);
						int cd = child != null ? child.blendDepth : 0;
						if(cd > maxChildDepth) maxChildDepth = cd;
					}
					ingList.add(ip);
					ingStacks.add(st);
					ingWeights.add(Float.valueOf(w));
				}
			}
		}
		int distinctCount = seenCounts.size();

		BrewData out = new BrewData();
		out.customName = customName != null ? customName.trim() : "";
		out.brewerName = (brewerName != null && brewerName.length() > 0) ? brewerName : "工业自动线";
		out.batchNumber = Math.max(1, batchNumber);
		out.brewDay = Math.max(1L, worldDay);
		out.routeId = Math.max(0, Math.min(3, routeId));
		out.blendDepth = blendedBottleCount > 0 ? (maxChildDepth + 1) : 0;

		// ---- 1. 颜色混合、四维风味、酒精度、基础和谐度（同原料重复投入边际递减，鼓励多元搭配）----
		double rSum = ((fp.color >> 16) & 0xFF) * 1.6D;
		double gSum = ((fp.color >> 8) & 0xFF) * 1.6D;
		double bSum = (fp.color & 0xFF) * 1.6D;
		double cWeight = 1.6D;

		float abv = fp.baseAbv;
		// 严格控制静态工艺基准分，避免多原料叠加后静态分直接破百导致 S+ 满地跑
		float harmony = 28.0F + fp.harmonyBase * 0.55F;
		if(fp.fermentedSource) harmony += 2.5F;

		int sweet = fp.sweet;
		int sour = fp.sour;
		int bitter = fp.bitter;
		int spicy = fp.spicy;
		float rad = fp.radAdd;
		float cleanse = fp.cleanseRad;
		int xp = fp.xpBonus;
		boolean cherenkov = fp.cherenkov;
		boolean igniteBurp = false;

		int grainCount = 0, fruitCount = 0, herbCount = 0, woodCount = 0, nucCount = 0, toxicCount = 0;
		Set<String> tags = new LinkedHashSet<String>();
		if(fp.tag != null && fp.tag.length() > 0) tags.add(fp.tag);

		Map<Integer, BrewEffect> effectMap = new LinkedHashMap<Integer, BrewEffect>();
		if(fp.potionId >= 0) {
			mergeEffect(effectMap, fp.potionId, fp.potionDur, fp.potionAmp);
		}
		List<BrewEffect> fluidExtras = BrewRegistry.extractFluidExtraEffects(baseFluid != null ? baseFluid : Fluids.WATER);
		for(int i = 0; i < fluidExtras.size(); i++) {
			BrewEffect fe = fluidExtras.get(i);
			mergeEffect(effectMap, fe.potionId, fe.durationTicks, fe.amplifier);
		}
		if(baseFluid != null && (baseFluid.temperature >= 300
				|| baseFluid.hasTrait(com.hbm.inventory.fluid.trait.FT_Combustible.class))) {
			igniteBurp = true;
		}
		// 基底流体赋予的特有非药水机制
		if(baseFluid == Fluids.ENDERJUICE) {
			out.specialTrait = BrewData.TRAIT_PHASE_BLINK;
		} else if(baseFluid == Fluids.LAVA || baseFluid == Fluids.BALEFIRE || baseFluid == Fluids.NITAN
				|| (baseFluid != null && baseFluid.temperature >= 300)) {
			out.specialTrait = BrewData.TRAIT_THERMAL_SHOCK;
		}
		if(baseFluid == Fluids.SALIENT || baseFluid == Fluids.MUG || baseFluid == Fluids.MUG_HOT) {
			out.antiDizzy = true;
		}
		if(baseFluid != null && baseFluid.temperature <= -50) {
			out.extinguishFire = true;
		}

		for(int i = 0; i < ingList.size(); i++) {
			IngredientProfile ip = ingList.get(i);
			ItemStack st = ingStacks.get(i);
			float w = ingWeights.get(i).floatValue();

			rSum += ((ip.color >> 16) & 0xFF) * w;
			gSum += ((ip.color >> 8) & 0xFF) * w;
			bSum += (ip.color & 0xFF) * w;
			cWeight += w;

			abv += ip.abvDelta * w;
			if(w >= 0.99F) {
				harmony += ip.harmonyDelta * 0.52F;
			} else if(w <= 0.30F) {
				harmony -= 3.0F;
			}
			// 汇总每一种原料的特有非药水属性（确保如超级消辐宁+铅苹果全部属性叠加不丢失）
			BrewRegistry.applyItemSpecialAttributes(st, out);
			sweet += Math.round(ip.sweet * w);
			sour += Math.round(ip.sour * w);
			bitter += Math.round(ip.bitter * w);
			spicy += Math.round(ip.spicy * w);
			rad += ip.radAdd * w;
			cleanse += ip.cleanseRad * w;
			xp += Math.round(ip.xpBonus * w);
			if(ip.cherenkov) cherenkov = true;
			if(ip.igniteBurp) igniteBurp = true;
			if(ip.tag != null && ip.tag.length() > 0) tags.add(ip.tag);

			if(ip.potionId >= 0) {
				int scaledDur = Math.max(200, Math.round(ip.potionDur * (w >= 0.99F ? 1.0F : 0.45F)));
				mergeEffect(effectMap, ip.potionId, scaledDur, ip.potionAmp);
			}
			// 若投入的是已酿好的成品酒瓶：从该瓶已有药效中选取严格超过一半（N/2 + 1）继续叠加！
			if(ItemIndustrialBottle.isFilled(st)) {
				BrewData child = BrewData.fromStack(st);
				if(child != null && !child.effects.isEmpty()) {
					int n = child.effects.size();
					int keep = Math.min(n, (n / 2) + 1);
					List<BrewEffect> pool = new ArrayList<BrewEffect>(child.effects);
					if(rand != null && pool.size() > 1) {
						Collections.shuffle(pool, rand);
					}
					for(int k = 0; k < keep; k++) {
						BrewEffect ce = pool.get(k);
						mergeEffect(effectMap, ce.potionId, ce.durationTicks, ce.amplifier);
					}
				}
			} else if(w >= 0.99F) {
				// 仅对首次投入的独特原料抽取其额外联动药效（含原版药水全效果与方块/机器拆解效果）
				List<BrewEffect> extras = BrewRegistry.extractExtraEffects(st);
				for(int k = 0; k < extras.size(); k++) {
					BrewEffect ex = extras.get(k);
					mergeEffect(effectMap, ex.potionId, ex.durationTicks, ex.amplifier);
				}
			}

			if(w >= 0.99F) {
				switch(ip.category) {
				case BrewRegistry.CAT_GRAIN:   grainCount++; break;
				case BrewRegistry.CAT_FRUIT:   fruitCount++; break;
				case BrewRegistry.CAT_HERB:    herbCount++; break;
				case BrewRegistry.CAT_WOOD:    woodCount++; break;
				case BrewRegistry.CAT_NUCLEAR: nucCount++; break;
				case BrewRegistry.CAT_TOXIC:   toxicCount++; break;
				default: break;
				}
			}
		}

		// ---- 2. 路线工艺变换（4 条路线各具特色！）----
		float effectDurMult = 1.0F;
		int effectAmpBonus = 0;
		switch(out.routeId) {
		case BrewData.ROUTE_CRAFT:
			abv = abv * 0.55F + 3.0F;
			if(grainCount + fruitCount >= 2) harmony += 7.0F;
			if(nucCount > 0) harmony -= nucCount * 4.0F;
			effectDurMult = 1.20F;
			out.restoreFood = Math.max(out.restoreFood, 3 + grainCount + fruitCount);
			break;
		case BrewData.ROUTE_DISTILL:
			abv = abv * 1.48F + 16.0F;
			spicy += 16;
			if(grainCount > 0 || fp.fermentedSource) harmony += 8.0F;
			if(woodCount > 0) harmony += 5.0F;
			effectDurMult = 0.85F;
			effectAmpBonus = 1;
			break;
		case BrewData.ROUTE_PHARMA:
			abv = abv * 0.72F + 5.0F;
			bitter += 10;
			if(herbCount >= 1) {
				harmony += 8.0F + herbCount * 2.5F;
				out.antiDizzy = true;
			}
			if(fp.fermentedSource) harmony += 4.0F;
			out.instantHeal = Math.max(out.instantHeal, 2.5F + herbCount * 1.5F);
			effectDurMult = 1.75F;
			effectAmpBonus = (herbCount >= 2 ? 1 : 0);
			break;
		case BrewData.ROUTE_NUCLEAR:
			abv = abv * 1.15F + 10.0F;
			spicy += 12;
			xp += 18 + nucCount * 14;
			if(nucCount > 0 || fp.cherenkov) {
				// 核子特调路线将硬核核料转为高分协同加成！
				harmony += 10.0F + nucCount * 5.0F;
				cherenkov = true;
			} else if(toxicCount > 0) {
				harmony += 4.0F;
			} else {
				harmony -= 3.0F; // 普通原料走核子线略显平淡
			}
			effectDurMult = 1.35F;
			effectAmpBonus = 1;
			break;
		default:
			break;
		}

		// 多元原料搭配奖励，单一重复原料略减分
		if(distinctCount >= 2) harmony += 4.5F;
		if(distinctCount >= 3) harmony += 4.0F;
		if(duplicateCount >= 2) tags.add("风味单一");
		if(ingList.isEmpty()) harmony -= 12.0F;

		// ---- 3. 温控精度评分（最佳温区满分，偏冷欠熟，过热焦糊）----
		double[] win = getRouteTempWindow(out.routeId);
		float tempScore;
		boolean scorched = maxTempC >= win[2];
		if(avgTempC >= win[0] && avgTempC <= win[1]) {
			tempScore = 13.0F;
		} else if(avgTempC < win[0]) {
			double diff = win[0] - avgTempC;
			tempScore = (float) Math.max(-12.0D, 13.0D - diff * 0.45D);
			if(diff > 18.0D) tags.add("欠熟微生");
		} else {
			double diff = avgTempC - win[1];
			tempScore = (float) Math.max(-18.0D, 13.0D - diff * 0.55D);
		}
		if(scorched) {
			tempScore -= 10.0F;
			bitter += 24;
			tags.add("焦糊杂味");
		}

		// ---- 4. 陈酿器皿与独特酿造法（木桶 / 石桶&黑曜石瓮 / 铜釜 / 铅盾桶 / 冰窖冷萃 / 伽马速陈）----
		float catalystRad = BrewRegistry.getCatalystRadiation(catalyst);
		int vesselType = BrewRegistry.getVesselType(catalyst);
		boolean hasNaturalWood = (vesselType == BrewRegistry.VESSEL_WOOD) || woodCount > 0;
		float agingFactor = agingTier <= 0 ? 0.35F : (agingTier == 1 ? 0.75F : (agingTier == 2 ? 1.25F : 2.10F));
		float agingBonus = 0.0F;

		if(catalystRad > 0.05F && agingTier > 0) {
			float dose = catalystRad * agingFactor;
			if(dose <= 90.0F) {
				out.agingMode = BrewData.AGING_GAMMA;
				// 黄金辐照剂量（1 ~ 90）：催出 12 ~ 100 年珍藏，大幅提分并赋予电离回甘
				double norm = Math.min(1.0D, Math.log1p(dose) / Math.log1p(90.0D));
				out.agingYears = Math.max(10, (int) Math.round(10.0D + 90.0D * norm));
				agingBonus = (float) (8.0D + 11.0D * norm);
				rad += Math.max(0.15F, dose * 0.045F);
				cherenkov = true;
				effectDurMult *= (1.0F + 0.55F * (float) norm);
				tags.add("电离回甘");
				// 向切伦科夫冰蓝微调液色
				rSum += 45.0D; gSum += 205.0D; bSum += 255.0D; cWeight += 0.9D;
			} else {
				// 辐照过载变异！年份直冲半衰期刻度，狂暴高阶增益 + 显著辐射风险
				out.agingMode = BrewData.AGING_OVERDOSE;
				out.agingYears = Math.min(999, 120 + (int) Math.min(879.0F, dose * 0.6F));
				agingBonus = (out.routeId == BrewData.ROUTE_NUCLEAR) ? 14.0F : -6.0F;
				rad += Math.min(180.0F, 8.0F + dose * 0.16F);
				cherenkov = true;
				effectDurMult *= 1.8F;
				effectAmpBonus += 1;
				tags.add("半衰期变异");
				mergeEffect(effectMap, Potion.damageBoost.id, 1800, 2);
				mergeEffect(effectMap, Potion.moveSpeed.id, 1800, 1);
				rSum += 35.0D; gSum += 255.0D; bSum += 235.0D; cWeight += 1.4D;
			}
		} else if(vesselType == BrewRegistry.VESSEL_STONE || vesselType == BrewRegistry.VESSEL_OBSIDIAN) {
			// 石桶 / 陶瓮 / 黑曜石玄武地窖：大幅柔化杂味与辛辣，显著延长草药/药酒增益时间
			boolean obsidian = (vesselType == BrewRegistry.VESSEL_OBSIDIAN);
			out.agingMode = BrewData.AGING_STONE;
			int baseY = agingTier == 0 ? 2 : (agingTier == 1 ? 5 : (agingTier == 2 ? 12 : 20));
			out.agingYears = baseY + (obsidian ? 5 : 2);
			float baseBonus = agingTier == 0 ? 4.0F : (agingTier == 1 ? 8.0F : (agingTier == 2 ? 13.0F : 17.0F));
			agingBonus = baseBonus + (obsidian ? 3.5F : 1.5F)
					+ (out.routeId == BrewData.ROUTE_PHARMA || out.routeId == BrewData.ROUTE_CRAFT ? 3.0F : 0.0F);
			spicy = Math.max(0, spicy - 10);
			bitter = Math.max(0, bitter - 6);
			effectDurMult *= (1.22F + 0.12F * agingTier);
			tags.add(obsidian ? "玄武地窖" : "石桶窖香");
		} else if(vesselType == BrewRegistry.VESSEL_COPPER) {
			// 铜釜脱硫精陈：消除苦涩异味与杂酸，高温精馏/麦芽酒大幅提分
			out.agingMode = BrewData.AGING_COPPER;
			out.agingYears = agingTier == 0 ? 1 : (agingTier == 1 ? 3 : (agingTier == 2 ? 7 : 12));
			float baseBonus = agingTier == 0 ? 3.5F : (agingTier == 1 ? 7.5F : (agingTier == 2 ? 12.0F : 16.0F));
			agingBonus = baseBonus + (out.routeId == BrewData.ROUTE_DISTILL ? 5.0F : 1.5F);
			bitter = Math.max(0, bitter - 14);
			sour = Math.max(0, sour - 6);
			abv += 3.0F;
			effectDurMult *= (1.08F + 0.08F * agingTier);
			tags.add("铜釜脱硫");
		} else if(vesselType == BrewRegistry.VESSEL_LEAD) {
			// 铅盾 / 工业金属桶屏蔽净酿：大幅吸收成品残留辐射，并转化为清辐/抗辐效能！
			out.agingMode = BrewData.AGING_LEAD;
			out.agingYears = agingTier == 0 ? 1 : (agingTier == 1 ? 4 : (agingTier == 2 ? 9 : 15));
			float baseBonus = agingTier == 0 ? 3.0F : (agingTier == 1 ? 7.0F : (agingTier == 2 ? 11.0F : 15.0F));
			agingBonus = baseBonus + (rad > 0.5F ? 5.0F : 2.0F);
			float absorbed = rad * 0.65F;
			rad = Math.max(0.0F, rad - absorbed);
			cleanse += 15.0F + absorbed * 1.5F;
			mergeEffect(effectMap, Potion.resistance.id, 1800 + agingTier * 400, 0);
			tags.add("铅盾净酿");
		} else if(vesselType == BrewRegistry.VESSEL_CRYO) {
			// 冰窖 / 液氧桶冷萃：极致冰爽压辣，提甜解腻，附带抗火/迅捷感
			out.agingMode = BrewData.AGING_CRYO;
			out.agingYears = agingTier == 0 ? 1 : (agingTier == 1 ? 2 : (agingTier == 2 ? 5 : 9));
			float baseBonus = agingTier == 0 ? 3.5F : (agingTier == 1 ? 7.5F : (agingTier == 2 ? 11.5F : 15.0F));
			agingBonus = baseBonus + (spicy >= 20 ? 4.0F : 1.5F);
			spicy = Math.max(0, spicy - 16);
			sweet += 8;
			sour += 4;
			mergeEffect(effectMap, Potion.fireResistance.id, 1600 + agingTier * 400, 0);
			rSum += 165.0D; gSum += 225.0D; bSum += 255.0D; cWeight += 0.6D;
			tags.add("冰窖冷萃");
		} else if(agingTier > 0 || hasNaturalWood) {
			out.agingMode = BrewData.AGING_NATURAL;
			int baseY = agingTier == 0 ? 1 : (agingTier == 1 ? 3 : (agingTier == 2 ? 8 : 15));
			out.agingYears = baseY + (hasNaturalWood ? 3 : 0);
			float baseBonus = agingTier == 0 ? 2.0F : (agingTier == 1 ? 6.0F : (agingTier == 2 ? 10.0F : 14.0F));
			agingBonus = baseBonus + (hasNaturalWood ? 4.0F : 0.0F);
			if(hasNaturalWood) {
				spicy = Math.max(0, spicy - 6);
				tags.add("橡木醇香");
			} else {
				tags.add("静置醇熟");
			}
			effectDurMult *= (1.0F + 0.10F * agingTier);
		} else {
			out.agingMode = BrewData.AGING_NONE;
			out.agingYears = 0;
			agingBonus = 0.0F;
		}

		// 器皿衍生的特有非药水属性与专属主动机制（6 种器皿各自鲜明区分）
		if(out.agingMode == BrewData.AGING_LEAD) {
			out.antiDizzy = true;
			if(out.specialTrait == BrewData.TRAIT_NONE) out.specialTrait = BrewData.TRAIT_IRON_STOMACH;
		} else if(out.agingMode == BrewData.AGING_CRYO) {
			out.extinguishFire = true;
			if(out.specialTrait == BrewData.TRAIT_NONE) out.specialTrait = BrewData.TRAIT_CRYO_NOVA;
		} else if(out.agingMode == BrewData.AGING_COPPER) {
			if(out.specialTrait == BrewData.TRAIT_NONE) out.specialTrait = BrewData.TRAIT_MAGNET_SIPHON;
		} else if(out.agingMode == BrewData.AGING_GAMMA || out.agingMode == BrewData.AGING_OVERDOSE) {
			if(out.specialTrait == BrewData.TRAIT_NONE) out.specialTrait = BrewData.TRAIT_RAD_PULSE;
		} else if(out.agingMode == BrewData.AGING_STONE) {
			if(out.specialTrait == BrewData.TRAIT_NONE) {
				out.specialTrait = (toxicCount > 0 || bitter >= 35) ? BrewData.TRAIT_PHANTOM_STEP
						: (herbCount > 0 ? BrewData.TRAIT_BOTANICAL_AURA : BrewData.TRAIT_NONE);
			}
		}

		// 深陈不再机械封顶：温和压缩静态陈酿加分上限
		agingBonus *= 0.68F;

		// ---- 5. 实际成瓶批次随机发酵波动 + 奇遇/事故事件（工业垃圾 / 无心插柳 / 醉翁之意）& 最终评分 ----
		float batchLuck = 0.0F;
		float extraScoreSwing = 0.0F;
		boolean darkConcoction = false;
		boolean abyssalMiracle = false;
		boolean industrialTrash = false;
		boolean happyAccident = false;
		boolean beyondBottle = false;
		List<BrewEffect> cursedDebuffs = new ArrayList<BrewEffect>(3);

		// 即使在无随机源的静态预览下，2 代及以上复酿也应显露变质浑浊倾向
		if(out.blendDepth >= 2 && rand == null) {
			darkConcoction = true;
			extraScoreSwing -= (out.blendDepth >= 3 ? 32.0F : 18.0F);
			bitter += out.blendDepth >= 3 ? 32 : 20;
			sour += out.blendDepth >= 3 ? 24 : 16;
			spicy += out.blendDepth >= 3 ? 22 : 14;
			tags.add(out.blendDepth >= 3 ? "重度变质" : "劣质勾兑");
			cursedDebuffs.add(new BrewEffect(Potion.confusion.id, 20 * (12 + out.blendDepth * 5), 0));
			if(out.blendDepth >= 3) {
				cursedDebuffs.add(new BrewEffect(Potion.hunger.id, 20 * 25, 1));
			}
		}

		if(rand != null) {
			batchLuck = rand.nextFloat() - rand.nextFloat();

			if(out.blendDepth >= 3) {
				// 3 代及以上反复混酿：90% 概率重度变质为工业废酒/残渣，10% 奇迹澄清
				float abyssRoll = rand.nextFloat();
				if(abyssRoll < 0.90F) {
					darkConcoction = true;
					extraScoreSwing -= (28.0F + rand.nextFloat() * 18.0F);
					bitter += 30 + rand.nextInt(18);
					sour += 24 + rand.nextInt(16);
					spicy += 22 + rand.nextInt(18);
					tags.add("重度变质");
					tags.add(rand.nextBoolean() ? "成分不明" : "饮用自负");
					addRandomDarkDebuffs(cursedDebuffs, 2, true, rand);
				} else {
					abyssalMiracle = true;
					extraScoreSwing += (18.0F + rand.nextFloat() * 12.0F);
					effectDurMult *= 1.25F;
					tags.add("奇迹澄清");
					tags.add("釜底回甘");
				}
			} else if(out.blendDepth == 2) {
				// 2 代复酿：84% 概率演变为劣质勾兑工业杂酒（浑浊发黑、带 1~2 条副作用 + 叠加多 Buff）
				float darkRoll = rand.nextFloat();
				if(darkRoll < 0.84F) {
					darkConcoction = true;
					extraScoreSwing -= (16.0F + rand.nextFloat() * 16.0F);
					bitter += 20 + rand.nextInt(14);
					sour += 16 + rand.nextInt(12);
					spicy += 12 + rand.nextInt(14);
					tags.add("劣质勾兑");
					tags.add(rand.nextBoolean() ? "胃部警报" : "浑浊沉淀");
					addRandomDarkDebuffs(cursedDebuffs, rand.nextFloat() < 0.55F ? 2 : 1, false, rand);
				} else {
					extraScoreSwing += (8.0F + rand.nextFloat() * 8.0F);
					effectDurMult *= 1.15F;
					tags.add("意外澄清");
				}
			} else if(blendedBottleCount >= 2) {
				// 1 代多瓶同酿：36% 串味翻车带黑暗料理前兆，40% 略显驳杂，24% 灵魂调和
				float roll = rand.nextFloat();
				if(roll < 0.36F) {
					darkConcoction = true;
					extraScoreSwing -= (14.0F + rand.nextFloat() * 14.0F);
					bitter += 16 + rand.nextInt(12);
					sour += 12 + rand.nextInt(12);
					tags.add(rand.nextBoolean() ? "五味杂陈" : "风味打架");
					addRandomDarkDebuffs(cursedDebuffs, 1, false, rand);
				} else if(roll < 0.76F) {
					extraScoreSwing -= (3.0F + rand.nextFloat() * 7.0F);
					tags.add("层次驳杂");
				} else {
					extraScoreSwing += (6.0F + rand.nextFloat() * 8.0F);
					effectDurMult *= 1.15F;
					tags.add("灵魂调和");
				}
			} else {
				// 常规单轮酿造：引入「发酵翻车成工业垃圾」「无心插柳」「醉翁之意不在酒」三大戏剧性奇遇事件
				float fateRoll = rand.nextFloat();
				if(fateRoll < 0.075F) {
					// 7.5% 概率突发发酵事故：再豪华的配方也可能污染/糊锅沦为工业垃圾！
					industrialTrash = true;
					darkConcoction = true;
					bitter += 28 + rand.nextInt(16);
					sour += 22 + rand.nextInt(14);
					rad += 1.5F + rand.nextFloat() * 4.5F;
					out.instantHeal = 0.0F;
					out.cureDebuffs = false;
					out.restoreFood = 0;
					out.specialTrait = BrewData.TRAIT_NONE;
					addRandomDarkDebuffs(cursedDebuffs, 2, false, rand);
				} else if(fateRoll < 0.145F) {
					// 7% 概率「无心插柳柳成荫」：平凡或杂乱配方意外绽放成绝佳珍酿！
					happyAccident = true;
					extraScoreSwing += (24.0F + rand.nextFloat() * 12.0F);
					effectDurMult *= 1.35F;
					effectAmpBonus += 1;
					rad = 0.0F;
					cleanse += 15.0F;
				} else if(fateRoll < 0.205F) {
					// 6% 概率「醉翁之意不在酒」：酒劲退散，蜕变为高经验、强净化、纯功能性的醒神清露！
					beyondBottle = true;
					abv = Math.min(12.0F, Math.max(0.5F, abv * 0.30F));
					extraScoreSwing += (10.0F + rand.nextFloat() * 9.0F);
					xp += 95 + rand.nextInt(90);
					out.antiDizzy = true;
					out.cureDebuffs = true;
					out.instantHeal = Math.max(out.instantHeal, 5.0F);
					out.restoreFood = Math.max(out.restoreFood, 6);
					rad = 0.0F;
				} else {
					// 其余常规批次的宽幅发酵起伏
					float eventRoll = rand.nextFloat();
					if(eventRoll < 0.24F) {
						extraScoreSwing -= (6.0F + rand.nextFloat() * 8.0F);
						tags.add(rand.nextBoolean() ? "发酵失衡" : "微酸走味");
						sour += 10;
					} else if(eventRoll > 0.93F) {
						extraScoreSwing += (7.0F + rand.nextFloat() * 4.5F);
						effectDurMult *= 1.15F;
						tags.add("神来之笔");
					} else if(eventRoll > 0.75F) {
						extraScoreSwing += (2.5F + rand.nextFloat() * 3.5F);
					}
				}
			}

			// 即使在多瓶混酿中也保留小概率「无心插柳」或「醉翁之意」反转
			if(!industrialTrash && !happyAccident && !beyondBottle && !abyssalMiracle && out.blendDepth >= 1 && out.blendDepth <= 2) {
				float blendFate = rand.nextFloat();
				if(blendFate < 0.05F) {
					happyAccident = true;
					darkConcoction = false;
					cursedDebuffs.clear();
					extraScoreSwing = 26.0F + rand.nextFloat() * 10.0F;
					effectDurMult *= 1.30F;
				} else if(blendFate < 0.09F) {
					beyondBottle = true;
					darkConcoction = false;
					cursedDebuffs.clear();
					abv = Math.min(10.0F, Math.max(0.5F, abv * 0.25F));
					xp += 110 + rand.nextInt(80);
					out.antiDizzy = true;
					out.cureDebuffs = true;
					out.restoreFood = Math.max(out.restoreFood, 6);
				}
			}

			// 仅在非翻车批次按路线赋予独特的不固定惊喜效果（四路线效果池互不雷同）
			if(!industrialTrash && !beyondBottle && rand.nextFloat() < 0.34F) {
				int[] routePool;
				switch(out.routeId) {
				case BrewData.ROUTE_DISTILL:
					routePool = new int[] { Potion.damageBoost.id, Potion.fireResistance.id, Potion.resistance.id };
					break;
				case BrewData.ROUTE_PHARMA:
					routePool = new int[] { Potion.regeneration.id, Potion.field_76434_w.id, Potion.invisibility.id };
					break;
				case BrewData.ROUTE_NUCLEAR:
					routePool = new int[] { Potion.digSpeed.id, Potion.nightVision.id, Potion.moveSpeed.id };
					break;
				default:
					routePool = new int[] { Potion.jump.id, Potion.waterBreathing.id, Potion.field_76444_x.id };
					break;
				}
				int picked = routePool[rand.nextInt(routePool.length)];
				mergeEffect(effectMap, picked, 20 * (90 + rand.nextInt(120)), rand.nextFloat() < 0.35F ? 1 : 0);
			}

			// 醉翁之意不在酒：强制偏向探索/辅助/实用功能效果，而非醉酒蛮力
			if(beyondBottle) {
				effectMap.remove(Integer.valueOf(Potion.damageBoost.id));
				effectMap.remove(Integer.valueOf(Potion.confusion.id));
				int[] utilPool = new int[] {
						Potion.nightVision.id, Potion.waterBreathing.id, Potion.digSpeed.id,
						Potion.moveSpeed.id, Potion.jump.id
				};
				int i1 = rand.nextInt(utilPool.length);
				int i2 = (i1 + 1 + rand.nextInt(utilPool.length - 1)) % utilPool.length;
				mergeEffect(effectMap, utilPool[i1], 20 * 240, 1);
				mergeEffect(effectMap, utilPool[i2], 20 * 240, 1);
			}

			// 工业垃圾翻车：清空绝大多数正面增益，只可能勉强残存 1 条极弱余效
			if(industrialTrash) {
				BrewEffect weakResidue = null;
				for(BrewEffect e : effectMap.values()) {
					Potion p = (e.potionId >= 0 && e.potionId < Potion.potionTypes.length) ? Potion.potionTypes[e.potionId] : null;
					if(p != null && !p.isBadEffect()) {
						weakResidue = new BrewEffect(e.potionId, Math.max(120, e.durationTicks / 4), 0);
						break;
					}
				}
				effectMap.clear();
				if(weakResidue != null && rand.nextFloat() < 0.45F) {
					effectMap.put(Integer.valueOf(weakResidue.potionId), weakResidue);
				}
			}

			// 趣味随机微变（约 22% 概率触发意外风味小插曲，翻车批次除外）
			if(!industrialTrash) {
				float twist = rand.nextFloat();
				if(twist < 0.06F) {
					abv += 5.5F;
					spicy += 12;
					tags.add("烈焰回冲");
					mergeEffect(effectMap, Potion.fireResistance.id, 20 * 150, 0);
				} else if(twist < 0.12F) {
					xp += 18 + rand.nextInt(28);
					tags.add("神秘余韵");
				} else if(twist < 0.17F) {
					sweet += 12;
					tags.add("意外起泡");
					mergeEffect(effectMap, Potion.jump.id, 20 * 140, 0);
				} else if(twist < 0.22F) {
					bitter += 14;
					extraScoreSwing -= 4.5F;
					tags.add("浑浊沉淀");
				}
			}

			abv += batchLuck * 3.2F;
			sweet += rand.nextInt(15) - 7;
			sour += rand.nextInt(15) - 7;
			bitter += rand.nextInt(15) - 7;
			spicy += rand.nextInt(15) - 7;
			if(out.agingYears >= 3) {
				int deltaY = Math.round(out.agingYears * (batchLuck * 0.22F));
				out.agingYears = Math.max(1, out.agingYears + deltaY);
			}
		}

		out.sweet = clampInt(sweet, 0, 100);
		out.sour = clampInt(sour, 0, 100);
		out.bitter = clampInt(bitter, 0, 100);
		out.spicy = clampInt(spicy, 0, 100);
		out.abv = Math.max(0.0F, Math.min(98.0F, Math.round(abv * 10.0F) / 10.0F));

		float balanceBonus = 0.0F;
		int maxAxis = Math.max(Math.max(out.sweet, out.sour), Math.max(out.bitter, out.spicy));
		int minAxis = Math.min(Math.min(out.sweet, out.sour), Math.min(out.bitter, out.spicy));
		if(maxAxis >= 15 && maxAxis <= 70 && (maxAxis - minAxis) <= 50) {
			balanceBonus = 5.0F;
		} else if(maxAxis > 85) {
			balanceBonus = -4.0F;
		}
		if(out.abv >= 65.0F) tags.add("烈性呛喉");
		else if(out.abv <= 12.0F && out.sweet >= 30) tags.add("微醺甘醇");

		// 若多瓶混合超过 2 瓶且本身风格过多，基础和谐略微扣一点稳定度（风味越杂越难掌控）
		float blendComplexityPenalty = (blendedBottleCount >= 2 ? (blendedBottleCount * 2.5F) : 0.0F)
				+ (out.blendDepth >= 2 && !abyssalMiracle ? out.blendDepth * 4.0F : 0.0F);

		// 静态工艺基础分软封顶（最高 87.5）：保证任何常规/深陈配方都不会静态保底 S+，真正冲 S+ 需要天时发酵发挥！
		float staticScore = harmony + tempScore + agingBonus + balanceBonus - blendComplexityPenalty;
		if(staticScore > 76.0F) {
			staticScore = 76.0F + (staticScore - 76.0F) * 0.35F;
		}
		staticScore = Math.min(87.5F, staticScore);

		float rawScore = staticScore + batchLuck * 11.5F + extraScoreSwing;
		if(industrialTrash) {
			rawScore = 12.0F + (rand != null ? rand.nextFloat() * 21.5F : 10.0F);
		} else if(happyAccident) {
			rawScore = Math.max(rawScore, 86.0F + (rand != null ? rand.nextFloat() * 12.5F : 6.0F));
		} else if(abyssalMiracle) {
			rawScore = Math.max(rawScore, 91.0F);
		}
		out.score = Math.max(1.0F, Math.min(100.0F, Math.round(rawScore * 10.0F) / 10.0F));

		// 鲜明的个性主动机制分配（让不同路线/风味/奇遇的酒喝起来截然不同！）
		if(industrialTrash) {
			out.specialTrait = BrewData.TRAIT_NONE;
		} else if(beyondBottle) {
			int[] utilTraits = new int[] {
					BrewData.TRAIT_MAGNET_SIPHON, BrewData.TRAIT_PHASE_BLINK,
					BrewData.TRAIT_BOTANICAL_AURA, BrewData.TRAIT_LUCKY_SURGE
			};
			out.specialTrait = utilTraits[rand != null ? rand.nextInt(utilTraits.length) : 0];
		} else if(happyAccident && out.specialTrait == BrewData.TRAIT_NONE) {
			int[] luckyTraits = new int[] {
					BrewData.TRAIT_LUCKY_SURGE, BrewData.TRAIT_BOTANICAL_AURA,
					BrewData.TRAIT_MAGNET_SIPHON, BrewData.TRAIT_PHASE_BLINK, BrewData.TRAIT_CRYO_NOVA
			};
			out.specialTrait = luckyTraits[rand != null ? rand.nextInt(luckyTraits.length) : 0];
		} else if(out.specialTrait == BrewData.TRAIT_NONE && !darkConcoction) {
			// 按路线与酒体个性定向觉醒对应机制，避免所有酒千篇一律
			if(out.routeId == BrewData.ROUTE_DISTILL && out.abv >= 62.0F) {
				out.specialTrait = (out.spicy >= 45) ? BrewData.TRAIT_THERMAL_SHOCK : BrewData.TRAIT_BERSERK_RUSH;
			} else if(out.routeId == BrewData.ROUTE_NUCLEAR && (cherenkov || nucCount >= 1)) {
				out.specialTrait = (rand != null && rand.nextBoolean()) ? BrewData.TRAIT_PHASE_BLINK : BrewData.TRAIT_RAD_PULSE;
			} else if(out.routeId == BrewData.ROUTE_PHARMA && herbCount >= 1) {
				out.specialTrait = (out.bitter >= 35 || toxicCount > 0) ? BrewData.TRAIT_PHANTOM_STEP : BrewData.TRAIT_BOTANICAL_AURA;
			} else if(out.routeId == BrewData.ROUTE_CRAFT && out.score >= 70.0F && (grainCount + fruitCount >= 2)) {
				out.specialTrait = (out.sweet >= 45) ? BrewData.TRAIT_BOTANICAL_AURA : BrewData.TRAIT_MAGNET_SIPHON;
			} else if(rand != null && out.score >= 68.0F && rand.nextFloat() < 0.24F) {
				out.specialTrait = BrewData.TRAIT_LUCKY_SURGE;
			}
		}

		// 液色随奇遇与翻车鲜明分化
		if(industrialTrash) {
			rSum = 96.0D; gSum = 92.0D; bSum = 54.0D; cWeight = 1.0D;
			cherenkov = false;
		} else if(darkConcoction) {
			double sludgeW = out.blendDepth >= 3 ? 4.2D : (out.blendDepth == 2 ? 2.6D : 1.4D);
			boolean purpleSludge = (out.blendDepth % 2 == 0);
			rSum += (purpleSludge ? 62.0D : 58.0D) * sludgeW;
			gSum += (purpleSludge ? 34.0D : 74.0D) * sludgeW;
			bSum += (purpleSludge ? 72.0D : 28.0D) * sludgeW;
			cWeight += sludgeW;
		} else if(happyAccident) {
			rSum += 245.0D * 1.8D;
			gSum += 210.0D * 1.8D;
			bSum += 75.0D * 1.8D;
			cWeight += 1.8D;
		} else if(beyondBottle) {
			rSum += 90.0D * 2.0D;
			gSum += 235.0D * 2.0D;
			bSum += 205.0D * 2.0D;
			cWeight += 2.0D;
		} else if(abyssalMiracle) {
			rSum += 165.0D * 2.5D;
			gSum += 55.0D * 2.5D;
			bSum += 255.0D * 2.5D;
			cWeight += 2.5D;
			cherenkov = true;
		}

		// 按「单一主导风味轴 + 路线定位」差异化赋予招牌效果（不再所有酒都给同一套万金油 Buff！）
		if(!industrialTrash && !beyondBottle) {
			int domAxis = 0; // 0=sweet, 1=sour, 2=bitter, 3=spicy
			int domVal = out.sweet;
			if(out.sour > domVal)   { domAxis = 1; domVal = out.sour; }
			if(out.bitter > domVal) { domAxis = 2; domVal = out.bitter; }
			if(out.spicy > domVal)  { domAxis = 3; domVal = out.spicy; }

			if(domVal >= 36) {
				switch(domAxis) {
				case 0: // 甜润主导：饱食续航 + 伤害吸收
					out.restoreFood = Math.max(out.restoreFood, 3 + out.sweet / 18);
					mergeEffect(effectMap, Potion.field_76444_x.id, 20 * (120 + out.sweet), out.sweet >= 70 ? 2 : (out.sweet >= 52 ? 1 : 0));
					break;
				case 1: // 酸爽主导：迅捷 + 急迫（灵动采掘）
					mergeEffect(effectMap, Potion.moveSpeed.id, 20 * (110 + out.sour * 2), out.sour >= 58 ? 1 : 0);
					mergeEffect(effectMap, Potion.digSpeed.id, 20 * (110 + out.sour * 2), out.sour >= 62 ? 1 : 0);
					break;
				case 2: // 苦醇主导：抗性提升 + 清醒护肝（沉稳防御）
					out.antiDizzy = true;
					mergeEffect(effectMap, Potion.resistance.id, 20 * (120 + out.bitter * 2), out.bitter >= 62 ? 1 : 0);
					break;
				case 3: // 辛辣主导：抗火 + 烈焰酒气（高辣附力量）
					igniteBurp = true;
					mergeEffect(effectMap, Potion.fireResistance.id, 20 * (140 + out.spicy * 2), 0);
					if(out.spicy >= 54 || out.abv >= 55.0F) {
						mergeEffect(effectMap, Potion.damageBoost.id, 20 * (100 + out.spicy), out.abv >= 72.0F ? 2 : 1);
					}
					break;
				default:
					break;
				}
			}

			// 路线独有招牌增益（进一步拉开 4 条路线的手感差异）
			if(out.routeId == BrewData.ROUTE_PHARMA && (herbCount >= 1 || out.agingMode == BrewData.AGING_STONE)) {
				mergeEffect(effectMap, Potion.field_76434_w.id, 20 * (160 + agingTier * 45), herbCount >= 2 ? 1 : 0);
			} else if(out.routeId == BrewData.ROUTE_DISTILL && out.abv >= 50.0F) {
				mergeEffect(effectMap, Potion.damageBoost.id, 20 * (95 + (int) out.abv), out.abv >= 75.0F ? 2 : 1);
			} else if(out.routeId == BrewData.ROUTE_NUCLEAR && (nucCount >= 1 || cherenkov)) {
				mergeEffect(effectMap, Potion.nightVision.id, 20 * (180 + agingTier * 40), 0);
				if(distinctCount >= 2) {
					mergeEffect(effectMap, Potion.digSpeed.id, 20 * (140 + agingTier * 30), out.score >= 88.0F ? 1 : 0);
				}
			} else if(out.routeId == BrewData.ROUTE_CRAFT && distinctCount >= 2) {
				mergeEffect(effectMap, Potion.jump.id, 20 * (140 + agingTier * 30), out.score >= 82.0F ? 1 : 0);
			}
		}

		int rr = clampInt((int) Math.round(rSum / cWeight), 0, 255);
		int gg = clampInt((int) Math.round(gSum / cWeight), 0, 255);
		int bb = clampInt((int) Math.round(bSum / cWeight), 0, 255);
		out.color = (rr << 16) | (gg << 8) | bb;
		out.cherenkovGlow = cherenkov;
		out.igniteBurp = igniteBurp;
		out.sealColor = BrewData.computeSealColor(out.score, out.cherenkovGlow);
		out.residualRad = Math.max(0.0F, Math.round(rad * 10.0F) / 10.0F);
		out.cleanseRad = Math.max(0.0F, Math.round(cleanse * 10.0F) / 10.0F);
		out.xpBonus = Math.max(0, xp);

		// 大方增益映射：普通最多 6 条、多瓶复酿勾兑最多 8 条，等级最高 V 级，最长 15 分钟
		int maxEffects = blendedBottleCount >= 2 ? 8 : 6;
		float scoreMult = 0.80F + (out.score / 100.0F) * 1.30F;
		int effCount = 0;
		for(BrewEffect e : effectMap.values()) {
			if(effCount >= maxEffects) break;
			Potion p = (e.potionId >= 0 && e.potionId < Potion.potionTypes.length) ? Potion.potionTypes[e.potionId] : null;
			boolean bad = p != null && p.isBadEffect();
			int dur = bad ? e.durationTicks : Math.min(20 * 900, (int) Math.round(e.durationTicks * effectDurMult * scoreMult));
			int amp = bad ? e.amplifier : Math.min(4, e.amplifier + effectAmpBonus + (out.score >= 95.0F ? 1 : 0));
			out.effects.add(new BrewEffect(e.potionId, Math.max(60, dur), amp));
			effCount++;
		}
		if(out.score < 40.0F && cursedDebuffs.isEmpty() && out.effects.size() < maxEffects) {
			out.effects.add(new BrewEffect(Potion.confusion.id, 300, 0));
		}
		// 黑暗料理的诅咒副作用强制附在效果列表末尾（与叠加的强力正面 Buff 并存，高风险高趣味！）
		for(int i = 0; i < cursedDebuffs.size(); i++) {
			BrewEffect cd = cursedDebuffs.get(i);
			boolean exists = false;
			for(int j = 0; j < out.effects.size(); j++) {
				if(out.effects.get(j).potionId == cd.potionId) { exists = true; break; }
			}
			if(!exists) out.effects.add(cd);
		}

		// 优先置顶奇遇/翻车标签，最多保留 4 个精炼风味词条
		if(industrialTrash) {
			out.flavorTags.add("发酵翻车");
			out.flavorTags.add("工业垃圾");
		} else if(happyAccident) {
			out.flavorTags.add("无心插柳");
			out.flavorTags.add("意外珍酿");
		} else if(beyondBottle) {
			out.flavorTags.add("醉翁之意");
			out.flavorTags.add("不在酒中");
		}
		for(String t : tags) {
			if(out.flavorTags.size() >= 4) break;
			if(!out.flavorTags.contains(t)) out.flavorTags.add(t);
		}

		// 记录本瓶真实酿入的成分履历（按住 Shift 展示；若复酿了成品酒，则完整继承其历史成分）
		Set<String> historySet = new LinkedHashSet<String>();
		FluidType usedFluid = baseFluid != null ? baseFluid : Fluids.WATER;
		if(usedFluid != null && usedFluid != Fluids.NONE) {
			String fName = cleanDisplayName(usedFluid.getLocalizedName());
			if(fName != null && fName.length() > 0) historySet.add(fName);
		}
		for(int i = 0; i < ingStacks.size(); i++) {
			ItemStack st = ingStacks.get(i);
			if(ItemIndustrialBottle.isFilled(st)) {
				BrewData child = BrewData.fromStack(st);
				if(child != null) {
					String bn = cleanDisplayName(child.getDisplayName());
					if(bn != null && bn.length() > 0) historySet.add("「" + bn + "」");
					for(int k = 0; k < child.brewedItems.size(); k++) {
						historySet.add(child.brewedItems.get(k));
					}
					continue;
				}
			}
			String iname = cleanDisplayName(safeStackName(st));
			if(iname != null && iname.length() > 0) historySet.add(iname);
		}
		if(catalyst != null && BrewRegistry.getVesselType(catalyst) != BrewRegistry.VESSEL_NONE) {
			String cname = cleanDisplayName(safeStackName(catalyst));
			if(cname != null && cname.length() > 0) historySet.add(cname);
		}
		int hc = 0;
		for(String h : historySet) {
			if(hc >= 16) break;
			out.brewedItems.add(h);
			hc++;
		}

		out.autoName = buildAutoName(fp, ingList, out, darkConcoction, abyssalMiracle, industrialTrash, happyAccident, beyondBottle, rand);
		// 突发工业垃圾事故会破坏传奇配方（再好的配方也可能翻车！），其余批次正常触发风味协同与传奇判定
		if(!industrialTrash) {
			BrewLegendary.applySynergiesAndLegends(usedFluid, ingredients, catalyst, out);
		}
		// 最终按绝对大小净额抵消「清除辐射」与「残留辐射」，二者绝不并存
		out.normalizeRadiation();
		return out;
	}

	/** 为多次混酿的黑暗料理抽取 1~2 条滑稽/刺激副作用。 */
	private static void addRandomDarkDebuffs(List<BrewEffect> out, int count, boolean abyssal, Random rand) {
		int[] pool = abyssal
				? new int[] { Potion.confusion.id, Potion.hunger.id, Potion.poison.id, Potion.blindness.id, Potion.moveSlowdown.id, Potion.weakness.id, Potion.wither.id }
				: new int[] { Potion.confusion.id, Potion.hunger.id, Potion.poison.id, Potion.blindness.id, Potion.moveSlowdown.id, Potion.weakness.id };
		List<Integer> list = new ArrayList<Integer>(pool.length);
		for(int i = 0; i < pool.length; i++) list.add(Integer.valueOf(pool[i]));
		Collections.shuffle(list, rand);
		for(int i = 0; i < count && i < list.size(); i++) {
			int pid = list.get(i).intValue();
			int dur;
			int amp = 0;
			if(pid == Potion.wither.id) {
				dur = 20 * (6 + rand.nextInt(5));
			} else if(pid == Potion.blindness.id) {
				dur = 20 * (7 + rand.nextInt(8));
			} else if(pid == Potion.poison.id) {
				dur = 20 * (10 + rand.nextInt(10));
				amp = abyssal ? 1 : 0;
			} else if(pid == Potion.hunger.id) {
				dur = 20 * (18 + rand.nextInt(18));
				amp = abyssal ? 1 : 0;
			} else {
				dur = 20 * (14 + rand.nextInt(16));
			}
			out.add(new BrewEffect(pid, dur, amp));
		}
	}

	private static String safeStackName(ItemStack st) {
		if(st == null || st.getItem() == null) return "";
		try {
			return st.getDisplayName();
		} catch(Throwable ignored) {
			return st.getUnlocalizedName();
		}
	}

	private static String cleanDisplayName(String s) {
		if(s == null) return "";
		return s.replaceAll("§.", "").trim();
	}

	private static void mergeEffect(Map<Integer, BrewEffect> map, int potionId, int dur, int amp) {
		if(potionId < 0) return;
		BrewEffect prev = map.get(Integer.valueOf(potionId));
		if(prev == null) {
			map.put(Integer.valueOf(potionId), new BrewEffect(potionId, dur, amp));
		} else {
			int newDur = Math.min(20 * 900, Math.max(prev.durationTicks, dur) + Math.min(prev.durationTicks, dur) * 3 / 5);
			int newAmp = Math.min(4, Math.max(prev.amplifier, amp) + (prev.amplifier == amp ? 1 : 0));
			map.put(Integer.valueOf(potionId), new BrewEffect(potionId, newDur, newAmp));
		}
	}

	private static String buildAutoName(FluidProfile fp, List<IngredientProfile> ings, BrewData out,
			boolean darkConcoction, boolean abyssalMiracle, boolean industrialTrash,
			boolean happyAccident, boolean beyondBottle, Random rand) {
		if(industrialTrash) {
			String[] trashNames = new String[] { "工业废渣液", "污染发酵废液", "焦釜工业垃圾", "发酵事故废液" };
			return trashNames[rand != null ? rand.nextInt(trashNames.length) : 0];
		}
		if(abyssalMiracle) {
			return "奇迹复馏陈酿";
		}
		if(beyondBottle) {
			String core = !ings.isEmpty() ? ings.get(0).namePart : fp.namePrefix;
			return "|醉翁之意|" + core + "|清露";
		}
		if(darkConcoction && out.blendDepth >= 3) {
			String[] heavyNames = new String[] { "生化废液混合物", "高危发酵残渣", "失控釜底焦浆", "不明工业废酒" };
			return heavyNames[rand != null ? rand.nextInt(heavyNames.length) : 0];
		}
		if(darkConcoction && (out.blendDepth >= 2 || out.score < 58.0F)) {
			String[] darkNames = new String[] { "劣质勾兑原液", "变质工业杂酒", "混浊酒糟原浆", "废料复馏杂液" };
			return darkNames[rand != null ? rand.nextInt(darkNames.length) : 0];
		}
		if(out.score < 35.0F) {
			return "|" + fp.namePrefix + "|变质废液";
		}
		StringBuilder sb = new StringBuilder();
		if(happyAccident) sb.append("|无心插柳");
		else if(out.agingMode == BrewData.AGING_OVERDOSE) sb.append("|半衰期");
		else if(out.agingMode == BrewData.AGING_GAMMA && out.agingYears >= 50) sb.append("|伽马陈酿");
		else if(out.cherenkovGlow) sb.append("|蓝光");

		if(!ings.isEmpty()) {
			sb.append('|').append(ings.get(0).namePart);
			if(ings.size() >= 2 && !ings.get(1).namePart.equals(ings.get(0).namePart)) {
				sb.append('|').append(ings.get(1).namePart);
			}
		} else {
			sb.append('|').append(fp.namePrefix);
		}

		switch(out.routeId) {
		case BrewData.ROUTE_DISTILL:
			sb.append(out.abv >= 75.0F ? "|生命之水" : "|烈酒");
			break;
		case BrewData.ROUTE_PHARMA:
			sb.append("|药酒");
			break;
		case BrewData.ROUTE_NUCLEAR:
			sb.append("|核子特调");
			break;
		default:
			sb.append(out.abv >= 20.0F ? "|精酿" : "|佳酿");
			break;
		}
		return sb.toString();
	}

	private static int clampInt(int v, int min, int max) {
		return v < min ? min : (v > max ? max : v);
	}
}
