package com.makentmgreatagain.corebound;

import java.util.List;
import java.util.Locale;

import com.makentmgreatagain.MakeNTMGreatAgain;
import com.makentmgreatagain.ModCreativeTabs;
import com.makentmgreatagain.europa.EuropaCleanRoomManager;
import com.makentmgreatagain.europa.EuropaRoomAtmosphere;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.util.ChatComponentText;
import net.minecraft.util.ChatComponentTranslation;
import net.minecraft.util.EnumChatFormatting;
import net.minecraft.util.MathHelper;
import net.minecraft.util.StatCollector;
import net.minecraft.world.World;

/**
 * 「深地环境遥测仪（Handheld Corebound Telemetry Meter）」：
 * <ul>
 *   <li>与「随身大气检测仪」同源体验：只需随身放在背包或快捷栏内，即可在右上角激活「落日七号」深地遥测 HUD
 *       （模拟深度、地质层、环境温度、静压、室内外庇护状态与外核地磁暴预警）；</li>
 *   <li>右键主动采样：按需输出一次当前深度与环境参数读数，平时绝不向聊天栏刷屏。</li>
 * </ul>
 */
public class ItemCoreboundTelemetry extends Item {

	public ItemCoreboundTelemetry() {
		setUnlocalizedName("corebound_telemetry_meter");
		setTextureName(MakeNTMGreatAgain.MODID + ":corebound_telemetry_meter");
		setCreativeTab(ModCreativeTabs.TAB_GEAR);
		setMaxStackSize(1);
	}

	/** 判断玩家背包或快捷栏中是否携带深地环境遥测仪。 */
	public static boolean hasTelemetryInInventory(EntityPlayer player) {
		if(player == null || player.inventory == null || CoreboundBlocks.telemetry_meter == null) return false;
		ItemStack[] main = player.inventory.mainInventory;
		if(main == null) return false;
		for(int i = 0; i < main.length; i++) {
			ItemStack st = main[i];
			if(st != null && st.getItem() == CoreboundBlocks.telemetry_meter) {
				return true;
			}
		}
		return false;
	}

	@Override
	public ItemStack onItemRightClick(ItemStack stack, World world, EntityPlayer player) {
		if(!world.isRemote && player != null) {
			world.playSoundAtEntity(player, "hbm:item.techBoop", 0.9F, 1.05F);
			if(!CoreboundMode.isCoreboundWorld(world)) {
				ChatComponentTranslation msg = new ChatComponentTranslation("item.corebound_telemetry_meter.not_corebound");
				msg.getChatStyle().setColor(EnumChatFormatting.GRAY);
				player.addChatComponentMessage(msg);
				return stack;
			}
			int px = MathHelper.floor_double(player.posX);
			int pyEye = MathHelper.floor_double(player.posY + player.getEyeHeight());
			int pz = MathHelper.floor_double(player.posZ);
			int layer = CoreboundMode.getLayerAtY(MathHelper.floor_double(player.posY));
			int depthKm = CoreboundEnvironmentManager.computeSimulatedDepthKm(player.posY);
			float outdoorTemp = CoreboundThermalEngine.computeLocalOutdoorTempC(world, px, pyEye, pz);
			float outdoorBar = CoreboundEnvironmentManager.computeOutdoorPressureBar(player.posY);

			EuropaCleanRoomManager.RoomBoundsView view = EuropaCleanRoomManager.getRoomAndBoundsAt(world, px, pyEye, pz);
			EuropaRoomAtmosphere room = (view != null) ? view.atmosphere : null;

			int tempC = Math.round(room != null
					? CoreboundRoomPhysics.sampleRoomTempAtHeight(room, pyEye, view.minY, view.maxY, outdoorTemp)
					: outdoorTemp);
			float bar = outdoorBar;
			String shelterKey = "mnga.corebound.hud.shelter_outdoor";
			if(room != null) {
				float baseCap = Math.max(1000.0F, room.getBaseCapacity());
				float kpa = (room.getTotalGasMb() / baseCap) * EuropaRoomAtmosphere.STD_ATM_KPA;
				bar = kpa / 100.0F;
				if(room.getStatus() == EuropaRoomAtmosphere.STATUS_DEPRESSURIZING) {
					shelterKey = "mnga.corebound.hud.shelter_depressurizing";
				} else if(kpa < CoreboundRoomPhysics.ARTIFICIAL_VACUUM_MAX_KPA) {
					shelterKey = "mnga.corebound.hud.shelter_vacuum";
				} else {
					shelterKey = "mnga.corebound.hud.shelter_room";
				}
			}

			byte storm = CoreboundEnvironmentManager.getStormPhase(world);
			int stormSec = CoreboundEnvironmentManager.getStormSecondsLeft(world);
			byte quake = CoreboundPhenomenaManager.getQuakePhase(world);
			int quakeSec = CoreboundPhenomenaManager.getQuakeSecondsLeft(world);
			int fissureSec = CoreboundPhenomenaManager.getFissureBonusSecondsLeft(world);
			byte upwell = CoreboundPhenomenaManager.getUpwellingPhase(world);
			int upwellSec = CoreboundPhenomenaManager.getUpwellingSecondsLeft(world);

			ChatComponentTranslation layerComp = new ChatComponentTranslation("mnga.corebound.layer." + layer);
			layerComp.getChatStyle().setColor(EnumChatFormatting.AQUA);
			ChatComponentTranslation shelterComp = new ChatComponentTranslation(shelterKey);
			shelterComp.getChatStyle().setColor(room != null ? EnumChatFormatting.GREEN : EnumChatFormatting.YELLOW);
			ChatComponentText line = new ChatComponentText("[遥测] ");
			line.getChatStyle().setColor(EnumChatFormatting.GOLD);
			line.appendSibling(layerComp);
			line.appendSibling(new ChatComponentText(String.format(Locale.US,
					" (-%d km) | %d\u00B0C | %.2f bar | ", Integer.valueOf(depthKm), Integer.valueOf(tempC), Float.valueOf(bar))));
			line.appendSibling(shelterComp);
			if(storm == CoreboundEnvironmentManager.STORM_ACTIVE) {
				ChatComponentTranslation st = new ChatComponentTranslation("mnga.corebound.hud.storm_active", Integer.valueOf(stormSec));
				st.getChatStyle().setColor(EnumChatFormatting.LIGHT_PURPLE);
				line.appendSibling(new ChatComponentText(" | ")).appendSibling(st);
			} else if(storm == CoreboundEnvironmentManager.STORM_WARN) {
				ChatComponentTranslation st = new ChatComponentTranslation("mnga.corebound.hud.storm_warn", Integer.valueOf(stormSec));
				st.getChatStyle().setColor(EnumChatFormatting.YELLOW);
				line.appendSibling(new ChatComponentText(" | ")).appendSibling(st);
			}
			if(quake == CoreboundPhenomenaManager.QUAKE_MAIN_SHOCK) {
				ChatComponentTranslation qt = new ChatComponentTranslation("mnga.corebound.hud.quake_active", Integer.valueOf(quakeSec));
				qt.getChatStyle().setColor(EnumChatFormatting.RED);
				line.appendSibling(new ChatComponentText(" | ")).appendSibling(qt);
			} else if(quake == CoreboundPhenomenaManager.QUAKE_P_WAVE) {
				ChatComponentTranslation qt = new ChatComponentTranslation("mnga.corebound.hud.quake_warn", Integer.valueOf(quakeSec));
				qt.getChatStyle().setColor(EnumChatFormatting.GOLD);
				line.appendSibling(new ChatComponentText(" | ")).appendSibling(qt);
			}
			if(fissureSec > 0) {
				ChatComponentTranslation ft = new ChatComponentTranslation("mnga.corebound.hud.fissure_bonus", Integer.valueOf(fissureSec));
				ft.getChatStyle().setColor(EnumChatFormatting.GREEN);
				line.appendSibling(new ChatComponentText(" | ")).appendSibling(ft);
			}
			if(layer == 4 && upwell == CoreboundPhenomenaManager.UPWELL_ACTIVE) {
				ChatComponentTranslation ut = new ChatComponentTranslation("mnga.corebound.hud.upwelling_active", Integer.valueOf(upwellSec));
				ut.getChatStyle().setColor(EnumChatFormatting.RED);
				line.appendSibling(new ChatComponentText(" | ")).appendSibling(ut);
			} else if(layer == 4 && upwell == CoreboundPhenomenaManager.UPWELL_WARN) {
				ChatComponentTranslation ut = new ChatComponentTranslation("mnga.corebound.hud.upwelling_warn", Integer.valueOf(upwellSec));
				ut.getChatStyle().setColor(EnumChatFormatting.GOLD);
				line.appendSibling(new ChatComponentText(" | ")).appendSibling(ut);
			}
			player.addChatComponentMessage(line);
		}
		return stack;
	}

	@Override
	@SideOnly(Side.CLIENT)
	@SuppressWarnings({ "rawtypes", "unchecked" })
	public void addInformation(ItemStack stack, EntityPlayer player, List list, boolean ext) {
		list.add(EnumChatFormatting.GRAY + StatCollector.translateToLocal("item.corebound_telemetry_meter.desc"));
	}
}
