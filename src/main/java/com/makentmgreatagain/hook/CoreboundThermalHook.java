package com.makentmgreatagain.hook;

import com.hbm.tileentity.TileEntityProxyBase;
import com.makentmgreatagain.corebound.CoreboundMode;
import com.makentmgreatagain.corebound.CoreboundThermalEngine;

import net.minecraft.tileentity.TileEntity;

/**
 * 「落日七号（Corebound）」机器过热锁定（≥220°C）统一字节码回调入口。
 *
 * <p>极速短路：非落日七号存档或当前无任何过热锁定设备时，仅执行 1 次 volatile 布尔读取与 1 次空集合判断即返回 false，
 * 对普通存档、欧罗巴存档及低温区做到近似 0 ns 开销。</p>
 */
public final class CoreboundThermalHook {

	public static final int[] EMPTY_SLOTS = new int[0];

	private CoreboundThermalHook() {}

	/**
	 * 供 {@code NodeNet#isBadLink(Object)} 调用：
	 * 若电力/流体网络中的收发节点（或其多方块代理指向的核心 TE）处于 ≥220°C 过热锁定态，
	 * 立即视作断链并切断一切电力/流体输入输出；降温恢复后机器下次订阅自动重连。
	 */
	public static boolean isLinkLocked(Object node) {
		if(!CoreboundMode.isServerSaveActive()) return false;
		if(node == null || !CoreboundThermalEngine.hasAnyOverheatLocked()) return false;
		if(node instanceof TileEntity) {
			return isTileLockedInternal((TileEntity) node);
		}
		return false;
	}

	/**
	 * 供 {@code ISidedInventory}（{@code getAccessibleSlotsFromSide / canInsertItem / canExtractItem}）
	 * 与 {@code TileEntityProxyCombo#transferPower / transferFluid} 调用：
	 * ≥220°C 锁定时彻底阻断漏斗/传送带/抓取器/插入器/管道的自动化物品与直连电液传输，
	 * 但不影响玩家打开 GUI 手动拿取或放入物品（玩家操作走 Container + IInventory）。
	 */
	public static boolean isTileLocked(Object tileObj) {
		if(!CoreboundMode.isServerSaveActive()) return false;
		if(!(tileObj instanceof TileEntity) || !CoreboundThermalEngine.hasAnyOverheatLocked()) return false;
		return isTileLockedInternal((TileEntity) tileObj);
	}

	private static boolean isTileLockedInternal(TileEntity te) {
		if(te == null || te.getWorldObj() == null || te.getWorldObj().isRemote) return false;
		TileEntity core = resolveCoreTile(te);
		if(core == null || core.getWorldObj() == null || core.getWorldObj().isRemote) return false;
		return CoreboundThermalEngine.isMachineOverheatLocked(core);
	}

	/** 将多方块哑元代理（TileEntityProxyBase / TileEntityProxyCombo / TileEntityProxyInventory）解析为核心 TE。 */
	public static TileEntity resolveCoreTile(TileEntity te) {
		if(te instanceof TileEntityProxyBase) {
			TileEntity resolved = ((TileEntityProxyBase) te).getTE();
			if(resolved != null) return resolved;
		}
		return te;
	}
}
