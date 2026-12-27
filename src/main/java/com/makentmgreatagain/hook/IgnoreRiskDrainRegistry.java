package com.makentmgreatagain.hook;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

import com.makentmgreatagain.init.ModNetwork;
import com.makentmgreatagain.packet.IgnoreRiskDrainSyncPacket;

import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.world.World;
import net.minecraft.world.WorldSavedData;
import net.minecraft.world.storage.MapStorage;

/**
 * 原版 HBM {@code TileEntityMachineDrain}「无视风险模式」持久化与双端镜像表。
 *
 * <p>不修改任何原版 {@code TileEntityMachineDrain} 的 NBT 结构，完全通过独立 {@link WorldSavedData}
 * 按维度保存启用了无视风险模式的原版排液管核心坐标，保证旧存档与航天版 100% 零冲突；
 * 客户端维护轻量化内存镜像（断线/切换维度自动同步与清空）。</p>
 */
public final class IgnoreRiskDrainRegistry {

    public static final String DATA_NAME = "mnga_ignore_risk_drains";

    /** 客户端内存镜像：dim -> packed(x,y,z) 集合（仅主线程读写，加锁防竞态）。 */
    private static final Object CLIENT_LOCK = new Object();
    private static final Map<Integer, Set<Long>> CLIENT_MIRROR = new HashMap<Integer, Set<Long>>();
    /** 原版排液管「室内积满冷凝水停排」运行期状态（无需落盘 NBT；双端同步用于停客户端假粒子与显示 HUD）。 */
    private static final Object WATERLOGGED_LOCK = new Object();
    private static final Map<Integer, Set<Long>> SERVER_WATERLOGGED = new HashMap<Integer, Set<Long>>();
    private static final Map<Integer, Set<Long>> CLIENT_WATERLOGGED = new HashMap<Integer, Set<Long>>();

    private IgnoreRiskDrainRegistry() {
    }

    /** 将世界坐标 (x, y, z) 紧凑打包为 64 位整数（支持 ±33,554,431 水平范围，0..255 高度）。 */
    public static long packPos(int x, int y, int z) {
        return (((long) x & 0x3FFFFFFL) << 38)
                | (((long) z & 0x3FFFFFFL) << 12)
                | ((long) y & 0xFFFL);
    }

    /** 双端通用查询：原版排液管核心坐标是否开启「无视风险模式」。 */
    public static boolean isVanillaDrainIgnoreRisk(World world, int x, int y, int z) {
        if (world == null || world.provider == null) return false;
        long key = packPos(x, y, z);
        if (world.isRemote) {
            synchronized (CLIENT_LOCK) {
                Set<Long> set = CLIENT_MIRROR.get(Integer.valueOf(world.provider.dimensionId));
                return set != null && set.contains(Long.valueOf(key));
            }
        }
        SaveData data = getServerData(world, false);
        return data != null && data.contains(key);
    }

    /** 服务端切换原版排液管核心的「无视风险模式」并广播同维度增量同步包。 */
    public static boolean toggleVanillaDrainIgnoreRisk(World world, int x, int y, int z) {
        if (world == null || world.isRemote || world.provider == null) return false;
        SaveData data = getServerData(world, true);
        if (data == null) return false;
        long key = packPos(x, y, z);
        boolean next = !data.contains(key);
        if (next) {
            data.add(key);
        } else {
            data.remove(key);
            setVanillaDrainWaterlogged(world, x, y, z, false);
        }
        broadcastDelta(world.provider.dimensionId, key, next);
        return next;
    }

    /** 服务端清理被破坏或已失效的原版排液管核心坐标。 */
    public static void removeVanillaDrain(World world, int x, int y, int z) {
        if (world == null || world.isRemote || world.provider == null) return;
        setVanillaDrainWaterlogged(world, x, y, z, false);
        SaveData data = getServerData(world, false);
        if (data == null) return;
        long key = packPos(x, y, z);
        if (data.remove(key)) {
            broadcastDelta(world.provider.dimensionId, key, false);
        }
    }

    /** 双端通用查询：原版排液管核心是否因室内积满冷凝水而处于回压停排态。 */
    public static boolean isVanillaDrainWaterlogged(World world, int x, int y, int z) {
        if (world == null || world.provider == null) return false;
        long key = packPos(x, y, z);
        Map<Integer, Set<Long>> map = world.isRemote ? CLIENT_WATERLOGGED : SERVER_WATERLOGGED;
        synchronized (WATERLOGGED_LOCK) {
            Set<Long> set = map.get(Integer.valueOf(world.provider.dimensionId));
            return set != null && set.contains(Long.valueOf(key));
        }
    }

    /** 服务端更新原版排液管满水回压态，并在状态变化时向同维度推送增量包。 */
    public static void setVanillaDrainWaterlogged(World world, int x, int y, int z, boolean waterlogged) {
        if (world == null || world.isRemote || world.provider == null) return;
        int dim = world.provider.dimensionId;
        long key = packPos(x, y, z);
        boolean changed;
        synchronized (WATERLOGGED_LOCK) {
            Integer dimKey = Integer.valueOf(dim);
            if (waterlogged) {
                Set<Long> set = SERVER_WATERLOGGED.get(dimKey);
                if (set == null) {
                    set = new HashSet<Long>();
                    SERVER_WATERLOGGED.put(dimKey, set);
                }
                changed = set.add(Long.valueOf(key));
            } else {
                Set<Long> set = SERVER_WATERLOGGED.get(dimKey);
                changed = (set != null && set.remove(Long.valueOf(key)));
                if (set != null && set.isEmpty()) {
                    SERVER_WATERLOGGED.remove(dimKey);
                }
            }
        }
        if (changed && ModNetwork.NETWORK != null) {
            ModNetwork.NETWORK.sendToDimension(IgnoreRiskDrainSyncPacket.waterloggedDelta(dim, key, waterlogged), dim);
        }
    }

    /** 玩家登录或切换维度时，同步当前维度全量原版无视风险排液管坐标给该玩家。 */
    public static void syncDimensionToPlayer(EntityPlayerMP player) {
        if (player == null || player.worldObj == null || player.worldObj.isRemote || player.worldObj.provider == null) return;
        if (ModNetwork.NETWORK == null) return;
        int dim = player.worldObj.provider.dimensionId;
        SaveData data = getServerData(player.worldObj, false);
        long[] keys = (data != null) ? data.snapshotArray() : new long[0];
        long[] wlKeys;
        synchronized (WATERLOGGED_LOCK) {
            Set<Long> wlSet = SERVER_WATERLOGGED.get(Integer.valueOf(dim));
            if (wlSet == null || wlSet.isEmpty()) {
                wlKeys = new long[0];
            } else {
                wlKeys = new long[wlSet.size()];
                int idx = 0;
                for (Long v : wlSet) {
                    if (v != null) wlKeys[idx++] = v.longValue();
                }
            }
        }
        ModNetwork.NETWORK.sendTo(IgnoreRiskDrainSyncPacket.fullDim(dim, keys, wlKeys), player);
    }

    private static void broadcastDelta(int dim, long key, boolean enabled) {
        if (ModNetwork.NETWORK == null) return;
        ModNetwork.NETWORK.sendToDimension(IgnoreRiskDrainSyncPacket.singleDelta(dim, key, enabled), dim);
    }

    /** 客户端应用服务端发来的全量快照。 */
    public static void applyClientFullDim(int dim, long[] keys, long[] waterloggedKeys) {
        synchronized (CLIENT_LOCK) {
            if (keys == null || keys.length == 0) {
                CLIENT_MIRROR.remove(Integer.valueOf(dim));
            } else {
                Set<Long> set = new HashSet<Long>(keys.length * 2);
                for (int i = 0; i < keys.length; i++) {
                    set.add(Long.valueOf(keys[i]));
                }
                CLIENT_MIRROR.put(Integer.valueOf(dim), set);
            }
        }
        synchronized (WATERLOGGED_LOCK) {
            if (waterloggedKeys == null || waterloggedKeys.length == 0) {
                CLIENT_WATERLOGGED.remove(Integer.valueOf(dim));
            } else {
                Set<Long> set = new HashSet<Long>(waterloggedKeys.length * 2);
                for (int i = 0; i < waterloggedKeys.length; i++) {
                    set.add(Long.valueOf(waterloggedKeys[i]));
                }
                CLIENT_WATERLOGGED.put(Integer.valueOf(dim), set);
            }
        }
    }

    /** 客户端应用服务端发来的单点满水回压态增量。 */
    public static void applyClientWaterloggedDelta(int dim, long key, boolean waterlogged) {
        synchronized (WATERLOGGED_LOCK) {
            Integer dimKey = Integer.valueOf(dim);
            if (waterlogged) {
                Set<Long> set = CLIENT_WATERLOGGED.get(dimKey);
                if (set == null) {
                    set = new HashSet<Long>();
                    CLIENT_WATERLOGGED.put(dimKey, set);
                }
                set.add(Long.valueOf(key));
            } else {
                Set<Long> set = CLIENT_WATERLOGGED.get(dimKey);
                if (set != null) {
                    set.remove(Long.valueOf(key));
                    if (set.isEmpty()) {
                        CLIENT_WATERLOGGED.remove(dimKey);
                    }
                }
            }
        }
    }

    /** 客户端应用服务端发来的单点增删增量。 */
    public static void applyClientDelta(int dim, long key, boolean enabled) {
        synchronized (CLIENT_LOCK) {
            Integer dimKey = Integer.valueOf(dim);
            if (enabled) {
                Set<Long> set = CLIENT_MIRROR.get(dimKey);
                if (set == null) {
                    set = new HashSet<Long>();
                    CLIENT_MIRROR.put(dimKey, set);
                }
                set.add(Long.valueOf(key));
            } else {
                Set<Long> set = CLIENT_MIRROR.get(dimKey);
                if (set != null) {
                    set.remove(Long.valueOf(key));
                    if (set.isEmpty()) {
                        CLIENT_MIRROR.remove(dimKey);
                    }
                }
            }
        }
    }

    /** 客户端断线 / 退档时彻底清空镜像，防止跨服残留。 */
    public static void clearClientMirror() {
        synchronized (CLIENT_LOCK) {
            CLIENT_MIRROR.clear();
        }
        synchronized (WATERLOGGED_LOCK) {
            CLIENT_WATERLOGGED.clear();
        }
    }

    /** 服务端停止时清空运行期满水回压缓存。 */
    public static void clearAllServerState() {
        synchronized (WATERLOGGED_LOCK) {
            SERVER_WATERLOGGED.clear();
        }
    }

    private static SaveData getServerData(World world, boolean createIfMissing) {
        if (world == null || world.isRemote) return null;
        MapStorage storage = world.perWorldStorage;
        if (storage == null) return null;
        WorldSavedData raw = storage.loadData(SaveData.class, DATA_NAME);
        if (raw instanceof SaveData) {
            return (SaveData) raw;
        }
        if (!createIfMissing) return null;
        SaveData created = new SaveData(DATA_NAME);
        storage.setData(DATA_NAME, created);
        return created;
    }

    public static class SaveData extends WorldSavedData {

        private final Set<Long> coords = new HashSet<Long>();

        public SaveData() {
            super(DATA_NAME);
        }

        public SaveData(String name) {
            super(name);
        }

        public synchronized boolean contains(long key) {
            return coords.contains(Long.valueOf(key));
        }

        public synchronized boolean add(long key) {
            if (coords.add(Long.valueOf(key))) {
                markDirty();
                return true;
            }
            return false;
        }

        public synchronized boolean remove(long key) {
            if (coords.remove(Long.valueOf(key))) {
                markDirty();
                return true;
            }
            return false;
        }

        public synchronized long[] snapshotArray() {
            long[] out = new long[coords.size()];
            int i = 0;
            for (Long v : coords) {
                if (v != null) out[i++] = v.longValue();
            }
            return out;
        }

        @Override
        public synchronized void readFromNBT(NBTTagCompound nbt) {
            coords.clear();
            if (nbt == null) return;
            int[] hi = nbt.getIntArray("hi");
            int[] lo = nbt.getIntArray("lo");
            int n = Math.min(hi.length, lo.length);
            for (int i = 0; i < n; i++) {
                long key = (((long) hi[i]) << 32) | (((long) lo[i]) & 0xFFFFFFFFL);
                coords.add(Long.valueOf(key));
            }
        }

        @Override
        public synchronized void writeToNBT(NBTTagCompound nbt) {
            if (nbt == null) return;
            int n = coords.size();
            int[] hi = new int[n];
            int[] lo = new int[n];
            int i = 0;
            for (Long v : coords) {
                long key = (v != null) ? v.longValue() : 0L;
                hi[i] = (int) (key >>> 32);
                lo[i] = (int) key;
                i++;
            }
            nbt.setIntArray("hi", hi);
            nbt.setIntArray("lo", lo);
        }
    }
}
