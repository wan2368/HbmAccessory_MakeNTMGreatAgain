package com.makentmgreatagain.client;

import org.lwjgl.opengl.GL11;

import com.hbm.render.item.ItemRenderBase;
import com.hbm.render.tileentity.IItemRendererProvider;
import com.makentmgreatagain.init.ModBlocks;
import com.makentmgreatagain.tileentity.TileEntityHotGasDuct;

import net.minecraft.client.renderer.tileentity.TileEntitySpecialRenderer;
import net.minecraft.item.Item;
import net.minecraft.tileentity.TileEntity;
import net.minecraftforge.client.IItemRenderer;
import net.minecraftforge.client.model.IModelCustom;

/**
 * 5×5×5 全连接余热管道渲染器：按 6 位连接掩码在 {@code hot_gas_ducts/} 独立形态模型与 4 个水平朝向间自动切换。
 * 无连接或单口末端保持直管敞开（方便玩家步入并持续向外喷出尾气粒子），2~6 口全部 57 种连接组合均有独立精准模型。
 */
public class RenderHotGasDuct extends TileEntitySpecialRenderer implements IItemRendererProvider {

	private static final int N = TileEntityHotGasDuct.BIT_N;
	private static final int S = TileEntityHotGasDuct.BIT_S;
	private static final int E = TileEntityHotGasDuct.BIT_E;
	private static final int W = TileEntityHotGasDuct.BIT_W;
	private static final int U = TileEntityHotGasDuct.BIT_U;
	private static final int D = TileEntityHotGasDuct.BIT_D;

	/** 20 个多口（2~6 口）独立模型在 rotY = 0° 时的基准开口掩码，绕 Y 轴旋转覆盖全部 57 种多口组合 */
	private static final String[] VARIANT_NAMES = new String[] {
		"straight",
		"horizontal_elbow",
		"horizontal_tee",
		"horizontal_cross",
		"vertical_straight",
		"vertical_elbow_up",
		"vertical_elbow_down",
		"vertical_tee_up",
		"vertical_tee_down",
		"vertical_tee_side",
		"vertical_cross",
		"corner_tee_up",
		"corner_tee_down",
		"corner_cross",
		"three_sides_up",
		"three_sides_down",
		"three_sides_both",
		"four_sides_up",
		"four_sides_down",
		"six_way"
	};

	private static final int[] VARIANT_BASE_MASKS = new int[] {
		N | S,                  // straight
		N | E,                  // horizontal_elbow
		N | S | E,              // horizontal_tee
		N | S | E | W,          // horizontal_cross
		U | D,                  // vertical_straight
		N | U,                  // vertical_elbow_up
		N | D,                  // vertical_elbow_down
		N | S | U,              // vertical_tee_up
		N | S | D,              // vertical_tee_down
		E | U | D,              // vertical_tee_side
		E | W | U | D,          // vertical_cross
		S | E | U,              // corner_tee_up
		S | E | D,              // corner_tee_down
		S | E | U | D,          // corner_cross
		N | S | E | U,          // three_sides_up
		N | S | E | D,          // three_sides_down
		N | S | E | U | D,      // three_sides_both
		N | S | E | W | U,      // four_sides_up
		N | S | E | W | D,      // four_sides_down
		N | S | E | W | U | D   // six_way
	};

	/** OpenGL glRotatef(90, 0, 1, 0) 逆时针 90° 对应的方向掩码变换：E->N, N->W, W->S, S->E */
	private static int rotateMaskCCW90(int mask) {
		int out = mask & (U | D);
		if((mask & E) != 0) out |= N;
		if((mask & N) != 0) out |= W;
		if((mask & W) != 0) out |= S;
		if((mask & S) != 0) out |= E;
		return out;
	}

	private static int rotateMaskSteps(int mask, int steps) {
		int m = mask;
		for(int i = 0; i < (steps & 3); i++) m = rotateMaskCCW90(m);
		return m;
	}

	private static final class Match {
		final String variant;
		final int rotY;
		Match(String variant, int rotY) { this.variant = variant; this.rotY = rotY; }
	}

	private static final Match[] MASK_TABLE = new Match[64];

	static {
		for(int i = 0; i < VARIANT_NAMES.length; i++) {
			int base = VARIANT_BASE_MASKS[i];
			for(int r = 0; r < 4; r++) {
				int m = rotateMaskSteps(base, r);
				if(MASK_TABLE[m] == null) {
					MASK_TABLE[m] = new Match(VARIANT_NAMES[i], r * 90);
				}
			}
		}
	}

	private void renderVariantRotated(String variant, int rotY) {
		IModelCustom model = AddonModels.hotGasDuctModel(variant);
		GL11.glPushMatrix();
		if(rotY != 0) GL11.glRotatef((float) rotY, 0F, 1F, 0F);
		model.renderAll();
		GL11.glPopMatrix();
	}

	@Override
	public void renderTileEntityAt(TileEntity tile, double x, double y, double z, float interp) {
		GL11.glPushMatrix();
		GL11.glTranslated(x + 0.5D, y, z + 0.5D);
		GL11.glEnable(GL11.GL_LIGHTING);
		GL11.glDisable(GL11.GL_CULL_FACE);
		GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);

		bindTexture(AddonModels.hot_gas_duct_tex);
		GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MIN_FILTER, GL11.GL_NEAREST);
		GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MAG_FILTER, GL11.GL_NEAREST);

		int mask = 0;
		byte defaultAxis = 0;
		if(tile instanceof TileEntityHotGasDuct) {
			TileEntityHotGasDuct duct = (TileEntityHotGasDuct) tile;
			mask = duct.connMask;
			defaultAxis = duct.defaultAxis;
		}

		renderForMask(mask, defaultAxis);

		GL11.glEnable(GL11.GL_CULL_FACE);
		GL11.glPopMatrix();
	}

	private void renderForMask(int mask, byte defaultAxis) {
		// 1) 无连接：按放置轴向显示默认敞开水平直管
		if(mask == 0) {
			renderVariantRotated("straight", defaultAxis == 1 ? 90 : 0);
			return;
		}

		// 2) 单口连接（管道末端）：顺着连接轴向保持直管两头敞开
		if(Integer.bitCount(mask) == 1) {
			if((mask & (U | D)) != 0) {
				renderVariantRotated("vertical_straight", 0);
			} else if((mask & (E | W)) != 0) {
				renderVariantRotated("straight", 90);
			} else {
				renderVariantRotated("straight", 0);
			}
			return;
		}

		// 3) 2~6 口直接 O(1) 查表精确匹配独立模型（覆盖全部 57 种多口连接形态）
		Match exact = MASK_TABLE[mask & 63];
		if(exact != null) {
			renderVariantRotated(exact.variant, exact.rotY);
			return;
		}

		renderVariantRotated("straight", defaultAxis == 1 ? 90 : 0);
	}

	@Override
	public Item getItemForRenderer() {
		return Item.getItemFromBlock(ModBlocks.hot_gas_duct);
	}

	@Override
	public IItemRenderer getRenderer() {
		return new ItemRenderBase() {
			@Override
			public void renderInventory() {
				GL11.glTranslated(0.0, -2.5, 0.0);
				GL11.glScaled(1.9, 1.9, 1.9);
			}
			@Override
			public void renderNonInv() {
				GL11.glTranslated(0.0, -0.8, 0.0);
				GL11.glScaled(0.42, 0.42, 0.42);
			}
			@Override
			public void renderCommon() {
				GL11.glDisable(GL11.GL_CULL_FACE);
				bindTexture(AddonModels.hot_gas_duct_tex);
				GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MIN_FILTER, GL11.GL_NEAREST);
				GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MAG_FILTER, GL11.GL_NEAREST);
				AddonModels.hotGasDuctModel("straight").renderAll();
				GL11.glEnable(GL11.GL_CULL_FACE);
			}
		};
	}
}
