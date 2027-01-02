package com.makentmgreatagain.europa;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

import com.hbm.handler.pollution.PollutionHandler;
import com.hbm.handler.pollution.PollutionHandler.PollutionType;
import com.hbm.inventory.fluid.FluidType;
import com.hbm.inventory.fluid.Fluids;
import com.makentmgreatagain.MakeNTMGreatAgain;
import com.makentmgreatagain.ModCreativeTabs;
import com.makentmgreatagain.corebound.CoreboundEnvironmentManager;
import com.makentmgreatagain.corebound.CoreboundMode;
import com.makentmgreatagain.init.ModItems;
import com.makentmgreatagain.init.ModNetwork;
import com.makentmgreatagain.packet.AtmosphereLeakScanPacket;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.util.ChatComponentText;
import net.minecraft.util.ChatComponentTranslation;
import net.minecraft.util.EnumChatFormatting;
import net.minecraft.util.MathHelper;
import net.minecraft.util.StatCollector;
import net.minecraft.world.World;

/**
 * HBM 盖革计数器风格「随身大气检测仪」(Handheld Atmosphere Analyzer)：
 * <ul>
 *   <li><b>随身实时 HUD</b>：只需放在快捷栏或背包内，即可在屏幕左上角实时显示当前大气压（kPa / atm）
 *       以及当前空气中所有流体组分百分比（与正压空气洗涤机完全一致）；</li>
 *   <li><b>低氧/毒气蜂鸣警报</b>：类似盖革计数器，处于缺氧（O2 &lt; 15%）、泄压或有毒/腐蚀杂气超标环境时周期性发出警示滴声；</li>
 *   <li><b>右键详细报告</b>：在聊天栏输出当前位置完整流体清单（含每项占比与精确气量 mB）与环境安全评估。</li>
 * </ul>
 */
public class ItemAtmosphereDetector extends Item {

	public ItemAtmosphereDetector() {
		setUnlocalizedName("atmosphere_detector");
		setTextureName(MakeNTMGreatAgain.MODID + ":atmosphere_detector");
		setCreativeTab(ModCreativeTabs.TAB_GEAR);
		setMaxStackSize(1);
	}

	/** 判断玩家背包或快捷栏中是否携带随身大气检测仪（与 HBM 盖革计数器一致，无需必须拿在手上）。 */
	public static boolean hasDetectorInInventory(EntityPlayer player) {
		if(player == null || player.inventory == null || ModItems.atmosphere_detector == null) return false;
		ItemStack[] main = player.inventory.mainInventory;
		if(main == null) return false;
		for(int i = 0; i < main.length; i++) {
			ItemStack st = main[i];
			if(st != null && st.getItem() == ModItems.atmosphere_detector) {
				return true;
			}
		}
		return false;
	}

	/** 计算某世界坐标处的室外环境基准气压（kPa，含瞬时微幅气压波动，供一次性报告读取）。 */
	public static float getOutdoorPressureKpa(World world) {
		if(world == null) return 101.3F;
		if(EuropaLostMode.isEuropaWorld(world)) {
			EuropaStormManager.StormData data = EuropaStormManager.getData(world);
			if(data == null) return 101.3F;
			return EuropaStormManager.computePressureKpa(data, world.getTotalWorldTime());
		}
		if(CoreboundMode.isCoreboundWorld(world)) {
			return PlanetAtmosphereProfile.COREBOUND.outdoorPressureKpa;
		}
		if(EuropaSpaceCompat.isSpaceModLoaded()) {
			return PlanetAtmosphereProfile.forWorld(world).outdoorPressureKpa;
		}
		return 101.3F;
	}

	/** 计算稳态室外气压基线（kPa，不含正弦微波动，供服务端周期同步避免击穿去重）。 */
	public static float getSteadyOutdoorPressureKpa(World world) {
		if(world == null) return 101.3F;
		if(EuropaLostMode.isEuropaWorld(world)) {
			EuropaStormManager.StormData data = EuropaStormManager.getData(world);
			if(data == null) return 101.3F;
			return EuropaStormManager.computeSteadyPressureKpa(data);
		}
		if(CoreboundMode.isCoreboundWorld(world)) {
			return PlanetAtmosphereProfile.COREBOUND.outdoorPressureKpa;
		}
		if(EuropaSpaceCompat.isSpaceModLoaded()) {
			return PlanetAtmosphereProfile.forWorld(world).outdoorPressureKpa;
		}
		return 101.3F;
	}

	/** 统一计算某房间气池的当前大气压（kPa），供一次性详细报告使用。 */
	public static float computeCurrentPressureKpa(World world, EuropaRoomAtmosphere room) {
		float outdoor = getOutdoorPressureKpa(world);
		if(room == null) return outdoor;
		return room.computePressureKpa(outdoor);
	}

	/** 统一计算稳态房间气压（kPa，不含室外正弦微波动，供服务端网络同步去重，客户端展示层叠加同等微波动）。 */
	public static float computeSteadyCurrentPressureKpa(World world, EuropaRoomAtmosphere room) {
		float outdoor = getSteadyOutdoorPressureKpa(world);
		if(room == null) return outdoor;
		return room.computePressureKpa(outdoor);
	}

	@Override
	public void onUpdate(ItemStack stack, World world, Entity entity, int slot, boolean inHand) {
		if(world == null || world.isRemote || !(entity instanceof EntityPlayer)) return;
		if(!EuropaCleanRoomManager.isMultiGasSystemEnabled(world)) return;
		if(world.provider == null || !EuropaCleanRoomManager.hasAnyRoomsInDimension(world.provider.dimensionId)) return;
		if(world.getTotalWorldTime() % 40L != 0L) return;

		EntityPlayer player = (EntityPlayer) entity;
		// 若背包携带多台检测仪，仅由第一台发声避免叠音
		if(!isFirstDetectorSlot(player, slot)) return;

		int px = MathHelper.floor_double(player.posX);
		int py = MathHelper.floor_double(player.posY + player.getEyeHeight());
		int pz = MathHelper.floor_double(player.posZ);
		EuropaRoomAtmosphere room = EuropaCleanRoomManager.getRoomAtmosphereAt(world, px, py, pz);
		if(room == null) return;

		float o2Kpa = room.getO2Kpa();
		float co2Kpa = room.getCO2Kpa();
		EuropaRoomAtmosphere.HazardSummary hz = room.computeHazardSummary();
		boolean hazard = hz.hasToxicAlert() || hz.hasCorrosiveAlert() || hz.hasRadAlert();
		boolean flammable = hz.hasFlammableAlert() && o2Kpa >= EuropaRoomAtmosphere.FLAMMABLE_MIN_O2_KPA;
		boolean dep = room.getStatus() == EuropaRoomAtmosphere.STATUS_DEPRESSURIZING;

		if(o2Kpa < EuropaRoomAtmosphere.O2_SUFFOCATE_KPA
				|| o2Kpa > EuropaRoomAtmosphere.O2_HYPEROXIA_SEVERE_KPA
				|| co2Kpa >= EuropaRoomAtmosphere.CO2_MODERATE_KPA
				|| hazard) {
			world.playSoundAtEntity(player, "hbm:item.techBleep", 0.45F, 1.35F);
		} else if(o2Kpa < EuropaRoomAtmosphere.O2_MILD_LOW_KPA
				|| o2Kpa > EuropaRoomAtmosphere.O2_HYPEROXIA_MILD_KPA
				|| co2Kpa >= EuropaRoomAtmosphere.CO2_MILD_KPA
				|| flammable
				|| dep) {
			world.playSoundAtEntity(player, "hbm:item.techBleep", 0.30F, 0.95F);
		}
	}

	private static boolean isFirstDetectorSlot(EntityPlayer player, int slot) {
		ItemStack[] main = player.inventory.mainInventory;
		for(int i = 0; i < slot && i < main.length; i++) {
			if(main[i] != null && main[i].getItem() == ModItems.atmosphere_detector) {
				return false;
			}
		}
		return true;
	}

	/** 服务端逐玩家气密扫描防连点冷却（20 tick = 1 秒，保护多人服免受高频 BFS 滥用）。 */
	private static final long SCAN_COOLDOWN_TICKS = 20L;
	/** 服务端全局单 tick 气密扫描预算上限，防止多人同 tick 连点造成主线程尖峰。 */
	private static final int MAX_GLOBAL_SCANS_PER_TICK = 2;
	/** 漏气标红高亮持续时长（10 秒，与正压空气洗涤机风格一致且便于大型厂房走位封堵）。 */
	private static final int LEAK_HIGHLIGHT_DURATION_MS = 10000;
	private static final Map<UUID, Long> LAST_SCAN_TICK = new HashMap<UUID, Long>();
	private static long globalScanTickStamp = Long.MIN_VALUE;
	private static int globalScanCountThisTick = 0;

	public static void clearAllServerState() {
		synchronized(LAST_SCAN_TICK) {
			LAST_SCAN_TICK.clear();
			globalScanTickStamp = Long.MIN_VALUE;
			globalScanCountThisTick = 0;
		}
	}

	@Override
	public ItemStack onItemRightClick(ItemStack stack, World world, EntityPlayer player) {
		if(!world.isRemote) {
			if(player.isSneaking()) {
				performAirtightScan(world, player);
			} else {
				world.playSoundAtEntity(player, "hbm:item.techBoop", 1.0F, 1.0F);
				printDetailedReport(world, player);
			}
		}
		return stack;
	}

	/** 潜行右键：高精度扫描玩家当前所处腔体的气密性，并定向同步至客户端穿墙标红所有检测到的漏气破口。 */
	private static void performAirtightScan(World world, EntityPlayer player) {
		if(world == null || player == null || world.provider == null) return;
		long nowTick = world.getTotalWorldTime();
		UUID uid = player.getUniqueID();
		synchronized(LAST_SCAN_TICK) {
			Long prev = LAST_SCAN_TICK.get(uid);
			if(prev != null && nowTick >= prev.longValue() && (nowTick - prev.longValue()) < SCAN_COOLDOWN_TICKS) {
				return;
			}
			if(nowTick != globalScanTickStamp) {
				globalScanTickStamp = nowTick;
				globalScanCountThisTick = 0;
			}
			if(globalScanCountThisTick >= MAX_GLOBAL_SCANS_PER_TICK) {
				return;
			}
			globalScanCountThisTick++;
			if(LAST_SCAN_TICK.size() > 256) {
				LAST_SCAN_TICK.clear();
			}
			LAST_SCAN_TICK.put(uid, Long.valueOf(nowTick));
		}

		int px = MathHelper.floor_double(player.posX);
		int py = MathHelper.floor_double(player.posY + player.getEyeHeight());
		int pz = MathHelper.floor_double(player.posZ);
		int dim = world.provider.dimensionId;

		EuropaCleanRoomManager.SealResult res = EuropaCleanRoomManager.scanAirtightnessDetailed(world, px, py, pz);

		if(res.sealed) {
			world.playSoundAtEntity(player, "hbm:item.techBoop", 0.95F, 1.28F);
			sendLeakHighlightPacket(player, dim, px, py, pz, px, py, pz, null, 0);
			EuropaCleanRoomManager.CleanCellVolume vol = res.cells;
			sendLine(player, EnumChatFormatting.GREEN, "item.atmosphere_detector.scan.sealed",
					Integer.valueOf(vol.size()),
					Integer.valueOf(vol.getSizeX()),
					Integer.valueOf(vol.getSizeY()),
					Integer.valueOf(vol.getSizeZ()));
			return;
		}

		if(res.isSolidBlocked()) {
			world.playSoundAtEntity(player, "hbm:item.techBleep", 0.65F, 0.75F);
			sendLeakHighlightPacket(player, dim, px, py, pz, px, py, pz, null, 0);
			sendLine(player, EnumChatFormatting.YELLOW, "item.atmosphere_detector.scan.solid");
			return;
		}

		if(res.isUnloaded()) {
			world.playSoundAtEntity(player, "hbm:item.techBleep", 0.65F, 0.80F);
			sendLeakHighlightPacket(player, dim, px, py, pz, px, py, pz, null, 0);
			sendLine(player, EnumChatFormatting.YELLOW, "item.atmosphere_detector.scan.unloaded");
			return;
		}

		if(res.isOutdoor()) {
			world.playSoundAtEntity(player, "hbm:item.techBleep", 0.75F, 0.82F);
			sendLeakHighlightPacket(player, dim, px, py, pz, px, py, pz, null, 0);
			sendLine(player, EnumChatFormatting.YELLOW, "item.atmosphere_detector.scan.outdoor");
			return;
		}

		if(res.isOversized()) {
			world.playSoundAtEntity(player, "hbm:item.techBleep", 0.85F, 0.78F);
			if(res.leakBlocks != null && res.leakBlocks.length >= 3) {
				sendLeakHighlightPacket(player, dim, px, py, pz, res.leakX, res.leakY, res.leakZ,
						res.leakBlocks, LEAK_HIGHLIGHT_DURATION_MS);
				sendLine(player, EnumChatFormatting.GOLD, "item.atmosphere_detector.scan.oversized",
						Integer.valueOf(res.leakX), Integer.valueOf(res.leakY), Integer.valueOf(res.leakZ));
			} else {
				sendLeakHighlightPacket(player, dim, px, py, pz, px, py, pz, null, 0);
				sendLine(player, EnumChatFormatting.GOLD, "item.atmosphere_detector.scan.oversized_open");
			}
			return;
		}

		// FAIL_LEAK：标红破口方块并输出精确坐标、距离与破口成因诊断
		world.playSoundAtEntity(player, "hbm:item.techBleep", 0.90F, 0.90F);
		sendLeakHighlightPacket(player, dim, px, py, pz, res.leakX, res.leakY, res.leakZ,
				res.leakBlocks, LEAK_HIGHLIGHT_DURATION_MS);

		int dist = (int) Math.round(Math.sqrt(
				(res.leakX - px) * (res.leakX - px)
				+ (res.leakY - py) * (res.leakY - py)
				+ (res.leakZ - pz) * (res.leakZ - pz)));
		int blockCount = res.getBreachBlockCount();
		if(res.breachSiteCount > 1) {
			sendLine(player, EnumChatFormatting.RED, "item.atmosphere_detector.scan.leak_multi",
					Integer.valueOf(res.breachSiteCount),
					Integer.valueOf(res.leakX), Integer.valueOf(res.leakY), Integer.valueOf(res.leakZ),
					Integer.valueOf(dist), Integer.valueOf(blockCount));
		} else {
			sendLine(player, EnumChatFormatting.RED, "item.atmosphere_detector.scan.leak",
					Integer.valueOf(res.leakX), Integer.valueOf(res.leakY), Integer.valueOf(res.leakZ),
					Integer.valueOf(dist), Integer.valueOf(blockCount));
		}

		int reason = EuropaCleanRoomManager.diagnoseLeakBlockReason(world, res.leakX, res.leakY, res.leakZ);
		if(reason == EuropaCleanRoomManager.LEAK_REASON_OPEN_DOOR) {
			sendLine(player, EnumChatFormatting.GOLD, "item.atmosphere_detector.scan.reason.open_door");
		} else if(reason == EuropaCleanRoomManager.LEAK_REASON_LOW_PRESSURE_MAT) {
			sendLine(player, EnumChatFormatting.GOLD, "item.atmosphere_detector.scan.reason.low_pressure");
		} else if(reason == EuropaCleanRoomManager.LEAK_REASON_NON_AIRTIGHT) {
			sendLine(player, EnumChatFormatting.GOLD, "item.atmosphere_detector.scan.reason.non_airtight");
		}
	}

	private static void sendLeakHighlightPacket(EntityPlayer player, int dim,
			int originX, int originY, int originZ,
			int primaryX, int primaryY, int primaryZ,
			int[] leakBlocks, int durationMs) {
		if(player instanceof EntityPlayerMP && ModNetwork.NETWORK != null) {
			ModNetwork.NETWORK.sendTo(
					new AtmosphereLeakScanPacket(dim, originX, originY, originZ,
							primaryX, primaryY, primaryZ, leakBlocks, durationMs),
					(EntityPlayerMP) player);
		}
	}

	private static void printDetailedReport(World world, EntityPlayer player) {
		sendLine(player, EnumChatFormatting.GOLD, "item.atmosphere_detector.report.header");

		int px = MathHelper.floor_double(player.posX);
		int py = MathHelper.floor_double(player.posY + player.getEyeHeight());
		int pz = MathHelper.floor_double(player.posZ);

		EuropaRoomAtmosphere room = EuropaCleanRoomManager.isMultiGasSystemEnabled(world)
				? EuropaCleanRoomManager.getRoomAtmosphereAt(world, px, py, pz) : null;

		if(room == null && CoreboundMode.isCoreboundWorld(world)) {
			float coreKpa = CoreboundEnvironmentManager.computeOutdoorPressureBar(player.posY) * 100.0F;
			String coreKpaStr = String.format(Locale.US, "%.1f", Float.valueOf(coreKpa));
			String coreAtmStr = String.format(Locale.US, "%.2f", Float.valueOf(coreKpa / 101.325F));
			sendLine(player, EnumChatFormatting.YELLOW, "item.atmosphere_detector.report.corebound_outdoor");
			sendLine(player, EnumChatFormatting.GOLD, "item.atmosphere_detector.report.pressure", coreKpaStr, coreAtmStr);
			FluidType rockGas = (com.makentmgreatagain.init.ModFluids.COREBOUND_ROCK_GAS != null
					&& com.makentmgreatagain.init.ModFluids.COREBOUND_ROCK_GAS.type != null)
					? com.makentmgreatagain.init.ModFluids.COREBOUND_ROCK_GAS.type : Fluids.CARBONDIOXIDE;
			sendFluidEntryKpaOnly(player, EnumChatFormatting.GOLD, rockGas.getConditionalName(), 100.0F, coreKpa);
			return;
		}

		if(room == null && !EuropaLostMode.isEuropaWorld(world)) {
			if(EuropaSpaceCompat.isSpaceModLoaded()) {
				Map<String, Double> spaceAtmo = EuropaSpaceCompat.readSpaceAtmosphereEntries(world, px, py, pz);
				printSpaceAtmosphereReport(player, spaceAtmo, "item.atmosphere_detector.report.space_atmo");
				return;
			}
			sendLine(player, EnumChatFormatting.GREEN, "item.atmosphere_detector.report.overworld");
			sendLine(player, EnumChatFormatting.AQUA, "item.atmosphere_detector.report.pressure",
					"101.3", "1.00");
			sendLine(player, EnumChatFormatting.GRAY, "item.atmosphere_detector.report.overworld_mix");
			return;
		}

		float pressureKpa = computeCurrentPressureKpa(world, room);
		String kpaStr = String.format(Locale.US, "%.1f", Float.valueOf(pressureKpa));
		String atmStr = String.format(Locale.US, "%.2f", Float.valueOf(pressureKpa / 101.325F));

		if(room == null) {
			if(EuropaSpaceCompat.isSpaceModLoaded() && EuropaSpaceCompat.isBreathableByNativeSpaceMod(player)) {
				Map<String, Double> spaceAtmo = EuropaSpaceCompat.readSpaceAtmosphereEntries(world, px, py, pz);
				if(spaceAtmo != null && !spaceAtmo.isEmpty()) {
					printSpaceAtmosphereReport(player, spaceAtmo, "item.atmosphere_detector.report.space_sealed");
					return;
				}
			}
			sendLine(player, EnumChatFormatting.YELLOW, "item.atmosphere_detector.report.outdoor");
			EnumChatFormatting pCol = pressureKpa < 80.0F ? EnumChatFormatting.RED
					: (pressureKpa < 98.0F ? EnumChatFormatting.YELLOW : EnumChatFormatting.AQUA);
			sendLine(player, pCol, "item.atmosphere_detector.report.pressure", kpaStr, atmStr);
			sendFluidEntryKpaOnly(player, EnumChatFormatting.DARK_GREEN, "mnga.europa.fluid.eeloo_raw", 100.0F, pressureKpa);

			float soot = PollutionHandler.getPollution(world, px, py, pz, PollutionType.SOOT);
			float heavy = PollutionHandler.getPollution(world, px, py, pz, PollutionType.HEAVYMETAL);
			float poison = PollutionHandler.getPollution(world, px, py, pz, PollutionType.POISON);
			if(soot > 0.1F || heavy > 0.1F || poison > 0.1F) {
				sendLine(player, EnumChatFormatting.LIGHT_PURPLE, "item.atmosphere_detector.report.outdoor_poll",
						String.format(Locale.US, "%.1f", Float.valueOf(soot)),
						String.format(Locale.US, "%.1f", Float.valueOf(heavy)),
						String.format(Locale.US, "%.1f", Float.valueOf(poison)));
			}
			return;
		}

		boolean dep = room.getStatus() == EuropaRoomAtmosphere.STATUS_DEPRESSURIZING;
		if(dep) {
			sendLine(player, EnumChatFormatting.GOLD, "item.atmosphere_detector.report.depressurizing",
					Integer.valueOf(room.getVolume()));
		} else {
			sendLine(player, EnumChatFormatting.AQUA, "item.atmosphere_detector.report.sealed",
					Integer.valueOf(room.getVolume()));
		}

		EnumChatFormatting pCol = pressureKpa > 125.0F ? EnumChatFormatting.GOLD
				: (pressureKpa < 15.0F ? EnumChatFormatting.RED
				: (pressureKpa < 95.0F ? EnumChatFormatting.YELLOW : EnumChatFormatting.AQUA));
		sendLine(player, pCol, "item.atmosphere_detector.report.pressure", kpaStr, atmStr);
		if(CoreboundMode.isCoreboundWorld(world)) {
			float roomTemp = room.getDynamicTempC(CoreboundEnvironmentManager.computeOutdoorTempC(player.posY));
			sendLine(player, roomTemp >= 75.0F ? EnumChatFormatting.GOLD : EnumChatFormatting.GREEN,
					"item.atmosphere_detector.report.corebound_temp",
					Integer.valueOf(Math.round(roomTemp)));
		}

		float total = room.getTotalGasMb();
		float o2Pct = room.getO2Ratio() * 100.0F;
		float co2Pct = room.getCO2Ratio() * 100.0F;
		float o2Kpa = room.getO2Kpa();
		float co2Kpa = room.getCO2Kpa();
		float rawPct = room.getRawAirRatio() * 100.0F;
		float smokePct = room.getSmokeRatio() * 100.0F;
		float steamPct = total > 0.001F ? (room.getSteamMb() / total) * 100.0F : 0.0F;

		EnumChatFormatting o2Col = o2Kpa < EuropaRoomAtmosphere.O2_SUFFOCATE_KPA ? EnumChatFormatting.DARK_RED
				: (o2Kpa < EuropaRoomAtmosphere.O2_SEVERE_LOW_KPA ? EnumChatFormatting.RED
				: (o2Kpa < EuropaRoomAtmosphere.O2_MILD_LOW_KPA ? EnumChatFormatting.YELLOW
				: (o2Kpa > EuropaRoomAtmosphere.O2_HYPEROXIA_SEVERE_KPA ? EnumChatFormatting.RED
				: (o2Kpa > EuropaRoomAtmosphere.O2_HYPEROXIA_MILD_KPA ? EnumChatFormatting.GOLD : EnumChatFormatting.AQUA))));
		EnumChatFormatting co2Col = co2Kpa >= EuropaRoomAtmosphere.CO2_SEVERE_KPA ? EnumChatFormatting.DARK_RED
				: (co2Kpa >= EuropaRoomAtmosphere.CO2_MODERATE_KPA ? EnumChatFormatting.RED
				: (co2Kpa >= EuropaRoomAtmosphere.CO2_MILD_KPA ? EnumChatFormatting.YELLOW : EnumChatFormatting.GRAY));
		sendFluidEntryWithKpa(player, o2Col, "mnga.europa.fluid.oxygen", o2Pct, o2Kpa, room.getOxygenMb());
		sendFluidEntryWithKpa(player, co2Col, Fluids.CARBONDIOXIDE.getConditionalName(), co2Pct, co2Kpa, room.getCo2Mb());

		float baseCap = Math.max(1000.0F, room.getBaseCapacity());
		if(rawPct >= 0.1F) {
			sendFluidEntryWithKpa(player, EnumChatFormatting.DARK_GREEN, "mnga.europa.fluid.eeloo_raw", rawPct, room.getRawAirKpa(), room.getRawEelooAirMb());
		}
		if(steamPct >= 0.1F) {
			float steamKpa = (room.getSteamMb() / baseCap) * EuropaRoomAtmosphere.STD_ATM_KPA;
			sendFluidEntryWithKpa(player, EnumChatFormatting.WHITE, Fluids.STEAM.getConditionalName(), steamPct, steamKpa, room.getSteamMb());
		}
		if(smokePct >= 0.1F) {
			float smokeKpa = (room.getSmokeMb() / baseCap) * EuropaRoomAtmosphere.STD_ATM_KPA;
			sendFluidEntryWithKpa(player, EnumChatFormatting.DARK_GRAY, Fluids.SMOKE.getConditionalName(), smokePct, smokeKpa, room.getSmokeMb());
		}

		List<Map.Entry<String, Float>> others = room.getTopOtherGases(32);
		for(Map.Entry<String, Float> e : others) {
			float mb = e.getValue().floatValue();
			float pct = total > 0.001F ? (mb / total) * 100.0F : 0.0F;
			float gasKpa = (mb / baseCap) * EuropaRoomAtmosphere.STD_ATM_KPA;
			if(pct < 0.05F && gasKpa < 0.02F) continue;
			FluidType ft = Fluids.fromName(e.getKey());
			boolean isN2Gas = PlanetAtmosphereProfile.isNitrogenGasKey(e.getKey());
			String nameKey = isN2Gas ? "mnga.europa.fluid.nitrogen_gas"
					: ((ft != null && ft != Fluids.NONE) ? ft.getConditionalName() : e.getKey());
			EnumChatFormatting col = isN2Gas ? EnumChatFormatting.AQUA : EnumChatFormatting.GOLD;
			if(ft != null && EuropaRoomAtmosphere.isToxicGas(ft)) col = EnumChatFormatting.LIGHT_PURPLE;
			else if(ft != null && EuropaRoomAtmosphere.isCorrosiveGas(ft)) col = EnumChatFormatting.GREEN;
			else if(ft != null && EuropaRoomAtmosphere.isRadioactiveGas(ft)) col = EnumChatFormatting.YELLOW;
			sendFluidEntryWithKpa(player, col, nameKey, pct, gasKpa, mb);
		}

		EuropaRoomAtmosphere.HazardSummary hz = room.computeHazardSummary();
		if(hz.hasCorrosiveAlert()) {
			sendLine(player, EnumChatFormatting.GREEN, "mnga.europa.gas.corrosive_warn");
		}
		if(hz.hasToxicAlert()) {
			sendLine(player, EnumChatFormatting.LIGHT_PURPLE,
					hz.toxinKpa >= EuropaRoomAtmosphere.TOXIN_MILD_KPA ? "mnga.europa.gas.toxin_leak" : "mnga.europa.gas.toxic_warn");
		}
		if(hz.hasRadAlert()) {
			sendLine(player, EnumChatFormatting.YELLOW, "mnga.europa.gas.rad_warn");
		}
		if(hz.hasFlammableAlert() && o2Kpa >= EuropaRoomAtmosphere.FLAMMABLE_MIN_O2_KPA) {
			sendLine(player, EnumChatFormatting.GOLD, "mnga.europa.gas.flammable_warn");
		}
		if(o2Kpa > EuropaRoomAtmosphere.O2_HYPEROXIA_SEVERE_KPA) {
			sendLine(player, EnumChatFormatting.RED, "mnga.europa.hyperoxia.severe");
		} else if(o2Kpa > EuropaRoomAtmosphere.O2_HYPEROXIA_MILD_KPA) {
			sendLine(player, EnumChatFormatting.GOLD, "mnga.europa.hyperoxia.mild");
		} else if(o2Kpa < EuropaRoomAtmosphere.O2_SUFFOCATE_KPA) {
			sendLine(player, EnumChatFormatting.DARK_RED, "mnga.europa.hypoxia.suffocating");
		} else if(o2Kpa < EuropaRoomAtmosphere.O2_SEVERE_LOW_KPA) {
			sendLine(player, EnumChatFormatting.RED, "mnga.europa.hypoxia.severe");
		} else if(o2Kpa < EuropaRoomAtmosphere.O2_MILD_LOW_KPA) {
			sendLine(player, EnumChatFormatting.YELLOW, "mnga.europa.hypoxia.mild");
		}
		if(co2Kpa >= EuropaRoomAtmosphere.CO2_SEVERE_KPA) {
			sendLine(player, EnumChatFormatting.DARK_RED, "mnga.europa.hypercapnia.severe");
		} else if(co2Kpa >= EuropaRoomAtmosphere.CO2_MODERATE_KPA) {
			sendLine(player, EnumChatFormatting.RED, "mnga.europa.hypercapnia.moderate");
		} else if(co2Kpa >= EuropaRoomAtmosphere.CO2_MILD_KPA) {
			sendLine(player, EnumChatFormatting.YELLOW, "mnga.europa.hypercapnia.mild");
		}
	}

	/** 航天版（NTM: Space）其他星球/轨道站/原生空气泵舱室报告：按服务端实时 CBT_Atmosphere 输出各气体占比与 kPa 分压（全客户端本地化）。 */
	private static void printSpaceAtmosphereReport(EntityPlayer player, Map<String, Double> entries, String statusKey) {
		double totalAtm = 0.0D;
		if(entries != null && !entries.isEmpty()) {
			for(Double v : entries.values()) {
				if(v != null && v.doubleValue() > 0.0D) totalAtm += v.doubleValue();
			}
		}
		if(totalAtm <= 0.0001D) {
			sendLine(player, EnumChatFormatting.RED, "item.atmosphere_detector.report.vacuum");
			sendLine(player, EnumChatFormatting.RED, "item.atmosphere_detector.report.pressure", "0.0", "0.00");
			return;
		}
		float totalKpa = (float) (totalAtm * EuropaRoomAtmosphere.STD_ATM_KPA);
		String kpaStr = String.format(Locale.US, "%.1f", Float.valueOf(totalKpa));
		String atmStr = String.format(Locale.US, "%.2f", Double.valueOf(totalAtm));
		sendLine(player, EnumChatFormatting.AQUA, statusKey);
		EnumChatFormatting pCol = totalKpa > 125.0F ? EnumChatFormatting.GOLD
				: (totalKpa < 15.0F ? EnumChatFormatting.RED
				: (totalKpa < 95.0F ? EnumChatFormatting.YELLOW : EnumChatFormatting.AQUA));
		sendLine(player, pCol, "item.atmosphere_detector.report.pressure", kpaStr, atmStr);

		List<Map.Entry<String, Double>> sorted = new ArrayList<Map.Entry<String, Double>>(entries.entrySet());
		Collections.sort(sorted, new Comparator<Map.Entry<String, Double>>() {
			@Override
			public int compare(Map.Entry<String, Double> a, Map.Entry<String, Double> b) {
				double va = a.getValue() != null ? a.getValue().doubleValue() : 0.0D;
				double vb = b.getValue() != null ? b.getValue().doubleValue() : 0.0D;
				return Double.compare(vb, va);
			}
		});
		for(int i = 0; i < sorted.size(); i++) {
			Map.Entry<String, Double> e = sorted.get(i);
			double atm = e.getValue() != null ? e.getValue().doubleValue() : 0.0D;
			if(atm <= 0.00005D) continue;
			float pct = (float) ((atm / totalAtm) * 100.0D);
			if(pct < 0.05F) continue;
			float gasKpa = (float) (atm * EuropaRoomAtmosphere.STD_ATM_KPA);
			FluidType ft = Fluids.fromName(e.getKey());
			String nameKey;
			EnumChatFormatting col = EnumChatFormatting.GOLD;
			if(ft == Fluids.OXYGEN) {
				nameKey = "mnga.europa.fluid.oxygen";
				col = EnumChatFormatting.AQUA;
			} else if(EuropaRoomAtmosphere.isRawEelooAirFluid(ft)) {
				nameKey = "mnga.europa.fluid.eeloo_raw";
				col = EnumChatFormatting.DARK_GREEN;
			} else if(ft != null && ft != Fluids.NONE) {
				nameKey = ft.getConditionalName();
				if(ft == Fluids.CARBONDIOXIDE) col = EnumChatFormatting.GRAY;
				else if(ft == Fluids.STEAM) col = EnumChatFormatting.WHITE;
				else if(ft == Fluids.SMOKE) col = EnumChatFormatting.DARK_GRAY;
				else if(EuropaRoomAtmosphere.isBreathableAirMixFluid(ft)) col = EnumChatFormatting.AQUA;
				else if(EuropaRoomAtmosphere.isToxicGas(ft)) col = EnumChatFormatting.LIGHT_PURPLE;
				else if(EuropaRoomAtmosphere.isCorrosiveGas(ft)) col = EnumChatFormatting.GREEN;
			} else {
				nameKey = e.getKey();
			}
			sendFluidEntryKpaOnly(player, col, nameKey, pct, gasKpa);
		}
	}

	private static void sendFluidEntryWithKpa(EntityPlayer player, EnumChatFormatting color, String fluidLangKey, float pct, float kpa, float mb) {
		ChatComponentText line = new ChatComponentText("  - ");
		line.getChatStyle().setColor(EnumChatFormatting.DARK_GRAY);
		ChatComponentTranslation nameComp = new ChatComponentTranslation(fluidLangKey);
		nameComp.getChatStyle().setColor(color);
		String fmt = (kpa > 0.0F && kpa < 1.0F) ? ": %.2f%% (%.2f kPa / %.0f mB)" : ": %.1f%% (%.1f kPa / %.0f mB)";
		ChatComponentText valComp = new ChatComponentText(String.format(Locale.US, fmt,
				Float.valueOf(pct), Float.valueOf(kpa), Float.valueOf(mb)));
		valComp.getChatStyle().setColor(EnumChatFormatting.RESET);
		line.appendSibling(nameComp);
		line.appendSibling(valComp);
		player.addChatComponentMessage(line);
	}

	private static void sendFluidEntryKpaOnly(EntityPlayer player, EnumChatFormatting color, String fluidLangKey, float pct, float kpa) {
		ChatComponentText line = new ChatComponentText("  - ");
		line.getChatStyle().setColor(EnumChatFormatting.DARK_GRAY);
		ChatComponentTranslation nameComp = new ChatComponentTranslation(fluidLangKey);
		nameComp.getChatStyle().setColor(color);
		ChatComponentText valComp = new ChatComponentText(String.format(Locale.US, ": %.1f%% (%.1f kPa)",
				Float.valueOf(pct), Float.valueOf(kpa)));
		valComp.getChatStyle().setColor(EnumChatFormatting.RESET);
		line.appendSibling(nameComp);
		line.appendSibling(valComp);
		player.addChatComponentMessage(line);
	}

	private static void sendLine(EntityPlayer player, EnumChatFormatting color, String key, Object... args) {
		ChatComponentTranslation msg = new ChatComponentTranslation(key, args);
		msg.getChatStyle().setColor(color);
		player.addChatComponentMessage(msg);
	}

	@Override
	@SideOnly(Side.CLIENT)
	@SuppressWarnings({ "rawtypes", "unchecked" })
	public void addInformation(ItemStack stack, EntityPlayer player, List list, boolean ext) {
		list.add(EnumChatFormatting.GRAY + StatCollector.translateToLocal("item.atmosphere_detector.desc1"));
		list.add(EnumChatFormatting.AQUA + StatCollector.translateToLocal("item.atmosphere_detector.desc2"));
	}
}
