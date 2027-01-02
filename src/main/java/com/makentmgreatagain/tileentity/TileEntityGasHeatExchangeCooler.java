package com.makentmgreatagain.tileentity;

import com.hbm.blocks.BlockDummyable;
import com.hbm.inventory.fluid.FluidType;
import com.hbm.inventory.fluid.Fluids;
import com.hbm.inventory.fluid.tank.FluidTank;
import com.hbm.items.machine.IItemFluidIdentifier;
import com.hbm.lib.Library;
import com.hbm.tileentity.TileEntityMachineBase;
import com.hbm.tileentity.TilePort.PortDef;
import com.makentmgreatagain.corebound.CoreboundMode;
import com.makentmgreatagain.corebound.CoreboundThermalEngine;
import com.makentmgreatagain.europa.EuropaCleanRoomManager;
import com.makentmgreatagain.europa.EuropaRoomAtmosphere;
import com.makentmgreatagain.recipes.GasHeatExchangeCoolerRecipes;
import com.makentmgreatagain.recipes.GasHeatExchangeCoolerRecipes.FluidCoolantEntry;
import com.makentmgreatagain.recipes.GasHeatExchangeCoolerRecipes.SolidCoolantEntry;
import com.makentmgreatagain.util.AddonRedstoneHelper;

import api.hbm.energymk2.IEnergyReceiverMK2;
import api.hbm.fluidmk2.IFluidStandardTransceiverMK2;
import api.hbm.redstoneoverradio.IRORValueProvider;
import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import io.netty.buffer.ByteBuf;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.AxisAlignedBB;
import net.minecraftforge.common.util.ForgeDirection;

/**
 * 气体吸收冷却塔（2×2×2）核心 TileEntity：
 * <ul>
 *   <li><b>纯环境实时吸热（不存热）</b>：全局最低 45°C 启动，按介质物理温度门槛生效（如 60°C 放水无效，≥100°C 放水才汽化出蒸汽），
 *       环境越热转化速率与吸热制冷量越高；</li>
 *   <li><b>严格分轨互斥</b>：只能纯「流体→流体」（左罐→右罐）或纯「物品→物品」（左槽→右槽）；
 *       若左罐有流体且左槽同时放有非流体识别码物品，立刻判定混轨冲突并双轨停机；</li>
 *   <li><b>落日七号联动</b>：密闭室内按 1 Hz 叠加制冷，室外形成半径 8 格局地低温罩；自身免疫高温过热停机。</li>
 * </ul>
 */
public class TileEntityGasHeatExchangeCooler extends TileEntityMachineBase
		implements IEnergyReceiverMK2, IFluidStandardTransceiverMK2, IRORValueProvider {

	public static final long MAX_POWER = 200_000L;
	public static final int TANK_CAPACITY = 16_000;
	public static final float OUTDOOR_COOL_RADIUS = 8.0F;
	public static final float INDOOR_PLUME_RADIUS = 11.0F;
	/** 温度门槛防抖滞回（°C）：启动须达到门槛温度，运行中跌破「门槛 - 3°C」才暂停，杜绝边界高频启停抽搐。 */
	public static final float TEMP_HYSTERESIS_C = 3.0F;

	public static final int SLOT_INPUT   = 0;
	public static final int SLOT_OUTPUT  = 1;
	public static final int SLOT_BATTERY = 2;

	public static final byte MODE_IDLE  = 0;
	public static final byte MODE_FLUID = 1;
	public static final byte MODE_SOLID = 2;

	public static final byte BLOCKED_NONE         = 0;
	public static final byte BLOCKED_REDSTONE     = 1;
	public static final byte BLOCKED_MIXED        = 2; // 流体与物品混放，双轨禁止运行
	public static final byte BLOCKED_NO_POWER     = 3;
	public static final byte BLOCKED_TEMP_TOO_LOW = 4; // 实时环境温度低于 45°C 或低于介质所需门槛
	public static final byte BLOCKED_NO_INPUT      = 5;
	public static final byte BLOCKED_OUT_FULL      = 6;
	public static final byte BLOCKED_TEMP_TOO_HIGH = 7; // 环境超过当前冷媒最高耐热上限，需换更高阶冷媒

	public long power;
	public final FluidTank[] tanks = new FluidTank[2];

	public boolean isOn;
	public byte activeMode = MODE_IDLE;
	public byte blockedReason = BLOCKED_NONE;
	public boolean inSealedRoom;
	public float activeCoolingC;
	public float ambientTempC = 22.0F;
	public float requiredTempC = GasHeatExchangeCoolerRecipes.MIN_OPERATING_TEMP_C;
	public float floorTempC = 16.0F;
	public float maxTempC = 0.0F; // <=0 表示无上限
	public float animProgress;     // 0.0..100.0，驱动 GUI 换热火焰箭头动画（暂停时原地定格）
	public float animRatePerTick;  // 当前每 tick 进度步长（供客户端 60 FPS 平滑插值，停机为 0）

	// 固态物品→物品当前进度（不存热，只记物品加工进度，暂停原地保留）
	public float solidProgress;
	public int solidDuration = 100;
	private byte lastTrackMode = MODE_IDLE;
	private int lastSolidItemId = -1;
	private int lastSolidMeta = -1;

	// 客户端丝滑进度条插值与顶置风扇动画状态
	private float clientAnim;
	private float prevClientAnim;
	private boolean clientAnimInit;
	public float fanSpin;
	public float prevFanSpin;
	private float fanSpeed;

	private int roomRetryCooldown = -1;
	private int roomRetryBackoff = 20;
	private boolean lastSyncedOn;
	private byte lastSyncedMode = -1;
	private byte lastSyncedBlocked = -1;
	private int lastComparator = -1;
	protected PortDef[] cachedPorts;
	private AxisAlignedBB bb;

	public TileEntityGasHeatExchangeCooler() {
		super(3);
		this.tanks[0] = new FluidTank(Fluids.COOLANT, TANK_CAPACITY);
		this.tanks[1] = new FluidTank(Fluids.COOLANT_HOT, TANK_CAPACITY);
	}

	@Override
	public String getName() {
		return "container.gas_heat_exchange_cooler";
	}

	@Override
	public boolean isItemValidForSlot(int slot, ItemStack stack) {
		if(stack == null) return false;
		if(slot == SLOT_INPUT) {
			return (stack.getItem() instanceof IItemFluidIdentifier)
					|| GasHeatExchangeCoolerRecipes.isSupportedSolid(stack);
		}
		if(slot == SLOT_BATTERY) {
			return stack.getItem() instanceof api.hbm.energymk2.IBatteryItem;
		}
		return false;
	}

	@Override
	public boolean canInsertItem(int slot, ItemStack stack, int side) {
		// 禁止漏斗/管道等自动化向输入槽强塞流体识别码导致静默切换清空冷媒罐（玩家手动放槽不受影响）
		if(slot == SLOT_INPUT && stack != null && stack.getItem() instanceof IItemFluidIdentifier) {
			return false;
		}
		return isItemValidForSlot(slot, stack);
	}

	@Override
	public boolean canExtractItem(int slot, ItemStack stack, int side) {
		return slot == SLOT_OUTPUT;
	}

	@Override
	public int[] getAccessibleSlotsFromSide(int side) {
		return new int[] { SLOT_INPUT, SLOT_OUTPUT };
	}

	/** 2×2 底座后侧与侧方电力/流体通用接口（同坐标多方向合并进单个 PortDef，避免 TilePort.manyToMany 吞掉 Power_port 导电口）。 */
	public PortDef[] getPorts() {
		if(cachedPorts == null) {
			ForgeDirection dir = ForgeDirection.getOrientation(this.getBlockMetadata() - BlockDummyable.offset);
			if(dir == ForgeDirection.UNKNOWN || dir == ForgeDirection.UP || dir == ForgeDirection.DOWN) {
				dir = ForgeDirection.NORTH;
			}
			ForgeDirection left = dir.getRotation(ForgeDirection.UP);
			ForgeDirection right = left.getOpposite();
			ForgeDirection back = dir.getOpposite();

			int bx1 = xCoord + back.offsetX, bz1 = zCoord + back.offsetZ;
			int bx2 = xCoord + back.offsetX + left.offsetX, bz2 = zCoord + back.offsetZ + left.offsetZ;
			int fx2 = xCoord + left.offsetX, fz2 = zCoord + left.offsetZ;

			cachedPorts = new PortDef[] {
				PortDef.make(bx1, yCoord, bz1, back, right),
				PortDef.make(bx2, yCoord, bz2, back, left),
				PortDef.make(xCoord, yCoord, zCoord, right),
				PortDef.make(fx2, yCoord, fz2, left)
			};
		}
		return cachedPorts;
	}

	/** 快捷切换左罐冷媒类型（仅接受注册冷媒；同型不清空，右罐含余液时绝不无条件清零吞液）。 */
	public boolean setCoolantType(FluidType type) {
		FluidCoolantEntry entry = GasHeatExchangeCoolerRecipes.matchFluid(type);
		if(entry == null) return false;
		boolean changed = false;
		if(tanks[0].getTankType() != entry.input) {
			tanks[0].setTankType(entry.input);
			tanks[0].setFill(0);
			if(this.lastTrackMode == MODE_FLUID) {
				this.animProgress = 0.0F;
			}
			changed = true;
		}
		if(entry.output != Fluids.NONE && tanks[1].getFill() <= 0 && tanks[1].getTankType() != entry.output) {
			tanks[1].setTankType(entry.output);
			changed = true;
		}
		if(changed) {
			this.markDirty();
		}
		return changed;
	}

	/** 供客户端 GUI 读取经过 partialTicks 帧间插值的丝滑进度（0..100，暂停时原地定格）。 */
	@SideOnly(Side.CLIENT)
	public float getInterpolatedAnimProgress(float partialTicks) {
		if(!this.isOn) {
			return Math.max(0.0F, Math.min(100.0F, this.animProgress));
		}
		float p0 = this.prevClientAnim;
		float p1 = this.clientAnim;
		// 流体循环动画跨过 100→0 边界时不反向回拉
		if(this.activeMode == MODE_FLUID && (p1 - p0) < -50.0F) {
			p1 += 100.0F;
		}
		float v = p0 + (p1 - p0) * partialTicks;
		if(this.activeMode == MODE_FLUID) {
			v = v % 100.0F;
			if(v < 0.0F) v += 100.0F;
			return v;
		}
		return Math.max(0.0F, Math.min(100.0F, v));
	}

	private void clearProgressState() {
		this.solidProgress = 0.0F;
		this.animProgress = 0.0F;
		this.lastTrackMode = MODE_IDLE;
		this.lastSolidItemId = -1;
		this.lastSolidMeta = -1;
	}

	/** 左槽是否放有非流体识别码的实体物品。 */
	private boolean hasNonIdentifierItemInInput() {
		ItemStack st = slots[SLOT_INPUT];
		return st != null && st.getItem() != null && !(st.getItem() instanceof IItemFluidIdentifier);
	}

	@Override
	public void updateEntity() {
		if(worldObj == null) return;

		if(worldObj.isRemote) {
			this.prevFanSpin = this.fanSpin;
			if(this.isOn) {
				// 5 叶风扇相邻叶片夹角 72°；16°/tick（远低于 36° 奈奎斯特频闪限）保证顺滑正向旋转、无倒转车轮效应
				this.fanSpeed = Math.min(16.0F, this.fanSpeed + 1.2F);
			} else {
				this.fanSpeed = Math.max(0.0F, this.fanSpeed - 0.8F);
			}
			this.fanSpin += this.fanSpeed;
			if(this.fanSpin >= 360.0F) {
				this.fanSpin -= 360.0F;
				this.prevFanSpin -= 360.0F;
			}

			// 客户端每 tick 按服务端下发速率平滑推进进度条并温和校正漂移，停机瞬间精准定格
			if(!this.clientAnimInit) {
				this.clientAnim = this.animProgress;
				this.prevClientAnim = this.animProgress;
				this.clientAnimInit = true;
			} else if(this.isOn && this.animRatePerTick > 0.001F) {
				this.prevClientAnim = this.clientAnim;
				this.clientAnim += this.animRatePerTick;
				if(this.activeMode == MODE_FLUID) {
					this.clientAnim %= 100.0F;
					float diff = this.animProgress - this.clientAnim;
					if(diff > 50.0F) diff -= 100.0F;
					else if(diff < -50.0F) diff += 100.0F;
					this.clientAnim = (this.clientAnim + diff * 0.25F + 100.0F) % 100.0F;
				} else {
					if(this.clientAnim > 100.0F) this.clientAnim = 100.0F;
					this.clientAnim += (this.animProgress - this.clientAnim) * 0.25F;
					if(this.clientAnim < 0.0F) this.clientAnim = 0.0F;
					else if(this.clientAnim > 100.0F) this.clientAnim = 100.0F;
				}
			} else {
				this.clientAnim = this.animProgress;
				this.prevClientAnim = this.animProgress;
			}
			return;
		}

		// 左槽插入流体识别码时自动切换左罐类型（不触发混放冲突）
		if(slots[SLOT_INPUT] != null && slots[SLOT_INPUT].getItem() instanceof IItemFluidIdentifier) {
			FluidType idType = ((IItemFluidIdentifier) slots[SLOT_INPUT].getItem())
					.getType(worldObj, xCoord, yCoord, zCoord, slots[SLOT_INPUT]);
			if(idType != null && idType != tanks[0].getTankType()) {
				setCoolantType(idType);
			}
		}

		FluidCoolantEntry curFluidEntry = GasHeatExchangeCoolerRecipes.matchFluid(tanks[0].getTankType());
		if(curFluidEntry != null && curFluidEntry.output != Fluids.NONE
				&& tanks[1].getTankType() != curFluidEntry.output && tanks[1].getFill() <= 0) {
			tanks[1].setTankType(curFluidEntry.output);
		}

		PortDef[] ports = getPorts();
		this.setupAllPorts(ports);
		this.updatePortPIFIFO();

		this.power = Library.chargeTEFromItems(slots, SLOT_BATTERY, this.power, MAX_POWER);

		boolean corebound = CoreboundMode.isCoreboundWorld(worldObj);
		if(corebound) {
			if(this.roomRetryCooldown < 0) {
				this.roomRetryCooldown = Math.abs((xCoord * 31) ^ zCoord) % 40;
			} else if(this.roomRetryCooldown > 0) {
				this.roomRetryCooldown--;
			}
			EuropaRoomAtmosphere probed = EuropaCleanRoomManager.getRoomAtmosphereAtColumn(worldObj, xCoord, yCoord, zCoord, 1);
			if(probed != null) {
				this.roomRetryBackoff = 20;
				this.roomRetryCooldown = 0;
			} else if(EuropaCleanRoomManager.isMultiGasSystemEnabled(worldObj) && this.roomRetryCooldown <= 0) {
				EuropaRoomAtmosphere act = EuropaCleanRoomManager.tryActivateRoomAt(worldObj, xCoord, yCoord + 1, zCoord);
				if(act != null) {
					this.roomRetryBackoff = 20;
					this.roomRetryCooldown = 0;
				} else {
					this.roomRetryCooldown = this.roomRetryBackoff;
					this.roomRetryBackoff = Math.min(600, this.roomRetryBackoff * 2);
				}
			}
		}

		// 每 10 tick（0.5s）刷新一次实时环境温度（不存热，自动排除自身冷羽/冷罩防自锁闪烁）
		if((worldObj.getTotalWorldTime() + xCoord + zCoord) % 10L == 0L) {
			this.ambientTempC = CoreboundThermalEngine.queryAmbientIntakeTempC(
					worldObj, xCoord, yCoord + 1, zCoord, xCoord, yCoord + 1, zCoord);
		}

		boolean wasOn = this.isOn;
		boolean rsPaused = AddonRedstoneHelper.isPowered(worldObj, xCoord, yCoord, zCoord, ports);
		boolean hasFluidIn = tanks[0].getFill() > 0;
		boolean hasSolidIn = hasNonIdentifierItemInInput();

		boolean ran = false;
		byte mode = MODE_IDLE;
		byte blocked = BLOCKED_NONE;
		float reqTemp = GasHeatExchangeCoolerRecipes.MIN_OPERATING_TEMP_C;
		float floorTemp = 16.0F;
		float maxTemp = 0.0F;
		float indoorC = 0.0F;
		float outdoorC = 0.0F;
		float stepRate = 0.0F;

		if(rsPaused) {
			// 红石暂停：原地定格保留未完成进度，不清零
			blocked = BLOCKED_REDSTONE;
		} else if(hasFluidIn && hasSolidIn) {
			// 严格互斥：左罐有液且左槽有非识别码物品，混放立刻双轨停机并原地冻结进度
			blocked = BLOCKED_MIXED;
		} else if(hasFluidIn) {
			// ---- 纯流体 → 流体轨道 ----
			if(this.lastTrackMode == MODE_SOLID) {
				this.solidProgress = 0.0F;
				this.animProgress = 0.0F;
				this.lastSolidItemId = -1;
				this.lastSolidMeta = -1;
			}
			this.lastTrackMode = MODE_FLUID;
			if(curFluidEntry == null) {
				blocked = BLOCKED_NO_INPUT;
				this.animProgress = 0.0F;
			} else {
				reqTemp = curFluidEntry.minStartTempC;
				floorTemp = curFluidEntry.minFloorTempC;
				maxTemp = curFluidEntry.maxOperatingTempC;
				boolean wasFluidOn = (wasOn && this.activeMode == MODE_FLUID);
				boolean overMaxTemp = curFluidEntry.isOverMaxTemp(this.ambientTempC, wasFluidOn);
				// 启停滞回：未运行须达到 minStartTempC 启动；运行中稳定维持在 floorTemp（0°C 极限不闪烁），跌破底线 0.5°C 才待机
				boolean tempOk = wasFluidOn
						? (this.ambientTempC >= floorTemp - 0.5F)
						: (this.ambientTempC >= reqTemp);
				if(overMaxTemp) {
					// 高温下低阶冷媒热失效停机（不锁接口不清进度，换入更高阶冷媒立即恢复）
					blocked = BLOCKED_TEMP_TOO_HIGH;
				} else if(!tempOk) {
					blocked = BLOCKED_TEMP_TOO_LOW;
				} else if(this.power < curFluidEntry.powerPerTick) {
					blocked = BLOCKED_NO_POWER;
				} else {
					// 转化效率与进度条严格和当前环境温度挂钩（越热越快，趋近 0°C 平缓放慢维持冷量）
					float rateMult = curFluidEntry.evalRateMultiplier(this.ambientTempC);
					double ratio = (double) curFluidEntry.baseOutputPerTick / (double) curFluidEntry.baseInputPerTick;
					int reqIn = Math.max(1, Math.round(curFluidEntry.baseInputPerTick * rateMult));
					int avail = tanks[0].getFill();
					if(avail > 0 && avail < reqIn) {
						reqIn = avail;
					}
					int prodOut = Math.max(1, (int) Math.round(reqIn * ratio));
					if(avail < reqIn) {
						blocked = BLOCKED_NO_INPUT;
					} else if(isAnyOutputFull() || !canAcceptFluidOutput(curFluidEntry.output, prodOut)) {
						blocked = BLOCKED_OUT_FULL;
					} else {
						this.power -= curFluidEntry.powerPerTick;
						tanks[0].setFill(avail - reqIn);
						if(tanks[1].getTankType() != curFluidEntry.output) {
							tanks[1].setTankType(curFluidEntry.output);
							tanks[1].setFill(0);
						}
						tanks[1].setFill(Math.min(TANK_CAPACITY, tanks[1].getFill() + prodOut));
						ran = true;
						mode = MODE_FLUID;
						indoorC = curFluidEntry.evalIndoorCoolingC(this.ambientTempC);
						outdoorC = curFluidEntry.evalOutdoorCoolingC(this.ambientTempC);
						stepRate = Math.max(0.65F, 2.6F * rateMult);
						this.animProgress = (this.animProgress + stepRate) % 100.0F;
					}
				}
			}
		} else if(hasSolidIn) {
			// ---- 纯物品 → 物品轨道 ----
			ItemStack inSt = slots[SLOT_INPUT];
			int curItemId = net.minecraft.item.Item.getIdFromItem(inSt.getItem());
			int curMeta = inSt.getItemDamage();
			if(this.lastTrackMode != MODE_SOLID || curItemId != this.lastSolidItemId || curMeta != this.lastSolidMeta) {
				this.solidProgress = 0.0F;
				this.animProgress = 0.0F;
				this.lastTrackMode = MODE_SOLID;
				this.lastSolidItemId = curItemId;
				this.lastSolidMeta = curMeta;
			}
			SolidCoolantEntry solid = GasHeatExchangeCoolerRecipes.matchSolid(inSt);
			if(solid == null) {
				blocked = BLOCKED_NO_INPUT;
				this.solidProgress = 0.0F;
				this.animProgress = 0.0F;
			} else {
				reqTemp = solid.minStartTempC;
				floorTemp = solid.minFloorTempC;
				maxTemp = solid.maxOperatingTempC;
				this.solidDuration = solid.baseDurationTicks;
				boolean wasSolidOn = (wasOn && this.activeMode == MODE_SOLID);
				boolean overMaxTemp = solid.isOverMaxTemp(this.ambientTempC, wasSolidOn);
				boolean tempOk = wasSolidOn
						? (this.ambientTempC >= floorTemp - 0.5F)
						: (this.ambientTempC >= reqTemp);
				if(overMaxTemp) {
					// 高温下低阶固态冷媒热失效停机（原地保留进度，换高阶冷媒继续）
					blocked = BLOCKED_TEMP_TOO_HIGH;
				} else if(!tempOk) {
					// 低温暂停：原地保留已加工进度，等温度回升继续跑
					blocked = BLOCKED_TEMP_TOO_LOW;
				} else if(this.power < solid.powerPerTick) {
					blocked = BLOCKED_NO_POWER;
				} else if(isAnyOutputFull() || !canAcceptItemOutput(solid.output)
						|| !canAcceptFluidOutput(solid.fluidOutput, solid.fluidOutputMb)) {
					blocked = BLOCKED_OUT_FULL;
				} else {
					this.power -= solid.powerPerTick;
					// 固态相变转化效率与进度条严格和当前环境温度挂钩（高温快、趋近 0°C 平缓变慢）
					float spd = solid.evalSpeedMultiplier(this.ambientTempC);
					this.solidProgress += spd;
					ran = true;
					mode = MODE_SOLID;
					indoorC = solid.evalIndoorCoolingC(this.ambientTempC);
					outdoorC = solid.evalOutdoorCoolingC(this.ambientTempC);
					stepRate = (spd * 100.0F) / Math.max(1, solid.baseDurationTicks);
					this.animProgress = Math.min(100.0F, (this.solidProgress * 100.0F) / Math.max(1, solid.baseDurationTicks));
					if(this.solidProgress >= solid.baseDurationTicks) {
						this.solidProgress = 0.0F;
						this.animProgress = 0.0F;
						this.decrStackSize(SLOT_INPUT, 1);
						if(solid.output != null) {
							if(slots[SLOT_OUTPUT] == null) {
								slots[SLOT_OUTPUT] = solid.output.copy();
							} else if(slots[SLOT_OUTPUT].isItemEqual(solid.output)
									&& ItemStack.areItemStackTagsEqual(slots[SLOT_OUTPUT], solid.output)) {
								slots[SLOT_OUTPUT].stackSize = Math.min(slots[SLOT_OUTPUT].getMaxStackSize(),
										slots[SLOT_OUTPUT].stackSize + solid.output.stackSize);
							}
						}
						if(solid.fluidOutput != Fluids.NONE && solid.fluidOutputMb > 0) {
							if(tanks[1].getTankType() != solid.fluidOutput) {
								tanks[1].setTankType(solid.fluidOutput);
								tanks[1].setFill(0);
							}
							tanks[1].setFill(Math.min(TANK_CAPACITY, tanks[1].getFill() + solid.fluidOutputMb));
						}
						this.markDirty();
					}
				}
			}
		} else {
			// 原料已全部清空：才把进度条复位
			clearProgressState();
			if(this.ambientTempC < GasHeatExchangeCoolerRecipes.MIN_OPERATING_TEMP_C) {
				blocked = BLOCKED_TEMP_TOO_LOW;
			} else {
				blocked = BLOCKED_NO_INPUT;
			}
		}

		this.isOn = ran;
		this.activeMode = mode;
		this.blockedReason = blocked;
		this.requiredTempC = reqTemp;
		this.floorTempC = floorTemp;
		this.maxTempC = maxTemp;
		this.animRatePerTick = ran ? stepRate : 0.0F;

		if(!ran) {
			this.activeCoolingC = 0.0F;
		} else {
			EuropaRoomAtmosphere room = corebound
					? EuropaCleanRoomManager.getRoomAtmosphereAtColumn(worldObj, xCoord, yCoord, zCoord, 1) : null;
			boolean sealed = (room != null && room.getStatus() == EuropaRoomAtmosphere.STATUS_SEALED);
			this.inSealedRoom = sealed;
			this.activeCoolingC = sealed ? indoorC : outdoorC;

			if(corebound && ((worldObj.getTotalWorldTime() + xCoord + zCoord) % 20L) == 0L) {
				if(sealed) {
					room.addMachineCoolingDelta(indoorC, floorTemp);
					// 同步上报室内平滑扩散冷羽，受该冷媒最低底线约束
					CoreboundThermalEngine.registerIndoorCoolerPulse(
							worldObj, xCoord, yCoord + 1, zCoord, INDOOR_PLUME_RADIUS, Math.min(24.0F, indoorC * 0.42F), floorTemp);
				} else {
					CoreboundThermalEngine.registerOutdoorCoolerPulse(
							worldObj, xCoord, yCoord + 1, zCoord, OUTDOOR_COOL_RADIUS, outdoorC, floorTemp);
				}
			}
		}

		int cmp = getComparatorValue();
		if(cmp != this.lastComparator) {
			this.lastComparator = cmp;
			AddonRedstoneHelper.notifyPorts(worldObj, xCoord, yCoord, zCoord, this.getBlockType(), ports);
		}

		boolean stateChanged = (this.isOn != this.lastSyncedOn)
				|| (this.activeMode != this.lastSyncedMode)
				|| (this.blockedReason != this.lastSyncedBlocked);
		// 运行态 5 Hz 同步配合客户端 animRatePerTick 60 FPS 插值，兼顾丝滑进度条与多人服低带宽
		long period = this.isOn ? 4L : 10L;
		if(stateChanged || (worldObj.getTotalWorldTime() % period) == 0L) {
			this.lastSyncedOn = this.isOn;
			this.lastSyncedMode = this.activeMode;
			this.lastSyncedBlocked = this.blockedReason;
			this.networkPackNT(64);
		}
	}

	/** 任意输出（右罐已满或右槽已满堆叠）即禁止继续运行，与大气反应吸收塔口径统一。 */
	private boolean isAnyOutputFull() {
		if(tanks[1].getFill() >= TANK_CAPACITY) return true;
		ItemStack out = slots[SLOT_OUTPUT];
		return out != null && out.stackSize >= out.getMaxStackSize();
	}

	private boolean canAcceptFluidOutput(FluidType outType, int amount) {
		if(outType == null || outType == Fluids.NONE || amount <= 0) return true;
		if(tanks[1].getFill() <= 0) return true;
		if(tanks[1].getTankType() != outType) return false;
		return tanks[1].getFill() + amount <= TANK_CAPACITY;
	}

	private boolean canAcceptItemOutput(ItemStack out) {
		if(out == null) return true;
		ItemStack cur = slots[SLOT_OUTPUT];
		if(cur == null) return true;
		if(!cur.isItemEqual(out) || !ItemStack.areItemStackTagsEqual(cur, out)) return false;
		return cur.stackSize + out.stackSize <= cur.getMaxStackSize();
	}

	public int getComparatorValue() {
		return AddonRedstoneHelper.calcComparator(tanks[0].getFill(), tanks[0].getMaxFill());
	}

	@Override
	public void serialize(ByteBuf buf) {
		super.serialize(buf);
		buf.writeLong(this.power);
		this.tanks[0].serialize(buf);
		this.tanks[1].serialize(buf);
		buf.writeBoolean(this.isOn);
		buf.writeByte(this.activeMode);
		buf.writeByte(this.blockedReason);
		buf.writeBoolean(this.inSealedRoom);
		buf.writeFloat(this.activeCoolingC);
		buf.writeFloat(this.ambientTempC);
		buf.writeFloat(this.requiredTempC);
		buf.writeFloat(this.floorTempC);
		buf.writeFloat(this.maxTempC);
		buf.writeFloat(this.animProgress);
		buf.writeFloat(this.animRatePerTick);
	}

	@Override
	public void deserialize(ByteBuf buf) {
		super.deserialize(buf);
		this.power = buf.readLong();
		this.tanks[0].deserialize(buf);
		this.tanks[1].deserialize(buf);
		boolean prevOn = this.isOn;
		this.isOn = buf.readBoolean();
		this.activeMode = buf.readByte();
		this.blockedReason = buf.readByte();
		this.inSealedRoom = buf.readBoolean();
		this.activeCoolingC = buf.readFloat();
		this.ambientTempC = buf.readFloat();
		this.requiredTempC = buf.readFloat();
		this.floorTempC = buf.readFloat();
		this.maxTempC = buf.readFloat();
		this.animProgress = buf.readFloat();
		this.animRatePerTick = buf.readFloat();
		boolean wrappedSolid = this.isOn && prevOn && this.activeMode == MODE_SOLID
				&& (this.animProgress < this.clientAnim - 45.0F);
		if(!this.clientAnimInit || !this.isOn || !prevOn || wrappedSolid) {
			this.clientAnim = this.animProgress;
			this.prevClientAnim = this.animProgress;
			this.clientAnimInit = true;
		}
	}

	@Override
	public void readFromNBT(NBTTagCompound nbt) {
		super.readFromNBT(nbt);
		this.power = nbt.getLong("power");
		this.tanks[0].readFromNBT(nbt, "tankIn");
		this.tanks[1].readFromNBT(nbt, "tankOut");
		this.isOn = nbt.getBoolean("isOn");
		this.activeMode = nbt.getByte("activeMode");
		this.solidProgress = nbt.getFloat("solidProgress");
		this.solidDuration = nbt.hasKey("solidDuration") ? Math.max(1, nbt.getInteger("solidDuration")) : 100;
		this.animProgress = nbt.getFloat("animProgress");
		this.lastTrackMode = nbt.getByte("lastTrackMode");
		this.lastSolidItemId = nbt.hasKey("lastSolidItemId") ? nbt.getInteger("lastSolidItemId") : -1;
		this.lastSolidMeta = nbt.hasKey("lastSolidMeta") ? nbt.getInteger("lastSolidMeta") : -1;
	}

	@Override
	public void writeToNBT(NBTTagCompound nbt) {
		super.writeToNBT(nbt);
		nbt.setLong("power", this.power);
		this.tanks[0].writeToNBT(nbt, "tankIn");
		this.tanks[1].writeToNBT(nbt, "tankOut");
		nbt.setBoolean("isOn", this.isOn);
		nbt.setByte("activeMode", this.activeMode);
		nbt.setFloat("solidProgress", this.solidProgress);
		nbt.setInteger("solidDuration", this.solidDuration);
		nbt.setFloat("animProgress", this.animProgress);
		nbt.setByte("lastTrackMode", this.lastTrackMode);
		nbt.setInteger("lastSolidItemId", this.lastSolidItemId);
		nbt.setInteger("lastSolidMeta", this.lastSolidMeta);
	}

	@Override public long getPower() { return this.power; }
	@Override public void setPower(long power) { this.power = power; }
	@Override public long getMaxPower() { return MAX_POWER; }

	@Override public FluidTank[] getAllTanks() { return this.tanks; }
	@Override public FluidTank[] getReceivingTanks() { return new FluidTank[] { this.tanks[0] }; }
	@Override public FluidTank[] getSendingTanks() { return new FluidTank[] { this.tanks[1] }; }

	@Override
	public String[] getFunctionInfo() {
		return new String[] {
			PREFIX_VALUE + "power",
			PREFIX_VALUE + "active",
			PREFIX_VALUE + "cooling",
			PREFIX_VALUE + "ambient_temp",
			PREFIX_VALUE + "blocked",
			PREFIX_VALUE + "fill_in",
			PREFIX_VALUE + "fill_out"
		};
	}

	@Override
	public String provideRORValue(String name) {
		if((PREFIX_VALUE + "power").equals(name))        return "" + this.power;
		if((PREFIX_VALUE + "active").equals(name))       return this.isOn ? "1" : "0";
		if((PREFIX_VALUE + "cooling").equals(name))      return "" + Math.round(this.activeCoolingC);
		if((PREFIX_VALUE + "ambient_temp").equals(name)) return "" + Math.round(this.ambientTempC);
		if((PREFIX_VALUE + "blocked").equals(name))      return "" + this.blockedReason;
		if((PREFIX_VALUE + "fill_in").equals(name))      return "" + this.tanks[0].getFill();
		if((PREFIX_VALUE + "fill_out").equals(name))     return "" + this.tanks[1].getFill();
		return null;
	}

	@Override
	public AxisAlignedBB getRenderBoundingBox() {
		if(this.bb == null) {
			this.bb = AxisAlignedBB.getBoundingBox(
					xCoord - 1.5D, yCoord, zCoord - 1.5D,
					xCoord + 2.5D, yCoord + 2.5D, zCoord + 2.5D);
		}
		return this.bb;
	}

	@Override
	@SideOnly(Side.CLIENT)
	public double getMaxRenderDistanceSquared() {
		return 65536.0D;
	}
}
