package com.makentmgreatagain.europa;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.List;

import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GLContext;

import com.hbm.handler.ArmorModHandler;
import com.hbm.handler.HazmatRegistry;
import com.makentmgreatagain.init.ModBlocks;
import com.makentmgreatagain.init.ModItems;
import com.makentmgreatagain.init.ModNetwork;
import com.makentmgreatagain.packet.GullWhistleModePacket;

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
import net.minecraft.client.particle.EffectRenderer;
import net.minecraft.client.particle.EntityBubbleFX;
import net.minecraft.client.particle.EntityDropParticleFX;
import net.minecraft.client.particle.EntityFX;
import net.minecraft.client.particle.EntityRainFX;
import net.minecraft.client.particle.EntitySmokeFX;
import net.minecraft.client.particle.EntitySplashFX;
import net.minecraft.client.particle.EntitySuspendFX;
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
import net.minecraftforge.client.event.MouseEvent;
import net.minecraftforge.client.event.EntityViewRenderEvent.RenderFogEvent;
import net.minecraftforge.client.event.GuiScreenEvent;
import net.minecraftforge.client.event.RenderBlockOverlayEvent;
import net.minecraftforge.client.event.RenderGameOverlayEvent;
import net.minecraftforge.client.event.RenderWorldLastEvent;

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
	private static volatile float serverTargetHaze = 1.0F;
	/** 与 serverTargetHaze 对应的维度 ID，防止专用服切维瞬间提前抵达的雾霾同步包被上一维度 Tick 清零。 */
	private static volatile int serverTargetHazeDim = Integer.MIN_VALUE;
	/** 客户端平滑插值后的实时雾霾浓度，保证室内外切换/洗涤机净化过渡丝滑无跳变。 */
	private static float smoothedHaze = 0.0F;
	/** 客户端帧计数与 RenderFogEvent 心跳，用于检测 OptiFine/第三方模组跳过 RenderFogEvent 时自动由 FogDensity 接管。 */
	private static int clientTickCounter = 0;
	private static int lastRenderFogTick = -1000;
	private static int ticksInEuropa = 0;

	/** 服务端同步下来的欧罗巴强风酸雾暴状态（由 EuropaStormSyncPacket 驱动）。 */
	private static volatile int stormState = EuropaStormManager.STATE_CALM;
	private static volatile float stormWindAngle = 0.0F;
	private static volatile float stormIntensity = 0.0F;
	private static volatile float stormPressureKpa = 101.3F;
	private static volatile int stormRemainingTicks = 0;
	/** 客户端平滑过渡的风暴能见度压低系数 [0..1]（预警 0..0.45，风暴 0.45..1.0）。 */
	private static float smoothedStormVis = 0.0F;
	/** 客户端平滑过渡的风力倾斜系数 [0..1]（平静 0，预警 0.12..0.50，风暴 0.68..1.0）。 */
	private static float smoothedWindFactor = 0.0F;
	/** 客户端平滑过渡的酸雨强度 [0..1]，用于联动雾效压暗、屏幕雨雾与风压斜雨。 */
	private static float smoothedRain = 0.0F;
	private static int windHowlCooldown = 0;

	public static float getStormWindAngle() {
		return stormWindAngle;
	}

	/** 返回客户端平滑过渡后的当前有效风力系数 [0..1]，供酸雨渲染器驱动丝滑连续的斜风骤雨动画。 */
	public static float getEffectiveWindFactor() {
		return smoothedWindFactor;
	}

	public static float getSmoothedRain() {
		return smoothedRain;
	}

	/** 客户端是否处于欧罗巴/多组分密闭舱室可支持明火燃烧的环境（由服务端经 roomHazardFlags bit 4 权威同步）。 */
	public static boolean canClientCombustOnEuropa() {
		return (clientRoomHazard & 16) != 0;
	}

	/** 客户端所处密闭舱室是否存在达到闪燃阈值的可燃气体（由服务端经 roomHazardFlags bit 3 同步）。 */
	public static boolean canClientFlashoverOnEuropa() {
		return (clientRoomHazard & 8) != 0;
	}

	/** 客户端是否正处于已激活的多组分密闭/泄压舱室内（全星球通用）。 */
	public static boolean isClientInActiveMultiGasRoom() {
		return clientActiveRoomDim != Integer.MIN_VALUE
				&& (clientRoomStatus == EuropaRoomAtmosphere.STATUS_SEALED
				|| clientRoomStatus == EuropaRoomAtmosphere.STATUS_DEPRESSURIZING);
	}

	public static void setServerTargetHaze(float haze) {
		serverTargetHaze = MathHelper.clamp_float(haze, 0.0F, 1.0F);
	}

	/** 服务端同步下来的当前玩家所在舱室气池状态（-1 = 室外/无舱室，-2 = 航天版室外遥测，0 = 密闭，1 = 泄压中）。 */
	private static volatile int clientActiveRoomDim = Integer.MIN_VALUE;
	private static volatile int clientRoomStatus = -1;
	private static volatile float clientRoomO2 = 0.0F;
	private static volatile float clientRoomCO2 = 0.0F;
	private static volatile float clientRoomOther = 0.0F;
	private static volatile int clientRoomHazard = 0;

	/** 随身大气检测仪详细遥测快照（气压 kPa + 全部气态流体组分，与洗涤机完全一致）。 */
	private static volatile int clientSpaceDetailDim = Integer.MIN_VALUE;
	private static volatile float clientPressureKpa = 101.3F;
	private static volatile int clientRoomVolume = 0;
	private static volatile float clientRoomRaw = 1.0F;
	private static volatile float clientRoomSmoke = 0.0F;
	private static volatile float clientRoomSteam = 0.0F;
	private static volatile int clientOtherGasTotalTypes = 0;
	private static volatile String[] clientOtherGasNames = new String[0];
	private static volatile float[] clientOtherGasRatios = new float[0];
	private static volatile byte[] clientOtherGasFlags = new byte[0];

	/** 服务端权威同步的室内毒气/腐蚀/放射性气体视觉与听觉状态（仅欧罗巴洁净室内生效，离线/切维自动清零）。 */
	private static volatile int serverGasFogColor = 0xBAB572;
	private static volatile float serverGasFogDensity = 0.0F;
	private static volatile byte serverGasBuoyancy = 0;
	private static volatile float serverGasVignetteStrength = 0.0F;
	private static volatile int serverGasVignetteColor = 0xA8C832;
	private static volatile byte serverGasAudioFlags = 0;

	private static float smoothedGasFog = 0.0F;
	private static float smoothedGasR = 0.73F;
	private static float smoothedGasG = 0.71F;
	private static float smoothedGasB = 0.45F;
	private static float smoothedGasVignette = 0.0F;
	private static int gasCoughCooldown = 0;
	private static int gasFizzCooldown = 0;
	private static int gasGeigerCooldown = 0;

	private static void resetGasVisualState() {
		serverGasFogDensity = 0.0F;
		serverGasBuoyancy = 0;
		serverGasVignetteStrength = 0.0F;
		serverGasAudioFlags = 0;
		smoothedGasFog = 0.0F;
		smoothedGasVignette = 0.0F;
		gasCoughCooldown = 0;
		gasFizzCooldown = 0;
		gasGeigerCooldown = 0;
	}

	public static void setServerGasVisualState(boolean inEuropaWorld, int dimensionId,
			int fogColorRgb, float fogDensity, byte buoyancy,
			float vignetteStrength, int vignetteColorRgb, byte audioFlags) {
		if(inEuropaWorld || clientActiveRoomDim == dimensionId) {
			serverGasFogColor = fogColorRgb & 0xFFFFFF;
			serverGasFogDensity = MathHelper.clamp_float(fogDensity, 0.0F, 1.0F);
			serverGasBuoyancy = buoyancy;
			serverGasVignetteStrength = MathHelper.clamp_float(vignetteStrength, 0.0F, 1.0F);
			serverGasVignetteColor = vignetteColorRgb & 0xFFFFFF;
			serverGasAudioFlags = audioFlags;
		} else {
			// 走出非欧罗巴多组分气密室时平滑淡出目标值，避免突兀跳变
			serverGasFogDensity = 0.0F;
			serverGasBuoyancy = 0;
			serverGasVignetteStrength = 0.0F;
			serverGasAudioFlags = 0;
		}
	}

	public static void setServerDetectorDetail(float pressureKpa, int roomVolume,
			float rawRatio, float smokeRatio, float steamRatio,
			int totalOtherTypes, String[] otherNames, float[] otherRatios, byte[] otherFlags) {
		clientPressureKpa = pressureKpa;
		clientRoomVolume = Math.max(0, roomVolume);
		clientRoomRaw = MathHelper.clamp_float(rawRatio, 0.0F, 1.0F);
		clientRoomSmoke = MathHelper.clamp_float(smokeRatio, 0.0F, 1.0F);
		clientRoomSteam = MathHelper.clamp_float(steamRatio, 0.0F, 1.0F);
		clientOtherGasTotalTypes = Math.max(0, totalOtherTypes);
		clientOtherGasNames = otherNames != null ? otherNames : new String[0];
		clientOtherGasRatios = otherRatios != null ? otherRatios : new float[0];
		clientOtherGasFlags = otherFlags != null ? otherFlags : new byte[0];
	}

	public static void setServerAtmosphereState(float haze, boolean inEuropa, int dimId) {
		setServerAtmosphereState(haze, inEuropa, dimId, (byte) -1, 0.0F, 0.0F, 0.0F, (byte) 0);
	}

	public static void setServerAtmosphereState(float haze, boolean inEuropa, int dimId,
			byte roomStatus, float o2Ratio, float co2Ratio, float otherRatio, byte hazardFlags) {
		boolean activeRoom = (roomStatus == EuropaRoomAtmosphere.STATUS_SEALED
				|| roomStatus == EuropaRoomAtmosphere.STATUS_DEPRESSURIZING);
		if(inEuropa) {
			clientSpaceDetailDim = Integer.MIN_VALUE;
			serverTargetHaze = MathHelper.clamp_float(haze, 0.0F, 1.0F);
			serverTargetHazeDim = dimId;
			clientActiveRoomDim = activeRoom ? dimId : Integer.MIN_VALUE;
			clientRoomStatus = roomStatus;
			clientRoomO2 = MathHelper.clamp_float(o2Ratio, 0.0F, 1.0F);
			clientRoomCO2 = MathHelper.clamp_float(co2Ratio, 0.0F, 1.0F);
			clientRoomOther = MathHelper.clamp_float(otherRatio, 0.0F, 1.0F);
			clientRoomHazard = hazardFlags & 0xFF;
			if(!activeRoom) {
				clientPressureKpa = stormPressureKpa;
				clientRoomVolume = 0;
				clientRoomRaw = 1.0F;
				clientRoomSmoke = 0.0F;
				clientRoomSteam = 0.0F;
				clientOtherGasTotalTypes = 0;
				clientOtherGasNames = new String[0];
				clientOtherGasRatios = new float[0];
				clientOtherGasFlags = new byte[0];
			}
		} else if(activeRoom) {
			// 非欧罗巴星球（地球/Duna/Eve/Tekto/Laythe/真空星/轨道站）的已激活多组分气密/泄压舱室
			serverTargetHaze = 0.0F;
			serverTargetHazeDim = Integer.MIN_VALUE;
			clientSpaceDetailDim = dimId;
			clientActiveRoomDim = dimId;
			clientRoomStatus = roomStatus;
			clientRoomO2 = MathHelper.clamp_float(o2Ratio, 0.0F, 1.0F);
			clientRoomCO2 = MathHelper.clamp_float(co2Ratio, 0.0F, 1.0F);
			clientRoomOther = MathHelper.clamp_float(otherRatio, 0.0F, 1.0F);
			clientRoomHazard = hazardFlags & 0xFF;
		} else if(roomStatus == (byte) -2) {
			// 航天版非欧罗巴维度（其他星球/轨道站/室外）服务端权威大气遥测
			serverTargetHaze = 0.0F;
			serverTargetHazeDim = Integer.MIN_VALUE;
			clientSpaceDetailDim = dimId;
			clientActiveRoomDim = Integer.MIN_VALUE;
			clientRoomStatus = -2;
			clientRoomO2 = MathHelper.clamp_float(o2Ratio, 0.0F, 1.0F);
			clientRoomCO2 = MathHelper.clamp_float(co2Ratio, 0.0F, 1.0F);
			clientRoomOther = MathHelper.clamp_float(otherRatio, 0.0F, 1.0F);
			clientRoomHazard = hazardFlags & 0xFF;
		} else if(serverTargetHazeDim == dimId || clientActiveRoomDim == dimId
				|| clientSpaceDetailDim == dimId || serverTargetHazeDim == Integer.MIN_VALUE) {
			serverTargetHaze = 0.0F;
			serverTargetHazeDim = Integer.MIN_VALUE;
			clientSpaceDetailDim = Integer.MIN_VALUE;
			clientActiveRoomDim = Integer.MIN_VALUE;
			clientRoomStatus = -1;
			clientRoomO2 = 0.0F;
			clientRoomCO2 = 0.0F;
			clientRoomOther = 0.0F;
			clientRoomHazard = 0;
			clientPressureKpa = 101.3F;
			clientRoomVolume = 0;
			clientOtherGasTotalTypes = 0;
			clientOtherGasNames = new String[0];
			clientOtherGasRatios = new float[0];
			clientOtherGasFlags = new byte[0];
		}
	}

	public static void setStormState(int state, float windAngle, float intensity, float pressureKpa, int remainingTicks) {
		stormState = state;
		stormWindAngle = windAngle;
		stormIntensity = MathHelper.clamp_float(intensity, 0.0F, 1.0F);
		stormPressureKpa = pressureKpa;
		stormRemainingTicks = Math.max(0, remainingTicks);
		EuropaStormManager.setClientStormActive(
				stormState == EuropaStormManager.STATE_STORM && stormIntensity > 0.15F);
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

	/** 航天版 Eeloo 专用天气屏蔽器：覆盖 WorldProviderCelestial.getWeatherRenderer()，由 RenderWorldLast 统一渲染单层绿色酸雨。 */
	public static IRenderHandler getEelooWeatherRenderer() {
		return EuropaAcidRainRenderer.SUPPRESS_VANILLA;
	}

	private static boolean isAcidSeaBlock(Block block) {
		return block != null && ModBlocks.acid_nuclear_seawater != null && block == ModBlocks.acid_nuclear_seawater;
	}

	private static boolean isNonAcidLiquidBlock(Block block) {
		return block != null && !isAcidSeaBlock(block) && block.getMaterial().isLiquid();
	}

	@SubscribeEvent
	public void onClientTick(TickEvent.ClientTickEvent event) {
		if(event.phase != TickEvent.Phase.END) return;
		clientTickCounter++;
		Minecraft mc = Minecraft.getMinecraft();
		if(mc == null || mc.theWorld == null || mc.thePlayer == null) {
			serverTargetHaze = 1.0F;
			serverTargetHazeDim = Integer.MIN_VALUE;
			clientSpaceDetailDim = Integer.MIN_VALUE;
			clientActiveRoomDim = Integer.MIN_VALUE;
			clientRoomStatus = -1;
			clientRoomO2 = 0.0F;
			clientRoomCO2 = 0.0F;
			clientRoomOther = 0.0F;
			clientRoomHazard = 0;
			smoothedHaze = 0.0F;
			ticksInEuropa = 0;
			stormState = EuropaStormManager.STATE_CALM;
			stormIntensity = 0.0F;
			stormPressureKpa = 101.3F;
			stormRemainingTicks = 0;
			EuropaStormManager.setClientStormActive(false);
			smoothedStormVis = 0.0F;
			smoothedWindFactor = 0.0F;
			smoothedRain = 0.0F;
			resetGasVisualState();
			VolcanoEruptionFX.clearAll();
			HeadlampLightController.clear();
			EuropaLostMode.clearClientSyncedState();
			return;
		}
		if(!mc.isGamePaused()) {
			VolcanoEruptionFX.tick(mc.theWorld);
			HeadlampLightController.tick(mc);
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
			if(!mc.isGamePaused()) {
				// 即使在其他维度倾倒酸腐核海水，下水溅花与气泡同样保持酸绿核海风格
				recolorAcidSeawaterAndRainParticles(mc, false);
			}
			if(mc.theWorld.provider != null
					&& mc.theWorld.provider.getWeatherRenderer() == EuropaAcidRainRenderer.SUPPRESS_VANILLA) {
				mc.theWorld.provider.setWeatherRenderer(null);
			}
			int curDim = mc.theWorld.provider != null ? mc.theWorld.provider.dimensionId : Integer.MIN_VALUE;
			if(serverTargetHazeDim == curDim || serverTargetHazeDim == Integer.MIN_VALUE) {
				serverTargetHaze = 1.0F;
			}
			smoothedHaze = 0.0F;
			ticksInEuropa = 0;
			stormState = EuropaStormManager.STATE_CALM;
			stormIntensity = 0.0F;
			stormPressureKpa = 101.3F;
			stormRemainingTicks = 0;
			EuropaStormManager.setClientStormActive(false);
			smoothedStormVis = 0.0F;
			smoothedWindFactor = 0.0F;
			smoothedRain = 0.0F;
			if(clientActiveRoomDim != Integer.MIN_VALUE && clientActiveRoomDim != curDim) {
				clientActiveRoomDim = Integer.MIN_VALUE;
				clientRoomStatus = -1;
				resetGasVisualState();
			} else if(!mc.isGamePaused()) {
				boolean inActiveRoomHere = (clientActiveRoomDim == curDim);
				float targetGasFog = inActiveRoomHere ? serverGasFogDensity : 0.0F;
				if(smoothedGasFog < targetGasFog) {
					smoothedGasFog = Math.min(targetGasFog, smoothedGasFog + 0.030F);
				} else if(smoothedGasFog > targetGasFog) {
					smoothedGasFog = Math.max(targetGasFog, smoothedGasFog - 0.040F);
				}
				if(targetGasFog > 0.005F) {
					float tr = ((serverGasFogColor >> 16) & 0xFF) / 255.0F;
					float tg = ((serverGasFogColor >> 8) & 0xFF) / 255.0F;
					float tb = (serverGasFogColor & 0xFF) / 255.0F;
					if(smoothedGasFog <= 0.035F) {
						smoothedGasR = tr;
						smoothedGasG = tg;
						smoothedGasB = tb;
					} else {
						smoothedGasR += (tr - smoothedGasR) * 0.10F;
						smoothedGasG += (tg - smoothedGasG) * 0.10F;
						smoothedGasB += (tb - smoothedGasB) * 0.10F;
					}
				}
				float targetVig = inActiveRoomHere ? serverGasVignetteStrength : 0.0F;
				if(smoothedGasVignette < targetVig) {
					smoothedGasVignette = Math.min(targetVig, smoothedGasVignette + 0.035F);
				} else if(smoothedGasVignette > targetVig) {
					smoothedGasVignette = Math.max(targetVig, smoothedGasVignette - 0.045F);
				}
				if(inActiveRoomHere && (smoothedGasFog > 0.025F || serverGasAudioFlags != 0 || clientRoomSteam >= 0.005F)) {
					tickIndoorGasParticlesAndAudio(mc);
				}
			}
			return;
		}
		// 客户端同步瞬清夜视效果，防止喝药水/装备触发瞬间出现 1 帧闪烁
		if(mc.thePlayer.isPotionActive(Potion.nightVision)) {
			mc.thePlayer.removePotionEffectClient(Potion.nightVision.id);
		}
		ticksInEuropa++;
		if(mc.theWorld.provider != null
				&& mc.theWorld.provider.getWeatherRenderer() != EuropaAcidRainRenderer.SUPPRESS_VANILLA) {
			mc.theWorld.provider.setWeatherRenderer(EuropaAcidRainRenderer.SUPPRESS_VANILLA);
		}
		if(mc.isGamePaused()) return;

		float targetWind = 0.0F;
		if(stormState == EuropaStormManager.STATE_WARNING) {
			targetWind = 0.12F + stormIntensity * 0.38F;
		} else if(stormState == EuropaStormManager.STATE_STORM) {
			targetWind = 0.68F + stormIntensity * 0.32F;
		}
		if(smoothedWindFactor < targetWind) {
			smoothedWindFactor = Math.min(targetWind, smoothedWindFactor + 0.025F);
		} else if(smoothedWindFactor > targetWind) {
			smoothedWindFactor = Math.max(targetWind, smoothedWindFactor - 0.025F);
		}

		EuropaAcidRainRenderer.INSTANCE.tick(smoothedWindFactor);

		float targetRain = MathHelper.clamp_float(mc.theWorld.getRainStrength(1.0F), 0.0F, 1.0F);
		if(smoothedRain < targetRain) {
			smoothedRain = Math.min(targetRain, smoothedRain + 0.02F);
		} else if(smoothedRain > targetRain) {
			smoothedRain = Math.max(targetRain, smoothedRain - 0.02F);
		}

		// 实时将酸腐核海水的水花/气泡/水下悬浮粒/顶板滴液与酸雨落地溅滴转换为酸黄绿核海特效（晴雨通用，不污染淡水）
		recolorAcidSeawaterAndRainParticles(mc, smoothedRain > 0.05F);
		if(smoothedRain > 0.05F
				&& !mc.thePlayer.isInWater()
				&& !ChunkProviderEuropaLost.isInVolcanoHeatZone(mc.theWorld, mc.thePlayer.posX, mc.thePlayer.posZ)) {
			tickAcidRainSplashParticles(mc);
		}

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

		// 平滑插值室内有毒/腐蚀/放射性气体雾效与生理晕影，并驱动浮力气体粒子与听觉提示
		float targetGasFog = (smoothedHaze < 0.45F) ? serverGasFogDensity : 0.0F;
		if(smoothedGasFog < targetGasFog) {
			smoothedGasFog = Math.min(targetGasFog, smoothedGasFog + 0.030F);
		} else if(smoothedGasFog > targetGasFog) {
			smoothedGasFog = Math.max(targetGasFog, smoothedGasFog - 0.035F);
		}
		if(targetGasFog > 0.005F) {
			float tr = ((serverGasFogColor >> 16) & 0xFF) / 255.0F;
			float tg = ((serverGasFogColor >> 8) & 0xFF) / 255.0F;
			float tb = (serverGasFogColor & 0xFF) / 255.0F;
			if(smoothedGasFog <= 0.035F) {
				smoothedGasR = tr;
				smoothedGasG = tg;
				smoothedGasB = tb;
			} else {
				smoothedGasR += (tr - smoothedGasR) * 0.10F;
				smoothedGasG += (tg - smoothedGasG) * 0.10F;
				smoothedGasB += (tb - smoothedGasB) * 0.10F;
			}
		}
		float targetVig = (smoothedHaze < 0.45F) ? serverGasVignetteStrength : 0.0F;
		if(smoothedGasVignette < targetVig) {
			smoothedGasVignette = Math.min(targetVig, smoothedGasVignette + 0.035F);
		} else if(smoothedGasVignette > targetVig) {
			smoothedGasVignette = Math.max(targetVig, smoothedGasVignette - 0.045F);
		}
		if(smoothedHaze < 0.45F && (smoothedGasFog > 0.025F || serverGasAudioFlags != 0 || clientRoomSteam >= 0.005F)) {
			tickIndoorGasParticlesAndAudio(mc);
		}
	}

	/**
	 * 欧罗巴洁净室内部有色毒气/腐蚀气/放射性气体粒子与生理听觉提示（参数完全由服务端同步驱动，零客户端不同步）：
	 * <ul>
	 *   <li>按气体真实密度浮力分层：氯气/光气/芥子气/六氟化铀等重气贴地沉积，蒸汽/氨/氚等轻气上浮；</li>
	 *   <li>粒子颜色直接取自服务端按分压加权的流体真实 RGB 颜色；</li>
	 *   <li>咳嗽/腐蚀嘶嘶声仅在服务端判定玩家防护不足时触发，佩戴有效面具/防化服后自动静默。</li>
	 * </ul>
	 */
	private static void tickIndoorGasParticlesAndAudio(Minecraft mc) {
		if(mc == null || mc.theWorld == null || mc.thePlayer == null || mc.thePlayer.isInWater()) return;
		WorldClient world = mc.theWorld;
		EntityPlayer player = mc.thePlayer;

		// 1. 室内彩色漂浮气体粒子（尊重粒子画质设置，低开销）
		if(smoothedGasFog > 0.025F && mc.effectRenderer != null
				&& mc.gameSettings != null && mc.gameSettings.particleSetting < 2
				&& (clientTickCounter & 1) == 0) {
			int count = 1 + (int) (smoothedGasFog * 3.5F);
			if(mc.gameSettings.particleSetting == 1) {
				count = Math.max(1, count / 2);
			}
			byte buoy = serverGasBuoyancy;
			double baseFootY = player.boundingBox != null ? player.boundingBox.minY : (player.posY - player.yOffset);
			for(int i = 0; i < count; i++) {
				double angle = world.rand.nextDouble() * Math.PI * 2.0D;
				double dist = 1.4D + world.rand.nextDouble() * 7.2D;
				double px = player.posX + Math.cos(angle) * dist;
				double pz = player.posZ + Math.sin(angle) * dist;
				double py;
				double vx = (world.rand.nextDouble() - 0.5D) * 0.026D;
				double vy;
				double vz = (world.rand.nextDouble() - 0.5D) * 0.026D;
				float scale;
				if(buoy < 0) {
					// 重毒气贴地沉降翻涌（距地面 0.15~1.55 格）
					py = baseFootY + 0.15D + world.rand.nextDouble() * 1.40D;
					vy = -0.008D - world.rand.nextDouble() * 0.008D;
					scale = 1.45F + world.rand.nextFloat() * 1.05F;
				} else if(buoy > 0) {
					// 轻气体向上飘散
					py = baseFootY + 0.70D + world.rand.nextDouble() * 2.50D;
					vy = 0.020D + world.rand.nextDouble() * 0.018D;
					scale = 1.25F + world.rand.nextFloat() * 0.85F;
				} else {
					py = baseFootY + 0.30D + world.rand.nextDouble() * 2.30D;
					vy = (world.rand.nextDouble() - 0.45D) * 0.014D;
					scale = 1.35F + world.rand.nextFloat() * 0.95F;
				}
				int bx = MathHelper.floor_double(px);
				int by = MathHelper.floor_double(py);
				int bz = MathHelper.floor_double(pz);
				if(by < 1 || by > 253 || !world.blockExists(bx, by, bz)) continue;
				if(world.getBlock(bx, by, bz).isOpaqueCube()) continue;
				// 避免薄墙另一侧露天室外刷出室内毒气粒子
				if(world.getPrecipitationHeight(bx, bz) <= by + 1 && world.canBlockSeeTheSky(bx, by, bz)) continue;

				EntitySmokeFX fx = new EntitySmokeFX(world, px, py, pz, vx, vy, vz, scale);
				float shade = 0.82F + world.rand.nextFloat() * 0.24F;
				fx.setRBGColorF(
						MathHelper.clamp_float(smoothedGasR * shade, 0.06F, 1.0F),
						MathHelper.clamp_float(smoothedGasG * shade, 0.06F, 1.0F),
						MathHelper.clamp_float(smoothedGasB * shade, 0.06F, 1.0F));
				mc.effectRenderer.addEffect(fx);
			}
		}

		// 1.5 室内高浓度水蒸气：在玩家附近的天花板/高墙面刷轻量原版 dripWater 滴水粒子（零区块重建开销，配合低频真水凝结）
		if(clientRoomSteam >= 0.005F && mc.gameSettings != null && mc.gameSettings.particleSetting < 2
				&& (clientTickCounter % 3) == 0) {
			int dripAttempts = (mc.gameSettings.particleSetting == 1) ? 2 : 4;
			int px0 = MathHelper.floor_double(player.posX);
			int py0 = MathHelper.floor_double(player.posY);
			int pz0 = MathHelper.floor_double(player.posZ);
			for(int i = 0; i < dripAttempts; i++) {
				int dx = world.rand.nextInt(13) - 6;
				int dy = world.rand.nextInt(6);
				int dz = world.rand.nextInt(13) - 6;
				int bx = px0 + dx, by = py0 + dy, bz = pz0 + dz;
				if(by < 2 || by > 252 || !world.blockExists(bx, by, bz)) continue;
				if(world.getBlock(bx, by, bz).isOpaqueCube()) continue;
				if(world.canBlockSeeTheSky(bx, by, bz)) continue;
				// 紧贴天花板底面或贴墙面刷水滴，自然落下
				if(world.getBlock(bx, by + 1, bz).getMaterial().isSolid()) {
					world.spawnParticle("dripWater",
							bx + 0.15D + world.rand.nextDouble() * 0.70D,
							by + 0.94D,
							bz + 0.15D + world.rand.nextDouble() * 0.70D,
							0.0D, 0.0D, 0.0D);
				} else if(world.getBlock(bx + 1, by, bz).getMaterial().isSolid()
						|| world.getBlock(bx - 1, by, bz).getMaterial().isSolid()
						|| world.getBlock(bx, by, bz + 1).getMaterial().isSolid()
						|| world.getBlock(bx, by, bz - 1).getMaterial().isSolid()) {
					world.spawnParticle("dripWater",
							bx + 0.2D + world.rand.nextDouble() * 0.6D,
							by + 0.2D + world.rand.nextDouble() * 0.6D,
							bz + 0.2D + world.rand.nextDouble() * 0.6D,
							0.0D, 0.0D, 0.0D);
				}
			}
		}

		// 2. 服务端状态驱动的生理/环境听觉提示（bit0 呛咳喘息, bit1 酸蚀嘶嘶声, bit2 放射性轻脆盖革声）
		int aFlags = serverGasAudioFlags & 0xFF;
		if((aFlags & 1) != 0) {
			if(gasCoughCooldown > 0) {
				gasCoughCooldown--;
			} else {
				float vol = 0.20F + smoothedGasVignette * 0.14F;
				float pitch = 0.56F + world.rand.nextFloat() * 0.14F;
				world.playSound(player.posX, player.posY, player.posZ, "mob.blaze.breathe", vol, pitch, false);
				gasCoughCooldown = 50 + world.rand.nextInt(35);
			}
		} else {
			gasCoughCooldown = 0;
		}
		if((aFlags & 2) != 0) {
			if(gasFizzCooldown > 0) {
				gasFizzCooldown--;
			} else {
				float vol = 0.22F + smoothedGasVignette * 0.14F;
				float pitch = 1.15F + world.rand.nextFloat() * 0.25F;
				world.playSound(player.posX, player.posY, player.posZ, "random.fizz", vol, pitch, false);
				gasFizzCooldown = 36 + world.rand.nextInt(26);
			}
		} else {
			gasFizzCooldown = 0;
		}
		if((aFlags & 4) != 0) {
			if(gasGeigerCooldown > 0) {
				gasGeigerCooldown--;
			} else {
				int idx = 1 + world.rand.nextInt(6);
				world.playSound(player.posX, player.posY, player.posZ,
						"hbm:item.geiger" + idx, 0.18F, 0.95F + world.rand.nextFloat() * 0.14F, false);
				gasGeigerCooldown = 18 + world.rand.nextInt(20);
			}
		} else {
			gasGeigerCooldown = 0;
		}
	}

	private static Field fEffectLayers = null;
	private static boolean effectLayersChecked = false;

	/**
	 * 严格判断水中粒子（气泡/水下悬浮微粒）是否位于酸腐核海水内部：
	 * 一旦粒子所在格本身是原版淡水或其他液体，或实体方块，立即判 false，绝不穿透地板或池壁串色到淡水池。
	 */
	private static boolean isInsideAcidSeawater(WorldClient world, double x, double y, double z) {
		if(world == null || ModBlocks.acid_nuclear_seawater == null) return false;
		int bx = MathHelper.floor_double(x);
		int by = MathHelper.floor_double(y);
		int bz = MathHelper.floor_double(z);
		if(by < 0 || by > 255 || !world.blockExists(bx, by, bz)) return false;
		Block here = world.getBlock(bx, by, bz);
		if(isAcidSeaBlock(here)) return true;
		if(isNonAcidLiquidBlock(here) || here.getMaterial().isSolid()) return false;
		// 气泡刚冲出液面的一帧可能高出液面不足 0.1 格，仅直下 1 格为酸腐核海水时放行
		return by > 0 && isAcidSeaBlock(world.getBlock(bx, by - 1, bz));
	}

	/**
	 * 严格判断水花粒子（EntitySplashFX）是否来自酸腐核海水：
	 * 仅沿垂直方向向下探测至多 2 格；一旦命中原版淡水/其他液体或实体地板立即终止返回 false，
	 * 彻底防止欧罗巴基地地板上方/岸边原版淡水池溅起的水花被底下的酸海误染成酸绿样式。
	 */
	private static boolean isAcidSeawaterSplash(WorldClient world, double x, double y, double z) {
		if(world == null || ModBlocks.acid_nuclear_seawater == null) return false;
		int bx = MathHelper.floor_double(x);
		int by = MathHelper.floor_double(y);
		int bz = MathHelper.floor_double(z);
		if(by < 0 || by > 255 || !world.blockExists(bx, by, bz)) return false;

		for(int dy = 0; dy <= 2; dy++) {
			int cy = by - dy;
			if(cy < 0) break;
			Block b = world.getBlock(bx, cy, bz);
			if(isAcidSeaBlock(b)) return true;
			if(isNonAcidLiquidBlock(b) || b.getMaterial().isSolid()) return false;
		}
		return false;
	}

	private static boolean isBelowAcidSeawater(WorldClient world, double x, double y, double z) {
		if(world == null || ModBlocks.acid_nuclear_seawater == null) return false;
		int bx = MathHelper.floor_double(x);
		int by = MathHelper.floor_double(y);
		int bz = MathHelper.floor_double(z);
		if(by < 0 || by > 253 || !world.blockExists(bx, by, bz)) return false;
		Block b1 = world.getBlock(bx, by + 1, bz);
		if(isAcidSeaBlock(b1)) return true;
		if(isNonAcidLiquidBlock(b1) || !b1.getMaterial().isSolid()) return false;
		return isAcidSeaBlock(world.getBlock(bx, by + 2, bz));
	}

	/**
	 * 统一替换客户端粒子层中的原版蓝色水特效：
	 * <ul>
	 *   <li><b>酸腐核海水溅花（EntitySplashFX）</b>：切换为纯白灰度液滴槽位（113/114）并染成酸黄绿，入水瞬间伴随淡绿腐蚀酸汽；</li>
	 *   <li><b>酸腐核海水气泡（EntityBubbleFX）</b>：染为荧光酸黄绿毒泡（保留淡水原有蓝气泡不互相串色）；</li>
	 *   <li><b>酸海悬浮微粒 / 顶板酸滴（EntitySuspendFX / EntityDropParticleFX）</b>：同步染成橄榄酸绿；</li>
	 *   <li><b>欧罗巴酸雨落地溅滴（EntityRainFX）</b>：染成酸绿，火山高温无雨区直接清除。</li>
	 * </ul>
	 */
	@SuppressWarnings("rawtypes")
	private static void recolorAcidSeawaterAndRainParticles(Minecraft mc, boolean europaAcidRainActive) {
		if(mc == null || mc.effectRenderer == null || mc.theWorld == null) return;
		if(!effectLayersChecked) {
			effectLayersChecked = true;
			try {
				for(Field f : EffectRenderer.class.getDeclaredFields()) {
					if(f.getType().isArray() && List.class.isAssignableFrom(f.getType().getComponentType())) {
						f.setAccessible(true);
						fEffectLayers = f;
						break;
					}
				}
			} catch(Throwable ignored) {}
		}
		if(fEffectLayers == null) return;
		try {
			List[] layers = (List[]) fEffectLayers.get(mc.effectRenderer);
			if(layers == null || layers.length == 0 || layers[0] == null) return;
			List layer0 = layers[0];
			WorldClient world = mc.theWorld;
			int vaporBudget = 3;

			for(int i = layer0.size() - 1; i >= 0; i--) {
				Object o = layer0.get(i);
				if(o instanceof EntitySplashFX) {
					EntityFX fx = (EntityFX) o;
					boolean alreadyDyed = fx.getBlueColorF() <= 0.30F;
					if(alreadyDyed) {
						if(fx.onGround) {
							fx.setParticleTextureIndex(114);
						}
						continue;
					}
					// 普通淡水花只在出生前 2 tick 判一次是不是酸海，老粒子直接 O(1) 跳过，避免满屋水花每 tick 查世界方块
					if(fx.ticksExisted > 2) continue;
					if(isAcidSeawaterSplash(world, fx.posX, fx.posY, fx.posZ)) {
						boolean fresh = fx.getBlueColorF() > 0.45F;
						fx.setParticleTextureIndex(fx.onGround ? 114 : 113);
						float shade = 0.90F + ((fx.getEntityId() & 7) / 7.0F) * 0.14F;
						fx.setRBGColorF(Math.min(1.0F, 0.52F * shade), Math.min(1.0F, 0.94F * shade), 0.22F);
						// 新溅起的酸海水花顺带释放几缕淡黄绿腐蚀酸汽（单刻限量，兼顾观感与帧率）
						if(fresh && vaporBudget > 0 && world.rand.nextInt(4) == 0) {
							vaporBudget--;
							EntitySmokeFX vapor = new EntitySmokeFX(world,
									fx.posX, fx.posY + 0.15D, fx.posZ,
									(world.rand.nextDouble() - 0.5D) * 0.04D,
									0.05D + world.rand.nextDouble() * 0.05D,
									(world.rand.nextDouble() - 0.5D) * 0.04D,
									0.9F + world.rand.nextFloat() * 0.5F);
							vapor.setRBGColorF(0.62F, 0.90F, 0.34F);
							mc.effectRenderer.addEffect(vapor);
						}
					}
				} else if(o instanceof EntityBubbleFX) {
					EntityFX fx = (EntityFX) o;
					if(fx.ticksExisted > 2) continue;
					if(isInsideAcidSeawater(world, fx.posX, fx.posY, fx.posZ)) {
						fx.setRBGColorF(0.82F, 1.00F, 0.20F);
					}
				} else if(o instanceof EntitySuspendFX) {
					EntityFX fx = (EntityFX) o;
					if(fx.ticksExisted > 2) continue;
					if(isInsideAcidSeawater(world, fx.posX, fx.posY, fx.posZ)) {
						fx.setRBGColorF(0.55F, 0.88F, 0.28F);
					}
				} else if(o instanceof EntityDropParticleFX) {
					EntityFX fx = (EntityFX) o;
					if(fx.ticksExisted > 2) continue;
					if(isBelowAcidSeawater(world, fx.posX, fx.posY, fx.posZ)) {
						fx.setRBGColorF(0.52F, 0.94F, 0.24F);
					}
				} else if(europaAcidRainActive && o instanceof EntityRainFX) {
					EntityFX fx = (EntityFX) o;
					// 火山高温无雨区内直接销毁原版降雨溅滴
					if(ChunkProviderEuropaLost.isInVolcanoHeatZone(world, fx.posX, fx.posZ)) {
						fx.setDead();
						continue;
					}
					// 113 = 灰度空中液滴，114 = 灰度落地溅滴（与原版滴水/滴岩浆同源，可纯净染成任意颜色）
					fx.setParticleTextureIndex(fx.onGround ? 114 : 113);
					fx.setRBGColorF(0.46F, 0.90F, 0.28F);
				}
			}
		} catch(Throwable ignored) {}
	}

	/** 欧罗巴强风+酸雨混合态：仅在露天迎风处轻量刷出顺风斜飞的微弱酸汽烟丝（不再刷出出戏的药水漩涡图标）。 */
	private static void tickAcidRainSplashParticles(Minecraft mc) {
		if((mc.thePlayer.ticksExisted & 1) != 0) return;
		float windFactor = getEffectiveWindFactor();
		if(windFactor <= 0.25F || smoothedHaze < 0.20F) return;

		int px = MathHelper.floor_double(mc.thePlayer.posX);
		int pz = MathHelper.floor_double(mc.thePlayer.posZ);
		int headY = MathHelper.floor_double(mc.thePlayer.boundingBox.maxY);
		double wx = Math.cos(stormWindAngle);
		double wz = Math.sin(stormWindAngle);

		if(mc.theWorld.getPrecipitationHeight(px, pz) <= headY + 1
				&& !EuropaStormManager.isPointShieldedUpwind(
						mc.theWorld, mc.thePlayer.posX, mc.thePlayer.posY + mc.thePlayer.height * 0.5D,
						mc.thePlayer.posZ, wx, wz, 12)) {
			double speed = 0.48D + 0.36D * windFactor;
			for(int i = 0; i < 2; i++) {
				double sx = mc.thePlayer.posX - wx * 5.0D + (mc.theWorld.rand.nextDouble() - 0.5D) * 12.0D;
				double sy = mc.thePlayer.posY + 0.6D + (mc.theWorld.rand.nextDouble() - 0.2D) * 4.5D;
				double sz = mc.thePlayer.posZ - wz * 5.0D + (mc.theWorld.rand.nextDouble() - 0.5D) * 12.0D;
				if(mc.theWorld.getPrecipitationHeight(MathHelper.floor_double(sx), MathHelper.floor_double(sz)) > MathHelper.floor_double(sy)) continue;
				mc.theWorld.spawnParticle("smoke", sx, sy, sz, wx * speed, -0.18D * windFactor, wz * speed);
			}
		}
	}

	/** 驱动强风预警与风暴期间的风啸声（室内/墙后闷响、迎风咆哮）与沿风向横飞的酸雾风粒（迎风被墙体/机器阻挡时彻底不生成粒子）。 */
	private static void tickStormWindAudioAndParticles(Minecraft mc) {
		double wx = Math.cos(stormWindAngle);
		double wz = Math.sin(stormWindAngle);
		boolean indoors = (smoothedHaze < 0.20F);
		int pxI = MathHelper.floor_double(mc.thePlayer.posX);
		int pyI = MathHelper.floor_double(mc.thePlayer.posY + Math.max(0.6D, mc.thePlayer.height * 0.65D));
		int pzI = MathHelper.floor_double(mc.thePlayer.posZ);
		boolean playerOverheadCovered = false;
		boolean playerUndergroundMute = false;
		if(pyI >= 0 && pyI < 255 && mc.theWorld.blockExists(pxI, pyI, pzI)) {
			playerOverheadCovered = mc.theWorld.getPrecipitationHeight(pxI, pzI) > pyI + 1;
			boolean skyVisible = mc.theWorld.canBlockSeeTheSky(pxI, pyI + 1, pzI);
			// 海床地下（y < SEA_LEVEL 且不露天）或非洁净室的封闭地下洞穴直接静音
			playerUndergroundMute = (pyI < EuropaLostMode.SEA_LEVEL && (playerOverheadCovered || !skyVisible))
					|| (!indoors && playerOverheadCovered && !skyVisible);
		}
		boolean playerShielded = indoors || playerOverheadCovered || EuropaStormManager.isPointShieldedUpwind(
				mc.theWorld,
				mc.thePlayer.posX,
				mc.thePlayer.posY + mc.thePlayer.height * 0.45D,
				mc.thePlayer.posZ,
				wx, wz, 16);

		if(playerUndergroundMute) {
			windHowlCooldown = 10;
		} else if(windHowlCooldown > 0) {
			windHowlCooldown--;
		} else {
			boolean isStorm = (stormState == EuropaStormManager.STATE_STORM);
			boolean rainSquall = (smoothedRain > 0.25F);
			float rainBoost = rainSquall ? (1.0F + smoothedRain * 0.35F) : 1.0F;
			float vol = (isStorm ? 0.85F : (0.20F + stormIntensity * 0.45F)) * rainBoost * (indoors ? 0.35F : (playerShielded ? 0.55F : 1.0F));
			float pitch = isStorm ? (0.42F + mc.theWorld.rand.nextFloat() * 0.16F) : (0.52F + mc.theWorld.rand.nextFloat() * 0.18F);
			double sx = mc.thePlayer.posX - wx * 6.0D;
			double sy = mc.thePlayer.posY + 2.0D;
			double sz = mc.thePlayer.posZ - wz * 6.0D;
			mc.theWorld.playSound(sx, sy, sz, "ambient.weather.rain", vol, rainSquall ? pitch * 0.88F : pitch, false);
			if(isStorm || stormIntensity > 0.55F) {
				mc.theWorld.playSound(sx, sy, sz, "mob.enderdragon.wings", vol * (rainSquall ? 0.80F : 0.65F), 0.36F + mc.theWorld.rand.nextFloat() * 0.12F, false);
			}
			windHowlCooldown = isStorm ? (rainSquall ? 18 : 24) + mc.theWorld.rand.nextInt(16) : (50 + mc.theWorld.rand.nextInt(45));
		}

		// 玩家身处室内、洞穴/海床地下、顶棚下方或遮挡背风区时，不生成任何风沙粒子；且校验生成点本身露天
		if(!playerShielded && !playerUndergroundMute && (mc.thePlayer.ticksExisted & 1) == 0) {
			int streakCount = (stormState == EuropaStormManager.STATE_STORM)
					? Math.max(2, Math.round(5.0F * stormIntensity))
					: Math.max(1, Math.round(2.0F * stormIntensity));
			double speed = (stormState == EuropaStormManager.STATE_STORM) ? 0.78D : 0.40D;
			for(int i = 0; i < streakCount; i++) {
				double px = mc.thePlayer.posX - wx * 6.0D + (mc.theWorld.rand.nextDouble() - 0.5D) * 14.0D;
				double py = mc.thePlayer.posY + (mc.theWorld.rand.nextDouble() - 0.2D) * 5.0D;
				double pz = mc.thePlayer.posZ - wz * 6.0D + (mc.theWorld.rand.nextDouble() - 0.5D) * 14.0D;
				int gpx = MathHelper.floor_double(px);
				int gpy = MathHelper.floor_double(py);
				int gpz = MathHelper.floor_double(pz);
				if(gpy < 1 || gpy > 253 || !mc.theWorld.blockExists(gpx, gpy, gpz)) continue;
				if(mc.theWorld.getPrecipitationHeight(gpx, gpz) > gpy + 1) continue;
				if(gpy < EuropaLostMode.SEA_LEVEL && !mc.theWorld.canBlockSeeTheSky(gpx, gpy + 1, gpz)) continue;
				if(EuropaStormManager.isPointShieldedUpwind(mc.theWorld, px, py, pz, wx, wz, 10)) continue;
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
		if(entity.isPotionActive(Potion.nightVision) && !EuropaLostMode.isEuropaWorld(entity.worldObj)) return true;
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
			float fogStart = enhanced ? 4.0F : 2.0F;
			float fogEnd = enhanced ? 28.0F : 16.0F;

			com.makentmgreatagain.client.ClientFogCompat.setLinearFog(fogStart, fogEnd);
			event.density = enhanced ? 0.032F : 0.062F;
			event.setCanceled(true);
			return;
		}
		if(isNonAcidLiquidBlock(event.block)) return;

		// 航天版 NTM: Space 的 ModEventHandlerRenderer.thickenFog 会在有大气的行星上取消 FogDensity 事件，
		// 导致后续 RenderFogEvent 被 Forge 跳过；此外若 OptiFine(关闭雾效) 等模组跳过 RenderFogEvent，
		// 这里同样以 LOWEST + receiveCanceled 兜底接管，确保原版/航天版与专用服的欧罗巴雾霾始终生效
		if(event.entity.worldObj != null && EuropaLostMode.isEuropaWorld(event.entity.worldObj)) {
			boolean renderFogSkipped = (ticksInEuropa > 10 && (clientTickCounter - lastRenderFogTick) > 6);
			boolean probeRenderFog = renderFogSkipped && ((clientTickCounter % 60) == 0);
			if(event.isCanceled() || (renderFogSkipped && !probeRenderFog)) {
				Minecraft mc = Minecraft.getMinecraft();
				float far = (mc != null && mc.gameSettings != null) ? Math.max(32.0F, mc.gameSettings.renderDistanceChunks * 16.0F) : 128.0F;
				applyEuropaAtmosphericFog(far, false, event.entity);
				// Core Profile 无直接线性雾桥接时使用正密度兜底，绝不设为 0.0F 抹掉雾霾
				event.density = com.makentmgreatagain.client.ClientFogCompat.isDirectFogUnavailable()
						? (0.008F + 0.014F * smoothedHaze) : 0.0F;
				if(!event.isCanceled()) {
					event.setCanceled(true);
				}
			}
		} else if(smoothedGasFog > 0.008F && event.isCanceled()) {
			// 非欧罗巴航天版有大气行星（Duna/Eve/Tekto/Laythe）上，若航天版取消了 FogDensity 导致跳过 RenderFogEvent，在此兜底接管室内毒气雾
			Minecraft mc = Minecraft.getMinecraft();
			float far = (mc != null && mc.gameSettings != null) ? Math.max(32.0F, mc.gameSettings.renderDistanceChunks * 16.0F) : 128.0F;
			applyNonEuropaIndoorGasFog(far);
			event.density = com.makentmgreatagain.client.ClientFogCompat.isDirectFogUnavailable()
					? (0.045F * smoothedGasFog) : 0.0F;
		}
	}

	@SubscribeEvent(priority = EventPriority.LOWEST)
	public void onRenderAtmosphericHaze(RenderFogEvent event) {
		if(event.entity == null || event.entity.worldObj == null) return;
		if(isAcidSeaBlock(event.block) || isNonAcidLiquidBlock(event.block)
				|| event.entity.isPotionActive(Potion.blindness)) return;
		if(!EuropaLostMode.isEuropaWorld(event.entity.worldObj)) {
			if(smoothedGasFog > 0.008F && event.fogMode != -1) {
				applyNonEuropaIndoorGasFog(Math.max(32.0F, event.farPlaneDistance));
			}
			return;
		}

		lastRenderFogTick = clientTickCounter;
		float far = Math.max(32.0F, event.farPlaneDistance);
		applyEuropaAtmosphericFog(far, event.fogMode == -1, event.entity);
	}

	/** 非欧罗巴星球已激活多组分气密室内的彩色气体线性雾（室外完全不干预）。 */
	private static void applyNonEuropaIndoorGasFog(float far) {
		float gasFactor = MathHelper.clamp_float(smoothedGasFog, 0.0F, 1.0F);
		float indoorStart = Math.min(far * 0.55F, 40.0F) / (1.0F + gasFactor * 55.0F);
		float indoorEnd = Math.max(10.5F, Math.min(far, 110.0F) / (1.0F + gasFactor * 9.0F));
		if(GLContext.getCapabilities().GL_NV_fog_distance) {
			com.makentmgreatagain.client.ClientFogCompat.glFogi(0x855A, 0x855B);
		}
		float minSpan = (gasFactor > 0.10F) ? 8.5F : 16.0F;
		com.makentmgreatagain.client.ClientFogCompat.setLinearFog(Math.max(0.0F, indoorStart), Math.max(indoorStart + minSpan, indoorEnd));
	}

	/**
	 * 统一设置欧罗巴行星大气线性雾效（原版与航天版通用）：
	 * <ul>
	 *   <li><b>洁净室内 (smoothedHaze = 0)</b>：近中景 28 格内完全通透，远处 136 格自然淡入星球大气雾；</li>
	 *   <li><b>平静室外 (smoothedHaze -> 1)</b>：12~96 格平滑渐雾，保留异星毒雾氛围且不切断火山/冰川/地形粒子；</li>
	 *   <li><b>风暴 / 酸雨 / 火山大喷发</b>：风暴期平缓收拢至 ~44 格；附近火山喷发时放宽远景雾限，确保百格冲天喷柱在任何视角都不被雾霾裁掉。</li>
	 * </ul>
	 */
	private static void applyEuropaAtmosphericFog(float far, boolean isSkyPass, EntityLivingBase view) {
		boolean volcanoActive = VolcanoEruptionFX.hasActiveEruptionNear(view);
		if(isSkyPass) {
			// 天空保持欧罗巴异星淡绿阴霾天色，不露出刺眼的原版蓝天
			// 注意：严禁在此处调用 glEnable(GL_FOG)！原版 EntityRenderer 会在 Y>=128 渲染云层后、关闭雾效后再调 setupFog(1)，
			// 若回调里强行 glEnable(GL_FOG) 会导致雾效泄漏进 z=-2000 的 2D HUD、小地图与死亡界面按钮！
			float skyEnd = volcanoActive ? Math.max(80.0F, far * 0.70F) : Math.min(far * 0.50F, 56.0F);
			com.makentmgreatagain.client.ClientFogCompat.setLinearFog(0.0F, Math.max(32.0F, skyEnd));
			return;
		}

		float haze = smoothedHaze;
		float sv = smoothedStormVis;
		float rain = smoothedRain;
		float rainCompress = rain * (0.10F + sv * 0.16F);

		// 洁净室内：40 格内 100% 通透无雾（覆盖大型 48×48×48 厂房内部），窗外 40~110 格（风暴/酸雨期 40~70 格）自然淡入室外雾霾；
		// 室外平静期 3~50 格浓重异星雾霾，风暴期收拢至 ~22~26 格
		float indoorStart = Math.min(far * 0.55F, 40.0F);
		float indoorEnd = Math.min(far, Math.max(indoorStart + 28.0F, 110.0F - sv * 32.0F - rain * 8.0F));
		// 室内存在有色毒气/腐蚀/放射性/烟雾气体时，按浓度平滑收拢室内能见度（0.05 kPa 氯气即见微薄黄绿轻雾，高浓度压至 ~11 格仍保留近身辨识）
		float gasFactor = MathHelper.clamp_float(smoothedGasFog * (1.0F - haze), 0.0F, 1.0F);
		if(gasFactor > 0.005F) {
			indoorStart = indoorStart / (1.0F + gasFactor * 55.0F);
			indoorEnd = Math.max(10.5F, indoorEnd / (1.0F + gasFactor * 9.0F));
		}
		float outdoorStart = Math.max(1.5F, 3.0F - sv * 1.5F - rain * 0.5F);
		float outdoorEnd = Math.min(far, Math.max(22.0F, (50.0F - sv * 24.0F) * (1.0F - rainCompress)));

		float fogStart = indoorStart + (outdoorStart - indoorStart) * haze;
		float fogEnd = indoorEnd + (outdoorEnd - indoorEnd) * haze;

		// 附近存在正在喷发的火山时，临时拉远远景雾限，保证百格炽焰喷柱与火山弹在任意 360° 视角穿透雾霾可见（室内毒气弥漫时不冲淡室内雾）
		if(volcanoActive && gasFactor < 0.12F) {
			fogEnd = Math.min(far, Math.max(fogEnd + 80.0F, 136.0F));
		}

		if(GLContext.getCapabilities().GL_NV_fog_distance) {
			com.makentmgreatagain.client.ClientFogCompat.glFogi(0x855A, 0x855B);
		}
		float minSpan = (gasFactor > 0.10F) ? 8.5F : 16.0F;
		com.makentmgreatagain.client.ClientFogCompat.setLinearFog(Math.max(0.0F, fogStart), Math.max(fogStart + minSpan, fogEnd));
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
		if(isNonAcidLiquidBlock(event.block)) return;

		// 欧罗巴大气淡雾霾色：保留自然光照与天空层次，随强风酸雾暴与酸雨平缓压暗并偏绿
		if(event.entity.worldObj != null && EuropaLostMode.isEuropaWorld(event.entity.worldObj)) {
			float sunBright = MathHelper.clamp_float(event.entity.worldObj.getSunBrightness(1.0F), 0.24F, 1.0F);
			float rainDark = 1.0F - smoothedRain * (0.12F + smoothedStormVis * 0.12F);
			float stormDark = (1.0F - smoothedStormVis * 0.24F) * rainDark;
			float targetR = (0.58F - smoothedRain * 0.10F) * sunBright * stormDark;
			float targetG = (0.66F + smoothedRain * 0.03F) * sunBright * stormDark;
			float targetB = (0.44F - smoothedRain * 0.08F) * sunBright * (1.0F - smoothedStormVis * 0.32F) * rainDark;
			float blend = Math.min(0.95F, 0.78F + smoothedHaze * 0.10F + smoothedStormVis * 0.07F + smoothedRain * 0.04F);
			event.red   = event.red   + (targetR - event.red)   * blend;
			event.green = event.green + (targetG - event.green) * blend;
			event.blue  = event.blue  + (targetB - event.blue)  * blend;

			// 室内有毒/腐蚀/放射性/烟雾气体雾色混合：按流体真实颜色并结合室内局部光照自然着色
			if(smoothedGasFog > 0.008F && smoothedHaze < 0.65F) {
				float localBright = 0.74F;
				int bx = MathHelper.floor_double(event.entity.posX);
				int by = MathHelper.floor_double(event.entity.posY + event.entity.getEyeHeight());
				int bz = MathHelper.floor_double(event.entity.posZ);
				if(by >= 0 && by <= 255 && event.entity.worldObj.blockExists(bx, by, bz)) {
					float light = event.entity.worldObj.getLightBrightness(bx, by, bz);
					localBright = 0.44F + light * 0.50F;
				}
				float gasR = MathHelper.clamp_float(smoothedGasR * localBright, 0.06F, 0.96F);
				float gasG = MathHelper.clamp_float(smoothedGasG * localBright, 0.06F, 0.96F);
				float gasB = MathHelper.clamp_float(smoothedGasB * localBright, 0.06F, 0.96F);
				float indoorFactor = 1.0F - MathHelper.clamp_float(smoothedHaze / 0.65F, 0.0F, 1.0F);
				float ramp = Math.min(1.0F, smoothedGasFog * 5.0F);
				float gasBlend = MathHelper.clamp_float(ramp * (0.55F + smoothedGasFog * 0.40F) * indoorFactor, 0.0F, 0.94F);
				event.red   = event.red   + (gasR - event.red)   * gasBlend;
				event.green = event.green + (gasG - event.green) * gasBlend;
				event.blue  = event.blue  + (gasB - event.blue)  * gasBlend;
			}
		} else if(event.entity.worldObj != null && smoothedGasFog > 0.008F) {
			// 非欧罗巴星球已激活多组分气密室内的彩色气体雾色混合（室外不干扰原版/航天版天空与雾色）
			float localBright = 0.74F;
			int bx = MathHelper.floor_double(event.entity.posX);
			int by = MathHelper.floor_double(event.entity.posY + event.entity.getEyeHeight());
			int bz = MathHelper.floor_double(event.entity.posZ);
			if(by >= 0 && by <= 255 && event.entity.worldObj.blockExists(bx, by, bz)) {
				float light = event.entity.worldObj.getLightBrightness(bx, by, bz);
				localBright = 0.44F + light * 0.50F;
			}
			float gasR = MathHelper.clamp_float(smoothedGasR * localBright, 0.06F, 0.96F);
			float gasG = MathHelper.clamp_float(smoothedGasG * localBright, 0.06F, 0.96F);
			float gasB = MathHelper.clamp_float(smoothedGasB * localBright, 0.06F, 0.96F);
			float ramp = Math.min(1.0F, smoothedGasFog * 5.0F);
			float gasBlend = MathHelper.clamp_float(ramp * (0.55F + smoothedGasFog * 0.40F), 0.0F, 0.94F);
			event.red   = event.red   + (gasR - event.red)   * gasBlend;
			event.green = event.green + (gasG - event.green) * gasBlend;
			event.blue  = event.blue  + (gasB - event.blue)  * gasBlend;
		}
	}

	/** 在全部透明海面 (Pass 1) 渲染完毕之后绘制洗涤机范围预览与欧罗巴绿色酸雨，并在世界通道末尾确保关闭 GL_FOG 防止高空泄漏至 HUD。 */
	@SubscribeEvent(priority = EventPriority.LOW)
	public void onRenderWorldLast(RenderWorldLastEvent event) {
		Minecraft mc = Minecraft.getMinecraft();
		if(mc == null || mc.theWorld == null || mc.renderViewEntity == null) return;
		ScrubberRangeRenderer.render(event.partialTicks);
		if(!EuropaLostMode.isEuropaWorld(mc.theWorld)) {
			if(smoothedGasFog > 0.005F) {
				GL11.glDisable(GL11.GL_FOG);
				GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
			}
			return;
		}
		EuropaAcidRainRenderer.INSTANCE.render(event.partialTicks, mc.theWorld, mc);
		GL11.glDisable(GL11.GL_FOG);
		GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
	}

	/** 兜底确保进入 2D HUD（物品栏、小地图、血条等）前彻底关闭 GL_FOG 并复位颜色，杜绝高空 Y>=128 雾效污染 UI。 */
	@SubscribeEvent(priority = EventPriority.HIGHEST)
	public void onOverlaySanitizeGlState(RenderGameOverlayEvent.Pre event) {
		if(event.type != RenderGameOverlayEvent.ElementType.ALL) return;
		Minecraft mc = Minecraft.getMinecraft();
		if(mc == null || mc.theWorld == null) return;
		if(!EuropaLostMode.isEuropaWorld(mc.theWorld) && smoothedGasFog <= 0.005F) return;
		GL11.glDisable(GL11.GL_FOG);
		GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
	}

	/** 兜底确保打开任意 GUI（含死亡界面按钮、暂停菜单等）前关闭 GL_FOG 并复位颜色。 */
	@SubscribeEvent(priority = EventPriority.HIGHEST)
	public void onGuiScreenSanitizeGlState(GuiScreenEvent.DrawScreenEvent.Pre event) {
		Minecraft mc = Minecraft.getMinecraft();
		if(mc == null || mc.theWorld == null) return;
		if(!EuropaLostMode.isEuropaWorld(mc.theWorld) && smoothedGasFog <= 0.005F) return;
		GL11.glDisable(GL11.GL_FOG);
		GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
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
			int w = event.resolution.getScaledWidth();
			int h = event.resolution.getScaledHeight();
			GL11.glPushAttrib(GL11.GL_ENABLE_BIT | GL11.GL_COLOR_BUFFER_BIT);
			try {
				GL11.glDisable(GL11.GL_DEPTH_TEST);
				GL11.glEnable(GL11.GL_BLEND);
				Gui.drawRect(0, 0, w, h, color);
				GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
			} finally {
				GL11.glPopAttrib();
			}
			return;
		}

		// 室内毒气/腐蚀/糜烂生理冲击：屏幕四周脉动式渐变晕影（全星球气密室通用；佩戴有效防护时服务端归零）
		if(smoothedGasVignette > 0.01F && (!EuropaLostMode.isEuropaWorld(mc.theWorld) || smoothedHaze < 0.55F)) {
			renderIndoorGasVignette(event.resolution.getScaledWidth(), event.resolution.getScaledHeight(), event.partialTicks);
		}
	}

	/** 绘制四边无缝梯形渐变生理晕影（严守 OpenGL 状态保存与恢复，不干扰任何 HUD / GUI 渲染）。 */
	private static void renderIndoorGasVignette(int w, int h, float partialTicks) {
		double phase = (clientTickCounter + partialTicks) * (0.14D + smoothedGasVignette * 0.10D);
		float pulse = 0.82F + 0.18F * (float) Math.sin(phase);
		float edgeAlpha = MathHelper.clamp_float(smoothedGasVignette * 0.46F * pulse, 0.0F, 0.52F);
		if(edgeAlpha <= 0.005F) return;

		float vr = (((serverGasVignetteColor >> 16) & 0xFF) / 255.0F) * 0.86F;
		float vg = (((serverGasVignetteColor >> 8) & 0xFF) / 255.0F) * 0.86F;
		float vb = ((serverGasVignetteColor & 0xFF) / 255.0F) * 0.86F;

		double bx = w * (0.12D + smoothedGasVignette * 0.10D);
		double by = h * (0.14D + smoothedGasVignette * 0.11D);

		GL11.glPushAttrib(GL11.GL_ENABLE_BIT | GL11.GL_COLOR_BUFFER_BIT | GL11.GL_LIGHTING_BIT | GL11.GL_CURRENT_BIT);
		try {
			GL11.glDisable(GL11.GL_TEXTURE_2D);
			GL11.glDisable(GL11.GL_DEPTH_TEST);
			GL11.glDisable(GL11.GL_ALPHA_TEST);
			GL11.glDisable(GL11.GL_CULL_FACE);
			GL11.glEnable(GL11.GL_BLEND);
			GL11.glBlendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA);
			GL11.glShadeModel(GL11.GL_SMOOTH);

			Tessellator tess = Tessellator.instance;
			tess.startDrawingQuads();
			// 顶边梯形
			tess.setColorRGBA_F(vr, vg, vb, edgeAlpha);
			tess.addVertex(0.0D, 0.0D, 0.0D);
			tess.setColorRGBA_F(vr, vg, vb, 0.0F);
			tess.addVertex(bx, by, 0.0D);
			tess.addVertex(w - bx, by, 0.0D);
			tess.setColorRGBA_F(vr, vg, vb, edgeAlpha);
			tess.addVertex(w, 0.0D, 0.0D);
			// 底边梯形
			tess.setColorRGBA_F(vr, vg, vb, 0.0F);
			tess.addVertex(bx, h - by, 0.0D);
			tess.setColorRGBA_F(vr, vg, vb, edgeAlpha);
			tess.addVertex(0.0D, h, 0.0D);
			tess.addVertex(w, h, 0.0D);
			tess.setColorRGBA_F(vr, vg, vb, 0.0F);
			tess.addVertex(w - bx, h - by, 0.0D);
			// 左边梯形
			tess.setColorRGBA_F(vr, vg, vb, edgeAlpha);
			tess.addVertex(0.0D, 0.0D, 0.0D);
			tess.addVertex(0.0D, h, 0.0D);
			tess.setColorRGBA_F(vr, vg, vb, 0.0F);
			tess.addVertex(bx, h - by, 0.0D);
			tess.addVertex(bx, by, 0.0D);
			// 右边梯形
			tess.setColorRGBA_F(vr, vg, vb, 0.0F);
			tess.addVertex(w - bx, by, 0.0D);
			tess.addVertex(w - bx, h - by, 0.0D);
			tess.setColorRGBA_F(vr, vg, vb, edgeAlpha);
			tess.addVertex(w, h, 0.0D);
			tess.addVertex(w, 0.0D, 0.0D);
			tess.draw();

			GL11.glShadeModel(GL11.GL_FLAT);
			GL11.glEnable(GL11.GL_TEXTURE_2D);
			GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
		} finally {
			GL11.glPopAttrib();
		}
	}

	/** 玩家手持海鸥口哨时，潜行 + 鼠标滚轮直接切换模式并拦截快捷栏滚动。 */
	@SubscribeEvent(priority = EventPriority.HIGH)
	public void onWhistleMouseScroll(MouseEvent event) {
		if(event == null || event.dwheel == 0) return;
		Minecraft mc = Minecraft.getMinecraft();
		if(mc == null || mc.thePlayer == null || mc.theWorld == null || mc.currentScreen != null) return;
		if(!mc.thePlayer.isSneaking()) return;
		ItemStack held = mc.thePlayer.getHeldItem();
		if(held == null || !(held.getItem() instanceof ItemGullWhistle)) return;

		event.setCanceled(true);
		int delta = event.dwheel > 0 ? -1 : 1;
		if(ModNetwork.NETWORK != null) {
			ModNetwork.NETWORK.sendToServer(new GullWhistleModePacket(delta));
		}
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

	/**
	 * 实时大气 HUD：仅当玩家背包或快捷栏携带「随身大气检测仪」（类似盖革计数器）时显示；
	 * 渲染于屏幕右下角，避免与 HBM 左上角污染/信息 HUD、右上角小地图及左下角盖革计数器重叠。
	 */
	@SubscribeEvent
	public void onRenderCleanRoomHud(RenderGameOverlayEvent.Post event) {
		if(event.type != RenderGameOverlayEvent.ElementType.HOTBAR) return;
		Minecraft mc = Minecraft.getMinecraft();
		if(mc == null || mc.theWorld == null || mc.thePlayer == null || mc.gameSettings.showDebugInfo) return;
		if(!ItemAtmosphereDetector.hasDetectorInInventory(mc.thePlayer)) return;

		boolean inEuropa = EuropaLostMode.isEuropaWorld(mc.theWorld);
		renderPortableAtmosphereDetectorHud(mc, event.resolution.getScaledWidth(), event.resolution.getScaledHeight(),
				inEuropa, clientRoomStatus);
	}

	private static void appendDetectorExtraGasLines(java.util.ArrayList<String> lines,
			java.util.ArrayList<Integer> colors, float totalKpa) {
		if(clientRoomRaw >= 0.001F) {
			lines.add(String.format(java.util.Locale.US, "%s: %.1f%% (%.1f kPa)",
					I18n.format("mnga.europa.fluid.eeloo_raw"),
					Float.valueOf(clientRoomRaw * 100.0F), Float.valueOf(totalKpa * clientRoomRaw)));
			colors.add(Integer.valueOf(0xAADD44));
		}
		if(clientRoomSteam >= 0.001F) {
			lines.add(String.format(java.util.Locale.US, "%s: %.1f%% (%.1f kPa)",
					com.hbm.inventory.fluid.Fluids.STEAM.getLocalizedName(),
					Float.valueOf(clientRoomSteam * 100.0F), Float.valueOf(totalKpa * clientRoomSteam)));
			colors.add(Integer.valueOf(0xFFFFFF));
		}
		if(clientRoomSmoke >= 0.001F) {
			lines.add(String.format(java.util.Locale.US, "%s: %.1f%% (%.1f kPa)",
					com.hbm.inventory.fluid.Fluids.SMOKE.getLocalizedName(),
					Float.valueOf(clientRoomSmoke * 100.0F), Float.valueOf(totalKpa * clientRoomSmoke)));
			colors.add(Integer.valueOf(0xAAAAAA));
		}

		String[] names = clientOtherGasNames;
		float[] ratios = clientOtherGasRatios;
		byte[] flags = clientOtherGasFlags;
		int shown = Math.min(names.length, ratios.length);
		for(int i = 0; i < shown; i++) {
			float gasKpa = totalKpa * ratios[i];
			if(ratios[i] < 0.0005F && gasKpa < 0.02F) continue;
			com.hbm.inventory.fluid.FluidType ft = com.hbm.inventory.fluid.Fluids.fromName(names[i]);
			boolean isN2Gas = PlanetAtmosphereProfile.isNitrogenGasKey(names[i]);
			String disp = isN2Gas ? I18n.format("mnga.europa.fluid.nitrogen_gas")
					: ((ft != null && ft != com.hbm.inventory.fluid.Fluids.NONE) ? ft.getLocalizedName() : names[i]);
			byte f = (i < flags.length) ? flags[i] : 0;
			int gc = ((f & 1) != 0) ? 0xFF55FF : (((f & 2) != 0) ? 0xAAFF44
					: (isN2Gas ? 0x66CCEE
					: (ft != null && EuropaRoomAtmosphere.isRadioactiveGas(ft) ? 0xFFFF55
					: (ft != null && EuropaRoomAtmosphere.isBreathableAirMixFluid(ft) ? 0x55FFFF : 0xFFAA00))));
			String fmt = (gasKpa > 0.0F && gasKpa < 1.0F) ? "%s: %.2f%% (%.2f kPa)" : "%s: %.1f%% (%.1f kPa)";
			lines.add(String.format(java.util.Locale.US, fmt,
					disp, Float.valueOf(ratios[i] * 100.0F), Float.valueOf(gasKpa)));
			colors.add(Integer.valueOf(gc));
		}
		if(clientOtherGasTotalTypes > shown) {
			lines.add(I18n.format("item.atmosphere_detector.hud.more_gases",
					Integer.valueOf(clientOtherGasTotalTypes - shown)));
			colors.add(Integer.valueOf(0x999999));
		}
	}

	private static String resolveRoomWarningLine(float o2Kpa, float co2Kpa) {
		if((clientRoomHazard & 1) != 0 && (clientRoomHazard & 2) != 0) {
			return I18n.format("mnga.europa.hud.warn_toxic_corrosive");
		}
		if((clientRoomHazard & 1) != 0) {
			return I18n.format("mnga.europa.hud.warn_toxic");
		}
		if((clientRoomHazard & 2) != 0) {
			return I18n.format("mnga.europa.hud.warn_corrosive");
		}
		if(o2Kpa < EuropaRoomAtmosphere.O2_SUFFOCATE_KPA) {
			return I18n.format("mnga.europa.hud.warn_suffocation");
		}
		if(co2Kpa >= EuropaRoomAtmosphere.CO2_SEVERE_KPA) {
			return I18n.format("mnga.europa.hud.warn_co2_severe");
		}
		if(o2Kpa > EuropaRoomAtmosphere.O2_HYPEROXIA_SEVERE_KPA) {
			return I18n.format("mnga.europa.hud.warn_hyperoxia_severe");
		}
		if(o2Kpa < EuropaRoomAtmosphere.O2_SEVERE_LOW_KPA) {
			return I18n.format("mnga.europa.hud.warn_hypoxia");
		}
		if(co2Kpa >= EuropaRoomAtmosphere.CO2_MODERATE_KPA) {
			return I18n.format("mnga.europa.hud.warn_co2_moderate");
		}
		if(o2Kpa > EuropaRoomAtmosphere.O2_HYPEROXIA_MILD_KPA) {
			return I18n.format("mnga.europa.hud.warn_hyperoxia");
		}
		if(co2Kpa >= EuropaRoomAtmosphere.CO2_MILD_KPA) {
			return I18n.format("mnga.europa.hud.warn_co2_mild");
		}
		if(o2Kpa < EuropaRoomAtmosphere.O2_MILD_LOW_KPA) {
			return I18n.format("mnga.europa.hud.warn_low_o2");
		}
		return null;
	}

	private static int resolveRoomWarningColor(float o2Kpa, float co2Kpa) {
		if((clientRoomHazard & 1) != 0 && (clientRoomHazard & 2) != 0) return 0xFF55FF;
		if((clientRoomHazard & 1) != 0) return 0xDD66FF;
		if((clientRoomHazard & 2) != 0) return 0xBBFF44;
		if(o2Kpa < EuropaRoomAtmosphere.O2_SUFFOCATE_KPA || co2Kpa >= EuropaRoomAtmosphere.CO2_SEVERE_KPA) return 0xFF3333;
		if(o2Kpa > EuropaRoomAtmosphere.O2_HYPEROXIA_SEVERE_KPA || o2Kpa < EuropaRoomAtmosphere.O2_SEVERE_LOW_KPA
				|| co2Kpa >= EuropaRoomAtmosphere.CO2_MODERATE_KPA) return 0xFF6644;
		if(o2Kpa > EuropaRoomAtmosphere.O2_HYPEROXIA_MILD_KPA) return 0xFFAA00;
		return 0xFFDD55;
	}

	private static void renderPortableAtmosphereDetectorHud(Minecraft mc, int screenW, int screenH, boolean inEuropa, int st) {
		java.util.ArrayList<String> lines = new java.util.ArrayList<String>(10);
		java.util.ArrayList<Integer> colors = new java.util.ArrayList<Integer>(10);

		if(!inEuropa) {
			int curDim = (mc.theWorld != null && mc.theWorld.provider != null)
					? mc.theWorld.provider.dimensionId : Integer.MIN_VALUE;
			boolean isCorebound = com.makentmgreatagain.corebound.CoreboundMode.isCoreboundWorld(mc.theWorld);
			if((EuropaSpaceCompat.isSpaceModLoaded() || isCorebound) && clientSpaceDetailDim == curDim) {
				boolean inManagedRoom = (st == EuropaRoomAtmosphere.STATUS_SEALED || st == EuropaRoomAtmosphere.STATUS_DEPRESSURIZING);
				float kpa = Math.max(0.0F, clientPressureKpa);
				String kpaStr = String.format(java.util.Locale.US, "%.1f", Float.valueOf(kpa));
				String atmStr = String.format(java.util.Locale.US, "%.2f", Float.valueOf(kpa / 101.325F));
				String tag = (st == EuropaRoomAtmosphere.STATUS_DEPRESSURIZING)
						? " [" + I18n.format("item.atmosphere_detector.hud.tag_dep") + "]"
						: ((isCorebound && !inManagedRoom) ? " [" + I18n.format("item.atmosphere_detector.hud.tag_out") + "]" : "");
				int pCol = (kpa > 125.0F) ? 0xFFAA00 : (kpa < 15.0F ? 0xFF5555 : (kpa < 95.0F ? 0xFFFF55 : 0x55FFFF));
				lines.add(kpaStr + " kPa (" + atmStr + " atm)" + tag);
				colors.add(Integer.valueOf(pCol));

				if(!inManagedRoom && kpa < 0.05F) {
					lines.add(I18n.format("item.atmosphere_detector.hud.vacuum"));
					colors.add(Integer.valueOf(0xFF5555));
				} else if(inManagedRoom) {
					float o2Kpa = kpa * clientRoomO2;
					float co2Kpa = kpa * clientRoomCO2;
					int o2Col = (o2Kpa < EuropaRoomAtmosphere.O2_SUFFOCATE_KPA) ? 0xFF3333
							: (o2Kpa < EuropaRoomAtmosphere.O2_SEVERE_LOW_KPA ? 0xFF6644
							: (o2Kpa < EuropaRoomAtmosphere.O2_MILD_LOW_KPA ? 0xFFFF55
							: (o2Kpa > EuropaRoomAtmosphere.O2_HYPEROXIA_SEVERE_KPA ? 0xFF3333
							: (o2Kpa > EuropaRoomAtmosphere.O2_HYPEROXIA_MILD_KPA ? 0xFFAA00 : 0x55FFFF))));
					int co2Col = (co2Kpa >= EuropaRoomAtmosphere.CO2_SEVERE_KPA) ? 0xFF3333
							: (co2Kpa >= EuropaRoomAtmosphere.CO2_MODERATE_KPA ? 0xFF6644
							: (co2Kpa >= EuropaRoomAtmosphere.CO2_MILD_KPA ? 0xFFFF55 : 0xCCCCCC));
					lines.add(String.format(java.util.Locale.US, "%s: %.1f%% (%.1f kPa)",
							I18n.format("mnga.europa.fluid.oxygen"),
							Float.valueOf(clientRoomO2 * 100.0F), Float.valueOf(o2Kpa)));
					colors.add(Integer.valueOf(o2Col));
					lines.add(String.format(java.util.Locale.US, "%s: %.1f%% (%.1f kPa)",
							com.hbm.inventory.fluid.Fluids.CARBONDIOXIDE.getLocalizedName(),
							Float.valueOf(clientRoomCO2 * 100.0F), Float.valueOf(co2Kpa)));
					colors.add(Integer.valueOf(co2Col));
					appendDetectorExtraGasLines(lines, colors, kpa);

					if(clientRoomVolume > 0) {
						String warn = resolveRoomWarningLine(o2Kpa, co2Kpa);
						if(warn != null) {
							lines.add(warn);
							colors.add(Integer.valueOf(resolveRoomWarningColor(o2Kpa, co2Kpa)));
						}
						if((clientRoomHazard & 4) != 0) {
							lines.add(I18n.format("mnga.europa.hud.warn_rad"));
							colors.add(Integer.valueOf(0xFFFF55));
						}
						if((clientRoomHazard & 8) != 0) {
							lines.add(I18n.format("mnga.europa.hud.warn_flammable"));
							colors.add(Integer.valueOf(0xFFAA00));
						}
					}
				} else {
					if(clientRoomO2 >= 0.001F) {
						lines.add(String.format(java.util.Locale.US, "%s: %.1f%% (%.1f kPa)",
								I18n.format("mnga.europa.fluid.oxygen"),
								Float.valueOf(clientRoomO2 * 100.0F), Float.valueOf(kpa * clientRoomO2)));
						colors.add(Integer.valueOf(0x55FFFF));
					}
					if(clientRoomCO2 >= 0.001F) {
						lines.add(String.format(java.util.Locale.US, "%s: %.1f%% (%.1f kPa)",
								com.hbm.inventory.fluid.Fluids.CARBONDIOXIDE.getLocalizedName(),
								Float.valueOf(clientRoomCO2 * 100.0F), Float.valueOf(kpa * clientRoomCO2)));
						colors.add(Integer.valueOf(0xCCCCCC));
					}
					appendDetectorExtraGasLines(lines, colors, kpa);
				}
			} else {
				lines.add("101.3 kPa (1.00 atm)");
				colors.add(Integer.valueOf(0x55FFFF));
				lines.add(I18n.format("item.atmosphere_detector.hud.overworld_air"));
				colors.add(Integer.valueOf(0xCCCCCC));
			}
		} else {
			boolean inRoom = (st == EuropaRoomAtmosphere.STATUS_SEALED || st == EuropaRoomAtmosphere.STATUS_DEPRESSURIZING);
			float kpa = inRoom ? clientPressureKpa : stormPressureKpa;
			// 仅室外大气叠加 ±0.25 kPa 气象微波动；密闭舱室保持与服务端分析报告一致的真实稳态气压与分压
			if(!inRoom && kpa > 1.0F && mc.theWorld != null) {
				kpa = Math.max(0.0F, kpa + EuropaStormManager.computePressureRipple(mc.theWorld.getTotalWorldTime()));
			}
			String kpaStr = String.format(java.util.Locale.US, "%.1f", Float.valueOf(kpa));
			String atmStr = String.format(java.util.Locale.US, "%.2f", Float.valueOf(kpa / 101.325F));

			String tag = (st == EuropaRoomAtmosphere.STATUS_DEPRESSURIZING)
					? " [" + I18n.format("item.atmosphere_detector.hud.tag_dep") + "]"
					: (!inRoom ? " [" + I18n.format("item.atmosphere_detector.hud.tag_out") + "]" : "");
			int pCol = (kpa > 125.0F) ? 0xFFAA00 : (kpa < 15.0F ? 0xFF5555 : (kpa < 95.0F ? 0xFFFF55 : 0x55FFFF));
			lines.add(kpaStr + " kPa (" + atmStr + " atm)" + tag);
			colors.add(Integer.valueOf(pCol));

			if(!inRoom) {
				lines.add(String.format(java.util.Locale.US, "%s: 100.0%% (%.1f kPa)",
						I18n.format("mnga.europa.fluid.eeloo_raw"), Float.valueOf(kpa)));
				colors.add(Integer.valueOf(0xAADD44));
			} else {
				boolean ownCleanRoom = (clientRoomVolume > 0);
				String o2Name = I18n.format("mnga.europa.fluid.oxygen");
				String co2Name = com.hbm.inventory.fluid.Fluids.CARBONDIOXIDE.getLocalizedName();
				float o2Kpa = kpa * clientRoomO2;
				float co2Kpa = kpa * clientRoomCO2;
				if(ownCleanRoom || clientRoomO2 >= 0.001F) {
					int o2Col = !ownCleanRoom ? 0x55FFFF
							: ((o2Kpa < EuropaRoomAtmosphere.O2_SUFFOCATE_KPA) ? 0xFF3333
							: (o2Kpa < EuropaRoomAtmosphere.O2_SEVERE_LOW_KPA ? 0xFF6644
							: (o2Kpa < EuropaRoomAtmosphere.O2_MILD_LOW_KPA ? 0xFFFF55
							: (o2Kpa > EuropaRoomAtmosphere.O2_HYPEROXIA_SEVERE_KPA ? 0xFF3333
							: (o2Kpa > EuropaRoomAtmosphere.O2_HYPEROXIA_MILD_KPA ? 0xFFAA00 : 0x55FFFF)))));
					lines.add(String.format(java.util.Locale.US, "%s: %.1f%% (%.1f kPa)",
							o2Name, Float.valueOf(clientRoomO2 * 100.0F), Float.valueOf(o2Kpa)));
					colors.add(Integer.valueOf(o2Col));
				}
				if(ownCleanRoom || clientRoomCO2 >= 0.001F) {
					int co2Col = !ownCleanRoom ? 0xCCCCCC
							: ((co2Kpa >= EuropaRoomAtmosphere.CO2_SEVERE_KPA) ? 0xFF3333
							: (co2Kpa >= EuropaRoomAtmosphere.CO2_MODERATE_KPA ? 0xFF6644
							: (co2Kpa >= EuropaRoomAtmosphere.CO2_MILD_KPA ? 0xFFFF55 : 0xCCCCCC)));
					lines.add(String.format(java.util.Locale.US, "%s: %.1f%% (%.1f kPa)",
							co2Name, Float.valueOf(clientRoomCO2 * 100.0F), Float.valueOf(co2Kpa)));
					colors.add(Integer.valueOf(co2Col));
				}

				appendDetectorExtraGasLines(lines, colors, kpa);

				if(ownCleanRoom) {
					String warn = resolveRoomWarningLine(o2Kpa, co2Kpa);
					if(warn != null) {
						lines.add(warn);
						colors.add(Integer.valueOf(resolveRoomWarningColor(o2Kpa, co2Kpa)));
					}
					if((clientRoomHazard & 4) != 0) {
						lines.add(I18n.format("mnga.europa.hud.warn_rad"));
						colors.add(Integer.valueOf(0xFFFF55));
					}
					if((clientRoomHazard & 8) != 0) {
						lines.add(I18n.format("mnga.europa.hud.warn_flammable"));
						colors.add(Integer.valueOf(0xFFAA00));
					}
				}
			}
		}

		int maxW = 0;
		for(int i = 0; i < lines.size(); i++) {
			int sw = mc.fontRenderer.getStringWidth(lines.get(i));
			if(sw > maxW) maxW = sw;
		}
		int boxH = lines.size() * 10 + 4;
		int x = Math.max(6, screenW - maxW - 8);
		int y = Math.max(6, screenH - boxH - 6);
		// HBM 原生风格极简暗底框 + 1px 细边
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
			String coreDef = I18n.format("generator.corebound");
			String cur = box.getText() == null ? "" : box.getText().trim();

			if(wt != null && wt == EuropaLostMode.EUROPA_LOST) {
				if(cur.isEmpty() || cur.equals(vanillaDef) || cur.equals("New World") || cur.equals("新的世界")
						|| cur.equals(coreDef) || cur.equals("Sunset-7 (Corebound)") || cur.equals("落日七号")) {
					box.setText(europaDef);
					if(fLocalizedName != null) fLocalizedName.set(gui, europaDef);
					if(mUpdateFolderName != null) mUpdateFolderName.invoke(gui);
				}
			} else if(wt == null || wt != com.makentmgreatagain.corebound.CoreboundMode.COREBOUND_SUNSET7) {
				if(cur.equals(europaDef) || cur.equals("Europa Lost") || cur.equals("欧罗巴失联")) {
					box.setText(vanillaDef);
					if(fLocalizedName != null) fLocalizedName.set(gui, vanillaDef);
					if(mUpdateFolderName != null) mUpdateFolderName.invoke(gui);
				}
			}
		} catch(Throwable ignored) {}
	}
}
