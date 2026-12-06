package com.makentmgreatagain.items;

import com.makentmgreatagain.tileentity.DeliveryRelayNetwork;
import com.makentmgreatagain.tileentity.TileEntityAtomicProbe;
import com.makentmgreatagain.tileentity.TileEntityFluidProbe;
import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.ChatComponentTranslation;
import net.minecraft.util.StatCollector;
import net.minecraft.world.World;

import java.util.List;

/**
 * 探头绑定器（支持一对多，全双语本地化）。
 */
public class ItemAtomicLinker extends Item {

	public static final int MODE_BIND = 0;
	public static final int MODE_DEBUG = 1;
	public static final int MODE_PREVIEW = 2;
	private static final String TAG_MODE = "linkerMode";
	private static final String TAG_DEBUG_FOCUS = "debugFocus";
	private static final String TAG_DEBUG_FOCUS_DIM = "debugFocusDim";
	private static final String TAG_DEBUG_FOCUS_X = "debugFocusX";
	private static final String TAG_DEBUG_FOCUS_Y = "debugFocusY";
	private static final String TAG_DEBUG_FOCUS_Z = "debugFocusZ";

	public ItemAtomicLinker() {
		this.setMaxStackSize(1);
	}

	public static int getMode(ItemStack stack) {
		if(stack == null || stack.stackTagCompound == null) return MODE_BIND;
		int m = stack.stackTagCompound.getInteger(TAG_MODE);
		return (m < MODE_BIND || m > MODE_PREVIEW) ? MODE_BIND : m;
	}

	public static void setMode(ItemStack stack, int mode) {
		if(stack == null) return;
		if(stack.stackTagCompound == null) stack.stackTagCompound = new NBTTagCompound();
		int clamped = (mode < MODE_BIND || mode > MODE_PREVIEW) ? MODE_BIND : mode;
		stack.stackTagCompound.setInteger(TAG_MODE, clamped);
		if(clamped != MODE_DEBUG) {
			clearDebugFocus(stack);
		}
	}

	public static boolean hasDebugFocus(ItemStack stack, int dim) {
		if(stack == null || stack.stackTagCompound == null) return false;
		NBTTagCompound tag = stack.stackTagCompound;
		return tag.getBoolean(TAG_DEBUG_FOCUS) && tag.getInteger(TAG_DEBUG_FOCUS_DIM) == dim;
	}

	public static int[] getDebugFocus(ItemStack stack) {
		if(stack == null || stack.stackTagCompound == null || !stack.stackTagCompound.getBoolean(TAG_DEBUG_FOCUS)) return null;
		NBTTagCompound tag = stack.stackTagCompound;
		return new int[] { tag.getInteger(TAG_DEBUG_FOCUS_X), tag.getInteger(TAG_DEBUG_FOCUS_Y), tag.getInteger(TAG_DEBUG_FOCUS_Z) };
	}

	public static void setDebugFocus(ItemStack stack, int dim, int x, int y, int z) {
		if(stack == null) return;
		if(stack.stackTagCompound == null) stack.stackTagCompound = new NBTTagCompound();
		NBTTagCompound tag = stack.stackTagCompound;
		tag.setBoolean(TAG_DEBUG_FOCUS, true);
		tag.setInteger(TAG_DEBUG_FOCUS_DIM, dim);
		tag.setInteger(TAG_DEBUG_FOCUS_X, x);
		tag.setInteger(TAG_DEBUG_FOCUS_Y, y);
		tag.setInteger(TAG_DEBUG_FOCUS_Z, z);
	}

	public static void clearDebugFocus(ItemStack stack) {
		if(stack == null || stack.stackTagCompound == null) return;
		NBTTagCompound tag = stack.stackTagCompound;
		tag.removeTag(TAG_DEBUG_FOCUS);
		tag.removeTag(TAG_DEBUG_FOCUS_DIM);
		tag.removeTag(TAG_DEBUG_FOCUS_X);
		tag.removeTag(TAG_DEBUG_FOCUS_Y);
		tag.removeTag(TAG_DEBUG_FOCUS_Z);
	}

	public static String getModeLangKey(int mode) {
		switch(mode) {
		case MODE_DEBUG:   return "mnga.linker.mode.debug";
		case MODE_PREVIEW: return "mnga.linker.mode.preview";
		default:           return "mnga.linker.mode.bind";
		}
	}

	@Override
	public ItemStack onItemRightClick(ItemStack stack, World world, EntityPlayer player) {
		if(!world.isRemote && player.isSneaking()) {
			int next = (getMode(stack) + 1) % 3;
			setMode(stack, next);
			player.addChatMessage(new ChatComponentTranslation("mnga.linker.chat.mode_changed",
					new ChatComponentTranslation(getModeLangKey(next))));
		}
		return stack;
	}

	@Override
	public boolean onItemUse(ItemStack stack, EntityPlayer player, World world, int x, int y, int z, int side, float hitX, float hitY, float hitZ) {
		int mode = getMode(stack);
		// 调试模式：右键任意探头只显示该探头的连接，再次右键同一探头恢复显示全部
		if(mode == MODE_DEBUG) {
			TileEntity te = world.getTileEntity(x, y, z);
			if(te instanceof TileEntityAtomicProbe || te instanceof TileEntityFluidProbe) {
				if(!world.isRemote) {
					int dim = world.provider.dimensionId;
					int[] cur = hasDebugFocus(stack, dim) ? getDebugFocus(stack) : null;
					if(cur != null && cur[0] == x && cur[1] == y && cur[2] == z) {
						clearDebugFocus(stack);
						player.addChatMessage(new ChatComponentTranslation("mnga.linker.chat.debug_focus_all"));
					} else {
						setDebugFocus(stack, dim, x, y, z);
						player.addChatMessage(new ChatComponentTranslation("mnga.linker.chat.debug_focus_single", x, y, z));
					}
				}
				return true;
			}
			return false;
		}

		// 仅绑定模式允许记录接收端 / 绑定 / 解绑；预览模式下不修改任何连接
		if(mode != MODE_BIND) return false;

		TileEntity te = world.getTileEntity(x, y, z);
		if(te instanceof TileEntityFluidProbe) {
			return handleFluidProbeUse(stack, player, world, x, y, z, (TileEntityFluidProbe) te);
		}
		if(!(te instanceof TileEntityAtomicProbe)) return false;
		if(world.isRemote) return true;

		TileEntityAtomicProbe probe = (TileEntityAtomicProbe) te;

		if(player.isSneaking()) {
			if(!probe.isReceiver) {
				probe.clearTargets();
				player.addChatMessage(new ChatComponentTranslation("mnga.linker.chat.unbound_all"));
			} else {
				player.addChatMessage(new ChatComponentTranslation("mnga.linker.chat.is_recv"));
			}
			return true;
		}

		if(probe.isReceiver) {
			if(stack.stackTagCompound == null) stack.stackTagCompound = new NBTTagCompound();
			stack.stackTagCompound.setInteger("rx", x);
			stack.stackTagCompound.setInteger("ry", y);
			stack.stackTagCompound.setInteger("rz", z);
			stack.stackTagCompound.setInteger("rdim", world.provider.dimensionId);
			stack.stackTagCompound.setBoolean("isFluid", false);
			player.addChatMessage(new ChatComponentTranslation("mnga.linker.chat.saved", x, y, z));
			return true;
		}

		if(stack.stackTagCompound == null || !stack.stackTagCompound.hasKey("rx") || stack.stackTagCompound.getBoolean("isFluid")) {
			player.addChatMessage(new ChatComponentTranslation("mnga.linker.chat.need_recv"));
			return true;
		}

		int rdim = stack.stackTagCompound.getInteger("rdim");
		if(rdim != world.provider.dimensionId) {
			player.addChatMessage(new ChatComponentTranslation("mnga.linker.chat.cross_dim"));
			return true;
		}

		int rx = stack.stackTagCompound.getInteger("rx");
		int ry = stack.stackTagCompound.getInteger("ry");
		int rz = stack.stackTagCompound.getInteger("rz");
		if(rx == x && ry == y && rz == z) {
			player.addChatMessage(new ChatComponentTranslation("mnga.linker.chat.self"));
			return true;
		}

		boolean added = probe.addTarget(rx, ry, rz);
		if(!added) {
			player.addChatMessage(new ChatComponentTranslation("mnga.linker.chat.exists", TileEntityAtomicProbe.MAX_TARGETS));
			return true;
		}

		double dist = Math.sqrt((rx - x) * (rx - x) + (ry - y) * (ry - y) + (rz - z) * (rz - z));
		TileEntity recvTe = world.blockExists(rx, ry, rz) ? world.getTileEntity(rx, ry, rz) : null;
		DeliveryRelayNetwork.RouteResult route = (recvTe instanceof TileEntityAtomicProbe)
				? DeliveryRelayNetwork.findRoute(probe, (TileEntityAtomicProbe) recvTe)
				: null;

		if(route != null && !route.relayCoords.isEmpty()) {
			player.addChatMessage(new ChatComponentTranslation(
					"mnga.linker.chat.bound_relay",
					route.relayCoords.size(),
					String.format("%.1f", route.totalDistance)));
		} else if(route != null) {
			player.addChatMessage(new ChatComponentTranslation(
					"mnga.linker.chat.bound_ok",
					probe.targets.size(), rx, ry, rz,
					String.format("%.1f", dist), String.format("%.0f", probe.getMaxRange())));
		} else if(dist <= probe.getMaxRange()) {
			player.addChatMessage(new ChatComponentTranslation(
					"mnga.linker.chat.bound_angle", rx, ry, rz));
		} else {
			player.addChatMessage(new ChatComponentTranslation(
					"mnga.linker.chat.bound_far",
					probe.targets.size(), rx, ry, rz,
					String.format("%.1f", dist), String.format("%.0f", probe.getMaxRange())));
		}
		return true;
	}

	private boolean handleFluidProbeUse(ItemStack stack, EntityPlayer player, World world, int x, int y, int z, TileEntityFluidProbe probe) {
		if(world.isRemote) return true;
		if(player.isSneaking()) {
			if(!probe.isReceiver) {
				probe.clearTargets();
				player.addChatMessage(new ChatComponentTranslation("mnga.linker.chat.unbound_all"));
			} else {
				player.addChatMessage(new ChatComponentTranslation("mnga.linker.chat.is_recv"));
			}
			return true;
		}
		if(probe.isReceiver) {
			if(stack.stackTagCompound == null) stack.stackTagCompound = new NBTTagCompound();
			stack.stackTagCompound.setInteger("rx", x);
			stack.stackTagCompound.setInteger("ry", y);
			stack.stackTagCompound.setInteger("rz", z);
			stack.stackTagCompound.setInteger("rdim", world.provider.dimensionId);
			stack.stackTagCompound.setBoolean("isFluid", true);
			player.addChatMessage(new ChatComponentTranslation("mnga.linker.chat.saved", x, y, z));
			return true;
		}
		if(stack.stackTagCompound == null || !stack.stackTagCompound.hasKey("rx") || !stack.stackTagCompound.getBoolean("isFluid")) {
			player.addChatMessage(new ChatComponentTranslation("mnga.linker.chat.need_recv"));
			return true;
		}
		int rdim = stack.stackTagCompound.getInteger("rdim");
		if(rdim != world.provider.dimensionId) {
			player.addChatMessage(new ChatComponentTranslation("mnga.linker.chat.cross_dim"));
			return true;
		}
		int rx = stack.stackTagCompound.getInteger("rx");
		int ry = stack.stackTagCompound.getInteger("ry");
		int rz = stack.stackTagCompound.getInteger("rz");
		if(rx == x && ry == y && rz == z) {
			player.addChatMessage(new ChatComponentTranslation("mnga.linker.chat.self"));
			return true;
		}
		boolean added = probe.addTarget(rx, ry, rz);
		if(!added) {
			player.addChatMessage(new ChatComponentTranslation("mnga.linker.chat.exists", TileEntityFluidProbe.MAX_TARGETS));
			return true;
		}
		double dist = Math.sqrt((rx - x) * (rx - x) + (ry - y) * (ry - y) + (rz - z) * (rz - z));
		TileEntity recvTe = world.blockExists(rx, ry, rz) ? world.getTileEntity(rx, ry, rz) : null;
		DeliveryRelayNetwork.RouteResult route = (recvTe instanceof TileEntityFluidProbe)
				? DeliveryRelayNetwork.findFluidRoute(probe, (TileEntityFluidProbe) recvTe)
				: null;
		if(route != null && !route.relayCoords.isEmpty()) {
			player.addChatMessage(new ChatComponentTranslation("mnga.linker.chat.bound_relay", route.relayCoords.size(), String.format("%.1f", route.totalDistance)));
		} else if(route != null) {
			player.addChatMessage(new ChatComponentTranslation("mnga.linker.chat.bound_ok", probe.targets.size(), rx, ry, rz, String.format("%.1f", dist), String.format("%.0f", probe.getMaxRange())));
		} else if(dist <= probe.getMaxRange()) {
			player.addChatMessage(new ChatComponentTranslation("mnga.linker.chat.bound_angle", rx, ry, rz));
		} else {
			player.addChatMessage(new ChatComponentTranslation("mnga.linker.chat.bound_far", probe.targets.size(), rx, ry, rz, String.format("%.1f", dist), String.format("%.0f", probe.getMaxRange())));
		}
		return true;
	}

	@Override
	@SideOnly(Side.CLIENT)
	@SuppressWarnings({ "unchecked", "rawtypes" })
	public void addInformation(ItemStack stack, EntityPlayer player, List list, boolean ext) {
		int mode = getMode(stack);
		list.add(StatCollector.translateToLocalFormatted("mnga.linker.tooltip.mode",
				StatCollector.translateToLocal(getModeLangKey(mode))));
		list.add(StatCollector.translateToLocal("mnga.linker.tooltip.1"));
		list.add(StatCollector.translateToLocal("mnga.linker.tooltip.2"));
		list.add(StatCollector.translateToLocal("mnga.linker.tooltip.mode_switch"));
		if(stack.stackTagCompound != null && stack.stackTagCompound.hasKey("rx")) {
			int rx = stack.stackTagCompound.getInteger("rx");
			int ry = stack.stackTagCompound.getInteger("ry");
			int rz = stack.stackTagCompound.getInteger("rz");
			list.add(StatCollector.translateToLocalFormatted("mnga.linker.tooltip.saved", rx, ry, rz));
		}
	}
}
