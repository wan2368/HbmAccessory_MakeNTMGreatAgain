package com.makentmgreatagain.europa;

import java.util.ArrayList;
import java.util.Random;

import com.makentmgreatagain.MakeNTMGreatAgain;
import com.makentmgreatagain.ModCreativeTabs;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import net.minecraft.block.BlockContainer;
import net.minecraft.block.material.Material;
import net.minecraft.client.renderer.texture.IIconRegister;
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.IIcon;
import net.minecraft.world.Explosion;
import net.minecraft.world.IBlockAccess;
import net.minecraft.world.World;

/**
 * 火山玄武岩热液喷口方块：
 * <ul>
 *   <li>原生生成于欧罗巴复式火山中心与火山口喷气带，模型与 HBM 玄武岩无缝衔接；</li>
 *   <li>由 {@link TileEntityHydrothermalVent} 驱动，每隔 8 秒向上喷出 15 格高温射流，对接触生物造成 4 滴血/秒无视护甲直接伤害；</li>
 *   <li>不可破坏、不可推动、无任何掉落物且无法通过任何方式获取，仅在创造模式标签栏中展示。</li>
 * </ul>
 */
public class BlockHydrothermalVent extends BlockContainer {

	/** 由 ClientProxy 注册 ISBRH 时赋值的方块渲染 ID。 */
	public static int renderID = -1;

	public static final int PART_THROAT = 0;
	public static final int PART_BASALT = 1;

	@SideOnly(Side.CLIENT)
	private IIcon topIcon;
	@SideOnly(Side.CLIENT)
	private IIcon sideIcon;
	// 切勿标注 @SideOnly(Side.CLIENT)：字段内联初始化会编入构造函数，专用服务端裁剪字段后会抛 NoSuchFieldError
	private int renderPart = PART_THROAT;

	public BlockHydrothermalVent() {
		super(Material.rock);
		setBlockName("hydrothermal_vent");
		setBlockUnbreakable();
		setResistance(6000000.0F);
		setLightLevel(0.45F);
		setStepSound(soundTypeStone);
		setCreativeTab(ModCreativeTabs.TAB_BLOCKS);
		setBlockBounds(0.0F, 0.0F, 0.0F, 1.0F, 1.0F, 1.0F);
	}

	@Override
	public TileEntity createNewTileEntity(World world, int meta) {
		return new TileEntityHydrothermalVent();
	}

	@Override
	public float getBlockHardness(World world, int x, int y, int z) {
		return -1.0F;
	}

	@Override
	public float getPlayerRelativeBlockHardness(EntityPlayer player, World world, int x, int y, int z) {
		return 0.0F;
	}

	@Override
	public boolean canEntityDestroy(IBlockAccess world, int x, int y, int z, Entity entity) {
		return false;
	}

	@Override
	public int getMobilityFlag() {
		return 2;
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
	public int quantityDropped(int meta, int fortune, Random rand) {
		return 0;
	}

	@Override
	public ArrayList<ItemStack> getDrops(World world, int x, int y, int z, int meta, int fortune) {
		return new ArrayList<ItemStack>();
	}

	@Override
	public boolean canSilkHarvest(World world, EntityPlayer player, int x, int y, int z, int metadata) {
		return false;
	}

	@Override
	protected boolean canSilkHarvest() {
		return false;
	}

	@Override
	protected ItemStack createStackedBlock(int meta) {
		return null;
	}

	@Override
	public void dropBlockAsItemWithChance(World world, int x, int y, int z, int meta, float chance, int fortune) {
		// 无任何掉落物
	}

	@Override
	public boolean canDropFromExplosion(Explosion explosion) {
		return false;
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
	public int getRenderType() {
		return renderID >= 0 ? renderID : 0;
	}

	@SideOnly(Side.CLIENT)
	public void setRenderPart(int part) {
		this.renderPart = part;
	}

	@SideOnly(Side.CLIENT)
	public IIcon getVentSideIcon() {
		return sideIcon;
	}

	@SideOnly(Side.CLIENT)
	public IIcon getVentThroatIcon() {
		return topIcon;
	}

	@SideOnly(Side.CLIENT)
	public IIcon getBasaltRimIcon() {
		if(com.hbm.blocks.ModBlocks.basalt != null) {
			IIcon icon = com.hbm.blocks.ModBlocks.basalt.getIcon(1, 0);
			if(icon != null) return icon;
		}
		return sideIcon;
	}

	@Override
	@SideOnly(Side.CLIENT)
	public void registerBlockIcons(IIconRegister reg) {
		topIcon = reg.registerIcon(MakeNTMGreatAgain.MODID + ":hydrothermal_vent_top");
		sideIcon = reg.registerIcon(MakeNTMGreatAgain.MODID + ":hydrothermal_vent_side");
	}

	@Override
	@SideOnly(Side.CLIENT)
	public IIcon getIcon(int side, int meta) {
		if(side == 1) {
			return (renderPart == PART_BASALT) ? getBasaltRimIcon() : topIcon;
		}
		if(side == 0) {
			return getBasaltRimIcon();
		}
		return sideIcon;
	}

	@Override
	@SideOnly(Side.CLIENT)
	public void randomDisplayTick(World world, int x, int y, int z, Random rand) {
		if(rand.nextInt(3) == 0) {
			double px = x + 0.3D + rand.nextDouble() * 0.4D;
			double py = y + 1.05D;
			double pz = z + 0.3D + rand.nextDouble() * 0.4D;
			world.spawnParticle("largesmoke", px, py, pz, 0.0D, 0.08D, 0.0D);
		}
	}
}
