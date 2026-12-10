package com.makentmgreatagain.client;

import org.lwjgl.input.Keyboard;

import com.makentmgreatagain.brew.BrewData;
import com.makentmgreatagain.items.ItemIndustrialBottle;

import cpw.mods.fml.common.eventhandler.EventPriority;
import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import net.minecraftforge.event.entity.player.ItemTooltipEvent;

/**
 * 无标酒瓶提示彻底净化器：
 * 在所有 ItemTooltipEvent 处理器（含 HBM HazardSystem 辐射/自燃/致盲/石棉词条、OreDict、CustomNuke、燃料热值等）
 * 执行完毕后，清空无标酒瓶的其余提示行，仅保留名称与普通空酒瓶一致的基础说明，不泄露任何真实属性。
 * 物品本身的实际辐射、危险触发与衰变机制不受影响。
 */
@SideOnly(Side.CLIENT)
public final class BlindBottleTooltipFilter {

	@SubscribeEvent(priority = EventPriority.LOWEST)
	public void onItemTooltip(ItemTooltipEvent event) {
		if(event == null || event.itemStack == null || event.toolTip == null) return;
		if(!ItemIndustrialBottle.isFilled(event.itemStack)) return;
		BrewData d = BrewData.fromStack(event.itemStack);
		if(d == null || !d.blindLabel) return;

		String title = event.toolTip.isEmpty() ? null : event.toolTip.get(0);
		event.toolTip.clear();
		if(title != null) {
			event.toolTip.add(title);
		}
		boolean shift = Keyboard.isKeyDown(Keyboard.KEY_LSHIFT) || Keyboard.isKeyDown(Keyboard.KEY_RSHIFT);
		ItemIndustrialBottle.appendBlindBottleTooltip(event.toolTip, shift);
	}
}
