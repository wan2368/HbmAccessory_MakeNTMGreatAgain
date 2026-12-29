package com.makentmgreatagain.corebound;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import com.makentmgreatagain.init.ModBlocks;

import net.minecraft.block.Block;
import net.minecraft.entity.EnumCreatureType;
import net.minecraft.init.Blocks;
import net.minecraft.util.IProgressUpdate;
import net.minecraft.world.ChunkPosition;
import net.minecraft.world.World;
import net.minecraft.world.biome.BiomeGenBase;
import net.minecraft.world.chunk.Chunk;
import net.minecraft.world.chunk.IChunkProvider;

/**
 * 「地心失联：落日七号（Corebound）」全封闭四层纵深区块生成器（Y=0..255）。
 *
 * <p>核心地质与视觉特性：
 * <ul>
 *   <li>97.6% 致密高压实心岩层 + 约 2.4%（每 5×5×5 子区块约 3 个子区块体量）稀疏多态空腔；</li>
 *   <li><b>3D 邻域泊松互斥</b>：彻底杜绝相邻两个空腔撞车重叠或把前一个空腔的黑烟囱挖成悬空柱；</li>
 *   <li><b>两阶段雕刻与地标塑形</b>：先完成全部空腔雕刻（断层/峡谷/刺状腔/气囊），再基于真实实心地板与顶板构筑每层专属 3D 地质奇观：
 *     L1 坍塌碎石堆与承压岩柱 / L2 单座宽底收尖黑烟囱塔与水平晶带 / L3 阶梯撕裂壁与斜拉断层岩桥 / L4 熔岩孤岛柱与顶板细熔岩帘；</li>
 *   <li>四层差异化低密度微地貌装饰（贴地盐屑与垂锥 / 聚簇幽蓝斜晶 / 斜裂页岩断片 / 炽裂熔渣泡），不再满地铺草。</li>
 * </ul></p>
 */
public class ChunkProviderCorebound implements IChunkProvider {

	private static final int GRID_XZ = 5;  // 0, 4, 8, 12, 16
	private static final int GRID_Y  = 65; // 0, 4, 8, ..., 256
	private static final int GRID_SIZE = GRID_XZ * GRID_Y * GRID_XZ;

	private static final int L4_LAVA_LEVEL = 12;
	/** 方案 B：L4 液态铁镍外核海平面（Y=6..38 为静止高温液态铁镍海，Y=39..46 为顶盖热气拱腔与露头晶岛）。 */
	private static final int OUTER_CORE_SEA_LEVEL = 38;
	/** L3 液固过渡带底部岩浆渗涌高度阈值。 */
	private static final int L3_MAGMA_PRELUDE_Y = 58;
	private static final int GEODE_CELL = 40;
	private static final int TUBE_CELL = 48;
	private static final int LAYER_BLEND_HALF = 6;
	private static final float CAVITY_RAW_PROB = 0.046F;

	private static final int SHAPE_POCKET       = 0; // 受压扁平气囊 / 热液穹顶
	private static final int SHAPE_FAULT        = 1; // 倾斜断层滑移裂隙
	private static final int SHAPE_CANYON       = 2; // 狭深构造峡谷槽（带水平页岩阶梯）
	private static final int SHAPE_SPIKY        = 3; // 刺状放射晶腔（含尖刺岩柱与锯齿轮廓）
	private static final int SHAPE_MEGACRYSTAL  = 4; // 奈卡巨型晶洞（斜插多根 2×2 贯通巨晶梁）
	private static final int SHAPE_COLUMNS      = 5; // 柱状节理六角石柱厅（错层柱阵神殿）
	private static final int SHAPE_VENT_BASIN   = 6; // 热液黑烟囱群盆地（波纹熔渣台地 + 3~5 座喷口塔群）
	private static final int SHAPE_THRUST_FAULT = 7; // 叠瓦逆冲断层阶梯（错断矿脉 + 陡崖阶梯）
	private static final int SHAPE_ROCKBURST    = 8; // 岩爆塌方穹窿（倒漏斗顶裂 + 巨型塌方碎石山）

	private static final class CavitySpec {
		int cx, cy, cz;
		int shape;
		int layer;
		int subZone; // 每层 3 大水平地质亚区（0 / 1 / 2），驱动不同岩相、空腔形态与 3D 地标
		float px, py, pz;
		float rx, ry, rz;
		float cosA, sinA;
		float faultTilt, faultHalfThick;
		int spikeArms;
		float spikePhase;
		int x0, x1, y0, y1, z0, z1;
	}

	/** 采样约 90~130 格宽度的水平地质亚区宏噪声（各层错开偏移，避免四层垂直完全重合）。 */
	private float sampleMacroZone(double wx, double wz, int layer) {
		double ox = layer * 137.0D;
		double oz = layer * -91.0D;
		float low  = noise2D((wx + ox) * 0.011D, (wz + oz) * 0.011D, 0x6A01L + layer * 17L);
		float med  = noise2D((wx - oz) * 0.026D, (wz + ox) * 0.026D, 0x6A02L + layer * 31L);
		return low * 0.72F + med * 0.28F;
	}

	private static int classifySubZone(float macroVal) {
		if(macroVal < 0.37F) return 0;
		if(macroVal > 0.63F) return 2;
		return 1;
	}

	private final World worldObj;
	private final long seed;

	private final float[] coarseWarp = new float[GRID_SIZE];
	private final float[] coarseOre  = new float[GRID_SIZE];

	public ChunkProviderCorebound(World world, long seed) {
		this.worldObj = world;
		this.seed = seed;
	}

	// =========================================================================
	// 确定性哈希与 2D/3D 平滑值噪声
	// =========================================================================

	private static long mix64(long z) {
		z = (z ^ (z >>> 30)) * 0xBF58476D1CE4E5B9L;
		z = (z ^ (z >>> 27)) * 0x94D049BB133111EBL;
		return z ^ (z >>> 31);
	}

	private float hash3(int x, int y, int z, long salt) {
		long h = mix64(seed ^ salt ^ (x * 341873128712L) ^ (y * 132897987541L) ^ (z * 42317861L));
		return (h & 0xFFFFFFL) / (float) 0x1000000;
	}

	private float hash2(int x, int z, long salt) {
		long h = mix64(seed ^ salt ^ (x * 341873128712L) ^ (z * 132897987541L));
		return (h & 0xFFFFFFL) / (float) 0x1000000;
	}

	private float noise2D(double x, double z, long salt) {
		int xi = floorInt(x);
		int zi = floorInt(z);
		float xf = (float) (x - xi);
		float zf = (float) (z - zi);
		float u = xf * xf * (3.0F - 2.0F * xf);
		float v = zf * zf * (3.0F - 2.0F * zf);

		float n00 = hash2(xi,     zi,     salt);
		float n10 = hash2(xi + 1, zi,     salt);
		float n01 = hash2(xi,     zi + 1, salt);
		float n11 = hash2(xi + 1, zi + 1, salt);

		float nx0 = n00 + (n10 - n00) * u;
		float nx1 = n01 + (n11 - n01) * u;
		return nx0 + (nx1 - nx0) * v;
	}

	private float noise3D(double x, double y, double z, long salt) {
		int xi = floorInt(x);
		int yi = floorInt(y);
		int zi = floorInt(z);
		float xf = (float) (x - xi);
		float yf = (float) (y - yi);
		float zf = (float) (z - zi);
		float u = xf * xf * (3.0F - 2.0F * xf);
		float v = yf * yf * (3.0F - 2.0F * yf);
		float w = zf * zf * (3.0F - 2.0F * zf);

		float n000 = hash3(xi,     yi,     zi,     salt);
		float n100 = hash3(xi + 1, yi,     zi,     salt);
		float n010 = hash3(xi,     yi + 1, zi,     salt);
		float n110 = hash3(xi + 1, yi + 1, zi,     salt);
		float n001 = hash3(xi,     yi,     zi + 1, salt);
		float n101 = hash3(xi + 1, yi,     zi + 1, salt);
		float n011 = hash3(xi,     yi + 1, zi + 1, salt);
		float n111 = hash3(xi + 1, yi + 1, zi + 1, salt);

		float x00 = n000 + (n100 - n000) * u;
		float x10 = n010 + (n110 - n010) * u;
		float x01 = n001 + (n101 - n001) * u;
		float x11 = n011 + (n111 - n011) * u;

		float y0 = x00 + (x10 - x00) * v;
		float y1 = x01 + (x11 - x01) * v;
		return y0 + (y1 - y0) * w;
	}

	private static int floorInt(double v) {
		int i = (int) v;
		return v < i ? i - 1 : i;
	}

	private static int gridIndex(int gx, int gy, int gz) {
		return (gx * GRID_XZ + gz) * GRID_Y + gy;
	}

	private void sampleCoarseGrids(int baseX, int baseZ) {
		for(int gx = 0; gx < GRID_XZ; gx++) {
			double wx = baseX + (gx << 2);
			for(int gz = 0; gz < GRID_XZ; gz++) {
				double wz = baseZ + (gz << 2);
				for(int gy = 0; gy < GRID_Y; gy++) {
					int wy = gy << 2;
					float warp = noise3D(wx * 0.105D, wy * 0.125D, wz * 0.105D, 0x2291L);
					float ore  = noise3D(wx * 0.110D, wy * 0.110D, wz * 0.110D, 0x77C3L);
					int idx = gridIndex(gx, gy, gz);
					coarseWarp[idx] = warp;
					coarseOre[idx]  = ore;
				}
			}
		}
	}

	private static float trilinear(float[] grid, int gx, int gy, int gz, float fx, float fy, float fz) {
		int i000 = gridIndex(gx,     gy,     gz);
		int i100 = gridIndex(gx + 1, gy,     gz);
		int i001 = gridIndex(gx,     gy,     gz + 1);
		int i101 = gridIndex(gx + 1, gy,     gz + 1);

		float c000 = grid[i000],     c010 = grid[i000 + 1];
		float c100 = grid[i100],     c110 = grid[i100 + 1];
		float c001 = grid[i001],     c011 = grid[i001 + 1];
		float c101 = grid[i101],     c111 = grid[i101 + 1];

		float x00 = c000 + (c100 - c000) * fx;
		float x10 = c010 + (c110 - c010) * fx;
		float x01 = c001 + (c101 - c001) * fx;
		float x11 = c011 + (c111 - c011) * fx;

		float y0 = x00 + (x10 - x00) * fy;
		float y1 = x01 + (x11 - x01) * fy;
		return y0 + (y1 - y0) * fz;
	}

	private int resolveBlendedLayer(int wx, int y, int wz, int bndL1L2, int bndL2L3, int bndL3L4, float oreVal) {
		if(y >= bndL1L2 + LAYER_BLEND_HALF) return 1;
		if(y > bndL1L2 - LAYER_BLEND_HALF) {
			float t = (y - (bndL1L2 - LAYER_BLEND_HALF)) / (float) (LAYER_BLEND_HALF * 2);
			float smooth = t * t * (3.0F - 2.0F * t);
			float jitter = (oreVal - 0.5F) * 0.36F + (hash3(wx, y, wz, 0x5A12L) - 0.5F) * 0.64F;
			return (smooth + jitter >= 0.5F) ? 1 : 2;
		}
		if(y >= bndL2L3 + LAYER_BLEND_HALF) return 2;
		if(y > bndL2L3 - LAYER_BLEND_HALF) {
			float t = (y - (bndL2L3 - LAYER_BLEND_HALF)) / (float) (LAYER_BLEND_HALF * 2);
			float smooth = t * t * (3.0F - 2.0F * t);
			float jitter = (oreVal - 0.5F) * 0.36F + (hash3(wx, y, wz, 0x5A23L) - 0.5F) * 0.64F;
			return (smooth + jitter >= 0.5F) ? 2 : 3;
		}
		if(y >= bndL3L4 + LAYER_BLEND_HALF) return 3;
		if(y > bndL3L4 - LAYER_BLEND_HALF) {
			float t = (y - (bndL3L4 - LAYER_BLEND_HALF)) / (float) (LAYER_BLEND_HALF * 2);
			float smooth = t * t * (3.0F - 2.0F * t);
			float jitter = (oreVal - 0.5F) * 0.36F + (hash3(wx, y, wz, 0x5A34L) - 0.5F) * 0.64F;
			return (smooth + jitter >= 0.5F) ? 3 : 4;
		}
		return 4;
	}

	/**
	 * 3D 邻域泊松互斥判定：保证任意 3×3×3 相邻子区块中最多只激活 1 个空腔中心，彻底杜绝两腔重叠与黑烟囱悬空。
	 */
	private boolean isIsolatedCavityCell(int cx, int cy, int cz) {
		// L4 (cy <= 2) 已改造为连续「液态铁镍外核海 + 悬浮结晶岩岛」，不再与零散空腔冲突
		if(cy < 3 || cy > 14) return false;
		// 为原点 L1 落日七号母舰（含加长大型盾构钻头）预留完整实心嵌岩区，防止野生空腔切破钻头岩壁
		if(cx >= -2 && cx <= 3 && cz >= -1 && cz <= 1 && cy >= 11 && cy <= 14) return false;
		if(hash3(cx, cy, cz, 0xD001L) >= CAVITY_RAW_PROB) return false;
		float myPrio = hash3(cx, cy, cz, 0xD099L);
		for(int ox = -1; ox <= 1; ox++) {
			for(int oz = -1; oz <= 1; oz++) {
				for(int oy = -1; oy <= 1; oy++) {
					if(ox == 0 && oy == 0 && oz == 0) continue;
					int nx = cx + ox, ny = cy + oy, nz = cz + oz;
					if(ny < 3 || ny > 14) continue;
					if(hash3(nx, ny, nz, 0xD001L) < CAVITY_RAW_PROB) {
						float nPrio = hash3(nx, ny, nz, 0xD099L);
						if(nPrio > myPrio) return false;
						if(nPrio == myPrio && (nx < cx || (nx == cx && (ny < cy || (ny == cy && nz < cz))))) {
							return false;
						}
					}
				}
			}
		}
		return true;
	}

	// =========================================================================
	// 主区块生成入口
	// =========================================================================

	@Override
	public Chunk provideChunk(int chunkX, int chunkZ) {
		Block[] blocks = new Block[65536];
		byte[] metas = new byte[65536];

		int baseX = chunkX << 4;
		int baseZ = chunkZ << 4;

		sampleCoarseGrids(baseX, baseZ);

		Block ceilBedrock   = CoreboundBlocks.ceiling_bedrock != null ? CoreboundBlocks.ceiling_bedrock : Blocks.bedrock;
		Block coreBedrock   = CoreboundBlocks.core_bedrock != null ? CoreboundBlocks.core_bedrock : Blocks.bedrock;
		Block vesicularRock = CoreboundBlocks.vesicular_rock != null ? CoreboundBlocks.vesicular_rock : Blocks.stone;
		Block sublimateRock = CoreboundBlocks.sublimate_rock != null ? CoreboundBlocks.sublimate_rock : vesicularRock;
		Block evaporite     = CoreboundBlocks.evaporite_rock != null ? CoreboundBlocks.evaporite_rock : vesicularRock;
		Block ringRock      = CoreboundBlocks.ringwoodite_rock != null ? CoreboundBlocks.ringwoodite_rock : Blocks.stone;
		Block ringCrystal   = CoreboundBlocks.ringwoodite_crystal != null ? CoreboundBlocks.ringwoodite_crystal : ringRock;
		Block silicateSlag  = CoreboundBlocks.silicate_slag != null ? CoreboundBlocks.silicate_slag : ringRock;
		Block gasRock       = CoreboundBlocks.gas_cavity_rock != null ? CoreboundBlocks.gas_cavity_rock : ringRock;
		Block shale         = CoreboundBlocks.graphite_shale != null ? CoreboundBlocks.graphite_shale : Blocks.stone;
		Block heavyVein     = CoreboundBlocks.heavy_metal_vein != null ? CoreboundBlocks.heavy_metal_vein : shale;
		Block pitchVein     = CoreboundBlocks.pitchblende_vein != null ? CoreboundBlocks.pitchblende_vein : shale;
		Block mantleBasalt  = CoreboundBlocks.mantle_basalt != null ? CoreboundBlocks.mantle_basalt : Blocks.stone;
		Block stressObs     = CoreboundBlocks.stress_obsidian != null ? CoreboundBlocks.stress_obsidian : mantleBasalt;
		Block volcCrystal   = CoreboundBlocks.volcanic_crystal_ore != null ? CoreboundBlocks.volcanic_crystal_ore : mantleBasalt;

		Block subCluster    = CoreboundBlocks.sublimate_cluster;
		Block ringSpire     = CoreboundBlocks.ringwoodite_spire;
		Block shaleSpike    = CoreboundBlocks.shale_spike;
		Block emberSpire    = CoreboundBlocks.ember_spire;

		// 1) 100% 致密实心四层地心岩体 + 水平地质亚区 + 3D 倾斜沉积/变质岩带 + 贯穿侵入岩墙
		for(int lx = 0; lx < 16; lx++) {
			int wx = baseX + lx;
			int gx = lx >> 2;
			float fx = (lx & 3) * 0.25F;

			for(int lz = 0; lz < 16; lz++) {
				int wz = baseZ + lz;
				int gz = lz >> 2;
				float fz = (lz & 3) * 0.25F;
				int colOffset = (lx << 12) | (lz << 8);

				int u12 = (int) Math.round((noise2D(wx * 0.022D, wz * 0.022D, 0x5112L) - 0.5F) * 10.0F);
				int u23 = (int) Math.round((noise2D(wx * 0.022D, wz * 0.022D, 0x5223L) - 0.5F) * 10.0F);
				int u34 = (int) Math.round((noise2D(wx * 0.022D, wz * 0.022D, 0x5334L) - 0.5F) * 10.0F);
				int bndL1L2 = 175 + u12;
				int bndL2L3 = 110 + u23;
				int bndL3L4 = 48  + u34;

				// 预采样本列四层各自独立的水平地质亚区、倾斜岩层褶皱相位、贯穿岩墙基底
				float zone1 = sampleMacroZone(wx, wz, 1);
				float zone2 = sampleMacroZone(wx, wz, 2);
				float zone3 = sampleMacroZone(wx, wz, 3);
				float zone4 = sampleMacroZone(wx, wz, 4);
				float strataPhase = (noise2D(wx * 0.032D, wz * 0.032D, 0x6C01L) - 0.5F) * 14.0F + wx * 0.11F + wz * 0.08F;
				float dikeBase = noise2D(wx * 0.019D, wz * 0.019D, 0x6B01L) - 0.50F;

				float roughTop = hash2(wx, wz, 0x9001L);
				float roughBot = hash2(wx, wz, 0x9002L);
				int ceilSolidY = roughTop < 0.35F ? 250 : 251;
				int floorSolidY = roughBot < 0.35F ? 5 : 4;

				for(int y = 0; y < 256; y++) {
					int idx = colOffset | y;

					if(y >= ceilSolidY) {
						blocks[idx] = ceilBedrock;
						continue;
					}
					if(y <= floorSolidY) {
						blocks[idx] = coreBedrock;
						continue;
					}

					int gy = y >> 2;
					float fy = (y & 3) * 0.25F;
					float oreVal = trilinear(coarseOre, gx, gy, gz, fx, fy, fz);

					int layer = resolveBlendedLayer(wx, y, wz, bndL1L2, bndL2L3, bndL3L4, oreVal);
					float jitter = hash3(wx, y, wz, 0x7E01L) - 0.5F;
					float oreFeather = oreVal + jitter * 0.14F;
					// 3D 倾斜层理波（让整片岩层拥有自然起伏的异质条带，而非单色平板）
					float band = (float) Math.sin((y + strataPhase + (oreVal - 0.5F) * 9.0F) * 0.34F);
					// 2~3 格宽斜切侵入岩墙（横挖隧道时会自然撞见完全不同的矿/岩侵入带）
					boolean isDike = Math.abs(dikeBase + (y - 128) * 0.00055F) < 0.017F;
					float zFeather = (oreVal - 0.5F) * 0.08F + jitter * 0.06F;

					if(layer == 1) {
						int sub = classifySubZone(zone1 + zFeather);
						if(isDike) {
							blocks[idx] = (oreFeather > 0.68F && sub == 2) ? silicateSlag
									: ((sub == 0) ? evaporite : sublimateRock);
						} else if(sub == 0) {
							// 盐霜喀斯特带：灰白蒸发盐霜岩主导 + 倾斜气孔岩夹层
							if(oreFeather < 0.20F) {
								blocks[idx] = sublimateRock;
							} else if(band < -0.28F) {
								blocks[idx] = vesicularRock;
							} else {
								blocks[idx] = evaporite;
							}
						} else if(sub == 2) {
							// 热蚀硫盐裂隙带：暖褐热蚀凝华岩主导 + 深层热熔渣细脉 + 气孔岩条带
							if(oreFeather > 0.86F && band < -0.35F) {
								blocks[idx] = silicateSlag;
							} else if(band > 0.24F) {
								blocks[idx] = vesicularRock;
							} else if(oreFeather > 0.83F) {
								blocks[idx] = evaporite;
							} else {
								blocks[idx] = sublimateRock;
							}
						} else {
							// 气孔断层荒原：高压气孔岩基底 + 倾斜盐霜/凝华薄层
							if(oreFeather > 0.77F || (band > 0.74F && oreFeather > 0.48F)) {
								blocks[idx] = evaporite;
							} else if(oreFeather < 0.22F || (band < -0.76F && oreFeather < 0.54F)) {
								blocks[idx] = sublimateRock;
							} else {
								blocks[idx] = vesicularRock;
							}
						}
					} else if(layer == 2) {
						int sub = classifySubZone(zone2 + zFeather);
						if(isDike) {
							blocks[idx] = (oreFeather > 0.52F) ? ringCrystal : silicateSlag;
						} else if(sub == 0) {
							// 高压瓦斯蜂窝带：高压瓦斯蚀岩主导 + 暗黑石墨页岩侵入夹层
							if(oreFeather > 0.81F) {
								blocks[idx] = ringCrystal;
							} else if(band < -0.68F && y < bndL1L2 - 12) {
								blocks[idx] = shale;
							} else if(band > 0.18F) {
								blocks[idx] = ringRock;
							} else {
								blocks[idx] = gasRock;
							}
						} else if(sub == 2) {
							// 超临界熔渣原：炽热硅盐熔渣与林伍德母岩层层交错，富含晶带
							if(oreFeather > 0.76F) {
								blocks[idx] = ringCrystal;
							} else if(band < 0.08F) {
								blocks[idx] = silicateSlag;
							} else {
								blocks[idx] = ringRock;
							}
						} else {
							// 林伍德晶海带：暗蓝林伍德母岩 + 波浪状发光林伍德晶带 + 瓦斯岩囊
							if(oreFeather > 0.79F || (band > 0.70F && oreFeather > 0.56F)) {
								blocks[idx] = ringCrystal;
							} else if(oreFeather < 0.20F && y > bndL2L3 + 10) {
								blocks[idx] = gasRock;
							} else if(band < -0.78F) {
								blocks[idx] = silicateSlag;
							} else {
								blocks[idx] = ringRock;
							}
						}
					} else if(layer == 3) {
						int sub = classifySubZone(zone3 + zFeather);
						if(isDike) {
							blocks[idx] = (sub == 0 && oreFeather < 0.45F) ? stressObs
									: ((oreFeather > 0.50F) ? heavyVein : mantleBasalt);
						} else if(sub == 0) {
							// 核素裂隙带：石墨页岩夹大团幽绿沥青铀钍脉与少量应力黑曜石剪切带
							if(oreFeather < 0.26F || (band > 0.62F && oreFeather < 0.46F)) {
								blocks[idx] = pitchVein;
							} else if(oreFeather > 0.84F) {
								blocks[idx] = heavyVein;
							} else if(band < -0.80F && y < bndL2L3 - 14) {
								blocks[idx] = mantleBasalt;
							} else {
								blocks[idx] = shale;
							}
						} else if(sub == 2) {
							// 重晶富矿脉带：重晶脉岩与侵入玄武岩交织褶皱
							if(oreFeather > 0.68F || (band > 0.32F && oreFeather > 0.48F)) {
								blocks[idx] = heavyVein;
							} else if(band < -0.58F) {
								blocks[idx] = mantleBasalt;
							} else if(oreFeather < 0.14F) {
								blocks[idx] = pitchVein;
							} else {
								blocks[idx] = shale;
							}
						} else {
							// 石墨断层峡谷：深黑石墨页岩 + 倾斜玄武岩/重晶薄层
							if(oreFeather > 0.77F) {
								blocks[idx] = heavyVein;
							} else if(oreFeather < 0.16F && y < bndL2L3 - 10) {
								blocks[idx] = pitchVein;
							} else if(band < -0.74F) {
								blocks[idx] = mantleBasalt;
							} else {
								blocks[idx] = shale;
							}
						}
					} else {
						int sub = classifySubZone(zone4 + zFeather);
						if(isDike) {
							blocks[idx] = (oreFeather > 0.55F) ? volcCrystal : stressObs;
						} else if(sub == 0) {
							// 应力黑曜石裂谷：紫黑应力黑曜石折带与玄武岩交替
							if(oreFeather > 0.82F) {
								blocks[idx] = volcCrystal;
							} else if(band < -0.18F || oreFeather < 0.30F) {
								blocks[idx] = stressObs;
							} else {
								blocks[idx] = mantleBasalt;
							}
						} else if(sub == 2) {
							// 火山凝晶炽域：大面积发光火山凝晶脉与炽热熔渣壳交织
							if(oreFeather > 0.71F || (band > 0.35F && oreFeather > 0.50F)) {
								blocks[idx] = volcCrystal;
							} else if(band < -0.62F) {
								blocks[idx] = silicateSlag;
							} else {
								blocks[idx] = mantleBasalt;
							}
						} else {
							// 玄武熔岩渊：地幔玄武岩 + 火山凝晶矿带 + 熔渣壳
							if(oreFeather > 0.79F || (band > 0.74F && oreFeather > 0.56F)) {
								blocks[idx] = volcCrystal;
							} else if(oreFeather < 0.16F) {
								blocks[idx] = silicateSlag;
							} else {
								blocks[idx] = mantleBasalt;
							}
						}
					}
				}
			}
		}

		// 2) 两阶段稀疏多态空腔生成（含奈卡巨晶洞/六角石柱厅/黑烟囱群盆地/叠瓦断层/岩爆塌方穹窿）：
		//    Pass A 收集并雕刻所有泊松互斥孤立空腔；
		//    Pass B 在全部雕刻完毕后，于真实实心底板/顶板上构筑专属 3D 地质地标（零悬空、零冲突）
		List<CavitySpec> cavities = collectActiveCavities(chunkX, chunkZ, baseX, baseZ);
		for(int i = 0; i < cavities.size(); i++) {
			carveSingleCavity(blocks, cavities.get(i), baseX, baseZ, ceilBedrock, coreBedrock);
		}
		for(int i = 0; i < cavities.size(); i++) {
			sculptCavity3DLandmarks(blocks, cavities.get(i), baseX, baseZ, ceilBedrock, coreBedrock);
		}

		// 2b) 方案 B：L4 液态铁镍外核海（Y=6..46，静止高温液态海面 + 悬浮/扎根结晶岩岛 + 玄武柱状节理礁 + 倒悬地幔根）
		carveOuterCoreLiquidSea(blocks, baseX, baseZ, ceilBedrock, coreBedrock);

		// 2c) 跨区块连续「地下熔岩管长廊」（L1/L2/L3，44~72 格弯曲半圆长隧道，无缝跨越区块边界）
		carveUndergroundLavaTubes(blocks, baseX, baseZ, ceilBedrock, coreBedrock);

		// 3) L4 虚空应力晶洞（沉没于液态铁镍海中的应力黑曜石球壳 + 内部稳定X晶体簇）
		generateL4VoidStressGeodes(blocks, baseX, baseZ);

		// 4) 空腔壁面矿带富集 + 克制低密度差异化微地貌点缀（绝不铺满蓝草坪）
		for(int lx = 0; lx < 16; lx++) {
			int wx = baseX + lx;
			for(int lz = 0; lz < 16; lz++) {
				int wz = baseZ + lz;
				int colOffset = (lx << 12) | (lz << 8);
				for(int y = 6; y < 248; y++) {
					int idx = colOffset | y;
					Block b = blocks[idx];

					if(b != null) {
						// L1 顶板暴露面富集热蚀凝华岩
						if(b == vesicularRock && blocks[idx - 1] == null) {
							if(hash3(wx, y, wz, 0xA101L) < 0.26F) {
								blocks[idx] = sublimateRock;
							}
						}
						// L2 沿水平矿带集中富集发光含水林伍德石（营造明暗反差，不均匀涂墙）
						else if(b == ringRock && (blocks[idx - 1] == null || blocks[idx + 1] == null)) {
							boolean onBand = ((y & 7) == 2 || (y & 7) == 3);
							if(onBand && hash3(wx, y, wz, 0xA202L) < 0.22F) {
								blocks[idx] = ringCrystal;
							}
						}
						// L4 底板熔岩下嵌入地核裂隙
						else if(y == 5 && b == coreBedrock && blocks[idx + 1] == Blocks.lava) {
							if(ModBlocks.core_fissure != null && hash2(wx, wz, 0xA404L) < 0.008F) {
								blocks[idx] = ModBlocks.core_fissure;
							}
						}
						continue;
					}

					// b == null：空腔内空气，克制稀疏点缀四层完全不同剪影的微地貌
					Block below = blocks[idx - 1];
					Block above = blocks[idx + 1];
					boolean solidBelow = isSolidDecorHost(below);
					boolean solidAbove = isSolidDecorHost(above);
					if(!solidBelow && !solidAbove) continue;

					float rDecor = hash3(wx, y, wz, 0xE501L);
					if(y >= 175) {
						// L1：顶板偶挂灰白细垂锥(3.5%)，地面零星贴地干碎岩屑(2.5%)
						if(subCluster != null) {
							if(solidAbove && rDecor < 0.035F) {
								blocks[idx] = subCluster;
								metas[idx] = 1;
							} else if(solidBelow && rDecor > 0.975F) {
								blocks[idx] = subCluster;
								metas[idx] = 0;
							}
						}
					} else if(y >= 110) {
						// L2：幽蓝斜晶刺严格降密至 ~3%，优先聚簇生长在含水林伍德石或炽热熔渣附近，保留深沉阴影
						if(ringSpire != null) {
							boolean mineralAnchor = (below == ringCrystal || above == ringCrystal || below == CoreboundBlocks.silicate_slag);
							float chance = mineralAnchor ? 0.12F : 0.018F;
							if(rDecor < chance) {
								blocks[idx] = ringSpire;
								metas[idx] = (byte) (solidAbove && (!solidBelow || hash3(wx, y, wz, 0xE502L) < 0.45F) ? 1 : 0);
							}
						}
					} else if(y >= 48) {
						// L3：零星斜裂石墨岩板断片(3%)
						if(shaleSpike != null && rDecor < 0.030F) {
							blocks[idx] = shaleSpike;
							metas[idx] = (byte) (solidAbove && (!solidBelow || hash3(wx, y, wz, 0xE502L) < 0.35F) ? 1 : 0);
						}
					} else {
						// L4：熔岩边低矮裂纹熔渣泡(3.5%)与顶板垂瘤(2%)
						if(emberSpire != null) {
							if(solidBelow && rDecor < 0.035F) {
								blocks[idx] = emberSpire;
								metas[idx] = 0;
							} else if(solidAbove && rDecor > 0.980F) {
								blocks[idx] = emberSpire;
								metas[idx] = 1;
							}
						}
					}
				}
			}
		}

		Chunk chunk = new Chunk(worldObj, blocks, metas, chunkX, chunkZ);
		byte[] biomeArray = chunk.getBiomeArray();
		byte desertId = (byte) BiomeGenBase.desert.biomeID;
		for(int i = 0; i < biomeArray.length; i++) {
			biomeArray[i] = desertId;
		}
		chunk.generateSkylightMap();
		return chunk;
	}

	private static boolean isSolidDecorHost(Block b) {
		if(b == null || b == Blocks.lava || b == Blocks.flowing_lava) return false;
		if(b instanceof CoreboundBlocks.BlockCoreboundSpike) return false;
		if(b == CoreboundBlocks.supercritical_vent || b == ModBlocks.xen_crystal_cluster) return false;
		return true;
	}

	private List<CavitySpec> collectActiveCavities(int chunkX, int chunkZ, int baseX, int baseZ) {
		List<CavitySpec> list = new ArrayList<CavitySpec>(8);
		for(int cx = chunkX - 1; cx <= chunkX + 1; cx++) {
			for(int cz = chunkZ - 1; cz <= chunkZ + 1; cz++) {
				for(int cy = 3; cy <= 14; cy++) {
					if(!isIsolatedCavityCell(cx, cy, cz)) continue;

					float px = cx * 16.0F + 4.0F + hash3(cx, cy, cz, 0xD002L) * 8.0F;
					float py = cy * 16.0F + 4.0F + hash3(cx, cy, cz, 0xD003L) * 8.0F;
					float pz = cz * 16.0F + 4.0F + hash3(cx, cy, cz, 0xD004L) * 8.0F;
					if(py < 54.0F) py = 54.0F;
					if(py > 239.0F) py = 239.0F;

					int layer = CoreboundMode.getLayerAtY(Math.round(py));
					int subZone = classifySubZone(sampleMacroZone(px, pz, layer));
					float sRoll = hash3(cx, cy, cz, 0xD008L);
					int shape;
					if(layer == 1) {
						if(subZone == 0) {
							shape = sRoll < 0.30F ? SHAPE_MEGACRYSTAL
									: (sRoll < 0.56F ? SHAPE_SPIKY
											: (sRoll < 0.78F ? SHAPE_ROCKBURST : SHAPE_POCKET));
						} else if(subZone == 2) {
							shape = sRoll < 0.32F ? SHAPE_THRUST_FAULT
									: (sRoll < 0.58F ? SHAPE_CANYON
											: (sRoll < 0.80F ? SHAPE_ROCKBURST : SHAPE_FAULT));
						} else {
							shape = sRoll < 0.22F ? SHAPE_ROCKBURST
									: (sRoll < 0.42F ? SHAPE_THRUST_FAULT
											: (sRoll < 0.60F ? SHAPE_MEGACRYSTAL
													: (sRoll < 0.80F ? SHAPE_FAULT : SHAPE_POCKET)));
						}
					} else if(layer == 2) {
						if(subZone == 0) {
							shape = sRoll < 0.34F ? SHAPE_POCKET
									: (sRoll < 0.60F ? SHAPE_ROCKBURST
											: (sRoll < 0.82F ? SHAPE_VENT_BASIN : SHAPE_FAULT));
						} else if(subZone == 2) {
							shape = sRoll < 0.42F ? SHAPE_VENT_BASIN
									: (sRoll < 0.68F ? SHAPE_SPIKY
											: (sRoll < 0.86F ? SHAPE_CANYON : SHAPE_MEGACRYSTAL));
						} else {
							shape = sRoll < 0.34F ? SHAPE_MEGACRYSTAL
									: (sRoll < 0.62F ? SHAPE_VENT_BASIN
											: (sRoll < 0.82F ? SHAPE_SPIKY : SHAPE_POCKET));
						}
					} else {
						// L3 液固界带：柱状节理石柱厅 / 叠瓦逆冲断层 / 构造峡谷 / 断层裂隙
						if(subZone == 0) {
							shape = sRoll < 0.34F ? SHAPE_COLUMNS
									: (sRoll < 0.64F ? SHAPE_THRUST_FAULT
											: (sRoll < 0.86F ? SHAPE_FAULT : SHAPE_CANYON));
						} else if(subZone == 2) {
							shape = sRoll < 0.36F ? SHAPE_THRUST_FAULT
									: (sRoll < 0.66F ? SHAPE_COLUMNS
											: (sRoll < 0.88F ? SHAPE_CANYON : SHAPE_SPIKY));
						} else {
							shape = sRoll < 0.32F ? SHAPE_COLUMNS
									: (sRoll < 0.58F ? SHAPE_CANYON
											: (sRoll < 0.82F ? SHAPE_THRUST_FAULT : SHAPE_FAULT));
						}
					}

					CavitySpec spec = new CavitySpec();
					spec.cx = cx; spec.cy = cy; spec.cz = cz;
					spec.shape = shape;
					spec.layer = layer;
					spec.subZone = subZone;
					spec.px = px; spec.py = py; spec.pz = pz;

					float angle = hash3(cx, cy, cz, 0xD009L) * 3.1415927F;
					spec.cosA = (float) Math.cos(angle);
					spec.sinA = (float) Math.sin(angle);
					spec.faultTilt = 0.52F + hash3(cx, cy, cz, 0xD00CL) * 0.48F;
					spec.faultHalfThick = 2.2F + hash3(cx, cy, cz, 0xD00DL) * 1.1F;
					spec.spikeArms = 5 + (int) (hash3(cx, cy, cz, 0xD00EL) * 3.0F);
					spec.spikePhase = hash3(cx, cy, cz, 0xD00FL) * 6.283185F;

					if(shape == SHAPE_FAULT || shape == SHAPE_THRUST_FAULT) {
						spec.rx = 11.6F + hash3(cx, cy, cz, 0xD005L) * 2.2F;
						spec.ry = 7.6F + hash3(cx, cy, cz, 0xD006L) * 2.8F;
						spec.rz = 10.6F + hash3(cx, cy, cz, 0xD007L) * 2.0F;
					} else if(shape == SHAPE_CANYON) {
						spec.rx = 11.5F + hash3(cx, cy, cz, 0xD005L) * 1.8F;
						spec.ry = 7.2F + hash3(cx, cy, cz, 0xD006L) * 3.5F;
						spec.rz = 2.8F + hash3(cx, cy, cz, 0xD007L) * 1.4F;
					} else if(shape == SHAPE_MEGACRYSTAL || shape == SHAPE_COLUMNS) {
						spec.rx = 11.5F + hash3(cx, cy, cz, 0xD005L) * 2.8F;
						spec.ry = 6.8F + hash3(cx, cy, cz, 0xD006L) * 2.4F;
						spec.rz = 11.5F + hash3(cx, cy, cz, 0xD007L) * 2.8F;
					} else if(shape == SHAPE_VENT_BASIN) {
						spec.rx = 12.2F + hash3(cx, cy, cz, 0xD005L) * 3.0F;
						spec.ry = 5.4F + hash3(cx, cy, cz, 0xD006L) * 1.8F;
						spec.rz = 12.2F + hash3(cx, cy, cz, 0xD007L) * 3.0F;
					} else if(shape == SHAPE_ROCKBURST) {
						spec.rx = 10.6F + hash3(cx, cy, cz, 0xD005L) * 2.4F;
						spec.ry = 7.8F + hash3(cx, cy, cz, 0xD006L) * 2.4F;
						spec.rz = 10.6F + hash3(cx, cy, cz, 0xD007L) * 2.4F;
					} else if(shape == SHAPE_SPIKY) {
						spec.rx = 10.5F + hash3(cx, cy, cz, 0xD005L) * 2.5F;
						spec.ry = 6.0F + hash3(cx, cy, cz, 0xD006L) * 2.4F;
						spec.rz = 10.5F + hash3(cx, cy, cz, 0xD007L) * 2.5F;
					} else {
						spec.rx = 9.5F + hash3(cx, cy, cz, 0xD005L) * 3.2F;
						spec.ry = 4.8F + hash3(cx, cy, cz, 0xD006L) * 2.2F;
						spec.rz = 9.5F + hash3(cx, cy, cz, 0xD007L) * 3.2F;
					}

					float boundXZ = Math.max(spec.rx, spec.rz);
					int reachXZ = (int) Math.ceil(boundXZ * 1.15F);
					int reachY  = (int) Math.ceil(spec.ry * 1.18F);

					spec.x0 = Math.max(baseX, floorInt(px) - reachXZ);
					spec.x1 = Math.min(baseX + 15, floorInt(px) + reachXZ);
					spec.z0 = Math.max(baseZ, floorInt(pz) - reachXZ);
					spec.z1 = Math.min(baseZ + 15, floorInt(pz) + reachXZ);
					if(spec.x0 > spec.x1 || spec.z0 > spec.z1) continue;

					spec.y0 = Math.max(49, floorInt(py) - reachY);
					spec.y1 = Math.min(248, floorInt(py) + reachY);
					if(spec.y0 > spec.y1) continue;

					list.add(spec);
				}
			}
		}
		return list;
	}

	private void carveSingleCavity(Block[] blocks, CavitySpec s, int baseX, int baseZ,
			Block ceilBedrock, Block coreBedrock) {
		for(int wx = s.x0; wx <= s.x1; wx++) {
			int lx = wx - baseX;
			int gx = lx >> 2;
			float fx = (lx & 3) * 0.25F;
			float relX = wx - s.px;

			for(int wz = s.z0; wz <= s.z1; wz++) {
				int lz = wz - baseZ;
				int gz = lz >> 2;
				float fz = (lz & 3) * 0.25F;
				float relZ = wz - s.pz;

				float u = relX * s.cosA - relZ * s.sinA;
				float v = relX * s.sinA + relZ * s.cosA;

				float spikyRadScale = 1.0F;
				float rockFangFloor = 0.0F;
				float rockFangCeil  = 0.0F;
				if(s.shape == SHAPE_SPIKY) {
					float ang = (float) Math.atan2(relZ, relX);
					float star = (float) Math.cos(ang * s.spikeArms + s.spikePhase);
					spikyRadScale = 0.70F + 0.38F * Math.abs(star);
					float fangF = noise2D(wx * 0.34D, wz * 0.34D, 0xF101L);
					float fangC = noise2D(wx * 0.34D, wz * 0.34D, 0xF102L);
					if(fangF > 0.72F) rockFangFloor = (fangF - 0.72F) * 18.0F;
					if(fangC > 0.72F) rockFangCeil  = (fangC - 0.72F) * 18.0F;
				}

				int col = (lx << 12) | (lz << 8);
				for(int wy = s.y0; wy <= s.y1; wy++) {
					int idx = col | wy;
					Block cur = blocks[idx];
					if(cur == ceilBedrock || cur == coreBedrock) continue;

					float relY = wy - s.py;
					int gy = wy >> 2;
					float fy = (wy & 3) * 0.25F;
					float wNoise = trilinear(coarseWarp, gx, gy, gz, fx, fy, fz);
					float warp = (wNoise - 0.5F) * 0.56F;

					// L3 峡谷与断层加入水平页岩阶梯岩架，消除圆滑鸡蛋壁感
					float ledge = (s.layer == 3 && (s.shape == SHAPE_CANYON || s.shape == SHAPE_FAULT))
							? (float) Math.sin(wy * 0.90F) * 0.14F : 0.0F;

					boolean carve = false;
					if(s.shape == SHAPE_FAULT) {
						float planeDist = Math.abs(v - relY * s.faultTilt);
						float thick = s.faultHalfThick + warp * 1.4F + ledge * 1.8F;
						if(planeDist < thick) {
							float env = (u * u) / (s.rx * s.rx) + (relY * relY) / (s.ry * s.ry) + (v * v) / (s.rz * s.rz);
							carve = env < (0.95F + warp * 0.45F);
						}
					} else if(s.shape == SHAPE_THRUST_FAULT) {
						// 叠瓦逆冲断层阶梯：一侧形成锐利台阶断崖，另一侧形成悬挑陡壁
						float terraceShift = (u > 0.0F) ? (floorInt(u / 3.0F) * 1.55F) : (-1.6F + u * 0.18F);
						float shiftedY = relY - terraceShift;
						float env = (u * u) / (s.rx * s.rx) + (v * v) / (s.rz * s.rz * 0.65F) + (shiftedY * shiftedY) / (s.ry * s.ry * 0.58F);
						carve = env < (0.96F + warp * 0.44F);
					} else if(s.shape == SHAPE_ROCKBURST) {
						// 岩爆塌方穹窿：顶部倒漏斗尖锐撕裂、下部宽敞待填巨型塌方碎石山
						float domeNarrow = (relY > 0.0F) ? Math.max(0.32F, 1.0F - (relY / s.ry) * 0.62F) : 1.05F;
						float rxLocal = s.rx * domeNarrow;
						float rzLocal = s.rz * domeNarrow;
						float dist = (relX * relX) / (rxLocal * rxLocal) + (relZ * relZ) / (rzLocal * rzLocal) + (relY * relY) / (s.ry * s.ry);
						carve = dist < (1.0F + warp * 0.62F);
					} else if(s.shape == SHAPE_COLUMNS || s.shape == SHAPE_VENT_BASIN) {
						// 柱状节理石柱厅 / 热液黑烟囱群盆地：宽阔平顶平底大厅轮廓，便于柱阵与烟囱群落地
						float flatY = Math.abs(relY) / s.ry;
						float radial = (relX * relX) / (s.rx * s.rx) + (relZ * relZ) / (s.rz * s.rz);
						float dist = radial + flatY * flatY * flatY * flatY;
						carve = dist < (1.0F + warp * 0.42F);
					} else if(s.shape == SHAPE_CANYON) {
						float bend = (float) Math.sin(u * 0.26F + s.spikePhase) * 2.2F;
						float vn = (v - bend) / (s.rz * (1.0F - 0.20F * Math.abs(relY / s.ry) + ledge));
						float un = u / s.rx;
						float yn = relY / s.ry;
						float dist = vn * vn + un * un * 0.92F + yn * yn * 0.88F;
						carve = dist < (1.0F + warp * 0.52F);
					} else if(s.shape == SHAPE_SPIKY) {
						float sx = s.rx * spikyRadScale;
						float sz = s.rz * spikyRadScale;
						float dist = (relX * relX) / (sx * sx) + (relZ * relZ) / (sz * sz) + (relY * relY) / (s.ry * s.ry);
						if(dist < (1.0F + warp * 0.48F)) {
							float floorDist = relY + s.ry;
							float ceilDist  = s.ry - relY;
							if(floorDist > rockFangFloor && ceilDist > rockFangCeil) {
								carve = true;
							}
						}
					} else {
						float dist = (relX * relX) / (s.rx * s.rx) + (relZ * relZ) / (s.rz * s.rz) + (relY * relY) / (s.ry * s.ry);
						carve = dist < (1.0F + warp);
					}

					if(carve) {
						// L3 下缘（Y <= 58）逼近液态外核：腔底局部出现高温岩浆渗涌前兆池
						boolean l3PreludeLava = (s.layer == 3 && wy <= L3_MAGMA_PRELUDE_Y && relY < -s.ry * 0.48F);
						blocks[idx] = (wy <= L4_LAVA_LEVEL || l3PreludeLava) ? Blocks.lava : null;
					}
				}
			}
		}
	}

	/**
	 * Pass B：在全部空腔雕刻彻底完成后，基于真实实心地板/顶板构筑四层专属 3D 方块级地质奇观：
	 * <ul>
	 *   <li><b>L1</b>：坍塌碎石锥 + 顶天立地高压承重石柱；</li>
	 *   <li><b>L2</b>：唯一单座宽底收尖「超临界热液黑烟囱塔」（3×3 熔渣丘基座 → 十字裙座 → 1×1 喷口烟囱，绝不悬空）；</li>
	 *   <li><b>L3</b>：斜拉横跨裂谷的断裂岩梁/支撑石柱 + 峡谷底部裸露重晶/沥青矿带；</li>
	 *   <li><b>L4</b>：熔岩渊玄武岩孤岛柱 + 顶板裂隙垂落的 1 格宽炽热熔岩帘（垂直橙红光柱）。</li>
	 * </ul>
	 */
	private void sculptCavity3DLandmarks(Block[] blocks, CavitySpec s, int baseX, int baseZ,
			Block ceilBedrock, Block coreBedrock) {
		int centerX = Math.round(s.px);
		int centerZ = Math.round(s.pz);

		// ---- 5 种专属新奇观地标优先塑形 ----
		if(s.shape == SHAPE_MEGACRYSTAL) {
			sculptMegacrystalBeams(blocks, s, baseX, baseZ, ceilBedrock, coreBedrock);
			return;
		}
		if(s.shape == SHAPE_COLUMNS) {
			sculptBasaltColumnVault(blocks, s, baseX, baseZ, ceilBedrock, coreBedrock);
			return;
		}
		if(s.shape == SHAPE_VENT_BASIN) {
			sculptVentFieldBasin(blocks, s, baseX, baseZ, ceilBedrock, coreBedrock);
			return;
		}
		if(s.shape == SHAPE_ROCKBURST) {
			sculptRockburstCollapseMound(blocks, s, baseX, baseZ, ceilBedrock, coreBedrock);
			return;
		}
		if(s.shape == SHAPE_THRUST_FAULT) {
			sculptThrustFaultOffsetVeins(blocks, s, baseX, baseZ, ceilBedrock, coreBedrock);
			return;
		}

		if(s.layer == 1) {
			// L1：按水平亚区差异化塑形（盐霜喀斯特=苍白盐柱与碎盐丘 / 热蚀裂隙=焦褐凝华与熔渣热脊 / 气孔荒原=承压石柱与碎石堆）
			Block host = (s.subZone == 0 && CoreboundBlocks.evaporite_rock != null) ? CoreboundBlocks.evaporite_rock
					: ((s.subZone == 2 && CoreboundBlocks.sublimate_rock != null) ? CoreboundBlocks.sublimate_rock
							: (CoreboundBlocks.vesicular_rock != null ? CoreboundBlocks.vesicular_rock : Blocks.stone));
			Block accent = (s.subZone == 2 && CoreboundBlocks.silicate_slag != null) ? CoreboundBlocks.silicate_slag
					: (CoreboundBlocks.evaporite_rock != null ? CoreboundBlocks.evaporite_rock : host);
			int pilX = centerX + (hash3(s.cx, s.cy, s.cz, 0xE101L) < 0.5F ? 3 : -3);
			int pilZ = centerZ + (hash3(s.cx, s.cy, s.cz, 0xE102L) < 0.5F ? 2 : -2);

			for(int wx = s.x0; wx <= s.x1; wx++) {
				for(int wz = s.z0; wz <= s.z1; wz++) {
					int col = ((wx - baseX) << 12) | ((wz - baseZ) << 8);
					int floorY = findCavityFloorInRange(blocks, col, s.y0, s.y1);
					if(floorY < 0) continue;
					int ceilY = findCavityCeilingAbove(blocks, col, floorY + 1, s.y1);
					int headroom = ceilY - floorY - 1;
					if(headroom < 3) continue;

					// 承压自然石柱（宽底收窄顶天立地）
					int pd2 = (wx - pilX) * (wx - pilX) + (wz - pilZ) * (wz - pilZ);
					if(pd2 == 0) {
						for(int y = floorY + 1; y < ceilY; y++) {
							blocks[col | y] = (hash3(wx, y, wz, 0xE105L) < 0.24F) ? accent : host;
						}
					} else if(pd2 == 1) {
						blocks[col | (floorY + 1)] = host;
						if(ceilY - 1 > floorY + 2) blocks[col | (ceilY - 1)] = host;
					} else {
						// 坍塌碎岩锥 / 盐霜丘 / 热蚀脊（半径 3 的阶梯碎石堆）
						int cd2 = (wx - centerX) * (wx - centerX) + (wz - centerZ) * (wz - centerZ);
						if(cd2 <= 9) {
							int moundH = Math.max(0, 3 - (int) Math.sqrt(cd2));
							moundH = Math.min(moundH, headroom - 2);
							for(int dy = 1; dy <= moundH; dy++) {
								blocks[col | (floorY + dy)] = (hash3(wx, floorY + dy, wz, 0xE106L) < 0.32F) ? accent : host;
							}
						}
					}
				}
			}
		} else if(s.layer == 2) {
			// L2：唯一单座宽底收尖黑烟囱塔 + 羽化炽热硅盐熔渣滩（熔渣原亚区规模更宏大；瓦斯带底板带瓦斯岩脊）
			Block vent = CoreboundBlocks.supercritical_vent;
			Block slag = CoreboundBlocks.silicate_slag != null ? CoreboundBlocks.silicate_slag : CoreboundBlocks.ringwoodite_rock;
			Block gas  = CoreboundBlocks.gas_cavity_rock != null ? CoreboundBlocks.gas_cavity_rock : slag;
			if(vent == null) return;
			int slagR = (s.subZone == 2 ? 5 : 4) + (int) (hash3(s.cx, s.cy, s.cz, 0xD00AL) * 2.5F);
			int wantH = (s.subZone == 2 ? 4 : 3) + (int) (hash3(s.cx, s.cy, s.cz, 0xD00BL) * 3.5F);

			for(int wx = s.x0; wx <= s.x1; wx++) {
				for(int wz = s.z0; wz <= s.z1; wz++) {
					int dx = wx - centerX;
					int dz = wz - centerZ;
					int d2 = dx * dx + dz * dz;
					if(d2 > slagR * slagR) continue;

					int col = ((wx - baseX) << 12) | ((wz - baseZ) << 8);
					int floorY = findCavityFloorInRange(blocks, col, s.y0, s.y1);
					if(floorY < 0 || blocks[col | floorY] == ceilBedrock || blocks[col | floorY] == coreBedrock) continue;
					int ceilY = findCavityCeilingAbove(blocks, col, floorY + 1, s.y1);
					int headroom = ceilY - floorY - 1;
					if(headroom < 2) continue;

					if(d2 == 0 && headroom >= 4) {
						int h = Math.min(wantH, headroom - 2);
						for(int dy = 0; dy <= h && (floorY + dy) < 173; dy++) {
							blocks[col | (floorY + dy)] = vent;
						}
					} else if(d2 == 1 && headroom >= 3) {
						blocks[col | floorY] = slag;
						blocks[col | (floorY + 1)] = vent;
						if(headroom >= 5 && hash2(wx, wz, 0xB211L) < (s.subZone == 2 ? 0.75F : 0.55F)) {
							blocks[col | (floorY + 2)] = slag;
						}
					} else {
						boolean outerRing = d2 > (slagR - 1) * (slagR - 1);
						if(!outerRing || hash2(wx, wz, 0xB209L) >= 0.42F) {
							blocks[col | floorY] = (s.subZone == 0 && outerRing) ? gas : slag;
						}
					}
				}
			}
		} else if(s.layer == 3) {
			// L3：峡谷/断层斜拉岩梁桥 + 谷底裂隙暴露重晶/沥青矿脉（核素亚区强化幽绿沥青铀钍暴露）
			Block shale = CoreboundBlocks.graphite_shale != null ? CoreboundBlocks.graphite_shale : Blocks.stone;
			Block heavy = CoreboundBlocks.heavy_metal_vein != null ? CoreboundBlocks.heavy_metal_vein : shale;
			Block pitch = CoreboundBlocks.pitchblende_vein != null ? CoreboundBlocks.pitchblende_vein : shale;
			int bridgeY = Math.round(s.py);
			float heavyChance = (s.subZone == 2) ? 0.28F : 0.14F;
			float pitchThresh = (s.subZone == 0) ? 0.80F : 0.94F;

			for(int wx = s.x0; wx <= s.x1; wx++) {
				float relX = wx - s.px;
				for(int wz = s.z0; wz <= s.z1; wz++) {
					float relZ = wz - s.pz;
					int col = ((wx - baseX) << 12) | ((wz - baseZ) << 8);
					int floorY = findCavityFloorInRange(blocks, col, s.y0, s.y1);
					if(floorY < 0) continue;

					float rFloor = hash2(wx, wz, 0xE301L);
					if(rFloor < heavyChance) {
						blocks[col | floorY] = heavy;
					} else if(rFloor > pitchThresh && floorY < 96) {
						blocks[col | floorY] = pitch;
					}

					float u = relX * s.cosA - relZ * s.sinA;
					float v = relX * s.sinA + relZ * s.cosA;
					if(Math.abs(u) < 1.3F && Math.abs(v) < 5.0F) {
						int by = bridgeY + Math.round(v * 0.35F);
						if(by > floorY + 2 && by < s.y1 - 2 && blocks[col | by] == null) {
							blocks[col | by] = (hash3(wx, by, wz, 0xE305L) < 0.28F)
									? (s.subZone == 0 ? pitch : heavy) : shale;
						}
					}
				}
			}
		} else {
			// L4：熔岩渊玄武岩/应力黑曜石孤岛柱 + 顶板裂隙垂落的 1 格宽炽热熔岩帘
			Block basalt = (s.subZone == 0 && CoreboundBlocks.stress_obsidian != null)
					? CoreboundBlocks.stress_obsidian
					: (CoreboundBlocks.mantle_basalt != null ? CoreboundBlocks.mantle_basalt : Blocks.stone);
			Block volc   = CoreboundBlocks.volcanic_crystal_ore != null ? CoreboundBlocks.volcanic_crystal_ore : basalt;
			boolean hasLavaCurtain = hash3(s.cx, s.cy, s.cz, 0xE401L) < (s.subZone == 2 ? 0.78F : 0.62F);
			int curtainX = centerX + (hash3(s.cx, s.cy, s.cz, 0xE402L) < 0.5F ? 2 : -2);
			int curtainZ = centerZ + (hash3(s.cx, s.cy, s.cz, 0xE403L) < 0.5F ? -2 : 2);
			int islandX  = centerX - (curtainX - centerX);
			int islandZ  = centerZ - (curtainZ - centerZ);

			for(int wx = s.x0; wx <= s.x1; wx++) {
				for(int wz = s.z0; wz <= s.z1; wz++) {
					int col = ((wx - baseX) << 12) | ((wz - baseZ) << 8);
					int floorY = findCavityFloorInRange(blocks, col, s.y0, s.y1);
					if(floorY < 0) continue;
					int ceilY = findCavityCeilingAbove(blocks, col, floorY + 1, s.y1);
					int headroom = ceilY - floorY - 1;
					if(headroom < 3) continue;

					if(hasLavaCurtain && wx == curtainX && wz == curtainZ && headroom >= 4) {
						for(int y = floorY + 1; y <= ceilY && y < 46; y++) {
							if(blocks[col | y] != coreBedrock && blocks[col | y] != ceilBedrock) {
								blocks[col | y] = Blocks.lava;
							}
						}
						continue;
					}

					int id2 = (wx - islandX) * (wx - islandX) + (wz - islandZ) * (wz - islandZ);
					if(id2 == 0) {
						for(int y = floorY + 1; y < ceilY; y++) {
							blocks[col | y] = (hash3(wx, y, wz, 0xE407L) < (s.subZone == 2 ? 0.42F : 0.25F)) ? volc : basalt;
						}
					} else if(id2 == 1) {
						blocks[col | (floorY + 1)] = basalt;
						if(headroom >= 5) blocks[col | (floorY + 2)] = (hash2(wx, wz, 0xE408L) < 0.35F) ? volc : basalt;
					}
				}
			}
		}
	}

	/** 地形 #2：奈卡巨型晶洞 —— 跨壁斜插 4 根 2×2 贯通巨型晶梁（L1=盐霜巨柱 / L2=发光含水林伍德石巨晶梁）。 */
	private void sculptMegacrystalBeams(Block[] blocks, CavitySpec s, int baseX, int baseZ,
			Block ceilBedrock, Block coreBedrock) {
		Block primary = (s.layer == 2)
				? (CoreboundBlocks.ringwoodite_crystal != null ? CoreboundBlocks.ringwoodite_crystal : Blocks.stone)
				: (CoreboundBlocks.evaporite_rock != null ? CoreboundBlocks.evaporite_rock : Blocks.stone);
		Block trim = (s.layer == 2)
				? (CoreboundBlocks.ringwoodite_rock != null ? CoreboundBlocks.ringwoodite_rock : primary)
				: (CoreboundBlocks.sublimate_rock != null ? CoreboundBlocks.sublimate_rock : primary);

		int beamCount = 3 + (int) (hash3(s.cx, s.cy, s.cz, 0xF201L) * 2.5F); // 3~5 根巨晶斜梁
		float[] ax = new float[beamCount], ay = new float[beamCount], az = new float[beamCount];
		float[] bx = new float[beamCount], by = new float[beamCount], bz = new float[beamCount];

		for(int k = 0; k < beamCount; k++) {
			float ang = s.spikePhase + k * (6.283185F / beamCount) + (hash3(s.cx + k, s.cy, s.cz, 0xF202L) - 0.5F) * 0.55F;
			float ca = (float) Math.cos(ang);
			float sa = (float) Math.sin(ang);
			float offY = (hash3(s.cx, s.cy + k, s.cz, 0xF203L) - 0.5F) * s.ry * 0.55F;
			float tiltY = (k % 2 == 0 ? 1.0F : -1.0F) * (s.ry * 0.78F);
			float spanR = Math.max(s.rx, s.rz) * 0.96F;
			// 端点故意刺入空腔四周实心岩壁，保证巨晶梁 100% 扎实嵌壁绝不悬空
			ax[k] = s.px - ca * spanR;
			ay[k] = s.py + offY - tiltY;
			az[k] = s.pz - sa * spanR;
			bx[k] = s.px + ca * spanR;
			by[k] = s.py + offY + tiltY;
			bz[k] = s.pz + sa * spanR;
		}

		for(int wx = s.x0; wx <= s.x1; wx++) {
			for(int wz = s.z0; wz <= s.z1; wz++) {
				int col = ((wx - baseX) << 12) | ((wz - baseZ) << 8);
				for(int wy = s.y0; wy <= s.y1; wy++) {
					int idx = col | wy;
					if(blocks[idx] != null) continue; // 仅在已掏空的空腔内部生长晶梁
					for(int k = 0; k < beamCount; k++) {
						float d2 = distSqPointToSegment(wx, wy, wz, ax[k], ay[k], az[k], bx[k], by[k], bz[k]);
						if(d2 <= 1.28F) {
							blocks[idx] = (d2 <= 0.72F || hash3(wx, wy, wz, 0xF209L) < 0.72F) ? primary : trim;
							break;
						}
					}
				}
			}
		}
	}

	/** 地形 #3：柱状节理六角石柱厅 —— 错落步进的高低石柱阵（部分直通顶板，部分断成阶梯残柱）。 */
	private void sculptBasaltColumnVault(Block[] blocks, CavitySpec s, int baseX, int baseZ,
			Block ceilBedrock, Block coreBedrock) {
		Block colRock = (s.subZone == 0 && CoreboundBlocks.stress_obsidian != null)
				? CoreboundBlocks.stress_obsidian
				: (CoreboundBlocks.mantle_basalt != null ? CoreboundBlocks.mantle_basalt : CoreboundBlocks.graphite_shale);
		Block capOre = (s.subZone == 0 && CoreboundBlocks.pitchblende_vein != null)
				? CoreboundBlocks.pitchblende_vein
				: (CoreboundBlocks.heavy_metal_vein != null ? CoreboundBlocks.heavy_metal_vein : colRock);

		for(int wx = s.x0; wx <= s.x1; wx++) {
			for(int wz = s.z0; wz <= s.z1; wz++) {
				// 交错准六边形柱网（每 4 格一组柱心，奇偶行错半格）
				int cellZ = floorInt(wz / 3.0D);
				int shiftX = (cellZ & 1) == 0 ? 0 : 2;
				int cellX = floorInt((wx + shiftX) / 4.0D);
				int cxp = cellX * 4 - shiftX + 1;
				int czp = cellZ * 3 + 1;
				int dx = Math.abs(wx - cxp);
				int dz = Math.abs(wz - czp);
				if(dx > 1 || dz > 1 || (dx == 1 && dz == 1)) continue; // 十字/准六角截面的石柱

				float pillarRoll = hash2(cellX, cellZ, 0xF301L);
				if(pillarRoll < 0.36F) continue; // 留出蜿蜒穿行通道

				int col = ((wx - baseX) << 12) | ((wz - baseZ) << 8);
				int floorY = findCavityFloorInRange(blocks, col, s.y0, s.y1);
				if(floorY < 0 || blocks[col | floorY] == ceilBedrock || blocks[col | floorY] == coreBedrock) continue;
				int ceilY = findCavityCeilingAbove(blocks, col, floorY + 1, s.y1);
				int headroom = ceilY - floorY - 1;
				if(headroom < 3) continue;

				boolean fullPillar = (pillarRoll > 0.72F);
				int topY = fullPillar ? (ceilY - 1)
						: Math.min(ceilY - 2, floorY + 1 + (int) (hash2(cellX, cellZ, 0xF302L) * (headroom - 2)));
				for(int y = floorY + 1; y <= topY; y++) {
					boolean isRimOre = (y == topY && !fullPillar && hash3(wx, y, wz, 0xF305L) < 0.28F);
					blocks[col | y] = isRimOre ? capOre : colRock;
				}
			}
		}
	}

	/** 地形 #4：热液黑烟囱群盆地 —— 波纹状炽热硅盐熔渣台地 + 3~5 座高低错落的黑烟囱塔群。 */
	private void sculptVentFieldBasin(Block[] blocks, CavitySpec s, int baseX, int baseZ,
			Block ceilBedrock, Block coreBedrock) {
		Block vent = CoreboundBlocks.supercritical_vent;
		Block slag = CoreboundBlocks.silicate_slag != null ? CoreboundBlocks.silicate_slag : CoreboundBlocks.ringwoodite_rock;
		Block ringC = CoreboundBlocks.ringwoodite_crystal != null ? CoreboundBlocks.ringwoodite_crystal : slag;
		if(vent == null) return;

		int towerCount = 3 + (int) (hash3(s.cx, s.cy, s.cz, 0xF401L) * 2.6F); // 3~5 座喷口塔
		int[] tx = new int[towerCount];
		int[] tz = new int[towerCount];
		int[] th = new int[towerCount];
		for(int k = 0; k < towerCount; k++) {
			float ang = s.spikePhase + k * (6.283185F / towerCount);
			float rad = (k == 0) ? 0.0F : (4.0F + hash3(s.cx + k, s.cy, s.cz, 0xF402L) * 4.5F);
			tx[k] = Math.round(s.px + (float) Math.cos(ang) * rad);
			tz[k] = Math.round(s.pz + (float) Math.sin(ang) * rad);
			th[k] = 2 + (int) (hash3(s.cx, s.cy, s.cz + k, 0xF403L) * 4.0F);
		}

		for(int wx = s.x0; wx <= s.x1; wx++) {
			for(int wz = s.z0; wz <= s.z1; wz++) {
				int col = ((wx - baseX) << 12) | ((wz - baseZ) << 8);
				int floorY = findCavityFloorInRange(blocks, col, s.y0, s.y1);
				if(floorY < 0 || blocks[col | floorY] == ceilBedrock || blocks[col | floorY] == coreBedrock) continue;
				int ceilY = findCavityCeilingAbove(blocks, col, floorY + 1, s.y1);
				int headroom = ceilY - floorY - 1;
				if(headroom < 2) continue;

				// 整个盆地底板铺设波纹状炽热熔渣热泉台地与发光晶缘
				float distCenter = (float) Math.sqrt((wx - s.px) * (wx - s.px) + (wz - s.pz) * (wz - s.pz));
				if(distCenter < Math.max(s.rx, s.rz) * 0.86F) {
					boolean crystalRim = (distCenter > Math.max(s.rx, s.rz) * 0.68F && hash2(wx, wz, 0xF408L) < 0.34F);
					blocks[col | floorY] = crystalRim ? ringC : slag;
					if(headroom >= 4 && ((int) distCenter) % 4 == 1 && hash2(wx, wz, 0xF409L) < 0.45F) {
						blocks[col | (floorY + 1)] = slag;
					}
				}

				for(int k = 0; k < towerCount; k++) {
					int d2 = (wx - tx[k]) * (wx - tx[k]) + (wz - tz[k]) * (wz - tz[k]);
					if(d2 == 0 && headroom >= 4) {
						int h = Math.min(th[k], headroom - 2);
						for(int dy = 0; dy <= h && (floorY + dy) < 173; dy++) {
							blocks[col | (floorY + dy)] = vent;
						}
					} else if(d2 == 1 && headroom >= 3) {
						blocks[col | floorY] = slag;
						blocks[col | (floorY + 1)] = vent;
					}
				}
			}
		}
	}

	/** 地形 #5：叠瓦逆冲断层阶梯 —— 在断层面两侧清晰错断的暴露矿带与悬挑碎岩唇。 */
	private void sculptThrustFaultOffsetVeins(Block[] blocks, CavitySpec s, int baseX, int baseZ,
			Block ceilBedrock, Block coreBedrock) {
		Block vein = (s.layer == 3)
				? (s.subZone == 0 ? CoreboundBlocks.pitchblende_vein : CoreboundBlocks.heavy_metal_vein)
				: (s.subZone == 0 ? CoreboundBlocks.evaporite_rock : CoreboundBlocks.sublimate_rock);
		if(vein == null) return;
		int baseVeinY = Math.round(s.py);

		for(int wx = s.x0; wx <= s.x1; wx++) {
			float relX = wx - s.px;
			for(int wz = s.z0; wz <= s.z1; wz++) {
				float relZ = wz - s.pz;
				float u = relX * s.cosA - relZ * s.sinA;
				// 断层两侧矿带垂直错断 5 格，肉眼一眼看穿地质错位！
				int targetVeinY = baseVeinY + (u >= 0.0F ? 2 : -3);
				int col = ((wx - baseX) << 12) | ((wz - baseZ) << 8);
				for(int wy = Math.max(s.y0, targetVeinY - 1); wy <= Math.min(s.y1, targetVeinY + 1); wy++) {
					int idx = col | wy;
					Block b = blocks[idx];
					if(b == null || b == ceilBedrock || b == coreBedrock || b == Blocks.lava) continue;
					// 仅把暴露在空腔侧壁/阶梯面上的岩体替换成错断矿带
					boolean exposed = (blocks[idx + 1] == null || blocks[idx - 1] == null);
					if(exposed && hash3(wx, wy, wz, 0xF501L) < 0.72F) {
						blocks[idx] = vein;
					}
				}
			}
		}
	}

	/** 地形 #6：岩爆塌方穹窿 —— 顶板倒漏斗崩裂下方堆积直指半空的巨型尖顶碎石山（混杂上层震落矿块）。 */
	private void sculptRockburstCollapseMound(Block[] blocks, CavitySpec s, int baseX, int baseZ,
			Block ceilBedrock, Block coreBedrock) {
		Block body = (s.layer == 2)
				? (CoreboundBlocks.ringwoodite_rock != null ? CoreboundBlocks.ringwoodite_rock : Blocks.stone)
				: (CoreboundBlocks.vesicular_rock != null ? CoreboundBlocks.vesicular_rock : Blocks.stone);
		Block ore1 = (s.layer == 2)
				? (CoreboundBlocks.ringwoodite_crystal != null ? CoreboundBlocks.ringwoodite_crystal : body)
				: (CoreboundBlocks.evaporite_rock != null ? CoreboundBlocks.evaporite_rock : body);
		Block ore2 = (s.layer == 2)
				? (CoreboundBlocks.silicate_slag != null ? CoreboundBlocks.silicate_slag : body)
				: (CoreboundBlocks.sublimate_rock != null ? CoreboundBlocks.sublimate_rock : body);

		float moundR = Math.min(s.rx, s.rz) * 0.78F;
		for(int wx = s.x0; wx <= s.x1; wx++) {
			for(int wz = s.z0; wz <= s.z1; wz++) {
				float dist = (float) Math.sqrt((wx - s.px) * (wx - s.px) + (wz - s.pz) * (wz - s.pz));
				if(dist > moundR) continue;

				int col = ((wx - baseX) << 12) | ((wz - baseZ) << 8);
				int floorY = findCavityFloorInRange(blocks, col, s.y0, s.y1);
				if(floorY < 0 || blocks[col | floorY] == ceilBedrock || blocks[col | floorY] == coreBedrock) continue;
				int ceilY = findCavityCeilingAbove(blocks, col, floorY + 1, s.y1);
				int headroom = ceilY - floorY - 1;
				if(headroom < 3) continue;

				float cone = (1.0F - dist / moundR);
				int h = Math.round(cone * cone * (s.ry * 1.15F) + (hash2(wx, wz, 0xF601L) - 0.5F) * 1.6F);
				h = Math.min(h, headroom - 2);
				for(int dy = 1; dy <= h; dy++) {
					float r = hash3(wx, floorY + dy, wz, 0xF602L);
					blocks[col | (floorY + dy)] = (r < 0.22F) ? ore1 : ((r < 0.40F) ? ore2 : body);
				}
			}
		}
	}

	/**
	 * 方案 B 核心：L4 液态铁镍外核海（Y = 6..46）！
	 *
	 * <p>完全使用静止 {@link Blocks#lava}（零流动方块、零级联流体卡顿）：
	 * <ul>
	 *   <li>Y = 6..38：大面积静止高温液态铁镍海洋（约 55% 液态海 + 45% 悬浮/扎根结晶玄武岩与黑曜石岛链）；</li>
	 *   <li>Y = 39..46：海面上方 7~8 格高的炽热气穹顶与出露岛顶（可供玩家落脚、建耐压桥与围堰排液）；</li>
	 *   <li>顶部下垂倒挂地幔玄武岩根与海面耸立的柱状节理礁石，形成极具冲击力的地心液态外核奇观。</li>
	 * </ul></p>
	 */
	private void carveOuterCoreLiquidSea(Block[] blocks, int baseX, int baseZ,
			Block ceilBedrock, Block coreBedrock) {
		Block basalt = CoreboundBlocks.mantle_basalt != null ? CoreboundBlocks.mantle_basalt : Blocks.stone;
		Block obs    = CoreboundBlocks.stress_obsidian != null ? CoreboundBlocks.stress_obsidian : basalt;
		Block volc   = CoreboundBlocks.volcanic_crystal_ore != null ? CoreboundBlocks.volcanic_crystal_ore : basalt;
		Block slag   = CoreboundBlocks.silicate_slag != null ? CoreboundBlocks.silicate_slag : basalt;

		for(int lx = 0; lx < 16; lx++) {
			int wx = baseX + lx;
			int gx = lx >> 2;
			float fx = (lx & 3) * 0.25F;

			for(int lz = 0; lz < 16; lz++) {
				int wz = baseZ + lz;
				int gz = lz >> 2;
				float fz = (lz & 3) * 0.25F;
				int col = (lx << 12) | (lz << 8);

				// 2D 岛链宏场：控制哪些地方浮起大型结晶岩岛/柱状礁，哪些地方是开阔液态铁镍海面
				float islandMacro = noise2D(wx * 0.024D, wz * 0.024D, 0xC050L) * 0.68F
						+ noise2D(wx * 0.058D, wz * 0.058D, 0xC051L) * 0.32F;
				// 倒悬地幔根与穹顶天花起伏（Y = 44..47）
				int vaultCeilY = 44 + (int) (noise2D(wx * 0.045D, wz * 0.045D, 0xC052L) * 3.8F);
				float subVal = sampleMacroZone(wx, wz, 4);
				int sub = classifySubZone(subVal);

				// 是否落在 L4 柱状节理礁石柱位
				int cellZ = floorInt(wz / 4.0D);
				int shiftX = (cellZ & 1) == 0 ? 0 : 2;
				int cellX = floorInt((wx + shiftX) / 5.0D);
				boolean onReefCol = (Math.abs(wx - (cellX * 5 - shiftX + 2)) + Math.abs(wz - (cellZ * 4 + 1))) <= 1
						&& hash2(cellX, cellZ, 0xC055L) > 0.78F;
				int reefTopY = 39 + (int) (hash2(cellX, cellZ, 0xC056L) * 5.0F);

				for(int y = 6; y <= vaultCeilY; y++) {
					int idx = col | y;
					Block cur = blocks[idx];
					if(cur == ceilBedrock || cur == coreBedrock) continue;

					int gy = y >> 2;
					float fy = (y & 3) * 0.25F;
					float w3 = trilinear(coarseWarp, gx, gy, gz, fx, fy, fz);
					float o3 = trilinear(coarseOre,  gx, gy, gz, fx, fy, fz);

					// 构造悬浮/扎根的 3D 结晶岩岛与倒挂地幔根：
					// - 岛核区 (islandMacro > 0.56)：从水下托举出高于海面 (Y=38..42) 的扁平结晶岛
					// - 水下晶礁与漂浮块 (Y=12..34)：受 3D 噪声塑形成悬浮于液态铁镍中的巨型高压晶体块
					// - 顶部倒悬地幔根 (Y >= vaultCeilY - 3)：从 L3 底壁下垂的玄武岩钟乳根
					boolean keepSolid = false;
					if(onReefCol && y <= reefTopY) {
						keepSolid = true;
					} else if(islandMacro > 0.56F) {
						float islandPeak = 38.0F + (islandMacro - 0.56F) * 20.0F;
						float islandKeel = 20.0F - (islandMacro - 0.56F) * 32.0F + (w3 - 0.5F) * 10.0F;
						if(y >= islandKeel && y <= islandPeak) {
							keepSolid = true;
						}
					} else if(y <= 35 && y >= 10) {
						// 水下深处漂浮的固态铁镍/黑曜石晶块（约占水下 28% 体积，供潜航开采）
						float blob = w3 * 0.65F + o3 * 0.35F;
						if(blob > 0.66F) keepSolid = true;
					}
					// 顶板倒挂地幔根（稳稳连着 L3 顶壳，绝不悬空）
					if(!keepSolid && y >= vaultCeilY - 2 && islandMacro > 0.44F && w3 > 0.56F) {
						keepSolid = true;
					}

					if(keepSolid) {
						// 裸露岛顶/礁柱按亚区着色，突出紫黑黑曜石、橙金火山晶与暗红熔渣层次
						if(onReefCol) {
							blocks[idx] = (y == reefTopY && o3 > 0.55F) ? volc : ((sub == 0) ? obs : basalt);
						} else if(y >= OUTER_CORE_SEA_LEVEL && y <= OUTER_CORE_SEA_LEVEL + 1 && hash3(wx, y, wz, 0xC059L) < 0.35F) {
							blocks[idx] = slag;
						}
					} else {
						// 严守静止海平面规则：Y <= 38 填静止熔岩海，Y >= 39 为开阔炽热空气穹顶（零悬浮熔岩、零流动卡顿）
						blocks[idx] = (y <= OUTER_CORE_SEA_LEVEL) ? Blocks.lava : null;
					}
				}
			}
		}
	}

	/**
	 * 地形 #1：跨区块连续「地下熔岩管长廊」（L1/L2/L3，长 44~72 格的弯曲半圆中空隧道）。
	 * 每个区块查询周围 3×3 的 48×48 管网单元，用确定性参数曲线无缝雕刻，跨区块零接缝。
	 */
	private void carveUndergroundLavaTubes(Block[] blocks, int baseX, int baseZ,
			Block ceilBedrock, Block coreBedrock) {
		Block slag = CoreboundBlocks.silicate_slag != null ? CoreboundBlocks.silicate_slag : Blocks.stone;
		Block subl = CoreboundBlocks.sublimate_rock != null ? CoreboundBlocks.sublimate_rock : slag;
		Block ringC = CoreboundBlocks.ringwoodite_crystal != null ? CoreboundBlocks.ringwoodite_crystal : slag;

		int minCellX = floorInt((baseX - 42) / (double) TUBE_CELL);
		int maxCellX = floorInt((baseX + 57) / (double) TUBE_CELL);
		int minCellZ = floorInt((baseZ - 42) / (double) TUBE_CELL);
		int maxCellZ = floorInt((baseZ + 57) / (double) TUBE_CELL);

		for(int tx = minCellX; tx <= maxCellX; tx++) {
			for(int tz = minCellZ; tz <= maxCellZ; tz++) {
				if(hash2(tx, tz, 0x7B01L) > 0.22F) continue; // 稀疏克制，保珍贵探索感

				float midX = tx * TUBE_CELL + 10.0F + hash2(tx, tz, 0x7B02L) * (TUBE_CELL - 20.0F);
				float midZ = tz * TUBE_CELL + 10.0F + hash2(tx, tz, 0x7B03L) * (TUBE_CELL - 20.0F);
				float midY = 66.0F + hash2(tx, tz, 0x7B04L) * 162.0F; // Y = 66..228 (覆盖 L1/L2/L3)

				// 严格避开原点落日七号母舰嵌岩保护区
				if(midY > 175.0F && midX > -60.0F && midX < 75.0F && midZ > -48.0F && midZ < 48.0F) continue;

				float halfLen = 22.0F + hash2(tx, tz, 0x7B05L) * 14.0F; // 总长 44~72 格
				float angle = hash2(tx, tz, 0x7B06L) * 3.1415927F;
				float cosA = (float) Math.cos(angle);
				float sinA = (float) Math.sin(angle);
				float radius = 3.0F + hash2(tx, tz, 0x7B07L) * 1.4F;
				float bendAmp = 4.0F + hash2(tx, tz, 0x7B08L) * 5.0F;
				float bendFreq = 0.085F + hash2(tx, tz, 0x7B09L) * 0.045F;
				float pitchY = (hash2(tx, tz, 0x7B0AL) - 0.5F) * 0.16F; // 轻微上下坡度

				float reach = halfLen + bendAmp + radius + 2.0F;
				int x0 = Math.max(baseX, floorInt(midX - reach));
				int x1 = Math.min(baseX + 15, floorInt(midX + reach));
				int z0 = Math.max(baseZ, floorInt(midZ - reach));
				int z1 = Math.min(baseZ + 15, floorInt(midZ + reach));
				if(x0 > x1 || z0 > z1) continue;

				int layer = CoreboundMode.getLayerAtY(Math.round(midY));
				Block floorCrust = (layer == 1) ? slag : ((layer == 2) ? slag : CoreboundBlocks.mantle_basalt);
				if(floorCrust == null) floorCrust = slag;
				Block wallAccent = (layer == 2) ? ringC : subl;
				boolean hasLavaStream = (layer == 3) || (layer == 2 && hash2(tx, tz, 0x7B0BL) < 0.45F);

				for(int wx = x0; wx <= x1; wx++) {
					float rx = wx - midX;
					for(int wz = z0; wz <= z1; wz++) {
						float rz = wz - midZ;
						float u = rx * cosA + rz * sinA;
						if(Math.abs(u) > halfLen) continue;

						// 隧道两端自然圆润收口
						float endFade = 1.0F - (Math.abs(u) / halfLen);
						float rLocal = radius * Math.min(1.0F, endFade * 3.2F);
						if(rLocal < 1.3F) continue;

						float vCenter = (float) Math.sin(u * bendFreq) * bendAmp;
						float v = (-rx * sinA + rz * cosA) - vCenter;
						if(Math.abs(v) > rLocal + 1.2F) continue;

						float yCenter = midY + u * pitchY;
						int floorY = Math.max(52, floorInt(yCenter - rLocal * 0.48F));
						int yTop = Math.min(246, (int) Math.ceil(yCenter + rLocal + 1.0F));
						int col = ((wx - baseX) << 12) | ((wz - baseZ) << 8);

						for(int wy = floorY; wy <= yTop; wy++) {
							int idx = col | wy;
							Block cur = blocks[idx];
							if(cur == ceilBedrock || cur == coreBedrock || cur == Blocks.lava) continue;

							float dy = wy - yCenter;
							float archDist = (v * v) / (rLocal * rLocal) + (dy * dy) / (rLocal * rLocal);
							if(wy == floorY && Math.abs(v) <= rLocal * 0.88F) {
								// 平坦冷却熔渣底板（中线偶带 1 格宽静止细熔岩溪）
								if(hasLavaStream && Math.abs(v) < 0.72F) {
									blocks[idx] = Blocks.lava;
								} else {
									blocks[idx] = floorCrust;
								}
							} else if(wy > floorY && archDist < 0.96F) {
								blocks[idx] = null;
							} else if(wy > floorY && archDist < 1.28F && hash3(wx, wy, wz, 0x7B0CL) < 0.24F) {
								blocks[idx] = wallAccent;
							}
						}
					}
				}
			}
		}
	}

	private static float distSqPointToSegment(float px, float py, float pz,
			float ax, float ay, float az, float bx, float by, float bz) {
		float abx = bx - ax, aby = by - ay, abz = bz - az;
		float lenSq = abx * abx + aby * aby + abz * abz;
		if(lenSq < 1.0E-5F) {
			float dx = px - ax, dy = py - ay, dz = pz - az;
			return dx * dx + dy * dy + dz * dz;
		}
		float t = ((px - ax) * abx + (py - ay) * aby + (pz - az) * abz) / lenSq;
		if(t < 0.0F) t = 0.0F;
		else if(t > 1.0F) t = 1.0F;
		float cx = ax + abx * t - px;
		float cy = ay + aby * t - py;
		float cz = az + abz * t - pz;
		return cx * cx + cy * cy + cz * cz;
	}

	/** 寻找本列落在空腔 [y0, y1] 内的最低实心地板（上方必为空腔空气，杜绝悬空放置）。 */
	private static int findCavityFloorInRange(Block[] blocks, int colOffset, int y0, int y1) {
		int start = Math.max(6, y0);
		int end = Math.min(246, y1);
		for(int y = start; y <= end; y++) {
			if(blocks[colOffset | y] == null) {
				Block below = blocks[colOffset | (y - 1)];
				if(below != null && below != Blocks.lava && below != Blocks.flowing_lava) {
					return y - 1;
				}
				return -1;
			}
		}
		return -1;
	}

	/** 从地板上方第一格空气向上扫描，返回空腔顶板实心方块的 Y 坐标。 */
	private static int findCavityCeilingAbove(Block[] blocks, int colOffset, int firstAirY, int y1) {
		int end = Math.min(249, y1 + 4);
		for(int y = firstAirY; y <= end; y++) {
			if(blocks[colOffset | y] != null) return y;
		}
		return end;
	}

	/**
	 * 在 L4 确定性雕刻中空「虚空应力晶洞」（应力黑曜石球壳 + 内壁稳定X晶体簇）。
	 */
	private void generateL4VoidStressGeodes(Block[] blocks, int baseX, int baseZ) {
		if(CoreboundBlocks.stress_obsidian == null) return;
		Block shell = CoreboundBlocks.stress_obsidian;
		Block xenCluster = ModBlocks.xen_crystal_cluster;

		int minCellX = floorInt((baseX - 8) / (double) GEODE_CELL);
		int maxCellX = floorInt((baseX + 23) / (double) GEODE_CELL);
		int minCellZ = floorInt((baseZ - 8) / (double) GEODE_CELL);
		int maxCellZ = floorInt((baseZ + 23) / (double) GEODE_CELL);

		for(int cx = minCellX; cx <= maxCellX; cx++) {
			for(int cz = minCellZ; cz <= maxCellZ; cz++) {
				if(hash2(cx, cz, 0xC401L) > 0.22F) continue;
				int gx = cx * GEODE_CELL + 8 + (int) (hash2(cx, cz, 0xC402L) * (GEODE_CELL - 16));
				int gz = cz * GEODE_CELL + 8 + (int) (hash2(cx, cz, 0xC403L) * (GEODE_CELL - 16));
				int gy = 18 + (int) (hash2(cx, cz, 0xC404L) * 18.0F);
				int outerR = 5 + (int) (hash2(cx, cz, 0xC405L) * 2.5F);
				int innerR = outerR - 2;

				int x0 = Math.max(baseX, gx - outerR);
				int x1 = Math.min(baseX + 15, gx + outerR);
				int z0 = Math.max(baseZ, gz - outerR);
				int z1 = Math.min(baseZ + 15, gz + outerR);
				int y0 = Math.max(6, gy - outerR);
				int y1 = Math.min(44, gy + outerR);

				float outerSq = outerR * outerR;
				float innerSq = innerR * innerR;
				float crystalMinSq = (innerR - 1.15F) * (innerR - 1.15F);

				for(int wx = x0; wx <= x1; wx++) {
					int dx = wx - gx;
					for(int wz = z0; wz <= z1; wz++) {
						int dz = wz - gz;
						int col = ((wx - baseX) << 12) | ((wz - baseZ) << 8);
						for(int wy = y0; wy <= y1; wy++) {
							int dy = wy - gy;
							float d2 = dx * dx + dy * dy + dz * dz;
							if(d2 > outerSq) continue;
							int idx = col | wy;
							if(d2 >= innerSq) {
								blocks[idx] = shell;
							} else if(xenCluster != null && d2 >= crystalMinSq && hash3(wx, wy, wz, 0xC409L) < 0.24F) {
								blocks[idx] = xenCluster;
							} else {
								blocks[idx] = null;
							}
						}
					}
				}
			}
		}
	}

	@Override public boolean chunkExists(int chunkX, int chunkZ) { return true; }
	@Override public Chunk loadChunk(int chunkX, int chunkZ) { return provideChunk(chunkX, chunkZ); }
	@Override public void populate(IChunkProvider provider, int chunkX, int chunkZ) {}
	@Override public boolean saveChunks(boolean flag, IProgressUpdate progress) { return true; }
	@Override public boolean unloadQueuedChunks() { return false; }
	@Override public boolean canSave() { return true; }
	@Override public String makeString() { return "CoreboundSunset7Source"; }
	@Override @SuppressWarnings("rawtypes") public List getPossibleCreatures(EnumCreatureType creatureType, int x, int y, int z) { return Collections.emptyList(); }
	@Override public ChunkPosition func_147416_a(World world, String structureName, int x, int y, int z) { return null; }
	@Override public int getLoadedChunkCount() { return 0; }
	@Override public void recreateStructures(int chunkX, int chunkZ) {}
	@Override public void saveExtraData() {}
}
