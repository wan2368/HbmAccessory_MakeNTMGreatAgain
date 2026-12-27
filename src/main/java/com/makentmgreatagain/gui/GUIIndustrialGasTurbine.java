package com.makentmgreatagain.gui;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import org.lwjgl.input.Mouse;
import org.lwjgl.opengl.GL11;

import com.hbm.util.BobMathUtil;
import com.makentmgreatagain.MakeNTMGreatAgain;
import com.makentmgreatagain.container.ContainerIndustrialGasTurbine;
import com.makentmgreatagain.init.ModNetwork;
import com.makentmgreatagain.packet.TurbineControlPacket;
import com.makentmgreatagain.tileentity.TileEntityIndustrialGasTurbine;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.Tessellator;
import net.minecraft.client.resources.I18n;
import net.minecraft.entity.player.InventoryPlayer;
import net.minecraft.util.EnumChatFormatting;
import net.minecraft.util.ResourceLocation;

/**
 * 工业燃气轮机 GUI（底图 {@code gui/gui_industrial_gas_turbine.png}，尺寸 320×256，主界面有效区 254×196）。
 *
 * <ul>
 *   <li>左上三联大号 6×13 数码管：排气量(XXXX.X, 最大9999)、排气温度(XXX.X C°, 20~800°C)、轴系转速(XXXX.X, 最大3000 r/min)；</li>
 *   <li>左二润滑罐(67,15,16×52)与识别码(67,69)；中左桶槽(101,15)/(101,51)、燃料罐(119,15,16×52)与识别码(119,69)；</li>
 *   <li>中间控制板：三态圆钮(163,24,18×18)、节流滑块轨(153..186,58)、双芯片升级槽(152,70)/(176,70)；</li>
 *   <li>左下启动蓄电条(8,111,16×59，仅输入，上限 500M HE)与电池输入槽(8,172)；</li>
 *   <li>右上功率函数图(206,13,43×36，绿=发电/黄=电网输出)、小号 5×11 百分比屏(208,57)、AUTO 按钮(213,73,29×13)；</li>
 *   <li>右下三联示波器(220,102/119/136,26×10)：净输出电力、燃料消耗量、润滑油消耗量。</li>
 * </ul>
 */
public class GUIIndustrialGasTurbine extends com.hbm.inventory.gui.GuiInfoContainer {

	private static final ResourceLocation TEXTURE = new ResourceLocation(
			MakeNTMGreatAgain.MODID, "textures/gui/gui_industrial_gas_turbine.png");

	private static final int TEX_W = 320;
	private static final int TEX_H = 256;
	private static final int W = 254;
	private static final int H = 196;

	// 大号 6×13 绿色 7 段数码管（左上三表）
	private static final int BIG_DIGIT_V = 207;
	private static final int BIG_DIGIT_W = 6;
	private static final int BIG_DIGIT_H = 13;
	private static final int BIG_DOT_U = 67;
	private static final int BIG_DOT_V = 219;

	// 小号 5×11 绿色 7 段数码管（右上百分比屏）
	private static final int SMALL_DIGIT_V = 196;
	private static final int SMALL_DIGIT_W = 5;
	private static final int SMALL_DIGIT_H = 11;
	private static final int SMALL_DOT_U = 56;
	private static final int SMALL_DOT_V = 206;

	private static final int[] BIG_5_X = new int[] {7, 16, 25, 34, 43};
	private static final int[] BIG_4_X = new int[] {7, 16, 25, 34};
	private static final int[] SMALL_4_X = new int[] {209, 216, 223, 231};

	private static final long SLIDER_SEND_INTERVAL_MS = 50L;
	private static final long PREDICT_LOCK_MS = 600L;

	private TileEntityIndustrialGasTurbine te;
	private boolean dragging;
	/** 点击 AUTO 或拖动滑块后的短暂客户端预测锁，防止等待服务端回包期间按钮跳闪或滑块回弹 */
	private Boolean pendingAutoState;
	private Boolean pendingAutoStopState;
	private long pendingAutoUntilMs;
	private Integer pendingThrottle;
	private long pendingThrottleUntilMs;
	private int lastSentThrottle = -1;
	private long lastSliderSendMs;

	public GUIIndustrialGasTurbine(InventoryPlayer invPlayer, TileEntityIndustrialGasTurbine te) {
		super(new ContainerIndustrialGasTurbine(invPlayer, te));
		this.te = te;
		this.xSize = W;
		this.ySize = H;
	}

	private boolean getEffectiveAutoState() {
		if(pendingAutoState != null) {
			if(te.autoThrottle == pendingAutoState.booleanValue() || System.currentTimeMillis() > pendingAutoUntilMs) {
				pendingAutoState = null;
			} else {
				return pendingAutoState.booleanValue();
			}
		}
		return te.autoThrottle;
	}

	private boolean getEffectiveAutoStopState() {
		if(pendingAutoStopState != null) {
			if(te.getAutoStopWhenFull() == pendingAutoStopState.booleanValue() || System.currentTimeMillis() > pendingAutoUntilMs) {
				pendingAutoStopState = null;
			} else {
				return pendingAutoStopState.booleanValue();
			}
		}
		return te.getAutoStopWhenFull();
	}

	private int getEffectiveThrottle() {
		if(pendingThrottle != null) {
			if(!dragging && (te.throttle == pendingThrottle.intValue() || System.currentTimeMillis() > pendingThrottleUntilMs)) {
				pendingThrottle = null;
			} else {
				return pendingThrottle.intValue();
			}
		}
		return te.throttle;
	}

	/** 按 320×256 实际纹理尺寸绘制子矩形（避免原版默认 256×256 UV 错位）。 */
	private void drawRect320(int x, int y, int u, int v, int w, int h) {
		float uScale = 1.0F / (float) TEX_W;
		float vScale = 1.0F / (float) TEX_H;
		Tessellator tess = Tessellator.instance;
		tess.startDrawingQuads();
		tess.addVertexWithUV(x, y + h, this.zLevel, u * uScale, (v + h) * vScale);
		tess.addVertexWithUV(x + w, y + h, this.zLevel, (u + w) * uScale, (v + h) * vScale);
		tess.addVertexWithUV(x + w, y, this.zLevel, (u + w) * uScale, v * vScale);
		tess.addVertexWithUV(x, y, this.zLevel, u * uScale, v * vScale);
		tess.draw();
	}

	/** 绘制大号 6×13 数码管数值（4 位整数 + 1 位小数，如 XXXX.X）。 */
	private void drawBig4p1(double value, int y, int dotX, int dotY) {
		double clamped = Math.max(0.0D, Math.min(9999.9D, value));
		int tenths = (int) Math.round(clamped * 10.0D);
		int intPart = tenths / 10;
		int frac = tenths % 10;

		int d0 = (intPart / 1000) % 10;
		int d1 = (intPart / 100) % 10;
		int d2 = (intPart / 10) % 10;
		int d3 = intPart % 10;

		if(intPart >= 1000) drawRect320(guiLeft + BIG_5_X[0], guiTop + y, d0 * BIG_DIGIT_W, BIG_DIGIT_V, BIG_DIGIT_W, BIG_DIGIT_H);
		if(intPart >= 100)  drawRect320(guiLeft + BIG_5_X[1], guiTop + y, d1 * BIG_DIGIT_W, BIG_DIGIT_V, BIG_DIGIT_W, BIG_DIGIT_H);
		if(intPart >= 10)   drawRect320(guiLeft + BIG_5_X[2], guiTop + y, d2 * BIG_DIGIT_W, BIG_DIGIT_V, BIG_DIGIT_W, BIG_DIGIT_H);
		drawRect320(guiLeft + BIG_5_X[3], guiTop + y, d3 * BIG_DIGIT_W, BIG_DIGIT_V, BIG_DIGIT_W, BIG_DIGIT_H);
		drawRect320(guiLeft + BIG_5_X[4], guiTop + y, frac * BIG_DIGIT_W, BIG_DIGIT_V, BIG_DIGIT_W, BIG_DIGIT_H);
		drawRect320(guiLeft + dotX, guiTop + dotY, BIG_DOT_U, BIG_DOT_V, 1, 1);
	}

	/** 绘制大号 6×13 数码管数值（3 位整数 + 1 位小数，如 XXX.X）。 */
	private void drawBig3p1(double value, int y, int dotX, int dotY) {
		double clamped = Math.max(0.0D, Math.min(999.9D, value));
		int tenths = (int) Math.round(clamped * 10.0D);
		int intPart = tenths / 10;
		int frac = tenths % 10;

		int d0 = (intPart / 100) % 10;
		int d1 = (intPart / 10) % 10;
		int d2 = intPart % 10;

		if(intPart >= 100) drawRect320(guiLeft + BIG_4_X[0], guiTop + y, d0 * BIG_DIGIT_W, BIG_DIGIT_V, BIG_DIGIT_W, BIG_DIGIT_H);
		if(intPart >= 10)  drawRect320(guiLeft + BIG_4_X[1], guiTop + y, d1 * BIG_DIGIT_W, BIG_DIGIT_V, BIG_DIGIT_W, BIG_DIGIT_H);
		drawRect320(guiLeft + BIG_4_X[2], guiTop + y, d2 * BIG_DIGIT_W, BIG_DIGIT_V, BIG_DIGIT_W, BIG_DIGIT_H);
		drawRect320(guiLeft + BIG_4_X[3], guiTop + y, frac * BIG_DIGIT_W, BIG_DIGIT_V, BIG_DIGIT_W, BIG_DIGIT_H);
		drawRect320(guiLeft + dotX, guiTop + dotY, BIG_DOT_U, BIG_DOT_V, 1, 1);
	}

	/** 绘制小号 5×11 百分比数码管（3 位整数 + 1 位小数，如 100.0%）。 */
	private void drawSmallPct(double pct) {
		double clamped = Math.max(0.0D, Math.min(999.9D, pct));
		int tenths = (int) Math.round(clamped * 10.0D);
		int intPart = tenths / 10;
		int frac = tenths % 10;

		int d0 = (intPart / 100) % 10;
		int d1 = (intPart / 10) % 10;
		int d2 = intPart % 10;

		if(intPart >= 100) drawRect320(guiLeft + SMALL_4_X[0], guiTop + 58, d0 * SMALL_DIGIT_W, SMALL_DIGIT_V, SMALL_DIGIT_W, SMALL_DIGIT_H);
		if(intPart >= 10)  drawRect320(guiLeft + SMALL_4_X[1], guiTop + 58, d1 * SMALL_DIGIT_W, SMALL_DIGIT_V, SMALL_DIGIT_W, SMALL_DIGIT_H);
		drawRect320(guiLeft + SMALL_4_X[2], guiTop + 58, d2 * SMALL_DIGIT_W, SMALL_DIGIT_V, SMALL_DIGIT_W, SMALL_DIGIT_H);
		drawRect320(guiLeft + SMALL_4_X[3], guiTop + 58, frac * SMALL_DIGIT_W, SMALL_DIGIT_V, SMALL_DIGIT_W, SMALL_DIGIT_H);
		drawRect320(guiLeft + 229, guiTop + 68, SMALL_DOT_U, SMALL_DOT_V, 1, 1);
	}

	private double getDisplayedPercent() {
		if(te.preheat < TileEntityIndustrialGasTurbine.MAX_PREHEAT) {
			return te.getPreheatRatio() * 100.0D;
		}
		long rated = te.getRatedMaxProduction();
		if(rated > 0L) {
			return Math.min(100.0D, te.lastProduction * 100.0D / (double) rated);
		}
		return (double) getEffectiveThrottle();
	}

	@Override
	protected void drawGuiContainerBackgroundLayer(float interp, int mouseX, int mouseY) {

		GL11.glColor4f(1F, 1F, 1F, 1F);
		Minecraft.getMinecraft().getTextureManager().bindTexture(TEXTURE);
		drawRect320(guiLeft, guiTop, 0, 0, W, H);

		// 双液柱（润滑罐 67,15 / 燃料罐 119,15，高 52px，自底向上）
		te.tanks[0].renderTank(guiLeft + 67, guiTop + 15 + 52, this.zLevel, 16, 52);
		te.tanks[1].renderTank(guiLeft + 119, guiTop + 15 + 52, this.zLevel, 16, 52);

		Minecraft.getMinecraft().getTextureManager().bindTexture(TEXTURE);
		GL11.glColor4f(1F, 1F, 1F, 1F);

		// 左下启动蓄电条（仅输入，最大 500M HE，高 59px，自底向上）
		if(te.power > 0L) {
			int h = (int) (te.power * 59L / TileEntityIndustrialGasTurbine.MAX_POWER);
			if(h > 59) h = 59;
			if(h > 0) drawRect320(guiLeft + 8, guiTop + 111 + 59 - h, 254, 59 - h, 16, h);
		}

		// 三态圆形电源按钮 (163, 24, 18×18)：满预热运行=绿(270,0)，预热或泄压中=橙(270,18)，关闭=底图红(270,36)
		if(te.depressurizing) {
			drawRect320(guiLeft + 163, guiTop + 24, 270, 18, 18, 18);
		} else if(te.running) {
			int btnV = te.preheat >= TileEntityIndustrialGasTurbine.MAX_PREHEAT ? 0 : 18;
			drawRect320(guiLeft + 163, guiTop + 24, 270, btnV, 18, 18);
		}

		// 节流滑块 (4×8，轨区 x=153..186, y=58)
		int effThrottle = getEffectiveThrottle();
		int knobX = 153 + (int) Math.round(effThrottle * 33.0D / (double) TileEntityIndustrialGasTurbine.MAX_THROTTLE);
		drawRect320(guiLeft + knobX, guiTop + 58, 254, 59, 4, 8);

		// AUTO 按钮 (213, 73, 29×13)：开启=亮红(254,67)，关闭=底图暗红(254,80)
		if(getEffectiveAutoState()) {
			drawRect320(guiLeft + 213, guiTop + 73, 254, 67, 29, 13);
		}

		// 左上三联大号 6×13 数码管：1 可供排气量 kg/s / 2 供气温度 C° / 3 轴系转速 r/min
		drawBig4p1(te.getExhaustMassFlowKgS(), 9, 41, 21);
		drawBig3p1(te.getExhaustTempC(), 41, 32, 53);
		drawBig4p1(te.getShaftRpm(), 73, 41, 85);

		// 右上小号 5×11 百分比数码管
		drawSmallPct(getDisplayedPercent());

		// 右上双曲线函数图像（绿=当前发电功率，黄=电网输出功率）与右下三联示波器
		drawPowerGraph();
		drawOscilloscopeLong(220, 102, 26, 10, te.netPowerHistory, 1000.0D, 0x33FF55);
		drawOscilloscopeFloat(220, 119, 26, 10, te.fuelHistory, 10.0D, 0xFFB833);
		drawOscilloscopeFloat(220, 136, 26, 10, te.lubeHistory, 0.2D, 0x33EECC);
	}

	/** 右上 43×36 函数图像：红线=当前流量目标功率，黄线=电网输出功率，绿线=当前发电功率。 */
	private void drawPowerGraph() {
		int x0 = guiLeft + 206;
		int yTop = guiTop + 14;
		int h = 34;

		long maxGen = 0L;
		long maxTarget = 0L;
		long maxGrid = 0L;
		for(int i = 0; i < TileEntityIndustrialGasTurbine.GRAPH_HISTORY_LEN; i++) {
			if(te.genHistory[i] > maxGen) maxGen = te.genHistory[i];
			if(te.targetHistory[i] > maxTarget) maxTarget = te.targetHistory[i];
			if(te.gridHistory[i] > maxGrid) maxGrid = te.gridHistory[i];
		}

		long rated = te.getRatedMaxProduction();
		long maxLocal = Math.max(maxGen, maxTarget);
		double baseScale = Math.max(1000.0D, Math.max(maxLocal * 1.15D, rated > 0L ? rated * 0.25D : 1000.0D));
		double gridCap = rated > 0L ? Math.max(baseScale, rated * 1.35D) : Math.max(baseScale, maxGrid * 1.15D);
		double scaleMax = Math.max(baseScale, Math.min(maxGrid * 1.15D, gridCap));

		// 先绘红线（当前流量目标功率）、再绘黄线（电网输出功率）、最后绘绿线（当前实际发电功率）
		drawLineStripLong(x0, yTop, h, te.targetHistory, scaleMax, 0xFF4444, 1.1F);
		drawLineStripLong(x0, yTop, h, te.gridHistory, scaleMax, 0xFFE033, 1.25F);
		drawLineStripLong(x0, yTop, h, te.genHistory, scaleMax, 0x33FF55, 1.5F);
	}

	private void drawOscilloscopeLong(int relX, int relY, int w, int h, long[] data, double minScale, int color) {
		long peak = 0L;
		for(int i = 0; i < data.length; i++) {
			if(data[i] > peak) peak = data[i];
		}
		double scaleMax = Math.max(minScale, peak * 1.55D);
		drawLineStripLong(guiLeft + relX, guiTop + relY + 1, h - 2, data, scaleMax, color, 1.2F);
	}

	private void drawOscilloscopeFloat(int relX, int relY, int w, int h, float[] data, double minScale, int color) {
		double peak = 0D;
		for(int i = 0; i < data.length; i++) {
			if(data[i] > peak) peak = data[i];
		}
		double scaleMax = Math.max(minScale, peak * 1.55D);

		GL11.glPushMatrix();
		GL11.glDisable(GL11.GL_TEXTURE_2D);
		GL11.glDisable(GL11.GL_LIGHTING);
		GL11.glEnable(GL11.GL_BLEND);
		GL11.glLineWidth(1.2F);

		float r = ((color >> 16) & 0xFF) / 255.0F;
		float g = ((color >> 8) & 0xFF) / 255.0F;
		float b = (color & 0xFF) / 255.0F;
		GL11.glColor4f(r, g, b, 1.0F);

		int x0 = guiLeft + relX;
		int yTop = guiTop + relY + 1;
		int drawH = h - 2;
		double yBottom = yTop + drawH;

		GL11.glBegin(GL11.GL_LINE_STRIP);
		for(int i = 0; i < data.length; i++) {
			double norm = Math.max(0.0D, Math.min(1.0D, data[i] / scaleMax));
			GL11.glVertex3d(x0 + i + 0.5D, yBottom - norm * drawH, this.zLevel + 1.0D);
		}
		GL11.glEnd();

		GL11.glColor4f(1F, 1F, 1F, 1F);
		GL11.glEnable(GL11.GL_TEXTURE_2D);
		GL11.glPopMatrix();
	}

	private void drawLineStripLong(int x0, int yTop, int drawH, long[] data, double scaleMax, int color, float lineWidth) {
		GL11.glPushMatrix();
		GL11.glDisable(GL11.GL_TEXTURE_2D);
		GL11.glDisable(GL11.GL_LIGHTING);
		GL11.glEnable(GL11.GL_BLEND);
		GL11.glLineWidth(lineWidth);

		float r = ((color >> 16) & 0xFF) / 255.0F;
		float g = ((color >> 8) & 0xFF) / 255.0F;
		float b = (color & 0xFF) / 255.0F;
		GL11.glColor4f(r, g, b, 1.0F);

		double yBottom = yTop + drawH;
		GL11.glBegin(GL11.GL_LINE_STRIP);
		for(int i = 0; i < data.length; i++) {
			double norm = Math.max(0.0D, Math.min(1.0D, (double) data[i] / scaleMax));
			GL11.glVertex3d(x0 + i + 0.5D, yBottom - norm * drawH, this.zLevel + 1.0D);
		}
		GL11.glEnd();

		GL11.glColor4f(1F, 1F, 1F, 1F);
		GL11.glEnable(GL11.GL_TEXTURE_2D);
		GL11.glPopMatrix();
	}

	/**
	 * 带最小宽度下限的悬停提示框绘制：避免实时跳动的数值（如 174.0k / 10.56M）导致提示框宽度逐帧反复抖动，
	 * 同时若某行文本超出下限仍会正常撑宽。
	 */
	private void drawFixedHoveringText(List<String> textLines, int x, int y, int minWidthPx) {
		if(textLines == null || textLines.isEmpty()) return;

		GL11.glDisable(org.lwjgl.opengl.GL12.GL_RESCALE_NORMAL);
		net.minecraft.client.renderer.RenderHelper.disableStandardItemLighting();
		GL11.glDisable(GL11.GL_LIGHTING);
		GL11.glDisable(GL11.GL_DEPTH_TEST);

		int k = Math.max(0, minWidthPx);
		for(int i = 0; i < textLines.size(); i++) {
			int w = this.fontRendererObj.getStringWidth(textLines.get(i));
			if(w > k) k = w;
		}

		int j2 = x + 12;
		int k2 = y - 12;
		int i1 = 8;
		if(textLines.size() > 1) {
			i1 += 2 + (textLines.size() - 1) * 10;
		}

		if(j2 + k > this.width) {
			j2 -= 28 + k;
		}
		if(k2 + i1 + 6 > this.height) {
			k2 = this.height - i1 - 6;
		}

		this.zLevel = 300.0F;
		itemRender.zLevel = 300.0F;
		int bg = -267386864;
		this.drawGradientRect(j2 - 3, k2 - 4, j2 + k + 3, k2 - 3, bg, bg);
		this.drawGradientRect(j2 - 3, k2 + i1 + 3, j2 + k + 3, k2 + i1 + 4, bg, bg);
		this.drawGradientRect(j2 - 3, k2 - 3, j2 + k + 3, k2 + i1 + 3, bg, bg);
		this.drawGradientRect(j2 - 4, k2 - 3, j2 - 3, k2 + i1 + 3, bg, bg);
		this.drawGradientRect(j2 + k + 3, k2 - 3, j2 + k + 4, k2 + i1 + 3, bg, bg);
		int borderTop = 1347420415;
		int borderBot = (borderTop & 16711422) >> 1 | borderTop & -16777216;
		this.drawGradientRect(j2 - 3, k2 - 3 + 1, j2 - 3 + 1, k2 + i1 + 3 - 1, borderTop, borderBot);
		this.drawGradientRect(j2 + k + 2, k2 - 3 + 1, j2 + k + 3, k2 + i1 + 3 - 1, borderTop, borderBot);
		this.drawGradientRect(j2 - 3, k2 - 3, j2 + k + 3, k2 - 3 + 1, borderTop, borderTop);
		this.drawGradientRect(j2 - 3, k2 + i1 + 2, j2 + k + 3, k2 + i1 + 3, borderBot, borderBot);

		for(int i = 0; i < textLines.size(); i++) {
			this.fontRendererObj.drawStringWithShadow(textLines.get(i), j2, k2, -1);
			if(i == 0) k2 += 2;
			k2 += 10;
		}

		this.zLevel = 0.0F;
		itemRender.zLevel = 0.0F;
		GL11.glEnable(GL11.GL_LIGHTING);
		GL11.glEnable(GL11.GL_DEPTH_TEST);
		net.minecraft.client.renderer.RenderHelper.enableStandardItemLighting();
		GL11.glEnable(org.lwjgl.opengl.GL12.GL_RESCALE_NORMAL);
	}

	@Override
	public void drawScreen(int mouseX, int mouseY, float interp) {
		if(dragging) {
			if(!Mouse.isButtonDown(0)) {
				finishDragging();
			} else {
				updateSlider(mouseX, false);
			}
		}

		super.drawScreen(mouseX, mouseY, interp);

		// 润滑罐 / 燃料罐 / 左下电力槽悬停信息（与常规机器一致，只显示总电力）
		te.tanks[0].renderTankInfo(this, mouseX, mouseY, guiLeft + 67, guiTop + 15, 16, 52);
		te.tanks[1].renderTankInfo(this, mouseX, mouseY, guiLeft + 119, guiTop + 15, 16, 52);
		this.drawElectricityInfo(this, mouseX, mouseY, guiLeft + 8, guiTop + 111, 16, 59, te.power, te.getMaxPower());

		int rx = mouseX - guiLeft;
		int ry = mouseY - guiTop;

		// 左上表 1：排气量与实时出口背压 (0..56, 0..28)
		if(rx >= 0 && rx < 57 && ry >= 0 && ry < 29) {
			List<String> tip = new ArrayList<String>();
			tip.add(I18n.format("mnga.turbine.meter.exhaust", String.format(Locale.ROOT, "%.1f", te.getExhaustMassFlowKgS())));
			if(te.liveOutletMassFlowKgS > 0.05D) {
				tip.add(EnumChatFormatting.GRAY + I18n.format("mnga.turbine.meter.actual_flow",
						String.format(Locale.ROOT, "%.1f", te.liveOutletMassFlowKgS)));
			}
			double ratedKPa = com.makentmgreatagain.config.GlobalConfig.hotGasTurbineRatedBackpressureKPa;
			double cutoffKPa = com.makentmgreatagain.config.GlobalConfig.hotGasTurbineCutoffBackpressureKPa;
			EnumChatFormatting bpClr = te.liveOutletBackpressureKPa >= cutoffKPa * 0.95D
					? EnumChatFormatting.RED
					: (te.liveOutletBackpressureKPa > ratedKPa ? EnumChatFormatting.YELLOW : EnumChatFormatting.AQUA);
			tip.add(bpClr + I18n.format("mnga.turbine.meter.backpressure",
					String.format(Locale.ROOT, "%+.3f", te.liveOutletBackpressureKPa)));
			if(te.exhaustBlockedTicks > 0) {
				int pct = Math.min(100, Math.round(te.exhaustBlockedTicks * 100.0F / TileEntityIndustrialGasTurbine.EXHAUST_BLOCK_TRIP_TICKS));
				tip.add(EnumChatFormatting.RED + I18n.format("mnga.turbine.meter.buildup", pct));
			} else if(te.exhaustBlockedTrip) {
				tip.add(EnumChatFormatting.RED + I18n.format("mnga.turbine.meter.blocked_trip"));
			}
			this.drawFixedHoveringText(tip, mouseX, mouseY, 136);
		}

		// 左上表 2：排气供气温度与机体温度 (0..56, 32..60)
		if(rx >= 0 && rx < 57 && ry >= 32 && ry < 61) {
			List<String> tip = new ArrayList<String>();
			tip.add(I18n.format("mnga.turbine.meter.temp", String.format(Locale.ROOT, "%.1f", te.getExhaustTempC())));
			tip.add(EnumChatFormatting.GRAY + I18n.format("mnga.turbine.meter.body_temp", String.format(Locale.ROOT, "%.1f", te.temperature)));
			this.drawFixedHoveringText(tip, mouseX, mouseY, 112);
		}

		// 左上表 3：轴系转速与扭矩 (0..56, 64..92)
		if(rx >= 0 && rx < 57 && ry >= 64 && ry < 93) {
			List<String> tip = new ArrayList<String>();
			tip.add(I18n.format("mnga.turbine.meter.rpm", String.format(Locale.ROOT, "%.1f", te.getShaftRpm())));
			double torque = te.getShaftTorqueKnM();
			if(torque > 0.05D) {
				tip.add(EnumChatFormatting.GRAY + I18n.format("mnga.turbine.meter.torque", String.format(Locale.ROOT, "%.1f", torque)));
			}
			this.drawFixedHoveringText(tip, mouseX, mouseY, 116);
		}

		// 中间圆形电源按钮 (160..183, 21..44)
		if(rx >= 160 && rx < 184 && ry >= 21 && ry < 45) {
			List<String> tip = new ArrayList<String>();
			if(te.depressurizing) {
				tip.add(EnumChatFormatting.GOLD + I18n.format("mnga.turbine.depressurizing"));
			} else if(te.running) {
				tip.add(I18n.format("mnga.turbine.off"));
			} else {
				tip.add(I18n.format("mnga.turbine.on"));
				if(te.preheat == 0 && te.power < TileEntityIndustrialGasTurbine.COLD_START_ENERGY_HE) {
					tip.add(EnumChatFormatting.RED + I18n.format("mnga.turbine.power.cold_start_insufficient"));
				} else if(!te.hasPreheatPower()) {
					tip.add(EnumChatFormatting.RED + I18n.format("mnga.turbine.power.insufficient"));
				}
				if(!te.hasValidLube()) {
					tip.add(EnumChatFormatting.RED + I18n.format("mnga.turbine.lube.insufficient"));
				}
			}
			this.drawHoveringText(tip, mouseX, mouseY, this.fontRendererObj);
		}

		// 节流滑阀区域 (151..191, 50..67)
		if(rx >= 151 && rx < 192 && ry >= 50 && ry < 67) {
			List<String> tip = new ArrayList<String>();
			int effThrottle = getEffectiveThrottle();
			double flow = effThrottle * (TileEntityIndustrialGasTurbine.BASE_MAX_FUEL_FLOW_MB / (double) TileEntityIndustrialGasTurbine.MAX_THROTTLE);
			tip.add(I18n.format("mnga.turbine.throttle", String.format(Locale.ROOT, "%.2f", flow)) + " (" + effThrottle + "%)");
			if(getEffectiveAutoState()) {
				tip.add(EnumChatFormatting.RED + I18n.format("mnga.turbine.auto.active_hint"));
			}
			this.drawFixedHoveringText(tip, mouseX, mouseY, 120);
		}

		// 右上函数图像 (206..248, 13..48)
		if(rx >= 205 && rx < 250 && ry >= 12 && ry < 50) {
			List<String> tip = new ArrayList<String>();
			tip.add(EnumChatFormatting.GREEN + I18n.format("mnga.turbine.graph.gen", BobMathUtil.getShortNumber(te.lastProduction)));
			tip.add(EnumChatFormatting.RED + I18n.format("mnga.turbine.graph.target", BobMathUtil.getShortNumber(te.lastTargetPower)));
			tip.add(EnumChatFormatting.YELLOW + I18n.format("mnga.turbine.graph.grid", BobMathUtil.getShortNumber(te.lastGridPower)));
			this.drawFixedHoveringText(tip, mouseX, mouseY, 152);
		}

		// 右上百分比数码屏 (208..246, 57..69)
		if(rx >= 206 && rx < 248 && ry >= 56 && ry < 71) {
			List<String> tip = new ArrayList<String>();
			int preheatPct = Math.round(te.preheat * 100F / TileEntityIndustrialGasTurbine.MAX_PREHEAT);
			String heatKey = te.depressurizing ? "mnga.turbine.depressurizing_pct" : "mnga.turbine.preheat";
			tip.add(I18n.format(heatKey, preheatPct));
			tip.add(I18n.format("mnga.turbine.meter.load", String.format(Locale.ROOT, "%.1f", getDisplayedPercent())));
			this.drawFixedHoveringText(tip, mouseX, mouseY, 100);
		}

		// 右上 AUTO 按钮 (213..241, 73..85)
		if(rx >= 213 && rx < 242 && ry >= 73 && ry < 86) {
			List<String> tip = new ArrayList<String>();
			boolean effAuto = getEffectiveAutoState();
			boolean effStop = getEffectiveAutoStopState();
			if(effAuto) {
				tip.add(I18n.format(effStop ? "mnga.turbine.auto.on.stop" : "mnga.turbine.auto.on.standby"));
			} else {
				tip.add(I18n.format("mnga.turbine.auto.off"));
			}
			double soc = te.getGridChargePercent();
			if(soc >= 0.0D) {
				tip.add(EnumChatFormatting.AQUA + I18n.format("mnga.turbine.auto.soc",
						String.format(Locale.ROOT, "%.2f", soc)));
			} else {
				tip.add(EnumChatFormatting.DARK_GRAY + I18n.format("mnga.turbine.auto.soc_none"));
			}
			tip.add(EnumChatFormatting.GRAY + I18n.format(
					(effAuto && effStop) ? "mnga.turbine.auto.shift.to_standby" : "mnga.turbine.auto.shift.to_stop"));
			if(te.fullChargeTicks > 0) {
				double remainSec = Math.max(0.0D, (300 - te.fullChargeTicks) / 20.0D);
				tip.add(EnumChatFormatting.GOLD + I18n.format("mnga.turbine.auto.fullstop.countdown",
						String.format(Locale.ROOT, "%.1f", remainSec)));
			}
			this.drawFixedHoveringText(tip, mouseX, mouseY, 160);
		}

		// 右下示波器 1：净输出电力 (220..245, 102..111)
		if(rx >= 219 && rx < 247 && ry >= 101 && ry < 113) {
			long netOut = te.getNetPowerOutput();
			String sign = netOut >= 0 ? "+" : "-";
			List<String> tip = new ArrayList<String>();
			tip.add(EnumChatFormatting.GREEN + I18n.format("mnga.turbine.scope.net_power", sign + BobMathUtil.getShortNumber(Math.abs(netOut))));
			if(te.lastPreheatDraw > 0L) {
				tip.add(EnumChatFormatting.RED + I18n.format("mnga.turbine.scope.preheat_draw", BobMathUtil.getShortNumber(te.lastPreheatDraw)));
			}
			this.drawFixedHoveringText(tip, mouseX, mouseY, 148);
		}

		// 右下示波器 2：燃料消耗量 (220..245, 119..128)
		if(rx >= 219 && rx < 247 && ry >= 118 && ry < 130) {
			List<String> tip = new ArrayList<String>(1);
			tip.add(I18n.format("mnga.turbine.scope.fuel", String.format(Locale.ROOT, "%.2f", te.lastConsumption)));
			this.drawFixedHoveringText(tip, mouseX, mouseY, 124);
		}

		// 右下示波器 3：润滑油消耗量 (220..245, 136..145)
		if(rx >= 219 && rx < 247 && ry >= 135 && ry < 147) {
			List<String> tip = new ArrayList<String>(1);
			tip.add(I18n.format("mnga.turbine.scope.lube", String.format(Locale.ROOT, "%.3f", te.lastLubeConsumption)));
			this.drawFixedHoveringText(tip, mouseX, mouseY, 132);
		}
	}

	@Override
	public void handleMouseInput() {
		super.handleMouseInput();
		int wheel = Mouse.getEventDWheel();
		if(wheel == 0) return;
		int mx = Mouse.getEventX() * this.width / this.mc.displayWidth;
		int my = this.height - Mouse.getEventY() * this.height / this.mc.displayHeight - 1;
		int rx = mx - guiLeft;
		int ry = my - guiTop;
		if(rx >= 151 && rx < 192 && ry >= 50 && ry < 67) {
			int step = isShiftKeyDown() ? 5 : 1;
			int cur = getEffectiveThrottle();
			int next = wheel > 0 ? cur + step : cur - step;
			applyClientThrottle(next, true);
		}
	}

	@Override
	protected void drawGuiContainerForegroundLayer(int mouseX, int mouseY) {
		this.fontRendererObj.drawString(I18n.format("container.inventory"), 42, 102, 4210752);
	}

	@Override
	protected void mouseClicked(int mx, int my, int button) {
		int rx = mx - guiLeft;
		int ry = my - guiTop;

		// 启停电源按钮
		if(button == 0 && rx >= 160 && rx < 184 && ry >= 21 && ry < 45) {
			if(te.depressurizing) return;
			this.mc.getSoundHandler().playSound(net.minecraft.client.audio.PositionedSoundRecord.func_147674_a(
					new ResourceLocation("hbm:block.leverLarge"), 1.0F));
			ModNetwork.NETWORK.sendToServer(new TurbineControlPacket(te.xCoord, te.yCoord, te.zCoord, 0, te.running ? 0 : 1));
			return;
		}

		// AUTO 按钮：默认左键切换不停机待机模式 / 关闭；Shift+左键切入或切换满电停机模式
		if(button == 0 && rx >= 213 && rx < 242 && ry >= 73 && ry < 86) {
			boolean curAuto = getEffectiveAutoState();
			boolean curStop = getEffectiveAutoStopState();
			boolean shift = isShiftKeyDown();
			int modeVal;
			if(shift) {
				boolean nextStop = !curAuto || !curStop;
				pendingAutoState = Boolean.TRUE;
				pendingAutoStopState = Boolean.valueOf(nextStop);
				pendingAutoUntilMs = System.currentTimeMillis() + PREDICT_LOCK_MS;
				modeVal = nextStop ? 2 : 1;
			} else {
				boolean nextAuto = !curAuto;
				pendingAutoState = Boolean.valueOf(nextAuto);
				pendingAutoStopState = Boolean.FALSE;
				pendingAutoUntilMs = System.currentTimeMillis() + PREDICT_LOCK_MS;
				modeVal = nextAuto ? 1 : 0;
			}
			pendingThrottle = null;
			lastSentThrottle = -1;
			this.mc.getSoundHandler().playSound(net.minecraft.client.audio.PositionedSoundRecord.func_147674_a(
					new ResourceLocation("gui.button.press"), 1.0F));
			ModNetwork.NETWORK.sendToServer(new TurbineControlPacket(te.xCoord, te.yCoord, te.zCoord, 2, modeVal));
			return;
		}

		// 节流滑阀拖动（热区与悬停提示区 151..192, 50..67 严格对齐）
		if(button == 0 && rx >= 151 && rx < 192 && ry >= 50 && ry < 67) {
			dragging = true;
			updateSlider(mx, true);
			return;
		}

		super.mouseClicked(mx, my, button);
	}

	@Override
	protected void mouseClickMove(int mx, int my, int button, long time) {
		if(dragging && button == 0) {
			updateSlider(mx, false);
			return;
		}
		super.mouseClickMove(mx, my, button, time);
	}

	@Override
	protected void mouseMovedOrUp(int mx, int my, int button) {
		super.mouseMovedOrUp(mx, my, button);
		if(dragging && (button == 0 || button == 1)) finishDragging();
	}

	@Override
	public void onGuiClosed() {
		finishDragging();
		super.onGuiClosed();
	}

	private void updateSlider(int mx, boolean forceSend) {
		int rx = mx - guiLeft;
		int knob = Math.max(153, Math.min(186, rx - 2));
		int pct = (int) Math.round((knob - 153) * (double) TileEntityIndustrialGasTurbine.MAX_THROTTLE / 33.0D);
		applyClientThrottle(pct, forceSend);
	}

	private void applyClientThrottle(int pct, boolean forceSend) {
		int clamped = Math.max(0, Math.min(TileEntityIndustrialGasTurbine.MAX_THROTTLE, pct));
		long now = System.currentTimeMillis();
		boolean changed = (pendingThrottle == null ? clamped != te.throttle : clamped != pendingThrottle.intValue());
		pendingThrottle = Integer.valueOf(clamped);
		pendingThrottleUntilMs = now + PREDICT_LOCK_MS;
		te.throttle = clamped;
		if(changed || forceSend || getEffectiveAutoState()) {
			sendThrottlePacket(clamped, forceSend);
		}
	}

	private void sendThrottlePacket(int pct, boolean force) {
		long now = System.currentTimeMillis();
		boolean needClearAuto = getEffectiveAutoState();
		if(!force && pct == lastSentThrottle && !needClearAuto) return;
		if(!force && (now - lastSliderSendMs) < SLIDER_SEND_INTERVAL_MS && !needClearAuto) return;
		pendingAutoState = Boolean.FALSE;
		pendingAutoStopState = Boolean.FALSE;
		pendingAutoUntilMs = now + PREDICT_LOCK_MS;
		lastSentThrottle = pct;
		lastSliderSendMs = now;
		ModNetwork.NETWORK.sendToServer(new TurbineControlPacket(te.xCoord, te.yCoord, te.zCoord, 1, pct));
	}

	private void finishDragging() {
		if(!dragging) return;
		dragging = false;
		if(pendingThrottle != null) {
			pendingThrottleUntilMs = System.currentTimeMillis() + PREDICT_LOCK_MS;
			if(pendingThrottle.intValue() != lastSentThrottle) {
				sendThrottlePacket(pendingThrottle.intValue(), true);
			}
		}
	}
}
