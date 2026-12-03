package com.makentmgreatagain.container;

import com.hbm.inventory.SlotUpgrade;
import com.hbm.items.machine.IItemFluidIdentifier;
import com.makentmgreatagain.tileentity.TileEntityIndustrialFermenter;

import api.hbm.energymk2.IBatteryItem;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.InventoryPlayer;
import net.minecraft.inventory.Container;
import net.minecraft.inventory.IInventory;
import net.minecraft.inventory.Slot;
import net.minecraft.item.ItemStack;

/**
 * 工业发酵器容器（1:1 像素对齐用户重绘的 gui_industrial_fermenter.png 176×187 布局）：
 * - 0: 电池槽 (8, 62)
 * - 1: 输入流体识别码槽 (46, 62)
 * - 2: 升级槽 1 (92, 63)
 * - 3: 固体输入槽 (67, 44)
 * - 4: 固体输出槽 1 (110, 26)
 * - 5: 固体输出槽 2 (110, 44)
 * - 6: 升级槽 2 (110, 63)
 * - 玩家背包 (8, 106) + 快捷栏 (8, 164)
 */
public class ContainerIndustrialFermenter extends Container {

	private final TileEntityIndustrialFermenter te;

	public ContainerIndustrialFermenter(InventoryPlayer invPlayer, TileEntityIndustrialFermenter te) {
		this.te = te;

		// 0: 电池槽
		this.addSlotToContainer(new Slot(te, TileEntityIndustrialFermenter.SLOT_BATTERY, 8, 62) {
			@Override
			public boolean isItemValid(ItemStack stack) {
				return stack != null && stack.getItem() instanceof IBatteryItem;
			}
		});

		// 1: 输入流体识别码槽
		this.addSlotToContainer(new Slot(te, TileEntityIndustrialFermenter.SLOT_FLUID_ID, 46, 62) {
			@Override
			public boolean isItemValid(ItemStack stack) {
				return stack != null && stack.getItem() instanceof IItemFluidIdentifier;
			}
		});

		// 2: 升级槽 1 (92, 63)
		this.addSlotToContainer(new SlotUpgrade(te, TileEntityIndustrialFermenter.SLOT_UPGRADE_1, 92, 63) {
			@Override
			public boolean isItemValid(ItemStack stack) {
				return TileEntityIndustrialFermenter.isValidUpgrade(stack);
			}
		});

		// 3: 固体输入槽 (67, 44)
		this.addSlotToContainer(new Slot(te, TileEntityIndustrialFermenter.SLOT_SOLID_IN, 67, 44));

		// 4..5: 2 格固体输出槽 (110, 26) & (110, 44)
		this.addSlotToContainer(new SlotOutput(te, TileEntityIndustrialFermenter.SLOT_SOLID_OUT1, 110, 26));
		this.addSlotToContainer(new SlotOutput(te, TileEntityIndustrialFermenter.SLOT_SOLID_OUT2, 110, 44));

		// 6: 升级槽 2 (110, 63)
		this.addSlotToContainer(new SlotUpgrade(te, TileEntityIndustrialFermenter.SLOT_UPGRADE_2, 110, 63) {
			@Override
			public boolean isItemValid(ItemStack stack) {
				return TileEntityIndustrialFermenter.isValidUpgrade(stack);
			}
		});

		// 玩家背包 (9×3)
		for(int r = 0; r < 3; r++) {
			for(int c = 0; c < 9; c++) {
				this.addSlotToContainer(new Slot(invPlayer, c + r * 9 + 9, 8 + c * 18, 106 + r * 18));
			}
		}

		// 玩家快捷栏 (9)
		for(int c = 0; c < 9; c++) {
			this.addSlotToContainer(new Slot(invPlayer, c, 8 + c * 18, 164));
		}
	}

	@Override
	public boolean canInteractWith(EntityPlayer player) {
		return te.isUseableByPlayer(player);
	}

	@Override
	public ItemStack transferStackInSlot(EntityPlayer player, int index) {
		Slot slot = (Slot) this.inventorySlots.get(index);
		if(slot == null || !slot.getHasStack()) return null;

		ItemStack stack = slot.getStack();
		ItemStack copy = stack.copy();

		int teSlots = TileEntityIndustrialFermenter.TOTAL_SLOTS;
		if(index < teSlots) {
			if(!this.mergeItemStack(stack, teSlots, this.inventorySlots.size(), true)) {
				return null;
			}
		} else {
			if(stack.getItem() instanceof IBatteryItem) {
				if(!this.mergeItemStack(stack, TileEntityIndustrialFermenter.SLOT_BATTERY,
						TileEntityIndustrialFermenter.SLOT_BATTERY + 1, false)) {
					return null;
				}
			} else if(stack.getItem() instanceof IItemFluidIdentifier) {
				if(!this.mergeItemStack(stack, TileEntityIndustrialFermenter.SLOT_FLUID_ID,
						TileEntityIndustrialFermenter.SLOT_FLUID_ID + 1, false)) {
					return null;
				}
			} else if(TileEntityIndustrialFermenter.isValidUpgrade(stack)) {
				boolean moved = this.mergeItemStack(stack, TileEntityIndustrialFermenter.SLOT_UPGRADE_1,
						TileEntityIndustrialFermenter.SLOT_UPGRADE_1 + 1, false);
				if(!moved) {
					moved = this.mergeItemStack(stack, TileEntityIndustrialFermenter.SLOT_UPGRADE_2,
							TileEntityIndustrialFermenter.SLOT_UPGRADE_2 + 1, false);
				}
				if(!moved) return null;
			} else {
				if(!this.mergeItemStack(stack, TileEntityIndustrialFermenter.SLOT_SOLID_IN,
						TileEntityIndustrialFermenter.SLOT_SOLID_IN + 1, false)) {
					return null;
				}
			}
		}

		if(stack.stackSize == 0) {
			slot.putStack(null);
		} else {
			slot.onSlotChanged();
		}
		return copy;
	}

	private static class SlotOutput extends Slot {
		public SlotOutput(IInventory inv, int index, int x, int y) {
			super(inv, index, x, y);
		}

		@Override
		public boolean isItemValid(ItemStack stack) {
			return false;
		}
	}
}
