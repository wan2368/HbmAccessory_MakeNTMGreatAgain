package com.makentmgreatagain.forgesword;

import java.util.Iterator;
import java.util.List;
import java.util.Locale;

import com.makentmgreatagain.init.ModAchievements;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import net.minecraft.block.Block;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.monster.IMob;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.init.Blocks;
import net.minecraft.init.Items;
import net.minecraft.item.Item;
import net.minecraft.item.ItemBlock;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.AxisAlignedBB;
import net.minecraft.util.DamageSource;
import net.minecraft.util.EnumChatFormatting;
import net.minecraft.util.StatCollector;
import net.minecraft.world.World;
import net.minecraft.world.WorldServer;

/**
 * 《巫师 3：血与酒 × 石之心》自定义锻剑双传说命名彩蛋（零新增物品 ID）：
 * <ul>
 *   <li><b>湖女之剑（Aerondight）</b>：含铂 / 星金属 / 银材质且在铁砧改名含「湖女」或「Aerondight」的锻剑：
 *       每次命中 +1 层（上限 10 层，每层 +12% 伤害，受击仅掉 2 层）；
 *       满 10 层每刀必出高光暴击（额外 ×1.5 倍率 + 冰蓝剑气）；
 *       满 10 层击杀敌对生物消耗层数并永久提升剑体攻击力 +0.5（上限 +30.0）。</li>
 *   <li><b>爱丽丝（Iris）</b>：任意成品锻剑改名含「爱丽丝」或「Iris」：
 *       命中 4 次蓄满猩红剑意，下一刀自动释放「猩红重斩」——扣自身 1 颗心（保底留 1 血），
 *       对主目标造成 +150% 暴烈增伤并向周围 3.5 格扫出 65% 猩红冲击波；
 *       携玫瑰或紫花完成猩红重斩击杀时解锁隐藏成就「别忘了一朵紫玫瑰」。</li>
 * </ul>
 */
public final class WitcherSwordEasterEggs {

	public static final String NBT_AERO_CHARGES = "WitcherAeroCharges";
	public static final String NBT_AERO_BONUS   = "WitcherAeroBonus";
	public static final String NBT_IRIS_CHARGES = "WitcherIrisCharges";

	public static final int AERO_MAX_CHARGES = 10;
	public static final float AERO_PER_CHARGE_BONUS = 0.12F;
	public static final float AERO_MAX_CRIT_MULT = 1.50F;
	public static final float AERO_KILL_GROWTH = 0.50F;
	public static final float AERO_MAX_GROWTH = 30.0F;

	public static final int IRIS_MAX_CHARGES = 4;
	public static final float IRIS_SLASH_MULT = 2.50F;
	public static final String ENT_IRIS_SLASH_TICK = "mnga_iris_slash_tick";

	private WitcherSwordEasterEggs() {}

	public static boolean isAerondight(ItemStack stack) {
		if(stack == null || !(stack.getItem() instanceof ItemCustomForgeSword)) return false;
		if(!stack.hasDisplayName()) return false;
		String name = stack.getDisplayName();
		if(name == null) return false;
		String lower = name.toLowerCase(Locale.ROOT);
		if(!name.contains("湖女") && !lower.contains("aerondight")) return false;
		return hasSilverOrStarBladeMaterial(stack);
	}

	public static boolean isIris(ItemStack stack) {
		if(stack == null || !(stack.getItem() instanceof ItemCustomForgeSword)) return false;
		if(!stack.hasDisplayName()) return false;
		String name = stack.getDisplayName();
		if(name == null) return false;
		String lower = name.toLowerCase(Locale.ROOT);
		return name.contains("爱丽丝") || lower.contains("iris");
	}

	private static boolean hasSilverOrStarBladeMaterial(ItemStack stack) {
		NBTTagCompound data = ItemCustomForgeSword.getData(stack);
		if(data == null || !data.hasKey("BladeAlloy")) return false;
		NBTTagCompound alloy = data.getCompoundTag("BladeAlloy");
		if(alloy == null || !alloy.hasKey("Mats")) return false;
		NBTTagCompound mats = alloy.getCompoundTag("Mats");
		if(mats == null) return false;
		@SuppressWarnings("unchecked")
		Iterator<String> it = mats.func_150296_c().iterator();
		while(it.hasNext()) {
			String key = it.next();
			if(key == null || mats.getInteger(key) <= 0) continue;
			String lower = key.toLowerCase(Locale.ROOT);
			if("platinum".equals(lower) || "starmetal".equals(lower) || lower.contains("silver")) {
				return true;
			}
		}
		return false;
	}

	public static float getAerondightBonus(ItemStack stack) {
		if(!isAerondight(stack)) return 0.0F;
		NBTTagCompound data = ItemCustomForgeSword.getData(stack);
		if(data == null) return 0.0F;
		return Math.max(0.0F, Math.min(AERO_MAX_GROWTH, data.getFloat(NBT_AERO_BONUS)));
	}

	public static int getAerondightCharges(ItemStack stack) {
		NBTTagCompound data = ItemCustomForgeSword.getData(stack);
		if(data == null) return 0;
		return Math.max(0, Math.min(AERO_MAX_CHARGES, data.getInteger(NBT_AERO_CHARGES)));
	}

	public static int getIrisCharges(ItemStack stack) {
		NBTTagCompound data = ItemCustomForgeSword.getData(stack);
		if(data == null) return 0;
		return Math.max(0, Math.min(IRIS_MAX_CHARGES, data.getInteger(NBT_IRIS_CHARGES)));
	}

	/** 玩家受击时：湖女之剑仅损失 2 层充能（不归零）。 */
	public static void onDefenderHurt(EntityPlayer defender, ItemStack held) {
		if(!isAerondight(held)) return;
		NBTTagCompound data = ItemCustomForgeSword.getData(held);
		if(data == null) return;
		int cur = data.getInteger(NBT_AERO_CHARGES);
		if(cur > 0) {
			data.setInteger(NBT_AERO_CHARGES, Math.max(0, cur - 2));
		}
	}

	/**
	 * 持剑命中时的湖女 / 爱丽丝伤害乘区与蓄能结算（返回调整后的主目标伤害）。
	 *
	 * <p>调用方须负责在释放爱丽丝 AoE 冲击波时屏蔽递归重入。</p>
	 */
	public static float applyOffensiveEasterEggs(EntityPlayer attacker, EntityLivingBase target,
			ItemStack held, float baseDmg, boolean[] outTriggeredIrisSlash) {
		if(attacker == null || target == null || held == null) return baseDmg;
		World world = target.worldObj;
		NBTTagCompound data = ItemCustomForgeSword.getData(held);
		if(data == null) return baseDmg;

		float dmg = baseDmg;

		// 1. 湖女之剑（Aerondight）：每刀 +1 层（+12%/层），满 10 层必出 1.5x 高光暴击
		if(isAerondight(held)) {
			int charges = Math.min(AERO_MAX_CHARGES, data.getInteger(NBT_AERO_CHARGES) + 1);
			data.setInteger(NBT_AERO_CHARGES, charges);
			dmg *= (1.0F + AERO_PER_CHARGE_BONUS * charges);

			if(charges >= AERO_MAX_CHARGES) {
				dmg *= AERO_MAX_CRIT_MULT;
				spawnWorldParticles(world, "magicCrit", target.posX, target.posY + target.height * 0.6D, target.posZ, 18, 0.45D, 0.45D);
				spawnWorldParticles(world, "snowshovel", target.posX, target.posY + target.height * 0.5D, target.posZ, 10, 0.35D, 0.35D);
				world.playSoundAtEntity(attacker, "random.orb", 0.85F, 1.65F);
				world.playSoundAtEntity(attacker, "random.anvil_land", 0.45F, 1.85F);
			} else {
				spawnWorldParticles(world, "magicCrit", target.posX, target.posY + target.height * 0.6D, target.posZ, 4 + charges, 0.25D, 0.25D);
			}
		}

		// 2. 爱丽丝（Iris）：满 4 层触发「猩红重斩」（扣自身 1 颗心保底留 1 血，主目标 +150% 暴烈斩击）
		if(isIris(held)) {
			int cur = data.getInteger(NBT_IRIS_CHARGES);
			if(cur >= IRIS_MAX_CHARGES) {
				data.setInteger(NBT_IRIS_CHARGES, 0);
				if(!attacker.capabilities.isCreativeMode) {
					float hp = attacker.getHealth();
					if(hp > 1.0F) {
						attacker.setHealth(Math.max(1.0F, hp - 2.0F));
					}
				}
				dmg *= IRIS_SLASH_MULT;
				target.getEntityData().setLong(ENT_IRIS_SLASH_TICK, world.getTotalWorldTime());
				if(outTriggeredIrisSlash != null && outTriggeredIrisSlash.length > 0) {
					outTriggeredIrisSlash[0] = true;
				}
				spawnWorldParticles(world, "reddust", target.posX, target.posY + target.height * 0.6D, target.posZ, 26, 0.75D, 0.55D);
				spawnWorldParticles(world, "flame", target.posX, target.posY + target.height * 0.5D, target.posZ, 12, 0.55D, 0.45D);
				world.playSoundAtEntity(attacker, "mob.wither.shoot", 0.65F, 1.25F);
				world.playSoundAtEntity(attacker, "random.fizz", 0.80F, 0.85F);
			} else {
				int next = Math.min(IRIS_MAX_CHARGES, cur + 1);
				data.setInteger(NBT_IRIS_CHARGES, next);
				if(next >= IRIS_MAX_CHARGES) {
					spawnWorldParticles(world, "reddust", attacker.posX, attacker.posY + 1.1D, attacker.posZ, 12, 0.35D, 0.35D);
					world.playSoundAtEntity(attacker, "random.fizz", 0.55F, 0.68F);
				}
			}
		}

		return dmg;
	}

	/** 爱丽丝「猩红重斩」3.5 格范围冲击波（须在 suppress 块内调用以防递归）。 */
	public static void triggerIrisCrimsonShockwave(EntityPlayer attacker, EntityLivingBase primary,
			float finalMainDmg) {
		if(attacker == null || primary == null || primary.worldObj == null || primary.worldObj.isRemote) return;
		World world = primary.worldObj;
		long now = world.getTotalWorldTime();
		float waveDmg = Math.max(4.0F, finalMainDmg * 0.65F);

		AxisAlignedBB box = primary.boundingBox.expand(3.5D, 1.5D, 3.5D);
		@SuppressWarnings("unchecked")
		List<EntityLivingBase> near = world.getEntitiesWithinAABB(EntityLivingBase.class, box);
		for(int i = 0; i < near.size(); i++) {
			EntityLivingBase e = near.get(i);
			if(e == null || e == primary || e == attacker || !e.isEntityAlive()) continue;
			if(e instanceof EntityPlayer && !attacker.canAttackPlayer((EntityPlayer) e)) continue;
			e.getEntityData().setLong(ENT_IRIS_SLASH_TICK, now);
			e.hurtResistantTime = 0;
			e.attackEntityFrom(DamageSource.causePlayerDamage(attacker), waveDmg);
			double dx = e.posX - primary.posX;
			double dz = e.posZ - primary.posZ;
			double len = Math.max(0.1D, Math.sqrt(dx * dx + dz * dz));
			e.addVelocity((dx / len) * 0.55D, 0.20D, (dz / len) * 0.55D);
			e.velocityChanged = true;
			spawnWorldParticles(world, "reddust", e.posX, e.posY + e.height * 0.6D, e.posZ, 10, 0.35D, 0.35D);
		}
	}

	/** 击杀结算：湖女满层永久成长 + 爱丽丝「别忘了一朵紫玫瑰」隐藏成就。 */
	public static void onKillWithForgeSword(EntityPlayer killer, EntityLivingBase victim, ItemStack held) {
		if(killer == null || victim == null || held == null || killer.worldObj == null || killer.worldObj.isRemote) return;
		World world = killer.worldObj;

		// 1. 湖女之剑：满 10 层击杀敌对生物，消耗层数并永久 +0.5 攻击力（上限 +30.0）
		if(isAerondight(held) && victim instanceof IMob) {
			NBTTagCompound data = ItemCustomForgeSword.getData(held);
			if(data != null && data.getInteger(NBT_AERO_CHARGES) >= AERO_MAX_CHARGES) {
				data.setInteger(NBT_AERO_CHARGES, 0);
				float prev = data.getFloat(NBT_AERO_BONUS);
				if(prev < AERO_MAX_GROWTH) {
					float next = Math.min(AERO_MAX_GROWTH, prev + AERO_KILL_GROWTH);
					data.setFloat(NBT_AERO_BONUS, next);
					spawnWorldParticles(world, "magicCrit", killer.posX, killer.posY + 1.2D, killer.posZ, 24, 0.6D, 0.6D);
					world.playSoundAtEntity(killer, "random.levelup", 0.85F, 1.35F);
				}
			}
		}

		// 2. 爱丽丝「别忘了一朵紫玫瑰」：猩红重斩击杀且背包带着紫红花朵/玫瑰
		if(isIris(held)) {
			long slashTick = victim.getEntityData().getLong(ENT_IRIS_SLASH_TICK);
			if(slashTick > 0L && (world.getTotalWorldTime() - slashTick) <= 2L) {
				if(hasRoseOrPurpleFlower(killer)) {
					ModAchievements.unlock(killer, ModAchievements.violet_rose);
				}
			}
		}
	}

	private static boolean hasRoseOrPurpleFlower(EntityPlayer player) {
		if(player == null || player.inventory == null || player.inventory.mainInventory == null) return false;
		ItemStack[] inv = player.inventory.mainInventory;
		for(int i = 0; i < inv.length; i++) {
			ItemStack st = inv[i];
			if(st == null || st.getItem() == null || st.stackSize <= 0) continue;
			Item item = st.getItem();
			if(item == Items.dye && (st.getItemDamage() == 5 || st.getItemDamage() == 13)) {
				return true; // 紫色 / 品红染料
			}
			if(item instanceof ItemBlock) {
				Block b = ((ItemBlock) item).field_150939_a;
				if(b == Blocks.red_flower) return true; // 虞美人 / 绒球葱（紫花）等
				if(b == Blocks.double_plant) {
					int m = st.getItemDamage() & 7;
					if(m == 1 || m == 4 || m == 5) return true; // 丁香 / 玫瑰丛 / 牡丹
				}
			}
		}
		return false;
	}

	@SideOnly(Side.CLIENT)
	@SuppressWarnings({ "rawtypes", "unchecked" })
	public static void appendSwordTooltip(ItemStack stack, List list) {
		if(isAerondight(stack)) {
			int charges = getAerondightCharges(stack);
			float bonus = getAerondightBonus(stack);
			list.add(EnumChatFormatting.AQUA + StatCollector.translateToLocalFormatted(
					"mnga.forgesword.witcher.aerondight",
					Integer.valueOf(charges),
					Integer.valueOf(AERO_MAX_CHARGES),
					String.format(Locale.ROOT, "%.1f", Float.valueOf(bonus))));
		}
		if(isIris(stack)) {
			int charges = getIrisCharges(stack);
			String key = (charges >= IRIS_MAX_CHARGES)
					? "mnga.forgesword.witcher.iris_ready"
					: "mnga.forgesword.witcher.iris_charge";
			list.add(EnumChatFormatting.DARK_RED + StatCollector.translateToLocalFormatted(
					key, Integer.valueOf(charges), Integer.valueOf(IRIS_MAX_CHARGES)));
		}
	}

	private static void spawnWorldParticles(World world, String name, double x, double y, double z,
			int count, double spreadXZ, double spreadY) {
		if(world instanceof WorldServer) {
			((WorldServer) world).func_147487_a(name, x, y, z, count, spreadXZ, spreadY, spreadXZ, 0.02D);
		}
	}
}
