package com.makentmgreatagain.corebound;

import java.util.Arrays;
import java.util.List;

import net.minecraft.command.CommandBase;
import net.minecraft.command.ICommandSender;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.util.ChatComponentText;
import net.minecraft.util.EnumChatFormatting;
import net.minecraft.util.MathHelper;
import net.minecraft.world.World;

/**
 * 「落日七号（Corebound）」管理员调试命令：
 * <ul>
 *   <li>{@code /corebound storm <start|warn|stop|status> [seconds]}：外核地磁暴控制；</li>
 *   <li>{@code /corebound quake <start|warn|fissure|stop|status> [seconds]}：深地构造地震与裂隙红利控制；</li>
 *   <li>{@code /corebound upwelling <start|warn|stop|status> [seconds]}：L4 外核对流热涌控制；</li>
 *   <li>{@code /corebound rockburst} / {@code /corebound blowout}：在脚边即时演练一次岩爆或高压瓦斯突涌。</li>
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
		return "/corebound <storm|quake|upwelling|campfire|sunset6|rockburst|blowout> [start|warn|fissure|trigger|reset|stop|status] [seconds]";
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

		if(args == null || args.length < 1) {
			sender.addChatMessage(new ChatComponentText(getCommandUsage(sender)));
			return;
		}

		String cat = args[0].toLowerCase();
		if("rockburst".equals(cat)) {
			if(!(sender instanceof EntityPlayer)) {
				sender.addChatMessage(new ChatComponentText("[Corebound] 该子命令需由玩家执行。"));
				return;
			}
			EntityPlayer p = (EntityPlayer) sender;
			int tx = MathHelper.floor_double(p.posX);
			int ty = MathHelper.floor_double(p.posY + 1.0D);
			int tz = MathHelper.floor_double(p.posZ);
			CoreboundPhenomenaManager.scheduleRockburstAt(world, tx, ty, tz);
			sender.addChatMessage(new ChatComponentText("[Corebound] 已在当前位置预约深层岩爆（1.5 秒后引爆）。"));
			return;
		}
		if("blowout".equals(cat)) {
			if(!(sender instanceof EntityPlayer)) {
				sender.addChatMessage(new ChatComponentText("[Corebound] 该子命令需由玩家执行。"));
				return;
			}
			EntityPlayer p = (EntityPlayer) sender;
			int tx = MathHelper.floor_double(p.posX);
			int ty = MathHelper.floor_double(p.posY + 1.0D);
			int tz = MathHelper.floor_double(p.posZ);
			CoreboundPhenomenaManager.triggerGasBlowoutAt(world, p, tx, ty, tz);
			sender.addChatMessage(new ChatComponentText("[Corebound] 已在当前位置触发高压瓦斯突涌。"));
			return;
		}

		if(args.length < 2) {
			sender.addChatMessage(new ChatComponentText(getCommandUsage(sender)));
			return;
		}

		String sub = args[1].toLowerCase();
		if("storm".equals(cat)) {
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
		} else if("quake".equals(cat)) {
			if("start".equals(sub)) {
				int sec = args.length >= 3 ? parseIntBounded(sender, args[2], 0, 180) : 0;
				float inten = args.length >= 4 ? (float) parseDoubleBounded(sender, args[3], 0.3D, 1.6D) : -1.0F;
				CoreboundPhenomenaManager.forceQuakeState(world, CoreboundPhenomenaManager.QUAKE_MAIN_SHOCK, sec, inten);
				float actualInt = CoreboundPhenomenaManager.getQuakeIntensity(world);
				int actualSec = CoreboundPhenomenaManager.getQuakeSecondsLeft(world);
				float mag = CoreboundPhenomenaManager.computeSimulatedMagnitude(actualInt);
				sender.addChatMessage(new ChatComponentText(String.format(java.util.Locale.US,
						"[Corebound] 已触发深地构造地震主震（M%.1f，强度 %.2f，持续 %d 秒）。",
						Float.valueOf(mag), Float.valueOf(actualInt), Integer.valueOf(actualSec))));
			} else if("warn".equals(sub)) {
				int sec = args.length >= 3 ? parseIntBounded(sender, args[2], 0, 120) : 0;
				float inten = args.length >= 4 ? (float) parseDoubleBounded(sender, args[3], 0.3D, 1.6D) : -1.0F;
				CoreboundPhenomenaManager.forceQuakeState(world, CoreboundPhenomenaManager.QUAKE_P_WAVE, sec, inten);
				float actualInt = CoreboundPhenomenaManager.getQuakeIntensity(world);
				int actualSec = CoreboundPhenomenaManager.getQuakeSecondsLeft(world);
				float mag = CoreboundPhenomenaManager.computeSimulatedMagnitude(actualInt);
				sender.addChatMessage(new ChatComponentText(String.format(java.util.Locale.US,
						"[Corebound] 已触发地震 P 波前兆（预计 M%.1f，%d 秒后主震）。",
						Float.valueOf(mag), Integer.valueOf(actualSec))));
			} else if("fissure".equals(sub)) {
				int sec = args.length >= 3 ? parseIntBounded(sender, args[2], 10, 1800) : 300;
				CoreboundPhenomenaManager.forceFissureBonus(world, sec);
				sender.addChatMessage(new ChatComponentText("[Corebound] 已开启裂隙释气红利（地心岩气采集 ×2，持续 " + sec + " 秒）。"));
			} else if("stop".equals(sub)) {
				CoreboundPhenomenaManager.forceQuakeState(world, CoreboundPhenomenaManager.QUAKE_CALM, 0, 0.0F);
				CoreboundPhenomenaManager.forceFissureBonus(world, 0);
				sender.addChatMessage(new ChatComponentText("[Corebound] 已平息深地地震并关闭裂隙红利。"));
			} else if("status".equals(sub)) {
				byte phase = CoreboundPhenomenaManager.getQuakePhase(world);
				int sec = CoreboundPhenomenaManager.getQuakeSecondsLeft(world);
				int fis = CoreboundPhenomenaManager.getFissureBonusSecondsLeft(world);
				float mag = CoreboundPhenomenaManager.computeSimulatedMagnitude(CoreboundPhenomenaManager.getQuakeIntensity(world));
				String label = phase == CoreboundPhenomenaManager.QUAKE_MAIN_SHOCK ? String.format(java.util.Locale.US, "主震中 M%.1f", Float.valueOf(mag))
						: (phase == CoreboundPhenomenaManager.QUAKE_P_WAVE ? String.format(java.util.Locale.US, "P波前兆 M%.1f", Float.valueOf(mag)) : "平静");
				sender.addChatMessage(new ChatComponentText("[Corebound] 构造地震：" + label + "（剩余 " + sec + " 秒） | 裂隙红利剩余：" + fis + " 秒"));
			} else {
				sender.addChatMessage(new ChatComponentText(getCommandUsage(sender)));
			}
		} else if("upwelling".equals(cat)) {
			if("start".equals(sub)) {
				int sec = args.length >= 3 ? parseIntBounded(sender, args[2], 10, 600) : 105;
				CoreboundPhenomenaManager.forceUpwellingState(world, CoreboundPhenomenaManager.UPWELL_ACTIVE, sec);
				sender.addChatMessage(new ChatComponentText("[Corebound] 已开启 L4 外核对流热涌（" + sec + " 秒）。"));
			} else if("warn".equals(sub)) {
				int sec = args.length >= 3 ? parseIntBounded(sender, args[2], 5, 180) : 20;
				CoreboundPhenomenaManager.forceUpwellingState(world, CoreboundPhenomenaManager.UPWELL_WARN, sec);
				sender.addChatMessage(new ChatComponentText("[Corebound] 已触发 L4 外核对流热涌前兆（" + sec + " 秒）。"));
			} else if("stop".equals(sub)) {
				CoreboundPhenomenaManager.forceUpwellingState(world, CoreboundPhenomenaManager.UPWELL_CALM, 0);
				sender.addChatMessage(new ChatComponentText("[Corebound] 已平息 L4 外核对流热涌。"));
			} else if("status".equals(sub)) {
				byte phase = CoreboundPhenomenaManager.getUpwellingPhase(world);
				int sec = CoreboundPhenomenaManager.getUpwellingSecondsLeft(world);
				String label = phase == CoreboundPhenomenaManager.UPWELL_ACTIVE ? "活跃中"
						: (phase == CoreboundPhenomenaManager.UPWELL_WARN ? "前兆中" : "平静");
				sender.addChatMessage(new ChatComponentText("[Corebound] L4 外核对流热涌：" + label + "（剩余 " + sec + " 秒）"));
			} else {
				sender.addChatMessage(new ChatComponentText(getCommandUsage(sender)));
			}
		} else if("campfire".equals(cat)) {
			if("trigger".equals(sub)) {
				if(!(sender instanceof EntityPlayer)) {
					sender.addChatMessage(new ChatComponentText("[Corebound] 该子命令需由玩家执行。"));
					return;
				}
				int count = CoreboundCampfireManager.debugTrigger(world, (EntityPlayer) sender);
				sender.addChatMessage(new ChatComponentText("[Corebound] 已强制触发「世界尽头的篝火」营火合奏与成就（解锁玩家数：" + count + "）。"));
			} else if("solo".equals(sub)) {
				if(!(sender instanceof EntityPlayer)) {
					sender.addChatMessage(new ChatComponentText("[Corebound] 该子命令需由玩家执行。"));
					return;
				}
				CoreboundCampfireManager.debugTriggerSolo(world, (EntityPlayer) sender);
				sender.addChatMessage(new ChatComponentText("[Corebound] 已强制触发「最后的烟火」单人独奏与成就。"));
			} else if("status".equals(sub)) {
				sender.addChatMessage(new ChatComponentText("[Corebound] 营火彩蛋：" + CoreboundCampfireManager.debugStatus(world)));
			} else if("reset".equals(sub)) {
				CoreboundCampfireManager.debugReset(world);
				sender.addChatMessage(new ChatComponentText("[Corebound] 已重置营火合奏状态与计数。"));
			} else {
				sender.addChatMessage(new ChatComponentText(getCommandUsage(sender)));
			}
		} else if("sunset6".equals(cat)) {
			com.makentmgreatagain.world.SunsetSixSavedData s6 = com.makentmgreatagain.world.SunsetSixSavedData.get(world);
			int[] anc = com.makentmgreatagain.world.AddonStructures.getCoreboundSunsetSixAnchor(world);
			if(s6.generated) {
				sender.addChatMessage(new ChatComponentText("[Corebound] 落日六号已生成：中心=("
						+ s6.centerX + ", " + s6.baseY + "~" + (s6.baseY + com.makentmgreatagain.world.SunsetSixSite.STRUCT_HEIGHT - 1)
						+ ", " + s6.centerZ + ")，锚点区块=(" + (anc[0] >> 4) + ", " + (anc[1] >> 4) + ")"));
			} else {
				sender.addChatMessage(new ChatComponentText("[Corebound] 落日六号尚未生成，唯一目标锚点=("
						+ (anc[0] + 7) + ", Y=2~31, " + (anc[1] + 8) + ")，区块=(" + (anc[0] >> 4) + ", " + (anc[1] >> 4) + ")"));
			}
		} else {
			sender.addChatMessage(new ChatComponentText(getCommandUsage(sender)));
		}
	}

	@Override
	@SuppressWarnings("rawtypes")
	public List addTabCompletionOptions(ICommandSender sender, String[] args) {
		if(args.length == 1) return getListOfStringsMatchingLastWord(args, "storm", "quake", "upwelling", "campfire", "sunset6", "rockburst", "blowout");
		if(args.length == 2) {
			if("storm".equalsIgnoreCase(args[0]) || "upwelling".equalsIgnoreCase(args[0])) {
				return getListOfStringsFromIterableMatchingLastWord(args, Arrays.asList("start", "warn", "stop", "status"));
			}
			if("campfire".equalsIgnoreCase(args[0])) {
				return getListOfStringsFromIterableMatchingLastWord(args, Arrays.asList("trigger", "solo", "status", "reset"));
			}
			if("quake".equalsIgnoreCase(args[0])) {
				return getListOfStringsFromIterableMatchingLastWord(args, Arrays.asList("start", "warn", "fissure", "stop", "status"));
			}
		}
		return null;
	}
}
