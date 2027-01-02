package com.makentmgreatagain.core;

import net.minecraft.launchwrapper.IClassTransformer;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.*;

/**
 * 欧罗巴维度综合环境限制、排液管杂气拦截与污染隔离 ASM 转换器（零修改 {@code com.hbm.*}，严格由 {@code EuropaLostMode.isEuropaWorld} 门控）：
 * <ol>
 *   <li><b>冷却塔全局禁用</b>：{@code TileEntityCondenser.extraCondition} + {@code MachineTowerSmall/Large.printHook}；</li>
 *   <li><b>精密/化工机器洁净室准入</b>：{@code ModuleMachineBase.canProcess} + 离心机/气体离心机/混料机/结晶器/焊接台/电弧焊机/电解槽；</li>
 *   <li><b>燃烧类设备（对齐 HBM Space 与原版 HBM）</b>：航天版 {@code TileEntityMachineBase.breatheAir} + 原版 HBM 对应燃烧机组与原版熔炉；</li>
 *   <li><b>排液管/储罐气体排放拦截</b>：{@code FluidTrait.onRelease}；</li>
 *   <li><b>污染系统隔离与防渲染冲突</b>：{@code PollutionHandler.incrementPollution} / {@code handleWorldDestruction}、{@code EntityEffectHandler.handlePollution}、{@code ModEventHandlerRenderer.thickenFog/tintFog}。</li>
 * </ol>
 */
public class EuropaEnvironmentTransformer implements IClassTransformer {

	private static final String MACHINE_HOOK = "com/makentmgreatagain/hook/EuropaMachineEnvHook";
	private static final String FLUID_HOOK = "com/makentmgreatagain/hook/EuropaFluidReleaseHook";
	private static final String POLLUTION_HOOK = "com/makentmgreatagain/hook/EuropaPollutionHook";
	private static final String SPACE_AIR_HOOK = "com/makentmgreatagain/hook/SpaceAirBridgeHook";

	@Override
	public byte[] transform(String name, String transformedName, byte[] basicClass) {
		if(basicClass == null || transformedName == null) return basicClass;

		try {
			// 1. 冷却塔全局禁用与 HUD 说明
			if("com.hbm.tileentity.machine.TileEntityCondenser".equals(transformedName)) {
				return patchCondenserExtraCondition(basicClass);
			}
			if("com.hbm.blocks.machine.MachineTowerSmall".equals(transformedName)
					|| "com.hbm.blocks.machine.MachineTowerLarge".equals(transformedName)) {
				return patchCoolingTowerPrintHook(basicClass, transformedName);
			}

			// 2. 精密与化工类机器（仅限达标正压洁净室）
			if("com.hbm.module.machine.ModuleMachineBase".equals(transformedName)) {
				return patchModuleMachineBase(basicClass);
			}
			if("com.hbm.tileentity.machine.TileEntityMachineCentrifuge".equals(transformedName)
					|| "com.hbm.tileentity.machine.TileEntityMachineMixer".equals(transformedName)
					|| "com.hbm.tileentity.machine.TileEntityMachineCrystallizer".equals(transformedName)
					|| "com.hbm.tileentity.machine.TileEntityMachineSolderingStation".equals(transformedName)
					|| "com.hbm.tileentity.machine.TileEntityMachineArcWelder".equals(transformedName)) {
				return patchPrecisionGate(basicClass, transformedName, "canProcess");
			}
			if("com.hbm.tileentity.machine.TileEntityMachineGasCent".equals(transformedName)) {
				return patchPrecisionGate(basicClass, transformedName, "canEnrich");
			}
			if("com.hbm.tileentity.machine.TileEntityElectrolyser".equals(transformedName)) {
				return patchPrecisionGates(basicClass, transformedName, new String[] { "canProcessFluid", "canProcessMetal" });
			}

			// 3. 燃烧类设备（航天版统一 breatheAir + 原版 HBM 对应燃烧机器 + 原版熔炉）
			if("com.hbm.tileentity.TileEntityMachineBase".equals(transformedName)) {
				return patchSpaceBreatheAir(basicClass);
			}
			if("com.hbm.tileentity.machine.TileEntityDiFurnace".equals(transformedName)) {
				return patchBaseCombustionBooleanGate(basicClass, transformedName, "canProcess");
			}
			if("com.hbm.tileentity.machine.TileEntityFurnaceBrick".equals(transformedName)
					|| "com.hbm.tileentity.machine.TileEntityFurnaceIron".equals(transformedName)) {
				return patchBaseCombustionBooleanGate(basicClass, transformedName, "canSmelt");
			}
			if("com.hbm.tileentity.machine.TileEntityMachineBlastFurnace".equals(transformedName)) {
				return patchBlastFurnace(basicClass);
			}
			if("com.hbm.tileentity.machine.TileEntityMachineRotaryFurnace".equals(transformedName)) {
				return patchBaseCombustionBooleanGate(basicClass, transformedName, "canProcess");
			}
			if("com.hbm.tileentity.machine.TileEntityMachineTurbineGas".equals(transformedName)) {
				return patchBaseCombustionBooleanGate(basicClass, transformedName, "hasAcceptableFuel");
			}
			if("com.hbm.tileentity.machine.TileEntityMachineDiesel".equals(transformedName)) {
				return patchBaseCombustionVoidGate(basicClass, transformedName, "generate");
			}
			if("com.hbm.tileentity.machine.TileEntityHeaterOilburner".equals(transformedName)
					|| "com.hbm.tileentity.machine.TileEntityMachineCombustionEngine".equals(transformedName)) {
				return patchBaseCombustionFieldFilter(basicClass, transformedName, "isOn", false);
			}
			if("com.hbm.tileentity.machine.TileEntityMachineWoodBurner".equals(transformedName)) {
				return patchBaseCombustionFieldFilter(basicClass, transformedName, "isOn", true);
			}
			if("com.hbm.tileentity.machine.oil.TileEntityMachineGasFlare".equals(transformedName)) {
				return patchBaseCombustionFieldFilter(basicClass, transformedName, "doesBurn", false);
			}
			if("com.hbm.tileentity.machine.TileEntityMachineTurbofan".equals(transformedName)) {
				return patchBaseTurbofan(basicClass);
			}
			if("com.hbm.tileentity.machine.TileEntityFireboxBase".equals(transformedName)) {
				return patchBaseFirebox(basicClass);
			}
			if("net.minecraft.tileentity.TileEntityFurnace".equals(transformedName) || "apg".equals(name)) {
				return patchVanillaFurnace(basicClass);
			}

			// 4. 排液管/储罐气体排放统一入口
			if("com.hbm.inventory.fluid.trait.FluidTrait".equals(transformedName)) {
				return patchFluidTraitOnRelease(basicClass);
			}

			// 5. 污染系统隔离与渲染防冲突
			if("com.hbm.handler.pollution.PollutionHandler".equals(transformedName)) {
				return patchPollutionHandler(basicClass);
			}
			if("com.hbm.handler.EntityEffectHandler".equals(transformedName)) {
				return patchEntityEffectHandler(basicClass);
			}
			if("com.hbm.main.ModEventHandlerRenderer".equals(transformedName)) {
				return patchModEventHandlerRenderer(basicClass);
			}

			// 6. 欧罗巴暴风运行限制（A 发射/起降、B 光学/戴森云、C 雷达/卫星/无人机、D 室外进气/液化效率 -75%）
			if("com.hbm.tileentity.bomb.TileEntityLaunchPadBase".equals(transformedName)
					|| "com.hbm.tileentity.machine.TileEntityLaunchpadSoyuz".equals(transformedName)
					|| "com.hbm.tileentity.machine.TileEntitySoyuzLauncher".equals(transformedName)) {
				return patchStormBooleanFalseGate(basicClass, transformedName, "canLaunch", "isStormBlockedLaunch");
			}
			if("com.hbm.tileentity.machine.TileEntityMachineGasDock".equals(transformedName)) {
				return patchStormBooleanFalseGate(basicClass, transformedName, "hasFuel", "isStormBlockedLaunch");
			}
			if("com.hbm.tileentity.bomb.TileEntityLaunchPadRocket".equals(transformedName)) {
				return patchSpaceRocketPad(basicClass);
			}
			if("com.hbm.tileentity.machine.TileEntityTransporterRocket".equals(transformedName)) {
				return patchSpaceTransporterRocket(basicClass);
			}
			if("com.hbm.tileentity.machine.TileEntityMachineSatDock".equals(transformedName)) {
				return patchSatDockStorm(basicClass);
			}
			if("com.hbm.tileentity.machine.TileEntityDysonLauncher".equals(transformedName)) {
				return patchStormPutBooleanField(basicClass, transformedName, "isOperating");
			}
			if("com.hbm.tileentity.machine.TileEntityDysonReceiver".equals(transformedName)) {
				return patchStormPutBooleanField(basicClass, transformedName, "isReceiving");
			}
			if("com.hbm.tileentity.machine.TileEntitySolarMirror".equals(transformedName)) {
				return patchSolarMirrorStorm(basicClass);
			}
			if("com.hbm.tileentity.machine.TileEntityMachineSolarPanel".equals(transformedName)) {
				return patchSpaceSolarPanelStorm(basicClass);
			}
			if("com.hbm.tileentity.machine.TileEntityMachineRadarNT".equals(transformedName)) {
				return patchRadarStormJam(basicClass);
			}
			if("com.hbm.tileentity.machine.TileEntityMachineTrackingRadar".equals(transformedName)) {
				return patchStormGetIntField(basicClass, transformedName, "mode", "filterTrackingRadarMode");
			}
			if("com.hbm.tileentity.machine.TileEntityMachineSatLink".equals(transformedName)) {
				return patchSatLinkStorm(basicClass);
			}
			if("com.hbm.tileentity.network.TileEntityDroneDock".equals(transformedName)) {
				return patchStormBooleanFalseGate(basicClass, transformedName, "tryEmbark", "isExposedToOutdoorEuropaStorm");
			}
			if("com.hbm.tileentity.network.TileEntityDroneCrate".equals(transformedName)) {
				return patchStormGetIntField(basicClass, transformedName, "nextY", "filterDroneCrateNextY");
			}
			if("com.hbm.tileentity.machine.TileEntityMachineStardar".equals(transformedName)) {
				return patchSpaceStardarStorm(basicClass);
			}
			if("com.hbm.tileentity.machine.TileEntityMachineIntake".equals(transformedName)) {
				return patchMachineIntakeStorm(basicClass);
			}
			if("com.hbm.tileentity.machine.TileEntityAtmosphericCompressor".equals(transformedName)) {
				return patchAtmoCompressorStorm(basicClass);
			}
			if("com.hbm.tileentity.machine.TileEntityDeuteriumExtractor".equals(transformedName)) {
				return patchAtmoTowerStorm(basicClass);
			}

			// 7. 航天版原生通风口与二氧化碳洗涤器融合桥接（方案 A，仅航天版存在这两个类，原版零触碰）
			if("com.hbm.tileentity.machine.TileEntityAirPump".equals(transformedName)) {
				return patchSpaceAirBridge(basicClass, "onAirPumpTick", "TileEntityAirPump (multi-planet gas bridge)");
			}
			if("com.hbm.tileentity.machine.TileEntityAirScrubber".equals(transformedName)) {
				return patchSpaceAirBridge(basicClass, "onAirScrubberTick", "TileEntityAirScrubber (multi-planet CO2 bridge)");
			}
		} catch(Throwable t) {
			System.out.println("[MakeNTMGreatAgain] EuropaEnvironmentTransformer 跳过异常类: " + transformedName);
			t.printStackTrace();
		}
		return basicClass;
	}

	// ---- 1. 冷却塔 ----

	private byte[] patchCondenserExtraCondition(byte[] bytes) {
		ClassReader reader = new ClassReader(bytes);
		ClassNode node = new ClassNode();
		reader.accept(node, 0);
		boolean patched = false;
		for(MethodNode m : node.methods) {
			if("extraCondition".equals(m.name) && "(I)Z".equals(m.desc)) {
				AbstractInsnNode first = firstRealInsn(m);
				if(first != null) {
					LabelNode cont = new LabelNode();
					InsnList ins = new InsnList();
					ins.add(new VarInsnNode(Opcodes.ALOAD, 0));
					ins.add(new MethodInsnNode(Opcodes.INVOKESTATIC, MACHINE_HOOK,
							"isBlockedCoolingTower", "(Lnet/minecraft/tileentity/TileEntity;)Z", false));
					ins.add(new JumpInsnNode(Opcodes.IFEQ, cont));
					ins.add(new InsnNode(Opcodes.ICONST_0));
					ins.add(new InsnNode(Opcodes.IRETURN));
					ins.add(cont);
					addSameFrameIfNeeded(ins, node, first);
					m.instructions.insertBefore(first, ins);
					patched = true;
				}
			}
		}
		return finish(reader, node, bytes, patched, "TileEntityCondenser.extraCondition");
	}

	private byte[] patchCoolingTowerPrintHook(byte[] bytes, String clsName) {
		ClassReader reader = new ClassReader(bytes);
		ClassNode node = new ClassNode();
		reader.accept(node, 0);
		boolean patched = false;
		for(MethodNode m : node.methods) {
			if("printHook".equals(m.name)) {
				for(AbstractInsnNode insn = m.instructions.getFirst(); insn != null; insn = insn.getNext()) {
					if(insn.getOpcode() == Opcodes.INVOKESTATIC && insn instanceof MethodInsnNode) {
						MethodInsnNode mi = (MethodInsnNode) insn;
						if("com/hbm/blocks/ILookOverlay".equals(mi.owner) && "printGeneric".equals(mi.name)
								&& mi.desc.endsWith("Ljava/util/List;)V")) {
							// 栈顶为 List text，局部变量 2 为 World world
							InsnList ins = new InsnList();
							ins.add(new InsnNode(Opcodes.DUP));
							ins.add(new VarInsnNode(Opcodes.ALOAD, 2));
							ins.add(new InsnNode(Opcodes.SWAP));
							ins.add(new MethodInsnNode(Opcodes.INVOKESTATIC, MACHINE_HOOK,
									"appendCoolingTowerOverlay", "(Lnet/minecraft/world/World;Ljava/util/List;)V", false));
							m.instructions.insertBefore(insn, ins);
							patched = true;
							break;
						}
					}
				}
			}
		}
		return finish(reader, node, bytes, patched, clsName + ".printHook");
	}

	// ---- 2. 精密与化工机器 ----

	private byte[] patchModuleMachineBase(byte[] bytes) {
		ClassReader reader = new ClassReader(bytes);
		ClassNode node = new ClassNode();
		reader.accept(node, 0);
		boolean patched = false;
		for(MethodNode m : node.methods) {
			if("canProcess".equals(m.name) && m.desc.endsWith(")Z")) {
				AbstractInsnNode first = firstRealInsn(m);
				if(first != null) {
					LabelNode cont = new LabelNode();
					InsnList ins = new InsnList();
					ins.add(new VarInsnNode(Opcodes.ALOAD, 0));
					ins.add(new MethodInsnNode(Opcodes.INVOKESTATIC, MACHINE_HOOK,
							"canModuleMachineProcess", "(Lcom/hbm/module/machine/ModuleMachineBase;)Z", false));
					ins.add(new JumpInsnNode(Opcodes.IFNE, cont));
					ins.add(new InsnNode(Opcodes.ICONST_0));
					ins.add(new InsnNode(Opcodes.IRETURN));
					ins.add(cont);
					addSameFrameIfNeeded(ins, node, first);
					m.instructions.insertBefore(first, ins);
					patched = true;
				}
			}
		}
		return finish(reader, node, bytes, patched, "ModuleMachineBase.canProcess");
	}

	private byte[] patchPrecisionGate(byte[] bytes, String clsName, String methodName) {
		return patchPrecisionGates(bytes, clsName, new String[] { methodName });
	}

	private byte[] patchPrecisionGates(byte[] bytes, String clsName, String[] methodNames) {
		ClassReader reader = new ClassReader(bytes);
		ClassNode node = new ClassNode();
		reader.accept(node, 0);
		boolean patched = false;
		for(MethodNode m : node.methods) {
			if(!m.desc.endsWith(")Z")) continue;
			boolean match = false;
			for(String target : methodNames) {
				if(target.equals(m.name)) {
					match = true;
					break;
				}
			}
			if(!match) continue;
			AbstractInsnNode first = firstRealInsn(m);
			if(first != null) {
				LabelNode cont = new LabelNode();
				InsnList ins = new InsnList();
				ins.add(new VarInsnNode(Opcodes.ALOAD, 0));
				ins.add(new MethodInsnNode(Opcodes.INVOKESTATIC, MACHINE_HOOK,
						"canOperatePrecisionOrChem", "(Lnet/minecraft/tileentity/TileEntity;)Z", false));
				ins.add(new JumpInsnNode(Opcodes.IFNE, cont));
				ins.add(new InsnNode(Opcodes.ICONST_0));
				ins.add(new InsnNode(Opcodes.IRETURN));
				ins.add(cont);
				addSameFrameIfNeeded(ins, node, first);
				m.instructions.insertBefore(first, ins);
				patched = true;
			}
		}
		return finish(reader, node, bytes, patched, clsName);
	}

	// ---- 3. 燃烧类设备（航天版 + 原版 HBM + 原版熔炉） ----

	private byte[] patchSpaceBreatheAir(byte[] bytes) {
		ClassReader reader = new ClassReader(bytes);
		ClassNode node = new ClassNode();
		reader.accept(node, 0);
		boolean patched = false;
		for(MethodNode m : node.methods) {
			if("breatheAir".equals(m.name) && "(Lnet/minecraft/world/World;IIII)Z".equals(m.desc)
					&& (m.access & Opcodes.ACC_STATIC) != 0) {
				AbstractInsnNode first = firstRealInsn(m);
				if(first != null) {
					LabelNode cont = new LabelNode();
					InsnList ins = new InsnList();
					ins.add(new VarInsnNode(Opcodes.ALOAD, 0));
					ins.add(new VarInsnNode(Opcodes.ILOAD, 1));
					ins.add(new VarInsnNode(Opcodes.ILOAD, 2));
					ins.add(new VarInsnNode(Opcodes.ILOAD, 3));
					ins.add(new VarInsnNode(Opcodes.ILOAD, 4));
					ins.add(new MethodInsnNode(Opcodes.INVOKESTATIC, MACHINE_HOOK,
							"interceptSpaceBreatheAir", "(Lnet/minecraft/world/World;IIII)I", false));
					ins.add(new InsnNode(Opcodes.DUP));
					ins.add(new JumpInsnNode(Opcodes.IFLT, cont));
					ins.add(new InsnNode(Opcodes.IRETURN));
					ins.add(cont);
					// 此时栈顶仍为负整数（-1），用 POP 清除以回到原始空栈
					if((node.version & 0xFFFF) >= Opcodes.V1_6) {
						ins.add(new FrameNode(Opcodes.F_SAME1, 0, null, 1, new Object[] { Opcodes.INTEGER }));
					}
					ins.add(new InsnNode(Opcodes.POP));
					m.instructions.insertBefore(first, ins);
					patched = true;
				}
			}
		}
		return finish(reader, node, bytes, patched, "TileEntityMachineBase.breatheAir");
	}

	private byte[] patchBaseCombustionBooleanGate(byte[] bytes, String clsName, String methodName) {
		ClassReader reader = new ClassReader(bytes);
		ClassNode node = new ClassNode();
		reader.accept(node, 0);
		boolean patched = false;
		for(MethodNode m : node.methods) {
			if(methodName.equals(m.name) && m.desc.endsWith(")Z")) {
				for(AbstractInsnNode insn = m.instructions.getFirst(); insn != null; insn = insn.getNext()) {
					if(insn.getOpcode() == Opcodes.IRETURN) {
						InsnList ins = new InsnList();
						ins.add(new VarInsnNode(Opcodes.ALOAD, 0));
						ins.add(new InsnNode(Opcodes.SWAP));
						ins.add(new MethodInsnNode(Opcodes.INVOKESTATIC, MACHINE_HOOK,
								"filterBaseCombustionReturn", "(Lnet/minecraft/tileentity/TileEntity;Z)Z", false));
						m.instructions.insertBefore(insn, ins);
						patched = true;
					}
				}
			}
		}
		return finish(reader, node, bytes, patched, clsName + "." + methodName);
	}

	/**
	 * 高炉综合补丁（零新增帧、100% 栈帧安全）：
	 * <ol>
	 *   <li>{@code canOutput}：原有室内氧气燃烧门控；</li>
	 *   <li>{@code updateEntity} 入口：将原版仅 1,000 mB 的烟道气储罐平滑扩容至 16,000 mB（兼容已放置旧高炉），
	 *       防止单次配方结算瞬间涌入 1,280~9,600 mB 烟道气导致接了管道/排液管也必然爆罐漏烟进密闭室；</li>
	 *   <li>{@code getProviderSpeed}：将烟道气供气上限由 50 mB/t 提升至 100~500 mB/t，确保接管道后能及时抽空。</li>
	 * </ol>
	 */
	private byte[] patchBlastFurnace(byte[] bytes) {
		ClassReader reader = new ClassReader(bytes);
		ClassNode node = new ClassNode();
		reader.accept(node, 0);
		boolean patched = false;
		for(MethodNode m : node.methods) {
			if("canOutput".equals(m.name) && m.desc.endsWith(")Z")) {
				for(AbstractInsnNode insn = m.instructions.getFirst(); insn != null; insn = insn.getNext()) {
					if(insn.getOpcode() == Opcodes.IRETURN) {
						InsnList ins = new InsnList();
						ins.add(new VarInsnNode(Opcodes.ALOAD, 0));
						ins.add(new InsnNode(Opcodes.SWAP));
						ins.add(new MethodInsnNode(Opcodes.INVOKESTATIC, MACHINE_HOOK,
								"filterBaseCombustionReturn", "(Lnet/minecraft/tileentity/TileEntity;Z)Z", false));
						m.instructions.insertBefore(insn, ins);
						patched = true;
					}
				}
			} else if(isUpdateEntity(m)) {
				AbstractInsnNode first = firstRealInsn(m);
				if(first != null) {
					InsnList ins = new InsnList();
					ins.add(new VarInsnNode(Opcodes.ALOAD, 0));
					ins.add(new MethodInsnNode(Opcodes.INVOKESTATIC, MACHINE_HOOK,
							"onBlastFurnaceTick", "(Lnet/minecraft/tileentity/TileEntity;)V", false));
					m.instructions.insertBefore(first, ins);
					patched = true;
				}
			} else if("getProviderSpeed".equals(m.name) && "(Lcom/hbm/inventory/fluid/FluidType;I)J".equals(m.desc)) {
				for(AbstractInsnNode insn = m.instructions.getFirst(); insn != null; insn = insn.getNext()) {
					if(insn.getOpcode() == Opcodes.LRETURN) {
						InsnList ins = new InsnList();
						ins.add(new VarInsnNode(Opcodes.ALOAD, 0));
						ins.add(new MethodInsnNode(Opcodes.INVOKESTATIC, MACHINE_HOOK,
								"filterBlastFurnaceProviderSpeed", "(JLnet/minecraft/tileentity/TileEntity;)J", false));
						m.instructions.insertBefore(insn, ins);
						patched = true;
					}
				}
			}
		}
		return finish(reader, node, bytes, patched, "TileEntityMachineBlastFurnace (O2 + flue buffer/speed)");
	}

	private byte[] patchBaseCombustionVoidGate(byte[] bytes, String clsName, String methodName) {
		ClassReader reader = new ClassReader(bytes);
		ClassNode node = new ClassNode();
		reader.accept(node, 0);
		boolean patched = false;
		for(MethodNode m : node.methods) {
			if(methodName.equals(m.name) && "()V".equals(m.desc)) {
				AbstractInsnNode first = firstRealInsn(m);
				if(first != null) {
					LabelNode cont = new LabelNode();
					InsnList ins = new InsnList();
					ins.add(new VarInsnNode(Opcodes.ALOAD, 0));
					ins.add(new InsnNode(Opcodes.ICONST_1));
					ins.add(new MethodInsnNode(Opcodes.INVOKESTATIC, MACHINE_HOOK,
							"checkBaseHbmCombustion", "(Lnet/minecraft/tileentity/TileEntity;Z)Z", false));
					ins.add(new JumpInsnNode(Opcodes.IFNE, cont));
					ins.add(new InsnNode(Opcodes.RETURN));
					ins.add(cont);
					addSameFrameIfNeeded(ins, node, first);
					m.instructions.insertBefore(first, ins);
					patched = true;
				}
			}
		}
		return finish(reader, node, bytes, patched, clsName + "." + methodName);
	}

	private byte[] patchBaseCombustionFieldFilter(byte[] bytes, String clsName, String fieldName, boolean alsoFilterBurnTime) {
		ClassReader reader = new ClassReader(bytes);
		ClassNode node = new ClassNode();
		reader.accept(node, 0);
		boolean patched = false;
		for(MethodNode m : node.methods) {
			if(!isUpdateEntity(m)) continue;
			for(AbstractInsnNode insn = m.instructions.getFirst(); insn != null; insn = insn.getNext()) {
				if(insn.getOpcode() == Opcodes.GETFIELD && insn instanceof FieldInsnNode) {
					FieldInsnNode fi = (FieldInsnNode) insn;
					if(fieldName.equals(fi.name) && "Z".equals(fi.desc)) {
						InsnList ins = new InsnList();
						ins.add(new VarInsnNode(Opcodes.ALOAD, 0));
						ins.add(new InsnNode(Opcodes.SWAP));
						ins.add(new MethodInsnNode(Opcodes.INVOKESTATIC, MACHINE_HOOK,
								"filterBaseCombustionFlag", "(Lnet/minecraft/tileentity/TileEntity;Z)Z", false));
						AbstractInsnNode tail = ins.getLast();
						m.instructions.insert(insn, ins);
						insn = tail;
						patched = true;
					}
				} else if(alsoFilterBurnTime && insn.getOpcode() == Opcodes.INVOKEVIRTUAL && insn instanceof MethodInsnNode) {
					MethodInsnNode mi = (MethodInsnNode) insn;
					if("com/hbm/module/ModuleBurnTime".equals(mi.owner) && "getBurnTime".equals(mi.name)
							&& mi.desc.endsWith(")I")) {
						InsnList ins = new InsnList();
						ins.add(new VarInsnNode(Opcodes.ALOAD, 0));
						ins.add(new InsnNode(Opcodes.SWAP));
						ins.add(new MethodInsnNode(Opcodes.INVOKESTATIC, MACHINE_HOOK,
								"filterBaseFuelIgniteTime", "(Lnet/minecraft/tileentity/TileEntity;I)I", false));
						AbstractInsnNode tail = ins.getLast();
						m.instructions.insert(insn, ins);
						insn = tail;
						patched = true;
					}
				}
			}
		}
		return finish(reader, node, bytes, patched, clsName + "." + fieldName);
	}

	private byte[] patchBaseTurbofan(byte[] bytes) {
		ClassReader reader = new ClassReader(bytes);
		ClassNode node = new ClassNode();
		reader.accept(node, 0);
		boolean patched = false;
		for(MethodNode m : node.methods) {
			if(!isUpdateEntity(m)) continue;
			for(AbstractInsnNode insn = m.instructions.getFirst(); insn != null; insn = insn.getNext()) {
				if(insn.getOpcode() == Opcodes.INVOKESTATIC && insn instanceof MethodInsnNode) {
					MethodInsnNode mi = (MethodInsnNode) insn;
					if("java/lang/Math".equals(mi.owner) && "min".equals(mi.name) && "(II)I".equals(mi.desc)) {
						InsnList ins = new InsnList();
						ins.add(new VarInsnNode(Opcodes.ALOAD, 0));
						ins.add(new InsnNode(Opcodes.SWAP));
						ins.add(new MethodInsnNode(Opcodes.INVOKESTATIC, MACHINE_HOOK,
								"filterBaseTurbofanBurn", "(Lnet/minecraft/tileentity/TileEntity;I)I", false));
						m.instructions.insert(insn, ins);
						patched = true;
						break;
					}
				}
			}
		}
		return finish(reader, node, bytes, patched, "TileEntityMachineTurbofan");
	}

	private byte[] patchBaseFirebox(byte[] bytes) {
		ClassReader reader = new ClassReader(bytes);
		ClassNode node = new ClassNode();
		reader.accept(node, 0);
		boolean patched = false;
		for(MethodNode m : node.methods) {
			if(!isUpdateEntity(m)) continue;
			for(AbstractInsnNode insn = m.instructions.getFirst(); insn != null; insn = insn.getNext()) {
				if(insn.getOpcode() == Opcodes.INVOKEVIRTUAL && insn instanceof MethodInsnNode) {
					MethodInsnNode mi = (MethodInsnNode) insn;
					if("com/hbm/module/ModuleBurnTime".equals(mi.owner) && "getBurnTime".equals(mi.name)
							&& mi.desc.endsWith(")I")) {
						InsnList ins = new InsnList();
						ins.add(new VarInsnNode(Opcodes.ALOAD, 0));
						ins.add(new InsnNode(Opcodes.SWAP));
						ins.add(new MethodInsnNode(Opcodes.INVOKESTATIC, MACHINE_HOOK,
								"filterBaseFuelIgniteTime", "(Lnet/minecraft/tileentity/TileEntity;I)I", false));
						AbstractInsnNode tail = ins.getLast();
						m.instructions.insert(insn, ins);
						insn = tail;
						patched = true;
					}
				} else if(insn.getOpcode() == Opcodes.GETFIELD && insn instanceof FieldInsnNode) {
					FieldInsnNode fi = (FieldInsnNode) insn;
					if("wasOn".equals(fi.name) && "Z".equals(fi.desc)) {
						InsnList ins = new InsnList();
						ins.add(new VarInsnNode(Opcodes.ALOAD, 0));
						ins.add(new InsnNode(Opcodes.SWAP));
						ins.add(new MethodInsnNode(Opcodes.INVOKESTATIC, MACHINE_HOOK,
								"filterBaseFireboxWasOn", "(Lcom/hbm/tileentity/machine/TileEntityFireboxBase;Z)Z", false));
						AbstractInsnNode tail = ins.getLast();
						m.instructions.insert(insn, ins);
						insn = tail;
						patched = true;
					}
				}
			}
		}
		return finish(reader, node, bytes, patched, "TileEntityFireboxBase");
	}

	private byte[] patchVanillaFurnace(byte[] bytes) {
		ClassReader reader = new ClassReader(bytes);
		ClassNode node = new ClassNode();
		reader.accept(node, 0);
		// 默认 coremod 顺序早于 FMLDeobfTweaker，生产环境下原版 TileEntityFurnace 以 Notch 名 apg 进入
		boolean notch = "apg".equals(node.name);
		String furnaceDesc = notch ? "Lapg;" : "Lnet/minecraft/tileentity/TileEntityFurnace;";
		boolean patched = false;
		for(MethodNode m : node.methods) {
			if("()Z".equals(m.desc)
					&& (notch ? "k".equals(m.name) : ("canSmelt".equals(m.name) || "func_145948_k".equals(m.name)))) {
				for(AbstractInsnNode insn = m.instructions.getFirst(); insn != null; insn = insn.getNext()) {
					if(insn.getOpcode() == Opcodes.IRETURN) {
						InsnList ins = new InsnList();
						ins.add(new VarInsnNode(Opcodes.ALOAD, 0));
						ins.add(new InsnNode(Opcodes.SWAP));
						ins.add(new MethodInsnNode(Opcodes.INVOKESTATIC, MACHINE_HOOK,
								"filterVanillaFurnaceCanSmelt", "(" + furnaceDesc + "Z)Z", false));
						m.instructions.insertBefore(insn, ins);
						patched = true;
					}
				}
			}
		}
		return finish(reader, node, bytes, patched, "TileEntityFurnace.canSmelt");
	}

	// ---- 4. 排液管/储罐气体排放拦截 ----

	private byte[] patchFluidTraitOnRelease(byte[] bytes) {
		ClassReader reader = new ClassReader(bytes);
		ClassNode node = new ClassNode();
		reader.accept(node, 0);
		boolean patched = false;
		String desc = "(Lnet/minecraft/world/World;IIILcom/hbm/inventory/fluid/FluidType;Lcom/hbm/inventory/fluid/tank/FluidTank;Lcom/hbm/inventory/fluid/trait/FluidTrait$FluidReleaseType;I)V";
		for(MethodNode m : node.methods) {
			if("onRelease".equals(m.name) && desc.equals(m.desc) && (m.access & Opcodes.ACC_STATIC) != 0) {
				AbstractInsnNode first = firstRealInsn(m);
				if(first != null) {
					LabelNode cont = new LabelNode();
					InsnList ins = new InsnList();
					ins.add(new VarInsnNode(Opcodes.ALOAD, 0));
					ins.add(new VarInsnNode(Opcodes.ILOAD, 1));
					ins.add(new VarInsnNode(Opcodes.ILOAD, 2));
					ins.add(new VarInsnNode(Opcodes.ILOAD, 3));
					ins.add(new VarInsnNode(Opcodes.ALOAD, 4));
					ins.add(new VarInsnNode(Opcodes.ALOAD, 5));
					ins.add(new VarInsnNode(Opcodes.ALOAD, 6));
					ins.add(new VarInsnNode(Opcodes.ILOAD, 7));
					ins.add(new MethodInsnNode(Opcodes.INVOKESTATIC, FLUID_HOOK,
							"interceptFluidRelease",
							"(Lnet/minecraft/world/World;IIILcom/hbm/inventory/fluid/FluidType;Lcom/hbm/inventory/fluid/tank/FluidTank;Lcom/hbm/inventory/fluid/trait/FluidTrait$FluidReleaseType;I)Z",
							false));
					ins.add(new JumpInsnNode(Opcodes.IFEQ, cont));
					ins.add(new InsnNode(Opcodes.RETURN));
					ins.add(cont);
					addSameFrameIfNeeded(ins, node, first);
					m.instructions.insertBefore(first, ins);
					patched = true;
				}
			}
		}
		return finish(reader, node, bytes, patched, "FluidTrait.onRelease");
	}

	// ---- 5. 污染系统隔离与渲染防冲突 ----

	private byte[] patchPollutionHandler(byte[] bytes) {
		ClassReader reader = new ClassReader(bytes);
		ClassNode node = new ClassNode();
		reader.accept(node, 0);
		boolean patchedInc = false;
		boolean patchedDest = false;
		String incDesc = "(Lnet/minecraft/world/World;IIILcom/hbm/handler/pollution/PollutionHandler$PollutionType;F)V";
		for(MethodNode m : node.methods) {
			if("incrementPollution".equals(m.name) && incDesc.equals(m.desc) && (m.access & Opcodes.ACC_STATIC) != 0) {
				AbstractInsnNode first = firstRealInsn(m);
				if(first != null) {
					LabelNode cont = new LabelNode();
					InsnList ins = new InsnList();
					ins.add(new VarInsnNode(Opcodes.ALOAD, 0));
					ins.add(new VarInsnNode(Opcodes.ILOAD, 1));
					ins.add(new VarInsnNode(Opcodes.ILOAD, 2));
					ins.add(new VarInsnNode(Opcodes.ILOAD, 3));
					ins.add(new VarInsnNode(Opcodes.ALOAD, 4));
					ins.add(new VarInsnNode(Opcodes.FLOAD, 5));
					ins.add(new MethodInsnNode(Opcodes.INVOKESTATIC, POLLUTION_HOOK,
							"shouldDivertPollution",
							"(Lnet/minecraft/world/World;IIILcom/hbm/handler/pollution/PollutionHandler$PollutionType;F)Z",
							false));
					ins.add(new JumpInsnNode(Opcodes.IFEQ, cont));
					ins.add(new InsnNode(Opcodes.RETURN));
					ins.add(cont);
					addSameFrameIfNeeded(ins, node, first);
					m.instructions.insertBefore(first, ins);
					patchedInc = true;
				}
			} else if("handleWorldDestruction".equals(m.name) && "()V".equals(m.desc)) {
				for(AbstractInsnNode insn = m.instructions.getFirst(); insn != null; insn = insn.getNext()) {
					if((insn.getOpcode() == Opcodes.INVOKEVIRTUAL || insn.getOpcode() == Opcodes.INVOKEINTERFACE)
							&& insn instanceof MethodInsnNode) {
						MethodInsnNode mi = (MethodInsnNode) insn;
						if("entrySet".equals(mi.name) && "()Ljava/util/Set;".equals(mi.desc)) {
							InsnList ins = new InsnList();
							ins.add(new MethodInsnNode(Opcodes.INVOKESTATIC, POLLUTION_HOOK,
									"filterDestructionWorlds", "(Ljava/util/Set;)Ljava/util/Set;", false));
							m.instructions.insert(insn, ins);
							patchedDest = true;
							break;
						}
					}
				}
			}
		}
		return finish(reader, node, bytes, patchedInc || patchedDest,
				"PollutionHandler (inc=" + patchedInc + ", dest=" + patchedDest + ")");
	}

	private byte[] patchEntityEffectHandler(byte[] bytes) {
		ClassReader reader = new ClassReader(bytes);
		ClassNode node = new ClassNode();
		reader.accept(node, 0);
		boolean patched = false;
		for(MethodNode m : node.methods) {
			if("handlePollution".equals(m.name) && "(Lnet/minecraft/entity/EntityLivingBase;)V".equals(m.desc)
					&& (m.access & Opcodes.ACC_STATIC) != 0) {
				AbstractInsnNode first = firstRealInsn(m);
				if(first != null) {
					LabelNode cont = new LabelNode();
					InsnList ins = new InsnList();
					ins.add(new VarInsnNode(Opcodes.ALOAD, 0));
					ins.add(new MethodInsnNode(Opcodes.INVOKESTATIC, POLLUTION_HOOK,
							"shouldSkipEntityPollution", "(Lnet/minecraft/entity/EntityLivingBase;)Z", false));
					ins.add(new JumpInsnNode(Opcodes.IFEQ, cont));
					ins.add(new InsnNode(Opcodes.RETURN));
					ins.add(cont);
					addSameFrameIfNeeded(ins, node, first);
					m.instructions.insertBefore(first, ins);
					patched = true;
				}
			}
		}
		return finish(reader, node, bytes, patched, "EntityEffectHandler.handlePollution");
	}

	private byte[] patchModEventHandlerRenderer(byte[] bytes) {
		ClassReader reader = new ClassReader(bytes);
		ClassNode node = new ClassNode();
		reader.accept(node, 0);
		boolean patched = false;
		for(MethodNode m : node.methods) {
			if("thickenFog".equals(m.name) || "tintFog".equals(m.name)) {
				for(AbstractInsnNode insn = m.instructions.getFirst(); insn != null; insn = insn.getNext()) {
					if((insn.getOpcode() == Opcodes.GETFIELD || insn.getOpcode() == Opcodes.GETSTATIC)
							&& insn instanceof FieldInsnNode) {
						FieldInsnNode fi = (FieldInsnNode) insn;
						if("renderSoot".equals(fi.name) && "F".equals(fi.desc)) {
							InsnList ins = new InsnList();
							ins.add(new MethodInsnNode(Opcodes.INVOKESTATIC, POLLUTION_HOOK,
									"filterRenderSoot", "(F)F", false));
							AbstractInsnNode tail = ins.getLast();
							m.instructions.insert(insn, ins);
							insn = tail;
							patched = true;
						}
					}
				}
			}
		}
		return finish(reader, node, bytes, patched, "ModEventHandlerRenderer.sootFog");
	}

	// ---- 6. 欧罗巴暴风运行限制（A/B/C 停摆与干扰 + D 室外效率 -75%） ----

	private byte[] patchStormBooleanFalseGate(byte[] bytes, String clsName, String methodName, String hookMethod) {
		ClassReader reader = new ClassReader(bytes);
		ClassNode node = new ClassNode();
		reader.accept(node, 0);
		boolean patched = false;
		for(MethodNode m : node.methods) {
			if(methodName.equals(m.name) && m.desc.endsWith(")Z")) {
				AbstractInsnNode first = firstRealInsn(m);
				if(first != null) {
					LabelNode cont = new LabelNode();
					InsnList ins = new InsnList();
					ins.add(new VarInsnNode(Opcodes.ALOAD, 0));
					ins.add(new MethodInsnNode(Opcodes.INVOKESTATIC, MACHINE_HOOK,
							hookMethod, "(Lnet/minecraft/tileentity/TileEntity;)Z", false));
					ins.add(new JumpInsnNode(Opcodes.IFEQ, cont));
					ins.add(new InsnNode(Opcodes.ICONST_0));
					ins.add(new InsnNode(Opcodes.IRETURN));
					ins.add(cont);
					addSameFrameIfNeeded(ins, node, first);
					m.instructions.insertBefore(first, ins);
					patched = true;
				}
			}
		}
		return finish(reader, node, bytes, patched, clsName + "." + methodName + " (storm)");
	}

	private byte[] patchSpaceRocketPad(byte[] bytes) {
		ClassReader reader = new ClassReader(bytes);
		ClassNode node = new ClassNode();
		reader.accept(node, 0);
		boolean patched = false;
		for(MethodNode m : node.methods) {
			if("canLaunch".equals(m.name) && "()Z".equals(m.desc)) {
				AbstractInsnNode first = firstRealInsn(m);
				if(first != null) {
					LabelNode cont = new LabelNode();
					InsnList ins = new InsnList();
					ins.add(new VarInsnNode(Opcodes.ALOAD, 0));
					ins.add(new MethodInsnNode(Opcodes.INVOKESTATIC, MACHINE_HOOK,
							"isStormBlockedLaunch", "(Lnet/minecraft/tileentity/TileEntity;)Z", false));
					ins.add(new JumpInsnNode(Opcodes.IFEQ, cont));
					ins.add(new InsnNode(Opcodes.ICONST_0));
					ins.add(new InsnNode(Opcodes.IRETURN));
					ins.add(cont);
					addSameFrameIfNeeded(ins, node, first);
					m.instructions.insertBefore(first, ins);
					patched = true;
				}
			} else if("launch".equals(m.name) && "(Lnet/minecraft/entity/player/EntityPlayer;)V".equals(m.desc)) {
				AbstractInsnNode first = firstRealInsn(m);
				if(first != null) {
					LabelNode cont = new LabelNode();
					InsnList ins = new InsnList();
					ins.add(new VarInsnNode(Opcodes.ALOAD, 0));
					ins.add(new VarInsnNode(Opcodes.ALOAD, 1));
					ins.add(new MethodInsnNode(Opcodes.INVOKESTATIC, MACHINE_HOOK,
							"blockRocketLaunchWithMsg",
							"(Lnet/minecraft/tileentity/TileEntity;Lnet/minecraft/entity/player/EntityPlayer;)Z", false));
					ins.add(new JumpInsnNode(Opcodes.IFEQ, cont));
					ins.add(new InsnNode(Opcodes.RETURN));
					ins.add(cont);
					addSameFrameIfNeeded(ins, node, first);
					m.instructions.insertBefore(first, ins);
					patched = true;
				}
			} else if("findIssues".equals(m.name) && "()Ljava/util/List;".equals(m.desc)) {
				for(AbstractInsnNode insn = m.instructions.getFirst(); insn != null; insn = insn.getNext()) {
					if(insn.getOpcode() == Opcodes.ARETURN) {
						InsnList ins = new InsnList();
						ins.add(new InsnNode(Opcodes.DUP));
						ins.add(new VarInsnNode(Opcodes.ALOAD, 0));
						ins.add(new InsnNode(Opcodes.SWAP));
						ins.add(new MethodInsnNode(Opcodes.INVOKESTATIC, MACHINE_HOOK,
								"appendRocketStormIssue",
								"(Lnet/minecraft/tileentity/TileEntity;Ljava/util/List;)V", false));
						m.instructions.insertBefore(insn, ins);
						patched = true;
					}
				}
			}
		}
		return finish(reader, node, bytes, patched, "TileEntityLaunchPadRocket (storm)");
	}

	private byte[] patchSpaceTransporterRocket(byte[] bytes) {
		ClassReader reader = new ClassReader(bytes);
		ClassNode node = new ClassNode();
		reader.accept(node, 0);
		boolean patched = false;
		for(MethodNode m : node.methods) {
			if("canSend".equals(m.name) && m.desc.endsWith(")Z")) {
				AbstractInsnNode first = firstRealInsn(m);
				if(first != null) {
					LabelNode cont = new LabelNode();
					InsnList ins = new InsnList();
					ins.add(new VarInsnNode(Opcodes.ALOAD, 0));
					ins.add(new VarInsnNode(Opcodes.ALOAD, 1));
					ins.add(new MethodInsnNode(Opcodes.INVOKESTATIC, MACHINE_HOOK,
							"isStormBlockedTransporter",
							"(Lnet/minecraft/tileentity/TileEntity;Lnet/minecraft/tileentity/TileEntity;)Z", false));
					ins.add(new JumpInsnNode(Opcodes.IFEQ, cont));
					ins.add(new InsnNode(Opcodes.ICONST_0));
					ins.add(new InsnNode(Opcodes.IRETURN));
					ins.add(cont);
					addSameFrameIfNeeded(ins, node, first);
					m.instructions.insertBefore(first, ins);
					patched = true;
				}
			}
		}
		return finish(reader, node, bytes, patched, "TileEntityTransporterRocket.canSend (storm)");
	}

	private byte[] patchSatDockStorm(byte[] bytes) {
		ClassReader reader = new ClassReader(bytes);
		ClassNode node = new ClassNode();
		reader.accept(node, 0);
		boolean patched = false;
		for(MethodNode m : node.methods) {
			if(!isUpdateEntity(m)) continue;
			for(AbstractInsnNode insn = m.instructions.getFirst(); insn != null; insn = insn.getNext()) {
				if(insn.getOpcode() == Opcodes.INVOKEVIRTUAL && insn instanceof MethodInsnNode) {
					MethodInsnNode mi = (MethodInsnNode) insn;
					if("getSatFromFreq".equals(mi.name)
							&& "(I)Lcom/hbm/saveddata/satellites/SatelliteBase;".equals(mi.desc)) {
						InsnList ins = new InsnList();
						ins.add(new VarInsnNode(Opcodes.ALOAD, 0));
						ins.add(new InsnNode(Opcodes.SWAP));
						ins.add(new MethodInsnNode(Opcodes.INVOKESTATIC, MACHINE_HOOK,
								"filterSatDockTarget",
								"(Lnet/minecraft/tileentity/TileEntity;Lcom/hbm/saveddata/satellites/SatelliteBase;)Lcom/hbm/saveddata/satellites/SatelliteBase;",
								false));
						AbstractInsnNode tail = ins.getLast();
						m.instructions.insert(insn, ins);
						insn = tail;
						patched = true;
					}
				}
			}
		}
		return finish(reader, node, bytes, patched, "TileEntityMachineSatDock (storm)");
	}

	private byte[] patchStormPutBooleanField(byte[] bytes, String clsName, String fieldName) {
		ClassReader reader = new ClassReader(bytes);
		ClassNode node = new ClassNode();
		reader.accept(node, 0);
		boolean patched = false;
		for(MethodNode m : node.methods) {
			if(!isUpdateEntity(m)) continue;
			for(AbstractInsnNode insn = m.instructions.getFirst(); insn != null; insn = insn.getNext()) {
				if(insn.getOpcode() == Opcodes.PUTFIELD && insn instanceof FieldInsnNode) {
					FieldInsnNode fi = (FieldInsnNode) insn;
					if(fieldName.equals(fi.name) && "Z".equals(fi.desc)) {
						InsnList ins = new InsnList();
						ins.add(new VarInsnNode(Opcodes.ALOAD, 0));
						ins.add(new InsnNode(Opcodes.SWAP));
						ins.add(new MethodInsnNode(Opcodes.INVOKESTATIC, MACHINE_HOOK,
								"filterStormBoolean", "(Lnet/minecraft/tileentity/TileEntity;Z)Z", false));
						m.instructions.insertBefore(insn, ins);
						patched = true;
					}
				}
			}
		}
		return finish(reader, node, bytes, patched, clsName + "." + fieldName + " (storm)");
	}

	private byte[] patchSolarMirrorStorm(byte[] bytes) {
		ClassReader reader = new ClassReader(bytes);
		ClassNode node = new ClassNode();
		reader.accept(node, 0);
		boolean patched = false;
		for(MethodNode m : node.methods) {
			if(!isUpdateEntity(m)) continue;
			for(AbstractInsnNode insn = m.instructions.getFirst(); insn != null; insn = insn.getNext()) {
				if(insn.getOpcode() == Opcodes.PUTFIELD && insn instanceof FieldInsnNode) {
					FieldInsnNode fi = (FieldInsnNode) insn;
					if("isOn".equals(fi.name) && "Z".equals(fi.desc)) {
						InsnList ins = new InsnList();
						ins.add(new VarInsnNode(Opcodes.ALOAD, 0));
						ins.add(new InsnNode(Opcodes.SWAP));
						ins.add(new MethodInsnNode(Opcodes.INVOKESTATIC, MACHINE_HOOK,
								"filterStormBoolean", "(Lnet/minecraft/tileentity/TileEntity;Z)Z", false));
						m.instructions.insertBefore(insn, ins);
						patched = true;
					}
				} else if(insn.getOpcode() == Opcodes.IADD) {
					AbstractInsnNode next = insn.getNext();
					if(next != null && next.getOpcode() == Opcodes.PUTFIELD && next instanceof FieldInsnNode) {
						FieldInsnNode fi = (FieldInsnNode) next;
						if("heat".equals(fi.name) && "I".equals(fi.desc)) {
							InsnList ins = new InsnList();
							ins.add(new VarInsnNode(Opcodes.ALOAD, 0));
							ins.add(new InsnNode(Opcodes.SWAP));
							ins.add(new MethodInsnNode(Opcodes.INVOKESTATIC, MACHINE_HOOK,
									"filterSolarMirrorHeat", "(Lnet/minecraft/tileentity/TileEntity;I)I", false));
							m.instructions.insertBefore(insn, ins);
							patched = true;
						}
					}
				}
			}
		}
		return finish(reader, node, bytes, patched, "TileEntitySolarMirror (storm)");
	}

	private byte[] patchSpaceSolarPanelStorm(byte[] bytes) {
		ClassReader reader = new ClassReader(bytes);
		ClassNode node = new ClassNode();
		reader.accept(node, 0);
		boolean patched = false;
		for(MethodNode m : node.methods) {
			if("getOutput".equals(m.name) && "(I)J".equals(m.desc)) {
				AbstractInsnNode first = firstRealInsn(m);
				if(first != null) {
					LabelNode cont = new LabelNode();
					InsnList ins = new InsnList();
					ins.add(new VarInsnNode(Opcodes.ALOAD, 0));
					ins.add(new MethodInsnNode(Opcodes.INVOKESTATIC, MACHINE_HOOK,
							"isEuropaStormActiveAt", "(Lnet/minecraft/tileentity/TileEntity;)Z", false));
					ins.add(new JumpInsnNode(Opcodes.IFEQ, cont));
					ins.add(new InsnNode(Opcodes.LCONST_0));
					ins.add(new InsnNode(Opcodes.LRETURN));
					ins.add(cont);
					addSameFrameIfNeeded(ins, node, first);
					m.instructions.insertBefore(first, ins);
					patched = true;
				}
			}
		}
		return finish(reader, node, bytes, patched, "TileEntityMachineSolarPanel (storm)");
	}

	private byte[] patchRadarStormJam(byte[] bytes) {
		ClassReader reader = new ClassReader(bytes);
		ClassNode node = new ClassNode();
		reader.accept(node, 0);
		boolean patched = false;
		for(MethodNode m : node.methods) {
			if("allocateTargets".equals(m.name) && "()V".equals(m.desc)) {
				AbstractInsnNode first = firstRealInsn(m);
				if(first != null) {
					LabelNode cont = new LabelNode();
					InsnList ins = new InsnList();
					ins.add(new VarInsnNode(Opcodes.ALOAD, 0));
					ins.add(new MethodInsnNode(Opcodes.INVOKESTATIC, MACHINE_HOOK,
							"tryStormJamRadar", "(Lnet/minecraft/tileentity/TileEntity;)Z", false));
					ins.add(new JumpInsnNode(Opcodes.IFEQ, cont));
					ins.add(new InsnNode(Opcodes.RETURN));
					ins.add(cont);
					addSameFrameIfNeeded(ins, node, first);
					m.instructions.insertBefore(first, ins);
					patched = true;
				}
			}
		}
		return finish(reader, node, bytes, patched, "TileEntityMachineRadarNT (storm jam)");
	}

	private byte[] patchStormGetIntField(byte[] bytes, String clsName, String fieldName, String hookMethod) {
		ClassReader reader = new ClassReader(bytes);
		ClassNode node = new ClassNode();
		reader.accept(node, 0);
		boolean patched = false;
		for(MethodNode m : node.methods) {
			if(!isUpdateEntity(m)) continue;
			for(AbstractInsnNode insn = m.instructions.getFirst(); insn != null; insn = insn.getNext()) {
				if(insn.getOpcode() == Opcodes.GETFIELD && insn instanceof FieldInsnNode) {
					FieldInsnNode fi = (FieldInsnNode) insn;
					if(fieldName.equals(fi.name) && "I".equals(fi.desc)) {
						InsnList ins = new InsnList();
						ins.add(new VarInsnNode(Opcodes.ALOAD, 0));
						ins.add(new InsnNode(Opcodes.SWAP));
						ins.add(new MethodInsnNode(Opcodes.INVOKESTATIC, MACHINE_HOOK,
								hookMethod, "(Lnet/minecraft/tileentity/TileEntity;I)I", false));
						AbstractInsnNode tail = ins.getLast();
						m.instructions.insert(insn, ins);
						insn = tail;
						patched = true;
					}
				}
			}
		}
		return finish(reader, node, bytes, patched, clsName + "." + fieldName + " (storm)");
	}

	private byte[] patchSatLinkStorm(byte[] bytes) {
		ClassReader reader = new ClassReader(bytes);
		ClassNode node = new ClassNode();
		reader.accept(node, 0);
		boolean patched = false;
		for(MethodNode m : node.methods) {
			if(isUpdateEntity(m)) {
				for(AbstractInsnNode insn = m.instructions.getFirst(); insn != null; insn = insn.getNext()) {
					if(insn.getOpcode() == Opcodes.PUTFIELD && insn instanceof FieldInsnNode) {
						FieldInsnNode fi = (FieldInsnNode) insn;
						if("connected".equals(fi.name) && "Z".equals(fi.desc)) {
							InsnList ins = new InsnList();
							ins.add(new VarInsnNode(Opcodes.ALOAD, 0));
							ins.add(new InsnNode(Opcodes.SWAP));
							ins.add(new MethodInsnNode(Opcodes.INVOKESTATIC, MACHINE_HOOK,
									"filterStormBoolean", "(Lnet/minecraft/tileentity/TileEntity;Z)Z", false));
							m.instructions.insertBefore(insn, ins);
							patched = true;
						}
					}
				}
			} else if("runRORFunction".equals(m.name)
					&& "(Ljava/lang/String;[Ljava/lang/String;)Ljava/lang/String;".equals(m.desc)) {
				AbstractInsnNode first = firstRealInsn(m);
				if(first != null) {
					LabelNode cont = new LabelNode();
					InsnList ins = new InsnList();
					ins.add(new VarInsnNode(Opcodes.ALOAD, 0));
					ins.add(new VarInsnNode(Opcodes.ALOAD, 1));
					ins.add(new MethodInsnNode(Opcodes.INVOKESTATIC, MACHINE_HOOK,
							"isSatLinkTxBlocked",
							"(Lnet/minecraft/tileentity/TileEntity;Ljava/lang/String;)Z", false));
					ins.add(new JumpInsnNode(Opcodes.IFEQ, cont));
					ins.add(new InsnNode(Opcodes.ACONST_NULL));
					ins.add(new InsnNode(Opcodes.ARETURN));
					ins.add(cont);
					addSameFrameIfNeeded(ins, node, first);
					m.instructions.insertBefore(first, ins);
					patched = true;
				}
			}
		}
		return finish(reader, node, bytes, patched, "TileEntityMachineSatLink (storm)");
	}

	private byte[] patchSpaceStardarStorm(byte[] bytes) {
		ClassReader reader = new ClassReader(bytes);
		ClassNode node = new ClassNode();
		reader.accept(node, 0);
		boolean patched = false;
		for(MethodNode m : node.methods) {
			if("receiveControl".equals(m.name)
					&& "(Lnet/minecraft/entity/player/EntityPlayer;Lnet/minecraft/nbt/NBTTagCompound;)V".equals(m.desc)) {
				AbstractInsnNode first = firstRealInsn(m);
				if(first != null) {
					LabelNode cont = new LabelNode();
					InsnList ins = new InsnList();
					ins.add(new VarInsnNode(Opcodes.ALOAD, 0));
					ins.add(new VarInsnNode(Opcodes.ALOAD, 1));
					ins.add(new MethodInsnNode(Opcodes.INVOKESTATIC, MACHINE_HOOK,
							"blockStardarControlWithMsg",
							"(Lnet/minecraft/tileentity/TileEntity;Lnet/minecraft/entity/player/EntityPlayer;)Z", false));
					ins.add(new JumpInsnNode(Opcodes.IFEQ, cont));
					ins.add(new InsnNode(Opcodes.RETURN));
					ins.add(cont);
					addSameFrameIfNeeded(ins, node, first);
					m.instructions.insertBefore(first, ins);
					patched = true;
				}
			}
		}
		return finish(reader, node, bytes, patched, "TileEntityMachineStardar (storm)");
	}

	private byte[] patchMachineIntakeStorm(byte[] bytes) {
		ClassReader reader = new ClassReader(bytes);
		ClassNode node = new ClassNode();
		reader.accept(node, 0);
		boolean patched = false;
		for(MethodNode m : node.methods) {
			if(!isUpdateEntity(m)) continue;
			for(AbstractInsnNode insn = m.instructions.getFirst(); insn != null; insn = insn.getNext()) {
				if(insn.getOpcode() == Opcodes.INVOKEVIRTUAL && insn instanceof MethodInsnNode) {
					MethodInsnNode mi = (MethodInsnNode) insn;
					if("com/hbm/inventory/fluid/tank/FluidTank".equals(mi.owner)
							&& "setFill".equals(mi.name) && "(I)V".equals(mi.desc)) {
						InsnList ins = new InsnList();
						ins.add(new VarInsnNode(Opcodes.ALOAD, 0));
						ins.add(new MethodInsnNode(Opcodes.INVOKESTATIC, MACHINE_HOOK,
								"filterMachineIntakeFill", "(ILnet/minecraft/tileentity/TileEntity;)I", false));
						m.instructions.insertBefore(insn, ins);
						patched = true;
					}
				}
			}
		}
		return finish(reader, node, bytes, patched, "TileEntityMachineIntake (storm -75%)");
	}

	private byte[] patchAtmoCompressorStorm(byte[] bytes) {
		ClassReader reader = new ClassReader(bytes);
		ClassNode node = new ClassNode();
		reader.accept(node, 0);
		boolean patched = false;
		for(MethodNode m : node.methods) {
			if("hasPower".equals(m.name) && "()Z".equals(m.desc)) {
				for(AbstractInsnNode insn = m.instructions.getFirst(); insn != null; insn = insn.getNext()) {
					if(insn.getOpcode() == Opcodes.IRETURN) {
						InsnList ins = new InsnList();
						ins.add(new VarInsnNode(Opcodes.ALOAD, 0));
						ins.add(new InsnNode(Opcodes.SWAP));
						ins.add(new MethodInsnNode(Opcodes.INVOKESTATIC, MACHINE_HOOK,
								"filterAtmoCompressorHasPower",
								"(Lnet/minecraft/tileentity/TileEntity;Z)Z", false));
						m.instructions.insertBefore(insn, ins);
						patched = true;
					}
				}
			}
		}
		return finish(reader, node, bytes, patched, "TileEntityAtmosphericCompressor (storm -75%)");
	}

	private byte[] patchAtmoTowerStorm(byte[] bytes) {
		ClassReader reader = new ClassReader(bytes);
		ClassNode node = new ClassNode();
		reader.accept(node, 0);
		boolean patched = false;
		for(MethodNode m : node.methods) {
			if(!isUpdateEntity(m)) continue;
			int minCount = 0;
			for(AbstractInsnNode insn = m.instructions.getFirst(); insn != null; insn = insn.getNext()) {
				if(insn.getOpcode() == Opcodes.INVOKESTATIC && insn instanceof MethodInsnNode) {
					MethodInsnNode mi = (MethodInsnNode) insn;
					if("java/lang/Math".equals(mi.owner) && "min".equals(mi.name) && "(II)I".equals(mi.desc)) {
						minCount++;
						if(minCount == 2) {
							InsnList ins = new InsnList();
							ins.add(new VarInsnNode(Opcodes.ALOAD, 0));
							ins.add(new InsnNode(Opcodes.SWAP));
							ins.add(new MethodInsnNode(Opcodes.INVOKESTATIC, MACHINE_HOOK,
									"filterAtmoTowerConvert", "(Lnet/minecraft/tileentity/TileEntity;I)I", false));
							AbstractInsnNode tail = ins.getLast();
							m.instructions.insert(insn, ins);
							insn = tail;
							patched = true;
							break;
						}
					}
				}
			}
		}
		return finish(reader, node, bytes, patched, "TileEntityDeuteriumExtractor/AtmoTower (storm -75%)");
	}

	private byte[] patchSpaceAirBridge(byte[] bytes, String hookMethod, String tag) {
		ClassReader reader = new ClassReader(bytes);
		ClassNode node = new ClassNode();
		reader.accept(node, 0);
		boolean patched = false;
		for(MethodNode m : node.methods) {
			if(!isUpdateEntity(m)) continue;
			AbstractInsnNode first = firstRealInsn(m);
			if(first != null) {
				InsnList ins = new InsnList();
				ins.add(new VarInsnNode(Opcodes.ALOAD, 0));
				ins.add(new MethodInsnNode(Opcodes.INVOKESTATIC, SPACE_AIR_HOOK,
						hookMethod, "(Ljava/lang/Object;)V", false));
				m.instructions.insertBefore(first, ins);
				patched = true;
			}
		}
		return finish(reader, node, bytes, patched, tag);
	}

	// ---- 工具方法 ----

	private static boolean isUpdateEntity(MethodNode m) {
		return "()V".equals(m.desc) && ("updateEntity".equals(m.name) || "func_145845_h".equals(m.name));
	}

	private static AbstractInsnNode firstRealInsn(MethodNode m) {
		AbstractInsnNode insn = m.instructions.getFirst();
		while(insn != null && (insn instanceof LabelNode || insn instanceof LineNumberNode)) {
			insn = insn.getNext();
		}
		return insn;
	}

	private static void addSameFrameIfNeeded(InsnList ins, ClassNode node, AbstractInsnNode first) {
		if((node.version & 0xFFFF) >= Opcodes.V1_6 && !(first instanceof FrameNode)) {
			ins.add(new FrameNode(Opcodes.F_SAME, 0, null, 0, null));
		}
	}

	private static byte[] finish(ClassReader reader, ClassNode node, byte[] original, boolean patched, String tag) {
		if(!patched) return original;
		System.out.println("[MakeNTMGreatAgain] 欧罗巴环境补丁已注入: " + tag);
		ClassWriter writer = new ClassWriter(reader, ClassWriter.COMPUTE_MAXS);
		node.accept(writer);
		return writer.toByteArray();
	}
}
