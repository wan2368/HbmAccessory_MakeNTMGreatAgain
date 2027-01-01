package com.makentmgreatagain.hook;

import java.lang.ref.WeakReference;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;

import com.hbm.blocks.BlockDummyable;
import com.hbm.config.GeneralConfig;
import com.hbm.entity.effect.EntityMist;
import com.hbm.handler.pollution.PollutionHandler;
import com.hbm.handler.pollution.PollutionHandler.PollutionType;
import com.hbm.interfaces.IControlReceiver;
import com.hbm.inventory.FluidStack;
import com.hbm.inventory.fluid.FluidType;
import com.hbm.inventory.fluid.Fluids;
import com.hbm.inventory.fluid.tank.FluidTank;
import com.hbm.inventory.fluid.trait.FT_Corrosive;
import com.hbm.inventory.fluid.trait.FT_Flammable;
import com.hbm.inventory.fluid.trait.FT_Poison;
import com.hbm.inventory.fluid.trait.FT_Polluting;
import com.hbm.inventory.fluid.trait.FT_Toxin;
import com.hbm.inventory.fluid.trait.FT_VentRadiation;
import com.hbm.inventory.fluid.trait.FluidTrait;
import com.hbm.inventory.fluid.trait.FluidTrait.FluidReleaseType;
import com.hbm.inventory.recipes.loader.GenericRecipe;
import com.hbm.inventory.recipes.loader.GenericRecipes;
import com.hbm.items.machine.IItemFluidIdentifier;
import com.hbm.module.machine.ModuleMachineBase;
import com.hbm.tileentity.machine.TileEntityMachineDrain;
import com.hbm.tileentity.machine.oil.TileEntityMachineGasFlare;
import com.makentmgreatagain.config.GlobalConfig;
import com.makentmgreatagain.europa.BlockAcidNuclearSeawater;
import com.makentmgreatagain.europa.EuropaCleanRoomManager;
import com.makentmgreatagain.europa.EuropaRoomAtmosphere;

import net.minecraft.block.Block;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.init.Blocks;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.AxisAlignedBB;
import net.minecraft.util.ChatComponentTranslation;
import net.minecraft.util.ChatStyle;
import net.minecraft.util.DamageSource;
import net.minecraft.util.EnumChatFormatting;
import net.minecraft.util.StatCollector;
import net.minecraft.world.World;
import net.minecraftforge.common.util.ForgeDirection;

/**
 * 长流程模式（{@code longProcessMode} / HBM 528）流体闭环与防清空统一判定与钩子入口。
 *
 * <p>双端安全：本类不引用任何客户端专属类，可供服务端、客户端、Forge 事件与 coremod 共同调用。</p>
 *
 * <ul>
 *   <li>受控流体 = 全系蒸汽（低压蒸汽 / 蒸汽 / 热蒸汽 / 超热蒸汽 / 超浓密蒸汽）
 *       + 红线高危废液/废气（放射性、剧毒、强腐蚀 rating &gt;= 50、含重金属污染释放）。</li>
 *   <li>排放 / 焚毁 / 销毁端（排液管、高架火炬、焚毁炉、销毁罐）：<b>零豁免</b>，1 mB 都不允许排放/焚毁/销毁。</li>
 *   <li>储罐改流体识别码 &amp; 机器切换配方：低于 {@link #RESIDUE_EXEMPT_MB}（100 mB）的残液允许直接清空
 *       （蒸汽直接抹零，红线高危残液按实量原地 {@code SPILL} 泄露防刷）；达到或超过 100 mB 一律拦截。</li>
 * </ul>
 */
public final class LongProcessFluidHook {

    /** 改识别码 / 切换配方时的微量残液豁免线（mB），专治 1 mB 残液卡槽；排放/焚毁/销毁端严禁豁免。 */
    public static final int RESIDUE_EXEMPT_MB = 100;

    /** 强腐蚀红线阈值（对应 HBM FT_Corrosive 0~100 评级）。 */
    public static final int CORROSIVE_REDLINE_RATING = 50;

    /** 同玩家聊天提示冷却（tick，2 秒），避免刷屏。 */
    private static final long CHAT_COOLDOWN_TICKS = 40L;

    /** 蒸汽强排「疯狂水世界」防刷水与服务端性能护栏常量。 */
    /** 累计等效水量达到 1,500 mB 才凝结 1 格真水（约 33% 蒸发损耗，严格杜绝左脚踩右脚刷水）。 */
    private static final double STEAM_WATER_EQ_PER_BLOCK = 1_500.0D;
    /** 单排液管累计等效水量上限，防止长期待机溢出。 */
    private static final double STEAM_WATER_EQ_CAP = 15_000.0D;
    /** 首次排蒸汽后的蓄势延迟（5 秒 = 100 tick），先起雾再开始大面积凝水。 */
    private static final int STEAM_CONDENSE_WARMUP_TICKS = 100;
    /** 单根排液管最低凝水间隔（30 tick = 1.5 秒/格），降低客户端区块重建频率。 */
    private static final long STEAM_CONDENSE_MIN_INTERVAL = 30L;
    /** 单根排液管从天花板/高空滴落真水源的最小间隔（6 秒），避免满屋同时挂瀑布引爆区块重绘。 */
    private static final long STEAM_CEILING_DROP_COOLDOWN_TICKS = 120L;
    /** 全服单 tick 凝水置块总配额上限（防批量排液管并发引发区块光照与网格重算卡顿）。 */
    private static final int STEAM_CONDENSE_GLOBAL_BUDGET_PER_TICK = 3;
    /** 满水回压后的低频复检间隔（80 tick = 4 秒），停排期间几乎零 CPU 开销。 */
    private static final long STEAM_WATERLOGGED_RECHECK_TICKS = 80L;
    /** 排液管所在密闭室查询缓存周期（20 tick = 1 秒），避免每 tick 反复探测。 */
    private static final long DRAIN_ROOM_CACHE_TICKS = 20L;
    /** 单次增量游标扫描的体素预算（轻量切片，绝不卡主线程）。 */
    private static final int STEAM_SWEEP_ROOM_CELL_BUDGET = 64;
    private static final int STEAM_SWEEP_BBOX_STEP_BUDGET = 384;

    private static final int CONDENSE_PLACED = 1;
    private static final int CONDENSE_IN_PROGRESS = 0;
    private static final int CONDENSE_ROOM_FULL = -1;

    private static final Map<Integer, Map<Long, SteamCondenseState>> STEAM_CONDENSE_STATES =
            new HashMap<Integer, Map<Long, SteamCondenseState>>();
    private static final Map<Integer, Map<Long, CachedRoomLookup>> HAZARD_DRAIN_ROOM_CACHE =
            new HashMap<Integer, Map<Long, CachedRoomLookup>>();
    private static long lastGlobalCondenseTick = Long.MIN_VALUE;
    private static int globalCondenseUsedThisTick = 0;

    private static final class SteamCondenseState {
        double waterEqMb;
        int warmupTicks;
        long lastActiveTick;
        long lastPlaceTick;
        long lastCeilingDropTick = Long.MIN_VALUE / 4L;
        boolean waterlogged;
        long nextRecheckTick;
        int scanCursor;
        int scannedSinceHit;
        int lastTotalCells;
        WeakReference<EuropaRoomAtmosphere> cachedRoom;
        long nextRoomLookupTick;
    }

    private static final class CachedRoomLookup {
        WeakReference<EuropaRoomAtmosphere> roomRef;
        long nextLookupTick;
    }

    private static final Map<EntityPlayer, Long> LAST_NOTICE_TICK = new WeakHashMap<EntityPlayer, Long>();

    /** 记录当前正由创造模式玩家打开 GUI 操作的储罐，用于 GUI 识别码槽位无惩罚放行（关界面/切生存立即失效）。 */
    private static final Map<FluidTank, WeakReference<EntityPlayer>> CREATIVE_GUI_TANKS =
            new WeakHashMap<FluidTank, WeakReference<EntityPlayer>>();

    /** 由 NBTControlPacket$Handler 压入的当前 GUI 控制请求上下文，用于配方切换拦截提示与微量残液原地泄露。 */
    private static final ThreadLocal<Deque<ControlContext>> CONTROL_STACK = new ThreadLocal<Deque<ControlContext>>();

    private static final class ControlContext {
        final EntityPlayer player;
        final TileEntity tile;

        ControlContext(EntityPlayer player, TileEntity tile) {
            this.player = player;
            this.tile = tile;
        }
    }

    private LongProcessFluidHook() {
    }

    /** 长流程规则当前是否生效（双端同步：服务端权威配置已由 ServerAuthoritySyncPacket 同步给客户端）。 */
    public static boolean isLongProcessActive() {
        return GlobalConfig.longProcessMode || GeneralConfig.enable528;
    }

    /** 全系蒸汽判定（含低压蒸汽、蒸汽、热蒸汽、超热蒸汽、超浓密蒸汽）。 */
    public static boolean isSteamFluid(FluidType type) {
        if (type == null || type == Fluids.NONE) return false;
        return type == Fluids.SPENTSTEAM
                || type == Fluids.STEAM
                || type == Fluids.HOTSTEAM
                || type == Fluids.SUPERHOTSTEAM
                || type == Fluids.ULTRAHOTSTEAM;
    }

    /** 红线高危废液 / 废气判定：放射性、剧毒、强腐蚀（>= 50）、重金属污染。 */
    public static boolean isRedlineHazardousFluid(FluidType type) {
        if (type == null || type == Fluids.NONE) return false;
        if (type.hasTrait(FT_VentRadiation.class)) return true;
        if (type.hasTrait(FT_Toxin.class) || type.hasTrait(FT_Poison.class)) return true;

        FT_Corrosive corr = type.getTrait(FT_Corrosive.class);
        if (corr != null && corr.getRating() >= CORROSIVE_REDLINE_RATING) return true;

        FT_Polluting poll = type.getTrait(FT_Polluting.class);
        if (poll != null && hasHeavyMetalPollution(poll)) return true;

        return false;
    }

    private static boolean hasHeavyMetalPollution(FT_Polluting poll) {
        if (poll.releaseMap != null) {
            Float rel = poll.releaseMap.get(PollutionType.HEAVYMETAL);
            if (rel != null && rel.floatValue() > 0F) return true;
        }
        if (poll.burnMap != null) {
            Float burn = poll.burnMap.get(PollutionType.HEAVYMETAL);
            if (burn != null && burn.floatValue() > 0F) return true;
        }
        return false;
    }

    /** 是否属于长流程受控流体（蒸汽或红线高危）。 */
    public static boolean isControlledFluid(FluidType type) {
        return isSteamFluid(type) || isRedlineHazardousFluid(type);
    }

    /** 排放 / 焚毁 / 销毁端拦截判定（零豁免）。 */
    public static boolean isDisposalBlocked(FluidType type) {
        return isLongProcessActive() && isControlledFluid(type);
    }

    /**
     * 排液管专项拦截判定：
     * <ul>
     *   <li>正常模式（未拧无视风险）：全系蒸汽与红线高危废液/废气一律零豁免禁止排放；</li>
     *   <li>无视风险模式（管道扳手开启）：允许强排红线高危流体（5 倍事故惩罚/室内 1:1 排入）
     *       与全系蒸汽（室内 1:1 排入 + 蓄势后大范围凝结冷凝水「疯狂水世界」+ 高温烫伤）。</li>
     * </ul>
     */
    public static boolean isDrainFluidBlocked(FluidType type, boolean ignoreRiskMode) {
        if (!isLongProcessActive() || type == null || type == Fluids.NONE) return false;
        if (isControlledFluid(type)) return !ignoreRiskMode;
        return false;
    }

    /** 供 ASM 替换原版排液管 {@code updateEntity} 中的 {@code FluidTank.getFill()}。 */
    public static int getVanillaDrainEffectiveFill(Object drainObj, Object tankObj) {
        if (!(tankObj instanceof FluidTank)) return 0;
        FluidTank tank = (FluidTank) tankObj;
        boolean ignoreRisk = false;
        if (drainObj instanceof TileEntityMachineDrain) {
            TileEntityMachineDrain d = (TileEntityMachineDrain) drainObj;
            World w = d.getWorldObj();
            FluidType ft = tank.getTankType();
            ignoreRisk = IgnoreRiskDrainRegistry.isVanillaDrainIgnoreRisk(w, d.xCoord, d.yCoord, d.zCoord);
            if (isDrainFluidBlocked(ft, ignoreRisk)) {
                return 0;
            }
            if (isVanillaDrainSteamWaterlogged(d, ft, ignoreRisk)) {
                return 0;
            }
            int fill = tank.getFill();
            // 客户端室内排气体/蒸汽时将巨型 ParticleCoolingTower 烟团降频至 1/4，避免室内半透明贴图堆叠过绘制掉帧
            if (fill > 0 && w != null && w.isRemote
                    && (isSteamFluid(ft) || EuropaRoomAtmosphere.isGaseousFluid(ft))
                    && d.yCoord + 1 < 255 && !w.canBlockSeeTheSky(d.xCoord, d.yCoord + 1, d.zCoord)
                    && (((w.getTotalWorldTime() + d.xCoord + d.zCoord) & 3L) != 0L)) {
                return 0;
            }
            return fill;
        }
        if (isDrainFluidBlocked(tank.getTankType(), ignoreRisk)) {
            return 0;
        }
        return tank.getFill();
    }

    /** 供 ASM 包装原版排液管 {@code getReceivingTanks()}。 */
    public static Object filterVanillaDrainReceivingTanks(Object drainObj, Object tanksObj) {
        if (!(tanksObj instanceof FluidTank[])) return tanksObj;
        if (!isLongProcessActive()) return tanksObj;
        boolean ignoreRisk = false;
        TileEntityMachineDrain d = (drainObj instanceof TileEntityMachineDrain) ? (TileEntityMachineDrain) drainObj : null;
        if (d != null) {
            ignoreRisk = IgnoreRiskDrainRegistry.isVanillaDrainIgnoreRisk(d.getWorldObj(), d.xCoord, d.yCoord, d.zCoord);
        }
        FluidTank[] tanks = (FluidTank[]) tanksObj;
        if (tanks.length == 1 && tanks[0] != null) {
            FluidType ft = tanks[0].getTankType();
            if (isDrainFluidBlocked(ft, ignoreRisk)
                    || (d != null && isVanillaDrainSteamWaterlogged(d, ft, ignoreRisk))) {
                return FluidTank.EMPTY_ARRAY;
            }
        }
        return tanksObj;
    }

    /** 供焚毁炉 onDestroy(ItemStack) 回调：销毁史诗销毁罐时解锁「禁止套娃」成就。 */
    public static void onAnnihilatorDestroyItem(Object tileObj, Object stackObj) {
        if (!(tileObj instanceof TileEntity) || !(stackObj instanceof ItemStack)) return;
        TileEntity te = (TileEntity) tileObj;
        ItemStack stack = (ItemStack) stackObj;
        World w = te.getWorldObj();
        if (w == null || w.isRemote) return;
        if (com.makentmgreatagain.init.ModItems.inf_destroy_mk3 != null
                && stack.getItem() == com.makentmgreatagain.init.ModItems.inf_destroy_mk3) {
            com.makentmgreatagain.init.ModAchievements.unlockNearby(
                    w, te.xCoord + 0.5D, te.yCoord + 0.5D, te.zCoord + 0.5D, 32.0D,
                    com.makentmgreatagain.init.ModAchievements.no_matryoshka);
        }
    }

    private static boolean isVanillaDrainSteamWaterlogged(TileEntityMachineDrain d, FluidType type, boolean ignoreRisk) {
        if (!isLongProcessActive() || !ignoreRisk || !isSteamFluid(type) || d == null) return false;
        World w = d.getWorldObj();
        if (w == null || w.provider == null) return false;
        if (w.isRemote) {
            return IgnoreRiskDrainRegistry.isVanillaDrainWaterlogged(w, d.xCoord, d.yCoord, d.zCoord);
        }
        // O(1) 纯内存短路：未处于满水态或仍在 4 秒冷却期内，零方块查询直接返回
        SteamCondenseState st = getSteamStateIfPresent(w.provider.dimensionId, IgnoreRiskDrainRegistry.packPos(d.xCoord, d.yCoord, d.zCoord));
        if (st == null || !st.waterlogged) {
            return false;
        }
        long now = w.getTotalWorldTime();
        if (now < st.nextRecheckTick && now >= st.nextRecheckTick - STEAM_WATERLOGGED_RECHECK_TICKS * 2L) {
            return true;
        }
        int[] mouth = resolveVanillaDrainMouth(w, d.xCoord, d.yCoord, d.zCoord, d);
        boolean wl = checkOrRecheckSteamWaterlogged(w, d.xCoord, d.yCoord, d.zCoord, mouth[0], mouth[1], mouth[2]);
        IgnoreRiskDrainRegistry.setVanillaDrainWaterlogged(w, d.xCoord, d.yCoord, d.zCoord, wl);
        return wl;
    }

    private static int[] resolveVanillaDrainMouth(World world, int x, int y, int z, TileEntity te) {
        int mouthX = x;
        int mouthZ = z;
        if (te instanceof TileEntityMachineDrain) {
            ForgeDirection dir = ForgeDirection.getOrientation(te.getBlockMetadata() - BlockDummyable.offset);
            if (dir != ForgeDirection.UNKNOWN) {
                int mx = x - dir.offsetX * 3;
                int mz = z - dir.offsetZ * 3;
                if (world.blockExists(mx, y, mz) && !EuropaCleanRoomManager.isAirtightBarrier(world, mx, y, mz)) {
                    mouthX = mx;
                    mouthZ = mz;
                } else {
                    mouthX = x - dir.offsetX * 2;
                    mouthZ = z - dir.offsetZ * 2;
                }
            }
        }
        return new int[] { mouthX, y, mouthZ };
    }

    /**
     * 供 ASM 替换原版排液管 {@code updateEntity} 中的 {@code FluidTrait.onRelease(...)}：
     * 若处于长流程 + 无视风险模式 + 受控流体，按蒸汽「疯狂水世界」或高危「室内 1:1 / 室外 5 倍事故」执行。
     */
    public static void dispatchVanillaDrainRelease(
            Object worldObj, int x, int y, int z,
            Object typeObj, Object tankObj, Object releaseTypeObj, int amountMb) {
        if (!(worldObj instanceof World) || !(typeObj instanceof FluidType)) return;
        World world = (World) worldObj;
        FluidType type = (FluidType) typeObj;
        FluidTank tank = (tankObj instanceof FluidTank) ? (FluidTank) tankObj : null;
        FluidReleaseType relType = (releaseTypeObj instanceof FluidReleaseType)
                ? (FluidReleaseType) releaseTypeObj : FluidReleaseType.SPILL;

        if (!world.isRemote && isLongProcessActive() && isControlledFluid(type)
                && IgnoreRiskDrainRegistry.isVanillaDrainIgnoreRisk(world, x, y, z)) {
            TileEntity te = world.blockExists(x, y, z) ? world.getTileEntity(x, y, z) : null;
            int[] mouth = resolveVanillaDrainMouth(world, x, y, z, te);
            if (isSteamFluid(type)) {
                boolean wl = executeIgnoreRiskSteamDrain(world, x, y, z, mouth[0], mouth[1], mouth[2], type, amountMb);
                IgnoreRiskDrainRegistry.setVanillaDrainWaterlogged(world, x, y, z, wl);
            } else {
                executeIgnoreRiskDrainRelease(world, mouth[0], mouth[1], mouth[2], type, tank, amountMb);
            }
            return;
        }

        FluidTrait.onRelease(world, x, y, z, type, tank, relType, amountMb);
    }

    /** 供 ASM 在原版 {@code MachineDrain.printHook} 中追加长流程禁排 / 无视风险模式 / 满水回压 HUD 提示。 */
    @SuppressWarnings({ "rawtypes", "unchecked" })
    public static void appendVanillaDrainHud(List text, Object blockObj, Object worldObj, int x, int y, int z) {
        if (text == null || !(blockObj instanceof BlockDummyable) || !(worldObj instanceof World)) return;
        if (!isLongProcessActive()) return;
        World world = (World) worldObj;
        int[] pos = ((BlockDummyable) blockObj).findCore(world, x, y, z);
        if (pos == null || pos.length < 3) return;
        TileEntity te = world.getTileEntity(pos[0], pos[1], pos[2]);
        if (!(te instanceof TileEntityMachineDrain)) return;

        TileEntityMachineDrain drain = (TileEntityMachineDrain) te;
        FluidType ft = (drain.tank != null) ? drain.tank.getTankType() : Fluids.NONE;
        boolean ignoreRisk = IgnoreRiskDrainRegistry.isVanillaDrainIgnoreRisk(world, pos[0], pos[1], pos[2]);
        if (ignoreRisk) {
            text.add(EnumChatFormatting.RED + "" + EnumChatFormatting.BOLD
                    + StatCollector.translateToLocal("mnga.longprocess.hud.ignore_risk_on"));
        }
        if (ignoreRisk && isSteamFluid(ft)
                && IgnoreRiskDrainRegistry.isVanillaDrainWaterlogged(world, pos[0], pos[1], pos[2])) {
            text.add(EnumChatFormatting.YELLOW + StatCollector.translateToLocal("mnga.longprocess.hud.steam_waterlogged"));
        } else if (isDrainFluidBlocked(ft, ignoreRisk)) {
            text.add(EnumChatFormatting.RED + StatCollector.translateToLocal("mnga.longprocess.hud.disposal_blocked"));
        }
    }

    private static SteamCondenseState getSteamStateIfPresent(int dim, long packedPos) {
        Map<Long, SteamCondenseState> dimMap = STEAM_CONDENSE_STATES.get(Integer.valueOf(dim));
        return (dimMap != null) ? dimMap.get(Long.valueOf(packedPos)) : null;
    }

    private static SteamCondenseState getOrCreateSteamState(int dim, long packedPos, long now) {
        Integer dimKey = Integer.valueOf(dim);
        Map<Long, SteamCondenseState> dimMap = STEAM_CONDENSE_STATES.get(dimKey);
        if (dimMap == null) {
            dimMap = new HashMap<Long, SteamCondenseState>();
            STEAM_CONDENSE_STATES.put(dimKey, dimMap);
        } else if (dimMap.size() > 512) {
            pruneIdleSteamStates(dimMap, now);
        }
        Long posKey = Long.valueOf(packedPos);
        SteamCondenseState st = dimMap.get(posKey);
        if (st == null) {
            st = new SteamCondenseState();
            st.lastActiveTick = now;
            dimMap.put(posKey, st);
        }
        return st;
    }

    /** 清理指定排液管坐标的蒸汽凝水与满水回压状态（拆除或关闭无视风险时调用）。 */
    public static void clearSteamCondenseState(World world, int coreX, int coreY, int coreZ) {
        if (world == null || world.isRemote || world.provider == null) return;
        Integer dimKey = Integer.valueOf(world.provider.dimensionId);
        Long posKey = Long.valueOf(IgnoreRiskDrainRegistry.packPos(coreX, coreY, coreZ));
        Map<Long, SteamCondenseState> dimMap = STEAM_CONDENSE_STATES.get(dimKey);
        if (dimMap != null) {
            dimMap.remove(posKey);
        }
        Map<Long, CachedRoomLookup> hazMap = HAZARD_DRAIN_ROOM_CACHE.get(dimKey);
        if (hazMap != null) {
            hazMap.remove(posKey);
        }
    }

    /** 服务器停止时清理蒸汽凝水状态表与原版排液管满水缓存，防止跨档残留。 */
    public static void clearAllServerState() {
        STEAM_CONDENSE_STATES.clear();
        HAZARD_DRAIN_ROOM_CACHE.clear();
        lastGlobalCondenseTick = Long.MIN_VALUE;
        globalCondenseUsedThisTick = 0;
        IgnoreRiskDrainRegistry.clearAllServerState();
    }

    /**
     * 服务端检查并低频复检某排液管是否处于「密闭室积满冷凝水 · 回压停排」状态。
     * 冷却期内纯 O(1) 内存读取；每 4 秒最多执行一次轻量探测（放空/破墙后自动恢复排放）。
     */
    public static boolean checkOrRecheckSteamWaterlogged(
            World world, int coreX, int coreY, int coreZ,
            int mouthX, int mouthY, int mouthZ) {
        if (world == null || world.isRemote || world.provider == null) return false;
        int dim = world.provider.dimensionId;
        long packed = IgnoreRiskDrainRegistry.packPos(coreX, coreY, coreZ);
        SteamCondenseState st = getSteamStateIfPresent(dim, packed);
        if (st == null || !st.waterlogged) return false;

        long now = world.getTotalWorldTime();
        if (now < st.nextRecheckTick && now >= st.nextRecheckTick - STEAM_WATERLOGGED_RECHECK_TICKS * 2L) {
            return true;
        }
        st.nextRecheckTick = now + STEAM_WATERLOGGED_RECHECK_TICKS;

        // 下界直接恢复
        if (world.provider.isHellWorld) {
            st.waterlogged = false;
            return false;
        }

        EuropaRoomAtmosphere room = resolveCachedSteamRoom(world, mouthX, mouthY, mouthZ, st, now);
        boolean multiGas = EuropaCleanRoomManager.isMultiGasSystemEnabled(world);
        boolean sealedRoom = (room != null && room.getStatus() == EuropaRoomAtmosphere.STATUS_SEALED);
        EuropaCleanRoomManager.CleanCellVolume vol = sealedRoom
                ? EuropaCleanRoomManager.getRoomVolumeForAtmosphere(world, room) : null;
        boolean enclosed = multiGas
                ? (vol != null)
                : (mouthY + 1 < 255 && !world.canBlockSeeTheSky(mouthX, mouthY + 1, mouthZ));
        if (!enclosed) {
            // 玩家拆开了屋顶/墙体变成室外，立即解除满水停排
            st.waterlogged = false;
            return false;
        }

        boolean hasSpace = (vol != null)
                ? probeSealedRoomHasSpace(world, vol, st)
                : probeLocalEnclosedHasSpace(world, mouthX, mouthY, mouthZ, st);
        if (hasSpace) {
            st.waterlogged = false;
            st.scannedSinceHit = 0;
            return false;
        }
        return true;
    }

    private static EuropaRoomAtmosphere resolveCachedSteamRoom(
            World world, int mouthX, int mouthY, int mouthZ, SteamCondenseState st, long now) {
        if (st.nextRoomLookupTick > now && now >= st.nextRoomLookupTick - DRAIN_ROOM_CACHE_TICKS * 2L) {
            EuropaRoomAtmosphere cached = (st.cachedRoom != null) ? st.cachedRoom.get() : null;
            if (cached == null || cached.getStatus() == EuropaRoomAtmosphere.STATUS_SEALED) {
                return cached;
            }
        }
        EuropaRoomAtmosphere room = findOrActivateSealedRoom(world, mouthX, mouthY, mouthZ, false);
        st.cachedRoom = (room != null) ? new WeakReference<EuropaRoomAtmosphere>(room) : null;
        st.nextRoomLookupTick = now + DRAIN_ROOM_CACHE_TICKS;
        return room;
    }

    private static EuropaRoomAtmosphere resolveCachedHazardRoom(World world, int mouthX, int mouthY, int mouthZ, long now) {
        if (world == null || world.provider == null || !EuropaCleanRoomManager.isMultiGasSystemEnabled(world)) {
            return null;
        }
        Integer dimKey = Integer.valueOf(world.provider.dimensionId);
        Map<Long, CachedRoomLookup> dimMap = HAZARD_DRAIN_ROOM_CACHE.get(dimKey);
        if (dimMap == null) {
            dimMap = new HashMap<Long, CachedRoomLookup>();
            HAZARD_DRAIN_ROOM_CACHE.put(dimKey, dimMap);
        } else if (dimMap.size() > 512) {
            dimMap.clear();
        }
        Long posKey = Long.valueOf(IgnoreRiskDrainRegistry.packPos(mouthX, mouthY, mouthZ));
        CachedRoomLookup entry = dimMap.get(posKey);
        if (entry != null && entry.nextLookupTick > now && now >= entry.nextLookupTick - DRAIN_ROOM_CACHE_TICKS * 2L) {
            EuropaRoomAtmosphere cached = (entry.roomRef != null) ? entry.roomRef.get() : null;
            if (cached == null || cached.getStatus() == EuropaRoomAtmosphere.STATUS_SEALED) {
                return cached;
            }
        }
        EuropaRoomAtmosphere room = findOrActivateSealedRoom(world, mouthX, mouthY, mouthZ, false);
        if (entry == null) {
            entry = new CachedRoomLookup();
            dimMap.put(posKey, entry);
        }
        entry.roomRef = (room != null) ? new WeakReference<EuropaRoomAtmosphere>(room) : null;
        entry.nextLookupTick = now + DRAIN_ROOM_CACHE_TICKS;
        return room;
    }

    /**
     * 排液管「无视风险模式」强排全系蒸汽（「疯狂水世界」机制，供原版与附属 5 款排液管共用）：
     * <ul>
     *   <li>欧罗巴 / 航天版密闭室内：自动激活未激活的密闭室，严格 <b>1:1 mB</b> 注入室内蒸汽池；</li>
     *   <li>蓄势延迟（约 5 秒）后，在密闭室内以地面与低位贴墙为主、天花板低频落水为辅凝结冷凝水（严格水当量防刷水、限频防区块重绘掉帧）；</li>
     *   <li>通过低开销增量游标确认室内已无可放水空气格后，立即进入 <b>「满水回压停排」</b>（停止接收与排放蒸汽，每 4 秒低频复检）。</li>
     * </ul>
     *
     * @return {@code true} 表示当前室内已淹满进入回压停排态
     */
    @SuppressWarnings("unchecked")
    public static boolean executeIgnoreRiskSteamDrain(
            World world, int coreX, int coreY, int coreZ,
            int mouthX, int mouthY, int mouthZ,
            FluidType type, int toSpill) {
        if (world == null || world.isRemote || type == null || type == Fluids.NONE || toSpill <= 0) return false;

        long now = world.getTotalWorldTime();
        int dim = (world.provider != null) ? world.provider.dimensionId : 0;
        long packed = IgnoreRiskDrainRegistry.packPos(coreX, coreY, coreZ);
        SteamCondenseState st = getOrCreateSteamState(dim, packed, now);

        // 1) 欧罗巴 / 航天版密闭室内：1 秒缓存查询密闭室，严格 1:1 mB 注入室内蒸汽池（绝不每 tick 探测世界）
        EuropaRoomAtmosphere room = resolveCachedSteamRoom(world, mouthX, mouthY, mouthZ, st, now);
        if (room != null) {
            room.injectVentGasUnlimited(type, (float) toSpill);
        }

        // 2) 高温蒸汽烫伤（每 20 tick 一次；低压蒸汽仅闷热凝水不扣血）
        if (type != Fluids.SPENTSTEAM && (now % 20L) == 0L) {
            float dmg = 1.0F;
            if (type == Fluids.HOTSTEAM) dmg = 2.0F;
            else if (type == Fluids.SUPERHOTSTEAM) dmg = 3.5F;
            else if (type == Fluids.ULTRAHOTSTEAM) dmg = 5.0F;

            AxisAlignedBB box = AxisAlignedBB.getBoundingBox(
                    mouthX - 3.5D, mouthY - 2.5D, mouthZ - 3.5D,
                    mouthX + 4.5D, mouthY + 3.0D, mouthZ + 4.5D);
            List<EntityLivingBase> entities = world.getEntitiesWithinAABB(EntityLivingBase.class, box);
            for (int i = 0; i < entities.size(); i++) {
                EntityLivingBase living = entities.get(i);
                if (living instanceof EntityPlayer && ((EntityPlayer) living).capabilities.isCreativeMode) continue;
                living.attackEntityFrom(DamageSource.inFire, dmg);
            }
        }

        // 3) 等效水量累计 + 5 秒蓄势延迟 + 严格限频凝结冷凝水
        double waterEq = computeSteamWaterEquivalentMb(type, toSpill);
        if (waterEq <= 0.0D) return false;

        long delta = now - st.lastActiveTick;
        if (delta > 200L || delta < 0L) {
            st.warmupTicks = 0;
            st.waterEqMb = 0.0D;
            st.scannedSinceHit = 0;
        } else if (delta > 0L) {
            st.warmupTicks = Math.min(STEAM_CONDENSE_WARMUP_TICKS + 20, st.warmupTicks + (int) Math.min(delta, 20L));
        }
        st.lastActiveTick = now;
        st.waterEqMb = Math.min(STEAM_WATER_EQ_CAP, st.waterEqMb + waterEq);

        if (st.warmupTicks < STEAM_CONDENSE_WARMUP_TICKS) return false;
        if (st.waterEqMb < STEAM_WATER_EQ_PER_BLOCK) return false;
        if (now - st.lastPlaceTick < STEAM_CONDENSE_MIN_INTERVAL && now >= st.lastPlaceTick) return st.waterlogged;

        // 全服单 tick 总配额护栏：绝不因批量排液管拖垮 TPS 或引发渲染线程重绘卡顿
        if (now != lastGlobalCondenseTick) {
            lastGlobalCondenseTick = now;
            globalCondenseUsedThisTick = 0;
        }
        if (globalCondenseUsedThisTick >= STEAM_CONDENSE_GLOBAL_BUDGET_PER_TICK) return st.waterlogged;

        // 下界无法存在液态水：蒸发消耗水当量并播放嘶嘶声
        if (world.provider != null && world.provider.isHellWorld) {
            st.waterEqMb -= STEAM_WATER_EQ_PER_BLOCK;
            st.lastPlaceTick = now;
            st.waterlogged = false;
            world.playSoundEffect(mouthX + 0.5D, mouthY + 0.5D, mouthZ + 0.5D, "random.fizz", 0.5F, 1.8F);
            return false;
        }

        boolean multiGas = EuropaCleanRoomManager.isMultiGasSystemEnabled(world);
        boolean sealedRoom = (room != null && room.getStatus() == EuropaRoomAtmosphere.STATUS_SEALED);
        EuropaCleanRoomManager.CleanCellVolume vol = sealedRoom
                ? EuropaCleanRoomManager.getRoomVolumeForAtmosphere(world, room) : null;
        boolean enclosed = multiGas
                ? (vol != null)
                : (mouthY + 1 < 255 && !world.canBlockSeeTheSky(mouthX, mouthY + 1, mouthZ));

        int res;
        if (vol != null) {
            res = tryPlaceSealedRoomCondensate(world, vol, st, now);
        } else if (enclosed) {
            res = tryPlaceLocalEnclosedCondensate(world, mouthX, mouthY, mouthZ, st, now);
        } else {
            res = tryPlaceOutdoorCondensate(world, mouthX, mouthY, mouthZ);
        }

        if (res == CONDENSE_PLACED) {
            st.waterEqMb -= STEAM_WATER_EQ_PER_BLOCK;
            st.lastPlaceTick = now;
            st.waterlogged = false;
            globalCondenseUsedThisTick++;
            return false;
        } else if (res == CONDENSE_ROOM_FULL) {
            st.waterlogged = true;
            st.lastPlaceTick = now;
            st.nextRecheckTick = now + STEAM_WATERLOGGED_RECHECK_TICKS;
            st.waterEqMb = Math.min(st.waterEqMb, STEAM_WATER_EQ_PER_BLOCK);
            return true;
        } else {
            // 增量游标尚未扫完本轮：延后 1 秒继续，零卡顿
            st.lastPlaceTick = now;
            st.waterEqMb = Math.min(st.waterEqMb, STEAM_WATER_EQ_PER_BLOCK * 2.0D);
            return false;
        }
    }

    /** 按 HBM 锅炉/汽轮机真实换算比折算等效水量（mB），绝不凭空多水。 */
    private static double computeSteamWaterEquivalentMb(FluidType type, int amountMb) {
        if (type == Fluids.SPENTSTEAM || type == Fluids.SUPERHOTSTEAM) return amountMb;
        if (type == Fluids.STEAM) return amountMb / 100.0D;
        if (type == Fluids.HOTSTEAM) return amountMb / 10.0D;
        if (type == Fluids.ULTRAHOTSTEAM) return amountMb * 10.0D;
        return 0.0D;
    }

    /**
     * 密闭室（{@code CleanCellVolume} 位图）贴面凝水：
     * <ol>
     *   <li>优先自下而上贴地与低位贴墙铺水（减少悬空瀑布引发的 1.7.10 单线程区块网格重建掉帧），天花板按 6 秒冷却偶发落水；</li>
     *   <li>随机未命中时推进轻量增量游标（每次至多查 64 个室内格，零卡顿），优先地面/有支撑表面、其次室内剩余空气格；</li>
     *   <li>游标完整绕房一周均无可放水格时返回 {@link #CONDENSE_ROOM_FULL}，触发满水回压停排。</li>
     * </ol>
     */
    private static int tryPlaceSealedRoomCondensate(
            World world, EuropaCleanRoomManager.CleanCellVolume vol, SteamCondenseState st, long now) {
        int total = vol.getTotalBBoxCells();
        if (total <= 0) return CONDENSE_IN_PROGRESS;
        if (st.lastTotalCells != total) {
            st.lastTotalCells = total;
            st.scanCursor = 0;
            st.scannedSinceHit = 0;
        }

        int minX = vol.getMinX(), minY = vol.getMinY(), minZ = vol.getMinZ();
        int sx = vol.getSizeX(), sy = vol.getSizeY(), sz = vol.getSizeZ();
        boolean allowCeiling = (now - st.lastCeilingDropTick >= STEAM_CEILING_DROP_COOLDOWN_TICKS)
                || (now < st.lastCeilingDropTick);

        // 1) 快速随机贴面采样：70% 地面/已有水面之上，20% 墙面（优先低位有支撑），10% 天花板低频落水
        int roll = world.rand.nextInt(100);
        int wantMode = (roll < 70) ? 0 : ((roll < 90 || !allowCeiling) ? 1 : 2);
        for (int attempt = 0; attempt < 10; attempt++) {
            int dx = world.rand.nextInt(sx);
            int dy = world.rand.nextInt(sy);
            int dz = world.rand.nextInt(sz);
            if (!vol.containsLocal(dx, dy, dz)) continue;

            int wx = minX + dx, wy = minY + dy, wz = minZ + dz;
            if (wy <= 1 || wy >= 254 || !world.blockExists(wx, wy, wz)) continue;
            if (!isCondensateReplaceable(world, wx, wy, wz, world.getBlock(wx, wy, wz))) continue;

            boolean isCeil = vol.isCeilingLocal(dx, dy, dz);
            boolean supported = vol.isFloorLocal(dx, dy, dz) || hasWaterOrSolidSupportBelow(world, wx, wy, wz);
            boolean matchSurface;
            if (attempt < 6) {
                if (wantMode == 0) {
                    matchSurface = supported;
                } else if (wantMode == 1) {
                    matchSurface = vol.isWallLocal(dx, dy, dz) && (supported || allowCeiling);
                } else {
                    matchSurface = isCeil && allowCeiling;
                }
            } else {
                matchSurface = supported || (allowCeiling && (vol.isWallLocal(dx, dy, dz) || isCeil));
            }
            if (!matchSurface) continue;

            placeCondensateBlock(world, wx, wy, wz);
            if (!supported) {
                st.lastCeilingDropTick = now;
            }
            st.scannedSinceHit = 0;
            return CONDENSE_PLACED;
        }

        // 2) 预算受限的增量游标扫描（按 Y 自底向上遍历，天然优先贴地与水面逐层上涨，极大减少高空瀑布更新）
        int fallbackX = 0, fallbackY = -1, fallbackZ = 0;
        int roomChecks = 0;
        int steps = 0;
        int plane = sx * sz;

        while (steps < STEAM_SWEEP_BBOX_STEP_BUDGET
                && roomChecks < STEAM_SWEEP_ROOM_CELL_BUDGET
                && st.scannedSinceHit < total) {
            int idx = st.scanCursor;
            st.scanCursor = (idx + 1 >= total) ? 0 : (idx + 1);
            st.scannedSinceHit++;
            steps++;

            if (!vol.containsIndex(idx)) continue;
            roomChecks++;

            int dy = idx / plane;
            int rem = idx - dy * plane;
            int dz = rem / sx;
            int dx = rem - dz * sx;
            int wx = minX + dx, wy = minY + dy, wz = minZ + dz;
            if (wy <= 1 || wy >= 254 || !world.blockExists(wx, wy, wz)) continue;
            if (!isCondensateReplaceable(world, wx, wy, wz, world.getBlock(wx, wy, wz))) continue;

            boolean supported = vol.isFloorLocal(dx, dy, dz) || hasWaterOrSolidSupportBelow(world, wx, wy, wz);
            if (supported) {
                placeCondensateBlock(world, wx, wy, wz);
                st.scannedSinceHit = 0;
                return CONDENSE_PLACED;
            }
            if (fallbackY < 0) {
                fallbackX = wx;
                fallbackY = wy;
                fallbackZ = wz;
            }
        }

        if (fallbackY > 1) {
            placeCondensateBlock(world, fallbackX, fallbackY, fallbackZ);
            st.lastCeilingDropTick = now;
            st.scannedSinceHit = 0;
            return CONDENSE_PLACED;
        }
        return (st.scannedSinceHit >= total) ? CONDENSE_ROOM_FULL : CONDENSE_IN_PROGRESS;
    }

    /** 满水后的 4 秒轻量复检：只要随机采样或 256 格切片发现任一新空位立即解除回压停排。 */
    private static boolean probeSealedRoomHasSpace(
            World world, EuropaCleanRoomManager.CleanCellVolume vol, SteamCondenseState st) {
        int total = vol.getTotalBBoxCells();
        if (total <= 0) return false;
        int minX = vol.getMinX(), minY = vol.getMinY(), minZ = vol.getMinZ();
        int sx = vol.getSizeX(), sy = vol.getSizeY(), sz = vol.getSizeZ();

        for (int i = 0; i < 12; i++) {
            int dx = world.rand.nextInt(sx);
            int dy = world.rand.nextInt(sy);
            int dz = world.rand.nextInt(sz);
            if (!vol.containsLocal(dx, dy, dz)) continue;
            int wx = minX + dx, wy = minY + dy, wz = minZ + dz;
            if (wy > 1 && wy < 254 && world.blockExists(wx, wy, wz)
                    && isCondensateReplaceable(world, wx, wy, wz, world.getBlock(wx, wy, wz))) {
                return true;
            }
        }

        int plane = sx * sz;
        int roomChecks = 0;
        for (int steps = 0; steps < STEAM_SWEEP_BBOX_STEP_BUDGET && roomChecks < STEAM_SWEEP_ROOM_CELL_BUDGET; steps++) {
            int idx = st.scanCursor;
            st.scanCursor = (idx + 1 >= total) ? 0 : (idx + 1);
            if (!vol.containsIndex(idx)) continue;
            roomChecks++;
            int dy = idx / plane;
            int rem = idx - dy * plane;
            int dz = rem / sx;
            int dx = rem - dz * sx;
            int wx = minX + dx, wy = minY + dy, wz = minZ + dz;
            if (wy > 1 && wy < 254 && world.blockExists(wx, wy, wz)
                    && isCondensateReplaceable(world, wx, wy, wz, world.getBlock(wx, wy, wz))) {
                return true;
            }
        }
        return false;
    }

    /** 非欧罗巴/非航天版有顶室内（±6 × [-4..+5] 局部包围盒）：自底向上贴地/低墙为主，天花板低频落水，兼顾满水停排。 */
    private static int tryPlaceLocalEnclosedCondensate(
            World world, int mouthX, int mouthY, int mouthZ, SteamCondenseState st, long now) {
        final int r = 6;
        final int sx = r * 2 + 1;
        final int sy = 10;
        final int sz = r * 2 + 1;
        final int total = sx * sy * sz;
        final int minX = mouthX - r;
        final int minY = mouthY - 4;
        final int minZ = mouthZ - r;

        if (st.lastTotalCells != total) {
            st.lastTotalCells = total;
            st.scanCursor = 0;
            st.scannedSinceHit = 0;
        }

        boolean allowCeiling = (now - st.lastCeilingDropTick >= STEAM_CEILING_DROP_COOLDOWN_TICKS)
                || (now < st.lastCeilingDropTick);
        int roll = world.rand.nextInt(100);
        int wantMode = (roll < 70) ? 0 : ((roll < 90 || !allowCeiling) ? 1 : 2);
        for (int attempt = 0; attempt < 10; attempt++) {
            int wx = minX + world.rand.nextInt(sx);
            int wy = minY + world.rand.nextInt(sy);
            int wz = minZ + world.rand.nextInt(sz);
            if (wy <= 1 || wy >= 254 || !world.blockExists(wx, wy, wz)) continue;
            if (world.canBlockSeeTheSky(wx, wy, wz)) continue;
            if (!isCondensateReplaceable(world, wx, wy, wz, world.getBlock(wx, wy, wz))) continue;
            boolean supported = hasWaterOrSolidSupportBelow(world, wx, wy, wz);
            if (attempt < 6) {
                if (wantMode == 0 && !supported) continue;
                if (wantMode == 1 && !(matchesLocalSurface(world, wx, wy, wz, 1) && (supported || allowCeiling))) continue;
                if (wantMode == 2 && !(matchesLocalSurface(world, wx, wy, wz, 2) && allowCeiling)) continue;
            } else if (!supported && !allowCeiling) {
                continue;
            }
            placeCondensateBlock(world, wx, wy, wz);
            if (!supported) {
                st.lastCeilingDropTick = now;
            }
            st.scannedSinceHit = 0;
            return CONDENSE_PLACED;
        }

        int fallbackX = 0, fallbackY = -1, fallbackZ = 0;
        int plane = sx * sz;
        int steps = 0;
        while (steps < STEAM_SWEEP_ROOM_CELL_BUDGET && st.scannedSinceHit < total) {
            int idx = st.scanCursor;
            st.scanCursor = (idx + 1 >= total) ? 0 : (idx + 1);
            st.scannedSinceHit++;
            steps++;

            int dy = idx / plane;
            int rem = idx - dy * plane;
            int dz = rem / sx;
            int dx = rem - dz * sx;
            int wx = minX + dx, wy = minY + dy, wz = minZ + dz;
            if (wy <= 1 || wy >= 254 || !world.blockExists(wx, wy, wz)) continue;
            if (world.canBlockSeeTheSky(wx, wy, wz)) continue;
            if (!isCondensateReplaceable(world, wx, wy, wz, world.getBlock(wx, wy, wz))) continue;

            if (hasWaterOrSolidSupportBelow(world, wx, wy, wz)) {
                placeCondensateBlock(world, wx, wy, wz);
                st.scannedSinceHit = 0;
                return CONDENSE_PLACED;
            }
            if (fallbackY < 0) {
                fallbackX = wx;
                fallbackY = wy;
                fallbackZ = wz;
            }
        }

        if (fallbackY > 1) {
            placeCondensateBlock(world, fallbackX, fallbackY, fallbackZ);
            st.lastCeilingDropTick = now;
            st.scannedSinceHit = 0;
            return CONDENSE_PLACED;
        }
        return (st.scannedSinceHit >= total) ? CONDENSE_ROOM_FULL : CONDENSE_IN_PROGRESS;
    }

    private static boolean probeLocalEnclosedHasSpace(
            World world, int mouthX, int mouthY, int mouthZ, SteamCondenseState st) {
        final int r = 6;
        final int sx = r * 2 + 1;
        final int sy = 10;
        final int sz = r * 2 + 1;
        final int total = sx * sy * sz;
        final int minX = mouthX - r;
        final int minY = mouthY - 4;
        final int minZ = mouthZ - r;
        final int plane = sx * sz;

        for (int steps = 0; steps < STEAM_SWEEP_ROOM_CELL_BUDGET; steps++) {
            int idx = st.scanCursor;
            st.scanCursor = (idx + 1 >= total) ? 0 : (idx + 1);
            int dy = idx / plane;
            int rem = idx - dy * plane;
            int dz = rem / sx;
            int dx = rem - dz * sx;
            int wx = minX + dx, wy = minY + dy, wz = minZ + dz;
            if (wy > 1 && wy < 254 && world.blockExists(wx, wy, wz)
                    && !world.canBlockSeeTheSky(wx, wy, wz)
                    && isCondensateReplaceable(world, wx, wy, wz, world.getBlock(wx, wy, wz))) {
                return true;
            }
        }
        return false;
    }

    /** 室外排蒸汽：±3 格局部地面凝结（不触发满水停排，欧罗巴室外落地 3.5 秒自动结冰）。 */
    private static int tryPlaceOutdoorCondensate(World world, int mouthX, int mouthY, int mouthZ) {
        int radius = 3;
        int span = radius * 2 + 1;
        int startY = Math.min(253, mouthY);
        int minY = Math.max(2, mouthY - 6);

        for (int attempt = 0; attempt < 5; attempt++) {
            int tx = mouthX + world.rand.nextInt(span) - radius;
            int tz = mouthZ + world.rand.nextInt(span) - radius;
            if (!world.blockExists(tx, mouthY, tz)) continue;

            int targetY = -1;
            for (int y = startY; y >= minY; y--) {
                Block b = world.getBlock(tx, y, tz);
                if (isCondensateReplaceable(world, tx, y, tz, b)) {
                    Block below = world.getBlock(tx, y - 1, tz);
                    if (!isCondensateReplaceable(world, tx, y - 1, tz, below)) {
                        targetY = y;
                        break;
                    }
                    targetY = y;
                }
            }
            if (targetY > 1) {
                placeCondensateBlock(world, tx, targetY, tz);
                return CONDENSE_PLACED;
            }
        }
        return CONDENSE_IN_PROGRESS;
    }

    private static boolean matchesLocalSurface(World world, int x, int y, int z, int mode) {
        if (mode == 0) {
            return world.getBlock(x, y - 1, z).getMaterial().isSolid();
        }
        if (mode == 2) {
            return world.getBlock(x, y + 1, z).getMaterial().isSolid();
        }
        return world.getBlock(x - 1, y, z).getMaterial().isSolid()
                || world.getBlock(x + 1, y, z).getMaterial().isSolid()
                || world.getBlock(x, y, z - 1).getMaterial().isSolid()
                || world.getBlock(x, y, z + 1).getMaterial().isSolid();
    }

    /** 下方已有固体方块或静水水源支撑，放置水块不会形成长距离垂流瀑布。 */
    private static boolean hasWaterOrSolidSupportBelow(World world, int x, int y, int z) {
        if (y <= 1) return true;
        Block below = world.getBlock(x, y - 1, z);
        if (below == null || below == Blocks.air) return false;
        if (below == Blocks.water || below == Blocks.flowing_water) {
            return world.getBlockMetadata(x, y - 1, z) == 0;
        }
        return below.getMaterial().isSolid();
    }

    private static void placeCondensateBlock(World world, int x, int y, int z) {
        // 必须放 Blocks.flowing_water(meta=0) 动态水源而非休眠静水 Blocks.water，落地才会立刻自然流动并自动稳定
        world.setBlock(x, y, z, Blocks.flowing_water, 0, 3);
        world.playSoundEffect(x + 0.5D, y + 0.5D, z + 0.5D,
                "liquid.splash", 0.25F, 0.9F + world.rand.nextFloat() * 0.35F);
    }

    /** 仅允许替换纯空气或非源头浅流水，绝不覆盖任何方块、管道、红石、火把或 TileEntity。 */
    private static boolean isCondensateReplaceable(World world, int x, int y, int z, Block b) {
        if (b == null || b == Blocks.air) return true;
        if (b == Blocks.flowing_water || b == Blocks.water) {
            return world.getBlockMetadata(x, y, z) > 0;
        }
        return false;
    }

    private static void pruneIdleSteamStates(Map<Long, SteamCondenseState> dimMap, long now) {
        Iterator<Map.Entry<Long, SteamCondenseState>> it = dimMap.entrySet().iterator();
        while (it.hasNext()) {
            SteamCondenseState st = it.next().getValue();
            if (st == null || now - st.lastActiveTick > 600L || now < st.lastActiveTick) {
                it.remove();
            }
        }
    }

    /**
     * 排液管「无视风险模式」强排红线高危流体的统一事故结算（供原版与附属 5 款排液管共用）：
     * <ul>
     *   <li>欧罗巴 / 航天版密闭室内：自动激活未激活的密闭室，严格 <b>1:1 mB</b> 排入当前室内大气（绝不加倍防刷）；</li>
     *   <li>室外 / 普通世界：
     *     <ol>
     *       <li>放射性与污染特征按 <b>5 倍</b>释放；</li>
     *       <li>剧毒流体（FT_Toxin / FT_Poison）限频生成原版 {@link EntityMist} 毒雾云（周边上限 3 团防卡服）并追加毒气污染；</li>
     *       <li>强腐蚀流体（FT_Corrosive &gt;= 50）限频酸蚀排口周边安全自然地形（绝不破坏机器/箱子），并按欧罗巴酸海同款机制腐蚀附近玩家护甲（有耐酸防腐覆层先扣覆层）。</li>
     *     </ol>
     *   </li>
     * </ul>
     */
    @SuppressWarnings("unchecked")
    public static void executeIgnoreRiskDrainRelease(
            World world, int mouthX, int mouthY, int mouthZ,
            FluidType type, FluidTank tank, int toSpill) {
        if (world == null || world.isRemote || type == null || type == Fluids.NONE || toSpill <= 0) return;

        long now = world.getTotalWorldTime();

        // 1) 仅气态高危流体在欧罗巴 / 航天版密闭室内按 1:1 mB 排入室内大气；液态（硫酸/水银/核废液等）绝不进大气，直接走下方酸蚀/辐射/毒雾事故惩罚
        if (EuropaRoomAtmosphere.isAtmosphericGasFluid(type)) {
            EuropaRoomAtmosphere room = resolveCachedHazardRoom(world, mouthX, mouthY, mouthZ, now);
            if (room != null && room.injectVentGasUnlimited(type, (float) toSpill)) {
                return;
            }
        }

        // 2) 室外 5 倍辐射与污染
        int amplified = (toSpill > Integer.MAX_VALUE / 5) ? Integer.MAX_VALUE : (toSpill * 5);
        try {
            FluidTrait.onRelease(world, mouthX, mouthY, mouthZ, type, tank, FluidReleaseType.SPILL, amplified);
        } catch (Throwable ignored) {}

        boolean isToxic = type.hasTrait(FT_Toxin.class) || type.hasTrait(FT_Poison.class);
        FT_Corrosive corr = type.getTrait(FT_Corrosive.class);
        boolean isStrongAcid = (corr != null && corr.getRating() >= CORROSIVE_REDLINE_RATING);
        boolean hasPolluting = type.hasTrait(FT_Polluting.class);

        // 补足原版不含 FT_Polluting 的剧毒/强酸污染（如氯气、水银、硫酸、氢氟酸），避免 5×0=0
        if ((isToxic || isStrongAcid) && !hasPolluting) {
            float mult = isToxic ? 2.5F : 1.5F;
            PollutionHandler.incrementPollution(world, mouthX, mouthY, mouthZ,
                    PollutionType.POISON, Fluids.POISON_EXTREME * toSpill * mult);
        }

        // 3) 剧毒流体：每 15 tick 限频释放原版 EntityMist 毒雾云（半径 5 格内最多共存 3 团，彻底防卡服）
        if (isToxic && (now % 15L) == 0L) {
            AxisAlignedBB mistCheck = AxisAlignedBB.getBoundingBox(
                    mouthX - 5.0D, mouthY - 3.0D, mouthZ - 5.0D,
                    mouthX + 6.0D, mouthY + 4.0D, mouthZ + 6.0D);
            List<?> existing = world.getEntitiesWithinAABB(EntityMist.class, mistCheck);
            if (existing == null || existing.size() < 3) {
                EntityMist mist = new EntityMist(world);
                mist.setType(type);
                mist.setPosition(mouthX + 0.5D, Math.max(1.0D, mouthY - 0.5D), mouthZ + 0.5D);
                mist.setArea(6.5F, 3.2F);
                mist.setDuration(180);
                world.spawnEntityInWorld(mist);
            }
        }

        // 4) 强腐蚀流体（>= 50）：限频自然地形酸蚀 + 欧罗巴同款护甲腐蚀（有覆层先扣覆层）
        if (isStrongAcid) {
            if ((now % 10L) == 0L && world.rand.nextInt(3) == 0) {
                corrodeRandomNaturalBlockNear(world, mouthX, mouthY, mouthZ);
            }
            if ((now % 20L) == 0L) {
                AxisAlignedBB box = AxisAlignedBB.getBoundingBox(
                        mouthX - 4.0D, mouthY - 3.0D, mouthZ - 4.0D,
                        mouthX + 5.0D, mouthY + 3.5D, mouthZ + 5.0D);
                List<EntityPlayer> players = world.getEntitiesWithinAABB(EntityPlayer.class, box);
                for (int i = 0; i < players.size(); i++) {
                    BlockAcidNuclearSeawater.applyAcidCorrosionToPlayer(world, players.get(i));
                }
            }
        }
    }

    /** 仅对排口周边安全自然地形执行单格低频酸蚀，严格跳过机器、容器（TileEntity）与坚硬建筑方块。 */
    private static void corrodeRandomNaturalBlockNear(World world, int cx, int cy, int cz) {
        int tx = cx + world.rand.nextInt(5) - 2;
        int ty = cy - world.rand.nextInt(3);
        int tz = cz + world.rand.nextInt(5) - 2;
        if (ty <= 1 || ty >= 254 || !world.blockExists(tx, ty, tz)) return;
        if (world.getTileEntity(tx, ty, tz) != null) return;

        Block b = world.getBlock(tx, ty, tz);
        if (b == null || b == Blocks.air) return;
        float hardness = b.getBlockHardness(world, tx, ty, tz);
        if (hardness < 0.0F || hardness > 2.5F) return;

        if (b == Blocks.grass || b == Blocks.mycelium) {
            world.setBlock(tx, ty, tz, Blocks.dirt, 0, 2);
            world.playSoundEffect(tx + 0.5D, ty + 0.5D, tz + 0.5D, "random.fizz", 0.35F, 0.85F);
        } else if (b == Blocks.stone) {
            world.setBlock(tx, ty, tz, Blocks.cobblestone, 0, 2);
            world.playSoundEffect(tx + 0.5D, ty + 0.5D, tz + 0.5D, "random.fizz", 0.35F, 0.85F);
        } else if (b == Blocks.dirt || b == Blocks.sand || b == Blocks.gravel
                || b == Blocks.clay || b == Blocks.soul_sand || b == Blocks.netherrack
                || b == Blocks.leaves || b == Blocks.leaves2 || b == Blocks.tallgrass
                || b == Blocks.snow_layer || b == Blocks.cobblestone) {
            world.setBlockToAir(tx, ty, tz);
            world.playSoundEffect(tx + 0.5D, ty + 0.5D, tz + 0.5D, "random.fizz", 0.35F, 0.9F);
        }
    }

    /**
     * 高架火炬专项判定（方案 1）：
     * <ul>
     *   <li>燃烧发电分支（{@code doesBurn == true} 且流体带 {@link FT_Flammable}）：完全放行，与普通发电机一视同仁；</li>
     *   <li>纯放空（不发电）分支（{@code doesBurn == false} 或流体不可燃，如全系蒸汽、光气、氯气、气态核废料等）：
     *       凡属受控流体一律零豁免拦截。</li>
     * </ul>
     */
    public static boolean isGasFlareVentBlocked(TileEntityMachineGasFlare flare) {
        if (!isLongProcessActive() || flare == null || flare.tank == null) return false;
        FluidType type = flare.tank.getTankType();
        if (!isControlledFluid(type)) return false;
        if (flare.doesBurn && type.hasTrait(FT_Flammable.class)) return false;
        return true;
    }

    /** 供 ASM 替换高架火炬 {@code updateEntity} 中的 {@code FluidTank.getFill()}：燃烧发电放行，纯放空拦截。 */
    public static int getGasFlareEffectiveFill(Object flareObj, Object tankObj) {
        if (!(tankObj instanceof FluidTank)) return 0;
        FluidTank tank = (FluidTank) tankObj;
        if (flareObj instanceof TileEntityMachineGasFlare && isGasFlareVentBlocked((TileEntityMachineGasFlare) flareObj)) {
            return 0;
        }
        return tank.getFill();
    }

    /** 供 ASM 包装高架火炬 {@code getReceivingTanks()}：燃烧发电放行，纯放空拒收受控流体。 */
    public static Object filterGasFlareReceivingTanks(Object flareObj, Object tanksObj) {
        if (!(tanksObj instanceof FluidTank[])) return tanksObj;
        if (flareObj instanceof TileEntityMachineGasFlare && isGasFlareVentBlocked((TileEntityMachineGasFlare) flareObj)) {
            return FluidTank.EMPTY_ARRAY;
        }
        return tanksObj;
    }

    // ==================== 排放 / 焚毁端 ASM 钩子（零豁免） ====================

    /**
     * 供 ASM 替换原版排液管 / 高架火炬 / 焚毁炉 {@code updateEntity} 中 {@code FluidTank.getFill()}：
     * 若当前流体被长流程禁止排放/焚毁，返回 0 使其在服务端不排放/不焚毁、在客户端不刷假粒子，
     * 同时不影响端口同步与固体物品焚毁。
     */
    public static int getDrainableFill(Object tankObj) {
        if (!(tankObj instanceof FluidTank)) return 0;
        FluidTank tank = (FluidTank) tankObj;
        if (isDisposalBlocked(tank.getTankType())) {
            return 0;
        }
        return tank.getFill();
    }

    /**
     * 供 ASM 包装原版排液管 / 高架火炬 / 焚毁炉 {@code getReceivingTanks()}：
     * 长流程下拒绝从管道接收受控流体（零豁免）。
     */
    public static Object filterDisposalReceivingTanks(Object tanksObj) {
        if (!(tanksObj instanceof FluidTank[])) return tanksObj;
        return filterReceivingTanks((FluidTank[]) tanksObj);
    }

    /** 过滤排液/排放设备的接收储罐列表：移除被长流程禁止排放的流体罐（零豁免）。 */
    public static FluidTank[] filterReceivingTanks(FluidTank[] tanks) {
        if (!isLongProcessActive() || tanks == null || tanks.length == 0) return tanks;
        boolean anyBlocked = false;
        for (int i = 0; i < tanks.length; i++) {
            FluidTank t = tanks[i];
            if (t != null && isControlledFluid(t.getTankType())) {
                anyBlocked = true;
                break;
            }
        }
        if (!anyBlocked) return tanks;
        if (tanks.length == 1) return FluidTank.EMPTY_ARRAY;

        List<FluidTank> kept = new ArrayList<FluidTank>(tanks.length);
        for (int i = 0; i < tanks.length; i++) {
            FluidTank t = tanks[i];
            if (t != null && !isControlledFluid(t.getTankType())) {
                kept.add(t);
            }
        }
        return kept.isEmpty() ? FluidTank.EMPTY_ARRAY : kept.toArray(new FluidTank[kept.size()]);
    }

    // ==================== 控制包上下文包装（ASM 1 指令替换） ====================

    /**
     * 供 ASM 替换 {@code NBTControlPacket$Handler.onMessage} 中的 {@code tile.receiveControl(p, nbt)}，
     * 为同步执行链上的配方切换提供玩家与方块坐标上下文。
     */
    public static void dispatchReceiveControl(Object tileObj, Object playerObj, Object nbtObj) {
        if (!(tileObj instanceof IControlReceiver)) return;
        EntityPlayer player = (playerObj instanceof EntityPlayer) ? (EntityPlayer) playerObj : null;
        TileEntity te = (tileObj instanceof TileEntity) ? (TileEntity) tileObj : null;
        NBTTagCompound nbt = (nbtObj instanceof NBTTagCompound) ? (NBTTagCompound) nbtObj : null;

        pushControlContext(player, te);
        try {
            ((IControlReceiver) tileObj).receiveControl(player, nbt);
        } finally {
            popControlContext();
        }
    }

    private static void pushControlContext(EntityPlayer player, TileEntity tile) {
        Deque<ControlContext> stack = CONTROL_STACK.get();
        if (stack == null) {
            stack = new ArrayDeque<ControlContext>(4);
            CONTROL_STACK.set(stack);
        }
        stack.push(new ControlContext(player, tile));
    }

    private static void popControlContext() {
        Deque<ControlContext> stack = CONTROL_STACK.get();
        if (stack != null) {
            if (!stack.isEmpty()) stack.pop();
            if (stack.isEmpty()) CONTROL_STACK.remove();
        }
    }

    private static ControlContext peekControlContext() {
        Deque<ControlContext> stack = CONTROL_STACK.get();
        return (stack != null && !stack.isEmpty()) ? stack.peek() : null;
    }

    /** 记录或清理某储罐组的创造模式 GUI 打开态（仅服务端调用）。 */
    public static void markTankGuiAccess(FluidTank[] tanks, EntityPlayer player) {
        if (tanks == null || tanks.length == 0 || player == null) return;
        boolean creative = player.capabilities.isCreativeMode;
        for (int i = 0; i < tanks.length; i++) {
            FluidTank t = tanks[i];
            if (t == null) continue;
            if (creative) {
                CREATIVE_GUI_TANKS.put(t, new WeakReference<EntityPlayer>(player));
            } else {
                CREATIVE_GUI_TANKS.remove(t);
            }
        }
    }

    /** 当前储罐是否正处于创造模式玩家的 GUI 操作上下文中。 */
    public static boolean isTankCreativeGuiExempt(FluidTank tank) {
        if (tank == null) return false;
        WeakReference<EntityPlayer> ref = CREATIVE_GUI_TANKS.get(tank);
        if (ref == null) return false;
        EntityPlayer p = ref.get();
        if (p == null || p.isDead || !p.capabilities.isCreativeMode || p.openContainer == p.inventoryContainer) {
            CREATIVE_GUI_TANKS.remove(tank);
            return false;
        }
        return true;
    }

    public static boolean isCreativePlayer(EntityPlayer player) {
        return player != null && player.capabilities.isCreativeMode;
    }

    // ==================== GUI 识别码槽位拦截（FluidTank.setType ASM 钩子） ====================

    /**
     * 供 ASM 插入 {@code FluidTank.setType(int in, int out, ItemStack[] slots)} 入口：
     * 长流程下，若储罐当前装着受控流体且即将换型：
     * <ul>
     *   <li>存量 &gt;= 100 mB：拒绝换型并保留原流体与识别码；</li>
     *   <li>存量 &lt; 100 mB：放行清空（若在已知坐标上下文且为红线高危，按实量原地泄露）。</li>
     * </ul>
     */
    public static boolean allowFluidTankSetType(Object tankObj, int in, int out, Object slotsObj) {
        if (!isLongProcessActive()) return true;
        if (!(tankObj instanceof FluidTank) || !(slotsObj instanceof ItemStack[])) return true;

        FluidTank tank = (FluidTank) tankObj;
        // 创造模式玩家通过控制包或打开 GUI 槽位换型：直接放行且无泄露惩罚
        ControlContext ctx = peekControlContext();
        if ((ctx != null && isCreativePlayer(ctx.player)) || isTankCreativeGuiExempt(tank)) {
            return true;
        }

        ItemStack[] slots = (ItemStack[]) slotsObj;
        if (in < 0 || in >= slots.length) return true;
        ItemStack inStack = slots[in];
        if (inStack == null || !(inStack.getItem() instanceof IItemFluidIdentifier)) return true;
        if (in != out && (out < 0 || out >= slots.length || slots[out] != null)) return true;

        FluidType newType = ((IItemFluidIdentifier) inStack.getItem()).getType(null, 0, 0, 0, inStack);
        if (newType == null) newType = Fluids.NONE;

        FluidType curType = tank.getTankType();
        if (curType == null || curType == Fluids.NONE || curType == newType) return true;
        if (!isControlledFluid(curType)) return true;

        int fill = tank.getFill();
        if (fill <= 0) return true;

        if (fill >= RESIDUE_EXEMPT_MB) {
            return false;
        }

        // < 100 mB 微量残液豁免：若有坐标上下文且为红线高危，按实量原地触发泄露
        if (ctx != null && ctx.tile != null && ctx.tile.getWorldObj() != null && !ctx.tile.getWorldObj().isRemote) {
            if (isRedlineHazardousFluid(curType)) {
                releaseHazardousSpill(ctx.tile.getWorldObj(), ctx.tile.xCoord, ctx.tile.yCoord, ctx.tile.zCoord, curType, tank, fill);
            }
        }
        return true;
    }

    // ==================== 原版通用机器切配方拦截（ModuleMachineBase.setRecipe ASM 钩子） ====================

    /**
     * 供 ASM 插入 {@code ModuleMachineBase.setRecipe(String name, boolean ror)} 入口：
     * 原子预检该模块输入/输出储罐是否会因切换配方而被清零受控流体。
     * 绝不在底层 {@code setupTanks} 静默拦截，彻底杜绝新配方配旧流体的刷流体漏洞。
     */
    public static boolean allowModuleSetRecipe(Object moduleObj, String newRecipeName) {
        if (!isLongProcessActive()) return true;
        if (!(moduleObj instanceof ModuleMachineBase)) return true;

        ModuleMachineBase mod = (ModuleMachineBase) moduleObj;
        String oldName = mod.getRecipeName();
        if (oldName != null && oldName.equals(newRecipeName)) return true;

        GenericRecipes<?> recipeSet = mod.getRecipeSet();
        GenericRecipe newRec = (recipeSet != null && newRecipeName != null)
                ? (GenericRecipe) recipeSet.recipeNameMap.get(newRecipeName)
                : null;
        // setupTanks(null) 不会清罐，安全放行
        if (newRec == null) return true;

        ControlContext ctx = peekControlContext();
        EntityPlayer player = (ctx != null) ? ctx.player : null;
        // 创造模式切换配方全面豁免，无拦截也无残液泄露惩罚
        if (isCreativePlayer(player)) return true;

        World world = (ctx != null && ctx.tile != null) ? ctx.tile.getWorldObj() : null;
        int x = (ctx != null && ctx.tile != null) ? ctx.tile.xCoord : 0;
        int y = (ctx != null && ctx.tile != null) ? ctx.tile.yCoord : 0;
        int z = (ctx != null && ctx.tile != null) ? ctx.tile.zCoord : 0;

        // Pass 1：原子校验，任一受控储罐存量 >= 100 mB 且将被新配方清空，则整体拒绝切换
        FluidTank blocked = findBlockedTankForRecipe(mod.inputTanks, newRec.inputFluid);
        if (blocked == null) {
            blocked = findBlockedTankForRecipe(mod.outputTanks, newRec.outputFluid);
        }
        if (blocked != null) {
            notifyBlockedRecipeSwitch(player, blocked.getTankType());
            return false;
        }

        // Pass 2：即将清空的受控储罐全部 < 100 mB（微量残液豁免），红线高危按实量原地泄露
        if (world != null && !world.isRemote) {
            spillResidueForRecipe(world, x, y, z, mod.inputTanks, newRec.inputFluid);
            spillResidueForRecipe(world, x, y, z, mod.outputTanks, newRec.outputFluid);
        }
        return true;
    }

    private static FluidTank findBlockedTankForRecipe(FluidTank[] tanks, FluidStack[] expected) {
        if (tanks == null) return null;
        for (int i = 0; i < tanks.length; i++) {
            FluidTank t = tanks[i];
            if (t == null || t.getFill() < RESIDUE_EXEMPT_MB) continue;
            FluidType cur = t.getTankType();
            if (!isControlledFluid(cur)) continue;
            if (willTankBeClearedBy(t, (expected != null && i < expected.length) ? expected[i] : null)) {
                return t;
            }
        }
        return null;
    }

    private static void spillResidueForRecipe(World world, int x, int y, int z, FluidTank[] tanks, FluidStack[] expected) {
        if (tanks == null) return;
        for (int i = 0; i < tanks.length; i++) {
            FluidTank t = tanks[i];
            if (t == null) continue;
            int fill = t.getFill();
            if (fill <= 0 || fill >= RESIDUE_EXEMPT_MB) continue;
            FluidType cur = t.getTankType();
            if (!isRedlineHazardousFluid(cur)) continue;
            if (willTankBeClearedBy(t, (expected != null && i < expected.length) ? expected[i] : null)) {
                releaseHazardousSpill(world, x, y, z, cur, t, fill);
            }
        }
    }

    private static boolean willTankBeClearedBy(FluidTank tank, FluidStack target) {
        if (target == null) return true;
        return tank.getTankType() != target.type || tank.getPressure() != target.pressure;
    }

    // ==================== 附属机器 / 右键事件通用原子校验工具 ====================

    /**
     * 校验单个储罐切换目标类型（用于右键流体识别码、附属多方块换型等）。
     *
     * @return true 允许本次换型（若为 &lt;100 mB 红线高危残液已触发原地泄露）；false 拦截并已提示玩家
     */
    public static boolean checkAndHandleTankTypeChange(
            World world, int x, int y, int z, EntityPlayer player,
            FluidTank tank, FluidType nextType, boolean notifyOnBlock) {
        if (!isLongProcessActive() || tank == null) return true;
        if (isCreativePlayer(player) || isTankCreativeGuiExempt(tank)) return true;
        FluidType cur = tank.getTankType();
        if (nextType == null) nextType = Fluids.NONE;
        if (cur == null || cur == Fluids.NONE || cur == nextType) return true;
        if (!isControlledFluid(cur)) return true;

        int fill = tank.getFill();
        if (fill <= 0) return true;

        if (fill >= RESIDUE_EXEMPT_MB) {
            if (notifyOnBlock) {
                notifyBlockedFluidIdChange(player, cur);
            }
            return false;
        }

        if (world != null && !world.isRemote && isRedlineHazardousFluid(cur)) {
            releaseHazardousSpill(world, x, y, z, cur, tank, fill);
        }
        return true;
    }

    /**
     * 校验一组储罐的整体重置/清罐操作（例如大型催化化工厂切模式、蒸馏塔切工艺等）。
     *
     * @return true 允许本次操作（&lt;100 mB 红线残液已按实量触发原地泄露）；false 拦截并已提示玩家
     */
    public static boolean checkAndHandleTanksReset(
            World world, int x, int y, int z, EntityPlayer player, FluidTank... tanks) {
        return checkAndHandleTanksReset(world, x, y, z, player, tanks, null);
    }

    /**
     * 跨两组储罐（如 inputTanks + outputTanks）的一次性原子校验：
     * 先检查全部储罐是否命中 &gt;= 100 mB 拦截线，全部通过后才对 &lt; 100 mB 的红线残液触发原地泄露。
     */
    public static boolean checkAndHandleTanksReset(
            World world, int x, int y, int z, EntityPlayer player, FluidTank[] groupA, FluidTank[] groupB) {
        if (!isLongProcessActive()) return true;
        if (isCreativePlayer(player)) return true;

        FluidTank blocked = findBlockedResetTank(groupA);
        if (blocked == null) blocked = findBlockedResetTank(groupB);
        if (blocked != null) {
            notifyBlockedRecipeSwitch(player, blocked.getTankType());
            return false;
        }

        if (world != null && !world.isRemote) {
            spillResetResidue(world, x, y, z, groupA);
            spillResetResidue(world, x, y, z, groupB);
        }
        return true;
    }

    private static FluidTank findBlockedResetTank(FluidTank[] tanks) {
        if (tanks == null) return null;
        for (int i = 0; i < tanks.length; i++) {
            FluidTank t = tanks[i];
            if (t == null || t.getFill() < RESIDUE_EXEMPT_MB) continue;
            if (isControlledFluid(t.getTankType())) {
                return t;
            }
        }
        return null;
    }

    private static void spillResetResidue(World world, int x, int y, int z, FluidTank[] tanks) {
        if (tanks == null) return;
        for (int i = 0; i < tanks.length; i++) {
            FluidTank t = tanks[i];
            if (t == null) continue;
            int fill = t.getFill();
            if (fill > 0 && fill < RESIDUE_EXEMPT_MB && isRedlineHazardousFluid(t.getTankType())) {
                releaseHazardousSpill(world, x, y, z, t.getTankType(), t, fill);
            }
        }
    }

    // ==================== 原地泄露效果与提示 ====================

    private static EuropaRoomAtmosphere findOrActivateSealedRoom(World world, int x, int y, int z) {
        return findOrActivateSealedRoom(world, x, y, z, true);
    }

    /**
     * 查找当前坐标所属的多组分密闭室（覆盖原版欧罗巴及航天版全维度）；
     * 若处于严格六向密闭但尚未激活的空间内，立即按需触发密闭室激活并返回该气池。
     *
     * @param bypassCooldown {@code true} 用于低频一次性操作（残液清空/破坏机器），忽略历史负缓存；
     *                       {@code false} 用于持续每刻排放（无视风险排液管），启用 5 秒负缓存防室外反复 BFS。
     */
    private static EuropaRoomAtmosphere findOrActivateSealedRoom(World world, int x, int y, int z, boolean bypassCooldown) {
        if (world == null || world.isRemote || !EuropaCleanRoomManager.isMultiGasSystemEnabled(world)) {
            return null;
        }
        // 1) 优先精确命中已激活气池：先查本体格，再查相邻非气密空气格（优先上方）
        EuropaRoomAtmosphere room = EuropaCleanRoomManager.getRoomAtmosphereExactCell(world, x, y, z);
        if (room != null) return room;

        if (y + 1 < 254 && world.blockExists(x, y + 1, z) && !EuropaCleanRoomManager.isAirtightBarrier(world, x, y + 1, z)) {
            room = EuropaCleanRoomManager.getRoomAtmosphereExactCell(world, x, y + 1, z);
            if (room != null) return room;
        }
        for (int i = 0; i < ForgeDirection.VALID_DIRECTIONS.length; i++) {
            ForgeDirection dir = ForgeDirection.VALID_DIRECTIONS[i];
            if (dir == ForgeDirection.UP) continue;
            int nx = x + dir.offsetX;
            int ny = y + dir.offsetY;
            int nz = z + dir.offsetZ;
            if (ny > 1 && ny < 254 && world.blockExists(nx, ny, nz)
                    && !EuropaCleanRoomManager.isAirtightBarrier(world, nx, ny, nz)) {
                room = EuropaCleanRoomManager.getRoomAtmosphereExactCell(world, nx, ny, nz);
                if (room != null) return room;
            }
        }

        // 2) 未命中已激活气池时，仅选取唯一首选非气密空气格执行按需激活（绝不连扫 7 格跨粗网格边界连发多次 BFS）
        long cooldown = bypassCooldown ? 0L : 100L;
        if (y > 1 && y < 253 && world.blockExists(x, y, z) && !EuropaCleanRoomManager.isAirtightBarrier(world, x, y, z)) {
            return EuropaCleanRoomManager.tryActivateRoomAt(world, x, y, z, cooldown);
        }
        if (y + 1 > 1 && y + 1 < 253 && world.blockExists(x, y + 1, z)
                && !EuropaCleanRoomManager.isAirtightBarrier(world, x, y + 1, z)) {
            return EuropaCleanRoomManager.tryActivateRoomAt(world, x, y + 1, z, cooldown);
        }
        for (int i = 0; i < ForgeDirection.VALID_DIRECTIONS.length; i++) {
            ForgeDirection dir = ForgeDirection.VALID_DIRECTIONS[i];
            if (dir == ForgeDirection.UP) continue;
            int nx = x + dir.offsetX;
            int ny = y + dir.offsetY;
            int nz = z + dir.offsetZ;
            if (ny > 1 && ny < 253 && world.blockExists(nx, ny, nz)
                    && !EuropaCleanRoomManager.isAirtightBarrier(world, nx, ny, nz)) {
                return EuropaCleanRoomManager.tryActivateRoomAt(world, nx, ny, nz, cooldown);
            }
        }
        return null;
    }

    /**
     * 红线高危流体原地 SPILL 泄露（按实际 mB 结算）：
     * 在欧罗巴或航天版的密闭空间内，自动激活未激活的密闭室并按 1:1 mB 直接排入当前室内大气；
     * 室外或非多组分世界照常走 HBM 原生 {@code FluidTrait.onRelease(..., SPILL)}。
     */
    public static void releaseHazardousSpill(World world, int x, int y, int z, FluidType type, FluidTank tank, int amountMb) {
        if (world == null || world.isRemote || type == null || type == Fluids.NONE || amountMb <= 0) return;
        try {
            // 仅气态高危流体在密闭室内排入大气；液态残液/破罐直接走 HBM 原生 SPILL 泄露
            if (EuropaRoomAtmosphere.isAtmosphericGasFluid(type)) {
                EuropaRoomAtmosphere room = findOrActivateSealedRoom(world, x, y, z);
                if (room != null && room.injectVentGasUnlimited(type, (float) amountMb)) {
                    return;
                }
            }
            FluidTrait.onRelease(world, x, y, z, type, tank, FluidReleaseType.SPILL, amountMb);
        } catch (Throwable ignored) {
            // 防止某些第三方/航天版自定义 FluidTrait 异常导致崩溃
        }
    }

    /**
     * 非保液机器被生存模式破坏时，罐内蒸汽原地喷发：
     * 在欧罗巴或航天版密闭空间内会同步激活密闭室并按 1:1 mB 注入室内蒸汽池，同时播放音效与周边轻微烫伤（不破坏方块）。
     */
    @SuppressWarnings("unchecked")
    public static void releaseSteamBurst(World world, int x, int y, int z, FluidType type, int amountMb) {
        if (world == null || world.isRemote || amountMb <= 0) return;
        try {
            EuropaRoomAtmosphere room = findOrActivateSealedRoom(world, x, y, z);
            if (room != null && type != null && type != Fluids.NONE) {
                room.injectVentGasUnlimited(type, (float) amountMb);
            }
        } catch (Throwable ignored) {}
        world.playSoundEffect(x + 0.5D, y + 0.5D, z + 0.5D, "random.fizz",
                Math.min(2.0F, 0.6F + amountMb / 8_000F), 0.75F + world.rand.nextFloat() * 0.35F);

        // 根据蒸汽温度与存量缩放灼伤范围与伤害，不破坏任何方块
        float baseDmg = 1.5F;
        if (type == Fluids.HOTSTEAM) baseDmg = 2.5F;
        else if (type == Fluids.SUPERHOTSTEAM) baseDmg = 3.5F;
        else if (type == Fluids.ULTRAHOTSTEAM) baseDmg = 5.0F;
        else if (type == Fluids.SPENTSTEAM) baseDmg = 1.0F;

        float scale = Math.min(2.0F, Math.max(0.35F, (float) Math.sqrt(amountMb / 1_000.0D)));
        float dmg = baseDmg * scale;
        double radius = Math.min(4.5D, 2.0D + Math.log10(Math.max(10, amountMb)) * 0.6D);

        AxisAlignedBB box = AxisAlignedBB.getBoundingBox(
                x + 0.5D - radius, y + 0.5D - radius, z + 0.5D - radius,
                x + 0.5D + radius, y + 0.5D + radius, z + 0.5D + radius);
        List<EntityLivingBase> entities = world.getEntitiesWithinAABB(EntityLivingBase.class, box);
        for (int i = 0; i < entities.size(); i++) {
            EntityLivingBase living = entities.get(i);
            if (living instanceof EntityPlayer && ((EntityPlayer) living).capabilities.isCreativeMode) continue;
            living.attackEntityFrom(DamageSource.inFire, dmg);
        }
    }

    public static void notifyBlockedFluidIdChange(EntityPlayer player, FluidType fluid) {
        sendThrottled(player, "mnga.longprocess.block.fluid_id", fluid);
    }

    public static void notifyBlockedRecipeSwitch(EntityPlayer player, FluidType fluid) {
        sendThrottled(player, "mnga.longprocess.block.recipe_switch", fluid);
    }

    public static void notifyDisposalWarning(EntityPlayer player, FluidType fluid) {
        sendThrottled(player, "mnga.longprocess.warn.disposal_blocked", fluid);
    }

    private static void sendThrottled(EntityPlayer player, String langKey, FluidType fluid) {
        if (player == null || player.worldObj == null || player.worldObj.isRemote || fluid == null) return;
        long now = player.worldObj.getTotalWorldTime();
        Long last = LAST_NOTICE_TICK.get(player);
        if (last != null && now - last.longValue() < CHAT_COOLDOWN_TICKS && now >= last.longValue()) {
            return;
        }
        LAST_NOTICE_TICK.put(player, Long.valueOf(now));
        ChatComponentTranslation msg = new ChatComponentTranslation(
                langKey,
                new ChatComponentTranslation(fluid.getConditionalName()));
        msg.setChatStyle(new ChatStyle().setColor(EnumChatFormatting.RED));
        player.addChatComponentMessage(msg);
    }
}
