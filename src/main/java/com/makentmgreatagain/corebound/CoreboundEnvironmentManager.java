package com.makentmgreatagain.corebound;

import java.util.HashMap;
import java.util.Map;
import java.util.Random;
import java.util.UUID;

import com.hbm.items.armor.ArmorFSBPowered;
import com.hbm.util.ArmorUtil;
import com.hbm.util.ContaminationUtil;
import com.hbm.util.ContaminationUtil.ContaminationType;
import com.hbm.util.ContaminationUtil.HazardType;
import com.makentmgreatagain.europa.EuropaCleanRoomManager;
import com.makentmgreatagain.europa.EuropaRoomAtmosphere;
import com.makentmgreatagain.europa.ItemEuropaPLSS;
import com.makentmgreatagain.init.ModNetwork;
import com.makentmgreatagain.packet.CoreboundStateSyncPacket;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.item.ItemStack;
import net.minecraft.potion.Potion;
import net.minecraft.potion.PotionEffect;
import net.minecraft.util.DamageSource;
import net.minecraft.util.MathHelper;
import net.minecraft.world.World;

/**
 * 「地心失联：落日七号（Corebound）」服务端权威环境物理与外核地磁暴引擎：
 * <ul>
 *   <li>四层纵深温度（38°C → 520°C）与静压（1.4 bar → 180 bar）连续梯度；</li>
 *   <li>室外无氧高压岩气呼吸约束（兼容 PLSS 供氧、防化服/石棉隔热服/法拉第防电磁服）；</li>
 *   <li>封闭室内复用 {@link EuropaRoomAtmosphere} 气密判定，叠加绝热耐火砖温控与三档气体分层预警；</li>
 *   <li>L3–L4 周期性「外核地磁暴」全局时钟（零实体开销，全服同步）。</li>
 * </ul>
 */
public final class CoreboundEnvironmentManager {

	public static final byte STORM_CALM   = 0;
	public static final byte STORM_WARN   = 1;
	public static final byte STORM_ACTIVE = 2;

	public static final byte SHELTER_OUTDOOR        = 0;
	public static final byte SHELTER_ROOM           = 1;
	public static final byte SHELTER_DEPRESSURIZING = 2;
	public static final byte SHELTER_VACUUM         = 3;

	// 告警位掩码（与客户端 HUD 对齐）
	public static final int ALERT_ANOXIC       = 1 << 0;
	public static final int ALERT_HEAT_WARN    = 1 << 1;
	public static final int ALERT_HEAT_EXTREME = 1 << 2;
	public static final int ALERT_LIGHT_GAS    = 1 << 3;
	public static final int ALERT_HEAVY_GAS    = 1 << 4;
	public static final int ALERT_OVERPRESSURE = 1 << 5;
	public static final int ALERT_VACUUM       = 1 << 6;

	private static final int STORM_WARN_TICKS   = 20 * 60;  // 60 秒预警
	private static final int STORM_ACTIVE_TICKS = 20 * 150; // 150 秒活跃期
	private static final int STORM_COOLDOWN_MIN = 20 * 60 * 20; // 20 分钟
	private static final int STORM_COOLDOWN_MAX = 20 * 60 * 32; // 32 分钟

	private static final class DimStormState {
		byte phase = STORM_CALM;
		int ticksLeft = 20 * 60 * 18; // 新存档首轮 18 分钟后触发
	}

	private static final class TelemetrySnapshot {
		final int dimId;
		final byte stormPhase;
		final short stormSec;
		final short tempC;
		final int pressureCentiBar;
		final byte shelterMode;
		final byte alertFlags;
		final byte quakePhase;
		final short quakeSec;
		final byte quakeIntByte;
		final short fissureSec;
		final byte upwellPhase;
		final short upwellSec;

		TelemetrySnapshot(int dimId, byte stormPhase, short stormSec, short tempC,
				int pressureCentiBar, byte shelterMode, byte alertFlags,
				byte quakePhase, short quakeSec, byte quakeIntByte, short fissureSec, byte upwellPhase, short upwellSec) {
			this.dimId = dimId;
			this.stormPhase = stormPhase;
			this.stormSec = stormSec;
			this.tempC = tempC;
			this.pressureCentiBar = pressureCentiBar;
			this.shelterMode = shelterMode;
			this.alertFlags = alertFlags;
			this.quakePhase = quakePhase;
			this.quakeSec = quakeSec;
			this.quakeIntByte = quakeIntByte;
			this.fissureSec = fissureSec;
			this.upwellPhase = upwellPhase;
			this.upwellSec = upwellSec;
		}

		boolean matches(TelemetrySnapshot o) {
			return o != null && dimId == o.dimId && stormPhase == o.stormPhase && stormSec == o.stormSec
					&& tempC == o.tempC && pressureCentiBar == o.pressureCentiBar
					&& shelterMode == o.shelterMode && alertFlags == o.alertFlags
					&& quakePhase == o.quakePhase && quakeSec == o.quakeSec && quakeIntByte == o.quakeIntByte
					&& fissureSec == o.fissureSec
					&& upwellPhase == o.upwellPhase && upwellSec == o.upwellSec;
		}
	}

	private static final Map<Integer, DimStormState> STORM_BY_DIM = new HashMap<Integer, DimStormState>();
	private static final Map<UUID, Integer> ANOXIC_EXPOSURE = new HashMap<UUID, Integer>();
	private static final Map<UUID, TelemetrySnapshot> LAST_TELEMETRY = new HashMap<UUID, TelemetrySnapshot>();
	private static final Random RAND = new Random();

	private CoreboundEnvironmentManager() {}

	public static void clearAll() {
		STORM_BY_DIM.clear();
		ANOXIC_EXPOSURE.clear();
		LAST_TELEMETRY.clear();
	}

	/** 维度卸载时清理该维度的地磁暴状态，避免专用服长期运行累积残留。 */
	public static void clearDimension(int dimId) {
		STORM_BY_DIM.remove(Integer.valueOf(dimId));
	}

	public static void onPlayerRemoved(UUID uid) {
		if(uid == null) return;
		ANOXIC_EXPOSURE.remove(uid);
		LAST_TELEMETRY.remove(uid);
	}

	// =========================================================================
	// 纵深深度、温度与静压确定性物理公式（双端一致）
	// =========================================================================

	/** 将世界高度 Y=250..5 换算为《带上她的眼镜》深地模拟深度（km，-2,850 km 至 -6,370 km）。 */
	public static int computeSimulatedDepthKm(double y) {
		double clamped = Math.max(5.0D, Math.min(250.0D, y));
		double frac = (250.0D - clamped) / 245.0D; // 0.0 at L1 top -> 1.0 at L4 core
		return (int) Math.round(2850.0D + frac * 3520.0D);
	}

	/** 计算野外环境温度（°C）：L1 38~62°C / L2 62~125°C / L3 125~245°C / L4 245~520°C。 */
	public static float computeOutdoorTempC(double y) {
		if(y >= 175.0D) {
			float t = (float) MathHelper.clamp_double((250.0D - y) / 75.0D, 0.0D, 1.0D);
			return 38.0F + t * 24.0F;
		} else if(y >= 110.0D) {
			float t = (float) MathHelper.clamp_double((175.0D - y) / 65.0D, 0.0D, 1.0D);
			return 62.0F + t * 63.0F;
		} else if(y >= 48.0D) {
			float t = (float) MathHelper.clamp_double((110.0D - y) / 62.0D, 0.0D, 1.0D);
			return 125.0F + t * 120.0F;
		} else {
			float t = (float) MathHelper.clamp_double((48.0D - y) / 43.0D, 0.0D, 1.0D);
			return 245.0F + t * 275.0F;
		}
	}

	/**
	 * 同高度水平地热异常区（确定性 2D 双八度平滑值噪声，固定空间盐值，双端零发包严格一致）：
	 * <ul>
	 *   <li>落日七号起始区（距 (0,0) 48 格内）自动平滑归零，保证开局室温公平稳定；</li>
	 *   <li>L1: -8 ~ +12°C；L2: -15 ~ +32°C；L3: -20 ~ +40°C；L4: -25 ~ +50°C；</li>
	 *   <li>同高度下形成「地热热脉」（吃 ≥100°C 炉窑红利）与「冷岩静区」（省精密机房冷量）。</li>
	 * </ul>
	 */
	public static float computeHorizontalThermalAnomalyC(double x, double y, double z) {
		double distSq = x * x + z * z;
		if(distSq <= 48.0D * 48.0D) return 0.0F;
		float originFade = 1.0F;
		if(distSq < 96.0D * 96.0D) {
			float t = (float) ((Math.sqrt(distSq) - 48.0D) / 48.0D);
			originFade = t * t * (3.0F - 2.0F * t);
		}
		float nPrimary = sampleSmoothNoise2D(x / 96.0D, z / 96.0D, 0x51A7F3C9L);
		float nDetail  = sampleSmoothNoise2D(x / 40.0D, z / 40.0D, 0x2B9E44D1L);
		// 归一化到 [-1, +1]
		float field = (nPrimary * 0.72F + nDetail * 0.28F) * 2.0F - 1.0F;
		float posMax, negMax;
		if(y >= 175.0D) {
			posMax = 12.0F; negMax = 8.0F;
		} else if(y >= 110.0D) {
			posMax = 32.0F; negMax = 15.0F;
		} else if(y >= 48.0D) {
			posMax = 40.0F; negMax = 20.0F;
		} else {
			posMax = 50.0F; negMax = 25.0F;
		}
		float raw = field >= 0.0F ? (field * posMax) : (field * negMax);
		return raw * originFade;
	}

	private static float sampleSmoothNoise2D(double gx, double gz, long salt) {
		int x0 = MathHelper.floor_double(gx);
		int z0 = MathHelper.floor_double(gz);
		float fx = (float) (gx - x0);
		float fz = (float) (gz - z0);
		float ux = fx * fx * (3.0F - 2.0F * fx);
		float uz = fz * fz * (3.0F - 2.0F * fz);
		float v00 = hash2Unit(x0,     z0,     salt);
		float v10 = hash2Unit(x0 + 1, z0,     salt);
		float v01 = hash2Unit(x0,     z0 + 1, salt);
		float v11 = hash2Unit(x0 + 1, z0 + 1, salt);
		float a = v00 + (v10 - v00) * ux;
		float b = v01 + (v11 - v01) * ux;
		return a + (b - a) * uz;
	}

	private static float hash2Unit(int x, int z, long salt) {
		long h = (x * 374761393L) ^ (z * 668265263L) ^ salt;
		h = (h ^ (h >>> 13)) * 1274126177L;
		h ^= (h >>> 16);
		return ((int) (h & 0xFFFFL)) / 65535.0F;
	}

	/** 计算野外腔室静压（bar）：L1 1.4~3.5 / L2 3.5~12 / L3 12~45 / L4 45~180 bar。 */
	public static float computeOutdoorPressureBar(double y) {
		if(y >= 175.0D) {
			float t = (float) MathHelper.clamp_double((250.0D - y) / 75.0D, 0.0D, 1.0D);
			return 1.4F + t * 2.1F;
		} else if(y >= 110.0D) {
			float t = (float) MathHelper.clamp_double((175.0D - y) / 65.0D, 0.0D, 1.0D);
			return 3.5F + t * 8.5F;
		} else if(y >= 48.0D) {
			float t = (float) MathHelper.clamp_double((110.0D - y) / 62.0D, 0.0D, 1.0D);
			return 12.0F + t * 33.0F;
		} else {
			float t = (float) MathHelper.clamp_double((48.0D - y) / 43.0D, 0.0D, 1.0D);
			return 45.0F + t * 135.0F;
		}
	}

	// =========================================================================
	// 外核地磁暴全局状态机（纯服务端，零实体）
	// =========================================================================

	private static DimStormState getOrCreateStorm(World world) {
		int dim = world.provider.dimensionId;
		DimStormState st = STORM_BY_DIM.get(Integer.valueOf(dim));
		if(st == null) {
			st = new DimStormState();
			STORM_BY_DIM.put(Integer.valueOf(dim), st);
		}
		return st;
	}

	public static byte getStormPhase(World world) {
		if(world == null || world.provider == null) return STORM_CALM;
		DimStormState st = STORM_BY_DIM.get(Integer.valueOf(world.provider.dimensionId));
		return st == null ? STORM_CALM : st.phase;
	}

	public static int getStormSecondsLeft(World world) {
		if(world == null || world.provider == null) return 0;
		DimStormState st = STORM_BY_DIM.get(Integer.valueOf(world.provider.dimensionId));
		return st == null ? 0 : Math.max(0, st.ticksLeft / 20);
	}

	public static void forceStormState(World world, byte phase, int durationSeconds) {
		if(world == null || world.isRemote || world.provider == null) return;
		DimStormState st = getOrCreateStorm(world);
		st.phase = phase;
		if(phase == STORM_ACTIVE) {
			st.ticksLeft = Math.max(20, durationSeconds * 20);
		} else if(phase == STORM_WARN) {
			st.ticksLeft = Math.max(20, durationSeconds * 20);
		} else {
			st.ticksLeft = STORM_COOLDOWN_MIN + RAND.nextInt(STORM_COOLDOWN_MAX - STORM_COOLDOWN_MIN + 1);
		}
	}

	public static void tickWorldStorm(World world) {
		if(world == null || world.isRemote || !CoreboundMode.isCoreboundWorld(world)) return;
		DimStormState st = getOrCreateStorm(world);
		st.ticksLeft--;
		if(st.ticksLeft > 0) return;

		if(st.phase == STORM_CALM) {
			// 与深地构造地震强制错峰：地震前兆/主震期顺延地磁暴 60 秒
			if(CoreboundPhenomenaManager.isQuakeActiveOrWarning(world)) {
				st.ticksLeft = 20 * 60;
				return;
			}
			st.phase = STORM_WARN;
			st.ticksLeft = STORM_WARN_TICKS;
		} else if(st.phase == STORM_WARN) {
			st.phase = STORM_ACTIVE;
			st.ticksLeft = STORM_ACTIVE_TICKS;
		} else {
			st.phase = STORM_CALM;
			st.ticksLeft = STORM_COOLDOWN_MIN + RAND.nextInt(STORM_COOLDOWN_MAX - STORM_COOLDOWN_MIN + 1);
		}
	}

	// =========================================================================
	// 玩家每 10 tick 环境物理评估与同步
	// =========================================================================

	public static void tickPlayerEnvironment(EntityPlayerMP player) {
		if(player == null || player.worldObj == null || player.worldObj.isRemote) return;
		World world = player.worldObj;
		if(!CoreboundMode.isCoreboundWorld(world)) return;
		if((player.ticksExisted % 10) != 0) return; // 2 Hz 轻量评估，零服端卡顿

		boolean secondTick = (player.ticksExisted % 20) == 0;
		int px = MathHelper.floor_double(player.posX);
		int pyEye = MathHelper.floor_double(player.posY + player.getEyeHeight());
		int pz = MathHelper.floor_double(player.posZ);

		float outdoorTemp = CoreboundThermalEngine.computeLocalOutdoorTempC(world, px, pyEye, pz);
		float outdoorBar  = computeOutdoorPressureBar(player.posY);

		byte shelterMode = SHELTER_OUTDOOR;
		float effTemp = outdoorTemp;
		float effBar  = outdoorBar;
		boolean breathableByRoom = false;
		int alertFlags = 0;

		// 1) 真实气密舱 / 泄压舱 / 人工真空室检测（移除假庇护：落日七号破损顶洞须修补后才真正建压）
		EuropaCleanRoomManager.RoomBoundsView view = EuropaCleanRoomManager.getRoomAndBoundsAt(world, px, pyEye, pz);
		EuropaRoomAtmosphere roomAtm = (view != null) ? view.atmosphere : null;
		CoreboundRoomPhysics.StratifiedGasSample strat = null;
		if(roomAtm != null) {
			strat = CoreboundRoomPhysics.sampleAtHeight(roomAtm, pyEye, view.minY, view.maxY);
			effTemp = CoreboundThermalEngine.queryRoomTempAt(world, px, pyEye, pz, view, outdoorTemp);
			effBar  = strat.totalKpa / 100.0F;

			if(roomAtm.getStatus() == EuropaRoomAtmosphere.STATUS_DEPRESSURIZING) {
				shelterMode = SHELTER_DEPRESSURIZING;
			} else if(strat.totalKpa < CoreboundRoomPhysics.ARTIFICIAL_VACUUM_MAX_KPA) {
				shelterMode = SHELTER_VACUUM;
				alertFlags |= ALERT_VACUUM;
			} else {
				shelterMode = SHELTER_ROOM;
			}

			if(strat.totalKpa > CoreboundRoomPhysics.OVERPRESSURE_HAZARD_KPA) {
				alertFlags |= ALERT_OVERPRESSURE;
			}

			boolean safeO2  = strat.o2Kpa >= EuropaRoomAtmosphere.O2_SEVERE_LOW_KPA;
			boolean safeCo2 = strat.co2Kpa < EuropaRoomAtmosphere.CO2_SEVERE_KPA;
			boolean safeTox = strat.toxicKpa < EuropaRoomAtmosphere.TOXIN_DANGER_KPA;
			if(shelterMode != SHELTER_VACUUM && safeO2 && safeCo2 && safeTox) {
				breathableByRoom = true;
			} else {
				alertFlags |= ALERT_ANOXIC;
			}

			if(strat.ceilingLightAlert) {
				alertFlags |= ALERT_LIGHT_GAS;
			}
			if(strat.floorHeavyAlert) {
				alertFlags |= ALERT_HEAVY_GAS;
			}
		} else {
			alertFlags |= ALERT_ANOXIC;
		}

		// 地磁暴、构造地震、震后裂隙红利与 L4 外核对流热涌状态（平静期倒计时置 0，便于包去重）
		byte stormPhase = getStormPhase(world);
		short stormSec  = (stormPhase == STORM_CALM) ? (short) 0 : (short) Math.min(Short.MAX_VALUE, getStormSecondsLeft(world));
		byte quakePhase = CoreboundPhenomenaManager.getQuakePhase(world);
		short quakeSec  = (quakePhase == CoreboundPhenomenaManager.QUAKE_CALM) ? (short) 0
				: (short) Math.min(Short.MAX_VALUE, CoreboundPhenomenaManager.getQuakeSecondsLeft(world));
		byte quakeIntByte = CoreboundPhenomenaManager.getQuakeIntensityByte(world);
		short fissureSec = (short) Math.min(Short.MAX_VALUE, CoreboundPhenomenaManager.getFissureBonusSecondsLeft(world));
		byte upwellPhase = CoreboundPhenomenaManager.getUpwellingPhase(world);
		short upwellSec = (upwellPhase == CoreboundPhenomenaManager.UPWELL_CALM) ? (short) 0
				: (short) Math.min(Short.MAX_VALUE, CoreboundPhenomenaManager.getUpwellingSecondsLeft(world));

		// 温度告警位
		if(effTemp >= 240.0F) {
			alertFlags |= ALERT_HEAT_EXTREME;
		} else if(effTemp >= 75.0F) {
			alertFlags |= ALERT_HEAT_WARN;
		}

		// 3) 状态变化或 60 tick 心跳时下发 26 字节权威遥测包（含创造模式，消除挂机/静止冗余带宽）
		short tempRounded = (short) Math.round(effTemp);
		int centiBar = Math.round(effBar * 100.0F);
		TelemetrySnapshot curSnap = new TelemetrySnapshot(
				world.provider.dimensionId, stormPhase, stormSec, tempRounded, centiBar, shelterMode, (byte) alertFlags,
				quakePhase, quakeSec, quakeIntByte, fissureSec, upwellPhase, upwellSec);
		TelemetrySnapshot prevSnap = LAST_TELEMETRY.get(player.getUniqueID());
		if(prevSnap == null || !curSnap.matches(prevSnap) || (player.ticksExisted % 60) == 0) {
			LAST_TELEMETRY.put(player.getUniqueID(), curSnap);
			sendTelemetryPacket(player, true, world.provider.dimensionId,
					stormPhase, stormSec, tempRounded, centiBar / 100.0F, shelterMode, (byte) alertFlags,
					quakePhase, quakeSec, quakeIntByte, fissureSec, upwellPhase, upwellSec);
		}

		// 创造/无敌模式免除一切生存伤害与消耗
		if(player.capabilities.isCreativeMode || !player.isEntityAlive()) {
			ANOXIC_EXPOSURE.remove(player.getUniqueID());
			return;
		}

		// 4) 呼吸与三档分层毒气/二氧化碳结算
		UUID uid = player.getUniqueID();
		if(breathableByRoom && roomAtm != null) {
			ANOXIC_EXPOSURE.remove(uid);
			if(secondTick) {
				roomAtm.consumeOxygenProduceCO2(10.0F, false);
				if(strat != null && strat.co2Kpa >= EuropaRoomAtmosphere.CO2_MODERATE_KPA) {
					player.addPotionEffect(new PotionEffect(Potion.moveSlowdown.id, 45, 0, true));
					player.addPotionEffect(new PotionEffect(Potion.confusion.id, 60, 0, true));
				}
			}
		} else {
			boolean hasOxy = hasBreathingSupply(player, secondTick);
			if(hasOxy) {
				ANOXIC_EXPOSURE.remove(uid);
			} else {
				int exp = ANOXIC_EXPOSURE.containsKey(uid) ? ANOXIC_EXPOSURE.get(uid).intValue() : 0;
				// 戴有滤毒面具可稍微延缓窒息速度，但无法凭空造氧
				boolean hasMask = hasGasMaskFilter(player);
				exp += hasMask ? 1 : 2;
				ANOXIC_EXPOSURE.put(uid, Integer.valueOf(exp));

				if(exp >= 20 && secondTick) { // 约 10 秒缓冲后开始窒息
					player.addPotionEffect(new PotionEffect(Potion.moveSlowdown.id, 45, 0, true));
					if(exp >= 30 && (player.ticksExisted % 40) == 0) {
						player.attackEntityFrom(DamageSource.drown, 1.5F);
					}
				}
			}
		}

		// 4b) 室内底层重气/毒酸气危害（按眼高分层有效分压结算；防化服、防毒滤罐或有氧 PLSS 闭路供氧均可防护吸入）
		if(strat != null && secondTick && strat.toxicKpa >= EuropaRoomAtmosphere.TOXIN_MILD_KPA) {
			ItemStack plss = ItemEuropaPLSS.getInstalledPLSS(player);
			boolean hasFueledPlss = (plss != null && ItemEuropaPLSS.getOxygen(plss) > 0);
			if(!hasFueledPlss && !ArmorUtil.checkForHazmat(player) && !hasGasMaskFilter(player)) {
				int amp = strat.toxicKpa >= EuropaRoomAtmosphere.TOXIN_DANGER_KPA ? 1 : 0;
				player.addPotionEffect(new PotionEffect(Potion.poison.id, 60, amp, true));
				if(strat.toxicKpa >= EuropaRoomAtmosphere.TOXIN_DANGER_KPA && (player.ticksExisted % 40) == 0) {
					player.attackEntityFrom(DamageSource.magic, strat.toxicKpa >= EuropaRoomAtmosphere.TOXIN_LETHAL_KPA ? 2.5F : 1.0F);
				}
			}
		}

		// 4c) 室内超压气压伤（> 3.0 bar）与人工真空失压伤（< 0.05 bar）
		if(secondTick && strat != null) {
			boolean sealedSuit = isWearingFullPoweredArmor(player) || ArmorUtil.checkForHazmat(player)
					|| (isWearingFullArmor(player) && ItemEuropaPLSS.getInstalledPLSS(player) != null);
			if(strat.totalKpa > CoreboundRoomPhysics.OVERPRESSURE_HAZARD_KPA) {
				boolean protectedOver = (strat.totalKpa <= 600.0F) ? (isWearingFullArmor(player) || sealedSuit) : sealedSuit;
				if(!protectedOver && (player.ticksExisted % 40) == 0) {
					player.addPotionEffect(new PotionEffect(Potion.moveSlowdown.id, 60, 1, true));
					player.attackEntityFrom(DamageSource.generic, strat.totalKpa > 600.0F ? 2.5F : 1.5F);
				}
			} else if(shelterMode == SHELTER_VACUUM) {
				if(!sealedSuit && (player.ticksExisted % 40) == 0) {
					player.addPotionEffect(new PotionEffect(Potion.weakness.id, 60, 1, true));
					player.attackEntityFrom(DamageSource.drown, 2.0F);
				}
			}
		}

		// 5) 纵深高温热害结算（L2 轻度热衰竭 / L3 酷热灼伤 / L4 地幔炼狱；兼容航天版隔热宇航服；全静默不刷屏）
		if(effTemp >= 75.0F && secondTick) {
			boolean spaceThermal = com.makentmgreatagain.europa.EuropaSpaceCompat.hasSpaceThermalProtection(player);
			boolean hasAsbestos = ArmorUtil.checkForAsbestos(player) || spaceThermal;
			boolean hasHazmat   = ArmorUtil.checkForHazmat(player);
			boolean hasFullArmor = isWearingFullArmor(player);

			if(effTemp >= 240.0F) {
				if(!hasAsbestos) {
					if(hasHazmat) {
						if((player.ticksExisted % 80) == 0) {
							player.attackEntityFrom(DamageSource.onFire, 1.0F);
						}
					} else {
						if((player.ticksExisted % 40) == 0) {
							player.setFire(2);
							player.attackEntityFrom(DamageSource.onFire, hasFullArmor ? 2.0F : 3.5F);
							damageArmorHeatWear(player, 1);
						}
					}
				}
			} else if(effTemp >= 125.0F) {
				if(!hasAsbestos && !hasHazmat) {
					if((player.ticksExisted % 60) == 0) {
						player.attackEntityFrom(DamageSource.onFire, hasFullArmor ? 1.0F : 2.0F);
						if(hasFullArmor) damageArmorHeatWear(player, 1);
					}
				}
			} else {
				if(!hasAsbestos && !hasHazmat && !hasFullArmor && (player.ticksExisted % 80) == 0) {
					player.addPotionEffect(new PotionEffect(Potion.digSlowdown.id, 100, 0, true));
					player.getFoodStats().addExhaustion(0.4F);
				}
			}
		}

		// 6) L3–L4 极微弱深地地层本底辐射（接近沥青铀钍脉与地幔层，防化服轻松屏蔽）
		if(player.posY < 96.0D && shelterMode == SHELTER_OUTDOOR && secondTick) {
			float radPerSec = (player.posY < 48.0D) ? 0.12F : 0.04F;
			ContaminationUtil.contaminate(player, HazardType.RADIATION, ContaminationType.CREATIVE, radPerSec);
		}

		// 7) L3–L4 外核地磁暴活跃期野外电弧干扰（法拉第防电磁服或室内完全免疫）
		if(stormPhase == STORM_ACTIVE && player.posY < 110.0D && shelterMode == SHELTER_OUTDOOR) {
			if((player.ticksExisted % 80) == 0 && !ArmorUtil.checkForFaraday(player)) {
				if(RAND.nextFloat() < 0.45F) {
					player.attackEntityFrom(DamageSource.generic, 1.0F);
					world.playSoundAtEntity(player, "random.fizz", 0.5F, 1.4F + RAND.nextFloat() * 0.4F);
				}
			}
		}
	}

	public static void sendTelemetryPacket(EntityPlayerMP player, boolean active, int dimId,
			byte stormPhase, short stormSec, short tempC, float pressureBar, byte shelterMode, byte alertFlags,
			byte quakePhase, short quakeSec, byte quakeIntByte, short fissureSec, byte upwellPhase, short upwellSec) {
		if(player == null || ModNetwork.NETWORK == null) return;
		ModNetwork.NETWORK.sendTo(new CoreboundStateSyncPacket(
				active, CoreboundMode.isServerSaveActive(), dimId, stormPhase, stormSec, tempC, pressureBar, shelterMode, alertFlags,
				quakePhase, quakeSec, quakeIntByte, fissureSec, upwellPhase, upwellSec), player);
	}

	private static boolean hasBreathingSupply(EntityPlayer player, boolean deductTick) {
		ItemStack plss = ItemEuropaPLSS.getInstalledPLSS(player);
		if(plss != null && ItemEuropaPLSS.getOxygen(plss) > 0) {
			return ItemEuropaPLSS.consumeInstalledOxygen(player, 10, deductTick);
		}
		return false;
	}

	private static boolean hasGasMaskFilter(EntityPlayer player) {
		ItemStack helmet = player.inventory.armorInventory[3];
		return helmet != null && ArmorUtil.getGasMaskFilterRecursively(helmet, player) != null;
	}

	private static boolean isWearingFullArmor(EntityPlayer player) {
		for(int i = 0; i < 4; i++) {
			if(player.inventory.armorInventory[i] == null) return false;
		}
		return true;
	}

	private static boolean isWearingFullPoweredArmor(EntityPlayer player) {
		for(int i = 0; i < 4; i++) {
			ItemStack st = player.inventory.armorInventory[i];
			if(st == null || !(st.getItem() instanceof ArmorFSBPowered)) return false;
		}
		return true;
	}

	private static void damageArmorHeatWear(EntityPlayer player, int amount) {
		for(int i = 0; i < 4; i++) {
			ItemStack piece = player.inventory.armorInventory[i];
			if(piece != null && piece.isItemStackDamageable()) {
				piece.damageItem(amount, player);
			}
		}
	}
}
