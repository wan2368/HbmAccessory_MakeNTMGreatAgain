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
		default:                   return null;
		}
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
