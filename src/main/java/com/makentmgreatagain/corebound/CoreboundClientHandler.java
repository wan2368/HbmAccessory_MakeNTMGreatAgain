package com.makentmgreatagain.corebound;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Locale;
import java.util.Random;

import org.lwjgl.opengl.GL11;

import com.makentmgreatagain.proxy.ClientProxy;

import cpw.mods.fml.common.eventhandler.EventPriority;
import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import cpw.mods.fml.common.gameevent.TickEvent;
import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import net.minecraft.block.Block;
import net.minecraft.block.material.Material;
import net.minecraft.client.Minecraft;
import net.minecraft.client.audio.ISound;
import net.minecraft.client.audio.MovingSound;
import net.minecraft.client.audio.MusicTicker;
import net.minecraft.client.audio.SoundCategory;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.gui.GuiCreateWorld;
import net.minecraft.client.gui.GuiScreen;
import net.minecraft.client.gui.GuiTextField;
import net.minecraft.client.gui.ScaledResolution;
import net.minecraft.client.multiplayer.WorldClient;
import net.minecraft.client.particle.EntityFX;
import net.minecraft.client.resources.I18n;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.potion.Potion;
import net.minecraft.util.MathHelper;
import net.minecraft.util.ResourceLocation;
import net.minecraft.world.World;
import net.minecraft.world.WorldType;
import net.minecraftforge.client.IRenderHandler;
import net.minecraftforge.client.event.EntityViewRenderEvent.FogColors;
import net.minecraftforge.client.event.EntityViewRenderEvent.FogDensity;
import net.minecraftforge.client.event.EntityViewRenderEvent.RenderFogEvent;
import net.minecraftforge.client.event.GuiScreenEvent;
import net.minecraftforge.client.event.RenderGameOverlayEvent;
import net.minecraftforge.client.event.sound.PlaySoundEvent17;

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

	private static float curR = 0.145F;
	private static float curG = 0.125F;
	private static float curB = 0.110F;
	private static float curFogFar = 56.0F;
	private static float curFogStartRatio = 0.14F;
	private static boolean initializedFog = false;

	private static final Random RAND = new Random();
	private static int ambientSoundCooldown = 200;
	private static int quakeRumbleCooldown = 0;
	private static int gasDetectCooldown = 0;
	private static float quakeShakeStrength = 0.0F;
	private static float appliedTickYaw = 0.0F;
	private static float appliedTickPitch = 0.0F;
	private static World lastClientWorld = null;
	private static boolean wasInCoreboundWorld = false;
	private static int clientTickCount = 0;
	private static int lastCoreboundRenderFogTick = -100;

	// ---- 空谷幽静地下连续底噪 + 原版 BGM 压制反射缓存 ----
	private static final ResourceLocation RES_AMBIENT_HUSH = new ResourceLocation("hbm:block.reactorLoop");
	private static CoreboundAmbientLoopSound activeAmbientLoop = null;
	private static ISound activeJukeboxEncoreSound = null;
	private static Field fMcMusicTicker;
	private static Field fTickerCurrentMusic;
	private static boolean musicReflInit = false;

	// ---- 落日七号天空/云层遮蔽渲染器（懒初始化 + 安全回退，绝不在缺 RenderNTMSkyboxChainloader 的 HBM 分支上崩启动） ----
	private static IRenderHandler coreboundSkyRenderer = null;
	private static final IRenderHandler COREBOUND_CLOUD_RENDERER = new CoreboundEmptyCloudRenderer();
	private static World skyHookedWorld = null;
	private static IRenderHandler savedSkyRenderer = null;
	private static IRenderHandler savedCloudRenderer = null;

	@SideOnly(Side.CLIENT)
	private static final class CoreboundChainloaderSkyWrapper extends com.hbm.render.world.RenderNTMSkyboxChainloader {
		CoreboundChainloaderSkyWrapper() {
			super(null);
		}

		@Override
		public void render(float partialTicks, WorldClient world, Minecraft mc) {
			// 清屏色已由 FogColors 设为当前层位地心雾色；空渲染彻底抹除原版太阳、月亮、星辰与外星天体
		}
	}

	@SideOnly(Side.CLIENT)
	private static final class CoreboundFallbackSkyRenderer extends IRenderHandler {
		@Override
		public void render(float partialTicks, WorldClient world, Minecraft mc) {
			// 兜底空天空渲染器（无 HBM Chainloader 时照常屏蔽天空）
		}
	}

	@SideOnly(Side.CLIENT)
	private static final class CoreboundEmptyCloudRenderer extends IRenderHandler {
		@Override
		public void render(float partialTicks, WorldClient world, Minecraft mc) {
			// 地下深层世界不绘制高空云层
		}
	}

	private static IRenderHandler getCoreboundSkyRenderer() {
		if(coreboundSkyRenderer == null) {
			try {
				coreboundSkyRenderer = new CoreboundChainloaderSkyWrapper();
			} catch(Throwable ignored) {
				coreboundSkyRenderer = new CoreboundFallbackSkyRenderer();
			}
		}
		return coreboundSkyRenderer;
	}

	private static void installCoreboundSkyAndCloudRenderers(World world) {
		if(world == null || world.provider == null) return;
		IRenderHandler desiredSky = getCoreboundSkyRenderer();
		IRenderHandler curSky = world.provider.getSkyRenderer();
		// 若 HBM 陨石撞击天空盒处于活跃期则不与其每帧拉锯
		boolean isImpactSky = (curSky != null && "RenderNTMSkyboxImpact".equals(curSky.getClass().getSimpleName()));
		if(skyHookedWorld != world) {
			restoreCoreboundSkyAndCloudRenderers();
			skyHookedWorld = world;
			IRenderHandler curCloud = world.provider.getCloudRenderer();
			savedSkyRenderer = (curSky == desiredSky) ? null : curSky;
			savedCloudRenderer = (curCloud == COREBOUND_CLOUD_RENDERER) ? null : curCloud;
		}
		if(!isImpactSky && world.provider.getSkyRenderer() != desiredSky) {
			world.provider.setSkyRenderer(desiredSky);
		}
		if(world.provider.getCloudRenderer() != COREBOUND_CLOUD_RENDERER) {
			world.provider.setCloudRenderer(COREBOUND_CLOUD_RENDERER);
		}
	}

	private static void restoreCoreboundSkyAndCloudRenderers() {
		if(skyHookedWorld != null && skyHookedWorld.provider != null) {
			if(coreboundSkyRenderer != null && skyHookedWorld.provider.getSkyRenderer() == coreboundSkyRenderer) {
				skyHookedWorld.provider.setSkyRenderer(savedSkyRenderer);
			}
			if(skyHookedWorld.provider.getCloudRenderer() == COREBOUND_CLOUD_RENDERER) {
				skyHookedWorld.provider.setCloudRenderer(savedCloudRenderer);
			}
		}
		skyHookedWorld = null;
		savedSkyRenderer = null;
		savedCloudRenderer = null;
	}

	public static void stopActiveJukeboxEncore(Minecraft mc) {
		if(activeJukeboxEncoreSound != null) {
			if(mc != null && mc.getSoundHandler() != null) {
				try {
					mc.getSoundHandler().stopSound(activeJukeboxEncoreSound);
				} catch(Throwable ignored) {}
			}
			activeJukeboxEncoreSound = null;
		}
	}

	private static void stopActiveAmbientLoop(Minecraft mc) {
		if(activeAmbientLoop != null) {
			activeAmbientLoop.markStopped();
			if(mc != null && mc.getSoundHandler() != null) {
				try {
					mc.getSoundHandler().stopSound(activeAmbientLoop);
				} catch(Throwable ignored) {}
			}
			activeAmbientLoop = null;
		}
	}

	private static void stopVanillaMusicIfPlaying(Minecraft mc) {
		if(mc == null || mc.getSoundHandler() == null) return;
		if(!musicReflInit) {
			musicReflInit = true;
			try {
				for(Field f : Minecraft.class.getDeclaredFields()) {
					if(f.getType() == MusicTicker.class) {
						f.setAccessible(true);
						fMcMusicTicker = f;
						break;
					}
				}
				for(Field f : MusicTicker.class.getDeclaredFields()) {
					if(f.getType() == ISound.class) {
						f.setAccessible(true);
						fTickerCurrentMusic = f;
						break;
					}
				}
			} catch(Throwable ignored) {}
		}
		if(fMcMusicTicker == null || fTickerCurrentMusic == null) return;
		try {
			Object ticker = fMcMusicTicker.get(mc);
			if(ticker == null) return;
			Object cur = fTickerCurrentMusic.get(ticker);
			if(cur instanceof ISound) {
				mc.getSoundHandler().stopSound((ISound) cur);
				fTickerCurrentMusic.set(ticker, null);
			}
		} catch(Throwable ignored) {}
	}

	private static boolean isAnyEncoreMusicPlaying(Minecraft mc) {
		if(ClientProxy.isTravelersEncoreBgmPlaying()) return true;
		if(activeJukeboxEncoreSound == null) return false;
		if(mc == null || mc.getSoundHandler() == null) {
			activeJukeboxEncoreSound = null;
			return false;
		}
		try {
			if(mc.getSoundHandler().isSoundPlaying(activeJukeboxEncoreSound)) {
				return true;
			}
		} catch(Throwable ignored) {}
		activeJukeboxEncoreSound = null;
		return false;
	}

	/** 压制落日七号中的原版及外部/航天模组 MUSIC 类背景音乐，完整放行所有唱片机唱片（含 HBM 唱片与 TravelersEncore）。 */
	@SubscribeEvent(priority = EventPriority.HIGH)
	public void onPlaySound(PlaySoundEvent17 event) {
		if(event == null || event.result == null) return;
		Minecraft mc = Minecraft.getMinecraft();
		if(mc == null || mc.theWorld == null) return;
		if(!CoreboundMode.isCoreboundWorld(mc.theWorld)) return;
		if(event.name != null && event.name.contains("travelers_encore")) {
			// 若此次来自唱片机（非 ClientProxy 刚播的彩蛋流），先停掉彩蛋流防止双轨重叠
			if(!ClientProxy.isSameEncoreBgmSound(event.result)) {
				ClientProxy.stopTravelersEncoreBgm();
				activeJukeboxEncoreSound = event.result;
			}
			return;
		}
		// 严格放行所有 RECORDS 通道（包含 HBM 原版 4 张以 music.* 命名的唱片）
		if(event.category == SoundCategory.RECORDS) return;
		if(event.category == SoundCategory.MUSIC) {
			event.result = null;
			return;
		}
		if(event.name != null && (event.name.startsWith("music.") || event.name.contains(":music."))) {
			event.result = null;
		}
	}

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
			String europaDef = I18n.format("generator.europa_lost");
			String cur = box.getText() == null ? "" : box.getText().trim();

			if(wt != null && wt == CoreboundMode.COREBOUND_SUNSET7) {
				if(cur.isEmpty() || cur.equals(vanillaDef) || cur.equals("New World") || cur.equals("新的世界")
						|| cur.equals(europaDef) || cur.equals("Europa Lost") || cur.equals("欧罗巴失联")) {
					box.setText(coreDef);
					if(fLocalizedName != null) fLocalizedName.set(gui, coreDef);
					if(mUpdateFolderName != null) mUpdateFolderName.invoke(gui);
				}
			} else if(wt == null || wt != com.makentmgreatagain.europa.EuropaLostMode.EUROPA_LOST) {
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
				CoreboundThermalViewRenderer.clear();
			}
			restoreCoreboundSkyAndCloudRenderers();
			stopActiveAmbientLoop(mc);
			ClientProxy.stopTravelersEncoreBgm();
			activeJukeboxEncoreSound = null;
			wasInCoreboundWorld = false;
			initializedFog = false;
			quakeShakeStrength = 0.0F;
			appliedTickYaw = 0.0F;
			appliedTickPitch = 0.0F;
			return;
		}
		clientTickCount++;
		if(mc.theWorld != lastClientWorld) {
			// 切换世界/服务器瞬间立即复位视觉与音频状态，防止上一世界的雾效/天空/底噪残留到普通存档
			restoreCoreboundSkyAndCloudRenderers();
			stopActiveAmbientLoop(mc);
			ClientProxy.stopTravelersEncoreBgm();
			activeJukeboxEncoreSound = null;
			wasInCoreboundWorld = false;
			lastClientWorld = mc.theWorld;
			CoreboundThermalViewRenderer.clear();
			initializedFog = false;
			quakeShakeStrength = 0.0F;
			appliedTickYaw = 0.0F;
			appliedTickPitch = 0.0F;
			ambientSoundCooldown = 180 + RAND.nextInt(160);
			quakeRumbleCooldown = 0;
			gasDetectCooldown = 0;
		}
		EntityPlayer curPlayer = mc.thePlayer;
		// 撤销上一 tick 叠加的 20Hz 地震视角偏移（不锁鼠标、零漂移、让同 tick 内多个渲染帧复用 OptiFine 视锥缓存）
		if(appliedTickYaw != 0.0F || appliedTickPitch != 0.0F) {
			curPlayer.rotationYaw -= appliedTickYaw;
			curPlayer.prevRotationYaw -= appliedTickYaw;
			curPlayer.rotationPitch = MathHelper.clamp_float(curPlayer.rotationPitch - appliedTickPitch, -90.0F, 90.0F);
			curPlayer.prevRotationPitch = MathHelper.clamp_float(curPlayer.prevRotationPitch - appliedTickPitch, -90.0F, 90.0F);
			appliedTickYaw = 0.0F;
			appliedTickPitch = 0.0F;
		}
		if(!CoreboundMode.isCoreboundWorld(mc.theWorld)) {
			restoreCoreboundSkyAndCloudRenderers();
			stopActiveAmbientLoop(mc);
			if(wasInCoreboundWorld) {
				ClientProxy.stopTravelersEncoreBgm();
				wasInCoreboundWorld = false;
			}
			activeJukeboxEncoreSound = null;
			initializedFog = false;
			quakeShakeStrength = 0.0F;
			return;
		}
		// 状态首次切入落日七号（含多人服延迟收到 CoreboundStateSyncPacket 的情况）立即清停残留原版音乐
		if(!wasInCoreboundWorld) {
			wasInCoreboundWorld = true;
			stopVanillaMusicIfPlaying(mc);
		}
		// 落日七号内持续确保天空与云层被遮蔽（避免洞窟外露原版太阳/白云）
		installCoreboundSkyAndCloudRenderers(mc.theWorld);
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

		// 20Hz 地震视角抖动 + 原生 cameraYaw 横滚摆动（相比每帧 RenderTick 篡改视角，将 OptiFine 视锥/排序缓存命中率提升 4~5 倍）
		if(quakeShakeStrength > 0.005F) {
			float t = player.ticksExisted;
			float s = quakeShakeStrength;
			float wantPitch = (MathHelper.sin(t * 1.42F + 0.7F) * 1.15F + MathHelper.cos(t * 2.75F) * 0.55F) * s;
			float wantYaw   = (MathHelper.cos(t * 1.15F + 1.4F) * 1.25F + MathHelper.sin(t * 2.40F) * 0.55F) * s;
			float clampedPitch = MathHelper.clamp_float(player.rotationPitch + wantPitch, -89.5F, 89.5F);
			appliedTickPitch = clampedPitch - player.rotationPitch;
			appliedTickYaw   = wantYaw;

			player.rotationYaw += appliedTickYaw;
			player.prevRotationYaw += appliedTickYaw;
			player.rotationPitch += appliedTickPitch;
			player.prevRotationPitch += appliedTickPitch;

			// 叠加原版视角横滚摆动（纯 OpenGL 旋转，零视锥重算成本）
			player.cameraYaw += (MathHelper.sin(t * 0.95F) * 0.16F + MathHelper.cos(t * 2.10F) * 0.09F) * s;
		}

		// 1) 四层深度雾效 + 室内外鲜明清澈反差目标计算
		boolean inSealedCabin = (shelterMode == CoreboundEnvironmentManager.SHELTER_ROOM
				|| shelterMode == CoreboundEnvironmentManager.SHELTER_VACUUM);
		float targetR, targetG, targetB, targetFar, targetStartRatio;
		if(inSealedCabin) {
			// 封闭加压舱室内：清爽通透空气感，推远雾距与起雾距离，与室外矿雾形成强烈反差
			targetR = 0.100F;
			targetG = 0.105F;
			targetB = 0.115F;
			targetFar = 148.0F;
			targetStartRatio = 0.42F;
		} else {
			if(y >= 175.0F) {
				// L1 上地壳：高温干燥岩气暖炭洞窟雾
				targetR = 0.145F; targetG = 0.125F; targetB = 0.110F;
				targetFar = 56.0F; targetStartRatio = 0.14F;
			} else if(y >= 110.0F) {
				// L2 中地壳：幽蓝林伍德石晶洞静谧微雾
				float t = (y - 110.0F) / 65.0F;
				targetR = lerp(0.065F, 0.105F, t);
				targetG = lerp(0.130F, 0.145F, t);
				targetB = lerp(0.225F, 0.185F, t);
				targetFar = 52.0F; targetStartRatio = 0.14F;
			} else if(y >= 48.0F) {
				// L3 下地壳：暗青石墨页岩幽深裂谷雾
				targetR = 0.075F; targetG = 0.095F; targetB = 0.118F;
				targetFar = 46.0F; targetStartRatio = 0.13F;
			} else {
				// L4 核幔边界：铁镍海余晖热雾（保留 52m 远处岛屿剪影）
				float t = MathHelper.clamp_float(y / 48.0F, 0.0F, 1.0F);
				targetR = lerp(0.265F, 0.140F, t);
				targetG = lerp(0.065F, 0.085F, t);
				targetB = lerp(0.038F, 0.075F, t);
				targetFar = 52.0F; targetStartRatio = 0.15F;
			}

			// L4 外核对流热涌期：炽红热雾收紧（仅 L4 室外生效）
			if(inL4Upwelling) {
				float pulse = 0.5F + 0.5F * MathHelper.sin(player.ticksExisted * 0.12F);
				float gain = (upwellPhase == CoreboundPhenomenaManager.UPWELL_ACTIVE) ? 1.0F : 0.45F;
				targetR = Math.min(0.45F, targetR + (0.12F + 0.05F * pulse) * gain);
				targetG = Math.min(0.23F, targetG + 0.04F * gain);
				targetFar = Math.min(targetFar, upwellPhase == CoreboundPhenomenaManager.UPWELL_ACTIVE ? 36.0F : 46.0F);
			}

			// 地磁暴期间 L3/L4 野外略微叠加紫红电磁脉冲雾（不闪烁 HUD/屏边）
			if(inDeepStorm) {
				float pulse = 0.5F + 0.5F * MathHelper.sin(player.ticksExisted * 0.18F);
				targetR = Math.min(0.44F, targetR + 0.07F * pulse);
				targetB = Math.min(0.44F, targetB + 0.10F * pulse);
				targetFar = Math.min(targetFar, 42.0F);
			}
		}

		if(!initializedFog) {
			curR = targetR; curG = targetG; curB = targetB;
			curFogFar = targetFar; curFogStartRatio = targetStartRatio;
			initializedFog = true;
		} else {
			curR += (targetR - curR) * 0.08F;
			curG += (targetG - curG) * 0.08F;
			curB += (targetB - curB) * 0.08F;
			curFogFar += (targetFar - curFogFar) * 0.08F;
			curFogStartRatio += (targetStartRatio - curFogStartRatio) * 0.08F;
		}

		// 2) 四层差异化平滑淡入淡出空间粒子（封闭气密舱室内完全关闭室外尘雾，零视觉噪点）
		if(!inSealedCabin) {
			spawnAmbientLayerParticles(mc, world, player, y, inDeepStorm);
		}

		// 3) 深地自然现象专项视觉与声景（地震落尘地鸣 / L4 外核热涌火星 / L2 黑烟囱喷柱 / 遥测仪高压气囊漏气听诊 / 高温热浪蒸腾）
		tickQuakeClientEffects(mc, world, player, quakePhase, qIntensity, inSealedCabin);
		if(inL4Upwelling && !inSealedCabin) {
			spawnL4UpwellingEmbers(mc, world, player, upwellPhase == CoreboundPhenomenaManager.UPWELL_ACTIVE);
		}
		if(!inSealedCabin && CoreboundMode.getClientTempC() >= 150) {
			spawnFloorHeatShimmer(mc, world, player, CoreboundMode.getClientTempC());
		}
		if(y >= 100.0F && y <= 185.0F && (player.ticksExisted % 6) == 0) {
			tickNearbyVentPlumeVisuals(world, player);
		}
		tickHeldGasPocketAcousticDetector(world, player);

		// 4) 克制「空谷幽静」地下连续极低底噪 + 稀疏远处回响声景（篝火 BGM 播放时自动淡出避让）
		ensureAmbientLoopPlaying(mc, player);
		tickAmbientSubterraneanSound(world, player, y, inDeepStorm, inSealedCabin);
	}

	private static void tickQuakeClientEffects(Minecraft mc, World world, EntityPlayer player, byte quakePhase, float qIntensity, boolean inRoom) {
		if(quakePhase == CoreboundPhenomenaManager.QUAKE_CALM) {
			quakeRumbleCooldown = 0;
			return;
		}
		boolean mainShock = (quakePhase == CoreboundPhenomenaManager.QUAKE_MAIN_SHOCK);
		// 顶板落尘微粒（室内减半，压低室内半透明粒子过绘制开销）
		int dustCount;
		if(inRoom) {
			dustCount = mainShock ? Math.max(1, Math.round(2.0F * qIntensity)) : ((player.ticksExisted & 1) == 0 ? 1 : 0);
		} else {
			dustCount = mainShock ? Math.max(2, Math.round(4.0F * qIntensity)) : Math.max(1, Math.round(1.5F * qIntensity));
		}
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

	private static void spawnAmbientLayerParticles(Minecraft mc, World world, EntityPlayer player, float y, boolean inDeepStorm) {
		if(mc == null || mc.effectRenderer == null || mc.gameSettings == null) return;
		int ps = mc.gameSettings.particleSetting;
		if(ps >= 2) return; // 遵循视频设置「粒子：最少」
		int attempts = (y < 48.0F) ? 7 : 5;
		if(ps == 1) attempts = Math.max(1, attempts / 2);
		for(int i = 0; i < attempts; i++) {
			double px = player.posX + (RAND.nextDouble() - 0.5D) * 22.0D;
			double py = player.posY + (RAND.nextDouble() - 0.35D) * 13.0D;
			double pz = player.posZ + (RAND.nextDouble() - 0.5D) * 22.0D;
			int bx = MathHelper.floor_double(px);
			int by = MathHelper.floor_double(py);
			int bz = MathHelper.floor_double(pz);
			if(by <= 5 || by >= 250 || !world.isAirBlock(bx, by, bz)) continue;

			if(y >= 175.0F) {
				// L1：缓慢沉降的暖灰盐霜与干燥岩尘微粒（多尺度层次）
				if(RAND.nextInt(2) == 0) {
					float scale = 0.28F + RAND.nextFloat() * 0.28F;
					mc.effectRenderer.addEffect(new EntityCoreboundDustFX(world, px, py, pz,
							(RAND.nextDouble() - 0.5D) * 0.006D, -0.0035D - RAND.nextDouble() * 0.003D, (RAND.nextDouble() - 0.5D) * 0.006D,
							0.74F, 0.68F, 0.58F, scale, 70 + RAND.nextInt(30), false, 0.55F, 0.0012D));
				}
			} else if(y >= 110.0F) {
				// L2：缓慢升腾的幽蓝林伍德自发光晶尘孢子 + 偶发细微热汽
				if(RAND.nextInt(2) == 0) {
					float scale = 0.26F + RAND.nextFloat() * 0.30F;
					boolean bright = RAND.nextInt(3) == 0;
					mc.effectRenderer.addEffect(new EntityCoreboundDustFX(world, px, py, pz,
							(RAND.nextDouble() - 0.5D) * 0.008D, 0.005D + RAND.nextDouble() * 0.007D, (RAND.nextDouble() - 0.5D) * 0.008D,
							bright ? 0.42F : 0.20F, bright ? 0.90F : 0.74F, 1.00F,
							scale, 75 + RAND.nextInt(35), true, bright ? 0.78F : 0.58F, 0.0016D));
				} else if(RAND.nextInt(10) == 0) {
					world.spawnParticle("smoke", px, py, pz, 0.0D, 0.018D, 0.0D);
				}
			} else if(y >= 48.0F) {
				// L3：深冷暗青石墨浮屑 + 偶发极小深红热火星
				if(RAND.nextInt(2) == 0) {
					float scale = 0.28F + RAND.nextFloat() * 0.26F;
					mc.effectRenderer.addEffect(new EntityCoreboundDustFX(world, px, py, pz,
							(RAND.nextDouble() - 0.5D) * 0.008D, 0.005D + RAND.nextDouble() * 0.005D, (RAND.nextDouble() - 0.5D) * 0.008D,
							0.40F, 0.47F, 0.54F, scale, 65 + RAND.nextInt(30), false, 0.52F, 0.0014D));
				} else if(RAND.nextInt(12) == 0) {
					mc.effectRenderer.addEffect(new EntityCoreboundDustFX(world, px, py, pz,
							(RAND.nextDouble() - 0.5D) * 0.012D, 0.020D + RAND.nextDouble() * 0.012D, (RAND.nextDouble() - 0.5D) * 0.012D,
							0.96F, 0.44F, 0.12F, 0.30F + RAND.nextFloat() * 0.18F, 48 + RAND.nextInt(20), true, 0.75F, 0.0018D));
				}
			} else {
				// L4：满空缓慢漂浮升腾的铁镍海炽热余烬与细小炭星
				if(RAND.nextInt(3) != 0) {
					float scale = 0.26F + RAND.nextFloat() * 0.34F;
					mc.effectRenderer.addEffect(new EntityCoreboundDustFX(world, px, py, pz,
							(RAND.nextDouble() - 0.5D) * 0.014D, 0.022D + RAND.nextDouble() * 0.024D, (RAND.nextDouble() - 0.5D) * 0.014D,
							1.00F, 0.46F + RAND.nextFloat() * 0.36F, 0.10F,
							scale, 58 + RAND.nextInt(32), true, 0.80F, 0.0020D));
				} else if(RAND.nextInt(3) == 0) {
					world.spawnParticle("smoke", px, py, pz, 0.0D, 0.020D, 0.0D);
				}
			}

			// 外核地磁暴活跃期：偶发真实电紫微闪火花
			if(inDeepStorm && RAND.nextInt(5) == 0) {
				mc.effectRenderer.addEffect(new EntityCoreboundDustFX(world, px, py, pz,
						(RAND.nextDouble() - 0.5D) * 0.032D, (RAND.nextDouble() - 0.5D) * 0.032D, (RAND.nextDouble() - 0.5D) * 0.032D,
						0.74F, 0.32F, 1.00F, 0.42F, 22, true, 0.78F, 0.0025D));
			}
		}
	}

	/** 轻量精确 RGB 微尘/晶尘/余烬粒子（平滑淡入淡出包络 + 轻缓横向漂浮 + 零贴图依赖、自发光可选）。 */
	@SideOnly(Side.CLIENT)
	private static final class EntityCoreboundDustFX extends EntityFX {
		private final boolean fullbright;
		private final float maxAlpha;
		private final float driftPhase;
		private final double driftAmp;

		EntityCoreboundDustFX(World world, double x, double y, double z,
				double vx, double vy, double vz,
				float r, float g, float b, float scale, int maxAge, boolean fullbright) {
			this(world, x, y, z, vx, vy, vz, r, g, b, scale, maxAge, fullbright, 0.75F, 0.0D);
		}

		EntityCoreboundDustFX(World world, double x, double y, double z,
				double vx, double vy, double vz,
				float r, float g, float b, float scale, int maxAge, boolean fullbright,
				float maxAlpha, double driftAmp) {
			super(world, x, y, z, 0.0D, 0.0D, 0.0D);
			this.motionX = vx;
			this.motionY = vy;
			this.motionZ = vz;
			this.particleRed = r;
			this.particleGreen = g;
			this.particleBlue = b;
			this.particleScale = scale;
			this.particleMaxAge = Math.max(8, maxAge);
			this.noClip = true;
			this.fullbright = fullbright;
			this.maxAlpha = MathHelper.clamp_float(maxAlpha, 0.05F, 1.0F);
			this.driftPhase = RAND.nextFloat() * 6.2831853F;
			this.driftAmp = driftAmp;
			this.particleAlpha = 0.02F;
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
			float progress = (float) this.particleAge / (float) this.particleMaxAge;
			float fade;
			if(progress < 0.22F) {
				fade = progress / 0.22F;
			} else if(progress > 0.70F) {
				fade = (1.0F - progress) / 0.30F;
			} else {
				fade = 1.0F;
			}
			this.particleAlpha = MathHelper.clamp_float(fade, 0.0F, 1.0F) * this.maxAlpha;

			if(this.driftAmp > 0.0D) {
				float angle = this.particleAge * 0.08F + this.driftPhase;
				this.motionX += MathHelper.cos(angle) * this.driftAmp;
				this.motionZ += MathHelper.sin(angle * 0.87F) * this.driftAmp;
			}
			this.moveEntity(this.motionX, this.motionY, this.motionZ);
			this.motionX *= 0.96D;
			this.motionZ *= 0.96D;
		}
	}

	/** 确保空谷幽静极低频底噪在落日七号内柔和循环运行（篝火 BGM 播放期间不抢占）。 */
	private static void ensureAmbientLoopPlaying(Minecraft mc, EntityPlayer player) {
		if(mc == null || mc.getSoundHandler() == null || player == null) return;
		if(activeAmbientLoop != null && !activeAmbientLoop.isDonePlaying()) {
			if((player.ticksExisted % 40) != 0) return;
			try {
				if(mc.getSoundHandler().isSoundPlaying(activeAmbientLoop)) return;
			} catch(Throwable ignored) {}
			activeAmbientLoop = null;
		}
		if(isAnyEncoreMusicPlaying(mc)) return;
		if(activeAmbientLoop == null || activeAmbientLoop.isDonePlaying()) {
			CoreboundAmbientLoopSound loop = new CoreboundAmbientLoopSound();
			activeAmbientLoop = loop;
			try {
				mc.getSoundHandler().playSound(loop);
			} catch(Throwable ignored) {
				activeAmbientLoop = null;
			}
		}
	}

	/** 极度克制的空谷地下气压静谧底噪（自动随层位、气密舱室与篝火 BGM 柔和平滑过渡）。 */
	@SideOnly(Side.CLIENT)
	private static final class CoreboundAmbientLoopSound extends MovingSound {
		CoreboundAmbientLoopSound() {
			super(RES_AMBIENT_HUSH);
			this.repeat = true;
			this.field_147665_h = 0;
			this.field_147666_i = ISound.AttenuationType.NONE;
			this.volume = 0.001F;
			this.field_147663_c = 0.54F;
		}

		void markStopped() {
			this.donePlaying = true;
		}

		@Override
		public void update() {
			Minecraft mc = Minecraft.getMinecraft();
			if(mc == null || mc.theWorld == null || mc.thePlayer == null
					|| !CoreboundMode.isCoreboundWorld(mc.theWorld)) {
				this.donePlaying = true;
				return;
			}
			EntityPlayer p = mc.thePlayer;
			this.xPosF = (float) p.posX;
			this.yPosF = (float) (p.posY + 2.0D);
			this.zPosF = (float) p.posZ;

			float targetVol;
			float targetPitch = this.field_147663_c;
			if(mc.isGamePaused() || isAnyEncoreMusicPlaying(mc)) {
				targetVol = 0.0F;
			} else {
				byte shelter = CoreboundMode.getClientShelterMode();
				boolean inCabin = (shelter == CoreboundEnvironmentManager.SHELTER_ROOM
						|| shelter == CoreboundEnvironmentManager.SHELTER_VACUUM);
				if(inCabin) {
					// 密闭加压舱内压低至近乎无声，凸显与外界深渊洞窟的静谧隔绝感
					targetVol = 0.005F;
					targetPitch = 0.50F;
				} else {
					float y = (float) p.posY;
					if(y >= 175.0F) {
						targetVol = 0.018F; targetPitch = 0.58F;
					} else if(y >= 110.0F) {
						targetVol = 0.022F; targetPitch = 0.55F;
					} else if(y >= 48.0F) {
						targetVol = 0.030F; targetPitch = 0.52F;
					} else {
						boolean upwellActive = (CoreboundMode.getClientUpwellingPhase() == CoreboundPhenomenaManager.UPWELL_ACTIVE);
						targetVol = upwellActive ? 0.056F : 0.042F;
						targetPitch = 0.50F;
					}
				}
			}

			this.volume += (targetVol - this.volume) * 0.04F;
			if(targetVol == 0.0F && this.volume < 0.0008F) {
				this.volume = 0.0F;
			}
			this.field_147663_c += (targetPitch - this.field_147663_c) * 0.03F;
		}
	}

	/** 稀疏、空灵、远处回响式的「空谷幽静」点状环境声景（零新音频资产，篝火 BGM 播放时完全静默）。 */
	private static void tickAmbientSubterraneanSound(World world, EntityPlayer player, float y, boolean inDeepStorm, boolean inSealedCabin) {
		if(isAnyEncoreMusicPlaying(Minecraft.getMinecraft())) {
			ambientSoundCooldown = Math.max(ambientSoundCooldown, 120);
			return;
		}
		ambientSoundCooldown--;
		if(ambientSoundCooldown > 0) return;

		if(inDeepStorm && !inSealedCabin) {
			ambientSoundCooldown = 90 + RAND.nextInt(90);
			world.playSound(player.posX, player.posY, player.posZ, "random.fizz",
					0.09F, 1.45F + RAND.nextFloat() * 0.30F, false);
			return;
		}

		// 在玩家周围 10~18 格远处随机方位落点，营造空旷巨洞的远景空间纵深
		double angle = RAND.nextDouble() * Math.PI * 2.0D;
		double dist = 10.0D + RAND.nextDouble() * 8.0D;
		double sx = player.posX + Math.cos(angle) * dist;
		double sy = player.posY + (RAND.nextDouble() - 0.4D) * 7.0D;
		double sz = player.posZ + Math.sin(angle) * dist;

		if(inSealedCabin) {
			// 密闭舱室内保持极致静谧（每 35~55 秒偶发一次极轻微舱体/岩压微响）
			ambientSoundCooldown = 700 + RAND.nextInt(400);
			world.playSound(sx, sy, sz, "dig.stone", 0.038F, 0.52F + RAND.nextFloat() * 0.10F, false);
			return;
		}

		// 室外每 18~34 秒一次克制远景回响，留白充足，凸显空谷幽静
		ambientSoundCooldown = 360 + RAND.nextInt(320);

		if(y >= 175.0F) {
			// L1：远方洞穴气息 / 轻微落石回声
			if(RAND.nextInt(100) < 65) {
				world.playSound(sx, sy, sz, "ambient.cave.cave", 0.075F, 0.50F + RAND.nextFloat() * 0.10F, false);
			} else {
				world.playSound(sx, sy, sz, "dig.stone", 0.065F, 0.50F + RAND.nextFloat() * 0.08F, false);
			}
		} else if(y >= 110.0F) {
			// L2：极轻林伍德晶洞空灵共鸣 / 远处微弱热液气叹
			if(RAND.nextInt(100) < 55) {
				world.playSound(sx, sy, sz, "random.orb", 0.042F, 0.50F + RAND.nextFloat() * 0.16F, false);
			} else {
				world.playSound(sx, sy, sz, "random.fizz", 0.048F, 0.50F + RAND.nextFloat() * 0.12F, false);
			}
		} else if(y >= 48.0F) {
			// L3：幽深石墨裂谷远处岩层微呻 / 空谷回声
			if(RAND.nextInt(100) < 70) {
				world.playSound(sx, sy, sz, "dig.stone", 0.095F, 0.50F + RAND.nextFloat() * 0.06F, false);
			} else {
				world.playSound(sx, sy, sz, "ambient.cave.cave", 0.080F, 0.50F + RAND.nextFloat() * 0.08F, false);
			}
		} else {
			// L4：深渊基岩沉响 / 远处空谷低回声（彻底去除原版岩浆冒泡声）
			if(RAND.nextInt(100) < 60) {
				world.playSound(sx, sy, sz, "dig.stone", 0.085F, 0.50F + RAND.nextFloat() * 0.06F, false);
			} else {
				world.playSound(sx, sy, sz, "ambient.cave.cave", 0.075F, 0.50F + RAND.nextFloat() * 0.08F, false);
			}
		}
	}

	private static boolean shouldSkipCoreboundFog(EntityLivingBase entity, Block fogBlock) {
		if(entity == null || entity.worldObj == null) return true;
		if(!CoreboundMode.isCoreboundWorld(entity.worldObj)) return true;
		if(entity.isPotionActive(Potion.blindness)) return true;
		if(fogBlock != null && fogBlock.getMaterial() != null && fogBlock.getMaterial().isLiquid()) return true;
		if(entity.isInsideOfMaterial(Material.lava) || entity.isInsideOfMaterial(Material.water)) return true;
		return false;
	}

	@SubscribeEvent(priority = EventPriority.LOWEST)
	public void onFogColors(FogColors event) {
		if(event == null || shouldSkipCoreboundFog(event.entity, event.block)) return;
		event.red = curR;
		event.green = curG;
		event.blue = curB;
	}

	@SubscribeEvent(priority = EventPriority.LOWEST, receiveCanceled = true)
	public void onFogDensity(FogDensity event) {
		if(event == null || shouldSkipCoreboundFog(event.entity, event.block)) return;
		boolean directUnavailable = com.makentmgreatagain.client.ClientFogCompat.isDirectFogUnavailable();
		boolean renderFogSkipped = (clientTickCount - lastCoreboundRenderFogTick) > 6;
		boolean probeRenderFog = renderFogSkipped && ((clientTickCount % 60) == 0);

		if(directUnavailable) {
			float far = Math.max(16.0F, curFogFar);
			event.density = (curFogStartRatio > 0.30F ? 0.85F : 1.75F) / far;
			event.setCanceled(true);
			return;
		}
		// 航天版 NTM: Space 的 thickenFog 会取消 FogDensity 导致跳过 RenderFogEvent，OptiFine 关雾亦会跳过 RenderFogEvent；
		// 此处以 LOWEST + receiveCanceled 接管，保证落日七号洞窟雾效与室内清澈反差在所有环境下均正常生效
		if(event.isCanceled() || (renderFogSkipped && !probeRenderFog)) {
			Minecraft mc = Minecraft.getMinecraft();
			float renderFar = (mc != null && mc.gameSettings != null)
					? Math.max(32.0F, mc.gameSettings.renderDistanceChunks * 16.0F) : 128.0F;
			float far = Math.min(renderFar, curFogFar);
			float start = far * curFogStartRatio;
			if(com.makentmgreatagain.client.ClientFogCompat.setLinearFog(start, far)) {
				event.density = 0.0F;
			} else {
				event.density = (curFogStartRatio > 0.30F ? 0.85F : 1.75F) / Math.max(16.0F, curFogFar);
			}
			if(!event.isCanceled()) {
				event.setCanceled(true);
			}
		}
	}

	@SubscribeEvent(priority = EventPriority.LOWEST)
	public void onRenderFog(RenderFogEvent event) {
		if(event == null || shouldSkipCoreboundFog(event.entity, event.block)) return;
		if(event.fogMode < 0) return;
		lastCoreboundRenderFogTick = clientTickCount;
		float far = Math.min(event.farPlaneDistance, curFogFar);
		float start = far * curFogStartRatio;
		com.makentmgreatagain.client.ClientFogCompat.setLinearFog(start, far);
	}

	/**
	 * 右上角（FPS 栏下方）精简「深地环境遥测 HUD」+ 主手持有热源探测仪时的右侧居中「2D 平视极简热力图」：
	 * 避开左上角小地图、左下角聊天栏与右下角便携大气检测仪。
	 */
	@SubscribeEvent
	public void onRenderTelemetryHud(RenderGameOverlayEvent.Post event) {
		if(event.type != RenderGameOverlayEvent.ElementType.HOTBAR) return;
		Minecraft mc = Minecraft.getMinecraft();
		if(mc == null || mc.theWorld == null || mc.thePlayer == null || mc.gameSettings.showDebugInfo) return;
		if(!CoreboundMode.isCoreboundWorld(mc.theWorld)) return;
		// 主手持有热源探测仪时在右侧居中绘制极简 2D 热岛矩阵（不要求额外携带环境遥测仪）
		CoreboundThermalViewRenderer.renderHud(event.resolution);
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
		int tempColor = tempC >= 240 ? 0xFF4444
				: (tempC >= 125 ? 0xFF9933 : (tempC >= 75 ? 0xFFDD55 : (tempC <= 0 ? 0x66EEFF : 0x88EE88)));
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
