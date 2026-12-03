package com.makentmgreatagain.gui;

import java.util.ArrayList;
import java.util.List;

import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL12;

import com.hbm.inventory.gui.GuiInfoContainer;
import com.hbm.packet.PacketDispatcher;
import com.hbm.packet.toserver.NBTControlPacket;
import com.makentmgreatagain.MakeNTMGreatAgain;
import com.makentmgreatagain.container.ContainerAdvancedAutocrafter;
import com.makentmgreatagain.tileentity.TileEntityAdvancedAutocrafter;

import net.minecraft.client.Minecraft;
import net.minecraft.client.audio.PositionedSoundRecord;
import net.minecraft.client.renderer.RenderHelper;
import net.minecraft.client.resources.I18n;
import net.minecraft.entity.player.InventoryPlayer;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.EnumChatFormatting;
import net.minecraft.util.ResourceLocation;

/**
 * 高级自动工作台 GUI。
 * <ul>
 *   <li>左侧蓝色 3×3 为只读幽灵配方预览区（随样板自动反查并支持矿辞轮播）；</li>
 *   <li>右侧 3×3 为严格对位输入槽，未用到的槽位绘制暗灰红叉锁定标记；</li>
 *   <li>右上角整齐排布：红色速度升级槽 + 速度 LCD + 矿辞开关(OD) + NBT 开关(NB)。</li>
 * </ul>
 */
public class GUIAdvancedAutocrafter extends GuiInfoContainer {

	private static final ResourceLocation TEXTURE = new ResourceLocation(
		MakeNTMGreatAgain.MODID, "textures/gui/gui_advanced_autocrafter.png");

	/** 速度调节控件位置：正对 3×3 输入区上方，与输入区左右边界完全等宽（106..160，宽 54px） */
	private static final int SPD_X = 106;
	private static final int SPD_Y = 26;
	private static final int SPD_H = 14;
	private static final int SPD_BTN_W = 12;
	private static final int SPD_VAL_W = 30;

	private final TileEntityAdvancedAutocrafter te;

	public GUIAdvancedAutocrafter(InventoryPlayer invPlayer, TileEntityAdvancedAutocrafter te) {
		super(new ContainerAdvancedAutocrafter(invPlayer, te));
		this.te = te;
		this.xSize = 208;
		this.ySize = 227;
	}

	@Override
	public void drawScreen(int mouseX, int mouseY, float partialTicks) {
		super.drawScreen(mouseX, mouseY, partialTicks);

		// 1. 电力条悬停提示
		this.drawElectricityInfo(this, mouseX, mouseY, guiLeft + 11, guiTop + 19, 16, 71, te.getPower(), te.getMaxPower());

		// 2. 配方切换按钮悬停提示
		if(inBox(mouseX, mouseY, 39, 25, 11, 16)) {
			List<String> tip = new ArrayList<String>();
			tip.add(I18n.format("mnga.advanced_autocrafter.btn.prev"));
			if(te.recipeCount > 0) {
				tip.add(EnumChatFormatting.YELLOW + "" + (te.recipeIndex + 1) + " / " + te.recipeCount);
			}
			this.func_146283_a(tip, mouseX, mouseY);
			return;
		}
		if(inBox(mouseX, mouseY, 82, 25, 11, 16)) {
			List<String> tip = new ArrayList<String>();
			tip.add(I18n.format("mnga.advanced_autocrafter.btn.next"));
			if(te.recipeCount > 0) {
				tip.add(EnumChatFormatting.YELLOW + "" + (te.recipeIndex + 1) + " / " + te.recipeCount);
			}
			this.func_146283_a(tip, mouseX, mouseY);
			return;
		}
		if(inBox(mouseX, mouseY, SPD_X, SPD_Y, SPD_BTN_W + SPD_VAL_W + SPD_BTN_W, SPD_H)) {
			List<String> tip = new ArrayList<String>();
			tip.add(EnumChatFormatting.AQUA + I18n.format("mnga.advanced_autocrafter.speed.title"));
			tip.add(EnumChatFormatting.WHITE + I18n.format("mnga.advanced_autocrafter.speed.value", te.getCraftsPerSecond()));
			this.func_146283_a(tip, mouseX, mouseY);
			return;
		}

		// 3. 左侧蓝色 3×3 幽灵配方格悬停显示原料名称
		long tick = mc.theWorld != null ? mc.theWorld.getTotalWorldTime() : 0L;
		for(int row = 0; row < 3; row++) {
			for(int col = 0; col < 3; col++) {
				int gx = 40 + col * 18;
				int gy = 56 + row * 18;
				if(inBox(mouseX, mouseY, gx, gy, 16, 16)) {
					ItemStack ghost = te.getGhostDisplayStack(row * 3 + col, tick);
					if(ghost != null) {
						this.renderToolTip(ghost, mouseX, mouseY);
					}
					return;
				}
			}
		}
	}

	@Override
	protected void mouseClicked(int mouseX, int mouseY, int button) {
		super.mouseClicked(mouseX, mouseY, button);
		if(button != 0) return;

		if(inBox(mouseX, mouseY, 39, 25, 11, 16)) {
			sendFlag("prevRecipe");
		} else if(inBox(mouseX, mouseY, 82, 25, 11, 16)) {
			sendFlag("nextRecipe");
		} else if(inBox(mouseX, mouseY, SPD_X, SPD_Y, SPD_BTN_W, SPD_H)) {
			if(te.speedTier > 0) sendInt("speedDelta", -1);
		} else if(inBox(mouseX, mouseY, SPD_X + SPD_BTN_W, SPD_Y, SPD_VAL_W, SPD_H)) {
			sendFlag("cycleSpeed");
		} else if(inBox(mouseX, mouseY, SPD_X + SPD_BTN_W + SPD_VAL_W, SPD_Y, SPD_BTN_W, SPD_H)) {
			if(te.speedTier < TileEntityAdvancedAutocrafter.SPEED_TIERS.length - 1) sendInt("speedDelta", 1);
		}
	}

	private void sendFlag(String key) {
		mc.getSoundHandler().playSound(PositionedSoundRecord.func_147674_a(new ResourceLocation("gui.button.press"), 1.0F));
		NBTTagCompound tag = new NBTTagCompound();
		tag.setBoolean(key, true);
		PacketDispatcher.wrapper.sendToServer(new NBTControlPacket(tag, te.xCoord, te.yCoord, te.zCoord));
	}

	private void sendInt(String key, int val) {
		mc.getSoundHandler().playSound(PositionedSoundRecord.func_147674_a(new ResourceLocation("gui.button.press"), 1.0F));
		NBTTagCompound tag = new NBTTagCompound();
		tag.setInteger(key, val);
		PacketDispatcher.wrapper.sendToServer(new NBTControlPacket(tag, te.xCoord, te.yCoord, te.zCoord));
	}

	private boolean inBox(int mx, int my, int x, int y, int w, int h) {
		return mx >= guiLeft + x && mx < guiLeft + x + w && my >= guiTop + y && my < guiTop + y + h;
	}

	@Override
	protected void drawGuiContainerForegroundLayer(int mouseX, int mouseY) {
		String name = this.te.hasCustomInventoryName() ? this.te.getInventoryName() : I18n.format(this.te.getInventoryName());
		this.fontRendererObj.drawString(name, this.xSize / 2 - this.fontRendererObj.getStringWidth(name) / 2, 6, 4210752);

		// 投送探头风格速度调节控件文字（[-] 1/s [+]）
		boolean atMin = te.speedTier <= 0;
		boolean atMax = te.speedTier >= TileEntityAdvancedAutocrafter.SPEED_TIERS.length - 1;
		int minusCol = atMin ? 0x777777 : 0xFFFFFF;
		int plusCol = atMax ? 0x777777 : 0xFFFFFF;
		this.fontRendererObj.drawString("-", SPD_X + (SPD_BTN_W - this.fontRendererObj.getStringWidth("-")) / 2, SPD_Y + 3, minusCol);
		this.fontRendererObj.drawString("+", SPD_X + SPD_BTN_W + SPD_VAL_W + (SPD_BTN_W - this.fontRendererObj.getStringWidth("+")) / 2, SPD_Y + 3, plusCol);

		String speedText = te.getCraftsPerSecond() + "/s";
		int valCol = te.speedTier >= 3 ? 0xFFDD55 : 0xE6F2FF;
		this.fontRendererObj.drawString(speedText,
			SPD_X + SPD_BTN_W + (SPD_VAL_W - this.fontRendererObj.getStringWidth(speedText)) / 2,
			SPD_Y + 3, valCol);

		// 多配方页码（紧贴蓝图条下方极小提示，若超过1条配方）
		if(te.recipeCount > 1) {
			String page = (te.recipeIndex + 1) + "/" + te.recipeCount;
			int pw = this.fontRendererObj.getStringWidth(page);
			this.fontRendererObj.drawString(page, 66 - pw / 2, 114, 0x3A609C);
		}
	}

	@Override
	protected void drawGuiContainerBackgroundLayer(float partialTicks, int mouseX, int mouseY) {
		GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
		Minecraft.getMinecraft().getTextureManager().bindTexture(TEXTURE);
		drawTexturedModalRect(guiLeft, guiTop, 0, 0, xSize, ySize);

		// 1. 电力条填充 (16×71，从底向上填充)
		int pH = (int) (te.getPower() * 71L / te.getMaxPower());
		if(pH > 0) {
			drawTexturedModalRect(guiLeft + 11, guiTop + 90 - pH, 208, 71 - pH, 16, pH);
		}

		// 2. 3×3 输入区上方：与投送探头一致的 HBM 金属风速度调节控件（总宽 54px，与输入区等宽）
		boolean atMin = te.speedTier <= 0;
		boolean atMax = te.speedTier >= TileEntityAdvancedAutocrafter.SPEED_TIERS.length - 1;
		drawProbeStyleButton(guiLeft + SPD_X, guiTop + SPD_Y, SPD_BTN_W, SPD_H,
			inBox(mouseX, mouseY, SPD_X, SPD_Y, SPD_BTN_W, SPD_H), atMin);
		XenGuiHelper.drawHbmButton(guiLeft + SPD_X + SPD_BTN_W, guiTop + SPD_Y, SPD_VAL_W, SPD_H,
			0xFF181818, 0xFF2C2C2C, 0xFF484848,
			inBox(mouseX, mouseY, SPD_X + SPD_BTN_W, SPD_Y, SPD_VAL_W, SPD_H) ? 0xFF333B46 : 0xFF262B33,
			0xFF2C323B);
		drawProbeStyleButton(guiLeft + SPD_X + SPD_BTN_W + SPD_VAL_W, guiTop + SPD_Y, SPD_BTN_W, SPD_H,
			inBox(mouseX, mouseY, SPD_X + SPD_BTN_W + SPD_VAL_W, SPD_Y, SPD_BTN_W, SPD_H), atMax);

		// 3. 右侧 3×3 输入区：未启用槽位绘制暗色锁定遮罩
		for(int row = 0; row < 3; row++) {
			for(int col = 0; col < 3; col++) {
				int idx = row * 3 + col;
				if(!te.isGridSlotActive(idx)) {
					int lx = guiLeft + 107 + col * 18;
					int ly = guiTop + 56 + row * 18;
					drawRect(lx, ly, lx + 16, ly + 16, 0x66222222);
				}
			}
		}

		// 4. 左侧蓝色 3×3 幽灵配方渲染
		long tick = mc.theWorld != null ? mc.theWorld.getTotalWorldTime() : 0L;
		RenderHelper.enableGUIStandardItemLighting();
		GL11.glEnable(GL12.GL_RESCALE_NORMAL);
		for(int row = 0; row < 3; row++) {
			for(int col = 0; col < 3; col++) {
				ItemStack ghost = te.getGhostDisplayStack(row * 3 + col, tick);
				if(ghost == null) continue;
				int gx = guiLeft + 40 + col * 18;
				int gy = guiTop + 56 + row * 18;
				itemRender.renderItemAndEffectIntoGUI(this.fontRendererObj, this.mc.getTextureManager(), ghost, gx, gy);
			}
		}
		RenderHelper.disableStandardItemLighting();
		GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
	}

	private static void drawProbeStyleButton(int x, int y, int w, int h, boolean hover, boolean disabled) {
		if(disabled) {
			XenGuiHelper.drawHbmButton(x, y, w, h, 0xFF222222, 0xFF565656, 0xFF343434, 0xFF444444, 0xFF4A4A4A);
		} else {
			XenGuiHelper.drawSmallButton(x, y, w, h, hover, false);
		}
	}
}
