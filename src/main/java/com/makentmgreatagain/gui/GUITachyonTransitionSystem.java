package com.makentmgreatagain.gui;

import java.util.Locale;

import org.apache.commons.lang3.math.NumberUtils;
import org.lwjgl.input.Keyboard;
import org.lwjgl.opengl.GL11;

import com.hbm.inventory.gui.GuiInfoContainer;
import com.hbm.packet.PacketDispatcher;
import com.hbm.packet.toserver.NBTControlPacket;
import com.hbm.util.BobMathUtil;
import com.hbm.util.i18n.I18nUtil;
import com.makentmgreatagain.MakeNTMGreatAgain;
import com.makentmgreatagain.inventory.ContainerTachyonTransitionSystem;
import com.makentmgreatagain.tileentity.TileEntityTachyonTransitionSystem;

import net.minecraft.client.Minecraft;
import net.minecraft.client.audio.PositionedSoundRecord;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.gui.GuiTextField;
import net.minecraft.entity.player.InventoryPlayer;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.ResourceLocation;

/**
 * 快子诱导核跃迁系统 GUI（严格适配 286×256 贴图，点对点像素对齐）：
 * <ul>
 *   <li>左侧双槽：PWR 同款冷/热冷却剂储槽 + 流体识别码；</li>
 *   <li>中左：快子胶囊输入/空胶囊输出 + 20,000 快子橙红竖条；</li>
 *   <li>中中：2×3 靶丸反应槽；中右：燃料额外产物预留双槽；</li>
 *   <li>底栏：快子注入强度（0~100）输入框 + 黄色软盘保存按钮 + 222,0 绿灯运行状态指示器 + 右侧热量等级 LCD；</li>
 *   <li>最右：HE 绿蓝输出电量条 + 电池充电槽。</li>
 * </ul>
 */
public class GUITachyonTransitionSystem extends GuiInfoContainer {

	private static final ResourceLocation TEXTURE =
			new ResourceLocation(MakeNTMGreatAgain.MODID, "textures/gui/gui_tachyon_transition_system.png");

	private static final float TEX_W = 286.0F;
	private static final float TEX_H = 256.0F;

	private final TileEntityTachyonTransitionSystem tile;
	private GuiTextField strengthField;

	public GUITachyonTransitionSystem(InventoryPlayer invPlayer, TileEntityTachyonTransitionSystem te) {
		super(new ContainerTachyonTransitionSystem(invPlayer, te));
		this.tile = te;
		this.xSize = 222;
		this.ySize = 197;
	}

	@Override
	public void initGui() {
		super.initGui();
		Keyboard.enableRepeatEvents(true);

		this.strengthField = new GuiTextField(this.fontRendererObj, guiLeft + 54, guiTop + 76, 23, 8);
		this.strengthField.setTextColor(0x00FF00);
		this.strengthField.setDisabledTextColour(0x008000);
		this.strengthField.setEnableBackgroundDrawing(false);
		this.strengthField.setMaxStringLength(4);
		this.strengthField.setText(String.valueOf(tile.tachyonStrength));
	}

	@Override
	public void onGuiClosed() {
		super.onGuiClosed();
		Keyboard.enableRepeatEvents(false);
	}

	@Override
	public void drawScreen(int mx, int my, float interp) {
		super.drawScreen(mx, my, interp);

		// 左侧冷/热冷却剂储槽提示
		tile.tanks[0].renderTankInfo(this, mx, my, guiLeft + 5, guiTop + 16, 16, 52);
		tile.tanks[1].renderTankInfo(this, mx, my, guiLeft + 23, guiTop + 16, 16, 52);

		// 中右燃料额外产物预留双槽提示
		tile.tanks[2].renderTankInfo(this, mx, my, guiLeft + 148, guiTop + 16, 16, 52);
		tile.tanks[3].renderTankInfo(this, mx, my, guiLeft + 166, guiTop + 16, 16, 52);

		// 快子缓存条提示（仅显示快子储量）
		this.drawCustomInfoStat(mx, my, guiLeft + 71, guiTop + 16, 7, 52, mx, my, new String[] {
			I18nUtil.resolveKey("mnga.tachyon.gui.tachyon", String.format(Locale.US, "%,d", tile.tachyon), String.format(Locale.US, "%,d", TileEntityTachyonTransitionSystem.MAX_TACHYON))
		});

		// 黄色保存按钮提示
		this.drawCustomInfoStat(mx, my, guiLeft + 78, guiTop + 70, 18, 18, mx, my, new String[] {
			I18nUtil.resolveKey("mnga.tachyon.gui.save_strength")
		});

		// 右侧暗绿框：当前功率等级（Σx × 倍率）与发电功率（HE/t）提示
		this.drawCustomInfoStat(mx, my, guiLeft + 131, guiTop + 73, 49, 14, mx, my, new String[] {
			I18nUtil.resolveKey("mnga.tachyon.gui.fuel_power", String.format(Locale.US, "%,d", tile.currentPowerLevel)),
			I18nUtil.resolveKey("mnga.tachyon.gui.output", String.format(Locale.US, "%,d", tile.currentOutputHE))
		});

		// 最右侧 HE 电量条提示
		this.drawElectricityInfo(this, mx, my, guiLeft + 198, guiTop + 16, 16, 51, tile.power, TileEntityTachyonTransitionSystem.MAX_POWER);
	}

	@Override
	protected void mouseClicked(int x, int y, int button) {
		super.mouseClicked(x, y, button);
		this.strengthField.mouseClicked(x, y, button);

		// 点击黄色软盘保存按钮（78..96, 70..88）
		if(guiLeft + 78 <= x && guiLeft + 96 > x && guiTop + 70 <= y && guiTop + 88 > y) {
			mc.getSoundHandler().playSound(PositionedSoundRecord.func_147674_a(new ResourceLocation("gui.button.press"), 1.0F));
			int val = NumberUtils.toInt(this.strengthField.getText().trim(), tile.tachyonStrength);
			val = Math.max(0, Math.min(TileEntityTachyonTransitionSystem.MAX_STRENGTH, val));
			this.strengthField.setText(String.valueOf(val));
			NBTTagCompound data = new NBTTagCompound();
			data.setInteger("strength", val);
			PacketDispatcher.wrapper.sendToServer(new NBTControlPacket(data, tile.xCoord, tile.yCoord, tile.zCoord));
		}
	}

	@Override
	protected void keyTyped(char c, int key) {
		if(this.strengthField.textboxKeyTyped(c, key)) {
			if(key == Keyboard.KEY_RETURN || key == Keyboard.KEY_NUMPADENTER) {
				int val = NumberUtils.toInt(this.strengthField.getText().trim(), tile.tachyonStrength);
				val = Math.max(0, Math.min(TileEntityTachyonTransitionSystem.MAX_STRENGTH, val));
				this.strengthField.setText(String.valueOf(val));
				NBTTagCompound data = new NBTTagCompound();
				data.setInteger("strength", val);
				PacketDispatcher.wrapper.sendToServer(new NBTControlPacket(data, tile.xCoord, tile.yCoord, tile.zCoord));
			}
			return;
		}
		super.keyTyped(c, key);
	}

	@Override
	protected void drawGuiContainerForegroundLayer(int mx, int my) {
		// 右侧暗绿 LCD 显示当前功率等级（Σx × 快子输入倍率）
		String lvlStr = String.format(Locale.US, "%,d", tile.currentPowerLevel);
		int strW = this.fontRendererObj.getStringWidth(lvlStr);
		if(strW > 46) {
			lvlStr = BobMathUtil.getShortNumber(tile.currentPowerLevel);
			strW = this.fontRendererObj.getStringWidth(lvlStr);
		}
		this.fontRendererObj.drawString(lvlStr, 178 - strW, 76, 0x00FF00);
	}

	@Override
	protected void drawGuiContainerBackgroundLayer(float interp, int mx, int my) {
		GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
		Minecraft.getMinecraft().getTextureManager().bindTexture(TEXTURE);

		// 绘制主背景（222×197，使用 286×256 精确 UV 映射避免拉伸）
		Gui.func_146110_a(guiLeft, guiTop, 0.0F, 0.0F, xSize, ySize, TEX_W, TEX_H);

		// 1. 快子缓存竖条（71, 16, 7×52），对应贴图 (238, 16, 7×52)
		int tBar = (int) ((long) tile.tachyon * 52L / TileEntityTachyonTransitionSystem.MAX_TACHYON);
		if(tBar > 0) {
			Gui.func_146110_a(guiLeft + 71, guiTop + 68 - tBar, 238.0F, 68.0F - tBar, 7, tBar, TEX_W, TEX_H);
		}

		// 2. 右侧 HE 电量条（198, 16, 16×51），对应贴图 (222, 16, 16×51)
		int pBar = (int) (tile.power * 51L / TileEntityTachyonTransitionSystem.MAX_POWER);
		if(pBar > 0) {
			Gui.func_146110_a(guiLeft + 198, guiTop + 67 - pBar, 222.0F, 67.0F - pBar, 16, pBar, TEX_W, TEX_H);
		}

		// 3. 中央纯运行状态指示灯 + 两侧橙色波浪（点对点核对：目标 98,71 31×16 ← 源 222,0 31×16）
		if(tile.isRunning) {
			Gui.func_146110_a(guiLeft + 98, guiTop + 71, 222.0F, 0.0F, 31, 16, TEX_W, TEX_H);
		}

		// 4. 绘制 4 个流体储槽（左 2 个冷却回路 + 中右 2 个预留产物槽）
		tile.tanks[0].renderTank(guiLeft + 5, guiTop + 68, this.zLevel, 16, 52);
		tile.tanks[1].renderTank(guiLeft + 23, guiTop + 68, this.zLevel, 16, 52);
		tile.tanks[2].renderTank(guiLeft + 148, guiTop + 68, this.zLevel, 16, 52);
		tile.tanks[3].renderTank(guiLeft + 166, guiTop + 68, this.zLevel, 16, 52);

		// 5. 快子注入强度输入框
		this.strengthField.drawTextBox();
	}
}
