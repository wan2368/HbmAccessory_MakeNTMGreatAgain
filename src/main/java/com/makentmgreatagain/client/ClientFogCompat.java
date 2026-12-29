package com.makentmgreatagain.client;

import java.lang.reflect.Method;

import org.lwjgl.opengl.GL11;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;

/**
 * OpenGL 雾效兼容层（兼容原版 Forge、OptiFine 与 Angelica 2.x OpenGL Core Profile）。
 *
 * <p>在 Angelica 2.x Core Profile 下，固定管线 {@code GL11.glFogi}/{@code glFogf} 函数指针可能为空，
 * 直接调用会抛出 {@code IllegalStateException: Function is not supported}。
 * 本类优先探测并转发至 Angelica {@code GLStateManager}；若不可用则安全尝试 {@code GL11} 并在首次不支持时自动熔断，
 * 确保任意渲染器下永不崩溃。</p>
 */
@SideOnly(Side.CLIENT)
public final class ClientFogCompat {

	private static boolean probed = false;
	private static Method angelicaFogi;
	private static Method angelicaFogf;
	private static boolean legacyFogUnsupported = false;

	private ClientFogCompat() {}

	private static void ensureProbed() {
		if(probed) return;
		probed = true;
		try {
			Class<?> glsm = Class.forName("com.gtnewhorizons.angelica.glsm.GLStateManager");
			angelicaFogi = findStaticMethod(glsm, "glFogi", int.class, int.class);
			angelicaFogf = findStaticMethod(glsm, "glFogf", int.class, float.class);
		} catch(Throwable ignored) {
			angelicaFogi = null;
			angelicaFogf = null;
		}
	}

	private static Method findStaticMethod(Class<?> cls, String name, Class<?>... params) {
		try {
			return cls.getMethod(name, params);
		} catch(Throwable ignored) {
			return null;
		}
	}

	/** 兼容设置整数雾参数（如 GL_FOG_MODE 或 NV_fog_distance）。返回 true 表示调用生效。 */
	public static boolean glFogi(int pname, int param) {
		ensureProbed();
		if(angelicaFogi != null) {
			try {
				angelicaFogi.invoke(null, Integer.valueOf(pname), Integer.valueOf(param));
				return true;
			} catch(Throwable ignored) {
				angelicaFogi = null;
			}
		}
		if(legacyFogUnsupported) return false;
		try {
			GL11.glFogi(pname, param);
			return true;
		} catch(IllegalStateException e) {
			legacyFogUnsupported = true;
			return false;
		} catch(UnsatisfiedLinkError e) {
			legacyFogUnsupported = true;
			return false;
		}
	}

	/** 兼容设置浮点雾参数（如 GL_FOG_START / GL_FOG_END / GL_FOG_DENSITY）。返回 true 表示调用生效。 */
	public static boolean glFogf(int pname, float param) {
		ensureProbed();
		if(angelicaFogf != null) {
			try {
				angelicaFogf.invoke(null, Integer.valueOf(pname), Float.valueOf(param));
				return true;
			} catch(Throwable ignored) {
				angelicaFogf = null;
			}
		}
		if(legacyFogUnsupported) return false;
		try {
			GL11.glFogf(pname, param);
			return true;
		} catch(IllegalStateException e) {
			legacyFogUnsupported = true;
			return false;
		} catch(UnsatisfiedLinkError e) {
			legacyFogUnsupported = true;
			return false;
		}
	}

	/** 一键安全设置线性雾（GL_LINEAR + start + end）。返回 true 表示线性雾调用生效。 */
	public static boolean setLinearFog(float start, float end) {
		boolean ok = glFogi(GL11.GL_FOG_MODE, GL11.GL_LINEAR);
		if(!ok) return false;
		glFogf(GL11.GL_FOG_START, start);
		glFogf(GL11.GL_FOG_END, end);
		return true;
	}

	/** 当前渲染后端是否不支持直接设置线性雾（可用于触发 Forge FogDensity 兜底）。 */
	public static boolean isDirectFogUnavailable() {
		ensureProbed();
		return angelicaFogi == null && legacyFogUnsupported;
	}
}
