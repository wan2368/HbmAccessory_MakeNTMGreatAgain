package com.makentmgreatagain.corebound;

import cpw.mods.fml.common.FMLCommonHandler;
import cpw.mods.fml.relauncher.Side;
import net.minecraft.world.World;
import net.minecraft.world.WorldType;
import net.minecraft.world.biome.BiomeGenBase;
import net.minecraft.world.biome.WorldChunkManager;
import net.minecraft.world.biome.WorldChunkManagerHell;
import net.minecraft.world.chunk.IChunkProvider;

/**
 * 「地心失联：落日七号（Corebound）」自定义世界类型。
 *
 * <p>全封闭上下基岩（Y=0..255）四层纵深地心维度：无降雨、无天空光照扩散、纯无怪、100% 自注册岩层与矿块。</p>
 */
public class WorldTypeCorebound extends WorldType {

	public WorldTypeCorebound(String name) {
		super(name);
	}

	@Override
	public boolean getCanBeCreated() {
		// 专用服务端允许 server.properties level-type=corebound 正常解析；客户端默认隐藏，仅 Shift+Alt 点击世界类型时解锁
		if(FMLCommonHandler.instance().getSide() == Side.SERVER) return true;
		return CoreboundMode.isWorldTypeUnlockedInGui();
	}

	@Override
	public WorldChunkManager getChunkManager(World world) {
		// 使用无降雨沙漠生物群系模板（rainfall=0），彻底杜绝地下听见雨声或飘雪
		return new WorldChunkManagerHell(BiomeGenBase.desert, 0.0F);
	}

	@Override
	public IChunkProvider getChunkGenerator(World world, String generatorOptions) {
		return new ChunkProviderCorebound(world, world.getSeed());
	}

	@Override
	public int getMinimumSpawnHeight(World world) {
		return CoreboundMode.SPAWN_Y;
	}

	@Override
	public int getSpawnFuzz() {
		// Forge 1.7.10 WorldProvider.getRandomizedSpawnPoint 直接调用 rand.nextInt(fuzz)，必须 >= 1；
		// 返回 1 时 nextInt(1) - 1/2 恒等于 0，实现严格精准出生点且绝不越界
		return 1;
	}

	@Override
	public float getCloudHeight() {
		return 320.0F;
	}
}
