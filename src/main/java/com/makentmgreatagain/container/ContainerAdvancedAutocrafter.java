package com.makentmgreatagain.container;

import com.hbm.inventory.SlotNonRetarded;
import com.hbm.inventory.SlotTakeOnly;
import com.makentmgreatagain.tileentity.TileEntityAdvancedAutocrafter;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.InventoryPlayer;
import net.minecraft.inventory.Container;
import net.minecraft.inventory.Slot;
import net.minecraft.item.ItemStack;

/**
 * 高级自动工作台容器，槽位坐标与 {@code gui_advanced_autocrafter.png} 精确对齐。
 */
public class ContainerAdvancedAutocrafter extends Container {

	private final TileEntityAdvancedAutocrafter te;

	public ContainerAdvancedAutocrafter(InventoryPlayer invPlayer, TileEntityAdvancedAutocrafter te) {
		this.te = te;

		// 0: 样板槽（真物品，单格最多放 1 个）
		this.addSlotToContainer(new SlotSample(te, TileEntityAdvancedAutocrafter.SLOT_SAMPLE, 58, 25));

		// 1~9: 右侧 3×3 严格对位输入槽 (x=107,125,143; y=56,74,92)
		for(int row = 0; row < 3; row++) {
			for(int col = 0; col < 3; col++) {
				int gridIdx = row * 3 + col;
				this.addSlotToContainer(new SlotStrictInput(te,
					TileEntityAdvancedAutocrafter.SLOT_INPUT_START + gridIdx,
					gridIdx,
					107 + col * 18,
					56 + row * 18));
			}
		}

		// 10: 输出槽 (179, 74)
		this.addSlotToContainer(new SlotTakeOnly(te, TileEntityAdvancedAutocrafter.SLOT_OUTPUT, 179, 74));

		// 11: 电池槽 (11, 92)，严格限定电池物品
		this.addSlotToContainer(new SlotBattery(te, TileEntityAdvancedAutocrafter.SLOT_BATTERY, 11, 92));

		// 玩家背包 (x=24, y=145) + 快捷栏 (x=24, y=203)
		for(int row = 0; row < 3; row++) {
			for(int col = 0; col < 9; col++) {
				this.addSlotToContainer(new Slot(invPlayer, col + row * 9 + 9, 24 + col * 18, 145 + row * 18));
			}
		}
		for(int col = 0; col < 9; col++) {
			this.addSlotToContainer(new Slot(invPlayer, col, 24 + col * 18, 203));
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

		if(index < TileEntityAdvancedAutocrafter.SLOT_COUNT) {
			if(!this.mergeItemStack(stack, TileEntityAdvancedAutocrafter.SLOT_COUNT, this.inventorySlots.size(), true)) {
				return null;
			}
		} else {
			// 1. 各种电池直接进电池槽
			if(TileEntityAdvancedAutocrafter.isValidBattery(stack)) {
				if(!this.mergeItemStack(stack, TileEntityAdvancedAutocrafter.SLOT_BATTERY, TileEntityAdvancedAutocrafter.SLOT_BATTERY + 1, false)) {
					return null;
				}
			} else if(te.getStackInSlot(TileEntityAdvancedAutocrafter.SLOT_SAMPLE) == null) {
				// 2. 样板槽为空时，非电池物品 Shift+左键默认取 1 个放入样板槽
				ItemStack sample = stack.copy();
				sample.stackSize = 1;
				te.setInventorySlotContents(TileEntityAdvancedAutocrafter.SLOT_SAMPLE, sample);
				stack.stackSize--;
			} else {
				// 3. 已有样板时，均匀分配到匹配的输入格（不匹配则拒绝）
				boolean movedAny = distributeToMatchingInputSlots(stack);
				if(!movedAny) {
					return null;
				}
			}
		}

		if(stack.stackSize <= 0) {
			slot.putStack(null);
		} else {
			slot.onSlotChanged();
		}

		if(stack.stackSize == copy.stackSize) return null;
		slot.onPickupFromSlot(player, stack);
		return copy;
	}

	private boolean distributeToMatchingInputSlots(ItemStack stack) {
		boolean moved = false;
		while(stack.stackSize > 0) {
			int bestSlot = -1;
			int bestCount = Integer.MAX_VALUE;
			for(int i = 0; i < 9; i++) {
				if(!te.matchesGridSlot(i, stack)) continue;
				int slotIdx = TileEntityAdvancedAutocrafter.SLOT_INPUT_START + i;
				ItemStack existing = te.getStackInSlot(slotIdx);
				if(existing == null) {
					bestSlot = slotIdx;
					bestCount = 0;
					break;
				}
				if(existing.isItemEqual(stack) && ItemStack.areItemStackTagsEqual(existing, stack)
						&& existing.stackSize < existing.getMaxStackSize()
						&& existing.stackSize < bestCount) {
					bestSlot = slotIdx;
					bestCount = existing.stackSize;
				}
			}
			if(bestSlot < 0) break;

			ItemStack existing = te.getStackInSlot(bestSlot);
			if(existing == null) {
				ItemStack put = stack.copy();
				put.stackSize = 1;
				te.setInventorySlotContents(bestSlot, put);
				stack.stackSize--;
				moved = true;
			} else {
				existing.stackSize++;
				stack.stackSize--;
				te.markDirty();
				moved = true;
			}
		}
		return moved;
	}

	private static final class SlotSample extends Slot {
		public SlotSample(TileEntityAdvancedAutocrafter te, int idx, int x, int y) {
			super(te, idx, x, y);
		}
		@Override public int getSlotStackLimit() { return 1; }
	}

	private static final class SlotStrictInput extends Slot {
		private final TileEntityAdvancedAutocrafter te;
		private final int gridIdx;

		public SlotStrictInput(TileEntityAdvancedAutocrafter te, int idx, int gridIdx, int x, int y) {
			super(te, idx, x, y);
			this.te = te;
			this.gridIdx = gridIdx;
		}

		@Override
		public boolean isItemValid(ItemStack stack) {
			return te.matchesGridSlot(gridIdx, stack);
		}
	}

	private static final class SlotBattery extends SlotNonRetarded {
		public SlotBattery(TileEntityAdvancedAutocrafter te, int idx, int x, int y) {
			super(te, idx, x, y);
		}

		@Override
		public boolean isItemValid(ItemStack stack) {
			return TileEntityAdvancedAutocrafter.isValidBattery(stack);
		}
	}
}
