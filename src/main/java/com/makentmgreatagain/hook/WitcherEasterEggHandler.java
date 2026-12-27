package com.makentmgreatagain.hook;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

import com.hbm.extprop.HbmLivingProps;
import com.makentmgreatagain.brew.BrewData;
import com.makentmgreatagain.init.ModAchievements;
import com.makentmgreatagain.init.ModBlocks;
import com.makentmgreatagain.tileentity.TileEntityBrewVat;
import com.makentmgreatagain.tileentity.TileEntityWineCabinet;

import cpw.mods.fml.common.eventhandler.EventPriority;
import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import cpw.mods.fml.common.gameevent.PlayerEvent;
import net.minecraft.block.Block;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.monster.IMob;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.potion.Potion;
import net.minecraft.potion.PotionEffect;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.DamageSource;
import net.minecraft.util.MathHelper;
import net.minecraft.world.World;
import net.minecraftforge.event.entity.living.LivingDeathEvent;
import net.minecraftforge.event.entity.living.LivingHurtEvent;

/**
 * 《巫师 3：血与酒 × 石之心》成就与世界交互统一事件处理器（注册于 Forge 与 FML 双总线）：
 * <ul>
 *   <li>「杰洛特的膝盖」（隐藏）：从 3.5~6.5 格极矮高度摔死解锁；</li>
 *   <li>「我讨厌传送门。」：累计跨维度传送 10 次解锁，首次与第 10 次带 2 秒极轻反胃与叹气音效；</li>
 *   <li>「一柄木勺」（隐藏）：使用木铲亲手击杀任意敌对怪物解锁；</li>
 *   <li>「青草试炼」（隐藏）：服务端独立计时 12 种猎魔人魔药，同时生效 &gt;= 9 种解锁；</li>
 *   <li>「就此归隐」（隐藏）：在酒窖环境（周边存在酒桶/酒柜且陈酿/藏酒合计 &gt;= 3 瓶）喝下「白鸦葡萄园 · 白狼特酿」解锁。</li>
 * </ul>
 */
public class WitcherEasterEggHandler {

	public static final String WINE_CORVO_BIANCO = "白鸦葡萄园 · 白狼特酿";
	public static final String POTION_WHITE_HONEY = "白蜂蜜";

	private static final String NBT_PORTAL_COUNT = "mngaWitcherPortalCount";
	private static final String NBT_POTION_TIMERS = "mngaWitcherPotionTimers";
	private static final int TRIAL_OF_GRASSES_TARGET = 9;
	private static final int PORTAL_TARGET = 10;

	private static final Map<String, Integer> WITCHER_POTION_INDEX = new HashMap<String, Integer>();
	static {
		WITCHER_POTION_INDEX.put("燕子", 0);
		WITCHER_POTION_INDEX.put("猫", 1);
		WITCHER_POTION_INDEX.put("雷霆", 2);
		WITCHER_POTION_INDEX.put("白蜂蜜", 3);
		WITCHER_POTION_INDEX.put("金莺", 4);
		WITCHER_POTION_INDEX.put("暴风雪", 5);
		WITCHER_POTION_INDEX.put("白拉法达煎药", 6);
		WITCHER_POTION_INDEX.put("黑血", 7);
		WITCHER_POTION_INDEX.put("马里波森林", 8);
		WITCHER_POTION_INDEX.put("满月", 9);
		WITCHER_POTION_INDEX.put("黄褐色猫头鹰", 10);
		WITCHER_POTION_INDEX.put("虎鲸", 11);
	}

	private static final class FallSnapshot {
		float fallDist;
		long tick;
	}

	private static final Map<UUID, FallSnapshot> RECENT_FALLS = new ConcurrentHashMap<UUID, FallSnapshot>();

	@SubscribeEvent
	public void onPlayerLogout(PlayerEvent.PlayerLoggedOutEvent event) {
		if(event != null && event.player != null) {
			RECENT_FALLS.remove(event.player.getUniqueID());
		}
	}

	@SubscribeEvent(priority = EventPriority.HIGHEST)
	public void onLivingHurt(LivingHurtEvent event) {
		if(event == null || event.entityLiving == null || event.entityLiving.worldObj == null || event.entityLiving.worldObj.isRemote) return;
		if(event.source == DamageSource.fall && event.entityLiving instanceof EntityPlayer) {
			EntityPlayer player = (EntityPlayer) event.entityLiving;
			FallSnapshot snap = new FallSnapshot();
			snap.fallDist = player.fallDistance;
			snap.tick = player.worldObj.getTotalWorldTime();
			RECENT_FALLS.put(player.getUniqueID(), snap);
		}
	}

	@SubscribeEvent
	public void onLivingDeath(LivingDeathEvent event) {
		if(event == null || event.entityLiving == null || event.entityLiving.worldObj == null || event.entityLiving.worldObj.isRemote) return;

		// 1. 杰洛特的膝盖（从 3.5~6.5 格极矮高度摔死）
		if(event.entityLiving instanceof EntityPlayer && event.source == DamageSource.fall) {
			EntityPlayer player = (EntityPlayer) event.entityLiving;
			float dist = player.fallDistance;
			FallSnapshot snap = RECENT_FALLS.remove(player.getUniqueID());
			if(snap != null && (player.worldObj.getTotalWorldTime() - snap.tick) <= 5L && snap.fallDist > 0.0F) {
				dist = snap.fallDist;
			}
			if(dist >= 3.4F && dist <= 6.6F) {
				ModAchievements.unlock(player, ModAchievements.geralt_knees);
			}
			return;
		}

		// 2. 一柄木勺（用木铲亲手击杀任意敌对怪物）
		if(event.source != null && event.source.getEntity() instanceof EntityPlayer) {
			EntityPlayer killer = (EntityPlayer) event.source.getEntity();
			EntityLivingBase victim = event.entityLiving;
			if(victim instanceof IMob) {
				ItemStack held = killer.getHeldItem();
				if(held != null && held.getItem() == Items.wooden_shovel) {
					ModAchievements.unlock(killer, ModAchievements.wooden_spoon);
				}
			}
		}
	}

	/** 3. 我讨厌传送门（跨维度传送累计 10 次；首次与第 10 次附带极轻 2 秒反胃与叹气音效）。 */
	@SubscribeEvent
	public void onChangedDimension(PlayerEvent.PlayerChangedDimensionEvent event) {
		if(event == null || event.player == null || event.player.worldObj == null || event.player.worldObj.isRemote) return;
		EntityPlayer player = event.player;

		NBTTagCompound persisted = player.getEntityData().getCompoundTag(EntityPlayer.PERSISTED_NBT_TAG);
		int count = persisted.getInteger(NBT_PORTAL_COUNT) + 1;
		persisted.setInteger(NBT_PORTAL_COUNT, count);
		player.getEntityData().setTag(EntityPlayer.PERSISTED_NBT_TAG, persisted);

		if(count == 1 || count == PORTAL_TARGET) {
			player.addPotionEffect(new PotionEffect(Potion.confusion.id, 45, 0));
			player.worldObj.playSoundAtEntity(player, "mob.villager.no", 0.65F, 0.72F);
		}
		if(count >= PORTAL_TARGET) {
			ModAchievements.unlock(player, ModAchievements.hate_portals);
		}
	}

	/**
	 * 饮用工业酒瓶后的《巫师 3》炼金与陶森特酒窖结算（仅在服务端由 ItemIndustrialBottle#onEaten 调用）。
	 *
	 * @return {@code true} 若本瓶为「白蜂蜜」并已执行全清洗毒（调用方应跳过常规药水施加）
	 */
	public static boolean handleWitcherDrinkEffects(EntityPlayer player, World world, BrewData d) {
		if(player == null || world == null || world.isRemote || d == null || d.autoName == null) return false;
		String name = d.autoName;

		// A. 白蜂蜜：神还原一键洗毒——清空全部正面/负面药水、清辐射、清魔药计时
		if(POTION_WHITE_HONEY.equals(name)) {
			player.clearActivePotions();
			float curRad = HbmLivingProps.getRadiation(player);
			if(curRad > 0.0F) {
				HbmLivingProps.setRadiation(player, Math.max(0.0F, curRad - 45.0F));
			}
			NBTTagCompound persisted = player.getEntityData().getCompoundTag(EntityPlayer.PERSISTED_NBT_TAG);
			persisted.removeTag(NBT_POTION_TIMERS);
			player.getEntityData().setTag(EntityPlayer.PERSISTED_NBT_TAG, persisted);
			world.playSoundAtEntity(player, "random.fizz", 0.70F, 1.35F);
			return true;
		}

		// B. 其余 11 种猎魔人魔药：记录独立生效截止时间，同时生效 >= 9 种解锁「青草试炼」
		Integer idx = WITCHER_POTION_INDEX.get(name);
		if(idx != null) {
			long now = world.getTotalWorldTime();
			long maxDur = 20L * 180L; // 至少 3 分钟独立计时窗口，确保可连续灌满 9 种
			for(int i = 0; i < d.effects.size(); i++) {
				int dur = d.effects.get(i).durationTicks;
				if(dur > maxDur) maxDur = dur;
			}
			NBTTagCompound persisted = player.getEntityData().getCompoundTag(EntityPlayer.PERSISTED_NBT_TAG);
			NBTTagCompound timers = persisted.getCompoundTag(NBT_POTION_TIMERS);
			timers.setLong("p" + idx.intValue(), now + maxDur);

			int activeDistinct = 0;
			for(int i = 0; i < 12; i++) {
				if(i == 3) continue; // 白蜂蜜不计入同时激活数
				long exp = timers.getLong("p" + i);
				if(exp > now) activeDistinct++;
			}
			persisted.setTag(NBT_POTION_TIMERS, timers);
			player.getEntityData().setTag(EntityPlayer.PERSISTED_NBT_TAG, persisted);

			if(activeDistinct >= TRIAL_OF_GRASSES_TARGET) {
				ModAchievements.unlock(player, ModAchievements.trial_of_grasses);
			}
			return false;
		}

		// C. 白鸦葡萄园 · 白狼特酿：在酒窖环境（周围 6 格内有酒柜或酒桶且藏酒/酒液 >= 3 瓶份）饮用解锁「就此归隐」
		if(WINE_CORVO_BIANCO.equals(name)) {
			if(isInWineCellarEnvironment(world, player)) {
				ModAchievements.unlock(player, ModAchievements.corvo_bianco);
			}
		}
		return false;
	}

	private static boolean isInWineCellarEnvironment(World world, EntityPlayer player) {
		int px = MathHelper.floor_double(player.posX);
		int py = MathHelper.floor_double(player.posY);
		int pz = MathHelper.floor_double(player.posZ);

		boolean hasCellarVessel = false;
		int bottleEquivalents = 0;

		for(int dx = -6; dx <= 6; dx++) {
			for(int dy = -3; dy <= 4; dy++) {
				int y = py + dy;
				if(y < 1 || y > 254) continue;
				for(int dz = -6; dz <= 6; dz++) {
					int x = px + dx;
					int z = pz + dz;
					if(!world.blockExists(x, y, z)) continue;
					Block b = world.getBlock(x, y, z);
					if(b == ModBlocks.display_bottle) {
						bottleEquivalents++;
						continue;
					}
					TileEntity te = world.getTileEntity(x, y, z);
					if(te instanceof TileEntityBrewVat) {
						hasCellarVessel = true;
						TileEntityBrewVat vat = (TileEntityBrewVat) te;
						bottleEquivalents += vat.fillMb / TileEntityBrewVat.BOTTLE_MB;
					} else if(te instanceof TileEntityWineCabinet) {
						hasCellarVessel = true;
						TileEntityWineCabinet cab = (TileEntityWineCabinet) te;
						bottleEquivalents += cab.getBottleCount();
					}
					if(hasCellarVessel && bottleEquivalents >= 3) {
						return true;
					}
				}
			}
		}
		return hasCellarVessel && bottleEquivalents >= 3;
	}
}
