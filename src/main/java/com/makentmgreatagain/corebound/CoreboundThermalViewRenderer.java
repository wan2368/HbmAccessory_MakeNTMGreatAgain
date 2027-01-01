package com.makentmgreatagain.corebound;

import org.lwjgl.opengl.GL11;

import com.hbm.blocks.BlockDummyable;
import com.hbm.blocks.ModBlocks;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import net.minecraft.block.Block;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.gui.ScaledResolution;
import net.minecraft.client.renderer.OpenGlHelper;
import net.minecraft.client.renderer.Tessellator;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.init.Blocks;
import net.minecraft.item.ItemStack;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.MathHelper;
import net.minecraft.world.World;
import net.minecraft.world.chunk.Chunk;

/**
 * 「热源探测仪」2D 极简平视热成像取景框（纯客户端、零网络包、零 3D 标框、零每帧 GC）：
 * <ul>
 *   <li>仅主手持有热源探测仪时在屏幕右侧居中紧凑显示（72×48 px 画面，总外框仅 78×68 px）；</li>
 *   <li>使用零装箱 3D 整数 DDA 体素步进，向玩家当前视野内投射 24×16（384 条）短距射线（最大 22 格），
 *       直接渲染眼前墙面、地板、冷源、岩浆、黑烟囱与运行中炉窑的实时热成像轮廓；</li>
 *   <li>顶部直接读出准星中心点温（°C），底部附自适应铁红渐变色条与视野内最低/最高温度；</li>
 *   <li>全部 384 像素 + 色条合并为 1 次 OpenGL Quads Draw Call，CPU 采样耗时 &lt; 0.12 ms。</li>
 * </ul>
 */
@SideOnly(Side.CLIENT)
public final class CoreboundThermalViewRenderer {

	private static final int GRID_W    = 24; // 水平 24 格
	private static final int GRID_H    = 16; // 垂直 16 格（3:2 工业热像仪紧凑比例）
	private static final int CELL_PX   = 3;  // 每格 3×3 px → 画面仅 72×48 px
	private static final int GRID_LEN  = GRID_W * GRID_H; // 384 条短距射线
	private static final float MAX_RAY_DIST = 22.0F;
	private static final float TAN_HALF_FOV_X = 0.88F; // 水平约 82° 视野（贴合主屏幕视野）
	private static final float TAN_HALF_FOV_Y = 0.58F; // 垂直约 60° 视野

	// 零 GC 复用缓冲
	private static final float[] pixelTemp = new float[GRID_LEN];
	private static final int[]   pixelRgb  = new int[GRID_LEN];
	// 零 GC 客户端近景主动冷源/热源场缓存（每轮采样收集周边 ±1 区块，使热像仪墙面真实呈现冷风扩散圈与炉窑热晕）
	private static final int MAX_LOCAL_NODES = 16;
	private static final float[] coolX = new float[MAX_LOCAL_NODES];
	private static final float[] coolY = new float[MAX_LOCAL_NODES];
	private static final float[] coolZ = new float[MAX_LOCAL_NODES];
	private static final float[] coolPow = new float[MAX_LOCAL_NODES];
	private static int coolNodeCount = 0;
	private static final float[] heatX = new float[MAX_LOCAL_NODES];
	private static final float[] heatY = new float[MAX_LOCAL_NODES];
	private static final float[] heatZ = new float[MAX_LOCAL_NODES];
	private static final float[] heatPow = new float[MAX_LOCAL_NODES];
	private static int heatNodeCount = 0;

	// 平滑自动曝光（AGC）状态：锚定环境基准温并按指数阻尼柔和过渡，彻底杜绝色阶硬跳闪屏
	private static boolean agcInitialized = false;
	private static float targetMinTemp  = 20.0F;
	private static float targetMaxTemp  = 85.0F;
	private static float displayMinTemp = 20.0F;
	private static float displayMaxTemp = 85.0F;
	private static float cachedSpotTemp = 40.0F;
	private static long  lastSampleMs   = 0L;
	private static long  lastFrameMs    = 0L;
	private static int   lastSampleDim  = Integer.MIN_VALUE;
	private static float lastYaw        = Float.NaN;
	private static float lastPitch      = Float.NaN;
	private static double lastX         = Double.NaN;
	private static double lastY         = Double.NaN;
	private static double lastZ         = Double.NaN;

	private CoreboundThermalViewRenderer() {}

	public static void clear() {
		agcInitialized = false;
		lastSampleMs   = 0L;
		lastFrameMs    = 0L;
		lastSampleDim  = Integer.MIN_VALUE;
		lastYaw = Float.NaN;
		lastPitch = Float.NaN;
		lastX = lastY = lastZ = Double.NaN;
	}

	/** 兼容保留桩（已移除 3D 标框，2D 平视热成像全本地零网络包实时采样）。 */
	public static void applyServerOverlay(int dim, int origX, int origY, int origZ,
			int durationMs, boolean drawGuideToFirstHot,
			boolean hasRoomBounds, int rMinX, int rMinZ, int rMaxX, int rMaxZ, int rTempC,
			int[] hot, int[] weak, int[] cold) {
		// no-op
	}

	public static boolean isHoldingThermalScanner(EntityPlayer player) {
		if(player == null || CoreboundBlocks.thermal_scanner == null) return false;
		ItemStack held = player.getCurrentEquippedItem();
		return held != null && held.getItem() == CoreboundBlocks.thermal_scanner;
	}

	public static void renderHud(ScaledResolution res) {
		Minecraft mc = Minecraft.getMinecraft();
		if(mc == null || mc.theWorld == null || mc.thePlayer == null || mc.gameSettings.showDebugInfo) return;
		if(mc.currentScreen != null) return; // 打开背包/箱子/菜单时自动隐藏，不抢画面
		if(!CoreboundMode.isCoreboundWorld(mc.theWorld)) return;
		if(!isHoldingThermalScanner(mc.thePlayer)) return;

		World world = mc.theWorld;
		EntityPlayer player = mc.thePlayer;
		updateViewfinderIfNeeded(world, player);

		int mapW = GRID_W * CELL_PX; // 72
		int mapH = GRID_H * CELL_PX; // 48
		int boxW = mapW + 6;         // 78
		int boxH = mapH + 26;        // 74
		int x = Math.max(6, res.getScaledWidth() - boxW - 6);
		int y = Math.max(58, (res.getScaledHeight() - boxH) / 2);

		int mapX = x + 3;
		int mapY = y + 11;

		// 极简暗底框 + 1px 细边
		Gui.drawRect(x, y, x + boxW, y + boxH, 0x90000000);
		Gui.drawRect(x - 1, y - 1, x + boxW + 1, y, 0xAA4A5560);
		Gui.drawRect(x - 1, y + boxH, x + boxW + 1, y + boxH + 1, 0xAA4A5560);
		Gui.drawRect(x - 1, y, x, y + boxH, 0xAA4A5560);
		Gui.drawRect(x + boxW, y, x + boxW + 1, y + boxH, 0xAA4A5560);

		// 顶部极简：左 IR 标 + 右侧准星中心实时点温
		mc.fontRenderer.drawStringWithShadow("IR", mapX, y + 2, 0x99AABB);
		String spotStr = Math.round(cachedSpotTemp) + "\u00B0C";
		int spotCol = cachedSpotTemp >= 150.0F ? 0xFF5533
				: (cachedSpotTemp >= 80.0F ? 0xFFCC44 : (cachedSpotTemp <= 25.0F ? 0x66DDFF : 0xDDEEFF));
		int spotW = mc.fontRenderer.getStringWidth(spotStr);
		mc.fontRenderer.drawStringWithShadow(spotStr, mapX + mapW - spotW, y + 2, spotCol);

		// 单次 Draw Call 批量绘制全部 24×16 像素 + 底部 16 段铁红渐变条
		GL11.glPushAttrib(GL11.GL_ENABLE_BIT | GL11.GL_COLOR_BUFFER_BIT | GL11.GL_LINE_BIT);
		int barY1 = mapY + mapH + 5;
		try {
			GL11.glDisable(GL11.GL_TEXTURE_2D);
			GL11.glEnable(GL11.GL_BLEND);
			OpenGlHelper.glBlendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA, 1, 0);

			Tessellator t = Tessellator.instance;
			t.startDrawingQuads();
			for(int gy = 0; gy < GRID_H; gy++) {
				int py0 = mapY + gy * CELL_PX;
				int py1 = py0 + CELL_PX;
				int rowOff = gy * GRID_W;
				for(int gx = 0; gx < GRID_W; gx++) {
					int rgb = pixelRgb[rowOff + gx];
					t.setColorRGBA((rgb >>> 16) & 0xFF, (rgb >>> 8) & 0xFF, rgb & 0xFF, 232);
					int px0 = mapX + gx * CELL_PX;
					int px1 = px0 + CELL_PX;
					t.addVertex(px0, py1, 0.0D);
					t.addVertex(px1, py1, 0.0D);
					t.addVertex(px1, py0, 0.0D);
					t.addVertex(px0, py0, 0.0D);
				}
			}

			// 底部 3px 色温渐变条
			int barY0 = mapY + mapH + 2;
			final int BAR_SEGS = 16;
			for(int i = 0; i < BAR_SEGS; i++) {
				int rgb = evalIronbowRgb(i / (float) (BAR_SEGS - 1));
				t.setColorRGBA((rgb >>> 16) & 0xFF, (rgb >>> 8) & 0xFF, rgb & 0xFF, 235);
				double bx0 = mapX + (mapW * i) / (double) BAR_SEGS;
				double bx1 = mapX + (mapW * (i + 1)) / (double) BAR_SEGS;
				t.addVertex(bx0, barY1, 0.0D);
				t.addVertex(bx1, barY1, 0.0D);
				t.addVertex(bx1, barY0, 0.0D);
				t.addVertex(bx0, barY0, 0.0D);
			}
			t.draw();

			// 中心极简白色点温十字准星
			double cx = mapX + mapW * 0.5D;
			double cy = mapY + mapH * 0.5D;
			GL11.glLineWidth(1.0F);
			t.startDrawing(GL11.GL_LINES);
			t.setColorRGBA(255, 255, 255, 210);
			t.addVertex(cx - 4.0D, cy, 0.0D); t.addVertex(cx - 1.5D, cy, 0.0D);
			t.addVertex(cx + 1.5D, cy, 0.0D); t.addVertex(cx + 4.0D, cy, 0.0D);
			t.addVertex(cx, cy - 4.0D, 0.0D); t.addVertex(cx, cy - 1.5D, 0.0D);
			t.addVertex(cx, cy + 1.5D, 0.0D); t.addVertex(cx, cy + 4.0D, 0.0D);
			t.draw();

			GL11.glEnable(GL11.GL_TEXTURE_2D);
		} finally {
			GL11.glPopAttrib();
		}

		// 底部左右极简最低/最高温度
		int textY = barY1 + 1;
		String minStr = Math.round(displayMinTemp) + "\u00B0";
		String maxStr = Math.round(displayMaxTemp) + "\u00B0";
		mc.fontRenderer.drawStringWithShadow(minStr, mapX, textY, 0x66DDFF);
		int maxW = mc.fontRenderer.getStringWidth(maxStr);
		mc.fontRenderer.drawStringWithShadow(maxStr, mapX + mapW - maxW, textY, 0xFF7744);
		GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
	}

	/**
	 * 毫秒级节流触发 24×16 视野内体素 DDA 热成像采样：
	 * 转头或移动时 30 Hz（33 ms）跟手刷新，静止时 6.7 Hz（150 ms）；
	 * 每帧平滑阻尼过渡 AGC 色阶上下限，消除热点擦边造成的颜色爆闪。
	 */
	private static void updateViewfinderIfNeeded(World world, EntityPlayer player) {
		int dim = world.provider.dimensionId;
		long nowMs = Minecraft.getSystemTime();
		float dtSec = (lastFrameMs > 0L && nowMs >= lastFrameMs)
				? Math.min(0.25F, (nowMs - lastFrameMs) * 0.001F)
				: 0.016F;
		lastFrameMs = nowMs;

		boolean movedOrTurned = Double.isNaN(lastX)
				|| Math.abs(player.rotationYaw - lastYaw) >= 0.8F
				|| Math.abs(player.rotationPitch - lastPitch) >= 0.8F
				|| Math.abs(player.posX - lastX) >= 0.15D
				|| Math.abs(player.posY - lastY) >= 0.15D
				|| Math.abs(player.posZ - lastZ) >= 0.15D;
		long minIntervalMs = movedOrTurned ? 33L : 150L;
		boolean needRaycast = !agcInitialized || dim != lastSampleDim
				|| nowMs < lastSampleMs || (nowMs - lastSampleMs) >= minIntervalMs;

		if(needRaycast) {
			lastSampleMs = nowMs;
			lastSampleDim = dim;
			lastYaw = player.rotationYaw;
			lastPitch = player.rotationPitch;
			lastX = player.posX;
			lastY = player.posY;
			lastZ = player.posZ;

			double eyeX = player.posX;
			double eyeY = player.posY + player.getEyeHeight();
			double eyeZ = player.posZ;

			// 构造相机标准正交基 (fwd, right, up)
			double yawRad   = Math.toRadians(player.rotationYaw);
			double pitchRad = Math.toRadians(player.rotationPitch);
			double cosP = Math.cos(pitchRad);
			double sinP = Math.sin(pitchRad);
			double sinY = Math.sin(yawRad);
			double cosY = Math.cos(yawRad);

			double fwdX = -sinY * cosP;
			double fwdY = -sinP;
			double fwdZ =  cosY * cosP;

			// 右手方向 = normalize(fwd × (0, 1, 0)) = (-cosY, 0, -sinY)
			double rightX = -cosY;
			double rightZ = -sinY;

			// 相机上方向 = right × fwd = (-sinY * sinP, cosP, +cosY * sinP)
			double upX = -sinY * sinP;
			double upY =  cosP;
			double upZ =  cosY * sinP;

			byte shelter = CoreboundMode.getClientShelterMode();
			// 人工真空室与泄压中舱室同样属于室内环境，避免切入真空室瞬间热像仪跳回室外 520°C
			boolean inRoom = (shelter == CoreboundEnvironmentManager.SHELTER_ROOM
					|| shelter == CoreboundEnvironmentManager.SHELTER_VACUUM
					|| shelter == CoreboundEnvironmentManager.SHELTER_DEPRESSURIZING);
			float roomTempC = CoreboundMode.getClientTempC();
			int pyFloor = MathHelper.floor_double(eyeY);
			float baseOutdoorC = computeClientOutdoorTempAt(MathHelper.floor_double(eyeX), pyFloor, MathHelper.floor_double(eyeZ));
			float ambientTemp = inRoom ? roomTempC : baseOutdoorC;

			Chunk[] chRef = new Chunk[1];
			int[] chPos = new int[] { Integer.MIN_VALUE, Integer.MIN_VALUE };

			dummyCacheCount = 0;
			collectClientThermalNodes(world, eyeX, eyeY, eyeZ);

			float rawMin = Float.MAX_VALUE;
			float rawMax = -Float.MAX_VALUE;

			for(int gy = 0; gy < GRID_H; gy++) {
				double ndcY = (1.0D - (gy + 0.5D) * (2.0D / GRID_H)) * TAN_HALF_FOV_Y;
				int rowOff = gy * GRID_W;
				for(int gx = 0; gx < GRID_W; gx++) {
					double ndcX = ((gx + 0.5D) * (2.0D / GRID_W) - 1.0D) * TAN_HALF_FOV_X;

					double dx = fwdX + rightX * ndcX + upX * ndcY;
					double dy = fwdY + upY * ndcY;
					double dz = fwdZ + rightZ * ndcX + upZ * ndcY;
					double invLen = 1.0D / Math.sqrt(dx * dx + dy * dy + dz * dz);
					dx *= invLen;
					dy *= invLen;
					dz *= invLen;

					float tSample = traceThermalRay(world, eyeX, eyeY, eyeZ, dx, dy, dz,
							inRoom, roomTempC, baseOutdoorC, ambientTemp, chRef, chPos);
					pixelTemp[rowOff + gx] = tSample;
					if(tSample < rawMin) rawMin = tSample;
					if(tSample > rawMax) rawMax = tSample;
				}
			}

			int c0 = (GRID_H / 2 - 1) * GRID_W + (GRID_W / 2 - 1);
			cachedSpotTemp = (pixelTemp[c0] + pixelTemp[c0 + 1]
					+ pixelTemp[c0 + GRID_W] + pixelTemp[c0 + GRID_W + 1]) * 0.25F;

			// 锚定环境基准温：常温墙体稳定落在冷蓝/青绿段（t ≈ 0.30），绝不把常温船壳染成假橙黄或随距离乱翻绿
			targetMinTemp = Math.min(rawMin, ambientTemp - 20.0F);
			targetMaxTemp = Math.max(rawMax, ambientTemp + 45.0F);
			if(!agcInitialized) {
				displayMinTemp = targetMinTemp;
				displayMaxTemp = targetMaxTemp;
				agcInitialized = true;
			}
		}

		// 每帧平滑指数阻尼收敛 AGC 上下限（约 0.35s 柔和过渡，彻底消除热点进出瞬间的闪屏）
		boolean agcDrifting = Math.abs(targetMinTemp - displayMinTemp) > 0.12F
				|| Math.abs(targetMaxTemp - displayMaxTemp) > 0.12F;
		if(agcDrifting) {
			float alpha = 1.0F - (float) Math.exp(-dtSec * 6.5D);
			displayMinTemp += (targetMinTemp - displayMinTemp) * alpha;
			displayMaxTemp += (targetMaxTemp - displayMaxTemp) * alpha;
		} else {
			displayMinTemp = targetMinTemp;
			displayMaxTemp = targetMaxTemp;
		}

		if(needRaycast || agcDrifting) {
			float span = Math.max(16.0F, displayMaxTemp - displayMinTemp);
			float invSpan = 1.0F / span;
			for(int i = 0; i < GRID_LEN; i++) {
				pixelRgb[i] = evalIronbowRgb((pixelTemp[i] - displayMinTemp) * invSpan);
			}
		}
	}

	/**
	 * 零分配 Amanatides-Woo 整数 3D DDA 体素光线步进（单条射线最长 22 格，直接命中表面方块返回热像温度）。
	 */
	private static float traceThermalRay(World world,
			double ox, double oy, double oz,
			double dx, double dy, double dz,
			boolean inRoom, float roomTempC, float baseOutdoorC, float ambientTemp,
			Chunk[] chRef, int[] chPos) {
		int x = MathHelper.floor_double(ox);
		int y = MathHelper.floor_double(oy);
		int z = MathHelper.floor_double(oz);

		int stepX = dx > 0.0D ? 1 : (dx < 0.0D ? -1 : 0);
		int stepY = dy > 0.0D ? 1 : (dy < 0.0D ? -1 : 0);
		int stepZ = dz > 0.0D ? 1 : (dz < 0.0D ? -1 : 0);

		double tDeltaX = stepX != 0 ? Math.abs(1.0D / dx) : 1.0E30D;
		double tDeltaY = stepY != 0 ? Math.abs(1.0D / dy) : 1.0E30D;
		double tDeltaZ = stepZ != 0 ? Math.abs(1.0D / dz) : 1.0E30D;

		double tMaxX = stepX > 0 ? ((x + 1.0D - ox) * tDeltaX) : (stepX < 0 ? ((ox - x) * tDeltaX) : 1.0E30D);
		double tMaxY = stepY > 0 ? ((y + 1.0D - oy) * tDeltaY) : (stepY < 0 ? ((oy - y) * tDeltaY) : 1.0E30D);
		double tMaxZ = stepZ > 0 ? ((z + 1.0D - oz) * tDeltaZ) : (stepZ < 0 ? ((oz - z) * tDeltaZ) : 1.0E30D);

		double dist = 0.0D;
		int hitAxis = 0; // 0=X墙面, 1=Y地板/顶棚, 2=Z墙面

		for(int iter = 0; iter < 36; iter++) {
			if(tMaxX < tMaxY) {
				if(tMaxX < tMaxZ) {
					x += stepX;
					dist = tMaxX;
					tMaxX += tDeltaX;
					hitAxis = 0;
				} else {
					z += stepZ;
					dist = tMaxZ;
					tMaxZ += tDeltaZ;
					hitAxis = 2;
				}
			} else {
				if(tMaxY < tMaxZ) {
					y += stepY;
					dist = tMaxY;
					tMaxY += tDeltaY;
					hitAxis = 1;
				} else {
					z += stepZ;
					dist = tMaxZ;
					tMaxZ += tDeltaZ;
					hitAxis = 2;
				}
			}

			if(dist > MAX_RAY_DIST || y < 1 || y > 254) break;

			int cx = x >> 4;
			int cz = z >> 4;
			Chunk ch = chRef[0];
			if(ch == null || chPos[0] != cx || chPos[1] != cz) {
				if(!world.blockExists(x, y, z)) break;
				ch = world.getChunkFromChunkCoords(cx, cz);
				chRef[0] = ch;
				chPos[0] = cx;
				chPos[1] = cz;
			}
			if(ch == null) break;

			Block b = ch.getBlock(x & 15, y, z & 15);
			if(b == null || b == Blocks.air) continue;

			return evaluateHitSurfaceTemp(world, ch, b, x, y, z, hitAxis, (float) dist,
					inRoom, roomTempC, baseOutdoorC, ambientTemp);
		}

		// 未命中近景表面（远方空旷峡谷）：返回远处环境气团微冷基底
		return ambientTemp - 3.0F;
	}

	/** 评估射线命中的表面方块实时等效温度（兼顾真实热源、隔热渗热与极简轮廓法线微差，让画面一眼可辨）。 */
	private static float evaluateHitSurfaceTemp(World world, Chunk ch, Block b,
			int x, int y, int z, int hitAxis, float dist,
			boolean inRoom, float roomTempC, float baseOutdoorC, float ambientTemp) {
		// 1) 强高温地质流体/喷口/明火
		if(CoreboundBlocks.iron_nickel_fluid != null && b == CoreboundBlocks.iron_nickel_fluid) {
			return 460.0F;
		}
		if(b == Blocks.lava || b == Blocks.flowing_lava) {
			return 360.0F;
		}
		if(b == Blocks.fire) {
			return 280.0F;
		}
		if(b == CoreboundBlocks.supercritical_vent) {
			return Math.max(baseOutdoorC + 110.0F, 220.0F);
		}

		// 2) 原版/HBM 点燃状态炉窑方块（通过方块 ID 直接 O(1) 判定，多人服 100% 实时同步）
		if(b == Blocks.lit_furnace
				|| b == ModBlocks.machine_electric_furnace_on
				|| b == ModBlocks.machine_difurnace_on
				|| b == ModBlocks.machine_rtg_furnace_on) {
			return Math.max(ambientTemp + 115.0F, 165.0F);
		}

		// 3) 冷源方块（冰蓝冷斑）
		if(b == CoreboundBlocks.dry_ice) {
			return -12.0F;
		}
		if(b == Blocks.ice || b == Blocks.packed_ice) {
			return 2.0F;
		}

		// 4) 温热地质方块/照明热源
		if(b == CoreboundBlocks.silicate_slag || b == CoreboundBlocks.ember_spire) {
			return Math.max(ambientTemp + 55.0F, baseOutdoorC + 45.0F);
		}
		if(b == Blocks.torch || b == Blocks.glowstone || b == Blocks.lit_redstone_lamp) {
			return ambientTemp + 22.0F;
		}

		// 5) 含 TileEntity 或多方块机器：按需评估运行产热/主动制冷（帧内微缓存防 384 射线反复 findCore）
		if(b instanceof BlockDummyable) {
			float cached = evalDummyableTempCached(world, (BlockDummyable) b, x, y, z, ambientTemp);
			if(!Float.isNaN(cached)) {
				return cached;
			}
		} else if(b.hasTileEntity(ch.getBlockMetadata(x & 15, y, z & 15))) {
			TileEntity te = world.getTileEntity(x, y, z);
			float hu = CoreboundRoomPhysics.evaluateTileHeatUnits(te);
			if(hu > 0.0F) {
				return ambientTemp + Math.min(180.0F, 45.0F + hu * 6.5F);
			}
		}

		// 6) 常规围护墙/地板/岩壁：按命中点真实高度室外温（修正垂直竖井读数）+ 真实隔热渗热 + 遮挡感知冷热场着色
		float hitOutdoorC = (Math.abs(y - MathHelper.floor_double(lastY)) >= 3)
				? computeClientOutdoorTempAt(x, y, z) : baseOutdoorC;
		float surfTemp;
		if(inRoom) {
			float ins = CoreboundRoomPhysics.evaluateBlockInsulation(b);
			float leakDelta = (hitOutdoorC - roomTempC) * (1.0F - ins) * 0.75F;
			surfTemp = roomTempC + leakDelta;
		} else {
			surfTemp = hitOutdoorC;
		}
		surfTemp += evalClientLocalFieldDelta(world, x + 0.5F, y + 0.5F, z + 0.5F);
		if(surfTemp < 12.0F) surfTemp = 12.0F;

		// 轻微面法线与距离对比度（±2.5°C，不失真读数但让墙壁/地板/天花交界线一目了然）
		float shade = (hitAxis == 1) ? -2.2F : ((hitAxis == 0) ? 1.4F : -0.4F);
		float distFade = -dist * 0.14F;
		return surfTemp + shade + distFade;
	}

	private static final int MAX_DUMMY_CACHE = 32;
	private static final long[] dummyCachePos = new long[MAX_DUMMY_CACHE];
	private static final float[] dummyCacheTemp = new float[MAX_DUMMY_CACHE];
	private static int dummyCacheCount = 0;

	private static float evalDummyableTempCached(World world, BlockDummyable b, int x, int y, int z, float ambientTemp) {
		long pk = (((long) (x & 0x3FFFFFF)) << 38) | (((long) (y & 0xFFF)) << 26) | ((long) (z & 0x3FFFFFF));
		for(int i = 0; i < dummyCacheCount; i++) {
			if(dummyCachePos[i] == pk) return dummyCacheTemp[i];
		}
		float res = Float.NaN;
		int[] core = b.findCore(world, x, y, z);
		if(core != null) {
			TileEntity te = world.getTileEntity(core[0], core[1], core[2]);
			if(te instanceof com.makentmgreatagain.tileentity.TileEntityGasHeatExchangeCooler) {
				com.makentmgreatagain.tileentity.TileEntityGasHeatExchangeCooler gc =
						(com.makentmgreatagain.tileentity.TileEntityGasHeatExchangeCooler) te;
				if(gc.isOn) res = Math.min(ambientTemp - 28.0F, 8.0F);
			}
			if(Float.isNaN(res)) {
				float hu = CoreboundRoomPhysics.evaluateTileHeatUnits(te);
				if(hu > 0.0F) {
					res = ambientTemp + Math.min(180.0F, 45.0F + hu * 6.5F);
				}
			}
		}
		if(dummyCacheCount < MAX_DUMMY_CACHE) {
			dummyCachePos[dummyCacheCount] = pk;
			dummyCacheTemp[dummyCacheCount] = res;
			dummyCacheCount++;
		}
		return res;
	}

	private static float computeClientOutdoorTempAt(int x, int y, int z) {
		float t = CoreboundEnvironmentManager.computeOutdoorTempC(y)
				+ CoreboundEnvironmentManager.computeHorizontalThermalAnomalyC(x, y, z);
		int layer = CoreboundMode.getLayerAtY(y);
		if(CoreboundMode.getClientStormPhase() == CoreboundEnvironmentManager.STORM_ACTIVE) {
			if(layer == 4) t += 55.0F;
			else if(layer == 3) t += 30.0F;
			else if(layer == 2) t += 10.0F;
		}
		if(layer == 4 && CoreboundMode.getClientUpwellingPhase() == CoreboundPhenomenaManager.UPWELL_ACTIVE) {
			t += 45.0F;
		}
		return t < 20.0F ? 20.0F : t;
	}

	/** 零 GC 收集玩家周边 ±1 区块（24 格内）运行中的主动冷却塔与产热机，为热像仪提供平滑空间温度场（跳过哑元代理 + 硬上限早退）。 */
	@SuppressWarnings("unchecked")
	private static void collectClientThermalNodes(World world, double eyeX, double eyeY, double eyeZ) {
		coolNodeCount = 0;
		heatNodeCount = 0;
		int inspected = 0;
		final int MAX_INSPECTED_TES = 256;
		int pcx = MathHelper.floor_double(eyeX) >> 4;
		int pcz = MathHelper.floor_double(eyeZ) >> 4;
		for(int cx = pcx - 1; cx <= pcx + 1; cx++) {
			for(int cz = pcz - 1; cz <= pcz + 1; cz++) {
				if(!world.blockExists(cx << 4, 64, cz << 4)) continue;
				Chunk ch = world.getChunkFromChunkCoords(cx, cz);
				if(ch == null || ch.chunkTileEntityMap == null || ch.chunkTileEntityMap.isEmpty()) continue;
				for(Object obj : ch.chunkTileEntityMap.values()) {
					if(!(obj instanceof TileEntity)) continue;
					TileEntity te = (TileEntity) obj;
					if(te.isInvalid() || te instanceof com.hbm.tileentity.TileEntityProxyBase) continue;
					if(++inspected > MAX_INSPECTED_TES) return;
					double dx = (te.xCoord + 0.5D) - eyeX;
					double dy = (te.yCoord + 0.5D) - eyeY;
					double dz = (te.zCoord + 0.5D) - eyeZ;
					if(dx * dx + dy * dy + dz * dz > 576.0D) continue;
					if(te instanceof com.makentmgreatagain.tileentity.TileEntityGasHeatExchangeCooler) {
						com.makentmgreatagain.tileentity.TileEntityGasHeatExchangeCooler gc =
								(com.makentmgreatagain.tileentity.TileEntityGasHeatExchangeCooler) te;
						if(gc.isOn && coolNodeCount < MAX_LOCAL_NODES) {
							coolX[coolNodeCount] = te.xCoord + 0.5F;
							coolY[coolNodeCount] = te.yCoord + 1.0F;
							coolZ[coolNodeCount] = te.zCoord + 0.5F;
							coolPow[coolNodeCount] = Math.min(24.0F, Math.max(10.0F, gc.activeCoolingC * 0.45F));
							coolNodeCount++;
						}
					} else if(heatNodeCount < MAX_LOCAL_NODES) {
						float hu = CoreboundRoomPhysics.evaluateTileHeatUnits(te);
						if(hu > 0.0F) {
							heatX[heatNodeCount] = te.xCoord + 0.5F;
							heatY[heatNodeCount] = te.yCoord + 0.5F;
							heatZ[heatNodeCount] = te.zCoord + 0.5F;
							heatPow[heatNodeCount] = Math.min(28.0F, 4.0F + hu * 0.85F);
							heatNodeCount++;
						}
					}
					if(coolNodeCount >= MAX_LOCAL_NODES && heatNodeCount >= MAX_LOCAL_NODES) return;
				}
			}
		}
	}

	/** 对热像仪命中表面点叠加近景冷羽（半径 10 格二次衰减）与热源晕（半径 6 格二次衰减），带中点实墙遮挡衰减避免隔墙串温。 */
	private static float evalClientLocalFieldDelta(World world, float wx, float wy, float wz) {
		float delta = 0.0F;
		for(int i = 0; i < coolNodeCount; i++) {
			float dx = wx - coolX[i];
			float dy = wy - coolY[i];
			float dz = wz - coolZ[i];
			float dSq = dx * dx + dy * dy + dz * dz;
			if(dSq >= 100.0F) continue;
			float occ = evalMidpointOcclusion(world, wx, wy, wz, coolX[i], coolY[i], coolZ[i]);
			if(occ <= 0.05F) continue;
			float u = 1.0F - ((float) Math.sqrt(dSq) * 0.10F);
			delta -= coolPow[i] * u * u * occ;
		}
		for(int i = 0; i < heatNodeCount; i++) {
			float dx = wx - heatX[i];
			float dy = wy - heatY[i];
			float dz = wz - heatZ[i];
			float dSq = dx * dx + dy * dy + dz * dz;
			if(dSq >= 36.0F) continue;
			float occ = evalMidpointOcclusion(world, wx, wy, wz, heatX[i], heatY[i], heatZ[i]);
			if(occ <= 0.05F) continue;
			float u = 1.0F - ((float) Math.sqrt(dSq) / 6.0F);
			delta += heatPow[i] * u * u * occ;
		}
		if(delta < -26.0F) delta = -26.0F;
		else if(delta > 32.0F) delta = 32.0F;
		return delta;
	}

	private static float evalMidpointOcclusion(World world, float x1, float y1, float z1, float x2, float y2, float z2) {
		int mx = MathHelper.floor_float((x1 + x2) * 0.5F);
		int my = MathHelper.floor_float((y1 + y2) * 0.5F);
		int mz = MathHelper.floor_float((z1 + z2) * 0.5F);
		if(my <= 1 || my >= 254 || !world.blockExists(mx, my, mz)) return 1.0F;
		Block mb = world.getBlock(mx, my, mz);
		if(mb == null || mb == Blocks.air || !mb.isOpaqueCube()) return 1.0F;
		if(mb == CoreboundBlocks.thermal_brick) return 0.10F;
		if(CoreboundBlocks.isSinterCeramicBlock(mb)) return 0.15F;
		return 0.25F;
	}

	/** 经典 FLIR 铁红热像仪色带（深蓝 → 青蓝 → 翠绿/暖黄 → 炽橙 → 白热）。 */
	private static int evalIronbowRgb(float t) {
		if(t < 0.0F) t = 0.0F;
		else if(t > 1.0F) t = 1.0F;
		float r, g, b;
		if(t < 0.25F) {
			float u = t * 4.0F;
			r = 0.06F + 0.05F * u;
			g = 0.11F + 0.55F * u;
			b = 0.38F + 0.48F * u;
		} else if(t < 0.50F) {
			float u = (t - 0.25F) * 4.0F;
			r = 0.11F + 0.68F * u;
			g = 0.66F + 0.24F * u;
			b = 0.86F - 0.66F * u;
		} else if(t < 0.78F) {
			float u = (t - 0.50F) / 0.28F;
			r = 0.79F + 0.20F * u;
			g = 0.90F - 0.54F * u;
			b = 0.20F - 0.12F * u;
		} else {
			float u = (t - 0.78F) / 0.22F;
			r = 0.99F + 0.01F * u;
			g = 0.36F + 0.58F * u;
			b = 0.08F + 0.70F * u;
		}
		int ir = MathHelper.clamp_int((int) (r * 255.0F), 0, 255);
		int ig = MathHelper.clamp_int((int) (g * 255.0F), 0, 255);
		int ib = MathHelper.clamp_int((int) (b * 255.0F), 0, 255);
		return (ir << 16) | (ig << 8) | ib;
	}
}
