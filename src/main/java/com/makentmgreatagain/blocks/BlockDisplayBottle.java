package com.makentmgreatagain.blocks;

import java.util.List;
import java.util.Random;

import com.makentmgreatagain.items.ItemIndustrialBottle;
import com.makentmgreatagain.tileentity.TileEntityDisplayBottle;

import net.minecraft.block.Block;
import net.minecraft.block.BlockContainer;
import net.minecraft.block.material.Material;
import net.minecraft.entity.item.EntityItem;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.MovingObjectPosition;
import net.minecraft.world.IBlockAccess;
import net.minecraft.world.World;

/**
 * 桌面 3D 展示酒瓶方块：同格支持摆放 1~4 瓶酒（Shift+右键可继续往同格添瓶，普通右键逐瓶取回）。
 */
public class BlockDisplayBottle extends BlockContainer {

	public BlockDisplayBottle() {
		super(Material.glass);
		setHardness(0.3F);
		setResistance(1.0F);
		setStepSound(soundTypeGlass);
		setBlockBounds(0.26F, 0.0F, 0.26F, 0.74F, 0.95F, 0.74F);
	}

	@Override
	public TileEntity createNewTileEntity(World world, int meta) {
		return new TileEntityDisplayBottle();
	}

	@Override
	public int getRenderType() {
		return -1;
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
	public void setBlockBoundsBasedOnState(IBlockAccess world, int x, int y, int z) {
		TileEntity te = world.getTileEntity(x, y, z);
		if(te instanceof TileEntityDisplayBottle) {
			TileEntityDisplayBottle b = (TileEntityDisplayBottle) te;
			int n = b.getCount();
			if(n > 0) {
				float minX = 1.0F, minZ = 1.0F, maxX = 0.0F, maxZ = 0.0F;
				float r = 0.22F;
				for(int i = 0; i < n; i++) {
					float cx = 0.5F + b.getOffsetX(i);
					float cz = 0.5F + b.getOffsetZ(i);
					if(cx - r < minX) minX = cx - r;
					if(cz - r < minZ) minZ = cz - r;
					if(cx + r > maxX) maxX = cx + r;
					if(cz + r > maxZ) maxZ = cz + r;
				}
				setBlockBounds(Math.max(0.02F, minX), 0.0F, Math.max(0.02F, minZ),
						Math.min(0.98F, maxX), 0.95F, Math.min(0.98F, maxZ));
				return;
			}
		}
		setBlockBounds(0.26F, 0.0F, 0.26F, 0.74F, 0.95F, 0.74F);
	}

	@Override
	public int getLightValue(IBlockAccess world, int x, int y, int z) {
		TileEntity te = world.getTileEntity(x, y, z);
		if(te instanceof TileEntityDisplayBottle) {
			int glow = ((TileEntityDisplayBottle) te).getCherenkovCount();
			if(glow > 0) return Math.min(12, 3 + glow * 2);
		}
		return 0;
	}

	@Override
	public boolean onBlockActivated(World world, int x, int y, int z, EntityPlayer player,
			int side, float hitX, float hitY, float hitZ) {
		if(world.isRemote) return true;
		TileEntity te = world.getTileEntity(x, y, z);
		if(!(te instanceof TileEntityDisplayBottle)) return false;
		TileEntityDisplayBottle bottleTe = (TileEntityDisplayBottle) te;

		// 手持酒瓶右键已有展示格：按实际点击位置往同一格添瓶（若该格放不下则直接返回，不误触发取瓶）
		ItemStack held = player.getCurrentEquippedItem();
		if(held != null && held.getItem() instanceof ItemIndustrialBottle) {
			if(bottleTe.getCount() < TileEntityDisplayBottle.MAX_BOTTLES) {
				float yaw = ((player.rotationYaw + 180.0F) % 360.0F + 360.0F) % 360.0F;
				if(bottleTe.tryAddBottle(held, yaw, hitX, hitZ)) {
					if(!player.capabilities.isCreativeMode) {
						held.stackSize--;
						if(held.stackSize <= 0) player.destroyCurrentEquippedItem();
						player.inventory.markDirty();
						player.inventoryContainer.detectAndSendChanges();
					}
					world.playSoundEffect(x + 0.5D, y + 0.3D, z + 0.5D,
							Block.soundTypeGlass.getStepResourcePath(), 0.7F, 1.12F + bottleTe.getCount() * 0.05F);
				}
			}
			return true;
		}

		// 其余情况右键取回离准星最近的那一瓶，并立即向客户端同步背包，避免物品栏“隐形不同步”
		ItemStack popped = bottleTe.popBottleNear(hitX, hitZ);
		if(popped != null) {
			int curSlot = player.inventory.currentItem;
			if(curSlot >= 0 && curSlot < 9 && player.inventory.getStackInSlot(curSlot) == null) {
				player.inventory.setInventorySlotContents(curSlot, popped);
			} else if(!player.inventory.addItemStackToInventory(popped)) {
				world.spawnEntityInWorld(new EntityItem(world, x + 0.5D, y + 0.35D, z + 0.5D, popped));
			}
			player.inventory.markDirty();
			player.inventoryContainer.detectAndSendChanges();
			world.playSoundEffect(x + 0.5D, y + 0.35D, z + 0.5D,
					Block.soundTypeGlass.getStepResourcePath(), 0.6F, 1.25F);
		}
		if(bottleTe.getCount() <= 0) {
			world.setBlockToAir(x, y, z);
		}
		return true;
	}

	@Override
	public void onNeighborBlockChange(World world, int x, int y, int z, Block neighbor) {
		if(!world.isRemote && !world.isSideSolid(x, y - 1, z, net.minecraftforge.common.util.ForgeDirection.UP)) {
			world.func_147480_a(x, y, z, true);
		}
	}

	@Override
	public void breakBlock(World world, int x, int y, int z, Block block, int meta) {
		if(!world.isRemote) {
			TileEntity te = world.getTileEntity(x, y, z);
			if(te instanceof TileEntityDisplayBottle) {
				List<ItemStack> drops = ((TileEntityDisplayBottle) te).extractAllForBreak();
				for(int i = 0; i < drops.size(); i++) {
					world.spawnEntityInWorld(new EntityItem(world, x + 0.5D, y + 0.35D, z + 0.5D, drops.get(i)));
				}
			}
		}
		super.breakBlock(world, x, y, z, block, meta);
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
	public ItemStack getPickBlock(MovingObjectPosition target, World world, int x, int y, int z) {
		TileEntity te = world.getTileEntity(x, y, z);
		if(te instanceof TileEntityDisplayBottle) {
			TileEntityDisplayBottle b = (TileEntityDisplayBottle) te;
			if(b.getCount() > 0) {
				ItemStack st = b.getBottleAt(b.getCount() - 1);
				if(st != null) return st.copy();
			}
		}
		return ItemIndustrialBottle.createEmpty(1);
	}
}
