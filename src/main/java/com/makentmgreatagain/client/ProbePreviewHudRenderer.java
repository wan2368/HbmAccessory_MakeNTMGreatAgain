package com.makentmgreatagain.client;

import java.util.ArrayList;
import java.util.List;

import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL12;

import com.hbm.inventory.fluid.FluidType;
import com.hbm.inventory.fluid.Fluids;
import com.hbm.items.machine.ItemFluidIcon;
import com.makentmgreatagain.items.ItemAtomicLinker;
import com.makentmgreatagain.tileentity.TileEntityAtomicProbe;
import com.makentmgreatagain.tileentity.TileEntityFluidProbe;

import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.FontRenderer;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.gui.GuiScreen;
import net.minecraft.client.gui.ScaledResolution;
import net.minecraft.client.renderer.RenderHelper;
import net.minecraft.client.renderer.entity.RenderItem;
import net.minecraft.item.ItemStack;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.EnumChatFormatting;
import net.minecraft.util.MovingObjectPosition;
import net.minecraft.util.StatCollector;
import net.minecraftforge.client.event.RenderGameOverlayEvent;

/**
 * 探头绑定器「预览模式」准星 HUD 面板（纯客户端）：
 * 手持绑定器处于预览模式并指向物品/流体投送探头时，显示发送/接收角色及当前允许收发的物品/流体列表。
 */
@SideOnly(Side.CLIENT)
public class ProbePreviewHudRenderer {

	private static final int MAX_VISIBLE_ROWS = 8;
	private static final float HUD_SCALE = 0.90F;
	private static final int ICON_ADVANCE = 13;
	private static final int TWO_COL_GAP = 10;
	private static final RenderItem ITEM_RENDERER = new RenderItem();

	private static final class EntryCell {
		final String text;
		final ItemStack iconItem;   // 物品或 16×16 流体图标（ItemFluidIcon）
		final boolean shortLabel;   // 名称 ≤ 4 个汉字宽度时可并排两列显示

		EntryCell(String text, ItemStack iconItem, boolean shortLabel) {
			this.text = text;
			this.iconItem = iconItem;
			this.shortLabel = shortLabel;
		}
	}

	private static final class DisplayRow {
		final EntryCell left;
		final EntryCell right;      // 非空时为双列并排

		DisplayRow(EntryCell left, EntryCell right) {
			this.left = left;
			this.right = right;
		}
	}

	@SubscribeEvent
	public void onRenderOverlay(RenderGameOverlayEvent.Post event) {
		if(event.type != RenderGameOverlayEvent.ElementType.ALL) return;

		Minecraft mc = Minecraft.getMinecraft();
		if(mc.theWorld == null || mc.thePlayer == null || mc.currentScreen != null) return;

		ItemStack held = mc.thePlayer.getHeldItem();
		if(held == null || !(held.getItem() instanceof ItemAtomicLinker)) return;
		if(ItemAtomicLinker.getMode(held) != ItemAtomicLinker.MODE_PREVIEW) return;

		MovingObjectPosition mop = mc.objectMouseOver;
		if(mop == null || mop.typeOfHit != MovingObjectPosition.MovingObjectType.BLOCK) return;

		boolean compactShift = GuiScreen.isShiftKeyDown() || mc.thePlayer.isSneaking();

		TileEntity te = mc.theWorld.getTileEntity(mop.blockX, mop.blockY, mop.blockZ);
		if(te instanceof TileEntityAtomicProbe) {
			renderItemProbeHud(mc, event.resolution, (TileEntityAtomicProbe) te, compactShift);
		} else if(te instanceof TileEntityFluidProbe) {
			renderFluidProbeHud(mc, event.resolution, (TileEntityFluidProbe) te, compactShift);
		}
	}

	private void renderItemProbeHud(Minecraft mc, ScaledResolution res, TileEntityAtomicProbe probe, boolean compactShift) {
		String roleTag = probe.isReceiver
				? EnumChatFormatting.GREEN + StatCollector.translateToLocal("mnga.linker.preview.role_recv")
				: EnumChatFormatting.GOLD + StatCollector.translateToLocal("mnga.linker.preview.role_send");
		String title = EnumChatFormatting.WHITE + StatCollector.translateToLocal("tile.atomic_probe.name") + " " + roleTag;

		String policy = StatCollector.translateToLocal(probe.whitelist
				? "mnga.linker.preview.whitelist" : "mnga.linker.preview.blacklist");
		String sub = probe.isReceiver
				? EnumChatFormatting.GRAY + policy
				: EnumChatFormatting.GRAY + policy + "  |  "
					+ StatCollector.translateToLocalFormatted("mnga.linker.preview.targets", probe.targets.size());

		List<ItemStack> configured = new ArrayList<ItemStack>();
		List<Integer> configuredCounts = new ArrayList<Integer>();
		for(int i = 0; i < probe.filters.length; i++) {
			ItemStack s = probe.filters[i];
			if(s != null) {
				configured.add(s);
				configuredCounts.add(Integer.valueOf(probe.getEffectiveSlotDisplayCount(i)));
			}
		}
		for(int i = 0; i < probe.nbtFilters.size(); i++) {
			ItemStack s = probe.nbtFilters.get(i);
			if(s != null) {
				configured.add(s);
				configuredCounts.add(Integer.valueOf(probe.getEffectiveNbtDisplayCount(i)));
			}
		}

		List<DisplayRow> rows = new ArrayList<DisplayRow>();
		if(configured.isEmpty()) {
			String allKey = probe.isReceiver ? "mnga.linker.preview.any_item_recv" : "mnga.linker.preview.any_item_send";
			String extra = "";
			if(probe.batchMode && probe.getGlobalLimitValue() > 0) {
				extra = EnumChatFormatting.AQUA + " x" + probe.getGlobalLimitValue();
			}
			rows.add(new DisplayRow(new EntryCell(EnumChatFormatting.AQUA + StatCollector.translateToLocal(allKey) + extra, null, false), null));
		} else {
			if(!compactShift) {
				String headerKey;
				if(probe.whitelist) {
					headerKey = probe.isReceiver ? "mnga.linker.preview.header_item_recv" : "mnga.linker.preview.header_item_send";
				} else {
					headerKey = "mnga.linker.preview.header_blacklist";
				}
				rows.add(new DisplayRow(new EntryCell(EnumChatFormatting.YELLOW + StatCollector.translateToLocal(headerKey), null, false), null));
			}

			List<EntryCell> cells = new ArrayList<EntryCell>(configured.size());
			for(int i = 0; i < configured.size(); i++) {
				ItemStack st = configured.get(i);
				int cnt = configuredCounts.get(i).intValue();
				String name = st.getDisplayName();
				String display = name;
				if(cnt > 0) display += EnumChatFormatting.GRAY + " x" + cnt;
				cells.add(new EntryCell(EnumChatFormatting.WHITE + display, st, isShortName(display)));
			}
			appendPackedRows(rows, cells, compactShift, configured.size());
		}

		drawPanel(mc, res, title, sub, rows, 0xFF9E7B52, compactShift);
	}

	private void renderFluidProbeHud(Minecraft mc, ScaledResolution res, TileEntityFluidProbe probe, boolean compactShift) {
		String roleTag = probe.isReceiver
				? EnumChatFormatting.GREEN + StatCollector.translateToLocal("mnga.linker.preview.role_recv")
				: EnumChatFormatting.GOLD + StatCollector.translateToLocal("mnga.linker.preview.role_send");
		String title = EnumChatFormatting.WHITE + StatCollector.translateToLocal("tile.fluid_probe.name") + " " + roleTag;

		String policy;
		if(probe.isReceiver && probe.omniReceiveMode) {
			policy = StatCollector.translateToLocal("mnga.linker.preview.omni");
		} else {
			policy = StatCollector.translateToLocal(probe.whitelist
					? "mnga.linker.preview.whitelist" : "mnga.linker.preview.blacklist");
		}
		String sub = probe.isReceiver
				? EnumChatFormatting.GRAY + policy
				: EnumChatFormatting.GRAY + policy + "  |  "
					+ StatCollector.translateToLocalFormatted("mnga.linker.preview.targets", probe.targets.size());

		List<FluidType> configured = new ArrayList<FluidType>();
		if(!(probe.isReceiver && probe.omniReceiveMode)) {
			for(FluidType ft : probe.filterFluids) {
				if(ft != null && ft != Fluids.NONE) configured.add(ft);
			}
		}

		List<DisplayRow> rows = new ArrayList<DisplayRow>();
		if(probe.isReceiver && probe.omniReceiveMode) {
			rows.add(new DisplayRow(new EntryCell(EnumChatFormatting.AQUA
					+ StatCollector.translateToLocal("mnga.linker.preview.any_fluid_recv"), null, false), null));
		} else if(configured.isEmpty()) {
			String allKey = probe.isReceiver ? "mnga.linker.preview.any_fluid_recv" : "mnga.linker.preview.any_fluid_send";
			rows.add(new DisplayRow(new EntryCell(EnumChatFormatting.AQUA + StatCollector.translateToLocal(allKey), null, false), null));
		} else {
			if(!compactShift) {
				String headerKey;
				if(probe.whitelist) {
					headerKey = probe.isReceiver ? "mnga.linker.preview.header_fluid_recv" : "mnga.linker.preview.header_fluid_send";
				} else {
					headerKey = "mnga.linker.preview.header_blacklist";
				}
				rows.add(new DisplayRow(new EntryCell(EnumChatFormatting.YELLOW + StatCollector.translateToLocal(headerKey), null, false), null));
			}

			List<EntryCell> cells = new ArrayList<EntryCell>(configured.size());
			for(FluidType ft : configured) {
				String localized = ft.getLocalizedName();
				cells.add(new EntryCell(EnumChatFormatting.WHITE + localized, ItemFluidIcon.make(ft, 0), isShortName(localized)));
			}
			appendPackedRows(rows, cells, compactShift, configured.size());
		}

		drawPanel(mc, res, title, sub, rows, 0xFF56A8DC, compactShift);
	}

	/**
	 * 判断名称长度是否不超过 4 个汉字（ASCII 字符按 0.5 个汉字计）。
	 */
	private static boolean isShortName(String rawText) {
		if(rawText == null) return true;
		String plain = EnumChatFormatting.getTextWithoutFormattingCodes(rawText);
		if(plain == null) return true;
		double units = 0.0D;
		for(int i = 0; i < plain.length(); i++) {
			char c = plain.charAt(i);
			units += (c <= 0x7F) ? 0.5D : 1.0D;
			if(units > 4.0D) return false;
		}
		return true;
	}

	/**
	 * 将连续的短名称条目两两并排打包；长名称独占一行。
	 * 按住 Shift 时完整展示全部条目，否则按 MAX_VISIBLE_ROWS 截断。
	 */
	private static void appendPackedRows(List<DisplayRow> out, List<EntryCell> cells, boolean showAll, int totalCount) {
		List<DisplayRow> packed = new ArrayList<DisplayRow>();
		EntryCell pendingLeft = null;
		for(EntryCell cell : cells) {
			if(cell.shortLabel) {
				if(pendingLeft == null) {
					pendingLeft = cell;
				} else {
					packed.add(new DisplayRow(pendingLeft, cell));
					pendingLeft = null;
				}
			} else {
				if(pendingLeft != null) {
					packed.add(new DisplayRow(pendingLeft, null));
					pendingLeft = null;
				}
				packed.add(new DisplayRow(cell, null));
			}
		}
		if(pendingLeft != null) {
			packed.add(new DisplayRow(pendingLeft, null));
		}

		if(showAll || packed.size() <= MAX_VISIBLE_ROWS) {
			out.addAll(packed);
		} else {
			for(int i = 0; i < MAX_VISIBLE_ROWS; i++) {
				out.add(packed.get(i));
			}
			out.add(new DisplayRow(new EntryCell(EnumChatFormatting.DARK_GRAY
					+ StatCollector.translateToLocalFormatted("mnga.linker.preview.more", totalCount), null, false), null));
		}
	}

	private static int cellWidth(FontRenderer fr, EntryCell cell) {
		int iconPad = (cell.iconItem != null) ? ICON_ADVANCE : 0;
		return iconPad + fr.getStringWidth(cell.text);
	}

	private void drawPanel(Minecraft mc, ScaledResolution res, String title, String sub, List<DisplayRow> rows, int borderColor, boolean hideHeader) {
		FontRenderer fr = mc.fontRenderer;
		int pad = 5;
		int lineH = 11;

		int colLeftW = 0;
		for(DisplayRow row : rows) {
			if(row.right != null) {
				colLeftW = Math.max(colLeftW, cellWidth(fr, row.left));
			}
		}

		int maxW = hideHeader ? 0 : Math.max(fr.getStringWidth(title), fr.getStringWidth(sub));
		for(DisplayRow row : rows) {
			int rowW;
			if(row.right != null) {
				rowW = colLeftW + TWO_COL_GAP + cellWidth(fr, row.right);
			} else {
				rowW = cellWidth(fr, row.left);
			}
			maxW = Math.max(maxW, rowW);
		}

		int panelW = maxW + pad * 2;
		int panelH = hideHeader
				? pad * 2 + rows.size() * lineH
				: pad * 2 + lineH * 2 + 3 + rows.size() * lineH;
		int scaledW = Math.round(panelW * HUD_SCALE);
		int scaledH = Math.round(panelH * HUD_SCALE);

		int screenW = res.getScaledWidth();
		int screenH = res.getScaledHeight();
		int x = screenW / 2 + 10;
		int y = screenH / 2 - scaledH / 2;
		if(x + scaledW > screenW - 6) x = Math.max(6, screenW - 6 - scaledW);
		if(y < 6) y = 6;
		if(y + scaledH > screenH - 6) y = Math.max(6, screenH - 6 - scaledH);

		GL11.glPushMatrix();
		GL11.glTranslatef(x, y, 0.0F);
		GL11.glScalef(HUD_SCALE, HUD_SCALE, 1.0F);

		// 背景与 1px 边框
		Gui.drawRect(0, 0, panelW, panelH, 0xCC10141B);
		Gui.drawRect(0, 0, panelW, 1, borderColor);
		Gui.drawRect(0, panelH - 1, panelW, panelH, borderColor);
		Gui.drawRect(0, 0, 1, panelH, borderColor);
		Gui.drawRect(panelW - 1, 0, panelW, panelH, borderColor);

		int curY = pad;
		if(!hideHeader) {
			fr.drawStringWithShadow(title, pad, curY, 0xFFFFFF);
			curY += lineH;
			fr.drawStringWithShadow(sub, pad, curY, 0xAAAAAA);
			curY += lineH + 1;
			Gui.drawRect(pad, curY, panelW - pad, curY + 1, 0x55FFFFFF);
			curY += 3;
		}

		for(DisplayRow row : rows) {
			drawCell(mc, fr, row.left, pad, curY);
			if(row.right != null) {
				drawCell(mc, fr, row.right, pad + colLeftW + TWO_COL_GAP, curY);
			}
			curY += lineH;
		}

		GL11.glPopMatrix();
	}

	private static void drawCell(Minecraft mc, FontRenderer fr, EntryCell cell, int x, int y) {
		int textX = x;
		if(cell.iconItem != null) {
			drawMiniItem(mc, cell.iconItem, textX, y - 1);
			textX += ICON_ADVANCE;
		}
		fr.drawStringWithShadow(cell.text, textX, y, 0xFFFFFF);
	}

	private static void drawMiniItem(Minecraft mc, ItemStack stack, int x, int y) {
		GL11.glPushMatrix();
		GL11.glTranslatef(x, y, 0.0F);
		GL11.glScalef(0.625F, 0.625F, 1.0F);
		RenderHelper.enableGUIStandardItemLighting();
		GL11.glEnable(GL12.GL_RESCALE_NORMAL);
		GL11.glEnable(GL11.GL_DEPTH_TEST);
		ITEM_RENDERER.renderItemAndEffectIntoGUI(mc.fontRenderer, mc.getTextureManager(), stack, 0, 0);
		RenderHelper.disableStandardItemLighting();
		GL11.glDisable(GL12.GL_RESCALE_NORMAL);
		GL11.glDisable(GL11.GL_LIGHTING);
		GL11.glPopMatrix();
	}
}
