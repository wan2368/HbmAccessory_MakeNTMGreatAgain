package com.makentmgreatagain.compat.nei;

import java.util.List;

import com.makentmgreatagain.recipes.DistillTowerRecipes;
import com.makentmgreatagain.recipes.DistillTowerRecipes.ChemicalRecipe;

import net.minecraft.util.StatCollector;

/**
 * 模块化精馏塔酿酒精馏 (WD 模式) 的 NEI 独立配方展示页。
 */
public class DistillTowerWDHandler extends DistillTowerHandler {

	public static final String KEY_WD = "makentmgreatagain.distill_tower_wd";

	@Override
	protected String getHandlerKey() {
		return KEY_WD;
	}

	@Override
	protected List<ChemicalRecipe> getRecipeList() {
		return DistillTowerRecipes.getAllBrew();
	}

	@Override
	public String getRecipeName() {
		return StatCollector.translateToLocal("mnga.distill.nei.wd_title");
	}
}
