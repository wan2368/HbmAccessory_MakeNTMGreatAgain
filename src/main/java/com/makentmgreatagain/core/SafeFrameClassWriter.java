package com.makentmgreatagain.core;

import java.io.InputStream;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.Opcodes;

/**
 * 零类加载（No-ClassLoading）安全 {@link ClassWriter}：
 *
 * <p>标准 ASM {@code COMPUTE_FRAMES} 的 {@code getCommonSuperClass} 会调用 {@code Class.forName}，
 * 在 Coremod 转换期极易触发循环类加载、提前加载客户端专属类（独立服 {@code NoClassDefFoundError}），
 * 或因异常回退 {@code java/lang/Object} 导致 Java 8 {@code VerifyError}。
 * 本类仅通过 {@link ClassLoader#getResourceAsStream} 只读解析目标类头部的继承链，全程零类加载与零静态初始化。</p>
 */
final class SafeFrameClassWriter extends ClassWriter {

	private static final class TypeMeta {
		final String superName;
		final boolean isInterface;
		final String[] interfaces;

		TypeMeta(String superName, boolean isInterface, String[] interfaces) {
			this.superName = superName;
			this.isInterface = isInterface;
			this.interfaces = interfaces != null ? interfaces : new String[0];
		}
	}

	private static final TypeMeta MISSING = new TypeMeta("java/lang/Object", false, new String[0]);
	private static final Map<String, TypeMeta> META_CACHE = new HashMap<String, TypeMeta>();

	SafeFrameClassWriter(ClassReader reader) {
		super(reader, ClassWriter.COMPUTE_FRAMES);
	}

	@Override
	protected String getCommonSuperClass(String type1, String type2) {
		if(type1 == null || type2 == null) return "java/lang/Object";
		if(type1.equals(type2)) return type1;
		if("java/lang/Object".equals(type1) || "java/lang/Object".equals(type2)) return "java/lang/Object";

		try {
			if(isAssignableFrom(type1, type2)) return type1;
			if(isAssignableFrom(type2, type1)) return type2;

			TypeMeta m1 = getMeta(type1);
			TypeMeta m2 = getMeta(type2);
			if(m1.isInterface || m2.isInterface) {
				return "java/lang/Object";
			}

			Set<String> ancestors = new HashSet<String>();
			String cur = type1;
			int guard = 0;
			while(cur != null && guard++ < 64) {
				ancestors.add(cur);
				if("java/lang/Object".equals(cur)) break;
				cur = getMeta(cur).superName;
			}

			cur = type2;
			guard = 0;
			while(cur != null && guard++ < 64) {
				if(ancestors.contains(cur)) return cur;
				if("java/lang/Object".equals(cur)) break;
				cur = getMeta(cur).superName;
			}
		} catch(Throwable ignored) {}

		return "java/lang/Object";
	}

	private static boolean isAssignableFrom(String target, String candidate) {
		if(target.equals(candidate)) return true;
		if("java/lang/Object".equals(target)) return true;

		Set<String> visited = new HashSet<String>();
		return checkAssignable(target, candidate, visited, 0);
	}

	private static boolean checkAssignable(String target, String cur, Set<String> visited, int depth) {
		if(cur == null || depth > 48 || !visited.add(cur)) return false;
		if(target.equals(cur)) return true;
		if("java/lang/Object".equals(cur)) return false;
		TypeMeta meta = getMeta(cur);
		if(meta.superName != null && checkAssignable(target, meta.superName, visited, depth + 1)) {
			return true;
		}
		for(int i = 0; i < meta.interfaces.length; i++) {
			if(checkAssignable(target, meta.interfaces[i], visited, depth + 1)) {
				return true;
			}
		}
		return false;
	}

	private static TypeMeta getMeta(String internalName) {
		synchronized(META_CACHE) {
			TypeMeta cached = META_CACHE.get(internalName);
			if(cached != null) return cached;
		}

		TypeMeta resolved = readMetaFromClassBytes(internalName);
		synchronized(META_CACHE) {
			if(META_CACHE.size() > 2048) {
				META_CACHE.clear();
			}
			META_CACHE.put(internalName, resolved);
		}
		return resolved;
	}

	private static TypeMeta readMetaFromClassBytes(String internalName) {
		String res = internalName + ".class";
		ClassLoader cl = SafeFrameClassWriter.class.getClassLoader();
		InputStream in = (cl != null) ? cl.getResourceAsStream(res) : null;
		if(in == null) {
			in = ClassLoader.getSystemResourceAsStream(res);
		}
		if(in == null) {
			return MISSING;
		}
		try {
			ClassReader cr = new ClassReader(in);
			boolean isInterface = (cr.getAccess() & Opcodes.ACC_INTERFACE) != 0;
			String sup = cr.getSuperName();
			if(sup == null && !"java/lang/Object".equals(internalName)) {
				sup = "java/lang/Object";
			}
			return new TypeMeta(sup, isInterface, cr.getInterfaces());
		} catch(Throwable ignored) {
			return MISSING;
		} finally {
			try { in.close(); } catch(Throwable ignored) {}
		}
	}
}
