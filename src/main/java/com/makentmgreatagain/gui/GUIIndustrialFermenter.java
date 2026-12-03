package com.makentmgreatagain.gui;

import java.util.ArrayList;
import java.util.List;

import org.lwjgl.opengl.GL11;

import com.hbm.inventory.gui.GuiInfoContainer;
import com.makentmgreatagain.MakeNTMGreatAgain;
import com.makentmgreatagain.container.ContainerIndustrialFermenter;
import com.makentmgreatagain.tileentity.TileEntityIndustrialFermenter;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.Tessellator;
import net.minecraft.client.resources.I18n;
import net.minecraft.entity.player.InventoryPlayer;
import net.minecraft.util.EnumChatFormatting;
import net.minecraft.util.ResourceLocation;

/**
 * 工业发酵器 GUI（1:1 像素对齐用户重绘的 gui_industrial_fermenter.png 320×256，实画 176×187）：
 * <ul>
 *   <li>左侧深灰供电栏：电力条 (8,18, 16×42，取自 U=176, V=0) + 电池槽 (8,62)；</li>
 *   <li>主腔室输入区：输入流体罐 (46,18, 16×42) + 流体识别码槽 (46,62) + 固体输入槽 (67,44)；</li>
 *   <li>上方螺旋冷凝管发酵进度动画：绘制于 (66,7, 95×35)，从图集 (192,0) 按进度自左向右平滑填充；</li>
 *   <li>底部双升级槽：(92,63) 与 (110,63)；</li>
 *   <li>主腔室输出区：2 格固体输出槽 (110,26 / 110,44) + 2 个输出流体罐 (131,18 主罐联动 3D 视窗 / 149,18 副罐)；</li>
 *   <li>下方标准居中 176px 玩家背包 (8,106) + 快捷栏 (8,164)。</li>
 * </ul>
 */
public class GUIIndustrialFermenter extends GuiInfoContainer {

	private static final ResourceLocation TEXTURE = new ResourceLocation(
			MakeNTMGreatAgain.MODID, "textures/gui/gui_industrial_fermenter.png");
	private static final double TEX_W = 320.0D;
	private static final double TEX_H = 256.0D;

	private static final int W = 176, H = 187;

	private static final int POWER_X = 8, POWER_Y = 18, POWER_W = 16, POWER_H = 42;
	private static final int POWER_U = 176, POWER_V = 0;

	private static final int IN_TANK_X = 46, IN_TANK_Y = 18, TANK_W = 16, TANK_H = 42;
	private static final int OUT_TANK1_X = 131, OUT_TANK1_Y = 18;
	private static final int OUT_TANK2_X = 149, OUT_TANK2_Y = 18;

	private static final int ANIM_X = 66, ANIM_Y = 7, ANIM_W = 95, ANIM_H = 35;
	private static final int ANIM_U = 192, ANIM_V = 0;

	private final TileEntityIndustrialFermenter te;

	public GUIIndustrialFermenter(InventoryPlayer invPlayer, TileEntityIndustrialFermenter te) {
		super(new ContainerIndustrialFermenter(invPlayer, te));
		this.te = te;
		this.xSize = W;
		this.ySize = H;
	}

	@Override
	public void drawScreen(int mouseX, int mouseY, float interp) {
		super.drawScreen(mouseX, mouseY, interp);

		// 电力条悬停提示
		this.drawElectricityInfo(this, mouseX, mouseY,
				guiLeft + POWER_X, guiTop + POWER_Y, POWER_W, POWER_H,
				te.getPower(), te.getMaxPower());

		// 3 个流体罐悬停提示（输入 / 主输出 / 副输出）
		te.tanks[0].renderTankInfo(this, mouseX, mouseY, guiLeft + IN_TANK_X, guiTop + IN_TANK_Y, TANK_W, TANK_H);
		te.tanks[1].renderTankInfo(this, mouseX, mouseY, guiLeft + OUT_TANK1_X, guiTop + OUT_TANK1_Y, TANK_W, TANK_H);
		te.tanks[2].renderTankInfo(this, mouseX, mouseY, guiLeft + OUT_TANK2_X, guiTop + OUT_TANK2_Y, TANK_W, TANK_H);
	}

	@Override
	protected void drawGuiContainerForegroundLayer(int mouseX, int mouseY) {
		String title = I18n.format(te.getName());
		this.fontRendererObj.drawString(title, 40, 6, 4210752);
		this.fontRendererObj.drawString(I18n.format("container.inventory"), 8, 95, 4210752);
	}

	@Override
	protected void drawGuiContainerBackgroundLayer(float interp, int mouseX, int mouseY) {
		GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
		Minecraft.getMinecraft().getTextureManager().bindTexture(TEXTURE);

		// 1. 面板底图（176×187）
		drawTex(guiLeft, guiTop, 0, 0, W, H);

		// 2. 左侧电力条（取自 U=176, V=0, 16×42）
		int p = te.getPowerScaled(POWER_H);
		if(p > 0) {
			drawTex(guiLeft + POWER_X, guiTop + POWER_Y + POWER_H - p,
					POWER_U, POWER_V + (POWER_H - p), POWER_W, p);
		}

		// 3. 螺旋冷凝管发酵进度动画（从 U=192, V=0 自左向右平滑覆盖至 66,7）
		if(te.progress > 0 && te.maxProgress > 0) {
			int pw = Math.min(ANIM_W, Math.round((float) te.progress * ANIM_W / (float) te.maxProgress));
			if(pw > 0) {
				GL11.glEnable(GL11.GL_BLEND);
				GL11.glBlendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA);
				drawTex(guiLeft + ANIM_X, guiTop + ANIM_Y, ANIM_U, ANIM_V, pw, ANIM_H);
				GL11.glDisable(GL11.GL_BLEND);
			}
		}

		// 4. 三个流体罐液柱（输入 / 主输出 / 副输出）
		te.tanks[0].renderTank(guiLeft + IN_TANK_X, guiTop + IN_TANK_Y + TANK_H, this.zLevel, TANK_W, TANK_H);
		te.tanks[1].renderTank(guiLeft + OUT_TANK1_X, guiTop + OUT_TANK1_Y + TANK_H, this.zLevel, TANK_W, TANK_H);
		te.tanks[2].renderTank(guiLeft + OUT_TANK2_X, guiTop + OUT_TANK2_Y + TANK_H, this.zLevel, TANK_W, TANK_H);
	}

	private boolean isInRect(int mx, int my, int rx, int ry, int rw, int rh) {
		int x = mx - guiLeft;
		int y = my - guiTop;
		return x >= rx && x < rx + rw && y >= ry && y < ry + rh;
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
}
