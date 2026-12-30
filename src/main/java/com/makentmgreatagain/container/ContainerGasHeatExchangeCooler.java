package com.makentmgreatagain.container;

import com.hbm.inventory.SlotTakeOnly;
import com.makentmgreatagain.tileentity.TileEntityGasHeatExchangeCooler;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.InventoryPlayer;
import net.minecraft.inventory.Container;
import net.minecraft.inventory.Slot;
import net.minecraft.item.ItemStack;

/** 气体吸收冷却塔容器（对应 gui_gas_heat_exchange_cooler.png 实测槽位坐标）。 */
public class ContainerGasHeatExchangeCooler extends Container {

	private final TileEntityGasHeatExchangeCooler cooler;

	public ContainerGasHeatExchangeCooler(InventoryPlayer invPlayer, TileEntityGasHeatExchangeCooler te) {
		this.cooler = te;

		// 槽 0：固态冷媒 / 流体识别码；槽 1：输出；槽 2：电池
		this.addSlotToContainer(new Slot(te, TileEntityGasHeatExchangeCooler.SLOT_INPUT, 36, 32));
		this.addSlotToContainer(new SlotTakeOnly(te, TileEntityGasHeatExchangeCooler.SLOT_OUTPUT, 88, 32));
		this.addSlotToContainer(new Slot(te, TileEntityGasHeatExchangeCooler.SLOT_BATTERY, 150, 54));

		// 玩家背包 3×9 (8, 101)
		for(int row = 0; row < 3; row++) {
			for(int col = 0; col < 9; col++) {
				this.addSlotToContainer(new Slot(invPlayer, col + row * 9 + 9, 8 + col * 18, 101 + row * 18));
			}
		}
		// 玩家快捷栏 (8, 159)
		for(int col = 0; col < 9; col++) {
			this.addSlotToContainer(new Slot(invPlayer, col, 8 + col * 18, 159));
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
				if(this.cooler.isItemValidForSlot(TileEntityGasHeatExchangeCooler.SLOT_BATTERY, orig)) {
					if(!this.mergeItemStack(orig, 2, 3, false)) return null;
				} else if(this.cooler.isItemValidForSlot(TileEntityGasHeatExchangeCooler.SLOT_INPUT, orig)) {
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
		return this.cooler.isUseableByPlayer(player);
	}
}
