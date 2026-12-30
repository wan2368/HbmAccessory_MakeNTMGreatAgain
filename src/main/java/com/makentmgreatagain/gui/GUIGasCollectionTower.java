package com.makentmgreatagain.gui;

import org.lwjgl.opengl.GL11;

import com.hbm.inventory.gui.GuiInfoContainer;
import com.makentmgreatagain.MakeNTMGreatAgain;
import com.makentmgreatagain.container.ContainerGasCollectionTower;
import com.makentmgreatagain.tileentity.TileEntityGasCollectionTower;

import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.I18n;
import net.minecraft.entity.player.InventoryPlayer;
import net.minecraft.util.ResourceLocation;

/**
 * 气体收集塔 GUI（gui_gas_collection_tower.png，176×189）：
 * 左罐 (11,18,16×52) + 左槽 (31,35) → 进度箭头 (52,39,34×9) → 右槽 (91,35) + 右罐 (111,18,16×52)，
 * 右侧电力条 (152,7,16×52) + 电池槽 (152,61)。
 */
public class GUIGasCollectionTower extends GuiInfoContainer {

	private static final ResourceLocation TEXTURE = new ResourceLocation(
			MakeNTMGreatAgain.MODID, "textures/gui/gui_gas_collection_tower.png");

	private final TileEntityGasCollectionTower tower;

	public GUIGasCollectionTower(InventoryPlayer invPlayer, TileEntityGasCollectionTower te) {
		super(new ContainerGasCollectionTower(invPlayer, te));
		this.tower = te;
		this.xSize = 176;
		this.ySize = 189;
	}

	@Override
	protected void drawGuiContainerBackgroundLayer(float interp, int mouseX, int mouseY) {
		GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
		Minecraft.getMinecraft().getTextureManager().bindTexture(TEXTURE);
		this.drawTexturedModalRect(guiLeft, guiTop, 0, 0, xSize, ySize);

		// 电力条（16×52，自下而上绘制，切图源 176,0）
		int powerH = (int) ((tower.power * 52L) / TileEntityGasCollectionTower.MAX_POWER);
		if(powerH > 0) {
			if(powerH > 52) powerH = 52;
			this.drawTexturedModalRect(guiLeft + 152, guiTop + 7 + (52 - powerH), 176, 52 - powerH, 16, powerH);
		}

		// 运行进度箭头动画（34×9，切图源 192,0；客户端 60 FPS 平滑插值，暂停时原地定格）
		float smoothRatio = tower.getInterpolatedProgressRatio(interp);
		if(tower.isOn || smoothRatio > 0.001F) {
			int w = Math.round(smoothRatio * 34.0F);
			if(w <= 0 && smoothRatio > 0.001F) w = 1;
			if(w > 34) w = 34;
			if(w > 0) {
				this.drawTexturedModalRect(guiLeft + 52, guiTop + 39, 192, 0, w, 9);
			}
		}

		// 左右流体储罐（底 Y = 18 + 52 = 70）
		tower.tanks[0].renderTank(guiLeft + 11, guiTop + 70, this.zLevel, 16, 52);
		tower.tanks[1].renderTank(guiLeft + 111, guiTop + 70, this.zLevel, 16, 52);
	}

	@Override
	public void drawScreen(int mouseX, int mouseY, float interp) {
		super.drawScreen(mouseX, mouseY, interp);

		tower.tanks[0].renderTankInfo(this, mouseX, mouseY, guiLeft + 11, guiTop + 18, 16, 52);
		tower.tanks[1].renderTankInfo(this, mouseX, mouseY, guiLeft + 111, guiTop + 18, 16, 52);
		this.drawElectricityInfo(this, mouseX, mouseY, guiLeft + 152, guiTop + 7, 16, 52,
				tower.power, TileEntityGasCollectionTower.MAX_POWER);
	}

	@Override
	protected void drawGuiContainerForegroundLayer(int mouseX, int mouseY) {
		String name = I18n.format(this.tower.getName());
		int titleX = (140 - this.fontRendererObj.getStringWidth(name)) / 2;
		this.fontRendererObj.drawString(name, titleX, 6, 0xE0E0E0);
		this.fontRendererObj.drawString(I18n.format("container.inventory"), 8, 96, 4210752);
	}
}
