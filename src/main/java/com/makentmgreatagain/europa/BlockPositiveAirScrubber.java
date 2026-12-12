package com.makentmgreatagain.europa;

import java.util.ArrayList;
import java.util.List;

import com.hbm.blocks.BlockDummyable;
import com.hbm.blocks.ILookOverlay;
import com.hbm.blocks.ITooltipProvider;
import com.hbm.inventory.fluid.FluidType;
import com.hbm.inventory.fluid.Fluids;
import com.hbm.items.machine.IItemFluidIdentifier;
import com.hbm.tileentity.TileEntityProxyCombo;
import com.hbm.util.BobMathUtil;
import com.makentmgreatagain.ModCreativeTabs;
import com.makentmgreatagain.init.ModItems;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import net.minecraft.block.Block;
import net.minecraft.block.material.Material;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.ChatComponentTranslation;
import net.minecraft.util.EnumChatFormatting;
import net.minecraft.util.StatCollector;
import net.minecraft.world.World;
import net.minecraftforge.client.event.RenderGameOverlayEvent;
import net.minecraftforge.common.util.ForgeDirection;

/**
 * 「正压空气洗涤机」(2×3×2 多方块，参考航天版大气排放器模型与端口架构)：
 * <ul>
 *   <li>为严格气密的舱室建立正压洁净空气场，阻断欧罗巴室外强酸雾入侵；</li>
 *   <li>支持通入淡水 (WATER) 或氧气 (OXYGEN) 降低耗电（可用水桶/洁净淡水铅陶罐直接灌液，或流体识别器切液）；</li>
 *   <li>潜行空手右键可立即手动触发一次气密复检。</li>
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
		if(meta >= 6) return new TileEntityProxyCombo().power().fluid();
		return null;
	}

	@Override
	public int[] getDimensions() {
		return new int[] { 2, 0, 1, 0, 1, 0 };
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

	@Override
	public boolean onBlockActivated(World world, int x, int y, int z, EntityPlayer player, int side, float hitX, float hitY, float hitZ) {
		if(world.isRemote) return true;
		int[] pos = findCore(world, x, y, z);
		if(pos == null) return false;
		TileEntity te = world.getTileEntity(pos[0], pos[1], pos[2]);
		if(!(te instanceof TileEntityPositiveAirScrubber)) return false;
		TileEntityPositiveAirScrubber scrubber = (TileEntityPositiveAirScrubber) te;

		ItemStack held = player.getCurrentEquippedItem();

		// 1) 流体识别器切换洗涤介质（仅允许 WATER / OXYGEN）
		if(held != null && held.getItem() instanceof IItemFluidIdentifier) {
			FluidType type = ((IItemFluidIdentifier) held.getItem()).getType(world, pos[0], pos[1], pos[2], held);
			if(TileEntityPositiveAirScrubber.isAcceptedWashFluid(type)) {
				scrubber.tank.setTankType(type);
				scrubber.markDirty();
				ChatComponentTranslation msg = new ChatComponentTranslation("mnga.europa.scrubber.fluid_set",
						new ChatComponentTranslation(type.getConditionalName()));
				msg.getChatStyle().setColor(EnumChatFormatting.AQUA);
				player.addChatComponentMessage(msg);
			} else {
				ChatComponentTranslation msg = new ChatComponentTranslation("mnga.europa.scrubber.fluid_invalid");
				msg.getChatStyle().setColor(EnumChatFormatting.YELLOW);
				player.addChatComponentMessage(msg);
			}
			return true;
		}

		// 2) 手持水桶或洁净淡水铅陶罐直接向洗涤机灌入 1000 mB 淡水
		if(held != null && (held.getItem() == Items.water_bucket
				|| (ModItems.acid_carboy != null && held.getItem() == ModItems.acid_carboy && held.getItemDamage() == ItemAcidCarboy.META_WATER))) {
			if(scrubber.tank.getTankType() == Fluids.WATER && scrubber.tank.getFill() + 1000 <= scrubber.tank.getMaxFill()) {
				scrubber.tank.setFill(scrubber.tank.getFill() + 1000);
				scrubber.markDirty();
				if(!player.capabilities.isCreativeMode) {
					if(held.getItem() == Items.water_bucket) {
						player.inventory.setInventorySlotContents(player.inventory.currentItem, new ItemStack(Items.bucket));
					} else {
						held.stackSize--;
						ItemStack emptyCarboy = new ItemStack(ModItems.acid_carboy, 1, ItemAcidCarboy.META_EMPTY);
						if(held.stackSize <= 0) {
							player.inventory.setInventorySlotContents(player.inventory.currentItem, emptyCarboy);
						} else if(!player.inventory.addItemStackToInventory(emptyCarboy)) {
							player.dropPlayerItemWithRandomChoice(emptyCarboy, false);
						}
					}
				}
				world.playSoundAtEntity(player, "game.player.swim.splash", 0.5F, 1.2F);
				return true;
			}
		}

		// 3) 潜行右键或空手右键立即重检气密状态
		scrubber.recheckSeal();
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
		boolean hasPower = s.power >= TileEntityPositiveAirScrubber.POWER_WET_PER_TICK;
		text.add((hasPower ? EnumChatFormatting.GREEN : EnumChatFormatting.RED)
				+ StatCollector.translateToLocalFormatted("mnga.europa.scrubber.hud.power",
						BobMathUtil.getShortNumber(s.power), BobMathUtil.getShortNumber(s.getMaxPower())));

		int purity = Math.max(0, Math.min(100, Math.round((1.0F - s.hazeLevel) * 100.0F)));
		if(s.isRunning) {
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
			if(purity > 0) {
				text.add(EnumChatFormatting.YELLOW + StatCollector.translateToLocalFormatted(
						"mnga.europa.scrubber.hud.purity", purity));
			}
		} else {
			text.add(EnumChatFormatting.YELLOW + StatCollector.translateToLocal("mnga.europa.scrubber.hud.no_power"));
			if(purity > 0) {
				text.add(EnumChatFormatting.YELLOW + StatCollector.translateToLocalFormatted(
						"mnga.europa.scrubber.hud.purity", purity));
			}
		}

		text.add(EnumChatFormatting.GREEN + "-> " + EnumChatFormatting.RESET
				+ s.tank.getTankType().getLocalizedName() + ": " + s.tank.getFill() + "/" + s.tank.getMaxFill() + " mB");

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
