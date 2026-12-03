package com.makentmgreatagain.blocks;

import java.util.ArrayList;
import java.util.List;

import com.hbm.blocks.ILookOverlay;
import com.hbm.blocks.ITooltipProvider;
import com.hbm.util.BobMathUtil;
import com.hbm.util.i18n.I18nUtil;
import com.makentmgreatagain.MakeNTMGreatAgain;
import com.makentmgreatagain.init.ModBlocks;
import com.makentmgreatagain.tileentity.TileEntityElectricFencePost;

import api.hbm.block.IToolable;
import api.hbm.energymk2.IEnergyConnectorBlock;
import cpw.mods.fml.client.registry.RenderingRegistry;
import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import net.minecraft.block.Block;
import net.minecraft.block.BlockContainer;
import net.minecraft.block.material.Material;
import net.minecraft.client.renderer.texture.IIconRegister;
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemStack;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.ChatComponentTranslation;
import net.minecraft.util.IIcon;
import net.minecraft.world.IBlockAccess;
import net.minecraft.world.World;
import net.minecraftforge.client.event.RenderGameOverlayEvent.Pre;
import net.minecraftforge.common.util.ForgeDirection;

/**
 * 高压电网供电柱（端点/转角接线柱）：
 * <ul>
 *   <li>外形贴合 HBM 8×8 接线柱比例（6×16×6 钢柱 + 8×2×8 底座），可自由向上堆叠任意高度；</li>
 *   <li>底部（{@link ForgeDirection#DOWN}）直接接入 HBM 电力电缆；</li>
 *   <li>准星悬停显示电量；使用螺丝刀可切换 1~10 级电力档位并自动联动同网全部供电柱。</li>
 * </ul>
 */
public class BlockElectricFencePost extends BlockContainer implements IEnergyConnectorBlock, ILookOverlay, IToolable, ITooltipProvider {

	public static int renderID = RenderingRegistry.getNextAvailableRenderId();

	@SideOnly(Side.CLIENT) public IIcon iconSideOn;
	@SideOnly(Side.CLIENT) public IIcon iconTop;
	@SideOnly(Side.CLIENT) public IIcon iconBottom;

	public BlockElectricFencePost() {
		super(Material.iron);
		setHardness(6.0F);
		setResistance(20.0F);
		setStepSound(soundTypeMetal);
		setBlockBounds(0.3125F, 0.0F, 0.3125F, 0.6875F, 1.0F, 0.6875F);
	}

	@Override
	public TileEntity createNewTileEntity(World world, int meta) {
		return new TileEntityElectricFencePost();
	}

	@Override
	public int getRenderType() {
		return renderID;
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
	public int damageDropped(int meta) {
		return 0;
	}

	@Override
	@SideOnly(Side.CLIENT)
	public void registerBlockIcons(IIconRegister reg) {
		this.blockIcon = reg.registerIcon(MakeNTMGreatAgain.MODID + ":electric_fence_post_side");
		this.iconSideOn = reg.registerIcon(MakeNTMGreatAgain.MODID + ":electric_fence_post_side_on");
		this.iconTop = reg.registerIcon(MakeNTMGreatAgain.MODID + ":electric_fence_post_top");
		this.iconBottom = reg.registerIcon(MakeNTMGreatAgain.MODID + ":electric_fence_post_bottom");
	}

	@Override
	@SideOnly(Side.CLIENT)
	public IIcon getIcon(int side, int meta) {
		if(side == 1) return this.iconTop;
		if(side == 0) return this.iconBottom;
		return (meta & 1) != 0 ? this.iconSideOn : this.blockIcon;
	}

	/** 仅顶部和底部可接入 HBM 电力电缆，水平四面不与线缆互动 */
	@Override
	public boolean canConnect(IBlockAccess world, int x, int y, int z, ForgeDirection dir) {
		return dir == ForgeDirection.DOWN || dir == ForgeDirection.UP;
	}

	@Override
	@SuppressWarnings("rawtypes")
	public void addInformation(ItemStack stack, EntityPlayer player, List list, boolean ext) {
		this.addStandardInfo(stack, player, list, ext);
	}

	@Override
	@cpw.mods.fml.relauncher.SideOnly(cpw.mods.fml.relauncher.Side.CLIENT)
	public void printHook(Pre event, World world, int x, int y, int z) {
		TileEntity te = world.getTileEntity(x, y, z);
		if(!(te instanceof TileEntityElectricFencePost)) return;
		TileEntityElectricFencePost post = (TileEntityElectricFencePost) te;

		List<String> text = new ArrayList<String>();
		text.add(BobMathUtil.getShortNumber(post.getPower()) + " / " + BobMathUtil.getShortNumber(post.getMaxPower()) + " HE");

		ILookOverlay.printGeneric(event, I18nUtil.resolveKey(getUnlocalizedName() + ".name"), 0xffff00, 0x404000, text);
	}

	@Override
	public boolean onScrew(World world, EntityPlayer player, int x, int y, int z, int side, float fX, float fY, float fZ, ToolType tool) {
		if(tool != ToolType.SCREWDRIVER) return false;
		if(world.isRemote) return true;

		TileEntity te = world.getTileEntity(x, y, z);
		if(!(te instanceof TileEntityElectricFencePost)) return false;

		TileEntityElectricFencePost post = (TileEntityElectricFencePost) te;
		int cur = post.getPowerLevel();
		int next;
		if(player.isSneaking()) {
			next = (cur <= TileEntityElectricFencePost.MIN_LEVEL) ? TileEntityElectricFencePost.MAX_LEVEL : (cur - 1);
		} else {
			next = (cur >= TileEntityElectricFencePost.MAX_LEVEL) ? TileEntityElectricFencePost.MIN_LEVEL : (cur + 1);
		}

		int synced = post.propagatePowerLevel(next);
		world.playSoundEffect(x + 0.5D, y + 0.5D, z + 0.5D, "random.click", 0.5F, 0.8F + next * 0.06F);
		player.addChatComponentMessage(new ChatComponentTranslation(
			"mnga.electric_fence.level_changed",
			Integer.valueOf(next),
			BobMathUtil.getShortNumber(TileEntityElectricFencePost.getStandbyCost(next)),
			Integer.valueOf((int) TileEntityElectricFencePost.getDirectDamage(next)),
			Integer.valueOf(synced)));
		return true;
	}

	@Override
	public void onBlockAdded(World world, int x, int y, int z) {
		super.onBlockAdded(world, x, y, z);
		if(!world.isRemote) {
			TileEntity te = world.getTileEntity(x, y, z);
			if(te instanceof TileEntityElectricFencePost) {
				((TileEntityElectricFencePost) te).syncLevelFromNetwork();
			}
			TileEntityElectricFencePost.notifyNetworkDirty(world, x, y, z);
		}
	}

	@Override
	public void onEntityWalking(World world, int x, int y, int z, Entity entity) {
		if(world.isRemote) return;
		if(world.getBlockMetadata(x, y, z) > 0) {
			BlockElectricFence.instantEliminate(entity);
		}
	}

	@Override
	public void breakBlock(World world, int x, int y, int z, Block block, int meta) {
		if(!world.isRemote) {
			TileEntity te = world.getTileEntity(x, y, z);
			if(te instanceof TileEntityElectricFencePost) {
				((TileEntityElectricFencePost) te).deenergizeOwned();
			}
		}
		super.breakBlock(world, x, y, z, block, meta);
	}

	public boolean isStackedOnPost(IBlockAccess world, int x, int y, int z) {
		return world.getBlock(x, y - 1, z) == ModBlocks.electric_fence_post;
	}
}
