package com.makentmgreatagain.brew;

import java.util.ArrayList;
import java.util.List;

import cpw.mods.fml.common.network.ByteBufUtils;
import io.netty.buffer.ByteBuf;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;
import net.minecraft.nbt.NBTTagString;
import net.minecraft.util.EnumChatFormatting;
import net.minecraftforge.common.util.Constants;

/**
 * 工业酿造机成品酒的完整数据结构（NBT 驱动）。
 * 同时用于：机器内当前酿造批次、成品酒瓶 ItemStack、以及 3D 桌面展示酒瓶 TileEntity。
 */
public final class BrewData {

	public static final String NBT_ROOT = "MngaBrew";

	public static final int ROUTE_CRAFT = 0;    // 低温精酿
	public static final int ROUTE_DISTILL = 1;  // 高温精馏
	public static final int ROUTE_PHARMA = 2;   // 药理萃取
	public static final int ROUTE_NUCLEAR = 3;  // 核子特调

	public static final int AGING_NONE = 0;     // 未陈酿
	public static final int AGING_NATURAL = 1;  // 木桶陈酿（自然陈酿）
	public static final int AGING_GAMMA = 2;    // 伽马辐照速陈
	public static final int AGING_OVERDOSE = 3; // 辐照过载变异
	public static final int AGING_STONE = 4;    // 石桶/陶瓮窖藏
	public static final int AGING_COPPER = 5;   // 铜釜精陈
	public static final int AGING_LEAD = 6;     // 铅盾屏蔽净酿
	public static final int AGING_CRYO = 7;     // 冰窖冷萃
	public static final int AGING_RESTED = 8;   // 静置熟化（无木桶/器皿时的纯旋钮静置）

	/** 特有饮用机制（非固定药水，赋予不同原料鲜明的专属触发玩法） */
	public static final int TRAIT_NONE = 0;
	public static final int TRAIT_PHASE_BLINK = 1;    // 虚空折跃：向准星前方短距闪烁
	public static final int TRAIT_THERMAL_SHOCK = 2;  // 烈焰冲击：喷出火浪点燃并击退周围敌怪
	public static final int TRAIT_RAD_PULSE = 3;      // 切伦科夫脉冲：削弱并震慑周围敌怪
	public static final int TRAIT_IRON_STOMACH = 4;   // 钢铁护胃：额外吸收护盾并免疫醉酒
	public static final int TRAIT_LUCKY_SURGE = 5;    // 灵感涌现：饮用时额外爆发随机惊喜效果与经验
	public static final int TRAIT_BOTANICAL_AURA = 6; // 草木生机：催熟脚下 3×3 作物并回血
	public static final int TRAIT_MAGNET_SIPHON = 7;  // 磁力虹吸：吸附周围 12 格掉落物与经验球
	public static final int TRAIT_CRYO_NOVA = 8;      // 极寒霜环：冻结迟缓周围敌怪并瞬间灭火
	public static final int TRAIT_BERSERK_RUSH = 9;   // 狂暴沸血：微损血换取爆发级力量与迅捷
	public static final int TRAIT_PHANTOM_STEP = 10;  // 幽影潜行：短时隐身迅捷并腾起烟幕脱战
	public static final int TRAIT_ARC_DISCHARGE = 11; // 带电弧光：饮用时释放低压电弧麻痹周围敌怪并提速

	/** 继承自原料的特殊掉落/投掷/饮用机制位掩码（各项独立 75% 优先保留，多原料效果可同时共存） */
	public static final int DROP_NONE                    = 0;
	public static final int DROP_FLAG_ANTIMATTER_CELL    = 1 << 0;  // 反物质单元：3F 反物质湮灭爆
	public static final int DROP_FLAG_ANTIMATTER_PELLET  = 1 << 1;  // 反物质团：20F 重型反物质湮灭爆
	public static final int DROP_FLAG_ANTI_SCHRABIDIUM   = 1 << 2;  // 反Sa326单元：Fólkvangr Field Sa326 清除爆炸
	public static final int DROP_FLAG_DIGAMMA            = 1 << 3;  // 迪伽马粒子：类星体黑洞 EntityQuasar
	public static final int DROP_FLAG_SINGULARITY_PROTO  = 1 << 4;  // 原型奇点：高穿甲冲击爆
	public static final int DROP_FLAG_SINGULARITY_VORTEX = 1 << 5;  // 奇点：EntityVortex 引力漩涡
	public static final int DROP_FLAG_SINGULARITY_BHOLE  = 1 << 6;  // 黑洞：EntityBlackHole 黑洞
	public static final int DROP_FLAG_SINGULARITY_SPARK  = 1 << 7;  // 狂暴奇点：EntityRagingVortex
	public static final int DROP_FLAG_XEN_FLOAT          = 1 << 8;  // 异星晶体：地形浮空上移冲击
	public static final int DROP_FLAG_DEMON_CORE         = 1 << 9;  // 恶魔核心：蓝闪 500RAD + 螺丝刀
	public static final int DROP_FLAG_DEADMAN            = 1 << 10; // 死人开关：15F 爆炸
	public static final int DROP_FLAG_HELICOPTER         = 1 << 11; // 耐摔合金：掉落自旋升空 / 饮用弹射
	public static final int DROP_FLAG_WEAPONIZED_CELL    = 1 << 12; // 武器化星爆单元/B92：彩虹 Fólkvangr 爆
	public static final int DROP_FLAG_EMP                = 1 << 13; // EMP 导弹/手雷装药：HBM 电磁脉冲穹顶
	public static final int DROP_FLAG_CHOC_MILK          = 1 << 14; // HBM 巧克力牛奶：饮用/掷碎触发 50 格巨爆
	public static final int DROP_FLAG_GLITCH             = 1 << 15; // HBM 故障物品：饮用/掷碎触发天降货车箱/陨石/混沌彩蛋
	public static final int DROP_FLAG_DRX_CIG            = 1 << 16; // 附属 DRX 香烟：饮用触发全屏精神污染演出与 4 档处决
	public static final int DROP_FLAG_EUPHEMIUM          = 1 << 17; // HBM 粉金苹果：饮用/泼洒获得神佑级抗性与饱和
	public static final int DROP_FLAG_ARSENIC            = 1 << 18; // 白砷（砒霜）：酿入酒中饮用立即致死
	public static final int DROP_FLAG_COUNT              = 19;
	/** 仅真正的“脱手落地即触发危险”位才显示 [掉落物危险] 并在 Q 键丢出落地时引爆；其余仅在饮用/掷碎时生效 */
	public static final int DROP_NON_GROUND_MASK         = DROP_FLAG_HELICOPTER | DROP_FLAG_CHOC_MILK
			| DROP_FLAG_GLITCH | DROP_FLAG_DRX_CIG | DROP_FLAG_EUPHEMIUM | DROP_FLAG_ARSENIC;
	public static final int DROP_HAZARD_MASK             = ~DROP_NON_GROUND_MASK;
	/** 单种特殊掉落/湮灭效果通过复酿或双倍投入最高可叠加至 8 级 */
	public static final int MAX_DROP_STACK               = 8;
	/** 临界核爆装药最高叠加上限（与次临界核爆发生器意外翻倍当量上限 175×2 = 350 对齐） */
	public static final int MAX_NUKE_YIELD               = 350;

	/** 临界核爆装药的引爆类型（对齐 HBM 各大核武器体系） */
	public static final int NUKE_TYPE_STANDARD           = 0; // 标准 MK5 核爆
	public static final int NUKE_TYPE_BALEFIRE           = 1; // 野火核爆（EntityBalefire + 绿焰蘑菇云）
	public static final int NUKE_TYPE_SOLINIUM           = 2; // 索利尼姆清除核爆（EntityCloudSolinium）
	public static final int NUKE_TYPE_FLEIJA             = 3; // F.L.E.I.J.A 奇点核爆（EntityCloudFleija）

	public static final class BrewEffect {
		public final int potionId;
		public final int durationTicks;
		public final int amplifier;

		public BrewEffect(int potionId, int durationTicks, int amplifier) {
			this.potionId = potionId;
			this.durationTicks = Math.max(20, durationTicks);
			this.amplifier = Math.max(0, Math.min(9, amplifier));
		}
	}

	public String customName = "";
	public String autoName = "";
	public String brewerName = "";
	public int batchNumber = 1;
	public long brewDay = 1L;

	public int routeId = ROUTE_CRAFT;
	public float abv = 0.0F;
	public float score = 50.0F;
	public int color = 0xD99A3B;
	public int sealColor = 0xC8A24A;

	public int agingMode = AGING_NONE;
	public int agingYears = 0;
	public float residualRad = 0.0F;
	public float cleanseRad = 0.0F;
	public int xpBonus = 0;
	public boolean cherenkovGlow = false;
	public boolean igniteBurp = false;

	/** 特有非药水属性：瞬间疗伤、净化负面、液体饱食、极寒灭火、清醒护肝、专属触发机制 */
	public float instantHeal = 0.0F;
	public boolean cureDebuffs = false;
	public int restoreFood = 0;
	public boolean extinguishFire = false;
	public boolean antiDizzy = false;
	public int specialTrait = TRAIT_NONE;

	public int sweet = 20;
	public int sour = 10;
	public int bitter = 10;
	public int spicy = 10;
	/** 复酿代数：0=原酿，1=一次勾兑，2=二次黑暗混酿，3+=深渊黑暗料理 */
	public int blendDepth = 0;
	/** 盲盒无标瓶：贴上空白封条隐藏酒标详情，喝完才揭晓真身（联机轮盘整活） */
	public boolean blindLabel = false;
	/** 地下酒窖自然陈化累计天数（由 TileEntityDisplayBottle 随世界时间增长） */
	public int cellarDays = 0;

	/**
	 * 12 种 HBM 隐藏地窖特质位掩码（仅能通过暗窖自然陈化获得，不可靠复酿勾兑继承；单瓶最多同时带 3 种）：
	 * 0=海底水窖(深水工程酒), 1=基岩压窖(压窖保命酒), 2=末地暗窖(稳态隔绝酒), 3=金库地窖(金窖保养酒),
	 * 4=菌丝地窖(催产菌酿), 5=冰水核池(核池冷酿), 6=高温炉膛窖(工坊催产酒), 7=机房电窖(机房充能酒),
	 * 8=铅盾防化窖(清肺排毒酒), 9=车间铁窖(拆迁工兵酒), 10=高空暗阁(高空施工酒), 11=军火爆破窖(防爆工兵酒)。
	 */
	public static final int SECRET_COUNT           = 12;
	public static final int MAX_CELLAR_SECRETS     = 3;
	public static final int SECRET_BIT_DEEP_SEA    = 0;
	public static final int SECRET_BIT_BEDROCK     = 1;
	public static final int SECRET_BIT_END_VOID    = 2;
	public static final int SECRET_BIT_GILDED      = 3;
	public static final int SECRET_BIT_MYCELIUM    = 4;
	public static final int SECRET_BIT_CRYO_RAD    = 5;
	public static final int SECRET_BIT_FURNACE     = 6;
	public static final int SECRET_BIT_REDSTONE    = 7;
	public static final int SECRET_BIT_LEAD_SHIELD = 8;
	public static final int SECRET_BIT_WORKSHOP    = 9;
	public static final int SECRET_BIT_SKY_LOFT    = 10;
	public static final int SECRET_BIT_ORDNANCE    = 11;
	public int cellarSecretMask = 0;

	/** 5 种随机陈年异变位掩码（陈满 10/20 天偶发觉醒，单瓶最多带 2 条） */
	public static final int MUT_COUNT             = 5;
	public static final int MAX_CELLAR_MUTS       = 2;
	public static final int MUT_FLAG_FREE_SIP     = 1 << 0; // 留底续杯：35% 喝完不消耗酒瓶
	public static final int MUT_FLAG_EXTEND_BUFFS = 1 << 1; // 续命回甘：延长身上已有正面 Buff 45 秒
	public static final int MUT_FLAG_FAST_EAT     = 1 << 2; // 大口快饮：3 分钟吃喝读条减半
	public static final int MUT_FLAG_STAGGER_HEAL = 1 << 3; // 化伤为血：3 分钟缓伤池转回血
	public static final int MUT_FLAG_BOUNCE_THROW = 1 << 4; // 弹跳碎瓶：砸出后二次弹跳再爆一次
	public int cellarMutMask = 0;

	/** 暗窖陈化里程碑与独特质变位掩码 */
	public static final int CELLAR_BIT_MILESTONE_7  = 1 << 0; // 满 7 天：开窖初成（药效续航+20% + 风土属性）
	public static final int CELLAR_BIT_MILESTONE_15 = 1 << 1; // 满 15 天：窖藏珍品（破 96 上限 + 净化轻度负面）
	public static final int CELLAR_BIT_MILESTONE_30 = 1 << 2; // 满 30 天：老酒开封（周围 6 格闻香回血）
	public static final int CELLAR_BIT_SPARKLING    = 1 << 3; // 瓶内二次发酵：天然起泡（开瓶砰声+大范围泼洒）
	public static final int CELLAR_BIT_VINEGAR      = 1 << 4; // 低度酒过熟醋化：陈年老醋（极品酸味复酿引子）
	public static final int CELLAR_BIT_MENTOR_BLESS = 1 << 6; // 邻桶/邻瓶好酒带动加成已触发
	public static final int CELLAR_BIT_REAGED       = 1 << 7; // 曾经过暗窖陈化后再次入桶二次陈酿（不满足“一次陈酿”成就条件）
	public int cellarFlags = 0;

	public boolean hasCellarFlag(int bit) {
		return (cellarFlags & bit) != 0;
	}

	public boolean hasCellarSecret(int bitIndex) {
		return bitIndex >= 0 && bitIndex < SECRET_COUNT && (cellarSecretMask & (1 << bitIndex)) != 0;
	}

	public int getCellarSecretCount() {
		return Integer.bitCount(cellarSecretMask & ((1 << SECRET_COUNT) - 1));
	}

	public boolean addCellarSecret(int bitIndex) {
		if(bitIndex < 0 || bitIndex >= SECRET_COUNT) return false;
		if(hasCellarSecret(bitIndex)) return false;
		if(getCellarSecretCount() >= MAX_CELLAR_SECRETS) return false;
		cellarSecretMask |= (1 << bitIndex);
		return true;
	}

	public boolean hasCellarMut(int flag) {
		return (cellarMutMask & flag) != 0;
	}

	public int getCellarMutCount() {
		return Integer.bitCount(cellarMutMask & ((1 << MUT_COUNT) - 1));
	}

	public boolean addCellarMut(int flag) {
		if(flag == 0 || hasCellarMut(flag)) return false;
		if(getCellarMutCount() >= MAX_CELLAR_MUTS) return false;
		cellarMutMask |= flag;
		return true;
	}

	public static String getCellarSecretLangKey(int bitIndex) {
		switch(bitIndex) {
		case SECRET_BIT_DEEP_SEA:    return "mnga.brew.cellar.secret.deep_sea";
		case SECRET_BIT_BEDROCK:     return "mnga.brew.cellar.secret.bedrock";
		case SECRET_BIT_END_VOID:    return "mnga.brew.cellar.secret.end_void";
		case SECRET_BIT_GILDED:      return "mnga.brew.cellar.secret.gilded_vault";
		case SECRET_BIT_MYCELIUM:    return "mnga.brew.cellar.secret.mycelium";
		case SECRET_BIT_CRYO_RAD:    return "mnga.brew.cellar.secret.cryo_cherenkov";
		case SECRET_BIT_FURNACE:     return "mnga.brew.cellar.secret.furnace";
		case SECRET_BIT_REDSTONE:    return "mnga.brew.cellar.secret.redstone";
		case SECRET_BIT_LEAD_SHIELD: return "mnga.brew.cellar.secret.lead_shield";
		case SECRET_BIT_WORKSHOP:    return "mnga.brew.cellar.secret.workshop";
		case SECRET_BIT_SKY_LOFT:    return "mnga.brew.cellar.secret.sky_loft";
		case SECRET_BIT_ORDNANCE:    return "mnga.brew.cellar.secret.ordnance";
		default:                     return null;
		}
	}

	public static String getCellarMutLangKey(int bitIndex) {
		switch(bitIndex) {
		case 0: return "mnga.brew.cellar.mut.free_sip";
		case 1: return "mnga.brew.cellar.mut.extend_buffs";
		case 2: return "mnga.brew.cellar.mut.fast_eat";
		case 3: return "mnga.brew.cellar.mut.stagger_heal";
		case 4: return "mnga.brew.cellar.mut.bounce_throw";
		default: return null;
		}
	}

	/** 从酿造原料以 75% 概率优先保留的 HBM 原生危害词条（由 HazardTransformerBrewBottle 注入 HazardSystem） */
	public static final String NBT_HAZ_RAD = "hazRadiation";
	public static final String NBT_HAZ_DIGAMMA = "hazDigamma";
	public static final String NBT_HAZ_HOT = "hazHot";
	public static final String NBT_HAZ_BLINDING = "hazBlinding";
	public static final String NBT_HAZ_ASBESTOS = "hazAsbestos";
	public static final String NBT_HAZ_COAL = "hazCoal";
	public static final String NBT_HAZ_HYDRO = "hazHydro";
	public static final String NBT_HAZ_EXPLOSIVE = "hazExplosive";

	public float hazRadiation = 0.0F;
	public float hazDigamma = 0.0F;
	public float hazHot = 0.0F;
	public float hazBlinding = 0.0F;
	public float hazAsbestos = 0.0F;
	public float hazCoal = 0.0F;
	public float hazHydro = 0.0F;
	public float hazExplosive = 0.0F;

	/** 继承自原料的特殊掉落/饮用机制位掩码（DROP_FLAG_*）与各项叠加层数（100% 保留，复酿可叠加升级） */
	public int dropMask = DROP_NONE;
	public final int[] dropCounts = new int[DROP_FLAG_COUNT];
	/** 不稳定衰变倒计时上限（>0 表示放包里持续衰变，满 100% 爆炸；decayNuclear=true 时走 ItemUnstable 原版 MK5 核爆） */
	public int decayMaxTicks = 0;
	public boolean decayNuclear = false;
	/** 核燃料核心当量（参考次临界核爆发生器 25~175，复酿叠加最高 350）+ 是否装入起爆/点火装置 + 核爆类型 */
	public int nukeCoreYield = 0;
	public boolean nukeIgniter = false;
	public int nukeType = NUKE_TYPE_STANDARD;

	public boolean hasPreservedHazards() {
		return hazRadiation > 0.0F || hazDigamma > 0.0F || hazHot > 0.0F || hazBlinding > 0.0F
				|| hazAsbestos > 0.0F || hazCoal > 0.0F || hazHydro > 0.0F || hazExplosive > 0.0F;
	}

	public boolean hasDropHazard() {
		return (dropMask & DROP_HAZARD_MASK) != 0;
	}

	public boolean hasDropFlag(int flag) {
		return (dropMask & flag) != 0;
	}

	public boolean isNukeArmed() {
		return nukeCoreYield > 0 && nukeIgniter;
	}

	public int getDropLevel(int bitIndex) {
		if(bitIndex < 0 || bitIndex >= DROP_FLAG_COUNT) return 0;
		int c = dropCounts[bitIndex];
		if(c > 0) return c;
		return (dropMask & (1 << bitIndex)) != 0 ? 1 : 0;
	}

	public int getMaxDropHazardLevel() {
		int max = 0;
		for(int i = 0; i < DROP_FLAG_COUNT; i++) {
			if(((1 << i) & DROP_NON_GROUND_MASK) != 0) continue;
			int lv = getDropLevel(i);
			if(lv > max) max = lv;
		}
		return max;
	}

	public void setDropStack(int bitIndex, int count) {
		if(bitIndex < 0 || bitIndex >= DROP_FLAG_COUNT) return;
		int clamped = Math.max(0, Math.min(MAX_DROP_STACK, count));
		dropCounts[bitIndex] = clamped;
		if(clamped > 0) {
			dropMask |= (1 << bitIndex);
		} else {
			dropMask &= ~(1 << bitIndex);
		}
	}

	public void rebuildDropMaskFromCounts() {
		int m = DROP_NONE;
		for(int i = 0; i < DROP_FLAG_COUNT; i++) {
			if(dropCounts[i] > 0) m |= (1 << i);
		}
		dropMask = m;
	}

	public final List<String> flavorTags = new ArrayList<String>();
	public final List<BrewEffect> effects = new ArrayList<BrewEffect>();
	/** 按住 Shift 显示的真实酿入成分历史（支持多瓶复酿时继承历代酿造原料） */
	public final List<String> brewedItems = new ArrayList<String>();

	public BrewData copy() {
		BrewData d = new BrewData();
		d.customName = this.customName;
		d.autoName = this.autoName;
		d.brewerName = this.brewerName;
		d.batchNumber = this.batchNumber;
		d.brewDay = this.brewDay;
		d.routeId = this.routeId;
		d.abv = this.abv;
		d.score = this.score;
		d.color = this.color;
		d.sealColor = this.sealColor;
		d.agingMode = this.agingMode;
		d.agingYears = this.agingYears;
		d.residualRad = this.residualRad;
		d.cleanseRad = this.cleanseRad;
		d.xpBonus = this.xpBonus;
		d.cherenkovGlow = this.cherenkovGlow;
		d.igniteBurp = this.igniteBurp;
		d.instantHeal = this.instantHeal;
		d.cureDebuffs = this.cureDebuffs;
		d.restoreFood = this.restoreFood;
		d.extinguishFire = this.extinguishFire;
		d.antiDizzy = this.antiDizzy;
		d.specialTrait = this.specialTrait;
		d.sweet = this.sweet;
		d.sour = this.sour;
		d.bitter = this.bitter;
		d.spicy = this.spicy;
		d.blendDepth = this.blendDepth;
		d.blindLabel = this.blindLabel;
		d.cellarDays = this.cellarDays;
		d.cellarSecretMask = this.cellarSecretMask;
		d.cellarMutMask = this.cellarMutMask;
		d.cellarFlags = this.cellarFlags;
		d.hazRadiation = this.hazRadiation;
		d.hazDigamma = this.hazDigamma;
		d.hazHot = this.hazHot;
		d.hazBlinding = this.hazBlinding;
		d.hazAsbestos = this.hazAsbestos;
		d.hazCoal = this.hazCoal;
		d.hazHydro = this.hazHydro;
		d.hazExplosive = this.hazExplosive;
		d.dropMask = this.dropMask;
		System.arraycopy(this.dropCounts, 0, d.dropCounts, 0, DROP_FLAG_COUNT);
		d.decayMaxTicks = this.decayMaxTicks;
		d.decayNuclear = this.decayNuclear;
		d.nukeCoreYield = this.nukeCoreYield;
		d.nukeIgniter = this.nukeIgniter;
		d.nukeType = this.nukeType;
		d.flavorTags.addAll(this.flavorTags);
		d.effects.addAll(this.effects);
		d.brewedItems.addAll(this.brewedItems);
		return d;
	}

	public String getDisplayName() {
		if(customName != null && customName.trim().length() > 0) return customName.trim();
		return BrewLocalization.localizeAutoName(autoName);
	}

	public String getGradeCode() {
		if(score >= 95.0F) return "S+";
		if(score >= 88.0F) return "S";
		if(score >= 78.0F) return "A";
		if(score >= 65.0F) return "B";
		if(score >= 45.0F) return "C";
		return "D";
	}

	public EnumChatFormatting getGradeColor() {
		if(score >= 95.0F) return EnumChatFormatting.LIGHT_PURPLE;
		if(score >= 88.0F) return EnumChatFormatting.GOLD;
		if(score >= 78.0F) return EnumChatFormatting.AQUA;
		if(score >= 65.0F) return EnumChatFormatting.GREEN;
		if(score >= 45.0F) return EnumChatFormatting.YELLOW;
		return EnumChatFormatting.DARK_RED;
	}

	public String getGradeLangKey() {
		if(score >= 95.0F) return "mnga.brew.grade.splus";
		if(score >= 88.0F) return "mnga.brew.grade.s";
		if(score >= 78.0F) return "mnga.brew.grade.a";
		if(score >= 65.0F) return "mnga.brew.grade.b";
		if(score >= 45.0F) return "mnga.brew.grade.c";
		return "mnga.brew.grade.d";
	}

	public static String getRouteLangKey(int routeId) {
		switch(routeId) {
		case ROUTE_DISTILL: return "mnga.brew.route.distill";
		case ROUTE_PHARMA:  return "mnga.brew.route.pharma";
		case ROUTE_NUCLEAR: return "mnga.brew.route.nuclear";
		default:            return "mnga.brew.route.craft";
		}
	}

	public static String getAgingLangKey(int agingMode) {
		switch(agingMode) {
		case AGING_NATURAL:  return "mnga.brew.aging.natural";
		case AGING_GAMMA:    return "mnga.brew.aging.gamma";
		case AGING_OVERDOSE: return "mnga.brew.aging.overdose";
		case AGING_STONE:    return "mnga.brew.aging.stone";
		case AGING_COPPER:   return "mnga.brew.aging.copper";
		case AGING_LEAD:     return "mnga.brew.aging.lead";
		case AGING_CRYO:     return "mnga.brew.aging.cryo";
		case AGING_RESTED:   return "mnga.brew.aging.rested";
		default:             return "mnga.brew.aging.none";
		}
	}

	public static String getSpecialTraitLangKey(int trait) {
		switch(trait) {
		case TRAIT_PHASE_BLINK:    return "mnga.brew.trait.phase_blink";
		case TRAIT_THERMAL_SHOCK:  return "mnga.brew.trait.thermal_shock";
		case TRAIT_RAD_PULSE:      return "mnga.brew.trait.rad_pulse";
		case TRAIT_IRON_STOMACH:   return "mnga.brew.trait.iron_stomach";
		case TRAIT_LUCKY_SURGE:    return "mnga.brew.trait.lucky_surge";
		case TRAIT_BOTANICAL_AURA: return "mnga.brew.trait.botanical_aura";
		case TRAIT_MAGNET_SIPHON:  return "mnga.brew.trait.magnet_siphon";
		case TRAIT_CRYO_NOVA:      return "mnga.brew.trait.cryo_nova";
		case TRAIT_BERSERK_RUSH:   return "mnga.brew.trait.berserk_rush";
		case TRAIT_PHANTOM_STEP:   return "mnga.brew.trait.phantom_step";
		case TRAIT_ARC_DISCHARGE:  return "mnga.brew.trait.arc_discharge";
		default:                   return null;
		}
	}

	/**
	 * 判定药水在 Minecraft 1.7.10 中是否属于「无等级意义」的单级效果（夜视/防火/水下呼吸/隐身/反胃/失明）。
	 * 这类效果强制保持 amplifier=0，避免界面出现「夜视 III」「防火 IV」等出戏假等级。
	 */
	public static boolean isSingleLevelPotion(int potionId) {
		return potionId == net.minecraft.potion.Potion.nightVision.id
				|| potionId == net.minecraft.potion.Potion.fireResistance.id
				|| potionId == net.minecraft.potion.Potion.waterBreathing.id
				|| potionId == net.minecraft.potion.Potion.invisibility.id
				|| potionId == net.minecraft.potion.Potion.confusion.id
				|| potionId == net.minecraft.potion.Potion.blindness.id;
	}

	public static int computeSealColor(float score, boolean cherenkov) {
		if(cherenkov) return 0x3BD8FF;
		if(score >= 95.0F) return 0xD85CFF;
		if(score >= 88.0F) return 0xFFD24D;
		if(score >= 78.0F) return 0x5CE1E6;
		if(score >= 65.0F) return 0x6BD96B;
		if(score >= 45.0F) return 0xB8986B;
		return 0x6E3B3B;
	}

	/** 清除辐射与残留辐射不能共存：按数值大小净额抵消，仅保留净正项或净负项。 */
	public void normalizeRadiation() {
		float net = this.residualRad - this.cleanseRad;
		if(net > 0.05F) {
			this.residualRad = Math.round(net * 10.0F) / 10.0F;
			this.cleanseRad = 0.0F;
		} else if(net < -0.05F) {
			this.cleanseRad = Math.round((-net) * 10.0F) / 10.0F;
			this.residualRad = 0.0F;
		} else {
			this.residualRad = 0.0F;
			this.cleanseRad = 0.0F;
		}
	}

	public NBTTagCompound writeToNBT() {
		NBTTagCompound tag = new NBTTagCompound();
		tag.setString("customName", customName != null ? customName : "");
		tag.setString("autoName", autoName != null ? autoName : "");
		tag.setString("brewerName", brewerName != null ? brewerName : "");
		tag.setInteger("batchNumber", batchNumber);
		tag.setLong("brewDay", brewDay);
		tag.setByte("routeId", (byte) routeId);
		tag.setFloat("abv", abv);
		tag.setFloat("score", score);
		tag.setInteger("color", color);
		tag.setInteger("sealColor", sealColor);
		tag.setByte("agingMode", (byte) agingMode);
		tag.setInteger("agingYears", agingYears);
		tag.setFloat("residualRad", residualRad);
		tag.setFloat("cleanseRad", cleanseRad);
		tag.setInteger("xpBonus", xpBonus);
		tag.setBoolean("cherenkovGlow", cherenkovGlow);
		tag.setBoolean("igniteBurp", igniteBurp);
		tag.setFloat("instantHeal", instantHeal);
		tag.setBoolean("cureDebuffs", cureDebuffs);
		tag.setShort("restoreFood", (short) restoreFood);
		tag.setBoolean("extinguishFire", extinguishFire);
		tag.setBoolean("antiDizzy", antiDizzy);
		tag.setByte("specialTrait", (byte) specialTrait);
		tag.setShort("sweet", (short) sweet);
		tag.setShort("sour", (short) sour);
		tag.setShort("bitter", (short) bitter);
		tag.setShort("spicy", (short) spicy);
		tag.setByte("blendDepth", (byte) Math.min(127, Math.max(0, blendDepth)));
		if(blindLabel) tag.setBoolean("blindLabel", true);
		if(cellarDays > 0) tag.setInteger("cellarDays", cellarDays);
		if(cellarSecretMask != 0) tag.setInteger("cellarSecretMask", cellarSecretMask);
		if(cellarMutMask != 0) tag.setInteger("cellarMutMask", cellarMutMask);
		if(cellarFlags != 0) tag.setInteger("cellarFlags", cellarFlags);
		if(hazRadiation > 0.0F) tag.setFloat(NBT_HAZ_RAD, hazRadiation);
		if(hazDigamma > 0.0F) tag.setFloat(NBT_HAZ_DIGAMMA, hazDigamma);
		if(hazHot > 0.0F) tag.setFloat(NBT_HAZ_HOT, hazHot);
		if(hazBlinding > 0.0F) tag.setFloat(NBT_HAZ_BLINDING, hazBlinding);
		if(hazAsbestos > 0.0F) tag.setFloat(NBT_HAZ_ASBESTOS, hazAsbestos);
		if(hazCoal > 0.0F) tag.setFloat(NBT_HAZ_COAL, hazCoal);
		if(hazHydro > 0.0F) tag.setFloat(NBT_HAZ_HYDRO, hazHydro);
		if(hazExplosive > 0.0F) tag.setFloat(NBT_HAZ_EXPLOSIVE, hazExplosive);
		if(dropMask != DROP_NONE) {
			tag.setInteger("dropMask", dropMask);
			byte[] counts = new byte[DROP_FLAG_COUNT];
			for(int i = 0; i < DROP_FLAG_COUNT; i++) {
				counts[i] = (byte) Math.min(127, Math.max(0, getDropLevel(i)));
			}
			tag.setByteArray("dropCounts", counts);
		}
		if(decayMaxTicks > 0) tag.setInteger("decayMaxTicks", decayMaxTicks);
		if(decayNuclear) tag.setBoolean("decayNuclear", true);
		if(nukeCoreYield > 0) tag.setInteger("nukeCoreYield", nukeCoreYield);
		if(nukeIgniter) tag.setBoolean("nukeIgniter", true);
		if(nukeType != NUKE_TYPE_STANDARD) tag.setByte("nukeType", (byte) nukeType);

		NBTTagList tagsList = new NBTTagList();
		for(int i = 0; i < flavorTags.size(); i++) {
			tagsList.appendTag(new NBTTagString(flavorTags.get(i)));
		}
		tag.setTag("flavorTags", tagsList);

		NBTTagList effList = new NBTTagList();
		for(int i = 0; i < effects.size(); i++) {
			BrewEffect e = effects.get(i);
			NBTTagCompound et = new NBTTagCompound();
			et.setInteger("id", e.potionId);
			et.setInteger("dur", e.durationTicks);
			et.setByte("amp", (byte) e.amplifier);
			effList.appendTag(et);
		}
		tag.setTag("effects", effList);

		NBTTagList brewedList = new NBTTagList();
		for(int i = 0; i < brewedItems.size(); i++) {
			brewedList.appendTag(new NBTTagString(brewedItems.get(i)));
		}
		tag.setTag("brewedItems", brewedList);
		return tag;
	}

	public static BrewData readFromNBT(NBTTagCompound tag) {
		if(tag == null) return null;
		BrewData d = new BrewData();
		d.customName = tag.getString("customName");
		d.autoName = tag.getString("autoName");
		d.brewerName = tag.getString("brewerName");
		d.batchNumber = Math.max(1, tag.getInteger("batchNumber"));
		d.brewDay = Math.max(1L, tag.getLong("brewDay"));
		d.routeId = tag.getByte("routeId") & 0xFF;
		d.abv = tag.getFloat("abv");
		d.score = tag.getFloat("score");
		d.color = tag.hasKey("color") ? tag.getInteger("color") : 0xD99A3B;
		d.sealColor = tag.hasKey("sealColor") ? tag.getInteger("sealColor") : computeSealColor(d.score, d.cherenkovGlow);
		d.agingMode = tag.getByte("agingMode") & 0xFF;
		d.agingYears = tag.getInteger("agingYears");
		d.residualRad = tag.getFloat("residualRad");
		d.cleanseRad = tag.getFloat("cleanseRad");
		d.xpBonus = tag.getInteger("xpBonus");
		d.cherenkovGlow = tag.getBoolean("cherenkovGlow");
		d.igniteBurp = tag.getBoolean("igniteBurp");
		d.instantHeal = Math.max(0.0F, tag.getFloat("instantHeal"));
		d.cureDebuffs = tag.getBoolean("cureDebuffs");
		d.restoreFood = Math.max(0, tag.getShort("restoreFood"));
		d.extinguishFire = tag.getBoolean("extinguishFire");
		d.antiDizzy = tag.getBoolean("antiDizzy");
		d.specialTrait = tag.hasKey("specialTrait") ? (tag.getByte("specialTrait") & 0xFF) : TRAIT_NONE;
		d.sweet = tag.getShort("sweet");
		d.sour = tag.getShort("sour");
		d.bitter = tag.getShort("bitter");
		d.spicy = tag.getShort("spicy");
		d.blendDepth = tag.hasKey("blendDepth") ? (tag.getByte("blendDepth") & 0xFF) : 0;
		d.blindLabel = tag.getBoolean("blindLabel");
		d.cellarDays = Math.max(0, tag.getInteger("cellarDays"));
		if(tag.hasKey("cellarSecretMask")) {
			d.cellarSecretMask = tag.getInteger("cellarSecretMask");
		} else if(tag.hasKey("cellarSecret")) {
			int legacy = tag.getByte("cellarSecret") & 0xFF;
			d.cellarSecretMask = (legacy >= 1 && legacy <= SECRET_COUNT) ? (1 << (legacy - 1)) : 0;
		} else {
			d.cellarSecretMask = 0;
		}
		d.cellarMutMask = tag.getInteger("cellarMutMask");
		d.cellarFlags = tag.getInteger("cellarFlags");
		d.hazRadiation = Math.max(0.0F, tag.getFloat(NBT_HAZ_RAD));
		d.hazDigamma = Math.max(0.0F, tag.getFloat(NBT_HAZ_DIGAMMA));
		d.hazHot = Math.max(0.0F, tag.getFloat(NBT_HAZ_HOT));
		d.hazBlinding = Math.max(0.0F, tag.getFloat(NBT_HAZ_BLINDING));
		d.hazAsbestos = Math.max(0.0F, tag.getFloat(NBT_HAZ_ASBESTOS));
		d.hazCoal = Math.max(0.0F, tag.getFloat(NBT_HAZ_COAL));
		d.hazHydro = Math.max(0.0F, tag.getFloat(NBT_HAZ_HYDRO));
		d.hazExplosive = Math.max(0.0F, tag.getFloat(NBT_HAZ_EXPLOSIVE));
		if(tag.hasKey("dropCounts")) {
			byte[] counts = tag.getByteArray("dropCounts");
			int n = Math.min(DROP_FLAG_COUNT, counts.length);
			for(int i = 0; i < n; i++) {
				d.dropCounts[i] = Math.max(0, Math.min(MAX_DROP_STACK, counts[i] & 0xFF));
			}
			d.rebuildDropMaskFromCounts();
		} else if(tag.hasKey("dropMask")) {
			d.dropMask = tag.getInteger("dropMask");
			for(int i = 0; i < DROP_FLAG_COUNT; i++) {
				if((d.dropMask & (1 << i)) != 0) d.dropCounts[i] = 1;
			}
		} else if(tag.hasKey("dropBehavior")) {
			// 兼容旧版单一枚举存档字段
			int legacy = tag.getByte("dropBehavior") & 0xFF;
			switch(legacy) {
			case 1: d.setDropStack(0, 1); break;
			case 2: d.setDropStack(5, 1); break;
			case 3: d.setDropStack(8, 1); break;
			case 4: d.setDropStack(9, 1); break;
			case 5: d.setDropStack(10, 1); break;
			case 6: d.setDropStack(11, 1); break;
			default: d.dropMask = DROP_NONE; break;
			}
		} else {
			d.dropMask = DROP_NONE;
		}
		d.decayMaxTicks = Math.max(0, tag.getInteger("decayMaxTicks"));
		d.decayNuclear = tag.getBoolean("decayNuclear");
		d.nukeCoreYield = Math.max(0, Math.min(MAX_NUKE_YIELD, tag.getInteger("nukeCoreYield")));
		d.nukeIgniter = tag.getBoolean("nukeIgniter");
		if(tag.hasKey("nukeType")) {
			d.nukeType = tag.getByte("nukeType") & 0xFF;
		} else if(tag.getBoolean("nukeBalefire")) {
			d.nukeType = NUKE_TYPE_BALEFIRE;
		} else {
			d.nukeType = NUKE_TYPE_STANDARD;
		}

		NBTTagList tagsList = tag.getTagList("flavorTags", Constants.NBT.TAG_STRING);
		for(int i = 0; i < tagsList.tagCount(); i++) {
			String s = tagsList.getStringTagAt(i);
			if(s != null && s.length() > 0) d.flavorTags.add(s);
		}

		NBTTagList effList = tag.getTagList("effects", Constants.NBT.TAG_COMPOUND);
		for(int i = 0; i < effList.tagCount(); i++) {
			NBTTagCompound et = effList.getCompoundTagAt(i);
			d.effects.add(new BrewEffect(et.getInteger("id"), et.getInteger("dur"), et.getByte("amp") & 0xFF));
		}

		NBTTagList brewedList = tag.getTagList("brewedItems", Constants.NBT.TAG_STRING);
		for(int i = 0; i < brewedList.tagCount(); i++) {
			String s = brewedList.getStringTagAt(i);
			if(s != null && s.length() > 0) d.brewedItems.add(s);
		}
		d.normalizeRadiation();
		return d;
	}

	public static BrewData fromStack(ItemStack stack) {
		if(stack == null || !stack.hasTagCompound()) return null;
		NBTTagCompound root = stack.getTagCompound();
		if(!root.hasKey(NBT_ROOT, Constants.NBT.TAG_COMPOUND)) return null;
		return readFromNBT(root.getCompoundTag(NBT_ROOT));
	}

	public void writeToStack(ItemStack stack) {
		if(stack == null) return;
		if(!stack.hasTagCompound()) stack.setTagCompound(new NBTTagCompound());
		stack.getTagCompound().setTag(NBT_ROOT, writeToNBT());
	}

	public void serialize(ByteBuf buf) {
		ByteBufUtils.writeTag(buf, writeToNBT());
	}

	public static BrewData deserialize(ByteBuf buf) {
		NBTTagCompound tag = ByteBufUtils.readTag(buf);
		return readFromNBT(tag);
	}
}
