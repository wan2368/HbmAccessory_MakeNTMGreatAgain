package com.makentmgreatagain.container;

import com.hbm.inventory.SlotTakeOnly;
import com.makentmgreatagain.tileentity.TileEntityGasCollectionTower;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.InventoryPlayer;
import net.minecraft.inventory.Container;
import net.minecraft.inventory.Slot;
import net.minecraft.item.ItemStack;

/** 气体收集塔容器（对应 gui_gas_collection_tower.png 实测槽位坐标）。 */
public class ContainerGasCollectionTower extends Container {

	private final TileEntityGasCollectionTower tower;

	public ContainerGasCollectionTower(InventoryPlayer invPlayer, TileEntityGasCollectionTower te) {
		this.tower = te;

		// 槽 0：吸收剂/识别码；槽 1：副产输出；槽 2：电池
		this.addSlotToContainer(new Slot(te, TileEntityGasCollectionTower.SLOT_INPUT, 31, 35));
		this.addSlotToContainer(new SlotTakeOnly(te, TileEntityGasCollectionTower.SLOT_OUTPUT, 91, 35));
		this.addSlotToContainer(new Slot(te, TileEntityGasCollectionTower.SLOT_BATTERY, 152, 61));

		// 玩家背包 3×9 (8, 107)
		for(int row = 0; row < 3; row++) {
			for(int col = 0; col < 9; col++) {
				this.addSlotToContainer(new Slot(invPlayer, col + row * 9 + 9, 8 + col * 18, 107 + row * 18));
			}
		}
		// 玩家快捷栏 (8, 165)
		for(int col = 0; col < 9; col++) {
			this.addSlotToContainer(new Slot(invPlayer, col, 8 + col * 18, 165));
		}
	}

	@Override
	public ItemStack transferStackInSlot(EntityPlayer player, int index) {
		ItemStack copy = null;
		Slot slot = (Slot) this.inventorySlots.get(index);
		if(slot != null && slot.getHasStack()) {
			ItemStack orig = slot.getStack();
			copy = orig.copy();
			if(index < 3) {
				if(!this.mergeItemStack(orig, 3, this.inventorySlots.size(), true)) {
					return null;
				}
			} else {
				if(this.tower.isItemValidForSlot(TileEntityGasCollectionTower.SLOT_BATTERY, orig)) {
					if(!this.mergeItemStack(orig, 2, 3, false)) return null;
				} else if(this.tower.isItemValidForSlot(TileEntityGasCollectionTower.SLOT_INPUT, orig)) {
					if(!this.mergeItemStack(orig, 0, 1, false)) return null;
				} else {
					return null;
				}
			}
			if(orig.stackSize == 0) slot.putStack(null);
			else slot.onSlotChanged();
		}
		return copy;
	}

	@Override
	public boolean canInteractWith(EntityPlayer player) {
		return this.tower.isUseableByPlayer(player);
	}
}
