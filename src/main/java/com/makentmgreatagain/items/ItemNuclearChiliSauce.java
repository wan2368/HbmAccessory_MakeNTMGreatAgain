package com.makentmgreatagain.items;

import com.makentmgreatagain.MakeNTMGreatAgain;
import com.makentmgreatagain.ModCreativeTabs;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.init.Items;
import net.minecraft.item.EnumRarity;
import net.minecraft.item.ItemFood;
import net.minecraft.item.ItemStack;
import net.minecraft.potion.Potion;
import net.minecraft.potion.PotionEffect;
import net.minecraft.util.Vec3;
import net.minecraft.world.World;
import net.minecraft.world.WorldServer;

/**
 * 核子红油辣酱（老干妈风味瓶装高能辣酱）：
 * <ul>
 *   <li>高饱食（8 点饥饿 + 1.0 饱和度），赋予抗火 I（2 分钟）与力量 I（1 分半）；</li>
 *   <li>食用瞬间口吐纯装饰火焰粒子（绝不引燃任何方块或生物），并返还空玻璃瓶。</li>
 * </ul>
 */
public class ItemNuclearChiliSauce extends ItemFood {

	public ItemNuclearChiliSauce() {
		super(8, 1.0F, false);
		this.setMaxStackSize(16);
		this.setAlwaysEdible();
		this.setUnlocalizedName("nuclear_chili_sauce");
		this.setTextureName(MakeNTMGreatAgain.MODID + ":nuclear_chili_sauce");
		this.setCreativeTab(ModCreativeTabs.TAB_RESOURCES);
	}

	@Override
	public EnumRarity getRarity(ItemStack stack) {
		return EnumRarity.uncommon;
	}

	@Override
	public ItemStack onEaten(ItemStack stack, World world, EntityPlayer player) {
		super.onEaten(stack, world, player);
		if(!world.isRemote && player != null) {
			player.addPotionEffect(new PotionEffect(Potion.fireResistance.id, 20 * 120, 0));
			player.addPotionEffect(new PotionEffect(Potion.damageBoost.id, 20 * 90, 0));
			world.playSoundAtEntity(player, "mob.ghast.fireball", 0.40F, 1.35F + world.rand.nextFloat() * 0.2F);

			// 纯视觉口吐火焰特效，绝不烧方块
			if(world instanceof WorldServer) {
				WorldServer ws = (WorldServer) world;
				Vec3 look = player.getLookVec();
				double eyeY = player.posY + player.getEyeHeight() - 0.12D;
				for(int i = 1; i <= 4; i++) {
					double dist = 0.45D * i;
					ws.func_147487_a("flame",
							player.posX + look.xCoord * dist,
							eyeY + look.yCoord * dist,
							player.posZ + look.zCoord * dist,
							4, 0.14D, 0.10D, 0.14D, 0.02D);
				}
			}

			if(!player.capabilities.isCreativeMode) {
				ItemStack bottle = new ItemStack(Items.glass_bottle, 1);
				if(!player.inventory.addItemStackToInventory(bottle)) {
					player.dropPlayerItemWithRandomChoice(bottle, false);
				}
			}
		}
		return stack;
	}
}
