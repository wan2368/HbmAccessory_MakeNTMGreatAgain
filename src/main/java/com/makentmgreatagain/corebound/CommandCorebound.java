package com.makentmgreatagain.corebound;

import java.util.Arrays;
import java.util.List;

import net.minecraft.command.CommandBase;
import net.minecraft.command.ICommandSender;
import net.minecraft.util.ChatComponentText;
import net.minecraft.util.EnumChatFormatting;
import net.minecraft.world.World;

/**
 * 「落日七号（Corebound）」管理员调试命令：
 * <ul>
 *   <li>{@code /corebound storm start [seconds]}：立即触发外核地磁暴；</li>
 *   <li>{@code /corebound storm warn [seconds]}：触发地磁暴预警；</li>
 *   <li>{@code /corebound storm stop}：立即结束地磁暴；</li>
 *   <li>{@code /corebound storm status}：查看当前地磁暴状态与倒计时。</li>
 * </ul>
 */
public class CommandCorebound extends CommandBase {

	@Override
	public String getCommandName() {
		return "corebound";
	}

	@Override
	public int getRequiredPermissionLevel() {
		return 2;
	}

	@Override
	public String getCommandUsage(ICommandSender sender) {
		return "/corebound storm <start|warn|stop|status> [seconds]";
	}

	@Override
	public void processCommand(ICommandSender sender, String[] args) {
		World world = sender.getEntityWorld();
		if(world == null || !CoreboundMode.isCoreboundWorld(world)) {
			ChatComponentText msg = new ChatComponentText("[Corebound] 当前维度并非「落日七号」地心世界。");
			msg.getChatStyle().setColor(EnumChatFormatting.RED);
			sender.addChatMessage(msg);
			return;
		}

		if(args == null || args.length < 2 || !"storm".equalsIgnoreCase(args[0])) {
			sender.addChatMessage(new ChatComponentText(getCommandUsage(sender)));
			return;
		}

		String sub = args[1].toLowerCase();
		if("start".equals(sub)) {
			int sec = args.length >= 3 ? parseIntBounded(sender, args[2], 10, 1800) : 150;
			CoreboundEnvironmentManager.forceStormState(world, CoreboundEnvironmentManager.STORM_ACTIVE, sec);
			sender.addChatMessage(new ChatComponentText("[Corebound] 已强制开启外核地磁暴（" + sec + " 秒）。"));
		} else if("warn".equals(sub)) {
			int sec = args.length >= 3 ? parseIntBounded(sender, args[2], 5, 600) : 30;
			CoreboundEnvironmentManager.forceStormState(world, CoreboundEnvironmentManager.STORM_WARN, sec);
			sender.addChatMessage(new ChatComponentText("[Corebound] 已触发外核地磁暴预警（" + sec + " 秒后爆发）。"));
		} else if("stop".equals(sub)) {
			CoreboundEnvironmentManager.forceStormState(world, CoreboundEnvironmentManager.STORM_CALM, 0);
			sender.addChatMessage(new ChatComponentText("[Corebound] 已平息外核地磁暴。"));
		} else if("status".equals(sub)) {
			byte phase = CoreboundEnvironmentManager.getStormPhase(world);
			int sec = CoreboundEnvironmentManager.getStormSecondsLeft(world);
			String label = phase == CoreboundEnvironmentManager.STORM_ACTIVE ? "活跃中"
					: (phase == CoreboundEnvironmentManager.STORM_WARN ? "预警中" : "平静");
			sender.addChatMessage(new ChatComponentText("[Corebound] 外核地磁暴状态：" + label + "（剩余 " + sec + " 秒）"));
		} else {
			sender.addChatMessage(new ChatComponentText(getCommandUsage(sender)));
		}
	}

	@Override
	@SuppressWarnings("rawtypes")
	public List addTabCompletionOptions(ICommandSender sender, String[] args) {
		if(args.length == 1) return getListOfStringsMatchingLastWord(args, "storm");
		if(args.length == 2 && "storm".equalsIgnoreCase(args[0])) {
			return getListOfStringsFromIterableMatchingLastWord(args, Arrays.asList("start", "warn", "stop", "status"));
		}
		return null;
	}
}
