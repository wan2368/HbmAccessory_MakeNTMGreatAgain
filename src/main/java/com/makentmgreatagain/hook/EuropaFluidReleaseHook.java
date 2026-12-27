package com.makentmgreatagain.hook;

import com.hbm.blocks.BlockDummyable;
import com.hbm.inventory.fluid.FluidType;
import com.hbm.inventory.fluid.Fluids;
import com.hbm.inventory.fluid.tank.FluidTank;
import com.hbm.inventory.fluid.trait.FluidTrait.FluidReleaseType;
import com.hbm.tileentity.machine.TileEntityMachineDrain;
import com.makentmgreatagain.europa.EuropaCleanRoomManager;
import com.makentmgreatagain.europa.EuropaLostMode;
import com.makentmgreatagain.europa.EuropaRoomAtmosphere;

import net.minecraft.tileentity.TileEntity;
import net.minecraft.world.World;
import net.minecraftforge.common.util.ForgeDirection;

/**
 * 欧罗巴排液管、储罐、火炬塔与管道泄流统一拦截 Hook：
 * <ul>
 *   <li>由 ASM 注入 {@code com.hbm.inventory.fluid.trait.FluidTrait.onRelease(...)}，并由 {@code HBMVersionCompat.onFluidRelease} 同步调用；</li>
 *   <li>室外排放：原样放行，走 HBM 原版/航天版室外污染与释放逻辑；</li>
 *   <li>室内排放（含正压洁净室及泄压中舱室）：自动按 {@code FluidTrait} 分类并入房间气池（O2/CO2 并入主气池、蒸汽自然衰减、SMOKE 由洗涤机慢清、其余气态流体写入顽固杂气 {@code otherGases}）。</li>
 * </ul>
 */
public final class EuropaFluidReleaseHook {

	private EuropaFluidReleaseHook() {}

	/**
	 * @return {@code true} 表示该气体排放已被欧罗巴洁净室气池截留，原 {@code FluidTrait.onRelease} 应立即返回；
	 *         {@code false} 表示室外排放或非气态液体，照常执行原版特性回调。
	 */
	public static boolean interceptFluidRelease(World world, int x, int y, int z,
			FluidType type, FluidTank tank, FluidReleaseType releaseType, int mB) {
		if(world == null || world.isRemote || type == null || type == Fluids.NONE || mB <= 0) return false;
		if(!EuropaCleanRoomManager.isMultiGasSystemEnabled(world)) return false;

		// 排液管（TileEntityMachineDrain）尾部实心核心在 0、管体占 -dir*1/-dir*2，实际喷口面向 -dir*3 格空气（粒子在 -dir*2.5）
		// 若 -dir*3 本身被实心方块紧贴堵住，才退回末节管口 -dir*2；全程使用严格单格查询，绝不跨 y+1/y+2 穿天花板排进楼上房间
		int checkX = x, checkY = y, checkZ = z;
		boolean isVanillaDrain = false;
		if(world.blockExists(x, y, z)) {
			TileEntity te = world.getTileEntity(x, y, z);
			if(te instanceof TileEntityMachineDrain) {
				isVanillaDrain = true;
				ForgeDirection dir = ForgeDirection.getOrientation(te.getBlockMetadata() - BlockDummyable.offset);
				if(dir != ForgeDirection.UNKNOWN) {
					int mouthX = x - dir.offsetX * 3;
					int mouthZ = z - dir.offsetZ * 3;
					if(world.blockExists(mouthX, y, mouthZ)
							&& !EuropaCleanRoomManager.isAirtightBarrier(world, mouthX, y, mouthZ)) {
						checkX = mouthX;
						checkZ = mouthZ;
					} else {
						checkX = x - dir.offsetX * 2;
						checkZ = z - dir.offsetZ * 2;
					}
				}
			}
		}

		EuropaRoomAtmosphere room = EuropaCleanRoomManager.getRoomAtmosphereExactCell(world, checkX, checkY, checkZ);
		// 仅对非排液管的实心封闭机器/储罐方块允许上探 y+1 一格空气；排液管或已位于开放空气格的排放口绝不跨楼板向上借房
		if(room == null && !isVanillaDrain
				&& checkY < 254 && world.blockExists(checkX, checkY, checkZ)
				&& EuropaCleanRoomManager.isAirtightBarrier(world, checkX, checkY, checkZ)
				&& !EuropaCleanRoomManager.isAirtightBarrier(world, checkX, checkY + 1, checkZ)) {
			checkY = checkY + 1;
			room = EuropaCleanRoomManager.getRoomAtmosphereExactCell(world, checkX, checkY, checkZ);
		}
		// 非欧罗巴星球（含地球）按需锚定：仅当排放物本身为气态/烟雾时才尝试扫描密闭空间（内置露天直拒与 5 秒负缓存）
		if(room == null && (EuropaRoomAtmosphere.isGaseousFluid(type)
				|| type == Fluids.OXYGEN || type == Fluids.CARBONDIOXIDE
				|| EuropaRoomAtmosphere.isRawEelooAirFluid(type)
				|| EuropaRoomAtmosphere.isSteamFluid(type)
				|| type == Fluids.SMOKE || type == Fluids.SMOKE_LEADED || type == Fluids.SMOKE_POISON
				|| EuropaRoomAtmosphere.isBreathableAirMixFluid(type))) {
			room = EuropaCleanRoomManager.tryActivateRoomAt(world, checkX, checkY, checkZ);
		}
		if(room == null) {
			return false;
		}
		return room.injectReleasedFluid(type, (float) mB, releaseType);
	}
}
