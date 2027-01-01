package com.makentmgreatagain.corebound;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import com.hbm.items.ModItems;
import com.makentmgreatagain.init.ModAchievements;

import net.minecraft.block.Block;
import net.minecraft.entity.item.EntityItemFrame;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.init.Items;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.util.AxisAlignedBB;
import net.minecraft.util.MathHelper;
import net.minecraft.world.World;
import net.minecraft.world.WorldServer;

/**
 * 「落日七号（Corebound）」L4 液态外核终局彩蛋管理器：
 * <ul>
 *   <li>铁海烤棉花糖：在 L4（Y &le; 47）手持生棉花糖（meta=0）靠近熔融铁镍海（6 格内）持续 3 秒自动烤熟为 meta=1；</li>
 *   <li>7 人限定隐藏成就「世界尽头的篝火」：7 名不同存活玩家彼此在 10 格内、围坐落日七号熔融铁镍海（8 格内）、
 *       各自手持 7 种对应物品并持续 3 秒后，全员解锁并立即流式播放 {@code travelers_encore.ogg}；</li>
 *   <li>单人/独狼隐藏成就「最后的烟火」：存活玩家在 L4 熔融铁镍海 8 格内手持 7 件信物之一，
 *       且周围 10 格内的物品展示框（{@link EntityItemFrame}）补齐其余 6 件信物并持续 3 秒，
 *       解锁「最后的烟火」并立即流式播放 {@code travelers_encore.ogg} 与飘散烟火粒子（纯服务端，零客户端类引用）。</li>
 * </ul>
 */
public final class CoreboundCampfireManager {

	public static final int REQUIRED_PLAYERS = 7;
	public static final int FULL_MASK = 0x7F;
	public static final int REQUIRED_HOLD_SECONDS = 3;
	public static final int ROAST_SECONDS = 3;
	public static final double L4_MAX_Y = 47.0D;
	public static final double CLUSTER_RADIUS = 10.0D;
	public static final int FLUID_CHECK_XZ = 8;
	public static final int FLUID_CHECK_Y = 4;
	public static final int ROAST_FLUID_XZ = 6;
	public static final int ROAST_FLUID_Y = 4;

	private static final int BIT_MARSHMALLOW = 1 << 0; // 烤棉花糖 (meta=1)
	private static final int BIT_CLOCK       = 1 << 1; // 时钟
	private static final int BIT_BOW         = 1 << 2; // 弓
	private static final int BIT_BED         = 1 << 3; // 床
	private static final int BIT_TELEMETRY   = 1 << 4; // 深地环境遥测仪
	private static final int BIT_NEUTRINO    = 1 << 5; // 中微子眼镜
	private static final int BIT_HEADLAMP    = 1 << 6; // 工业矿灯 / 矿工头盔

	private static final String[] ITEM_LABELS = new String[] {
		"烤棉花糖", "时钟", "弓", "床", "深地环境遥测仪", "中微子眼镜", "工业矿灯/矿工头盔"
	};

	private static final class EncoreSequence {
		final int dimId;
		final double cx, cy, cz;
		final boolean solo;
		int tick;

		EncoreSequence(int dimId, double cx, double cy, double cz, boolean solo) {
			this.dimId = dimId;
			this.cx = cx;
			this.cy = cy;
			this.cz = cz;
			this.solo = solo;
			this.tick = 0;
		}
	}

	/** 营火/烟火氛围粒子持续时长（25 秒 = 500 tick；音频统一由客户端完整流式播放 travelers_encore.ogg）。 */
	private static final int PARTICLE_EFFECT_TICKS = 500;
	/** 触发冷却（4 分钟 = 4800 tick），避免站在营火旁听完整首 BGM 时 3 秒后重头打断。 */
	private static final long RETRIGGER_COOLDOWN_TICKS = 4800L;

	/** dimId -> 当前已连续满足 7 人 7 物营火条件的秒数 */
	private static final Map<Integer, Integer> HOLD_SECONDS_BY_DIM = new HashMap<Integer, Integer>();
	/** dimId -> 7 人营火防重播冷却截止 worldTick */
	private static final Map<Integer, Long> GROUP_COOLDOWN_UNTIL_TICK = new HashMap<Integer, Long>();
	/** 玩家 UUID -> 单人 1 手持 + 6 展示框已连续满足的秒数 */
	private static final Map<UUID, Integer> SOLO_HOLD_SECONDS_BY_PLAYER = new HashMap<UUID, Integer>();
	/** 玩家 UUID -> 单人防重播冷却截止 worldTick */
	private static final Map<UUID, Long> SOLO_COOLDOWN_UNTIL_TICK = new HashMap<UUID, Long>();
	/** 玩家 UUID -> 手持生棉花糖靠近熔融铁镍海已持续秒数 */
	private static final Map<UUID, Integer> ROAST_SECONDS_BY_PLAYER = new HashMap<UUID, Integer>();
	/** 正在播放的营火/烟火氛围粒子序列（支持同维度多名独狼玩家并发触发而不互相覆盖，上限 8 条） */
	private static final List<EncoreSequence> ACTIVE_ENCORES = new ArrayList<EncoreSequence>();

	private CoreboundCampfireManager() {}

	public static void clearAll() {
		HOLD_SECONDS_BY_DIM.clear();
		GROUP_COOLDOWN_UNTIL_TICK.clear();
		SOLO_HOLD_SECONDS_BY_PLAYER.clear();
		SOLO_COOLDOWN_UNTIL_TICK.clear();
		ROAST_SECONDS_BY_PLAYER.clear();
		ACTIVE_ENCORES.clear();
	}

	public static void clearDimension(int dimId) {
		Integer key = Integer.valueOf(dimId);
		HOLD_SECONDS_BY_DIM.remove(key);
		GROUP_COOLDOWN_UNTIL_TICK.remove(key);
		for(int i = ACTIVE_ENCORES.size() - 1; i >= 0; i--) {
			if(ACTIVE_ENCORES.get(i).dimId == dimId) {
				ACTIVE_ENCORES.remove(i);
			}
		}
	}

	public static void onPlayerRemoved(UUID uid) {
		if(uid != null) {
			ROAST_SECONDS_BY_PLAYER.remove(uid);
			SOLO_HOLD_SECONDS_BY_PLAYER.remove(uid);
			SOLO_COOLDOWN_UNTIL_TICK.remove(uid);
		}
	}

	/** 供 CoreboundEventHandler.onWorldTick 每 tick 调用（内部按需求节流）。 */
	public static void tickWorld(World world) {
		if(world == null || world.isRemote || world.provider == null) return;
		if(!CoreboundMode.isCoreboundWorld(world)) return;

		int dimId = world.provider.dimensionId;
		// 1) 推进营火/烟火视觉氛围粒子
		for(int i = ACTIVE_ENCORES.size() - 1; i >= 0; i--) {
			EncoreSequence seq = ACTIVE_ENCORES.get(i);
			if(seq.dimId == dimId && stepEncoreParticles(world, seq)) {
				ACTIVE_ENCORES.remove(i);
			}
		}

		// 2) 1 Hz（每 20 tick，错峰在 mod 20 == 17）执行烤棉花糖、7 人合奏与单人展示框彩蛋检测
		if((world.getTotalWorldTime() % 20L) != 17L) return;

		tickMarshmallows(world);

		long now = world.getTotalWorldTime();
		Long groupCd = GROUP_COOLDOWN_UNTIL_TICK.get(Integer.valueOf(dimId));
		boolean groupOnCooldown = (groupCd != null && now < groupCd.longValue());

		boolean groupActive = false;
		if(!groupOnCooldown && world.playerEntities != null && world.playerEntities.size() >= REQUIRED_PLAYERS) {
			List<EntityPlayer> participants = findValidCampfireCluster(world);
			if(participants != null) {
				groupActive = true;
				int hold = HOLD_SECONDS_BY_DIM.containsKey(Integer.valueOf(dimId))
						? HOLD_SECONDS_BY_DIM.get(Integer.valueOf(dimId)).intValue() : 0;
				hold++;
				if(hold < REQUIRED_HOLD_SECONDS) {
					HOLD_SECONDS_BY_DIM.put(Integer.valueOf(dimId), Integer.valueOf(hold));
					double[] c = computeCenter(participants);
					spawnParticles(world, "flame", c[0], c[1] + 0.5D, c[2], 3, 0.35D, 0.25D, 0.35D, 0.01D);
				} else {
					HOLD_SECONDS_BY_DIM.remove(Integer.valueOf(dimId));
					triggerCampfireUnlock(world, participants);
				}
			} else {
				HOLD_SECONDS_BY_DIM.remove(Integer.valueOf(dimId));
			}
		} else {
			HOLD_SECONDS_BY_DIM.remove(Integer.valueOf(dimId));
		}

		// 未处于 7 人团聚态时，检测单人「1 手持 + 周围 10 格展示框补齐其余 6 件」触发「最后的烟火」
		if(!groupActive) {
			tickSoloFireworks(world);
		} else {
			SOLO_HOLD_SECONDS_BY_PLAYER.clear();
		}
	}

	/** 供管理员调试指令 /corebound campfire solo 直接触发「最后的烟火」。 */
	public static void debugTriggerSolo(World world, EntityPlayer player) {
		if(world == null || world.isRemote || player == null) return;
		triggerSoloFireworksUnlock(world, player);
	}

	/** 供管理员调试指令 /corebound campfire trigger 直接触发。 */
	public static int debugTrigger(World world, EntityPlayer centerPlayer) {
		if(world == null || world.isRemote || centerPlayer == null) return 0;
		List<EntityPlayer> targets = new ArrayList<EntityPlayer>();
		double rSq = CLUSTER_RADIUS * CLUSTER_RADIUS;
		if(world.playerEntities != null) {
			for(int i = 0; i < world.playerEntities.size(); i++) {
				Object obj = world.playerEntities.get(i);
				if(!(obj instanceof EntityPlayer)) continue;
				EntityPlayer p = (EntityPlayer) obj;
				if(p.isEntityAlive() && p.getDistanceSqToEntity(centerPlayer) <= rSq) {
					targets.add(p);
				}
			}
		}
		if(targets.isEmpty()) targets.add(centerPlayer);
		triggerCampfireUnlock(world, targets);
		return targets.size();
	}

	/** 供管理员调试指令 /corebound campfire reset 重置状态。 */
	public static void debugReset(World world) {
		if(world == null || world.provider == null) return;
		clearDimension(world.provider.dimensionId);
		SOLO_HOLD_SECONDS_BY_PLAYER.clear();
		SOLO_COOLDOWN_UNTIL_TICK.clear();
		ROAST_SECONDS_BY_PLAYER.clear();
	}

	/** 供管理员调试指令 /corebound campfire status 返回诊断摘要（含单人展示框席位）。 */
	public static String debugStatus(World world) {
		if(world == null || world.provider == null) return "无效世界";
		int dimId = world.provider.dimensionId;
		int l4Count = 0;
		int mask = 0;
		int bestSoloMask = 0;
		if(world.playerEntities != null) {
			for(int i = 0; i < world.playerEntities.size(); i++) {
				Object obj = world.playerEntities.get(i);
				if(!(obj instanceof EntityPlayer)) continue;
				EntityPlayer p = (EntityPlayer) obj;
				if(!p.isEntityAlive() || p.posY > L4_MAX_Y) continue;
				l4Count++;
				int bit = getHeldRoleBit(p.getHeldItem());
				mask |= bit;
				int combined = bit | scanNearbyFrameMask(world, p);
				if(Integer.bitCount(combined) > Integer.bitCount(bestSoloMask)) {
					bestSoloMask = combined;
				}
			}
		}
		int have = Integer.bitCount(mask);
		StringBuilder missing = new StringBuilder();
		for(int i = 0; i < REQUIRED_PLAYERS; i++) {
			if((mask & (1 << i)) == 0) {
				if(missing.length() > 0) missing.append("、");
				missing.append(ITEM_LABELS[i]);
			}
		}
		int hold = HOLD_SECONDS_BY_DIM.containsKey(Integer.valueOf(dimId))
				? HOLD_SECONDS_BY_DIM.get(Integer.valueOf(dimId)).intValue() : 0;
		boolean playing = false;
		for(int i = 0; i < ACTIVE_ENCORES.size(); i++) {
			if(ACTIVE_ENCORES.get(i).dimId == dimId) {
				playing = true;
				break;
			}
		}
		return "L4存活玩家=" + l4Count + "/" + REQUIRED_PLAYERS
				+ " | 手持席位=" + have + "/7"
				+ " | 单人+展示框=" + Integer.bitCount(bestSoloMask) + "/7"
				+ (missing.length() > 0 ? " | 缺: " + missing.toString() : " | 已凑齐")
				+ " | 持续=" + hold + "/" + REQUIRED_HOLD_SECONDS + "s"
				+ " | 演出=" + (playing ? "播放中" : "待机");
	}

	private static void triggerCampfireUnlock(World world, List<EntityPlayer> participants) {
		for(int i = 0; i < participants.size(); i++) {
			ModAchievements.unlock(participants.get(i), ModAchievements.world_end_campfire);
		}
		GROUP_COOLDOWN_UNTIL_TICK.put(Integer.valueOf(world.provider.dimensionId),
				Long.valueOf(world.getTotalWorldTime() + RETRIGGER_COOLDOWN_TICKS));
		double[] c = computeCenter(participants);
		enqueueEncoreSequence(world.provider.dimensionId, c[0], c[1], c[2], false);
		dispatchEncoreBgmNow(participants);
		spawnParticles(world, "flame", c[0], c[1] + 0.6D, c[2], 14, 0.8D, 0.5D, 0.8D, 0.02D);
		spawnParticles(world, "note",  c[0], c[1] + 1.2D, c[2],  7, 1.0D, 0.5D, 1.0D, 0.05D);
	}

	private static void triggerSoloFireworksUnlock(World world, EntityPlayer player) {
		ModAchievements.unlock(player, ModAchievements.last_fireworks);
		SOLO_COOLDOWN_UNTIL_TICK.put(player.getUniqueID(), Long.valueOf(world.getTotalWorldTime() + RETRIGGER_COOLDOWN_TICKS));
		double cx = player.posX;
		double cy = player.posY;
		double cz = player.posZ;
		enqueueEncoreSequence(world.provider.dimensionId, cx, cy, cz, true);
		List<EntityPlayer> single = new ArrayList<EntityPlayer>(1);
		single.add(player);
		dispatchEncoreBgmNow(single);
		world.playSoundEffect(cx, cy + 1.5D, cz, "fireworks.twinkle", 0.55F, 1.05F);
		spawnParticles(world, "fireworksSpark", cx, cy + 1.6D, cz, 24, 1.1D, 0.8D, 1.1D, 0.06D);
		spawnParticles(world, "flame",          cx, cy + 0.8D, cz, 10, 0.6D, 0.4D, 0.6D, 0.02D);
	}

	/** 立刻向参与玩家发送 travelers_encore.ogg 流式播放包（无延迟、不混音符盒）。 */
	private static void dispatchEncoreBgmNow(List<EntityPlayer> players) {
		if(players == null || players.isEmpty() || com.makentmgreatagain.init.ModNetwork.NETWORK == null) return;
		for(int i = 0; i < players.size(); i++) {
			EntityPlayer p = players.get(i);
			if(p instanceof net.minecraft.entity.player.EntityPlayerMP) {
				com.makentmgreatagain.init.ModNetwork.NETWORK.sendTo(
						new com.makentmgreatagain.packet.CoreboundEncoreBgmPacket(),
						(net.minecraft.entity.player.EntityPlayerMP) p);
			}
		}
	}

	/** 1 Hz 检测单人/独狼在 L4 铁海边「1 件手持 + 周围 10 格展示框补齐其余 6 件」持续 3 秒解锁「最后的烟火」。 */
	private static void tickSoloFireworks(World world) {
		if(world.playerEntities == null || world.playerEntities.isEmpty()) return;
		long now = world.getTotalWorldTime();

		for(int i = 0; i < world.playerEntities.size(); i++) {
			Object obj = world.playerEntities.get(i);
			if(!(obj instanceof EntityPlayer)) continue;
			EntityPlayer p = (EntityPlayer) obj;
			UUID uid = p.getUniqueID();

			// O(1) 零开销短路：不在 L4 或手上未持 7 件信物之一时直接跳过，绝不查实体列表
			if(!p.isEntityAlive() || p.posY > L4_MAX_Y) {
				SOLO_HOLD_SECONDS_BY_PLAYER.remove(uid);
				continue;
			}
			int heldBit = getHeldRoleBit(p.getHeldItem());
			if(heldBit == 0) {
				SOLO_HOLD_SECONDS_BY_PLAYER.remove(uid);
				continue;
			}
			Long cdUntil = SOLO_COOLDOWN_UNTIL_TICK.get(uid);
			if(cdUntil != null && now < cdUntil.longValue()) {
				SOLO_HOLD_SECONDS_BY_PLAYER.remove(uid);
				continue;
			}

			int frameMask = scanNearbyFrameMask(world, p);
			if((heldBit | frameMask) != FULL_MASK) {
				SOLO_HOLD_SECONDS_BY_PLAYER.remove(uid);
				continue;
			}

			int px = MathHelper.floor_double(p.posX);
			int py = MathHelper.floor_double(p.posY);
			int pz = MathHelper.floor_double(p.posZ);
			if(!hasIronNickelNearby(world, px, py, pz, FLUID_CHECK_XZ, FLUID_CHECK_Y)) {
				SOLO_HOLD_SECONDS_BY_PLAYER.remove(uid);
				continue;
			}

			int hold = SOLO_HOLD_SECONDS_BY_PLAYER.containsKey(uid)
					? SOLO_HOLD_SECONDS_BY_PLAYER.get(uid).intValue() : 0;
			hold++;
			if(hold < REQUIRED_HOLD_SECONDS) {
				SOLO_HOLD_SECONDS_BY_PLAYER.put(uid, Integer.valueOf(hold));
				spawnParticles(world, "fireworksSpark", p.posX, p.posY + 1.2D, p.posZ, 4, 0.45D, 0.30D, 0.45D, 0.03D);
				spawnParticles(world, "flame",          p.posX, p.posY + 0.6D, p.posZ, 2, 0.30D, 0.20D, 0.30D, 0.01D);
			} else {
				SOLO_HOLD_SECONDS_BY_PLAYER.remove(uid);
				triggerSoloFireworksUnlock(world, p);
			}
		}
	}

	/** 扫描玩家周围 10 格（垂直 ±6 格）物品展示框所陈列的 7 种信物掩码（零分配快速过滤）。 */
	@SuppressWarnings("unchecked")
	private static int scanNearbyFrameMask(World world, EntityPlayer player) {
		double r = CLUSTER_RADIUS;
		double rSq = r * r;
		AxisAlignedBB box = AxisAlignedBB.getBoundingBox(
				player.posX - r, player.posY - 6.0D, player.posZ - r,
				player.posX + r, player.posY + 6.0D, player.posZ + r);
		List<EntityItemFrame> frames = world.getEntitiesWithinAABB(EntityItemFrame.class, box);
		if(frames == null || frames.isEmpty()) return 0;

		int mask = 0;
		for(int i = 0; i < frames.size(); i++) {
			EntityItemFrame frame = frames.get(i);
			if(frame == null || frame.isDead) continue;
			if(player.getDistanceSqToEntity(frame) > rSq) continue;
			int bit = getHeldRoleBit(frame.getDisplayedItem());
			if(bit != 0) {
				mask |= bit;
				if(mask == FULL_MASK) return FULL_MASK;
			}
		}
		return mask;
	}

	private static void enqueueEncoreSequence(int dimId, double cx, double cy, double cz, boolean solo) {
		if(ACTIVE_ENCORES.size() >= 8) {
			ACTIVE_ENCORES.remove(0);
		}
		ACTIVE_ENCORES.add(new EncoreSequence(dimId, cx, cy, cz, solo));
	}

	/** 仅播放营火/烟火视觉氛围粒子（纯视觉，音频全程由 travelers_encore.ogg 独占播放）；返回 true 表示已结束。 */
	private static boolean stepEncoreParticles(World world, EncoreSequence seq) {
		int t = seq.tick;
		if(seq.solo) {
			if((t % 18) == 0) {
				spawnParticles(world, "fireworksSpark", seq.cx, seq.cy + 1.5D, seq.cz, 4, 0.95D, 0.65D, 0.95D, 0.04D);
				spawnParticles(world, "flame",          seq.cx, seq.cy + 0.6D, seq.cz, 2, 0.45D, 0.25D, 0.45D, 0.01D);
			}
		} else {
			if((t % 14) == 0) {
				spawnParticles(world, "flame", seq.cx, seq.cy + 0.5D, seq.cz, 2, 0.45D, 0.25D, 0.45D, 0.01D);
				spawnParticles(world, "smoke", seq.cx, seq.cy + 0.8D, seq.cz, 1, 0.35D, 0.30D, 0.35D, 0.01D);
			}
			if((t % 24) == 0) {
				spawnParticles(world, "note",  seq.cx, seq.cy + 1.4D, seq.cz, 1, 0.85D, 0.35D, 0.85D, 0.04D);
			}
		}

		seq.tick++;
		return seq.tick >= PARTICLE_EFFECT_TICKS;
	}

	private static void tickMarshmallows(World world) {
		if(ModItems.marshmallow == null || CoreboundBlocks.iron_nickel_fluid == null) return;
		if(world.playerEntities == null || world.playerEntities.isEmpty()) return;

		for(int i = 0; i < world.playerEntities.size(); i++) {
			Object obj = world.playerEntities.get(i);
			if(!(obj instanceof EntityPlayer)) continue;
			EntityPlayer p = (EntityPlayer) obj;
			UUID uid = p.getUniqueID();
			ItemStack held = p.getHeldItem();
			if(!p.isEntityAlive() || p.posY > L4_MAX_Y
					|| held == null || held.getItem() != ModItems.marshmallow || held.getItemDamage() != 0) {
				ROAST_SECONDS_BY_PLAYER.remove(uid);
				continue;
			}
			int px = MathHelper.floor_double(p.posX);
			int py = MathHelper.floor_double(p.posY);
			int pz = MathHelper.floor_double(p.posZ);
			if(!hasIronNickelNearby(world, px, py, pz, ROAST_FLUID_XZ, ROAST_FLUID_Y)) {
				ROAST_SECONDS_BY_PLAYER.remove(uid);
				continue;
			}

			int sec = ROAST_SECONDS_BY_PLAYER.containsKey(uid)
					? ROAST_SECONDS_BY_PLAYER.get(uid).intValue() : 0;
			sec++;
			spawnParticles(world, "smoke", p.posX, p.posY + 1.2D, p.posZ, 2, 0.15D, 0.15D, 0.15D, 0.01D);
			if(sec >= ROAST_SECONDS) {
				ROAST_SECONDS_BY_PLAYER.remove(uid);
				held.setItemDamage(1);
				p.inventoryContainer.detectAndSendChanges();
				world.playSoundEffect(p.posX, p.posY + 1.0D, p.posZ, "random.fizz", 0.55F, 1.4F);
				spawnParticles(world, "flame", p.posX, p.posY + 1.2D, p.posZ, 4, 0.2D, 0.2D, 0.2D, 0.015D);
			} else {
				ROAST_SECONDS_BY_PLAYER.put(uid, Integer.valueOf(sec));
			}
		}
	}

	private static List<EntityPlayer> findValidCampfireCluster(World world) {
		List<EntityPlayer> candidates = new ArrayList<EntityPlayer>();
		List<Integer> bits = new ArrayList<Integer>();
		for(int i = 0; i < world.playerEntities.size(); i++) {
			Object obj = world.playerEntities.get(i);
			if(!(obj instanceof EntityPlayer)) continue;
			EntityPlayer p = (EntityPlayer) obj;
			if(!p.isEntityAlive() || p.posY > L4_MAX_Y) continue;
			int bit = getHeldRoleBit(p.getHeldItem());
			if(bit == 0) continue;
			candidates.add(p);
			bits.add(Integer.valueOf(bit));
		}
		if(candidates.size() < REQUIRED_PLAYERS) return null;

		double rSq = CLUSTER_RADIUS * CLUSTER_RADIUS;
		List<EntityPlayer> cluster = new ArrayList<EntityPlayer>(REQUIRED_PLAYERS);
		List<Integer> clusterBits = new ArrayList<Integer>(REQUIRED_PLAYERS);

		for(int i = 0; i < candidates.size(); i++) {
			EntityPlayer anchor = candidates.get(i);
			cluster.clear();
			clusterBits.clear();
			int unionMask = 0;
			for(int j = 0; j < candidates.size(); j++) {
				EntityPlayer p = candidates.get(j);
				if(anchor.getDistanceSqToEntity(p) <= rSq) {
					int b = bits.get(j).intValue();
					cluster.add(p);
					clusterBits.add(Integer.valueOf(b));
					unionMask |= b;
				}
			}
			if(cluster.size() < REQUIRED_PLAYERS || unionMask != FULL_MASK) continue;
			if(!canAssignAllRoles(clusterBits, 0, 0)) continue;

			double[] c = computeCenter(cluster);
			int cx = MathHelper.floor_double(c[0]);
			int cy = MathHelper.floor_double(c[1]);
			int cz = MathHelper.floor_double(c[2]);
			if(hasIronNickelNearby(world, cx, cy, cz, FLUID_CHECK_XZ, FLUID_CHECK_Y)) {
				return new ArrayList<EntityPlayer>(cluster);
			}
		}
		return null;
	}

	/** 确认至少 7 名不同玩家各自占 1 个席位凑齐全部 7 位掩码（0x7F）。 */
	private static boolean canAssignAllRoles(List<Integer> playerBits, int idx, int usedMask) {
		if(usedMask == FULL_MASK) return true;
		if(idx >= playerBits.size()) return false;
		if(Integer.bitCount(usedMask) + (playerBits.size() - idx) < REQUIRED_PLAYERS) return false;

		int b = playerBits.get(idx).intValue();
		if((usedMask & b) == 0) {
			if(canAssignAllRoles(playerBits, idx + 1, usedMask | b)) return true;
		}
		return canAssignAllRoles(playerBits, idx + 1, usedMask);
	}

	private static int getHeldRoleBit(ItemStack stack) {
		if(stack == null || stack.getItem() == null) return 0;
		Item item = stack.getItem();
		if(ModItems.marshmallow != null && item == ModItems.marshmallow && stack.getItemDamage() == 1) {
			return BIT_MARSHMALLOW;
		}
		if(item == Items.clock) return BIT_CLOCK;
		if(item == Items.bow)   return BIT_BOW;
		if(item == Items.bed)   return BIT_BED;
		if(CoreboundBlocks.telemetry_meter != null && item == CoreboundBlocks.telemetry_meter) {
			return BIT_TELEMETRY;
		}
		if(com.makentmgreatagain.init.ModItems.neutrino_goggles != null
				&& item == com.makentmgreatagain.init.ModItems.neutrino_goggles) {
			return BIT_NEUTRINO;
		}
		if((com.makentmgreatagain.init.ModItems.miner_headlamp != null
				&& item == com.makentmgreatagain.init.ModItems.miner_headlamp)
				|| (ModItems.no9 != null && item == ModItems.no9)) {
			return BIT_HEADLAMP;
		}
		return 0;
	}

	private static boolean hasIronNickelNearby(World world, int cx, int cy, int cz, int rxz, int ry) {
		Block fluid = CoreboundBlocks.iron_nickel_fluid;
		if(fluid == null) return false;
		int minY = Math.max(1, cy - ry);
		int maxY = Math.min(254, cy + ry);
		for(int x = cx - rxz; x <= cx + rxz; x++) {
			for(int z = cz - rxz; z <= cz + rxz; z++) {
				if(!world.blockExists(x, cy, z)) continue;
				for(int y = minY; y <= maxY; y++) {
					if(world.getBlock(x, y, z) == fluid) return true;
				}
			}
		}
		return false;
	}

	private static double[] computeCenter(List<EntityPlayer> players) {
		double sx = 0.0D, sy = 0.0D, sz = 0.0D;
		int n = players.size();
		for(int i = 0; i < n; i++) {
			EntityPlayer p = players.get(i);
			sx += p.posX;
			sy += p.posY;
			sz += p.posZ;
		}
		return new double[] { sx / n, sy / n, sz / n };
	}

	private static void spawnParticles(World world, String name, double x, double y, double z,
			int count, double dx, double dy, double dz, double speed) {
		if(world instanceof WorldServer) {
			((WorldServer) world).func_147487_a(name, x, y, z, count, dx, dy, dz, speed);
		}
	}
}
