package com.makentmgreatagain.items;

import com.makentmgreatagain.MakeNTMGreatAgain;
import com.makentmgreatagain.ModCreativeTabs;
import com.makentmgreatagain.blocks.BlockNuclearChiliCrop;
import com.makentmgreatagain.init.ModBlocks;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.init.Blocks;
import net.minecraft.item.EnumRarity;
import net.minecraft.item.ItemSeedFood;
import net.minecraft.item.ItemStack;
import net.minecraft.potion.Potion;
import net.minecraft.potion.PotionEffect;
import net.minecraft.world.World;

/**
 * 核子魔鬼椒：
 * <ul>
 *   <li>既可直接食用（回 2 饥饿，但当场自燃 4 秒并触发 8 秒速度 II），也可作为种子种植；</li>
 *   <li>硬核热土限定：野外仅允许种在灵魂沙上，或水平 4 格内有岩浆/火源的耕地上；不满足条件时右键静默拒绝种植、不发提示；</li>
 *   <li>可直接投入工业种植站、结晶器（提炼辣椒素晶体）与酿酒桶（酿造地狱椒烈酒）。</li>
 * </ul>
 */
public class ItemNuclearChili extends ItemSeedFood {

	public ItemNuclearChili() {
		super(2, 0.4F, ModBlocks.crop_nuclear_chili, Blocks.farmland);
		this.setUnlocalizedName("nuclear_chili");
		this.setTextureName(MakeNTMGreatAgain.MODID + ":nuclear_chili");
		this.setAlwaysEdible();
		this.setCreativeTab(ModCreativeTabs.TAB_RESOURCES);
	}

	@Override
	public EnumRarity getRarity(ItemStack stack) {
		return EnumRarity.uncommon;
	}

	@Override
	public boolean onItemUse(ItemStack stack, EntityPlayer player, World world,
			int x, int y, int z, int side, float hitX, float hitY, float hitZ) {
		if(side != 1 || player == null) return false;
		if(!player.canPlayerEdit(x, y, z, side, stack) || !player.canPlayerEdit(x, y + 1, z, side, stack)) {
			return false;
		}
		if(ModBlocks.crop_nuclear_chili == null || !world.isAirBlock(x, y + 1, z)) {
			return false;
		}
		// 硬核热土校验：不满足条件时静默拒绝，不发任何聊天提示
		if(!BlockNuclearChiliCrop.isHotSoilValid(world, x, y + 1, z)) {
			return false;
		}
		world.setBlock(x, y + 1, z, ModBlocks.crop_nuclear_chili, 0, 3);
		world.playSoundEffect(x + 0.5D, y + 1.5D, z + 0.5D,
				ModBlocks.crop_nuclear_chili.stepSound.func_150496_b(), 0.75F, 1.0F);
		if(!player.capabilities.isCreativeMode) {
			stack.stackSize--;
		}
		return true;
	}

	@Override
	protected void onFoodEaten(ItemStack stack, World world, EntityPlayer player) {
		super.onFoodEaten(stack, world, player);
		if(!world.isRemote && player != null) {
			player.setFire(4);
			player.addPotionEffect(new PotionEffect(Potion.moveSpeed.id, 20 * 8, 1));
			world.playSoundAtEntity(player, "mob.ghast.fireball", 0.45F, 1.55F + world.rand.nextFloat() * 0.25F);
		}
	}
}
