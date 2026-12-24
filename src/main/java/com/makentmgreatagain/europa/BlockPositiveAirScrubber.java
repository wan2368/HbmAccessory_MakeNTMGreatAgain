package com.makentmgreatagain.europa;

import java.util.ArrayList;
import java.util.List;

import com.hbm.blocks.BlockDummyable;
import com.hbm.blocks.ILookOverlay;
import com.hbm.blocks.ITooltipProvider;
import com.hbm.tileentity.TileEntityProxyCombo;
import com.hbm.util.BobMathUtil;
import com.makentmgreatagain.MakeNTMGreatAgain;
import com.makentmgreatagain.ModCreativeTabs;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import net.minecraft.block.Block;
import net.minecraft.block.material.Material;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemStack;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.ChatComponentTranslation;
import net.minecraft.util.EnumChatFormatting;
import net.minecraft.util.StatCollector;
import net.minecraft.world.World;
import net.minecraftforge.client.event.RenderGameOverlayEvent;
import net.minecraftforge.common.util.ForgeDirection;

/**
 * 「正压空气洗涤机」(2×3×2 纯电多方块)：
 * <ul>
 *   <li>纯电 50 HE/t 运行，仅用于将密闭舱室内的 {@code Eeloo大气} 洗去 90% 毒气、留下最多 10% 氧气（~10 kPa）；</li>
 *   <li>无流体输入接口；潜行右键可预览范围并立即触发一次气密复检。</li>
 * </ul>
 */
public class BlockPositiveAirScrubber extends BlockDummyable implements ILookOverlay, ITooltipProvider {

	public BlockPositiveAirScrubber() {
		super(Material.iron);
		setBlockName("positive_air_scrubber");
		setBlockTextureName("minecraft:iron_block");
		setHardness(5.0F);
		setResistance(20.0F);
		setCreativeTab(ModCreativeTabs.TAB_MACHINES);
		setHarvestLevel("pickaxe", 1);
	}

	@Override
	public void breakBlock(World world, int x, int y, int z, Block block, int meta) {
		if(world != null && !world.isRemote && meta >= 12) {
			TileEntity te = world.getTileEntity(x, y, z);
			if(te instanceof TileEntityPositiveAirScrubber) {
				((TileEntityPositiveAirScrubber) te).preserveSealedRoomOnBreak();
			}
		}
		super.breakBlock(world, x, y, z, block, meta);
	}

	@Override
	public TileEntity createNewTileEntity(World world, int meta) {
		if(meta >= 12) return new TileEntityPositiveAirScrubber();
		if(meta >= 6) return new TileEntityProxyCombo().power();
		return null;
	}

	public static final int[] DIMENSIONS = new int[] { 2, 0, 1, 0, 1, 0 };

	@Override
	public int[] getDimensions() {
		return DIMENSIONS;
	}

	@Override
	public int getOffset() {
		return 0;
	}

	@Override
	protected void fillSpace(World world, int x, int y, int z, ForgeDirection dir, int o) {
		super.fillSpace(world, x, y, z, dir, o);
		x -= dir.offsetX * o;
		z -= dir.offsetZ * o;
		ForgeDirection rot = dir.getRotation(ForgeDirection.UP);
		makeExtra(world, x - dir.offsetX + rot.offsetX, y, z - dir.offsetZ + rot.offsetZ);
		makeExtra(world, x, y, z - dir.offsetZ + rot.offsetZ);
		makeExtra(world, x - dir.offsetX + rot.offsetX, y, z);
	}

	/** 供世界生成直接按指定核心与朝向完整放置 2×3×2 正压空气洗涤机。 */
	public void placeInWorld(World world, int coreX, int coreY, int coreZ, ForgeDirection dir) {
		BlockDummyable.safeRem = true;
		world.setBlock(coreX, coreY, coreZ, this, dir.ordinal() + BlockDummyable.offset, 3);
		fillSpace(world, coreX, coreY, coreZ, dir, 0);
		BlockDummyable.safeRem = false;
	}

	/** 触发洗涤机范围 10 秒标红预览（客户端）与气密立即复检（服务端）。 */
	public void triggerRangePreviewAndRecheck(World world, int x, int y, int z) {
		int[] pos = findCore(world, x, y, z);
		if(pos == null) return;
		if(world.isRemote) {
			if(world.provider == null) return;
			int meta = world.getBlockMetadata(pos[0], pos[1], pos[2]);
			int dirOrd = Math.max(2, meta - BlockDummyable.offset);
			MakeNTMGreatAgain.proxy.highlightAirScrubberRange(
					world.provider.dimensionId, pos[0], pos[1], pos[2], dirOrd, 10000L);
		} else {
			TileEntity te = world.getTileEntity(pos[0], pos[1], pos[2]);
			if(te instanceof TileEntityPositiveAirScrubber) {
				((TileEntityPositiveAirScrubber) te).recheckSeal();
			}
		}
	}

	@Override
	public boolean onBlockActivated(World world, int x, int y, int z, EntityPlayer player, int side, float hitX, float hitY, float hitZ) {
		if(player != null && player.isSneaking()) {
			triggerRangePreviewAndRecheck(world, x, y, z);
			return true;
		}
		if(world.isRemote) return true;
		int[] pos = findCore(world, x, y, z);
		if(pos == null) return false;
		TileEntity te = world.getTileEntity(pos[0], pos[1], pos[2]);
		if(!(te instanceof TileEntityPositiveAirScrubber)) return false;
		TileEntityPositiveAirScrubber scrubber = (TileEntityPositiveAirScrubber) te;

		// 普通右键立即重检气密状态；超限弹分舱提示，漏气则标红高亮缺口方块 7 秒并提示坐标
		if(scrubber.triggerLeakHighlightOnClick()) {
			if(scrubber.sealFailReason == EuropaCleanRoomManager.SealResult.FAIL_OVERSIZED) {
				ChatComponentTranslation msg = new ChatComponentTranslation("mnga.europa.scrubber.chat.oversized");
				msg.getChatStyle().setColor(EnumChatFormatting.RED);
				player.addChatComponentMessage(msg);
			} else {
				ChatComponentTranslation msg = new ChatComponentTranslation(
						"mnga.europa.scrubber.hud.leak",
						Integer.valueOf(scrubber.leakX),
						Integer.valueOf(scrubber.leakY),
						Integer.valueOf(scrubber.leakZ));
				msg.getChatStyle().setColor(EnumChatFormatting.RED);
				player.addChatComponentMessage(msg);
			}
		}
		return true;
	}

	@Override
	@SideOnly(Side.CLIENT)
	public void printHook(RenderGameOverlayEvent.Pre event, World world, int x, int y, int z) {
		int[] pos = findCore(world, x, y, z);
		if(pos == null) return;
		TileEntity te = world.getTileEntity(pos[0], pos[1], pos[2]);
		if(!(te instanceof TileEntityPositiveAirScrubber)) return;
		TileEntityPositiveAirScrubber s = (TileEntityPositiveAirScrubber) te;

		List<String> text = new ArrayList<String>();
		boolean hasPower = s.power >= TileEntityPositiveAirScrubber.POWER_PER_TICK;
		text.add((hasPower ? EnumChatFormatting.GREEN : EnumChatFormatting.RED)
				+ StatCollector.translateToLocalFormatted("mnga.europa.scrubber.hud.power",
						BobMathUtil.getShortNumber(s.power), BobMathUtil.getShortNumber(s.getMaxPower())));

		int purity = Math.max(0, Math.min(100, Math.round((1.0F - s.syncedRawPressureFrac) * 100.0F)));
		if(s.roomStatus == EuropaRoomAtmosphere.STATUS_OVERSIZED
				|| (!s.isSealed && s.sealFailReason == EuropaCleanRoomManager.SealResult.FAIL_OVERSIZED)) {
			text.add(EnumChatFormatting.RED + StatCollector.translateToLocal("mnga.europa.scrubber.hud.oversized"));
			text.add(EnumChatFormatting.GOLD + StatCollector.translateToLocal("mnga.europa.scrubber.hud.oversized_hint"));
		} else if(s.roomStatus == EuropaRoomAtmosphere.STATUS_DEPRESSURIZING) {
			text.add(EnumChatFormatting.GOLD + StatCollector.translateToLocalFormatted(
					"mnga.europa.scrubber.hud.depressurizing", s.leakX, s.leakY, s.leakZ));
		} else if(s.isRunning) {
			if(purity < 100) {
				text.add(EnumChatFormatting.AQUA + StatCollector.translateToLocalFormatted(
						"mnga.europa.scrubber.hud.purging", purity, s.sealedVolume));
			} else {
				text.add(EnumChatFormatting.AQUA + StatCollector.translateToLocalFormatted(
						"mnga.europa.scrubber.hud.sealed", s.sealedVolume));
			}
		} else if(!s.isSealed) {
			text.add(EnumChatFormatting.RED + StatCollector.translateToLocalFormatted(
					"mnga.europa.scrubber.hud.leak", s.leakX, s.leakY, s.leakZ));
		} else {
			text.add(EnumChatFormatting.YELLOW + StatCollector.translateToLocal("mnga.europa.scrubber.hud.no_power"));
		}

		// 仅展示当前舱室内的欧罗巴大气与氧气气压及分压，不显示任何其他气体或其气压
		if(s.isSealed || s.roomStatus == EuropaRoomAtmosphere.STATUS_DEPRESSURIZING) {
			float rawKpa = Math.max(0.0F, EuropaRoomAtmosphere.STD_ATM_KPA * s.syncedRawPressureFrac);
			float o2Kpa = Math.max(0.0F, s.syncedO2Kpa);
			float trackedKpa = rawKpa + o2Kpa;
			String kpaStr = String.format(java.util.Locale.US, "%.1f", Float.valueOf(trackedKpa));
			String atmStr = String.format(java.util.Locale.US, "%.2f", Float.valueOf(trackedKpa / 101.325F));
			EnumChatFormatting pColor = (trackedKpa > 125.0F) ? EnumChatFormatting.GOLD
					: (trackedKpa < 15.0F ? EnumChatFormatting.RED
					: (trackedKpa < 95.0F ? EnumChatFormatting.YELLOW : EnumChatFormatting.AQUA));
			text.add(pColor + StatCollector.translateToLocalFormatted(
					"mnga.europa.scrubber.hud.pressure", kpaStr, atmStr));

			int rawPct = trackedKpa > 0.001F ? Math.round((rawKpa / trackedKpa) * 100.0F) : 0;
			int o2Pct = trackedKpa > 0.001F ? Math.round((o2Kpa / trackedKpa) * 100.0F) : 0;
			String rawKpaStr = String.format(java.util.Locale.US, "%.1f", Float.valueOf(rawKpa));
			String o2KpaStr = String.format(java.util.Locale.US, "%.1f", Float.valueOf(o2Kpa));
			EnumChatFormatting o2Color = (o2Kpa < EuropaRoomAtmosphere.O2_SUFFOCATE_KPA) ? EnumChatFormatting.DARK_RED
					: (o2Kpa < EuropaRoomAtmosphere.O2_SEVERE_LOW_KPA ? EnumChatFormatting.RED
					: (o2Kpa < EuropaRoomAtmosphere.O2_MILD_LOW_KPA ? EnumChatFormatting.YELLOW
					: (o2Kpa > EuropaRoomAtmosphere.O2_HYPEROXIA_SEVERE_KPA ? EnumChatFormatting.RED
					: (o2Kpa > EuropaRoomAtmosphere.O2_HYPEROXIA_MILD_KPA ? EnumChatFormatting.GOLD : EnumChatFormatting.AQUA))));

			text.add(EnumChatFormatting.GREEN + StatCollector.translateToLocal("mnga.europa.fluid.eeloo_raw")
					+ ": " + rawPct + "% (" + rawKpaStr + " kPa)");
			text.add(o2Color + StatCollector.translateToLocal("mnga.europa.fluid.oxygen")
					+ ": " + o2Pct + "% (" + o2KpaStr + " kPa)");

			if(o2Kpa > EuropaRoomAtmosphere.O2_HYPEROXIA_SEVERE_KPA) {
				text.add(EnumChatFormatting.RED + StatCollector.translateToLocal("mnga.europa.hud.warn_hyperoxia_severe"));
			} else if(o2Kpa > EuropaRoomAtmosphere.O2_HYPEROXIA_MILD_KPA) {
				text.add(EnumChatFormatting.GOLD + StatCollector.translateToLocal("mnga.europa.hud.warn_hyperoxia"));
			} else if(o2Kpa < EuropaRoomAtmosphere.O2_SUFFOCATE_KPA) {
				text.add(EnumChatFormatting.DARK_RED + StatCollector.translateToLocal("mnga.europa.hud.warn_suffocation"));
			} else if(o2Kpa < EuropaRoomAtmosphere.O2_SEVERE_LOW_KPA) {
				text.add(EnumChatFormatting.RED + StatCollector.translateToLocal("mnga.europa.hud.warn_hypoxia"));
			} else if(o2Kpa < EuropaRoomAtmosphere.O2_MILD_LOW_KPA) {
				text.add(EnumChatFormatting.YELLOW + StatCollector.translateToLocal("mnga.europa.hud.warn_low_o2"));
			}
		}

		ILookOverlay.printGeneric(event, StatCollector.translateToLocal(getUnlocalizedName() + ".name"),
				0x38D9D9, 0x0E3A3E, text);
	}

	@Override
	@SideOnly(Side.CLIENT)
	@SuppressWarnings({ "rawtypes", "unchecked" })
	public void addInformation(ItemStack stack, EntityPlayer player, List list, boolean ext) {
		list.add(EnumChatFormatting.AQUA + StatCollector.translateToLocal("tile.positive_air_scrubber.desc1"));
		list.add(EnumChatFormatting.GRAY + StatCollector.translateToLocal("tile.positive_air_scrubber.desc2"));
	}
}
