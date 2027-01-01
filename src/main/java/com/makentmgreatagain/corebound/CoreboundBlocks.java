package com.makentmgreatagain.corebound;

import java.util.List;
import java.util.Random;

import com.hbm.items.block.ItemBlockBlastInfo;
import com.hbm.render.block.ct.CT;
import com.hbm.render.block.ct.CTStitchReceiver;
import com.hbm.render.block.ct.IBlockCT;
import com.makentmgreatagain.MakeNTMGreatAgain;
import com.makentmgreatagain.ModCreativeTabs;

import cpw.mods.fml.common.registry.GameRegistry;
import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import net.minecraft.block.Block;
import net.minecraft.block.BlockSlab;
import net.minecraft.block.BlockStairs;
import net.minecraft.block.BlockWall;
import net.minecraft.block.material.Material;
import net.minecraft.client.renderer.texture.IIconRegister;
import net.minecraft.creativetab.CreativeTabs;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.Item;
import net.minecraft.item.ItemSlab;
import net.minecraft.item.ItemStack;
import net.minecraft.util.AxisAlignedBB;
import net.minecraft.util.DamageSource;
import net.minecraft.util.EnumChatFormatting;
import net.minecraft.util.IIcon;
import net.minecraft.world.IBlockAccess;
import net.minecraft.world.World;
import net.minecraftforge.common.util.ForgeDirection;
import net.minecraftforge.oredict.OreDictionary;

/**
 * 「地心失联：落日七号（Corebound）」Phase 1 全部自主注册地心岩层与特征方块。
 *
 * <p>严格独立于原版石头/矿石与欧罗巴方块体系；100% 纯无机深地高温地质，无渗水/无虫巢/无野生作物；
 * 全部为零 TileEntity 轻量方块，保证多人服零额外 tick 负担。</p>
 */
public final class CoreboundBlocks {

	public static Block ceiling_bedrock;
	public static Block core_bedrock;

	// L1 上地壳：落日七号停泊带与高压气穴
	public static Block vesicular_rock;
	public static Block sublimate_rock;
	public static Block evaporite_rock;
	public static Block wreck_hull;
	public static Block reinforced_tungsten;
	public static Block reinforced_steel;
	public static Block reinforced_titanium;
	public static Block reinforced_aluminium;
	public static Block reinforced_lead;
	public static Block reinforced_red_copper;
	public static Block carbon_steel_armor;

	// L2 中地壳：林伍德石过渡带与超临界热液层
	public static Block ringwoodite_rock;
	public static Block ringwoodite_crystal;
	public static Block supercritical_vent;
	public static Block silicate_slag;
	public static Block gas_cavity_rock;
	public static Block sinter_terrace;
	public static Block ringwoodite_vein_rock;

	// L3 下地壳：高压石墨页岩裂谷与深地重金属/核素脉
	public static Block graphite_shale;
	public static Block heavy_metal_vein;
	public static Block pitchblende_vein;
	public static Block cracked_magma_crust;

	// L4 核幔边界：地幔玄武岩、虚空应力晶洞与绝热建材
	public static Block mantle_basalt;
	public static Block stress_obsidian;
	public static Block volcanic_crystal_ore;
	public static Block thermal_brick;
	public static Block dry_ice;
	public static Block iron_nickel_fluid;

	// 硅华陶瓷洁净舱建材套（78% 隔热 · 深地耐压 · 抗震）
	public static Block sinter_brick;
	public static Block sinter_brick_stairs;
	public static Block sinter_brick_slab;
	public static Block sinter_brick_double_slab;
	public static Block sinter_brick_wall;
	public static Block sinter_panel;
	public static Block sinter_pillar;
	public static Block sinter_tile;
	public static Block sinter_lamp;

	// 四层微地貌装饰晶刺/岩刺（零 TE、十字交叉渲染、meta 0=地面正立 / meta 1=顶板倒挂）
	public static Block sublimate_cluster;
	public static Block ringwoodite_spire;
	public static Block shale_spike;
	public static Block ember_spire;

	// 随身深地环境遥测仪、热源探测仪、三件矿物过渡粉体与全存档唯一孤品玫瑰
	public static Item telemetry_meter;
	public static Item thermal_scanner;
	public static Item sublimate_dust;
	public static Item vent_precipitate;
	public static Item ringwoodite_dust;
	public static Item sunset_rose;

	private static boolean initialized = false;

	private CoreboundBlocks() {}

	public static void init() {
		if(initialized) return;
		initialized = true;

		ceiling_bedrock = register("corebound_ceiling_bedrock",
				new BlockCoreboundSolid("corebound_ceiling_bedrock", Material.rock, Block.soundTypeStone, -1.0F, 6000000.0F, null, 0, 0.0F)
						.setBlockUnbreakable());

		core_bedrock = register("corebound_core_bedrock",
				new BlockCoreboundSolid("corebound_core_bedrock", Material.rock, Block.soundTypeStone, -1.0F, 6000000.0F, null, 0, 0.25F)
						.setBlockUnbreakable());

		// L1（严格使用独立 corebound 矿物词典标签，绝不注册进全局 "stone" 污染普通存档与 NEI；整体提高地心高压岩硬度放慢挖掘速度）
		vesicular_rock = register("corebound_vesicular_rock",
				new BlockCoreboundSolid("corebound_vesicular_rock", Material.rock, Block.soundTypeStone, 4.2F, 18.0F, "pickaxe", 0, 0.0F));
		OreDictionary.registerOre("coreboundStone", vesicular_rock);
		OreDictionary.registerOre("coreboundRockL1", vesicular_rock);

		sublimate_rock = register("corebound_sublimate_rock",
				new BlockCoreboundSublimate("corebound_sublimate_rock"));

		evaporite_rock = register("corebound_evaporite_rock",
				new BlockCoreboundSolid("corebound_evaporite_rock", Material.rock, Block.soundTypeStone, 3.4F, 12.0F, "pickaxe", 0, 0.0F));
		OreDictionary.registerOre("oreEvaporite", evaporite_rock);

		wreck_hull = register("corebound_wreck_hull",
				new BlockCoreboundSolid("corebound_wreck_hull", Material.iron, Block.soundTypeMetal, 7.5F, 75.0F, "pickaxe", 1, 0.0F));

		// 五大落日七号专属强化金属块（启用 HBM 原生 IBlockCT 连接纹理，高于原版 deco_* 的硬度/挖掘时长与抗爆性，不挂全局矿辞）
		reinforced_tungsten = register("corebound_reinforced_tungsten",
				new BlockCoreboundReinforcedCT("corebound_reinforced_tungsten", Material.iron, Block.soundTypeMetal, 12.0F, 240.0F, "pickaxe", 2, 0.0F));

		reinforced_titanium = register("corebound_reinforced_titanium",
				new BlockCoreboundReinforcedCT("corebound_reinforced_titanium", Material.iron, Block.soundTypeMetal, 10.0F, 180.0F, "pickaxe", 2, 0.0F));

		reinforced_steel = register("corebound_reinforced_steel",
				new BlockCoreboundReinforcedCT("corebound_reinforced_steel", Material.iron, Block.soundTypeMetal, 8.5F, 120.0F, "pickaxe", 1, 0.0F));

		reinforced_lead = register("corebound_reinforced_lead",
				new BlockCoreboundReinforcedCT("corebound_reinforced_lead", Material.iron, Block.soundTypeMetal, 7.5F, 90.0F, "pickaxe", 1, 0.0F));

		reinforced_aluminium = register("corebound_reinforced_aluminium",
				new BlockCoreboundReinforcedCT("corebound_reinforced_aluminium", Material.iron, Block.soundTypeMetal, 7.0F, 75.0F, "pickaxe", 1, 0.0F));

		reinforced_red_copper = register("corebound_reinforced_red_copper",
				new BlockCoreboundReinforcedCT("corebound_reinforced_red_copper", Material.iron, Block.soundTypeMetal, 8.0F, 100.0F, "pickaxe", 1, 0.0F));

		carbon_steel_armor = register("corebound_carbon_steel_armor",
				new BlockCoreboundReinforcedCT("corebound_carbon_steel_armor", Material.iron, Block.soundTypeMetal, 9.5F, 160.0F, "pickaxe", 1, 0.0F));

		// L2
		ringwoodite_rock = register("corebound_ringwoodite_rock",
				new BlockCoreboundSolid("corebound_ringwoodite_rock", Material.rock, Block.soundTypeStone, 6.2F, 28.0F, "pickaxe", 1, 0.0F));
		OreDictionary.registerOre("coreboundStone", ringwoodite_rock);
		OreDictionary.registerOre("coreboundRockL2", ringwoodite_rock);

		ringwoodite_crystal = register("corebound_ringwoodite_crystal",
				new BlockCoreboundCrystal("corebound_ringwoodite_crystal", 7.5F, 34.0F, 2, 0.5625F));
		OreDictionary.registerOre("oreRingwoodite", ringwoodite_crystal);

		supercritical_vent = register("corebound_supercritical_vent",
				new BlockCoreboundVent("corebound_supercritical_vent"));

		silicate_slag = register("corebound_silicate_slag",
				new BlockCoreboundSilicateSlag("corebound_silicate_slag"));

		gas_cavity_rock = register("corebound_gas_cavity_rock",
				new BlockCoreboundSolid("corebound_gas_cavity_rock", Material.rock, Block.soundTypeStone, 5.2F, 18.0F, "pickaxe", 1, 0.0F));

		sinter_terrace = register("corebound_sinter_terrace",
				new BlockCoreboundSolid("corebound_sinter_terrace", Material.rock, Block.soundTypeStone, 5.5F, 24.0F, "pickaxe", 1, 0.0F));

		ringwoodite_vein_rock = register("corebound_ringwoodite_vein_rock",
				new BlockCoreboundSolid("corebound_ringwoodite_vein_rock", Material.rock, Block.soundTypeStone, 6.5F, 30.0F, "pickaxe", 1, 0.25F));

		// L3
		graphite_shale = register("corebound_graphite_shale",
				new BlockCoreboundSolid("corebound_graphite_shale", Material.rock, Block.soundTypeStone, 8.5F, 45.0F, "pickaxe", 2, 0.0F));
		OreDictionary.registerOre("coreboundStone", graphite_shale);
		OreDictionary.registerOre("coreboundRockL3", graphite_shale);

		heavy_metal_vein = register("corebound_heavy_metal_vein",
				new BlockCoreboundSolid("corebound_heavy_metal_vein", Material.rock, Block.soundTypeStone, 10.5F, 60.0F, "pickaxe", 2, 0.0F));
		OreDictionary.registerOre("oreHeavyMetalVein", heavy_metal_vein);

		pitchblende_vein = register("corebound_pitchblende_vein",
				new BlockCoreboundSolid("corebound_pitchblende_vein", Material.rock, Block.soundTypeStone, 11.0F, 65.0F, "pickaxe", 2, 0.1875F));
		OreDictionary.registerOre("oreCorePitchblende", pitchblende_vein);

		cracked_magma_crust = register("corebound_cracked_magma_crust",
				new BlockCoreboundSolid("corebound_cracked_magma_crust", Material.rock, Block.soundTypeStone, 9.0F, 50.0F, "pickaxe", 2, 0.35F));

		// L4
		mantle_basalt = register("corebound_mantle_basalt",
				new BlockCoreboundSolid("corebound_mantle_basalt", Material.rock, Block.soundTypeStone, 12.5F, 90.0F, "pickaxe", 2, 0.0F));
		OreDictionary.registerOre("coreboundStone", mantle_basalt);
		OreDictionary.registerOre("coreboundRockL4", mantle_basalt);

		stress_obsidian = register("corebound_stress_obsidian",
				new BlockCoreboundSolid("corebound_stress_obsidian", Material.rock, Block.soundTypeStone, 32.0F, 1200.0F, "pickaxe", 3, 0.125F));

		volcanic_crystal_ore = register("corebound_volcanic_crystal_ore",
				new BlockCoreboundCrystal("corebound_volcanic_crystal_ore", 14.0F, 110.0F, 3, 0.5625F));
		OreDictionary.registerOre("oreVolcanicCrystal", volcanic_crystal_ore);

		thermal_brick = register("corebound_thermal_brick",
				new BlockCoreboundSolid("corebound_thermal_brick", Material.rock, Block.soundTypeStone, 5.5F, 80.0F, "pickaxe", 1, 0.0F));
		OreDictionary.registerOre("blockThermalBrick", thermal_brick);

		// 硅华陶瓷洁净舱建材套（零 TE、L3/L4 深地耐压、78% 隔热、抗地震坍塌）
		sinter_brick = register("corebound_sinter_brick",
				new BlockCoreboundSolid("corebound_sinter_brick", Material.rock, Block.soundTypeStone, 6.0F, 45.0F, "pickaxe", 1, 0.0F));

		sinter_brick_stairs = register("corebound_sinter_brick_stairs",
				new BlockCoreboundSinterStairs(sinter_brick, "corebound_sinter_brick_stairs"));

		sinter_brick_slab = new BlockCoreboundSinterSlab(false);
		sinter_brick_double_slab = new BlockCoreboundSinterSlab(true);
		GameRegistry.registerBlock(sinter_brick_slab, ItemCoreboundSinterSlab.class, "corebound_sinter_brick_slab");
		GameRegistry.registerBlock(sinter_brick_double_slab, ItemCoreboundSinterSlab.class, "corebound_sinter_brick_double_slab");

		sinter_brick_wall = register("corebound_sinter_brick_wall",
				new BlockCoreboundSinterWall(sinter_brick, "corebound_sinter_brick_wall"));

		sinter_panel = register("corebound_sinter_panel",
				new BlockCoreboundReinforcedCT("corebound_sinter_panel", Material.rock, Block.soundTypeStone, 6.0F, 45.0F, "pickaxe", 1, 0.0F));

		sinter_pillar = register("corebound_sinter_pillar",
				new BlockCoreboundPillar("corebound_sinter_pillar", Material.rock, Block.soundTypeStone, 6.0F, 45.0F, "pickaxe", 1, 0.0F));

		sinter_tile = register("corebound_sinter_tile",
				new BlockCoreboundSolid("corebound_sinter_tile", Material.rock, Block.soundTypeStone, 6.0F, 45.0F, "pickaxe", 1, 0.0F));

		sinter_lamp = register("corebound_sinter_lamp",
				new BlockCoreboundSolid("corebound_sinter_lamp", Material.rock, Block.soundTypeGlass, 5.5F, 40.0F, "pickaxe", 1, 1.0F));

		dry_ice = register("corebound_dry_ice",
				new BlockCoreboundDryIce("corebound_dry_ice"));

		if(CoreboundMode.FLUID_IRON_NICKEL != null) {
			iron_nickel_fluid = new BlockCoreboundIronNickel(CoreboundMode.FLUID_IRON_NICKEL);
			GameRegistry.registerBlock(iron_nickel_fluid, "corebound_iron_nickel");
		}

		// 四层差异化微地貌装饰（零 TE，克制微光保留深地阴影层次）
		sublimate_cluster = register("corebound_sublimate_cluster",
				new BlockCoreboundSpike("corebound_sublimate_cluster", Block.soundTypeStone, 1.2F, 0.0F));
		ringwoodite_spire = register("corebound_ringwoodite_spire",
				new BlockCoreboundSpike("corebound_ringwoodite_spire", Block.soundTypeGlass, 1.8F, 0.4375F));
		shale_spike = register("corebound_shale_spike",
				new BlockCoreboundSpike("corebound_shale_spike", Block.soundTypeStone, 2.4F, 0.0F));
		ember_spire = register("corebound_ember_spire",
				new BlockCoreboundSpike("corebound_ember_spire", Block.soundTypeStone, 3.0F, 0.50F));

		telemetry_meter = new ItemCoreboundTelemetry();
		GameRegistry.registerItem(telemetry_meter, "corebound_telemetry_meter");

		thermal_scanner = new ItemThermalScanner();
		GameRegistry.registerItem(thermal_scanner, "corebound_thermal_scanner");

		sublimate_dust = new Item()
				.setUnlocalizedName("corebound_sublimate_dust")
				.setTextureName(MakeNTMGreatAgain.MODID + ":corebound_sublimate_dust")
				.setCreativeTab(ModCreativeTabs.TAB_RESOURCES);
		GameRegistry.registerItem(sublimate_dust, "corebound_sublimate_dust");

		vent_precipitate = new Item()
				.setUnlocalizedName("corebound_vent_precipitate")
				.setTextureName(MakeNTMGreatAgain.MODID + ":corebound_vent_precipitate")
				.setCreativeTab(ModCreativeTabs.TAB_RESOURCES);
		GameRegistry.registerItem(vent_precipitate, "corebound_vent_precipitate");

		ringwoodite_dust = new Item()
				.setUnlocalizedName("corebound_ringwoodite_dust")
				.setTextureName(MakeNTMGreatAgain.MODID + ":corebound_ringwoodite_dust")
				.setCreativeTab(ModCreativeTabs.TAB_RESOURCES);
		GameRegistry.registerItem(ringwoodite_dust, "corebound_ringwoodite_dust");

		sunset_rose = new ItemSunsetRose();
		GameRegistry.registerItem(sunset_rose, "corebound_sunset_rose");
	}

	private static Block register(String regName, Block block) {
		GameRegistry.registerBlock(block, ItemBlockBlastInfo.class, regName);
		return block;
	}

	/** 统一判断某方块是否为落日七号熔融金属海或兼容旧档岩浆（保证新老档热辐射、热涌析晶、明火检测无缝一致）。 */
	public static boolean isCoreboundMoltenFluid(Block b) {
		if(b == null) return false;
		return (iron_nickel_fluid != null && b == iron_nickel_fluid)
				|| b == net.minecraft.init.Blocks.lava
				|| b == net.minecraft.init.Blocks.flowing_lava;
	}

	/** 统一判断某方块是否为落日七号「硅华陶瓷洁净舱」系列建材。 */
	public static boolean isSinterCeramicBlock(Block b) {
		return b != null && (b == sinter_brick || b == sinter_brick_stairs
				|| b == sinter_brick_slab || b == sinter_brick_double_slab || b == sinter_brick_wall
				|| b == sinter_panel || b == sinter_pillar || b == sinter_tile || b == sinter_lamp);
	}

	/** 通用地心固体方块基类。 */
	public static class BlockCoreboundSolid extends Block {
		public BlockCoreboundSolid(String name, Material mat, SoundType sound,
				float hardness, float resistance, String harvestTool, int harvestLevel, float light) {
			super(mat);
			setBlockName(name);
			setBlockTextureName(MakeNTMGreatAgain.MODID + ":corebound/" + name);
			setStepSound(sound);
			setHardness(hardness);
			setResistance(resistance);
			if(light > 0.0F) setLightLevel(light);
			if(harvestTool != null) setHarvestLevel(harvestTool, harvestLevel);
			setCreativeTab(ModCreativeTabs.TAB_BLOCKS);
		}
	}

	/** 硅华陶瓷砖楼梯。 */
	public static class BlockCoreboundSinterStairs extends BlockStairs {
		public BlockCoreboundSinterStairs(Block base, String name) {
			super(base, 0);
			setBlockName(name);
			setHardness(6.0F);
			setResistance(45.0F);
			setStepSound(Block.soundTypeStone);
			setHarvestLevel("pickaxe", 1);
			this.useNeighborBrightness = true;
			setCreativeTab(ModCreativeTabs.TAB_BLOCKS);
		}
	}

	/** 硅华陶瓷砖半砖 / 双层台阶。 */
	public static class BlockCoreboundSinterSlab extends BlockSlab {
		private final boolean isDouble;

		public BlockCoreboundSinterSlab(boolean isDouble) {
			super(isDouble, Material.rock);
			this.isDouble = isDouble;
			setBlockName(isDouble ? "corebound_sinter_brick_double_slab" : "corebound_sinter_brick_slab");
			setBlockTextureName(MakeNTMGreatAgain.MODID + ":corebound/corebound_sinter_brick");
			setHardness(6.0F);
			setResistance(45.0F);
			setStepSound(Block.soundTypeStone);
			setHarvestLevel("pickaxe", 1);
			this.useNeighborBrightness = !isDouble;
			if(!isDouble) {
				setCreativeTab(ModCreativeTabs.TAB_BLOCKS);
			}
		}

		@Override
		public Item getItemDropped(int meta, Random rand, int fortune) {
			return Item.getItemFromBlock(CoreboundBlocks.sinter_brick_slab);
		}

		@Override
		@SideOnly(Side.CLIENT)
		public Item getItem(World world, int x, int y, int z) {
			return Item.getItemFromBlock(CoreboundBlocks.sinter_brick_slab);
		}

		@Override
		protected ItemStack createStackedBlock(int meta) {
			return new ItemStack(Item.getItemFromBlock(CoreboundBlocks.sinter_brick_slab), this.isDouble ? 2 : 1, 0);
		}

		@Override
		public String func_150002_b(int meta) {
			return getUnlocalizedName();
		}
	}

	/** 硅华陶瓷砖台阶物品（支持双层叠加并保留与 HBM 一致的抗爆显示）。 */
	public static class ItemCoreboundSinterSlab extends ItemSlab {
		public ItemCoreboundSinterSlab(Block block) {
			super(block,
					(BlockSlab) CoreboundBlocks.sinter_brick_slab,
					(BlockSlab) CoreboundBlocks.sinter_brick_double_slab,
					block == CoreboundBlocks.sinter_brick_double_slab);
		}

		@Override
		@SuppressWarnings({ "rawtypes", "unchecked" })
		public void addInformation(ItemStack stack, EntityPlayer player, List list, boolean ext) {
			super.addInformation(stack, player, list, ext);
			if(list != null) {
				list.add(EnumChatFormatting.GOLD + "Blast Resistance: " + field_150939_a.getExplosionResistance(null));
			}
		}
	}

	/** 硅华陶瓷砖围墙（单变体，去除苔石子项，直接复用硅华陶瓷砖贴图）。 */
	public static class BlockCoreboundSinterWall extends BlockWall {
		private final Block base;

		public BlockCoreboundSinterWall(Block base, String name) {
			super(base);
			this.base = base;
			setBlockName(name);
			setHardness(6.0F);
			setResistance(45.0F);
			setStepSound(Block.soundTypeStone);
			setHarvestLevel("pickaxe", 1);
			setCreativeTab(ModCreativeTabs.TAB_BLOCKS);
		}

		@Override
		@SideOnly(Side.CLIENT)
		public IIcon getIcon(int side, int meta) {
			return this.base.getBlockTextureFromSide(side);
		}

		@Override
		@SideOnly(Side.CLIENT)
		@SuppressWarnings({ "rawtypes", "unchecked" })
		public void getSubBlocks(Item item, CreativeTabs tab, List list) {
			list.add(new ItemStack(item, 1, 0));
		}
	}

	/** 上下端面与侧面独立贴图的地心建材柱方块（如硅华承重立柱）。 */
	public static class BlockCoreboundPillar extends BlockCoreboundSolid {
		@SideOnly(Side.CLIENT)
		private IIcon topIcon;

		public BlockCoreboundPillar(String name, Material mat, SoundType sound,
				float hardness, float resistance, String harvestTool, int harvestLevel, float light) {
			super(name, mat, sound, hardness, resistance, harvestTool, harvestLevel, light);
		}

		@Override
		@SideOnly(Side.CLIENT)
		public void registerBlockIcons(IIconRegister reg) {
			this.blockIcon = reg.registerIcon(this.getTextureName());
			this.topIcon = reg.registerIcon(this.getTextureName() + "_top");
		}

		@Override
		@SideOnly(Side.CLIENT)
		public IIcon getIcon(int side, int meta) {
			return ((side == 0 || side == 1) && this.topIcon != null) ? this.topIcon : this.blockIcon;
		}
	}

	/** 支持 HBM 原生连接纹理（IBlockCT + 32×32 _ct 贴图）的落日七号强化金属装甲块。 */
	public static class BlockCoreboundReinforcedCT extends BlockCoreboundSolid implements IBlockCT {
		@SideOnly(Side.CLIENT)
		public CTStitchReceiver rec;

		public BlockCoreboundReinforcedCT(String name, Material mat, SoundType sound,
				float hardness, float resistance, String harvestTool, int harvestLevel, float light) {
			super(name, mat, sound, hardness, resistance, harvestTool, harvestLevel, light);
		}

		@Override
		public int getRenderType() {
			return CT.renderID;
		}

		@Override
		@SideOnly(Side.CLIENT)
		public void registerBlockIcons(IIconRegister reg) {
			this.blockIcon = reg.registerIcon(this.getTextureName());
			this.rec = IBlockCT.primeReceiver(reg, this.getTextureName(), this.blockIcon);
		}

		@Override
		public IIcon[] getFragments(IBlockAccess world, int x, int y, int z, int side) {
			return rec != null ? rec.fragCache : null;
		}

		@Override
		public boolean canConnect(IBlockAccess world, int x, int y, int z, Block block) {
			return this == block;
		}
	}

	/** L1 热蚀凝华岩：高温干燥环境下的硫盐气相凝华岩壁，顶板暴露时飘落微量干燥热尘（无液态渗水），供 Phase 3 凝华采集盘使用。 */
	public static class BlockCoreboundSublimate extends BlockCoreboundSolid {
		public BlockCoreboundSublimate(String name) {
			super(name, Material.rock, Block.soundTypeStone, 4.5F, 16.0F, "pickaxe", 0, 0.0F);
		}

		@Override
		@SideOnly(Side.CLIENT)
		public void randomDisplayTick(World world, int x, int y, int z, Random rand) {
			if(rand.nextInt(10) != 0) return;
			if(world.isAirBlock(x, y - 1, z)) {
				world.spawnParticle("smoke",
						x + 0.2D + rand.nextDouble() * 0.6D,
						y - 0.05D,
						z + 0.2D + rand.nextDouble() * 0.6D,
						0.0D, -0.012D, 0.0D);
			}
		}
	}

	/** L2/L4 发光地心晶矿（含水林伍德石 / 火山凝晶岩）：纯方块微光，零 TE 开销。 */
	public static class BlockCoreboundCrystal extends BlockCoreboundSolid {
		public BlockCoreboundCrystal(String name, float hardness, float resistance, int harvestLevel, float light) {
			super(name, Material.rock, Block.soundTypeGlass, hardness, resistance, "pickaxe", harvestLevel, light);
		}
	}

	/**
	 * 落日七号前期相变冷源「干冰块」（零 TE）：
	 * 由工业固化机将过剩二氧化碳（2,000 mB）压制而成；置于气密舱内干式升华吸热降温（不留水渍）并缓释二氧化碳，
	 * 启用原生 randomTick 以便存档重载后零额外扫描自动重新挂接室内冷源队列。
	 */
	public static class BlockCoreboundDryIce extends BlockCoreboundSolid {
		public BlockCoreboundDryIce(String name) {
			super(name, Material.packedIce, Block.soundTypeGlass, 1.2F, 6.0F, "pickaxe", 0, 0.0F);
			setTickRandomly(true);
		}

		@Override
		public void updateTick(World world, int x, int y, int z, Random rand) {
			if(world == null || world.isRemote || !CoreboundMode.isCoreboundWorld(world)) return;
			CoreboundThermalEngine.registerColdBlock(world, x, y, z, this);
		}

		@Override
		@SideOnly(Side.CLIENT)
		public void randomDisplayTick(World world, int x, int y, int z, Random rand) {
			if(rand.nextInt(3) != 0) return;
			double px = x + 0.15D + rand.nextDouble() * 0.70D;
			double py = y + 0.95D;
			double pz = z + 0.15D + rand.nextDouble() * 0.70D;
			world.spawnParticle("cloud", px, py, pz,
					(rand.nextDouble() - 0.5D) * 0.015D, -0.018D, (rand.nextDouble() - 0.5D) * 0.015D);
		}
	}

	/** L2 陆上超临界热液黑烟囱：顶面裸露时向上喷吐超临界热气与硫尘粒子，供 Phase 3 捕集罩原位扣接。 */
	public static class BlockCoreboundVent extends BlockCoreboundSolid {
		public BlockCoreboundVent(String name) {
			super(name, Material.rock, Block.soundTypeStone, 8.5F, 45.0F, "pickaxe", 2, 0.50F);
		}

		@Override
		@SideOnly(Side.CLIENT)
		public void randomDisplayTick(World world, int x, int y, int z, Random rand) {
			if(CoreboundPhenomenaManager.isVentCapped(world, x, y, z)) return;
			int phase = CoreboundPhenomenaManager.getVentEruptionPhase(world.getTotalWorldTime(), x, z);
			double px = x + 0.25D + rand.nextDouble() * 0.5D;
			double pz = z + 0.25D + rand.nextDouble() * 0.5D;

			if(phase == CoreboundPhenomenaManager.VENT_ERUPTING) {
				for(int i = 0; i < 4; i++) {
					double ox = x + 0.20D + rand.nextDouble() * 0.60D;
					double oz = z + 0.20D + rand.nextDouble() * 0.60D;
					world.spawnParticle("cloud", ox, y + 1.15D, oz,
							(rand.nextDouble() - 0.5D) * 0.05D, 0.42D + rand.nextDouble() * 0.24D, (rand.nextDouble() - 0.5D) * 0.05D);
					world.spawnParticle("largesmoke", ox, y + 1.08D, oz,
							(rand.nextDouble() - 0.5D) * 0.06D, 0.34D + rand.nextDouble() * 0.18D, (rand.nextDouble() - 0.5D) * 0.06D);
				}
				world.spawnParticle("flame", px, y + 1.12D, pz,
						(rand.nextDouble() - 0.5D) * 0.04D, 0.26D + rand.nextDouble() * 0.14D, (rand.nextDouble() - 0.5D) * 0.04D);
				if(rand.nextInt(3) == 0) {
					world.playSound(x + 0.5D, y + 1.2D, z + 0.5D, "random.fizz", 0.55F, 0.52F + rand.nextFloat() * 0.15F, false);
				}
				return;
			}

			if(phase == CoreboundPhenomenaManager.VENT_PRELUDE) {
				for(int i = 0; i < 2; i++) {
					world.spawnParticle("largesmoke", px, y + 1.08D, pz,
							(rand.nextDouble() - 0.5D) * 0.03D, 0.18D + rand.nextDouble() * 0.08D, (rand.nextDouble() - 0.5D) * 0.03D);
				}
				if(rand.nextInt(2) == 0) {
					world.playSound(x + 0.5D, y + 1.1D, z + 0.5D, "random.fizz", 0.40F, 1.35F + rand.nextFloat() * 0.25F, false);
				}
				return;
			}

			world.spawnParticle("largesmoke", px, y + 1.05D, pz,
					(rand.nextDouble() - 0.5D) * 0.02D, 0.09D + rand.nextDouble() * 0.05D, (rand.nextDouble() - 0.5D) * 0.02D);
			if(rand.nextInt(3) == 0) {
				world.spawnParticle("cloud", px, y + 1.12D, pz,
						(rand.nextDouble() - 0.5D) * 0.03D, 0.12D, (rand.nextDouble() - 0.5D) * 0.03D);
			}
		}
	}

	/** L2 炽热硅盐熔渣：超临界黑烟囱周边高温玻璃态熔渣结壳，裸脚踩踏会轻微烫伤。 */
	public static class BlockCoreboundSilicateSlag extends BlockCoreboundSolid {
		public BlockCoreboundSilicateSlag(String name) {
			super(name, Material.rock, Block.soundTypeStone, 5.5F, 24.0F, "pickaxe", 1, 0.25F);
		}

		@Override
		public void onEntityWalking(World world, int x, int y, int z, Entity entity) {
			if(world.isRemote || !(entity instanceof EntityLivingBase)) return;
			EntityLivingBase living = (EntityLivingBase) entity;
			// 穿有任意靴子即可隔热行走，裸脚才受轻度高温烫伤
			ItemStack boots = living.getEquipmentInSlot(1);
			if(boots == null && (world.getTotalWorldTime() % 20L == 0L)) {
				living.attackEntityFrom(DamageSource.onFire, 1.0F);
			}
		}

		@Override
		@SideOnly(Side.CLIENT)
		public void randomDisplayTick(World world, int x, int y, int z, Random rand) {
			if(rand.nextInt(8) != 0) return;
			if(world.isAirBlock(x, y + 1, z)) {
				world.spawnParticle("smoke",
						x + 0.15D + rand.nextDouble() * 0.7D,
						y + 1.02D,
						z + 0.15D + rand.nextDouble() * 0.7D,
						0.0D, 0.025D, 0.0D);
			}
		}
	}

	/**
	 * 四层空腔微地貌晶刺/岩刺方块（零 TileEntity，十字交叉渲染，支持地面正立 meta=0 与顶板倒挂 meta=1）。
	 */
	public static class BlockCoreboundSpike extends Block {
		@SideOnly(Side.CLIENT)
		private IIcon iconFloor;
		@SideOnly(Side.CLIENT)
		private IIcon iconCeiling;
		private final String texBase;

		public BlockCoreboundSpike(String name, SoundType sound, float hardness, float light) {
			super(Material.rock);
			this.texBase = MakeNTMGreatAgain.MODID + ":corebound/" + name;
			setBlockName(name);
			setBlockTextureName(this.texBase);
			setStepSound(sound);
			setHardness(hardness);
			setResistance(2.0F);
			if(light > 0.0F) setLightLevel(light);
			setBlockBounds(0.15F, 0.0F, 0.15F, 0.85F, 0.85F, 0.85F);
			setCreativeTab(ModCreativeTabs.TAB_BLOCKS);
		}

		@Override
		@SideOnly(Side.CLIENT)
		public void registerBlockIcons(IIconRegister reg) {
			this.iconFloor = reg.registerIcon(this.texBase);
			this.iconCeiling = reg.registerIcon(this.texBase + "_top");
		}

		@Override
		@SideOnly(Side.CLIENT)
		public IIcon getIcon(int side, int meta) {
			return (meta == 1 && this.iconCeiling != null) ? this.iconCeiling : this.iconFloor;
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
		public int getRenderType() {
			return 1; // 十字交叉渲染，纯方块批处理零 TESR 开销
		}

		@Override
		public AxisAlignedBB getCollisionBoundingBoxFromPool(World world, int x, int y, int z) {
			return null;
		}

		@Override
		public int onBlockPlaced(World world, int x, int y, int z, int side, float hitX, float hitY, float hitZ, int meta) {
			if(side == 0 && world.isSideSolid(x, y + 1, z, ForgeDirection.DOWN)) return 1;
			if(world.isSideSolid(x, y - 1, z, ForgeDirection.UP)) return 0;
			if(world.isSideSolid(x, y + 1, z, ForgeDirection.DOWN)) return 1;
			return 0;
		}

		@Override
		public boolean canPlaceBlockAt(World world, int x, int y, int z) {
			return world.isSideSolid(x, y - 1, z, ForgeDirection.UP)
					|| world.isSideSolid(x, y + 1, z, ForgeDirection.DOWN);
		}

		@Override
		public boolean canBlockStay(World world, int x, int y, int z) {
			int meta = world.getBlockMetadata(x, y, z);
			if(meta == 1) {
				return world.isSideSolid(x, y + 1, z, ForgeDirection.DOWN);
			}
			return world.isSideSolid(x, y - 1, z, ForgeDirection.UP);
		}

		@Override
		public void onNeighborBlockChange(World world, int x, int y, int z, Block neighbor) {
			if(!canBlockStay(world, x, y, z)) {
				this.dropBlockAsItem(world, x, y, z, 0, 0);
				world.setBlockToAir(x, y, z);
			}
		}

		@Override
		public int damageDropped(int meta) {
			return 0;
		}
	}
}
