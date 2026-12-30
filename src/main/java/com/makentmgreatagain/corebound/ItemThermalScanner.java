package com.makentmgreatagain.corebound;

import java.util.List;

import com.makentmgreatagain.MakeNTMGreatAgain;
import com.makentmgreatagain.ModCreativeTabs;
import com.makentmgreatagain.europa.EuropaCleanRoomManager;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.ChatComponentTranslation;
import net.minecraft.util.EnumChatFormatting;
import net.minecraft.util.MathHelper;
import net.minecraft.util.StatCollector;
import net.minecraft.world.World;

/**
 * 「热源探测仪（Handheld Thermal Scanner）」：
 * <ul>
 *   <li><b>主手持用</b>：屏幕右侧居中显示紧凑 2D 平视实时热成像取景框（识别视野内墙面、冷源、热源与准星点温）；</li>
 *   <li><b>右键</b>：在聊天栏简洁显示当前位置温度读数（不列出机器清单，无潜行右键）；</li>
 *   <li><b>随身超温警示音</b>：放于背包/快捷栏时，当所处位置实际温度 ≥ 125°C 时低频轻响警示。</li>
 * </ul>
 */
public class ItemThermalScanner extends Item {

	private static final long SCAN_COOLDOWN_TICKS = 15L;

	public ItemThermalScanner() {
		setUnlocalizedName("corebound_thermal_scanner");
		setTextureName(MakeNTMGreatAgain.MODID + ":corebound_thermal_scanner");
		setCreativeTab(ModCreativeTabs.TAB_GEAR);
		setMaxStackSize(1);
	}

	@Override
	public void onUpdate(ItemStack stack, World world, Entity entity, int slot, boolean inHand) {
		if(world == null || world.isRemote || !(entity instanceof EntityPlayer)) return;
		if(!CoreboundMode.isCoreboundWorld(world)) return;
		if((world.getTotalWorldTime() % 40L) != 0L) return;

		EntityPlayer player = (EntityPlayer) entity;
		if(!isFirstScannerSlot(player, slot)) return;

		int px = MathHelper.floor_double(player.posX);
		int pyEye = MathHelper.floor_double(player.posY + player.getEyeHeight());
		int pz = MathHelper.floor_double(player.posZ);
		float outdoorTemp = CoreboundThermalEngine.computeLocalOutdoorTempC(world, px, pyEye, pz);
		EuropaCleanRoomManager.RoomBoundsView view = EuropaCleanRoomManager.getRoomAndBoundsAt(world, px, pyEye, pz);
		float effTemp = (view != null && view.atmosphere != null)
				? CoreboundThermalEngine.queryRoomTempAt(world, px, pyEye, pz, view, outdoorTemp)
				: outdoorTemp;

		if(effTemp >= 240.0F) {
			world.playSoundAtEntity(player, "hbm:item.techBleep", 0.42F, 1.50F);
		} else if(effTemp >= 125.0F) {
			world.playSoundAtEntity(player, "hbm:item.techBleep", 0.28F, 1.15F);
		}
	}

	private static boolean isFirstScannerSlot(EntityPlayer player, int slot) {
		ItemStack[] main = player.inventory.mainInventory;
		for(int i = 0; i < slot && i < main.length; i++) {
			if(main[i] != null && main[i].getItem() == CoreboundBlocks.thermal_scanner) {
				return false;
			}
		}
		return true;
	}

	@Override
	public ItemStack onItemRightClick(ItemStack stack, World world, EntityPlayer player) {
		if(world == null || world.isRemote || player == null) return stack;
		// 去掉潜行右键功能
		if(player.isSneaking()) return stack;

		long now = world.getTotalWorldTime();
		if(stack.stackTagCompound == null) stack.stackTagCompound = new NBTTagCompound();
		long last = stack.stackTagCompound.getLong("lastThermalScan");
		if(now - last < SCAN_COOLDOWN_TICKS && now >= last) {
			return stack;
		}
		stack.stackTagCompound.setLong("lastThermalScan", now);

		world.playSoundAtEntity(player, "hbm:item.techBoop", 0.90F, 1.15F);

		int px = MathHelper.floor_double(player.posX);
		int pyEye = MathHelper.floor_double(player.posY + player.getEyeHeight());
		int pz = MathHelper.floor_double(player.posZ);

		if(!CoreboundMode.isCoreboundWorld(world)) {
			sendLine(player, EnumChatFormatting.GREEN, "item.corebound_thermal_scanner.report.current_outdoor", Integer.valueOf(22));
			return stack;
		}

		float outdoorTemp = CoreboundThermalEngine.computeLocalOutdoorTempC(world, px, pyEye, pz);
		EuropaCleanRoomManager.RoomBoundsView view = EuropaCleanRoomManager.getRoomAndBoundsAt(world, px, pyEye, pz);
		if(view != null && view.atmosphere != null && view.cells != null && !view.cells.isEmpty()) {
			float roomTemp = CoreboundThermalEngine.queryRoomTempAt(world, px, pyEye, pz, view, outdoorTemp);
			EnumChatFormatting col = roomTemp >= 125.0F ? EnumChatFormatting.RED
					: (roomTemp >= 75.0F ? EnumChatFormatting.GOLD : EnumChatFormatting.GREEN);
			sendLine(player, col, "item.corebound_thermal_scanner.report.current_indoor",
					Integer.valueOf(Math.round(roomTemp)),
					Integer.valueOf(Math.round(outdoorTemp)));
		} else {
			EnumChatFormatting col = outdoorTemp >= 125.0F ? EnumChatFormatting.RED
					: (outdoorTemp >= 75.0F ? EnumChatFormatting.GOLD : EnumChatFormatting.YELLOW);
			sendLine(player, col, "item.corebound_thermal_scanner.report.current_outdoor",
					Integer.valueOf(Math.round(outdoorTemp)));
		}
		return stack;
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
		list.add(EnumChatFormatting.GRAY + StatCollector.translateToLocal("item.corebound_thermal_scanner.desc1"));
		list.add(EnumChatFormatting.DARK_GRAY + StatCollector.translateToLocal("item.corebound_thermal_scanner.desc2"));
	}
}
