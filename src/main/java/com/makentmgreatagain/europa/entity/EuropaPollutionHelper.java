package com.makentmgreatagain.europa.entity;

import com.hbm.handler.pollution.PollutionHandler;
import com.hbm.handler.pollution.PollutionHandler.PollutionData;
import com.hbm.handler.pollution.PollutionHandler.PollutionType;

import net.minecraft.world.World;

/**
 * 欧罗巴污染度检测工具（直连 HBM 原版 {@link PollutionHandler}）：
 * <ul>
 *   <li>综合读取区块的烟尘 ({@code SOOT})、毒气 ({@code POISON}) 与重金属 ({@code HEAVYMETAL}) 污染，
 *       并抽样周边相邻区块取最大值，确保基地外侧烟囱/排气口的污染也能准确触发异虫级生态响应；</li>
 *   <li>阈值 {@link #HIGH_POLLUTION_THRESHOLD} 对齐 HBM 原版异虫蔓延区间（约 15 单位烟尘当量）。</li>
 * </ul>
 */
public final class EuropaPollutionHelper {

	/** 高污染触发阈值（对齐 HBM 原版 MobConfig.rampantScoutSpawnThresh ≈ 14~20）。 */
	public static final float HIGH_POLLUTION_THRESHOLD = 15.0F;

	private EuropaPollutionHelper() {}

	/** 读取单个坐标点的综合污染值（烟尘 + 1.5×毒气 + 2.0×重金属）。 */
	public static float getPointPollution(World world, int x, int y, int z) {
		if(world == null || world.isRemote) return 0.0F;
		try {
			PollutionData data = PollutionHandler.getPollutionData(world, x, y, z);
			if(data == null || data.pollution == null) return 0.0F;
			float soot = data.pollution[PollutionType.SOOT.ordinal()];
			float poison = data.pollution[PollutionType.POISON.ordinal()];
			float heavy = data.pollution[PollutionType.HEAVYMETAL.ordinal()];
			return soot + poison * 1.5F + heavy * 2.0F;
		} catch(Throwable ignored) {
			return 0.0F;
		}
	}

	/**
	 * 检测坐标及周边相邻 4 个区块（±16 格）内的最高综合污染值，
	 * 避免玩家恰好站在基地洁净角落而烟囱在隔壁区块时漏检。
	 */
	public static float getAreaPollution(World world, int x, int y, int z) {
		float max = getPointPollution(world, x, y, z);
		if(max >= HIGH_POLLUTION_THRESHOLD) return max;

		float n = getPointPollution(world, x, y, z - 16);
		if(n > max) max = n;
		float s = getPointPollution(world, x, y, z + 16);
		if(s > max) max = s;
		float e = getPointPollution(world, x + 16, y, z);
		if(e > max) max = e;
		float w = getPointPollution(world, x - 16, y, z);
		if(w > max) max = w;
		return max;
	}

	public static boolean isHighPollution(World world, int x, int y, int z) {
		return getAreaPollution(world, x, y, z) >= HIGH_POLLUTION_THRESHOLD;
	}
}
