package com.makentmgreatagain.europa;

import java.util.List;
import java.util.Random;

import com.hbm.blocks.generic.BlockDepth;
import com.hbm.items.ItemEnums.EnumChunkType;
import com.hbm.items.ModItems;
import com.makentmgreatagain.MakeNTMGreatAgain;
import com.makentmgreatagain.ModCreativeTabs;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import net.minecraft.block.Block;
import net.minecraft.block.material.Material;
import net.minecraft.client.renderer.texture.IIconRegister;
import net.minecraft.creativetab.CreativeTabs;
import net.minecraft.item.Item;
import net.minecraft.item.ItemBlock;
import net.minecraft.item.ItemStack;
import net.minecraft.util.IIcon;
import net.minecraft.world.World;

/**
 * 欧罗巴失联：以 Eeloo岩石 ({@code eeloo_rock.png}) 为底色的 HBM 矿物与矿簇变体。
 * <ul>
 *   <li><b>航天版 (NTM: Space)</b>：13 种 HBM {@code BlockOre} 与 4 种 {@code BlockCluster} 直接生成
 *       本体自带的多重渲染 {@code meta = Body.EELOO.ordinal()}，本文件仅在航天版启用
 *       {@link BlockEelooAlexandrite}（因 {@code ore_alexandrite} 是 {@code BlockDepthOre}，无多星球底岩渲染）；</li>
 *   <li><b>普通 HBM 原版</b>：自动生成 {@link BlockEelooHbmOre} 与 {@link BlockEelooHbmCluster}，
 *       掉落、时运、精准采集、矿辞与烧炼行为与 HBM 本体矿石完全一致。</li>
 * </ul>
 */
public final class BlockEelooHbmOres {

	private BlockEelooHbmOres() {}

	// ==================== 13 种 HBM 常规矿石 (meta 0..12) ====================

	public static final int META_COPPER    = 0;
	public static final int META_ALUMINIUM = 1;
	public static final int META_LEAD      = 2;
	public static final int META_SULFUR    = 3;
	public static final int META_TITANIUM  = 4;
	public static final int META_TUNGSTEN  = 5;
	public static final int META_URANIUM   = 6;
	public static final int META_THORIUM   = 7;
	public static final int META_BERYLLIUM = 8;
	public static final int META_RARE      = 9;
	public static final int META_ASBESTOS  = 10;
	public static final int META_CINNEBAR  = 11;
	public static final int META_COBALT    = 12;

	public static final String[] ORE_KEYS = new String[] {
		"copper", "aluminium", "lead", "sulfur", "titanium", "tungsten",
		"uranium", "thorium", "beryllium", "rare", "asbestos", "cinnebar", "cobalt"
	};

	public static class BlockEelooHbmOre extends Block {

		@SideOnly(Side.CLIENT)
		private IIcon[] icons;

		public BlockEelooHbmOre() {
			super(Material.rock);
			setBlockName("eeloo_hbm_ore");
			setHardness(5.0F);
			setResistance(10.0F);
			setStepSound(Block.soundTypeStone);
			setCreativeTab(ModCreativeTabs.TAB_BLOCKS);
			setHarvestLevel("pickaxe", 2);
			setHarvestLevel("pickaxe", 1, META_COPPER);
			setHarvestLevel("pickaxe", 1, META_ALUMINIUM);
			setHarvestLevel("pickaxe", 1, META_LEAD);
			setHarvestLevel("pickaxe", 1, META_SULFUR);
			setHarvestLevel("pickaxe", 1, META_ASBESTOS);
		}

		public static String getNameKey(int meta) {
			if(meta < 0 || meta >= ORE_KEYS.length) return ORE_KEYS[0];
			return ORE_KEYS[meta];
		}

		@Override
		@SideOnly(Side.CLIENT)
		public void registerBlockIcons(IIconRegister reg) {
			this.icons = new IIcon[ORE_KEYS.length];
			for(int i = 0; i < ORE_KEYS.length; i++) {
				this.icons[i] = reg.registerIcon(MakeNTMGreatAgain.MODID + ":eeloo_ore_" + ORE_KEYS[i]);
			}
			this.blockIcon = this.icons[0];
		}

		@Override
		@SideOnly(Side.CLIENT)
		public IIcon getIcon(int side, int meta) {
			if(this.icons == null || this.icons.length == 0) return this.blockIcon;
			int idx = (meta >= 0 && meta < this.icons.length) ? meta : 0;
			return this.icons[idx];
		}

		@Override
		public Item getItemDropped(int meta, Random rand, int fortune) {
			switch(meta) {
				case META_SULFUR:   return ModItems.sulfur;
				case META_RARE:     return ModItems.chunk_ore;
				case META_ASBESTOS: return ModItems.ingot_asbestos;
				case META_CINNEBAR: return ModItems.cinnebar;
				case META_COBALT:   return ModItems.fragment_cobalt;
				default:            return Item.getItemFromBlock(this);
			}
		}

		@Override
		public int damageDropped(int meta) {
			if(meta == META_RARE) return EnumChunkType.RARE.ordinal();
			if(meta == META_SULFUR || meta == META_ASBESTOS || meta == META_CINNEBAR || meta == META_COBALT) {
				return 0;
			}
			return meta;
		}

		@Override
		public int quantityDropped(int meta, int fortune, Random rand) {
			int base = 1;
			if(meta == META_SULFUR) {
				base = 2 + rand.nextInt(3);
			} else if(meta == META_COBALT) {
				base = 4 + rand.nextInt(6);
			}
			if(fortune > 0 && Item.getItemFromBlock(this) != this.getItemDropped(meta, rand, fortune)) {
				int mult = rand.nextInt(fortune + 2) - 1;
				return base * (Math.max(mult, 0) + 1);
			}
			return base;
		}

		@Override
		public int getDamageValue(World world, int x, int y, int z) {
			return world.getBlockMetadata(x, y, z);
		}

		@Override
		protected ItemStack createStackedBlock(int meta) {
			return new ItemStack(this, 1, meta);
		}

		@Override
		@SuppressWarnings({ "rawtypes", "unchecked" })
		@SideOnly(Side.CLIENT)
		public void getSubBlocks(Item item, CreativeTabs tab, List list) {
			// 航天版环境直接复用 HBM 本体多星球 BlockOre:11，不在物品栏重复展示
			if(EuropaSpaceCompat.isEelooModeActive()) return;
			for(int i = 0; i < ORE_KEYS.length; i++) {
				// 钍矿与石棉矿已从欧罗巴移除，不在物品栏展示
				if(i == META_THORIUM || i == META_ASBESTOS) continue;
				list.add(new ItemStack(item, 1, i));
			}
		}
	}

	public static class ItemEelooHbmOre extends ItemBlock {

		public ItemEelooHbmOre(Block block) {
			super(block);
			setHasSubtypes(true);
		}

		@Override
		public int getMetadata(int damage) {
			return damage;
		}

		@Override
		public String getUnlocalizedName(ItemStack stack) {
			int meta = stack != null ? stack.getItemDamage() : 0;
			return "tile.eeloo_ore_" + BlockEelooHbmOre.getNameKey(meta);
		}
	}

	// ==================== 4 种 HBM 金属矿簇 (meta 0..3) ====================

	public static final int CLUSTER_IRON      = 0;
	public static final int CLUSTER_TITANIUM  = 1;
	public static final int CLUSTER_ALUMINIUM = 2;
	public static final int CLUSTER_COPPER    = 3;

	public static final String[] CLUSTER_KEYS = new String[] {
		"iron", "titanium", "aluminium", "copper"
	};

	public static class BlockEelooHbmCluster extends Block {

		@SideOnly(Side.CLIENT)
		private IIcon[] icons;

		public BlockEelooHbmCluster() {
			super(Material.rock);
			setBlockName("eeloo_hbm_cluster");
			setHardness(5.0F);
			setResistance(15.0F);
			setStepSound(Block.soundTypeStone);
			setCreativeTab(ModCreativeTabs.TAB_BLOCKS);
			setHarvestLevel("pickaxe", 2);
		}

		public static String getNameKey(int meta) {
			if(meta < 0 || meta >= CLUSTER_KEYS.length) return CLUSTER_KEYS[0];
			return CLUSTER_KEYS[meta];
		}

		@Override
		@SideOnly(Side.CLIENT)
		public void registerBlockIcons(IIconRegister reg) {
			this.icons = new IIcon[CLUSTER_KEYS.length];
			for(int i = 0; i < CLUSTER_KEYS.length; i++) {
				this.icons[i] = reg.registerIcon(MakeNTMGreatAgain.MODID + ":eeloo_cluster_" + CLUSTER_KEYS[i]);
			}
			this.blockIcon = this.icons[0];
		}

		@Override
		@SideOnly(Side.CLIENT)
		public IIcon getIcon(int side, int meta) {
			if(this.icons == null || this.icons.length == 0) return this.blockIcon;
			int idx = (meta >= 0 && meta < this.icons.length) ? meta : 0;
			return this.icons[idx];
		}

		@Override
		public Item getItemDropped(int meta, Random rand, int fortune) {
			switch(meta) {
				case CLUSTER_IRON:      return ModItems.crystal_iron;
				case CLUSTER_TITANIUM:  return ModItems.crystal_titanium;
				case CLUSTER_ALUMINIUM: return ModItems.crystal_aluminium;
				case CLUSTER_COPPER:    return ModItems.crystal_copper;
				default:                return ModItems.crystal_iron;
			}
		}

		@Override
		public int damageDropped(int meta) {
			return 0;
		}

		@Override
		public int getDamageValue(World world, int x, int y, int z) {
			return world.getBlockMetadata(x, y, z);
		}

		@Override
		protected ItemStack createStackedBlock(int meta) {
			return new ItemStack(this, 1, meta);
		}

		@Override
		@SuppressWarnings({ "rawtypes", "unchecked" })
		@SideOnly(Side.CLIENT)
		public void getSubBlocks(Item item, CreativeTabs tab, List list) {
			// 航天版环境直接复用 HBM 本体多星球 BlockCluster:11，不在物品栏重复展示
			if(EuropaSpaceCompat.isEelooModeActive()) return;
			for(int i = 0; i < CLUSTER_KEYS.length; i++) {
				list.add(new ItemStack(item, 1, i));
			}
		}
	}

	public static class ItemEelooHbmCluster extends ItemBlock {

		public ItemEelooHbmCluster(Block block) {
			super(block);
			setHasSubtypes(true);
		}

		@Override
		public int getMetadata(int damage) {
			return damage;
		}

		@Override
		public String getUnlocalizedName(ItemStack stack) {
			int meta = stack != null ? stack.getItemDamage() : 0;
			return "tile.eeloo_cluster_" + BlockEelooHbmCluster.getNameKey(meta);
		}
	}

	// ==================== 亚历山大石矿 (继承 BlockDepth，需深层岩工具开采) ====================

	public static class BlockEelooAlexandrite extends BlockDepth {

		public BlockEelooAlexandrite() {
			super();
			setBlockName("eeloo_ore_alexandrite");
			setBlockTextureName(MakeNTMGreatAgain.MODID + ":eeloo_ore_alexandrite");
			setCreativeTab(ModCreativeTabs.TAB_BLOCKS);
		}

		@Override
		public Item getItemDropped(int metadata, Random rand, int fortune) {
			return ModItems.gem_alexandrite;
		}

		@Override
		public int quantityDroppedWithBonus(int fortune, Random rand) {
			int quantity = this.quantityDropped(rand) * (Math.max(rand.nextInt(fortune + 2) - 1, 0) + 1);
			if(quantity > 2) quantity = 2;
			return quantity;
		}
	}
}
