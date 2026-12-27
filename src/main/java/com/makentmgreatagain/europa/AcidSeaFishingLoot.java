package com.makentmgreatagain.europa;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Queue;
import java.util.Random;
import java.util.Set;

import com.hbm.items.food.ItemConserve;
import com.hbm.items.machine.ItemCircuit;
import com.makentmgreatagain.brew.BrewCatalog;
import com.makentmgreatagain.europa.entity.EntityEuropaFish;
import com.makentmgreatagain.europa.entity.EntityFluorofin;
import com.makentmgreatagain.europa.entity.EntityNitrosylEel;
import com.makentmgreatagain.europa.entity.EntitySulfurRay;
import com.makentmgreatagain.europa.entity.EntityVentChimera;
import com.makentmgreatagain.europa.entity.EuropaFishSpawner;
import com.makentmgreatagain.init.ModAchievements;
import com.makentmgreatagain.init.ModBlocks;
import com.makentmgreatagain.init.ModItems;
import com.makentmgreatagain.init.ModTarkovFood;

import cpw.mods.fml.common.registry.GameRegistry;
import net.minecraft.block.Block;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.init.Items;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.util.MathHelper;
import net.minecraft.world.World;

/**
 * 欧罗巴「酸腐核海水」垂钓战利品表、定向鱼饵、连片海体检验与暴风活鱼拽出逻辑。
 *
 * <p>重打捞风味基础占比（受海之眷顾、暴风与定向鱼饵动态调节）：</p>
 * <ul>
 *   <li><b>48%</b> 欧罗巴原生整鱼与生物组织（按海域深浅/热液区与快捷栏定向鱼饵加权）；</li>
 *   <li><b>22%</b> 沉海前哨与科考补给（塔可夫罐头/酒、HBM 罐头/核子可乐、稀有漂流名酒、冷光棒、空陶罐、耐酸覆层、氧气转轮、医疗针/消辐宁）；</li>
 *   <li><b>20%</b> 海床矿物与工业打捞件（硫化矿精粉、萤石、石膏、天青石、烧绿石、青石棉、铅粒、废料/塑料、低阶电路残件，深渊/热液稀有星金属/火山矿）；</li>
 *   <li><b>10%</b> 海底杂物（酸蚀淤泥、钙化骨苇、欧罗巴圆石、空玻璃瓶、磷骨簇，随海之眷顾递减）。</li>
 * </ul>
 */
public final class AcidSeaFishingLoot {

	/** 有效酸海垂钓所需的最小连片「酸腐核海水」格数（小于该值则静默不咬钩）。 */
	public static final int MIN_CONNECTED_ACID_SEA = 24;

	/** 暴风期间每次起钩拽出活体欧罗巴鱼的概率（~8%）。 */
	public static final float STORM_LIVE_FISH_CHANCE = 0.08F;

	public static final int BAIT_NONE = 0;
	/** 萤石粉 → 酸海灯鱼（氟膜灯鳉） */
	public static final int BAIT_GLOWSTONE = 1;
	/** 硫粉 → 酸雾鳐鱼（硫囊蝠鲼） */
	public static final int BAIT_SULFUR = 2;
	/** 酸海生鱼肉 → 深渊毒鳗（裂渊硝鳗） */
	public static final int BAIT_ACID_FISH = 3;
	/** 烈焰粉 → 熔鳞铁鱼（熔壳热液鱼） */
	public static final int BAIT_BLAZE = 4;

	private AcidSeaFishingLoot() {}

	/* =========================================================================
	 * 1. 仅扫描快捷栏 0~8 号槽位的定向鱼饵
	 * ========================================================================= */

	public static int classifyBait(ItemStack stack) {
		if(stack == null || stack.getItem() == null || stack.stackSize <= 0) return BAIT_NONE;
		Item item = stack.getItem();
		if(item == Items.glowstone_dust) return BAIT_GLOWSTONE;
		if(com.hbm.items.ModItems.sulfur != null && item == com.hbm.items.ModItems.sulfur) return BAIT_SULFUR;
		if(ModItems.acid_fish_raw != null && item == ModItems.acid_fish_raw) return BAIT_ACID_FISH;
		if(item == Items.blaze_powder) return BAIT_BLAZE;
		return BAIT_NONE;
	}

	/** 仅扫描玩家快捷栏 0~8 号槽位（绝不碰主背包 9~35），返回最靠左的可用鱼饵类型。 */
	public static int scanHotbarBait(EntityPlayer player) {
		if(player == null || player.inventory == null || player.inventory.mainInventory == null) {
			return BAIT_NONE;
		}
		ItemStack[] inv = player.inventory.mainInventory;
		int limit = Math.min(9, inv.length);
		for(int i = 0; i < limit; i++) {
			int type = classifyBait(inv[i]);
			if(type != BAIT_NONE) return type;
		}
		return BAIT_NONE;
	}

	/** 起钩消耗快捷栏 0~8 号槽位中的 1 份定向鱼饵（创造模式不扣除），返回本次生效的鱼饵类型。 */
	public static int consumeHotbarBait(EntityPlayer player) {
		if(player == null || player.inventory == null || player.inventory.mainInventory == null) {
			return BAIT_NONE;
		}
		ItemStack[] inv = player.inventory.mainInventory;
		int limit = Math.min(9, inv.length);
		for(int i = 0; i < limit; i++) {
			int type = classifyBait(inv[i]);
			if(type != BAIT_NONE) {
				if(!player.capabilities.isCreativeMode) {
					inv[i].stackSize--;
					if(inv[i].stackSize <= 0) {
						inv[i] = null;
					}
					player.inventory.markDirty();
					if(player.inventoryContainer != null) {
						player.inventoryContainer.detectAndSendChanges();
					}
				}
				return type;
			}
		}
		return BAIT_NONE;
	}

	/* =========================================================================
	 * 2. 轻量 6 邻域 BFS：校验连片「酸腐核海水」>= 24 格
	 * ========================================================================= */

	public static boolean hasConnectedAcidSea(World world, int sx, int sy, int sz, int targetCount) {
		Block acid = ModBlocks.acid_nuclear_seawater;
		if(world == null || acid == null) return false;

		// 若浮标正停在海面上方 1 格空气内，向下探 1 格定位水面
		if(world.getBlock(sx, sy, sz) != acid) {
			if(sy > 1 && world.getBlock(sx, sy - 1, sz) == acid) {
				sy = sy - 1;
			} else {
				return false;
			}
		}

		Queue<int[]> queue = new ArrayDeque<int[]>();
		Set<Long> visited = new HashSet<Long>();
		long startKey = packPos(sx, sy, sz);
		visited.add(Long.valueOf(startKey));
		queue.add(new int[] { sx, sy, sz });

		final int[][] dirs = new int[][] {
			{ 1, 0, 0 }, { -1, 0, 0 },
			{ 0, 0, 1 }, { 0, 0, -1 },
			{ 0, -1, 0 }, { 0, 1, 0 }
		};

		while(!queue.isEmpty() && visited.size() < targetCount) {
			int[] cur = queue.poll();
			for(int i = 0; i < dirs.length; i++) {
				int nx = cur[0] + dirs[i][0];
				int ny = cur[1] + dirs[i][1];
				int nz = cur[2] + dirs[i][2];
				if(ny < 1 || ny > 254) continue;
				long key = packPos(nx, ny, nz);
				if(visited.contains(Long.valueOf(key))) continue;
				if(!world.blockExists(nx, ny, nz)) continue;
				if(world.getBlock(nx, ny, nz) == acid) {
					visited.add(Long.valueOf(key));
					if(visited.size() >= targetCount) return true;
					queue.add(new int[] { nx, ny, nz });
				}
			}
		}
		return visited.size() >= targetCount;
	}

	private static long packPos(int x, int y, int z) {
		return (((long) x & 0x3FFFFFFL) << 38) | (((long) y & 0xFFFL) << 26) | ((long) z & 0x3FFFFFFL);
	}

	/* =========================================================================
	 * 3. 暴风彩蛋：直接把活体欧罗巴原生鱼从酸海中拽飞向玩家，并解锁「姜太公钓鱼」
	 * ========================================================================= */

	public static boolean spawnLiveEuropaFish(World world, double hx, double hy, double hz,
			EntityPlayer angler, int baitType) {
		if(world == null || world.isRemote || angler == null) return false;
		int bx = MathHelper.floor_double(hx);
		int by = MathHelper.floor_double(hy);
		int bz = MathHelper.floor_double(hz);

		int species = pickFishSpecies(world, bx, by, bz, world.rand, true, baitType);
		EntityEuropaFish fish;
		switch(species) {
		case 1:
			fish = new EntitySulfurRay(world);
			break;
		case 2:
			fish = new EntityNitrosylEel(world);
			break;
		case 3:
			fish = new EntityVentChimera(world);
			break;
		default:
			fish = new EntityFluorofin(world);
			break;
		}

		fish.setLocationAndAngles(hx, hy + 0.35D, hz, world.rand.nextFloat() * 360.0F, 0.0F);
		double dx = angler.posX - hx;
		double dy = (angler.posY + 0.5D) - (hy + 0.35D);
		double dz = angler.posZ - hz;
		double dist = MathHelper.sqrt_double(dx * dx + dy * dy + dz * dz);
		double scale = 0.11D;
		fish.motionX = dx * scale;
		fish.motionY = dy * scale + MathHelper.sqrt_double(dist) * 0.10D + 0.24D;
		fish.motionZ = dz * scale;
		fish.velocityChanged = true;

		if(world.spawnEntityInWorld(fish)) {
			world.playSoundEffect(hx, hy, hz, "random.splash", 0.9F, 0.85F + world.rand.nextFloat() * 0.25F);
			ModAchievements.unlock(angler, ModAchievements.jiang_taigong);
			return true;
		}
		return false;
	}

	/* =========================================================================
	 * 4. 重打捞风味战利品表（48% 鱼类与生物 / 22% 沉海补给 / 20% 矿物与打捞 / 10% 杂物）
	 * ========================================================================= */

	public static ItemStack rollAcidSeaLoot(World world, int wx, int wy, int wz,
			EntityPlayer angler, int luckLevel, boolean stormActive, int baitType) {
		Random rand = world.rand;
		int luck = MathHelper.clamp_int(luckLevel, 0, 5);

		int wBio = 480;
		int wSupply = 220 + luck * 12;
		int wMineral = 200 + luck * 12;
		int wJunk = Math.max(10, 100 - luck * 20);

		if(stormActive) {
			wSupply += 40;
			wMineral += 50;
			wJunk = Math.max(10, wJunk - 35);
		}
		if(baitType != BAIT_NONE) {
			wBio += 120;
		}

		int total = wBio + wSupply + wMineral + wJunk;
		int roll = rand.nextInt(total);

		ItemStack result;
		if(roll < wBio) {
			result = rollFishAndBio(world, wx, wy, wz, rand, stormActive, baitType);
		} else if(roll < wBio + wSupply) {
			result = rollSunkenSupplies(rand, luck, stormActive);
		} else if(roll < wBio + wSupply + wMineral) {
			result = rollSeabedMinerals(world, wx, wy, wz, rand, luck, stormActive);
		} else {
			result = rollSeabedJunk(rand);
		}

		if(result == null || result.getItem() == null) {
			if(ModItems.acid_fish_raw != null) return new ItemStack(ModItems.acid_fish_raw, 1);
			return new ItemStack(Items.fish, 1);
		}
		return result;
	}

	/** 0=酸海灯鱼, 1=酸雾鳐鱼, 2=深渊毒鳗, 3=熔鳞铁鱼 */
	private static int pickFishSpecies(World world, int wx, int wy, int wz, Random rand,
			boolean stormActive, int baitType) {
		boolean volcanic = EuropaFishSpawner.isNearVolcanicHabitat(world, wx, wy, wz);
		boolean deep = isDeepAcidSea(world, wx, wy, wz);
		boolean shallow = !deep && (wy >= EuropaLostMode.SEA_LEVEL - 10);

		int w0, w1, w2, w3;
		if(volcanic) {
			w0 = 16; w1 = 22; w2 = 14; w3 = 48;
		} else if(deep) {
			w0 = 14; w1 = 26; w2 = 46; w3 = 14;
		} else if(shallow) {
			w0 = 54; w1 = 24; w2 = 12; w3 = 10;
		} else {
			w0 = 30; w1 = 38; w2 = 20; w3 = 12;
		}

		// 暴风期间深水与热液稀有鱼上浮活跃
		if(stormActive) {
			w2 += 18;
			w3 += 14;
		}

		// 定向鱼饵强加权目标鱼种（目标权重约抬升至 ~68%~78%）
		if(baitType == BAIT_GLOWSTONE) {
			w0 += 190;
		} else if(baitType == BAIT_SULFUR) {
			w1 += 190;
		} else if(baitType == BAIT_ACID_FISH) {
			w2 += 190;
		} else if(baitType == BAIT_BLAZE) {
			w3 += 190;
		}

		int sum = w0 + w1 + w2 + w3;
		int r = rand.nextInt(sum);
		if(r < w0) return 0;
		if(r < w0 + w1) return 1;
		if(r < w0 + w1 + w2) return 2;
		return 3;
	}

	private static boolean isDeepAcidSea(World world, int wx, int wy, int wz) {
		if(wy <= 36) return true;
		Block acid = ModBlocks.acid_nuclear_seawater;
		if(acid == null || wy <= 14) return false;
		// 下探 10 格仍为酸腐核海水视为深水/海沟
		return world.getBlock(wx, wy - 10, wz) == acid;
	}

	private static ItemStack rollFishAndBio(World world, int wx, int wy, int wz, Random rand,
			boolean stormActive, int baitType) {
		// 投饵时整条欧罗巴鱼占比 78%，无饵时 65%，其余为各类生物器官/外骨骼组织
		float wholeChance = (baitType != BAIT_NONE) ? 0.78F : 0.65F;
		if(rand.nextFloat() < wholeChance) {
			int sp = pickFishSpecies(world, wx, wy, wz, rand, stormActive, baitType);
			Item fishItem;
			switch(sp) {
			case 1: fishItem = ModItems.europa_whole_sulfur_ray; break;
			case 2: fishItem = ModItems.europa_whole_nitrosyl_eel; break;
			case 3: fishItem = ModItems.europa_whole_vent_chimera; break;
			default: fishItem = ModItems.europa_whole_fluorofin; break;
			}
			if(fishItem != null) return new ItemStack(fishItem, 1);
		}

		WeightedPool pool = new WeightedPool();
		pool.add(ModItems.acid_fish_raw, 0, 1, 2, 24);
		pool.add(ModItems.acid_fish_membrane, 0, 1, 2, 16);
		pool.add(ModItems.sulfur_ray_hide, 0, 1, 1, 14);
		pool.add(ModItems.sulfur_mist_sac, 0, 1, 1, 12);
		pool.add(ModItems.abyssal_eel_fang, 0, 1, 2, stormActive ? 14 : 10);
		pool.add(ModItems.nitrosyl_venom_sac, 0, 1, 1, stormActive ? 12 : 8);
		pool.add(ModItems.magma_iron_scale, 0, 1, 2, stormActive ? 12 : 8);
		pool.add(ModItems.centipede_chitin_plate, 0, 1, 2, 10);
		pool.add(ModItems.centipede_venom_gland, 0, 1, 1, 7);
		pool.add(ModItems.fluor_calcium_crust, 0, 1, 2, 12);
		pool.add(ModItems.silica_carapace_plate, 0, 1, 1, 9);
		pool.add(ModItems.pitcher_spore, 0, 1, 2, 7);
		return pool.pick(rand);
	}

	private static ItemStack rollSunkenSupplies(Random rand, int luck, boolean stormActive) {
		WeightedPool pool = new WeightedPool();

		// 1. 塔可夫军用罐头与烈酒
		pool.add(ModTarkovFood.get("can_gigabeef"), 0, 1, 1, 9);
		pool.add(ModTarkovFood.get("can_condensed_milk"), 0, 1, 1, 10);
		pool.add(ModTarkovFood.get("can_tushonka"), 0, 1, 1, 7);
		pool.add(ModTarkovFood.get("can_green_peas"), 0, 1, 1, 11);
		pool.add(ModTarkovFood.get("can_sprats"), 0, 1, 1, 10);
		pool.add(ModTarkovFood.get("can_duck_pate"), 0, 1, 1, 8);
		pool.add(ModTarkovFood.get("can_squash"), 0, 1, 1, 10);
		pool.add(ModTarkovFood.get("bottle_beer"), 0, 1, 1, 8);
		pool.add(ModTarkovFood.get("bottle_vodka"), 0, 1, 1, 6);
		pool.add(ModTarkovFood.get("bottle_whiskey"), 0, 1, 1, 6);
		pool.add(ModTarkovFood.get("bottle_moonshine"), 0, 1, 1, 4);

		// 2. HBM 原版罐头
		Item conserve = com.hbm.items.ModItems.canned_conserve;
		if(conserve != null) {
			pool.add(conserve, ItemConserve.EnumFoodType.BEEF.ordinal(), 1, 1, 9);
			pool.add(conserve, ItemConserve.EnumFoodType.MYSTERY.ordinal(), 1, 1, 8);
			pool.add(conserve, ItemConserve.EnumFoodType.CHEESE.ordinal(), 1, 1, 8);
			pool.add(conserve, ItemConserve.EnumFoodType.MILK.ordinal(), 1, 1, 8);
			pool.add(conserve, ItemConserve.EnumFoodType.ASBESTOS.ordinal(), 1, 1, 4);
			pool.add(conserve, ItemConserve.EnumFoodType.LEFTOVERS.ordinal(), 1, 1, 7);
			pool.add(conserve, ItemConserve.EnumFoodType.CHINESE.ordinal(), 1, 1, 7);
			pool.add(conserve, ItemConserve.EnumFoodType.FRIED.ordinal(), 1, 1, 6);
			pool.add(conserve, ItemConserve.EnumFoodType.BARK.ordinal(), 1, 1, 6);
		}

		// 3. 核子可乐系列 & 稀有密封辣椒种袋
		pool.add(com.hbm.items.ModItems.bottle_nuka, 0, 1, 1, 9);
		pool.add(com.hbm.items.ModItems.bottle_cherry, 0, 1, 1, 6);
		pool.add(com.hbm.items.ModItems.bottle_quantum, 0, 1, 1, 2 + luck);
		pool.add(ModItems.nuclear_chili, 0, 1, 2, 3 + luck);

		// 4. 稀有海底漂流酒瓶（从安全名酒目录中抽取 1 瓶）
		int driftWeight = 3 + luck + (stormActive ? 2 : 0);
		if(ModItems.industrial_bottle != null) {
			List<BrewCatalog.CatalogEntry> catalog = BrewCatalog.getAllEntries();
			if(catalog != null && !catalog.isEmpty()) {
				BrewCatalog.CatalogEntry pick = catalog.get(rand.nextInt(catalog.size()));
				ItemStack driftBottle = pick.createStack(ModItems.industrial_bottle);
				if(driftBottle != null) {
					pool.addStack(driftBottle, driftWeight);
				}
			}
		}

		// 5. 沉海前哨科考耗材与急救品
		if(ModBlocks.acid_glowstick != null) {
			pool.add(Item.getItemFromBlock(ModBlocks.acid_glowstick), 0, 1, 3, 12);
		}
		pool.add(ModItems.acid_carboy, ItemAcidCarboy.META_EMPTY, 1, 1, 9);
		ItemStack acidCladding = ItemAcidProofMod.createFull();
		if(acidCladding != null) {
			pool.addStack(acidCladding, 3 + luck + (stormActive ? 2 : 0));
		}
		ItemStack pinwheel = createOxyPinwheelStack();
		if(pinwheel != null) {
			pool.addStack(pinwheel, 4 + (stormActive ? 2 : 0));
		}
		pool.add(com.hbm.items.ModItems.syringe_metal_stimpak, 0, 1, 1, 7);
		pool.add(com.hbm.items.ModItems.radaway, 0, 1, 1, 8);
		pool.add(com.hbm.items.ModItems.radaway_strong, 0, 1, 1, 3 + luck);

		return pool.pick(rand);
	}

	private static ItemStack rollSeabedMinerals(World world, int wx, int wy, int wz, Random rand,
			int luck, boolean stormActive) {
		boolean volcanic = EuropaFishSpawner.isNearVolcanicHabitat(world, wx, wy, wz);
		boolean deep = isDeepAcidSea(world, wx, wy, wz);

		WeightedPool pool = new WeightedPool();
		pool.add(ModItems.eeloo_sulfide_concentrate, 0, 1, 2, 22);
		pool.add(com.hbm.items.ModItems.fluorite, 0, 1, 3, 18);
		pool.add(ModItems.gypsum, 0, 1, 2, 16);
		pool.add(ModItems.celestite, 0, 1, 2, 14);
		pool.add(ModItems.powder_pyrochlore, 0, 1, 2, 11 + luck);
		pool.add(ModItems.powder_blue_asbestos, 0, 1, 2, 12);
		pool.add(com.hbm.items.ModItems.nugget_lead, 0, 2, 5, 16);
		pool.add(com.hbm.items.ModItems.scrap, 0, 1, 3, 16);
		pool.add(com.hbm.items.ModItems.scrap_plastic, 0, 1, 2, 14);

		// 低阶沉船电子残件
		Item circuit = com.hbm.items.ModItems.circuit;
		if(circuit != null) {
			pool.add(circuit, ItemCircuit.EnumCircuitType.VACUUM_TUBE.ordinal(), 1, 2, 10);
			pool.add(circuit, ItemCircuit.EnumCircuitType.CAPACITOR.ordinal(), 1, 2, 10);
			pool.add(circuit, ItemCircuit.EnumCircuitType.PCB.ordinal(), 1, 1, 7);
			pool.add(circuit, ItemCircuit.EnumCircuitType.ANALOG.ordinal(), 1, 1, 5 + luck);
		}

		// 深海/热液/暴风高价值稀有打捞物
		int rareBoost = (deep ? 4 : 0) + (volcanic ? 6 : 0) + (stormActive ? 4 : 0) + luck * 2;
		pool.add(ModItems.powder_volcanic_sinter, 0, 1, 2, 4 + rareBoost);
		pool.add(com.hbm.items.ModItems.gem_volcanic, 0, 1, 1, 2 + (volcanic ? 5 : 0) + (stormActive ? 2 : 0) + luck);
		pool.add(com.hbm.items.ModItems.crystal_starmetal, 0, 1, 1, 1 + (deep ? 2 : 0) + (stormActive ? 2 : 0) + luck);

		return pool.pick(rand);
	}

	private static ItemStack rollSeabedJunk(Random rand) {
		WeightedPool pool = new WeightedPool();
		if(ModBlocks.acid_silt != null) {
			pool.add(Item.getItemFromBlock(ModBlocks.acid_silt), 0, 1, 2, 26);
		}
		pool.add(ModItems.calcified_bone_reed, 0, 1, 2, 24);
		if(ModBlocks.eeloo_cobblestone != null) {
			pool.add(Item.getItemFromBlock(ModBlocks.eeloo_cobblestone), 0, 1, 2, 20);
		}
		pool.add(com.hbm.items.ModItems.bottle_empty, 0, 1, 1, 16);
		pool.add(ModItems.phosphor_bone_cluster, 0, 1, 1, 14);
		return pool.pick(rand);
	}

	/** 优先返回航天版原生氧气转轮 (hbm:item.oxy_pinwheel)，基础 HBM 环境回退为本附属氧气转轮。 */
	private static ItemStack createOxyPinwheelStack() {
		Item nativePinwheel = GameRegistry.findItem("hbm", "item.oxy_pinwheel");
		if(nativePinwheel == null) {
			nativePinwheel = GameRegistry.findItem("hbm", "oxy_pinwheel");
		}
		if(nativePinwheel != null) {
			return new ItemStack(nativePinwheel, 1, 0);
		}
		if(ModItems.oxy_pinwheel != null) {
			return new ItemStack(ModItems.oxy_pinwheel, 1, 0);
		}
		return null;
	}

	/* =========================================================================
	 * 5. 轻量权重抽签池（自动过滤 null，兼容基础 HBM 与航天版）
	 * ========================================================================= */

	private static final class WeightedEntry {
		final Item item;
		final int meta;
		final int minCount;
		final int maxCount;
		final ItemStack presetStack;
		final int weight;

		WeightedEntry(Item item, int meta, int minCount, int maxCount, int weight) {
			this.item = item;
			this.meta = meta;
			this.minCount = minCount;
			this.maxCount = maxCount;
			this.presetStack = null;
			this.weight = weight;
		}

		WeightedEntry(ItemStack presetStack, int weight) {
			this.item = presetStack.getItem();
			this.meta = presetStack.getItemDamage();
			this.minCount = presetStack.stackSize;
			this.maxCount = presetStack.stackSize;
			this.presetStack = presetStack;
			this.weight = weight;
		}

		ItemStack create(Random rand) {
			if(presetStack != null) return presetStack.copy();
			int count = (maxCount > minCount) ? (minCount + rand.nextInt(maxCount - minCount + 1)) : minCount;
			return new ItemStack(item, count, meta);
		}
	}

	private static final class WeightedPool {
		private final List<WeightedEntry> list = new ArrayList<WeightedEntry>();
		private int totalWeight = 0;

		void add(Item item, int meta, int minCount, int maxCount, int weight) {
			if(item == null || weight <= 0) return;
			list.add(new WeightedEntry(item, meta, minCount, maxCount, weight));
			totalWeight += weight;
		}

		void addStack(ItemStack stack, int weight) {
			if(stack == null || stack.getItem() == null || weight <= 0) return;
			list.add(new WeightedEntry(stack, weight));
			totalWeight += weight;
		}

		ItemStack pick(Random rand) {
			if(totalWeight <= 0 || list.isEmpty()) return null;
			int r = rand.nextInt(totalWeight);
			for(int i = 0; i < list.size(); i++) {
				WeightedEntry e = list.get(i);
				r -= e.weight;
				if(r < 0) {
					return e.create(rand);
				}
			}
			return list.get(list.size() - 1).create(rand);
		}
	}
}
