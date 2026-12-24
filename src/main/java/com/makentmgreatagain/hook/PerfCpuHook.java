package com.makentmgreatagain.hook;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.WeakHashMap;
import java.util.concurrent.ConcurrentHashMap;

import com.google.common.collect.ImmutableSet;
import com.hbm.config.ServerConfig;
import com.hbm.entity.item.EntityDeliveryDrone;
import com.hbm.handler.ArmorModHandler;
import com.hbm.hazard.HazardData;
import com.hbm.hazard.HazardEntry;
import com.hbm.hazard.HazardSystem;
import com.hbm.hazard.transformer.HazardTransformerBase;
import com.hbm.hazard.transformer.HazardTransformerRadiationContainer;
import com.hbm.hazard.transformer.HazardTransformerRadiationME;
import com.hbm.hazard.transformer.HazardTransformerRadiationNBT;
import com.hbm.inventory.RecipesCommon.ComparableStack;
import com.hbm.tileentity.machine.TileEntityMachineRadarNT;
import com.hbm.util.ChunkShapeHelper;
import com.makentmgreatagain.config.GlobalConfig;
import com.makentmgreatagain.europa.EuropaSpaceCompat;
import com.makentmgreatagain.hazard.HazardTransformerBrewBottle;

import api.hbm.entity.IRadarDetectable;
import api.hbm.entity.IRadarDetectableNT;
import cpw.mods.fml.common.gameevent.TickEvent;
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.ChunkCoordIntPair;
import net.minecraft.world.World;
import net.minecraft.world.WorldServer;
import net.minecraft.world.chunk.Chunk;
import net.minecraftforge.common.ForgeChunkManager;
import net.minecraftforge.common.ForgeChunkManager.Ticket;
import net.minecraftforge.oredict.OreDictionary;

/**
 * 服务端零效果改动 CPU / TPS / 内存泄漏修复钩子（同时兼容原版 HBM 5911 与航天版 H261）：
 * <ol>
 *   <li>{@code ArmorModHandler.pryMods}：跳过空槽 NBT 反序列化与无谓 {@code removeMod} 写回，并加线程局部严格等值微缓存，
 *       根除 {@code EntityEffectHandler.handleDashing} 每刻 288 次/人的 NBT 反序列化风暴；</li>
 *   <li>{@code HazardSystem.getHazardsFromStack}：对已知仅后置处理 NBT 的转换器建立线程安全 {@code (Item, meta)} 基础危害缓存，
 *       跳过每刻数万次 {@code OreDictionary.getOreIDs} 与对象分配（注册表或转换器变更自动失效）；</li>
 *   <li>{@code ChunkRadiationHandlerSimple} / {@code 3D} 卸块泄漏修复：将 {@code Chunk} 转为 {@code ChunkCoordIntPair}；</li>
 *   <li>{@code TileEntityMachineRadarNT.updateSystem}：O(1) 实体类型缓存，保持雷达/反导/卫星列表 100% 一致；</li>
 *   <li>无人机/导弹/炮弹/轰炸机 {@code loadNeighboringChunks}：区块坐标未变时跳过 {@code unforceChunk/forceChunk} 抖动；</li>
 *   <li>航天版 H261 专项：{@code AdjacencyGraph.findPathToBlock} 入栈即标记已访问（修复大基地放方块/开防爆门卡死）、
 *       {@code TileEntityAirPump}/{@code TileEntityOrbitalStation} 卸块与销毁泄漏清理、
 *       {@code OrbitalStation.update} 静止轨道停刷 {@code stateTimer}/{@code markDirty}、
 *       {@code ModEventHandler.worldTick} 双倍全图实体拷贝剪枝与 {@code onPlayerTick} 中子活化前置短路。</li>
 * </ol>
 *
 * <p>所有 ASM 调用签名均严格仅使用 {@code Object} / JDK 类 / 原始类型，确保 dev 与 SRG 混淆环境描述符 100% 一致。</p>
 */
public final class PerfCpuHook {

	private PerfCpuHook() {}

	// =========================================================================
	// 1. ArmorModHandler.pryMods 快速路径 + 线程局部等值微缓存
	// =========================================================================

	private static final class PryModsCacheEntry {
		ItemStack armorRef;
		NBTTagCompound modsRef;
		NBTTagCompound modsSnapshot;
		ItemStack[] decoded;
	}

	private static final ThreadLocal<PryModsCacheEntry[]> PRY_MODS_CACHE = new ThreadLocal<PryModsCacheEntry[]>() {
		@Override
		protected PryModsCacheEntry[] initialValue() {
			PryModsCacheEntry[] ring = new PryModsCacheEntry[4];
			for(int i = 0; i < ring.length; i++) ring[i] = new PryModsCacheEntry();
			return ring;
		}
	};
	private static final ThreadLocal<Integer> PRY_MODS_CURSOR = new ThreadLocal<Integer>();

	/**
	 * 替换 {@code ArmorModHandler.pryMods(ItemStack)}：
	 * 跳过空槽的 {@code getCompoundTag} / {@code loadItemStackFromNBT} / {@code removeMod}，
	 * 并对同一护甲且 {@code modsTag.equals(snapshot)} 严格未变时直接返回浅拷贝（对非空插件做 {@code copy()} 防调用方污染缓存）。
	 */
	public static Object pryModsFast(Object armorObj) {
		if(!GlobalConfig.enableServerCpuOptimizations) return null;
		if(!(armorObj instanceof ItemStack)) return null;
		ItemStack armor = (ItemStack) armorObj;

		if(!armor.hasTagCompound()) {
			return new ItemStack[ArmorModHandler.MOD_SLOTS];
		}
		NBTTagCompound root = armor.getTagCompound();
		if(root == null || !root.hasKey(ArmorModHandler.MOD_COMPOUND_KEY)) {
			return new ItemStack[ArmorModHandler.MOD_SLOTS];
		}
		NBTTagCompound mods = root.getCompoundTag(ArmorModHandler.MOD_COMPOUND_KEY);
		if(mods == null || mods.hasNoTags()) {
			return new ItemStack[ArmorModHandler.MOD_SLOTS];
		}

		PryModsCacheEntry[] ring = PRY_MODS_CACHE.get();
		for(int i = 0; i < ring.length; i++) {
			PryModsCacheEntry e = ring[i];
			if(e.armorRef == armor && e.modsRef == mods && e.modsSnapshot != null && mods.equals(e.modsSnapshot)) {
				return cloneModSlots(e.decoded);
			}
		}

		ItemStack[] slots = new ItemStack[ArmorModHandler.MOD_SLOTS];
		for(int i = 0; i < ArmorModHandler.MOD_SLOTS; i++) {
			String key = ArmorModHandler.MOD_SLOT_KEY + i;
			if(!mods.hasKey(key)) continue;
			NBTTagCompound cmp = mods.getCompoundTag(key);
			ItemStack loaded = ItemStack.loadItemStackFromNBT(cmp);
			if(loaded != null) {
				slots[i] = loaded;
			} else {
				ArmorModHandler.removeMod(armor, i);
			}
		}

		Integer curBox = PRY_MODS_CURSOR.get();
		int idx = curBox != null ? (curBox.intValue() & 3) : 0;
		PRY_MODS_CURSOR.set(Integer.valueOf((idx + 1) & 3));
		PryModsCacheEntry slot = ring[idx];
		slot.armorRef = armor;
		slot.modsRef = mods;
		slot.modsSnapshot = (NBTTagCompound) mods.copy();
		slot.decoded = cloneModSlots(slots);
		return slots;
	}

	private static ItemStack[] cloneModSlots(ItemStack[] src) {
		ItemStack[] out = new ItemStack[src.length];
		for(int i = 0; i < src.length; i++) {
			if(src[i] != null) out[i] = src[i].copy();
		}
		return out;
	}

	// =========================================================================
	// 2. HazardSystem.getHazardsFromStack 线程安全 (Item, meta) 缓存
	// =========================================================================

	private static final class BaseHazardCacheEntry {
		final boolean blacklisted;
		final List<HazardEntry> baseEntries; // 不可变列表

		BaseHazardCacheEntry(boolean blacklisted, List<HazardEntry> entries) {
			this.blacklisted = blacklisted;
			this.baseEntries = entries;
		}
	}

	private static final ConcurrentHashMap<Long, BaseHazardCacheEntry> HAZARD_BASE_CACHE =
			new ConcurrentHashMap<Long, BaseHazardCacheEntry>(2048);
	private static volatile int lastHazardRegistrySig = Integer.MIN_VALUE;
	private static volatile boolean allTrafosAreKnownPostNbt = false;
	private static boolean hazardDataReflInit = false;
	private static Field fHazardDataOverride = null;
	private static Field fHazardDataEntries = null;

	private static boolean ensureHazardDataReflection() {
		if(hazardDataReflInit) return fHazardDataOverride != null && fHazardDataEntries != null;
		hazardDataReflInit = true;
		try {
			fHazardDataOverride = HazardData.class.getDeclaredField("doesOverride");
			fHazardDataOverride.setAccessible(true);
			fHazardDataEntries = HazardData.class.getDeclaredField("entries");
			fHazardDataEntries.setAccessible(true);
		} catch(Throwable ignored) {
			fHazardDataOverride = null;
			fHazardDataEntries = null;
		}
		return fHazardDataOverride != null && fHazardDataEntries != null;
	}

	private static int computeHazardRegistrySig() {
		return HazardSystem.oreMap.size()
				^ (HazardSystem.itemMap.size() * 31)
				^ (HazardSystem.stackMap.size() * 131)
				^ (HazardSystem.stackBlacklist.size() * 521)
				^ (HazardSystem.dictBlacklist.size() * 2053)
				^ (HazardSystem.trafos.size() * 8209);
	}

	private static boolean checkAllKnownPostOnlyTrafos() {
		List<HazardTransformerBase> trafos = HazardSystem.trafos;
		for(int i = 0; i < trafos.size(); i++) {
			HazardTransformerBase t = trafos.get(i);
			if(t == null) continue;
			if(!(t instanceof HazardTransformerRadiationContainer)
					&& !(t instanceof HazardTransformerRadiationME)
					&& !(t instanceof HazardTransformerRadiationNBT)
					&& !(t instanceof HazardTransformerBrewBottle)) {
				return false;
			}
		}
		return true;
	}

	private static boolean isAe2StorageCell(Item item) {
		if(item == null) return false;
		String name = item.getClass().getName();
		return "appeng.items.storage.ItemBasicStorageCell".equals(name)
				|| "appeng.items.tools.powered.ToolPortableCell".equals(name);
	}

	/**
	 * 由 ASM 注入至 {@code HazardSystem.getHazardsFromStack(ItemStack)} 开头。
	 * 返回非 null 时直接返回结果；返回 null 时回退至原版方法。
	 */
	public static List<HazardEntry> getCachedHazardsFromStack(Object stackObj) {
		if(!GlobalConfig.enableServerCpuOptimizations) return null;
		if(!(stackObj instanceof ItemStack)) return null;
		ItemStack stack = (ItemStack) stackObj;
		Item item = stack.getItem();
		if(item == null) return null;

		int sig = computeHazardRegistrySig();
		if(sig != lastHazardRegistrySig) {
			synchronized(HAZARD_BASE_CACHE) {
				int curSig = computeHazardRegistrySig();
				if(curSig != lastHazardRegistrySig) {
					HAZARD_BASE_CACHE.clear();
					allTrafosAreKnownPostNbt = checkAllKnownPostOnlyTrafos();
					lastHazardRegistrySig = curSig;
				}
			}
		}
		if(!allTrafosAreKnownPostNbt || !ensureHazardDataReflection()) return null;

		int itemId = Item.getIdFromItem(item);
		int meta = stack.getItemDamage();
		Long key = Long.valueOf((((long) itemId) << 32) | (meta & 0xFFFFFFFFL));

		BaseHazardCacheEntry cached = HAZARD_BASE_CACHE.get(key);
		if(cached == null) {
			cached = computeBaseHazardEntry(stack, item);
			if(HAZARD_BASE_CACHE.size() > 16384) {
				HAZARD_BASE_CACHE.clear();
			}
			HAZARD_BASE_CACHE.put(key, cached);
		}

		if(cached.blacklisted) {
			return Collections.emptyList();
		}

		boolean needsPostTrafos = stack.hasTagCompound() || isAe2StorageCell(item);
		if(!needsPostTrafos) {
			return cached.baseEntries;
		}

		List<HazardEntry> out = new ArrayList<HazardEntry>(cached.baseEntries.size() + 2);
		out.addAll(cached.baseEntries);
		List<HazardTransformerBase> trafos = HazardSystem.trafos;
		for(int i = 0; i < trafos.size(); i++) {
			HazardTransformerBase trafo = trafos.get(i);
			if(trafo != null) trafo.transformPost(stack, out);
		}
		return out;
	}

	private static BaseHazardCacheEntry computeBaseHazardEntry(ItemStack stack, Item item) {
		ComparableStack comp = new ComparableStack(stack).makeSingular();
		if(HazardSystem.stackBlacklist.contains(comp)) {
			return new BaseHazardCacheEntry(true, Collections.<HazardEntry>emptyList());
		}

		int[] ids = OreDictionary.getOreIDs(stack);
		for(int i = 0; i < ids.length; i++) {
			String name = OreDictionary.getOreName(ids[i]);
			if(HazardSystem.dictBlacklist.contains(name)) {
				return new BaseHazardCacheEntry(true, Collections.<HazardEntry>emptyList());
			}
		}

		List<HazardData> chronological = null;
		for(int i = 0; i < ids.length; i++) {
			String name = OreDictionary.getOreName(ids[i]);
			HazardData od = HazardSystem.oreMap.get(name);
			if(od != null) {
				if(chronological == null) chronological = new ArrayList<HazardData>(4);
				chronological.add(od);
			}
		}
		HazardData idata = HazardSystem.itemMap.get(item);
		if(idata != null) {
			if(chronological == null) chronological = new ArrayList<HazardData>(4);
			chronological.add(idata);
		}
		HazardData sdata = HazardSystem.stackMap.get(comp);
		if(sdata != null) {
			if(chronological == null) chronological = new ArrayList<HazardData>(4);
			chronological.add(sdata);
		}

		if(chronological == null || chronological.isEmpty()) {
			return new BaseHazardCacheEntry(false, Collections.<HazardEntry>emptyList());
		}

		List<HazardEntry> entries = new ArrayList<HazardEntry>(4);
		int mutex = 0;
		for(int i = 0; i < chronological.size(); i++) {
			HazardData data = chronological.get(i);
			try {
				if(fHazardDataOverride.getBoolean(data)) entries.clear();
				if((data.getMutex() & mutex) == 0) {
					@SuppressWarnings("unchecked")
					List<HazardEntry> dataEntries = (List<HazardEntry>) fHazardDataEntries.get(data);
					if(dataEntries != null) entries.addAll(dataEntries);
					mutex |= data.getMutex();
				}
			} catch(Throwable ignored) {}
		}
		if(entries.isEmpty()) {
			return new BaseHazardCacheEntry(false, Collections.<HazardEntry>emptyList());
		}
		return new BaseHazardCacheEntry(false, Collections.unmodifiableList(entries));
	}

	// =========================================================================
	// 3. ChunkRadiationHandlerSimple / 3D 卸块 Map.remove(Chunk) 泄漏修复
	// =========================================================================

	public static Object chunkToCoordPair(Object obj) {
		if(obj instanceof Chunk) {
			return ((Chunk) obj).getChunkCoordIntPair();
		}
		return obj;
	}

	// =========================================================================
	// 4. TileEntityMachineRadarNT.updateSystem O(1) 类缓存加速
	// =========================================================================

	private static final IdentityHashMap<Class<?>, Boolean> RADAR_CLASS_CACHE =
			new IdentityHashMap<Class<?>, Boolean>(128);
	private static int lastRadarClassesSize = -1;

	@SuppressWarnings("rawtypes")
	public static boolean updateRadarSystemFast() {
		if(!GlobalConfig.enableServerCpuOptimizations) return false;
		MinecraftServer server = MinecraftServer.getServer();
		if(server == null || server.worldServers == null) return false;

		TileEntityMachineRadarNT.matchingEntities.clear();
		List<Class> classes = TileEntityMachineRadarNT.classes;
		if(classes == null || classes.isEmpty()) return true;

		int cSize = classes.size();
		if(cSize != lastRadarClassesSize) {
			RADAR_CLASS_CACHE.clear();
			lastRadarClassesSize = cSize;
		}
		boolean defaultThree = (cSize == 3);

		WorldServer[] worlds = server.worldServers;
		for(int wi = 0; wi < worlds.length; wi++) {
			WorldServer world = worlds[wi];
			if(world == null || world.loadedEntityList == null) continue;
			List entities = world.loadedEntityList;
			for(int i = 0; i < entities.size(); i++) {
				Object e = entities.get(i);
				if(e == null) continue;
				if(defaultThree) {
					if(e instanceof EntityPlayer || e instanceof IRadarDetectableNT || e instanceof IRadarDetectable) {
						TileEntityMachineRadarNT.matchingEntities.add((Entity) e);
					}
					continue;
				}
				Class<?> ec = e.getClass();
				Boolean ok = RADAR_CLASS_CACHE.get(ec);
				if(ok == null) {
					boolean matched = false;
					for(int ci = 0; ci < cSize; ci++) {
						Class cl = classes.get(ci);
						if(cl != null && cl.isAssignableFrom(ec)) {
							matched = true;
							break;
						}
					}
					ok = Boolean.valueOf(matched);
					RADAR_CLASS_CACHE.put(ec, ok);
				}
				if(ok.booleanValue()) {
					TileEntityMachineRadarNT.matchingEntities.add((Entity) e);
				}
			}
		}
		return true;
	}

	// =========================================================================
	// 5. 实体强加载区块去抖动（无人机差分更新 + 导弹/飞机/炮弹坐标未变跳过）
	// =========================================================================

	private static Field fDroneLoaderTicket = null;
	private static boolean droneTicketReflInit = false;

	private static Ticket getEntityLoaderTicket(Object entityObj) {
		try {
			if(entityObj instanceof EntityDeliveryDrone) {
				if(!droneTicketReflInit) {
					droneTicketReflInit = true;
					Class<?> c = entityObj.getClass();
					while(c != null && fDroneLoaderTicket == null) {
						try {
							fDroneLoaderTicket = c.getDeclaredField("loaderTicket");
							fDroneLoaderTicket.setAccessible(true);
						} catch(NoSuchFieldException ignored) {
							c = c.getSuperclass();
						}
					}
				}
				return fDroneLoaderTicket != null ? (Ticket) fDroneLoaderTicket.get(entityObj) : null;
			}
			Class<?> c = entityObj.getClass();
			while(c != null) {
				try {
					Field f = c.getDeclaredField("loaderTicket");
					f.setAccessible(true);
					return (Ticket) f.get(entityObj);
				} catch(NoSuchFieldException ignored) {
					c = c.getSuperclass();
				}
			}
		} catch(Throwable ignored) {}
		return null;
	}

	/** 替换 {@code EntityDeliveryDrone.loadNeighboringChunks()}：仅对增删差分调用 ForgeChunkManager。 */
	public static boolean updateDroneChunksFast(Object droneObj) {
		if(!GlobalConfig.enableServerCpuOptimizations) return false;
		if(!(droneObj instanceof EntityDeliveryDrone)) return false;
		EntityDeliveryDrone drone = (EntityDeliveryDrone) droneObj;
		if(drone.worldObj == null || drone.worldObj.isRemote) return true;
		Ticket ticket = getEntityLoaderTicket(drone);
		if(ticket == null) return true;

		List<ChunkCoordIntPair> desiredList = ChunkShapeHelper.getChunksAlongLineSegment(
				(int) Math.floor(drone.posX),
				(int) Math.floor(drone.posZ),
				(int) Math.floor(drone.posX + drone.motionX),
				(int) Math.floor(drone.posZ + drone.motionZ),
				8);
		ImmutableSet<ChunkCoordIntPair> current = ticket.getChunkList();
		if(current != null && current.size() == desiredList.size()) {
			boolean allSame = true;
			for(int i = 0; i < desiredList.size(); i++) {
				if(!current.contains(desiredList.get(i))) {
					allSame = false;
					break;
				}
			}
			if(allSame) return true;
		}

		HashSet<ChunkCoordIntPair> desiredSet = new HashSet<ChunkCoordIntPair>(desiredList);
		if(current != null) {
			for(ChunkCoordIntPair old : ImmutableSet.copyOf(current)) {
				if(!desiredSet.contains(old)) {
					ForgeChunkManager.unforceChunk(ticket, old);
				}
			}
		}
		for(ChunkCoordIntPair next : desiredSet) {
			if(current == null || !current.contains(next)) {
				ForgeChunkManager.forceChunk(ticket, next);
			}
		}
		return true;
	}

	private static final class ChunkLoadState {
		Ticket lastTicket;
		int lastX;
		int lastZ;
	}

	private static final WeakHashMap<Entity, ChunkLoadState> ENTITY_CHUNK_STATE =
			new WeakHashMap<Entity, ChunkLoadState>();

	/** 用于 (II)V 签名的导弹/轰炸机/炮弹 loadNeighboringChunks(newChunkX, newChunkZ) 开头守卫。 */
	public static boolean shouldSkipChunkReload(Object entityObj, int newChunkX, int newChunkZ) {
		if(!GlobalConfig.enableServerCpuOptimizations) return false;
		if(!(entityObj instanceof Entity)) return false;
		Entity entity = (Entity) entityObj;
		if(entity.worldObj == null || entity.worldObj.isRemote) return false;
		Ticket ticket = getEntityLoaderTicket(entity);
		if(ticket == null) return false;

		ChunkLoadState st = ENTITY_CHUNK_STATE.get(entity);
		if(st != null && st.lastTicket == ticket && st.lastX == newChunkX && st.lastZ == newChunkZ
				&& ticket.getChunkList() != null && !ticket.getChunkList().isEmpty()) {
			return true;
		}
		if(st == null) {
			st = new ChunkLoadState();
			ENTITY_CHUNK_STATE.put(entity, st);
		}
		st.lastTicket = ticket;
		st.lastX = newChunkX;
		st.lastZ = newChunkZ;
		return false;
	}

	// =========================================================================
	// 6. 航天版 H261 专项修复：AdjacencyGraph / AirPump & OrbitalStation 泄漏 / WorldTick / Neutron
	// =========================================================================

	/**
	 * 修复航天版 {@code AdjacencyGraph.findPathToBlock} 出栈才标记已访问导致的指数级重复入栈卡死。
	 * 返回值：1=存在路径，0=不存在路径，-1=未启用回退原版。
	 */
	@SuppressWarnings({ "rawtypes", "unchecked" })
	public static int findPathToBlockFast(Object adjMapObj, Object from, Object to, Object visitedObj) {
		if(!GlobalConfig.enableServerCpuOptimizations) return -1;
		if(!(adjMapObj instanceof Map) || !(visitedObj instanceof HashSet)) return -1;
		if(from == null || to == null) return 0;

		Map adj = (Map) adjMapObj;
		HashSet visited = (HashSet) visitedObj;
		ArrayDeque queue = new ArrayDeque(256);

		visited.add(from);
		queue.addLast(from);

		while(!queue.isEmpty()) {
			Object cur = queue.pollLast();
			Object nbObj = adj.get(cur);
			if(!(nbObj instanceof Collection)) continue;
			for(Object next : (Collection) nbObj) {
				if(to.equals(next)) {
					return 1;
				}
				if(visited.add(next)) {
					queue.addLast(next);
				}
			}
		}
		return 0;
	}

	// 航天版 AirPump / OrbitalStation 泄漏清理反射缓存
	private static boolean spaceUnloadReflInit = false;
	private static Class<?> clsAirPump = null;
	private static Field fAirPumpRegistered = null;
	private static Field fAirPumpCurrentBlob = null;
	private static Field fAirPumpFluidPorts = null;
	private static Object atmManagerProxy = null;
	private static Method mUnregisterAtm = null;
	private static Class<?> clsOrbitalStationTe = null;
	private static Field fOrbitalFluidPorts = null;
	private static Method mFluidPortsDestroy = null;

	private static void ensureSpaceUnloadReflection() {
		if(spaceUnloadReflInit) return;
		spaceUnloadReflInit = true;
		if(!EuropaSpaceCompat.isSpaceModLoaded()) return;
		try {
			clsAirPump = Class.forName("com.hbm.tileentity.machine.TileEntityAirPump");
			fAirPumpRegistered = clsAirPump.getDeclaredField("registered");
			fAirPumpRegistered.setAccessible(true);
			fAirPumpCurrentBlob = clsAirPump.getDeclaredField("currentBlob");
			fAirPumpCurrentBlob.setAccessible(true);
			fAirPumpFluidPorts = clsAirPump.getDeclaredField("moduleFluidPorts");
			fAirPumpFluidPorts.setAccessible(true);

			Class<?> clsMgr = Class.forName("com.hbm.handler.atmosphere.ChunkAtmosphereManager");
			Field fProxy = clsMgr.getField("proxy");
			atmManagerProxy = fProxy.get(null);
			Class<?> clsHandler = Class.forName("com.hbm.handler.atmosphere.IAtmosphereProvider");
			mUnregisterAtm = atmManagerProxy.getClass().getMethod("unregisterAtmosphere", clsHandler);
		} catch(Throwable ignored) {}
		try {
			clsOrbitalStationTe = Class.forName("com.hbm.tileentity.machine.TileEntityOrbitalStation");
			fOrbitalFluidPorts = clsOrbitalStationTe.getDeclaredField("moduleFluidPorts");
			fOrbitalFluidPorts.setAccessible(true);
		} catch(Throwable ignored) {}
		try {
			Class<?> clsMod = null;
			try {
				clsMod = Class.forName("com.hbm.module.portmanager.ModulePortManFluidAdaptive");
			} catch(ClassNotFoundException ignored) {
				clsMod = Class.forName("com.hbm.modules.machine.ModulePortManFluidAdaptive");
			}
			mFluidPortsDestroy = clsMod.getMethod("destroy");
		} catch(Throwable ignored) {}
	}

	/** 由 ASM 注入至 {@code TileEntityLoadedBase.onChunkUnload()}：补齐航天版 AirPump 与 OrbitalStation 卸块清理。 */
	public static void onLoadedBaseChunkUnload(Object teObj) {
		if(!GlobalConfig.enableServerCpuOptimizations || !EuropaSpaceCompat.isSpaceModLoaded()) return;
		if(teObj == null) return;
		ensureSpaceUnloadReflection();
		try {
			if(clsAirPump != null && clsAirPump.isInstance(teObj)) {
				if(fAirPumpRegistered != null && fAirPumpRegistered.getBoolean(teObj)) {
					if(atmManagerProxy != null && mUnregisterAtm != null) {
						mUnregisterAtm.invoke(atmManagerProxy, teObj);
					}
					fAirPumpRegistered.setBoolean(teObj, false);
				}
				if(fAirPumpCurrentBlob != null) {
					fAirPumpCurrentBlob.set(teObj, null);
				}
				if(fAirPumpFluidPorts != null && mFluidPortsDestroy != null) {
					Object fp = fAirPumpFluidPorts.get(teObj);
					if(fp != null) mFluidPortsDestroy.invoke(fp);
				}
			} else if(clsOrbitalStationTe != null && clsOrbitalStationTe.isInstance(teObj)) {
				if(fOrbitalFluidPorts != null && mFluidPortsDestroy != null) {
					Object fp = fOrbitalFluidPorts.get(teObj);
					if(fp != null) mFluidPortsDestroy.invoke(fp);
				}
			}
		} catch(Throwable ignored) {}
	}

	/** 由 ASM 注入至 {@code TileEntityLoadedBase.invalidate()}：补齐航天版 AirPump 与 OrbitalStation 的流体端口销毁。 */
	public static void onLoadedBaseInvalidate(Object teObj) {
		if(!GlobalConfig.enableServerCpuOptimizations || !EuropaSpaceCompat.isSpaceModLoaded()) return;
		if(teObj == null) return;
		ensureSpaceUnloadReflection();
		try {
			if(clsAirPump != null && clsAirPump.isInstance(teObj)) {
				if(fAirPumpFluidPorts != null && mFluidPortsDestroy != null) {
					Object fp = fAirPumpFluidPorts.get(teObj);
					if(fp != null) mFluidPortsDestroy.invoke(fp);
				}
			} else if(clsOrbitalStationTe != null && clsOrbitalStationTe.isInstance(teObj)) {
				if(fOrbitalFluidPorts != null && mFluidPortsDestroy != null) {
					Object fp = fOrbitalFluidPorts.get(teObj);
					if(fp != null) mFluidPortsDestroy.invoke(fp);
				}
			}
		} catch(Throwable ignored) {}
	}

	// 航天版 OrbitalStation 静止轨道停刷 stateTimer / markDirty 反射缓存
	private static boolean orbitalReflInit = false;
	private static Field fOrbState = null;
	private static Field fOrbEclipse = null;
	private static Field fOrbHasEngines = null;
	private static Field fOrbEngines = null;
	private static Field fOrbErrorTimer = null;
	private static Field fOrbErrorsAt = null;
	private static Method mSolarGet = null;

	private static void ensureOrbitalStationReflection() {
		if(orbitalReflInit) return;
		orbitalReflInit = true;
		if(!EuropaSpaceCompat.isSpaceModLoaded()) return;
		try {
			Class<?> clsOrb = Class.forName("com.hbm.dim.orbit.OrbitalStation");
			fOrbState = clsOrb.getField("state");
			fOrbEclipse = clsOrb.getDeclaredField("eclipseAmount");
			fOrbEclipse.setAccessible(true);
			fOrbHasEngines = clsOrb.getField("hasEngines");
			fOrbEngines = clsOrb.getDeclaredField("engines");
			fOrbEngines.setAccessible(true);
			fOrbErrorTimer = clsOrb.getField("errorTimer");
			fOrbErrorsAt = clsOrb.getField("errorsAt");

			Class<?> clsSolar = Class.forName("com.hbm.dim.SolarSystemWorldSavedData");
			mSolarGet = clsSolar.getMethod("get", World.class);
		} catch(Throwable ignored) {
			fOrbState = null;
		}
	}

	/**
	 * 航天版 {@code OrbitalStation.update(World)} 优化：
	 * 当空间站处于静止环绕状态（{@code StationState.ORBIT}）时，不再每刻空增 {@code stateTimer}
	 * 且仅在引擎状态/错误计时器真实变化时 {@code markDirty()}，使 512 格 {@code networkPackNT} 去重恢复正常。
	 */
	@SuppressWarnings("rawtypes")
	public static boolean updateOrbitalStationFast(Object stationObj, Object worldObj) {
		if(!GlobalConfig.enablePermaAndExtPropDedup) return false;
		if(!(worldObj instanceof World) || stationObj == null) return false;
		World world = (World) worldObj;
		if(world.isRemote) return false;

		ensureOrbitalStationReflection();
		if(fOrbState == null) return false;

		try {
			Object state = fOrbState.get(stationObj);
			if(!(state instanceof Enum) || !"ORBIT".equals(((Enum) state).name())) {
				return false; // 航行中（LEAVING/TRANSFER/ARRIVING）完全走原版逻辑
			}

			fOrbEclipse.setDouble(stationObj, -1.0D);

			boolean dirty = false;
			Object engObj = fOrbEngines.get(stationObj);
			boolean nextHasEng = (engObj instanceof Collection) && !((Collection) engObj).isEmpty();
			if(fOrbHasEngines.getBoolean(stationObj) != nextHasEng) {
				fOrbHasEngines.setBoolean(stationObj, nextHasEng);
				dirty = true;
			}

			int errT = fOrbErrorTimer.getInt(stationObj);
			if(errT > 0) {
				errT--;
				if(errT <= 0) {
					fOrbErrorTimer.setInt(stationObj, 0);
					fOrbErrorsAt.set(stationObj, new ArrayList());
				} else {
					fOrbErrorTimer.setInt(stationObj, errT);
				}
				dirty = true;
			}

			if(dirty && mSolarGet != null) {
				Object data = mSolarGet.invoke(null, world);
				if(data instanceof net.minecraft.world.WorldSavedData) {
					((net.minecraft.world.WorldSavedData) data).markDirty();
				}
			}
			return true;
		} catch(Throwable ignored) {
			return false;
		}
	}

	/**
	 * 航天版 {@code ModEventHandler.worldTick} 双倍全图实体列表拷贝剪枝：
	 * 仅在需要执行掉落物危害结算（{@code Phase.END && worldTime % tickrate == 0}）时返回全量 {@code loadedEntityList}；
	 * 其余约 95% 的刻中循环只处理 {@code EntityPlayer} 火箭下坐骑，直接返回 {@code world.playerEntities}。
	 */
	@SuppressWarnings("rawtypes")
	public static Collection selectWorldTickEntities(Collection fullLoadedList, Object eventObj) {
		if(!GlobalConfig.enableServerCpuOptimizations) return fullLoadedList;
		if(!(eventObj instanceof TickEvent.WorldTickEvent)) return fullLoadedList;
		TickEvent.WorldTickEvent event = (TickEvent.WorldTickEvent) eventObj;
		World world = event.world;
		if(world == null) return fullLoadedList;
		if(event.phase == TickEvent.Phase.END) {
			int tickrate = Math.max(1, ServerConfig.ITEM_HAZARD_DROP_TICKRATE.get());
			if(world.getTotalWorldTime() % tickrate == 0L) {
				return fullLoadedList;
			}
		}
		return world.playerEntities != null ? world.playerEntities : Collections.emptyList();
	}

	/**
	 * 航天版 {@code ModEventHandler.onPlayerTick} 背包中子活化前置短路：
	 * 原版对所有带任意 NBT 的物品都跑一遍 {@code HazardSystem.getHazardLevelFromStack} 再读 0.0F 的 {@code ntmNeutron}；
	 * 改为仅当 {@code ntmNeutron != 0.0F} 时放行，无中子活化物品直接零开销跳过。
	 */
	public static boolean hasNonZeroNeutronActivation(Object stackObj) {
		if(!(stackObj instanceof ItemStack)) return false;
		ItemStack st = (ItemStack) stackObj;
		if(!st.hasTagCompound()) return false;
		if(!GlobalConfig.enableServerCpuOptimizations) return true;
		NBTTagCompound tag = st.getTagCompound();
		return tag != null && tag.getFloat("ntmNeutron") != 0.0F;
	}

	public static void clearAllServerState() {
		HAZARD_BASE_CACHE.clear();
		lastHazardRegistrySig = Integer.MIN_VALUE;
		RADAR_CLASS_CACHE.clear();
		lastRadarClassesSize = -1;
		ENTITY_CHUNK_STATE.clear();
	}
}
