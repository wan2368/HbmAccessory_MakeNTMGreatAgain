package com.makentmgreatagain.client;

import com.makentmgreatagain.tileentity.TileEntityDeliveryRelay;
import com.makentmgreatagain.tileentity.TileEntityFluidProbe;
import net.minecraft.client.renderer.OpenGlHelper;
import net.minecraft.client.renderer.Tessellator;
import net.minecraft.client.renderer.tileentity.TileEntitySpecialRenderer;
import net.minecraft.item.ItemStack;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.Vec3;
import net.minecraftforge.client.IItemRenderer;
import net.minecraftforge.common.util.ForgeDirection;
import org.lwjgl.opengl.GL11;

import java.util.ArrayList;
import java.util.List;

/**
 * 流体投送探头 3D 渲染器：
 * - 复用云台 OBJ 模型并施加冷蓝色金属色调区分物品探头
 * - 镜头发光环：发送端=深海钴蓝 / 接收端=亮青碧蓝
 * - 传输光束：深海青蓝半透明光束（严格开启深度测试，不穿墙透视）
 */
public class RenderFluidProbe extends TileEntitySpecialRenderer {

	@Override
	public void renderTileEntityAt(TileEntity te, double x, double y, double z, float partialTicks) {
		if(!(te instanceof TileEntityFluidProbe)) return;
		TileEntityFluidProbe probe = (TileEntityFluidProbe) te;

		int pass = net.minecraftforge.client.MinecraftForgeClient.getRenderPass();
		if(pass == 0) {
			float interpYaw = lerpAngle(probe.prevYaw, probe.yaw, partialTicks);
			float interpPitch = probe.prevPitch + (probe.pitch - probe.prevPitch) * partialTicks;

			GL11.glPushMatrix();
			GL11.glTranslated(x + 0.5D, y + 0.5D, z + 0.5D);
			applyFacingRotation(probe.getFacing());
			GL11.glTranslated(0.0D, -0.5D, 0.0D);

			renderProbeModel(probe.isReceiver, probe.state, interpYaw, interpPitch);
			GL11.glPopMatrix();
		}

		if(pass == 1 && probe.isReceiver && probe.omniReceiveMode) {
			renderOmniReceptionOrb(probe, x, y, z, partialTicks);
		}
		if(pass == 1 && !probe.isReceiver && probe.hasActiveTarget && probe.clientAligned
				&& (probe.state == TileEntityFluidProbe.STATE_FIRING || probe.beamHoldTicks > 0)) {
			renderFluidBeam(probe, x, y, z);
		}
	}

	private void renderProbeModel(boolean isReceiver, byte state, float yaw, float pitch) {
		bindTexture(AddonModels.atomic_probe_tex);
		// 施加冷钢蓝金属色调，与物品投送探头的暗钢灰直观区分
		GL11.glColor4f(0.72F, 0.88F, 1.0F, 1.0F);
		GL11.glDisable(GL11.GL_CULL_FACE);

		net.minecraftforge.client.model.IModelCustom model = AddonModels.atomicProbeModel();

		model.renderPart("Base");

		GL11.glPushMatrix();
		GL11.glRotatef(yaw, 0F, 1F, 0F);
		model.renderPart("Yoke");

		GL11.glTranslated(0.0D, 0.375D, 0.0D);
		GL11.glRotatef(pitch, 1F, 0F, 0F);
		model.renderPart("Head");

		GL11.glDisable(GL11.GL_TEXTURE_2D);
		GL11.glDisable(GL11.GL_LIGHTING);
		float prevBx = OpenGlHelper.lastBrightnessX;
		float prevBy = OpenGlHelper.lastBrightnessY;
		OpenGlHelper.setLightmapTextureCoords(OpenGlHelper.lightmapTexUnit, 240F, 240F);

		// 镜头前发光晶面：接收端=亮青碧蓝 / 发送端=深海钴蓝
		if(isReceiver) {
			GL11.glColor4f(0.18F, 0.94F, 1.0F, 1.0F);
		} else {
			GL11.glColor4f(0.18F, 0.56F, 1.0F, 1.0F);
		}
		drawColoredBox(-0.0625, 0.250, -0.0625, 0.0625, 0.262, 0.0625);

		setLedColor(isReceiver, state);
		drawColoredBox(-0.03125, 0.03125, 0.125, 0.03125, 0.09375, 0.136);

		OpenGlHelper.setLightmapTextureCoords(OpenGlHelper.lightmapTexUnit, prevBx, prevBy);
		GL11.glEnable(GL11.GL_LIGHTING);
		GL11.glEnable(GL11.GL_TEXTURE_2D);
		GL11.glColor4f(1F, 1F, 1F, 1F);

		GL11.glPopMatrix();
		GL11.glEnable(GL11.GL_CULL_FACE);
	}

	private void setLedColor(boolean isReceiver, byte state) {
		if(isReceiver) {
			if(state == TileEntityFluidProbe.STATE_TARGET_FULL) {
				GL11.glColor4f(1.0F, 0.82F, 0.20F, 1.0F);
			} else {
				GL11.glColor4f(0.25F, 1.0F, 0.55F, 1.0F);
			}
			return;
		}
		switch(state) {
			case TileEntityFluidProbe.STATE_IDLE:
			case TileEntityFluidProbe.STATE_FIRING:
				GL11.glColor4f(0.25F, 1.0F, 0.55F, 1.0F);
				break;
			case TileEntityFluidProbe.STATE_ALIGNING:
			case TileEntityFluidProbe.STATE_TARGET_FULL:
				GL11.glColor4f(1.0F, 0.82F, 0.20F, 1.0F);
				break;
			default:
				GL11.glColor4f(1.0F, 0.22F, 0.22F, 1.0F);
				break;
		}
	}

	private void renderOmniReceptionOrb(TileEntityFluidProbe probe, double x, double y, double z, float partialTicks) {
		float time = (probe.getWorldObj() != null ? probe.getWorldObj().getTotalWorldTime() : 0L) + partialTicks;
		float spin1 = (time * 4.5F) % 360.0F;
		float spin2 = (-time * 3.0F) % 360.0F;

		GL11.glPushMatrix();
		GL11.glTranslated(x + 0.5D, y + 0.5D, z + 0.5D);
		applyFacingRotation(probe.getFacing());
		GL11.glTranslated(0.0D, -0.5D, 0.0D);

		GL11.glDisable(GL11.GL_TEXTURE_2D);
		GL11.glDisable(GL11.GL_LIGHTING);
		GL11.glDisable(GL11.GL_CULL_FACE);
		GL11.glEnable(GL11.GL_BLEND);
		GL11.glBlendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA);
		GL11.glDepthMask(false);

		float prevBx = OpenGlHelper.lastBrightnessX;
		float prevBy = OpenGlHelper.lastBrightnessY;
		OpenGlHelper.setLightmapTextureCoords(OpenGlHelper.lightmapTexUnit, 240F, 240F);

		GL11.glColor4f(0.15F, 0.75F, 1.0F, 0.55F);
		drawColoredBox(-0.025, 0.630, -0.025, 0.025, 0.780, 0.025);

		GL11.glPushMatrix();
		GL11.glTranslated(0.0D, 0.78D, 0.0D);
		GL11.glRotatef(spin1, 0F, 1F, 0F);
		GL11.glRotatef(35.0F, 1F, 0F, 1F);
		GL11.glColor4f(0.65F, 0.94F, 1.0F, 0.90F);
		drawColoredBox(-0.055, -0.055, -0.055, 0.055, 0.055, 0.055);
		GL11.glPopMatrix();

		GL11.glPushMatrix();
		GL11.glTranslated(0.0D, 0.78D, 0.0D);
		GL11.glRotatef(spin2, 0F, 1F, 0F);
		GL11.glRotatef(45.0F, 1F, 0F, 0F);
		GL11.glColor4f(0.12F, 0.65F, 1.0F, 0.42F);
		drawColoredBox(-0.105, -0.105, -0.105, 0.105, 0.105, 0.105);
		GL11.glPopMatrix();

		OpenGlHelper.setLightmapTextureCoords(OpenGlHelper.lightmapTexUnit, prevBx, prevBy);
		GL11.glDepthMask(true);
		GL11.glDisable(GL11.GL_BLEND);
		GL11.glEnable(GL11.GL_CULL_FACE);
		GL11.glEnable(GL11.GL_LIGHTING);
		GL11.glEnable(GL11.GL_TEXTURE_2D);
		GL11.glColor4f(1F, 1F, 1F, 1F);
		GL11.glPopMatrix();
	}

	private void renderFluidBeam(TileEntityFluidProbe sender, double rx, double ry, double rz) {
		net.minecraft.client.Minecraft mc = net.minecraft.client.Minecraft.getMinecraft();
		double maxViewDist = (mc != null && mc.gameSettings != null)
				? Math.max(32.0D, mc.gameSettings.renderDistanceChunks * 16.0D) : 128.0D;
		double maxViewDistSq = maxViewDist * maxViewDist;
		double camX = (mc != null && mc.renderViewEntity != null) ? mc.renderViewEntity.posX : sender.xCoord;
		double camY = (mc != null && mc.renderViewEntity != null) ? mc.renderViewEntity.posY : sender.yCoord;
		double camZ = (mc != null && mc.renderViewEntity != null) ? mc.renderViewEntity.posZ : sender.zCoord;

		List<Vec3> pts = new ArrayList<Vec3>();
		pts.add(sender.getLensWorldPos());

		for(int[] rc : sender.activeRouteRelays) {
			TileEntity rte = sender.getWorldObj().blockExists(rc[0], rc[1], rc[2])
					? sender.getWorldObj().getTileEntity(rc[0], rc[1], rc[2]) : null;
			if(rte instanceof TileEntityDeliveryRelay) {
				pts.add(((TileEntityDeliveryRelay) rte).getCoreWorldPos());
			} else {
				pts.add(Vec3.createVectorHelper(rc[0] + 0.5D, rc[1] + 0.5D, rc[2] + 0.5D));
			}
		}

		TileEntity targetTe = sender.getWorldObj().blockExists(sender.activeTargetX, sender.activeTargetY, sender.activeTargetZ)
				? sender.getWorldObj().getTileEntity(sender.activeTargetX, sender.activeTargetY, sender.activeTargetZ) : null;
		boolean targetOmni = false;
		if(targetTe instanceof TileEntityFluidProbe) {
			TileEntityFluidProbe recv = (TileEntityFluidProbe) targetTe;
			targetOmni = recv.isReceiver && recv.omniReceiveMode;
			pts.add(recv.getBeamEndpointWorldPos());
		} else {
			pts.add(Vec3.createVectorHelper(sender.activeTargetX + 0.5D, sender.activeTargetY + 0.5D, sender.activeTargetZ + 0.5D));
		}

		if(pts.size() < 2) return;

		GL11.glPushMatrix();
		GL11.glDisable(GL11.GL_TEXTURE_2D);
		GL11.glDisable(GL11.GL_LIGHTING);
		GL11.glEnable(GL11.GL_CULL_FACE);
		GL11.glEnable(GL11.GL_BLEND);
		GL11.glBlendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA);
		GL11.glEnable(GL11.GL_DEPTH_TEST);
		GL11.glDepthMask(false);
		float prevBx = OpenGlHelper.lastBrightnessX;
		float prevBy = OpenGlHelper.lastBrightnessY;
		OpenGlHelper.setLightmapTextureCoords(OpenGlHelper.lightmapTexUnit, 240F, 240F);

		double beamR = 0.0625D;
		int segCount = pts.size() - 1;
		for(int i = 0; i < segCount; i++) {
			Vec3 a = pts.get(i);
			Vec3 b = pts.get(i + 1);
			// 纯客户端视野裁剪：仅渲染玩家视距内的光束线段，与服务端完全无关
			double midX = (a.xCoord + b.xCoord) * 0.5D - camX;
			double midY = (a.yCoord + b.yCoord) * 0.5D - camY;
			double midZ = (a.zCoord + b.zCoord) * 0.5D - camZ;
			double daSq = (a.xCoord - camX) * (a.xCoord - camX) + (a.yCoord - camY) * (a.yCoord - camY) + (a.zCoord - camZ) * (a.zCoord - camZ);
			double dbSq = (b.xCoord - camX) * (b.xCoord - camX) + (b.yCoord - camY) * (b.yCoord - camY) + (b.zCoord - camZ) * (b.zCoord - camZ);
			if(daSq > maxViewDistSq && dbSq > maxViewDistSq && (midX * midX + midY * midY + midZ * midZ) > maxViewDistSq) {
				continue;
			}
			double sx = rx + (a.xCoord - sender.xCoord);
			double sy = ry + (a.yCoord - sender.yCoord);
			double sz = rz + (a.zCoord - sender.zCoord);
			double ex = rx + (b.xCoord - sender.xCoord);
			double ey = ry + (b.yCoord - sender.yCoord);
			double ez = rz + (b.zCoord - sender.zCoord);

			double dx = ex - sx, dy = ey - sy, dz = ez - sz;
			double len = Math.sqrt(dx * dx + dy * dy + dz * dz);
			if(len < 0.05D) continue;
			double ux = dx / len, uy = dy / len, uz = dz / len;

			if(i == 0 && len > 0.35D) {
				sx += ux * 0.26D; sy += uy * 0.26D; sz += uz * 0.26D;
			}
			if(i == segCount - 1 && !targetOmni && len > 0.35D) {
				ex -= ux * 0.26D; ey -= uy * 0.26D; ez -= uz * 0.26D;
			}

			double refX = Math.abs(uy) < 0.99D ? 0.0D : 1.0D;
			double refY = Math.abs(uy) < 0.99D ? 1.0D : 0.0D;
			double refZ = 0.0D;
			double px = uy * refZ - uz * refY;
			double py = uz * refX - ux * refZ;
			double pz = ux * refY - uy * refX;
			double plen = Math.sqrt(px * px + py * py + pz * pz);
			px /= plen; py /= plen; pz /= plen;
			double qx = uy * pz - uz * py;
			double qy = uz * px - ux * pz;
			double qz = ux * py - uy * px;

			drawBeamSquare(sx, sy, sz, ex, ey, ez, px * beamR, py * beamR, pz * beamR, qx * beamR, qy * beamR, qz * beamR,
					0.12F, 0.58F, 1.0F, 0.34F);
		}

		OpenGlHelper.setLightmapTextureCoords(OpenGlHelper.lightmapTexUnit, prevBx, prevBy);
		GL11.glDepthMask(true);
		GL11.glDisable(GL11.GL_BLEND);
		GL11.glEnable(GL11.GL_CULL_FACE);
		GL11.glEnable(GL11.GL_LIGHTING);
		GL11.glEnable(GL11.GL_TEXTURE_2D);
		GL11.glColor4f(1F, 1F, 1F, 1F);
		GL11.glPopMatrix();
	}

	/** 四面围合的正方形方柱光束（CCW 外法线，配合 GL_CULL_FACE 避免前后两面叠色）。 */
	private static void drawBeamSquare(double sx, double sy, double sz, double ex, double ey, double ez,
	                                   double px, double py, double pz, double qx, double qy, double qz,
	                                   float r, float g, float b, float a) {
		double c0x = -px - qx, c0y = -py - qy, c0z = -pz - qz;
		double c1x =  px - qx, c1y =  py - qy, c1z =  pz - qz;
		double c2x =  px + qx, c2y =  py + qy, c2z =  pz + qz;
		double c3x = -px + qx, c3y = -py + qy, c3z = -pz + qz;

		Tessellator t = Tessellator.instance;
		GL11.glColor4f(r, g, b, a);
		t.startDrawingQuads();
		// -q 面
		t.addVertex(sx + c0x, sy + c0y, sz + c0z);
		t.addVertex(sx + c1x, sy + c1y, sz + c1z);
		t.addVertex(ex + c1x, ey + c1y, ez + c1z);
		t.addVertex(ex + c0x, ey + c0y, ez + c0z);
		// +p 面
		t.addVertex(sx + c1x, sy + c1y, sz + c1z);
		t.addVertex(sx + c2x, sy + c2y, sz + c2z);
		t.addVertex(ex + c2x, ey + c2y, ez + c2z);
		t.addVertex(ex + c1x, ey + c1y, ez + c1z);
		// +q 面
		t.addVertex(sx + c2x, sy + c2y, sz + c2z);
		t.addVertex(sx + c3x, sy + c3y, sz + c3z);
		t.addVertex(ex + c3x, ey + c3y, ez + c3z);
		t.addVertex(ex + c2x, ey + c2y, ez + c2z);
		// -p 面
		t.addVertex(sx + c3x, sy + c3y, sz + c3z);
		t.addVertex(sx + c0x, sy + c0y, sz + c0z);
		t.addVertex(ex + c0x, ey + c0y, ez + c0z);
		t.addVertex(ex + c3x, ey + c3y, ez + c3z);
		t.draw();
	}

	private static void applyFacingRotation(ForgeDirection facing) {
		switch(facing) {
			case UP:    break;
			case DOWN:  GL11.glRotatef(180F, 1F, 0F, 0F); break;
			case SOUTH: GL11.glRotatef(90F, 1F, 0F, 0F); break;
			case NORTH: GL11.glRotatef(180F, 0F, 1F, 0F); GL11.glRotatef(90F, 1F, 0F, 0F); break;
			case EAST:  GL11.glRotatef(90F, 0F, 1F, 0F);  GL11.glRotatef(90F, 1F, 0F, 0F); break;
			case WEST:  GL11.glRotatef(-90F, 0F, 1F, 0F); GL11.glRotatef(90F, 1F, 0F, 0F); break;
			default:    break;
		}
	}

	private static float lerpAngle(float a, float b, float t) {
		float d = (b - a) % 360F;
		if(d >= 180F) d -= 360F;
		if(d < -180F) d += 360F;
		return a + d * t;
	}

	private static void drawColoredBox(double x0, double y0, double z0, double x1, double y1, double z1) {
		Tessellator t = Tessellator.instance;
		t.startDrawingQuads();
		t.addVertex(x0, y1, z1); t.addVertex(x1, y1, z1); t.addVertex(x1, y1, z0); t.addVertex(x0, y1, z0);
		t.addVertex(x0, y0, z0); t.addVertex(x1, y0, z0); t.addVertex(x1, y0, z1); t.addVertex(x0, y0, z1);
		t.addVertex(x0, y0, z1); t.addVertex(x1, y0, z1); t.addVertex(x1, y1, z1); t.addVertex(x0, y1, z1);
		t.addVertex(x1, y0, z0); t.addVertex(x0, y0, z0); t.addVertex(x0, y1, z0); t.addVertex(x1, y1, z0);
		t.addVertex(x1, y0, z1); t.addVertex(x1, y0, z0); t.addVertex(x1, y1, z0); t.addVertex(x1, y1, z1);
		t.addVertex(x0, y0, z0); t.addVertex(x0, y0, z1); t.addVertex(x0, y1, z1); t.addVertex(x0, y1, z0);
		t.draw();
	}

	public IItemRenderer getItemRenderer() {
		return new IItemRenderer() {
			@Override public boolean handleRenderType(ItemStack item, ItemRenderType type) { return true; }
			@Override public boolean shouldUseRenderHelper(ItemRenderType type, ItemStack item, ItemRendererHelper helper) { return true; }
			@Override
			public void renderItem(ItemRenderType type, ItemStack item, Object... data) {
				GL11.glPushMatrix();
				if(type == ItemRenderType.INVENTORY) {
					GL11.glTranslated(0.0D, -0.32D, 0.0D);
					GL11.glScalef(1.35F, 1.35F, 1.35F);
				} else if(type == ItemRenderType.EQUIPPED || type == ItemRenderType.EQUIPPED_FIRST_PERSON) {
					GL11.glTranslated(0.5D, 0.25D, 0.5D);
					GL11.glScalef(1.15F, 1.15F, 1.15F);
				} else {
					GL11.glTranslated(0.0D, -0.25D, 0.0D);
				}
				renderProbeModel(false, TileEntityFluidProbe.STATE_IDLE, 35F, 32F);
				GL11.glPopMatrix();
			}
		};
	}
}
