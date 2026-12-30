package com.makentmgreatagain.core;

import java.util.HashSet;
import java.util.Set;

import net.minecraft.launchwrapper.IClassTransformer;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.*;

/**
 * 「落日七号（Corebound）」机器过热锁定（≥220°C）接口切断 ASM 转换器（零修改 {@code com.hbm.*}）：
 * <ol>
 *   <li>{@code api.hbm.energymk2.PowerNetMK2#update()} 与 {@code api.hbm.fluidmk2.FluidNetMK2#setupFluidProviders / setupFluidReceivers}：
 *       对过热锁定节点仅跳过本 tick 收发分配、<b>绝不从网络中 remove</b>，确保降温回 &lt;220°C 后无需重放即可立即恢复通电通液（完美兼容新版 {@code TilePort}）；</li>
 *   <li>{@code com.hbm.tileentity.TileEntityProxyCombo#transferPower / transferFluid}：直连兜底拒收电/液且零损耗；</li>
 *   <li>精准白名单机器基类、多方块代理与敏感精密/化工机器的 {@code ISidedInventory} 三方法
 *       （兼容 MCP 名与 SRG 混淆名，并带 {@code hasLeadingFrame} 与字节码版本守卫防 Java 8 {@code VerifyError}）：
 *       过热锁定时彻底禁止漏斗/传送带/抓取器/插入器/管道自动出入物品，同时 100% 保留玩家打开 GUI 手动取放。</li>
 * </ol>
 */
public class CoreboundThermalTransformer implements IClassTransformer {

	private static final String HOOK = "com/makentmgreatagain/hook/CoreboundThermalHook";

	/** 仅对基类、多方块代理与可能覆写 ISidedInventory 的敏感精密/化工/储能机器精准打补丁，避免全包扫描炮塔/导弹/装饰类。 */
	private static final Set<String> SIDED_TARGETS = new HashSet<String>();
	static {
		SIDED_TARGETS.add("com.hbm.tileentity.TileEntityMachineBase");
		SIDED_TARGETS.add("com.hbm.tileentity.TileEntityProxyInventory");
		SIDED_TARGETS.add("com.hbm.tileentity.machine.TileEntityMachineChemicalPlant");
		SIDED_TARGETS.add("com.hbm.tileentity.machine.TileEntityMachineChemicalFactory");
		SIDED_TARGETS.add("com.hbm.tileentity.machine.TileEntityMachineAssemblyMachine");
		SIDED_TARGETS.add("com.hbm.tileentity.machine.TileEntityMachineAssemblyFactory");
		SIDED_TARGETS.add("com.hbm.tileentity.machine.TileEntityMachinePrecAss");
		SIDED_TARGETS.add("com.hbm.tileentity.machine.TileEntityMachinePUREX");
		SIDED_TARGETS.add("com.hbm.tileentity.machine.TileEntityMachineCentrifuge");
		SIDED_TARGETS.add("com.hbm.tileentity.machine.TileEntityMachineGasCent");
		SIDED_TARGETS.add("com.hbm.tileentity.machine.TileEntityMachineMixer");
		SIDED_TARGETS.add("com.hbm.tileentity.machine.TileEntityMachineCrystallizer");
		SIDED_TARGETS.add("com.hbm.tileentity.machine.TileEntityMachineSolderingStation");
		SIDED_TARGETS.add("com.hbm.tileentity.machine.TileEntityMachineArcWelder");
		SIDED_TARGETS.add("com.hbm.tileentity.machine.TileEntityElectrolyser");
		SIDED_TARGETS.add("com.hbm.tileentity.machine.TileEntityCondenser");
		SIDED_TARGETS.add("com.hbm.tileentity.machine.storage.TileEntityBatteryBase");
		SIDED_TARGETS.add("com.hbm.tileentity.machine.storage.TileEntityBatterySocket");
		SIDED_TARGETS.add("com.hbm.tileentity.machine.storage.TileEntityBatteryREDD");
		SIDED_TARGETS.add("com.hbm.tileentity.machine.storage.TileEntityMachineBattery");
		SIDED_TARGETS.add("com.makentmgreatagain.tileentity.TileEntityElectrolyzerReborn");
		SIDED_TARGETS.add("com.makentmgreatagain.tileentity.TileEntityLargeCatalyticChemicalFactory");
		SIDED_TARGETS.add("com.makentmgreatagain.tileentity.TileEntityLargeCentrifuge");
		SIDED_TARGETS.add("com.makentmgreatagain.tileentity.TileEntityAcidOreWasher");
		SIDED_TARGETS.add("com.makentmgreatagain.tileentity.TileEntityAdvancedAutocrafter");
	}

	@Override
	public byte[] transform(String name, String transformedName, byte[] basicClass) {
		if(basicClass == null || transformedName == null) return basicClass;

		try {
			if("api.hbm.energymk2.PowerNetMK2".equals(transformedName)) {
				return patchNetworkSkipLocked(basicClass, transformedName,
						new String[] { "update" }, "update", "api/hbm/energymk2/IEnergyProviderMK2");
			}
			if("api.hbm.fluidmk2.FluidNetMK2".equals(transformedName)) {
				return patchNetworkSkipLocked(basicClass, transformedName,
						new String[] { "setupFluidProviders", "setupFluidReceivers" },
						"transferFluid", "api/hbm/fluidmk2/IFluidProviderMK2");
			}
			if("com.hbm.tileentity.TileEntityProxyCombo".equals(transformedName)) {
				return patchProxyCombo(basicClass);
			}
			if(SIDED_TARGETS.contains(transformedName)) {
				return patchSidedInventoryMethods(basicClass);
			}
		} catch(Throwable t) {
			System.out.println("[MakeNTMGreatAgain] 落日七号过热锁死补丁跳过: " + transformedName);
			t.printStackTrace();
		}
		return basicClass;
	}

	/**
	 * 1) 在 PowerNetMK2 / FluidNetMK2 的 {@code if(isBadLink(entry)) { it.remove(); continue; }} 之后
	 *    插入 {@code if(CoreboundThermalHook.isLinkLocked(entry)) continue;}，并同步跳过末尾
	 *    {@code energyTracker / fluidTracker} 统计循环里的锁定供应节点（防止电表/流量计显示大负数）：
	 *    仅跳过本 tick 收发统计与传输，不 remove 节点，降温后下一 tick 立即自动恢复。
	 */
	private byte[] patchNetworkSkipLocked(byte[] bytes, String cls, String[] targetMethods,
			String trackerMethod, String trackerCastType) {
		ClassReader reader = new ClassReader(bytes);
		ClassNode node = new ClassNode();
		reader.accept(node, ClassReader.EXPAND_FRAMES);

		int patched = 0;
		for(MethodNode m : node.methods) {
			if(!"()V".equals(m.desc)) continue;
			if((m.access & (Opcodes.ACC_STATIC | Opcodes.ACC_ABSTRACT)) != 0) continue;

			if(matchesAny(m.name, targetMethods)) {
				for(AbstractInsnNode insn = m.instructions.getFirst(); insn != null; insn = insn.getNext()) {
					if(insn.getOpcode() != Opcodes.INVOKESTATIC) continue;
					MethodInsnNode mi = (MethodInsnNode) insn;
					if(!"isBadLink".equals(mi.name) || !"(Ljava/lang/Object;)Z".equals(mi.desc)) continue;

					// 前一条必须是 ALOAD <entryVar>
					AbstractInsnNode prev = prevRealInsn(mi);
					if(!(prev instanceof VarInsnNode) || prev.getOpcode() != Opcodes.ALOAD) continue;
					int entryVar = ((VarInsnNode) prev).var;

					// 后一条必须是 IFEQ <afterBadLink>
					AbstractInsnNode next = nextRealInsn(mi);
					if(!(next instanceof JumpInsnNode) || next.getOpcode() != Opcodes.IFEQ) continue;
					LabelNode afterBadLink = ((JumpInsnNode) next).label;

					// 在 next 与 afterBadLink 之间找到 continue 的 GOTO <loopHead>
					LabelNode loopHead = null;
					for(AbstractInsnNode scan = next.getNext(); scan != null && scan != afterBadLink; scan = scan.getNext()) {
						if(scan instanceof JumpInsnNode && scan.getOpcode() == Opcodes.GOTO) {
							loopHead = ((JumpInsnNode) scan).label;
							break;
						}
					}
					if(loopHead == null) continue;

					// 定位 afterBadLink 后的第一条非标签/行号/帧指令前插入跳过判断
					AbstractInsnNode insertAnchor = afterBadLink.getNext();
					while(insertAnchor != null && (insertAnchor instanceof LabelNode
							|| insertAnchor instanceof LineNumberNode
							|| insertAnchor instanceof FrameNode)) {
						insertAnchor = insertAnchor.getNext();
					}
					if(insertAnchor == null) continue;

					InsnList ins = new InsnList();
					ins.add(new VarInsnNode(Opcodes.ALOAD, entryVar));
					ins.add(new MethodInsnNode(Opcodes.INVOKESTATIC, HOOK,
							"isLinkLocked", "(Ljava/lang/Object;)Z", false));
					ins.add(new JumpInsnNode(Opcodes.IFNE, loopHead));
					m.instructions.insertBefore(insertAnchor, ins);
					patched++;
				}
			}

			// 同步跳过末尾 energyTracker / fluidTracker 统计循环中的锁定供应节点（不含 isBadLink 的 providerEntries 遍历）
			if(trackerMethod != null && trackerMethod.equals(m.name) && trackerCastType != null) {
				patched += patchTrackerProviderLoop(m, trackerCastType);
			}
		}

		if(patched == 0) {
			System.out.println("[MakeNTMGreatAgain] 警告: " + cls + " 未命中 isBadLink 跳过点");
			return bytes;
		}
		System.out.println("[MakeNTMGreatAgain] " + cls + " 已加装过热静默断流闸门（" + patched + " 处，降温自动复通）");
		ClassWriter writer = newSafeFrameWriter(reader);
		node.accept(writer);
		return writer.toByteArray();
	}

	/** 定位末尾不带 isBadLink 的 {@code while(it.hasNext()) { Provider p = (Provider) it.next(); ... }} 并在 ASTORE 后跳过锁定节点。 */
	private static int patchTrackerProviderLoop(MethodNode m, String providerInternalName) {
		int count = 0;
		for(AbstractInsnNode insn = m.instructions.getFirst(); insn != null; insn = insn.getNext()) {
			if(insn.getOpcode() != Opcodes.INVOKEINTERFACE) continue;
			MethodInsnNode mi = (MethodInsnNode) insn;
			if(!"java/util/Iterator".equals(mi.owner) || !"next".equals(mi.name) || !"()Ljava/lang/Object;".equals(mi.desc)) continue;

			AbstractInsnNode cast = nextRealInsn(mi);
			if(!(cast instanceof TypeInsnNode) || cast.getOpcode() != Opcodes.CHECKCAST) continue;
			if(!providerInternalName.equals(((TypeInsnNode) cast).desc)) continue;

			AbstractInsnNode store = nextRealInsn(cast);
			if(!(store instanceof VarInsnNode) || store.getOpcode() != Opcodes.ASTORE) continue;
			int varIdx = ((VarInsnNode) store).var;

			// 排除前面已有 isBadLink（已由主逻辑处理）的循环
			AbstractInsnNode after1 = nextRealInsn(store);
			AbstractInsnNode after2 = after1 != null ? nextRealInsn(after1) : null;
			if(after2 instanceof MethodInsnNode && "isBadLink".equals(((MethodInsnNode) after2).name)) continue;

			// 向前查找对应的 while(it.hasNext()) 循环头 LabelNode
			LabelNode loopHead = findEnclosingHasNextLoopHead(mi);
			if(loopHead == null) continue;

			InsnList ins = new InsnList();
			ins.add(new VarInsnNode(Opcodes.ALOAD, varIdx));
			ins.add(new MethodInsnNode(Opcodes.INVOKESTATIC, HOOK,
					"isLinkLocked", "(Ljava/lang/Object;)Z", false));
			ins.add(new JumpInsnNode(Opcodes.IFNE, loopHead));
			m.instructions.insert(store, ins);
			count++;
		}
		return count;
	}

	private static LabelNode findEnclosingHasNextLoopHead(AbstractInsnNode nextCall) {
		AbstractInsnNode cur = nextCall.getPrevious();
		for(int steps = 0; steps < 20 && cur != null; steps++, cur = cur.getPrevious()) {
			if(cur.getOpcode() == Opcodes.INVOKEINTERFACE && cur instanceof MethodInsnNode) {
				MethodInsnNode hm = (MethodInsnNode) cur;
				if("java/util/Iterator".equals(hm.owner) && "hasNext".equals(hm.name) && "()Z".equals(hm.desc)) {
					AbstractInsnNode loadIt = prevRealInsn(hm);
					if(loadIt == null) return null;
					// 紧邻 ALOAD it 之前的 LabelNode 即为循环头
					for(AbstractInsnNode back = loadIt.getPrevious(); back != null; back = back.getPrevious()) {
						if(back instanceof LabelNode) return (LabelNode) back;
						if(!(back instanceof LineNumberNode || back instanceof FrameNode)) break;
					}
					return null;
				}
			}
		}
		return null;
	}

	/** 2) TileEntityProxyCombo：直连电/液兜底拦截 + ISidedInventory 自动化物品拦截 */
	private byte[] patchProxyCombo(byte[] bytes) {
		ClassReader reader = new ClassReader(bytes);
		ClassNode node = new ClassNode();
		reader.accept(node, 0);

		int patched = 0;
		for(MethodNode m : node.methods) {
			if((m.access & (Opcodes.ACC_STATIC | Opcodes.ACC_ABSTRACT)) != 0) continue;

			if("transferPower".equals(m.name) && "(J)J".equals(m.desc)) {
				AbstractInsnNode first = firstRealInsn(m);
				if(first != null) {
					InsnList ins = new InsnList();
					ins.add(new VarInsnNode(Opcodes.ALOAD, 0));
					ins.add(new MethodInsnNode(Opcodes.INVOKESTATIC, HOOK, "isTileLocked", "(Ljava/lang/Object;)Z", false));
					LabelNode cont = new LabelNode();
					ins.add(new JumpInsnNode(Opcodes.IFEQ, cont));
					ins.add(new VarInsnNode(Opcodes.LLOAD, 1));
					ins.add(new InsnNode(Opcodes.LRETURN));
					ins.add(cont);
					addSafeSameFrame(node, m, ins);
					m.instructions.insertBefore(first, ins);
					patched++;
				}
			} else if("transferFluid".equals(m.name) && "(Lcom/hbm/inventory/fluid/FluidType;IJ)J".equals(m.desc)) {
				AbstractInsnNode first = firstRealInsn(m);
				if(first != null) {
					InsnList ins = new InsnList();
					ins.add(new VarInsnNode(Opcodes.ALOAD, 0));
					ins.add(new MethodInsnNode(Opcodes.INVOKESTATIC, HOOK, "isTileLocked", "(Ljava/lang/Object;)Z", false));
					LabelNode cont = new LabelNode();
					ins.add(new JumpInsnNode(Opcodes.IFEQ, cont));
					ins.add(new VarInsnNode(Opcodes.LLOAD, 3));
					ins.add(new InsnNode(Opcodes.LRETURN));
					ins.add(cont);
					addSafeSameFrame(node, m, ins);
					m.instructions.insertBefore(first, ins);
					patched++;
				}
			} else if(tryPatchSidedMethod(node, m)) {
				patched++;
			}
		}

		if(patched == 0) return bytes;
		ClassWriter writer = new ClassWriter(reader, ClassWriter.COMPUTE_MAXS);
		node.accept(writer);
		return writer.toByteArray();
	}

	/** 3) 精准白名单 TileEntity 的 ISidedInventory 三方法插入过热锁定短路 */
	private byte[] patchSidedInventoryMethods(byte[] bytes) {
		ClassReader reader = new ClassReader(bytes);
		ClassNode node = new ClassNode();
		reader.accept(node, 0);

		int patched = 0;
		for(MethodNode m : node.methods) {
			if((m.access & (Opcodes.ACC_STATIC | Opcodes.ACC_ABSTRACT)) != 0) continue;
			if(tryPatchSidedMethod(node, m)) {
				patched++;
			}
		}

		if(patched == 0) return bytes;
		ClassWriter writer = new ClassWriter(reader, ClassWriter.COMPUTE_MAXS);
		node.accept(writer);
		return writer.toByteArray();
	}

	private static boolean tryPatchSidedMethod(ClassNode node, MethodNode m) {
		if(("getAccessibleSlotsFromSide".equals(m.name) || "func_94128_d".equals(m.name))
				&& "(I)[I".equals(m.desc)) {
			AbstractInsnNode first = firstRealInsn(m);
			if(first == null) return false;
			LabelNode cont = new LabelNode();
			InsnList ins = new InsnList();
			ins.add(new VarInsnNode(Opcodes.ALOAD, 0));
			ins.add(new MethodInsnNode(Opcodes.INVOKESTATIC, HOOK, "isTileLocked", "(Ljava/lang/Object;)Z", false));
			ins.add(new JumpInsnNode(Opcodes.IFEQ, cont));
			ins.add(new FieldInsnNode(Opcodes.GETSTATIC, HOOK, "EMPTY_SLOTS", "[I"));
			ins.add(new InsnNode(Opcodes.ARETURN));
			ins.add(cont);
			addSafeSameFrame(node, m, ins);
			m.instructions.insertBefore(first, ins);
			return true;
		}
		if(("canInsertItem".equals(m.name) || "func_102007_a".equals(m.name)
				|| "canExtractItem".equals(m.name) || "func_102008_b".equals(m.name))
				&& m.desc != null && m.desc.startsWith("(I") && m.desc.endsWith(";I)Z")) {
			AbstractInsnNode first = firstRealInsn(m);
			if(first == null) return false;
			LabelNode cont = new LabelNode();
			InsnList ins = new InsnList();
			ins.add(new VarInsnNode(Opcodes.ALOAD, 0));
			ins.add(new MethodInsnNode(Opcodes.INVOKESTATIC, HOOK, "isTileLocked", "(Ljava/lang/Object;)Z", false));
			ins.add(new JumpInsnNode(Opcodes.IFEQ, cont));
			ins.add(new InsnNode(Opcodes.ICONST_0));
			ins.add(new InsnNode(Opcodes.IRETURN));
			ins.add(cont);
			addSafeSameFrame(node, m, ins);
			m.instructions.insertBefore(first, ins);
			return true;
		}
		return false;
	}

	private static boolean matchesAny(String name, String[] candidates) {
		for(int i = 0; i < candidates.length; i++) {
			if(candidates[i].equals(name)) return true;
		}
		return false;
	}

	private static boolean hasLeadingFrame(MethodNode m) {
		for(AbstractInsnNode n = m.instructions.getFirst(); n != null; n = n.getNext()) {
			if(n instanceof LabelNode || n instanceof LineNumberNode) continue;
			return n instanceof FrameNode;
		}
		return false;
	}

	/** 仅在字节码版本 >= Java 6 且原始首指令无前置 FrameNode 时插入 F_SAME，杜绝 Java 8 生产环境 VerifyError。 */
	private static void addSafeSameFrame(ClassNode node, MethodNode m, InsnList ins) {
		if((node.version & 0xFFFF) >= Opcodes.V1_6 && !hasLeadingFrame(m)) {
			ins.add(new FrameNode(Opcodes.F_SAME, 0, null, 0, null));
		}
	}

	private static AbstractInsnNode firstRealInsn(MethodNode m) {
		AbstractInsnNode first = m.instructions.getFirst();
		while(first != null && (first instanceof LabelNode || first instanceof LineNumberNode)) {
			first = first.getNext();
		}
		return first;
	}

	private static AbstractInsnNode prevRealInsn(AbstractInsnNode n) {
		AbstractInsnNode p = n != null ? n.getPrevious() : null;
		while(p != null && (p instanceof LabelNode || p instanceof LineNumberNode || p instanceof FrameNode)) {
			p = p.getPrevious();
		}
		return p;
	}

	private static AbstractInsnNode nextRealInsn(AbstractInsnNode n) {
		AbstractInsnNode p = n != null ? n.getNext() : null;
		while(p != null && (p instanceof LabelNode || p instanceof LineNumberNode || p instanceof FrameNode)) {
			p = p.getNext();
		}
		return p;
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
}
