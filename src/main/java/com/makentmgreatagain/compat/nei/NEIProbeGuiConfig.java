package com.makentmgreatagain.compat.nei;

import com.makentmgreatagain.MakeNTMGreatAgain;
import com.makentmgreatagain.gui.GUIAtomicProbe;
import com.makentmgreatagain.gui.GUIFluidProbe;

import codechicken.nei.api.API;
import codechicken.nei.api.IConfigureNEI;
import codechicken.nei.api.INEIGuiAdapter;
import net.minecraft.client.gui.inventory.GuiContainer;

/**
 * 物品/流体投送探头右侧外挂标签页的 NEI 避让处理器。
 *
 * <p>主面板保持 176px 屏幕居中（确保下方玩家物品栏居中），同时通过
 * {@link INEIGuiAdapter#hideItemPanelSlot} 通知 NEI 跳过与右侧耳标重叠的槽位，
 * 避免 NEI 物品列表遮挡「连接 / 过滤 / 传输」标签。</p>
 */
public class NEIProbeGuiConfig implements IConfigureNEI {

	@Override
	public void loadConfig() {
		API.registerNEIGuiHandler(new INEIGuiAdapter() {
			@Override
			public boolean hideItemPanelSlot(GuiContainer gui, int x, int y, int w, int h) {
				if(gui instanceof GUIAtomicProbe) {
					GUIAtomicProbe p = (GUIAtomicProbe) gui;
					return intersects(x, y, w, h, p.getPanelLeft() + 174, p.getPanelTop() + 12, 30, 76);
				}
				if(gui instanceof GUIFluidProbe) {
					GUIFluidProbe p = (GUIFluidProbe) gui;
					return intersects(x, y, w, h, p.getPanelLeft() + 174, p.getPanelTop() + 12, 30, 52);
				}
				return false;
			}
		});
	}

	private static boolean intersects(int x1, int y1, int w1, int h1, int x2, int y2, int w2, int h2) {
		return x1 < x2 + w2 && x1 + w1 > x2 && y1 < y2 + h2 && y1 + h1 > y2;
	}

	@Override
	public String getName() {
		return "MakeNTMGreatAgain - Delivery Probe NEI Exclusion";
	}

	@Override
	public String getVersion() {
		return MakeNTMGreatAgain.VERSION;
	}
}
