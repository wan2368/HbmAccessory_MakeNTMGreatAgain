package com.makentmgreatagain.client;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.FloatBuffer;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import org.lwjgl.BufferUtils;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL15;

import com.hbm.render.loader.IModelCustomNamed;
import com.makentmgreatagain.MakeNTMGreatAgain;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.IResource;
import net.minecraft.client.resources.IResourceManager;
import net.minecraft.client.resources.IResourceManagerReloadListener;
import net.minecraft.util.ResourceLocation;
import net.minecraftforge.client.model.ModelFormatException;

/**
 * 高性能 OBJ + VBO 加载器（Java 8 / 零正则 / 支持后台 CPU 预解析与资源重载）。
 *
 * <p>HBM 自带的 {@code HFRWavefrontObject} 在解析大型多方块 OBJ（总计 22MB+ / 50 万行）时，
 * 每行都会执行 {@code String.replaceAll}、多个 {@code Pattern.matcher} 与 {@code String.split}，
 * 随后 {@code asVBO()} 又为每个顶点分配多个临时对象与短命数组，首次点开机器栏会在主线程卡顿数秒。</p>
 *
 * <p>本类保留与 {@code HFRWavefrontObjectVBO} 完全一致的坐标系、UV 翻转（{@code 1 - v}）、
 * 法线计算与三缓冲 VBO 绘制逻辑，但：</p>
 * <ul>
 *   <li>纯手写字符流扫描与原生 {@code float[]} 缓冲解析，消除全部正则与千万级临时对象分配（速度提升 10× 以上）；</li>
 *   <li>支持启动阶段后台守护线程预解析 CPU 几何数据，首次切入机器栏或放置机器时 GL 线程仅需毫秒级建 VBO；</li>
 *   <li>分组名采用 {@code HashMap} 索引，{@code renderPart()} 为 O(1) 查找，消除 61×61 组名遍历开销。</li>
 * </ul>
 */
@SideOnly(Side.CLIENT)
public class FastObjModel implements IModelCustomNamed {

	private static final Map<ResourceLocation, CpuModel> CPU_CACHE =
			new ConcurrentHashMap<ResourceLocation, CpuModel>();
	private static final Map<ResourceLocation, FastObjModel> LIVE_MODELS =
			new LinkedHashMap<ResourceLocation, FastObjModel>();
	private static volatile boolean reloadListenerRegistered = false;
	private static volatile boolean preparseStarted = false;

	private ResourceLocation resource;
	private VBOBufferData[] groups = new VBOBufferData[0];
	private final Map<String, Integer> groupByLowerName = new HashMap<String, Integer>();

	private FastObjModel(ResourceLocation resource) {
		this.resource = resource;
	}

	/** 供 ClientProxy 注册资源包重载监听（F3+T 自动释放并重建 VBO）。 */
	public static void registerReloadListener(IResourceManagerReloadListener... extra) {
		if(reloadListenerRegistered) return;
		reloadListenerRegistered = true;
		try {
			net.minecraft.client.resources.IReloadableResourceManager rm =
					(net.minecraft.client.resources.IReloadableResourceManager) Minecraft.getMinecraft().getResourceManager();
			rm.registerReloadListener(new IResourceManagerReloadListener() {
				@Override
				public void onResourceManagerReload(IResourceManager manager) {
					reloadAll();
				}
			});
			if(extra != null) {
				for(IResourceManagerReloadListener l : extra) {
					if(l != null) rm.registerReloadListener(l);
				}
			}
		} catch(Throwable t) {
			MakeNTMGreatAgain.LOG.warn("[FastObj] 注册资源重载监听失败", t);
		}
	}

	/**
	 * 后台守护线程纯 CPU 预解析重型 OBJ 列表（零 OpenGL 调用）。
	 * 在标题界面期间异步完成，避免首次打开创造机器栏时主线程卡顿。
	 */
	public static void preparseAsync(final ResourceLocation... resources) {
		if(preparseStarted || resources == null || resources.length == 0) return;
		preparseStarted = true;
		Thread worker = new Thread(new Runnable() {
			@Override
			public void run() {
				for(ResourceLocation res : resources) {
					if(res == null || CPU_CACHE.containsKey(res)) continue;
					try {
						CpuModel cpu = parseCpu(res);
						if(cpu != null) {
							CPU_CACHE.putIfAbsent(res, cpu);
						}
					} catch(Throwable ignored) {
						// 后台预解析失败时留给主线程按需重读
					}
				}
			}
		}, "MNTM-FastObj-Preparse");
		worker.setDaemon(true);
		worker.setPriority(Thread.MIN_PRIORITY + 1);
		worker.start();
	}

	/** 在 GL 主线程加载或复用指定资源的 VBO 模型。 */
	public static synchronized FastObjModel load(ResourceLocation res) {
		FastObjModel existing = LIVE_MODELS.get(res);
		if(existing != null && existing.groups.length > 0) {
			return existing;
		}
		FastObjModel model = existing != null ? existing : new FastObjModel(res);
		CpuModel cpu = CPU_CACHE.remove(res);
		if(cpu == null) {
			cpu = parseCpu(res);
		}
		model.upload(cpu);
		LIVE_MODELS.put(res, model);
		return model;
	}

	private static synchronized void reloadAll() {
		CPU_CACHE.clear();
		for(Map.Entry<ResourceLocation, FastObjModel> entry : LIVE_MODELS.entrySet()) {
			FastObjModel model = entry.getValue();
			model.destroy();
			try {
				model.upload(parseCpu(entry.getKey()));
			} catch(Throwable t) {
				MakeNTMGreatAgain.LOG.warn("[FastObj] 重载模型失败: " + entry.getKey(), t);
			}
		}
	}

	private synchronized void destroy() {
		for(int i = 0; i < groups.length; i++) {
			VBOBufferData g = groups[i];
			if(g.vertexHandle != 0) GL15.glDeleteBuffers(g.vertexHandle);
			if(g.uvHandle != 0) GL15.glDeleteBuffers(g.uvHandle);
			if(g.normalHandle != 0) GL15.glDeleteBuffers(g.normalHandle);
		}
		groups = new VBOBufferData[0];
		groupByLowerName.clear();
	}

	private void upload(CpuModel cpu) {
		destroy();
		if(cpu == null || cpu.groups.length == 0) return;

		int maxFloats = 0;
		for(int i = 0; i < cpu.groups.length; i++) {
			int vc = cpu.groups[i].vertexCount;
			if(vc * 3 > maxFloats) maxFloats = vc * 3;
		}
		if(maxFloats <= 0) return;

		// 复用同一块临时 Direct FloatBuffer 依次上传各分组，避免上百次 native 堆碎片分配
		FloatBuffer buf = BufferUtils.createFloatBuffer(maxFloats);
		VBOBufferData[] built = new VBOBufferData[cpu.groups.length];

		for(int i = 0; i < cpu.groups.length; i++) {
			CpuGroup cg = cpu.groups[i];
			VBOBufferData data = new VBOBufferData();
			data.name = cg.name;
			data.vertices = cg.vertexCount;

			if(cg.vertexCount > 0) {
				int count3 = cg.vertexCount * 3;

				buf.clear();
				buf.put(cg.verts, 0, count3);
				buf.flip();
				data.vertexHandle = GL15.glGenBuffers();
				GL15.glBindBuffer(GL15.GL_ARRAY_BUFFER, data.vertexHandle);
				GL15.glBufferData(GL15.GL_ARRAY_BUFFER, buf, GL15.GL_STATIC_DRAW);

				buf.clear();
				buf.put(cg.uvs, 0, count3);
				buf.flip();
				data.uvHandle = GL15.glGenBuffers();
				GL15.glBindBuffer(GL15.GL_ARRAY_BUFFER, data.uvHandle);
				GL15.glBufferData(GL15.GL_ARRAY_BUFFER, buf, GL15.GL_STATIC_DRAW);

				buf.clear();
				buf.put(cg.norms, 0, count3);
				buf.flip();
				data.normalHandle = GL15.glGenBuffers();
				GL15.glBindBuffer(GL15.GL_ARRAY_BUFFER, data.normalHandle);
				GL15.glBufferData(GL15.GL_ARRAY_BUFFER, buf, GL15.GL_STATIC_DRAW);

				GL15.glBindBuffer(GL15.GL_ARRAY_BUFFER, 0);
			}

			built[i] = data;
			if(data.name != null && !groupByLowerName.containsKey(data.name.toLowerCase(Locale.ROOT))) {
				groupByLowerName.put(data.name.toLowerCase(Locale.ROOT), Integer.valueOf(i));
			}
		}

		this.groups = built;
	}

	private void renderVBO(VBOBufferData data) {
		if(data.vertices <= 0 || data.vertexHandle == 0) return;

		GL15.glBindBuffer(GL15.GL_ARRAY_BUFFER, data.vertexHandle);
		GL11.glVertexPointer(3, GL11.GL_FLOAT, 0, 0L);

		GL15.glBindBuffer(GL15.GL_ARRAY_BUFFER, data.uvHandle);
		GL11.glTexCoordPointer(3, GL11.GL_FLOAT, 0, 0L);

		GL15.glBindBuffer(GL15.GL_ARRAY_BUFFER, data.normalHandle);
		GL11.glNormalPointer(GL11.GL_FLOAT, 0, 0L);

		GL11.glEnableClientState(GL11.GL_VERTEX_ARRAY);
		GL11.glEnableClientState(GL11.GL_TEXTURE_COORD_ARRAY);
		GL11.glEnableClientState(GL11.GL_NORMAL_ARRAY);

		GL11.glDrawArrays(GL11.GL_TRIANGLES, 0, data.vertices);

		GL11.glDisableClientState(GL11.GL_VERTEX_ARRAY);
		GL11.glDisableClientState(GL11.GL_TEXTURE_COORD_ARRAY);
		GL11.glDisableClientState(GL11.GL_NORMAL_ARRAY);

		GL15.glBindBuffer(GL15.GL_ARRAY_BUFFER, 0);
	}

	@Override
	public String getType() {
		return "obj_vbo";
	}

	@Override
	public void renderAll() {
		for(int i = 0; i < groups.length; i++) {
			renderVBO(groups[i]);
		}
	}

	@Override
	public void renderOnly(String... groupNames) {
		if(groupNames == null) return;
		for(int i = 0; i < groupNames.length; i++) {
			if(groupNames[i] != null) renderPart(groupNames[i]);
		}
	}

	@Override
	public void renderPart(String partName) {
		if(partName == null) return;
		Integer idx = groupByLowerName.get(partName.toLowerCase(Locale.ROOT));
		if(idx != null) {
			renderVBO(groups[idx.intValue()]);
			return;
		}
		for(int i = 0; i < groups.length; i++) {
			if(groups[i].name != null && groups[i].name.equalsIgnoreCase(partName)) {
				renderVBO(groups[i]);
			}
		}
	}

	@Override
	public void renderAllExcept(String... excludedGroupNames) {
		for(int i = 0; i < groups.length; i++) {
			boolean skip = false;
			if(excludedGroupNames != null) {
				for(int j = 0; j < excludedGroupNames.length; j++) {
					if(groups[i].name != null && groups[i].name.equalsIgnoreCase(excludedGroupNames[j])) {
						skip = true;
						break;
					}
				}
			}
			if(!skip) {
				renderVBO(groups[i]);
			}
		}
	}

	@Override
	public List<String> getPartNames() {
		List<String> names = new ArrayList<String>(groups.length);
		for(int i = 0; i < groups.length; i++) {
			names.add(groups[i].name);
		}
		return names;
	}

	// ==================== 零正则 OBJ 流式 CPU 解析器 ====================

	private static CpuModel parseCpu(ResourceLocation resource) {
		IResource res;
		InputStream raw = null;
		BufferedReader reader = null;
		try {
			res = Minecraft.getMinecraft().getResourceManager().getResource(resource);
			raw = res.getInputStream();
			reader = new BufferedReader(new InputStreamReader(raw, StandardCharsets.UTF_8), 65536);
			return parseStream(reader, resource.toString());
		} catch(IOException e) {
			throw new ModelFormatException("IO Exception reading model format: " + resource, e);
		} finally {
			if(reader != null) {
				try { reader.close(); } catch(IOException ignored) { }
			} else if(raw != null) {
				try { raw.close(); } catch(IOException ignored) { }
			}
		}
	}

	private static CpuModel parseStream(BufferedReader reader, String fileName) throws IOException {
		FloatList vPool = new FloatList(4096);
		FloatList vtPool = new FloatList(4096);
		FloatList vnPool = new FloatList(4096);

		List<GroupBuilder> builtGroups = new ArrayList<GroupBuilder>(16);
		Map<String, GroupBuilder> groupLookup = new HashMap<String, GroupBuilder>();
		GroupBuilder current = null;

		int[] fv = new int[16];
		int[] fvt = new int[16];
		int[] fvn = new int[16];

		String line;
		while((line = reader.readLine()) != null) {
			int len = line.length();
			int s = 0;
			while(s < len && line.charAt(s) <= ' ') s++;
			if(s >= len) continue;
			char c0 = line.charAt(s);
			if(c0 == '#') continue;

			int e = len;
			while(e > s && line.charAt(e - 1) <= ' ') e--;

			if(c0 == 'v') {
				if(s + 1 >= e) continue;
				char c1 = line.charAt(s + 1);
				if(c1 <= ' ') {
					// v x y [z]
					int p = skipSpaces(line, s + 2, e);
					int end0 = nextSpace(line, p, e);
					float x = parseFloatFast(line, p, end0);
					p = skipSpaces(line, end0, e);
					int end1 = nextSpace(line, p, e);
					float y = parseFloatFast(line, p, end1);
					p = skipSpaces(line, end1, e);
					float z = 0.0F;
					if(p < e) {
						int end2 = nextSpace(line, p, e);
						z = parseFloatFast(line, p, end2);
					}
					vPool.add3(x, y, z);
				} else if(c1 == 't' && s + 2 < e && line.charAt(s + 2) <= ' ') {
					// vt u v [w] (与 HFRWavefrontObject 一致：V 坐标取 1 - v)
					int p = skipSpaces(line, s + 3, e);
					int end0 = nextSpace(line, p, e);
					float u = parseFloatFast(line, p, end0);
					p = skipSpaces(line, end0, e);
					int end1 = nextSpace(line, p, e);
					float v = 1.0F - parseFloatFast(line, p, end1);
					p = skipSpaces(line, end1, e);
					float w = 0.0F;
					if(p < e) {
						int end2 = nextSpace(line, p, e);
						w = parseFloatFast(line, p, end2);
					}
					vtPool.add3(u, v, w);
				} else if(c1 == 'n' && s + 2 < e && line.charAt(s + 2) <= ' ') {
					// vn nx ny nz
					int p = skipSpaces(line, s + 3, e);
					int end0 = nextSpace(line, p, e);
					float nx = parseFloatFast(line, p, end0);
					p = skipSpaces(line, end0, e);
					int end1 = nextSpace(line, p, e);
					float ny = parseFloatFast(line, p, end1);
					p = skipSpaces(line, end1, e);
					int end2 = nextSpace(line, p, e);
					float nz = parseFloatFast(line, p, end2);
					vnPool.add3(nx, ny, nz);
				}
			} else if(c0 == 'f' && s + 1 < e && line.charAt(s + 1) <= ' ') {
				if(current == null) {
					current = new GroupBuilder("Default");
					builtGroups.add(current);
					groupLookup.put("Default", current);
				}

				int p = skipSpaces(line, s + 2, e);
				int nVerts = 0;
				int vCount = vPool.size / 3;
				int vtCount = vtPool.size / 3;
				int vnCount = vnPool.size / 3;

				while(p < e) {
					int tokEnd = nextSpace(line, p, e);
					if(nVerts >= fv.length) {
						int nextCap = fv.length * 2;
						fv = Arrays.copyOf(fv, nextCap);
						fvt = Arrays.copyOf(fvt, nextCap);
						fvn = Arrays.copyOf(fvn, nextCap);
					}

					int sl1 = indexOfChar(line, '/', p, tokEnd);
					if(sl1 < 0) {
						fv[nVerts] = resolveIndex(parseIntFast(line, p, tokEnd), vCount);
						fvt[nVerts] = -1;
						fvn[nVerts] = -1;
					} else {
						fv[nVerts] = resolveIndex(parseIntFast(line, p, sl1), vCount);
						int sl2 = indexOfChar(line, '/', sl1 + 1, tokEnd);
						if(sl2 < 0) {
							fvt[nVerts] = (sl1 + 1 < tokEnd) ? resolveIndex(parseIntFast(line, sl1 + 1, tokEnd), vtCount) : -1;
							fvn[nVerts] = -1;
						} else {
							fvt[nVerts] = (sl1 + 1 < sl2) ? resolveIndex(parseIntFast(line, sl1 + 1, sl2), vtCount) : -1;
							fvn[nVerts] = (sl2 + 1 < tokEnd) ? resolveIndex(parseIntFast(line, sl2 + 1, tokEnd), vnCount) : -1;
						}
					}
					nVerts++;
					p = skipSpaces(line, tokEnd, e);
				}

				if(nVerts < 3) continue;

				// 无 vn 时预先算出三角面法线兜底
				float fnx = 0.0F, fny = 1.0F, fnz = 0.0F;
				boolean needFaceNormal = (fvn[0] < 0);
				if(needFaceNormal) {
					int i0 = fv[0] * 3, i1 = fv[1] * 3, i2 = fv[2] * 3;
					float ax = vPool.data[i1] - vPool.data[i0];
					float ay = vPool.data[i1 + 1] - vPool.data[i0 + 1];
					float az = vPool.data[i1 + 2] - vPool.data[i0 + 2];
					float bx = vPool.data[i2] - vPool.data[i0];
					float by = vPool.data[i2 + 1] - vPool.data[i0 + 1];
					float bz = vPool.data[i2 + 2] - vPool.data[i0 + 2];
					fnx = ay * bz - az * by;
					fny = az * bx - ax * bz;
					fnz = ax * by - ay * bx;
					float mag = (float) Math.sqrt(fnx * fnx + fny * fny + fnz * fnz);
					if(mag > 1.0E-6F) {
						fnx /= mag; fny /= mag; fnz /= mag;
					} else {
						fnx = 0.0F; fny = 1.0F; fnz = 0.0F;
					}
				}

				for(int k = 1; k + 1 < nVerts; k++) {
					emitVertex(current, fv[0], fvt[0], fvn[0], vPool, vtPool, vnPool, fnx, fny, fnz);
					emitVertex(current, fv[k], fvt[k], fvn[k], vPool, vtPool, vnPool, fnx, fny, fnz);
					emitVertex(current, fv[k + 1], fvt[k + 1], fvn[k + 1], vPool, vtPool, vnPool, fnx, fny, fnz);
					current.vertexCount += 3;
				}
			} else if((c0 == 'g' || c0 == 'o') && s + 1 < e && line.charAt(s + 1) <= ' ') {
				int p = skipSpaces(line, s + 2, e);
				if(p < e) {
					String gName = line.substring(p, e);
					GroupBuilder existing = groupLookup.get(gName);
					if(existing != null) {
						current = existing;
					} else {
						current = new GroupBuilder(gName);
						builtGroups.add(current);
						groupLookup.put(gName, current);
					}
				}
			}
		}

		if(builtGroups.isEmpty()) {
			throw new ModelFormatException("No geometry groups found in OBJ: " + fileName);
		}

		CpuGroup[] out = new CpuGroup[builtGroups.size()];
		for(int i = 0; i < builtGroups.size(); i++) {
			GroupBuilder gb = builtGroups.get(i);
			int len3 = gb.vertexCount * 3;
			out[i] = new CpuGroup(
					gb.name,
					Arrays.copyOf(gb.verts.data, len3),
					Arrays.copyOf(gb.uvs.data, len3),
					Arrays.copyOf(gb.norms.data, len3),
					gb.vertexCount);
		}
		return new CpuModel(out);
	}

	private static void emitVertex(GroupBuilder g, int vi, int vti, int vni,
			FloatList vPool, FloatList vtPool, FloatList vnPool,
			float fnx, float fny, float fnz) {
		if(vi >= 0 && vi * 3 + 2 < vPool.size) {
			int o = vi * 3;
			g.verts.add3(vPool.data[o], vPool.data[o + 1], vPool.data[o + 2]);
		} else {
			g.verts.add3(0.0F, 0.0F, 0.0F);
		}

		if(vti >= 0 && vti * 3 + 2 < vtPool.size) {
			int o = vti * 3;
			g.uvs.add3(vtPool.data[o], vtPool.data[o + 1], vtPool.data[o + 2]);
		} else {
			g.uvs.add3(0.0F, 0.0F, 0.0F);
		}

		if(vni >= 0 && vni * 3 + 2 < vnPool.size) {
			int o = vni * 3;
			g.norms.add3(vnPool.data[o], vnPool.data[o + 1], vnPool.data[o + 2]);
		} else {
			g.norms.add3(fnx, fny, fnz);
		}
	}

	private static int resolveIndex(int raw, int count) {
		return raw > 0 ? (raw - 1) : (raw < 0 ? (count + raw) : -1);
	}

	private static int skipSpaces(String s, int i, int end) {
		while(i < end && s.charAt(i) <= ' ') i++;
		return i;
	}

	private static int nextSpace(String s, int i, int end) {
		while(i < end && s.charAt(i) > ' ') i++;
		return i;
	}

	private static int indexOfChar(String s, char ch, int start, int end) {
		for(int i = start; i < end; i++) {
			if(s.charAt(i) == ch) return i;
		}
		return -1;
	}

	private static int parseIntFast(String s, int start, int end) {
		boolean neg = false;
		int i = start;
		if(i < end) {
			char c = s.charAt(i);
			if(c == '-') { neg = true; i++; }
			else if(c == '+') { i++; }
		}
		int val = 0;
		while(i < end) {
			char c = s.charAt(i++);
			if(c >= '0' && c <= '9') {
				val = val * 10 + (c - '0');
			} else {
				return Integer.parseInt(s.substring(start, end));
			}
		}
		return neg ? -val : val;
	}

	private static float parseFloatFast(String s, int start, int end) {
		if(start >= end) return 0.0F;
		int i = start;
		boolean neg = false;
		char c = s.charAt(i);
		if(c == '-') { neg = true; i++; }
		else if(c == '+') { i++; }

		long mantissa = 0L;
		int fracDigits = 0;
		boolean seenDot = false;
		int digits = 0;

		while(i < end) {
			c = s.charAt(i++);
			if(c >= '0' && c <= '9') {
				if(digits < 15) {
					mantissa = mantissa * 10L + (c - '0');
					if(seenDot) fracDigits++;
				}
				digits++;
			} else if(c == '.' && !seenDot) {
				seenDot = true;
			} else {
				return Float.parseFloat(s.substring(start, end));
			}
		}

		if(digits > 15 || fracDigits >= POW10.length) {
			return Float.parseFloat(s.substring(start, end));
		}
		double d = mantissa / POW10[fracDigits];
		return (float) (neg ? -d : d);
	}

	private static final double[] POW10 = {
			1.0D, 10.0D, 100.0D, 1000.0D, 10000.0D, 100000.0D,
			1000000.0D, 10000000.0D, 100000000.0D, 1000000000.0D,
			10000000000.0D, 100000000000.0D, 1000000000000.0D
	};

	private static final class FloatList {
		float[] data;
		int size;

		FloatList(int initialCapacity) {
			this.data = new float[Math.max(16, initialCapacity)];
		}

		void add3(float a, float b, float c) {
			if(size + 3 > data.length) {
				data = Arrays.copyOf(data, Math.max(data.length * 2, size + 3));
			}
			data[size++] = a;
			data[size++] = b;
			data[size++] = c;
		}
	}

	private static final class GroupBuilder {
		final String name;
		final FloatList verts = new FloatList(384);
		final FloatList uvs = new FloatList(384);
		final FloatList norms = new FloatList(384);
		int vertexCount = 0;

		GroupBuilder(String name) {
			this.name = name;
		}
	}

	private static final class CpuGroup {
		final String name;
		final float[] verts;
		final float[] uvs;
		final float[] norms;
		final int vertexCount;

		CpuGroup(String name, float[] verts, float[] uvs, float[] norms, int vertexCount) {
			this.name = name;
			this.verts = verts;
			this.uvs = uvs;
			this.norms = norms;
			this.vertexCount = vertexCount;
		}
	}

	private static final class CpuModel {
		final CpuGroup[] groups;

		CpuModel(CpuGroup[] groups) {
			this.groups = groups;
		}
	}

	private static final class VBOBufferData {
		String name;
		int vertices;
		int vertexHandle;
		int uvHandle;
		int normalHandle;
	}
}
