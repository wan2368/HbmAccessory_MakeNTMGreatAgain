package com.makentmgreatagain.packet;

import com.makentmgreatagain.MakeNTMGreatAgain;

import cpw.mods.fml.common.network.simpleimpl.IMessage;
import cpw.mods.fml.common.network.simpleimpl.IMessageHandler;
import cpw.mods.fml.common.network.simpleimpl.MessageContext;
import io.netty.buffer.ByteBuf;

/**
 * 手持大气分析仪潜行右键气密扫描结果同步包（S→C，仅定向发送给发起扫描的玩家）：
 * 携带扫描原点、主破口坐标与最多 48 个漏气方块坐标，客户端调用与正压空气洗涤机完全一致的红色穿墙高亮渲染；
 * 当 {@code leakBlocks} 为空时清除旧的手持扫描红框（例如封堵完成后复扫确认气密完好）。
 */
public class AtmosphereLeakScanPacket implements IMessage {

	private static final int MAX_SYNC_BLOCKS = 48;

	private int dim;
	private int originX, originY, originZ;
	private int primaryX, primaryY, primaryZ;
	private int durationMs;
	private int[] leakBlocks;

	public AtmosphereLeakScanPacket() {}

	public AtmosphereLeakScanPacket(int dim, int originX, int originY, int originZ,
			int primaryX, int primaryY, int primaryZ, int[] leakBlocks, int durationMs) {
		this.dim = dim;
		this.originX = originX;
		this.originY = originY;
		this.originZ = originZ;
		this.primaryX = primaryX;
		this.primaryY = primaryY;
		this.primaryZ = primaryZ;
		this.durationMs = durationMs;
		if(leakBlocks != null && leakBlocks.length >= 3) {
			int count = Math.min(MAX_SYNC_BLOCKS, leakBlocks.length / 3);
			this.leakBlocks = new int[count * 3];
			System.arraycopy(leakBlocks, 0, this.leakBlocks, 0, count * 3);
		} else {
			this.leakBlocks = new int[0];
		}
	}

	@Override
	public void fromBytes(ByteBuf buf) {
		this.dim = buf.readInt();
		this.originX = buf.readInt();
		this.originY = buf.readInt();
		this.originZ = buf.readInt();
		this.primaryX = buf.readInt();
		this.primaryY = buf.readInt();
		this.primaryZ = buf.readInt();
		this.durationMs = buf.readInt();
		int count = buf.readUnsignedByte();
		if(count > 0 && count <= MAX_SYNC_BLOCKS) {
			this.leakBlocks = new int[count * 3];
			for(int i = 0; i < count; i++) {
				this.leakBlocks[i * 3]     = this.primaryX + buf.readShort();
				this.leakBlocks[i * 3 + 1] = this.primaryY + buf.readShort();
				this.leakBlocks[i * 3 + 2] = this.primaryZ + buf.readShort();
			}
		} else {
			this.leakBlocks = new int[0];
		}
	}

	@Override
	public void toBytes(ByteBuf buf) {
		buf.writeInt(this.dim);
		buf.writeInt(this.originX);
		buf.writeInt(this.originY);
		buf.writeInt(this.originZ);
		buf.writeInt(this.primaryX);
		buf.writeInt(this.primaryY);
		buf.writeInt(this.primaryZ);
		buf.writeInt(this.durationMs);
		int count = this.leakBlocks != null ? Math.min(MAX_SYNC_BLOCKS, this.leakBlocks.length / 3) : 0;
		buf.writeByte(count);
		for(int i = 0; i < count; i++) {
			int dx = this.leakBlocks[i * 3]     - this.primaryX;
			int dy = this.leakBlocks[i * 3 + 1] - this.primaryY;
			int dz = this.leakBlocks[i * 3 + 2] - this.primaryZ;
			buf.writeShort(Math.max(Short.MIN_VALUE, Math.min(Short.MAX_VALUE, dx)));
			buf.writeShort(Math.max(Short.MIN_VALUE, Math.min(Short.MAX_VALUE, dy)));
			buf.writeShort(Math.max(Short.MIN_VALUE, Math.min(Short.MAX_VALUE, dz)));
		}
	}

	public static class Handler implements IMessageHandler<AtmosphereLeakScanPacket, IMessage> {
		@Override
		public IMessage onMessage(final AtmosphereLeakScanPacket msg, MessageContext ctx) {
			if(msg != null && MakeNTMGreatAgain.proxy != null) {
				MakeNTMGreatAgain.proxy.scheduleClientTask(new Runnable() {
					@Override
					public void run() {
						MakeNTMGreatAgain.proxy.highlightHandheldAtmosphereLeaks(
								msg.dim, msg.originX, msg.originY, msg.originZ,
								msg.primaryX, msg.primaryY, msg.primaryZ,
								msg.leakBlocks, msg.durationMs);
					}
				});
			}
			return null;
		}
	}
}
