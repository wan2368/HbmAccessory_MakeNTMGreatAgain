package com.makentmgreatagain.client;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import org.lwjgl.opengl.GL11;

import com.makentmgreatagain.items.ItemAtomicLinker;
import com.makentmgreatagain.tileentity.TileEntityAtomicProbe;
import com.makentmgreatagain.tileentity.TileEntityFluidProbe;

import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.OpenGlHelper;
import net.minecraft.client.renderer.Tessellator;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.item.ItemStack;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.world.World;
import net.minecraftforge.client.event.RenderWorldLastEvent;

/**
 * 投送探头世界视觉渲染器（客户端）：
 * <ul>
 *   <li>GUI 连接列表点击目标时的 3 秒标红闪烁高亮；</li>
 *   <li>手持探头绑定器处于「调试模式」时，穿墙绘制渲染距离内所有物品/流体探头的连接折线（自动沿中继节点折线连接）。</li>
 * </ul>
 */
@SideOnly(Side.CLIENT)
public class ProbeHighlightRenderer {

	private static boolean active = false;
	private static int targetDim;
	private static int targetX, targetY, targetZ;
	private static long startMs;
	private static long expireMs;

	public static void highlight(int dim, int x, int y, int z, long durationMs) {
		long now = Minecraft.getSystemTime();
		targetDim = dim;
		targetX = x;
		targetY = y;
		targetZ = z;
		startMs = now;
		expireMs = now + Math.max(500L, durationMs);
		active = true;
	}

	@SubscribeEvent
	public void onRenderWorldLast(RenderWorldLastEvent event) {
		Minecraft mc = Minecraft.getMinecraft();
		if(mc.theWorld == null || mc.renderViewEntity == null) {
			active = false;
			return;
		}

		EntityLivingBase cam = mc.renderViewEntity;
		double cx = cam.lastTickPosX + (cam.posX - cam.lastTickPosX) * event.partialTicks;
		double cy = cam.lastTickPosY + (cam.posY - cam.lastTickPosY) * event.partialTicks;
		double cz = cam.lastTickPosZ + (cam.posZ - cam.lastTickPosZ) * event.partialTicks;

		// 1. 调试模式：手持绑定器且模式为 MODE_DEBUG 时穿墙绘制探头直连线
		if(mc.thePlayer != null) {
			ItemStack held = mc.thePlayer.getHeldItem();
			if(held != null && held.getItem() instanceof ItemAtomicLinker
					&& ItemAtomicLinker.getMode(held) == ItemAtomicLinker.MODE_DEBUG) {
				renderDebugConnections(mc, held, cx, cy, cz);
			}
		}

		// 2. 目标格标红闪烁高亮
		if(!active) return;
		long now = Minecraft.getSystemTime();
		if(now >= expireMs || mc.theWorld.provider.dimensionId != targetDim) {
			active = false;
			return;
		}

		double elapsed = (now - startMs) * 0.001D;
		double remain = (expireMs - now) * 0.001D;
		float pulse = 0.45F + 0.55F * (float) (0.5D + 0.5D * Math.sin(elapsed * 18.0D));
		float fade = remain < 0.4D ? (float) (remain / 0.4D) : 1.0F;
		float fillAlpha = 0.34F * pulse * fade;
		float lineAlpha = 0.95F * pulse * fade;

		double x0 = targetX - cx - 0.01D;
		double y0 = targetY - cy - 0.01D;
		double z0 = targetZ - cz - 0.01D;
		double x1 = targetX - cx + 1.01D;
		double y1 = targetY - cy + 1.01D;
		double z1 = targetZ - cz + 1.01D;

		GL11.glPushAttrib(GL11.GL_ALL_ATTRIB_BITS);
		GL11.glPushMatrix();
		GL11.glDisable(GL11.GL_TEXTURE_2D);
		GL11.glDisable(GL11.GL_LIGHTING);
		GL11.glDisable(GL11.GL_DEPTH_TEST);
		GL11.glDisable(GL11.GL_CULL_FACE);
		GL11.glDepthMask(false);
		GL11.glEnable(GL11.GL_BLEND);
		OpenGlHelper.glBlendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA, 1, 0);

		Tessellator t = Tessellator.instance;
		t.startDrawingQuads();
		t.setColorRGBA_F(1.0F, 0.12F, 0.12F, fillAlpha);
		t.addVertex(x0, y0, z0); t.addVertex(x1, y0, z0); t.addVertex(x1, y0, z1); t.addVertex(x0, y0, z1);
		t.addVertex(x0, y1, z1); t.addVertex(x1, y1, z1); t.addVertex(x1, y1, z0); t.addVertex(x0, y1, z0);
		t.addVertex(x0, y0, z0); t.addVertex(x0, y1, z0); t.addVertex(x1, y1, z0); t.addVertex(x1, y0, z0);
		t.addVertex(x1, y0, z1); t.addVertex(x1, y1, z1); t.addVertex(x0, y1, z1); t.addVertex(x0, y0, z1);
		t.addVertex(x0, y0, z1); t.addVertex(x0, y1, z1); t.addVertex(x0, y1, z0); t.addVertex(x0, y0, z0);
		t.addVertex(x1, y0, z0); t.addVertex(x1, y1, z0); t.addVertex(x1, y1, z1); t.addVertex(x1, y0, z1);
		t.draw();

		GL11.glLineWidth(2.5F);
		t.startDrawing(GL11.GL_LINES);
		t.setColorRGBA_F(1.0F, 0.2F, 0.2F, lineAlpha);
		drawBoxEdges(t, x0, y0, z0, x1, y1, z1);
		t.draw();

		GL11.glPopMatrix();
		GL11.glPopAttrib();
		GL11.glColor4f(1F, 1F, 1F, 1F);
	}

	/** 调试模式：穿墙绘制探头直连线（不经过中继节点，流体=半透明淡蓝，物品=半透明淡棕）；支持右键单探头聚焦过滤。 */
	private void renderDebugConnections(Minecraft mc, ItemStack held, double cx, double cy, double cz) {
		World world = mc.theWorld;
		int dim = world.provider.dimensionId;
		int[] focus = ItemAtomicLinker.hasDebugFocus(held, dim) ? ItemAtomicLinker.getDebugFocus(held) : null;

		double maxDist = (mc.gameSettings.renderDistanceChunks + 1) * 16.0D;
		double maxDistSq = maxDist * maxDist;

		List<int[]> itemLines = new ArrayList<int[]>();
		List<int[]> fluidLines = new ArrayList<int[]>();
		Set<Long> itemProbeBoxes = new HashSet<Long>();
		Set<Long> fluidProbeBoxes = new HashSet<Long>();

		// 按渲染距离内已加载区块的 chunkTileEntityMap 扫描，避免每帧拷贝全图 loadedTileEntityList
		int camCx = ((int) Math.floor(cx)) >> 4;
		int camCz = ((int) Math.floor(cz)) >> 4;
		int cRad = Math.min(16, Math.max(2, mc.gameSettings.renderDistanceChunks + 1));
		for(int chx = camCx - cRad; chx <= camCx + cRad; chx++) {
			for(int chz = camCz - cRad; chz <= camCz + cRad; chz++) {
				if(!world.blockExists(chx << 4, 64, chz << 4)) continue;
				net.minecraft.world.chunk.Chunk ch = world.getChunkFromChunkCoords(chx, chz);
				if(ch == null || ch.chunkTileEntityMap == null || ch.chunkTileEntityMap.isEmpty()) continue;
				for(Object obj : ch.chunkTileEntityMap.values()) {
					if(!(obj instanceof TileEntity)) continue;
					TileEntity te = (TileEntity) obj;
					if(te.isInvalid()) continue;

					if(te instanceof TileEntityAtomicProbe) {
						TileEntityAtomicProbe probe = (TileEntityAtomicProbe) te;
						if(probe.isReceiver || probe.targets.isEmpty()) continue;
						boolean senderFocused = focus != null
								&& probe.xCoord == focus[0] && probe.yCoord == focus[1] && probe.zCoord == focus[2];
						if(focus == null && distSq(probe.xCoord + 0.5D, probe.yCoord + 0.5D, probe.zCoord + 0.5D, cx, cy, cz) > maxDistSq) continue;

						for(int[] tgt : probe.targets) {
							if(tgt == null || tgt.length < 3) continue;
							if(focus != null && !senderFocused
									&& !(tgt[0] == focus[0] && tgt[1] == focus[1] && tgt[2] == focus[2])) {
								continue;
							}
							itemLines.add(new int[] { probe.xCoord, probe.yCoord, probe.zCoord, tgt[0], tgt[1], tgt[2] });
							itemProbeBoxes.add(packPos(probe.xCoord, probe.yCoord, probe.zCoord));
							itemProbeBoxes.add(packPos(tgt[0], tgt[1], tgt[2]));
						}
					} else if(te instanceof TileEntityFluidProbe) {
						TileEntityFluidProbe probe = (TileEntityFluidProbe) te;
						if(probe.isReceiver || probe.targets.isEmpty()) continue;
						boolean senderFocused = focus != null
								&& probe.xCoord == focus[0] && probe.yCoord == focus[1] && probe.zCoord == focus[2];
						if(focus == null && distSq(probe.xCoord + 0.5D, probe.yCoord + 0.5D, probe.zCoord + 0.5D, cx, cy, cz) > maxDistSq) continue;

						for(int[] tgt : probe.targets) {
							if(tgt == null || tgt.length < 3) continue;
							if(focus != null && !senderFocused
									&& !(tgt[0] == focus[0] && tgt[1] == focus[1] && tgt[2] == focus[2])) {
								continue;
							}
							fluidLines.add(new int[] { probe.xCoord, probe.yCoord, probe.zCoord, tgt[0], tgt[1], tgt[2] });
							fluidProbeBoxes.add(packPos(probe.xCoord, probe.yCoord, probe.zCoord));
							fluidProbeBoxes.add(packPos(tgt[0], tgt[1], tgt[2]));
						}
					}
				}
			}
		}

		if(itemLines.isEmpty() && fluidLines.isEmpty() && focus == null) return;

		GL11.glPushAttrib(GL11.GL_ALL_ATTRIB_BITS);
		GL11.glPushMatrix();
		GL11.glDisable(GL11.GL_TEXTURE_2D);
		GL11.glDisable(GL11.GL_LIGHTING);
		GL11.glDisable(GL11.GL_DEPTH_TEST);
		GL11.glDisable(GL11.GL_CULL_FACE);
		GL11.glDepthMask(false);
		GL11.glEnable(GL11.GL_BLEND);
		GL11.glEnable(GL11.GL_LINE_SMOOTH);
		OpenGlHelper.glBlendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA, 1, 0);

		Tessellator t = Tessellator.instance;

		// 1. 物品探头：半透明淡棕色细线（探头直连探头）
		if(!itemLines.isEmpty()) {
			GL11.glLineWidth(1.5F);
			t.startDrawing(GL11.GL_LINES);
			t.setColorRGBA_F(0.84F, 0.64F, 0.42F, 0.65F);
			for(int[] seg : itemLines) {
				t.addVertex(seg[0] + 0.5D - cx, seg[1] + 0.5D - cy, seg[2] + 0.5D - cz);
				t.addVertex(seg[3] + 0.5D - cx, seg[4] + 0.5D - cy, seg[5] + 0.5D - cz);
			}
			t.draw();

			GL11.glLineWidth(1.0F);
			t.startDrawing(GL11.GL_LINES);
			t.setColorRGBA_F(0.84F, 0.64F, 0.42F, 0.35F);
			for(long packed : itemProbeBoxes) {
				drawBlockOutline(t, packed, cx, cy, cz);
			}
			t.draw();
		}

		// 2. 流体探头：半透明淡蓝色细线（探头直连探头）
		if(!fluidLines.isEmpty()) {
			GL11.glLineWidth(1.5F);
			t.startDrawing(GL11.GL_LINES);
			t.setColorRGBA_F(0.45F, 0.82F, 1.0F, 0.65F);
			for(int[] seg : fluidLines) {
				t.addVertex(seg[0] + 0.5D - cx, seg[1] + 0.5D - cy, seg[2] + 0.5D - cz);
				t.addVertex(seg[3] + 0.5D - cx, seg[4] + 0.5D - cy, seg[5] + 0.5D - cz);
			}
			t.draw();

			GL11.glLineWidth(1.0F);
			t.startDrawing(GL11.GL_LINES);
			t.setColorRGBA_F(0.45F, 0.82F, 1.0F, 0.35F);
			for(long packed : fluidProbeBoxes) {
				drawBlockOutline(t, packed, cx, cy, cz);
			}
			t.draw();
		}

		// 3. 若处于单探头聚焦状态，用高亮白框标出当前聚焦的探头
		if(focus != null) {
			GL11.glLineWidth(2.0F);
			t.startDrawing(GL11.GL_LINES);
			t.setColorRGBA_F(1.0F, 1.0F, 1.0F, 0.85F);
			drawBoxEdges(t,
					focus[0] - cx - 0.01D, focus[1] - cy - 0.01D, focus[2] - cz - 0.01D,
					focus[0] + 1.01D - cx, focus[1] + 1.01D - cy, focus[2] + 1.01D - cz);
			t.draw();
		}

		GL11.glPopMatrix();
		GL11.glPopAttrib();
		GL11.glColor4f(1F, 1F, 1F, 1F);
	}

	private static void drawBlockOutline(Tessellator t, long packed, double cx, double cy, double cz) {
		int x = (int) (packed >> 38);
		int y = (int) ((packed << 26) >> 52);
		int z = (int) ((packed << 38) >> 38);
		drawBoxEdges(t, x - cx, y - cy, z - cz, x + 1.0D - cx, y + 1.0D - cy, z + 1.0D - cz);
	}

	private static void drawBoxEdges(Tessellator t, double x0, double y0, double z0, double x1, double y1, double z1) {
		t.addVertex(x0, y0, z0); t.addVertex(x1, y0, z0);
		t.addVertex(x1, y0, z0); t.addVertex(x1, y0, z1);
		t.addVertex(x1, y0, z1); t.addVertex(x0, y0, z1);
		t.addVertex(x0, y0, z1); t.addVertex(x0, y0, z0);
		t.addVertex(x0, y1, z0); t.addVertex(x1, y1, z0);
		t.addVertex(x1, y1, z0); t.addVertex(x1, y1, z1);
		t.addVertex(x1, y1, z1); t.addVertex(x0, y1, z1);
		t.addVertex(x0, y1, z1); t.addVertex(x0, y1, z0);
		t.addVertex(x0, y0, z0); t.addVertex(x0, y1, z0);
		t.addVertex(x1, y0, z0); t.addVertex(x1, y1, z0);
		t.addVertex(x1, y0, z1); t.addVertex(x1, y1, z1);
		t.addVertex(x0, y0, z1); t.addVertex(x0, y1, z1);
	}

	private static long packPos(int x, int y, int z) {
		return (((long) x & 0x3FFFFFFL) << 38) | (((long) y & 0xFFFL) << 26) | ((long) z & 0x3FFFFFFL);
	}

	private static double distSq(double x1, double y1, double z1, double x2, double y2, double z2) {
		double dx = x1 - x2;
		double dy = y1 - y2;
		double dz = z1 - z2;
		return dx * dx + dy * dy + dz * dz;
	}
}
