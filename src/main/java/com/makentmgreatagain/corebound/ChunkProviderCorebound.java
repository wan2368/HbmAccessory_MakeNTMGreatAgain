package com.makentmgreatagain.corebound;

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
 * 「地心失联：落日七号（Corebound）」宏观地质四层纵深区块生成器（Y=0..255）。
 *
 * <p>核心宏观地质架构（纯天然地心奇观、零人造废墟、零原版水潭、零孤立圆蛋壳气泡）：
 * <ul>
 *   <li><b>L1 上地壳（Y=175..250，~12–18% 开放空间）</b>：数百格连绵蜿蜒的倾斜构造断层峡谷网（2D 域扭曲脊线噪声 + 垂直剪切倾角）、
 *       非对称阶梯断崖、谷底崩塌碎石斜坡、天然卡楔岩桥与成块吊挂的蒸发盐/凝华钟乳石柱；原点周围严密保留落日七号全实心嵌岩壳，
 *       并在气闸南侧约 15 格处确定性贯通一条宏大断层主裂谷，赋予玩家破壁而出的震撼初见；</li>
 *   <li><b>L2 中地壳（Y=110..174，~30–38% 开放空间）</b>：4–8 区块宽、30–46 格高的连片奈卡巨晶穹厅与连通长廊，
 *       内部斜插 3–5 格粗、25–45 格长的发光含水林伍德石贯通巨晶梁，以及阶梯状炽热硅盐熔渣台地与 8–16 格高收尖黑烟囱塔群；</li>
 *   <li><b>L3 下地壳（Y=48..109，~35–42% 开放空间）</b>：38–52 格垂直高差的深渊裂谷与六角/棱柱玄武岩·石墨石柱林大厅，
 *       谷底蜿蜒暗红岩浆暗河（静止 {@link Blocks#lava} 零流淌卡顿）、高悬约 20 格的倾斜断层石桥与崖壁斜贯重晶/沥青铀钍矿带；</li>
 *   <li><b>L4 核幔边界（Y=5..47，~60–68% 开放空间）</b>：Y=6..26 静止高温熔融铁镍外核海 + Y=5 海底地核裂隙，
 *       顶板改造为起伏剧烈的地幔穹窿（Y=39..50）与 10–18 格倒悬玄武岩钟乳石柱，海面耸立阶梯火山黑曜石岛链与顶生稳定X晶体簇/星辉凝核矿的结晶山岛；</li>
 *   <li><b>跨层构造天坑（约 180–240 格间距）</b>：直径 14–22 格的螺旋阶梯深井直穿 L1↔L2 或 L2↔L3，俯瞰深渊幽蓝晶光或赤红岩浆微光。</li>
 * </ul></p>
 */
public class ChunkProviderCorebound implements IChunkProvider {

	// 4×4×4 粗网格三线性插值尺寸（5×65×5 = 1625 顶点/区块，兼顾流畅跨区块连续性与毫秒级生成性能）
	private static final int GRID_XZ   = 5;
	private static final int GRID_Y    = 65;
	private static final int GRID_SIZE = GRID_XZ * GRID_Y * GRID_XZ;

	/** L4 液态铁镍外核海平面（Y=6..26 静止熔融铁镍海，Y=5 偶嵌地核裂隙）。 */
	private static final int OUTER_CORE_SEA_LEVEL = 26;
	/** L3 谷底岩浆暗河液面高度（严格内嵌于实心河槽，与 L4 穹顶之间保留 ≥4 格实心岩板）。 */
	private static final int L3_RIVER_LAVA_Y = 54;
	private static final int LAYER_BLEND_HALF = 5;

	// 确定性跨区块宏观特征单元尺寸
	private static final int BEAM_CELL     = 56;  // L2 奈卡巨晶梁单元
	private static final int VENT_CELL     = 36;  // L2 黑烟囱塔群单元
	private static final int STAL_L4_CELL  = 18;  // L4 倒悬地幔玄武岩巨型钟乳石单元
	private static final int GEODE_CELL    = 40;  // L4 水面结晶山岛单元
	private static final int SINKHOLE_CELL = 208; // 跨层构造螺旋天坑单元（~180-240 格间距）

	private final World worldObj;
	private final long seed;

	// 区块级复用缓冲区（IChunkProvider 在单线程世界生成中按区块串行调用）
	private final float[] coarseWarp   = new float[GRID_SIZE];
	private final float[] coarseOre    = new float[GRID_SIZE];
	private final float[] coarseCavern = new float[GRID_SIZE];

	// 每列（16×16 = 256）预采样 2D 地质场，避免在 Y=0..255 内循环中重复算 2D 噪声
	private final int[]   colBnd12        = new int[256];
	private final int[]   colBnd23        = new int[256];
	private final int[]   colBnd34        = new int[256];
	private final float[] colZone1        = new float[256];
	private final float[] colZone2        = new float[256];
	private final float[] colZone3        = new float[256];
	private final float[] colZone4        = new float[256];
	private final float[] colStrataPhase  = new float[256];
	private final float[] colDikeBase     = new float[256];

	// L1 断层峡谷 2D 预采样场
	private final float[] colL1SignedA    = new float[256];
	private final float[] colL1SignedB    = new float[256];
	private final float[] colL1Floor      = new float[256];
	private final float[] colL1Ceil       = new float[256];
	private final float[] colL1Tilt       = new float[256];
	private final float[] colL1Bridge     = new float[256];

	// L2 巨晶穹厅 2D 预采样场
	private final float[] colL2HallMask   = new float[256];
	private final float[] colL2Gallery    = new float[256];
	private final float[] colL2Floor      = new float[256];
	private final float[] colL2Ceil       = new float[256];

	// L3 深渊峡谷/石柱厅/岩浆暗河 2D 预采样场
	private final float[] colL3SignedA    = new float[256];
	private final float[] colL3SignedB    = new float[256];
	private final float[] colL3HallMask   = new float[256];
	private final float[] colL3Floor      = new float[256];
	private final float[] colL3Ceil       = new float[256];
	private final float[] colL3Bridge     = new float[256];

	// L4 地幔穹顶与岛链 2D 预采样场
	private final int[]   colL4VaultCeil  = new int[256];
	private final float[] colL4IslandMac  = new float[256];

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

	private static float clamp01(float v) {
		return v < 0.0F ? 0.0F : (v > 1.0F ? 1.0F : v);
	}

	private static float smoothstep(float edge0, float edge1, float x) {
		float t = clamp01((x - edge0) / (edge1 - edge0));
		return t * t * (3.0F - 2.0F * t);
	}

	private static int gridIndex(int gx, int gy, int gz) {
		return (gx * GRID_XZ + gz) * GRID_Y + gy;
	}

	/** 采样约 110~150 格宽度的水平地质亚区宏噪声（各层错开偏移，避免四层垂直完全重合）。 */
	private float sampleMacroZone(double wx, double wz, int layer) {
		double ox = layer * 137.0D;
		double oz = layer * -91.0D;
		float low = noise2D((wx + ox) * 0.010D, (wz + oz) * 0.010D, 0x6A01L + layer * 17L);
		float med = noise2D((wx - oz) * 0.024D, (wz + ox) * 0.024D, 0x6A02L + layer * 31L);
		return low * 0.72F + med * 0.28F;
	}

	private static int classifySubZone(float macroVal) {
		if(macroVal < 0.37F) return 0;
		if(macroVal > 0.63F) return 2;
		return 1;
	}

	private void sampleCoarseGrids(int baseX, int baseZ) {
		for(int gx = 0; gx < GRID_XZ; gx++) {
			double wx = baseX + (gx << 2);
			for(int gz = 0; gz < GRID_XZ; gz++) {
				double wz = baseZ + (gz << 2);
				for(int gy = 0; gy < GRID_Y; gy++) {
					int wy = gy << 2;
					float warp = noise3D(wx * 0.085D, wy * 0.105D, wz * 0.085D, 0x2291L);
					float ore  = noise3D(wx * 0.100D, wy * 0.100D, wz * 0.100D, 0x77C3L);
					// 长波长双八度 3D 溶洞/巨厅场，专供 L2 巨晶穹厅与 L3 拱穹平滑雕刻
					float cLow  = noise3D(wx * 0.017D, wy * 0.026D, wz * 0.017D, 0x44A1L);
					float cHigh = noise3D(wx * 0.041D, wy * 0.055D, wz * 0.041D, 0x44A2L);
					int idx = gridIndex(gx, gy, gz);
					coarseWarp[idx]   = warp;
					coarseOre[idx]    = ore;
					coarseCavern[idx] = cLow * 0.68F + cHigh * 0.32F;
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

	/** 预采样本区块 16×16 列的全部 2D 宏观地质场。 */
	private void sampleColumnFields(int baseX, int baseZ) {
		for(int lx = 0; lx < 16; lx++) {
			int wx = baseX + lx;
			for(int lz = 0; lz < 16; lz++) {
				int wz = baseZ + lz;
				int c = (lx << 4) | lz;

				// 四层起伏界线
				int u12 = (int) Math.round((noise2D(wx * 0.018D, wz * 0.018D, 0x5112L) - 0.5F) * 10.0F);
				int u23 = (int) Math.round((noise2D(wx * 0.018D, wz * 0.018D, 0x5223L) - 0.5F) * 10.0F);
				int u34 = (int) Math.round((noise2D(wx * 0.018D, wz * 0.018D, 0x5334L) - 0.5F) * 6.0F);
				colBnd12[c] = 175 + u12;
				colBnd23[c] = 110 + u23;
				colBnd34[c] = 48  + u34;

				// 四层各自独立水平地质亚区、倾斜层理相位、贯穿侵入岩墙
				colZone1[c]       = sampleMacroZone(wx, wz, 1);
				colZone2[c]       = sampleMacroZone(wx, wz, 2);
				colZone3[c]       = sampleMacroZone(wx, wz, 3);
				colZone4[c]       = sampleMacroZone(wx, wz, 4);
				colStrataPhase[c] = (noise2D(wx * 0.030D, wz * 0.030D, 0x6C01L) - 0.5F) * 14.0F + wx * 0.11F + wz * 0.08F;
				colDikeBase[c]    = noise2D(wx * 0.019D, wz * 0.019D, 0x6B01L) - 0.50F;

				// ---- L1：双网域扭曲构造断层裂谷场（数百格连绵蜿蜒） ----
				double l1DwX = (noise2D(wx * 0.011D, wz * 0.011D, 0x1A01L) - 0.5D) * 44.0D;
				double l1DwZ = (noise2D(wx * 0.011D, wz * 0.011D, 0x1A02L) - 0.5D) * 44.0D;
				float n1A = noise2D((wx + l1DwX) * 0.0088D, (wz + l1DwZ) * 0.0088D, 0x1A03L);
				float n1B = noise2D((wx - l1DwZ * 0.85D) * 0.0128D + 71.0D, (wz + l1DwX * 0.85D) * 0.0128D - 37.0D, 0x1A04L);
				colL1SignedA[c] = n1A * 2.0F - 1.0F;
				colL1SignedB[c] = n1B * 2.0F - 1.0F;
				float l1Elev = noise2D(wx * 0.012D, wz * 0.012D, 0x1A05L);
				float l1Span = noise2D(wx * 0.022D, wz * 0.022D, 0x1A06L);
				float f1 = 184.0F + l1Elev * 22.0F; // Y = 184..206 起伏谷底
				float c1 = Math.min(245.0F, f1 + 24.0F + l1Span * 15.0F); // 24~39 格高差陡崖
				colL1Floor[c]  = f1;
				colL1Ceil[c]   = c1;
				colL1Tilt[c]   = (noise2D(wx * 0.015D, wz * 0.015D, 0x1A07L) - 0.5F) * 0.014F;
				colL1Bridge[c] = noise2D(wx * 0.055D, wz * 0.055D, 0x1A08L);

				// ---- L2：连片巨晶穹厅 + 连通长廊场（4-8 区块宽、30-46 格高） ----
				double l2DwX = (noise2D(wx * 0.009D, wz * 0.009D, 0x2B01L) - 0.5D) * 38.0D;
				double l2DwZ = (noise2D(wx * 0.009D, wz * 0.009D, 0x2B02L) - 0.5D) * 38.0D;
				float hallL2 = noise2D((wx + l2DwX) * 0.0095D, (wz + l2DwZ) * 0.0095D, 0x2B03L) * 0.70F
						+ noise2D(wx * 0.023D, wz * 0.023D, 0x2B04L) * 0.30F;
				float galL2  = noise2D((wx - l2DwZ * 0.7D) * 0.0105D, (wz + l2DwX * 0.7D) * 0.0105D, 0x2B05L);
				colL2HallMask[c] = hallL2;
				colL2Gallery[c]  = galL2 * 2.0F - 1.0F;
				colL2Floor[c]    = 114.0F + noise2D(wx * 0.020D, wz * 0.020D, 0x2B06L) * 11.0F;
				colL2Ceil[c]     = 157.0F + noise2D(wx * 0.019D, wz * 0.019D, 0x2B07L) * 12.0F;

				// ---- L3：38-52 格高差深渊裂谷 + 六角石柱林大厅 + 谷底岩浆暗河 ----
				double l3DwX = (noise2D(wx * 0.010D, wz * 0.010D, 0x3C01L) - 0.5D) * 42.0D;
				double l3DwZ = (noise2D(wx * 0.010D, wz * 0.010D, 0x3C02L) - 0.5D) * 42.0D;
				float n3A = noise2D((wx + l3DwX) * 0.0082D, (wz + l3DwZ) * 0.0082D, 0x3C03L);
				float n3B = noise2D((wx - l3DwZ * 0.8D) * 0.0115D + 43.0D, (wz + l3DwX * 0.8D) * 0.0115D - 61.0D, 0x3C04L);
				float hallL3 = noise2D((wx + l3DwX * 0.6D) * 0.0115D, (wz + l3DwZ * 0.6D) * 0.0115D, 0x3C05L) * 0.72F
						+ noise2D(wx * 0.028D, wz * 0.028D, 0x3C06L) * 0.28F;
				colL3SignedA[c]  = n3A * 2.0F - 1.0F;
				colL3SignedB[c]  = n3B * 2.0F - 1.0F;
				colL3HallMask[c] = hallL3;
				colL3Floor[c]    = 53.0F + noise2D(wx * 0.024D, wz * 0.024D, 0x3C07L) * 5.0F;
				colL3Ceil[c]     = 95.0F + noise2D(wx * 0.020D, wz * 0.020D, 0x3C08L) * 11.0F;
				colL3Bridge[c]   = noise2D(wx * 0.048D, wz * 0.048D, 0x3C09L);

				// ---- L4：起伏地幔穹顶（Y=39..47，留足 ≥3 格实心岩板承托 L3 岩浆河） + 火山黑曜石岛链 ----
				float domeLow  = noise2D(wx * 0.015D, wz * 0.015D, 0xC052L);
				float domeHigh = noise2D(wx * 0.042D, wz * 0.042D, 0xC053L);
				colL4VaultCeil[c] = 39 + Math.round((domeLow * 0.70F + domeHigh * 0.30F) * 8.5F);
				colL4IslandMac[c] = noise2D(wx * 0.021D, wz * 0.021D, 0xC050L) * 0.66F
						+ noise2D(wx * 0.055D, wz * 0.055D, 0xC051L) * 0.34F;
			}
		}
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
	 * 落日七号全实心嵌岩保护包络：
	 * 返回 0.0F 表示处于母舰/钻头/尾锥核心实心护壳内（严禁雕刻）；
	 * 返回 0..1 表示向外 6 格平滑过渡衰减，避免断层切出直愣愣的方块盒面。
	 */
	private static float sunset7CarveFactor(int wx, int y, int wz) {
		int dx = 0;
		if(wx < -32) dx = -32 - wx;
		else if(wx > 38) dx = wx - 38;

		int dz = 0;
		if(wz < -18) dz = -18 - wz;
		else if(wz > 18) dz = wz - 18;

		int dy = 0;
		if(y < 188) dy = 188 - y;
		else if(y > 224) dy = y - 224;

		int dist = Math.max(dx, Math.max(dz, dy));
		if(dist <= 0) return 0.0F;
		if(dist >= 6) return 1.0F;
		return dist / 6.0F;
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
		sampleColumnFields(baseX, baseZ);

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

		// 半数 HBM 原版复用岩层（石灰石 / 多孔石）
		Block hbmLimestone  = com.hbm.blocks.ModBlocks.stone_resource != null ? com.hbm.blocks.ModBlocks.stone_resource : evaporite;
		byte  limestoneMeta = com.hbm.blocks.ModBlocks.stone_resource != null
				? (byte) com.hbm.blocks.BlockEnums.EnumStoneType.LIMESTONE.ordinal() : 0;
		Block hbmPorous     = com.hbm.blocks.ModBlocks.stone_porous != null ? com.hbm.blocks.ModBlocks.stone_porous : vesicularRock;

		Block subCluster    = CoreboundBlocks.sublimate_cluster;
		Block ringSpire     = CoreboundBlocks.ringwoodite_spire;
		Block shaleSpike    = CoreboundBlocks.shale_spike;
		Block emberSpire    = CoreboundBlocks.ember_spire;

		// =====================================================================
		// Pass 1：全实心四层地心岩体基底（含水平亚区、倾斜层理波、斜切侵入岩墙）
		// =====================================================================
		for(int lx = 0; lx < 16; lx++) {
			int wx = baseX + lx;
			int gx = lx >> 2;
			float fx = (lx & 3) * 0.25F;

			for(int lz = 0; lz < 16; lz++) {
				int wz = baseZ + lz;
				int gz = lz >> 2;
				float fz = (lz & 3) * 0.25F;
				int c = (lx << 4) | lz;
				int colOffset = (lx << 12) | (lz << 8);

				int bndL1L2 = colBnd12[c];
				int bndL2L3 = colBnd23[c];
				int bndL3L4 = colBnd34[c];
				float zone1 = colZone1[c];
				float zone2 = colZone2[c];
				float zone3 = colZone3[c];
				float zone4 = colZone4[c];
				float strataPhase = colStrataPhase[c];
				float dikeBase = colDikeBase[c];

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
					float band = (float) Math.sin((y + strataPhase + (oreVal - 0.5F) * 9.0F) * 0.34F);
					boolean isDike = Math.abs(dikeBase + (y - 128) * 0.00055F) < 0.017F;
					float zFeather = (oreVal - 0.5F) * 0.08F + jitter * 0.06F;

					if(layer == 1) {
						int sub = classifySubZone(zone1 + zFeather);
						if(isDike) {
							blocks[idx] = (oreFeather > 0.68F && sub == 2) ? silicateSlag
									: ((sub == 0) ? evaporite : sublimateRock);
						} else if(sub == 0) {
							if(oreFeather < 0.20F) {
								blocks[idx] = sublimateRock;
							} else if(band > 0.24F && oreFeather < 0.72F) {
								blocks[idx] = hbmLimestone;
								metas[idx] = limestoneMeta;
							} else if(band < -0.28F) {
								blocks[idx] = vesicularRock;
							} else {
								blocks[idx] = evaporite;
							}
						} else if(sub == 2) {
							if(oreFeather > 0.86F && band < -0.35F) {
								blocks[idx] = silicateSlag;
							} else if(band > 0.56F && oreFeather < 0.48F) {
								blocks[idx] = hbmPorous;
							} else if(band > 0.24F) {
								blocks[idx] = vesicularRock;
							} else if(oreFeather > 0.83F) {
								blocks[idx] = evaporite;
							} else {
								blocks[idx] = sublimateRock;
							}
						} else {
							if(oreFeather > 0.77F || (band > 0.74F && oreFeather > 0.48F)) {
								blocks[idx] = evaporite;
							} else if(band > 0.36F && band <= 0.74F && oreFeather > 0.32F && oreFeather < 0.68F) {
								blocks[idx] = hbmPorous;
							} else if(band < -0.46F && band >= -0.76F && oreFeather > 0.54F) {
								blocks[idx] = hbmLimestone;
								metas[idx] = limestoneMeta;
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
							if(oreFeather > 0.76F) {
								blocks[idx] = ringCrystal;
							} else if(band < 0.08F) {
								blocks[idx] = silicateSlag;
							} else {
								blocks[idx] = ringRock;
							}
						} else {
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
							if(oreFeather > 0.82F) {
								blocks[idx] = volcCrystal;
							} else if(band < -0.18F || oreFeather < 0.30F) {
								blocks[idx] = stressObs;
							} else {
								blocks[idx] = mantleBasalt;
							}
						} else if(sub == 2) {
							if(oreFeather > 0.71F || (band > 0.35F && oreFeather > 0.50F)) {
								blocks[idx] = volcCrystal;
							} else if(band < -0.62F) {
								blocks[idx] = silicateSlag;
							} else {
								blocks[idx] = mantleBasalt;
							}
						} else {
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

		// =====================================================================
		// Pass 2：四大宏观地质层各自截然不同的空间雕刻
		// =====================================================================
		carveL1TectonicFaultRifts(blocks, metas, baseX, baseZ, ceilBedrock, coreBedrock);
		carveL2MegacrystalCaverns(blocks, baseX, baseZ, ceilBedrock, coreBedrock);
		carveL3AbyssalCanyonsAndRivers(blocks, baseX, baseZ, ceilBedrock, coreBedrock);
		carveL4OuterCoreSeaAndVault(blocks, baseX, baseZ, ceilBedrock, coreBedrock);

		// =====================================================================
		// Pass 3：稀有跨层构造螺旋天坑（每 ~180–240 格一座，直通下层奇观视野）
		// =====================================================================
		carveInterLayerSinkholes(blocks, metas, baseX, baseZ, ceilBedrock, coreBedrock);

		// =====================================================================
		// Pass 4：四层专属方块级宏大地标塑形（严格扎根于实心底板/顶板，零悬空）
		// =====================================================================
		sculptL1RiftFeatures(blocks, metas, baseX, baseZ, ceilBedrock, coreBedrock);
		sculptL2NaicaCrystalBeams(blocks, baseX, baseZ, ceilBedrock, coreBedrock);
		sculptL2HydrothermalTerracesAndVents(blocks, baseX, baseZ, ceilBedrock, coreBedrock);
		sculptL3PillarsAndBridges(blocks, baseX, baseZ, ceilBedrock, coreBedrock);
		sculptL4MantleStalactites(blocks, baseX, baseZ, ceilBedrock, coreBedrock);
		generateL4SurfaceCrystalIslands(blocks, baseX, baseZ);

		// =====================================================================
		// Pass 5：崖壁暴露矿脉富集 + L4 海底地核裂隙 + 四层克制微地貌点缀
		// =====================================================================
		enrichWallsAndMicroDecor(blocks, metas, baseX, baseZ,
				vesicularRock, sublimateRock, ringRock, ringCrystal, silicateSlag,
				shale, heavyVein, pitchVein, coreBedrock,
				subCluster, ringSpire, shaleSpike, emberSpire);

		Chunk chunk = new Chunk(worldObj, blocks, metas, chunkX, chunkZ);
		byte[] biomeArray = chunk.getBiomeArray();
		byte desertId = (byte) BiomeGenBase.desert.biomeID;
		for(int i = 0; i < biomeArray.length; i++) {
			biomeArray[i] = desertId;
		}
		chunk.generateSkylightMap();
		return chunk;
	}

	// =========================================================================
	// L1：倾斜构造断层峡谷网 + 原点南侧破壁主裂谷（目标开放率 ~12–18%）
	// =========================================================================

	private void carveL1TectonicFaultRifts(Block[] blocks, byte[] metas, int baseX, int baseZ,
			Block ceilBedrock, Block coreBedrock) {
		for(int lx = 0; lx < 16; lx++) {
			int wx = baseX + lx;
			int gx = lx >> 2;
			float fx = (lx & 3) * 0.25F;

			// 原点南侧「破壁初见」确定性主断层裂谷中心线（Z ≈ 32..36，玩家从 Z=+7 气闸向南挖 ~15 格即破入 30 格深峡谷）
			boolean nearSpawnRiftX = (wx >= -145 && wx <= 145);
			float spawnRiftZ = nearSpawnRiftX
					? (33.0F + (float) Math.sin(wx * 0.032D) * 4.2F + (float) Math.cos(wx * 0.071D) * 2.1F)
					: 0.0F;
			float spawnRiftEndFade = nearSpawnRiftX
					? (1.0F - smoothstep(95.0F, 145.0F, Math.abs(wx)))
					: 0.0F;

			for(int lz = 0; lz < 16; lz++) {
				int wz = baseZ + lz;
				int gz = lz >> 2;
				float fz = (lz & 3) * 0.25F;
				int c = (lx << 4) | lz;
				int col = (lx << 12) | (lz << 8);

				float sA    = colL1SignedA[c];
				float sB    = colL1SignedB[c];
				float f1    = colL1Floor[c];
				float c1    = colL1Ceil[c];
				float mid1  = (f1 + c1) * 0.5F;
				float half1 = Math.max(10.0F, (c1 - f1) * 0.5F);
				float tilt  = colL1Tilt[c];

				// 快速列剔除：如果远离所有断层与破壁裂谷，直接跳过整列（极速）
				float spawnDistZ = nearSpawnRiftX ? (wz - spawnRiftZ) : 999.0F;
				boolean maySpawnRift = (spawnRiftEndFade > 0.02F && Math.abs(spawnDistZ) < 13.0F);
				if(!maySpawnRift && Math.abs(sA) > 0.36F && Math.abs(sB) > 0.28F) continue;

				int yStart = Math.max(colBnd12[c] + 3, 178);
				int yEnd   = 247;

				for(int y = yStart; y <= yEnd; y++) {
					int idx = col | y;
					Block cur = blocks[idx];
					if(cur == ceilBedrock || cur == coreBedrock) continue;

					float guard = sunset7CarveFactor(wx, y, wz);
					if(guard <= 0.001F) continue;

					int gy = y >> 2;
					float fy = (y & 3) * 0.25F;
					float w = trilinear(coarseWarp, gx, gy, gz, fx, fy, fz);
					float warp = (w - 0.5F) * 0.065F;

					boolean carve = false;

					// 1) 主构造断层裂谷（倾斜剪切面 + 非对称阶梯悬壁）
					float ynA = (y - mid1) / half1;
					if(Math.abs(ynA) < 1.05F) {
						float shearA = sA + (y - mid1) * tilt + warp;
						// 右盘（上盘）切出锐利 5 格步进阶梯岩架，左盘（下盘）保持悬挑陡壁
						float stepBench = (shearA > 0.0F) ? (floorInt((y - f1) / 5.0D) * 0.011F) : 0.0F;
						// 顶部收尖、中下部宽敞的裂谷剖面
						float vProfile = 1.0F - ynA * ynA * (ynA > 0.0F ? 0.78F : 0.52F);
						float halfW = (0.148F * vProfile + stepBench) * guard;
						if(Math.abs(shearA) < halfW) {
							carve = true;
						}
					}

					// 2) 次级交叉剪切裂隙（形成 T 字交叉口与错层通道）
					if(!carve) {
						float midB = mid1 + 4.0F;
						float halfB = half1 * 0.78F;
						float ynB = (y - midB) / halfB;
						if(Math.abs(ynB) < 1.0F) {
							float shearB = sB - (y - midB) * (tilt * 0.85F) + warp * 0.9F;
							float vProfileB = 1.0F - ynB * ynB * 0.68F;
							float halfWB = 0.112F * vProfileB * guard;
							if(Math.abs(shearB) < halfWB) {
								carve = true;
							}
						}
					}

					// 3) 原点南侧确定性破壁断层主裂谷（保证绝不与落日七号重叠，挖穿南墙即豁然开朗）
					if(!carve && maySpawnRift) {
						float sMidY = 207.0F + (float) Math.sin(wx * 0.045D) * 3.0F;
						float sHalfY = 16.5F * spawnRiftEndFade;
						float syn = (y - sMidY) / Math.max(4.0F, sHalfY);
						if(Math.abs(syn) < 1.0F) {
							float tiltedDist = spawnDistZ - (y - sMidY) * 0.22F + (w - 0.5F) * 3.2F;
							float stepLedge = (tiltedDist > 0.0F) ? (floorInt((y - (sMidY - sHalfY)) / 5.0D) * 0.65F) : 0.0F;
							float prof = 1.0F - syn * syn * (syn > 0.0F ? 0.76F : 0.45F);
							float halfWidthBlocks = (5.8F * prof + stepLedge) * spawnRiftEndFade * guard;
							if(Math.abs(tiltedDist) < halfWidthBlocks) {
								carve = true;
							}
						}
					}

					if(carve) {
						blocks[idx] = null;
						metas[idx] = 0;
					}
				}
			}
		}
	}

	/**
	 * L1 断层峡谷 3D 地标：
	 * <ul>
	 *   <li>天然卡楔岩桥（悬于断层峡谷中段 10–16 格高空的 2–4 格厚天然岩石拱桥）；</li>
	 *   <li>崩塌碎石斜坡（断层崖脚自然堆积的阶梯碎石楔，混入多孔石与石灰石碎块）；</li>
	 *   <li>成块吊挂的蒸发盐/石灰石/凝华钟乳石柱（3–9 格长，宽底收尖，彻底告别纯贴片）。</li>
	 * </ul>
	 */
	private void sculptL1RiftFeatures(Block[] blocks, byte[] metas, int baseX, int baseZ,
			Block ceilBedrock, Block coreBedrock) {
		Block ves  = CoreboundBlocks.vesicular_rock != null ? CoreboundBlocks.vesicular_rock : Blocks.stone;
		Block evap = CoreboundBlocks.evaporite_rock != null ? CoreboundBlocks.evaporite_rock : ves;
		Block subl = CoreboundBlocks.sublimate_rock != null ? CoreboundBlocks.sublimate_rock : ves;
		Block hbmLimestone = com.hbm.blocks.ModBlocks.stone_resource != null ? com.hbm.blocks.ModBlocks.stone_resource : evap;
		byte  limestoneMeta = com.hbm.blocks.ModBlocks.stone_resource != null
				? (byte) com.hbm.blocks.BlockEnums.EnumStoneType.LIMESTONE.ordinal() : 0;
		Block hbmPorous = com.hbm.blocks.ModBlocks.stone_porous != null ? com.hbm.blocks.ModBlocks.stone_porous : ves;

		for(int lx = 0; lx < 16; lx++) {
			int wx = baseX + lx;
			for(int lz = 0; lz < 16; lz++) {
				int wz = baseZ + lz;
				int c = (lx << 4) | lz;
				int col = (lx << 12) | (lz << 8);

				int yStart = Math.max(colBnd12[c] + 3, 178);
				int floorY = findFirstFloorInRange(blocks, col, yStart, 236);
				if(floorY < 0) continue;
				int ceilY = findCeilingAbove(blocks, col, floorY + 1, 248);
				int headroom = ceilY - floorY - 1;
				if(headroom < 6) continue;

				int sub = classifySubZone(colZone1[c]);
				Block body   = (sub == 0) ? evap : ((sub == 2) ? subl : ves);
				Block accent = (sub == 0) ? ves  : evap;

				// 1) 天然卡楔岩桥（按 2D 带状噪声在峡谷局部横架 2~3 格厚粗粝岩桥）
				float br = colL1Bridge[c];
				if(br > 0.79F && headroom >= 14) {
					int bridgeY = floorY + 9 + (int) ((br - 0.79F) * 28.0F);
					if(bridgeY < ceilY - 5) {
						int thick = (br > 0.86F) ? 3 : 2;
						for(int dy = 0; dy < thick && (bridgeY + dy) < ceilY - 3; dy++) {
							int y = bridgeY + dy;
							if(blocks[col | y] == null) {
								blocks[col | y] = (hash3(wx, y, wz, 0x1B01L) < 0.30F) ? accent : body;
							}
						}
					}
				}

				// 2) 崖脚崩塌碎石斜坡（断层边缘 2~5 格高的自然碎石堆，让谷底充满层次感）
				float wallProx = Math.min(Math.abs(colL1SignedA[c]), Math.abs(colL1SignedB[c]));
				float talusNoise = noise2D(wx * 0.14D, wz * 0.14D, 0x1B02L);
				if(wallProx > 0.060F && talusNoise > 0.56F && headroom >= 8) {
					int talusH = 1 + (int) ((talusNoise - 0.56F) * 10.0F);
					talusH = Math.min(talusH, Math.min(5, headroom - 5));
					for(int dy = 1; dy <= talusH; dy++) {
						int y = floorY + dy;
						if(blocks[col | y] == null) {
							float rTalus = hash3(wx, y, wz, 0x1B03L);
							if(rTalus < 0.38F) {
								blocks[col | y] = hbmPorous;
								metas[col | y] = 0;
							} else if(sub == 0 && rTalus < 0.68F) {
								blocks[col | y] = hbmLimestone;
								metas[col | y] = limestoneMeta;
							} else {
								blocks[col | y] = (rTalus < 0.80F) ? accent : body;
								metas[col | y] = 0;
							}
						}
					}
				}

				// 3) 成块吊挂蒸发盐/石灰石/凝华钟乳石（顶板高频尖峰集群，长 3~9 格，严格连顶）
				if(headroom >= 11 && blocks[col | ceilY] != ceilBedrock) {
					float stal = noise2D(wx * 0.27D, wz * 0.27D, 0x1B04L);
					if(stal > 0.72F) {
						float t = (stal - 0.72F) / 0.28F;
						int len = 2 + Math.round(t * t * 7.5F);
						len = Math.min(len, headroom - 5);
						for(int dy = 1; dy <= len; dy++) {
							int y = ceilY - dy;
							if(blocks[col | y] == null) {
								float rStal = hash3(wx, y, wz, 0x1B05L);
								if(sub == 0 && dy <= 2 && rStal < 0.45F) {
									blocks[col | y] = hbmLimestone;
									metas[col | y] = limestoneMeta;
								} else {
									blocks[col | y] = (dy == len || rStal < 0.55F) ? evap : subl;
									metas[col | y] = 0;
								}
							}
						}
					}
				}
			}
		}
	}

	// =========================================================================
	// L2：连片奈卡巨晶穹厅 + 连通长廊（目标开放率 ~30–38%，零原版水潭）
	// =========================================================================

	private void carveL2MegacrystalCaverns(Block[] blocks, int baseX, int baseZ,
			Block ceilBedrock, Block coreBedrock) {
		for(int lx = 0; lx < 16; lx++) {
			int wx = baseX + lx;
			int gx = lx >> 2;
			float fx = (lx & 3) * 0.25F;

			for(int lz = 0; lz < 16; lz++) {
				int wz = baseZ + lz;
				int gz = lz >> 2;
				float fz = (lz & 3) * 0.25F;
				int c = (lx << 4) | lz;
				int col = (lx << 12) | (lz << 8);

				float hallMask = colL2HallMask[c];
				float galDist  = Math.abs(colL2Gallery[c]);
				float f2       = colL2Floor[c];
				float c2       = colL2Ceil[c];
				float mid2     = (f2 + c2) * 0.5F;
				float half2    = Math.max(12.0F, (c2 - f2) * 0.5F);

				int yStart = Math.max(colBnd23[c] + 3, 112);
				int yEnd   = Math.min(colBnd12[c] - 4, 171);
				if(yStart > yEnd) continue;

				// 宽阔巨晶穹厅区 vs 连通长廊区
				boolean inGallery = (galDist < 0.175F);
				if(hallMask < 0.28F && !inGallery) continue;

				for(int y = yStart; y <= yEnd; y++) {
					int idx = col | y;
					Block cur = blocks[idx];
					if(cur == ceilBedrock || cur == coreBedrock) continue;

					int gy = y >> 2;
					float fy = (y & 3) * 0.25F;
					float cav  = trilinear(coarseCavern, gx, gy, gz, fx, fy, fz);
					float warp = trilinear(coarseWarp,   gx, gy, gz, fx, fy, fz);

					float yn = (y - mid2) / half2;
					boolean carve = false;

					// 1) 主体连片巨晶穹厅（4-8 区块宽、30-46 格高大穹窿，底板平缓微起伏、顶部拱形）
					if(Math.abs(yn) < 1.08F && hallMask >= 0.28F) {
						// 底板压平便于铺设熔渣台地与黑烟囱群，顶板圆拱高耸
						float yPenalty = (yn < 0.0F) ? (yn * yn * yn * yn * 0.48F) : (yn * yn * 0.36F);
						float density = cav * 0.58F + hallMask * 0.62F + (warp - 0.5F) * 0.14F - yPenalty;
						if(density > 0.465F) {
							carve = true;
						}
					}

					// 2) 贯通各巨晶穹厅的弯曲主长廊（高 16~22 格、宽 12~18 格，保证天然连片可探索）
					if(!carve && inGallery) {
						float gMid = mid2 - 4.0F;
						float gHalf = 11.0F;
						float gyn = (y - gMid) / gHalf;
						if(Math.abs(gyn) < 1.0F) {
							float gRad = 0.168F * (1.0F - gyn * gyn * 0.70F) + (warp - 0.5F) * 0.035F;
							if(galDist < gRad) {
								carve = true;
							}
						}
					}

					if(carve) {
						blocks[idx] = null;
					}
				}
			}
		}
	}

	/**
	 * L2 奈卡巨晶梁（3–5 格粗、25–45 格长斜插发光含水林伍德石巨柱）：
	 * 每根巨晶梁数学端点均从 Y=108（实心底岩）斜贯至 Y=175（实心顶岩），且仅在已掏空的 L2 空气腔内生成晶块，
	 * 从而 100% 保证每一根出现在穹厅里的巨晶梁两端均牢牢扎进实心岩体，绝无悬空断晶！
	 */
	private void sculptL2NaicaCrystalBeams(Block[] blocks, int baseX, int baseZ,
			Block ceilBedrock, Block coreBedrock) {
		Block crystal  = CoreboundBlocks.ringwoodite_crystal != null ? CoreboundBlocks.ringwoodite_crystal : Blocks.stone;
		Block host     = CoreboundBlocks.ringwoodite_rock != null ? CoreboundBlocks.ringwoodite_rock : crystal;
		Block veinRock = CoreboundBlocks.ringwoodite_vein_rock != null ? CoreboundBlocks.ringwoodite_vein_rock : host;

		int reach = 34;
		int minCx = floorInt((baseX - reach) / (double) BEAM_CELL);
		int maxCx = floorInt((baseX + 15 + reach) / (double) BEAM_CELL);
		int minCz = floorInt((baseZ - reach) / (double) BEAM_CELL);
		int maxCz = floorInt((baseZ + 15 + reach) / (double) BEAM_CELL);

		for(int cx = minCx; cx <= maxCx; cx++) {
			for(int cz = minCz; cz <= maxCz; cz++) {
				// 约 78% 单元布设巨晶梁组（每组 2~3 根交错斜插）
				if(hash2(cx, cz, 0x2C01L) > 0.78F) continue;
				int count = 2 + (hash2(cx, cz, 0x2C02L) < 0.45F ? 1 : 0);

				for(int k = 0; k < count; k++) {
					long salt = 0x2C10L + k * 97L;
					float mx = cx * BEAM_CELL + 8.0F + hash2(cx, cz, salt + 1L) * (BEAM_CELL - 16.0F);
					float mz = cz * BEAM_CELL + 8.0F + hash2(cx, cz, salt + 2L) * (BEAM_CELL - 16.0F);
					float angle = hash2(cx, cz, salt + 3L) * 6.283185F;
					// 水平跨度 22~34 格配合垂直 66 格（Y=108..174），形成极具视觉冲击力的 30°~48° 斜贯巨晶梁
					float halfSpanXZ = 16.0F + hash2(cx, cz, salt + 4L) * 12.0F;
					float rad = 1.65F + hash2(cx, cz, salt + 5L) * 0.80F; // 直径 3.3~4.9 格

					float dx = (float) Math.cos(angle) * halfSpanXZ;
					float dz = (float) Math.sin(angle) * halfSpanXZ;

					float ax = mx - dx, ay = 108.0F, az = mz - dz;
					float bx = mx + dx, by = 175.0F, bz = mz + dz;

					float minBx = Math.min(ax, bx) - rad - 1.0F;
					float maxBx = Math.max(ax, bx) + rad + 1.0F;
					float minBz = Math.min(az, bz) - rad - 1.0F;
					float maxBz = Math.max(az, bz) + rad + 1.0F;

					int x0 = Math.max(baseX, floorInt(minBx));
					int x1 = Math.min(baseX + 15, (int) Math.ceil(maxBx));
					int z0 = Math.max(baseZ, floorInt(minBz));
					int z1 = Math.min(baseZ + 15, (int) Math.ceil(maxBz));
					if(x0 > x1 || z0 > z1) continue;

					float radSq = rad * rad;
					float coreRadSq = (rad * 0.68F) * (rad * 0.68F);
					float haloRadSq = (rad + 1.35F) * (rad + 1.35F);

					for(int wx = x0; wx <= x1; wx++) {
						int lx = wx - baseX;
						for(int wz = z0; wz <= z1; wz++) {
							int lz = wz - baseZ;
							// 先做 2D 到线段水平投影距离剔除，跳过 90% 无关列
							float d2xz = distSqPointToSegment2D(wx, wz, ax, az, bx, bz);
							if(d2xz > haloRadSq + 0.5F) continue;

							int col = (lx << 12) | (lz << 8);
							// 计算当前列在线段上的投影高度，只扫描梁身附近 ±10 格 Y 区间（极快）
							float segLen2D = (bx - ax) * (bx - ax) + (bz - az) * (bz - az);
							float tProj = segLen2D > 1.0E-4F
									? clamp01(((wx - ax) * (bx - ax) + (wz - az) * (bz - az)) / segLen2D)
									: 0.5F;
							int yEst = Math.round(ay + (by - ay) * tProj);
							int y0 = Math.max(111, yEst - 9);
							int y1 = Math.min(172, yEst + 9);

							for(int wy = y0; wy <= y1; wy++) {
								int idx = col | wy;
								Block cur = blocks[idx];
								if(cur == null) {
									float d2 = distSqPointToSegment(wx, wy, wz, ax, ay, az, bx, by, bz);
									if(d2 <= radSq) {
										// 棱柱式芯亮边暗质感：芯部 100% 发光含水林伍德石，外棱伴生幽光林伍德晶脉岩形成晶体棱面感
										blocks[idx] = (d2 <= coreRadSq || hash3(wx, wy, wz, 0x2C99L) < 0.72F) ? crystal : veinRock;
									}
								} else if(cur == host) {
									// 巨晶梁扎根实心岩壁处晕染出幽光林伍德晶脉岩过渡圈
									float d2 = distSqPointToSegment(wx, wy, wz, ax, ay, az, bx, by, bz);
									if(d2 <= haloRadSq && hash3(wx, wy, wz, 0x2C9AL) < 0.75F) {
										blocks[idx] = veinRock;
									}
								}
							}
						}
					}
				}
			}
		}
	}

	/**
	 * L2 阶梯状热液硅华台地 + 炽热硅盐熔渣核心 + 8–16 格高收尖黑烟囱塔群（纯干热超临界地质，绝无原版水潭）。
	 */
	private void sculptL2HydrothermalTerracesAndVents(Block[] blocks, int baseX, int baseZ,
			Block ceilBedrock, Block coreBedrock) {
		Block slag    = CoreboundBlocks.silicate_slag != null ? CoreboundBlocks.silicate_slag : Blocks.stone;
		Block sinter  = CoreboundBlocks.sinter_terrace != null ? CoreboundBlocks.sinter_terrace : slag;
		Block ringC   = CoreboundBlocks.ringwoodite_crystal != null ? CoreboundBlocks.ringwoodite_crystal : slag;
		Block vent    = CoreboundBlocks.supercritical_vent;

		// A) 阶梯状干式热液硅华/熔渣台地（外缘温润象牙白热液硅华阶岩，高温核心铺炽热硅盐熔渣，台缘偶嵌含水林伍德石）
		for(int lx = 0; lx < 16; lx++) {
			int wx = baseX + lx;
			for(int lz = 0; lz < 16; lz++) {
				int wz = baseZ + lz;
				int c = (lx << 4) | lz;
				if(colZone2[c] < 0.38F) continue;

				int col = (lx << 12) | (lz << 8);
				int yStart = Math.max(colBnd23[c] + 3, 112);
				int floorY = findFirstFloorInRange(blocks, col, yStart, 152);
				if(floorY < 0) continue;
				int ceilY = findCeilingAbove(blocks, col, floorY + 1, 172);
				int headroom = ceilY - floorY - 1;
				if(headroom < 8) continue;

				float terrWave = noise2D(wx * 0.095D, wz * 0.095D, 0x2D01L);
				int stepH = (int) ((colZone2[c] - 0.38F) * 6.0F + terrWave * 2.2F);
				stepH = Math.min(stepH, Math.min(3, headroom - 6));

				boolean isSinterStep = (colZone2[c] < 0.56F || terrWave > 0.48F);
				Block terraceMat = isSinterStep ? sinter : slag;
				blocks[col | floorY] = terraceMat;
				for(int dy = 1; dy <= stepH; dy++) {
					int y = floorY + dy;
					if(blocks[col | y] == null) {
						boolean isRim = (dy == stepH && hash2(wx, wz, 0x2D02L) < 0.14F);
						blocks[col | y] = isRim ? ringC : terraceMat;
					}
				}
			}
		}

		// B) 8–16 格高收尖黑烟囱塔群（热液硅华阶岩外裙 → 熔渣基座 → 十字收腰 → 1×1 高耸喷口柱）
		if(vent == null) return;
		int reach = 11;
		int minCx = floorInt((baseX - reach) / (double) VENT_CELL);
		int maxCx = floorInt((baseX + 15 + reach) / (double) VENT_CELL);
		int minCz = floorInt((baseZ - reach) / (double) VENT_CELL);
		int maxCz = floorInt((baseZ + 15 + reach) / (double) VENT_CELL);

		for(int cx = minCx; cx <= maxCx; cx++) {
			for(int cz = minCz; cz <= maxCz; cz++) {
				if(hash2(cx, cz, 0x2E01L) > 0.52F) continue;
				int clusterX = cx * VENT_CELL + 8 + (int) (hash2(cx, cz, 0x2E02L) * (VENT_CELL - 16));
				int clusterZ = cz * VENT_CELL + 8 + (int) (hash2(cx, cz, 0x2E03L) * (VENT_CELL - 16));
				int towerCount = 2 + (int) (hash2(cx, cz, 0x2E04L) * 2.5F); // 2~4 座高低错落塔群

				for(int k = 0; k < towerCount; k++) {
					float ang = hash2(cx + k, cz, 0x2E05L) * 6.283185F;
					float dist = (k == 0) ? 0.0F : (3.5F + hash2(cx, cz + k, 0x2E06L) * 4.5F);
					int tx = Math.round(clusterX + (float) Math.cos(ang) * dist);
					int tz = Math.round(clusterZ + (float) Math.sin(ang) * dist);
					int wantH = (k == 0 ? 11 : 8) + (int) (hash2(cx + k, cz - k, 0x2E07L) * 6.0F); // 主塔 11~16 格，副塔 8~13 格

					int x0 = Math.max(baseX, tx - 3);
					int x1 = Math.min(baseX + 15, tx + 3);
					int z0 = Math.max(baseZ, tz - 3);
					int z1 = Math.min(baseZ + 15, tz + 3);
					if(x0 > x1 || z0 > z1) continue;

					for(int wx = x0; wx <= x1; wx++) {
						int lx = wx - baseX;
						int dx = wx - tx;
						for(int wz = z0; wz <= z1; wz++) {
							int lz = wz - baseZ;
							int dz = wz - tz;
							int d2 = dx * dx + dz * dz;
							if(d2 > 10) continue; // 含热液硅华阶岩外裙的 7×7 阶梯基座

							int col = (lx << 12) | (lz << 8);
							int floorY = findFirstFloorInRange(blocks, col, 112, 152);
							if(floorY < 0 || blocks[col | floorY] == ceilBedrock || blocks[col | floorY] == coreBedrock) continue;
							int ceilY = findCeilingAbove(blocks, col, floorY + 1, 172);
							int headroom = ceilY - floorY - 1;
							if(headroom < 11) continue;

							int maxTop = Math.min(170, ceilY - 3);
							int h = Math.min(wantH, maxTop - floorY);
							if(h < 6) continue;

							if(d2 == 0) {
								// 中心烟囱核心直冲塔顶
								for(int dy = 0; dy <= h; dy++) {
									blocks[col | (floorY + dy)] = vent;
								}
							} else if(d2 == 1) {
								// 十字收腰护壁（高度约主塔 45%~60%）
								int shoulderH = Math.max(2, (int) (h * (0.42F + hash2(wx, wz, 0x2E09L) * 0.18F)));
								blocks[col | floorY] = slag;
								for(int dy = 1; dy <= shoulderH; dy++) {
									blocks[col | (floorY + dy)] = (dy <= 2 && hash3(wx, floorY + dy, wz, 0x2E0AL) < 0.45F) ? slag : vent;
								}
							} else if(d2 == 2) {
								// 四角宽熔渣裙座（2~3 格高稳固踏板）
								int skirtH = 1 + (hash2(wx, wz, 0x2E0BL) < 0.65F ? 1 : 0);
								blocks[col | floorY] = slag;
								for(int dy = 1; dy <= skirtH; dy++) {
									blocks[col | (floorY + dy)] = slag;
								}
							} else if(d2 <= 5) {
								// 中环：明暗交错的干式热液硅华阶岩与熔渣结壳台阶
								blocks[col | floorY] = (hash2(wx, wz, 0x2E0CL) < 0.72F) ? sinter : slag;
								if(hash2(wx, wz, 0x2E0DL) < 0.55F && blocks[col | (floorY + 1)] == null) {
									blocks[col | (floorY + 1)] = sinter;
								}
							} else {
								// 外环：象牙白热液硅华阶岩矿化沉积台缘
								if(hash2(wx, wz, 0x2E0EL) < 0.70F) {
									blocks[col | floorY] = sinter;
								}
							}
						}
					}
				}
			}
		}
	}

	// =========================================================================
	// L3：38–52 格高差深渊裂谷 + 六角石柱大厅 + 谷底岩浆暗河（目标开放率 ~35–42%）
	// =========================================================================

	private void carveL3AbyssalCanyonsAndRivers(Block[] blocks, int baseX, int baseZ,
			Block ceilBedrock, Block coreBedrock) {
		Block basalt  = CoreboundBlocks.mantle_basalt != null ? CoreboundBlocks.mantle_basalt : Blocks.stone;
		Block slag    = CoreboundBlocks.silicate_slag != null ? CoreboundBlocks.silicate_slag : basalt;
		Block cracked = CoreboundBlocks.cracked_magma_crust != null ? CoreboundBlocks.cracked_magma_crust : basalt;

		for(int lx = 0; lx < 16; lx++) {
			int wx = baseX + lx;
			int gx = lx >> 2;
			float fx = (lx & 3) * 0.25F;

			for(int lz = 0; lz < 16; lz++) {
				int wz = baseZ + lz;
				int gz = lz >> 2;
				float fz = (lz & 3) * 0.25F;
				int c = (lx << 4) | lz;
				int col = (lx << 12) | (lz << 8);

				float absA   = Math.abs(colL3SignedA[c]);
				float absB   = Math.abs(colL3SignedB[c]);
				float hall   = colL3HallMask[c];
				float f3     = colL3Floor[c];
				float c3     = colL3Ceil[c];
				float mid3   = (f3 + c3) * 0.5F;
				float half3  = Math.max(18.0F, (c3 - f3) * 0.5F);

				// 谷底岩浆暗河区（沿 L3 主裂谷最深轴线蜿蜒，Y=52..54 为静止 Blocks.lava）
				boolean inRiverChannel = (absA < 0.080F);
				boolean inRiverBank    = (!inRiverChannel && absA < 0.125F);
				boolean inCanyonA      = (absA < 0.21F);
				boolean inCanyonB      = (absB < 0.135F);
				boolean inHall         = (hall > 0.50F);

				if(!inCanyonA && !inCanyonB && !inHall) continue;

				int yStart = 51;
				int yEnd   = Math.min(colBnd23[c] - 3, 107);
				if(yStart > yEnd) continue;

				// 确保河床底板 Y=48..50 绝对实心，杜绝任何岩浆向下漏入 L4
				if(inRiverChannel || inRiverBank) {
					for(int by = 48; by <= 51; by++) {
						if(blocks[col | by] == null) blocks[col | by] = basalt;
					}
				}

				for(int y = yStart; y <= yEnd; y++) {
					int idx = col | y;
					Block cur = blocks[idx];
					if(cur == ceilBedrock || cur == coreBedrock) continue;

					int gy = y >> 2;
					float fy = (y & 3) * 0.25F;
					float warp = trilinear(coarseWarp, gx, gy, gz, fx, fy, fz);
					float cav  = trilinear(coarseCavern, gx, gy, gz, fx, fy, fz);

					// 垂直石墨页岩每隔 7 格一道锐利水平岩架，打造冷峻深渊陡崖剪影
					float cliffLedge = (float) Math.sin(y * 0.86F) * 0.015F;
					float yn = (y - mid3) / half3;
					boolean carve = false;

					// 1) 主深渊大峡谷（高达 40~52 格的垂直峭壁）
					if(inCanyonA && y >= 52 && y <= (int) c3) {
						float topTaper = (yn > 0.35F) ? ((yn - 0.35F) * (yn - 0.35F) * 0.34F) : 0.0F;
						float halfW = 0.175F - topTaper + cliffLedge + (warp - 0.5F) * 0.040F;
						if(absA < halfW) {
							carve = true;
						}
					}

					// 2) 次级垂直裂缝走廊
					if(!carve && inCanyonB && y >= (int) f3 && y <= (int) (c3 - 4.0F)) {
						float topTaper = (yn > 0.25F) ? ((yn - 0.25F) * (yn - 0.25F) * 0.30F) : 0.0F;
						float halfW = 0.112F - topTaper + cliffLedge + (warp - 0.5F) * 0.032F;
						if(absB < halfW) {
							carve = true;
						}
					}

					// 3) 宽阔六角石柱大厅（平底高顶，留待 Pass 4 竖立顶天立地玄武岩石柱阵）
					if(!carve && inHall && y >= (int) f3 && y <= (int) c3) {
						float yPen = (yn < 0.0F) ? (yn * yn * yn * yn * 0.50F) : (yn * yn * 0.42F);
						float dens = hall * 0.58F + cav * 0.50F + (warp - 0.5F) * 0.12F - yPen;
						if(dens > 0.585F) {
							carve = true;
						}
					}

					if(carve) {
						if(inRiverChannel && y <= L3_RIVER_LAVA_Y) {
							// 河道最深槽填入静止暗红岩浆（Blocks.lava），偶嵌安全可踩踏的龟裂炽痂岩半凝固熔壳踏石
							if(y == 51) {
								blocks[idx] = basalt;
							} else if(y == L3_RIVER_LAVA_Y && noise2D(wx * 0.21D, wz * 0.21D, 0x3D02L) > 0.76F) {
								blocks[idx] = cracked;
							} else {
								blocks[idx] = Blocks.lava;
							}
						} else if(inRiverBank && y <= L3_RIVER_LAVA_Y) {
							// 两侧 1~2 格宽阶梯河岸：主铺暗红微光龟裂炽痂岩，辅以熔渣与玄武岩，围堵岩浆零溢出
							if(y == L3_RIVER_LAVA_Y) {
								float rb = hash2(wx, wz, 0x3D01L);
								blocks[idx] = (rb < 0.66F) ? cracked : ((rb < 0.84F) ? slag : basalt);
							} else {
								blocks[idx] = basalt;
							}
						} else if(y <= L3_RIVER_LAVA_Y) {
							// 峡谷/大厅其余地面高于或齐平岩浆河岸（Y >= 55），邻近河岸自然过渡龟裂炽痂岩
							blocks[idx] = (y == L3_RIVER_LAVA_Y && absA < 0.165F && hash2(wx, wz, 0x3D03L) < 0.42F)
									? cracked : basalt;
						} else {
							blocks[idx] = null;
						}
					}
				}
			}
		}
	}

	/**
	 * L3 宏大地标：
	 * <ul>
	 *   <li><b>3–5 格粗顶天立地六角/棱柱玄武岩与石墨石柱林</b>（带底座扩脚与顶部柱头，部分断成阶梯残柱）；</li>
	 *   <li><b>高悬约 18–24 格的倾斜天然断层石桥</b>（横跨深渊岩浆暗河上空）。</li>
	 * </ul>
	 */
	private void sculptL3PillarsAndBridges(Block[] blocks, int baseX, int baseZ,
			Block ceilBedrock, Block coreBedrock) {
		Block basalt    = CoreboundBlocks.mantle_basalt != null ? CoreboundBlocks.mantle_basalt : Blocks.stone;
		Block hbmBasalt = com.hbm.blocks.ModBlocks.basalt != null ? com.hbm.blocks.ModBlocks.basalt : basalt;
		Block shale     = CoreboundBlocks.graphite_shale != null ? CoreboundBlocks.graphite_shale : basalt;
		Block obs       = CoreboundBlocks.stress_obsidian != null ? CoreboundBlocks.stress_obsidian : basalt;
		Block heavy     = CoreboundBlocks.heavy_metal_vein != null ? CoreboundBlocks.heavy_metal_vein : shale;
		Block pitch     = CoreboundBlocks.pitchblende_vein != null ? CoreboundBlocks.pitchblende_vein : shale;

		for(int lx = 0; lx < 16; lx++) {
			int wx = baseX + lx;
			for(int lz = 0; lz < 16; lz++) {
				int wz = baseZ + lz;
				int c = (lx << 4) | lz;
				int col = (lx << 12) | (lz << 8);

				float absA = Math.abs(colL3SignedA[c]);
				int sub = classifySubZone(colZone3[c]);

				// 1) 交错准六边形大石柱林（间距 14×12，有机抖动 ±2 格，绝不堵死岩浆主河道）
				if(absA >= 0.125F) {
					int rowZ = floorInt(wz / 12.0D);
					int shiftX = (rowZ & 1) == 0 ? 0 : 7;
					int colX = floorInt((wx + shiftX) / 14.0D);

					float pRoll = hash2(colX, rowZ, 0x3E01L);
					if(pRoll > 0.42F) { // ~58% 网格点生成巨型石柱
						int px = colX * 14 - shiftX + 5 + (int) (hash2(colX, rowZ, 0x3E02L) * 4.0F);
						int pz = rowZ * 12 + 4 + (int) (hash2(colX, rowZ, 0x3E03L) * 4.0F);
						int dx = Math.abs(wx - px);
						int dz = Math.abs(wz - pz);

						// 六角/八角棱柱距离度量（比纯圆更有玄武岩柱状节理棱角！）
						float hexDist = Math.max(dx * 0.866F + dz * 0.5F, (float) dz);
						float baseR = 1.65F + hash2(colX, rowZ, 0x3E04L) * 0.80F; // 柱身直径 3.3~4.9 格

						if(hexDist <= baseR + 1.15F) {
							int floorY = findFirstFloorInRange(blocks, col, 52, 68);
							if(floorY >= 52) {
								int ceilY = findCeilingAbove(blocks, col, floorY + 1, 108);
								int headroom = ceilY - floorY - 1;
								if(headroom >= 18) {
									boolean fullPillar = (pRoll > 0.62F); // ~66% 顶天立地巨柱，~34% 断柱残墩
									int topY = fullPillar ? (ceilY - 1)
											: Math.min(ceilY - 5, floorY + 10 + (int) (hash2(colX, rowZ, 0x3E05L) * (headroom - 14)));
									Block pillarRock = (sub == 0 && pRoll > 0.80F) ? obs
											: ((sub != 0 || pRoll > 0.56F) ? hbmBasalt : shale);

									for(int y = floorY + 1; y <= topY; y++) {
										// 柱脚与柱顶自然扩宽（哥特式玄武岩柱座与穹顶托臂）
										float flare = 0.0F;
										int dyFloor = y - floorY;
										int dyCeil  = ceilY - y;
										if(dyFloor <= 4) flare = (5 - dyFloor) * 0.28F;
										else if(fullPillar && dyCeil <= 4) flare = (5 - dyCeil) * 0.28F;

										if(hexDist <= baseR + flare) {
											if(blocks[col | y] == null) {
												boolean veinBand = ((y & 7) == 0 && hash3(wx, y, wz, 0x3E08L) < 0.28F);
												blocks[col | y] = veinBand ? (sub == 0 ? pitch : heavy) : pillarRock;
											}
										}
									}
								}
							}
						}
					}
				}

				// 1b) 巨人之路式六角玄武岩阶梯石台群（L3 大厅地板成簇耸立 1~4 格高棱柱玄武岩，与石墨陡崖形成强烈剪影对比）
				if(absA >= 0.135F && colL3HallMask[c] > 0.53F) {
					float causeway = noise2D(wx * 0.085D, wz * 0.085D, 0x3E11L);
					if(causeway > 0.60F) {
						int floorY = findFirstFloorInRange(blocks, col, 52, 66);
						if(floorY >= 52 && blocks[col | (floorY + 1)] == null) {
							int ceilY = findCeilingAbove(blocks, col, floorY + 1, 108);
							if(ceilY - floorY >= 10) {
								// 按 2×2 柱束离散采样高度，切出棱角分明的巨人之路阶梯
								int bx = floorInt(wx / 2.0D);
								int bz = floorInt(wz / 2.0D);
								int stepH = 1 + (int) (((causeway - 0.60F) * 5.0F) + hash2(bx, bz, 0x3E12L) * 2.4F);
								stepH = Math.min(stepH, 4);
								blocks[col | floorY] = hbmBasalt;
								for(int dy = 1; dy <= stepH; dy++) {
									if(blocks[col | (floorY + dy)] == null) {
										blocks[col | (floorY + dy)] = hbmBasalt;
									}
								}
							}
						}
					}
				}

				// 2) 高悬约 18–24 格的倾斜天然断层石桥（横跨主峡谷与岩浆河上空）
				if(absA < 0.24F) {
					float br = colL3Bridge[c];
					if(br > 0.81F) {
						int bridgeY = 74 + Math.round(colL3SignedA[c] * 26.0F); // 随跨谷坐标倾斜 5~6 格
						if(bridgeY >= 68 && bridgeY <= 86) {
							int thick = (br > 0.88F) ? 3 : 2;
							for(int dy = 0; dy < thick; dy++) {
								int y = bridgeY + dy;
								if(blocks[col | y] == null) {
									blocks[col | y] = (dy == 0 && hash3(wx, y, wz, 0x3E0BL) < 0.35F)
											? heavy : shale;
								}
							}
						}
					}
				}
			}
		}
	}

	// =========================================================================
	// L4：起伏地幔穹窿 + Y=6..26 液态铁镍外核海 + 阶梯火山黑曜石岛链（目标开放率 ~60–68%）
	// =========================================================================

	private void carveL4OuterCoreSeaAndVault(Block[] blocks, int baseX, int baseZ,
			Block ceilBedrock, Block coreBedrock) {
		Block basalt  = CoreboundBlocks.mantle_basalt != null ? CoreboundBlocks.mantle_basalt : Blocks.stone;
		Block obs     = CoreboundBlocks.stress_obsidian != null ? CoreboundBlocks.stress_obsidian : basalt;
		Block volc    = CoreboundBlocks.volcanic_crystal_ore != null ? CoreboundBlocks.volcanic_crystal_ore : basalt;
		Block slag    = CoreboundBlocks.silicate_slag != null ? CoreboundBlocks.silicate_slag : basalt;
		Block cracked = CoreboundBlocks.cracked_magma_crust != null ? CoreboundBlocks.cracked_magma_crust : slag;
		Block molten  = moltenCoreBlock();

		for(int lx = 0; lx < 16; lx++) {
			int wx = baseX + lx;
			int gx = lx >> 2;
			float fx = (lx & 3) * 0.25F;

			for(int lz = 0; lz < 16; lz++) {
				int wz = baseZ + lz;
				int gz = lz >> 2;
				float fz = (lz & 3) * 0.25F;
				int c = (lx << 4) | lz;
				int col = (lx << 12) | (lz << 8);

				int vaultCeilY = colL4VaultCeil[c];
				float islandMacro = colL4IslandMac[c];
				int sub = classifySubZone(colZone4[c]);

				// 零星耸立海面的六角柱状火山礁石柱（高出海面 4~11 格）
				int cellZ = floorInt(wz / 5.0D);
				int shiftX = (cellZ & 1) == 0 ? 0 : 3;
				int cellX = floorInt((wx + shiftX) / 6.0D);
				boolean onReefCol = (Math.abs(wx - (cellX * 6 - shiftX + 2)) + Math.abs(wz - (cellZ * 5 + 2))) <= 1
						&& hash2(cellX, cellZ, 0xC055L) > 0.84F;
				int reefTopY = OUTER_CORE_SEA_LEVEL + 4 + (int) (hash2(cellX, cellZ, 0xC056L) * 8.0F);

				// 阶梯火山黑曜石岛链轮廓：以 2 格步进阶梯切出陡峭岩台而非软塌泥包
				float steppedIslandPeak = 0.0F;
				float islandKeel = 999.0F;
				if(islandMacro > 0.525F) {
					float rawHeight = (islandMacro - 0.525F) * 34.0F;
					steppedIslandPeak = OUTER_CORE_SEA_LEVEL + 1.0F + floorInt(rawHeight * 0.55F) * 1.85F;
					if(steppedIslandPeak > vaultCeilY - 5) steppedIslandPeak = vaultCeilY - 5;
					islandKeel = (OUTER_CORE_SEA_LEVEL - 5.0F) - (islandMacro - 0.525F) * 20.0F;
				}

				for(int y = 6; y <= vaultCeilY; y++) {
					int idx = col | y;
					Block cur = blocks[idx];
					if(cur == ceilBedrock || cur == coreBedrock) continue;

					int gy = y >> 2;
					float fy = (y & 3) * 0.25F;
					float w3 = trilinear(coarseWarp, gx, gy, gz, fx, fy, fz);
					float o3 = trilinear(coarseOre,  gx, gy, gz, fx, fy, fz);

					boolean keepSolid = false;
					if(onReefCol && y >= OUTER_CORE_SEA_LEVEL - 4 && y <= Math.min(reefTopY, vaultCeilY - 3)) {
						keepSolid = true;
					} else if(islandMacro > 0.525F && y >= islandKeel + (w3 - 0.5F) * 3.5F && y <= steppedIslandPeak) {
						keepSolid = true;
					} else if(y >= vaultCeilY - 3 && islandMacro > 0.44F && w3 > 0.54F) {
						// 顶板粗犷拱肋，自然过渡到倒悬钟乳石
						keepSolid = true;
					}

					if(keepSolid) {
						if(onReefCol) {
							blocks[idx] = (y >= reefTopY - 2 && o3 > 0.48F) ? volc : ((sub == 0) ? obs : basalt);
						} else if(y >= OUTER_CORE_SEA_LEVEL && y <= OUTER_CORE_SEA_LEVEL + 1) {
							float rShore = hash3(wx, y, wz, 0xC059L);
							if(rShore < 0.54F) {
								blocks[idx] = cracked;
							} else if(rShore < 0.78F) {
								blocks[idx] = slag;
							} else {
								blocks[idx] = basalt;
							}
						} else if(y >= OUTER_CORE_SEA_LEVEL + 1) {
							if(o3 > 0.62F && hash3(wx, y, wz, 0xC05AL) < 0.44F) {
								blocks[idx] = volc;
							} else if(sub == 0 || o3 > 0.53F) {
								blocks[idx] = obs;
							} else {
								blocks[idx] = basalt;
							}
						} else {
							blocks[idx] = basalt;
						}
					} else {
						blocks[idx] = (y <= OUTER_CORE_SEA_LEVEL) ? molten : null;
					}
				}
			}
		}
	}

	/**
	 * L4 地幔穹顶 10–18 格长倒悬玄武岩巨型钟乳石柱（从起伏地幔顶板垂直下垂至熔融铁镍海面上方，绝不悬空）。
	 */
	private void sculptL4MantleStalactites(Block[] blocks, int baseX, int baseZ,
			Block ceilBedrock, Block coreBedrock) {
		Block basalt = CoreboundBlocks.mantle_basalt != null ? CoreboundBlocks.mantle_basalt : Blocks.stone;
		Block obs    = CoreboundBlocks.stress_obsidian != null ? CoreboundBlocks.stress_obsidian : basalt;
		Block volc   = CoreboundBlocks.volcanic_crystal_ore != null ? CoreboundBlocks.volcanic_crystal_ore : basalt;

		int reach = 4;
		int minCx = floorInt((baseX - reach) / (double) STAL_L4_CELL);
		int maxCx = floorInt((baseX + 15 + reach) / (double) STAL_L4_CELL);
		int minCz = floorInt((baseZ - reach) / (double) STAL_L4_CELL);
		int maxCz = floorInt((baseZ + 15 + reach) / (double) STAL_L4_CELL);

		for(int cx = minCx; cx <= maxCx; cx++) {
			for(int cz = minCz; cz <= maxCz; cz++) {
				if(hash2(cx, cz, 0xC601L) > 0.46F) continue;
				int sx = cx * STAL_L4_CELL + 3 + (int) (hash2(cx, cz, 0xC602L) * (STAL_L4_CELL - 6));
				int sz = cz * STAL_L4_CELL + 3 + (int) (hash2(cx, cz, 0xC603L) * (STAL_L4_CELL - 6));
				float rootR = 2.0F + hash2(cx, cz, 0xC604L) * 1.1F; // 顶根直径 4~6 格
				int dropLen = 10 + (int) (hash2(cx, cz, 0xC605L) * 8.5F); // 垂长 10~18 格

				int iR = (int) Math.ceil(rootR);
				int x0 = Math.max(baseX, sx - iR);
				int x1 = Math.min(baseX + 15, sx + iR);
				int z0 = Math.max(baseZ, sz - iR);
				int z1 = Math.min(baseZ + 15, sz + iR);
				if(x0 > x1 || z0 > z1) continue;

				for(int wx = x0; wx <= x1; wx++) {
					int lx = wx - baseX;
					float dx = wx - sx;
					for(int wz = z0; wz <= z1; wz++) {
						int lz = wz - baseZ;
						float dz = wz - sz;
						float dist = (float) Math.sqrt(dx * dx + dz * dz);
						if(dist > rootR) continue;

						int c = (lx << 4) | lz;
						int col = (lx << 12) | (lz << 8);
						int topY = colL4VaultCeil[c];
						// 顶部必须真实附着在穹顶实心岩层上
						if(blocks[col | (topY + 1)] == null) continue;

						// 越靠近轴心垂得越长，呈陡峭倒锥长矛状
						float taper = 1.0F - (dist / (rootR + 0.15F));
						int colLen = Math.max(2, Math.round(taper * taper * dropLen + taper * 3.0F));
						int tipY = Math.max(OUTER_CORE_SEA_LEVEL + 2, topY - colLen);

						for(int y = topY; y >= tipY; y--) {
							int idx = col | y;
							Block cur = blocks[idx];
							if(cur == ceilBedrock || cur == coreBedrock) continue;
							if(cur == null) {
								float rMat = hash3(wx, y, wz, 0xC608L);
								if(y <= tipY + 2 && rMat < 0.36F) {
									blocks[idx] = volc;
								} else if(rMat < 0.25F) {
									blocks[idx] = obs;
								} else {
									blocks[idx] = basalt;
								}
							}
						}
					}
				}
			}
		}
	}

	/**
	 * 稀有跨层构造螺旋天坑 / 断层深井（约每 180–240 格一座，直径 14–22 格）：
	 * <ul>
	 *   <li>严格避开落日七号原点周围 72 格保护范围，且下界止于 Y=56（绝不击穿 L3 岩浆河床或破坏 L4 顶壳）；</li>
	 *   <li>井壁内嵌螺旋阶梯岩架，玩家站在 L1 断层边探头可直望 60–100 格下方 L2 幽蓝晶海或 L3 赤红岩浆谷！</li>
	 * </ul>
	 */
	private void carveInterLayerSinkholes(Block[] blocks, byte[] metas, int baseX, int baseZ,
			Block ceilBedrock, Block coreBedrock) {
		Block subl  = CoreboundBlocks.sublimate_rock != null ? CoreboundBlocks.sublimate_rock : Blocks.stone;
		Block ringC = CoreboundBlocks.ringwoodite_crystal != null ? CoreboundBlocks.ringwoodite_crystal : subl;
		Block heavy = CoreboundBlocks.heavy_metal_vein != null ? CoreboundBlocks.heavy_metal_vein : subl;
		Block pitch = CoreboundBlocks.pitchblende_vein != null ? CoreboundBlocks.pitchblende_vein : heavy;

		int reach = 20;
		int minCx = floorInt((baseX - reach) / (double) SINKHOLE_CELL);
		int maxCx = floorInt((baseX + 15 + reach) / (double) SINKHOLE_CELL);
		int minCz = floorInt((baseZ - reach) / (double) SINKHOLE_CELL);
		int maxCz = floorInt((baseZ + 15 + reach) / (double) SINKHOLE_CELL);

		for(int cx = minCx; cx <= maxCx; cx++) {
			for(int cz = minCz; cz <= maxCz; cz++) {
				if(hash2(cx, cz, 0x5101L) > 0.76F) continue; // ~76% 单元生成，平均间距 ~220 格

				float sx = cx * SINKHOLE_CELL + 36.0F + hash2(cx, cz, 0x5102L) * (SINKHOLE_CELL - 72.0F);
				float sz = cz * SINKHOLE_CELL + 36.0F + hash2(cx, cz, 0x5103L) * (SINKHOLE_CELL - 72.0F);
				// 严格远离落日七号原点区域
				if(Math.abs(sx) < 76.0F && Math.abs(sz) < 76.0F) continue;

				float radius = 7.2F + hash2(cx, cz, 0x5104L) * 3.8F; // 直径 14.4~22 格
				float phase  = hash2(cx, cz, 0x5105L) * 6.283185F;
				float typeRoll = hash2(cx, cz, 0x5106L);

				// 45% 贯通 L1↔L2，35% 贯通 L2↔L3，20% 超级深渊井直通 L1→L2→L3（下界止于 Y=56 绝不击穿 L3 河床）
				int yTop, yBot;
				if(typeRoll < 0.45F) {
					yTop = 228; yBot = 128;
				} else if(typeRoll < 0.80F) {
					yTop = 160; yBot = 56;
				} else {
					yTop = 226; yBot = 56;
				}

				int bound = (int) Math.ceil(radius + 6.5F);
				int x0 = Math.max(baseX, floorInt(sx - bound));
				int x1 = Math.min(baseX + 15, (int) Math.ceil(sx + bound));
				int z0 = Math.max(baseZ, floorInt(sz - bound));
				int z1 = Math.min(baseZ + 15, (int) Math.ceil(sz + bound));
				if(x0 > x1 || z0 > z1) continue;

				for(int wx = x0; wx <= x1; wx++) {
					int lx = wx - baseX;
					int gx = lx >> 2;
					float fx = (lx & 3) * 0.25F;

					for(int wz = z0; wz <= z1; wz++) {
						int lz = wz - baseZ;
						int gz = lz >> 2;
						float fz = (lz & 3) * 0.25F;
						int col = (lx << 12) | (lz << 8);

						for(int y = yBot; y <= yTop; y++) {
							int idx = col | y;
							Block cur = blocks[idx];
							if(cur == ceilBedrock || cur == coreBedrock || cur == Blocks.lava || CoreboundBlocks.isCoreboundMoltenFluid(cur)) {
								continue;
							}

							// 随高度缓慢螺旋偏移井心，呈天然断裂深井而非人工钻筒
							float cyX = sx + (float) Math.sin(y * 0.042D + phase) * 4.2F;
							float cyZ = sz + (float) Math.cos(y * 0.042D + phase) * 4.2F;
							float dx = wx - cyX;
							float dz = wz - cyZ;
							float dist = (float) Math.sqrt(dx * dx + dz * dz);

							// 上下端略微喇叭口收放，便于衔接上层裂谷与下层穹厅
							float endFlare = 1.0F;
							if(y > yTop - 10) endFlare = 0.72F + 0.28F * ((yTop - y) / 10.0F);
							else if(y < yBot + 10) endFlare = 1.0F + 0.22F * (1.0F - (y - yBot) / 10.0F);

							int gy = y >> 2;
							float fy = (y & 3) * 0.25F;
							float w = trilinear(coarseWarp, gx, gy, gz, fx, fy, fz);
							float effR = radius * endFlare + (w - 0.5F) * 2.4F;

							if(dist < effR) {
								// 螺旋阶梯岩架：沿井壁内侧留出一条 2.5 格宽的盘旋天然岩阶
								float theta = (float) Math.atan2(dz, dx);
								float spiral = (float) Math.sin(y * 0.175F + theta + phase);
								boolean isSpiralLedge = (dist > effR - 2.6F && spiral > 0.52F);
								if(!isSpiralLedge) {
									blocks[idx] = null;
									metas[idx] = 0;
								}
							} else if(dist < effR + 1.4F && cur != null && hash3(wx, y, wz, 0x5111L) < 0.28F) {
								// 井壁断层露头矿带环
								metas[idx] = 0;
								if(y >= 175) {
									blocks[idx] = subl;
								} else if(y >= 110) {
									blocks[idx] = ringC;
								} else {
									blocks[idx] = (hash3(wx, y, wz, 0x5112L) < 0.35F) ? pitch : heavy;
								}
							}
						}
					}
				}
			}
		}
	}

	/**
	 * 在 L4 液态铁镍海面（Y=26）确定性生成高耸阶梯火山「水面结晶山岛」（保留已调优的 ~20% 稀有概率）：
	 * <ul>
	 *   <li>应力黑曜石壳 + 地幔玄武岩阶梯峭壁托出海面（顶至 Y=33..40），免潜海即可远距直视并登岛开采；</li>
	 *   <li>岛缘富集火山凝晶岩，岛顶成簇露头稳定X晶体簇与星辉凝核矿脉。</li>
	 * </ul>
	 */
	private void generateL4SurfaceCrystalIslands(Block[] blocks, int baseX, int baseZ) {
		if(CoreboundBlocks.stress_obsidian == null) return;
		Block obs          = CoreboundBlocks.stress_obsidian;
		Block basalt       = CoreboundBlocks.mantle_basalt != null ? CoreboundBlocks.mantle_basalt : obs;
		Block cracked      = CoreboundBlocks.cracked_magma_crust != null ? CoreboundBlocks.cracked_magma_crust : basalt;
		Block volc         = CoreboundBlocks.volcanic_crystal_ore != null ? CoreboundBlocks.volcanic_crystal_ore : obs;
		Block xenCluster   = ModBlocks.xen_crystal_cluster;
		Block starmetalOre = ModBlocks.ore_starmetal_nucleus;

		int reach = 13;
		int minCellX = floorInt((baseX - reach) / (double) GEODE_CELL);
		int maxCellX = floorInt((baseX + 15 + reach) / (double) GEODE_CELL);
		int minCellZ = floorInt((baseZ - reach) / (double) GEODE_CELL);
		int maxCellZ = floorInt((baseZ + 15 + reach) / (double) GEODE_CELL);

		for(int cx = minCellX; cx <= maxCellX; cx++) {
			for(int cz = minCellZ; cz <= maxCellZ; cz++) {
				if(hash2(cx, cz, 0xC401L) > 0.21F) continue; // ~21% 单元生成水面结晶山岛（保持已调半概率稀有度）
				int gx = cx * GEODE_CELL + 10 + (int) (hash2(cx, cz, 0xC402L) * (GEODE_CELL - 20));
				int gz = cz * GEODE_CELL + 10 + (int) (hash2(cx, cz, 0xC403L) * (GEODE_CELL - 20));
				float radius = 7.0F + hash2(cx, cz, 0xC405L) * 4.2F; // 半径 7~11.2 格大型火山岛礁
				int peakAbove = 7 + (int) (hash2(cx, cz, 0xC404L) * 6.5F); // 高出海面 7~13 格（顶至 Y=33..39）
				int keelDepth = 5 + (int) (hash2(cx, cz, 0xC406L) * 4.0F); // 水下稳固火山吃水根

				int iRad = (int) Math.ceil(radius * 1.25F) + 1;
				int x0 = Math.max(baseX, gx - iRad);
				int x1 = Math.min(baseX + 15, gx + iRad);
				int z0 = Math.max(baseZ, gz - iRad);
				int z1 = Math.min(baseZ + 15, gz + iRad);
				if(x0 > x1 || z0 > z1) continue;

				for(int wx = x0; wx <= x1; wx++) {
					float dx = wx - gx;
					for(int wz = z0; wz <= z1; wz++) {
						float dz = wz - gz;
						float dist = (float) Math.sqrt(dx * dx + dz * dz);
						float ang = (float) Math.atan2(dz, dx);
						// 锐利火山岩礁岸线
						float edgeJitter = 0.80F + 0.26F * (float) Math.sin(ang * 3.0F + cx * 1.7F)
								+ 0.16F * (float) Math.cos(ang * 5.0F - cz * 2.3F);
						float effR = radius * edgeJitter;
						if(dist > effR) continue;

						int lx = wx - baseX;
						int lz = wz - baseZ;
						int c = (lx << 4) | lz;
						int col = (lx << 12) | (lz << 8);
						int maxCeil = Math.min(41, colL4VaultCeil[c] - 3);

						float norm = 1.0F - (dist / effR);
						// 阶梯状火山台地峰顶，视觉棱角远胜圆馒头
						float rawRise = norm * norm * peakAbove + norm * 2.6F;
						int steppedRise = Math.max(1, floorInt(rawRise * 0.52F) * 2 + (norm > 0.72F ? 1 : 0));
						int topY = Math.min(maxCeil, OUTER_CORE_SEA_LEVEL + steppedRise);
						int botY = Math.max(11, OUTER_CORE_SEA_LEVEL - Math.max(1, Math.round(norm * keelDepth + 1.0F)));

						for(int wy = botY; wy <= topY; wy++) {
							int idx = col | wy;
							if(wy < OUTER_CORE_SEA_LEVEL) {
								blocks[idx] = basalt;
							} else if(wy == OUTER_CORE_SEA_LEVEL) {
								blocks[idx] = (hash3(wx, wy, wz, 0xC413L) < 0.58F) ? cracked : basalt;
							} else if(wy == topY) {
								float rOre = hash3(wx, wy, wz, 0xC411L);
								if(starmetalOre != null && norm > 0.42F && rOre < 0.15F) {
									blocks[idx] = starmetalOre;
								} else if(norm <= 0.60F && rOre < 0.28F) {
									blocks[idx] = volc;
								} else {
									blocks[idx] = obs;
								}
							} else if(wy == OUTER_CORE_SEA_LEVEL + 1 && norm < 0.32F && hash3(wx, wy, wz, 0xC414L) < 0.52F) {
								blocks[idx] = cracked;
							} else {
								float rBody = hash3(wx, wy, wz, 0xC412L);
								blocks[idx] = (rBody < 0.18F) ? volc : ((rBody < 0.64F) ? obs : basalt);
							}
						}

						int surfaceAbove = topY + 1;
						if(surfaceAbove <= colL4VaultCeil[c]) {
							for(int cy = surfaceAbove; cy <= Math.min(colL4VaultCeil[c], topY + 3); cy++) {
								if(blocks[col | cy] != CoreboundBlocks.ceiling_bedrock) {
									blocks[col | cy] = null;
								}
							}
							Block host = blocks[col | topY];
							if(xenCluster != null && host == obs && norm > 0.26F
									&& hash3(wx, surfaceAbove, wz, 0xC409L) < 0.18F) {
								blocks[col | surfaceAbove] = xenCluster;
							}
						}
					}
				}
			}
		}
	}

	// =========================================================================
	// Pass 5：四层壁面矿脉富集（含 L3 陡崖斜贯矿带）、L4 地核裂隙、克制微地貌点缀
	// =========================================================================

	private void enrichWallsAndMicroDecor(Block[] blocks, byte[] metas, int baseX, int baseZ,
			Block vesicularRock, Block sublimateRock, Block ringRock, Block ringCrystal, Block silicateSlag,
			Block shale, Block heavyVein, Block pitchVein, Block coreBedrock,
			Block subCluster, Block ringSpire, Block shaleSpike, Block emberSpire) {
		Block veinRock = CoreboundBlocks.ringwoodite_vein_rock != null ? CoreboundBlocks.ringwoodite_vein_rock : ringRock;
		for(int lx = 0; lx < 16; lx++) {
			int wx = baseX + lx;
			for(int lz = 0; lz < 16; lz++) {
				int wz = baseZ + lz;
				int c = (lx << 4) | lz;
				int colOffset = (lx << 12) | (lz << 8);
				float strataPhase = colStrataPhase[c];

				for(int y = 5; y < 248; y++) {
					int idx = colOffset | y;
					Block b = blocks[idx];

					if(b != null) {
						// L4 底板熔融铁镍海下嵌入地核裂隙
						if(y == 5) {
							if(b == coreBedrock && CoreboundBlocks.isCoreboundMoltenFluid(blocks[idx + 1])) {
								if(ModBlocks.core_fissure != null && hash2(wx, wz, 0xA404L) < 0.008F) {
									blocks[idx] = ModBlocks.core_fissure;
								}
							}
							continue;
						}

						boolean exposedVert = (blocks[idx - 1] == null || blocks[idx + 1] == null);
						boolean exposedHoriz = false;
						if(!exposedVert) {
							if(lx > 0 && blocks[((lx - 1) << 12) | (lz << 8) | y] == null) exposedHoriz = true;
							else if(lx < 15 && blocks[((lx + 1) << 12) | (lz << 8) | y] == null) exposedHoriz = true;
							else if(lz > 0 && blocks[(lx << 12) | ((lz - 1) << 8) | y] == null) exposedHoriz = true;
							else if(lz < 15 && blocks[(lx << 12) | ((lz + 1) << 8) | y] == null) exposedHoriz = true;
						}
						if(!exposedVert && !exposedHoriz) continue;

						// L1 断层顶板与崖壁富集热蚀凝华岩
						if(b == vesicularRock && (blocks[idx - 1] == null || exposedHoriz)) {
							if(hash3(wx, y, wz, 0xA101L) < 0.22F) {
								blocks[idx] = sublimateRock;
								metas[idx] = 0;
							}
						}
						// L2 沿倾斜矿带在穹厅壁面富集发光含水林伍德石与幽光林伍德晶脉岩过渡带
						else if(b == ringRock) {
							float l2Ribbon = (float) Math.sin((y + strataPhase * 0.65F) * 0.42F);
							if(l2Ribbon > 0.78F && hash3(wx, y, wz, 0xA202L) < 0.34F) {
								blocks[idx] = ringCrystal;
							} else if(l2Ribbon > 0.48F && hash3(wx, y, wz, 0xA203L) < 0.42F) {
								blocks[idx] = veinRock;
							}
						}
						// L3 垂直深渊陡崖斜贯重晶脉岩与发光沥青铀钍矿带（一眼震撼的深地矿脉墙！）
						else if(b == shale && y >= 55 && y <= 104) {
							float vHeavy = (float) Math.sin((y + wx * 0.16F - wz * 0.12F) * 0.26F);
							float vPitch = (float) Math.sin((y - wx * 0.13F + wz * 0.17F + 9.0F) * 0.22F);
							if(vHeavy > 0.84F && hash3(wx, y, wz, 0xA301L) < 0.62F) {
								blocks[idx] = heavyVein;
							} else if(vPitch > 0.89F && y < 94 && hash3(wx, y, wz, 0xA302L) < 0.52F) {
								blocks[idx] = pitchVein;
							}
						}
						continue;
					}

					if(y <= 5) continue;
					metas[idx] = 0;

					// b == null：空腔内空气，克制稀疏点缀四层截然不同剪影的微地貌
					Block below = blocks[idx - 1];
					Block above = blocks[idx + 1];
					boolean solidBelow = isSolidDecorHost(below);
					boolean solidAbove = isSolidDecorHost(above);
					if(!solidBelow && !solidAbove) continue;

					float rDecor = hash3(wx, y, wz, 0xE501L);
					if(y >= 175) {
						if(subCluster != null) {
							if(solidAbove && rDecor < 0.032F) {
								blocks[idx] = subCluster;
								metas[idx] = 1;
							} else if(solidBelow && rDecor > 0.976F) {
								blocks[idx] = subCluster;
								metas[idx] = 0;
							}
						}
					} else if(y >= 110) {
						if(ringSpire != null) {
							boolean mineralAnchor = (below == ringCrystal || above == ringCrystal || below == silicateSlag);
							float chance = mineralAnchor ? 0.095F : 0.015F;
							if(rDecor < chance) {
								blocks[idx] = ringSpire;
								metas[idx] = (byte) (solidAbove && (!solidBelow || hash3(wx, y, wz, 0xE502L) < 0.45F) ? 1 : 0);
							}
						}
					} else if(y >= 48) {
						if(shaleSpike != null && rDecor < 0.026F) {
							blocks[idx] = shaleSpike;
							metas[idx] = (byte) (solidAbove && (!solidBelow || hash3(wx, y, wz, 0xE502L) < 0.35F) ? 1 : 0);
						}
					} else {
						if(emberSpire != null) {
							if(solidBelow && rDecor < 0.034F) {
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
	}

	// =========================================================================
	// 几何与辅助函数
	// =========================================================================

	private static Block moltenCoreBlock() {
		return CoreboundBlocks.iron_nickel_fluid != null ? CoreboundBlocks.iron_nickel_fluid : Blocks.lava;
	}

	private static boolean isSolidDecorHost(Block b) {
		if(b == null || b == Blocks.lava || CoreboundBlocks.isCoreboundMoltenFluid(b)) return false;
		if(b instanceof CoreboundBlocks.BlockCoreboundSpike) return false;
		if(b == CoreboundBlocks.supercritical_vent || b == ModBlocks.xen_crystal_cluster) return false;
		return true;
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

	private static float distSqPointToSegment2D(float px, float pz, float ax, float az, float bx, float bz) {
		float abx = bx - ax, abz = bz - az;
		float lenSq = abx * abx + abz * abz;
		if(lenSq < 1.0E-5F) {
			float dx = px - ax, dz = pz - az;
			return dx * dx + dz * dz;
		}
		float t = ((px - ax) * abx + (pz - az) * abz) / lenSq;
		if(t < 0.0F) t = 0.0F;
		else if(t > 1.0F) t = 1.0F;
		float cx = ax + abx * t - px;
		float cz = az + abz * t - pz;
		return cx * cx + cz * cz;
	}

	/** 寻找本列在 [y0, y1] 内的最低实心地板（上方必为空气，绝非熔液，杜绝悬空放置）。 */
	private static int findFirstFloorInRange(Block[] blocks, int colOffset, int y0, int y1) {
		int start = Math.max(6, y0);
		int end = Math.min(246, y1);
		for(int y = start; y <= end; y++) {
			if(blocks[colOffset | y] == null) {
				Block below = blocks[colOffset | (y - 1)];
				if(below != null && below != Blocks.lava && !CoreboundBlocks.isCoreboundMoltenFluid(below)) {
					return y - 1;
				}
				return -1;
			}
		}
		return -1;
	}

	/** 从地板上方第一格空气向上扫描，返回顶板实心方块的 Y 坐标。 */
	private static int findCeilingAbove(Block[] blocks, int colOffset, int firstAirY, int maxY) {
		int end = Math.min(249, maxY);
		for(int y = firstAirY; y <= end; y++) {
			if(blocks[colOffset | y] != null) return y;
		}
		return end;
	}

	@Override public boolean chunkExists(int chunkX, int chunkZ) { return true; }
	@Override public Chunk loadChunk(int chunkX, int chunkZ) { return provideChunk(chunkX, chunkZ); }
	@Override public void populate(IChunkProvider provider, int chunkX, int chunkZ) {
		// 仅在唯一确定性 L4 铁镍岩浆海锚点区块内全掩埋生成「落日六号」遗迹（其余 99.99% 区块零开销直接跳过）
		com.makentmgreatagain.world.AddonStructures.tryGenerateCoreboundSunsetSixInChunk(this.worldObj, chunkX, chunkZ);
	}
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
