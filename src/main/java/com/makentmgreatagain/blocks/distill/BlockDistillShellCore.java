package com.makentmgreatagain.blocks.distill;

import java.util.Random;

import com.makentmgreatagain.init.ModBlocks;
import com.makentmgreatagain.tileentity.TileEntityDistillShell;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import net.minecraft.block.Block;
import net.minecraft.block.BlockContainer;
import net.minecraft.block.material.Material;
import net.minecraft.client.renderer.texture.IIconRegister;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.IIcon;
import net.minecraft.util.MovingObjectPosition;
import net.minecraft.world.Explosion;
import net.minecraft.world.World;

/**
 * 模块化精馏塔成型后的内部核心占位块（meta 0..5 对应 6 种内部构件）：
 * 保留真实内部构件贴图，使玩家透过观察窗清晰看到塔内再沸器、泡罩塔盘、铜网填料、铅炭滤芯、冷凝器与真空泵；
 * 同时与外壳共用 {@link TileEntityDistillShell}，破坏任意一格均可无损拆解整塔。
 */
public class BlockDistillShellCore extends BlockContainer {

	/** 客户端注册的 3D 内部构件 ISBRH 渲染器 ID（专用服务端保持 0）。 */
	public static int RENDER_ID = 0;

	@SideOnly(Side.CLIENT) public static IIcon texSteelLight;
	@SideOnly(Side.CLIENT) public static IIcon texSteelBase;
	@SideOnly(Side.CLIENT) public static IIcon texSteelDark;
	@SideOnly(Side.CLIENT) public static IIcon texCopper;
	@SideOnly(Side.CLIENT) public static IIcon texCopperCoil;
	@SideOnly(Side.CLIENT) public static IIcon texCopperMesh;
	@SideOnly(Side.CLIENT) public static IIcon texLead;
	@SideOnly(Side.CLIENT) public static IIcon texLeadFilter;
	@SideOnly(Side.CLIENT) public static IIcon texCondCyan;
	@SideOnly(Side.CLIENT) public static IIcon texCondTube;
	@SideOnly(Side.CLIENT) public static IIcon texTrayDeck;
	@SideOnly(Side.CLIENT) public static IIcon texVacFace;

	@SideOnly(Side.CLIENT) private IIcon[] sideIcons;
	@SideOnly(Side.CLIENT) private IIcon[] topIcons;

	public BlockDistillShellCore() {
		super(Material.iron);
		this.setHardness(12.0F);
		this.setResistance(15.0F);
		this.setLightOpacity(0);
		this.setBlockTextureName("makentmgreatagain:distill_tray");
	}

	@Override
	public int getRenderType() {
		return RENDER_ID;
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
	public boolean shouldSideBeRendered(net.minecraft.world.IBlockAccess world, int x, int y, int z, int side) {
		return true;
	}

	@Override
	public TileEntity createNewTileEntity(World world, int meta) {
		return new TileEntityDistillShell();
	}

	@Override
	@SideOnly(Side.CLIENT)
	public void registerBlockIcons(IIconRegister reg) {
		DistillCoreType[] vals = DistillCoreType.values();
		sideIcons = new IIcon[vals.length];
		topIcons = new IIcon[vals.length];
		for(int i = 0; i < vals.length; i++) {
			sideIcons[i] = reg.registerIcon("makentmgreatagain:" + vals[i].sideTexture);
			topIcons[i] = vals[i].topTexture != null
					? reg.registerIcon("makentmgreatagain:" + vals[i].topTexture)
					: sideIcons[i];
		}
		this.blockIcon = sideIcons[0];
		texSteelLight = reg.registerIcon("hbm:platemetal.light_gray");
		texSteelBase  = reg.registerIcon("hbm:platemetal.base");
		texSteelDark  = reg.registerIcon("hbm:platemetal.black");
		texCopper     = reg.registerIcon("hbm:pwr_heatex");
		texCopperCoil = reg.registerIcon("hbm:deco_red_copper");
		texCopperMesh = reg.registerIcon("makentmgreatagain:distill_packing_copper");
		texLead       = reg.registerIcon("hbm:deco_lead");
		texLeadFilter = reg.registerIcon("makentmgreatagain:distill_packing_lead");
		texCondCyan   = reg.registerIcon("hbm:platemetal.cyan");
		texCondTube   = reg.registerIcon("hbm:pwr_channel_side");
		texTrayDeck   = reg.registerIcon("makentmgreatagain:distill_tray_top");
		texVacFace    = reg.registerIcon("makentmgreatagain:distill_vacuum");
	}

	@Override
	@SideOnly(Side.CLIENT)
	public IIcon getIcon(int side, int meta) {
		int idx = (meta >= 0 && meta < sideIcons.length) ? meta : 0;
		if(side == 0 || side == 1) return topIcons[idx];
		return sideIcons[idx];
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
		return BlockDistillShell.pickOriginalBlock(world, x, y, z, ModBlocks.distill_tray);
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
