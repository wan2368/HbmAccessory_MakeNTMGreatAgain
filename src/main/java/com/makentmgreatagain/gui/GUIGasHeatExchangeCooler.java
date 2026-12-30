package com.makentmgreatagain.gui;

import org.lwjgl.opengl.GL11;

import com.hbm.inventory.gui.GuiInfoContainer;
import com.makentmgreatagain.MakeNTMGreatAgain;
import com.makentmgreatagain.container.ContainerGasHeatExchangeCooler;
import com.makentmgreatagain.tileentity.TileEntityGasHeatExchangeCooler;

import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.I18n;
import net.minecraft.entity.player.InventoryPlayer;
import net.minecraft.util.ResourceLocation;

/**
 * 气体吸收冷却塔 GUI（gui_gas_heat_exchange_cooler.png，176×183）：
 * 左罐 (16,15,16×52) + 左槽 (36,32) → 热交换火焰动画 (54,27,31×19) → 右槽 (88,32) + 右罐 (108,15,16×52)，
 * 右侧电力条 (150,7,16×45) + 电池槽 (150,54)。
 */
public class GUIGasHeatExchangeCooler extends GuiInfoContainer {

	private static final ResourceLocation TEXTURE = new ResourceLocation(
			MakeNTMGreatAgain.MODID, "textures/gui/gui_gas_heat_exchange_cooler.png");

	private final TileEntityGasHeatExchangeCooler cooler;

	public GUIGasHeatExchangeCooler(InventoryPlayer invPlayer, TileEntityGasHeatExchangeCooler te) {
		super(new ContainerGasHeatExchangeCooler(invPlayer, te));
		this.cooler = te;
		this.xSize = 176;
		this.ySize = 183;
	}

	@Override
	protected void drawGuiContainerBackgroundLayer(float interp, int mouseX, int mouseY) {
		GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
		Minecraft.getMinecraft().getTextureManager().bindTexture(TEXTURE);
		this.drawTexturedModalRect(guiLeft, guiTop, 0, 0, xSize, ySize);

		// 电力条（16×45，自下而上绘制，切图源 176,0）
		int powerH = (int) ((cooler.power * 45L) / TileEntityGasHeatExchangeCooler.MAX_POWER);
		if(powerH > 0) {
			if(powerH > 45) powerH = 45;
			this.drawTexturedModalRect(guiLeft + 150, guiTop + 7 + (45 - powerH), 176, 45 - powerH, 16, powerH);
		}

		// 运行换热火焰箭头动画（31×19，切图源 192,0；客户端 60 FPS 平滑插值，暂停时原地定格）
		float smoothProg = cooler.getInterpolatedAnimProgress(interp);
		if(cooler.isOn || smoothProg > 0.05F) {
			int w = Math.round((smoothProg * 31.0F) / 100.0F);
			if(w <= 0 && smoothProg > 0.05F) w = 1;
			if(w > 31) w = 31;
			if(w > 0) {
				this.drawTexturedModalRect(guiLeft + 54, guiTop + 27, 192, 0, w, 19);
			}
		}

		// 左右流体储罐（底 Y = 15 + 52 = 67）
		cooler.tanks[0].renderTank(guiLeft + 16, guiTop + 67, this.zLevel, 16, 52);
		cooler.tanks[1].renderTank(guiLeft + 108, guiTop + 67, this.zLevel, 16, 52);
	}

	@Override
	public void drawScreen(int mouseX, int mouseY, float interp) {
		super.drawScreen(mouseX, mouseY, interp);

		cooler.tanks[0].renderTankInfo(this, mouseX, mouseY, guiLeft + 16, guiTop + 15, 16, 52);
		cooler.tanks[1].renderTankInfo(this, mouseX, mouseY, guiLeft + 108, guiTop + 15, 16, 52);
		this.drawElectricityInfo(this, mouseX, mouseY, guiLeft + 150, guiTop + 7, 16, 45,
				cooler.power, TileEntityGasHeatExchangeCooler.MAX_POWER);
	}

	@Override
	protected void drawGuiContainerForegroundLayer(int mouseX, int mouseY) {
		String name = I18n.format(this.cooler.getName());
		int titleX = (138 - this.fontRendererObj.getStringWidth(name)) / 2;
		this.fontRendererObj.drawString(name, titleX, 5, 0xE0E0E0);
		this.fontRendererObj.drawString(I18n.format("container.inventory"), 8, 90, 4210752);
	}
}
