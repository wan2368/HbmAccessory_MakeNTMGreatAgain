package com.makentmgreatagain.tileentity;

import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.Vec3;
import net.minecraftforge.common.util.ForgeDirection;

/**
 * 投送中继节点 TileEntity：
 * - 无 tick 开销（canUpdate() == false），仅在加载/卸载时自动登记到 DeliveryRelayNetwork；
 * - 支持 6 方向贴面安装，360° 全向光学核心位于贴面法线方向 0.625 格处。
 */
public class TileEntityDeliveryRelay extends TileEntity {

	@Override
	public boolean canUpdate() {
		return false; // 零每 tick 开销！
	}

	@Override
	public void validate() {
		super.validate();
		if(worldObj != null) {
			// 服务端区块加载阶段（AnvilChunkLoader#loadEntities）尚未把区块放入 loadedChunkHashMap，
			// 此时访问 getBlockMetadata/getBlockType 会触发 provideChunk 递归导致 StackOverflowError。
			// 仅在客户端或区块已就绪（如玩家新放置）时立即登记；区块加载完成后的对账交由 ChunkEvent.Load 处理。
			if(worldObj.isRemote || worldObj.blockExists(xCoord, yCoord, zCoord)) {
				DeliveryRelayNetwork.register(this);
			}
		}
	}

	@Override
	public void invalidate() {
		// 仅清理客户端内存表；服务端持久化记录由 BlockDeliveryRelay.breakBlock / ChunkEvent.Load 核验维护
		if(worldObj != null && worldObj.isRemote) {
			DeliveryRelayNetwork.unregister(this);
		}
		super.invalidate();
	}

	@Override
	public void onChunkUnload() {
		if(worldObj != null && worldObj.isRemote) {
			DeliveryRelayNetwork.unregister(this);
		}
		super.onChunkUnload();
	}

	public ForgeDirection getFacing() {
		int meta = (this.worldObj != null && this.worldObj.blockExists(xCoord, yCoord, zCoord))
				? this.getBlockMetadata() : 1;
		return ForgeDirection.getOrientation(meta % 6);
	}

	/** 是否为高级投送中继节点（单跳 128 格，铒偏光镜片光学核心）。 */
	public boolean isAdvanced() {
		return this.worldObj != null
				&& this.worldObj.blockExists(xCoord, yCoord, zCoord)
				&& this.getBlockType() == com.makentmgreatagain.init.ModBlocks.delivery_relay_adv;
	}

	/** 本节点的最大单跳中转距离（普通 32 格 / 高级 128 格）。 */
	public double getHopRange() {
		return isAdvanced() ? DeliveryRelayNetwork.ADV_HOP_RANGE : DeliveryRelayNetwork.HOP_RANGE;
	}

	/** 光学棱镜核心在世界坐标中的位置（用于寻路测距与多跳激光折点）。 */
	public Vec3 getCoreWorldPos() {
		ForgeDirection f = getFacing();
		double coreHeight = 0.625D;
		return Vec3.createVectorHelper(
				xCoord + 0.5D - f.offsetX * (0.5D - coreHeight),
				yCoord + 0.5D - f.offsetY * (0.5D - coreHeight),
				zCoord + 0.5D - f.offsetZ * (0.5D - coreHeight));
	}
}
