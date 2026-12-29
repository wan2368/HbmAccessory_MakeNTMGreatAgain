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
import net.minecraft.block.material.Material;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.gui.GuiCreateWorld;
import net.minecraft.client.gui.GuiScreen;
import net.minecraft.client.gui.GuiTextField;
import net.minecraft.client.gui.ScaledResolution;
import net.minecraft.client.particle.EntityFX;
import net.minecraft.client.resources.I18n;
import net.minecraft.entity.player.EntityPlayer;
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
	private static float stormFlickerAlpha = 0.0F;
	private static World lastClientWorld = null;

	// ---- 创建世界界面 Shift+Alt 隐藏世界类型解锁反射缓存 ----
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

	/**
	 * 监听创建世界界面世界类型按钮（id=5）：
	 * 只有同时按住 Shift + Alt 点击时才解锁并直接切至「落日七号」，普通点击完全隐藏跳过。
	 */
	@SubscribeEvent
	public void onCreateWorldInit(GuiScreenEvent.InitGuiEvent.Post event) {
		if(event != null && event.gui instanceof GuiCreateWorld) {
			// 每次打开创建世界界面强制锁定隐藏，防止异常跳转导致 Shift+Alt 标志残留
			CoreboundMode.setClientGuiShiftAltActive(false);
		}
	}

	@SubscribeEvent
	public void onCreateWorldButtonPre(GuiScreenEvent.ActionPerformedEvent.Pre event) {
		if(event == null || !(event.gui instanceof GuiCreateWorld) || event.button == null) return;
		if(event.button.id != 5) {
			CoreboundMode.setClientGuiShiftAltActive(false);
			return;
		}
		boolean shift = GuiScreen.isShiftKeyDown();
		boolean alt = Keyboard.isKeyDown(Keyboard.KEY_LMENU) || Keyboard.isKeyDown(Keyboard.KEY_RMENU);
		if(shift && alt && CoreboundMode.COREBOUND_SUNSET7 != null) {
			CoreboundMode.setClientGuiShiftAltActive(true);
			ensureCreateWorldReflection();
			if(fSelectedIndex != null) {
				try {
					int curIdx = fSelectedIndex.getInt(event.gui);
					int targetId = CoreboundMode.COREBOUND_SUNSET7.getWorldTypeID();
					// 若当前尚未选中落日七号，将索引预置到 targetId - 1，令原版 ++selectedIndex 一步精准落到落日七号
					if(curIdx != targetId) {
						fSelectedIndex.setInt(event.gui, targetId - 1);
					}
				} catch(Throwable ignored) {}
			}
		} else {
			CoreboundMode.setClientGuiShiftAltActive(false);
		}
	}

	@SubscribeEvent
	public void onCreateWorldButtonPost(GuiScreenEvent.ActionPerformedEvent.Post event) {
		if(event == null || !(event.gui instanceof GuiCreateWorld)) return;
		CoreboundMode.setClientGuiShiftAltActive(false);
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
			stormFlickerAlpha = 0.0F;
			return;
		}
		if(mc.theWorld != lastClientWorld) {
			// 切换世界/服务器瞬间立即复位视觉状态，防止上一世界的雾效/闪屏残留到普通存档
			lastClientWorld = mc.theWorld;
			initializedFog = false;
			stormFlickerAlpha = 0.0F;
			ambientSoundCooldown = 120;
		}
		if(!CoreboundMode.isCoreboundWorld(mc.theWorld)) {
			initializedFog = false;
			stormFlickerAlpha = 0.0F;
			return;
		}
		if(mc.isGamePaused()) return;

		World world = mc.theWorld;
		EntityPlayer player = mc.thePlayer;
		float y = (float) player.posY;
		byte stormPhase = CoreboundMode.getClientStormPhase();
		byte shelterMode = CoreboundMode.getClientShelterMode();
		boolean inDeepStorm = (stormPhase == CoreboundEnvironmentManager.STORM_ACTIVE
				&& y < 110.0F && shelterMode == CoreboundEnvironmentManager.SHELTER_OUTDOOR);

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

		// 地磁暴期间 L3/L4 野外略微叠加紫红电磁脉冲雾
		if(inDeepStorm) {
			float pulse = 0.5F + 0.5F * MathHelper.sin(player.ticksExisted * 0.18F);
			targetR = Math.min(0.45F, targetR + 0.07F * pulse);
			targetB = Math.min(0.45F, targetB + 0.10F * pulse);
			targetFar = Math.min(targetFar, 50.0F);
			if(RAND.nextInt(18) == 0) {
				stormFlickerAlpha = 0.14F + RAND.nextFloat() * 0.10F;
			} else {
				stormFlickerAlpha *= 0.84F;
			}
		} else {
			stormFlickerAlpha *= 0.80F;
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

		// 3) 低频地下环境声景（每 9~18 秒随机触发一次克制低频环境音）
		tickAmbientSubterraneanSound(world, player, y, inDeepStorm);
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

	/** 外核地磁暴期间在屏幕边缘绘制克制紫红电磁微闪晕影（零 glPushAttrib，兼容 Angelica Core Profile）。 */
	@SubscribeEvent
	public void onRenderStormVignette(RenderGameOverlayEvent.Pre event) {
		if(event.type != RenderGameOverlayEvent.ElementType.HELMET) return;
		if(stormFlickerAlpha <= 0.01F) return;
		Minecraft mc = Minecraft.getMinecraft();
		if(mc == null || mc.theWorld == null || !CoreboundMode.isCoreboundWorld(mc.theWorld)) return;

		ScaledResolution res = event.resolution;
		int w = res.getScaledWidth();
		int h = res.getScaledHeight();
		int alpha = MathHelper.clamp_int((int) (stormFlickerAlpha * 255.0F), 0, 72);
		int edgeCol = (alpha << 24) | 0x9933DD;
		int border = 14;

		Gui.drawRect(0, 0, w, border, edgeCol);
		Gui.drawRect(0, h - border, w, h, edgeCol);
		Gui.drawRect(0, border, border, h - border, edgeCol);
		Gui.drawRect(w - border, border, w, h - border, edgeCol);
		GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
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
		byte shelter = CoreboundMode.getClientShelterMode();
		byte stormPhase = CoreboundMode.getClientStormPhase();
		int stormSec = CoreboundMode.getClientStormSeconds();
		int flags = CoreboundMode.getClientAlertFlags();

		ArrayList<String> lines = new ArrayList<String>(5);
		ArrayList<Integer> colors = new ArrayList<Integer>(5);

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

		// 行 3：庇护与气密状态
		if(shelter == CoreboundEnvironmentManager.SHELTER_ROOM) {
			lines.add(I18n.format("mnga.corebound.hud.shelter_room"));
			colors.add(Integer.valueOf(0x55FFAA));
		} else if(shelter == CoreboundEnvironmentManager.SHELTER_DEPRESSURIZING) {
			lines.add(I18n.format("mnga.corebound.hud.shelter_depressurizing"));
			colors.add(Integer.valueOf(0xFFAA33));
		} else if(shelter == CoreboundEnvironmentManager.SHELTER_VACUUM) {
			lines.add(I18n.format("mnga.corebound.hud.shelter_vacuum"));
			colors.add(Integer.valueOf(0x66EEFF));
		} else {
			lines.add(I18n.format("mnga.corebound.hud.shelter_outdoor"));
			colors.add(Integer.valueOf(0xFFAA55));
		}

		// 行 4（条件）：外核地磁暴状态
		if(stormPhase == CoreboundEnvironmentManager.STORM_ACTIVE) {
			lines.add(I18n.format("mnga.corebound.hud.storm_active", Integer.valueOf(stormSec)));
			colors.add(Integer.valueOf((player.ticksExisted / 8) % 2 == 0 ? 0xFF55FF : 0xFF99FF));
		} else if(stormPhase == CoreboundEnvironmentManager.STORM_WARN) {
			lines.add(I18n.format("mnga.corebound.hud.storm_warn", Integer.valueOf(stormSec)));
			colors.add(Integer.valueOf(0xFFCC33));
		}

		// 行 5（条件）：室内超压 / 真空失压告警
		if((flags & CoreboundEnvironmentManager.ALERT_OVERPRESSURE) != 0) {
			lines.add(I18n.format("mnga.corebound.hud.overpressure"));
			colors.add(Integer.valueOf(0xFF4444));
		} else if((flags & CoreboundEnvironmentManager.ALERT_VACUUM) != 0) {
			lines.add(I18n.format("mnga.corebound.hud.vacuum_warn"));
			colors.add(Integer.valueOf(0x66EEFF));
		}

		// 行 6（条件）：室内高低气体分层告警
		if((flags & CoreboundEnvironmentManager.ALERT_LIGHT_GAS) != 0) {
			lines.add(I18n.format("mnga.corebound.hud.light_gas"));
			colors.add(Integer.valueOf(0xFF7733));
		} else if((flags & CoreboundEnvironmentManager.ALERT_HEAVY_GAS) != 0) {
			lines.add(I18n.format("mnga.corebound.hud.heavy_gas"));
			colors.add(Integer.valueOf(0xCCDD44));
		}

		ScaledResolution res = event.resolution;
		int maxW = 0;
		for(int i = 0; i < lines.size(); i++) {
			int w = mc.fontRenderer.getStringWidth(lines.get(i));
			if(w > maxW) maxW = w;
		}
		float scale = 0.72F;
		int pad = 3;
		int lineStep = 10;
		int boxW = maxW + pad * 2 + 2;
		int boxH = lines.size() * lineStep + pad * 2 - 1;
		float drawX = res.getScaledWidth() - boxW * scale - 4.0F;
		float drawY = 4.0F;

		GL11.glPushMatrix();
		GL11.glTranslatef(drawX, drawY, 0.0F);
		GL11.glScalef(scale, scale, 1.0F);
		Gui.drawRect(0, 0, boxW, boxH, 0x88101218);
		Gui.drawRect(0, 0, 2, boxH, 0xCC000000 | layerColor);
		for(int i = 0; i < lines.size(); i++) {
			mc.fontRenderer.drawStringWithShadow(lines.get(i), pad + 2, pad + i * lineStep, colors.get(i).intValue());
		}
		GL11.glPopMatrix();
		GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
	}

	private static float lerp(float a, float b, float t) {
		return a + (b - a) * t;
	}
}
