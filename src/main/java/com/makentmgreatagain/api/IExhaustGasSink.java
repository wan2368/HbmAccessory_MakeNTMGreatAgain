package com.makentmgreatagain.api;

import net.minecraftforge.common.util.ForgeDirection;

/**
 * 5×5 高温排气接收端（余热锅炉入口、未来 5×5 排气管道入口等）统一契约。
 *
 * <p>燃气轮机出风口检测到紧贴处存在合法的 {@link IExhaustGasSink} 时，
 * 会将外泄热气流推力与外喷粒子截留导入设备内部。</p>
 */
public interface IExhaustGasSink {

	/**
	 * 判断世界坐标 (portX, portY, portZ) 处是否为本接收端接受沿 gasFlowDir 流入气体的 5×5 入口。
	 */
	boolean isExhaustGasInletAt(int portX, int portY, int portZ, ForgeDirection gasFlowDir);
}
