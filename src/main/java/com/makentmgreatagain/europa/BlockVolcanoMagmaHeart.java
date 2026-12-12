package com.makentmgreatagain.europa;

import java.util.Random;

import com.makentmgreatagain.MakeNTMGreatAgain;
import com.makentmgreatagain.ModCreativeTabs;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import net.minecraft.block.BlockContainer;
import net.minecraft.block.material.Material;
import net.minecraft.client.renderer.texture.IIconRegister;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.IIcon;
import net.minecraft.world.World;

/**
 * 火山岩浆喉口（火山口熔岩湖底部的深层地幔通道）：
 * <ul>
 *   <li>位于每座欧罗巴复式火山的火山口正中心湖底，不可破坏且极高抗爆（防止爆破/钻机采矿误毁火山核心）；</li>
 *   <li>由 {@link TileEntityVolcanoHeart} 驱动：持续向上补涌岩浆，并周期性将熔岩湖边缘冷却凝固为 {@code ore_volcanic_sinter}（火山凝晶矿）。</li>
 * </ul>
 */
public class BlockVolcanoMagmaHeart extends BlockContainer {

	@SideOnly(Side.CLIENT)
	private IIcon topIcon;
	@SideOnly(Side.CLIENT)
	private IIcon sideIcon;

	public BlockVolcanoMagmaHeart() {
		super(Material.rock);
		setBlockName("volcano_magma_vent");
		setBlockUnbreakable();
		setResistance(6000000.0F);
		setLightLevel(0.85F);
		setStepSound(soundTypeStone);
		setCreativeTab(ModCreativeTabs.TAB_BLOCKS);
	}

	@Override
	public TileEntity createNewTileEntity(World world, int meta) {
		return new TileEntityVolcanoHeart();
	}

	@Override
	@SideOnly(Side.CLIENT)
	public void registerBlockIcons(IIconRegister reg) {
		topIcon = reg.registerIcon(MakeNTMGreatAgain.MODID + ":volcano_magma_vent_top");
		sideIcon = reg.registerIcon(MakeNTMGreatAgain.MODID + ":volcano_magma_vent_side");
	}

	@Override
	@SideOnly(Side.CLIENT)
	public IIcon getIcon(int side, int meta) {
		if(side == 1) return topIcon;
		if(side == 0 && com.hbm.blocks.ModBlocks.basalt != null) {
			IIcon b = com.hbm.blocks.ModBlocks.basalt.getIcon(0, 0);
			if(b != null) return b;
		}
		return sideIcon;
	}

	@Override
	@SideOnly(Side.CLIENT)
	public void randomDisplayTick(World world, int x, int y, int z, Random rand) {
		if(rand.nextInt(2) == 0) {
			double px = x + 0.2D + rand.nextDouble() * 0.6D;
			double py = y + 1.1D;
			double pz = z + 0.2D + rand.nextDouble() * 0.6D;
			world.spawnParticle("lava", px, py, pz, 0.0D, 0.08D, 0.0D);
		}
		if(rand.nextInt(3) == 0) {
			double px = x + 0.25D + rand.nextDouble() * 0.5D;
			double py = y + 1.2D;
			double pz = z + 0.25D + rand.nextDouble() * 0.5D;
			world.spawnParticle("largesmoke", px, py, pz, 0.0D, 0.06D, 0.0D);
		}
	}
}
