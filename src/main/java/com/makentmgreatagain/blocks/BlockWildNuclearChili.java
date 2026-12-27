package com.makentmgreatagain.blocks;

import java.util.ArrayList;
import java.util.Random;

import com.makentmgreatagain.MakeNTMGreatAgain;
import com.makentmgreatagain.ModCreativeTabs;
import com.makentmgreatagain.init.ModItems;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import net.minecraft.block.Block;
import net.minecraft.block.BlockBush;
import net.minecraft.block.material.Material;
import net.minecraft.init.Blocks;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.world.World;

/**
 * 野生核子魔鬼椒丛：
 * <ul>
 *   <li>自然生成于主世界干热群系（沙漠/平顶山/热带草原）与下界灵魂沙/下界岩；</li>
 *   <li>自带微弱热光（亮度 4），破坏掉落 1~2 颗核子魔鬼椒（支持精准采集）；</li>
 *   <li>支持直接放入工业种植站或使用金坷垃催熟为巨型魔鬼椒塔。</li>
 * </ul>
 */
public class BlockWildNuclearChili extends BlockBush {

	public BlockWildNuclearChili() {
		super(Material.plants);
		this.setBlockName("wild_nuclear_chili");
		this.setBlockTextureName(MakeNTMGreatAgain.MODID + ":wild_nuclear_chili");
		this.setHardness(0.0F);
		this.setStepSound(Block.soundTypeGrass);
		this.setLightLevel(4.0F / 15.0F);
		this.setBlockBounds(0.15F, 0.0F, 0.15F, 0.85F, 0.85F, 0.85F);
		this.setCreativeTab(ModCreativeTabs.TAB_BLOCKS);
	}

	@Override
	protected boolean canPlaceBlockOn(Block block) {
		return block == Blocks.grass
				|| block == Blocks.dirt
				|| block == Blocks.sand
				|| block == Blocks.hardened_clay
				|| block == Blocks.stained_hardened_clay
				|| block == Blocks.netherrack
				|| block == Blocks.soul_sand
				|| block == Blocks.farmland;
	}

	@Override
	public boolean canBlockStay(World world, int x, int y, int z) {
		if(world == null || y <= 0) return false;
		return canPlaceBlockOn(world.getBlock(x, y - 1, z));
	}

	@Override
	protected boolean canSilkHarvest() {
		return true;
	}

	@Override
	public Item getItemDropped(int meta, Random rand, int fortune) {
		return ModItems.nuclear_chili;
	}

	@Override
	public ArrayList<ItemStack> getDrops(World world, int x, int y, int z, int meta, int fortune) {
		ArrayList<ItemStack> drops = new ArrayList<ItemStack>(1);
		if(ModItems.nuclear_chili != null) {
			int count = 1 + world.rand.nextInt(2 + Math.max(0, fortune));
			drops.add(new ItemStack(ModItems.nuclear_chili, count));
		}
		return drops;
	}

	@Override
	@SideOnly(Side.CLIENT)
	public void randomDisplayTick(World world, int x, int y, int z, Random rand) {
		if(rand.nextInt(7) == 0) {
			double px = x + 0.25D + rand.nextDouble() * 0.50D;
			double py = y + 0.30D + rand.nextDouble() * 0.45D;
			double pz = z + 0.25D + rand.nextDouble() * 0.50D;
			world.spawnParticle("flame", px, py, pz, 0.0D, 0.01D, 0.0D);
		}
	}
}
