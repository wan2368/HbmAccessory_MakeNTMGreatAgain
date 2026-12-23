package com.makentmgreatagain.turbine;

import com.hbm.inventory.fluid.FluidType;
import com.hbm.inventory.fluid.Fluids;

/**
 * 模块化奇数截面蒸汽涡轮（3×3 ~ 15×15）硬核朗肯循环物理模型。
 *
 * <p>仅支持 4 种 HBM 蒸汽：{@code STEAM / HOTSTEAM / SUPERHOTSTEAM / ULTRAHOTSTEAM}。</p>
 * <p>核心真实物理机制：</p>
 * <ul>
 *   <li><b>渐扩膨胀与背压壅塞</b>：前窄后宽符合蒸汽绝热膨胀规律（最高 +18% 效率），
 *       前宽后窄触发严重背压壅塞（最低 0.42×）；相邻变径差过大产生突扩涡流损耗；</li>
 *   <li><b>均流空腔与叶顶漏汽</b>：突扩处的纯空腔可充当稳压扩压室抵消大部分湍流损失；
 *       内腔未填满的居中奇数正方形叶片芯（含 1×1）产生叶顶旁通漏汽损耗；</li>
 *   <li><b>逐级压力/温度梯度</b>：沿进汽端→排汽端蒸汽档位线性递减，
 *       高压首级用耐热材质（CMB/锆钛）、低压末级用普通钢可实现零降效完美级配。</li>
 * </ul>
 */
public final class ModularTurbineMath {

	private ModularTurbineMath() { }

	public static final int MIN_DIAMETER = 3;
	public static final int MAX_DIAMETER = 15;
	public static final int MAX_LENGTH = 24;

	/** 支持的 4 种蒸汽档位（顺序严格由低到高） */
	public static final int TIER_STEAM = 0;
	public static final int TIER_HOT = 1;
	public static final int TIER_SUPERHOT = 2;
	public static final int TIER_ULTRAHOT = 3;

	/** 构型类型 */
	public static final int PROFILE_UNIFORM = 0;
	public static final int PROFILE_DIVERGING = 1;
	public static final int PROFILE_CONVERGING = 2;
	public static final int PROFILE_MIXED = 3;
	public static final int PROFILE_LAVAL = 4;

	/** 最高允许热力学效率上限（优异渐扩/拉瓦尔构型配高阶叶片与强化机壳可突破 100%，最高 125%）。 */
	public static final double MAX_EFFICIENCY = 1.25D;

	public static int getSteamTier(FluidType type) {
		if(type == null) return -1;
		if(type == Fluids.STEAM) return TIER_STEAM;
		if(type == Fluids.HOTSTEAM) return TIER_HOT;
		if(type == Fluids.SUPERHOTSTEAM) return TIER_SUPERHOT;
		if(type == Fluids.ULTRAHOTSTEAM) return TIER_ULTRAHOT;
		return -1;
	}

	public static FluidType getSteamFluid(int tier) {
		switch(tier) {
		case TIER_HOT:      return Fluids.HOTSTEAM;
		case TIER_SUPERHOT: return Fluids.SUPERHOTSTEAM;
		case TIER_ULTRAHOT: return Fluids.ULTRAHOTSTEAM;
		default:            return Fluids.STEAM;
		}
	}

	public static FluidType getExhaustFluid(FluidType input) {
		if(input == Fluids.STEAM) return Fluids.SPENTSTEAM;
		if(input == Fluids.HOTSTEAM) return Fluids.STEAM;
		if(input == Fluids.SUPERHOTSTEAM) return Fluids.HOTSTEAM;
		if(input == Fluids.ULTRAHOTSTEAM) return Fluids.SUPERHOTSTEAM;
		return Fluids.NONE;
	}

	public static boolean isAllowedSteam(FluidType type) {
		return getSteamTier(type) >= 0;
	}

	/** 5 档叶片材质参数 */
	public static final class BladeSpec {
		public final int meta;
		public final String key;
		public final int maxSteamTier;
		public final double throughputMult;
		public final double effBase;
		public final double flywheelMass;
		public final boolean stormImmune;

		private BladeSpec(int meta, String key, int maxSteamTier, double throughputMult,
				double effBase, double flywheelMass, boolean stormImmune) {
			this.meta = meta;
			this.key = key;
			this.maxSteamTier = maxSteamTier;
			this.throughputMult = throughputMult;
			this.effBase = effBase;
			this.flywheelMass = flywheelMass;
			this.stormImmune = stormImmune;
		}
	}

	public static final BladeSpec[] BLADES = new BladeSpec[] {
		new BladeSpec(0, "steel",       TIER_STEAM,    1.0D, 0.90D, 1.00D, false),
		new BladeSpec(1, "titanium",    TIER_HOT,      1.5D, 0.96D, 0.85D, false),
		new BladeSpec(2, "durasteel",   TIER_SUPERHOT, 2.2D, 1.02D, 1.25D, false),
		new BladeSpec(3, "zircaloy_ti", TIER_SUPERHOT, 2.0D, 1.00D, 1.15D, true),
		new BladeSpec(4, "cmb",         TIER_ULTRAHOT, 3.5D, 1.12D, 1.50D, true)
	};

	public static BladeSpec getBlade(int meta) {
		if(meta < 0 || meta >= BLADES.length) return BLADES[0];
		return BLADES[meta];
	}

	/** 3 档发电机定子参数（铜 / 金 / BSCCO） */
	public static final class StatorSpec {
		public final int meta;
		public final String key;
		public final long maxPowerPerTick;
		public final double effMult;

		private StatorSpec(int meta, String key, long maxPowerPerTick, double effMult) {
			this.meta = meta;
			this.key = key;
			this.maxPowerPerTick = maxPowerPerTick;
			this.effMult = effMult;
		}
	}

	public static final StatorSpec[] STATORS = new StatorSpec[] {
		new StatorSpec(0, "copper",    250_000L, 0.92D),
		new StatorSpec(1, "gold",      900_000L, 0.97D),
		new StatorSpec(2, "bscco",   3_000_000L, 1.00D)
	};

	public static StatorSpec getStator(int meta) {
		if(meta < 0 || meta >= STATORS.length) return STATORS[0];
		return STATORS[meta];
	}

	public static int getIdealStagesMin(int tier) {
		switch(tier) {
		case TIER_HOT:      return 4;
		case TIER_SUPERHOT: return 5;
		case TIER_ULTRAHOT: return 6;
		default:            return 3;
		}
	}

	public static int getIdealStagesMax(int tier) {
		switch(tier) {
		case TIER_HOT:      return 9;
		case TIER_SUPERHOT: return 10;
		case TIER_ULTRAHOT: return 12;
		default:            return 8;
		}
	}

	public static int getIdealDiameterMin(int tier) {
		switch(tier) {
		case TIER_HOT:      return 5;
		case TIER_SUPERHOT: return 7;
		case TIER_ULTRAHOT: return 9;
		default:            return 3;
		}
	}

	public static int getIdealDiameterMax(int tier) {
		switch(tier) {
		case TIER_HOT:      return 9;
		case TIER_SUPERHOT: return 13;
		case TIER_ULTRAHOT: return 15;
		default:            return 7;
		}
	}

	/**
	 * 有效气动流通截面积（按连续环形截面 {@code (outerD - 1)²} 折算：3→4、5→16、7→36、9→64…），
	 * 消除方块离散尺寸下 {@code 3×3 (1²)} 跳到 {@code 5×5 (3²)} 出现 9 倍面积断崖的反直觉误判。
	 */
	public static double getEffectiveFlowArea(int outerD) {
		double effD = Math.max(1.0D, outerD - 1.0D);
		return effD * effD;
	}

	/** 理想渐扩比区间（按有效气动截面积 {@link #getEffectiveFlowArea} 计：3→5 为 4.0，5→7 为 2.25，3→7 为 9.0）。 */
	public static double getIdealExpansionMin(int tier) {
		switch(tier) {
		case TIER_HOT:      return 1.5D;
		case TIER_SUPERHOT: return 2.0D;
		case TIER_ULTRAHOT: return 2.5D;
		default:            return 1.2D;
		}
	}

	public static double getIdealExpansionMax(int tier) {
		switch(tier) {
		case TIER_HOT:      return 5.5D;
		case TIER_SUPERHOT: return 9.5D;
		case TIER_ULTRAHOT: return 16.0D;
		default:            return 4.2D;
		}
	}

	/** 单格内腔每 tick 基准冷却配方次数（严格对齐 HBM 工业汽轮机 1000:100:10:1 蒸汽级联比） */
	public static double getBaseOpsPerBore(int tier) {
		switch(tier) {
		case TIER_HOT:      return 900.0D;
		case TIER_SUPERHOT: return 90.0D;
		case TIER_ULTRAHOT: return 9.0D;
		default:            return 90.0D;
		}
	}

	/** 警示位掩码（只降效不炸机） */
	public static final int WARN_UNDER_STAGES   = 1;
	public static final int WARN_OVER_STAGES    = 2;
	public static final int WARN_DIAMETER_SMALL = 4;
	public static final int WARN_DIAMETER_LARGE = 8;
	public static final int WARN_MATERIAL_LOW   = 16;
	public static final int WARN_CONVERGING     = 32;
	public static final int WARN_ABRUPT_STEP    = 64;
	public static final int WARN_TIP_LEAKAGE    = 128;
	public static final int WARN_EXCESS_CAVITY  = 256;
	public static final int WARN_OVER_EXPAND    = 512;

	public static final class TurbineMetrics {
		public double efficiency = 0.0D;
		public double stageFactor = 1.0D;
		public double diameterFactor = 1.0D;
		public double expansionFactor = 1.0D;
		public double cavityFactor = 1.0D;
		public double tipSealFactor = 1.0D;
		public double materialFactor = 1.0D;
		public double avgThroughputMult = 1.0D;
		public double flywheelMass = 1.0D;
		public double underRatedShare = 0.0D;
		public int maxOpsPerTick = 0;
		public int warnings = 0;
		public int profileType = PROFILE_UNIFORM;
		public int inletD = 3;
		public int exitD = 3;
		public int cavityCount = 0;
	}

	/** 描述单个内腔层（顺序严格从定子进汽端 → 对面排汽端）。 */
	public static final class SliceSpec {
		public final int outerR;     // 1..7（对应外径 3..15）
		public final int bladeR;     // -1 = 空腔层；0 = 1×1；1 = 3×3 ...
		public final int[] counts;   // 该层 5 种材质叶片计数
		public final int totalBlades;

		public SliceSpec(int outerR, int bladeR, int[] counts) {
			this.outerR = outerR;
			this.bladeR = bladeR;
			this.counts = counts;
			int sum = 0;
			if(counts != null) {
				for(int c : counts) sum += c;
			}
			this.totalBlades = sum;
		}

		public int getOuterD() { return outerR * 2 + 1; }
		public int getBoreD() { return Math.max(1, outerR * 2 - 1); }
		public int getBoreArea() { int b = getBoreD(); return b * b; }
		public int getBladeArea() { return bladeR < 0 ? 0 : (bladeR * 2 + 1) * (bladeR * 2 + 1); }
	}

	/** 兼容旧版固定截面调用。 */
	public static TurbineMetrics evaluate(int diameter, int stages, int[] bladeCounts, int statorMeta, FluidType steam) {
		int r = Math.max(1, (diameter - 1) / 2);
		SliceSpec[] slices = new SliceSpec[Math.max(1, stages)];
		int[] perStage = new int[BLADES.length];
		for(int i = 0; i < BLADES.length; i++) {
			perStage[i] = (bladeCounts != null && i < bladeCounts.length) ? Math.max(0, bladeCounts[i] / Math.max(1, stages)) : 0;
		}
		for(int s = 0; s < slices.length; s++) {
			slices[s] = new SliceSpec(r, r - 1, perStage);
		}
		return evaluateSlices(slices, statorMeta, steam);
	}

	/** 硬核逐层热力学评价（slices 必须严格按“进汽端 → 排汽端”排序）。 */
	public static TurbineMetrics evaluateSlices(SliceSpec[] slices, int statorMeta, FluidType steam) {
		TurbineMetrics m = new TurbineMetrics();
		int tier = getSteamTier(steam);
		if(tier < 0 || slices == null || slices.length == 0) return m;

		int activeStages = 0;
		int cavityCount = 0;
		int minBoreArea = Integer.MAX_VALUE;
		long sumBladeArea = 0L;
		long sumBoreArea = 0L;
		long totalAllBlades = 0L;
		double weightedEff = 0.0D;
		double weightedFlow = 0.0D;
		double weightedMass = 0.0D;

		int firstOuterD = slices[0].getOuterD();
		int lastOuterD = slices[slices.length - 1].getOuterD();
		int minOuterD = firstOuterD;
		int maxOuterD = firstOuterD;
		int incSteps = 0;
		int decSteps = 0;
		int abruptSteps = 0;
		int bufferedAbrupt = 0;
		int neededCavities = 0;

		for(int i = 0; i < slices.length; i++) {
			SliceSpec sl = slices[i];
			int od = sl.getOuterD();
			if(od < minOuterD) minOuterD = od;
			if(od > maxOuterD) maxOuterD = od;
			int ba = sl.getBoreArea();
			if(ba < minBoreArea) minBoreArea = ba;
			sumBoreArea += ba;

			if(sl.bladeR < 0 || sl.totalBlades <= 0) {
				cavityCount++;
			} else {
				activeStages++;
				sumBladeArea += sl.getBladeArea();
			}

			if(i > 0) {
				int prevD = slices[i - 1].getOuterD();
				int delta = od - prevD;
				if(delta > 0) incSteps++;
				else if(delta < 0) decSteps++;
				if(Math.abs(delta) > 2) {
					abruptSteps++;
					// 相邻任一侧为纯空腔均压室即视为有效缓冲
					boolean hasBuffer = (slices[i - 1].bladeR < 0) || (sl.bladeR < 0);
					if(hasBuffer) {
						bufferedAbrupt++;
						neededCavities++;
					}
				}
			}
		}

		m.inletD = firstOuterD;
		m.exitD = lastOuterD;
		m.cavityCount = cavityCount;
		if(activeStages <= 0) return m;

		// 判定构型：等径 / 单调渐扩 / 单调渐缩 / 拉瓦尔缩放 (中→小喉部→中/大) / 杂乱变径
		int throatFirst = -1;
		int throatLast = -1;
		for(int i = 0; i < slices.length; i++) {
			if(slices[i].getOuterD() == minOuterD) {
				if(throatFirst < 0) throatFirst = i;
				throatLast = i;
			}
		}
		boolean isLavalProfile = false;
		if(incSteps > 0 && decSteps > 0 && firstOuterD > minOuterD && lastOuterD > minOuterD
				&& lastOuterD >= firstOuterD && throatFirst > 0 && throatLast < slices.length - 1) {
			boolean ok = true;
			// 喉部区间内必须保持最小截面，排除多峰波浪形 (如 5-3-5-3-5)
			for(int i = throatFirst; i <= throatLast; i++) {
				if(slices[i].getOuterD() != minOuterD) { ok = false; break; }
			}
			// 喉部前段单调收敛 (中→小)
			for(int i = 1; ok && i <= throatFirst; i++) {
				if(slices[i].getOuterD() > slices[i - 1].getOuterD()) ok = false;
			}
			// 喉部后段单调扩张 (小→中→大)
			for(int i = throatLast + 1; ok && i < slices.length; i++) {
				if(slices[i].getOuterD() < slices[i - 1].getOuterD()) ok = false;
			}
			isLavalProfile = ok;
		}

		if(incSteps > 0 && decSteps == 0) m.profileType = PROFILE_DIVERGING;
		else if(decSteps > 0 && incSteps == 0) m.profileType = PROFILE_CONVERGING;
		else if(isLavalProfile) m.profileType = PROFILE_LAVAL;
		else if(incSteps > 0 && decSteps > 0) m.profileType = PROFILE_MIXED;
		else m.profileType = PROFILE_UNIFORM;

		// ---- 1. 逐级压力/温度梯度下的材质匹配 + 叶顶漏汽密封 ----
		int kActive = 0;
		double weightedMatPenalty = 0.0D;
		double weightedTipEff = 0.0D;
		double tipPenaltyWeight = 0.0D;
		boolean anyUnderRated = false;
		boolean anyTipLeak = false;

		for(int i = 0; i < slices.length; i++) {
			SliceSpec sl = slices[i];
			if(sl.bladeR < 0 || sl.totalBlades <= 0) continue;

			// 沿进汽端 → 排汽端蒸汽档位线性递减（真实高低压缸分级）
			double frac = (activeStages == 1) ? 0.0D : ((double) kActive / (double) (activeStages - 1));
			int localTier = Math.max(0, (int) Math.floor(tier * (1.0D - frac * 0.85D) + 0.001D));
			kActive++;

			// 叶顶旁通漏汽效率（满铺=1.0；1×1 置于大腔中基本空转）
			double fillRatio = Math.min(1.0D, (double) sl.getBladeArea() / (double) Math.max(1, sl.getBoreArea()));
			double stageTipEff = 1.0D;
			if(fillRatio < 0.999D) {
				stageTipEff = 0.25D + 0.75D * Math.pow(fillRatio, 1.35D);
				anyTipLeak = true;
			}
			weightedTipEff += stageTipEff * sl.getBoreArea();
			tipPenaltyWeight += sl.getBoreArea();

			// 该层材质抗温压校验（只对比 localTier，低压末级用钢零惩罚！）
			double stagePenalty = 0.0D;
			for(int bm = 0; bm < BLADES.length; bm++) {
				int cnt = (sl.counts != null && bm < sl.counts.length) ? sl.counts[bm] : 0;
				if(cnt <= 0) continue;
				BladeSpec spec = BLADES[bm];
				totalAllBlades += cnt;
				weightedEff += cnt * spec.effBase;
				weightedFlow += cnt * spec.throughputMult;
				weightedMass += cnt * spec.flywheelMass;
				if(spec.maxSteamTier < localTier) {
					int diff = localTier - spec.maxSteamTier; // 1..3
					double share = (double) cnt / (double) sl.totalBlades;
					stagePenalty += share * Math.min(0.60D, 0.22D * diff);
					anyUnderRated = true;
				}
			}
			weightedMatPenalty += stagePenalty;
		}
		if(totalAllBlades <= 0L) return m;

		double baseBladeEff = weightedEff / (double) totalAllBlades;
		m.avgThroughputMult = weightedFlow / (double) totalAllBlades;
		m.flywheelMass = Math.max(1.0D, (weightedMass / (double) totalAllBlades) * activeStages);

		double avgMatPenalty = weightedMatPenalty / (double) activeStages;
		m.underRatedShare = Math.min(1.0D, avgMatPenalty / 0.45D);
		m.materialFactor = Math.max(0.40D, 1.0D - avgMatPenalty);
		if(anyUnderRated) m.warnings |= WARN_MATERIAL_LOW;

		m.tipSealFactor = tipPenaltyWeight > 0.0D ? (weightedTipEff / tipPenaltyWeight) : 1.0D;
		if(anyTipLeak) m.warnings |= WARN_TIP_LEAKAGE;

		// ---- 2. 膨胀比 / 渐扩热效加成 / 拉瓦尔缩放冲动爆发 / 渐缩背压壅塞 ----
		double inletEffArea = getEffectiveFlowArea(firstOuterD);
		double exitEffArea = getEffectiveFlowArea(lastOuterD);
		double expRatio = exitEffArea / Math.max(1.0D, inletEffArea);
		double idealExpMin = getIdealExpansionMin(tier);
		double idealExpMax = getIdealExpansionMax(tier);
		double expFactor = 1.0D;
		double profileFlowMult = 1.0D;

		if(m.profileType == PROFILE_CONVERGING) {
			// 前宽后窄：严重背压壅塞
			double shrink = 1.0D - Math.min(1.0D, expRatio);
			expFactor = Math.max(0.42D, 1.0D - shrink * 0.72D);
			m.warnings |= WARN_CONVERGING;
		} else if(m.profileType == PROFILE_DIVERGING) {
			// 单调渐扩：极致热效率流（省蒸汽，最高 +18% 绝热膨胀加成）
			if(expRatio >= idealExpMin && expRatio <= idealExpMax) {
				double progress = Math.min(1.0D, (expRatio - 1.0D) / Math.max(0.5D, idealExpMax - 1.0D));
				expFactor = 1.06D + progress * 0.12D;
			} else if(expRatio > idealExpMax) {
				double over = Math.min(1.0D, (expRatio - idealExpMax) / Math.max(2.0D, idealExpMax));
				expFactor = Math.max(0.84D, 1.12D - over * 0.28D);
				m.warnings |= WARN_OVER_EXPAND;
			} else {
				expFactor = 1.04D + Math.min(0.06D, (expRatio - 1.0D) * 0.05D);
			}
		} else if(m.profileType == PROFILE_LAVAL) {
			// 拉瓦尔缩放（中→小喉部→中/大）：超音速冲动加速流，小幅让渡峰值热效换取 +15%~+35% 单机高吞吐
			boolean throatHasCavity = false;
			for(int i = Math.max(0, throatFirst - 1); i <= Math.min(slices.length - 1, throatLast + 1); i++) {
				if(slices[i].bladeR < 0 || slices[i].totalBlades <= 0) {
					throatHasCavity = true;
					break;
				}
			}
			double nozzleRatio = exitEffArea / Math.max(1.0D, getEffectiveFlowArea(minOuterD));
			if(lastOuterD > firstOuterD) {
				// 真正缩放扩张（中→小→大 / 中→小→中→大）：最高 +35% 吞吐 + 适度效率增益
				profileFlowMult = 1.25D + (throatHasCavity ? (tier >= TIER_HOT ? 0.10D : 0.05D) : 0.0D);
				if(nozzleRatio >= idealExpMin && nozzleRatio <= idealExpMax) {
					double progress = Math.min(1.0D, (nozzleRatio - 1.0D) / Math.max(0.5D, idealExpMax - 1.0D));
					expFactor = 1.04D + progress * 0.06D; // +4% ~ +10%
				} else if(nozzleRatio > idealExpMax) {
					double over = Math.min(1.0D, (nozzleRatio - idealExpMax) / Math.max(2.0D, idealExpMax));
					expFactor = Math.max(0.86D, 1.08D - over * 0.22D);
					m.warnings |= WARN_OVER_EXPAND;
				} else {
					expFactor = 1.02D + Math.min(0.04D, (nozzleRatio - 1.0D) * 0.03D);
				}
			} else {
				// 对称缩喉（中→小→中）：中性效率 +15%~+20% 冲动吞吐
				profileFlowMult = 1.15D + (throatHasCavity ? 0.05D : 0.0D);
				if(nozzleRatio > idealExpMax * 1.25D) {
					double over = Math.min(1.0D, (nozzleRatio - idealExpMax * 1.25D) / Math.max(2.0D, idealExpMax));
					expFactor = Math.max(0.88D, 1.00D - over * 0.12D);
					m.warnings |= WARN_OVER_EXPAND;
				} else {
					expFactor = 1.00D;
				}
			}
		} else if(m.profileType == PROFILE_MIXED) {
			// 无序凹凸混合：轻微流动损失
			expFactor = 0.90D;
			if(lastOuterD < firstOuterD) m.warnings |= WARN_CONVERGING;
		} else {
			// 等径直筒：高压蒸汽渴望膨胀而不得
			expFactor = (tier == TIER_STEAM) ? 1.00D : (1.0D - tier * 0.02D);
		}
		m.expansionFactor = expFactor;

		// ---- 3. 突扩湍流与空腔均压室补偿（允许轴向任意间隔留空，不再因多段空腔扣效） ----
		double cavFactor = 1.0D;
		int unbuffered = abruptSteps - bufferedAbrupt;
		if(unbuffered > 0) {
			cavFactor -= unbuffered * 0.09D;
			m.warnings |= WARN_ABRUPT_STEP;
		}
		if(bufferedAbrupt > 0) {
			// 空腔充当均流扩压室：大幅挽回突扩损失（净损仅 -2%）
			cavFactor -= bufferedAbrupt * 0.02D;
		}
		m.cavityFactor = Math.max(0.55D, cavFactor);

		// ---- 4. 有效做功级数曲线 ----
		int sMin = getIdealStagesMin(tier);
		int sMax = getIdealStagesMax(tier);
		double stageFactor = 1.0D;
		if(activeStages < sMin) {
			stageFactor = Math.max(0.45D, 1.0D - (sMin - activeStages) * 0.11D);
			m.warnings |= WARN_UNDER_STAGES;
		} else if(activeStages > sMax) {
			stageFactor = Math.max(0.40D, 1.0D - (activeStages - sMax) * 0.06D);
			m.warnings |= WARN_OVER_STAGES;
		}
		m.stageFactor = stageFactor;

		// ---- 5. 等效直径与蒸汽匹配（按平均内径） ----
		int avgD = (int) Math.round(Math.sqrt((double) sumBoreArea / slices.length)) + 2;
		int dMin = getIdealDiameterMin(tier);
		int dMax = getIdealDiameterMax(tier);
		double diamFactor = 1.0D;
		if(avgD < dMin) {
			diamFactor = Math.max(0.65D, 1.0D - ((dMin - avgD) / 2) * 0.08D);
			m.warnings |= WARN_DIAMETER_SMALL;
		} else if(avgD > dMax) {
			diamFactor = Math.max(0.65D, 1.0D - ((avgD - dMax) / 2) * 0.07D);
			m.warnings |= WARN_DIAMETER_LARGE;
		}
		m.diameterFactor = diamFactor;

		StatorSpec stator = getStator(statorMeta);
		m.efficiency = Math.min(MAX_EFFICIENCY, Math.max(0.12D, baseBladeEff * stageFactor * diamFactor
				* m.expansionFactor * m.cavityFactor * m.tipSealFactor * m.materialFactor * stator.effMult));

		// ---- 6. 吞吐上限：高压进汽段蒸汽密度高，渐扩/拉瓦尔构型不再被最细喉部死卡，而是按入口加权平均叶片扫掠面积平滑通流 ----
		double avgBladeArea = (double) sumBladeArea / (double) activeStages;
		double inletBoreArea = slices[0].getBoreArea();
		double effectiveArea;
		if(m.profileType == PROFILE_DIVERGING || m.profileType == PROFILE_LAVAL) {
			double inletFlowCap = (inletBoreArea + 2.0D) * 2.5D;
			effectiveArea = (avgBladeArea <= inletFlowCap)
					? avgBladeArea
					: (inletFlowCap + (avgBladeArea - inletFlowCap) * 0.35D);
		} else if(m.profileType == PROFILE_CONVERGING) {
			effectiveArea = Math.min(avgBladeArea, minBoreArea * 1.15D);
		} else if(m.profileType == PROFILE_MIXED) {
			effectiveArea = Math.min(avgBladeArea, minBoreArea * 1.60D + 2.0D);
		} else {
			effectiveArea = avgBladeArea;
		}
		double stageFlowBonus;
		if(activeStages < sMin) {
			stageFlowBonus = 0.55D + 0.25D * ((double) activeStages / (double) Math.max(1, sMin));
		} else if(activeStages <= sMax) {
			double t = (sMax > sMin) ? ((double) (activeStages - sMin) / (double) (sMax - sMin)) : 1.0D;
			stageFlowBonus = 0.80D + 0.40D * t;
		} else {
			stageFlowBonus = 1.20D;
		}
		m.maxOpsPerTick = Math.max(1, (int) Math.round(getBaseOpsPerBore(tier) * Math.max(1.0D, effectiveArea)
				* m.avgThroughputMult * stageFlowBonus * profileFlowMult));
		return m;
	}
}
