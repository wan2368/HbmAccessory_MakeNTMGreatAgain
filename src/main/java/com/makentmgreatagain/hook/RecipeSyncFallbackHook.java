package com.makentmgreatagain.hook;

import java.io.File;
import java.util.Collection;

import com.hbm.config.GeneralConfig;
import com.hbm.inventory.recipes.loader.SerializableRecipe;
import com.makentmgreatagain.MakeNTMGreatAgain;
import com.makentmgreatagain.config.GlobalConfig;
import com.makentmgreatagain.europa.EuropaSaveRecipeController;
import com.makentmgreatagain.forgesword.ForgeSwordRecipes;
import com.makentmgreatagain.herosword.HeroSwordRecipes;
import com.makentmgreatagain.init.HBMCompat;
import com.makentmgreatagain.init.ModRecipes;
import com.makentmgreatagain.recipes.AnvilAssemblyTemplates;
import com.makentmgreatagain.recipes.LargeCentrifugeRecipes;
import com.makentmgreatagain.recipes.LargeChemicalFactoryRecipes;
import com.makentmgreatagain.recipes.RecipeLedger;
import com.makentmgreatagain.recipes.StoneBrickRecipeCompat;

/**
 * 供 {@code SerializableRecipeTransformer} 注入的桥接类：
 * <ol>
 *   <li>在 {@code FMLLoadCompleteEvent} 武装完毕后，每次 HBM 完成 {@code SerializableRecipe.initialize()}
 *       （含联机 {@code SerializableRecipePacket} 同步、断线 {@code clearReceivedRecipes()} 与 {@code /ntmreload}），
 *       自动以幂等方式补回附属的兜底配方、欧罗巴分层动态配方、禁用名单、大型机派生缓存与 NEI 快照。</li>
 *   <li>在客户端连接远端服务器期间，屏蔽客户端本地的 {@code config/hbmRecipes/*.json}，
 *       并在内存中应用服务端下发的 {@link GlobalConfig}、{@link GeneralConfig} 配方开关与
 *       {@link RecipeLedger} 规则；断开服务器时无损还原本地配置与配方。</li>
 * </ol>
 */
public final class RecipeSyncFallbackHook {

	private static volatile boolean armed = false;
	private static volatile boolean remoteAuthorityActive = false;
	private static boolean localSnapshotSaved = false;
	private static final ThreadLocal<Boolean> IN_HOOK = new ThreadLocal<Boolean>();

	// 客户端本地原始配置快照（断开远端服务器时还原）
	private static boolean savedLongProcessMode;
	private static boolean savedSunsetTestMode;
	private static int savedSunsetTestBaseY;
	private static double savedHotGasKappa;
	private static double savedHotGasRatedKPa;
	private static double savedHotGasCutoffKPa;
	private static double savedHotGasZetaHx;
	private static boolean savedEnable528;
	private static boolean savedEnable528Pressurized;
	private static boolean savedEnableExpensive;
	private static boolean savedEnableLBSM;
	private static boolean savedEnableLBSMUnlockAnvil;
	private static int savedLbsmSubFlags;

	private RecipeSyncFallbackHook() {}

	/** 在 {@code FMLLoadCompleteEvent} 中调用，避免干扰启动早期 HBM 建表顺序与 {@code RecipeLedger} 对账。 */
	public static void arm() {
		armed = true;
	}

	/** 当前客户端是否正处于远端服务器权威模式（强制跟随服务端配方与配置）。 */
	public static boolean isRemoteAuthorityActive() {
		return remoteAuthorityActive;
	}

	/**
	 * 供 {@code SerializableRecipeTransformer} 替换 {@code SerializableRecipe.initialize()} 中的
	 * {@code recFile.isFile()}：联机期间一律忽略客户端本地 {@code config/hbmRecipes/*.json}，
	 * 仅接受服务端同步包（{@code recipeSyncHandlers}）或服务端同款默认配方。
	 */
	public static boolean allowLocalRecipeFile(File file) {
		if(remoteAuthorityActive) return false;
		return file != null && file.isFile();
	}

	/**
	 * 计算 {@code AnvilRecipes.constructionRecipes} 的有序结构校验哈希（使用物品注册名而非易变数字 ID），
	 * 供联机校验客户端与服务端铁砧配方下标是否逐条严格一致。
	 */
	public static int computeAnvilConstructionHash() {
		java.util.List<com.hbm.inventory.recipes.anvil.AnvilRecipes.AnvilConstructionRecipe> list =
				com.hbm.inventory.recipes.anvil.AnvilRecipes.getConstruction();
		if(list == null) return 0;
		int h = 1;
		for(int i = 0; i < list.size(); i++) {
			com.hbm.inventory.recipes.anvil.AnvilRecipes.AnvilConstructionRecipe r = list.get(i);
			if(r == null) {
				h = 31 * h;
				continue;
			}
			int rh = r.tierLower * 31 + r.tierUpper;
			int inSize = r.input != null ? r.input.size() : 0;
			int outSize = r.output != null ? r.output.size() : 0;
			rh = 31 * rh + inSize;
			rh = 31 * rh + outSize;
			if(inSize > 0 && r.input.get(0) != null) {
				com.hbm.inventory.RecipesCommon.AStack in0 = r.input.get(0);
				rh = 31 * rh + in0.stacksize;
				if(in0 instanceof com.hbm.inventory.RecipesCommon.ComparableStack) {
					com.hbm.inventory.RecipesCommon.ComparableStack cs = (com.hbm.inventory.RecipesCommon.ComparableStack) in0;
					String name = cs.item != null ? net.minecraft.item.Item.itemRegistry.getNameForObject(cs.item) : "";
					rh = 31 * rh + (name != null ? name.hashCode() : 0);
					rh = 31 * rh + cs.meta;
				} else if(in0 instanceof com.hbm.inventory.RecipesCommon.OreDictStack) {
					String od = ((com.hbm.inventory.RecipesCommon.OreDictStack) in0).name;
					rh = 31 * rh + (od != null ? od.hashCode() : 0);
				}
			}
			if(outSize > 0 && r.output.get(0) != null && r.output.get(0).stack != null) {
				net.minecraft.item.ItemStack os = r.output.get(0).stack;
				String outName = os.getItem() != null ? net.minecraft.item.Item.itemRegistry.getNameForObject(os.getItem()) : "";
				rh = 31 * rh + (outName != null ? outName.hashCode() : 0);
				rh = 31 * rh + os.getItemDamage();
				rh = 31 * rh + os.stackSize;
			}
			h = 31 * h + rh;
		}
		return h;
	}

	/** 应用远端服务器下发的权威配置与配方规则，并立即按服务端权威重建客户端配方表。 */
	public static synchronized void applyRemoteAuthority(
			boolean longProcessMode,
			boolean sunsetTestMode,
			int sunsetTestBaseY,
			double hotGasKappa,
			double hotGasRatedKPa,
			double hotGasCutoffKPa,
			double hotGasZetaHx,
			boolean enable528,
			boolean enable528Pressurized,
			boolean enableExpensive,
			boolean enableLBSM,
			boolean enableLBSMUnlockAnvil,
			int lbsmSubFlags,
			boolean saveEuropa,
			boolean saveCorebound,
			int serverAnvilCount,
			int serverAnvilHash,
			boolean ledgerForceUpgrade,
			Collection<String> ledgerDisabled) {

		if(!localSnapshotSaved) {
			savedLongProcessMode = GlobalConfig.longProcessMode;
			savedSunsetTestMode = GlobalConfig.structureSunsetSixTestMode;
			savedSunsetTestBaseY = GlobalConfig.structureSunsetSixTestBaseY;
			savedHotGasKappa = GlobalConfig.hotGasResistanceKappa;
			savedHotGasRatedKPa = GlobalConfig.hotGasTurbineRatedBackpressureKPa;
			savedHotGasCutoffKPa = GlobalConfig.hotGasTurbineCutoffBackpressureKPa;
			savedHotGasZetaHx = GlobalConfig.hotGasHrsgZetaHx;
			savedEnable528 = GeneralConfig.enable528;
			savedEnable528Pressurized = GeneralConfig.enable528PressurizedRecipes;
			savedEnableExpensive = GeneralConfig.enableExpensiveMode;
			savedEnableLBSM = GeneralConfig.enableLBSM;
			savedEnableLBSMUnlockAnvil = GeneralConfig.enableLBSMUnlockAnvil;
			savedLbsmSubFlags = com.makentmgreatagain.packet.ServerAuthoritySyncPacket.packLbsmSubFlags();
			localSnapshotSaved = true;
		}

		GlobalConfig.longProcessMode = longProcessMode;
		GlobalConfig.structureSunsetSixTestMode = sunsetTestMode;
		GlobalConfig.structureSunsetSixTestBaseY = sunsetTestBaseY;
		GlobalConfig.hotGasResistanceKappa = hotGasKappa;
		GlobalConfig.hotGasTurbineRatedBackpressureKPa = hotGasRatedKPa;
		GlobalConfig.hotGasTurbineCutoffBackpressureKPa = hotGasCutoffKPa;
		GlobalConfig.hotGasHrsgZetaHx = hotGasZetaHx;

		GeneralConfig.enable528 = enable528;
		GeneralConfig.enable528PressurizedRecipes = enable528Pressurized;
		GeneralConfig.enableExpensiveMode = enableExpensive;
		GeneralConfig.enableLBSM = enableLBSM;
		com.makentmgreatagain.packet.ServerAuthoritySyncPacket.applyLbsmSubFlags(lbsmSubFlags);
		GeneralConfig.enableLBSMUnlockAnvil = enableLBSMUnlockAnvil;
		// 硬约束：只要长流程或 528 开启，强制关闭原版 LBSM 及其全部子开关
		GlobalConfig.enforceLongProcessDisablesLBSM();

		RecipeLedger.get().setRemoteOverride(ledgerForceUpgrade, ledgerDisabled);
		remoteAuthorityActive = true;

		MakeNTMGreatAgain.LOG.info("[ServerAuthority] 已切换为服务器权威配置与配方模式"
				+ "（528=" + GeneralConfig.enable528 + ", expensive=" + GeneralConfig.enableExpensiveMode
				+ ", lbsm=" + GeneralConfig.enableLBSM + "/" + GeneralConfig.enableLBSMUnlockAnvil
				+ ", longProcess=" + GlobalConfig.longProcessMode
				+ ", europa=" + saveEuropa + ", corebound=" + saveCorebound
				+ ", disabled=" + (ledgerDisabled == null ? 0 : ledgerDisabled.size()) + "）。");

		try {
			// 在整表重建前先原子同步欧罗巴与落日七号激活状态及工作台/熔炉层，避免先改 HBM 表再整表重建导致顺序错位或二次刷新
			EuropaSaveRecipeController.prepareActiveForRebuild(saveEuropa);
			com.makentmgreatagain.corebound.CoreboundSaveRecipeController.prepareActiveForRebuild(saveCorebound);
			SerializableRecipe.initialize();
			int clientAnvilCount = com.hbm.inventory.recipes.anvil.AnvilRecipes.getConstruction() != null
					? com.hbm.inventory.recipes.anvil.AnvilRecipes.getConstruction().size() : -1;
			int clientAnvilHash = computeAnvilConstructionHash();
			if(serverAnvilCount >= 0 && (clientAnvilCount != serverAnvilCount || clientAnvilHash != serverAnvilHash)) {
				MakeNTMGreatAgain.LOG.warn("[ServerAuthority] 警告：客户端与服务端铁砧配方表不一致！"
						+ "server=(count=" + serverAnvilCount + ", hash=" + Integer.toHexString(serverAnvilHash) + "), "
						+ "client=(count=" + clientAnvilCount + ", hash=" + Integer.toHexString(clientAnvilHash) + ")"
						+ "（可能存在双端模组列表或 hbmAnvil.json 差异）");
			} else if(serverAnvilCount >= 0) {
				MakeNTMGreatAgain.LOG.info("[ServerAuthority] 铁砧配方索引数量与顺序校验完全一致（count="
						+ clientAnvilCount + ", hash=" + Integer.toHexString(clientAnvilHash) + "）。");
			}
		} catch(Throwable t) {
			MakeNTMGreatAgain.LOG.warn("[ServerAuthority] 按服务器权威重建客户端配方表失败: " + t, t);
		}
	}

	/** 断开远端服务器时还原客户端本地配置快照与 {@code recipe_ledger.json} 规则，并重新加载本地配方。 */
	public static synchronized void clearRemoteAuthority() {
		boolean wasActive = remoteAuthorityActive;
		remoteAuthorityActive = false;
		RecipeLedger.get().clearRemoteOverride();

		if(localSnapshotSaved) {
			GlobalConfig.longProcessMode = savedLongProcessMode;
			GlobalConfig.structureSunsetSixTestMode = savedSunsetTestMode;
			GlobalConfig.structureSunsetSixTestBaseY = savedSunsetTestBaseY;
			GlobalConfig.hotGasResistanceKappa = savedHotGasKappa;
			GlobalConfig.hotGasTurbineRatedBackpressureKPa = savedHotGasRatedKPa;
			GlobalConfig.hotGasTurbineCutoffBackpressureKPa = savedHotGasCutoffKPa;
			GlobalConfig.hotGasHrsgZetaHx = savedHotGasZetaHx;
			GeneralConfig.enable528 = savedEnable528;
			GeneralConfig.enable528PressurizedRecipes = savedEnable528Pressurized;
			GeneralConfig.enableExpensiveMode = savedEnableExpensive;
			GeneralConfig.enableLBSM = savedEnableLBSM;
			com.makentmgreatagain.packet.ServerAuthoritySyncPacket.applyLbsmSubFlags(savedLbsmSubFlags);
			GeneralConfig.enableLBSMUnlockAnvil = savedEnableLBSMUnlockAnvil;
			GlobalConfig.enforceLongProcessDisablesLBSM();
			localSnapshotSaved = false;
		}

		if(wasActive) {
			MakeNTMGreatAgain.LOG.info("[ServerAuthority] 已断开服务器，还原客户端本地配置与配方。");
			try {
				EuropaSaveRecipeController.prepareActiveForRebuild(false);
				com.makentmgreatagain.corebound.CoreboundSaveRecipeController.prepareActiveForRebuild(false);
				SerializableRecipe.initialize();
			} catch(Throwable t) {
				MakeNTMGreatAgain.LOG.warn("[ServerAuthority] 断线后还原客户端本地配方表失败: " + t, t);
			}
		}
	}

	public static void afterInitialize() {
		if(!armed) return;
		if(Boolean.TRUE.equals(IN_HOOK.get())) return;
		IN_HOOK.set(Boolean.TRUE);
		try {
			GlobalConfig.enforceLongProcessDisablesLBSM();
			// 严格固定铁砧构造表尾部顺序：[HBM 基础] → [ForgeSword 16 锻模] → [MNGAMetals 16 板/线/壳/管] → [Corebound 16 落日七号]，
			// 确保无论默认加载、自定义 hbmAnvil.json、联机同步还是 /ntmreload，双端 AnvilCraftPacket 下标 100% 一致。
			runStep("MNGAMetals.stripAutogenAnvilPlateRecipes", new Runnable() {
				@Override public void run() { com.makentmgreatagain.init.MNGAMetals.stripAutogenAnvilPlateRecipes(); }
			});
			runStep("ForgeSwordRecipes.anvil", new Runnable() {
				@Override public void run() { ForgeSwordRecipes.registerAnvilRecipes(); }
			});
			runStep("ModRecipes.injectAllFallback", new Runnable() {
				@Override public void run() { ModRecipes.injectAllFallback(); }
			});
			runStep("HeroSwordRecipes.fallback", new Runnable() {
				@Override public void run() { HeroSwordRecipes.registerAllMachineRecipesFallback(); }
			});
			runStep("StoneBrickRecipeCompat.anvil", new Runnable() {
				@Override public void run() { StoneBrickRecipeCompat.patchAnvilRecipes(); }
			});
			runStep("StoneBrickRecipeCompat.generic", new Runnable() {
				@Override public void run() { StoneBrickRecipeCompat.patchAllGenericRecipes(); }
			});
			runStep("HBMCompat.spaceZinc", new Runnable() {
				@Override public void run() { HBMCompat.patchSpaceZincRecipesPostInit(); }
			});
			runStep("EuropaSaveRecipeController.reapply", new Runnable() {
				@Override public void run() { EuropaSaveRecipeController.reapplyAfterFullInitialize(); }
			});
			runStep("CoreboundSaveRecipeController.reapply", new Runnable() {
				@Override public void run() {
					com.makentmgreatagain.corebound.CoreboundSaveRecipeController.reapplyAfterFullInitialize();
				}
			});
			// 必须在 Corebound 增删铁砧配方落定之后重建装配机铁砧模板池与锻造模板，确保双端模板内容哈希与锻造列表 100% 一致
			runStep("AnvilAssemblyTemplates.register", new Runnable() {
				@Override public void run() { AnvilAssemblyTemplates.register(); }
			});
			runStep("RecipeLedger.applyDisabledOnly", new Runnable() {
				@Override public void run() { RecipeLedger.get().applyDisabledOnly(); }
			});
			runStep("LargeChemicalFactoryRecipes.rebuild", new Runnable() {
				@Override public void run() {
					LargeChemicalFactoryRecipes.invalidate();
					LargeChemicalFactoryRecipes.get();
				}
			});
			runStep("LargeCentrifugeRecipes.invalidate", new Runnable() {
				@Override public void run() { LargeCentrifugeRecipes.invalidateVanillaCache(); }
			});
			runStep("NEIRecipeRefresher.refreshAll", new Runnable() {
				@Override public void run() {
					if(MakeNTMGreatAgain.proxy != null) {
						MakeNTMGreatAgain.proxy.refreshNEIRecipes();
					}
				}
			});
		} finally {
			IN_HOOK.remove();
		}
	}

	private static void runStep(String label, Runnable task) {
		try {
			task.run();
		} catch(Throwable t) {
			MakeNTMGreatAgain.LOG.warn("[RecipeSyncFallback] " + label + " 补注失败: " + t, t);
		}
	}
}
