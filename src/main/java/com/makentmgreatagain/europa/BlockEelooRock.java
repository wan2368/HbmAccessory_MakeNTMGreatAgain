package com.makentmgreatagain.europa;

import java.util.Random;

import com.makentmgreatagain.MakeNTMGreatAgain;
import com.makentmgreatagain.ModCreativeTabs;

import net.minecraft.block.Block;
import net.minecraft.block.material.Material;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.init.Blocks;
import net.minecraft.item.Item;
import net.minecraft.world.World;

/**
 * 「Eeloo岩石」(Eeloo Rock)：
 * <ul>
 *   <li>欧罗巴/Eeloo 星球的原生基础岩层，完全替代原版石头 ({@link Blocks#stone})；</li>
 *   <li>物理与功能属性等同原版石头（硬度 1.5、抗爆 10.0、木镐可挖、普通挖掘掉落圆石、精准采集掉落自身、
 *       注册进矿物词典 {@code stone}）；</li>
 *   <li>{@link #isReplaceableOreGen} 仅接受自身作为替换目标（拒绝 {@link Blocks#stone}），
 *       从而在底层天然屏蔽其他模组与原版的自动矿脉生成，保证本星球仅生成 HBM 与本附属的矿物。</li>
 * </ul>
 */
public class BlockEelooRock extends Block {

	public BlockEelooRock() {
		super(Material.rock);
		setBlockName("eeloo_rock");
		setBlockTextureName(MakeNTMGreatAgain.MODID + ":eeloo_rock");
		setHardness(1.5F);
		setResistance(10.0F);
		setStepSound(soundTypeStone);
		setHarvestLevel("pickaxe", 0);
		setCreativeTab(ModCreativeTabs.TAB_BLOCKS);
	}

	@Override
	public Item getItemDropped(int meta, Random rand, int fortune) {
		Block cobble = com.makentmgreatagain.init.ModBlocks.eeloo_cobblestone;
		return Item.getItemFromBlock(cobble != null ? cobble : Blocks.cobblestone);
	}

	@Override
	public boolean canSilkHarvest(World world, EntityPlayer player, int x, int y, int z, int metadata) {
		return true;
	}

	@Override
	public boolean isReplaceableOreGen(World world, int x, int y, int z, Block target) {
		return target == this;
	}
}
