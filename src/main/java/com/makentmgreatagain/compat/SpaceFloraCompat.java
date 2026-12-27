package com.makentmgreatagain.compat;

import java.lang.reflect.Field;

import com.hbm.blocks.generic.BlockNTMFlower.EnumFlowerType;

import net.minecraft.block.Block;
import net.minecraft.item.Item;
import net.minecraft.item.ItemBlock;
import net.minecraft.item.ItemStack;

/**
 * 航天版（NTM: Space）特有植物资源的纯反射懒加载适配层。
 *
 * <p>主工程基于原版 HBM 5860 编译，因此所有航天版独有方块/物品/枚举常量一律经由本类反射解析并缓存，
 * 确保原版环境零报错、零污染、零硬依赖；航天版运行时自动无缝激活。</p>
 */
public final class SpaceFloraCompat {

	private static boolean resolved = false;

	private static Block saplingPvc;
	private static Block vinylLog;
	private static Block pvcLog;
	private static Block petLeaves;
	private static Block rubberLeaves;
	private static Block vinylVines;
	private static Block cropMint;

	private static Item mintLeaves;
	private static Item ingotMenthol;

	private static int mintFlowerMeta = -1;

	private SpaceFloraCompat() {}

	private static void ensureResolved() {
		if(resolved) return;
		// 若 HBM 主方块尚未注册完成，先不锁定缓存，避免早期类加载误缓存 null
		if(com.hbm.blocks.ModBlocks.plant_flower == null) {
			return;
		}
		resolved = true;

		saplingPvc   = reflectBlock("sapling_pvc");
		vinylLog     = reflectBlock("vinyl_log");
		pvcLog       = reflectBlock("pvc_log");
		petLeaves    = reflectBlock("pet_leaves");
		rubberLeaves = reflectBlock("rubber_leaves");
		vinylVines   = reflectBlock("vinyl_vines");
		cropMint     = reflectBlock("crop_mint");

		mintLeaves   = reflectItem("mint_leaves");
		ingotMenthol = reflectItem("ingot_menthol");

		try {
			EnumFlowerType mint = Enum.valueOf(EnumFlowerType.class, "MINT");
			mintFlowerMeta = mint.ordinal();
		} catch(Throwable ignored) {
			mintFlowerMeta = -1;
		}
	}

	private static Block reflectBlock(String fieldName) {
		try {
			Field f = com.hbm.blocks.ModBlocks.class.getField(fieldName);
			Object val = f.get(null);
			return (val instanceof Block) ? (Block) val : null;
		} catch(Throwable ignored) {
			return null;
		}
	}

	private static Item reflectItem(String fieldName) {
		try {
			Field f = com.hbm.items.ModItems.class.getField(fieldName);
			Object val = f.get(null);
			return (val instanceof Item) ? (Item) val : null;
		} catch(Throwable ignored) {
			return null;
		}
	}

	public static Block getSaplingPvc() {
		ensureResolved();
		return saplingPvc;
	}

	public static Block getVinylLog() {
		ensureResolved();
		return vinylLog;
	}

	public static Block getPvcLog() {
		ensureResolved();
		return pvcLog;
	}

	public static Block getPetLeaves() {
		ensureResolved();
		return petLeaves;
	}

	public static Block getRubberLeaves() {
		ensureResolved();
		return rubberLeaves;
	}

	public static Block getVinylVines() {
		ensureResolved();
		return vinylVines;
	}

	public static Block getCropMint() {
		ensureResolved();
		return cropMint;
	}

	public static Item getMintLeaves() {
		ensureResolved();
		return mintLeaves;
	}

	public static Item getIngotMenthol() {
		ensureResolved();
		return ingotMenthol;
	}

	public static int getMintFlowerMeta() {
		ensureResolved();
		return mintFlowerMeta;
	}

	/** 当前运行环境是否安装了航天版 Tekto 树种（乙烯基 / 聚合物树苗） */
	public static boolean hasTektoTrees() {
		ensureResolved();
		return saplingPvc != null;
	}

	/** 当前运行环境是否安装了航天版薄荷（薄荷叶 + 农田薄荷或野薄荷） */
	public static boolean hasMint() {
		ensureResolved();
		return mintLeaves != null && (cropMint != null || mintFlowerMeta >= 0);
	}

	public static boolean isTektoSapling(Block block) {
		if(block == null) return false;
		ensureResolved();
		return saplingPvc != null && block == saplingPvc;
	}

	public static boolean isMintCrop(Block block) {
		if(block == null) return false;
		ensureResolved();
		return cropMint != null && block == cropMint;
	}

	public static boolean isMintFlowerMeta(int meta) {
		ensureResolved();
		if(mintFlowerMeta < 0) return false;
		int len = EnumFlowerType.values().length;
		return len > 0 && (Math.abs(meta) % len) == mintFlowerMeta;
	}

	public static boolean isWildMintFlowerStack(ItemStack stack) {
		if(stack == null || !(stack.getItem() instanceof ItemBlock)) return false;
		ensureResolved();
		if(mintFlowerMeta < 0) return false;
		Block b = ((ItemBlock) stack.getItem()).field_150939_a;
		return b == com.hbm.blocks.ModBlocks.plant_flower && stack.getItemDamage() == mintFlowerMeta;
	}

	/** 判断物品是否为航天版薄荷叶或野薄荷植株 */
	public static boolean isSpaceMint(ItemStack stack) {
		if(stack == null || stack.getItem() == null) return false;
		ensureResolved();
		if(mintLeaves != null && stack.getItem() == mintLeaves) return true;
		return isWildMintFlowerStack(stack);
	}
}
