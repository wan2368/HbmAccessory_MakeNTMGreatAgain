package com.makentmgreatagain.corebound;

import com.makentmgreatagain.MakeNTMGreatAgain;

import cpw.mods.fml.common.FMLCommonHandler;
import net.minecraft.world.World;
import net.minecraft.world.WorldType;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.fluids.Fluid;
import net.minecraftforge.fluids.FluidRegistry;

/**
 * 「地心失联：落日七号（Corebound）」模式统一入口、分层常量与维度判定层。
 *
 * <p>架构原则：
 * <ul>
 *   <li>全模组地心判定统一经由 {@link #isCoreboundWorld(World)} / {@link #isCoreboundSave(World)}；</li>
 *   <li>专用服客户端由 {@link com.makentmgreatagain.packet.CoreboundStateSyncPacket} 权威同步维度标记，避免客户端 WorldType 延迟导致雾效丢失；</li>
 *   <li>通过 {@link #installWorldGeneratorGuard()} 彻底屏蔽外部 IWorldGenerator 在落日七号世界混入原版矿脉、地雷、地堡或发射井。</li>
 * </ul></p>
 */
public final class CoreboundMode {

	public static final String WORLD_TYPE_NAME = "corebound";

	// 纵深四层 Y 坐标边界（全封闭 Y=0..255，对应 -2,850 km 至 -6,370 km）
	public static final int FLOOR_BEDROCK_MAX_Y   = 4;
	public static final int L4_MAX_Y              = 47;   // Y = 5..47   L4 液态外核 · 铁镍晶岛海（静止高温液态海 + 结晶浮岛 + 沉没应力晶洞）
	public static final int L3_MAX_Y              = 109;  // Y = 48..109 L3 液固界带 · 石墨裂谷带（柱状节理厅、叠瓦断层、底部岩浆渗涌前兆）
	public static final int L2_MAX_Y              = 174;  // Y = 110..174 L2 深地过渡 · 林伍德热液带（黑烟囱群盆地、奈卡林伍德巨晶洞、地下熔岩管）
	public static final int L1_MAX_Y              = 250;  // Y = 175..250 L1 核幔外缘 · 高压气穴带（落日七号停泊带、岩爆穹窿、盐霜巨晶洞）
	public static final int CEILING_BEDROCK_MIN_Y = 251;

	// L1 落日七号母舰中层舰桥出生锚点
	public static final int SPAWN_X = CoreboundBaseBuilder.SPAWN_X;
	public static final int SPAWN_Y = CoreboundBaseBuilder.SPAWN_Y;
	public static final int SPAWN_Z = CoreboundBaseBuilder.SPAWN_Z;

	public static WorldType COREBOUND_SUNSET7;
	public static Fluid FLUID_IRON_NICKEL;

	private static boolean initialized = false;
	/** 服务端当前加载存档是否为落日七号（普通存档/服务器恒为 false，用于全事件零开销短路隔离）。 */
	private static volatile boolean serverSaveActive = false;
	private static volatile int clientSyncedCoreboundDim = Integer.MIN_VALUE;
	private static volatile byte clientStormPhase = 0;
	private static volatile short clientStormSeconds = 0;
	private static volatile short clientTempC = 24;
	private static volatile float clientPressureBar = 1.01F;
	private static volatile byte clientShelterMode = 0;
	private static volatile byte clientAlertFlags = 0;
	private static volatile byte clientQuakePhase = 0;
	private static volatile short clientQuakeSeconds = 0;
	private static volatile float clientQuakeIntensity = 0.0F;
	private static volatile short clientFissureSeconds = 0;
	private static volatile byte clientUpwellingPhase = 0;
	private static volatile short clientUpwellingSeconds = 0;

	private CoreboundMode() {}

	public static void setServerSaveActive(boolean active) {
		serverSaveActive = active;
	}

	public static boolean isServerSaveActive() {
		return serverSaveActive;
	}

	public static void setClientSyncedCoreboundDim(boolean inCorebound, int dimId) {
		clientSyncedCoreboundDim = inCorebound ? dimId : Integer.MIN_VALUE;
	}

	/** 落日七号已改为正常可见世界类型，恒返回 true。 */
	public static boolean isWorldTypeUnlockedInGui() {
		return true;
	}

	public static void setClientTelemetry(byte stormPhase, short stormSeconds, short tempC,
			float pressureBar, byte shelterMode, byte alertFlags,
			byte quakePhase, short quakeSeconds, byte quakeIntensityByte, short fissureSeconds,
			byte upwellingPhase, short upwellingSeconds) {
		clientStormPhase = stormPhase;
		clientStormSeconds = stormSeconds;
		clientTempC = tempC;
		clientPressureBar = pressureBar;
		clientShelterMode = shelterMode;
		clientAlertFlags = alertFlags;
		clientQuakePhase = quakePhase;
		clientQuakeSeconds = quakeSeconds;
		clientQuakeIntensity = (quakeIntensityByte & 0xFF) / 100.0F;
		clientFissureSeconds = fissureSeconds;
		clientUpwellingPhase = upwellingPhase;
		clientUpwellingSeconds = upwellingSeconds;
	}

	public static void clearClientSyncedState() {
		clientSyncedCoreboundDim = Integer.MIN_VALUE;
		clientStormPhase = 0;
		clientStormSeconds = 0;
		clientTempC = 24;
		clientPressureBar = 1.01F;
		clientShelterMode = 0;
		clientAlertFlags = 0;
		clientQuakePhase = 0;
		clientQuakeSeconds = 0;
		clientQuakeIntensity = 0.0F;
		clientFissureSeconds = 0;
		clientUpwellingPhase = 0;
		clientUpwellingSeconds = 0;
	}

	public static byte getClientStormPhase() { return clientStormPhase; }
	public static short getClientStormSeconds() { return clientStormSeconds; }
	public static short getClientTempC() { return clientTempC; }
	public static float getClientPressureBar() { return clientPressureBar; }
	public static byte getClientShelterMode() { return clientShelterMode; }
	public static byte getClientAlertFlags() { return clientAlertFlags; }
	public static byte getClientQuakePhase() { return clientQuakePhase; }
	public static short getClientQuakeSeconds() { return clientQuakeSeconds; }
	public static float getClientQuakeIntensity() { return clientQuakeIntensity; }
	public static short getClientFissureSeconds() { return clientFissureSeconds; }
	public static byte getClientUpwellingPhase() { return clientUpwellingPhase; }
	public static short getClientUpwellingSeconds() { return clientUpwellingSeconds; }

	/** 在 preInit 注册方块时调用：注册自定义世界类型、外核熔融铁镍流体与 Phase 1 地心方块。 */
	public static void preInit() {
		if(initialized) return;
		initialized = true;

		Fluid existing = FluidRegistry.getFluid("corebound_iron_nickel");
		if(existing != null) {
			FLUID_IRON_NICKEL = existing;
		} else {
			FLUID_IRON_NICKEL = new Fluid("corebound_iron_nickel")
					.setDensity(7800)
					.setViscosity(5500)
					.setTemperature(3100)
					.setLuminosity(15)
					.setUnlocalizedName("corebound_iron_nickel");
			FluidRegistry.registerFluid(FLUID_IRON_NICKEL);
		}

		COREBOUND_SUNSET7 = new WorldTypeCorebound(WORLD_TYPE_NAME);
		CoreboundBlocks.init();
		MakeNTMGreatAgain.LOG.info("[Corebound] Registered world type '" + WORLD_TYPE_NAME + "', molten iron-nickel fluid, and strata blocks.");
	}

	/** 在 init 阶段挂接事件总线（纯无怪拦截、外部矿/装饰屏蔽、安全出生校准、欧罗巴黑科技禁放、双端状态同步）。 */
	public static void registerEvents() {
		CoreboundEventHandler handler = new CoreboundEventHandler();
		MinecraftForge.EVENT_BUS.register(handler);
		MinecraftForge.TERRAIN_GEN_BUS.register(handler);
		MinecraftForge.ORE_GEN_BUS.register(handler);
		FMLCommonHandler.instance().bus().register(handler);
	}

	/** 判断当前存档是否选用「落日七号」世界类型。 */
	public static boolean isCoreboundSave(World world) {
		if(world == null || world.getWorldInfo() == null) return false;
		WorldType wt = world.getWorldInfo().getTerrainType();
		if(wt != null) {
			if((COREBOUND_SUNSET7 != null && wt == COREBOUND_SUNSET7)
					|| WORLD_TYPE_NAME.equalsIgnoreCase(wt.getWorldTypeName())) {
				return true;
			}
			String wtName = wt.getWorldTypeName();
			if(wtName != null && !"default".equalsIgnoreCase(wtName)) {
				return false;
			}
		}
		return world.isRemote && clientSyncedCoreboundDim != Integer.MIN_VALUE;
	}

	/** 判断指定世界维度是否为「落日七号」地心封闭世界（仅主世界 dim=0 启用 corebound 世界类型时激活，绝不波及其他维度或普通存档）。 */
	public static boolean isCoreboundWorld(World world) {
		if(world == null || world.provider == null || world.getWorldInfo() == null) return false;
		int dim = world.provider.dimensionId;
		if(dim != 0) return false;
		WorldType wt = world.getWorldInfo().getTerrainType();
		if(wt != null) {
			if(COREBOUND_SUNSET7 != null && wt == COREBOUND_SUNSET7) {
				return true;
			}
			String wtName = wt.getWorldTypeName();
			if(WORLD_TYPE_NAME.equalsIgnoreCase(wtName)) {
				return true;
			}
			// 若世界类型已明确为其他自定义模式（如 europa_lost / flat / largeBiomes），绝不允许陈旧客户端缓存误判
			if(wtName != null && !"default".equalsIgnoreCase(wtName)) {
				return false;
			}
		}
		return world.isRemote && clientSyncedCoreboundDim == dim;
	}

	/** 返回指定高度对应的地质层编号（1 = L1 上地壳, 2 = L2 中地壳, 3 = L3 下地壳, 4 = L4 核幔边界）。 */
	public static int getLayerAtY(int y) {
		if(y <= L4_MAX_Y) return 4;
		if(y <= L3_MAX_Y) return 3;
		if(y <= L2_MAX_Y) return 2;
		return 1;
	}

	/**
	 * 委托至统一单层 {@link com.makentmgreatagain.europa.EuropaLostMode#installWorldGeneratorGuard()}，
	 * 避免双层套娃包装，同时保证在「落日七号」维度内彻底屏蔽所有外部矿石、地雷、地堡与遗迹生成器。
	 */
	public static void installWorldGeneratorGuard() {
		com.makentmgreatagain.europa.EuropaLostMode.installWorldGeneratorGuard();
	}
}
