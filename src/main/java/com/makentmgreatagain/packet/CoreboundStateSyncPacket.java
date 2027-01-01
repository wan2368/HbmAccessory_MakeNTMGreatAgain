package com.makentmgreatagain.packet;

import com.makentmgreatagain.MakeNTMGreatAgain;

import cpw.mods.fml.common.network.simpleimpl.IMessage;
import cpw.mods.fml.common.network.simpleimpl.IMessageHandler;
import cpw.mods.fml.common.network.simpleimpl.MessageContext;
import io.netty.buffer.ByteBuf;

/**
 * 专用服务端 → 客户端轻量环境与地磁暴遥测同步包（17 字节）：
 * 权威同步维度身份、外核地磁暴状态与倒计时、环境温度/静压、庇护状态及告警标志，确保多人联机表现完全一致。
 */
public class CoreboundStateSyncPacket implements IMessage {

	private boolean inCorebound;
	private boolean saveCorebound;
	private int dimensionId;
	private byte stormPhase;
	private short stormSeconds;
	private short tempC;
	private float pressureBar;
	private byte shelterMode;
	private byte alertFlags;
	private byte quakePhase;
	private short quakeSeconds;
	private byte quakeIntensityByte;
	private short fissureSeconds;
	private byte upwellingPhase;
	private short upwellingSeconds;

	public CoreboundStateSyncPacket() {}

	public CoreboundStateSyncPacket(boolean inCorebound, int dimensionId) {
		this(inCorebound, inCorebound, dimensionId);
	}

	public CoreboundStateSyncPacket(boolean inCorebound, boolean saveCorebound, int dimensionId) {
		this(inCorebound, saveCorebound, dimensionId, (byte) 0, (short) 0, (short) 24, 1.01F, (byte) 0, (byte) 0,
				(byte) 0, (short) 0, (byte) 0, (short) 0, (byte) 0, (short) 0);
	}

	public CoreboundStateSyncPacket(boolean inCorebound, boolean saveCorebound, int dimensionId,
			byte stormPhase, short stormSeconds, short tempC, float pressureBar, byte shelterMode, byte alertFlags,
			byte quakePhase, short quakeSeconds, byte quakeIntensityByte, short fissureSeconds,
			byte upwellingPhase, short upwellingSeconds) {
		this.inCorebound = inCorebound;
		this.saveCorebound = saveCorebound;
		this.dimensionId = dimensionId;
		this.stormPhase = stormPhase;
		this.stormSeconds = stormSeconds;
		this.tempC = tempC;
		this.pressureBar = pressureBar;
		this.shelterMode = shelterMode;
		this.alertFlags = alertFlags;
		this.quakePhase = quakePhase;
		this.quakeSeconds = quakeSeconds;
		this.quakeIntensityByte = quakeIntensityByte;
		this.fissureSeconds = fissureSeconds;
		this.upwellingPhase = upwellingPhase;
		this.upwellingSeconds = upwellingSeconds;
	}

	@Override
	public void fromBytes(ByteBuf buf) {
		this.inCorebound = buf.readBoolean();
		this.saveCorebound = buf.readBoolean();
		this.dimensionId = buf.readInt();
		this.stormPhase = buf.readByte();
		this.stormSeconds = buf.readShort();
		this.tempC = buf.readShort();
		this.pressureBar = buf.readFloat();
		this.shelterMode = buf.readByte();
		this.alertFlags = buf.readByte();
		this.quakePhase = buf.readByte();
		this.quakeSeconds = buf.readShort();
		this.quakeIntensityByte = buf.readByte();
		this.fissureSeconds = buf.readShort();
		this.upwellingPhase = buf.readByte();
		this.upwellingSeconds = buf.readShort();
	}

	@Override
	public void toBytes(ByteBuf buf) {
		buf.writeBoolean(this.inCorebound);
		buf.writeBoolean(this.saveCorebound);
		buf.writeInt(this.dimensionId);
		buf.writeByte(this.stormPhase);
		buf.writeShort(this.stormSeconds);
		buf.writeShort(this.tempC);
		buf.writeFloat(this.pressureBar);
		buf.writeByte(this.shelterMode);
		buf.writeByte(this.alertFlags);
		buf.writeByte(this.quakePhase);
		buf.writeShort(this.quakeSeconds);
		buf.writeByte(this.quakeIntensityByte);
		buf.writeShort(this.fissureSeconds);
		buf.writeByte(this.upwellingPhase);
		buf.writeShort(this.upwellingSeconds);
	}

	public static class Handler implements IMessageHandler<CoreboundStateSyncPacket, IMessage> {
		@Override
		public IMessage onMessage(final CoreboundStateSyncPacket msg, MessageContext ctx) {
			if(msg != null && MakeNTMGreatAgain.proxy != null) {
				// 投递至客户端主线程更新状态与存档级配方层，彻底杜绝 Netty IO 线程竞态与跨服残留
				MakeNTMGreatAgain.proxy.scheduleClientTask(new Runnable() {
					@Override
					public void run() {
						MakeNTMGreatAgain.proxy.setCoreboundClientState(msg.inCorebound, msg.dimensionId);
						MakeNTMGreatAgain.proxy.setCoreboundClientTelemetry(
								msg.stormPhase, msg.stormSeconds, msg.tempC, msg.pressureBar, msg.shelterMode, msg.alertFlags,
								msg.quakePhase, msg.quakeSeconds, msg.quakeIntensityByte, msg.fissureSeconds,
								msg.upwellingPhase, msg.upwellingSeconds);
						// 单人集成服由服务端权威持有配方层（共享 JVM）；多人客户端按存档身份 saveCorebound 权威切换，避免玩家跨维到其他维度时误卸配方
						if(!com.makentmgreatagain.corebound.CoreboundMode.isServerSaveActive()) {
							com.makentmgreatagain.corebound.CoreboundSaveRecipeController.setActive(msg.saveCorebound);
						}
					}
				});
			}
			return null;
		}
	}
}
