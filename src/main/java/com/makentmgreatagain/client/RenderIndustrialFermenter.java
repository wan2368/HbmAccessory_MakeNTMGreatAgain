package com.makentmgreatagain.client;

import org.lwjgl.opengl.GL11;

import com.hbm.blocks.BlockDummyable;
import com.hbm.render.item.ItemRenderBase;
import com.hbm.render.tileentity.IItemRendererProvider;
import com.makentmgreatagain.init.ModBlocks;
import com.makentmgreatagain.tileentity.TileEntityIndustrialFermenter;

import net.minecraft.client.renderer.tileentity.TileEntitySpecialRenderer;
import net.minecraft.item.Item;
import net.minecraft.tileentity.TileEntity;
import net.minecraftforge.client.IItemRenderer;

/**
 * 工业发酵器（5×3×4）渲染器：
 * <ul>
 *   <li>{@code Body}：1 格高底座、6 个齐平接口、主八棱发酵罐、中段过滤罐与红色循环泵、右侧铜绕组换热柱、军绿控制柜与管网；</li>
 *   <li>{@code Fluid}：主发酵罐正面视窗内的动态液柱，按输出流体 {@code FluidType.getColor()} 实时染色并随液位高度缩放；</li>
 *   <li>{@code Glass}：视窗最外层半透明反光玻璃罩。</li>
 * </ul>
 */
public class RenderIndustrialFermenter extends TileEntitySpecialRenderer implements IItemRendererProvider {

	private static final double FLUID_BASE_Y = 2.34D;
	private static final double FAN_CX = 1.74D, FAN_CY = 1.56D, FAN_CZ = 1.11D;
	private static final int PREVIEW_AMBER_COLOR = 0xD49228;

	@Override
	public void renderTileEntityAt(TileEntity tile, double x, double y, double z, float interp) {
		GL11.glPushMatrix();
		GL11.glTranslated(x + 0.5D, y, z + 0.5D);
		GL11.glEnable(GL11.GL_LIGHTING);
		GL11.glEnable(GL11.GL_CULL_FACE);

		switch(tile.getBlockMetadata() - BlockDummyable.offset) {
		case 2: GL11.glRotatef(180F, 0F, 1F, 0F); break; // NORTH：正面朝向玩家
		case 3: GL11.glRotatef(0F, 0F, 1F, 0F); break;   // SOUTH：正面朝向玩家
		case 4: GL11.glRotatef(270F, 0F, 1F, 0F); break; // WEST：正面朝向玩家
		case 5: GL11.glRotatef(90F, 0F, 1F, 0F); break;  // EAST：正面朝向玩家
		}

		int fluidColor = -1;
		float fillRatio = 0.0F;
		float fanAngle = 0.0F;
		if(tile instanceof TileEntityIndustrialFermenter) {
			TileEntityIndustrialFermenter te = (TileEntityIndustrialFermenter) tile;
			fluidColor = te.getOutputFluidColor();
			fillRatio = te.getOutputFillRatio();
			if(te.isRunning && tile.getWorldObj() != null) {
				fanAngle = ((tile.getWorldObj().getTotalWorldTime() + interp) * 18.0F) % 360.0F;
			}
		}

		renderModel(fluidColor, fillRatio, fanAngle);

		GL11.glPopMatrix();
	}

	private void renderModel(int fluidColor, float fillRatio, float fanAngle) {
		GL11.glShadeModel(GL11.GL_FLAT);
		bindTexture(AddonModels.industrial_fermenter_tex);

		// 1. 渲染主体（开启 alpha test 保证红色阀轮镂空正常裁切）
		GL11.glEnable(GL11.GL_ALPHA_TEST);
		GL11.glAlphaFunc(GL11.GL_GREATER, 0.1F);
		GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
		AddonModels.industrialFermenterModel().renderPart("Body");

		// 1B. 渲染右前散热风扇（运行时高速旋转）
		GL11.glPushMatrix();
		GL11.glTranslated(FAN_CX, FAN_CY, FAN_CZ);
		GL11.glRotatef(fanAngle, 0.0F, 0.0F, 1.0F);
		GL11.glTranslated(-FAN_CX, -FAN_CY, -FAN_CZ);
		AddonModels.industrialFermenterModel().renderPart("Fan");
		GL11.glPopMatrix();

		// 2. 渲染视窗内动态液柱（按输出流体颜色着色，并从 Y = 1.74 向上按液位缩放）
		if(fluidColor >= 0 && fillRatio > 0.001F) {
			float r = ((fluidColor >> 16) & 0xFF) / 255.0F;
			float g = ((fluidColor >> 8) & 0xFF) / 255.0F;
			float b = (fluidColor & 0xFF) / 255.0F;

			GL11.glPushMatrix();
			GL11.glTranslated(0.0D, FLUID_BASE_Y, 0.0D);
			GL11.glScaled(1.0D, fillRatio, 1.0D);
			GL11.glTranslated(0.0D, -FLUID_BASE_Y, 0.0D);
			GL11.glColor4f(r, g, b, 1.0F);
			AddonModels.industrialFermenterModel().renderPart("Fluid");
			GL11.glPopMatrix();
		}

		// 3. 渲染视窗最外层半透明玻璃罩
		GL11.glEnable(GL11.GL_BLEND);
		GL11.glBlendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA);
		GL11.glDepthMask(false);
		GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
		AddonModels.industrialFermenterModel().renderPart("Glass");
		GL11.glDepthMask(true);
		GL11.glDisable(GL11.GL_BLEND);

		GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
	}

	@Override
	public Item getItemForRenderer() {
		return Item.getItemFromBlock(ModBlocks.machine_industrial_fermenter);
	}

	@Override
	public IItemRenderer getRenderer() {
		return new ItemRenderBase() {
			@Override
			public void renderInventory() {
				GL11.glTranslated(0.0D, 0.42D, 0.0D);
				GL11.glScaled(2.55D, 2.55D, 2.55D);
			}

			@Override
			public void renderCommon() {
				GL11.glPushMatrix();
				GL11.glEnable(GL11.GL_CULL_FACE);
				GL11.glRotated(180.0D, 0.0D, 1.0D, 0.0D);
				GL11.glScaled(0.82D, 0.82D, 0.82D);
				GL11.glTranslated(0.0D, -1.2D, 0.0D);
				// 物品栏预览显示琥珀色 72% 液位
				renderModel(PREVIEW_AMBER_COLOR, 0.72F, 25.0F);
				GL11.glPopMatrix();
			}
		};
	}
}
