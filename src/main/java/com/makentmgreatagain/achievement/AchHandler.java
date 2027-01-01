package com.makentmgreatagain.achievement;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

import com.makentmgreatagain.hazard.CompositeTankHazardGuard;
import com.makentmgreatagain.init.ModAchievements;
import com.makentmgreatagain.init.ModBlocks;
import com.makentmgreatagain.init.ModFluids;
import com.makentmgreatagain.init.ModItems;

import api.hbm.fluidmk2.IFluidUserMK2;
import com.hbm.inventory.fluid.FluidType;
import com.hbm.inventory.fluid.Fluids;
import com.hbm.inventory.fluid.tank.FluidTank;
import com.hbm.module.machine.ModuleMachineChemplant;
import com.hbm.tileentity.machine.TileEntityMachineChemicalFactory;
import com.hbm.tileentity.machine.TileEntityMachineChemicalPlant;
import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import cpw.mods.fml.common.gameevent.PlayerEvent;
import cpw.mods.fml.common.gameevent.TickEvent;
import net.minecraft.block.Block;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.init.Items;
import net.minecraft.inventory.Container;
import net.minecraft.inventory.ContainerFurnace;
import net.minecraft.inventory.IInventory;
import net.minecraft.inventory.Slot;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.stats.Achievement;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.event.world.BlockEvent;

/**
 * 成就触发。
 *
 * <p>成就本身定义在 {@link ModAchievements}（走 Minecraft 原生成就系统），
 * 这里只负责「什么时候调 {@code ModAchievements.unlock}」。</p>
 *
 * <p>触发方式分两类：</p>
 * <ol>
 *   <li>能精确挂钩子的（挖矿、右键、悬浮）直接在事件里触发；</li>
 *   <li>机器产出的物品没法挂钩子，统一用「每 20 tick 扫一次背包」兜底 ——
 *       合成、离心、化工厂、热解炉、高炉全都覆盖，代价是每人每半秒一次 36 格遍历，可以忽略。</li>
 * </ol>
 *
 * <p>★ 只注册一个实例、但要挂两条总线：{@code PlayerInteractEvent} / {@code BlockEvent}
 * 属于 Forge 总线，{@code TickEvent.PlayerTickEvent} 属于 FML 总线。
 * 只注册其一的话，另一半触发点永远收不到（不报错，就是没反应）。</p>
 */
public class AchHandler {

    /** 扫背包的间隔（tick） */
    private static final int SCAN_INTERVAL = 20;

    /** 「我应该把世界泡在酸里。」的门槛：16 个钨酸 ≈ 10,000 mB 废酸 */
    public static final int WASTE_ACID_THRESHOLD = 16;

    /** 「太重了，真的太重了」：背包 Threx 负重当量门槛（每块=9、每锭/粉=1，36 ≈ 4 块或 36 锭）与持续秒数 */
    private static final int THREX_WEIGHT_THRESHOLD = 36;
    private static final int THREX_HEAVY_SECONDS = 15;

    /** 「真正的曼巴」：穿全套耐摔合金 + 曼巴特调有效期内，自由落体高度门槛（格） */
    private static final float MAMBA_FALL_THRESHOLD = 40.0F;

    private final Map<UUID, Integer> threxHeavyStreak = new HashMap<UUID, Integer>();
    private final Map<UUID, Float> mambaPeakFall = new HashMap<UUID, Float>();
    private final Map<UUID, Long> mambaLandVerifyAt = new HashMap<UUID, Long>();
    /** 「图片仅供参考」：记录玩家近期在熔炉原料槽放入/观察到含砷金矿的有效截止时间（5 分钟窗口） */
    private final Map<UUID, Long> refractorySmeltWatch = new HashMap<UUID, Long>();
    /** 「西西弗斯」：记录玩家主背包当前「没有东西」数量，用于还原 1.7.10 Shift 取出熔炉产物时被清零的 stackSize */
    private final Map<UUID, Integer> lastInvNothingCount = new HashMap<UUID, Integer>();
    /** 兼容未触发 ItemSmeltedEvent 的 HBM 微波炉 / RTG 炉：记录上 tick 打开的容器与输出槽「没有东西」数量 */
    private final Map<UUID, Container> lastSpecialFurnaceContainer = new HashMap<UUID, Container>();
    private final Map<UUID, Integer> lastSpecialFurnaceOutNothing = new HashMap<UUID, Integer>();

    /* ================= 挖矿 ================= */

    @SubscribeEvent
    public void onBlockBreak(BlockEvent.BreakEvent event) {

        if (event.world == null || event.world.isRemote) return;
        if (event.getPlayer() == null) return;

        // Duna / Eeloo 变体同样计入：湿法炼钨的进度不该因为矿长在异星就不算
        if (event.block != ModBlocks.ore_scheelite
                && event.block != ModBlocks.ore_scheelite_duna
                && event.block != ModBlocks.ore_scheelite_eeloo) return;

        EntityPlayer player = event.getPlayer();

        // 假玩家（建筑机器人、区块加载器之类）没有真正的统计文件，也没有存档，
        // 直接跳过，免得把累计数写到临时实体上。
        if (!(player instanceof net.minecraft.entity.player.EntityPlayerMP)) return;

        // 第一次挖到 → 「芜！」
        ModAchievements.unlock(player, ModAchievements.scheelite_mined);

        // 累计 300 块 → 「这就是全部了」。
        // 计数存在玩家持久 NBT 里（见 ModAchievements.addScheeliteMined），死亡换维度都不丢。
        if (ModAchievements.addScheeliteMined(player) >= ModAchievements.SCHEELITE_TARGET) {
            ModAchievements.unlock(player, ModAchievements.scheelite_300);
        }
    }

    /* ================= 收获小麦 ================= */

    @SubscribeEvent
    public void onHarvestDrops(BlockEvent.HarvestDropsEvent event) {

        if(event.world == null || event.world.isRemote) return;
        if(event.block != net.minecraft.init.Blocks.wheat) return;
        if(event.harvester == null) return;

        int wheat = 0;
        if(event.drops != null) {
            for(ItemStack drop : event.drops) {
                if(drop != null && drop.getItem() == net.minecraft.init.Items.wheat) {
                    wheat += drop.stackSize;
                }
            }
        }
        if(wheat > 0) ModAchievements.addWheatHarvested(event.harvester, wheat);
    }

    /* ================= 右键环境泵 ================= */

    @SubscribeEvent
    public void onInteract(PlayerInteractEvent event) {

        // 只认右键：1.7.10 的 action 里 LEFT_CLICK_BLOCK 左键挖掘也会走到这里，
        // 不过滤的话拿镐子敲环境泵也能解锁成就
        if (event.action != PlayerInteractEvent.Action.RIGHT_CLICK_AIR
                && event.action != PlayerInteractEvent.Action.RIGHT_CLICK_BLOCK) return;
        if (event.world == null || event.world.isRemote) return;
        if (event.entityPlayer == null) return;

        // 1.7.10 的 PlayerInteractEvent 没有 block 字段，只有 x/y/z 坐标
        if (event.world.getBlock(event.x, event.y, event.z) != ModBlocks.environment_pump) return;

        ModAchievements.unlock(event.entityPlayer, ModAchievements.seawater);
    }

    /* ================= 遗迹放床 ================= */

    @SubscribeEvent
    public void onBlockPlace(BlockEvent.PlaceEvent event) {

        if (event.world == null || event.world.isRemote) return;
        if (event.player == null) return;

        // 「遗迹房地产」：在下界的日落六号内部放一张床
        if (event.placedBlock == net.minecraft.init.Blocks.bed) {
            checkRuinEstate(event.player, event.world, event.x, event.y, event.z);
        }
    }

    /** 判断当前世界是否为允许触发落日六号相关成就的维度（落日七号存档在主世界 dim=0，普通存档在配置的维度默认下界 dim=-1）。 */
    private static boolean isSunsetSixDimension(net.minecraft.world.World world) {
        if (world == null || world.provider == null) return false;
        if (com.makentmgreatagain.corebound.CoreboundMode.isCoreboundWorld(world)) return true;
        return world.provider.dimensionId == com.makentmgreatagain.config.ModConfig.structureSunsetSixDimensionId;
    }

    /**
     * 「遗迹房地产」：床放在落日六号的包围盒里（普通档下界与落日七号 L4 铁镍海均兼容）。
     *
     * <p>范围直接用存档标记算，不扫方块：{@link com.makentmgreatagain.world.SunsetSixSavedData}
     * 存了结构中心 X/Z 与底座 Y，配上结构尺寸（9×30×10）就能框出整栋楼。
     * 比逐格比对结构方块可靠得多，也不受玩家拆掉几块墙的影响。</p>
     *
     * <p>没生成过（{@code generated == false}）直接返回——没有楼，就没有房地产。</p>
     */
    private void checkRuinEstate(EntityPlayer player, net.minecraft.world.World world, int x, int y, int z) {

        if (!isSunsetSixDimension(world)) return;

        com.makentmgreatagain.world.SunsetSixSavedData data =
                com.makentmgreatagain.world.SunsetSixSavedData.get(world);
        if (!data.generated) return;

        // 存档记的是中心坐标，换算回包围盒（尺寸取选址核心里的常量，与实际结构一致）
        int halfX = SUNSET_SIZE_X / 2;
        int halfZ = SUNSET_SIZE_Z / 2;
        int minX = data.centerX - halfX;
        int maxX = minX + SUNSET_SIZE_X - 1;
        int minZ = data.centerZ - halfZ;
        int maxZ = minZ + SUNSET_SIZE_Z - 1;
        int maxY = data.baseY + com.makentmgreatagain.world.SunsetSixSite.STRUCT_HEIGHT - 1;

        if (x < minX || x > maxX || z < minZ || z > maxZ) return;
        if (y < data.baseY || y > maxY) return;

        ModAchievements.unlock(player, ModAchievements.ruin_estate);
    }

    /**
     * 隐藏成就「我看到了」：背包内携带落日七号孤品「玫瑰」并寻获抵达「落日六号」遗迹（外扩 2 格容差）。
     */
    private void checkSunsetSixRoseArrival(EntityPlayer player) {
        if (player == null || player.worldObj == null || player.worldObj.isRemote) return;
        if (com.makentmgreatagain.corebound.CoreboundBlocks.sunset_rose == null) return;
        if (!isSunsetSixDimension(player.worldObj)) return;

        com.makentmgreatagain.world.SunsetSixSavedData data =
                com.makentmgreatagain.world.SunsetSixSavedData.get(player.worldObj);
        if (!data.generated) return;

        int halfX = SUNSET_SIZE_X / 2;
        int halfZ = SUNSET_SIZE_Z / 2;
        int minX = data.centerX - halfX - 2;
        int maxX = data.centerX - halfX + SUNSET_SIZE_X + 1;
        int minZ = data.centerZ - halfZ - 2;
        int maxZ = data.centerZ - halfZ + SUNSET_SIZE_Z + 1;
        int minY = data.baseY - 1;
        int maxY = data.baseY + com.makentmgreatagain.world.SunsetSixSite.STRUCT_HEIGHT + 1;

        int px = net.minecraft.util.MathHelper.floor_double(player.posX);
        int py = net.minecraft.util.MathHelper.floor_double(player.posY);
        int pz = net.minecraft.util.MathHelper.floor_double(player.posZ);
        if (px < minX || px > maxX || pz < minZ || pz > maxZ || py < minY || py > maxY) return;

        if (player.inventory == null || player.inventory.mainInventory == null) return;
        Item rose = com.makentmgreatagain.corebound.CoreboundBlocks.sunset_rose;
        for (int i = 0; i < player.inventory.mainInventory.length; i++) {
            ItemStack st = player.inventory.mainInventory[i];
            if (st != null && st.getItem() == rose && st.stackSize > 0) {
                ModAchievements.unlock(player, ModAchievements.i_saw_it);
                return;
            }
        }
    }

    /** 日落六号的平面尺寸（与结构 NBT 的 size 一致：9×30×10）。 */
    private static final int SUNSET_SIZE_X = 9;
    private static final int SUNSET_SIZE_Z = 10;

    /* ================= 背包扫描 ================= */

    @SubscribeEvent
    public void onPlayerTick(TickEvent.PlayerTickEvent event) {

        if (event.phase != TickEvent.Phase.END) return;

        EntityPlayer player = event.player;

        if (player == null || player.worldObj == null || player.worldObj.isRemote) return;

        checkRealMambaFall(player);
        trackScheeliteSmeltAssist(player);

        if (player.ticksExisted % SCAN_INTERVAL != 0) return;

        checkSunsetSixRoseArrival(player);
        scanInventory(player);
    }

    @SubscribeEvent
    public void onPlayerLoggedOut(PlayerEvent.PlayerLoggedOutEvent event) {
        if (event == null || event.player == null) return;
        UUID uid = event.player.getUniqueID();
        threxHeavyStreak.remove(uid);
        mambaPeakFall.remove(uid);
        mambaLandVerifyAt.remove(uid);
        refractorySmeltWatch.remove(uid);
        lastInvNothingCount.remove(uid);
        lastSpecialFurnaceContainer.remove(uid);
        lastSpecialFurnaceOutNothing.remove(uid);
    }

    /**
     * 熔炉产出事件：
     * <ul>
     *   <li>取出「没有东西」（白钨矿白烧唯一熔炉产物）→ 累计计入隐藏成就「西西弗斯」（1000 次）；</li>
     *   <li>取出金粒且近期炉内放过含砷难处理金矿 → 解锁「图片仅供参考」。</li>
     * </ul>
     */
    @SubscribeEvent
    public void onItemSmelted(PlayerEvent.ItemSmeltedEvent event) {
        if (event == null || event.player == null || event.smelting == null) return;
        if (event.player.worldObj == null || event.player.worldObj.isRemote) return;

        Item smeltedItem = event.smelting.getItem();
        if (com.hbm.items.ModItems.nothing != null && smeltedItem == com.hbm.items.ModItems.nothing) {
            UUID uid = event.player.getUniqueID();
            int curInv = countNothingInMainInv(event.player);
            Integer prevInvObj = lastInvNothingCount.get(uid);
            int invDelta = (prevInvObj != null) ? (curInv - prevInvObj.intValue()) : 0;
            lastInvNothingCount.put(uid, Integer.valueOf(curInv));

            // 1.7.10 Shift 批量取出熔炉产物时，mergeItemStack 会先把 event.smelting.stackSize 减为 0 或剩余数，
            // 此时背包已收到真实增量，取 invDelta（上限 64）；普通左/右键拿到鼠标上或 Q 丢出时用 stackSize。
            int count = (invDelta > 0) ? Math.min(invDelta, 64) : Math.max(1, event.smelting.stackSize);
            ModAchievements.addScheeliteSmelted(event.player, count);
            return;
        }

        if (smeltedItem != Items.gold_nugget) return;

        UUID uid = event.player.getUniqueID();
        Long expire = refractorySmeltWatch.get(uid);
        if (expire != null && event.player.worldObj.getTotalWorldTime() <= expire.longValue()) {
            refractorySmeltWatch.remove(uid);
            ModAchievements.unlock(event.player, ModAchievements.refractory_gold_smelt);
        }
    }

    /**
     * 辅助追踪熔炉白烧白钨矿：
     * <ol>
     *   <li>打开任意非背包容器时每 tick（关闭时每 5 tick）刷新玩家主背包「没有东西」基线，供 Shift 批量取出还原精确数量；</li>
     *   <li>对未走 {@code SlotSmelting} 的 HBM 微波炉与 RTG 炉，监测输出槽「没有东西」减少量并累加。</li>
     * </ol>
     */
    private void trackScheeliteSmeltAssist(EntityPlayer player) {
        if (com.hbm.items.ModItems.nothing == null) return;
        UUID uid = player.getUniqueID();
        Container c = player.openContainer;
        boolean containerOpen = (c != null && c != player.inventoryContainer);

        if (containerOpen) {
            int specialOutIdx = getSpecialFurnaceOutputSlot(c);
            if (specialOutIdx >= 0 && c.inventorySlots != null && specialOutIdx < c.inventorySlots.size()) {
                Slot outSlot = (Slot) c.inventorySlots.get(specialOutIdx);
                int curOut = countNothingInStack(outSlot != null ? outSlot.getStack() : null);
                Container prevContainer = lastSpecialFurnaceContainer.get(uid);
                if (prevContainer == c) {
                    Integer prevOut = lastSpecialFurnaceOutNothing.get(uid);
                    if (prevOut != null && prevOut.intValue() > curOut) {
                        ModAchievements.addScheeliteSmelted(player, prevOut.intValue() - curOut);
                    }
                }
                lastSpecialFurnaceContainer.put(uid, c);
                lastSpecialFurnaceOutNothing.put(uid, Integer.valueOf(curOut));
            } else {
                lastSpecialFurnaceContainer.remove(uid);
                lastSpecialFurnaceOutNothing.remove(uid);
            }
            lastInvNothingCount.put(uid, Integer.valueOf(countNothingInMainInv(player)));
        } else {
            lastSpecialFurnaceContainer.remove(uid);
            lastSpecialFurnaceOutNothing.remove(uid);
            if (player.ticksExisted % 5 == 0) {
                lastInvNothingCount.put(uid, Integer.valueOf(countNothingInMainInv(player)));
            }
        }
    }

    private static int getSpecialFurnaceOutputSlot(Container c) {
        if (c instanceof com.hbm.inventory.container.ContainerMicrowave) return 1;
        if (c instanceof com.hbm.inventory.container.ContainerRtgFurnace) return 4;
        return -1;
    }

    private static int countNothingInStack(ItemStack stack) {
        if (stack == null || com.hbm.items.ModItems.nothing == null) return 0;
        return stack.getItem() == com.hbm.items.ModItems.nothing ? Math.max(0, stack.stackSize) : 0;
    }

    private static int countNothingInMainInv(EntityPlayer player) {
        if (player == null || player.inventory == null || player.inventory.mainInventory == null) return 0;
        Item nothing = com.hbm.items.ModItems.nothing;
        if (nothing == null) return 0;
        int total = 0;
        ItemStack[] inv = player.inventory.mainInventory;
        for (int i = 0; i < inv.length; i++) {
            ItemStack st = inv[i];
            if (st != null && st.getItem() == nothing && st.stackSize > 0) {
                total += st.stackSize;
            }
        }
        return total;
    }

    /**
     * 「真正的曼巴」（隐藏成就）：穿着全套耐摔合金、处于「曼巴特调 · 24号」有效期内，
     * 从 >= 40 格高空自由落体坠落并在着陆结算 2 tick 后依然存活。
     */
    private void checkRealMambaFall(EntityPlayer player) {
        UUID uid = player.getUniqueID();
        boolean dying = player.isDead || player.getHealth() <= 0.0F || player.deathTime > 0;
        if (dying) {
            mambaPeakFall.remove(uid);
            mambaLandVerifyAt.remove(uid);
            return;
        }

        if (!ModAchievements.isMambaDrinkActive(player)
                || !com.makentmgreatagain.hook.HelicopterArmorHandler.wearsFullSetForAchievement(player)) {
            mambaPeakFall.remove(uid);
            mambaLandVerifyAt.remove(uid);
            return;
        }

        long now = player.worldObj.getTotalWorldTime();
        Long verifyAt = mambaLandVerifyAt.get(uid);
        if (verifyAt != null) {
            if (now >= verifyAt.longValue()) {
                mambaLandVerifyAt.remove(uid);
                ModAchievements.unlock(player, ModAchievements.real_mamba);
            }
            return;
        }

        if (player.capabilities.isFlying) {
            mambaPeakFall.remove(uid);
            return;
        }

        if (player.fallDistance > 0.0F && !player.onGround && !player.isInWater()) {
            Float prev = mambaPeakFall.get(uid);
            if (prev == null || player.fallDistance > prev.floatValue()) {
                mambaPeakFall.put(uid, Float.valueOf(player.fallDistance));
            }
        } else if (player.onGround || player.isInWater()) {
            Float peak = mambaPeakFall.remove(uid);
            if (peak != null && peak.floatValue() >= MAMBA_FALL_THRESHOLD) {
                mambaLandVerifyAt.put(uid, Long.valueOf(now + 2L));
            }
        }
    }

    private void scanInventory(EntityPlayer player) {

        int acidCount = 0;

        acidCount += scan(player, player.inventory.mainInventory);
        acidCount += scan(player, player.inventory.armorInventory);

        if (acidCount >= WASTE_ACID_THRESHOLD) {
            ModAchievements.unlock(player, ModAchievements.waste_acid);
        }

        checkHelicopterElements(player);
        checkThrexOverload(player);
        scanOpenContainer(player);
    }

    /**
     * O(1) 检查玩家当前打开的机器/储罐/熔炉界面：
     * <ul>
     *   <li>熔炉原料槽放有含砷难处理金矿 → 登记 5 分钟烧炼观察窗口；</li>
     *   <li>任意实现 {@link IFluidUserMK2} 的机器/储罐（化工厂、大化工、PUREX、储罐等）→ 扫描有液体的罐子解锁产线流体成就；</li>
     *   <li>原版化工厂 / 工业化工厂正在跑锌粉置换提金或生物炼油配方 → 精准解锁对应产线节点。</li>
     * </ul>
     */
    private void scanOpenContainer(EntityPlayer player) {
        Container container = player.openContainer;
        if (container == null || container == player.inventoryContainer) return;
        if (container.inventorySlots == null || container.inventorySlots.isEmpty()) return;

        // 1. 原版熔炉输入槽监测含砷难处理金矿
        if (container instanceof ContainerFurnace) {
            Slot inputSlot = (Slot) container.inventorySlots.get(0);
            if (inputSlot != null && inputSlot.getHasStack() && isRefractoryGoldOreStack(inputSlot.getStack())) {
                refractorySmeltWatch.put(player.getUniqueID(),
                        Long.valueOf(player.worldObj.getTotalWorldTime() + 6000L));
            }
            return;
        }

        // 2. 从首个非玩家背包槽位 O(1) 取出机器 TileEntity / IInventory
        IInventory machineInv = null;
        for (int i = 0; i < container.inventorySlots.size(); i++) {
            Object obj = container.inventorySlots.get(i);
            if (!(obj instanceof Slot)) continue;
            IInventory inv = ((Slot) obj).inventory;
            if (inv != null && inv != player.inventory) {
                machineInv = inv;
                break;
            }
        }
        if (machineInv == null) return;

        // 2a. 流体罐解锁（纯管道自动化无需手动装罐，点开机器/储罐即可点亮）
        if (machineInv instanceof IFluidUserMK2) {
            FluidTank[] tanks = ((IFluidUserMK2) machineInv).getAllTanks();
            if (tanks != null) {
                for (int i = 0; i < tanks.length; i++) {
                    FluidTank tk = tanks[i];
                    if (tk == null || tk.getFill() <= 0) continue;
                    FluidType ft = tk.getTankType();
                    if (ft == null || ft == Fluids.NONE) continue;
                    Achievement ach = achievementForFluidId(ft.getID());
                    if (ach != null) ModAchievements.unlock(player, ach);
                }
            }
        }

        // 2b. 原版化工厂 / 工业化工厂正在运行指定配方（例如锌粉置换提金「不在场证明」）
        if (machineInv instanceof TileEntityMachineChemicalPlant) {
            checkChemplantModule(player, ((TileEntityMachineChemicalPlant) machineInv).chemplantModule);
        } else if (machineInv instanceof TileEntityMachineChemicalFactory) {
            ModuleMachineChemplant[] mods = ((TileEntityMachineChemicalFactory) machineInv).chemplantModule;
            if (mods != null) {
                for (int i = 0; i < mods.length; i++) {
                    checkChemplantModule(player, mods[i]);
                }
            }
        }
    }

    private static void checkChemplantModule(EntityPlayer player, ModuleMachineChemplant mod) {
        if (mod == null || !mod.didProcess) return;
        String name = mod.getRecipeName();
        if (name == null) return;
        if ("makentmgreatagain.gold.cementation".equals(name)) {
            ModAchievements.unlock(player, ModAchievements.gold_cementation);
        } else if (name.startsWith("makentmgreatagain.pulp.") || "makentmgreatagain.wood.mash".equals(name)) {
            ModAchievements.unlock(player, ModAchievements.wood_pulp);
        } else if (name.startsWith("makentmgreatagain.biooil.depoly.")) {
            ModAchievements.unlock(player, ModAchievements.bio_crude);
        }
    }

    private static boolean isRefractoryGoldOreStack(ItemStack stack) {
        if (stack == null || stack.getItem() == null) return false;
        Block b = Block.getBlockFromItem(stack.getItem());
        if (b == null) return false;
        return b == ModBlocks.ore_refractory_gold
                || b == ModBlocks.ore_refractory_gold_duna
                || b == ModBlocks.ore_refractory_gold_eeloo;
    }

    /**
     * 「太重了，真的太重了」：未受复合罐屏蔽时，背包携带足量 Threx（>= 36 负重当量）持续 15 秒。
     */
    private void checkThrexOverload(EntityPlayer player) {
        UUID uid = player.getUniqueID();
        if (CompositeTankHazardGuard.isProtected(player)) {
            threxHeavyStreak.remove(uid);
            return;
        }

        ItemStack[] inv = player.inventory.mainInventory;
        if (inv == null) {
            threxHeavyStreak.remove(uid);
            return;
        }

        Item threxBlockItem = ModBlocks.block_threx != null ? Item.getItemFromBlock(ModBlocks.block_threx) : null;
        int weight = 0;
        for (ItemStack stack : inv) {
            if (stack == null || stack.getItem() == null) continue;
            Item it = stack.getItem();
            if (it == ModItems.ingot_threx || it == ModItems.powder_threx) {
                weight += stack.stackSize;
            } else if (threxBlockItem != null && it == threxBlockItem) {
                weight += stack.stackSize * 9;
            }
        }

        if (weight >= THREX_WEIGHT_THRESHOLD) {
            Integer prev = threxHeavyStreak.get(uid);
            int next = (prev == null ? 0 : prev.intValue()) + 1;
            if (next >= THREX_HEAVY_SECONDS) {
                threxHeavyStreak.remove(uid);
                ModAchievements.unlock(player, ModAchievements.too_heavy);
            } else {
                threxHeavyStreak.put(uid, Integer.valueOf(next));
            }
        } else {
            threxHeavyStreak.remove(uid);
        }
    }

    /**
     * 「HeLiCoPtEr」：穿着耐摔合金全套，<b>且</b>背包里同时有锭 / 板 / 线 / 螺栓 / 管 / 壳六种形态。
     *
     * <p>六形态取的是加工链上的六个不同环节（锭→板→线→螺栓／管／壳），
     * 铸造板、焊接板、致密线这些同类变体不单独计数——否则光囤板就能凑齐，失去收集意义。</p>
     *
     * <p>护甲槽里的四件由「全套」判定负责，所以六形态只在主背包里找。</p>
     */
    private void checkHelicopterElements(EntityPlayer player) {

        if (!com.makentmgreatagain.hook.HelicopterArmorHandler.wearsFullSetForAchievement(player)) return;

        ItemStack[] inv = player.inventory.mainInventory;
        if (inv == null) return;

        boolean ingot = false, plate = false, wire = false, bolt = false, pipe = false, shell = false;

        for (ItemStack stack : inv) {
            if (stack == null || stack.getItem() == null) continue;
            net.minecraft.item.Item item = stack.getItem();

            if (item == ModItems.ingot_helicopter) ingot = true;
            else if (item == ModItems.plate_helicopter) plate = true;
            else if (item == ModItems.wire_helicopter) wire = true;
            else if (item == ModItems.bolt_helicopter) bolt = true;
            else if (item == ModItems.pipe_helicopter) pipe = true;
            else if (item == ModItems.shell_helicopter) shell = true;
        }

        if (ingot && plate && wire && bolt && pipe && shell) {
            ModAchievements.unlock(player, ModAchievements.helicopter_elements);
        }
    }

    /** @return 本组物品里钨酸的个数，供废酸门槛累计 */
    private int scan(EntityPlayer player, ItemStack[] inv) {

        if (inv == null) return 0;

        int acid = 0;
        int nothingCount = 0;

        for (ItemStack stack : inv) {

            if (stack == null || stack.getItem() == null) continue;

            if (stack.getItem() == ModItems.tungstic_acid) {
                acid += stack.stackSize;
                ModAchievements.unlock(player, ModAchievements.scheelite_acid);
            }

            if (stack.getItem() == ModItems.beryllium_concentrate) {
                ModAchievements.unlock(player, ModAchievements.beryllium_conc);
            }

            if (stack.getItem() == ModItems.arsenic_trioxide) {
                ModAchievements.unlock(player, ModAchievements.arsenic_cake);
            }

            if (com.makentmgreatagain.init.HBMCompat.isZincDust(stack)) {
                ModAchievements.unlock(player, ModAchievements.zinc);
            }

            if (stack.getItem() == com.hbm.items.ModItems.nugget_arsenic) {
                ModAchievements.unlock(player, ModAchievements.arsenic_nugget);
            }

            if (stack.getItem() == com.hbm.items.ModItems.nothing) {
                nothingCount += Math.max(0, stack.stackSize);
                ModAchievements.unlock(player, ModAchievements.nothing_smelt);
            }

            if (stack.getItem() == com.hbm.items.ModItems.ingot_tungsten_carbide) {
                ModAchievements.unlock(player, ModAchievements.tungsten_carbide);
            }

            if (stack.getItem() == com.hbm.items.ModItems.powder_lithium) {
                ModAchievements.unlock(player, ModAchievements.lithium);
            }

            if (stack.getItem() == com.hbm.items.ModItems.fluid_tank_full) {
                checkTank(player, stack);
            }

            if (stack.getItem() == ModItems.ingot_helium) {
                ModAchievements.unlock(player, ModAchievements.absolute_zero);
            }

            if (stack.getItem() == ModItems.ingot_helicopter) {
                ModAchievements.unlock(player, ModAchievements.helicopter);
            }

            if (stack.getItem() == ModItems.ingot_zircaloy_ti) {
                ModAchievements.unlock(player, ModAchievements.zirc_iously);
            }

            if (stack.getItem() == net.minecraft.item.Item.getItemFromBlock(ModBlocks.deep_sea_nodule)) {
                ModAchievements.unlock(player, ModAchievements.sea_dredge);
            }

            if (stack.getItem() == ModItems.anode_mud) {
                ModAchievements.unlock(player, ModAchievements.anode_mud);
            }

            if (stack.getItem() == ModItems.powder_erbium) {
                ModAchievements.unlock(player, ModAchievements.erbium_powder);
            }

            if (stack.getItem() == ModItems.leadzinc_sinter) {
                ModAchievements.unlock(player, ModAchievements.leadzinc_sinter);
            }

            if (stack.getItem() == ModItems.bp_blue_powder) {
                ModAchievements.unlock(player, ModAchievements.blue_powder);
            }
        }

        if (nothingCount >= ModAchievements.SISYPHUS_TARGET) {
            ModAchievements.unlock(player, ModAchievements.scheelite_mined);
            ModAchievements.unlock(player, ModAchievements.nothing_smelt);
            ModAchievements.unlock(player, ModAchievements.sisyphus);
        }

        return acid;
    }

    /** 罐装流体：meta 就是 FluidType 的 id */
    private void checkTank(EntityPlayer player, ItemStack stack) {
        int id = stack.getItemDamage();
        Achievement ach = achievementForFluidId(id);
        if (ach != null) {
            ModAchievements.unlock(player, ach);
        }
    }

    /** 按流体 ID 映射到对应成就（背包罐子与机器/储罐输出共用，零重复逻辑）。 */
    public static Achievement achievementForFluidId(int id) {
        if (id == ModFluids.SEA_WATER.id) return ModAchievements.seawater;
        if (Fluids.CHLORINE != null && id == Fluids.CHLORINE.getID()) return ModAchievements.chlorine;
        if (id == ModFluids.CRUDE_PLATINUM.id) return ModAchievements.crude_platinum;
        if (id == ModFluids.WOOD_MASH.id
                || id == ModFluids.BIRCH_PULP.id
                || id == ModFluids.OAK_PULP.id
                || id == ModFluids.SPRUCE_PULP.id
                || id == ModFluids.JUNGLE_PULP.id
                || id == ModFluids.ACACIA_PULP.id
                || id == ModFluids.DARK_OAK_PULP.id) {
            return ModAchievements.wood_pulp;
        }
        if (id == ModFluids.BIO_CRUDE.id) return ModAchievements.bio_crude;
        if (id == ModFluids.RAW_SYNTH_OIL.id) return ModAchievements.raw_synth_oil;
        if (id == ModFluids.GOLD_THIOSULFATE.id) return ModAchievements.gold_thiosulfate;
        return null;
    }
}
