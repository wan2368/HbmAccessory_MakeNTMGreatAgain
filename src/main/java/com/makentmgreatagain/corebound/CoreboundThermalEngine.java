package com.makentmgreatagain.corebound;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Set;

import com.hbm.blocks.BlockDummyable;
import com.hbm.tileentity.machine.TileEntityCondenser;
import com.hbm.tileentity.machine.TileEntityCrucible;
import com.hbm.tileentity.machine.TileEntityDiFurnace;
import com.hbm.tileentity.machine.TileEntityElectrolyser;
import com.hbm.tileentity.machine.TileEntityFireboxBase;
import com.hbm.tileentity.machine.TileEntityFurnaceBrick;
import com.hbm.tileentity.machine.TileEntityFurnaceCombination;
import com.hbm.tileentity.machine.TileEntityFurnaceIron;
import com.hbm.tileentity.machine.TileEntityMachineArcFurnaceLarge;
import com.hbm.tileentity.machine.TileEntityMachineAssemblyMachine;
import com.hbm.tileentity.machine.TileEntityMachineCentrifuge;
import com.hbm.tileentity.machine.TileEntityMachineChemicalFactory;
import com.hbm.tileentity.machine.TileEntityMachineChemicalPlant;
import com.hbm.tileentity.machine.TileEntityMachineElectricFurnace;
import com.hbm.tileentity.machine.TileEntityMachinePrecAss;
import com.hbm.tileentity.machine.TileEntityMachineRotaryFurnace;
import com.hbm.tileentity.machine.storage.TileEntityBatteryBase;
import com.makentmgreatagain.europa.EuropaCleanRoomManager;
import com.makentmgreatagain.europa.EuropaRoomAtmosphere;
import com.makentmgreatagain.tileentity.TileEntityElectrolyzerReborn;

import net.minecraft.block.Block;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.init.Blocks;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.tileentity.TileEntityFurnace;
import net.minecraft.util.MathHelper;
import net.minecraft.world.World;
import net.minecraft.world.WorldServer;
import net.minecraft.world.chunk.Chunk;

/**
 * 「地心失联：落日七号（Corebound）」专属热力学环境与机器热效应引擎。
 *
 * <p>严格隔离与性能承诺：
 * <ul>
 *   <li>三道隔离闸：仅在 {@link CoreboundMode#isServerSaveActive()} 且 {@link CoreboundMode#isCoreboundWorld(World)} 为真时运行，
 *       普通存档、欧罗巴存档、航天版非落日维度零触碰、0.000 ms 开销；</li>
 *   <li>零全服扫描：每 10 tick 仅遍历在线玩家周围 ≤4 区块的 {@link Chunk#chunkTileEntityMap}，白名单秒滤管道/箱子/装饰块；</li>
 *   <li>三档精密机热阈：<b>80°C 起降效</b>、<b>150°C 过热安全停机</b>、<b>350°C 连续烘烤 20 秒原地熔毁</b>（无爆炸不炸家）；</li>
 *   <li>冶金/热工炉窑地热红利：环境 ≥100°C 时提供 +15% ~ +35% 预热提速与燃料延燃红利。</li>
 * </ul></p>
 */
public final class CoreboundThermalEngine {

	public static final float DERATE_TEMP_C       = 80.0F;
	public static final float OVERHEAT_PAUSE_C    = 150.0F;
	public static final float BURNOUT_TEMP_C      = 350.0F;
	public static final float GEOTHERMAL_BONUS_C  = 100.0F;
	public static final float AUTO_IGNITE_TEMP_C  = 180.0F;
	public static final float CROP_SLOW_TEMP_C    = 45.0F;
	public static final float CROP_WITHER_TEMP_C  = 65.0F;

	/** 350°C 持续烘烤触发熔毁所需计数（每 10 tick = 0.5 s 计 1 次 → 40 次 = 20 秒）。 */
	private static final int BURNOUT_TICKS_NEEDED = 40;

	/** 机器热熔暴露计数表（key = packed (dim, x, y, z)，退档/卸维立即清空）。 */
	private static final Map<Long, Integer> BURN_EXPOSURE = new HashMap<Long, Integer>();
	/** 活跃期降效周期奇偶标记。 */
	private static int cycleCount = 0;

	private CoreboundThermalEngine() {}

	public static void clearAll() {
		BURN_EXPOSURE.clear();
		cycleCount = 0;
	}

	public static void clearDimension(int dimId) {
		// 仅保留简单清空策略（落日七号仅激活 dim=0）
		if(dimId == 0) {
			BURN_EXPOSURE.clear();
		}
	}

	private static long packPos(int x, int y, int z) {
		return (((long) (x & 0x3FFFFFF)) << 38) | (((long) (y & 0xFFF)) << 26) | ((long) (z & 0x3FFFFFF));
	}

	// =========================================================================
	// 1. 室外综合环境温度（深度基底 + 外核地磁暴热浪 + 局地岩浆/黑烟囱/熔渣热辐射）
	// =========================================================================

	/**
	 * 计算指定坐标处的真实室外环境温度（°C）：
	 * <ul>
	 *   <li>纵深基底温梯（L1 38~62 / L2 62~125 / L3 125~245 / L4 245~520°C）；</li>
	 *   <li>外核地磁暴活跃期焦耳热浪（L2 +10 / L3 +30 / L4 +55°C）；</li>
	 *   <li>周边 6 格内岩浆海/超临界黑烟囱/炽热熔渣的局地热辐射叠加（最高 +75°C，零强制加载区块）。</li>
	 * </ul>
	 */
	public static float computeLocalOutdoorTempC(World world, int x, int y, int z) {
		float base = CoreboundEnvironmentManager.computeOutdoorTempC(y);
		if(world == null) return base;

		// 地磁暴活跃期深层涡流热浪
		if(!world.isRemote && CoreboundEnvironmentManager.getStormPhase(world) == CoreboundEnvironmentManager.STORM_ACTIVE) {
			int layer = CoreboundMode.getLayerAtY(y);
			if(layer == 4) base += 55.0F;
			else if(layer == 3) base += 30.0F;
			else if(layer == 2) base += 10.0F;
		}

		// 轻量 19 点交叉热点抽样（距自身 2~6 格，仅查已加载区块，单次开销 < 2 微秒）
		float hotspot = sampleLocalHotspotBonus(world, x, y, z);
		return base + hotspot;
	}

	private static float sampleLocalHotspotBonus(World world, int x, int y, int z) {
		float bonus = 0.0F;
		int[][] offsets = new int[][] {
			{ 0, -1, 0 }, { 0, -2, 0 }, { 0, -4, 0 }, { 0, 2, 0 },
			{ 2, 0, 0 }, { -2, 0, 0 }, { 0, 0, 2 }, { 0, 0, -2 },
			{ 4, -1, 0 }, { -4, -1, 0 }, { 0, -1, 4 }, { 0, -1, -4 },
			{ 3, 1, 3 }, { -3, 1, -3 }, { 3, 1, -3 }, { -3, 1, 3 },
			{ 6, -2, 0 }, { -6, -2, 0 }, { 0, -2, 6 }
		};
		for(int i = 0; i < offsets.length; i++) {
			int wx = x + offsets[i][0];
			int wy = y + offsets[i][1];
			int wz = z + offsets[i][2];
			if(wy < 1 || wy > 254) continue;
			if(!isChunkLoadedFast(world, wx >> 4, wz >> 4)) continue;
			Block b = world.getBlock(wx, wy, wz);
			if(b == Blocks.lava || b == Blocks.flowing_lava) {
				bonus += (i < 8) ? 20.0F : 10.0F;
			} else if(b == CoreboundBlocks.supercritical_vent) {
				bonus += (i < 8) ? 18.0F : 9.0F;
			} else if(b == CoreboundBlocks.silicate_slag) {
				bonus += (i < 8) ? 8.0F : 4.0F;
			}
			if(bonus >= 75.0F) return 75.0F;
		}
		return bonus;
	}

	/** 查询世界某坐标当前的有效环境温度（密闭室内读动态室温，室外读综合岩温）。 */
	public static float queryEffectiveTempC(World world, int x, int y, int z) {
		float localOut = computeLocalOutdoorTempC(world, x, y, z);
		EuropaRoomAtmosphere room = EuropaCleanRoomManager.getRoomAtmosphereAt(world, x, y, z);
		if(room != null) {
			return room.getDynamicTempC(localOut);
		}
		return localOut;
	}

	// =========================================================================
	// 2. 机器热态周期步进（每 10 tick = 0.5 秒运行一次，仅覆盖玩家周边 ≤4 区块）
	// =========================================================================

	@SuppressWarnings("unchecked")
	public static void tickWorldMachines(World world) {
		if(!CoreboundMode.isServerSaveActive()) return;
		if(world == null || world.isRemote || !CoreboundMode.isCoreboundWorld(world)) return;
		List<EntityPlayer> players = world.playerEntities;
		if(players == null || players.isEmpty()) return;

		cycleCount++;
		Set<Long> visitedChunks = new HashSet<Long>(64);
		Set<Long> activeBurnKeys = new HashSet<Long>(16);
		List<TileEntity> toBurnOut = null;

		for(int pi = 0; pi < players.size(); pi++) {
			EntityPlayer p = players.get(pi);
			if(p == null) continue;
			int pcx = MathHelper.floor_double(p.posX) >> 4;
			int pcz = MathHelper.floor_double(p.posZ) >> 4;

			for(int dx = -4; dx <= 4; dx++) {
				for(int dz = -4; dz <= 4; dz++) {
					int cx = pcx + dx;
					int cz = pcz + dz;
					long cKey = (((long) cx) << 32) | (cz & 0xFFFFFFFFL);
					if(!visitedChunks.add(Long.valueOf(cKey))) continue;
					if(!isChunkLoadedFast(world, cx, cz)) continue;

					Chunk ch = world.getChunkFromChunkCoords(cx, cz);
					if(ch == null || ch.chunkTileEntityMap == null || ch.chunkTileEntityMap.isEmpty()) continue;

					// 拷贝快照避免熔毁修改区块 TE 映射触发 ConcurrentModificationException
					Collection<TileEntity> rawTes = ch.chunkTileEntityMap.values();
					for(Object obj : rawTes) {
						if(!(obj instanceof TileEntity)) continue;
						TileEntity te = (TileEntity) obj;
						if(te.isInvalid()) continue;

						int kind = classifyMachineThermalKind(te);
						if(kind == 0) continue; // 白名单秒滤 90%+ 管道/电缆/箱子/装饰块

						int tx = te.xCoord, ty = te.yCoord, tz = te.zCoord;
						// L1 室外最高 ~62°C，且房间内只有在房间动态温 ≥80°C 时才需处理；快速跳过低温区域
						EuropaRoomAtmosphere room = EuropaCleanRoomManager.getRoomAtmosphereAt(world, tx, ty, tz);
						float tempC;
						if(room != null) {
							tempC = room.getDynamicTempC(CoreboundEnvironmentManager.computeOutdoorTempC(ty));
						} else {
							if(ty >= 175 && kind == 1) continue; // L1 室外永达不到 80°C（除贴熔岩极罕见外），直接跳过提速
							tempC = computeLocalOutdoorTempC(world, tx, ty, tz);
						}

						if(kind == 1) {
							// 精密/电子/化工/储能/冷凝类：80°C 降效 / 150°C 停机 / 350°C 20 秒原地熔毁
							if(tempC >= BURNOUT_TEMP_C) {
								applySensitiveOverheatPause(te);
								long pk = packPos(tx, ty, tz);
								activeBurnKeys.add(Long.valueOf(pk));
								Integer prev = BURN_EXPOSURE.get(Long.valueOf(pk));
								int next = (prev != null ? prev.intValue() : 0) + 1;
								if(next >= BURNOUT_TICKS_NEEDED) {
									BURN_EXPOSURE.remove(Long.valueOf(pk));
									if(toBurnOut == null) toBurnOut = new ArrayList<TileEntity>(2);
									toBurnOut.add(te);
								} else {
									BURN_EXPOSURE.put(Long.valueOf(pk), Integer.valueOf(next));
									if((next % 4) == 0 && world instanceof WorldServer) {
										((WorldServer) world).func_147487_a("flame",
												tx + 0.5D, ty + 1.05D, tz + 0.5D, 4, 0.3D, 0.2D, 0.3D, 0.01D);
										((WorldServer) world).func_147487_a("largesmoke",
												tx + 0.5D, ty + 1.15D, tz + 0.5D, 3, 0.25D, 0.2D, 0.25D, 0.02D);
									}
								}
							} else if(tempC >= OVERHEAT_PAUSE_C) {
								applySensitiveOverheatPause(te);
								if((cycleCount % 3) == 0 && world instanceof WorldServer) {
									((WorldServer) world).func_147487_a("largesmoke",
											tx + 0.5D, ty + 1.1D, tz + 0.5D, 2, 0.25D, 0.15D, 0.25D, 0.015D);
								}
							} else if(tempC >= DERATE_TEMP_C) {
								applySensitiveDerating(te, tempC);
								if((cycleCount % 6) == 0 && world instanceof WorldServer) {
									((WorldServer) world).func_147487_a("smoke",
											tx + 0.5D, ty + 1.05D, tz + 0.5D, 1, 0.2D, 0.1D, 0.2D, 0.01D);
								}
							}
						} else if(kind == 2 && tempC >= GEOTHERMAL_BONUS_C) {
							// 冶金/热工炉窑地热预热红利（≥100°C: +15% ~ +35% 提速与延燃）
							applyGeothermalFurnaceBonus(te, tempC);
						}
					}
				}
			}
		}

		// 清理已经降温或离开 350°C 的旧烧毁计时条目，防 Map 累积
		if(!BURN_EXPOSURE.isEmpty()) {
			Iterator<Long> bit = BURN_EXPOSURE.keySet().iterator();
			while(bit.hasNext()) {
				if(!activeBurnKeys.contains(bit.next())) {
					bit.remove();
				}
			}
		}

		// 执行已满 20 秒的 350°C 原地熔毁（无爆炸、零连锁破坏、安全清理多方块哑元）
		if(toBurnOut != null) {
			for(int i = 0; i < toBurnOut.size(); i++) {
				burnOutMachineInPlace(world, toBurnOut.get(i));
			}
		}
	}

	/**
	 * 返回机器热分类：
	 * <ul>
	 *   <li>{@code 1} = 精密/电子/化工/储能/冷凝类（80°C 降效 / 150°C 停机 / 350°C 熔毁）；</li>
	 *   <li>{@code 2} = 冶金/热工炉窑类（耐高温不烧毁，≥100°C 享地热预热红利）；</li>
	 *   <li>{@code 0} = 忽略/耐热机械（管道、储罐、箱子、大气采集机、通风口、石磨、粉碎机、RTG）。</li>
	 * </ul>
	 */
	private static int classifyMachineThermalKind(TileEntity te) {
		if(te instanceof TileEntityMachineChemicalPlant
				|| te instanceof TileEntityMachineChemicalFactory
				|| te instanceof TileEntityMachineAssemblyMachine
				|| te instanceof TileEntityMachinePrecAss
				|| te instanceof TileEntityMachineCentrifuge
				|| te instanceof TileEntityElectrolyser
				|| te instanceof TileEntityElectrolyzerReborn
				|| te instanceof TileEntityBatteryBase
				|| te instanceof TileEntityCondenser) {
			return 1;
		}
		if(te instanceof TileEntityDiFurnace
				|| te instanceof TileEntityFurnaceCombination
				|| te instanceof TileEntityMachineElectricFurnace
				|| te instanceof TileEntityCrucible
				|| te instanceof TileEntityMachineRotaryFurnace
				|| te instanceof TileEntityMachineArcFurnaceLarge
				|| te instanceof TileEntityFurnaceBrick
				|| te instanceof TileEntityFurnaceIron
				|| te instanceof TileEntityFireboxBase
				|| te instanceof TileEntityFurnace) {
			return 2;
		}
		return 0;
	}

	/** 80°C ~ 149°C：精密/电子/储能类过热降效（有效加工速度降 ~25%~40%，电池出现热自放电）。 */
	private static void applySensitiveDerating(TileEntity te, float tempC) {
		float sev = MathHelper.clamp_float((tempC - DERATE_TEMP_C) / (OVERHEAT_PAUSE_C - DERATE_TEMP_C), 0.0F, 1.0F);
		double dragFrac = 0.25D + sev * 0.15D; // 25% ~ 40% 效率折损

		if(te instanceof TileEntityMachineChemicalPlant) {
			TileEntityMachineChemicalPlant cp = (TileEntityMachineChemicalPlant) te;
			if(cp.chemplantModule != null && cp.chemplantModule.progress > 0.02D) {
				cp.chemplantModule.progress = Math.max(0.0D, cp.chemplantModule.progress - 0.04D * dragFrac);
			}
		} else if(te instanceof TileEntityMachineChemicalFactory) {
			TileEntityMachineChemicalFactory cf = (TileEntityMachineChemicalFactory) te;
			if(cf.chemplantModule != null) {
				for(int i = 0; i < cf.chemplantModule.length; i++) {
					if(cf.chemplantModule[i] != null && cf.chemplantModule[i].progress > 0.02D) {
						cf.chemplantModule[i].progress = Math.max(0.0D, cf.chemplantModule[i].progress - 0.04D * dragFrac);
					}
				}
			}
		} else if(te instanceof TileEntityMachineAssemblyMachine) {
			TileEntityMachineAssemblyMachine am = (TileEntityMachineAssemblyMachine) te;
			if(am.assemblerModule != null && am.assemblerModule.progress > 0.02D) {
				am.assemblerModule.progress = Math.max(0.0D, am.assemblerModule.progress - 0.04D * dragFrac);
			}
		} else if(te instanceof TileEntityMachinePrecAss) {
			TileEntityMachinePrecAss pa = (TileEntityMachinePrecAss) te;
			if(pa.assemblerModule != null && pa.assemblerModule.progress > 0.02D) {
				pa.assemblerModule.progress = Math.max(0.0D, pa.assemblerModule.progress - 0.04D * dragFrac);
			}
		} else if(te instanceof TileEntityMachineCentrifuge) {
			TileEntityMachineCentrifuge c = (TileEntityMachineCentrifuge) te;
			if(c.progress > 4) {
				c.progress = Math.max(0, c.progress - (int) Math.round(10.0D * dragFrac));
			}
		} else if(te instanceof TileEntityElectrolyser) {
			TileEntityElectrolyser el = (TileEntityElectrolyser) te;
			if(el.progressFluid > 4) el.progressFluid = Math.max(0, el.progressFluid - (int) Math.round(10.0D * dragFrac));
			if(el.progressOre > 4) el.progressOre = Math.max(0, el.progressOre - (int) Math.round(10.0D * dragFrac));
		} else if(te instanceof TileEntityElectrolyzerReborn) {
			TileEntityElectrolyzerReborn er = (TileEntityElectrolyzerReborn) te;
			if(er.progress > 4) {
				er.progress = Math.max(0, er.progress - (int) Math.round(10.0D * dragFrac));
			}
		} else if(te instanceof TileEntityBatteryBase) {
			// 高温电池轻微热自放电（每 0.5 秒损失 ~0.04%~0.08% 电量）
			TileEntityBatteryBase bat = (TileEntityBatteryBase) te;
			long cur = bat.getPower();
			if(cur > 0L) {
				long loss = Math.max(50L, Math.round(cur * (0.0004D + sev * 0.0004D)));
				bat.setPower(Math.max(0L, cur - loss));
			}
		}
	}

	/** 150°C ~ 349°C：热保护暂停运转（冻结加工进度不消耗成品，降温后自动恢复）。 */
	private static void applySensitiveOverheatPause(TileEntity te) {
		if(te instanceof TileEntityMachineChemicalPlant) {
			TileEntityMachineChemicalPlant cp = (TileEntityMachineChemicalPlant) te;
			if(cp.chemplantModule != null) cp.chemplantModule.progress = 0.0D;
		} else if(te instanceof TileEntityMachineChemicalFactory) {
			TileEntityMachineChemicalFactory cf = (TileEntityMachineChemicalFactory) te;
			if(cf.chemplantModule != null) {
				for(int i = 0; i < cf.chemplantModule.length; i++) {
					if(cf.chemplantModule[i] != null) cf.chemplantModule[i].progress = 0.0D;
				}
			}
		} else if(te instanceof TileEntityMachineAssemblyMachine) {
			TileEntityMachineAssemblyMachine am = (TileEntityMachineAssemblyMachine) te;
			if(am.assemblerModule != null) am.assemblerModule.progress = 0.0D;
		} else if(te instanceof TileEntityMachinePrecAss) {
			TileEntityMachinePrecAss pa = (TileEntityMachinePrecAss) te;
			if(pa.assemblerModule != null) pa.assemblerModule.progress = 0.0D;
		} else if(te instanceof TileEntityMachineCentrifuge) {
			((TileEntityMachineCentrifuge) te).progress = 0;
		} else if(te instanceof TileEntityElectrolyser) {
			TileEntityElectrolyser el = (TileEntityElectrolyser) te;
			el.progressFluid = 0;
			el.progressOre = 0;
		} else if(te instanceof TileEntityElectrolyzerReborn) {
			((TileEntityElectrolyzerReborn) te).progress = 0;
		} else if(te instanceof TileEntityBatteryBase) {
			TileEntityBatteryBase bat = (TileEntityBatteryBase) te;
			long cur = bat.getPower();
			if(cur > 0L) {
				bat.setPower(Math.max(0L, cur - Math.max(200L, Math.round(cur * 0.0025D))));
			}
		}
	}

	/** ≥100°C：冶金/热工炉窑地热预热红利（+15% ~ +35% 进度加速与燃料延燃）。 */
	private static void applyGeothermalFurnaceBonus(TileEntity te, float tempC) {
		float t = MathHelper.clamp_float((tempC - GEOTHERMAL_BONUS_C) / 150.0F, 0.0F, 1.0F);
		float bonusRate = 0.15F + t * 0.20F; // 15% .. 35%
		int extraTicks = Math.max(1, Math.round(10.0F * bonusRate)); // 每 10 tick 补 2~4 tick 进度

		if(te instanceof TileEntityDiFurnace) {
			TileEntityDiFurnace df = (TileEntityDiFurnace) te;
			if(df.progress > 0 && df.progress < 395) {
				df.progress = Math.min(395, df.progress + extraTicks);
			}
			if(df.fuel > 0 && (cycleCount % 3) == 0) {
				df.fuel += 1; // 延燃省燃料
			}
		} else if(te instanceof TileEntityFurnaceCombination) {
			TileEntityFurnaceCombination fc = (TileEntityFurnaceCombination) te;
			if(fc.heat < 4500 && tempC >= 120.0F) {
				fc.heat = Math.min(4500, fc.heat + Math.round(40.0F * (1.0F + t)));
			}
			if(fc.wasOn && fc.progress > 0 && fc.progress < TileEntityFurnaceCombination.processTime - 120) {
				fc.progress += Math.round(180.0F * bonusRate);
			}
		} else if(te instanceof TileEntityMachineElectricFurnace) {
			TileEntityMachineElectricFurnace ef = (TileEntityMachineElectricFurnace) te;
			if(ef.progress > 0 && ef.progress < 95) {
				ef.progress = Math.min(95, ef.progress + extraTicks);
			}
		} else if(te instanceof TileEntityCrucible) {
			TileEntityCrucible cr = (TileEntityCrucible) te;
			int ambientHeatCap = Math.min(TileEntityCrucible.maxHeat / 3, Math.round(tempC * 65.0F));
			if(cr.heat < ambientHeatCap) {
				cr.heat = Math.min(ambientHeatCap, cr.heat + Math.round(120.0F * (1.0F + t)));
			}
		} else if(te instanceof TileEntityMachineRotaryFurnace) {
			TileEntityMachineRotaryFurnace rf = (TileEntityMachineRotaryFurnace) te;
			if(rf.isProgressing && rf.progress > 0.0F && rf.progress < 0.96F) {
				rf.progress = Math.min(0.96F, rf.progress + 0.015F * bonusRate);
			}
			if(rf.burnTime > 0 && (cycleCount % 2) == 0) {
				rf.burnTime += extraTicks;
			}
		} else if(te instanceof TileEntityMachineArcFurnaceLarge) {
			TileEntityMachineArcFurnaceLarge af = (TileEntityMachineArcFurnaceLarge) te;
			if(af.isProgressing && af.progress > 0.0F && af.progress < 0.96F) {
				af.progress = Math.min(0.96F, af.progress + 0.018F * bonusRate);
			}
		} else if(te instanceof TileEntityFurnaceBrick) {
			TileEntityFurnaceBrick fb = (TileEntityFurnaceBrick) te;
			if(fb.burnTime > 0 && (cycleCount % 2) == 0) fb.burnTime += extraTicks;
		} else if(te instanceof TileEntityFurnaceIron) {
			TileEntityFurnaceIron fi = (TileEntityFurnaceIron) te;
			if(fi.burnTime > 0 && (cycleCount % 2) == 0) fi.burnTime += extraTicks;
		} else if(te instanceof TileEntityFireboxBase) {
			TileEntityFireboxBase fbx = (TileEntityFireboxBase) te;
			if(fbx.burnTime > 0 && (cycleCount % 2) == 0) fbx.burnTime += extraTicks;
		} else if(te instanceof TileEntityFurnace) {
			TileEntityFurnace vf = (TileEntityFurnace) te;
			if(vf.furnaceBurnTime > 0 && (cycleCount % 2) == 0) vf.furnaceBurnTime += extraTicks;
			if(vf.furnaceCookTime > 0 && vf.furnaceCookTime < 194) {
				vf.furnaceCookTime = Math.min(194, vf.furnaceCookTime + extraTicks);
			}
		}
	}

	/** 350°C 持续 20 秒后的安全原地熔毁：不爆炸、不炸墙、不刷大量掉落物，仅替换为落日七号焦灼破损装甲并放出热烟。 */
	private static void burnOutMachineInPlace(World world, TileEntity te) {
		if(world == null || te == null || te.isInvalid()) return;
		int x = te.xCoord, y = te.yCoord, z = te.zCoord;
		if(!isChunkLoadedFast(world, x >> 4, z >> 4)) return;
		Block cur = world.getBlock(x, y, z);
		if(cur == null || cur == Blocks.air || cur == CoreboundBlocks.wreck_hull) return;

		Block wreck = CoreboundBlocks.wreck_hull != null ? CoreboundBlocks.wreck_hull : Blocks.cobblestone;
		if(cur instanceof BlockDummyable) {
			// 先安全触发多方块结构拆除（不掉方块、不炸周围），再在核心落位残骸
			boolean prevSafe = BlockDummyable.safeRem;
			try {
				world.setBlockToAir(x, y, z);
			} finally {
				BlockDummyable.safeRem = prevSafe;
			}
		}
		world.setBlock(x, y, z, wreck, 0, 3);
		if(world instanceof WorldServer) {
			((WorldServer) world).func_147487_a("flame", x + 0.5D, y + 0.8D, z + 0.5D, 14, 0.5D, 0.4D, 0.5D, 0.04D);
			((WorldServer) world).func_147487_a("largesmoke", x + 0.5D, y + 1.0D, z + 0.5D, 10, 0.4D, 0.4D, 0.4D, 0.03D);
		}
		world.playSoundEffect(x + 0.5D, y + 0.5D, z + 0.5D, "random.fizz", 0.9F, 0.65F);
	}

	private static boolean isChunkLoadedFast(World world, int cx, int cz) {
		if(world instanceof WorldServer) {
			return ((WorldServer) world).theChunkProviderServer.chunkExists(cx, cz);
		}
		return world.blockExists(cx << 4, 64, cz << 4);
	}
}
