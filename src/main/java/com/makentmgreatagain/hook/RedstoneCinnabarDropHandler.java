package com.makentmgreatagain.hook;

import com.hbm.items.ModItems;

import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import net.minecraft.init.Blocks;
import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;
import net.minecraftforge.event.world.BlockEvent;

/**
 * 红石与浅层朱砂矿互产掉落事件（新老存档全局生效，精准采集不触发）：
 * <ul>
 *   <li>挖掘原版红石矿石时概率伴生朱砂：基础 20%，时运每级 +5%，上限 35%；</li>
 *   <li>挖掘浅层朱砂矿石（含欧罗巴 Eeloo 朱砂矿，不含深层朱砂矿）时额外随机掉落 1~4 个红石。</li>
 * </ul>
 */
public class RedstoneCinnabarDropHandler {

	private static final float BASE_CHANCE = 0.20F;
	private static final float FORTUNE_STEP = 0.05F;
	private static final float MAX_CHANCE = 0.35F;

	@SubscribeEvent
	public void onHarvestDrops(BlockEvent.HarvestDropsEvent event) {
		if(event.world == null || event.world.isRemote) return;
		if(event.isSilkTouching) return;

		if(event.block == Blocks.redstone_ore || event.block == Blocks.lit_redstone_ore) {
			float chance = Math.min(MAX_CHANCE, BASE_CHANCE + Math.max(0, event.fortuneLevel) * FORTUNE_STEP);
			if(event.world.rand.nextFloat() < chance) {
				event.drops.add(new ItemStack(ModItems.cinnebar, 1));
			}
			return;
		}

		// 浅层朱砂矿（原版/航天版 ore_cinnebar 与附属 eeloo_hbm_ore META_CINNEBAR）额外掉 1~4 红石；深层朱砂矿保留原版
		boolean isShallowCinnabar = (event.block == com.hbm.blocks.ModBlocks.ore_cinnebar)
				|| (com.makentmgreatagain.init.ModBlocks.eeloo_hbm_ore != null
					&& event.block == com.makentmgreatagain.init.ModBlocks.eeloo_hbm_ore
					&& event.blockMetadata == com.makentmgreatagain.europa.BlockEelooHbmOres.META_CINNEBAR);
		if(isShallowCinnabar) {
			int extraRedstone = 1 + event.world.rand.nextInt(4);
			event.drops.add(new ItemStack(Items.redstone, extraRedstone));
		}
	}
}
