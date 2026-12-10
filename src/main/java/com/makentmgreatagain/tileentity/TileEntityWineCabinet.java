package com.makentmgreatagain.tileentity;

import java.util.ArrayList;
import java.util.List;

import com.makentmgreatagain.brew.BrewData;
import com.makentmgreatagain.items.ItemIndustrialBottle;

import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;
import net.minecraft.network.NetworkManager;
import net.minecraft.network.Packet;
import net.minecraft.network.play.server.S35PacketUpdateTileEntity;
import net.minecraft.tileentity.TileEntity;
import net.minecraftforge.common.util.Constants;

/**
 * 藏酒柜 TileEntity：单格可存放 2 瓶酒（左槽 0 / 右槽 1），纯储藏展示，绝不进行任何自然陈酿或发酵。
 */
public class TileEntityWineCabinet extends TileEntity {

	public static final int SLOT_COUNT = 2;

	private final ItemStack[] slots = new ItemStack[SLOT_COUNT];
	private boolean broken = false;

	/** 纯静态储藏陈列，关闭每刻更新，既省性能又严格保证藏酒柜内绝不发生自然陈酿。 */
	@Override
	public boolean canUpdate() {
		return false;
	}

	@Override
	public boolean shouldRenderInPass(int pass) {
		return pass == 0 || pass == 1;
	}

	public ItemStack getBottle(int slot) {
		if(slot < 0 || slot >= SLOT_COUNT) return null;
		return slots[slot];
	}

	public BrewData getBrewData(int slot) {
		ItemStack st = getBottle(slot);
		if(!ItemIndustrialBottle.isFilled(st)) return null;
		return BrewData.fromStack(st);
	}

	public int getBottleCount() {
		int c = 0;
		for(int i = 0; i < SLOT_COUNT; i++) {
			if(slots[i] != null) c++;
		}
		return c;
	}

	public int getCherenkovCount() {
		int c = 0;
		for(int i = 0; i < SLOT_COUNT; i++) {
			BrewData d = getBrewData(i);
			if(d != null && d.cherenkovGlow && !d.blindLabel) c++;
		}
		return c;
	}

	/** 判断酒瓶是否为独占整格酒柜的「9号套餐」超大瓶。 */
	public static boolean isMegaBottle(ItemStack stack) {
		if(!ItemIndustrialBottle.isFilled(stack)) return false;
		BrewData d = BrewData.fromStack(stack);
		return d != null && !d.blindLabel && "9号套餐".equals(d.autoName);
	}

	/** 优先放入点击一侧的空槽，若该侧已满则尝试另一侧空槽；9号套餐独占整格酒柜（仅限 1 瓶，不能与其他酒混放）。 */
	public boolean tryInsertBottle(int preferredSlot, ItemStack stack) {
		if(stack == null || !(stack.getItem() instanceof ItemIndustrialBottle)) return false;
		for(int i = 0; i < SLOT_COUNT; i++) {
			if(isMegaBottle(slots[i])) return false;
		}
		boolean incomingMega = isMegaBottle(stack);
		if(incomingMega && getBottleCount() > 0) return false;

		int target = incomingMega ? 0
				: ((preferredSlot >= 0 && preferredSlot < SLOT_COUNT && slots[preferredSlot] == null) ? preferredSlot : -1);
		if(target < 0) {
			for(int i = 0; i < SLOT_COUNT; i++) {
				if(slots[i] == null) {
					target = i;
					break;
				}
			}
		}
		if(target < 0) return false;
		ItemStack single = stack.copy();
		single.stackSize = 1;
		slots[target] = single;
		broken = false;
		syncChange();
		return true;
	}

	/** 优先取出点击一侧的酒瓶，若该侧为空则取另一侧。 */
	public ItemStack popBottle(int preferredSlot) {
		int target = (preferredSlot >= 0 && preferredSlot < SLOT_COUNT && slots[preferredSlot] != null)
				? preferredSlot : -1;
		if(target < 0) {
			for(int i = SLOT_COUNT - 1; i >= 0; i--) {
				if(slots[i] != null) {
					target = i;
					break;
				}
			}
		}
		if(target < 0) return null;
		ItemStack out = slots[target];
		slots[target] = null;
		syncChange();
		return out.copy();
	}

	/** 手持纸右键藏酒柜内的有标酒瓶：直接包成无标盲盒瓶。 */
	public boolean tryBlindBottle(int preferredSlot) {
		int[] order = (preferredSlot == 1) ? new int[] { 1, 0 } : new int[] { 0, 1 };
		for(int i = 0; i < order.length; i++) {
			int idx = order[i];
			ItemStack st = slots[idx];
			if(!ItemIndustrialBottle.isFilled(st)) continue;
			BrewData d = BrewData.fromStack(st);
			if(d == null || d.blindLabel) continue;
			d.blindLabel = true;
			d.writeToStack(st);
			if(st.hasTagCompound() && st.stackTagCompound.hasKey("display", 10)) {
				st.stackTagCompound.getCompoundTag("display").removeTag("Name");
			}
			syncChange();
			return true;
		}
		return false;
	}

	public List<ItemStack> extractAllForBreak() {
		List<ItemStack> list = new ArrayList<ItemStack>(SLOT_COUNT);
		if(broken) return list;
		broken = true;
		for(int i = 0; i < SLOT_COUNT; i++) {
			if(slots[i] != null) {
				list.add(slots[i].copy());
				slots[i] = null;
			}
		}
		return list;
	}

	private void syncChange() {
		markDirty();
		if(worldObj != null) {
			worldObj.markBlockForUpdate(xCoord, yCoord, zCoord);
			worldObj.func_147451_t(xCoord, yCoord, zCoord);
			worldObj.func_147453_f(xCoord, yCoord, zCoord, getBlockType());
		}
	}

	@Override
	public void writeToNBT(NBTTagCompound nbt) {
		super.writeToNBT(nbt);
		NBTTagList list = new NBTTagList();
		for(int i = 0; i < SLOT_COUNT; i++) {
			if(slots[i] == null) continue;
			NBTTagCompound entry = new NBTTagCompound();
			entry.setByte("slot", (byte) i);
			NBTTagCompound itemTag = new NBTTagCompound();
			slots[i].writeToNBT(itemTag);
			entry.setTag("item", itemTag);
			list.appendTag(entry);
		}
		nbt.setTag("slots", list);
	}

	@Override
	public void readFromNBT(NBTTagCompound nbt) {
		super.readFromNBT(nbt);
		for(int i = 0; i < SLOT_COUNT; i++) {
			slots[i] = null;
		}
		if(nbt.hasKey("slots", Constants.NBT.TAG_LIST)) {
			NBTTagList list = nbt.getTagList("slots", Constants.NBT.TAG_COMPOUND);
			for(int i = 0; i < list.tagCount(); i++) {
				NBTTagCompound entry = list.getCompoundTagAt(i);
				int slot = entry.getByte("slot");
				if(slot >= 0 && slot < SLOT_COUNT) {
					slots[slot] = ItemStack.loadItemStackFromNBT(entry.getCompoundTag("item"));
				}
			}
		}
	}

	@Override
	public Packet getDescriptionPacket() {
		NBTTagCompound nbt = new NBTTagCompound();
		writeToNBT(nbt);
		return new S35PacketUpdateTileEntity(xCoord, yCoord, zCoord, 0, nbt);
	}

	@Override
	public void onDataPacket(NetworkManager net, S35PacketUpdateTileEntity packet) {
		readFromNBT(packet.func_148857_g());
		if(worldObj != null) {
			worldObj.markBlockForUpdate(xCoord, yCoord, zCoord);
			worldObj.func_147451_t(xCoord, yCoord, zCoord);
		}
	}
}
