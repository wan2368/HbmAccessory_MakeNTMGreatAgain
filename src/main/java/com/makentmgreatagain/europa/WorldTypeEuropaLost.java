package com.makentmgreatagain.europa;

import net.minecraft.world.World;
import net.minecraft.world.WorldType;
import net.minecraft.world.biome.BiomeGenBase;
import net.minecraft.world.biome.WorldChunkManager;
import net.minecraft.world.biome.WorldChunkManagerHell;
import net.minecraft.world.chunk.IChunkProvider;

/**
 * 「欧罗巴失联」自定义世界类型（原版创建世界界面的世界类型选项）。
 *
 * <p>全图覆盖深海群系，海面 Y=64 以下全部为「酸腐核海水」，海底包含分层地形、常规/HBM 矿层、
 * 深海结核、海底热液喷口与深渊地核裂隙，出生点 (0, 64, 0) 预置临时落脚台。</p>
 */
public class WorldTypeEuropaLost extends WorldType {

	public WorldTypeEuropaLost(String name) {
		super(name);
	}

	@Override
	public boolean getCanBeCreated() {
		// 仅在加载 HBM 航天版（NTM: Space）时开放「欧罗巴失联」世界类型；原版 HBM 下隐藏不开放，仅保留落日七号
		return EuropaSpaceCompat.isSpaceModLoaded();
	}

	@Override
	public WorldChunkManager getChunkManager(World world) {
		// 航天版模式下主世界保留为正常 Kerbin（供后期造火箭返航），酸海世界位于 Sarnus 卫星 Eeloo 独立维度
		if(EuropaSpaceCompat.isEelooModeActive()) {
			return super.getChunkManager(world);
		}
		return new WorldChunkManagerHell(BiomeGenBase.deepOcean, 0.5F);
	}

	@Override
	public IChunkProvider getChunkGenerator(World world, String generatorOptions) {
		if(EuropaSpaceCompat.isEelooModeActive()) {
			return super.getChunkGenerator(world, generatorOptions);
		}
		return new ChunkProviderEuropaLost(world, world.getSeed());
	}

	@Override
	public int getMinimumSpawnHeight(World world) {
		if(EuropaSpaceCompat.isEelooModeActive()) {
			return super.getMinimumSpawnHeight(world);
		}
		return EuropaLostMode.SEA_LEVEL + 1;
	}

	@Override
	public int getSpawnFuzz() {
		if(EuropaSpaceCompat.isEelooModeActive()) {
			return super.getSpawnFuzz();
		}
		return 2;
	}

	@Override
	public float getCloudHeight() {
		if(EuropaSpaceCompat.isEelooModeActive()) {
			return super.getCloudHeight();
		}
		return 136.0F;
	}
}
