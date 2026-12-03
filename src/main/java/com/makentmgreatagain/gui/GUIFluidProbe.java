package com.makentmgreatagain.gui;

import com.hbm.inventory.fluid.FluidType;
import com.hbm.inventory.fluid.Fluids;
import com.hbm.inventory.gui.GuiInfoContainer;
import com.hbm.inventory.gui.element.GUIElements;
import com.hbm.packet.PacketDispatcher;
import com.hbm.packet.toserver.NBTControlPacket;
import com.makentmgreatagain.MakeNTMGreatAgain;
import com.makentmgreatagain.client.ProbeHighlightRenderer;
import com.makentmgreatagain.inventory.ContainerFluidProbe;
import com.makentmgreatagain.tileentity.DeliveryRelayNetwork;
import com.makentmgreatagain.tileentity.DeliveryRelayNetwork.ReachableFluidPeer;
import com.makentmgreatagain.tileentity.TileEntityFluidProbe;
import net.minecraft.client.Minecraft;
import net.minecraft.client.audio.PositionedSoundRecord;
import net.minecraft.client.gui.GuiTextField;
import net.minecraft.client.renderer.RenderHelper;
import net.minecraft.client.renderer.Tessellator;
import net.minecraft.entity.player.InventoryPlayer;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.ChatComponentTranslation;
import net.minecraft.util.EnumChatFormatting;
import net.minecraft.util.ResourceLocation;
import org.lwjgl.input.Keyboard;
import org.lwjgl.input.Mouse;
import org.lwjgl.opengl.GL11;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;

/**
 * 流体投送探头 GUI（全蓝工业色调，仅 2 个右侧标签页：连接 / 过滤）：
 * <ul>
 *   <li><b>【连接】页</b>：与物品探头一致的收发连接与优先级管理，但严格仅列出流体投送探头。</li>
 *   <li><b>【过滤】页</b>：整合黑白名单、压强控制（自动/0~5PU）、调度与频率、流体识别码槽位、9 格 16×16 流体槽、全局/每流体独立单次上限及全 HBM 流体拼音搜索。</li>
 * </ul>
 */
public class GUIFluidProbe extends GuiInfoContainer {

	private static final ResourceLocation TEX = new ResourceLocation(
			MakeNTMGreatAgain.MODID, "textures/gui/gui_fluid_probe.png");
	private static final ResourceLocation TEX_TRANSFER = new ResourceLocation(
			MakeNTMGreatAgain.MODID, "textures/gui/gui_fluid_probe_transfer.png");
	private static final ResourceLocation CLICK_SFX = new ResourceLocation("gui.button.press");

	private static final int TAB_LINKS = 0;
	private static final int TAB_FILTER = 1;

	private static final int PANEL_W = 176;
	private static final int SIDE_TAB_X = 174;
	private static final int SIDE_TAB_W = 28;
	private static final int SIDE_TAB_H = 22;
	private static final int SIDE_TAB_LINKS_Y = 14;
	private static final int SIDE_TAB_FILTER_Y = 38;

	// 全蓝色调主色板（与 gui_fluid_probe.png 一致）
	private static final int COL_PANEL_BG = 0xFF2C4B66;
	private static final int COL_CARD_BG = 0xFF0E1D2B;
	private static final int COL_SLOT_BG = 0xFF15293C;
	private static final int COL_LABEL = 0xFFD0E8FA;

	// 连接列表参数
	private static final int LINKS_PER_PAGE = 4;
	private static final int LINK_ROW_Y0 = 49;
	private static final int LINK_ROW_H = 12;
	private static final int LINK_LABEL_X = 10;
	private static final int LINK_METRICS_X = 76;
	private static final int LINK_UP_X = 114;
	private static final int LINK_DOWN_X = 126;
	private static final int LINK_BTN_X = 139;

	// 9 格 16×16 流体槽坐标
	private static final int FILTER_X = 8;
	private static final int FILTER_Y = 57;

	// 全流体搜索子视图网格参数（9×6 = 54 格）
	private static final int SEARCH_COLS = 9;
	private static final int SEARCH_ROWS = 6;
	private static final int SEARCH_PER_PAGE = SEARCH_COLS * SEARCH_ROWS;
	private static final int SEARCH_GRID_X = 8;
	private static final int SEARCH_GRID_Y = 33;

	// 客户端全 HBM 流体索引
	private static List<FluidSearchEntry> cachedFluids = null;

	private static final class FluidSearchEntry {
		final FluidType fluid;
		final String localizedName;
		final String localizedLower;
		final String[] localizedSyllables;
		final String internalLower;
		final String idStr;
		final String infoLower;
		final String[] infoSyllables;

		FluidSearchEntry(FluidType fluid, String localizedName, String infoLower) {
			this.fluid = fluid;
			this.localizedName = localizedName;
			this.localizedLower = PinyinSearchHelper.stripColorLower(localizedName);
			this.localizedSyllables = PinyinSearchHelper.toSyllables(this.localizedLower);
			this.internalLower = fluid.getName() != null ? fluid.getName().toLowerCase(Locale.ROOT) : "";
			this.idStr = String.valueOf(fluid.getID());
			this.infoLower = infoLower;
			this.infoSyllables = PinyinSearchHelper.toSyllables(infoLower);
		}
	}

	private final TileEntityFluidProbe probe;
	private final ContainerFluidProbe probeContainer;

	private GuiTextField nameField;
	private GuiTextField defaultCapField;
	private GuiTextField slotCapField;
	private GuiTextField searchField;

	private String lastSyncedName = "";
	private int lastSyncedDefaultCap = -1;
	private int lastSyncedSlotIdx = -1;
	private int lastSyncedSlotCap = -1;

	private int activeTab = TAB_LINKS;
	private boolean searchMode = false;

	private int linkPage = 0;
	private final List<ReachableFluidPeer> nearbyPeers = new ArrayList<ReachableFluidPeer>();

	private int searchPage = 0;
	private String lastSearchQuery = "\u0000";
	private final List<FluidSearchEntry> searchResults = new ArrayList<FluidSearchEntry>();

	public GUIFluidProbe(InventoryPlayer invPlayer, TileEntityFluidProbe probe) {
		super(new ContainerFluidProbe(invPlayer, probe));
		this.probe = probe;
		this.probeContainer = (ContainerFluidProbe) this.inventorySlots;
		// 仅按 176px 主面板居中，确保下方玩家物品栏位于屏幕正中央；右侧外挂耳标在 mouseClicked 中优先拦截点击
		this.xSize = 176;
		this.ySize = 196;
	}

	@Override
	public void initGui() {
		super.initGui();
		Keyboard.enableRepeatEvents(true);

		this.nameField = new GuiTextField(this.fontRendererObj, guiLeft + 34, guiTop + 33, 135, 11);
		this.nameField.setMaxStringLength(24);
		this.nameField.setEnableBackgroundDrawing(true);
		this.nameField.setTextColor(0xFFE6F4FF);
		this.lastSyncedName = probe.probeName == null ? "" : probe.probeName;
		this.nameField.setText(this.lastSyncedName);

		this.defaultCapField = new GuiTextField(this.fontRendererObj, guiLeft + 48, guiTop + 80, 48, 11);
		this.defaultCapField.setMaxStringLength(7);
		this.defaultCapField.setEnableBackgroundDrawing(true);
		this.defaultCapField.setTextColor(0xFFE6F4FF);

		this.slotCapField = new GuiTextField(this.fontRendererObj, guiLeft + 48, guiTop + 95, 48, 11);
		this.slotCapField.setMaxStringLength(7);
		this.slotCapField.setEnableBackgroundDrawing(true);
		this.slotCapField.setTextColor(0xFF9EE8FF);

		this.searchField = new GuiTextField(this.fontRendererObj, guiLeft + 30, guiTop + 17, 111, 12);
		this.searchField.setMaxStringLength(48);
		this.searchField.setEnableBackgroundDrawing(true);
		this.searchField.setTextColor(0xFFE6F4FF);

		updateSlotVisibility();
		syncCapFieldsFromProbe();
		refreshNearbyPeers();
		if(searchMode) rebuildSearchResults();
	}

	private void updateSlotVisibility() {
		probeContainer.setSlotVisibility(!searchMode, activeTab == TAB_FILTER && !searchMode);
	}

	private void syncCapFieldsFromProbe() {
		int sel = Math.max(0, Math.min(TileEntityFluidProbe.FILTER_SLOTS - 1, probe.selectedFilterSlot));
		this.lastSyncedDefaultCap = probe.maxTransferPerPulse;
		this.lastSyncedSlotIdx = sel;
		this.lastSyncedSlotCap = probe.filterCaps[sel];
		if(defaultCapField != null) {
			defaultCapField.setText(String.valueOf(this.lastSyncedDefaultCap));
		}
		if(slotCapField != null) {
			slotCapField.setText(String.valueOf(this.lastSyncedSlotCap));
		}
	}

	private void refreshNearbyPeers() {
		nearbyPeers.clear();
		nearbyPeers.addAll(DeliveryRelayNetwork.findReachableFluidPeers(probe));
		Collections.sort(nearbyPeers, new Comparator<ReachableFluidPeer>() {
			@Override
			public int compare(ReachableFluidPeer a, ReachableFluidPeer b) {
				boolean la = isLinkedTo(a);
				boolean lb = isLinkedTo(b);
				if(la != lb) return la ? -1 : 1;
				if(la) {
					int ia = getLinkPriorityIndex(a);
					int ib = getLinkPriorityIndex(b);
					if(ia != ib) {
						if(ia < 0) return 1;
						if(ib < 0) return -1;
						return Integer.compare(ia, ib);
					}
				}
				return Double.compare(a.distance, b.distance);
			}
		});
		int maxPage = Math.max(0, (nearbyPeers.size() - 1) / LINKS_PER_PAGE);
		if(linkPage > maxPage) linkPage = maxPage;
	}

	private int getLinkPriorityIndex(ReachableFluidPeer entry) {
		if(!probe.isReceiver) return probe.getTargetIndex(entry.x, entry.y, entry.z);
		return probe.getPreferredSenderIndex(entry.x, entry.y, entry.z);
	}

	private int getLinkedCountOnPageList() {
		int c = 0;
		for(int i = 0; i < nearbyPeers.size(); i++) {
			if(isLinkedTo(nearbyPeers.get(i))) c++;
		}
		return c;
	}

	@Override
	public void onGuiClosed() {
		commitAllFields();
		probeContainer.setSlotVisibility(true, false);
		Keyboard.enableRepeatEvents(false);
		super.onGuiClosed();
	}

	@Override
	public void updateScreen() {
		super.updateScreen();
		updateSlotVisibility();
		if(nameField != null) {
			nameField.updateCursorCounter();
			String curName = probe.probeName == null ? "" : probe.probeName;
			if(!nameField.isFocused() && !curName.equals(lastSyncedName)) {
				nameField.setText(curName);
				lastSyncedName = curName;
			}
		}
		if(defaultCapField != null && slotCapField != null) {
			defaultCapField.updateCursorCounter();
			slotCapField.updateCursorCounter();
			int sel = Math.max(0, Math.min(TileEntityFluidProbe.FILTER_SLOTS - 1, probe.selectedFilterSlot));
			if(!defaultCapField.isFocused() && !slotCapField.isFocused()
					&& (probe.maxTransferPerPulse != lastSyncedDefaultCap || sel != lastSyncedSlotIdx || probe.filterCaps[sel] != lastSyncedSlotCap)) {
				syncCapFieldsFromProbe();
			}
		}
		if(searchField != null) searchField.updateCursorCounter();
		if(activeTab == TAB_LINKS && !searchMode && mc.theWorld != null && (mc.theWorld.getTotalWorldTime() % 10L == 0L)) {
			refreshNearbyPeers();
		}
		if(searchMode) {
			String q = searchField != null ? searchField.getText() : "";
			if(!q.equals(lastSearchQuery)) rebuildSearchResults();
		}
	}

	private void enterSearchMode() {
		commitAllFields();
		searchMode = true;
		searchPage = 0;
		updateSlotVisibility();
		ensureFluidCatalogBuilt();
		if(searchField != null) searchField.setFocused(true);
		rebuildSearchResults();
		playClick();
	}

	private void exitSearchMode() {
		searchMode = false;
		if(searchField != null) searchField.setFocused(false);
		updateSlotVisibility();
		playClick();
	}

	private void playClick() {
		mc.getSoundHandler().playSound(PositionedSoundRecord.func_147674_a(CLICK_SFX, 1.0F));
	}

	private void commitAllFields() {
		commitNameInput();
		commitDefaultCapInput();
		commitSlotCapInput();
	}

	private void commitNameInput() {
		if(nameField == null) return;
		String val = nameField.getText().trim();
		String cur = probe.probeName == null ? "" : probe.probeName;
		if(!val.equals(cur)) {
			NBTTagCompound data = new NBTTagCompound();
			data.setString("setName", val);
			sendControl(data);
		}
		lastSyncedName = val;
	}

	private void commitDefaultCapInput() {
		if(defaultCapField == null) return;
		String raw = defaultCapField.getText().trim();
		int val = TileEntityFluidProbe.DEFAULT_MAX_TRANSFER;
		if(!raw.isEmpty()) {
			try {
				val = Math.max(1, Math.min(TileEntityFluidProbe.HARD_MAX_TRANSFER, Integer.parseInt(raw)));
			} catch(NumberFormatException ignored) {
				val = probe.maxTransferPerPulse;
			}
		}
		defaultCapField.setText(String.valueOf(val));
		if(val != probe.maxTransferPerPulse) {
			NBTTagCompound data = new NBTTagCompound();
			data.setInteger("setMaxTransfer", val);
			sendControl(data);
		}
		lastSyncedDefaultCap = val;
	}

	private void commitSlotCapInput() {
		if(slotCapField == null) return;
		int sel = Math.max(0, Math.min(TileEntityFluidProbe.FILTER_SLOTS - 1, probe.selectedFilterSlot));
		if(probe.filterFluids[sel] == null || probe.filterFluids[sel] == Fluids.NONE) return;
		String raw = slotCapField.getText().trim();
		int val = 0;
		if(!raw.isEmpty()) {
			try {
				val = Math.max(0, Math.min(TileEntityFluidProbe.HARD_MAX_TRANSFER, Integer.parseInt(raw)));
			} catch(NumberFormatException ignored) {
				val = probe.filterCaps[sel];
			}
		}
		slotCapField.setText(String.valueOf(val));
		if(val != probe.filterCaps[sel]) {
			NBTTagCompound data = new NBTTagCompound();
			data.setInteger("setSlotCap", sel);
			data.setInteger("capVal", val);
			sendControl(data);
		}
		lastSyncedSlotCap = val;
	}

	private void sendControl(NBTTagCompound data) {
		PacketDispatcher.wrapper.sendToServer(
				new NBTControlPacket(data, probe.xCoord, probe.yCoord, probe.zCoord));
		playClick();
	}

	private void sendBoolToggle(String key) {
		NBTTagCompound data = new NBTTagCompound();
		data.setBoolean(key, true);
		sendControl(data);
	}

	private boolean inRect(int mx, int my, int x, int y, int w, int h) {
		int rx = mx - guiLeft;
		int ry = my - guiTop;
		return rx >= x && rx < x + w && ry >= y && ry < y + h;
	}

	// ==================== 全 HBM 流体索引与拼音搜索 ====================

	private static void ensureFluidCatalogBuilt() {
		if(cachedFluids != null) return;
		FluidType[] all = Fluids.getAll();
		List<FluidSearchEntry> list = new ArrayList<FluidSearchEntry>(all.length);
		for(int i = 0; i < all.length; i++) {
			FluidType ft = all[i];
			if(TileEntityFluidProbe.isForbiddenFluid(ft)) continue;
			String loc;
			try {
				loc = ft.getLocalizedName();
				if(loc == null || loc.isEmpty()) loc = ft.getName();
			} catch(Throwable t) {
				loc = ft.getName();
			}
			List<String> info = new ArrayList<String>();
			try {
				ft.addInfo(info);
			} catch(Throwable ignored) {
			}
			StringBuilder sb = new StringBuilder();
			for(int k = 0; k < info.size(); k++) {
				if(k > 0) sb.append(' ');
				sb.append(PinyinSearchHelper.stripColorLower(info.get(k)));
			}
			list.add(new FluidSearchEntry(ft, loc, sb.toString()));
		}
		cachedFluids = list;
	}

	private void rebuildSearchResults() {
		ensureFluidCatalogBuilt();
		String raw = searchField != null ? searchField.getText() : "";
		lastSearchQuery = raw;
		searchResults.clear();

		String q = raw.trim().toLowerCase(Locale.ROOT);
		if(q.isEmpty()) {
			searchResults.addAll(cachedFluids);
		} else {
			String[] tokens = q.split("\\s+");
			for(int i = 0; i < cachedFluids.size(); i++) {
				FluidSearchEntry e = cachedFluids.get(i);
				boolean ok = true;
				for(int t = 0; t < tokens.length; t++) {
					String tok = tokens[t];
					if(tok.isEmpty()) continue;
					boolean hit = e.localizedLower.contains(tok)
							|| e.internalLower.contains(tok)
							|| e.idStr.equals(tok)
							|| e.infoLower.contains(tok)
							|| PinyinSearchHelper.matchesPinyin(e.localizedSyllables, tok)
							|| PinyinSearchHelper.matchesPinyin(e.infoSyllables, tok);
					if(!hit) {
						ok = false;
						break;
					}
				}
				if(ok) searchResults.add(e);
			}
		}

		int maxPage = Math.max(0, (searchResults.size() - 1) / SEARCH_PER_PAGE);
		if(searchPage > maxPage) searchPage = maxPage;
	}

	// ==================== 键盘与鼠标事件 ====================

	@Override
	public void handleMouseInput() {
		super.handleMouseInput();
		int wheel = Mouse.getEventDWheel();
		if(wheel == 0) return;
		if(searchMode) {
			int maxPage = Math.max(0, (searchResults.size() - 1) / SEARCH_PER_PAGE);
			if(wheel < 0 && searchPage < maxPage) searchPage++;
			else if(wheel > 0 && searchPage > 0) searchPage--;
		} else if(activeTab == TAB_LINKS) {
			int maxPage = Math.max(0, (nearbyPeers.size() - 1) / LINKS_PER_PAGE);
			if(wheel < 0 && linkPage < maxPage) linkPage++;
			else if(wheel > 0 && linkPage > 0) linkPage--;
		}
	}

	public int getPanelLeft() {
		return this.guiLeft;
	}

	public int getPanelTop() {
		return this.guiTop;
	}

	@Override
	protected void keyTyped(char typedChar, int keyCode) {
		if(searchMode) {
			if(keyCode == Keyboard.KEY_ESCAPE) {
				exitSearchMode();
				return;
			}
			if(searchField != null && searchField.isFocused()) {
				if(keyCode == Keyboard.KEY_RETURN || keyCode == Keyboard.KEY_NUMPADENTER) {
					searchField.setFocused(false);
					return;
				}
				String before = searchField.getText();
				searchField.textboxKeyTyped(typedChar, keyCode);
				if(!before.equals(searchField.getText())) {
					searchPage = 0;
					rebuildSearchResults();
				}
				return;
			}
			super.keyTyped(typedChar, keyCode);
			return;
		}
		if(nameField != null && nameField.isFocused()) {
			if(keyCode == Keyboard.KEY_RETURN || keyCode == Keyboard.KEY_NUMPADENTER || keyCode == Keyboard.KEY_ESCAPE) {
				commitNameInput();
				nameField.setFocused(false);
				return;
			}
			nameField.textboxKeyTyped(typedChar, keyCode);
			return;
		}
		if(activeTab == TAB_FILTER) {
			if(handleNumericFieldKey(defaultCapField, typedChar, keyCode, true)) return;
			if(handleNumericFieldKey(slotCapField, typedChar, keyCode, false)) return;
		}
		super.keyTyped(typedChar, keyCode);
	}

	private boolean handleNumericFieldKey(GuiTextField field, char typedChar, int keyCode, boolean isDefault) {
		if(field == null || !field.isFocused()) return false;
		if(keyCode == Keyboard.KEY_RETURN || keyCode == Keyboard.KEY_NUMPADENTER || keyCode == Keyboard.KEY_ESCAPE) {
			if(isDefault) commitDefaultCapInput();
			else commitSlotCapInput();
			field.setFocused(false);
			return true;
		}
		if(Character.isDigit(typedChar)
				|| keyCode == Keyboard.KEY_BACK
				|| keyCode == Keyboard.KEY_DELETE
				|| keyCode == Keyboard.KEY_LEFT
				|| keyCode == Keyboard.KEY_RIGHT
				|| keyCode == Keyboard.KEY_HOME
				|| keyCode == Keyboard.KEY_END) {
			field.textboxKeyTyped(typedChar, keyCode);
		}
		return true;
	}

	@Override
	protected void mouseClicked(int mx, int my, int btn) {
		// 右侧 2 个蓝色外挂耳标：连接 / 过滤
		if(inRect(mx, my, SIDE_TAB_X, SIDE_TAB_LINKS_Y, SIDE_TAB_W, SIDE_TAB_H)) {
			commitAllFields();
			if(searchMode) exitSearchMode();
			activeTab = TAB_LINKS;
			updateSlotVisibility();
			refreshNearbyPeers();
			playClick();
			return;
		}
		if(inRect(mx, my, SIDE_TAB_X, SIDE_TAB_FILTER_Y, SIDE_TAB_W, SIDE_TAB_H)) {
			commitAllFields();
			if(searchMode) exitSearchMode();
			activeTab = TAB_FILTER;
			updateSlotVisibility();
			syncCapFieldsFromProbe();
			playClick();
			return;
		}

		// ===== 全流体搜索子视图点击 =====
		if(searchMode) {
			if(searchField != null) {
				searchField.mouseClicked(mx, my, btn);
				if(searchField.isFocused()) return;
			}
			if(inRect(mx, my, 144, 17, 25, 12)) {
				exitSearchMode();
				return;
			}
			int start = searchPage * SEARCH_PER_PAGE;
			for(int i = 0; i < SEARCH_PER_PAGE && start + i < searchResults.size(); i++) {
				int col = i % SEARCH_COLS;
				int row = i / SEARCH_COLS;
				int gx = SEARCH_GRID_X + col * 18;
				int gy = SEARCH_GRID_Y + row * 18;
				if(inRect(mx, my, gx, gy, 16, 16)) {
					FluidType ft = searchResults.get(start + i).fluid;
					NBTTagCompound data = new NBTTagCompound();
					data.setInteger("toggleSearchFluid", ft.getID());
					sendControl(data);
					return;
				}
			}
			int maxPage = Math.max(0, (searchResults.size() - 1) / SEARCH_PER_PAGE);
			if(inRect(mx, my, 7, 148, 24, 12) && searchPage > 0) {
				searchPage--;
				playClick();
				return;
			}
			if(inRect(mx, my, 145, 148, 24, 12) && searchPage < maxPage) {
				searchPage++;
				playClick();
				return;
			}
			return;
		}

		// ===== 输入框焦点处理 =====
		int sel = Math.max(0, Math.min(TileEntityFluidProbe.FILTER_SLOTS - 1, probe.selectedFilterSlot));
		boolean selHasFluid = probe.filterFluids[sel] != null && probe.filterFluids[sel] != Fluids.NONE;

		boolean nameWas = nameField != null && nameField.isFocused();
		boolean defWas = defaultCapField != null && defaultCapField.isFocused();
		boolean slotWas = slotCapField != null && slotCapField.isFocused();

		if(activeTab == TAB_LINKS && nameField != null) nameField.mouseClicked(mx, my, btn);
		else if(nameField != null) nameField.setFocused(false);

		if(activeTab == TAB_FILTER && defaultCapField != null) defaultCapField.mouseClicked(mx, my, btn);
		else if(defaultCapField != null) defaultCapField.setFocused(false);

		if(activeTab == TAB_FILTER && selHasFluid && slotCapField != null) slotCapField.mouseClicked(mx, my, btn);
		else if(slotCapField != null) slotCapField.setFocused(false);

		if(nameWas && !nameField.isFocused()) commitNameInput();
		if(defWas && !defaultCapField.isFocused()) commitDefaultCapInput();
		if(slotWas && !slotCapField.isFocused()) commitSlotCapInput();

		if((activeTab == TAB_LINKS && nameField != null && nameField.isFocused())
				|| (activeTab == TAB_FILTER && defaultCapField != null && defaultCapField.isFocused())
				|| (activeTab == TAB_FILTER && slotCapField != null && slotCapField.isFocused())) {
			return;
		}

		// ===== 【连接】标签页点击 =====
		if(activeTab == TAB_LINKS) {
			if(inRect(mx, my, 63, 17, 46, 12)) {
				commitAllFields();
				sendBoolToggle("toggleMode");
				refreshNearbyPeers();
				return;
			}
			if(!probe.isReceiver && !probe.targets.isEmpty() && inRect(mx, my, 141, 17, 28, 12)) {
				sendBoolToggle("unbind");
				return;
			}
			int start = linkPage * LINKS_PER_PAGE;
			int linkedTotal = getLinkedCountOnPageList();
			for(int i = 0; i < LINKS_PER_PAGE && start + i < nearbyPeers.size(); i++) {
				int ry = LINK_ROW_Y0 + i * LINK_ROW_H;
				ReachableFluidPeer entry = nearbyPeers.get(start + i);
				boolean linked = isLinkedTo(entry);
				if(inRect(mx, my, LINK_BTN_X, ry, 28, 11)) {
					NBTTagCompound data = new NBTTagCompound();
					data.setInteger("toggleLinkX", entry.x);
					data.setInteger("toggleLinkY", entry.y);
					data.setInteger("toggleLinkZ", entry.z);
					sendControl(data);
					return;
				}
				if(linked && linkedTotal > 1) {
					int idx = getLinkPriorityIndex(entry);
					if(idx > 0 && inRect(mx, my, LINK_UP_X, ry, 11, 11)) {
						NBTTagCompound data = new NBTTagCompound();
						data.setInteger("moveLinkX", entry.x);
						data.setInteger("moveLinkY", entry.y);
						data.setInteger("moveLinkZ", entry.z);
						data.setInteger("moveDir", -1);
						sendControl(data);
						return;
					}
					if(idx >= 0 && idx < linkedTotal - 1 && inRect(mx, my, LINK_DOWN_X, ry, 11, 11)) {
						NBTTagCompound data = new NBTTagCompound();
						data.setInteger("moveLinkX", entry.x);
						data.setInteger("moveLinkY", entry.y);
						data.setInteger("moveLinkZ", entry.z);
						data.setInteger("moveDir", 1);
						sendControl(data);
						return;
					}
				}
				if(btn == 0 && linked && inRect(mx, my, 8, ry, LINK_UP_X - 10, 11)) {
					if(mc.thePlayer != null && mc.theWorld != null) {
						mc.thePlayer.addChatMessage(new ChatComponentTranslation(
								"mnga.fluid_probe.chat.locate", entry.label, entry.x, entry.y, entry.z));
						ProbeHighlightRenderer.highlight(
								mc.theWorld.provider.dimensionId, entry.x, entry.y, entry.z, 3000L);
					}
					playClick();
					return;
				}
			}
			int maxPage = Math.max(0, (nearbyPeers.size() - 1) / LINKS_PER_PAGE);
			if(inRect(mx, my, 7, 100, 22, 10) && linkPage > 0) {
				linkPage--;
				playClick();
				return;
			}
			if(inRect(mx, my, 147, 100, 22, 10) && linkPage < maxPage) {
				linkPage++;
				playClick();
				return;
			}
			super.mouseClicked(mx, my, btn);
			return;
		}

		// ===== 【过滤】标签页点击（整合过滤 + 压强 + 调度/频率 + 流体识别码 + 独立上限） =====
		// Row A (y=18, h=12)
		if(inRect(mx, my, 7, 18, 34, 12))  { sendBoolToggle("toggleWhitelist"); return; }
		if(inRect(mx, my, 43, 18, 42, 12)) { sendBoolToggle("cyclePressure"); return; }
		if(!probe.isReceiver) {
			if(inRect(mx, my, 87, 18, 46, 12))  { sendBoolToggle("toggleRoundRobin"); return; }
			if(inRect(mx, my, 135, 18, 34, 12)) { sendBoolToggle("cyclePoll"); return; }
		}

		// Row B (y=36, h=16): 识别码槽位 (8,36) 由 Container 处理；右侧按钮「写入」「搜索流体」「清空」
		if(probe.identifierStack != null && inRect(mx, my, 28, 38, 28, 12)) {
			sendBoolToggle("applyIdentifier");
			return;
		}
		if(inRect(mx, my, 59, 38, 68, 12)) {
			enterSearchMode();
			return;
		}
		if(hasAnyFluidFilter() && inRect(mx, my, 130, 38, 39, 12)) {
			sendBoolToggle("clearAllFilters");
			return;
		}

		// Row C (y=57, h=16): 9 格 16×16 流体槽（左键选中以调独立上限；右键清空）
		for(int i = 0; i < TileEntityFluidProbe.FILTER_SLOTS; i++) {
			int fx = FILTER_X + i * 18;
			if(inRect(mx, my, fx, FILTER_Y, 16, 16)) {
				commitSlotCapInput();
				if(btn == 1) {
					if(probe.filterFluids[i] != null && probe.filterFluids[i] != Fluids.NONE) {
						NBTTagCompound data = new NBTTagCompound();
						data.setInteger("setSlotFluid", i);
						data.setInteger("fluidId", Fluids.NONE.getID());
						sendControl(data);
					}
				} else if(btn == 0) {
					NBTTagCompound data = new NBTTagCompound();
					data.setInteger("selectSlot", i);
					sendControl(data);
					probe.selectedFilterSlot = i;
					syncCapFieldsFromProbe();
				}
				return;
			}
		}

		// Row D (y=80/95): 快速步进按钮 - / + 调整当前槽单独上限
		if(selHasFluid) {
			boolean shift = Keyboard.isKeyDown(Keyboard.KEY_LSHIFT) || Keyboard.isKeyDown(Keyboard.KEY_RSHIFT);
			int step = shift ? 1000 : 100;
			if(inRect(mx, my, 100, 95, 16, 11)) {
				int cur = probe.filterCaps[sel] > 0 ? probe.filterCaps[sel] : probe.maxTransferPerPulse;
				int next = Math.max(0, cur - step);
				NBTTagCompound data = new NBTTagCompound();
				data.setInteger("setSlotCap", sel);
				data.setInteger("capVal", next);
				sendControl(data);
				return;
			}
			if(inRect(mx, my, 118, 95, 16, 11)) {
				int cur = probe.filterCaps[sel];
				int next = Math.min(TileEntityFluidProbe.HARD_MAX_TRANSFER, cur + step);
				NBTTagCompound data = new NBTTagCompound();
				data.setInteger("setSlotCap", sel);
				data.setInteger("capVal", next);
				sendControl(data);
				return;
			}
			if(probe.filterCaps[sel] > 0 && inRect(mx, my, 136, 95, 32, 11)) {
				NBTTagCompound data = new NBTTagCompound();
				data.setInteger("setSlotCap", sel);
				data.setInteger("capVal", 0);
				sendControl(data);
				return;
			}
		}

		super.mouseClicked(mx, my, btn);
	}

	private boolean hasAnyFluidFilter() {
		for(int i = 0; i < TileEntityFluidProbe.FILTER_SLOTS; i++) {
			if(probe.filterFluids[i] != null && probe.filterFluids[i] != Fluids.NONE) return true;
		}
		return false;
	}

	private int countFluidFilters() {
		int c = 0;
		for(int i = 0; i < TileEntityFluidProbe.FILTER_SLOTS; i++) {
			if(probe.filterFluids[i] != null && probe.filterFluids[i] != Fluids.NONE) c++;
		}
		return c;
	}

	// ==================== 背景绘制（全蓝色调） ====================

	@Override
	protected void drawGuiContainerBackgroundLayer(float partialTicks, int mx, int my) {
		GL11.glEnable(GL11.GL_TEXTURE_2D);
		GL11.glColor4f(1F, 1F, 1F, 1F);
		int x = guiLeft;
		int y = guiTop;

		Minecraft.getMinecraft().getTextureManager().bindTexture(
				(activeTab == TAB_FILTER && !searchMode) ? TEX_TRANSFER : TEX);
		this.drawTexturedModalRect(x, y, 0, 0, PANEL_W, ySize);

		// 右侧 2 个全蓝耳标：连接 / 过滤
		drawBlueSideTab(x, y + SIDE_TAB_LINKS_Y, SIDE_TAB_W, SIDE_TAB_H,
				activeTab == TAB_LINKS && !searchMode, inRect(mx, my, SIDE_TAB_X, SIDE_TAB_LINKS_Y, SIDE_TAB_W, SIDE_TAB_H));
		drawBlueSideTab(x, y + SIDE_TAB_FILTER_Y, SIDE_TAB_W, SIDE_TAB_H,
				activeTab == TAB_FILTER || searchMode, inRect(mx, my, SIDE_TAB_X, SIDE_TAB_FILTER_Y, SIDE_TAB_W, SIDE_TAB_H));

		// ===== 全流体搜索子视图背景 =====
		if(searchMode) {
			drawRect(x + 4, y + 15, x + 172, y + 192, COL_PANEL_BG);
			if(searchField != null) searchField.drawTextBox();
			drawBlueButton(x + 144, y + 17, 25, 12, inRect(mx, my, 144, 17, 25, 12), false);

			drawRect(x + 6, y + 31, x + 170, y + 142, COL_CARD_BG);
			int start = searchPage * SEARCH_PER_PAGE;
			for(int row = 0; row < SEARCH_ROWS; row++) {
				for(int col = 0; col < SEARCH_COLS; col++) {
					int idx = row * SEARCH_COLS + col;
					int gx = x + SEARCH_GRID_X + col * 18;
					int gy = y + SEARCH_GRID_Y + row * 18;
					boolean hover = inRect(mx, my, SEARCH_GRID_X + col * 18, SEARCH_GRID_Y + row * 18, 16, 16);
					boolean hasFluid = (start + idx < searchResults.size());
					boolean selected = hasFluid && probe.indexOfFluidFilter(searchResults.get(start + idx).fluid) >= 0;
					int bg = selected ? 0xFF154E5A : (hover ? 0xFF224866 : COL_SLOT_BG);
					drawRect(gx, gy, gx + 16, gy + 16, bg);
					if(hasFluid) {
						drawFluidIcon16(searchResults.get(start + idx).fluid, gx, gy);
					}
					if(selected) {
						drawHollowRect(gx, gy, 16, 16, 0xFF4CF0B8);
					} else if(hover && hasFluid) {
						drawHollowRect(gx, gy, 16, 16, 0xFF70D8FF);
					}
				}
			}

			int maxPage = Math.max(0, (searchResults.size() - 1) / SEARCH_PER_PAGE);
			boolean prevDis = searchPage <= 0;
			boolean nextDis = searchPage >= maxPage;
			drawBlueButton(x + 7, y + 148, 24, 12, !prevDis && inRect(mx, my, 7, 148, 24, 12), prevDis);
			drawBlueButton(x + 145, y + 148, 24, 12, !nextDis && inRect(mx, my, 145, 148, 24, 12), nextDis);

			GL11.glEnable(GL11.GL_TEXTURE_2D);
			GL11.glColor4f(1F, 1F, 1F, 1F);
			return;
		}

		// ===== 【连接】标签页背景 =====
		if(activeTab == TAB_LINKS) {
			boolean modeHover = inRect(mx, my, 63, 17, 46, 12);
			if(probe.isReceiver) {
				XenGuiHelper.drawHbmButton(x + 63, y + 17, 46, 12,
						0xFF0A1622, 0xFF7AE8FF, 0xFF124658, 0xFF287C94, modeHover ? 0xFF207E96 : 0xFF19667C);
			} else {
				XenGuiHelper.drawHbmButton(x + 63, y + 17, 46, 12,
						0xFF0A1622, 0xFF70B8FF, 0xFF143462, 0xFF2B60A4, modeHover ? 0xFF2860A8 : 0xFF1F4E8C);
			}
			boolean clearDis = probe.isReceiver || probe.targets.isEmpty();
			drawBlueButton(x + 141, y + 17, 28, 12, !clearDis && inRect(mx, my, 141, 17, 28, 12), clearDis);
			if(nameField != null) nameField.drawTextBox();

			drawRect(x + 6, y + 46, x + 170, y + 111, COL_PANEL_BG);
			drawRect(x + 7, y + 47, x + 169, y + 98, COL_CARD_BG);

			int start = linkPage * LINKS_PER_PAGE;
			int linkedTotal = getLinkedCountOnPageList();
			for(int i = 0; i < LINKS_PER_PAGE && start + i < nearbyPeers.size(); i++) {
				ReachableFluidPeer entry = nearbyPeers.get(start + i);
				boolean linked = isLinkedTo(entry);
				int ry = LINK_ROW_Y0 + i * LINK_ROW_H;
				if(linked && linkedTotal > 1) {
					int pIdx = getLinkPriorityIndex(entry);
					boolean upDis = pIdx <= 0;
					boolean dnDis = pIdx < 0 || pIdx >= linkedTotal - 1;
					drawBlueButton(x + LINK_UP_X, y + ry, 11, 11, !upDis && inRect(mx, my, LINK_UP_X, ry, 11, 11), upDis);
					drawBlueButton(x + LINK_DOWN_X, y + ry, 11, 11, !dnDis && inRect(mx, my, LINK_DOWN_X, ry, 11, 11), dnDis);
				}
				drawBlueToggle(x + LINK_BTN_X, y + ry, 28, 11, linked, inRect(mx, my, LINK_BTN_X, ry, 28, 11));
			}

			int maxPage = Math.max(0, (nearbyPeers.size() - 1) / LINKS_PER_PAGE);
			boolean prevDis = linkPage <= 0;
			boolean nextDis = linkPage >= maxPage;
			drawBlueButton(x + 7, y + 100, 22, 10, !prevDis && inRect(mx, my, 7, 100, 22, 10), prevDis);
			drawBlueButton(x + 147, y + 100, 22, 10, !nextDis && inRect(mx, my, 147, 100, 22, 10), nextDis);
		} else {
			// ===== 【传输】标签页背景（直接渲染独立贴图 gui_fluid_probe_transfer.png，不覆盖识别码槽与卡片底图） =====
			// Row A: 白/黑、压强、调度、频率
			drawBlueToggle(x + 7, y + 18, 34, 12, probe.whitelist, inRect(mx, my, 7, 18, 34, 12));
			drawBlueToggle(x + 43, y + 18, 42, 12, probe.pressureMode >= 0, inRect(mx, my, 43, 18, 42, 12));
			if(!probe.isReceiver) {
				drawBlueButton(x + 87, y + 18, 46, 12, inRect(mx, my, 87, 18, 46, 12), false);
				drawBlueButton(x + 135, y + 18, 34, 12, inRect(mx, my, 135, 18, 34, 12), false);
			}

			// Row B: 流体识别码凹槽 (8,36) 已绘制在 gui_fluid_probe_transfer.png 中；右侧绘制按钮「写入」「搜索流体」「清空」
			boolean idDis = (probe.identifierStack == null);
			drawBlueButton(x + 28, y + 38, 28, 12, !idDis && inRect(mx, my, 28, 38, 28, 12), idDis);
			boolean searchHover = inRect(mx, my, 59, 38, 68, 12);
			XenGuiHelper.drawHbmButton(x + 59, y + 38, 68, 12,
					0xFF0A1622, 0xFF7AE8FF, 0xFF124658, 0xFF287C94, searchHover ? 0xFF207E96 : 0xFF19667C);
			boolean clearDis = !hasAnyFluidFilter();
			drawBlueButton(x + 130, y + 38, 39, 12, !clearDis && inRect(mx, my, 130, 38, 39, 12), clearDis);

			// Row C: 9 格 16×16 流体槽
			int sel = Math.max(0, Math.min(TileEntityFluidProbe.FILTER_SLOTS - 1, probe.selectedFilterSlot));
			for(int i = 0; i < TileEntityFluidProbe.FILTER_SLOTS; i++) {
				int fx = x + FILTER_X + i * 18;
				int fy = y + FILTER_Y;
				FluidType ft = probe.filterFluids[i];
				boolean hover = inRect(mx, my, FILTER_X + i * 18, FILTER_Y, 16, 16);
				if(ft != null && ft != Fluids.NONE) {
					drawFluidIcon16(ft, fx, fy);
				}
				if(i == sel) {
					drawHollowRect(fx, fy, 16, 16, 0xFF5CE8FF);
				} else if(hover) {
					drawHollowRect(fx, fy, 16, 16, 0xFF84C2E8);
				}
			}

			// Row D: 流量上限区输入框与步进按钮（暗蓝卡片已绘制在 gui_fluid_probe_transfer.png 中）
			if(defaultCapField != null) defaultCapField.drawTextBox();
			boolean selHasFluid = probe.filterFluids[sel] != null && probe.filterFluids[sel] != Fluids.NONE;
			if(selHasFluid) {
				if(slotCapField != null) slotCapField.drawTextBox();
			} else {
				drawRect(x + 48, y + 95, x + 96, y + 106, 0xFF182838);
				drawHollowRect(x + 48, y + 95, 48, 11, 0xFF284056);
			}
			drawBlueButton(x + 100, y + 95, 16, 11, selHasFluid && inRect(mx, my, 100, 95, 16, 11), !selHasFluid);
			drawBlueButton(x + 118, y + 95, 16, 11, selHasFluid && inRect(mx, my, 118, 95, 16, 11), !selHasFluid);
			boolean resetDis = !selHasFluid || probe.filterCaps[sel] <= 0;
			drawBlueButton(x + 136, y + 95, 32, 11, !resetDis && inRect(mx, my, 136, 95, 32, 11), resetDis);
		}

		GL11.glEnable(GL11.GL_TEXTURE_2D);
		GL11.glColor4f(1F, 1F, 1F, 1F);
	}

	/** 渲染 HBM 原生 16×16 流体贴图（含自定义流体染色）。 */
	private void drawFluidIcon16(FluidType ft, int x, int y) {
		if(ft == null || ft == Fluids.NONE) return;
		GL11.glEnable(GL11.GL_TEXTURE_2D);
		GL11.glEnable(GL11.GL_BLEND);
		GL11.glBlendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA);
		int tint = ft.getTint();
		float r = ((tint >> 16) & 0xFF) / 255.0F;
		float g = ((tint >> 8) & 0xFF) / 255.0F;
		float b = (tint & 0xFF) / 255.0F;
		GL11.glColor4f(r, g, b, 1.0F);
		Minecraft.getMinecraft().getTextureManager().bindTexture(ft.getTexture());
		Tessellator t = Tessellator.instance;
		t.startDrawingQuads();
		t.addVertexWithUV(x,      y + 16, this.zLevel, 0.0D, 1.0D);
		t.addVertexWithUV(x + 16, y + 16, this.zLevel, 1.0D, 1.0D);
		t.addVertexWithUV(x + 16, y,      this.zLevel, 1.0D, 0.0D);
		t.addVertexWithUV(x,      y,      this.zLevel, 0.0D, 0.0D);
		t.draw();
		GL11.glColor4f(1F, 1F, 1F, 1F);
		GL11.glDisable(GL11.GL_BLEND);
	}

	private static void drawBlueButton(int x, int y, int w, int h, boolean hover, boolean disabled) {
		if(disabled) {
			XenGuiHelper.drawHbmButton(x, y, w, h, 0xFF0E1B28, 0xFF324C64, 0xFF182A3B, 0xFF23384C, 0xFF243A4E);
		} else {
			XenGuiHelper.drawHbmButton(x, y, w, h, 0xFF0A1622,
					hover ? 0xFF6AA4D6 : 0xFF5288B8, 0xFF1A3550, 0xFF2E5880, hover ? 0xFF3E6F9A : 0xFF305A80);
		}
	}

	private static void drawBlueToggle(int x, int y, int w, int h, boolean on, boolean hover) {
		if(on) {
			XenGuiHelper.drawHbmButton(x, y, w, h, 0xFF0A1622,
					hover ? 0xFF56E0C8 : 0xFF3CC2AC, 0xFF0E4A46, 0xFF1D7A72, hover ? 0xFF248E84 : 0xFF1B726A);
		} else {
			drawBlueButton(x, y, w, h, hover, false);
		}
	}

	private void drawBlueSideTab(int panelX, int sy, int w, int h, boolean selected, boolean hover) {
		int border = 0xFF0B151F;
		int fill = selected ? COL_PANEL_BG : (hover ? 0xFF243F57 : 0xFF1D3448);
		int hi = selected ? 0xFF4A78A0 : 0xFF345878;
		int sh = 0xFF16293B;
		int right = panelX + SIDE_TAB_X + w;
		int left = selected ? (panelX + 174) : (panelX + 176);

		drawRect(selected ? panelX + 175 : left, sy, right, sy + 1, border);
		drawRect(selected ? panelX + 175 : left, sy + h - 1, right, sy + h, border);
		drawRect(right - 1, sy, right, sy + h, border);
		drawRect(left, sy + 1, right - 1, sy + h - 1, fill);
		drawRect(selected ? panelX + 175 : left, sy + 1, right - 1, sy + 2, hi);
		drawRect(left, sy + h - 2, right - 1, sy + h - 1, sh);
		drawRect(right - 2, sy + 1, right - 1, sy + h - 1, sh);
		if(selected) {
			drawRect(right - 3, sy + 3, right - 2, sy + h - 3, 0xFF5CE8FF);
		}
	}

	private void drawSlotFrame(int x, int y, int w, int h) {
		drawRect(x, y, x + w, y + h, 0xFF16293B);
		drawRect(x + 1, y + 1, x + w, y + h, 0xFF4A78A0);
		drawRect(x + 1, y + 1, x + w - 1, y + h - 1, COL_SLOT_BG);
	}

	private void drawHollowRect(int x, int y, int w, int h, int color) {
		drawRect(x, y, x + w, y + 1, color);
		drawRect(x, y + h - 1, x + w, y + h, color);
		drawRect(x, y, x + 1, y + h, color);
		drawRect(x + w - 1, y, x + w, y + h, color);
	}

	private boolean isLinkedTo(ReachableFluidPeer entry) {
		if(entry.remoteUnloaded) return true;
		if(!probe.isReceiver && entry.peer != null && entry.peer.isReceiver) return probe.isBoundTo(entry.x, entry.y, entry.z);
		if(probe.isReceiver && entry.peer != null && !entry.peer.isReceiver) return entry.peer.isBoundTo(probe.xCoord, probe.yCoord, probe.zCoord);
		return false;
	}

	// ==================== 前景文字绘制 ====================

	@Override
	protected void drawGuiContainerForegroundLayer(int mx, int my) {
		XenGuiHelper.drawCenteredFit(fontRendererObj, XenGuiHelper.tr("mnga.probe.tab.links"),
				SIDE_TAB_X, SIDE_TAB_LINKS_Y, SIDE_TAB_W - 2, SIDE_TAB_H,
				(activeTab == TAB_LINKS && !searchMode) ? 0xFFFFFFFF : 0xFFA6CBE8);
		XenGuiHelper.drawCenteredFit(fontRendererObj, XenGuiHelper.tr("mnga.probe.tab.transfer"),
				SIDE_TAB_X, SIDE_TAB_FILTER_Y, SIDE_TAB_W - 2, SIDE_TAB_H,
				(activeTab == TAB_FILTER || searchMode) ? 0xFFFFFFFF : 0xFFA6CBE8);

		XenGuiHelper.drawCenteredFit(fontRendererObj, XenGuiHelper.tr("mnga.fluid_probe.title"), 0, 4, PANEL_W, 11, 0xFFD8F4FF);

		if(searchMode) {
			fontRendererObj.drawString(XenGuiHelper.tr("mnga.probe.search.label"), 7, 19, COL_LABEL);
			XenGuiHelper.drawCenteredFit(fontRendererObj, XenGuiHelper.tr("mnga.probe.search.back"), 144, 17, 25, 12, 0xFFE8F6FF);

			int maxPage = Math.max(0, (searchResults.size() - 1) / SEARCH_PER_PAGE);
			boolean prevDis = searchPage <= 0;
			boolean nextDis = searchPage >= maxPage;
			XenGuiHelper.drawCenteredFit(fontRendererObj, "<", 7, 148, 24, 12, prevDis ? 0xFF56748E : 0xFFE8F6FF);
			String pageInfo = (searchPage + 1) + "/" + (maxPage + 1)
					+ " (" + searchResults.size() + " | " + countFluidFilters() + "/9)";
			XenGuiHelper.drawCenteredFit(fontRendererObj, pageInfo, 33, 148, 110, 12, COL_LABEL);
			XenGuiHelper.drawCenteredFit(fontRendererObj, ">", 145, 148, 24, 12, nextDis ? 0xFF56748E : 0xFFE8F6FF);

			XenGuiHelper.drawCenteredFit(fontRendererObj, XenGuiHelper.tr("mnga.fluid_probe.search.hint"), 6, 168, 164, 11, 0xFFA8CFE8);
			restoreGlForItems();
			return;
		}

		if(activeTab == TAB_LINKS) {
			XenGuiHelper.drawCenteredFit(fontRendererObj, getStateText(), 7, 16, 54, 14, getStateColor());
			XenGuiHelper.drawCenteredFit(fontRendererObj,
					XenGuiHelper.tr(probe.isReceiver ? "mnga.probe.mode.recv" : "mnga.probe.mode.send"),
					63, 17, 46, 12, 0xFFFFFFFF);
			boolean clearDis = probe.isReceiver || probe.targets.isEmpty();
			XenGuiHelper.drawCenteredFit(fontRendererObj, XenGuiHelper.tr("mnga.probe.btn.clear"),
					141, 17, 28, 12, clearDis ? 0xFF56748E : 0xFFE8F6FF);
			fontRendererObj.drawString(XenGuiHelper.tr("mnga.probe.label.name"), 7, 35, COL_LABEL);

			if(nearbyPeers.isEmpty()) {
				String emptyMsg = XenGuiHelper.tr(probe.isReceiver ? "mnga.fluid_probe.links.none_send" : "mnga.fluid_probe.links.none_recv");
				XenGuiHelper.drawCenteredFit(fontRendererObj, emptyMsg, 7, 67, 162, 12, 0xFF8AB4D0);
			} else {
				int start = linkPage * LINKS_PER_PAGE;
				int linkedTotal = getLinkedCountOnPageList();
				for(int i = 0; i < LINKS_PER_PAGE && start + i < nearbyPeers.size(); i++) {
					ReachableFluidPeer entry = nearbyPeers.get(start + i);
					boolean linked = isLinkedTo(entry);
					int ry = LINK_ROW_Y0 + i * LINK_ROW_H;
					int color = !entry.reachable ? 0xFFFF8866 : (entry.remoteUnloaded ? 0xFF88D4FF : (linked ? 0xFF5CE8C8 : 0xFFD8EEFF));

					int pIdx = linked ? getLinkPriorityIndex(entry) : -1;
					String prefix = (linked && pIdx >= 0) ? ("#" + (pIdx + 1) + " ") : "";
					String label = prefix + entry.label;
					int labelWidth = LINK_METRICS_X - LINK_LABEL_X - 2;
					if(fontRendererObj.getStringWidth(label) > labelWidth) {
						String ellipsis = "...";
						label = fontRendererObj.trimStringToWidth(label, Math.max(8, labelWidth - fontRendererObj.getStringWidth(ellipsis))) + ellipsis;
					}
					fontRendererObj.drawString(label, LINK_LABEL_X, ry + 2, color);

					String metrics = Math.round(entry.distance) + "m" + (entry.remoteUnloaded ? "·?" : (entry.reachable ? ("·" + entry.relayCount) : "×"));
					XenGuiHelper.drawCenteredFit(fontRendererObj, metrics, LINK_METRICS_X, ry, LINK_UP_X - LINK_METRICS_X - 2, 11, color);

					if(linked && linkedTotal > 1) {
						boolean upDis = pIdx <= 0;
						boolean dnDis = pIdx < 0 || pIdx >= linkedTotal - 1;
						XenGuiHelper.drawCenteredFit(fontRendererObj, "▲", LINK_UP_X, ry, 11, 11, upDis ? 0xFF56748E : 0xFFE8F6FF);
						XenGuiHelper.drawCenteredFit(fontRendererObj, "▼", LINK_DOWN_X, ry, 11, 11, dnDis ? 0xFF56748E : 0xFFE8F6FF);
					}
					XenGuiHelper.drawCenteredFit(fontRendererObj,
							XenGuiHelper.tr(linked ? "mnga.probe.btn.linked" : "mnga.probe.btn.link"),
							LINK_BTN_X, ry, 28, 11, 0xFFFFFFFF);
				}
			}

			int maxPage = Math.max(0, (nearbyPeers.size() - 1) / LINKS_PER_PAGE);
			boolean prevDis = linkPage <= 0;
			boolean nextDis = linkPage >= maxPage;
			XenGuiHelper.drawCenteredFit(fontRendererObj, "<", 7, 100, 22, 10, prevDis ? 0xFF56748E : 0xFFE8F6FF);
			XenGuiHelper.drawCenteredFit(fontRendererObj, (linkPage + 1) + "/" + (maxPage + 1), 32, 100, 112, 10, COL_LABEL);
			XenGuiHelper.drawCenteredFit(fontRendererObj, ">", 147, 100, 22, 10, nextDis ? 0xFF56748E : 0xFFE8F6FF);
		} else {
			// ===== 【过滤】标签页前景 =====
			XenGuiHelper.drawCenteredFit(fontRendererObj,
					XenGuiHelper.tr(probe.whitelist ? "mnga.probe.btn.whitelist" : "mnga.probe.btn.blacklist"),
					7, 18, 34, 12, 0xFFFFFFFF);
			String presTxt = probe.pressureMode < 0
					? XenGuiHelper.tr("mnga.fluid_probe.btn.pressure_auto")
					: (probe.pressureMode + " PU");
			XenGuiHelper.drawCenteredFit(fontRendererObj, presTxt, 43, 18, 42, 12, 0xFFFFFFFF);
			if(!probe.isReceiver) {
				XenGuiHelper.drawCenteredFit(fontRendererObj,
						XenGuiHelper.tr(probe.roundRobin ? "mnga.probe.btn.rr" : "mnga.probe.btn.priority"),
						87, 18, 46, 12, 0xFFE8F6FF);
				XenGuiHelper.drawCenteredFit(fontRendererObj, probe.pollInterval + "t", 135, 18, 34, 12, 0xFFE8F6FF);
			}

			boolean idDis = (probe.identifierStack == null);
			XenGuiHelper.drawCenteredFit(fontRendererObj, XenGuiHelper.tr("mnga.fluid_probe.btn.apply_id"),
					28, 38, 28, 12, idDis ? 0xFF56748E : 0xFFE8F6FF);
			XenGuiHelper.drawCenteredFit(fontRendererObj, XenGuiHelper.tr("mnga.fluid_probe.btn.search"),
					59, 38, 68, 12, 0xFFFFFFFF);
			boolean clearDis = !hasAnyFluidFilter();
			XenGuiHelper.drawCenteredFit(fontRendererObj, XenGuiHelper.tr("mnga.probe.btn.clear"),
					130, 38, 39, 12, clearDis ? 0xFF56748E : 0xFFE8F6FF);

			// 9 格流体槽上的独立上限微型数字角标
			for(int i = 0; i < TileEntityFluidProbe.FILTER_SLOTS; i++) {
				FluidType ft = probe.filterFluids[i];
				int cap = probe.filterCaps[i];
				if(ft != null && ft != Fluids.NONE && cap > 0) {
					String tag = formatShortMb(cap);
					GL11.glPushMatrix();
					GL11.glScalef(0.5F, 0.5F, 1.0F);
					int tx = (FILTER_X + i * 18 + 15) * 2 - fontRendererObj.getStringWidth(tag);
					int ty = (FILTER_Y + 11) * 2;
					fontRendererObj.drawStringWithShadow(tag, tx, ty, 0xFFFFEE88);
					GL11.glPopMatrix();
				}
			}

			// Row D 文字标签与步进按钮
			int sel = Math.max(0, Math.min(TileEntityFluidProbe.FILTER_SLOTS - 1, probe.selectedFilterSlot));
			boolean selHasFluid = probe.filterFluids[sel] != null && probe.filterFluids[sel] != Fluids.NONE;

			fontRendererObj.drawString(XenGuiHelper.tr("mnga.fluid_probe.label.default_cap"), 10, 82, 0xFFB8DCF5);
			fontRendererObj.drawString("mB", 100, 82, 0xFF8AB4D0);

			fontRendererObj.drawString(XenGuiHelper.tr("mnga.fluid_probe.label.slot_cap"), 10, 97, selHasFluid ? 0xFF7AE8FF : 0xFF56748E);
			XenGuiHelper.drawCenteredFit(fontRendererObj, "-", 100, 95, 16, 11, selHasFluid ? 0xFFE8F6FF : 0xFF56748E);
			XenGuiHelper.drawCenteredFit(fontRendererObj, "+", 118, 95, 16, 11, selHasFluid ? 0xFFE8F6FF : 0xFF56748E);
			boolean resetDis = !selHasFluid || probe.filterCaps[sel] <= 0;
			XenGuiHelper.drawCenteredFit(fontRendererObj, XenGuiHelper.tr("mnga.fluid_probe.btn.reset_cap"),
					136, 95, 32, 11, resetDis ? 0xFF56748E : 0xFFE8F6FF);
		}

		restoreGlForItems();
	}

	private static String formatShortMb(int mb) {
		if(mb >= 1000000) return (mb / 1000000) + "M";
		if(mb >= 1000) return (mb / 1000) + "k";
		return String.valueOf(mb);
	}

	private void restoreGlForItems() {
		GL11.glEnable(GL11.GL_TEXTURE_2D);
		GL11.glColor4f(1F, 1F, 1F, 1F);
		RenderHelper.enableGUIStandardItemLighting();
	}

	// ==================== 悬停提示（调用 HBM 原生流体完整信息框） ====================

	@Override
	public void drawScreen(int mx, int my, float partialTicks) {
		super.drawScreen(mx, my, partialTicks);
		List<String> tip = new ArrayList<String>();
		FluidType hoveredFluid = null;

		if(inRect(mx, my, SIDE_TAB_X, SIDE_TAB_LINKS_Y, SIDE_TAB_W, SIDE_TAB_H)) {
			tip.add(XenGuiHelper.tr("mnga.probe.tip.tab_links"));
		} else if(inRect(mx, my, SIDE_TAB_X, SIDE_TAB_FILTER_Y, SIDE_TAB_W, SIDE_TAB_H)) {
			tip.add(XenGuiHelper.tr("mnga.fluid_probe.tip.tab_filter"));
		} else if(searchMode) {
			int start = searchPage * SEARCH_PER_PAGE;
			for(int i = 0; i < SEARCH_PER_PAGE && start + i < searchResults.size(); i++) {
				int col = i % SEARCH_COLS;
				int row = i / SEARCH_COLS;
				if(inRect(mx, my, SEARCH_GRID_X + col * 18, SEARCH_GRID_Y + row * 18, 16, 16)) {
					hoveredFluid = searchResults.get(start + i).fluid;
					buildFluidTooltip(tip, hoveredFluid, -1, true);
					break;
				}
			}
		} else if(activeTab == TAB_LINKS) {
			int start = linkPage * LINKS_PER_PAGE;
			int linkedTotal = getLinkedCountOnPageList();
			for(int i = 0; i < LINKS_PER_PAGE && start + i < nearbyPeers.size(); i++) {
				int ry = LINK_ROW_Y0 + i * LINK_ROW_H;
				ReachableFluidPeer entry = nearbyPeers.get(start + i);
				boolean linked = isLinkedTo(entry);
				if(linked && linkedTotal > 1 && (inRect(mx, my, LINK_UP_X, ry, 11, 11) || inRect(mx, my, LINK_DOWN_X, ry, 11, 11))) {
					tip.add(XenGuiHelper.tr("mnga.probe.tip.priority_order.1"));
					tip.add(XenGuiHelper.tr("mnga.probe.tip.priority_order.2"));
					break;
				}
				if(inRect(mx, my, 7, ry, 162, 11)) {
					tip.add(entry.label);
					if(entry.peer != null && entry.peer.probeName != null && !entry.peer.probeName.trim().isEmpty()) {
						tip.add("§7(" + entry.x + ", " + entry.y + ", " + entry.z + ")");
					}
					if(entry.remoteUnloaded) tip.add("§b" + XenGuiHelper.tr("mnga.probe.links.remote_far"));
					else if(!entry.reachable) tip.add("§c" + XenGuiHelper.tr("mnga.probe.links.no_route"));
					if(linked) tip.add(XenGuiHelper.tr("mnga.probe.links.click_locate"));
					break;
				}
			}
		} else {
			// 【过滤】页悬停
			if(inRect(mx, my, 43, 18, 42, 12)) {
				tip.add(XenGuiHelper.tr("mnga.fluid_probe.tip.pressure.1"));
				tip.add(XenGuiHelper.tr("mnga.fluid_probe.tip.pressure.2"));
			} else if(!probe.isReceiver && inRect(mx, my, 135, 18, 34, 12)) {
				tip.add(XenGuiHelper.tr("mnga.probe.tip.poll"));
			} else if(inRect(mx, my, ContainerFluidProbe.ID_SLOT_X, ContainerFluidProbe.ID_SLOT_Y, 16, 16) && probe.identifierStack == null) {
				tip.add(XenGuiHelper.tr("mnga.fluid_probe.tip.id_slot.1"));
				tip.add(XenGuiHelper.tr("mnga.fluid_probe.tip.id_slot.2"));
			} else if(inRect(mx, my, 48, 80, 48, 11)) {
				tip.add(XenGuiHelper.tr("mnga.fluid_probe.tip.default_cap"));
			} else if(inRect(mx, my, 48, 95, 86, 11)) {
				tip.add(XenGuiHelper.tr(probe.isReceiver ? "mnga.fluid_probe.tip.slot_cap_recv.1" : "mnga.fluid_probe.tip.slot_cap_send.1"));
				tip.add(XenGuiHelper.tr(probe.isReceiver ? "mnga.fluid_probe.tip.slot_cap_recv.2" : "mnga.fluid_probe.tip.slot_cap_send.2"));
			} else {
				for(int i = 0; i < TileEntityFluidProbe.FILTER_SLOTS; i++) {
					if(inRect(mx, my, FILTER_X + i * 18, FILTER_Y, 16, 16)) {
						FluidType ft = probe.filterFluids[i];
						if(ft != null && ft != Fluids.NONE) {
							hoveredFluid = ft;
							buildFluidTooltip(tip, ft, i, false);
						} else {
							tip.add(XenGuiHelper.tr("mnga.fluid_probe.tip.empty_slot"));
						}
						break;
					}
				}
			}
		}

		if(!tip.isEmpty()) {
			if(hoveredFluid != null) {
				GUIElements.drawHoveringTextFluid(tip, mx, my, fontRendererObj, itemRender, this.width, this.height, hoveredFluid);
			} else {
				drawHoveringText(tip, mx, my, fontRendererObj);
			}
		}
	}

	private void buildFluidTooltip(List<String> tip, FluidType ft, int slotIdx, boolean inSearch) {
		tip.add(ft.getLocalizedName() + EnumChatFormatting.DARK_GRAY + " (#" + ft.getID() + " " + ft.getName() + ")");
		if(probe.pressureMode >= 0) {
			tip.add(EnumChatFormatting.AQUA + XenGuiHelper.tr("mnga.fluid_probe.tip.active_pressure", probe.pressureMode));
		}
		ft.addInfo(tip);
		if(slotIdx >= 0) {
			int cap = probe.filterCaps[slotIdx];
			if(cap > 0) {
				tip.add(EnumChatFormatting.YELLOW + XenGuiHelper.tr(
						probe.isReceiver ? "mnga.fluid_probe.tip.custom_cap_recv" : "mnga.fluid_probe.tip.custom_cap_send", cap));
			} else {
				tip.add(EnumChatFormatting.GRAY + XenGuiHelper.tr("mnga.fluid_probe.tip.using_default_cap", probe.maxTransferPerPulse));
			}
			tip.add(XenGuiHelper.tr("mnga.fluid_probe.tip.slot_ops"));
		} else if(inSearch) {
			boolean added = probe.indexOfFluidFilter(ft) >= 0;
			tip.add(added ? XenGuiHelper.tr("mnga.fluid_probe.search.state_on") : XenGuiHelper.tr("mnga.fluid_probe.search.state_off"));
		}
	}

	private String getStateText() {
		if(probe.isReceiver) {
			return XenGuiHelper.tr(probe.hasActiveSender ? "mnga.probe.state.recv_locked" : "mnga.probe.state.recv_idle");
		}
		switch(probe.state) {
			case TileEntityFluidProbe.STATE_IDLE: return XenGuiHelper.tr("mnga.probe.state.idle");
			case TileEntityFluidProbe.STATE_ALIGNING: return XenGuiHelper.tr("mnga.probe.state.aligning");
			case TileEntityFluidProbe.STATE_FIRING: return XenGuiHelper.tr("mnga.probe.state.firing");
			case TileEntityFluidProbe.STATE_OUT_OF_RANGE: return XenGuiHelper.tr("mnga.probe.state.out_of_range");
			case TileEntityFluidProbe.STATE_BLIND_SPOT: return XenGuiHelper.tr("mnga.probe.state.blind_spot");
			case TileEntityFluidProbe.STATE_TARGET_FULL: return XenGuiHelper.tr("mnga.probe.state.target_full");
			case TileEntityFluidProbe.STATE_UNBOUND:
			default: return XenGuiHelper.tr("mnga.probe.state.unbound");
		}
	}

	private int getStateColor() {
		if(probe.isReceiver) {
			return probe.hasActiveSender ? 0xFF66F0FF : 0xFF5CE8C8;
		}
		switch(probe.state) {
			case TileEntityFluidProbe.STATE_IDLE: return 0xFF5CE8C8;
			case TileEntityFluidProbe.STATE_ALIGNING: return 0xFFFFE066;
			case TileEntityFluidProbe.STATE_FIRING: return 0xFF66F0FF;
			case TileEntityFluidProbe.STATE_TARGET_FULL: return 0xFFFFBB44;
			default: return 0xFFFF6666;
		}
	}
}
