package com.makentmgreatagain.compat.nei;

import com.makentmgreatagain.MakeNTMGreatAgain;

import codechicken.nei.api.API;
import codechicken.nei.api.IConfigureNEI;

/**
 * 模块化精馏塔 (CD 化工流程) 的 NEI 插件入口。
 */
public class NEIDistillTowerConfig implements IConfigureNEI {

	@Override
	public void loadConfig() {
		DistillTowerHandler handler = new DistillTowerHandler();
		API.registerRecipeHandler(handler);
		API.registerUsageHandler(handler);

		DistillTowerWDHandler wdHandler = new DistillTowerWDHandler();
		API.registerRecipeHandler(wdHandler);
		API.registerUsageHandler(wdHandler);
	}

	@Override
	public String getName() {
		return "MakeNTMGreatAgain - Modular Distillation Column";
	}

	@Override
	public String getVersion() {
		return MakeNTMGreatAgain.VERSION;
	}
}
