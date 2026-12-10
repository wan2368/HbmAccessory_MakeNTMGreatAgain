package com.makentmgreatagain.client;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.lwjgl.input.Keyboard;

import com.makentmgreatagain.blocks.BlockDisplayBottle;
import com.makentmgreatagain.blocks.BlockIndustrialBrewer;
import com.makentmgreatagain.blocks.BlockIndustrialFermenter;
import com.makentmgreatagain.blocks.distill.BlockDistillController;
import com.makentmgreatagain.blocks.distill.BlockDistillCore;
import com.makentmgreatagain.blocks.distill.BlockDistillGlass;
import com.makentmgreatagain.blocks.distill.BlockDistillPart;
import com.makentmgreatagain.brew.BrewData;
import com.makentmgreatagain.items.ItemIndustrialBottle;

import cpw.mods.fml.common.eventhandler.EventPriority;
import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import net.minecraft.block.Block;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.FontRenderer;
import net.minecraft.client.gui.ScaledResolution;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.util.EnumChatFormatting;
import net.minecraft.util.StatCollector;
import net.minecraftforge.event.entity.player.ItemTooltipEvent;

/**
 * 酿酒与精馏相关提示框的统一折行与分页处理器：
 * <ul>
 *   <li>横向按渲染像素宽度做 CJK 友好自动折行（避免原版 FontRenderer 在 "· " 或 "[标签] " 处断开留下孤立符号）；</li>
 *   <li>纵向超出单页安全行数上限时自动分页（避免末页只剩 1 行孤行），支持 Shift+Z 上一页 / Shift+X 下一页。</li>
 * </ul>
 */
@SideOnly(Side.CLIENT)
public class BrewTooltipHelper {

	public static final int DEFAULT_MAX_WIDTH_PX = 210;
	private static final int MAX_BODY_LINES_PER_PAGE = 14;
	private static final int MIN_BODY_LINES_PER_PAGE = 6;

	private static final Map<String, Integer> PAGE_STATE = new HashMap<String, Integer>();
	private static boolean lastZ = false;
	private static boolean lastX = false;
	private static long lastFlipMs = 0L;

	@SubscribeEvent(priority = EventPriority.LOWEST)
	public void onItemTooltip(ItemTooltipEvent event) {
		if(event == null || event.itemStack == null || event.toolTip == null || event.toolTip.size() <= 1) return;
		if(!isBrewRelatedItem(event.itemStack)) return;

		boolean shift = Keyboard.isKeyDown(Keyboard.KEY_LSHIFT) || Keyboard.isKeyDown(Keyboard.KEY_RSHIFT);
		String pageKey = buildItemPageKey(event.itemStack, shift);
		formatTooltip(event.toolTip, pageKey, 1, DEFAULT_MAX_WIDTH_PX);
	}

	private static boolean isBrewRelatedItem(ItemStack stack) {
		Item item = stack.getItem();
		if(item == null) return false;
		if(item instanceof ItemIndustrialBottle) return true;
		Block block = Block.getBlockFromItem(item);
		if(block == null) return false;
		return block instanceof BlockIndustrialBrewer
				|| block instanceof BlockIndustrialFermenter
				|| block instanceof BlockDisplayBottle
				|| block instanceof BlockDistillController
				|| block instanceof BlockDistillPart
				|| block instanceof BlockDistillGlass
				|| block instanceof BlockDistillCore;
	}

	private static String buildItemPageKey(ItemStack stack, boolean shift) {
		String base = Item.itemRegistry.getNameForObject(stack.getItem()) + "@" + stack.getItemDamage();
		if(ItemIndustrialBottle.isFilled(stack)) {
			BrewData d = BrewData.fromStack(stack);
			if(d != null) {
				base = "bottle:" + (d.autoName != null ? d.autoName : "") + ":" + Math.round(d.score * 10.0F)
						+ ":" + d.agingYears + ":" + d.cellarDays;
			}
		}
		return base + (shift ? ":S" : ":N");
	}

	/**
	 * 对提示列表就地执行像素宽折行 + 纵向分页（Shift+Z 上一页 / Shift+X 下一页）。
	 */
	public static void formatTooltip(List<String> lines, String pageKey, int headerCount, int maxWidthPx) {
		formatTooltip(lines, pageKey, headerCount, maxWidthPx, MAX_BODY_LINES_PER_PAGE);
	}

	/**
	 * 对提示列表或 HUD 行就地执行像素宽折行 + 指定单页上限的纵向分页（Shift+Z 上一页 / Shift+X 下一页）。
	 */
	public static void formatTooltip(List<String> lines, String pageKey, int headerCount, int maxWidthPx, int maxBodyLines) {
		if(lines == null || lines.isEmpty()) return;
		int pinned = Math.max(0, Math.min(headerCount, lines.size()));
		if(pinned >= lines.size()) return;

		List<String> wrapped = new ArrayList<String>(lines.size() + 6);
		for(int i = 0; i < pinned; i++) {
			wrapInto(lines.get(i), maxWidthPx, wrapped);
		}
		int wrappedPinned = wrapped.size();
		for(int i = pinned; i < lines.size(); i++) {
			wrapInto(lines.get(i), maxWidthPx, wrapped);
		}

		paginateLines(wrapped, pageKey, wrappedPinned, maxBodyLines);

		lines.clear();
		lines.addAll(wrapped);
	}

	/**
	 * 对已经完成折行的提示列表就地分页：
	 * 若只超出 1~2 行（分页反而多占一行页脚并制造 1 行孤页），直接完整显示不强行分页。
	 */
	public static void paginateLines(List<String> lines, String pageKey, int headerCount) {
		paginateLines(lines, pageKey, headerCount, MAX_BODY_LINES_PER_PAGE);
	}

	public static void paginateLines(List<String> lines, String pageKey, int headerCount, int maxBodyLines) {
		if(lines == null || lines.isEmpty()) return;
		int pinned = Math.max(0, Math.min(headerCount, lines.size()));
		int bodyCount = lines.size() - pinned;
		if(bodyCount <= 0) return;

		int perPage = computeBodyLinesPerPage(pinned, maxBodyLines);
		// 超出不超过 2 行时直接完整显示，避免出现只有 1~2 行的孤立第二页
		if(bodyCount <= perPage + 2) return;

		// 若末页只剩 1~2 行孤行，适当微调每页行数让各页更均衡
		int pages = (bodyCount + perPage - 1) / perPage;
		int rem = bodyCount % perPage;
		if(rem == 1 || rem == 2) {
			perPage = Math.max(MIN_BODY_LINES_PER_PAGE, (bodyCount + pages - 1) / pages);
			pages = (bodyCount + perPage - 1) / perPage;
		}
		if(pages <= 1) return;

		String key = (pageKey != null && pageKey.length() > 0) ? pageKey : "default";

		pollPageKeys(key, pages);

		int page = clampPage(key, pages);
		int from = pinned + page * perPage;
		int to = Math.min(lines.size(), from + perPage);

		List<String> paged = new ArrayList<String>(pinned + (to - from) + 1);
		for(int i = 0; i < pinned; i++) {
			paged.add(lines.get(i));
		}
		for(int i = from; i < to; i++) {
			paged.add(lines.get(i));
		}
		paged.add(buildPageFooter(page + 1, pages));

		lines.clear();
		lines.addAll(paged);
	}

	/**
	 * CJK 友好的逐字符像素折行：
	 * <ul>
	 *   <li>绝不在 "· " / "[标签] " 这类短前缀后强行换行，彻底杜绝孤立符号占一整行；</li>
	 *   <li>英文单词尽量保持完整词边界，中文/标点按真实渲染像素宽度自然折行，并延续 § 颜色样式码。</li>
	 * </ul>
	 */
	public static void wrapInto(String line, int maxWidthPx, List<String> out) {
		if(line == null || line.length() == 0) {
			out.add("");
			return;
		}
		Minecraft mc = Minecraft.getMinecraft();
		FontRenderer font = mc != null ? mc.fontRenderer : null;
		int width = Math.max(96, maxWidthPx);
		if(font == null || font.getStringWidth(line) <= width) {
			out.add(line);
			return;
		}

		String activeColor = "";
		String activeStyles = "";
		StringBuilder cur = new StringBuilder();
		int curPx = 0;

		int i = 0;
		int n = line.length();
		while(i < n) {
			char c = line.charAt(i);
			// 颜色/样式控制码：直接追加入当前行并更新活跃状态
			if(c == '\u00a7' && i + 1 < n) {
				char code = Character.toLowerCase(line.charAt(i + 1));
				if((code >= '0' && code <= '9') || (code >= 'a' && code <= 'f')) {
					activeColor = "\u00a7" + code;
					activeStyles = "";
				} else if(code == 'r') {
					activeColor = "";
					activeStyles = "";
				} else if(code == 'k' || code == 'l' || code == 'm' || code == 'n' || code == 'o') {
					if(activeStyles.indexOf(code) < 0) activeStyles += "\u00a7" + code;
				}
				cur.append(c).append(line.charAt(i + 1));
				i += 2;
				continue;
			}

			// 连续 ASCII 单词/数字块（如 "Shift+Z"、"112°C"、"100%"、"1.0"）尽量不从中间腰斩
			if(isAsciiWordChar(c)) {
				int start = i;
				while(i < n && isAsciiWordChar(line.charAt(i))) {
					i++;
				}
				String token = line.substring(start, i);
				int tokPx = font.getStringWidth(activeColor + activeStyles + token);
				if(curPx > 0 && curPx + tokPx > width && tokPx <= width) {
					flushLine(cur, out);
					cur.append(activeColor).append(activeStyles);
					curPx = 0;
				}
				// 若单个超长 ASCII 词超过整行宽，按字符切
				if(tokPx > width) {
					for(int k = 0; k < token.length(); k++) {
						char tc = token.charAt(k);
						int cp = font.getStringWidth(activeColor + activeStyles + tc);
						if(curPx > 0 && curPx + cp > width) {
							flushLine(cur, out);
							cur.append(activeColor).append(activeStyles);
							curPx = 0;
						}
						cur.append(tc);
						curPx += cp;
					}
				} else {
					cur.append(token);
					curPx += tokPx;
				}
				continue;
			}

			// 普通字符（中文、标点、空格）：按真实像素宽逐字折行
			int charPx = font.getStringWidth(activeColor + activeStyles + c);
			if(c == ' ' && curPx == 0 && !out.isEmpty()) {
				// 折行后的行首跳过多余空格
				i++;
				continue;
			}
			if(curPx > 0 && curPx + charPx > width && !isClosingPunctuation(c)) {
				flushLine(cur, out);
				cur.append(activeColor).append(activeStyles);
				curPx = 0;
				if(c == ' ') {
					i++;
					continue;
				}
			}
			cur.append(c);
			curPx += charPx;
			i++;
		}

		if(cur.length() > 0) {
			flushLine(cur, out);
		}
	}

	private static boolean isAsciiWordChar(char c) {
		return (c >= 'a' && c <= 'z') || (c >= 'A' && c <= 'Z') || (c >= '0' && c <= '9')
				|| c == '_' || c == '.' || c == '+' || c == '%' || c == '~' || c == '°';
	}

	/** 避免把句号、逗号、右括号挤到下一行行首 */
	private static boolean isClosingPunctuation(char c) {
		return c == ',' || c == '.' || c == ')' || c == ']' || c == ':' || c == ';'
				|| c == '，' || c == '。' || c == '、' || c == '：' || c == '；' || c == '！' || c == '？';
	}

	private static void flushLine(StringBuilder cur, List<String> out) {
		while(cur.length() > 0 && cur.charAt(cur.length() - 1) == ' ') {
			cur.setLength(cur.length() - 1);
		}
		if(cur.length() > 0) {
			out.add(cur.toString());
		}
		cur.setLength(0);
	}

	private static int computeBodyLinesPerPage(int pinnedHeaders, int maxBodyCap) {
		int cap = Math.max(MIN_BODY_LINES_PER_PAGE, maxBodyCap);
		Minecraft mc = Minecraft.getMinecraft();
		if(mc == null || mc.displayHeight <= 0) return cap;
		ScaledResolution sr = new ScaledResolution(mc, mc.displayWidth, mc.displayHeight);
		int availLines = (sr.getScaledHeight() - 32) / 10;
		int budget = availLines - pinnedHeaders - 2;
		if(budget < MIN_BODY_LINES_PER_PAGE) return MIN_BODY_LINES_PER_PAGE;
		if(budget > cap) return cap;
		return budget;
	}

	private static void pollPageKeys(String key, int pages) {
		boolean shift = Keyboard.isKeyDown(Keyboard.KEY_LSHIFT) || Keyboard.isKeyDown(Keyboard.KEY_RSHIFT);
		boolean z = Keyboard.isKeyDown(Keyboard.KEY_Z);
		boolean x = Keyboard.isKeyDown(Keyboard.KEY_X);

		long now = Minecraft.getSystemTime();
		if(shift && z && !lastZ && (now - lastFlipMs > 80L)) {
			cyclePage(key, pages, -1);
			lastFlipMs = now;
		} else if(shift && x && !lastX && (now - lastFlipMs > 80L)) {
			cyclePage(key, pages, 1);
			lastFlipMs = now;
		}
		lastZ = z;
		lastX = x;
	}

	private static int clampPage(String key, int pages) {
		Integer stored = PAGE_STATE.get(key);
		int page = stored != null ? stored.intValue() : 0;
		if(page >= pages) page = pages - 1;
		if(page < 0) page = 0;
		PAGE_STATE.put(key, Integer.valueOf(page));
		return page;
	}

	private static void cyclePage(String key, int pages, int delta) {
		if(PAGE_STATE.size() > 128) PAGE_STATE.clear();
		int page = clampPage(key, pages) + delta;
		if(page >= pages) page = 0;
		if(page < 0) page = pages - 1;
		PAGE_STATE.put(key, Integer.valueOf(page));
	}

	private static String buildPageFooter(int currentPage, int totalPages) {
		String key = "mnga.brew.tooltip.page";
		if(StatCollector.canTranslate(key)) {
			return StatCollector.translateToLocalFormatted(key, Integer.valueOf(currentPage), Integer.valueOf(totalPages));
		}
		return EnumChatFormatting.AQUA + "Page " + currentPage + "/" + totalPages
				+ EnumChatFormatting.DARK_GRAY + " (Shift+Z Prev / Shift+X Next)";
	}
}
