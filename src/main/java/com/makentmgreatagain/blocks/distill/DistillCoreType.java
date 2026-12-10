package com.makentmgreatagain.blocks.distill;

/**
 * 模块化精馏塔内部 6 种核心构件类型枚举。
 * 每个枚举项对应一个可摆放方块以及成型后 {@link BlockDistillShellCore} 的 metadata（0..5）。
 */
public enum DistillCoreType {
	REBOILER(0, "distill_reboiler", "distill_reboiler", "distill_reboiler_top"),
	TRAY(1, "distill_tray", "distill_tray", "distill_tray_top"),
	COPPER_PACKING(2, "distill_packing_copper", "distill_packing_copper", null),
	LEAD_PACKING(3, "distill_packing_lead", "distill_packing_lead", null),
	CONDENSER(4, "distill_condenser", "distill_condenser", "distill_condenser_top"),
	VACUUM(5, "distill_vacuum", "distill_vacuum", "distill_vacuum_top");

	public final int meta;
	public final String registryName;
	public final String sideTexture;
	public final String topTexture;

	DistillCoreType(int meta, String registryName, String sideTexture, String topTexture) {
		this.meta = meta;
		this.registryName = registryName;
		this.sideTexture = sideTexture;
		this.topTexture = topTexture;
	}

	public static DistillCoreType byMeta(int meta) {
		DistillCoreType[] vals = values();
		if(meta >= 0 && meta < vals.length) return vals[meta];
		return REBOILER;
	}
}
