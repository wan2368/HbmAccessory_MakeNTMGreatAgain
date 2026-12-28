package com.makentmgreatagain.container;

import com.hbm.inventory.SlotTakeOnly;
import com.hbm.items.ModItems;
import com.hbm.items.machine.ItemMachineUpgrade;
import com.makentmgreatagain.tileentity.TileEntityPhasedArrayLaserMiner;

import api.hbm.energymk2.IBatteryItem;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.InventoryPlayer;
import net.minecraft.inventory.Container;
import net.minecraft.inventory.Slot;
import net.minecraft.item.ItemStack;

/**
 * 相控阵激光采矿机容器（严格对齐 gui_phased_array_laser_miner.png 像素坐标）：
 * <ul>
 *   <li>槽 0：电池槽 {@code (234, 87)}</li>
 *   <li>槽 1：激光晶体槽 {@code (73, 15)}</li>
 *   <li>槽 2..3：升级插件槽 {@code (216, 119)}、{@code (216, 137)}</li>
 *   <li>槽 4..24：7×3 输出缓存 {@code (89 + col*18, 52 + row*18)}</li>
 *   <li>玩家背包：{@code (41 + col*18, 132 + row*18)}，快捷栏 {@code (41 + col*18, 190)}</li>
 * </ul>
 */
public class ContainerPhasedArrayLaserMiner extends Container {

	private final TileEntityPhasedArrayLaserMiner miner;

	public ContainerPhasedArrayLaserMiner(InventoryPlayer invPlayer, TileEntityPhasedArrayLaserMiner miner) {
		this.miner = miner;

		// 0: 电池槽
		this.addSlotToContainer(new Slot(miner, TileEntityPhasedArrayLaserMiner.SLOT_BATTERY, 234, 87));

		// 1: 激光晶体槽（仅允许 HBM / 航天版激光晶体）
		this.addSlotToContainer(new Slot(miner, TileEntityPhasedArrayLaserMiner.SLOT_CRYSTAL, 73, 15) {
			@Override
			public boolean isItemValid(ItemStack stack) {
				return TileEntityPhasedArrayLaserMiner.resolveTier(stack) != TileEntityPhasedArrayLaserMiner.TIER_NONE;
			}
			@Override
			public int getSlotStackLimit() {
				return 1;
			}
		});

		// 2..4: 3 个升级插件槽（对齐贴图齿轮槽，整体上移 2px）
		this.addSlotToContainer(new Slot(miner, TileEntityPhasedArrayLaserMiner.SLOT_UPGRADE_0, 216, 120) {
			@Override
			public boolean isItemValid(ItemStack stack) {
				return stack != null && (stack.getItem() instanceof ItemMachineUpgrade || stack.getItem() == ModItems.upgrade_screm);
			}
		});
		this.addSlotToContainer(new Slot(miner, TileEntityPhasedArrayLaserMiner.SLOT_UPGRADE_1, 216, 138) {
			@Override
			public boolean isItemValid(ItemStack stack) {
				return stack != null && (stack.getItem() instanceof ItemMachineUpgrade || stack.getItem() == ModItems.upgrade_screm);
			}
		});
		this.addSlotToContainer(new Slot(miner, TileEntityPhasedArrayLaserMiner.SLOT_UPGRADE_2, 216, 156) {
			@Override
			public boolean isItemValid(ItemStack stack) {
				return stack != null && (stack.getItem() instanceof ItemMachineUpgrade || stack.getItem() == ModItems.upgrade_screm);
			}
		});

		// 4..24: 7×3 输出缓存（只取不放）
		for(int row = 0; row < 3; row++) {
			for(int col = 0; col < 7; col++) {
				int idx = TileEntityPhasedArrayLaserMiner.SLOT_OUT_START + row * 7 + col;
				this.addSlotToContainer(new SlotTakeOnly(miner, idx, 89 + col * 18, 52 + row * 18));
			}
		}

		// 玩家背包 9×3
		for(int row = 0; row < 3; row++) {
			for(int col = 0; col < 9; col++) {
				this.addSlotToContainer(new Slot(invPlayer, col + row * 9 + 9, 41 + col * 18, 132 + row * 18));
			}
		}
		// 玩家快捷栏 9×1
		for(int col = 0; col < 9; col++) {
			this.addSlotToContainer(new Slot(invPlayer, col, 41 + col * 18, 190));
		}
	}

	@Override
	public boolean canInteractWith(EntityPlayer player) {
		return miner.isUseableByPlayer(player);
	}

	@Override
	public ItemStack transferStackInSlot(EntityPlayer player, int index) {
		ItemStack copy = null;
		Slot slot = (Slot) this.inventorySlots.get(index);
		if(slot == null || !slot.getHasStack()) return null;

		ItemStack orig = slot.getStack();
		copy = orig.copy();

		int invStart = TileEntityPhasedArrayLaserMiner.TOTAL_SLOTS;
		int invEnd = this.inventorySlots.size();

		if(index < invStart) {
			if(!this.mergeItemStack(orig, invStart, invEnd, true)) {
				return null;
			}
		} else {
			if(TileEntityPhasedArrayLaserMiner.resolveTier(orig) != TileEntityPhasedArrayLaserMiner.TIER_NONE) {
				if(!this.mergeItemStack(orig, TileEntityPhasedArrayLaserMiner.SLOT_CRYSTAL, TileEntityPhasedArrayLaserMiner.SLOT_CRYSTAL + 1, false)) {
					return null;
				}
			} else if(orig.getItem() instanceof ItemMachineUpgrade || orig.getItem() == ModItems.upgrade_screm) {
				if(!this.mergeItemStack(orig, TileEntityPhasedArrayLaserMiner.SLOT_UPGRADE_0, TileEntityPhasedArrayLaserMiner.SLOT_UPGRADE_2 + 1, false)) {
					return null;
				}
			} else if(orig.getItem() instanceof IBatteryItem) {
				if(!this.mergeItemStack(orig, TileEntityPhasedArrayLaserMiner.SLOT_BATTERY, TileEntityPhasedArrayLaserMiner.SLOT_BATTERY + 1, false)) {
					return null;
				}
			} else {
				return null;
			}
		}

		if(orig.stackSize == 0) {
			slot.putStack(null);
		} else {
			slot.onSlotChanged();
		}

		return copy;
	}
}
