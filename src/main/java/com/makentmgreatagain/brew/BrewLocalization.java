package com.makentmgreatagain.brew;

import java.util.HashMap;
import java.util.Map;

import net.minecraft.util.StatCollector;

/**
 * 工业酿造机动态文本双语本地化表：
 * <ul>
 *   <li>将 {@link BrewData#autoName}（含结构化 {@code |} 分词与旧存档中文名）、{@link BrewData#flavorTags}
 *       及内置酿造师名按当前客户端语言实时译为英文（中文环境下原样展示）。</li>
 *   <li>玩家自行在铁砧输入的 {@code customName} 或玩家真实 ID 保持原样不翻译。</li>
 * </ul>
 */
public final class BrewLocalization {

	private static final Map<String, String> ZH_TO_EN = new HashMap<String, String>(600);
	private static int maxKeyLen = 1;

	private BrewLocalization() {}

	private static void reg(String zh, String en) {
		ZH_TO_EN.put(zh, en);
		if(zh.length() > maxKeyLen) maxKeyLen = zh.length();
	}

	static {
		// ---- 默认酒名与复合词缀 ----
		reg("工业酿造液", "Industrial Brew");
		reg("工业自动线", "Auto Line");
		reg("标准工艺", "Standard Process");
		reg("名庄典藏", "Estate Reserve");
		reg("自由混酿参考", "Free-Mix Preview");
		reg("伽马速陈参考", "Gamma Aging Preview");
		reg("特色器皿参考", "Vessel Aging Preview");

		reg("半衰期", "Half-Life");
		reg("伽马陈酿", "Gamma-Aged");
		reg("蓝光", "Cherenkov");
		reg("生命之水", "Spirytus");
		reg("烈酒", "Spirits");
		reg("药酒", "Tonic");
		reg("核子特调", "Nuka-Mix");
		reg("精酿", "Craft");
		reg("佳酿", "Vintage");
		reg("变质废液", "Spoiled Slop");

		// ---- 复酿 / 暗黑变质名 ----
		reg("奇迹复馏陈酿", "Miracle Redistilled Reserve");
		reg("生化废液混合物", "Bio-Waste Concoction");
		reg("高危发酵残渣", "Hazardous Ferment Residue");
		reg("失控釜底焦浆", "Runaway Still Scorch");
		reg("不明工业废酒", "Unidentified Industrial Slop");
		reg("劣质勾兑原液", "Substandard Blend");
		reg("变质工业杂酒", "Spoiled Industrial Mix");
		reg("混浊酒糟原浆", "Turbid Mash Slurry");
		reg("废料复馏杂液", "Redistilled Waste Liquor");

		// ---- 14 款传奇 / 隐藏秘酿 ----
		reg("切尔诺贝利之泪", "Tears of Chernobyl");
		reg("量子香槟", "Quantum Champagne");
		reg("野火生命之水", "Balefire Spirytus");
		reg("曼巴特调 · 24号", "Mamba Reserve #24");
		reg("波尔多传世红酒", "Bordeaux Grand Reserve");
		reg("高地单麦威士忌", "Highland Single Malt");
		reg("废土战地圣水", "Wasteland Field Elixir");
		reg("异星暮光甘露", "Xen Twilight Nectar");
		reg("诺文斯克月光私酒", "Norvinsk Moonshine");
		reg("古法百草陶瓮酒", "Stone-Cask Herbal Wine");
		reg("镉柳净辐青酿", "Cadmium-Willow Purifier");
		reg("翡翠飞叶苦艾酒", "Emerald Green Fairy Absinthe");
		reg("废土烟枪重泥煤", "Wasteland Peated Smoke");
		reg("切伦科夫临界鸡尾酒", "Cherenkov Criticality Cocktail");

		// ---- 流体前缀（namePrefix） ----
		reg("清泉", "Spring");
		reg("精馏", "Rectified");
		reg("重水", "Heavy Water");
		reg("沸重水", "Boiling Heavy Water");
		reg("灵韵", "Arcane");
		reg("炭焙", "Dark Roast");
		reg("热焙", "Hot Roast");
		reg("谷醪", "Grain Mash");
		reg("脂香", "Oil-Rich");
		reg("猩红", "Crimson");
		reg("胶质", "Colloid");
		reg("铯蓝奇点", "Schrabidic");
		reg("野火", "Balefire");
		reg("石油", "Crude Oil");
		reg("酸蚀", "Acidic");
		reg("核子", "Nuka");
		reg("单麦", "Single Malt");
		reg("果酿", "Orchard");
		reg("异星", "Xen");
		reg("杂醇", "Fusel");
		reg("冰魄", "Cryo");
		reg("水银", "Mercury");
		reg("熔岩", "Lava");
		reg("末影", "Ender");
		reg("生理盐", "Saline");
		reg("蒸汽", "Steam");
		reg("过热汽", "Superheated Steam");
		reg("超临汽", "Supercritical Steam");
		reg("氢氧", "Peroxide");
		reg("冷媒", "Coolant");
		reg("热冷媒", "Hot Coolant");
		reg("重氢", "Deuterium");
		reg("超重氢", "Tritium");
		reg("氦三", "Helium-3");
		reg("反物质", "Antimatter");
		reg("离子胶", "Ionized Gel");
		reg("等离子", "Plasma");
		reg("生质", "Biomass");
		reg("木馏油", "Creosote");
		reg("陈醋", "Aged Vinegar");
		reg("氟冷", "Fluorocryo");
		reg("超冷氟", "Supercryo");
		reg("焦油烟韵", "Tarred Smoke");
		reg("极寒氟韵", "Cryo-Fluoride");
		reg("重馏油香", "Heavy Distillate");
		reg("特异基底", "Exotic Base");
		reg("秘酿", "Reserve");
		reg("工业假酒", "Bootleg");
		reg("核菌", "Glowing Shroom");
		reg("同位素", "Isotope");
		reg("永冻", "Permafrost");
		reg("异液", "Exotic");

		// ---- 原料词根（namePart） ----
		reg("麦芽", "Malt");
		reg("黑麦", "Rye");
		reg("焦薯", "Potato");
		reg("毒薯", "Blighted Potato");
		reg("蜜糖", "Sugar");
		reg("朗姆", "Rum");
		reg("苹果", "Apple");
		reg("金苹", "Golden Apple");
		reg("翠瓜", "Melon");
		reg("星瓜", "Glistering Melon");
		reg("胡萝", "Carrot");
		reg("明眸", "Golden Carrot");
		reg("南瓜", "Pumpkin");
		reg("可可", "Cocoa");
		reg("曲奇", "Cookie");
		reg("奶昔", "Cream");
		reg("棕菇", "Brown Shroom");
		reg("红菇", "Red Shroom");
		reg("地狱", "Nether");
		reg("药露", "Herbal");
		reg("烈焰", "Blaze");
		reg("幽泪", "Ghast Tear");
		reg("蛛毒", "Spider Eye");
		reg("冰镇", "Iced");
		reg("火药", "Gunpowder");
		reg("红石", "Redstone");
		reg("辉光", "Glowstone");
		reg("橡木", "Oak");
		reg("炭滤", "Charcoal");
		reg("肉酿", "Savory");
		reg("河豚", "Pufferfish");
		reg("腐朽", "Rotten");
		reg("辐射可乐", "Rad-Cola");
		reg("量子", "Quantum");
		reg("星耀", "Sparkle");
		reg("樱桃核子", "Nuka-Cherry");
		reg("抗辐", "RadAway");
		reg("强净辐", "Strong RadAway");
		reg("超净辐", "RadFlush");
		reg("净辐", "Rad-X");
		reg("碘护", "Iodine");
		reg("硅氧净", "SiOx");
		reg("镇静", "Calming");
		reg("安神", "Sedative");
		reg("血清素", "Serotonin");
		reg("医疗包", "Medkit");
		reg("治疗针", "Stimpak");
		reg("超治疗针", "Super Stimpak");
		reg("止痛针", "Painkiller");
		reg("赛柯", "Psycho");
		reg("解毒针", "Antidote");
		reg("全能针", "Awesome");
		reg("虹光针", "Taint");
		reg("吐根剂", "Ipecac");
		reg("浓缩咖啡", "Espresso");
		reg("镭光咖啡", "Radium Coffee");
		reg("黑巧", "Dark Choco");
		reg("可可奶", "Choco-Milk");
		reg("铅苹", "Lead Apple");
		reg("Sa蓝", "Schrabidium");
		reg("粉红奇点", "Euphemium");
		reg("野火煎蛋", "Balefire Egg");
		reg("野火火腿", "Balefire Ham");
		reg("飞叶", "Hemp");
		reg("烟草", "Tobacco");
		reg("毛地黄", "Foxglove");
		reg("颠茄", "Nightshade");
		reg("镉柳", "Mustard Willow");
		reg("百草膏", "Herbal");
		reg("烟叶", "Cured Leaf");
		reg("老烟枪", "Smoker's");
		reg("鲜柠", "Lemon");
		reg("云糖", "Cotton Candy");
		reg("虫肉", "Glyphid");
		reg("费洛蒙", "Pheromone");
		reg("铀光", "Uranium");
		reg("钚焰", "Plutonium");
		reg("钴蓝", "Cobalt");
		reg("硫火", "Sulfur");
		reg("硝霜", "Niter");
		reg("矿冽", "Mineral");
		reg("晶萃", "Crystal");
		reg("牢大", "Mamba");
		reg("曼巴", "Mamba");
		reg("海盐", "Sea Salt");
		reg("炼乳", "Condensed Milk");
		reg("方糖", "Sugar Cube");
		reg("阿廖卡", "Alyonka");
		reg("法棍", "Baguette");
		reg("月光私酒", "Moonshine");
		reg("伏特加", "Vodka");
		reg("军壶伏特加", "Dan Jackiel");
		reg("塔科夫伏特加", "Tarkovskaya");
		reg("街区精酿", "Pevko");
		reg("陈酿", "Aged");
		reg("奇酿", "Exotic");
		reg("田园", "Farmhouse");
		reg("花草", "Floral");
		reg("鲜酿", "Fresh");
		reg("碳酸", "Fizzy");
		reg("圣辉", "Radiant");
		reg("翡翠", "Emerald");
		reg("甘润", "Smooth");
		reg("木桶", "Barrel");
		reg("镉霜", "Cadmium");
		reg("战地药香", "Field Tonic");

		// ---- 风味标签（flavorTags） ----
		reg("★ 传说秘酿", "★ Legendary Reserve");
		reg("清冽顺口", "Crisp & Clean");
		reg("发酵原浆", "Fermented Mash");
		reg("切伦科夫微光", "Cherenkov Glow");
		reg("重水电离", "Heavy-Water Ionized");
		reg("翡翠回甘", "Emerald Finish");
		reg("焦香提神", "Roasted Kick");
		reg("浓焙醇苦", "Rich Roast Bitters");
		reg("浓郁麦醪", "Rich Grain Mash");
		reg("绵滑厚重", "Velvety Body");
		reg("铁锈腥烈", "Iron-Rich Tang");
		reg("黏稠挂杯", "Thick Legs");
		reg("超重核悸动", "Schrabidic Pulse");
		reg("绿焰灼喉", "Balefire Burn");
		reg("工业废液", "Industrial Waste");
		reg("蚀喉强酸", "Throat-Etching Acid");
		reg("强酸蚀喉", "Corrosive Bite");
		reg("经典核子味", "Classic Nuka");
		reg("醇厚麦汁", "Rich Malt Wort");
		reg("田园鲜果", "Orchard Fresh");
		reg("异星晶韵", "Xen Crystal Note");
		reg("刺鼻假酒", "Harsh Bootleg");
		reg("万年冰封", "Permafrost Chill");
		reg("液态重金属", "Liquid Heavy Metal");
		reg("熔岩灼喉", "Molten Burn");
		reg("虚空幽韵", "Void Whisper");
		reg("清盐回春", "Saline Refresh");
		reg("清蒸轻雾", "Steam Mist");
		reg("高压炙雾", "Superheated Vapor");
		reg("超临界沸腾", "Supercritical Boil");
		reg("爆燃气泡", "Explosive Fizz");
		reg("工业冰爽", "Industrial Chill");
		reg("温热循环", "Warm Loop");
		reg("氘气泡", "Deuterium Fizz");
		reg("氚光微泡", "Tritium Sparkle");
		reg("恒星聚变", "Stellar Fusion");
		reg("反物质湮灭", "Antimatter Annihilation");
		reg("电离凝胶", "Ionized Gel");
		reg("星辰电离", "Stellar Ionization");
		reg("粗犷草青", "Raw Grassy");
		reg("焦木烟油", "Creosote Smoke");
		reg("酸爽醒神", "Sharp Vinegar Zing");
		reg("极寒清冽", "Cryo Crisp");
		reg("死神王水", "Aqua Regia");
		reg("锇铱王水", "Osmiridium Acid");
		reg("荧光溶剂", "Fluorescent Solvent");
		reg("辐照溶剂", "Irradiated Solvent");
		reg("重金属冷冽", "Cold Heavy Metal");
		reg("烈性干涩", "Dry & Fiery");
		reg("百倍辛烷", "High-Octane Kick");
		reg("极速爆燃", "Hyper-Combustive");
		reg("生物烈油", "Bio-Fuel Punch");
		reg("矿物醇冽", "Crisp Mineral");
		reg("轻盈气韵", "Airy Aroma");
		reg("高能烈燃", "High-Energy Burn");
		reg("熔融炽烈", "Molten Intensity");
		reg("高压气泡", "Pressurized Fizz");
		reg("甘甜易饮", "Easy Drinking");

		// ---- 工艺 / 温度 / 陈酿 / 复酿 / 随机标签 ----
		reg("风味单一", "Monotone");
		reg("欠熟微生", "Under-Fermented");
		reg("焦糊杂味", "Scorched Off-Notes");
		reg("电离回甘", "Ionized Aftertaste");
		reg("半衰期变异", "Half-Life Mutation");
		reg("玄武地窖", "Obsidian Cellar");
		reg("石桶窖香", "Stone Cask Aroma");
		reg("铜釜脱硫", "Copper-Still Pure");
		reg("铅盾净酿", "Lead-Shielded");
		reg("冰窖冷萃", "Cryo Cold-Brew");
		reg("橡木醇香", "Oak Cask Smooth");
		reg("静置醇熟", "Rested Smooth");
		reg("重度变质", "Severely Spoiled");
		reg("劣质勾兑", "Poorly Blended");
		reg("成分不明", "Unknown Contents");
		reg("饮用自负", "Drink at Own Risk");
		reg("奇迹澄清", "Miracle Clarity");
		reg("釜底回甘", "Still-Bottom Finish");
		reg("胃部警报", "Stomach Alert");
		reg("浑浊沉淀", "Cloudy Sediment");
		reg("意外澄清", "Lucky Clarity");
		reg("五味杂陈", "Clashing Notes");
		reg("风味打架", "Muddled Palate");
		reg("层次驳杂", "Chaotic Layers");
		reg("灵魂调和", "Soulful Harmony");
		reg("发酵失衡", "Off-Balance Ferment");
		reg("微酸走味", "Slightly Soured");
		reg("神来之笔", "Masterstroke");
		reg("烈焰回冲", "Fiery Kickback");
		reg("神秘余韵", "Mystic Aftertaste");
		reg("意外起泡", "Surprise Fizz");
		reg("烈性呛喉", "Throat-Scorching");
		reg("微醺甘醇", "Gentle & Sweet");
		reg("复酿勾兑", "Re-Blended");

		// ---- 原料风味标签 ----
		reg("麦芽芬芳", "Malted Aroma");
		reg("烘烤谷香", "Toasted Grain");
		reg("烘焙麦香", "Baked Wheat");
		reg("厚重挂杯", "Full-Bodied");
		reg("腐败怪味", "Rotten Funk");
		reg("蔗糖醇香", "Cane Sweetness");
		reg("蜜露沁心", "Honeyed");
		reg("清甜果酸", "Crisp Fruit Tart");
		reg("鎏金琼浆", "Gilded Nectar");
		reg("清爽多汁", "Juicy & Fresh");
		reg("宝石果醪", "Glistering Mash");
		reg("明目回甘", "Bright Finish");
		reg("肉桂秋韵", "Autumn Spice");
		reg("丝绒可可", "Velvet Cocoa");
		reg("甜脆饼香", "Biscuit Crisp");
		reg("丝滑奶香", "Silky Cream");
		reg("林间菌韵", "Woodland Earthy");
		reg("醇厚菌香", "Deep Mushroom");
		reg("草药秘辛", "Alchemical Herb");
		reg("炽火灼喉", "Blazing Throat");
		reg("神圣传世", "Ethereal Tear");
		reg("辛毒刺喉", "Venomous Bite");
		reg("冰爽沁喉", "Frosty Cool");
		reg("冰晶极寒", "Glacial Freeze");
		reg("硝烟爆裂", "Smoky Powder");
		reg("电脉冲感", "Redstone Spark");
		reg("高能电离", "Luminous Glow");
		reg("虚空幽香", "Ender Essence");
		reg("橡木桶香", "Oaken Note");
		reg("木质温润", "Warm Wood");
		reg("木炭柔滤", "Charcoal Filtered");
		reg("醇厚肉香", "Hearty Savory");
		reg("海鲜微麻", "Briny Tingle");
		reg("深海咸香", "Oceanic Umami");
		reg("深海鱼油", "Fish Oil");
		reg("野性腥膻", "Gamey Tang");
		reg("焦糖核子香", "Caramel Nuka");
		reg("樱桃核子香", "Nuka-Cherry");
		reg("量子气泡", "Quantum Fizz");
		reg("星耀气泡", "Starlight Fizz");
		reg("绿光气泡", "Rad-Cola Fizz");
		reg("清辐回春", "Rad-Cleansing");
		reg("强效清辐", "Strong Rad-Cleanse");
		reg("超级净辐", "Ultra Rad-Flush");
		reg("防辐微苦", "Rad-X Bitters");
		reg("碘片护盾", "Iodine Shield");
		reg("解毒澄清", "Detox Clarified");
		reg("安神顺喉", "Soothing Calm");
		reg("麻痹减伤", "Numbing Relief");
		reg("愉悦提神", "Mood Uplift");
		reg("战地急救", "Field Medkit");
		reg("战地回血", "Combat Heal");
		reg("强效疗伤", "Super Heal");
		reg("麻痹苦涩", "Analgesic Bitter");
		reg("狂暴肾上腺", "Adrenaline Rush");
		reg("战地解毒", "Field Antidote");
		reg("全能激发", "All-Round Surge");
		reg("虹光涌动", "Prismatic Surge");
		reg("强力催吐", "Violent Emetic");
		reg("浓焙提神", "Strong Espresso");
		reg("夜光咖啡因", "Radium Caffeine");
		reg("醇苦巧克力", "Dark Chocolate");
		reg("浓醇牛奶巧", "Rich Milk Choco");
		reg("铅盾果香", "Lead-Shielded Fruit");
		reg("超重核辉光", "Schrabidium Sheen");
		reg("不可名状甘美", "Euphemium Bliss");
		reg("绿焰焦蛋", "Balefire Egg");
		reg("绿焰炙肉", "Balefire Roast");
		reg("飞叶松弛", "Mellow Leaf");
		reg("草本烟熏", "Herbal Smoke");
		reg("强心花露", "Foxglove Heart");
		reg("暗影迷幻", "Nightshade Haze");
		reg("富镉抑辐", "Cadmium Anti-Rad");
		reg("清润草本", "Soothing Herb");
		reg("焦烤烟叶", "Cured Tobacco");
		reg("植物燃香", "Smoky Leaf");
		reg("鲜柠柑香", "Zesty Lemon");
		reg("绵甜云雾", "Fluffy Sweet");
		reg("虫群狂躁", "Glyphid Fury");
		reg("生物费洛蒙", "Bio-Pheromone");
		reg("异化费洛蒙", "Mutant Pheromone");
		reg("荧光铀韵", "Uranium Glow");
		reg("裂变烈息", "Fission Heat");
		reg("钴蓝电离", "Cobalt Ionized");
		reg("荧光菌香", "Glowing Mycelium");
		reg("荧光微麻", "Fluorescent Tingle");
		reg("硫磺焦辛", "Sulfur Tang");
		reg("冰凉硝感", "Niter Chill");
		reg("矿物余韵", "Mineral Finish");
		reg("宝石清韵", "Gemstone Crisp");
		reg("暮光灵韵", "Twilight Resonance");
		reg("不稳态跃迁", "Unstable Warp");
		reg("紫金回响", "Purple & Gold");
		reg("海盐提鲜", "Sea Salt Savory");
		reg("苏维埃奶香", "Sweet Condensed Milk");
		reg("诺文斯克甘甜", "Norvinsk Sweet");
		reg("丝滑可可奶", "Silky Cocoa");
		reg("法式烘焙麦香", "French Baguette");
		reg("六次精馏", "6x Distilled");
		reg("藏身处私酿", "Hideout Reserve");
		reg("火焰之水", "Fire Water");
		reg("战壕烈酒", "Trench Spirits");
		reg("白桦炭滤", "Birch-Filtered");
		reg("桦炭威士忌", "Birch Whiskey");
		reg("绵密麦泡", "Creamy Head");
		reg("醒酒护肝", "Sober Guard");
		reg("丝滑甘润", "Silky Smooth");
		reg("劲爽气泡", "Crisp Fizz");
		reg("清冽甘露", "Clear Nectar");
		reg("草木幽香", "Botanical");
		reg("清甜食韵", "Sweet Bite");
		reg("饱满佳肴", "Hearty Meal");
		reg("佳肴原液", "Savory Broth");
		reg("微辐辛香", "Mild Rad Spice");
		reg("放射同位素", "Radioisotope");
		reg("药剂融合", "Alchemical Blend");
		reg("神秘奇味", "Mysterious Note");
		reg("工业辛香", "Industrial Spice");
		reg("异质微苦", "Exotic Bitter");
		reg("温热流心", "Warm Center");
		reg("中子慢化", "Neutron-Moderated");
		reg("镉韵清冷", "Cool Cadmium");
		reg("富镉柳叶", "Cadmium Willow");
		reg("异化狂潮", "Mutant Surge");
		reg("狂躁X", "Frenzy-X");
		reg("稳态X", "Stable-X");
		reg("Sa圣果", "Schrabidium Fruit");
		reg("超重圣果", "Superheavy Fruit");
		reg("粉红圣果", "Pink Singularity");
		reg("翠焰灼心", "Emerald Flame");

		// ---- 协同 & 传奇专属标签 ----
		reg("丝绒奶巧", "Velvet Milk-Choco");
		reg("冰火交融", "Fire & Ice");
		reg("海盐果韵", "Salted Fruit");
		reg("爱尔兰咖香", "Irish Coffee");
		reg("重泥煤烟熏", "Heavy Peat Smoke");
		reg("草本飞云", "Cloud-Nine Herb");
		reg("镉铅净滤", "Cd-Pb Purified");
		reg("冰柠冷萃", "Iced Lemon");
		reg("古法草药瓮", "Stone Herbal Cask");
		reg("冰蓝绝唱", "Ice-Blue Requiem");
		reg("电离悲歌", "Ionized Elegy");
		reg("量子微醺", "Quantum Buzz");
		reg("绿焰生命水", "Balefire Spirit");
		reg("96度烈魂", "96% Proof Soul");
		reg("紫金荣光", "Purple & Gold Glory");
		reg("曼巴精神", "Mamba Mentality");
		reg("红宝石挂杯", "Ruby Legs");
		reg("庄园橡木", "Estate Oak");
		reg("泥煤烟熏", "Peat Smoke");
		reg("单桶麦芽", "Single Cask Malt");
		reg("战地灵药", "Field Panacea");
		reg("异界极光", "Xen Aurora");
		reg("星尘回甘", "Stardust Finish");
		reg("石瓮百草", "Stone-Cask Herbs");
		reg("强心回春", "Vital Tonic");
		reg("富镉柳韵", "Cadmium Willow");
		reg("铅盾清辐", "Lead-Shield Cleanse");
		reg("绿精灵", "Green Fairy");
		reg("飘逸隐踪", "Phantom Veil");
		reg("焦烟核菌", "Smoked Rad-Shroom");
		reg("老兵烈魂", "Veteran's Spirit");
		reg("临界蓝闪", "Criticality Flash");
		reg("狂暴超频", "Overclocked Fury");
		reg("百草凝露", "Herbal Dew");
		reg("超低温冷萃", "Cryo Cold-Extract");
		reg("毒雾辛烈", "Toxic Fume Bite");
		reg("晶萃清韵", "Crystal Crisp");
		reg("冷冽回甘", "Crisp Cool Finish");
		reg("凛冽净爽", "Brisk & Clean");
		reg("发酵翻车", "Ferment Blowout");
		reg("工业垃圾", "Industrial Trash");
		reg("无心插柳", "Happy Accident");
		reg("意外珍酿", "Serendipitous Gem");
		reg("醉翁之意", "Beyond-the-Bottle");
		reg("不在酒中", "Sober Clarity");
		reg("清露", "Dew");
		reg("工业废渣液", "Industrial Waste Slop");
		reg("污染发酵废液", "Contaminated Ferment Waste");
		reg("焦釜工业垃圾", "Scorched Kettle Trash");
		reg("发酵事故废液", "Fermentation Accident Slop");
	}

	/** 返回当前是否处于中文语言环境（服务端安全，无需引用客户端类）。 */
	public static boolean isChinese() {
		return "zh".equals(StatCollector.translateToLocal("mnga.brew.lang_mode"));
	}

	/** 翻译风味词条（中文环境原样返回，其他语言查英译表）。 */
	public static String localizeTag(String raw) {
		if(raw == null || raw.length() == 0) return "";
		if(isChinese()) return raw;
		String hit = ZH_TO_EN.get(raw);
		return hit != null ? hit : raw;
	}

	/** 翻译内置酿造师名（玩家真实 ID 保持原样）。 */
	public static String localizeBrewer(String raw) {
		if(raw == null || raw.length() == 0 || "工业自动线".equals(raw)) {
			return StatCollector.translateToLocal("mnga.brew.brewer.auto");
		}
		if(isChinese()) return raw;
		String hit = ZH_TO_EN.get(raw);
		return hit != null ? hit : raw;
	}

	/**
	 * 翻译自动生成的酒名（支持新格式 {@code |part1|part2|...} 与旧存档连续中文名）。
	 * 玩家在铁砧输入的 {@code customName} 不经此方法。
	 */
	public static String localizeAutoName(String raw) {
		if(raw == null || raw.trim().length() == 0) {
			return StatCollector.translateToLocal("mnga.brew.default_name");
		}
		String s = raw.trim();
		boolean zh = isChinese();

		// 1. 结构化自动酒名：|前缀|词根1|词根2|后缀
		if(s.charAt(0) == '|') {
			String[] parts = s.split("\\|");
			StringBuilder sb = new StringBuilder();
			String lastToken = null;
			for(int i = 0; i < parts.length; i++) {
				String p = parts[i];
				if(p == null || p.length() == 0) continue;
				String tok = zh ? p : translatePart(p);
				if(tok.length() == 0) continue;
				if(!zh && tok.equalsIgnoreCase(lastToken)) continue;
				if(!zh && sb.length() > 0) sb.append(' ');
				sb.append(tok);
				lastToken = tok;
			}
			return sb.length() > 0 ? sb.toString() : StatCollector.translateToLocal("mnga.brew.default_name");
		}

		// 2. 中文环境直接展示原文
		if(zh) return s;

		// 3. 精确匹配（14 款传奇酒、暗黑/变质酒名等）
		String exact = ZH_TO_EN.get(s);
		if(exact != null) return exact;

		// 4. 兼容旧存档连续中文酒名（如 "单麦烈酒"、"蓝光苹果佳酿"）：最长前缀贪心分词翻译
		StringBuilder sb = new StringBuilder();
		String lastToken = null;
		int idx = 0;
		int n = s.length();
		while(idx < n) {
			String matched = null;
			int matchLen = 0;
			int maxTry = Math.min(maxKeyLen, n - idx);
			for(int len = maxTry; len >= 1; len--) {
				String sub = s.substring(idx, idx + len);
				String tr = ZH_TO_EN.get(sub);
				if(tr != null) {
					matched = tr;
					matchLen = len;
					break;
				}
			}
			if(matched != null) {
				if(!matched.equalsIgnoreCase(lastToken)) {
					if(sb.length() > 0) sb.append(' ');
					sb.append(matched);
					lastToken = matched;
				}
				idx += matchLen;
			} else {
				// 非中文字符片段原样保留
				int start = idx;
				idx++;
				while(idx < n && !isCjk(s.charAt(idx))) idx++;
				String lit = s.substring(start, idx).trim();
				if(lit.length() > 0) {
					if(sb.length() > 0) sb.append(' ');
					sb.append(lit);
					lastToken = lit;
				}
			}
		}
		return sb.length() > 0 ? sb.toString() : s;
	}

	private static String translatePart(String p) {
		String hit = ZH_TO_EN.get(p);
		return hit != null ? hit : p;
	}

	private static boolean isCjk(char c) {
		return c >= '\u4e00' && c <= '\u9fff';
	}
}
