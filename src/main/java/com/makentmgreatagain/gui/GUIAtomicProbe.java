package com.makentmgreatagain.gui;

import com.hbm.inventory.gui.GuiInfoContainer;
import com.hbm.packet.PacketDispatcher;
import com.hbm.packet.toserver.NBTControlPacket;
import com.makentmgreatagain.MakeNTMGreatAgain;
import com.makentmgreatagain.client.ProbeHighlightRenderer;
import com.makentmgreatagain.inventory.ContainerAtomicProbe;
import com.makentmgreatagain.tileentity.DeliveryRelayNetwork;
import com.makentmgreatagain.tileentity.DeliveryRelayNetwork.ReachablePeer;
import com.makentmgreatagain.tileentity.TileEntityAtomicProbe;
import cpw.mods.fml.common.registry.GameData;
import net.minecraft.client.Minecraft;
import net.minecraft.client.audio.PositionedSoundRecord;
import net.minecraft.client.gui.GuiTextField;
import net.minecraft.client.renderer.RenderHelper;
import net.minecraft.creativetab.CreativeTabs;
import net.minecraft.entity.player.InventoryPlayer;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;
import net.minecraft.util.ChatComponentTranslation;
import net.minecraft.util.ResourceLocation;
import net.minecraftforge.oredict.OreDictionary;
import org.lwjgl.input.Keyboard;
import org.lwjgl.input.Mouse;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL12;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.Iterator;
import java.util.List;
import java.util.Locale;

/**
 * 投送探头 GUI（176×196 主面板 + 右侧 2 个 HBM 金属风格外挂耳标）：
 * <ul>
 *   <li><b>默认页【连接】</b>：无任何过滤元素，仅显示收发连接列表（已连接置顶且支持 ▲/▼ 调整收发优先级）、名称与收发参数条。</li>
 *   <li><b>右侧页【过滤】</b>：一行精简规则开关（白/黑、Meta、NBT、矿辞、定量）+ 9 格快捷放入槽 + 高级过滤库入口。</li>
 *   <li><b>全窗子视图【搜索添加】</b>：临时隐藏背包，提供 9×6 物品网格与全能搜索（中文名/注册名/ID:Meta/矿辞），支持全选、反选、仅看已选及悬停属性详情。</li>
 * </ul>
 */
public class GUIAtomicProbe extends GuiInfoContainer {

	private static final ResourceLocation TEX = new ResourceLocation(
			MakeNTMGreatAgain.MODID, "textures/gui/gui_atomic_probe.png");
	private static final ResourceLocation CLICK_SFX = new ResourceLocation("gui.button.press");

	private static final int TAB_LINKS = 0;
	private static final int TAB_FILTER = 1;
	private static final int TAB_TRANSFER = 2;

	// 主面板有效宽度（176），xSize 含右侧 26px 耳标区使 NEI 自动退让不遮挡耳标
	private static final int PANEL_W = 176;
	private static final int SIDE_TAB_X = 174;
	private static final int SIDE_TAB_W = 28;
	private static final int SIDE_TAB_H = 22;
	private static final int SIDE_TAB_LINKS_Y = 14;
	private static final int SIDE_TAB_FILTER_Y = 38;
	private static final int SIDE_TAB_TRANSFER_Y = 62;

	// 连接列表参数（连接页独占主内容区，宽裕显示 4 行）
	private static final int LINKS_PER_PAGE = 4;
	private static final int LINK_ROW_Y0 = 49;
	private static final int LINK_ROW_H = 12;
	private static final int LINK_LABEL_X = 10;
	private static final int LINK_METRICS_X = 76;
	private static final int LINK_UP_X = 114;
	private static final int LINK_DOWN_X = 126;
	private static final int LINK_BTN_X = 139;

	// 过滤槽坐标（与 gui_atomic_probe.png 严格重合）
	private static final int FILTER_X = 8;
	private static final int FILTER_Y = 57;

	// 搜索子视图网格参数（9×6 = 54 格）
	private static final int SEARCH_COLS = 9;
	private static final int SEARCH_ROWS = 6;
	private static final int SEARCH_PER_PAGE = SEARCH_COLS * SEARCH_ROWS;
	private static final int SEARCH_GRID_X = 8;
	private static final int SEARCH_GRID_Y = 33;

	// 客户端全物品搜索索引（惰性构建一次并复用，毫秒级过滤）
	private static List<SearchEntry> cachedCatalog = null;

	private static final class SearchEntry {
		final ItemStack stack;
		final String displayName;
		final String displayLower;
		final String[] displaySyllables;
		final String tooltipLower;
		final String[] tooltipSyllables;
		final String regName;
		final String regLower;
		final String idMeta;
		final String[] oreNames;
		final String oreJoinedLower;

		SearchEntry(ItemStack stack, String displayName, String tooltipLower, String regName, String idMeta, String[] oreNames) {
			this.stack = stack;
			this.displayName = displayName;
			this.displayLower = PinyinSearchHelper.stripColorLower(displayName);
			this.displaySyllables = PinyinSearchHelper.toSyllables(this.displayLower);
			this.tooltipLower = tooltipLower;
			this.tooltipSyllables = PinyinSearchHelper.toSyllables(tooltipLower);
			this.regName = regName;
			this.regLower = regName.toLowerCase(Locale.ROOT);
			this.idMeta = idMeta;
			this.oreNames = oreNames;
			StringBuilder sb = new StringBuilder();
			for(int i = 0; i < oreNames.length; i++) {
				if(i > 0) sb.append(' ');
				sb.append(oreNames[i].toLowerCase(Locale.ROOT));
			}
			this.oreJoinedLower = sb.toString();
		}
	}

	private final TileEntityAtomicProbe probe;
	private final ContainerAtomicProbe probeContainer;

	private GuiTextField nameField;
	private GuiTextField maxSendField;
	private GuiTextField defaultLimitField;
	private GuiTextField searchField;

	private String lastSyncedName = "";
	private int lastSyncedMaxSend = -1;
	private int lastSyncedLimitVal = -1;
	private boolean lastSyncedReceiver = false;

	private int activeTab = TAB_LINKS;
	private boolean searchMode = false;
	private boolean selectedOnly = false;

	private int linkPage = 0;
	private final List<ReachablePeer> nearbyPeers = new ArrayList<ReachablePeer>();

	private int searchPage = 0;
	private String lastSearchQuery = "\u0000";
	private boolean lastSelectedOnly = false;
	private int lastNbtFilterCount = -1;
	private final List<SearchEntry> searchResults = new ArrayList<SearchEntry>();

	public GUIAtomicProbe(InventoryPlayer invPlayer, TileEntityAtomicProbe probe) {
		super(new ContainerAtomicProbe(invPlayer, probe));
		this.probe = probe;
		this.probeContainer = (ContainerAtomicProbe) this.inventorySlots;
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
		this.nameField.setTextColor(0xFFE8F4F8);
		this.lastSyncedName = probe.probeName == null ? "" : probe.probeName;
		this.nameField.setText(this.lastSyncedName);

		this.maxSendField = new GuiTextField(this.fontRendererObj, guiLeft + 62, guiTop + 62, 46, 13);
		this.maxSendField.setMaxStringLength(3);
		this.maxSendField.setEnableBackgroundDrawing(true);
		this.maxSendField.setTextColor(0xFFE8F4F8);

		this.defaultLimitField = new GuiTextField(this.fontRendererObj, guiLeft + 122, guiTop + 39, 46, 11);
		this.defaultLimitField.setMaxStringLength(5);
		this.defaultLimitField.setEnableBackgroundDrawing(true);
		this.defaultLimitField.setTextColor(0xFFE8F4F8);

		this.searchField = new GuiTextField(this.fontRendererObj, guiLeft + 30, guiTop + 17, 111, 12);
		this.searchField.setMaxStringLength(48);
		this.searchField.setEnableBackgroundDrawing(true);
		this.searchField.setTextColor(0xFFE8F4F8);

		probeContainer.setInventoryVisible(!searchMode);
		syncFieldsFromProbe();
		refreshNearbyPeers();
		if(searchMode) {
			rebuildSearchResults();
		}
	}

	private void syncFieldsFromProbe() {
		this.lastSyncedReceiver = probe.isReceiver;
		this.lastSyncedMaxSend = probe.maxSendPerPulse;
		this.maxSendField.xPosition = guiLeft + 62;
		this.maxSendField.yPosition = guiTop + 62;
		this.maxSendField.width = 46;
		this.maxSendField.setText(String.valueOf(this.lastSyncedMaxSend));

		this.lastSyncedLimitVal = probe.getGlobalLimitValue();
		if(this.defaultLimitField != null) {
			this.defaultLimitField.setMaxStringLength(probe.isReceiver ? 5 : 3);
			this.defaultLimitField.setText(String.valueOf(this.lastSyncedLimitVal));
		}
	}

	/** 刷新范围内对端列表：已连接置顶并严格按当前探头优先级顺序（谁在上优先发/收谁），未连接按距离排在下方。 */
	private void refreshNearbyPeers() {
		nearbyPeers.clear();
		nearbyPeers.addAll(DeliveryRelayNetwork.findReachablePeers(probe));
		Collections.sort(nearbyPeers, new Comparator<ReachablePeer>() {
			@Override
			public int compare(ReachablePeer a, ReachablePeer b) {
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

	private int getLinkPriorityIndex(ReachablePeer entry) {
		if(!probe.isReceiver) {
			return probe.getTargetIndex(entry.x, entry.y, entry.z);
		}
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
		probeContainer.setInventoryVisible(true);
		Keyboard.enableRepeatEvents(false);
		super.onGuiClosed();
	}

	@Override
	public void updateScreen() {
		super.updateScreen();
		if(nameField != null) {
			nameField.updateCursorCounter();
			String curName = probe.probeName == null ? "" : probe.probeName;
			if(!nameField.isFocused() && !curName.equals(lastSyncedName)) {
				nameField.setText(curName);
				lastSyncedName = curName;
			}
		}
		if(probe.isReceiver && activeTab == TAB_TRANSFER) {
			activeTab = TAB_LINKS;
		}
		if(maxSendField != null) {
			maxSendField.updateCursorCounter();
			if(!maxSendField.isFocused()
					&& (probe.maxSendPerPulse != lastSyncedMaxSend || probe.isReceiver != lastSyncedReceiver)) {
				syncFieldsFromProbe();
			}
		}
		if(defaultLimitField != null) {
			defaultLimitField.updateCursorCounter();
			if(searchMode || activeTab != TAB_FILTER || !probe.batchMode) {
				defaultLimitField.setFocused(false);
			}
			if(!defaultLimitField.isFocused()
					&& (probe.getGlobalLimitValue() != lastSyncedLimitVal || probe.isReceiver != lastSyncedReceiver)) {
				syncFieldsFromProbe();
			}
		}
		if(searchField != null) {
			searchField.updateCursorCounter();
		}
		if(activeTab == TAB_LINKS && !searchMode && mc.theWorld != null && (mc.theWorld.getTotalWorldTime() % 10L == 0L)) {
			refreshNearbyPeers();
		}
		if(searchMode) {
			String q = searchField != null ? searchField.getText() : "";
			if(!q.equals(lastSearchQuery) || selectedOnly != lastSelectedOnly
					|| (selectedOnly && probe.nbtFilters.size() != lastNbtFilterCount)) {
				rebuildSearchResults();
			}
		}
	}

	private void enterSearchMode(boolean onlySelected) {
		commitAllFields();
		searchMode = true;
		selectedOnly = onlySelected;
		searchPage = 0;
		probeContainer.setInventoryVisible(false);
		ensureCatalogBuilt();
		if(searchField != null) {
			if(onlySelected) searchField.setText("");
			searchField.setFocused(!onlySelected);
		}
		rebuildSearchResults();
		playClick();
	}

	private void exitSearchMode() {
		searchMode = false;
		if(searchField != null) searchField.setFocused(false);
		probeContainer.setInventoryVisible(true);
		playClick();
	}

	private void playClick() {
		mc.getSoundHandler().playSound(PositionedSoundRecord.func_147674_a(CLICK_SFX, 1.0F));
	}

	private void commitAllFields() {
		commitNameInput();
		commitMaxSendInput();
		commitDefaultLimitInput();
	}

	private void commitDefaultLimitInput() {
		if(defaultLimitField == null) return;
		String raw = defaultLimitField.getText().trim();
		int max = probe.getMaxLimitForCurrentMode();
		int cur = probe.getGlobalLimitValue();
		int val = 0;
		if(!raw.isEmpty()) {
			try {
				val = Math.max(0, Math.min(max, Integer.parseInt(raw)));
			} catch(NumberFormatException ignored) {
				val = cur;
			}
		}
		defaultLimitField.setText(String.valueOf(val));
		if(val != cur) {
			NBTTagCompound data = new NBTTagCompound();
			data.setInteger("setLimitValue", val);
			sendControl(data);
		}
		lastSyncedLimitVal = val;
	}

	private void sendSetNbtFilterCount(ItemStack stack, int count) {
		if(stack == null) return;
		NBTTagCompound data = new NBTTagCompound();
		NBTTagCompound itemTag = new NBTTagCompound();
		stack.writeToNBT(itemTag);
		data.setTag("setNbtFilterCountItem", itemTag);
		data.setInteger("setNbtFilterCount", Math.max(0, Math.min(probe.getMaxLimitForCurrentMode(), count)));
		sendControl(data);
	}

	private static boolean isShiftDown() {
		return Keyboard.isKeyDown(Keyboard.KEY_LSHIFT) || Keyboard.isKeyDown(Keyboard.KEY_RSHIFT);
	}

	private static boolean isCtrlDown() {
		return Keyboard.isKeyDown(Keyboard.KEY_LCONTROL) || Keyboard.isKeyDown(Keyboard.KEY_RCONTROL);
	}

	private static String formatCompactCount(int n) {
		if(n < 1000) return String.valueOf(n);
		if(n < 10000) {
			int k10 = n / 100;
			if(k10 % 10 == 0) return (k10 / 10) + "k";
			return (k10 / 10) + "." + (k10 % 10) + "k";
		}
		return (n / 1000) + "k";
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

	private void commitMaxSendInput() {
		if(maxSendField == null || probe.isReceiver) return;
		String raw = maxSendField.getText().trim();
		int val = TileEntityAtomicProbe.DEFAULT_MAX_SEND;
		if(!raw.isEmpty()) {
			try {
				val = Math.max(1, Math.min(TileEntityAtomicProbe.HARD_MAX_SEND, Integer.parseInt(raw)));
			} catch(NumberFormatException ignored) {
				val = probe.maxSendPerPulse;
			}
		}
		maxSendField.setText(String.valueOf(val));
		if(val != probe.maxSendPerPulse) {
			NBTTagCompound data = new NBTTagCompound();
			data.setInteger("setMaxSend", val);
			sendControl(data);
		}
		lastSyncedMaxSend = val;
	}

	private void sendControl(NBTTagCompound data) {
		PacketDispatcher.wrapper.sendToServer(
				new NBTControlPacket(data, probe.xCoord, probe.yCoord, probe.zCoord));
		playClick();
	}

	private boolean inRect(int mx, int my, int x, int y, int w, int h) {
		int rx = mx - guiLeft;
		int ry = my - guiTop;
		return rx >= x && rx < x + w && ry >= y && ry < y + h;
	}

	// ==================== 全能物品搜索索引 ====================

	private static boolean catalogIncludedNei = false;
	private static java.util.Set<String> catalogSeenKeys = null;

	@SuppressWarnings("unchecked")
	private static void ensureCatalogBuilt() {
		if(cachedCatalog == null) {
			List<SearchEntry> list = new ArrayList<SearchEntry>(8192);
			java.util.Set<String> seen = new java.util.HashSet<String>(8192);
			Iterator<?> it = Item.itemRegistry.iterator();
			while(it.hasNext()) {
				Item item = (Item) it.next();
				if(item == null) continue;
				List<ItemStack> subs = new ArrayList<ItemStack>();
				try {
					CreativeTabs tab = item.getCreativeTab();
					item.getSubItems(item, tab, subs);
				} catch(Throwable ignored) {
				}
				// HBM 基岩矿石 getSubItems 仅返回原矿（BASE），补全全部加工品级（主产物/硫酸/溶剂/焙烧等）
				appendBedrockOreVariants(item, subs);
				if(subs.isEmpty()) {
					subs.add(new ItemStack(item, 1, 0));
				}
				String reg = GameData.getItemRegistry().getNameForObject(item);
				if(reg == null) reg = "";
				int numId = Item.getIdFromItem(item);
				for(int i = 0; i < subs.size(); i++) {
					addCatalogStack(list, seen, subs.get(i), reg, numId);
				}
			}
			cachedCatalog = list;
			catalogSeenKeys = seen;
			catalogIncludedNei = false;
		}

		// 若安装 NEI（含 NTM: Space 航天版多星球基岩矿等 NEI 独占子项），自动并入 ItemList.items
		if(!catalogIncludedNei && catalogSeenKeys != null) {
			catalogIncludedNei = appendNeiCatalogItems(cachedCatalog, catalogSeenKeys);
		}
	}

	private static void addCatalogStack(List<SearchEntry> list, java.util.Set<String> seen, ItemStack st, String reg, int numId) {
		if(st == null || st.getItem() == null) return;
		int dmg = st.getItemDamage();
		String key = numId + ":" + dmg + ":" + (st.hasTagCompound() ? st.getTagCompound().hashCode() : 0);
		if(!seen.add(key)) return;

		ItemStack copy = st.copy();
		copy.stackSize = 1;
		String disp;
		try {
			disp = copy.getDisplayName();
			if(disp == null) disp = reg;
		} catch(Throwable t) {
			disp = reg;
		}
		String idMeta = numId + ":" + dmg;
		String[] ores = getOreNamesFor(copy);
		String tipText = collectTooltipTextLower(copy);
		list.add(new SearchEntry(copy, disp, tipText, reg, idMeta, ores));
	}

	/**
	 * 补全 HBM 及 NTM: Space（航天版）基岩矿石各加工阶段变体。
	 *
	 * <p>核心思路：{@code item.getSubItems()} 已经返回了全部星球/矿种的原始基岩矿（BASE），
	 * 其 metadata 已经完整编码了星球+矿种信息；这里通过反射动态探测 {@code getGrade(int)}
	 * 的位偏移（原版 HBM 为 4 位，NTM: Space 航天版为 8 位，如 {@code 796 = (3 << 8) | 28}），
	 * 把每个 BASE 样板按全部 {@code BedrockOreGrade} 展开，从而兼容任意版本的 HBM 与航天版。</p>
	 */
	private static void appendBedrockOreVariants(Item item, List<ItemStack> subs) {
		if(item == null) return;
		String clsName = item.getClass().getName();
		if(!clsName.contains("ItemBedrockOre")) return;
		try {
			java.lang.reflect.Method getGrade = null;
			for(java.lang.reflect.Method m : item.getClass().getMethods()) {
				if("getGrade".equals(m.getName()) && m.getParameterTypes().length == 1
						&& m.getParameterTypes()[0] == int.class) {
					getGrade = m;
					break;
				}
			}
			if(getGrade == null) return;
			Class<?> gradeCls = getGrade.getReturnType();
			Object[] grades = gradeCls != null ? gradeCls.getEnumConstants() : null;
			if(grades == null || grades.length <= 1) return;

			// 动态探测 grade 在 metadata 中的起始位（优先检查 4 位与 8 位，再遍历 1..12）
			Object g0 = getGrade.invoke(item, Integer.valueOf(0));
			int gradeShift = -1;
			int[] probeShifts = new int[] { 4, 8, 5, 6, 7, 9, 10, 11, 12 };
			for(int s : probeShifts) {
				Object gs = getGrade.invoke(item, Integer.valueOf(1 << s));
				if(gs != null && gs != g0 && gs == grades[1]) {
					gradeShift = s;
					break;
				}
			}
			if(gradeShift < 0) {
				for(int s : probeShifts) {
					Object gs = getGrade.invoke(item, Integer.valueOf(1 << s));
					if(gs != null && gs != g0) {
						gradeShift = s;
						break;
					}
				}
			}
			if(gradeShift < 0) return;

			// 以 getSubItems 返回的全部 BASE 矿石（含航天版全部星球）为底本，展开全部加工品级
			List<ItemStack> bases = new ArrayList<ItemStack>(subs);
			if(bases.isEmpty()) {
				bases.add(new ItemStack(item, 1, 0));
			}
			int typeMask = (1 << gradeShift) - 1;
			for(int b = 0; b < bases.size(); b++) {
				ItemStack base = bases.get(b);
				if(base == null || base.getItem() != item) continue;
				int baseTypeBits = base.getItemDamage() & typeMask;
				for(int g = 1; g < grades.length; g++) {
					int meta = (g << gradeShift) | baseTypeBits;
					ItemStack variant = base.copy();
					variant.stackSize = 1;
					variant.setItemDamage(meta);
					subs.add(variant);
				}
			}
		} catch(Throwable ignored) {
		}
	}

	/** 反射读取 NEI ItemList.items（零硬依赖），兼容 NTM: Space 等通过 NEI 暴露隐藏子物品的模组 */
	private static boolean appendNeiCatalogItems(List<SearchEntry> list, java.util.Set<String> seen) {
		try {
			Class<?> itemListCls = Class.forName("codechicken.nei.ItemList");
			java.lang.reflect.Field f = itemListCls.getField("items");
			Object obj = f.get(null);
			if(!(obj instanceof List)) return false;
			List<?> neiItems = (List<?>) obj;
			if(neiItems.isEmpty()) return false; // NEI 后台线程尚未加载完成，下次打开再并入
			// 复制一份快照避免并发修改异常
			Object[] snapshot = neiItems.toArray();
			for(int i = 0; i < snapshot.length; i++) {
				if(!(snapshot[i] instanceof ItemStack)) continue;
				ItemStack st = (ItemStack) snapshot[i];
				if(st == null || st.getItem() == null) continue;
				String reg = GameData.getItemRegistry().getNameForObject(st.getItem());
				if(reg == null) reg = "";
				int numId = Item.getIdFromItem(st.getItem());
				addCatalogStack(list, seen, st, reg, numId);
			}
			return true;
		} catch(ClassNotFoundException e) {
			return true; // 未装 NEI，不再重试
		} catch(Throwable ignored) {
			return false;
		}
	}

	@SuppressWarnings("unchecked")
	private static String collectTooltipTextLower(ItemStack stack) {
		try {
			Minecraft mc = Minecraft.getMinecraft();
			if(mc == null || mc.thePlayer == null) return "";
			List<?> lines = stack.getTooltip(mc.thePlayer, false);
			if(lines == null || lines.size() <= 1) return "";
			StringBuilder sb = new StringBuilder();
			for(int i = 1; i < lines.size(); i++) {
				Object line = lines.get(i);
				if(line == null) continue;
				if(sb.length() > 0) sb.append(' ');
				sb.append(PinyinSearchHelper.stripColorLower(line.toString()));
			}
			return sb.toString();
		} catch(Throwable ignored) {
			return "";
		}
	}

	private static String[] getOreNamesFor(ItemStack stack) {
		try {
			int[] ids = OreDictionary.getOreIDs(stack);
			if(ids == null || ids.length == 0) return new String[0];
			String[] names = new String[ids.length];
			for(int i = 0; i < ids.length; i++) {
				names[i] = OreDictionary.getOreName(ids[i]);
			}
			return names;
		} catch(Throwable ignored) {
			return new String[0];
		}
	}

	private static SearchEntry entryFromStack(ItemStack stack) {
		ItemStack copy = stack.copy();
		copy.stackSize = 1;
		Item item = copy.getItem();
		String reg = item != null ? GameData.getItemRegistry().getNameForObject(item) : "";
		if(reg == null) reg = "";
		String disp;
		try {
			disp = copy.getDisplayName();
			if(disp == null) disp = reg;
		} catch(Throwable t) {
			disp = reg;
		}
		int numId = item != null ? Item.getIdFromItem(item) : 0;
		return new SearchEntry(copy, disp, collectTooltipTextLower(copy), reg, numId + ":" + copy.getItemDamage(), getOreNamesFor(copy));
	}

	private void rebuildSearchResults() {
		ensureCatalogBuilt();
		String raw = searchField != null ? searchField.getText() : "";
		lastSearchQuery = raw;
		lastSelectedOnly = selectedOnly;
		lastNbtFilterCount = probe.nbtFilters.size();
		searchResults.clear();

		String q = raw.trim().toLowerCase(Locale.ROOT);
		boolean oreOnly = false;
		if(q.startsWith("#")) {
			oreOnly = true;
			q = q.substring(1).trim();
		}

		List<SearchEntry> source;
		if(selectedOnly) {
			source = new ArrayList<SearchEntry>(probe.nbtFilters.size());
			for(int i = 0; i < probe.nbtFilters.size(); i++) {
				ItemStack nf = probe.nbtFilters.get(i);
				if(nf != null) source.add(entryFromStack(nf));
			}
		} else {
			source = cachedCatalog;
		}

		if(q.isEmpty()) {
			searchResults.addAll(source);
		} else {
			String[] tokens = q.split("\\s+");
			for(int i = 0; i < source.size(); i++) {
				SearchEntry e = source.get(i);
				boolean allMatch = true;
				for(int t = 0; t < tokens.length; t++) {
					String tok = tokens[t];
					if(tok.isEmpty()) continue;
					if(oreOnly) {
						if(!e.oreJoinedLower.contains(tok)) {
							allMatch = false;
							break;
						}
					} else {
						boolean hit = e.displayLower.contains(tok)
								|| e.tooltipLower.contains(tok)
								|| e.regLower.contains(tok)
								|| e.idMeta.equals(tok)
								|| e.idMeta.startsWith(tok + ":")
								|| e.oreJoinedLower.contains(tok)
								|| PinyinSearchHelper.matchesPinyin(e.displaySyllables, tok)
								|| PinyinSearchHelper.matchesPinyin(e.tooltipSyllables, tok);
						if(!hit) {
							allMatch = false;
							break;
						}
					}
				}
				if(allMatch) searchResults.add(e);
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
		int mx = Mouse.getEventX() * this.width / this.mc.displayWidth;
		int my = this.height - Mouse.getEventY() * this.height / this.mc.displayHeight - 1;
		boolean shift = isShiftDown();
		boolean ctrl = isCtrlDown();

		if(searchMode) {
			if(probe.batchMode && (shift || ctrl)) {
				int start = searchPage * SEARCH_PER_PAGE;
				for(int i = 0; i < SEARCH_PER_PAGE && start + i < searchResults.size(); i++) {
					int col = i % SEARCH_COLS;
					int row = i / SEARCH_COLS;
					int gx = SEARCH_GRID_X + col * 18;
					int gy = SEARCH_GRID_Y + row * 18;
					if(inRect(mx, my, gx, gy, 16, 16)) {
						ItemStack st = searchResults.get(start + i).stack;
						int custom = probe.getNbtFilterCountBySample(st);
						if(custom >= 0) {
							int step = ctrl ? 64 : 16;
							int defVal = probe.getGlobalLimitValue();
							int maxLim = probe.getMaxLimitForCurrentMode();
							int base = custom > 0 ? custom : (defVal > 0 ? defVal : 0);
							int next = wheel > 0
									? Math.min(maxLim, (base <= 0 ? step : base + step))
									: Math.max(1, base - step);
							sendSetNbtFilterCount(st, next);
							return;
						}
					}
				}
			}
			int maxPage = Math.max(0, (searchResults.size() - 1) / SEARCH_PER_PAGE);
			if(wheel < 0 && searchPage < maxPage) searchPage++;
			else if(wheel > 0 && searchPage > 0) searchPage--;
		} else if(activeTab == TAB_FILTER && probe.batchMode) {
			for(int i = 0; i < TileEntityAtomicProbe.FILTER_SLOTS; i++) {
				int fx = FILTER_X + i * 18;
				if(inRect(mx, my, fx, FILTER_Y, 16, 16) && probe.filters[i] != null) {
					int step = ctrl ? 64 : (shift ? 16 : 1);
					int maxLim = probe.getMaxLimitForCurrentMode();
					int base = probe.getEffectiveSlotDisplayCount(i);
					if(base <= 0) base = 1;
					int next = wheel > 0 ? Math.min(maxLim, base + step) : Math.max(1, base - step);
					NBTTagCompound data = new NBTTagCompound();
					data.setInteger("setFilterSlot", i);
					data.setInteger("filterCount", next);
					sendControl(data);
					return;
				}
			}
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
		if(activeTab == TAB_TRANSFER && !probe.isReceiver) {
			if(handleNumericFieldKey(maxSendField, typedChar, keyCode, false)) return;
		}
		if(activeTab == TAB_FILTER && probe.batchMode) {
			if(handleNumericFieldKey(defaultLimitField, typedChar, keyCode, true)) return;
		}
		super.keyTyped(typedChar, keyCode);
	}

	private boolean handleNumericFieldKey(GuiTextField field, char typedChar, int keyCode, boolean isDefaultLimit) {
		if(field == null || !field.isFocused()) return false;
		if(keyCode == Keyboard.KEY_RETURN || keyCode == Keyboard.KEY_NUMPADENTER || keyCode == Keyboard.KEY_ESCAPE) {
			if(isDefaultLimit) commitDefaultLimitInput();
			else commitMaxSendInput();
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
		// 右侧 3 个外挂标签耳标点击（任意状态下均可直接切换）
		if(inRect(mx, my, SIDE_TAB_X, SIDE_TAB_LINKS_Y, SIDE_TAB_W, SIDE_TAB_H)) {
			commitAllFields();
			if(searchMode) exitSearchMode();
			activeTab = TAB_LINKS;
			refreshNearbyPeers();
			playClick();
			return;
		}
		if(inRect(mx, my, SIDE_TAB_X, SIDE_TAB_FILTER_Y, SIDE_TAB_W, SIDE_TAB_H)) {
			commitAllFields();
			if(searchMode) exitSearchMode();
			activeTab = TAB_FILTER;
			playClick();
			return;
		}
		if(!probe.isReceiver && inRect(mx, my, SIDE_TAB_X, SIDE_TAB_TRANSFER_Y, SIDE_TAB_W, SIDE_TAB_H)) {
			commitAllFields();
			if(searchMode) exitSearchMode();
			activeTab = TAB_TRANSFER;
			syncFieldsFromProbe();
			playClick();
			return;
		}

		// ===== 全窗搜索子视图点击 =====
		if(searchMode) {
			if(searchField != null) {
				searchField.mouseClicked(mx, my, btn);
				if(searchField.isFocused()) return;
			}
			// 返回按钮
			if(inRect(mx, my, 144, 17, 25, 12)) {
				exitSearchMode();
				return;
			}
			// 9×6 物品网格点击：常规搜索单击勾选/取消；「仅看已选」+定量/上限开启时支持独立调数量
			boolean shift = isShiftDown();
			boolean ctrl = isCtrlDown();
			int start = searchPage * SEARCH_PER_PAGE;
			for(int i = 0; i < SEARCH_PER_PAGE && start + i < searchResults.size(); i++) {
				int col = i % SEARCH_COLS;
				int row = i / SEARCH_COLS;
				int gx = SEARCH_GRID_X + col * 18;
				int gy = SEARCH_GRID_Y + row * 18;
				if(inRect(mx, my, gx, gy, 16, 16)) {
					SearchEntry e = searchResults.get(start + i);
					if(probe.batchMode && selectedOnly) {
						int custom = probe.getNbtFilterCountBySample(e.stack);
						int defVal = probe.getGlobalLimitValue();
						int maxLim = probe.getMaxLimitForCurrentMode();
						int base = custom > 0 ? custom : (defVal > 0 ? defVal : 0);
						if(btn == 2) {
							if(custom > 0) sendSetNbtFilterCount(e.stack, 0);
							return;
						}
						if(btn == 1) {
							if(shift) {
								NBTTagCompound data = new NBTTagCompound();
								NBTTagCompound itemTag = new NBTTagCompound();
								e.stack.writeToNBT(itemTag);
								data.setTag("toggleNbtFilter", itemTag);
								sendControl(data);
							} else {
								int step = ctrl ? 64 : 1;
								int next = base > 1 ? Math.max(1, base - step) : 0;
								sendSetNbtFilterCount(e.stack, next);
							}
							return;
						}
						if(btn == 0) {
							int step = ctrl ? 64 : (shift ? 16 : 1);
							int next = base <= 0 ? step : Math.min(maxLim, base + step);
							sendSetNbtFilterCount(e.stack, next);
							return;
						}
						return;
					}
					if(btn == 2 && probe.batchMode && probe.containsNbtFilter(e.stack)) {
						sendSetNbtFilterCount(e.stack, 0);
						return;
					}
					NBTTagCompound data = new NBTTagCompound();
					NBTTagCompound itemTag = new NBTTagCompound();
					e.stack.writeToNBT(itemTag);
					data.setTag("toggleNbtFilter", itemTag);
					sendControl(data);
					return;
				}
			}
			// 翻页
			int maxPage = Math.max(0, (searchResults.size() - 1) / SEARCH_PER_PAGE);
			if(inRect(mx, my, 7, 145, 22, 11) && searchPage > 0) {
				searchPage--;
				playClick();
				return;
			}
			if(inRect(mx, my, 147, 145, 22, 11) && searchPage < maxPage) {
				searchPage++;
				playClick();
				return;
			}
			// 全选当前搜索结果
			if(inRect(mx, my, 7, 160, 52, 13)) {
				if(!searchResults.isEmpty()) {
					sendBatchSearchPacket("batchAddNbtFilters");
				}
				return;
			}
			// 反选当前搜索结果
			if(inRect(mx, my, 62, 160, 52, 13)) {
				if(!searchResults.isEmpty()) {
					sendBatchSearchPacket("batchToggleNbtFilters");
				}
				return;
			}
			// 仅看已选切换
			if(inRect(mx, my, 117, 160, 52, 13)) {
				selectedOnly = !selectedOnly;
				searchPage = 0;
				rebuildSearchResults();
				playClick();
				return;
			}
			return;
		}

		// ===== 标签页输入框焦点处理 =====
		boolean nameWas = nameField != null && nameField.isFocused();
		boolean maxWas = maxSendField != null && maxSendField.isFocused();
		boolean limWas = defaultLimitField != null && defaultLimitField.isFocused();

		if(activeTab == TAB_LINKS && nameField != null) nameField.mouseClicked(mx, my, btn);
		else if(nameField != null) nameField.setFocused(false);

		if(activeTab == TAB_TRANSFER && !probe.isReceiver && maxSendField != null) maxSendField.mouseClicked(mx, my, btn);
		else if(maxSendField != null) maxSendField.setFocused(false);

		if(activeTab == TAB_FILTER && probe.batchMode && defaultLimitField != null) defaultLimitField.mouseClicked(mx, my, btn);
		else if(defaultLimitField != null) defaultLimitField.setFocused(false);

		if(nameWas && !nameField.isFocused()) commitNameInput();
		if(maxWas && !maxSendField.isFocused()) commitMaxSendInput();
		if(limWas && !defaultLimitField.isFocused()) commitDefaultLimitInput();

		if((activeTab == TAB_LINKS && nameField != null && nameField.isFocused())
				|| (activeTab == TAB_TRANSFER && !probe.isReceiver && maxSendField != null && maxSendField.isFocused())
				|| (activeTab == TAB_FILTER && probe.batchMode && defaultLimitField != null && defaultLimitField.isFocused())) {
			return;
		}

		// ===== 【连接】标签页点击（只管连接、模式、名称与优先级顺序） =====
		if(activeTab == TAB_LINKS) {
			if(inRect(mx, my, 63, 17, 46, 12)) {
				commitAllFields();
				NBTTagCompound data = new NBTTagCompound();
				data.setBoolean("toggleMode", true);
				sendControl(data);
				refreshNearbyPeers();
				return;
			}
			if(!probe.isReceiver && !probe.targets.isEmpty() && inRect(mx, my, 141, 17, 28, 12)) {
				NBTTagCompound data = new NBTTagCompound();
				data.setBoolean("unbind", true);
				sendControl(data);
				return;
			}
			int start = linkPage * LINKS_PER_PAGE;
			int linkedTotal = getLinkedCountOnPageList();
			for(int i = 0; i < LINKS_PER_PAGE && start + i < nearbyPeers.size(); i++) {
				int ry = LINK_ROW_Y0 + i * LINK_ROW_H;
				ReachablePeer entry = nearbyPeers.get(start + i);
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
								"mnga.probe.chat.locate", entry.label, entry.x, entry.y, entry.z));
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

		// ===== 【传输】标签页点击（仅发送端：调度方式、频率、单次上限） =====
		if(activeTab == TAB_TRANSFER) {
			if(!probe.isReceiver) {
				if(inRect(mx, my, 62, 20, 46, 13)) {
					sendBoolToggle("toggleRoundRobin");
					return;
				}
				if(inRect(mx, my, 62, 41, 46, 13)) {
					sendBoolToggle("cyclePoll");
					return;
				}
			}
			super.mouseClicked(mx, my, btn);
			return;
		}

		// ===== 【过滤】标签页点击（不含状态/模式/名称区，空间宽裕） =====
		// Row A (y=20, h=12): 规则开关（发送端第5钮=定量，接收端第5钮=上限）
		if(inRect(mx, my, 7, 20, 30, 12))  { sendBoolToggle("toggleWhitelist"); return; }
		if(inRect(mx, my, 39, 20, 30, 12)) { sendBoolToggle("toggleMatchMeta"); return; }
		if(inRect(mx, my, 71, 20, 28, 12)) { sendBoolToggle("toggleMatchNbt"); return; }
		if(inRect(mx, my, 101, 20, 30, 12)){ sendBoolToggle("toggleMatchOreDict"); return; }
		if(inRect(mx, my, 133, 20, 36, 12)){ sendBoolToggle("toggleBatchMode"); return; }

		// Row B: 9 格快捷幽灵槽
		boolean shift = isShiftDown();
		boolean ctrl = isCtrlDown();
		for(int i = 0; i < TileEntityAtomicProbe.FILTER_SLOTS; i++) {
			int fx = FILTER_X + i * 18;
			if(inRect(mx, my, fx, FILTER_Y, 16, 16)) {
				NBTTagCompound data = new NBTTagCompound();
				data.setInteger("setFilterSlot", i);
				ItemStack held = mc.thePlayer.inventory.getItemStack();
				ItemStack cur = probe.filters[i];
				boolean quantActive = probe.batchMode;
				int maxLim = probe.getMaxLimitForCurrentMode();
				int defVal = probe.getGlobalLimitValue();
				int curCustom = probe.filterCounts[i];
				int curEff = probe.getEffectiveSlotDisplayCount(i);

				if(btn == 2) {
					if(quantActive && cur != null && curCustom > 0) {
						data.setInteger("filterCount", 0);
						sendControl(data);
					}
					return;
				} else if(btn == 1) {
					if(quantActive && !shift && cur != null) {
						int step = ctrl ? 16 : 1;
						if(curEff > 1) {
							data.setInteger("filterCount", Math.max(1, curEff - step));
						} else if(curCustom > 0 && defVal > 0) {
							data.setInteger("filterCount", 0);
						}
					}
				} else if(btn == 0) {
					if(held != null) {
						if(quantActive && cur != null && cur.isItemEqual(held) && ItemStack.areItemStackTagsEqual(cur, held)) {
							int step = ctrl ? 64 : (shift ? 16 : 1);
							int base = curEff > 0 ? curEff : 1;
							data.setInteger("filterCount", Math.min(maxLim, base + step));
						} else {
							ItemStack ghost = held.copy();
							int custom = 0;
							if(quantActive && (held.stackSize > 1 || defVal == 0)) {
								custom = Math.min(maxLim, Math.max(1, held.stackSize));
							}
							ghost.stackSize = 1;
							NBTTagCompound itemTag = new NBTTagCompound();
							ghost.writeToNBT(itemTag);
							data.setTag("filterItem", itemTag);
							data.setInteger("filterCustomCount", custom);
						}
					} else if(quantActive && cur != null) {
						int step = ctrl ? 64 : (shift ? 16 : 1);
						int base = curEff > 0 ? curEff : 1;
						data.setInteger("filterCount", Math.min(maxLim, base + step));
					} else if(cur == null) {
						return;
					}
				} else {
					return;
				}
				sendControl(data);
				return;
			}
		}

		// Row C: 高级过滤库紧凑按钮「搜索」「查看」「清空」（无效时置灰不可点）
		if(inRect(mx, my, 118, 80, 48, 11)) {
			enterSearchMode(false);
			return;
		}
		if(!probe.nbtFilters.isEmpty() && inRect(mx, my, 118, 94, 23, 11)) {
			enterSearchMode(true);
			return;
		}
		if(!probe.nbtFilters.isEmpty() && inRect(mx, my, 143, 94, 23, 11)) {
			NBTTagCompound data = new NBTTagCompound();
			data.setBoolean("clearNbtFilters", true);
			sendControl(data);
			return;
		}

		super.mouseClicked(mx, my, btn);
	}

	private void sendBoolToggle(String key) {
		NBTTagCompound data = new NBTTagCompound();
		data.setBoolean(key, true);
		sendControl(data);
	}

	private void sendBatchSearchPacket(String key) {
		int cap = Math.min(searchResults.size(), TileEntityAtomicProbe.MAX_NBT_FILTERS);
		NBTTagList list = new NBTTagList();
		for(int i = 0; i < cap; i++) {
			NBTTagCompound tag = new NBTTagCompound();
			searchResults.get(i).stack.writeToNBT(tag);
			list.appendTag(tag);
		}
		NBTTagCompound data = new NBTTagCompound();
		data.setTag(key, list);
		sendControl(data);
	}

	private boolean hasAnyFilter() {
		if(!probe.nbtFilters.isEmpty()) return true;
		for(int i = 0; i < probe.filters.length; i++) {
			if(probe.filters[i] != null) return true;
		}
		return false;
	}

	// ==================== 背景绘制 ====================

	@Override
	protected void drawGuiContainerBackgroundLayer(float partialTicks, int mx, int my) {
		GL11.glEnable(GL11.GL_TEXTURE_2D);
		GL11.glColor4f(1F, 1F, 1F, 1F);
		int x = guiLeft;
		int y = guiTop;

		// 先绘制主面板底图（严格保持纯白 glColor4f，绝不被 drawRect 染色）
		Minecraft.getMinecraft().getTextureManager().bindTexture(TEX);
		this.drawTexturedModalRect(x, y, 0, 0, PANEL_W, ySize);

		// 再绘制右侧 HBM 金属风外挂耳标：连接 / 过滤（发送端额外显示 传输）
		drawSideTab(x, y + SIDE_TAB_LINKS_Y, SIDE_TAB_W, SIDE_TAB_H,
				activeTab == TAB_LINKS && !searchMode, inRect(mx, my, SIDE_TAB_X, SIDE_TAB_LINKS_Y, SIDE_TAB_W, SIDE_TAB_H));
		drawSideTab(x, y + SIDE_TAB_FILTER_Y, SIDE_TAB_W, SIDE_TAB_H,
				activeTab == TAB_FILTER || searchMode, inRect(mx, my, SIDE_TAB_X, SIDE_TAB_FILTER_Y, SIDE_TAB_W, SIDE_TAB_H));
		if(!probe.isReceiver) {
			drawSideTab(x, y + SIDE_TAB_TRANSFER_Y, SIDE_TAB_W, SIDE_TAB_H,
					activeTab == TAB_TRANSFER && !searchMode, inRect(mx, my, SIDE_TAB_X, SIDE_TAB_TRANSFER_Y, SIDE_TAB_W, SIDE_TAB_H));
		}

		// ===== 搜索全窗子视图背景 =====
		if(searchMode) {
			drawRect(x + 4, y + 15, x + 172, y + 192, 0xFF666666);
			if(searchField != null) searchField.drawTextBox();
			drawProbeButton(x + 144, y + 17, 25, 12, inRect(mx, my, 144, 17, 25, 12), false);

			// 9×6 物品槽背景与选中框
			drawRect(x + 6, y + 31, x + 170, y + 142, 0xFF1A2026);
			int start = searchPage * SEARCH_PER_PAGE;
			for(int row = 0; row < SEARCH_ROWS; row++) {
				for(int col = 0; col < SEARCH_COLS; col++) {
					int idx = row * SEARCH_COLS + col;
					int gx = x + SEARCH_GRID_X + col * 18;
					int gy = y + SEARCH_GRID_Y + row * 18;
					boolean hover = inRect(mx, my, SEARCH_GRID_X + col * 18, SEARCH_GRID_Y + row * 18, 16, 16);
					boolean hasItem = (start + idx < searchResults.size());
					boolean selected = hasItem && probe.containsNbtFilter(searchResults.get(start + idx).stack);
					int bg = selected ? 0xFF1E4C3E : (hover ? 0xFF34424E : 0xFF262E36);
					drawRect(gx, gy, gx + 16, gy + 16, bg);
					if(selected) {
						drawHollowRect(gx, gy, 16, 16, 0xFF5CE6A0);
					} else if(hover && hasItem) {
						drawHollowRect(gx, gy, 16, 16, 0xFF8CC8E6);
					}
				}
			}

			int maxPage = Math.max(0, (searchResults.size() - 1) / SEARCH_PER_PAGE);
			boolean prevDis = searchPage <= 0;
			boolean nextDis = searchPage >= maxPage;
			boolean emptyRes = searchResults.isEmpty();
			drawProbeButton(x + 7, y + 145, 22, 11, !prevDis && inRect(mx, my, 7, 145, 22, 11), prevDis);
			drawProbeButton(x + 147, y + 145, 22, 11, !nextDis && inRect(mx, my, 147, 145, 22, 11), nextDis);

			drawProbeButton(x + 7, y + 160, 52, 13, !emptyRes && inRect(mx, my, 7, 160, 52, 13), emptyRes);
			drawProbeButton(x + 62, y + 160, 52, 13, !emptyRes && inRect(mx, my, 62, 160, 52, 13), emptyRes);
			XenGuiHelper.drawToggleButton(x + 117, y + 160, 52, 13, selectedOnly, inRect(mx, my, 117, 160, 52, 13), false);

			GL11.glEnable(GL11.GL_TEXTURE_2D);
			GL11.glColor4f(1F, 1F, 1F, 1F);
			return;
		}

		// ===== 【连接】标签页背景（只管连接、模式、名称与优先级，4 行大列表） =====
		if(activeTab == TAB_LINKS) {
			boolean modeHover = inRect(mx, my, 63, 17, 46, 12);
			if(probe.isReceiver) {
				XenGuiHelper.drawHbmButton(x + 63, y + 17, 46, 12,
						0xFF141414, 0xFFA67846, 0xFF341E08, 0xFF543212, modeHover ? 0xFF623B14 : 0xFF4F2F10);
			} else {
				XenGuiHelper.drawHbmButton(x + 63, y + 17, 46, 12,
						0xFF141414, 0xFFE6B46E, 0xFF5A3710, 0xFF8C5B20, modeHover ? 0xFF9C641C : 0xFF825014);
			}
			boolean clearDis = probe.isReceiver || probe.targets.isEmpty();
			drawProbeButton(x + 141, y + 17, 28, 12, !clearDis && inRect(mx, my, 141, 17, 28, 12), clearDis);
			if(nameField != null) nameField.drawTextBox();

			drawRect(x + 6, y + 46, x + 170, y + 111, 0xFF666666);
			drawRect(x + 7, y + 47, x + 169, y + 98, 0xFF1A2026);

			int start = linkPage * LINKS_PER_PAGE;
			int linkedTotal = getLinkedCountOnPageList();
			for(int i = 0; i < LINKS_PER_PAGE && start + i < nearbyPeers.size(); i++) {
				ReachablePeer entry = nearbyPeers.get(start + i);
				boolean linked = isLinkedTo(entry);
				int ry = LINK_ROW_Y0 + i * LINK_ROW_H;
				if(linked && linkedTotal > 1) {
					int pIdx = getLinkPriorityIndex(entry);
					boolean upDis = pIdx <= 0;
					boolean dnDis = pIdx < 0 || pIdx >= linkedTotal - 1;
					drawProbeButton(x + LINK_UP_X, y + ry, 11, 11, !upDis && inRect(mx, my, LINK_UP_X, ry, 11, 11), upDis);
					drawProbeButton(x + LINK_DOWN_X, y + ry, 11, 11, !dnDis && inRect(mx, my, LINK_DOWN_X, ry, 11, 11), dnDis);
				}
				XenGuiHelper.drawToggleButton(x + LINK_BTN_X, y + ry, 28, 11, linked, inRect(mx, my, LINK_BTN_X, ry, 28, 11), false);
			}

			int maxPage = Math.max(0, (nearbyPeers.size() - 1) / LINKS_PER_PAGE);
			boolean prevDis = linkPage <= 0;
			boolean nextDis = linkPage >= maxPage;
			drawProbeButton(x + 7, y + 100, 22, 10, !prevDis && inRect(mx, my, 7, 100, 22, 10), prevDis);
			drawProbeButton(x + 147, y + 100, 22, 10, !nextDis && inRect(mx, my, 147, 100, 22, 10), nextDis);
		} else if(activeTab == TAB_FILTER) {
			// ===== 【过滤】标签页背景 =====
			drawRect(x + 5, y + 15, x + 171, y + 54, 0xFF666666);

			XenGuiHelper.drawToggleButton(x + 7, y + 20, 30, 12, probe.whitelist, inRect(mx, my, 7, 20, 30, 12), false);
			XenGuiHelper.drawToggleButton(x + 39, y + 20, 30, 12, probe.matchMeta, inRect(mx, my, 39, 20, 30, 12), false);
			XenGuiHelper.drawToggleButton(x + 71, y + 20, 28, 12, probe.matchNbt, inRect(mx, my, 71, 20, 28, 12), false);
			XenGuiHelper.drawToggleButton(x + 101, y + 20, 30, 12, probe.matchOreDict, inRect(mx, my, 101, 20, 30, 12), false);
			XenGuiHelper.drawToggleButton(x + 133, y + 20, 36, 12, probe.batchMode, inRect(mx, my, 133, 20, 36, 12), false);
			if(probe.batchMode && defaultLimitField != null) {
				defaultLimitField.drawTextBox();
			}

			// 高级过滤库暗色卡片 + 紧凑三按钮：无规则时「查看」「清空」置灰占位
			drawRect(x + 7, y + 77, x + 169, y + 109, 0xFF1A2026);
			boolean searchHover = inRect(mx, my, 118, 80, 48, 11);
			XenGuiHelper.drawHbmButton(x + 118, y + 80, 48, 11,
					0xFF141414, 0xFF7AD8E6, 0xFF1B4B55, 0xFF3A7B88, searchHover ? 0xFF2E7E8E : 0xFF236674);
			boolean libEmpty = probe.nbtFilters.isEmpty();
			drawProbeButton(x + 118, y + 94, 23, 11, !libEmpty && inRect(mx, my, 118, 94, 23, 11), libEmpty);
			drawProbeButton(x + 143, y + 94, 23, 11, !libEmpty && inRect(mx, my, 143, 94, 23, 11), libEmpty);
		} else {
			// ===== 【传输】标签页背景（仅发送端，所有控件统一 46×13） =====
			drawRect(x + 5, y + 15, x + 171, y + 111, 0xFF666666);
			drawProbeButton(x + 62, y + 20, 46, 13, inRect(mx, my, 62, 20, 46, 13), false);
			drawProbeButton(x + 62, y + 41, 46, 13, inRect(mx, my, 62, 41, 46, 13), false);
			if(maxSendField != null) maxSendField.drawTextBox();
		}

		GL11.glEnable(GL11.GL_TEXTURE_2D);
		GL11.glColor4f(1F, 1F, 1F, 1F);
	}

	/** 探头标准金属灰按钮：disabled=true 时绘制柔和深灰置灰态（绝不使用超频红色）。 */
	private static void drawProbeButton(int x, int y, int w, int h, boolean hover, boolean disabled) {
		if(disabled) {
			XenGuiHelper.drawHbmButton(x, y, w, h, 0xFF222222, 0xFF565656, 0xFF343434, 0xFF444444, 0xFF4A4A4A);
		} else {
			XenGuiHelper.drawSmallButton(x, y, w, h, hover, false);
		}
	}

	/**
	 * 绘制与主面板右边缘像素级无缝衔接的 HBM 金属风耳标：
	 * - 未选中：从 x+176（主面板右黑框外侧）起画，完全不破坏主面板自身边框；
	 * - 选中：从 x+174 覆盖主面板右边框，顶底外框与高光/阴影平滑衔接，零缺口。
	 */
	private void drawSideTab(int panelX, int sy, int w, int h, boolean selected, boolean hover) {
		int border = 0xFF141414;
		int fill = selected ? 0xFF666666 : (hover ? 0xFF565656 : 0xFF4A4A4A);
		int hi = selected ? 0xFF8C8C8C : 0xFF6A6A6A;
		int sh = 0xFF343434;
		int right = panelX + SIDE_TAB_X + w;
		int left = selected ? (panelX + 174) : (panelX + 176);

		// 外框（上、下、右）
		drawRect(selected ? panelX + 175 : left, sy, right, sy + 1, border);
		drawRect(selected ? panelX + 175 : left, sy + h - 1, right, sy + h, border);
		drawRect(right - 1, sy, right, sy + h, border);
		// 主体底色
		drawRect(left, sy + 1, right - 1, sy + h - 1, fill);
		// 内部金属倒角高光与阴影（底部暗灰延伸至 left，使左下角与面板内边框完全对齐）
		drawRect(selected ? panelX + 175 : left, sy + 1, right - 1, sy + 2, hi);
		drawRect(left, sy + h - 2, right - 1, sy + h - 1, sh);
		drawRect(right - 2, sy + 1, right - 1, sy + h - 1, sh);
		if(selected) {
			drawRect(right - 3, sy + 3, right - 2, sy + h - 3, 0xFF5CD8F0);
		}
	}

	private void drawHollowRect(int x, int y, int w, int h, int color) {
		drawRect(x, y, x + w, y + 1, color);
		drawRect(x, y + h - 1, x + w, y + h, color);
		drawRect(x, y, x + 1, y + h, color);
		drawRect(x + w - 1, y, x + w, y + h, color);
	}

	private boolean isLinkedTo(ReachablePeer entry) {
		if(entry.remoteUnloaded) return true;
		if(!probe.isReceiver && entry.peer != null && entry.peer.isReceiver) {
			return probe.isBoundTo(entry.x, entry.y, entry.z);
		}
		if(probe.isReceiver && entry.peer != null && !entry.peer.isReceiver) {
			return entry.peer.isBoundTo(probe.xCoord, probe.yCoord, probe.zCoord);
		}
		return false;
	}

	// ==================== 前景文字与物品图标绘制 ====================

	@Override
	protected void drawGuiContainerForegroundLayer(int mx, int my) {
		// 右侧耳标文字（接收端不显示传输标签）
		XenGuiHelper.drawCenteredFit(fontRendererObj, XenGuiHelper.tr("mnga.probe.tab.links"),
				SIDE_TAB_X, SIDE_TAB_LINKS_Y, SIDE_TAB_W - 2, SIDE_TAB_H,
				(activeTab == TAB_LINKS && !searchMode) ? 0xFFFFFFFF : 0xFFC0C8D0);
		XenGuiHelper.drawCenteredFit(fontRendererObj, XenGuiHelper.tr("mnga.probe.tab.filter"),
				SIDE_TAB_X, SIDE_TAB_FILTER_Y, SIDE_TAB_W - 2, SIDE_TAB_H,
				(activeTab == TAB_FILTER || searchMode) ? 0xFFFFFFFF : 0xFFC0C8D0);
		if(!probe.isReceiver) {
			XenGuiHelper.drawCenteredFit(fontRendererObj, XenGuiHelper.tr("mnga.probe.tab.transfer"),
					SIDE_TAB_X, SIDE_TAB_TRANSFER_Y, SIDE_TAB_W - 2, SIDE_TAB_H,
					(activeTab == TAB_TRANSFER && !searchMode) ? 0xFFFFFFFF : 0xFFC0C8D0);
		}

		XenGuiHelper.drawCenteredFit(fontRendererObj, XenGuiHelper.tr("mnga.probe.title"), 0, 4, PANEL_W, 11, 0xFFE6F4F8);

		// ===== 全窗搜索子视图前景 =====
		if(searchMode) {
			fontRendererObj.drawString(XenGuiHelper.tr("mnga.probe.search.label"), 7, 19, 0x222222);
			XenGuiHelper.drawCenteredFit(fontRendererObj, XenGuiHelper.tr("mnga.probe.search.back"), 144, 17, 25, 12, 0xFFE8EEF2);

			RenderHelper.enableGUIStandardItemLighting();
			GL11.glEnable(GL12.GL_RESCALE_NORMAL);
			int start = searchPage * SEARCH_PER_PAGE;
			for(int i = 0; i < SEARCH_PER_PAGE && start + i < searchResults.size(); i++) {
				int col = i % SEARCH_COLS;
				int row = i / SEARCH_COLS;
				int gx = SEARCH_GRID_X + col * 18;
				int gy = SEARCH_GRID_Y + row * 18;
				ItemStack st = searchResults.get(start + i).stack;
				itemRender.renderItemAndEffectIntoGUI(fontRendererObj, mc.getTextureManager(), st, gx, gy);
				if(probe.batchMode) {
					int custom = probe.getNbtFilterCountBySample(st);
					if(custom >= 0) {
						int defVal = probe.getGlobalLimitValue();
						if(custom > 0) {
							itemRender.renderItemOverlayIntoGUI(fontRendererObj, mc.getTextureManager(),
									st, gx, gy, formatCompactCount(custom));
						} else if(defVal > 0) {
							itemRender.renderItemOverlayIntoGUI(fontRendererObj, mc.getTextureManager(),
									st, gx, gy, "§b" + formatCompactCount(defVal));
						}
					}
				}
			}
			RenderHelper.disableStandardItemLighting();
			GL11.glDisable(GL11.GL_LIGHTING);

			int maxPage = Math.max(0, (searchResults.size() - 1) / SEARCH_PER_PAGE);
			boolean prevDis = searchPage <= 0;
			boolean nextDis = searchPage >= maxPage;
			boolean emptyRes = searchResults.isEmpty();
			XenGuiHelper.drawCenteredFit(fontRendererObj, "<", 7, 145, 22, 11, prevDis ? 0xFF707880 : 0xFFE8EEF2);
			String pageInfo = (searchPage + 1) + "/" + (maxPage + 1) + " (" + searchResults.size() + " | " + probe.nbtFilters.size() + ")";
			XenGuiHelper.drawCenteredFit(fontRendererObj, pageInfo, 31, 145, 114, 11, 0xFF1F1F1F);
			XenGuiHelper.drawCenteredFit(fontRendererObj, ">", 147, 145, 22, 11, nextDis ? 0xFF707880 : 0xFFE8EEF2);

			XenGuiHelper.drawCenteredFit(fontRendererObj, XenGuiHelper.tr("mnga.probe.search.select_all"), 7, 160, 52, 13, emptyRes ? 0xFF707880 : 0xFFE8EEF2);
			XenGuiHelper.drawCenteredFit(fontRendererObj, XenGuiHelper.tr("mnga.probe.search.invert"), 62, 160, 52, 13, emptyRes ? 0xFF707880 : 0xFFE8EEF2);
			XenGuiHelper.drawCenteredFit(fontRendererObj, XenGuiHelper.tr("mnga.probe.search.selected_only"), 117, 160, 52, 13, 0xFFFFFFFF);
			String hintKey = (probe.batchMode && selectedOnly) ? "mnga.probe.search.hint_quant" : "mnga.probe.search.hint";
			XenGuiHelper.drawCenteredFit(fontRendererObj, XenGuiHelper.tr(hintKey), 6, 177, 164, 11, 0xFF282828);

			restoreGlForItems();
			return;
		}

		// ===== 【连接】标签页前景 =====
		if(activeTab == TAB_LINKS) {
			XenGuiHelper.drawCenteredFit(fontRendererObj, getStateText(), 7, 16, 54, 14, getStateColor());
			XenGuiHelper.drawCenteredFit(fontRendererObj,
					XenGuiHelper.tr(probe.isReceiver ? "mnga.probe.mode.recv" : "mnga.probe.mode.send"),
					63, 17, 46, 12, 0xFFFFFFFF);
			boolean clearDis = probe.isReceiver || probe.targets.isEmpty();
			XenGuiHelper.drawCenteredFit(fontRendererObj, XenGuiHelper.tr("mnga.probe.btn.clear"),
					141, 17, 28, 12, clearDis ? 0xFF707880 : 0xFFE8EEF2);
			fontRendererObj.drawString(XenGuiHelper.tr("mnga.probe.label.name"), 7, 35, 0x222222);

			if(nearbyPeers.isEmpty()) {
				String emptyMsg = XenGuiHelper.tr(probe.isReceiver ? "mnga.probe.links.none_send" : "mnga.probe.links.none_recv");
				XenGuiHelper.drawCenteredFit(fontRendererObj, emptyMsg, 7, 67, 162, 12, 0xFF9AA4AE);
			} else {
				int start = linkPage * LINKS_PER_PAGE;
				int linkedTotal = getLinkedCountOnPageList();
				for(int i = 0; i < LINKS_PER_PAGE && start + i < nearbyPeers.size(); i++) {
					ReachablePeer entry = nearbyPeers.get(start + i);
					boolean linked = isLinkedTo(entry);
					int ry = LINK_ROW_Y0 + i * LINK_ROW_H;
					int color = !entry.reachable ? 0xFFFF8866 : (entry.remoteUnloaded ? 0xFF88D4FF : (linked ? 0xFF66EE88 : 0xFFDCE4EC));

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
						XenGuiHelper.drawCenteredFit(fontRendererObj, "▲", LINK_UP_X, ry, 11, 11, upDis ? 0xFF707880 : 0xFFE8EEF2);
						XenGuiHelper.drawCenteredFit(fontRendererObj, "▼", LINK_DOWN_X, ry, 11, 11, dnDis ? 0xFF707880 : 0xFFE8EEF2);
					}
					XenGuiHelper.drawCenteredFit(fontRendererObj,
							XenGuiHelper.tr(linked ? "mnga.probe.btn.linked" : "mnga.probe.btn.link"),
							LINK_BTN_X, ry, 28, 11, 0xFFFFFFFF);
				}
			}

			int maxPage = Math.max(0, (nearbyPeers.size() - 1) / LINKS_PER_PAGE);
			boolean prevDis = linkPage <= 0;
			boolean nextDis = linkPage >= maxPage;
			XenGuiHelper.drawCenteredFit(fontRendererObj, "<", 7, 100, 22, 10, prevDis ? 0xFF707880 : 0xFFE8EEF2);
			XenGuiHelper.drawCenteredFit(fontRendererObj, (linkPage + 1) + "/" + (maxPage + 1), 32, 100, 112, 10, 0xFF222222);
			XenGuiHelper.drawCenteredFit(fontRendererObj, ">", 147, 100, 22, 10, nextDis ? 0xFF707880 : 0xFFE8EEF2);
		} else if(activeTab == TAB_FILTER) {
			// ===== 【过滤】标签页前景 =====
			XenGuiHelper.drawCenteredFit(fontRendererObj, XenGuiHelper.tr(probe.whitelist ? "mnga.probe.btn.whitelist" : "mnga.probe.btn.blacklist"), 7, 20, 30, 12, 0xFFFFFFFF);
			XenGuiHelper.drawCenteredFit(fontRendererObj, "Meta", 39, 20, 30, 12, 0xFFFFFFFF);
			XenGuiHelper.drawCenteredFit(fontRendererObj, "NBT", 71, 20, 28, 12, 0xFFFFFFFF);
			XenGuiHelper.drawCenteredFit(fontRendererObj, XenGuiHelper.tr("mnga.probe.btn.oredict"), 101, 20, 30, 12, 0xFFFFFFFF);
			String quantKey = probe.isReceiver
					? (probe.batchMode ? "mnga.probe.btn.cap_on" : "mnga.probe.btn.cap_off")
					: (probe.batchMode ? "mnga.probe.btn.batch_on" : "mnga.probe.btn.batch_off");
			XenGuiHelper.drawCenteredFit(fontRendererObj, XenGuiHelper.tr(quantKey), 133, 20, 36, 12, 0xFFFFFFFF);

			String filterTitleKey = probe.batchMode
					? (probe.isReceiver ? "mnga.probe.label.cap_samples" : "mnga.probe.label.batch_samples")
					: "mnga.probe.label.filter_samples";
			fontRendererObj.drawString(XenGuiHelper.tr(filterTitleKey), 7, 41, 0x222222);
			if(probe.batchMode) {
				String defLbl = XenGuiHelper.tr("mnga.probe.label.default_limit");
				fontRendererObj.drawString(defLbl, 119 - fontRendererObj.getStringWidth(defLbl), 41, 0x222222);
			}

			RenderHelper.enableGUIStandardItemLighting();
			GL11.glEnable(GL12.GL_RESCALE_NORMAL);
			boolean quantActive = probe.batchMode;
			for(int i = 0; i < TileEntityAtomicProbe.FILTER_SLOTS; i++) {
				ItemStack sample = probe.filters[i];
				if(sample != null) {
					int fx = FILTER_X + i * 18;
					itemRender.renderItemAndEffectIntoGUI(fontRendererObj, mc.getTextureManager(), sample, fx, FILTER_Y);
					if(quantActive) {
						int custom = probe.filterCounts[i];
						int eff = probe.getEffectiveSlotDisplayCount(i);
						if(custom > 0) {
							itemRender.renderItemOverlayIntoGUI(fontRendererObj, mc.getTextureManager(),
									sample, fx, FILTER_Y, formatCompactCount(custom));
						} else if(eff > 0) {
							String tag = (probe.getGlobalLimitValue() > 0 ? "§b" : "") + formatCompactCount(eff);
							itemRender.renderItemOverlayIntoGUI(fontRendererObj, mc.getTextureManager(),
									sample, fx, FILTER_Y, tag);
						}
					}
				}
			}

			int previewCount = Math.min(4, probe.nbtFilters.size());
			for(int i = 0; i < previewCount; i++) {
				ItemStack nf = probe.nbtFilters.get(i);
				if(nf != null) {
					int px = 11 + i * 18;
					itemRender.renderItemAndEffectIntoGUI(fontRendererObj, mc.getTextureManager(), nf, px, 91);
					if(quantActive) {
						int custom = probe.getNbtFilterCount(i);
						int eff = probe.getEffectiveNbtDisplayCount(i);
						if(custom > 0) {
							itemRender.renderItemOverlayIntoGUI(fontRendererObj, mc.getTextureManager(),
									nf, px, 91, formatCompactCount(custom));
						} else if(eff > 0) {
							itemRender.renderItemOverlayIntoGUI(fontRendererObj, mc.getTextureManager(),
									nf, px, 91, "§b" + formatCompactCount(eff));
						}
					}
				}
			}
			RenderHelper.disableStandardItemLighting();
			GL11.glDisable(GL11.GL_LIGHTING);

			String libTxt = XenGuiHelper.tr("mnga.probe.filter.nbt_count", probe.nbtFilters.size(), TileEntityAtomicProbe.MAX_NBT_FILTERS);
			fontRendererObj.drawString(libTxt, 11, 81, 0xFFDCE4EC);
			if(probe.nbtFilters.size() > 4) {
				fontRendererObj.drawString("+" + (probe.nbtFilters.size() - 4), 84, 95, 0xFF8CC8E6);
			}
			boolean libEmpty = probe.nbtFilters.isEmpty();
			XenGuiHelper.drawCenteredFit(fontRendererObj, XenGuiHelper.tr("mnga.probe.filter.search_btn"), 118, 80, 48, 11, 0xFFFFFFFF);
			XenGuiHelper.drawCenteredFit(fontRendererObj, XenGuiHelper.tr("mnga.probe.filter.view_btn"), 118, 94, 23, 11, libEmpty ? 0xFF707880 : 0xFFE8EEF2);
			XenGuiHelper.drawCenteredFit(fontRendererObj, XenGuiHelper.tr("mnga.probe.btn.clear"), 143, 94, 23, 11, libEmpty ? 0xFF707880 : 0xFFE8EEF2);
		} else {
			// ===== 【传输】标签页前景（仅发送端，所有控件统一 46×13） =====
			fontRendererObj.drawString(XenGuiHelper.tr("mnga.probe.transfer.sched"), 9, 23, 0x222222);
			XenGuiHelper.drawCenteredFit(fontRendererObj,
					XenGuiHelper.tr(probe.roundRobin ? "mnga.probe.btn.rr" : "mnga.probe.btn.priority"),
					62, 20, 46, 13, 0xFFE8EEF2);

			fontRendererObj.drawString(XenGuiHelper.tr("mnga.probe.transfer.poll"), 9, 44, 0x222222);
			XenGuiHelper.drawCenteredFit(fontRendererObj, probe.pollInterval + "t", 62, 41, 46, 13, 0xFFE8EEF2);

			fontRendererObj.drawString(XenGuiHelper.tr("mnga.probe.transfer.max_send"), 9, 65, 0x222222);
			fontRendererObj.drawString("1~256", 113, 65, 0xFF282828);
		}

		restoreGlForItems();
	}

	private void restoreGlForItems() {
		GL11.glEnable(GL11.GL_TEXTURE_2D);
		GL11.glColor4f(1F, 1F, 1F, 1F);
		RenderHelper.enableGUIStandardItemLighting();
	}

	// ==================== 悬停提示（含完整物品属性） ====================

	@Override
	public void drawScreen(int mx, int my, float partialTicks) {
		super.drawScreen(mx, my, partialTicks);
		List<String> tip = new ArrayList<String>();

		if(inRect(mx, my, SIDE_TAB_X, SIDE_TAB_LINKS_Y, SIDE_TAB_W, SIDE_TAB_H)) {
			tip.add(XenGuiHelper.tr("mnga.probe.tip.tab_links"));
		} else if(inRect(mx, my, SIDE_TAB_X, SIDE_TAB_FILTER_Y, SIDE_TAB_W, SIDE_TAB_H)) {
			tip.add(XenGuiHelper.tr("mnga.probe.tip.tab_filter"));
		} else if(!probe.isReceiver && inRect(mx, my, SIDE_TAB_X, SIDE_TAB_TRANSFER_Y, SIDE_TAB_W, SIDE_TAB_H)) {
			tip.add(XenGuiHelper.tr("mnga.probe.tip.tab_transfer"));
		} else if(searchMode) {
			int start = searchPage * SEARCH_PER_PAGE;
			for(int i = 0; i < SEARCH_PER_PAGE && start + i < searchResults.size(); i++) {
				int col = i % SEARCH_COLS;
				int row = i / SEARCH_COLS;
				if(inRect(mx, my, SEARCH_GRID_X + col * 18, SEARCH_GRID_Y + row * 18, 16, 16)) {
					SearchEntry e = searchResults.get(start + i);
					int custom = probe.getNbtFilterCountBySample(e.stack);
					boolean sel = custom >= 0;
					int eff = sel ? (custom > 0 ? custom : probe.getGlobalLimitValue()) : 0;
					appendItemPropertyTooltip(tip, e.stack, sel, true, eff, custom > 0);
					break;
				}
			}
		} else if(activeTab == TAB_LINKS) {
			int start = linkPage * LINKS_PER_PAGE;
			int linkedTotal = getLinkedCountOnPageList();
			for(int i = 0; i < LINKS_PER_PAGE && start + i < nearbyPeers.size(); i++) {
				int ry = LINK_ROW_Y0 + i * LINK_ROW_H;
				ReachablePeer entry = nearbyPeers.get(start + i);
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
		} else if(activeTab == TAB_TRANSFER) {
			if(!probe.isReceiver) {
				if(inRect(mx, my, 62, 41, 46, 13)) {
					tip.add(XenGuiHelper.tr("mnga.probe.tip.poll"));
				} else if(inRect(mx, my, 62, 62, 46, 13)) {
					tip.add(XenGuiHelper.tr("mnga.probe.tip.max_send.1"));
					tip.add(XenGuiHelper.tr("mnga.probe.tip.max_send.2"));
				}
			}
		} else {
			// 【过滤】页悬停：规则开关（含定量/上限简短描述） + 全局默认输入框 + 9 格快捷样本 + 预览缩略图标
			if(inRect(mx, my, 39, 20, 30, 12)) tip.add(XenGuiHelper.tr("mnga.probe.tip.match_meta"));
			else if(inRect(mx, my, 71, 20, 28, 12)) tip.add(XenGuiHelper.tr("mnga.probe.tip.match_nbt"));
			else if(inRect(mx, my, 101, 20, 30, 12)) tip.add(XenGuiHelper.tr("mnga.probe.tip.match_oredict"));
			else if(inRect(mx, my, 133, 20, 36, 12)) {
				if(probe.isReceiver) {
					tip.add(XenGuiHelper.tr("mnga.probe.tip.cap.1"));
					tip.add(XenGuiHelper.tr("mnga.probe.tip.cap.2"));
				} else {
					tip.add(XenGuiHelper.tr("mnga.probe.tip.batch.1"));
					tip.add(XenGuiHelper.tr("mnga.probe.tip.batch.2"));
				}
			} else if(probe.batchMode && inRect(mx, my, 92, 38, 77, 13)) {
				if(probe.isReceiver) {
					tip.add(XenGuiHelper.tr("mnga.probe.tip.default_cap.1"));
					tip.add(XenGuiHelper.tr("mnga.probe.tip.default_cap.2"));
				} else {
					tip.add(XenGuiHelper.tr("mnga.probe.tip.default_batch.1"));
					tip.add(XenGuiHelper.tr("mnga.probe.tip.default_batch.2"));
				}
			}
			if(tip.isEmpty()) {
				for(int i = 0; i < TileEntityAtomicProbe.FILTER_SLOTS; i++) {
					if(inRect(mx, my, FILTER_X + i * 18, FILTER_Y, 16, 16) && probe.filters[i] != null) {
						int eff = probe.getEffectiveSlotDisplayCount(i);
						boolean isCustom = probe.filterCounts[i] > 0;
						appendItemPropertyTooltip(tip, probe.filters[i], true, false, eff, isCustom);
						tip.add(XenGuiHelper.tr(probe.batchMode
								? "mnga.probe.tip.filter_batch" : "mnga.probe.tip.filter_normal"));
						break;
					}
				}
			}
			if(tip.isEmpty()) {
				int previewCount = Math.min(4, probe.nbtFilters.size());
				for(int i = 0; i < previewCount; i++) {
					if(inRect(mx, my, 11 + i * 18, 91, 16, 16)) {
						int eff = probe.getEffectiveNbtDisplayCount(i);
						boolean isCustom = probe.getNbtFilterCount(i) > 0;
						appendItemPropertyTooltip(tip, probe.nbtFilters.get(i), true, false, eff, isCustom);
						break;
					}
				}
			}
		}

		if(!tip.isEmpty()) {
			drawHoveringText(tip, mx, my, fontRendererObj);
		}
	}

	/**
	 * 悬停提示分层显示：
	 * - 默认：显示物品原本的游戏简介（含彩色标题与描述行，如「离心处理」「硫酸处理」），底部提示按 Shift 查看详情；
	 * - 按住 Shift：显示详细技术属性（ID:Meta、注册名、矿辞列表、NBT 与当前匹配开关）。
	 */
	@SuppressWarnings("unchecked")
	private void appendItemPropertyTooltip(List<String> tip, ItemStack stack, boolean selected, boolean showSelectHint, int effectiveCount, boolean isCustomCount) {
		if(stack == null || stack.getItem() == null) return;
		boolean shift = isShiftDown();
		String countSuffix = "";
		if(probe.batchMode && selected && effectiveCount > 0) {
			countSuffix = isCustomCount ? (" §ex" + effectiveCount) : (" §bx" + effectiveCount);
		}

		if(!shift) {
			List<?> vanillaTip = null;
			try {
				if(mc != null && mc.thePlayer != null) {
					vanillaTip = stack.getTooltip(mc.thePlayer, mc.gameSettings != null && mc.gameSettings.advancedItemTooltips);
				}
			} catch(Throwable ignored) {
			}
			if(vanillaTip != null && !vanillaTip.isEmpty()) {
				for(int i = 0; i < vanillaTip.size(); i++) {
					String line = String.valueOf(vanillaTip.get(i));
					if(i == 0 && !countSuffix.isEmpty()) {
						line += countSuffix;
					}
					tip.add(line);
				}
			} else {
				tip.add(stack.getDisplayName() + countSuffix);
			}
			if(probe.batchMode && selected) {
				appendQuantStatusLine(tip, effectiveCount, isCustomCount);
			}
			if(showSelectHint) {
				if(selected && probe.batchMode && selectedOnly) {
					tip.add(XenGuiHelper.tr("mnga.probe.search.state_on_quant"));
				} else {
					tip.add(selected ? XenGuiHelper.tr("mnga.probe.search.state_on") : XenGuiHelper.tr("mnga.probe.search.state_off"));
				}
			}
			tip.add(XenGuiHelper.tr("mnga.probe.tip.hold_shift"));
			return;
		}

		tip.add(stack.getDisplayName() + countSuffix);

		String reg = GameData.getItemRegistry().getNameForObject(stack.getItem());
		int numId = Item.getIdFromItem(stack.getItem());
		tip.add("§7ID: §f" + numId + ":" + stack.getItemDamage() + (reg != null ? (" §8(" + reg + ")") : ""));

		String[] ores = getOreNamesFor(stack);
		if(ores.length > 0) {
			StringBuilder sb = new StringBuilder("§bOreDict: §f");
			int show = Math.min(4, ores.length);
			for(int i = 0; i < show; i++) {
				if(i > 0) sb.append(", ");
				sb.append(ores[i]);
			}
			if(ores.length > show) sb.append(" ...(+").append(ores.length - show).append(")");
			tip.add(sb.toString());
		} else {
			tip.add("§8OreDict: -");
		}

		tip.add("§7NBT: " + (stack.hasTagCompound() ? "§eYes (" + stack.getTagCompound().func_150296_c().size() + ")" : "§8No")
				+ "  §7Meta:" + (probe.matchMeta ? "§aON" : "§8OFF")
				+ " §7Ore:" + (probe.matchOreDict ? "§aON" : "§8OFF"));

		if(probe.batchMode && selected) {
			appendQuantStatusLine(tip, effectiveCount, isCustomCount);
		}
		if(showSelectHint) {
			if(selected && probe.batchMode && selectedOnly) {
				tip.add(XenGuiHelper.tr("mnga.probe.search.state_on_quant"));
			} else {
				tip.add(selected ? XenGuiHelper.tr("mnga.probe.search.state_on") : XenGuiHelper.tr("mnga.probe.search.state_off"));
			}
		}
	}

	private void appendQuantStatusLine(List<String> tip, int effectiveCount, boolean isCustomCount) {
		if(effectiveCount <= 0) {
			tip.add(XenGuiHelper.tr(probe.isReceiver ? "mnga.probe.tip.cap_none" : "mnga.probe.tip.batch_none"));
		} else if(isCustomCount) {
			tip.add(XenGuiHelper.tr(probe.isReceiver ? "mnga.probe.tip.cap_custom" : "mnga.probe.tip.batch_custom", effectiveCount));
		} else {
			tip.add(XenGuiHelper.tr(probe.isReceiver ? "mnga.probe.tip.cap_default" : "mnga.probe.tip.batch_default", effectiveCount));
		}
	}

	private String getStateText() {
		if(probe.isReceiver) {
			return XenGuiHelper.tr(probe.hasActiveSender ? "mnga.probe.state.recv_locked" : "mnga.probe.state.recv_idle");
		}
		switch(probe.state) {
			case TileEntityAtomicProbe.STATE_IDLE: return XenGuiHelper.tr("mnga.probe.state.idle");
			case TileEntityAtomicProbe.STATE_ALIGNING: return XenGuiHelper.tr("mnga.probe.state.aligning");
			case TileEntityAtomicProbe.STATE_FIRING: return XenGuiHelper.tr("mnga.probe.state.firing");
			case TileEntityAtomicProbe.STATE_OUT_OF_RANGE: return XenGuiHelper.tr("mnga.probe.state.out_of_range");
			case TileEntityAtomicProbe.STATE_BLIND_SPOT: return XenGuiHelper.tr("mnga.probe.state.blind_spot");
			case TileEntityAtomicProbe.STATE_TARGET_FULL: return XenGuiHelper.tr("mnga.probe.state.target_full");
			case TileEntityAtomicProbe.STATE_UNBOUND:
			default: return XenGuiHelper.tr("mnga.probe.state.unbound");
		}
	}

	private int getStateColor() {
		if(probe.isReceiver) {
			return probe.hasActiveSender ? 0xFF66F0FF : 0xFF66EE88;
		}
		switch(probe.state) {
			case TileEntityAtomicProbe.STATE_IDLE: return 0xFF66EE88;
			case TileEntityAtomicProbe.STATE_ALIGNING: return 0xFFFFE066;
			case TileEntityAtomicProbe.STATE_FIRING: return 0xFF66F0FF;
			case TileEntityAtomicProbe.STATE_TARGET_FULL: return 0xFFFFBB44;
			default: return 0xFFFF6666;
		}
	}
}
