package com.makentmgreatagain.blocks;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import com.hbm.blocks.BlockDummyable;
import com.hbm.blocks.ILookOverlay;
import com.hbm.blocks.ITooltipProvider;
import com.hbm.inventory.fluid.FluidType;
import com.hbm.inventory.fluid.Fluids;
import com.hbm.inventory.fluid.tank.FluidTank;
import com.hbm.items.machine.IItemFluidIdentifier;
import com.hbm.tileentity.TileEntityProxyCombo;
import com.hbm.util.i18n.I18nUtil;
import com.makentmgreatagain.MakeNTMGreatAgain;
import com.makentmgreatagain.tileentity.TileEntityGasHeatExchangeCooler;
import com.makentmgreatagain.util.AddonRedstoneHelper;

import cpw.mods.fml.common.network.internal.FMLNetworkHandler;
import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import net.minecraft.block.material.Material;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemStack;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.ChatComponentText;
import net.minecraft.util.EnumChatFormatting;
import net.minecraft.world.World;
import net.minecraftforge.client.event.RenderGameOverlayEvent.Pre;
import net.minecraftforge.common.util.ForgeDirection;

/**
 * 气体吸收冷却塔（2×2×2 多方块）：
 * 支持四档流体冷媒与三档固态冰/干冰应急制冷，适配落日七号密闭室叠加制冷与室外 8 格局地低温罩。
 */
public class BlockGasHeatExchangeCooler extends BlockDummyable implements ILookOverlay, ITooltipProvider {

	public BlockGasHeatExchangeCooler() {
		super(Material.iron);
	}

	@Override
	public TileEntity createNewTileEntity(World world, int meta) {
		if(meta >= 12) return new TileEntityGasHeatExchangeCooler();
		if(meta >= 6) return new TileEntityProxyCombo().power().fluid().inventory();
		return null;
	}

	/** 2×2×2 足迹（与原版铁炉 FurnaceIron 同口径）。 */
	@Override
	public int[] getDimensions() {
		return new int[] { 1, 0, 1, 0, 1, 0 };
	}

	@Override
	public int getOffset() {
		return 0;
	}

	/** 放置预览与接口定义：后置双流体口（Ports_rear）+ 右后侧电源口（Power_port）。 */
	@Override
	public int[][] getAllPorts(ForgeDirection dir) {
		return rotatePorts(new int[][] {
			{ 0, 0, -1, ForgeDirection.NORTH.ordinal() },
			{ 1, 0, -1, ForgeDirection.NORTH.ordinal() },
			{ 0, 0, -1, ForgeDirection.WEST.ordinal() }
		}, dir);
	}

	@Override
	public void fillSpace(World world, int x, int y, int z, ForgeDirection dir, int o) {
		super.fillSpace(world, x, y, z, dir, o);

		// 将底座其余三格全部标记为 extra，确保后置冷媒口与侧面电源口顺畅接管/接线
		ForgeDirection left = dir.getRotation(ForgeDirection.UP);
		ForgeDirection back = dir.getOpposite();
		this.makeExtra(world, x + back.offsetX, y, z + back.offsetZ);
		this.makeExtra(world, x + left.offsetX, y, z + left.offsetZ);
		this.makeExtra(world, x + back.offsetX + left.offsetX, y, z + back.offsetZ + left.offsetZ);
	}

	@Override
	public boolean onBlockActivated(World world, int x, int y, int z, EntityPlayer player, int side, float hitX, float hitY, float hitZ) {
		boolean holdingId = player.getHeldItem() != null
				&& player.getHeldItem().getItem() instanceof IItemFluidIdentifier;
		// 潜行且未手持流体识别码时放行原版放置逻辑（允许贴附接管/拉杆/线缆/漏斗）
		if(player.isSneaking() && !holdingId) return false;
		if(world.isRemote) return true;

		int[] pos = this.findCore(world, x, y, z);
		if(pos == null) return false;

		TileEntity te = world.getTileEntity(pos[0], pos[1], pos[2]);
		if(!(te instanceof TileEntityGasHeatExchangeCooler)) return false;

		TileEntityGasHeatExchangeCooler cooler = (TileEntityGasHeatExchangeCooler) te;

		if(player.isSneaking() && holdingId) {
			FluidType type = ((IItemFluidIdentifier) player.getHeldItem().getItem())
					.getType(world, pos[0], pos[1], pos[2], player.getHeldItem());
			if(cooler.setCoolantType(type) && type != null) {
				net.minecraft.util.ChatComponentTranslation msg =
						new net.minecraft.util.ChatComponentTranslation("info.gas_cooler.coolant_set");
				msg.getChatStyle().setColor(EnumChatFormatting.AQUA);
				msg.appendText(" ");
				msg.appendSibling(new net.minecraft.util.ChatComponentTranslation(type.getUnlocalizedName()));
				player.addChatComponentMessage(msg);
			}
			return true;
		}

		FMLNetworkHandler.openGui(player, MakeNTMGreatAgain.instance,
				MakeNTMGreatAgain.GUI_GAS_HEAT_EXCHANGE_COOLER, world, pos[0], pos[1], pos[2]);
		return true;
	}

	@Override
	@SideOnly(Side.CLIENT)
	public void printHook(Pre event, World world, int x, int y, int z) {
		int[] pos = this.findCore(world, x, y, z);
		if(pos == null) return;
		TileEntity te = world.getTileEntity(pos[0], pos[1], pos[2]);
		if(!(te instanceof TileEntityGasHeatExchangeCooler)) return;

		TileEntityGasHeatExchangeCooler cooler = (TileEntityGasHeatExchangeCooler) te;
		List<String> text = new ArrayList<String>();
		text.add(EnumChatFormatting.YELLOW + String.format(Locale.US, "%,d / %,d HE",
				cooler.power, TileEntityGasHeatExchangeCooler.MAX_POWER));
		text.add(EnumChatFormatting.GOLD + I18nUtil.resolveKey("info.gas_cooler.ambient_temp",
				Math.round(cooler.ambientTempC)));
		if(cooler.isOn) {
			String scope = I18nUtil.resolveKey(cooler.inSealedRoom
					? "info.gas_cooler.scope_room" : "info.gas_cooler.scope_outdoor");
			text.add(EnumChatFormatting.AQUA + I18nUtil.resolveKey("info.gas_cooler.cooling_active",
					Math.round(cooler.activeCoolingC), scope));
			text.add(EnumChatFormatting.DARK_AQUA + I18nUtil.resolveKey("info.gas_cooler.floor_temp",
					Math.round(cooler.floorTempC)));
		} else {
			text.add(formatBlockedLine(cooler));
		}
		text.add(EnumChatFormatting.RED + "→ " + fluidInfo(cooler.tanks[0]));
		if(cooler.tanks[1].getTankType() != Fluids.NONE || cooler.tanks[1].getFill() > 0) {
			text.add(EnumChatFormatting.GREEN + "← " + fluidInfo(cooler.tanks[1]));
		}
		ILookOverlay.printGeneric(event, I18nUtil.resolveKey(getUnlocalizedName() + ".name"), 0x55ddff, 0x0a2a38, text);
	}

	public static String formatBlockedLine(TileEntityGasHeatExchangeCooler cooler) {
		switch(cooler.blockedReason) {
		case TileEntityGasHeatExchangeCooler.BLOCKED_MIXED:
			return EnumChatFormatting.RED + I18nUtil.resolveKey("info.gas_cooler.blocked_mixed");
		case TileEntityGasHeatExchangeCooler.BLOCKED_TEMP_TOO_HIGH:
			return EnumChatFormatting.RED + I18nUtil.resolveKey("info.gas_cooler.blocked_temp_high",
					Math.round(cooler.maxTempC));
		case TileEntityGasHeatExchangeCooler.BLOCKED_TEMP_TOO_LOW:
			return EnumChatFormatting.GOLD + I18nUtil.resolveKey("info.gas_cooler.blocked_temp_low",
					Math.round(cooler.requiredTempC));
		case TileEntityGasHeatExchangeCooler.BLOCKED_NO_POWER:
			return EnumChatFormatting.RED + I18nUtil.resolveKey("info.gas_cooler.blocked_power");
		case TileEntityGasHeatExchangeCooler.BLOCKED_OUT_FULL:
			return EnumChatFormatting.GOLD + I18nUtil.resolveKey("info.gas_cooler.blocked_full");
		case TileEntityGasHeatExchangeCooler.BLOCKED_REDSTONE:
			return EnumChatFormatting.GRAY + I18nUtil.resolveKey("info.gas_cooler.blocked_redstone");
		default:
			return EnumChatFormatting.GRAY + I18nUtil.resolveKey("info.gas_cooler.standby");
		}
	}

	private static String fluidInfo(FluidTank tank) {
		FluidType t = tank.getTankType();
		String name = (t == null || t == Fluids.NONE) ? "-" : I18nUtil.resolveKey(t.getUnlocalizedName());
		return String.format(Locale.US, "%s %,d/%,d mB", name, tank.getFill(), tank.getMaxFill());
	}

	@Override
	public void addInformation(ItemStack stack, EntityPlayer player, List list, boolean ext) {
		this.addStandardInfo(stack, player, list, ext);
	}

	@Override
	public boolean hasComparatorInputOverride() {
		return true;
	}

	@Override
	public int getComparatorInputOverride(World world, int x, int y, int z, int side) {
		return AddonRedstoneHelper.readDummyableComparator(world, x, y, z, TileEntityGasHeatExchangeCooler.class,
				new AddonRedstoneHelper.ComparatorReader() {
					@Override
					public int read(TileEntity core) {
						return ((TileEntityGasHeatExchangeCooler) core).getComparatorValue();
					}
				});
	}
}
