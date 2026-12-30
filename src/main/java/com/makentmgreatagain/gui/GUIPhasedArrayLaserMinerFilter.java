package com.makentmgreatagain.gui;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Locale;
import java.util.Set;

import org.lwjgl.input.Keyboard;
import org.lwjgl.input.Mouse;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL12;

import com.hbm.blocks.generic.BlockOre;
import com.hbm.inventory.fluid.Fluids;
import com.hbm.packet.PacketDispatcher;
import com.hbm.packet.toserver.NBTControlPacket;
import com.hbm.util.i18n.I18nUtil;
import com.makentmgreatagain.MakeNTMGreatAgain;
import com.makentmgreatagain.tileentity.TileEntityPhasedArrayLaserMiner;
import com.makentmgreatagain.tileentity.TileEntityPhasedArrayLaserMiner.FluidExtractionSpec;
import com.makentmgreatagain.tileentity.TileEntityPhasedArrayLaserMiner.WhitelistEntry;

import cpw.mods.fml.common.FMLCommonHandler;
import cpw.mods.fml.common.registry.GameData;
import net.minecraft.block.Block;
import net.minecraft.block.BlockAir;
import net.minecraft.block.BlockEndPortal;
import net.minecraft.block.BlockFire;
import net.minecraft.block.BlockLiquid;
import net.minecraft.block.BlockPortal;
import net.minecraft.client.Minecraft;
import net.minecraft.client.audio.PositionedSoundRecord;
import net.minecraft.client.gui.GuiScreen;
import net.minecraft.client.gui.GuiTextField;
import net.minecraft.client.renderer.RenderHelper;
import net.minecraft.creativetab.CreativeTabs;
import net.minecraft.item.Item;
import net.minecraft.item.ItemBlock;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.EnumChatFormatting;
import net.minecraft.util.ResourceLocation;
import net.minecraftforge.oredict.OreDictionary;

/**
 * 相控阵激光采矿机独立 5 槽纯白名单搜索弹窗（严格对齐用户精简版 gui_phased_array_laser_miner_filter.png，208×132）。
 *
 * <p>特性：</p>
 * <ul>
 *   <li>仅收录可放置/可挖掘方块（{@link ItemBlock}），复用 {@link PinyinSearchHelper} 支持中文/拼音/注册名/ID:Meta/{@code #矿辞标签} 检索；</li>
 *   <li>左列 5 格蓝灰槽显示已选白名单（上限 5 个，禁用黑名单）；左键移除、右键/Shift 切换矿辞 {@code *} 匹配；</li>
 *   <li>左下 {@code (8, 108)} 动态绘制图集红 {@code ×} {@code (228, 20)} 用于一键清空；</li>
 *   <li>中央 {@code 8×5} 网格：左键精确加入白名单、右键/Shift+左键按矿辞 {@code *} 标签加入白名单。</li>
 * </ul>
 */
public class GUIPhasedArrayLaserMinerFilter extends GuiScreen {

	private static final ResourceLocation TEX = new ResourceLocation(
			MakeNTMGreatAgain.MODID, "textures/gui/gui_phased_array_laser_miner_filter.png");
	private static final ResourceLocation CLICK_SFX = new ResourceLocation("gui.button.press");

	private static final int COLS = 8;
	private static final int ROWS = 5;
	private static final int PER_PAGE = COLS * ROWS;

	private static List<BlockEntry> cachedBlockCatalog = null;
	private static boolean catalogIncludedNei = false;
	private static Set<String> catalogSeenKeys = null;

	private static final class BlockEntry {
		final ItemStack stack;
		final String displayName;
		final String displayLower;
		final String[] displaySyllables;
		final String regLower;
		final String idMeta;
		final String[] oreNames;
		final String oreJoinedLower;

		BlockEntry(ItemStack stack, String displayName, String regName, String idMeta, String[] oreNames) {
			this.stack = stack;
			this.displayName = displayName;
			this.displayLower = PinyinSearchHelper.stripColorLower(displayName);
			this.displaySyllables = PinyinSearchHelper.toSyllables(this.displayLower);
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

	private final TileEntityPhasedArrayLaserMiner miner;
	private final GuiScreen previousScreen;

	private int xSize = 208;
	private int ySize = 132;
	private int guiLeft;
	private int guiTop;

	private GuiTextField searchField;
	private int pageIndex = 0;
	private String lastQuery = "\u0000";
	private final List<BlockEntry> filtered = new ArrayList<BlockEntry>();

	public GUIPhasedArrayLaserMinerFilter(TileEntityPhasedArrayLaserMiner miner, GuiScreen previousScreen) {
		this.miner = miner;
		this.previousScreen = previousScreen;
	}

	@Override
	public void initGui() {
		super.initGui();
		this.guiLeft = (this.width - this.xSize) / 2;
		this.guiTop = (this.height - this.ySize) / 2;

		Keyboard.enableRepeatEvents(true);
		this.searchField = new GuiTextField(this.fontRendererObj, guiLeft + 52, guiTop + 113, 100, 10);
		this.searchField.setMaxStringLength(40);
		this.searchField.setEnableBackgroundDrawing(false);
		this.searchField.setTextColor(0xFFFFFF);
		this.searchField.setDisabledTextColour(0xCCCCCC);
		this.searchField.setFocused(true);

		ensureCatalogBuilt();
		rebuildFiltered();
	}

	@Override
	public void onGuiClosed() {
		Keyboard.enableRepeatEvents(false);
		super.onGuiClosed();
	}

	@Override
	public boolean doesGuiPauseGame() {
		return false;
	}

	@Override
	public void updateScreen() {
		super.updateScreen();
		if(searchField != null) {
			searchField.updateCursorCounter();
			String q = searchField.getText();
			if(!q.equals(lastQuery)) {
				pageIndex = 0;
				rebuildFiltered();
			}
		}
	}

	private void returnToMain() {
		playClick();
		if(previousScreen != null) {
			FMLCommonHandler.instance().showGuiScreen(previousScreen);
		} else {
			this.mc.displayGuiScreen(null);
		}
	}

	private void playClick() {
		this.mc.getSoundHandler().playSound(PositionedSoundRecord.func_147674_a(CLICK_SFX, 1.0F));
	}

	private void sendControl(NBTTagCompound data) {
		PacketDispatcher.wrapper.sendToServer(new NBTControlPacket(data, miner.xCoord, miner.yCoord, miner.zCoord));
		playClick();
	}

	private boolean inRect(int mx, int my, int x, int y, int w, int h) {
		int rx = mx - guiLeft;
		int ry = my - guiTop;
		return rx >= x && rx < x + w && ry >= y && ry < y + h;
	}

	// ==================== 仅收录可挖掘方块（ItemBlock）的索引 ====================
	@SuppressWarnings("unchecked")
	private static void ensureCatalogBuilt() {
		if(cachedBlockCatalog == null) {
			List<BlockEntry> list = new ArrayList<BlockEntry>(4096);
			Set<String> seen = new HashSet<String>(4096);
			Iterator<?> it = Item.itemRegistry.iterator();
			while(it.hasNext()) {
				Item item = (Item) it.next();
				if(!(item instanceof ItemBlock)) continue;
				Block b = ((ItemBlock) item).field_150939_a;
				if(b == null) continue;
				List<ItemStack> subs = new ArrayList<ItemStack>();
				try {
					CreativeTabs tab = item.getCreativeTab();
					item.getSubItems(item, tab, subs);
				} catch(Throwable ignored) {
				}
				if(subs.isEmpty()) {
					subs.add(new ItemStack(item, 1, 0));
				}
				String reg = GameData.getItemRegistry().getNameForObject(item);
				if(reg == null) reg = "";
				int numId = Item.getIdFromItem(item);
				for(int i = 0; i < subs.size(); i++) {
					addBlockStack(list, seen, subs.get(i), reg, numId);
				}
			}
			cachedBlockCatalog = list;
			catalogSeenKeys = seen;
			catalogIncludedNei = false;
		}

		if(!catalogIncludedNei && catalogSeenKeys != null) {
			catalogIncludedNei = appendNeiBlockItems(cachedBlockCatalog, catalogSeenKeys);
		}
	}

	private static boolean isExcludedTechnicalBlock(Block b) {
		return b == null
				|| b instanceof BlockAir
				|| b instanceof BlockFire
				|| b instanceof BlockPortal
				|| b instanceof BlockEndPortal
				|| b instanceof BlockLiquid;
	}

	private static void addBlockStack(List<BlockEntry> list, Set<String> seen, ItemStack st, String reg, int numId) {
		if(st == null || !(st.getItem() instanceof ItemBlock)) return;
		Block b = ((ItemBlock) st.getItem()).field_150939_a;
		if(isExcludedTechnicalBlock(b)) return;
		// 航天版 BlockOre 按星球拆出 11 个同矿变体，白名单匹配已自动兼容全星球 meta，目录只保留 1 个干净图标
		int dmg = (b instanceof BlockOre) ? 0 : st.getItemDamage();
		String key = numId + ":" + dmg;
		if(!seen.add(key)) return;

		ItemStack copy = st.copy();
		copy.stackSize = 1;
		if(b instanceof BlockOre) {
			copy.setItemDamage(0);
		}
		// 预检图标：跳过图标缺失或 getIcon 抛异常的技术/第三方异常方块，防止渲染 GUI 时 NPE 崩溃
		try {
			if(copy.getIconIndex() == null) return;
		} catch(Throwable t) {
			return;
		}
		String disp;
		try {
			disp = copy.getDisplayName();
			if(disp == null) disp = reg;
		} catch(Throwable t) {
			disp = reg;
		}
		String[] ores = getOreNamesFor(copy);
		list.add(new BlockEntry(copy, disp, reg, numId + ":" + dmg, ores));
	}

	private static boolean appendNeiBlockItems(List<BlockEntry> list, Set<String> seen) {
		try {
			Class<?> cls = Class.forName("codechicken.nei.ItemList");
			Object obj = cls.getField("items").get(null);
			if(!(obj instanceof List)) return false;
			List<?> items = (List<?>) obj;
			if(items.isEmpty()) return false;
			Object[] snap = items.toArray();
			for(int i = 0; i < snap.length; i++) {
				if(!(snap[i] instanceof ItemStack)) continue;
				ItemStack st = (ItemStack) snap[i];
				if(st == null || !(st.getItem() instanceof ItemBlock)) continue;
				String reg = GameData.getItemRegistry().getNameForObject(st.getItem());
				if(reg == null) reg = "";
				addBlockStack(list, seen, st, reg, Item.getIdFromItem(st.getItem()));
			}
			return true;
		} catch(ClassNotFoundException e) {
			return true;
		} catch(Throwable ignored) {
			return false;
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

	private void rebuildFiltered() {
		ensureCatalogBuilt();
		String raw = searchField != null ? searchField.getText() : "";
		lastQuery = raw;
		filtered.clear();

		String q = raw.trim().toLowerCase(Locale.ROOT);
		boolean oreOnly = false;
		if(q.startsWith("#")) {
			oreOnly = true;
			q = q.substring(1).trim();
		}

		if(q.isEmpty()) {
			filtered.addAll(cachedBlockCatalog);
		} else {
			String[] tokens = q.split("\\s+");
			for(int i = 0; i < cachedBlockCatalog.size(); i++) {
				BlockEntry e = cachedBlockCatalog.get(i);
				boolean ok = true;
				for(int t = 0; t < tokens.length; t++) {
					String tok = tokens[t];
					if(tok.isEmpty()) continue;
					if(oreOnly) {
						if(!e.oreJoinedLower.contains(tok)) {
							ok = false;
							break;
						}
					} else {
						boolean hit = e.displayLower.contains(tok)
								|| e.regLower.contains(tok)
								|| e.idMeta.equals(tok)
								|| e.idMeta.startsWith(tok + ":")
								|| e.oreJoinedLower.contains(tok)
								|| PinyinSearchHelper.matchesPinyin(e.displaySyllables, tok);
						if(!hit) {
							ok = false;
							break;
						}
					}
				}
				if(ok) filtered.add(e);
			}
		}

		int maxPage = Math.max(0, (filtered.size() - 1) / PER_PAGE);
		if(pageIndex > maxPage) pageIndex = maxPage;
	}

	private int findWhitelistIndex(ItemStack st) {
		if(st == null) return -1;
		for(int i = 0; i < miner.whitelist.size(); i++) {
			ItemStack s = miner.whitelist.get(i).sample;
			if(s != null && s.getItem() == st.getItem() && s.getItemDamage() == st.getItemDamage()) {
				return i;
			}
		}
		return -1;
	}

	// ==================== 输入处理 ====================
	@Override
	public void handleMouseInput() {
		super.handleMouseInput();
		int wheel = Mouse.getEventDWheel();
		if(wheel == 0) return;
		int maxPage = Math.max(0, (filtered.size() - 1) / PER_PAGE);
		if(wheel < 0 && pageIndex < maxPage) pageIndex++;
		else if(wheel > 0 && pageIndex > 0) pageIndex--;
	}

	@Override
	protected void keyTyped(char typedChar, int keyCode) {
		if(keyCode == Keyboard.KEY_ESCAPE) {
			returnToMain();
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
				pageIndex = 0;
				rebuildFiltered();
			}
			return;
		}
		super.keyTyped(typedChar, keyCode);
	}

	@Override
	protected void mouseClicked(int mx, int my, int button) {
		super.mouseClicked(mx, my, button);

		// 搜索框点击
		if(searchField != null) {
			boolean hitSearch = inRect(mx, my, 49, 109, 106, 16);
			searchField.setFocused(hitSearch);
			if(hitSearch) {
				searchField.mouseClicked(mx, my, button);
				return;
			}
		}

		// Enter/聚焦按钮 (31,109, 16×16)
		if(inRect(mx, my, 31, 109, 16, 16)) {
			if(searchField != null) searchField.setFocused(!searchField.isFocused());
			playClick();
			return;
		}

		// 清空搜索按钮 (157,109, 16×16)
		if(inRect(mx, my, 157, 109, 16, 16)) {
			if(searchField != null) {
				searchField.setText("");
				searchField.setFocused(true);
				pageIndex = 0;
				rebuildFiltered();
			}
			playClick();
			return;
		}

		// 右列：上翻 (182,17)、下翻 (182,35)、关闭 (182,109)
		int maxPage = Math.max(0, (filtered.size() - 1) / PER_PAGE);
		if(inRect(mx, my, 182, 17, 16, 16)) {
			if(pageIndex > 0) pageIndex--;
			playClick();
			return;
		}
		if(inRect(mx, my, 182, 35, 16, 16)) {
			if(pageIndex < maxPage) pageIndex++;
			playClick();
			return;
		}
		if(inRect(mx, my, 182, 109, 16, 16)) {
			returnToMain();
			return;
		}

		// 左列 5 格白名单槽 (8, 17 + i*18, 18×18)
		for(int i = 0; i < TileEntityPhasedArrayLaserMiner.MAX_WHITELIST; i++) {
			if(inRect(mx, my, 8, 17 + i * 18, 18, 18)) {
				if(i < miner.whitelist.size()) {
					boolean shift = Keyboard.isKeyDown(Keyboard.KEY_LSHIFT) || Keyboard.isKeyDown(Keyboard.KEY_RSHIFT);
					NBTTagCompound data = new NBTTagCompound();
					if(button == 1 || shift) {
						data.setInteger("toggleWhitelistOre", i);
					} else {
						data.setInteger("removeWhitelist", i);
					}
					sendControl(data);
				}
				return;
			}
		}

		// 中央 8×5 方块目录网格 (31, 17, 144×90)
		int start = pageIndex * PER_PAGE;
		for(int i = 0; i < PER_PAGE && start + i < filtered.size(); i++) {
			int col = i % COLS;
			int row = i / COLS;
			int sx = 31 + col * 18;
			int sy = 17 + row * 18;
			if(inRect(mx, my, sx, sy, 18, 18)) {
				BlockEntry entry = filtered.get(start + i);
				boolean shift = Keyboard.isKeyDown(Keyboard.KEY_LSHIFT) || Keyboard.isKeyDown(Keyboard.KEY_RSHIFT);
				boolean wantOre = (button == 1 || shift);
				int existing = findWhitelistIndex(entry.stack);

				NBTTagCompound data = new NBTTagCompound();
				if(existing >= 0 && !wantOre) {
					// 已在白名单内，普通左键直接移除
					data.setInteger("removeWhitelist", existing);
					sendControl(data);
				} else if(existing >= 0) {
					NBTTagCompound itemTag = new NBTTagCompound();
					entry.stack.writeToNBT(itemTag);
					data.setTag("addWhitelist", itemTag);
					data.setBoolean("oreDict", wantOre);
					sendControl(data);
				} else if(miner.whitelist.size() < TileEntityPhasedArrayLaserMiner.MAX_WHITELIST) {
					// 自动检测流体上限：所有已选方块产出的去重流体种类超过 2 种时拒绝加入
					if(TileEntityPhasedArrayLaserMiner.countDistinctWhitelistFluids(miner.whitelist, entry.stack)
							<= TileEntityPhasedArrayLaserMiner.MAX_DISTINCT_FLUIDS) {
						NBTTagCompound itemTag = new NBTTagCompound();
						entry.stack.writeToNBT(itemTag);
						data.setTag("addWhitelist", itemTag);
						data.setBoolean("oreDict", wantOre);
						sendControl(data);
					}
				}
				return;
			}
		}
	}

	// ==================== 渲染 ====================
	@Override
	public void drawScreen(int mx, int my, float interp) {
		this.drawDefaultBackground();

		GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
		Minecraft.getMinecraft().getTextureManager().bindTexture(TEX);
		this.drawTexturedModalRect(guiLeft, guiTop, 0, 0, this.xSize, this.ySize);

		// 右列悬停高亮（图集 210, 0..79）
		if(inRect(mx, my, 182, 17, 16, 16)) this.drawTexturedModalRect(guiLeft + 182, guiTop + 17, 210, 0, 16, 16);
		if(inRect(mx, my, 182, 35, 16, 16)) this.drawTexturedModalRect(guiLeft + 182, guiTop + 35, 210, 16, 16, 16);
		if(inRect(mx, my, 182, 109, 16, 16)) this.drawTexturedModalRect(guiLeft + 182, guiTop + 109, 210, 32, 16, 16);
		if(inRect(mx, my, 157, 109, 16, 16)) this.drawTexturedModalRect(guiLeft + 157, guiTop + 109, 210, 48, 16, 16);
		if(inRect(mx, my, 31, 109, 16, 16)) this.drawTexturedModalRect(guiLeft + 31, guiTop + 109, 210, 64, 16, 16);

		// 标题与页码
		int maxPage = Math.max(1, (filtered.size() + PER_PAGE - 1) / PER_PAGE);
		String title = I18nUtil.resolveKey("mnga.laser_miner.filter.title",
				miner.whitelist.size(), TileEntityPhasedArrayLaserMiner.MAX_WHITELIST);
		this.fontRendererObj.drawString(title, guiLeft + 9, guiTop + 6, 0x303030);
		String pageStr = (pageIndex + 1) + "/" + maxPage;
		this.fontRendererObj.drawString(pageStr, guiLeft + 198 - this.fontRendererObj.getStringWidth(pageStr), guiTop + 6, 0x303030);

		// 搜索输入框
		if(searchField != null) {
			if(searchField.isFocused()) {
				drawRect(guiLeft + 49, guiTop + 109, guiLeft + 155, guiTop + 110, 0xFF4CFF00);
				drawRect(guiLeft + 49, guiTop + 124, guiLeft + 155, guiTop + 125, 0xFF4CFF00);
			}
			searchField.drawTextBox();
		}

		// 渲染物品图标（左列 5 槽 + 中央 8×5 网格）
		List<String> hoverTooltip = null;
		RenderHelper.enableGUIStandardItemLighting();
		GL11.glEnable(GL12.GL_RESCALE_NORMAL);

		// 1. 左列 5 格已选白名单
		for(int i = 0; i < TileEntityPhasedArrayLaserMiner.MAX_WHITELIST; i++) {
			int sx = guiLeft + 9;
			int sy = guiTop + 18 + i * 18;
			if(i < miner.whitelist.size()) {
				WhitelistEntry we = miner.whitelist.get(i);
				if(we.sample != null) {
					drawItemIcon(we.sample, sx, sy);
					if(we.matchOreDict) {
						GL11.glDisable(GL11.GL_LIGHTING);
						GL11.glDisable(GL11.GL_DEPTH_TEST);
						this.fontRendererObj.drawStringWithShadow("*", sx + 10, sy + 1, 0xFF55FF);
						GL11.glEnable(GL11.GL_DEPTH_TEST);
						GL11.glEnable(GL11.GL_LIGHTING);
					}
					if(inRect(mx, my, 8, 17 + i * 18, 18, 18)) {
						hoverTooltip = buildWhitelistTooltip(we, i);
					}
				}
			} else if(inRect(mx, my, 8, 17 + i * 18, 18, 18)) {
				hoverTooltip = new ArrayList<String>();
				hoverTooltip.add(EnumChatFormatting.GRAY + I18nUtil.resolveKey("mnga.laser_miner.filter.empty_slot", i + 1));
			}
		}

		// 2. 中央 8×5 方块目录
		int start = pageIndex * PER_PAGE;
		for(int i = 0; i < PER_PAGE && start + i < filtered.size(); i++) {
			int col = i % COLS;
			int row = i / COLS;
			int sx = guiLeft + 32 + col * 18;
			int sy = guiTop + 18 + row * 18;
			BlockEntry entry = filtered.get(start + i);
			drawItemIcon(entry.stack, sx, sy);

			int wlIdx = findWhitelistIndex(entry.stack);
			if(wlIdx >= 0) {
				GL11.glDisable(GL11.GL_LIGHTING);
				GL11.glDisable(GL11.GL_DEPTH_TEST);
				GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
				Minecraft.getMinecraft().getTextureManager().bindTexture(TEX);
				this.drawTexturedModalRect(sx - 1, sy - 1, 228, 0, 18, 18);
				if(miner.whitelist.get(wlIdx).matchOreDict) {
					this.fontRendererObj.drawStringWithShadow("*", sx + 10, sy + 1, 0xFF55FF);
				}
				GL11.glEnable(GL11.GL_DEPTH_TEST);
				GL11.glEnable(GL11.GL_LIGHTING);
			}

			if(inRect(mx, my, 31 + col * 18, 17 + row * 18, 18, 18)) {
				GL11.glDisable(GL11.GL_LIGHTING);
				GL11.glDisable(GL11.GL_DEPTH_TEST);
				drawRect(sx, sy, sx + 16, sy + 16, 0x44FFFFFF);
				GL11.glEnable(GL11.GL_DEPTH_TEST);
				GL11.glEnable(GL11.GL_LIGHTING);
				hoverTooltip = buildCatalogTooltip(entry, wlIdx);
			}
		}

		GL11.glDisable(GL12.GL_RESCALE_NORMAL);
		RenderHelper.disableStandardItemLighting();

		// 按钮 Tooltip
		if(hoverTooltip == null) {
			if(inRect(mx, my, 157, 109, 16, 16)) {
				hoverTooltip = new ArrayList<String>();
				hoverTooltip.add(EnumChatFormatting.YELLOW + I18nUtil.resolveKey("mnga.laser_miner.filter.clear_search"));
				hoverTooltip.add(EnumChatFormatting.GRAY + I18nUtil.resolveKey("mnga.laser_miner.filter.search_tip"));
			} else if(inRect(mx, my, 182, 109, 16, 16)) {
				hoverTooltip = new ArrayList<String>();
				hoverTooltip.add(EnumChatFormatting.GRAY + I18nUtil.resolveKey("mnga.laser_miner.filter.close"));
			}
		}

		if(hoverTooltip != null && !hoverTooltip.isEmpty()) {
			this.func_146283_a(hoverTooltip, mx, my);
		}
	}

	private void drawItemIcon(ItemStack stack, int x, int y) {
		if(stack == null) return;
		this.zLevel = 100.0F;
		itemRender.zLevel = 100.0F;
		try {
			itemRender.renderItemAndEffectIntoGUI(this.fontRendererObj, this.mc.getTextureManager(), stack, x, y);
		} catch(Throwable t) {
			// 兜底保护：第三方模组异常动态渲染物品失败时绘制占位框，避免崩溃踢出玩家
			drawRect(x + 2, y + 2, x + 14, y + 14, 0x66AA3333);
		} finally {
			itemRender.zLevel = 0.0F;
			this.zLevel = 0.0F;
		}
	}

	private void appendFluidSpecTooltip(List<String> list, ItemStack stack) {
		FluidExtractionSpec spec = TileEntityPhasedArrayLaserMiner.resolveFluidExtraction(stack);
		if(spec == null) return;
		StringBuilder sb = new StringBuilder();
		if(spec.fluid0 != null && spec.fluid0 != Fluids.NONE && spec.amount0 > 0) {
			sb.append(I18nUtil.resolveKey(spec.fluid0.getUnlocalizedName())).append(' ').append(spec.amount0).append(" mB");
		}
		if(spec.fluid1 != null && spec.fluid1 != Fluids.NONE && spec.amount1 > 0) {
			if(sb.length() > 0) sb.append(" + ");
			sb.append(I18nUtil.resolveKey(spec.fluid1.getUnlocalizedName())).append(' ').append(spec.amount1).append(" mB");
		}
		if(sb.length() > 0) {
			list.add(EnumChatFormatting.AQUA + I18nUtil.resolveKey("mnga.laser_miner.filter.fluid_out", sb.toString()));
		}
		if(spec.blockSilkTouch) {
			list.add(EnumChatFormatting.GOLD + I18nUtil.resolveKey("mnga.laser_miner.filter.no_silk"));
		}
	}

	private List<String> buildWhitelistTooltip(WhitelistEntry we, int slotIdx) {
		List<String> list = new ArrayList<String>();
		list.add(EnumChatFormatting.WHITE + we.sample.getDisplayName());
		appendFluidSpecTooltip(list, we.sample);
		if(we.matchOreDict) {
			list.add(EnumChatFormatting.LIGHT_PURPLE + I18nUtil.resolveKey("mnga.laser_miner.filter.mode_oredict"));
			String[] ores = getOreNamesFor(we.sample);
			if(ores.length > 0) {
				StringBuilder sb = new StringBuilder();
				for(int i = 0; i < ores.length && i < 4; i++) {
					if(i > 0) sb.append(", ");
					sb.append('#').append(ores[i]);
				}
				list.add(EnumChatFormatting.GRAY + sb.toString());
			}
		} else {
			list.add(EnumChatFormatting.AQUA + I18nUtil.resolveKey("mnga.laser_miner.filter.mode_exact"));
		}
		list.add(EnumChatFormatting.DARK_GRAY + I18nUtil.resolveKey("mnga.laser_miner.filter.slot_hint"));
		return list;
	}

	private List<String> buildCatalogTooltip(BlockEntry entry, int wlIdx) {
		List<String> list = new ArrayList<String>();
		list.add(EnumChatFormatting.WHITE + entry.displayName);
		list.add(EnumChatFormatting.DARK_GRAY + entry.regLower + " (" + entry.idMeta + ")");
		appendFluidSpecTooltip(list, entry.stack);
		if(entry.oreNames.length > 0) {
			StringBuilder sb = new StringBuilder();
			for(int i = 0; i < entry.oreNames.length && i < 4; i++) {
				if(i > 0) sb.append(", ");
				sb.append('#').append(entry.oreNames[i]);
			}
			list.add(EnumChatFormatting.LIGHT_PURPLE + sb.toString());
		}
		if(wlIdx >= 0) {
			list.add(EnumChatFormatting.GREEN + I18nUtil.resolveKey("mnga.laser_miner.filter.already_added"));
		} else if(miner.whitelist.size() >= TileEntityPhasedArrayLaserMiner.MAX_WHITELIST) {
			list.add(EnumChatFormatting.RED + I18nUtil.resolveKey("mnga.laser_miner.filter.full"));
		} else if(TileEntityPhasedArrayLaserMiner.countDistinctWhitelistFluids(miner.whitelist, entry.stack)
				> TileEntityPhasedArrayLaserMiner.MAX_DISTINCT_FLUIDS) {
			list.add(EnumChatFormatting.RED + I18nUtil.resolveKey("mnga.laser_miner.filter.fluid_limit"));
		} else {
			list.add(EnumChatFormatting.YELLOW + I18nUtil.resolveKey("mnga.laser_miner.filter.add_hint"));
		}
		return list;
	}
}
