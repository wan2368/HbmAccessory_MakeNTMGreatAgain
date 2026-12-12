package com.makentmgreatagain.europa;

import net.minecraft.command.CommandBase;
import net.minecraft.command.ICommandSender;
import net.minecraft.util.ChatComponentText;
import net.minecraft.util.StatCollector;
import net.minecraft.world.World;

/**
 * 欧罗巴强风酸雾暴管理/调试指令：{@code /europastorm <status|warn|start|stop|wind>}。
 */
public class CommandEuropaStorm extends CommandBase {

	@Override
	public String getCommandName() {
		return "europastorm";
	}

	@Override
	public String getCommandUsage(ICommandSender sender) {
		return "/europastorm <status|warn|start|stop|wind>";
	}

	@Override
	public int getRequiredPermissionLevel() {
		return 2;
	}

	@Override
	public void processCommand(ICommandSender sender, String[] args) {
		World world = sender.getEntityWorld();
		if(world == null || !EuropaLostMode.isEuropaWorld(world)) {
			sender.addChatMessage(new ChatComponentText("[EuropaStorm] 当前维度不是欧罗巴/Eeloo。"));
			return;
		}
		String sub = (args != null && args.length > 0) ? args[0].toLowerCase() : "status";
		if("warn".equals(sub)) {
			EuropaStormManager.forcePhase(world, EuropaStormManager.STATE_WARNING, true);
			sender.addChatMessage(new ChatComponentText("[EuropaStorm] 已切换至强风提前预警阶段（1 个星球日）。"));
		} else if("start".equals(sub)) {
			EuropaStormManager.forcePhase(world, EuropaStormManager.STATE_STORM, true);
			sender.addChatMessage(new ChatComponentText("[EuropaStorm] 已立即触发强风酸雾暴。"));
		} else if("stop".equals(sub)) {
			EuropaStormManager.forcePhase(world, EuropaStormManager.STATE_CALM, false);
			sender.addChatMessage(new ChatComponentText("[EuropaStorm] 已结束风暴，恢复平静期。"));
		} else if("wind".equals(sub)) {
			EuropaStormManager.StormData data = EuropaStormManager.getData(world);
			if(data != null) {
				data.windAngle = EuropaStormManager.pickNextWindAngle(world, data.windAngle);
				data.markDirty();
				EuropaStormManager.forcePhase(world, data.state, false);
				sender.addChatMessage(new ChatComponentText("[EuropaStorm] 新风向: "
						+ StatCollector.translateToLocal(EuropaStormManager.getWindDirectionLangKey(data.windAngle))));
			}
		} else {
			EuropaStormManager.StormData data = EuropaStormManager.getData(world);
			if(data != null) {
				String st = data.state == EuropaStormManager.STATE_STORM ? "STORM"
						: (data.state == EuropaStormManager.STATE_WARNING ? "WARNING" : "CALM");
				long remSec = Math.max(0L, (data.stateDuration - data.stateElapsed) / 20L);
				float p = EuropaStormManager.computePressureKpa(data, world.getTotalWorldTime());
				String dir = StatCollector.translateToLocal(EuropaStormManager.getWindDirectionLangKey(data.windAngle));
				sender.addChatMessage(new ChatComponentText(String.format(
						"[EuropaStorm] 状态=%s | 气压=%.1f kPa | 风向=%s | 剩余=%ds | 星球日=%dt",
						st, Float.valueOf(p), dir, Long.valueOf(remSec),
						Long.valueOf(EuropaStormManager.getPlanetaryDayTicks(world)))));
			}
		}
	}
}
