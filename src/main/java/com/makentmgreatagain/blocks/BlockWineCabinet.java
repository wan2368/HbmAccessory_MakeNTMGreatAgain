package com.makentmgreatagain.blocks;

import java.util.List;

import com.hbm.blocks.ITooltipProvider;
import com.makentmgreatagain.ModCreativeTabs;
import com.makentmgreatagain.items.ItemIndustrialBottle;
import com.makentmgreatagain.tileentity.TileEntityWineCabinet;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import net.minecraft.block.Block;
import net.minecraft.block.BlockContainer;
import net.minecraft.block.material.Material;
import net.minecraft.client.renderer.texture.IIconRegister;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.item.EntityItem;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.init.Blocks;
import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.EnumChatFormatting;
import net.minecraft.util.IIcon;
import net.minecraft.util.MathHelper;
import net.minecraft.util.StatCollector;
import net.minecraft.world.IBlockAccess;
import net.minecraft.world.World;

/**
 * 藏酒柜方块（直接复用原版 6 种木板材质：橡木/云杉/白桦/丛林/金合欢/深色橡木）：
 * <ul>
 *   <li>单格可放 2 瓶酒，左右上下四个面（不含正面与背面）同朝向自动无缝连接成整面酒架墙；</li>
 *   <li>纯储藏展示，绝不进行自然陈酿或发酵。</li>
 * </ul>
 */
public class BlockWineCabinet extends BlockContainer implements ITooltipProvider {

	public enum WoodType {
		OAK("oak", 0),
		SPRUCE("spruce", 1),
		BIRCH("birch", 2),
		JUNGLE("jungle", 3),
		ACACIA("acacia", 4),
		DARK_OAK("dark_oak", 5);

		public final String id;
		public final int plankMeta;

		WoodType(String id, int plankMeta) {
			this.id = id;
			this.plankMeta = plankMeta;
		}
	}

	public final WoodType woodType;

	public BlockWineCabinet(WoodType woodType) {
		super(Material.wood);
		this.woodType = woodType;
		setHardness(2.0F);
		setResistance(5.0F);
		setStepSound(soundTypeWood);
		setCreativeTab(ModCreativeTabs.TAB_BREW);
		setBlockBounds(0.0F, 0.0F, 0.0F, 1.0F, 1.0F, 1.0F);
	}

	@Override
	public TileEntity createNewTileEntity(World world, int meta) {
		return new TileEntityWineCabinet();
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
	public int getLightValue(IBlockAccess world, int x, int y, int z) {
		TileEntity te = world.getTileEntity(x, y, z);
		if(te instanceof TileEntityWineCabinet) {
			int glow = ((TileEntityWineCabinet) te).getCherenkovCount();
			if(glow > 0) return Math.min(10, 3 + glow * 2);
		}
		return 0;
	}

	@Override
	@SideOnly(Side.CLIENT)
	public void registerBlockIcons(IIconRegister reg) {
		// 直接复用原版木板贴图
	}

	@Override
	@SideOnly(Side.CLIENT)
	public IIcon getIcon(int side, int meta) {
		return Blocks.planks.getIcon(side, woodType.plankMeta);
	}

	@Override
	public void onBlockPlacedBy(World world, int x, int y, int z, EntityLivingBase placer, ItemStack stack) {
		int dir = MathHelper.floor_double(placer.rotationYaw * 4.0F / 360.0F + 0.5D) & 3;
		int meta;
		switch(dir) {
		case 0: meta = 2; break; // 玩家面南 -> 柜口朝北 (-Z)
		case 1: meta = 5; break; // 玩家面西 -> 柜口朝东 (+X)
		case 2: meta = 3; break; // 玩家面北 -> 柜口朝南 (+Z)
		default: meta = 4; break; // 玩家面东 -> 柜口朝西 (-X)
		}
		world.setBlockMetadataWithNotify(x, y, z, meta, 3);
	}

	@Override
	public boolean onBlockActivated(World world, int x, int y, int z, EntityPlayer player,
			int side, float hitX, float hitY, float hitZ) {
		if(world.isRemote) return true;
		if(player == null) return false;
		TileEntity t = world.getTileEntity(x, y, z);
		if(!(t instanceof TileEntityWineCabinet)) return false;
		TileEntityWineCabinet te = (TileEntityWineCabinet) t;

		int meta = world.getBlockMetadata(x, y, z);
		int clickedSlot = computeClickedSlot(meta, hitX, hitZ);
		ItemStack held = player.getCurrentEquippedItem();

		// 1. 手持酒瓶（空瓶或成品酒瓶）→ 放入藏酒柜（不陈酿）
		if(held != null && held.getItem() instanceof ItemIndustrialBottle) {
			if(te.tryInsertBottle(clickedSlot, held)) {
				if(!player.capabilities.isCreativeMode) {
					held.stackSize--;
					if(held.stackSize <= 0) player.destroyCurrentEquippedItem();
					player.inventory.markDirty();
					player.inventoryContainer.detectAndSendChanges();
				}
				world.playSoundEffect(x + 0.5D, y + 0.5D, z + 0.5D,
						Block.soundTypeGlass.getStepResourcePath(), 0.65F, 1.12F);
				return true;
			}
			return false;
		}

		// 2. 手持纸 → 给点击一侧的成品酒包纸隐藏
		if(held != null && held.getItem() == Items.paper) {
			if(te.tryBlindBottle(clickedSlot)) {
				if(!player.capabilities.isCreativeMode) {
					held.stackSize--;
					if(held.stackSize <= 0) player.destroyCurrentEquippedItem();
					player.inventory.markDirty();
					player.inventoryContainer.detectAndSendChanges();
				}
				world.playSoundEffect(x + 0.5D, y + 0.5D, z + 0.5D,
						Block.soundTypeCloth.getStepResourcePath(), 0.75F, 1.15F);
				return true;
			}
			return false;
		}

		// 3. 空手或持其他物品右键 → 取出点击一侧的酒瓶
		ItemStack popped = te.popBottle(clickedSlot);
		if(popped != null) {
			int curSlot = player.inventory.currentItem;
			if(curSlot >= 0 && curSlot < 9 && player.inventory.getStackInSlot(curSlot) == null) {
				player.inventory.setInventorySlotContents(curSlot, popped);
			} else if(!player.inventory.addItemStackToInventory(popped)) {
				world.spawnEntityInWorld(new EntityItem(world, x + 0.5D, y + 0.5D, z + 0.5D, popped));
			}
			player.inventory.markDirty();
			player.inventoryContainer.detectAndSendChanges();
			world.playSoundEffect(x + 0.5D, y + 0.5D, z + 0.5D,
					Block.soundTypeGlass.getStepResourcePath(), 0.6F, 1.25F);
			return true;
		}
		return false;
	}

	/** 根据朝向计算右键点击的是左槽(0)还是右槽(1)，与 RenderWineCabinet 局部坐标完全一致。 */
	private static int computeClickedSlot(int meta, float hitX, float hitZ) {
		switch(meta) {
		case 2: return hitX >= 0.5F ? 0 : 1; // 柜口朝北(-Z): 本地左(-X旋转180°)为 +X
		case 5: return hitZ >= 0.5F ? 0 : 1; // 柜口朝东(+X): 本地左(-X旋转+90°)为 +Z
		case 4: return hitZ < 0.5F ? 0 : 1;  // 柜口朝西(-X): 本地左(-X旋转-90°)为 -Z
		default: return hitX < 0.5F ? 0 : 1; // 柜口朝南(+Z): 本地左为 -X
		}
	}

	@Override
	public void breakBlock(World world, int x, int y, int z, Block block, int meta) {
		if(!world.isRemote) {
			TileEntity t = world.getTileEntity(x, y, z);
			if(t instanceof TileEntityWineCabinet) {
				List<ItemStack> drops = ((TileEntityWineCabinet) t).extractAllForBreak();
				for(int i = 0; i < drops.size(); i++) {
					world.spawnEntityInWorld(new EntityItem(world, x + 0.5D, y + 0.5D, z + 0.5D, drops.get(i)));
				}
			}
		}
		super.breakBlock(world, x, y, z, block, meta);
	}

	@Override
	public boolean hasComparatorInputOverride() {
		return true;
	}

	@Override
	public int getComparatorInputOverride(World world, int x, int y, int z, int side) {
		TileEntity t = world.getTileEntity(x, y, z);
		if(t instanceof TileEntityWineCabinet) {
			int n = ((TileEntityWineCabinet) t).getBottleCount();
			return n <= 0 ? 0 : (n == 1 ? 7 : 15);
		}
		return 0;
	}

	@Override
	@SideOnly(Side.CLIENT)
	@SuppressWarnings({ "rawtypes", "unchecked" })
	public void addInformation(ItemStack stack, EntityPlayer player, List list, boolean ext) {
		list.add(EnumChatFormatting.GRAY + StatCollector.translateToLocal("mnga.wine_cabinet.tip"));
	}
}
