package com.makentmgreatagain.blocks;

import java.util.List;
import java.util.Random;

import com.makentmgreatagain.items.ItemIndustrialBottle;
import com.makentmgreatagain.tileentity.TileEntityDisplayBottle;

import net.minecraft.block.Block;
import net.minecraft.block.BlockContainer;
import net.minecraft.block.material.Material;
import net.minecraft.entity.Entity;
import net.minecraft.entity.item.EntityItem;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.init.Items;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.AxisAlignedBB;
import net.minecraft.util.MovingObjectPosition;
import net.minecraft.world.IBlockAccess;
import net.minecraft.world.World;

/**
 * 桌面 3D 展示酒瓶方块：同格支持居中对称摆放 1~5 瓶酒（「9号套餐」独占整格仅限 1 瓶），并按实际摆放位置提供精确碰撞箱。
 */
public class BlockDisplayBottle extends BlockContainer {

	private static final float NORMAL_RADIUS = 0.19F;
	private static final float NORMAL_HEIGHT = 0.92F;
	private static final float BIG_SMOKE_RADIUS = 0.47F;
	private static final float BIG_SMOKE_HEIGHT = 0.94F;

	public BlockDisplayBottle() {
		super(Material.glass);
		setHardness(0.3F);
		setResistance(1.0F);
		setStepSound(soundTypeGlass);
		setBlockBounds(0.31F, 0.0F, 0.31F, 0.69F, NORMAL_HEIGHT, 0.69F);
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
	public AxisAlignedBB getCollisionBoundingBoxFromPool(World world, int x, int y, int z) {
		setBlockBoundsBasedOnState(world, x, y, z);
		return AxisAlignedBB.getBoundingBox(
				x + this.minX, y + this.minY, z + this.minZ,
				x + this.maxX, y + this.maxY, z + this.maxZ);
	}

	/** 为当前格内的每一瓶酒分别生成精确实体碰撞箱，与居中对称摆放位置和「9号套餐」巨型瓶身严格一致。 */
	@Override
	@SuppressWarnings({ "rawtypes", "unchecked" })
	public void addCollisionBoxesToList(World world, int x, int y, int z, AxisAlignedBB mask, List list, Entity entity) {
		TileEntity te = world.getTileEntity(x, y, z);
		if(te instanceof TileEntityDisplayBottle) {
			TileEntityDisplayBottle b = (TileEntityDisplayBottle) te;
			int n = b.getCount();
			if(n > 0) {
				for(int i = 0; i < n; i++) {
					boolean big = b.isBigSmokeAt(i);
					float r = big ? BIG_SMOKE_RADIUS : NORMAL_RADIUS;
					float h = big ? BIG_SMOKE_HEIGHT : NORMAL_HEIGHT;
					float cx = 0.5F + b.getOffsetX(i);
					float cz = 0.5F + b.getOffsetZ(i);
					float x0 = Math.max(0.02F, cx - r);
					float z0 = Math.max(0.02F, cz - r);
					float x1 = Math.min(0.98F, cx + r);
					float z1 = Math.min(0.98F, cz + r);
					AxisAlignedBB box = AxisAlignedBB.getBoundingBox(x + x0, y, z + z0, x + x1, y + h, z + z1);
					if(mask != null && mask.intersectsWith(box)) {
						list.add(box);
					}
				}
				setBlockBoundsBasedOnState(world, x, y, z);
				return;
			}
		}
		super.addCollisionBoxesToList(world, x, y, z, mask, list, entity);
	}

	@Override
	public void setBlockBoundsBasedOnState(IBlockAccess world, int x, int y, int z) {
		TileEntity te = world.getTileEntity(x, y, z);
		if(te instanceof TileEntityDisplayBottle) {
			TileEntityDisplayBottle b = (TileEntityDisplayBottle) te;
			int n = b.getCount();
			if(n > 0) {
				float minX = 1.0F, minZ = 1.0F, maxX = 0.0F, maxZ = 0.0F;
				float maxH = NORMAL_HEIGHT;
				for(int i = 0; i < n; i++) {
					boolean big = b.isBigSmokeAt(i);
					float r = big ? BIG_SMOKE_RADIUS : NORMAL_RADIUS;
					if(big && BIG_SMOKE_HEIGHT > maxH) maxH = BIG_SMOKE_HEIGHT;
					float cx = 0.5F + b.getOffsetX(i);
					float cz = 0.5F + b.getOffsetZ(i);
					if(cx - r < minX) minX = cx - r;
					if(cz - r < minZ) minZ = cz - r;
					if(cx + r > maxX) maxX = cx + r;
					if(cz + r > maxZ) maxZ = cz + r;
				}
				setBlockBounds(Math.max(0.02F, minX), 0.0F, Math.max(0.02F, minZ),
						Math.min(0.98F, maxX), maxH, Math.min(0.98F, maxZ));
				return;
			}
		}
		setBlockBounds(0.31F, 0.0F, 0.31F, 0.69F, NORMAL_HEIGHT, 0.69F);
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

		// 手持纸右键桌面酒瓶：将最近的一瓶有标成品酒裹成无标盲盒瓶（不误触发取瓶）
		if(held != null && held.getItem() == Items.paper) {
			if(bottleTe.tryBlindBottleNear(hitX, hitZ)) {
				if(!player.capabilities.isCreativeMode) {
					held.stackSize--;
					if(held.stackSize <= 0) player.destroyCurrentEquippedItem();
					player.inventory.markDirty();
					player.inventoryContainer.detectAndSendChanges();
				}
				world.playSoundEffect(x + 0.5D, y + 0.35D, z + 0.5D,
						Block.soundTypeCloth.getStepResourcePath(), 0.75F, 1.15F);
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
	public boolean hasComparatorInputOverride() {
		return true;
	}

	@Override
	public int getComparatorInputOverride(World world, int x, int y, int z, int side) {
		TileEntity te = world.getTileEntity(x, y, z);
		if(te instanceof TileEntityDisplayBottle) {
			return Math.min(15, ((TileEntityDisplayBottle) te).getCount() * 3);
		}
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
