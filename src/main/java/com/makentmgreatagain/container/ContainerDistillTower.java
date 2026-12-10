package com.makentmgreatagain.container;

import com.hbm.inventory.FluidContainerRegistry;
import com.hbm.inventory.SlotTakeOnly;
import com.hbm.inventory.fluid.tank.FluidTank;
import com.hbm.items.ModItems;
import com.hbm.items.machine.IItemFluidIdentifier;
import com.makentmgreatagain.tileentity.TileEntityDistillTower;

import api.hbm.energymk2.IBatteryItem;
import api.hbm.fluidmk2.IFillableItem;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.InventoryPlayer;
import net.minecraft.inventory.Container;
import net.minecraft.inventory.Slot;
import net.minecraft.item.ItemStack;

/**
 * 模块化精馏塔容器（17 格机器槽 + 36 格玩家背包，1:1 对齐 gui_modularization_dist.png 320×320）：
 * <ul>
 *   <li>0：右侧电池放电槽 (220, 115)</li>
 *   <li>1 / 2：进料流体容器输入 (44, 97) / 空容器输出 (44, 115)</li>
 *   <li>3：进料固体槽 (62, 97)；4：进料流体识别码槽 (62, 115)</li>
 *   <li>5 / 6：固体输出槽 1 (90, 97) / 固体输出槽 2 (90, 115)</li>
 *   <li>7..16：5 路出料储液槽容器输入 (108/126/144/162/180, 97) 与输出 (同 X, 115)</li>
 * </ul>
 */
public class ContainerDistillTower extends Container {

	private final TileEntityDistillTower te;

	public ContainerDistillTower(InventoryPlayer invPlayer, TileEntityDistillTower te) {
		this.te = te;

		// 0: 电池槽
		this.addSlotToContainer(new Slot(te, TileEntityDistillTower.SLOT_BATTERY, 220, 115));

		// 1 / 2: 进料流体容器输入 / 输出
		this.addSlotToContainer(new Slot(te, TileEntityDistillTower.SLOT_FLUID_IN_CONTAINER, 44, 97));
		this.addSlotToContainer(new SlotTakeOnly(te, TileEntityDistillTower.SLOT_FLUID_IN_EMPTY, 44, 115));

		// 3: 进料固体槽；4: 进料流体识别码槽
		this.addSlotToContainer(new Slot(te, TileEntityDistillTower.SLOT_SOLID_IN, 62, 97));
		this.addSlotToContainer(new Slot(te, TileEntityDistillTower.SLOT_FLUID_ID, 62, 115));

		// 5 / 6: 2 格固体输出槽
		this.addSlotToContainer(new SlotTakeOnly(te, TileEntityDistillTower.SLOT_SOLID_OUT1, 90, 97));
		this.addSlotToContainer(new SlotTakeOnly(te, TileEntityDistillTower.SLOT_SOLID_OUT2, 90, 115));

		// 7..16: 5 路流体输出容器输入 / 输出
		for(int i = 0; i < 5; i++) {
			int sx = 108 + i * 18;
			int inIdx = TileEntityDistillTower.SLOT_OUT1_IN + i * 2;
			int outIdx = TileEntityDistillTower.SLOT_OUT1_OUT + i * 2;
			this.addSlotToContainer(new Slot(te, inIdx, sx, 97));
			this.addSlotToContainer(new SlotTakeOnly(te, outIdx, sx, 115));
		}

		// 玩家主背包 (3×9)
		for(int row = 0; row < 3; row++) {
			for(int col = 0; col < 9; col++) {
				this.addSlotToContainer(new Slot(invPlayer, col + row * 9 + 9, 24 + col * 18, 160 + row * 18));
			}
		}

		// 玩家快捷栏 (1×9)
		for(int col = 0; col < 9; col++) {
			this.addSlotToContainer(new Slot(invPlayer, col, 24 + col * 18, 218));
		}
	}

	@Override
	public ItemStack transferStackInSlot(EntityPlayer player, int index) {
		ItemStack copy = null;
		Slot slot = (Slot) this.inventorySlots.get(index);
		if(slot == null || !slot.getHasStack()) return null;

		ItemStack stack = slot.getStack();
		copy = stack.copy();

		int invStart = TileEntityDistillTower.TOTAL_SLOTS; // 17
		int hotbarStart = invStart + 27;                   // 44
		int total = this.inventorySlots.size();            // 53

		if(index < invStart) {
			if(!this.mergeItemStack(stack, invStart, total, true)) {
				return null;
			}
		} else {
			boolean moved = false;
			if(isBattery(stack)) {
				moved = this.mergeItemStack(stack, TileEntityDistillTower.SLOT_BATTERY, TileEntityDistillTower.SLOT_BATTERY + 1, false);
			} else if(isFluidID(stack)) {
				moved = this.mergeItemStack(stack, TileEntityDistillTower.SLOT_FLUID_ID, TileEntityDistillTower.SLOT_FLUID_ID + 1, false);
			} else if(isFluidContainer(stack, te.tanks[0])) {
				moved = this.mergeItemStack(stack, TileEntityDistillTower.SLOT_FLUID_IN_CONTAINER, TileEntityDistillTower.SLOT_FLUID_IN_CONTAINER + 1, false);
			}

			if(!moved) {
				moved = this.mergeItemStack(stack, TileEntityDistillTower.SLOT_SOLID_IN, TileEntityDistillTower.SLOT_SOLID_IN + 1, false);
			}

			if(!moved) {
				if(index < hotbarStart) {
					if(!this.mergeItemStack(stack, hotbarStart, total, false)) return null;
				} else {
					if(!this.mergeItemStack(stack, invStart, hotbarStart, false)) return null;
				}
			}
		}

		if(stack.stackSize == 0) {
			slot.putStack(null);
		} else {
			slot.onSlotChanged();
		}

		if(stack.stackSize == copy.stackSize) {
			return null;
		}
		slot.onPickupFromSlot(player, stack);
		return copy;
	}

	@Override
	public boolean canInteractWith(EntityPlayer player) {
		return te.assembled && te.isUseableByPlayer(player);
	}

	private static boolean isBattery(ItemStack stack) {
		if(stack == null || stack.getItem() == null) return false;
		if(stack.getItem() == ModItems.battery_creative) return true;
		return stack.getItem() instanceof IBatteryItem;
	}

	private static boolean isFluidID(ItemStack stack) {
		return stack != null && stack.getItem() instanceof IItemFluidIdentifier;
	}

	private static boolean isFluidContainer(ItemStack stack, FluidTank tank) {
		if(stack == null || stack.getItem() == null || tank == null) return false;
		if(stack.getItem() == ModItems.fluid_barrel_infinite) return true;
		if(FluidContainerRegistry.getFluidContent(stack, tank.getTankType()) > 0) return true;
		return stack.getItem() instanceof IFillableItem
				&& ((IFillableItem) stack.getItem()).providesFluid(tank.getTankType(), stack);
	}
}
