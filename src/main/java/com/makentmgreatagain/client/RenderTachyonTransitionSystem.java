package com.makentmgreatagain.client;

import org.lwjgl.opengl.GL11;

import com.hbm.blocks.BlockDummyable;
import com.hbm.render.item.ItemRenderBase;
import com.hbm.render.tileentity.IItemRendererProvider;
import com.makentmgreatagain.init.ModBlocks;
import com.makentmgreatagain.tileentity.TileEntityTachyonTransitionSystem;

import net.minecraft.client.renderer.OpenGlHelper;
import net.minecraft.client.renderer.tileentity.TileEntitySpecialRenderer;
import net.minecraft.item.Item;
import net.minecraft.tileentity.TileEntity;
import net.minecraftforge.client.IItemRenderer;

/**
 * 快子诱导核跃迁系统（5×3×3）渲染器：
 * <ul>
 *   <li>{@code Body}：底座、军绿控制柜、四组铜绕组线圈、八棱反应腔、双压力换热罐与管路；</li>
 *   <li>{@code Viewport} &amp; {@code Pellet}：自发光青蓝快子视窗与悬浮橙黄靶丸核心。</li>
 * </ul>
 */
public class RenderTachyonTransitionSystem extends TileEntitySpecialRenderer implements IItemRendererProvider {

	@Override
	public void renderTileEntityAt(TileEntity tile, double x, double y, double z, float interp) {
		GL11.glPushMatrix();
		GL11.glTranslated(x + 0.5D, y, z + 0.5D);
		GL11.glEnable(GL11.GL_LIGHTING);
		GL11.glEnable(GL11.GL_CULL_FACE);

		switch(tile.getBlockMetadata() - BlockDummyable.offset) {
		case 2: GL11.glRotatef(0F, 0F, 1F, 0F); break;   // NORTH：正面朝 SOUTH(+Z) 面向玩家
		case 3: GL11.glRotatef(180F, 0F, 1F, 0F); break; // SOUTH：正面朝 NORTH(-Z)
		case 4: GL11.glRotatef(90F, 0F, 1F, 0F); break;  // WEST：正面朝 EAST(+X)
		case 5: GL11.glRotatef(270F, 0F, 1F, 0F); break; // EAST：正面朝 WEST(-X)
		}

		boolean running = (tile instanceof TileEntityTachyonTransitionSystem)
				&& ((TileEntityTachyonTransitionSystem) tile).isRunning;
		float animTick = (running && tile.getWorldObj() != null)
				? (tile.getWorldObj().getTotalWorldTime() + interp) : 0F;
		renderModel(running, animTick);

		GL11.glPopMatrix();
	}

	private void renderModel(boolean running, float animTick) {
		GL11.glShadeModel(GL11.GL_FLAT);
		bindTexture(AddonModels.tachyon_transition_system_tex);

		// 1. 常规光照渲染主体
		GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
		AddonModels.tachyonTransitionSystemModel().renderPart("Body");

		if(!running) {
			// 未运行时：保持静止、无自发光与闪烁，按常规世界光照略微压暗呈待机熄灭态
			GL11.glColor4f(0.45F, 0.50F, 0.55F, 1.0F);
			AddonModels.tachyonTransitionSystemModel().renderPart("Viewport");
			AddonModels.tachyonTransitionSystemModel().renderPart("Pellet");
			GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
			return;
		}

		// 2. 运行时：全亮自发光 + 上下跃动 + 快子脉冲闪光特效
		float prevLightX = OpenGlHelper.lastBrightnessX;
		float prevLightY = OpenGlHelper.lastBrightnessY;
		GL11.glDisable(GL11.GL_LIGHTING);
		OpenGlHelper.setLightmapTextureCoords(OpenGlHelper.lightmapTexUnit, 240F, 240F);

		float pulse = 0.78F + 0.22F * (float) Math.sin(animTick * 0.45D);
		float flash = (float) Math.pow(Math.max(0.0D, Math.sin(animTick * 0.85D + Math.sin(animTick * 0.23D) * 2.0D)), 6.0D);
		double bob = Math.sin(animTick * 0.16D) * 0.045D;

		// 视窗与靶丸自发光主渲染
		GL11.glColor4f(Math.min(1.0F, pulse + flash * 0.35F), Math.min(1.0F, pulse + flash * 0.45F), 1.0F, 1.0F);
		AddonModels.tachyonTransitionSystemModel().renderPart("Viewport");

		GL11.glPushMatrix();
		GL11.glTranslated(0.0D, bob, 0.0D);
		GL11.glColor4f(1.0F, Math.min(1.0F, 0.85F + flash * 0.15F), Math.min(1.0F, 0.70F + flash * 0.30F), 1.0F);
		AddonModels.tachyonTransitionSystemModel().renderPart("Pellet");
		GL11.glPopMatrix();

		// 闪光峰值时叠加一层青白加法辉光，增强闪烁光效
		if(flash > 0.05F) {
			GL11.glEnable(GL11.GL_BLEND);
			GL11.glBlendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE);
			GL11.glDepthMask(false);

			GL11.glColor4f(0.45F, 0.90F, 1.0F, flash * 0.75F);
			AddonModels.tachyonTransitionSystemModel().renderPart("Viewport");

			GL11.glPushMatrix();
			GL11.glTranslated(0.0D, bob, 0.0D);
			GL11.glColor4f(1.0F, 0.92F, 0.55F, flash * 0.80F);
			AddonModels.tachyonTransitionSystemModel().renderPart("Pellet");
			GL11.glPopMatrix();

			GL11.glDepthMask(true);
			GL11.glBlendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA);
			GL11.glDisable(GL11.GL_BLEND);
		}

		GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
		OpenGlHelper.setLightmapTextureCoords(OpenGlHelper.lightmapTexUnit, prevLightX, prevLightY);
		GL11.glEnable(GL11.GL_LIGHTING);
	}

	@Override
	public Item getItemForRenderer() {
		return Item.getItemFromBlock(ModBlocks.machine_tachyon_transition_system);
	}

	@Override
	public IItemRenderer getRenderer() {
		return new ItemRenderBase() {
			@Override
			public void renderInventory() {
				GL11.glTranslated(0.0D, -2.35D, 0.0D);
				GL11.glScaled(1.55D, 1.55D, 1.55D);
			}

			@Override
			public void renderCommon() {
				GL11.glEnable(GL11.GL_CULL_FACE);
				renderModel(false, 0F);
			}
		};
	}
}
