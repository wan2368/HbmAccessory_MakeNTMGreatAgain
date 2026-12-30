package com.makentmgreatagain.packet;

import com.makentmgreatagain.MakeNTMGreatAgain;

import cpw.mods.fml.common.network.simpleimpl.IMessage;
import cpw.mods.fml.common.network.simpleimpl.IMessageHandler;
import cpw.mods.fml.common.network.simpleimpl.MessageContext;
import io.netty.buffer.ByteBuf;

/**
 * 热源探测仪 3D 热成像标亮与密闭室冷岛轮廓同步包（S→C，仅定向发送给发起扫描的玩家）：
 * <ul>
 *   <li>携带最多 16 个热源方块（红橙色）、24 个薄弱渗热墙块（琥珀黄）、24 个室内冷源块（冰蓝）坐标；</li>
 *   <li>可选携带当前密闭室水平包围盒与权威室温，供客户端 2D 极简热岛视图在图上精确绘出「冷室孤岛」。</li>
 * </ul>
 */
public class ThermalOverlayPacket implements IMessage {

	private static final int MAX_HOT  = 16;
	private static final int MAX_WEAK = 24;
	private static final int MAX_COLD = 24;

	private int dim;
	private int originX, originY, originZ;
	private int durationMs;
	private boolean drawGuideToFirstHot;
	private boolean hasRoomBounds;
	private int roomMinX, roomMinZ, roomMaxX, roomMaxZ;
	private short roomTempC;
	private int[] hotBlocks;
	private int[] weakBlocks;
	private int[] coldBlocks;

	public ThermalOverlayPacket() {}

	public ThermalOverlayPacket(int dim, int originX, int originY, int originZ,
			int durationMs, boolean drawGuideToFirstHot,
			boolean hasRoomBounds, int roomMinX, int roomMinZ, int roomMaxX, int roomMaxZ, float roomTempC,
			int[] hotBlocks, int[] weakBlocks, int[] coldBlocks) {
		this.dim = dim;
		this.originX = originX;
		this.originY = originY;
		this.originZ = originZ;
		this.durationMs = durationMs;
		this.drawGuideToFirstHot = drawGuideToFirstHot;
		this.hasRoomBounds = hasRoomBounds;
		this.roomMinX = roomMinX;
		this.roomMinZ = roomMinZ;
		this.roomMaxX = roomMaxX;
		this.roomMaxZ = roomMaxZ;
		this.roomTempC = (short) Math.max(-200, Math.min(2000, Math.round(roomTempC)));
		this.hotBlocks  = clampCopy(hotBlocks, MAX_HOT);
		this.weakBlocks = clampCopy(weakBlocks, MAX_WEAK);
		this.coldBlocks = clampCopy(coldBlocks, MAX_COLD);
	}

	private static int[] clampCopy(int[] src, int maxBlocks) {
		if(src == null || src.length < 3) return new int[0];
		int count = Math.min(maxBlocks, src.length / 3);
		int[] out = new int[count * 3];
		System.arraycopy(src, 0, out, 0, count * 3);
		return out;
	}

	@Override
	public void fromBytes(ByteBuf buf) {
		this.dim = buf.readInt();
		this.originX = buf.readInt();
		this.originY = buf.readInt();
		this.originZ = buf.readInt();
		this.durationMs = buf.readInt();
		byte flags = buf.readByte();
		this.drawGuideToFirstHot = (flags & 1) != 0;
		this.hasRoomBounds = (flags & 2) != 0;
		if(this.hasRoomBounds) {
			this.roomMinX = buf.readInt();
			this.roomMinZ = buf.readInt();
			this.roomMaxX = buf.readInt();
			this.roomMaxZ = buf.readInt();
			this.roomTempC = buf.readShort();
		} else {
			this.roomMinX = this.roomMinZ = this.roomMaxX = this.roomMaxZ = 0;
			this.roomTempC = 24;
		}
		this.hotBlocks  = readRelativeBlocks(buf, MAX_HOT);
		this.weakBlocks = readRelativeBlocks(buf, MAX_WEAK);
		this.coldBlocks = readRelativeBlocks(buf, MAX_COLD);
	}

	@Override
	public void toBytes(ByteBuf buf) {
		buf.writeInt(this.dim);
		buf.writeInt(this.originX);
		buf.writeInt(this.originY);
		buf.writeInt(this.originZ);
		buf.writeInt(this.durationMs);
		byte flags = (byte) ((this.drawGuideToFirstHot ? 1 : 0) | (this.hasRoomBounds ? 2 : 0));
		buf.writeByte(flags);
		if(this.hasRoomBounds) {
			buf.writeInt(this.roomMinX);
			buf.writeInt(this.roomMinZ);
			buf.writeInt(this.roomMaxX);
			buf.writeInt(this.roomMaxZ);
			buf.writeShort(this.roomTempC);
		}
		writeRelativeBlocks(buf, this.hotBlocks, MAX_HOT);
		writeRelativeBlocks(buf, this.weakBlocks, MAX_WEAK);
		writeRelativeBlocks(buf, this.coldBlocks, MAX_COLD);
	}

	private int[] readRelativeBlocks(ByteBuf buf, int maxBlocks) {
		int count = buf.readUnsignedByte();
		if(count <= 0 || count > maxBlocks) return new int[0];
		int[] out = new int[count * 3];
		for(int i = 0; i < count; i++) {
			out[i * 3]     = this.originX + buf.readShort();
			out[i * 3 + 1] = this.originY + buf.readShort();
			out[i * 3 + 2] = this.originZ + buf.readShort();
		}
		return out;
	}

	private void writeRelativeBlocks(ByteBuf buf, int[] arr, int maxBlocks) {
		int count = arr != null ? Math.min(maxBlocks, arr.length / 3) : 0;
		buf.writeByte(count);
		for(int i = 0; i < count; i++) {
			buf.writeShort(clampShort(arr[i * 3]     - this.originX));
			buf.writeShort(clampShort(arr[i * 3 + 1] - this.originY));
			buf.writeShort(clampShort(arr[i * 3 + 2] - this.originZ));
		}
	}

	private static int clampShort(int v) {
		return Math.max(Short.MIN_VALUE, Math.min(Short.MAX_VALUE, v));
	}

	public static class Handler implements IMessageHandler<ThermalOverlayPacket, IMessage> {
		@Override
		public IMessage onMessage(final ThermalOverlayPacket msg, MessageContext ctx) {
			if(msg != null && MakeNTMGreatAgain.proxy != null) {
				MakeNTMGreatAgain.proxy.scheduleClientTask(new Runnable() {
					@Override
					public void run() {
						MakeNTMGreatAgain.proxy.applyThermalScannerOverlay(
								msg.dim, msg.originX, msg.originY, msg.originZ,
								msg.durationMs, msg.drawGuideToFirstHot,
								msg.hasRoomBounds, msg.roomMinX, msg.roomMinZ, msg.roomMaxX, msg.roomMaxZ, msg.roomTempC,
								msg.hotBlocks, msg.weakBlocks, msg.coldBlocks);
					}
				});
			}
			return null;
		}
	}
}
