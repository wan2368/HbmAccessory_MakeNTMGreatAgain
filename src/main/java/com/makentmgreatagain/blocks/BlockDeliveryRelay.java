package com.makentmgreatagain.blocks;

import com.hbm.blocks.ITooltipProvider;
import com.makentmgreatagain.tileentity.TileEntityDeliveryRelay;
import net.minecraft.block.Block;
import net.minecraft.block.BlockContainer;
import net.minecraft.block.material.Material;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemStack;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.AxisAlignedBB;
import net.minecraft.util.StatCollector;
import net.minecraft.world.IBlockAccess;
import net.minecraft.world.World;
import net.minecraftforge.common.util.ForgeDirection;

import java.util.List;

/**
 * 投送中继节点方块：支持 6 方向贴面摆放，自动组网接力激光，单跳 32 格、多跳叠加无上限距离。
 */
public class BlockDeliveryRelay extends BlockContainer implements ITooltipProvider {

	private final boolean advanced;

	public BlockDeliveryRelay() {
		this(false);
	}

	public BlockDeliveryRelay(boolean advanced) {
		super(Material.iron);
		this.advanced = advanced;
		this.setHardness(3.0F);
		this.setResistance(8.0F);
		this.setStepSound(Block.soundTypeMetal);
	}

	public boolean isAdvanced() {
		return advanced;
	}

	@Override
	public TileEntity createNewTileEntity(World world, int meta) {
		return new TileEntityDeliveryRelay();
	}

	@Override public int getRenderType() { return -1; }
	@Override public boolean isOpaqueCube() { return false; }
	@Override public boolean renderAsNormalBlock() { return false; }

	@Override
	public int onBlockPlaced(World world, int x, int y, int z, int side, float hitX, float hitY, float hitZ, int meta) {
		return side % 6;
	}

	private static float[] boundsForMeta(int meta) {
		ForgeDirection f = ForgeDirection.getOrientation(meta % 6);
		float lo = 0.25F, hi = 0.75F, h = 0.96F;
		switch(f) {
			case UP:    return new float[] { lo, 0.0F, lo, hi, h, hi };
			case DOWN:  return new float[] { lo, 1.0F - h, lo, hi, 1.0F, hi };
			case SOUTH: return new float[] { lo, lo, 0.0F, hi, hi, h };
			case NORTH: return new float[] { lo, lo, 1.0F - h, hi, hi, 1.0F };
			case EAST:  return new float[] { 0.0F, lo, lo, h, hi, hi };
			case WEST:  return new float[] { 1.0F - h, lo, lo, 1.0F, hi, hi };
			default:    return new float[] { lo, 0.0F, lo, hi, h, hi };
		}
	}

	@Override
	public void setBlockBoundsBasedOnState(IBlockAccess world, int x, int y, int z) {
		float[] b = boundsForMeta(world.getBlockMetadata(x, y, z));
		this.setBlockBounds(b[0], b[1], b[2], b[3], b[4], b[5]);
	}

	@Override
	public AxisAlignedBB getCollisionBoundingBoxFromPool(World world, int x, int y, int z) {
		float[] b = boundsForMeta(world.getBlockMetadata(x, y, z));
		return AxisAlignedBB.getBoundingBox(x + b[0], y + b[1], z + b[2], x + b[3], y + b[4], z + b[5]);
	}

	@Override
	public AxisAlignedBB getSelectedBoundingBoxFromPool(World world, int x, int y, int z) {
		return getCollisionBoundingBoxFromPool(world, x, y, z);
	}

	@Override
	public void breakBlock(World world, int x, int y, int z, Block block, int meta) {
		if(!world.isRemote) {
			com.makentmgreatagain.tileentity.DeliveryRelayNetwork.removePermanent(world, x, y, z);
		}
		super.breakBlock(world, x, y, z, block, meta);
	}

	@Override
	@SuppressWarnings({ "unchecked", "rawtypes" })
	public void addInformation(ItemStack stack, EntityPlayer player, List list, boolean ext) {
		if(advanced) {
			list.add(StatCollector.translateToLocal("mnga.relay_adv.tooltip.1"));
			list.add(StatCollector.translateToLocal("mnga.relay_adv.tooltip.2"));
		} else {
			list.add(StatCollector.translateToLocal("mnga.relay.tooltip.1"));
			list.add(StatCollector.translateToLocal("mnga.relay.tooltip.2"));
		}
	}
}
