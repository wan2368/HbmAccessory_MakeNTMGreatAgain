package com.makentmgreatagain.blocks.distill;

import java.util.Random;

import com.hbm.render.block.ct.CT;
import com.hbm.render.block.ct.CTStitchReceiver;
import com.hbm.render.block.ct.IBlockCT;
import com.makentmgreatagain.init.ModBlocks;
import com.makentmgreatagain.tileentity.TileEntityDistillShell;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import net.minecraft.block.Block;
import net.minecraft.block.BlockContainer;
import net.minecraft.block.material.Material;
import net.minecraft.client.renderer.texture.IIconRegister;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.IIcon;
import net.minecraft.util.MovingObjectPosition;
import net.minecraft.world.Explosion;
import net.minecraft.world.IBlockAccess;
import net.minecraft.world.World;

/**
 * 模块化精馏塔成型后的透明耐压观察窗（支持 CT 无缝玻璃连接，透过玻璃可直接观察塔内构件排布）。
 */
public class BlockDistillShellGlass extends BlockContainer implements IBlockCT {

	@SideOnly(Side.CLIENT)
	public CTStitchReceiver rec;

	public BlockDistillShellGlass() {
		super(Material.glass);
		this.setHardness(10.0F);
		this.setResistance(15.0F);
		this.setStepSound(soundTypeGlass);
		this.setBlockTextureName("makentmgreatagain:distill_glass");
	}

	@Override
	public int getRenderType() {
		return CT.renderID;
	}

	@Override
	public boolean isOpaqueCube() {
		return false;
	}

	@Override
	public boolean renderAsNormalBlock() {
		return false;
	}

	@Override
	@SideOnly(Side.CLIENT)
	public int getRenderBlockPass() {
		return 1;
	}

	@Override
	@SideOnly(Side.CLIENT)
	public boolean shouldSideBeRendered(IBlockAccess world, int x, int y, int z, int side) {
		Block nb = world.getBlock(x, y, z);
		if(nb == this || nb == ModBlocks.distill_glass) return false;
		return super.shouldSideBeRendered(world, x, y, z, side);
	}

	@Override
	public TileEntity createNewTileEntity(World world, int meta) {
		return new TileEntityDistillShell();
	}

	@Override
	@SideOnly(Side.CLIENT)
	public void registerBlockIcons(IIconRegister reg) {
		super.registerBlockIcons(reg);
		this.rec = IBlockCT.primeReceiver(reg, this.blockIcon.getIconName(), this.blockIcon);
	}

	@Override
	public IIcon[] getFragments(IBlockAccess world, int x, int y, int z, int side) {
		return rec.fragCache;
	}

	@Override
	public boolean canConnect(IBlockAccess world, int x, int y, int z, Block block) {
		return block == ModBlocks.distill_shell_glass;
	}

	@Override
	public boolean onBlockActivated(World world, int x, int y, int z, EntityPlayer player,
			int side, float hx, float hy, float hz) {
		return BlockDistillShell.openControllerGui(world, x, y, z, player);
	}

	@Override
	public Item getItemDropped(int meta, Random rand, int fortune) {
		return null;
	}

	@Override
	public int quantityDropped(Random rand) {
		return 0;
	}

	@Override
	public boolean canDropFromExplosion(Explosion explosion) {
		return false;
	}

	@Override
	public ItemStack getPickBlock(MovingObjectPosition target, World world, int x, int y, int z) {
		return BlockDistillShell.pickOriginalBlock(world, x, y, z, ModBlocks.distill_glass);
	}

	@Override
	public void onBlockExploded(World world, int x, int y, int z, Explosion explosion) {
		BlockDistillShell.handleShellExploded(world, x, y, z, explosion);
		super.onBlockExploded(world, x, y, z, explosion);
	}

	@Override
	public void breakBlock(World world, int x, int y, int z, Block block, int meta) {
		BlockDistillShell.handleShellBroken(world, x, y, z);
		super.breakBlock(world, x, y, z, block, meta);
	}
}
