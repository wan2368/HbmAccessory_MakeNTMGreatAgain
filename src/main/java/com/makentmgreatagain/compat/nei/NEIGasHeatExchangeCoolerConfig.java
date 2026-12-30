package com.makentmgreatagain.compat.nei;

import com.makentmgreatagain.MakeNTMGreatAgain;

import codechicken.nei.api.API;
import codechicken.nei.api.IConfigureNEI;

public class NEIGasHeatExchangeCoolerConfig implements IConfigureNEI {

	@Override
	public void loadConfig() {
		GasHeatExchangeCoolerHandler handler = new GasHeatExchangeCoolerHandler();
		API.registerRecipeHandler(handler);
		API.registerUsageHandler(handler);
	}

	@Override
	public String getName() {
		return "MakeNTMGreatAgain - Gas Heat Exchange Cooler";
	}

	@Override
	public String getVersion() {
		return MakeNTMGreatAgain.VERSION;
	}
}
