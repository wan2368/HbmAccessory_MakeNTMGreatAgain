package com.makentmgreatagain.europa.entity;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.UUID;

import com.makentmgreatagain.europa.EuropaLostMode;
import com.makentmgreatagain.init.ModBlocks;

import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import cpw.mods.fml.common.gameevent.TickEvent;
import net.minecraft.block.Block;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.init.Blocks;
import net.minecraft.util.AxisAlignedBB;
import net.minecraft.util.MathHelper;
import net.minecraft.world.World;

/**
 * 欧罗巴失联原生海洋 & 大气生态生成器（仅在欧罗巴/Eeloo 维度生效）：
 * <ul>
 *   <li>常规每 40 tick 轻量维护：氟膜灯鳉（浅海成群）、硫囊蝠鲼（中深开阔海）、裂渊硝鳗（蓝洞深渊）、
 *       熔壳热液鱼（火山玄武岩周边）、渊底酸蜈（海床中立爬行）、氟羽酸鸥（高空盘旋与降落院子）；</li>
 *   <li>高污染蚀甲酸鸦来袭（每 5 分钟 = 6000 tick 判定一次）：周边高污染时，
 *       <b>33% 概率</b> 在玩家 <b>5 个区块外（80~92 格）</b> 的天空刷新 <b>4~7 只蚀甲酸鸦</b>；</li>
 *   <li>高污染渊底酸蜈暴怒潮（每 5 分钟 = 6000 tick 判定一次）：周边高污染时，
 *       <b>45% 概率</b> 触发一次海底暴怒（最多持续 <b>3 分钟</b>），约 <b>10 只/分钟</b>（每 ~6 秒 1 只）
 *       从玩家四周海底四面八方逐只爬出并攀墙围攻玩家。</li>
 * </ul>
 */
public class EuropaFishSpawner {

	private static final int CHECK_INTERVAL = 40;
	/** 高污染事件判定周期：5 分钟 = 6000 ticks */
	private static final long POLLUTION_RAID_INTERVAL = 6000L;
	/** 酸蜈暴怒潮最长持续时间：3 分钟 = 3600 ticks */
	private static final int CENTIPEDE_FRENZY_MAX_TICKS = 3600;
	/** 酸蜈暴怒潮单只间隔：~10 只/min = 6 秒 (120 ticks) */
	private static final int CENTIPEDE_FRENZY_SPAWN_INTERVAL = 120;
	private static final int MAX_FRENZY_CENTIPEDES_ALIVE = 24;
	private static final double SCAN_RADIUS = 72.0D;

	private static final int MAX_FLUOROFIN = 12;
	private static final int MAX_SULFUR_RAY = 4;
	private static final int MAX_NITROSYL_EEL = 3;
	private static final int MAX_VENT_CHIMERA = 3;
	private static final int MAX_CENTIPEDE = 3;
	private static final int MAX_ACID_PETREL = 3;
	private static final int MAX_POLLUTION_SHRIKES = 14;

	private static final class CentipedeFrenzyState {
		int remainingTicks;
		int nextSpawnCooldown;
		double azimuth;

		CentipedeFrenzyState(int durationTicks, double startAzimuth) {
			this.remainingTicks = durationTicks;
			this.nextSpawnCooldown = 20; // 暴怒开始后约 1~2 秒先涌出第 1 只
			this.azimuth = startAzimuth;
		}
	}

	private static final Map<UUID, CentipedeFrenzyState> CENTIPEDE_FRENZIES = new HashMap<UUID, CentipedeFrenzyState>();

	@SubscribeEvent
	@SuppressWarnings("unchecked")
	public void onWorldTick(TickEvent.WorldTickEvent event) {
		if(event.phase != TickEvent.Phase.END) return;
		World world = event.world;
		if(world == null || world.isRemote) return;
		long worldTick = world.getTotalWorldTime();
		if((worldTick % CHECK_INTERVAL) != 0L) return;
		if(!EuropaLostMode.isEuropaWorld(world)) return;
		if(ModBlocks.acid_nuclear_seawater == null) return;

		List<EntityPlayer> players = world.playerEntities;
		if(players == null || players.isEmpty()) return;

		boolean checkPollutionRaid = (worldTick > 0L) && ((worldTick % POLLUTION_RAID_INTERVAL) == 0L);
		Random rand = world.rand;
		for(int i = 0; i < players.size(); i++) {
			EntityPlayer player = players.get(i);
			if(player == null || !player.isEntityAlive()) {
				if(player != null) CENTIPEDE_FRENZIES.remove(player.getUniqueID());
				continue;
			}
			trySpawnAroundPlayer(world, player, rand);
			trySpawnAerialAroundPlayer(world, player, rand);
			if(checkPollutionRaid) {
				tryPollutionShrikeRaid(world, player, rand);
				tryStartCentipedeFrenzy(world, player, rand);
			}
			tickActiveCentipedeFrenzy(world, player, rand);
		}
	}

	/**
	 * 高污染渊底酸蜈暴怒潮触发判定（每 5 分钟判定一次）：
	 * 当周边污染大于高污染阈值时，45% 概率触发一次持续 2~3 分钟（最多 3 分钟）的海底暴怒。
	 */
	private static void tryStartCentipedeFrenzy(World world, EntityPlayer player, Random rand) {
		if(player.capabilities.isCreativeMode) return;
		UUID uid = player.getUniqueID();
		if(CENTIPEDE_FRENZIES.containsKey(uid)) return;

		int px = MathHelper.floor_double(player.posX);
		int py = MathHelper.floor_double(player.posY);
		int pz = MathHelper.floor_double(player.posZ);
		if(!EuropaPollutionHelper.isHighPollution(world, px, py, pz)) return;

		// 45% 触发概率
		if(rand.nextFloat() >= 0.45F) return;

		// 持续 2 ~ 3 分钟（最多 3 分钟 = 3600 ticks）
		int duration = 2400 + rand.nextInt(CENTIPEDE_FRENZY_MAX_TICKS - 2400 + 1);
		CENTIPEDE_FRENZIES.put(uid, new CentipedeFrenzyState(duration, rand.nextDouble() * Math.PI * 2.0D));
		world.playSoundAtEntity(player, "mob.silverfish.say", 0.9F, 0.45F);
	}

	/**
	 * 驱动进行中的酸蜈海底暴怒潮：
	 * 约 10 只/分钟（每 ~6 秒 1 只），按黄金角四面八方轮转从海底逐只爬出并直扑玩家。
	 */
	@SuppressWarnings("unchecked")
	private static void tickActiveCentipedeFrenzy(World world, EntityPlayer player, Random rand) {
		UUID uid = player.getUniqueID();
		CentipedeFrenzyState st = CENTIPEDE_FRENZIES.get(uid);
		if(st == null) return;

		if(player.capabilities.isCreativeMode) {
			CENTIPEDE_FRENZIES.remove(uid);
			return;
		}

		st.remainingTicks -= CHECK_INTERVAL;
		if(st.remainingTicks <= 0) {
			CENTIPEDE_FRENZIES.remove(uid);
			return;
		}

		st.nextSpawnCooldown -= CHECK_INTERVAL;
		if(st.nextSpawnCooldown > 0) return;

		// 约 10 只/分钟（120 ticks ± 20 ticks 轻微自然抖动，逐只涌出）
		st.nextSpawnCooldown = CENTIPEDE_FRENZY_SPAWN_INTERVAL - 20 + rand.nextInt(41);

		// 保护服务器性能：96 格内同时存活上限
		AxisAlignedBB capBox = AxisAlignedBB.getBoundingBox(
				player.posX - 96.0D, 1.0D, player.posZ - 96.0D,
				player.posX + 96.0D, 160.0D, player.posZ + 96.0D);
		List<EntitySeabedCentipede> existing = world.getEntitiesWithinAABB(EntitySeabedCentipede.class, capBox);
		if(existing != null && existing.size() >= MAX_FRENZY_CENTIPEDES_ALIVE) return;

		// 黄金角 (~137.5°) 推进方位角，确保从玩家四面八方的海底均匀逐只爬上
		st.azimuth = (st.azimuth + 2.399963D + (rand.nextDouble() - 0.5D) * 0.45D) % (Math.PI * 2.0D);

		for(int attempt = 0; attempt < 8; attempt++) {
			double ang = st.azimuth + attempt * 0.55D;
			double dist = 22.0D + rand.nextDouble() * 20.0D;
			int sx = MathHelper.floor_double(player.posX + Math.cos(ang) * dist);
			int sz = MathHelper.floor_double(player.posZ + Math.sin(ang) * dist);
			if(!world.blockExists(sx, 32, sz)) continue;

			int floorY = findSeabedY(world, sx, sz);
			if(floorY > 8 && floorY < EuropaLostMode.SEA_LEVEL - 2) {
				EntitySeabedCentipede cent = new EntitySeabedCentipede(world);
				cent.setLocationAndAngles(sx + 0.5D, floorY + 0.1D, sz + 0.5D, rand.nextFloat() * 360.0F, 0.0F);
				if(world.checkNoEntityCollision(cent.boundingBox)) {
					cent.setPollutionFrenzyTarget(player);
					world.spawnEntityInWorld(cent);
					return;
				}
			}
		}
	}

	/**
	 * 高污染蚀甲酸鸦集群来袭（每 5 分钟判定一次）：
	 * 周边污染较高时，33% 概率在玩家 5 个区块外（80~92 格）刷新 4~7 只蚀甲酸鸦直扑玩家。
	 */
	@SuppressWarnings("unchecked")
	private static void tryPollutionShrikeRaid(World world, EntityPlayer player, Random rand) {
		if(player.capabilities.isCreativeMode) return;
		int px = MathHelper.floor_double(player.posX);
		int py = MathHelper.floor_double(player.posY);
		int pz = MathHelper.floor_double(player.posZ);
		if(!EuropaPollutionHelper.isHighPollution(world, px, py, pz)) return;

		// 33% 触发概率
		if(rand.nextFloat() >= 0.33F) return;

		// 防止极端情况下酸鸦无限叠加卡服
		AxisAlignedBB raidBox = AxisAlignedBB.getBoundingBox(
				player.posX - 128.0D, 1.0D, player.posZ - 128.0D,
				player.posX + 128.0D, 180.0D, player.posZ + 128.0D);
		List<EntityCorroShrike> existing = world.getEntitiesWithinAABB(EntityCorroShrike.class, raidBox);
		if(existing != null && existing.size() >= MAX_POLLUTION_SHRIKES) return;

		// 在玩家 5 个区块外（80 ~ 92 格）寻找已加载的高空刷怪点，刷新 4 ~ 7 只蚀甲酸鸦
		int count = 4 + rand.nextInt(4); // 4..7
		for(int attempt = 0; attempt < 8; attempt++) {
			double angle = rand.nextDouble() * Math.PI * 2.0D;
			double dist = 80.0D + rand.nextDouble() * 12.0D; // 5+ chunks out
			int sx = MathHelper.floor_double(player.posX + Math.cos(angle) * dist);
			int sz = MathHelper.floor_double(player.posZ + Math.sin(angle) * dist);
			int sy = EuropaLostMode.SEA_LEVEL + 16 + rand.nextInt(12);
			if(!world.blockExists(sx, sy, sz)) continue;
			if(!world.isAirBlock(sx, sy, sz) || !world.isAirBlock(sx, sy + 1, sz)) continue;

			for(int k = 0; k < count; k++) {
				EntityCorroShrike shrike = new EntityCorroShrike(world);
				shrike.setLocationAndAngles(
						sx + rand.nextDouble() * 6.0D - 3.0D,
						sy + rand.nextDouble() * 3.0D,
						sz + rand.nextDouble() * 6.0D - 3.0D,
						rand.nextFloat() * 360.0F, 0.0F);
				shrike.setRaidTarget(player);
				world.spawnEntityInWorld(shrike);
			}
			return;
		}
	}

	@SuppressWarnings("unchecked")
	private static void trySpawnAerialAroundPlayer(World world, EntityPlayer player, Random rand) {
		AxisAlignedBB skyBox = AxisAlignedBB.getBoundingBox(
				player.posX - SCAN_RADIUS, EuropaLostMode.SEA_LEVEL - 4.0D, player.posZ - SCAN_RADIUS,
				player.posX + SCAN_RADIUS, 160.0D, player.posZ + SCAN_RADIUS);
		List<EntityAcidPetrel> petrels = world.getEntitiesWithinAABB(EntityAcidPetrel.class, skyBox);
		int cPetrel = petrels != null ? petrels.size() : 0;

		if(cPetrel < MAX_ACID_PETREL && rand.nextInt(10) == 0) {
			double angle = rand.nextDouble() * Math.PI * 2.0D;
			double dist = 24.0D + rand.nextDouble() * 26.0D;
			int sx = MathHelper.floor_double(player.posX + Math.cos(angle) * dist);
			int sz = MathHelper.floor_double(player.posZ + Math.sin(angle) * dist);
			int sy = EuropaLostMode.SEA_LEVEL + 12 + rand.nextInt(14);
			if(world.blockExists(sx, sy, sz) && world.isAirBlock(sx, sy, sz) && world.isAirBlock(sx, sy + 1, sz)) {
				int flock = Math.min(1 + rand.nextInt(2), MAX_ACID_PETREL - cPetrel);
				for(int k = 0; k < flock; k++) {
					EntityAcidPetrel bird = new EntityAcidPetrel(world);
					bird.setLocationAndAngles(
							sx + rand.nextDouble() * 4.0D - 2.0D,
							sy + rand.nextDouble() * 2.0D,
							sz + rand.nextDouble() * 4.0D - 2.0D,
							rand.nextFloat() * 360.0F, 0.0F);
					world.spawnEntityInWorld(bird);
				}
			}
		}
	}

	@SuppressWarnings("unchecked")
	private static void trySpawnAroundPlayer(World world, EntityPlayer player, Random rand) {
		AxisAlignedBB box = AxisAlignedBB.getBoundingBox(
				player.posX - SCAN_RADIUS, 1.0D, player.posZ - SCAN_RADIUS,
				player.posX + SCAN_RADIUS, 128.0D, player.posZ + SCAN_RADIUS);
		List<EntityEuropaFish> existing = world.getEntitiesWithinAABB(EntityEuropaFish.class, box);
		List<EntitySeabedCentipede> centipedes = world.getEntitiesWithinAABB(EntitySeabedCentipede.class, box);

		int cFluorofin = 0, cRay = 0, cEel = 0, cChimera = 0;
		int cCentipede = centipedes != null ? centipedes.size() : 0;
		if(existing != null) {
			for(int i = 0; i < existing.size(); i++) {
				EntityEuropaFish f = existing.get(i);
				if(f instanceof EntityFluorofin) cFluorofin++;
				else if(f instanceof EntitySulfurRay) cRay++;
				else if(f instanceof EntityNitrosylEel) cEel++;
				else if(f instanceof EntityVentChimera) cChimera++;
			}
		}

		for(int attempt = 0; attempt < 3; attempt++) {
			double angle = rand.nextDouble() * Math.PI * 2.0D;
			double dist = 20.0D + rand.nextDouble() * 34.0D;
			int sx = MathHelper.floor_double(player.posX + Math.cos(angle) * dist);
			int sz = MathHelper.floor_double(player.posZ + Math.sin(angle) * dist);
			if(!world.blockExists(sx, 32, sz)) continue;

			int roll = rand.nextInt(100);
			if(roll < 38 && cFluorofin < MAX_FLUOROFIN) {
				int sy = 46 + rand.nextInt(Math.max(1, EuropaLostMode.SEA_LEVEL - 48));
				if(world.getBlock(sx, sy, sz) == ModBlocks.acid_nuclear_seawater) {
					int pack = Math.min(3 + rand.nextInt(3), MAX_FLUOROFIN - cFluorofin);
					for(int k = 0; k < pack; k++) {
						int fx = sx + rand.nextInt(5) - 2;
						int fy = MathHelper.clamp_int(sy + rand.nextInt(3) - 1, 46, EuropaLostMode.SEA_LEVEL - 2);
						int fz = sz + rand.nextInt(5) - 2;
						if(world.getBlock(fx, fy, fz) == ModBlocks.acid_nuclear_seawater) {
							EntityFluorofin fish = new EntityFluorofin(world);
							fish.setLocationAndAngles(fx + 0.5D, fy + 0.25D, fz + 0.5D, rand.nextFloat() * 360.0F, 0.0F);
							if(world.checkNoEntityCollision(fish.boundingBox)) {
								world.spawnEntityInWorld(fish);
								cFluorofin++;
							}
						}
					}
					return;
				}
			} else if(roll < 60 && cRay < MAX_SULFUR_RAY) {
				int sy = 28 + rand.nextInt(Math.max(1, EuropaLostMode.SEA_LEVEL - 33));
				if(hasOpenSeawater(world, sx, sy, sz, 1, 1)) {
					EntitySulfurRay ray = new EntitySulfurRay(world);
					ray.setLocationAndAngles(sx + 0.5D, sy + 0.25D, sz + 0.5D, rand.nextFloat() * 360.0F, 0.0F);
					if(world.checkNoEntityCollision(ray.boundingBox)) {
						world.spawnEntityInWorld(ray);
						cRay++;
						return;
					}
				}
			} else if(roll < 74 && cEel < MAX_NITROSYL_EEL) {
				int sy = 14 + rand.nextInt(22);
				if(world.getBlock(sx, sy, sz) == ModBlocks.acid_nuclear_seawater
						&& world.getBlock(sx, sy + 18, sz) == ModBlocks.acid_nuclear_seawater
						&& world.getBlock(sx, sy + 9, sz) == ModBlocks.acid_nuclear_seawater) {
					EntityNitrosylEel eel = new EntityNitrosylEel(world);
					eel.setLocationAndAngles(sx + 0.5D, sy + 0.25D, sz + 0.5D, rand.nextFloat() * 360.0F, 0.0F);
					if(world.checkNoEntityCollision(eel.boundingBox)) {
						world.spawnEntityInWorld(eel);
						cEel++;
						return;
					}
				}
			} else if(roll < 86 && cChimera < MAX_VENT_CHIMERA) {
				int sy = 20 + rand.nextInt(Math.max(1, EuropaLostMode.SEA_LEVEL - 23));
				if(world.getBlock(sx, sy, sz) == ModBlocks.acid_nuclear_seawater
						&& isNearVolcanicHabitat(world, sx, sy, sz)) {
					EntityVentChimera fish = new EntityVentChimera(world);
					fish.setLocationAndAngles(sx + 0.5D, sy + 0.25D, sz + 0.5D, rand.nextFloat() * 360.0F, 0.0F);
					if(world.checkNoEntityCollision(fish.boundingBox)) {
						world.spawnEntityInWorld(fish);
						cChimera++;
						return;
					}
				}
			} else if(cCentipede < MAX_CENTIPEDE) {
				// 渊底酸蜈：沿海底扫描找到海床实心表面刷新
				int floorY = findSeabedY(world, sx, sz);
				if(floorY > 8 && floorY < EuropaLostMode.SEA_LEVEL - 6) {
					EntitySeabedCentipede cent = new EntitySeabedCentipede(world);
					cent.setLocationAndAngles(sx + 0.5D, floorY + 0.1D, sz + 0.5D, rand.nextFloat() * 360.0F, 0.0F);
					if(world.checkNoEntityCollision(cent.boundingBox)) {
						world.spawnEntityInWorld(cent);
						cCentipede++;
						return;
					}
				}
			}
		}
	}

	/** 向下寻找酸腐核海水正下方的海床实心顶面 Y+1。 */
	private static int findSeabedY(World world, int x, int z) {
		for(int y = EuropaLostMode.SEA_LEVEL - 4; y >= 10; y--) {
			Block b = world.getBlock(x, y, z);
			if(b == ModBlocks.acid_nuclear_seawater) continue;
			if(b != null && b.getMaterial().isSolid()) {
				if(world.getBlock(x, y + 1, z) == ModBlocks.acid_nuclear_seawater) {
					return y + 1;
				}
				return -1;
			}
			return -1;
		}
		return -1;
	}

	private static boolean hasOpenSeawater(World world, int cx, int cy, int cz, int hr, int vr) {
		for(int dx = -hr; dx <= hr; dx++) {
			for(int dy = 0; dy <= vr; dy++) {
				for(int dz = -hr; dz <= hr; dz++) {
					if(world.getBlock(cx + dx, cy + dy, cz + dz) != ModBlocks.acid_nuclear_seawater) {
						return false;
					}
				}
			}
		}
		return true;
	}

	private static boolean isNearVolcanicHabitat(World world, int cx, int cy, int cz) {
		for(int dx = -8; dx <= 8; dx += 4) {
			for(int dy = -6; dy <= 4; dy += 3) {
				int ty = cy + dy;
				if(ty < 4 || ty > 125) continue;
				for(int dz = -8; dz <= 8; dz += 4) {
					Block b = world.getBlock(cx + dx, ty, cz + dz);
					if(b == Blocks.lava || b == Blocks.flowing_lava) return true;
					if(com.hbm.blocks.ModBlocks.basalt != null && b == com.hbm.blocks.ModBlocks.basalt) return true;
					if(ModBlocks.hydrothermal_vent != null && b == ModBlocks.hydrothermal_vent) return true;
					if(ModBlocks.ore_volcanic_sinter != null && b == ModBlocks.ore_volcanic_sinter) return true;
				}
			}
		}
		return false;
	}
}
