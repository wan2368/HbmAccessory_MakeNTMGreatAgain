package com.makentmgreatagain.api;

import net.minecraftforge.common.util.ForgeDirection;

/**
 * 5×5 高温排气源 / 5×5 排气管道输出端统一契约。
 *
 * <p>工业燃气轮机核心实现本接口；后续新增 5×5 专属排气管道（直管、弯头、三通等）
 * 只需实现本接口，余热锅炉及后续余热利用设备即可零改动无缝读取排量与排气温度。</p>
 */
public interface IExhaustGasSource {

	/**
	 * 判断世界坐标 (portX, portY, portZ) 处是否为本源朝向 outDir 吹出的合法 5×5 排气出口。
	 * 即使当前机器停机、排量为 0，只要物理对接合法也应返回 true。
	 */
	boolean isExhaustGasOutletAt(int portX, int portY, int portZ, ForgeDirection outDir);

	/**
	 * 查询 (portX, portY, portZ) 沿 outDir 吹出的实时排量（/t）。
	 */
	double getExhaustGasFlowAt(int portX, int portY, int portZ, ForgeDirection outDir);

	/**
	 * 查询 (portX, portY, portZ) 沿 outDir 吹出的实时排气温度（°C）。
	 */
	double getExhaustGasTemperatureAt(int portX, int portY, int portZ, ForgeDirection outDir);

	/**
	 * 查询 (portX, portY, portZ) 沿 outDir 吹出的气流综合强度（0.0 ~ 1.0），供管道出口延续热气流粒子效果。
	 */
	default double getExhaustGasStrengthAt(int portX, int portY, int portZ, ForgeDirection outDir) {
		double flow = getExhaustGasFlowAt(portX, portY, portZ, outDir);
		return flow > 0.0D ? Math.min(1.0D, flow / 624.0D) : 0.0D;
	}

	/**
	 * 查询本气源在出口表压不超过额定背压时可提供的最大烟气质量流量上限（kg/s）。
	 */
	default double getExhaustSupplyMaxMassFlowKgS(int portX, int portY, int portZ, ForgeDirection outDir) {
		return getExhaustGasFlowAt(portX, portY, portZ, outDir);
	}

	/**
	 * 查询本气源向热气管网供气的烟气温度（°C）。
	 */
	default double getExhaustSupplyTempC(int portX, int portY, int portZ, ForgeDirection outDir) {
		return getExhaustGasTemperatureAt(portX, portY, portZ, outDir);
	}

	/**
	 * 气源开始线性限流的出口表压（Pa，默认取全局配置 3.0 kPa）。
	 */
	default double getExhaustRatedBackpressurePa() {
		return com.makentmgreatagain.config.GlobalConfig.hotGasTurbineRatedBackpressureKPa * 1000.0D;
	}

	/**
	 * 气源截止供气的出口表压（Pa，默认取全局配置 6.0 kPa）。
	 */
	default double getExhaustCutoffBackpressurePa() {
		return com.makentmgreatagain.config.GlobalConfig.hotGasTurbineCutoffBackpressureKPa * 1000.0D;
	}

	/**
	 * 由热气管网求解器每 tick 回写该气源出口的实时背压（Pa 表压）与实际送出质量流量（kg/s）。
	 */
	default void reportExhaustOutletState(double gaugePressurePa, double actualMassFlowKgS) {
	}

	/**
	 * 由热气管网求解器每 tick 回写该气源所在连通管网中是否接入了尾气处理机（无论是否串联余热锅炉）。
	 */
	default void reportExhaustTreatmentConnected(boolean hasTreatmentUnit) {
	}
}
