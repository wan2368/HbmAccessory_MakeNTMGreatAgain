package com.makentmgreatagain.core;

import net.minecraft.launchwrapper.IClassTransformer;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.Type;
import org.objectweb.asm.tree.*;

/**
 * 「长流程模式」原版 HBM 流体闭环与防清空 ASM 补丁。
 *
 * <p>覆盖 6 个原版核心目标类，均采用无混淆类名依赖、失败安全降级策略：</p>
 * <ol>
 *   <li>{@code com.hbm.inventory.fluid.tank.FluidTank#setType(int, int, ItemStack[])}：
 *       GUI 识别码槽位换型前置拦截（&gt;= 100 mB 拦截，&lt; 100 mB 残液豁免）。</li>
 *   <li>{@code com.hbm.module.machine.ModuleMachineBase#setRecipe(String, boolean)}：
 *       原版通用模块化机器切换配方原子前置拦截，绝不触碰底层 {@code setupTanks}。</li>
 *   <li>{@code com.hbm.packet.toserver.NBTControlPacket$Handler}：
 *       单指令包装 {@code IControlReceiver.receiveControl}，提供玩家与方块坐标上下文。</li>
 *   <li>{@code com.hbm.tileentity.machine.TileEntityMachineDrain}（原版排液管）：
 *       零豁免拒收/拒排受控流体并停客户端假粒子。</li>
 *   <li>{@code com.hbm.tileentity.machine.oil.TileEntityMachineGasFlare}（高架火炬）：
 *       放行燃烧发电分支（可燃流体 + 开启燃烧），仅零豁免拦截纯放空分支的受控流体并停客户端假烟雾。</li>
 *   <li>{@code com.hbm.tileentity.machine.TileEntityMachineAnnihilator}（焚毁炉）：
 *       零豁免拒收/拒焚受控流体（不影响固体物品槽，528 蓝图焚毁零影响）。</li>
 * </ol>
 *
 * <p>类内不 import 任何 net.minecraft / com.hbm 类型。</p>
 */
public class LongProcessFluidTransformer implements IClassTransformer {

    private static final String HOOK = "com/makentmgreatagain/hook/LongProcessFluidHook";
    private static final String FLUID_TANK_INTERNAL = "com/hbm/inventory/fluid/tank/FluidTank";
    private static final String FLUID_TANK_ARRAY_DESC = "[Lcom/hbm/inventory/fluid/tank/FluidTank;";

    private static final String TARGET_FLUID_TANK = "com.hbm.inventory.fluid.tank.FluidTank";
    private static final String TARGET_MODULE_BASE = "com.hbm.module.machine.ModuleMachineBase";
    private static final String TARGET_CONTROL_HANDLER = "com.hbm.packet.toserver.NBTControlPacket$Handler";
    private static final String TARGET_DRAIN = "com.hbm.tileentity.machine.TileEntityMachineDrain";
    private static final String TARGET_DRAIN_BLOCK = "com.hbm.blocks.machine.MachineDrain";
    private static final String TARGET_GAS_FLARE = "com.hbm.tileentity.machine.oil.TileEntityMachineGasFlare";
    private static final String TARGET_ANNIHILATOR = "com.hbm.tileentity.machine.TileEntityMachineAnnihilator";

    @Override
    public byte[] transform(String name, String transformedName, byte[] basicClass) {
        if (basicClass == null || transformedName == null) return basicClass;

        boolean isTarget = TARGET_FLUID_TANK.equals(transformedName)
                || TARGET_MODULE_BASE.equals(transformedName)
                || TARGET_CONTROL_HANDLER.equals(transformedName)
                || TARGET_DRAIN.equals(transformedName)
                || TARGET_DRAIN_BLOCK.equals(transformedName)
                || TARGET_GAS_FLARE.equals(transformedName)
                || TARGET_ANNIHILATOR.equals(transformedName);
        if (!isTarget) return basicClass;

        try {
            ClassReader reader = new ClassReader(basicClass);
            ClassNode node = new ClassNode();
            reader.accept(node, 0);

            boolean modified = false;
            if (TARGET_FLUID_TANK.equals(transformedName)) {
                modified = patchFluidTank(node);
            } else if (TARGET_MODULE_BASE.equals(transformedName)) {
                modified = patchModuleMachineBase(node);
            } else if (TARGET_CONTROL_HANDLER.equals(transformedName)) {
                modified = patchControlPacketHandler(node);
            } else if (TARGET_DRAIN.equals(transformedName)) {
                modified = patchVanillaDrain(node, transformedName);
            } else if (TARGET_DRAIN_BLOCK.equals(transformedName)) {
                modified = patchVanillaDrainBlockHud(node, transformedName);
            } else if (TARGET_GAS_FLARE.equals(transformedName)) {
                modified = patchGasFlare(node, transformedName);
            } else {
                modified = patchDisposalTile(node, transformedName);
                if (TARGET_ANNIHILATOR.equals(transformedName)) {
                    modified |= patchAnnihilatorOnDestroy(node);
                }
            }

            if (!modified) {
                System.out.println("[MakeNTMGreatAgain] 长流程流体补丁未命中目标点，已跳过: " + transformedName);
                return basicClass;
            }

            ClassWriter writer = new ClassWriter(reader, ClassWriter.COMPUTE_MAXS);
            node.accept(writer);
            return writer.toByteArray();
        } catch (Throwable t) {
            System.out.println("[MakeNTMGreatAgain] 长流程流体补丁异常，已回退原字节码: " + transformedName);
            t.printStackTrace();
            return basicClass;
        }
    }

    /** FluidTank.setType(int, int, ItemStack[]) 入口插守卫。 */
    private static boolean patchFluidTank(ClassNode node) {
        for (MethodNode m : node.methods) {
            if (!"setType".equals(m.name)) continue;
            if ((m.access & Opcodes.ACC_STATIC) != 0) continue;
            if (Type.getReturnType(m.desc).getSort() != Type.BOOLEAN) continue;
            Type[] args = Type.getArgumentTypes(m.desc);
            if (args.length != 3) continue;
            if (args[0].getSort() != Type.INT || args[1].getSort() != Type.INT || args[2].getSort() != Type.ARRAY) continue;

            AbstractInsnNode first = firstRealInsn(m);
            if (first == null) continue;

            LabelNode cont = new LabelNode();
            InsnList ins = new InsnList();
            ins.add(new VarInsnNode(Opcodes.ALOAD, 0));
            ins.add(new VarInsnNode(Opcodes.ILOAD, 1));
            ins.add(new VarInsnNode(Opcodes.ILOAD, 2));
            ins.add(new VarInsnNode(Opcodes.ALOAD, 3));
            ins.add(new MethodInsnNode(Opcodes.INVOKESTATIC, HOOK,
                    "allowFluidTankSetType", "(Ljava/lang/Object;IILjava/lang/Object;)Z", false));
            ins.add(new JumpInsnNode(Opcodes.IFNE, cont));
            ins.add(new InsnNode(Opcodes.ICONST_0));
            ins.add(new InsnNode(Opcodes.IRETURN));
            ins.add(cont);
            if ((node.version & 0xFFFF) >= Opcodes.V1_6 && !(first instanceof FrameNode)) {
                ins.add(new FrameNode(Opcodes.F_SAME, 0, null, 0, null));
            }

            m.instructions.insertBefore(first, ins);
            System.out.println("[MakeNTMGreatAgain] FluidTank.setType 已加装长流程识别码防清空闸门");
            return true;
        }
        return false;
    }

    /** ModuleMachineBase.setRecipe(String, boolean) 入口插原子预检守卫。 */
    private static boolean patchModuleMachineBase(ClassNode node) {
        for (MethodNode m : node.methods) {
            if (!"setRecipe".equals(m.name)) continue;
            if ((m.access & Opcodes.ACC_STATIC) != 0) continue;
            if (!"(Ljava/lang/String;Z)V".equals(m.desc)) continue;

            AbstractInsnNode first = firstRealInsn(m);
            if (first == null) continue;

            LabelNode cont = new LabelNode();
            InsnList ins = new InsnList();
            ins.add(new VarInsnNode(Opcodes.ALOAD, 0));
            ins.add(new VarInsnNode(Opcodes.ALOAD, 1));
            ins.add(new MethodInsnNode(Opcodes.INVOKESTATIC, HOOK,
                    "allowModuleSetRecipe", "(Ljava/lang/Object;Ljava/lang/String;)Z", false));
            ins.add(new JumpInsnNode(Opcodes.IFNE, cont));
            ins.add(new InsnNode(Opcodes.RETURN));
            ins.add(cont);
            if ((node.version & 0xFFFF) >= Opcodes.V1_6 && !(first instanceof FrameNode)) {
                ins.add(new FrameNode(Opcodes.F_SAME, 0, null, 0, null));
            }

            m.instructions.insertBefore(first, ins);
            System.out.println("[MakeNTMGreatAgain] ModuleMachineBase.setRecipe 已加装长流程配方切换防清空闸门");
            return true;
        }
        return false;
    }

    /** NBTControlPacket$Handler.onMessage 单指令替换 IControlReceiver.receiveControl 调用。 */
    private static boolean patchControlPacketHandler(ClassNode node) {
        int replaced = 0;
        for (MethodNode m : node.methods) {
            for (AbstractInsnNode insn = m.instructions.getFirst(); insn != null; insn = insn.getNext()) {
                if (insn.getOpcode() != Opcodes.INVOKEINTERFACE) continue;
                MethodInsnNode call = (MethodInsnNode) insn;
                if ("com/hbm/interfaces/IControlReceiver".equals(call.owner)
                        && "receiveControl".equals(call.name)) {
                    MethodInsnNode wrap = new MethodInsnNode(Opcodes.INVOKESTATIC, HOOK,
                            "dispatchReceiveControl",
                            "(Ljava/lang/Object;Ljava/lang/Object;Ljava/lang/Object;)V", false);
                    m.instructions.set(insn, wrap);
                    insn = wrap;
                    replaced++;
                }
            }
        }
        if (replaced > 0) {
            System.out.println("[MakeNTMGreatAgain] NBTControlPacket$Handler 已加装长流程控制上下文包装 (" + replaced + " 处)");
        }
        return replaced > 0;
    }

    /**
     * 原版排液管专项补丁：
     * <ol>
     *   <li>{@code updateEntity}：{@code FluidTank.getFill()} 走无视风险模式感知闸门（蒸汽永久禁排，高危按模式放行）；
     *       {@code FluidTrait.onRelease} 替换为 {@code dispatchVanillaDrainRelease} 触发室内 1:1 或室外 5 倍事故惩罚；</li>
     *   <li>{@code getReceivingTanks()}：按无视风险模式过滤接收储罐。</li>
     * </ol>
     */
    private static boolean patchVanillaDrain(ClassNode node, String transformedName) {
        int updateFillCalls = 0;
        int releaseCalls = 0;
        int recvReturns = 0;

        for (MethodNode m : node.methods) {
            if ((m.access & Opcodes.ACC_STATIC) != 0) continue;

            if ("()V".equals(m.desc) && isDisposalUpdateMethod(m)) {
                for (AbstractInsnNode insn = m.instructions.getFirst(); insn != null; insn = insn.getNext()) {
                    if (insn.getOpcode() == Opcodes.INVOKEVIRTUAL) {
                        MethodInsnNode call = (MethodInsnNode) insn;
                        if (FLUID_TANK_INTERNAL.equals(call.owner)
                                && "getFill".equals(call.name)
                                && "()I".equals(call.desc)) {
                            InsnList wrap = new InsnList();
                            wrap.add(new VarInsnNode(Opcodes.ALOAD, 0));
                            wrap.add(new InsnNode(Opcodes.SWAP));
                            MethodInsnNode gate = new MethodInsnNode(Opcodes.INVOKESTATIC, HOOK,
                                    "getVanillaDrainEffectiveFill", "(Ljava/lang/Object;Ljava/lang/Object;)I", false);
                            wrap.add(gate);
                            m.instructions.insertBefore(insn, wrap);
                            m.instructions.remove(insn);
                            insn = gate;
                            updateFillCalls++;
                        }
                    } else if (insn.getOpcode() == Opcodes.INVOKESTATIC) {
                        MethodInsnNode call = (MethodInsnNode) insn;
                        if ("com/hbm/inventory/fluid/trait/FluidTrait".equals(call.owner)
                                && "onRelease".equals(call.name)
                                && Type.getArgumentTypes(call.desc).length == 8
                                && Type.getReturnType(call.desc).getSort() == Type.VOID) {
                            MethodInsnNode wrap = new MethodInsnNode(Opcodes.INVOKESTATIC, HOOK,
                                    "dispatchVanillaDrainRelease",
                                    "(Ljava/lang/Object;IIILjava/lang/Object;Ljava/lang/Object;Ljava/lang/Object;I)V", false);
                            m.instructions.set(insn, wrap);
                            insn = wrap;
                            releaseCalls++;
                        }
                    }
                }
            } else if ("getReceivingTanks".equals(m.name) && ("()" + FLUID_TANK_ARRAY_DESC).equals(m.desc)) {
                for (AbstractInsnNode insn = m.instructions.getFirst(); insn != null; insn = insn.getNext()) {
                    if (insn.getOpcode() != Opcodes.ARETURN) continue;
                    InsnList wrap = new InsnList();
                    wrap.add(new VarInsnNode(Opcodes.ALOAD, 0));
                    wrap.add(new InsnNode(Opcodes.SWAP));
                    wrap.add(new MethodInsnNode(Opcodes.INVOKESTATIC, HOOK,
                            "filterVanillaDrainReceivingTanks", "(Ljava/lang/Object;Ljava/lang/Object;)Ljava/lang/Object;", false));
                    wrap.add(new TypeInsnNode(Opcodes.CHECKCAST, FLUID_TANK_ARRAY_DESC));
                    m.instructions.insertBefore(insn, wrap);
                    recvReturns++;
                }
            }
        }

        if (updateFillCalls > 0 || releaseCalls > 0 || recvReturns > 0) {
            System.out.println("[MakeNTMGreatAgain] " + transformedName
                    + " 已加装长流程排液管无视风险模式闸门 (fill=" + updateFillCalls
                    + ", release=" + releaseCalls + ", recv=" + recvReturns + ")");
            return true;
        }
        return false;
    }

    /** 原版 MachineDrain.printHook 追加长流程禁排 / 无视风险模式 HUD 提示。 */
    private static boolean patchVanillaDrainBlockHud(ClassNode node, String transformedName) {
        int hooked = 0;
        for (MethodNode m : node.methods) {
            if (!"printHook".equals(m.name)) continue;
            if ((m.access & Opcodes.ACC_STATIC) != 0) continue;
            Type[] args = Type.getArgumentTypes(m.desc);
            if (args.length != 5) continue;
            if (args[2].getSort() != Type.INT || args[3].getSort() != Type.INT || args[4].getSort() != Type.INT) continue;

            for (AbstractInsnNode insn = m.instructions.getFirst(); insn != null; insn = insn.getNext()) {
                if (insn.getOpcode() != Opcodes.INVOKESTATIC) continue;
                MethodInsnNode call = (MethodInsnNode) insn;
                if ("com/hbm/blocks/ILookOverlay".equals(call.owner) && "printGeneric".equals(call.name)) {
                    InsnList ins = new InsnList();
                    ins.add(new InsnNode(Opcodes.DUP));
                    ins.add(new VarInsnNode(Opcodes.ALOAD, 0));
                    ins.add(new VarInsnNode(Opcodes.ALOAD, 2));
                    ins.add(new VarInsnNode(Opcodes.ILOAD, 3));
                    ins.add(new VarInsnNode(Opcodes.ILOAD, 4));
                    ins.add(new VarInsnNode(Opcodes.ILOAD, 5));
                    ins.add(new MethodInsnNode(Opcodes.INVOKESTATIC, HOOK,
                            "appendVanillaDrainHud", "(Ljava/util/List;Ljava/lang/Object;Ljava/lang/Object;III)V", false));
                    m.instructions.insertBefore(insn, ins);
                    hooked++;
                }
            }
        }
        if (hooked > 0) {
            System.out.println("[MakeNTMGreatAgain] " + transformedName + " 已加装长流程排液管 HUD 提示 (" + hooked + " 处)");
            return true;
        }
        return false;
    }

    /**
     * 高架火炬专项补丁（方案 1）：放行燃烧发电分支，仅零豁免拦截纯放空分支的受控流体。
     * 通过 ALOAD 0 + SWAP 传入 this 与 tank/tanks，零新增局部变量与栈帧。
     */
    private static boolean patchGasFlare(ClassNode node, String transformedName) {
        int updateCalls = 0;
        int recvReturns = 0;

        for (MethodNode m : node.methods) {
            if ((m.access & Opcodes.ACC_STATIC) != 0) continue;

            if ("()V".equals(m.desc) && isDisposalUpdateMethod(m)) {
                for (AbstractInsnNode insn = m.instructions.getFirst(); insn != null; insn = insn.getNext()) {
                    if (insn.getOpcode() != Opcodes.INVOKEVIRTUAL) continue;
                    MethodInsnNode call = (MethodInsnNode) insn;
                    if (FLUID_TANK_INTERNAL.equals(call.owner)
                            && "getFill".equals(call.name)
                            && "()I".equals(call.desc)) {
                        InsnList wrap = new InsnList();
                        wrap.add(new VarInsnNode(Opcodes.ALOAD, 0));
                        wrap.add(new InsnNode(Opcodes.SWAP));
                        MethodInsnNode gate = new MethodInsnNode(Opcodes.INVOKESTATIC, HOOK,
                                "getGasFlareEffectiveFill", "(Ljava/lang/Object;Ljava/lang/Object;)I", false);
                        wrap.add(gate);
                        m.instructions.insertBefore(insn, wrap);
                        m.instructions.remove(insn);
                        insn = gate;
                        updateCalls++;
                    }
                }
            } else if ("getReceivingTanks".equals(m.name) && ("()" + FLUID_TANK_ARRAY_DESC).equals(m.desc)) {
                for (AbstractInsnNode insn = m.instructions.getFirst(); insn != null; insn = insn.getNext()) {
                    if (insn.getOpcode() != Opcodes.ARETURN) continue;
                    InsnList wrap = new InsnList();
                    wrap.add(new VarInsnNode(Opcodes.ALOAD, 0));
                    wrap.add(new InsnNode(Opcodes.SWAP));
                    wrap.add(new MethodInsnNode(Opcodes.INVOKESTATIC, HOOK,
                            "filterGasFlareReceivingTanks", "(Ljava/lang/Object;Ljava/lang/Object;)Ljava/lang/Object;", false));
                    wrap.add(new TypeInsnNode(Opcodes.CHECKCAST, FLUID_TANK_ARRAY_DESC));
                    m.instructions.insertBefore(insn, wrap);
                    recvReturns++;
                }
            }
        }

        if (updateCalls > 0 || recvReturns > 0) {
            System.out.println("[MakeNTMGreatAgain] " + transformedName
                    + " 已加装长流程高架火炬放空闸门（燃烧发电放行, updateCalls=" + updateCalls + ", recvReturns=" + recvReturns + "）");
            return true;
        }
        return false;
    }

    /**
     * 原版排液管 / 焚毁炉双处补丁：
     * <ol>
     *   <li>{@code updateEntity}（无参 void 且引用 {@code FluidTrait.onRelease} 与 {@code FluidTank.getFill}）：
     *       将 {@code FluidTank.getFill()} 替换为 {@code LongProcessFluidHook.getDrainableFill(Object)}；</li>
     *   <li>{@code getReceivingTanks()}：在 {@code ARETURN} 前过滤受控流体储罐。</li>
     * </ol>
     */
    private static boolean patchDisposalTile(ClassNode node, String transformedName) {
        int updateCalls = 0;
        int recvReturns = 0;

        for (MethodNode m : node.methods) {
            if ((m.access & Opcodes.ACC_STATIC) != 0) continue;

            if ("()V".equals(m.desc) && isDisposalUpdateMethod(m)) {
                for (AbstractInsnNode insn = m.instructions.getFirst(); insn != null; insn = insn.getNext()) {
                    if (insn.getOpcode() != Opcodes.INVOKEVIRTUAL) continue;
                    MethodInsnNode call = (MethodInsnNode) insn;
                    if (FLUID_TANK_INTERNAL.equals(call.owner)
                            && "getFill".equals(call.name)
                            && "()I".equals(call.desc)) {
                        MethodInsnNode gate = new MethodInsnNode(Opcodes.INVOKESTATIC, HOOK,
                                "getDrainableFill", "(Ljava/lang/Object;)I", false);
                        m.instructions.set(insn, gate);
                        insn = gate;
                        updateCalls++;
                    }
                }
            } else if ("getReceivingTanks".equals(m.name) && ("()" + FLUID_TANK_ARRAY_DESC).equals(m.desc)) {
                for (AbstractInsnNode insn = m.instructions.getFirst(); insn != null; insn = insn.getNext()) {
                    if (insn.getOpcode() != Opcodes.ARETURN) continue;
                    InsnList wrap = new InsnList();
                    wrap.add(new MethodInsnNode(Opcodes.INVOKESTATIC, HOOK,
                            "filterDisposalReceivingTanks", "(Ljava/lang/Object;)Ljava/lang/Object;", false));
                    wrap.add(new TypeInsnNode(Opcodes.CHECKCAST, FLUID_TANK_ARRAY_DESC));
                    m.instructions.insertBefore(insn, wrap);
                    recvReturns++;
                }
            }
        }

        if (updateCalls > 0 || recvReturns > 0) {
            System.out.println("[MakeNTMGreatAgain] " + transformedName
                    + " 已加装长流程零豁免流体排放/焚毁闸门 (updateCalls=" + updateCalls + ", recvReturns=" + recvReturns + ")");
            return true;
        }
        return false;
    }

    /** 在 TileEntityMachineAnnihilator.onDestroy(ItemStack) 入口挂载回调，触发「禁止套娃」等销毁成就。 */
    private static boolean patchAnnihilatorOnDestroy(ClassNode node) {
        for (MethodNode m : node.methods) {
            if (!"onDestroy".equals(m.name)) continue;
            if ((m.access & Opcodes.ACC_STATIC) != 0) continue;
            if (!"(Lnet/minecraft/item/ItemStack;)V".equals(m.desc)) continue;
            AbstractInsnNode first = firstRealInsn(m);
            if (first == null) continue;
            InsnList ins = new InsnList();
            ins.add(new VarInsnNode(Opcodes.ALOAD, 0));
            ins.add(new VarInsnNode(Opcodes.ALOAD, 1));
            ins.add(new MethodInsnNode(Opcodes.INVOKESTATIC, HOOK,
                    "onAnnihilatorDestroyItem", "(Ljava/lang/Object;Ljava/lang/Object;)V", false));
            m.instructions.insertBefore(first, ins);
            System.out.println("[MakeNTMGreatAgain] TileEntityMachineAnnihilator.onDestroy 已挂载成就回调");
            return true;
        }
        return false;
    }

    /** 通过特征调用识别 updateEntity（绕过 dev/SRG/Notch 方法名差异）。 */
    private static boolean isDisposalUpdateMethod(MethodNode m) {
        boolean callsGetFill = false;
        boolean callsOnRelease = false;
        for (AbstractInsnNode insn = m.instructions.getFirst(); insn != null; insn = insn.getNext()) {
            if (!(insn instanceof MethodInsnNode)) continue;
            MethodInsnNode call = (MethodInsnNode) insn;
            if (FLUID_TANK_INTERNAL.equals(call.owner) && "getFill".equals(call.name) && "()I".equals(call.desc)) {
                callsGetFill = true;
            } else if ("com/hbm/inventory/fluid/trait/FluidTrait".equals(call.owner) && "onRelease".equals(call.name)) {
                callsOnRelease = true;
            }
        }
        return callsGetFill && callsOnRelease;
    }

    private static AbstractInsnNode firstRealInsn(MethodNode m) {
        AbstractInsnNode insn = m.instructions.getFirst();
        while (insn != null && (insn instanceof LabelNode || insn instanceof LineNumberNode)) {
            insn = insn.getNext();
        }
        return insn;
    }
}
