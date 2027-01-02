package com.makentmgreatagain.config;

import java.io.File;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import com.hbm.config.GeneralConfig;

import net.minecraftforge.common.config.Configuration;

/**
 * 全局玩法配置，文件在 config/MNGA/global.cfg（首次启动自动生成）。
 *
 * <p>放「跨系统」的玩法开关：不属于世界生成（worldgen.cfg）也不属于某个机器的
 * 全局性选项。以后新增全局开关一律进这里，不要再往 worldgen.cfg 里塞 gameplay
 * 分类。</p>
 *
 * <p>longProcessMode 旧版本曾寄居在 worldgen.cfg 的 {@code gameplay} 分类，
 * 现已迁到本文件；worldgen.cfg 里的残留键不会被读取（无害），
 * 想开长流程模式请在本文件里设置。</p>
 */
public final class GlobalConfig {

    private static final Logger LOG = LogManager.getLogger("MNGA-Global");

    private static final String CAT_GAMEPLAY = "gameplay";
    private static final String CAT_UPDATE = "update";
    private static final String CAT_DEBUG = "debug";
    private static final String CAT_HOT_GAS = "hot_gas_network";
    private static final String CAT_PERFORMANCE = "performance";

    /** 默认值唯一出处。改默认值时注意同步字段初始值（同一个常量，不会脱节）。 */
    public static final boolean DEF_LONG_PROCESS_MODE = false;
    /** 默认值唯一出处。 */
    public static final boolean DEF_PRESERVE_CONFIG_ON_UPDATE = false;
    /** 日落六号测试模式默认值。 */
    public static final boolean DEF_SUNSET_SIX_TEST_MODE = false;
    /** 日落六号测试模式底座高度默认值。 */
    public static final int DEF_SUNSET_SIX_TEST_BASE_Y = 2;

    /** 热气管网全局阻力倍率 κ 默认值（无量纲，可调 0.25~4.00）。 */
    public static final double DEF_HOT_GAS_RESISTANCE_KAPPA = 1.00D;
    /** 工业燃气轮机满流量标定背压上限（kPa 表压，低于等于 10.0 kPa 保持满供气，超过后线性降流）。 */
    public static final double DEF_HOT_GAS_GT_RATED_BACKPRESSURE_KPA = 10.0D;
    /** 工业燃气轮机截止背压（kPa 表压，高于等于 15.0 kPa 停止向管网供气）。 */
    public static final double DEF_HOT_GAS_GT_CUTOFF_BACKPRESSURE_KPA = 15.0D;
    /** 余热锅炉换热段局部阻力系数 ζ_HX（以热端入口密度与 20.25 m² 截面积为参考）。 */
    public static final double DEF_HOT_GAS_HRSG_ZETA_HX = 2.11D;

    /**
     * 长流程模式。
     * 开启后所有维度不再自然生成基岩矿石（浮冰基岩矿除外）；默认关。
     */
    public static boolean longProcessMode = DEF_LONG_PROCESS_MODE;

    /**
     * 配置保护开关（世界生成配置 worldgen.cfg 专用）。
     */
    public static boolean preserveConfigOnUpdate = DEF_PRESERVE_CONFIG_ON_UPDATE;

    /** 日落六号测试模式：固定刷在 (0,0) 并跳过岩浆深度校验。 */
    public static boolean structureSunsetSixTestMode = DEF_SUNSET_SIX_TEST_MODE;
    /** 日落六号测试模式底座高度。 */
    public static int structureSunsetSixTestBaseY = DEF_SUNSET_SIX_TEST_BASE_Y;

    /** 热气管网全局阻力倍率 κ（0.25 ~ 4.00，默认 1.00）。 */
    public static double hotGasResistanceKappa = DEF_HOT_GAS_RESISTANCE_KAPPA;
    /** 工业燃气轮机开始限流的出口表压（kPa，默认 3.0）。 */
    public static double hotGasTurbineRatedBackpressureKPa = DEF_HOT_GAS_GT_RATED_BACKPRESSURE_KPA;
    /** 工业燃气轮机截止供气的出口表压（kPa，默认 6.0）。 */
    public static double hotGasTurbineCutoffBackpressureKPa = DEF_HOT_GAS_GT_CUTOFF_BACKPRESSURE_KPA;
    /** 余热锅炉换热段局部阻力系数 ζ_HX（默认 2.11）。 */
    public static double hotGasHrsgZetaHx = DEF_HOT_GAS_HRSG_ZETA_HX;

    /** 网络性能优化：单刻逐玩家 BufPacket 合包压缩 + 坐标错峰心跳 + 航天版 Stardar 定向分流（零玩法/动画变化，默认开）。 */
    public static boolean enableBufPacketBatching = true;
    /** 全局同步优化：ExtPropPacket / PermaSyncPacket 智能去重 + 航天版轨道站静止停刷（零玩法变化，默认开）。 */
    public static boolean enablePermaAndExtPropDedup = true;
    /** 服务端 CPU/TPS 优化：护甲插件/矿辞危害缓存、区块辐射卸块泄漏修复、强加载去抖、航天版 AdjacencyGraph/实体扫图修复（零玩法变化，默认开）。 */
    public static boolean enableServerCpuOptimizations = true;

    private static Configuration config;

    private GlobalConfig() {
    }

    /** 在 preInit 调用，与 ModConfig.init 同目录（config/MNGA/）。 */
    public static void init(File configDir) {

        File dir = new File(configDir, "MNGA");
        if(!dir.exists() && !dir.mkdirs()) {
            dir = configDir; // 极端情况下退化为 config 根目录
        }

        File file = new File(dir, "global.cfg");

        config = new Configuration(file);
        config.load();

        longProcessMode = config.getBoolean("longProcessMode", CAT_GAMEPLAY, DEF_LONG_PROCESS_MODE,
                "长流程模式。默认 false（关）。\n"
                + "开启后生效以下工程闭环规则：\n"
                + "1) 全维度禁止自然生成基岩矿石（航天版浮冰基岩矿豁免，仅对新区块生效）；\n"
                + "2) 全系蒸汽（低压/蒸汽/热/超热/超浓密）与红线高危废液/废气（放射/剧毒/强腐蚀>=50/重金属）\n"
                + "   零豁免禁止通过排液管、高架火炬、焚毁炉及附属销毁罐排放、焚毁或销毁；\n"
                + "3) 储罐改流体识别码与机器换配方禁止一键清空上述受控流体（低于 100 mB 微量残液豁免，红线残液按实量泄露）；\n"
                + "4) 生存模式破坏非保液机器时，残留受控流体原地泄露（IPersistentNBT 保液储罐/流体桶及创造模式豁免）；\n"
                + "5) 强制关闭 HBM 原版 LBSM（简化模式）及其全部配方/铁砧解锁子开关，无论 hbm.cfg 如何配置均不生效。\n"
                + "注意：若 HBM 本体开启了 528 模式（enable528=true），附属将强制开启长流程模式，\n"
                + "此时修改本选项无效。");

        preserveConfigOnUpdate = config.getBoolean("preserveConfigOnUpdate", CAT_UPDATE, DEF_PRESERVE_CONFIG_ON_UPDATE,
                "配置保护开关（仅 worldgen.cfg）：true 且升级仅有新增键时保留玩家手调值；false 则升版重建并备份。");

        structureSunsetSixTestMode = config.getBoolean("structureSunsetSixTestMode", CAT_DEBUG, DEF_SUNSET_SIX_TEST_MODE,
                "日落六号测试模式：开启后固定刷在 (0,0) 区块并跳过岩浆深度校验（仍受每世界仅一个限制）。");
        structureSunsetSixTestBaseY = config.getInt("structureSunsetSixTestBaseY", CAT_DEBUG, DEF_SUNSET_SIX_TEST_BASE_Y, 1, 200,
                "日落六号测试模式的底座高度（仅测试模式开启时生效）。");

        boolean hadLegacyHotGas = config.hasKey(CAT_HOT_GAS, "turbineRatedBackpressureKPa")
                && !config.hasKey(CAT_HOT_GAS, "backpressureVersion");
        int bpVersion = config.getInt("backpressureVersion", CAT_HOT_GAS, 2, 1, 100,
                "内部配置版本号（用于自动将旧版 3.0/6.0 kPa 默认背压迁移至 10.0/15.0 kPa）。");

        hotGasResistanceKappa = config.getFloat("resistanceKappa", CAT_HOT_GAS, (float) DEF_HOT_GAS_RESISTANCE_KAPPA, 0.25F, 4.00F,
                "热气管网全局阻力倍率 κ（无量纲，默认 1.00，范围 0.25~4.00）。统一作用于直管摩阻、弯头、三/四通、锅炉换热段与排气口阻力。");
        hotGasTurbineRatedBackpressureKPa = config.getFloat("turbineRatedBackpressureKPa", CAT_HOT_GAS,
                (float) DEF_HOT_GAS_GT_RATED_BACKPRESSURE_KPA, 0.5F, 40.0F,
                "工业燃气轮机满流量标定背压上限（kPa 表压，默认 10.0）。实际出口表压不超过此值时满量供气，超过后线性降流。");
        hotGasTurbineCutoffBackpressureKPa = config.getFloat("turbineCutoffBackpressureKPa", CAT_HOT_GAS,
                (float) DEF_HOT_GAS_GT_CUTOFF_BACKPRESSURE_KPA, 1.0F, 60.0F,
                "工业燃气轮机截止供气背压（kPa 表压，默认 15.0）。实际出口表压达到或超过此值时供气降为 0。");
        if(hadLegacyHotGas || bpVersion < 2) {
            if(Math.abs(hotGasTurbineRatedBackpressureKPa - 3.0D) < 0.05D) {
                hotGasTurbineRatedBackpressureKPa = DEF_HOT_GAS_GT_RATED_BACKPRESSURE_KPA;
                config.get(CAT_HOT_GAS, "turbineRatedBackpressureKPa", (float) DEF_HOT_GAS_GT_RATED_BACKPRESSURE_KPA)
                        .set(DEF_HOT_GAS_GT_RATED_BACKPRESSURE_KPA);
            }
            if(Math.abs(hotGasTurbineCutoffBackpressureKPa - 6.0D) < 0.05D) {
                hotGasTurbineCutoffBackpressureKPa = DEF_HOT_GAS_GT_CUTOFF_BACKPRESSURE_KPA;
                config.get(CAT_HOT_GAS, "turbineCutoffBackpressureKPa", (float) DEF_HOT_GAS_GT_CUTOFF_BACKPRESSURE_KPA)
                        .set(DEF_HOT_GAS_GT_CUTOFF_BACKPRESSURE_KPA);
            }
            config.get(CAT_HOT_GAS, "backpressureVersion", 2).set(2);
        }
        if(hotGasTurbineCutoffBackpressureKPa <= hotGasTurbineRatedBackpressureKPa + 0.1D) {
            hotGasTurbineCutoffBackpressureKPa = hotGasTurbineRatedBackpressureKPa + 5.0D;
        }
        hotGasHrsgZetaHx = config.getFloat("hrsgZetaHx", CAT_HOT_GAS, (float) DEF_HOT_GAS_HRSG_ZETA_HX, 0.1F, 20.0F,
                "余热锅炉换热段局部阻力系数 ζ_HX（默认 2.11，以热端入口烟气密度与 20.25 m² 流通截面为参考）。");

        enableBufPacketBatching = config.getBoolean("enableBufPacketBatching", CAT_PERFORMANCE, true,
                "单刻逐玩家 BufPacket 批处理与快速压缩（默认 true）。不改变任何 20 Hz 动画、数值与同步效果，显著降低发包次数、服务器出站流量与客户端 TCP ACK 上行。");
        enablePermaAndExtPropDedup = config.getBoolean("enablePermaAndExtPropDedup", CAT_PERFORMANCE, true,
                "ExtPropPacket 与 PermaSyncPacket 智能去重及航天版轨道站静止停刷（默认 true）。数据变化立即同步，无变化自动 1 Hz 心跳，大幅削减航天版每刻全服卫星广播带宽。");
        enableServerCpuOptimizations = config.getBoolean("enableServerCpuOptimizations", CAT_PERFORMANCE, true,
                "服务端零副作用 CPU/TPS 与内存泄漏修复（默认 true）：ArmorModHandler.pryMods 缓存、HazardSystem 矿辞缓存、区块辐射卸块泄漏修复、RequestNetwork 反向计时器修复、强加载去抖及航天版 AdjacencyGraph/实体遍历修复。");

        config.save();   // 首次启动时确保文件落盘

        boolean forcedBy528 = GeneralConfig.enable528;
        enforceLongProcessDisablesLBSM();

        LOG.info("MNGA global config -> " + file.getAbsolutePath()
                + ", longProcessMode=" + longProcessMode
                + (forcedBy528 ? " (FORCED by HBM 528 mode; global.cfg longProcessMode ignored)"
                        : (longProcessMode ? " (bedrock ores suppressed; packed-ice bedrock ore exempt; LBSM force-disabled)" : " (vanilla bedrock ore behavior)"))
                + ", preserveConfigOnUpdate=" + preserveConfigOnUpdate);
    }

    /**
     * 硬约束：只要启用了长流程模式（或 HBM 528 模式），无论本地/服务端 hbm.cfg 如何配置，
     * 一律强制关闭 HBM 原版 LBSM 总开关及其全部配方/铁砧/衰变/防辐射子开关。
     */
    public static void enforceLongProcessDisablesLBSM() {
        if(GeneralConfig.enable528) {
            longProcessMode = true;
        }
        if(longProcessMode || GeneralConfig.enable528) {
            if(GeneralConfig.enableLBSM) {
                LOG.warn("[MNGA-Global] 长流程模式已启用，强制关闭 HBM 原版 LBSM 模式（enableLessBullshitMode=false）及其全部子开关！");
            }
            GeneralConfig.enableLBSM = false;
            GeneralConfig.enableLBSMShorterDecay = false;
            GeneralConfig.enableLBSMSimpleArmorRecipes = false;
            GeneralConfig.enableLBSMSimpleToolRecipes = false;
            GeneralConfig.enableLBSMSimpleAlloy = false;
            GeneralConfig.enableLBSMSimpleChemsitry = false;
            GeneralConfig.enableLBSMSimpleCentrifuge = false;
            GeneralConfig.enableLBSMUnlockAnvil = false;
            GeneralConfig.enableLBSMSimpleCrafting = false;
            GeneralConfig.enableLBSMSimpleMedicineRecipes = false;
            GeneralConfig.enableLBSMSafeCrates = false;
            GeneralConfig.enableLBSMSafeMEDrives = false;
        }
    }
}
