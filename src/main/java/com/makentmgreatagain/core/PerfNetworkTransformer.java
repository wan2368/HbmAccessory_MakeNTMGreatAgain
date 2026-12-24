package com.makentmgreatagain.core;

import java.util.ListIterator;

import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.Type;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.FieldInsnNode;
import org.objectweb.asm.tree.InsnList;
import org.objectweb.asm.tree.InsnNode;
import org.objectweb.asm.tree.JumpInsnNode;
import org.objectweb.asm.tree.LabelNode;
import org.objectweb.asm.tree.LineNumberNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.TypeInsnNode;
import org.objectweb.asm.tree.VarInsnNode;

import net.minecraft.launchwrapper.IClassTransformer;

/**
 * 零效果改动网络与同步性能 ASM 补丁（同时兼容原版 HBM 5911 与航天版 H261，开发与混淆环境通用）：
 * <ol>
 *   <li>{@code TileEntityLoadedBase.networkPackNT(I)V} → 接入单刻逐玩家批处理压缩合包与坐标错峰心跳；</li>
 *   <li>{@code BufPacket$Handler.onMessage} → 兜底释放未加载区块泄漏的 Netty {@code ByteBuf}；</li>
 *   <li>{@code HbmLivingProps.deserialize(ByteBuf)} → 读包前清空 {@code contamination} 列表消除 20 Hz 内存泄漏；</li>
 *   <li>{@code EntityEffectHandler.onUpdate} → {@code ExtPropPacket} 字节级去重；</li>
 *   <li>{@code PermaSyncPacket.toBytes} + {@code ModEventHandler.onPlayerTick} + 航天版 {@code WorldProviderCelestial.serialize}
 *       → {@code PermaSyncPacket} 智能去重与非 Trait 刻跳过。</li>
 * </ol>
 */
public class PerfNetworkTransformer implements IClassTransformer {

	private static final String HOOK = "com/makentmgreatagain/hook/PerfNetworkHook";

	@Override
	public byte[] transform(String name, String transformedName, byte[] basicClass) {
		if(basicClass == null) return null;
		try {
			if("com.hbm.tileentity.TileEntityLoadedBase".equals(transformedName)) {
				return patchTileEntityLoadedBase(basicClass);
			}
			if("com.hbm.packet.toclient.BufPacket$Handler".equals(transformedName)) {
				return patchBufPacketHandler(basicClass);
			}
			if("com.hbm.extprop.HbmLivingProps".equals(transformedName)) {
				return patchHbmLivingProps(basicClass);
			}
			if("com.hbm.handler.EntityEffectHandler".equals(transformedName)) {
				return patchEntityEffectHandlerExtProp(basicClass);
			}
			if("com.hbm.packet.toclient.PermaSyncPacket".equals(transformedName)) {
				return patchPermaSyncPacket(basicClass);
			}
			if("com.hbm.main.ModEventHandler".equals(transformedName)) {
				return patchModEventHandlerPermaSync(basicClass);
			}
			if("com.hbm.dim.WorldProviderCelestial".equals(transformedName)) {
				return patchWorldProviderCelestial(basicClass);
			}
		} catch(Throwable t) {
			System.out.println("[MakeNTMGreatAgain] 网络性能补丁跳过（字节码不匹配）: " + transformedName);
			t.printStackTrace();
		}
		return basicClass;
	}

	private static AbstractInsnNode firstRealInsn(MethodNode m) {
		AbstractInsnNode n = m.instructions.getFirst();
		while(n != null && (n instanceof LabelNode || n instanceof LineNumberNode)) {
			n = n.getNext();
		}
		return n;
	}

	private static ClassWriter newSafeFrameWriter(ClassReader reader) {
		return new ClassWriter(reader, ClassWriter.COMPUTE_FRAMES) {
			@Override
			protected String getCommonSuperClass(String type1, String type2) {
				try {
					return super.getCommonSuperClass(type1, type2);
				} catch(Throwable t) {
					return "java/lang/Object";
				}
			}
		};
	}

	/** 1) TileEntityLoadedBase.networkPackNT(I)V 开头插入批处理钩子，返回 true 直接 return。 */
	private byte[] patchTileEntityLoadedBase(byte[] bytes) {
		ClassReader reader = new ClassReader(bytes);
		ClassNode node = new ClassNode();
		reader.accept(node, ClassReader.EXPAND_FRAMES);

		boolean patched = false;
		for(MethodNode m : node.methods) {
			if("networkPackNT".equals(m.name) && "(I)V".equals(m.desc)) {
				AbstractInsnNode first = firstRealInsn(m);
				if(first == null) continue;
				LabelNode cont = new LabelNode();
				InsnList ins = new InsnList();
				ins.add(new VarInsnNode(Opcodes.ALOAD, 0));
				ins.add(new VarInsnNode(Opcodes.ILOAD, 1));
				ins.add(new MethodInsnNode(Opcodes.INVOKESTATIC, HOOK,
						"handleNetworkPackNT", "(Ljava/lang/Object;I)Z", false));
				ins.add(new JumpInsnNode(Opcodes.IFEQ, cont));
				ins.add(new InsnNode(Opcodes.RETURN));
				ins.add(cont);
				m.instructions.insertBefore(first, ins);
				patched = true;
				break;
			}
		}
		if(!patched) return bytes;
		System.out.println("[MakeNTMGreatAgain] 已启用 TileEntityLoadedBase.networkPackNT 单刻合包压缩与坐标错峰补丁");
		ClassWriter cw = newSafeFrameWriter(reader);
		node.accept(cw);
		return cw.toByteArray();
	}

	/** 2) BufPacket$Handler.onMessage 每个 ARETURN 前确保释放 m.buf，杜绝未加载区块的 Netty 缓冲泄漏。 */
	private byte[] patchBufPacketHandler(byte[] bytes) {
		ClassReader reader = new ClassReader(bytes);
		ClassNode node = new ClassNode();
		reader.accept(node, 0);

		int patched = 0;
		for(MethodNode m : node.methods) {
			if(!"onMessage".equals(m.name)) continue;
			if((m.access & Opcodes.ACC_BRIDGE) != 0 || (m.access & Opcodes.ACC_SYNTHETIC) != 0) continue;
			Type[] args = Type.getArgumentTypes(m.desc);
			if(args.length != 2 || !"com/hbm/packet/toclient/BufPacket".equals(args[0].getInternalName())) continue;

			ListIterator<AbstractInsnNode> it = m.instructions.iterator();
			while(it.hasNext()) {
				AbstractInsnNode insn = it.next();
				if(insn.getOpcode() == Opcodes.ARETURN) {
					InsnList ins = new InsnList();
					ins.add(new VarInsnNode(Opcodes.ALOAD, 1));
					ins.add(new FieldInsnNode(Opcodes.GETFIELD, "com/hbm/packet/toclient/BufPacket",
							"buf", "Lio/netty/buffer/ByteBuf;"));
					ins.add(new MethodInsnNode(Opcodes.INVOKESTATIC, HOOK,
							"releaseBufIfNeeded", "(Ljava/lang/Object;)V", false));
					m.instructions.insertBefore(insn, ins);
					patched++;
				}
			}
		}
		if(patched == 0) return bytes;
		System.out.println("[MakeNTMGreatAgain] 已修复 BufPacket.Handler Netty ByteBuf 泄漏 (" + patched + " 处返回点)");
		ClassWriter cw = new ClassWriter(reader, ClassWriter.COMPUTE_MAXS);
		node.accept(cw);
		return cw.toByteArray();
	}

	/** 3) HbmLivingProps.deserialize(ByteBuf) 开头清空 contamination 列表，修复客户端 20 Hz 列表无限增长泄漏。 */
	private byte[] patchHbmLivingProps(byte[] bytes) {
		ClassReader reader = new ClassReader(bytes);
		ClassNode node = new ClassNode();
		reader.accept(node, 0);

		boolean patched = false;
		for(MethodNode m : node.methods) {
			if("deserialize".equals(m.name) && "(Lio/netty/buffer/ByteBuf;)V".equals(m.desc)) {
				AbstractInsnNode first = firstRealInsn(m);
				if(first == null) continue;
				InsnList ins = new InsnList();
				ins.add(new VarInsnNode(Opcodes.ALOAD, 0));
				ins.add(new FieldInsnNode(Opcodes.GETFIELD, "com/hbm/extprop/HbmLivingProps",
						"contamination", "Ljava/util/List;"));
				ins.add(new VarInsnNode(Opcodes.ALOAD, 1));
				ins.add(new MethodInsnNode(Opcodes.INVOKESTATIC, HOOK,
						"clearContaminationIfReadable", "(Ljava/lang/Object;Ljava/lang/Object;)V", false));
				m.instructions.insertBefore(first, ins);
				patched = true;
				break;
			}
		}
		if(!patched) return bytes;
		System.out.println("[MakeNTMGreatAgain] 已修复 HbmLivingProps.deserialize 客户端污染列表泄漏");
		ClassWriter cw = new ClassWriter(reader, ClassWriter.COMPUTE_MAXS);
		node.accept(cw);
		return cw.toByteArray();
	}

	/** 4) EntityEffectHandler.onUpdate 中将 ExtPropPacket 发送重定向至字节级去重钩子。 */
	private byte[] patchEntityEffectHandlerExtProp(byte[] bytes) {
		ClassReader reader = new ClassReader(bytes);
		ClassNode node = new ClassNode();
		reader.accept(node, 0);

		int patched = 0;
		for(MethodNode m : node.methods) {
			if(!"onUpdate".equals(m.name)) continue;
			ListIterator<AbstractInsnNode> it = m.instructions.iterator();
			while(it.hasNext()) {
				AbstractInsnNode insn = it.next();
				if(insn.getOpcode() != Opcodes.INVOKESTATIC) continue;
				MethodInsnNode mi = (MethodInsnNode) insn;
				if(!"com/hbm/handler/threading/PacketThreading".equals(mi.owner)) continue;
				if(!"createSendToThreadedPacket".equals(mi.name)) continue;
				if(Type.getArgumentTypes(mi.desc).length != 2) continue;

				// 向前确认确实是 ExtPropPacket 构造点，不误伤其他发包
				boolean isExtProp = false;
				AbstractInsnNode prev = insn.getPrevious();
				for(int step = 0; step < 16 && prev != null; step++, prev = prev.getPrevious()) {
					if(prev instanceof TypeInsnNode && "com/hbm/packet/toclient/ExtPropPacket".equals(((TypeInsnNode) prev).desc)) {
						isExtProp = true;
						break;
					}
					if(prev instanceof MethodInsnNode && "com/hbm/packet/toclient/ExtPropPacket".equals(((MethodInsnNode) prev).owner)) {
						isExtProp = true;
						break;
					}
				}
				if(!isExtProp) continue;

				m.instructions.set(mi, new MethodInsnNode(Opcodes.INVOKESTATIC, HOOK,
						"sendExtPropDedup", "(Ljava/lang/Object;Ljava/lang/Object;)V", false));
				patched++;
			}
		}
		if(patched == 0) return bytes;
		System.out.println("[MakeNTMGreatAgain] 已启用 EntityEffectHandler ExtPropPacket 字节级去重 (" + patched + " 处)");
		ClassWriter cw = new ClassWriter(reader, ClassWriter.COMPUTE_MAXS);
		node.accept(cw);
		return cw.toByteArray();
	}

	/** 5a) PermaSyncPacket.toBytes 开头支持直接写入预编码字节，避免去重后二次序列化。 */
	private byte[] patchPermaSyncPacket(byte[] bytes) {
		ClassReader reader = new ClassReader(bytes);
		ClassNode node = new ClassNode();
		reader.accept(node, ClassReader.EXPAND_FRAMES);

		boolean patched = false;
		for(MethodNode m : node.methods) {
			if("toBytes".equals(m.name) && "(Lio/netty/buffer/ByteBuf;)V".equals(m.desc)) {
				AbstractInsnNode first = firstRealInsn(m);
				if(first == null) continue;
				LabelNode cont = new LabelNode();
				InsnList ins = new InsnList();
				ins.add(new VarInsnNode(Opcodes.ALOAD, 1));
				ins.add(new MethodInsnNode(Opcodes.INVOKESTATIC, HOOK,
						"writePrebakedPermaSync", "(Ljava/lang/Object;)Z", false));
				ins.add(new JumpInsnNode(Opcodes.IFEQ, cont));
				ins.add(new InsnNode(Opcodes.RETURN));
				ins.add(cont);
				m.instructions.insertBefore(first, ins);
				patched = true;
				break;
			}
		}
		if(!patched) return bytes;
		ClassWriter cw = newSafeFrameWriter(reader);
		node.accept(cw);
		return cw.toByteArray();
	}

	/** 5b) ModEventHandler.onPlayerTick 中将 PermaSyncPacket 发送重定向至智能去重钩子。 */
	private byte[] patchModEventHandlerPermaSync(byte[] bytes) {
		ClassReader reader = new ClassReader(bytes);
		ClassNode node = new ClassNode();
		reader.accept(node, 0);

		int patched = 0;
		for(MethodNode m : node.methods) {
			if(!"onPlayerTick".equals(m.name)) continue;
			ListIterator<AbstractInsnNode> it = m.instructions.iterator();
			while(it.hasNext()) {
				AbstractInsnNode insn = it.next();
				if(insn.getOpcode() != Opcodes.INVOKEVIRTUAL) continue;
				MethodInsnNode mi = (MethodInsnNode) insn;
				if(!"com/hbm/main/NetworkHandler".equals(mi.owner) || !"sendTo".equals(mi.name)) continue;
				if(Type.getArgumentTypes(mi.desc).length != 2) continue;

				boolean isPerma = false;
				AbstractInsnNode prev = insn.getPrevious();
				for(int step = 0; step < 16 && prev != null; step++, prev = prev.getPrevious()) {
					if(prev instanceof TypeInsnNode && "com/hbm/packet/toclient/PermaSyncPacket".equals(((TypeInsnNode) prev).desc)) {
						isPerma = true;
						break;
					}
					if(prev instanceof MethodInsnNode && "com/hbm/packet/toclient/PermaSyncPacket".equals(((MethodInsnNode) prev).owner)) {
						isPerma = true;
						break;
					}
				}
				if(!isPerma) continue;

				m.instructions.set(mi, new MethodInsnNode(Opcodes.INVOKESTATIC, HOOK,
						"sendPermaSyncSmart", "(Ljava/lang/Object;Ljava/lang/Object;Ljava/lang/Object;)V", false));
				patched++;
			}
		}
		if(patched == 0) return bytes;
		System.out.println("[MakeNTMGreatAgain] 已启用 ModEventHandler PermaSyncPacket 智能去重 (" + patched + " 处)");
		ClassWriter cw = new ClassWriter(reader, ClassWriter.COMPUTE_MAXS);
		node.accept(cw);
		return cw.toByteArray();
	}

	/** 5c) 航天版 WorldProviderCelestial.serialize 开头记录 worldTime 字段偏移量，使去重比较精准忽略每刻自增的 worldTime。 */
	private byte[] patchWorldProviderCelestial(byte[] bytes) {
		ClassReader reader = new ClassReader(bytes);
		ClassNode node = new ClassNode();
		reader.accept(node, 0);

		boolean patched = false;
		for(MethodNode m : node.methods) {
			if("serialize".equals(m.name) && "(Lio/netty/buffer/ByteBuf;)V".equals(m.desc)) {
				AbstractInsnNode first = firstRealInsn(m);
				if(first == null) continue;
				InsnList ins = new InsnList();
				ins.add(new VarInsnNode(Opcodes.ALOAD, 1));
				ins.add(new MethodInsnNode(Opcodes.INVOKESTATIC, HOOK,
						"recordWorldProviderTimeOffset", "(Ljava/lang/Object;)V", false));
				m.instructions.insertBefore(first, ins);
				patched = true;
				break;
			}
		}
		if(!patched) return bytes;
		System.out.println("[MakeNTMGreatAgain] 已挂钩航天版 WorldProviderCelestial.serialize worldTime 偏移记录");
		ClassWriter cw = new ClassWriter(reader, ClassWriter.COMPUTE_MAXS);
		node.accept(cw);
		return cw.toByteArray();
	}
}
