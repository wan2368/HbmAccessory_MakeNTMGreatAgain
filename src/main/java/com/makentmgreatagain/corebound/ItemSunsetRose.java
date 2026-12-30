package com.makentmgreatagain.corebound;

import java.util.List;

import com.makentmgreatagain.MakeNTMGreatAgain;
import com.makentmgreatagain.ModCreativeTabs;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import net.minecraft.entity.Entity;
import net.minecraft.entity.item.EntityItem;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.EnumRarity;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.util.DamageSource;
import net.minecraft.util.EnumChatFormatting;
import net.minecraft.util.StatCollector;
import net.minecraft.world.World;

/**
 * 落日七号全存档唯一孤品「玫瑰」（紫色稀有度，无合成/不可再生/不可种植）。
 *
 * <p>为避免玩家在深地熔岩海或高压事故中手滑损毁导致后续成就永久绝版，
 * 掉落实体强制防火、防岩浆、防爆炸、防仙人掌且永不自然消失。</p>
 */
public class ItemSunsetRose extends Item {

	public ItemSunsetRose() {
		setUnlocalizedName("corebound_sunset_rose");
		setTextureName(MakeNTMGreatAgain.MODID + ":corebound_sunset_rose");
		setCreativeTab(ModCreativeTabs.TAB_GEAR);
		setMaxStackSize(1);
	}

	@Override
	public EnumRarity getRarity(ItemStack stack) {
		return EnumRarity.epic; // 紫色物品名 (§d)
	}

	@Override
	public boolean hasCustomEntity(ItemStack stack) {
		return true;
	}

	@Override
	public Entity createEntity(World world, Entity location, ItemStack itemstack) {
		EntitySunsetRoseItem ent = new EntitySunsetRoseItem(world, location.posX, location.posY, location.posZ, itemstack);
		ent.motionX = location.motionX;
		ent.motionY = location.motionY;
		ent.motionZ = location.motionZ;
		ent.delayBeforeCanPickup = 20;
		return ent;
	}

	@Override
	@SideOnly(Side.CLIENT)
	@SuppressWarnings({ "rawtypes", "unchecked" })
	public void addInformation(ItemStack stack, EntityPlayer player, List list, boolean ext) {
		list.add(EnumChatFormatting.LIGHT_PURPLE + StatCollector.translateToLocal("item.corebound_sunset_rose.desc1"));
		list.add(EnumChatFormatting.DARK_GRAY + StatCollector.translateToLocal("item.corebound_sunset_rose.desc2"));
	}

	/** 孤品玫瑰防毁掉落物实体：免疫火焰/岩浆/爆炸且永不超时消失。 */
	public static class EntitySunsetRoseItem extends EntityItem {

		public EntitySunsetRoseItem(World world) {
			super(world);
			this.isImmuneToFire = true;
			this.lifespan = Integer.MAX_VALUE;
		}

		public EntitySunsetRoseItem(World world, double x, double y, double z, ItemStack stack) {
			super(world, x, y, z, stack);
			this.isImmuneToFire = true;
			this.lifespan = Integer.MAX_VALUE;
		}

		@Override
		public void onUpdate() {
			this.isImmuneToFire = true;
			this.lifespan = Integer.MAX_VALUE;
			if(this.age > 5000) this.age = 100;
			super.onUpdate();
			// 若落入熔岩海则缓缓浮起，便于玩家回收
			if(this.handleLavaMovement()) {
				this.motionY = Math.max(this.motionY, 0.08D);
				this.motionX *= 0.65D;
				this.motionZ *= 0.65D;
			}
		}

		@Override
		public boolean attackEntityFrom(DamageSource source, float amount) {
			if(source == null) return false;
			if(source.isFireDamage() || source.isExplosion()
					|| source == DamageSource.lava || source == DamageSource.inFire
					|| source == DamageSource.onFire || source == DamageSource.cactus) {
				return false;
			}
			return false;
		}
	}
}
