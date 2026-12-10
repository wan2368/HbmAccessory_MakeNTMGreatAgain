package com.makentmgreatagain.packet;

import com.makentmgreatagain.brew.BrewDrunkHandler;

import cpw.mods.fml.common.network.simpleimpl.IMessage;
import cpw.mods.fml.common.network.simpleimpl.IMessageHandler;
import cpw.mods.fml.common.network.simpleimpl.MessageContext;
import io.netty.buffer.ByteBuf;

/**
 * 暗窖独有状态掩码同步包（S→C）：
 * 仅在玩家当前激活的暗窖特质/异变位掩码变化、登录、切维度或重生时下发 4 字节掩码，
 * 保证客户端与服务端在 BreakSpeed、吃喝读条加速、衰变冻结与高空滑翔上完全一致，无卡顿与幽灵方块。
 */
public class CellarBuffSyncPacket implements IMessage {

	public int activeMask;

	public CellarBuffSyncPacket() {}

	public CellarBuffSyncPacket(int activeMask) {
		this.activeMask = activeMask;
	}

	@Override
	public void fromBytes(ByteBuf buf) {
		this.activeMask = buf.readInt();
	}

	@Override
	public void toBytes(ByteBuf buf) {
		buf.writeInt(this.activeMask);
	}

	public static class Handler implements IMessageHandler<CellarBuffSyncPacket, IMessage> {
		@Override
		public IMessage onMessage(CellarBuffSyncPacket message, MessageContext ctx) {
			BrewDrunkHandler.setClientActiveMask(message.activeMask);
			return null;
		}
	}
}
