package com.makentmgreatagain.inventory;

import com.hbm.inventory.SlotTakeOnly;
import com.hbm.items.machine.ItemRTGPellet;
import com.makentmgreatagain.init.ModItems;
import com.makentmgreatagain.tileentity.TileEntityTachyonTransitionSystem;

import api.hbm.energymk2.IBatteryItem;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.InventoryPlayer;
import net.minecraft.inventory.Container;
import net.minecraft.inventory.Slot;
import net.minecraft.item.ItemStack;

/**
 * 快子诱导核跃迁系统 Container（已移除流体识别码槽位，强制冷凝胶 + 离子凝胶双槽）。
 */
public class ContainerTachyonTransitionSystem extends Container {

	private final TileEntityTachyonTransitionSystem tile;

	public ContainerTachyonTransitionSystem(InventoryPlayer invPlayer, TileEntityTachyonTransitionSystem te) {
		this.tile = te;

		// 0: 快子胶囊 / 超光速粒子胶囊输入槽（对应 TE 槽 1）
		this.addSlotToContainer(new Slot(te, 1, 52, 16));
		// 1: 空胶囊输出槽（只取不放，对应 TE 槽 2）
		this.addSlotToContainer(new SlotTakeOnly(te, 2, 52, 52));

		// 2..7: 中央 2×3 靶丸反应槽（对应 TE 槽 3..8）
		for(int row = 0; row < 3; row++) {
			for(int col = 0; col < 2; col++) {
				this.addSlotToContainer(new Slot(te, 3 + row * 2 + col, 96 + col * 18, 16 + row * 18));
			}
		}

		// 8: 右侧电池充电槽（对应 TE 槽 9）
		this.addSlotToContainer(new Slot(te, 9, 198, 69));

		// 玩家背包（3×9）
		for(int row = 0; row < 3; row++) {
			for(int col = 0; col < 9; col++) {
				this.addSlotToContainer(new Slot(invPlayer, col + row * 9 + 9, 31 + col * 18, 115 + row * 18));
			}
		}

		// 玩家快捷栏（1×9）
		for(int col = 0; col < 9; col++) {
			this.addSlotToContainer(new Slot(invPlayer, col, 31 + col * 18, 173));
		}
	}

	@Override
	public boolean canInteractWith(EntityPlayer player) {
		return tile.isUseableByPlayer(player);
	}

	@Override
	public ItemStack transferStackInSlot(EntityPlayer player, int index) {
		ItemStack copy = null;
		Slot slot = (Slot) this.inventorySlots.get(index);

		if(slot != null && slot.getHasStack()) {
			ItemStack stack = slot.getStack();
			copy = stack.copy();

			if(index < 9) {
				if(!this.mergeItemStack(stack, 9, this.inventorySlots.size(), true)) {
					return null;
				}
			} else {
				if(stack.getItem() == ModItems.tachyon_capsule || stack.getItem() == com.hbm.items.ModItems.particle_tachyon) {
					if(!this.mergeItemStack(stack, 0, 1, false)) return null;
				} else if(stack.getItem() instanceof ItemRTGPellet) {
					if(!this.mergeItemStack(stack, 2, 8, false)) return null;
				} else if(stack.getItem() instanceof IBatteryItem) {
					if(!this.mergeItemStack(stack, 8, 9, false)) return null;
				} else {
					return null;
				}
			}

			if(stack.stackSize == 0) {
				slot.putStack(null);
			} else {
				slot.onSlotChanged();
			}
		}
		return copy;
	}
}
