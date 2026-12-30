package com.makentmgreatagain.corebound;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Locale;
import java.util.Random;

import org.lwjgl.input.Keyboard;
import org.lwjgl.opengl.GL11;

import cpw.mods.fml.common.eventhandler.EventPriority;
import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import cpw.mods.fml.common.gameevent.TickEvent;
import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import net.minecraft.block.Block;
import net.minecraft.block.material.Material;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.gui.GuiCreateWorld;
import net.minecraft.client.gui.GuiScreen;
import net.minecraft.client.gui.GuiTextField;
import net.minecraft.client.gui.ScaledResolution;
import net.minecraft.client.particle.EntityFX;
import net.minecraft.client.resources.I18n;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.util.MathHelper;
import net.minecraft.world.World;
import net.minecraft.world.WorldType;
import net.minecraftforge.client.event.EntityViewRenderEvent.FogColors;
import net.minecraftforge.client.event.EntityViewRenderEvent.FogDensity;
import net.minecraftforge.client.event.EntityViewRenderEvent.RenderFogEvent;
import net.minecraftforge.client.event.GuiScreenEvent;
import net.minecraftforge.client.event.RenderGameOverlayEvent;

/**
 * 「地心失联：落日七号（Corebound）」纯客户端氛围与深地遥测渲染处理器（严格 @SideOnly(Side.CLIENT)）：
 * <ul>
 *   <li>四层深度雾效平滑插值 + L3/L4 外核地磁暴微弱电磁辉光脉动；</li>
 *   <li>四层差异化空间粒子（L1 干热扬尘 / L2 幽蓝林伍德晶尘 / L3 石墨微尘与零星火星 / L4 升腾炽热余烬）；</li>
 *   <li>低频地心环境声景（岩层挤压闷响、远处热液嘶鸣、地幔低频轰鸣与地磁静电滋啦声）；</li>
 *   <li>右上角（FPS 下方）精简「深地环境遥测 HUD」，零遮挡小地图/聊天栏/便携大气检测仪。</li>
 * </ul>
 */
@SideOnly(Side.CLIENT)
public final class CoreboundClientHandler {

	private static float curR = 0.16F;
	private static float curG = 0.14F;
	private static float curB = 0.13F;
	private static float curFogFar = 84.0F;
	private static boolean initializedFog = false;

	private static final Random RAND = new Random();
	private static int ambientSoundCooldown = 120;
	private static int quakeRumbleCooldown = 0;
	private static int gasDetectCooldown = 0;
	private static float quakeShakeStrength = 0.0F;
	private static boolean quakeAngleInjected = false;
	private static EntityLivingBase quakeShakenEntity = null;
	private static float appliedYawOff, appliedPitchOff, appliedCamYawOff;
	private static World lastClientWorld = null;

	// ---- 创建世界界面默认存档名同步反射缓存 ----
	private static Field fSelectedIndex;
	private static Field fWorldNameBox;
	private static Field fLocalizedName;
	private static Method mUpdateFolderName;
	private static boolean createWorldReflInit = false;

	private static void ensureCreateWorldReflection() {
		if(createWorldReflInit) return;
		createWorldReflInit = true;
		try {
			for(Field f : GuiCreateWorld.class.getDeclaredFields()) {
				String n = f.getName();
				if(fSelectedIndex == null && f.getType() == int.class
						&& ("field_146331_K".equals(n) || "selectedIndex".equals(n))) {
					f.setAccessible(true);
					fSelectedIndex = f;
				} else if(fWorldNameBox == null && f.getType() == GuiTextField.class
						&& ("field_146333_g".equals(n) || "textboxWorldName".equals(n))) {
					f.setAccessible(true);
					fWorldNameBox = f;
				} else if(fLocalizedName == null && f.getType() == String.class
						&& ("field_146330_J".equals(n) || "localizedNewWorldText".equals(n))) {
					f.setAccessible(true);
					fLocalizedName = f;
				}
			}
			for(Method m : GuiCreateWorld.class.getDeclaredMethods()) {
				if(m.getParameterTypes().length == 0 && m.getReturnType() == void.class
						&& ("func_146314_g".equals(m.getName()) || "makeUseableName".equals(m.getName()))) {
					m.setAccessible(true);
					mUpdateFolderName = m;
					break;
				}
			}
		} catch(Throwable ignored) {}
	}

	/** 创建世界界面切换世界类型时，同步落日七号默认存档名（正常可见世界类型，无需 Shift+Alt）。 */
	@SubscribeEvent
	public void onCreateWorldButtonPost(GuiScreenEvent.ActionPerformedEvent.Post event) {
		if(event == null || !(event.gui instanceof GuiCreateWorld)) return;
		syncCoreboundDefaultWorldName((GuiCreateWorld) event.gui);
	}

	private static void syncCoreboundDefaultWorldName(GuiCreateWorld gui) {
		ensureCreateWorldReflection();
		if(fSelectedIndex == null || fWorldNameBox == null) return;
		try {
			int idx = fSelectedIndex.getInt(gui);
			GuiTextField box = (GuiTextField) fWorldNameBox.get(gui);
			if(box == null) return;
			WorldType wt = (idx >= 0 && idx < WorldType.worldTypes.length) ? WorldType.worldTypes[idx] : null;
			String vanillaDef = I18n.format("selectWorld.newWorld");
			String coreDef = I18n.format("generator.corebound");
			String cur = box.getText() == null ? "" : box.getText().trim();

			if(wt != null && wt == CoreboundMode.COREBOUND_SUNSET7) {
				if(cur.isEmpty() || cur.equals(vanillaDef) || cur.equals("New World") || cur.equals("新的世界")) {
					box.setText(coreDef);
					if(fLocalizedName != null) fLocalizedName.set(gui, coreDef);
					if(mUpdateFolderName != null) mUpdateFolderName.invoke(gui);
				}
			} else {
				if(cur.equals(coreDef) || cur.equals("Sunset-7 (Corebound)") || cur.equals("落日七号")) {
					box.setText(vanillaDef);
					if(fLocalizedName != null) fLocalizedName.set(gui, vanillaDef);
					if(mUpdateFolderName != null) mUpdateFolderName.invoke(gui);
				}
			}
		} catch(Throwable ignored) {}
	}

	@SubscribeEvent
	public void onClientTick(TickEvent.ClientTickEvent event) {
		if(event.phase != TickEvent.Phase.END) return;
		Minecraft mc = Minecraft.getMinecraft();
		if(mc == null || mc.theWorld == null || mc.thePlayer == null) {
			if(lastClientWorld != null) {
				lastClientWorld = null;
				CoreboundMode.clearClientSyncedState();
			}
			initializedFog = false;
			quakeShakeStrength = 0.0F;
			return;
		}
		if(mc.theWorld != lastClientWorld) {
			// 切换世界/服务器瞬间立即复位视觉状态，防止上一世界的雾效/震动残留到普通存档
			lastClientWorld = mc.theWorld;
			initializedFog = false;
			quakeShakeStrength = 0.0F;
			ambientSoundCooldown = 120;
			quakeRumbleCooldown = 0;
			gasDetectCooldown = 0;
		}
		if(!CoreboundMode.isCoreboundWorld(mc.theWorld)) {
			initializedFog = false;
			quakeShakeStrength = 0.0F;
			return;
		}
		if(mc.isGamePaused()) return;

		World world = mc.theWorld;
		EntityPlayer player = mc.thePlayer;
		float y = (float) player.posY;
		byte stormPhase = CoreboundMode.getClientStormPhase();
		byte shelterMode = CoreboundMode.getClientShelterMode();
		byte quakePhase = CoreboundMode.getClientQuakePhase();
		byte upwellPhase = CoreboundMode.getClientUpwellingPhase();
		boolean inDeepStorm = (stormPhase == CoreboundEnvironmentManager.STORM_ACTIVE
				&& y < 110.0F && shelterMode == CoreboundEnvironmentManager.SHELTER_OUTDOOR);
		boolean inL4Upwelling = (y < 54.0F && (upwellPhase == CoreboundPhenomenaManager.UPWELL_ACTIVE
				|| upwellPhase == CoreboundPhenomenaManager.UPWELL_WARN));

		// 平滑阻尼更新强沉浸地震晃动包络（随本轮随机震级缩放，气密室内减弱 30%）
		float qIntensity = MathHelper.clamp_float(CoreboundMode.getClientQuakeIntensity(), 0.35F, 1.55F);
		float targetShake = 0.0F;
		if(quakePhase == CoreboundPhenomenaManager.QUAKE_P_WAVE) {
			targetShake = 0.22F * qIntensity;
		} else if(quakePhase == CoreboundPhenomenaManager.QUAKE_MAIN_SHOCK) {
			float surge = 0.82F + 0.28F * MathHelper.sin(player.ticksExisted * 0.24F);
			targetShake = ((shelterMode == CoreboundEnvironmentManager.SHELTER_ROOM) ? 0.70F : 1.00F) * qIntensity * surge;
		}
		quakeShakeStrength += (targetShake - quakeShakeStrength) * 0.16F;
		if(quakeShakeStrength < 0.005F && targetShake == 0.0F) quakeShakeStrength = 0.0F;

		// 1) 四层深度雾效目标计算
		float targetR, targetG, targetB, targetFar;
		if(y >= 175.0F) {
			// L1 上地壳：高温干燥气穴暖炭尘雾
			targetR = 0.15F; targetG = 0.13F; targetB = 0.12F; targetFar = 84.0F;
		} else if(y >= 110.0F) {
			// L2 中地壳：幽蓝林伍德石与热液微雾
			float t = (y - 110.0F) / 65.0F;
			targetR = lerp(0.08F, 0.12F, t);
			targetG = lerp(0.13F, 0.15F, t);
			targetB = lerp(0.22F, 0.19F, t);
			targetFar = 74.0F;
		} else if(y >= 48.0F) {
			// L3 下地壳：暗青石墨页岩高压裂谷雾
			targetR = 0.09F; targetG = 0.11F; targetB = 0.13F; targetFar = 68.0F;
		} else {
			// L4 核幔边界：炽红地幔余晖热雾
			float t = MathHelper.clamp_float(y / 48.0F, 0.0F, 1.0F);
			targetR = lerp(0.27F, 0.15F, t);
			targetG = lerp(0.07F, 0.09F, t);
			targetB = lerp(0.04F, 0.08F, t);
			targetFar = 58.0F;
		}

		// L4 外核对流热涌期：炽红热光增强（仅 L4 生效）
		if(inL4Upwelling) {
			float pulse = 0.5F + 0.5F * MathHelper.sin(player.ticksExisted * 0.12F);
			float gain = (upwellPhase == CoreboundPhenomenaManager.UPWELL_ACTIVE) ? 1.0F : 0.45F;
			targetR = Math.min(0.46F, targetR + (0.12F + 0.05F * pulse) * gain);
			targetG = Math.min(0.24F, targetG + 0.04F * gain);
			targetFar = Math.min(targetFar, upwellPhase == CoreboundPhenomenaManager.UPWELL_ACTIVE ? 46.0F : 54.0F);
		}

		// 地磁暴期间 L3/L4 野外略微叠加紫红电磁脉冲雾（不闪烁 HUD/屏边）
		if(inDeepStorm) {
			float pulse = 0.5F + 0.5F * MathHelper.sin(player.ticksExisted * 0.18F);
			targetR = Math.min(0.45F, targetR + 0.07F * pulse);
			targetB = Math.min(0.45F, targetB + 0.10F * pulse);
			targetFar = Math.min(targetFar, 50.0F);
		}

		if(!initializedFog) {
			curR = targetR; curG = targetG; curB = targetB; curFogFar = targetFar;
			initializedFog = true;
		} else {
			curR += (targetR - curR) * 0.06F;
			curG += (targetG - curG) * 0.06F;
			curB += (targetB - curB) * 0.06F;
			curFogFar += (targetFar - curFogFar) * 0.06F;
		}

		// 2) 四层差异化空间粒子（纯自定义精确 RGB EntityFX 微粒，告别原版 reddust 偏色，零卡顿）
		spawnAmbientLayerParticles(mc, world, player, y, inDeepStorm);

		// 3) 深地自然现象专项视觉与声景（地震落尘地鸣 / L4 外核热涌火星 / L2 黑烟囱喷柱 / 遥测仪高压气囊漏气听诊 / 高温热浪蒸腾）
		tickQuakeClientEffects(mc, world, player, quakePhase, qIntensity);
		if(inL4Upwelling) {
			spawnL4UpwellingEmbers(mc, world, player, upwellPhase == CoreboundPhenomenaManager.UPWELL_ACTIVE);
		}
		if(CoreboundMode.getClientTempC() >= 150) {
			spawnFloorHeatShimmer(mc, world, player, CoreboundMode.getClientTempC());
		}
		if(y >= 100.0F && y <= 185.0F && (player.ticksExisted % 6) == 0) {
			tickNearbyVentPlumeVisuals(world, player);
		}
		tickHeldGasPocketAcousticDetector(world, player);

		// 4) 低频地下环境声景（每 9~18 秒随机触发一次克制低频环境音）
		tickAmbientSubterraneanSound(world, player, y, inDeepStorm);
	}

	private static void tickQuakeClientEffects(Minecraft mc, World world, EntityPlayer player, byte quakePhase, float qIntensity) {
		if(quakePhase == CoreboundPhenomenaManager.QUAKE_CALM) {
			quakeRumbleCooldown = 0;
			return;
		}
		boolean mainShock = (quakePhase == CoreboundPhenomenaManager.QUAKE_MAIN_SHOCK);
		// 顶板落尘微粒（随本轮震级增减）
		int dustCount = mainShock ? Math.max(2, Math.round(5.0F * qIntensity)) : Math.max(1, Math.round(2.0F * qIntensity));
		for(int i = 0; i < dustCount; i++) {
			double px = player.posX + (RAND.nextDouble() - 0.5D) * 16.0D;
			double py = player.posY + 2.5D + RAND.nextDouble() * 5.0D;
			double pz = player.posZ + (RAND.nextDouble() - 0.5D) * 16.0D;
			int bx = MathHelper.floor_double(px);
			int by = MathHelper.floor_double(py);
			int bz = MathHelper.floor_double(pz);
			if(by > 5 && by < 250 && world.isAirBlock(bx, by, bz)) {
				mc.effectRenderer.addEffect(new EntityCoreboundDustFX(world, px, py, pz,
						(RAND.nextDouble() - 0.5D) * 0.03D, -0.08D - RAND.nextDouble() * 0.06D, (RAND.nextDouble() - 0.5D) * 0.03D,
						0.62F, 0.58F, 0.52F, mainShock ? 0.65F : 0.48F, 36, false));
			}
		}

		// 低沉地鸣声景（随本轮震级调音量与间隔）
		if(quakeRumbleCooldown > 0) {
			quakeRumbleCooldown--;
			return;
		}
		if(mainShock) {
			quakeRumbleCooldown = Math.max(12, Math.round((22 - 6 * qIntensity)) + RAND.nextInt(12));
			world.playSound(player.posX, player.posY - 1.5D, player.posZ, "mob.enderdragon.growl",
					Math.min(0.85F, 0.45F * qIntensity), 0.40F + RAND.nextFloat() * 0.14F, false);
			world.playSound(player.posX + (RAND.nextDouble() - 0.5D) * 8.0D, player.posY, player.posZ + (RAND.nextDouble() - 0.5D) * 8.0D,
					"dig.stone", Math.min(1.0F, 0.65F * qIntensity), 0.35F + RAND.nextFloat() * 0.12F, false);
		} else {
			quakeRumbleCooldown = 36 + RAND.nextInt(24);
			world.playSound(player.posX, player.posY - 2.0D, player.posZ, "ambient.cave.cave",
					Math.min(0.65F, 0.38F * qIntensity), 0.48F + RAND.nextFloat() * 0.10F, false);
		}
	}

	/** 高温区（≥150℃）地面蒸腾热浪微丝：无需盯 HUD 也能一眼感受到炽热岩面的热辐射。 */
	private static void spawnFloorHeatShimmer(Minecraft mc, World world, EntityPlayer player, int tempC) {
		int attempts = tempC >= 260 ? 5 : 2;
		for(int i = 0; i < attempts; i++) {
			double px = player.posX + (RAND.nextDouble() - 0.5D) * 14.0D;
			double pz = player.posZ + (RAND.nextDouble() - 0.5D) * 14.0D;
			int bx = MathHelper.floor_double(px);
			int by = MathHelper.floor_double(player.posY) + RAND.nextInt(5) - 2;
			int bz = MathHelper.floor_double(pz);
			if(by <= 5 || by >= 250) continue;
			if(world.isAirBlock(bx, by, bz) && !world.isAirBlock(bx, by - 1, bz)) {
				boolean hot = tempC >= 260;
				mc.effectRenderer.addEffect(new EntityCoreboundDustFX(world,
						px, by + 0.08D, pz,
						(RAND.nextDouble() - 0.5D) * 0.012D,
						(hot ? 0.065D : 0.042D) + RAND.nextDouble() * 0.025D,
						(RAND.nextDouble() - 0.5D) * 0.012D,
						1.00F, hot ? 0.62F : 0.80F, hot ? 0.25F : 0.55F,
						hot ? 0.42F : 0.32F, 22, true));
			}
		}
	}

	private static void spawnL4UpwellingEmbers(Minecraft mc, World world, EntityPlayer player, boolean active) {
		int count = active ? 8 : 3;
		for(int i = 0; i < count; i++) {
			double px = player.posX + (RAND.nextDouble() - 0.5D) * 26.0D;
			double py = Math.max(7.0D, player.posY - 6.0D + RAND.nextDouble() * 14.0D);
			double pz = player.posZ + (RAND.nextDouble() - 0.5D) * 26.0D;
			int bx = MathHelper.floor_double(px);
			int by = MathHelper.floor_double(py);
			int bz = MathHelper.floor_double(pz);
			if(by <= 5 || by >= 56 || !world.isAirBlock(bx, by, bz)) continue;
			mc.effectRenderer.addEffect(new EntityCoreboundDustFX(world, px, py, pz,
					(RAND.nextDouble() - 0.5D) * 0.035D,
					(active ? 0.095D : 0.045D) + RAND.nextDouble() * 0.05D,
					(RAND.nextDouble() - 0.5D) * 0.035D,
					1.00F, 0.36F + RAND.nextFloat() * 0.38F, 0.08F,
					active ? 0.62F : 0.46F, active ? 52 : 38, true));
		}
		if(active && (player.ticksExisted % 55) == 0) {
			world.playSound(player.posX, Math.max(8.0D, player.posY - 4.0D), player.posZ,
					"liquid.lava", 0.52F, 0.38F + RAND.nextFloat() * 0.12F, false);
		}
	}

	private static void tickNearbyVentPlumeVisuals(World world, EntityPlayer player) {
		long wt = world.getTotalWorldTime();
		int px = MathHelper.floor_double(player.posX);
		int py = MathHelper.floor_double(player.posY);
		int pz = MathHelper.floor_double(player.posZ);
		for(int dx = -9; dx <= 9; dx++) {
			for(int dz = -9; dz <= 9; dz++) {
				int vx = px + dx;
				int vz = pz + dz;
				int phase = CoreboundPhenomenaManager.getVentEruptionPhase(wt, vx, vz);
				if(phase != CoreboundPhenomenaManager.VENT_ERUPTING) continue;
				for(int dy = -4; dy <= 4; dy++) {
					int vy = py + dy;
					if(vy < 100 || vy > 180) continue;
					if(world.getBlock(vx, vy, vz) != CoreboundBlocks.supercritical_vent) continue;
					if(CoreboundPhenomenaManager.isVentCapped(world, vx, vy, vz)) continue;
					for(int s = 0; s < 3; s++) {
						world.spawnParticle("cloud",
								vx + 0.25D + RAND.nextDouble() * 0.5D,
								vy + 1.15D + RAND.nextDouble() * 1.4D,
								vz + 0.25D + RAND.nextDouble() * 0.5D,
								(RAND.nextDouble() - 0.5D) * 0.05D, 0.45D + RAND.nextDouble() * 0.25D, (RAND.nextDouble() - 0.5D) * 0.05D);
					}
					if(RAND.nextInt(2) == 0) {
						world.spawnParticle("flame",
								vx + 0.3D + RAND.nextDouble() * 0.4D,
								vy + 1.1D,
								vz + 0.3D + RAND.nextDouble() * 0.4D,
								(RAND.nextDouble() - 0.5D) * 0.04D, 0.32D + RAND.nextDouble() * 0.14D, (RAND.nextDouble() - 0.5D) * 0.04D);
					}
				}
			}
		}
	}

	/** 手持随身大气分析仪或深地环境遥测仪靠近未挖掘的高压瓦斯气囊时，发出高频细微漏气预警音与微弱气丝。 */
	private static void tickHeldGasPocketAcousticDetector(World world, EntityPlayer player) {
		if(gasDetectCooldown > 0) {
			gasDetectCooldown--;
			return;
		}
		ItemStack held = player.getHeldItem();
		if(held == null) return;
		Item item = held.getItem();
		if(item != CoreboundBlocks.telemetry_meter && item != com.makentmgreatagain.init.ModItems.atmosphere_detector) {
			return;
		}
		gasDetectCooldown = 22;
		int px = MathHelper.floor_double(player.posX);
		int py = MathHelper.floor_double(player.posY + 1.0D);
		int pz = MathHelper.floor_double(player.posZ);

		for(int dx = -4; dx <= 4; dx++) {
			for(int dy = -2; dy <= 2; dy++) {
				int wy = py + dy;
				if(wy < 48 || wy > 250) continue;
				for(int dz = -4; dz <= 4; dz++) {
					int wx = px + dx;
					int wz = pz + dz;
					Block b = world.getBlock(wx, wy, wz);
					if(CoreboundPhenomenaManager.isDeterministicGasPocket(wx, wy, wz, b)) {
						world.playSound(wx + 0.5D, wy + 0.5D, wz + 0.5D, "random.fizz", 0.32F, 1.85F + RAND.nextFloat() * 0.15F, false);
						world.spawnParticle("smoke", wx + 0.5D, wy + 0.5D, wz + 0.5D,
								(RAND.nextDouble() - 0.5D) * 0.05D, 0.04D, (RAND.nextDouble() - 0.5D) * 0.05D);
						return;
					}
				}
			}
		}
	}

	/**
	 * 强沉浸构造地震镜头摇晃（RenderTick START 叠加差值 + END 精准减去差值）：
	 * 完整保留帧内鼠标转向增量（绝不锁死准星）、零永久漂移、零 GL11 调用，气密室内自动衰减 30%。
	 */
	@SubscribeEvent
	public void onRenderTickQuakeShake(TickEvent.RenderTickEvent event) {
		if(event == null) return;
		Minecraft mc = Minecraft.getMinecraft();
		if(mc == null || mc.theWorld == null || mc.renderViewEntity == null) {
			quakeAngleInjected = false;
			quakeShakenEntity = null;
			return;
		}
		EntityLivingBase view = mc.renderViewEntity;
		if(event.phase == TickEvent.Phase.START) {
			quakeAngleInjected = false;
			quakeShakenEntity = null;
			if(quakeShakeStrength <= 0.005F || mc.isGamePaused() || !CoreboundMode.isCoreboundWorld(mc.theWorld)) {
				return;
			}
			float t = view.ticksExisted + event.renderTickTime;
			float s = quakeShakeStrength;
			float wantPitch = (MathHelper.sin(t * 1.42F + 0.7F) * 1.35F + MathHelper.cos(t * 2.75F) * 0.65F) * s;
			float wantYaw   = (MathHelper.cos(t * 1.15F + 1.4F) * 1.65F + MathHelper.sin(t * 2.40F) * 0.75F) * s;

			// 仅施加并记录差值，END 时减去同样差值，从而 100% 保留期间玩家鼠标转动量
			appliedYawOff = wantYaw;
			float clampedPitch = MathHelper.clamp_float(view.rotationPitch + wantPitch, -89.5F, 89.5F);
			appliedPitchOff = clampedPitch - view.rotationPitch;

			view.rotationYaw += appliedYawOff;
			view.prevRotationYaw += appliedYawOff;
			view.rotationPitch += appliedPitchOff;
			view.prevRotationPitch += appliedPitchOff;

			appliedCamYawOff = 0.0F;
			if(view instanceof EntityPlayer) {
				EntityPlayer ep = (EntityPlayer) view;
				appliedCamYawOff = (MathHelper.sin(t * 0.92F) * 0.14F + MathHelper.sin(t * 2.05F) * 0.08F) * s;
				ep.cameraYaw += appliedCamYawOff;
				ep.prevCameraYaw += appliedCamYawOff;
			}
			quakeShakenEntity = view;
			quakeAngleInjected = true;
		} else if(event.phase == TickEvent.Phase.END && quakeAngleInjected) {
			if(view == quakeShakenEntity) {
				view.rotationYaw -= appliedYawOff;
				view.prevRotationYaw -= appliedYawOff;
				view.rotationPitch = MathHelper.clamp_float(view.rotationPitch - appliedPitchOff, -90.0F, 90.0F);
				view.prevRotationPitch = MathHelper.clamp_float(view.prevRotationPitch - appliedPitchOff, -90.0F, 90.0F);
				if(view instanceof EntityPlayer) {
					EntityPlayer ep = (EntityPlayer) view;
					ep.cameraYaw -= appliedCamYawOff;
					ep.prevCameraYaw -= appliedCamYawOff;
				}
			}
			quakeAngleInjected = false;
			quakeShakenEntity = null;
		}
	}

	private static void spawnAmbientLayerParticles(Minecraft mc, World world, EntityPlayer player, float y, boolean inDeepStorm) {
		int attempts = (y < 48.0F) ? 4 : 3;
		for(int i = 0; i < attempts; i++) {
			double px = player.posX + (RAND.nextDouble() - 0.5D) * 20.0D;
			double py = player.posY + (RAND.nextDouble() - 0.35D) * 12.0D;
			double pz = player.posZ + (RAND.nextDouble() - 0.5D) * 20.0D;
			int bx = MathHelper.floor_double(px);
			int by = MathHelper.floor_double(py);
			int bz = MathHelper.floor_double(pz);
			if(by <= 5 || by >= 250 || !world.isAirBlock(bx, by, bz)) continue;

			if(y >= 175.0F) {
				// L1：克制暖灰干燥岩尘微粒
				if(RAND.nextInt(3) == 0) {
					mc.effectRenderer.addEffect(new EntityCoreboundDustFX(world, px, py, pz,
							(RAND.nextDouble() - 0.5D) * 0.008D, -0.004D, (RAND.nextDouble() - 0.5D) * 0.008D,
							0.72F, 0.67F, 0.58F, 0.45F, 55, false));
				}
			} else if(y >= 110.0F) {
				// L2：真实发光青蓝林伍德晶尘微光 + 偶发微量热汽
				if(RAND.nextInt(2) == 0) {
					mc.effectRenderer.addEffect(new EntityCoreboundDustFX(world, px, py, pz,
							(RAND.nextDouble() - 0.5D) * 0.010D, 0.006D + RAND.nextDouble() * 0.008D, (RAND.nextDouble() - 0.5D) * 0.010D,
							0.24F, 0.78F, 0.98F, 0.42F, 65, true));
				} else if(RAND.nextInt(7) == 0) {
					world.spawnParticle("smoke", px, py, pz, 0.0D, 0.025D, 0.0D);
				}
			} else if(y >= 48.0F) {
				// L3：深冷石墨浮灰 + 偶发暗红热火星
				if(RAND.nextInt(3) == 0) {
					mc.effectRenderer.addEffect(new EntityCoreboundDustFX(world, px, py, pz,
							(RAND.nextDouble() - 0.5D) * 0.010D, 0.008D, (RAND.nextDouble() - 0.5D) * 0.010D,
							0.42F, 0.48F, 0.54F, 0.45F, 55, false));
				} else if(RAND.nextInt(14) == 0) {
					mc.effectRenderer.addEffect(new EntityCoreboundDustFX(world, px, py, pz,
							(RAND.nextDouble() - 0.5D) * 0.014D, 0.022D, (RAND.nextDouble() - 0.5D) * 0.014D,
							0.96F, 0.46F, 0.14F, 0.38F, 40, true));
				}
			} else {
				// L4：满空缓慢升腾炽热余烬火星与深灰热烟
				if(RAND.nextInt(2) == 0) {
					mc.effectRenderer.addEffect(new EntityCoreboundDustFX(world, px, py, pz,
							(RAND.nextDouble() - 0.5D) * 0.018D, 0.028D + RAND.nextDouble() * 0.022D, (RAND.nextDouble() - 0.5D) * 0.018D,
							1.00F, 0.52F + RAND.nextFloat() * 0.30F, 0.12F, 0.46F, 48, true));
				} else {
					world.spawnParticle("smoke", px, py, pz, 0.0D, 0.025D, 0.0D);
				}
			}

			// 外核地磁暴活跃期：偶发真实电紫微闪火花
			if(inDeepStorm && RAND.nextInt(4) == 0) {
				mc.effectRenderer.addEffect(new EntityCoreboundDustFX(world, px, py, pz,
						(RAND.nextDouble() - 0.5D) * 0.04D, (RAND.nextDouble() - 0.5D) * 0.04D, (RAND.nextDouble() - 0.5D) * 0.04D,
						0.74F, 0.32F, 1.00F, 0.48F, 18, true));
			}
		}
	}

	/** 轻量精确 RGB 微尘/晶尘/余烬粒子（零贴图依赖、自发光可选、永不偏色）。 */
	@SideOnly(Side.CLIENT)
	private static final class EntityCoreboundDustFX extends EntityFX {
		private final boolean fullbright;

		EntityCoreboundDustFX(World world, double x, double y, double z,
				double vx, double vy, double vz,
				float r, float g, float b, float scale, int maxAge, boolean fullbright) {
			super(world, x, y, z, 0.0D, 0.0D, 0.0D);
			this.motionX = vx;
			this.motionY = vy;
			this.motionZ = vz;
			this.particleRed = r;
			this.particleGreen = g;
			this.particleBlue = b;
			this.particleScale = scale;
			this.particleMaxAge = maxAge;
			this.noClip = true;
			this.fullbright = fullbright;
			this.setParticleTextureIndex(0);
		}

		@Override
		public int getBrightnessForRender(float partialTicks) {
			return this.fullbright ? 0xF000F0 : super.getBrightnessForRender(partialTicks);
		}

		@Override
		public void onUpdate() {
			this.prevPosX = this.posX;
			this.prevPosY = this.posY;
			this.prevPosZ = this.posZ;
			if(this.particleAge++ >= this.particleMaxAge) {
				this.setDead();
				return;
			}
			this.moveEntity(this.motionX, this.motionY, this.motionZ);
			this.motionX *= 0.98D;
			this.motionZ *= 0.98D;
		}
	}

	private static void tickAmbientSubterraneanSound(World world, EntityPlayer player, float y, boolean inDeepStorm) {
		ambientSoundCooldown--;
		if(ambientSoundCooldown > 0) return;

		if(inDeepStorm) {
			ambientSoundCooldown = 45 + RAND.nextInt(55);
			world.playSound(player.posX, player.posY, player.posZ, "random.fizz",
					0.16F, 1.55F + RAND.nextFloat() * 0.35F, false);
			return;
		}

		ambientSoundCooldown = 180 + RAND.nextInt(220);
		double sx = player.posX + (RAND.nextDouble() - 0.5D) * 14.0D;
		double sy = player.posY + (RAND.nextDouble() - 0.5D) * 6.0D;
		double sz = player.posZ + (RAND.nextDouble() - 0.5D) * 14.0D;

		if(y >= 175.0F) {
			world.playSound(sx, sy, sz, "ambient.cave.cave", 0.18F, 0.58F + RAND.nextFloat() * 0.12F, false);
		} else if(y >= 110.0F) {
			world.playSound(sx, sy, sz, "random.fizz", 0.12F, 0.48F + RAND.nextFloat() * 0.18F, false);
		} else if(y >= 48.0F) {
			world.playSound(sx, sy, sz, "dig.stone", 0.22F, 0.38F + RAND.nextFloat() * 0.10F, false);
		} else {
			world.playSound(sx, sy, sz, "liquid.lava", 0.26F, 0.45F + RAND.nextFloat() * 0.15F, false);
		}
	}

	@SubscribeEvent(priority = EventPriority.LOW)
	public void onFogColors(FogColors event) {
		if(event == null || event.entity == null || event.entity.worldObj == null) return;
		if(!CoreboundMode.isCoreboundWorld(event.entity.worldObj)) return;
		if(event.entity instanceof EntityPlayer && ((EntityPlayer) event.entity).isInsideOfMaterial(Material.lava)) {
			return;
		}
		event.red = curR;
		event.green = curG;
		event.blue = curB;
	}

	@SubscribeEvent(priority = EventPriority.LOW)
	public void onFogDensity(FogDensity event) {
		if(event == null || event.entity == null || event.entity.worldObj == null) return;
		if(!CoreboundMode.isCoreboundWorld(event.entity.worldObj)) return;
		if(event.entity instanceof EntityPlayer && ((EntityPlayer) event.entity).isInsideOfMaterial(Material.lava)) {
			return;
		}
		// 仅当 Core Profile 渲染后端（如未桥接 glFogi 的环境）无法直接写线性雾时，用 Forge FogDensity 兜底
		if(com.makentmgreatagain.client.ClientFogCompat.isDirectFogUnavailable()) {
			float far = Math.max(16.0F, curFogFar);
			event.density = 1.65F / far;
			event.setCanceled(true);
		}
	}

	@SubscribeEvent(priority = EventPriority.LOW)
	public void onRenderFog(RenderFogEvent event) {
		if(event == null || event.entity == null || event.entity.worldObj == null) return;
		if(!CoreboundMode.isCoreboundWorld(event.entity.worldObj)) return;
		if(event.fogMode < 0) return;
		if(event.entity instanceof EntityPlayer && ((EntityPlayer) event.entity).isInsideOfMaterial(Material.lava)) {
			return;
		}
		float far = Math.min(event.farPlaneDistance, curFogFar);
		float start = far * 0.20F;
		com.makentmgreatagain.client.ClientFogCompat.setLinearFog(start, far);
	}

	/**
	 * 右上角（FPS 栏下方）精简「深地环境遥测 HUD」：
	 * 避开左上角小地图、左下角聊天栏与右下角便携大气检测仪。
	 */
	@SubscribeEvent
	public void onRenderTelemetryHud(RenderGameOverlayEvent.Post event) {
		if(event.type != RenderGameOverlayEvent.ElementType.HOTBAR) return;
		Minecraft mc = Minecraft.getMinecraft();
		if(mc == null || mc.theWorld == null || mc.thePlayer == null || mc.gameSettings.showDebugInfo) return;
		if(!CoreboundMode.isCoreboundWorld(mc.theWorld)) return;
		if(!ItemCoreboundTelemetry.hasTelemetryInInventory(mc.thePlayer)) return;

		EntityPlayer player = mc.thePlayer;
		int layer = CoreboundMode.getLayerAtY(MathHelper.floor_double(player.posY));
		int depthKm = CoreboundEnvironmentManager.computeSimulatedDepthKm(player.posY);

		int tempC = CoreboundMode.getClientTempC();
		float bar = CoreboundMode.getClientPressureBar();
		byte stormPhase = CoreboundMode.getClientStormPhase();
		int stormSec = CoreboundMode.getClientStormSeconds();
		byte quakePhase = CoreboundMode.getClientQuakePhase();
		int quakeSec = CoreboundMode.getClientQuakeSeconds();
		int fissureSec = CoreboundMode.getClientFissureSeconds();
		byte upwellPhase = CoreboundMode.getClientUpwellingPhase();
		int upwellSec = CoreboundMode.getClientUpwellingSeconds();

		ArrayList<String> lines = new ArrayList<String>(6);
		ArrayList<Integer> colors = new ArrayList<Integer>(6);

		// 行 1：深度层名 + 模拟地心深度
		String layerName = I18n.format("mnga.corebound.layer." + layer);
		lines.add(String.format(Locale.US, "%s (-%d km)", layerName, Integer.valueOf(depthKm)));
		int layerColor = layer == 1 ? 0xD8CFC0 : (layer == 2 ? 0x66CCFF : (layer == 3 ? 0x8AA8B8 : 0xFF7744));
		colors.add(Integer.valueOf(layerColor));

		// 行 2：环境温度 + 静压/舱压
		String barFmt = bar < 1.0F ? "%.2f" : "%.1f";
		lines.add(String.format(Locale.US, "%s: %d\u00B0C | %s: " + barFmt + " bar",
				I18n.format("mnga.corebound.hud.temp"), Integer.valueOf(tempC),
				I18n.format("mnga.corebound.hud.pressure"), Float.valueOf(bar)));
		int tempColor = tempC >= 240 ? 0xFF4444 : (tempC >= 125 ? 0xFF9933 : (tempC >= 75 ? 0xFFDD55 : 0x88EE88));
		colors.add(Integer.valueOf(tempColor));

		// 行 3（条件）：外核地磁暴状态（常亮稳态色，不闪烁）
		if(stormPhase == CoreboundEnvironmentManager.STORM_ACTIVE) {
			lines.add(I18n.format("mnga.corebound.hud.storm_active", Integer.valueOf(stormSec)));
			colors.add(Integer.valueOf(0xEE77FF));
		} else if(stormPhase == CoreboundEnvironmentManager.STORM_WARN) {
			lines.add(I18n.format("mnga.corebound.hud.storm_warn", Integer.valueOf(stormSec)));
			colors.add(Integer.valueOf(0xFFCC33));
		}

		// 行 4（条件）：深地构造地震（带随机模拟里氏震级）& 震后裂隙释气红利
		if(quakePhase == CoreboundPhenomenaManager.QUAKE_MAIN_SHOCK) {
			float mag = CoreboundPhenomenaManager.computeSimulatedMagnitude(CoreboundMode.getClientQuakeIntensity());
			lines.add(String.format(Locale.US, "%s M%.1f (%ds)",
					I18n.format("mnga.corebound.hud.quake_active_label"), Float.valueOf(mag), Integer.valueOf(quakeSec)));
			colors.add(Integer.valueOf((player.ticksExisted / 6) % 2 == 0 ? 0xFF4444 : 0xFF9944));
		} else if(quakePhase == CoreboundPhenomenaManager.QUAKE_P_WAVE) {
			float mag = CoreboundPhenomenaManager.computeSimulatedMagnitude(CoreboundMode.getClientQuakeIntensity());
			lines.add(String.format(Locale.US, "%s M%.1f (%ds)",
					I18n.format("mnga.corebound.hud.quake_warn_label"), Float.valueOf(mag), Integer.valueOf(quakeSec)));
			colors.add(Integer.valueOf(0xFFCC33));
		}
		if(fissureSec > 0) {
			lines.add(I18n.format("mnga.corebound.hud.fissure_bonus", Integer.valueOf(fissureSec)));
			colors.add(Integer.valueOf(0x66FF99));
		}

		// 行 5（条件，仅 L4 附近显示）：外核对流热涌
		if(player.posY < 58.0D) {
			if(upwellPhase == CoreboundPhenomenaManager.UPWELL_ACTIVE) {
				lines.add(I18n.format("mnga.corebound.hud.upwelling_active", Integer.valueOf(upwellSec)));
				colors.add(Integer.valueOf((player.ticksExisted / 8) % 2 == 0 ? 0xFF5522 : 0xFFAA33));
			} else if(upwellPhase == CoreboundPhenomenaManager.UPWELL_WARN) {
				lines.add(I18n.format("mnga.corebound.hud.upwelling_warn", Integer.valueOf(upwellSec)));
				colors.add(Integer.valueOf(0xFFAA44));
			}
		}

		// 与右下角「随身大气分析仪」完全统一：HBM 原生极简暗底框 + 1px 细边 + 1:1 清晰字体
		ScaledResolution res = event.resolution;
		int maxW = 0;
		for(int i = 0; i < lines.size(); i++) {
			int w = mc.fontRenderer.getStringWidth(lines.get(i));
			if(w > maxW) maxW = w;
		}
		int boxH = lines.size() * 10 + 4;
		int x = Math.max(6, res.getScaledWidth() - maxW - 8);
		int y = 6;
		Gui.drawRect(x - 3, y - 2, x + maxW + 4, y + boxH, 0x80000000);
		Gui.drawRect(x - 4, y - 3, x + maxW + 5, y - 2, 0xAA4A5560);
		Gui.drawRect(x - 4, y + boxH, x + maxW + 5, y + boxH + 1, 0xAA4A5560);
		Gui.drawRect(x - 4, y - 2, x - 3, y + boxH, 0xAA4A5560);
		Gui.drawRect(x + maxW + 4, y - 2, x + maxW + 5, y + boxH, 0xAA4A5560);
		for(int i = 0; i < lines.size(); i++) {
			mc.fontRenderer.drawStringWithShadow(lines.get(i), x, y + i * 10, colors.get(i).intValue());
		}
		GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
	}

	private static float lerp(float a, float b, float t) {
		return a + (b - a) * t;
	}
}
