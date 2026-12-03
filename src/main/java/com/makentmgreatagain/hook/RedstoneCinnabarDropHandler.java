package com.makentmgreatagain.hook;

import com.hbm.items.ModItems;

import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import net.minecraft.init.Blocks;
import net.minecraft.item.ItemStack;
import net.minecraftforge.event.world.BlockEvent;

/**
 * 挖掘原版红石矿石时概率伴生朱砂（新老存档直接生效）：
 * 基础 20%，时运每级 +5%，上限 35%；精准采集不触发。
 */
public class RedstoneCinnabarDropHandler {

	private static final float BASE_CHANCE = 0.20F;
	private static final float FORTUNE_STEP = 0.05F;
	private static final float MAX_CHANCE = 0.35F;

	@SubscribeEvent
	public void onHarvestDrops(BlockEvent.HarvestDropsEvent event) {
		if(event.world == null || event.world.isRemote) return;
		if(event.isSilkTouching) return;
		if(event.block != Blocks.redstone_ore && event.block != Blocks.lit_redstone_ore) return;

		float chance = Math.min(MAX_CHANCE, BASE_CHANCE + Math.max(0, event.fortuneLevel) * FORTUNE_STEP);
		if(event.world.rand.nextFloat() < chance) {
			event.drops.add(new ItemStack(ModItems.cinnebar, 1));
		}
	}
}
