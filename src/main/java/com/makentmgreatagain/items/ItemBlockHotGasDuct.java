package com.makentmgreatagain.items;

import com.hbm.blocks.BlockDummyable;
import com.hbm.items.block.ItemBlockBase;
import com.makentmgreatagain.blocks.BlockHeatRecoverySteamGenerator;
import com.makentmgreatagain.blocks.BlockHotGasDuct;
import com.makentmgreatagain.blocks.BlockIndustrialGasTurbine;
import com.makentmgreatagain.tileentity.TileEntityHeatRecoverySteamGenerator;
import com.makentmgreatagain.tileentity.TileEntityHotGasDuct;
import com.makentmgreatagain.tileentity.TileEntityIndustrialGasTurbine;

import net.minecraft.block.Block;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemStack;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.MathHelper;
import net.minecraft.world.World;
import net.minecraftforge.common.util.ForgeDirection;

/**
 * 5×5×5 余热管道专用 ItemBlock：
 * <ul>
 *   <li>右键点击已放置的热气管道任意面：自动沿该面精准吸附延伸 5 格，无需数格；</li>
 *   <li>右键点击工业燃气轮机或余热锅炉的 5×5 排气/进气端：自动 5×5 居中吸附对齐法兰；</li>
 *   <li>右键点击普通地面/方块：按标准多方块方式顺朝向放置。</li>
 * </ul>
 */
public class ItemBlockHotGasDuct extends ItemBlockBase {

	public ItemBlockHotGasDuct(Block block) {
		super(block);
	}

	@Override
	public boolean onItemUse(ItemStack stack, EntityPlayer player, World world,
			int x, int y, int z, int side, float hitX, float hitY, float hitZ) {

		if(!(field_150939_a instanceof BlockHotGasDuct)) {
			return super.onItemUse(stack, player, world, x, y, z, side, hitX, hitY, hitZ);
		}

		BlockHotGasDuct ductBlock = (BlockHotGasDuct) field_150939_a;
		Block clicked = world.getBlock(x, y, z);
		ForgeDirection face = ForgeDirection.getOrientation(side);

		// 玩家潜行时走自由放置，平时自动吸附对齐
		if(!player.isSneaking() && clicked instanceof BlockDummyable) {
			int[] core = ((BlockDummyable) clicked).findCore(world, x, y, z);
			if(core != null) {
				TileEntity coreTe = world.getTileEntity(core[0], core[1], core[2]);
				int targetX = 0, targetY = 0, targetZ = 0;
				ForgeDirection placeDir = getHorizontalDir(player);
				boolean snapped = false;

				if(coreTe instanceof TileEntityHotGasDuct && face != ForgeDirection.UNKNOWN) {
					targetX = core[0] + face.offsetX * 5;
					targetY = core[1] + face.offsetY * 5;
					targetZ = core[2] + face.offsetZ * 5;
					if(face.offsetY == 0) placeDir = face;
					snapped = true;
				} else if(coreTe instanceof TileEntityIndustrialGasTurbine && clicked instanceof BlockIndustrialGasTurbine) {
					ForgeDirection exDir = ((TileEntityIndustrialGasTurbine) coreTe).getExhaustDirection();
					if(exDir != ForgeDirection.UNKNOWN) {
						targetX = core[0] + exDir.offsetX * 12;
						targetY = core[1];
						targetZ = core[2] + exDir.offsetZ * 12;
						placeDir = exDir;
						snapped = true;
					}
				} else if(coreTe instanceof TileEntityHeatRecoverySteamGenerator && clicked instanceof BlockHeatRecoverySteamGenerator) {
					ForgeDirection flowDir = ((TileEntityHeatRecoverySteamGenerator) coreTe).getFlowDirection();
					if(flowDir != ForgeDirection.UNKNOWN) {
						targetX = core[0] - flowDir.offsetX * 12;
						targetY = core[1];
						targetZ = core[2] - flowDir.offsetZ * 12;
						placeDir = flowDir;
						snapped = true;
					}
				}

				if(snapped) {
					if(world.isRemote) return true;
					if(ductBlock.tryPlaceAtCore(world, targetX, targetY, targetZ, placeDir)) {
						if(!player.capabilities.isCreativeMode) {
							stack.stackSize--;
						}
						world.playSoundEffect(targetX + 0.5F, targetY + 2.5F, targetZ + 0.5F,
								ductBlock.stepSound.func_150496_b(),
								(ductBlock.stepSound.getVolume() + 1.0F) / 2.0F,
								ductBlock.stepSound.getPitch() * 0.8F);
						return true;
					}
					return false;
				}
			}
		}

		return super.onItemUse(stack, player, world, x, y, z, side, hitX, hitY, hitZ);
	}

	private static ForgeDirection getHorizontalDir(EntityPlayer player) {
		int i = MathHelper.floor_double(player.rotationYaw * 4.0F / 360.0F + 0.5D) & 3;
		switch(i) {
		case 0: return ForgeDirection.SOUTH;
		case 1: return ForgeDirection.WEST;
		case 2: return ForgeDirection.NORTH;
		case 3:
		default: return ForgeDirection.EAST;
		}
	}
}
