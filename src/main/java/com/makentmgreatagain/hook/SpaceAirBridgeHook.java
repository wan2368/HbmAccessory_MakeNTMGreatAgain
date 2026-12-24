package com.makentmgreatagain.hook;

import java.lang.reflect.Field;
import java.lang.reflect.Method;

import com.hbm.inventory.fluid.FluidType;
import com.hbm.inventory.fluid.Fluids;
import com.hbm.inventory.fluid.tank.FluidTank;
import com.makentmgreatagain.europa.EuropaCleanRoomManager;
import com.makentmgreatagain.europa.EuropaRoomAtmosphere;
import com.makentmgreatagain.europa.EuropaSpaceCompat;
import com.makentmgreatagain.europa.PlanetAtmosphereProfile;

import net.minecraft.tileentity.TileEntity;
import net.minecraft.world.World;

/**
 * 航天版（NTM: Space）原生「通风口 ({@code TileEntityAirPump})」与「二氧化碳洗涤器 ({@code TileEntityAirScrubber})」
 * 融合桥接钩子（方案 A，仅在安装航天版时经由 ASM 在 1 Hz 坐标错峰下运行，绝不扫描全图、绝不回调 {@code getAtmosphere}）：
 * <ul>
 *   <li><b>通风口</b>：储罐有气（&ge; 20 mB）且位于 48³ 内密闭空间时，自动按需锚定多组分气池，
 *       将困在室内的异星室外空气（如 {@code Duna空气}/{@code Eve空气}/{@code Tekto空气}/{@code Eeloo大气}）
 *       沿泄压阀排净（不凭空产氧），并按储罐气体稳态充压至安全目标分压（默认 ~22 kPa 氧气，不诱发富氧中毒），
 *       且保留至少 25 mB 储罐底量以免干扰原版通风口注册状态；</li>
 *   <li><b>二氧化碳洗涤器</b>：通电运行时从所在多组分气池按 1:1 真实抽取 {@code 二氧化碳} 写入其储罐并正常耗电。</li>
 * </ul>
 */
public final class SpaceAirBridgeHook {

	private static boolean pumpReflInit = false;
	private static Field fPumpTank = null;
	private static Field fPumpBonusFill = null;
	private static Field fPumpAirFill = null;

	private static boolean scrubberReflInit = false;
	private static Method mScrubberCanOperate = null;
	private static Method mScrubberScrub = null;
	private static Field fScrubberPower = null;
	private static Field fScrubberTank = null;

	private SpaceAirBridgeHook() {}

	private static void ensurePumpReflection(Class<?> cls) {
		if(pumpReflInit) return;
		pumpReflInit = true;
		try {
			fPumpTank = cls.getField("tank");
			fPumpBonusFill = cls.getDeclaredField("bonusFill");
			fPumpBonusFill.setAccessible(true);
			fPumpAirFill = cls.getDeclaredField("airFill");
			fPumpAirFill.setAccessible(true);
		} catch(Throwable ignored) {
			fPumpTank = null;
			fPumpBonusFill = null;
			fPumpAirFill = null;
		}
	}

	/** 判定是否属于航天版「火星救援 (WorldTypeTeleport.martian)」开局初始基地（位于 Duna 原点周边）。 */
	private static boolean isMartianStarterHab(World world, int x, int z) {
		if(world == null || world.getWorldInfo() == null || world.getWorldInfo().getTerrainType() == null) return false;
		String typeName = world.getWorldInfo().getTerrainType().getWorldTypeName();
		if(!"martian".equalsIgnoreCase(typeName)) return false;
		return Math.abs(x) <= 64 && Math.abs(z) <= 64;
	}

	private static void ensureScrubberReflection(Class<?> cls) {
		if(scrubberReflInit) return;
		scrubberReflInit = true;
		try {
			mScrubberCanOperate = cls.getMethod("canOperate");
			mScrubberScrub = cls.getMethod("scrub", int.class);
			fScrubberPower = cls.getDeclaredField("power");
			fScrubberPower.setAccessible(true);
			fScrubberTank = cls.getField("tank");
		} catch(Throwable ignored) {
			mScrubberCanOperate = null;
			mScrubberScrub = null;
			fScrubberPower = null;
			fScrubberTank = null;
		}
	}

	/** 由 ASM 注入至航天版 {@code TileEntityAirPump.updateEntity()} 入口。 */
	public static void onAirPumpTick(Object pumpObj) {
		if(!(pumpObj instanceof TileEntity) || !EuropaSpaceCompat.isSpaceModLoaded()) return;
		TileEntity te = (TileEntity) pumpObj;
		World world = te.getWorldObj();
		if(world == null || world.isRemote || world.provider == null) return;
		// 1 Hz 坐标错峰，零高频开销
		if(((world.getTotalWorldTime() + te.xCoord + te.zCoord) % 20L) != 0L) return;

		ensurePumpReflection(pumpObj.getClass());
		if(fPumpTank == null) return;

		try {
			Object tankObj = fPumpTank.get(pumpObj);
			if(!(tankObj instanceof FluidTank)) return;
			FluidTank tank = (FluidTank) tankObj;
			int bonus = (fPumpBonusFill != null) ? fPumpBonusFill.getInt(pumpObj) : 0;
			if(tank.getFill() + bonus < 20) return;

			FluidType ft = tank.getTankType();
			if(ft == null || ft == Fluids.NONE) return;

			EuropaRoomAtmosphere existing = EuropaCleanRoomManager.getRoomAtmosphereAt(world, te.xCoord, te.yCoord, te.zCoord);
			if(existing == null) {
				existing = EuropaCleanRoomManager.getRoomAtmosphereAt(world, te.xCoord, te.yCoord + 1, te.zCoord);
			}
			boolean newlyActivated = (existing == null);
			EuropaRoomAtmosphere room = existing;
			if(room == null) {
				room = EuropaCleanRoomManager.tryActivateRoomAt(world, te.xCoord, te.yCoord, te.zCoord);
				if(room == null) {
					room = EuropaCleanRoomManager.tryActivateRoomAt(world, te.xCoord, te.yCoord + 1, te.zCoord);
				}
			}
			if(room == null || room.getStatus() != EuropaRoomAtmosphere.STATUS_SEALED) return;

			PlanetAtmosphereProfile outdoor = PlanetAtmosphereProfile.forWorld(world);
			int airFill = (fPumpAirFill != null) ? fPumpAirFill.getInt(pumpObj) : 0;

			// 首次接管已建压通风口或火星救援开局基地时，直接继承出厂压力至 ~20.3 kPa 并同步清掉困在室内的室外空气，避免落地即真空窒息
			if(newlyActivated && (ft == Fluids.OXYGEN || EuropaRoomAtmosphere.isBreathableAirMixFluid(ft))) {
				boolean martianHab = isMartianStarterHab(world, te.xCoord, te.zCoord);
				if(martianHab || airFill > 1) {
					float targetO2Frac = martianHab ? 0.20F
							: Math.max(0.16F, Math.min(0.20F, ((float) airFill / Math.max(1, room.getVolume())) * 0.20F));
					room.prepressurizeFromExistingAirPump(outdoor, ft, targetO2Frac);
					if(fPumpAirFill != null && airFill < room.getVolume()) {
						fPumpAirFill.setInt(pumpObj, room.getVolume());
					}
					return;
				}
			}

			// 1) 按航天版等效液氧汽化比（1 mB 储罐 = 200 mB 气池，最大 400 mB/s 液氧 = 80,000 mB/s 气态）稳态充压至 ~22 kPa，
			//    保留 >= 25 mB 底量防止原版通风口闪烁注销，并同步推进 airFill 避免原版 TileEntityAirPump 重复扣罐
			int avail = Math.max(0, tank.getFill() - 25);
			int tankConsumed = room.injectAirPumpRegulated(ft, avail, 400);
			if(tankConsumed > 0) {
				tank.setFill(Math.max(25, tank.getFill() - tankConsumed));
				if(fPumpAirFill != null) {
					int nextFill = Math.min(room.getVolume(), airFill + tankConsumed);
					if(nextFill > airFill) {
						fPumpAirFill.setInt(pumpObj, nextFill);
					}
				}
			}

			// 2) 正压置换排净困在室内的非目标异星背景大气（与实际注气速率匹配，避免先抽干成真空再慢补）
			float flushRate = Math.max(600.0F, tankConsumed * EuropaRoomAtmosphere.AIR_PUMP_GAS_EXPANSION * 1.25F);
			if(room.getO2Kpa() >= EuropaRoomAtmosphere.O2_MILD_LOW_KPA) {
				flushRate = Math.max(flushRate, room.getBaseCapacity() * 0.20F);
			}
			room.flushAlienOutdoorAirForAirPump(outdoor, ft, flushRate);
		} catch(Throwable ignored) {}
	}

	/** 由 ASM 注入至航天版 {@code TileEntityAirScrubber.updateEntity()} 入口。 */
	public static void onAirScrubberTick(Object scrubberObj) {
		if(!(scrubberObj instanceof TileEntity) || !EuropaSpaceCompat.isSpaceModLoaded()) return;
		TileEntity te = (TileEntity) scrubberObj;
		World world = te.getWorldObj();
		if(world == null || world.isRemote || world.provider == null) return;
		// 1 Hz 坐标错峰 + 维度无活跃气密室 O(1) 立即跳过
		if(((world.getTotalWorldTime() + te.xCoord + te.zCoord) % 20L) != 0L) return;
		if(!EuropaCleanRoomManager.hasAnyRoomsInDimension(world.provider.dimensionId)) return;

		ensureScrubberReflection(scrubberObj.getClass());
		if(mScrubberCanOperate == null || mScrubberScrub == null || fScrubberPower == null || fScrubberTank == null) return;

		try {
			Object canOp = mScrubberCanOperate.invoke(scrubberObj);
			if(!(canOp instanceof Boolean) || !((Boolean) canOp).booleanValue()) return;

			EuropaRoomAtmosphere room = EuropaCleanRoomManager.getRoomAtmosphereAt(world, te.xCoord, te.yCoord, te.zCoord);
			if(room == null) {
				room = EuropaCleanRoomManager.getRoomAtmosphereAt(world, te.xCoord, te.yCoord + 1, te.zCoord);
			}
			if(room == null || room.getCo2Mb() < 1.0F) return;

			Object tankObj = fScrubberTank.get(scrubberObj);
			if(!(tankObj instanceof FluidTank)) return;
			FluidTank tank = (FluidTank) tankObj;
			int tankSpace = tank.getMaxFill() - tank.getFill();
			if(tankSpace <= 0) return;

			long power = fScrubberPower.getLong(scrubberObj);
			int maxByPower = (int) Math.min(400L, Math.max(0L, (power - 200L) / 10L));
			int maxYield = Math.min(400, Math.min(tankSpace, maxByPower));
			if(maxYield <= 0) return;

			int yielded = room.scrubCo2Exact(maxYield);
			if(yielded > 0) {
				mScrubberScrub.invoke(scrubberObj, Integer.valueOf(yielded));
			}
		} catch(Throwable ignored) {}
	}
}
