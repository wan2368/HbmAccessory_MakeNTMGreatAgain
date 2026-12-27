package com.makentmgreatagain.tileentity;

import api.hbm.fluidmk2.FluidNetMK2;
import api.hbm.fluidmk2.FluidNode;
import api.hbm.fluidmk2.IFluidConnectorMK2;
import api.hbm.fluidmk2.IFluidPipeSingle;
import api.hbm.fluidmk2.IFluidProviderMK2;
import api.hbm.fluidmk2.IFluidReceiverMK2;
import api.hbm.fluidmk2.IFluidStandardSenderMK2;
import api.hbm.fluidmk2.IFluidUserMK2;
import com.hbm.blocks.BlockDummyable;
import com.hbm.interfaces.IControlReceiver;
import com.hbm.inventory.fluid.FluidType;
import com.hbm.inventory.fluid.Fluids;
import com.hbm.inventory.fluid.tank.FluidTank;
import com.hbm.inventory.fluid.trait.FluidTraitSimple.FT_Plasma;
import com.hbm.items.machine.IItemFluidIdentifier;
import com.hbm.tileentity.TileEntityLoadedBase;
import com.hbm.tileentity.TileEntityProxyBase;
import com.hbm.tileentity.TileEntityProxyCombo;
import com.hbm.tileentity.network.TileEntityPipeBaseNT;
import com.hbm.uninos.UniNodespace;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.inventory.IInventory;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;
import net.minecraft.network.NetworkManager;
import net.minecraft.network.Packet;
import net.minecraft.network.play.server.S35PacketUpdateTileEntity;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.AxisAlignedBB;
import net.minecraft.util.Vec3;
import net.minecraftforge.common.util.ForgeDirection;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;

/**
 * 流体投送探头 TileEntity：
 * <ul>
 *   <li>无内部大储罐缓存，直接与贴靠的 HBM 流体管道（FluidNetMK2 / UniNodespace）、储罐、机器及多方块代理接口交互。</li>
 *   <li>仅与流体投送探头互连，共享现有投送中继节点网络（32 格直连 / 中继多跳）。</li>
 *   <li>支持 9 格流体过滤槽（黑白名单）、流体识别码槽位、压强限定（自动 / 0~5 PU）及每格独立单次传输上限（发送/接收均支持）。</li>
 * </ul>
 */
public class TileEntityFluidProbe extends TileEntity implements IControlReceiver, IFluidConnectorMK2, IInventory {

	public static final double DEFAULT_MAX_RANGE = 32.0D;
	public static final int FILTER_SLOTS = 9;
	public static final int MAX_TARGETS = 16;
	public static final int DEFAULT_MAX_TRANSFER = 1000;
	public static final int HARD_MAX_TRANSFER = 1_000_000;

	public static final byte STATE_IDLE = 0;
	public static final byte STATE_ALIGNING = 1;
	public static final byte STATE_FIRING = 2;
	public static final byte STATE_OUT_OF_RANGE = 4;
	public static final byte STATE_BLIND_SPOT = 5;
	public static final byte STATE_TARGET_FULL = 6;
	public static final byte STATE_UNBOUND = 7;

	public static final int[] POLL_PRESETS = { 1, 10, 20, 40, 80 };

	// 自定义名称
	public String probeName = "";

	// 模式与传输参数
	public boolean isReceiver = false;
	public int pollInterval = 20;
	/** 默认单次传输上限（mB），发送端与接收端通用；单独设置过槽位上限的流体以槽位上限为准。 */
	public int maxTransferPerPulse = DEFAULT_MAX_TRANSFER;
	/** 压强过滤：-1 = 自动匹配任意压强 (0~5 PU)；0..5 = 仅传输该指定压强。 */
	public int pressureMode = -1;
	public boolean whitelist = true;
	public boolean roundRobin = false;

	// 9 格流体过滤槽 + 每格独立单次上限（0 = 沿用全局默认上限）
	public final FluidType[] filterFluids = new FluidType[FILTER_SLOTS];
	public final int[] filterCaps = new int[FILTER_SLOTS];
	/** 当前选中的流体槽（0~8），用于识别码写入或输入框改单独上限。 */
	public int selectedFilterSlot = 0;

	// 流体识别码槽位（1 格实体 IInventory 槽）
	public ItemStack identifierStack = null;

	// 绑定目标与接收端优先级顺序（仅流体投送探头）
	public long probeUid = 0L;
	public final List<int[]> targets = new ArrayList<int[]>();
	public final List<Long> targetUids = new ArrayList<Long>();
	public final List<int[]> preferredSenders = new ArrayList<int[]>();
	public int rrIndex = 0;
	/** 1t 极速档一对多轮询时，对单个目标连续稳定输液 20t（1s）再切到下一个目标，避免每 tick 疯狂甩头。 */
	private transient int rrBurstTargetIdx = -1;
	private transient int rrBurstTicksLeft = 0;
	private transient boolean checkingPriority = false;
	private transient long lastTransferTick = -1L;

	// 当前锁定目标与中继路径（同步至客户端用于云台对准与激光渲染）
	public boolean hasActiveTarget = false;
	public int activeTargetX, activeTargetY, activeTargetZ;
	public final List<int[]> activeRouteRelays = new ArrayList<int[]>();
	private int activeTargetListIdx = -1;

	// 路径缓存
	private int cachedNetVersion = -1;
	private ForgeDirection cachedRouteFacing;
	private final Map<String, DeliveryRelayNetwork.RouteResult> routeCache =
			new HashMap<String, DeliveryRelayNetwork.RouteResult>();

	// 待发计划（与 5t 云台平滑转向同步）
	private FluidType pendingFluid = Fluids.NONE;
	private int pendingPressure = 0;
	private int pendingAmount = 0;
	private boolean pendingExact = false;

	// 运行态
	public byte state = STATE_UNBOUND;
	public int alignTicks = 0;
	public int lockHoldTicks = 0;
	public int beamHoldTicks = 0;
	private int pollTimer = 0;
	private int backoffTicks = 0;
	private transient boolean hostWasEmpty = false;
	private transient boolean autoPopulatedOnce = false;
	/** 标记当前 9 格过滤是否由自动识别填入：切换发送/接收模式时可自动替换为另一侧流体，不覆盖玩家手动配置。 */
	public boolean filtersAutoPopulated = false;

	// 接收端活跃来源追踪（单源对准 / 多源全向汇聚球）
	public boolean hasActiveSender = false;
	public boolean omniReceiveMode = false;
	public int activeSenderX, activeSenderY, activeSenderZ;

	// 客户端云台平滑角度
	public float yaw = 0F, prevYaw = 0F;
	public float pitch = 0F, prevPitch = 0F;
	public boolean clientAligned = false;

	public TileEntityFluidProbe() {
		Arrays.fill(filterFluids, Fluids.NONE);
	}

	public double getMaxRange() {
		return DEFAULT_MAX_RANGE;
	}

	public String getDisplayLabel() {
		if(probeName != null && !probeName.trim().isEmpty()) {
			return probeName.trim();
		}
		return "(" + xCoord + "," + yCoord + "," + zCoord + ")";
	}

	public ForgeDirection getFacing() {
		int meta = this.worldObj != null ? this.getBlockMetadata() : 1;
		return ForgeDirection.getOrientation(meta % 6);
	}

	public ForgeDirection getAttachDir() {
		return getFacing().getOpposite();
	}

	@Override
	public boolean canConnect(FluidType type, ForgeDirection dir) {
		return dir == getAttachDir();
	}

	public Vec3 getLensWorldPos() {
		ForgeDirection f = getFacing();
		double pivotHeight = 0.375D;
		return Vec3.createVectorHelper(
				xCoord + 0.5D - f.offsetX * (0.5D - pivotHeight),
				yCoord + 0.5D - f.offsetY * (0.5D - pivotHeight),
				zCoord + 0.5D - f.offsetZ * (0.5D - pivotHeight));
	}

	public Vec3 getBeamEndpointWorldPos() {
		if(isReceiver && omniReceiveMode) {
			ForgeDirection f = getFacing();
			double orbHeight = 0.78D;
			return Vec3.createVectorHelper(
					xCoord + 0.5D + f.offsetX * (orbHeight - 0.5D),
					yCoord + 0.5D + f.offsetY * (orbHeight - 0.5D),
					zCoord + 0.5D + f.offsetZ * (orbHeight - 0.5D));
		}
		return getLensWorldPos();
	}

	// ==================== 主循环 ====================

	@Override
	public void updateEntity() {
		if(worldObj == null) return;
		if(worldObj.isRemote) {
			updateClientGimbal();
			return;
		}
		if(!autoPopulatedOnce) {
			autoPopulatedOnce = true;
			autoPopulateFiltersFromHost();
		}
		if(isReceiver) {
			tickReceiver();
		} else {
			tickSender();
		}
	}

	public void autoPopulateFiltersFromHost() {
		autoPopulateFiltersFromHost(false);
	}

	/**
	 * 零常驻开销的按角色自动填充白名单：
	 * - {@code replaceIfAuto == false}：仅当 9 格过滤槽全空时生效；
	 * - {@code replaceIfAuto == true}（切换发送/接收模式时）：若当前槽位为空或此前为自动填充，则自动清空并重新匹配新角色对应的输出/输入流体；玩家手动改过的过滤不会被覆盖。
	 */
	public void autoPopulateFiltersFromHost(boolean replaceIfAuto) {
		if(worldObj == null || worldObj.isRemote) return;
		boolean anyFilled = false;
		for(int i = 0; i < FILTER_SLOTS; i++) {
			if(filterFluids[i] != null && filterFluids[i] != Fluids.NONE) {
				anyFilled = true;
				break;
			}
		}
		if(anyFilled && !(replaceIfAuto && filtersAutoPopulated)) return;

		TileEntity raw = getRawHostTile();
		if(raw == null || raw instanceof IFluidPipeSingle) return;
		TileEntity core = unwrapProxy(raw);

		FluidTank[] tanks = null;
		if(!isReceiver) {
			if(core instanceof IFluidStandardSenderMK2) {
				tanks = ((IFluidStandardSenderMK2) core).getSendingTanks();
			} else if(core instanceof IFluidUserMK2) {
				tanks = ((IFluidUserMK2) core).getAllTanks();
			}
		} else {
			if(core instanceof api.hbm.fluidmk2.IFluidStandardReceiverMK2) {
				tanks = ((api.hbm.fluidmk2.IFluidStandardReceiverMK2) core).getReceivingTanks();
			} else if(core instanceof IFluidUserMK2) {
				tanks = ((IFluidUserMK2) core).getAllTanks();
			}
		}

		List<FluidType> detected = new ArrayList<FluidType>();
		if(tanks != null) {
			for(FluidTank t : tanks) {
				if(t == null) continue;
				FluidType ft = t.getTankType();
				if(isForbiddenFluid(ft)) continue;
				if(!detected.contains(ft)) {
					detected.add(ft);
					if(detected.size() >= FILTER_SLOTS) break;
				}
			}
		}

		if(replaceIfAuto && filtersAutoPopulated) {
			Arrays.fill(filterFluids, Fluids.NONE);
			Arrays.fill(filterCaps, 0);
		}
		if(detected.isEmpty()) {
			if(replaceIfAuto && filtersAutoPopulated) {
				filtersAutoPopulated = false;
				markDirty();
				syncState();
			}
			return;
		}

		for(int i = 0; i < detected.size() && i < FILTER_SLOTS; i++) {
			filterFluids[i] = detected.get(i);
			filterCaps[i] = 0;
		}
		this.whitelist = true;
		this.filtersAutoPopulated = true;
		markDirty();
		syncState();
	}

	private static class ActiveSenderEntry {
		int x, y, z;
		long expireTick;
		ActiveSenderEntry(int x, int y, int z, long expireTick) {
			this.x = x; this.y = y; this.z = z; this.expireTick = expireTick;
		}
	}

	private final List<ActiveSenderEntry> recentSenders = new ArrayList<ActiveSenderEntry>();

	private void tickReceiver() {
		if(worldObj != null && !recentSenders.isEmpty()) {
			long now = worldObj.getTotalWorldTime();
			Iterator<ActiveSenderEntry> it = recentSenders.iterator();
			while(it.hasNext()) {
				if(it.next().expireTick < now) it.remove();
			}
			updateReceiverAimMode();
		} else if(hasActiveSender || omniReceiveMode) {
			hasActiveSender = false;
			omniReceiveMode = false;
			syncState();
		}
		if(state != STATE_IDLE) {
			setState(STATE_IDLE);
		}
		if(!preferredSenders.isEmpty() && (worldObj.getTotalWorldTime() % 100L == 0L)) {
			pruneStalePreferredSenders();
		}
	}

	private void pruneStalePreferredSenders() {
		if(worldObj == null || preferredSenders.isEmpty()) return;
		boolean removed = false;
		for(int i = preferredSenders.size() - 1; i >= 0; i--) {
			int[] p = preferredSenders.get(i);
			if(!worldObj.blockExists(p[0], p[1], p[2])) continue;
			TileEntity te = worldObj.getTileEntity(p[0], p[1], p[2]);
			boolean valid = (te instanceof TileEntityFluidProbe)
					&& !((TileEntityFluidProbe) te).isReceiver
					&& ((TileEntityFluidProbe) te).isBoundTo(xCoord, yCoord, zCoord);
			if(!valid) {
				preferredSenders.remove(i);
				removed = true;
			}
		}
		if(removed) {
			markDirty();
			syncState();
		}
	}

	private void updateReceiverAimMode() {
		int activeCount = recentSenders.size();
		if(activeCount == 1) {
			ActiveSenderEntry only = recentSenders.get(0);
			boolean changed = !hasActiveSender || omniReceiveMode
					|| activeSenderX != only.x || activeSenderY != only.y || activeSenderZ != only.z;
			hasActiveSender = true;
			omniReceiveMode = false;
			activeSenderX = only.x;
			activeSenderY = only.y;
			activeSenderZ = only.z;
			if(changed) syncState();
		} else if(activeCount >= 2) {
			boolean changed = hasActiveSender || !omniReceiveMode;
			hasActiveSender = false;
			omniReceiveMode = true;
			if(changed) syncState();
		} else if(hasActiveSender || omniReceiveMode) {
			hasActiveSender = false;
			omniReceiveMode = false;
			syncState();
		}
	}

	private void tickSender() {
		if(targets.isEmpty()) {
			clearActivePlan();
			setState(STATE_UNBOUND);
			return;
		}

		if(lockHoldTicks > 0 && state != STATE_ALIGNING && state != STATE_FIRING) {
			lockHoldTicks--;
			if(lockHoldTicks == 0) {
				hasActiveTarget = false;
				beamHoldTicks = 0;
				syncState();
			}
		}
		if(beamHoldTicks > 0 && state != STATE_FIRING) {
			beamHoldTicks--;
			if(beamHoldTicks == 0) {
				syncState();
			}
		}

		// 初次启动或切换目标时：同步 5t 云台平滑转向动画，对准完成再正式输液
		if(state == STATE_ALIGNING) {
			TileEntityFluidProbe receiver = getLoadedReceiver(activeTargetX, activeTargetY, activeTargetZ);
			if(receiver == null || pendingFluid == null || pendingFluid == Fluids.NONE || pendingAmount <= 0) {
				clearActivePlan();
				setState(STATE_IDLE);
				return;
			}
			int hold = Math.max(50, pollInterval + 30);
			lockHoldTicks = hold;
			notifyReceiverHop(receiver, activeRouteRelays, hold);
			alignTicks--;
			if(alignTicks <= 0) {
				DeliveryRelayNetwork.RouteResult route = getCachedRoute(receiver);
				if(route == null) {
					clearActivePlan();
					setState(getRouteFailureState(receiver));
					pollTimer = (pollInterval == 1) ? 0 : 20;
					return;
				}
				long room = receiver.computeAcceptRoom(pendingFluid, pendingPressure, pendingAmount);
				if(room <= 0 || (pendingExact && room < pendingAmount)) {
					clearActivePlan();
					setState(STATE_TARGET_FULL);
					pollTimer = (pollInterval == 1) ? 0 : pollInterval;
					return;
				}
				this.state = STATE_FIRING;
				executeDirectTransfer(receiver);
				syncState();
			}
			return;
		}

		// 非 1t 档位空闲时每 4t 错峰极轻量判空，检测到宿主有液立刻唤醒
		if(pollInterval > 1 && pollTimer > 0) {
			pollTimer--;
			if(hostWasEmpty && (((worldObj.getTotalWorldTime() + ((xCoord * 31L) ^ (yCoord * 17L) ^ zCoord)) & 3L) == 0L)) {
				if(hostHasAnyFluid()) {
					hostWasEmpty = false;
					pollTimer = 0;
					backoffTicks = 0;
				} else {
					return;
				}
			} else {
				return;
			}
		}

		if(pruneStaleTargets() && targets.isEmpty()) {
			clearActivePlan();
			setState(STATE_UNBOUND);
			return;
		}

		if(!hostHasAnyFluid()) {
			boolean hadBeam = beamHoldTicks > 0;
			beamHoldTicks = 0;
			hostWasEmpty = true;
			backoffTicks = 0;
			pollTimer = (pollInterval == 1) ? 0 : Math.max(20, pollInterval);
			setState(STATE_IDLE);
			if(hadBeam) syncState();
			return;
		}
		hostWasEmpty = false;

		int count = targets.size();
		if(rrIndex >= count) rrIndex = 0;
		int startIdx = roundRobin ? rrIndex : 0;

		byte failReason = STATE_IDLE;
		boolean foundAnyWork = false;
		boolean hasReachableTarget = false;

		for(int step = 0; step < count; step++) {
			int idx = (startIdx + step) % count;
			int[] pos = targets.get(idx);
			TileEntityFluidProbe receiver = getLoadedReceiver(pos[0], pos[1], pos[2]);
			if(receiver == null) {
				if(failReason == STATE_IDLE) failReason = STATE_UNBOUND;
				continue;
			}

			DeliveryRelayNetwork.RouteResult route = getCachedRoute(receiver);
			if(route == null) {
				if(failReason == STATE_IDLE) failReason = getRouteFailureState(receiver);
				continue;
			}

			hasReachableTarget = true;
			List<FluidTransferPlan> higherRes = receiver.collectHigherPriorityReservations(this);
			FluidTransferPlan plan = planTransferTo(receiver, higherRes);
			if(plan == null) continue;

			boolean sameTargetLocked = (lockHoldTicks > 0 && hasActiveTarget
					&& activeTargetX == pos[0] && activeTargetY == pos[1] && activeTargetZ == pos[2]
					&& isSameRelayList(activeRouteRelays, route.relayCoords));
			boolean routeChanged = !hasActiveTarget
					|| activeTargetX != pos[0] || activeTargetY != pos[1] || activeTargetZ != pos[2]
					|| !isSameRelayList(activeRouteRelays, route.relayCoords);

			hasActiveTarget = true;
			activeTargetX = pos[0];
			activeTargetY = pos[1];
			activeTargetZ = pos[2];
			activeRouteRelays.clear();
			for(int[] rc : route.relayCoords) {
				activeRouteRelays.add(new int[] { rc[0], rc[1], rc[2] });
			}
			activeTargetListIdx = idx;
			pendingFluid = plan.type;
			pendingPressure = plan.pressure;
			pendingAmount = plan.amount;
			pendingExact = plan.exact;

			int hold = Math.max(50, pollInterval + 30);
			lockHoldTicks = hold;
			backoffTicks = 0;
			notifyReceiverHop(receiver, activeRouteRelays, hold);

			if(sameTargetLocked) {
				boolean stateChanged = (this.state != STATE_FIRING);
				this.state = STATE_FIRING;
				executeDirectTransfer(receiver);
				if(stateChanged || routeChanged) {
					syncState();
				}
			} else {
				alignTicks = 5;
				boolean stateChanged = (this.state != STATE_ALIGNING);
				this.state = STATE_ALIGNING;
				if(stateChanged || routeChanged) {
					syncState();
				}
			}
			foundAnyWork = true;
			break;
		}

		if(!foundAnyWork) {
			boolean hadBeam = beamHoldTicks > 0;
			beamHoldTicks = 0;
			if(pollInterval == 1) {
				backoffTicks = 0;
				pollTimer = 0;
			} else {
				backoffTicks = Math.min(40, backoffTicks + 10);
				pollTimer = pollInterval + backoffTicks;
			}
			setState(hasReachableTarget ? STATE_TARGET_FULL : failReason);
			if(hadBeam) syncState();
		}
	}

	// ==================== HBM 流体网络 / 储罐 / 机器接口交互 ====================

	private static class FluidCandidate {
		final FluidType type;
		final int pressure;
		FluidCandidate(FluidType type, int pressure) {
			this.type = type;
			this.pressure = pressure;
		}
	}

	private static class FluidTransferPlan {
		final FluidType type;
		final int pressure;
		final int amount;
		final boolean exact;
		FluidTransferPlan(FluidType type, int pressure, int amount, boolean exact) {
			this.type = type;
			this.pressure = pressure;
			this.amount = amount;
			this.exact = exact;
		}
	}

	private TileEntity getRawHostTile() {
		if(worldObj == null) return null;
		ForgeDirection attach = getAttachDir();
		int hx = xCoord + attach.offsetX;
		int hy = yCoord + attach.offsetY;
		int hz = zCoord + attach.offsetZ;
		if(!worldObj.blockExists(hx, hy, hz)) return null;
		TileEntity te = worldObj.getTileEntity(hx, hy, hz);
		if(te == null) {
			net.minecraft.block.Block b = worldObj.getBlock(hx, hy, hz);
			if(b instanceof BlockDummyable) {
				int[] corePos = ((BlockDummyable) b).findCore(worldObj, hx, hy, hz);
				if(corePos != null && corePos.length >= 3 && worldObj.blockExists(corePos[0], corePos[1], corePos[2])) {
					te = worldObj.getTileEntity(corePos[0], corePos[1], corePos[2]);
				}
			}
		}
		if(te instanceof TileEntityFluidProbe) return null;
		return te;
	}

	private static TileEntity unwrapProxy(TileEntity te) {
		if(te instanceof TileEntityProxyCombo) {
			TileEntity core = ((TileEntityProxyCombo) te).getTile();
			if(core != null && !core.isInvalid()) return core;
		} else if(te instanceof TileEntityProxyBase) {
			TileEntity core = ((TileEntityProxyBase) te).getTE();
			if(core != null && !core.isInvalid()) return core;
		}
		return te;
	}

	private FluidNetMK2 getHostPipeNet(FluidType type) {
		if(worldObj == null || type == null || type == Fluids.NONE) return null;
		ForgeDirection attach = getAttachDir();
		int hx = xCoord + attach.offsetX;
		int hy = yCoord + attach.offsetY;
		int hz = zCoord + attach.offsetZ;
		FluidNode node = (FluidNode) UniNodespace.getNode(worldObj, hx, hy, hz, type.getNetworkProvider());
		return (node != null && !node.expired) ? node.net : null;
	}

	/** 安全校验管网端点：同时检查 isLoaded() 与 TileEntity.isInvalid()，防止区块刚卸载的边界 tick 误读陈旧端点。 */
	private static boolean isUsableFluidEndpoint(Object ep) {
		if(ep == null) return false;
		if(ep instanceof api.hbm.tile.ILoadedTile && !((api.hbm.tile.ILoadedTile) ep).isLoaded()) return false;
		if(ep instanceof TileEntity && ((TileEntity) ep).isInvalid()) return false;
		return true;
	}

	private boolean hostHasAnyFluid() {
		TileEntity raw = getRawHostTile();
		if(raw == null) return false;

		// 1. 贴在 HBM 流体管道上：检查该管道对应流体的 FluidNetMK2 是否有可用供给
		if(raw instanceof IFluidPipeSingle) {
			FluidType pt = ((IFluidPipeSingle) raw).getType();
			if(pt == null || pt == Fluids.NONE) return false;
			FluidNetMK2 net = getHostPipeNet(pt);
			if(net == null || net.providerEntries.isEmpty()) return false;
			int pMin = pressureMode >= 0 ? pressureMode : 0;
			int pMax = pressureMode >= 0 ? pressureMode : IFluidUserMK2.HIGHEST_VALID_PRESSURE;
			for(IFluidProviderMK2 prov : net.providerEntries) {
				if(!isUsableFluidEndpoint(prov)) continue;
				for(int p = pMin; p <= pMax; p++) {
					if(prov.getFluidAvailable(pt, p) > 0) return true;
				}
			}
			return false;
		}

		// 2. 贴在储罐/机器/多方块接口上
		TileEntity core = unwrapProxy(raw);
		if(core instanceof IFluidStandardSenderMK2) {
			FluidTank[] tanks = ((IFluidStandardSenderMK2) core).getSendingTanks();
			if(tanks != null) {
				for(FluidTank t : tanks) {
					if(t != null && t.getTankType() != Fluids.NONE && t.getFill() > 0) return true;
				}
			}
		}
		if(core instanceof IFluidUserMK2) {
			FluidTank[] tanks = ((IFluidUserMK2) core).getAllTanks();
			if(tanks != null) {
				for(FluidTank t : tanks) {
					if(t != null && t.getTankType() != Fluids.NONE && t.getFill() > 0) return true;
				}
			}
		}
		if(core instanceof IFluidProviderMK2) {
			IFluidProviderMK2 prov = (IFluidProviderMK2) core;
			int pMin = pressureMode >= 0 ? pressureMode : 0;
			int pMax = pressureMode >= 0 ? pressureMode : IFluidUserMK2.HIGHEST_VALID_PRESSURE;
			for(int i = 0; i < FILTER_SLOTS; i++) {
				FluidType ft = filterFluids[i];
				if(ft == null || ft == Fluids.NONE) continue;
				for(int p = pMin; p <= pMax; p++) {
					if(prov.getFluidAvailable(ft, p) > 0) return true;
				}
			}
		}
		return false;
	}

	private List<FluidCandidate> collectHostCandidates() {
		List<FluidCandidate> list = new ArrayList<FluidCandidate>();
		TileEntity raw = getRawHostTile();
		if(raw == null) return list;

		int pMin = pressureMode >= 0 ? pressureMode : 0;
		int pMax = pressureMode >= 0 ? pressureMode : IFluidUserMK2.HIGHEST_VALID_PRESSURE;

		if(raw instanceof IFluidPipeSingle) {
			FluidType pt = ((IFluidPipeSingle) raw).getType();
			if(pt != null && pt != Fluids.NONE) {
				for(int p = pMin; p <= pMax; p++) {
					list.add(new FluidCandidate(pt, p));
				}
			}
			return list;
		}

		TileEntity core = unwrapProxy(raw);
		if(core instanceof IFluidStandardSenderMK2) {
			FluidTank[] tanks = ((IFluidStandardSenderMK2) core).getSendingTanks();
			addTankCandidates(list, tanks, pMin, pMax);
		}
		if(list.isEmpty() && core instanceof IFluidUserMK2) {
			FluidTank[] tanks = ((IFluidUserMK2) core).getAllTanks();
			addTankCandidates(list, tanks, pMin, pMax);
		}
		if(list.isEmpty() && core instanceof IFluidProviderMK2) {
			for(int i = 0; i < FILTER_SLOTS; i++) {
				FluidType ft = filterFluids[i];
				if(ft == null || ft == Fluids.NONE) continue;
				for(int p = pMin; p <= pMax; p++) {
					addCandidateUnique(list, ft, p);
				}
			}
		}
		return list;
	}

	private static void addTankCandidates(List<FluidCandidate> list, FluidTank[] tanks, int pMin, int pMax) {
		if(tanks == null) return;
		for(FluidTank t : tanks) {
			if(t == null || t.getTankType() == Fluids.NONE || t.getFill() <= 0) continue;
			int p = t.getPressure();
			if(p >= pMin && p <= pMax) {
				addCandidateUnique(list, t.getTankType(), p);
			}
		}
	}

	private static void addCandidateUnique(List<FluidCandidate> list, FluidType type, int pressure) {
		for(int i = 0; i < list.size(); i++) {
			FluidCandidate c = list.get(i);
			if(c.type == type && c.pressure == pressure) return;
		}
		list.add(new FluidCandidate(type, pressure));
	}

	private long queryAvailableFromHost(FluidType type, int pressure) {
		TileEntity raw = getRawHostTile();
		if(raw == null) return 0L;

		if(raw instanceof IFluidPipeSingle) {
			if(((IFluidPipeSingle) raw).getType() != type) return 0L;
			FluidNetMK2 net = getHostPipeNet(type);
			if(net == null) return 0L;
			long total = 0L;
			for(IFluidProviderMK2 prov : net.providerEntries) {
				if(!isUsableFluidEndpoint(prov)) continue;
				long av = Math.min(prov.getFluidAvailable(type, pressure), prov.getProviderSpeed(type, pressure));
				if(av > 0) total += av;
			}
			return total;
		}

		TileEntity core = unwrapProxy(raw);
		if(core instanceof IFluidProviderMK2) {
			IFluidProviderMK2 prov = (IFluidProviderMK2) core;
			return Math.min(prov.getFluidAvailable(type, pressure), prov.getProviderSpeed(type, pressure));
		}
		return 0L;
	}

	private long extractFromHost(FluidType type, int pressure, long amount) {
		if(amount <= 0) return 0L;
		TileEntity raw = getRawHostTile();
		if(raw == null) return 0L;

		if(raw instanceof IFluidPipeSingle) {
			if(((IFluidPipeSingle) raw).getType() != type) return 0L;
			FluidNetMK2 net = getHostPipeNet(type);
			if(net == null) return 0L;
			long pulled = 0L;
			long rem = amount;
			for(IFluidProviderMK2 prov : net.providerEntries) {
				if(rem <= 0) break;
				if(!isUsableFluidEndpoint(prov)) continue;
				long av = Math.min(prov.getFluidAvailable(type, pressure), prov.getProviderSpeed(type, pressure));
				long take = Math.min(rem, av);
				if(take > 0) {
					prov.useUpFluid(type, pressure, take);
					pulled += take;
					rem -= take;
				}
			}
			return pulled;
		}

		TileEntity core = unwrapProxy(raw);
		if(core instanceof IFluidProviderMK2) {
			IFluidProviderMK2 prov = (IFluidProviderMK2) core;
			long av = Math.min(prov.getFluidAvailable(type, pressure), prov.getProviderSpeed(type, pressure));
			long take = Math.min(amount, av);
			if(take > 0) {
				prov.useUpFluid(type, pressure, take);
				return take;
			}
		}
		return 0L;
	}

	/**
	 * 计算接收端宿主当前最多能接收多少 mB：
	 * - 若接收端该流体槽设置了独立单槽数量 (>0)，则作为【库存上限】：宿主中同类流体达到该数量时直接拒收；
	 * - 同时受接收端全局单次上限 (maxTransferPerPulse) 与目标空余空间约束。
	 */
	public long computeAcceptRoom(FluidType type, int pressure, long requested) {
		return computeAcceptRoom(type, pressure, requested, null);
	}

	/**
	 * 计算接收端宿主当前最多能接收多少 mB：
	 * - 若接收端该流体槽设置了独立单槽数量 (>0)，则作为【库存上限】：宿主中同类流体达到该数量时直接拒收；
	 * - 若传入了高优先级发送端本 tick 的预留计划（{@code reservations}），仅对同流体+同压强的预留量扣减余量，
	 *   不同流体互不阻塞，且高优先级扣减后仍有剩余空间时允许低优先级继续并发补足。
	 */
	public long computeAcceptRoom(FluidType type, int pressure, long requested, List<FluidTransferPlan> reservations) {
		if(isForbiddenFluid(type) || requested <= 0) return 0L;
		if(!acceptsFilter(type, pressure)) return 0L;

		long reservedSame = 0L;
		if(reservations != null && !reservations.isEmpty()) {
			for(int i = 0; i < reservations.size(); i++) {
				FluidTransferPlan r = reservations.get(i);
				if(r != null && r.type == type && r.pressure == pressure && r.amount > 0) {
					reservedSame += r.amount;
				}
			}
		}

		long cap = Math.min(requested, Math.max(1, Math.min(HARD_MAX_TRANSFER, maxTransferPerPulse)));
		int stockCap = getSlotCustomCap(type);
		if(stockCap > 0) {
			long existing = countFluidInHost(type, pressure) + reservedSame;
			long remain = Math.max(0L, stockCap - existing);
			cap = Math.min(cap, remain);
			if(cap <= 0) return 0L;
		}

		TileEntity raw = getRawHostTile();
		if(raw == null) return 0L;

		long needWithReserved = cap + reservedSame;

		// 1. 贴在 HBM 管道上：汇总 FluidNetMK2 内全部接收端需求
		if(raw instanceof IFluidPipeSingle) {
			if(((IFluidPipeSingle) raw).getType() != type) return 0L;
			FluidNetMK2 net = getHostPipeNet(type);
			if(net == null) return 0L;
			long totalDemand = 0L;
			for(IFluidReceiverMK2 recv : net.receiverEntries) {
				if(!isUsableFluidEndpoint(recv)) continue;
				long d = Math.min(recv.getDemand(type, pressure), recv.getReceiverSpeed(type, pressure));
				if(d > 0) {
					totalDemand += d;
					if(totalDemand >= needWithReserved) break;
				}
			}
			long availAfterRes = Math.max(0L, totalDemand - reservedSame);
			return Math.min(cap, availAfterRes);
		}

		// 2. 贴在储罐/机器/多方块接口上
		IFluidReceiverMK2 recv = resolveReceiver(raw);
		if(recv != null) {
			long d = Math.min(recv.getDemand(type, pressure), recv.getReceiverSpeed(type, pressure));
			long availAfterRes = Math.max(0L, d - reservedSame);
			return Math.min(cap, availAfterRes);
		}
		return 0L;
	}

	/** 统计接收端宿主（或其相连管道网接收端）当前已持有的指定流体总量（用于接收端库存上限判定）。 */
	private long countFluidInHost(FluidType type, int pressure) {
		TileEntity raw = getRawHostTile();
		if(raw == null) return 0L;

		if(raw instanceof IFluidPipeSingle) {
			FluidNetMK2 net = getHostPipeNet(type);
			if(net == null) return 0L;
			long total = 0L;
			for(IFluidReceiverMK2 recv : net.receiverEntries) {
				if(!isUsableFluidEndpoint(recv)) continue;
				total += countFluidInUser(recv, type, pressure);
			}
			return total;
		}

		TileEntity core = unwrapProxy(raw);
		if(core instanceof IFluidUserMK2) {
			return countFluidInUser((IFluidUserMK2) core, type, pressure);
		}
		return 0L;
	}

	private static long countFluidInUser(IFluidUserMK2 user, FluidType type, int pressure) {
		long sum = 0L;
		FluidTank[] tanks = (user instanceof api.hbm.fluidmk2.IFluidStandardReceiverMK2)
				? ((api.hbm.fluidmk2.IFluidStandardReceiverMK2) user).getReceivingTanks()
				: user.getAllTanks();
		if(tanks != null) {
			for(FluidTank t : tanks) {
				if(t != null && t.getTankType() == type && t.getPressure() == pressure) {
					sum += t.getFill();
				}
			}
		}
		return sum;
	}

	/** 向接收端宿主注入流体，返回实际成功注入的 mB 数。 */
	public long insertIntoHost(FluidType type, int pressure, long amount) {
		if(type == null || type == Fluids.NONE || amount <= 0) return 0L;
		TileEntity raw = getRawHostTile();
		if(raw == null) return 0L;

		if(raw instanceof IFluidPipeSingle) {
			if(((IFluidPipeSingle) raw).getType() != type) return 0L;
			FluidNetMK2 net = getHostPipeNet(type);
			if(net == null) return 0L;
			long rem = amount;
			for(IFluidReceiverMK2 recv : net.receiverEntries) {
				if(rem <= 0) break;
				if(!isUsableFluidEndpoint(recv)) continue;
				long maxAccept = Math.min(rem, Math.min(recv.getDemand(type, pressure), recv.getReceiverSpeed(type, pressure)));
				if(maxAccept > 0) {
					long leftover = recv.transferFluid(type, pressure, maxAccept);
					long accepted = maxAccept - Math.max(0L, leftover);
					rem -= accepted;
				}
			}
			return amount - rem;
		}

		IFluidReceiverMK2 recv = resolveReceiver(raw);
		if(recv != null) {
			long leftover = recv.transferFluid(type, pressure, amount);
			return amount - Math.max(0L, leftover);
		}
		return 0L;
	}

	private static IFluidReceiverMK2 resolveReceiver(TileEntity raw) {
		if(raw instanceof IFluidReceiverMK2) return (IFluidReceiverMK2) raw;
		TileEntity core = unwrapProxy(raw);
		return (core instanceof IFluidReceiverMK2) ? (IFluidReceiverMK2) core : null;
	}

	// ==================== 过滤、压强与单次上限判定 ====================

	/** 禁止传输与搜索的流体：所有等离子体、示例流体（CUSTOM_DEMO）、烟雾、有毒烟雾、含铅烟雾。 */
	public static boolean isForbiddenFluid(FluidType ft) {
		if(ft == null || ft == Fluids.NONE) return true;
		if(ft.hasTrait(FT_Plasma.class)) return true;
		if(ft == Fluids.SMOKE || ft == Fluids.SMOKE_LEADED || ft == Fluids.SMOKE_POISON) return true;
		String name = ft.getName();
		if(name != null) {
			String upper = name.toUpperCase(java.util.Locale.ROOT);
			if(upper.startsWith("PLASMA_") || upper.equals("CUSTOM_DEMO")
					|| upper.equals("SMOKE") || upper.equals("SMOKE_LEADED") || upper.equals("SMOKE_POISON")) {
				return true;
			}
		}
		return false;
	}

	public boolean acceptsFilter(FluidType type, int pressure) {
		if(isForbiddenFluid(type)) return false;
		if(pressureMode >= 0 && pressure != pressureMode) return false;

		boolean hasAny = false;
		boolean matched = false;
		for(int i = 0; i < FILTER_SLOTS; i++) {
			FluidType f = filterFluids[i];
			if(f != null && f != Fluids.NONE) {
				hasAny = true;
				if(f == type) {
					matched = true;
					break;
				}
			}
		}
		if(!hasAny) return true;
		return whitelist ? matched : !matched;
	}

	/** 返回该流体在 9 格过滤槽中单独设定的数量（0 表示未单独设定）。 */
	public int getSlotCustomCap(FluidType type) {
		if(type != null && type != Fluids.NONE) {
			for(int i = 0; i < FILTER_SLOTS; i++) {
				if(filterFluids[i] == type && filterCaps[i] > 0) {
					return filterCaps[i];
				}
			}
		}
		return 0;
	}

	public int indexOfFluidFilter(FluidType type) {
		if(type == null || type == Fluids.NONE) return -1;
		for(int i = 0; i < FILTER_SLOTS; i++) {
			if(filterFluids[i] == type) return i;
		}
		return -1;
	}

	private FluidTransferPlan planTransferTo(TileEntityFluidProbe receiver) {
		return planTransferTo(receiver, null);
	}

	private FluidTransferPlan planTransferTo(TileEntityFluidProbe receiver, List<FluidTransferPlan> reservations) {
		List<FluidCandidate> candidates = collectHostCandidates();
		int defaultCap = Math.max(1, Math.min(HARD_MAX_TRANSFER, maxTransferPerPulse));
		for(int i = 0; i < candidates.size(); i++) {
			FluidCandidate c = candidates.get(i);
			if(!this.acceptsFilter(c.type, c.pressure) || !receiver.acceptsFilter(c.type, c.pressure)) continue;
			long avail = queryAvailableFromHost(c.type, c.pressure);
			if(avail <= 0) continue;

			// 发送端单槽限制 > 0：必须凑齐该数量且目标放得下才整批发送（不发零头）
			int batchReq = getSlotCustomCap(c.type);
			if(batchReq > 0) {
				if(avail < batchReq) continue;
				long room = receiver.computeAcceptRoom(c.type, c.pressure, batchReq, reservations);
				if(room < batchReq) continue;
				return new FluidTransferPlan(c.type, c.pressure, batchReq, true);
			} else {
				long want = Math.min(avail, defaultCap);
				long room = receiver.computeAcceptRoom(c.type, c.pressure, want, reservations);
				if(room <= 0) continue;
				return new FluidTransferPlan(c.type, c.pressure, (int) Math.min(Integer.MAX_VALUE, room), false);
			}
		}
		return null;
	}

	private void executeDirectTransfer(TileEntityFluidProbe receiver) {
		if(worldObj != null) {
			lastTransferTick = worldObj.getTotalWorldTime();
		}
		boolean movedAny = false;
		if(pendingFluid != null && pendingFluid != Fluids.NONE && pendingAmount > 0) {
			long avail = queryAvailableFromHost(pendingFluid, pendingPressure);
			long want = pendingExact
					? pendingAmount
					: Math.min(pendingAmount, Math.min(avail, Math.max(1, Math.min(HARD_MAX_TRANSFER, maxTransferPerPulse))));
			List<FluidTransferPlan> higherRes = receiver.collectHigherPriorityReservations(this);
			long room = receiver.computeAcceptRoom(pendingFluid, pendingPressure, want, higherRes);
			boolean ok = pendingExact ? (avail >= pendingAmount && room >= pendingAmount) : (room > 0 && avail > 0);
			if(ok) {
				long toMove = pendingExact ? pendingAmount : Math.min(avail, room);
				long pulled = extractFromHost(pendingFluid, pendingPressure, toMove);
				if(pulled > 0) {
					long inserted = receiver.insertIntoHost(pendingFluid, pendingPressure, pulled);
					movedAny = inserted > 0;
					if(movedAny && roundRobin && !targets.isEmpty() && activeTargetListIdx >= 0) {
						if(pollInterval == 1 && targets.size() > 1) {
							if(rrBurstTargetIdx != activeTargetListIdx || rrBurstTicksLeft <= 0) {
								rrBurstTargetIdx = activeTargetListIdx;
								rrBurstTicksLeft = 20;
							}
							rrBurstTicksLeft--;
							if(rrBurstTicksLeft <= 0) {
								rrIndex = (activeTargetListIdx + 1) % targets.size();
								rrBurstTargetIdx = -1;
							} else {
								rrIndex = activeTargetListIdx;
							}
						} else {
							rrIndex = (activeTargetListIdx + 1) % targets.size();
							rrBurstTargetIdx = -1;
							rrBurstTicksLeft = 0;
						}
					}
				}
			}
		}
		beamHoldTicks = movedAny ? Math.max(16, pollInterval + 10) : 0;
		clearActivePlan();
		pollTimer = (pollInterval == 1) ? 0 : pollInterval;
		if(!movedAny) {
			setState(STATE_IDLE);
		}
	}

	private void clearActivePlan() {
		pendingFluid = Fluids.NONE;
		pendingPressure = 0;
		pendingAmount = 0;
		pendingExact = false;
		activeTargetListIdx = -1;
	}

	// ==================== 路由、角度与距离 ====================

	private byte getRouteFailureState(TileEntityFluidProbe receiver) {
		return getDistanceTo(receiver) <= Math.min(getMaxRange(), DeliveryRelayNetwork.HOP_RANGE)
				? STATE_BLIND_SPOT : STATE_OUT_OF_RANGE;
	}

	private DeliveryRelayNetwork.RouteResult getCachedRoute(TileEntityFluidProbe receiver) {
		int ver = DeliveryRelayNetwork.getVersion(worldObj);
		ForgeDirection facing = getFacing();
		if(ver != cachedNetVersion || facing != cachedRouteFacing) {
			routeCache.clear();
			cachedNetVersion = ver;
			cachedRouteFacing = facing;
		}
		String key = receiver.xCoord + "," + receiver.yCoord + "," + receiver.zCoord + "," + receiver.getFacing().ordinal();
		if(routeCache.containsKey(key)) return routeCache.get(key);
		DeliveryRelayNetwork.RouteResult res = DeliveryRelayNetwork.findFluidRoute(this, receiver);
		routeCache.put(key, res);
		return res;
	}

	private void notifyReceiverHop(TileEntityFluidProbe receiver, List<int[]> relays, int hold) {
		if(relays != null && !relays.isEmpty()) {
			int[] last = relays.get(relays.size() - 1);
			receiver.notifyActiveSender(last[0], last[1], last[2], hold);
		} else {
			receiver.notifyActiveSender(xCoord, yCoord, zCoord, hold);
		}
	}

	public void notifyActiveSender(int sx, int sy, int sz, int timeout) {
		if(worldObj == null || worldObj.isRemote) return;
		long now = worldObj.getTotalWorldTime();
		long expire = now + Math.max(40, timeout);
		boolean found = false;
		Iterator<ActiveSenderEntry> it = recentSenders.iterator();
		while(it.hasNext()) {
			ActiveSenderEntry e = it.next();
			if(e.x == sx && e.y == sy && e.z == sz) {
				e.expireTick = expire;
				found = true;
			} else if(e.expireTick < now) {
				it.remove();
			}
		}
		if(!found) recentSenders.add(new ActiveSenderEntry(sx, sy, sz, expire));
		updateReceiverAimMode();
	}

	private static boolean isSameRelayList(List<int[]> a, List<int[]> b) {
		if(a.size() != b.size()) return false;
		for(int i = 0; i < a.size(); i++) {
			int[] pa = a.get(i), pb = b.get(i);
			if(pa[0] != pb[0] || pa[1] != pb[1] || pa[2] != pb[2]) return false;
		}
		return true;
	}

	private TileEntityFluidProbe getLoadedReceiver(int rx, int ry, int rz) {
		if(!worldObj.blockExists(rx, ry, rz)) return null;
		TileEntity te = worldObj.getTileEntity(rx, ry, rz);
		if(!(te instanceof TileEntityFluidProbe)) return null;
		TileEntityFluidProbe p = (TileEntityFluidProbe) te;
		return p.isReceiver ? p : null;
	}

	public double getDistanceTo(TileEntityFluidProbe other) {
		double dx = other.xCoord - this.xCoord;
		double dy = other.yCoord - this.yCoord;
		double dz = other.zCoord - this.zCoord;
		return Math.sqrt(dx * dx + dy * dy + dz * dz);
	}

	public boolean isInFieldOfView(TileEntityFluidProbe other) {
		return isPointInFieldOfView(other.getLensWorldPos());
	}

	public boolean isPointInFieldOfView(Vec3 targetPos) {
		Vec3 a = this.getLensWorldPos();
		Vec3 dir = Vec3.createVectorHelper(targetPos.xCoord - a.xCoord, targetPos.yCoord - a.yCoord, targetPos.zCoord - a.zCoord).normalize();
		ForgeDirection f = getFacing();
		double dot = dir.xCoord * f.offsetX + dir.yCoord * f.offsetY + dir.zCoord * f.offsetZ;
		return dot >= -0.20D;
	}

	// ==================== 客户端云台平滑追踪 ====================

	private void updateClientGimbal() {
		prevYaw = yaw;
		prevPitch = pitch;

		if(lockHoldTicks > 0 && state != STATE_ALIGNING && state != STATE_FIRING) lockHoldTicks--;
		if(beamHoldTicks > 0 && state != STATE_FIRING) beamHoldTicks--;

		float targetYaw = 0F;
		float targetPitch = 0F;
		boolean hasAim = false;
		double tx = 0, ty = 0, tz = 0;

		if(!isReceiver && hasActiveTarget && (state == STATE_ALIGNING || state == STATE_FIRING || lockHoldTicks > 0)) {
			hasAim = true;
			if(!activeRouteRelays.isEmpty()) {
				int[] first = activeRouteRelays.get(0);
				TileEntity te = worldObj.blockExists(first[0], first[1], first[2])
						? worldObj.getTileEntity(first[0], first[1], first[2]) : null;
				if(te instanceof TileEntityDeliveryRelay) {
					Vec3 p = ((TileEntityDeliveryRelay) te).getCoreWorldPos();
					tx = p.xCoord; ty = p.yCoord; tz = p.zCoord;
				} else {
					tx = first[0] + 0.5D; ty = first[1] + 0.5D; tz = first[2] + 0.5D;
				}
			} else {
				TileEntity te = worldObj.blockExists(activeTargetX, activeTargetY, activeTargetZ)
						? worldObj.getTileEntity(activeTargetX, activeTargetY, activeTargetZ) : null;
				if(te instanceof TileEntityFluidProbe) {
					Vec3 p = ((TileEntityFluidProbe) te).getBeamEndpointWorldPos();
					tx = p.xCoord; ty = p.yCoord; tz = p.zCoord;
				} else {
					tx = activeTargetX + 0.5D; ty = activeTargetY + 0.5D; tz = activeTargetZ + 0.5D;
				}
			}
		} else if(isReceiver && hasActiveSender) {
			hasAim = true;
			TileEntity te = worldObj.blockExists(activeSenderX, activeSenderY, activeSenderZ)
					? worldObj.getTileEntity(activeSenderX, activeSenderY, activeSenderZ) : null;
			if(te instanceof TileEntityDeliveryRelay) {
				Vec3 p = ((TileEntityDeliveryRelay) te).getCoreWorldPos();
				tx = p.xCoord; ty = p.yCoord; tz = p.zCoord;
			} else if(te instanceof TileEntityFluidProbe) {
				Vec3 p = ((TileEntityFluidProbe) te).getLensWorldPos();
				tx = p.xCoord; ty = p.yCoord; tz = p.zCoord;
			} else {
				tx = activeSenderX + 0.5D; ty = activeSenderY + 0.5D; tz = activeSenderZ + 0.5D;
			}
		}

		if(hasAim) {
			Vec3 src = getLensWorldPos();
			double wx = tx - src.xCoord;
			double wy = ty - src.yCoord;
			double wz = tz - src.zCoord;
			double len = Math.sqrt(wx * wx + wy * wy + wz * wz);
			if(len > 1e-4) {
				wx /= len; wy /= len; wz /= len;
				double[] local = TileEntityAtomicProbe.worldDirToLocal(wx, wy, wz, getFacing());
				double lx = local[0], ly = local[1], lz = local[2];
				targetYaw = (float) Math.toDegrees(Math.atan2(lx, lz));
				double horiz = Math.sqrt(lx * lx + lz * lz);
				targetPitch = (float) Math.toDegrees(Math.atan2(horiz, Math.max(-0.2D, ly)));
				if(targetPitch > 95F) targetPitch = 95F;
			}
		}

		float dy = wrapDegrees(targetYaw - yaw);
		float dp = targetPitch - pitch;
		float maxStep = (state == STATE_ALIGNING || state == STATE_FIRING || hasAim) ? 32F : 18F;
		yaw = wrapDegrees(yaw + clamp(dy, -maxStep, maxStep));
		pitch += clamp(dp, -maxStep, maxStep);
		clientAligned = hasAim
				&& Math.abs(wrapDegrees(targetYaw - yaw)) <= 4.0F
				&& Math.abs(targetPitch - pitch) <= 4.0F;
	}

	private static float wrapDegrees(float deg) {
		deg %= 360F;
		if(deg >= 180F) deg -= 360F;
		if(deg < -180F) deg += 360F;
		return deg;
	}

	private static float clamp(float v, float min, float max) {
		return Math.max(min, Math.min(max, v));
	}

	// ==================== 多目标绑定与优先级 ====================

	public long getProbeUid() {
		if(probeUid == 0L) {
			long v = java.util.UUID.randomUUID().getMostSignificantBits() ^ System.nanoTime();
			probeUid = (v == 0L) ? 1L : v;
			markDirty();
		}
		return probeUid;
	}

	private boolean pruneStaleTargets() {
		if(worldObj == null || targets.isEmpty()) return false;
		boolean removedAny = false;
		for(int i = targets.size() - 1; i >= 0; i--) {
			int[] p = targets.get(i);
			if(!worldObj.blockExists(p[0], p[1], p[2])) continue;
			TileEntity te = worldObj.getTileEntity(p[0], p[1], p[2]);
			long expectedUid = i < targetUids.size() ? targetUids.get(i) : 0L;
			boolean stale = !(te instanceof TileEntityFluidProbe)
					|| (expectedUid != 0L && ((TileEntityFluidProbe) te).getProbeUid() != expectedUid);
			if(stale) {
				targets.remove(i);
				if(i < targetUids.size()) targetUids.remove(i);
				if(hasActiveTarget && activeTargetX == p[0] && activeTargetY == p[1] && activeTargetZ == p[2]) {
					hasActiveTarget = false;
					lockHoldTicks = 0;
					clearActivePlan();
				}
				removedAny = true;
			}
		}
		if(removedAny) {
			if(targets.isEmpty() && !isReceiver) setState(STATE_UNBOUND);
			markDirty();
			syncState();
		}
		return removedAny;
	}

	@SuppressWarnings("unchecked")
	public static void unlinkBrokenProbe(net.minecraft.world.World world, int x, int y, int z) {
		if(world == null || world.isRemote) return;
		List<TileEntity> loaded = new ArrayList<TileEntity>(world.loadedTileEntityList);
		for(TileEntity te : loaded) {
			if(te instanceof TileEntityFluidProbe) {
				TileEntityFluidProbe sender = (TileEntityFluidProbe) te;
				if(sender.isBoundTo(x, y, z)) {
					sender.removeTarget(x, y, z);
				}
			}
		}
	}

	public int getTargetIndex(int tx, int ty, int tz) {
		for(int i = 0; i < targets.size(); i++) {
			int[] p = targets.get(i);
			if(p[0] == tx && p[1] == ty && p[2] == tz) return i;
		}
		return -1;
	}

	public int getPreferredSenderIndex(int sx, int sy, int sz) {
		for(int i = 0; i < preferredSenders.size(); i++) {
			int[] p = preferredSenders.get(i);
			if(p[0] == sx && p[1] == sy && p[2] == sz) return i;
		}
		return -1;
	}

	public void ensurePreferredSender(int sx, int sy, int sz) {
		if(getPreferredSenderIndex(sx, sy, sz) >= 0) return;
		preferredSenders.add(new int[] { sx, sy, sz });
		markDirty();
		syncState();
	}

	public void removePreferredSender(int sx, int sy, int sz) {
		int idx = getPreferredSenderIndex(sx, sy, sz);
		if(idx >= 0) {
			preferredSenders.remove(idx);
			markDirty();
			syncState();
		}
	}

	public boolean moveTarget(int tx, int ty, int tz, int delta) {
		int idx = getTargetIndex(tx, ty, tz);
		if(idx < 0) return false;
		int dst = idx + delta;
		if(dst < 0 || dst >= targets.size()) return false;
		int[] tmpPos = targets.get(idx);
		targets.set(idx, targets.get(dst));
		targets.set(dst, tmpPos);
		while(targetUids.size() < targets.size()) targetUids.add(0L);
		long tmpUid = targetUids.get(idx);
		targetUids.set(idx, targetUids.get(dst));
		targetUids.set(dst, tmpUid);
		markDirty();
		syncState();
		return true;
	}

	public boolean movePreferredSender(int sx, int sy, int sz, int delta) {
		ensurePreferredSender(sx, sy, sz);
		int idx = getPreferredSenderIndex(sx, sy, sz);
		if(idx < 0) return false;
		int dst = idx + delta;
		if(dst < 0 || dst >= preferredSenders.size()) return false;
		int[] tmp = preferredSenders.get(idx);
		preferredSenders.set(idx, preferredSenders.get(dst));
		preferredSenders.set(dst, tmp);
		markDirty();
		syncState();
		return true;
	}

	/**
	 * 接收端优先级预留收集：仅收集排在 {@code sender} 之前、且本 tick 确实会发往本接收端（或正在转向瞄准本接收端）的高优先级发送计划。
	 * - 高优先级正在轮询冷却或本 tick 已发完时，不再预留、不阻挡低优先级；
	 * - 仅在同类流体争抢剩余空间/库存上限时按优先级先留给上位，不同流体或有充足余量时允许所有发送端并发传输。
	 */
	public List<FluidTransferPlan> collectHigherPriorityReservations(TileEntityFluidProbe sender) {
		if(!isReceiver || sender == null || worldObj == null || checkingPriority) return null;
		int myIdx = getPreferredSenderIndex(sender.xCoord, sender.yCoord, sender.zCoord);
		if(myIdx < 0) {
			ensurePreferredSender(sender.xCoord, sender.yCoord, sender.zCoord);
			myIdx = getPreferredSenderIndex(sender.xCoord, sender.yCoord, sender.zCoord);
		}
		if(myIdx <= 0) return null;

		List<FluidTransferPlan> res = null;
		long now = worldObj.getTotalWorldTime();
		checkingPriority = true;
		try {
			for(int i = 0; i < myIdx; i++) {
				int[] sp = preferredSenders.get(i);
				if(!worldObj.blockExists(sp[0], sp[1], sp[2])) continue;
				TileEntity te = worldObj.getTileEntity(sp[0], sp[1], sp[2]);
				if(!(te instanceof TileEntityFluidProbe)) continue;
				TileEntityFluidProbe higher = (TileEntityFluidProbe) te;
				if(higher == sender || higher.isReceiver) continue;
				if(!higher.isBoundTo(xCoord, yCoord, zCoord)) continue;
				FluidTransferPlan hp = higher.planReservationFor(this, now, res);
				if(hp != null) {
					if(res == null) res = new ArrayList<FluidTransferPlan>(2);
					res.add(hp);
				}
			}
		} finally {
			checkingPriority = false;
		}
		return res;
	}

	/** 预测本发送端在本 tick 是否会发往指定接收端；若会，返回其预计占用的流体计划，否则返回 null。 */
	private FluidTransferPlan planReservationFor(TileEntityFluidProbe targetReceiver, long now, List<FluidTransferPlan> priorRes) {
		// 正在 5t 转向瞄准阶段：仅当瞄准的就是 targetReceiver 时才预留其已锁定的计划
		if(alignTicks > 0) {
			if(state == STATE_ALIGNING && hasActiveTarget
					&& activeTargetX == targetReceiver.xCoord
					&& activeTargetY == targetReceiver.yCoord
					&& activeTargetZ == targetReceiver.zCoord
					&& pendingFluid != null && pendingFluid != Fluids.NONE && pendingAmount > 0) {
				return new FluidTransferPlan(pendingFluid, pendingPressure, pendingAmount, pendingExact);
			}
			return null;
		}
		// 处于轮询冷却中，或本 tick 已经发过一次：不抢占本 tick 空间
		if((pollInterval > 1 && pollTimer > 0) || lastTransferTick == now) return null;
		if(!hostHasAnyFluid()) return null;

		int count = targets.size();
		if(count <= 0) return null;
		int startIdx = roundRobin ? (rrIndex < count ? rrIndex : 0) : 0;
		for(int step = 0; step < count; step++) {
			int idx = (startIdx + step) % count;
			int[] pos = targets.get(idx);
			if(pos[0] == targetReceiver.xCoord && pos[1] == targetReceiver.yCoord && pos[2] == targetReceiver.zCoord) {
				if(getCachedRoute(targetReceiver) == null) return null;
				return planTransferTo(targetReceiver, priorRes);
			}
			TileEntityFluidProbe other = getLoadedReceiver(pos[0], pos[1], pos[2]);
			if(other == null) continue;
			if(getCachedRoute(other) == null) continue;
			if(planTransferTo(other, null) != null) {
				// 本 tick 会优先发往排在更前面的其他接收端，不会占用 targetReceiver
				return null;
			}
		}
		return null;
	}

	public boolean isBoundTo(int tx, int ty, int tz) {
		return getTargetIndex(tx, ty, tz) >= 0;
	}

	public boolean addTarget(int tx, int ty, int tz) {
		if(isBoundTo(tx, ty, tz) || targets.size() >= MAX_TARGETS) return false;
		this.isReceiver = false;
		long uid = 0L;
		if(worldObj != null && worldObj.blockExists(tx, ty, tz)) {
			TileEntity te = worldObj.getTileEntity(tx, ty, tz);
			if(te instanceof TileEntityFluidProbe) {
				TileEntityFluidProbe recv = (TileEntityFluidProbe) te;
				uid = recv.getProbeUid();
				recv.ensurePreferredSender(xCoord, yCoord, zCoord);
			}
		}
		targets.add(new int[] { tx, ty, tz });
		targetUids.add(uid);
		this.pollTimer = 0;
		this.backoffTicks = 0;
		setState(STATE_IDLE);
		markDirty();
		syncState();
		return true;
	}

	public boolean removeTarget(int tx, int ty, int tz) {
		for(int i = 0; i < targets.size(); i++) {
			int[] p = targets.get(i);
			if(p[0] == tx && p[1] == ty && p[2] == tz) {
				targets.remove(i);
				if(i < targetUids.size()) targetUids.remove(i);
				if(worldObj != null && worldObj.blockExists(tx, ty, tz)) {
					TileEntity te = worldObj.getTileEntity(tx, ty, tz);
					if(te instanceof TileEntityFluidProbe) {
						((TileEntityFluidProbe) te).removePreferredSender(xCoord, yCoord, zCoord);
					}
				}
				if(hasActiveTarget && activeTargetX == tx && activeTargetY == ty && activeTargetZ == tz) {
					hasActiveTarget = false;
					lockHoldTicks = 0;
					clearActivePlan();
				}
				if(targets.isEmpty() && !isReceiver) setState(STATE_UNBOUND);
				markDirty();
				syncState();
				return true;
			}
		}
		return false;
	}

	public void clearTargets() {
		if(worldObj != null) {
			for(int[] p : targets) {
				if(worldObj.blockExists(p[0], p[1], p[2])) {
					TileEntity te = worldObj.getTileEntity(p[0], p[1], p[2]);
					if(te instanceof TileEntityFluidProbe) {
						((TileEntityFluidProbe) te).removePreferredSender(xCoord, yCoord, zCoord);
					}
				}
			}
		}
		targets.clear();
		targetUids.clear();
		hasActiveTarget = false;
		lockHoldTicks = 0;
		rrIndex = 0;
		rrBurstTargetIdx = -1;
		rrBurstTicksLeft = 0;
		clearActivePlan();
		if(!isReceiver) setState(STATE_UNBOUND);
		markDirty();
		syncState();
	}

	private void setState(byte newState) {
		if(this.state != newState) {
			this.state = newState;
			syncState();
		}
	}

	public void syncState() {
		if(worldObj != null && !worldObj.isRemote) {
			worldObj.markBlockForUpdate(xCoord, yCoord, zCoord);
		}
	}

	// ==================== 流体识别码槽位 (IInventory) ====================

	/** 当识别码槽位放入有效流体识别码时，自动切换当前选中槽位（或空槽）为对应流体。 */
	public void applyIdentifierToSelectedSlot() {
		if(identifierStack == null || !(identifierStack.getItem() instanceof IItemFluidIdentifier)) return;
		FluidType ft = ((IItemFluidIdentifier) identifierStack.getItem()).getType(worldObj, xCoord, yCoord, zCoord, identifierStack);
		if(isForbiddenFluid(ft)) return;
		int idx = Math.max(0, Math.min(FILTER_SLOTS - 1, selectedFilterSlot));
		int existing = indexOfFluidFilter(ft);
		if(existing >= 0) {
			selectedFilterSlot = existing;
		} else {
			filterFluids[idx] = ft;
			filtersAutoPopulated = false;
		}
		markDirty();
		syncState();
	}

	@Override public int getSizeInventory() { return 1; }
	@Override public ItemStack getStackInSlot(int slot) { return slot == 0 ? identifierStack : null; }
	@Override
	public ItemStack decrStackSize(int slot, int count) {
		if(slot != 0 || identifierStack == null) return null;
		ItemStack ret;
		if(identifierStack.stackSize <= count) {
			ret = identifierStack;
			identifierStack = null;
		} else {
			ret = identifierStack.splitStack(count);
			if(identifierStack.stackSize == 0) identifierStack = null;
		}
		markDirty();
		syncState();
		return ret;
	}
	@Override
	public ItemStack getStackInSlotOnClosing(int slot) {
		if(slot != 0) return null;
		ItemStack s = identifierStack;
		identifierStack = null;
		return s;
	}
	@Override
	public void setInventorySlotContents(int slot, ItemStack stack) {
		if(slot != 0) return;
		this.identifierStack = stack;
		if(stack != null && stack.stackSize > getInventoryStackLimit()) {
			stack.stackSize = getInventoryStackLimit();
		}
		if(worldObj != null && !worldObj.isRemote && stack != null && stack.getItem() instanceof IItemFluidIdentifier) {
			applyIdentifierToSelectedSlot();
		} else {
			markDirty();
			syncState();
		}
	}
	@Override public String getInventoryName() { return "container.fluid_probe"; }
	@Override public boolean hasCustomInventoryName() { return false; }
	@Override public int getInventoryStackLimit() { return 1; }
	@Override public boolean isUseableByPlayer(EntityPlayer player) { return hasPermission(player); }
	@Override public void openInventory() { }
	@Override public void closeInventory() { }
	@Override
	public boolean isItemValidForSlot(int slot, ItemStack stack) {
		return slot == 0 && stack != null && stack.getItem() instanceof IItemFluidIdentifier;
	}

	// ==================== GUI 控制包 ====================

	@Override
	public boolean hasPermission(EntityPlayer player) {
		return player.getDistanceSq(xCoord + 0.5D, yCoord + 0.5D, zCoord + 0.5D) <= 64.0D;
	}

	@Override
	public void receiveControl(EntityPlayer player, NBTTagCompound data) {
		if(data.hasKey("setName")) {
			String s = data.getString("setName");
			if(s.length() > 24) s = s.substring(0, 24);
			this.probeName = s.trim();
		}
		if(data.hasKey("toggleMode")) {
			this.isReceiver = !this.isReceiver;
			this.hasActiveSender = false;
			this.hasActiveTarget = false;
			this.lockHoldTicks = 0;
			clearActivePlan();
			this.state = isReceiver ? STATE_IDLE : (targets.isEmpty() ? STATE_UNBOUND : STATE_IDLE);
			autoPopulateFiltersFromHost(true);
		}
		if(data.hasKey("toggleWhitelist")) {
			this.whitelist = !this.whitelist;
		}
		if(data.hasKey("cyclePressure")) {
			// -1 (自动) -> 0 -> 1 -> 2 -> 3 -> 4 -> 5 -> -1
			this.pressureMode = (this.pressureMode >= IFluidUserMK2.HIGHEST_VALID_PRESSURE) ? -1 : (this.pressureMode + 1);
		}
		if(data.hasKey("toggleRoundRobin")) {
			this.roundRobin = !this.roundRobin;
		}
		if(data.hasKey("cyclePoll")) {
			int next = POLL_PRESETS[0];
			for(int i = 0; i < POLL_PRESETS.length; i++) {
				if(POLL_PRESETS[i] == pollInterval) {
					next = POLL_PRESETS[(i + 1) % POLL_PRESETS.length];
					break;
				}
			}
			this.pollInterval = next;
			this.pollTimer = Math.min(this.pollTimer, this.pollInterval);
		}
		if(data.hasKey("setMaxTransfer")) {
			this.maxTransferPerPulse = Math.max(1, Math.min(HARD_MAX_TRANSFER, data.getInteger("setMaxTransfer")));
		}
		if(data.hasKey("selectSlot")) {
			this.selectedFilterSlot = Math.max(0, Math.min(FILTER_SLOTS - 1, data.getInteger("selectSlot")));
		}
		if(data.hasKey("setSlotFluid")) {
			int idx = data.getInteger("setSlotFluid");
			if(idx >= 0 && idx < FILTER_SLOTS) {
				FluidType ft = Fluids.fromID(data.getInteger("fluidId"));
				filterFluids[idx] = isForbiddenFluid(ft) ? Fluids.NONE : ft;
				if(filterFluids[idx] == Fluids.NONE) filterCaps[idx] = 0;
				filtersAutoPopulated = false;
			}
		}
		if(data.hasKey("toggleSearchFluid")) {
			FluidType ft = Fluids.fromID(data.getInteger("toggleSearchFluid"));
			if(!isForbiddenFluid(ft)) {
				int existing = indexOfFluidFilter(ft);
				if(existing >= 0) {
					filterFluids[existing] = Fluids.NONE;
					filterCaps[existing] = 0;
					filtersAutoPopulated = false;
				} else {
					int target = -1;
					if(filterFluids[selectedFilterSlot] == Fluids.NONE) {
						target = selectedFilterSlot;
					} else {
						for(int i = 0; i < FILTER_SLOTS; i++) {
							if(filterFluids[i] == Fluids.NONE) { target = i; break; }
						}
					}
					if(target >= 0) {
						filterFluids[target] = ft;
						selectedFilterSlot = target;
						filtersAutoPopulated = false;
					}
				}
			}
		}
		if(data.hasKey("setSlotCap")) {
			int idx = data.getInteger("setSlotCap");
			if(idx >= 0 && idx < FILTER_SLOTS) {
				filterCaps[idx] = Math.max(0, Math.min(HARD_MAX_TRANSFER, data.getInteger("capVal")));
				filtersAutoPopulated = false;
			}
		}
		if(data.hasKey("clearAllFilters")) {
			Arrays.fill(filterFluids, Fluids.NONE);
			Arrays.fill(filterCaps, 0);
			filtersAutoPopulated = false;
		}
		if(data.hasKey("applyIdentifier")) {
			applyIdentifierToSelectedSlot();
		}
		if(data.hasKey("unbind")) {
			clearTargets();
			return;
		}
		if(data.hasKey("toggleLinkX")) {
			int lx = data.getInteger("toggleLinkX");
			int ly = data.getInteger("toggleLinkY");
			int lz = data.getInteger("toggleLinkZ");
			if(!this.isReceiver && this.isBoundTo(lx, ly, lz)) {
				this.removeTarget(lx, ly, lz);
			} else if(worldObj.blockExists(lx, ly, lz)) {
				TileEntity otherTe = worldObj.getTileEntity(lx, ly, lz);
				if(otherTe instanceof TileEntityFluidProbe && otherTe != this) {
					TileEntityFluidProbe other = (TileEntityFluidProbe) otherTe;
					if(!this.isReceiver && other.isReceiver) {
						this.addTarget(lx, ly, lz);
					} else if(this.isReceiver && !other.isReceiver) {
						if(other.isBoundTo(xCoord, yCoord, zCoord)) other.removeTarget(xCoord, yCoord, zCoord);
						else other.addTarget(xCoord, yCoord, zCoord);
					}
				}
			}
		}
		if(data.hasKey("moveLinkX")) {
			int mx = data.getInteger("moveLinkX");
			int my = data.getInteger("moveLinkY");
			int mz = data.getInteger("moveLinkZ");
			int dir = data.getInteger("moveDir");
			if(dir != 0) {
				if(!this.isReceiver) this.moveTarget(mx, my, mz, dir < 0 ? -1 : 1);
				else this.movePreferredSender(mx, my, mz, dir < 0 ? -1 : 1);
			}
		}
		markDirty();
		syncState();
	}

	// ==================== 渲染包围盒 & NBT ====================

	@Override
	public AxisAlignedBB getRenderBoundingBox() {
		if(!isReceiver && hasActiveTarget && (state == STATE_FIRING || beamHoldTicks > 0)) {
			int minX = Math.min(xCoord, activeTargetX);
			int minY = Math.min(yCoord, activeTargetY);
			int minZ = Math.min(zCoord, activeTargetZ);
			int maxX = Math.max(xCoord, activeTargetX);
			int maxY = Math.max(yCoord, activeTargetY);
			int maxZ = Math.max(zCoord, activeTargetZ);
			for(int[] r : activeRouteRelays) {
				if(r[0] < minX) minX = r[0];
				if(r[1] < minY) minY = r[1];
				if(r[2] < minZ) minZ = r[2];
				if(r[0] > maxX) maxX = r[0];
				if(r[1] > maxY) maxY = r[1];
				if(r[2] > maxZ) maxZ = r[2];
			}
			return AxisAlignedBB.getBoundingBox(minX - 1, minY - 1, minZ - 1, maxX + 2, maxY + 2, maxZ + 2);
		}
		return AxisAlignedBB.getBoundingBox(xCoord, yCoord, zCoord, xCoord + 1, yCoord + 1, zCoord + 1);
	}

	@Override
	public boolean shouldRenderInPass(int pass) {
		return pass == 0 || pass == 1;
	}

	@Override
	public void writeToNBT(NBTTagCompound nbt) {
		super.writeToNBT(nbt);
		nbt.setLong("probeUid", getProbeUid());
		nbt.setString("probeName", probeName == null ? "" : probeName);
		nbt.setBoolean("isReceiver", isReceiver);
		nbt.setInteger("pollInterval", pollInterval);
		nbt.setInteger("maxTransfer", maxTransferPerPulse);
		nbt.setInteger("pressureMode", pressureMode);
		nbt.setBoolean("whitelist", whitelist);
		nbt.setBoolean("roundRobin", roundRobin);
		nbt.setBoolean("filtersAutoPopulated", filtersAutoPopulated);
		nbt.setInteger("selectedSlot", selectedFilterSlot);
		nbt.setByte("state", state);
		nbt.setInteger("lockHoldTicks", lockHoldTicks);
		nbt.setInteger("beamHoldTicks", beamHoldTicks);
		nbt.setBoolean("hasActiveTarget", hasActiveTarget);
		nbt.setInteger("activeTargetX", activeTargetX);
		nbt.setInteger("activeTargetY", activeTargetY);
		nbt.setInteger("activeTargetZ", activeTargetZ);
		nbt.setBoolean("hasActiveSender", hasActiveSender);
		nbt.setBoolean("omniReceiveMode", omniReceiveMode);
		nbt.setInteger("activeSenderX", activeSenderX);
		nbt.setInteger("activeSenderY", activeSenderY);
		nbt.setInteger("activeSenderZ", activeSenderZ);

		int[] fIds = new int[FILTER_SLOTS];
		for(int i = 0; i < FILTER_SLOTS; i++) {
			fIds[i] = (filterFluids[i] != null) ? filterFluids[i].getID() : Fluids.NONE.getID();
		}
		nbt.setIntArray("filterFluidIds", fIds);
		nbt.setIntArray("filterCaps", filterCaps);

		if(identifierStack != null) {
			NBTTagCompound idTag = new NBTTagCompound();
			identifierStack.writeToNBT(idTag);
			nbt.setTag("identifierStack", idTag);
		}

		NBTTagList tList = new NBTTagList();
		for(int i = 0; i < targets.size(); i++) {
			int[] p = targets.get(i);
			NBTTagCompound tc = new NBTTagCompound();
			tc.setInteger("x", p[0]);
			tc.setInteger("y", p[1]);
			tc.setInteger("z", p[2]);
			tc.setLong("uid", i < targetUids.size() ? targetUids.get(i) : 0L);
			tList.appendTag(tc);
		}
		nbt.setTag("targets", tList);

		NBTTagList prefList = new NBTTagList();
		for(int[] p : preferredSenders) {
			NBTTagCompound pc = new NBTTagCompound();
			pc.setInteger("x", p[0]);
			pc.setInteger("y", p[1]);
			pc.setInteger("z", p[2]);
			prefList.appendTag(pc);
		}
		nbt.setTag("preferredSenders", prefList);

		NBTTagList rList = new NBTTagList();
		for(int[] r : activeRouteRelays) {
			NBTTagCompound rc = new NBTTagCompound();
			rc.setInteger("x", r[0]);
			rc.setInteger("y", r[1]);
			rc.setInteger("z", r[2]);
			rList.appendTag(rc);
		}
		nbt.setTag("activeRouteRelays", rList);
	}

	@Override
	public void readFromNBT(NBTTagCompound nbt) {
		super.readFromNBT(nbt);
		probeUid = nbt.getLong("probeUid");
		probeName = nbt.getString("probeName");
		isReceiver = nbt.getBoolean("isReceiver");
		pollInterval = nbt.hasKey("pollInterval") ? Math.max(1, nbt.getInteger("pollInterval")) : 20;
		maxTransferPerPulse = nbt.hasKey("maxTransfer")
				? Math.max(1, Math.min(HARD_MAX_TRANSFER, nbt.getInteger("maxTransfer"))) : DEFAULT_MAX_TRANSFER;
		pressureMode = nbt.hasKey("pressureMode") ? nbt.getInteger("pressureMode") : -1;
		whitelist = !nbt.hasKey("whitelist") || nbt.getBoolean("whitelist");
		roundRobin = nbt.getBoolean("roundRobin");
		filtersAutoPopulated = nbt.getBoolean("filtersAutoPopulated");
		selectedFilterSlot = Math.max(0, Math.min(FILTER_SLOTS - 1, nbt.getInteger("selectedSlot")));
		state = nbt.getByte("state");
		lockHoldTicks = nbt.getInteger("lockHoldTicks");
		beamHoldTicks = nbt.getInteger("beamHoldTicks");
		hasActiveTarget = nbt.getBoolean("hasActiveTarget");
		activeTargetX = nbt.getInteger("activeTargetX");
		activeTargetY = nbt.getInteger("activeTargetY");
		activeTargetZ = nbt.getInteger("activeTargetZ");
		hasActiveSender = nbt.getBoolean("hasActiveSender");
		omniReceiveMode = nbt.getBoolean("omniReceiveMode");
		activeSenderX = nbt.getInteger("activeSenderX");
		activeSenderY = nbt.getInteger("activeSenderY");
		activeSenderZ = nbt.getInteger("activeSenderZ");

		Arrays.fill(filterFluids, Fluids.NONE);
		Arrays.fill(filterCaps, 0);
		int[] fIds = nbt.getIntArray("filterFluidIds");
		for(int i = 0; i < Math.min(FILTER_SLOTS, fIds.length); i++) {
			FluidType ft = Fluids.fromID(fIds[i]);
			filterFluids[i] = isForbiddenFluid(ft) ? Fluids.NONE : ft;
		}
		int[] fCaps = nbt.getIntArray("filterCaps");
		for(int i = 0; i < Math.min(FILTER_SLOTS, fCaps.length); i++) {
			filterCaps[i] = Math.max(0, Math.min(HARD_MAX_TRANSFER, fCaps[i]));
		}

		identifierStack = nbt.hasKey("identifierStack")
				? ItemStack.loadItemStackFromNBT(nbt.getCompoundTag("identifierStack")) : null;

		targets.clear();
		targetUids.clear();
		NBTTagList tList = nbt.getTagList("targets", 10);
		for(int i = 0; i < tList.tagCount(); i++) {
			NBTTagCompound tc = tList.getCompoundTagAt(i);
			targets.add(new int[] { tc.getInteger("x"), tc.getInteger("y"), tc.getInteger("z") });
			targetUids.add(tc.getLong("uid"));
		}

		preferredSenders.clear();
		NBTTagList prefList = nbt.getTagList("preferredSenders", 10);
		for(int i = 0; i < prefList.tagCount(); i++) {
			NBTTagCompound pc = prefList.getCompoundTagAt(i);
			preferredSenders.add(new int[] { pc.getInteger("x"), pc.getInteger("y"), pc.getInteger("z") });
		}

		activeRouteRelays.clear();
		NBTTagList rList = nbt.getTagList("activeRouteRelays", 10);
		for(int i = 0; i < rList.tagCount(); i++) {
			NBTTagCompound rc = rList.getCompoundTagAt(i);
			activeRouteRelays.add(new int[] { rc.getInteger("x"), rc.getInteger("y"), rc.getInteger("z") });
		}
	}

	@Override
	public Packet getDescriptionPacket() {
		NBTTagCompound nbt = new NBTTagCompound();
		writeToNBT(nbt);
		return new S35PacketUpdateTileEntity(xCoord, yCoord, zCoord, 0, nbt);
	}

	@Override
	public void onDataPacket(NetworkManager net, S35PacketUpdateTileEntity pkt) {
		readFromNBT(pkt.func_148857_g());
	}
}
