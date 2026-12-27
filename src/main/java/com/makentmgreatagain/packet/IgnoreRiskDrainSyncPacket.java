package com.makentmgreatagain.packet;

import com.makentmgreatagain.MakeNTMGreatAgain;
import com.makentmgreatagain.hook.IgnoreRiskDrainRegistry;

import cpw.mods.fml.common.network.simpleimpl.IMessage;
import cpw.mods.fml.common.network.simpleimpl.IMessageHandler;
import cpw.mods.fml.common.network.simpleimpl.MessageContext;
import cpw.mods.fml.relauncher.Side;
import io.netty.buffer.ByteBuf;

/**
 * 服务端 → 客户端：同步原版 HBM 排液管「无视风险模式」坐标表（登录/换维全量快照 + 切换/拆除单点增量）。
 */
public class IgnoreRiskDrainSyncPacket implements IMessage {

    private static final int MAX_ENTRIES = 16384;

    public static final byte KIND_FULL_DIM = 0;
    public static final byte KIND_IGNORE_RISK_DELTA = 1;
    public static final byte KIND_WATERLOGGED_DELTA = 2;

    public byte kind;
    public int dimension;
    public boolean enabled;
    public long singleKey;
    public long[] keys;
    public long[] waterloggedKeys;

    public IgnoreRiskDrainSyncPacket() {
    }

    public static IgnoreRiskDrainSyncPacket fullDim(int dim, long[] keys, long[] waterloggedKeys) {
        IgnoreRiskDrainSyncPacket p = new IgnoreRiskDrainSyncPacket();
        p.kind = KIND_FULL_DIM;
        p.dimension = dim;
        p.keys = (keys != null) ? keys : new long[0];
        p.waterloggedKeys = (waterloggedKeys != null) ? waterloggedKeys : new long[0];
        return p;
    }

    public static IgnoreRiskDrainSyncPacket singleDelta(int dim, long key, boolean enabled) {
        IgnoreRiskDrainSyncPacket p = new IgnoreRiskDrainSyncPacket();
        p.kind = KIND_IGNORE_RISK_DELTA;
        p.dimension = dim;
        p.singleKey = key;
        p.enabled = enabled;
        return p;
    }

    public static IgnoreRiskDrainSyncPacket waterloggedDelta(int dim, long key, boolean waterlogged) {
        IgnoreRiskDrainSyncPacket p = new IgnoreRiskDrainSyncPacket();
        p.kind = KIND_WATERLOGGED_DELTA;
        p.dimension = dim;
        p.singleKey = key;
        p.enabled = waterlogged;
        return p;
    }

    @Override
    public void fromBytes(ByteBuf buf) {
        this.kind = buf.readByte();
        this.dimension = buf.readInt();
        if (this.kind == KIND_FULL_DIM) {
            int n = clampLen(buf.readInt());
            this.keys = new long[n];
            for (int i = 0; i < n; i++) {
                this.keys[i] = buf.readLong();
            }
            int m = clampLen(buf.readInt());
            this.waterloggedKeys = new long[m];
            for (int i = 0; i < m; i++) {
                this.waterloggedKeys[i] = buf.readLong();
            }
        } else {
            this.singleKey = buf.readLong();
            this.enabled = buf.readBoolean();
        }
    }

    @Override
    public void toBytes(ByteBuf buf) {
        buf.writeByte(this.kind);
        buf.writeInt(this.dimension);
        if (this.kind == KIND_FULL_DIM) {
            int n = (this.keys == null) ? 0 : Math.min(this.keys.length, MAX_ENTRIES);
            buf.writeInt(n);
            for (int i = 0; i < n; i++) {
                buf.writeLong(this.keys[i]);
            }
            int m = (this.waterloggedKeys == null) ? 0 : Math.min(this.waterloggedKeys.length, MAX_ENTRIES);
            buf.writeInt(m);
            for (int i = 0; i < m; i++) {
                buf.writeLong(this.waterloggedKeys[i]);
            }
        } else {
            buf.writeLong(this.singleKey);
            buf.writeBoolean(this.enabled);
        }
    }

    private static int clampLen(int n) {
        if (n < 0) return 0;
        return Math.min(n, MAX_ENTRIES);
    }

    public static class Handler implements IMessageHandler<IgnoreRiskDrainSyncPacket, IMessage> {
        @Override
        public IMessage onMessage(final IgnoreRiskDrainSyncPacket msg, MessageContext ctx) {
            if (ctx.side != Side.CLIENT || msg == null || MakeNTMGreatAgain.proxy == null) return null;
            final byte kind = msg.kind;
            final int dim = msg.dimension;
            final long singleKey = msg.singleKey;
            final boolean enabled = msg.enabled;
            final long[] keysCopy = (msg.keys != null) ? msg.keys.clone() : null;
            final long[] wlCopy = (msg.waterloggedKeys != null) ? msg.waterloggedKeys.clone() : null;
            MakeNTMGreatAgain.proxy.scheduleClientTask(new Runnable() {
                @Override
                public void run() {
                    if (kind == KIND_FULL_DIM) {
                        IgnoreRiskDrainRegistry.applyClientFullDim(dim, keysCopy, wlCopy);
                    } else if (kind == KIND_IGNORE_RISK_DELTA) {
                        IgnoreRiskDrainRegistry.applyClientDelta(dim, singleKey, enabled);
                    } else if (kind == KIND_WATERLOGGED_DELTA) {
                        IgnoreRiskDrainRegistry.applyClientWaterloggedDelta(dim, singleKey, enabled);
                    }
                }
            });
            return null;
        }
    }
}
