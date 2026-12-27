package com.makentmgreatagain.recipes;

import com.hbm.inventory.FluidStack;
import com.hbm.inventory.RecipesCommon.ComparableStack;
import com.hbm.inventory.fluid.FluidType;
import com.hbm.inventory.fluid.Fluids;
import com.hbm.inventory.recipes.ChemicalPlantRecipes;
import com.hbm.inventory.recipes.SolidificationRecipes;
import com.hbm.inventory.recipes.loader.GenericRecipe;
import com.hbm.items.machine.ItemFluidIcon;
import com.hbm.util.Tuple.Pair;
import com.makentmgreatagain.compat.HBMVersionCompat;
import com.makentmgreatagain.hook.LongProcessFluidHook;
import com.makentmgreatagain.init.ModFluids;
import com.makentmgreatagain.init.ModItems;

import net.minecraft.item.ItemStack;

/**
 * 高危废液 / 废气无害化中和与核工回收配方：
 * <ul>
 *   <li><b>第一部分（常驻 · {@code makentmgreatagain.disposal.*}）</b>：
 *       全模式可用，覆盖氯气、硫酸、硝酸、氢氟酸、光气、二氧化硫、氨、芥子气的无害化中和与副产回收。</li>
 *   <li><b>第二部分（长流程特有 · {@code makentmgreatagain.lp.*} 与固化机 4 条一对一配方）</b>：
 *       仅在 {@link LongProcessFluidHook#isLongProcessActive()} 为真时挂载（含联机服务端权威同步），
 *       覆盖液态/气态核废料、六氟化铀/钚、三硫化Sa/Sa酸、液态/贫化液态钍盐的固化与回收。</li>
 * </ul>
 *
 * <p>严格不修改任何 HBM 原版配方；所有配方按原版/附属最廉价上游制作成本核算回收率，绝不产生永动机漏洞。</p>
 */
public final class LongProcessDisposalRecipes {

    private static final String LP_PREFIX = "makentmgreatagain.lp.";

    private static final String[] LP_CHEM_IDS = new String[] {
            "makentmgreatagain.lp.wastefluid_cement",
            "makentmgreatagain.lp.wastegas_scrub",
            "makentmgreatagain.lp.uf6_hydrolysis",
            "makentmgreatagain.lp.puf6_hydrolysis",
            "makentmgreatagain.lp.sas3_lye",
            "makentmgreatagain.lp.schrabidic_lye",
            "makentmgreatagain.lp.thorium_salt_lye",
            "makentmgreatagain.lp.thorium_salt_depleted_lye"
    };

    private LongProcessDisposalRecipes() {
    }

    /** 判断配方名是否属于长流程模式动态配方（供 RecipeLedger 跳过升级回滚）。 */
    public static boolean isLongProcessOnlyRecipeId(String name) {
        return name != null && name.startsWith(LP_PREFIX);
    }

    /** 注册化工厂配方：第一部分常驻 + 第二部分按长流程开关动态增删。 */
    public static void registerChemicalPlantRecipes() {
        if (ChemicalPlantRecipes.INSTANCE == null) return;
        registerPermanentChemicalRecipes();
        if (LongProcessFluidHook.isLongProcessActive()) {
            registerLongProcessChemicalRecipes();
        } else {
            removeLongProcessChemicalRecipes();
        }
    }

    /** 注册工业固化机配方（仅长流程模式生效，严格一对一单物品输出）。 */
    public static void registerSolidificationRecipes() {
        if (SolidificationRecipes.recipes == null) return;
        if (!LongProcessFluidHook.isLongProcessActive()) {
            removeOwnSolidificationIfPresent(Fluids.WASTEFLUID, com.hbm.items.ModItems.nuclear_waste);
            removeOwnSolidificationIfPresent(Fluids.WASTEGAS, com.hbm.items.ModItems.nuclear_waste_tiny);
            removeOwnSolidificationIfPresent(Fluids.SAS3, com.hbm.items.ModItems.nugget_schrabidium);
            removeOwnSolidificationIfPresent(Fluids.THORIUM_SALT, com.hbm.items.ModItems.nugget_th232);
            return;
        }

        // 9a. 液态核废料 1000 -> 核废料 ×1
        putSolidificationIfAbsent(Fluids.WASTEFLUID, 1_000, new ItemStack(com.hbm.items.ModItems.nuclear_waste, 1));
        // 10a. 气态核废料 1000 -> 小撮核废料 ×3
        putSolidificationIfAbsent(Fluids.WASTEGAS, 1_000, new ItemStack(com.hbm.items.ModItems.nuclear_waste_tiny, 3));
        // 12a. 三硫化Sa 1000 -> Sa326粒 ×8（上游 9 粒，89% 回收，严格一对一）
        putSolidificationIfAbsent(Fluids.SAS3, 1_000, new ItemStack(com.hbm.items.ModItems.nugget_schrabidium, 8));
        // 13a. 液态钍盐 1000 -> 钍232粒 ×8（上游 9 粒，89% 回收，严格一对一）
        putSolidificationIfAbsent(Fluids.THORIUM_SALT, 1_000, new ItemStack(com.hbm.items.ModItems.nugget_th232, 8));
    }

    // ==================== 第一部分：常驻化工厂配方（1~8） ====================

    private static void registerPermanentChemicalRecipes() {
        FluidType saltWater = resolveFluid(ModFluids.SALT_WATER);
        FluidType ammonia = resolveFluid(ModFluids.AMMONIA);
        FluidType hf = resolveFluid(ModFluids.HYDROFLUORIC_ACID);
        FluidType so2 = resolveFluid(ModFluids.SULFUR_DIOXIDE);
        FluidType nitrogen = resolveFluid(ModFluids.NITROGEN);

        // 1a. 氯气 + 碱液 -> 盐水 + 水
        if (valid(saltWater) && !hasChem("makentmgreatagain.disposal.chlorine_lye")) {
            RecipeRegistrar.add(ChemicalPlantRecipes.INSTANCE, new GenericRecipe("makentmgreatagain.disposal.chlorine_lye")
                    .setupNamed(80, 200L)
                    .setIcon(ItemFluidIcon.make(saltWater, 1_500))
                    .inputFluids(new FluidStack(Fluids.CHLORINE, 1_000), new FluidStack(Fluids.LYE, 1_000))
                    .outputFluids(new FluidStack(saltWater, 1_500), new FluidStack(Fluids.WATER, 500)));
        }

        // 1b. 氯气 + 石灰石粉 + 水 -> 盐粉 + 水 + 二氧化碳
        if (ModItems.powder_salt != null && com.hbm.items.ModItems.powder_limestone != null
                && !hasChem("makentmgreatagain.disposal.chlorine_lime")) {
            RecipeRegistrar.add(ChemicalPlantRecipes.INSTANCE, new GenericRecipe("makentmgreatagain.disposal.chlorine_lime")
                    .setupNamed(100, 250L)
                    .setIcon(ModItems.powder_salt)
                    .inputItems(new ComparableStack(com.hbm.items.ModItems.powder_limestone, 2))
                    .inputFluids(new FluidStack(Fluids.CHLORINE, 1_000), new FluidStack(Fluids.WATER, 1_000))
                    .outputItems(new ItemStack(ModItems.powder_salt, 2))
                    .outputFluids(new FluidStack(Fluids.WATER, 1_000), new FluidStack(Fluids.CARBONDIOXIDE, 500)));
        }

        // 2b. 硫酸 + 碱液 -> 盐水 + 水（石灰石中和硫酸出石膏已有 makentmgreatagain.limestone.gypsum，不重复注册）
        if (valid(saltWater) && !hasChem("makentmgreatagain.disposal.sulfuric_lye")) {
            RecipeRegistrar.add(ChemicalPlantRecipes.INSTANCE, new GenericRecipe("makentmgreatagain.disposal.sulfuric_lye")
                    .setupNamed(80, 200L)
                    .setIcon(ItemFluidIcon.make(Fluids.WATER, 1_000))
                    .inputFluids(new FluidStack(Fluids.SULFURIC_ACID, 1_000), new FluidStack(Fluids.LYE, 1_000))
                    .outputFluids(new FluidStack(saltWater, 1_000), new FluidStack(Fluids.WATER, 1_000)));
        }

        // 3a. 硝酸 + 碱液 -> 硝石粉 ×1 + 水（100% 收回硝石粉）
        if (com.hbm.items.ModItems.niter != null && !hasChem("makentmgreatagain.disposal.nitric_lye")) {
            RecipeRegistrar.add(ChemicalPlantRecipes.INSTANCE, new GenericRecipe("makentmgreatagain.disposal.nitric_lye")
                    .setupNamed(80, 200L)
                    .setIcon(com.hbm.items.ModItems.niter)
                    .inputFluids(new FluidStack(Fluids.NITRIC_ACID, 1_000), new FluidStack(Fluids.LYE, 500))
                    .outputItems(new ItemStack(com.hbm.items.ModItems.niter, 1))
                    .outputFluids(new FluidStack(Fluids.WATER, 1_000)));
        }

        // 3b. 硝酸 + 氨 -> 工业肥料 ×4 + 水（同时消化两股红线流体）
        if (valid(ammonia) && com.hbm.items.ModItems.powder_fertilizer != null
                && !hasChem("makentmgreatagain.disposal.nitric_ammonia")) {
            RecipeRegistrar.add(ChemicalPlantRecipes.INSTANCE, new GenericRecipe("makentmgreatagain.disposal.nitric_ammonia")
                    .setupNamed(100, 250L)
                    .setIcon(com.hbm.items.ModItems.powder_fertilizer)
                    .inputFluids(new FluidStack(Fluids.NITRIC_ACID, 1_000), new FluidStack(ammonia, 1_000))
                    .outputItems(new ItemStack(com.hbm.items.ModItems.powder_fertilizer, 4))
                    .outputFluids(new FluidStack(Fluids.WATER, 1_000)));
        }

        // 4. 氢氟酸 2500 + 石灰石粉 ×2 -> 氟石粉 ×1 + 水 2000 + 二氧化碳 1000（对齐 1 氟石 -> 2500 氢氟酸，100% 回氟防刷）
        if (valid(hf) && com.hbm.items.ModItems.powder_limestone != null && com.hbm.items.ModItems.fluorite != null
                && !hasChem("makentmgreatagain.disposal.hf_lime")) {
            RecipeRegistrar.add(ChemicalPlantRecipes.INSTANCE, new GenericRecipe("makentmgreatagain.disposal.hf_lime")
                    .setupNamed(120, 300L)
                    .setIcon(com.hbm.items.ModItems.fluorite)
                    .inputItems(new ComparableStack(com.hbm.items.ModItems.powder_limestone, 2))
                    .inputFluids(new FluidStack(hf, 2_500))
                    .outputItems(new ItemStack(com.hbm.items.ModItems.fluorite, 1))
                    .outputFluids(new FluidStack(Fluids.WATER, 2_000), new FluidStack(Fluids.CARBONDIOXIDE, 1_000)));
        }

        // 5. 光气 + 碱液 + 水 -> 盐水 + 二氧化碳
        if (valid(saltWater) && !hasChem("makentmgreatagain.disposal.phosgene_lye")) {
            RecipeRegistrar.add(ChemicalPlantRecipes.INSTANCE, new GenericRecipe("makentmgreatagain.disposal.phosgene_lye")
                    .setupNamed(100, 300L)
                    .setIcon(ItemFluidIcon.make(saltWater, 1_000))
                    .inputFluids(new FluidStack(Fluids.PHOSGENE, 1_000), new FluidStack(Fluids.LYE, 1_000), new FluidStack(Fluids.WATER, 500))
                    .outputFluids(new FluidStack(saltWater, 1_000), new FluidStack(Fluids.CARBONDIOXIDE, 1_000)));
        }

        // 6. 二氧化硫 + 石灰石粉 + 水 -> 石膏 ×1 + 二氧化碳
        if (valid(so2) && ModItems.gypsum != null && com.hbm.items.ModItems.powder_limestone != null
                && !hasChem("makentmgreatagain.disposal.so2_lime")) {
            RecipeRegistrar.add(ChemicalPlantRecipes.INSTANCE, new GenericRecipe("makentmgreatagain.disposal.so2_lime")
                    .setupNamed(100, 250L)
                    .setIcon(ModItems.gypsum)
                    .inputItems(new ComparableStack(com.hbm.items.ModItems.powder_limestone, 1))
                    .inputFluids(new FluidStack(so2, 1_000), new FluidStack(Fluids.WATER, 500))
                    .outputItems(new ItemStack(ModItems.gypsum, 1))
                    .outputFluids(new FluidStack(Fluids.CARBONDIOXIDE, 500)));
        }

        // 7a. 氨 + 硫酸 -> 工业肥料 ×3 + 水
        if (valid(ammonia) && com.hbm.items.ModItems.powder_fertilizer != null
                && !hasChem("makentmgreatagain.disposal.ammonia_sulfuric")) {
            RecipeRegistrar.add(ChemicalPlantRecipes.INSTANCE, new GenericRecipe("makentmgreatagain.disposal.ammonia_sulfuric")
                    .setupNamed(100, 250L)
                    .setIcon(com.hbm.items.ModItems.powder_fertilizer)
                    .inputFluids(new FluidStack(ammonia, 1_000), new FluidStack(Fluids.SULFURIC_ACID, 500))
                    .outputItems(new ItemStack(com.hbm.items.ModItems.powder_fertilizer, 3))
                    .outputFluids(new FluidStack(Fluids.WATER, 1_000)));
        }

        // 7b. 氨 + 氧气 -> 液氮 + 水（与航天版氮气自动对齐）
        if (valid(ammonia) && valid(nitrogen) && !hasChem("makentmgreatagain.disposal.ammonia_ox")) {
            RecipeRegistrar.add(ChemicalPlantRecipes.INSTANCE, new GenericRecipe("makentmgreatagain.disposal.ammonia_ox")
                    .setupNamed(100, 300L)
                    .setIcon(ItemFluidIcon.make(nitrogen, 500))
                    .inputFluids(new FluidStack(ammonia, 1_000), new FluidStack(Fluids.OXYGEN, 1_000))
                    .outputFluids(new FluidStack(nitrogen, 500), new FluidStack(Fluids.WATER, 1_500)));
        }

        // 8. 芥子气 + 碱液 + 过氧化氢 -> 硫粉 ×1 + 盐水 + 水（100% 收回硫粉）
        if (valid(saltWater) && com.hbm.items.ModItems.sulfur != null
                && !hasChem("makentmgreatagain.disposal.mustard_lye")) {
            RecipeRegistrar.add(ChemicalPlantRecipes.INSTANCE, new GenericRecipe("makentmgreatagain.disposal.mustard_lye")
                    .setupNamed(120, 350L)
                    .setIcon(com.hbm.items.ModItems.sulfur)
                    .inputFluids(new FluidStack(Fluids.MUSTARDGAS, 1_000), new FluidStack(Fluids.LYE, 500), new FluidStack(Fluids.PEROXIDE, 500))
                    .outputItems(new ItemStack(com.hbm.items.ModItems.sulfur, 1))
                    .outputFluids(new FluidStack(saltWater, 500), new FluidStack(Fluids.WATER, 500)));
        }
    }

    // ==================== 第二部分：长流程特有化工厂配方（9~13） ====================

    private static void registerLongProcessChemicalRecipes() {
        FluidType saltWater = resolveFluid(ModFluids.SALT_WATER);
        FluidType hf = resolveFluid(ModFluids.HYDROFLUORIC_ACID);

        // 9b. 液态核废料 + 水泥 + 水 -> 核废料 ×1 + 灰尘 ×1
        if (com.hbm.items.ModItems.nuclear_waste != null && com.hbm.items.ModItems.powder_cement != null
                && !hasChem("makentmgreatagain.lp.wastefluid_cement")) {
            RecipeRegistrar.add(ChemicalPlantRecipes.INSTANCE, new GenericRecipe("makentmgreatagain.lp.wastefluid_cement")
                    .setupNamed(120, 400L)
                    .setIcon(com.hbm.items.ModItems.nuclear_waste)
                    .inputItems(new ComparableStack(com.hbm.items.ModItems.powder_cement, 1))
                    .inputFluids(new FluidStack(Fluids.WASTEFLUID, 1_000), new FluidStack(Fluids.WATER, 500))
                    .outputItems(
                            new ItemStack(com.hbm.items.ModItems.nuclear_waste, 1),
                            new ItemStack(com.hbm.items.ModItems.dust, 1)));
        }

        // 10b. 气态核废料 + 煤粉 + 碱液 -> 小撮核废料 ×3 + 水
        if (com.hbm.items.ModItems.nuclear_waste_tiny != null && com.hbm.items.ModItems.powder_coal != null
                && !hasChem("makentmgreatagain.lp.wastegas_scrub")) {
            RecipeRegistrar.add(ChemicalPlantRecipes.INSTANCE, new GenericRecipe("makentmgreatagain.lp.wastegas_scrub")
                    .setupNamed(100, 350L)
                    .setIcon(com.hbm.items.ModItems.nuclear_waste_tiny)
                    .inputItems(new ComparableStack(com.hbm.items.ModItems.powder_coal, 1))
                    .inputFluids(new FluidStack(Fluids.WASTEGAS, 1_000), new FluidStack(Fluids.LYE, 500))
                    .outputItems(new ItemStack(com.hbm.items.ModItems.nuclear_waste_tiny, 3))
                    .outputFluids(new FluidStack(Fluids.WATER, 500)));
        }

        // 11a. 六氟化铀 1200 + 水 1000 -> 黄饼 ×1 + 氢氟酸 2000（100% 回黄饼，80% 氟回流）
        if (valid(hf) && com.hbm.items.ModItems.powder_yellowcake != null
                && !hasChem("makentmgreatagain.lp.uf6_hydrolysis")) {
            RecipeRegistrar.add(ChemicalPlantRecipes.INSTANCE, new GenericRecipe("makentmgreatagain.lp.uf6_hydrolysis")
                    .setupNamed(120, 500L)
                    .setIcon(com.hbm.items.ModItems.powder_yellowcake)
                    .inputFluids(new FluidStack(Fluids.UF6, 1_200), new FluidStack(Fluids.WATER, 1_000))
                    .outputItems(new ItemStack(com.hbm.items.ModItems.powder_yellowcake, 1))
                    .outputFluids(new FluidStack(hf, 2_000)));
        }

        // 11b. 六氟化钚 900 + 水 1000 -> 钚粉 ×1 + 氢氟酸 1500（100% 回钚粉，对齐 900 mB 批次）
        if (valid(hf) && com.hbm.items.ModItems.powder_plutonium != null
                && !hasChem("makentmgreatagain.lp.puf6_hydrolysis")) {
            RecipeRegistrar.add(ChemicalPlantRecipes.INSTANCE, new GenericRecipe("makentmgreatagain.lp.puf6_hydrolysis")
                    .setupNamed(160, 500L)
                    .setIcon(com.hbm.items.ModItems.powder_plutonium)
                    .inputFluids(new FluidStack(Fluids.PUF6, 900), new FluidStack(Fluids.WATER, 1_000))
                    .outputItems(new ItemStack(com.hbm.items.ModItems.powder_plutonium, 1))
                    .outputFluids(new FluidStack(hf, 1_500)));
        }

        // 12b. 三硫化Sa 1000 + 碱液 500 -> Sa326粒 ×8 + 硫粉 ×2 + 水 500（89% 回 Sa326 + 100% 回硫）
        if (com.hbm.items.ModItems.nugget_schrabidium != null && com.hbm.items.ModItems.sulfur != null
                && !hasChem("makentmgreatagain.lp.sas3_lye")) {
            RecipeRegistrar.add(ChemicalPlantRecipes.INSTANCE, new GenericRecipe("makentmgreatagain.lp.sas3_lye")
                    .setupNamed(160, 2_000L)
                    .setIcon(com.hbm.items.ModItems.nugget_schrabidium)
                    .inputFluids(new FluidStack(Fluids.SAS3, 1_000), new FluidStack(Fluids.LYE, 500))
                    .outputItems(
                            new ItemStack(com.hbm.items.ModItems.nugget_schrabidium, 8),
                            new ItemStack(com.hbm.items.ModItems.sulfur, 2))
                    .outputFluids(new FluidStack(Fluids.WATER, 500)));
        }

        // 12c. Sa酸 1000 + 碱液 1000 -> Sa326粒 ×4 + 灰尘 ×1 + 水 1000（对标混合机 4.5 粒成本，防永动）
        if (com.hbm.items.ModItems.nugget_schrabidium != null
                && !hasChem("makentmgreatagain.lp.schrabidic_lye")) {
            RecipeRegistrar.add(ChemicalPlantRecipes.INSTANCE, new GenericRecipe("makentmgreatagain.lp.schrabidic_lye")
                    .setupNamed(180, 2_500L)
                    .setIcon(com.hbm.items.ModItems.nugget_schrabidium)
                    .inputFluids(new FluidStack(Fluids.SCHRABIDIC, 1_000), new FluidStack(Fluids.LYE, 1_000))
                    .outputItems(
                            new ItemStack(com.hbm.items.ModItems.nugget_schrabidium, 4),
                            new ItemStack(com.hbm.items.ModItems.dust, 1))
                    .outputFluids(new FluidStack(Fluids.WATER, 1_000)));
        }

        // 13b. 液态钍盐 1000 + 碱液 1000 -> 钍232粒 ×8 + 盐水 1000
        if (valid(saltWater) && com.hbm.items.ModItems.nugget_th232 != null
                && !hasChem("makentmgreatagain.lp.thorium_salt_lye")) {
            RecipeRegistrar.add(ChemicalPlantRecipes.INSTANCE, new GenericRecipe("makentmgreatagain.lp.thorium_salt_lye")
                    .setupNamed(120, 600L)
                    .setIcon(com.hbm.items.ModItems.nugget_th232)
                    .inputFluids(new FluidStack(Fluids.THORIUM_SALT, 1_000), new FluidStack(Fluids.LYE, 1_000))
                    .outputItems(new ItemStack(com.hbm.items.ModItems.nugget_th232, 8))
                    .outputFluids(new FluidStack(saltWater, 1_000)));
        }

        // 13c. 贫化液态钍盐 1000 + 碱液 1000 -> 钍232粒 ×7 + 小撮核废料 ×1 + 盐水 1000
        if (valid(saltWater) && com.hbm.items.ModItems.nugget_th232 != null && com.hbm.items.ModItems.nuclear_waste_tiny != null
                && !hasChem("makentmgreatagain.lp.thorium_salt_depleted_lye")) {
            RecipeRegistrar.add(ChemicalPlantRecipes.INSTANCE, new GenericRecipe("makentmgreatagain.lp.thorium_salt_depleted_lye")
                    .setupNamed(120, 600L)
                    .setIcon(com.hbm.items.ModItems.nugget_th232)
                    .inputFluids(new FluidStack(Fluids.THORIUM_SALT_DEPLETED, 1_000), new FluidStack(Fluids.LYE, 1_000))
                    .outputItems(
                            new ItemStack(com.hbm.items.ModItems.nugget_th232, 7),
                            new ItemStack(com.hbm.items.ModItems.nuclear_waste_tiny, 1))
                    .outputFluids(new FluidStack(saltWater, 1_000)));
        }
    }

    private static void removeLongProcessChemicalRecipes() {
        for (int i = 0; i < LP_CHEM_IDS.length; i++) {
            String id = LP_CHEM_IDS[i];
            GenericRecipe removed = ChemicalPlantRecipes.INSTANCE.recipeNameMap.remove(id);
            if (removed != null) {
                ChemicalPlantRecipes.INSTANCE.recipeOrderedList.remove(removed);
                HBMVersionCompat.removeGlobalIndex(id);
            }
        }
    }

    private static void putSolidificationIfAbsent(FluidType type, int amountMb, ItemStack output) {
        if (!valid(type) || output == null || output.getItem() == null) return;
        if (!SolidificationRecipes.recipes.containsKey(type)) {
            SolidificationRecipes.recipes.put(type, new Pair<Integer, ItemStack>(Integer.valueOf(amountMb), output));
        }
    }

    private static void removeOwnSolidificationIfPresent(FluidType type, net.minecraft.item.Item expectedItem) {
        if (!valid(type) || expectedItem == null) return;
        Pair<Integer, ItemStack> existing = SolidificationRecipes.recipes.get(type);
        if (existing != null && existing.getValue() != null && existing.getValue().getItem() == expectedItem) {
            SolidificationRecipes.recipes.remove(type);
        }
    }

    private static FluidType resolveFluid(ModFluids.FluidDef def) {
        if (def == null || def.type == null) return Fluids.NONE;
        return def.type;
    }

    private static boolean valid(FluidType type) {
        return type != null && type != Fluids.NONE;
    }

    private static boolean hasChem(String id) {
        return ChemicalPlantRecipes.INSTANCE.recipeNameMap.containsKey(id);
    }
}
