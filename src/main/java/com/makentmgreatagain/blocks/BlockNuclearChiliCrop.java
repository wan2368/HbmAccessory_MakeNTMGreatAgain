package com.makentmgreatagain.blocks;

import java.util.ArrayList;
import java.util.Random;

import com.makentmgreatagain.MakeNTMGreatAgain;
import com.makentmgreatagain.init.ModItems;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import net.minecraft.block.Block;
import net.minecraft.block.BlockCrops;
import net.minecraft.block.material.Material;
import net.minecraft.client.renderer.texture.IIconRegister;
import net.minecraft.init.Blocks;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.util.IIcon;
import net.minecraft.world.IBlockAccess;
import net.minecraft.world.World;

/**
 * 核子魔鬼椒农作物（8 生长阶段 0..7，硬核热土限定）：
 * <ul>
 *   <li>野外仅允许种植并存活于「灵魂沙」上，或「水平 4 格内存在岩浆/火源的耕地」上；</li>
 *   <li>下界或紧邻岩浆时享有额外生长加速；成熟时微发光（亮度 5）并收获 2~4 颗核子魔鬼椒；</li>
 *   <li>工业种植站内可无视热土条件稳定栽培。</li>
 * </ul>
 */
public class BlockNuclearChiliCrop extends BlockCrops {

	public static final int HEAT_SEARCH_RADIUS = 4;

	@SideOnly(Side.CLIENT)
	private IIcon[] stageIcons;

	public BlockNuclearChiliCrop() {
		super();
		this.setBlockName("crop_nuclear_chili");
		this.setBlockTextureName(MakeNTMGreatAgain.MODID + ":crop_nuclear_chili");
	}

	/** 校验 (x, y, z) 处脚下是否满足核子魔鬼椒硬核热土条件：灵魂沙，或 4 格内有岩浆/火源的耕地。 */
	public static boolean isHotSoilValid(World world, int x, int y, int z) {
		if(world == null || y <= 0 || y >= 255) return false;
		Block soil = world.getBlock(x, y - 1, z);
		if(soil == Blocks.soul_sand) {
			return true;
		}
		if(soil == Blocks.farmland) {
			return hasNearbyHeatSource(world, x, y, z);
		}
		return false;
	}

	/** 检查水平 4 格、竖直 ±1 格范围内是否存在岩浆或火源。 */
	public static boolean hasNearbyHeatSource(World world, int x, int y, int z) {
		for(int dy = -1; dy <= 1; dy++) {
			int cy = y + dy;
			if(cy <= 0 || cy >= 255) continue;
			for(int dx = -HEAT_SEARCH_RADIUS; dx <= HEAT_SEARCH_RADIUS; dx++) {
				for(int dz = -HEAT_SEARCH_RADIUS; dz <= HEAT_SEARCH_RADIUS; dz++) {
					int cx = x + dx;
					int cz = z + dz;
					if(!world.blockExists(cx, cy, cz)) continue;
					Block b = world.getBlock(cx, cy, cz);
					if(b == Blocks.fire || (b != null && b.getMaterial() == Material.lava)) {
						return true;
					}
				}
			}
		}
		return false;
	}

	@Override
	protected boolean canPlaceBlockOn(Block block) {
		return block == Blocks.farmland || block == Blocks.soul_sand;
	}

	@Override
	public boolean canBlockStay(World world, int x, int y, int z) {
		if(world == null || y <= 0) return false;
		if(!isHotSoilValid(world, x, y, z)) return false;
		if(world.provider != null && world.provider.isHellWorld) return true;
		return world.getFullBlockLightValue(x, y, z) >= 6 || world.canBlockSeeTheSky(x, y, z);
	}

	@Override
	public void updateTick(World world, int x, int y, int z, Random rand) {
		this.checkAndDropBlock(world, x, y, z);
		if(world.getBlock(x, y, z) != this) return;

		int meta = world.getBlockMetadata(x, y, z);
		if(meta >= 7) return;

		boolean inNether = world.provider != null && world.provider.isHellWorld;
		if(inNether || world.getBlockLightValue(x, y + 1, z) >= 6) {
			// 下界或岩浆供热下生长更快
			int chance = inNether ? 5 : (hasNearbyHeatSource(world, x, y, z) ? 6 : 9);
			if(rand.nextInt(chance) == 0) {
				world.setBlockMetadataWithNotify(x, y, z, meta + 1, 2);
			}
		}
	}

	@Override
	public int getLightValue(IBlockAccess world, int x, int y, int z) {
		if(world == null) return 0;
		int meta = world.getBlockMetadata(x, y, z);
		if(meta >= 7) return 5;
		if(meta >= 4) return 2;
		return 0;
	}

	@Override
	protected Item func_149866_i() {
		return ModItems.nuclear_chili;
	}

	@Override
	protected Item func_149865_P() {
		return ModItems.nuclear_chili;
	}

	@Override
	public ArrayList<ItemStack> getDrops(World world, int x, int y, int z, int metadata, int fortune) {
		ArrayList<ItemStack> ret = new ArrayList<ItemStack>(1);
		if(ModItems.nuclear_chili == null) return ret;
		if(metadata >= 7) {
			int count = 2 + world.rand.nextInt(3 + Math.max(0, fortune));
			ret.add(new ItemStack(ModItems.nuclear_chili, count));
		} else {
			ret.add(new ItemStack(ModItems.nuclear_chili, 1));
		}
		return ret;
	}

	@Override
	@SideOnly(Side.CLIENT)
	public void registerBlockIcons(IIconRegister reg) {
		this.stageIcons = new IIcon[4];
		for(int i = 0; i < 4; i++) {
			this.stageIcons[i] = reg.registerIcon(MakeNTMGreatAgain.MODID + ":crop_nuclear_chili_stage_" + i);
		}
		this.blockIcon = this.stageIcons[3];
	}

	@Override
	@SideOnly(Side.CLIENT)
	public IIcon getIcon(int side, int meta) {
		if(this.stageIcons == null || this.stageIcons.length < 4) return this.blockIcon;
		if(meta < 2) return this.stageIcons[0];
		if(meta < 4) return this.stageIcons[1];
		if(meta < 7) return this.stageIcons[2];
		return this.stageIcons[3];
	}

	@Override
	@SideOnly(Side.CLIENT)
	public void randomDisplayTick(World world, int x, int y, int z, Random rand) {
		if(world.getBlockMetadata(x, y, z) >= 7 && rand.nextInt(9) == 0) {
			double px = x + 0.25D + rand.nextDouble() * 0.50D;
			double py = y + 0.35D + rand.nextDouble() * 0.35D;
			double pz = z + 0.25D + rand.nextDouble() * 0.50D;
			world.spawnParticle("flame", px, py, pz, 0.0D, 0.01D, 0.0D);
		}
	}
}
