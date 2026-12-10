package com.makentmgreatagain.blocks;

import java.util.List;
import java.util.Random;

import com.hbm.blocks.ITooltipProvider;
import com.makentmgreatagain.ModCreativeTabs;
import com.makentmgreatagain.init.ModItems;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import net.minecraft.block.Block;
import net.minecraft.block.material.Material;
import net.minecraft.client.renderer.texture.IIconRegister;
import net.minecraft.entity.item.EntityItem;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.potion.Potion;
import net.minecraft.potion.PotionEffect;
import net.minecraft.util.AxisAlignedBB;
import net.minecraft.util.ChatComponentTranslation;
import net.minecraft.util.EnumChatFormatting;
import net.minecraft.util.IIcon;
import net.minecraft.util.StatCollector;
import net.minecraft.world.IBlockAccess;
import net.minecraft.world.World;
import net.minecraft.world.WorldServer;

/**
 * 一次性核加热自热火锅：
 * <ul>
 *   <li>右键放置在固体表面后进入 3 秒核自热阶段（metadata 0 -> 1 -> 2，持续冒热气并发出轻微盖革咔哒声）；</li>
 *   <li>加热完成后转为可食用状态（metadata 3..6，共 4 口，类似蛋糕支持多人联机共享）；</li>
 *   <li>每口恢复 8 点饥饿 + 高饱和 + 生命恢复 II (15s) + 防火 (60s)；吃完第 4 口返还/掉落 1 个微辐射空自热铝盒。</li>
 * </ul>
 */
public class BlockNuclearHotpot extends Block implements ITooltipProvider {

	/** metadata 0..2: 核自热中（每阶段 20 tick，总计 60 tick = 3 秒）；3..6: 就绪（剩 4..1 口）。 */
	public static final int META_READY_START = 3;
	public static final int META_MAX = 6;

	@SideOnly(Side.CLIENT)
	private IIcon iconSide;
	@SideOnly(Side.CLIENT)
	private IIcon iconBottom;
	@SideOnly(Side.CLIENT)
	private IIcon iconTopHeating;
	@SideOnly(Side.CLIENT)
	private IIcon iconTopReady;
	@SideOnly(Side.CLIENT)
	private IIcon iconTopHalf;

	public BlockNuclearHotpot() {
		super(Material.iron);
		setHardness(0.5F);
		setResistance(2.0F);
		setStepSound(soundTypeMetal);
		setCreativeTab(ModCreativeTabs.TAB_FOOD);
		setBlockBounds(0.125F, 0.0F, 0.125F, 0.875F, 0.375F, 0.875F);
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
		setBlockBounds(0.125F, 0.0F, 0.125F, 0.875F, 0.375F, 0.875F);
	}

	@Override
	public void setBlockBoundsForItemRender() {
		setBlockBounds(0.125F, 0.0F, 0.125F, 0.875F, 0.375F, 0.875F);
	}

	@Override
	public AxisAlignedBB getCollisionBoundingBoxFromPool(World world, int x, int y, int z) {
		return AxisAlignedBB.getBoundingBox(x + 0.125D, y, z + 0.125D, x + 0.875D, y + 0.375D, z + 0.875D);
	}

	@Override
	public boolean canPlaceBlockAt(World world, int x, int y, int z) {
		return super.canPlaceBlockAt(world, x, y, z) && World.doesBlockHaveSolidTopSurface(world, x, y - 1, z);
	}

	@Override
	public void onNeighborBlockChange(World world, int x, int y, int z, Block neighbor) {
		if(!World.doesBlockHaveSolidTopSurface(world, x, y - 1, z)) {
			if(!world.isRemote) {
				int meta = world.getBlockMetadata(x, y, z);
				ItemStack drop = (meta == 0) ? new ItemStack(this, 1)
						: (ModItems.hotpot_tray_empty != null ? new ItemStack(ModItems.hotpot_tray_empty, 1) : null);
				world.setBlockToAir(x, y, z);
				if(drop != null) {
					world.spawnEntityInWorld(new EntityItem(world, x + 0.5D, y + 0.3D, z + 0.5D, drop));
				}
			}
		}
	}

	@Override
	public void onBlockAdded(World world, int x, int y, int z) {
		super.onBlockAdded(world, x, y, z);
		if(!world.isRemote) {
			world.scheduleBlockUpdate(x, y, z, this, 20);
			world.playSoundEffect(x + 0.5D, y + 0.35D, z + 0.5D, "hbm:item.geiger2", 0.55F, 1.0F);
		}
	}

	@Override
	public void updateTick(World world, int x, int y, int z, Random rand) {
		if(world.isRemote) return;
		int meta = world.getBlockMetadata(x, y, z);
		if(meta < META_READY_START) {
			int next = meta + 1;
			world.setBlockMetadataWithNotify(x, y, z, next, 3);
			if(world instanceof WorldServer) {
				((WorldServer) world).func_147487_a("cloud", x + 0.5D, y + 0.45D, z + 0.5D, 8, 0.22D, 0.12D, 0.22D, 0.03D);
			}
			if(next < META_READY_START) {
				world.playSoundEffect(x + 0.5D, y + 0.35D, z + 0.5D, "hbm:item.geiger3", 0.5F, 0.95F + rand.nextFloat() * 0.2F);
				world.scheduleBlockUpdate(x, y, z, this, 20);
			} else {
				// 3 秒加热完成，发出提示音并持续散发香气热雾
				world.playSoundEffect(x + 0.5D, y + 0.35D, z + 0.5D, "random.fizz", 0.65F, 1.15F);
				world.playSoundEffect(x + 0.5D, y + 0.35D, z + 0.5D, "random.orb", 0.5F, 1.25F);
			}
		}
	}

	@Override
	public boolean onBlockActivated(World world, int x, int y, int z, EntityPlayer player,
			int side, float hitX, float hitY, float hitZ) {
		if(world.isRemote) return true;
		if(player == null) return false;

		int meta = world.getBlockMetadata(x, y, z);
		if(meta < META_READY_START) {
			player.addChatMessage(new ChatComponentTranslation("mnga.food.hotpot.heating"));
			return true;
		}

		// 即使满饥饿也允许吃热火锅享受回血/防火暖身（类似汤饮），但优先补饱食
		player.getFoodStats().addStats(8, 1.0F);
		player.addPotionEffect(new PotionEffect(Potion.regeneration.id, 20 * 15, 1));
		player.addPotionEffect(new PotionEffect(Potion.fireResistance.id, 20 * 60, 0));
		player.extinguish();
		world.playSoundAtEntity(player, "random.eat", 0.8F, 0.95F + world.rand.nextFloat() * 0.2F);
		if(world instanceof WorldServer) {
			((WorldServer) world).func_147487_a("cloud", x + 0.5D, y + 0.42D, z + 0.5D, 5, 0.18D, 0.1D, 0.18D, 0.02D);
		}

		if(meta >= META_MAX) {
			world.setBlockToAir(x, y, z);
			if(ModItems.hotpot_tray_empty != null) {
				ItemStack tray = new ItemStack(ModItems.hotpot_tray_empty, 1);
				if(!player.inventory.addItemStackToInventory(tray)) {
					world.spawnEntityInWorld(new EntityItem(world, x + 0.5D, y + 0.3D, z + 0.5D, tray));
				} else {
					player.inventory.markDirty();
					player.inventoryContainer.detectAndSendChanges();
				}
			}
		} else {
			world.setBlockMetadataWithNotify(x, y, z, meta + 1, 3);
		}
		return true;
	}

	@Override
	public Item getItemDropped(int meta, Random rand, int fortune) {
		// 尚未加热完成前打掉仍可回收未开封火锅；加热后或吃过则掉落微辐射空铝盒
		if(meta == 0) return Item.getItemFromBlock(this);
		return ModItems.hotpot_tray_empty;
	}

	@Override
	public int quantityDropped(Random rand) {
		return 1;
	}

	@Override
	@SideOnly(Side.CLIENT)
	public void randomDisplayTick(World world, int x, int y, int z, Random rand) {
		int meta = world.getBlockMetadata(x, y, z);
		double px = x + 0.28D + rand.nextDouble() * 0.44D;
		double py = y + 0.40D;
		double pz = z + 0.28D + rand.nextDouble() * 0.44D;
		if(meta < META_READY_START) {
			world.spawnParticle("cloud", px, py, pz, 0.0D, 0.05D, 0.0D);
			if(rand.nextInt(2) == 0) {
				world.spawnParticle("happyVillager", px, y + 0.18D, pz, 0.0D, 0.02D, 0.0D);
			}
		} else if(rand.nextInt(2) == 0) {
			world.spawnParticle("smoke", px, py, pz, 0.0D, 0.03D, 0.0D);
		}
	}

	@Override
	@SideOnly(Side.CLIENT)
	public void registerBlockIcons(IIconRegister reg) {
		iconSide = reg.registerIcon("makentmgreatagain:nuclear_hotpot_side");
		iconBottom = reg.registerIcon("makentmgreatagain:nuclear_hotpot_bottom");
		iconTopHeating = reg.registerIcon("makentmgreatagain:nuclear_hotpot_top_heating");
		iconTopReady = reg.registerIcon("makentmgreatagain:nuclear_hotpot_top_ready");
		iconTopHalf = reg.registerIcon("makentmgreatagain:nuclear_hotpot_top_half");
	}

	@Override
	@SideOnly(Side.CLIENT)
	public IIcon getIcon(int side, int meta) {
		if(side == 0) return iconBottom;
		if(side == 1) {
			if(meta < META_READY_START) return iconTopHeating;
			if(meta >= META_READY_START + 2) return iconTopHalf;
			return iconTopReady;
		}
		return iconSide;
	}

	@Override
	@SideOnly(Side.CLIENT)
	@SuppressWarnings("rawtypes")
	public void addInformation(ItemStack stack, EntityPlayer player, List list, boolean ext) {
	}
}
