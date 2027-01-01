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
import com.makentmgreatagain.tileentity.TileEntityGasCollectionTower;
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
 * 气体收集塔（2×6×2 多方块）：
 * 支持全星球高通量大气直采与湿法化学/深冷吸收（落日七号地心岩气脱硫、欧罗巴 Eeloo 大气酸洗/萃氧、地球/航天版行星大气吸收）。
 */
public class BlockGasCollectionTower extends BlockDummyable implements ILookOverlay, ITooltipProvider {

	public BlockGasCollectionTower() {
		super(Material.iron);
	}

	@Override
	public TileEntity createNewTileEntity(World world, int meta) {
		if(meta >= 12) return new TileEntityGasCollectionTower();
		if(meta >= 6) return new TileEntityProxyCombo().power().fluid().inventory();
		return null;
	}

	/** 2×6×2 足迹（高度 6 格：up=5, down=0，水平 2×2 与铁炉同口径）。 */
	@Override
	public int[] getDimensions() {
		return new int[] { 5, 0, 1, 0, 1, 0 };
	}

	@Override
	public int getOffset() {
		return 0;
	}

	/** 放置预览与接口定义：后置双流体口（Rear_connectors）+ 左后侧电源口（Power_port）。 */
	@Override
	public int[][] getAllPorts(ForgeDirection dir) {
		return rotatePorts(new int[][] {
			{ 0, 0, -1, ForgeDirection.NORTH.ordinal() },
			{ 1, 0, -1, ForgeDirection.NORTH.ordinal() },
			{ 1, 0, -1, ForgeDirection.EAST.ordinal() }
		}, dir);
	}

	@Override
	public void fillSpace(World world, int x, int y, int z, ForgeDirection dir, int o) {
		super.fillSpace(world, x, y, z, dir, o);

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
		if(!(te instanceof TileEntityGasCollectionTower)) return false;

		TileEntityGasCollectionTower tower = (TileEntityGasCollectionTower) te;

		if(player.isSneaking() && holdingId) {
			FluidType type = ((IItemFluidIdentifier) player.getHeldItem().getItem())
					.getType(world, pos[0], pos[1], pos[2], player.getHeldItem());
			int changed = tower.applyFluidIdentifier(type);
			if(changed == 1 && type != null) {
				net.minecraft.util.ChatComponentTranslation msg =
						new net.minecraft.util.ChatComponentTranslation("info.gas_tower.solvent_set");
				msg.getChatStyle().setColor(EnumChatFormatting.AQUA);
				msg.appendText(" ");
				msg.appendSibling(new net.minecraft.util.ChatComponentTranslation(type.getUnlocalizedName()));
				player.addChatComponentMessage(msg);
			}
			return true;
		}

		FMLNetworkHandler.openGui(player, MakeNTMGreatAgain.instance,
				MakeNTMGreatAgain.GUI_GAS_COLLECTION_TOWER, world, pos[0], pos[1], pos[2]);
		return true;
	}

	@Override
	@SideOnly(Side.CLIENT)
	public void printHook(Pre event, World world, int x, int y, int z) {
		int[] pos = this.findCore(world, x, y, z);
		if(pos == null) return;
		TileEntity te = world.getTileEntity(pos[0], pos[1], pos[2]);
		if(!(te instanceof TileEntityGasCollectionTower)) return;

		TileEntityGasCollectionTower tower = (TileEntityGasCollectionTower) te;
		List<String> text = new ArrayList<String>();
		text.add(EnumChatFormatting.YELLOW + String.format(Locale.US, "%,d / %,d HE",
				tower.power, TileEntityGasCollectionTower.MAX_POWER));
		if(tower.isOn) {
			String mKey = (tower.activeMode == TileEntityGasCollectionTower.MODE_DRY_ABSORB)
					? "info.gas_tower.mode_dry" : "info.gas_tower.mode_wet";
			text.add(EnumChatFormatting.GREEN + I18nUtil.resolveKey(mKey));
		} else {
			EnumChatFormatting color = (tower.blockedReason == TileEntityGasCollectionTower.BLOCKED_MIXED
					|| tower.blockedReason == TileEntityGasCollectionTower.BLOCKED_INDOOR)
					? EnumChatFormatting.RED : EnumChatFormatting.GRAY;
			text.add(color + I18nUtil.resolveKey(resolveBlockedKey(tower.blockedReason)));
		}
		text.add(EnumChatFormatting.RED + "→ " + fluidInfo(tower.tanks[0]));
		text.add(EnumChatFormatting.AQUA + "← " + fluidInfo(tower.tanks[1]));
		ILookOverlay.printGeneric(event, I18nUtil.resolveKey(getUnlocalizedName() + ".name"), 0x88ffcc, 0x103028, text);
	}

	public static String resolveBlockedKey(byte reason) {
		switch(reason) {
		case TileEntityGasCollectionTower.BLOCKED_NO_POWER:     return "info.gas_tower.blocked_power";
		case TileEntityGasCollectionTower.BLOCKED_NO_GAS:       return "info.gas_tower.blocked_no_gas";
		case TileEntityGasCollectionTower.BLOCKED_OUT_FULL:     return "info.gas_tower.blocked_full";
		case TileEntityGasCollectionTower.BLOCKED_INDOOR:       return "info.gas_tower.blocked_indoor";
		case TileEntityGasCollectionTower.BLOCKED_NO_INPUT:     return "info.gas_tower.blocked_no_input";
		case TileEntityGasCollectionTower.BLOCKED_REDSTONE:     return "info.gas_tower.blocked_redstone";
		case TileEntityGasCollectionTower.BLOCKED_MIXED:        return "info.gas_tower.blocked_mixed";
		default:                                                return "info.gas_tower.standby";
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
		return AddonRedstoneHelper.readDummyableComparator(world, x, y, z, TileEntityGasCollectionTower.class,
				new AddonRedstoneHelper.ComparatorReader() {
					@Override
					public int read(TileEntity core) {
						return ((TileEntityGasCollectionTower) core).getComparatorValue();
					}
				});
	}
}
