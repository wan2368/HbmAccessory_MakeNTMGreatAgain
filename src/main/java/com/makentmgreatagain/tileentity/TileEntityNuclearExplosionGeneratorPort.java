package com.makentmgreatagain.tileentity;

import com.hbm.inventory.fluid.tank.FluidTank;
import com.hbm.tileentity.TileEntityProxyCombo;

import api.hbm.fluidmk2.IFluidStandardSenderMK2;

import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.tileentity.TileEntity;

/**
 * 可控核爆炸发生器的接口方块（16 个接口共用）。
 *
 * <p>一个口同时转发<b>流体</b>（双向）、<b>物品</b>（核心 / 增殖输入 / 增殖产物）、<b>电力</b>（仅输入）：
 * 接收侧由 {@link TileEntityProxyCombo} 自带（转发到核心的实现），
 * 流体发送侧在这里补上 {@link IFluidStandardSenderMK2}，
 * 让 HBM 的流体管道既能灌进来也能抽出去，电力只接受输入。</p>
 *
 * <p>核心由 {@link com.hbm.blocks.BlockDummyable#findCore} 自动定位，不需要额外记录。</p>
 */
public class TileEntityNuclearExplosionGeneratorPort extends TileEntityProxyCombo
		implements IFluidStandardSenderMK2 {

	public TileEntityNuclearExplosionGeneratorPort() {
		super();
		this.inventory().power().fluid();
	}

	@Override
	public void readFromNBT(NBTTagCompound nbt) {
		super.readFromNBT(nbt);
		this.inventory().power().fluid();
	}

	/** 跨区块物流读写核心物品槽后同步标脏核心，防止端口与核心分属不同区块时存档丢变更。 */
	@Override
	public void markDirty() {
		super.markDirty();
		if(this.worldObj != null) {
			TileEntity core = this.getTile();
			if(core != null && core != this && !core.isInvalid()) {
				core.markDirty();
			}
		}
	}

	/** 发送罐直接取自核心（核心是 IFluidStandardTransceiverMK2） */
	@Override
	public FluidTank[] getSendingTanks() {

		TileEntity core = this.getTile();

		if(core instanceof IFluidStandardSenderMK2)
			return ((IFluidStandardSenderMK2) core).getSendingTanks();

		return new FluidTank[0];
	}
}
