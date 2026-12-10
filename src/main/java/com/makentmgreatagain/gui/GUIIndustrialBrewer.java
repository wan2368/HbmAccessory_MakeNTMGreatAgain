package com.makentmgreatagain.gui;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Random;

import org.lwjgl.input.Keyboard;
import org.lwjgl.opengl.GL11;

import com.hbm.hazard.HazardSystem;
import com.makentmgreatagain.MakeNTMGreatAgain;
import com.makentmgreatagain.brew.BrewData;
import com.makentmgreatagain.brew.BrewEngine;
import com.makentmgreatagain.brew.BrewLocalization;
import com.makentmgreatagain.brew.BrewRegistry;
import com.makentmgreatagain.container.ContainerIndustrialBrewer;
import com.makentmgreatagain.init.ModNetwork;
import com.makentmgreatagain.items.ItemIndustrialBottle;
import com.makentmgreatagain.packet.BrewerControlPacket;
import com.makentmgreatagain.tileentity.TileEntityIndustrialBrewer;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.Tessellator;
import net.minecraft.client.resources.I18n;
import net.minecraft.entity.player.InventoryPlayer;
import net.minecraft.util.EnumChatFormatting;
import net.minecraft.util.ResourceLocation;

/**
 * 工业酿造机 GUI（1:1 像素对齐用户重绘的 {@code gui_industrial_brewer.png} 320×256，实画 176×197）：
 * <ul>
 *   <li>左侧供电模块：电力条 (8,19, 16×49，取自 U=176,V=0) + 电池槽 (8,70)；</li>
 *   <li>基底流体槽 (41,19, 16×50) + 识别码槽 (41,71)；3 个自由配料槽 (63/81/99, 19)；</li>
 *   <li>空瓶输入槽 (63,53)；12×12 酒液属性水滴格 (84,56)；陈酿/放射源槽 (81,71)；成品酒瓶槽 (99,71)；</li>
 *   <li>右侧固体副产物槽 (134,53) + 副产流体输出槽 (152,19, 16×50)；</li>
 *   <li>中段管道酿造进度动画 (63,37, 85×32，取自 U=192,V=14 自左向右平滑点亮)；</li>
 *   <li>底部 3 个 4 挡可调指针盘：(120,72) 酿造路线、(137,72) 温控挡位、(154,72) 陈酿/辐照深度，
 *       图集 4 帧指针位于 (192 + state*14, 0, 14×14)，左键顺时针 / 右键逆时针切换。</li>
 * </ul>
 */
public class GUIIndustrialBrewer extends com.hbm.inventory.gui.GuiInfoContainer {

	private static final ResourceLocation TEXTURE = new ResourceLocation(
			MakeNTMGreatAgain.MODID, "textures/gui/gui_industrial_brewer.png");
	private static final double TEX_W = 320.0D;
	private static final double TEX_H = 256.0D;

	private static final int W = 176;
	private static final int H = 197;

	private static final int POWER_X = 8, POWER_Y = 19, POWER_W = 16, POWER_H = 50;
	private static final int POWER_U = 176, POWER_V = 0, POWER_SRC_H = 49;

	private static final int BASE_TANK_X = 41, SIDE_TANK_X = 152, TANK_Y = 19, TANK_W = 16, TANK_H = 50;

	private static final int PIPE_X = 62, PIPE_Y = 37, PIPE_W = 86, PIPE_H = 32;
	private static final int PIPE_U = 192, PIPE_V = 14;

	private static final int THERM_X = 123, THERM_Y = 19, THERM_W = 6, THERM_H = 16;
	private static final int THERM_U = 176, THERM_V = 49;

	private static final int ATTR_X = 83, ATTR_Y = 55, ATTR_W = 14, ATTR_H = 14;

	private static final int[] DIAL_X = new int[] { 120, 137, 154 };
	private static final int DIAL_Y = 72;
	private static final int DIAL_SIZE = 14;
	private static final int DIAL_ATLAS_U = 192;
	private static final int DIAL_ATLAS_V = 0;

	private final TileEntityIndustrialBrewer te;

	/** 客户端短暂预测值，点击旋钮时指针立刻响应无回弹 */
	private final int[] pendingDial = new int[] { -1, -1, -1 };
	private final long[] pendingUntil = new long[3];

	public GUIIndustrialBrewer(InventoryPlayer invPlayer, TileEntityIndustrialBrewer te) {
		super(new ContainerIndustrialBrewer(invPlayer, te));
		this.te = te;
		this.xSize = W;
		this.ySize = H;
	}

	private int getEffectiveDial(int idx) {
		int actual = idx == 0 ? te.routeId : (idx == 1 ? te.tempTier : te.agingTier);
		if(pendingDial[idx] >= 0) {
			if(actual == pendingDial[idx] || System.currentTimeMillis() > pendingUntil[idx]) {
				pendingDial[idx] = -1;
			} else {
				return pendingDial[idx];
			}
		}
		return Math.max(0, Math.min(3, actual));
	}

	private void drawTex(int x, int y, int u, int v, int w, int h) {
		double u0 = u / TEX_W;
		double u1 = (u + w) / TEX_W;
		double v0 = v / TEX_H;
		double v1 = (v + h) / TEX_H;
		Tessellator tess = Tessellator.instance;
		tess.startDrawingQuads();
		tess.addVertexWithUV(x,     y + h, this.zLevel, u0, v1);
		tess.addVertexWithUV(x + w, y + h, this.zLevel, u1, v1);
		tess.addVertexWithUV(x + w, y,     this.zLevel, u1, v0);
		tess.addVertexWithUV(x,     y,     this.zLevel, u0, v0);
		tess.draw();
	}

	@Override
	protected void drawGuiContainerBackgroundLayer(float interp, int mouseX, int mouseY) {
		GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
		Minecraft.getMinecraft().getTextureManager().bindTexture(TEXTURE);

		// 1. 主界面底图（176×197）
		drawTex(guiLeft, guiTop, 0, 0, W, H);

		// 2. 左侧电力条（内腔 16×50，位于 y=19..68；源渐变取自 U=176, V=0..48 映射到 50px，避免越界采到温度计）
		if(te.power > 0L) {
			int ph = (int) Math.min(POWER_H, te.power * POWER_H / TileEntityIndustrialBrewer.MAX_POWER);
			if(ph > 0) {
				double u0 = POWER_U / TEX_W;
				double u1 = (POWER_U + POWER_W) / TEX_W;
				double v0 = (POWER_V + POWER_SRC_H * (1.0D - (double) ph / (double) POWER_H)) / TEX_H;
				double v1 = (POWER_V + POWER_SRC_H) / TEX_H;
				int dx = guiLeft + POWER_X;
				int dy = guiTop + POWER_Y + POWER_H - ph;
				Tessellator tess = Tessellator.instance;
				tess.startDrawingQuads();
				tess.addVertexWithUV(dx,           dy + ph, this.zLevel, u0, v1);
				tess.addVertexWithUV(dx + POWER_W, dy + ph, this.zLevel, u1, v1);
				tess.addVertexWithUV(dx + POWER_W, dy,      this.zLevel, u1, v0);
				tess.addVertexWithUV(dx,           dy,      this.zLevel, u0, v0);
				tess.draw();
			}
		}

		// 3. 温度计水银柱（位于 123,19, 6×16，取自 U=176, V=49，按当前温度相对目标温度自底向上爬升）
		double tgtTemp = te.getTargetTempC();
		double heatFrac = Math.max(0.0D, Math.min(1.0D, (te.currentTempC - 20.0D) / Math.max(1.0D, tgtTemp - 20.0D)));
		int th = (int) Math.round(heatFrac * THERM_H);
		if(th > 0) {
			GL11.glEnable(GL11.GL_BLEND);
			GL11.glBlendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA);
			drawTex(guiLeft + THERM_X, guiTop + THERM_Y + THERM_H - th,
					THERM_U, THERM_V + (THERM_H - th), THERM_W, th);
			GL11.glDisable(GL11.GL_BLEND);
		}

		// 4. 中段管道进度动画（取自 U=192, V=14, 86×32，达温酿造后自左向右平滑点亮）
		if(te.progress > 0 && te.maxProgress > 0) {
			int pw = Math.min(PIPE_W, Math.round((float) te.progress * PIPE_W / (float) te.maxProgress));
			if(pw > 0) {
				GL11.glEnable(GL11.GL_BLEND);
				GL11.glBlendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA);
				drawTex(guiLeft + PIPE_X, guiTop + PIPE_Y, PIPE_U, PIPE_V, pw, PIPE_H);
				GL11.glDisable(GL11.GL_BLEND);
			}
		}

		// 5. 3 个 4 挡可调指针盘（取自 U=192 + state*14, V=0, 14×14）
		GL11.glEnable(GL11.GL_BLEND);
		GL11.glBlendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA);
		for(int i = 0; i < 3; i++) {
			int st = getEffectiveDial(i);
			drawTex(guiLeft + DIAL_X[i], guiTop + DIAL_Y, DIAL_ATLAS_U + st * DIAL_SIZE, DIAL_ATLAS_V, DIAL_SIZE, DIAL_SIZE);
		}
		GL11.glDisable(GL11.GL_BLEND);

		// 6. 双流体罐实时液柱（左侧基底输入罐 + 右侧副产输出罐）
		te.tanks[0].renderTank(guiLeft + BASE_TANK_X, guiTop + TANK_Y + TANK_H, this.zLevel, TANK_W, TANK_H);
		te.tanks[1].renderTank(guiLeft + SIDE_TANK_X, guiTop + TANK_Y + TANK_H, this.zLevel, TANK_W, TANK_H);
	}

	@Override
	protected void drawGuiContainerForegroundLayer(int mouseX, int mouseY) {
		String title = I18n.format(te.getName());
		this.fontRendererObj.drawString(title, 40, 6, 4210752);
		this.fontRendererObj.drawString(I18n.format("container.inventory"), 8, 104, 4210752);
	}

	@Override
	public void drawScreen(int mouseX, int mouseY, float interp) {
		super.drawScreen(mouseX, mouseY, interp);

		// 电力条与双流体罐悬停信息
		this.drawElectricityInfo(this, mouseX, mouseY,
				guiLeft + POWER_X, guiTop + POWER_Y, POWER_W, POWER_H,
				te.power, TileEntityIndustrialBrewer.MAX_POWER);
		te.tanks[0].renderTankInfo(this, mouseX, mouseY, guiLeft + BASE_TANK_X, guiTop + TANK_Y, TANK_W, TANK_H);
		te.tanks[1].renderTankInfo(this, mouseX, mouseY, guiLeft + SIDE_TANK_X, guiTop + TANK_Y, TANK_W, TANK_H);

		int rx = mouseX - guiLeft;
		int ry = mouseY - guiTop;

		// 12×12 酒液属性水滴格 (84,56)：每 1.2 秒采样一次随机成瓶结果，真实反映成瓶波动；默认最多显示 5 条效果，Shift 展开详情
		if(rx >= ATTR_X && rx < ATTR_X + ATTR_W && ry >= ATTR_Y && ry < ATTR_Y + ATTR_H) {
			long bucket = System.currentTimeMillis() / 1200L;
			Random previewRand = new Random(bucket * 6364136223846793005L + 1442695040888963407L);
			BrewData d = te.computePreview(previewRand);
			if(d != null) {
				boolean shift = Keyboard.isKeyDown(Keyboard.KEY_LSHIFT) || Keyboard.isKeyDown(Keyboard.KEY_RSHIFT);
				List<String> tip = new ArrayList<String>();
				tip.add(EnumChatFormatting.AQUA + I18n.format("mnga.brew.gui.attr_title")
						+ EnumChatFormatting.DARK_GRAY + " · " + d.getGradeColor() + d.getDisplayName());
				tip.add(d.getGradeColor() + "[" + d.getGradeCode() + " · " + I18n.format(d.getGradeLangKey()) + "] "
						+ EnumChatFormatting.WHITE + String.format(Locale.ROOT, "%.1f / 100", d.score)
						+ EnumChatFormatting.DARK_GRAY + " " + I18n.format("mnga.brew.gui.random_tag"));

				String routeStr = I18n.format(BrewData.getRouteLangKey(getEffectiveDial(0)));
				String agingStr = I18n.format(BrewData.getAgingLangKey(d.agingMode));
				String yrStr = d.agingYears > 0 ? (" " + I18n.format("mnga.brew.years", d.agingYears)) : "";
				tip.add(EnumChatFormatting.GOLD + String.format(Locale.ROOT, "%.1f%% vol", d.abv)
						+ EnumChatFormatting.DARK_GRAY + " | " + EnumChatFormatting.YELLOW + routeStr
						+ EnumChatFormatting.DARK_GRAY + " | "
						+ (d.cherenkovGlow ? EnumChatFormatting.AQUA : EnumChatFormatting.GRAY) + agingStr + yrStr);

				if(!d.flavorTags.isEmpty()) {
					StringBuilder sb = new StringBuilder();
					for(int i = 0; i < d.flavorTags.size(); i++) {
						if(i > 0) sb.append(" · ");
						sb.append(BrewLocalization.localizeTag(d.flavorTags.get(i)));
					}
					tip.add(EnumChatFormatting.AQUA + I18n.format("mnga.brew.label.flavors", sb.toString()));
				}

				ItemIndustrialBottle.appendEffectTooltipLines(tip, d, shift);
				if(d.hasPreservedHazards()) {
					HazardSystem.addFullTooltip(ItemIndustrialBottle.createFilled(d), this.mc.thePlayer, tip);
				}
				if(d.hasDropHazard()) {
					int maxLv = d.getMaxDropHazardLevel();
					String lvSuffix = maxLv > 1 ? (" Lv." + maxLv) : "";
					tip.add(EnumChatFormatting.RED + "[" + com.hbm.util.i18n.I18nUtil.resolveKey("trait.drop") + lvSuffix + "]");
				}
				if(d.isNukeArmed()) {
					tip.add(EnumChatFormatting.DARK_RED + I18n.format(ItemIndustrialBottle.getNukeArmedLangKey(d.nukeType), d.nukeCoreYield));
				}
				float blastPwr = d.hazExplosive + d.hazHydro;
				if(blastPwr >= 1.5F) {
					tip.add(EnumChatFormatting.RED + I18n.format("mnga.brew.label.blast_power",
							String.format(Locale.ROOT, "%.1f", blastPwr)));
				}

				if(shift) {
					if(d.blendDepth > 0) {
						String depthKey = d.blendDepth >= 3 ? "mnga.brew.label.depth_abyss"
								: (d.blendDepth == 2 ? "mnga.brew.label.depth_dark" : "mnga.brew.label.depth_blend");
						tip.add((d.blendDepth >= 2 ? EnumChatFormatting.DARK_PURPLE : EnumChatFormatting.GOLD)
								+ I18n.format(depthKey, d.blendDepth));
					}
					if(!d.brewedItems.isEmpty()) {
						String listSep = I18n.format("mnga.brew.list_sep");
						StringBuilder hb = new StringBuilder();
						for(int i = 0; i < d.brewedItems.size(); i++) {
							if(i > 0) hb.append(listSep);
							hb.append(d.brewedItems.get(i));
						}
						tip.add(EnumChatFormatting.YELLOW + I18n.format("mnga.brew.label.history_prefix") + hb.toString());
					}
					double[] win = BrewEngine.getRouteTempWindow(getEffectiveDial(0));
					double tgt = TileEntityIndustrialBrewer.TEMP_TIERS[getEffectiveDial(1)];
					EnumChatFormatting tClr = tgt >= win[2] ? EnumChatFormatting.RED
							: (tgt >= win[0] && tgt <= win[1] ? EnumChatFormatting.GREEN : EnumChatFormatting.YELLOW);
					tip.add(tClr + I18n.format("mnga.brew.gui.temp_tip",
							String.format(Locale.ROOT, "%.1f", te.currentTempC),
							String.format(Locale.ROOT, "%.0f", tgt))
							+ EnumChatFormatting.GRAY + " (" + (int) win[0] + "~" + (int) win[1] + "°C)");
					tip.add(EnumChatFormatting.GRAY + I18n.format("mnga.brew.label.radar",
							d.sweet, d.sour, d.bitter, d.spicy));
					float catRad = BrewRegistry.getCatalystRadiation(te.slots[TileEntityIndustrialBrewer.SLOT_CATALYST]);
					if(catRad > 0.05F) {
						tip.add(EnumChatFormatting.AQUA + I18n.format("mnga.brew.gui.rad_source",
								String.format(Locale.ROOT, "%.1f", catRad)));
					}
					tip.add(EnumChatFormatting.DARK_GRAY + I18n.format("mnga.brew.gui.anvil_rename_hint"));
				} else {
					tip.add(EnumChatFormatting.DARK_GRAY + I18n.format("mnga.brew.shift_hint"));
				}
				drawWrappedHoveringText(tip, mouseX, mouseY, 175);
			}
			return;
		}

		// 温度计悬停提示 (122..129, 18..35)
		if(rx >= THERM_X - 1 && rx < THERM_X + THERM_W + 1 && ry >= THERM_Y - 1 && ry < THERM_Y + THERM_H + 1) {
			List<String> tip = new ArrayList<String>();
			double tgt = te.getTargetTempC();
			double[] win = BrewEngine.getRouteTempWindow(getEffectiveDial(0));
			tip.add(EnumChatFormatting.GOLD + I18n.format("mnga.brew.therm.title"));
			tip.add(I18n.format("mnga.brew.gui.temp_tip",
					String.format(Locale.ROOT, "%.1f", te.currentTempC),
					String.format(Locale.ROOT, "%.0f", tgt)));
			tip.add(EnumChatFormatting.GREEN + I18n.format("mnga.brew.gui.opt_temp",
					(int) win[0], (int) win[1], (int) win[2]));
			String stKey = te.brewing ? "mnga.brew.therm.brewing"
					: (te.heating ? (te.currentTempC < tgt ? "mnga.brew.therm.heating" : "mnga.brew.therm.cooling")
							: "mnga.brew.therm.idle");
			EnumChatFormatting stClr = te.brewing ? EnumChatFormatting.GREEN
					: (te.heating ? EnumChatFormatting.YELLOW : EnumChatFormatting.GRAY);
			tip.add(stClr + I18n.format(stKey));
			drawWrappedHoveringText(tip, mouseX, mouseY, 155);
			return;
		}

		// 3 个 4 挡可调指针盘悬停提示
		for(int i = 0; i < 3; i++) {
			if(rx >= DIAL_X[i] && rx < DIAL_X[i] + DIAL_SIZE && ry >= DIAL_Y && ry < DIAL_Y + DIAL_SIZE) {
				drawWrappedHoveringText(buildDialTooltip(i), mouseX, mouseY, 165);
				return;
			}
		}

		// 空槽位简介提示：仅当该槽位为空（无物品）时显示；电池槽与流体识别码槽不显示标题和简介
		for(int sIdx = 0; sIdx < ContainerIndustrialBrewer.MACHINE_SLOT_COUNT; sIdx++) {
			net.minecraft.inventory.Slot slot = (net.minecraft.inventory.Slot) this.inventorySlots.inventorySlots.get(sIdx);
			if(slot.getHasStack()) continue;
			int sx = slot.xDisplayPosition;
			int sy = slot.yDisplayPosition;
			if(rx >= sx && rx < sx + 16 && ry >= sy && ry < sy + 16) {
				List<String> slotTip = buildEmptySlotTooltip(slot.getSlotIndex());
				if(slotTip != null && !slotTip.isEmpty()) {
					drawWrappedHoveringText(slotTip, mouseX, mouseY, 140);
				}
				return;
			}
		}
	}

	/** 自动按最大像素宽度折行绘制悬停提示，并在行数过多时支持 Shift+Z / Shift+X 翻页。 */
	@SuppressWarnings("unchecked")
	private void drawWrappedHoveringText(List<String> lines, int mouseX, int mouseY, int maxWidth) {
		if(lines == null || lines.isEmpty()) return;
		List<String> wrapped = new ArrayList<String>(lines.size() + 4);
		for(int i = 0; i < lines.size(); i++) {
			String line = lines.get(i);
			if(line == null || line.length() == 0) {
				wrapped.add("");
			} else {
				com.makentmgreatagain.client.BrewTooltipHelper.wrapInto(line, maxWidth, wrapped);
			}
		}
		String first = lines.get(0);
		com.makentmgreatagain.client.BrewTooltipHelper.paginateLines(
				wrapped, "brewer_gui:" + maxWidth + ":" + (first != null ? first : ""), 1);
		this.drawHoveringText(wrapped, mouseX, mouseY, this.fontRendererObj);
	}

	private List<String> buildEmptySlotTooltip(int slotIdx) {
		List<String> tip = new ArrayList<String>();
		switch(slotIdx) {
		case TileEntityIndustrialBrewer.SLOT_BATTERY:
		case TileEntityIndustrialBrewer.SLOT_FLUID_ID:
			return null;
		case TileEntityIndustrialBrewer.SLOT_ING_1:
		case TileEntityIndustrialBrewer.SLOT_ING_2:
		case TileEntityIndustrialBrewer.SLOT_ING_3:
			tip.add(EnumChatFormatting.GREEN + I18n.format("mnga.brew.slot.ing.title"));
			tip.add(EnumChatFormatting.GRAY + I18n.format("mnga.brew.slot.ing.desc"));
			break;
		case TileEntityIndustrialBrewer.SLOT_CATALYST:
			tip.add(EnumChatFormatting.GOLD + I18n.format("mnga.brew.slot.catalyst.title"));
			tip.add(EnumChatFormatting.GRAY + I18n.format("mnga.brew.slot.catalyst.desc1"));
			tip.add(EnumChatFormatting.GRAY + I18n.format("mnga.brew.slot.catalyst.desc3"));
			tip.add(EnumChatFormatting.GRAY + I18n.format("mnga.brew.slot.catalyst.desc4"));
			tip.add(EnumChatFormatting.AQUA + I18n.format("mnga.brew.slot.catalyst.desc2"));
			break;
		case TileEntityIndustrialBrewer.SLOT_BOTTLE_IN:
			tip.add(EnumChatFormatting.WHITE + I18n.format("mnga.brew.slot.bottle_in.title"));
			tip.add(EnumChatFormatting.GRAY + I18n.format("mnga.brew.slot.bottle_in.desc"));
			break;
		case TileEntityIndustrialBrewer.SLOT_BOTTLE_OUT:
			tip.add(EnumChatFormatting.LIGHT_PURPLE + I18n.format("mnga.brew.slot.bottle_out.title"));
			tip.add(EnumChatFormatting.GRAY + I18n.format("mnga.brew.slot.bottle_out.desc"));
			break;
		case TileEntityIndustrialBrewer.SLOT_BYPRODUCT:
			tip.add(EnumChatFormatting.YELLOW + I18n.format("mnga.brew.slot.byproduct.title"));
			tip.add(EnumChatFormatting.GRAY + I18n.format("mnga.brew.slot.byproduct.desc"));
			break;
		default:
			break;
		}
		return tip;
	}

	private List<String> buildDialTooltip(int dialIdx) {
		List<String> tip = new ArrayList<String>();
		int cur = getEffectiveDial(dialIdx);

		if(dialIdx == 0) {
			tip.add(EnumChatFormatting.GOLD + I18n.format("mnga.brew.dial.route"));
			String[] names = new String[] {
				I18n.format("mnga.brew.route.craft") + " (65~85°C)",
				I18n.format("mnga.brew.route.distill") + " (95~125°C)",
				I18n.format("mnga.brew.route.pharma") + " (80~105°C)",
				I18n.format("mnga.brew.route.nuclear") + " (110~150°C)"
			};
			for(int k = 0; k < 4; k++) {
				tip.add((k == cur ? EnumChatFormatting.GREEN + "▶ " : EnumChatFormatting.DARK_GRAY + "  ") + names[k]);
			}
		} else if(dialIdx == 1) {
			tip.add(EnumChatFormatting.GOLD + I18n.format("mnga.brew.dial.temp"));
			double[] win = BrewEngine.getRouteTempWindow(getEffectiveDial(0));
			String[] tags = new String[] {
				"75°C · " + I18n.format("mnga.brew.dial.temp.0"),
				"92°C · " + I18n.format("mnga.brew.dial.temp.1"),
				"112°C · " + I18n.format("mnga.brew.dial.temp.2"),
				"135°C · " + I18n.format("mnga.brew.dial.temp.3")
			};
			for(int k = 0; k < 4; k++) {
				double t = TileEntityIndustrialBrewer.TEMP_TIERS[k];
				boolean opt = (t >= win[0] && t <= win[1]);
				EnumChatFormatting c = (k == cur)
						? (t >= win[2] ? EnumChatFormatting.RED : (opt ? EnumChatFormatting.GREEN : EnumChatFormatting.YELLOW))
						: EnumChatFormatting.DARK_GRAY;
				tip.add(c + (k == cur ? "▶ " : "  ") + tags[k] + (opt ? EnumChatFormatting.AQUA + " ★" : ""));
			}
			tip.add(EnumChatFormatting.GRAY + I18n.format("mnga.brew.dial.temp.live",
					String.format(Locale.ROOT, "%.1f", te.currentTempC)));
		} else {
			tip.add(EnumChatFormatting.GOLD + I18n.format("mnga.brew.dial.aging"));
			String[] names = new String[] {
				I18n.format("mnga.brew.dial.aging.0"),
				I18n.format("mnga.brew.dial.aging.1"),
				I18n.format("mnga.brew.dial.aging.2"),
				I18n.format("mnga.brew.dial.aging.3")
			};
			for(int k = 0; k < 4; k++) {
				tip.add((k == cur ? EnumChatFormatting.AQUA + "▶ " : EnumChatFormatting.DARK_GRAY + "  ") + names[k]);
			}
		}

		tip.add(EnumChatFormatting.GRAY + I18n.format("mnga.brew.dial.click_hint"));
		return tip;
	}

	@Override
	protected void mouseClicked(int mx, int my, int button) {
		if(button == 0 || button == 1) {
			int rx = mx - guiLeft;
			int ry = my - guiTop;
			for(int i = 0; i < 3; i++) {
				if(rx >= DIAL_X[i] && rx < DIAL_X[i] + DIAL_SIZE && ry >= DIAL_Y && ry < DIAL_Y + DIAL_SIZE) {
					int cur = getEffectiveDial(i);
					int next = (button == 0) ? ((cur + 1) & 3) : ((cur + 3) & 3);
					pendingDial[i] = next;
					pendingUntil[i] = System.currentTimeMillis() + 600L;
					this.mc.getSoundHandler().playSound(net.minecraft.client.audio.PositionedSoundRecord.func_147674_a(
							new ResourceLocation("gui.button.press"), 1.0F));
					ModNetwork.NETWORK.sendToServer(new BrewerControlPacket(te.xCoord, te.yCoord, te.zCoord, i, next));
					return;
				}
			}
		}
		super.mouseClicked(mx, my, button);
	}
}
