package com.makentmgreatagain.client;

import java.util.ArrayList;
import java.util.List;

import com.hbm.items.machine.ItemFluidIcon;
import com.makentmgreatagain.MakeNTMGreatAgain;

import cpw.mods.fml.common.eventhandler.EventPriority;
import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import cpw.mods.fml.common.registry.GameRegistry;
import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import net.minecraft.block.Block;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.Language;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraftforge.event.entity.player.ItemTooltipEvent;

/**
 * 仅在英文语言环境下生效的附属物品/方块提示自动换行处理器：
 * 将本附属物品提示中超过 40 个可见字符的英文行按词边界自动折行，并保留颜色/样式代码与行首缩进。
 */
@SideOnly(Side.CLIENT)
public class EnglishTooltipWrapHandler {

	private static final int MAX_LINE_CHARS = 40;

	@SubscribeEvent(priority = EventPriority.LOWEST)
	public void onItemTooltip(ItemTooltipEvent event) {
		if(event == null || event.itemStack == null || event.toolTip == null || event.toolTip.size() <= 1) return;
		if(!isEnglishLanguage()) return;
		if(!isAddonItem(event.itemStack)) return;

		boolean needsWrap = false;
		for(int i = 1; i < event.toolTip.size(); i++) {
			String line = event.toolTip.get(i);
			if(line != null && visibleLength(line) > MAX_LINE_CHARS) {
				needsWrap = true;
				break;
			}
		}
		if(!needsWrap) return;

		List<String> wrapped = new ArrayList<String>(event.toolTip.size() + 4);
		wrapped.add(event.toolTip.get(0));
		for(int i = 1; i < event.toolTip.size(); i++) {
			String line = event.toolTip.get(i);
			if(line == null || visibleLength(line) <= MAX_LINE_CHARS) {
				wrapped.add(line);
			} else {
				wrapLine(line, MAX_LINE_CHARS, wrapped);
			}
		}
		event.toolTip.clear();
		event.toolTip.addAll(wrapped);
	}

	private static boolean isEnglishLanguage() {
		Minecraft mc = Minecraft.getMinecraft();
		if(mc == null || mc.getLanguageManager() == null) return false;
		Language lang = mc.getLanguageManager().getCurrentLanguage();
		if(lang == null || lang.getLanguageCode() == null) return false;
		String code = lang.getLanguageCode().toLowerCase(java.util.Locale.ROOT);
		return code.startsWith("en");
	}

	private static boolean isAddonItem(ItemStack stack) {
		Item item = stack.getItem();
		if(item == null) return false;
		if(item.getClass().getName().startsWith("com.makentmgreatagain.")) return true;
		Block block = Block.getBlockFromItem(item);
		if(block != null && block.getClass().getName().startsWith("com.makentmgreatagain.")) return true;
		GameRegistry.UniqueIdentifier uid = GameRegistry.findUniqueIdentifierFor(item);
		if(uid != null && MakeNTMGreatAgain.MODID.equals(uid.modId)) return true;
		if(item instanceof ItemFluidIcon) return true;
		return false;
	}

	private static int visibleLength(String s) {
		int len = 0;
		for(int i = 0; i < s.length(); i++) {
			char c = s.charAt(i);
			if(c == '\u00a7' && i + 1 < s.length()) {
				i++;
				continue;
			}
			len++;
		}
		return len;
	}

	/**
	 * 按词边界（空格）折行，保留当前生效的 § 颜色/样式代码及首行缩进。
	 */
	private static void wrapLine(String line, int maxChars, List<String> out) {
		// 提取行首空白缩进（忽略开头的 § 代码）
		StringBuilder indentBuf = new StringBuilder();
		int scan = 0;
		while(scan < line.length()) {
			if(line.charAt(scan) == '\u00a7' && scan + 1 < line.length()) {
				scan += 2;
			} else if(line.charAt(scan) == ' ') {
				indentBuf.append(' ');
				scan++;
			} else {
				break;
			}
		}
		String indent = indentBuf.length() <= 6 ? indentBuf.toString() : "";

		String activeColor = "";
		String activeStyles = "";

		StringBuilder cur = new StringBuilder();
		int curVis = 0;

		int i = 0;
		int n = line.length();
		while(i < n) {
			// 找到下一个词块（连续非空格字符，或单个空格）
			if(line.charAt(i) == ' ') {
				if(curVis > 0 && curVis < maxChars) {
					cur.append(' ');
					curVis++;
				} else if(curVis == 0 && cur.length() == 0) {
					cur.append(' ');
					curVis++;
				}
				i++;
				continue;
			}

			int start = i;
			int wordVis = 0;
			String wordEndColor = activeColor;
			String wordEndStyles = activeStyles;
			while(i < n && line.charAt(i) != ' ') {
				if(line.charAt(i) == '\u00a7' && i + 1 < n) {
					char code = Character.toLowerCase(line.charAt(i + 1));
					if((code >= '0' && code <= '9') || (code >= 'a' && code <= 'f')) {
						wordEndColor = "\u00a7" + code;
						wordEndStyles = "";
					} else if(code == 'r') {
						wordEndColor = "";
						wordEndStyles = "";
					} else if(code == 'k' || code == 'l' || code == 'm' || code == 'n' || code == 'o') {
						if(wordEndStyles.indexOf(code) < 0) {
							wordEndStyles += "\u00a7" + code;
						}
					}
					i += 2;
				} else {
					wordVis++;
					i++;
				}
			}
			String word = line.substring(start, i);

			if(curVis > indent.length() && curVis + wordVis > maxChars) {
				// 去掉行尾多余空格并输出当前行
				while(cur.length() > 0 && cur.charAt(cur.length() - 1) == ' ') {
					cur.setLength(cur.length() - 1);
				}
				out.add(cur.toString());
				cur.setLength(0);
				cur.append(indent).append(activeColor).append(activeStyles);
				curVis = indent.length();
			}

			cur.append(word);
			curVis += wordVis;
			activeColor = wordEndColor;
			activeStyles = wordEndStyles;
		}

		if(cur.length() > 0) {
			while(cur.length() > 0 && cur.charAt(cur.length() - 1) == ' ') {
				cur.setLength(cur.length() - 1);
			}
			if(cur.length() > 0) {
				out.add(cur.toString());
			}
		}
	}
}
