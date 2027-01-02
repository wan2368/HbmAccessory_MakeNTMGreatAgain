package com.makentmgreatagain.hook;

import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.WeakHashMap;

import com.hbm.blocks.BlockDummyable;
import com.hbm.inventory.fluid.trait.FT_Combustible;
import com.hbm.inventory.fluid.trait.FT_Combustible.FuelGrade;
import com.hbm.inventory.fluid.trait.FT_Flammable;
import com.hbm.items.ModItems;
import com.hbm.module.machine.ModuleMachineBase;
import com.hbm.saveddata.satellites.SatelliteBase;
import com.hbm.tileentity.TileEntityMachineBase;
import com.hbm.tileentity.bomb.TileEntityLaunchPadBase;
import com.hbm.tileentity.machine.TileEntityCondenser;
import com.hbm.tileentity.machine.TileEntityDiFurnace;
import com.hbm.tileentity.machine.TileEntityElectrolyser;
import com.hbm.tileentity.machine.TileEntityFireboxBase;
import com.hbm.tileentity.machine.TileEntityFurnaceBrick;
import com.hbm.tileentity.machine.TileEntityFurnaceIron;
import com.hbm.tileentity.machine.TileEntityHeaterOilburner;
import com.hbm.tileentity.machine.TileEntityLaunchpadSoyuz;
import com.hbm.tileentity.machine.TileEntityMachineArcWelder;
import com.hbm.tileentity.machine.TileEntityMachineAssemblyFactory;
import com.hbm.tileentity.machine.TileEntityMachineAssemblyMachine;
import com.hbm.tileentity.machine.TileEntityMachineBlastFurnace;
import com.hbm.tileentity.machine.TileEntityMachineCentrifuge;
import com.hbm.tileentity.machine.TileEntityMachineChemicalFactory;
import com.hbm.tileentity.machine.TileEntityMachineChemicalPlant;
import com.hbm.tileentity.machine.TileEntityMachineCombustionEngine;
import com.hbm.tileentity.machine.TileEntityMachineCrystallizer;
import com.hbm.tileentity.machine.TileEntityMachineDiesel;
import com.hbm.tileentity.machine.TileEntityMachineGasCent;
import com.hbm.tileentity.machine.TileEntityMachineIntake;
import com.hbm.tileentity.machine.TileEntityMachineMixer;
import com.hbm.tileentity.machine.TileEntityMachinePUREX;
import com.hbm.tileentity.machine.TileEntityMachinePrecAss;
import com.hbm.tileentity.machine.TileEntityMachineRadarNT;
import com.hbm.tileentity.machine.TileEntityMachineRotaryFurnace;
import com.hbm.tileentity.machine.TileEntityMachineSatDock;
import com.hbm.tileentity.machine.TileEntityMachineSatLink;
import com.hbm.tileentity.machine.TileEntityMachineSolderingStation;
import com.hbm.tileentity.machine.TileEntityMachineSuperComputer;
import com.hbm.tileentity.machine.TileEntityMachineTrackingRadar;
import com.hbm.tileentity.machine.TileEntityMachineTurbineGas;
import com.hbm.tileentity.machine.TileEntityMachineTurbofan;
import com.hbm.tileentity.machine.TileEntityMachineWoodBurner;
import com.hbm.tileentity.machine.TileEntitySolarBoiler;
import com.hbm.tileentity.machine.TileEntitySolarMirror;
import com.hbm.tileentity.machine.TileEntitySoyuzLauncher;
import com.hbm.tileentity.machine.TileEntityTowerLarge;
import com.hbm.tileentity.machine.TileEntityTowerSmall;
import com.hbm.tileentity.machine.oil.TileEntityMachineGasFlare;
import com.hbm.tileentity.network.TileEntityDroneCrate;
import com.hbm.tileentity.network.TileEntityDroneDock;
import com.makentmgreatagain.europa.EuropaCleanRoomManager;
import com.makentmgreatagain.europa.EuropaLostMode;
import com.makentmgreatagain.europa.EuropaRoomAtmosphere;
import com.makentmgreatagain.europa.EuropaSpaceCompat;
import com.makentmgreatagain.europa.EuropaStormManager;
import com.makentmgreatagain.tileentity.TileEntityAdvancedAutocrafter;
import com.makentmgreatagain.tileentity.TileEntityElectrolyzerReborn;
import com.makentmgreatagain.tileentity.TileEntityHybridCatalyticFractionTower;
import com.makentmgreatagain.tileentity.TileEntityIndustrialBrewer;
import com.makentmgreatagain.tileentity.TileEntityIndustrialFermenter;
import com.makentmgreatagain.tileentity.TileEntityIndustrialGasTurbine;
import com.makentmgreatagain.tileentity.TileEntityLargeCatalyticChemicalFactory;
import com.makentmgreatagain.tileentity.TileEntityLargeCentrifuge;
import com.makentmgreatagain.tileentity.TileEntityLargeThermalPowerStation;
import com.makentmgreatagain.tileentity.TileEntitySelectiveIntake;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import net.minecraft.block.Block;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.tileentity.TileEntityFurnace;
import net.minecraft.util.ChatComponentTranslation;
import net.minecraft.util.EnumChatFormatting;
import net.minecraft.util.StatCollector;
import net.minecraft.world.World;
import net.minecraftforge.common.util.ForgeDirection;

/**
 * 欧罗巴维度机器准入与环境限制统一 Hook：
 * <ol>
 *   <li><b>冷却塔全局禁用</b>：辅助冷却塔（{@link TileEntityTowerSmall}）与大型冷却塔（{@link TileEntityTowerLarge}）在欧罗巴室内外均拒行；</li>
 *   <li><b>精密与化工类机器</b>：仅限达标正压洁净室内运行，室外或未达标室内直接拒行并提示原因（不破坏机器本体）；</li>
 *   <li><b>燃烧类设备（对齐 HBM Space 航天版）</b>：室外无游离氧拒行；移入达标正压洁净室后可正常燃烧，并按机组规模消耗 200–1000 mB/s 室内氧气、产出等量二氧化碳。</li>
 * </ol>
 */
public final class EuropaMachineEnvHook {

	/** 是否运行在自带 TileEntityMachineBase.breatheAir 的 HBM Space 航天版上（用于避免原版燃烧 Hook 与航天版双扣氧）。 */
	public static final boolean HAS_SPACE_BREATHE_AIR;

	static {
		boolean found = false;
		try {
			TileEntityMachineBase.class.getDeclaredMethod("breatheAir",
					World.class, int.class, int.class, int.class, int.class);
			found = true;
		} catch(Throwable ignored) {}
		HAS_SPACE_BREATHE_AIR = found;
	}

	private static final Map<UUID, Long> INTERACT_HINT_COOLDOWN = new HashMap<UUID, Long>();
	/** 按 TE 实例记录上次扣氧的世界 tick，防止同一 tick 内多次调用 breatheAir 造成双倍扣氧。 */
	private static final Map<TileEntity, Long> LAST_BURN_O2_TICK =
			Collections.synchronizedMap(new WeakHashMap<TileEntity, Long>());
	/** 暂存原版火箱（加热炉/燃烧室）因缺氧窒息前的 burnHeat，待氧气恢复时无损恢复产热速率。 */
	private static final Map<TileEntityFireboxBase, Integer> SAVED_FIREBOX_HEAT =
			Collections.synchronizedMap(new WeakHashMap<TileEntityFireboxBase, Integer>());

	private EuropaMachineEnvHook() {}

	/** 停服/切换存档时清空交互提示冷却与燃烧扣氧时间缓存，避免切到低 worldTime 存档后长期静默。 */
	public static void clearAllServerState() {
		INTERACT_HINT_COOLDOWN.clear();
		LAST_BURN_O2_TICK.clear();
		SAVED_FIREBOX_HEAT.clear();
	}

	public static void clearPlayer(UUID uid) {
		if(uid != null) INTERACT_HINT_COOLDOWN.remove(uid);
	}

	// ---- 1. 冷却塔全局禁用 ----

	/** 由 ASM 注入 {@link TileEntityCondenser#extraCondition(int)}：欧罗巴与落日七号内禁用辅助/大型冷却塔；落日七号中 ≥150°C 过热停机所有冷凝器/冷却塔。 */
	public static boolean isBlockedCoolingTower(TileEntity te) {
		if(te == null || te.getWorldObj() == null) return false;
		if(com.makentmgreatagain.corebound.CoreboundMode.isServerSaveActive()
				&& com.makentmgreatagain.corebound.CoreboundThermalEngine.isMachineOverheatPaused(te)) {
			return true;
		}
		if(!isAnoxicWorld(te.getWorldObj())) return false;
		return (te instanceof TileEntityTowerSmall) || (te instanceof TileEntityTowerLarge);
	}

	/** 由 ASM 注入 {@code MachineTowerSmall.printHook} / {@code MachineTowerLarge.printHook}：在冷却塔准星 HUD 追加禁用原因。 */
	@SideOnly(Side.CLIENT)
	public static void appendCoolingTowerOverlay(World world, List<String> lines) {
		if(world == null || lines == null) return;
		if(EuropaLostMode.isEuropaWorld(world)) {
			lines.add(EnumChatFormatting.RED + StatCollector.translateToLocal("mnga.europa.machine.cooling_tower_hud1"));
			lines.add(EnumChatFormatting.GOLD + StatCollector.translateToLocal("mnga.europa.machine.cooling_tower_hud2"));
		} else if(com.makentmgreatagain.corebound.CoreboundMode.isCoreboundWorld(world)) {
			lines.add(EnumChatFormatting.RED + StatCollector.translateToLocal("mnga.corebound.machine.cooling_tower_hud1"));
			lines.add(EnumChatFormatting.GOLD + StatCollector.translateToLocal("mnga.corebound.machine.cooling_tower_hud2"));
		}
	}

	// ---- 2. 精密与化工类机器（仅限达标正压洁净室） ----

	public static boolean isPrecisionOrChemMachine(TileEntity te) {
		if(te == null) return false;
		return te instanceof TileEntityMachineAssemblyMachine
				|| te instanceof TileEntityMachineAssemblyFactory
				|| te instanceof TileEntityMachinePrecAss
				|| te instanceof TileEntityMachineChemicalPlant
				|| te instanceof TileEntityMachineChemicalFactory
				|| te instanceof TileEntityMachinePUREX
				|| te instanceof TileEntityMachineCentrifuge
				|| te instanceof TileEntityMachineGasCent
				|| te instanceof TileEntityMachineMixer
				|| te instanceof TileEntityMachineCrystallizer
				|| te instanceof TileEntityMachineSolderingStation
				|| te instanceof TileEntityMachineArcWelder
				|| te instanceof TileEntityElectrolyser
				|| te instanceof TileEntityMachineSuperComputer
				|| te instanceof TileEntityLargeCatalyticChemicalFactory
				|| te instanceof TileEntityLargeCentrifuge
				|| te instanceof TileEntityAdvancedAutocrafter
				|| te instanceof TileEntityElectrolyzerReborn
				|| te instanceof TileEntityHybridCatalyticFractionTower
				|| te instanceof TileEntityIndustrialFermenter
				|| te instanceof TileEntityIndustrialBrewer;
	}

	/** 检查精密/化工机器当前是否处于允许运行的环境（欧罗巴需达标洁净室；落日七号需未达到 ≥150°C 过热停机态）。 */
	public static boolean canOperatePrecisionOrChem(TileEntity te) {
		if(te == null || te.getWorldObj() == null || te.getWorldObj().isRemote) return true;
		World world = te.getWorldObj();
		if(com.makentmgreatagain.corebound.CoreboundMode.isServerSaveActive()
				&& com.makentmgreatagain.corebound.CoreboundThermalEngine.isMachineOverheatPaused(te)) {
			return false;
		}
		if(!EuropaLostMode.isEuropaWorld(world)) return true;
		EuropaRoomAtmosphere room = EuropaCleanRoomManager.getRoomAtmosphereAtColumn(world, te.xCoord, te.yCoord, te.zCoord, 1);
		if(room != null) {
			return room.isCompliantCleanRoom();
		}
		return com.makentmgreatagain.europa.EuropaSpaceCompat.isBreathableBySpaceModAt(world, te.xCoord, te.yCoord + 1, te.zCoord);
	}

	/** 由 ASM 注入 {@link ModuleMachineBase#canProcess}：统一门控装配机、装配工厂、化工厂、大型化工厂、精密装配机与 PUREX。 */
	public static boolean canModuleMachineProcess(ModuleMachineBase module) {
		if(module == null || !(module.battery instanceof TileEntity)) return true;
		TileEntity te = (TileEntity) module.battery;
		if(!isPrecisionOrChemMachine(te)) return true;
		return canOperatePrecisionOrChem(te);
	}

	// ---- 3. 燃烧类设备（对齐航天版，消耗室内 O2 产出等量 CO2） ----

	public static boolean isCombustionMachine(TileEntity te) {
		if(te == null) return false;
		if(te instanceof TileEntityDiFurnace
				|| te instanceof TileEntityFireboxBase
				|| te instanceof TileEntityFurnaceBrick
				|| te instanceof TileEntityFurnaceIron
				|| te instanceof TileEntityHeaterOilburner
				|| te instanceof TileEntityMachineBlastFurnace
				|| te instanceof TileEntityMachineCombustionEngine
				|| te instanceof TileEntityMachineDiesel
				|| te instanceof TileEntityMachineRotaryFurnace
				|| te instanceof TileEntityMachineTurbineGas
				|| te instanceof TileEntityMachineTurbofan
				|| te instanceof TileEntityMachineWoodBurner
				|| te instanceof TileEntityMachineGasFlare
				|| te instanceof TileEntityFurnace
				|| te instanceof TileEntityLargeThermalPowerStation
				|| te instanceof TileEntityIndustrialGasTurbine) {
			return true;
		}
		// 兼容航天版独有 TileEntityFurnaceSpace（无需编译期硬依赖）
		String simple = te.getClass().getSimpleName();
		return "TileEntityFurnaceSpace".equals(simple);
	}

	/** 按机组规模返回燃烧设备每秒消耗氧气量（140–650 mB/s，产出等量 CO2）：
	 *  保证 1–3 台常见燃烧炉（加热炉/燃烧室/高炉）能在洁净室中正常运行，但会持续掉氧并积累二氧化碳。 */
	public static float getCombustionO2PerSecond(TileEntity te) {
		if(te == null) return 180.0F;
		if(te instanceof TileEntityLargeThermalPowerStation) {
			return 650.0F * ((TileEntityLargeThermalPowerStation) te).heatPerTick()
					/ (float) TileEntityLargeThermalPowerStation.HEAT_PER_TICK;
		}
		if(te instanceof TileEntityIndustrialGasTurbine) {
			TileEntityIndustrialGasTurbine gt = (TileEntityIndustrialGasTurbine) te;
			double flowMb = gt.getCurrentCombustionFlowMb();
			// 550 mB/s 为 50% 基准流量（0.5 * BASE_MAX_FUEL_FLOW_MB），故 100% 基准流量 = 1100 mB/s
			return (float) (1100.0D * (flowMb / TileEntityIndustrialGasTurbine.BASE_MAX_FUEL_FLOW_MB));
		}
		if(te instanceof TileEntityMachineTurbineGas || te instanceof TileEntityMachineTurbofan) return 450.0F;
		if(te instanceof TileEntityMachineBlastFurnace || te instanceof TileEntityMachineCombustionEngine) {
			return 260.0F;
		}
		if(te instanceof TileEntityHeaterOilburner || te instanceof TileEntityMachineRotaryFurnace) {
			return 250.0F;
		}
		if(te instanceof TileEntityFireboxBase
				|| te instanceof TileEntityMachineDiesel
				|| te instanceof TileEntityMachineGasFlare) {
			return 240.0F;
		}
		return 140.0F; // 高炉（遗留）、火力发电机、砖砌炉、铁炉、原版熔炉等中小型燃烧炉
	}

	/** 全维度统一燃烧设备耗氧缩放系数（0.12× ≈ 1/8.3）：高炉 31.2 mB/s、燃烧室 28.8 mB/s、小熔炉 16.8 mB/s，
	 *  落日七号、欧罗巴及所有外星/地球密闭室完全统一数值，保持需氧与 CO2 积累约束。 */
	public static final float COMBUSTION_O2_SCALE = 0.12F;

	private static boolean isAnoxicWorld(World world) {
		return EuropaLostMode.isEuropaWorld(world)
				|| com.makentmgreatagain.corebound.CoreboundMode.isCoreboundWorld(world);
	}

	/**
	 * 航天版专用统一入口：由 ASM 注入 {@code TileEntityMachineBase.breatheAir(World, int, int, int, int)}。
	 * 返回值编码：{@code -1} = 交回航天版原逻辑；{@code 0} = 缺氧/高 CO2 拒行；{@code 1} = 达标密闭室准行并已扣氧产 CO2。
	 */
	public static int interceptSpaceBreatheAir(World world, int x, int y, int z, int amount) {
		if(world == null || world.provider == null) return -1;
		boolean isAnoxic = isAnoxicWorld(world);
		if(!isAnoxic && !EuropaSpaceCompat.isSpaceModLoaded()) return -1;
		if(world.isRemote) return isAnoxic ? 1 : -1;

		boolean hasRooms = EuropaCleanRoomManager.hasAnyRoomsInDimension(world.provider.dimensionId);
		EuropaRoomAtmosphere room = hasRooms ? findRoomAtMachine(world, x, y, z) : null;
		TileEntity te = null;
		boolean teLoaded = false;
		if(room == null) {
			if(!isAnoxic) {
				// 非无氧星球（含地球）：仅在机器实际燃烧耗氧时按 1 Hz 错峰探测是否处于严格密闭空间，
				// 受露天秒拒 + 8 秒 4×4×4 粗粒度负缓存 + 全局 2 BFS/tick 预算保护，非密闭/露天几乎零开销
				if(((world.getTotalWorldTime() + x + z) % 20L) == 0L) {
					te = world.blockExists(x, y, z) ? world.getTileEntity(x, y, z) : null;
					teLoaded = true;
					boolean activelyBurning = (amount > 0) || shouldSpaceZeroAmountConsumeO2(te);
					if(activelyBurning) {
						room = EuropaCleanRoomManager.tryActivateRoomForMachine(world, x, y, z, 3, 160L);
					}
				}
				if(room == null) return -1;
			} else {
				// 纯航天版原生空气泵房间（未放置本附属洗涤机）交回航天版原生 breatheAir 结算
				if(com.makentmgreatagain.europa.EuropaSpaceCompat.isBreathableBySpaceModAt(world, x, y + 1, z)) {
					return -1;
				}
				return 0;
			}
		}
		if(!room.isCompliantCleanRoom()) {
			return 0;
		}
		if(room.getO2Kpa() < EuropaRoomAtmosphere.O2_MILD_LOW_KPA
				|| room.getCO2Kpa() >= EuropaRoomAtmosphere.CO2_SEVERE_KPA
				|| room.getOxygenMb() < 5.0F) {
			return 0;
		}
		if(!teLoaded) {
			te = world.blockExists(x, y, z) ? world.getTileEntity(x, y, z) : null;
		}
		boolean shouldConsume = (amount > 0) || shouldSpaceZeroAmountConsumeO2(te);
		if(!shouldConsume) {
			return 1;
		}
		float perTick = (getCombustionO2PerSecond(te) * COMBUSTION_O2_SCALE * room.getCombustionO2Multiplier()) / 20.0F;
		if(te != null) {
			long now = world.getTotalWorldTime();
			Long prev = LAST_BURN_O2_TICK.get(te);
			if(prev != null && prev.longValue() == now) {
				return 1;
			}
			LAST_BURN_O2_TICK.put(te, Long.valueOf(now));
		}
		return room.consumeOxygenProduceCO2(perTick, true) ? 1 : 0;
	}

	/**
	 * 航天版中部分燃烧设备会固定传 {@code breatheAir(0)} 或每 5 tick 才传 1 次正值（其余 4 tick 传 0）；
	 * 此处区分「正在实际燃烧的 0 参数调用」与「待机/满热/点火预检的 0 参数调用」，避免少扣或空扣氧气。
	 */
	private static boolean shouldSpaceZeroAmountConsumeO2(TileEntity te) {
		if(te == null) return false;
		if(te instanceof TileEntityFireboxBase) {
			TileEntityFireboxBase fb = (TileEntityFireboxBase) te;
			return fb.burnTime > 0 && fb.heatEnergy < fb.getMaxHeat();
		}
		if(te instanceof TileEntityDiFurnace) {
			return ((TileEntityDiFurnace) te).canProcess();
		}
		if(te instanceof TileEntityFurnaceBrick) {
			return ((TileEntityFurnaceBrick) te).burnTime > 0;
		}
		if(te instanceof TileEntityFurnaceIron || te instanceof TileEntityMachineCombustionEngine) {
			// 航天版仅在 canSmelt() / 实际烧油分支内调用 breatheAir，每 5 tick 传正值、其余 4 tick 传 0
			return true;
		}
		if(te instanceof TileEntityMachineTurbineGas) {
			// startup() 阶段 state == -1 不耗氧；online 阶段 state == 1 低油门向下取整为 0 时仍正常耗氧
			return ((TileEntityMachineTurbineGas) te).state == 1;
		}
		return false;
	}

	/**
	 * 原版 HBM（无 breatheAir）燃烧机器布尔判定的返回值过滤：
	 * 仅在原方法已确认「具备原料/燃料/空间可运行（返回 true）」后才进行需氧门控与扣氧，彻底杜绝空机待机偷耗室内氧气。
	 */
	public static boolean filterBaseCombustionReturn(TileEntity te, boolean originalResult) {
		if(!originalResult || HAS_SPACE_BREATHE_AIR) return originalResult;
		if(te instanceof TileEntityFurnaceBrick) {
			return consumeCombustionOxygen(te, ((TileEntityFurnaceBrick) te).burnTime > 0);
		}
		if(te instanceof TileEntityMachineTurbineGas) {
			TileEntityMachineTurbineGas tg = (TileEntityMachineTurbineGas) te;
			if(tg.state == 0) return true;
			boolean running = (tg.state == 1 && tg.tanks != null && tg.tanks.length >= 2
					&& tg.tanks[0].getFill() > 0 && tg.tanks[1].getFill() > 0);
			return consumeCombustionOxygen(te, running);
		}
		return consumeCombustionOxygen(te, true);
	}

	/**
	 * 原版 HBM（无 breatheAir）燃烧机器统一门控与扣氧入口（航天版运行时自动跳过，防止与 breatheAir 双扣氧）。
	 * @param consumeNow 本 tick 是否实际处于燃烧耗氧状态（为 false 时仅校验是否可点火）
	 */
	public static boolean checkBaseHbmCombustion(TileEntity te, boolean consumeNow) {
		if(HAS_SPACE_BREATHE_AIR) return true;
		if(te instanceof TileEntityMachineDiesel) {
			TileEntityMachineDiesel d = (TileEntityMachineDiesel) te;
			if(!d.isOn || d.tank == null || d.tank.getFill() <= 0 || !d.hasAcceptableFuel()
					|| (d.getWorldObj() != null && d.getWorldObj().isBlockIndirectlyGettingPowered(d.xCoord, d.yCoord, d.zCoord))) {
				return true;
			}
		}
		return consumeCombustionOxygen(te, consumeNow);
	}

	/** 供原版 HBM ASM 过滤燃烧机器布尔开关字段（如 isOn / doesBurn），仅在实际烧燃料时扣氧，避免空箱/满热/红石停机时白扣氧气。 */
	public static boolean filterBaseCombustionFlag(TileEntity te, boolean flag) {
		if(!flag || HAS_SPACE_BREATHE_AIR) return flag;
		if(te == null || te.getWorldObj() == null || te.getWorldObj().isRemote) return flag;
		if(!isAnoxicWorld(te.getWorldObj())) return flag;

		boolean consumeNow = true;
		if(te instanceof TileEntityHeaterOilburner) {
			TileEntityHeaterOilburner ob = (TileEntityHeaterOilburner) te;
			consumeNow = ob.heatEnergy < ob.maxHeatEnergy
					&& ob.tank != null && ob.tank.getFill() > 0
					&& ob.tank.getTankType() != null
					&& ob.tank.getTankType().hasTrait(FT_Flammable.class);
		} else if(te instanceof TileEntityMachineCombustionEngine) {
			TileEntityMachineCombustionEngine ce = (TileEntityMachineCombustionEngine) te;
			int fill = (ce.tank != null ? ce.tank.getFill() * 10 : 0) + ce.tenth;
			consumeNow = ce.setting > 0 && fill > 0
					&& ce.slots != null && ce.slots.length > 2 && ce.slots[2] != null
					&& ce.slots[2].getItem() == ModItems.piston_set
					&& ce.tank.getTankType() != null
					&& ce.tank.getTankType().hasTrait(FT_Combustible.class);
		} else if(te instanceof TileEntityMachineWoodBurner) {
			TileEntityMachineWoodBurner wb = (TileEntityMachineWoodBurner) te;
			if(!wb.liquidBurn) {
				consumeNow = wb.burnTime > 0 && wb.power < TileEntityMachineWoodBurner.maxPower;
			} else {
				consumeNow = wb.power < TileEntityMachineWoodBurner.maxPower
						&& wb.tank != null && wb.tank.getFill() > 0
						&& wb.tank.getTankType() != null
						&& wb.tank.getTankType().hasTrait(FT_Flammable.class);
			}
		} else if(te instanceof TileEntityMachineGasFlare) {
			TileEntityMachineGasFlare gf = (TileEntityMachineGasFlare) te;
			consumeNow = gf.isOn && !gf.tilted
					&& gf.tank != null && gf.tank.getFill() > 0
					&& gf.tank.getTankType() != null
					&& gf.tank.getTankType().hasTrait(FT_Flammable.class);
		}
		return consumeCombustionOxygen(te, consumeNow);
	}

	/** 供原版 HBM ASM 过滤涡扇发动机（TileEntityMachineTurbofan）的燃烧量 amountToBurn。 */
	public static int filterBaseTurbofanBurn(TileEntity te, int amountToBurn) {
		if(amountToBurn <= 0 || HAS_SPACE_BREATHE_AIR) return amountToBurn;
		if(te instanceof TileEntityMachineTurbofan) {
			TileEntityMachineTurbofan tf = (TileEntityMachineTurbofan) te;
			if(tf.tank == null || tf.tank.getTankType() == null
					|| !tf.tank.getTankType().hasTrait(FT_Combustible.class)
					|| tf.tank.getTankType().getTrait(FT_Combustible.class).getGrade() != FuelGrade.AERO) {
				return amountToBurn;
			}
			World w = tf.getWorldObj();
			if(w != null && !w.isRemote) {
				ForgeDirection dir = ForgeDirection.getOrientation(tf.getBlockMetadata() - 10).getRotation(ForgeDirection.UP);
				ForgeDirection rot = dir.getRotation(ForgeDirection.DOWN);
				int[][] con = new int[][] {
					{ tf.xCoord + rot.offsetX, tf.yCoord, tf.zCoord + rot.offsetZ },
					{ tf.xCoord + rot.offsetX - dir.offsetX, tf.yCoord, tf.zCoord + rot.offsetZ - dir.offsetZ },
					{ tf.xCoord - rot.offsetX, tf.yCoord, tf.zCoord - rot.offsetZ },
					{ tf.xCoord - rot.offsetX - dir.offsetX, tf.yCoord, tf.zCoord - rot.offsetZ - dir.offsetZ }
				};
				for(int i = 0; i < con.length; i++) {
					if(w.blockExists(con[i][0], con[i][1], con[i][2])
							&& w.isBlockIndirectlyGettingPowered(con[i][0], con[i][1], con[i][2])) {
						return amountToBurn;
					}
				}
			}
		}
		return consumeCombustionOxygen(te, true) ? amountToBurn : 0;
	}

	/** 供原版 HBM ASM 过滤火箱/火力发电机燃料点火时长（未在达标洁净室或无氧时拒绝消耗新燃料）。 */
	public static int filterBaseFuelIgniteTime(TileEntity te, int burnTime) {
		if(burnTime <= 0 || HAS_SPACE_BREATHE_AIR) return burnTime;
		return consumeCombustionOxygen(te, false) ? burnTime : 0;
	}

	/**
	 * 供原版 HBM ASM 过滤火箱（燃烧室/加热炉 {@link TileEntityFireboxBase}）运行状态：
	 * <ul>
	 *   <li>满热保温（{@code heatEnergy >= getMaxHeat()}）时不消耗氧气；</li>
	 *   <li>实际燃烧产热时消耗氧气，若缺氧/高 CO2 则熄火冷却、退还当 tick 燃烧时长并暂存 {@code burnHeat} 以便氧气恢复后续烧。</li>
	 * </ul>
	 */
	public static boolean filterBaseFireboxWasOn(TileEntityFireboxBase te, boolean wasOn) {
		if(!wasOn || HAS_SPACE_BREATHE_AIR || te == null || te.getWorldObj() == null || te.getWorldObj().isRemote) {
			return wasOn;
		}
		if(!isAnoxicWorld(te.getWorldObj())) {
			return wasOn;
		}
		boolean activelyBurning = te.heatEnergy < te.getMaxHeat();
		if(consumeCombustionOxygen(te, activelyBurning)) {
			if(te.burnHeat <= 0 && te.burnTime > 0) {
				Integer saved = SAVED_FIREBOX_HEAT.remove(te);
				te.burnHeat = (saved != null && saved.intValue() > 0)
						? saved.intValue()
						: Math.max(100, te.getBaseHeat());
			} else {
				SAVED_FIREBOX_HEAT.remove(te);
			}
			return true;
		}
		if(te.burnHeat > 0) {
			SAVED_FIREBOX_HEAT.put(te, Integer.valueOf(te.burnHeat));
		}
		if(activelyBurning && te.burnTime >= 0 && te.burnTime < te.maxBurnTime) {
			te.burnTime++;
		}
		te.wasOn = false;
		return false;
	}

	/**
	 * 原版熔炉及航天版 {@code TileEntityFurnaceSpace} 的 {@code canSmelt()} 返回值过滤：
	 * 岩浆桶免氧；仅在具备可烧配方且处于燃烧态（{@code furnaceBurnTime > 0}）时持续耗氧，点火前仅做需氧门控。
	 */
	public static boolean filterVanillaFurnaceCanSmelt(TileEntityFurnace furnace, boolean canSmelt) {
		if(!canSmelt) return false;
		if(furnace == null || furnace.getWorldObj() == null || furnace.getWorldObj().isRemote) return true;
		World world = furnace.getWorldObj();
		boolean isAnoxic = isAnoxicWorld(world);
		if(!isAnoxic && !EuropaSpaceCompat.isSpaceModLoaded()) {
			return true;
		}
		ItemStack fuel = furnace.getStackInSlot(1);
		if(fuel != null && fuel.getItem() == Items.lava_bucket) return true;
		if(furnace.currentItemBurnTime == 20000 && (fuel == null || fuel.getItem() == Items.bucket)) return true;
		boolean burningNow = furnace.furnaceBurnTime > 0;
		return consumeCombustionOxygen(furnace, burningNow);
	}

	/** 供附属自有燃烧机器（大型火力发电站、工业燃气轮机）及原版燃烧 Hook 统一调用的耗氧/产 CO2 接口。 */
	public static boolean consumeCombustionOxygen(TileEntity te, boolean consumeNow) {
		if(te == null || te.getWorldObj() == null || te.getWorldObj().isRemote) return true;
		World world = te.getWorldObj();
		boolean isAnoxic = isAnoxicWorld(world);
		if(!isAnoxic && (!EuropaSpaceCompat.isSpaceModLoaded() || world.provider == null)) {
			return true;
		}

		boolean hasRooms = world.provider != null && EuropaCleanRoomManager.hasAnyRoomsInDimension(world.provider.dimensionId);
		EuropaRoomAtmosphere room = hasRooms ? findRoomAtMachine(world, te.xCoord, te.yCoord, te.zCoord) : null;
		if(room == null) {
			if(!isAnoxic) {
				if(consumeNow && ((world.getTotalWorldTime() + te.xCoord + te.zCoord) % 20L) == 0L) {
					room = EuropaCleanRoomManager.tryActivateRoomForMachine(world, te.xCoord, te.yCoord, te.zCoord, 3, 160L);
				}
				if(room == null) return true;
			} else {
				// 纯航天版原生空气泵房间（未放置本附属洗涤机）兼容放行
				return com.makentmgreatagain.europa.EuropaSpaceCompat.isBreathableBySpaceModAt(world, te.xCoord, te.yCoord + 1, te.zCoord);
			}
		}
		if(!room.isCompliantCleanRoom()) {
			return false;
		}
		if(room.getO2Kpa() < EuropaRoomAtmosphere.O2_MILD_LOW_KPA
				|| room.getCO2Kpa() >= EuropaRoomAtmosphere.CO2_SEVERE_KPA
				|| room.getOxygenMb() < 5.0F) {
			return false;
		}
		if(!consumeNow) {
			return true;
		}
		long now = world.getTotalWorldTime();
		Long prev = LAST_BURN_O2_TICK.get(te);
		if(prev != null && prev.longValue() == now) {
			return true;
		}
		LAST_BURN_O2_TICK.put(te, Long.valueOf(now));
		float perTick = (getCombustionO2PerSecond(te) * COMBUSTION_O2_SCALE * room.getCombustionO2Multiplier()) / 20.0F;
		return room.consumeOxygenProduceCO2(perTick, true);
	}

	private static EuropaRoomAtmosphere findRoomAtMachine(World world, int x, int y, int z) {
		return EuropaCleanRoomManager.getRoomAtmosphereAtColumn(world, x, y, z, 2);
	}

	// ---- 4. 欧罗巴强风酸雾暴设备运行限制（A 发射/起降、B 光学/戴森云、C 雷达/卫星/无人机、D 室外进气/液化效率 -75%） ----

	/** 服务端判定指定世界是否正处于欧罗巴强风暴爆发期。 */
	public static boolean isEuropaStormActive(World world) {
		return world != null && !world.isRemote
				&& EuropaLostMode.isEuropaWorld(world)
				&& EuropaStormManager.isStormActive(world);
	}

	/** 服务端判定指定机器所在欧罗巴维度是否正处于强风暴爆发期。 */
	public static boolean isEuropaStormActiveAt(TileEntity te) {
		return te != null && isEuropaStormActive(te.getWorldObj());
	}

	/** 服务端判定指定机器是否暴露于欧罗巴室外强风暴中（处于达标正压洁净室或航天版密闭供气室内返回 false）。 */
	public static boolean isExposedToOutdoorEuropaStorm(TileEntity te) {
		if(te == null || !isEuropaStormActive(te.getWorldObj())) return false;
		World world = te.getWorldObj();
		EuropaRoomAtmosphere room = EuropaCleanRoomManager.getRoomAtmosphereAtColumn(world, te.xCoord, te.yCoord, te.zCoord, 1);
		if(room != null && room.isCompliantCleanRoom()) {
			return false;
		}
		if(room == null && EuropaSpaceCompat.isBreathableBySpaceModAt(world, te.xCoord, te.yCoord + 1, te.zCoord)) {
			return false;
		}
		return true;
	}

	/** A 类：暴风期禁止导弹/火箭/联盟号/大气采集火箭发射。 */
	public static boolean isStormBlockedLaunch(TileEntity te) {
		return isEuropaStormActiveAt(te);
	}

	/** A 类（航天版火箭发射台）：暴风期拦截发射并向触发玩家输出清晰原因（不消耗燃料与火箭）。 */
	public static boolean blockRocketLaunchWithMsg(TileEntity te, EntityPlayer player) {
		if(!isEuropaStormActiveAt(te)) return false;
		if(player != null) {
			sendRateLimitedMsg(player, "mnga.europa.machine.storm_launch_blocked", EnumChatFormatting.RED);
		}
		return true;
	}

	/** A 类（航天版火箭发射台 GUI 问题列表）：双端安全在暴风期追加红色停飞提示。 */
	@SuppressWarnings({ "rawtypes", "unchecked" })
	public static void appendRocketStormIssue(TileEntity te, List issues) {
		if(te == null || issues == null) return;
		World world = te.getWorldObj();
		if(EuropaStormManager.isStormActiveEitherSide(world)) {
			issues.add(EnumChatFormatting.RED + StatCollector.translateToLocal("mnga.europa.machine.storm_launch_hud"));
		}
	}

	/** A 类（航天版火箭运输平台）：出发端或到达端任一侧处于欧罗巴暴风期时暂停自动发车。 */
	public static boolean isStormBlockedTransporter(TileEntity self, TileEntity linked) {
		return isEuropaStormActiveAt(self) || isEuropaStormActiveAt(linked);
	}

	/** A 类（卫星卸货平台）：暴风期屏蔽卫星补给舱空投请求。 */
	public static SatelliteBase filterSatDockTarget(TileEntity te, SatelliteBase sat) {
		if(sat == null) return null;
		return isEuropaStormActiveAt(te) ? null : sat;
	}

	/** A/B/C 通用布尔过滤：暴风期将运行/连接/接收开关强制置 false（零分支 ASM，兼容所有类版本）。 */
	public static boolean filterStormBoolean(TileEntity te, boolean value) {
		if(!value) return false;
		return !isEuropaStormActiveAt(te);
	}

	/** B 类（定日镜 → 太阳能锅炉）：暴风期浓密酸雾遮天，太阳聚光热量归零。 */
	public static int filterSolarMirrorHeat(TileEntity te, int sun) {
		if(sun <= 0) return sun;
		return isEuropaStormActiveAt(te) ? 0 : sun;
	}

	/** C 类（雷达 / 大型雷达）：暴风期强静电噪直接置入原生 jammed 干扰态，清空雷达目标并暂停炮塔雷达引导。 */
	public static boolean tryStormJamRadar(TileEntity te) {
		if(!isEuropaStormActiveAt(te)) return false;
		if(te instanceof TileEntityMachineRadarNT) {
			TileEntityMachineRadarNT radar = (TileEntityMachineRadarNT) te;
			radar.entries.clear();
			if(radar.yCoord >= TileEntityMachineRadarNT.radarAltitude) {
				if(radar.power >= TileEntityMachineRadarNT.consumption) {
					radar.power -= TileEntityMachineRadarNT.consumption;
					radar.jammed = true;
				} else {
					radar.power = 0L;
				}
			}
			return true;
		}
		return false;
	}

	/** C 类（卫星追踪雷达）：暴风期临时视为待机态（不改原 mode、不白耗 1M HE/t、不推进搜星）。 */
	public static int filterTrackingRadarMode(TileEntity te, int mode) {
		if(mode < 0) return mode;
		return isEuropaStormActiveAt(te) ? -1 : mode;
	}

	/** C 类（卫星地面站）：暴风期拦截 tx/txrx 卫星指令下发，保留本地 setfreq。 */
	public static boolean isSatLinkTxBlocked(TileEntity te, String fnName) {
		if(!isEuropaStormActiveAt(te) || fnName == null) return false;
		return fnName.endsWith("tx") || fnName.endsWith("txrx");
	}

	/** C 类（航天版行星雷达 / 行星雷达远程访问控制台）：暴风期禁止扫描星体与写入着陆坐标。 */
	public static boolean blockStardarControlWithMsg(TileEntity te, EntityPlayer player) {
		if(!isEuropaStormActiveAt(te)) return false;
		if(player != null) {
			sendRateLimitedMsg(player, "mnga.europa.machine.storm_comms_blocked", EnumChatFormatting.RED);
		}
		return true;
	}

	/** C 类（运输无人机坞）：仅在暴露于室外暴风时暂停调度无人机（正压洁净室内不受影响）。 */
	public static int filterDroneCrateNextY(TileEntity te, int nextY) {
		if(nextY == -1) return -1;
		return isExposedToOutdoorEuropaStorm(te) ? -1 : nextY;
	}

	/** D 类（原版/航天版进气口）：室外暴风期每 tick 最大充气增量降至 25%（效率降低 75%）。 */
	public static int filterMachineIntakeFill(int targetFill, TileEntity te) {
		if(!(te instanceof TileEntityMachineIntake) || !isExposedToOutdoorEuropaStorm(te)) {
			return targetFill;
		}
		TileEntityMachineIntake intake = (TileEntityMachineIntake) te;
		if(intake.compair == null) return targetFill;
		int cur = intake.compair.getFill();
		int delta = targetFill - cur;
		if(delta <= 0) return targetFill;
		int maxPerTick = Math.max(1, intake.compair.getMaxFill() / 4);
		return cur + Math.min(delta, maxPerTick);
	}

	/** D 类（航天版大气压缩机）：室外暴风期每 4 tick 仅执行 1 次抽取（效率降低 75%，客户端风扇不受影响）。 */
	public static boolean filterAtmoCompressorHasPower(TileEntity te, boolean hasPower) {
		if(!hasPower || !isExposedToOutdoorEuropaStorm(te)) return hasPower;
		World w = te.getWorldObj();
		return ((w.getTotalWorldTime() + te.xCoord + te.zCoord) & 3L) == 0L;
	}

	/** D 类（航天版大气液化塔）：室外暴风期单 tick 液化转化量降至 25%（效率降低 75%，不浪费原料气）。 */
	public static int filterAtmoTowerConvert(TileEntity te, int convert) {
		if(convert <= 0 || te == null) return convert;
		if(!"com.hbm.tileentity.machine.TileEntityAtmoTower".equals(te.getClass().getName())) return convert;
		if(!isExposedToOutdoorEuropaStorm(te)) return convert;
		int reduced = convert / 4;
		if(reduced <= 0) {
			World w = te.getWorldObj();
			reduced = (((w.getTotalWorldTime() + te.xCoord + te.zCoord) & 3L) == 0L) ? 1 : 0;
		}
		return reduced;
	}

	// ---- 5. 玩家右键受限机器时的清晰原因提示（绝不破坏机器本体，也不阻止打开 GUI 取物） ----

	public static void notifyPlayerOnBlockInteract(World world, int x, int y, int z, EntityPlayer player) {
		if(world == null || world.isRemote || player == null || !EuropaLostMode.isEuropaWorld(world)) return;

		int cx = x, cy = y, cz = z;
		Block block = world.getBlock(x, y, z);
		if(block instanceof BlockDummyable) {
			int[] core = ((BlockDummyable) block).findCore(world, x, y, z);
			if(core != null) {
				cx = core[0];
				cy = core[1];
				cz = core[2];
			}
		}
		TileEntity te = world.getTileEntity(cx, cy, cz);
		if(te == null) return;

		if(isBlockedCoolingTower(te)) {
			sendRateLimitedMsg(player, "mnga.europa.machine.cooling_tower_blocked", EnumChatFormatting.RED);
			return;
		}
		if(isPrecisionOrChemMachine(te) && !canOperatePrecisionOrChem(te)) {
			sendRateLimitedMsg(player, "mnga.europa.machine.cleanroom_required", EnumChatFormatting.GOLD);
			return;
		}
		if(isCombustionMachine(te)) {
			EuropaRoomAtmosphere room = findRoomAtMachine(world, te.xCoord, te.yCoord, te.zCoord);
			if(room == null || !room.isCompliantCleanRoom()) {
				sendRateLimitedMsg(player, "mnga.europa.machine.combustion_outdoor", EnumChatFormatting.GOLD);
			} else if(room.getCO2Kpa() >= EuropaRoomAtmosphere.CO2_SEVERE_KPA) {
				sendRateLimitedMsg(player, "mnga.europa.machine.combustion_high_co2", EnumChatFormatting.RED);
			} else if(room.getO2Kpa() < EuropaRoomAtmosphere.O2_MILD_LOW_KPA) {
				sendRateLimitedMsg(player, "mnga.europa.machine.combustion_low_o2", EnumChatFormatting.RED);
			}
			return;
		}

		if(EuropaStormManager.isStormActive(world)) {
			String cls = te.getClass().getName();
			if(te instanceof TileEntityLaunchPadBase
					|| te instanceof TileEntityLaunchpadSoyuz
					|| te instanceof TileEntitySoyuzLauncher
					|| te instanceof TileEntityMachineSatDock
					|| "com.hbm.tileentity.bomb.TileEntityLaunchPadRocket".equals(cls)
					|| "com.hbm.tileentity.machine.TileEntityTransporterRocket".equals(cls)
					|| "com.hbm.tileentity.machine.TileEntityMachineGasDock".equals(cls)
					|| "com.hbm.tileentity.machine.TileEntityDysonLauncher".equals(cls)) {
				sendRateLimitedMsg(player, "mnga.europa.machine.storm_launch_blocked", EnumChatFormatting.RED);
				return;
			}
			if(te instanceof TileEntitySolarMirror
					|| te instanceof TileEntitySolarBoiler
					|| "com.hbm.tileentity.machine.TileEntityMachineSolarPanel".equals(cls)
					|| "com.hbm.tileentity.machine.TileEntityDysonReceiver".equals(cls)) {
				sendRateLimitedMsg(player, "mnga.europa.machine.storm_optical_blocked", EnumChatFormatting.GOLD);
				return;
			}
			if(te instanceof TileEntityMachineRadarNT
					|| te instanceof TileEntityMachineTrackingRadar
					|| te instanceof TileEntityMachineSatLink
					|| "com.hbm.tileentity.machine.TileEntityMachineStardar".equals(cls)
					|| "com.hbm.tileentity.machine.TileEntityDishControl".equals(cls)) {
				sendRateLimitedMsg(player, "mnga.europa.machine.storm_comms_blocked", EnumChatFormatting.GOLD);
				return;
			}
			if((te instanceof TileEntityDroneDock || te instanceof TileEntityDroneCrate)
					&& isExposedToOutdoorEuropaStorm(te)) {
				sendRateLimitedMsg(player, "mnga.europa.machine.storm_drone_blocked", EnumChatFormatting.GOLD);
				return;
			}
			if((te instanceof TileEntityMachineIntake
					|| te instanceof TileEntitySelectiveIntake
					|| "com.hbm.tileentity.machine.TileEntityAtmosphericCompressor".equals(cls)
					|| "com.hbm.tileentity.machine.TileEntityAtmoTower".equals(cls))
					&& isExposedToOutdoorEuropaStorm(te)) {
				sendRateLimitedMsg(player, "mnga.europa.machine.storm_intake_reduced", EnumChatFormatting.YELLOW);
			}
		}
	}

	/**
	 * 由 ASM 注入 {@link TileEntityMachineBlastFurnace#updateEntity()} 入口：
	 * 将原版仅 1,000 mB 的烟道气储罐扩容至 16,000 mB（自动兼容旧存档已放置高炉），
	 * 避免单次配方结算瞬间写入 1,280~9,600 mB 烟道气在管道抽气前就当场爆罐溢出进密闭室。
	 */
	public static void onBlastFurnaceTick(TileEntity te) {
		if(!(te instanceof TileEntityMachineBlastFurnace)) return;
		World world = te.getWorldObj();
		if(world == null || world.isRemote) return;
		TileEntityMachineBlastFurnace bf = (TileEntityMachineBlastFurnace) te;
		if(bf.tanks != null && bf.tanks.length > 1 && bf.tanks[1] != null
				&& bf.tanks[1].getMaxFill() < 16_000) {
			bf.tanks[1].changeTankSize(16_000);
		}
	}

	/**
	 * 由 ASM 注入 {@link TileEntityMachineBlastFurnace#getProviderSpeed} 返回前：
	 * 将烟道气管道供气速率从原版 8~50 mB/t 提升至 100~500 mB/t，确保接上管道与排液管后能迅速排空不积压。
	 */
	public static long filterBlastFurnaceProviderSpeed(long origSpeed, TileEntity te) {
		if(!(te instanceof TileEntityMachineBlastFurnace)) return origSpeed;
		TileEntityMachineBlastFurnace bf = (TileEntityMachineBlastFurnace) te;
		if(bf.tanks == null || bf.tanks.length <= 1 || bf.tanks[1] == null) return origSpeed;
		int maxFill = Math.max(1, bf.tanks[1].getMaxFill());
		int fill = Math.max(0, bf.tanks[1].getFill());
		long scaled = Math.max(((long) fill * 500L) / (long) maxFill, 100L);
		return Math.max(origSpeed, scaled);
	}

	private static void sendRateLimitedMsg(EntityPlayer player, String langKey, EnumChatFormatting color) {
		if(player == null || player.worldObj == null) return;
		long now = player.worldObj.getTotalWorldTime();
		UUID uid = player.getUniqueID();
		Long prev = INTERACT_HINT_COOLDOWN.get(uid);
		if(prev != null && (now - prev.longValue()) < 40L) return;
		INTERACT_HINT_COOLDOWN.put(uid, Long.valueOf(now));
		ChatComponentTranslation msg = new ChatComponentTranslation(langKey);
		msg.getChatStyle().setColor(color);
		player.addChatComponentMessage(msg);
	}
}
