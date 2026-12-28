package com.makentmgreatagain.gui;

import java.util.ArrayList;
import java.util.List;

import org.lwjgl.input.Keyboard;
import org.lwjgl.opengl.GL11;

import com.hbm.inventory.gui.GuiInfoContainer;
import com.hbm.packet.PacketDispatcher;
import com.hbm.packet.toserver.NBTControlPacket;
import com.hbm.util.BobMathUtil;
import com.hbm.util.i18n.I18nUtil;
import com.makentmgreatagain.MakeNTMGreatAgain;
import com.makentmgreatagain.container.ContainerPhasedArrayLaserMiner;
import com.makentmgreatagain.tileentity.TileEntityPhasedArrayLaserMiner;
import com.makentmgreatagain.tileentity.TileEntityPhasedArrayLaserMiner.LaserTier;

import cpw.mods.fml.common.FMLCommonHandler;
import net.minecraft.client.Minecraft;
import net.minecraft.client.audio.PositionedSoundRecord;
import net.minecraft.client.gui.Gui;
import net.minecraft.entity.player.InventoryPlayer;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.EnumChatFormatting;
import net.minecraft.util.ResourceLocation;

/**
 * 相控阵激光采矿机主界面（贴图 320×256，视区 258×214，右侧图集含 16×67 电条与 29×17 绿开关）。
 */
public class GUIPhasedArrayLaserMiner extends GuiInfoContainer {

	private static final ResourceLocation TEX = new ResourceLocation(
			MakeNTMGreatAgain.MODID, "textures/gui/gui_phased_array_laser_miner.png");
	private static final float TEX_W = 320.0F;
	private static final float TEX_H = 256.0F;

	/** 左侧 5 枚原版大型采矿钻机风格开关的 Y 坐标（对齐红拨杆 y=5/26/46/66/86） */
	private static final int[] SWITCH_Y = new int[] { 5, 26, 46, 66, 86 };
	private static final int[] SWITCH_HIT_Y = new int[] { 5, 26, 46, 66, 86 };
	private static final String[] SWITCH_KEYS = new String[] {
		"excavator.drill",
		"excavator.crusher",
		"excavator.walling",
		"excavator.veinminer",
		"excavator.silktouch"
	};
	private static final String[] SWITCH_DESC_KEYS = new String[] {
		"mnga.laser_miner.switch.drill.desc",
		"mnga.laser_miner.switch.crusher.desc",
		"mnga.laser_miner.switch.walling.desc",
		"mnga.laser_miner.switch.veinminer.desc",
		"mnga.laser_miner.switch.silktouch.desc"
	};

	private final TileEntityPhasedArrayLaserMiner miner;

	public GUIPhasedArrayLaserMiner(InventoryPlayer invPlayer, TileEntityPhasedArrayLaserMiner miner) {
		super(new ContainerPhasedArrayLaserMiner(invPlayer, miner));
		this.miner = miner;
		this.xSize = 258;
		this.ySize = 214;
	}

	@Override
	public void drawScreen(int mx, int my, float interp) {
		super.drawScreen(mx, my, interp);

		// 1. 左侧 5 枚开关悬停提示
		for(int i = 0; i < 5; i++) {
			if(inRect(mx, my, 4, SWITCH_HIT_Y[i], 50, 18)) {
				boolean on = getSwitchState(i);
				List<String> lines = new ArrayList<String>();
				lines.add((on ? EnumChatFormatting.GREEN : EnumChatFormatting.RED)
						+ I18nUtil.resolveKey(SWITCH_KEYS[i]) + ": "
						+ I18nUtil.resolveKey(on ? "mnga.laser_miner.on" : "mnga.laser_miner.off"));
				lines.add(EnumChatFormatting.GRAY + I18nUtil.resolveKey(SWITCH_DESC_KEYS[i]));
				this.func_146283_a(lines, mx, my);
			}
		}

		// 2. 右上角搜索 / 白名单按钮提示
		if(inRect(mx, my, 200, 15, 16, 16)) {
			List<String> lines = new ArrayList<String>();
			lines.add(EnumChatFormatting.AQUA + I18nUtil.resolveKey("mnga.laser_miner.filter.btn")
					+ " (" + miner.whitelist.size() + "/" + TileEntityPhasedArrayLaserMiner.MAX_WHITELIST + ")");
			lines.add(EnumChatFormatting.GRAY + I18nUtil.resolveKey("mnga.laser_miner.filter.btn_hint"));
			lines.add(EnumChatFormatting.YELLOW + I18nUtil.resolveKey("mnga.laser_miner.reset_hint"));
			this.func_146283_a(lines, mx, my);
		}

		// 3. 顶部 CRT 状态详情提示
		if(inRect(mx, my, 112, 13, 84, 20)) {
			LaserTier tier = miner.getCurrentTier();
			List<String> lines = new ArrayList<String>();
			lines.add(EnumChatFormatting.GREEN + I18nUtil.resolveKey(miner.getStatusLangKey()));
			if(tier != TileEntityPhasedArrayLaserMiner.TIER_NONE) {
				lines.add(EnumChatFormatting.AQUA + I18nUtil.resolveKey("mnga.laser_miner.tip.tier",
						"T" + tier.index, tier.maxRadius, miner.getEffectiveConcurrent(tier)));
				lines.add(EnumChatFormatting.YELLOW + I18nUtil.resolveKey("mnga.laser_miner.tip.cost",
						BobMathUtil.getShortNumber(miner.getEffectivePowerPerTick(tier)),
						miner.getEffectiveWaterPerTick(tier)));
			} else {
				lines.add(EnumChatFormatting.RED + I18nUtil.resolveKey("mnga.laser_miner.status.no_crystal"));
			}
			lines.add(EnumChatFormatting.GRAY + I18nUtil.resolveKey("mnga.laser_miner.tip.progress",
					miner.currentY, miner.currentRing, miner.totalMined));
			this.func_146283_a(lines, mx, my);
		}

		// 4. 能量条 & 4 条流体槽提示（右下水冷双条 7×52，中间副产双条 7×52）
		this.drawElectricityInfo(this, mx, my, guiLeft + 234, guiTop + 18, 16, 67, miner.power, miner.getMaxPower());
		miner.tanks[0].renderTankInfo(this, mx, my, guiLeft + 236, guiTop + 120, 7, 52);
		miner.tanks[1].renderTankInfo(this, mx, my, guiLeft + 245, guiTop + 120, 7, 52);
		miner.tanks[2].renderTankInfo(this, mx, my, guiLeft + 71, guiTop + 52, 7, 52);
		miner.tanks[3].renderTankInfo(this, mx, my, guiLeft + 80, guiTop + 52, 7, 52);
	}

	private boolean getSwitchState(int idx) {
		switch(idx) {
		case 0: return miner.enableDrill;
		case 1: return miner.enableCrusher;
		case 2: return miner.enableWalling;
		case 3: return miner.enableVeinMiner;
		case 4: return miner.enableSilkTouch;
		default: return false;
		}
	}

	private boolean inRect(int mx, int my, int x, int y, int w, int h) {
		int rx = mx - guiLeft;
		int ry = my - guiTop;
		return rx >= x && rx < x + w && ry >= y && ry < y + h;
	}

	@Override
	protected void mouseClicked(int mx, int my, int button) {
		super.mouseClicked(mx, my, button);

		// 左侧 5 枚开关点击
		for(int i = 0; i < 5; i++) {
			if(inRect(mx, my, 4, SWITCH_HIT_Y[i], 50, 18)) {
				mc.getSoundHandler().playSound(PositionedSoundRecord.func_147674_a(new ResourceLocation("hbm:block.leverLarge"), 1.0F));
				NBTTagCompound data = new NBTTagCompound();
				data.setInteger("toggleSwitch", i);
				PacketDispatcher.wrapper.sendToServer(new NBTControlPacket(data, miner.xCoord, miner.yCoord, miner.zCoord));
				return;
			}
		}

		// 右上角搜索/白名单弹窗按钮（Shift+左键重置扫描）
		if(inRect(mx, my, 200, 15, 16, 16)) {
			mc.getSoundHandler().playSound(PositionedSoundRecord.func_147674_a(new ResourceLocation("gui.button.press"), 1.0F));
			boolean shift = Keyboard.isKeyDown(Keyboard.KEY_LSHIFT) || Keyboard.isKeyDown(Keyboard.KEY_RSHIFT);
			if(shift) {
				NBTTagCompound data = new NBTTagCompound();
				data.setBoolean("resetScan", true);
				PacketDispatcher.wrapper.sendToServer(new NBTControlPacket(data, miner.xCoord, miner.yCoord, miner.zCoord));
			} else {
				FMLCommonHandler.instance().showGuiScreen(new GUIPhasedArrayLaserMinerFilter(miner, this));
			}
		}
	}

	@Override
	protected void drawGuiContainerForegroundLayer(int mx, int my) {
		// 顶部 CRT 终端实时文字（缩放至 0.72× 以清晰容纳两行）
		GL11.glPushMatrix();
		float scale = 0.72F;
		GL11.glScalef(scale, scale, 1.0F);
		int crtX = (int) (115 / scale);
		int crtY1 = (int) (15 / scale);
		int crtY2 = (int) (24 / scale);

		int statusColor = getStatusColor(miner.status);
		LaserTier tier = miner.getCurrentTier();
		String line1 = I18nUtil.resolveKey(miner.getStatusLangKey());
		if(tier != TileEntityPhasedArrayLaserMiner.TIER_NONE) {
			line1 = "[T" + tier.index + "] " + line1;
		}
		this.fontRendererObj.drawString(line1, crtX, crtY1, statusColor);

		String line2 = "Y:" + (miner.currentY > 0 ? miner.currentY : "--")
				+ " R:" + miner.currentRing + "/" + tier.maxRadius
				+ " W:" + miner.whitelist.size() + "/5";
		this.fontRendererObj.drawString(line2, crtX, crtY2, 0x7CF59A);
		GL11.glPopMatrix();

		// 玩家背包标题
		this.fontRendererObj.drawString(I18nUtil.resolveKey("container.inventory"), 41, 121, 0x404040);
	}

	private int getStatusColor(byte st) {
		switch(st) {
		case TileEntityPhasedArrayLaserMiner.STATUS_DRILLING_SHAFT:
		case TileEntityPhasedArrayLaserMiner.STATUS_MINING_LAYER:
			return 0x4CFF6A;
		case TileEntityPhasedArrayLaserMiner.STATUS_DONE:
			return 0x55E8FF;
		case TileEntityPhasedArrayLaserMiner.STATUS_IDLE:
			return 0xA8C8B0;
		default:
			return 0xFF5A4A;
		}
	}

	@Override
	protected void drawGuiContainerBackgroundLayer(float interp, int mx, int my) {
		GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
		Minecraft.getMinecraft().getTextureManager().bindTexture(TEX);

		// 主底图 (320×256 画布，视区 258×214)
		Gui.func_146110_a(guiLeft, guiTop, 0.0F, 0.0F, this.xSize, this.ySize, TEX_W, TEX_H);

		// 左侧 5 枚开启态绿色拨杆 (图集 (274, 0, 29×17))
		for(int i = 0; i < 5; i++) {
			if(getSwitchState(i)) {
				Gui.func_146110_a(guiLeft + 24, guiTop + SWITCH_Y[i], 274.0F, 0.0F, 29, 17, TEX_W, TEX_H);
			}
		}

		// 右侧高压能量条 (空腔 234,18 16×67，图集 258,0 16×67)
		int pHeight = (int) (miner.power * 67L / Math.max(1L, miner.getMaxPower()));
		if(pHeight > 67) pHeight = 67;
		if(pHeight > 0) {
			Gui.func_146110_a(guiLeft + 234, guiTop + 85 - pHeight, 258.0F, (float) (67 - pHeight), 16, pHeight, TEX_W, TEX_H);
		}

		// 搜索按钮悬停轻微高亮
		if(inRect(mx, my, 200, 15, 16, 16)) {
			drawRect(guiLeft + 201, guiTop + 16, guiLeft + 215, guiTop + 30, 0x38FFFFFF);
			GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
		}

		// 4 条流体槽（右下水冷 7×52 底边 y=172，中间副产流体 7×52 底边 y=104）
		miner.tanks[0].renderTank(guiLeft + 236, guiTop + 172, this.zLevel, 7, 52);
		miner.tanks[1].renderTank(guiLeft + 245, guiTop + 172, this.zLevel, 7, 52);
		miner.tanks[2].renderTank(guiLeft + 71, guiTop + 104, this.zLevel, 7, 52);
		miner.tanks[3].renderTank(guiLeft + 80, guiTop + 104, this.zLevel, 7, 52);
	}
}
