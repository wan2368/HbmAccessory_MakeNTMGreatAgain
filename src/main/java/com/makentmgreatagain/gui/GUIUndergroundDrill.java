package com.makentmgreatagain.gui;

import org.lwjgl.opengl.GL11;

import com.hbm.inventory.gui.GuiInfoContainer;
import com.hbm.util.i18n.I18nUtil;
import com.makentmgreatagain.MakeNTMGreatAgain;
import com.makentmgreatagain.container.ContainerUndergroundDrill;
import com.makentmgreatagain.tileentity.TileEntityUndergroundDrill;

import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.I18n;
import net.minecraft.entity.player.InventoryPlayer;
import net.minecraft.util.ResourceLocation;

/**
 * 地下开采钻界面（精准对齐 202×189 {@code gui_underground_drill.png}）：
 * <ul>
 *   <li>左侧暗面板：能量条 {@code (8, 18..51, 16×34)}、电池槽 {@code (8, 54)}、工作流体输入槽 {@code (26, 18..51, 16×34)}、流体识别码槽 {@code (26, 54)}；</li>
 *   <li>中栏状态屏：运行指示灯 {@code (68, 19, 14×14)}（0=绿滴正常, 1=红叉无矿/触底, 2=红滴缺电/罐满, 3=黄E缺工作流体）；</li>
 *   <li>右侧输出面板：主产物储罐 {@code (94, 18..70)}（左）、副产物储罐 {@code (130, 18..70)}（右）、容器卸料槽与双升级槽。</li>
 * </ul>
 */
public class GUIUndergroundDrill extends GuiInfoContainer {

	private static final ResourceLocation texture = new ResourceLocation(
			MakeNTMGreatAgain.MODID, "textures/gui/gui_underground_drill.png");
	private final TileEntityUndergroundDrill drill;

	public GUIUndergroundDrill(InventoryPlayer invPlayer, TileEntityUndergroundDrill te) {
		super(new ContainerUndergroundDrill(invPlayer, te));
		this.drill = te;

		this.xSize = 202;
		this.ySize = 189;
	}

	@Override
	public void drawScreen(int mouseX, int mouseY, float f) {
		super.drawScreen(mouseX, mouseY, f);

		// 右侧输出槽：左 = 1（可燃冰混合物，主产物），右 = 0（水）
		drill.tanks[1].renderTankInfo(this, mouseX, mouseY, guiLeft + 94, guiTop + 18, 16, 52);
		drill.tanks[0].renderTankInfo(this, mouseX, mouseY, guiLeft + 130, guiTop + 18, 16, 52);

		// 左侧输入储罐 2（工作流体：16×34，位于识别码槽正上方）
		if(drill.tanks.length >= 3) {
			drill.tanks[2].renderTankInfo(this, mouseX, mouseY, guiLeft + 26, guiTop + 18, 16, 34);
		}

		String[] upgradeText = new String[5];
		upgradeText[0] = I18nUtil.resolveKey("desc.gui.upgrade");
		upgradeText[1] = I18nUtil.resolveKey("desc.gui.upgrade.speed");
		upgradeText[2] = I18nUtil.resolveKey("desc.gui.upgrade.power");
		upgradeText[3] = I18nUtil.resolveKey("desc.gui.upgrade.afterburner");
		upgradeText[4] = I18nUtil.resolveKey("desc.gui.upgrade.overdrive");
		this.drawCustomInfoStat(mouseX, mouseY, guiLeft + 178, guiTop + 17, 8, 8, mouseX, mouseY, upgradeText);

		this.drawElectricityInfo(this, mouseX, mouseY, guiLeft + 8, guiTop + 18, 16, 34, drill.power, drill.getMaxPower());
	}

	@Override
	protected void drawGuiContainerForegroundLayer(int i, int j) {
		String name = this.drill.hasCustomInventoryName() ? this.drill.getInventoryName() : I18n.format(this.drill.getInventoryName());

		this.fontRendererObj.drawString(name, 145 - this.fontRendererObj.getStringWidth(name) / 2, 8, 4210752);
		this.fontRendererObj.drawString(I18n.format("container.inventory"), 21, 97, 4210752);
	}

	@Override
	protected void drawGuiContainerBackgroundLayer(float partialTicks, int mouseX, int mouseY) {
		GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
		Minecraft.getMinecraft().getTextureManager().bindTexture(texture);
		drawTexturedModalRect(guiLeft, guiTop, 0, 0, xSize, ySize);

		// 左侧能量条（16×34，位于 y=18..51，精灵位于贴图 x=202, y=0..33）
		int powerBar = (int) (drill.getPower() * 34 / drill.getMaxPower());
		if(powerBar > 0) {
			drawTexturedModalRect(guiLeft + 8, guiTop + 52 - powerBar, 202, 34 - powerBar, 16, powerBar);
		}

		// 中栏状态灯（14×14，精灵位于贴图 y=35，x=202/216/230 依次对应 1=红叉, 2=红滴, 3=黄E）
		int k = drill.indicator;
		if(k >= 1 && k <= 3) {
			drawTexturedModalRect(guiLeft + 68, guiTop + 19, 202 + (k - 1) * 14, 35, 14, 14);
		}

		// 右侧输出储罐：左 = 主产物 (94, 18..70)，右 = 副产物 (130, 18..70)
		drill.tanks[1].renderTank(guiLeft + 94, guiTop + 70, this.zLevel, 16, 52);
		drill.tanks[0].renderTank(guiLeft + 130, guiTop + 70, this.zLevel, 16, 52);

		// 左侧输入储罐：工作流体 (26, 18..51，高 34，底边对齐 y=52，下方为识别码槽)
		if(drill.tanks.length >= 3) {
			drill.tanks[2].renderTank(guiLeft + 26, guiTop + 52, this.zLevel, 16, 34);
		}

		this.drawInfoPanel(guiLeft + 178, guiTop + 17, 8, 8, 8);
	}
}
