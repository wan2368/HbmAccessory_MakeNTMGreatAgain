package com.makentmgreatagain.corebound;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;

import com.makentmgreatagain.MakeNTMGreatAgain;
import com.makentmgreatagain.ModCreativeTabs;
import com.makentmgreatagain.europa.EuropaCleanRoomManager;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import net.minecraft.block.Block;
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.init.Blocks;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.ChatComponentText;
import net.minecraft.util.ChatComponentTranslation;
import net.minecraft.util.EnumChatFormatting;
import net.minecraft.util.MathHelper;
import net.minecraft.util.StatCollector;
import net.minecraft.world.World;
import net.minecraft.world.WorldServer;
import net.minecraft.world.chunk.Chunk;

/**
 * 「热源探测仪（Handheld Thermal Scanner）」：
 * <ul>
 *   <li><b>右键（落日七号密闭舱内）</b>：输出完整热平衡诊断——室温/室外温差、围护壁隔热率、室外渗热、
 *       室内运行机器产热清单、主动制冷量以及隔热最差的漏热薄弱墙面方向；</li>
 *   <li><b>右键（室外）或潜行右键（任意位置）</b>：单次按需扫描半径 44 格内强热源（黑烟囱、炽热硅盐熔渣、
 *       岩浆/余烬岩刺与运行中的高温机器），输出方位距离并发射一束瞬时红外示踪粒子（零常驻实体、1 秒冷却防刷）；</li>
 *   <li><b>随身超温警示音</b>：放于背包/快捷栏时，当所处位置实际温度 ≥ 125°C 时低频轻响警示。</li>
 * </ul>
 */
public class ItemThermalScanner extends Item {

	private static final int SCAN_RADIUS_TE = 48;
	private static final int SCAN_RADIUS_GEO = 36;
	private static final long SCAN_COOLDOWN_TICKS = 20L;

	private static final class ThermalPing {
		final int x, y, z;
		final double distSq;
		final int priority;
		final String labelKey;

		ThermalPing(int x, int y, int z, double distSq, int priority, String labelKey) {
			this.x = x;
			this.y = y;
			this.z = z;
			this.distSq = distSq;
			this.priority = priority;
			this.labelKey = labelKey;
		}
	}

	public ItemThermalScanner() {
		setUnlocalizedName("corebound_thermal_scanner");
		setTextureName(MakeNTMGreatAgain.MODID + ":corebound_thermal_scanner");
		setCreativeTab(ModCreativeTabs.TAB_GEAR);
		setMaxStackSize(1);
	}

	@Override
	public void onUpdate(ItemStack stack, World world, Entity entity, int slot, boolean inHand) {
		if(world == null || world.isRemote || !(entity instanceof EntityPlayer)) return;
		if(!CoreboundMode.isCoreboundWorld(world)) return;
		if((world.getTotalWorldTime() % 40L) != 0L) return;

		EntityPlayer player = (EntityPlayer) entity;
		if(!isFirstScannerSlot(player, slot)) return;

		int px = MathHelper.floor_double(player.posX);
		int pyEye = MathHelper.floor_double(player.posY + player.getEyeHeight());
		int pz = MathHelper.floor_double(player.posZ);
		float outdoorTemp = CoreboundThermalEngine.computeLocalOutdoorTempC(world, px, pyEye, pz);
		EuropaCleanRoomManager.RoomBoundsView view = EuropaCleanRoomManager.getRoomAndBoundsAt(world, px, pyEye, pz);
		float effTemp = (view != null && view.atmosphere != null)
				? CoreboundRoomPhysics.sampleRoomTempAtHeight(view.atmosphere, pyEye, view.minY, view.maxY, outdoorTemp)
				: outdoorTemp;

		if(effTemp >= 240.0F) {
			world.playSoundAtEntity(player, "hbm:item.techBleep", 0.42F, 1.50F);
		} else if(effTemp >= 125.0F) {
			world.playSoundAtEntity(player, "hbm:item.techBleep", 0.28F, 1.15F);
		}
	}

	private static boolean isFirstScannerSlot(EntityPlayer player, int slot) {
		ItemStack[] main = player.inventory.mainInventory;
		for(int i = 0; i < slot && i < main.length; i++) {
			if(main[i] != null && main[i].getItem() == CoreboundBlocks.thermal_scanner) {
				return false;
			}
		}
		return true;
	}

	@Override
	public ItemStack onItemRightClick(ItemStack stack, World world, EntityPlayer player) {
		if(world == null || world.isRemote || player == null) return stack;

		long now = world.getTotalWorldTime();
		if(stack.stackTagCompound == null) stack.stackTagCompound = new NBTTagCompound();
		long last = stack.stackTagCompound.getLong("lastThermalScan");
		if(now - last < SCAN_COOLDOWN_TICKS && now >= last) {
			return stack;
		}
		stack.stackTagCompound.setLong("lastThermalScan", now);

		world.playSoundAtEntity(player, "hbm:item.techBoop", 0.95F, 1.15F);

		int px = MathHelper.floor_double(player.posX);
		int pyEye = MathHelper.floor_double(player.posY + player.getEyeHeight());
		int pz = MathHelper.floor_double(player.posZ);

		boolean inCorebound = CoreboundMode.isCoreboundWorld(world);
		if(inCorebound && !player.isSneaking()) {
			EuropaCleanRoomManager.RoomBoundsView view = EuropaCleanRoomManager.getRoomAndBoundsAt(world, px, pyEye, pz);
			if(view != null && view.atmosphere != null && view.cells != null && !view.cells.isEmpty()) {
				printRoomThermalDiagnostic(world, player, view);
				return stack;
			}
		}

		performDirectionalThermalScan(world, player, px, pyEye, pz);
		return stack;
	}

	private static void printRoomThermalDiagnostic(World world, EntityPlayer player,
			EuropaCleanRoomManager.RoomBoundsView view) {
		CoreboundRoomPhysics.RoomThermalDiagnostic diag =
				CoreboundRoomPhysics.diagnoseRoomThermal(world, view.cells, view.atmosphere);

		sendLine(player, EnumChatFormatting.GOLD, "item.corebound_thermal_scanner.report.header");
		sendLine(player, diag.roomTempC >= 75.0F ? EnumChatFormatting.RED : EnumChatFormatting.GREEN,
				"item.corebound_thermal_scanner.report.temps",
				Integer.valueOf(Math.round(diag.roomTempC)),
				Integer.valueOf(Math.round(diag.outdoorTempC)));
		sendLine(player, EnumChatFormatting.AQUA,
				"item.corebound_thermal_scanner.report.insulation",
				Integer.valueOf(Math.round(diag.insulation * 100.0F)),
				String.format(Locale.US, "%.1f", Float.valueOf(diag.infiltrationC)));
		sendLine(player, EnumChatFormatting.YELLOW,
				"item.corebound_thermal_scanner.report.balance",
				String.format(Locale.US, "%.1f", Float.valueOf(diag.internalHeatC)),
				String.format(Locale.US, "%.1f", Float.valueOf(diag.activeCoolingC)));
		if(diag.vacuumShielded) {
			String signed = String.format(Locale.US, "%+.1f", Float.valueOf(diag.sharedWallDeltaC));
			sendLine(player, EnumChatFormatting.AQUA, "item.corebound_thermal_scanner.report.vacuum_jacket", signed);
		} else if(diag.sharedWallDeltaC >= 0.5F) {
			sendLine(player, EnumChatFormatting.RED, "item.corebound_thermal_scanner.report.shared_heat",
					String.format(Locale.US, "%.1f", Float.valueOf(diag.sharedWallDeltaC)));
		} else if(diag.sharedWallDeltaC <= -0.5F) {
			sendLine(player, EnumChatFormatting.AQUA, "item.corebound_thermal_scanner.report.shared_cool",
					String.format(Locale.US, "%.1f", Float.valueOf(-diag.sharedWallDeltaC)));
		}

		if(diag.weakestFace >= 0) {
			ChatComponentTranslation faceComp = new ChatComponentTranslation(
					"item.corebound_thermal_scanner.face." + diag.weakestFace);
			faceComp.getChatStyle().setColor(EnumChatFormatting.GOLD);
			ChatComponentTranslation line = new ChatComponentTranslation(
					"item.corebound_thermal_scanner.report.weak_face",
					faceComp, Integer.valueOf(Math.round(diag.weakestFaceInsulation * 100.0F)));
			line.getChatStyle().setColor(EnumChatFormatting.YELLOW);
			player.addChatComponentMessage(line);
		} else {
			sendLine(player, EnumChatFormatting.GREEN, "item.corebound_thermal_scanner.report.all_insulated");
		}

		if(diag.heatSources.isEmpty()) {
			sendLine(player, EnumChatFormatting.GRAY, "item.corebound_thermal_scanner.report.no_indoor_sources");
		} else {
			sendLine(player, EnumChatFormatting.GOLD, "item.corebound_thermal_scanner.report.indoor_sources",
					Integer.valueOf(diag.heatSources.size()));
			Collections.sort(diag.heatSources, new Comparator<CoreboundRoomPhysics.HeatSourceEntry>() {
				@Override
				public int compare(CoreboundRoomPhysics.HeatSourceEntry a, CoreboundRoomPhysics.HeatSourceEntry b) {
					return Float.compare(b.heatUnits, a.heatUnits);
				}
			});
			int limit = Math.min(5, diag.heatSources.size());
			for(int i = 0; i < limit; i++) {
				CoreboundRoomPhysics.HeatSourceEntry e = diag.heatSources.get(i);
				double dist = Math.sqrt(player.getDistanceSq(e.x + 0.5D, e.y + 0.5D, e.z + 0.5D));
				ChatComponentText item = new ChatComponentText("  - ");
				item.getChatStyle().setColor(EnumChatFormatting.DARK_GRAY);
				ChatComponentTranslation name = new ChatComponentTranslation(e.unlocalizedBlockName);
				name.getChatStyle().setColor(EnumChatFormatting.RED);
				ChatComponentText detail = new ChatComponentText(String.format(Locale.US,
						" (%d, %d, %d) %.0fm [H:%.1f]",
						Integer.valueOf(e.x), Integer.valueOf(e.y), Integer.valueOf(e.z),
						Double.valueOf(dist), Float.valueOf(e.heatUnits)));
				detail.getChatStyle().setColor(EnumChatFormatting.GRAY);
				item.appendSibling(name).appendSibling(detail);
				player.addChatComponentMessage(item);
			}
		}
	}

	@SuppressWarnings("unchecked")
	private static void performDirectionalThermalScan(World world, EntityPlayer player, int px, int py, int pz) {
		List<ThermalPing> pings = new ArrayList<ThermalPing>(8);

		// 1) 扫描已加载区块内的运行热源 TileEntity（不触发区块加载）
		int minCx = (px - SCAN_RADIUS_TE) >> 4;
		int maxCx = (px + SCAN_RADIUS_TE) >> 4;
		int minCz = (pz - SCAN_RADIUS_TE) >> 4;
		int maxCz = (pz + SCAN_RADIUS_TE) >> 4;
		double maxTeDistSq = SCAN_RADIUS_TE * (double) SCAN_RADIUS_TE;

		for(int cx = minCx; cx <= maxCx; cx++) {
			for(int cz = minCz; cz <= maxCz; cz++) {
				if(!isChunkLoaded(world, cx, cz)) continue;
				Chunk ch = world.getChunkFromChunkCoords(cx, cz);
				if(ch == null || ch.chunkTileEntityMap == null || ch.chunkTileEntityMap.isEmpty()) continue;
				Collection<TileEntity> tes = ch.chunkTileEntityMap.values();
				for(TileEntity te : tes) {
					if(te == null || te.isInvalid()) continue;
					double dx = (te.xCoord + 0.5D) - player.posX;
					double dy = (te.yCoord + 0.5D) - player.posY;
					double dz = (te.zCoord + 0.5D) - player.posZ;
					double dSq = dx * dx + dy * dy + dz * dz;
					if(dSq > maxTeDistSq) continue;
					float heat = CoreboundRoomPhysics.evaluateTileHeatUnits(te);
					if(heat > 0.0F) {
						Block blk = ch.getBlock(te.xCoord & 15, te.yCoord, te.zCoord & 15);
						String key = blk != null ? (blk.getUnlocalizedName() + ".name") : "item.corebound_thermal_scanner.src.machine";
						int prio = heat >= 18.0F ? 3 : 2;
						addClusteredPing(pings, new ThermalPing(te.xCoord, te.yCoord, te.zCoord, dSq, prio, key));
					}
				}
			}
		}

		// 2) 步长 2 格轻量扫描周边 36 格地质热异常（超临界黑烟囱 / 岩浆 / 炽热硅盐熔渣 / 余烬岩刺）
		int yMin = Math.max(4, py - 24);
		int yMax = Math.min(248, py + 24);
		Chunk[] chunkRef = new Chunk[1];
		int[] chunkPos = new int[] { Integer.MIN_VALUE, Integer.MIN_VALUE };

		for(int x = px - SCAN_RADIUS_GEO; x <= px + SCAN_RADIUS_GEO; x += 2) {
			for(int z = pz - SCAN_RADIUS_GEO; z <= pz + SCAN_RADIUS_GEO; z += 2) {
				int cx = x >> 4;
				int cz = z >> 4;
				Chunk ch = chunkRef[0];
				if(ch == null || chunkPos[0] != cx || chunkPos[1] != cz) {
					if(!isChunkLoaded(world, cx, cz)) continue;
					ch = world.getChunkFromChunkCoords(cx, cz);
					chunkRef[0] = ch;
					chunkPos[0] = cx;
					chunkPos[1] = cz;
				}
				if(ch == null) continue;
				int lx = x & 15, lz = z & 15;
				for(int y = yMin; y <= yMax; y += 2) {
					Block b = ch.getBlock(lx, y, lz);
					if(b == null || b == Blocks.air) continue;
					int prio = 0;
					String key = null;
					if(b == CoreboundBlocks.supercritical_vent) {
						prio = 4;
						key = b.getUnlocalizedName() + ".name";
					} else if(CoreboundBlocks.iron_nickel_fluid != null && b == CoreboundBlocks.iron_nickel_fluid) {
						prio = 3;
						key = b.getUnlocalizedName() + ".name";
					} else if(b == Blocks.lava || b == Blocks.flowing_lava) {
						prio = 3;
						key = "item.corebound_thermal_scanner.src.lava";
					} else if(b == CoreboundBlocks.silicate_slag) {
						prio = 2;
						key = b.getUnlocalizedName() + ".name";
					} else if(b == CoreboundBlocks.ember_spire) {
						prio = 2;
						key = b.getUnlocalizedName() + ".name";
					}
					if(prio > 0) {
						double dx = (x + 0.5D) - player.posX;
						double dy = (y + 0.5D) - player.posY;
						double dz = (z + 0.5D) - player.posZ;
						addClusteredPing(pings, new ThermalPing(x, y, z, dx * dx + dy * dy + dz * dz, prio, key));
					}
				}
			}
		}

		// 3) 落日七号 L4 专属：在 Y<=55 深度时精确扫描 Y=5 铁镍海底的「地核熔岩裂隙」（单层按需查找，零常驻开销）
		if(CoreboundMode.isCoreboundWorld(world) && py <= 55
				&& com.makentmgreatagain.init.ModBlocks.core_fissure != null) {
			Block fissure = com.makentmgreatagain.init.ModBlocks.core_fissure;
			String fissureKey = fissure.getUnlocalizedName() + ".name";
			Chunk fChunk = null;
			int fCx = Integer.MIN_VALUE, fCz = Integer.MIN_VALUE;
			for(int x = px - SCAN_RADIUS_GEO; x <= px + SCAN_RADIUS_GEO; x++) {
				int cx = x >> 4;
				for(int z = pz - SCAN_RADIUS_GEO; z <= pz + SCAN_RADIUS_GEO; z++) {
					int cz = z >> 4;
					if(fChunk == null || fCx != cx || fCz != cz) {
						if(!isChunkLoaded(world, cx, cz)) {
							fChunk = null;
							fCx = cx;
							fCz = cz;
							continue;
						}
						fChunk = world.getChunkFromChunkCoords(cx, cz);
						fCx = cx;
						fCz = cz;
					}
					if(fChunk == null) continue;
					if(fChunk.getBlock(x & 15, 5, z & 15) == fissure) {
						double dx = (x + 0.5D) - player.posX;
						double dy = 5.5D - player.posY;
						double dz = (z + 0.5D) - player.posZ;
						addClusteredPing(pings, new ThermalPing(x, 5, z, dx * dx + dy * dy + dz * dz, 5, fissureKey));
					}
				}
			}
		}

		sendLine(player, EnumChatFormatting.GOLD, "item.corebound_thermal_scanner.report.scan_header");
		if(CoreboundMode.isCoreboundWorld(world)) {
			int outdoorC = Math.round(CoreboundThermalEngine.computeLocalOutdoorTempC(world, px, py, pz));
			sendLine(player, outdoorC >= 125 ? EnumChatFormatting.RED : EnumChatFormatting.YELLOW,
					"item.corebound_thermal_scanner.report.ambient", Integer.valueOf(outdoorC));
			float anom = CoreboundEnvironmentManager.computeHorizontalThermalAnomalyC(px, py, pz);
			if(anom >= 4.0F) {
				sendLine(player, EnumChatFormatting.GOLD, "item.corebound_thermal_scanner.report.zone_hot",
						Integer.valueOf(Math.round(anom)));
			} else if(anom <= -4.0F) {
				sendLine(player, EnumChatFormatting.AQUA, "item.corebound_thermal_scanner.report.zone_cold",
						Integer.valueOf(Math.round(-anom)));
			}
		}

		if(pings.isEmpty()) {
			sendLine(player, EnumChatFormatting.GRAY, "item.corebound_thermal_scanner.report.no_anomalies");
			return;
		}

		Collections.sort(pings, new Comparator<ThermalPing>() {
			@Override
			public int compare(ThermalPing a, ThermalPing b) {
				if(a.priority != b.priority) return Integer.compare(b.priority, a.priority);
				return Double.compare(a.distSq, b.distSq);
			}
		});

		int show = Math.min(3, pings.size());
		for(int i = 0; i < show; i++) {
			ThermalPing p = pings.get(i);
			double dist = Math.sqrt(p.distSq);
			String dirKey = computeDirectionKey(p.x - px, p.z - pz);
			int dy = p.y - py;
			String vertKey = dy >= 4 ? "item.corebound_thermal_scanner.vert.up"
					: (dy <= -4 ? "item.corebound_thermal_scanner.vert.down" : "item.corebound_thermal_scanner.vert.level");

			ChatComponentText row = new ChatComponentText("  - ");
			row.getChatStyle().setColor(EnumChatFormatting.DARK_GRAY);
			ChatComponentTranslation name = new ChatComponentTranslation(p.labelKey);
			name.getChatStyle().setColor(p.priority >= 3 ? EnumChatFormatting.RED : EnumChatFormatting.GOLD);
			ChatComponentTranslation dirComp = new ChatComponentTranslation(dirKey);
			dirComp.getChatStyle().setColor(EnumChatFormatting.AQUA);
			ChatComponentTranslation vertComp = new ChatComponentTranslation(vertKey);
			vertComp.getChatStyle().setColor(EnumChatFormatting.GRAY);
			ChatComponentText tail = new ChatComponentText(String.format(Locale.US,
					" %.0fm (%d, %d, %d)", Double.valueOf(dist),
					Integer.valueOf(p.x), Integer.valueOf(p.y), Integer.valueOf(p.z)));
			tail.getChatStyle().setColor(EnumChatFormatting.YELLOW);
			row.appendSibling(name).appendSibling(new ChatComponentText(" ["))
					.appendSibling(dirComp).appendSibling(new ChatComponentText(" / "))
					.appendSibling(vertComp).appendSibling(new ChatComponentText("]"))
					.appendSibling(tail);
			player.addChatComponentMessage(row);
		}

		// 向最强热源发射一束瞬时红外示踪粒子（零实体开销）
		if(world instanceof WorldServer) {
			ThermalPing top = pings.get(0);
			WorldServer ws = (WorldServer) world;
			double sx = player.posX;
			double sy = player.posY + player.getEyeHeight() - 0.15D;
			double sz = player.posZ;
			double vx = (top.x + 0.5D) - sx;
			double vy = (top.y + 0.5D) - sy;
			double vz = (top.z + 0.5D) - sz;
			double len = Math.sqrt(vx * vx + vy * vy + vz * vz);
			if(len > 1.0D) {
				vx /= len; vy /= len; vz /= len;
				for(int step = 2; step <= 7; step++) {
					ws.func_147487_a("flame",
							sx + vx * step, sy + vy * step, sz + vz * step,
							1, 0.03D, 0.03D, 0.03D, 0.005D);
				}
			}
		}
	}

	/** 聚类合并 8 格内同类热异常，避免同一片岩浆湖刷出 50 条重复结果。 */
	private static void addClusteredPing(List<ThermalPing> pings, ThermalPing cand) {
		for(int i = 0; i < pings.size(); i++) {
			ThermalPing ex = pings.get(i);
			if(!ex.labelKey.equals(cand.labelKey)) continue;
			int dx = ex.x - cand.x, dy = ex.y - cand.y, dz = ex.z - cand.z;
			if(dx * dx + dy * dy + dz * dz <= 64) {
				if(cand.distSq < ex.distSq) {
					pings.set(i, cand);
				}
				return;
			}
		}
		if(pings.size() < 24) {
			pings.add(cand);
		}
	}

	private static String computeDirectionKey(int dx, int dz) {
		if(dx * dx + dz * dz <= 4) return "item.corebound_thermal_scanner.dir.here";
		double angle = Math.toDegrees(Math.atan2(dz, dx)); // 0=East(+X), 90=South(+Z), -90=North(-Z), +-180=West(-X)
		if(angle >= -22.5D && angle < 22.5D) return "item.corebound_thermal_scanner.dir.e";
		if(angle >= 22.5D && angle < 67.5D) return "item.corebound_thermal_scanner.dir.se";
		if(angle >= 67.5D && angle < 112.5D) return "item.corebound_thermal_scanner.dir.s";
		if(angle >= 112.5D && angle < 157.5D) return "item.corebound_thermal_scanner.dir.sw";
		if(angle >= -67.5D && angle < -22.5D) return "item.corebound_thermal_scanner.dir.ne";
		if(angle >= -112.5D && angle < -67.5D) return "item.corebound_thermal_scanner.dir.n";
		if(angle >= -157.5D && angle < -112.5D) return "item.corebound_thermal_scanner.dir.nw";
		return "item.corebound_thermal_scanner.dir.w";
	}

	private static boolean isChunkLoaded(World world, int cx, int cz) {
		if(world instanceof WorldServer) {
			return ((WorldServer) world).theChunkProviderServer.chunkExists(cx, cz);
		}
		return world.blockExists(cx << 4, 64, cz << 4);
	}

	private static void sendLine(EntityPlayer player, EnumChatFormatting color, String key, Object... args) {
		ChatComponentTranslation msg = new ChatComponentTranslation(key, args);
		msg.getChatStyle().setColor(color);
		player.addChatComponentMessage(msg);
	}

	@Override
	@SideOnly(Side.CLIENT)
	@SuppressWarnings({ "rawtypes", "unchecked" })
	public void addInformation(ItemStack stack, EntityPlayer player, List list, boolean ext) {
		list.add(EnumChatFormatting.GRAY + StatCollector.translateToLocal("item.corebound_thermal_scanner.desc1"));
		list.add(EnumChatFormatting.DARK_GRAY + StatCollector.translateToLocal("item.corebound_thermal_scanner.desc2"));
	}
}
