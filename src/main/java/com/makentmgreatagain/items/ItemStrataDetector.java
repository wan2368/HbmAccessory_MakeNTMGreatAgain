package com.makentmgreatagain.items;

import java.util.List;

import com.hbm.blocks.BlockEnums.EnumStoneType;
import com.hbm.main.MainRegistry;
import com.hbm.main.NTMSounds;
import com.hbm.packet.PacketDispatcher;
import com.hbm.packet.toclient.PlayerInformPacket;
import com.hbm.util.ChatBuilder;
import com.hbm.util.i18n.I18nUtil;
import com.makentmgreatagain.corebound.CoreboundBlocks;
import com.makentmgreatagain.corebound.CoreboundMode;
import com.makentmgreatagain.init.ModBlocks;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import net.minecraft.block.Block;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.EnumChatFormatting;
import net.minecraft.util.MathHelper;
import net.minecraft.world.World;
import net.minecraft.world.chunk.Chunk;
import net.minecraft.world.chunk.storage.ExtendedBlockStorage;

/**
 * 岩层探测仪：与 HBM 原版「石油探测仪」同系列的手持地质声呐设备。
 *
 * <ul>
 *   <li>单击右键：扫描正下方与周边（半径约 22 格）的地下特殊岩层，包含可燃冰矿层、石墨页岩、硫磺洞、石棉层、赤铁矿层、孔雀石层、铝土矿层与卤硝岩层；</li>
 *   <li>潜行右键：循环切换探测模式（「全部岩层」或单独锁定任意一种目标岩层），便于定向探矿而不受其他岩层干扰。</li>
 * </ul>
 */
public class ItemStrataDetector extends Item {

	private static final String TAG_MODE = "strataMode";
	private static final String TAG_COREBOUND_MODE = "coreboundStrataMode";

	/** 周边 3 圈共 24 根采样柱（由近及远，优先捕获最近方位）。 */
	private static final int[][] NEARBY_OFFSETS = new int[][] {
		{  6,  0 }, { -6,  0 }, {  0,  6 }, {  0, -6 },
		{  6,  6 }, { -6,  6 }, {  6, -6 }, { -6, -6 },
		{ 14,  0 }, { -14, 0 }, {  0, 14 }, {  0, -14 },
		{ 14, 14 }, { -14, 14 }, { 14, -14 }, { -14, -14 },
		{ 22,  0 }, { -22, 0 }, {  0, 22 }, {  0, -22 },
		{ 18, 18 }, { -18, 18 }, { 18, -18 }, { -18, -18 }
	};

	private enum StratumKind {
		GAS_HYDRATE("mnga.strata.gas_hydrate", EnumChatFormatting.AQUA),
		SCHIST("mnga.strata.schist", EnumChatFormatting.BLUE),
		SULFUR("mnga.strata.sulfur", EnumChatFormatting.YELLOW),
		ASBESTOS("mnga.strata.asbestos", EnumChatFormatting.WHITE),
		HEMATITE("mnga.strata.hematite", EnumChatFormatting.RED),
		MALACHITE("mnga.strata.malachite", EnumChatFormatting.GREEN),
		BAUXITE("mnga.strata.bauxite", EnumChatFormatting.GOLD),
		HALONITER("mnga.strata.haloniter", EnumChatFormatting.LIGHT_PURPLE);

		final String langKey;
		final EnumChatFormatting color;

		StratumKind(String langKey, EnumChatFormatting color) {
			this.langKey = langKey;
			this.color = color;
		}
	}

	/** 落日七号专属原生可开采岩层（严格仅在落日七号世界启用，绝不扫描任何人工/强化/合成方块）。 */
	private enum CoreboundStratumKind {
		SUBLIMATE("mnga.strata.cb_sublimate", EnumChatFormatting.RED),
		EVAPORITE("mnga.strata.cb_evaporite", EnumChatFormatting.WHITE),
		RINGWOODITE_CRYSTAL("mnga.strata.cb_ringwoodite_crystal", EnumChatFormatting.AQUA),
		GAS_CAVITY("mnga.strata.cb_gas_cavity", EnumChatFormatting.YELLOW),
		SUPERCRITICAL_VENT("mnga.strata.cb_supercritical_vent", EnumChatFormatting.GOLD),
		GRAPHITE_SHALE("mnga.strata.cb_graphite_shale", EnumChatFormatting.DARK_GRAY),
		HEAVY_METAL_VEIN("mnga.strata.cb_heavy_metal_vein", EnumChatFormatting.BLUE),
		PITCHBLENDE_VEIN("mnga.strata.cb_pitchblende_vein", EnumChatFormatting.GREEN),
		VOLCANIC_CRYSTAL("mnga.strata.cb_volcanic_crystal", EnumChatFormatting.DARK_RED),
		STRESS_OBSIDIAN("mnga.strata.cb_stress_obsidian", EnumChatFormatting.DARK_PURPLE);

		final String langKey;
		final EnumChatFormatting color;

		CoreboundStratumKind(String langKey, EnumChatFormatting color) {
			this.langKey = langKey;
			this.color = color;
		}
	}

	private static final StratumKind[] STRATA = StratumKind.values();
	private static final CoreboundStratumKind[] COREBOUND_STRATA = CoreboundStratumKind.values();

	public ItemStrataDetector() {
		this.setMaxStackSize(1);
	}

	public static int getMode(ItemStack stack) {
		if(stack == null || stack.stackTagCompound == null) return 0;
		int m = stack.stackTagCompound.getInteger(TAG_MODE);
		if(m < 0 || m > STRATA.length) return 0;
		return m;
	}

	public static void setMode(ItemStack stack, int mode) {
		if(stack == null) return;
		if(stack.stackTagCompound == null) {
			stack.stackTagCompound = new NBTTagCompound();
		}
		int clamped = (mode < 0 || mode > STRATA.length) ? 0 : mode;
		stack.stackTagCompound.setInteger(TAG_MODE, clamped);
	}

	public static int getCoreboundMode(ItemStack stack) {
		if(stack == null || stack.stackTagCompound == null) return 0;
		int m = stack.stackTagCompound.getInteger(TAG_COREBOUND_MODE);
		if(m < 0 || m > COREBOUND_STRATA.length) return 0;
		return m;
	}

	public static void setCoreboundMode(ItemStack stack, int mode) {
		if(stack == null) return;
		if(stack.stackTagCompound == null) {
			stack.stackTagCompound = new NBTTagCompound();
		}
		int clamped = (mode < 0 || mode > COREBOUND_STRATA.length) ? 0 : mode;
		stack.stackTagCompound.setInteger(TAG_COREBOUND_MODE, clamped);
	}

	@Override
	@SideOnly(Side.CLIENT)
	@SuppressWarnings({ "rawtypes", "unchecked" })
	public void addInformation(ItemStack stack, EntityPlayer player, List list, boolean bool) {
		list.add(I18nUtil.resolveKey(this.getUnlocalizedName() + ".desc1"));
		list.add(I18nUtil.resolveKey(this.getUnlocalizedName() + ".desc2"));

		String modeLabel = I18nUtil.resolveKey("mnga.strata.mode.label");
		if(player != null && CoreboundMode.isCoreboundWorld(player.worldObj)) {
			int mode = getCoreboundMode(stack);
			if(mode == 0) {
				list.add(EnumChatFormatting.GRAY + modeLabel + EnumChatFormatting.AQUA + I18nUtil.resolveKey("mnga.strata.all"));
			} else {
				CoreboundStratumKind kind = COREBOUND_STRATA[mode - 1];
				list.add(EnumChatFormatting.GRAY + modeLabel + kind.color + I18nUtil.resolveKey(kind.langKey));
			}
			return;
		}
		int mode = getMode(stack);
		if(mode == 0) {
			list.add(EnumChatFormatting.GRAY + modeLabel + EnumChatFormatting.AQUA + I18nUtil.resolveKey("mnga.strata.all"));
		} else {
			StratumKind kind = STRATA[mode - 1];
			list.add(EnumChatFormatting.GRAY + modeLabel + kind.color + I18nUtil.resolveKey(kind.langKey));
		}
	}

	@Override
	public ItemStack onItemRightClick(ItemStack stack, World world, EntityPlayer player) {
		boolean inCorebound = CoreboundMode.isCoreboundWorld(world);

		// 潜行 + 右键：循环切换探测目标模式（落日七号与普通世界各自独立，绝不串目标）
		if(player.isSneaking()) {
			if(inCorebound) {
				int nextMode = (getCoreboundMode(stack) + 1) % (COREBOUND_STRATA.length + 1);
				if(!world.isRemote) {
					setCoreboundMode(stack, nextMode);
					if(player instanceof EntityPlayerMP) {
						ChatBuilder chat = ChatBuilder.start("")
								.nextTranslation("mnga.strata.mode.switched").color(EnumChatFormatting.GRAY);
						if(nextMode == 0) {
							chat.nextTranslation("mnga.strata.all").color(EnumChatFormatting.AQUA);
						} else {
							CoreboundStratumKind kind = COREBOUND_STRATA[nextMode - 1];
							chat.nextTranslation(kind.langKey).color(kind.color);
						}
						PacketDispatcher.wrapper.sendTo(
								new PlayerInformPacket(chat.flush(), MainRegistry.proxy.ID_DETONATOR, 3000),
								(EntityPlayerMP) player);
					}
				}
			} else {
				int nextMode = (getMode(stack) + 1) % (STRATA.length + 1);
				if(!world.isRemote) {
					setMode(stack, nextMode);
					if(player instanceof EntityPlayerMP) {
						ChatBuilder chat = ChatBuilder.start("")
								.nextTranslation("mnga.strata.mode.switched").color(EnumChatFormatting.GRAY);
						if(nextMode == 0) {
							chat.nextTranslation("mnga.strata.all").color(EnumChatFormatting.AQUA);
						} else {
							StratumKind kind = STRATA[nextMode - 1];
							chat.nextTranslation(kind.langKey).color(kind.color);
						}
						PacketDispatcher.wrapper.sendTo(
								new PlayerInformPacket(chat.flush(), MainRegistry.proxy.ID_DETONATOR, 3000),
								(EntityPlayerMP) player);
					}
				}
			}
			world.playSoundAtEntity(player, "random.orb", 0.25F, 1.25F);
			player.swingItem();
			return stack;
		}

		// 普通右键：执行地下岩层扫描
		if(!world.isRemote && player instanceof EntityPlayerMP) {
			int x = MathHelper.floor_double(player.posX);
			int y = MathHelper.floor_double(player.posY);
			int z = MathHelper.floor_double(player.posZ);

			int mode = inCorebound ? getCoreboundMode(stack) : getMode(stack);
			int count = inCorebound ? COREBOUND_STRATA.length : STRATA.length;
			int topY = inCorebound ? Math.min(249, y + (mode > 0 ? 48 : 32)) : Math.min(255, y + 15);
			int minY = inCorebound ? (mode > 0 ? 5 : Math.max(5, y - 48)) : 1;

			boolean[] directHit = new boolean[count];
			int[] directMinY = new int[count];
			int[] directMaxY = new int[count];
			boolean[] nearHit = new boolean[count];
			int[] nearDx = new int[count];
			int[] nearDz = new int[count];
			int[] nearMinY = new int[count];
			int[] nearMaxY = new int[count];
			for(int i = 0; i < count; i++) {
				directMinY[i] = Integer.MAX_VALUE;
				directMaxY[i] = Integer.MIN_VALUE;
				nearMinY[i] = Integer.MAX_VALUE;
				nearMaxY[i] = Integer.MIN_VALUE;
			}

			// 1. 扫描正下方/正上方立柱
			scanColumn(world, x, z, minY, topY, mode, inCorebound, directHit, directMinY, directMaxY, null, null, 0, 0);

			// 2. 扫描周边 3 圈 24 根立柱（按由近及远顺序）
			for(int k = 0; k < NEARBY_OFFSETS.length; k++) {
				int dx = NEARBY_OFFSETS[k][0];
				int dz = NEARBY_OFFSETS[k][1];
				scanColumn(world, x + dx, z + dz, minY, topY, mode, inCorebound, nearHit, nearMinY, nearMaxY, nearDx, nearDz, dx, dz);
			}

			ChatBuilder result = buildScanMessage(mode, inCorebound, directHit, directMinY, directMaxY,
					nearHit, nearDx, nearDz, nearMinY, nearMaxY);
			PacketDispatcher.wrapper.sendTo(
					new PlayerInformPacket(result.flush(), MainRegistry.proxy.ID_DETONATOR, 5000),
					(EntityPlayerMP) player);
		}

		world.playSoundAtEntity(player, NTMSounds.TECH_BLEEP, 1.0F, 0.85F);
		player.swingItem();
		return stack;
	}

	private static void scanColumn(World world, int wx, int wz, int minY, int topY, int mode, boolean inCorebound,
			boolean[] hitArr, int[] minYArr, int[] maxYArr,
			int[] firstDxArr, int[] firstDzArr, int dx, int dz) {
		int cx = wx >> 4;
		int cz = wz >> 4;
		if(!world.getChunkProvider().chunkExists(cx, cz)) return;
		Chunk chunk = world.getChunkFromChunkCoords(cx, cz);
		if(chunk == null) return;
		ExtendedBlockStorage[] storages = chunk.getBlockStorageArray();
		if(storages == null) return;

		int lx = wx & 15;
		int lz = wz & 15;
		int maxSec = Math.min(storages.length - 1, topY >> 4);
		int minSec = Math.max(0, minY >> 4);

		for(int sec = maxSec; sec >= minSec; sec--) {
			ExtendedBlockStorage ebs = storages[sec];
			if(ebs == null || ebs.isEmpty()) continue;
			int yTop = Math.min(topY, (sec << 4) + 15);
			int yBot = Math.max(minY, sec << 4);
			for(int y = yTop; y >= yBot; y--) {
				Block b = ebs.getBlockByExtId(lx, y & 15, lz);
				int idx = inCorebound ? classifyCoreboundBlock(b) : classifyBlock(b, chunk, lx, y, lz);
				if(idx < 0) continue;
				if(mode > 0 && idx != mode - 1) continue;

				if(!hitArr[idx]) {
					hitArr[idx] = true;
					if(firstDxArr != null) {
						firstDxArr[idx] = dx;
						firstDzArr[idx] = dz;
					}
				}
				if(y < minYArr[idx]) minYArr[idx] = y;
				if(y > maxYArr[idx]) maxYArr[idx] = y;
			}
		}
	}

	/** 识别落日七号原生可开采岩层（严禁扫描任何人工合成/装饰/强化块与普通母岩）。 */
	private static int classifyCoreboundBlock(Block b) {
		if(b == null) return -1;
		if(b == CoreboundBlocks.sublimate_rock) return CoreboundStratumKind.SUBLIMATE.ordinal();
		if(b == CoreboundBlocks.evaporite_rock) return CoreboundStratumKind.EVAPORITE.ordinal();
		if(b == CoreboundBlocks.ringwoodite_crystal) return CoreboundStratumKind.RINGWOODITE_CRYSTAL.ordinal();
		if(b == CoreboundBlocks.gas_cavity_rock) return CoreboundStratumKind.GAS_CAVITY.ordinal();
		if(b == CoreboundBlocks.supercritical_vent) return CoreboundStratumKind.SUPERCRITICAL_VENT.ordinal();
		if(b == CoreboundBlocks.graphite_shale) return CoreboundStratumKind.GRAPHITE_SHALE.ordinal();
		if(b == CoreboundBlocks.heavy_metal_vein) return CoreboundStratumKind.HEAVY_METAL_VEIN.ordinal();
		if(b == CoreboundBlocks.pitchblende_vein) return CoreboundStratumKind.PITCHBLENDE_VEIN.ordinal();
		if(b == CoreboundBlocks.volcanic_crystal_ore) return CoreboundStratumKind.VOLCANIC_CRYSTAL.ordinal();
		if(b == CoreboundBlocks.stress_obsidian) return CoreboundStratumKind.STRESS_OBSIDIAN.ordinal();
		return -1;
	}

	/** 识别方块属于哪种地下特殊岩层；不属于则返回 -1。 */
	private static int classifyBlock(Block b, Chunk chunk, int lx, int y, int lz) {
		if(b == null) return -1;
		if(b == ModBlocks.ore_gas_hydrate || b == ModBlocks.ore_gas_hydrate_eeloo) {
			return StratumKind.GAS_HYDRATE.ordinal();
		}
		if(b == com.hbm.blocks.ModBlocks.stone_gneiss) {
			return StratumKind.SCHIST.ordinal();
		}
		if(b == com.hbm.blocks.ModBlocks.stone_resource) {
			int meta = chunk.getBlockMetadata(lx, y, lz);
			if(meta == EnumStoneType.SULFUR.ordinal()) return StratumKind.SULFUR.ordinal();
			if(meta == EnumStoneType.ASBESTOS.ordinal()) return StratumKind.ASBESTOS.ordinal();
			if(meta == EnumStoneType.HEMATITE.ordinal()) return StratumKind.HEMATITE.ordinal();
			if(meta == EnumStoneType.MALACHITE.ordinal()) return StratumKind.MALACHITE.ordinal();
			if(meta == EnumStoneType.BAUXITE.ordinal()) return StratumKind.BAUXITE.ordinal();
			return -1;
		}
		if(ModBlocks.haloniter_rock != null && b == ModBlocks.haloniter_rock) {
			return StratumKind.HALONITER.ordinal();
		}
		return -1;
	}

	private static String stratumLangKey(int idx, boolean inCorebound) {
		return inCorebound ? COREBOUND_STRATA[idx].langKey : STRATA[idx].langKey;
	}

	private static EnumChatFormatting stratumColor(int idx, boolean inCorebound) {
		return inCorebound ? COREBOUND_STRATA[idx].color : STRATA[idx].color;
	}

	private static ChatBuilder buildScanMessage(int mode, boolean inCorebound,
			boolean[] directHit, int[] directMinY, int[] directMaxY,
			boolean[] nearHit, int[] nearDx, int[] nearDz, int[] nearMinY, int[] nearMaxY) {

		int total = inCorebound ? COREBOUND_STRATA.length : STRATA.length;

		// 单目标锁定模式（对标原版石油探测仪简洁体验）
		if(mode > 0) {
			int idx = mode - 1;
			String lKey = stratumLangKey(idx, inCorebound);
			EnumChatFormatting col = stratumColor(idx, inCorebound);
			if(directHit[idx]) {
				return ChatBuilder.start("")
						.nextTranslation("mnga.strata.msg.direct_prefix").color(EnumChatFormatting.DARK_GREEN)
						.nextTranslation(lKey).color(col)
						.next(" (" + formatYRange(directMinY[idx], directMaxY[idx]) + ")").color(EnumChatFormatting.GRAY);
			}
			if(nearHit[idx]) {
				return ChatBuilder.start("")
						.nextTranslation("mnga.strata.msg.near_prefix").color(EnumChatFormatting.GOLD)
						.nextTranslation(lKey).color(col)
						.next(" [").color(EnumChatFormatting.GRAY)
						.nextTranslation(directionLangKey(nearDx[idx], nearDz[idx])).color(EnumChatFormatting.YELLOW)
						.next(" · " + formatYRange(nearMinY[idx], nearMaxY[idx]) + "]").color(EnumChatFormatting.GRAY);
			}
			return ChatBuilder.start("")
					.nextTranslation("mnga.strata.msg.none_target").color(EnumChatFormatting.RED)
					.nextTranslation(lKey).color(EnumChatFormatting.RED);
		}

		// 全岩层扫描模式
		boolean anyDirect = false;
		boolean anyNearOnly = false;
		for(int i = 0; i < total; i++) {
			if(directHit[i]) anyDirect = true;
			else if(nearHit[i]) anyNearOnly = true;
		}

		if(!anyDirect && !anyNearOnly) {
			return ChatBuilder.start("")
					.nextTranslation("mnga.strata.msg.none_all").color(EnumChatFormatting.RED);
		}

		ChatBuilder chat = ChatBuilder.start("");
		if(anyDirect) {
			chat.nextTranslation("mnga.strata.msg.direct_short").color(EnumChatFormatting.DARK_GREEN);
			boolean first = true;
			for(int i = 0; i < total; i++) {
				if(!directHit[i]) continue;
				if(!first) chat.next(", ").color(EnumChatFormatting.GRAY);
				first = false;
				chat.nextTranslation(stratumLangKey(i, inCorebound)).color(stratumColor(i, inCorebound))
						.next("(" + formatYRange(directMinY[i], directMaxY[i]) + ")").color(EnumChatFormatting.GRAY);
			}
		}

		if(anyNearOnly) {
			if(anyDirect) {
				chat.next(" | ").color(EnumChatFormatting.DARK_GRAY);
			}
			chat.nextTranslation("mnga.strata.msg.near_short").color(EnumChatFormatting.GOLD);
			boolean first = true;
			for(int i = 0; i < total; i++) {
				if(directHit[i] || !nearHit[i]) continue;
				if(!first) chat.next(", ").color(EnumChatFormatting.GRAY);
				first = false;
				chat.nextTranslation(stratumLangKey(i, inCorebound)).color(stratumColor(i, inCorebound))
						.next("[").color(EnumChatFormatting.GRAY)
						.nextTranslation(directionLangKey(nearDx[i], nearDz[i])).color(EnumChatFormatting.YELLOW)
						.next("]").color(EnumChatFormatting.GRAY);
			}
		}

		return chat;
	}

	private static String formatYRange(int minY, int maxY) {
		if(minY == maxY) return "Y" + minY;
		return "Y" + minY + "~" + maxY;
	}

	private static String directionLangKey(int dx, int dz) {
		if(dx == 0 && dz < 0) return "mnga.strata.dir.n";
		if(dx > 0 && dz < 0) return "mnga.strata.dir.ne";
		if(dx > 0 && dz == 0) return "mnga.strata.dir.e";
		if(dx > 0 && dz > 0) return "mnga.strata.dir.se";
		if(dx == 0 && dz > 0) return "mnga.strata.dir.s";
		if(dx < 0 && dz > 0) return "mnga.strata.dir.sw";
		if(dx < 0 && dz == 0) return "mnga.strata.dir.w";
		return "mnga.strata.dir.nw";
	}
}
