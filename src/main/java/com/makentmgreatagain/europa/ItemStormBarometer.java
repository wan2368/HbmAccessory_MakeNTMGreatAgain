package com.makentmgreatagain.europa;

import java.util.List;

import com.makentmgreatagain.MakeNTMGreatAgain;
import com.makentmgreatagain.ModCreativeTabs;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.util.ChatComponentTranslation;
import net.minecraft.util.EnumChatFormatting;
import net.minecraft.util.StatCollector;
import net.minecraft.world.World;

/**
 * HBM 勘探仪风格「气象探测预警仪」(Barometric Storm Detector)：
 * <ul>
 *   <li>右键读取当前大气压（kPa）与预计风暴来袭时间（按本轮风暴误差因子附带最多 ±25% 测算误差）；</li>
 *   <li>预警与风暴期间同时播报来风方向；</li>
 *   <li>风暴已经爆发时绝不显示具体结束时间，保持未知压迫感。</li>
 * </ul>
 */
public class ItemStormBarometer extends Item {

	public ItemStormBarometer() {
		setUnlocalizedName("storm_barometer");
		setTextureName(MakeNTMGreatAgain.MODID + ":storm_barometer");
		setCreativeTab(ModCreativeTabs.TAB_GEAR);
		setMaxStackSize(1);
	}

	@Override
	public ItemStack onItemRightClick(ItemStack stack, World world, EntityPlayer player) {
		world.playSoundAtEntity(player, "hbm:item.techBleep", 1.0F, 1.0F);
		player.swingItem();

		if(!world.isRemote) {
			if(!EuropaLostMode.isEuropaWorld(world)) {
				sendLine(player, EnumChatFormatting.GOLD, "item.storm_barometer.header");
				sendLine(player, EnumChatFormatting.AQUA, "item.storm_barometer.pressure", "101.3");
				sendLine(player, EnumChatFormatting.GRAY, "item.storm_barometer.no_storm");
				return stack;
			}

			EuropaStormManager.StormData data = EuropaStormManager.getData(world);
			if(data == null) return stack;

			float pressure = EuropaStormManager.computePressureKpa(data, world.getTotalWorldTime());
			String pressStr = String.format("%.1f", Float.valueOf(pressure));

			sendLine(player, EnumChatFormatting.GOLD, "item.storm_barometer.header");
			if(data.state == EuropaStormManager.STATE_STORM) {
				sendLine(player, EnumChatFormatting.RED, "item.storm_barometer.pressure_low", pressStr);
				ChatComponentTranslation dirComp = new ChatComponentTranslation(
						EuropaStormManager.getWindDirectionLangKey(data.windAngle));
				sendLine(player, EnumChatFormatting.RED, "item.storm_barometer.active", dirComp);
			} else {
				// 计算距离下次风暴爆发的真实剩余 tick，再乘以本轮误差因子（[0.75..1.25]，最大误差 <= 25%）
				long realRemTicks;
				if(data.state == EuropaStormManager.STATE_WARNING) {
					realRemTicks = Math.max(0L, data.stateDuration - data.stateElapsed);
				} else {
					long calmRem = Math.max(0L, data.stateDuration - data.stateElapsed);
					realRemTicks = calmRem + EuropaStormManager.getPlanetaryDayTicks(world);
				}
				float err = data.forecastErrorFactor;
				if(err < 0.75F || err > 1.25F) err = 1.0F;
				long estSec = Math.max(10L, Math.round((realRemTicks / 20.0D) * err));

				EnumChatFormatting pCol = (data.state == EuropaStormManager.STATE_WARNING)
						? EnumChatFormatting.YELLOW : EnumChatFormatting.AQUA;
				String pKey = (data.state == EuropaStormManager.STATE_WARNING)
						? "item.storm_barometer.pressure_drop" : "item.storm_barometer.pressure";
				sendLine(player, pCol, pKey, pressStr);

				String etaStr = formatApproxTime(estSec);
				if(data.state == EuropaStormManager.STATE_WARNING) {
					ChatComponentTranslation dirComp = new ChatComponentTranslation(
							EuropaStormManager.getWindDirectionLangKey(data.windAngle));
					sendLine(player, EnumChatFormatting.YELLOW, "item.storm_barometer.eta_warn", etaStr, dirComp);
				} else {
					sendLine(player, EnumChatFormatting.GREEN, "item.storm_barometer.eta_calm", etaStr);
				}
			}
		}
		return stack;
	}

	private static String formatApproxTime(long totalSeconds) {
		long mins = totalSeconds / 60L;
		long secs = totalSeconds % 60L;
		if(mins >= 60L) {
			long hours = mins / 60L;
			long remMins = mins % 60L;
			return StatCollector.translateToLocalFormatted("item.storm_barometer.time_hm",
					Long.valueOf(hours), Long.valueOf(remMins));
		}
		if(mins >= 1L) {
			return StatCollector.translateToLocalFormatted("item.storm_barometer.time_ms",
					Long.valueOf(mins), Long.valueOf(secs));
		}
		return StatCollector.translateToLocalFormatted("item.storm_barometer.time_s", Long.valueOf(secs));
	}

	private static void sendLine(EntityPlayer player, EnumChatFormatting color, String key, Object... args) {
		ChatComponentTranslation msg = new ChatComponentTranslation(key, args);
		msg.getChatStyle().setColor(color);
		player.addChatComponentMessage(msg);
	}

	@Override
	@SideOnly(Side.CLIENT)
	@SuppressWarnings({ "rawtypes", "unchecked" })
	public void addInformation(ItemStack stack, EntityPlayer player, List list, boolean ext) {
		list.add(EnumChatFormatting.GRAY + StatCollector.translateToLocal("item.storm_barometer.desc1"));
	}
}
