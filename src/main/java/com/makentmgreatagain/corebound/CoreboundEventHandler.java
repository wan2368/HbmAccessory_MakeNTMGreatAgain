package com.makentmgreatagain.corebound;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import com.hbm.handler.ArmorModHandler;
import com.hbm.items.ModItems;
import com.hbm.items.armor.ArmorFSBPowered;
import com.makentmgreatagain.europa.BlockAirCurtainEmitter;
import com.makentmgreatagain.europa.BlockPositiveAirScrubber;
import com.makentmgreatagain.europa.EuropaCleanRoomManager;
import com.makentmgreatagain.europa.EuropaSpaceCompat;
import com.makentmgreatagain.europa.ItemEuropaPLSS;
import com.makentmgreatagain.init.ModNetwork;
import com.makentmgreatagain.packet.CoreboundStateSyncPacket;

import cpw.mods.fml.common.eventhandler.Event;
import cpw.mods.fml.common.eventhandler.EventPriority;
import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import cpw.mods.fml.common.gameevent.PlayerEvent.PlayerChangedDimensionEvent;
import cpw.mods.fml.common.gameevent.PlayerEvent.PlayerLoggedInEvent;
import cpw.mods.fml.common.gameevent.PlayerEvent.PlayerLoggedOutEvent;
import cpw.mods.fml.common.gameevent.PlayerEvent.PlayerRespawnEvent;
import cpw.mods.fml.common.gameevent.TickEvent;
import cpw.mods.fml.common.network.FMLNetworkEvent.ClientDisconnectionFromServerEvent;
import net.minecraft.block.Block;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.init.Blocks;
import net.minecraft.init.Items;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.server.MinecraftServer;
import net.minecraft.util.ChatComponentTranslation;
import net.minecraft.util.ChunkCoordinates;
import net.minecraft.util.EnumChatFormatting;
import net.minecraft.util.MathHelper;
import net.minecraft.world.World;
import net.minecraftforge.event.entity.living.LivingDeathEvent;
import net.minecraftforge.event.entity.living.LivingSpawnEvent;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.event.terraingen.DecorateBiomeEvent;
import net.minecraftforge.event.terraingen.OreGenEvent;
import net.minecraftforge.event.terraingen.PopulateChunkEvent;
import net.minecraftforge.event.world.BlockEvent;
import net.minecraftforge.event.world.WorldEvent;

/**
 * 「地心失联：落日七号（Corebound）」Phase 1 服务端事件处理器：
 * <ul>
 *   <li>纯无怪硬核工程：拦截维度内全部自然敌对/被动生物刷新；</li>
 *   <li>彻底屏蔽原版与外部模组通过 ORE_GEN_BUS / TERRAIN_GEN_BUS 注入的矿脉与装饰；</li>
 *   <li>出生点保护：阻止原版把玩家误刷在 Y=255 封顶基岩之上，安全校正至 L1 初始停泊室 (0, 202, 0)；</li>
 *   <li>禁用欧罗巴专属黑科技维生设备（正压空气洗涤机 / 正压风幕发生器）；</li>
 *   <li>专用服登录/切维时向客户端发送 5 字节权威同步包，保证多人联机纵深雾效与状态完全一致。</li>
 * </ul>
 */
public class CoreboundEventHandler {

	/** 落日七号跨维强行拉回队列：玩家 UUID -> 剩余延迟 tick（避免在切维/登录事件内部重入传送）。 */
	private static final Map<UUID, Integer> PENDING_DIM_LOCK_RETURN = new HashMap<UUID, Integer>();
	/** 传送门/跨维拦截提示节流，避免连续刷屏。 */
	private static final Map<UUID, Long> PORTAL_HINT_COOLDOWN = new HashMap<UUID, Long>();

	public static void clearAllServerState() {
		CoreboundMode.setServerSaveActive(false);
		CoreboundMode.clearClientSyncedState();
		CoreboundEnvironmentManager.clearAll();
		CoreboundThermalEngine.clearAll();
		CoreboundSaveRecipeController.setActive(false);
		PENDING_DIM_LOCK_RETURN.clear();
		PORTAL_HINT_COOLDOWN.clear();
	}

	private static void sendThrottledBlockMsg(EntityPlayer player, String key) {
		if(player == null || player.worldObj == null || player.worldObj.isRemote) return;
		long now = player.worldObj.getTotalWorldTime();
		UUID uid = player.getUniqueID();
		Long last = PORTAL_HINT_COOLDOWN.get(uid);
		if(last != null && now - last.longValue() < 40L) return;
		PORTAL_HINT_COOLDOWN.put(uid, Long.valueOf(now));
		ChatComponentTranslation msg = new ChatComponentTranslation(key);
		msg.getChatStyle().setColor(EnumChatFormatting.RED);
		player.addChatMessage(msg);
	}

	/** 服务端每 tick 处理非法跨维延迟拉回（非落日七号存档或队列为空时零开销秒退）。 */
	@SubscribeEvent
	public void onServerTick(TickEvent.ServerTickEvent event) {
		if(!CoreboundMode.isServerSaveActive()) return;
		if(event == null || event.phase != TickEvent.Phase.END) return;
		if(PENDING_DIM_LOCK_RETURN.isEmpty()) return;

		MinecraftServer server = MinecraftServer.getServer();
		if(server == null || server.getConfigurationManager() == null) {
			PENDING_DIM_LOCK_RETURN.clear();
			return;
		}

		List<UUID> ready = null;
		Iterator<Map.Entry<UUID, Integer>> it = PENDING_DIM_LOCK_RETURN.entrySet().iterator();
		while(it.hasNext()) {
			Map.Entry<UUID, Integer> e = it.next();
			int left = e.getValue().intValue() - 1;
			if(left <= 0) {
				if(ready == null) ready = new ArrayList<UUID>(2);
				ready.add(e.getKey());
				it.remove();
			} else {
				e.setValue(Integer.valueOf(left));
			}
		}
		if(ready == null) return;

		for(int i = 0; i < ready.size(); i++) {
			EntityPlayerMP mp = findPlayerByUUID(server, ready.get(i));
			if(mp == null || mp.dimension == 0) continue;
			boolean ok = EuropaSpaceCompat.transferPlayerToDimensionCoords(
					mp, 0,
					CoreboundMode.SPAWN_X + 0.5D,
					CoreboundMode.SPAWN_Y + 0.1D,
					CoreboundMode.SPAWN_Z + 0.5D,
					mp.rotationYaw, mp.rotationPitch);
			if(ok) {
				mp.fallDistance = 0.0F;
				syncClientState(mp);
				sendThrottledBlockMsg(mp, "mnga.corebound.dimension_locked");
			}
		}
	}

	@SuppressWarnings("unchecked")
	private static EntityPlayerMP findPlayerByUUID(MinecraftServer server, UUID uid) {
		if(server == null || uid == null || server.getConfigurationManager() == null) return null;
		List<EntityPlayerMP> list = server.getConfigurationManager().playerEntityList;
		for(int i = 0; i < list.size(); i++) {
			EntityPlayerMP p = list.get(i);
			if(p != null && uid.equals(p.getUniqueID())) return p;
		}
		return null;
	}

	/** 服务端每 tick 推进外核地磁暴全局时钟与落日七号密闭室气池/动态温控/顶棚闪燃巡检（非落日七号存档零开销秒退）。 */
	@SubscribeEvent
	public void onWorldTick(TickEvent.WorldTickEvent event) {
		if(!CoreboundMode.isServerSaveActive()) return;
		if(event == null || event.phase != TickEvent.Phase.END || event.world == null || event.world.isRemote) return;
		if(!CoreboundMode.isCoreboundWorld(event.world)) return;
		CoreboundEnvironmentManager.tickWorldStorm(event.world);
		long wt = event.world.getTotalWorldTime();
		if((wt % 4L) == 0L) {
			EuropaCleanRoomManager.tickCo2CropBoost(event.world);
		}
		if((wt % 10L) == 0L) {
			EuropaCleanRoomManager.tickResidualZones(event.world);
			CoreboundThermalEngine.tickWorldMachines(event.world);
		}
		if((wt % 20L) == 0L) {
			EuropaCleanRoomManager.tickIndoorHazardEntitiesAndFlashover(event.world);
		}
	}

	/** 服务端玩家环境物理评估与传送门/跨维兜底（非落日七号存档零开销秒退）。 */
	@SubscribeEvent
	public void onPlayerTick(TickEvent.PlayerTickEvent event) {
		if(!CoreboundMode.isServerSaveActive()) return;
		if(event == null || event.phase != TickEvent.Phase.END) return;
		if(!(event.player instanceof EntityPlayerMP)) return;
		EntityPlayerMP mp = (EntityPlayerMP) event.player;
		// 强制禁止在落日七号内通过任何地狱门/末地门完成倒计时传送
		if(mp.worldObj != null && CoreboundMode.isCoreboundWorld(mp.worldObj)) {
			mp.timeUntilPortal = Math.max(mp.timeUntilPortal, 100);
			int bx = MathHelper.floor_double(mp.posX);
			int by = MathHelper.floor_double(mp.posY);
			int bz = MathHelper.floor_double(mp.posZ);
			Block feet = mp.worldObj.getBlock(bx, by, bz);
			Block head = mp.worldObj.getBlock(bx, by + 1, bz);
			if(feet == Blocks.portal || feet == Blocks.end_portal) {
				mp.worldObj.setBlockToAir(bx, by, bz);
				sendThrottledBlockMsg(mp, "mnga.corebound.portal_blocked");
			}
			if(head == Blocks.portal || head == Blocks.end_portal) {
				mp.worldObj.setBlockToAir(bx, by + 1, bz);
				sendThrottledBlockMsg(mp, "mnga.corebound.portal_blocked");
			}
		}
		CoreboundEnvironmentManager.tickPlayerEnvironment(mp);
	}

	@SubscribeEvent
	public void onPlayerLoggedOut(PlayerLoggedOutEvent event) {
		if(event == null || event.player == null) return;
		UUID uid = event.player.getUniqueID();
		CoreboundEnvironmentManager.onPlayerRemoved(uid);
		PENDING_DIM_LOCK_RETURN.remove(uid);
		PORTAL_HINT_COOLDOWN.remove(uid);
	}

	@SubscribeEvent
	public void onPlayerDeath(LivingDeathEvent event) {
		if(!CoreboundMode.isServerSaveActive()) return;
		if(event == null || !(event.entityLiving instanceof EntityPlayer)) return;
		UUID uid = event.entityLiving.getUniqueID();
		CoreboundEnvironmentManager.onPlayerRemoved(uid);
		PENDING_DIM_LOCK_RETURN.remove(uid);
		PORTAL_HINT_COOLDOWN.remove(uid);
	}

	/** 维度卸载时清理单维状态（服务端清地磁暴与大气缓存；客户端卸载主世界时清理本地状态，杜绝切档残留）。 */
	@SubscribeEvent
	public void onWorldUnload(WorldEvent.Unload event) {
		if(event == null || event.world == null || event.world.provider == null) return;
		int dimId = event.world.provider.dimensionId;
		if(event.world.isRemote) {
			if(dimId == 0) {
				CoreboundMode.clearClientSyncedState();
			}
			return;
		}
		CoreboundEnvironmentManager.clearDimension(dimId);
		CoreboundThermalEngine.clearDimension(dimId);
		EuropaCleanRoomManager.clearDimension(event.world);
		com.makentmgreatagain.europa.PlanetAtmosphereProfile.clearDimension(dimId);
	}

	/** 客户端退出单人档或断开多人服务器时，立即清空客户端状态并投递主线程卸载落日七号配方层，彻底杜绝跨档/跨服污染。 */
	@SubscribeEvent
	public void onClientDisconnect(ClientDisconnectionFromServerEvent event) {
		CoreboundMode.clearClientSyncedState();
		if(com.makentmgreatagain.MakeNTMGreatAgain.proxy != null) {
			com.makentmgreatagain.MakeNTMGreatAgain.proxy.scheduleClientTask(new Runnable() {
				@Override
				public void run() {
					CoreboundMode.clearClientSyncedState();
					CoreboundSaveRecipeController.setActive(false);
				}
			});
		}
	}

	/**
	 * 建图初始化出生点：直接锁定落日七号母舰舰桥出生点并一次性建造母舰，跳过原版寻找地表草地卡顿。
	 */
	@SubscribeEvent(priority = EventPriority.HIGHEST)
	public void onCreateSpawnPosition(WorldEvent.CreateSpawnPosition event) {
		if(event == null || event.world == null || event.world.isRemote) return;
		if(!CoreboundMode.isCoreboundWorld(event.world)) return;
		CoreboundMode.setServerSaveActive(true);
		CoreboundSaveRecipeController.setActive(true);
		CoreboundMode.installWorldGeneratorGuard();
		event.world.setSpawnLocation(CoreboundMode.SPAWN_X, CoreboundMode.SPAWN_Y, CoreboundMode.SPAWN_Z);
		ensureSunset7BaseBuilt(event.world);
		event.setCanceled(true);
	}

	@SubscribeEvent
	public void onWorldLoad(WorldEvent.Load event) {
		if(event == null || event.world == null || event.world.isRemote) return;
		World world = event.world;
		if(world.provider != null && world.provider.dimensionId == 0) {
			boolean isCorebound = CoreboundMode.isCoreboundWorld(world);
			CoreboundMode.setServerSaveActive(isCorebound);
			CoreboundSaveRecipeController.setActive(isCorebound);
		}
		if(!CoreboundMode.isCoreboundWorld(world)) return;

		CoreboundMode.installWorldGeneratorGuard();
		ensureSunset7BaseBuilt(world);
		EuropaCleanRoomManager.loadResidualZones(world);

		// 封顶基岩在 Y=251..255：防止原版将出生点初始化到 Y=256 顶板之外
		ChunkCoordinates sp = world.getSpawnPoint();
		if(sp == null || sp.posY >= CoreboundMode.CEILING_BEDROCK_MIN_Y - 4 || sp.posY < 180) {
			world.setSpawnLocation(CoreboundMode.SPAWN_X, CoreboundMode.SPAWN_Y, CoreboundMode.SPAWN_Z);
		}
		if(world.getWorldInfo() != null) {
			world.getWorldInfo().setRaining(false);
			world.getWorldInfo().setThundering(false);
		}
	}

	private static void ensureSunset7BaseBuilt(World world) {
		CoreboundWorldData data = CoreboundWorldData.get(world);
		if(data != null && !data.sunset7Built) {
			CoreboundBaseBuilder.build(world);
			data.sunset7Built = true;
			data.markDirty();
		}
	}

	/** 纯无怪：拦截所有自然刷新（非落日七号维度指针判等零开销秒退）。 */
	@SubscribeEvent(priority = EventPriority.HIGHEST)
	public void onCheckMobSpawn(LivingSpawnEvent.CheckSpawn event) {
		if(event == null || event.world == null) return;
		if(!CoreboundMode.isCoreboundWorld(event.world)) return;
		event.setResult(Event.Result.DENY);
	}

	/** 纯无怪：拦截特殊刷怪。 */
	@SubscribeEvent(priority = EventPriority.HIGHEST)
	public void onSpecialMobSpawn(LivingSpawnEvent.SpecialSpawn event) {
		if(event == null || event.world == null) return;
		if(!CoreboundMode.isCoreboundWorld(event.world)) return;
		event.setCanceled(true);
	}

	/** 屏蔽外部矿石生成（覆盖建图首区块生成阶段）。 */
	@SubscribeEvent(priority = EventPriority.HIGHEST)
	public void onExternalOreGen(OreGenEvent.GenerateMinable event) {
		if(event == null || event.world == null) return;
		if(!CoreboundMode.isCoreboundWorld(event.world)) return;
		event.setResult(Event.Result.DENY);
	}

	/** 屏蔽外部群系装饰（覆盖建图首区块生成阶段）。 */
	@SubscribeEvent(priority = EventPriority.HIGHEST)
	public void onExternalDecorate(DecorateBiomeEvent.Decorate event) {
		if(event == null || event.world == null) return;
		if(!CoreboundMode.isCoreboundWorld(event.world)) return;
		event.setResult(Event.Result.DENY);
	}

	/** 屏蔽外部区块填充（覆盖建图首区块生成阶段）。 */
	@SubscribeEvent(priority = EventPriority.HIGHEST)
	public void onExternalPopulate(PopulateChunkEvent.Populate event) {
		if(event == null || event.world == null) return;
		if(!CoreboundMode.isCoreboundWorld(event.world)) return;
		event.setResult(Event.Result.DENY);
	}

	/** 落日七号维度禁用欧罗巴专属黑科技维生设备（非落日七号存档零开销秒退）。 */
	@SubscribeEvent(priority = EventPriority.HIGH)
	public void onPlaceBlockedEuropaDevice(BlockEvent.PlaceEvent event) {
		if(!CoreboundMode.isServerSaveActive()) return;
		if(event == null || event.world == null || event.world.isRemote) return;
		if(!CoreboundMode.isCoreboundWorld(event.world)) return;
		Block placed = event.placedBlock;
		if(placed == Blocks.portal || placed == Blocks.end_portal || placed == Blocks.end_portal_frame) {
			event.setCanceled(true);
			sendThrottledBlockMsg(event.player, "mnga.corebound.portal_blocked");
			return;
		}
		if(placed instanceof BlockPositiveAirScrubber || placed instanceof BlockAirCurtainEmitter) {
			event.setCanceled(true);
			if(event.player != null) {
				ChatComponentTranslation msg = new ChatComponentTranslation("mnga.corebound.europa_device_blocked");
				msg.getChatStyle().setColor(EnumChatFormatting.RED);
				event.player.addChatMessage(msg);
			}
			return;
		}
		// 档位 1 必禁：拦截凭空抽取地表空气或地下水的原版/附属机器，杜绝绕过地心无氧与林伍德石脱羟水循环
		if(placed == com.hbm.blocks.ModBlocks.machine_intake
				|| placed == com.hbm.blocks.ModBlocks.pump_steam
				|| placed == com.hbm.blocks.ModBlocks.pump_electric
				|| placed == com.makentmgreatagain.init.ModBlocks.environment_pump) {
			event.setCanceled(true);
			sendThrottledBlockMsg(event.player, "mnga.corebound.loophole_device_blocked");
			return;
		}
		if((placed == Blocks.fire || placed == Blocks.lava || placed == Blocks.flowing_lava)
				&& event.world.provider != null
				&& EuropaCleanRoomManager.hasAnyRoomsInDimension(event.world.provider.dimensionId)) {
			EuropaCleanRoomManager.tryTriggerImmediateIgnitionAt(event.world, event.x, event.y, event.z);
		}
	}

	/** 落日七号室内拦截末地传送门激活、黑曜石地狱门点火，并在室内使用打火石/火焰弹/岩浆桶时检测顶棚闪燃。 */
	@SubscribeEvent
	public void onPlayerIgniteInteract(PlayerInteractEvent event) {
		if(!CoreboundMode.isServerSaveActive()) return;
		if(event == null || event.world == null || event.world.isRemote || event.entityPlayer == null) return;
		if(event.action != PlayerInteractEvent.Action.RIGHT_CLICK_BLOCK) return;
		if(!CoreboundMode.isCoreboundWorld(event.world)) return;
		ItemStack held = event.entityPlayer.getHeldItem();
		if(held == null) return;
		Item item = held.getItem();
		Block target = event.world.getBlock(event.x, event.y, event.z);

		// 禁止用末影之眼激活末地传送门框
		if(item == Items.ender_eye && target == Blocks.end_portal_frame) {
			event.setCanceled(true);
			sendThrottledBlockMsg(event.entityPlayer, "mnga.corebound.portal_blocked");
			return;
		}

		// 禁止在黑曜石表面点火生成地狱传送门
		if((item == Items.flint_and_steel || item == Items.fire_charge) && target == Blocks.obsidian) {
			event.setCanceled(true);
			sendThrottledBlockMsg(event.entityPlayer, "mnga.corebound.portal_blocked");
			return;
		}

		if(event.world.provider == null || !EuropaCleanRoomManager.hasAnyRoomsInDimension(event.world.provider.dimensionId)) return;
		if(item != Items.flint_and_steel && item != Items.fire_charge && item != Items.lava_bucket) return;
		int ix = event.x, iy = event.y, iz = event.z;
		switch(event.face) {
		case 0: iy--; break;
		case 1: iy++; break;
		case 2: iz--; break;
		case 3: iz++; break;
		case 4: ix--; break;
		case 5: ix++; break;
		default: break;
		}
		EuropaCleanRoomManager.tryTriggerImmediateIgnitionAt(event.world, ix, iy, iz);
	}

	private static final String NBT_STARTER_HEV_GIVEN = "mnga_corebound_hev_given";

	@SubscribeEvent
	public void onPlayerLoggedIn(PlayerLoggedInEvent event) {
		if(event == null || !(event.player instanceof EntityPlayerMP)) return;
		EntityPlayerMP player = (EntityPlayerMP) event.player;
		// 落日七号存档中若玩家在外星/地狱/末地重登，延迟 2 tick 强制拉回地心 dim=0
		if(CoreboundMode.isServerSaveActive() && player.dimension != 0) {
			PENDING_DIM_LOCK_RETURN.put(player.getUniqueID(), Integer.valueOf(2));
			return;
		}
		syncClientState(player);
		rescueIfAboveCeiling(player);
		grantStarterHevSuitOnce(player);
	}

	/**
	 * 每位首次进入「落日七号」存档的玩家自动发放一套满电 HEV Mk.IV 套装（胸甲/头盔内置满载 16,000 mB PLSS），
	 * 通过 PERSISTED_NBT_TAG 持久化标记确保每名玩家仅发放一次（兼容多人服，死亡/重登不重复刷）。
	 */
	private static void grantStarterHevSuitOnce(EntityPlayerMP player) {
		if(!CoreboundMode.isServerSaveActive()) return;
		if(player == null || player.worldObj == null || player.worldObj.isRemote) return;
		if(!CoreboundMode.isCoreboundWorld(player.worldObj)) return;

		NBTTagCompound entityData = player.getEntityData();
		NBTTagCompound persisted = entityData.getCompoundTag(EntityPlayer.PERSISTED_NBT_TAG);
		if(persisted.getBoolean(NBT_STARTER_HEV_GIVEN)) return;
		persisted.setBoolean(NBT_STARTER_HEV_GIVEN, true);
		entityData.setTag(EntityPlayer.PERSISTED_NBT_TAG, persisted);

		ItemStack helmet = makeChargedArmor(ModItems.hev_helmet);
		ItemStack plate  = makeChargedArmor(ModItems.hev_plate);
		ItemStack legs   = makeChargedArmor(ModItems.hev_legs);
		ItemStack boots  = makeChargedArmor(ModItems.hev_boots);

		ItemStack fullPlss = ItemEuropaPLSS.createPreferredPlssStack(ItemEuropaPLSS.MAX_OXYGEN);
		if(fullPlss != null) {
			if(plate != null && ArmorModHandler.isApplicable(plate, fullPlss)) {
				ArmorModHandler.applyMod(plate, fullPlss);
			} else if(helmet != null && ArmorModHandler.isApplicable(helmet, fullPlss)) {
				ArmorModHandler.applyMod(helmet, fullPlss);
			}
		}

		// 优先直接穿戴至空护甲槽，若槽位已有装备则收入背包/兜底掉落
		equipOrGiveArmor(player, 3, helmet);
		equipOrGiveArmor(player, 2, plate);
		equipOrGiveArmor(player, 1, legs);
		equipOrGiveArmor(player, 0, boots);
		player.inventoryContainer.detectAndSendChanges();
	}

	private static ItemStack makeChargedArmor(Item item) {
		if(item == null) return null;
		ItemStack stack = new ItemStack(item, 1, 0);
		if(item instanceof ArmorFSBPowered) {
			ArmorFSBPowered powered = (ArmorFSBPowered) item;
			powered.setCharge(stack, powered.getMaxCharge(stack));
		}
		return stack;
	}

	private static void equipOrGiveArmor(EntityPlayerMP player, int armorSlot, ItemStack stack) {
		if(stack == null) return;
		if(player.inventory.armorInventory[armorSlot] == null) {
			player.inventory.armorInventory[armorSlot] = stack;
		} else if(!player.inventory.addItemStackToInventory(stack)) {
			player.entityDropItem(stack, 0.0F);
		}
	}

	@SubscribeEvent
	public void onPlayerRespawn(PlayerRespawnEvent event) {
		if(event == null || !(event.player instanceof EntityPlayerMP)) return;
		EntityPlayerMP player = (EntityPlayerMP) event.player;
		syncClientState(player);
		rescueIfAboveCeiling(player);
	}

	@SubscribeEvent
	public void onPlayerChangedDimension(PlayerChangedDimensionEvent event) {
		if(event == null || !(event.player instanceof EntityPlayerMP)) return;
		EntityPlayerMP player = (EntityPlayerMP) event.player;
		// 落日七号锁死在地心 dim=0：禁止火箭升空飞往外星/轨道站及一切地狱门/末地门跨维，统一延迟 2 tick 拉回
		if(CoreboundMode.isServerSaveActive() && player.dimension != 0 && !EuropaSpaceCompat.isInternalTransferActive()) {
			CoreboundEnvironmentManager.onPlayerRemoved(player.getUniqueID());
			PENDING_DIM_LOCK_RETURN.put(player.getUniqueID(), Integer.valueOf(2));
			return;
		}
		if(player.worldObj == null || !CoreboundMode.isCoreboundWorld(player.worldObj)) {
			CoreboundEnvironmentManager.onPlayerRemoved(player.getUniqueID());
		}
		syncClientState(player);
		rescueIfAboveCeiling(player);
	}

	private static void syncClientState(EntityPlayerMP player) {
		if(player == null || player.worldObj == null || player.worldObj.provider == null) return;
		boolean active = CoreboundMode.isCoreboundWorld(player.worldObj);
		int dimId = player.worldObj.provider.dimensionId;
		if(!active) {
			ModNetwork.NETWORK.sendTo(new CoreboundStateSyncPacket(false, dimId), player);
			return;
		}
		byte stormPhase = CoreboundEnvironmentManager.getStormPhase(player.worldObj);
		short stormSec = (stormPhase == CoreboundEnvironmentManager.STORM_CALM) ? (short) 0
				: (short) Math.min(Short.MAX_VALUE, CoreboundEnvironmentManager.getStormSecondsLeft(player.worldObj));
		float outdoorTemp = CoreboundEnvironmentManager.computeOutdoorTempC(player.posY);
		float effTemp = outdoorTemp;
		float effBar = CoreboundEnvironmentManager.computeOutdoorPressureBar(player.posY);
		byte shelterMode = CoreboundEnvironmentManager.SHELTER_OUTDOOR;
		int alertFlags = CoreboundEnvironmentManager.ALERT_ANOXIC;

		int px = net.minecraft.util.MathHelper.floor_double(player.posX);
		int pyEye = net.minecraft.util.MathHelper.floor_double(player.posY + player.getEyeHeight());
		int pz = net.minecraft.util.MathHelper.floor_double(player.posZ);
		EuropaCleanRoomManager.RoomBoundsView view = EuropaCleanRoomManager.getRoomAndBoundsAt(player.worldObj, px, pyEye, pz);
		if(view != null && view.atmosphere != null) {
			CoreboundRoomPhysics.StratifiedGasSample strat = CoreboundRoomPhysics.sampleAtHeight(view.atmosphere, pyEye, view.minY, view.maxY);
			effTemp = view.atmosphere.getDynamicTempC(outdoorTemp);
			effBar = strat.totalKpa / 100.0F;
			if(view.atmosphere.getStatus() == com.makentmgreatagain.europa.EuropaRoomAtmosphere.STATUS_DEPRESSURIZING) {
				shelterMode = CoreboundEnvironmentManager.SHELTER_DEPRESSURIZING;
			} else if(strat.totalKpa < CoreboundRoomPhysics.ARTIFICIAL_VACUUM_MAX_KPA) {
				shelterMode = CoreboundEnvironmentManager.SHELTER_VACUUM;
			} else {
				shelterMode = CoreboundEnvironmentManager.SHELTER_ROOM;
			}
			alertFlags = 0;
		}
		CoreboundEnvironmentManager.sendTelemetryPacket(player, true, dimId, stormPhase, stormSec,
				(short) Math.round(effTemp), effBar, shelterMode, (byte) alertFlags);
	}

	/**
	 * 兜底安全校准：原版 WorldProviderSurface 在创建 EntityPlayerMP 时可能把玩家顶到 Y=256 封顶基岩之上，
	 * 在专用服上通过 playerNetServerHandler.setPlayerLocation 立即权威拉回 L1 初始停泊室 (0.5, 202.1, 0.5)。
	 */
	private static void rescueIfAboveCeiling(EntityPlayerMP player) {
		if(player == null || player.worldObj == null || player.worldObj.isRemote) return;
		if(!CoreboundMode.isCoreboundWorld(player.worldObj)) return;
		if(player.posY >= CoreboundMode.CEILING_BEDROCK_MIN_Y - 2.0D) {
			player.fallDistance = 0.0F;
			double tx = CoreboundMode.SPAWN_X + 0.5D;
			double ty = CoreboundMode.SPAWN_Y + 0.1D;
			double tz = CoreboundMode.SPAWN_Z + 0.5D;
			if(player.playerNetServerHandler != null) {
				player.playerNetServerHandler.setPlayerLocation(tx, ty, tz, player.rotationYaw, player.rotationPitch);
			} else {
				player.setPositionAndUpdate(tx, ty, tz);
			}
		}
	}
}
