package com.makentmgreatagain.blocks.distill;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

import com.hbm.util.fauxpointtwelve.BlockPos;

import net.minecraft.nbt.NBTTagCompound;
import net.minecraftforge.common.util.ForgeDirection;

/**
 * 模块化精馏塔成型后由三维内部构件布局推导出的物理与化工参数（纯数据 + NBT 持久化）。
 * 同时服务于酿酒精馏与 HBM/附属化工分馏流程。
 */
public final class DistillTowerStats {

	public int sizeX;
	public int sizeY;
	public int sizeZ;
	/** 成型后整塔最底层世界 Y 坐标，用于精确区分真正底座层与悬挑/收分台阶。 */
	public int minY;

	public int interiorHeight;
	public int interiorVolume;
	public int vaporSpace;
	public int portCount;

	public int reboilerCount;
	/** 再沸蒸发通量（放在底层效率 100%，位置越高衰减越明显） */
	public float reboilerPower;

	public int trayCount;
	/** 有效理论塔板数（按垂直有效层数 + 截面积覆盖度计算） */
	public float effectiveStages;

	public int copperCount;
	/** 铜催化脱硫效率（紧邻塔盘或再沸器时获得额外协同加成） */
	public float copperEfficiency;

	public int leadCount;
	/** 铅炭净辐/除杂能力 */
	public float radScrubPower;

	public int condenserCount;
	/** 顶部冷凝负荷（放在顶层效率 100%，位置越低衰减越明显） */
	public float condenserCapacity;

	/** 回流热平衡比（condenserCapacity / reboilerPower；>=1.0 为理想稳态，<1.0 存在冲塔损耗） */
	public float refluxBalance;

	public int vacuumCount;
	/** 真空抽气强度（0.0..1.0；>=0.5 解锁低温真空精馏模式） */
	public float vacuumStrength;

	public boolean isVacuumReady() {
		return vacuumStrength >= 0.5F;
	}

	/** 根据扫描到的三维内部构件与空腔数据计算整塔性能参数。 */
	public static DistillTowerStats compute(
			int sizeX, int sizeY, int sizeZ,
			int minIntY, int maxIntY,
			int vaporSpace, int portCount,
			Map<BlockPos, DistillCoreType> cores) {
		DistillTowerStats s = new DistillTowerStats();
		s.sizeX = sizeX;
		s.sizeY = sizeY;
		s.sizeZ = sizeZ;
		s.interiorHeight = Math.max(1, maxIntY - minIntY + 1);
		s.vaporSpace = Math.max(0, vaporSpace);
		s.interiorVolume = cores.size() + s.vaporSpace;
		s.portCount = portCount;

		int spanY = Math.max(1, maxIntY - minIntY);
		Set<Integer> trayLayers = new HashSet<Integer>();
		Map<Integer, Integer> layerTrayCounts = new HashMap<Integer, Integer>();

		for(Map.Entry<BlockPos, DistillCoreType> e : cores.entrySet()) {
			BlockPos pos = e.getKey();
			DistillCoreType type = e.getValue();
			float relY = (float) (pos.getY() - minIntY) / (float) spanY; // 0.0=最底层, 1.0=最顶层

			switch(type) {
			case REBOILER: {
				s.reboilerCount++;
				// 底层 1.0，越往上效率越低（最低 0.35）
				float eff = Math.max(0.35F, 1.0F - relY * 0.65F);
				s.reboilerPower += eff;
				break;
			}
			case TRAY: {
				s.trayCount++;
				Integer yKey = Integer.valueOf(pos.getY());
				trayLayers.add(yKey);
				Integer cur = layerTrayCounts.get(yKey);
				layerTrayCounts.put(yKey, Integer.valueOf((cur != null ? cur.intValue() : 0) + 1));
				break;
			}
			case COPPER_PACKING: {
				s.copperCount++;
				float bonus = 1.0F;
				for(ForgeDirection d : ForgeDirection.VALID_DIRECTIONS) {
					DistillCoreType nb = cores.get(new BlockPos(pos.getX() + d.offsetX, pos.getY() + d.offsetY, pos.getZ() + d.offsetZ));
					if(nb == DistillCoreType.TRAY || nb == DistillCoreType.REBOILER) {
						bonus += 0.25F;
					}
				}
				s.copperEfficiency += Math.min(2.0F, bonus);
				break;
			}
			case LEAD_PACKING: {
				s.leadCount++;
				s.radScrubPower += 1.0F;
				break;
			}
			case CONDENSER: {
				s.condenserCount++;
				// 顶层 1.0，越往下效率越低（最低 0.35）
				float eff = Math.max(0.35F, 1.0F - (1.0F - relY) * 0.65F);
				s.condenserCapacity += eff;
				break;
			}
			case VACUUM: {
				s.vacuumCount++;
				break;
			}
			default:
				break;
			}
		}

		// 理论塔板数：每层有效塔盘贡献基础 1 级，同层铺设越宽提供额外传质修正（最高每层 1.6 级）
		float stages = 0.0F;
		for(Integer yKey : trayLayers) {
			int cnt = layerTrayCounts.get(yKey).intValue();
			stages += 1.0F + Math.min(0.6F, (float) Math.sqrt(Math.max(0, cnt - 1)) * 0.22F);
		}
		s.effectiveStages = round1(stages);
		s.reboilerPower = round1(s.reboilerPower);
		s.condenserCapacity = round1(s.condenserCapacity);
		s.copperEfficiency = round1(s.copperEfficiency);
		s.radScrubPower = round1(s.radScrubPower);
		s.refluxBalance = s.reboilerPower > 0.01F
				? round2(s.condenserCapacity / s.reboilerPower)
				: (s.condenserCapacity > 0.0F ? 2.0F : 0.0F);
		// 真空强度：每 12 格腔体配 1 台真空泵可达满真空 (1.0)，至少达到 0.5 解锁低温真空模式
		float neededForFull = Math.max(1.0F, s.interiorVolume / 12.0F);
		s.vacuumStrength = round2(Math.min(1.0F, s.vacuumCount / neededForFull));
		return s;
	}

	private static float round1(float v) {
		return Math.round(v * 10.0F) / 10.0F;
	}

	private static float round2(float v) {
		return Math.round(v * 100.0F) / 100.0F;
	}

	public void writeToNBT(NBTTagCompound nbt) {
		nbt.setInteger("sX", sizeX);
		nbt.setInteger("sY", sizeY);
		nbt.setInteger("sZ", sizeZ);
		nbt.setInteger("mY", minY);
		nbt.setInteger("iH", interiorHeight);
		nbt.setInteger("iV", interiorVolume);
		nbt.setInteger("vSp", vaporSpace);
		nbt.setInteger("pCnt", portCount);
		nbt.setInteger("rCnt", reboilerCount);
		nbt.setFloat("rPwr", reboilerPower);
		nbt.setInteger("tCnt", trayCount);
		nbt.setFloat("stg", effectiveStages);
		nbt.setInteger("cuCnt", copperCount);
		nbt.setFloat("cuEff", copperEfficiency);
		nbt.setInteger("pbCnt", leadCount);
		nbt.setFloat("pbScr", radScrubPower);
		nbt.setInteger("cCnt", condenserCount);
		nbt.setFloat("cCap", condenserCapacity);
		nbt.setFloat("rBal", refluxBalance);
		nbt.setInteger("vCnt", vacuumCount);
		nbt.setFloat("vStr", vacuumStrength);
	}

	public static DistillTowerStats readFromNBT(NBTTagCompound nbt) {
		DistillTowerStats s = new DistillTowerStats();
		s.sizeX = nbt.getInteger("sX");
		s.sizeY = nbt.getInteger("sY");
		s.sizeZ = nbt.getInteger("sZ");
		s.minY = nbt.getInteger("mY");
		s.interiorHeight = nbt.getInteger("iH");
		s.interiorVolume = nbt.getInteger("iV");
		s.vaporSpace = nbt.getInteger("vSp");
		s.portCount = nbt.getInteger("pCnt");
		s.reboilerCount = nbt.getInteger("rCnt");
		s.reboilerPower = nbt.getFloat("rPwr");
		s.trayCount = nbt.getInteger("tCnt");
		s.effectiveStages = nbt.getFloat("stg");
		s.copperCount = nbt.getInteger("cuCnt");
		s.copperEfficiency = nbt.getFloat("cuEff");
		s.leadCount = nbt.getInteger("pbCnt");
		s.radScrubPower = nbt.getFloat("pbScr");
		s.condenserCount = nbt.getInteger("cCnt");
		s.condenserCapacity = nbt.getFloat("cCap");
		s.refluxBalance = nbt.getFloat("rBal");
		s.vacuumCount = nbt.getInteger("vCnt");
		s.vacuumStrength = nbt.getFloat("vStr");
		return s;
	}
}
