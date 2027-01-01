package com.makentmgreatagain.init;

import com.makentmgreatagain.packet.CigaretteDrxEffectPacket;
import com.makentmgreatagain.packet.ExtractorSwitchPacket;
import com.makentmgreatagain.packet.HoverJetpackModePacket;

import cpw.mods.fml.common.network.NetworkRegistry;
import cpw.mods.fml.common.network.simpleimpl.SimpleNetworkWrapper;
import cpw.mods.fml.relauncher.Side;

public class ModNetwork {

	public static SimpleNetworkWrapper NETWORK;

	public static void init() {
		NETWORK = NetworkRegistry.INSTANCE.newSimpleChannel("MNTGA|drx");
		NETWORK.registerMessage(
				CigaretteDrxEffectPacket.Handler.class,
				CigaretteDrxEffectPacket.class,
				0,
				Side.CLIENT);
		// 悬浮背包：模式切换请求（C→S）与权威确认（S→C）
		NETWORK.registerMessage(
				HoverJetpackModePacket.HandlerServer.class,
				HoverJetpackModePacket.Request.class,
				1,
				Side.SERVER);
		NETWORK.registerMessage(
				HoverJetpackModePacket.HandlerClient.class,
				HoverJetpackModePacket.Ack.class,
				2,
				Side.CLIENT);
		// 地核熔岩开采机：开关切换请求（C→S）
		NETWORK.registerMessage(
				ExtractorSwitchPacket.Handler.class,
				ExtractorSwitchPacket.Request.class,
				3,
				Side.SERVER);
		// 可控核爆炸发生器：运行键请求（C→S），20 秒周期内不可取消
		NETWORK.registerMessage(
				com.makentmgreatagain.packet.NukeRunPacket.Handler.class,
				com.makentmgreatagain.packet.NukeRunPacket.Request.class,
				4,
				Side.SERVER);
		// 可控核爆炸发生器：核爆屏幕抖动（S→C）
		NETWORK.registerMessage(
				com.makentmgreatagain.packet.NukeShakePacket.Handler.class,
				com.makentmgreatagain.packet.NukeShakePacket.Message.class,
				5,
				Side.CLIENT);
		// 可控核爆炸发生器：右键开界面（C→S）。模型外壳超出方块体积，不能靠原版 C08 的距离检查
		NETWORK.registerMessage(
				com.makentmgreatagain.packet.NukeOpenGuiPacket.Handler.class,
				com.makentmgreatagain.packet.NukeOpenGuiPacket.Message.class,
				6,
				Side.SERVER);
		// 工业燃气轮机：开关/节流阀控制（C→S）
		NETWORK.registerMessage(
				com.makentmgreatagain.packet.TurbineControlPacket.Handler.class,
				com.makentmgreatagain.packet.TurbineControlPacket.class,
				7,
				Side.SERVER);
		// 大型火力发电站：GUI 开关控制（C→S）
		NETWORK.registerMessage(
				com.makentmgreatagain.packet.LargeThermalPowerStationControlPacket.Handler.class,
				com.makentmgreatagain.packet.LargeThermalPowerStationControlPacket.class,
				8,
				Side.SERVER);
		// 工业酿造机：路线/控温/陈酿/自定义酒标/启停控制（C→S）
		NETWORK.registerMessage(
				com.makentmgreatagain.packet.BrewerControlPacket.Handler.class,
				com.makentmgreatagain.packet.BrewerControlPacket.class,
				9,
				Side.SERVER);
		// 暗窖独有特质激活状态同步（S→C，消除挖掘速度/吃喝读条/衰变冻结/滑翔双端不同步）
		NETWORK.registerMessage(
				com.makentmgreatagain.packet.CellarBuffSyncPacket.Handler.class,
				com.makentmgreatagain.packet.CellarBuffSyncPacket.class,
				10,
				Side.CLIENT);
		// 欧罗巴失联：玩家所在位置大气雾霾浓度同步（S→C，驱动淡酸绿雾霾层与室内净化过渡）
		NETWORK.registerMessage(
				com.makentmgreatagain.packet.EuropaAtmosphereSyncPacket.Handler.class,
				com.makentmgreatagain.packet.EuropaAtmosphereSyncPacket.class,
				11,
				Side.CLIENT);
		// 欧罗巴失联：当前存档模式标记同步（S→C，按存档精准挂载/卸载欧罗巴专属配方）
		NETWORK.registerMessage(
				com.makentmgreatagain.packet.EuropaModeSyncPacket.Handler.class,
				com.makentmgreatagain.packet.EuropaModeSyncPacket.class,
				12,
				Side.CLIENT);
		// 欧罗巴火山口满凝大喷发：蓄压地震、重型爆炸音效、火山喷柱与凝晶矿抛射弹道同步（S→C）
		NETWORK.registerMessage(
				com.makentmgreatagain.packet.VolcanoEruptionPacket.Handler.class,
				com.makentmgreatagain.packet.VolcanoEruptionPacket.class,
				13,
				Side.CLIENT);
		// 欧罗巴周期性强风酸雾暴：阶段/风向/强度/气压/剩余时间同步（S→C）
		NETWORK.registerMessage(
				com.makentmgreatagain.packet.EuropaStormSyncPacket.Handler.class,
				com.makentmgreatagain.packet.EuropaStormSyncPacket.class,
				14,
				Side.CLIENT);
		// 海鸥口哨：潜行+滚轮切换指令模式（C→S）
		NETWORK.registerMessage(
				com.makentmgreatagain.packet.GullWhistleModePacket.Handler.class,
				com.makentmgreatagain.packet.GullWhistleModePacket.class,
				15,
				Side.SERVER);
		// 服务器权威配置与配方规则同步（S→C，联机时客户端强制跟随服务端）
		NETWORK.registerMessage(
				com.makentmgreatagain.packet.ServerAuthoritySyncPacket.Handler.class,
				com.makentmgreatagain.packet.ServerAuthoritySyncPacket.class,
				16,
				Side.CLIENT);
		// 单刻逐玩家 BufPacket 合包压缩传输（S→C，降低 95%+ 小包数与 TCP ACK 放大）
		NETWORK.registerMessage(
				com.makentmgreatagain.packet.BufBatchPacket.Handler.class,
				com.makentmgreatagain.packet.BufBatchPacket.class,
				17,
				Side.CLIENT);
		// 原版排液管「无视风险模式」坐标双端同步（S→C，全量快照 + 单点增量）
		NETWORK.registerMessage(
				com.makentmgreatagain.packet.IgnoreRiskDrainSyncPacket.Handler.class,
				com.makentmgreatagain.packet.IgnoreRiskDrainSyncPacket.class,
				18,
				Side.CLIENT);
		// 「地心失联：落日七号」维度权威状态同步（S→C，5 字节，专用服防 WorldType 失步）
		NETWORK.registerMessage(
				com.makentmgreatagain.packet.CoreboundStateSyncPacket.Handler.class,
				com.makentmgreatagain.packet.CoreboundStateSyncPacket.class,
				19,
				Side.CLIENT);
		// 手持大气分析仪潜行右键腔体气密扫描破口标红同步（S→C，仅定向发给扫描玩家）
		NETWORK.registerMessage(
				com.makentmgreatagain.packet.AtmosphereLeakScanPacket.Handler.class,
				com.makentmgreatagain.packet.AtmosphereLeakScanPacket.class,
				20,
				Side.CLIENT);
		// 热源探测仪 3D 热成像标亮与 2D 热岛冷室轮廓同步（S→C，仅定向发给扫描玩家）
		NETWORK.registerMessage(
				com.makentmgreatagain.packet.ThermalOverlayPacket.Handler.class,
				com.makentmgreatagain.packet.ThermalOverlayPacket.class,
				21,
				Side.CLIENT);
		// 「世界尽头的篝火 / 最后的烟火」彩蛋达成 10 秒后完整流式播放 Travelers' Encore BGM（S→C）
		NETWORK.registerMessage(
				com.makentmgreatagain.packet.CoreboundEncoreBgmPacket.Handler.class,
				com.makentmgreatagain.packet.CoreboundEncoreBgmPacket.class,
				22,
				Side.CLIENT);
		// 成就走 Minecraft 原生的 S37PacketStatistics，不再需要自定义包
	}
}
