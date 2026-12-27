package com.makentmgreatagain.hook;

import java.util.HashSet;
import java.util.Set;

import com.hbm.blocks.BlockDummyable;
import com.hbm.inventory.fluid.FluidType;
import com.hbm.inventory.fluid.Fluids;
import com.hbm.inventory.fluid.tank.FluidTank;
import com.hbm.items.ModItems;
import com.hbm.items.machine.IItemFluidIdentifier;
import com.hbm.tileentity.IPersistentNBT;
import com.hbm.tileentity.machine.TileEntityMachineAnnihilator;
import com.hbm.tileentity.machine.TileEntityMachineDrain;
import com.hbm.tileentity.machine.oil.TileEntityMachineGasFlare;
import com.makentmgreatagain.tileentity.TileEntityAdjustableVent;
import com.makentmgreatagain.tileentity.TileEntityFluidCooler;
import com.makentmgreatagain.tileentity.TileEntityHeatexReborn;

import api.hbm.fluidmk2.IFluidUserMK2;
import cpw.mods.fml.common.eventhandler.Event;
import cpw.mods.fml.common.eventhandler.EventPriority;
import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import net.minecraft.block.Block;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.ChatComponentTranslation;
import net.minecraft.util.ChatStyle;
import net.minecraft.util.EnumChatFormatting;
import net.minecraft.world.World;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.event.world.BlockEvent;

/**
 * 长流程模式流体防护事件处理器（挂在 {@code MinecraftForge.EVENT_BUS}）：
 * <ol>
 *   <li><b>手持流体识别码右键切换防清空</b>：覆盖所有实现 {@link IFluidUserMK2} 的原版/附属储罐与机器，
 *       自动解析 {@link BlockDummyable} 多方块核心，拦截 &gt;= 100 mB 受控流体清空，对 &lt; 100 mB 红线残液触发实量泄露；
 *       对排液管/高架火炬/焚毁炉设为受控流体时额外给出清晰警告。</li>
 *   <li><b>非保液机器生存破坏原地泄露兜底</b>：
 *       <ul>
 *         <li>创造模式玩家一律豁免；</li>
 *         <li>实现 {@link IPersistentNBT} 的保液储罐/流体桶（流体桶、储罐、巨尻-9000、重型反物质储罐、大型储罐、锆钛储液桶等）
 *             破坏后会把内部流体完整写入掉落物 NBT，<b>绝不触发原地泄露</b>；</li>
 *         <li>仅对破坏后会丢失流体的普通机器，按多方块核心去重后对残留受控流体按实量触发原地泄露。</li>
 *       </ul>
 *   </li>
 * </ol>
 */
public final class LongProcessFluidEventHandler {

    /** 同一 tick 内多方块核心破坏去重，防止代理方块联动拆解触发重复泄露。 */
    private long lastBreakTick = Long.MIN_VALUE;
    private final Set<String> brokenCoresThisTick = new HashSet<String>();

    @SubscribeEvent(priority = EventPriority.HIGH)
    public void onRightClickBlockWithFluidId(PlayerInteractEvent event) {
        if (event.action != PlayerInteractEvent.Action.RIGHT_CLICK_BLOCK) return;
        if (!LongProcessFluidHook.isLongProcessActive()) return;

        EntityPlayer player = event.entityPlayer;
        World world = event.world;
        if (player == null || world == null) return;

        // 区分真实世界右键与 HBM NBTControlPacket 触发的合成 PlayerInteractEvent：
        // 打开机器 GUI 时点击按钮不应被手持识别码误拦。
        if (player.openContainer != player.inventoryContainer) return;

        ItemStack held = player.getHeldItem();
        TileEntity coreTe = resolveCoreTile(world, event.x, event.y, event.z);
        if (!(coreTe instanceof IFluidUserMK2)) return;

        // 手持 HBM「管道扳手」（兼容 Archineer扳手）右键任意排液管：切换「无视风险模式」
        // 可调节排液管要求 Shift+右键（普通右键留给开 GUI）；普通排液管（原版/不可调）直接右键或 Shift+右键均可切换
        if (isPipeWrench(held)
                && (coreTe instanceof TileEntityMachineDrain
                        || coreTe instanceof com.makentmgreatagain.tileentity.TileEntityMachineDrain)) {
            boolean needSneak = (coreTe instanceof com.makentmgreatagain.tileentity.TileEntityMachineDrain)
                    && ((com.makentmgreatagain.tileentity.TileEntityMachineDrain) coreTe).isAdjustable();
            if (!needSneak || player.isSneaking()) {
                if (!world.isRemote) {
                    boolean enabled;
                    if (coreTe instanceof com.makentmgreatagain.tileentity.TileEntityMachineDrain) {
                        com.makentmgreatagain.tileentity.TileEntityMachineDrain addonDrain =
                                (com.makentmgreatagain.tileentity.TileEntityMachineDrain) coreTe;
                        addonDrain.ignoreRiskMode = !addonDrain.ignoreRiskMode;
                        addonDrain.steamWaterlogged = false;
                        addonDrain.markChanged();
                        enabled = addonDrain.ignoreRiskMode;
                    } else {
                        enabled = IgnoreRiskDrainRegistry.toggleVanillaDrainIgnoreRisk(
                                world, coreTe.xCoord, coreTe.yCoord, coreTe.zCoord);
                    }
                    LongProcessFluidHook.clearSteamCondenseState(world, coreTe.xCoord, coreTe.yCoord, coreTe.zCoord);
                    world.playSoundEffect(coreTe.xCoord + 0.5D, coreTe.yCoord + 0.5D, coreTe.zCoord + 0.5D,
                            "random.anvil_land", 0.35F, enabled ? 0.65F : 1.15F);
                    ChatComponentTranslation msg = new ChatComponentTranslation(
                            enabled ? "mnga.longprocess.ignore_risk.enabled" : "mnga.longprocess.ignore_risk.disabled");
                    msg.setChatStyle(new ChatStyle()
                            .setColor(enabled ? EnumChatFormatting.RED : EnumChatFormatting.GREEN)
                            .setBold(Boolean.valueOf(enabled)));
                    player.addChatComponentMessage(msg);
                    event.setCanceled(true);
                } else {
                    // MC 1.7.10 客户端绝不能 setCanceled(true)，否则会掐断 C08 右键封包导致服务端收不到点击
                    event.useBlock = Event.Result.DENY;
                    event.useItem = Event.Result.DENY;
                    player.swingItem();
                }
                return;
            }
        }

        // 记录 GUI 打开者身份：创造模式打开流体桶/储罐/机器 GUI 时放行识别码槽位切换（生存打开则立刻清除旧记录；未开 GUI 时自动失效）
        if (!world.isRemote) {
            LongProcessFluidHook.markTankGuiAccess(((IFluidUserMK2) coreTe).getAllTanks(), player);
        }
        if (held == null || !(held.getItem() instanceof IItemFluidIdentifier)) return;

        // 创造模式手持流体识别码右键切换全面豁免，无拦截也无泄露惩罚
        if (player.capabilities.isCreativeMode) return;

        FluidType nextType = ((IItemFluidIdentifier) held.getItem()).getType(world, event.x, event.y, event.z, held);
        if (nextType == null) nextType = Fluids.NONE;

        FluidTank targetTank = resolveRightClickTargetTank(coreTe, player.isSneaking());
        if (targetTank == null) return;

        // 先检查是否试图一键清空当前罐内的受控流体（>= 100 mB 拦，1..99 mB 红线实量泄露）
        if (!LongProcessFluidHook.checkAndHandleTankTypeChange(
                world, coreTe.xCoord, coreTe.yCoord, coreTe.zCoord, player, targetTank, nextType, true)) {
            if (!world.isRemote) {
                event.setCanceled(true);
            } else {
                event.useBlock = Event.Result.DENY;
                event.useItem = Event.Result.DENY;
            }
            return;
        }

        // 若目标方块是排放/焚毁端且玩家正要将其设为受控流体，允许切型但即时提醒“长流程禁止排放”
        // （高架火炬若流体可燃且开启燃烧发电，属正常发电，不误报）
        if (!world.isRemote && willBlockOnDisposalMachine(coreTe, nextType)) {
            LongProcessFluidHook.notifyDisposalWarning(player, nextType);
        }
    }

    @SubscribeEvent(priority = EventPriority.LOW)
    public void onBlockBreak(BlockEvent.BreakEvent event) {
        if (event.isCanceled()) return;

        World world = event.world;
        if (world == null || world.isRemote) return;

        TileEntity coreTe = resolveCoreTile(world, event.x, event.y, event.z);
        if (!(coreTe instanceof IFluidUserMK2)) return;

        // 破坏排液管时立即清理其无视风险模式坐标与蒸汽凝水状态（无论长流程开关、创造还是生存）
        if (coreTe instanceof TileEntityMachineDrain) {
            IgnoreRiskDrainRegistry.removeVanillaDrain(world, coreTe.xCoord, coreTe.yCoord, coreTe.zCoord);
            LongProcessFluidHook.clearSteamCondenseState(world, coreTe.xCoord, coreTe.yCoord, coreTe.zCoord);
        } else if (coreTe instanceof com.makentmgreatagain.tileentity.TileEntityMachineDrain) {
            LongProcessFluidHook.clearSteamCondenseState(world, coreTe.xCoord, coreTe.yCoord, coreTe.zCoord);
        }

        if (!LongProcessFluidHook.isLongProcessActive()) return;

        EntityPlayer player = event.getPlayer();
        // 创造模式拆厂豁免原地泄露，避免测试/管理员炸毁基地
        if (player != null && player.capabilities.isCreativeMode) return;

        // 保液储罐 / 流体桶（实现 IPersistentNBT）：破坏后流体完整保留在掉落物 NBT 中，绝不触发原地泄露
        if (coreTe instanceof IPersistentNBT) return;

        long now = world.getTotalWorldTime();
        if (now != lastBreakTick) {
            lastBreakTick = now;
            brokenCoresThisTick.clear();
        }
        String coreKey = world.provider.dimensionId + ":" + coreTe.xCoord + ":" + coreTe.yCoord + ":" + coreTe.zCoord;
        if (!brokenCoresThisTick.add(coreKey)) return;

        FluidTank[] tanks = ((IFluidUserMK2) coreTe).getAllTanks();
        if (tanks == null || tanks.length == 0) return;

        int totalSteamMb = 0;
        FluidType hottestSteam = null;
        for (int i = 0; i < tanks.length; i++) {
            FluidTank t = tanks[i];
            if (t == null) continue;
            int fill = t.getFill();
            if (fill <= 0) continue;
            FluidType ft = t.getTankType();
            if (!LongProcessFluidHook.isControlledFluid(ft)) continue;

            if (LongProcessFluidHook.isRedlineHazardousFluid(ft)) {
                LongProcessFluidHook.releaseHazardousSpill(world, coreTe.xCoord, coreTe.yCoord, coreTe.zCoord, ft, t, fill);
                t.setFill(0);
            } else if (LongProcessFluidHook.isSteamFluid(ft)) {
                totalSteamMb += fill;
                hottestSteam = pickHotterSteam(hottestSteam, ft);
                t.setFill(0);
            }
        }

        if (totalSteamMb > 0) {
            LongProcessFluidHook.releaseSteamBurst(world, coreTe.xCoord, coreTe.yCoord, coreTe.zCoord, hottestSteam, totalSteamMb);
        }
    }

    private static FluidType pickHotterSteam(FluidType a, FluidType b) {
        if (a == null) return b;
        if (b == null) return a;
        return b.temperature > a.temperature ? b : a;
    }

    private static TileEntity resolveCoreTile(World world, int x, int y, int z) {
        Block block = world.getBlock(x, y, z);
        if (block instanceof BlockDummyable) {
            int[] core = ((BlockDummyable) block).findCore(world, x, y, z);
            if (core != null && core.length >= 3) {
                return world.getTileEntity(core[0], core[1], core[2]);
            }
        }
        return world.getTileEntity(x, y, z);
    }

    private static FluidTank resolveRightClickTargetTank(TileEntity coreTe, boolean sneaking) {
        if (coreTe instanceof TileEntityHeatexReborn) {
            // 集成式换热加热器：潜行右键外壳切被加热流体（tanks[2]），非潜行打开 GUI
            if (!sneaking) return null;
            FluidTank[] tanks = ((TileEntityHeatexReborn) coreTe).tanks;
            return (tanks != null && tanks.length > 2) ? tanks[2] : null;
        }
        if (coreTe instanceof TileEntityFluidCooler) {
            // 流体冷却机：潜行右键切冷却剂（tanks[0]），非潜行打开 GUI
            if (!sneaking) return null;
            FluidTank[] tanks = ((TileEntityFluidCooler) coreTe).tanks;
            return (tanks != null && tanks.length > 0) ? tanks[0] : null;
        }
        FluidTank[] all = ((IFluidUserMK2) coreTe).getAllTanks();
        if (all == null || all.length == 0) return null;
        return all[0];
    }

    private static boolean isPipeWrench(ItemStack stack) {
        if (stack == null || stack.getItem() == null) return false;
        Item it = stack.getItem();
        return it == ModItems.wrench || it == ModItems.wrench_archineer;
    }

    private static boolean willBlockOnDisposalMachine(TileEntity te, FluidType nextType) {
        if (!LongProcessFluidHook.isControlledFluid(nextType)) return false;
        if (te instanceof TileEntityMachineGasFlare) {
            TileEntityMachineGasFlare flare = (TileEntityMachineGasFlare) te;
            return !(flare.doesBurn && nextType.hasTrait(com.hbm.inventory.fluid.trait.FT_Flammable.class));
        }
        if (te instanceof com.makentmgreatagain.tileentity.TileEntityMachineDrain) {
            com.makentmgreatagain.tileentity.TileEntityMachineDrain d =
                    (com.makentmgreatagain.tileentity.TileEntityMachineDrain) te;
            return LongProcessFluidHook.isDrainFluidBlocked(nextType, d.ignoreRiskMode);
        }
        if (te instanceof TileEntityMachineDrain) {
            boolean ignoreRisk = IgnoreRiskDrainRegistry.isVanillaDrainIgnoreRisk(
                    te.getWorldObj(), te.xCoord, te.yCoord, te.zCoord);
            return LongProcessFluidHook.isDrainFluidBlocked(nextType, ignoreRisk);
        }
        return te instanceof TileEntityMachineAnnihilator
                || te instanceof TileEntityAdjustableVent;
    }
}
