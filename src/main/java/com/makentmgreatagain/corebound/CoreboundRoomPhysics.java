package com.makentmgreatagain.corebound;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;

import api.hbm.tile.IHeatSource;
import com.hbm.blocks.ModBlocks;
import com.hbm.blocks.generic.BlockNTMGlass;
import com.hbm.blocks.generic.BlockNTMGlassCT;
import com.hbm.blocks.generic.BlockNTMGlassPane;
import com.hbm.inventory.UpgradeManagerNT;
import com.hbm.inventory.fluid.FluidType;
import com.hbm.inventory.fluid.Fluids;
import com.hbm.inventory.fluid.trait.FT_Flammable;
import com.hbm.items.machine.ItemMachineUpgrade;
import com.hbm.items.machine.ItemMachineUpgrade.UpgradeType;
import com.hbm.tileentity.TileEntityProxyBase;
import com.hbm.tileentity.machine.TileEntityChungus;
import com.hbm.tileentity.machine.TileEntityCrucible;
import com.hbm.tileentity.machine.TileEntityDiFurnace;
import com.hbm.tileentity.machine.TileEntityDiFurnaceRTG;
import com.hbm.tileentity.machine.TileEntityElectrolyser;
import com.hbm.tileentity.machine.TileEntityFEL;
import com.hbm.tileentity.machine.TileEntityFireboxBase;
import com.hbm.tileentity.machine.TileEntityFurnaceBrick;
import com.hbm.tileentity.machine.TileEntityFurnaceCombination;
import com.hbm.tileentity.machine.TileEntityFurnaceIron;
import com.hbm.tileentity.machine.TileEntityFurnaceSteel;
import com.hbm.tileentity.machine.TileEntityHeatBoiler;
import com.hbm.tileentity.machine.TileEntityHeatBoilerIndustrial;
import com.hbm.tileentity.machine.TileEntityHeaterElectric;
import com.hbm.tileentity.machine.TileEntityHeaterHeatex;
import com.hbm.tileentity.machine.TileEntityHeaterOilburner;
import com.hbm.tileentity.machine.TileEntityHeaterOven;
import com.hbm.tileentity.machine.TileEntityMachineAnnihilator;
import com.hbm.tileentity.machine.TileEntityMachineArcFurnaceLarge;
import com.hbm.tileentity.machine.TileEntityMachineArcWelder;
import com.hbm.tileentity.machine.TileEntityMachineBlastFurnace;
import com.hbm.tileentity.machine.TileEntityMachineChemicalPlant;
import com.hbm.tileentity.machine.TileEntityMachineCombustionEngine;
import com.hbm.tileentity.machine.TileEntityMachineCrystallizer;
import com.hbm.tileentity.machine.TileEntityMachineDiesel;
import com.hbm.tileentity.machine.TileEntityMachineElectricFurnace;
import com.hbm.tileentity.machine.TileEntityMachineExposureChamber;
import com.hbm.tileentity.machine.TileEntityMachineHephaestus;
import com.hbm.tileentity.machine.TileEntityMachinePUREX;
import com.hbm.tileentity.machine.TileEntityMachinePress;
import com.hbm.tileentity.machine.TileEntityMachineRTG;
import com.hbm.tileentity.machine.TileEntityMachineRadiolysis;
import com.hbm.tileentity.machine.TileEntityMachineRotaryFurnace;
import com.hbm.tileentity.machine.TileEntityMachineStrandCaster;
import com.hbm.tileentity.machine.TileEntityMachineTurbineGas;
import com.hbm.tileentity.machine.TileEntityMachineTurbofan;
import com.hbm.tileentity.machine.TileEntityMachineWoodBurner;
import com.hbm.tileentity.machine.TileEntityMicrowave;
import com.hbm.tileentity.machine.TileEntityRtgFurnace;
import com.hbm.tileentity.machine.TileEntitySILEX;
import com.hbm.tileentity.machine.TileEntitySteamEngine;
import com.hbm.tileentity.machine.TileEntityStirling;
import com.hbm.tileentity.machine.TileEntityTurbineBase;
import com.hbm.tileentity.machine.oil.TileEntityMachineCatalyticCracker;
import com.hbm.tileentity.machine.oil.TileEntityMachineGasFlare;
import com.hbm.tileentity.machine.oil.TileEntityMachineLiquefactor;
import com.hbm.tileentity.machine.oil.TileEntityMachinePyroOven;
import com.hbm.tileentity.machine.oil.TileEntityMachineRefinery;
import com.makentmgreatagain.blocks.BlockAlexandriteGlassPane;
import com.makentmgreatagain.blocks.BlockErbiumGlass;
import com.makentmgreatagain.blocks.BlockErbiumGlassPane;
import com.makentmgreatagain.europa.EuropaCleanRoomManager;
import com.makentmgreatagain.europa.EuropaRoomAtmosphere;
import com.makentmgreatagain.europa.EuropaSpaceCompat;
import com.makentmgreatagain.europa.PlanetAtmosphereProfile;
import com.makentmgreatagain.tileentity.TileEntityArcHeater;
import com.makentmgreatagain.tileentity.TileEntityElectricBlastFurnace;
import com.makentmgreatagain.tileentity.TileEntityElectricBoiler;
import com.makentmgreatagain.tileentity.TileEntityElectrolyzerReborn;
import com.makentmgreatagain.tileentity.TileEntityHeatRecoverySteamGenerator;
import com.makentmgreatagain.tileentity.TileEntityHeatexReborn;
import com.makentmgreatagain.tileentity.TileEntityHotGasDuct;
import com.makentmgreatagain.tileentity.TileEntityIndustrialGasTurbine;
import com.makentmgreatagain.tileentity.TileEntityLargeThermalPowerStation;

import net.minecraft.block.Block;
import net.minecraft.block.BlockGlass;
import net.minecraft.block.BlockStainedGlass;
import net.minecraft.block.material.Material;
import net.minecraft.entity.Entity;
import net.minecraft.entity.item.EntityItem;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemStack;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.tileentity.TileEntityFurnace;
import net.minecraft.util.AxisAlignedBB;
import net.minecraft.world.World;
import net.minecraft.world.WorldServer;
import net.minecraft.world.chunk.Chunk;

/**
 * 「落日七号（Corebound）」专属四维室内物理引擎（严格仅在 {@link CoreboundMode#isCoreboundWorld(World)} 激活）：
 * <ul>
 *   <li><b>三档垂直气体分层（O(1)）</b>：顶层轻气（H₂/瓦斯 ×1.8）、中层呼吸带（O₂/N₂ 均匀）、底层重气（CO₂/毒酸气 ×1.8），
 *       同时赋予顶/底抽气与脱碳设备 1.8× 优先效率，并放大顶棚易燃轻气闪燃风险；</li>
 *   <li><b>L3–L4 墙体耐压门槛（判渗漏不炸家）</b>：深地高压层拒绝泥土/木板/普通玻璃等脆性围墙，需重金属/绝热耐火砖/强化玻璃/防爆混凝土；</li>
 *   <li><b>压差气流冲击</b>：高静压室外与低压气密舱直接失衡连通时，产生短时定向强气流推力与高压无氧岩气瞬间倒灌（不炸方块）；</li>
 *   <li><b>1 Hz 动态热平衡</b>：按围护壁隔热评分 + 室内运行中炉/RTG 产热 - 主动制冷循环，动态推演真实室温；</li>
 *   <li><b>0 bar 人工真空室权威判定</b>：供生存减压伤及后期 L4 0G 精密加工直接查询。</li>
 * </ul>
 */
public final class CoreboundRoomPhysics {

	/** 人工真空室阈值（< 5.0 kPa ≈ 0.05 bar）。 */
	public static final float ARTIFICIAL_VACUUM_MAX_KPA = 5.0F;
	/** 室内超压伤害阈值（> 300.0 kPa ≈ 3.0 bar）。 */
	public static final float OVERPRESSURE_HAZARD_KPA = 300.0F;
	/** 触发压差气流冲击波的最小压差（bar）。 */
	public static final float SURGE_MIN_DELTA_BAR = 0.35F;

	/** 三档气体高度权重放大/衰减系数。 */
	public static final float STRAT_BOOST = 1.80F;
	public static final float STRAT_THIN  = 0.45F;

	/** 单次高度采样后的三档分层气体视图。 */
	public static final class StratifiedGasSample {
		public final float relHeight;      // 0.0 (地板) ~ 1.0 (顶棚)
		public final float o2Kpa;
		public final float co2Kpa;
		public final float flammableKpa;
		public final float toxicKpa;
		public final float totalKpa;
		public final boolean ceilingLightAlert;
		public final boolean floorHeavyAlert;

		StratifiedGasSample(float relHeight, float o2Kpa, float co2Kpa, float flammableKpa,
				float toxicKpa, float totalKpa, boolean ceilingLightAlert, boolean floorHeavyAlert) {
			this.relHeight = relHeight;
			this.o2Kpa = o2Kpa;
			this.co2Kpa = co2Kpa;
			this.flammableKpa = flammableKpa;
			this.toxicKpa = toxicKpa;
			this.totalKpa = totalKpa;
			this.ceilingLightAlert = ceilingLightAlert;
			this.floorHeavyAlert = floorHeavyAlert;
		}
	}

	private CoreboundRoomPhysics() {}

	// =========================================================================
	// 1. 三档垂直气体分层（O(1) 高度权重，零逐格扩散开销）
	// =========================================================================

	/** 判断流体是否属于顶棚聚积的轻气组（氢气、氘氚、氦、天然气/瓦斯/沼气/合成气/氨气等）。 */
	public static boolean isLightGas(FluidType ft) {
		if(ft == null || ft == Fluids.NONE) return false;
		if(ft == Fluids.HYDROGEN || ft == Fluids.DEUTERIUM || ft == Fluids.TRITIUM
				|| ft == Fluids.HELIUM3 || ft == Fluids.HELIUM4
				|| ft == Fluids.GAS || ft == Fluids.GAS_COKER
				|| ft == Fluids.BIOGAS || ft == Fluids.SYNGAS
				|| ft == Fluids.REFORMGAS || ft == Fluids.PETROLEUM) {
			return true;
		}
		String n = ft.getName();
		if(n != null) {
			if(n.contains("HYDROGEN") || n.contains("METHANE") || n.contains("HELIUM")
					|| n.contains("BIOGAS") || n.contains("AMMONIA") || n.contains("NATURALGAS")) {
				return true;
			}
		}
		return ft.hasTrait(FT_Flammable.class) && !EuropaRoomAtmosphere.isToxicGas(ft) && !EuropaRoomAtmosphere.isCorrosiveGas(ft);
	}

	/** 判断流体是否属于地面沉降的重气组（二氧化碳、氯气、酸雾、剧毒/腐蚀/放射性重气）。 */
	public static boolean isHeavyGas(FluidType ft) {
		if(ft == null || ft == Fluids.NONE) return false;
		if(ft == Fluids.CARBONDIOXIDE || ft == Fluids.CHLORINE
				|| ft == Fluids.SOURGAS || ft == Fluids.PHOSGENE
				|| ft == Fluids.MUSTARDGAS || ft == Fluids.XENON
				|| ft == Fluids.UF6 || ft == Fluids.PUF6 || ft == Fluids.WASTEGAS
				|| ft == Fluids.SMOKE || ft == Fluids.SMOKE_LEADED || ft == Fluids.SMOKE_POISON) {
			return true;
		}
		return EuropaRoomAtmosphere.isToxicGas(ft) || EuropaRoomAtmosphere.isCorrosiveGas(ft)
				|| EuropaRoomAtmosphere.isRadioactiveGas(ft);
	}

	/** 计算采样高度在房间垂直跨度中的归一化比例 [0..1]；若房间净高 <= 2 格则返回中性 0.5。 */
	public static float computeRelativeHeight(int sampleY, int roomMinY, int roomMaxY) {
		int span = roomMaxY - roomMinY;
		if(span < 2) return 0.5F;
		float h = (float) (sampleY - roomMinY) / (float) span;
		if(h < 0.0F) return 0.0F;
		return h > 1.0F ? 1.0F : h;
	}

	/** 获取特定气体在房间指定相对高度 h 处的有效浓度倍率（顶 1.8x 轻气 / 底 1.8x 重气 / 中 1.0x）。 */
	public static float getDensityMultiplier(FluidType ft, float relHeight) {
		if(isLightGas(ft)) {
			if(relHeight > 0.67F) return STRAT_BOOST;
			if(relHeight < 0.33F) return STRAT_THIN;
			return 1.0F;
		}
		if(isHeavyGas(ft)) {
			if(relHeight < 0.33F) return STRAT_BOOST;
			if(relHeight > 0.67F) return STRAT_THIN;
			return 1.0F;
		}
		return 1.0F;
	}

	/** 计算抽气机/脱碳塔等设备放在某高度抽取目标气体时的优先效率倍率（匹配高度享 1.8× 优先抽吸）。 */
	public static float getExtractionEfficiencyMultiplier(FluidType ft, int deviceY, int roomMinY, int roomMaxY) {
		float h = computeRelativeHeight(deviceY, roomMinY, roomMaxY);
		if(isLightGas(ft) && h > 0.67F) return STRAT_BOOST;
		if(isHeavyGas(ft) && h < 0.33F) return STRAT_BOOST;
		return 1.0F;
	}

	/** 按玩家眼高实时计算落日七号密闭室内的三档分层气体有效分压与顶/底告警。 */
	public static StratifiedGasSample sampleAtHeight(EuropaRoomAtmosphere room, int sampleY, int roomMinY, int roomMaxY) {
		float h = computeRelativeHeight(sampleY, roomMinY, roomMaxY);
		float lightMult = (h > 0.67F) ? STRAT_BOOST : ((h < 0.33F) ? STRAT_THIN : 1.0F);
		float heavyMult = (h < 0.33F) ? STRAT_BOOST : ((h > 0.67F) ? STRAT_THIN : 1.0F);

		float o2Kpa = room.getO2Kpa();
		float co2Base = room.getCO2Kpa();
		float co2Eff = co2Base * heavyMult;

		EuropaRoomAtmosphere.HazardSummary hz = room.computeHazardSummary();
		float flamBase = hz != null ? hz.flammableKpa : 0.0F;
		float toxBase  = hz != null ? (hz.toxinKpa + hz.poisonKpa + hz.strongCorrosiveKpa) : 0.0F;
		float flamEff  = flamBase * lightMult;
		float toxEff   = toxBase * heavyMult;

		float baseCap = Math.max(1000.0F, room.getBaseCapacity());
		float totalKpa = (room.getTotalGasMb() / baseCap) * EuropaRoomAtmosphere.STD_ATM_KPA;

		// 房间级顶棚聚轻气 / 地面沉重气告警（与玩家站位无关，便于遥测仪预警整间舱室风险）
		boolean ceilingLight = (flamBase * STRAT_BOOST) >= 2.0F;
		boolean floorHeavy   = (co2Base * STRAT_BOOST) >= EuropaRoomAtmosphere.CO2_MILD_KPA
				|| (toxBase * STRAT_BOOST) >= EuropaRoomAtmosphere.TOXIN_MILD_KPA;

		return new StratifiedGasSample(h, o2Kpa, co2Eff, flamEff, toxEff, totalKpa, ceilingLight, floorHeavy);
	}

	// =========================================================================
	// 2. L3–L4 墙体耐压门槛（判渗漏，绝不炸毁玩家基地）
	// =========================================================================

	/**
	 * 判定某气密屏障方块在落日七号指定高度 Y 是否满足地层静压耐压要求：
	 * <ul>
	 *   <li>L1–L2（Y ≥ 110，≤ 12 bar）：全部常规气密金属门、玻璃与实心墙均满足耐压；</li>
	 *   <li>L3–L4（Y < 110，12 ~ 180 bar）：泥土、木板、羊毛、普通脆弱玻璃、沙土等低强度方块判为耐压不足（气密渗漏），
	 *       必须使用金属块、绝热耐火砖、强化玻璃（铒玻璃/硼玻璃/铅玻璃/亚历山大玻璃）、防爆混凝土或致密深地岩层。</li>
	 * </ul>
	 */
	public static boolean isPressureRatedBarrier(World world, Block b, int x, int y, int z) {
		if(b == null) return false;
		if(y >= 110) return true; // L1–L2 无材质耐压门槛

		// 强化/特种玻璃均达标；普通原版玻璃与染色玻璃在 L3–L4 深地高压下判渗漏
		if(b instanceof BlockErbiumGlass || b instanceof BlockNTMGlass || b instanceof BlockNTMGlassCT
				|| b instanceof BlockNTMGlassPane
				|| b instanceof BlockAlexandriteGlassPane || b instanceof BlockErbiumGlassPane) {
			return true;
		}
		if(b instanceof BlockGlass || b instanceof BlockStainedGlass) {
			return false;
		}

		// 绝热耐火砖与全部地心原生岩/装甲/硅华洁净舱建材均耐压
		if(b == CoreboundBlocks.thermal_brick || b == CoreboundBlocks.wreck_hull
				|| b instanceof CoreboundBlocks.BlockCoreboundSolid
				|| CoreboundBlocks.isSinterCeramicBlock(b)) {
			return true;
		}

		Material mat = b.getMaterial();
		if(mat == null) return false;
		if(mat == Material.iron || mat == Material.anvil) return true;

		// 拒绝脆性/有机低强度材料（木、土、草、沙、羊毛、雪、冰、黏土等）
		if(mat == Material.wood || mat == Material.ground || mat == Material.grass
				|| mat == Material.sand || mat == Material.cloth || mat == Material.clay
				|| mat == Material.sponge || mat == Material.ice || mat == Material.packedIce
				|| mat == Material.snow || mat == Material.gourd) {
			return false;
		}

		// 石材/混凝土：检查硬度与抗爆（HBM 防爆混凝土/复合砖/黑曜石/深地石均远高于阈值；防部分第三方方块不判空 Entity 抛 NPE）
		float hardness = b.getBlockHardness(world, x, y, z);
		if(hardness < 0.0F) return true; // 不可破坏基岩
		float blast = 0.0F;
		try {
			blast = b.getExplosionResistance(null);
		} catch(Throwable ignored) {}
		return hardness >= 2.8F || blast >= 10.0F;
	}

	// =========================================================================
	// 3. 压差失衡气流冲击波（不炸方块，仅施加定向推力 + 瞬间岩气倒灌）
	// =========================================================================

	/**
	 * 当落日七号气密舱在压差显著时突然开外门或被破墙泄压，对破口附近 8 格内玩家与掉落物施加一次强气流推力，
	 * 同时瞬间向低压舱倒灌一小股高压无氧岩气（引导双门气闸缓冲，绝不炸毁任何方块）。
	 */
	@SuppressWarnings("unchecked")
	public static void triggerPressureSurge(World world, EuropaCleanRoomManager.CleanCellVolume cells,
			EuropaRoomAtmosphere room, int leakX, int leakY, int leakZ) {
		if(world == null || world.isRemote || cells == null || cells.isEmpty() || room == null) return;

		float baseCap = Math.max(1000.0F, room.getBaseCapacity());
		float roomBar = (room.getTotalGasMb() / baseCap) * (EuropaRoomAtmosphere.STD_ATM_KPA / 100.0F);
		float outdoorBar = CoreboundEnvironmentManager.computeOutdoorPressureBar(leakY);
		float deltaBar = outdoorBar - roomBar; // >0 室外高压倒灌入室内；<0 室内超压向外猛喷
		if(Math.abs(deltaBar) < SURGE_MIN_DELTA_BAR) return;

		// 计算房间几何中心作为气流方向参考
		double centerX = cells.getMinX() + cells.getSizeX() * 0.5D;
		double centerY = cells.getMinY() + cells.getSizeY() * 0.5D;
		double centerZ = cells.getMinZ() + cells.getSizeZ() * 0.5D;
		double dirX = centerX - (leakX + 0.5D);
		double dirY = (centerY - (leakY + 0.5D)) * 0.35D;
		double dirZ = centerZ - (leakZ + 0.5D);
		double len = Math.sqrt(dirX * dirX + dirY * dirY + dirZ * dirZ);
		if(len < 0.1D) {
			dirX = 0.0D; dirY = 0.2D; dirZ = 0.0D;
		} else {
			dirX /= len; dirY /= len; dirZ /= len;
		}
		// 若为室内超压向外喷，则反向推向室外
		double sign = deltaBar >= 0.0F ? 1.0D : -1.0D;
		double strength = Math.min(1.15D, 0.32D + Math.abs(deltaBar) * 0.045D);

		AxisAlignedBB box = AxisAlignedBB.getBoundingBox(
				leakX - 7.5D, leakY - 5.5D, leakZ - 7.5D,
				leakX + 8.5D, leakY + 6.5D, leakZ + 8.5D);
		List<Entity> nearby = world.getEntitiesWithinAABB(Entity.class, box);
		for(int i = 0; i < nearby.size(); i++) {
			Entity ent = nearby.get(i);
			if(ent == null || ent.isDead) continue;
			if(!(ent instanceof EntityPlayer) && !(ent instanceof EntityItem)) continue;
			if(ent instanceof EntityPlayer && ((EntityPlayer) ent).capabilities.isCreativeMode) continue;

			double distSq = ent.getDistanceSq(leakX + 0.5D, leakY + 0.5D, leakZ + 0.5D);
			if(distSq > 64.0D) continue;
			double falloff = 1.0D - (Math.sqrt(distSq) / 8.5D);
			double push = strength * Math.max(0.25D, falloff);

			ent.motionX += dirX * sign * push;
			ent.motionY += Math.max(0.12D, dirY * sign * push * 0.5D);
			ent.motionZ += dirZ * sign * push;
			ent.velocityChanged = true;
		}

		// 音效反馈（高压气流呼啸冲击）
		world.playSoundEffect(leakX + 0.5D, leakY + 0.5D, leakZ + 0.5D,
				"mob.enderdragon.wings", 0.75F, 1.45F);
		world.playSoundEffect(leakX + 0.5D, leakY + 0.5D, leakZ + 0.5D,
				"random.fizz", 0.85F, 0.65F);

		// 室外高压倒灌瞬间：额外向室内注入一股高压无氧岩气（35% CO2 + 65% N2），令直开外门代价真实可感
		if(deltaBar > 0.0F) {
			float surgeRatio = Math.min(0.28F, 0.08F + deltaBar * 0.008F);
			float surgeMb = baseCap * surgeRatio;
			room.injectVentGasUnlimited(Fluids.CARBONDIOXIDE, surgeMb * 0.35F);
			FluidType n2 = Fluids.fromName(PlanetAtmosphereProfile.resolveNitrogenKey());
			if(n2 != null && n2 != Fluids.NONE) {
				room.injectVentGasUnlimited(n2, surgeMb * 0.65F);
			}
		}
	}

	// =========================================================================
	// 4. 1 Hz 房间动态热平衡（围护壁隔热抽样 + 室内炉/RTG 产热 - 主动制冷）
	// =========================================================================

	/** 单个室内运行热源条目（供热源探测仪详细诊断输出）。 */
	public static final class HeatSourceEntry {
		public final int x;
		public final int y;
		public final int z;
		public final float heatUnits;
		public final String unlocalizedBlockName;

		public HeatSourceEntry(int x, int y, int z, float heatUnits, String unlocalizedBlockName) {
			this.x = x;
			this.y = y;
			this.z = z;
			this.heatUnits = heatUnits;
			this.unlocalizedBlockName = unlocalizedBlockName;
		}
	}

	/** 密闭舱室完整热平衡诊断快照（热源探测仪与动态热平衡共用同一套算法）。 */
	public static final class RoomThermalDiagnostic {
		public final float outdoorTempC;
		public final float roomTempC;
		public final float insulation;
		public final float infiltrationC;
		public final float internalHeatC;
		public final float activeCoolingC;
		public final float sharedWallDeltaC;
		public final boolean vacuumShielded;
		/** 0=地板(-Y), 1=顶板(+Y), 2=北(-Z), 3=南(+Z), 4=西(-X), 5=东(+X), -1=均匀无薄弱面 */
		public final int weakestFace;
		public final float weakestFaceInsulation;
		public final List<HeatSourceEntry> heatSources;
		/** 隔热最差薄弱面的代表性低隔热墙块坐标 [x0, y0, z0, ...]（最多 24 格，供 3D 热成像琥珀黄标亮）。 */
		public final int[] weakWallBlocks;
		/** 室内生效的相变冷源块坐标 [x0, y0, z0, ...]（供 3D 热成像冰蓝标亮）。 */
		public final int[] coldBlocks;

		RoomThermalDiagnostic(float outdoorTempC, float roomTempC, float insulation,
				float infiltrationC, float internalHeatC, float activeCoolingC,
				float sharedWallDeltaC, boolean vacuumShielded,
				int weakestFace, float weakestFaceInsulation, List<HeatSourceEntry> heatSources,
				int[] weakWallBlocks, int[] coldBlocks) {
			this.outdoorTempC = outdoorTempC;
			this.roomTempC = roomTempC;
			this.insulation = insulation;
			this.infiltrationC = infiltrationC;
			this.internalHeatC = internalHeatC;
			this.activeCoolingC = activeCoolingC;
			this.sharedWallDeltaC = sharedWallDeltaC;
			this.vacuumShielded = vacuumShielded;
			this.weakestFace = weakestFace;
			this.weakestFaceInsulation = weakestFaceInsulation;
			this.heatSources = heatSources;
			this.weakWallBlocks = weakWallBlocks != null ? weakWallBlocks : new int[0];
			this.coldBlocks = coldBlocks != null ? coldBlocks : new int[0];
		}
	}

	/** 围护壁联合抽样结果（隔热率 + 跨房共墙净传热 + 真空保温夹层命中 + 高挑室加权室外温）。 */
	private static final class WallEnvelopeResult {
		float insulation;
		float weightedOutdoorTempC;
		float sharedWallDeltaC;
		boolean vacuumShielded;
	}

	/**
	 * O(1) 高挑密闭室/深井垂直温度微梯度采样：
	 * <ul>
	 *   <li>常规高度舱室（净高 ≤ 6 格）：直接返回房间均匀动态室温，零偏差；</li>
	 *   <li>跨多层竖井/高挑厂房（净高 > 6 格）：按当前采样高度相对舱室中线的深浅，叠加平滑地热传导梯度
	 *       （底部更近深层围岩略热、顶部略凉，随围护壁隔热率衰减，避免 40 格深井上下一刀切同温）。</li>
	 * </ul>
	 */
	public static float sampleRoomTempAtHeight(EuropaRoomAtmosphere room, int sampleY,
			int roomMinY, int roomMaxY, float fallbackOutdoorTempC) {
		if(room == null) return fallbackOutdoorTempC;
		float base = room.getDynamicTempC(fallbackOutdoorTempC);
		int span = roomMaxY - roomMinY;
		if(span <= 6) return base;
		float midY = (roomMinY + roomMaxY) * 0.5F;
		float localOut = CoreboundEnvironmentManager.computeOutdoorTempC(sampleY);
		float midOut = CoreboundEnvironmentManager.computeOutdoorTempC(midY);
		float leakFactor = 1.0F - room.getCachedInsulation() * 0.65F;
		float delta = (localOut - midOut) * 0.35F * leakFactor;
		if(delta < -25.0F) delta = -25.0F;
		else if(delta > 35.0F) delta = 35.0F;
		float res = base + delta;
		float floor = Math.max(0.0F, Math.min(16.0F, room.getActiveCoolingFloorTempC()));
		return res < floor ? floor : res;
	}

	/**
	 * 对单个落日七号密闭室执行 1 Hz 动态温度步进（按房间哈希错峰每 5 秒刷新一次围护壁隔热系数与区块级 TE 产热，其余每秒零方块扫描仅步进）。
	 */
	public static void tickRoomThermalSecond(World world, EuropaCleanRoomManager.CleanCellVolume cells,
			EuropaRoomAtmosphere room, int tickCounter) {
		if(world == null || world.isRemote || cells == null || cells.isEmpty() || room == null) return;

		int midX = cells.getMinX() + cells.getSizeX() / 2;
		int midY = cells.getMinY() + cells.getSizeY() / 2;
		int midZ = cells.getMinZ() + cells.getSizeZ() / 2;
		float midLocalOutdoorC = CoreboundThermalEngine.computeBaseOutdoorTempC(world, midX, midY, midZ);
		float outdoorTempC = midLocalOutdoorC;

		int stagger = Math.abs((cells.getMinX() * 31) ^ (cells.getMinY() * 17) ^ cells.getMinZ()) % 5;
		boolean firstThermalInit = !room.hasThermalParamsInitialized();
		if(!room.hasDynamicTemp() || firstThermalInit || ((tickCounter + stagger) % 5) == 0) {
			WallEnvelopeResult env = sampleRoomWallEnvelope(world, cells, room, midLocalOutdoorC, null, null, null, null, cells.getSizeY() > 6);
			if(cells.getSizeY() > 6 && env.weightedOutdoorTempC > 0.0F) {
				float localBias = midLocalOutdoorC - CoreboundEnvironmentManager.computeOutdoorTempC(midY);
				outdoorTempC = env.weightedOutdoorTempC + localBias;
			}
			float[] spaceCoolingOut = new float[1];
			float heatDelta  = computeInternalMachineHeatDelta(world, cells, null, spaceCoolingOut);
			room.setCachedThermalParams(env.insulation, heatDelta);
			room.setCachedSharedWallDeltaC(env.sharedWallDeltaC);
			if(spaceCoolingOut[0] > 0.0F) {
				room.applyActiveCoolingDelta(spaceCoolingOut[0]);
			}
			// 存档重载后首次热初始化时，对常规尺寸房间做一次轻量冷源块重挂，确保之前摆好的干冰/冰立即恢复工作
			if(firstThermalInit && cells.size() <= 4096) {
				rediscoverExistingColdBlocksOnce(world, cells);
			}
		} else if(cells.getSizeY() > 6) {
			// 非重采样秒也按首尾端高度做一次 O(1) 均温衔接，防止跨层竖井每 5 秒跳变
			float topOut = CoreboundEnvironmentManager.computeOutdoorTempC(cells.getMinY() + cells.getSizeY() - 1);
			float botOut = CoreboundEnvironmentManager.computeOutdoorTempC(cells.getMinY());
			float localBias = midLocalOutdoorC - CoreboundEnvironmentManager.computeOutdoorTempC(midY);
			outdoorTempC = (topOut + botOut + CoreboundEnvironmentManager.computeOutdoorTempC(midY)) / 3.0F + localBias;
		}
		room.stepDynamicTempSecond(outdoorTempC);

		// ≥180°C 高温室内顶棚超标易燃轻气触发无明火热自燃闪燃（每 5 秒错峰低概率检定）
		float curTemp = room.getDynamicTempC(outdoorTempC);
		if(curTemp >= CoreboundThermalEngine.AUTO_IGNITE_TEMP_C
				&& room.getStatus() == EuropaRoomAtmosphere.STATUS_SEALED
				&& ((tickCounter + stagger) % 5) == 0) {
			StratifiedGasSample ceilSample = sampleAtHeight(room, cells.getMinY() + cells.getSizeY() - 1,
					cells.getMinY(), cells.getMinY() + cells.getSizeY() - 1);
			if(ceilSample.ceilingLightAlert && world.rand.nextFloat() < 0.18F) {
				EuropaCleanRoomManager.tryTriggerImmediateIgnitionAt(world, midX,
						cells.getMinY() + Math.max(0, cells.getSizeY() - 1), midZ);
			}
		}
	}

	/** 存档重载后首次热平衡初始化时的一次性冷源重挂（仅限 ≤4096 格常规舱室，单区块缓存读块）。 */
	private static void rediscoverExistingColdBlocksOnce(World world, EuropaCleanRoomManager.CleanCellVolume cells) {
		int minX = cells.getMinX(), minY = cells.getMinY(), minZ = cells.getMinZ();
		int sx = cells.getSizeX(), sy = cells.getSizeY(), sz = cells.getSizeZ();
		Chunk[] chunkRef = new Chunk[1];
		int[] chunkPos = new int[] { Integer.MIN_VALUE, Integer.MIN_VALUE };
		for(int dy = 0; dy < sy; dy++) {
			int wy = minY + dy;
			for(int dz = 0; dz < sz; dz++) {
				int wz = minZ + dz;
				for(int dx = 0; dx < sx; dx++) {
					if(!cells.containsLocal(dx, dy, dz)) continue;
					int wx = minX + dx;
					Block b = getBlockCached(world, wx, wy, wz, chunkRef, chunkPos);
					if(b == CoreboundBlocks.dry_ice || b == net.minecraft.init.Blocks.ice || b == net.minecraft.init.Blocks.packed_ice) {
						CoreboundThermalEngine.registerColdBlock(world, wx, wy, wz, b);
					}
				}
			}
		}
	}

	/** 供「热源探测仪」按需执行一次精准室内热诊断（含六个方向漏热薄弱面评估与具体产热机器清单）。 */
	public static RoomThermalDiagnostic diagnoseRoomThermal(World world,
			EuropaCleanRoomManager.CleanCellVolume cells, EuropaRoomAtmosphere room) {
		int midX = cells.getMinX() + cells.getSizeX() / 2;
		int midY = cells.getMinY() + cells.getSizeY() / 2;
		int midZ = cells.getMinZ() + cells.getSizeZ() / 2;
		float midLocalOutdoorC = CoreboundThermalEngine.computeBaseOutdoorTempC(world, midX, midY, midZ);
		float outdoorTempC = midLocalOutdoorC;
		float[] faceSums = new float[6];
		int[] faceCounts = new int[6];
		int[][] weakFaceCoords = new int[6][24 * 3];
		int[] weakFaceCounts = new int[6];
		WallEnvelopeResult env = sampleRoomWallEnvelope(world, cells, room, midLocalOutdoorC,
				faceSums, faceCounts, weakFaceCoords, weakFaceCounts, cells.getSizeY() > 6);
		float insulation = env.insulation;
		if(cells.getSizeY() > 6 && env.weightedOutdoorTempC > 0.0F) {
			float localBias = midLocalOutdoorC - CoreboundEnvironmentManager.computeOutdoorTempC(midY);
			outdoorTempC = env.weightedOutdoorTempC + localBias;
		}
		List<HeatSourceEntry> sources = new ArrayList<HeatSourceEntry>(8);
		float heatDelta = computeInternalMachineHeatDelta(world, cells, sources, null);
		room.setCachedThermalParams(insulation, heatDelta);
		room.setCachedSharedWallDeltaC(env.sharedWallDeltaC);

		int weakestFace = -1;
		float weakestVal = 1.0F;
		for(int f = 0; f < 6; f++) {
			if(faceCounts[f] <= 0) continue;
			float avg = faceSums[f] / faceCounts[f];
			if(avg < weakestVal) {
				weakestVal = avg;
				weakestFace = f;
			}
		}
		if(weakestVal >= 0.85F) {
			weakestFace = -1; // 六面隔热均优秀
		}
		int[] weakWallBlocks = new int[0];
		if(weakestFace >= 0 && weakFaceCounts[weakestFace] > 0) {
			int wc = weakFaceCounts[weakestFace];
			weakWallBlocks = new int[wc * 3];
			System.arraycopy(weakFaceCoords[weakestFace], 0, weakWallBlocks, 0, wc * 3);
		}
		int[] coldBlocks = CoreboundThermalEngine.collectIndoorColdBlocksInVolume(world, cells, 24);
		float infiltrationC = Math.max(0.0F, (outdoorTempC - 22.0F) * (1.0F - insulation));
		return new RoomThermalDiagnostic(
				outdoorTempC, room.getDynamicTempC(outdoorTempC), insulation,
				infiltrationC, heatDelta, room.getActiveCoolingDeltaC(),
				env.sharedWallDeltaC, env.vacuumShielded,
				weakestFace, weakestVal, sources, weakWallBlocks, coldBlocks);
	}

	private static boolean isChunkLoadedFast(World world, int cx, int cz) {
		if(world instanceof WorldServer) {
			return ((WorldServer) world).theChunkProviderServer.chunkExists(cx, cz);
		}
		return world.blockExists(cx << 4, 64, cz << 4);
	}

	private static Block getBlockCached(World world, int x, int y, int z, Chunk[] chunkRef, int[] chunkPos) {
		if(y < 0 || y > 255) return null;
		int cx = x >> 4;
		int cz = z >> 4;
		Chunk ch = chunkRef[0];
		if(ch == null || chunkPos[0] != cx || chunkPos[1] != cz) {
			if(!isChunkLoadedFast(world, cx, cz)) return null;
			ch = world.getChunkFromChunkCoords(cx, cz);
			chunkRef[0] = ch;
			chunkPos[0] = cx;
			chunkPos[1] = cz;
		}
		return ch != null ? ch.getBlock(x & 15, y, z & 15) : null;
	}

	/** 轻量确定性抽样房间围护壁隔热评分 [0.15 .. 0.95] + 相邻气密舱共墙跨房传热 + 0 bar 真空保温夹层判定。 */
	private static WallEnvelopeResult sampleRoomWallEnvelope(World world, EuropaCleanRoomManager.CleanCellVolume cells,
			EuropaRoomAtmosphere room, float fallbackOutdoorC,
			float[] faceSums, int[] faceCounts,
			int[][] weakFaceCoords, int[] weakFaceCounts,
			boolean computeHeightWeightedOut) {
		WallEnvelopeResult res = new WallEnvelopeResult();
		int minX = cells.getMinX(), minY = cells.getMinY(), minZ = cells.getMinZ();
		int sx = cells.getSizeX(), sy = cells.getSizeY(), sz = cells.getSizeZ();
		int stepX = Math.max(1, sx / 5);
		int stepY = Math.max(1, sy / 4);
		int stepZ = Math.max(1, sz / 5);

		float myTempC = room.getDynamicTempC(fallbackOutdoorC);
		boolean myVacuum = isRoomVacuum(room);
		Chunk[] chunkRef = new Chunk[1];
		int[] chunkPos = new int[] { Integer.MIN_VALUE, Integer.MIN_VALUE };
		float sum = 0.0F;
		int count = 0;
		float leakTempSum = 0.0F;
		float leakWeightSum = 0.0F;
		float sharedDeltaWeightedSum = 0.0F;
		float sharedKTotal = 0.0F;
		boolean vacuumHit = false;

		for(int yi = 0; yi <= sy; yi += stepY) {
			int dy = Math.min(sy - 1, yi);
			int wyLayer = minY + dy;
			float layerOutTemp = computeHeightWeightedOut
					? CoreboundEnvironmentManager.computeOutdoorTempC(wyLayer) : 0.0F;
			for(int zi = 0; zi <= sz; zi += stepZ) {
				int dz = Math.min(sz - 1, zi);
				for(int xi = 0; xi <= sx; xi += stepX) {
					int dx = Math.min(sx - 1, xi);
					if(!cells.containsLocal(dx, dy, dz)) {
						if(dx == sx - 1) break;
						continue;
					}
					int wx = minX + dx, wy = wyLayer, wz = minZ + dz;
					// 6 方向：0=底(-Y), 1=顶(+Y), 2=北(-Z), 3=南(+Z), 4=西(-X), 5=东(+X)
					for(int face = 0; face < 6; face++) {
						int nx = 0, ny = 0, nz = 0;
						boolean isBoundary;
						if(face == 0)      { ny = -1; isBoundary = cells.isFloorLocal(dx, dy, dz); }
						else if(face == 1) { ny =  1; isBoundary = cells.isCeilingLocal(dx, dy, dz); }
						else if(face == 2) { nz = -1; isBoundary = !cells.containsLocal(dx, dy, dz - 1); }
						else if(face == 3) { nz =  1; isBoundary = !cells.containsLocal(dx, dy, dz + 1); }
						else if(face == 4) { nx = -1; isBoundary = !cells.containsLocal(dx - 1, dy, dz); }
						else               { nx =  1; isBoundary = !cells.containsLocal(dx + 1, dy, dz); }
						if(!isBoundary) continue;

						int bx = wx + nx, by = wy + ny, bz = wz + nz;
						Block wall1 = getBlockCached(world, bx, by, bz, chunkRef, chunkPos);
						float rOutdoor = evaluateBlockInsulation(wall1);

						// O(1) 检查墙背侧是否为相邻气密舱（支持 1 格单墙与 2 格双厚墙）
						int ox1 = bx + nx, oy1 = by + ny, oz1 = bz + nz;
						EuropaRoomAtmosphere neighbor = EuropaCleanRoomManager.getRoomAtmosphereExactCell(world, ox1, oy1, oz1);
						boolean doubleWall = false;
						Block wall2 = null;
						if(neighbor == null) {
							int ox2 = ox1 + nx, oy2 = oy1 + ny, oz2 = oz1 + nz;
							EuropaRoomAtmosphere farNb = EuropaCleanRoomManager.getRoomAtmosphereExactCell(world, ox2, oy2, oz2);
							if(farNb != null && farNb != room) {
								neighbor = farNb;
								doubleWall = true;
								wall2 = getBlockCached(world, ox1, oy1, oz1, chunkRef, chunkPos);
							}
						}

						if(neighbor != null && neighbor != room && neighbor.getStatus() == EuropaRoomAtmosphere.STATUS_SEALED) {
							// 共墙面对相邻密闭舱：屏蔽室外岩温渗入，转而按墙材导热率与真空态进行双向热传导
							float cond = evaluateSharedWallConductance(wall1);
							if(doubleWall) {
								cond = cond * evaluateSharedWallConductance(wall2) * 0.75F;
							}
							boolean nbVacuum = isRoomVacuum(neighbor);
							if(myVacuum || nbVacuum) {
								cond *= 0.08F; // 0 bar 人工真空夹层：现实杜瓦保温杯效应，阻断 92% 共墙热传导
								vacuumHit = true;
							}
							float nbTempC = neighbor.getDynamicTempC(fallbackOutdoorC);
							sharedDeltaWeightedSum += (nbTempC - myTempC) * cond;
							sharedKTotal += cond;

							// 共墙对室外岩温绝缘（0.95F），但在薄弱面诊断中反映实际共墙隔热表现（1 - cond）
							sum += 0.95F;
							count++;
							if(faceSums != null) {
								float sharedIns = Math.max(0.10F, Math.min(0.95F, 1.0F - cond));
								faceSums[face] += sharedIns;
								faceCounts[face]++;
								if(sharedIns < 0.82F && weakFaceCoords != null && weakFaceCounts != null) {
									recordWeakFaceBlock(weakFaceCoords[face], weakFaceCounts, face, bx, by, bz);
								}
							}
						} else {
							sum += rOutdoor;
							count++;
							if(faceSums != null) {
								faceSums[face] += rOutdoor;
								faceCounts[face]++;
								if(rOutdoor < 0.85F && weakFaceCoords != null && weakFaceCounts != null) {
									recordWeakFaceBlock(weakFaceCoords[face], weakFaceCounts, face, bx, by, bz);
								}
							}
							if(computeHeightWeightedOut) {
								float lw = Math.max(0.05F, 1.0F - rOutdoor);
								float faceOutTemp = (face == 0 || face == 1)
										? CoreboundEnvironmentManager.computeOutdoorTempC(by) : layerOutTemp;
								leakTempSum += faceOutTemp * lw;
								leakWeightSum += lw;
							}
						}

						if(count >= 180) {
							finalizeWallEnvelope(res, sum, count, leakTempSum, leakWeightSum,
									sharedDeltaWeightedSum, sharedKTotal, vacuumHit, computeHeightWeightedOut);
							return res;
						}
					}
					if(dx == sx - 1) break;
				}
				if(dz == sz - 1) break;
			}
			if(dy == sy - 1) break;
		}
		finalizeWallEnvelope(res, sum, count, leakTempSum, leakWeightSum,
				sharedDeltaWeightedSum, sharedKTotal, vacuumHit, computeHeightWeightedOut);
		return res;
	}

	private static void recordWeakFaceBlock(int[] dst, int[] counts, int face, int x, int y, int z) {
		int c = counts[face];
		if(c >= 24) return;
		for(int i = 0; i < c; i++) {
			if(dst[i * 3] == x && dst[i * 3 + 1] == y && dst[i * 3 + 2] == z) return;
		}
		dst[c * 3]     = x;
		dst[c * 3 + 1] = y;
		dst[c * 3 + 2] = z;
		counts[face]   = c + 1;
	}

	private static void finalizeWallEnvelope(WallEnvelopeResult res, float sum, int count,
			float leakTempSum, float leakWeightSum, float sharedDeltaWeightedSum, float sharedKTotal,
			boolean vacuumHit, boolean computeHeightWeightedOut) {
		res.insulation = count > 0 ? Math.min(0.95F, sum / count) : 0.45F;
		if(computeHeightWeightedOut && leakWeightSum > 0.001F) {
			res.weightedOutdoorTempC = leakTempSum / leakWeightSum;
		}
		if(count > 0 && sharedKTotal > 0.0001F) {
			// 单面满金属共墙放大系数 1.8，但总耦合系数严格封顶 1.25 保证两房迭代特征值恒 > 0（绝不振荡）
			float rawK = (sharedKTotal / count) * 1.8F;
			float scale = rawK > 1.25F ? (1.25F / rawK) : 1.0F;
			float delta = (sharedDeltaWeightedSum / count) * 1.8F * scale;
			res.sharedWallDeltaC = Math.max(-120.0F, Math.min(120.0F, delta));
		} else {
			res.sharedWallDeltaC = 0.0F;
		}
		res.vacuumShielded = vacuumHit;
	}

	private static boolean isRoomVacuum(EuropaRoomAtmosphere room) {
		if(room == null || room.getStatus() != EuropaRoomAtmosphere.STATUS_SEALED) return false;
		float baseCap = Math.max(1000.0F, room.getBaseCapacity());
		float totalKpa = (room.getTotalGasMb() / baseCap) * EuropaRoomAtmosphere.STD_ATM_KPA;
		return totalKpa < ARTIFICIAL_VACUUM_MAX_KPA;
	}

	/** 供室外墙体挡热与室内围护壁共用的单方块隔热评分 [0.22 .. 0.92]。 */
	public static float evaluateBlockInsulation(Block b) {
		if(b == null) return 0.50F;
		// 绝热耐火砖 & 石棉隔热块：顶级绝热（隔绝 92% 室外岩温）
		if(b == CoreboundBlocks.thermal_brick || b == ModBlocks.deco_asbestos) return 0.92F;
		// 硅华陶瓷洁净舱建材套：高隔热轻量化研究基地围护墙（隔绝 78% 室外岩温）
		if(CoreboundBlocks.isSinterCeramicBlock(b)) return 0.78F;
		// 落日七号专属强化金属装甲块与深地碳钢装甲：高密度耐压隔热
		if(b == CoreboundBlocks.reinforced_tungsten) return 0.78F;
		if(b == CoreboundBlocks.carbon_steel_armor) return 0.76F;
		if(b == CoreboundBlocks.reinforced_titanium) return 0.74F;
		if(b == CoreboundBlocks.reinforced_lead) return 0.72F;
		if(b == CoreboundBlocks.reinforced_red_copper) return 0.71F;
		if(b == CoreboundBlocks.reinforced_steel) return 0.70F;
		if(b == CoreboundBlocks.reinforced_aluminium) return 0.66F;
		// 重金属装甲、破损船壳、强化玻璃：优良绝热（68%）
		if(b == CoreboundBlocks.wreck_hull || b instanceof BlockErbiumGlass || b instanceof BlockNTMGlassCT) return 0.68F;
		Material mat = b.getMaterial();
		if(mat == Material.iron || mat == Material.anvil) return 0.68F;
		// 致密岩石/混凝土：中等绝热（45%）
		if(mat == Material.rock) return 0.45F;
		return 0.22F;
	}

	/** 相邻气密舱共墙导热率 [0.08 .. 0.72]：金属薄墙高导热会猛烈串热，绝热耐火砖/石棉阻热 92%。 */
	public static float evaluateSharedWallConductance(Block b) {
		if(b == null) return 0.50F;
		if(b == CoreboundBlocks.thermal_brick || b == ModBlocks.deco_asbestos) return 0.08F;
		if(CoreboundBlocks.isSinterCeramicBlock(b)) return 0.22F;
		if(b instanceof BlockErbiumGlass || b instanceof BlockNTMGlassCT) return 0.36F;
		Material mat = b.getMaterial();
		if(mat == Material.iron || mat == Material.anvil) return 0.72F;
		if(mat == Material.rock) return 0.38F;
		return 0.65F;
	}

	private static boolean spaceFurnaceReflInit = false;
	private static Method mSpaceFurnaceIsBurning = null;
	private static Field fSpaceFurnaceBurnTime = null;

	private static boolean isSpaceFurnaceActive(TileEntity te) {
		if(!spaceFurnaceReflInit) {
			spaceFurnaceReflInit = true;
			try {
				Class<?> cls = te.getClass();
				try {
					mSpaceFurnaceIsBurning = cls.getMethod("isBurning");
				} catch(Throwable ignored) {}
				try {
					fSpaceFurnaceBurnTime = cls.getField("burnTime");
				} catch(Throwable ignored) {}
			} catch(Throwable ignored) {}
		}
		try {
			if(mSpaceFurnaceIsBurning != null) {
				Object r = mSpaceFurnaceIsBurning.invoke(te);
				if(r instanceof Boolean) return ((Boolean) r).booleanValue();
			}
			if(fSpaceFurnaceBurnTime != null) {
				return fSpaceFurnaceBurnTime.getInt(te) > 0;
			}
		} catch(Throwable ignored) {}
		return false;
	}

	private static boolean hasNonEmptySlot(ItemStack[] slots, int start, int end) {
		if(slots == null) return false;
		int hi = Math.min(end, slots.length - 1);
		for(int i = Math.max(0, start); i <= hi; i++) {
			if(slots[i] != null) return true;
		}
		return false;
	}

	private static float computeUpgradeMultFromManager(UpgradeManagerNT mgr) {
		if(mgr == null) return 1.0F;
		int speed     = Math.max(0, Math.min(3, mgr.getLevel(UpgradeType.SPEED)));
		int overdrive = Math.max(0, Math.min(3, mgr.getLevel(UpgradeType.OVERDRIVE)));
		int afterburn = Math.max(0, Math.min(3, mgr.getLevel(UpgradeType.AFTERBURN)));
		int power     = Math.max(0, Math.min(3, mgr.getLevel(UpgradeType.POWER)));
		float mult = 1.0F + speed * 0.25F + overdrive * 0.50F + afterburn * 0.35F - power * 0.15F;
		if(mult < 0.55F) mult = 0.55F;
		else if(mult > 3.50F) mult = 3.50F;
		return mult;
	}

	private static float computeUpgradeMultFromSlots(ItemStack[] slots, int start, int end) {
		if(slots == null) return 1.0F;
		int speed = 0, overdrive = 0, afterburn = 0, power = 0;
		int hi = Math.min(end, slots.length - 1);
		for(int i = Math.max(0, start); i <= hi; i++) {
			ItemStack st = slots[i];
			if(st == null || !(st.getItem() instanceof ItemMachineUpgrade)) continue;
			ItemMachineUpgrade up = (ItemMachineUpgrade) st.getItem();
			int tier = Math.max(1, up.tier);
			if(up.type == UpgradeType.SPEED) speed = Math.min(3, speed + tier);
			else if(up.type == UpgradeType.OVERDRIVE) overdrive = Math.min(3, overdrive + tier);
			else if(up.type == UpgradeType.AFTERBURN) afterburn = Math.min(3, afterburn + tier);
			else if(up.type == UpgradeType.POWER) power = Math.min(3, power + tier);
		}
		float mult = 1.0F + speed * 0.25F + overdrive * 0.50F + afterburn * 0.35F - power * 0.15F;
		if(mult < 0.55F) mult = 0.55F;
		else if(mult > 3.50F) mult = 3.50F;
		return mult;
	}

	/** 评估单台运行中机器的等效热负荷（0 表示停机或非热源；双端 NPE 安全，供室内热平衡、半封闭腔与热像仪共用）。 */
	public static float evaluateTileHeatUnits(TileEntity te) {
		if(te == null || te.isInvalid() || te instanceof TileEntityProxyBase) return 0.0F;

		// ---- 1. HBM 原版：炉窑 / 冶炼 / 直接热源 ----
		if(te instanceof TileEntityFurnace) {
			return ((TileEntityFurnace) te).isBurning() ? 10.0F : 0.0F;
		} else if(te instanceof TileEntityFurnaceBrick) {
			return ((TileEntityFurnaceBrick) te).burnTime > 0 ? 12.0F : 0.0F;
		} else if(te instanceof TileEntityFurnaceIron) {
			TileEntityFurnaceIron fi = (TileEntityFurnaceIron) te;
			return fi.burnTime > 0 ? 12.0F * computeUpgradeMultFromManager(fi.upgradeManager) : 0.0F;
		} else if(te instanceof TileEntityMachineElectricFurnace) {
			TileEntityMachineElectricFurnace ef = (TileEntityMachineElectricFurnace) te;
			return ef.isProcessing() ? 8.0F * computeUpgradeMultFromManager(ef.upgradeManager) : 0.0F;
		} else if(te instanceof TileEntityMicrowave) {
			TileEntityMicrowave mw = (TileEntityMicrowave) te;
			return (mw.time > 0 && mw.speed > 0) ? 6.0F : 0.0F;
		} else if(te instanceof TileEntityRtgFurnace) {
			TileEntityRtgFurnace rf = (TileEntityRtgFurnace) te;
			if(rf.dualCookTime > 0) return 10.0F;
			for(int i = 1; i <= 3; i++) {
				if(rf.getStackInSlot(i) != null) return 4.5F;
			}
			return 0.0F;
		} else if(te instanceof TileEntityDiFurnaceRTG) {
			TileEntityDiFurnaceRTG dr = (TileEntityDiFurnaceRTG) te;
			if(dr.progress > 0) return 14.0F;
			return hasNonEmptySlot(dr.slots, 3, 8) ? 5.0F : 0.0F;
		} else if(te instanceof TileEntityMachineBlastFurnace) {
			return ((TileEntityMachineBlastFurnace) te).isProgressing ? 18.0F : 0.0F;
		} else if(te instanceof TileEntityDiFurnace) {
			return ((TileEntityDiFurnace) te).isProcessing() ? 16.0F : 0.0F;
		} else if(te instanceof TileEntityFurnaceCombination) {
			return ((TileEntityFurnaceCombination) te).wasOn ? 18.0F : 0.0F;
		} else if(te instanceof TileEntityFurnaceSteel) {
			TileEntityFurnaceSteel fs = (TileEntityFurnaceSteel) te;
			return fs.heat > 2000 ? 14.0F : 0.0F;
		} else if(te instanceof TileEntityCrucible) {
			return ((TileEntityCrucible) te).heat > 2000 ? 15.0F : 0.0F;
		} else if(te instanceof TileEntityMachineStrandCaster) {
			return ((TileEntityMachineStrandCaster) te).amount > 0 ? 10.0F : 0.0F;
		} else if(te instanceof TileEntityMachineRotaryFurnace) {
			TileEntityMachineRotaryFurnace rf = (TileEntityMachineRotaryFurnace) te;
			return (rf.isProgressing || rf.burnTime > 0) ? 20.0F : 0.0F;
		} else if(te instanceof TileEntityMachineArcWelder) {
			TileEntityMachineArcWelder aw = (TileEntityMachineArcWelder) te;
			return aw.progress > 0 ? 12.0F * computeUpgradeMultFromManager(aw.upgradeManager) : 0.0F;
		} else if(te instanceof TileEntityMachineArcFurnaceLarge) {
			TileEntityMachineArcFurnaceLarge af = (TileEntityMachineArcFurnaceLarge) te;
			return af.isProgressing ? 35.0F * computeUpgradeMultFromManager(af.upgradeManager) : 0.0F;
		} else if(te instanceof TileEntityHeaterOven) {
			return ((TileEntityHeaterOven) te).burnTime > 0 ? 22.0F : 0.0F;
		} else if(te instanceof TileEntityFireboxBase) {
			return ((TileEntityFireboxBase) te).burnTime > 0 ? 18.0F : 0.0F;
		} else if(te instanceof TileEntityHeaterOilburner) {
			TileEntityHeaterOilburner ob = (TileEntityHeaterOilburner) te;
			return ob.isOn ? 18.0F * computeUpgradeMultFromManager(ob.upgradeManager) : 0.0F;
		} else if(te instanceof TileEntityHeaterElectric) {
			TileEntityHeaterElectric he = (TileEntityHeaterElectric) te;
			if(!he.isOn && he.heatEnergy <= 500) return 0.0F;
			return 10.0F + Math.min(18.0F, Math.max(0, he.getHeatGen()) * 0.018F);
		} else if(te instanceof TileEntityHeaterHeatex) {
			return ((TileEntityHeaterHeatex) te).heatEnergy > 500 ? 14.0F : 0.0F;
		} else if(te instanceof TileEntityMachinePress) {
			return ((TileEntityMachinePress) te).burnTime > 0 ? 8.0F : 0.0F;
		} else if(te instanceof TileEntityMachineAnnihilator) {
			return ((TileEntityMachineAnnihilator) te).timer > 0 ? 24.0F : 0.0F;
		} else if(te instanceof TileEntityMachineGasFlare) {
			TileEntityMachineGasFlare gf = (TileEntityMachineGasFlare) te;
			return (gf.isOn && gf.doesBurn && gf.tank != null && gf.tank.getFill() > 0) ? 26.0F : 0.0F;

		// ---- 2. HBM 原版：基础化工 / 裂化 / 激光 ----
		} else if(te instanceof TileEntityMachineChemicalPlant) {
			TileEntityMachineChemicalPlant cp = (TileEntityMachineChemicalPlant) te;
			return cp.didProcess ? 4.5F * computeUpgradeMultFromManager(cp.upgradeManager) : 0.0F;
		} else if(te instanceof TileEntityElectrolyser) {
			TileEntityElectrolyser el = (TileEntityElectrolyser) te;
			return (el.progressFluid > 0 || el.progressOre > 0)
					? 10.0F * computeUpgradeMultFromManager(el.upgradeManager) : 0.0F;
		} else if(te instanceof TileEntityMachinePyroOven) {
			TileEntityMachinePyroOven po = (TileEntityMachinePyroOven) te;
			return po.isProgressing ? 22.0F * computeUpgradeMultFromManager(po.upgradeManager) : 0.0F;
		} else if(te instanceof TileEntityMachineRefinery) {
			return ((TileEntityMachineRefinery) te).isOn ? 16.0F : 0.0F;
		} else if(te instanceof TileEntityMachineCatalyticCracker) {
			TileEntityMachineCatalyticCracker cc = (TileEntityMachineCatalyticCracker) te;
			if(cc.tanks != null && cc.tanks.length >= 2 && cc.tanks[0] != null && cc.tanks[1] != null
					&& cc.tanks[0].getFill() >= 100 && cc.tanks[1].getFill() >= 200) {
				return 18.0F;
			}
			return 0.0F;
		} else if(te instanceof TileEntityMachineLiquefactor) {
			TileEntityMachineLiquefactor liq = (TileEntityMachineLiquefactor) te;
			return liq.progress > 0 ? 10.0F * computeUpgradeMultFromManager(liq.upgradeManager) : 0.0F;
		} else if(te instanceof TileEntityMachineCrystallizer) {
			TileEntityMachineCrystallizer cr = (TileEntityMachineCrystallizer) te;
			return (cr.isOn || cr.progress > 0) ? 10.0F * computeUpgradeMultFromManager(cr.upgradeManager) : 0.0F;
		} else if(te instanceof TileEntityMachinePUREX) {
			TileEntityMachinePUREX px = (TileEntityMachinePUREX) te;
			return px.didProcess ? 14.0F * computeUpgradeMultFromManager(px.upgradeManager) : 0.0F;
		} else if(te instanceof TileEntityFEL) {
			TileEntityFEL fel = (TileEntityFEL) te;
			return (fel.isOn && fel.mode != null && fel.mode.ordinal() > 0) ? 16.0F : 0.0F;
		} else if(te instanceof TileEntitySILEX) {
			TileEntitySILEX sx = (TileEntitySILEX) te;
			return (sx.progress > 0 || sx.hasLaser) ? 8.0F : 0.0F;
		} else if(te instanceof TileEntityMachineExposureChamber) {
			TileEntityMachineExposureChamber ec = (TileEntityMachineExposureChamber) te;
			return (ec.isOn || ec.progress > 0) ? 10.0F * computeUpgradeMultFromManager(ec.upgradeManager) : 0.0F;

		// ---- 3. HBM 原版：常规动力 / 锅炉 / RTG ----
		} else if(te instanceof TileEntityMachineWoodBurner) {
			return ((TileEntityMachineWoodBurner) te).isOn ? 14.0F : 0.0F;
		} else if(te instanceof TileEntityMachineDiesel) {
			TileEntityMachineDiesel d = (TileEntityMachineDiesel) te;
			return (d.wasOn || d.isOn) ? 14.0F : 0.0F;
		} else if(te instanceof TileEntityMachineCombustionEngine) {
			return ((TileEntityMachineCombustionEngine) te).wasOn ? 22.0F : 0.0F;
		} else if(te instanceof TileEntityMachineTurbineGas) {
			TileEntityMachineTurbineGas tg = (TileEntityMachineTurbineGas) te;
			return (tg.state == 1 && tg.temp > 100) ? 28.0F : 0.0F;
		} else if(te instanceof TileEntityMachineTurbofan) {
			TileEntityMachineTurbofan tf = (TileEntityMachineTurbofan) te;
			return tf.wasOn ? 26.0F * computeUpgradeMultFromManager(tf.upgradeManager) : 0.0F;
		} else if(te instanceof TileEntityHeatBoiler) {
			return ((TileEntityHeatBoiler) te).heat > 2000 ? 12.0F : 0.0F;
		} else if(te instanceof TileEntityHeatBoilerIndustrial) {
			return ((TileEntityHeatBoilerIndustrial) te).heat > 2000 ? 16.0F : 0.0F;
		} else if(te instanceof TileEntityMachineHephaestus) {
			return ((TileEntityMachineHephaestus) te).bufferedHeat > 0 ? 15.0F : 0.0F;
		} else if(te instanceof TileEntityStirling) {
			TileEntityStirling st = (TileEntityStirling) te;
			if(!st.hasCog || st.heat <= 0) return 0.0F;
			return st.heat > 300 ? 12.0F : 8.0F;
		} else if(te instanceof TileEntityMachineRTG) {
			return ((TileEntityMachineRTG) te).heat > 0 ? 4.5F : 0.0F;
		} else if(te instanceof TileEntityMachineRadiolysis) {
			return ((TileEntityMachineRadiolysis) te).heat > 0 ? 8.0F : 0.0F;
		} else if(te instanceof TileEntitySteamEngine) {
			TileEntitySteamEngine se = (TileEntitySteamEngine) te;
			return (se.powerBuffer > 0L || Math.abs(se.rotor - se.lastRotor) > 0.05F) ? 6.0F : 0.0F;
		} else if(te instanceof TileEntityChungus) {
			return ((TileEntityChungus) te).operational ? 24.0F : 0.0F;
		} else if(te instanceof TileEntityTurbineBase) {
			return ((TileEntityTurbineBase) te).operational ? 14.0F : 0.0F;

		// ---- 4. 附属 MakeNTMGreatAgain 保留热源 ----
		} else if(te instanceof TileEntityElectrolyzerReborn) {
			return ((TileEntityElectrolyzerReborn) te).progress > 0 ? 6.5F : 0.0F;
		} else if(te instanceof TileEntityArcHeater) {
			TileEntityArcHeater ah = (TileEntityArcHeater) te;
			if(!ah.isOn && ah.heatEnergy <= 1000) return 0.0F;
			return 8.0F + Math.min(24.0F, Math.max(0, ah.getHeatGen()) * 0.0024F);
		} else if(te instanceof TileEntityHeatexReborn) {
			return ((TileEntityHeatexReborn) te).heatEnergy > 500 ? 16.0F : 0.0F;
		} else if(te instanceof TileEntityElectricBoiler) {
			return ((TileEntityElectricBoiler) te).heat > TileEntityElectricBoiler.MIN_HEAT + 200 ? 12.0F : 0.0F;
		} else if(te instanceof TileEntityElectricBlastFurnace) {
			TileEntityElectricBlastFurnace ebf = (TileEntityElectricBlastFurnace) te;
			if(!ebf.heatingUp && ebf.heat <= 5000.0F) return 0.0F;
			int sp = Math.max(0, Math.min(3, ebf.upgradeTier(UpgradeType.SPEED)));
			return 26.0F * (1.0F + sp * 0.25F);
		} else if(te instanceof TileEntityLargeThermalPowerStation) {
			TileEntityLargeThermalPowerStation ltps = (TileEntityLargeThermalPowerStation) te;
			if(!ltps.enabled || (ltps.heat <= 0 && ltps.lastProduction <= 0L)) return 0.0F;
			return 45.0F * computeUpgradeMultFromSlots(ltps.slots,
					TileEntityLargeThermalPowerStation.SLOT_UPGRADE_1,
					TileEntityLargeThermalPowerStation.SLOT_UPGRADE_2);
		} else if(te instanceof TileEntityIndustrialGasTurbine) {
			TileEntityIndustrialGasTurbine igt = (TileEntityIndustrialGasTurbine) te;
			if(!igt.running || igt.temperature <= 80.0D) return 0.0F;
			return 35.0F * computeUpgradeMultFromSlots(igt.slots,
					TileEntityIndustrialGasTurbine.SLOT_UPGRADE_1,
					TileEntityIndustrialGasTurbine.SLOT_UPGRADE_2);
		} else if(te instanceof TileEntityHeatRecoverySteamGenerator) {
			return ((TileEntityHeatRecoverySteamGenerator) te).bodyTempC > 100.0D ? 22.0F : 0.0F;
		} else if(te instanceof TileEntityHotGasDuct) {
			TileEntityHotGasDuct duct = (TileEntityHotGasDuct) te;
			return (duct.wallTempC > 120.0D || duct.nodeTempC > 150.0D) ? 2.0F : 0.0F;

		// ---- 5. 航天版 (NTM: Space) 零硬依赖反射与 IHeatSource 兜底 ----
		} else if("TileEntityFurnaceSpace".equals(te.getClass().getSimpleName())) {
			return isSpaceFurnaceActive(te) ? 10.0F : 0.0F;
		} else if(te instanceof IHeatSource) {
			int stored = ((IHeatSource) te).getHeatStored();
			if(stored > 500) {
				return Math.min(24.0F, 10.0F + (stored / 25000.0F) * 14.0F);
			}
		}
		return 0.0F;
	}

	/** 仅扫描密闭室覆盖区块内的 chunkTileEntityMap（绝不遍历全服 loadedTileEntityList），返回按房间体积稀释后的等效升温 (°C)。 */
	@SuppressWarnings("unchecked")
	private static float computeInternalMachineHeatDelta(World world, EuropaCleanRoomManager.CleanCellVolume cells,
			List<HeatSourceEntry> outEntries, float[] outSpaceCoolingC) {
		int minX = cells.getMinX() - 1, maxX = cells.getMinX() + cells.getSizeX();
		int minY = cells.getMinY() - 1, maxY = cells.getMinY() + cells.getSizeY();
		int minZ = cells.getMinZ() - 1, maxZ = cells.getMinZ() + cells.getSizeZ();

		int minCx = minX >> 4, maxCx = maxX >> 4;
		int minCz = minZ >> 4, maxCz = maxZ >> 4;
		boolean checkSpaceCooler = (outSpaceCoolingC != null && EuropaSpaceCompat.isSpaceModLoaded());

		float rawHeatUnits = 0.0F;
		float spaceCoolUnits = 0.0F;
		for(int cx = minCx; cx <= maxCx; cx++) {
			for(int cz = minCz; cz <= maxCz; cz++) {
				if(!isChunkLoadedFast(world, cx, cz)) continue;
				Chunk ch = world.getChunkFromChunkCoords(cx, cz);
				if(ch == null || ch.chunkTileEntityMap == null || ch.chunkTileEntityMap.isEmpty()) continue;
				Collection<TileEntity> tes = ch.chunkTileEntityMap.values();
				for(TileEntity te : tes) {
					if(te == null || te.isInvalid()) continue;
					if(te.xCoord < minX || te.xCoord > maxX || te.yCoord < minY || te.yCoord > maxY
							|| te.zCoord < minZ || te.zCoord > maxZ) continue;
					if(!cells.contains(te.xCoord, te.yCoord, te.zCoord)
							&& !cells.contains(te.xCoord, te.yCoord + 1, te.zCoord)) continue;

					if(checkSpaceCooler) {
						float cool = EuropaSpaceCompat.evaluateSpaceCoolerTileC(te);
						if(cool > 0.0F) spaceCoolUnits += cool;
					}

					float heat = evaluateTileHeatUnits(te);
					if(heat > 0.0F) {
						rawHeatUnits += heat;
						if(outEntries != null && outEntries.size() < 12) {
							Block blk = ch.getBlock(te.xCoord & 15, te.yCoord, te.zCoord & 15);
							String bName = blk != null ? (blk.getUnlocalizedName() + ".name") : "tile.machine";
							outEntries.add(new HeatSourceEntry(te.xCoord, te.yCoord, te.zCoord, heat, bName));
						}
					}
				}
			}
		}
		float volumeScale = Math.max(1.0F, cells.size() / 96.0F);
		if(outSpaceCoolingC != null && spaceCoolUnits > 0.0F) {
			outSpaceCoolingC[0] = Math.min(120.0F, spaceCoolUnits / volumeScale);
		}
		if(rawHeatUnits <= 0.01F) return 0.0F;
		// 大舱室热容更高、稀释更强；小黑屋堆满热源设备可真实烤过 150°C 乃至 220°C（上限 +150°C）
		return Math.min(150.0F, rawHeatUnits / volumeScale);
	}

	// =========================================================================
	// 5. L4 0 bar 人工真空室判定（供生存减压与后期 0G 机器配方共用）
	// =========================================================================

	/** 判断给定坐标是否处于落日七号已抽空的 0 bar 人工真空密闭室（总压 < 5.0 kPa）。 */
	public static boolean isArtificialVacuumRoomAt(World world, int x, int y, int z) {
		if(world == null || !CoreboundMode.isCoreboundWorld(world)) return false;
		EuropaRoomAtmosphere room = EuropaCleanRoomManager.getRoomAtmosphereAt(world, x, y, z);
		if(room == null || room.getStatus() != EuropaRoomAtmosphere.STATUS_SEALED) return false;
		float baseCap = Math.max(1000.0F, room.getBaseCapacity());
		float totalKpa = (room.getTotalGasMb() / baseCap) * EuropaRoomAtmosphere.STD_ATM_KPA;
		return totalKpa < ARTIFICIAL_VACUUM_MAX_KPA;
	}
}
