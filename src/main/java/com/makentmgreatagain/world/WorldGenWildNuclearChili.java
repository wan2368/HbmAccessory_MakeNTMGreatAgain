package com.makentmgreatagain.world;

import java.util.Random;

import com.makentmgreatagain.init.ModBlocks;

import cpw.mods.fml.common.IWorldGenerator;
import net.minecraft.block.Block;
import net.minecraft.init.Blocks;
import net.minecraft.world.World;
import net.minecraft.world.biome.BiomeGenBase;
import net.minecraft.world.chunk.IChunkProvider;

/**
 * 野生核子魔鬼椒世界生成器：
 * <ul>
 *   <li>主世界（dim 0）：仅在干热群系（温度 &gt;= 1.2，如沙漠、热带草原、平顶山）稀少生成小簇；</li>
 *   <li>下界（dim -1）：在灵魂沙或下界岩上方空位稀少生成小簇；</li>
 *   <li>其他维度（含欧罗巴/外星）完全跳过，零污染。</li>
 * </ul>
 */
public class WorldGenWildNuclearChili implements IWorldGenerator {

	@Override
	public void generate(Random random, int chunkX, int chunkZ, World world,
			IChunkProvider chunkGenerator, IChunkProvider chunkProvider) {
		if(world == null || world.provider == null || ModBlocks.wild_nuclear_chili == null) return;
		int dim = world.provider.dimensionId;
		if(dim == 0) {
			generateOverworld(world, random, chunkX * 16, chunkZ * 16);
		} else if(dim == -1) {
			generateNether(world, random, chunkX * 16, chunkZ * 16);
		}
	}

	private static void generateOverworld(World world, Random rand, int baseX, int baseZ) {
		if(rand.nextInt(14) != 0) return;
		int cx = baseX + 4 + rand.nextInt(8);
		int cz = baseZ + 4 + rand.nextInt(8);
		BiomeGenBase biome = world.getBiomeGenForCoords(cx, cz);
		if(biome == null || biome.temperature < 1.2F) return;

		int count = 2 + rand.nextInt(4);
		for(int i = 0; i < count; i++) {
			int px = cx + rand.nextInt(5) - 2;
			int pz = cz + rand.nextInt(5) - 2;
			int py = world.getHeightValue(px, pz);
			if(py <= 2 || py >= 250) continue;
			if(!world.isAirBlock(px, py, pz)) continue;
			Block below = world.getBlock(px, py - 1, pz);
			if(below == Blocks.sand || below == Blocks.grass || below == Blocks.dirt
					|| below == Blocks.hardened_clay || below == Blocks.stained_hardened_clay) {
				world.setBlock(px, py, pz, ModBlocks.wild_nuclear_chili, 0, 2);
			}
		}
	}

	private static void generateNether(World world, Random rand, int baseX, int baseZ) {
		if(rand.nextInt(12) != 0) return;
		int cx = baseX + 4 + rand.nextInt(8);
		int cz = baseZ + 4 + rand.nextInt(8);

		int placed = 0;
		int target = 2 + rand.nextInt(3);
		for(int tries = 0; tries < 20 && placed < target; tries++) {
			int px = cx + rand.nextInt(7) - 3;
			int pz = cz + rand.nextInt(7) - 3;
			int py = 32 + rand.nextInt(78);
			if(!world.isAirBlock(px, py, pz)) continue;
			Block below = world.getBlock(px, py - 1, pz);
			if(below == Blocks.soul_sand || below == Blocks.netherrack) {
				world.setBlock(px, py, pz, ModBlocks.wild_nuclear_chili, 0, 2);
				placed++;
			}
		}
	}
}
