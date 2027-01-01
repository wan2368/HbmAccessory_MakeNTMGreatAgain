package com.makentmgreatagain.corebound;

import java.util.Random;

import com.hbm.blocks.BlockDummyable;
import com.hbm.blocks.ModBlocks;
import com.hbm.blocks.generic.BlockNTMFlower;
import com.hbm.blocks.machine.MachineEPress;
import com.hbm.blocks.machine.MachineFluidTank;
import com.hbm.blocks.machine.Spotlight;
import com.hbm.blocks.network.MachineBatterySocket;
import com.hbm.handler.MultiblockHandlerXR;
import com.hbm.inventory.fluid.Fluids;
import com.hbm.items.ModItems;
import com.hbm.items.food.ItemConserve;
import com.hbm.items.machine.ItemBatteryPack;
import com.hbm.items.machine.ItemCircuit;
import com.hbm.items.machine.ItemRTGPellet;
import com.hbm.tileentity.machine.TileEntityMachineEPress;
import com.hbm.tileentity.machine.TileEntityMachineRTG;
import com.hbm.tileentity.machine.TileEntityMachineShredder;
import com.hbm.tileentity.machine.storage.TileEntityBatteryBase;
import com.hbm.tileentity.machine.storage.TileEntityBatterySocket;
import com.hbm.tileentity.machine.storage.TileEntityCrateBase;
import com.hbm.tileentity.machine.storage.TileEntityMachineFluidTank;
import com.makentmgreatagain.MakeNTMGreatAgain;
import com.makentmgreatagain.blocks.BlockElectrolyzerReborn;
import com.makentmgreatagain.europa.ItemEuropaPLSS;
import com.makentmgreatagain.tileentity.TileEntityElectrolyzerReborn;

import cpw.mods.fml.common.registry.GameRegistry;

import net.minecraft.block.Block;
import net.minecraft.init.Blocks;
import net.minecraft.init.Items;
import net.minecraft.inventory.IInventory;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;
import net.minecraft.nbt.NBTTagString;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.tileentity.TileEntitySign;
import net.minecraft.util.StatCollector;
import net.minecraft.world.World;
import net.minecraftforge.common.util.ForgeDirection;

/**
 * 「落日七号（Sunset-7）」形态 A · 全金属/复合装甲重创失事地航盾构母舰（56 × 19 × 19）。
 *
 * <p>零混凝土、100% 航空/深地重合金结构：
 * <ul>
 *   <li>外壳与承压骨架：钨装饰块、粒子加速器黑镀层、复合网格砖、落日七号破损装甲、钢/钛/铝/铅装饰块与金属格栅；</li>
 *   <li>全艇多处重度事故战损：外肋崩缺、上层管廊顶板塌方落石压溃、舰桥右舷舷窗撞裂挤岩、过道破损格栅与半数熄灭应急灯、船尾流线金属尾锥重度撕裂压毁；</li>
 *   <li>完整能源与开局底子：双 256,000 mB 大储罐（水 + 氧气内置氧气转轮）、4×RTG 直连 3×高压电池座与防软锁物资箱。</li>
 * </ul></p>
 */
public final class CoreboundBaseBuilder {

	public static final int CENTER_Y      = 205;
	public static final int LOWER_FLOOR_Y = 199; // 下层甲板地坪（人物站 Y=200..203）
	public static final int MID_FLOOR_Y   = 204; // 中层主甲板地坪（人物站 Y=205..208）
	public static final int UPPER_FLOOR_Y = 209; // 上层管廊地坪（人物站 Y=210..212）

	public static final int SPAWN_X = 7;
	public static final int SPAWN_Y = 205;
	public static final int SPAWN_Z = 0;

	/** HBM BlockGrate 顶面齐平元数据（0.875..1.000）。 */
	private static final int GRATE_TOP_FLUSH = 7;
	/** HBM BlockPipe 沿 X 轴水平铺设元数据（柱状方块 4=X 轴，8=Z 轴，0=Y 轴）。 */
	private static final int PIPE_AXIS_X = 4;
	/** HBM BlockDecoModel (deco_computer / filing_cabinet) 朝向元数据（0=北, 4=南, 8=西, 12=东）。 */
	private static final int COMPUTER_FACE_WEST  = 8;
	private static final int COMPUTER_FACE_SOUTH = 4;
	private static final int CABINET_FACE_SOUTH  = 4;
	/** HBM BlockDecoCRT / BlockDecoToaster (variant * 4 + dir) 常用元数据。 */
	private static final int CRT_BROKEN_WEST     = 1 * 4 + 3;
	private static final int CRT_BLINKING_SOUTH  = 2 * 4 + 2;
	private static final int CRT_BSOD_WEST       = 3 * 4 + 3;
	private static final int TOASTER_STEEL_SOUTH = 1 * 4 + 2;
	/** HBM DecoTapeRecorder 朝向元数据（3=南, 4=西）。 */
	private static final int TAPE_FACE_SOUTH     = 3;
	private static final int TAPE_FACE_WEST      = 4;

	private CoreboundBaseBuilder() {}

	/** 判断某方块坐标是否位于「落日七号」完好耐压主舱体内（X ∈ [-10, +14]）。 */
	public static boolean isInsideIntactHull(int x, int y, int z) {
		if(x < -10 || x > 14) return false;
		double dz = z / 8.0D;
		double dy = (y - CENTER_Y) / 8.0D;
		return (dz * dz + dy * dy) <= 1.0D;
	}

	private static Block glassBlock() {
		return com.makentmgreatagain.init.ModBlocks.glass_erbium != null
				? com.makentmgreatagain.init.ModBlocks.glass_erbium : ModBlocks.glass_boron;
	}

	// ---- 全金属/复合装甲材质快捷访问器（彻底禁用混凝土；五大船体金属全部改用落日七号专属强化块防早期偷鸡） ----
	private static Block bTungsten()  { return CoreboundBlocks.reinforced_tungsten != null ? CoreboundBlocks.reinforced_tungsten : Blocks.iron_block; }
	private static Block bSteel()     { return CoreboundBlocks.reinforced_steel != null ? CoreboundBlocks.reinforced_steel : bTungsten(); }
	private static Block bTitanium()  { return CoreboundBlocks.reinforced_titanium != null ? CoreboundBlocks.reinforced_titanium : bSteel(); }
	private static Block bAlum()      { return CoreboundBlocks.reinforced_aluminium != null ? CoreboundBlocks.reinforced_aluminium : bTitanium(); }
	private static Block bLead()      { return CoreboundBlocks.reinforced_lead != null ? CoreboundBlocks.reinforced_lead : bSteel(); }
	private static Block bCompound()  { return ModBlocks.brick_compound != null ? ModBlocks.brick_compound : bSteel(); }
	private static Block bStairs()    { return ModBlocks.brick_compound_stairs != null ? ModBlocks.brick_compound_stairs : Blocks.stone_brick_stairs; }
	private static Block bDarkPlate() { return CoreboundBlocks.carbon_steel_armor != null ? CoreboundBlocks.carbon_steel_armor : bTungsten(); }
	private static Block bPlating()   { return CoreboundBlocks.reinforced_steel != null ? CoreboundBlocks.reinforced_steel : bTungsten(); }
	private static Block bStripe()    { return ModBlocks.block_dura_steel != null ? ModBlocks.block_dura_steel : bCompound(); }
	private static Block bYellow()    { return CoreboundBlocks.reinforced_red_copper != null ? CoreboundBlocks.reinforced_red_copper : bCompound(); }
	private static Block bWreck()     { return CoreboundBlocks.wreck_hull != null ? CoreboundBlocks.wreck_hull : bSteel(); }
	private static Block bThermal()   { return CoreboundBlocks.thermal_brick != null ? CoreboundBlocks.thermal_brick : bTungsten(); }
	private static Block bScaffold()  { return ModBlocks.steel_scaffold != null ? ModBlocks.steel_scaffold : bSteel(); }
	private static Block bGrate()     { return ModBlocks.steel_grate != null ? ModBlocks.steel_grate : bSteel(); }
	private static Block bPipe()      { return ModBlocks.deco_pipe_framed != null ? ModBlocks.deco_pipe_framed : bSteel(); }
	private static Block bRustPipe()  { return ModBlocks.deco_pipe_framed_rusted != null ? ModBlocks.deco_pipe_framed_rusted : bPipe(); }

	/** 在 (0, 205, 0) 周围一次性建造全金属重度战损「落日七号」地航盾构母舰。 */
	public static void build(World world) {
		if(world == null || world.isRemote) return;

		boolean prevSpotlight = Spotlight.disableOnGeneration;
		Spotlight.disableOnGeneration = false;
		try {
			carveCavernAndBoreTunnel(world);
			buildAllMetalPressureHull(world);
			buildGiantTbmDrillHead(world);
			buildStabilizerClampsAndSpine(world);
			buildLowerDeck(world);
			buildMiddleDeck(world);
			buildUpperGallery(world);
			applySevereInteriorAndHullDamage(world);
			buildMangledAllMetalStern(world);
			installDoorsPowerTanksAndLoot(world);
			MakeNTMGreatAgain.LOG.info("[Corebound] Built all-metal heavily damaged Sunset-7 earth-cruiser.");
		} finally {
			Spotlight.disableOnGeneration = prevSpotlight;
		}
	}

	// =========================================================================
	// 1. 雕刻包裹母舰的坍塌主洞室 + 东侧圆形盾构隧道
	// =========================================================================

	private static void carveCavernAndBoreTunnel(World w) {
		Block rock = CoreboundBlocks.vesicular_rock != null ? CoreboundBlocks.vesicular_rock : Blocks.stone;
		Block slag = CoreboundBlocks.silicate_slag != null ? CoreboundBlocks.silicate_slag : rock;
		Random rng = new Random(0x5707BEEFL);

		for(int x = -27; x <= 15; x++) {
			for(int z = -14; z <= 14; z++) {
				for(int y = 195; y <= 217; y++) {
					double nx = (x + 5.0D) / 23.0D;
					double nz = z / 13.4D;
					double ny = (y - (CENTER_Y + 0.5D)) / 10.6D;
					double noise = (Math.sin(x * 0.27D + z * 0.31D) + Math.cos(y * 0.35D - x * 0.19D)) * 0.05D;
					double env = nx * nx * 0.65D + nz * nz + ny * ny;

					if(env < 1.03D + noise) {
						if(y <= 196) {
							if(w.isAirBlock(x, y, z)) set(w, x, y, z, rock, 0);
						} else {
							w.setBlockToAir(x, y, z);
						}
					}
				}
			}
		}

		for(int x = 16; x <= 32; x++) {
			double boreR = (x <= 25) ? (10.4D - (x - 16) * 0.18D) : Math.max(1.5D, 8.6D - (x - 25) * 1.15D);
			for(int z = -12; z <= 12; z++) {
				for(int y = 194; y <= 216; y++) {
					int dy = y - CENTER_Y;
					double d = Math.sqrt(z * z + dy * dy);
					if(x <= 26) {
						if(d <= boreR) {
							if(y <= 196) set(w, x, y, z, rock, 0);
							else w.setBlockToAir(x, y, z);
						} else if(d <= boreR + 1.4D) {
							set(w, x, y, z, rng.nextFloat() < 0.38F ? slag : rock, 0);
						}
					} else {
						if(d <= boreR + 1.8D) {
							set(w, x, y, z, rng.nextFloat() < 0.50F ? slag : rock, 0);
						}
					}
				}
			}
		}
	}

	// =========================================================================
	// 2. 全金属/复合装甲耐压船体（零混凝土！带剧烈全艇撕裂、凹陷、焦痕与裸露钢骨）
	// =========================================================================

	private static void buildAllMetalPressureHull(World w) {
		Block tungsten  = bTungsten();
		Block steel     = bSteel();
		Block compound  = bCompound();
		Block darkPlate = bDarkPlate();
		Block wreck     = bWreck();
		Block thermal   = bThermal();
		Block slag      = CoreboundBlocks.silicate_slag != null ? CoreboundBlocks.silicate_slag : thermal;
		Block scaffold  = bScaffold();
		Block stripe    = bStripe();

		for(int x = -10; x <= 14; x++) {
			boolean ribRing = (x == -10 || x == -4 || x == 2 || x == 8 || x == 14);
			for(int z = -9; z <= 9; z++) {
				for(int y = 196; y <= 214; y++) {
					int dy = y - CENTER_Y;
					double dist = Math.sqrt(z * z + dy * dy);
					double oct  = Math.max(Math.abs(z), Math.abs(dy)) * 0.65D + (Math.abs(z) + Math.abs(dy)) * 0.28D;
					double metric = dist * 0.55D + oct * 0.45D;

					// 强烈斜向摩擦战损带 + 多点撞击区
					double scrape = Math.sin(x * 0.31D + z * 0.39D - dy * 0.33D)
							+ Math.cos(x * 0.21D - dy * 0.47D + z * 0.18D) * 0.75D;
					int h = ((x * 73856093) ^ (y * 19349663) ^ (z * 83492791)) & 0xFF;
					boolean extremeScar = (scrape > 0.72D);
					boolean medScar     = (scrape > 0.18D);

					if(ribRing && metric > 7.6D && metric <= 8.55D) {
						// 外凸钨钢肋环大面积崩缺、弯曲露钢骨与焦黑破损甲
						if(extremeScar && x != -10 && x != 14) {
							if(h < 95) w.setBlockToAir(x, y, z);
							else if(h < 180) set(w, x, y, z, scaffold, 0);
							else set(w, x, y, z, wreck, 0);
						} else if(medScar && h < 160) {
							set(w, x, y, z, (h < 90) ? wreck : compound, 0);
						} else {
							set(w, x, y, z, tungsten, 0);
						}
					} else if(metric > 6.9D && metric <= 7.85D) {
						// 全金属双层外壳（钨钢/黑镀层/复合网格砖/焦灼破损装甲/热熔渣擦痕，零混凝土）
						if(extremeScar) {
							if(h < 90) set(w, x, y, z, wreck, 0);
							else if(h < 155) set(w, x, y, z, compound, 0);
							else if(h < 210) set(w, x, y, z, slag, 0);
							else set(w, x, y, z, scaffold, 0);
						} else if(medScar && h < 175) {
							if(h < 95) set(w, x, y, z, wreck, 0);
							else if(h < 145) set(w, x, y, z, steel, 0);
							else set(w, x, y, z, compound, 0);
						} else if(dy <= -5) {
							set(w, x, y, z, thermal, 0);
						} else if(dy == 0) {
							set(w, x, y, z, compound, 0);
						} else if(dy >= 5) {
							set(w, x, y, z, darkPlate, 0);
						} else {
							set(w, x, y, z, tungsten, 0);
						}
					} else if(metric <= 6.9D) {
						w.setBlockToAir(x, y, z);
					}
				}
			}
		}

		// 前部舰首重装甲封头壁（X = +14，全金属）
		for(int z = -7; z <= 7; z++) {
			for(int y = 198; y <= 212; y++) {
				int dy = y - CENTER_Y;
				if(Math.sqrt(z * z + dy * dy) <= 7.2D) {
					boolean trim = (y == MID_FLOOR_Y || y == UPPER_FLOOR_Y || y == LOWER_FLOOR_Y);
					set(w, 14, y, z, trim ? compound : steel, 0);
				}
			}
		}

		// 后部隔爆重型全金属总舱壁（X = -10，钨钢+钢+破损装甲+低温危险条纹门框）
		for(int z = -7; z <= 7; z++) {
			for(int y = 198; y <= 212; y++) {
				int dy = y - CENTER_Y;
				if(Math.sqrt(z * z + dy * dy) <= 7.2D) {
					boolean doorFrame = (Math.abs(z) <= 1 && y >= 200 && y <= 202);
					boolean stiffener = (y == LOWER_FLOOR_Y || y == MID_FLOOR_Y || y == UPPER_FLOOR_Y || Math.abs(z) == 4);
					int h = ((z * 31) ^ (y * 17)) & 7;
					if(doorFrame) {
						set(w, -10, y, z, stripe, 0);
					} else if(stiffener) {
						set(w, -10, y, z, (h < 3) ? wreck : tungsten, 0);
					} else {
						set(w, -10, y, z, (h < 3) ? wreck : ((h < 5) ? compound : steel), 0);
					}
				}
			}
		}

		// 船底实心金属支撑龙骨墩（Y = 196..197）
		for(int x = -10; x <= 14; x++) {
			for(int z = -4; z <= 4; z++) {
				if(Math.abs(z) == 4 || x == -10 || x == -4 || x == 2 || x == 8 || x == 14) {
					set(w, x, 196, z, tungsten, 0);
					set(w, x, 197, z, darkPlate, 0);
				}
			}
		}
	}

	// =========================================================================
	// 3. 舰首巨型全金属盾构钻头总成（X ∈ [+15, +31]）
	// =========================================================================

	private static void buildGiantTbmDrillHead(World w) {
		Block tungsten  = bTungsten();
		Block steel     = bSteel();
		Block titanium  = bTitanium();
		Block darkPlate = bDarkPlate();
		Block stripe    = bStripe();
		Block yellow    = bYellow();
		Block wreck     = bWreck();
		Block glowCore  = CoreboundBlocks.volcanic_crystal_ore != null ? CoreboundBlocks.volcanic_crystal_ore : Blocks.glowstone;
		Block lamp      = ModBlocks.spotlight_incandescent;

		// A. 驱动颈部与 4 根粗壮全金属液压推力活塞（X = +15..+17）
		for(int x = 15; x <= 17; x++) {
			for(int z = -9; z <= 9; z++) {
				for(int y = 196; y <= 214; y++) {
					int dy = y - CENTER_Y;
					double d = Math.sqrt(z * z + dy * dy);
					if(d <= 3.6D) {
						set(w, x, y, z, (x == 16) ? glowCore : tungsten, 0);
					} else if(x <= 16 && d >= 7.8D && d <= 9.2D) {
						set(w, x, y, z, (x == 15) ? stripe : tungsten, 0);
					} else if(Math.abs(Math.abs(z) - Math.abs(dy)) <= 1 && Math.abs(z) >= 4 && Math.abs(z) <= 6) {
						set(w, x, y, z, (x == 16) ? titanium : yellow, 0);
					}
				}
			}
		}

		// B. 巨型 19×19 盾构主刀盘（X = +18..+19）
		for(int x = 18; x <= 19; x++) {
			for(int z = -9; z <= 9; z++) {
				for(int y = 196; y <= 214; y++) {
					int dy = y - CENTER_Y;
					double d = Math.sqrt(z * z + dy * dy);
					if(d > 9.3D) continue;
					boolean outerRing = (d >= 7.8D);
					boolean spoke = (Math.abs(z) <= 1 || Math.abs(dy) <= 1 || Math.abs(Math.abs(z) - Math.abs(dy)) <= 1);
					if(outerRing) {
						set(w, x, y, z, (x == 19) ? wreck : tungsten, 0);
					} else if(spoke) {
						set(w, x, y, z, (x == 19 && d > 3.0D) ? tungsten : steel, 0);
					} else if(x == 18) {
						set(w, x, y, z, (d > 4.2D && d < 5.6D) ? glowCore : darkPlate, 0);
					}
				}
			}
		}

		// C. 12 格长巨型多刃螺旋钨钢破岩钻锥（X = +20..+31）
		for(int x = 20; x <= 31; x++) {
			int step = x - 20;
			double r = Math.max(1.0D, 8.4D - step * 0.67D);

			for(int z = -9; z <= 9; z++) {
				for(int y = 196; y <= 214; y++) {
					int dy = y - CENTER_Y;
					double d = Math.sqrt(z * z + dy * dy);
					if(d > r + 0.55D) continue;

					double ang = Math.atan2(dy, z);
					double spiral = Math.sin(ang * 3.0D + step * 0.62D);
					boolean isRidge = (d >= r - 1.15D && spiral > 0.25D);
					boolean isCoreShaft = (d <= Math.max(1.2D, r - 2.2D));

					if(x >= 30) {
						set(w, x, y, z, (x == 31) ? glowCore : tungsten, 0);
					} else if(isRidge) {
						set(w, x, y, z, ((step + Math.abs(z)) % 3 == 0) ? wreck : tungsten, 0);
					} else if(d <= r - 0.55D) {
						if(isCoreShaft && (step % 4 == 2) && d > r - 2.8D) {
							set(w, x, y, z, glowCore, 0);
						} else {
							set(w, x, y, z, (step % 2 == 0) ? steel : darkPlate, 0);
						}
					}
				}
			}
		}

		if(lamp != null) {
			set(w, 16, 213,  0, lamp, 2);
			set(w, 16, 205, -9, lamp, 2);
			set(w, 16, 205,  9, lamp, 2);
			set(w, 16, 198, -7, lamp, 2);
			set(w, 16, 198,  7, lamp, 2);
		}
	}

	// =========================================================================
	// 4. 舰背金属散热脊背（带严重压毁缺口与落石）+ 4 座液压嵌岩机械腿（其中 1 根折断）
	// =========================================================================

	private static void buildStabilizerClampsAndSpine(World w) {
		Block scaffold  = bScaffold();
		Block tungsten  = bTungsten();
		Block darkPlate = bDarkPlate();
		Block compound  = bCompound();
		Block stripe    = bStripe();
		Block yellow    = bYellow();
		Block wreck     = bWreck();
		Block rock      = CoreboundBlocks.vesicular_rock != null ? CoreboundBlocks.vesicular_rock : Blocks.stone;
		Block lamp      = ModBlocks.spotlight_incandescent;

		for(int x = -9; x <= 13; x++) {
			if(x >= -4 && x <= 0) {
				// 中后部脊背严重被塌方巨石砸塌
				set(w, x, 213, 0, wreck, 0);
				continue;
			}
			set(w, x, 213, -1, darkPlate, 0);
			set(w, x, 213,  0, compound, 0);
			set(w, x, 213,  1, darkPlate, 0);
			if(x % 3 == 0 && x != 3 && x != -6) set(w, x, 214, 0, scaffold, 0);
		}
		// 仅保留前端 1 盏亮着的航标灯，其余全部撞毁
		set(w, 12, 214, 0, yellow, 0);
		if(lamp != null) set(w, 12, 215, 0, lamp, 2);
		set(w, -8, 214, 0, wreck, 0);
		set(w,  2, 214, 0, wreck, 0);

		// 船顶东侧与中段压落的大块塌方岩堆
		for(int x = 4; x <= 7; x++) {
			for(int z = -4; z <= -1; z++) {
				if((x + z) % 2 == 0) set(w, x, 214, z, rock, 0);
			}
		}
		set(w, 5, 215, -3, rock, 0);
		set(w, 6, 215, -2, rock, 0);

		// 4 组左右液压嵌岩支腿（其中左舷前腿 X=8, side=-1 在撞击中断裂露钢架）
		int[] clampXs = new int[] { -4, 8 };
		for(int cx : clampXs) {
			for(int side = -1; side <= 1; side += 2) {
				boolean brokenLeg = (cx == 8 && side == -1);
				int maxDist = brokenLeg ? 10 : 12;
				for(int dist = 8; dist <= maxDist; dist++) {
					int wz = side * dist;
					int wy = CENTER_Y - (dist - 8) / 2;
					if(brokenLeg && dist == 10) {
						set(w, cx, wy, wz, scaffold, 0);
						continue;
					}
					set(w, cx,     wy,     wz, (brokenLeg && dist == 9) ? wreck : tungsten, 0);
					set(w, cx + 1, wy,     wz, tungsten, 0);
					set(w, cx,     wy - 1, wz, scaffold, 0);
					set(w, cx + 1, wy - 1, wz, scaffold, 0);
					if(dist == 8) {
						set(w, cx,     wy + 1, wz, stripe, 0);
						set(w, cx + 1, wy + 1, wz, stripe, 0);
					}
				}
			}
		}
	}

	// =========================================================================
	// 5. 下层全金属工程与能源舱（Y = 199 地坪）
	// =========================================================================

	private static void buildLowerDeck(World w) {
		Block steel     = bSteel();
		Block titanium  = bTitanium();
		Block lead      = bLead();
		Block compound  = bCompound();
		Block darkPlate = bDarkPlate();
		Block plating   = bPlating();
		Block stripe    = bStripe();
		Block grate     = bGrate();
		Block scaffold  = bScaffold();
		Block pipe      = bPipe();
		Block stairs    = bStairs();
		Block fluoro    = ModBlocks.spotlight_fluoro;
		Block fluoroOff = ModBlocks.spotlight_fluoro_off != null ? ModBlocks.spotlight_fluoro_off : fluoro;

		// 全金属下层甲板地坪（钢+复合板+齐平金属格栅+RTG 铅屏蔽地板，零混凝土）
		for(int x = -9; x <= 13; x++) {
			for(int z = -6; z <= 6; z++) {
				if(z == 0) {
					set(w, x, LOWER_FLOOR_Y, z, compound, 0);
				} else if(Math.abs(z) == 1) {
					set(w, x, LOWER_FLOOR_Y, z, grate, GRATE_TOP_FLUSH);
				} else if(x >= -9 && x <= -3 && z >= 2 && z <= 6) {
					// 西南 RTG 核电池舱：铅防辐射屏蔽地板
					set(w, x, LOWER_FLOOR_Y, z, lead, 0);
				} else if(x >= 6 && x <= 12 && (Math.abs(z) == 5 || x == 6 || x == 12)) {
					set(w, x, LOWER_FLOOR_Y, z, stripe, 0);
				} else {
					set(w, x, LOWER_FLOOR_Y, z, steel, 0);
				}
			}
		}

		// 前后舱全金属防爆隔墙 (X = +4, Y = 200..203)，Z = -1..0 留 2×2 电动滑门
		for(int z = -6; z <= 6; z++) {
			for(int y = 200; y <= 203; y++) {
				if(z >= -1 && z <= 0 && y <= 201) continue;
				set(w, 4, y, z, (y == 202) ? compound : plating, 0);
			}
		}

		// 西北工坊角（X = -9..-6, Z = -5..-2）：工作台、电炉、粉碎机、火力锻压机、钢砧、装甲改装台与水平冷却管
		set(w, -9, 200, -4, Blocks.crafting_table, 0);
		for(int y = 200; y <= 203; y++) {
			set(w, -9, y, -5, pipe, 0); // 竖向立管
		}
		for(int x = -8; x <= -6; x++) set(w, x, 203, -5, pipe, PIPE_AXIS_X); // 水平 X 轴管道

		// 前部储罐舱立柱与水平冷却管道（X = 5..13）
		for(int y = 200; y <= 203; y++) {
			set(w, 5,  y, -5, scaffold, 0);
			set(w, 13, y, -5, scaffold, 0);
			set(w, 5,  y,  5, scaffold, 0);
			set(w, 13, y,  5, scaffold, 0);
		}
		for(int x = 6; x <= 12; x++) {
			set(w, x, 203, -5, pipe, PIPE_AXIS_X);
			set(w, x, 203,  5, pipe, PIPE_AXIS_X);
		}

		// 南腹主气闸舱（全金属结构，X = -2..+2, Z = +3..+7）
		for(int x = -2; x <= 2; x++) {
			for(int z = 3; z <= 7; z++) {
				set(w, x, LOWER_FLOOR_Y, z, (x == 0) ? stripe : darkPlate, 0);
				for(int y = 200; y <= 203; y++) {
					boolean wall = (x == -2 || x == 2 || z == 3 || z == 7);
					if(wall) {
						if(x == 0 && (z == 3 || z == 7) && y <= 201) w.setBlockToAir(x, y, z);
						else set(w, x, y, z, (y == 202) ? stripe : plating, 0);
					} else {
						w.setBlockToAir(x, y, z);
					}
				}
			}
		}

		// 南侧出舱金属格栅栈桥与金属楼梯
		for(int x = -1; x <= 1; x++) {
			for(int z = 8; z <= 9; z++) {
				set(w, x, LOWER_FLOOR_Y, z, grate, GRATE_TOP_FLUSH);
				for(int y = 200; y <= 203; y++) w.setBlockToAir(x, y, z);
			}
			set(w, x, 198, 10, stairs, 2);
			set(w, x, 197, 11, stairs, 2);
			for(int y = 199; y <= 202; y++) {
				w.setBlockToAir(x, y, 10);
				w.setBlockToAir(x, y, 11);
			}
			if(Math.abs(x) == 1) {
				set(w, x, 198, 9, scaffold, 0);
				set(w, x, 197, 9, scaffold, 0);
			}
		}

		// 金属楼梯井（X = -5..-1, Z = -5..-4，使用复合网格砖金属楼梯）
		for(int step = 0; step < 5; step++) {
			int sx = -5 + step;
			int sy = 200 + step;
			set(w, sx, sy, -4, stairs, 0);
			set(w, sx, sy, -5, stairs, 0);
			if(sy - 1 >= 200) {
				set(w, sx, sy - 1, -4, titanium, 0);
				set(w, sx, sy - 1, -5, titanium, 0);
			}
		}

		// 下层吸顶照明（meta=1 为真正撞毁熄灭的故障灯，避免重亮与光照抖动）
		if(fluoro != null) {
			set(w, -8, 203, 0, fluoro, 0);
			set(w, -4, 203, 0, fluoroOff, 1);
			set(w,  2, 203, 0, fluoro, 0);
			set(w,  6, 203, 0, fluoro, 0);
			set(w, 10, 203, 0, fluoroOff, 1);
			set(w, 12, 203, 0, fluoro, 0);
			set(w,  0, 203, 5, fluoro, 0);
		}
	}

	// =========================================================================
	// 6. 中层全金属指挥舰桥、水培冷库与地质实验室（Y = 204 地坪）
	// =========================================================================

	private static void buildMiddleDeck(World w) {
		Block steel     = bSteel();
		Block titanium  = bTitanium();
		Block alum      = bAlum();
		Block compound  = bCompound();
		Block darkPlate = bDarkPlate();
		Block plating   = bPlating();
		Block grate     = bGrate();
		Block scaffold  = bScaffold();
		Block stairs    = bStairs();
		Block glass     = glassBlock();
		Block fluoro    = ModBlocks.spotlight_fluoro;
		Block fluoroOff = ModBlocks.spotlight_fluoro_off != null ? ModBlocks.spotlight_fluoro_off : fluoro;
		Block cageLamp  = ModBlocks.spotlight_incandescent;

		// 全金属中层甲板地坪（铝+复合装甲+齐平金属格栅+钛，零混凝土）
		for(int x = -9; x <= 13; x++) {
			for(int z = -7; z <= 7; z++) {
				if(x >= -5 && x <= -2 && z >= -5 && z <= -4) {
					w.setBlockToAir(x, MID_FLOOR_Y, z);
					continue;
				}
				if(x == -1 && z >= -5 && z <= -4) continue;

				if(z == 0) {
					set(w, x, MID_FLOOR_Y, z, alum, 0);
				} else if(Math.abs(z) == 1) {
					set(w, x, MID_FLOOR_Y, z, compound, 0);
				} else if(Math.abs(z) == 2 && x >= -8 && x <= 10) {
					set(w, x, MID_FLOOR_Y, z, grate, GRATE_TOP_FLUSH);
				} else {
					set(w, x, MID_FLOOR_Y, z, titanium, 0);
				}
			}
		}

		// 中层贴墙金属承重壁柱（无头顶竖钢杆）
		int[] midRibs = new int[] { -6, -1, 7, 11 };
		for(int rx : midRibs) {
			set(w, rx, 205, -6, darkPlate, 0);
			set(w, rx, 206, -6, plating, 0);
			set(w, rx, 207, -6, plating, 0);
			set(w, rx, 205,  6, darkPlate, 0);
			set(w, rx, 206,  6, plating, 0);
			set(w, rx, 207,  6, plating, 0);
		}

		// 舰桥正前方高位装甲观察窗
		set(w, 14, 207, -3, glass, 0);
		set(w, 14, 207, -2, glass, 0);
		set(w, 14, 207,  2, glass, 0);
		set(w, 14, 207,  3, glass, 0);

		// 舰桥与中段主金属隔墙 (X = +4)
		for(int z = -7; z <= 7; z++) {
			for(int y = 205; y <= 208; y++) {
				if(z >= -1 && z <= 0 && y <= 206) continue;
				if(Math.abs(z) >= 3 && Math.abs(z) <= 5 && y >= 206 && y <= 207) {
					set(w, 4, y, z, glass, 0);
				} else {
					set(w, 4, y, z, (y == 207) ? compound : plating, 0);
				}
			}
		}

		// ---- 前部指挥舰桥（X = +5..+13）----
		for(int x = 6; x <= 12; x++) {
			if(x == 7 || x == 11) continue;
			for(int y = 205; y <= 207; y++) {
				set(w, x, y, -7, glass, 0);
				set(w, x, y,  7, glass, 0);
			}
		}
		for(int z = -4; z <= 4; z++) {
			set(w, 12, 205, z, darkPlate, 0);
			set(w, 13, 205, z, compound, 0);
			if(Math.abs(z) <= 3) set(w, 13, 206, z, plating, 0);
		}
		set(w, 11, 205, -4, darkPlate, 0);
		set(w, 11, 205,  4, darkPlate, 0);
		set(w, 13, 207, -2, Blocks.redstone_lamp, 0);
		set(w, 13, 207,  2, Blocks.redstone_lamp, 0);
		set(w, 13, 206, -3, Blocks.lever, 2);
		set(w, 13, 206,  3, Blocks.lever, 2);
		if(ModBlocks.deco_computer != null) {
			set(w, 12, 206,  0, ModBlocks.deco_computer, COMPUTER_FACE_WEST);
			set(w, 12, 206, -2, ModBlocks.deco_computer, COMPUTER_FACE_WEST);
			set(w, 12, 206,  2, ModBlocks.deco_computer, COMPUTER_FACE_WEST);
		}
		if(ModBlocks.deco_crt != null) {
			set(w, 12, 206, -4, ModBlocks.deco_crt, CRT_BSOD_WEST);
			set(w, 12, 206,  4, ModBlocks.deco_crt, CRT_BROKEN_WEST);
		}
		if(ModBlocks.tape_recorder != null) {
			set(w, 13, 206, -4, ModBlocks.tape_recorder, TAPE_FACE_WEST);
		}
		set(w, 9, 205, 0, stairs, 1);

		// 船员休眠与生活角（床铺、地毯、简易餐桌+烤面包机、唱片机）
		set(w, 6, 205, -5, Blocks.bed, 1);
		set(w, 5, 205, -5, Blocks.bed, 9);
		set(w, 6, 205,  5, Blocks.bed, 1);
		set(w, 5, 205,  5, Blocks.bed, 9);
		set(w, 7, 205, -5, darkPlate, 0);
		if(ModBlocks.deco_toaster != null) {
			set(w, 7, 206, -5, ModBlocks.deco_toaster, TOASTER_STEEL_SOUTH);
		}
		set(w, 7, 205,  5, Blocks.jukebox, 0);
		set(w, 6, 205, -4, Blocks.carpet, 7);
		set(w, 7, 205, -4, Blocks.carpet, 11);
		set(w, 6, 205,  4, Blocks.carpet, 7);
		set(w, 7, 205,  4, Blocks.carpet, 14);
		for(int z = 4; z <= 6; z++) {
			set(w, 8, 205, -z, plating, 0);
			set(w, 8, 206, -z, glass, 0);
			set(w, 8, 205,  z, plating, 0);
			set(w, 8, 206,  z, glass, 0);
		}
		set(w, 5, 205, -4, Blocks.bookshelf, 0);
		set(w, 5, 205,  4, Blocks.bookshelf, 0);
		if(cageLamp != null) {
			set(w, 5, 206, -4, cageLamp, 2);
			set(w, 5, 206,  4, cageLamp, 2);
		}

		// ---- 中段水培冷库与地质实验室 ----
		int[] midWinXs = new int[] { -7, -6, -2, 0, 1 };
		for(int wx : midWinXs) {
			for(int y = 206; y <= 207; y++) {
				set(w, wx, y,  7, glass, 0);
				if(wx >= 0) set(w, wx, y, -7, glass, 0);
			}
		}
		for(int x = -8; x <= -2; x++) {
			if(x == -5) continue;
			set(w, x, 205, 3, plating, 0);
			set(w, x, 206, 3, glass, 0);
			set(w, x, 207, 3, glass, 0);
			set(w, x, 208, 3, plating, 0);
		}
		for(int x = -7; x <= -3; x++) {
			set(w, x, 205, 6, Blocks.dirt, 0);
			if(x == -7 || x == -3) {
				set(w, x, 206, 6, scaffold, 0);
				set(w, x, 207, 6, scaffold, 0);
			}
		}
		// 水培冷库残存盆栽样本（花盆永不脱根掉落，保留实验种植痕迹）
		set(w, -6, 206, 6, Blocks.flower_pot, 11);
		set(w, -5, 206, 6, Blocks.flower_pot, 3);
		set(w, -4, 206, 6, Blocks.flower_pot, 8);
		if(fluoro != null) set(w, -5, 208, 6, fluoro, 0);

		// 北侧地质岩芯采样台与记录角
		set(w, 1, 205, -5, darkPlate, 0);
		set(w, 2, 205, -5, darkPlate, 0);
		set(w, 3, 205, -5, Blocks.crafting_table, 0);
		if(ModBlocks.deco_computer != null) {
			set(w, 1, 206, -5, ModBlocks.deco_computer, COMPUTER_FACE_SOUTH);
		}
		if(CoreboundBlocks.ringwoodite_crystal != null) {
			set(w, 2, 206, -5, CoreboundBlocks.ringwoodite_crystal, 0);
		}
		set(w, -9, 205, -5, Blocks.bookshelf, 0);
		set(w, -9, 206, -5, Blocks.bookshelf, 0);
		set(w, -8, 205, -5, Blocks.cauldron, 0);
		set(w, -7, 205, -5, darkPlate, 0);
		if(ModBlocks.deco_crt != null) {
			set(w, -7, 206, -5, ModBlocks.deco_crt, CRT_BLINKING_SOUTH);
		}
		if(ModBlocks.tape_recorder != null) {
			set(w, -6, 205, -5, ModBlocks.tape_recorder, TAPE_FACE_SOUTH);
		}

		// 爬梯通往上层管廊
		for(int y = 205; y <= 210; y++) {
			set(w, -9, y, -2, steel, 0);
			set(w, -8, y, -2, Blocks.ladder, 5);
		}

		// 中层吸顶照明（避开 (-8, 209, -2) 爬梯井口防悬空；刻意打破对称节奏，留出撞毁空位与熄灭故障灯）
		if(fluoro != null) {
			set(w, -7, 208, -2, fluoro, 0);
			set(w, -8, 208,  2, fluoroOff, 1);
			set(w, -4, 208,  2, fluoro, 0);
			set(w,  1, 208, -2, fluoro, 0);
			set(w,  1, 208,  2, fluoroOff, 1);
			set(w,  6, 208, -2, fluoro, 0);
			set(w,  9, 208, -2, fluoroOff, 1);
			set(w,  9, 208,  2, fluoro, 0);
			set(w, 12, 208, -2, fluoro, 0);
			set(w, 12, 208,  2, fluoro, 0);
		}
	}

	// =========================================================================
	// 7. 上层全金属通风管廊（Y = 209 地坪）
	// =========================================================================

	private static void buildUpperGallery(World w) {
		Block steel    = bSteel();
		Block grate    = bGrate();
		Block pipe     = bPipe();
		Block cageLamp = ModBlocks.spotlight_incandescent;

		for(int x = -9; x <= 13; x++) {
			for(int z = -5; z <= 5; z++) {
				if(x == -8 && z == -2) {
					w.setBlockToAir(x, UPPER_FLOOR_Y, z);
					continue;
				}
				if(Math.abs(z) <= 1) {
					set(w, x, UPPER_FLOOR_Y, z, grate, GRATE_TOP_FLUSH);
				} else {
					set(w, x, UPPER_FLOOR_Y, z, steel, 0);
				}
			}
		}

		for(int x = -8; x <= 12; x++) {
			set(w, x, 210, -3, pipe, PIPE_AXIS_X);
			set(w, x, 210,  3, pipe, PIPE_AXIS_X);
			// 顶部检修灯贴紧 Z=0 实际的 Y=213 顶壳（装在 Y=212），并校验正上方非空气、避开顶板大破洞，彻底杜绝悬空
			if(x % 4 == 0 && x != -4 && x != 0 && x != 8 && cageLamp != null
					&& !w.isAirBlock(x, 213, 0)) {
				set(w, x, 212, 0, cageLamp, 0);
			}
		}
	}

	// =========================================================================
	// 7b. 全艇重度内部与结构战损（上层塌方压穿、舰桥右舷撞裂挤岩、走道破损残骸与断裂管道）
	// =========================================================================

	private static void applySevereInteriorAndHullDamage(World w) {
		Block rock     = CoreboundBlocks.vesicular_rock != null ? CoreboundBlocks.vesicular_rock : Blocks.stone;
		Block evap     = CoreboundBlocks.evaporite_rock != null ? CoreboundBlocks.evaporite_rock : rock;
		Block slag     = CoreboundBlocks.silicate_slag != null ? CoreboundBlocks.silicate_slag : rock;
		Block wreck    = bWreck();
		Block scaffold = bScaffold();
		Block rustPipe = bRustPipe();

		// 1) 飞船顶部主大破洞（X = -5..-1, Z = -2..+2, Y = 211..215）：真正砸穿船顶外壳直通外面黑暗 L1 洞顶！
		for(int x = -6; x <= 0; x++) {
			for(int z = -3; z <= 3; z++) {
				double d = Math.sqrt((x + 3.0D) * (x + 3.0D) * 0.52D + z * z * 0.85D);
				if(d <= 2.15D) {
					// 彻底掏穿船顶形成真正露天破洞，不再用石头堵死洞口
					for(int y = 211; y <= 215; y++) w.setBlockToAir(x, y, z);
				} else if(d <= 3.05D) {
					// 破洞锯齿撕裂边缘：焦灼破损装甲 + 扭曲钢骨（保证连在船壳上不悬空）
					set(w, x, 213, z, ((x + z) % 2 == 0) ? wreck : scaffold, 0);
					w.setBlockToAir(x, 214, z);
				}
			}
		}
		// 砸穿船顶后滚落到上层管廊边缘的塌方碎石堆（贴地放在走道旁，不堵破洞视线）
		set(w, -6, 210, -2, rock, 0);
		set(w, -6, 210, -1, evap, 0);
		set(w, -5, 210, -2, slag, 0);
		set(w, -5, 211, -2, rock, 0);
		set(w,  0, 210,  2, rock, 0);
		set(w, -1, 210,  2, evap, 0);
		// 压断的水平锈蚀管道残端
		set(w, -6, 210, -3, rustPipe, PIPE_AXIS_X);
		set(w, -5, 210, -3, rustPipe, PIPE_AXIS_X);
		set(w,  1, 210,  3, rustPipe, PIPE_AXIS_X);
		set(w,  2, 210,  3, rustPipe, PIPE_AXIS_X);

		// 1b) 飞船前部背脊斜裂副破洞（X = +6..+9, Z = -3..-1, Y = 212..215）：第二处清晰可见的顶板破口
		for(int x = 6; x <= 9; x++) {
			for(int z = -3; z <= -1; z++) {
				boolean coreHole = (x >= 7 && x <= 8 && z >= -2 && z <= -1) || (x == 6 && z == -2);
				if(coreHole) {
					for(int y = 211; y <= 215; y++) w.setBlockToAir(x, y, z);
				} else {
					set(w, x, 213, z, ((x + z) % 2 == 0) ? wreck : scaffold, 0);
					w.setBlockToAir(x, 214, z);
				}
			}
		}
		set(w, 9, 210, -2, rock, 0);
		set(w, 8, 210, -3, rustPipe, PIPE_AXIS_X);

		// 2) 舰桥右舷观测窗与隔墙遭岩体挤碎抢修痕迹（X = 9..10, Z = +7, Y = 205..207）
		set(w,  9, 205, 7, wreck, 0);
		set(w, 10, 205, 7, rock, 0);
		set(w, 10, 206, 7, wreck, 0);
		set(w, 10, 207, 7, scaffold, 0);
		set(w, 10, 205, 6, wreck, 0);
		set(w,  9, 205, 6, rock, 0);
		set(w, 10, 205, 3, wreck, 0);
		set(w,  9, 205, 2, slag, 0);
		// 舰桥与中段隔墙 (X=4) 右舷被震裂的玻璃窗格与焦痕
		w.setBlockToAir(4, 206, 4);
		set(w,  4, 205, 4, wreck, 0);
		set(w,  4, 207, -4, wreck, 0);

		// 3) 中层主通道非对称战损：打破对称洁癖（震裂水培玻璃、歪斜残骸、掀翻格栅露断管、应急补丁地板）
		set(w, -2, 206, -7, wreck, 0);
		set(w, -2, 207, -7, scaffold, 0);
		set(w, -3, 205, -6, wreck, 0);
		set(w, -2, 205, -6, rock, 0);
		// 水培玻璃隔墙被震碎两格，泥土与碎岩甩出走道南侧
		w.setBlockToAir(-6, 206, 3);
		w.setBlockToAir(-3, 207, 3);
		set(w, -3, 205, 3, wreck, 0);
		set(w, -3, 205, 2, Blocks.dirt, 0);
		set(w, -4, 205, 2, rock, 0);
		// 中层地坪非对称焦黑补丁与掀开的格栅（下方露出断裂锈管，不留空洞绊脚）
		set(w, -5, MID_FLOOR_Y,  0, wreck, 0);
		set(w, -3, MID_FLOOR_Y, -1, bDarkPlate(), 0);
		set(w,  0, MID_FLOOR_Y,  1, wreck, 0);
		set(w,  2, MID_FLOOR_Y,  0, bDarkPlate(), 0);
		set(w,  5, MID_FLOOR_Y,  1, wreck, 0);
		set(w,  8, MID_FLOOR_Y, -1, bSteel(), 0);
		set(w, 10, MID_FLOOR_Y,  1, wreck, 0);
		w.setBlockToAir(-2, MID_FLOOR_Y, 2);
		set(w, -2, 203, 2, rustPipe, PIPE_AXIS_X);
		w.setBlockToAir( 6, MID_FLOOR_Y, -2);
		set(w,  6, 203, -2, rustPipe, PIPE_AXIS_X);
		// 走道两侧非对称散落的残骸、断管、石块与倒塌支架（中轴 Z=0 保持通畅好走）
		set(w, -6, 205,  2, slag, 0);
		set(w, -1, 205,  2, wreck, 0);
		set(w,  0, 205, -2, wreck, 0);
		set(w,  1, 205, -2, rustPipe, PIPE_AXIS_X);
		set(w,  3, 205,  2, scaffold, 0);
		set(w,  2, 205,  4, wreck, 0);
		set(w,  2, 205,  5, rock, 0);

		// 4) 下层机舱局部撞损痕迹与应急抢修乱象（东前侧角落碎岩、水平锈蚀断管与地面焦痕）
		set(w, 12, 200, -5, wreck, 0);
		set(w, 12, 200,  5, rock, 0);
		set(w, 11, 203, -5, rustPipe, PIPE_AXIS_X);
		set(w, 12, 203, -5, rustPipe, PIPE_AXIS_X);
		set(w, -3, LOWER_FLOOR_Y, 0, wreck, 0);
		set(w,  1, LOWER_FLOOR_Y, 0, bDarkPlate(), 0);
		set(w,  8, LOWER_FLOOR_Y, 0, wreck, 0);
		set(w,  3, 200,  3, rock, 0);
		set(w,  3, 200,  4, wreck, 0);
	}

	// =========================================================================
	// 8. 舰尾重度撕裂全金属收窄尾锥 + 半埋主推进喷口（X ∈ [-24, -11]，零混凝土、零方盒）
	// =========================================================================

	private static void buildMangledAllMetalStern(World w) {
		Block thermal   = bThermal();
		Block wreck     = bWreck();
		Block rock      = CoreboundBlocks.vesicular_rock != null ? CoreboundBlocks.vesicular_rock : Blocks.stone;
		Block evap      = CoreboundBlocks.evaporite_rock != null ? CoreboundBlocks.evaporite_rock : rock;
		Block slag      = CoreboundBlocks.silicate_slag != null ? CoreboundBlocks.silicate_slag : rock;
		Block tungsten  = bTungsten();
		Block steel     = bSteel();
		Block compound  = bCompound();
		Block darkPlate = bDarkPlate();
		Block scaffold  = bScaffold();
		Block rustPipe  = bRustPipe();
		Block grate     = bGrate();
		Block lamp      = ModBlocks.spotlight_incandescent;

		Random rng = new Random(0xDEAD5707L);

		// 1) 全金属收窄潜航尾锥（X = -11..-21，北上与南侧双撕裂缺口，露出扭曲骨架与破损装甲）
		for(int x = -21; x <= -11; x++) {
			int step = -11 - x; // 0..10
			double outerR = 7.5D - step * 0.34D;
			double innerR = outerR - 1.15D;
			int maxKeepY = 211 - (step * 8) / 10;
			boolean isRib = (x == -13 || x == -17 || x == -21);

			for(int z = -8; z <= 8; z++) {
				for(int y = 197; y <= 213; y++) {
					int dy = y - CENTER_Y;
					double dist = Math.sqrt(z * z + dy * dy);
					if(dist < innerR || dist > outerR) continue;

					int localCeil = maxKeepY - (z < 2 ? (2 - z) / 2 : 0);
					// 撕裂边缘只留连贯钢骨，不留悬空单块
					if(y > localCeil + 1) continue;
					if(y == localCeil + 1) {
						if(isRib && y <= 209) set(w, x, y, z, scaffold, 0);
						continue;
					}

					int h = ((x * 53) ^ (y * 29) ^ (z * 41)) & 15;
					if(isRib) {
						set(w, x, y, z, (h < 6) ? wreck : tungsten, 0);
					} else if(dy <= -4) {
						set(w, x, y, z, (h < 5) ? wreck : thermal, 0);
					} else if(h < 6) {
						set(w, x, y, z, wreck, 0);
					} else if(h < 10) {
						set(w, x, y, z, compound, 0);
					} else if(h < 13) {
						set(w, x, y, z, steel, 0);
					} else {
						set(w, x, y, z, darkPlate, 0);
					}
				}
			}
		}

		// 2) 残破金属甲板、扭曲龙骨与贴地水平锈蚀冷却管（严禁悬空支架与开口竖管）
		for(int x = -20; x <= -11; x++) {
			int halfW = Math.max(2, 5 - (-11 - x) / 3);
			for(int z = -halfW; z <= halfW; z++) {
				set(w, x, 196, z, tungsten, 0);
				if(x >= -17 || Math.abs(z) <= 2) {
					set(w, x, LOWER_FLOOR_Y, z, (Math.abs(z) <= 1) ? grate : wreck, (Math.abs(z) <= 1) ? GRATE_TOP_FLUSH : 0);
				}
			}
			// 沿 X 轴水平贴地铺设的破损冷却管 (meta = 4，绝不竖直开口也不悬空)
			if(x >= -16) {
				set(w, x, 200, halfW, rustPipe, PIPE_AXIS_X);
			}
		}

		// 3) 尾端重创半埋中央主推进喷口钟罩（X = -23..-19，全金属钨钢+黑镀层内喉，上半缘被岩石砸裂）
		for(int x = -23; x <= -19; x++) {
			int s = -19 - x;
			double bellR = 3.2D + s * 0.25D;
			double boreR = bellR - 1.05D;
			for(int z = -5; z <= 5; z++) {
				for(int y = 199; y <= 209; y++) {
					int dy = y - (CENTER_Y - 1);
					double d = Math.sqrt(z * z + dy * dy);
					if(dy > 1 && z <= 1 && x <= -21) continue; // 被顶部塌方砸毁上半口
					if(d >= boreR && d <= bellR) {
						set(w, x, y, z, (x == -23 || x == -21) ? tungsten : ((y % 2 == 0) ? wreck : steel), 0);
					} else if(d < boreR) {
						if(x == -19) set(w, x, y, z, darkPlate, 0);
						else w.setBlockToAir(x, y, z);
					}
				}
			}
		}

		// 4) 大规模倾泻压埋船尾的塌方岩堆（从北上侧一直滑落覆盖大半尾舱）
		for(int x = -25; x <= -12; x++) {
			for(int z = -8; z <= 3; z++) {
				double dRock = Math.sqrt((x + 19.0D) * (x + 19.0D) * 0.34D + (z + 3.0D) * (z + 3.0D) * 0.78D);
				int pileH = (int) Math.round(Math.max(0.0D, 6.8D - dRock));
				for(int dy = 0; dy < pileH; dy++) {
					int wy = 197 + dy;
					if(wy < 208) {
						float r = rng.nextFloat();
						set(w, x, wy, z, r < 0.18F ? evap : (r < 0.32F ? slag : rock), 0);
					}
				}
			}
		}

		// 应急壁灯直接落地装在 X=-11 南侧残破甲板上（meta=2 底座朝下稳稳落脚，绝不悬空！）
		if(lamp != null) {
			set(w, -11, 200, 3, lamp, 2);
		}
	}

	// =========================================================================
	// 9. 安装气密门、双 256,000 mB 储罐（氧气罐内置氧气转轮）、4×RTG + 3×电池座与防软锁物资箱
	// =========================================================================

	private static void installDoorsPowerTanksAndLoot(World w) {
		Block crateSt = ModBlocks.crate_steel != null ? ModBlocks.crate_steel : Blocks.chest;
		Block crateIr = ModBlocks.crate_iron != null ? ModBlocks.crate_iron : Blocks.chest;

		// ---- A. 隔绝气密滑门与内部电动滑门 ----
		placeDummyableDoor(w, 0, 200, 3, ModBlocks.sliding_seal_door, ForgeDirection.SOUTH);
		placeDummyableDoor(w, 0, 200, 7, ModBlocks.sliding_seal_door, ForgeDirection.SOUTH);
		placeDummyableDoor(w, -10, 200, 0, ModBlocks.sliding_seal_door, ForgeDirection.WEST);
		placeDummyableDoor(w, 4, 200, -1, ModBlocks.qe_sliding_door, ForgeDirection.EAST);
		placeDummyableDoor(w, 4, 205, -1, ModBlocks.qe_sliding_door, ForgeDirection.EAST);

		// ---- B. 下层前舱：双 256,000 mB 大储罐（各占 5×3×3: X=8..12, Z=±4..±2，不含氧气转轮与小型电解机，倒逼玩家自建制氧产线）+ 散落钢桶 ----
		if(ModBlocks.machine_fluidtank instanceof MachineFluidTank) {
			MachineFluidTank tankBlock = (MachineFluidTank) ModBlocks.machine_fluidtank;
			placeFluidTankWithFill(w, tankBlock, 10, 200, -3, ForgeDirection.SOUTH, Fluids.WATER, 218_400, null);
			placeFluidTankWithFill(w, tankBlock, 10, 200,  3, ForgeDirection.NORTH, Fluids.OXYGEN, 229_600, null);
		}
		if(ModBlocks.barrel_steel != null) {
			set(w, 13, 200, -4, ModBlocks.barrel_steel, 0);
			set(w, 13, 201, -4, ModBlocks.barrel_steel, 0);
			set(w, 13, 200,  4, ModBlocks.barrel_steel, 0);
			set(w,  6, 200,  4, ModBlocks.barrel_steel, 0);
			set(w,  6, 201,  4, ModBlocks.barrel_steel, 0);
			set(w,  5, 200,  3, ModBlocks.barrel_steel, 0);
		}
		// 下层前舱南侧储物角（红圈区）：再补 4 个安全桶（barrel_plastic）
		if(ModBlocks.barrel_plastic != null) {
			set(w, 6, 200, 2, ModBlocks.barrel_plastic, 0);
			set(w, 6, 200, 3, ModBlocks.barrel_plastic, 0);
			set(w, 6, 201, 3, ModBlocks.barrel_plastic, 0);
			set(w, 5, 200, 4, ModBlocks.barrel_plastic, 0);
		}
		// 下层前舱北侧储物角（黄圈区，X=5..7, Z=-5..-2）：3 层共堆放 25 个罐头补给箱（避开 (5,y,-5) 立柱与 Y=203 顶管）
		if(ModBlocks.crate_can != null) {
			// 第 1 层（Y = 200）：11 箱
			set(w, 6, 200, -5, ModBlocks.crate_can, 0);
			set(w, 7, 200, -5, ModBlocks.crate_can, 0);
			for(int cx = 5; cx <= 7; cx++) {
				set(w, cx, 200, -4, ModBlocks.crate_can, 0);
				set(w, cx, 200, -3, ModBlocks.crate_can, 0);
				set(w, cx, 200, -2, ModBlocks.crate_can, 0);
			}
			// 第 2 层（Y = 201）：9 箱
			set(w, 6, 201, -5, ModBlocks.crate_can, 0);
			set(w, 7, 201, -5, ModBlocks.crate_can, 0);
			for(int cx = 5; cx <= 7; cx++) {
				set(w, cx, 201, -4, ModBlocks.crate_can, 0);
				set(w, cx, 201, -3, ModBlocks.crate_can, 0);
			}
			set(w, 6, 201, -2, ModBlocks.crate_can, 0);
			// 第 3 层（Y = 202）：5 箱
			set(w, 6, 202, -5, ModBlocks.crate_can, 0);
			set(w, 7, 202, -5, ModBlocks.crate_can, 0);
			for(int cx = 5; cx <= 7; cx++) {
				set(w, cx, 202, -4, ModBlocks.crate_can, 0);
			}
		}

		// ---- B2. 下层预装起步机器（留存船员紧急抢修中止时的使用痕迹与半成品） ----
		// 1) 电炉 (-9, 200, -2, 朝东 meta=5)：仅在输出槽留存刚烧好的 4 铁锭（输入槽留空防开局自动烧完闪烁光照）
		if(ModBlocks.machine_electric_furnace_off != null) {
			set(w, -9, 200, -2, ModBlocks.machine_electric_furnace_off, 5);
			TileEntity efTe = w.getTileEntity(-9, 200, -2);
			if(efTe instanceof IInventory) {
				IInventory inv = (IInventory) efTe;
				if(inv.getSizeInventory() > 2) {
					inv.setInventorySlotContents(2, new ItemStack(Items.iron_ingot, 4));
					efTe.markDirty();
				}
			}
		}
		// 2) 粉碎机 (-9, 200, -3)：预装一对带磨损痕迹的钢粉碎刀片 + 槽内残留少量铁粉与废金属
		if(ModBlocks.machine_shredder != null) {
			set(w, -9, 200, -3, ModBlocks.machine_shredder, 0);
			TileEntity ste = w.getTileEntity(-9, 200, -3);
			if(ste instanceof TileEntityMachineShredder && ModItems.blades_steel != null) {
				TileEntityMachineShredder sh = (TileEntityMachineShredder) ste;
				sh.setInventorySlotContents(27, withUsedDurability(new ItemStack(ModItems.blades_steel, 1), 0.38F));
				sh.setInventorySlotContents(28, withUsedDurability(new ItemStack(ModItems.blades_steel, 1), 0.46F));
				if(ModItems.powder_iron != null) sh.setInventorySlotContents(9, new ItemStack(ModItems.powder_iron, 5));
				if(ModItems.scrap != null) sh.setInventorySlotContents(10, new ItemStack(ModItems.scrap, 3));
				sh.markDirty();
			}
		}
		// 3) 钢砧 (-7, 200, -5) 与装甲改装台 (-6, 200, -5)
		if(ModBlocks.anvil_steel != null) {
			set(w, -7, 200, -5, ModBlocks.anvil_steel, 4);
		}
		if(ModBlocks.machine_armor_table != null) {
			set(w, -6, 200, -5, ModBlocks.machine_armor_table, 0);
		}
		// 4) 电动锻压机 (3, 200, -4, 1×3×1，走底线供电，槽内留存一枚用过的铁平板印模；开局不再赠送工业液化机)
		if(ModBlocks.machine_epress instanceof MachineEPress) {
			placeDummyableMachine(w, 3, 200, -4, (MachineEPress) ModBlocks.machine_epress, ForgeDirection.SOUTH);
			TileEntity epTe = w.getTileEntity(3, 200, -4);
			if(epTe instanceof TileEntityMachineEPress && ModItems.stamp_iron_plate != null) {
				((TileEntityMachineEPress) epTe).setInventorySlotContents(1,
						withUsedDurability(new ItemStack(ModItems.stamp_iron_plate, 1), 0.28F));
				epTe.markDirty();
			}
		}

		// ---- C. 下层西南动力舱：4 台放射性同位素发电机（内置 24 颗 60%~80% 随机剩余耐久的钚-238燃料粒）+ 3 组高压电池座 ----
		Random rng = new Random(w.getSeed() ^ 0x5E77C0DEL);
		if(ModBlocks.machine_battery_socket instanceof MachineBatterySocket) {
			MachineBatterySocket socketBlock = (MachineBatterySocket) ModBlocks.machine_battery_socket;
			placeBatterySocket(w, socketBlock, -8, 200, 3, ForgeDirection.NORTH, ItemBatteryPack.EnumBatteryPack.BATTERY_SODIUM, 0.74D);
			placeBatterySocket(w, socketBlock, -6, 200, 3, ForgeDirection.NORTH, ItemBatteryPack.EnumBatteryPack.BATTERY_SODIUM, 0.58D);
			placeBatterySocket(w, socketBlock, -4, 200, 3, ForgeDirection.NORTH, ItemBatteryPack.EnumBatteryPack.BATTERY_LITHIUM, 0.83D);
		}

		if(ModBlocks.machine_rtg != null) {
			for(int rx = -8; rx <= -5; rx++) {
				set(w, rx, 200, 5, ModBlocks.machine_rtg, 0);
				TileEntity rte = w.getTileEntity(rx, 200, 5);
				if(rte instanceof TileEntityMachineRTG && ModItems.pellet_rtg != null) {
					TileEntityMachineRTG rtg = (TileEntityMachineRTG) rte;
					for(int s = 0; s < 6; s++) {
						rtg.setInventorySlotContents(s, createPu238Pellet(rng, 0.60D, 0.80D));
					}
					rtg.markDirty();
				}
			}
		}

		if(ModBlocks.red_cable != null) {
			// 去掉电池座前侧 (Z=2, Y=200) 碍眼的裸露长线；3 组相邻电池座自身面贴面连通同一电网，
			// RTG 顶排母线经 (-9, 201, 5) 拐角下接 (-9, 200, 5..3) 连入西侧电池座，再全部走 Y=198 地板暗线供电！
			for(int cx = -8; cx <= -5; cx++) set(w, cx, 201, 5, ModBlocks.red_cable, 0);
			set(w, -9, 201, 5, ModBlocks.red_cable, 0);
			set(w, -9, 200, 5, ModBlocks.red_cable, 0);
			set(w, -9, 200, 4, ModBlocks.red_cable, 0);
			set(w, -9, 200, 3, ModBlocks.red_cable, 0);
			// 从 (-9, 200, 3) 垂直下穿地板至 Y=198 暗线主干道（北向供粉碎机/电炉，东向供电动锻压机）
			set(w, -9, 199, 3, ModBlocks.red_cable, 0);
			for(int cz = -3; cz <= 3; cz++) set(w, -9, 198, cz, ModBlocks.red_cable, 0);
			set(w, -9, 199, -2, ModBlocks.red_cable, 0);
			set(w, -9, 199, -3, ModBlocks.red_cable, 0);
			// Y=198, Z=-3 东西向暗线支路，北拐一格上穿至电动锻压机 (3, 200, -4) 底部接口
			for(int cx = -8; cx <= 3; cx++) set(w, cx, 198, -3, ModBlocks.red_cable, 0);
			set(w, 3, 198, -4, ModBlocks.red_cable, 0);
			set(w, 3, 199, -4, ModBlocks.red_cable, 0);
			// 船底暗线正下方补一层隔热砖防外观露线
			set(w, -9, 197,  3, bThermal(), 0);
			set(w,  3, 197, -4, bThermal(), 0);
		}

		// ---- D. 单程紧巴配置远征物资库（零额外建材，基础金属精简 ~60%，保留 16 颗备用钚-238 与全套防软锁核心器具 + 9 本档案成书） ----
		ItemStack pcbStack = ModItems.circuit != null ? new ItemStack(ModItems.circuit, 4, ItemCircuit.EnumCircuitType.PCB.ordinal()) : null;
		ItemStack vacTubeStack = ModItems.circuit != null ? new ItemStack(ModItems.circuit, 4, ItemCircuit.EnumCircuitType.VACUUM_TUBE.ordinal()) : null;

		// 1) 舰桥科考仪器与医疗防护柜 (11, 205, -3)
		set(w, 11, 205, -3, crateSt, 0);
		fillCrateRandom(w, 11, 205, -3, rng, new ItemStack[] {
			CoreboundBlocks.telemetry_meter != null ? new ItemStack(CoreboundBlocks.telemetry_meter, 1) : null,
			CoreboundBlocks.thermal_scanner != null ? new ItemStack(CoreboundBlocks.thermal_scanner, 1) : null,
			com.makentmgreatagain.init.ModItems.atmosphere_detector != null
					? new ItemStack(com.makentmgreatagain.init.ModItems.atmosphere_detector, 1) : null,
			ModItems.geiger_counter != null ? new ItemStack(ModItems.geiger_counter, 1) : null,
			ModItems.fluid_identifier_multi != null ? new ItemStack(ModItems.fluid_identifier_multi, 1) : null,
			ModItems.radaway != null ? new ItemStack(ModItems.radaway, 4) : null,
			ModItems.radx != null ? new ItemStack(ModItems.radx, 3) : null,
			ModItems.pill_iodine != null ? new ItemStack(ModItems.pill_iodine, 4) : null,
			ModItems.med_bag != null ? new ItemStack(ModItems.med_bag, 2) : null,
			ModItems.syringe_metal_stimpak != null ? new ItemStack(ModItems.syringe_metal_stimpak, 3) : null,
			ItemEuropaPLSS.createPreferredPlssStack(6_400),
			ItemEuropaPLSS.createPreferredPlssStack(13_200),
			ModItems.gas_mask_m65 != null ? withUsedDurability(new ItemStack(ModItems.gas_mask_m65, 1), 0.38F) : null,
			ModItems.gas_mask_filter != null ? withUsedDurability(new ItemStack(ModItems.gas_mask_filter, 1), 0.55F) : null,
			ModItems.gas_mask_filter != null ? new ItemStack(ModItems.gas_mask_filter, 2) : null,
			ModItems.hev_battery != null ? new ItemStack(ModItems.hev_battery, 2) : null,
			new ItemStack(Blocks.torch, 24)
		});

		// 2) 舰桥应急维修、口粮与地面慰问函箱 (11, 205, 3) —— 内含《地面指挥中心节假日慰问函》附 1 个空罐头
		set(w, 11, 205, 3, crateIr, 0);
		fillCrateRandom(w, 11, 205, 3, rng, new ItemStack[] {
			createHolidayGreetingBook(),
			ModItems.can_empty != null ? new ItemStack(ModItems.can_empty, 1) : null,
			conserveStack(ItemConserve.EnumFoodType.BEEF, 8),
			conserveStack(ItemConserve.EnumFoodType.CHINESE, 6),
			conserveStack(ItemConserve.EnumFoodType.SPAM, 5),
			ModItems.coffee != null ? new ItemStack(ModItems.coffee, 3) : null,
			ModItems.chocolate != null ? new ItemStack(ModItems.chocolate, 4) : null,
			ModItems.bottle_nuka != null ? new ItemStack(ModItems.bottle_nuka, 2) : null,
			vacTubeStack,
			pcbStack,
			ModItems.circuit != null ? new ItemStack(ModItems.circuit, 1, ItemCircuit.EnumCircuitType.CAPACITOR_BOARD.ordinal()) : null,
			ModItems.coil_copper != null ? new ItemStack(ModItems.coil_copper, 5) : null,
			ModItems.motor != null ? new ItemStack(ModItems.motor, 2) : null,
			ModItems.plate_polymer != null ? new ItemStack(ModItems.plate_polymer, 8) : null,
			ModItems.plate_iron != null ? new ItemStack(ModItems.plate_iron, 8) : null,
			new ItemStack(Blocks.torch, 16)
		});

		// 2b) 船员宿舍私人物品与体检单柜 (6, 205, -6) —— 内含《年度职业健康体检反馈单》
		set(w, 6, 205, -6, crateIr, 0);
		fillCrateRandom(w, 6, 205, -6, rng, new ItemStack[] {
			createHealthReportBook(),
			ModItems.coffee != null ? new ItemStack(ModItems.coffee, 4) : null,
			ModItems.coffee_radium != null ? new ItemStack(ModItems.coffee_radium, 1) : null,
			ModItems.chocolate != null ? new ItemStack(ModItems.chocolate, 5) : null,
			ModItems.chocolate_milk != null ? new ItemStack(ModItems.chocolate_milk, 3) : null,
			ModItems.bottle_nuka != null ? new ItemStack(ModItems.bottle_nuka, 2) : null,
			ModItems.canteen_vodka != null ? new ItemStack(ModItems.canteen_vodka, 1) : null,
			conserveStack(ItemConserve.EnumFoodType.PIZZA, 4),
			conserveStack(ItemConserve.EnumFoodType.STEW, 4),
			conserveStack(ItemConserve.EnumFoodType.YOGURT, 3),
			new ItemStack(Items.record_cat, 1),
			new ItemStack(Items.record_mellohi, 1),
			new ItemStack(Items.clock, 1),
			new ItemStack(Items.compass, 1),
			new ItemStack(Items.paper, 9),
			withUsedDurability(new ItemStack(Items.leather_chestplate, 1), 0.42F),
			withUsedDurability(new ItemStack(Items.leather_boots, 1), 0.48F),
			ModItems.can_empty != null ? new ItemStack(ModItems.can_empty, 3) : null
		});

		// 将额外 32 块泥土按种子随机拆成 5 批（每批 4~9 块，总和恒为 32），分散塞进不同舱室补给箱
		int[] extraDirtBatches = splitRandomBatches(rng, 32, 5, 4, 9);

		// 3) 中层水培冷库主箱 (-8, 205, 5)
		set(w, -8, 205, 5, crateSt, 0);
		fillCrateRandom(w, -8, 205, 5, rng, new ItemStack[] {
			new ItemStack(Blocks.dirt, 18),
			new ItemStack(Blocks.sapling, 4, 0),
			new ItemStack(Blocks.sapling, 5, 3), // 丛林树苗（橡胶树脂必需）
			ModBlocks.plant_flower != null ? new ItemStack(ModBlocks.plant_flower, 10, BlockNTMFlower.EnumFlowerType.WEED.ordinal()) : null, // 大麻（纤维/羊毛/防火布可再生）
			com.makentmgreatagain.init.ModItems.nuclear_chili != null ? new ItemStack(com.makentmgreatagain.init.ModItems.nuclear_chili, 3) : null, // 3 个核子魔鬼椒
			ModBlocks.plant_flower != null ? new ItemStack(ModBlocks.plant_flower, 3, BlockNTMFlower.EnumFlowerType.TOBACCO.ordinal()) : null, // 烟草（与副箱合计 5 个）
			new ItemStack(Blocks.brown_mushroom, 4),
			new ItemStack(Blocks.red_mushroom, 4),
			new ItemStack(Items.wheat_seeds, 10),
			new ItemStack(Items.potato, 8),
			new ItemStack(Items.dye, 10, 15),
			withUsedDurability(new ItemStack(Items.iron_hoe, 1), 0.58F),
			new ItemStack(Items.bucket, 2),
			conserveStack(ItemConserve.EnumFoodType.TOMATO, 7),
			conserveStack(ItemConserve.EnumFoodType.TUNA, 7)
		});

		// 4) 中层水培冷库副箱 (-7, 205, 5)
		set(w, -7, 205, 5, crateIr, 0);
		fillCrateRandom(w, -7, 205, 5, rng, new ItemStack[] {
			new ItemStack(Blocks.dirt, extraDirtBatches[0]),
			new ItemStack(Blocks.sapling, 3, 0),
			new ItemStack(Blocks.sapling, 3, 3),
			ModBlocks.plant_flower != null ? new ItemStack(ModBlocks.plant_flower, 6, BlockNTMFlower.EnumFlowerType.WEED.ordinal()) : null, // 与主箱合计 16 株大麻
			ModBlocks.plant_flower != null ? new ItemStack(ModBlocks.plant_flower, 2, BlockNTMFlower.EnumFlowerType.TOBACCO.ordinal()) : null, // 与主箱合计 5 个烟草
			new ItemStack(Items.wheat_seeds, 7),
			new ItemStack(Items.potato, 6),
			conserveStack(ItemConserve.EnumFoodType.CHEESE, 6),
			conserveStack(ItemConserve.EnumFoodType.HOTDOGS, 6),
			ModItems.chocolate_milk != null ? new ItemStack(ModItems.chocolate_milk, 2) : null,
			ModItems.can_empty != null ? new ItemStack(ModItems.can_empty, 4) : null,
			new ItemStack(Blocks.log, 14, 0)
		});

		// 5) 中层地质实验室样本与备件箱 (-2, 205, 5) —— 含 5 颗备用钚-238燃料粒（不配免费建材）
		set(w, -2, 205, 5, crateSt, 0);
		fillCrateRandom(w, -2, 205, 5, rng, new ItemStack[] {
			new ItemStack(Blocks.dirt, extraDirtBatches[1]),
			createPu238Pellet(rng, 0.88D, 1.00D),
			createPu238Pellet(rng, 0.90D, 1.00D),
			createPu238Pellet(rng, 0.85D, 1.00D),
			createPu238Pellet(rng, 0.92D, 1.00D),
			createPu238Pellet(rng, 0.95D, 1.00D),
			ModItems.ingot_firebrick != null ? new ItemStack(ModItems.ingot_firebrick, 14) : null,
			ModItems.scrap != null ? new ItemStack(ModItems.scrap, 7) : null,
			ModItems.circuit != null ? new ItemStack(ModItems.circuit, 1, ItemCircuit.EnumCircuitType.CAPACITOR_BOARD.ordinal()) : null,
			ModItems.ingot_aluminium != null ? new ItemStack(ModItems.ingot_aluminium, 11) : null
		});

		// 6) 上层管廊抢修暂存箱 (-7, 210, 2) —— 仅剩半截导线管件与用旧铁镐（单程船不配建材储备）
		set(w, -7, 210, 2, crateIr, 0);
		fillCrateRandom(w, -7, 210, 2, rng, new ItemStack[] {
			new ItemStack(Blocks.dirt, extraDirtBatches[2]),
			ModItems.plate_steel != null ? new ItemStack(ModItems.plate_steel, 8) : null,
			ModItems.plate_iron != null ? new ItemStack(ModItems.plate_iron, 9) : null,
			ModBlocks.fluid_duct_neo != null ? new ItemStack(ModBlocks.fluid_duct_neo, 18) : null,
			ModBlocks.red_cable != null ? new ItemStack(ModBlocks.red_cable, 20) : null,
			ModItems.circuit != null ? new ItemStack(ModItems.circuit, 1, ItemCircuit.EnumCircuitType.CAPACITOR_BOARD.ordinal()) : null,
			new ItemStack(Blocks.torch, 12),
			withUsedDurability(new ItemStack(Items.iron_pickaxe, 1), 0.68F)
		});

		// 7) 下层金属备料箱 A (-8, 200, -5) —— 内含《严禁私拆船体蒙皮通报》
		set(w, -8, 200, -5, crateSt, 0);
		fillCrateRandom(w, -8, 200, -5, rng, new ItemStack[] {
			new ItemStack(Blocks.dirt, extraDirtBatches[3]),
			createHullStripNoticeBook(),
			new ItemStack(Items.iron_ingot, 29),
			ModItems.ingot_copper != null ? new ItemStack(ModItems.ingot_copper, 26) : null,
			ModItems.ingot_steel != null ? new ItemStack(ModItems.ingot_steel, 19) : null,
			ModItems.ingot_lead != null ? new ItemStack(ModItems.ingot_lead, 21) : null,
			ModItems.ingot_aluminium != null ? new ItemStack(ModItems.ingot_aluminium, 11) : null
		});

		// 8) 下层金属与燃料箱 B (-8, 200, -4)
		set(w, -8, 200, -4, crateIr, 0);
		fillCrateRandom(w, -8, 200, -4, rng, new ItemStack[] {
			new ItemStack(Items.iron_ingot, 21),
			ModItems.ingot_copper != null ? new ItemStack(ModItems.ingot_copper, 16) : null,
			ModItems.ingot_steel != null ? new ItemStack(ModItems.ingot_steel, 11) : null,
			ModItems.ingot_lead != null ? new ItemStack(ModItems.ingot_lead, 13) : null,
			new ItemStack(Blocks.log, 12, 0),
			new ItemStack(Items.coal, 26, 1),
			new ItemStack(Items.coal, 19, 1)
		});

		// 9) 下层盾构工程工具与印模箱 (-5, 200, -5) —— 内含《落日七号启航前验收放行单（编号 S7-QA-04）》
		set(w, -5, 200, -5, crateSt, 0);
		fillCrateRandom(w, -5, 200, -5, rng, new ItemStack[] {
			createSunset7AcceptanceBook(),
			ModItems.steel_pickaxe != null ? withUsedDurability(new ItemStack(ModItems.steel_pickaxe, 1), 0.56F)
					: withUsedDurability(new ItemStack(Items.iron_pickaxe, 1), 0.56F),
			ModItems.titanium_pickaxe != null ? withUsedDurability(new ItemStack(ModItems.titanium_pickaxe, 1), 0.54F) : null,
			ModItems.steel_shovel != null ? withUsedDurability(new ItemStack(ModItems.steel_shovel, 1), 0.58F)
					: withUsedDurability(new ItemStack(Items.iron_shovel, 1), 0.58F),
			ModItems.wrench != null ? withUsedDurability(new ItemStack(ModItems.wrench, 1), 0.58F) : null,
			ModItems.crowbar != null ? withUsedDurability(new ItemStack(ModItems.crowbar, 1), 0.52F) : null,
			ModItems.stamp_iron_plate != null ? withUsedDurability(new ItemStack(ModItems.stamp_iron_plate, 1), 0.58F) : null,
			ModItems.stamp_iron_wire != null ? withUsedDurability(new ItemStack(ModItems.stamp_iron_wire, 1), 0.62F) : null,
			ModItems.blades_steel != null ? withUsedDurability(new ItemStack(ModItems.blades_steel, 1), 0.55F) : null,
			ModItems.blades_steel != null ? withUsedDurability(new ItemStack(ModItems.blades_steel, 1), 0.60F) : null,
			ModItems.plate_copper != null ? new ItemStack(ModItems.plate_copper, 12) : null,
			ModItems.plate_steel != null ? new ItemStack(ModItems.plate_steel, 8) : null,
			ModItems.motor != null ? new ItemStack(ModItems.motor, 1) : null,
			ModItems.circuit != null ? new ItemStack(ModItems.circuit, 1, ItemCircuit.EnumCircuitType.CAPACITOR_BOARD.ordinal()) : null,
			ModItems.scrap != null ? new ItemStack(ModItems.scrap, 8) : null
		});

		// 10) 下层核动力备件柜 (-3, 200, 5，紧邻 4 台 RTG) —— 含 6 颗备用钚-238燃料粒
		set(w, -3, 200, 5, crateSt, 0);
		fillCrateRandom(w, -3, 200, 5, rng, new ItemStack[] {
			createPu238Pellet(rng, 0.86D, 1.00D),
			createPu238Pellet(rng, 0.88D, 1.00D),
			createPu238Pellet(rng, 0.91D, 1.00D),
			createPu238Pellet(rng, 0.94D, 1.00D),
			createPu238Pellet(rng, 0.96D, 1.00D),
			createPu238Pellet(rng, 1.00D, 1.00D),
			ModBlocks.red_cable != null ? new ItemStack(ModBlocks.red_cable, 32) : null,
			ModItems.hev_battery != null ? new ItemStack(ModItems.hev_battery, 1) : null,
			ModItems.circuit != null ? new ItemStack(ModItems.circuit, 1, ItemCircuit.EnumCircuitType.CAPACITOR_BOARD.ordinal()) : null,
			ModItems.fluid_tank_empty != null ? new ItemStack(ModItems.fluid_tank_empty, 4) : null
		});

		// 11) 前舱维生与管网工程箱 (13, 200, -2，避开 X=8..12 双储罐占地) —— 含 5 颗备用钚-238燃料粒（全船箱内共计 16 颗）
		set(w, 13, 200, -2, crateSt, 0);
		fillCrateRandom(w, 13, 200, -2, rng, new ItemStack[] {
			new ItemStack(Blocks.dirt, extraDirtBatches[4]),
			createPu238Pellet(rng, 0.87D, 1.00D),
			createPu238Pellet(rng, 0.90D, 1.00D),
			createPu238Pellet(rng, 0.93D, 1.00D),
			createPu238Pellet(rng, 0.98D, 1.00D),
			createPu238Pellet(rng, 1.00D, 1.00D),
			ModBlocks.fluid_duct_neo != null ? new ItemStack(ModBlocks.fluid_duct_neo, 40) : null,
			com.makentmgreatagain.init.ModBlocks.machine_adjustable_vent != null
					? new ItemStack(com.makentmgreatagain.init.ModBlocks.machine_adjustable_vent, 2) : null,
			com.makentmgreatagain.init.ModBlocks.machine_selective_intake != null
					? new ItemStack(com.makentmgreatagain.init.ModBlocks.machine_selective_intake, 2)
					: (ModBlocks.machine_intake != null ? new ItemStack(ModBlocks.machine_intake, 2) : null),
			ModBlocks.machine_drain != null ? new ItemStack(ModBlocks.machine_drain, 2) : null,
			ModBlocks.sliding_seal_door != null ? new ItemStack(ModBlocks.sliding_seal_door, 2) : null,
			ModItems.fluid_tank_empty != null ? new ItemStack(ModItems.fluid_tank_empty, 4) : null,
			ModBlocks.barrel_steel != null ? new ItemStack(ModBlocks.barrel_steel, 2) : null,
			ModItems.circuit != null ? new ItemStack(ModItems.circuit, 1, ItemCircuit.EnumCircuitType.CAPACITOR_BOARD.ordinal()) : null,
			ModItems.fluid_identifier_multi != null ? new ItemStack(ModItems.fluid_identifier_multi, 1) : null
		});

		// ---- D1.5. 舰桥与实验室文件柜（内置原创日志、结案摘要与考勤申诉等成书档案） ----
		Block cabinet = ModBlocks.filing_cabinet != null ? ModBlocks.filing_cabinet : crateIr;
		// 舰桥北翼档案柜 (12, 205, -5) —— 含《值班记录》《通联残页》《深地考勤打卡异常申诉单》
		set(w, 12, 205, -5, cabinet, CABINET_FACE_SOUTH);
		fillCrateRandom(w, 12, 205, -5, rng, new ItemStack[] {
			createCrewDutyLogBook(),
			createSunset6TranscriptBook(),
			createAttendanceAppealBook(),
			new ItemStack(Items.paper, 6),
			new ItemStack(Items.writable_book, 1),
			ModItems.coffee != null ? new ItemStack(ModItems.coffee, 1) : null,
			new ItemStack(Items.compass, 1)
		});
		// 中层地质实验室档案柜 (0, 205, -5) —— 含《机舱速记》《落日六号事故结案摘要》
		set(w, 0, 205, -5, cabinet, CABINET_FACE_SOUTH);
		fillCrateRandom(w, 0, 205, -5, rng, new ItemStack[] {
			createFieldManualBook(),
			createSunset6ClosureBook(),
			new ItemStack(Items.paper, 8),
			new ItemStack(Items.writable_book, 1),
			ModItems.coffee_radium != null ? new ItemStack(ModItems.coffee_radium, 1) : null,
			ModItems.chocolate != null ? new ItemStack(ModItems.chocolate, 2) : null,
			ModItems.pill_iodine != null ? new ItemStack(ModItems.pill_iodine, 3) : null
		});

		// ---- D2. 符合事故与远征设定的舱内随地杂物摆件（不摆免费建材块，保留破损生活痕迹） ----
		// 舰桥操作台旁的盆栽、歪斜钢桶与翻倒的补给角
		set(w, 11, 206, -4, Blocks.flower_pot, 8);
		set(w, 11, 206,  4, Blocks.flower_pot, 7);
		if(ModBlocks.barrel_steel != null) {
			set(w, 10, 205, -5, ModBlocks.barrel_steel, 0);
			set(w, -9, 205,  3, ModBlocks.barrel_steel, 0);
			set(w, -7, 205,  2, ModBlocks.barrel_steel, 0);
			set(w,  9, 205,  5, ModBlocks.barrel_steel, 0);
			set(w, -2, 200, -2, ModBlocks.barrel_steel, 0);
		}
		// 中层南侧临时堆放的杂物箱 (1, 205, 5)
		set(w, 1, 205, 5, crateIr, 0);
		fillCrateRandom(w, 1, 205, 5, rng, new ItemStack[] {
			ModItems.scrap != null ? new ItemStack(ModItems.scrap, 6) : null,
			ModItems.can_empty != null ? new ItemStack(ModItems.can_empty, 4) : null,
			ModItems.coffee != null ? new ItemStack(ModItems.coffee, 2) : null,
			conserveStack(ItemConserve.EnumFoodType.STEW, 3),
			ModBlocks.red_cable != null ? new ItemStack(ModBlocks.red_cable, 10) : null,
			ModItems.circuit != null ? new ItemStack(ModItems.circuit, 1, ItemCircuit.EnumCircuitType.CAPACITOR_BOARD.ordinal()) : null,
			new ItemStack(Items.paper, 5),
			new ItemStack(Blocks.torch, 8)
		});
		// 12) 下层角落零散杂物铁箱 (13, 200, 2，避开 X=8..12 氧气储罐占地)
		set(w, 13, 200, 2, crateIr, 0);
		fillCrateRandom(w, 13, 200, 2, rng, new ItemStack[] {
			ModItems.scrap != null ? new ItemStack(ModItems.scrap, 7) : null,
			ModItems.can_empty != null ? new ItemStack(ModItems.can_empty, 3) : null,
			ModItems.coffee != null ? new ItemStack(ModItems.coffee, 2) : null,
			ModItems.syringe_metal_stimpak != null ? new ItemStack(ModItems.syringe_metal_stimpak, 1) : null,
			ModItems.plate_iron != null ? new ItemStack(ModItems.plate_iron, 5) : null,
			ModItems.circuit != null ? new ItemStack(ModItems.circuit, 1, ItemCircuit.EnumCircuitType.CAPACITOR_BOARD.ordinal()) : null,
			new ItemStack(Blocks.torch, 8)
		});

		// ---- D3. 彩蛋暗格：下层中轴双层装甲底板 (0, 199, 0) + (0, 198, 0) 正下方的隐蔽深舱暗格 (0, 197, 0) ----
		// 彻底告别透明格栅与显眼红箱：改用暗色钢箱深埋于双层不透明底板之下，周边与底部以实心耐压壳严密封底，撬开取物也不破坏全船气密性
		set(w,  0, 195,  0, bThermal(), 0);
		set(w,  0, 196,  0, bTungsten(), 0);
		set(w, -1, 197,  0, bDarkPlate(), 0);
		set(w,  1, 197,  0, bDarkPlate(), 0);
		set(w,  0, 197, -1, bDarkPlate(), 0);
		set(w,  0, 197,  1, bDarkPlate(), 0);
		set(w, -1, 198,  0, bDarkPlate(), 0);
		set(w,  1, 198,  0, bDarkPlate(), 0);
		set(w,  0, 198, -1, bDarkPlate(), 0);
		set(w,  0, 198,  1, bDarkPlate(), 0);
		set(w,  0, 198,  0, bDarkPlate(), 0);
		set(w,  0, LOWER_FLOOR_Y, 0, bDarkPlate(), 0);
		Block hiddenCrate = ModBlocks.crate_steel != null ? ModBlocks.crate_steel : crateIr;
		set(w, 0, 197, 0, hiddenCrate, 0);
		fillCrateRandom(w, 0, 197, 0, rng, new ItemStack[] {
			createHerEyesEasterEggBook(),
			com.makentmgreatagain.init.ModItems.neutrino_goggles != null
					? new ItemStack(com.makentmgreatagain.init.ModItems.neutrino_goggles, 1) : null,
			com.makentmgreatagain.init.ModItems.neutrino_goggles != null
					? new ItemStack(com.makentmgreatagain.init.ModItems.neutrino_goggles, 1) : null,
			CoreboundBlocks.sunset_rose != null
					? new ItemStack(CoreboundBlocks.sunset_rose, 1) : new ItemStack(Blocks.red_flower, 1, 0)
		});

		// ---- E. 叙事标牌 ----
		placeWallSign(w, 13, 207, 0, 4,
				"§6[落日七号]",
				"§7深地盾构母舰",
				"§c上方通道已塌方",
				"§b目标: 寻获日落六号");

		placeWallSign(w, -9, 202, 1, 5,
				"§c[警告]",
				"§7舰尾耐压壳撕裂",
				"§7舱外无氧失压",
				"§e请确认防护后开启");
	}

	private static void placeFluidTankWithFill(World w, MachineFluidTank tankBlock,
			int tx, int ty, int tz, ForgeDirection dir, com.hbm.inventory.fluid.FluidType fluidType,
			int fillMb, ItemStack slot2Item) {
		int[] rot = MultiblockHandlerXR.rotate(tankBlock.getDimensions(), dir);
		for(int x = tx - rot[4]; x <= tx + rot[5]; x++) {
			for(int y = ty - rot[1]; y <= ty + rot[0]; y++) {
				for(int z = tz - rot[2]; z <= tz + rot[3]; z++) {
					w.setBlockToAir(x, y, z);
				}
			}
		}
		boolean prevSafe = BlockDummyable.safeRem;
		BlockDummyable.safeRem = true;
		try {
			w.setBlock(tx, ty, tz, tankBlock, dir.ordinal() + BlockDummyable.offset, 3);
			MultiblockHandlerXR.fillSpace(w, tx, ty, tz, tankBlock.getDimensions(), tankBlock, dir);
			int[][] ports = tankBlock.getAllPorts(dir);
			for(int[] p : ports) {
				tankBlock.makeExtra(w, tx + p[0], ty + p[1], tz + p[2]);
			}
		} finally {
			BlockDummyable.safeRem = prevSafe;
		}
		TileEntity te = w.getTileEntity(tx, ty, tz);
		if(te instanceof TileEntityMachineFluidTank) {
			TileEntityMachineFluidTank ft = (TileEntityMachineFluidTank) te;
			ft.tank.setTankType(fluidType);
			ft.tank.setFill(Math.max(0, Math.min(ft.tank.getMaxFill(), fillMb)));
			if(slot2Item != null) {
				ft.setInventorySlotContents(2, slot2Item);
			}
			ft.markDirty();
		}
	}

	/** 创建指定风味的 HBM 罐头口粮。 */
	private static ItemStack conserveStack(ItemConserve.EnumFoodType flavor, int count) {
		if(ModItems.canned_conserve != null && flavor != null) {
			return new ItemStack(ModItems.canned_conserve, count, flavor.ordinal());
		}
		return new ItemStack(Items.bread, count);
	}

	/** 从本地化键构造 MC 1.7.10 原生已签名成书（完整适配中/英文，支持 \\n 换行转义）。 */
	private static ItemStack createLocalizedBook(String keyPrefix, int pageCount) {
		ItemStack book = new ItemStack(Items.written_book, 1);
		NBTTagCompound tag = new NBTTagCompound();
		tag.setString("title", translateBookText(keyPrefix + ".title"));
		tag.setString("author", translateBookText(keyPrefix + ".author"));
		NBTTagList pageList = new NBTTagList();
		for(int i = 1; i <= pageCount; i++) {
			pageList.appendTag(new NBTTagString(translateBookText(keyPrefix + ".p" + i)));
		}
		tag.setTag("pages", pageList);
		book.setTagCompound(tag);
		return book;
	}

	private static java.util.Map<String, String> serverZhBookCache = null;

	private static String translateBookText(String key) {
		String raw = null;
		// 独立服务端（默认仅加载 en_US.lang）在中文系统环境下优先读取自带 zh_CN.lang 剧情书，避免全服成书变英文
		if(cpw.mods.fml.common.FMLCommonHandler.instance().getSide() == cpw.mods.fml.relauncher.Side.SERVER
				&& java.util.Locale.getDefault().getLanguage().startsWith("zh")) {
			raw = lookupServerZhBookKey(key);
		}
		if(raw == null) {
			raw = StatCollector.translateToLocal(key);
		}
		return raw != null ? raw.replace("\\n", "\n") : "";
	}

	private static synchronized String lookupServerZhBookKey(String key) {
		if(serverZhBookCache == null) {
			serverZhBookCache = new java.util.HashMap<String, String>(48);
			java.io.InputStream in = CoreboundBaseBuilder.class.getResourceAsStream(
					"/assets/makentmgreatagain/lang/zh_CN.lang");
			if(in != null) {
				try {
					java.io.BufferedReader br = new java.io.BufferedReader(
							new java.io.InputStreamReader(in, "UTF-8"));
					String line;
					while((line = br.readLine()) != null) {
						if(line.startsWith("mnga.corebound.book.")) {
							int eq = line.indexOf('=');
							if(eq > 0) {
								serverZhBookCache.put(line.substring(0, eq).trim(), line.substring(eq + 1));
							}
						}
					}
					br.close();
				} catch(Throwable ignored) {
					try { in.close(); } catch(Throwable ignored2) {}
				}
			}
		}
		return serverZhBookCache.get(key);
	}

	private static ItemStack createCrewDutyLogBook() {
		return createLocalizedBook("mnga.corebound.book.duty_log", 3);
	}

	private static ItemStack createSunset6TranscriptBook() {
		return createLocalizedBook("mnga.corebound.book.comms_scrap", 2);
	}

	private static ItemStack createFieldManualBook() {
		return createLocalizedBook("mnga.corebound.book.shop_notes", 3);
	}

	private static ItemStack createHerEyesEasterEggBook() {
		return createLocalizedBook("mnga.corebound.book.her_eyes", 8);
	}

	private static ItemStack createSunset6ClosureBook() {
		return createLocalizedBook("mnga.corebound.book.s6_closure", 2);
	}

	private static ItemStack createSunset7AcceptanceBook() {
		return createLocalizedBook("mnga.corebound.book.s7_acceptance", 3);
	}

	private static ItemStack createHealthReportBook() {
		return createLocalizedBook("mnga.corebound.book.health_report", 1);
	}

	private static ItemStack createHolidayGreetingBook() {
		return createLocalizedBook("mnga.corebound.book.holiday_greeting", 1);
	}

	private static ItemStack createHullStripNoticeBook() {
		return createLocalizedBook("mnga.corebound.book.hull_strip_notice", 1);
	}

	private static ItemStack createAttendanceAppealBook() {
		return createLocalizedBook("mnga.corebound.book.attendance_appeal", 1);
	}

	/** 按磨损比例 [0..1] 给可损耗工具/面具/滤毒罐/粉碎刀片打上真实使用痕迹（永不把物品扣到损坏消失）。 */
	private static ItemStack withUsedDurability(ItemStack stack, float usedFraction) {
		if(stack == null || stack.getItem() == null) return null;
		int maxDmg = stack.getMaxDamage();
		if(maxDmg > 1) {
			int dmg = Math.max(1, Math.min(maxDmg - 1, Math.round(maxDmg * usedFraction)));
			stack.setItemDamage(dmg);
		}
		return stack;
	}

	private static void placeBatterySocket(World w, MachineBatterySocket socketBlock,
			int bx, int by, int bz, ForgeDirection dir, ItemBatteryPack.EnumBatteryPack packType, double chargeRatio) {
		for(int x = bx; x <= bx + 1; x++) {
			for(int y = by; y <= by + 1; y++) {
				for(int z = bz; z <= bz + 1; z++) {
					w.setBlockToAir(x, y, z);
				}
			}
		}
		boolean prevSafe = BlockDummyable.safeRem;
		BlockDummyable.safeRem = true;
		try {
			w.setBlock(bx, by, bz, socketBlock, dir.ordinal() + BlockDummyable.offset, 3);
			MultiblockHandlerXR.fillSpace(w, bx, by, bz, socketBlock.getDimensions(), socketBlock, dir);
			socketBlock.makeExtra(w, bx + 1, by, bz);
			socketBlock.makeExtra(w, bx,     by, bz + 1);
			socketBlock.makeExtra(w, bx + 1, by, bz + 1);
		} finally {
			BlockDummyable.safeRem = prevSafe;
		}
		TileEntity te = w.getTileEntity(bx, by, bz);
		if(te instanceof TileEntityBatterySocket && ModItems.battery_pack instanceof ItemBatteryPack) {
			TileEntityBatterySocket socket = (TileEntityBatterySocket) te;
			ItemBatteryPack packItem = (ItemBatteryPack) ModItems.battery_pack;
			ItemStack stack = new ItemStack(packItem, 1, packType.ordinal());
			packItem.setCharge(stack, Math.round(packType.capacity * chargeRatio));
			socket.setInventorySlotContents(0, stack);
			socket.redLow = (short) TileEntityBatteryBase.mode_buffer;
			socket.markDirty();
		}
	}

	/** 创建带指定剩余寿命比例区间的钚-238 RTG 燃料粒（写入 HBM 原生 PELLET_DEPLETION NBT）。 */
	private static ItemStack createPu238Pellet(Random rng, double minRemainFrac, double maxRemainFrac) {
		if(ModItems.pellet_rtg == null) return null;
		ItemStack st = new ItemStack(ModItems.pellet_rtg, 1);
		if(ModItems.pellet_rtg instanceof ItemRTGPellet) {
			ItemRTGPellet pellet = (ItemRTGPellet) ModItems.pellet_rtg;
			long maxLife = pellet.getMaxLifespan();
			if(maxLife > 0L) {
				double frac = minRemainFrac + rng.nextDouble() * Math.max(0.0D, maxRemainFrac - minRemainFrac);
				long remain = Math.max(1L, Math.min(maxLife, Math.round(maxLife * frac)));
				if(remain < maxLife) {
					NBTTagCompound tag = new NBTTagCompound();
					tag.setLong("PELLET_DEPLETION", remain);
					st.setTagCompound(tag);
				}
			}
		}
		return st;
	}

	/** Fisher-Yates 真随机洗牌塞箱：彻底打破等距排兵感，呈现自然翻找与抢修杂乱分布。 */
	/** 将总量 {@code total} 按确定性随机拆分成 {@code parts} 份，每份落在 {@code [minEach, maxEach]} 之间且总和精确等于 {@code total}。 */
	private static int[] splitRandomBatches(Random rng, int total, int parts, int minEach, int maxEach) {
		int[] out = new int[parts];
		int remaining = total;
		for(int i = 0; i < parts; i++) {
			int left = parts - 1 - i;
			int lo = Math.max(minEach, remaining - left * maxEach);
			int hi = Math.min(maxEach, remaining - left * minEach);
			int val = (hi > lo) ? (lo + rng.nextInt(hi - lo + 1)) : lo;
			out[i] = val;
			remaining -= val;
		}
		return out;
	}

	private static void fillCrateRandom(World w, int x, int y, int z, Random rng, ItemStack[] items) {
		TileEntity te = w.getTileEntity(x, y, z);
		if(!(te instanceof IInventory)) return;
		IInventory inv = (IInventory) te;
		int invSize = inv.getSizeInventory();
		if(invSize <= 0) return;

		int[] perm = new int[invSize];
		for(int i = 0; i < invSize; i++) perm[i] = i;
		for(int i = invSize - 1; i > 0; i--) {
			int j = rng.nextInt(i + 1);
			int tmp = perm[i];
			perm[i] = perm[j];
			perm[j] = tmp;
		}

		int p = 0;
		for(int i = 0; i < items.length && p < invSize; i++) {
			ItemStack st = items[i];
			if(st == null) continue;
			inv.setInventorySlotContents(perm[p++], st);
		}
		te.markDirty();
	}

	private static void placeDummyableMachine(World w, int mx, int my, int mz, BlockDummyable machine, ForgeDirection dir) {
		int[] rot = MultiblockHandlerXR.rotate(machine.getDimensions(), dir);
		for(int x = mx - rot[4]; x <= mx + rot[5]; x++) {
			for(int y = my - rot[1]; y <= my + rot[0]; y++) {
				for(int z = mz - rot[2]; z <= mz + rot[3]; z++) {
					w.setBlockToAir(x, y, z);
				}
			}
		}
		boolean prevSafe = BlockDummyable.safeRem;
		BlockDummyable.safeRem = true;
		try {
			w.setBlock(mx, my, mz, machine, dir.ordinal() + BlockDummyable.offset, 3);
			MultiblockHandlerXR.fillSpace(w, mx, my, mz, machine.getDimensions(), machine, dir);
			if(machine instanceof BlockElectrolyzerReborn) {
				BlockElectrolyzerReborn elec = (BlockElectrolyzerReborn) machine;
				int[][] ports = elec.getAllPorts(dir);
				for(int[] p : ports) {
					elec.makeExtra(w, mx + p[0], my + p[1], mz + p[2]);
				}
			}
		} finally {
			BlockDummyable.safeRem = prevSafe;
		}
	}

	private static void placeDummyableDoor(World w, int cx, int cy, int cz, Block doorBlock, ForgeDirection dir) {
		if(!(doorBlock instanceof BlockDummyable)) return;
		BlockDummyable dummy = (BlockDummyable) doorBlock;
		int[] rot = MultiblockHandlerXR.rotate(dummy.getDimensions(), dir);
		for(int x = cx - rot[4]; x <= cx + rot[5]; x++) {
			for(int y = cy - rot[1]; y <= cy + rot[0]; y++) {
				for(int z = cz - rot[2]; z <= cz + rot[3]; z++) {
					w.setBlockToAir(x, y, z);
				}
			}
		}
		boolean prevSafe = BlockDummyable.safeRem;
		BlockDummyable.safeRem = true;
		try {
			w.setBlock(cx, cy, cz, dummy, dir.ordinal() + BlockDummyable.offset, 3);
			MultiblockHandlerXR.fillSpace(w, cx, cy, cz, dummy.getDimensions(), dummy, dir);
		} finally {
			BlockDummyable.safeRem = prevSafe;
		}
	}

	private static void placeWallSign(World w, int x, int y, int z, int meta, String l0, String l1, String l2, String l3) {
		w.setBlock(x, y, z, Blocks.wall_sign, meta, 2);
		TileEntity te = w.getTileEntity(x, y, z);
		if(te instanceof TileEntitySign) {
			TileEntitySign sign = (TileEntitySign) te;
			sign.signText[0] = l0;
			sign.signText[1] = l1;
			sign.signText[2] = l2;
			sign.signText[3] = l3;
			sign.markDirty();
		}
	}

	private static void set(World w, int x, int y, int z, Block b, int meta) {
		if(b == null) return;
		w.setBlock(x, y, z, b, meta, 2);
	}
}
