package com.makentmgreatagain.corebound;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import com.hbm.entity.missile.EntityMissileShuttle;
import com.hbm.entity.missile.EntityRocketBase;
import com.hbm.entity.missile.EntitySatellitePod;
import com.hbm.entity.missile.EntitySoyuzCapsule;
import com.hbm.handler.ArmorModHandler;
import com.hbm.items.ModItems;
import com.hbm.items.armor.ArmorFSBPowered;
import com.makentmgreatagain.europa.BlockAirCurtainEmitter;
import com.makentmgreatagain.europa.BlockPositiveAirScrubber;
import com.makentmgreatagain.europa.EuropaCleanRoomManager;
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
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityFlying;
import net.minecraft.entity.item.EntityItem;
import net.minecraft.entity.item.EntityXPOrb;
import net.minecraft.entity.monster.EntityMob;
import net.minecraft.entity.monster.EntitySlime;
import net.minecraft.entity.monster.IMob;
import net.minecraft.entity.passive.EntityAmbientCreature;
import net.minecraft.entity.passive.EntityTameable;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.init.Blocks;
import net.minecraft.init.Items;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.ChatComponentTranslation;
import net.minecraft.util.ChunkCoordinates;
import net.minecraft.util.EnumChatFormatting;
import net.minecraft.util.MathHelper;
import net.minecraft.world.World;
import net.minecraftforge.event.entity.EntityJoinWorldEvent;
import net.minecraftforge.event.entity.living.LivingDeathEvent;
import net.minecraftforge.event.entity.living.LivingSpawnEvent;
import net.minecraftforge.event.entity.player.FillBucketEvent;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.event.terraingen.DecorateBiomeEvent;
import net.minecraftforge.event.terraingen.OreGenEvent;
import net.minecraftforge.event.terraingen.PopulateChunkEvent;
import net.minecraftforge.event.world.BlockEvent;
import net.minecraftforge.event.world.ChunkEvent;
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

	/** 拦截提示节流，避免连续刷屏。 */
	private static final Map<UUID, Long> BLOCK_HINT_COOLDOWN = new HashMap<UUID, Long>();

	public static void clearAllServerState() {
		CoreboundMode.setServerSaveActive(false);
		CoreboundMode.clearClientSyncedState();
		CoreboundEnvironmentManager.clearAll();
		CoreboundThermalEngine.clearAll();
		CoreboundPhenomenaManager.clearAll();
		CoreboundCampfireManager.clearAll();
		CoreboundSaveRecipeController.setActive(false);
		BLOCK_HINT_COOLDOWN.clear();
	}

	private static void sendThrottledBlockMsg(EntityPlayer player, String key) {
		if(player == null || player.worldObj == null || player.worldObj.isRemote) return;
		long now = player.worldObj.getTotalWorldTime();
		UUID uid = player.getUniqueID();
		Long last = BLOCK_HINT_COOLDOWN.get(uid);
		if(last != null && now - last.longValue() < 40L) return;
		BLOCK_HINT_COOLDOWN.put(uid, Long.valueOf(now));
		ChatComponentTranslation msg = new ChatComponentTranslation(key);
		msg.getChatStyle().setColor(EnumChatFormatting.RED);
		player.addChatMessage(msg);
	}

	@SuppressWarnings("unchecked")
	private static void notifyNearbyPlayers(World world, double x, double y, double z, double radius, String key) {
		if(world == null || world.isRemote || world.playerEntities == null) return;
		double rSq = radius * radius;
		for(int i = 0; i < world.playerEntities.size(); i++) {
			Object obj = world.playerEntities.get(i);
			if(obj instanceof EntityPlayer) {
				EntityPlayer p = (EntityPlayer) obj;
				if(p.getDistanceSq(x, y, z) <= rSq) {
					sendThrottledBlockMsg(p, key);
				}
			}
		}
	}

	/** 服务端每 tick 推进外核地磁暴全局时钟与落日七号密闭室气池/动态温控/顶棚闪燃巡检（非落日七号存档零开销秒退）。 */
	@SubscribeEvent
	public void onWorldTick(TickEvent.WorldTickEvent event) {
		if(!CoreboundMode.isServerSaveActive()) return;
		if(event == null || event.phase != TickEvent.Phase.END || event.world == null || event.world.isRemote) return;
		if(!CoreboundMode.isCoreboundWorld(event.world)) return;
		CoreboundEnvironmentManager.tickWorldStorm(event.world);
		CoreboundPhenomenaManager.tickWorldPhenomena(event.world);
		CoreboundCampfireManager.tickWorld(event.world);
		long wt = event.world.getTotalWorldTime();
		// 错峰调度 4 项周期巡检，避免全部堆积在 wt % 20 == 0 造成多人服周期性抖动
		if((wt % 4L) == 0L) {
			EuropaCleanRoomManager.tickCo2CropBoost(event.world);
		}
		if((wt % 10L) == 3L) {
			EuropaCleanRoomManager.tickResidualZones(event.world);
		}
		if((wt % 10L) == 7L) {
			CoreboundThermalEngine.tickWorldMachines(event.world);
		}
		if((wt % 20L) == 13L) {
			EuropaCleanRoomManager.tickIndoorHazardEntitiesAndFlashover(event.world);
		}
	}

	/** 服务端玩家环境物理评估与地狱门/末地门封禁（不拦截其他模组跨维传送；非落日七号存档零开销秒退）。 */
	@SubscribeEvent
	public void onPlayerTick(TickEvent.PlayerTickEvent event) {
		if(!CoreboundMode.isServerSaveActive()) return;
		if(event == null || event.phase != TickEvent.Phase.END) return;
		if(!(event.player instanceof EntityPlayerMP)) return;
		EntityPlayerMP mp = (EntityPlayerMP) event.player;
		// 仅封禁地狱门与末地门传送，不强行设置全局 timeUntilPortal（防止误锁暮色森林等第三方模组传送门）
		if(mp.worldObj != null && CoreboundMode.isCoreboundWorld(mp.worldObj)) {
			int bx = MathHelper.floor_double(mp.posX);
			int by = MathHelper.floor_double(mp.posY);
			int bz = MathHelper.floor_double(mp.posZ);
			Block feet = mp.worldObj.getBlock(bx, by, bz);
			Block head = mp.worldObj.getBlock(bx, by + 1, bz);
			boolean hitVanillaPortal = false;
			if(feet == Blocks.portal || feet == Blocks.end_portal) {
				mp.worldObj.setBlockToAir(bx, by, bz);
				hitVanillaPortal = true;
			}
			if(head == Blocks.portal || head == Blocks.end_portal) {
				mp.worldObj.setBlockToAir(bx, by + 1, bz);
				hitVanillaPortal = true;
			}
			if(hitVanillaPortal) {
				mp.timeUntilPortal = Math.max(mp.timeUntilPortal, 100);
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
		CoreboundPhenomenaManager.onPlayerRemoved(uid);
		CoreboundCampfireManager.onPlayerRemoved(uid);
		BLOCK_HINT_COOLDOWN.remove(uid);
	}

	@SubscribeEvent
	public void onPlayerDeath(LivingDeathEvent event) {
		if(!CoreboundMode.isServerSaveActive()) return;
		if(event == null || !(event.entityLiving instanceof EntityPlayer)) return;
		UUID uid = event.entityLiving.getUniqueID();
		CoreboundEnvironmentManager.onPlayerRemoved(uid);
		CoreboundPhenomenaManager.onPlayerRemoved(uid);
		CoreboundCampfireManager.onPlayerRemoved(uid);
		BLOCK_HINT_COOLDOWN.remove(uid);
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
			com.makentmgreatagain.europa.PlanetAtmosphereProfile.clearDimension(dimId);
			return;
		}
		CoreboundEnvironmentManager.clearDimension(dimId);
		CoreboundThermalEngine.clearDimension(dimId);
		CoreboundPhenomenaManager.clearDimension(dimId);
		CoreboundCampfireManager.clearDimension(dimId);
		EuropaCleanRoomManager.clearDimension(event.world);
		com.makentmgreatagain.europa.PlanetAtmosphereProfile.clearDimension(dimId);
	}

	/** 区块卸载时即时清理该区块的过热机器缓存，防内存泄漏（非落日七号存档秒退）。 */
	@SubscribeEvent
	public void onChunkUnload(ChunkEvent.Unload event) {
		if(!CoreboundMode.isServerSaveActive()) return;
		if(event == null || event.world == null || event.world.isRemote || event.world.provider == null) return;
		if(!CoreboundMode.isCoreboundWorld(event.world) || event.getChunk() == null) return;
		CoreboundThermalEngine.onChunkUnload(
				event.world.provider.dimensionId,
				event.getChunk().xPosition,
				event.getChunk().zPosition);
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

	/** 纯无怪：清空落日七号维度自然刷怪表（任何难度下均不刷怪，且省去原版刷怪循环开销）。 */
	@SubscribeEvent(priority = EventPriority.HIGHEST)
	public void onPotentialSpawns(WorldEvent.PotentialSpawns event) {
		if(event == null || event.world == null) return;
		if(!CoreboundMode.isCoreboundWorld(event.world)) return;
		if(event.list != null) event.list.clear();
		event.setCanceled(true);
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

	/**
	 * 落日七号实体入世拦截（覆盖 Y=0..300+ 全高度，含封顶基岩层之上）：
	 * <ol>
	 *   <li>彻底拦截一切 HBM 本体与航天版火箭/载人火箭/卫星空投舱实体发射或生成；</li>
	 *   <li>彻底拦截绕过 CheckSpawn 直接入世的敌对怪、蝙蝠与 HBM 特殊怪物（任何难度均不刷怪）。</li>
	 * </ol>
	 */
	@SubscribeEvent(priority = EventPriority.HIGHEST)
	public void onEntityJoinWorld(EntityJoinWorldEvent event) {
		if(!CoreboundMode.isServerSaveActive()) return;
		if(event == null || event.world == null || event.world.isRemote || event.entity == null) return;
		if(!CoreboundMode.isCoreboundWorld(event.world)) return;

		Entity e = event.entity;
		// 极速放行占 95%+ 频次的掉落物、经验球与玩家，零反射/零字符串开销
		if(e instanceof EntityItem || e instanceof EntityXPOrb || e instanceof EntityPlayer) return;

		if(isBlockedRocketEntity(e)) {
			if(e.riddenByEntity != null) {
				e.riddenByEntity.mountEntity(null);
			}
			notifyNearbyPlayers(event.world, e.posX, e.posY, e.posZ, 32.0D, "mnga.corebound.rocket_launch_blocked");
			e.setDead();
			event.setCanceled(true);
			return;
		}
		if(isBlockedCoreboundMob(e)) {
			e.setDead();
			event.setCanceled(true);
		}
	}

	private static boolean isBlockedRocketEntity(Entity e) {
		if(e == null) return false;
		if(e instanceof EntityRocketBase || e instanceof EntitySatellitePod
				|| e instanceof EntitySoyuzCapsule || e instanceof EntityMissileShuttle) {
			return true;
		}
		// 反射类名兜底：精准拦截航天版自定义载人火箭/着陆器/轨道舱（排除手持火炮弹头 projectile）
		for(Class<?> cls = e.getClass(); cls != null && cls != Entity.class; cls = cls.getSuperclass()) {
			String name = cls.getName();
			if(name == null || !name.startsWith("com.hbm.")) continue;
			if(name.startsWith("com.hbm.entity.projectile.")) return false;
			String lower = name.toLowerCase(java.util.Locale.ENGLISH);
			if(lower.contains("rocket") || lower.contains("soyuz") || lower.contains("satellite")
					|| lower.contains("lander") || lower.contains("shuttle") || lower.contains("capsule")) {
				return true;
			}
		}
		return false;
	}

	private static boolean isBlockedCoreboundMob(Entity e) {
		if(e == null || e instanceof EntityPlayer) return false;
		if(e instanceof EntityTameable && ((EntityTameable) e).isTamed()) return false;
		if(e instanceof IMob || e instanceof EntityMob || e instanceof EntitySlime
				|| e instanceof EntityFlying || e instanceof EntityAmbientCreature) {
			return true;
		}
		String clsName = e.getClass().getName();
		return clsName != null && clsName.startsWith("com.hbm.entity.mob.");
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

	/** 落日七号掘进事件：触发 L2–L4 深层无支护岩爆与 L1/L3 高压瓦斯气囊突涌（非落日七号存档零开销秒退）。 */
	@SubscribeEvent(priority = EventPriority.LOW)
	public void onCoreboundBlockBreak(BlockEvent.BreakEvent event) {
		if(!CoreboundMode.isServerSaveActive()) return;
		if(event == null || event.isCanceled() || event.world == null || event.world.isRemote) return;
		if(!CoreboundMode.isCoreboundWorld(event.world)) return;
		CoreboundPhenomenaManager.onNaturalBlockBroken(event.world, event.getPlayer(), event.x, event.y, event.z, event.block);
	}

	/** 落日七号维度禁用地狱门/末地门、欧罗巴专属黑科技维生设备、白嫖空气/抽水机以及火箭发射/装配设施。 */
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
		if(CoreboundSaveRecipeController.isBlockedRocketBlock(placed)) {
			event.setCanceled(true);
			sendThrottledBlockMsg(event.player, "mnga.corebound.rocket_launch_blocked");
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
		// 档位 1 必禁：拦截凭空抽取地表空气或地下水的原版/航天版/附属机器（含 air_vent）
		if(CoreboundThermalEngine.isBannedCoreboundLoopholeBlock(placed)) {
			event.setCanceled(true);
			sendThrottledBlockMsg(event.player, "mnga.corebound.loophole_device_blocked");
			return;
		}
		if((placed == Blocks.fire || CoreboundBlocks.isCoreboundMoltenFluid(placed))
				&& event.world.provider != null
				&& EuropaCleanRoomManager.hasAnyRoomsInDimension(event.world.provider.dimensionId)) {
			EuropaCleanRoomManager.tryTriggerImmediateIgnitionAt(event.world, event.x, event.y, event.z);
		}
		// 高温环境世界交互：水/冰/雪相变、≥180°C 易燃建材烤焦、≥220°C 炸药热敏失稳
		CoreboundThermalEngine.onBlockPlacedInHeat(event.world, event.x, event.y, event.z, placed);
	}

	/** 严禁普通铁桶直接舀取 2800°C 熔融铁镍外核流体，必须使用环境地下泵通电并注入冷凝胶开采。 */
	@SubscribeEvent(priority = EventPriority.HIGH)
	public void onFillMoltenBucket(FillBucketEvent event) {
		if(event == null || event.world == null || event.target == null || CoreboundBlocks.iron_nickel_fluid == null) return;
		if(event.target.typeOfHit != net.minecraft.util.MovingObjectPosition.MovingObjectType.BLOCK) return;
		Block hit = event.world.getBlock(event.target.blockX, event.target.blockY, event.target.blockZ);
		if(hit != CoreboundBlocks.iron_nickel_fluid) return;
		event.setCanceled(true);
		if(!event.world.isRemote && event.entityPlayer != null) {
			sendThrottledBlockMsg(event.entityPlayer, "mnga.corebound.iron_nickel_bucket_blocked");
		}
	}

	/** 落日七号交互事件：过热锁定机器提示（不阻拦手拿）、拦截火箭、地狱/末地门、高温倒水汽化及室内顶棚闪燃。 */
	@SubscribeEvent
	public void onPlayerIgniteInteract(PlayerInteractEvent event) {
		if(!CoreboundMode.isServerSaveActive()) return;
		if(event == null || event.world == null || event.world.isRemote || event.entityPlayer == null) return;
		if(!CoreboundMode.isCoreboundWorld(event.world)) return;

		// 玩家右键处于 ≥220°C 过热锁定态的机器或落日七号禁用的辅助/大型冷却塔（含多方块哑元块）时弹出提示，绝不取消交互
		if(event.action == PlayerInteractEvent.Action.RIGHT_CLICK_BLOCK) {
			net.minecraft.tileentity.TileEntity clickedTe = null;
			Block cb = event.world.getBlock(event.x, event.y, event.z);
			boolean needResolve = CoreboundThermalEngine.hasAnyOverheatLocked()
					|| cb == com.hbm.blocks.ModBlocks.machine_tower_small
					|| cb == com.hbm.blocks.ModBlocks.machine_tower_large;
			if(needResolve) {
				clickedTe = event.world.getTileEntity(event.x, event.y, event.z);
				if(clickedTe == null && cb instanceof com.hbm.blocks.BlockDummyable) {
					int[] corePos = ((com.hbm.blocks.BlockDummyable) cb).findCore(event.world, event.x, event.y, event.z);
					if(corePos != null) {
						clickedTe = event.world.getTileEntity(corePos[0], corePos[1], corePos[2]);
					}
				}
			}
			if(clickedTe != null) {
				if((clickedTe instanceof com.hbm.tileentity.machine.TileEntityTowerSmall)
						|| (clickedTe instanceof com.hbm.tileentity.machine.TileEntityTowerLarge)) {
					sendThrottledBlockMsg(event.entityPlayer, "mnga.corebound.machine.cooling_tower_blocked");
				} else if(CoreboundThermalEngine.hasAnyOverheatLocked()
						&& com.makentmgreatagain.hook.CoreboundThermalHook.isTileLocked(clickedTe)) {
					sendThrottledBlockMsg(event.entityPlayer, "mnga.corebound.machine_overheat_locked");
				}
			}
		}

		ItemStack held = event.entityPlayer.getHeldItem();
		if(held == null) return;
		Item item = held.getItem();

		// 拦截对流体表面（如 L4 熔岩海）触发 RIGHT_CLICK_AIR 的水桶倾倒
		if(event.action == PlayerInteractEvent.Action.RIGHT_CLICK_AIR) {
			if(item == Items.water_bucket
					&& CoreboundThermalEngine.tryVaporizeWaterBucketInAir(event.world, event.entityPlayer, held)) {
				event.setCanceled(true);
			}
			return;
		}
		if(event.action != PlayerInteractEvent.Action.RIGHT_CLICK_BLOCK) return;
		Block target = event.world.getBlock(event.x, event.y, event.z);

		// 禁止在落日七号（含基岩层之上）交互航天版火箭装配台/发射台或使用火箭发射类物品
		if(CoreboundSaveRecipeController.isBlockedRocketBlock(target)
				|| CoreboundSaveRecipeController.isBlockedRocketItem(item)) {
			event.setCanceled(true);
			sendThrottledBlockMsg(event.entityPlayer, "mnga.corebound.rocket_launch_blocked");
			return;
		}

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

		// 高温区域（≥100°C）倒水桶瞬间沸腾汽化，气密舱内真实注入水蒸气并提供应急降温
		if(item == Items.water_bucket
				&& CoreboundThermalEngine.tryVaporizeWaterBucket(event.world, event.entityPlayer,
						event.x, event.y, event.z, event.face, held)) {
			event.setCanceled(true);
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

	@SubscribeEvent(priority = EventPriority.HIGH)
	public void onPlayerLoggedIn(PlayerLoggedInEvent event) {
		if(event == null || !(event.player instanceof EntityPlayerMP)) return;
		EntityPlayerMP player = (EntityPlayerMP) event.player;
		// 仅首次入档若被原版出生点逻辑顶到封顶基岩之上时校正至舰桥出生点（不拦截跨维旅行）
		NBTTagCompound persisted = player.getEntityData().getCompoundTag(EntityPlayer.PERSISTED_NBT_TAG);
		if(!persisted.getBoolean(NBT_STARTER_HEV_GIVEN)) {
			rescueIfAboveCeiling(player);
		}
		syncClientState(player);
		grantStarterHevSuitOnce(player);
		com.makentmgreatagain.init.ModAchievements.tryGrantPendingAchievementRewards(player);
	}

	/** 监听原生成就解锁事件（含 /achievement give），在解锁「世界尽头的篝火」或「最后的烟火」时立即发放唱片。 */
	@SubscribeEvent(priority = EventPriority.LOWEST)
	public void onAchievementUnlock(net.minecraftforge.event.entity.player.AchievementEvent event) {
		if(event == null || event.isCanceled()) return;
		if(!(event.entityPlayer instanceof EntityPlayerMP)) return;
		if(event.achievement == com.makentmgreatagain.init.ModAchievements.world_end_campfire
				|| event.achievement == com.makentmgreatagain.init.ModAchievements.last_fireworks) {
			com.makentmgreatagain.init.ModAchievements.grantTravelersEncoreDiscOnce((EntityPlayerMP) event.entityPlayer);
		}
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
		rescueIfAboveCeiling(player);
		syncClientState(player);
	}

	@SubscribeEvent
	public void onPlayerChangedDimension(PlayerChangedDimensionEvent event) {
		if(event == null || !(event.player instanceof EntityPlayerMP)) return;
		EntityPlayerMP player = (EntityPlayerMP) event.player;
		// 不拦截玩家前往地狱/末地/其他模组维度；离开地心 dim=0 时清理地心环境状态并同步关闭客户端 HUD/雾效
		if(player.worldObj == null || !CoreboundMode.isCoreboundWorld(player.worldObj)) {
			CoreboundEnvironmentManager.onPlayerRemoved(player.getUniqueID());
			CoreboundPhenomenaManager.onPlayerRemoved(player.getUniqueID());
			CoreboundCampfireManager.onPlayerRemoved(player.getUniqueID());
		}
		syncClientState(player);
	}

	private static void syncClientState(EntityPlayerMP player) {
		if(player == null || player.worldObj == null || player.worldObj.provider == null) return;
		boolean active = CoreboundMode.isCoreboundWorld(player.worldObj);
		boolean saveActive = CoreboundMode.isServerSaveActive();
		int dimId = player.worldObj.provider.dimensionId;
		if(!active) {
			ModNetwork.NETWORK.sendTo(new CoreboundStateSyncPacket(false, saveActive, dimId), player);
			return;
		}
		byte stormPhase = CoreboundEnvironmentManager.getStormPhase(player.worldObj);
		short stormSec = (stormPhase == CoreboundEnvironmentManager.STORM_CALM) ? (short) 0
				: (short) Math.min(Short.MAX_VALUE, CoreboundEnvironmentManager.getStormSecondsLeft(player.worldObj));
		int px = net.minecraft.util.MathHelper.floor_double(player.posX);
		int pyEye = net.minecraft.util.MathHelper.floor_double(player.posY + player.getEyeHeight());
		int pz = net.minecraft.util.MathHelper.floor_double(player.posZ);
		float outdoorTemp = CoreboundThermalEngine.computeLocalOutdoorTempC(player.worldObj, px, pyEye, pz);
		float effTemp = outdoorTemp;
		float effBar = CoreboundEnvironmentManager.computeOutdoorPressureBar(player.posY);
		byte shelterMode = CoreboundEnvironmentManager.SHELTER_OUTDOOR;
		int alertFlags = CoreboundEnvironmentManager.ALERT_ANOXIC;

		EuropaCleanRoomManager.RoomBoundsView view = EuropaCleanRoomManager.getRoomAndBoundsAt(player.worldObj, px, pyEye, pz);
		if(view != null && view.atmosphere != null) {
			CoreboundRoomPhysics.StratifiedGasSample strat = CoreboundRoomPhysics.sampleAtHeight(view.atmosphere, pyEye, view.minY, view.maxY);
			effTemp = CoreboundThermalEngine.queryRoomTempAt(player.worldObj, px, pyEye, pz, view, outdoorTemp);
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
		byte quakePhase = CoreboundPhenomenaManager.getQuakePhase(player.worldObj);
		short quakeSec = (quakePhase == CoreboundPhenomenaManager.QUAKE_CALM) ? (short) 0
				: (short) Math.min(Short.MAX_VALUE, CoreboundPhenomenaManager.getQuakeSecondsLeft(player.worldObj));
		byte quakeIntByte = CoreboundPhenomenaManager.getQuakeIntensityByte(player.worldObj);
		short fissureSec = (short) Math.min(Short.MAX_VALUE, CoreboundPhenomenaManager.getFissureBonusSecondsLeft(player.worldObj));
		byte upwellPhase = CoreboundPhenomenaManager.getUpwellingPhase(player.worldObj);
		short upwellSec = (upwellPhase == CoreboundPhenomenaManager.UPWELL_CALM) ? (short) 0
				: (short) Math.min(Short.MAX_VALUE, CoreboundPhenomenaManager.getUpwellingSecondsLeft(player.worldObj));
		CoreboundEnvironmentManager.sendTelemetryPacket(player, true, dimId, stormPhase, stormSec,
				(short) Math.round(effTemp), effBar, shelterMode, (byte) alertFlags,
				quakePhase, quakeSec, quakeIntByte, fissureSec, upwellPhase, upwellSec);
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
