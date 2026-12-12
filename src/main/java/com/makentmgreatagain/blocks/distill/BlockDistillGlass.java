package com.makentmgreatagain.blocks.distill;

import java.util.List;

import org.lwjgl.input.Keyboard;

import com.hbm.blocks.ITooltipProvider;
import com.makentmgreatagain.ModCreativeTabs;
import com.makentmgreatagain.init.ModBlocks;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import net.minecraft.block.Block;
import net.minecraft.block.material.Material;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemStack;
import net.minecraft.util.EnumChatFormatting;
import net.minecraft.util.StatCollector;
import net.minecraft.world.IBlockAccess;

/** 模块化精馏塔耐压观察窗（未成型摆放态；成型后自动转为无缝 CT 观察窗）。 */
public class BlockDistillGlass extends Block implements ITooltipProvider {

	public BlockDistillGlass() {
		super(Material.glass);
		this.setHardness(4.0F);
		this.setResistance(12.0F);
		this.setStepSound(soundTypeGlass);
		this.setCreativeTab(ModCreativeTabs.TAB_MACHINES);
		this.setBlockTextureName("makentmgreatagain:distill_glass");
	}

	@Override
	public boolean isOpaqueCube() {
		return false;
	}

	@Override
	public boolean renderAsNormalBlock() {
		return false;
	}

	@Override
	@SideOnly(Side.CLIENT)
	public int getRenderBlockPass() {
		return 1;
	}

	@Override
	@SideOnly(Side.CLIENT)
	public boolean shouldSideBeRendered(IBlockAccess world, int x, int y, int z, int side) {
		Block neighbor = world.getBlock(x, y, z);
		if(neighbor == this || neighbor == ModBlocks.distill_shell_glass) return false;
		return super.shouldSideBeRendered(world, x, y, z, side);
	}

	@Override
	@cpw.mods.fml.relauncher.SideOnly(cpw.mods.fml.relauncher.Side.CLIENT)
	@SuppressWarnings({ "rawtypes", "unchecked" })
	public void addInformation(ItemStack stack, EntityPlayer player, List list, boolean ext) {
		list.add(EnumChatFormatting.AQUA + StatCollector.translateToLocal("mnga.distill.glass.desc1"));
		list.add(EnumChatFormatting.GRAY + StatCollector.translateToLocal("mnga.distill.glass.desc2"));
		if(Keyboard.isKeyDown(Keyboard.KEY_LSHIFT) || Keyboard.isKeyDown(Keyboard.KEY_RSHIFT)) {
			list.add(EnumChatFormatting.GRAY + StatCollector.translateToLocal("mnga.distill.glass.shift1"));
			list.add(EnumChatFormatting.GRAY + StatCollector.translateToLocal("mnga.distill.glass.shift2"));
		} else {
			list.add(EnumChatFormatting.DARK_GRAY + "" + EnumChatFormatting.ITALIC
					+ StatCollector.translateToLocal("mnga.distill.tooltip.hold_shift"));
		}
	}
}
