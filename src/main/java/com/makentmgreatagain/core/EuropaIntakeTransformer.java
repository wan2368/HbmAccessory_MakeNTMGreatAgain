package com.makentmgreatagain.core;

import net.minecraft.launchwrapper.IClassTransformer;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.*;

/**
 * 复用 HBM 原版「空气进气机」({@code TileEntityMachineIntake}) 采集欧罗巴大气的轻量 ASM 补丁：
 * <ol>
 *   <li>在 {@code updateEntity / func_145845_h} 入口插入 {@code EuropaIntakeHook.preUpdate(this)}；</li>
 *   <li>在 {@code canConnect(FluidType, ForgeDirection)} 入口插入欧罗巴环境流体连接判定。</li>
 * </ol>
 *
 * <p>同时兼容原版 HBM 与航天版 (NTM: Space)，非欧罗巴世界零介入。</p>
 */
public class EuropaIntakeTransformer implements IClassTransformer {

	private static final String TARGET = "com.hbm.tileentity.machine.TileEntityMachineIntake";
	private static final String HOOK = "com/makentmgreatagain/hook/EuropaIntakeHook";
	private static final String CAN_CONNECT_DESC = "(Lcom/hbm/inventory/fluid/FluidType;Lnet/minecraftforge/common/util/ForgeDirection;)Z";

	@Override
	public byte[] transform(String name, String transformedName, byte[] basicClass) {
		if(basicClass == null) return null;
		if(!TARGET.equals(transformedName)) return basicClass;

		try {
			return patch(basicClass);
		} catch(Throwable t) {
			System.out.println("[MakeNTMGreatAgain] 空气进气机欧罗巴补丁跳过: " + transformedName);
			t.printStackTrace();
			return basicClass;
		}
	}

	private byte[] patch(byte[] bytes) {
		ClassReader reader = new ClassReader(bytes);
		ClassNode node = new ClassNode();
		reader.accept(node, 0);

		boolean patchedUpdate = false;
		boolean patchedConnect = false;

		for(MethodNode m : node.methods) {
			if("()V".equals(m.desc) && ("updateEntity".equals(m.name) || "func_145845_h".equals(m.name))) {
				insertPreUpdate(m);
				patchedUpdate = true;
			} else if("canConnect".equals(m.name) && CAN_CONNECT_DESC.equals(m.desc)) {
				insertCanConnectOverride(m);
				patchedConnect = true;
			}
		}

		if(!patchedUpdate && !patchedConnect) {
			System.out.println("[MakeNTMGreatAgain] 警告: TileEntityMachineIntake 未匹配到目标方法，跳过补丁");
			return bytes;
		}
		System.out.println("[MakeNTMGreatAgain] TileEntityMachineIntake 已注入欧罗巴大气采集补丁 (update="
				+ patchedUpdate + ", canConnect=" + patchedConnect + ")");

		ClassWriter writer = new ClassWriter(reader, ClassWriter.COMPUTE_MAXS);
		node.accept(writer);
		return writer.toByteArray();
	}

	private static AbstractInsnNode firstRealInsn(MethodNode m) {
		AbstractInsnNode insn = m.instructions.getFirst();
		while(insn != null && (insn instanceof LabelNode || insn instanceof LineNumberNode)) {
			insn = insn.getNext();
		}
		return insn;
	}

	private static void insertPreUpdate(MethodNode m) {
		AbstractInsnNode first = firstRealInsn(m);
		if(first == null) return;
		InsnList ins = new InsnList();
		ins.add(new VarInsnNode(Opcodes.ALOAD, 0));
		ins.add(new MethodInsnNode(Opcodes.INVOKESTATIC, HOOK,
				"preUpdate", "(Ljava/lang/Object;)V", false));
		m.instructions.insertBefore(first, ins);
	}

	private static void insertCanConnectOverride(MethodNode m) {
		AbstractInsnNode first = firstRealInsn(m);
		if(first == null) return;

		LabelNode cont = new LabelNode();
		InsnList ins = new InsnList();
		ins.add(new VarInsnNode(Opcodes.ALOAD, 0));
		ins.add(new MethodInsnNode(Opcodes.INVOKESTATIC, HOOK,
				"isEuropaIntake", "(Ljava/lang/Object;)Z", false));
		ins.add(new JumpInsnNode(Opcodes.IFEQ, cont));
		ins.add(new VarInsnNode(Opcodes.ALOAD, 0));
		ins.add(new VarInsnNode(Opcodes.ALOAD, 1));
		ins.add(new VarInsnNode(Opcodes.ALOAD, 2));
		ins.add(new MethodInsnNode(Opcodes.INVOKESTATIC, HOOK,
				"canConnectEuropa", "(Ljava/lang/Object;Ljava/lang/Object;Ljava/lang/Object;)Z", false));
		ins.add(new InsnNode(Opcodes.IRETURN));
		ins.add(cont);
		ins.add(new FrameNode(Opcodes.F_SAME, 0, null, 0, null));
		m.instructions.insertBefore(first, ins);
	}
}
