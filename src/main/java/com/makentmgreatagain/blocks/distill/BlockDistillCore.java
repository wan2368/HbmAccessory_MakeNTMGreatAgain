package com.makentmgreatagain.blocks.distill;

import java.util.List;

import org.lwjgl.input.Keyboard;

import com.hbm.blocks.ITooltipProvider;
import com.makentmgreatagain.ModCreativeTabs;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import net.minecraft.block.Block;
import net.minecraft.block.material.Material;
import net.minecraft.client.renderer.texture.IIconRegister;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemStack;
import net.minecraft.util.EnumChatFormatting;
import net.minecraft.util.IIcon;
import net.minecraft.util.StatCollector;

/**
 * 模块化精馏塔 6 种内部核心构件（再沸器、泡罩塔盘、铜网填料、铅炭滤芯、顶部冷凝器、真空抽气模块）。
 * 成型后由 {@link BlockDistillShellCore} 保留原贴图显示，透过观察窗可直接看到塔内排布。
 */
public class BlockDistillCore extends Block implements ITooltipProvider {

	public final DistillCoreType coreType;

	@SideOnly(Side.CLIENT)
	private IIcon iconTop;

	public BlockDistillCore(DistillCoreType coreType) {
		super(Material.iron);
		this.coreType = coreType;
		this.setHardness(4.5F);
		this.setResistance(10.0F);
		this.setLightOpacity(0);
		this.setCreativeTab(ModCreativeTabs.TAB_MACHINES);
		this.setBlockTextureName("makentmgreatagain:" + coreType.sideTexture);
	}

	@Override
	public int getRenderType() {
		return BlockDistillShellCore.RENDER_ID;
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
	public boolean shouldSideBeRendered(net.minecraft.world.IBlockAccess world, int x, int y, int z, int side) {
		return true;
	}

	@Override
	@SideOnly(Side.CLIENT)
	public void registerBlockIcons(IIconRegister reg) {
		super.registerBlockIcons(reg);
		if(coreType.topTexture != null) {
			this.iconTop = reg.registerIcon("makentmgreatagain:" + coreType.topTexture);
		}
	}

	@Override
	@SideOnly(Side.CLIENT)
	public IIcon getIcon(int side, int meta) {
		if(iconTop != null && (side == 0 || side == 1)) return iconTop;
		return this.blockIcon;
	}

	@Override
	@cpw.mods.fml.relauncher.SideOnly(cpw.mods.fml.relauncher.Side.CLIENT)
	@SuppressWarnings({ "rawtypes", "unchecked" })
	public void addInformation(ItemStack stack, EntityPlayer player, List list, boolean ext) {
		String baseKey = "mnga.distill.core." + coreType.registryName;
		list.add(EnumChatFormatting.GOLD + StatCollector.translateToLocal(baseKey + ".desc1"));
		list.add(EnumChatFormatting.GRAY + StatCollector.translateToLocal(baseKey + ".desc2"));
		if(Keyboard.isKeyDown(Keyboard.KEY_LSHIFT) || Keyboard.isKeyDown(Keyboard.KEY_RSHIFT)) {
			String ruleKey = baseKey + ".shift_rule";
			if(StatCollector.canTranslate(ruleKey)) {
				list.add(EnumChatFormatting.GRAY + StatCollector.translateToLocal(ruleKey));
			}
		} else {
			list.add(EnumChatFormatting.DARK_GRAY + "" + EnumChatFormatting.ITALIC
					+ StatCollector.translateToLocal("mnga.distill.tooltip.hold_shift"));
		}
	}
}
