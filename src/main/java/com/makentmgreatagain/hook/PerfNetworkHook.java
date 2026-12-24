package com.makentmgreatagain.hook;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.WeakHashMap;

import com.hbm.handler.pollution.PollutionHandler;
import com.hbm.handler.threading.PacketThreading;
import com.hbm.main.NetworkHandler;
import com.hbm.potion.HbmPotion;
import com.hbm.saveddata.TomSaveData;
import com.hbm.tileentity.TileEntityLoadedBase;
import com.makentmgreatagain.config.GlobalConfig;
import com.makentmgreatagain.europa.EuropaSpaceCompat;
import com.makentmgreatagain.init.ModNetwork;
import com.makentmgreatagain.packet.BufBatchPacket;

import cpw.mods.fml.common.eventhandler.EventPriority;
import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import cpw.mods.fml.common.gameevent.PlayerEvent;
import cpw.mods.fml.common.gameevent.TickEvent;
import cpw.mods.fml.common.network.simpleimpl.IMessage;
import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.world.World;

/**
 * 服务端/客户端零效果改动网络优化钩子（同时兼容原版 HBM 5911 与航天版 H261）：
 * <ol>
 *   <li>拦截 {@code TileEntityLoadedBase.networkPackNT}：复用线程局部序列化缓冲、无玩家在范围内跳过序列化、
 *       坐标错峰 1 Hz 静止心跳、按玩家合包并经 {@link BufBatchPacket} 单刻一次发出；</li>
 *   <li>航天版 {@code TileEntityMachineStardar} 64 KB 高度图仅发给正在打开该 Stardar 界面的玩家，
 *       周边 250 格旁观者只收 12 字节天线朝向；</li>
 *   <li>修复 {@code BufPacket.Handler} 未加载区块的 Netty {@code ByteBuf} 泄漏；</li>
 *   <li>修复 {@code HbmLivingProps.deserialize} 漏清空 {@code contamination} 导致的 20 Hz 列表内存泄漏；</li>
 *   <li>{@code ExtPropPacket} 与 {@code PermaSyncPacket} 字节级去重（变化立即 20 Hz 发出，无变化自动 1 Hz 心跳；
 *       航天版额外精准忽略每刻自增的 {@code WorldProviderCelestial.worldTime} 并在非 Trait 刻跳过无意义的卫星全量序列化）。</li>
 * </ol>
 *
 * <p>所有被 ASM 直接调用的方法签名严格只使用 {@code Object} / 原始类型，确保开发与混淆（SRG）环境描述符 100% 一致。</p>
 */
public final class PerfNetworkHook {

	/** 单包原始字节上限（超过则自动拆分为下一个批处理包，远低于 Forge 2 MB 单包上限）。 */
	private static final int MAX_BATCH_RAW_BYTES = 512 * 1024;
	/** 静止机器心跳间隔（20 tick = 1.0s，与原版 HBM 一致，仅做了坐标错峰消除齐射尖峰）。 */
	private static final long IDLE_HEARTBEAT_TICKS = 20L;

	private PerfNetworkHook() {}

	// =========================================================================
	// 1. TileEntityLoadedBase.networkPackNT 单刻逐玩家合包 + 错峰去重
	// =========================================================================

	private static final class TeSyncState {
		byte[] lastBytes;
		long lastSentTick = Long.MIN_VALUE;
		final int stagger;

		TeSyncState(int x, int y, int z) {
			int h = x * 73856093 ^ y * 19349663 ^ z * 83492791;
			this.stagger = Math.abs(h % 20);
		}
	}

	private static final class BatchEntry {
		final int x, y, z;
		final byte[] payload;

		BatchEntry(int x, int y, int z, byte[] payload) {
			this.x = x;
			this.y = y;
			this.z = z;
			this.payload = payload;
		}
	}

	private static final class PlayerBatch {
		int dimensionId = Integer.MIN_VALUE;
		final ArrayList<BatchEntry> entries = new ArrayList<BatchEntry>(64);
		int approxBytes = 4;

		void add(int dimId, BatchEntry e) {
			if(this.dimensionId != dimId) {
				entries.clear();
				approxBytes = 4;
				this.dimensionId = dimId;
			}
			entries.add(e);
			approxBytes += 16 + e.payload.length;
		}

		void clear() {
			entries.clear();
			approxBytes = 4;
		}
	}

	private static final WeakHashMap<TileEntityLoadedBase, TeSyncState> TE_SYNC_MAP =
			new WeakHashMap<TileEntityLoadedBase, TeSyncState>();
	private static final IdentityHashMap<EntityPlayerMP, PlayerBatch> PLAYER_BATCHES =
			new IdentityHashMap<EntityPlayerMP, PlayerBatch>();
	private static final ArrayList<EntityPlayerMP> RECIPIENT_SCRATCH = new ArrayList<EntityPlayerMP>(16);

	private static final ThreadLocal<ByteBuf> SERIALIZE_SCRATCH = new ThreadLocal<ByteBuf>() {
		@Override
		protected ByteBuf initialValue() {
			return Unpooled.buffer(4096);
		}
	};
	private static final ThreadLocal<Boolean> IN_SERIALIZE = new ThreadLocal<Boolean>();

	// 航天版 TileEntityMachineStardar 高度图定向同步反射缓存
	private static boolean stardarReflInit = false;
	private static Class<?> clsStardar = null;
	private static Field fStardarUpdateHeightmap = null;
	private static Class<?> clsContainerStardar = null;
	private static Field fContainerStardarTile = null;

	private static void ensureStardarReflection() {
		if(stardarReflInit) return;
		stardarReflInit = true;
		if(!EuropaSpaceCompat.isSpaceModLoaded()) return;
		try {
			clsStardar = Class.forName("com.hbm.tileentity.machine.TileEntityMachineStardar");
			fStardarUpdateHeightmap = clsStardar.getField("updateHeightmap");
			clsContainerStardar = Class.forName("com.hbm.inventory.container.ContainerStardar");
			// 沿父类链查找 tile 字段（X5911_H261 中 ContainerStardar 继承 ContainerBase.tile，类型为 IInventory）
			Field fallbackTile = null;
			for(Class<?> c = clsContainerStardar; c != null && c != Object.class; c = c.getSuperclass()) {
				for(Field f : c.getDeclaredFields()) {
					if(clsStardar.isAssignableFrom(f.getType())) {
						f.setAccessible(true);
						fContainerStardarTile = f;
						break;
					}
					if(fallbackTile == null && "tile".equals(f.getName()) && f.getType().isAssignableFrom(clsStardar)) {
						f.setAccessible(true);
						fallbackTile = f;
					}
				}
				if(fContainerStardarTile != null) break;
			}
			if(fContainerStardarTile == null) {
				fContainerStardarTile = fallbackTile;
			}
		} catch(Throwable ignored) {
			clsStardar = null;
			fStardarUpdateHeightmap = null;
			clsContainerStardar = null;
			fContainerStardarTile = null;
		}
	}

	/**
	 * 由 ASM 注入至 {@code TileEntityLoadedBase.networkPackNT(int range)} 开头。
	 * 返回 {@code true} 表示本钩子已完整接管本次同步；返回 {@code false} 时回退至原版 HBM 逻辑。
	 */
	public static boolean handleNetworkPackNT(Object teObj, int range) {
		if(!GlobalConfig.enableBufPacketBatching || ModNetwork.NETWORK == null) return false;
		if(!(teObj instanceof TileEntityLoadedBase)) return false;

		TileEntityLoadedBase te = (TileEntityLoadedBase) teObj;
		World world = te.getWorldObj();
		if(world == null || world.isRemote) return true;
		if(range <= 0) return true;

		@SuppressWarnings("rawtypes")
		List players = world.playerEntities;
		if(players == null || players.isEmpty()) return true;

		double rangeSq = (double) range * (double) range;
		int tx = te.xCoord;
		int ty = te.yCoord;
		int tz = te.zCoord;

		// 先做空间过滤：范围内无玩家时直接跳过 serialize()，零 CPU 与内存开销
		ArrayList<EntityPlayerMP> targets;
		boolean nested = Boolean.TRUE.equals(IN_SERIALIZE.get());
		if(!nested) {
			RECIPIENT_SCRATCH.clear();
			targets = RECIPIENT_SCRATCH;
		} else {
			targets = new ArrayList<EntityPlayerMP>(4);
		}

		for(int i = 0; i < players.size(); i++) {
			Object o = players.get(i);
			if(!(o instanceof EntityPlayerMP)) continue;
			EntityPlayerMP p = (EntityPlayerMP) o;
			if(p.playerNetServerHandler == null) continue;
			double dx = tx - p.posX;
			double dy = ty - p.posY;
			double dz = tz - p.posZ;
			if(dx * dx + dy * dy + dz * dz < rangeSq) {
				targets.add(p);
			}
		}
		if(targets.isEmpty()) return true;

		// 航天版 Stardar 64 KB 高度图专项分流：仅发给打开该机器 GUI 的玩家，250 格内其他玩家只收 12 字节天线状态
		if(EuropaSpaceCompat.isSpaceModLoaded()) {
			ensureStardarReflection();
			if(clsStardar != null && fStardarUpdateHeightmap != null && clsStardar.isInstance(te)) {
				try {
					if(fStardarUpdateHeightmap.getBoolean(te)) {
						return handleStardarHeightmapSplit(te, targets, world.getTotalWorldTime());
					}
				} catch(Throwable ignored) {}
			}
		}

		return serializeAndQueue(te, targets, world.getTotalWorldTime(), nested, false);
	}

	private static boolean handleStardarHeightmapSplit(TileEntityLoadedBase te,
			ArrayList<EntityPlayerMP> allTargets, long now) {
		ArrayList<EntityPlayerMP> viewers = new ArrayList<EntityPlayerMP>(2);
		ArrayList<EntityPlayerMP> bystanders = new ArrayList<EntityPlayerMP>(allTargets.size());

		for(int i = 0; i < allTargets.size(); i++) {
			EntityPlayerMP p = allTargets.get(i);
			boolean viewingThis = false;
			if(clsContainerStardar != null && p.openContainer != null && clsContainerStardar.isInstance(p.openContainer)) {
				if(fContainerStardarTile == null) {
					viewingThis = true;
				} else {
					try {
						viewingThis = (fContainerStardarTile.get(p.openContainer) == te);
					} catch(Throwable ignored) {
						viewingThis = true;
					}
				}
			}
			if(viewingThis) viewers.add(p);
			else bystanders.add(p);
		}

		if(!viewers.isEmpty()) {
			// 仅向 GUI 查看者发送含 64 KB 高度图的包（且不污染常规 12 字节状态的去重缓存）
			serializeAndQueue(te, viewers, now, true, true);
		}
		if(!bystanders.isEmpty()) {
			try {
				fStardarUpdateHeightmap.setBoolean(te, false);
				serializeAndQueue(te, bystanders, now, true, false);
			} catch(Throwable ignored) {
			} finally {
				try { fStardarUpdateHeightmap.setBoolean(te, true); } catch(Throwable ignored) {}
			}
		}
		return true;
	}

	private static boolean serializeAndQueue(TileEntityLoadedBase te, ArrayList<EntityPlayerMP> targets,
			long now, boolean nested, boolean forceBypassCache) {
		ByteBuf scratch = nested ? Unpooled.buffer(512) : SERIALIZE_SCRATCH.get();
		if(!nested) {
			IN_SERIALIZE.set(Boolean.TRUE);
		}
		try {
			scratch.clear();
			te.serialize(scratch);
			int len = scratch.readableBytes();

			byte[] toSend;
			if(forceBypassCache) {
				toSend = new byte[len];
				scratch.getBytes(scratch.readerIndex(), toSend, 0, len);
			} else {
				TeSyncState state;
				synchronized(TE_SYNC_MAP) {
					state = TE_SYNC_MAP.get(te);
					if(state == null) {
						state = new TeSyncState(te.xCoord, te.yCoord, te.zCoord);
						TE_SYNC_MAP.put(te, state);
					}
				}

				boolean unchanged = state.lastBytes != null && equalsBuf(scratch, state.lastBytes);
				if(unchanged) {
					if((now - state.lastSentTick) < IDLE_HEARTBEAT_TICKS) {
						return true;
					}
					state.lastSentTick = now;
					toSend = state.lastBytes;
				} else {
					byte[] fresh = new byte[len];
					scratch.getBytes(scratch.readerIndex(), fresh, 0, len);
					if(state.lastBytes == null) {
						// 首次发送按坐标错峰初始化 lastSentTick，让全服闲置心跳自然均匀分散至 0..19 刻
						state.lastSentTick = now - state.stagger;
					} else {
						state.lastSentTick = now;
					}
					state.lastBytes = fresh;
					toSend = fresh;
				}
			}

			int dimId = (te.getWorldObj() != null && te.getWorldObj().provider != null)
					? te.getWorldObj().provider.dimensionId : 0;
			BatchEntry entry = new BatchEntry(te.xCoord, te.yCoord, te.zCoord, toSend);
			synchronized(PLAYER_BATCHES) {
				for(int i = 0; i < targets.size(); i++) {
					EntityPlayerMP p = targets.get(i);
					PlayerBatch batch = PLAYER_BATCHES.get(p);
					if(batch == null) {
						batch = new PlayerBatch();
						PLAYER_BATCHES.put(p, batch);
					}
					batch.add(dimId, entry);
				}
			}
			return true;
		} catch(Throwable t) {
			return false;
		} finally {
			if(nested) {
				if(scratch.refCnt() > 0) scratch.release();
			} else {
				// 防止极大单次序列化（如 Stardar 64 KB）永久占住线程局部大数组
				if(scratch.capacity() > 32768) {
					SERIALIZE_SCRATCH.set(Unpooled.buffer(4096));
				}
				IN_SERIALIZE.remove();
			}
		}
	}

	private static boolean equalsBuf(ByteBuf buf, byte[] arr) {
		int len = buf.readableBytes();
		if(arr == null || len != arr.length) return false;
		int rIdx = buf.readerIndex();
		if(buf.hasArray()) {
			byte[] backing = buf.array();
			int off = buf.arrayOffset() + rIdx;
			for(int i = 0; i < len; i++) {
				if(backing[off + i] != arr[i]) return false;
			}
			return true;
		}
		for(int i = 0; i < len; i++) {
			if(buf.getByte(rIdx + i) != arr[i]) return false;
		}
		return true;
	}

	/** 每服务端刻末统一把每名玩家的待发 {@code BufPacket} 压缩合并为 1 个 {@link BufBatchPacket} 发出。 */
	public static void flushAllPlayerBatches() {
		if(ModNetwork.NETWORK == null) {
			synchronized(PLAYER_BATCHES) {
				PLAYER_BATCHES.clear();
			}
			return;
		}
		synchronized(PLAYER_BATCHES) {
			if(PLAYER_BATCHES.isEmpty()) return;
			ByteBuf packBuf = SERIALIZE_SCRATCH.get();
			for(Map.Entry<EntityPlayerMP, PlayerBatch> e : PLAYER_BATCHES.entrySet()) {
				EntityPlayerMP player = e.getKey();
				PlayerBatch batch = e.getValue();
				if(player == null || player.playerNetServerHandler == null || batch == null || batch.entries.isEmpty()) {
					if(batch != null) batch.clear();
					continue;
				}
				if(player.worldObj != null && player.worldObj.provider != null
						&& player.worldObj.provider.dimensionId == batch.dimensionId) {
					sendEntriesChunked(player, batch.dimensionId, batch.entries, packBuf);
				}
				batch.clear();
			}
			if(packBuf.capacity() > 65536) {
				SERIALIZE_SCRATCH.set(Unpooled.buffer(4096));
			}
		}
	}

	private static void sendEntriesChunked(EntityPlayerMP player, int dimId, ArrayList<BatchEntry> entries, ByteBuf packBuf) {
		int total = entries.size();
		int idx = 0;
		while(idx < total) {
			int start = idx;
			int chunkBytes = 4;
			int count = 0;
			while(idx < total) {
				BatchEntry be = entries.get(idx);
				int entrySize = 16 + be.payload.length;
				if(count > 0 && chunkBytes + entrySize > MAX_BATCH_RAW_BYTES) break;
				chunkBytes += entrySize;
				count++;
				idx++;
			}

			packBuf.clear();
			packBuf.writeInt(count);
			for(int k = start; k < start + count; k++) {
				BatchEntry be = entries.get(k);
				packBuf.writeInt(be.x);
				packBuf.writeInt(be.y);
				packBuf.writeInt(be.z);
				packBuf.writeInt(be.payload.length);
				if(be.payload.length > 0) {
					packBuf.writeBytes(be.payload);
				}
			}
			byte[] raw = new byte[packBuf.readableBytes()];
			packBuf.getBytes(packBuf.readerIndex(), raw, 0, raw.length);
			try {
				ModNetwork.NETWORK.sendTo(new BufBatchPacket(dimId, raw), player);
			} catch(Throwable ignored) {}
		}
	}

	// =========================================================================
	// 2. BufPacket.Handler ByteBuf 泄漏修复 & HbmLivingProps.contamination 泄漏修复
	// =========================================================================

	/** 在 {@code BufPacket.Handler.onMessage} 返回前兜底释放未进入 try/finally 的 Netty ByteBuf。 */
	public static void releaseBufIfNeeded(Object bufObj) {
		if(bufObj instanceof ByteBuf) {
			ByteBuf b = (ByteBuf) bufObj;
			if(b.refCnt() > 0) {
				try { b.release(); } catch(Throwable ignored) {}
			}
		}
	}

	/** 在 {@code HbmLivingProps.deserialize(ByteBuf)} 读包前清空旧列表，消除 20 Hz 无限累加泄漏。 */
	@SuppressWarnings("rawtypes")
	public static void clearContaminationIfReadable(Object listObj, Object bufObj) {
		if(listObj instanceof List && bufObj instanceof ByteBuf) {
			if(((ByteBuf) bufObj).readableBytes() > 0) {
				((List) listObj).clear();
			}
		}
	}

	// =========================================================================
	// 3. ExtPropPacket 字节级去重（5911 & H261 通用）
	// =========================================================================

	private static final class ExtPropState {
		byte[] lastBytes;
		long lastSentTick = Long.MIN_VALUE;
		final int stagger;

		ExtPropState(int entityId) {
			this.stagger = Math.abs(entityId % 20);
		}
	}

	private static final Map<UUID, ExtPropState> EXT_PROP_MAP = new HashMap<UUID, ExtPropState>();

	/** 替换 {@code EntityEffectHandler.onUpdate} 中的每刻无条件 {@code ExtPropPacket} 发送。 */
	public static void sendExtPropDedup(Object packetObj, Object playerObj) {
		if(!(packetObj instanceof IMessage) || !(playerObj instanceof EntityPlayerMP)) return;
		IMessage pkt = (IMessage) packetObj;
		EntityPlayerMP player = (EntityPlayerMP) playerObj;
		if(!GlobalConfig.enablePermaAndExtPropDedup) {
			PacketThreading.createSendToThreadedPacket(pkt, player);
			return;
		}
		World world = player.worldObj;
		if(world == null) return;
		long now = world.getTotalWorldTime();

		ByteBuf scratch = SERIALIZE_SCRATCH.get();
		boolean nested = Boolean.TRUE.equals(IN_SERIALIZE.get());
		if(nested) scratch = Unpooled.buffer(128);
		else IN_SERIALIZE.set(Boolean.TRUE);
		try {
			scratch.clear();
			pkt.toBytes(scratch);
			UUID uid = player.getUniqueID();
			ExtPropState st = EXT_PROP_MAP.get(uid);
			if(st == null) {
				st = new ExtPropState(player.getEntityId());
				EXT_PROP_MAP.put(uid, st);
			}
			boolean unchanged = st.lastBytes != null && equalsBuf(scratch, st.lastBytes);
			if(unchanged && (now - st.lastSentTick) < IDLE_HEARTBEAT_TICKS) {
				return;
			}
			if(!unchanged) {
				byte[] fresh = new byte[scratch.readableBytes()];
				scratch.getBytes(scratch.readerIndex(), fresh, 0, fresh.length);
				st.lastSentTick = (st.lastBytes == null) ? (now - st.stagger) : now;
				st.lastBytes = fresh;
			} else {
				st.lastSentTick = now;
			}
			PacketThreading.createSendToThreadedPacket(pkt, player);
		} catch(Throwable t) {
			PacketThreading.createSendToThreadedPacket(pkt, player);
		} finally {
			if(nested) {
				if(scratch.refCnt() > 0) scratch.release();
			} else {
				IN_SERIALIZE.remove();
			}
		}
	}

	// =========================================================================
	// 4. PermaSyncPacket 智能去重与航天版非 Trait 刻跳过（5911 & H261 通用）
	// =========================================================================

	private static final class PermaSyncState {
		byte[] lastBytes;
		int lastTimeOffset = -1;
		long lastSentTick = Long.MIN_VALUE;
		int lastDim = Integer.MIN_VALUE;
		int lastRidingId = Integer.MIN_VALUE;
		long lastWorldTime = Long.MIN_VALUE;
		long lastCheckTick = Long.MIN_VALUE;
		boolean lastHadDeathPotion = false;
		float[] lastPollution = new float[4];
		final int stagger;

		PermaSyncState(int entityId) {
			this.stagger = Math.abs(entityId % 20);
		}
	}

	private static final Map<UUID, PermaSyncState> PERMA_SYNC_MAP = new HashMap<UUID, PermaSyncState>();
	private static final ThreadLocal<byte[]> PREBAKED_PERMA_BYTES = new ThreadLocal<byte[]>();
	private static final ThreadLocal<Integer> RECORDED_WORLD_TIME_OFFSET = new ThreadLocal<Integer>();

	// 航天版快变状态反射缓存（CelestialNukeShockHandler / CBT_War / HbmPotion.death）
	private static boolean spacePermaReflInit = false;
	private static Field fShockServerStatuses = null;
	private static Method mCelestialGetTrait = null;
	private static Class<?> clsCbtWar = null;
	private static Method mWarGetProjectiles = null;
	private static int spaceDeathPotionId = -1;

	private static void ensureSpacePermaReflection() {
		if(spacePermaReflInit) return;
		spacePermaReflInit = true;
		if(!EuropaSpaceCompat.isSpaceModLoaded()) return;
		try {
			Class<?> clsShock = Class.forName("com.hbm.handler.CelestialNukeShockHandler");
			fShockServerStatuses = clsShock.getDeclaredField("serverStatuses");
			fShockServerStatuses.setAccessible(true);
		} catch(Throwable ignored) {}
		try {
			Class<?> clsBody = Class.forName("com.hbm.dim.CelestialBody");
			clsCbtWar = Class.forName("com.hbm.dim.trait.CBT_War");
			mCelestialGetTrait = clsBody.getMethod("getTrait", World.class, Class.class);
			mWarGetProjectiles = clsCbtWar.getMethod("getProjectiles");
		} catch(Throwable ignored) {}
		try {
			// X5911_H261 更名为 astolfization，X5852_H261 为 death，按新旧顺序双兼容探测
			Field fDeath = null;
			try {
				fDeath = HbmPotion.class.getField("astolfization");
			} catch(NoSuchFieldException ignored) {
				fDeath = HbmPotion.class.getField("death");
			}
			Object potion = fDeath.get(null);
			if(potion instanceof net.minecraft.potion.Potion) {
				spaceDeathPotionId = ((net.minecraft.potion.Potion) potion).id;
			}
		} catch(Throwable ignored) {}
	}

	/** 由 ASM 注入至航天版 {@code WorldProviderCelestial.serialize(ByteBuf)} 开头，记录 8 字节 worldTime 偏移量。 */
	public static void recordWorldProviderTimeOffset(Object bufObj) {
		if(bufObj instanceof ByteBuf && RECORDED_WORLD_TIME_OFFSET.get() != null) {
			RECORDED_WORLD_TIME_OFFSET.set(Integer.valueOf(((ByteBuf) bufObj).writerIndex()));
		}
	}

	/** 由 ASM 注入至 {@code PermaSyncPacket.toBytes(ByteBuf)} 开头，复用已预编码字节避免二次序列化。 */
	public static boolean writePrebakedPermaSync(Object bufObj) {
		byte[] prebaked = PREBAKED_PERMA_BYTES.get();
		if(prebaked != null && bufObj instanceof ByteBuf) {
			((ByteBuf) bufObj).writeBytes(prebaked);
			return true;
		}
		return false;
	}

	/** 替换 {@code ModEventHandler.onPlayerTick} 中的每刻无条件 {@code PermaSyncPacket} 发送。 */
	public static void sendPermaSyncSmart(Object wrapperObj, Object packetObj, Object playerObj) {
		if(!(wrapperObj instanceof NetworkHandler) || !(packetObj instanceof IMessage) || !(playerObj instanceof EntityPlayerMP)) {
			return;
		}
		NetworkHandler wrapper = (NetworkHandler) wrapperObj;
		IMessage pkt = (IMessage) packetObj;
		EntityPlayerMP player = (EntityPlayerMP) playerObj;
		if(!GlobalConfig.enablePermaAndExtPropDedup) {
			wrapper.sendTo(pkt, player);
			return;
		}
		World world = player.worldObj;
		if(world == null) return;
		long now = world.getTotalWorldTime();

		UUID uid = player.getUniqueID();
		PermaSyncState st = PERMA_SYNC_MAP.get(uid);
		if(st == null) {
			st = new PermaSyncState(player.getEntityId());
			PERMA_SYNC_MAP.put(uid, st);
		}

		boolean isSpace = EuropaSpaceCompat.isSpaceModLoaded();
		if(isSpace) {
			// 航天版：非 Trait 刻（% 5 != 1）若无快变事件则直接跳过，省掉 80% 的全维度卫星遍历与 HashMap 分配
			boolean isTraitTick = (now % 5L == 1L);
			boolean fastChanged = checkSpaceFastConditions(world, player, st, now);
			if(!isTraitTick && !fastChanged && st.lastSentTick != Long.MIN_VALUE) {
				return;
			}
			// 若是 Trait 刻且非快变，仍执行一次序列化以便对比 Trait/卫星/轨道站是否发生真实变更
			serializeAndSendPerma(wrapper, pkt, player, st, now, fastChanged);
			return;
		}

		// 原版 HBM 5911（无每刻变化的 worldTime）：直接字节级去重 + 1 Hz 错峰心跳
		serializeAndSendPerma(wrapper, pkt, player, st, now, false);
	}

	@SuppressWarnings("rawtypes")
	private static boolean checkSpaceFastConditions(World world, EntityPlayerMP player, PermaSyncState st, long now) {
		ensureSpacePermaReflection();
		boolean changed = false;

		int dim = world.provider != null ? world.provider.dimensionId : player.dimension;
		if(dim != st.lastDim) {
			st.lastDim = dim;
			changed = true;
		}
		int rid = player.ridingEntity != null ? player.ridingEntity.getEntityId() : -1;
		if(rid != st.lastRidingId) {
			st.lastRidingId = rid;
			changed = true;
		}
		long wt = world.getWorldTime();
		if(st.lastCheckTick != Long.MIN_VALUE) {
			long dt = now - st.lastCheckTick;
			long dwt = wt - st.lastWorldTime;
			if(Math.abs(dwt - dt) > 4L) {
				changed = true;
			}
		}
		st.lastWorldTime = wt;
		st.lastCheckTick = now;

		// Tom 撞击活跃期保持 20 Hz
		TomSaveData tom = TomSaveData.forWorld(world);
		if(tom != null && (tom.impact || tom.fire > 0.0F || tom.dust > 0.0F)) {
			changed = true;
		}

		// 核爆冲击波或轨道战争弹道活跃期保持 20 Hz
		if(!changed && fShockServerStatuses != null) {
			try {
				Object mapObj = fShockServerStatuses.get(null);
				if(mapObj instanceof Map && !((Map) mapObj).isEmpty()) {
					changed = true;
				}
			} catch(Throwable ignored) {}
		}
		if(!changed && mCelestialGetTrait != null && clsCbtWar != null && mWarGetProjectiles != null) {
			try {
				Object war = mCelestialGetTrait.invoke(null, world, clsCbtWar);
				if(war != null) {
					Object list = mWarGetProjectiles.invoke(war);
					if(list instanceof List && !((List) list).isEmpty()) {
						changed = true;
					}
				}
			} catch(Throwable ignored) {}
		}

		// 玩家所在区块污染是否变化
		PollutionHandler.PollutionData poll = PollutionHandler.getPollutionData(
				world, (int) Math.floor(player.posX), (int) Math.floor(player.posY), (int) Math.floor(player.posZ));
		float p0 = poll != null ? poll.pollution[0] : 0.0F;
		float p1 = poll != null ? poll.pollution[1] : 0.0F;
		float p2 = poll != null ? poll.pollution[2] : 0.0F;
		float p3 = (poll != null && poll.pollution.length > 3) ? poll.pollution[3] : 0.0F;
		if(p0 != st.lastPollution[0] || p1 != st.lastPollution[1]
				|| p2 != st.lastPollution[2] || p3 != st.lastPollution[3]) {
			st.lastPollution[0] = p0;
			st.lastPollution[1] = p1;
			st.lastPollution[2] = p2;
			st.lastPollution[3] = p3;
			changed = true;
		}

		// 死亡药水（boykissers）状态检查
		boolean hasDeath = false;
		if(spaceDeathPotionId >= 0 && world.playerEntities != null) {
			for(int i = 0; i < world.playerEntities.size(); i++) {
				Object o = world.playerEntities.get(i);
				if(o instanceof EntityPlayer && ((EntityPlayer) o).isPotionActive(spaceDeathPotionId)) {
					hasDeath = true;
					break;
				}
			}
		}
		if(hasDeath || st.lastHadDeathPotion) {
			st.lastHadDeathPotion = hasDeath;
			changed = true;
		}

		return changed;
	}

	private static void serializeAndSendPerma(NetworkHandler wrapper, IMessage pkt, EntityPlayerMP player,
			PermaSyncState st, long now, boolean forceSend) {
		ByteBuf scratch = SERIALIZE_SCRATCH.get();
		boolean nested = Boolean.TRUE.equals(IN_SERIALIZE.get());
		if(nested) scratch = Unpooled.buffer(1024);
		else IN_SERIALIZE.set(Boolean.TRUE);
		RECORDED_WORLD_TIME_OFFSET.set(Integer.valueOf(-1));
		try {
			scratch.clear();
			pkt.toBytes(scratch);
			Integer offBox = RECORDED_WORLD_TIME_OFFSET.get();
			int timeOff = offBox != null ? offBox.intValue() : -1;

			boolean unchanged = !forceSend && st.lastBytes != null
					&& equalsBufIgnoringRange(scratch, st.lastBytes, timeOff, st.lastTimeOffset);
			if(unchanged && (now - st.lastSentTick) < IDLE_HEARTBEAT_TICKS) {
				return;
			}

			int len = scratch.readableBytes();
			byte[] raw = new byte[len];
			scratch.getBytes(scratch.readerIndex(), raw, 0, len);

			if(st.lastBytes == null) {
				st.lastSentTick = now - st.stagger;
			} else {
				st.lastSentTick = now;
			}
			st.lastBytes = raw;
			st.lastTimeOffset = timeOff;

			PREBAKED_PERMA_BYTES.set(raw);
			try {
				wrapper.sendTo(pkt, player);
			} finally {
				PREBAKED_PERMA_BYTES.remove();
			}
		} catch(Throwable t) {
			wrapper.sendTo(pkt, player);
		} finally {
			RECORDED_WORLD_TIME_OFFSET.remove();
			if(nested) {
				if(scratch.refCnt() > 0) scratch.release();
			} else {
				IN_SERIALIZE.remove();
			}
		}
	}

	private static boolean equalsBufIgnoringRange(ByteBuf buf, byte[] arr, int skipOffA, int skipOffB) {
		int len = buf.readableBytes();
		if(arr == null || len != arr.length || skipOffA != skipOffB) return false;
		int rIdx = buf.readerIndex();
		int skipStart = skipOffA;
		int skipEnd = (skipOffA >= 0) ? (skipOffA + 8) : -1;
		for(int i = 0; i < len; i++) {
			if(i >= skipStart && i < skipEnd) continue;
			if(buf.getByte(rIdx + i) != arr[i]) return false;
		}
		return true;
	}

	// =========================================================================
	// 5. 生命周期清理与 Tick 冲刷器
	// =========================================================================

	public static void clearPlayer(EntityPlayer player) {
		if(player == null) return;
		UUID uid = player.getUniqueID();
		EXT_PROP_MAP.remove(uid);
		PERMA_SYNC_MAP.remove(uid);
		if(player instanceof EntityPlayerMP) {
			synchronized(PLAYER_BATCHES) {
				PLAYER_BATCHES.remove(player);
			}
		}
	}

	public static void clearAllServerState() {
		synchronized(TE_SYNC_MAP) {
			TE_SYNC_MAP.clear();
		}
		synchronized(PLAYER_BATCHES) {
			PLAYER_BATCHES.clear();
		}
		EXT_PROP_MAP.clear();
		PERMA_SYNC_MAP.clear();
		RECIPIENT_SCRATCH.clear();
	}

	public static final class TickHandler {

		@SubscribeEvent(priority = EventPriority.LOWEST)
		public void onServerTick(TickEvent.ServerTickEvent event) {
			if(event.phase == TickEvent.Phase.END) {
				flushAllPlayerBatches();
			}
		}

		@SubscribeEvent
		public void onPlayerLogout(PlayerEvent.PlayerLoggedOutEvent event) {
			if(event != null && event.player != null) {
				clearPlayer(event.player);
			}
		}
	}
}
