package com.makentmgreatagain.recipes;

import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;

import com.hbm.blocks.machine.NTMAnvil;
import com.hbm.inventory.RecipesCommon.AStack;
import com.hbm.inventory.RecipesCommon.ComparableStack;
import com.hbm.inventory.RecipesCommon.OreDictStack;
import com.hbm.inventory.recipes.AssemblyMachineRecipes;
import com.hbm.inventory.recipes.anvil.AnvilRecipes;
import com.hbm.inventory.recipes.anvil.AnvilRecipes.AnvilConstructionRecipe;
import com.hbm.inventory.recipes.anvil.AnvilSmithingRecipe;
import com.hbm.inventory.recipes.loader.GenericRecipe;
import com.hbm.inventory.recipes.loader.GenericRecipes;
import com.hbm.items.machine.ItemBlueprints;
import com.makentmgreatagain.MakeNTMGreatAgain;
import com.makentmgreatagain.init.ModItems;

import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;

/**
 * 把 HBM 砧的配方转换成装配机配方，并生成「空模板 + 砧 → 等级模板」。
 *
 * <p>过滤：模具/锻模、板（装甲板除外）、线、管、壳、流体管道、警报声轨、稀土分解。
 * 等级池累计：tierN 含所有 tierLower <= N 的配方，暗黑砧含全部。</p>
 *
 * <p>所有转换配方均采用基于输入/输出与最低砧等级的 64-bit FNV-1a 内容哈希 ID（{@code mnga.anvil.h.*}），
 * 并在每次重建前清空旧池条目；锻造模板直接对实时 {@code AnvilRecipes.getSmithing()} 幂等判重，
 * 彻底根除联机同步、{@code /ntmreload} 与落日七号切档导致的模板消失或编号错位。</p>
 */
public final class AnvilAssemblyTemplates {

    public static final String POOL_PREFIX = "mnga.anvil.";
    public static final String POOL_MURKY = POOL_PREFIX + "murky";
    private static final String RECIPE_HASH_PREFIX = POOL_PREFIX + "h.";
    private static final String RECIPE_LEGACY_PREFIX = POOL_PREFIX + "recipe.";

    private AnvilAssemblyTemplates() {
    }

    public static void register() {
        if(AnvilRecipes.getConstruction() == null || AnvilRecipes.getConstruction().isEmpty()) {
            MakeNTMGreatAgain.LOG.warn("[MNGA] AnvilAssemblyTemplates: construction recipe list is empty, skipped.");
            return;
        }

        clearPreviousAnvilAssemblyRecipes();

        int added = 0;
        int skipped = 0;
        Map<String, Integer> usedIdCounts = new HashMap<String, Integer>();

        for(int i = 0; i < AnvilRecipes.getConstruction().size(); i++) {
            AnvilConstructionRecipe recipe = AnvilRecipes.getConstruction().get(i);
            if(recipe == null) continue;

            try {
                if(!eligible(recipe)) { skipped++; continue; }

                AStack[] inputs = expand(recipe.input.toArray(new AStack[0]));

                List<ItemStack> stacks = new ArrayList<ItemStack>();
                List<Float> chances = new ArrayList<Float>();
                readOutputs(recipe, stacks, chances);

                if(stacks.isEmpty()) { skipped++; continue; }

                String name = buildStableAnvilAssemblyId(recipe.tierLower, inputs, stacks, chances, usedIdCounts);
                if(AssemblyMachineRecipes.INSTANCE.recipeNameMap.containsKey(name)) continue;

                int level = levelOf(recipe.tierLower);
                int duration = 100 + (level - 1) * 100;       // 5s + 5s/级
                long power = 100L << (level - 1);              // 100 HE/t 起，每级翻倍
                GenericRecipe converted = new GenericRecipe(name).setup(duration, power);
                converted.inputItems(inputs);

                GenericRecipes.IOutput[] outputs = new GenericRecipes.IOutput[stacks.size()];
                for(int k = 0; k < stacks.size(); k++) {
                    outputs[k] = new GenericRecipes.ChanceOutput(stacks.get(k), chances.get(k));
                }
                converted.outputItems(outputs);
                converted.setPoolsAllow528(poolsFor(recipe.tierLower));

                RecipeRegistrar.add(AssemblyMachineRecipes.INSTANCE, converted);
                added++;

            } catch(Throwable t) {
                MakeNTMGreatAgain.LOG.warn("[MNGA] AnvilAssemblyTemplates: failed converting recipe " + i, t);
            }
        }

        addSmithingRecipes();

        MakeNTMGreatAgain.LOG.info("[MNGA] AnvilAssemblyTemplates: " + added
                + " assembly recipes added, " + skipped + " skipped.");
    }

    /** 重建前清理旧的铁砧转换装配机配方及对应蓝图池列表，避免切档/重载后残留禁用配方或重复条目。 */
    private static void clearPreviousAnvilAssemblyRecipes() {
        for(int n = 1; n <= 8; n++) {
            GenericRecipes.blueprintPools.remove(POOL_PREFIX + "tier" + n);
        }
        GenericRecipes.blueprintPools.remove(POOL_MURKY);

        if(AssemblyMachineRecipes.INSTANCE == null || AssemblyMachineRecipes.INSTANCE.recipeOrderedList == null) return;
        Iterator<GenericRecipe> it = AssemblyMachineRecipes.INSTANCE.recipeOrderedList.iterator();
        while(it.hasNext()) {
            GenericRecipe rec = it.next();
            if(rec == null) continue;
            String id = rec.getInternalName();
            if(id != null && (id.startsWith(RECIPE_HASH_PREFIX) || id.startsWith(RECIPE_LEGACY_PREFIX))) {
                it.remove();
                AssemblyMachineRecipes.INSTANCE.recipeNameMap.remove(id);
                GenericRecipes.nameToRecipeGlobal.remove(id);
            }
        }
    }

    /** 基于物品注册名（非易变数字 ID）、元数据、数量与最低砧等级生成跨 JVM 确定性 64-bit FNV-1a ID。 */
    private static String buildStableAnvilAssemblyId(int tierLower, AStack[] inputs,
            List<ItemStack> outputs, List<Float> chances, Map<String, Integer> usedCounts) {
        List<String> inKeys = new ArrayList<String>(inputs.length);
        for(int i = 0; i < inputs.length; i++) {
            AStack a = inputs[i];
            if(a == null) continue;
            if(a instanceof OreDictStack) {
                OreDictStack od = (OreDictStack) a;
                inKeys.add("OD:" + od.name + "x" + od.stacksize);
            } else if(a instanceof ComparableStack) {
                ComparableStack cs = (ComparableStack) a;
                String reg = cs.item != null ? String.valueOf(Item.itemRegistry.getNameForObject(cs.item)) : "null";
                inKeys.add("CS:" + reg + ":" + cs.meta + "x" + cs.stacksize);
            } else {
                inKeys.add(a.toString());
            }
        }
        Collections.sort(inKeys);

        List<String> outKeys = new ArrayList<String>(outputs.size());
        for(int i = 0; i < outputs.size(); i++) {
            ItemStack st = outputs.get(i);
            float ch = (i < chances.size() && chances.get(i) != null) ? chances.get(i).floatValue() : 1.0F;
            if(st == null || st.getItem() == null) continue;
            String reg = String.valueOf(Item.itemRegistry.getNameForObject(st.getItem()));
            outKeys.add(reg + ":" + st.getItemDamage() + "x" + st.stackSize + "@" + Math.round(ch * 10000.0F));
        }
        Collections.sort(outKeys);

        String sig = "T=" + tierLower + "|I=" + inKeys + "|O=" + outKeys;
        long h = 0xcbf29ce484222325L;
        for(int i = 0; i < sig.length(); i++) {
            h ^= sig.charAt(i);
            h *= 0x100000001b3L;
        }
        String base = RECIPE_HASH_PREFIX + Long.toHexString(h);
        Integer prev = usedCounts.get(base);
        if(prev == null) {
            usedCounts.put(base, Integer.valueOf(1));
            return base;
        }
        int next = prev.intValue() + 1;
        usedCounts.put(base, Integer.valueOf(next));
        return base + "." + next;
    }

    /** 读取 AnvilOutput 的 stack/chance。AnvilOutput 是包私有类，只能反射。 */
    private static void readOutputs(AnvilConstructionRecipe recipe, List<ItemStack> stacks, List<Float> chances) throws Exception {
        Field f = recipe.getClass().getField("output");
        List<?> outs = (List<?>) f.get(recipe);
        if(outs == null) return;

        for(Object o : outs) {
            if(o == null) continue;
            Field sf = o.getClass().getDeclaredField("stack");
            sf.setAccessible(true);
            ItemStack stack = (ItemStack) sf.get(o);
            if(stack == null) continue;

            float chance = 1F;
            try {
                Field cf = o.getClass().getDeclaredField("chance");
                cf.setAccessible(true);
                chance = cf.getFloat(o);
            } catch(Throwable ignored) {
            }

            stacks.add(stack.copy());
            chances.add(chance);
        }
    }

    /** 普通等级 1~8；暗黑砧按第 9 级处理。 */
    private static int levelOf(int tierLower) {
        if(tierLower >= 1916169) return 9;
        if(tierLower < 1) return 1;
        if(tierLower > 8) return 8;
        return tierLower;
    }

    private static String[] poolsFor(int tierLower) {
        List<String> pools = new ArrayList<String>();
        for(int n = 1; n <= 8; n++) {
            if(tierLower <= n) pools.add(POOL_PREFIX + "tier" + n);
        }
        pools.add(POOL_MURKY);
        return pools.toArray(new String[0]);
    }

    private static boolean eligible(AnvilConstructionRecipe recipe) {
        for(AStack input : recipe.input) {
            if(bannedInput(input)) return false;
        }

        try {
            Field f = recipe.getClass().getField("output");
            List<?> outs = (List<?>) f.get(recipe);
            for(Object o : outs) {
                Field sf = o.getClass().getDeclaredField("stack");
                sf.setAccessible(true);
                ItemStack stack = (ItemStack) sf.get(o);
                if(stack != null && bannedOutput(stack.getItem())) return false;
            }
        } catch(Throwable t) {
            return false;
        }

        return true;
    }

    private static boolean bannedInput(AStack input) {
        if(!(input instanceof ComparableStack)) return false;
        ComparableStack comp = (ComparableStack) input;
        if(comp.item == null) return false;

        // 模具/锻模和稀土分解的输入不进装配机；板/线/管/壳作为材料仍可使用
        if(isMoldOrStamp(comp.item)) return true;
        if(comp.item == com.hbm.items.ModItems.chunk_ore) return true;
        return false;
    }

    private static boolean bannedOutput(Item item) {
        if(item == null) return true;

        if(isMoldOrStamp(item)) return true;
        if(item == com.hbm.items.ModItems.wire_fine) return true;
        if(item == com.hbm.items.ModItems.pipe) return true;
        if(item == com.hbm.items.ModItems.shell) return true;
        if(item == com.hbm.items.ModItems.siren_track) return true;

        String name = item.getUnlocalizedName();
        if(name == null) name = "";
        if(name.startsWith("tile.fluid_duct")) return true;

        // 板：保留装甲板
        if(name.startsWith("item.plate_") && !name.startsWith("item.plate_armor")) return true;

        return false;
    }

    private static boolean isMoldOrStamp(Item item) {
        String name = item.getUnlocalizedName();
        if(name == null) return false;
        return name.contains("stamp") || name.contains("mold");
    }

    /** 超过单格堆叠上限（如不可堆叠物品上限 1 或常规上限 64）的输入拆成多个 AStack，避免触发 GenericRecipe.checkStackLimit 异常。 */
    private static AStack[] expand(AStack[] inputs) {
        List<AStack> out = new ArrayList<AStack>();
        for(AStack input : inputs) {
            int max = maxStackLimit(input);
            int left = input.stacksize;
            if(left <= 0) left = 1;
            while(left > 0) {
                int part = Math.min(left, max);
                out.add(input.copy(part));
                left -= part;
            }
        }
        return out.toArray(new AStack[0]);
    }

    private static int maxStackLimit(AStack input) {
        int max = 64;
        if(input instanceof ComparableStack) {
            ComparableStack comp = (ComparableStack) input;
            if(comp.item != null) {
                max = comp.item.getItemStackLimit(comp.toStack());
            }
        }
        return max < 1 ? 1 : Math.min(max, 64);
    }

    /** 空模板 + 对应等级砧 → 该等级装配模板。直接对当前 AnvilRecipes.getSmithing() 实时判重，避免联机/重载清空后丢失。 */
    private static void addSmithingRecipes() {
        List<AnvilSmithingRecipe> smithing = AnvilRecipes.getSmithing();
        if(smithing == null || ModItems.blank_template == null) return;

        ItemStack blankProbe = new ItemStack(ModItems.blank_template);

        for(Map.Entry<Integer, List<NTMAnvil>> entry : NTMAnvil.tierMap.entrySet()) {
            int tier = entry.getKey();
            String pool = tier == 1916169 ? POOL_MURKY : POOL_PREFIX + "tier" + tier;

            for(NTMAnvil anvil : entry.getValue()) {
                if(anvil == null) continue;

                ItemStack output = ItemBlueprints.make(pool);
                ItemStack anvilProbe = new ItemStack(anvil);
                if(hasSmithingRecipe(smithing, blankProbe, anvilProbe, output)) {
                    continue;
                }

                AnvilSmithingRecipe recipe = new AnvilSmithingRecipe(
                        0,
                        output,
                        new ComparableStack(ModItems.blank_template),
                        new ComparableStack(anvil));
                smithing.add(recipe);
            }
        }
    }

    private static boolean hasSmithingRecipe(List<AnvilSmithingRecipe> smithing,
            ItemStack leftProbe, ItemStack rightProbe, ItemStack expectedOut) {
        for(int i = 0; i < smithing.size(); i++) {
            AnvilSmithingRecipe r = smithing.get(i);
            if(r == null) continue;
            if(r.matches(leftProbe, rightProbe) && ItemStack.areItemStacksEqual(r.getSimpleOutput(), expectedOut)) {
                return true;
            }
        }
        return false;
    }
}
