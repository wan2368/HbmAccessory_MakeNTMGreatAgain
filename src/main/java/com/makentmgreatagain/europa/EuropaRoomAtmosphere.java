package com.makentmgreatagain.europa;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;

import com.hbm.handler.pollution.PollutionHandler.PollutionType;
import com.hbm.inventory.fluid.FluidType;
import com.hbm.inventory.fluid.Fluids;
import com.hbm.inventory.fluid.trait.FT_Corrosive;
import com.hbm.inventory.fluid.trait.FT_Flammable;
import com.hbm.inventory.fluid.trait.FT_Poison;
import com.hbm.inventory.fluid.trait.FT_Polluting;
import com.hbm.inventory.fluid.trait.FT_Toxin;
import com.hbm.inventory.fluid.trait.FT_VentRadiation;
import com.hbm.inventory.fluid.trait.FluidTrait;
import com.hbm.inventory.fluid.trait.FluidTrait.FluidReleaseType;
import com.hbm.util.ArmorRegistry.HazardClass;

import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;
import net.minecraftforge.common.util.Constants;

/**
 * 欧罗巴正压洁净室的房间级 O(1) 混匀人造大气气池（每秒 / 20 ticks 结算一次）：
 * <ul>
 *   <li>基准容积 {@code baseCapacity = volume * 1000F}（1 格空间 = 1000 mB = 101.325 kPa 标准大气基准）；</li>
 *   <li>真实总压 {@code (actualTotalGas / baseCapacity) * 101.325 kPa}，生理/燃烧判定统一按各气体分压（kPa）；</li>
 *   <li>正压空气洗涤机仅处理室内已有 {@code Eeloo大气}，按 10% 含氧率将其洗去 90% 毒气、最多留下对应 10 kPa 氧气；
 *       无 {@code Eeloo大气} 后不再凭空产氧，也不自动除碳（{@code 二氧化碳} 仅能由多用途大气采集机抽除）；</li>
 *   <li>支持 NBT 版本号迁移（v1 旧存档保留氧气并一次性清零旧版 75% 假二氧化碳，确保零停机过渡）与负压/正压破口换气物理。</li>
 * </ul>
 */
public final class EuropaRoomAtmosphere {

	public static final int STATUS_SEALED = 0;
	public static final int STATUS_DEPRESSURIZING = 1;
	public static final int STATUS_OVERSIZED = 2;
	public static final int STATUS_UNSEALED = 3;

	/** 标准 1 atm 基准气压（kPa）。 */
	public static final float STD_ATM_KPA = 101.325F;

	/** NBT 数据结构版本：v2 起采用真实低压/分压模型，加载 v1 旧档时自动清空历史遗留假 CO2。 */
	public static final int NBT_SCHEMA_VERSION = 2;

	/** Eeloo大气中本身含有的氧气占比（10%，与低温分馏 1000 mB -> 100 mB 液氧严格一致）。 */
	public static final float EELOO_O2_YIELD = 0.10F;

	/** 预设洁净室（如开局孤台-01）初始氧分压比例：25% 标准压（~25.3 kPa，0 CO2）。 */
	public static final float INITIAL_CLEAN_O2_FRAC = 0.25F;

	/** 室内氧分压阈值（kPa）：15~35 kPa 为宜居舒适区，>35 kPa 富氧，>55 kPa 重度氧中毒。 */
	public static final float O2_SUFFOCATE_KPA = 5.0F;
	public static final float O2_SEVERE_LOW_KPA = 10.0F;
	public static final float O2_MILD_LOW_KPA = 15.0F;
	public static final float O2_HYPEROXIA_MILD_KPA = 35.0F;
	public static final float O2_HYPEROXIA_SEVERE_KPA = 55.0F;

	/** 室内二氧化碳分压阈值（kPa）：>=5 kPa 轻度高碳酸血症，>=10 kPa 中重度掉血，>=15 kPa 严重窒息并熄灭室内燃烧设备。 */
	public static final float CO2_MILD_KPA = 5.0F;
	public static final float CO2_MODERATE_KPA = 10.0F;
	public static final float CO2_SEVERE_KPA = 15.0F;

	/** 隐藏机制：室内二氧化碳促进作物生长的起步分压阈值（kPa）。 */
	public static final float CO2_CROP_BOOST_MIN_KPA = 2.0F;

	/** 室内剧毒化学战剂 / 肺部·糜烂性毒气（带 FT_Toxin：氯气、光气、芥子气、尾氯化气等）分压阈值（kPa）。 */
	public static final float TOXIN_MILD_KPA = 0.05F;
	public static final float TOXIN_DANGER_KPA = 0.30F;
	public static final float TOXIN_LETHAL_KPA = 1.50F;

	/** 室内一般工业毒气 / 重金属烟雾（高硫天然气、氨、有毒烟雾、含铅烟雾等）分压阈值（kPa）。 */
	public static final float POISON_MILD_KPA = 0.20F;
	public static final float POISON_MODERATE_KPA = 1.00F;
	public static final float POISON_SEVERE_KPA = 3.00F;

	/** 室内腐蚀性气体分压阈值（kPa）：强腐蚀（rating >= 50）0.20 kPa 起效，中低腐蚀 0.50 kPa 起效。 */
	public static final float CORROSIVE_STRONG_MILD_KPA = 0.20F;
	public static final float CORROSIVE_WEAK_MILD_KPA = 0.50F;

	/** 室内放射性气体（六氟化铀、六氟化钚、氚、气态核废料等）起效分压阈值（kPa）。 */
	public static final float RAD_GAS_MIN_KPA = 0.05F;

	/** 室内可燃气体闪燃阈值：可燃气分压 >= 4.0 kPa 且 氧分压 >= 12.0 kPa 遇明火/燃烧源时触发室内闪燃。 */
	public static final float FLAMMABLE_FLASHOVER_KPA = 4.0F;
	public static final float FLAMMABLE_MIN_O2_KPA = 12.0F;

	/** 兼容既有 HUD/告警调用的室内毒气/腐蚀气基础告警阈值（kPa）。 */
	public static final float HAZARD_MILD_KPA = 0.20F;
	public static final float HAZARD_SEVERE_KPA = 1.50F;

	/** 室内原始 Eeloo大气 低于该标准压占比（20%，~20.3 kPa）时视为毒雾已清除、满足洁净室准入。 */
	public static final float CLEAN_RAW_PRESSURE_FRAC = 0.20F;

	/** 多用途大气采集机抽气气压下限（0.01 atm ≈ 1.01 kPa），与航天版进气机停抽阈值对齐，防止地表强抽制造太空真空。 */
	public static final float INTAKE_MIN_PRESSURE_FRAC = 0.01F;

	/** 单台正压空气洗涤机处理 Eeloo大气 的保底速率（mB/s）。 */
	public static final float SCRUBBER_MIN_RATE = 600.0F;

	/** 航天版「通风口 (TileEntityAirPump)」汽化膨胀比：1 mB 储罐液态气 = 200 mB 室内气态池（对齐航天版 1 mB/格 @ 0.20 atm）。 */
	public static final float AIR_PUMP_GAS_EXPANSION = 200.0F;
	/** 液氧相变倍率（1 mB 液氧 ↔ 20 mB 室内气态氧）：可调节通风口放液氧 1:20 膨胀，进气/压缩机收液氧 20:1 液化，100% 物理守恒。 */
	public static final float LIQUID_OXYGEN_EXPANSION = 20.0F;

	/** 室内顽固杂气条目数上限，防止极端情况无限膨胀 NBT。 */
	private static final int MAX_OTHER_GAS_TYPES = 32;

	private int volume;
	private float baseCapacity;
	private float oxygenMb;
	private float co2Mb;
	private float rawEelooAirMb;
	private float steamMb;
	private float smokeMb;
	private final Map<String, Float> otherGases = new HashMap<String, Float>();
	/** 经由航天版「通风口」按 1:200 汽化注入的气池份额（采集机/洗涤器抽取时按 200:1 折算回储罐，彻底杜绝刷气漏洞）。 */
	private float pumpExpandedO2Mb = 0.0F;
	private float pumpExpandedCo2Mb = 0.0F;
	private final Map<String, Float> pumpExpandedOtherMb = new HashMap<String, Float>();

	private int status = STATUS_UNSEALED;
	private int breachCount = 0;
	/** 上次室内可燃气闪燃的世界 tick（用于冷却限流，不持久化）。 */
	private long lastFlashoverTick = -1000L;
	/** 落日七号专属动态室温（°C，普通/欧罗巴存档保持 NaN 不写入 NBT，零副作用）。 */
	private float dynamicTempC = Float.NaN;
	private boolean thermalParamsInitialized = false;
	private float cachedInsulation = 0.50F;
	private float cachedInternalHeatC = 0.0F;
	private float activeCoolingDeltaC = 0.0F;

	/** 单个 FT_Toxin 剧毒气体的瞬时分压条目。 */
	public static final class ToxinGasEntry {
		public final FluidType type;
		public final float kpa;

		public ToxinGasEntry(FluidType type, float kpa) {
			this.type = type;
			this.kpa = kpa;
		}
	}

	/** 房间单次扫描汇总的危险气体与可视化雾效快照（全服务端权威计算）。 */
	public static final class HazardSummary {
		public float toxinKpa;
		public float poisonKpa;
		public float strongCorrosiveKpa;
		public float weakCorrosiveKpa;
		public float radGasKpa;
		public float radPerSec;
		public float flammableKpa;
		public boolean hasBlisteringToxin;
		public int fogColorRgb = 0xBAB572;
		public float fogIntensity = 0.0F;
		public byte buoyancy = 0;
		public List<ToxinGasEntry> toxinGases = Collections.emptyList();

		public boolean hasToxicAlert() {
			return toxinKpa >= TOXIN_MILD_KPA || poisonKpa >= POISON_MILD_KPA;
		}

		public boolean hasCorrosiveAlert() {
			return strongCorrosiveKpa >= CORROSIVE_STRONG_MILD_KPA || weakCorrosiveKpa >= CORROSIVE_WEAK_MILD_KPA;
		}

		public boolean hasRadAlert() {
			return radGasKpa >= RAD_GAS_MIN_KPA && radPerSec > 0.01F;
		}

		public boolean hasFlammableAlert() {
			return flammableKpa >= FLAMMABLE_FLASHOVER_KPA;
		}

		public boolean hasCropSuppressHazard() {
			return toxinKpa >= TOXIN_DANGER_KPA || poisonKpa >= POISON_MODERATE_KPA
					|| strongCorrosiveKpa >= 0.30F || weakCorrosiveKpa >= 1.50F;
		}

		public boolean hasCropWitherHazard() {
			return toxinKpa >= 1.00F || poisonKpa >= 2.50F
					|| strongCorrosiveKpa >= 0.80F || weakCorrosiveKpa >= 3.00F;
		}
	}

	public EuropaRoomAtmosphere() {
		this(1, 1.0F);
	}

	/**
	 * 初始化房间气池。
	 * @param volume 房间格数（>= 1）
	 * @param initialHaze 初始雾霾度（1.0 = 全是原始 Eeloo大气，0.0 = 预设洁净室 25% 氧分压 + 0 CO2）
	 */
	public EuropaRoomAtmosphere(int volume, float initialHaze) {
		this.volume = Math.max(1, volume);
		this.baseCapacity = this.volume * 1000.0F;
		float h = clamp01(initialHaze);
		this.rawEelooAirMb = this.baseCapacity * h;
		float clean = this.baseCapacity * (1.0F - h);
		this.oxygenMb = clean * INITIAL_CLEAN_O2_FRAC;
		this.co2Mb = 0.0F;
		this.steamMb = 0.0F;
		this.smokeMb = 0.0F;
	}

	/** 按行星室外背景大气配置初始化新激活的密闭室气池（地球 25% O2 + 75% 液氮，真空星球 0 kPa，外星按真实 CBT_Atmosphere）。 */
	public EuropaRoomAtmosphere(int volume, PlanetAtmosphereProfile outdoor) {
		this.volume = Math.max(1, volume);
		this.baseCapacity = this.volume * 1000.0F;
		this.oxygenMb = 0.0F;
		this.co2Mb = 0.0F;
		this.rawEelooAirMb = 0.0F;
		this.steamMb = 0.0F;
		this.smokeMb = 0.0F;
		if(outdoor != null && !outdoor.isVacuumWorld) {
			addOutdoorAtmosphereScaledLocked(this.baseCapacity, outdoor);
		}
	}

	private void addOutdoorAtmosphereScaledLocked(float volumeMb, PlanetAtmosphereProfile outdoor) {
		if(outdoor == null || outdoor.isVacuumWorld || volumeMb <= 0.0F) return;
		if(outdoor.o2Atm > 0.0F) {
			this.oxygenMb += volumeMb * outdoor.o2Atm;
		}
		if(outdoor.co2Atm > 0.0F) {
			this.co2Mb += volumeMb * outdoor.co2Atm;
		}
		if(outdoor.rawEelooAtm > 0.0F) {
			this.rawEelooAirMb += volumeMb * outdoor.rawEelooAtm;
		}
		if(!outdoor.otherGasAtms.isEmpty()) {
			for(Map.Entry<String, Float> e : outdoor.otherGasAtms.entrySet()) {
				if(e.getKey() != null && e.getValue() != null && e.getValue().floatValue() > 0.0F) {
					addOtherGasLocked(e.getKey(), volumeMb * e.getValue().floatValue());
				}
			}
		}
	}

	/** 按给定目标格数等比复制当前气池（用于关闭气闸门分舱或拆毁洗涤机转交残留室）。 */
	public synchronized EuropaRoomAtmosphere copyScaledToVolume(int newVolume) {
		int v = Math.max(1, newVolume);
		EuropaRoomAtmosphere copy = new EuropaRoomAtmosphere(v, 1.0F);
		float ratio = (this.baseCapacity > 1.0F) ? ((v * 1000.0F) / this.baseCapacity) : 1.0F;
		copy.oxygenMb = this.oxygenMb * ratio;
		copy.co2Mb = this.co2Mb * ratio;
		copy.rawEelooAirMb = this.rawEelooAirMb * ratio;
		copy.steamMb = this.steamMb * ratio;
		copy.smokeMb = this.smokeMb * ratio;
		copy.otherGases.clear();
		for(Map.Entry<String, Float> e : this.otherGases.entrySet()) {
			float amt = e.getValue().floatValue() * ratio;
			if(amt >= 1.0F) {
				copy.otherGases.put(e.getKey(), Float.valueOf(amt));
			}
		}
		copy.pumpExpandedO2Mb = Math.min(copy.oxygenMb, this.pumpExpandedO2Mb * ratio);
		copy.pumpExpandedCo2Mb = Math.min(copy.co2Mb, this.pumpExpandedCo2Mb * ratio);
		copy.pumpExpandedOtherMb.clear();
		for(Map.Entry<String, Float> e : this.pumpExpandedOtherMb.entrySet()) {
			float amt = e.getValue().floatValue() * ratio;
			Float capObj = copy.otherGases.get(e.getKey());
			if(amt >= 1.0F && capObj != null) {
				copy.pumpExpandedOtherMb.put(e.getKey(), Float.valueOf(Math.min(capObj.floatValue(), amt)));
			}
		}
		copy.status = this.status;
		copy.breachCount = this.breachCount;
		// 继承落日七号动态室温与热工状态，防止关门分舱瞬间 dynamicTempC 退化为 NaN 飙回 350~520°C 室外温度
		copy.dynamicTempC = this.dynamicTempC;
		copy.thermalParamsInitialized = this.thermalParamsInitialized;
		copy.cachedInsulation = this.cachedInsulation;
		copy.cachedInternalHeatC = this.cachedInternalHeatC;
		copy.cachedSharedWallDeltaC = this.cachedSharedWallDeltaC;
		copy.activeCoolingDeltaC = this.activeCoolingDeltaC;
		copy.activeCoolingFloorTempC = this.activeCoolingFloorTempC;
		copy.phaseChangeCoolingC = this.phaseChangeCoolingC;
		copy.ventLiquidCoolingC = this.ventLiquidCoolingC;
		copy.ventLiquidFloorTempC = this.ventLiquidFloorTempC;
		return copy;
	}

	/** 房间体积变化时平滑适配基准容积（欧罗巴兼容重载）。 */
	public synchronized void adaptVolume(int newVolume) {
		adaptVolume(newVolume, PlanetAtmosphereProfile.EUROPA);
	}

	/** 房间体积变化（例如开合室内隔断门、摆拆方块）时平滑适配基准容积，大幅扩容时按当前星球真实室外大气补入新增空间。 */
	public synchronized void adaptVolume(int newVolume, PlanetAtmosphereProfile outdoor) {
		int v = Math.max(1, newVolume);
		if(v == this.volume) return;
		float oldCap = this.baseCapacity;
		float newCap = v * 1000.0F;
		this.volume = v;
		this.baseCapacity = newCap;

		if(newCap > oldCap) {
			// 空间变大：微小变动（<= 20 格，例如室内拆方块）保持绝对气体量守恒不凭空刷气；
			// 大幅扩容（> 20 格，例如打通未净化新房间）按新增空间补充当前星球室外大气
			float added = newCap - oldCap;
			if(v - Math.round(oldCap / 1000.0F) > 20) {
				addOutdoorAtmosphereScaledLocked(added, outdoor != null ? outdoor : PlanetAtmosphereProfile.EUROPA);
			}
		} else if(oldCap > 1.0F) {
			// 空间变小：主空气按比例缩小，顽固杂气同样按体积占比切分（脱离的子舱会由 preservePartitionedSubRooms 拿走另一份）
			float scale = newCap / oldCap;
			this.oxygenMb *= scale;
			this.co2Mb *= scale;
			this.rawEelooAirMb *= scale;
			this.steamMb *= scale;
			this.smokeMb *= scale;
			this.pumpExpandedO2Mb = Math.min(this.oxygenMb, this.pumpExpandedO2Mb * scale);
			this.pumpExpandedCo2Mb = Math.min(this.co2Mb, this.pumpExpandedCo2Mb * scale);
			Iterator<Map.Entry<String, Float>> it = this.otherGases.entrySet().iterator();
			while(it.hasNext()) {
				Map.Entry<String, Float> e = it.next();
				float nv = e.getValue().floatValue() * scale;
				if(nv < 1.0F) {
					it.remove();
				} else {
					e.setValue(Float.valueOf(nv));
				}
			}
			scaleMapValuesLocked(this.pumpExpandedOtherMb, scale);
			clampPumpExpandedLocked();
		}
	}

	/** 物理守恒合并另一气池（例如拆墙/开气闸连通两个舱室或接管残留室）：按两舱实际绝对气量统一累加并更新容积。 */
	public void absorbFrom(EuropaRoomAtmosphere other) {
		if(other == null || other == this) return;
		int idA = System.identityHashCode(this);
		int idB = System.identityHashCode(other);
		Object first = (idA <= idB) ? this : other;
		Object second = (idA <= idB) ? other : this;
		synchronized(first) {
			synchronized(second) {
				int volA = Math.max(1, this.volume);
				int volB = Math.max(1, other.volume);
				int newVolume = Math.max(1, volA + volB);
				float newCap = newVolume * 1000.0F;
				this.volume = newVolume;
				this.baseCapacity = newCap;

				// 合并两舱动态室温：按原容积加权平均，若一方尚未初始化则继承另一方温度，避免开门并舱温度突变
				if(!Float.isNaN(this.dynamicTempC) && !Float.isNaN(other.dynamicTempC)) {
					this.dynamicTempC = (this.dynamicTempC * volA + other.dynamicTempC * volB) / (float) newVolume;
				} else if(Float.isNaN(this.dynamicTempC) && !Float.isNaN(other.dynamicTempC)) {
					this.dynamicTempC = other.dynamicTempC;
				}
				if(other.thermalParamsInitialized) {
					if(!this.thermalParamsInitialized) {
						this.cachedInsulation = other.cachedInsulation;
						this.thermalParamsInitialized = true;
					} else {
						this.cachedInsulation = (this.cachedInsulation * volA + other.cachedInsulation * volB) / (float) newVolume;
					}
				}
				this.activeCoolingDeltaC = Math.min(200.0F, Math.max(this.activeCoolingDeltaC, other.activeCoolingDeltaC));
				this.activeCoolingFloorTempC = Math.min(this.activeCoolingFloorTempC, other.activeCoolingFloorTempC);
				this.phaseChangeCoolingC = Math.min(45.0F, Math.max(this.phaseChangeCoolingC, other.phaseChangeCoolingC));
				this.ventLiquidCoolingC = Math.min(70.0F, Math.max(this.ventLiquidCoolingC, other.ventLiquidCoolingC));
				this.ventLiquidFloorTempC = Math.min(this.ventLiquidFloorTempC, other.ventLiquidFloorTempC);

				this.oxygenMb = Math.min(newCap * 4.0F, Math.max(0.0F, this.oxygenMb) + Math.max(0.0F, other.oxygenMb));
				this.co2Mb = Math.min(newCap * 4.0F, Math.max(0.0F, this.co2Mb) + Math.max(0.0F, other.co2Mb));
				this.rawEelooAirMb = Math.min(newCap * 4.0F, Math.max(0.0F, this.rawEelooAirMb) + Math.max(0.0F, other.rawEelooAirMb));
				this.steamMb = Math.min(newCap * 2.0F, Math.max(0.0F, this.steamMb) + Math.max(0.0F, other.steamMb));
				this.smokeMb = Math.min(newCap * 4.0F, Math.max(0.0F, this.smokeMb) + Math.max(0.0F, other.smokeMb));

				for(Map.Entry<String, Float> e : other.otherGases.entrySet()) {
					if(e.getValue() != null && e.getValue().floatValue() > 0.0F) {
						addOtherGasLocked(e.getKey(), e.getValue().floatValue());
					}
				}
				this.pumpExpandedO2Mb = Math.min(this.oxygenMb, Math.max(0.0F, this.pumpExpandedO2Mb) + Math.max(0.0F, other.pumpExpandedO2Mb));
				this.pumpExpandedCo2Mb = Math.min(this.co2Mb, Math.max(0.0F, this.pumpExpandedCo2Mb) + Math.max(0.0F, other.pumpExpandedCo2Mb));
				for(Map.Entry<String, Float> e : other.pumpExpandedOtherMb.entrySet()) {
					if(e.getValue() != null && e.getValue().floatValue() > 0.0F) {
						addPumpExpandedOtherLocked(e.getKey(), e.getValue().floatValue());
					}
				}
				clampPumpExpandedLocked();
			}
		}
	}

	private void addPumpExpandedOtherLocked(String key, float addMb) {
		if(key == null || key.isEmpty() || addMb <= 0.0F) return;
		Float capObj = otherGases.get(key);
		if(capObj == null || capObj.floatValue() < 1.0F) {
			pumpExpandedOtherMb.remove(key);
			return;
		}
		Float prev = pumpExpandedOtherMb.get(key);
		float next = Math.min(capObj.floatValue(), (prev != null ? prev.floatValue() : 0.0F) + addMb);
		if(next >= 1.0F) {
			pumpExpandedOtherMb.put(key, Float.valueOf(next));
		}
	}

	private static void scaleMapValuesLocked(Map<String, Float> map, float scale) {
		if(map.isEmpty()) return;
		Iterator<Map.Entry<String, Float>> it = map.entrySet().iterator();
		while(it.hasNext()) {
			Map.Entry<String, Float> e = it.next();
			float nv = (e.getValue() != null ? e.getValue().floatValue() : 0.0F) * scale;
			if(nv < 1.0F) {
				it.remove();
			} else {
				e.setValue(Float.valueOf(nv));
			}
		}
	}

	private void clampPumpExpandedLocked() {
		pumpExpandedO2Mb = Math.max(0.0F, Math.min(oxygenMb, pumpExpandedO2Mb));
		pumpExpandedCo2Mb = Math.max(0.0F, Math.min(co2Mb, pumpExpandedCo2Mb));
		if(pumpExpandedOtherMb.isEmpty()) return;
		Iterator<Map.Entry<String, Float>> it = pumpExpandedOtherMb.entrySet().iterator();
		while(it.hasNext()) {
			Map.Entry<String, Float> e = it.next();
			Float capObj = otherGases.get(e.getKey());
			if(capObj == null || capObj.floatValue() < 1.0F) {
				it.remove();
				continue;
			}
			float clamped = Math.min(capObj.floatValue(), e.getValue() != null ? e.getValue().floatValue() : 0.0F);
			if(clamped < 1.0F) {
				it.remove();
			} else {
				e.setValue(Float.valueOf(clamped));
			}
		}
	}

	public synchronized int getVolume() {
		return volume;
	}

	public synchronized float getBaseCapacity() {
		return baseCapacity;
	}

	public synchronized float getOxygenMb() {
		return oxygenMb;
	}

	public synchronized float getCo2Mb() {
		return co2Mb;
	}

	public synchronized float getRawEelooAirMb() {
		return rawEelooAirMb;
	}

	public synchronized float getSmokeMb() {
		return smokeMb;
	}

	public synchronized float getSteamMb() {
		return steamMb;
	}

	/** 返回室内所有顽固杂气的线程安全快照（流体注册名 -> 当前 mB），供航天版 atm 分压换算读取。 */
	public synchronized Map<String, Float> snapshotOtherGases() {
		if(otherGases.isEmpty()) return Collections.emptyMap();
		return new HashMap<String, Float>(otherGases);
	}

	public synchronized int getStatus() {
		return status;
	}

	public synchronized void setStatus(int status, int breachCount) {
		this.status = status;
		this.breachCount = Math.max(0, breachCount);
	}

	public synchronized int getBreachCount() {
		return breachCount;
	}

	// ---- 落日七号专属动态温度平衡接口（普通/欧罗巴存档不触发、零开销） ----

	public synchronized boolean hasDynamicTemp() {
		return !Float.isNaN(dynamicTempC);
	}

	public synchronized boolean hasThermalParamsInitialized() {
		return thermalParamsInitialized;
	}

	public synchronized float getDynamicTempC(float fallbackOutdoorTempC) {
		return Float.isNaN(dynamicTempC) ? fallbackOutdoorTempC : dynamicTempC;
	}

	public synchronized float getCachedInsulation() {
		return cachedInsulation;
	}

	public synchronized float getCachedInternalHeatC() {
		return cachedInternalHeatC;
	}

	private float phaseChangeCoolingC = 0.0F;
	private float ventLiquidCoolingC = 0.0F;
	private float ventLiquidFloorTempC = 16.0F;
	/** 落日七号专属相邻密闭舱共墙净传热（°C，正=隔壁热房串热，负=隔壁冷房散热；欧罗巴/普通档恒为 0）。 */
	private float cachedSharedWallDeltaC = 0.0F;
	/** 落日七号专属多台主动制冷机每秒累加冷量槽（按底线从高到低分阶截断结算，每秒结算并清零）。 */
	private static final class MachineCoolerContribution {
		final float coolingDeltaC;
		final float minFloorTempC;

		MachineCoolerContribution(float coolingDeltaC, float minFloorTempC) {
			this.coolingDeltaC = coolingDeltaC;
			this.minFloorTempC = minFloorTempC;
		}
	}

	private final java.util.List<MachineCoolerContribution> machineCoolerEntries =
			new java.util.ArrayList<MachineCoolerContribution>(4);
	private float activeCoolingFloorTempC = 16.0F;
	private float machineCoolingAccumC = 0.0F;

	public synchronized float getActiveCoolingDeltaC() {
		return activeCoolingDeltaC + phaseChangeCoolingC + ventLiquidCoolingC;
	}

	public synchronized float getActiveCoolingFloorTempC() {
		return Math.max(0.0F, activeCoolingFloorTempC);
	}

	public synchronized void setCachedThermalParams(float insulation, float internalHeatDeltaC) {
		this.cachedInsulation = Math.max(0.0F, Math.min(0.95F, insulation));
		this.cachedInternalHeatC = Math.max(0.0F, internalHeatDeltaC);
		this.thermalParamsInitialized = true;
	}

	public synchronized void setCachedSharedWallDeltaC(float deltaC) {
		if(Float.isNaN(deltaC) || Float.isInfinite(deltaC)) deltaC = 0.0F;
		this.cachedSharedWallDeltaC = Math.max(-120.0F, Math.min(120.0F, deltaC));
	}

	public synchronized float getCachedSharedWallDeltaC() {
		return cachedSharedWallDeltaC;
	}

	/** 供舱室热交换制冷机/蒸发冷却每秒注入主动降温能力（取最大值语义，兼容旧调用，自动自然衰减）。 */
	public synchronized void applyActiveCoolingDelta(float coolingDeltaC) {
		if(coolingDeltaC > this.activeCoolingDeltaC) {
			this.activeCoolingDeltaC = Math.min(200.0F, coolingDeltaC);
		}
	}

	/**
	 * 供落日七号多台主动制冷机每秒叠加注入冷量（兼容旧调用，默认底线 16°C）。
	 */
	public synchronized void addMachineCoolingDelta(float coolingDeltaC) {
		addMachineCoolingDelta(coolingDeltaC, 16.0F);
	}

	/**
	 * 供落日七号多台主动制冷机每秒叠加注入带制冷底线的冷量（每秒结算时按底线从高到低分阶截断，室内极限锁定 0°C）。
	 */
	public synchronized void addMachineCoolingDelta(float coolingDeltaC, float minFloorTempC) {
		if(coolingDeltaC <= 0.0F) return;
		this.machineCoolerEntries.add(new MachineCoolerContribution(
				Math.min(200.0F, coolingDeltaC), Math.max(0.0F, minFloorTempC)));
		this.machineCoolingAccumC = Math.min(200.0F, this.machineCoolingAccumC + coolingDeltaC);
	}

	/** 供室内干冰块/冰/浮冰等消耗型相变冷源每秒刷新吸热冷量（封顶 45°C，移走后自动衰减）。 */
	public synchronized void setPhaseChangeCoolingC(float coolingDeltaC) {
		this.phaseChangeCoolingC = Math.max(0.0F, Math.min(45.0F, coolingDeltaC));
	}

	/**
	 * 供可调节通风口喷注低于室温的液态流体叠加瞬时汽化/显热冷却（封顶 70°C，停喷自然衰减）：
	 * 严守热力学底线，单靠液态流体喷淋绝不会把室温拉到低于流体自身温度（fluidTempC）。
	 */
	public synchronized void addVentLiquidCooling(float coolingDeltaC, float fluidTempC) {
		if(coolingDeltaC <= 0.0F) return;
		float clampedFloor = Math.max(16.0F, fluidTempC);
		if(this.ventLiquidCoolingC < 0.5F || clampedFloor < this.ventLiquidFloorTempC) {
			this.ventLiquidFloorTempC = clampedFloor;
		} else {
			// 多流体混合喷淋时按权重平滑追踪流体最低温底线
			this.ventLiquidFloorTempC += (clampedFloor - this.ventLiquidFloorTempC) * 0.25F;
		}
		this.ventLiquidCoolingC = Math.min(70.0F, this.ventLiquidCoolingC + coolingDeltaC);
	}

	/** 每秒推进一次落日七号密闭室动态热平衡。 */
	public synchronized void stepDynamicTempSecond(float outdoorTempC) {
		float ambientBaseline = 22.0F;
		float heatInfiltration = (outdoorTempC - ambientBaseline) * (1.0F - cachedInsulation);
		float baseNoCool = ambientBaseline + heatInfiltration + cachedInternalHeatC + cachedSharedWallDeltaC;

		if(!this.machineCoolerEntries.isEmpty()) {
			int vol = Math.max(1, this.volume);
			// 按房间容积亚线性稀释整房制冷量：小室(<=128格)100%生效，大厂房需要多台或更强冷媒
			float coolVolScale = (vol <= 128) ? 1.0F : (float) Math.pow(vol / 128.0D, 0.52D);

			// 按 minFloorTempC 从高到低分阶排序：高底线介质（如 100°C 水冷）先卸高温，绝不击穿自身底线
			java.util.Collections.sort(this.machineCoolerEntries,
					new java.util.Comparator<MachineCoolerContribution>() {
						@Override
						public int compare(MachineCoolerContribution a, MachineCoolerContribution b) {
							return Float.compare(b.minFloorTempC, a.minFloorTempC);
						}
					});

			float stagedTemp = baseNoCool - this.phaseChangeCoolingC;
			float lowestFloor = 16.0F;
			for(int i = 0; i < this.machineCoolerEntries.size(); i++) {
				MachineCoolerContribution c = this.machineCoolerEntries.get(i);
				float scaledCool = c.coolingDeltaC / coolVolScale;
				if(scaledCool <= 0.0F) continue;
				if(stagedTemp > c.minFloorTempC) {
					stagedTemp = Math.max(c.minFloorTempC, stagedTemp - scaledCool);
					if(c.minFloorTempC < lowestFloor) {
						lowestFloor = c.minFloorTempC;
					}
				}
			}
			float effectiveCool = Math.max(0.0F, (baseNoCool - this.phaseChangeCoolingC) - stagedTemp);
			effectiveCool = Math.min(200.0F, effectiveCool);
			if(effectiveCool > this.activeCoolingDeltaC) {
				this.activeCoolingDeltaC = effectiveCool;
				this.activeCoolingFloorTempC = lowestFloor;
			} else if(lowestFloor < this.activeCoolingFloorTempC) {
				this.activeCoolingFloorTempC = lowestFloor;
			}
			this.machineCoolerEntries.clear();
			this.machineCoolingAccumC = 0.0F;
		} else if(this.machineCoolingAccumC > 0.0F) {
			int vol = Math.max(1, this.volume);
			float coolVolScale = (vol <= 128) ? 1.0F : (float) Math.pow(vol / 128.0D, 0.52D);
			float scaledCool = this.machineCoolingAccumC / coolVolScale;
			this.activeCoolingDeltaC = Math.min(200.0F, Math.max(this.activeCoolingDeltaC, scaledCool));
			this.machineCoolingAccumC = 0.0F;
		}

		float minAllowedTemp = Math.max(0.0F, Math.min(16.0F, this.activeCoolingFloorTempC));
		float baseTarget = baseNoCool - activeCoolingDeltaC - phaseChangeCoolingC;
		if(baseTarget < minAllowedTemp) baseTarget = minAllowedTemp;

		// 液态通风口喷淋冷却受流体自身温度下限约束（例如 20°C 水绝不能把房间冻到 16°C）
		float targetTemp = baseTarget;
		if(this.ventLiquidCoolingC > 0.05F) {
			float ventFloor = Math.max(16.0F, this.ventLiquidFloorTempC);
			if(baseTarget > ventFloor) {
				targetTemp = Math.max(ventFloor, baseTarget - this.ventLiquidCoolingC);
			}
		}
		float maxCap = Math.max(outdoorTempC + 160.0F, 260.0F);
		if(targetTemp > maxCap) targetTemp = maxCap;

		if(Float.isNaN(this.dynamicTempC)) {
			// 新建或刚封好的密闭室从室外温度起步，随后平滑降温/平衡
			this.dynamicTempC = outdoorTempC;
		} else {
			// 产热/蓄热速度与房间容积挂钩（大房间空气热容大、爬温更慢；小室约 5.8%/s，中型约 2.8%/s，大厅约 1.2%/s）
			int vol = Math.max(1, this.volume);
			float inertiaRate = 0.058F / (1.0F + (float) Math.pow(Math.max(0, vol - 48) / 140.0D, 0.55D));
			if(inertiaRate < 0.012F) inertiaRate = 0.012F;
			else if(inertiaRate > 0.058F) inertiaRate = 0.058F;
			float stepRate = (targetTemp < this.dynamicTempC) ? Math.min(0.085F, inertiaRate * 1.45F) : inertiaRate;
			this.dynamicTempC += (targetTemp - this.dynamicTempC) * stepRate;
			// 目标为 0°C 极限时防指数逼近悬停在 0.2°C，且严格锁定不跌破 0°C
			if(targetTemp <= 0.05F && this.dynamicTempC <= 0.45F) {
				this.dynamicTempC = 0.0F;
			} else if(this.dynamicTempC < 0.0F) {
				this.dynamicTempC = 0.0F;
			}
		}
		// 主动制冷、相变冷源与液态喷淋冷量自然衰减，必须持续供冷才能压住深层极热
		this.activeCoolingDeltaC *= 0.85F;
		if(this.activeCoolingDeltaC < 0.1F) {
			this.activeCoolingDeltaC = 0.0F;
			this.activeCoolingFloorTempC = 16.0F;
		}
		this.phaseChangeCoolingC *= 0.55F;
		if(this.phaseChangeCoolingC < 0.1F) this.phaseChangeCoolingC = 0.0F;
		this.ventLiquidCoolingC *= 0.88F;
		if(this.ventLiquidCoolingC < 0.1F) {
			this.ventLiquidCoolingC = 0.0F;
			this.ventLiquidFloorTempC = 16.0F;
		}
	}

	private float sumOtherGasesLocked() {
		if(otherGases.isEmpty()) return 0.0F;
		float s = 0.0F;
		for(Float v : otherGases.values()) {
			if(v != null && v.floatValue() > 0.0F) s += v.floatValue();
		}
		return s;
	}

	private float getRawTotalGasLocked() {
		return oxygenMb + co2Mb + rawEelooAirMb + smokeMb + steamMb + sumOtherGasesLocked();
	}

	/** 室内非瞬态（不会自动凝结/沉降）的持久气体总量（mB），防止借水蒸气垫压抽空持久气后再靠凝结制造真空。 */
	private float getPersistentGasLocked() {
		return oxygenMb + co2Mb + rawEelooAirMb + sumOtherGasesLocked();
	}

	/** 室内总压是否已降至进气机最低抽气下限（<= 0.01 atm ≈ 1.01 kPa）。 */
	public synchronized boolean isBelowIntakePressureFloor() {
		float floorMb = Math.max(1000.0F, baseCapacity) * INTAKE_MIN_PRESSURE_FRAC;
		return getRawTotalGasLocked() < floorMb + 1.0F;
	}

	/** 指定目标气体在当前室内气压下是否已触发进气机最低气压保护（有大气星球 1.0 kPa 防逃课；真空星球允许抽至真空）。 */
	public synchronized boolean isBelowIntakePressureFloor(FluidType target) {
		return isBelowIntakePressureFloor(target, false);
	}

	public synchronized boolean isBelowIntakePressureFloor(FluidType target, boolean isVacuumWorld) {
		if(isVacuumWorld) return false;
		float floorMb = Math.max(1000.0F, baseCapacity) * INTAKE_MIN_PRESSURE_FRAC;
		float basis = (target == Fluids.STEAM) ? getRawTotalGasLocked() : getPersistentGasLocked();
		float minNeed = (target == Fluids.OXYGEN) ? LIQUID_OXYGEN_EXPANSION
				: (isBreathableAirMixFluid(target) ? 2.0F : 1.0F);
		return basis < floorMb + minNeed;
	}

	/** 返回室内实际气体总储量（mB）；低压舱或真空舱可低于 {@code baseCapacity}。 */
	public synchronized float getTotalGasMb() {
		return getRawTotalGasLocked();
	}

	/** 氧气在当前实际总气体中的摩尔占比 [0..1]。 */
	public synchronized float getO2Ratio() {
		float total = getRawTotalGasLocked();
		return total > 0.001F ? clamp01(oxygenMb / total) : 0.0F;
	}

	/** 二氧化碳在当前实际总气体中的摩尔占比 [0..1]。 */
	public synchronized float getCO2Ratio() {
		float total = getRawTotalGasLocked();
		return total > 0.001F ? clamp01(co2Mb / total) : 0.0F;
	}

	/** 原始 Eeloo大气 在当前实际总气体中的摩尔占比 [0..1]。 */
	public synchronized float getRawAirRatio() {
		float total = getRawTotalGasLocked();
		return total > 0.001F ? clamp01(rawEelooAirMb / total) : 0.0F;
	}

	public synchronized float getSmokeRatio() {
		float total = getRawTotalGasLocked();
		return total > 0.001F ? clamp01(smokeMb / total) : 0.0F;
	}

	public synchronized float getSteamRatio() {
		float total = getRawTotalGasLocked();
		return total > 0.001F ? clamp01(steamMb / total) : 0.0F;
	}

	/** 相对于 1 标准大气压（101.325 kPa）的各组分分压占比（atm）。 */
	public synchronized float getO2PressureFrac() {
		return Math.max(0.0F, oxygenMb / Math.max(1000.0F, baseCapacity));
	}

	public synchronized float getCO2PressureFrac() {
		return Math.max(0.0F, co2Mb / Math.max(1000.0F, baseCapacity));
	}

	public synchronized float getRawAirPressureFrac() {
		return Math.max(0.0F, rawEelooAirMb / Math.max(1000.0F, baseCapacity));
	}

	public synchronized float getSmokePressureFrac() {
		return Math.max(0.0F, smokeMb / Math.max(1000.0F, baseCapacity));
	}

	/** 实时分压（kPa）。 */
	public synchronized float getO2Kpa() {
		return getO2PressureFrac() * STD_ATM_KPA;
	}

	public synchronized float getCO2Kpa() {
		return getCO2PressureFrac() * STD_ATM_KPA;
	}

	public synchronized float getRawAirKpa() {
		return getRawAirPressureFrac() * STD_ATM_KPA;
	}

	/**
	 * 隐藏机制：按室内二氧化碳分压（kPa）返回世界方块作物的额外生长加速倍率（0.0 = 无加成，1.0 = +100% 翻倍，2.5 = +250%）：
	 * <ul>
	 *   <li>&lt; 2 kPa：+0%</li>
	 *   <li>2 ~ 5 kPa：+50%</li>
	 *   <li>5 ~ 10 kPa：+100%</li>
	 *   <li>10 ~ 15 kPa：+150%</li>
	 *   <li>&ge; 15 kPa：+250%</li>
	 * </ul>
	 */
	public static float getCo2CropGrowthBonus(float co2Kpa) {
		if(co2Kpa < CO2_CROP_BOOST_MIN_KPA) return 0.0F;
		if(co2Kpa < CO2_MILD_KPA) return 0.50F;
		if(co2Kpa < CO2_MODERATE_KPA) return 1.00F;
		if(co2Kpa < CO2_SEVERE_KPA) return 1.50F;
		return 2.50F;
	}

	/** 富氧环境下室内燃烧设备的耗氧倍率：<=35 kPa 为 1.0x，35~55 kPa 为 1.5x，>55 kPa 为 2.0x。 */
	public synchronized float getCombustionO2Multiplier() {
		float o2Kpa = getO2Kpa();
		if(o2Kpa > O2_HYPEROXIA_SEVERE_KPA) return 2.0F;
		if(o2Kpa > O2_HYPEROXIA_MILD_KPA) return 1.5F;
		return 1.0F;
	}

	/**
	 * 计算房间实时大气压（kPa），与随身大气检测仪及正压空气洗涤机完全共用：
	 * <ul>
	 *   <li>密封舱室与泄压中舱室：严格按真实气体总量计算 {@code (actualTotalGas / baseCapacity) * 101.325 kPa}
	 *       （洗完 100 kPa Eeloo大气 后仅剩 10% 氧气时如实显示 ~10.1 kPa）；</li>
	 *   <li>未建压/超限：与室外当前气压一致。</li>
	 * </ul>
	 */
	public synchronized float computePressureKpa(float outdoorPressureKpa) {
		if(status == STATUS_SEALED || status == STATUS_DEPRESSURIZING) {
			float fillRatio = getRawTotalGasLocked() / Math.max(1000.0F, baseCapacity);
			float baseKpa = Math.max(0.0F, STD_ATM_KPA * fillRatio);
			// 落日七号理想气体热膨胀（仅当动态室温被 Corebound 激活时生效；欧罗巴与普通存档 dynamicTempC 恒为 NaN，100% 零影响）
			if(!Float.isNaN(dynamicTempC)) {
				float thermalFactor = (dynamicTempC + 273.15F) / 295.15F;
				if(thermalFactor < 0.90F) thermalFactor = 0.90F;
				else if(thermalFactor > 2.20F) thermalFactor = 2.20F;
				baseKpa *= thermalFactor;
			}
			return baseKpa;
		}
		return outdoorPressureKpa;
	}

	public synchronized float getOtherGasRatio() {
		float total = getRawTotalGasLocked();
		return total > 0.001F ? clamp01(sumOtherGasesLocked() / total) : 0.0F;
	}

	public synchronized boolean hasSignificantNonRawGases() {
		return oxygenMb > 50.0F || co2Mb > 50.0F || smokeMb > 10.0F || sumOtherGasesLocked() > 10.0F;
	}

	/** 是否已达到完全与室外平衡（欧罗巴兼容重载）。 */
	public synchronized boolean isFullyFlushedToOutdoor() {
		return isFullyFlushedToOutdoor(PlanetAtmosphereProfile.EUROPA);
	}

	/** 是否已达到完全与当前星球室外大气平衡（泄压完毕，可从活跃区注销休眠）。 */
	public synchronized boolean isFullyFlushedToOutdoor(PlanetAtmosphereProfile outdoor) {
		if(outdoor == null || outdoor.isEuropa) {
			return getRawAirPressureFrac() >= 0.98F && !hasSignificantNonRawGases();
		}
		if(outdoor.isVacuumWorld) {
			return getRawTotalGasLocked() < Math.max(50.0F, baseCapacity * 0.005F);
		}
		if(smokeMb > 10.0F || steamMb > 10.0F || rawEelooAirMb > 10.0F) return false;
		float denom = Math.max(1000.0F, baseCapacity);
		float tol = 0.025F;
		if(Math.abs((oxygenMb / denom) - outdoor.o2Atm) > tol) return false;
		if(Math.abs((co2Mb / denom) - outdoor.co2Atm) > tol) return false;
		// 检查所有杂气是否已与室外背景组分一致（无残留外来毒气/可燃气）
		for(Map.Entry<String, Float> e : otherGases.entrySet()) {
			float curAtm = (e.getValue() != null ? e.getValue().floatValue() : 0.0F) / denom;
			Float expObj = outdoor.otherGasAtms.get(e.getKey());
			float expAtm = (expObj != null) ? expObj.floatValue() : 0.0F;
			if(Math.abs(curAtm - expAtm) > Math.max(tol, expAtm * 0.05F)) return false;
		}
		for(Map.Entry<String, Float> e : outdoor.otherGasAtms.entrySet()) {
			float expAtm = (e.getValue() != null) ? e.getValue().floatValue() : 0.0F;
			if(expAtm <= tol) continue;
			Float curObj = otherGases.get(e.getKey());
			float curAtm = (curObj != null ? curObj.floatValue() : 0.0F) / denom;
			if(Math.abs(curAtm - expAtm) > Math.max(tol, expAtm * 0.05F)) return false;
		}
		return true;
	}

	/**
	 * 兼容旧版雾霾视觉/洁净室检测的综合雾霾度 [0..1]：
	 * 按基准容积分压占比计算，避免低压舱室中残留极少量毒雾就被分母放大成 90% 浓雾。
	 */
	public synchronized float getEffectiveHaze() {
		float rawFrac = getRawAirPressureFrac();
		float smokeVis = Math.min(0.45F, getSmokePressureFrac() * 0.85F);
		return clamp01(rawFrac + smokeVis);
	}

	/** 室内原始欧罗巴酸雾是否已降至安全线以下（< 20 kPa），供呼吸/进气机/航天版覆写统一判定。 */
	public synchronized boolean isAcidMistCleared() {
		return getRawAirPressureFrac() < CLEAN_RAW_PRESSURE_FRAC;
	}

	/** 是否满足「达标洁净室」基本条件（用于精密/化工机器准入与隔离室外酸雾）：必须气密、未超限且原始酸雾分压 < 20 kPa。 */
	public synchronized boolean isCompliantCleanRoom() {
		return status == STATUS_SEALED && isAcidMistCleared();
	}

	/**
	 * 正压空气洗涤机 1 秒（20 ticks）纯电结算：
	 * <ul>
	 *   <li>仅执行水蒸气自然凝结，并处理室内已有的原始 {@code Eeloo大气}；</li>
	 *   <li>严格按 10% 含氧率滤去 90% 毒气、最多留下对应 10% 氧气（整屋 101.3 kPa Eeloo大气 洗完仅剩 ~10.1 kPa 氧气）；</li>
	 *   <li>室内无 {@code Eeloo大气} 后不再凭空产氧，也不自动清除 {@code 二氧化碳}（需用多用途大气采集机抽除）或烟雾。</li>
	 * </ul>
	 */
	public synchronized void tickScrubberSecond() {
		tickPassiveDecayLocked();
		migrateLegacyEelooFromOtherGasesLocked();

		if(rawEelooAirMb > 0.0F) {
			float purgeRate = Math.max(SCRUBBER_MIN_RATE, baseCapacity * 0.08F);
			float converted = Math.min(rawEelooAirMb, purgeRate);
			rawEelooAirMb -= converted;
			if(rawEelooAirMb < 1.0F) {
				converted += rawEelooAirMb;
				rawEelooAirMb = 0.0F;
			}
			oxygenMb += converted * EELOO_O2_YIELD;
		}
	}

	/** 保留旧签名的薄兼容包装（不再区分湿洗，仅转发纯电 {@link #tickScrubberSecond()}）。 */
	public synchronized void tickScrubberSecond(boolean ignoredWetBoost) {
		tickScrubberSecond();
	}

	/** 判断给定流体是否属于进气机禁止抽取的烟雾或污染气体（允许 CO2 与 Duna空气）。 */
	public static boolean isSmokeOrPollutingFluid(FluidType type) {
		if(type == null || type == Fluids.NONE) return false;
		if(type == Fluids.SMOKE || type == Fluids.SMOKE_POISON || type == Fluids.SMOKE_LEADED) {
			return true;
		}
		if(type == Fluids.OXYGEN || type == Fluids.CARBONDIOXIDE || "DUNAAIR".equals(type.getName())) {
			return false;
		}
		return type.hasTrait(FT_Polluting.class);
	}

	/** 判断给定流体是否属于腐蚀度超过 50 的强腐蚀气体（进气机不可抽取）。 */
	public static boolean isHighCorrosiveFluid(FluidType type) {
		if(type == null || type == Fluids.NONE) return false;
		FT_Corrosive corr = type.getTrait(FT_Corrosive.class);
		return corr != null && corr.getRating() > 50;
	}

	/** 判断给定流体是否为原始未净化的 Eeloo大气（EELOO_AIR）。 */
	public static boolean isRawEelooAirFluid(FluidType type) {
		if(type == null || type == Fluids.NONE) return false;
		if(com.makentmgreatagain.init.ModFluids.EELOO_AIR != null
				&& com.makentmgreatagain.init.ModFluids.EELOO_AIR.type != null
				&& com.makentmgreatagain.init.ModFluids.EELOO_AIR.type != Fluids.NONE) {
			return type == com.makentmgreatagain.init.ModFluids.EELOO_AIR.type;
		}
		return "eeloo_air".equalsIgnoreCase(type.getName());
	}

	/** 判断杂气键名是否指向 Eeloo大气（用于旧存档自愈，将误入 otherGases 的 Eeloo大气 归并回 rawEelooAirMb）。 */
	public static boolean isRawEelooAirKey(String key) {
		if(key == null || key.isEmpty()) return false;
		if("EELOO_AIR".equalsIgnoreCase(key)) return true;
		if(com.makentmgreatagain.init.ModFluids.EELOO_AIR != null
				&& com.makentmgreatagain.init.ModFluids.EELOO_AIR.type != null
				&& com.makentmgreatagain.init.ModFluids.EELOO_AIR.type != Fluids.NONE) {
			return key.equalsIgnoreCase(com.makentmgreatagain.init.ModFluids.EELOO_AIR.type.getName());
		}
		return false;
	}

	private void migrateLegacyEelooFromOtherGasesLocked() {
		if(otherGases.isEmpty()) return;
		Iterator<Map.Entry<String, Float>> it = otherGases.entrySet().iterator();
		while(it.hasNext()) {
			Map.Entry<String, Float> e = it.next();
			if(isRawEelooAirKey(e.getKey())) {
				float amt = e.getValue() != null ? e.getValue().floatValue() : 0.0F;
				if(amt > 0.0F) {
					rawEelooAirMb = Math.min(baseCapacity * 4.0F, rawEelooAirMb + amt);
				}
				pumpExpandedOtherMb.remove(e.getKey());
				it.remove();
			}
		}
	}

	private static boolean canYieldWithDualRatio(float totalPool, float expandedPool, float normalRatio) {
		float exp = Math.min(totalPool, Math.max(0.0F, expandedPool));
		float direct = Math.max(0.0F, totalPool - exp);
		return direct >= normalRatio || exp >= AIR_PUMP_GAS_EXPANSION;
	}

	/**
	 * 守恒抽取单种气体：先按 {@code normalRatio} 抽取常规/通风口气池（普通气态 1:1，液氧 20:1），
	 * 再按 {@code 200:1} 折算抽取由航天版「通风口」汽化充入的份额，杜绝任何套利漏洞。
	 * @param outRem {@code [0] = 扣除后剩余总池量, [1] = 扣除后剩余汽化份额}
	 * @return 实际进入采集机/洗涤器储罐的 mB
	 */
	private static int extractPoolWithDualRatio(float totalPool, float expandedPool,
			int requestedTankMb, float maxPoolBudget, float normalRatio, float[] outRem) {
		float exp = Math.min(totalPool, Math.max(0.0F, expandedPool));
		float direct = Math.max(0.0F, totalPool - exp);
		float budget = Math.min(totalPool, Math.max(0.0F, maxPoolBudget));

		int fromDirect = Math.min(requestedTankMb, (int) Math.floor(Math.min(direct, budget) / normalRatio));
		float poolUsed = fromDirect * normalRatio;
		int remReq = requestedTankMb - fromDirect;

		int fromExpanded = 0;
		float expUsed = 0.0F;
		if(remReq > 0 && exp >= AIR_PUMP_GAS_EXPANSION) {
			float remBudget = Math.max(0.0F, budget - poolUsed);
			fromExpanded = Math.min(remReq, (int) Math.floor(Math.min(exp, remBudget) / AIR_PUMP_GAS_EXPANSION));
			expUsed = fromExpanded * AIR_PUMP_GAS_EXPANSION;
			poolUsed += expUsed;
		}
		float remTotal = Math.max(0.0F, totalPool - poolUsed);
		if(remTotal < 1.0F) remTotal = 0.0F;
		float remExp = Math.max(0.0F, Math.min(remTotal, exp - expUsed));
		if(remExp < 1.0F) remExp = 0.0F;
		outRem[0] = remTotal;
		outRem[1] = remExp;
		return fromDirect + fromExpanded;
	}

	/** 判断达标正压洁净室内是否允许进气机抽取指定气体并仍有可用储量。 */
	public synchronized boolean canExtractFluid(FluidType target) {
		if(target == null || target == Fluids.NONE) return false;
		if(isHighCorrosiveFluid(target)) return false;
		if(target == Fluids.OXYGEN) return canYieldWithDualRatio(oxygenMb, pumpExpandedO2Mb, LIQUID_OXYGEN_EXPANSION);
		if(target == Fluids.CARBONDIOXIDE) return canYieldWithDualRatio(co2Mb, pumpExpandedCo2Mb, 1.0F);
		if(isSmokeOrPollutingFluid(target) || isRawEelooAirFluid(target)) return false;
		if(target == Fluids.STEAM) return steamMb >= 1.0F;
		String key = target.getName();
		Float amt = otherGases.get(key);
		if(amt != null && amt.floatValue() >= 1.0F) {
			Float expObj = pumpExpandedOtherMb.get(key);
			return canYieldWithDualRatio(amt.floatValue(), expObj != null ? expObj.floatValue() : 0.0F, 1.0F);
		}
		if(isBreathableAirMixFluid(target)) {
			String n2Key = PlanetAtmosphereProfile.resolveNitrogenKey();
			Float n2 = otherGases.get(n2Key);
			if(n2 == null) return false;
			float o2Direct = Math.max(0.0F, oxygenMb - Math.min(oxygenMb, pumpExpandedO2Mb));
			Float n2ExpObj = pumpExpandedOtherMb.get(n2Key);
			float n2Exp = Math.min(n2.floatValue(), n2ExpObj != null ? n2ExpObj.floatValue() : 0.0F);
			float n2Direct = Math.max(0.0F, n2.floatValue() - n2Exp);
			// 8,000 mB AIR -> 500 mB 液氧 (16:1)，配合液氧 1:20 膨胀折算 1 mB AIR 需 1.25 mB O2 + 0.75 mB N2，彻底杜绝液氧->压缩空气->化工厂制氧套利
			if(o2Direct >= 1.25F && n2Direct >= 0.75F) return true;
			return oxygenMb >= 0.25F * AIR_PUMP_GAS_EXPANSION && n2.floatValue() >= 0.75F * AIR_PUMP_GAS_EXPANSION;
		}
		return false;
	}

	/** 守恒扣除洁净室气池中指定流体的 mB 储量（普通气态 1:1，液氧 20:1，航天版通风口汽化气体 200:1；默认受 1.0 kPa 防逃课下限保护）。 */
	public synchronized int extractFluidExact(FluidType target, int requestedMb) {
		return extractFluidExact(target, requestedMb, false);
	}

	/**
	 * 守恒扣除洁净室气池中指定流体的 mB 储量（普通气态 1:1，液氧 20:1，航天版通风口汽化气体 200:1 折算防刷）；
	 * 有大气星球保留 0.01 atm 底压防止抽真空逃课，真空星球可抽至 0。
	 */
	public synchronized int extractFluidExact(FluidType target, int requestedMb, boolean isVacuumWorld) {
		if(requestedMb <= 0 || !canExtractFluid(target)) return 0;

		float maxPoolBudget = Float.MAX_VALUE;
		if(!isVacuumWorld) {
			float floorMb = Math.max(1000.0F, baseCapacity) * INTAKE_MIN_PRESSURE_FRAC;
			float basis = (target == Fluids.STEAM) ? getRawTotalGasLocked() : getPersistentGasLocked();
			maxPoolBudget = Math.max(0.0F, basis - floorMb);
			if(maxPoolBudget < 1.0F) return 0;
		}

		float[] rem = new float[2];
		if(target == Fluids.OXYGEN) {
			int taken = extractPoolWithDualRatio(oxygenMb, pumpExpandedO2Mb, requestedMb, maxPoolBudget, LIQUID_OXYGEN_EXPANSION, rem);
			oxygenMb = rem[0];
			pumpExpandedO2Mb = rem[1];
			return taken;
		}
		if(target == Fluids.CARBONDIOXIDE) {
			int taken = extractPoolWithDualRatio(co2Mb, pumpExpandedCo2Mb, requestedMb, maxPoolBudget, 1.0F, rem);
			co2Mb = rem[0];
			pumpExpandedCo2Mb = rem[1];
			return taken;
		}
		if(target == Fluids.STEAM) {
			int avail = (int) Math.floor(Math.min(steamMb, maxPoolBudget));
			int taken = Math.min(requestedMb, avail);
			steamMb = Math.max(0.0F, steamMb - taken);
			if(steamMb < 1.0F) steamMb = 0.0F;
			return taken;
		}
		String key = target.getName();
		Float curObj = otherGases.get(key);
		if(curObj != null && curObj.floatValue() >= 1.0F) {
			Float expObj = pumpExpandedOtherMb.get(key);
			int taken = extractPoolWithDualRatio(curObj.floatValue(),
					expObj != null ? expObj.floatValue() : 0.0F, requestedMb, maxPoolBudget, 1.0F, rem);
			if(rem[0] < 1.0F) {
				otherGases.remove(key);
				pumpExpandedOtherMb.remove(key);
			} else {
				otherGases.put(key, Float.valueOf(rem[0]));
				if(rem[1] < 1.0F) pumpExpandedOtherMb.remove(key);
				else pumpExpandedOtherMb.put(key, Float.valueOf(rem[1]));
			}
			return taken;
		}
		if(curObj != null) {
			otherGases.remove(key);
			pumpExpandedOtherMb.remove(key);
		}
		if(isBreathableAirMixFluid(target)) {
			String n2Key = PlanetAtmosphereProfile.resolveNitrogenKey();
			Float n2Obj = otherGases.get(n2Key);
			float n2Cur = (n2Obj != null) ? n2Obj.floatValue() : 0.0F;
			float o2Exp = Math.min(oxygenMb, Math.max(0.0F, pumpExpandedO2Mb));
			Float n2ExpObj = pumpExpandedOtherMb.get(n2Key);
			float n2Exp = Math.min(n2Cur, Math.max(0.0F, n2ExpObj != null ? n2ExpObj.floatValue() : 0.0F));
			float o2Direct = Math.max(0.0F, oxygenMb - o2Exp);
			float n2Direct = Math.max(0.0F, n2Cur - n2Exp);

			int directAvail = (int) Math.floor(Math.min(maxPoolBudget / 2.0F, Math.min(o2Direct / 1.25F, n2Direct / 0.75F)));
			int fromDirect = Math.min(requestedMb, Math.max(0, directAvail));
			float usedO2 = fromDirect * 1.25F;
			float usedN2 = fromDirect * 0.75F;
			int remReq = requestedMb - fromDirect;

			int fromExpanded = 0;
			if(remReq > 0) {
				float remBudget = Math.max(0.0F, maxPoolBudget - (usedO2 + usedN2));
				float availMixPool = Math.min(remBudget, Math.min((oxygenMb - usedO2) / 0.25F, (n2Cur - usedN2) / 0.75F));
				fromExpanded = Math.min(remReq, (int) Math.floor(availMixPool / AIR_PUMP_GAS_EXPANSION));
				float expMixPool = fromExpanded * AIR_PUMP_GAS_EXPANSION;
				usedO2 += expMixPool * 0.25F;
				usedN2 += expMixPool * 0.75F;
				pumpExpandedO2Mb = Math.max(0.0F, pumpExpandedO2Mb - expMixPool * 0.25F);
				n2Exp = Math.max(0.0F, n2Exp - expMixPool * 0.75F);
			}
			int taken = fromDirect + fromExpanded;
			if(taken <= 0) return 0;
			oxygenMb = Math.max(0.0F, oxygenMb - usedO2);
			if(oxygenMb < 1.0F) oxygenMb = 0.0F;
			pumpExpandedO2Mb = Math.min(oxygenMb, pumpExpandedO2Mb);
			float n2Rem = Math.max(0.0F, n2Cur - usedN2);
			if(n2Rem < 1.0F) {
				otherGases.remove(n2Key);
				pumpExpandedOtherMb.remove(n2Key);
			} else {
				otherGases.put(n2Key, Float.valueOf(n2Rem));
				float n2ExpClamped = Math.min(n2Rem, n2Exp);
				if(n2ExpClamped < 1.0F) pumpExpandedOtherMb.remove(n2Key);
				else pumpExpandedOtherMb.put(n2Key, Float.valueOf(n2ExpClamped));
			}
			return taken;
		}
		return 0;
	}

	/** 供航天版「二氧化碳洗涤器」守恒抽取二氧化碳（直排 CO2 1:1，通风口汽化氧呼出的 CO2 按 200:1 折算防刷），返回写入储罐的 mB。 */
	public synchronized int scrubCo2Exact(int requestedTankMb) {
		if(requestedTankMb <= 0 || !canYieldWithDualRatio(co2Mb, pumpExpandedCo2Mb, 1.0F)) return 0;
		float[] rem = new float[2];
		int yielded = extractPoolWithDualRatio(co2Mb, pumpExpandedCo2Mb, requestedTankMb, co2Mb, 1.0F, rem);
		co2Mb = rem[0];
		pumpExpandedCo2Mb = rem[1];
		return yielded;
	}

	/**
	 * 供航天版「通风口 ({@code TileEntityAirPump})」承接已建压舱室或火星救援开局基地的出厂气压：
	 * 立即清掉困在室内的不可呼吸室外大气并按航天版对应压力预充氧气（标记为汽化份额，不可被采集机套利刷氧）。
	 */
	public synchronized void prepressurizeFromExistingAirPump(PlanetAtmosphereProfile outdoor, FluidType ft, float targetO2Frac) {
		if(ft == null || ft == Fluids.NONE) return;
		float cap = Math.max(1000.0F, baseCapacity);
		flushAlienOutdoorAirForAirPump(outdoor, ft, cap * 10.0F);
		float frac = Math.max(0.05F, Math.min(0.22F, targetO2Frac));
		if(ft == Fluids.OXYGEN) {
			float targetMb = cap * frac;
			if(oxygenMb < targetMb) {
				float add = targetMb - oxygenMb;
				oxygenMb = targetMb;
				pumpExpandedO2Mb = Math.min(oxygenMb, pumpExpandedO2Mb + add);
			}
		} else if(isBreathableAirMixFluid(ft)) {
			float targetO2 = cap * frac;
			if(oxygenMb < targetO2) {
				float addO2 = targetO2 - oxygenMb;
				oxygenMb = targetO2;
				pumpExpandedO2Mb = Math.min(oxygenMb, pumpExpandedO2Mb + addO2);
				String n2Key = PlanetAtmosphereProfile.resolveNitrogenKey();
				float addN2 = addO2 * 3.0F;
				addOtherGasLocked(n2Key, addN2);
				addPumpExpandedOtherLocked(n2Key, addN2);
			}
		}
	}

	/**
	 * 供航天版「通风口 ({@code TileEntityAirPump})」建压时向外排净困在室内的不可呼吸室外异星空气
	 * （如 {@code Duna空气}/{@code Eve空气}/{@code Tekto空气}/{@code Eeloo大气}），绝不凭空产氧。
	 */
	public synchronized void flushAlienOutdoorAirForAirPump(PlanetAtmosphereProfile outdoor, FluidType pumpFluid, float maxFlushMb) {
		if(maxFlushMb <= 0.0F) return;
		if(rawEelooAirMb > 0.0F && !isRawEelooAirFluid(pumpFluid)) {
			rawEelooAirMb = Math.max(0.0F, rawEelooAirMb - maxFlushMb);
			if(rawEelooAirMb < 1.0F) rawEelooAirMb = 0.0F;
		}
		if(outdoor == null || outdoor.isVacuumWorld || outdoor.otherGasAtms.isEmpty()) return;
		String pumpKey = (pumpFluid != null && pumpFluid != Fluids.NONE) ? pumpFluid.getName() : "";
		String n2Key = PlanetAtmosphereProfile.resolveNitrogenKey();
		for(String key : outdoor.otherGasAtms.keySet()) {
			if(key == null || key.equals(pumpKey) || key.equals(n2Key)) continue;
			Float cur = otherGases.get(key);
			if(cur == null || cur.floatValue() <= 0.0F) continue;
			float rem = cur.floatValue() - maxFlushMb;
			if(rem < 1.0F) {
				otherGases.remove(key);
				pumpExpandedOtherMb.remove(key);
			} else {
				otherGases.put(key, Float.valueOf(rem));
				Float exp = pumpExpandedOtherMb.get(key);
				if(exp != null && exp.floatValue() > rem) {
					pumpExpandedOtherMb.put(key, Float.valueOf(rem));
				}
			}
		}
	}

	/**
	 * 供航天版「通风口 ({@code TileEntityAirPump})」按航天版汽化比（1 mB 储罐 = 200 mB 气池）稳态注气并钳位至安全目标分压
	 * （氧气目标 ~22 kPa，绝不诱发富氧中毒），所有注入气量均记入汽化份额防采集机套利；返回需从储罐扣减的 mB。
	 */
	public synchronized int injectAirPumpRegulated(FluidType ft, int availTankMb, int maxTankRateMb) {
		if(!isAtmosphericGasFluid(ft) || availTankMb <= 0 || maxTankRateMb <= 0) return 0;
		float cap = Math.max(1000.0F, baseCapacity);
		int tankBudget = Math.min(availTankMb, maxTankRateMb);

		if(ft == Fluids.OXYGEN) {
			float targetO2Mb = cap * (22.0F / STD_ATM_KPA);
			float deficit = targetO2Mb - oxygenMb;
			// 低于 1 mB 液氧等效气量（200 mB）时等待累计，避免玩家呼吸 80 mB 就白扣 1 mB 液氧
			if(deficit < AIR_PUMP_GAS_EXPANSION && oxygenMb >= cap * (18.0F / STD_ATM_KPA)) return 0;
			if(deficit < 1.0F) return 0;
			int tankUse = Math.min(tankBudget, Math.max(1, (int) Math.ceil(deficit / AIR_PUMP_GAS_EXPANSION)));
			float gasAdd = Math.min(deficit, tankUse * AIR_PUMP_GAS_EXPANSION);
			oxygenMb += gasAdd;
			pumpExpandedO2Mb = Math.min(oxygenMb, pumpExpandedO2Mb + gasAdd);
			return tankUse;
		}
		if(isBreathableAirMixFluid(ft)) {
			float targetO2Mb = cap * (22.0F / STD_ATM_KPA);
			float deficitO2 = targetO2Mb - oxygenMb;
			float roomTotalDeficit = Math.max(0.0F, cap * 1.04F - getRawTotalGasLocked());
			float neededMix = Math.min(deficitO2 / 0.25F, roomTotalDeficit);
			if(neededMix < AIR_PUMP_GAS_EXPANSION && oxygenMb >= cap * (18.0F / STD_ATM_KPA)) return 0;
			if(neededMix < 1.0F) return 0;
			int tankUse = Math.min(tankBudget, Math.max(1, (int) Math.ceil(neededMix / AIR_PUMP_GAS_EXPANSION)));
			float mixAdd = Math.min(neededMix, tankUse * AIR_PUMP_GAS_EXPANSION);
			float o2Add = mixAdd * 0.25F;
			float n2Add = mixAdd * 0.75F;
			oxygenMb += o2Add;
			pumpExpandedO2Mb = Math.min(oxygenMb, pumpExpandedO2Mb + o2Add);
			String n2Key = PlanetAtmosphereProfile.resolveNitrogenKey();
			addOtherGasLocked(n2Key, n2Add);
			addPumpExpandedOtherLocked(n2Key, n2Add);
			return tankUse;
		}
		if(ft == Fluids.CARBONDIOXIDE) {
			float targetMb = cap * 0.20F;
			float deficit = targetMb - co2Mb;
			if(deficit < AIR_PUMP_GAS_EXPANSION) return 0;
			int tankUse = Math.min(tankBudget, Math.max(1, (int) Math.ceil(deficit / AIR_PUMP_GAS_EXPANSION)));
			float gasAdd = Math.min(deficit, tankUse * AIR_PUMP_GAS_EXPANSION);
			co2Mb += gasAdd;
			pumpExpandedCo2Mb = Math.min(co2Mb, pumpExpandedCo2Mb + gasAdd);
			return tankUse;
		}
		if(isRawEelooAirFluid(ft)) {
			float targetMb = cap * 0.20F;
			float deficit = targetMb - rawEelooAirMb;
			if(deficit < AIR_PUMP_GAS_EXPANSION) return 0;
			int tankUse = Math.min(tankBudget, Math.max(1, (int) Math.ceil(deficit / AIR_PUMP_GAS_EXPANSION)));
			float gasAdd = Math.min(deficit, tankUse * AIR_PUMP_GAS_EXPANSION);
			rawEelooAirMb = Math.min(cap * 4.0F, rawEelooAirMb + gasAdd);
			return tankUse;
		}
		String key = ft.getName();
		if(key == null || key.isEmpty()) return 0;
		float cur = otherGases.containsKey(key) ? otherGases.get(key).floatValue() : 0.0F;
		float targetMb = cap * 0.20F;
		float deficit = targetMb - cur;
		if(deficit < AIR_PUMP_GAS_EXPANSION) return 0;
		int tankUse = Math.min(tankBudget, Math.max(1, (int) Math.ceil(deficit / AIR_PUMP_GAS_EXPANSION)));
		float gasAdd = Math.min(deficit, tankUse * AIR_PUMP_GAS_EXPANSION);
		addOtherGasLocked(key, gasAdd);
		addPumpExpandedOtherLocked(key, gasAdd);
		return tankUse;
	}

	/** 停电但仍密封时的每秒被动结算（仅自然衰减水蒸气，不转化氧气也不漏气）。 */
	public synchronized void tickPassiveSecond() {
		tickPassiveDecayLocked();
	}

	private void tickPassiveDecayLocked() {
		if(steamMb > 0.0F) {
			float decay = Math.max(250.0F, steamMb * 0.12F);
			steamMb = Math.max(0.0F, steamMb - decay);
		}
		// 室内普通烟灰/烟雾随时间缓慢自然沉降（避免洗涤机只洗 Eeloo大气 后室内烟雾永不消散）
		if(smokeMb > 0.0F) {
			float settle = Math.max(40.0F, smokeMb * 0.015F);
			smokeMb = Math.max(0.0F, smokeMb - settle);
		}
	}

	/** 气密破损后的真实压差换气（欧罗巴兼容重载）。 */
	public synchronized float[] tickDepressurizeSecond(int currentBreachCount) {
		return tickDepressurizeSecond(currentBreachCount, PlanetAtmosphereProfile.EUROPA);
	}

	/**
	 * 气密破损后的真实压差换气（全星球通用，每秒结算一次）：
	 * <ul>
	 *   <li><b>真空星球/轨道站</b>：高速向外喷射失压至 0 kPa，无室外倒灌；</li>
	 *   <li><b>负压舱（室内 &lt; 室外，如欧罗巴负压或 Eve 5 atm / Tekto 1.5 atm）</b>：压差驱动室外大气高速倒灌；</li>
	 *   <li><b>正压舱（室内 &gt; 室外，如 Duna 10 kPa 或加压地球室）</b>：超压优先向外排气，显著压制倒灌；</li>
	 *   <li><b>常压破口（如地球 101.3 kPa）</b>：双向扩散置换，最终恢复为室外正常大气并自动休眠。</li>
	 * </ul>
	 */
	public synchronized float[] tickDepressurizeSecond(int currentBreachCount, PlanetAtmosphereProfile outdoor) {
		tickPassiveDecayLocked();
		if(outdoor == null) outdoor = PlanetAtmosphereProfile.EUROPA;
		this.breachCount = Math.max(1, currentBreachCount);
		float preTotal = getRawTotalGasLocked();
		float targetTotalMb = outdoor.isVacuumWorld ? 0.0F : (baseCapacity * outdoor.getTotalAtm());
		boolean negativePressure = !outdoor.isVacuumWorld && preTotal < targetTotalMb * 0.98F;
		boolean positivePressure = outdoor.isVacuumWorld || preTotal > targetTotalMb * 1.02F;

		float ventFrac;
		if(outdoor.isVacuumWorld) {
			ventFrac = Math.min(0.35F, Math.max(0.12F, 0.08F + 0.05F * this.breachCount));
		} else if(negativePressure) {
			ventFrac = Math.min(0.15F, Math.max(0.06F, 0.03F + 0.02F * this.breachCount));
		} else if(positivePressure) {
			ventFrac = Math.min(0.24F, Math.max(0.06F, 0.03F + 0.03F * this.breachCount));
		} else {
			ventFrac = Math.min(0.20F, Math.max(0.08F, 0.04F * this.breachCount));
		}

		float[] ventedPollution = new float[3]; // [SOOT, HEAVYMETAL, POISON]

		oxygenMb *= (1.0F - ventFrac);
		if(oxygenMb < 1.0F) oxygenMb = 0.0F;
		pumpExpandedO2Mb = Math.min(oxygenMb, pumpExpandedO2Mb * (1.0F - ventFrac));

		co2Mb *= (1.0F - ventFrac);
		if(co2Mb < 1.0F) co2Mb = 0.0F;
		pumpExpandedCo2Mb = Math.min(co2Mb, pumpExpandedCo2Mb * (1.0F - ventFrac));

		if(!outdoor.isEuropa && rawEelooAirMb > 0.0F) {
			float ventedRaw = rawEelooAirMb * ventFrac;
			rawEelooAirMb -= ventedRaw;
			if(rawEelooAirMb < 1.0F) rawEelooAirMb = 0.0F;
			ventedPollution[2] += ventedRaw / 500.0F;
		}

		if(smokeMb > 0.0F) {
			float ventedSmoke = smokeMb * ventFrac;
			smokeMb -= ventedSmoke;
			if(smokeMb < 1.0F) {
				ventedSmoke += smokeMb;
				smokeMb = 0.0F;
			}
			ventedPollution[0] += ventedSmoke / 100.0F;
		}

		if(steamMb > 0.0F) {
			steamMb *= (1.0F - ventFrac);
			if(steamMb < 1.0F) steamMb = 0.0F;
		}

		if(!otherGases.isEmpty()) {
			Iterator<Map.Entry<String, Float>> it = otherGases.entrySet().iterator();
			while(it.hasNext()) {
				Map.Entry<String, Float> e = it.next();
				float cur = e.getValue().floatValue();
				float vented = cur * ventFrac;
				float rem = cur - vented;
				if(rem < 1.0F) {
					vented += rem;
					it.remove();
				} else {
					e.setValue(Float.valueOf(rem));
				}
				if(!outdoor.otherGasAtms.containsKey(e.getKey())) {
					accumulateVentedPollution(e.getKey(), vented, ventedPollution);
				}
			}
			scaleMapValuesLocked(pumpExpandedOtherMb, 1.0F - ventFrac);
			clampPumpExpandedLocked();
		}

		if(outdoor.isVacuumWorld) {
			return ventedPollution;
		}

		// 室外背景大气回补：按当前星球的真实压强与组分比例灌入
		float postTotal = getRawTotalGasLocked();
		float deficit = Math.max(0.0F, targetTotalMb - postTotal);
		float backfillMb;
		if(positivePressure) {
			backfillMb = targetTotalMb * ventFrac * 0.15F;
		} else if(negativePressure) {
			float inflowFrac = Math.min(0.45F, Math.max(0.18F, 0.12F + 0.06F * this.breachCount));
			backfillMb = Math.min(deficit, Math.max(targetTotalMb * 0.08F, deficit * inflowFrac));
		} else {
			backfillMb = deficit;
		}
		if(backfillMb > 0.0F && targetTotalMb > 0.001F) {
			float equivVolumeMb = backfillMb / outdoor.getTotalAtm();
			if(outdoor.isEuropa) {
				rawEelooAirMb = Math.min(baseCapacity, rawEelooAirMb + backfillMb);
			} else {
				addOutdoorAtmosphereScaledLocked(equivVolumeMb, outdoor);
			}
		}

		return ventedPollution;
	}

	private static void accumulateVentedPollution(String fluidName, float amountMb, float[] outSootHeavyPoison) {
		if(amountMb <= 0.0F || fluidName == null) return;
		FluidType type = Fluids.fromName(fluidName);
		if(type == null || type == Fluids.NONE) return;
		if(type == Fluids.SMOKE) {
			outSootHeavyPoison[0] += amountMb / 100.0F;
			return;
		}
		if(type == Fluids.SMOKE_LEADED) {
			outSootHeavyPoison[1] += amountMb / 100.0F;
			return;
		}
		if(type == Fluids.SMOKE_POISON) {
			outSootHeavyPoison[2] += amountMb / 100.0F;
			return;
		}
		FT_Polluting poll = type.getTrait(FT_Polluting.class);
		if(poll != null && poll.releaseMap != null && !poll.releaseMap.isEmpty()) {
			float mult = amountMb / 1000.0F;
			for(Map.Entry<PollutionType, Float> pe : poll.releaseMap.entrySet()) {
				if(pe.getKey() == null || pe.getValue() == null) continue;
				float val = pe.getValue().floatValue() * mult;
				if(pe.getKey() == PollutionType.SOOT) outSootHeavyPoison[0] += val;
				else if(pe.getKey() == PollutionType.HEAVYMETAL) outSootHeavyPoison[1] += val;
				else if(pe.getKey() == PollutionType.POISON) outSootHeavyPoison[2] += val;
			}
		} else if(type.hasTrait(FT_Poison.class)) {
			outSootHeavyPoison[2] += amountMb / 500.0F;
		}
	}

	/**
	 * 玩家呼吸或室内燃烧设备消耗氧气并产出等量二氧化碳。
	 * @param requestedO2Mb 请求消耗的氧气量（mB）
	 * @param requireFull 是否要求室内满足燃烧大气条件（O2 >= 15 kPa 且 CO2 < 10 kPa 且足量扣氧）
	 * @return 若满足消耗要求返回 true，否则不扣氧并返回 false
	 */
	public synchronized boolean consumeOxygenProduceCO2(float requestedO2Mb, boolean requireFull) {
		if(requestedO2Mb <= 0.0F) {
			return oxygenMb > 1.0F && getO2Kpa() >= O2_MILD_LOW_KPA && getCO2Kpa() < CO2_SEVERE_KPA;
		}
		if(requireFull && (oxygenMb < requestedO2Mb || getO2Kpa() < O2_MILD_LOW_KPA || getCO2Kpa() >= CO2_SEVERE_KPA)) {
			return false;
		}
		float actual = Math.min(oxygenMb, requestedO2Mb);
		float expFrac = (oxygenMb > 0.001F) ? Math.min(1.0F, pumpExpandedO2Mb / oxygenMb) : 0.0F;
		float expMoved = actual * expFrac;
		oxygenMb -= actual;
		co2Mb += actual;
		pumpExpandedO2Mb = Math.max(0.0F, Math.min(oxygenMb, pumpExpandedO2Mb - expMoved));
		pumpExpandedCo2Mb = Math.min(co2Mb, pumpExpandedCo2Mb + expMoved);
		return !requireFull || actual >= requestedO2Mb - 0.001F;
	}

	/** 判断给定流体是否为可呼吸压缩空气混合气（Fluids.AIR 或航天版 EARTHAIR，按 20% O2 + 80% 氮气拆分注入）。 */
	public static boolean isBreathableAirMixFluid(FluidType type) {
		if(type == null || type == Fluids.NONE) return false;
		if(type == Fluids.AIR) return true;
		FluidType earthAir = EuropaSpaceCompat.getSpaceEarthAirFluid();
		return earthAir != null && earthAir != Fluids.NONE && type == earthAir;
	}

	private static String resolveInertNitrogenKey() {
		if(com.makentmgreatagain.init.ModFluids.NITROGEN != null
				&& com.makentmgreatagain.init.ModFluids.NITROGEN.type != null
				&& com.makentmgreatagain.init.ModFluids.NITROGEN.type != Fluids.NONE) {
			return com.makentmgreatagain.init.ModFluids.NITROGEN.type.getName();
		}
		return Fluids.AIR != null ? Fluids.AIR.getName() : "AIR";
	}

	/**
	 * 向室内气池注入排放的流体：
	 * <ul>
	 *   <li>{@code OXYGEN} / {@code CARBONDIOXIDE}：并入对应主气池；</li>
	 *   <li>{@code AIR}（及航天版 {@code EARTHAIR}）：按 20% 氧气 + 80% 液氮拆分并入气池；</li>
	 *   <li>水蒸气类（{@code STEAM}/{@code HOTSTEAM}/{@code SUPERHOTSTEAM}/{@code ULTRAHOTSTEAM}）：写入 {@code steamMb}；</li>
	 *   <li>普通 {@code SMOKE}：写入 {@code smokeMb}（室内自然缓慢沉降）；</li>
	 *   <li>其余所有气态流体：写入 {@code otherGases}（顽固杂气，只能抽排或泄压）。</li>
	 * </ul>
	 */
	public synchronized boolean injectReleasedFluid(FluidType type, float amountMb, FluidReleaseType releaseType) {
		if(type == null || type == Fluids.NONE || amountMb <= 0.0F) return false;
		// 各种排液管排放液态流体（含液氧/液氢/水/酸/油等）一律不进入密闭室大气；仅纯气态流体或燃烧污染烟气进入大气
		boolean isStrictGas = isStrictGaseousFluid(type)
				|| (releaseType == FluidReleaseType.BURN && type.hasTrait(FT_Polluting.class));
		if(!isStrictGas) return false;

		if(isBreathableAirMixFluid(type)) {
			oxygenMb = Math.min(baseCapacity * 4.0F, oxygenMb + amountMb * 0.20F);
			addOtherGasLocked(resolveInertNitrogenKey(), amountMb * 0.80F);
			return true;
		}
		if(type == Fluids.CARBONDIOXIDE) {
			co2Mb = Math.min(baseCapacity * 4.0F, co2Mb + amountMb);
			return true;
		}
		if(isRawEelooAirFluid(type)) {
			rawEelooAirMb = Math.min(baseCapacity * 4.0F, rawEelooAirMb + amountMb);
			return true;
		}
		if(isSteamFluid(type)) {
			steamMb = Math.min(baseCapacity * 2.0F, steamMb + amountMb);
			return true;
		}
		if(type == Fluids.SMOKE) {
			smokeMb = Math.min(baseCapacity * 4.0F, smokeMb + amountMb);
			return true;
		}
		addOtherGasLocked(type.getName(), amountMb);
		return true;
	}

	/**
	 * 可调节通风口与排液管专用无限制气体注入：不设容积倍数上限，严格仅接收气态流体（液态直接返回 {@code false}），
	 * 只要有气态流体输入就会按 1:1 mB 增加对应室内气体数量（压缩空气自动按 20% O2 + 80% N2 拆分）。
	 */
	public synchronized boolean injectVentGasUnlimited(FluidType type, float amountMb) {
		if(!isAtmosphericGasFluid(type) || amountMb <= 0.0F) return false;

		if(type == Fluids.OXYGEN) {
			oxygenMb += amountMb;
			return true;
		}
		if(isBreathableAirMixFluid(type)) {
			oxygenMb += amountMb * 0.20F;
			String n2Key = resolveInertNitrogenKey();
			Float existingN2 = otherGases.get(n2Key);
			otherGases.put(n2Key, Float.valueOf((existingN2 != null ? existingN2.floatValue() : 0.0F) + amountMb * 0.80F));
			return true;
		}
		if(type == Fluids.CARBONDIOXIDE) {
			co2Mb += amountMb;
			return true;
		}
		if(isRawEelooAirFluid(type)) {
			rawEelooAirMb += amountMb;
			return true;
		}
		if(isSteamFluid(type)) {
			steamMb += amountMb;
			return true;
		}
		if(type == Fluids.SMOKE) {
			smokeMb += amountMb;
			return true;
		}

		String key = type.getName();
		if(key == null || key.isEmpty()) return false;
		Float existing = otherGases.get(key);
		otherGases.put(key, Float.valueOf((existing != null ? existing.floatValue() : 0.0F) + amountMb));
		return true;
	}

	/**
	 * 供全维度「可调节通风口」豁免排放液氧（{@code Fluids.OXYGEN}）：按 {@code 1:20} 汽化膨胀写入室内氧气池，
	 * 配合 {@link #extractFluidExact} 收集液氧时的 {@code 20:1} 压缩液化实现 100% 物理守恒。
	 */
	public synchronized boolean injectLiquidOxygenFromVent(float liquidO2Mb) {
		if(liquidO2Mb <= 0.0F) return false;
		oxygenMb += liquidO2Mb * LIQUID_OXYGEN_EXPANSION;
		return true;
	}

	/** 室内产生的原版污染（SOOT/HEAVYMETAL/POISON）分流进入气池。 */
	public synchronized void injectIndoorPollution(PollutionType type, float amount) {
		if(type == null || amount <= 0.0F) return;
		float mb = amount * 100.0F;
		if(type == PollutionType.SOOT) {
			smokeMb = Math.min(baseCapacity * 4.0F, smokeMb + mb);
		} else if(type == PollutionType.HEAVYMETAL) {
			addOtherGasLocked(Fluids.SMOKE_LEADED.getName(), mb);
		} else if(type == PollutionType.POISON) {
			addOtherGasLocked(Fluids.SMOKE_POISON.getName(), mb);
		}
	}

	private static boolean isOxygenFluidKey(String key) {
		if(key == null || key.isEmpty()) return false;
		if("OXYGEN".equalsIgnoreCase(key)) return true;
		return Fluids.OXYGEN != null && key.equalsIgnoreCase(Fluids.OXYGEN.getName());
	}

	private void addOtherGasLocked(String fluidName, float amountMb) {
		if(fluidName == null || fluidName.isEmpty() || amountMb <= 0.0F) return;
		if(isOxygenFluidKey(fluidName)) return;
		Float existing = otherGases.get(fluidName);
		if(existing == null && otherGases.size() >= MAX_OTHER_GAS_TYPES) {
			// 合并到数量最多的杂气槽避免 NBT 膨胀
			String largestKey = null;
			float largestVal = -1.0F;
			for(Map.Entry<String, Float> e : otherGases.entrySet()) {
				if(e.getValue().floatValue() > largestVal) {
					largestVal = e.getValue().floatValue();
					largestKey = e.getKey();
				}
			}
			if(largestKey != null) {
				otherGases.put(largestKey, Float.valueOf(Math.min(baseCapacity * 8.0F, largestVal + amountMb)));
			}
			return;
		}
		float next = (existing != null ? existing.floatValue() : 0.0F) + amountMb;
		otherGases.put(fluidName, Float.valueOf(Math.min(baseCapacity * 8.0F, next)));
	}

	/** 判定该房间是否已过可燃气闪燃冷却期（5 秒 = 100 ticks）。 */
	public synchronized boolean canTriggerFlashover(long worldTime) {
		return (worldTime - this.lastFlashoverTick) >= 100L;
	}

	/**
	 * 触发一次室内可燃气闪燃（不破坏方块/机器）：
	 * 消耗室内最多 85% 的可燃气体及匹配氧气，生成大量二氧化碳与浓烟；返回实际燃烧的可燃气分压（kPa）。
	 */
	public synchronized float triggerFlammableFlashover(long worldTime) {
		this.lastFlashoverTick = worldTime;
		if(otherGases.isEmpty() || oxygenMb <= 10.0F) return 0.0F;
		float totalFlammableMb = 0.0F;
		for(Map.Entry<String, Float> e : otherGases.entrySet()) {
			float amt = e.getValue() != null ? e.getValue().floatValue() : 0.0F;
			if(amt <= 0.0F) continue;
			FluidType ft = Fluids.fromName(e.getKey());
			if(ft != null && isFlammableGas(ft)) {
				totalFlammableMb += amt;
			}
		}
		if(totalFlammableMb < 10.0F) return 0.0F;

		float availO2 = Math.max(0.0F, oxygenMb - Math.max(1000.0F, baseCapacity) * 0.02F);
		float burnTotal = Math.min(totalFlammableMb * 0.85F, availO2);
		if(burnTotal < 10.0F) return 0.0F;

		float burnFrac = clamp01(burnTotal / totalFlammableMb);
		Iterator<Map.Entry<String, Float>> it = otherGases.entrySet().iterator();
		while(it.hasNext()) {
			Map.Entry<String, Float> e = it.next();
			float amt = e.getValue() != null ? e.getValue().floatValue() : 0.0F;
			FluidType ft = Fluids.fromName(e.getKey());
			if(ft != null && isFlammableGas(ft) && amt > 0.0F) {
				float rem = amt * (1.0F - burnFrac);
				if(rem < 1.0F) {
					it.remove();
				} else {
					e.setValue(Float.valueOf(rem));
				}
			}
		}

		oxygenMb = Math.max(0.0F, oxygenMb - burnTotal);
		co2Mb = Math.min(baseCapacity * 4.0F, co2Mb + burnTotal * 0.80F);
		smokeMb = Math.min(baseCapacity * 4.0F, smokeMb + burnTotal * 0.60F);
		return (burnTotal / Math.max(1000.0F, baseCapacity)) * STD_ATM_KPA;
	}

	/** 单次遍历计算房间内全部分级危险气体（剧毒/一般毒/腐蚀/放射/可燃）及室内可见毒雾颜色、强度与浮沉方向。 */
	public synchronized HazardSummary computeHazardSummary() {
		HazardSummary s = new HazardSummary();
		float denom = Math.max(1000.0F, baseCapacity);
		float sumR = 0.0F, sumG = 0.0F, sumB = 0.0F, sumW = 0.0F;
		float visualScore = 0.0F;
		float buoyAcc = 0.0F;

		if(!otherGases.isEmpty()) {
			for(Map.Entry<String, Float> e : otherGases.entrySet()) {
				float amt = e.getValue() != null ? e.getValue().floatValue() : 0.0F;
				if(amt < 0.5F) continue;
				FluidType type = Fluids.fromName(e.getKey());
				if(type == null || type == Fluids.NONE) continue;
				float gasKpa = (amt / denom) * STD_ATM_KPA;

				FT_Toxin toxin = type.getTrait(FT_Toxin.class);
				boolean hasToxin = (toxin != null && toxin.entries != null && !toxin.entries.isEmpty());
				boolean isGeneralToxic = !hasToxin && isToxicGas(type);
				FT_Corrosive corr = type.getTrait(FT_Corrosive.class);
				int corrRating = (corr != null) ? corr.getRating() : 0;
				FT_VentRadiation radTrait = type.getTrait(FT_VentRadiation.class);
				boolean hasRad = (radTrait != null && radTrait.getRadPerMB() > 0.0F);
				boolean isFlammable = isFlammableGas(type);

				if(hasToxin) {
					s.toxinKpa += gasKpa;
					if(s.toxinGases.isEmpty()) {
						s.toxinGases = new ArrayList<ToxinGasEntry>(4);
					}
					s.toxinGases.add(new ToxinGasEntry(type, gasKpa));
					for(int i = 0; i < toxin.entries.size(); i++) {
						FT_Toxin.ToxinEntry te = toxin.entries.get(i);
						if(te != null && te.clazz == HazardClass.GAS_BLISTERING) {
							s.hasBlisteringToxin = true;
							break;
						}
					}
				} else if(isGeneralToxic) {
					s.poisonKpa += gasKpa;
				}

				if(corrRating >= 50) {
					s.strongCorrosiveKpa += gasKpa;
				} else if(corrRating > 0) {
					s.weakCorrosiveKpa += gasKpa;
				}

				if(hasRad) {
					s.radGasKpa += gasKpa;
					float rate = gasKpa * Math.max(0.5F, radTrait.getRadPerMB() * 20.0F);
					s.radPerSec = Math.min(150.0F, s.radPerSec + rate);
				}

				if(isFlammable) {
					s.flammableKpa += gasKpa;
				}

				// 仅让有毒/腐蚀/放射/含烟尘排放的气体染色室内雾效；清洁可燃气（天然气/石油气/沼气等）与惰性气体保持无色无雾
				float visMult = 0.0F;
				if(hasToxin) {
					visMult = 10.0F;
				} else if(isGeneralToxic || corrRating >= 50) {
					visMult = 4.5F;
				} else if(corrRating > 0 || hasRad) {
					visMult = 2.5F;
				} else {
					FT_Polluting poll = type.getTrait(FT_Polluting.class);
					if(poll != null && poll.releaseMap != null) {
						Float sootRel = poll.releaseMap.get(PollutionType.SOOT);
						if(sootRel != null && sootRel.floatValue() > 0.0F) {
							visMult = 1.6F;
						}
					}
				}

				if(visMult > 0.0F && gasKpa >= 0.01F) {
					float w = gasKpa * visMult;
					visualScore += w;
					int rgb = type.getColor();
					sumR += ((rgb >> 16) & 0xFF) * w;
					sumG += ((rgb >> 8) & 0xFF) * w;
					sumB += (rgb & 0xFF) * w;
					sumW += w;
					buoyAcc += classifyGasBuoyancy(type) * w;
				}
			}
		}

		// 室内普通烟雾与水蒸气也贡献真实可见雾效（灰黑浓烟 / 乳白水汽），不含毒伤
		if(smokeMb > 10.0F) {
			float smokeKpa = (smokeMb / denom) * STD_ATM_KPA;
			if(smokeKpa >= 0.30F) {
				float w = smokeKpa * 0.55F;
				visualScore += w;
				sumR += 0x48 * w;
				sumG += 0x4A * w;
				sumB += 0x4E * w;
				sumW += w;
			}
		}
		if(steamMb > 10.0F) {
			float steamKpa = (steamMb / denom) * STD_ATM_KPA;
			if(steamKpa >= 0.80F) {
				float w = steamKpa * 0.35F;
				visualScore += w;
				sumR += 0xE2 * w;
				sumG += 0xEC * w;
				sumB += 0xF2 * w;
				sumW += w;
				buoyAcc += 1.0F * w;
			}
		}

		if(sumW > 0.001F && visualScore >= 0.15F) {
			int r = Math.max(0, Math.min(255, Math.round(sumR / sumW)));
			int g = Math.max(0, Math.min(255, Math.round(sumG / sumW)));
			int b = Math.max(0, Math.min(255, Math.round(sumB / sumW)));
			s.fogColorRgb = (r << 16) | (g << 8) | b;
			s.fogIntensity = clamp01(1.0F - (float) Math.exp(-visualScore * 0.42D));
			float normBuoy = buoyAcc / sumW;
			s.buoyancy = (normBuoy < -0.25F) ? (byte) -1 : (normBuoy > 0.25F ? (byte) 1 : (byte) 0);
		}
		return s;
	}

	/** 按气体相对空气密度返回视觉浮沉方向（-1 = 贴地沉降如氯气/光气/芥子气，+1 = 上浮如蒸汽/氨/氚，0 = 中性烟雾）。 */
	public static int classifyGasBuoyancy(FluidType type) {
		if(type == null || type == Fluids.NONE) return 0;
		if(isSteamFluid(type) || type == Fluids.TRITIUM || type == Fluids.DEUTERIUM || type == Fluids.BIOGAS) {
			return 1;
		}
		String name = type.getName();
		if(name != null) {
			String up = name.toUpperCase(java.util.Locale.US);
			if("AMMONIA".equals(up) || "HYDROGEN".equals(up) || "METHANE".equals(up)) {
				return 1;
			}
		}
		if(type == Fluids.CHLORINE || type == Fluids.PHOSGENE || type == Fluids.MUSTARDGAS
				|| type == Fluids.SOURGAS || type == Fluids.UF6 || type == Fluids.PUF6
				|| type == Fluids.WASTEGAS || type == Fluids.SMOKE_LEADED || type == Fluids.SMOKE_POISON
				|| type.hasTrait(FT_Toxin.class) || type.hasTrait(FT_Corrosive.class)
				|| type.hasTrait(FT_VentRadiation.class)) {
			return -1;
		}
		return 0;
	}

	/** 计算当前室内带毒与带腐蚀属性的顽固杂气分压（kPa）[toxicKpa, corrosiveKpa]。 */
	public synchronized float[] computeHazardGasKpa() {
		HazardSummary s = computeHazardSummary();
		return new float[] { s.toxinKpa + s.poisonKpa, s.strongCorrosiveKpa + s.weakCorrosiveKpa };
	}

	/** 计算当前室内带毒与带腐蚀属性的顽固杂气占标准压比例 [toxicFrac, corrosiveFrac]。 */
	public synchronized float[] computeHazardGasRatios() {
		float[] kpa = computeHazardGasKpa();
		return new float[] { kpa[0] / STD_ATM_KPA, kpa[1] / STD_ATM_KPA };
	}

	/** 返回占比最高的前 N 种顽固杂气快照（流体名 + 百分比），用于客户端同步与 HUD 展示。 */
	public synchronized List<Map.Entry<String, Float>> getTopOtherGases(int limit) {
		if(otherGases.isEmpty() || limit <= 0) return Collections.emptyList();
		List<Map.Entry<String, Float>> list = new ArrayList<Map.Entry<String, Float>>(otherGases.entrySet());
		Collections.sort(list, new Comparator<Map.Entry<String, Float>>() {
			@Override
			public int compare(Map.Entry<String, Float> a, Map.Entry<String, Float> b) {
				return Float.compare(b.getValue().floatValue(), a.getValue().floatValue());
			}
		});
		if(list.size() > limit) {
			return list.subList(0, limit);
		}
		return list;
	}

	// ---- 跨版本安全 FluidTrait 分类工具（兼容原版 FluidTraitSimple$FT_Gaseous 与航天版独立 FT_Gaseous） ----

	public static boolean isSteamFluid(FluidType type) {
		return type == Fluids.STEAM || type == Fluids.HOTSTEAM
				|| type == Fluids.SUPERHOTSTEAM || type == Fluids.ULTRAHOTSTEAM
				|| type == Fluids.SPENTSTEAM;
	}

	public static boolean isGaseousFluid(FluidType type) {
		if(type == null || type == Fluids.NONE) return false;
		return hasTraitNamed(type, "gaseous") || hasTraitNamed(type, "gaseous_art");
	}

	/** 严格判定纯气态大气流体（显式排除液氧 {@code Fluids.OXYGEN} 及任何带 {@code LIQUID} 液态标签的流体，兼容航天版给液氧/液氢/液氮额外挂 {@code FT_Gaseous} 的情况）。 */
	public static boolean isStrictGaseousFluid(FluidType type) {
		if(type == null || type == Fluids.NONE || type == Fluids.OXYGEN) return false;
		if((Fluids.LIQUID != null && type.hasTrait(Fluids.LIQUID.getClass())) || hasTraitNamed(type, "liquid")) {
			return false;
		}
		return isGaseousFluid(type)
				|| isSteamFluid(type)
				|| type == Fluids.CARBONDIOXIDE
				|| isRawEelooAirFluid(type)
				|| isBreathableAirMixFluid(type)
				|| type == Fluids.SMOKE
				|| type == Fluids.SMOKE_LEADED
				|| type == Fluids.SMOKE_POISON;
	}

	/** 判定「可调节通风口 / 航天通风口」允许排入大气的流体：各种气态流体 + 豁免液氧（绝对排除水、硫酸、水银、原油、液氢等其他液态）。 */
	public static boolean isAtmosphericGasFluid(FluidType type) {
		if(type == null || type == Fluids.NONE) return false;
		return type == Fluids.OXYGEN || isStrictGaseousFluid(type);
	}

	public static boolean isToxicGas(FluidType type) {
		if(type == null || type == Fluids.NONE) return false;
		if(type == Fluids.SMOKE_POISON || type == Fluids.SMOKE_LEADED || type == Fluids.CHLORINE
				|| type == Fluids.PHOSGENE || type == Fluids.MUSTARDGAS
				|| "CARBONMONOXIDE".equals(type.getName())) {
			return true;
		}
		if(type.hasTrait(FT_Toxin.class)) return true;
		if(type.hasTrait(FT_Poison.class)) return true;
		FT_Polluting poll = type.getTrait(FT_Polluting.class);
		if(poll != null && poll.releaseMap != null) {
			// 仅将强毒性排放（>= POISON_EXTREME * 0.5）或重金属排放视为有毒气体；
			// 排除常规燃料气（天然气/石油气/沼气/不饱和烃/重整气/焦化气等）挂靠 P_GAS 的微量石化环保值 POISON_OIL
			Float p = poll.releaseMap.get(PollutionType.POISON);
			Float hm = poll.releaseMap.get(PollutionType.HEAVYMETAL);
			if((p != null && p.floatValue() >= Fluids.POISON_EXTREME * 0.5F)
					|| (hm != null && hm.floatValue() > 0.0F)) return true;
		}
		return false;
	}

	public static boolean isRadioactiveGas(FluidType type) {
		if(type == null || type == Fluids.NONE) return false;
		FT_VentRadiation rad = type.getTrait(FT_VentRadiation.class);
		return rad != null && rad.getRadPerMB() > 0.0F;
	}

	public static boolean isCorrosiveGas(FluidType type) {
		if(type == null || type == Fluids.NONE) return false;
		return type.hasTrait(FT_Corrosive.class);
	}

	public static boolean isFlammableGas(FluidType type) {
		if(type == null || type == Fluids.NONE || type == Fluids.OXYGEN) return false;
		if(type.hasTrait(FT_Flammable.class)) return true;
		return type == Fluids.SYNGAS || type == Fluids.OXYHYDROGEN
				|| type == Fluids.SOURGAS || type == Fluids.REFORMGAS || type == Fluids.GAS_COKER;
	}

	public static boolean hasTraitNamed(FluidType type, String traitName) {
		if(type == null || traitName == null) return false;
		try {
			Class<? extends FluidTrait> cls = FluidTrait.traitNameMap.get(traitName);
			if(cls != null && type.hasTrait(cls)) return true;
		} catch(Throwable ignored) {}
		return false;
	}

	// ---- NBT 序列化（100% 兼容旧存档） ----

	public synchronized NBTTagCompound writeToNBT() {
		NBTTagCompound tag = new NBTTagCompound();
		tag.setInteger("ver", NBT_SCHEMA_VERSION);
		tag.setInteger("vol", volume);
		tag.setFloat("o2", oxygenMb);
		tag.setFloat("co2", co2Mb);
		tag.setFloat("raw", rawEelooAirMb);
		tag.setFloat("steam", steamMb);
		tag.setFloat("smoke", smokeMb);
		tag.setInteger("st", status);
		tag.setInteger("bc", breachCount);
		if(!otherGases.isEmpty()) {
			NBTTagList list = new NBTTagList();
			for(Map.Entry<String, Float> e : otherGases.entrySet()) {
				if(e.getValue() == null || e.getValue().floatValue() < 1.0F) continue;
				NBTTagCompound g = new NBTTagCompound();
				g.setString("k", e.getKey());
				g.setFloat("v", e.getValue().floatValue());
				list.appendTag(g);
			}
			tag.setTag("other", list);
		}
		if(pumpExpandedO2Mb >= 1.0F) tag.setFloat("peO2", pumpExpandedO2Mb);
		if(pumpExpandedCo2Mb >= 1.0F) tag.setFloat("peCo2", pumpExpandedCo2Mb);
		if(!Float.isNaN(dynamicTempC)) tag.setFloat("cbTemp", dynamicTempC);
		if(!pumpExpandedOtherMb.isEmpty()) {
			NBTTagList peList = new NBTTagList();
			for(Map.Entry<String, Float> e : pumpExpandedOtherMb.entrySet()) {
				if(e.getValue() == null || e.getValue().floatValue() < 1.0F) continue;
				NBTTagCompound g = new NBTTagCompound();
				g.setString("k", e.getKey());
				g.setFloat("v", e.getValue().floatValue());
				peList.appendTag(g);
			}
			tag.setTag("peOther", peList);
		}
		return tag;
	}

	public synchronized void readFromNBT(NBTTagCompound tag) {
		if(tag == null) return;
		int ver = tag.hasKey("ver") ? tag.getInteger("ver") : 1;
		this.volume = Math.max(1, tag.getInteger("vol"));
		this.baseCapacity = this.volume * 1000.0F;
		this.oxygenMb = Math.max(0.0F, tag.getFloat("o2"));
		this.co2Mb = Math.max(0.0F, tag.getFloat("co2"));
		this.rawEelooAirMb = Math.max(0.0F, tag.getFloat("raw"));
		this.steamMb = Math.max(0.0F, tag.getFloat("steam"));
		this.smokeMb = Math.max(0.0F, tag.getFloat("smoke"));
		this.status = tag.getInteger("st");
		this.breachCount = Math.max(0, tag.getInteger("bc"));
		this.otherGases.clear();
		if(tag.hasKey("other", Constants.NBT.TAG_LIST)) {
			NBTTagList list = tag.getTagList("other", Constants.NBT.TAG_COMPOUND);
			for(int i = 0; i < list.tagCount(); i++) {
				NBTTagCompound g = list.getCompoundTagAt(i);
				String k = g.getString("k");
				float v = g.getFloat("v");
				if(k != null && !k.isEmpty() && v >= 1.0F) {
					if(isRawEelooAirKey(k)) {
						this.rawEelooAirMb = Math.min(this.baseCapacity * 4.0F, this.rawEelooAirMb + v);
					} else if(!isOxygenFluidKey(k)) {
						this.otherGases.put(k, Float.valueOf(v));
					}
				}
			}
		}
		this.pumpExpandedO2Mb = tag.hasKey("peO2") ? Math.max(0.0F, tag.getFloat("peO2")) : 0.0F;
		this.pumpExpandedCo2Mb = tag.hasKey("peCo2") ? Math.max(0.0F, tag.getFloat("peCo2")) : 0.0F;
		this.dynamicTempC = tag.hasKey("cbTemp") ? tag.getFloat("cbTemp") : Float.NaN;
		this.pumpExpandedOtherMb.clear();
		if(tag.hasKey("peOther", Constants.NBT.TAG_LIST)) {
			NBTTagList peList = tag.getTagList("peOther", Constants.NBT.TAG_COMPOUND);
			for(int i = 0; i < peList.tagCount(); i++) {
				NBTTagCompound g = peList.getCompoundTagAt(i);
				String k = g.getString("k");
				float v = g.getFloat("v");
				if(k != null && !k.isEmpty() && v >= 1.0F) {
					this.pumpExpandedOtherMb.put(k, Float.valueOf(v));
				}
			}
		}
		if(ver < NBT_SCHEMA_VERSION) {
			// v1 旧存档平滑迁移：保留旧档氧气（通常 ~25 kPa），清零旧版硬编码刷出的 75% 假二氧化碳，避免旧档更新后全体停机/窒息
			this.co2Mb = 0.0F;
			this.pumpExpandedCo2Mb = 0.0F;
		}
		clampPumpExpandedLocked();
	}

	private static float clamp01(float v) {
		if(Float.isNaN(v) || v < 0.0F) return 0.0F;
		return v > 1.0F ? 1.0F : v;
	}
}
