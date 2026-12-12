package com.makentmgreatagain.europa;

import java.util.List;

import com.hbm.blocks.ITooltipProvider;
import com.makentmgreatagain.MakeNTMGreatAgain;
import com.makentmgreatagain.ModCreativeTabs;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import net.minecraft.block.Block;
import net.minecraft.block.material.Material;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemStack;
import net.minecraft.util.EnumChatFormatting;
import net.minecraft.util.StatCollector;

/**
 * 「欧罗巴失联」专属海底沉积/岩层方块：
 * <ul>
 *   <li>{@code acid_silt}（酸蚀淤泥）：板结不塌方的暗橄榄灰海底淤泥，铲子采集，供第 2 期提取含铀泥浆与矿浆；</li>
 *   <li>{@code corroded_seabed_rock}（核蚀海床岩）：被强酸核海水侵蚀出孔斑的海底基岩，镐子采集。</li>
 * </ul>
 */
public class BlockEuropaSeabed extends Block implements ITooltipProvider {

	private final String tooltipKey;

	public BlockEuropaSeabed(String name, Material material, SoundType sound, float hardness, float resistance,
			String harvestTool, int harvestLevel, String tooltipKey) {
		super(material);
		this.tooltipKey = tooltipKey;
		setBlockName(name);
		setBlockTextureName(MakeNTMGreatAgain.MODID + ":" + name);
		setStepSound(sound);
		setHardness(hardness);
		setResistance(resistance);
		setHarvestLevel(harvestTool, harvestLevel);
		setCreativeTab(ModCreativeTabs.TAB_BLOCKS);
	}

	@Override
	@SideOnly(Side.CLIENT)
	@SuppressWarnings({ "rawtypes", "unchecked" })
	public void addInformation(ItemStack stack, EntityPlayer player, List list, boolean ext) {
		if(tooltipKey != null && StatCollector.canTranslate(tooltipKey)) {
			list.add(EnumChatFormatting.GRAY + StatCollector.translateToLocal(tooltipKey));
		}
	}
}
