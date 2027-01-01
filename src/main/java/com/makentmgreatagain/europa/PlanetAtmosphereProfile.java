package com.makentmgreatagain.europa;

import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;

import com.hbm.inventory.fluid.FluidType;
import com.hbm.inventory.fluid.Fluids;
import com.makentmgreatagain.init.ModFluids;

import net.minecraft.world.World;

/**
 * 行星室外背景大气配置快照（按维度轻量缓存 10 秒，零递归直读 {@code CelestialBody.getTrait(CBT_Atmosphere)}）：
 * <ul>
 *   <li>欧罗巴（原版/航天版 Eeloo）：101.325 kPa {@code Eeloo大气}；</li>
 *   <li>地球（Kerbin）：101.325 kPa（25% 氧气 + 75% 液氮）；</li>
 *   <li>Duna / Eve / Tekto / Laythe 及玩家地球化改造后的任意星球：动态读取其真实 {@code CBT_Atmosphere} 各组分分压；</li>
 *   <li>Mun / Minmus / Moho / Ike / Dres / 轨道站等真空维度：0 kPa 真空（{@code isVacuumWorld = true}，不施加地表防逃课残压底线）。</li>
 * </ul>
 */
public final class PlanetAtmosphereProfile {

	public static final PlanetAtmosphereProfile EUROPA = createEuropaProfile();
	public static final PlanetAtmosphereProfile COREBOUND = createCoreboundProfile();
	public static final PlanetAtmosphereProfile VACUUM = new PlanetAtmosphereProfile(
			false, true, 0.0F, 0.0F, 0.0F, 0.0F, Collections.<String, Float>emptyMap());
	public static final PlanetAtmosphereProfile EARTH = createEarthProfile();

	public final boolean isEuropa;
	public final boolean isVacuumWorld;
	/** 室外总气压（kPa）。 */
	public final float outdoorPressureKpa;
	/** 室外各组分按标准大气压（101.325 kPa）归一化的分压占比（atm）。 */
	public final float o2Atm;
	public final float co2Atm;
	public final float rawEelooAtm;
	/** 其余背景气体（如液氮、Duna空气、Eve空气、Tekto空气、氙气等）：流体注册名 -> 分压（atm）。 */
	public final Map<String, Float> otherGasAtms;

	private static final class CachedProfile {
		final PlanetAtmosphereProfile profile;
		final long cachedAtTick;
		final long expireTick;

		CachedProfile(PlanetAtmosphereProfile profile, long cachedAtTick, long expireTick) {
			this.profile = profile;
			this.cachedAtTick = cachedAtTick;
			this.expireTick = expireTick;
		}
	}

	/** 严格拆分服务端与客户端缓存，杜绝单人集成服双端互污与跨服 worldTime 倒流导致的长时脏读。 */
	private static final Map<Integer, CachedProfile> SERVER_DIM_CACHE = new HashMap<Integer, CachedProfile>();
	private static final Map<Integer, CachedProfile> CLIENT_DIM_CACHE = new HashMap<Integer, CachedProfile>();

	public PlanetAtmosphereProfile(boolean isEuropa, boolean isVacuumWorld, float outdoorPressureKpa,
			float o2Atm, float co2Atm, float rawEelooAtm, Map<String, Float> otherGasAtms) {
		this.isEuropa = isEuropa;
		this.isVacuumWorld = isVacuumWorld;
		this.outdoorPressureKpa = Math.max(0.0F, outdoorPressureKpa);
		this.o2Atm = Math.max(0.0F, o2Atm);
		this.co2Atm = Math.max(0.0F, co2Atm);
		this.rawEelooAtm = Math.max(0.0F, rawEelooAtm);
		this.otherGasAtms = (otherGasAtms == null || otherGasAtms.isEmpty())
				? Collections.<String, Float>emptyMap()
				: Collections.unmodifiableMap(new LinkedHashMap<String, Float>(otherGasAtms));
	}

	private static PlanetAtmosphereProfile createEuropaProfile() {
		return new PlanetAtmosphereProfile(
				true, false, EuropaRoomAtmosphere.STD_ATM_KPA,
				0.0F, 0.0F, 1.0F, Collections.<String, Float>emptyMap());
	}

	private static PlanetAtmosphereProfile createEarthProfile() {
		Map<String, Float> others = new LinkedHashMap<String, Float>(2);
		others.put(resolveNitrogenKey(), Float.valueOf(0.75F));
		return new PlanetAtmosphereProfile(
				false, false, EuropaRoomAtmosphere.STD_ATM_KPA,
				0.25F, 0.0F, 0.0F, others);
	}

	/** 「落日七号」地心室外背景大气：150 kPa（≈1.48 atm）100% 专属「地心岩气」（无氧高压含硫混气）。 */
	private static PlanetAtmosphereProfile createCoreboundProfile() {
		float totalAtm = 150.0F / EuropaRoomAtmosphere.STD_ATM_KPA;
		Map<String, Float> others = new LinkedHashMap<String, Float>(2);
		others.put(resolveCoreboundRockGasKey(), Float.valueOf(totalAtm));
		return new PlanetAtmosphereProfile(
				false, false, 150.0F,
				0.0F, 0.0F, 0.0F, others);
	}

	/** 返回「落日七号」专属室外流体「地心岩气」的流体名。 */
	public static String resolveCoreboundRockGasKey() {
		if(ModFluids.COREBOUND_ROCK_GAS != null && ModFluids.COREBOUND_ROCK_GAS.type != null
				&& ModFluids.COREBOUND_ROCK_GAS.type != Fluids.NONE) {
			return ModFluids.COREBOUND_ROCK_GAS.type.getName();
		}
		return "COREBOUND_ROCK_GAS";
	}

	/** 判断给定流体名是否代表大气背景氮气（展示层显示为「氮气」，避免 53°C 高温岩气中误显「液氮」）。 */
	public static boolean isNitrogenGasKey(String fluidName) {
		if(fluidName == null || fluidName.isEmpty()) return false;
		if("NITROGEN".equalsIgnoreCase(fluidName)) return true;
		if(ModFluids.NITROGEN != null && ModFluids.NITROGEN.type != null && ModFluids.NITROGEN.type != Fluids.NONE) {
			return fluidName.equalsIgnoreCase(ModFluids.NITROGEN.type.getName());
		}
		return false;
	}

	public static String resolveNitrogenKey() {
		if(ModFluids.NITROGEN != null && ModFluids.NITROGEN.type != null && ModFluids.NITROGEN.type != Fluids.NONE) {
			return ModFluids.NITROGEN.type.getName();
		}
		FluidType spaceN2 = Fluids.fromName("NITROGEN");
		if(spaceN2 != null && spaceN2 != Fluids.NONE) {
			return spaceN2.getName();
		}
		return Fluids.AIR != null ? Fluids.AIR.getName() : "AIR";
	}

	/** 维度卸载时清理该维度缓存。 */
	public static void clearDimension(int dim) {
		Integer key = Integer.valueOf(dim);
		synchronized(SERVER_DIM_CACHE) {
			SERVER_DIM_CACHE.remove(key);
		}
		synchronized(CLIENT_DIM_CACHE) {
			CLIENT_DIM_CACHE.remove(key);
		}
	}

	/** 停服或客户端断连时清空全部缓存。 */
	public static void clearAll() {
		synchronized(SERVER_DIM_CACHE) {
			SERVER_DIM_CACHE.clear();
		}
		synchronized(CLIENT_DIM_CACHE) {
			CLIENT_DIM_CACHE.clear();
		}
	}

	/** 返回给定世界当前的室外背景大气配置（绝不调用 ChunkAtmosphereManager.proxy.getAtmosphere，杜绝递归）。 */
	public static PlanetAtmosphereProfile forWorld(World world) {
		if(world == null || world.provider == null) return EUROPA;
		if(EuropaLostMode.isEuropaWorld(world)) return EUROPA;
		if(com.makentmgreatagain.corebound.CoreboundMode.isCoreboundWorld(world)) return COREBOUND;
		if(!EuropaSpaceCompat.isSpaceModLoaded()) return EARTH;

		int dim = world.provider.dimensionId;
		long now = world.getTotalWorldTime();
		Map<Integer, CachedProfile> cache = world.isRemote ? CLIENT_DIM_CACHE : SERVER_DIM_CACHE;
		synchronized(cache) {
			CachedProfile cp = cache.get(Integer.valueOf(dim));
			if(cp != null && now >= cp.cachedAtTick && now < cp.expireTick) {
				return cp.profile;
			}
		}

		PlanetAtmosphereProfile computed = computeSpaceProfile(world);
		synchronized(cache) {
			cache.put(Integer.valueOf(dim), new CachedProfile(computed, now, now + 200L));
		}
		return computed;
	}

	private static PlanetAtmosphereProfile computeSpaceProfile(World world) {
		Map<String, Double> raw = EuropaSpaceCompat.readPlanetaryOutdoorAtmosphereEntries(world);
		if(raw == null || raw.isEmpty()) {
			// 主世界（地球）兜底；外星/轨道站无 CBT_Atmosphere 一律按真空处理
			if(world.provider != null && world.provider.dimensionId == 0) {
				return EARTH;
			}
			return VACUUM;
		}

		float o2 = 0.0F;
		float co2 = 0.0F;
		float rawEeloo = 0.0F;
		Map<String, Float> others = new LinkedHashMap<String, Float>(4);
		String n2Key = resolveNitrogenKey();

		for(Map.Entry<String, Double> e : raw.entrySet()) {
			if(e.getKey() == null || e.getValue() == null) continue;
			float atm = e.getValue().floatValue();
			if(atm <= 0.0001F) continue;
			FluidType ft = Fluids.fromName(e.getKey());
			if(ft == Fluids.OXYGEN) {
				o2 += atm;
			} else if(ft == Fluids.CARBONDIOXIDE) {
				co2 += atm;
			} else if(EuropaRoomAtmosphere.isRawEelooAirFluid(ft)) {
				rawEeloo += atm;
			} else if(EuropaRoomAtmosphere.isBreathableAirMixFluid(ft)) {
				// 富氧空气（EARTHAIR / AIR）按 25% 氧气 + 75% 液氮拆分（与 CryoRecipes 含氧率及洁净室标准一致）
				o2 += atm * 0.25F;
				Float prevN2 = others.get(n2Key);
				others.put(n2Key, Float.valueOf((prevN2 != null ? prevN2.floatValue() : 0.0F) + atm * 0.75F));
			} else if(ft != null && ft != Fluids.NONE) {
				String key = ft.getName();
				Float prev = others.get(key);
				others.put(key, Float.valueOf((prev != null ? prev.floatValue() : 0.0F) + atm));
			}
		}

		float totalAtm = o2 + co2 + rawEeloo;
		for(Float v : others.values()) {
			if(v != null) totalAtm += v.floatValue();
		}
		if(totalAtm < 0.005F) {
			return VACUUM;
		}
		float totalKpa = totalAtm * EuropaRoomAtmosphere.STD_ATM_KPA;
		return new PlanetAtmosphereProfile(false, false, totalKpa, o2, co2, rawEeloo, others);
	}

	/** 目标总压占标准压（101.325 kPa）的倍数。 */
	public float getTotalAtm() {
		return outdoorPressureKpa / EuropaRoomAtmosphere.STD_ATM_KPA;
	}
}
