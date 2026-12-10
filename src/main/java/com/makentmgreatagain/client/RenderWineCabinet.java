package com.makentmgreatagain.client;

import org.lwjgl.opengl.GL11;

import com.makentmgreatagain.blocks.BlockWineCabinet;
import com.makentmgreatagain.blocks.BlockWineCabinet.WoodType;
import com.makentmgreatagain.tileentity.TileEntityWineCabinet;

import net.minecraft.block.Block;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.Tessellator;
import net.minecraft.client.renderer.texture.TextureMap;
import net.minecraft.client.renderer.tileentity.TileEntitySpecialRenderer;
import net.minecraft.init.Blocks;
import net.minecraft.item.ItemStack;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.IIcon;
import net.minecraft.world.World;
import net.minecraftforge.client.IItemRenderer;
import net.minecraftforge.client.MinecraftForgeClient;

/**
 * 藏酒柜 3D 渲染器：
 * <ul>
 *   <li>直接复用 Minecraft 原版 6 种木板 {@link IIcon}，1:1 像素 UV 映射；</li>
 *   <li>左右上下四面（不含正面与背面）检测到同朝向相邻藏酒柜时自动移除接缝隔板，无缝拼接成整面酒架墙；</li>
 *   <li>正面敞开展示内部存放的 2 瓶酒，直接复用 {@link RenderDisplayBottle#renderSingleBottle}。</li>
 * </ul>
 */
public class RenderWineCabinet extends TileEntitySpecialRenderer {

	private static final float BOTTLE_SCALE_XZ = 1.08F;
	private static final float BOTTLE_SCALE_Y  = 1.10F;

	@Override
	public void renderTileEntityAt(TileEntity tile, double x, double y, double z, float interp) {
		if(!(tile instanceof TileEntityWineCabinet)) return;
		TileEntityWineCabinet te = (TileEntityWineCabinet) tile;
		World world = te.getWorldObj();
		WoodType wood = WoodType.OAK;
		int meta = 3;
		if(world != null) {
			Block b = world.getBlock(te.xCoord, te.yCoord, te.zCoord);
			if(b instanceof BlockWineCabinet) {
				wood = ((BlockWineCabinet) b).woodType;
			}
			meta = world.getBlockMetadata(te.xCoord, te.yCoord, te.zCoord);
		}
		if(meta < 2 || meta > 5) meta = 3;

		// 检测左右上下四个面（绝不包含正面与背面）是否有同朝向藏酒柜以无缝拼接
		int leftDX = -1, leftDZ = 0;
		switch(meta) {
		case 2: leftDX = 1;  leftDZ = 0;  break; // 朝北(-Z)
		case 5: leftDX = 0;  leftDZ = 1;  break; // 朝东(+X)
		case 4: leftDX = 0;  leftDZ = -1; break; // 朝西(-X)
		default: leftDX = -1; leftDZ = 0; break; // 朝南(+Z)
		}
		boolean connUp    = isSameFacingCabinet(world, te.xCoord, te.yCoord + 1, te.zCoord, meta);
		boolean connLeft  = isSameFacingCabinet(world, te.xCoord + leftDX, te.yCoord, te.zCoord + leftDZ, meta);
		boolean connRight = isSameFacingCabinet(world, te.xCoord - leftDX, te.yCoord, te.zCoord - leftDZ, meta);

		int pass = MinecraftForgeClient.getRenderPass();
		boolean has0 = te.getBottle(0) != null;
		boolean has1 = te.getBottle(1) != null;
		if(pass == 1 && !has0 && !has1) return;

		GL11.glPushMatrix();
		GL11.glTranslated(x + 0.5D, y, z + 0.5D);
		GL11.glRotatef(facingToYaw(meta), 0.0F, 1.0F, 0.0F);
		GL11.glTranslated(-0.5D, 0.0D, -0.5D);

		if(pass == 0) {
			renderCabinetWood(wood, connUp, connLeft, connRight);

			if(has0 || has1) {
				GL11.glEnable(GL11.GL_TEXTURE_2D);
				GL11.glEnable(GL11.GL_LIGHTING);
				GL11.glDisable(GL11.GL_BLEND);
				GL11.glDepthMask(true);
				GL11.glDisable(GL11.GL_CULL_FACE);

				if(has0) {
					com.makentmgreatagain.brew.BrewData bd0 = te.getBrewData(0);
					boolean mega0 = RenderDisplayBottle.classifyBottleStyle(bd0) == RenderDisplayBottle.BottleStyle.BIG_SMOKE_MEGA;
					float fit0 = mega0 ? 0.90F : 1.0F;
					double x0 = mega0 ? 0.50D : 0.29D;
					GL11.glPushMatrix();
					GL11.glTranslated(x0, 0.125D, 0.56D);
					GL11.glScalef(BOTTLE_SCALE_XZ * fit0, BOTTLE_SCALE_Y, BOTTLE_SCALE_XZ * fit0);
					RenderDisplayBottle.renderBottleOpaque(bd0);
					GL11.glPopMatrix();
				}
				if(has1) {
					com.makentmgreatagain.brew.BrewData bd1 = te.getBrewData(1);
					boolean mega1 = RenderDisplayBottle.classifyBottleStyle(bd1) == RenderDisplayBottle.BottleStyle.BIG_SMOKE_MEGA;
					float fit1 = mega1 ? 0.90F : 1.0F;
					double x1 = mega1 ? 0.50D : 0.71D;
					GL11.glPushMatrix();
					GL11.glTranslated(x1, 0.125D, 0.56D);
					GL11.glScalef(BOTTLE_SCALE_XZ * fit1, BOTTLE_SCALE_Y, BOTTLE_SCALE_XZ * fit1);
					RenderDisplayBottle.renderBottleOpaque(bd1);
					GL11.glPopMatrix();
				}

				GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
				GL11.glEnable(GL11.GL_CULL_FACE);
			}
		} else {
			// Pass 1：全场景不透明木板与瓶身渲染完成后再绘制半透明玻璃外壳，避免被相邻酒柜木板覆写截断
			GL11.glEnable(GL11.GL_TEXTURE_2D);
			GL11.glEnable(GL11.GL_LIGHTING);
			GL11.glEnable(GL11.GL_BLEND);
			GL11.glBlendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA);
			GL11.glDepthMask(false);
			GL11.glDisable(GL11.GL_CULL_FACE);

			if(has0) {
				com.makentmgreatagain.brew.BrewData bd0 = te.getBrewData(0);
				boolean mega0 = RenderDisplayBottle.classifyBottleStyle(bd0) == RenderDisplayBottle.BottleStyle.BIG_SMOKE_MEGA;
				float fit0 = mega0 ? 0.90F : 1.0F;
				double x0 = mega0 ? 0.50D : 0.29D;
				GL11.glPushMatrix();
				GL11.glTranslated(x0, 0.125D, 0.56D);
				GL11.glScalef(BOTTLE_SCALE_XZ * fit0, BOTTLE_SCALE_Y, BOTTLE_SCALE_XZ * fit0);
				RenderDisplayBottle.renderBottleGlass(bd0);
				GL11.glPopMatrix();
			}
			if(has1) {
				com.makentmgreatagain.brew.BrewData bd1 = te.getBrewData(1);
				boolean mega1 = RenderDisplayBottle.classifyBottleStyle(bd1) == RenderDisplayBottle.BottleStyle.BIG_SMOKE_MEGA;
				float fit1 = mega1 ? 0.90F : 1.0F;
				double x1 = mega1 ? 0.50D : 0.71D;
				GL11.glPushMatrix();
				GL11.glTranslated(x1, 0.125D, 0.56D);
				GL11.glScalef(BOTTLE_SCALE_XZ * fit1, BOTTLE_SCALE_Y, BOTTLE_SCALE_XZ * fit1);
				RenderDisplayBottle.renderBottleGlass(bd1);
				GL11.glPopMatrix();
			}

			GL11.glDepthMask(true);
			GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
			GL11.glEnable(GL11.GL_CULL_FACE);
			GL11.glDisable(GL11.GL_BLEND);
		}

		GL11.glPopMatrix();
	}

	private static boolean isSameFacingCabinet(World world, int x, int y, int z, int meta) {
		if(world == null || y < 0 || y > 255) return false;
		Block b = world.getBlock(x, y, z);
		if(!(b instanceof BlockWineCabinet)) return false;
		int om = world.getBlockMetadata(x, y, z);
		if(om < 2 || om > 5) om = 3;
		return om == meta;
	}

	private static float facingToYaw(int meta) {
		switch(meta) {
		case 2: return 180.0F;
		case 5: return 90.0F;
		case 4: return -90.0F;
		default: return 0.0F;
		}
	}

	public IItemRenderer getItemRenderer(final WoodType wood) {
		return new IItemRenderer() {
			@Override
			public boolean handleRenderType(ItemStack item, ItemRenderType type) {
				return true;
			}

			@Override
			public boolean shouldUseRenderHelper(ItemRenderType type, ItemStack item, ItemRendererHelper helper) {
				return true;
			}

			@Override
			public void renderItem(ItemRenderType type, ItemStack item, Object... data) {
				GL11.glPushMatrix();
				if(type == ItemRenderType.ENTITY || type == ItemRenderType.INVENTORY) {
					GL11.glTranslatef(-0.5F, -0.5F, -0.5F);
				}
				renderCabinetWood(wood, false, false, false);
				GL11.glPopMatrix();
			}
		};
	}

	private static void renderCabinetWood(WoodType wood, boolean connUp, boolean connLeft, boolean connRight) {
		IIcon icon = Blocks.planks.getIcon(2, wood.plankMeta);
		if(icon == null) return;

		Minecraft.getMinecraft().getTextureManager().bindTexture(TextureMap.locationBlocksTexture);
		GL11.glEnable(GL11.GL_TEXTURE_2D);
		GL11.glEnable(GL11.GL_LIGHTING);
		GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);

		// 1. 背面整板（始终封闭，z = 0..2，不与背面相连）
		drawBoxExactUV(icon, 0, 0, 0, 16, 16, 2);

		// 2. 左侧板（左侧未连同朝向酒柜时绘制，连接后自动无缝打通）
		if(!connLeft) {
			drawBoxExactUV(icon, 0, 0, 2, 2, 16, 16);
		}
		// 3. 右侧板（右侧未连同朝向酒柜时绘制，连接后自动无缝打通）
		if(!connRight) {
			drawBoxExactUV(icon, 14, 0, 2, 16, 16, 16);
		}

		int xMin = connLeft ? 0 : 2;
		int xMax = connRight ? 16 : 14;

		// 4. 底部承酒隔板（始终存在，y = 0..2；上下叠加时正好充当上层的层板，无双倍厚重缝）
		drawBoxExactUV(icon, xMin, 0, 2, xMax, 2, 16);

		// 5. 顶板（上方未连同朝向酒柜时封顶，上方连接后省略，由上层底板无缝接替）
		if(!connUp) {
			drawBoxExactUV(icon, xMin, 14, 2, xMax, 16, 16);
		}
	}

	/** 精确像素坐标 (0..16) 的长方体绘制，每面严格按像素坐标采样原生木板 IIcon（1:1 无拉伸）。 */
	private static void drawBoxExactUV(IIcon icon, int px0, int py0, int pz0, int px1, int py1, int pz1) {
		double x0 = px0 / 16.0D, y0 = py0 / 16.0D, z0 = pz0 / 16.0D;
		double x1 = px1 / 16.0D, y1 = py1 / 16.0D, z1 = pz1 / 16.0D;

		Tessellator t = Tessellator.instance;
		t.startDrawingQuads();

		// +Y (top)
		t.setNormal(0.0F, 1.0F, 0.0F);
		t.addVertexWithUV(x0, y1, z1, icon.getInterpolatedU(px0), icon.getInterpolatedV(pz1));
		t.addVertexWithUV(x1, y1, z1, icon.getInterpolatedU(px1), icon.getInterpolatedV(pz1));
		t.addVertexWithUV(x1, y1, z0, icon.getInterpolatedU(px1), icon.getInterpolatedV(pz0));
		t.addVertexWithUV(x0, y1, z0, icon.getInterpolatedU(px0), icon.getInterpolatedV(pz0));

		// -Y (bottom)
		t.setNormal(0.0F, -1.0F, 0.0F);
		t.addVertexWithUV(x0, y0, z0, icon.getInterpolatedU(px0), icon.getInterpolatedV(pz0));
		t.addVertexWithUV(x1, y0, z0, icon.getInterpolatedU(px1), icon.getInterpolatedV(pz0));
		t.addVertexWithUV(x1, y0, z1, icon.getInterpolatedU(px1), icon.getInterpolatedV(pz1));
		t.addVertexWithUV(x0, y0, z1, icon.getInterpolatedU(px0), icon.getInterpolatedV(pz1));

		// -Z (back)
		t.setNormal(0.0F, 0.0F, -1.0F);
		t.addVertexWithUV(x1, y0, z0, icon.getInterpolatedU(16 - px1), icon.getInterpolatedV(16 - py0));
		t.addVertexWithUV(x0, y0, z0, icon.getInterpolatedU(16 - px0), icon.getInterpolatedV(16 - py0));
		t.addVertexWithUV(x0, y1, z0, icon.getInterpolatedU(16 - px0), icon.getInterpolatedV(16 - py1));
		t.addVertexWithUV(x1, y1, z0, icon.getInterpolatedU(16 - px1), icon.getInterpolatedV(16 - py1));

		// +Z (front)
		t.setNormal(0.0F, 0.0F, 1.0F);
		t.addVertexWithUV(x0, y0, z1, icon.getInterpolatedU(px0), icon.getInterpolatedV(16 - py0));
		t.addVertexWithUV(x1, y0, z1, icon.getInterpolatedU(px1), icon.getInterpolatedV(16 - py0));
		t.addVertexWithUV(x1, y1, z1, icon.getInterpolatedU(px1), icon.getInterpolatedV(16 - py1));
		t.addVertexWithUV(x0, y1, z1, icon.getInterpolatedU(px0), icon.getInterpolatedV(16 - py1));

		// -X (left)
		t.setNormal(-1.0F, 0.0F, 0.0F);
		t.addVertexWithUV(x0, y0, z0, icon.getInterpolatedU(pz0), icon.getInterpolatedV(16 - py0));
		t.addVertexWithUV(x0, y0, z1, icon.getInterpolatedU(pz1), icon.getInterpolatedV(16 - py0));
		t.addVertexWithUV(x0, y1, z1, icon.getInterpolatedU(pz1), icon.getInterpolatedV(16 - py1));
		t.addVertexWithUV(x0, y1, z0, icon.getInterpolatedU(pz0), icon.getInterpolatedV(16 - py1));

		// +X (right)
		t.setNormal(1.0F, 0.0F, 0.0F);
		t.addVertexWithUV(x1, y0, z1, icon.getInterpolatedU(16 - pz1), icon.getInterpolatedV(16 - py0));
		t.addVertexWithUV(x1, y0, z0, icon.getInterpolatedU(16 - pz0), icon.getInterpolatedV(16 - py0));
		t.addVertexWithUV(x1, y1, z0, icon.getInterpolatedU(16 - pz0), icon.getInterpolatedV(16 - py1));
		t.addVertexWithUV(x1, y1, z1, icon.getInterpolatedU(16 - pz1), icon.getInterpolatedV(16 - py1));

		t.draw();
	}
}
