package com.makentmgreatagain.europa;

import java.util.Set;

import com.hbm.inventory.fluid.FluidType;
import com.hbm.inventory.fluid.Fluids;
import com.hbm.inventory.fluid.tank.FluidTank;
import com.hbm.main.MainRegistry;
import com.hbm.module.portmanager.ModulePortManFluidAdaptive;
import com.hbm.module.portmanager.ModulePortManPower;
import com.hbm.sound.AudioWrapper;
import com.hbm.tileentity.TileEntityLoadedBase;
import com.hbm.tileentity.TilePort.PortDef;
import com.hbm.tileentity.network.TileEntityPipeBaseNT;
import com.hbm.util.fauxpointtwelve.DirPos;

import api.hbm.energymk2.IEnergyReceiverMK2;
import api.hbm.fluidmk2.IFluidStandardReceiverMK2;
import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import io.netty.buffer.ByteBuf;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.AxisAlignedBB;
import net.minecraftforge.common.util.ForgeDirection;

/**
 * 「正压空气洗涤机」TileEntity（参考航天版大气排放器 2×3×2 架构，专职欧罗巴严密气密洁净室正压维持）：
 * <ul>
 *   <li>蓄电 100,000 HE：纯电过滤 50 HE/t，通入淡水或氧气增效洗涤仅需 20 HE/t + 2 mB/s；</li>
 *   <li>每 40 tick (2 秒) 自动对所在空间执行严格 6 向气密泛洪（最大 4,096 m³），断电或气密泄漏时立即撤除正压保护；</li>
 *   <li>客户端运转时顶部风扇平滑旋转、释放淡青白洁净气流粒子并伴随柔和风机声。</li>
 * </ul>
 */
public class TileEntityPositiveAirScrubber extends TileEntityLoadedBase
		implements IEnergyReceiverMK2, IFluidStandardReceiverMK2 {

	public static final long MAX_POWER = 100_000L;
	public static final long POWER_DRY_PER_TICK = 50L;
	public static final long POWER_WET_PER_TICK = 20L;
	public static final int  FLUID_CAPACITY = 16_000;

	public FluidTank tank;
	public long power;

	public boolean isSealed = false;
	public boolean isRunning = false;
	public int sealedVolume = 0;
	public int leakX = 0;
	public int leakY = 0;
	public int leakZ = 0;
	/** 室内雾霾浓度：0.0 = 完全净化洁净室，1.0 = 充满室外酸绿雾霾。 */
	public float hazeLevel = 1.0F;

	public float fan = 0.0F;
	public float prevFan = 0.0F;

	private int sealCheckTimer = 0;
	private int fluidTickCounter = 0;
	private int pipeAdaptTimer = 0;
	private EuropaCleanRoomManager.CleanCellVolume lastRoomCells = null;
	private AudioWrapper audio;

	protected ModulePortManFluidAdaptive moduleFluidPorts;
	protected ModulePortManPower modulePowerPorts;
	protected PortDef[] cachedPorts;

	private AxisAlignedBB bb;

	public TileEntityPositiveAirScrubber() {
		this.tank = new FluidTank(Fluids.WATER, FLUID_CAPACITY);
		this.moduleFluidPorts = new ModulePortManFluidAdaptive(this).setInputTanks(getReceivingTanks());
		this.modulePowerPorts = new ModulePortManPower(this).onlyInput();
	}

	public static boolean isAcceptedWashFluid(FluidType type) {
		return type == Fluids.WATER || type == Fluids.OXYGEN;
	}

	@Override
	public void updateEntity() {
		if(!worldObj.isRemote) {
			// 空罐时自动适配紧邻管道的淡水/氧气流体类型，无需强制先用流体识别器切液
			if(tank.getFill() == 0) {
				if(pipeAdaptTimer <= 0) {
					pipeAdaptTimer = 10;
					autoAdaptAdjacentPipeFluid();
				} else {
					pipeAdaptTimer--;
				}
			}

			PortDef[] ports = getPorts();
			this.moduleFluidPorts.update(ports);
			this.modulePowerPorts.update(ports);

			// 定期重测气密状态（中小舱室每 10 tick 响应气闸开关门；超大型 48×48×48 厂房自动放缓至 20~40 tick 保性能）
			if(sealCheckTimer <= 0) {
				recheckSeal();
				sealCheckTimer = (sealedVolume > 16384) ? 40 : (sealedVolume > 4096 ? 20 : 10);
			} else {
				sealCheckTimer--;
			}

			boolean wetBoost = isAcceptedWashFluid(tank.getTankType()) && tank.getFill() > 0;
			long needPower = wetBoost ? POWER_WET_PER_TICK : POWER_DRY_PER_TICK;

			if(isSealed && power >= needPower) {
				power -= needPower;
				isRunning = true;
				if(wetBoost) {
					fluidTickCounter++;
					if(fluidTickCounter >= 10) {
						fluidTickCounter = 0;
						tank.setFill(Math.max(0, tank.getFill() - 1));
					}
				}
				// 洗涤机工作中：缓慢消除室内雾霾（纯电约 11 秒清空，通水/通氧增效约 7.5 秒清空）
				float purgeStep = wetBoost ? 0.0065F : 0.0045F;
				if(hazeLevel > 0.0F) {
					hazeLevel = Math.max(0.0F, hazeLevel - purgeStep);
				}
				EuropaCleanRoomManager.updateRoomHaze(worldObj, xCoord, yCoord, zCoord, lastRoomCells, hazeLevel);
				if(hazeLevel < 0.35F) {
					EuropaSpaceCompat.registerScrubberAtmosphere(this);
				} else {
					EuropaSpaceCompat.unregisterScrubberAtmosphere(this);
				}
			} else if(isSealed) {
				// 室内依然严格密封，只是洗涤机断电停机：锁住当前洁净度，绝不变成室外 Eeloo大气
				isRunning = false;
				if(lastRoomCells != null && hazeLevel < 0.99F) {
					EuropaCleanRoomManager.updateRoomHaze(worldObj, xCoord, yCoord, zCoord, lastRoomCells, hazeLevel);
				}
				if(hazeLevel < 0.35F) {
					EuropaSpaceCompat.registerScrubberAtmosphere(this);
				} else {
					EuropaSpaceCompat.unregisterScrubberAtmosphere(this);
				}
			} else {
				isRunning = false;
				EuropaSpaceCompat.unregisterScrubberAtmosphere(this);
				// 门/墙破损未封闭：室外 Eeloo大气缓慢倒灌充满室内（约 12.5 秒从 0% 涨至 100%）
				if(hazeLevel < 1.0F) {
					hazeLevel = Math.min(1.0F, hazeLevel + 0.004F);
				}
				if(lastRoomCells != null && hazeLevel < 0.99F) {
					EuropaCleanRoomManager.updateRoomHaze(worldObj, xCoord, yCoord, zCoord, lastRoomCells, hazeLevel);
				} else {
					EuropaCleanRoomManager.unregisterCleanRoom(worldObj, xCoord, yCoord, zCoord);
				}
			}

			networkPackNT(64);
		} else {
			prevFan = fan;
			if(isRunning) {
				fan += 32.0F;
				if(fan >= 360.0F) {
					fan -= 360.0F;
					prevFan -= 360.0F;
				}
				if(audio == null) {
					audio = createAudioLoop();
					if(audio != null) audio.startSound();
				} else if(!audio.isPlaying()) {
					audio = rebootAudio(audio);
				}
				if(audio != null) {
					audio.keepAlive();
					audio.updateVolume(getVolume(0.18F));
				}

				// 顶部淡青白洁净气流微粒
				if(worldObj.rand.nextInt(4) == 0) {
					ForgeDirection dir = ForgeDirection.getOrientation(Math.max(2, getBlockMetadata() - 10));
					ForgeDirection rot = dir.getRotation(ForgeDirection.UP);
					double cx = xCoord + 0.5D - dir.offsetX * 0.5D + rot.offsetX * 0.5D;
					double cz = zCoord + 0.5D - dir.offsetZ * 0.5D + rot.offsetZ * 0.5D;
					double px = cx + (worldObj.rand.nextDouble() - 0.5D) * 0.9D;
					double pz = cz + (worldObj.rand.nextDouble() - 0.5D) * 0.9D;
					worldObj.spawnParticle("reddust", px, yCoord + 2.95D, pz, -0.35D, 0.95D, 0.95D);
				}
			} else if(audio != null) {
				audio.stopSound();
				audio = null;
			}
		}
	}

	/** 当洗涤罐为空时，检查 8 个接口外侧的流体管道，若接入了淡水或氧气管道则自动切换储罐类型。 */
	private void autoAdaptAdjacentPipeFluid() {
		if(worldObj == null || tank.getFill() > 0) return;
		for(PortDef def : getPorts()) {
			if(def == null || def.portConnections == null) continue;
			for(DirPos con : def.portConnections) {
				TileEntity te = worldObj.getTileEntity(con.getX(), con.getY(), con.getZ());
				if(te instanceof TileEntityPipeBaseNT) {
					FluidType pipeType = ((TileEntityPipeBaseNT) te).getType();
					if(isAcceptedWashFluid(pipeType) && pipeType != tank.getTankType()) {
						tank.setTankType(pipeType);
						markDirty();
						return;
					}
				}
			}
		}
	}

	/** 立即执行一次严格气密检查并同步洁净空间注册表。 */
	public void recheckSeal() {
		if(worldObj == null || worldObj.isRemote) return;
		ForgeDirection dir = ForgeDirection.getOrientation(Math.max(2, getBlockMetadata() - 10));
		EuropaCleanRoomManager.SealResult res = EuropaCleanRoomManager.evaluateSealedVolume(
				worldObj, xCoord, yCoord, zCoord, dir);
		this.isSealed = res.sealed;
		this.sealedVolume = res.sealed ? res.cells.size() : 0;
		this.leakX = res.leakX;
		this.leakY = res.leakY;
		this.leakZ = res.leakZ;

		if(res.sealed) {
			EuropaCleanRoomManager.CleanCellVolume prevCells = this.lastRoomCells;
			this.lastRoomCells = res.cells;
			// 若该密封房间原本已由无洗涤机残留洁净室保压，则直接继承其洁净度并接管，避免重放/挪动洗涤机时空气被重置
			float inheritedHaze = EuropaCleanRoomManager.absorbResidualZonesInCells(worldObj, res.cells);
			if(inheritedHaze < this.hazeLevel) {
				this.hazeLevel = inheritedHaze;
			}
			EuropaCleanRoomManager.registerCleanRoom(worldObj, xCoord, yCoord, zCoord, res.cells, this.hazeLevel);
			// 若玩家刚关闭气闸内门/隔断门，把被门隔开但依然严格密封的子舱室无缝转交保压，防止密闭气闸凭空刷毒雾
			if(prevCells != null && res.cells.size() < prevCells.size() && this.hazeLevel < 0.95F) {
				EuropaCleanRoomManager.preservePartitionedSubRooms(worldObj, prevCells, res.cells, this.hazeLevel);
			}
		} else if(this.lastRoomCells == null || this.hazeLevel >= 0.99F) {
			EuropaCleanRoomManager.unregisterCleanRoom(worldObj, xCoord, yCoord, zCoord);
		}
	}

	/** 玩家拆掉洗涤机时，若当前室内依然严密气密且已净化，则把洁净空气无缝转交为残留气密室，不瞬间变成 Eeloo大气。 */
	public void preserveSealedRoomOnBreak() {
		if(worldObj == null || worldObj.isRemote) return;
		if(this.isSealed && this.hazeLevel < 0.95F && this.lastRoomCells != null && !this.lastRoomCells.isEmpty()) {
			EuropaCleanRoomManager.preserveSealedZone(
					worldObj, xCoord, yCoord + 1, zCoord, this.lastRoomCells, this.hazeLevel);
		}
	}

	/**
	 * 2×3×2 底座 4 格的 8 向外露接口（每格 1 个唯一 PortDef 带 2 个外向连接方向，避免重复 BlockPos 覆盖节点）。
	 */
	public PortDef[] getPorts() {
		if(cachedPorts == null) {
			ForgeDirection dir = ForgeDirection.getOrientation(Math.max(2, getBlockMetadata() - 10));
			ForgeDirection rot = dir.getRotation(ForgeDirection.UP);
			cachedPorts = new PortDef[] {
				PortDef.make(xCoord, yCoord, zCoord, dir, rot.getOpposite()),
				PortDef.make(xCoord + rot.offsetX, yCoord, zCoord + rot.offsetZ, dir, rot),
				PortDef.make(xCoord - dir.offsetX, yCoord, zCoord - dir.offsetZ, dir.getOpposite(), rot.getOpposite()),
				PortDef.make(xCoord - dir.offsetX + rot.offsetX, yCoord, zCoord - dir.offsetZ + rot.offsetZ, dir.getOpposite(), rot)
			};
		}
		return cachedPorts;
	}

	@Override
	public AudioWrapper createAudioLoop() {
		return MainRegistry.proxy.getLoopedSound("hbm:block.motor", xCoord, yCoord, zCoord, 0.18F, 10.0F, 1.0F, 20);
	}

	@Override
	public void onChunkUnload() {
		super.onChunkUnload();
		if(worldObj != null && !worldObj.isRemote) {
			this.modulePowerPorts.destroy();
			this.moduleFluidPorts.destroy();
			EuropaCleanRoomManager.unregisterCleanRoom(worldObj, xCoord, yCoord, zCoord);
			EuropaSpaceCompat.unregisterScrubberAtmosphere(this);
		}
		if(audio != null) {
			audio.stopSound();
			audio = null;
		}
	}

	@Override
	public void invalidate() {
		super.invalidate();
		if(worldObj != null && !worldObj.isRemote) {
			this.modulePowerPorts.destroy();
			this.moduleFluidPorts.destroy();
			EuropaCleanRoomManager.unregisterCleanRoom(worldObj, xCoord, yCoord, zCoord);
			EuropaSpaceCompat.unregisterScrubberAtmosphere(this);
		}
		if(audio != null) {
			audio.stopSound();
			audio = null;
		}
	}

	@Override
	public void readFromNBT(NBTTagCompound nbt) {
		super.readFromNBT(nbt);
		this.power = nbt.getLong("power");
		this.tank.readFromNBT(nbt, "tank");
		this.isSealed = nbt.getBoolean("sealed");
		this.isRunning = nbt.getBoolean("running");
		this.sealedVolume = nbt.getInteger("vol");
		this.leakX = nbt.getInteger("lx");
		this.leakY = nbt.getInteger("ly");
		this.leakZ = nbt.getInteger("lz");
		this.hazeLevel = nbt.hasKey("haze") ? nbt.getFloat("haze") : (this.isRunning ? 0.0F : 1.0F);
	}

	@Override
	public void writeToNBT(NBTTagCompound nbt) {
		super.writeToNBT(nbt);
		nbt.setLong("power", this.power);
		this.tank.writeToNBT(nbt, "tank");
		nbt.setBoolean("sealed", this.isSealed);
		nbt.setBoolean("running", this.isRunning);
		nbt.setInteger("vol", this.sealedVolume);
		nbt.setInteger("lx", this.leakX);
		nbt.setInteger("ly", this.leakY);
		nbt.setInteger("lz", this.leakZ);
		nbt.setFloat("haze", this.hazeLevel);
	}

	@Override
	public void serialize(ByteBuf buf) {
		buf.writeLong(this.power);
		this.tank.serialize(buf);
		buf.writeBoolean(this.isSealed);
		buf.writeBoolean(this.isRunning);
		buf.writeInt(this.sealedVolume);
		buf.writeInt(this.leakX);
		buf.writeInt(this.leakY);
		buf.writeInt(this.leakZ);
		buf.writeFloat(this.hazeLevel);
	}

	@Override
	public void deserialize(ByteBuf buf) {
		this.power = buf.readLong();
		this.tank.deserialize(buf);
		this.isSealed = buf.readBoolean();
		this.isRunning = buf.readBoolean();
		this.sealedVolume = buf.readInt();
		this.leakX = buf.readInt();
		this.leakY = buf.readInt();
		this.leakZ = buf.readInt();
		this.hazeLevel = buf.readFloat();
	}

	@Override public FluidTank[] getAllTanks() { return new FluidTank[] { this.tank }; }
	@Override public FluidTank[] getReceivingTanks() { return new FluidTank[] { this.tank }; }

	@Override public void setPower(long i) { this.power = Math.max(0L, Math.min(MAX_POWER, i)); }
	@Override public long getPower() { return this.power; }
	@Override public long getMaxPower() { return MAX_POWER; }

	@Override
	public AxisAlignedBB getRenderBoundingBox() {
		if(bb == null) {
			bb = AxisAlignedBB.getBoundingBox(xCoord - 1, yCoord, zCoord - 1, xCoord + 2, yCoord + 3, zCoord + 2);
		}
		return bb;
	}

	@Override
	@SideOnly(Side.CLIENT)
	public double getMaxRenderDistanceSquared() {
		return 65536.0D;
	}
}
