package com.makentmgreatagain.core;

import java.util.HashSet;
import java.util.ListIterator;
import java.util.Set;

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
import org.objectweb.asm.tree.LdcInsnNode;
import org.objectweb.asm.tree.LineNumberNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.TypeInsnNode;
import org.objectweb.asm.tree.VarInsnNode;

import net.minecraft.launchwrapper.IClassTransformer;

/**
 * 零效果改动服务端 CPU / TPS / 内存泄漏 ASM 补丁（同时兼容原版 HBM 5911 与航天版 H261，开发与混淆环境通用）：
 * <ol>
 *   <li>{@code ArmorModHandler.pryMods} → 空槽短路 + 线程局部等值缓存（根除 {@code handleDashing} 288 次/刻 NBT 风暴）；</li>
 *   <li>{@code HazardSystem.getHazardsFromStack} → 线程安全 {@code (Item, meta)} 缓存；</li>
 *   <li>{@code ChunkRadiationHandlerSimple} / {@code ChunkRadiationHandler3D} → 修复 {@code remove(Chunk)} 永久泄漏；</li>
 *   <li>{@code RequestNetwork.updateEntries} → 修复 {@code timer < 0} 反向计时器 Bug；</li>
 *   <li>{@code TileEntityMachineRadarNT.updateSystem} → O(1) 实体类型缓存；</li>
 *   <li>无人机/导弹/轰炸机/炮弹 {@code loadNeighboringChunks} → 区块未变时跳过 {@code ForgeChunkManager} 重复解绑/绑定；</li>
 *   <li>{@code TileEntityLoadedBase.onChunkUnload / invalidate} → 补齐航天版 AirPump/OrbitalStation 卸块泄漏清理；</li>
 *   <li>航天版专项：{@code AdjacencyGraph.findPathToBlock}、{@code OrbitalStation.update}、
 *       {@code ModEventHandler.worldTick / onPlayerTick}。</li>
 * </ol>
 */
public class PerfCpuTransformer implements IClassTransformer {

	private static final String HOOK = "com/makentmgreatagain/hook/PerfCpuHook";

	private static final Set<String> CHUNKLOADER_2INT_ENTITIES = new HashSet<String>();
	static {
		CHUNKLOADER_2INT_ENTITIES.add("com.hbm.entity.missile.EntityMissileBaseNT");
		CHUNKLOADER_2INT_ENTITIES.add("com.hbm.entity.missile.EntityMissileAntiBallistic");
		CHUNKLOADER_2INT_ENTITIES.add("com.hbm.entity.logic.EntityPlaneBase");
		CHUNKLOADER_2INT_ENTITIES.add("com.hbm.entity.projectile.EntityArtilleryRocket");
		CHUNKLOADER_2INT_ENTITIES.add("com.hbm.entity.projectile.EntityArtilleryShell");
		CHUNKLOADER_2INT_ENTITIES.add("com.hbm.entity.projectile.EntityBulletBaseMK4CL");
	}

	@Override
	public byte[] transform(String name, String transformedName, byte[] basicClass) {
		if(basicClass == null) return null;
		try {
			if("com.hbm.handler.ArmorModHandler".equals(transformedName)) {
				return patchArmorModHandler(basicClass);
			}
			if("com.hbm.hazard.HazardSystem".equals(transformedName)) {
				return patchHazardSystem(basicClass);
			}
			if("com.hbm.handler.radiation.ChunkRadiationHandlerSimple".equals(transformedName)
					|| "com.hbm.handler.radiation.ChunkRadiationHandler3D".equals(transformedName)) {
				return patchChunkRadiationUnload(basicClass, transformedName);
			}
			if("com.hbm.tileentity.network.RequestNetwork".equals(transformedName)) {
				return patchRequestNetwork(basicClass);
			}
			if("com.hbm.tileentity.machine.TileEntityMachineRadarNT".equals(transformedName)) {
				return patchRadarNT(basicClass);
			}
			if("com.hbm.entity.item.EntityDeliveryDrone".equals(transformedName)) {
				return patchDeliveryDroneChunks(basicClass);
			}
			if(CHUNKLOADER_2INT_ENTITIES.contains(transformedName)) {
				return patchEntityChunkLoader2Int(basicClass, transformedName);
			}
			if("com.hbm.tileentity.TileEntityLoadedBase".equals(transformedName)) {
				return patchTileEntityLoadedBaseUnload(basicClass);
			}
			if("com.hbm.util.AdjacencyGraph".equals(transformedName)) {
				return patchAdjacencyGraph(basicClass);
			}
			if("com.hbm.dim.orbit.OrbitalStation".equals(transformedName)) {
				return patchOrbitalStation(basicClass);
			}
			if("com.hbm.main.ModEventHandler".equals(transformedName)) {
				return patchSpaceModEventHandler(basicClass);
			}
		} catch(Throwable t) {
			System.out.println("[MakeNTMGreatAgain] CPU/TPS 性能补丁跳过（字节码不匹配）: " + transformedName);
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

	/** 1) ArmorModHandler.pryMods(ItemStack) -> PerfCpuHook.pryModsFast + 动态数组 CHECKCAST。 */
	private byte[] patchArmorModHandler(byte[] bytes) {
		ClassReader reader = new ClassReader(bytes);
		ClassNode node = new ClassNode();
		reader.accept(node, ClassReader.EXPAND_FRAMES);

		boolean patched = false;
		for(MethodNode m : node.methods) {
			if(!"pryMods".equals(m.name)) continue;
			Type[] args = Type.getArgumentTypes(m.desc);
			Type ret = Type.getReturnType(m.desc);
			if(args.length != 1 || ret.getSort() != Type.ARRAY) continue;

			AbstractInsnNode first = firstRealInsn(m);
			if(first == null) continue;
			LabelNode cont = new LabelNode();
			InsnList ins = new InsnList();
			ins.add(new VarInsnNode(Opcodes.ALOAD, 0));
			ins.add(new MethodInsnNode(Opcodes.INVOKESTATIC, HOOK,
					"pryModsFast", "(Ljava/lang/Object;)Ljava/lang/Object;", false));
			ins.add(new InsnNode(Opcodes.DUP));
			ins.add(new JumpInsnNode(Opcodes.IFNULL, cont));
			ins.add(new TypeInsnNode(Opcodes.CHECKCAST, ret.getInternalName()));
			ins.add(new InsnNode(Opcodes.ARETURN));
			ins.add(cont);
			ins.add(new InsnNode(Opcodes.POP));
			m.instructions.insertBefore(first, ins);
			patched = true;
			break;
		}
		if(!patched) return bytes;
		System.out.println("[MakeNTMGreatAgain] 已启用 ArmorModHandler.pryMods 缓存加速补丁");
		ClassWriter cw = newSafeFrameWriter(reader);
		node.accept(cw);
		return cw.toByteArray();
	}

	/** 2) HazardSystem.getHazardsFromStack(ItemStack) -> 线程安全 (Item, meta) 基础危害缓存。 */
	private byte[] patchHazardSystem(byte[] bytes) {
		ClassReader reader = new ClassReader(bytes);
		ClassNode node = new ClassNode();
		reader.accept(node, ClassReader.EXPAND_FRAMES);

		boolean patched = false;
		for(MethodNode m : node.methods) {
			if(!"getHazardsFromStack".equals(m.name)) continue;
			Type[] args = Type.getArgumentTypes(m.desc);
			if(args.length != 1 || !m.desc.endsWith(")Ljava/util/List;")) continue;

			AbstractInsnNode first = firstRealInsn(m);
			if(first == null) continue;
			LabelNode cont = new LabelNode();
			InsnList ins = new InsnList();
			ins.add(new VarInsnNode(Opcodes.ALOAD, 0));
			ins.add(new MethodInsnNode(Opcodes.INVOKESTATIC, HOOK,
					"getCachedHazardsFromStack", "(Ljava/lang/Object;)Ljava/util/List;", false));
			ins.add(new InsnNode(Opcodes.DUP));
			ins.add(new JumpInsnNode(Opcodes.IFNULL, cont));
			ins.add(new InsnNode(Opcodes.ARETURN));
			ins.add(cont);
			ins.add(new InsnNode(Opcodes.POP));
			m.instructions.insertBefore(first, ins);
			patched = true;
			break;
		}
		if(!patched) return bytes;
		System.out.println("[MakeNTMGreatAgain] 已启用 HazardSystem.getHazardsFromStack 矿辞/基础危害缓存补丁");
		ClassWriter cw = newSafeFrameWriter(reader);
		node.accept(cw);
		return cw.toByteArray();
	}

	/** 3) ChunkRadiationHandlerSimple / 3D receiveChunkUnload 修复 radiation.remove(Chunk) 泄漏。 */
	private byte[] patchChunkRadiationUnload(byte[] bytes, String clsName) {
		ClassReader reader = new ClassReader(bytes);
		ClassNode node = new ClassNode();
		reader.accept(node, 0);

		int patched = 0;
		for(MethodNode m : node.methods) {
			if(!"receiveChunkUnload".equals(m.name)) continue;
			ListIterator<AbstractInsnNode> it = m.instructions.iterator();
			while(it.hasNext()) {
				AbstractInsnNode insn = it.next();
				if(insn.getOpcode() == Opcodes.INVOKEINTERFACE) {
					MethodInsnNode mi = (MethodInsnNode) insn;
					if("java/util/Map".equals(mi.owner) && "remove".equals(mi.name)
							&& "(Ljava/lang/Object;)Ljava/lang/Object;".equals(mi.desc)) {
						m.instructions.insertBefore(mi, new MethodInsnNode(Opcodes.INVOKESTATIC, HOOK,
								"chunkToCoordPair", "(Ljava/lang/Object;)Ljava/lang/Object;", false));
						patched++;
					}
				}
			}
		}
		if(patched == 0) return bytes;
		System.out.println("[MakeNTMGreatAgain] 已修复 " + clsName + " 卸块辐射表内存泄漏");
		ClassWriter cw = new ClassWriter(reader, ClassWriter.COMPUTE_MAXS);
		node.accept(cw);
		return cw.toByteArray();
	}

	/** 4) RequestNetwork.updateEntries 修复 if(timer < 0) 反向计时器 Bug（改为 if(timer > 0)）。 */
	private byte[] patchRequestNetwork(byte[] bytes) {
		ClassReader reader = new ClassReader(bytes);
		ClassNode node = new ClassNode();
		reader.accept(node, 0);

		boolean patched = false;
		for(MethodNode m : node.methods) {
			if(!"updateEntries".equals(m.name) || !"()V".equals(m.desc)) continue;
			ListIterator<AbstractInsnNode> it = m.instructions.iterator();
			while(it.hasNext()) {
				AbstractInsnNode insn = it.next();
				if(insn.getOpcode() != Opcodes.GETSTATIC) continue;
				FieldInsnNode fi = (FieldInsnNode) insn;
				if("com/hbm/tileentity/network/RequestNetwork".equals(fi.owner)
						&& "timer".equals(fi.name) && "I".equals(fi.desc)) {
					AbstractInsnNode next = fi.getNext();
					if(next != null && next.getOpcode() == Opcodes.IFGE) {
						JumpInsnNode j = (JumpInsnNode) next;
						m.instructions.set(j, new JumpInsnNode(Opcodes.IFLE, j.label));
						patched = true;
						break;
					}
				}
			}
		}
		if(!patched) return bytes;
		System.out.println("[MakeNTMGreatAgain] 已修复 RequestNetwork.updateEntries 反向计时器 Bug");
		ClassWriter cw = new ClassWriter(reader, ClassWriter.COMPUTE_MAXS);
		node.accept(cw);
		return cw.toByteArray();
	}

	/** 5) TileEntityMachineRadarNT.updateSystem -> O(1) 实体类型缓存。 */
	private byte[] patchRadarNT(byte[] bytes) {
		ClassReader reader = new ClassReader(bytes);
		ClassNode node = new ClassNode();
		reader.accept(node, ClassReader.EXPAND_FRAMES);

		boolean patched = false;
		for(MethodNode m : node.methods) {
			if("updateSystem".equals(m.name) && "()V".equals(m.desc)) {
				AbstractInsnNode first = firstRealInsn(m);
				if(first == null) continue;
				LabelNode cont = new LabelNode();
				InsnList ins = new InsnList();
				ins.add(new MethodInsnNode(Opcodes.INVOKESTATIC, HOOK, "updateRadarSystemFast", "()Z", false));
				ins.add(new JumpInsnNode(Opcodes.IFEQ, cont));
				ins.add(new InsnNode(Opcodes.RETURN));
				ins.add(cont);
				m.instructions.insertBefore(first, ins);
				patched = true;
				break;
			}
		}
		if(!patched) return bytes;
		System.out.println("[MakeNTMGreatAgain] 已启用 TileEntityMachineRadarNT.updateSystem 快速实体筛查补丁");
		ClassWriter cw = newSafeFrameWriter(reader);
		node.accept(cw);
		return cw.toByteArray();
	}

	/** 6a) EntityDeliveryDrone.loadNeighboringChunks()V -> 差分更新 ForgeChunkManager。 */
	private byte[] patchDeliveryDroneChunks(byte[] bytes) {
		ClassReader reader = new ClassReader(bytes);
		ClassNode node = new ClassNode();
		reader.accept(node, ClassReader.EXPAND_FRAMES);

		boolean patched = false;
		for(MethodNode m : node.methods) {
			if("loadNeighboringChunks".equals(m.name) && "()V".equals(m.desc)) {
				AbstractInsnNode first = firstRealInsn(m);
				if(first == null) continue;
				LabelNode cont = new LabelNode();
				InsnList ins = new InsnList();
				ins.add(new VarInsnNode(Opcodes.ALOAD, 0));
				ins.add(new MethodInsnNode(Opcodes.INVOKESTATIC, HOOK,
						"updateDroneChunksFast", "(Ljava/lang/Object;)Z", false));
				ins.add(new JumpInsnNode(Opcodes.IFEQ, cont));
				ins.add(new InsnNode(Opcodes.RETURN));
				ins.add(cont);
				m.instructions.insertBefore(first, ins);
				patched = true;
				break;
			}
		}
		if(!patched) return bytes;
		System.out.println("[MakeNTMGreatAgain] 已启用 EntityDeliveryDrone 强加载区块差分去抖补丁");
		ClassWriter cw = newSafeFrameWriter(reader);
		node.accept(cw);
		return cw.toByteArray();
	}

	/** 6b) 导弹/轰炸机/炮弹 loadNeighboringChunks(II)V -> 区块坐标未变时跳过全量 unforce/force。 */
	private byte[] patchEntityChunkLoader2Int(byte[] bytes, String clsName) {
		ClassReader reader = new ClassReader(bytes);
		ClassNode node = new ClassNode();
		reader.accept(node, ClassReader.EXPAND_FRAMES);

		boolean patched = false;
		for(MethodNode m : node.methods) {
			if("loadNeighboringChunks".equals(m.name) && "(II)V".equals(m.desc)) {
				AbstractInsnNode first = firstRealInsn(m);
				if(first == null) continue;
				LabelNode cont = new LabelNode();
				InsnList ins = new InsnList();
				ins.add(new VarInsnNode(Opcodes.ALOAD, 0));
				ins.add(new VarInsnNode(Opcodes.ILOAD, 1));
				ins.add(new VarInsnNode(Opcodes.ILOAD, 2));
				ins.add(new MethodInsnNode(Opcodes.INVOKESTATIC, HOOK,
						"shouldSkipChunkReload", "(Ljava/lang/Object;II)Z", false));
				ins.add(new JumpInsnNode(Opcodes.IFEQ, cont));
				ins.add(new InsnNode(Opcodes.RETURN));
				ins.add(cont);
				m.instructions.insertBefore(first, ins);
				patched = true;
				break;
			}
		}
		if(!patched) return bytes;
		System.out.println("[MakeNTMGreatAgain] 已启用 " + clsName + " 强加载区块去抖补丁");
		ClassWriter cw = newSafeFrameWriter(reader);
		node.accept(cw);
		return cw.toByteArray();
	}

	/** 7) TileEntityLoadedBase.onChunkUnload / invalidate 补齐航天版 AirPump & OrbitalStation 清理。 */
	private byte[] patchTileEntityLoadedBaseUnload(byte[] bytes) {
		ClassReader reader = new ClassReader(bytes);
		ClassNode node = new ClassNode();
		reader.accept(node, 0);

		boolean patchedUnload = false;
		boolean patchedInv = false;
		for(MethodNode m : node.methods) {
			if(!"()V".equals(m.desc)) continue;
			if("onChunkUnload".equals(m.name)) {
				ListIterator<AbstractInsnNode> it = m.instructions.iterator();
				while(it.hasNext()) {
					AbstractInsnNode insn = it.next();
					if(insn.getOpcode() == Opcodes.RETURN) {
						InsnList ins = new InsnList();
						ins.add(new VarInsnNode(Opcodes.ALOAD, 0));
						ins.add(new MethodInsnNode(Opcodes.INVOKESTATIC, HOOK,
								"onLoadedBaseChunkUnload", "(Ljava/lang/Object;)V", false));
						m.instructions.insertBefore(insn, ins);
						patchedUnload = true;
					}
				}
			} else if("invalidate".equals(m.name) || "func_145843_s".equals(m.name) || "s".equals(m.name)) {
				ListIterator<AbstractInsnNode> it = m.instructions.iterator();
				while(it.hasNext()) {
					AbstractInsnNode insn = it.next();
					if(insn.getOpcode() == Opcodes.RETURN) {
						InsnList ins = new InsnList();
						ins.add(new VarInsnNode(Opcodes.ALOAD, 0));
						ins.add(new MethodInsnNode(Opcodes.INVOKESTATIC, HOOK,
								"onLoadedBaseInvalidate", "(Ljava/lang/Object;)V", false));
						m.instructions.insertBefore(insn, ins);
						patchedInv = true;
					}
				}
			}
		}
		if(!patchedUnload && !patchedInv) return bytes;
		System.out.println("[MakeNTMGreatAgain] 已挂载 TileEntityLoadedBase 航天版卸块/销毁端口泄漏防护");
		ClassWriter cw = new ClassWriter(reader, ClassWriter.COMPUTE_MAXS);
		node.accept(cw);
		return cw.toByteArray();
	}

	/** 8a) 航天版 AdjacencyGraph.findPathToBlock 入栈即标已访问，根除大房间放方块/开防爆门主线程假死。 */
	private byte[] patchAdjacencyGraph(byte[] bytes) {
		ClassReader reader = new ClassReader(bytes);
		ClassNode node = new ClassNode();
		reader.accept(node, ClassReader.EXPAND_FRAMES);

		boolean patched = false;
		for(MethodNode m : node.methods) {
			if("findPathToBlock".equals(m.name)
					&& "(Ljava/lang/Object;Ljava/lang/Object;Ljava/util/HashSet;)Z".equals(m.desc)) {
				AbstractInsnNode first = firstRealInsn(m);
				if(first == null) continue;
				LabelNode cont = new LabelNode();
				InsnList ins = new InsnList();
				ins.add(new VarInsnNode(Opcodes.ALOAD, 0));
				ins.add(new FieldInsnNode(Opcodes.GETFIELD, "com/hbm/util/AdjacencyGraph",
						"adjacencyMatrix", "Ljava/util/HashMap;"));
				ins.add(new VarInsnNode(Opcodes.ALOAD, 1));
				ins.add(new VarInsnNode(Opcodes.ALOAD, 2));
				ins.add(new VarInsnNode(Opcodes.ALOAD, 3));
				ins.add(new MethodInsnNode(Opcodes.INVOKESTATIC, HOOK,
						"findPathToBlockFast",
						"(Ljava/lang/Object;Ljava/lang/Object;Ljava/lang/Object;Ljava/lang/Object;)I", false));
				ins.add(new InsnNode(Opcodes.DUP));
				ins.add(new JumpInsnNode(Opcodes.IFLT, cont));
				ins.add(new InsnNode(Opcodes.IRETURN));
				ins.add(cont);
				ins.add(new InsnNode(Opcodes.POP));
				m.instructions.insertBefore(first, ins);
				patched = true;
				break;
			}
		}
		if(!patched) return bytes;
		System.out.println("[MakeNTMGreatAgain] 已修复航天版 AdjacencyGraph.findPathToBlock 重复入栈卡死 Bug");
		ClassWriter cw = newSafeFrameWriter(reader);
		node.accept(cw);
		return cw.toByteArray();
	}

	/** 8b) 航天版 OrbitalStation.update(World) 静止轨道不再每刻递增 stateTimer / markDirty。 */
	private byte[] patchOrbitalStation(byte[] bytes) {
		ClassReader reader = new ClassReader(bytes);
		ClassNode node = new ClassNode();
		reader.accept(node, ClassReader.EXPAND_FRAMES);

		boolean patched = false;
		for(MethodNode m : node.methods) {
			if(!"update".equals(m.name)) continue;
			Type[] args = Type.getArgumentTypes(m.desc);
			if(args.length != 1 || Type.getReturnType(m.desc).getSort() != Type.VOID) continue;

			AbstractInsnNode first = firstRealInsn(m);
			if(first == null) continue;
			LabelNode cont = new LabelNode();
			InsnList ins = new InsnList();
			ins.add(new VarInsnNode(Opcodes.ALOAD, 0));
			ins.add(new VarInsnNode(Opcodes.ALOAD, 1));
			ins.add(new MethodInsnNode(Opcodes.INVOKESTATIC, HOOK,
					"updateOrbitalStationFast", "(Ljava/lang/Object;Ljava/lang/Object;)Z", false));
			ins.add(new JumpInsnNode(Opcodes.IFEQ, cont));
			ins.add(new InsnNode(Opcodes.RETURN));
			ins.add(cont);
			m.instructions.insertBefore(first, ins);
			patched = true;
			break;
		}
		if(!patched) return bytes;
		System.out.println("[MakeNTMGreatAgain] 已修复航天版 OrbitalStation 静止轨道 512 格 20 Hz 空播与 markDirty 风暴");
		ClassWriter cw = newSafeFrameWriter(reader);
		node.accept(cw);
		return cw.toByteArray();
	}

	/**
	 * 8c) 航天版 ModEventHandler 专项：
	 * - worldTick：非掉落物危害结算刻直接遍历 world.playerEntities，消除每刻双倍拷贝全图 loadedEntityList；
	 * - onPlayerTick：中子活化循环在调用 HazardSystem 前短路过滤 ntmNeutron == 0 的普通 NBT 物品。
	 */
	private byte[] patchSpaceModEventHandler(byte[] bytes) {
		ClassReader reader = new ClassReader(bytes);
		ClassNode node = new ClassNode();
		reader.accept(node, 0);

		boolean patchedWorldTick = false;
		boolean patchedNeutron = false;

		for(MethodNode m : node.methods) {
			if("worldTick".equals(m.name)) {
				// 仅在包含 EntityRideableRocket（航天版特征）时剪枝，原版 5911 原本就只在 END & %tickrate 拷贝
				boolean isSpaceWorldTick = false;
				for(AbstractInsnNode n = m.instructions.getFirst(); n != null; n = n.getNext()) {
					if(n instanceof TypeInsnNode && "com/hbm/entity/missile/EntityRideableRocket".equals(((TypeInsnNode) n).desc)) {
						isSpaceWorldTick = true;
						break;
					}
				}
				if(isSpaceWorldTick) {
					ListIterator<AbstractInsnNode> it = m.instructions.iterator();
					while(it.hasNext()) {
						AbstractInsnNode insn = it.next();
						if(insn.getOpcode() != Opcodes.INVOKEINTERFACE) continue;
						MethodInsnNode mi = (MethodInsnNode) insn;
						if(!"java/util/List".equals(mi.owner) || !"addAll".equals(mi.name)
								|| !"(Ljava/util/Collection;)Z".equals(mi.desc)) continue;
						AbstractInsnNode prev = mi.getPrevious();
						if(prev != null && prev.getOpcode() == Opcodes.GETFIELD) {
							FieldInsnNode fi = (FieldInsnNode) prev;
							if("loadedEntityList".equals(fi.name) || "field_72996_f".equals(fi.name) || "e".equals(fi.name)) {
								InsnList ins = new InsnList();
								ins.add(new VarInsnNode(Opcodes.ALOAD, 1));
								ins.add(new MethodInsnNode(Opcodes.INVOKESTATIC, HOOK,
										"selectWorldTickEntities",
										"(Ljava/util/Collection;Ljava/lang/Object;)Ljava/util/Collection;", false));
								m.instructions.insertBefore(mi, ins);
								patchedWorldTick = true;
								break;
							}
						}
					}
				}
			} else if("onPlayerTick".equals(m.name)) {
				ListIterator<AbstractInsnNode> it = m.instructions.iterator();
				while(it.hasNext()) {
					AbstractInsnNode insn = it.next();
					if(insn.getOpcode() != Opcodes.INVOKEVIRTUAL) continue;
					MethodInsnNode mi = (MethodInsnNode) insn;
					if(!"()Z".equals(mi.desc)) continue;
					if(!"hasTagCompound".equals(mi.name) && !"func_77942_o".equals(mi.name) && !"p".equals(mi.name)) continue;

					// 向后检查紧邻是否出现 HazardSystem.getHazardLevelFromStack 与 "ntmNeutron" 常量
					boolean seesHazard = false;
					boolean seesNeutron = false;
					AbstractInsnNode scan = mi.getNext();
					for(int s = 0; s < 24 && scan != null; s++, scan = scan.getNext()) {
						if(scan instanceof MethodInsnNode
								&& "com/hbm/hazard/HazardSystem".equals(((MethodInsnNode) scan).owner)
								&& "getHazardLevelFromStack".equals(((MethodInsnNode) scan).name)) {
							seesHazard = true;
						} else if(scan instanceof LdcInsnNode && "ntmNeutron".equals(((LdcInsnNode) scan).cst)) {
							seesNeutron = true;
						}
					}
					if(seesHazard && seesNeutron) {
						m.instructions.set(mi, new MethodInsnNode(Opcodes.INVOKESTATIC, HOOK,
								"hasNonZeroNeutronActivation", "(Ljava/lang/Object;)Z", false));
						patchedNeutron = true;
						break;
					}
				}
			}
		}

		if(!patchedWorldTick && !patchedNeutron) return bytes;
		System.out.println("[MakeNTMGreatAgain] 航天版 ModEventHandler 补丁: worldTickEntityCopy="
				+ patchedWorldTick + ", neutronScanShortCircuit=" + patchedNeutron);
		ClassWriter cw = new ClassWriter(reader, ClassWriter.COMPUTE_MAXS);
		node.accept(cw);
		return cw.toByteArray();
	}
}
