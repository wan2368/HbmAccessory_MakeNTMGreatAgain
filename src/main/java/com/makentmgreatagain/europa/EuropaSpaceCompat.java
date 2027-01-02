package com.makentmgreatagain.europa;

import java.lang.ref.WeakReference;
import java.lang.reflect.Array;
import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.lang.reflect.InvocationHandler;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;

import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.Label;
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.Opcodes;

import com.hbm.handler.ThreeInts;
import com.hbm.inventory.FluidStack;
import com.hbm.inventory.fluid.FluidType;
import com.hbm.inventory.fluid.Fluids;
import com.hbm.util.Tuple;
import com.makentmgreatagain.MakeNTMGreatAgain;
import com.makentmgreatagain.init.ModBlocks;
import com.makentmgreatagain.init.ModFluids;

import cpw.mods.fml.common.FMLCommonHandler;
import net.minecraft.block.Block;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.init.Blocks;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.server.MinecraftServer;
import net.minecraft.util.ChunkCoordinates;
import net.minecraft.util.MathHelper;
import net.minecraft.world.Teleporter;
import net.minecraft.world.World;
import net.minecraft.world.WorldProvider;
import net.minecraft.world.WorldSavedData;
import net.minecraft.world.WorldServer;
import net.minecraft.world.biome.BiomeGenBase;
import net.minecraft.world.biome.WorldChunkManagerHell;
import net.minecraft.world.chunk.IChunkProvider;
import net.minecraft.world.storage.MapStorage;
import net.minecraftforge.common.DimensionManager;
import net.minecraftforge.common.util.EnumHelper;

/**
 * 航天版 (NTM: Space) 零硬依赖完整适配层：
 * <ul>
 *   <li><b>普通 HBM 原版环境</b>：检测不到 {@code com.hbm.dim.SolarSystem}，本类自动休眠，
 *       欧罗巴失联保持单世界（主世界 dim=0）净化通关模式；</li>
 *   <li><b>航天版 (NTM: Space) 环境</b>：在 {@code preInit} 阶段动态激活 Sarnus 的卫星 <b>Eeloo</b>：
 *     <ol>
 *       <li>通过 {@link EnumHelper#addEnum} 向 {@code SolarSystem.Body} 注入 {@code EELOO("eeloo")}；</li>
 *       <li>将 {@code CelestialBody("eeloo")} 绑定至独立维度 {@value #EELOO_DIMENSION_ID}，开启可着陆与火箭导航，
 *           配置 1.0 bar 基础气压（驱动火箭阻力、液态海洋与土星环天空散射）与酸腐核海水属性，
 *           而实际大气毒害/雾霾/PLSS 机制仍完全遵循本附属欧罗巴大气规则；</li>
 *       <li>通过 Forge 内置 ASM 动态生成 {@code WorldProviderEuropaEeloo extends WorldProviderCelestial}，
 *           原生继承航天版 {@code SkyProviderCelestial}（抬头直视巨大的 Sarnus 与行星环）、重力、日照与宇宙航行；</li>
 *       <li>支持正压空气洗涤机与航天版 {@code ChunkAtmosphereManager} / {@code IAtmosphereProvider} 双向互通。</li>
 *     </ol>
 *   </li>
 * </ul>
 */
public final class EuropaSpaceCompat {

	/** 航天版模式下 Sarnus 卫星 Eeloo 的独立维度 ID（紧接 SpaceConfig.thatmoDimension = 413025）。 */
	public static final int EELOO_DIMENSION_ID = 413026;
	/** 航天版硬盘处理器解析 Eeloo 星球坐标所需的最低处理器等级（1~3 级中设为 2 级，与 Eve/Dres 同级）。 */
	public static final int EELOO_MIN_PROCESSING_LEVEL = 2;
	private static final String EELOO_BASE_DATA_NAME = "mnga_europa_eeloo_base";
	/** 标记当前线程正执行本附属自身发起的合法跨维传送（用于跨维白名单放行）。 */
	private static final ThreadLocal<Boolean> INTERNAL_TRANSFER = new ThreadLocal<Boolean>();
	/** 重入保护：防止 getEuropaIndoorAtmosphereOverride / shouldBypassSpaceBreathDamage 内部意外回调造成无限递归。 */
	private static final ThreadLocal<Boolean> IN_ATMO_OVERRIDE = new ThreadLocal<Boolean>();
	/** 已由本附属室内多组分大气系统接管的 CBT_Atmosphere 实例弱集合（用于屏蔽航天版双重酸腐伤害，自动 GC）。 */
	private static final Map<Object, Boolean> MANAGED_INDOOR_ATMOS =
			java.util.Collections.synchronizedMap(new WeakHashMap<Object, Boolean>());
	private static Method mCelestialGetTrait = null;
	private static Class<?> cCbtAtmoClass = null;
	private static Class<?> cWorldProviderOrbit = null;
	private static Method mHbmPropsSetOxy = null;
	private static boolean oxyTimerReflInit = false;

	private static boolean probed = false;
	private static boolean spaceModLoaded = false;
	private static boolean spaceInitAttempted = false;
	private static boolean eelooModeActive = false;
	private static int eelooBodyOrdinal = 0;

	private static Constructor<?> ctorCbtAtmo = null;
	private static Constructor<?> ctorCbtAtmoEmpty = null;
	private static Method mCbtAtmoAnd = null;
	private static Method mCbtAtmoAdd = null;
	private static Method mCbtAtmoGetPressure = null;
	private static Method mCbtAtmoHasFluid = null;

	private static boolean atmoReflInit = false;
	private static Object chunkAtmoProxy = null;
	private static Method mCanBreatheLiving = null;
	private static Method mCanBreatheAtmo = null;
	private static Method mGetAtmoCoords = null;
	private static Method mGetBlobs = null;
	private static Method mRegisterAtmosphere = null;
	private static Method mUnregisterAtmosphere = null;
	private static Field fBlobHandler = null;
	private static Field fBlobGraph = null;
	private static Field fWorldBlobs = null;
	private static Method mProviderFluidType = null;
	private static Method mProviderFluidPressure = null;
	private static Method mProviderRootPosition = null;
	private static Method mBlobHasFluid = null;
	private static Method mBlobHasPressure = null;
	private static Method mBlobConsume = null;
	private static Method mBlobGetLocations = null;
	private static Method mFtGaseousCapture = null;
	private static Method mCelestialEmitGas = null;
	private static Field fCbtAtmoFluids = null;
	private static Field fAtmoEntryFluid = null;
	private static Field fAtmoEntryPressure = null;
	private static Class<?> cIAtmosphereProvider = null;
	private static FluidType cachedSpaceEarthAir = null;

	/** 正压空气洗涤机 -> 动态 IAtmosphereProvider 代理实例（防重复注册与内存泄漏）。 */
	private static final Map<TileEntityPositiveAirScrubber, Object> SCRUBBER_PROXIES =
			new WeakHashMap<TileEntityPositiveAirScrubber, Object>();
	/** 无洗涤机但仍严格密闭的残留洁净室：dimId -> (zoneKey -> IAtmosphereProvider 代理实例)。 */
	private static final Map<Integer, Map<Long, Object>> RESIDUAL_PROXIES =
			new java.util.HashMap<Integer, Map<Long, Object>>();

	private EuropaSpaceCompat() {}

	/** 运行时检测当前环境是否加载了 HBM 航天版 (NTM: Space)。 */
	public static boolean isSpaceModLoaded() {
		if(!probed) {
			probed = true;
			try {
				Class.forName("com.hbm.dim.SolarSystem", false, EuropaSpaceCompat.class.getClassLoader());
				spaceModLoaded = true;
			} catch(Throwable ignored) {
				spaceModLoaded = false;
			}
		}
		return spaceModLoaded;
	}

	/** 航天版 Eeloo 独立维度模式是否已成功激活（false 时无缝回退至普通 HBM 单世界模式）。 */
	public static boolean isEelooModeActive() {
		return isSpaceModLoaded() && eelooModeActive;
	}

	/** 当前线程是否正在执行本附属自身发起的跨维传送（开局/重生/重连拉回/非法跨维回退）。 */
	public static boolean isInternalTransferActive() {
		return Boolean.TRUE.equals(INTERNAL_TRANSFER.get());
	}

	/**
	 * 航天版 (NTM: Space) 服务端崩溃兜底保护：
	 * 强制关闭 {@code GeneralConfig.enableThreadedAtmospheres}（对应 hbm.cfg 的 {@code 1.42_threadedAtmospheres}）。
	 * <p>原因：航天版 {@code AtmosphereBlob.run()} 在后台线程池中遇到气闸开启/失压时，会直接从后台线程调用
	 * {@code world.spawnEntityInWorld(EntityDepress)} 与 {@code block.dropBlockAsItem()}，与主线程
	 * {@code EntityTracker.updateTrackedEntities()} 并发修改 {@code trackedEntities} 引发
	 * {@code ConcurrentModificationException} 崩服。改为同步执行后所有泄压音效与特效仍完整保留且完全线程安全。</p>
	 */
	public static void disableUnsafeThreadedAtmospheres() {
		if(!isSpaceModLoaded()) return;
		try {
			Class<?> cGenCfg = Class.forName("com.hbm.config.GeneralConfig", false, EuropaSpaceCompat.class.getClassLoader());
			Field fThreaded = cGenCfg.getField("enableThreadedAtmospheres");
			if(fThreaded.getBoolean(null)) {
				fThreaded.setBoolean(null, false);
				MakeNTMGreatAgain.LOG.info("[EuropaSpaceCompat] Disabled NTM: Space GeneralConfig.enableThreadedAtmospheres to prevent EntityTracker ConcurrentModificationException on airlock decompression.");
			}
		} catch(Throwable ignored) {}
	}

	/** 返回航天版模式下 Eeloo 卫星所使用的维度 ID。 */
	public static int getEelooDimensionId() {
		return EELOO_DIMENSION_ID;
	}

	/** 返回航天版 {@code SolarSystem.Body.EELOO} 的枚举序数（供 BlockOre 贴图背景自动匹配 Eeloo岩石）。 */
	public static int getEelooBodyOrdinal() {
		return eelooBodyOrdinal;
	}

	/**
	 * 在 preInit（HBM {@code SolarSystem.init()}、本附属 {@code ModBlocks} 与 {@code ModFluids} 注册完毕之后，
	 * 客户端贴图拼接之前）激活航天版 Sarnus 卫星 Eeloo 维度与星图/火箭接入。
	 */
	public static void initSpaceIntegration() {
		if(spaceInitAttempted) return;
		spaceInitAttempted = true;
		if(!isSpaceModLoaded()) return;

		try {
			disableUnsafeThreadedAtmospheres();

			Object bodyEeloo = injectEelooBodyEnum();
			if(bodyEeloo == null) {
				MakeNTMGreatAgain.LOG.warn("[EuropaSpaceCompat] Failed to inject SolarSystem.Body.EELOO; staying in Overworld fallback.");
				return;
			}

			if(!configureEelooCelestialBody(bodyEeloo)) {
				MakeNTMGreatAgain.LOG.warn("[EuropaSpaceCompat] Failed to configure CelestialBody 'eeloo'; staying in Overworld fallback.");
				return;
			}

			if(!registerEelooWorldProvider()) {
				MakeNTMGreatAgain.LOG.warn("[EuropaSpaceCompat] Failed to register WorldProviderEuropaEeloo; staying in Overworld fallback.");
				return;
			}

			installIndoorAtmosphereProxy();

			eelooModeActive = true;
			MakeNTMGreatAgain.LOG.info("[EuropaSpaceCompat] NTM: Space detected! Activated Sarnus moon Eeloo (dim="
					+ EELOO_DIMENSION_ID + ") with full spaceflight & atmosphere integration.");
		} catch(Throwable t) {
			eelooModeActive = false;
			MakeNTMGreatAgain.LOG.error("[EuropaSpaceCompat] Space integration failed; falling back to base HBM single-world mode.", t);
		}
	}

	@SuppressWarnings({ "unchecked", "rawtypes" })
	private static Object injectEelooBodyEnum() throws Exception {
		Class bodyClass = Class.forName("com.hbm.dim.SolarSystem$Body");
		Object[] constants = bodyClass.getEnumConstants();
		if(constants != null) {
			for(Object c : constants) {
				if("EELOO".equals(((Enum<?>) c).name())) {
					return c;
				}
			}
		}
		return EnumHelper.addEnum(bodyClass, "EELOO", new Class<?>[] { String.class }, new Object[] { "eeloo" });
	}

	@SuppressWarnings({ "unchecked", "rawtypes" })
	private static boolean configureEelooCelestialBody(Object bodyEeloo) throws Exception {
		Class<?> cCelestial = Class.forName("com.hbm.dim.CelestialBody");
		Method mGetOrNull = cCelestial.getMethod("getBodyOrNull", String.class);
		Object eeloo = mGetOrNull.invoke(null, "eeloo");
		if(eeloo == null) return false;

		// 1) 激活为可着陆卫星并绑定维度 ID 与 SolarSystem.Body.EELOO
		eelooBodyOrdinal = ((Enum<?>) bodyEeloo).ordinal();
		cCelestial.getField("dimensionId").setInt(eeloo, EELOO_DIMENSION_ID);
		cCelestial.getField("canLand").setBoolean(eeloo, true);
		cCelestial.getField("type").set(eeloo, bodyEeloo);
		cCelestial.getField("hasIce").setBoolean(eeloo, true);
		cCelestial.getField("color").set(eeloo, new float[] { 0.56F, 0.64F, 0.38F });
		setEelooMinProcessingLevel(cCelestial, eeloo, EELOO_MIN_PROCESSING_LEVEL);

		// 2) 绑定 Eeloo岩石 与 酸蚀淤泥 贴图，保证 BlockOre 贴图拼接与轨道俯视预览自然融入 Eeloo 岩层
		Method mBlockTex = cCelestial.getMethod("withBlockTextures", String.class, String.class);
		mBlockTex.invoke(eeloo,
				"makentmgreatagain:textures/blocks/eeloo_rock.png",
				"makentmgreatagain:textures/blocks/acid_silt.png");

		// 3) 配置 1.00 atm 专属「Eeloo大气」+「酸腐核海水」：
		//    - 大气勘探仪直接显示「Eeloo大气: 1.0000atm」，大气压缩机抽取 Eeloo大气 供低温蒸馏塔分馏；
		//    - 室外不可呼吸、植物无法存活；室内正压空气洗涤机通过 IAtmosphereProvider 注入 1.0 atm 地球空气保压。
		try {
			Class<?> cTrait = Class.forName("com.hbm.dim.trait.CelestialBodyTrait");
			Class<?> cAtmo = Class.forName("com.hbm.dim.trait.CBT_Atmosphere");
			Class<?> cWater = Class.forName("com.hbm.dim.trait.CBT_Water");
			Class<?> cTemp = Class.forName("com.hbm.dim.trait.CBT_Temperature");

			FluidType eelooAir = (ModFluids.EELOO_AIR != null && ModFluids.EELOO_AIR.type != null)
					? ModFluids.EELOO_AIR.type : Fluids.CARBONDIOXIDE;
			FluidType acidSea = (ModFluids.ACID_NUCLEAR_SEAWATER != null && ModFluids.ACID_NUCLEAR_SEAWATER.type != null)
					? ModFluids.ACID_NUCLEAR_SEAWATER.type : Fluids.WATER;

			Constructor<?> ctorAtmo = cAtmo.getConstructor(FluidType.class, double.class);
			Object atmoTrait = ctorAtmo.newInstance(eelooAir, Double.valueOf(1.0D));

			Constructor<?> ctorWater = cWater.getConstructor(FluidType.class);
			Object waterTrait = ctorWater.newInstance(acidSea);

			Constructor<?> ctorTemp = cTemp.getConstructor(float.class);
			Object tempTrait = ctorTemp.newInstance(Float.valueOf(-25.0F));

			Object traitArray = Array.newInstance(cTrait, 3);
			Array.set(traitArray, 0, atmoTrait);
			Array.set(traitArray, 1, waterTrait);
			Array.set(traitArray, 2, tempTrait);
			Method mWithTraits = cCelestial.getMethod("withTraits", traitArray.getClass());
			mWithTraits.invoke(eeloo, traitArray);
		} catch(Throwable t) {
			MakeNTMGreatAgain.LOG.warn("[EuropaSpaceCompat] Optional Eeloo trait setup skipped: " + t.getMessage());
		}

		// 4) 注册到 CelestialBody.dimToBodyMap，确保 CelestialBody.getBody(world) / 火箭 / 轨道站全部识别 Eeloo
		Field fDimMap = cCelestial.getDeclaredField("dimToBodyMap");
		fDimMap.setAccessible(true);
		Map dimMap = (Map) fDimMap.get(null);
		if(dimMap != null) {
			dimMap.put(Integer.valueOf(EELOO_DIMENSION_ID), eeloo);
		}

		// 5) 预热 Body.EELOO.body 缓存字段
		try {
			Field fBody = bodyEeloo.getClass().getDeclaredField("body");
			fBody.setAccessible(true);
			fBody.set(bodyEeloo, eeloo);
		} catch(Throwable ignored) {}

		// 6) 为 Body.EELOO 绑定 CelestialBedrockOre 映射（复用 Laythe 海洋卫星基岩矿表，不改动 oreTypes 长度）
		//    防止航天版 NEI 的 OreSlopperHandler 与 ItemBedrockOreBase 调用 CelestialBedrockOre.get(EELOO).types 时空指针崩溃，
		//    同时不新增 oreTypes 条目以免超出 ItemBedrockOreNew.icons[] 预分配数组长度。
		try {
			Class<?> cBedrock = Class.forName("com.hbm.items.special.ItemBedrockOreNew$CelestialBedrockOre", true,
					EuropaSpaceCompat.class.getClassLoader());
			Field fOreMap = cBedrock.getDeclaredField("oreMap");
			fOreMap.setAccessible(true);
			Map oreMap = (Map) fOreMap.get(null);
			if(oreMap != null && !oreMap.containsKey(bodyEeloo)) {
				Object template = null;
				try {
					Object laytheEnum = Enum.valueOf((Class) bodyEeloo.getClass(), "LAYTHE");
					template = oreMap.get(laytheEnum);
				} catch(Throwable ignored) {}
				if(template == null && !oreMap.isEmpty()) {
					template = oreMap.values().iterator().next();
				}
				if(template != null) {
					oreMap.put(bodyEeloo, template);
				}
			}
		} catch(Throwable t) {
			MakeNTMGreatAgain.LOG.warn("[EuropaSpaceCompat] Optional Eeloo bedrock ore map binding skipped: " + t.getMessage());
		}

		// 7) 将 Eeloo 上实际生成的 HBM 矿石标记为可在 Eeloo 生成（已剔除石棉矿与钍矿）
		try {
			Class<?> cBlockOre = Class.forName("com.hbm.blocks.generic.BlockOre");
			Method mAddValidBody = cBlockOre.getMethod("addValidBody", Block.class, bodyEeloo.getClass());
			Block[] eelooHbmOres = new Block[] {
				com.hbm.blocks.ModBlocks.ore_copper,
				com.hbm.blocks.ModBlocks.ore_aluminium,
				com.hbm.blocks.ModBlocks.ore_lead,
				com.hbm.blocks.ModBlocks.ore_sulfur,
				com.hbm.blocks.ModBlocks.ore_titanium,
				com.hbm.blocks.ModBlocks.ore_tungsten,
				com.hbm.blocks.ModBlocks.ore_uranium,
				com.hbm.blocks.ModBlocks.ore_beryllium,
				com.hbm.blocks.ModBlocks.ore_rare,
				com.hbm.blocks.ModBlocks.ore_cinnebar,
				com.hbm.blocks.ModBlocks.ore_cobalt,
				com.hbm.blocks.ModBlocks.cluster_iron,
				com.hbm.blocks.ModBlocks.cluster_titanium,
				com.hbm.blocks.ModBlocks.cluster_aluminium,
				com.hbm.blocks.ModBlocks.cluster_copper
			};
			for(Block b : eelooHbmOres) {
				if(b != null) mAddValidBody.invoke(null, b, bodyEeloo);
			}
		} catch(Throwable ignored) {}

		return true;
	}

	private static void setEelooMinProcessingLevel(Class<?> cCelestial, Object eeloo, int level) {
		try {
			Method mWithMin = cCelestial.getMethod("withMinProcessingLevel", int.class);
			mWithMin.invoke(eeloo, Integer.valueOf(level));
			return;
		} catch(NoSuchMethodException ignored) {
		} catch(Throwable t) {
			MakeNTMGreatAgain.LOG.warn("[EuropaSpaceCompat] Failed to invoke CelestialBody.withMinProcessingLevel(" + level + "): " + t.getMessage());
		}
		try {
			Field fMin = cCelestial.getDeclaredField("minProcessingLevel");
			fMin.setAccessible(true);
			fMin.setInt(eeloo, level);
		} catch(Throwable t) {
			MakeNTMGreatAgain.LOG.warn("[EuropaSpaceCompat] Optional Eeloo minProcessingLevel setup skipped: " + t.getMessage());
		}
	}

	@SuppressWarnings("unchecked")
	private static boolean registerEelooWorldProvider() throws Exception {
		String className = "com.makentmgreatagain.europa.WorldProviderEuropaEeloo";
		Class<? extends WorldProvider> providerClass;
		try {
			providerClass = (Class<? extends WorldProvider>) Class.forName(className, false, EuropaSpaceCompat.class.getClassLoader());
		} catch(ClassNotFoundException e) {
			byte[] bytecode = generateEelooProviderBytecode();
			Method mDefine = ClassLoader.class.getDeclaredMethod("defineClass", String.class, byte[].class, int.class, int.class);
			mDefine.setAccessible(true);
			providerClass = (Class<? extends WorldProvider>) mDefine.invoke(
					EuropaSpaceCompat.class.getClassLoader(), className, bytecode, Integer.valueOf(0), Integer.valueOf(bytecode.length));
		}

		if(!DimensionManager.isDimensionRegistered(EELOO_DIMENSION_ID)) {
			DimensionManager.registerProviderType(EELOO_DIMENSION_ID, providerClass, false);
			DimensionManager.registerDimension(EELOO_DIMENSION_ID, EELOO_DIMENSION_ID);
		}
		return true;
	}

	/**
	 * 替换航天版 {@code ChunkAtmosphereManager.proxy} 为轻量子类：
	 * 在欧罗巴/Eeloo 洁净室内返回纯粹的 {@code 0.75 二氧化碳 + 0.25 液氧}（彻底不含富氧空气 EARTHAIR 与 Eeloo大气），
	 * 室外及其他维度完全委托给航天版原逻辑。
	 */
	private static void installIndoorAtmosphereProxy() {
		try {
			Class<?> cAtmo = Class.forName("com.hbm.dim.trait.CBT_Atmosphere");
			ctorCbtAtmo = cAtmo.getConstructor(FluidType.class, double.class);
			ctorCbtAtmoEmpty = cAtmo.getConstructor();
			mCbtAtmoAnd = cAtmo.getMethod("and", FluidType.class, double.class);
			mCbtAtmoAdd = cAtmo.getMethod("add", FluidType.class, double.class);
			mCbtAtmoGetPressure = cAtmo.getMethod("getPressure");
			mCbtAtmoHasFluid = cAtmo.getMethod("hasFluid", FluidType.class, double.class);

			String proxyName = "com.makentmgreatagain.europa.EuropaChunkAtmosphereProxy";
			Class<?> proxyCls;
			try {
				proxyCls = Class.forName(proxyName, false, EuropaSpaceCompat.class.getClassLoader());
			} catch(ClassNotFoundException e) {
				byte[] bytes = generateAtmosphereProxyBytecode();
				Method mDefine = ClassLoader.class.getDeclaredMethod("defineClass", String.class, byte[].class, int.class, int.class);
				mDefine.setAccessible(true);
				proxyCls = (Class<?>) mDefine.invoke(
						EuropaSpaceCompat.class.getClassLoader(), proxyName, bytes, Integer.valueOf(0), Integer.valueOf(bytes.length));
			}
			Object instance = proxyCls.newInstance();
			Class<?> cMgr = Class.forName("com.hbm.handler.atmosphere.ChunkAtmosphereManager");
			Field fProxy = cMgr.getField("proxy");
			fProxy.set(null, instance);
			chunkAtmoProxy = instance;
			atmoReflInit = false; // 强制重新绑定反射缓存至新 proxy
		} catch(Throwable t) {
			MakeNTMGreatAgain.LOG.warn("[EuropaSpaceCompat] Could not install indoor 0.75 CO2 + 0.25 LOX proxy: " + t.getMessage());
		}
	}

	private static byte[] generateAtmosphereProxyBytecode() {
		String self = "com/makentmgreatagain/europa/EuropaChunkAtmosphereProxy";
		String superName = "com/hbm/handler/atmosphere/ChunkAtmosphereHandler";
		String helper = "com/makentmgreatagain/europa/EuropaSpaceCompat";
		String desc = "(Lnet/minecraft/world/World;IIILcom/hbm/handler/atmosphere/AtmosphereBlob;)Lcom/hbm/dim/trait/CBT_Atmosphere;";

		ClassWriter cw = new ClassWriter(ClassWriter.COMPUTE_MAXS);
		cw.visit(Opcodes.V1_6, Opcodes.ACC_PUBLIC | Opcodes.ACC_SUPER, self, null, superName, null);

		MethodVisitor mv = cw.visitMethod(Opcodes.ACC_PUBLIC, "<init>", "()V", null, null);
		mv.visitCode();
		mv.visitVarInsn(Opcodes.ALOAD, 0);
		mv.visitMethodInsn(Opcodes.INVOKESPECIAL, superName, "<init>", "()V", false);
		mv.visitInsn(Opcodes.RETURN);
		mv.visitMaxs(0, 0);
		mv.visitEnd();

		mv = cw.visitMethod(Opcodes.ACC_PUBLIC, "getAtmosphere", desc, null, null);
		mv.visitCode();
		mv.visitVarInsn(Opcodes.ALOAD, 1);
		mv.visitVarInsn(Opcodes.ILOAD, 2);
		mv.visitVarInsn(Opcodes.ILOAD, 3);
		mv.visitVarInsn(Opcodes.ILOAD, 4);
		mv.visitMethodInsn(Opcodes.INVOKESTATIC, helper, "getEuropaIndoorAtmosphereOverride",
				"(Lnet/minecraft/world/World;III)Ljava/lang/Object;", false);
		mv.visitVarInsn(Opcodes.ASTORE, 6);
		Label fallback = new Label();
		mv.visitVarInsn(Opcodes.ALOAD, 6);
		mv.visitJumpInsn(Opcodes.IFNULL, fallback);
		mv.visitVarInsn(Opcodes.ALOAD, 6);
		mv.visitTypeInsn(Opcodes.CHECKCAST, "com/hbm/dim/trait/CBT_Atmosphere");
		mv.visitInsn(Opcodes.ARETURN);
		mv.visitLabel(fallback);
		mv.visitVarInsn(Opcodes.ALOAD, 0);
		mv.visitVarInsn(Opcodes.ALOAD, 1);
		mv.visitVarInsn(Opcodes.ILOAD, 2);
		mv.visitVarInsn(Opcodes.ILOAD, 3);
		mv.visitVarInsn(Opcodes.ILOAD, 4);
		mv.visitVarInsn(Opcodes.ALOAD, 5);
		mv.visitMethodInsn(Opcodes.INVOKESPECIAL, superName, "getAtmosphere", desc, false);
		mv.visitInsn(Opcodes.ARETURN);
		mv.visitMaxs(0, 0);
		mv.visitEnd();

		// 覆写 getAtmosphere(Entity)：航天版 EntityEffectHandler.handleOxy / handleCorrosion 直接从此接口读取生物所处大气，
		// 为全部欧罗巴原生生物返回 1.0 atm 可呼吸无腐蚀空气，彻底根除航天版 Eeloo 窒息(oxyprime)与酸腐(acid)掉血！
		String entAtmoDesc = "(Lnet/minecraft/entity/Entity;)Lcom/hbm/dim/trait/CBT_Atmosphere;";
		mv = cw.visitMethod(Opcodes.ACC_PUBLIC, "getAtmosphere", entAtmoDesc, null, null);
		mv.visitCode();
		mv.visitVarInsn(Opcodes.ALOAD, 1);
		mv.visitMethodInsn(Opcodes.INVOKESTATIC, helper, "getEuropaNativeEntityAtmosphereOverride",
				"(Lnet/minecraft/entity/Entity;)Ljava/lang/Object;", false);
		mv.visitVarInsn(Opcodes.ASTORE, 2);
		Label superEntAtmo = new Label();
		mv.visitVarInsn(Opcodes.ALOAD, 2);
		mv.visitJumpInsn(Opcodes.IFNULL, superEntAtmo);
		mv.visitVarInsn(Opcodes.ALOAD, 2);
		mv.visitTypeInsn(Opcodes.CHECKCAST, "com/hbm/dim/trait/CBT_Atmosphere");
		mv.visitInsn(Opcodes.ARETURN);
		mv.visitLabel(superEntAtmo);
		mv.visitVarInsn(Opcodes.ALOAD, 0);
		mv.visitVarInsn(Opcodes.ALOAD, 1);
		mv.visitMethodInsn(Opcodes.INVOKESPECIAL, superName, "getAtmosphere", entAtmoDesc, false);
		mv.visitInsn(Opcodes.ARETURN);
		mv.visitMaxs(0, 0);
		mv.visitEnd();

		// 覆写 canBreathe(EntityLivingBase)：欧罗巴原生生物天然免疫；身处本附属已清毒洁净室内时由 EuropaLostEventHandler 独占结算低氧/富氧/高CO2，避免与航天版双重扣血
		String breatheDesc = "(Lnet/minecraft/entity/EntityLivingBase;)Z";
		mv = cw.visitMethod(Opcodes.ACC_PUBLIC, "canBreathe", breatheDesc, null, null);
		mv.visitCode();
		mv.visitVarInsn(Opcodes.ALOAD, 1);
		mv.visitMethodInsn(Opcodes.INVOKESTATIC, helper, "shouldBypassSpaceBreathDamage", breatheDesc, false);
		Label superBreathe = new Label();
		mv.visitJumpInsn(Opcodes.IFEQ, superBreathe);
		mv.visitInsn(Opcodes.ICONST_1);
		mv.visitInsn(Opcodes.IRETURN);
		mv.visitLabel(superBreathe);
		mv.visitVarInsn(Opcodes.ALOAD, 0);
		mv.visitVarInsn(Opcodes.ALOAD, 1);
		mv.visitMethodInsn(Opcodes.INVOKESPECIAL, superName, "canBreathe", breatheDesc, false);
		mv.visitInsn(Opcodes.IRETURN);
		mv.visitMaxs(0, 0);
		mv.visitEnd();

		// 覆写 willCorrode(EntityLivingBase)：欧罗巴原生生物及处于本附属活跃多组分室内的实体屏蔽航天版重复腐蚀判定
		mv = cw.visitMethod(Opcodes.ACC_PUBLIC, "willCorrode", breatheDesc, null, null);
		mv.visitCode();
		mv.visitVarInsn(Opcodes.ALOAD, 1);
		mv.visitMethodInsn(Opcodes.INVOKESTATIC, helper, "shouldBypassSpaceBreathDamage", breatheDesc, false);
		Label superCorrode = new Label();
		mv.visitJumpInsn(Opcodes.IFEQ, superCorrode);
		mv.visitInsn(Opcodes.ICONST_0);
		mv.visitInsn(Opcodes.IRETURN);
		mv.visitLabel(superCorrode);
		mv.visitVarInsn(Opcodes.ALOAD, 0);
		mv.visitVarInsn(Opcodes.ALOAD, 1);
		mv.visitMethodInsn(Opcodes.INVOKESPECIAL, superName, "willCorrode", breatheDesc, false);
		mv.visitInsn(Opcodes.IRETURN);
		mv.visitMaxs(0, 0);
		mv.visitEnd();

		// 覆写 willCorrode(CBT_Atmosphere)：ArmorUtil.checkForCorrosion 经此入口校验，屏蔽由本附属多组分气池生成的室内大气双重腐蚀
		String corrAtmoDesc = "(Lcom/hbm/dim/trait/CBT_Atmosphere;)Z";
		mv = cw.visitMethod(Opcodes.ACC_PUBLIC, "willCorrode", corrAtmoDesc, null, null);
		mv.visitCode();
		mv.visitVarInsn(Opcodes.ALOAD, 1);
		mv.visitMethodInsn(Opcodes.INVOKESTATIC, helper, "isManagedIndoorAtmosphere", "(Ljava/lang/Object;)Z", false);
		Label superCorrodeAtmo = new Label();
		mv.visitJumpInsn(Opcodes.IFEQ, superCorrodeAtmo);
		mv.visitInsn(Opcodes.ICONST_0);
		mv.visitInsn(Opcodes.IRETURN);
		mv.visitLabel(superCorrodeAtmo);
		mv.visitVarInsn(Opcodes.ALOAD, 0);
		mv.visitVarInsn(Opcodes.ALOAD, 1);
		mv.visitMethodInsn(Opcodes.INVOKESPECIAL, superName, "willCorrode", corrAtmoDesc, false);
		mv.visitInsn(Opcodes.IRETURN);
		mv.visitMaxs(0, 0);
		mv.visitEnd();

		// 覆写 hasAtmosphere(World, int, int, int)：直接基于本附属多组分气池返回，不再需要向航天版注册受限半径的假 AtmosphereBlob（彻底根除拆室内隔墙误触发 EntityDepress 泄压爆炸）
		String hasAtmoDesc = "(Lnet/minecraft/world/World;III)Z";
		mv = cw.visitMethod(Opcodes.ACC_PUBLIC, "hasAtmosphere", hasAtmoDesc, null, null);
		mv.visitCode();
		mv.visitVarInsn(Opcodes.ALOAD, 1);
		mv.visitVarInsn(Opcodes.ILOAD, 2);
		mv.visitVarInsn(Opcodes.ILOAD, 3);
		mv.visitVarInsn(Opcodes.ILOAD, 4);
		mv.visitMethodInsn(Opcodes.INVOKESTATIC, helper, "hasManagedIndoorAtmosphere", hasAtmoDesc, false);
		Label superHasAtmo = new Label();
		mv.visitJumpInsn(Opcodes.IFEQ, superHasAtmo);
		mv.visitInsn(Opcodes.ICONST_1);
		mv.visitInsn(Opcodes.IRETURN);
		mv.visitLabel(superHasAtmo);
		mv.visitVarInsn(Opcodes.ALOAD, 0);
		mv.visitVarInsn(Opcodes.ALOAD, 1);
		mv.visitVarInsn(Opcodes.ILOAD, 2);
		mv.visitVarInsn(Opcodes.ILOAD, 3);
		mv.visitVarInsn(Opcodes.ILOAD, 4);
		mv.visitMethodInsn(Opcodes.INVOKESPECIAL, superName, "hasAtmosphere", hasAtmoDesc, false);
		mv.visitInsn(Opcodes.IRETURN);
		mv.visitMaxs(0, 0);
		mv.visitEnd();

		cw.visitEnd();
		return cw.toByteArray();
	}

	private static Object cachedSafeNativeAtmo = null;

	/** 供航天版 ChunkAtmosphereHandler.getAtmosphere(Entity) 覆写调用：欧罗巴原生生物永远视为处于可呼吸无腐蚀大气中。 */
	public static Object getEuropaNativeEntityAtmosphereOverride(net.minecraft.entity.Entity entity) {
		if(!(entity instanceof EntityLivingBase)) return null;
		if(!isNativeEuropaBreather((EntityLivingBase) entity)) return null;
		if(cachedSafeNativeAtmo != null) return cachedSafeNativeAtmo;
		if(ctorCbtAtmo == null) return null;
		try {
			FluidType safeAir = null;
			try {
				Object ea = Fluids.class.getField("EARTHAIR").get(null);
				if(ea instanceof FluidType) safeAir = (FluidType) ea;
			} catch(Throwable ignored) {}
			if(safeAir == null) {
				safeAir = Fluids.OXYGEN != null ? Fluids.OXYGEN : Fluids.AIR;
			}
			cachedSafeNativeAtmo = ctorCbtAtmo.newInstance(safeAir, Double.valueOf(1.0D));
			return cachedSafeNativeAtmo;
		} catch(Throwable ignored) {}
		return null;
	}

	/** 供 EuropaChunkAtmosphereProxy.willCorrode(CBT_Atmosphere) 校验：若该大气由本附属室内气池托管，屏蔽航天版重复腐蚀。 */
	public static boolean isManagedIndoorAtmosphere(Object atmo) {
		return atmo != null && Boolean.TRUE.equals(MANAGED_INDOOR_ATMOS.get(atmo));
	}

	/** 供 EuropaChunkAtmosphereProxy.hasAtmosphere(World, int, int, int) 校验：命中本附属活跃气密室直接返回 true（落日七号人工真空室返回 false）。 */
	public static boolean hasManagedIndoorAtmosphere(World world, int x, int y, int z) {
		if(world == null || world.isRemote || world.provider == null) return false;
		if(!EuropaCleanRoomManager.hasAnyRoomsInDimension(world.provider.dimensionId)) return false;
		if(Boolean.TRUE.equals(IN_ATMO_OVERRIDE.get())) return false;
		IN_ATMO_OVERRIDE.set(Boolean.TRUE);
		try {
			EuropaRoomAtmosphere room = EuropaCleanRoomManager.getRoomAtmosphereAt(world, x, y, z);
			if(room == null) return false;
			if(com.makentmgreatagain.corebound.CoreboundMode.isCoreboundWorld(world)) {
				float outdoorKpa = com.makentmgreatagain.corebound.CoreboundEnvironmentManager.computeOutdoorPressureBar(y) * 100.0F;
				return room.computePressureKpa(outdoorKpa) >= com.makentmgreatagain.corebound.CoreboundRoomPhysics.ARTIFICIAL_VACUUM_MAX_KPA;
			}
			return room.isAcidMistCleared();
		} finally {
			IN_ATMO_OVERRIDE.remove();
		}
	}

	/** 供 EuropaLostEventHandler 调用：在多组分密闭室内未穿戴 PLSS 时重置航天版 5 秒真空倒计时，杜绝与本附属缺氧扣血叠加。 */
	public static void resetSpaceOxyTimer(EntityLivingBase entity) {
		if(entity == null || !isSpaceModLoaded()) return;
		if(!oxyTimerReflInit) {
			oxyTimerReflInit = true;
			try {
				Class<?> clsProps = Class.forName("com.hbm.extprop.HbmLivingProps");
				mHbmPropsSetOxy = clsProps.getMethod("setOxy", EntityLivingBase.class, int.class);
			} catch(Throwable ignored) {
				mHbmPropsSetOxy = null;
			}
		}
		if(mHbmPropsSetOxy != null) {
			try {
				mHbmPropsSetOxy.invoke(null, entity, Integer.valueOf(100));
			} catch(Throwable ignored) {}
		}
	}

	/**
	 * 供航天版 {@code ChunkAtmosphereHandler.canBreathe/willCorrode(EntityLivingBase)} 覆写调用：
	 * 欧罗巴原生生物天然免疫；落日七号维度（双端）与任意星球本附属活跃多组分洁净室内的实体
	 * 由附属自身的环境处理器独占结算呼吸与腐蚀，避免与航天版原生 {@code EntityEffectHandler} 叠加造成双重扣血或地球空气误判。
	 */
	public static boolean shouldBypassSpaceBreathDamage(EntityLivingBase entity) {
		if(entity == null) return false;
		if(isNativeEuropaBreather(entity)) return true;
		if(entity.worldObj == null || entity.worldObj.provider == null) return false;
		// 落日七号（路线 A：dim=0）：双端屏蔽航天版地球呼吸/酸腐判定，统一交由 CoreboundEnvironmentManager 独占结算
		if(com.makentmgreatagain.corebound.CoreboundMode.isCoreboundWorld(entity.worldObj)) return true;
		if(entity.worldObj.isRemote) return false;
		if(!EuropaCleanRoomManager.hasAnyRoomsInDimension(entity.worldObj.provider.dimensionId)) return false;
		if(Boolean.TRUE.equals(IN_ATMO_OVERRIDE.get())) return false;
		IN_ATMO_OVERRIDE.set(Boolean.TRUE);
		try {
			int px = MathHelper.floor_double(entity.posX);
			int py = MathHelper.floor_double(entity.posY + entity.getEyeHeight());
			int pz = MathHelper.floor_double(entity.posZ);
			EuropaRoomAtmosphere room = EuropaCleanRoomManager.getRoomAtmosphereAt(entity.worldObj, px, py, pz);
			return room != null && room.isAcidMistCleared();
		} finally {
			IN_ATMO_OVERRIDE.remove();
		}
	}

	/** 欧罗巴原生生物（海洋鱼类、酸海鸥/酸鸦、渊底酸蜈、骨棘酸蛛、氟晶石魔）天然免疫航天版缺氧与腐蚀大气检测。 */
	public static boolean isNativeEuropaBreather(EntityLivingBase entity) {
		return entity instanceof com.makentmgreatagain.europa.entity.EntityEuropaFish
				|| entity instanceof com.makentmgreatagain.europa.entity.EntityEuropaFlier
				|| entity instanceof com.makentmgreatagain.europa.entity.EntitySeabedCentipede
				|| entity instanceof com.makentmgreatagain.europa.entity.EntityBoneSpider
				|| entity instanceof com.makentmgreatagain.europa.entity.EntityFluoriteGolem
				|| entity instanceof com.makentmgreatagain.europa.entity.EntitySilicaWheel
				|| entity instanceof com.makentmgreatagain.europa.entity.EntityAcidPitcher;
	}

	/**
	 * 全星球活跃多组分密闭室内与「落日七号」地心维度（路线 A：dim=0）气体覆写（带防重入守卫）：
	 * <ul>
	 *   <li><b>落日七号</b>：服务端命中气密室时实时换算多组分气池为 {@code CBT_Atmosphere}（允许人工真空 <0.001 atm），
	 *       未命中或客户端统一返回当前高度静压（1.4~180 bar）的专属无氧 {@code COREBOUND_ROCK_GAS}，防止穿透读取地球 {@code EARTHAIR}；</li>
	 *   <li><b>其他维度</b>：保持原逻辑，仅服务端命中已清毒洁净室时返回室内多组分 {@code CBT_Atmosphere}。</li>
	 * </ul>
	 */
	public static Object getEuropaIndoorAtmosphereOverride(World world, int x, int y, int z) {
		if(world == null || world.provider == null) return null;
		if(Boolean.TRUE.equals(IN_ATMO_OVERRIDE.get())) return null;
		IN_ATMO_OVERRIDE.set(Boolean.TRUE);
		try {
			if(com.makentmgreatagain.corebound.CoreboundMode.isCoreboundWorld(world)) {
				if(!world.isRemote && EuropaCleanRoomManager.hasAnyRoomsInDimension(world.provider.dimensionId)) {
					EuropaRoomAtmosphere room = EuropaCleanRoomManager.getRoomAtmosphereAt(world, x, y, z);
					if(room != null) {
						return buildIndoorRoomAtmosphere(world, room, false);
					}
				}
				return buildCoreboundOutdoorAtmosphere(y);
			}

			if(world.isRemote) return null;
			if(!EuropaCleanRoomManager.hasAnyRoomsInDimension(world.provider.dimensionId)) return null;
			EuropaRoomAtmosphere room = EuropaCleanRoomManager.getRoomAtmosphereAt(world, x, y, z);
			if(room == null || !room.isAcidMistCleared()) return null;
			return buildIndoorRoomAtmosphere(world, room, true);
		} catch(Throwable ignored) {
			return null;
		} finally {
			IN_ATMO_OVERRIDE.remove();
		}
	}

	/** 构造「落日七号」地心室外专属大气：按高度 Y 换算静压（bar → atm）的纯粹无氧 {@code COREBOUND_ROCK_GAS}。 */
	private static Object buildCoreboundOutdoorAtmosphere(int y) throws Exception {
		ensureAtmosphereReflection();
		if(ctorCbtAtmoEmpty == null || mCbtAtmoAdd == null) return null;
		FluidType rockGas = (ModFluids.COREBOUND_ROCK_GAS != null && ModFluids.COREBOUND_ROCK_GAS.type != null
				&& ModFluids.COREBOUND_ROCK_GAS.type != Fluids.NONE)
				? ModFluids.COREBOUND_ROCK_GAS.type : Fluids.CARBONDIOXIDE;
		double bar = Math.max(0.0D, com.makentmgreatagain.corebound.CoreboundEnvironmentManager.computeOutdoorPressureBar(y));
		double atm = bar / 1.01325D;
		Object atmo = ctorCbtAtmoEmpty.newInstance();
		addAtmoComponent(atmo, rockGas, atm);
		MANAGED_INDOOR_ATMOS.put(atmo, Boolean.TRUE);
		return atmo;
	}

	private static Object buildIndoorRoomAtmosphere(World world, EuropaRoomAtmosphere room, boolean applyVacuumFloor) throws Exception {
		ensureAtmosphereReflection();
		if(ctorCbtAtmoEmpty == null || mCbtAtmoAdd == null) return null;

		double denom = Math.max(1000.0D, room.getVolume() * 1000.0D);
		Object atmo = ctorCbtAtmoEmpty.newInstance();

		FluidType eelooAir = (ModFluids.EELOO_AIR != null && ModFluids.EELOO_AIR.type != null && ModFluids.EELOO_AIR.type != Fluids.NONE)
				? ModFluids.EELOO_AIR.type : Fluids.CARBONDIOXIDE;

		double totalAtm = 0.0D;
		totalAtm += addAtmoComponent(atmo, Fluids.OXYGEN, room.getOxygenMb() / denom);
		totalAtm += addAtmoComponent(atmo, Fluids.CARBONDIOXIDE, room.getCo2Mb() / denom);
		totalAtm += addAtmoComponent(atmo, eelooAir, room.getRawEelooAirMb() / denom);
		totalAtm += addAtmoComponent(atmo, Fluids.STEAM, room.getSteamMb() / denom);
		totalAtm += addAtmoComponent(atmo, Fluids.SMOKE, room.getSmokeMb() / denom);

		Map<String, Float> others = room.snapshotOtherGases();
		if(others != null && !others.isEmpty()) {
			for(Map.Entry<String, Float> entry : others.entrySet()) {
				if(entry.getValue() == null || entry.getValue().floatValue() <= 0.0F) continue;
				FluidType ft = Fluids.fromName(entry.getKey());
				if(ft == null || ft == Fluids.NONE) continue;
				totalAtm += addAtmoComponent(atmo, ft, entry.getValue().floatValue() / denom);
			}
		}

		// 有大气星球地表真空防逃课硬底线（>= 0.0095 atm，高于真空焊接台 <=0.001 atm 阈值）；
		// 真空星球/轨道站及落日七号合法人工真空室不施加此底线，保留真空焊接体验
		if(applyVacuumFloor) {
			PlanetAtmosphereProfile outdoor = PlanetAtmosphereProfile.forWorld(world);
			if(!outdoor.isVacuumWorld && totalAtm < 0.0095D) {
				FluidType residual = (ModFluids.NITROGEN != null && ModFluids.NITROGEN.type != null && ModFluids.NITROGEN.type != Fluids.NONE)
						? ModFluids.NITROGEN.type : Fluids.CARBONDIOXIDE;
				addAtmoComponent(atmo, residual, 0.0095D - totalAtm);
			}
		}
		MANAGED_INDOOR_ATMOS.put(atmo, Boolean.TRUE);
		return atmo;
	}

	private static double addAtmoComponent(Object atmo, FluidType type, double partialPressureAtm) throws Exception {
		if(type == null || type == Fluids.NONE || partialPressureAtm < 0.0001D) return 0.0D;
		mCbtAtmoAdd.invoke(atmo, type, Double.valueOf(partialPressureAtm));
		return partialPressureAtm;
	}

	/** 自动探测当前运行环境（MCP 开发环境 vs SRG 混淆生产环境）的方法名，确保 ASM 子类双环境通吃。 */
	private static String resolveMethodName(Class<?> owner, String mcpName, String srgName, Class<?>... params) {
		try {
			owner.getDeclaredMethod(mcpName, params);
			return mcpName;
		} catch(NoSuchMethodException e) {
			return srgName;
		}
	}

	/**
	 * 动态生成 {@code com.makentmgreatagain.europa.WorldProviderEuropaEeloo extends com.hbm.dim.WorldProviderCelestial}。
	 * 全部 8 个方法均为直线无分支委派调用，使用 {@link ClassWriter#COMPUTE_MAXS}，零跨类加载器解析风险。
	 */
	private static byte[] generateEelooProviderBytecode() {
		String self = "com/makentmgreatagain/europa/WorldProviderEuropaEeloo";
		String superName = "com/hbm/dim/WorldProviderCelestial";
		String helper = "com/makentmgreatagain/europa/EuropaSpaceCompat";

		String mRegisterWcm = resolveMethodName(WorldProvider.class, "registerWorldChunkManager", "func_76572_b");
		String mCreateChunkGen = resolveMethodName(WorldProvider.class, "createChunkGenerator", "func_76555_c");
		String mGetDimName = resolveMethodName(WorldProvider.class, "getDimensionName", "func_80007_l");

		ClassWriter cw = new ClassWriter(ClassWriter.COMPUTE_MAXS);
		cw.visit(Opcodes.V1_7, Opcodes.ACC_PUBLIC | Opcodes.ACC_SUPER, self, null, superName, null);

		// 1) public WorldProviderEuropaEeloo() { super(); }
		MethodVisitor mv = cw.visitMethod(Opcodes.ACC_PUBLIC, "<init>", "()V", null, null);
		mv.visitCode();
		mv.visitVarInsn(Opcodes.ALOAD, 0);
		mv.visitMethodInsn(Opcodes.INVOKESPECIAL, superName, "<init>", "()V", false);
		mv.visitInsn(Opcodes.RETURN);
		mv.visitMaxs(0, 0);
		mv.visitEnd();

		// 2) public void registerWorldChunkManager()
		mv = cw.visitMethod(Opcodes.ACC_PUBLIC, mRegisterWcm, "()V", null, null);
		mv.visitCode();
		mv.visitVarInsn(Opcodes.ALOAD, 0);
		mv.visitMethodInsn(Opcodes.INVOKESTATIC, helper, "initEelooChunkManager", "(Lnet/minecraft/world/WorldProvider;)V", false);
		mv.visitInsn(Opcodes.RETURN);
		mv.visitMaxs(0, 0);
		mv.visitEnd();

		// 3) public IChunkProvider createChunkGenerator()
		mv = cw.visitMethod(Opcodes.ACC_PUBLIC, mCreateChunkGen, "()Lnet/minecraft/world/chunk/IChunkProvider;", null, null);
		mv.visitCode();
		mv.visitVarInsn(Opcodes.ALOAD, 0);
		mv.visitMethodInsn(Opcodes.INVOKESTATIC, helper, "createEelooChunkGenerator", "(Lnet/minecraft/world/WorldProvider;)Lnet/minecraft/world/chunk/IChunkProvider;", false);
		mv.visitInsn(Opcodes.ARETURN);
		mv.visitMaxs(0, 0);
		mv.visitEnd();

		// 4) public String getDimensionName()
		mv = cw.visitMethod(Opcodes.ACC_PUBLIC, mGetDimName, "()Ljava/lang/String;", null, null);
		mv.visitCode();
		mv.visitLdcInsn("Eeloo");
		mv.visitInsn(Opcodes.ARETURN);
		mv.visitMaxs(0, 0);
		mv.visitEnd();

		// 5) public Block getStone()
		mv = cw.visitMethod(Opcodes.ACC_PUBLIC, "getStone", "()Lnet/minecraft/block/Block;", null, null);
		mv.visitCode();
		mv.visitMethodInsn(Opcodes.INVOKESTATIC, helper, "getEelooStoneBlock", "()Lnet/minecraft/block/Block;", false);
		mv.visitInsn(Opcodes.ARETURN);
		mv.visitMaxs(0, 0);
		mv.visitEnd();

		// 6) public boolean hasIce() { return true; }
		mv = cw.visitMethod(Opcodes.ACC_PUBLIC, "hasIce", "()Z", null, null);
		mv.visitCode();
		mv.visitInsn(Opcodes.ICONST_1);
		mv.visitInsn(Opcodes.IRETURN);
		mv.visitMaxs(0, 0);
		mv.visitEnd();

		// 7) public float getSunBrightness(float f) { return super.getSunBrightness(f) * 0.72F; }
		mv = cw.visitMethod(Opcodes.ACC_PUBLIC, "getSunBrightness", "(F)F", null, null);
		mv.visitCode();
		mv.visitVarInsn(Opcodes.ALOAD, 0);
		mv.visitVarInsn(Opcodes.FLOAD, 1);
		mv.visitMethodInsn(Opcodes.INVOKESPECIAL, superName, "getSunBrightness", "(F)F", false);
		mv.visitLdcInsn(Float.valueOf(0.72F));
		mv.visitInsn(Opcodes.FMUL);
		mv.visitInsn(Opcodes.FRETURN);
		mv.visitMaxs(0, 0);
		mv.visitEnd();

		// 8) public int getRespawnDimension(EntityPlayerMP player)
		mv = cw.visitMethod(Opcodes.ACC_PUBLIC, "getRespawnDimension", "(Lnet/minecraft/entity/player/EntityPlayerMP;)I", null, null);
		mv.visitCode();
		mv.visitVarInsn(Opcodes.ALOAD, 0);
		mv.visitVarInsn(Opcodes.ALOAD, 1);
		mv.visitMethodInsn(Opcodes.INVOKESTATIC, helper, "getEelooRespawnDimension", "(Lnet/minecraft/world/WorldProvider;Lnet/minecraft/entity/player/EntityPlayerMP;)I", false);
		mv.visitInsn(Opcodes.IRETURN);
		mv.visitMaxs(0, 0);
		mv.visitEnd();

		// 9) public IRenderHandler getSkyRenderer() — 水下屏蔽未受雾效遮挡的星空与土星环，修复海底透视穿帮
		mv = cw.visitMethod(Opcodes.ACC_PUBLIC, "getSkyRenderer", "()Lnet/minecraftforge/client/IRenderHandler;", null, null);
		mv.visitCode();
		mv.visitVarInsn(Opcodes.ALOAD, 0);
		mv.visitMethodInsn(Opcodes.INVOKESTATIC, helper, "getEelooSkyRenderer", "(Lnet/minecraft/world/WorldProvider;)Lnet/minecraftforge/client/IRenderHandler;", false);
		mv.visitInsn(Opcodes.ARETURN);
		mv.visitMaxs(0, 0);
		mv.visitEnd();

		// 10) public ChunkCoordinates getSpawnPoint() — 绕过 DerivedWorldInfo 返回主世界随机出生点的问题，直接锚定孤台二楼起居室
		mv = cw.visitMethod(Opcodes.ACC_PUBLIC, "getSpawnPoint", "()Lnet/minecraft/util/ChunkCoordinates;", null, null);
		mv.visitCode();
		mv.visitVarInsn(Opcodes.ALOAD, 0);
		mv.visitMethodInsn(Opcodes.INVOKESTATIC, helper, "getEelooSpawnPoint", "(Lnet/minecraft/world/WorldProvider;)Lnet/minecraft/util/ChunkCoordinates;", false);
		mv.visitInsn(Opcodes.ARETURN);
		mv.visitMaxs(0, 0);
		mv.visitEnd();

		// 11) public ChunkCoordinates getRandomizedSpawnPoint() — 重生时直接落入起居室室内坐标，避免随机偏移/屋顶偏移导致区块未下发而卡死
		mv = cw.visitMethod(Opcodes.ACC_PUBLIC, "getRandomizedSpawnPoint", "()Lnet/minecraft/util/ChunkCoordinates;", null, null);
		mv.visitCode();
		mv.visitVarInsn(Opcodes.ALOAD, 0);
		mv.visitMethodInsn(Opcodes.INVOKESTATIC, helper, "getEelooRandomizedSpawnPoint", "(Lnet/minecraft/world/WorldProvider;)Lnet/minecraft/util/ChunkCoordinates;", false);
		mv.visitInsn(Opcodes.ARETURN);
		mv.visitMaxs(0, 0);
		mv.visitEnd();

		// 12) public IRenderHandler getWeatherRenderer() — 覆盖 WorldProviderCelestial 的默认天气渲染器，杜绝航天版重叠绘制第二层垂直雨幕
		mv = cw.visitMethod(Opcodes.ACC_PUBLIC, "getWeatherRenderer", "()Lnet/minecraftforge/client/IRenderHandler;", null, null);
		mv.visitCode();
		mv.visitVarInsn(Opcodes.ALOAD, 0);
		mv.visitMethodInsn(Opcodes.INVOKESTATIC, helper, "getEelooWeatherRenderer", "(Lnet/minecraft/world/WorldProvider;)Lnet/minecraftforge/client/IRenderHandler;", false);
		mv.visitInsn(Opcodes.ARETURN);
		mv.visitMaxs(0, 0);
		mv.visitEnd();

		cw.visitEnd();
		return cw.toByteArray();
	}

	// ---- ASM 生成的 WorldProviderEuropaEeloo 静态委派目标 ----

	public static net.minecraftforge.client.IRenderHandler getEelooSkyRenderer(WorldProvider provider) {
		if(!FMLCommonHandler.instance().getEffectiveSide().isClient()) return null;
		try {
			Class<?> cls = Class.forName("com.makentmgreatagain.europa.EuropaClientHandler");
			Method m = cls.getMethod("getEelooSkyRenderer");
			Object res = m.invoke(null);
			if(res instanceof net.minecraftforge.client.IRenderHandler) {
				return (net.minecraftforge.client.IRenderHandler) res;
			}
		} catch(Throwable ignored) {}
		return null;
	}

	public static net.minecraftforge.client.IRenderHandler getEelooWeatherRenderer(WorldProvider provider) {
		if(!FMLCommonHandler.instance().getEffectiveSide().isClient()) return null;
		try {
			Class<?> cls = Class.forName("com.makentmgreatagain.europa.EuropaClientHandler");
			Method m = cls.getMethod("getEelooWeatherRenderer");
			Object res = m.invoke(null);
			if(res instanceof net.minecraftforge.client.IRenderHandler) {
				return (net.minecraftforge.client.IRenderHandler) res;
			}
		} catch(Throwable ignored) {}
		return null;
	}

	public static void initEelooChunkManager(WorldProvider provider) {
		if(provider != null) {
			provider.worldChunkMgr = new WorldChunkManagerHell(BiomeGenBase.deepOcean, 0.0F);
		}
	}

	public static IChunkProvider createEelooChunkGenerator(WorldProvider provider) {
		return new ChunkProviderEuropaLost(provider.worldObj, provider.getSeed());
	}

	public static Block getEelooStoneBlock() {
		if(ModBlocks.eeloo_rock != null) return ModBlocks.eeloo_rock;
		return ModBlocks.corroded_seabed_rock != null ? ModBlocks.corroded_seabed_rock : Blocks.stone;
	}

	public static ChunkCoordinates getEelooSpawnPoint(WorldProvider provider) {
		if(provider != null && provider.worldObj != null && EuropaLostMode.isEuropaSave(provider.worldObj)) {
			return new ChunkCoordinates(
					EuropaStarterBaseBuilder.SPAWN_X,
					EuropaStarterBaseBuilder.SPAWN_Y,
					EuropaStarterBaseBuilder.SPAWN_Z);
		}
		return new ChunkCoordinates(0, EuropaLostMode.SEA_LEVEL + 2, 0);
	}

	public static ChunkCoordinates getEelooRandomizedSpawnPoint(WorldProvider provider) {
		if(provider != null && provider.worldObj != null && EuropaLostMode.isEuropaSave(provider.worldObj)) {
			if(!provider.worldObj.isRemote) {
				ensureEelooStarterBase();
			}
			return new ChunkCoordinates(
					EuropaStarterBaseBuilder.SPAWN_X,
					EuropaStarterBaseBuilder.SPAWN_Y,
					EuropaStarterBaseBuilder.SPAWN_Z);
		}
		ChunkCoordinates cc = getEelooSpawnPoint(provider);
		if(provider != null && provider.worldObj != null) {
			cc.posY = provider.worldObj.getTopSolidOrLiquidBlock(cc.posX, cc.posZ);
		}
		return cc;
	}

	/** 查询 Eeloo 维度在玩家重生时的目标维度；欧罗巴失联存档下（含其他星球/空间站死亡）强制回到 Eeloo，不再豁免 Kerbin 床位。 */
	public static int getEelooRespawnDimension(WorldProvider provider, EntityPlayerMP player) {
		if(provider != null && provider.worldObj != null && EuropaLostMode.isEuropaSave(provider.worldObj)) {
			return EELOO_DIMENSION_ID;
		}
		if(player != null && player.getBedLocation(EELOO_DIMENSION_ID) != null) {
			return EELOO_DIMENSION_ID;
		}
		return 0;
	}

	// ---- 航天版开局/重生直传 Eeloo 孤台二楼起居室（保留 Kerbin 主世界供火箭返航） ----

	/** 持久化标记：记录 Eeloo 维度是否已建好初始孤台，避免多人加入或重启重复覆盖玩家改造。 */
	public static final class EelooBaseSavedData extends WorldSavedData {
		public boolean baseBuilt = false;

		public EelooBaseSavedData(String name) {
			super(name);
		}

		@Override
		public void readFromNBT(NBTTagCompound nbt) {
			this.baseBuilt = nbt.getBoolean("baseBuilt");
		}

		@Override
		public void writeToNBT(NBTTagCompound nbt) {
			nbt.setBoolean("baseBuilt", this.baseBuilt);
		}
	}

	/** 精确坐标传送器：直接把玩家落入目标维度室内准确坐标，绝不搜索屋顶。 */
	private static final class ExactCoordTeleporter extends Teleporter {
		private final double tx, ty, tz;
		private final float yaw;
		private final float pitch;

		ExactCoordTeleporter(WorldServer targetWorld, double tx, double ty, double tz, float yaw) {
			this(targetWorld, tx, ty, tz, yaw, 0.0F);
		}

		ExactCoordTeleporter(WorldServer targetWorld, double tx, double ty, double tz, float yaw, float pitch) {
			super(targetWorld);
			this.tx = tx;
			this.ty = ty;
			this.tz = tz;
			this.yaw = yaw;
			this.pitch = pitch;
		}

		@Override
		public void placeInPortal(Entity entity, double ox, double oy, double oz, float rotationYaw) {
			entity.fallDistance = 0.0F;
			entity.motionX = 0.0D;
			entity.motionY = 0.0D;
			entity.motionZ = 0.0D;
			entity.setLocationAndAngles(this.tx, this.ty, this.tz, this.yaw, this.pitch);
		}

		@Override
		public boolean placeInExistingPortal(Entity entity, double x, double y, double z, float yaw) {
			placeInPortal(entity, x, y, z, yaw);
			return true;
		}

		@Override
		public boolean makePortal(Entity entity) {
			return true;
		}
	}

	/** 判断给定方块是否为孤台-01 的人造建筑特征方块（自然地形绝不会生成此类方块）。 */
	private static boolean isStarterBaseSignatureBlock(Block b) {
		if(b == null || b == Blocks.air) return false;
		return b == com.hbm.blocks.ModBlocks.concrete_colored
				|| b == com.hbm.blocks.ModBlocks.concrete_colored_ext
				|| b == com.hbm.blocks.ModBlocks.concrete_smooth
				|| b == com.hbm.blocks.ModBlocks.concrete
				|| b == com.hbm.blocks.ModBlocks.concrete_pillar
				|| b == com.hbm.blocks.ModBlocks.steel_grate
				|| b == com.hbm.blocks.ModBlocks.steel_scaffold
				|| b == com.hbm.blocks.ModBlocks.deco_steel
				|| b == com.hbm.blocks.ModBlocks.glass_boron
				|| (ModBlocks.glass_erbium != null && b == ModBlocks.glass_erbium);
	}

	/** 方块级兜底检测：核查孤台-01 若干核心锚点是否已存在基地特征方块，防止标记丢失时重复重建并覆盖玩家建筑。 */
	private static boolean isStarterBasePresent(WorldServer eeloo) {
		if(eeloo == null) return false;
		int[][] probes = new int[][] {
			{ 0, EuropaStarterBaseBuilder.FLOOR_Y, 0 },
			{ EuropaStarterBaseBuilder.SPAWN_X, EuropaStarterBaseBuilder.SPAWN_Y - 1, EuropaStarterBaseBuilder.SPAWN_Z },
			{ -10, EuropaStarterBaseBuilder.DECK_Y, 0 },
			{ 14, EuropaStarterBaseBuilder.DECK_Y, 0 },
			{ 0, EuropaStarterBaseBuilder.FLOOR_Y, 10 },
			{ 0, EuropaStarterBaseBuilder.DECK_Y, -16 }
		};
		for(int i = 0; i < probes.length; i++) {
			Block b = eeloo.getBlock(probes[i][0], probes[i][1], probes[i][2]);
			if(isStarterBaseSignatureBlock(b)) {
				return true;
			}
		}
		return false;
	}

	/** 确保 Eeloo 维度已生成一次初始孤台-01（幂等；改存主世界共享 mapStorage 并兼容旧 perWorldStorage 迁移与方块兜底）。 */
	public static WorldServer ensureEelooStarterBase() {
		MinecraftServer server = MinecraftServer.getServer();
		if(server == null) return null;
		WorldServer eeloo = server.worldServerForDimension(EELOO_DIMENSION_ID);
		if(eeloo == null) return null;

		MapStorage storage = eeloo.mapStorage != null ? eeloo.mapStorage : eeloo.perWorldStorage;
		if(storage == null) return eeloo;

		EelooBaseSavedData data = (EelooBaseSavedData) storage.loadData(EelooBaseSavedData.class, EELOO_BASE_DATA_NAME);
		if(data == null) {
			data = new EelooBaseSavedData(EELOO_BASE_DATA_NAME);
			storage.setData(EELOO_BASE_DATA_NAME, data);
		}
		// 兼容旧存档：若共享 mapStorage 尚无记录，尝试从旧 perWorldStorage 迁移一次
		if(!data.baseBuilt && eeloo.perWorldStorage != null && eeloo.perWorldStorage != storage) {
			EelooBaseSavedData legacy = (EelooBaseSavedData) eeloo.perWorldStorage.loadData(
					EelooBaseSavedData.class, EELOO_BASE_DATA_NAME);
			if(legacy != null && legacy.baseBuilt) {
				data.baseBuilt = true;
				data.markDirty();
				storage.saveAllData();
			}
		}
		if(!data.baseBuilt) {
			if(isStarterBasePresent(eeloo)) {
				MakeNTMGreatAgain.LOG.info("[EuropaSpaceCompat] Detected existing starter base blocks in Eeloo; skipping rebuild and persisting baseBuilt=true.");
				data.baseBuilt = true;
				data.markDirty();
				storage.saveAllData();
			} else {
				eeloo.getWorldInfo().setSpawnPosition(
						EuropaStarterBaseBuilder.SPAWN_X,
						EuropaStarterBaseBuilder.SPAWN_Y,
						EuropaStarterBaseBuilder.SPAWN_Z);
				EuropaStarterBaseBuilder.build(eeloo);
				data.baseBuilt = true;
				data.markDirty();
				storage.saveAllData();
			}
		}
		return eeloo;
	}

	/** 航天版模式下，将玩家精准送入 Eeloo (dim=413026) 孤台二楼生活起居室。 */
	public static boolean transferPlayerToEelooCrewQuarters(EntityPlayerMP player) {
		if(player == null || !isEelooModeActive()) return false;
		WorldServer eeloo = ensureEelooStarterBase();
		if(eeloo == null) return false;
		return transferPlayerToEelooCoords(
				player,
				eeloo,
				EuropaStarterBaseBuilder.SPAWN_X + 0.5D,
				EuropaStarterBaseBuilder.SPAWN_Y + 0.1D,
				EuropaStarterBaseBuilder.SPAWN_Z + 0.5D,
				180.0F);
	}

	/** 航天版模式下，优先将玩家传送回 Eeloo (dim=413026) 有效床位；若无有效床位则送回孤台二楼生活起居室。 */
	public static boolean transferPlayerToEelooBedOrCrewQuarters(EntityPlayerMP player) {
		if(player == null || !isEelooModeActive()) return false;
		WorldServer eeloo = ensureEelooStarterBase();
		if(eeloo == null) return false;

		double tx = EuropaStarterBaseBuilder.SPAWN_X + 0.5D;
		double ty = EuropaStarterBaseBuilder.SPAWN_Y + 0.1D;
		double tz = EuropaStarterBaseBuilder.SPAWN_Z + 0.5D;
		float yaw = 180.0F;

		ChunkCoordinates bed = player.getBedLocation(EELOO_DIMENSION_ID);
		if(bed != null) {
			ChunkCoordinates verified = EntityPlayer.verifyRespawnCoordinates(
					eeloo, bed, player.isSpawnForced(EELOO_DIMENSION_ID));
			if(verified != null) {
				tx = verified.posX + 0.5D;
				ty = verified.posY + 0.1D;
				tz = verified.posZ + 0.5D;
				yaw = player.rotationYaw;
			}
		}
		return transferPlayerToEelooCoords(player, eeloo, tx, ty, tz, yaw);
	}

	/**
	 * 通用精确跨维传送：将玩家精准送回指定维度与坐标，并同步更新 {@code playerNetServerHandler} 与周边区块。
	 * 全程置位 {@link #INTERNAL_TRANSFER}，保证不会被跨维白名单二次拦截。
	 */
	public static boolean transferPlayerToDimensionCoords(EntityPlayerMP player, int targetDim,
			double tx, double ty, double tz, float yaw, float pitch) {
		MinecraftServer server = MinecraftServer.getServer();
		if(player == null || server == null) return false;
		WorldServer targetWorld = server.worldServerForDimension(targetDim);
		if(targetWorld == null) return false;

		Boolean prev = INTERNAL_TRANSFER.get();
		INTERNAL_TRANSFER.set(Boolean.TRUE);
		try {
			// 关键修复：PlayerRespawnEvent 在 NetHandlerPlayServer.processClientStatus 覆写 playerEntity 之前触发；
			// 必须先将 playerNetServerHandler.playerEntity 绑定到当前新玩家实体，否则 setPlayerLocation 只会移动已死亡旧实体，
			// 导致服务端新实体坐标停留在远处、目标区块永不下发、客户端永远卡在空虚天空 (-1, 73, 3)！
			if(player.playerNetServerHandler != null && player.playerNetServerHandler.playerEntity != player) {
				player.playerNetServerHandler.playerEntity = player;
			}
			if(player.ridingEntity != null) {
				player.mountEntity(null);
			}
			if(player.dimension != targetDim) {
				server.getConfigurationManager().transferPlayerToDimension(
						player, targetDim, new ExactCoordTeleporter(targetWorld, tx, ty, tz, yaw, pitch));
			}
			player.fallDistance = 0.0F;
			player.motionX = 0.0D;
			player.motionY = 0.0D;
			player.motionZ = 0.0D;
			player.setLocationAndAngles(tx, ty, tz, yaw, pitch);
			targetWorld.theChunkProviderServer.loadChunk(MathHelper.floor_double(tx) >> 4, MathHelper.floor_double(tz) >> 4);
			targetWorld.getPlayerManager().updatePlayerPertinentChunks(player);
			if(player.playerNetServerHandler != null) {
				player.playerNetServerHandler.setPlayerLocation(tx, ty, tz, yaw, pitch);
			} else {
				player.setPositionAndUpdate(tx, ty, tz);
			}
			return true;
		} finally {
			if(prev == null) {
				INTERNAL_TRANSFER.remove();
			} else {
				INTERNAL_TRANSFER.set(prev);
			}
		}
	}

	private static boolean transferPlayerToEelooCoords(EntityPlayerMP player, WorldServer eeloo,
			double tx, double ty, double tz, float yaw) {
		if(player == null || eeloo == null) return false;
		int dim = eeloo.provider != null ? eeloo.provider.dimensionId : EELOO_DIMENSION_ID;
		return transferPlayerToDimensionCoords(player, dim, tx, ty, tz, yaw, 0.0F);
	}

	// ---- 航天版大气/空气泵双向互通 ----

	public static FluidType getSpaceEarthAirFluid() {
		if(cachedSpaceEarthAir != null) return cachedSpaceEarthAir;
		if(isSpaceModLoaded()) {
			try {
				Field f = Fluids.class.getField("EARTHAIR");
				Object val = f.get(null);
				if(val instanceof FluidType) {
					cachedSpaceEarthAir = (FluidType) val;
					return cachedSpaceEarthAir;
				}
			} catch(Throwable ignored) {}
		}
		cachedSpaceEarthAir = Fluids.AIR;
		return cachedSpaceEarthAir;
	}

	private static void ensureAtmosphereReflection() {
		if(atmoReflInit) return;
		atmoReflInit = true;
		if(!isSpaceModLoaded()) return;
		try {
			Class<?> mgr = Class.forName("com.hbm.handler.atmosphere.ChunkAtmosphereManager");
			cIAtmosphereProvider = Class.forName("com.hbm.handler.atmosphere.IAtmosphereProvider");
			Field fProxy = mgr.getField("proxy");
			chunkAtmoProxy = fProxy.get(null);
			if(chunkAtmoProxy != null) {
				Class<?> cAtmo = Class.forName("com.hbm.dim.trait.CBT_Atmosphere");
				if(ctorCbtAtmoEmpty == null) ctorCbtAtmoEmpty = cAtmo.getConstructor();
				if(mCbtAtmoAdd == null) mCbtAtmoAdd = cAtmo.getMethod("add", FluidType.class, double.class);
				if(mCbtAtmoGetPressure == null) mCbtAtmoGetPressure = cAtmo.getMethod("getPressure");
				if(mCbtAtmoHasFluid == null) mCbtAtmoHasFluid = cAtmo.getMethod("hasFluid", FluidType.class, double.class);
				mCanBreatheLiving = chunkAtmoProxy.getClass().getMethod("canBreathe", EntityLivingBase.class);
				mCanBreatheAtmo = chunkAtmoProxy.getClass().getMethod("canBreathe", cAtmo);
				mGetAtmoCoords = chunkAtmoProxy.getClass().getMethod("getAtmosphere", World.class, int.class, int.class, int.class);
				mGetBlobs = chunkAtmoProxy.getClass().getMethod("getBlobs", World.class, int.class, int.class, int.class);
				mRegisterAtmosphere = chunkAtmoProxy.getClass().getMethod("registerAtmosphere", cIAtmosphereProvider);
				mUnregisterAtmosphere = chunkAtmoProxy.getClass().getMethod("unregisterAtmosphere", cIAtmosphereProvider);
				Class<?> cBlob = Class.forName("com.hbm.handler.atmosphere.AtmosphereBlob");
				fBlobHandler = cBlob.getDeclaredField("handler");
				fBlobHandler.setAccessible(true);
				mBlobHasFluid = cBlob.getMethod("hasFluid", FluidType.class, double.class);
				mBlobHasPressure = cBlob.getMethod("hasPressure", double.class);
				mBlobConsume = cBlob.getMethod("consume", int.class);
				mProviderFluidType = cIAtmosphereProvider.getMethod("getFluidType");
				mProviderFluidPressure = cIAtmosphereProvider.getMethod("getFluidPressure");
				try {
					mProviderRootPosition = cIAtmosphereProvider.getMethod("getRootPosition");
					fBlobGraph = cBlob.getDeclaredField("graph");
					fBlobGraph.setAccessible(true);
					mBlobGetLocations = cBlob.getMethod("getLocations");
					Class<?> cAtmoHandler = Class.forName("com.hbm.handler.atmosphere.ChunkAtmosphereHandler");
					fWorldBlobs = cAtmoHandler.getDeclaredField("worldBlobs");
					fWorldBlobs.setAccessible(true);
				} catch(Throwable ignored) {}
				Class<?> cFtGas = Class.forName("com.hbm.inventory.fluid.trait.FT_Gaseous");
				mFtGaseousCapture = cFtGas.getMethod("capture", World.class, FluidType.class, double.class);
				try {
					Class<?> cBody = Class.forName("com.hbm.dim.CelestialBody");
					mCelestialEmitGas = cBody.getMethod("emitGas", World.class, FluidType.class, double.class);
					mCelestialGetTrait = cBody.getMethod("getTrait", World.class, Class.class);
					cCbtAtmoClass = cAtmo;
					cWorldProviderOrbit = Class.forName("com.hbm.dim.orbit.WorldProviderOrbit");
				} catch(Throwable ignored) {}
				try {
					fCbtAtmoFluids = cAtmo.getField("fluids");
					Class<?> cEntry = Class.forName("com.hbm.dim.trait.CBT_Atmosphere$FluidEntry");
					fAtmoEntryFluid = cEntry.getField("fluid");
					fAtmoEntryPressure = cEntry.getField("pressure");
				} catch(Throwable ignored) {}
			}
		} catch(Throwable ignored) {
			chunkAtmoProxy = null;
			mCanBreatheLiving = null;
			mCanBreatheAtmo = null;
			mGetAtmoCoords = null;
			mGetBlobs = null;
			mRegisterAtmosphere = null;
			mUnregisterAtmosphere = null;
			fBlobHandler = null;
			mBlobHasFluid = null;
			mBlobHasPressure = null;
			mBlobConsume = null;
			mProviderFluidType = null;
			mProviderFluidPressure = null;
			mFtGaseousCapture = null;
			mCelestialEmitGas = null;
			fCbtAtmoFluids = null;
			fAtmoEntryFluid = null;
			fAtmoEntryPressure = null;
			cIAtmosphereProvider = null;
		}
	}

	/**
	 * 航天版进气机环境检查与气体消耗：
	 * 检查坐标处是否存在目标流体（{@code Fluids.AIR} 兼容航天版默认富氮氧大气 {@code EARTHAIR}），
	 * 并按航天版原生逻辑扣除室外大气（{@code FT_Gaseous.capture}）或密闭 {@code AtmosphereBlob} 储量。
	 */
	public static boolean tryConsumeSpaceAtmosphere(World world, int x, int y, int z, FluidType target, int requestedMb) {
		if(world == null || target == null || target == Fluids.NONE || !isSpaceModLoaded()) return false;
		ensureAtmosphereReflection();
		if(chunkAtmoProxy == null || mGetAtmoCoords == null || mCbtAtmoGetPressure == null || mCbtAtmoHasFluid == null) {
			return false;
		}
		try {
			Object atmo = mGetAtmoCoords.invoke(chunkAtmoProxy, world,
					Integer.valueOf(x), Integer.valueOf(y), Integer.valueOf(z));
			if(atmo == null) return false;
			double totalPressure = ((Number) mCbtAtmoGetPressure.invoke(atmo)).doubleValue();
			if(totalPressure <= 0.01D) return false;

			FluidType consumeFluid = null;
			if(((Boolean) mCbtAtmoHasFluid.invoke(atmo, target, Double.valueOf(0.01D))).booleanValue()) {
				consumeFluid = target;
			} else if(target == Fluids.AIR) {
				FluidType earthAir = getSpaceEarthAirFluid();
				if(earthAir != null && earthAir != Fluids.NONE
						&& ((Boolean) mCbtAtmoHasFluid.invoke(atmo, earthAir, Double.valueOf(0.01D))).booleanValue()) {
					consumeFluid = earthAir;
				}
			}
			if(consumeFluid == null) return false;

			if(requestedMb <= 0) return true;
			int consumption = Math.max(1, requestedMb / 100);

			if(mGetBlobs != null && mBlobHasFluid != null && mBlobHasPressure != null && mBlobConsume != null) {
				Object rawBlobs = mGetBlobs.invoke(chunkAtmoProxy, world,
						Integer.valueOf(x), Integer.valueOf(y), Integer.valueOf(z));
				if(rawBlobs instanceof java.util.List<?>) {
					java.util.List<?> blobs = (java.util.List<?>) rawBlobs;
					if(!blobs.isEmpty()) {
						for(int i = 0; i < blobs.size(); i++) {
							Object blob = blobs.get(i);
							if(blob == null) continue;
							boolean blobMatch = ((Boolean) mBlobHasFluid.invoke(blob, consumeFluid, Double.valueOf(0.01D))).booleanValue();
							if(blobMatch && ((Boolean) mBlobHasPressure.invoke(blob, Double.valueOf(0.01D))).booleanValue()) {
								mBlobConsume.invoke(blob, Integer.valueOf(consumption));
								return true;
							}
						}
					}
				}
			}

			if(mFtGaseousCapture != null) {
				mFtGaseousCapture.invoke(null, world, consumeFluid, Double.valueOf((double) consumption));
			}
			return true;
		} catch(Throwable ignored) {}
		return false;
	}

	/** 航天版室外行星大气排放：仅允许气态流体注入当前维度的 {@code CBT_Atmosphere}（液态直接拒收）。 */
	public static boolean emitGasToSpaceAtmosphere(World world, FluidType type, double amountMb) {
		if(world == null || world.isRemote || !EuropaRoomAtmosphere.isAtmosphericGasFluid(type) || amountMb <= 0.0D || !isSpaceModLoaded()) {
			return false;
		}
		ensureAtmosphereReflection();
		if(mCelestialEmitGas == null) return false;
		try {
			mCelestialEmitGas.invoke(null, world, type, Double.valueOf(amountMb));
			return true;
		} catch(Throwable ignored) {
			return false;
		}
	}

	/** 直读行星全局室外 CBT_Atmosphere（直接读 CelestialBody.getTrait，绝不经过 ChunkAtmosphereManager.proxy，彻底零递归）。 */
	public static Map<String, Double> readPlanetaryOutdoorAtmosphereEntries(World world) {
		if(world == null || world.provider == null || !isSpaceModLoaded()) return null;
		ensureAtmosphereReflection();
		if(mCelestialGetTrait == null || cCbtAtmoClass == null
				|| fCbtAtmoFluids == null || fAtmoEntryFluid == null || fAtmoEntryPressure == null) {
			return null;
		}
		try {
			if(cWorldProviderOrbit != null && cWorldProviderOrbit.isInstance(world.provider)) {
				return null;
			}
			Object atmo = mCelestialGetTrait.invoke(null, world, cCbtAtmoClass);
			if(atmo == null) return null;
			Object rawList = fCbtAtmoFluids.get(atmo);
			if(!(rawList instanceof java.util.List<?>)) return null;
			java.util.List<?> entries = (java.util.List<?>) rawList;
			Map<String, Double> out = new java.util.LinkedHashMap<String, Double>();
			for(int i = 0; i < entries.size(); i++) {
				Object entry = entries.get(i);
				if(entry == null) continue;
				Object fObj = fAtmoEntryFluid.get(entry);
				Object pObj = fAtmoEntryPressure.get(entry);
				if(!(fObj instanceof FluidType) || !(pObj instanceof Number)) continue;
				double p = ((Number) pObj).doubleValue();
				if(p <= 0.0001D) continue;
				FluidType ft = (FluidType) fObj;
				String name = ft.getName();
				if(name == null || name.isEmpty()) continue;
				Double prev = out.get(name);
				out.put(name, Double.valueOf((prev != null ? prev.doubleValue() : 0.0D) + p));
			}
			return out;
		} catch(Throwable ignored) {
			return null;
		}
	}

	/** 读取航天版指定坐标处的 {@code CBT_Atmosphere} 各气体分压表（流体名 -> atm），供可调节通风口 HUD 展示。 */
	public static Map<String, Double> readSpaceAtmosphereEntries(World world, int x, int y, int z) {
		if(world == null || !isSpaceModLoaded()) return null;
		ensureAtmosphereReflection();
		if(chunkAtmoProxy == null || mGetAtmoCoords == null || fCbtAtmoFluids == null
				|| fAtmoEntryFluid == null || fAtmoEntryPressure == null) {
			return null;
		}
		try {
			Object atmo = mGetAtmoCoords.invoke(chunkAtmoProxy, world,
					Integer.valueOf(x), Integer.valueOf(y), Integer.valueOf(z));
			if(atmo == null) return null;
			Object rawList = fCbtAtmoFluids.get(atmo);
			if(!(rawList instanceof java.util.List<?>)) return null;
			java.util.List<?> entries = (java.util.List<?>) rawList;
			Map<String, Double> out = new java.util.LinkedHashMap<String, Double>();
			for(int i = 0; i < entries.size(); i++) {
				Object entry = entries.get(i);
				if(entry == null) continue;
				Object fObj = fAtmoEntryFluid.get(entry);
				Object pObj = fAtmoEntryPressure.get(entry);
				if(!(fObj instanceof FluidType) || !(pObj instanceof Number)) continue;
				double p = ((Number) pObj).doubleValue();
				if(p <= 0.0001D) continue;
				FluidType ft = (FluidType) fObj;
				String name = ft.getName();
				if(name == null || name.isEmpty()) continue;
				Double prev = out.get(name);
				out.put(name, Double.valueOf((prev != null ? prev.doubleValue() : 0.0D) + p));
			}
			return out;
		} catch(Throwable ignored) {
			return null;
		}
	}

	/**
	 * 航天版大气/空气泵互通检查：
	 * 玩家处于航天版 {@code TileEntityAirPump} 维持的可呼吸室内时返回 true，免受欧罗巴大气中毒。
	 */
	public static boolean isBreathableBySpaceMod(EntityPlayer player) {
		if(player == null || !isSpaceModLoaded()) return false;
		ensureAtmosphereReflection();
		if(chunkAtmoProxy != null && mCanBreatheLiving != null) {
			try {
				Object res = mCanBreatheLiving.invoke(chunkAtmoProxy, player);
				if(res instanceof Boolean && ((Boolean) res).booleanValue()) {
					return true;
				}
			} catch(Throwable ignored) {}
		}
		return false;
	}

	/**
	 * 航天版隐藏机制适配（每 4 tick 服务端调用）：
	 * 为航天版原生密封舱室（{@code AtmosphereBlob}，排除本附属已由 {@link EuropaCleanRoomManager} 处理的洗涤机/残留室）
	 * 提供同款室内二氧化碳气肥促生长加成（2/5/10/15 kPa -> +50%/+100%/+150%/+250%），支持任意星球与空间站且零双倍叠加。
	 */
	@SuppressWarnings("rawtypes")
	public static void tickSpaceCo2CropBoost(World world) {
		if(world == null || world.isRemote || world.provider == null || !isSpaceModLoaded()) return;
		if(world.playerEntities == null || world.playerEntities.isEmpty()) return;
		ensureAtmosphereReflection();
		if(chunkAtmoProxy == null || fWorldBlobs == null || fBlobGraph == null
				|| mBlobGetLocations == null || mProviderRootPosition == null || Fluids.CARBONDIOXIDE == null) {
			return;
		}
		try {
			Object rawAll = fWorldBlobs.get(chunkAtmoProxy);
			if(!(rawAll instanceof Map)) return;
			Object rawDim = ((Map) rawAll).get(Integer.valueOf(world.provider.dimensionId));
			if(!(rawDim instanceof Map)) return;
			Map dimBlobs = (Map) rawDim;
			if(dimBlobs.isEmpty()) return;

			String co2Key = Fluids.CARBONDIOXIDE.getName();
			boolean isEuropa = EuropaLostMode.isEuropaWorld(world);
			List<java.util.Set> processedSets = (dimBlobs.size() > 1) ? new ArrayList<java.util.Set>(4) : null;
			List players = world.playerEntities;

			for(Object entryObj : new ArrayList(dimBlobs.entrySet())) {
				Map.Entry entry = (Map.Entry) entryObj;
				Object handler = entry.getKey();
				Object blob = entry.getValue();
				if(handler == null || blob == null || isOwnAtmosphereProxy(handler)) continue;

				Object rootObj = mProviderRootPosition.invoke(handler);
				if(!(rootObj instanceof ThreeInts)) continue;
				ThreeInts root = (ThreeInts) rootObj;

				boolean nearPlayer = false;
				for(int i = 0; i < players.size(); i++) {
					Object po = players.get(i);
					if(!(po instanceof EntityPlayer)) continue;
					EntityPlayer p = (EntityPlayer) po;
					double dx = p.posX - root.x;
					double dz = p.posZ - root.z;
					if(dx * dx + dz * dz <= 16384.0D) {
						nearPlayer = true;
						break;
					}
				}
				if(!nearPlayer) continue;

				if(processedSets != null) {
					boolean alreadyCovered = false;
					for(int i = 0; i < processedSets.size(); i++) {
						if(processedSets.get(i).contains(root)) {
							alreadyCovered = true;
							break;
						}
					}
					if(alreadyCovered) continue;
				}

				Map<String, Double> atmoEntries = readSpaceAtmosphereEntries(world, root.x, root.y, root.z);
				if(atmoEntries == null || atmoEntries.isEmpty()) continue;
				Double co2Atm = atmoEntries.get(co2Key);
				if(co2Atm == null || co2Atm.doubleValue() <= 0.0D) continue;

				float co2Kpa = (float) (co2Atm.doubleValue() * EuropaRoomAtmosphere.STD_ATM_KPA);
				float bonus = EuropaRoomAtmosphere.getCo2CropGrowthBonus(co2Kpa);
				if(bonus <= 0.0F) continue;

				Object graph = fBlobGraph.get(blob);
				if(graph == null) continue;
				ThreeInts[] cells = null;
				int samples = 0;
				synchronized(graph) {
					Object rawLocs = mBlobGetLocations.invoke(blob);
					if(!(rawLocs instanceof java.util.Set)) continue;
					java.util.Set locs = (java.util.Set) rawLocs;
					int blobSize = locs.size();
					if(blobSize <= 0) continue;
					double expected = (double) blobSize * (12.0D / 4096.0D) * (double) bonus;
					samples = (int) expected;
					if(world.rand.nextDouble() < (expected - samples)) samples++;
					if(processedSets != null) {
						processedSets.add(new java.util.HashSet(locs));
					}
					if(samples <= 0) continue;
					cells = (ThreeInts[]) locs.toArray(new ThreeInts[blobSize]);
				}

				if(cells == null || cells.length == 0) continue;
				if(samples > 640) samples = 640;
				for(int s = 0; s < samples; s++) {
					ThreeInts pos = cells[world.rand.nextInt(cells.length)];
					if(pos == null || pos.y <= 0 || pos.y >= 255) continue;
					if(world instanceof WorldServer
							&& !((WorldServer) world).theChunkProviderServer.chunkExists(pos.x >> 4, pos.z >> 4)) {
						continue;
					}
					if(EuropaCleanRoomManager.getRoomAtmosphereAt(world, pos.x, pos.y, pos.z) != null) {
						continue;
					}
					Block b = world.getBlock(pos.x, pos.y, pos.z);
					if(!EuropaCleanRoomManager.isCo2BoostableCrop(b)) continue;
					try {
						b.updateTick(world, pos.x, pos.y, pos.z, world.rand);
					} catch(Throwable ignored) {}
				}
			}
		} catch(Throwable ignored) {}
	}

	/** 判断给定 IAtmosphereProvider 是否为本附属洗涤机/残留洁净室注册的同步代理（避免与航天版原生供氧设备混淆）。 */
	private static boolean isOwnAtmosphereProxy(Object handler) {
		if(handler == null) return false;
		if(!Proxy.isProxyClass(handler.getClass())) return false;
		synchronized(SCRUBBER_PROXIES) {
			for(Object p : SCRUBBER_PROXIES.values()) {
				if(p == handler) return true;
			}
		}
		synchronized(RESIDUAL_PROXIES) {
			for(Map<Long, Object> dimMap : RESIDUAL_PROXIES.values()) {
				if(dimMap == null) continue;
				for(Object p : dimMap.values()) {
					if(p == handler) return true;
				}
			}
		}
		return false;
	}

	/**
	 * 检查玩家当前位置是否正由 HBM Space 航天版原生供氧系统（例如 {@code TileEntityAirPump}，排除本附属洗涤机代理）
	 * 提供可呼吸大气（O2 &gt;= 0.09 bar 或 EARTHAIR &gt;= 0.21 bar）。
	 */
	public static boolean isBreathableByNativeSpaceMod(EntityPlayer player) {
		if(player == null || player.worldObj == null || !isSpaceModLoaded()) return false;
		ensureAtmosphereReflection();
		if(chunkAtmoProxy == null || mGetBlobs == null || fBlobHandler == null
				|| mProviderFluidType == null || mProviderFluidPressure == null) {
			return false;
		}
		int px = MathHelper.floor_double(player.posX);
		int py = MathHelper.floor_double(player.posY + player.getEyeHeight());
		int pz = MathHelper.floor_double(player.posZ);
		try {
			Object rawList = mGetBlobs.invoke(chunkAtmoProxy, player.worldObj,
					Integer.valueOf(px), Integer.valueOf(py), Integer.valueOf(pz));
			if(!(rawList instanceof java.util.List<?>)) return false;
			java.util.List<?> blobs = (java.util.List<?>) rawList;
			if(blobs.isEmpty()) return false;
			FluidType earthAir = getSpaceEarthAirFluid();
			double oxyPressure = 0.0D;
			double earthAirPressure = 0.0D;
			for(int i = 0; i < blobs.size(); i++) {
				Object blob = blobs.get(i);
				if(blob == null) continue;
				Object handler = fBlobHandler.get(blob);
				if(handler == null || isOwnAtmosphereProxy(handler)) continue;
				Object ftObj = mProviderFluidType.invoke(handler);
				Object prObj = mProviderFluidPressure.invoke(handler);
				if(!(ftObj instanceof FluidType) || !(prObj instanceof Number)) continue;
				double p = ((Number) prObj).doubleValue();
				if(p <= 0.0D) continue;
				FluidType ft = (FluidType) ftObj;
				if(ft == Fluids.OXYGEN) {
					oxyPressure += p;
				} else if(ft == earthAir || ft == Fluids.AIR) {
					earthAirPressure += p;
				}
			}
			return oxyPressure >= 0.09D || earthAirPressure >= 0.21D;
		} catch(Throwable ignored) {
			return false;
		}
	}

	/** 航天版指定坐标空气可呼吸检查（用于判定植物是否在航天版原生空气泵洁净室内）。 */
	public static boolean isBreathableBySpaceModAt(World world, int x, int y, int z) {
		if(world == null || !isSpaceModLoaded()) return false;
		ensureAtmosphereReflection();
		if(chunkAtmoProxy != null && mGetAtmoCoords != null && mCanBreatheAtmo != null) {
			try {
				Object atmo = mGetAtmoCoords.invoke(chunkAtmoProxy, world, Integer.valueOf(x), Integer.valueOf(y), Integer.valueOf(z));
				if(atmo != null) {
					Object res = mCanBreatheAtmo.invoke(chunkAtmoProxy, atmo);
					if(res instanceof Boolean && ((Boolean) res).booleanValue()) {
						return true;
					}
				}
			} catch(Throwable ignored) {}
		}
		return false;
	}

	/**
	 * 兼容保留桩：已由 {@code EuropaChunkAtmosphereProxy} 直接覆写 {@code getAtmosphere/hasAtmosphere/canBreathe/willCorrode}，
	 * 不再向航天版注册受限半径的假 {@code AtmosphereBlob}，彻底避免拆室内隔墙误触发 {@code EntityDepress} 爆炸并省去冗余 BFS。
	 */
	public static void registerScrubberAtmosphere(TileEntityPositiveAirScrubber scrubber) {
		// no-op
	}

	/**
	 * 航天版低温蒸馏塔 ({@code CryoRecipes}) 配方注册（支持配方重载自动重注；航天版落日七号存档自动屏蔽）：
	 * 1000 mB Eeloo大气 → 450 mB 四氟化硅 + 250 mB 氯气 + 200 mB 二氧化硫 + 100 mB 液氧
	 * （CryoRecipes 内部以 100 mB 为基准单位，NEI 自动 ×10 显示为 1000 mB）。
	 */
	@SuppressWarnings({ "unchecked", "rawtypes" })
	public static void registerEelooCryoRecipe() {
		if(!isSpaceModLoaded() || !EuropaSaveRecipeController.isContentActive()) return;
		FluidType eelooAir = (ModFluids.EELOO_AIR != null) ? ModFluids.EELOO_AIR.type : null;
		FluidType sif4 = (ModFluids.SILICON_TETRAFLUORIDE != null) ? ModFluids.SILICON_TETRAFLUORIDE.type : null;
		FluidType so2 = (ModFluids.SULFUR_DIOXIDE != null) ? ModFluids.SULFUR_DIOXIDE.type : null;
		if(eelooAir == null || eelooAir == Fluids.NONE || sif4 == null || sif4 == Fluids.NONE
				|| so2 == null || so2 == Fluids.NONE || Fluids.CHLORINE == null || Fluids.OXYGEN == null) {
			return;
		}
		try {
			Class<?> cCryo = Class.forName("com.hbm.inventory.recipes.CryoRecipes");
			Field fRecipes = cCryo.getDeclaredField("recipes");
			fRecipes.setAccessible(true);
			Map map = (Map) fRecipes.get(null);
			if(map != null) {
				map.put(eelooAir, new Tuple.Quartet<FluidStack, FluidStack, FluidStack, FluidStack>(
						new FluidStack(sif4, 45),
						new FluidStack(Fluids.CHLORINE, 25),
						new FluidStack(so2, 20),
						new FluidStack(Fluids.OXYGEN, 10)));
			}
		} catch(Throwable t) {
			MakeNTMGreatAgain.LOG.warn("[EuropaSpaceCompat] Failed to register Eeloo CryoRecipes entry: " + t.getMessage());
		}
	}

	/** 进入航天版落日七号存档时卸载低温蒸馏塔的 Eeloo大气配方，退出存档时自动随 Tier 2 恢复。 */
	@SuppressWarnings("rawtypes")
	public static void unregisterEelooCryoRecipe() {
		if(!isSpaceModLoaded()) return;
		FluidType eelooAir = (ModFluids.EELOO_AIR != null) ? ModFluids.EELOO_AIR.type : null;
		if(eelooAir == null || eelooAir == Fluids.NONE) return;
		try {
			Class<?> cCryo = Class.forName("com.hbm.inventory.recipes.CryoRecipes");
			Field fRecipes = cCryo.getDeclaredField("recipes");
			fRecipes.setAccessible(true);
			Map map = (Map) fRecipes.get(null);
			if(map != null) {
				map.remove(eelooAir);
			}
		} catch(Throwable ignored) {}
	}

	/** 洗涤机停机、漏气或卸载时同步从航天版 {@code ChunkAtmosphereManager} 注销。 */
	public static void unregisterScrubberAtmosphere(TileEntityPositiveAirScrubber scrubber) {
		if(scrubber == null || !isSpaceModLoaded()) return;
		Object proxy;
		synchronized(SCRUBBER_PROXIES) {
			proxy = SCRUBBER_PROXIES.remove(scrubber);
		}
		if(proxy == null || chunkAtmoProxy == null || mUnregisterAtmosphere == null) return;
		try {
			mUnregisterAtmosphere.invoke(chunkAtmoProxy, proxy);
		} catch(Throwable ignored) {}
	}

	/** 航天版下，为「已拆洗涤机但仍保持严密气密的洁净室」维持 IAtmosphereProvider（默认半径 12 格）。 */
	public static void registerResidualAtmosphere(World world, long zoneKey, int rootX, int rootY, int rootZ) {
		registerResidualAtmosphere(world, zoneKey, rootX, rootY, rootZ, 12);
	}

	/** 兼容保留桩：已由 {@code EuropaChunkAtmosphereProxy} 统一接管，不再注册受限半径的假 {@code AtmosphereBlob}。 */
	public static void registerResidualAtmosphere(World world, long zoneKey, final int rootX, final int rootY, final int rootZ, int maxBlobRadius) {
		// no-op
	}

	/** 当无洗涤机密闭室发生漏气或被新洗涤机接管时，注销其残留大气代理。 */
	public static void unregisterResidualAtmosphere(World world, long zoneKey) {
		if(world == null || world.provider == null || !isSpaceModLoaded()) return;
		Object proxy = null;
		synchronized(RESIDUAL_PROXIES) {
			Map<Long, Object> dimMap = RESIDUAL_PROXIES.get(Integer.valueOf(world.provider.dimensionId));
			if(dimMap != null) {
				proxy = dimMap.remove(Long.valueOf(zoneKey));
			}
		}
		if(proxy != null && chunkAtmoProxy != null && mUnregisterAtmosphere != null) {
			try {
				mUnregisterAtmosphere.invoke(chunkAtmoProxy, proxy);
			} catch(Throwable ignored) {}
		}
	}

	/** 维度卸载时从航天版 ChunkAtmosphereManager 彻底注销并清空该维度的洗涤机与残留大气代理，防止孤儿 AtmosphereBlob 泄漏。 */
	public static void clearResidualAtmospheres(int dim) {
		List<Object> toUnregister = new ArrayList<Object>();
		synchronized(RESIDUAL_PROXIES) {
			Map<Long, Object> removed = RESIDUAL_PROXIES.remove(Integer.valueOf(dim));
			if(removed != null) {
				toUnregister.addAll(removed.values());
			}
		}
		synchronized(SCRUBBER_PROXIES) {
			Iterator<Map.Entry<TileEntityPositiveAirScrubber, Object>> it = SCRUBBER_PROXIES.entrySet().iterator();
			while(it.hasNext()) {
				Map.Entry<TileEntityPositiveAirScrubber, Object> entry = it.next();
				TileEntityPositiveAirScrubber sc = entry.getKey();
				World w = sc != null ? sc.getWorldObj() : null;
				if(sc == null || sc.isInvalid() || w == null || w.provider == null || w.provider.dimensionId == dim) {
					if(entry.getValue() != null) {
						toUnregister.add(entry.getValue());
					}
					it.remove();
				}
			}
		}
		if(!toUnregister.isEmpty() && chunkAtmoProxy != null && mUnregisterAtmosphere != null) {
			for(int i = 0; i < toUnregister.size(); i++) {
				try {
					mUnregisterAtmosphere.invoke(chunkAtmoProxy, toUnregister.get(i));
				} catch(Throwable ignored) {}
			}
		}
	}

	/** 停服时注销并清空所有维度的航天版大气代理缓存。 */
	public static void clearAllAtmosphereProxies() {
		MANAGED_INDOOR_ATMOS.clear();
		PlanetAtmosphereProfile.clearAll();
		List<Object> toUnregister = new ArrayList<Object>();
		synchronized(RESIDUAL_PROXIES) {
			for(Map<Long, Object> dimMap : RESIDUAL_PROXIES.values()) {
				if(dimMap != null) toUnregister.addAll(dimMap.values());
			}
			RESIDUAL_PROXIES.clear();
		}
		synchronized(SCRUBBER_PROXIES) {
			toUnregister.addAll(SCRUBBER_PROXIES.values());
			SCRUBBER_PROXIES.clear();
		}
		if(!toUnregister.isEmpty() && chunkAtmoProxy != null && mUnregisterAtmosphere != null) {
			for(int i = 0; i < toUnregister.size(); i++) {
				try {
					mUnregisterAtmosphere.invoke(chunkAtmoProxy, toUnregister.get(i));
				} catch(Throwable ignored) {}
			}
		}
	}

	/**
	 * 航天版（NTM:Space）隔热宇航服兼容检测：零硬依赖，仅在航天版已加载时识别玩家是否穿戴完整隔热宇航服或热控护甲。
	 */
	public static boolean hasSpaceThermalProtection(EntityPlayer player) {
		if(player == null || !isSpaceModLoaded()) return false;
		int sealedPieces = 0;
		for(int i = 0; i < 4; i++) {
			net.minecraft.item.ItemStack st = player.getCurrentArmor(i);
			if(st == null || st.getItem() == null) return false;
			String uname = st.getItem().getUnlocalizedName();
			if(uname != null) {
				String low = uname.toLowerCase(java.util.Locale.US);
				if(low.contains("thermal") || low.contains("space") || low.contains("eva")
						|| low.contains("asbestos") || low.contains("hev") || low.contains("rpa")
						|| low.contains("fau") || low.contains("dns")) {
					sealedPieces++;
				}
			}
		}
		return sealedPieces >= 4;
	}

	/**
	 * 航天版（NTM:Space）舱内散热器/空调/冷却机兼容识别：若玩家在落日七号气密室内摆放了航天版散热或空调设备，自动贡献主动制冷量 (°C)。
	 * 严格排除本附属自家冷却塔/制冷机（防双倍叠算）以及无电 RBMK 冷却块（防被动白嫖降温）。
	 */
	public static float evaluateSpaceCoolerTileC(net.minecraft.tileentity.TileEntity te) {
		if(te == null || te.isInvalid() || !isSpaceModLoaded()) return 0.0F;
		String fullName = te.getClass().getName();
		if(fullName == null || fullName.startsWith("com.makentmgreatagain.")) return 0.0F;
		String cls = te.getClass().getSimpleName();
		if(cls == null) return 0.0F;
		String low = cls.toLowerCase(java.util.Locale.US);
		if(low.contains("rbmk")) return 0.0F;
		if(low.contains("airconditioner") || low.contains("cooler") || low.contains("radiator")) {
			boolean verifiedActive = false;
			try {
				Field fOn = te.getClass().getField("isOn");
				if(fOn.getType() == boolean.class) {
					if(!fOn.getBoolean(te)) return 0.0F;
					verifiedActive = true;
				}
			} catch(Throwable ignored) {}
			try {
				Field fPow = te.getClass().getField("power");
				if(fPow.getType() == long.class) {
					if(fPow.getLong(te) <= 0L) return 0.0F;
					verifiedActive = true;
				} else if(fPow.getType() == int.class) {
					if(fPow.getInt(te) <= 0) return 0.0F;
					verifiedActive = true;
				}
			} catch(Throwable ignored) {}
			return verifiedActive ? 24.0F : 0.0F;
		}
		return 0.0F;
	}
}
