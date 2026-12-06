package com.makentmgreatagain.brew;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import com.hbm.blocks.ModBlocks;
import com.hbm.blocks.generic.BlockNTMFlower.EnumFlowerType;
import com.hbm.blocks.generic.BlockTallPlant.EnumTallFlower;
import com.hbm.hazard.HazardRegistry;
import com.hbm.hazard.HazardSystem;
import com.hbm.inventory.fluid.FluidType;
import com.hbm.inventory.fluid.Fluids;
import com.hbm.inventory.fluid.trait.FT_Combustible;
import com.hbm.inventory.fluid.trait.FT_Corrosive;
import com.hbm.inventory.fluid.trait.FT_Flammable;
import com.hbm.inventory.fluid.trait.FT_PWRModerator;
import com.hbm.inventory.fluid.trait.FT_Pheromone;
import com.hbm.inventory.fluid.trait.FT_Poison;
import com.hbm.inventory.fluid.trait.FT_Toxin;
import com.hbm.inventory.fluid.trait.FT_VentRadiation;
import com.hbm.inventory.fluid.trait.FluidTrait;
import com.hbm.items.ItemEnums.EnumPlantType;
import com.hbm.items.ModItems;
import com.hbm.potion.HbmPotion;
import com.makentmgreatagain.brew.BrewData.BrewEffect;
import com.makentmgreatagain.init.ModFluids;
import com.makentmgreatagain.items.ItemIndustrialBottle;

import net.minecraft.block.Block;
import net.minecraft.block.BlockBush;
import net.minecraft.init.Blocks;
import net.minecraft.init.Items;
import net.minecraft.item.Item;
import net.minecraft.item.ItemBlock;
import net.minecraft.item.ItemFood;
import net.minecraft.item.ItemPotion;
import net.minecraft.item.ItemStack;
import net.minecraft.potion.Potion;
import net.minecraft.potion.PotionEffect;
import net.minecraftforge.oredict.OreDictionary;

/**
 * 工业酿造机原料属性注册表（数据驱动 + 通用兜底）。
 *
 * <p>后续扩展新配料或新基底流体，只需在 {@link #init()} 追加一行注册即可；
 * 任何未显式注册的流体或物品也会通过 HBM 流体特性、食物属性与辐射危害自动推导出合理数值，保证极高自由度。</p>
 */
public final class BrewRegistry {

	public static final int CAT_NEUTRAL = 0;
	public static final int CAT_GRAIN = 1;    // 谷物/糖/发酵原料
	public static final int CAT_FRUIT = 2;    // 果蔬/风味
	public static final int CAT_HERB = 3;     // 药材/萃取料
	public static final int CAT_WOOD = 4;     // 橡木/木炭/增香过滤
	public static final int CAT_NUCLEAR = 5;  // 核科技/奇葩特调料
	public static final int CAT_TOXIC = 6;    // 工业毒物/黑暗料理

	/** 陈酿/酿造器皿分类（放入 SLOT_CATALYST 槽位触发不同独特酿造法） */
	public static final int VESSEL_NONE = 0;
	public static final int VESSEL_WOOD = 1;     // 木桶/木炭陈酿（每瓶耗 1）
	public static final int VESSEL_STONE = 2;    // 石桶/陶瓮地窖陈酿（每瓶耗 1）
	public static final int VESSEL_OBSIDIAN = 3; // 玄武黑曜石地窖瓮（不消耗，高阶石桶）
	public static final int VESSEL_COPPER = 4;   // 铜釜脱硫精陈（铜块不消耗，铜锭耗 1）
	public static final int VESSEL_LEAD = 5;     // 铅盾/钢桶屏蔽净酿（金属桶/块不消耗，锭耗 1）
	public static final int VESSEL_CRYO = 6;     // 冰窖/液氧桶冷萃（液氧桶不消耗，冰雪耗 1）
	public static final int VESSEL_GAMMA = 7;    // 伽马放射源催陈（不消耗）

	public static final class FluidProfile {
		public final String namePrefix;
		public final int color;
		public final float baseAbv;
		public final float harmonyBase;
		public final int sweet, sour, bitter, spicy;
		public final float radAdd;
		public final float cleanseRad;
		public final int xpBonus;
		public final boolean cherenkov;
		public final boolean toxic;
		public final boolean fermentedSource; // 来自工业发酵罐等发酵线：获得工艺协同加分
		public final int potionId;
		public final int potionDur;
		public final int potionAmp;
		public final String tag;

		public FluidProfile(String namePrefix, int color, float baseAbv, float harmonyBase,
				int sweet, int sour, int bitter, int spicy,
				float radAdd, float cleanseRad, int xpBonus,
				boolean cherenkov, boolean toxic, boolean fermentedSource,
				int potionId, int potionDur, int potionAmp, String tag) {
			this.namePrefix = namePrefix;
			this.color = color;
			this.baseAbv = baseAbv;
			this.harmonyBase = harmonyBase;
			this.sweet = sweet;
			this.sour = sour;
			this.bitter = bitter;
			this.spicy = spicy;
			this.radAdd = radAdd;
			this.cleanseRad = cleanseRad;
			this.xpBonus = xpBonus;
			this.cherenkov = cherenkov;
			this.toxic = toxic;
			this.fermentedSource = fermentedSource;
			this.potionId = potionId;
			this.potionDur = potionDur;
			this.potionAmp = potionAmp;
			this.tag = tag;
		}
	}

	public static final class IngredientProfile {
		public final String namePart;
		public final int category;
		public final int color;
		public final float abvDelta;
		public final float harmonyDelta;
		public final int sweet, sour, bitter, spicy;
		public final float radAdd;
		public final float cleanseRad;
		public final int xpBonus;
		public final boolean cherenkov;
		public final boolean igniteBurp;
		public final int potionId;
		public final int potionDur;
		public final int potionAmp;
		public final String tag;

		public IngredientProfile(String namePart, int category, int color, float abvDelta, float harmonyDelta,
				int sweet, int sour, int bitter, int spicy,
				float radAdd, float cleanseRad, int xpBonus,
				boolean cherenkov, boolean igniteBurp,
				int potionId, int potionDur, int potionAmp, String tag) {
			this.namePart = namePart;
			this.category = category;
			this.color = color;
			this.abvDelta = abvDelta;
			this.harmonyDelta = harmonyDelta;
			this.sweet = sweet;
			this.sour = sour;
			this.bitter = bitter;
			this.spicy = spicy;
			this.radAdd = radAdd;
			this.cleanseRad = cleanseRad;
			this.xpBonus = xpBonus;
			this.cherenkov = cherenkov;
			this.igniteBurp = igniteBurp;
			this.potionId = potionId;
			this.potionDur = potionDur;
			this.potionAmp = potionAmp;
			this.tag = tag;
		}
	}

	private static final class ItemKey {
		final Item item;
		final int meta;

		ItemKey(Item item, int meta) {
			this.item = item;
			this.meta = meta;
		}

		@Override
		public boolean equals(Object o) {
			if(this == o) return true;
			if(!(o instanceof ItemKey)) return false;
			ItemKey k = (ItemKey) o;
			return item == k.item && meta == k.meta;
		}

		@Override
		public int hashCode() {
			return System.identityHashCode(item) * 31 + meta;
		}
	}

	private static final Map<String, FluidProfile> FLUIDS = new HashMap<String, FluidProfile>();
	private static final Map<ItemKey, IngredientProfile> ITEMS = new HashMap<ItemKey, IngredientProfile>();
	private static final Map<String, IngredientProfile> ORES = new HashMap<String, IngredientProfile>();
	private static boolean initialized = false;

	private BrewRegistry() {}

	public static void init() {
		if(initialized) return;
		initialized = true;
		FLUIDS.clear();
		ITEMS.clear();
		ORES.clear();

		// ==================== 1. 基底流体档案 ====================
		regFluid(Fluids.WATER, new FluidProfile("清泉", 0x9AD8F5, 2.0F, 14.0F,
				5, 5, 2, 0, 0F, 0F, 0, false, false, false, -1, 0, 0, "清冽顺口"));
		regFluid(Fluids.ETHANOL, new FluidProfile("精馏", 0xF2E8C9, 32.0F, 18.0F,
				8, 4, 12, 24, 0F, 0F, 0, false, false, true, Potion.damageBoost.id, 1200, 0, "发酵原浆"));
		regFluid(Fluids.HEAVYWATER, new FluidProfile("重水", 0x39B8FF, 16.0F, 15.0F,
				4, 8, 10, 14, 1.2F, 12.0F, 0, true, false, false, Potion.nightVision.id, 2400, 0, "切伦科夫微光"));
		regFluid(Fluids.HEAVYWATER_HOT, new FluidProfile("沸重水", 0x29A3FF, 20.0F, 14.0F,
				2, 6, 12, 22, 1.8F, 15.0F, 0, true, false, false, Potion.nightVision.id, 2800, 0, "重水电离"));
		regFluid(Fluids.XPJUICE, new FluidProfile("灵韵", 0x62F55B, 10.0F, 17.0F,
				18, 12, 5, 5, 0F, 0F, 35, false, false, true, Potion.digSpeed.id, 2400, 0, "翡翠回甘"));
		regFluid(Fluids.MUG, new FluidProfile("炭焙", 0x4A2E1B, 6.0F, 16.0F,
				8, 6, 36, 8, 0F, 0F, 0, false, false, false, Potion.moveSpeed.id, 2400, 1, "焦香提神"));
		regFluid(Fluids.MUG_HOT, new FluidProfile("热焙", 0x5C3720, 8.0F, 16.0F,
				10, 5, 34, 12, 0F, 0F, 0, false, false, false, Potion.moveSpeed.id, 3000, 1, "浓焙醇苦"));
		regFluid(Fluids.SEEDSLURRY, new FluidProfile("谷醪", 0xC9A65B, 14.0F, 18.0F,
				24, 10, 10, 4, 0F, 0F, 0, false, false, true, Potion.regeneration.id, 600, 0, "浓郁麦醪"));
		regFluid(Fluids.SUNFLOWEROIL, new FluidProfile("脂香", 0xE8C846, 5.0F, 10.0F,
				12, 4, 12, 6, 0F, 0F, 0, false, false, true, Potion.resistance.id, 1200, 0, "绵滑厚重"));
		regFluid(Fluids.BLOOD, new FluidProfile("猩红", 0x8F1119, 12.0F, 9.0F,
				6, 14, 22, 18, 0F, 0F, 0, false, false, true, Potion.damageBoost.id, 1800, 1, "铁锈腥烈"));
		regFluid(Fluids.COLLOID, new FluidProfile("胶质", 0x8A7A68, 8.0F, 8.0F,
				8, 12, 18, 10, 0F, 0F, 0, false, false, true, -1, 0, 0, "黏稠挂杯"));
		regFluid(Fluids.SCHRABIDIC, new FluidProfile("铯蓝奇点", 0x4DF5FF, 45.0F, 12.0F,
				10, 15, 15, 35, 8.0F, 0F, 20, true, true, false, Potion.resistance.id, 3600, 2, "超重核悸动"));
		regFluid(Fluids.BALEFIRE, new FluidProfile("野火", 0x7CFF3B, 55.0F, 8.0F,
				0, 10, 25, 60, 18.0F, 0F, 0, true, true, false, Potion.fireResistance.id, 4800, 0, "绿焰灼喉"));
		regFluid(Fluids.OIL, new FluidProfile("石油", 0x1A1A1A, 4.0F, -18.0F,
				0, 5, 55, 30, 0F, 0F, 0, false, true, false, Potion.poison.id, 400, 0, "工业废液"));
		regFluid(Fluids.SULFURIC_ACID, new FluidProfile("酸蚀", 0xC8D926, 2.0F, -20.0F,
				0, 75, 25, 40, 0F, 0F, 0, false, true, false, Potion.wither.id, 200, 0, "蚀喉强酸"));

		if(ModFluids.METHANOL != null && ModFluids.METHANOL.type != null) {
			regFluid(ModFluids.METHANOL.type, new FluidProfile("工业假酒", 0xDCEAF0, 48.0F, -12.0F,
					4, 6, 24, 42, 0F, 0F, 0, false, true, true, Potion.blindness.id, 600, 0, "刺鼻假酒"));
		}
		if(ModFluids.ACETIC_ACID != null && ModFluids.ACETIC_ACID.type != null) {
			regFluid(ModFluids.ACETIC_ACID.type, new FluidProfile("陈醋", 0xD9B566, 3.0F, 8.0F,
					4, 58, 8, 6, 0F, 0F, 0, false, false, true, Potion.digSpeed.id, 1200, 0, "酸爽醒神"));
		}
		if(ModFluids.GLYCEROL != null && ModFluids.GLYCEROL.type != null) {
			regFluid(ModFluids.GLYCEROL.type, new FluidProfile("甘润", 0xE6F2E1, 4.0F, 14.0F,
					46, 4, 2, 2, 0F, 0F, 0, false, false, true, Potion.regeneration.id, 900, 0, "丝滑甘润"));
		}
		// 酿造产线专属前置与副产流体（来自工业发酵器 / 精馏塔）
		if(ModFluids.MALT_WORT != null && ModFluids.MALT_WORT.type != null) {
			regFluid(ModFluids.MALT_WORT.type, new FluidProfile("单麦", 0xD99636, 16.0F, 24.0F,
					26, 8, 16, 6, 0F, 0F, 0, false, false, true, Potion.resistance.id, 1800, 0, "醇厚麦汁"));
		}
		if(ModFluids.FRUIT_MUST != null && ModFluids.FRUIT_MUST.type != null) {
			regFluid(ModFluids.FRUIT_MUST.type, new FluidProfile("果酿", 0xB83252, 15.0F, 24.0F,
					32, 22, 6, 4, 0F, 0F, 0, false, false, true, Potion.regeneration.id, 1200, 0, "宝石果醪"));
		}
		if(ModFluids.NUKA_SYRUP != null && ModFluids.NUKA_SYRUP.type != null) {
			regFluid(ModFluids.NUKA_SYRUP.type, new FluidProfile("核子", 0x9C2F1C, 18.0F, 22.0F,
					38, 12, 12, 14, 0.4F, 0F, 5, false, false, true, Potion.moveSpeed.id, 2400, 0, "焦糖核子香"));
		}
		if(ModFluids.XEN_NECTAR != null && ModFluids.XEN_NECTAR.type != null) {
			regFluid(ModFluids.XEN_NECTAR.type, new FluidProfile("异星", 0x664CE8, 22.0F, 25.0F,
					24, 14, 12, 18, 1.0F, 0F, 45, true, false, true, Potion.nightVision.id, 3600, 0, "暮光灵韵"));
		}
		if(ModFluids.FUSEL_OIL != null && ModFluids.FUSEL_OIL.type != null) {
			regFluid(ModFluids.FUSEL_OIL.type, new FluidProfile("杂醇", 0xC4A44E, 44.0F, 4.0F,
					6, 8, 26, 40, 0F, 0F, 0, false, false, true, Potion.damageBoost.id, 1800, 1, "重馏油香"));
		}

		// 更多 HBM 特色基底流体专属档案（其余所有流体由下方全特性引擎自动推导独特属性）
		regFluid(Fluids.ENDERJUICE, new FluidProfile("末影", 0x1E8F7A, 20.0F, 18.0F,
				18, 12, 14, 16, 0F, 0F, 25, true, false, false, Potion.nightVision.id, 3600, 0, "虚空幽韵"));
		regFluid(Fluids.LAVA, new FluidProfile("熔岩", 0xFF5A14, 38.0F, 8.0F,
				2, 6, 22, 68, 0F, 0F, 10, false, false, false, Potion.fireResistance.id, 4800, 0, "熔岩灼喉"));
		regFluid(Fluids.COOLANT, new FluidProfile("冷媒", 0x72C8FF, 6.0F, 12.0F,
				10, 14, 8, -12, 0F, 0F, 0, false, false, false, Potion.fireResistance.id, 2400, 0, "工业冰爽"));
		regFluid(Fluids.COOLANT_HOT, new FluidProfile("热冷媒", 0xFF9E5C, 10.0F, 9.0F,
				8, 12, 14, 18, 0F, 0F, 0, false, false, false, Potion.moveSpeed.id, 2000, 0, "温热循环"));
		regFluid(Fluids.PERFLUOROMETHYL, new FluidProfile("氟冷", 0x62E0D4, 10.0F, 14.0F,
				12, 10, 8, -14, 0F, 12.0F, 0, false, false, false, Potion.digSpeed.id, 2800, 0, "极寒氟韵"));
		regFluid(Fluids.PERFLUOROMETHYL_COLD, new FluidProfile("超冷氟", 0x4CF5FF, 12.0F, 16.0F,
				14, 10, 6, -18, 0F, 18.0F, 5, true, false, false, Potion.fireResistance.id, 3600, 0, "超低温冷萃"));
		regFluid(Fluids.IONGEL, new FluidProfile("离子胶", 0x3CE6FF, 24.0F, 15.0F,
				16, 14, 10, 22, 1.5F, 0F, 20, true, false, false, Potion.digSpeed.id, 3200, 1, "电离凝胶"));
		regFluid(Fluids.SALIENT, new FluidProfile("生理盐", 0xD4F0F7, 2.0F, 15.0F,
				8, 12, 4, 0, 0F, 25.0F, 0, false, false, false, Potion.regeneration.id, 1800, 0, "清盐回春"));
		regFluid(Fluids.FISHOIL, new FluidProfile("深海鱼油", 0xC9B458, 6.0F, 11.0F,
				10, 12, 14, 6, 0F, 0F, 0, false, false, true, Potion.waterBreathing.id, 3600, 0, "深海咸香"));
		regFluid(Fluids.PHEROMONE, new FluidProfile("费洛蒙", 0x6BFF4D, 18.0F, 13.0F,
				18, 16, 16, 26, 0F, 0F, 12, false, false, false, Potion.damageBoost.id, 2800, 1, "虫群狂躁"));
		regFluid(Fluids.PHEROMONE_M, new FluidProfile("异化费洛蒙", 0x9F4DFF, 26.0F, 14.0F,
				16, 18, 18, 34, 0F, 0F, 20, true, false, false, Potion.damageBoost.id, 3200, 2, "异化狂潮"));
		regFluid(Fluids.DEATH, new FluidProfile("死神王水", 0x4D2C7A, 64.0F, 10.0F,
				4, 48, 30, 52, 6.0F, 0F, 45, true, true, false, Potion.damageBoost.id, 3600, 2, "锇铱王水"));
		regFluid(Fluids.RADIOSOLVENT, new FluidProfile("辐照溶剂", 0x42FFA8, 34.0F, 11.0F,
				6, 18, 22, 32, 3.0F, 0F, 15, true, false, false, Potion.digSpeed.id, 3000, 1, "荧光溶剂"));
		regFluid(Fluids.NITAN, new FluidProfile("百倍辛烷", 0xB82CFF, 58.0F, 12.0F,
				10, 12, 18, 55, 0F, 0F, 15, true, false, false, Potion.moveSpeed.id, 3600, 2, "极速爆燃"));
		regFluid(Fluids.BIOFUEL, new FluidProfile("生物烈油", 0x8BC93B, 34.0F, 9.0F,
				10, 8, 18, 32, 0F, 0F, 0, false, false, true, Potion.moveSpeed.id, 2200, 1, "植物燃香"));
		regFluid(Fluids.WOODOIL, new FluidProfile("木馏油", 0x8F5A2B, 22.0F, 12.0F,
				8, 6, 28, 22, 0F, 0F, 0, false, false, true, Potion.resistance.id, 2200, 0, "焦木烟油"));
		regFluid(Fluids.DEUTERIUM, new FluidProfile("重氢", 0x52B8FF, 16.0F, 15.0F,
				10, 12, 6, 12, 0F, 0F, 12, true, false, false, Potion.jump.id, 2800, 1, "氘气泡"));
		regFluid(Fluids.TRITIUM, new FluidProfile("超重氢", 0xFF66B2, 22.0F, 14.0F,
				10, 12, 8, 18, 2.5F, 0F, 18, true, false, false, Potion.moveSpeed.id, 3000, 1, "氚光微泡"));
		regFluid(Fluids.HELIUM3, new FluidProfile("氦三", 0xFFE680, 18.0F, 17.0F,
				18, 10, 4, 8, 0F, 0F, 22, true, false, false, Potion.jump.id, 3200, 2, "轻盈气韵"));
		regFluid(Fluids.CARBONDIOXIDE, new FluidProfile("碳酸", 0xD9F2FA, 4.0F, 14.0F,
				12, 26, 4, 6, 0F, 0F, 0, false, false, false, Potion.moveSpeed.id, 1800, 0, "劲爽气泡"));
		regFluid(Fluids.OXYHYDROGEN, new FluidProfile("氢氧", 0x8CF5FF, 44.0F, 11.0F,
				6, 12, 10, 46, 0F, 0F, 10, true, false, false, Potion.damageBoost.id, 2400, 1, "爆燃气泡"));
		regFluid(Fluids.STEAM, new FluidProfile("蒸汽", 0xE6EEF2, 6.0F, 12.0F,
				6, 10, 4, 10, 0F, 0F, 0, false, false, false, Potion.moveSpeed.id, 1800, 0, "清蒸轻雾"));
		regFluid(Fluids.SUPERHOTSTEAM, new FluidProfile("过热汽", 0xFFF2D6, 16.0F, 13.0F,
				6, 10, 8, 24, 0F, 0F, 8, false, false, false, Potion.digSpeed.id, 2400, 1, "高压炙雾"));
		regFluid(Fluids.ULTRAHOTSTEAM, new FluidProfile("超临汽", 0xFFE0A3, 24.0F, 14.0F,
				4, 12, 10, 34, 0F, 0F, 15, true, false, false, Potion.digSpeed.id, 3000, 1, "超临界沸腾"));

		// ==================== 2. 谷物、果蔬、增香原料 ====================
		regItem(Items.wheat, -1, new IngredientProfile("麦芽", CAT_GRAIN, 0xDFB44E, 10.0F, 10.0F,
				18, 6, 12, 4, 0F, 0F, 0, false, false, Potion.field_76443_y.id, 40, 0, "麦芽芬芳"));
		regItem(Items.sugar, -1, new IngredientProfile("蜜糖", CAT_GRAIN, 0xFFF7E6, 12.0F, 9.0F,
				36, 2, 0, 2, 0F, 0F, 0, false, false, Potion.moveSpeed.id, 1200, 0, "甘甜易饮"));
		regItem(Items.reeds, -1, new IngredientProfile("朗姆", CAT_GRAIN, 0xB89348, 14.0F, 9.0F,
				28, 4, 6, 8, 0F, 0F, 0, false, false, Potion.moveSpeed.id, 1600, 0, "蔗糖醇香"));
		regItem(Items.potato, -1, new IngredientProfile("伏特加", CAT_GRAIN, 0xEAE6DA, 16.0F, 9.0F,
				10, 4, 8, 16, 0F, 0F, 0, false, false, Potion.damageBoost.id, 1400, 0, "凛冽净爽"));
		regItem(Items.baked_potato, -1, new IngredientProfile("焦薯", CAT_GRAIN, 0xC99044, 15.0F, 10.0F,
				16, 4, 10, 12, 0F, 0F, 0, false, false, Potion.resistance.id, 1200, 0, "烘烤谷香"));
		regItem(Items.apple, -1, new IngredientProfile("苹果", CAT_FRUIT, 0xD94E41, 8.0F, 11.0F,
				24, 18, 4, 2, 0F, 0F, 0, false, false, Potion.regeneration.id, 400, 0, "清甜果酸"));
		regItem(Items.golden_apple, 0, new IngredientProfile("金苹", CAT_FRUIT, 0xFFD93B, 10.0F, 16.0F,
				28, 12, 4, 4, 0F, 10.0F, 10, false, false, Potion.regeneration.id, 1200, 1, "鎏金琼浆"));
		regItem(Items.golden_apple, 1, new IngredientProfile("圣辉", CAT_FRUIT, 0xFF9DF0, 12.0F, 22.0F,
				30, 10, 6, 6, 0F, 40.0F, 40, true, false, Potion.resistance.id, 3600, 1, "神圣传世"));
		regItem(Items.melon, -1, new IngredientProfile("翠瓜", CAT_FRUIT, 0xEB5E66, 6.0F, 9.0F,
				26, 12, 2, 2, 0F, 0F, 0, false, false, Potion.jump.id, 1600, 0, "清爽多汁"));
		regItem(Items.carrot, -1, new IngredientProfile("胡萝", CAT_FRUIT, 0xED8232, 6.0F, 7.0F,
				18, 6, 6, 4, 0F, 0F, 0, false, false, Potion.nightVision.id, 1200, 0, "清润草本"));
		regItem(Items.golden_carrot, -1, new IngredientProfile("明眸", CAT_HERB, 0xF5C842, 7.0F, 13.0F,
				20, 6, 8, 4, 0F, 0F, 0, false, false, Potion.nightVision.id, 3600, 0, "明目回甘"));
		regItem(Items.dye, 3, new IngredientProfile("可可", CAT_FRUIT, 0x5E3822, 5.0F, 11.0F,
				18, 4, 26, 6, 0F, 0F, 0, false, false, Potion.digSpeed.id, 1800, 0, "丝绒可可"));
		regItem(Item.getItemFromBlock(Blocks.red_mushroom), -1, new IngredientProfile("红菇", CAT_HERB, 0xC93838, 7.0F, 6.0F,
				6, 10, 18, 10, 0F, 0F, 6, false, false, Potion.jump.id, 1800, 1, "林间菌韵"));
		regItem(Item.getItemFromBlock(Blocks.brown_mushroom), -1, new IngredientProfile("棕菇", CAT_HERB, 0x8F6B4B, 7.0F, 8.0F,
				8, 8, 16, 6, 0F, 0F, 6, false, false, Potion.resistance.id, 1400, 0, "醇厚菌香"));
		regItem(Items.pumpkin_pie, -1, new IngredientProfile("南瓜", CAT_FRUIT, 0xD9822B, 7.0F, 10.0F,
				28, 6, 6, 12, 0F, 0F, 0, false, false, Potion.field_76443_y.id, 60, 0, "肉桂秋韵"));
		regItem(Item.getItemFromBlock(Blocks.log), -1, new IngredientProfile("橡木", CAT_WOOD, 0x9C6B3B, 2.0F, 13.0F,
				8, 4, 18, 8, 0F, 0F, 0, false, false, -1, 0, 0, "橡木桶香"));
		regItem(Item.getItemFromBlock(Blocks.planks), -1, new IngredientProfile("木桶", CAT_WOOD, 0xB5844E, 1.0F, 10.0F,
				6, 4, 14, 6, 0F, 0F, 0, false, false, -1, 0, 0, "木质温润"));
		regItem(Items.coal, 1, new IngredientProfile("炭滤", CAT_WOOD, 0x3D3D3D, 3.0F, 12.0F,
				4, -6, 8, -4, 0F, 5.0F, 0, false, false, -1, 0, 0, "木炭柔滤"));

		// ==================== 3. 药理萃取原料 ====================
		regItem(Items.nether_wart, -1, new IngredientProfile("秘酿", CAT_HERB, 0x9C1C32, 9.0F, 11.0F,
				8, 12, 20, 16, 0F, 0F, 8, false, false, Potion.regeneration.id, 900, 0, "草药秘辛"));
		regItem(Items.glowstone_dust, -1, new IngredientProfile("辉光", CAT_HERB, 0xFFE666, 4.0F, 9.0F,
				12, 8, 10, 18, 0F, 0F, 0, true, false, Potion.digSpeed.id, 2400, 1, "荧光微麻"));
		regItem(Items.redstone, -1, new IngredientProfile("红石", CAT_HERB, 0xE62E2E, 4.0F, 8.0F,
				6, 8, 12, 20, 0F, 0F, 0, false, false, Potion.moveSpeed.id, 3000, 1, "电脉冲感"));
		regItem(Items.blaze_powder, -1, new IngredientProfile("烈焰", CAT_NUCLEAR, 0xFF7B1C, 18.0F, 8.0F,
				4, 4, 14, 44, 0F, 0F, 0, false, true, Potion.fireResistance.id, 3600, 0, "炽火灼喉"));
		regItem(Items.magma_cream, -1, new IngredientProfile("熔岩", CAT_HERB, 0xFF9933, 8.0F, 9.0F,
				12, 4, 10, 32, 0F, 0F, 0, false, true, Potion.fireResistance.id, 4200, 0, "温热流心"));
		regItem(Items.gunpowder, -1, new IngredientProfile("火药", CAT_NUCLEAR, 0x595959, 14.0F, -2.0F,
				0, 6, 26, 48, 0F, 0F, 0, false, true, Potion.damageBoost.id, 2000, 1, "硝烟爆裂"));
		regItem(Items.ghast_tear, -1, new IngredientProfile("幽泪", CAT_HERB, 0xD4F5FF, 5.0F, 14.0F,
				10, 14, 10, 4, 0F, 15.0F, 10, false, false, Potion.regeneration.id, 1800, 1, "清冽甘露"));
		regItem(Items.speckled_melon, -1, new IngredientProfile("星瓜", CAT_HERB, 0xFF7A85, 6.0F, 13.0F,
				26, 10, 6, 4, 0F, 0F, 0, false, false, Potion.heal.id, 20, 1, "蜜露沁心"));
		regItem(Items.fish, 3, new IngredientProfile("河豚", CAT_HERB, 0xD9C266, 5.0F, 4.0F,
				4, 14, 22, 14, 0F, 0F, 0, false, false, Potion.waterBreathing.id, 3600, 0, "海鲜微麻"));

		// ==================== 4. 黑暗料理 / 毒物 ====================
		regItem(Items.rotten_flesh, -1, new IngredientProfile("腐朽", CAT_TOXIC, 0x6B5833, 4.0F, -26.0F,
				0, 32, 42, 16, 0F, 0F, 0, false, false, Potion.hunger.id, 600, 1, "腐败怪味"));
		regItem(Items.poisonous_potato, -1, new IngredientProfile("毒薯", CAT_TOXIC, 0x7A8C3B, 8.0F, -20.0F,
				4, 24, 38, 18, 0F, 0F, 0, false, false, Potion.poison.id, 400, 0, "麻痹苦涩"));
		regItem(Items.spider_eye, -1, new IngredientProfile("蛛毒", CAT_TOXIC, 0x702642, 6.0F, -14.0F,
				2, 22, 34, 24, 0F, 0F, 0, false, false, Potion.poison.id, 300, 0, "辛毒刺喉"));

		// ==================== 5. HBM 核科技特色原料 ====================
		regItem(ModItems.bottle_nuka, -1, new IngredientProfile("核子", CAT_NUCLEAR, 0xA83E24, 6.0F, 14.0F,
				32, 14, 12, 10, 0.5F, 0F, 0, false, false, Potion.moveSpeed.id, 2000, 0, "经典核子味"));
		regItem(ModItems.bottle_quantum, -1, new IngredientProfile("量子", CAT_NUCLEAR, 0x2BE3FF, 12.0F, 18.0F,
				30, 14, 10, 16, 2.5F, 0F, 15, true, false, Potion.moveSpeed.id, 3600, 1, "量子气泡"));
		regItem(ModItems.bottle_sparkle, -1, new IngredientProfile("星耀", CAT_NUCLEAR, 0x8CF2FF, 14.0F, 20.0F,
				28, 12, 8, 18, 4.0F, 0F, 25, true, false, Potion.digSpeed.id, 3600, 1, "星辰电离"));
		regItem(ModItems.radaway, -1, new IngredientProfile("净辐", CAT_HERB, 0xFF9F45, 2.0F, 10.0F,
				6, 16, 28, 6, 0F, 80.0F, 0, false, false, HbmPotion.radaway != null ? HbmPotion.radaway.id : Potion.regeneration.id, 1200, 0, "战地药香"));
		regItem(ModItems.radaway_strong, -1, new IngredientProfile("强净辐", CAT_HERB, 0xFF7B24, 3.0F, 13.0F,
				6, 18, 30, 8, 0F, 180.0F, 5, false, false, HbmPotion.radaway != null ? HbmPotion.radaway.id : Potion.regeneration.id, 2000, 1, "强效清辐"));
		regItem(ModItems.radaway_flush, -1, new IngredientProfile("超净辐", CAT_HERB, 0x38F2C8, 4.0F, 16.0F,
				8, 16, 24, 10, 0F, 350.0F, 15, true, false, HbmPotion.radaway != null ? HbmPotion.radaway.id : Potion.regeneration.id, 2800, 2, "超级净辐"));
		regItem(ModItems.radx, -1, new IngredientProfile("抗辐", CAT_HERB, 0xE67E22, 2.0F, 10.0F,
				4, 10, 30, 8, 0F, 25.0F, 0, false, false, HbmPotion.radx != null ? HbmPotion.radx.id : Potion.resistance.id, 3600, 0, "防辐微苦"));
		regItem(ModItems.pill_iodine, -1, new IngredientProfile("碘护", CAT_HERB, 0xB89CE6, 1.0F, 11.0F,
				4, 14, 24, 4, 0F, 45.0F, 0, false, false, HbmPotion.radx != null ? HbmPotion.radx.id : Potion.resistance.id, 3000, 0, "碘片护盾"));
		regItem(ModItems.siox, -1, new IngredientProfile("硅氧净", CAT_HERB, 0xD4F5FA, 1.0F, 12.0F,
				6, 10, 20, 2, 0F, 30.0F, 0, false, false, Potion.regeneration.id, 1800, 0, "解毒澄清"));
		regItem(ModItems.xanax, -1, new IngredientProfile("镇静", CAT_HERB, 0xE8EEF2, 0.0F, 11.0F,
				8, 6, 18, -10, 0F, 0F, 0, false, false, Potion.resistance.id, 2400, 0, "醒酒护肝"));
		regItem(ModItems.fmn, -1, new IngredientProfile("安神", CAT_HERB, 0xD9D4F0, 1.0F, 11.0F,
				8, 8, 16, -6, 0F, 0F, 0, false, false, Potion.regeneration.id, 2000, 0, "安神顺喉"));
		regItem(ModItems.five_htp, -1, new IngredientProfile("血清素", CAT_HERB, 0xF5D9E6, 2.0F, 13.0F,
				14, 8, 12, -4, 0F, 0F, 6, false, false, Potion.digSpeed.id, 2600, 1, "愉悦提神"));
		regItem(ModItems.syringe_antidote, -1, new IngredientProfile("解毒针", CAT_HERB, 0x62E69E, 2.0F, 12.0F,
				6, 14, 22, 4, 0F, 20.0F, 0, false, false, Potion.regeneration.id, 2000, 0, "战地解毒"));
		regItem(ModItems.syringe_metal_stimpak, -1, new IngredientProfile("治疗针", CAT_HERB, 0xFF5252, 3.0F, 13.0F,
				8, 12, 18, 8, 0F, 0F, 0, false, false, Potion.regeneration.id, 1800, 1, "战地回血"));
		regItem(ModItems.syringe_metal_super, -1, new IngredientProfile("超治疗针", CAT_HERB, 0xFF387A, 4.0F, 16.0F,
				10, 12, 16, 10, 0F, 15.0F, 8, false, false, Potion.regeneration.id, 2400, 2, "强效疗伤"));
		regItem(ModItems.syringe_metal_medx, -1, new IngredientProfile("止痛针", CAT_HERB, 0x66B2FF, 3.0F, 13.0F,
				4, 10, 22, 6, 0F, 0F, 0, false, false, Potion.resistance.id, 3000, 1, "麻痹减伤"));
		regItem(ModItems.syringe_metal_psycho, -1, new IngredientProfile("赛柯", CAT_NUCLEAR, 0xFF4524, 14.0F, 11.0F,
				2, 14, 24, 42, 0F, 0F, 0, false, true, Potion.damageBoost.id, 3000, 2, "狂暴肾上腺"));
		regItem(ModItems.syringe_awesome, -1, new IngredientProfile("全能针", CAT_NUCLEAR, 0xFFD94D, 10.0F, 18.0F,
				20, 12, 10, 16, 0F, 50.0F, 25, true, false, Potion.damageBoost.id, 3600, 2, "全能激发"));
		regItem(ModItems.syringe_mkunicorn, -1, new IngredientProfile("虹光针", CAT_NUCLEAR, 0xFF8CFF, 12.0F, 18.0F,
				28, 12, 6, 12, 0F, 60.0F, 30, true, false, Potion.moveSpeed.id, 3600, 2, "虹光涌动"));
		regItem(ModItems.med_bag, -1, new IngredientProfile("医疗包", CAT_HERB, 0xF2F7FA, 1.0F, 14.0F,
				10, 10, 18, 2, 0F, 40.0F, 5, false, false, Potion.regeneration.id, 2400, 1, "战地急救"));
		regItem(ModItems.bottle_cherry, -1, new IngredientProfile("樱桃核子", CAT_FRUIT, 0xD92B48, 7.0F, 15.0F,
				36, 16, 8, 8, 0.4F, 0F, 0, false, false, Potion.moveSpeed.id, 2400, 0, "樱桃核子香"));
		regItem(ModItems.bottle_rad, -1, new IngredientProfile("辐射可乐", CAT_NUCLEAR, 0x52FF6B, 14.0F, 16.0F,
				26, 14, 12, 20, 4.5F, 0F, 30, true, false, Potion.digSpeed.id, 3600, 1, "绿光气泡"));
		regItem(ModItems.chocolate_milk, -1, new IngredientProfile("可可奶", CAT_FRUIT, 0x7A4B2E, -2.0F, 15.0F,
				38, 4, 14, -8, 0F, 18.0F, 0, false, false, Potion.regeneration.id, 1400, 0, "丝滑可可奶"));
		regItem(ModItems.chocolate, -1, new IngredientProfile("黑巧", CAT_FRUIT, 0x54301C, 4.0F, 14.0F,
				32, 4, 22, 2, 0F, 0F, 0, false, false, Potion.moveSpeed.id, 1800, 0, "醇苦巧克力"));
		regItem(ModItems.apple_euphemium, -1, new IngredientProfile("粉红圣果", CAT_NUCLEAR, 0xFF8CE8, 16.0F, 22.0F,
				38, 12, 4, 10, 0F, 120.0F, 80, true, false, Potion.resistance.id, 4800, 2, "粉红奇点"));
		regItem(ModItems.balefire_scrambled, -1, new IngredientProfile("野火煎蛋", CAT_NUCLEAR, 0x8CFF45, 16.0F, 11.0F,
				12, 10, 16, 40, 4.0F, 0F, 10, true, true, Potion.fireResistance.id, 3600, 0, "绿焰焦蛋"));
		regItem(ModItems.balefire_and_ham, -1, new IngredientProfile("野火火腿", CAT_NUCLEAR, 0x78E642, 18.0F, 13.0F,
				14, 10, 16, 42, 5.0F, 0F, 15, true, true, Potion.damageBoost.id, 3600, 1, "绿焰炙肉"));
		regItem(ModItems.bottle_mercury, -1, new IngredientProfile("水银", CAT_TOXIC, 0xC8D2DC, 12.0F, -10.0F,
				0, 14, 34, 24, 0F, 0F, 0, false, false, Potion.resistance.id, 2400, 1, "液态重金属"));
		regItem(ModItems.med_ipecac, -1, new IngredientProfile("吐根剂", CAT_TOXIC, 0x8AA64E, 2.0F, -12.0F,
				0, 34, 44, 12, 0F, 35.0F, 0, false, false, Potion.confusion.id, 400, 0, "强力催吐"));
		regItem(ModItems.biomass, -1, new IngredientProfile("生质", CAT_GRAIN, 0x5B8C3B, 11.0F, 5.0F,
				12, 12, 20, 6, 0F, 0F, 0, false, false, -1, 0, 0, "粗犷草青"));
		regItem(ModItems.sulfur, -1, new IngredientProfile("硫火", CAT_NUCLEAR, 0xE6E045, 8.0F, -4.0F,
				0, 14, 24, 38, 0F, 0F, 0, false, true, Potion.fireResistance.id, 1800, 0, "硫磺焦辛"));
		regItem(ModItems.niter, -1, new IngredientProfile("硝霜", CAT_NUCLEAR, 0xE0E5EC, 6.0F, 2.0F,
				4, 12, 16, 26, 0F, 0F, 0, false, false, Potion.digSpeed.id, 1800, 0, "冰凉硝感"));
		regItem(ModItems.powder_cobalt, -1, new IngredientProfile("钴蓝", CAT_NUCLEAR, 0x3D6BFF, 10.0F, 8.0F,
				4, 10, 18, 22, 1.5F, 0F, 0, true, false, Potion.resistance.id, 2400, 1, "钴蓝电离"));
		regItem(ModItems.powder_uranium, -1, new IngredientProfile("铀光", CAT_NUCLEAR, 0x52FF4D, 16.0F, 6.0F,
				4, 12, 20, 28, 6.0F, 0F, 0, true, false, Potion.damageBoost.id, 2400, 1, "荧光铀韵"));
		regItem(ModItems.powder_plutonium, -1, new IngredientProfile("钚焰", CAT_NUCLEAR, 0x45D9A8, 20.0F, 8.0F,
				2, 14, 24, 36, 12.0F, 0F, 0, true, true, Potion.damageBoost.id, 3000, 1, "裂变烈息"));
		regItem(ModItems.powder_schrabidium, -1, new IngredientProfile("Sa蓝", CAT_NUCLEAR, 0x42F5FF, 22.0F, 16.0F,
				12, 10, 14, 28, 5.0F, 0F, 25, true, false, Potion.resistance.id, 3600, 1, "超重核辉光"));
		regItem(ModItems.egg_balefire_shard, -1, new IngredientProfile("野火", CAT_NUCLEAR, 0x7CFF3B, 28.0F, 12.0F,
				0, 8, 20, 56, 14.0F, 0F, 0, true, true, Potion.fireResistance.id, 4800, 0, "翠焰灼心"));
		regItem(ModItems.ingot_euphemium, -1, new IngredientProfile("粉红奇点", CAT_NUCLEAR, 0xFF8CE8, 18.0F, 24.0F,
				36, 12, 6, 12, 0F, 50.0F, 50, true, false, Potion.resistance.id, 4800, 2, "不可名状甘美"));
		regItem(ModItems.coffee, -1, new IngredientProfile("浓缩咖啡", CAT_HERB, 0x4D2F1D, 4.0F, 12.0F,
				8, 6, 32, 8, 0F, 0F, 0, false, false, Potion.moveSpeed.id, 2400, 1, "浓焙提神"));
		regItem(ModItems.coffee_radium, -1, new IngredientProfile("镭光咖啡", CAT_NUCLEAR, 0x62FF8E, 8.0F, 14.0F,
				10, 8, 28, 14, 1.5F, 0F, 0, true, false, Potion.digSpeed.id, 3600, 1, "夜光咖啡因"));
		regItem(ModItems.canteen_vodka, -1, new IngredientProfile("军壶伏特加", CAT_GRAIN, 0xDCE6EC, 24.0F, 11.0F,
				6, 4, 10, 28, 0F, 0F, 0, false, false, Potion.damageBoost.id, 1800, 1, "战壕烈酒"));
		regItem(ModItems.glyphid_meat, -1, new IngredientProfile("虫肉", CAT_TOXIC, 0x7D4234, 6.0F, -14.0F,
				2, 20, 32, 26, 0F, 0F, 0, false, false, Potion.damageBoost.id, 1800, 1, "野性腥膻"));

		// ==================== 5B. HBM 废土植物、烟草、芥子柳与特色消耗品 ====================
		Item flowerItem = ModBlocks.plant_flower != null ? Item.getItemFromBlock(ModBlocks.plant_flower) : null;
		Item tallItem = ModBlocks.plant_tall != null ? Item.getItemFromBlock(ModBlocks.plant_tall) : null;
		Item mushItem = ModBlocks.mush != null ? Item.getItemFromBlock(ModBlocks.mush) : null;

		// 大麻（草本飞叶：松弛抗性、低辣微苦清香）
		IngredientProfile weedProfile = new IngredientProfile("飞叶", CAT_HERB, 0x45A849, 6.0F, 13.0F,
				12, 8, 22, 4, 0F, 0F, 5, false, false, Potion.resistance.id, 2400, 0, "飞叶松弛");
		regItem(flowerItem, EnumFlowerType.WEED.ordinal(), weedProfile);
		regItem(tallItem, EnumTallFlower.WEED.ordinal(), weedProfile);

		// 烟草 & 烟叶 & 香烟（重泥煤烟熏烈酒 / 废土老兵风味）
		regItem(flowerItem, EnumFlowerType.TOBACCO.ordinal(), new IngredientProfile("烟草", CAT_HERB, 0x7D5A36, 7.0F, 9.0F,
				6, 6, 30, 18, 0F, 0F, 0, false, false, Potion.resistance.id, 1800, 0, "草本烟熏"));
		regItem(ModItems.plant_item, EnumPlantType.TOBACCO.ordinal(), new IngredientProfile("烟叶", CAT_HERB, 0x8F6232, 9.0F, 13.0F,
				10, 4, 28, 20, 0F, 0F, 0, false, false, Potion.damageBoost.id, 2000, 0, "焦烤烟叶"));
		regItem(ModItems.cigarette, -1, new IngredientProfile("老烟枪", CAT_HERB, 0xA88563, 10.0F, 6.0F,
				2, 8, 36, 28, 0F, 0F, 0, false, true, Potion.damageBoost.id, 2400, 1, "焦油烟韵"));

		// 富集镉的芥子柳 & 芥子柳叶 & 镉粉（重金属清冷草本 + 强力抑辐协同）
		int radxId = HbmPotion.radx != null ? HbmPotion.radx.id : Potion.resistance.id;
		IngredientProfile cdPlantProfile = new IngredientProfile("镉柳", CAT_NUCLEAR, 0x4A9E7E, 8.0F, 12.0F,
				6, 16, 24, 14, 0F, 28.0F, 0, false, false, radxId, 2800, 0, "镉韵清冷");
		regItem(flowerItem, EnumFlowerType.CD0.ordinal(), cdPlantProfile);
		regItem(flowerItem, EnumFlowerType.CD1.ordinal(), cdPlantProfile);
		regItem(tallItem, EnumTallFlower.CD2.ordinal(), cdPlantProfile);
		regItem(tallItem, EnumTallFlower.CD3.ordinal(), cdPlantProfile);
		regItem(tallItem, EnumTallFlower.CD4.ordinal(), cdPlantProfile);
		regItem(ModItems.plant_item, EnumPlantType.MUSTARDWILLOW.ordinal(), new IngredientProfile("富镉柳叶", CAT_NUCLEAR, 0x3CB892, 10.0F, 15.0F,
				8, 18, 22, 16, 0F, 45.0F, 5, false, false, radxId, 3600, 0, "富镉抑辐"));
		regItem(ModItems.powder_cadmium, -1, new IngredientProfile("镉霜", CAT_NUCLEAR, 0x7099A8, 8.0F, 8.0F,
				0, 14, 26, 20, 0F, 35.0F, 0, false, false, radxId, 3000, 0, "重金属冷冽"));

		// 毛地黄（强心花草，药理萃取极品） & 颠茄（暗影迷幻草，隐身+夜视）
		regItem(flowerItem, EnumFlowerType.FOXGLOVE.ordinal(), new IngredientProfile("毛地黄", CAT_HERB, 0xB84FA8, 6.0F, 14.0F,
				14, 12, 24, 6, 0F, 10.0F, 0, false, false, Potion.regeneration.id, 1800, 1, "强心花露"));
		regItem(flowerItem, EnumFlowerType.NIGHTSHADE.ordinal(), new IngredientProfile("颠茄", CAT_HERB, 0x5B2E8A, 9.0F, 11.0F,
				8, 16, 30, 12, 0F, 0F, 8, false, false, Potion.invisibility.id, 2400, 0, "暗影迷幻"));

		// 发光真菌（核爆菌菇：切伦科夫幽光 + 夜视） & 草药膏
		regItem(mushItem, -1, new IngredientProfile("核菌", CAT_NUCLEAR, 0x5CFF7A, 9.0F, 13.0F,
				10, 10, 18, 12, 0.8F, 0F, 12, true, false, Potion.nightVision.id, 3000, 0, "荧光菌香"));
		regItem(ModItems.pill_herbal, -1, new IngredientProfile("百草膏", CAT_HERB, 0x4BB85C, 3.0F, 16.0F,
				12, 10, 22, 4, 0F, 35.0F, 0, false, false, Potion.regeneration.id, 1600, 1, "百草凝露"));

		// HBM 特色果蔬甜点：柠檬 / 棉花糖 / 铅苹果 / Sa苹果
		regItem(ModItems.lemon, -1, new IngredientProfile("鲜柠", CAT_FRUIT, 0xF5E342, 7.0F, 14.0F,
				16, 36, 4, 4, 0F, 0F, 0, false, false, Potion.moveSpeed.id, 1800, 0, "鲜柠柑香"));
		regItem(ModItems.cotton_candy, -1, new IngredientProfile("云糖", CAT_FRUIT, 0xFF99CC, 8.0F, 12.0F,
				46, 4, 0, -4, 0F, 0F, 0, false, false, Potion.moveSpeed.id, 2000, 0, "绵甜云雾"));
		regItem(ModItems.apple_lead, -1, new IngredientProfile("铅苹", CAT_NUCLEAR, 0x697080, 10.0F, 11.0F,
				14, 14, 18, 10, 0F, 45.0F, 0, false, false, Potion.resistance.id, 3000, 1, "铅盾果香"));
		regItem(ModItems.apple_schrabidium, -1, new IngredientProfile("Sa圣果", CAT_NUCLEAR, 0x3DF2FF, 20.0F, 24.0F,
				32, 12, 8, 18, 3.0F, 0F, 60, true, false, Potion.resistance.id, 4800, 2, "超重圣果"));

		// ==================== 6. 原版冰/奶/甜点/宝石扩展 ====================
		regItem(Items.milk_bucket, -1, new IngredientProfile("奶昔", CAT_FRUIT, 0xF7F5EE, -4.0F, 12.0F,
				30, 2, 4, -8, 0F, 12.0F, 0, false, false, Potion.regeneration.id, 600, 0, "丝滑奶香"));
		regItem(Items.bread, -1, new IngredientProfile("黑麦", CAT_GRAIN, 0xC48F47, 11.0F, 11.0F,
				18, 6, 12, 6, 0F, 0F, 0, false, false, Potion.field_76443_y.id, 40, 0, "烘焙麦香"));
		regItem(Items.cookie, -1, new IngredientProfile("曲奇", CAT_FRUIT, 0xB87E40, 7.0F, 10.0F,
				28, 4, 12, 4, 0F, 0F, 0, false, false, Potion.moveSpeed.id, 1200, 0, "甜脆饼香"));
		regItem(Items.snowball, -1, new IngredientProfile("冰镇", CAT_FRUIT, 0xD9F4FF, -2.0F, 9.0F,
				6, 8, 2, -10, 0F, 0F, 0, false, false, Potion.fireResistance.id, 1200, 0, "冰爽沁喉"));
		regItem(Item.getItemFromBlock(Blocks.ice), -1, new IngredientProfile("冰魄", CAT_FRUIT, 0x9CE0FF, -2.0F, 11.0F,
				6, 10, 2, -12, 0F, 0F, 0, false, false, Potion.fireResistance.id, 2000, 0, "极寒清冽"));
		regItem(Item.getItemFromBlock(Blocks.packed_ice), -1, new IngredientProfile("永冻", CAT_FRUIT, 0x7DC8FF, 0.0F, 13.0F,
				6, 10, 4, -14, 0F, 0F, 0, false, false, Potion.fireResistance.id, 3000, 0, "万年冰封"));
		regItem(Items.ender_pearl, -1, new IngredientProfile("末影", CAT_NUCLEAR, 0x228C7A, 12.0F, 12.0F,
				8, 12, 16, 20, 0F, 0F, 15, true, false, Potion.nightVision.id, 3000, 0, "虚空幽香"));
		regItem(Items.emerald, -1, new IngredientProfile("翡翠", CAT_HERB, 0x3CE074, 4.0F, 13.0F,
				12, 12, 10, 6, 0F, 0F, 20, false, false, Potion.digSpeed.id, 2400, 1, "宝石清韵"));

		// ==================== 7. MNGA 附属 & 塔科夫食物联动 ====================
		regItem(com.makentmgreatagain.init.ModItems.crystal_xen, -1, new IngredientProfile("稳态X", CAT_NUCLEAR, 0x6B52FF, 16.0F, 18.0F,
				18, 12, 10, 18, 1.0F, 0F, 40, true, false, Potion.digSpeed.id, 3600, 1, "异星晶韵"));
		regItem(com.makentmgreatagain.init.ModItems.crystal_xen_unstable, -1, new IngredientProfile("狂躁X", CAT_NUCLEAR, 0xB84DFF, 22.0F, 14.0F,
				10, 16, 14, 30, 4.0F, 0F, 60, true, true, Potion.moveSpeed.id, 3600, 2, "不稳态跃迁"));
		regItem(com.makentmgreatagain.init.ModItems.ingot_helicopter, -1, new IngredientProfile("曼巴", CAT_NUCLEAR, 0x9F4DFF, 14.0F, 18.0F,
				14, 10, 12, 24, 0F, 20.0F, 24, true, false, Potion.jump.id, 3600, 2, "紫金荣光"));
		regItem(com.makentmgreatagain.init.ModItems.nugget_helicopter, -1, new IngredientProfile("牢大", CAT_NUCLEAR, 0xB070FF, 10.0F, 14.0F,
				12, 10, 10, 18, 0F, 10.0F, 12, true, false, Potion.jump.id, 2400, 1, "紫金回响"));
		regItem(com.makentmgreatagain.init.ModItems.powder_salt, -1, new IngredientProfile("海盐", CAT_FRUIT, 0xEEF4F7, 2.0F, 10.0F,
				-4, 16, 8, 6, 0F, 0F, 0, false, false, Potion.waterBreathing.id, 2400, 0, "海盐提鲜"));

		regItem(com.makentmgreatagain.init.ModTarkovFood.get("pack_sugar"), -1, new IngredientProfile("方糖", CAT_GRAIN, 0xFFF9EC, 14.0F, 12.0F,
				38, 2, 0, 2, 0F, 0F, 0, false, false, Potion.moveSpeed.id, 1800, 0, "诺文斯克甘甜"));
		regItem(com.makentmgreatagain.init.ModTarkovFood.get("bar_alyonka"), -1, new IngredientProfile("阿廖卡", CAT_FRUIT, 0x6E3F24, 6.0F, 15.0F,
				34, 4, 20, 4, 0F, 0F, 0, false, false, Potion.regeneration.id, 1200, 0, "浓醇牛奶巧"));
		regItem(com.makentmgreatagain.init.ModTarkovFood.get("can_condensed_milk"), -1, new IngredientProfile("炼乳", CAT_FRUIT, 0xFAF1D6, -2.0F, 15.0F,
				42, 2, 2, -6, 0F, 10.0F, 0, false, false, Potion.regeneration.id, 1200, 0, "苏维埃奶香"));
		regItem(com.makentmgreatagain.init.ModTarkovFood.get("bottle_moonshine"), -1, new IngredientProfile("月光私酒", CAT_GRAIN, 0xE8F4FA, 32.0F, 14.0F,
				8, 4, 10, 34, 0F, 0F, 0, false, true, Potion.damageBoost.id, 2400, 1, "六次精馏"));
		regItem(com.makentmgreatagain.init.ModTarkovFood.get("bottle_vodka"), -1, new IngredientProfile("塔科夫伏特加", CAT_GRAIN, 0xE6EEF2, 24.0F, 12.0F,
				6, 4, 10, 26, 0F, 0F, 0, false, false, Potion.resistance.id, 1800, 0, "火焰之水"));
		regItem(com.makentmgreatagain.init.ModTarkovFood.get("bottle_whiskey"), -1, new IngredientProfile("桦炭威士忌", CAT_WOOD, 0xC97A2B, 22.0F, 15.0F,
				14, 6, 18, 20, 0F, 0F, 0, false, false, Potion.resistance.id, 2400, 1, "白桦炭滤"));
		regItem(com.makentmgreatagain.init.ModTarkovFood.get("bottle_beer"), -1, new IngredientProfile("街区精酿", CAT_GRAIN, 0xE0A838, 8.0F, 13.0F,
				18, 8, 16, 4, 0F, 0F, 0, false, false, Potion.digSpeed.id, 1800, 0, "绵密麦泡"));
		regItem(com.makentmgreatagain.init.ModTarkovFood.get("bread_baguette"), -1, new IngredientProfile("法棍", CAT_GRAIN, 0xD19C54, 10.0F, 12.0F,
				16, 6, 10, 4, 0F, 0F, 0, false, false, Potion.field_76443_y.id, 60, 0, "法式烘焙麦香"));

		// 矿辞通配（兼容跨模组作物与粉末）
		regOre("cropWheat", ITEMS.get(new ItemKey(Items.wheat, -1)));
		regOre("cropPotato", ITEMS.get(new ItemKey(Items.potato, -1)));
		regOre("cropApple", ITEMS.get(new ItemKey(Items.apple, -1)));
		regOre("logWood", ITEMS.get(new ItemKey(Item.getItemFromBlock(Blocks.log), -1)));
		regOre("plankWood", ITEMS.get(new ItemKey(Item.getItemFromBlock(Blocks.planks), -1)));
		regOre("dustSulfur", ITEMS.get(new ItemKey(ModItems.sulfur, -1)));
		regOre("dustUranium", ITEMS.get(new ItemKey(ModItems.powder_uranium, -1)));
		regOre("dustCobalt", ITEMS.get(new ItemKey(ModItems.powder_cobalt, -1)));
	}

	public static void regFluid(FluidType type, FluidProfile profile) {
		if(type == null || profile == null) return;
		FLUIDS.put(type.getName(), profile);
	}

	public static void regItem(Item item, int meta, IngredientProfile profile) {
		if(item == null || profile == null) return;
		ITEMS.put(new ItemKey(item, meta), profile);
	}

	public static void regOre(String oreName, IngredientProfile profile) {
		if(oreName == null || profile == null) return;
		ORES.put(oreName, profile);
	}

	/** 任意流体都能拿到独特且有意思的档案：优先查表，未显式注册的流体按全部 HBM 流体特性 + 温度 + 名称动态生成。 */
	public static FluidProfile resolveFluid(FluidType type) {
		init();
		if(type == null || type == Fluids.NONE) {
			return FLUIDS.get(Fluids.WATER.getName());
		}
		FluidProfile direct = FLUIDS.get(type.getName());
		if(direct != null) return direct;

		int color = type.getColor();
		if((color & 0xFFFFFF) == 0) color = 0x7EB8D9;
		String name = type.getName() != null ? type.getName() : "";
		int hash = Math.abs(name.hashCode());
		int temp = type.temperature;

		boolean amat = hasTraitNamed(type, "amat");
		boolean plasma = hasTraitNamed(type, "plasma") || name.contains("PLASMA");
		boolean rad = type.hasTrait(FT_VentRadiation.class);
		boolean corr = type.hasTrait(FT_Corrosive.class);
		boolean poison = type.hasTrait(FT_Toxin.class) || type.hasTrait(FT_Poison.class);
		boolean comb = type.hasTrait(FT_Combustible.class) || type.hasTrait(FT_Flammable.class);
		boolean delicious = hasTraitNamed(type, "delicious");
		boolean gaseous = hasTraitNamed(type, "gaseous") || hasTraitNamed(type, "gaseous_art");
		boolean viscous = hasTraitNamed(type, "viscous");
		boolean pwrMod = type.hasTrait(FT_PWRModerator.class);
		boolean phero = type.hasTrait(FT_Pheromone.class);
		boolean cryo = temp <= -50;
		boolean molten = temp >= 300;

		// 1) 反物质流体：终极奇点特调
		if(amat) {
			return new FluidProfile(shortFluidPrefix(type, "反物质"), color, 72.0F, 14.0F,
					12, 16, 16, 56, 14.0F, 0F, 80, true, true, false,
					Potion.damageBoost.id, 4200, 2, "反物质湮灭");
		}
		// 2) 等离子体流体：恒星聚变特调
		if(plasma) {
			return new FluidProfile(shortFluidPrefix(type, "等离子"), color, 58.0F, 15.0F,
					8, 14, 14, 52, 6.5F, 0F, 50, true, false, false,
					Potion.fireResistance.id, 4800, 0, "恒星聚变");
		}

		// 3) 综合全部流体特性动态合成基础参数与专属词条
		float baseAbv = 6.0F;
		float harmony = 10.0F;
		int sweet = 8 + (hash % 8);
		int sour = 8 + ((hash >> 3) % 8);
		int bitter = 10 + ((hash >> 6) % 8);
		int spicy = 8 + ((hash >> 9) % 8);
		float radAdd = 0.0F;
		float cleanse = 0.0F;
		int xp = 0;
		boolean glow = false;
		int pot = -1;
		int potDur = 2200;
		int potAmp = 0;
		String tag = "特异基底";

		if(delicious) {
			baseAbv += 6.0F; harmony += 10.0F; sweet += 20;
			pot = Potion.regeneration.id; potDur = 2400; tag = "佳肴原液";
		}
		if(phero) {
			baseAbv += 16.0F; harmony += 4.0F; spicy += 18; xp += 12;
			pot = Potion.damageBoost.id; potDur = 2800; potAmp = 1; tag = "生物费洛蒙";
		}
		if(pwrMod) {
			harmony += 5.0F; cleanse += 20.0F;
			pot = Potion.resistance.id; potDur = 2800; tag = "中子慢化";
		}
		if(rad) {
			FT_VentRadiation vr = type.getTrait(FT_VentRadiation.class);
			float rmb = vr != null ? vr.getRadPerMB() : 0.02F;
			radAdd += Math.min(24.0F, Math.max(1.5F, rmb * 180.0F));
			baseAbv += 14.0F; spicy += 16; xp += 15; glow = true;
			pot = Potion.nightVision.id; potDur = 3200; tag = "放射同位素";
		}
		if(comb) {
			FT_Combustible fc = type.getTrait(FT_Combustible.class);
			long energy = fc != null ? fc.getCombustionEnergy() : 100_000L;
			float fuelScale = Math.min(34.0F, 14.0F + (float) Math.log10(Math.max(10.0D, energy)) * 3.0F);
			baseAbv += fuelScale; spicy += 24;
			if(pot < 0) { pot = Potion.moveSpeed.id; potDur = 2600; potAmp = energy >= 500_000L ? 1 : 0; }
			tag = "高能烈燃";
		}
		if(corr) {
			FT_Corrosive fc = type.getTrait(FT_Corrosive.class);
			int rating = fc != null ? fc.getRating() : 30;
			sour += Math.min(60, 28 + rating / 2);
			spicy += 16; harmony -= 6.0F;
			pot = Potion.digSpeed.id; potDur = 2600; potAmp = rating >= 60 ? 1 : 0; tag = "强酸蚀喉";
		}
		if(poison) {
			bitter += 24; spicy += 14; harmony -= 7.0F;
			if(pot < 0) { pot = Potion.damageBoost.id; potDur = 2400; potAmp = 1; }
			tag = "毒雾辛烈";
		}
		if(cryo) {
			spicy = Math.max(0, spicy - 16); sweet += 8; harmony += 4.0F;
			if(pot < 0) { pot = Potion.fireResistance.id; potDur = 3200; }
			tag = "冰晶极寒";
		} else if(molten) {
			baseAbv += 16.0F; spicy += 28; glow = true; xp += 10;
			if(pot < 0) { pot = Potion.fireResistance.id; potDur = 3600; }
			tag = "熔融炽烈";
		}
		if(gaseous) {
			bitter = Math.max(0, bitter - 6); sour += 10;
			if(pot < 0) { pot = Potion.jump.id; potDur = 2400; potAmp = 1; }
			if("特异基底".equals(tag)) tag = "高压气泡";
		}
		if(viscous) {
			sweet += 6; bitter += 8;
			if(pot < 0) { pot = Potion.resistance.id; potDur = 2400; }
			if("特异基底".equals(tag)) tag = "厚重挂杯";
		}
		if(pot < 0) {
			int[] fallbackPots = new int[] {
					Potion.moveSpeed.id, Potion.digSpeed.id, Potion.resistance.id,
					Potion.jump.id, Potion.waterBreathing.id, Potion.nightVision.id
			};
			pot = fallbackPots[hash % fallbackPots.length];
		}

		return new FluidProfile(shortFluidPrefix(type, "异液"), color, Math.min(75.0F, baseAbv), harmony,
				sweet, sour, bitter, spicy, radAdd, cleanse, xp, glow, (poison || corr), false,
				pot, potDur, potAmp, tag);
	}

	/** 抽取任意基底流体基于自身特性（反物质/等离子/超低温/高温/易燃/气体/黏稠/美味等）的额外衍生药效。 */
	public static List<BrewEffect> extractFluidExtraEffects(FluidType type) {
		List<BrewEffect> extras = new ArrayList<BrewEffect>();
		if(type == null || type == Fluids.NONE) return extras;
		String name = type.getName() != null ? type.getName() : "";

		if(hasTraitNamed(type, "amat")) {
			extras.add(new BrewEffect(Potion.resistance.id, 20 * 240, 1));
			extras.add(new BrewEffect(Potion.moveSpeed.id, 20 * 240, 1));
			extras.add(new BrewEffect(Potion.digSpeed.id, 20 * 240, 1));
		} else if(hasTraitNamed(type, "plasma") || name.contains("PLASMA")) {
			extras.add(new BrewEffect(Potion.damageBoost.id, 20 * 210, 1));
			extras.add(new BrewEffect(Potion.digSpeed.id, 20 * 210, 1));
		} else if(type == Fluids.DEATH) {
			extras.add(new BrewEffect(Potion.resistance.id, 20 * 210, 1));
			extras.add(new BrewEffect(Potion.nightVision.id, 20 * 240, 0));
		} else if(type == Fluids.ENDERJUICE) {
			extras.add(new BrewEffect(Potion.jump.id, 20 * 210, 1));
		} else if(type == Fluids.NITAN) {
			extras.add(new BrewEffect(Potion.digSpeed.id, 20 * 210, 1));
			extras.add(new BrewEffect(Potion.jump.id, 20 * 180, 1));
		} else if(type == Fluids.LAVA) {
			extras.add(new BrewEffect(Potion.damageBoost.id, 20 * 180, 1));
		} else if(type == Fluids.FISHOIL) {
			extras.add(new BrewEffect(Potion.nightVision.id, 20 * 200, 0));
		}

		if(type.temperature <= -50) {
			extras.add(new BrewEffect(Potion.fireResistance.id, 20 * 180, 0));
			extras.add(new BrewEffect(Potion.moveSpeed.id, 20 * 150, 0));
		} else if(type.temperature >= 300) {
			extras.add(new BrewEffect(Potion.fireResistance.id, 20 * 200, 0));
			extras.add(new BrewEffect(Potion.damageBoost.id, 20 * 160, 0));
		}
		if(hasTraitNamed(type, "delicious")) {
			extras.add(new BrewEffect(Potion.field_76444_x.id, 20 * 160, 0));
		}
		if(hasTraitNamed(type, "gaseous") || hasTraitNamed(type, "gaseous_art")) {
			extras.add(new BrewEffect(Potion.moveSpeed.id, 20 * 140, 0));
		}
		if(hasTraitNamed(type, "viscous")) {
			extras.add(new BrewEffect(Potion.resistance.id, 20 * 150, 0));
		}
		if(type.hasTrait(FT_Combustible.class) || type.hasTrait(FT_Flammable.class)) {
			extras.add(new BrewEffect(Potion.damageBoost.id, 20 * 150, 0));
		}
		return extras;
	}

	/**
	 * 按特性注册名安全查询流体特性，不直接硬引用 {@code FluidTraitSimple$FT_Gaseous} 等内部类，
	 * 兼容 NTM 本体与 NTM: Space（后者将 {@code FT_Gaseous} 移至顶层类）。
	 */
	private static boolean hasTraitNamed(FluidType type, String traitName) {
		if(type == null || traitName == null) return false;
		Class<? extends FluidTrait> clazz = FluidTrait.traitNameMap.get(traitName);
		return clazz != null && type.hasTrait(clazz);
	}

	private static String shortFluidPrefix(FluidType type, String fallback) {
		try {
			String ln = type.getLocalizedName();
			if(ln != null) {
				ln = ln.replaceAll("§.", "").trim();
				if(ln.length() >= 2 && ln.length() <= 3) return ln;
				if(ln.length() > 3) return ln.substring(0, 2);
			}
		} catch(Throwable ignored) {}
		return fallback;
	}

	/**
	 * 判定物品是否允许放入自由配料槽（SLOT_ING_1..3）：
	 * 禁止一切实体方块与机器，仅允许纯物品及植物/花草/真菌（大麻、烟草、毛地黄、颠茄、芥子柳、蘑菇、发光真菌）。
	 * 注意：陈酿器皿槽（SLOT_CATALYST）仍允许放木头、石头、黑曜石、钢桶、冰块等器皿方块。
	 */
	public static boolean isAllowedIngredient(ItemStack stack) {
		if(stack == null || stack.getItem() == null) return false;
		if(stack.getItem() instanceof ItemBlock) {
			Block b = Block.getBlockFromItem(stack.getItem());
			return b instanceof BlockBush
					|| (ModBlocks.plant_flower != null && b == ModBlocks.plant_flower)
					|| (ModBlocks.plant_tall != null && b == ModBlocks.plant_tall)
					|| (ModBlocks.mush != null && b == ModBlocks.mush);
		}
		return true;
	}

	/** 任意合法原料物品都能解析风味：优先成品酒复酿与精确表，再查矿辞与药水/辐射/食物/物品特征兜底。 */
	public static IngredientProfile resolveIngredient(ItemStack stack) {
		init();
		if(stack == null || stack.getItem() == null) return null;
		Item item = stack.getItem();
		int meta = stack.getItemDamage();

		// 0) 已酿好的成品酒瓶投入配料槽：继承其液色、酒精度、风味、辐射/清辐与经验（药效由 BrewEngine 选一半以上继续叠加）
		if(ItemIndustrialBottle.isFilled(stack)) {
			BrewData child = BrewData.fromStack(stack);
			if(child != null) {
				String shortName = shortLabel(stack, "陈酿");
				float abvAdd = Math.max(4.0F, Math.min(34.0F, child.abv * 0.38F));
				// 克制复酿的基础和谐度（避免多瓶相加无脑锁死 S+；差酒复酿反而拉低和谐度）
				float harmAdd = Math.max(-8.0F, Math.min(7.0F, 1.5F + (child.score - 65.0F) * 0.16F));
				return new IngredientProfile(shortName, CAT_HERB, child.color, abvAdd, harmAdd,
						Math.round(child.sweet * 0.42F), Math.round(child.sour * 0.42F),
						Math.round(child.bitter * 0.42F), Math.round(child.spicy * 0.42F),
						child.residualRad * 0.55F, child.cleanseRad * 0.55F,
						Math.round(child.xpBonus * 0.55F), child.cherenkovGlow, child.igniteBurp,
						-1, 0, 0, "复酿勾兑");
			}
		}

		IngredientProfile exact = ITEMS.get(new ItemKey(item, meta));
		if(exact != null) return exact;
		IngredientProfile wild = ITEMS.get(new ItemKey(item, -1));
		if(wild != null) return wild;

		int[] oreIds = OreDictionary.getOreIDs(stack);
		for(int i = 0; i < oreIds.length; i++) {
			String name = OreDictionary.getOreName(oreIds[i]);
			IngredientProfile oreProf = ORES.get(name);
			if(oreProf != null) return oreProf;
		}

		// 通用自由度兜底：根据实际投入物品的药水/辐射/食物/矿辞/名称特征动态推导成分，避免千篇一律
		// 1) 原版药水瓶：直接抽取其真实药水颜色与主效果
		if(item instanceof ItemPotion) {
			@SuppressWarnings("unchecked")
			List<PotionEffect> potList = ((ItemPotion) item).getEffects(stack);
			if(potList != null && !potList.isEmpty()) {
				PotionEffect first = potList.get(0);
				int pid = first.getPotionID();
				int col = (pid >= 0 && pid < Potion.potionTypes.length && Potion.potionTypes[pid] != null)
						? Potion.potionTypes[pid].getLiquidColor() : 0x8A5CFF;
				return new IngredientProfile("药露", CAT_HERB, col, 6.0F, 12.0F,
						16, 12, 14, 8, 0F, 0F, 6, false, false,
						pid, Math.max(1200, first.getDuration()), first.getAmplifier(), "药剂融合");
			}
		}

		// 2) 任意带辐射的物品：按实际活度分段映射不同强度与风味
		float itemRad = HazardSystem.getHazardLevelFromStack(stack, HazardRegistry.RADIATION);
		if(itemRad > 0.01F) {
			float radAdd = Math.min(28.0F, Math.max(0.4F, itemRad * 0.35F));
			int dur = (int) Math.min(6000, 1800 + itemRad * 80.0F);
			int amp = itemRad >= 15.0F ? 2 : (itemRad >= 3.0F ? 1 : 0);
			int pid = itemRad >= 8.0F ? Potion.damageBoost.id : (itemRad >= 2.0F ? Potion.digSpeed.id : Potion.nightVision.id);
			int xp = (int) Math.min(45, Math.max(4, itemRad * 1.5F));
			float abvAdd = Math.min(24.0F, 8.0F + (float) Math.log1p(itemRad) * 4.0F);
			int col = itemRad >= 10.0F ? 0x3BFF9E : 0x52E6FF;
			return new IngredientProfile("同位素", CAT_NUCLEAR, col, abvAdd, 6.0F,
					4, 10, 16, Math.min(45, 16 + (int) itemRad), radAdd, 0F, xp, true, itemRad >= 12.0F,
					pid, dur, amp, itemRad >= 10.0F ? "高能电离" : "微辐辛香");
		}

		// 3) 任意未显式注册的食物：依据实际饱食度、饱和度、肉类属性动态生成独立风味与药效
		if(item instanceof ItemFood) {
			ItemFood food = (ItemFood) item;
			int heal = Math.max(1, food.func_150905_g(stack));
			float sat = Math.max(0.1F, food.func_150906_h(stack));
			boolean meat = food.isWolfsFavoriteMeat();
			int hash = Math.abs((item.getUnlocalizedName() + ":" + meta).hashCode());
			int dur = Math.min(4800, 1200 + heal * 260 + (int) (sat * 600));
			int amp = (heal >= 8 || sat >= 0.8F) ? 1 : 0;
			int pid;
			String tag;
			int cat;
			int col;
			if(meat) {
				pid = (hash % 2 == 0) ? Potion.damageBoost.id : Potion.resistance.id;
				tag = "醇厚肉香";
				cat = CAT_GRAIN;
				col = 0xB86240;
			} else if(heal >= 6) {
				pid = (hash % 2 == 0) ? Potion.regeneration.id : Potion.field_76444_x.id; // 伤害吸收
				tag = "饱满佳肴";
				cat = CAT_FRUIT;
				col = 0xE0A84B;
			} else {
				pid = (hash % 3 == 0) ? Potion.moveSpeed.id : (hash % 3 == 1 ? Potion.jump.id : Potion.digSpeed.id);
				tag = "清甜食韵";
				cat = CAT_FRUIT;
				col = 0xD98A52;
			}
			String prefix = shortLabel(stack, meat ? "肉酿" : "鲜酿");
			return new IngredientProfile(prefix, cat, col, Math.min(16.0F, 4.0F + heal * 1.1F), 7.0F + Math.min(6.0F, heal * 0.6F),
					meat ? 8 : (14 + heal * 2), 6 + (hash % 12), meat ? 16 : 6, meat ? (14 + heal) : 4,
					0F, 0F, heal >= 6 ? 8 : 0, false, false, pid, dur, amp, tag);
		}

		// 4) 按矿辞类型动态推导（宝石/晶体、金属/矿粉、作物/蔬果、花草/染料等）
		for(int i = 0; i < oreIds.length; i++) {
			String ore = OreDictionary.getOreName(oreIds[i]);
			if(ore == null) continue;
			int h = Math.abs(ore.hashCode());
			if(ore.startsWith("gem") || ore.startsWith("crystal")) {
				int pid = (h % 3 == 0) ? Potion.digSpeed.id : (h % 3 == 1 ? Potion.nightVision.id : Potion.resistance.id);
				int col = 0x48D8E6 ^ ((h & 0x3F3F3F));
				return new IngredientProfile(shortLabel(stack, "晶萃"), CAT_HERB, col, 6.0F, 12.0F,
						12, 10, 8, 8, 0F, 5.0F, 18, true, false, pid, 3200, 1, "晶萃清韵");
			}
			if(ore.startsWith("crop") || ore.startsWith("listAllfruit") || ore.startsWith("listAllberry") || ore.startsWith("listAllveggie") || ore.startsWith("seed")) {
				int pid = (h % 3 == 0) ? Potion.regeneration.id : (h % 3 == 1 ? Potion.moveSpeed.id : Potion.jump.id);
				int col = 0x98C952 ^ ((h & 0x3F2F1F));
				return new IngredientProfile(shortLabel(stack, "田园"), CAT_FRUIT, col, 9.0F, 10.0F,
						22, 14, 6, 4, 0F, 0F, 0, false, false, pid, 2200, 0, "田园鲜果");
			}
			if(ore.startsWith("flower") || ore.startsWith("treeLeaves") || ore.startsWith("treeSapling") || ore.startsWith("dye")) {
				int pid = (h % 3 == 0) ? Potion.regeneration.id : (h % 3 == 1 ? Potion.waterBreathing.id : Potion.nightVision.id);
				int col = 0x7BC47F ^ ((h & 0x5F3F5F));
				return new IngredientProfile(shortLabel(stack, "花草"), CAT_HERB, col, 5.0F, 9.0F,
						14, 12, 16, 4, 0F, 0F, 4, false, false, pid, 2600, 0, "草木幽香");
			}
			if(ore.startsWith("ingot") || ore.startsWith("dust") || ore.startsWith("nugget") || ore.startsWith("plate")) {
				int pid = (h % 3 == 0) ? Potion.resistance.id : (h % 3 == 1 ? Potion.fireResistance.id : Potion.damageBoost.id);
				int amp = (ore.contains("Titanium") || ore.contains("Tungsten") || ore.contains("Diamond") || ore.contains("Gold") || ore.contains("Steel")) ? 1 : 0;
				int col = 0x8A9AA8 ^ ((h & 0x3F3F3F));
				return new IngredientProfile(shortLabel(stack, "矿冽"), CAT_NUCLEAR, col, 10.0F, 4.0F,
						4, 10, 22, 22, 0F, 8.0F, 6, false, false, pid, 2800, amp, "矿物醇冽");
			}
		}

		// 5) 其余任意材料：按物品自身哈希映射不同成分、颜色与风味，不重复千篇一律
		int hash = Math.abs((item.getUnlocalizedName() + ":" + meta).hashCode());
		int col = 0x484848 | (hash & 0x9F9F9F);
		int[] fallbackPots = new int[] {
				Potion.digSpeed.id, Potion.moveSpeed.id, Potion.resistance.id,
				Potion.fireResistance.id, Potion.jump.id, Potion.nightVision.id
		};
		String[] fallbackTags = new String[] { "矿物余韵", "工业辛香", "神秘奇味", "烈性干涩", "异质微苦", "冷冽回甘" };
		int idx = hash % fallbackPots.length;
		return new IngredientProfile(shortLabel(stack, "奇酿"), CAT_NEUTRAL, col, 5.0F + (hash % 8), 2.0F + (hash % 6),
				6 + (hash % 14), 6 + ((hash >> 3) % 14), 10 + ((hash >> 6) % 16), 8 + ((hash >> 9) % 16),
				0F, 0F, 4, false, false,
				fallbackPots[idx], 1800 + (hash % 4) * 400, 0, fallbackTags[idx]);
	}

	/** 抽取单件原料的额外联动药效（原版药水全效果 + 高阶/特色原料双效加成，决定具体等级与时长）。 */
	public static List<BrewEffect> extractExtraEffects(ItemStack stack) {
		List<BrewEffect> extras = new ArrayList<BrewEffect>();
		if(stack == null || stack.getItem() == null) return extras;
		Item item = stack.getItem();
		int meta = stack.getItemDamage();

		// 原版药水瓶：将其携带的全部药水效果完整融入酒液
		if(item instanceof ItemPotion) {
			@SuppressWarnings("unchecked")
			List<PotionEffect> potList = ((ItemPotion) item).getEffects(stack);
			if(potList != null) {
				for(int i = 0; i < potList.size(); i++) {
					PotionEffect pe = potList.get(i);
					extras.add(new BrewEffect(pe.getPotionID(), Math.max(1200, (int) (pe.getDuration() * 1.35F)), pe.getAmplifier()));
				}
			}
			return extras;
		}

		// 高阶特色原料附带专属第二/第三效果
		if(item == Items.golden_apple && meta == 0) {
			extras.add(new BrewEffect(Potion.field_76444_x.id, 20 * 180, 1)); // 伤害吸收 II
			extras.add(new BrewEffect(Potion.resistance.id, 20 * 150, 0));
		} else if(item == Items.golden_apple && meta == 1) {
			extras.add(new BrewEffect(Potion.field_76444_x.id, 20 * 300, 3)); // 伤害吸收 IV
			extras.add(new BrewEffect(Potion.regeneration.id, 20 * 180, 2));
			extras.add(new BrewEffect(Potion.fireResistance.id, 20 * 300, 0));
		} else if(item == Items.ghast_tear) {
			extras.add(new BrewEffect(Potion.field_76434_w.id, 20 * 240, 1)); // 生命提升 II
		} else if(item == Items.golden_carrot) {
			extras.add(new BrewEffect(Potion.moveSpeed.id, 20 * 180, 0));
		} else if(item == Items.blaze_powder || item == Items.magma_cream) {
			extras.add(new BrewEffect(Potion.damageBoost.id, 20 * 180, 1));
		} else if(item == ModItems.bottle_quantum || item == ModItems.bottle_sparkle) {
			extras.add(new BrewEffect(Potion.digSpeed.id, 20 * 240, 1));
			extras.add(new BrewEffect(Potion.jump.id, 20 * 200, 1));
		} else if(item == ModItems.radaway || item == ModItems.pill_herbal) {
			extras.add(new BrewEffect(Potion.field_76434_w.id, 20 * 210, 0)); // 生命提升
		} else if(item == ModItems.radaway_strong) {
			extras.add(new BrewEffect(Potion.regeneration.id, 20 * 180, 1));
			extras.add(new BrewEffect(Potion.field_76434_w.id, 20 * 240, 1));
		} else if(item == ModItems.radaway_flush) {
			extras.add(new BrewEffect(Potion.regeneration.id, 20 * 240, 2));
			extras.add(new BrewEffect(Potion.resistance.id, 20 * 240, 1));
			if(HbmPotion.radx != null) extras.add(new BrewEffect(HbmPotion.radx.id, 20 * 300, 0));
		} else if(item == ModItems.syringe_metal_super || item == ModItems.med_bag) {
			extras.add(new BrewEffect(Potion.field_76444_x.id, 20 * 240, 1));
			extras.add(new BrewEffect(Potion.resistance.id, 20 * 180, 0));
		} else if(item == ModItems.syringe_metal_medx) {
			extras.add(new BrewEffect(Potion.field_76444_x.id, 20 * 240, 1));
		} else if(item == ModItems.syringe_metal_psycho) {
			extras.add(new BrewEffect(Potion.moveSpeed.id, 20 * 210, 1));
			extras.add(new BrewEffect(Potion.resistance.id, 20 * 210, 0));
		} else if(item == ModItems.syringe_awesome || item == ModItems.syringe_mkunicorn) {
			extras.add(new BrewEffect(Potion.regeneration.id, 20 * 240, 1));
			extras.add(new BrewEffect(Potion.resistance.id, 20 * 240, 1));
			extras.add(new BrewEffect(Potion.digSpeed.id, 20 * 240, 1));
		} else if(item == ModItems.apple_lead) {
			extras.add(new BrewEffect(Potion.field_76444_x.id, 20 * 240, 1));
			if(HbmPotion.radx != null) extras.add(new BrewEffect(HbmPotion.radx.id, 20 * 240, 0));
		} else if(item == ModItems.apple_euphemium) {
			extras.add(new BrewEffect(Potion.regeneration.id, 20 * 300, 2));
			extras.add(new BrewEffect(Potion.field_76444_x.id, 20 * 300, 3));
		} else if(item == ModItems.bottle_rad) {
			extras.add(new BrewEffect(Potion.nightVision.id, 20 * 240, 0));
			extras.add(new BrewEffect(Potion.moveSpeed.id, 20 * 240, 1));
		} else if(item == ModItems.bottle_mercury) {
			extras.add(new BrewEffect(Potion.poison.id, 20 * 14, 0));
		} else if(item == ModItems.apple_schrabidium || item == ModItems.ingot_euphemium) {
			extras.add(new BrewEffect(Potion.regeneration.id, 20 * 240, 2));
			extras.add(new BrewEffect(Potion.field_76444_x.id, 20 * 300, 2));
			extras.add(new BrewEffect(Potion.digSpeed.id, 20 * 300, 1));
		} else if(item == com.makentmgreatagain.init.ModItems.crystal_xen
				|| item == com.makentmgreatagain.init.ModItems.crystal_xen_unstable) {
			extras.add(new BrewEffect(Potion.nightVision.id, 20 * 300, 0));
			extras.add(new BrewEffect(Potion.jump.id, 20 * 240, 1));
		} else if(ModBlocks.plant_flower != null && item == Item.getItemFromBlock(ModBlocks.plant_flower)) {
			if(meta == EnumFlowerType.FOXGLOVE.ordinal()) {
				extras.add(new BrewEffect(Potion.field_76434_w.id, 20 * 210, 1)); // 毛地黄：强心生命提升 II
			} else if(meta == EnumFlowerType.NIGHTSHADE.ordinal()) {
				extras.add(new BrewEffect(Potion.nightVision.id, 20 * 240, 0)); // 颠茄：暗夜夜视
			} else if(meta == EnumFlowerType.WEED.ordinal()) {
				extras.add(new BrewEffect(Potion.jump.id, 20 * 200, 0)); // 大麻：轻盈跳跃
			}
		} else if(ModItems.plant_item != null && item == ModItems.plant_item) {
			if(meta == EnumPlantType.MUSTARDWILLOW.ordinal()) {
				extras.add(new BrewEffect(Potion.resistance.id, 20 * 240, 0));
			} else if(meta == EnumPlantType.TOBACCO.ordinal()) {
				extras.add(new BrewEffect(Potion.resistance.id, 20 * 180, 0));
			}
		} else if(ModBlocks.mush != null && item == Item.getItemFromBlock(ModBlocks.mush)) {
			extras.add(new BrewEffect(Potion.digSpeed.id, 20 * 200, 0));
		} else if(item == ModItems.lemon) {
			extras.add(new BrewEffect(Potion.digSpeed.id, 20 * 160, 0));
		}
		return extras;
	}

	/**
	 * 汇总原料的特有非药水属性（瞬间疗伤、净化负面、液体饱食、极寒灭火、清醒护肝、专属触发机制），
	 * 保证如超级消辐宁+铅苹果等组合的所有特色属性完整叠加不丢失！
	 */
	public static void applyItemSpecialAttributes(ItemStack stack, BrewData out) {
		if(stack == null || stack.getItem() == null || out == null) return;
		Item item = stack.getItem();
		int meta = stack.getItemDamage();

		// 1) 成品酒复酿：继承子酒瓶的全部特有非药水属性
		if(ItemIndustrialBottle.isFilled(stack)) {
			BrewData child = BrewData.fromStack(stack);
			if(child != null) {
				out.instantHeal = Math.min(24.0F, out.instantHeal + child.instantHeal * 0.65F);
				if(child.cureDebuffs) out.cureDebuffs = true;
				out.restoreFood = Math.min(20, out.restoreFood + Math.round(child.restoreFood * 0.6F));
				if(child.extinguishFire) out.extinguishFire = true;
				if(child.antiDizzy) out.antiDizzy = true;
				if(out.specialTrait == BrewData.TRAIT_NONE && child.specialTrait != BrewData.TRAIT_NONE) {
					out.specialTrait = child.specialTrait;
				}
			}
			return;
		}

		// 2) 医疗 / 消辐 / 解毒 / 醒酒类专属机制
		if(item == ModItems.radaway_flush) {
			out.instantHeal = Math.min(24.0F, out.instantHeal + 6.0F);
			out.cureDebuffs = true;
			out.antiDizzy = true;
		} else if(item == ModItems.radaway_strong) {
			out.instantHeal = Math.min(24.0F, out.instantHeal + 3.0F);
			out.cureDebuffs = true;
		} else if(item == ModItems.syringe_metal_stimpak) {
			out.instantHeal = Math.min(24.0F, out.instantHeal + 6.0F);
		} else if(item == ModItems.syringe_metal_super) {
			out.instantHeal = Math.min(24.0F, out.instantHeal + 14.0F);
		} else if(item == ModItems.med_bag) {
			out.instantHeal = Math.min(24.0F, out.instantHeal + 12.0F);
			out.cureDebuffs = true;
		} else if(item == ModItems.syringe_awesome || item == ModItems.syringe_mkunicorn) {
			out.instantHeal = Math.min(24.0F, out.instantHeal + 10.0F);
			out.cureDebuffs = true;
		} else if(item == ModItems.siox || item == ModItems.syringe_antidote
				|| item == Items.milk_bucket || item == ModItems.chocolate_milk || item == ModItems.med_ipecac) {
			out.cureDebuffs = true;
		} else if(item == ModItems.xanax || item == ModItems.fmn || item == ModItems.five_htp
				|| item == ModItems.coffee || item == ModItems.coffee_radium) {
			out.antiDizzy = true;
		} else if(item == ModItems.apple_euphemium || (item == Items.golden_apple && meta == 1)) {
			out.instantHeal = Math.min(24.0F, out.instantHeal + 12.0F);
			out.cureDebuffs = true;
		} else if(item == Items.golden_apple && meta == 0) {
			out.instantHeal = Math.min(24.0F, out.instantHeal + 4.0F);
		} else if(item == Items.snowball) {
			out.extinguishFire = true;
		}

		// 3) 食物/口粮类自动附加液体饱食度
		if(item instanceof ItemFood) {
			int heal = ((ItemFood) item).func_150905_g(stack);
			if(heal > 0) {
				out.restoreFood = Math.min(20, out.restoreFood + Math.max(2, heal));
			}
		} else if(item == ModItems.balefire_and_ham || item == ModItems.balefire_scrambled) {
			out.restoreFood = Math.min(20, out.restoreFood + 8);
		}

		// 4) 特有主动触发机制（非固定药水玩法）
		if(item == Items.ender_pearl
				|| item == com.makentmgreatagain.init.ModItems.crystal_xen
				|| item == com.makentmgreatagain.init.ModItems.crystal_xen_unstable) {
			out.specialTrait = BrewData.TRAIT_PHASE_BLINK;
		} else if(item == ModItems.egg_balefire_shard || item == Items.blaze_powder
				|| item == Items.gunpowder || item == ModItems.balefire_and_ham) {
			if(out.specialTrait == BrewData.TRAIT_NONE) out.specialTrait = BrewData.TRAIT_THERMAL_SHOCK;
		} else if(item == ModItems.apple_lead || item == ModItems.powder_cadmium
				|| (item == ModItems.plant_item && meta == EnumPlantType.MUSTARDWILLOW.ordinal())) {
			out.antiDizzy = true;
			if(out.specialTrait == BrewData.TRAIT_NONE) out.specialTrait = BrewData.TRAIT_IRON_STOMACH;
		} else if((ModBlocks.plant_flower != null && item == Item.getItemFromBlock(ModBlocks.plant_flower))
				|| (ModBlocks.mush != null && item == Item.getItemFromBlock(ModBlocks.mush))
				|| item == ModItems.pill_herbal) {
			if(out.specialTrait == BrewData.TRAIT_NONE) out.specialTrait = BrewData.TRAIT_BOTANICAL_AURA;
		}
	}

	private static String shortLabel(ItemStack stack, String fallback) {
		try {
			String dn = stack.getDisplayName();
			if(dn != null) {
				dn = dn.replaceAll("§.", "").trim();
				if(dn.length() >= 2 && dn.length() <= 3) return dn;
				if(dn.length() > 3) return dn.substring(0, 2);
			}
		} catch(Throwable ignored) {}
		return fallback;
	}

	/** 读取陈酿/辐照槽的放射源活度（RAD/s），供伽马速陈计算使用。 */
	public static float getCatalystRadiation(ItemStack stack) {
		if(stack == null || stack.getItem() == null) return 0.0F;
		return Math.max(0.0F, HazardSystem.getHazardLevelFromStack(stack, HazardRegistry.RADIATION));
	}

	/** 判断陈酿槽是否为天然木质增香/滤醇材料（橡木/木板/木炭等）。 */
	public static boolean isNaturalAgingWood(ItemStack stack) {
		return getVesselType(stack) == VESSEL_WOOD;
	}

	/** 判定陈酿/器皿槽（SLOT_CATALYST）对应的独特酿造法类型。 */
	public static int getVesselType(ItemStack stack) {
		init();
		if(stack == null || stack.getItem() == null) return VESSEL_NONE;

		// 1. 放射性物品优先走伽马辐照速陈（不消耗）
		if(getCatalystRadiation(stack) > 0.05F) return VESSEL_GAMMA;

		Item item = stack.getItem();
		int meta = stack.getItemDamage();
		Block block = Block.getBlockFromItem(item);

		// 2. 玄武黑曜石地窖瓮（不消耗）
		if(block == Blocks.obsidian) return VESSEL_OBSIDIAN;

		// 3. 石桶 / 陶瓮地窖陈酿（石头/圆石/石砖/砖块/陶瓦/砂岩/黏土）
		if(block == Blocks.stone || block == Blocks.cobblestone || block == Blocks.stonebrick
				|| block == Blocks.brick_block || block == Blocks.hardened_clay || block == Blocks.stained_hardened_clay
				|| block == Blocks.sandstone || block == Blocks.mossy_cobblestone
				|| item == Items.brick || item == Items.clay_ball) {
			return VESSEL_STONE;
		}

		// 4. 冰窖 / 液氧桶冷萃
		if(block == Blocks.ice || block == Blocks.packed_ice || block == Blocks.snow
				|| item == Items.snowball
				|| (ModBlocks.lox_barrel != null && block == ModBlocks.lox_barrel)) {
			return VESSEL_CRYO;
		}

		// 5. 铜釜脱硫精陈
		if((ModItems.ingot_copper != null && item == ModItems.ingot_copper)
				|| (ModBlocks.block_copper != null && block == ModBlocks.block_copper)) {
			return VESSEL_COPPER;
		}

		// 6. 铅盾 / 工业金属流体桶屏蔽净酿
		if((ModItems.ingot_lead != null && item == ModItems.ingot_lead)
				|| (ModItems.ingot_steel != null && item == ModItems.ingot_steel)
				|| (ModBlocks.block_lead != null && block == ModBlocks.block_lead)
				|| (ModBlocks.block_steel != null && block == ModBlocks.block_steel)
				|| (ModBlocks.barrel_steel != null && block == ModBlocks.barrel_steel)
				|| (ModBlocks.barrel_tcalloy != null && block == ModBlocks.barrel_tcalloy)
				|| (ModBlocks.barrel_plastic != null && block == ModBlocks.barrel_plastic)) {
			return VESSEL_LEAD;
		}

		// 7. 木桶 / 木炭自然陈酿
		if(block == Blocks.log || block == Blocks.log2 || block == Blocks.planks
				|| (item == Items.coal && meta == 1)) {
			return VESSEL_WOOD;
		}

		// 矿辞兼容：其他模组木头、铜锭、铅锭、石头
		int[] oreIds = OreDictionary.getOreIDs(stack);
		for(int i = 0; i < oreIds.length; i++) {
			String ore = OreDictionary.getOreName(oreIds[i]);
			if("logWood".equals(ore) || "plankWood".equals(ore)) return VESSEL_WOOD;
			if("ingotCopper".equals(ore) || "blockCopper".equals(ore)) return VESSEL_COPPER;
			if("ingotLead".equals(ore) || "blockLead".equals(ore)) return VESSEL_LEAD;
			if("stone".equals(ore) || "cobblestone".equals(ore)) return VESSEL_STONE;
		}
		return VESSEL_NONE;
	}

	/** 判断该陈酿器皿是否可反复使用（不消耗）：放射源、黑曜石、流体桶、金属块、液氧桶均不消耗。 */
	public static boolean isVesselReusable(ItemStack stack) {
		if(stack == null || stack.getItem() == null) return false;
		if(getCatalystRadiation(stack) > 0.05F) return true;
		Block block = Block.getBlockFromItem(stack.getItem());
		if(block == Blocks.obsidian) return true;
		if(ModBlocks.block_copper != null && block == ModBlocks.block_copper) return true;
		if(ModBlocks.block_lead != null && block == ModBlocks.block_lead) return true;
		if(ModBlocks.block_steel != null && block == ModBlocks.block_steel) return true;
		if(ModBlocks.barrel_steel != null && block == ModBlocks.barrel_steel) return true;
		if(ModBlocks.barrel_tcalloy != null && block == ModBlocks.barrel_tcalloy) return true;
		if(ModBlocks.barrel_plastic != null && block == ModBlocks.barrel_plastic) return true;
		if(ModBlocks.lox_barrel != null && block == ModBlocks.lox_barrel) return true;
		return false;
	}

	public static List<String> getAllRegisteredFluidNames() {
		init();
		return new ArrayList<String>(FLUIDS.keySet());
	}

	/** 判断流体是否在酿造注册表中有显式档案（供 NEI U 键风味卡判定使用）。 */
	public static boolean hasExplicitFluid(FluidType type) {
		init();
		return type != null && type != Fluids.NONE && FLUIDS.containsKey(type.getName());
	}

	/** 判断物品是否在酿造注册表中有显式档案或矿辞档案（供 NEI U 键风味卡判定使用）。 */
	public static boolean hasExplicitIngredient(ItemStack stack) {
		init();
		if(stack == null || stack.getItem() == null) return false;
		Item item = stack.getItem();
		int meta = stack.getItemDamage();
		if(ITEMS.containsKey(new ItemKey(item, meta)) || ITEMS.containsKey(new ItemKey(item, -1))) {
			return true;
		}
		int[] oreIds = OreDictionary.getOreIDs(stack);
		for(int i = 0; i < oreIds.length; i++) {
			if(ORES.containsKey(OreDictionary.getOreName(oreIds[i]))) return true;
		}
		return false;
	}
}
