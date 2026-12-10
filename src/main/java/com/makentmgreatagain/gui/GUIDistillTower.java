package com.makentmgreatagain.gui;

import java.awt.Color;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import org.lwjgl.opengl.GL11;

import com.hbm.inventory.fluid.FluidType;
import com.hbm.inventory.fluid.Fluids;
import com.hbm.inventory.gui.GuiInfoContainer;
import com.hbm.inventory.gui.element.GUIElements;
import com.hbm.packet.PacketDispatcher;
import com.hbm.packet.toserver.NBTControlPacket;
import com.makentmgreatagain.MakeNTMGreatAgain;
import com.makentmgreatagain.blocks.distill.DistillTowerStats;
import com.makentmgreatagain.container.ContainerDistillTower;
import com.makentmgreatagain.recipes.DistillTowerRecipes;
import com.makentmgreatagain.recipes.DistillTowerRecipes.ChemicalRecipe;
import com.makentmgreatagain.tileentity.TileEntityDistillTower;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.OpenGlHelper;
import net.minecraft.client.renderer.Tessellator;
import net.minecraft.client.resources.I18n;
import net.minecraft.entity.player.InventoryPlayer;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.EnumChatFormatting;
import net.minecraft.util.ResourceLocation;

/**
 * 模块化精馏塔 GUI（基于炼油厂修改，1:1 像素对齐 {@code gui_modularization_dist.png} 320×320）：
 * <ul>
 *   <li>主输入：1 路流体槽 (44, 21, 16×74) + 1 格固体输入槽 (62, 97) + 识别码槽 (62, 115)；</li>
 *   <li>主输出：最多 5 路流体槽 (108/126/144/162/180, 43, 16×52) + 2 格固体输出槽 (90, 97/115)；</li>
 *   <li>左侧双旋钮：上方 WD/CD 切换酿酒工艺（默认）/化工流程，下方 OFF/ON 开关真空模式；</li>
 *   <li>左侧双圆表（仿聚变堆平滑指针表）：上方显示实时真空程度，下方显示塔内工作温度；</li>
 *   <li>右侧供电翼：电量条 (220, 18, 16×95) + 电池槽 (220, 115)。</li>
 * </ul>
 */
public class GUIDistillTower extends GuiInfoContainer {

	private static final ResourceLocation TEXTURE = new ResourceLocation(
			MakeNTMGreatAgain.MODID, "textures/gui/gui_modularization_dist.png");
	private static final double TEX_W = 320.0D;
	private static final double TEX_H = 320.0D;

	private static final int MAIN_W = 244;
	private static final int MAIN_H = 139;
	private static final int INV_X = 16;
	private static final int INV_Y = 142;
	private static final int INV_W = 176;
	private static final int INV_H = 99;

	private static final int POWER_X = 220;
	private static final int POWER_Y = 18;
	private static final int POWER_W = 16;
	private static final int POWER_H = 95;
	private static final int POWER_U = 244;
	private static final int POWER_V = 0;

	private static final int SW_MODE_X = 6, SW_MODE_Y = 25, SW_W = 35, SW_H = 15;
	private static final int SW_VAC_X = 6, SW_VAC_Y = 43;
	private static final int SW_U = 260, SW_MODE_V = 0, SW_VAC_V = 15;

	private static final int GAUGE_VAC_CX = 24, GAUGE_VAC_CY = 74;
	private static final int GAUGE_TEMP_CX = 24, GAUGE_TEMP_CY = 110;

	/** 5 路分馏管道彩色叠加层：{ dx, dy, u, v, w, h }，对应 tanks[1..5] */
	private static final int[][] PIPE_SPRITES = new int[][] {
		{ 61, 37, 0, 242,  56,  4 },
		{ 61, 33, 0, 246,  74,  8 },
		{ 61, 29, 0, 254,  92, 12 },
		{ 61, 25, 0, 266, 110, 16 },
		{ 61, 21, 1, 282, 128, 20 }
	};

	private final TileEntityDistillTower te;

	public GUIDistillTower(InventoryPlayer invPlayer, TileEntityDistillTower te) {
		super(new ContainerDistillTower(invPlayer, te));
		this.te = te;
		this.xSize = 244;
		this.ySize = 241;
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
	public void drawScreen(int mouseX, int mouseY, float interp) {
		super.drawScreen(mouseX, mouseY, interp);

		// 储液槽与电量悬浮提示
		te.tanks[0].renderTankInfo(this, mouseX, mouseY, guiLeft + 44, guiTop + 21, 16, 74);
		for(int i = 0; i < 5; i++) {
			te.tanks[1 + i].renderTankInfo(this, mouseX, mouseY, guiLeft + 108 + i * 18, guiTop + 43, 16, 52);
		}
		this.drawElectricityInfo(this, mouseX, mouseY,
				guiLeft + POWER_X, guiTop + POWER_Y, POWER_W, POWER_H,
				te.power, te.getMaxPower());

		DistillTowerStats s = te.stats != null ? te.stats : new DistillTowerStats();

		// 上方工艺切换开关 (WD 酿酒 / CD 化工) 提示（两模式共用实时配方与结构诊断）
		List<String> modeTip = new ArrayList<String>();
		if(te.chemicalMode) {
			modeTip.add(EnumChatFormatting.AQUA + I18n.format("mnga.distill.gui.mode.cd"));
			modeTip.add(EnumChatFormatting.GRAY + I18n.format("mnga.distill.gui.mode.cd.desc"));
		} else {
			modeTip.add(EnumChatFormatting.GOLD + I18n.format("mnga.distill.gui.mode.wd"));
			modeTip.add(EnumChatFormatting.GRAY + I18n.format("mnga.distill.gui.mode.wd.desc"));
		}
		if(te.activeRecipeKey != null && te.activeRecipeKey.length() > 0) {
			int pct = Math.min(100, Math.max(0, te.progress * 100 / Math.max(1, te.maxProgress)));
			modeTip.add((te.working ? EnumChatFormatting.GREEN : EnumChatFormatting.YELLOW)
					+ I18n.format("mnga.distill.gui.recipe.active", I18n.format(te.activeRecipeKey), pct));
			if(!te.working) {
				if(te.temperature + 0.01F < te.targetTempC) {
					modeTip.add(EnumChatFormatting.GOLD + I18n.format("mnga.distill.gui.state.preheat",
							String.format(Locale.ROOT, "%.0f", te.temperature),
							String.format(Locale.ROOT, "%.0f", te.targetTempC)));
				} else if(te.vacuumEnabled && te.vacuumLevel < TileEntityDistillTower.VACUUM_REQUIRED_LEVEL) {
					modeTip.add(EnumChatFormatting.AQUA + I18n.format("mnga.distill.gui.state.pumping",
							String.format(Locale.ROOT, "%.1f", te.vacuumLevel)));
				}
			}
		} else if(te.tanks[0].getFill() > 0) {
			ChemicalRecipe hint = DistillTowerRecipes.findNearestHint(
					te.tanks[0].getTankType(), te.slots[TileEntityDistillTower.SLOT_SOLID_IN],
					te.vacuumEnabled, !te.chemicalMode);
			if(hint != null) {
				if(hint.vacuumRequired != te.vacuumEnabled) {
					modeTip.add(EnumChatFormatting.RED + I18n.format(
							hint.vacuumRequired ? "mnga.distill.gui.hint.need_vac" : "mnga.distill.gui.hint.need_atm"));
				} else if(s.effectiveStages + 1e-4F < hint.minStages) {
					modeTip.add(EnumChatFormatting.RED + I18n.format("mnga.distill.gui.hint.need_stages",
							String.format(Locale.ROOT, "%.1f", hint.minStages),
							String.format(Locale.ROOT, "%.1f", s.effectiveStages)));
				} else if(s.copperEfficiency + 1e-4F < hint.minCopper) {
					modeTip.add(EnumChatFormatting.RED + I18n.format("mnga.distill.gui.hint.need_copper",
							String.format(Locale.ROOT, "%.1f", hint.minCopper),
							String.format(Locale.ROOT, "%.1f", s.copperEfficiency)));
				} else if(s.radScrubPower + 1e-4F < hint.minLead) {
					modeTip.add(EnumChatFormatting.RED + I18n.format("mnga.distill.gui.hint.need_lead",
							String.format(Locale.ROOT, "%.1f", hint.minLead),
							String.format(Locale.ROOT, "%.1f", s.radScrubPower)));
				}
			}
		}
		modeTip.add(EnumChatFormatting.DARK_GRAY + I18n.format("mnga.distill.gui.mode.stages",
				String.format(Locale.ROOT, "%.1f", s.effectiveStages),
				String.format(Locale.ROOT, "%.1f", s.copperEfficiency),
				String.format(Locale.ROOT, "%.1f", s.radScrubPower)));
		modeTip.add(EnumChatFormatting.YELLOW + I18n.format("mnga.distill.gui.click_toggle"));
		this.drawCustomInfoStat(mouseX, mouseY,
				guiLeft + SW_MODE_X, guiTop + SW_MODE_Y, SW_W, SW_H,
				mouseX, mouseY, modeTip);

		// 下方真空模式开关 (OFF / ON) 提示
		List<String> vacBtnTip = new ArrayList<String>();
		if(te.vacuumEnabled) {
			vacBtnTip.add(EnumChatFormatting.GREEN + I18n.format("mnga.distill.gui.vac.on"));
		} else {
			vacBtnTip.add(EnumChatFormatting.GRAY + I18n.format("mnga.distill.gui.vac.off"));
		}
		if(s.isVacuumReady()) {
			vacBtnTip.add(EnumChatFormatting.AQUA + I18n.format("mnga.distill.gui.vac.ready",
					Math.round(s.vacuumStrength * 100.0F), s.vacuumCount));
			vacBtnTip.add(EnumChatFormatting.YELLOW + I18n.format("mnga.distill.gui.click_toggle"));
		} else {
			vacBtnTip.add(EnumChatFormatting.RED + I18n.format("mnga.distill.gui.vac.not_ready",
					Math.round(s.vacuumStrength * 100.0F)));
		}
		this.drawCustomInfoStat(mouseX, mouseY,
				guiLeft + SW_VAC_X, guiTop + SW_VAC_Y, SW_W, SW_H,
				mouseX, mouseY, vacBtnTip);

		// 上方圆表：真空程度 (0.0 .. 100.0)
		List<String> vacGaugeTip = new ArrayList<String>();
		vacGaugeTip.add(EnumChatFormatting.AQUA + I18n.format("mnga.distill.gui.gauge.vacuum",
				String.format(Locale.ROOT, "%.1f", te.vacuumLevel)));
		vacGaugeTip.add(EnumChatFormatting.GRAY + I18n.format("mnga.distill.gui.gauge.vacuum_cap",
				Math.round(s.vacuumStrength * 100.0F), s.vacuumCount));
		vacGaugeTip.add(EnumChatFormatting.DARK_GRAY + I18n.format("mnga.distill.gui.gauge.vac_rate",
				String.format(Locale.ROOT, "%.1f", s.vacuumCount * TileEntityDistillTower.VACUUM_PER_PUMP),
				(s.vacuumCount * TileEntityDistillTower.POWER_PER_VACUUM) / 1000L));
		this.drawCustomInfoStat(mouseX, mouseY,
				guiLeft + GAUGE_VAC_CX - 11, guiTop + GAUGE_VAC_CY - 11, 22, 22,
				mouseX, mouseY, vacGaugeTip);

		// 下方圆表：温度 (20 .. 1600°C)
		List<String> tempGaugeTip = new ArrayList<String>();
		tempGaugeTip.add(EnumChatFormatting.GOLD + I18n.format("mnga.distill.gui.gauge.temp",
				String.format(Locale.ROOT, "%.0f", te.temperature),
				String.format(Locale.ROOT, "%.0f", TileEntityDistillTower.MAX_TEMP)));
		tempGaugeTip.add(EnumChatFormatting.GRAY + I18n.format("mnga.distill.gui.gauge.thermal",
				String.format(Locale.ROOT, "%.1f", s.reboilerPower),
				String.format(Locale.ROOT, "%.1f", s.condenserCapacity),
				String.format(Locale.ROOT, "%.2f", s.refluxBalance)));
		tempGaugeTip.add(EnumChatFormatting.DARK_GRAY + I18n.format("mnga.distill.gui.gauge.heat_rate",
				s.reboilerCount, (s.reboilerCount * TileEntityDistillTower.POWER_PER_REBOILER) / 1000L));
		tempGaugeTip.add(EnumChatFormatting.AQUA + I18n.format("mnga.distill.gui.gauge.flow_rate",
				te.computeInputMbPerTick(), TileEntityDistillTower.MAX_INPUT_MB_PER_TICK));
		int yieldPct = Math.round(DistillTowerRecipes.computeYieldFactor(s) * 100.0F);
		if(yieldPct < 100) {
			tempGaugeTip.add(EnumChatFormatting.RED + I18n.format("mnga.distill.gui.gauge.flooding", yieldPct));
		} else {
			tempGaugeTip.add(EnumChatFormatting.GREEN + I18n.format("mnga.distill.gui.gauge.balanced"));
		}
		this.drawCustomInfoStat(mouseX, mouseY,
				guiLeft + GAUGE_TEMP_CX - 11, guiTop + GAUGE_TEMP_CY - 11, 22, 22,
				mouseX, mouseY, tempGaugeTip);
	}

	@Override
	protected void mouseClicked(int x, int y, int button) {
		super.mouseClicked(x, y, button);
		if(button != 0) return;

		NBTTagCompound data = new NBTTagCompound();
		if(this.checkClick(x, y, SW_MODE_X, SW_MODE_Y, SW_W, SW_H)) {
			this.click();
			data.setBoolean("toggleMode", true);
		} else if(this.checkClick(x, y, SW_VAC_X, SW_VAC_Y, SW_W, SW_H)) {
			this.click();
			data.setBoolean("toggleVacuum", true);
		}

		if(!data.hasNoTags()) {
			PacketDispatcher.wrapper.sendToServer(new NBTControlPacket(data, te.xCoord, te.yCoord, te.zCoord));
		}
	}

	@Override
	protected void drawGuiContainerForegroundLayer(int mouseX, int mouseY) {
		String name = this.te.hasCustomInventoryName() ? this.te.getInventoryName() : I18n.format(this.te.getInventoryName());
		this.fontRendererObj.drawString(name, 104 - this.fontRendererObj.getStringWidth(name) / 2, 6, 4210752);
		this.fontRendererObj.drawString(I18n.format("container.inventory"), 24, 148, 4210752);
	}

	@Override
	protected void drawGuiContainerBackgroundLayer(float interp, int mouseX, int mouseY) {
		GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
		Minecraft.getMinecraft().getTextureManager().bindTexture(TEXTURE);

		// 1. 主机面板 + 右侧供电翼 & 玩家背包面板（避开中间透明缝隙）
		drawTex(guiLeft, guiTop, 0, 0, MAIN_W, MAIN_H);
		drawTex(guiLeft + INV_X, guiTop + INV_Y, INV_X, INV_Y, INV_W, INV_H);

		// 2. 右侧电力条 (220, 18, 16×95)
		int p = (int) te.getPowerScaled(POWER_H);
		if(p > 0) {
			drawTex(guiLeft + POWER_X, guiTop + POWER_Y + POWER_H - p,
					POWER_U, POWER_V + POWER_H - p, POWER_W, p);
		}

		// 3. 左侧双旋钮状态覆层（WD 默认已在底图，切 CD 盖上；OFF 默认已在底图，开 ON 盖上）
		if(te.chemicalMode) {
			drawTex(guiLeft + SW_MODE_X, guiTop + SW_MODE_Y, SW_U, SW_MODE_V, SW_W, SW_H);
		}
		if(te.vacuumEnabled) {
			drawTex(guiLeft + SW_VAC_X, guiTop + SW_VAC_Y, SW_U, SW_VAC_V, SW_W, SW_H);
		}

		// 4. 5 路分馏管道流体着色叠加层（按对应输出槽流体颜色染色，空槽保持底图暗灰管路）
		OpenGlHelper.glBlendFunc(770, 771, 1, 0);
		GL11.glEnable(GL11.GL_BLEND);
		for(int i = 0; i < PIPE_SPRITES.length; i++) {
			FluidType ft = te.tanks[1 + i].getTankType();
			if(ft != null && ft != Fluids.NONE) {
				Color c = new Color(ft.getColor());
				GL11.glColor4f(c.getRed() / 255.0F, c.getGreen() / 255.0F, c.getBlue() / 255.0F, 1.0F);
				int[] sp = PIPE_SPRITES[i];
				drawTex(guiLeft + sp[0], guiTop + sp[1], sp[2], sp[3], sp[4], sp[5]);
			}
		}
		GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
		GL11.glDisable(GL11.GL_BLEND);

		// 5. 左侧双圆表平滑指针（仿聚变堆 GUIFusionTorus）：上=真空程度，下=温度
		GUIElements.drawSmoothGauge(guiLeft + GAUGE_VAC_CX, guiTop + GAUGE_VAC_CY, this.zLevel,
				te.getVacuumRatio(), 5, 2, 1, 0xA00000);
		GUIElements.drawSmoothGauge(guiLeft + GAUGE_TEMP_CX, guiTop + GAUGE_TEMP_CY, this.zLevel,
				te.getTemperatureRatio(), 5, 2, 1, 0xA00000);

		// 6. 1 路输入储液槽 + 5 路输出储液槽
		te.tanks[0].renderTank(guiLeft + 44, guiTop + 95, this.zLevel, 16, 74);
		for(int i = 0; i < 5; i++) {
			te.tanks[1 + i].renderTank(guiLeft + 108 + i * 18, guiTop + 95, this.zLevel, 16, 52);
		}
	}
}
