package com.makentmgreatagain.tileentity;

import com.hbm.inventory.fluid.FluidType;
import com.hbm.inventory.fluid.Fluids;
import com.hbm.inventory.fluid.tank.FluidTank;
import com.hbm.main.MainRegistry;
import com.hbm.main.NTMSounds;
import com.hbm.sound.AudioWrapper;
import com.hbm.tileentity.TileEntityLoadedBase;
import com.hbm.tileentity.TilePort.PortDef;
import com.hbm.tileentity.TilePortShapes;
import com.makentmgreatagain.corebound.CoreboundMode;
import com.makentmgreatagain.corebound.CoreboundRoomPhysics;
import com.makentmgreatagain.europa.EuropaCleanRoomManager;
import com.makentmgreatagain.europa.EuropaLostMode;
import com.makentmgreatagain.europa.EuropaRoomAtmosphere;
import com.makentmgreatagain.europa.EuropaSpaceCompat;
import com.makentmgreatagain.europa.EuropaStormManager;
import com.makentmgreatagain.europa.PlanetAtmosphereProfile;
import com.makentmgreatagain.init.ModFluids;

import api.hbm.energymk2.IEnergyReceiverMK2;
import api.hbm.fluidmk2.IFluidStandardSenderMK2;
import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import io.netty.buffer.ByteBuf;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.AxisAlignedBB;
import net.minecraft.world.World;
import net.minecraftforge.common.util.ForgeDirection;

/**
 * 「多用途大气采集机」核心 TileEntity：
 * <ul>
 *   <li>欧罗巴维度（原版与航天版）及航天版任意维度支持流体识别码切换目标气体，并将玩家配置持久化到 NBT；</li>
 *   <li>欧罗巴达标正压洁净室内按 1:1 mB 真实扣减 {@link EuropaRoomAtmosphere} 气池，拒绝烟雾、{@code FT_Polluting}、原始 {@code EELOO_AIR} 与腐蚀度超过 50 的流体；</li>
 *   <li>航天版其他维度通过 {@link EuropaSpaceCompat#tryConsumeSpaceAtmosphere} 按所在大气分压安全抽取；</li>
 *   <li>原版 HBM 非欧罗巴维度仅抽取默认 {@code Fluids.AIR}。</li>
 * </ul>
 */
public class TileEntitySelectiveIntake extends TileEntityLoadedBase
		implements IEnergyReceiverMK2, IFluidStandardSenderMK2, api.hbm.redstoneoverradio.IRORValueProvider {

	public static final byte BLOCKED_NONE         = 0;
	public static final byte BLOCKED_CORROSIVE    = 1;
	public static final byte BLOCKED_POLLUTING    = 2;
	public static final byte BLOCKED_NO_GAS       = 3;
	public static final byte BLOCKED_LOW_PRESSURE = 4;

	/** 最大采集速率：100 mB/tick = 2,000 mB/s。 */
	public static final int MAX_EXTRACT_PER_TICK = 100;

	public FluidTank compair;
	public long power;
	private boolean userConfigured = false;
	public byte blockedReason = BLOCKED_NONE;
	/** 欧罗巴室外暴风降效状态（效率 -75%，保留 25% 速率），同步至客户端 HUD 提示。 */
	public boolean stormReduced = false;
	/** 服务端判定的实际工作状态（通电、未受红石暂停、未受阻且近期实际抽入气体），用于驱动客户端风扇动画与运行音效。 */
	public boolean isRunning = false;
	private int activeHoldTicks = 0;

	public float fan = 0.0F;
	public float prevFan = 0.0F;
	private AudioWrapper audio;

	protected PortDef[] cachedPorts;
	private AxisAlignedBB bb = null;

	public TileEntitySelectiveIntake() {
		this.compair = new FluidTank(Fluids.AIR, 1_000);
	}

	public PortDef[] getPorts() {
		if(cachedPorts == null) {
			cachedPorts = TilePortShapes.solderer(xCoord, yCoord, zCoord, this.getBlockMetadata());
		}
		return cachedPorts;
	}

	/** 玩家通过流体识别码切换目标气体，持久化 {@code userConfigured = true} 以防区块重载重置。 */
	public void setSelectedFluid(FluidType selected) {
		if(selected == null || selected == Fluids.NONE) return;
		this.userConfigured = true;
		if(this.compair != null) {
			this.compair.setTankType(selected);
			this.compair.setFill(0);
		}
		this.blockedReason = BLOCKED_NONE;
		this.activeHoldTicks = 0;
		this.isRunning = false;
		this.markDirty();
		if(worldObj != null && !worldObj.isRemote) {
			this.networkPackNT(50);
		}
	}

	/** 室外未建压时按指数退避节流 tryActivateRoomAt，防止落日七号大量室外岩气采集机刷爆 110k 格洞穴 BFS 配额。 */
	private int roomRetryCooldown = -1;
	private int roomRetryBackoff = 20;

	@Override
	public void updateEntity() {
		if(worldObj == null) return;

		if(!worldObj.isRemote) {
			this.setupAllPorts(getPorts());
			this.updatePortPIFIFO();

			if(this.roomRetryCooldown < 0) {
				// 坐标错峰初始冷却（0..39 tick），杜绝多台机器在同一 tick 扎堆 BFS
				this.roomRetryCooldown = Math.abs((xCoord * 31) ^ zCoord) % 40;
			} else if(this.roomRetryCooldown > 0) {
				this.roomRetryCooldown--;
			}

			// 落日七号：首次未配置时默认指向专属「地心岩气」；未通电时也按指数退避锚定密闭室
			if(CoreboundMode.isCoreboundWorld(worldObj)) {
				if(!this.userConfigured && this.compair != null && this.compair.getTankType() == Fluids.AIR) {
					this.compair.setTankType(getCoreboundRockGas());
					this.compair.setFill(0);
					this.userConfigured = true;
					this.markDirty();
				}
				if(this.roomRetryCooldown <= 0 && findRoomAtmosphere(worldObj, xCoord, yCoord, zCoord) == null) {
					tryActivateRoomThrottled(this.compair != null ? this.compair.getTankType() : null);
				}
			}

			// 仅在首次放置于欧罗巴且尚未配置时初始化默认气体（室外 Eeloo大气，达标洁净室内 CO2）
			if(!this.userConfigured && EuropaLostMode.isEuropaWorld(worldObj)
					&& this.compair != null && this.compair.getTankType() == Fluids.AIR) {
				FluidType def = resolveDefaultEuropaFluid(worldObj, xCoord, yCoord, zCoord);
				if(def != null && def != Fluids.NONE && def != Fluids.AIR) {
					this.compair.setTankType(def);
					this.compair.setFill(0);
					this.markDirty();
				}
				this.userConfigured = true;
			}

			long cost = this.getMaxPower() / 20L;
			boolean rsPaused = com.makentmgreatagain.util.AddonRedstoneHelper.isPowered(worldObj, xCoord, yCoord, zCoord, getPorts());
			if(this.power >= cost && !rsPaused) {
				int beforeFill = this.compair != null ? this.compair.getFill() : 0;
				this.blockedReason = tryExtractAndFill();
				int afterFill = this.compair != null ? this.compair.getFill() : 0;
				this.power -= cost;
				if(this.blockedReason == BLOCKED_NONE && afterFill > beforeFill) {
					this.activeHoldTicks = 6;
				} else if(this.blockedReason != BLOCKED_NONE) {
					this.activeHoldTicks = 0;
				} else if(this.activeHoldTicks > 0) {
					this.activeHoldTicks--;
				}
			} else {
				this.activeHoldTicks = 0;
				this.stormReduced = false;
				FluidType target = this.compair != null ? this.compair.getTankType() : Fluids.NONE;
				if(EuropaRoomAtmosphere.isHighCorrosiveFluid(target)) {
					this.blockedReason = BLOCKED_CORROSIVE;
				} else if(EuropaRoomAtmosphere.isSmokeOrPollutingFluid(target)) {
					this.blockedReason = BLOCKED_POLLUTING;
				} else {
					this.blockedReason = BLOCKED_NONE;
				}
			}

			boolean nextRunning = this.activeHoldTicks > 0;
			boolean stateChanged = (nextRunning != this.isRunning);
			this.isRunning = nextRunning;

			byte cmp = getComparatorValue();
			if(cmp != this.lastComparator) {
				this.lastComparator = cmp;
				com.makentmgreatagain.util.AddonRedstoneHelper.notifyPorts(worldObj, xCoord, yCoord, zCoord, getBlockType(), getPorts());
			}
			if(stateChanged || worldObj.getTotalWorldTime() % 4L == 0L) {
				this.networkPackNT(50);
			}
		} else {
			this.prevFan = this.fan;

			if(this.isRunning) {
				this.fan += 45.0F;
				if(this.fan >= 360.0F) {
					this.fan -= 360.0F;
					this.prevFan -= 360.0F;
				}

				if(this.audio == null) {
					this.audio = createAudioLoop();
					this.audio.startSound();
				} else if(!this.audio.isPlaying()) {
					this.audio = rebootAudio(this.audio);
				}

				this.audio.keepAlive();
				this.audio.updateVolume(this.getVolume(0.25F));
			} else if(this.audio != null) {
				this.audio.stopSound();
				this.audio = null;
			}
		}
	}

	/** 按维度与所在环境检查并执行气体抽取，返回停抽原因码（{@link #BLOCKED_NONE} 表示正常）。 */
	private byte tryExtractAndFill() {
		this.stormReduced = false;
		if(this.compair == null || worldObj == null) return BLOCKED_NO_GAS;
		FluidType target = this.compair.getTankType();
		if(target == null || target == Fluids.NONE) return BLOCKED_NO_GAS;
		if(EuropaRoomAtmosphere.isHighCorrosiveFluid(target)) return BLOCKED_CORROSIVE;

		int space = Math.max(0, this.compair.getMaxFill() - this.compair.getFill());
		int toExtract = Math.min(MAX_EXTRACT_PER_TICK, space);

		if(EuropaCleanRoomManager.isMultiGasSystemEnabled(worldObj)) {
			if(EuropaRoomAtmosphere.isSmokeOrPollutingFluid(target)) {
				return BLOCKED_POLLUTING;
			}
			EuropaRoomAtmosphere room = findRoomAtmosphere(worldObj, xCoord, yCoord, zCoord);
			if(room != null) {
				this.roomRetryBackoff = 20;
				this.roomRetryCooldown = 0;
			} else if(toExtract > 0 && this.roomRetryCooldown <= 0) {
				room = tryActivateRoomThrottled(target);
			}
			if(room != null && room.isAcidMistCleared()) {
				if(!room.canExtractFluid(target)) {
					return BLOCKED_NO_GAS;
				}
				boolean isCorebound = CoreboundMode.isCoreboundWorld(worldObj);
				// 真空星球或落日七号支持一直抽到 0 bar 人工真空（供 L4 0G 精密加工与排空）
				boolean allowVacuum = PlanetAtmosphereProfile.forWorld(worldObj).isVacuumWorld || isCorebound;
				if(room.isBelowIntakePressureFloor(target, allowVacuum)) {
					return BLOCKED_LOW_PRESSURE;
				}
				int effectiveExtract = toExtract;
				if(isCorebound && effectiveExtract > 0) {
					EuropaCleanRoomManager.RoomBoundsView view = EuropaCleanRoomManager.getRoomAndBoundsAt(worldObj, xCoord, yCoord + 1, zCoord);
					if(view == null) {
						view = EuropaCleanRoomManager.getRoomAndBoundsAt(worldObj, xCoord, yCoord, zCoord);
					}
					if(view != null) {
						float mult = CoreboundRoomPhysics.getExtractionEfficiencyMultiplier(target, yCoord, view.minY, view.maxY);
						if(mult > 1.01F) {
							effectiveExtract = Math.min(space, Math.round(MAX_EXTRACT_PER_TICK * mult));
						}
					}
				}
				if(effectiveExtract <= 0) {
					return BLOCKED_NONE;
				}
				int taken = room.extractFluidExact(target, effectiveExtract, allowVacuum);
				if(taken <= 0) {
					return room.isBelowIntakePressureFloor(target, allowVacuum) ? BLOCKED_LOW_PRESSURE : BLOCKED_NO_GAS;
				}
				this.compair.setFill(Math.min(this.compair.getMaxFill(), this.compair.getFill() + taken));
				return BLOCKED_NONE;
			}
			// 罐满时跳过按需 BFS 探测以避免额外开销，此时不应误报“环境中无目标气体”
			if(room == null && toExtract <= 0) {
				return BLOCKED_NONE;
			}
		}

		if(EuropaLostMode.isEuropaWorld(worldObj)) {
			// 欧罗巴室外：禁止烟雾与污染气体；暴风期间室外采集效率降低 75%（保留 25% 速率：25 mB/t）
			if(EuropaRoomAtmosphere.isSmokeOrPollutingFluid(target)) {
				return BLOCKED_POLLUTING;
			}
			boolean outdoorStorm = EuropaStormManager.isStormActive(worldObj)
					&& !EuropaSpaceCompat.isBreathableBySpaceModAt(worldObj, xCoord, yCoord + 1, zCoord);
			if(outdoorStorm) {
				this.stormReduced = true;
				toExtract = Math.min(MAX_EXTRACT_PER_TICK / 4, space);
			}
			if(target == getEelooAir()) {
				if(toExtract > 0) {
					if(EuropaSpaceCompat.isSpaceModLoaded()) {
						EuropaSpaceCompat.tryConsumeSpaceAtmosphere(worldObj, xCoord, yCoord, zCoord, target, toExtract);
					}
					this.compair.setFill(Math.min(this.compair.getMaxFill(), this.compair.getFill() + toExtract));
				}
				return BLOCKED_NONE;
			}
			if(EuropaSpaceCompat.isSpaceModLoaded()) {
				if(EuropaSpaceCompat.tryConsumeSpaceAtmosphere(worldObj, xCoord, yCoord, zCoord, target, toExtract)) {
					if(toExtract > 0) {
						this.compair.setFill(Math.min(this.compair.getMaxFill(), this.compair.getFill() + toExtract));
					}
					return BLOCKED_NONE;
				}
			}
			return BLOCKED_NO_GAS;
		}

		if(CoreboundMode.isCoreboundWorld(worldObj)) {
			// 落日七号室外大气统一为专属流体「地心岩气」：室外仅允许抽取地心岩气，严禁凭空抽氧气/空气
			if(EuropaRoomAtmosphere.isSmokeOrPollutingFluid(target)) {
				return BLOCKED_POLLUTING;
			}
			FluidType rockGas = getCoreboundRockGas();
			if(target == rockGas) {
				if(toExtract > 0) {
					float mult = com.makentmgreatagain.corebound.CoreboundPhenomenaManager.getOutdoorRockGasIntakeMultiplier(
							worldObj, xCoord, yCoord, zCoord);
					int gain = (mult > 1.01F) ? Math.min(space, Math.round(MAX_EXTRACT_PER_TICK * mult)) : toExtract;
					this.compair.setFill(Math.min(this.compair.getMaxFill(), this.compair.getFill() + gain));
				}
				return BLOCKED_NONE;
			}
			return BLOCKED_NO_GAS;
		}

		// 非欧罗巴维度
		if(EuropaSpaceCompat.isSpaceModLoaded()) {
			if(EuropaRoomAtmosphere.isSmokeOrPollutingFluid(target)) {
				return BLOCKED_POLLUTING;
			}
			if(EuropaSpaceCompat.tryConsumeSpaceAtmosphere(worldObj, xCoord, yCoord, zCoord, target, toExtract)) {
				if(toExtract > 0) {
					this.compair.setFill(Math.min(this.compair.getMaxFill(), this.compair.getFill() + toExtract));
				}
				return BLOCKED_NONE;
			}
			return BLOCKED_NO_GAS;
		}

		// 原版 HBM 非欧罗巴维度：仅抽取默认 Fluids.AIR
		if(target == Fluids.AIR) {
			if(toExtract > 0) {
				this.compair.setFill(Math.min(this.compair.getMaxFill(), this.compair.getFill() + toExtract));
			}
			return BLOCKED_NONE;
		}
		return BLOCKED_NO_GAS;
	}

	private EuropaRoomAtmosphere tryActivateRoomThrottled(FluidType target) {
		EuropaRoomAtmosphere room = EuropaCleanRoomManager.tryActivateRoomAt(worldObj, xCoord, yCoord + 1, zCoord);
		// 落日七号专采地心岩气的室外机只探测 y+1 一次，不重复打两次 BFS
		boolean outdoorRockGasMode = CoreboundMode.isCoreboundWorld(worldObj) && target == getCoreboundRockGas();
		if(room == null && !outdoorRockGasMode) {
			room = EuropaCleanRoomManager.tryActivateRoomAt(worldObj, xCoord, yCoord, zCoord);
		}
		if(room != null) {
			this.roomRetryBackoff = 20;
			this.roomRetryCooldown = 0;
		} else {
			int cap = outdoorRockGasMode ? 600 : 200; // 室外岩气机退避至 30s，彻底避免饿死真正气密舱激活
			this.roomRetryCooldown = this.roomRetryBackoff;
			this.roomRetryBackoff = Math.min(cap, this.roomRetryBackoff * 2);
		}
		return room;
	}

	private static EuropaRoomAtmosphere findRoomAtmosphere(World world, int x, int y, int z) {
		EuropaRoomAtmosphere room = EuropaCleanRoomManager.getRoomAtmosphereAt(world, x, y, z);
		if(room == null) {
			room = EuropaCleanRoomManager.getRoomAtmosphereAt(world, x, y + 1, z);
		}
		return room;
	}

	private static FluidType resolveDefaultEuropaFluid(World world, int x, int y, int z) {
		FluidType eelooAir = getEelooAir();
		if(world == null || world.isRemote) return eelooAir;
		EuropaRoomAtmosphere room = findRoomAtmosphere(world, x, y, z);
		if(room != null && room.isAcidMistCleared()) {
			return Fluids.CARBONDIOXIDE;
		}
		return eelooAir;
	}

	private static FluidType getEelooAir() {
		if(ModFluids.EELOO_AIR != null && ModFluids.EELOO_AIR.type != null && ModFluids.EELOO_AIR.type != Fluids.NONE) {
			return ModFluids.EELOO_AIR.type;
		}
		return Fluids.CARBONDIOXIDE;
	}

	private static FluidType getCoreboundRockGas() {
		if(ModFluids.COREBOUND_ROCK_GAS != null && ModFluids.COREBOUND_ROCK_GAS.type != null
				&& ModFluids.COREBOUND_ROCK_GAS.type != Fluids.NONE) {
			return ModFluids.COREBOUND_ROCK_GAS.type;
		}
		return Fluids.CARBONDIOXIDE;
	}

	@Override
	public AudioWrapper createAudioLoop() {
		return MainRegistry.proxy.getLoopedSound(NTMSounds.ELECTRIC_MOTOR_LOOP, xCoord, yCoord, zCoord, 0.25F, 10F, 1.0F, 20);
	}

	@Override
	public void onChunkUnload() {
		super.onChunkUnload();
		if(this.audio != null) {
			this.audio.stopSound();
			this.audio = null;
		}
	}

	@Override
	public void invalidate() {
		super.invalidate();
		if(this.audio != null) {
			this.audio.stopSound();
			this.audio = null;
		}
	}

	@Override
	public void serialize(ByteBuf buf) {
		super.serialize(buf);
		buf.writeLong(this.power);
		this.compair.serialize(buf);
		buf.writeByte(this.blockedReason);
		buf.writeBoolean(this.stormReduced);
		buf.writeBoolean(this.isRunning);
	}

	@Override
	public void deserialize(ByteBuf buf) {
		super.deserialize(buf);
		this.power = buf.readLong();
		FluidType prevType = this.compair != null ? this.compair.getTankType() : Fluids.NONE;
		this.compair.deserialize(buf);
		this.blockedReason = buf.readByte();
		this.stormReduced = buf.readBoolean();
		this.isRunning = buf.readBoolean();
		FluidType nextType = this.compair != null ? this.compair.getTankType() : Fluids.NONE;
		if(prevType != nextType && this.worldObj != null && this.worldObj.isRemote) {
			this.worldObj.markBlockRangeForRenderUpdate(
					xCoord - 2, yCoord, zCoord - 2,
					xCoord + 2, yCoord, zCoord + 2);
		}
	}

	@Override
	public void readFromNBT(NBTTagCompound nbt) {
		super.readFromNBT(nbt);
		this.power = nbt.getLong("power");
		this.compair.readFromNBT(nbt, "compair");
		this.userConfigured = nbt.getBoolean("userConfigured");
	}

	@Override
	public void writeToNBT(NBTTagCompound nbt) {
		super.writeToNBT(nbt);
		nbt.setLong("power", this.power);
		this.compair.writeToNBT(nbt, "compair");
		nbt.setBoolean("userConfigured", this.userConfigured);
	}

	@Override
	public boolean canConnect(ForgeDirection dir) {
		return dir != ForgeDirection.UP && dir != ForgeDirection.DOWN;
	}

	private static boolean sameFluid(FluidType a, FluidType b) {
		if(a == b) return true;
		if(a == null || b == null) return false;
		String na = a.getUnlocalizedName();
		return na != null && na.equals(b.getUnlocalizedName());
	}

	@Override
	public boolean canConnect(FluidType type, ForgeDirection dir) {
		if(dir == ForgeDirection.UP || dir == ForgeDirection.DOWN) return false;
		if(this.compair == null || type == null || type == Fluids.NONE) return false;
		return sameFluid(type, this.compair.getTankType());
	}

	@Override public void setPower(long i) { this.power = i; }
	@Override public long getPower() { return this.power; }
	@Override public long getMaxPower() { return 2_000L; }

	@Override public FluidTank[] getAllTanks() { return new FluidTank[] { this.compair }; }
	@Override public FluidTank[] getSendingTanks() { return new FluidTank[] { this.compair }; }

	@Override
	public AxisAlignedBB getRenderBoundingBox() {
		if(this.bb == null) {
			this.bb = AxisAlignedBB.getBoundingBox(
					xCoord - 1,
					yCoord,
					zCoord - 1,
					xCoord + 2,
					yCoord + 1,
					zCoord + 2);
		}
		return this.bb;
	}

	private byte lastComparator = -1;

	public byte getComparatorValue() {
		return this.compair != null
				? com.makentmgreatagain.util.AddonRedstoneHelper.calcComparator(this.compair.getFill(), this.compair.getMaxFill()) : 0;
	}

	@Override
	public String[] getFunctionInfo() {
		return new String[] {
				PREFIX_VALUE + "power",
				PREFIX_VALUE + "fill",
				PREFIX_VALUE + "max",
				PREFIX_VALUE + "blocked",
				PREFIX_VALUE + "redstone"
		};
	}

	@Override
	public String provideRORValue(String name) {
		if((PREFIX_VALUE + "power").equals(name))    return "" + this.power;
		if((PREFIX_VALUE + "fill").equals(name))     return "" + (this.compair != null ? this.compair.getFill() : 0);
		if((PREFIX_VALUE + "max").equals(name))      return "" + (this.compair != null ? this.compair.getMaxFill() : 0);
		if((PREFIX_VALUE + "blocked").equals(name))  return "" + this.blockedReason;
		if((PREFIX_VALUE + "redstone").equals(name)) return "" + (com.makentmgreatagain.util.AddonRedstoneHelper.isPowered(worldObj, xCoord, yCoord, zCoord, getPorts()) ? 1 : 0);
		return null;
	}

	@Override
	@SideOnly(Side.CLIENT)
	public double getMaxRenderDistanceSquared() {
		return 65536.0D;
	}
}
