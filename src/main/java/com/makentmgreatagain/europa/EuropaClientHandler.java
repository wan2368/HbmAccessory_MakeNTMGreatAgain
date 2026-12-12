package com.makentmgreatagain.europa;

import java.lang.reflect.Field;
import java.lang.reflect.Method;

import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GLContext;

import com.hbm.handler.ArmorModHandler;
import com.hbm.handler.HazmatRegistry;
import com.makentmgreatagain.init.ModBlocks;
import com.makentmgreatagain.init.ModItems;

import cpw.mods.fml.common.eventhandler.EventPriority;
import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import cpw.mods.fml.common.gameevent.TickEvent;
import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import net.minecraft.block.Block;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.gui.GuiButton;
import net.minecraft.client.gui.GuiCreateWorld;
import net.minecraft.client.gui.GuiOptions;
import net.minecraft.client.gui.GuiTextField;
import net.minecraft.client.multiplayer.WorldClient;
import net.minecraft.client.renderer.ActiveRenderInfo;
import net.minecraft.client.renderer.Tessellator;
import net.minecraft.client.resources.I18n;
import net.minecraft.world.EnumDifficulty;
import net.minecraftforge.client.GuiIngameForge;
import net.minecraftforge.client.IRenderHandler;
import net.minecraft.enchantment.EnchantmentHelper;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemStack;
import net.minecraft.potion.Potion;
import net.minecraft.util.MathHelper;
import net.minecraft.world.WorldType;
import net.minecraftforge.client.event.EntityViewRenderEvent.FogColors;
import net.minecraftforge.client.event.EntityViewRenderEvent.FogDensity;
import net.minecraftforge.client.event.EntityViewRenderEvent.RenderFogEvent;
import net.minecraftforge.client.event.GuiScreenEvent;
import net.minecraftforge.client.event.RenderBlockOverlayEvent;
import net.minecraftforge.client.event.RenderGameOverlayEvent;

/**
 * 「欧罗巴失联」客户端水下视野渲染处理：
 * <ul>
 *   <li>取消浸入「酸腐核海水」时原版亮蓝色的水下贴图遮罩；</li>
 *   <li>替换为与酸腐核海水同色系、略浑浊且淡雅的橄榄黄绿雾效（裸眼能见度约 8~12 格，近处方块清晰）；</li>
 *   <li>穿戴防化头盔 / 水下呼吸 / 夜视 / 中微子眼镜时拉远视野并提亮，便于深海作业与排查设施。</li>
 * </ul>
 */
@SideOnly(Side.CLIENT)
public final class EuropaClientHandler {

	/** 服务端同步下来的目标雾霾浓度 (0.0 = 洁净室内, 1.0 = 室外全浓雾霾)。 */
	private static volatile float serverTargetHaze = 0.0F;
	/** 客户端平滑插值后的实时雾霾浓度，保证室内外切换/洗涤机净化过渡丝滑无跳变。 */
	private static float smoothedHaze = 0.0F;

	/** 服务端同步下来的欧罗巴强风酸雾暴状态（由 EuropaStormSyncPacket 驱动）。 */
	private static volatile int stormState = EuropaStormManager.STATE_CALM;
	private static volatile float stormWindAngle = 0.0F;
	private static volatile float stormIntensity = 0.0F;
	private static volatile float stormPressureKpa = 101.3F;
	private static volatile int stormRemainingTicks = 0;
	/** 客户端平滑过渡的风暴能见度压低系数 [0..1]（预警 0..0.45，风暴 0.45..1.0）。 */
	private static float smoothedStormVis = 0.0F;
	private static int windHowlCooldown = 0;

	public static void setServerTargetHaze(float haze) {
		serverTargetHaze = MathHelper.clamp_float(haze, 0.0F, 1.0F);
	}

	public static void setStormState(int state, float windAngle, float intensity, float pressureKpa, int remainingTicks) {
		stormState = state;
		stormWindAngle = windAngle;
		stormIntensity = MathHelper.clamp_float(intensity, 0.0F, 1.0F);
		stormPressureKpa = pressureKpa;
		stormRemainingTicks = Math.max(0, remainingTicks);
	}

	/** 航天版 Eeloo 专用天空渲染包装器：潜入酸腐核海/水下时跳过未受雾效遮挡的星空与土星环，彻底修复海底透视与剪影穿帮。 */
	private static IRenderHandler cachedEelooSkyRenderer = null;

	public static IRenderHandler getEelooSkyRenderer() {
		if(cachedEelooSkyRenderer != null) return cachedEelooSkyRenderer;
		try {
			Class<?> cSky = Class.forName("com.hbm.dim.SkyProviderCelestial");
			final IRenderHandler delegate = (IRenderHandler) cSky.newInstance();
			cachedEelooSkyRenderer = new IRenderHandler() {
				@Override
				@SideOnly(Side.CLIENT)
				public void render(float partialTicks, WorldClient world, Minecraft mc) {
					if(world != null && mc != null && mc.renderViewEntity != null) {
						Block viewBlock = ActiveRenderInfo.getBlockAtEntityViewpoint(world, mc.renderViewEntity, partialTicks);
						if(viewBlock != null && viewBlock.getMaterial() != null && viewBlock.getMaterial().isLiquid()) {
							// 水下直接交由 glClearColor + 水下线性雾呈现，避免 SkyProviderCelestial 关闭 GL_FOG 导致天空/土星环穿透海洋
							return;
						}
					}
					delegate.render(partialTicks, world, mc);
				}
			};
		} catch(Throwable ignored) {}
		return cachedEelooSkyRenderer;
	}

	private static boolean isAcidSeaBlock(Block block) {
		return block != null && ModBlocks.acid_nuclear_seawater != null && block == ModBlocks.acid_nuclear_seawater;
	}

	@SubscribeEvent
	public void onClientTick(TickEvent.ClientTickEvent event) {
		if(event.phase != TickEvent.Phase.END) return;
		Minecraft mc = Minecraft.getMinecraft();
		if(mc == null || mc.theWorld == null || mc.thePlayer == null) {
			serverTargetHaze = 0.0F;
			smoothedHaze = 0.0F;
			stormState = EuropaStormManager.STATE_CALM;
			stormIntensity = 0.0F;
			stormPressureKpa = 101.3F;
			stormRemainingTicks = 0;
			smoothedStormVis = 0.0F;
			VolcanoEruptionFX.clearAll();
			return;
		}
		if(!mc.isGamePaused()) {
			VolcanoEruptionFX.tick(mc.theWorld);
		}
		// 欧罗巴失联存档内客户端同步锁定普通难度，防止通过选项菜单改回和平/简单/困难
		if(EuropaLostMode.isEuropaSave(mc.theWorld)) {
			if(mc.gameSettings.difficulty != EnumDifficulty.NORMAL) {
				mc.gameSettings.difficulty = EnumDifficulty.NORMAL;
			}
			if(mc.theWorld.difficultySetting != EnumDifficulty.NORMAL) {
				mc.theWorld.difficultySetting = EnumDifficulty.NORMAL;
			}
		}
		if(!EuropaLostMode.isEuropaWorld(mc.theWorld)) {
			serverTargetHaze = 0.0F;
			smoothedHaze = 0.0F;
			stormState = EuropaStormManager.STATE_CALM;
			stormIntensity = 0.0F;
			stormPressureKpa = 101.3F;
			stormRemainingTicks = 0;
			smoothedStormVis = 0.0F;
			return;
		}
		if(mc.isGamePaused()) return;

		float target = serverTargetHaze;
		float step = 0.025F;
		if(smoothedHaze < target) {
			smoothedHaze = Math.min(target, smoothedHaze + step);
		} else if(smoothedHaze > target) {
			smoothedHaze = Math.max(target, smoothedHaze - step);
		}

		// 平滑插值风暴视野压低系数（预警渐浓 0..0.45，爆发期 0.45..1.0）
		float targetStormVis = 0.0F;
		if(stormState == EuropaStormManager.STATE_WARNING) {
			targetStormVis = stormIntensity * 0.45F;
		} else if(stormState == EuropaStormManager.STATE_STORM) {
			targetStormVis = 0.45F + stormIntensity * 0.55F;
		}
		if(smoothedStormVis < targetStormVis) {
			smoothedStormVis = Math.min(targetStormVis, smoothedStormVis + 0.012F);
		} else if(smoothedStormVis > targetStormVis) {
			smoothedStormVis = Math.max(targetStormVis, smoothedStormVis - 0.012F);
		}
		if(stormRemainingTicks > 0) {
			stormRemainingTicks--;
		}

		// 强风预警与风暴期间：凄厉风啸声 + 沿风向高速横飞的酸绿风沙粒子
		if(smoothedStormVis > 0.08F && !mc.thePlayer.isInWater()) {
			tickStormWindAudioAndParticles(mc);
		}

		// 在室外或未封闭/正在排雾的室内：播撒清晰可见的淡橄榄酸绿漂浮雾霾微粒（近距离环绕视野，室内充气与净化一目了然）
		if(smoothedHaze > 0.06F && !mc.thePlayer.isInWater()) {
			int ambientCount = Math.max(1, Math.round(smoothedHaze * 7.0F));
			for(int i = 0; i < ambientCount; i++) {
				double px = mc.thePlayer.posX + (mc.theWorld.rand.nextDouble() - 0.5D) * 9.0D;
				double py = mc.thePlayer.posY + (mc.theWorld.rand.nextDouble() - 0.25D) * 4.5D;
				double pz = mc.thePlayer.posZ + (mc.theWorld.rand.nextDouble() - 0.5D) * 9.0D;
				mc.theWorld.spawnParticle("mobSpellAmbient", px, py, pz, 0.54D, 0.68D, 0.34D);
			}
			// 浓度较高时混入少量更凝实的同色薄雾粒，让未封闭室内的毒雾悬浮感更直观
			if(smoothedHaze > 0.25F && mc.theWorld.rand.nextFloat() < smoothedHaze) {
				double px = mc.thePlayer.posX + (mc.theWorld.rand.nextDouble() - 0.5D) * 8.0D;
				double py = mc.thePlayer.posY + (mc.theWorld.rand.nextDouble() - 0.2D) * 3.8D;
				double pz = mc.thePlayer.posZ + (mc.theWorld.rand.nextDouble() - 0.5D) * 8.0D;
				mc.theWorld.spawnParticle("mobSpell", px, py, pz, 0.52D, 0.66D, 0.32D);
			}
		}
	}

	/** 驱动强风预警与风暴期间的风啸声（室内/墙后闷响、迎风咆哮）与沿风向横飞的酸雾风粒（迎风被墙体/机器阻挡时彻底不生成粒子）。 */
	private static void tickStormWindAudioAndParticles(Minecraft mc) {
		double wx = Math.cos(stormWindAngle);
		double wz = Math.sin(stormWindAngle);
		boolean indoors = (smoothedHaze < 0.20F);
		boolean playerShielded = indoors || EuropaStormManager.isPointShieldedUpwind(
				mc.theWorld,
				mc.thePlayer.posX,
				mc.thePlayer.posY + mc.thePlayer.height * 0.45D,
				mc.thePlayer.posZ,
				wx, wz, 16);

		if(windHowlCooldown > 0) {
			windHowlCooldown--;
		} else {
			boolean isStorm = (stormState == EuropaStormManager.STATE_STORM);
			float vol = (isStorm ? 0.85F : (0.20F + stormIntensity * 0.45F)) * (indoors ? 0.35F : (playerShielded ? 0.55F : 1.0F));
			float pitch = isStorm ? (0.42F + mc.theWorld.rand.nextFloat() * 0.16F) : (0.52F + mc.theWorld.rand.nextFloat() * 0.18F);
			double sx = mc.thePlayer.posX - wx * 6.0D;
			double sy = mc.thePlayer.posY + 2.0D;
			double sz = mc.thePlayer.posZ - wz * 6.0D;
			mc.theWorld.playSound(sx, sy, sz, "ambient.weather.rain", vol, pitch, false);
			if(isStorm || stormIntensity > 0.55F) {
				mc.theWorld.playSound(sx, sy, sz, "mob.enderdragon.wings", vol * 0.65F, 0.38F + mc.theWorld.rand.nextFloat() * 0.12F, false);
			}
			windHowlCooldown = isStorm ? (24 + mc.theWorld.rand.nextInt(18)) : (50 + mc.theWorld.rand.nextInt(45));
		}

		// 玩家身处室内、墙后或机器遮挡背风区时，不生成任何风沙粒子；迎风开阔处粒子亦逐点避开背风区
		if(!playerShielded) {
			int streakCount = (stormState == EuropaStormManager.STATE_STORM)
					? Math.max(4, Math.round(12.0F * stormIntensity))
					: Math.max(1, Math.round(4.0F * stormIntensity));
			double speed = (stormState == EuropaStormManager.STATE_STORM) ? 0.85D : 0.42D;
			for(int i = 0; i < streakCount; i++) {
				double px = mc.thePlayer.posX - wx * 6.0D + (mc.theWorld.rand.nextDouble() - 0.5D) * 16.0D;
				double py = mc.thePlayer.posY + (mc.theWorld.rand.nextDouble() - 0.2D) * 6.0D;
				double pz = mc.thePlayer.posZ - wz * 6.0D + (mc.theWorld.rand.nextDouble() - 0.5D) * 16.0D;
				if(EuropaStormManager.isPointShieldedUpwind(mc.theWorld, px, py, pz, wx, wz, 12)) continue;
				mc.theWorld.spawnParticle("smoke", px, py, pz, wx * speed, -0.02D, wz * speed);
			}
		}
	}

	/** 暂停菜单「选项」界面中禁用并锁定难度按钮为普通。 */
	@SubscribeEvent
	@SuppressWarnings("unchecked")
	public void onOptionsGuiInit(GuiScreenEvent.InitGuiEvent.Post event) {
		if(!(event.gui instanceof GuiOptions)) return;
		Minecraft mc = Minecraft.getMinecraft();
		if(mc == null || mc.theWorld == null || !EuropaLostMode.isEuropaSave(mc.theWorld)) return;
		String diffPrefix = I18n.format("options.difficulty");
		if(event.buttonList == null) return;
		for(Object obj : event.buttonList) {
			if(obj instanceof GuiButton) {
				GuiButton btn = (GuiButton) obj;
				if(btn.id == 108 || (btn.displayString != null && btn.displayString.startsWith(diffPrefix))) {
					btn.enabled = false;
				}
			}
		}
	}

	private static boolean hasEnhancedUnderseaVision(EntityLivingBase entity) {
		if(entity == null) return false;
		if(entity.isPotionActive(Potion.nightVision)) return true;
		if(EnchantmentHelper.getRespiration(entity) > 0) return true;
		if(entity instanceof EntityPlayer) {
			EntityPlayer player = (EntityPlayer) entity;
			ItemStack helmet = player.inventory.armorInventory[3];
			if(helmet != null) {
				try {
					if(HazmatRegistry.getResistance(helmet) > 0.0D) return true;
					ItemStack headMod = ArmorModHandler.pryMod(helmet, ArmorModHandler.helmet_only);
					if(headMod != null && headMod.getItem() == ModItems.neutrino_goggles) return true;
				} catch(Throwable ignored) {}
			}
		}
		return false;
	}

	@SubscribeEvent(priority = EventPriority.LOWEST, receiveCanceled = true)
	public void onFogDensity(FogDensity event) {
		if(event.entity == null || event.entity.isPotionActive(Potion.blindness)) return;

		if(isAcidSeaBlock(event.block)) {
			boolean enhanced = hasEnhancedUnderseaVision(event.entity);
			float fogStart = enhanced ? 2.5F : 1.2F;
			float fogEnd = enhanced ? 21.0F : 11.0F;

			GL11.glFogi(GL11.GL_FOG_MODE, GL11.GL_LINEAR);
			GL11.glFogf(GL11.GL_FOG_START, fogStart);
			GL11.glFogf(GL11.GL_FOG_END, fogEnd);
			event.density = enhanced ? 0.045F : 0.085F;
			event.setCanceled(true);
			return;
		}

		// 航天版 NTM: Space 的 ModEventHandlerRenderer.thickenFog 会在有大气的行星上取消 FogDensity 事件，
		// 导致后续 RenderFogEvent 被 Forge 跳过；这里以 LOWEST + receiveCanceled 接管，确保航天版室内外雾霾同样生效
		if(event.isCanceled() && event.entity.worldObj != null && EuropaLostMode.isEuropaWorld(event.entity.worldObj)) {
			Minecraft mc = Minecraft.getMinecraft();
			float far = (mc != null && mc.gameSettings != null) ? Math.max(32.0F, mc.gameSettings.renderDistanceChunks * 16.0F) : 128.0F;
			applyEuropaAtmosphericFog(far, false);
			event.density = 0.0F;
		}
	}

	@SubscribeEvent(priority = EventPriority.LOWEST)
	public void onRenderAtmosphericHaze(RenderFogEvent event) {
		if(event.entity == null || event.entity.worldObj == null) return;
		if(isAcidSeaBlock(event.block) || event.entity.isPotionActive(Potion.blindness)) return;
		if(!EuropaLostMode.isEuropaWorld(event.entity.worldObj)) return;

		float far = Math.max(32.0F, event.farPlaneDistance);
		applyEuropaAtmosphericFog(far, event.fogMode == -1);
	}

	/**
	 * 统一设置欧罗巴行星大气线性雾效（原版与航天版通用）：
	 * <ul>
	 *   <li><b>洁净室内 (smoothedHaze = 0)</b>：近处 16 格内完全通透无雾，窗外 16~58 格自然渐起星球雾霾，透过窗户看远处冰川/海洋仍有真实雾霾阻挡；</li>
	 *   <li><b>室外或漏气室内 (smoothedHaze -> 1)</b>：雾面平滑前推至 1.5~36 格，与漂浮雾粒/轻纱共同营造置身毒雾大气的压迫感。</li>
	 * </ul>
	 */
	private static void applyEuropaAtmosphericFog(float far, boolean isSkyPass) {
		float haze = smoothedHaze;
		float sv = smoothedStormVis;
		// 预警与风暴期同步拉近室内外雾距：室内仍保持 11~16 格通透，窗外与室外浓雾压迫感剧增
		float indoorStart = Math.min(far * 0.45F, 16.0F - sv * 4.0F);
		float indoorEnd = Math.min(far, 58.0F - sv * 26.0F);
		float outdoorStart = 1.5F - sv * 0.9F;
		float outdoorEnd = Math.min(far, 36.0F - sv * 18.0F);

		float fogStart = indoorStart + (outdoorStart - indoorStart) * haze;
		float fogEnd = indoorEnd + (outdoorEnd - indoorEnd) * haze;
		if(isSkyPass) {
			fogStart = 0.0F;
		}
		if(GLContext.getCapabilities().GL_NV_fog_distance) {
			GL11.glFogi(0x855A, 0x855B); // GL_FOG_DISTANCE_MODE_NV = GL_EYE_RADIAL_NV，消除室内转头窗外雾边缘突变
		}
		GL11.glFogi(GL11.GL_FOG_MODE, GL11.GL_LINEAR);
		GL11.glFogf(GL11.GL_FOG_START, Math.max(0.0F, fogStart));
		GL11.glFogf(GL11.GL_FOG_END, Math.max(fogStart + 10.0F, fogEnd));
	}

	@SubscribeEvent(priority = EventPriority.LOWEST)
	public void onFogColors(FogColors event) {
		if(event.entity == null || event.entity.isPotionActive(Potion.blindness)) return;

		if(isAcidSeaBlock(event.block)) {
			// 与酸腐核海水同色系，但更淡更通透；结合周边光照（水下照明/夜视/防化镜可明显提亮）
			float bright = 0.72F;
			if(event.entity.worldObj != null) {
				int bx = MathHelper.floor_double(event.entity.posX);
				int by = MathHelper.floor_double(event.entity.posY + event.entity.getEyeHeight());
				int bz = MathHelper.floor_double(event.entity.posZ);
				float light = event.entity.worldObj.getLightBrightness(bx, by, bz);
				bright = 0.56F + light * 0.44F;
			}
			if(hasEnhancedUnderseaVision(event.entity)) {
				bright = Math.min(1.05F, bright + 0.20F);
			}

			// 淡橄榄酸绿基色 (R=0.44, G=0.52, B=0.24)，偏淡且不致盲
			event.red   = MathHelper.clamp_float(0.44F * bright, 0.16F, 0.62F);
			event.green = MathHelper.clamp_float(0.52F * bright, 0.22F, 0.70F);
			event.blue  = MathHelper.clamp_float(0.24F * bright, 0.09F, 0.36F);
			return;
		}

		// 欧罗巴大气淡雾霾色：与酸腐核海水同色系，但更浅更轻薄，并随昼夜光照与强风酸雾暴压暗变浓
		if(event.entity.worldObj != null && EuropaLostMode.isEuropaWorld(event.entity.worldObj)) {
			float sunBright = MathHelper.clamp_float(event.entity.worldObj.getSunBrightness(1.0F), 0.22F, 1.0F);
			float stormDark = 1.0F - smoothedStormVis * 0.28F;
			float targetR = 0.60F * sunBright * stormDark;
			float targetG = 0.67F * sunBright * stormDark;
			float targetB = 0.44F * sunBright * (1.0F - smoothedStormVis * 0.42F);
			// 无论室内看窗外还是身处室外，远景大气雾霾始终保持一致的淡橄榄酸绿色（风暴期更浓）
			float blend = Math.min(0.95F, 0.72F + smoothedHaze * 0.14F + smoothedStormVis * 0.12F);
			event.red   = event.red   + (targetR - event.red)   * blend;
			event.green = event.green + (targetG - event.green) * blend;
			event.blue  = event.blue  + (targetB - event.blue)  * blend;
		}
	}

	@SubscribeEvent(priority = EventPriority.HIGHEST)
	public void onRenderLivingPre(net.minecraftforge.client.event.RenderLivingEvent.Pre event) {
		if(event.entity == null || event.entity instanceof net.minecraft.entity.player.EntityPlayer) return;
		if(com.makentmgreatagain.client.RenderEuropaFish.isHiddenUnderAcidSea(event.entity, 0.5F)) {
			event.setCanceled(true);
		}
	}

	@SubscribeEvent(priority = EventPriority.HIGHEST)
	public void onWaterOverlay(RenderBlockOverlayEvent event) {
		if(event.overlayType != RenderBlockOverlayEvent.OverlayType.WATER || event.player == null) return;
		if(event.player.worldObj == null) return;

		Block viewBlock = ActiveRenderInfo.getBlockAtEntityViewpoint(
				event.player.worldObj, event.player, event.renderPartialTicks);
		if(isAcidSeaBlock(viewBlock)) {
			// 去掉原版刺眼的亮蓝 underwater.png 贴屏遮罩
			event.setCanceled(true);
		}
	}

	@SubscribeEvent(priority = EventPriority.NORMAL)
	public void onSubmergedTint(RenderGameOverlayEvent.Pre event) {
		if(event.type != RenderGameOverlayEvent.ElementType.HELMET) return;
		Minecraft mc = Minecraft.getMinecraft();
		if(mc == null || mc.thePlayer == null || mc.theWorld == null) return;
		if(mc.thePlayer.isPotionActive(Potion.blindness)) return;

		Block viewBlock = ActiveRenderInfo.getBlockAtEntityViewpoint(
				mc.theWorld, mc.thePlayer, event.partialTicks);
		int color = 0;
		if(isAcidSeaBlock(viewBlock)) {
			// 极淡的同色半透明水下轻纱（14% 不透明度，穿防化/夜视降至 8%），绝不遮挡视线
			int alpha = hasEnhancedUnderseaVision(mc.thePlayer) ? 0x16 : 0x24;
			color = (alpha << 24) | 0x6F843C;
		} else if(EuropaLostMode.isEuropaWorld(mc.theWorld) && smoothedHaze > 0.04F) {
			// 清晰可辨的淡橄榄酸绿大气雾霾轻纱（满浓度约 13% 不透明度，室内漏气弥漫与洗涤机缓慢排雾对比鲜明）
			int alpha = Math.max(2, Math.min(0x22, Math.round(smoothedHaze * 34.0F)));
			color = (alpha << 24) | 0x86A154;
		} else {
			return;
		}

		int w = event.resolution.getScaledWidth();
		int h = event.resolution.getScaledHeight();
		GL11.glPushAttrib(GL11.GL_ENABLE_BIT | GL11.GL_COLOR_BUFFER_BIT);
		GL11.glDisable(GL11.GL_DEPTH_TEST);
		GL11.glEnable(GL11.GL_BLEND);
		Gui.drawRect(0, 0, w, h, color);
		GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
		GL11.glPopAttrib();
	}

	/** 欧罗巴失联世界或佩戴 PLSS 时隐藏原版水下气泡栏，避免与 PLSS 氧气条重叠。 */
	@SubscribeEvent(priority = EventPriority.HIGH)
	public void onHideAirBubbles(RenderGameOverlayEvent.Pre event) {
		if(event.type != RenderGameOverlayEvent.ElementType.AIR) return;
		Minecraft mc = Minecraft.getMinecraft();
		if(mc == null || mc.thePlayer == null || mc.theWorld == null) return;
		if(EuropaLostMode.isEuropaWorld(mc.theWorld)
				|| ItemEuropaPLSS.getInstalledPLSS(mc.thePlayer) != null) {
			event.setCanceled(true);
		}
	}

	/** 佩戴胸甲 PLSS 时在饥饿条上方绘制青蓝氧气余量条（参考航天版 PLSS HUD）。 */
	@SubscribeEvent
	public void onRenderPlssOxygenBar(RenderGameOverlayEvent.Post event) {
		if(event.type != RenderGameOverlayEvent.ElementType.FOOD) return;
		Minecraft mc = Minecraft.getMinecraft();
		if(mc == null || mc.thePlayer == null || mc.thePlayer.capabilities.isCreativeMode) return;

		ItemStack plss = ItemEuropaPLSS.getInstalledPLSS(mc.thePlayer);
		// 仅对本附属 PLSS 绘制氧气条；航天版原生 hbm:item.oxy_plss 已有自带 HUD，避免双条重叠
		if(plss == null || !(plss.getItem() instanceof ItemEuropaPLSS)) return;

		float ratio = (float) ItemEuropaPLSS.getOxygen(plss) / (float) ItemEuropaPLSS.MAX_OXYGEN;
		if(ratio < 0.0F) ratio = 0.0F;
		if(ratio > 1.0F) ratio = 1.0F;

		int width = event.resolution.getScaledWidth();
		int height = event.resolution.getScaledHeight();
		int right = width / 2 + 91;
		int top = height - GuiIngameForge.right_height + 2;

		GL11.glPushAttrib(GL11.GL_ENABLE_BIT | GL11.GL_CURRENT_BIT);
		GL11.glDisable(GL11.GL_TEXTURE_2D);
		Tessellator tess = Tessellator.instance;
		tess.startDrawingQuads();
		// 深灰底框
		tess.setColorOpaque_F(0.20F, 0.22F, 0.24F);
		tess.addVertex(right - 81.5D, top - 0.5D, 0.0D);
		tess.addVertex(right - 81.5D, top + 4.5D, 0.0D);
		tess.addVertex(right + 0.5D,  top + 4.5D, 0.0D);
		tess.addVertex(right + 0.5D,  top - 0.5D, 0.0D);
		// 余量进度条：满氧青蓝 -> 低氧橙红警示
		tess.setColorOpaque_F(1.0F - ratio, Math.min(1.0F, ratio * 0.95F + 0.05F), ratio);
		tess.addVertex(right - 81.0D * ratio, top,       0.0D);
		tess.addVertex(right - 81.0D * ratio, top + 4.0D, 0.0D);
		tess.addVertex(right,                 top + 4.0D, 0.0D);
		tess.addVertex(right,                 top,       0.0D);
		tess.draw();
		GL11.glEnable(GL11.GL_TEXTURE_2D);
		GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
		GL11.glPopAttrib();

		GuiIngameForge.right_height += 6;
	}

	// ---- 创建世界界面：选择「欧罗巴失联」时自动将默认世界名切换为「欧罗巴失联 / Europa Lost」 ----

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
			// 兜底：若字段名被重映射，按声明顺序取首个 GuiTextField（世界名称输入框）
			if(fWorldNameBox == null) {
				for(Field f : GuiCreateWorld.class.getDeclaredFields()) {
					if(f.getType() == GuiTextField.class) {
						f.setAccessible(true);
						fWorldNameBox = f;
						break;
					}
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

	@SubscribeEvent
	public void onCreateWorldInit(GuiScreenEvent.InitGuiEvent.Post event) {
		if(event.gui instanceof GuiCreateWorld) {
			syncEuropaDefaultWorldName((GuiCreateWorld) event.gui);
		}
	}

	@SubscribeEvent
	public void onCreateWorldAction(GuiScreenEvent.ActionPerformedEvent.Post event) {
		if(event.gui instanceof GuiCreateWorld) {
			syncEuropaDefaultWorldName((GuiCreateWorld) event.gui);
		}
	}

	private static void syncEuropaDefaultWorldName(GuiCreateWorld gui) {
		ensureCreateWorldReflection();
		if(fSelectedIndex == null || fWorldNameBox == null) return;
		try {
			int idx = fSelectedIndex.getInt(gui);
			GuiTextField box = (GuiTextField) fWorldNameBox.get(gui);
			if(box == null) return;

			WorldType wt = (idx >= 0 && idx < WorldType.worldTypes.length) ? WorldType.worldTypes[idx] : null;
			String vanillaDef = I18n.format("selectWorld.newWorld");
			String europaDef = I18n.format("generator.europa_lost");
			String cur = box.getText() == null ? "" : box.getText().trim();

			if(wt != null && wt == EuropaLostMode.EUROPA_LOST) {
				if(cur.isEmpty() || cur.equals(vanillaDef) || cur.equals("New World") || cur.equals("新的世界")) {
					box.setText(europaDef);
					if(fLocalizedName != null) fLocalizedName.set(gui, europaDef);
					if(mUpdateFolderName != null) mUpdateFolderName.invoke(gui);
				}
			} else {
				if(cur.equals(europaDef) || cur.equals("Europa Lost") || cur.equals("欧罗巴失联")) {
					box.setText(vanillaDef);
					if(fLocalizedName != null) fLocalizedName.set(gui, vanillaDef);
					if(mUpdateFolderName != null) mUpdateFolderName.invoke(gui);
				}
			}
		} catch(Throwable ignored) {}
	}
}
