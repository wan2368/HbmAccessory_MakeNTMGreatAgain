package com.makentmgreatagain.world;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;

import com.hbm.blocks.ModBlocks;
import com.hbm.inventory.fluid.FluidType;
import com.hbm.inventory.fluid.Fluids;
import com.hbm.inventory.material.Mats;
import com.hbm.inventory.material.NTMMaterial;
import com.hbm.items.ItemEnums.EnumAshType;
import com.hbm.items.ModItems;
import com.hbm.items.food.ItemConserve.EnumFoodType;
import com.hbm.items.machine.ItemBatteryPack.EnumBatteryPack;
import com.hbm.items.machine.ItemBreedingRod.BreedingRodType;
import com.hbm.items.machine.ItemCircuit.EnumCircuitType;
import com.hbm.items.machine.ItemPWRFuel.EnumPWRFuel;
import com.hbm.items.machine.ItemWatzPellet.EnumWatzType;
import com.hbm.items.weapon.sedna.factory.GunFactory.EnumAmmo;
import com.makentmgreatagain.config.ModConfig;

import net.minecraft.block.Block;
import net.minecraft.init.Blocks;
import net.minecraft.init.Items;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.util.MathHelper;

/**
 * 附属 6 个自然结构的运行时战利品表（跨版本防串位方案 A）。
 *
 * <h3>为什么不能直接用结构 .nbt 里保存的箱子物品</h3>
 * <p>HBM 的 {@code NBTStructure.relinkItems} 只按 {@code itemPalette} 重映射物品顶级数字 ID，
 * 不会重映射 {@code Damage}（meta）中编码的枚举序号、流体 ID 或原版刷怪蛋实体 ID。
 * 在航天版（NTM: Space）等衍生分支中，{@code Fluids}、{@code EnumAmmo}、{@code EnumCircuitType}、
 * {@code EntityList} 的编号与本体 HBM 不同，直接读取 .nbt 里的物品必然发生流体罐、弹药、电路、
 * 燃料棒或刷怪蛋串位。</p>
 *
 * <h3>本类如何彻底杜绝串位</h3>
 * <ul>
 *   <li>所有物品在运行时通过 {@link ModItems}/{@link ModBlocks}/{@link Items}/{@link Blocks} 引用创建；</li>
 *   <li>所有枚举类 meta 在运行时按枚举名反射/查表获取当前运行环境的 {@code ordinal()}，缺失时安全跳过；</li>
 *   <li>所有流体容器 meta 在运行时通过 {@link Fluids#fromName(String)} 获取当前运行环境的流体 ID；</li>
 *   <li>所有金属部件 meta 在运行时读取 {@link NTMMaterial#id}；</li>
 *   <li>完全不包含任何写死数字 meta 或原版 {@code spawn_egg} 实体 ID。</li>
 * </ul>
 */
public final class StructureLootTables {

    public enum Pool {
        GEOCENTRIC_LAB,
        ALIEN_HIVE,
        SUNSET_SIX,
        PYRAMID_NUCLEAR,
        UNDERGROUND_NUCLE,
        LARGE_POWER_PLANT
    }

    private enum Tier {
        COMMON,
        UNCOMMON,
        RARE,
        EPIC,
        LEGENDARY;

        int keepChancePercent() {
            switch(this) {
                case COMMON:    return ModConfig.lootKeepCommonPercent;
                case UNCOMMON:  return ModConfig.lootKeepUncommonPercent;
                case RARE:      return ModConfig.lootKeepRarePercent;
                case EPIC:      return ModConfig.lootKeepEpicPercent;
                case LEGENDARY: return ModConfig.lootKeepLegendaryPercent;
                default:        return 80;
            }
        }
    }

    private interface StackFactory {
        ItemStack create(int count);
    }

    private static final class Entry {
        final int weight;
        final int minCount;
        final int maxCount;
        final Tier tier;
        final boolean uniquePerContainer;
        final StackFactory factory;

        Entry(int weight, int minCount, int maxCount, Tier tier, boolean uniquePerContainer, StackFactory factory) {
            this.weight = weight;
            this.minCount = minCount;
            this.maxCount = maxCount;
            this.tier = tier;
            this.uniquePerContainer = uniquePerContainer;
            this.factory = factory;
        }
    }

    private static final Map<Pool, List<Entry>> POOLS = new EnumMap<Pool, List<Entry>>(Pool.class);
    private static boolean initialized = false;

    private StructureLootTables() {
    }

    /**
     * 按结构战利品池掷出一组运行时安全的物品堆。
     *
     * @param pool        结构对应的战利品池
     * @param rand        随机数发生器
     * @param randomize   是否按配置的稀有度保留率与数量下限随机浮动；false 时使用稳定满额抽取
     * @param maxSlots    容器当前可用空格数（已扣除保留的剧情成书）
     * @param hintCount   原 .nbt 容器中非成书物品的堆数，用于贴合原箱子丰度
     */
    public static List<ItemStack> rollLoot(Pool pool, Random rand, boolean randomize, int maxSlots, int hintCount) {
        ensureInitialized();

        List<ItemStack> result = new ArrayList<ItemStack>();
        if(pool == null || maxSlots <= 0) return result;

        List<Entry> entries = POOLS.get(pool);
        if(entries == null || entries.isEmpty()) return result;

        int totalWeight = 0;
        for(Entry e : entries) {
            totalWeight += e.weight;
        }
        if(totalWeight <= 0) return result;

        // 目标抽取堆数：贴合原箱子的非书物品数，同时限制在合理范围（至少 3 堆，不超过可用空格）
        int targetRolls = hintCount > 0 ? hintCount : 6;
        if(targetRolls < 3) targetRolls = Math.min(3, maxSlots);
        if(targetRolls > maxSlots) targetRolls = maxSlots;

        Set<Entry> usedUnique = new HashSet<Entry>();
        int attempts = 0;
        int maxAttempts = targetRolls * 4 + 8;

        while(result.size() < targetRolls && attempts < maxAttempts) {
            attempts++;
            Entry picked = pickWeighted(entries, totalWeight, rand);
            if(picked == null) continue;
            if(picked.uniquePerContainer && usedUnique.contains(picked)) continue;

            if(randomize) {
                int chance = MathHelper.clamp_int(picked.tier.keepChancePercent(), 5, 100);
                if(rand.nextInt(100) >= chance) {
                    // 未通过稀有度判定，仍消耗一次目标配额，保持箱子疏密自然
                    if(result.size() >= Math.min(2, maxSlots)) {
                        targetRolls--;
                    }
                    continue;
                }
            }

            int count = rollCount(picked.minCount, picked.maxCount, rand, randomize);
            ItemStack stack = picked.factory.create(count);
            if(stack == null || stack.getItem() == null || stack.stackSize <= 0) continue;

            if(stack.getMaxStackSize() == 1) {
                stack.stackSize = 1;
            }
            if(picked.uniquePerContainer || stack.getMaxStackSize() == 1) {
                usedUnique.add(picked);
            }
            result.add(stack);
        }

        return result;
    }

    private static Entry pickWeighted(List<Entry> entries, int totalWeight, Random rand) {
        int roll = rand.nextInt(totalWeight);
        for(Entry e : entries) {
            roll -= e.weight;
            if(roll < 0) return e;
        }
        return entries.get(entries.size() - 1);
    }

    private static int rollCount(int min, int max, Random rand, boolean randomize) {
        if(max <= 1) return 1;
        int lo = Math.max(1, min);
        int hi = Math.max(lo, max);
        if(!randomize) {
            return (lo + hi + 1) / 2;
        }
        int base = lo + rand.nextInt(hi - lo + 1);
        int percent = MathHelper.clamp_int(ModConfig.structureLootCountMinPercent, 10, 100);
        int scaledMin = Math.max(1, base * percent / 100);
        if(scaledMin >= base) return base;
        return scaledMin + rand.nextInt(base - scaledMin + 1);
    }

    /* ==================================================================================
     *  运行时安全构造器（全部按对象/枚举名/流体名/材质对象解析）
     * ================================================================================== */

    private static StackFactory ofItem(final Item item) {
        return ofItem(item, 0);
    }

    private static StackFactory ofItem(final Item item, final int meta) {
        return new StackFactory() {
            @Override
            public ItemStack create(int count) {
                if(item == null) return null;
                return new ItemStack(item, count, meta);
            }
        };
    }

    private static StackFactory ofBlock(final Block block) {
        return new StackFactory() {
            @Override
            public ItemStack create(int count) {
                if(block == null) return null;
                Item item = Item.getItemFromBlock(block);
                if(item == null) return null;
                return new ItemStack(item, count, 0);
            }
        };
    }

    private static <E extends Enum<E>> StackFactory ofEnum(final Item item, final Class<E> enumClass, final String enumName) {
        return new StackFactory() {
            @Override
            public ItemStack create(int count) {
                if(item == null || enumClass == null || enumName == null) return null;
                try {
                    E value = Enum.valueOf(enumClass, enumName);
                    return new ItemStack(item, count, value.ordinal());
                } catch(IllegalArgumentException ignored) {
                    return null;
                }
            }
        };
    }

    private static StackFactory ofFluid(final Item containerItem, final String fluidName) {
        return new StackFactory() {
            @Override
            public ItemStack create(int count) {
                if(containerItem == null || fluidName == null) return null;
                FluidType ft = Fluids.fromName(fluidName);
                if(ft == null || ft == Fluids.NONE) return null;
                return new ItemStack(containerItem, count, ft.getID());
            }
        };
    }

    private static StackFactory ofMat(final Item partItem, final NTMMaterial mat) {
        return new StackFactory() {
            @Override
            public ItemStack create(int count) {
                if(partItem == null || mat == null) return null;
                return new ItemStack(partItem, count, mat.id);
            }
        };
    }

    private static void add(List<Entry> list, int weight, int min, int max, Tier tier, StackFactory factory) {
        list.add(new Entry(weight, min, max, tier, false, factory));
    }

    private static void addUnique(List<Entry> list, int weight, Tier tier, StackFactory factory) {
        list.add(new Entry(weight, 1, 1, tier, true, factory));
    }

    /* ==================================================================================
     *  6 个结构的战利品池初始化（延迟到首次调用，确保所有模组物品与流体均已注册）
     * ================================================================================== */

    private static synchronized void ensureInitialized() {
        if(initialized) return;
        initialized = true;

        POOLS.put(Pool.GEOCENTRIC_LAB, buildGeocentricLab());
        POOLS.put(Pool.ALIEN_HIVE, buildAlienHive());
        POOLS.put(Pool.SUNSET_SIX, buildSunsetSix());
        POOLS.put(Pool.PYRAMID_NUCLEAR, buildPyramidNuclear());
        POOLS.put(Pool.UNDERGROUND_NUCLE, buildUndergroundNucle());
        POOLS.put(Pool.LARGE_POWER_PLANT, buildLargePowerPlant());
    }

    /** 1. 地心实验室（下界科研设施）：工业管材、核燃料/增殖棒、医疗辐射药剂、防护服、轻量武器。 */
    private static List<Entry> buildGeocentricLab() {
        List<Entry> l = new ArrayList<Entry>();

        // 常见：工业建材、粉末、补给、废料
        add(l, 14, 2, 8,  Tier.COMMON, ofItem(ModItems.ingot_steel));
        add(l, 12, 2, 6,  Tier.COMMON, ofItem(ModItems.plate_steel));
        add(l, 10, 2, 6,  Tier.COMMON, ofItem(ModItems.motor));
        add(l, 10, 4, 16, Tier.COMMON, ofItem(ModItems.powder_iron));
        add(l, 10, 4, 16, Tier.COMMON, ofItem(ModItems.powder_sodium));
        add(l, 9,  2, 8,  Tier.COMMON, ofItem(ModItems.powder_coal));
        add(l, 8,  2, 6,  Tier.COMMON, ofEnum(ModItems.powder_ash, EnumAshType.class, "COAL"));
        add(l, 8,  2, 6,  Tier.COMMON, ofItem(ModItems.ball_fireclay));
        add(l, 8,  1, 4,  Tier.COMMON, ofMat(ModItems.pipe, Mats.MAT_ALUMINIUM));
        add(l, 8,  1, 4,  Tier.COMMON, ofMat(ModItems.pipe, Mats.MAT_COPPER));
        add(l, 8,  2, 8,  Tier.COMMON, ofBlock(ModBlocks.fluid_duct_neo));
        add(l, 8,  4, 16, Tier.COMMON, ofBlock(ModBlocks.red_cable));
        add(l, 7,  2, 6,  Tier.COMMON, ofBlock(ModBlocks.steel_scaffold));
        add(l, 7,  1, 3,  Tier.COMMON, ofBlock(ModBlocks.barrel_steel));
        add(l, 7,  2, 6,  Tier.COMMON, ofItem(ModItems.syringe_metal_empty));
        add(l, 7,  2, 6,  Tier.COMMON, ofItem(ModItems.iv_empty));
        add(l, 8,  2, 6,  Tier.COMMON, ofItem(ModItems.cheese));
        add(l, 8,  2, 6,  Tier.COMMON, ofItem(ModItems.twinkie));
        add(l, 7,  2, 5,  Tier.COMMON, ofItem(ModItems.glyphid_meat));
        add(l, 7,  4, 12, Tier.COMMON, ofItem(Items.golden_carrot));
        add(l, 6,  2, 6,  Tier.COMMON, ofItem(Items.nether_wart));
        add(l, 6,  1, 4,  Tier.COMMON, ofFluid(ModItems.fluid_tank_full, "COOLANT"));
        add(l, 6,  1, 4,  Tier.COMMON, ofFluid(ModItems.fluid_tank_full, "HEAVYWATER"));
        add(l, 5,  2, 6,  Tier.COMMON, ofItem(ModItems.nuclear_waste_tiny));

        // 较稀有：精炼粉末、医疗抗辐、弹药、石棉/防毒装备
        add(l, 9,  2, 6,  Tier.UNCOMMON, ofItem(ModItems.radaway));
        add(l, 7,  1, 3,  Tier.UNCOMMON, ofItem(ModItems.iv_blood));
        add(l, 7,  2, 6,  Tier.UNCOMMON, ofItem(ModItems.ingot_dura_steel));
        add(l, 7,  2, 6,  Tier.UNCOMMON, ofItem(ModItems.powder_uranium));
        add(l, 6,  2, 6,  Tier.UNCOMMON, ofItem(ModItems.powder_titanium));
        add(l, 6,  2, 5,  Tier.UNCOMMON, ofItem(ModItems.powder_niobium));
        add(l, 6,  1, 3,  Tier.UNCOMMON, ofItem(ModItems.siox));
        add(l, 6,  1, 3,  Tier.UNCOMMON, ofItem(Items.golden_apple, 0));
        add(l, 6,  4, 12, Tier.UNCOMMON, ofEnum(ModItems.ammo_standard, EnumAmmo.class, "M357_FMJ"));
        add(l, 6,  4, 12, Tier.UNCOMMON, ofEnum(ModItems.ammo_standard, EnumAmmo.class, "P9_FMJ"));
        add(l, 5,  4, 10, Tier.UNCOMMON, ofEnum(ModItems.ammo_standard, EnumAmmo.class, "P45_FMJ"));
        add(l, 5,  2, 6,  Tier.UNCOMMON, ofEnum(ModItems.ammo_standard, EnumAmmo.class, "G12"));
        addUnique(l, 4, Tier.UNCOMMON, ofItem(ModItems.gas_mask_filter));
        addUnique(l, 4, Tier.UNCOMMON, ofItem(ModItems.pollution_detector));
        addUnique(l, 4, Tier.UNCOMMON, ofItem(ModItems.asbestos_helmet));
        addUnique(l, 4, Tier.UNCOMMON, ofItem(ModItems.asbestos_plate));
        addUnique(l, 4, Tier.UNCOMMON, ofItem(ModItems.asbestos_legs));
        addUnique(l, 4, Tier.UNCOMMON, ofItem(ModItems.asbestos_boots));

        // 稀有：核燃料棒、PWR 燃料、电池、机器升级、轻武器与工具
        add(l, 6,  2, 6,  Tier.RARE, ofItem(ModItems.billet_u235));
        add(l, 5,  1, 3,  Tier.RARE, ofItem(ModItems.powder_plutonium));
        add(l, 5,  1, 3,  Tier.RARE, ofEnum(ModItems.pwr_fuel, EnumPWRFuel.class, "MEU"));
        add(l, 4,  1, 2,  Tier.RARE, ofEnum(ModItems.pwr_fuel, EnumPWRFuel.class, "HEU235"));
        add(l, 5,  1, 2,  Tier.RARE, ofEnum(ModItems.rod, BreedingRodType.class, "U235"));
        add(l, 4,  1, 2,  Tier.RARE, ofEnum(ModItems.rod_dual, BreedingRodType.class, "U238"));
        add(l, 4,  1, 2,  Tier.RARE, ofEnum(ModItems.rod_quad, BreedingRodType.class, "PU239"));
        addUnique(l, 5, Tier.RARE, ofEnum(ModItems.battery_pack, EnumBatteryPack.class, "BATTERY_REDSTONE"));
        addUnique(l, 5, Tier.RARE, ofEnum(ModItems.battery_pack, EnumBatteryPack.class, "BATTERY_LEAD"));
        addUnique(l, 4, Tier.RARE, ofEnum(ModItems.battery_pack, EnumBatteryPack.class, "BATTERY_LITHIUM"));
        addUnique(l, 4, Tier.RARE, ofItem(ModItems.upgrade_effect_1));
        addUnique(l, 4, Tier.RARE, ofItem(ModItems.upgrade_speed_2));
        addUnique(l, 4, Tier.RARE, ofItem(ModItems.gun_light_revolver));
        addUnique(l, 4, Tier.RARE, ofItem(ModItems.gun_heavy_revolver));
        addUnique(l, 4, Tier.RARE, ofItem(ModItems.gun_greasegun));
        addUnique(l, 3, Tier.RARE, ofItem(ModItems.desh_pickaxe));
        addUnique(l, 3, Tier.RARE, ofItem(ModItems.cobalt_sword));
        addUnique(l, 3, Tier.RARE, ofBlock(ModBlocks.machine_centrifuge));

        // 极稀有 / 传说：动力甲、蒸汽服、附魔金苹果
        addUnique(l, 2, Tier.EPIC, ofItem(ModItems.t51_helmet));
        addUnique(l, 2, Tier.EPIC, ofItem(ModItems.steamsuit_plate));
        addUnique(l, 2, Tier.EPIC, ofItem(ModItems.steamsuit_boots));
        addUnique(l, 1, Tier.LEGENDARY, ofItem(Items.golden_apple, 1));

        return l;
    }

    /** 2. 大型异虫巢：高能核燃料（Pu-239/U-235 锭胚、四联棒、Watz 燃料球）、核弹弹药、虫肉（零刷怪蛋）。 */
    private static List<Entry> buildAlienHive() {
        List<Entry> l = new ArrayList<Entry>();

        add(l, 14, 4, 12, Tier.COMMON, ofItem(ModItems.glyphid_meat));
        add(l, 12, 2, 6,  Tier.UNCOMMON, ofItem(ModItems.radaway));
        add(l, 12, 4, 12, Tier.RARE, ofItem(ModItems.billet_u235));
        add(l, 12, 4, 12, Tier.RARE, ofItem(ModItems.billet_pu239));
        add(l, 8,  1, 3,  Tier.RARE, ofEnum(ModItems.rod_quad, BreedingRodType.class, "U238"));
        add(l, 8,  1, 3,  Tier.RARE, ofEnum(ModItems.rod_quad, BreedingRodType.class, "URANIUM"));
        add(l, 7,  1, 2,  Tier.RARE, ofEnum(ModItems.ammo_standard, EnumAmmo.class, "NUKE_STANDARD"));
        add(l, 6,  1, 2,  Tier.EPIC, ofEnum(ModItems.ammo_standard, EnumAmmo.class, "NUKE_DEMO"));
        add(l, 5,  1, 2,  Tier.EPIC, ofEnum(ModItems.ammo_standard, EnumAmmo.class, "NUKE_HIGH"));
        add(l, 7,  1, 4,  Tier.EPIC, ofEnum(ModItems.watz_pellet, EnumWatzType.class, "LES"));
        add(l, 5,  1, 3,  Tier.EPIC, ofEnum(ModItems.watz_pellet, EnumWatzType.class, "MEU"));
        add(l, 4,  1, 2,  Tier.LEGENDARY, ofEnum(ModItems.watz_pellet, EnumWatzType.class, "MES"));

        return l;
    }

    /** 3. 日落六号（下界高阶前哨站）：高端合金、电路、能量武器、HEV/NCRPA/环境服、罐头口粮。 */
    private static List<Entry> buildSunsetSix() {
        List<Entry> l = new ArrayList<Entry>();

        // 常见：口粮、工业结构材、常规板材
        add(l, 12, 4, 16, Tier.COMMON, ofItem(ModItems.twinkie));
        add(l, 10, 4, 16, Tier.COMMON, ofItem(ModItems.definitelyfood));
        add(l, 9,  2, 6,  Tier.COMMON, ofItem(ModItems.cheese));
        add(l, 8,  2, 5,  Tier.COMMON, ofEnum(ModItems.canned_conserve, EnumFoodType.class, "BEEF"));
        add(l, 8,  2, 5,  Tier.COMMON, ofEnum(ModItems.canned_conserve, EnumFoodType.class, "PIZZA"));
        add(l, 8,  2, 5,  Tier.COMMON, ofEnum(ModItems.canned_conserve, EnumFoodType.class, "SPAM"));
        add(l, 8,  2, 5,  Tier.COMMON, ofEnum(ModItems.canned_conserve, EnumFoodType.class, "STEW"));
        add(l, 10, 4, 12, Tier.COMMON, ofItem(ModItems.plate_steel));
        add(l, 8,  2, 6,  Tier.COMMON, ofMat(ModItems.plate_cast, Mats.MAT_STEEL));
        add(l, 8,  2, 6,  Tier.COMMON, ofMat(ModItems.plate_welded, Mats.MAT_STEEL));
        add(l, 8,  2, 6,  Tier.COMMON, ofMat(ModItems.pipe, Mats.MAT_STEEL));
        add(l, 7,  2, 6,  Tier.COMMON, ofMat(ModItems.bolt, Mats.MAT_DURA));
        add(l, 7,  4, 16, Tier.COMMON, ofBlock(ModBlocks.fluid_duct_neo));
        add(l, 7,  4, 16, Tier.COMMON, ofBlock(ModBlocks.red_cable));

        // 较稀有：高端合金、电路、抗辐、医疗、弹药
        add(l, 9,  2, 8,  Tier.UNCOMMON, ofItem(ModItems.ingot_dura_steel));
        add(l, 8,  2, 6,  Tier.UNCOMMON, ofItem(ModItems.ingot_ferrouranium));
        add(l, 8,  2, 6,  Tier.UNCOMMON, ofItem(ModItems.ingot_uranium_fuel));
        add(l, 7,  2, 6,  Tier.UNCOMMON, ofItem(ModItems.ingot_tcalloy));
        add(l, 7,  2, 6,  Tier.UNCOMMON, ofItem(ModItems.cell_uf6));
        add(l, 8,  2, 6,  Tier.UNCOMMON, ofItem(ModItems.radaway_strong));
        add(l, 7,  2, 5,  Tier.UNCOMMON, ofItem(ModItems.iv_xp));
        add(l, 6,  1, 3,  Tier.UNCOMMON, ofItem(ModItems.syringe_antidote));
        add(l, 7,  8, 24, Tier.UNCOMMON, ofEnum(ModItems.ammo_standard, EnumAmmo.class, "P9_JHP"));
        add(l, 7,  8, 24, Tier.UNCOMMON, ofEnum(ModItems.ammo_standard, EnumAmmo.class, "P9_AP"));
        add(l, 6,  4, 12, Tier.UNCOMMON, ofEnum(ModItems.ammo_standard, EnumAmmo.class, "CAPACITOR"));
        add(l, 7,  2, 5,  Tier.UNCOMMON, ofEnum(ModItems.circuit, EnumCircuitType.class, "ANALOG"));
        add(l, 6,  2, 4,  Tier.UNCOMMON, ofEnum(ModItems.circuit, EnumCircuitType.class, "BASIC"));
        add(l, 6,  2, 5,  Tier.UNCOMMON, ofMat(ModItems.wire_dense, Mats.MAT_STAR));

        // 稀有：星金属、联军钢、高阶电路、电池、武器与工具
        add(l, 6,  2, 5,  Tier.RARE, ofItem(ModItems.ingot_starmetal));
        add(l, 5,  1, 3,  Tier.RARE, ofItem(ModItems.ingot_combine_steel));
        add(l, 5,  1, 4,  Tier.RARE, ofItem(ModItems.ingot_pu238));
        add(l, 5,  2, 5,  Tier.RARE, ofItem(ModItems.ingot_pu_mix));
        add(l, 5,  1, 3,  Tier.RARE, ofEnum(ModItems.circuit, EnumCircuitType.class, "ADVANCED"));
        add(l, 4,  1, 2,  Tier.RARE, ofEnum(ModItems.circuit, EnumCircuitType.class, "BISMOID"));
        addUnique(l, 5, Tier.RARE, ofEnum(ModItems.battery_pack, EnumBatteryPack.class, "BATTERY_LEAD"));
        addUnique(l, 4, Tier.RARE, ofEnum(ModItems.battery_pack, EnumBatteryPack.class, "CAPACITOR_NIOBIUM"));
        addUnique(l, 4, Tier.RARE, ofItem(ModItems.pellet_rtg));
        addUnique(l, 4, Tier.RARE, ofItem(ModItems.gun_uzi));
        addUnique(l, 4, Tier.RARE, ofItem(ModItems.gun_laser_pistol));
        addUnique(l, 4, Tier.RARE, ofItem(ModItems.starmetal_sword));
        addUnique(l, 4, Tier.RARE, ofItem(com.makentmgreatagain.init.ModItems.cobalt_tungsten_sword));
        addUnique(l, 3, Tier.RARE, ofItem(ModItems.drill_titanium));

        // 极稀有 / 传说：HEV / EnvSuit / NCRPA、中微子透镜、Sa 苹果
        addUnique(l, 3, Tier.EPIC, ofItem(ModItems.envsuit_helmet));
        addUnique(l, 3, Tier.EPIC, ofItem(ModItems.envsuit_plate));
        addUnique(l, 3, Tier.EPIC, ofItem(ModItems.envsuit_legs));
        addUnique(l, 3, Tier.EPIC, ofItem(ModItems.envsuit_boots));
        addUnique(l, 2, Tier.EPIC, ofItem(ModItems.hev_helmet));
        addUnique(l, 2, Tier.EPIC, ofItem(ModItems.hev_plate));
        addUnique(l, 2, Tier.EPIC, ofItem(ModItems.hev_legs));
        addUnique(l, 2, Tier.EPIC, ofItem(ModItems.hev_boots));
        addUnique(l, 2, Tier.EPIC, ofItem(ModItems.ncrpa_helmet));
        addUnique(l, 2, Tier.EPIC, ofItem(ModItems.ncrpa_plate));
        addUnique(l, 2, Tier.EPIC, ofItem(ModItems.ncrpa_legs));
        addUnique(l, 2, Tier.EPIC, ofItem(ModItems.ncrpa_boots));
        addUnique(l, 2, Tier.LEGENDARY, ofItem(ModItems.neutrino_lens));
        addUnique(l, 1, Tier.LEGENDARY, ofItem(ModItems.apple_schrabidium));
        addUnique(l, 1, Tier.LEGENDARY, ofItem(Items.golden_apple, 1));

        return l;
    }

    /** 4. 核金字塔（平顶山核遗迹）：核矿、金锭、铅钢板、抗辐药剂、电路与电池。 */
    private static List<Entry> buildPyramidNuclear() {
        List<Entry> l = new ArrayList<Entry>();

        add(l, 14, 3, 10, Tier.COMMON, ofItem(ModItems.ingot_lead));
        add(l, 12, 3, 10, Tier.COMMON, ofItem(ModItems.ingot_steel));
        add(l, 10, 2, 8,  Tier.COMMON, ofItem(Items.gold_ingot));
        add(l, 10, 2, 6,  Tier.COMMON, ofItem(ModItems.powder_yellowcake));
        add(l, 9,  2, 6,  Tier.COMMON, ofItem(ModItems.radaway));
        add(l, 8,  2, 5,  Tier.UNCOMMON, ofItem(ModItems.ingot_uranium));
        add(l, 7,  2, 5,  Tier.UNCOMMON, ofItem(ModItems.billet_u235));
        add(l, 6,  1, 3,  Tier.RARE, ofItem(ModItems.ingot_plutonium));
        add(l, 6,  1, 3,  Tier.RARE, ofEnum(ModItems.circuit, EnumCircuitType.class, "BASIC"));
        addUnique(l, 5, Tier.RARE, ofEnum(ModItems.battery_pack, EnumBatteryPack.class, "BATTERY_LITHIUM"));
        addUnique(l, 3, Tier.EPIC, ofItem(ModItems.pellet_rtg_weak));

        return l;
    }

    /** 5. 地下核研究所（深埋平原地堡）：核素锭胚、军械弹药、T-51/钴/防化服、铜线圈、罐头饮料。 */
    private static List<Entry> buildUndergroundNucle() {
        List<Entry> l = new ArrayList<Entry>();

        // 常见：基础金属、化工原料、食物饮料、建材
        add(l, 14, 4, 14, Tier.COMMON, ofItem(ModItems.ingot_steel));
        add(l, 12, 4, 12, Tier.COMMON, ofItem(ModItems.plate_steel));
        add(l, 12, 4, 12, Tier.COMMON, ofItem(ModItems.ingot_lead));
        add(l, 10, 4, 16, Tier.COMMON, ofItem(ModItems.sulfur));
        add(l, 10, 4, 12, Tier.COMMON, ofItem(ModItems.fluorite));
        add(l, 9,  2, 6,  Tier.COMMON, ofItem(ModItems.motor));
        add(l, 9,  2, 6,  Tier.COMMON, ofItem(ModItems.coil_copper));
        add(l, 8,  2, 6,  Tier.COMMON, ofItem(ModItems.coil_copper_torus));
        add(l, 8,  4, 12, Tier.COMMON, ofMat(ModItems.wire_fine, Mats.MAT_COPPER));
        add(l, 7,  2, 8,  Tier.COMMON, ofMat(ModItems.wire_fine, Mats.MAT_GOLD));
        add(l, 7,  2, 6,  Tier.COMMON, ofBlock(ModBlocks.steel_scaffold));
        add(l, 9,  4, 12, Tier.COMMON, ofItem(ModItems.bottle_nuka));
        add(l, 8,  2, 6,  Tier.COMMON, ofItem(ModItems.twinkie));
        add(l, 8,  2, 6,  Tier.COMMON, ofItem(ModItems.cheese));
        add(l, 7,  2, 5,  Tier.COMMON, ofItem(ModItems.coffee));
        add(l, 7,  2, 4,  Tier.COMMON, ofEnum(ModItems.canned_conserve, EnumFoodType.class, "TUNA"));
        add(l, 7,  2, 4,  Tier.COMMON, ofEnum(ModItems.canned_conserve, EnumFoodType.class, "MILK"));

        // 较稀有：特种金属、辐射药剂、核燃料胚、常规步枪/霰弹弹药
        add(l, 9,  2, 8,  Tier.UNCOMMON, ofItem(ModItems.ingot_beryllium));
        add(l, 8,  2, 6,  Tier.UNCOMMON, ofItem(ModItems.ingot_cobalt));
        add(l, 8,  2, 6,  Tier.UNCOMMON, ofItem(ModItems.ingot_ferrouranium));
        add(l, 8,  4, 10, Tier.UNCOMMON, ofItem(ModItems.billet_uranium));
        add(l, 8,  2, 6,  Tier.UNCOMMON, ofItem(ModItems.radaway));
        add(l, 7,  2, 5,  Tier.UNCOMMON, ofItem(ModItems.radx));
        add(l, 7,  2, 6,  Tier.UNCOMMON, ofItem(ModItems.iv_xp));
        add(l, 7,  2, 6,  Tier.UNCOMMON, ofItem(ModItems.part_lithium));
        add(l, 8,  12, 32, Tier.UNCOMMON, ofEnum(ModItems.ammo_standard, EnumAmmo.class, "R762_FMJ"));
        add(l, 8,  12, 32, Tier.UNCOMMON, ofEnum(ModItems.ammo_standard, EnumAmmo.class, "R556_FMJ"));
        add(l, 7,  6, 16, Tier.UNCOMMON, ofEnum(ModItems.ammo_standard, EnumAmmo.class, "BMG50_FMJ"));
        add(l, 6,  2, 5,  Tier.UNCOMMON, ofEnum(ModItems.circuit, EnumCircuitType.class, "PCB"));
        add(l, 6,  1, 4,  Tier.UNCOMMON, ofEnum(ModItems.circuit, EnumCircuitType.class, "ANALOG"));
        addUnique(l, 4, Tier.UNCOMMON, ofItem(ModItems.hazmat_helmet));
        addUnique(l, 4, Tier.UNCOMMON, ofItem(ModItems.hazmat_plate));
        addUnique(l, 4, Tier.UNCOMMON, ofItem(ModItems.hazmat_legs));
        addUnique(l, 4, Tier.UNCOMMON, ofItem(ModItems.hazmat_boots));

        // 稀有：钚/浓缩铀、增殖棒、RTG 弱燃料球、军械与钴甲
        add(l, 6,  2, 5,  Tier.RARE, ofItem(ModItems.ingot_plutonium));
        add(l, 6,  1, 4,  Tier.RARE, ofItem(ModItems.ingot_u235));
        add(l, 6,  1, 4,  Tier.RARE, ofItem(ModItems.ingot_pu239));
        add(l, 5,  2, 5,  Tier.RARE, ofItem(ModItems.billet_uranium_fuel));
        add(l, 5,  1, 3,  Tier.RARE, ofItem(ModItems.cell_puf6));
        add(l, 5,  1, 3,  Tier.RARE, ofItem(ModItems.cell_tritium));
        add(l, 5,  1, 3,  Tier.RARE, ofItem(ModItems.pellet_rtg_weak));
        add(l, 5,  1, 2,  Tier.RARE, ofEnum(ModItems.rod_dual, BreedingRodType.class, "U235"));
        add(l, 5,  1, 2,  Tier.RARE, ofEnum(ModItems.rod_quad, BreedingRodType.class, "PU239"));
        add(l, 5,  2, 5,  Tier.RARE, ofItem(ModItems.ingot_weaponsteel));
        add(l, 4,  1, 2,  Tier.RARE, ofEnum(ModItems.ammo_standard, EnumAmmo.class, "NUKE_STANDARD"));
        addUnique(l, 4, Tier.RARE, ofEnum(ModItems.battery_pack, EnumBatteryPack.class, "BATTERY_LITHIUM"));
        addUnique(l, 4, Tier.RARE, ofItem(ModItems.gun_g3));
        addUnique(l, 4, Tier.RARE, ofItem(ModItems.gun_stg77));
        addUnique(l, 4, Tier.RARE, ofItem(ModItems.gun_autoshotgun));
        addUnique(l, 3, Tier.RARE, ofItem(ModItems.gun_flaregun));
        addUnique(l, 3, Tier.RARE, ofItem(ModItems.cobalt_helmet));
        addUnique(l, 3, Tier.RARE, ofItem(ModItems.cobalt_plate));
        addUnique(l, 3, Tier.RARE, ofItem(ModItems.cobalt_legs));
        addUnique(l, 3, Tier.RARE, ofItem(ModItems.cobalt_boots));

        // 极稀有 / 传说：T-51 动力甲、胖子核弹发射器、核弹头、恶魔核心
        addUnique(l, 2, Tier.EPIC, ofItem(ModItems.t51_helmet));
        addUnique(l, 2, Tier.EPIC, ofItem(ModItems.t51_plate));
        addUnique(l, 2, Tier.EPIC, ofItem(ModItems.t51_legs));
        addUnique(l, 2, Tier.EPIC, ofItem(ModItems.t51_boots));
        addUnique(l, 2, Tier.EPIC, ofItem(ModItems.gun_fatman));
        addUnique(l, 2, Tier.EPIC, ofItem(ModItems.warhead_nuclear));
        addUnique(l, 1, Tier.LEGENDARY, ofItem(ModItems.demon_core_closed));

        return l;
    }

    /** 6. 大型发电站（工业火电厂）：煤粉/灰烬、钢/红铜/土星合金、涡轮叶片、流体罐、消防/检修工具。 */
    private static List<Entry> buildLargePowerPlant() {
        List<Entry> l = new ArrayList<Entry>();

        // 常见：燃料煤粉、灰烬、工业金属、常规耗材、工人口粮
        add(l, 15, 6, 24, Tier.COMMON, ofItem(ModItems.powder_coal));
        add(l, 12, 4, 16, Tier.COMMON, ofItem(ModItems.powder_lignite));
        add(l, 12, 4, 16, Tier.COMMON, ofEnum(ModItems.powder_ash, EnumAshType.class, "COAL"));
        add(l, 10, 4, 16, Tier.COMMON, ofEnum(ModItems.powder_ash, EnumAshType.class, "MISC"));
        add(l, 12, 3, 10, Tier.COMMON, ofItem(ModItems.ingot_steel));
        add(l, 10, 4, 12, Tier.COMMON, ofItem(ModItems.powder_iron));
        add(l, 10, 4, 12, Tier.COMMON, ofItem(ModItems.powder_copper));
        add(l, 9,  4, 12, Tier.COMMON, ofItem(Items.redstone));
        add(l, 8,  2, 8,  Tier.COMMON, ofItem(Items.gold_ingot));
        add(l, 8,  4, 12, Tier.COMMON, ofItem(Items.clay_ball));
        add(l, 8,  1, 4,  Tier.COMMON, ofFluid(ModItems.fluid_tank_full, "WATER"));
        add(l, 7,  1, 3,  Tier.COMMON, ofFluid(ModItems.fluid_tank_full, "LUBRICANT"));
        add(l, 7,  1, 3,  Tier.COMMON, ofFluid(ModItems.fluid_barrel_full, "WATER"));
        add(l, 9,  2, 6,  Tier.COMMON, ofItem(ModItems.coffee));
        add(l, 9,  2, 6,  Tier.COMMON, ofItem(ModItems.twinkie));
        add(l, 8,  2, 6,  Tier.COMMON, ofItem(ModItems.cheese));
        add(l, 7,  1, 4,  Tier.COMMON, ofItem(ModItems.can_creature));
        add(l, 7,  1, 4,  Tier.COMMON, ofItem(ModItems.can_smart));

        // 较稀有：红铜/耐钢、滤芯、铸造板、消防设备、检修零件
        add(l, 9,  2, 6,  Tier.UNCOMMON, ofItem(ModItems.ingot_red_copper));
        add(l, 8,  2, 6,  Tier.UNCOMMON, ofItem(ModItems.powder_dura_steel));
        add(l, 8,  1, 4,  Tier.UNCOMMON, ofMat(ModItems.plate_cast, Mats.MAT_STEEL));
        add(l, 7,  2, 6,  Tier.UNCOMMON, ofItem(ModItems.plate_weaponsteel));
        add(l, 7,  1, 3,  Tier.UNCOMMON, ofItem(ModItems.filter_coal));
        add(l, 6,  1, 2,  Tier.UNCOMMON, ofItem(ModItems.bottle_quantum));
        addUnique(l, 6, Tier.UNCOMMON, ofItem(ModItems.gun_fireext));
        addUnique(l, 5, Tier.UNCOMMON, ofItem(com.makentmgreatagain.init.ModItems.auto_extinguisher));
        addUnique(l, 5, Tier.UNCOMMON, ofItem(ModItems.gas_mask_filter));
        addUnique(l, 5, Tier.UNCOMMON, ofItem(ModItems.geiger_counter));
        addUnique(l, 5, Tier.UNCOMMON, ofItem(ModItems.servo_set));
        addUnique(l, 5, Tier.UNCOMMON, ofBlock(ModBlocks.spotlight_incandescent));

        // 稀有：涡轮叶片、电池组、土星合金、钛甲与工具
        addUnique(l, 6, Tier.RARE, ofItem(ModItems.blades_steel));
        addUnique(l, 5, Tier.RARE, ofItem(ModItems.blades_titanium));
        add(l, 5,  1, 3,  Tier.RARE, ofItem(ModItems.ingot_saturnite));
        addUnique(l, 6, Tier.RARE, ofEnum(ModItems.battery_pack, EnumBatteryPack.class, "BATTERY_REDSTONE"));
        addUnique(l, 5, Tier.RARE, ofEnum(ModItems.battery_pack, EnumBatteryPack.class, "BATTERY_LEAD"));
        addUnique(l, 4, Tier.RARE, ofEnum(ModItems.battery_pack, EnumBatteryPack.class, "BATTERY_LITHIUM"));
        addUnique(l, 4, Tier.RARE, ofItem(ModItems.titanium_helmet));
        addUnique(l, 4, Tier.RARE, ofItem(ModItems.titanium_plate));
        addUnique(l, 4, Tier.RARE, ofItem(ModItems.titanium_legs));
        addUnique(l, 4, Tier.RARE, ofItem(ModItems.titanium_boots));
        addUnique(l, 4, Tier.RARE, ofItem(ModItems.titanium_sword));
        addUnique(l, 4, Tier.RARE, ofItem(ModItems.armor_battery));

        // 极稀有：附魔装备模组/高能电池
        addUnique(l, 2, Tier.EPIC, ofItem(ModItems.ballistic_gauntlet));
        addUnique(l, 2, Tier.EPIC, ofItem(ModItems.pads_slime));
        addUnique(l, 2, Tier.EPIC, ofItem(ModItems.heart_piece));

        return l;
    }
}
