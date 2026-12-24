package com.makentmgreatagain.tileentity;

import java.util.List;

import com.hbm.blocks.BlockDummyable;
import com.hbm.entity.effect.EntityNukeTorex;
import com.hbm.entity.logic.EntityNukeExplosionMK5;
import com.hbm.interfaces.IControlReceiver;
import com.hbm.inventory.fluid.Fluids;
import com.hbm.inventory.fluid.tank.FluidTank;
import com.hbm.items.machine.ItemRTGPellet;
import com.hbm.lib.Library;
import com.hbm.util.RTGUtil;
import com.hbm.tileentity.IBufPacketReceiver;
import com.hbm.tileentity.IGUIProvider;
import com.hbm.tileentity.TileEntityMachineBase;
import com.hbm.tileentity.TilePort.PortDef;
import com.makentmgreatagain.blocks.BlockTachyonTransitionSystem;
import com.makentmgreatagain.gui.GUITachyonTransitionSystem;
import com.makentmgreatagain.init.ModFluids;
import com.makentmgreatagain.init.ModItems;
import com.makentmgreatagain.inventory.ContainerTachyonTransitionSystem;

import api.hbm.energymk2.IBatteryItem;
import api.hbm.energymk2.IEnergyProviderMK2;
import api.hbm.fluidmk2.IFluidStandardTransceiverMK2;
import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import io.netty.buffer.ByteBuf;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.inventory.Container;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.AxisAlignedBB;
import net.minecraft.world.World;
import net.minecraftforge.common.util.ForgeDirection;

/**
 * 快子诱导核跃迁系统（7×5×7 多方块机器）完整运行逻辑：
 * <ul>
 *   <li>槽位 0：流体识别码（设定左侧冷却剂槽 0 的可换热介质，与 PWR 同款，支持水/重水/液态钠/液态铅等）；</li>
 *   <li>槽位 1 → 2：快子胶囊输入 → 空胶囊输出（每枚 +100 快子，机内缓存上限 20,000 快子）；</li>
 *   <li>槽位 3..8：6 格 RTG 靶丸槽（有快子且快子注入强度 &gt; 0 时加速衰变，榨干全部剩余能量并产热）；</li>
 *   <li>槽位 9：右侧 HE 电池充电槽；</li>
 *   <li>储液槽 0/1：PWR 同款冷/热冷却剂换热回路；储液槽 2/3：燃料额外产物预留双槽；</li>
 *   <li>核心过热达到上限时引发小型核爆。</li>
 * </ul>
 */
public class TileEntityTachyonTransitionSystem extends TileEntityMachineBase
		implements IEnergyProviderMK2, IFluidStandardTransceiverMK2, IControlReceiver, IBufPacketReceiver, IGUIProvider {

	public static final int MAX_TACHYON = 50_000;
	public static final int MAX_STRENGTH = 1_000;                  // 快子注入强度上限 0..1,000
	public static final int TACHYON_PER_CAPSULE = 10_000;          // 快子胶囊：每枚 +10,000 快子
	public static final int TACHYON_PER_PARTICLE_TACHYON = 1_000;  // 超光速粒子胶囊：每枚 +1,000 快子
	public static final long MAX_POWER = 1_000_000_000L;           // 1 GHE 发电输出缓存
	public static final int TANK_CAPACITY = 64_000;                // 内部所有流体槽上限 64,000 mB

	public long power = 0L;
	public int tachyon = 0;
	public int tachyonStrength = 0;   // 0..100 快子输入等级（同时为每秒消耗快子数 /s 与衰变加速倍率）
	private double tachyonDrainAcc = 0.0D; // 按 tachyonStrength / 20.0 每 tick 精确累计扣除快子
	public boolean started = false;   // 是否已通过快子点火启动；启动后即使快子耗尽仍按原版 RTG 1× 速度继续消耗燃料
	public boolean isRunning = false;
	public long currentPowerLevel = 0L; // 右下角显示：Σx × 当前快子输入倍率
	public long currentOutputHE = 0L;   // 当前发电量：Σ(x²) × 当前快子输入倍率 HE/t

	public FluidTank[] tanks;
	private PortDef[] cachedPorts;
	private AxisAlignedBB renderBB = null;

	public TileEntityTachyonTransitionSystem() {
		super(10);
		this.tanks = new FluidTank[4];
		// 强制左侧双输入槽：冷凝胶 + 离子凝胶（上限 64,000 mB）
		this.tanks[0] = new FluidTank(Fluids.CRYOGEL, TANK_CAPACITY);
		this.tanks[1] = new FluidTank(Fluids.IONGEL, TANK_CAPACITY);
		// 右侧两输出槽：超重核废混液 + 衰变μ子气（上限 64,000 mB）
		this.tanks[2] = new FluidTank(ModFluids.TRANSURANIC_WASTE_MIX.type != null ? ModFluids.TRANSURANIC_WASTE_MIX.type : Fluids.NONE, TANK_CAPACITY);
		this.tanks[3] = new FluidTank(ModFluids.DECAY_MUON_VAPOR.type != null ? ModFluids.DECAY_MUON_VAPOR.type : Fluids.NONE, TANK_CAPACITY);
	}

	@Override
	public String getName() {
		return "container.tachyon_transition_system";
	}

	private PortDef[] getPorts() {
		if(cachedPorts == null) {
			ForgeDirection dir = ForgeDirection.getOrientation(this.getBlockMetadata() - BlockDummyable.offset);
			List<int[]> offsets = BlockTachyonTransitionSystem.getPortOffsets(dir);
			cachedPorts = new PortDef[offsets.size()];
			for(int i = 0; i < offsets.size(); i++) {
				int[] p = offsets.get(i);
				cachedPorts[i] = PortDef.make(xCoord + p[0], yCoord + p[1], zCoord + p[2], ForgeDirection.getOrientation(p[3]));
			}
		}
		return cachedPorts;
	}

	@Override
	public void updateEntity() {
		if(worldObj.isRemote) return;

		// 1. 强制锁定 4 个流体槽类型与容量上限（兼容旧存档）
		if(tanks[0].getTankType() != Fluids.CRYOGEL) tanks[0].setTankType(Fluids.CRYOGEL);
		if(tanks[1].getTankType() != Fluids.IONGEL) tanks[1].setTankType(Fluids.IONGEL);
		if(ModFluids.TRANSURANIC_WASTE_MIX.type != null && tanks[2].getTankType() != ModFluids.TRANSURANIC_WASTE_MIX.type) {
			tanks[2].setTankType(ModFluids.TRANSURANIC_WASTE_MIX.type);
		}
		if(ModFluids.DECAY_MUON_VAPOR.type != null && tanks[3].getTankType() != ModFluids.DECAY_MUON_VAPOR.type) {
			tanks[3].setTankType(ModFluids.DECAY_MUON_VAPOR.type);
		}
		for(int i = 0; i < tanks.length; i++) {
			if(tanks[i].getMaxFill() != TANK_CAPACITY) tanks[i].changeTankSize(TANK_CAPACITY);
		}

		// 2. 多方块 10 个齐平地面接口电力输出与流体收发（UNINOS TilePort）
		PortDef[] ports = getPorts();
		this.setupAllPorts(ports);
		this.updatePortPOFIFO();

		// 3. 电池槽向外充电
		this.power = Library.chargeItemsFromTE(slots, 9, this.power, MAX_POWER);

		// 4. 消耗快子胶囊（+10,000）或超光速粒子胶囊（+1,000）补充机内快子缓存，产出空胶囊至槽位 2
		processTachyonCapsule();

		// 5. 快子诱导靶丸加速衰变发电与冷凝胶/离子凝胶核爆判定
		// - 每个靶丸功率等级为 x：快子输入 1 时按 100%（1×）原版速度消耗，输入 N（1..100）时按 N× 速度消耗；
		// - 快子消耗速率 = tachyonStrength / 秒（即每 tick 累计 tachyonStrength / 20）；
		// - 右下角显示当前等级 = Σx × 当前有效倍率；
		// - 当前发电量 = Σ(x²) × 当前有效倍率（单位 HE/t，上限 1 GHE）；
		// - 若冷凝胶或离子凝胶任一为空且燃料正在反应，立即触发核爆（爆炸直径 = Σx / 10）。
		isRunning = false;
		currentPowerLevel = 0L;
		currentOutputHE = 0L;

		long basePowerSum = 0L;
		for(int i = 3; i <= 8; i++) {
			ItemStack stack = slots[i];
			if(stack != null && stack.getItem() instanceof ItemRTGPellet) {
				ItemRTGPellet pellet = (ItemRTGPellet) stack.getItem();
				basePowerSum += Math.max(0, RTGUtil.getPower(pellet, stack));
			}
		}

		if(basePowerSum <= 0L) {
			started = false;
			tachyonDrainAcc = 0.0D;
		} else {
			boolean canBoost = tachyonStrength > 0 && tachyon > 0;
			if(!started && canBoost) {
				started = true;
			}

			if(started) {
				// 唯一爆炸条件：燃料正在反应时，冷凝胶或离子凝胶任一为空则立即核爆
				if(!consumeGelsOrExplode(basePowerSum, canBoost ? tachyonStrength : 1L)) {
					return;
				}

				long effectiveMult = 1L;
				if(canBoost) {
					effectiveMult = tachyonStrength; // 1..100 倍衰变速度
					tachyonDrainAcc += tachyonStrength / 20.0D;
					if(tachyonDrainAcc >= 1.0D) {
						int drain = (int) Math.floor(tachyonDrainAcc);
						tachyonDrainAcc -= drain;
						tachyon = Math.max(0, tachyon - drain);
					}
				} else {
					tachyonDrainAcc = 0.0D;
				}

				long totalHE = 0L;
				for(int i = 3; i <= 8; i++) {
					ItemStack stack = slots[i];
					if(stack == null || !(stack.getItem() instanceof ItemRTGPellet)) continue;
					ItemRTGPellet pellet = (ItemRTGPellet) stack.getItem();
					long x = Math.max(0L, RTGUtil.getPower(pellet, stack));
					if(x <= 0L) continue;

					if(pellet.getDoesDecay()) {
						long remaining = pellet.getLifespan(stack);
						long consumed = Math.min(remaining, effectiveMult);
						if(consumed > 0L) {
							// 单个燃料当前功率的平方之和 × 当前快子输入倍率
							totalHE += x * x * consumed;
							long nextLife = remaining - consumed;
							if(nextLife <= 0L) {
								slots[i] = pellet.getDecayItem();
							} else {
								if(!stack.hasTagCompound()) stack.stackTagCompound = new NBTTagCompound();
								stack.stackTagCompound.setLong("PELLET_DEPLETION", nextLife);
							}
						} else {
							slots[i] = pellet.getDecayItem();
						}
					} else {
						totalHE += x * x * effectiveMult;
					}
				}

				isRunning = true;
				currentPowerLevel = basePowerSum * effectiveMult;
				currentOutputHE = totalHE;
				this.power = Math.min(MAX_POWER, this.power + totalHE);

				// 固定产出两种流体：超重核废混液（槽 2）+ 衰变μ子气（槽 3），满槽时静默溢流不触发核爆
				int wasteOut = Math.max(1, (int) Math.min(250L, (basePowerSum * effectiveMult) / 100L));
				int muonOut = Math.max(1, (int) Math.min(200L, (basePowerSum * effectiveMult) / 150L));
				tanks[2].setFill(Math.min(tanks[2].getMaxFill(), tanks[2].getFill() + wasteOut));
				tanks[3].setFill(Math.min(tanks[3].getMaxFill(), tanks[3].getFill() + muonOut));

				this.markChanged();
			}
		}

		this.networkPackNT(150);
	}

	private void processTachyonCapsule() {
		ItemStack in = slots[1];
		if(in == null) return;

		int gain = 0;
		if(in.getItem() == ModItems.tachyon_capsule) {
			gain = TACHYON_PER_CAPSULE; // 10,000
		} else if(in.getItem() == com.hbm.items.ModItems.particle_tachyon) {
			gain = TACHYON_PER_PARTICLE_TACHYON; // 1,000
		} else {
			return;
		}

		if(this.tachyon + gain > MAX_TACHYON) return;

		ItemStack out = slots[2];
		if(out != null) {
			if(out.getItem() != com.hbm.items.ModItems.particle_empty) return;
			if(out.stackSize >= out.getMaxStackSize()) return;
		}

		this.decrStackSize(1, 1);
		this.tachyon += gain;
		if(slots[2] == null) {
			slots[2] = new ItemStack(com.hbm.items.ModItems.particle_empty, 1);
		} else {
			slots[2].stackSize++;
		}
		this.markDirty();
	}

	/**
	 * 反应时检查并消耗冷凝胶与离子凝胶；任一流体为空或不足则立即触发核爆。
	 */
	protected boolean consumeGelsOrExplode(long basePowerSum, long effectiveMult) {
		if(tanks[0].getFill() <= 0 || tanks[1].getFill() <= 0) {
			meltDown(basePowerSum);
			return false;
		}
		int gelCost = Math.max(1, (int) Math.min(10L, (basePowerSum * effectiveMult) / 100L));
		if(tanks[0].getFill() < gelCost || tanks[1].getFill() < gelCost) {
			meltDown(basePowerSum);
			return false;
		}
		tanks[0].setFill(tanks[0].getFill() - gelCost);
		tanks[1].setFill(tanks[1].getFill() - gelCost);
		return true;
	}

	/** 凝胶缺失核爆：爆炸直径 = 所有燃料功率级别之和 / 10（statFac 参数为半径 = 直径 / 2） */
	protected void meltDown(long totalPowerLevel) {
		int diameter = Math.max(2, (int) (totalPowerLevel / 10L));
		int radius = Math.max(1, diameter / 2);
		worldObj.func_147480_a(xCoord, yCoord, zCoord, false);
		worldObj.spawnEntityInWorld(EntityNukeExplosionMK5.statFac(worldObj, radius, xCoord + 0.5D, yCoord + 1.5D, zCoord + 0.5D));
		EntityNukeTorex.statFacStandard(worldObj, xCoord + 0.5D, yCoord + 1.5D, zCoord + 0.5D, radius);
	}

	// ==================== 槽位自动化规则 ====================

	@Override
	public boolean isItemValidForSlot(int slot, ItemStack stack) {
		if(stack == null) return false;
		if(slot == 1) return stack.getItem() == ModItems.tachyon_capsule || stack.getItem() == com.hbm.items.ModItems.particle_tachyon;
		if(slot >= 3 && slot <= 8) return stack.getItem() instanceof ItemRTGPellet;
		if(slot == 9) return stack.getItem() instanceof IBatteryItem;
		return false;
	}

	@Override
	public int[] getAccessibleSlotsFromSide(int side) {
		return new int[] { 1, 2, 3, 4, 5, 6, 7, 8 };
	}

	@Override
	public boolean canExtractItem(int slot, ItemStack stack, int side) {
		if(slot == 2) return true;
		if(slot >= 3 && slot <= 8 && stack != null) {
			// 仅允许自动抽出已枯竭的靶丸
			return !(stack.getItem() instanceof ItemRTGPellet);
		}
		return false;
	}

	// ==================== 网络同步与控制 ====================

	@Override
	public void serialize(ByteBuf buf) {
		super.serialize(buf);
		buf.writeLong(this.power);
		buf.writeInt(this.tachyon);
		buf.writeInt(this.tachyonStrength);
		buf.writeLong(this.currentPowerLevel);
		buf.writeLong(this.currentOutputHE);
		buf.writeBoolean(this.isRunning);
		for(int i = 0; i < tanks.length; i++) {
			tanks[i].serialize(buf);
		}
	}

	@Override
	public void deserialize(ByteBuf buf) {
		super.deserialize(buf);
		this.power = buf.readLong();
		this.tachyon = buf.readInt();
		this.tachyonStrength = buf.readInt();
		this.currentPowerLevel = buf.readLong();
		this.currentOutputHE = buf.readLong();
		this.isRunning = buf.readBoolean();
		for(int i = 0; i < tanks.length; i++) {
			tanks[i].deserialize(buf);
		}
	}

	@Override
	public boolean hasPermission(EntityPlayer player) {
		return this.isUseableByPlayer(player);
	}

	@Override
	public void receiveControl(EntityPlayer player, NBTTagCompound data) {
		if(data.hasKey("strength")) {
			int val = data.getInteger("strength");
			this.tachyonStrength = Math.max(0, Math.min(MAX_STRENGTH, val));
			this.markDirty();
		}
	}

	// ==================== 电力与流体接口 ====================

	@Override public long getPower() { return power; }
	@Override public void setPower(long power) { this.power = Math.max(0L, Math.min(MAX_POWER, power)); }
	@Override public long getMaxPower() { return MAX_POWER; }

	@Override public FluidTank[] getAllTanks() { return tanks; }
	@Override public FluidTank[] getSendingTanks() { return new FluidTank[] { tanks[2], tanks[3] }; }
	@Override public FluidTank[] getReceivingTanks() { return new FluidTank[] { tanks[0], tanks[1] }; }

	// ==================== NBT 持久化 ====================

	@Override
	public void readFromNBT(NBTTagCompound nbt) {
		super.readFromNBT(nbt);
		this.power = nbt.getLong("power");
		this.tachyon = Math.max(0, Math.min(MAX_TACHYON, nbt.getInteger("tachyon")));
		this.tachyonStrength = Math.max(0, Math.min(MAX_STRENGTH, nbt.getInteger("tachyonStrength")));
		this.started = nbt.getBoolean("started");
		for(int i = 0; i < tanks.length; i++) {
			tanks[i].readFromNBT(nbt, "tank" + i);
		}
	}

	@Override
	public void writeToNBT(NBTTagCompound nbt) {
		super.writeToNBT(nbt);
		nbt.setLong("power", power);
		nbt.setInteger("tachyon", tachyon);
		nbt.setInteger("tachyonStrength", tachyonStrength);
		nbt.setBoolean("started", started);
		for(int i = 0; i < tanks.length; i++) {
			tanks[i].writeToNBT(nbt, "tank" + i);
		}
	}

	// ==================== GUI 与渲染包围盒 ====================

	@Override
	public Container provideContainer(int ID, EntityPlayer player, World world, int x, int y, int z) {
		return new ContainerTachyonTransitionSystem(player.inventory, this);
	}

	@Override
	@SideOnly(Side.CLIENT)
	public Object provideGUI(int ID, EntityPlayer player, World world, int x, int y, int z) {
		return new GUITachyonTransitionSystem(player.inventory, this);
	}

	@Override
	@SideOnly(Side.CLIENT)
	public AxisAlignedBB getRenderBoundingBox() {
		if(renderBB == null) {
			renderBB = AxisAlignedBB.getBoundingBox(
				xCoord - 4, yCoord, zCoord - 4,
				xCoord + 5, yCoord + 8, zCoord + 5
			);
		}
		return renderBB;
	}

	@Override
	@SideOnly(Side.CLIENT)
	public double getMaxRenderDistanceSquared() {
		return 65536.0D;
	}
}
