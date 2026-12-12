package com.makentmgreatagain.packet;

import com.makentmgreatagain.MakeNTMGreatAgain;

import cpw.mods.fml.common.network.simpleimpl.IMessage;
import cpw.mods.fml.common.network.simpleimpl.IMessageHandler;
import cpw.mods.fml.common.network.simpleimpl.MessageContext;
import cpw.mods.fml.relauncher.Side;
import io.netty.buffer.ByteBuf;

/**
 * 服务端 → 客户端：欧罗巴周期性强风/酸雾暴状态同步包（阶段、风向角、强度、气压读数、剩余 tick）。
 */
public class EuropaStormSyncPacket implements IMessage {

	public int state;
	public float windAngle;
	public float intensity;
	public float pressureKpa;
	public int remainingTicks;

	public EuropaStormSyncPacket() {}

	public EuropaStormSyncPacket(int state, float windAngle, float intensity, float pressureKpa, int remainingTicks) {
		this.state = state;
		this.windAngle = windAngle;
		this.intensity = intensity;
		this.pressureKpa = pressureKpa;
		this.remainingTicks = remainingTicks;
	}

	@Override
	public void fromBytes(ByteBuf buf) {
		this.state = buf.readByte();
		this.windAngle = buf.readFloat();
		this.intensity = buf.readFloat();
		this.pressureKpa = buf.readFloat();
		this.remainingTicks = buf.readInt();
	}

	@Override
	public void toBytes(ByteBuf buf) {
		buf.writeByte(this.state);
		buf.writeFloat(this.windAngle);
		buf.writeFloat(this.intensity);
		buf.writeFloat(this.pressureKpa);
		buf.writeInt(this.remainingTicks);
	}

	public static class Handler implements IMessageHandler<EuropaStormSyncPacket, IMessage> {
		@Override
		public IMessage onMessage(EuropaStormSyncPacket msg, MessageContext ctx) {
			if(ctx.side == Side.CLIENT && msg != null) {
				MakeNTMGreatAgain.proxy.syncEuropaStormClient(
						msg.state, msg.windAngle, msg.intensity, msg.pressureKpa, msg.remainingTicks);
			}
			return null;
		}
	}
}
