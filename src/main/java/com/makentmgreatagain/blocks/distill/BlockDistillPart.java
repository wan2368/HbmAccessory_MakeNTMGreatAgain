package com.makentmgreatagain.blocks.distill;

import java.util.List;

import org.lwjgl.input.Keyboard;

import com.hbm.blocks.ITooltipProvider;
import com.makentmgreatagain.ModCreativeTabs;

import net.minecraft.block.Block;
import net.minecraft.block.material.Material;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemStack;
import net.minecraft.util.EnumChatFormatting;
import net.minecraft.util.StatCollector;

/** 模块化精馏塔外壳 / 接口零件方块（成型后转为无缝 CT 成型壳）。 */
public class BlockDistillPart extends Block implements ITooltipProvider {

	public final boolean isPort;

	public BlockDistillPart(boolean isPort) {
		super(Material.iron);
		this.isPort = isPort;
		this.setHardness(5.0F);
		this.setResistance(12.0F);
		this.setCreativeTab(ModCreativeTabs.TAB_MACHINES);
		this.setBlockTextureName("makentmgreatagain:" + (isPort ? "distill_port" : "distill_casing"));
	}

	@Override
	@cpw.mods.fml.relauncher.SideOnly(cpw.mods.fml.relauncher.Side.CLIENT)
	@SuppressWarnings({ "rawtypes", "unchecked" })
	public void addInformation(ItemStack stack, EntityPlayer player, List list, boolean ext) {
		String prefix = isPort ? "mnga.distill.port" : "mnga.distill.casing";
		list.add((isPort ? EnumChatFormatting.GOLD : EnumChatFormatting.AQUA)
				+ StatCollector.translateToLocal(prefix + ".desc1"));
		list.add(EnumChatFormatting.GRAY + StatCollector.translateToLocal(prefix + ".desc2"));
		if(Keyboard.isKeyDown(Keyboard.KEY_LSHIFT) || Keyboard.isKeyDown(Keyboard.KEY_RSHIFT)) {
			list.add(EnumChatFormatting.GRAY + StatCollector.translateToLocal(prefix + ".shift1"));
			list.add(EnumChatFormatting.GRAY + StatCollector.translateToLocal(prefix + ".shift2"));
		} else {
			list.add(EnumChatFormatting.DARK_GRAY + "" + EnumChatFormatting.ITALIC
					+ StatCollector.translateToLocal("mnga.distill.tooltip.hold_shift"));
		}
	}
}
