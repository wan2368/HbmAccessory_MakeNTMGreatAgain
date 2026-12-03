package com.makentmgreatagain.items;

import java.util.List;

import com.makentmgreatagain.MakeNTMGreatAgain;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import net.minecraft.client.renderer.texture.IIconRegister;
import net.minecraft.creativetab.CreativeTabs;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.util.IIcon;

/**
 * 附属枯竭 RTG 靶丸集合（对应 Tc-388 以及附属核拓展中补齐的 11 种原版缺失核素靶丸）。
 * 全部可通过离心机拆解提取 锕-227、铯、砹、铋、钋、中子素等高价值核素。
 */
public class ItemAddonRTGPelletDepleted extends Item {

	public static final int META_TC388    = 0;
	public static final int META_U233     = 1;
	public static final int META_U235     = 2;
	public static final int META_PU239    = 3;
	public static final int META_PU241    = 4;
	public static final int META_AM242    = 5;
	public static final int META_SA327    = 6;
	public static final int META_BALEFIRE = 7;

	public static final String[] NAMES = new String[] {
		"tc388",
		"u233",
		"u235",
		"pu239",
		"pu241",
		"am242",
		"sa327",
		"balefire"
	};

	@SideOnly(Side.CLIENT)
	private IIcon[] icons;

	public ItemAddonRTGPelletDepleted() {
		this.setHasSubtypes(true);
		this.setMaxDamage(0);
		this.setContainerItem(com.hbm.items.ModItems.plate_iron);
		this.setUnlocalizedName("pellet_rtg_depleted_addon");
	}

	@Override
	public String getUnlocalizedName(ItemStack stack) {
		int meta = stack.getItemDamage();
		if(meta < 0 || meta >= NAMES.length) meta = 0;
		return "item.pellet_rtg_depleted_" + NAMES[meta];
	}

	@Override
	@SideOnly(Side.CLIENT)
	public void registerIcons(IIconRegister reg) {
		this.icons = new IIcon[NAMES.length];
		for(int i = 0; i < NAMES.length; i++) {
			this.icons[i] = reg.registerIcon(MakeNTMGreatAgain.MODID + ":pellet_rtg_depleted_" + NAMES[i]);
		}
	}

	@Override
	@SideOnly(Side.CLIENT)
	public IIcon getIconFromDamage(int meta) {
		if(this.icons == null || this.icons.length == 0) return null;
		if(meta < 0 || meta >= this.icons.length) meta = 0;
		return this.icons[meta];
	}

	@Override
	@SideOnly(Side.CLIENT)
	@SuppressWarnings({ "rawtypes", "unchecked" })
	public void getSubItems(Item item, CreativeTabs tab, List list) {
		for(int i = 0; i < NAMES.length; i++) {
			list.add(new ItemStack(item, 1, i));
		}
	}
}
