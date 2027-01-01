package com.makentmgreatagain.packet;

import com.makentmgreatagain.MakeNTMGreatAgain;

import cpw.mods.fml.common.network.simpleimpl.IMessage;
import cpw.mods.fml.common.network.simpleimpl.IMessageHandler;
import cpw.mods.fml.common.network.simpleimpl.MessageContext;
import io.netty.buffer.ByteBuf;

/**
 * 「世界尽头的篝火 / 最后的烟火」彩蛋达成 10 秒后，服务端通知客户端完整流式播放 Travelers' Encore BGM（S→C，无距离衰减）。
 */
public class CoreboundEncoreBgmPacket implements IMessage {

	public CoreboundEncoreBgmPacket() {}

	@Override
	public void fromBytes(ByteBuf buf) {}

	@Override
	public void toBytes(ByteBuf buf) {}

	public static class Handler implements IMessageHandler<CoreboundEncoreBgmPacket, IMessage> {
		@Override
		public IMessage onMessage(CoreboundEncoreBgmPacket msg, MessageContext ctx) {
			if(MakeNTMGreatAgain.proxy != null) {
				MakeNTMGreatAgain.proxy.scheduleClientTask(new Runnable() {
					@Override
					public void run() {
						MakeNTMGreatAgain.proxy.playTravelersEncoreBgm();
					}
				});
			}
			return null;
		}
	}
}
