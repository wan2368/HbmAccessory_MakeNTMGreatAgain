package com.makentmgreatagain.packet;

import java.io.ByteArrayOutputStream;
import java.util.zip.Deflater;

import com.makentmgreatagain.MakeNTMGreatAgain;

import cpw.mods.fml.common.network.simpleimpl.IMessage;
import cpw.mods.fml.common.network.simpleimpl.IMessageHandler;
import cpw.mods.fml.common.network.simpleimpl.MessageContext;
import io.netty.buffer.ByteBuf;

/**
 * 单刻逐玩家 {@code BufPacket} 批处理与自适应压缩数据包（S→C）。
 *
 * <p>把原本每刻向同一玩家分别发送的几十～数百个微小 {@code BufPacket}
 * （各自携带 S3F / FML / TCP 帧头）合并为单刻 1 个网络包，
 * 总负载达到 256 字节时以 {@link Deflater#BEST_SPEED} 快速压缩（仅当压缩后更小才启用）。
 * 客户端按原顺序逐条切片回放至对应 {@code IBufPacketReceiver.deserialize(ByteBuf)}，
 * 视觉、动画、储罐与电量保持 100% 原生 20 Hz 实时表现。</p>
 */
public class BufBatchPacket implements IMessage {

	/** 启用快速压缩的最小原始字节阈值。 */
	public static final int COMPRESS_THRESHOLD = 256;
	/** 单个批处理包允许的最大解压后大小上限（4 MB 防恶意/异常包）。 */
	public static final int MAX_RAW_BYTES = 4 * 1024 * 1024;

	private int dimensionId;
	private boolean compressed;
	private int rawLength;
	private byte[] wireData;

	public BufBatchPacket() {
		this.wireData = new byte[0];
	}

	public BufBatchPacket(int dimensionId, byte[] rawPayload) {
		this.dimensionId = dimensionId;
		if(rawPayload == null || rawPayload.length == 0) {
			this.compressed = false;
			this.rawLength = 0;
			this.wireData = new byte[0];
			return;
		}
		this.rawLength = rawPayload.length;
		if(rawPayload.length >= COMPRESS_THRESHOLD) {
			byte[] deflated = tryDeflate(rawPayload);
			if(deflated != null && deflated.length < rawPayload.length) {
				this.compressed = true;
				this.wireData = deflated;
				return;
			}
		}
		this.compressed = false;
		this.wireData = rawPayload;
	}

	private static byte[] tryDeflate(byte[] input) {
		Deflater def = new Deflater(Deflater.BEST_SPEED);
		try {
			def.setInput(input);
			def.finish();
			ByteArrayOutputStream out = new ByteArrayOutputStream(Math.min(input.length, 4096));
			byte[] tmp = new byte[1024];
			while(!def.finished()) {
				int n = def.deflate(tmp);
				if(n <= 0) break;
				out.write(tmp, 0, n);
				if(out.size() >= input.length) {
					return null;
				}
			}
			return out.toByteArray();
		} catch(Throwable ignored) {
			return null;
		} finally {
			def.end();
		}
	}

	@Override
	public void toBytes(ByteBuf buf) {
		buf.writeInt(this.dimensionId);
		buf.writeBoolean(this.compressed);
		if(this.compressed) {
			buf.writeInt(this.rawLength);
		}
		int len = this.wireData != null ? this.wireData.length : 0;
		buf.writeInt(len);
		if(len > 0) {
			buf.writeBytes(this.wireData, 0, len);
		}
	}

	@Override
	public void fromBytes(ByteBuf buf) {
		if(buf.readableBytes() < 9) {
			this.compressed = false;
			this.rawLength = 0;
			this.wireData = new byte[0];
			return;
		}
		this.dimensionId = buf.readInt();
		this.compressed = buf.readBoolean();
		if(this.compressed) {
			if(buf.readableBytes() < 8) {
				this.compressed = false;
				this.rawLength = 0;
				this.wireData = new byte[0];
				return;
			}
			this.rawLength = buf.readInt();
		} else {
			this.rawLength = 0;
		}
		int len = buf.readInt();
		if(len <= 0 || len > buf.readableBytes() || len > MAX_RAW_BYTES) {
			this.wireData = new byte[0];
			this.rawLength = 0;
			this.compressed = false;
			return;
		}
		this.wireData = new byte[len];
		buf.readBytes(this.wireData);
	}

	public static class Handler implements IMessageHandler<BufBatchPacket, IMessage> {

		@Override
		public IMessage onMessage(BufBatchPacket msg, MessageContext ctx) {
			if(msg != null && msg.wireData != null && msg.wireData.length > 0 && MakeNTMGreatAgain.proxy != null) {
				MakeNTMGreatAgain.proxy.handleBufBatchClient(msg.dimensionId, msg.compressed, msg.rawLength, msg.wireData);
			}
			return null;
		}
	}
}
