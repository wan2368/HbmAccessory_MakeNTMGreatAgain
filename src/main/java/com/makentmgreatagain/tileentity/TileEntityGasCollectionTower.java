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
import com.makentmgreatagain.europa.EuropaCleanRoomManager;
import com.makentmgreatagain.europa.EuropaLostMode;
import com.makentmgreatagain.europa.EuropaRoomAtmosphere;
import com.makentmgreatagain.europa.EuropaSpaceCompat;
import com.makentmgreatagain.europa.PlanetAtmosphereProfile;
import com.makentmgreatagain.recipes.GasCollectionTowerRecipes;
import com.makentmgreatagain.recipes.GasCollectionTowerRecipes.FluidAbsorptionRecipe;
import com.makentmgreatagain.recipes.GasCollectionTowerRecipes.SolidAbsorptionRecipe;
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
 * 大气反应吸收塔（2×6×2）核心 TileEntity：
 * <ul>
 *   <li><b>纯室外自然大气反应塔</b>：彻底无空载直采模式，必须部署于室外/自然洞穴（密闭室内拒不运行），启动前严格校验当前室外大气是否真实含有目标反应气体；</li>
 *   <li><b>严格分轨互斥</b>：纯「流体→流体」（左罐→右罐，2,500 HE/t）或纯「物品→物品」（左槽→右槽，2,000 HE/t），混放流体与物品立即双轨停机；</li>
 *   <li><b>满仓必停 + 暂停定格</b>：任意输出（右罐满或右槽满）立即暂停不反应，未完成进度原地定格保留。</li>
 * </ul>
 */
public class TileEntityGasCollectionTower extends TileEntityMachineBase
		implements IEnergyReceiverMK2, IFluidStandardTransceiverMK2, IRORValueProvider {

	public static final long MAX_POWER = 200_000L;
	public static final int TANK_CAPACITY = 24_000;

	public static final int SLOT_INPUT   = 0;
	public static final int SLOT_OUTPUT  = 1;
	public static final int SLOT_BATTERY = 2;

	public static final byte MODE_IDLE       = 0;
	public static final byte MODE_WET_ABSORB = 2;
	public static final byte MODE_DRY_ABSORB = 3;

	public static final byte BLOCKED_NONE         = 0;
	public static final byte BLOCKED_NO_POWER     = 1;
	public static final byte BLOCKED_NO_GAS       = 2; // 当前室外环境无该配方所需大气
	public static final byte BLOCKED_OUT_FULL     = 3; // 任意输出（右罐/右槽）已满或产物类型冲突
	public static final byte BLOCKED_INDOOR       = 4; // 位于密闭室内，需室外自然大气
	public static final byte BLOCKED_NO_INPUT     = 5; // 未投入反应原料
	public static final byte BLOCKED_REDSTONE     = 6;
	public static final byte BLOCKED_MIXED        = 7; // 流体与物品混放，双轨禁止运行

	public static final byte ENV_OVERWORLD   = 0;
	public static final byte ENV_COREBOUND   = 1;
	public static final byte ENV_EUROPA      = 2;
	public static final byte ENV_SEALED_ROOM = 3;
	public static final byte ENV_SPACE_ATMO  = 4;
	public static final byte ENV_VACUUM      = 5;

	public long power;
	/** tanks[0]=反应流体输入罐，tanks[1]=反应产物输出罐 */
	public final FluidTank[] tanks = new FluidTank[2];

	public boolean isOn;
	public byte activeMode = MODE_IDLE;
	public byte blockedReason = BLOCKED_NONE;
	public byte envKind = ENV_OVERWORLD;
	public int progress;       // 当前进度（tick，暂停时原地定格）
	public int maxProgress = 40;
	public float progressStepPerTick; // 客户端平滑插值速率（停机为 0）

	// 客户端 60 FPS 平滑进度条插值状态
	private float clientProgress;
	private float prevClientProgress;
	private boolean clientProgressInit;

	private byte lastProgressMode = MODE_IDLE;
	private int lastSolidItemId = -1;
	private int lastSolidMeta = -1;
	private String lastSolventName = "";

	private boolean lastSyncedOn;
	private byte lastSyncedMode = -1;
	private byte lastSyncedBlocked = -1;

	private int lastComparator = -1;
	protected PortDef[] cachedPorts;
	private AxisAlignedBB bb;

	public TileEntityGasCollectionTower() {
		super(3);
		this.tanks[0] = new FluidTank(Fluids.HYDROGEN, TANK_CAPACITY);
		this.tanks[1] = new FluidTank(Fluids.NONE, TANK_CAPACITY);
	}

	@Override
	public String getName() {
		return "container.gas_collection_tower";
	}

	@Override
	public boolean isItemValidForSlot(int slot, ItemStack stack) {
		if(stack == null) return false;
		if(slot == SLOT_INPUT) {
			return (stack.getItem() instanceof IItemFluidIdentifier)
					|| GasCollectionTowerRecipes.isKnownSolidReagent(stack);
		}
		if(slot == SLOT_BATTERY) {
			return stack.getItem() instanceof api.hbm.energymk2.IBatteryItem;
		}
		return false;
	}

	@Override
	public boolean canInsertItem(int slot, ItemStack stack, int side) {
		// 禁止漏斗/管道等自动化向输入槽强塞流体识别码导致静默切换清空储罐（玩家手动放槽不受影响）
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

	/** 2×2 底座后置双接口 + 侧方电源/流体口（同坐标多方向合并进单个 PortDef，避免 TilePort.manyToMany 吞掉 Power_port 导电口）。 */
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

	/**
	 * 流体识别码设置：仅允许切换左罐输入反应流体（右罐产物由匹配配方自动决定）。
	 * @return {@code 1}=已切换左罐输入流体，{@code 0}=不支持的流体或无变化
	 */
	public int applyFluidIdentifier(FluidType type) {
		if(type == null || type == Fluids.NONE) return 0;
		if(!GasCollectionTowerRecipes.isKnownSolvent(type)) return 0;
		if(tanks[0].getTankType() != type) {
			tanks[0].setTankType(type);
			tanks[0].setFill(0);
			if(this.lastProgressMode == MODE_WET_ABSORB) {
				this.progress = 0;
			}
			this.markDirty();
			return 1;
		}
		return 0;
	}

	/** 供客户端 GUI 读取经过 partialTicks 帧间插值的平滑进度比例 [0..1]（暂停时原地定格）。 */
	@SideOnly(Side.CLIENT)
	public float getInterpolatedProgressRatio(float partialTicks) {
		int maxP = Math.max(1, this.maxProgress);
		if(!this.isOn) {
			return Math.max(0.0F, Math.min(1.0F, this.progress / (float) maxP));
		}
		float v = this.prevClientProgress + (this.clientProgress - this.prevClientProgress) * partialTicks;
		return Math.max(0.0F, Math.min(1.0F, v / (float) maxP));
	}

	@Override
	public void updateEntity() {
		if(worldObj == null) return;
		if(worldObj.isRemote) {
			int maxP = Math.max(1, this.maxProgress);
			if(!this.clientProgressInit) {
				this.clientProgress = this.progress;
				this.prevClientProgress = this.progress;
				this.clientProgressInit = true;
			} else if(this.isOn && this.progressStepPerTick > 0.001F) {
				this.prevClientProgress = this.clientProgress;
				this.clientProgress += this.progressStepPerTick;
				if(this.clientProgress > maxP) this.clientProgress = maxP;
				this.clientProgress += (this.progress - this.clientProgress) * 0.25F;
				if(this.clientProgress < 0.0F) this.clientProgress = 0.0F;
				else if(this.clientProgress > maxP) this.clientProgress = maxP;
			} else {
				this.clientProgress = this.progress;
				this.prevClientProgress = this.progress;
			}
			return;
		}

		// 左槽插入流体识别码时自动切换左罐输入反应流体
		if(slots[SLOT_INPUT] != null && slots[SLOT_INPUT].getItem() instanceof IItemFluidIdentifier) {
			FluidType idType = ((IItemFluidIdentifier) slots[SLOT_INPUT].getItem())
					.getType(worldObj, xCoord, yCoord, zCoord, slots[SLOT_INPUT]);
			if(idType != null) {
				applyFluidIdentifier(idType);
			}
		}

		PortDef[] ports = getPorts();
		this.setupAllPorts(ports);
		this.updatePortPIFIFO();

		this.power = Library.chargeTEFromItems(slots, SLOT_BATTERY, this.power, MAX_POWER);

		// 仅查已存在密闭室，绝不主动激活；若处于密闭室内则禁止反应（强制室外自然大气）
		EuropaRoomAtmosphere room = findRoomAtmosphere();
		boolean inSealedRoom = (room != null && room.getStatus() == EuropaRoomAtmosphere.STATUS_SEALED);
		this.envKind = classifyEnvironment(room);

		// 右罐为空时根据当前室外环境与左罐流体自动预设产物类型
		if(!inSealedRoom && tanks[1].getFill() <= 0) {
			FluidAbsorptionRecipe preview = GasCollectionTowerRecipes.findMatchingFluidTypeOnly(
					worldObj, room, tanks[0].getTankType());
			if(preview != null && preview.fluidOutput != null && preview.fluidOutput.type != Fluids.NONE
					&& tanks[1].getTankType() != preview.fluidOutput.type) {
				tanks[1].setTankType(preview.fluidOutput.type);
			}
		}

		boolean rsPaused = AddonRedstoneHelper.isPowered(worldObj, xCoord, yCoord, zCoord, ports);
		boolean hasFluidIn = tanks[0].getFill() > 0;
		boolean hasSolidIn = slots[SLOT_INPUT] != null && slots[SLOT_INPUT].getItem() != null
				&& !(slots[SLOT_INPUT].getItem() instanceof IItemFluidIdentifier);

		if(rsPaused) {
			// 红石暂停：原地定格保留进度
			this.isOn = false;
			this.activeMode = MODE_IDLE;
			this.blockedReason = BLOCKED_REDSTONE;
			this.progressStepPerTick = 0.0F;
		} else if(hasFluidIn && hasSolidIn) {
			// 严格互斥：左罐有液且左槽有非识别码物品，混放立刻双轨停机并原地冻结进度
			this.isOn = false;
			this.activeMode = MODE_IDLE;
			this.blockedReason = BLOCKED_MIXED;
			this.progressStepPerTick = 0.0F;
		} else if(!hasFluidIn && !hasSolidIn) {
			// 无反应原料：彻底待机（已移除空载直采）并清空进度
			this.isOn = false;
			this.activeMode = MODE_IDLE;
			this.blockedReason = inSealedRoom ? BLOCKED_INDOOR : BLOCKED_NO_INPUT;
			this.progress = 0;
			this.progressStepPerTick = 0.0F;
			this.lastProgressMode = MODE_IDLE;
			this.lastSolidItemId = -1;
			this.lastSolidMeta = -1;
			this.lastSolventName = "";
		} else if(inSealedRoom) {
			// 位于密闭室内：拒绝反应并原地冻结进度
			this.isOn = false;
			this.activeMode = MODE_IDLE;
			this.blockedReason = BLOCKED_INDOOR;
			this.progressStepPerTick = 0.0F;
		} else if(hasFluidIn) {
			// 轨道 A：纯流体 → 流体室外大气反应（启动前严格检测环境大气与满仓状态）
			String curSol = tanks[0].getTankType() != null ? tanks[0].getTankType().getName() : "";
			if(this.lastProgressMode != MODE_WET_ABSORB || !curSol.equals(this.lastSolventName)) {
				this.progress = 0;
				this.lastProgressMode = MODE_WET_ABSORB;
				this.lastSolventName = curSol;
				this.lastSolidItemId = -1;
				this.lastSolidMeta = -1;
			}
			FluidAbsorptionRecipe wet = GasCollectionTowerRecipes.findMatchingFluid(
					worldObj, room, tanks[0].getTankType(), tanks[0].getFill());
			if(wet != null) {
				runWetAbsorption(wet);
			} else {
				// 当前室外环境无对应大气或左罐余量不足单步反应：原地定格，不丢进度
				this.isOn = false;
				this.activeMode = MODE_IDLE;
				FluidAbsorptionRecipe typeMatch = GasCollectionTowerRecipes.findMatchingFluidTypeOnly(
						worldObj, room, tanks[0].getTankType());
				this.blockedReason = (typeMatch != null) ? BLOCKED_NO_INPUT : BLOCKED_NO_GAS;
				this.progressStepPerTick = 0.0F;
			}
		} else {
			// 轨道 B：纯物品 → 物品室外大气干法反应（启动前严格检测环境大气与满仓状态）
			ItemStack inSt = slots[SLOT_INPUT];
			int curId = net.minecraft.item.Item.getIdFromItem(inSt.getItem());
			int curMeta = inSt.getItemDamage();
			if(this.lastProgressMode != MODE_DRY_ABSORB || curId != this.lastSolidItemId || curMeta != this.lastSolidMeta) {
				this.progress = 0;
				this.lastProgressMode = MODE_DRY_ABSORB;
				this.lastSolidItemId = curId;
				this.lastSolidMeta = curMeta;
				this.lastSolventName = "";
			}
			SolidAbsorptionRecipe dry = GasCollectionTowerRecipes.findMatchingSolid(worldObj, room, inSt);
			if(dry != null) {
				runDryAbsorption(dry);
			} else {
				this.isOn = false;
				this.activeMode = MODE_IDLE;
				this.blockedReason = BLOCKED_NO_GAS;
				this.progressStepPerTick = 0.0F;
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
		long period = this.isOn ? 2L : 10L;
		if(stateChanged || (worldObj.getTotalWorldTime() % period) == 0L) {
			this.lastSyncedOn = this.isOn;
			this.lastSyncedMode = this.activeMode;
			this.lastSyncedBlocked = this.blockedReason;
			this.networkPackNT(64);
		}
	}

	/** 任意输出（右罐已满或右槽已满堆叠）即返回 true，严格禁止继续反应。 */
	private boolean isAnyOutputFull() {
		if(tanks[1].getFill() >= TANK_CAPACITY) return true;
		ItemStack out = slots[SLOT_OUTPUT];
		return out != null && out.stackSize >= out.getMaxStackSize();
	}

	private void runWetAbsorption(FluidAbsorptionRecipe wet) {
		this.maxProgress = wet.durationTicks;
		if(isAnyOutputFull() || !canAcceptWetFluidOutput(wet)) {
			this.isOn = false;
			this.activeMode = MODE_IDLE;
			this.blockedReason = BLOCKED_OUT_FULL;
			this.progressStepPerTick = 0.0F;
			return;
		}
		if(this.power < wet.powerPerTick) {
			this.isOn = false;
			this.activeMode = MODE_IDLE;
			this.blockedReason = BLOCKED_NO_POWER;
			this.progressStepPerTick = 0.0F;
			return;
		}

		this.power -= wet.powerPerTick;
		this.isOn = true;
		this.activeMode = MODE_WET_ABSORB;
		this.blockedReason = BLOCKED_NONE;
		this.progressStepPerTick = 1.0F;
		this.progress++;

		if(this.progress >= wet.durationTicks) {
			this.progress = 0;
			tanks[0].setFill(Math.max(0, tanks[0].getFill() - wet.fluidInput.fill));
			if(wet.fluidOutput != null && wet.fluidOutput.type != Fluids.NONE && wet.fluidOutput.fill > 0) {
				if(tanks[1].getTankType() != wet.fluidOutput.type) {
					tanks[1].setTankType(wet.fluidOutput.type);
					tanks[1].setFill(0);
				}
				tanks[1].setFill(Math.min(TANK_CAPACITY, tanks[1].getFill() + wet.fluidOutput.fill));
			}
			this.markDirty();
		}
	}

	private boolean canAcceptWetFluidOutput(FluidAbsorptionRecipe wet) {
		if(wet.fluidOutput != null && wet.fluidOutput.type != Fluids.NONE && wet.fluidOutput.fill > 0) {
			if(tanks[1].getFill() > 0 && tanks[1].getTankType() != wet.fluidOutput.type) return false;
			if(tanks[1].getFill() + wet.fluidOutput.fill > TANK_CAPACITY) return false;
		}
		return true;
	}

	private void runDryAbsorption(SolidAbsorptionRecipe dry) {
		this.maxProgress = dry.durationTicks;
		if(isAnyOutputFull() || !canAcceptDryItemOutput(dry)) {
			this.isOn = false;
			this.activeMode = MODE_IDLE;
			this.blockedReason = BLOCKED_OUT_FULL;
			this.progressStepPerTick = 0.0F;
			return;
		}
		if(this.power < dry.powerPerTick) {
			this.isOn = false;
			this.activeMode = MODE_IDLE;
			this.blockedReason = BLOCKED_NO_POWER;
			this.progressStepPerTick = 0.0F;
			return;
		}

		this.power -= dry.powerPerTick;
		this.isOn = true;
		this.activeMode = MODE_DRY_ABSORB;
		this.blockedReason = BLOCKED_NONE;
		this.progressStepPerTick = 1.0F;
		this.progress++;

		if(this.progress >= dry.durationTicks) {
			this.progress = 0;
			this.decrStackSize(SLOT_INPUT, dry.itemInput.stackSize);
			if(dry.itemOutput != null) {
				if(slots[SLOT_OUTPUT] == null) {
					slots[SLOT_OUTPUT] = dry.itemOutput.copy();
				} else if(slots[SLOT_OUTPUT].isItemEqual(dry.itemOutput)
						&& ItemStack.areItemStackTagsEqual(slots[SLOT_OUTPUT], dry.itemOutput)) {
					slots[SLOT_OUTPUT].stackSize = Math.min(slots[SLOT_OUTPUT].getMaxStackSize(),
							slots[SLOT_OUTPUT].stackSize + dry.itemOutput.stackSize);
				}
			}
			this.markDirty();
		}
	}

	private boolean canAcceptDryItemOutput(SolidAbsorptionRecipe dry) {
		if(dry.itemOutput == null) return true;
		ItemStack cur = slots[SLOT_OUTPUT];
		if(cur == null) return true;
		if(!cur.isItemEqual(dry.itemOutput) || !ItemStack.areItemStackTagsEqual(cur, dry.itemOutput)) return false;
		return cur.stackSize + dry.itemOutput.stackSize <= cur.getMaxStackSize();
	}

	private byte classifyEnvironment(EuropaRoomAtmosphere room) {
		if(room != null && room.getStatus() == EuropaRoomAtmosphere.STATUS_SEALED) return ENV_SEALED_ROOM;
		if(CoreboundMode.isCoreboundWorld(worldObj)) return ENV_COREBOUND;
		if(EuropaLostMode.isEuropaWorld(worldObj)) return ENV_EUROPA;
		if(EuropaSpaceCompat.isSpaceModLoaded()) {
			PlanetAtmosphereProfile prof = PlanetAtmosphereProfile.forWorld(worldObj);
			if(prof.isVacuumWorld) return ENV_VACUUM;
			return (worldObj.provider != null && worldObj.provider.dimensionId == 0) ? ENV_OVERWORLD : ENV_SPACE_ATMO;
		}
		if(worldObj.provider != null && worldObj.provider.dimensionId != 0) return ENV_VACUUM;
		return ENV_OVERWORLD;
	}

	private EuropaRoomAtmosphere findRoomAtmosphere() {
		// 非落日七号/欧罗巴/航天版维度无需每 tick 查气帘与气密室
		if(!CoreboundMode.isCoreboundWorld(worldObj)
				&& !EuropaLostMode.isEuropaWorld(worldObj)
				&& !EuropaSpaceCompat.isSpaceModLoaded()) {
			return null;
		}
		EuropaRoomAtmosphere room = EuropaCleanRoomManager.getRoomAtmosphereAt(worldObj, xCoord, yCoord + 4, zCoord);
		if(room == null) room = EuropaCleanRoomManager.getRoomAtmosphereAt(worldObj, xCoord, yCoord + 1, zCoord);
		return room;
	}

	public int getComparatorValue() {
		return AddonRedstoneHelper.calcComparator(tanks[1].getFill(), tanks[1].getMaxFill());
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
		buf.writeByte(this.envKind);
		buf.writeShort(this.progress);
		buf.writeShort(this.maxProgress);
		buf.writeFloat(this.progressStepPerTick);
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
		this.envKind = buf.readByte();
		this.progress = buf.readShort();
		this.maxProgress = Math.max(1, buf.readShort());
		this.progressStepPerTick = buf.readFloat();
		boolean wrappedCycle = this.isOn && prevOn && (this.progress < this.clientProgress - this.maxProgress * 0.45F);
		if(!this.clientProgressInit || !this.isOn || !prevOn || wrappedCycle) {
			this.clientProgress = this.progress;
			this.prevClientProgress = this.progress;
			this.clientProgressInit = true;
		}
	}

	@Override
	public void readFromNBT(NBTTagCompound nbt) {
		super.readFromNBT(nbt);
		this.power = nbt.getLong("power");
		this.tanks[0].readFromNBT(nbt, "tankSolvent");
		this.tanks[1].readFromNBT(nbt, "tankOutput");
		this.progress = nbt.getInteger("progress");
		this.maxProgress = nbt.hasKey("maxProgress") ? Math.max(1, nbt.getInteger("maxProgress")) : 40;
		this.lastProgressMode = nbt.getByte("lastProgressMode");
		this.lastSolidItemId = nbt.hasKey("lastSolidItemId") ? nbt.getInteger("lastSolidItemId") : -1;
		this.lastSolidMeta = nbt.hasKey("lastSolidMeta") ? nbt.getInteger("lastSolidMeta") : -1;
		this.lastSolventName = nbt.getString("lastSolventName");
	}

	@Override
	public void writeToNBT(NBTTagCompound nbt) {
		super.writeToNBT(nbt);
		nbt.setLong("power", this.power);
		this.tanks[0].writeToNBT(nbt, "tankSolvent");
		this.tanks[1].writeToNBT(nbt, "tankOutput");
		nbt.setInteger("progress", this.progress);
		nbt.setInteger("maxProgress", this.maxProgress);
		nbt.setByte("lastProgressMode", this.lastProgressMode);
		nbt.setInteger("lastSolidItemId", this.lastSolidItemId);
		nbt.setInteger("lastSolidMeta", this.lastSolidMeta);
		nbt.setString("lastSolventName", this.lastSolventName != null ? this.lastSolventName : "");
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
			PREFIX_VALUE + "mode",
			PREFIX_VALUE + "fill_solvent",
			PREFIX_VALUE + "fill_out"
		};
	}

	@Override
	public String provideRORValue(String name) {
		if((PREFIX_VALUE + "power").equals(name))        return "" + this.power;
		if((PREFIX_VALUE + "active").equals(name))       return this.isOn ? "1" : "0";
		if((PREFIX_VALUE + "mode").equals(name))         return "" + this.activeMode;
		if((PREFIX_VALUE + "fill_solvent").equals(name)) return "" + this.tanks[0].getFill();
		if((PREFIX_VALUE + "fill_out").equals(name))     return "" + this.tanks[1].getFill();
		return null;
	}

	@Override
	public AxisAlignedBB getRenderBoundingBox() {
		if(this.bb == null) {
			this.bb = AxisAlignedBB.getBoundingBox(
					xCoord - 1.5D, yCoord, zCoord - 1.5D,
					xCoord + 2.5D, yCoord + 6.5D, zCoord + 2.5D);
		}
		return this.bb;
	}

	@Override
	@SideOnly(Side.CLIENT)
	public double getMaxRenderDistanceSquared() {
		return 65536.0D;
	}
}
