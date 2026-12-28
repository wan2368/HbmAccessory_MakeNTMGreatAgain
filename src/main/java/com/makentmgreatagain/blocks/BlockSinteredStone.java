package com.makentmgreatagain.blocks;

import java.util.Random;

import com.makentmgreatagain.MakeNTMGreatAgain;
import com.makentmgreatagain.ModCreativeTabs;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import net.minecraft.block.Block;
import net.minecraft.block.material.Material;
import net.minecraft.client.renderer.texture.IIconRegister;
import net.minecraft.util.IIcon;
import net.minecraft.world.IBlockAccess;
import net.minecraft.world.World;

/**
 * 烧结石（相控阵激光采矿机竖井护壁方块）。
 *
 * <p>利用 metadata 0..3 表示余热冷却阶段（无需 TileEntity，服务端零常驻 tick 开销）：</p>
 * <ul>
 *   <li>{@code meta = 3}：刚烧结炽热态（熔岩黄橙脉络，光照 12）</li>
 *   <li>{@code meta = 2}：高温暗红余热态（光照 7）</li>
 *   <li>{@code meta = 1}：微温残烬态（光照 3）</li>
 *   <li>{@code meta = 0}：完全冷却的致密深暗烧结石（光照 0，不再调度更新）</li>
 * </ul>
 */
public class BlockSinteredStone extends Block {

	@SideOnly(Side.CLIENT)
	private IIcon[] icons;

	public BlockSinteredStone() {
		super(Material.rock);
		this.setHardness(3.5F);
		this.setResistance(30.0F);
		this.setStepSound(soundTypeStone);
		this.setHarvestLevel("pickaxe", 1);
		this.setCreativeTab(ModCreativeTabs.TAB_BLOCKS);
		this.setTickRandomly(true);
	}

	/** 放置一块刚烧结完成的炽热烧结石（meta = 3），自动安排分阶段冷却。 */
	public static void placeHot(World world, int x, int y, int z, Block sinteredBlock) {
		if(world == null || sinteredBlock == null) return;
		world.setBlock(x, y, z, sinteredBlock, 3, 3);
		world.scheduleBlockUpdate(x, y, z, sinteredBlock, 22 + world.rand.nextInt(10));
	}

	@Override
	public int getLightValue(IBlockAccess world, int x, int y, int z) {
		int meta = world.getBlockMetadata(x, y, z) & 3;
		switch(meta) {
		case 3: return 12;
		case 2: return 7;
		case 1: return 3;
		default: return 0;
		}
	}

	@Override
	public void updateTick(World world, int x, int y, int z, Random rand) {
		if(world.isRemote) return;
		int meta = world.getBlockMetadata(x, y, z) & 3;
		if(meta > 0) {
			int next = meta - 1;
			world.setBlockMetadataWithNotify(x, y, z, next, 3);
			if(next > 0) {
				int delay = (next == 2) ? (30 + rand.nextInt(14)) : (40 + rand.nextInt(20));
				world.scheduleBlockUpdate(x, y, z, this, delay);
			}
		}
	}

	@Override
	public int damageDropped(int meta) {
		return 0;
	}

	@Override
	@SideOnly(Side.CLIENT)
	public void registerBlockIcons(IIconRegister reg) {
		this.icons = new IIcon[4];
		for(int i = 0; i < 4; i++) {
			this.icons[i] = reg.registerIcon(MakeNTMGreatAgain.MODID + ":sintered_stone_" + i);
		}
		this.blockIcon = this.icons[0];
	}

	@Override
	@SideOnly(Side.CLIENT)
	public IIcon getIcon(int side, int meta) {
		if(this.icons == null) return this.blockIcon;
		return this.icons[meta & 3];
	}

	@Override
	@SideOnly(Side.CLIENT)
	public void randomDisplayTick(World world, int x, int y, int z, Random rand) {
		int meta = world.getBlockMetadata(x, y, z) & 3;
		if(meta >= 2 && rand.nextInt(meta == 3 ? 2 : 5) == 0) {
			double px = x + rand.nextDouble();
			double py = y + 0.1D + rand.nextDouble() * 0.8D;
			double pz = z + rand.nextDouble();
			world.spawnParticle("smoke", px, py, pz, 0.0D, 0.025D, 0.0D);
			if(meta == 3 && rand.nextInt(3) == 0) {
				world.spawnParticle("flame", px, py, pz, 0.0D, 0.015D, 0.0D);
			}
		}
	}
}
