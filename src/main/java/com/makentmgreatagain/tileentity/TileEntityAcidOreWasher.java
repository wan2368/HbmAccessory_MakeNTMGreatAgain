package com.makentmgreatagain.tileentity;

import api.hbm.redstoneoverradio.IRORValueProvider;
import com.makentmgreatagain.util.AddonRedstoneHelper;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;

import com.hbm.blocks.BlockDummyable;
import com.hbm.handler.threading.PacketThreading;
import com.hbm.inventory.UpgradeManagerNT;
import com.hbm.inventory.fluid.FluidType;
import com.hbm.inventory.fluid.Fluids;
import com.hbm.inventory.fluid.tank.FluidTank;
import com.hbm.items.machine.ItemMachineUpgrade.UpgradeType;
import com.hbm.lib.Library;
import com.hbm.lib.ModDamageSource;
import com.hbm.main.MainRegistry;
import com.hbm.main.NTMSounds;
import com.hbm.packet.toclient.AuxParticlePacketNT;
import com.hbm.tileentity.IFluidCopiable;
import com.hbm.tileentity.IUpgradeInfoProvider;
import com.hbm.tileentity.TileEntityMachineBase;
import com.hbm.tileentity.TilePort.PortDef;
import com.hbm.util.i18n.I18nUtil;
import com.makentmgreatagain.init.ModBlocks;
import com.makentmgreatagain.recipes.AcidOreWasherRecipes;
import com.makentmgreatagain.recipes.AcidOreWasherRecipes.WasherOutput;
import com.makentmgreatagain.recipes.AcidOreWasherRecipes.WasherRecipe;

import api.hbm.energymk2.IEnergyReceiverMK2;
import api.hbm.fluidmk2.IFluidStandardTransceiverMK2;
import cpw.mods.fml.common.network.NetworkRegistry.TargetPoint;
import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import io.netty.buffer.ByteBuf;
import net.minecraft.block.Block;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.init.Blocks;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.AxisAlignedBB;
import net.minecraft.util.EnumChatFormatting;
import net.minecraftforge.common.util.ForgeDirection;

/**
 * 工业酸洗洗矿机 TileEntity：
 * <ul>
 *   <li>完整支持可扩展的 {@link AcidOreWasherRecipes} 配方与任意酸洗流体；</li>
 *   <li>实时同步当前矿岩物品（{@link #syncInputStack}）与输入储罐流体至客户端，驱动抓斗实时矿块渲染、动态酸液着色与粉碎飞溅粒子；</li>
 *   <li>支持速度（Lv.1~3，提速 25%/级）与效能（Lv.1~3，产出概率 +10%/级）升级，6 个独立输出槽防丢物校验。</li>
 * </ul>
 */
public class TileEntityAcidOreWasher extends TileEntityMachineBase
		implements IEnergyReceiverMK2, IFluidStandardTransceiverMK2, IUpgradeInfoProvider, IFluidCopiable, IRORValueProvider {

	private int lastComparator = -1;
	private boolean rsPowered = false;

	public long power;
	public static final long maxPower = 200_000L;
	public long consumption = 400L;

	public float progress;
	public boolean processing;
	/** 服务端当前每 tick 进度步进速率（1 / stepTicks）与完成轮次计数，供客户端本地推演与跨轮对齐。 */
	public float stepRate;
	public int cycleSeq;

	/** 客户端动画状态（本地连续推演 + 服务端软纠偏，单人/联机均与实际加工周期严格同步） */
	public WasherAnimation animation = WasherAnimation.LOWERING;
	public float slider;
	public float prevSlider;
	public float bucket;
	public float prevBucket;
	public float blades;
	public float prevBlades;
	public float fan;
	public float prevFan;
	public float clientProgress;
	public float prevClientProgress;
	public int delay;
	private transient boolean clientAnimInitialized;
	private transient int clientCycleSeq;
	private transient float lastActiveRate = 1.0F / 120.0F;
	private transient boolean clientVisuallyActive;
	private transient ItemStack lastVisualOre;

	/** 客户端实时渲染用的当前矿石物品（由服务端同步，任意已注册配方矿石皆可实时渲染）。 */
	public ItemStack syncInputStack;

	public FluidTank[] tanks;
	public UpgradeManagerNT upgradeManager = new UpgradeManagerNT();
	protected PortDef[] cachedPorts;

	public enum WasherAnimation {
		LOWERING, LIFTING, MOVE_SHREDDER, DUMPING, MOVE_BUCKET
	}

	public TileEntityAcidOreWasher() {
		super(11);
		FluidType defaultIn = AcidOreWasherRecipes.getDefaultInputFluid();
		FluidType defaultOut = AcidOreWasherRecipes.getDefaultOutputFluid(defaultIn);
		this.tanks = new FluidTank[2];
		this.tanks[0] = new FluidTank(defaultIn != null ? defaultIn : Fluids.WATER, 16_000);
		this.tanks[1] = new FluidTank(defaultOut != null ? defaultOut : Fluids.NONE, 16_000);
	}

	public PortDef[] getPorts() {
		if(cachedPorts == null) {
			ForgeDirection dir = ForgeDirection.getOrientation(this.getBlockMetadata() - BlockDummyable.offset);
			ForgeDirection rot = dir.getRotation(ForgeDirection.UP);

			cachedPorts = new PortDef[] {
				PortDef.make(xCoord + dir.offsetX * 3, yCoord, zCoord + dir.offsetZ * 3, dir),
				PortDef.make(xCoord - dir.offsetX * 3, yCoord, zCoord - dir.offsetZ * 3, dir.getOpposite()),
				PortDef.make(xCoord + rot.offsetX, yCoord, zCoord + rot.offsetZ, rot),
				PortDef.make(xCoord - rot.offsetX, yCoord, zCoord - rot.offsetZ, rot.getOpposite()),
				PortDef.make(xCoord + dir.offsetX * 2 + rot.offsetX, yCoord, zCoord + dir.offsetZ * 2 + rot.offsetZ, rot),
				PortDef.make(xCoord + dir.offsetX * 2 - rot.offsetX, yCoord, zCoord + dir.offsetZ * 2 - rot.offsetZ, rot.getOpposite()),
				PortDef.make(xCoord - dir.offsetX * 2 + rot.offsetX, yCoord, zCoord - dir.offsetZ * 2 + rot.offsetZ, rot),
				PortDef.make(xCoord - dir.offsetX * 2 - rot.offsetX, yCoord, zCoord - dir.offsetZ * 2 - rot.offsetZ, rot.getOpposite())
			};
		}
		return cachedPorts;
	}

	@Override
	public String getName() {
		return "container.acid_ore_washer";
	}

	@Override
	@SuppressWarnings("unchecked")
	public void updateEntity() {
		ForgeDirection dir = ForgeDirection.getOrientation(this.getBlockMetadata() - BlockDummyable.offset);

		if(!worldObj.isRemote) {
			PortDef[] ports = getPorts();
			this.setupAllPorts(ports);
			this.updatePortPIFIFO();
			this.rsPowered = AddonRedstoneHelper.isPowered(worldObj, xCoord, yCoord, zCoord, ports);
			this.power = Library.chargeTEFromItems(slots, 0, power, maxPower);

			// 流体 ID 卡动态切换输入酸液，自动联动输出气体/废液槽类型（后续扩展任意流体开箱即用）
			tanks[0].setType(1, slots);
			WasherRecipe active = AcidOreWasherRecipes.match(slots[2], tanks[0].getTankType());
			FluidType targetOutFluid = (active != null && active.fluidOutput != null)
					? active.fluidOutput.type
					: AcidOreWasherRecipes.getDefaultOutputFluid(tanks[0].getTankType());
			if(targetOutFluid != null && targetOutFluid != Fluids.NONE && tanks[1].getFill() == 0) {
				tanks[1].setTankType(targetOutFluid);
			} else if(active != null && active.fluidOutput != null && tanks[1].getTankType() == Fluids.NONE) {
				tanks[1].setTankType(active.fluidOutput.type);
			}

			upgradeManager.checkSlots(this, slots, 9, 10);
			int speed = upgradeManager.getLevel(UpgradeType.SPEED);
			int effect = upgradeManager.getLevel(UpgradeType.EFFECT);

			long basePower = (active != null) ? active.powerPerTick : 400L;
			this.consumption = basePower + (basePower * speed) / 2L + (basePower * effect);

			this.processing = false;

			if(canProcess(active) && !this.rsPowered) {
				this.power -= this.consumption;
				float stepTicks = Math.max(20.0F, active.duration * (1.0F - speed * 0.25F));
				float rate = 1.0F / stepTicks;
				this.stepRate = rate;
				this.progress += rate;
				this.processing = true;
				boolean dirty = false;

				while(this.progress >= 1.0F && canProcess(active)) {
					this.progress -= 1.0F;
					this.cycleSeq++;
					completeCycle(active, effect);
					dirty = true;
					active = AcidOreWasherRecipes.match(slots[2], tanks[0].getTankType());
				}

				// 单件/最后一件完工刻：若已无下一轮可加工，当刻直接收尾停机，消除客户端幽灵 1 刻抽动
				if(!canProcess(active)) {
					this.progress = 0.0F;
					this.processing = false;
					this.stepRate = 0.0F;
				} else if(active != null) {
					float nextStepTicks = Math.max(20.0F, active.duration * (1.0F - speed * 0.25F));
					this.stepRate = 1.0F / nextStepTicks;
				}

				if(dirty) this.markDirty();

				// 运行中掉进双刀粉碎槽的实体伤害与效果（对齐原版洗矿机工业安全风格）
				List<Entity> entities = worldObj.getEntitiesWithinAABB(Entity.class,
						AxisAlignedBB.getBoundingBox(xCoord - 0.5, yCoord + 1, zCoord - 0.5, xCoord + 1.5, yCoord + 3, zCoord + 1.5)
								.offset(dir.offsetX, 0, dir.offsetZ));
				for(Entity e : entities) {
					e.attackEntityFrom(ModDamageSource.turbofan, 1000F);
					if(!e.isEntityAlive() && e instanceof EntityLivingBase) {
						NBTTagCompound vdat = new NBTTagCompound();
						vdat.setString("type", "giblets");
						vdat.setInteger("ent", e.getEntityId());
						vdat.setInteger("cDiv", 5);
						PacketThreading.createAllAroundThreadedPacket(
								new AuxParticlePacketNT(vdat, e.posX, e.posY + e.height * 0.5, e.posZ),
								new TargetPoint(e.dimension, e.posX, e.posY + e.height * 0.5, e.posZ, 150));
						worldObj.playSoundEffect(e.posX, e.posY, e.posZ, NTMSounds.VANILLA_GIB, 2.0F, 0.95F + worldObj.rand.nextFloat() * 0.2F);
					}
				}
			} else if(!this.rsPowered) {
				this.progress = 0.0F;
				this.stepRate = 0.0F;
			} else {
				this.stepRate = 0.0F;
			}

			int cmp = getComparatorValue();
			if(cmp != this.lastComparator) {
				this.lastComparator = cmp;
				AddonRedstoneHelper.notifyPorts(worldObj, xCoord, yCoord, zCoord, this.getBlockType(), ports);
			}

			this.networkPackNT(150);
		} else {
			updateClientAnimation(dir);
		}
	}

	private void updateClientAnimation(ForgeDirection dir) {
		this.prevSlider = this.slider;
		this.prevBucket = this.bucket;
		this.prevBlades = this.blades;
		this.prevFan = this.fan;
		this.prevClientProgress = this.clientProgress;

		if(this.syncInputStack != null) {
			this.lastVisualOre = this.syncInputStack;
		}
		if(this.stepRate > 0.0F) {
			this.lastActiveRate = this.stepRate;
		}

		float serverP = Math.max(0.0F, Math.min(1.0F, this.progress));
		if(!this.clientAnimInitialized) {
			this.clientAnimInitialized = true;
			this.clientCycleSeq = this.cycleSeq;
			this.clientProgress = serverP;
			this.clientVisuallyActive = this.processing;
			applyPoseFromProgress(this.clientProgress, this.processing);
			this.prevSlider = this.slider;
			this.prevBucket = this.bucket;
			this.prevClientProgress = this.clientProgress;
			return;
		}

		double serverTotal = (double) this.cycleSeq + (double) serverP;
		double clientTotal = (double) this.clientCycleSeq + (double) this.clientProgress;

		if(this.processing) {
			this.clientVisuallyActive = true;
			float rate = this.stepRate > 0.0F ? this.stepRate : this.lastActiveRate;
			double nextTotal = clientTotal + (double) rate;
			double err = serverTotal - nextTotal;

			boolean snapped = false;
			if(Math.abs(err) > 0.65D) {
				// 刚进视距/切维/长时间掉线恢复：直接对齐服务端权威进度并重置插值起点，避免残影瞬移
				nextTotal = serverTotal;
				snapped = true;
			} else if(err > 0.0D) {
				// 客户端略落后服务端：温和提速追齐
				nextTotal += Math.min(err, Math.max((double) rate * 0.65D, err * 0.35D));
			} else if(err < 0.0D) {
				// 客户端略超前（例如服务器 TPS < 20 或网络包滞后）：温和减速等待，绝不倒退抽搐
				if(err < -0.18D) {
					nextTotal = clientTotal;
				} else {
					nextTotal += Math.max(err, -(double) rate * 0.85D);
				}
			}

			int newSeq = (int) Math.floor(nextTotal);
			float p = (float) (nextTotal - (double) newSeq);
			if(p < 0.0F) p = 0.0F;
			if(p >= 1.0F) {
				newSeq += 1;
				p = 0.0F;
			}
			this.clientCycleSeq = newSeq;
			this.clientProgress = p;

			stepRotors(rate);
			applyPoseFromProgress(p, true);
			if(snapped) {
				this.prevSlider = this.slider;
				this.prevBucket = this.bucket;
			}
			spawnActiveClientParticles(dir, p);
		} else {
			double remainToFinish = serverTotal - clientTotal;
			if(this.clientVisuallyActive && remainToFinish > 0.001D && remainToFinish <= 0.45D) {
				// 服务器刚完成本轮（如仅放 1 颗矿石或网络稍有延迟），平滑走完最后一点回位行程再停稳
				float finishRate = Math.max(0.025F, this.lastActiveRate * 1.25F);
				double nextTotal = Math.min(serverTotal, clientTotal + (double) finishRate);
				if(nextTotal >= serverTotal - 0.001D) {
					this.clientCycleSeq = this.cycleSeq;
					this.clientProgress = serverP;
					this.clientVisuallyActive = false;
					this.slider = 0.0F;
					this.bucket = 0.0F;
					this.animation = WasherAnimation.LOWERING;
					this.lastVisualOre = null;
				} else {
					int newSeq = (int) Math.floor(nextTotal);
					float p = Math.max(0.0F, Math.min(1.0F, (float) (nextTotal - (double) newSeq)));
					this.clientCycleSeq = newSeq;
					this.clientProgress = p;
					stepRotors(finishRate);
					applyPoseFromProgress(p, true);
					spawnActiveClientParticles(dir, p);
				}
			} else if(serverP > 0.001F) {
				// 红石暂停：保留服务端进度，机械臂原地定格
				this.clientVisuallyActive = false;
				this.clientCycleSeq = this.cycleSeq;
				this.clientProgress = serverP;
				applyPoseFromProgress(serverP, true);
			} else {
				// 正常停机或中途抽走原料：平滑收回至原点待机
				this.clientVisuallyActive = false;
				this.clientCycleSeq = this.cycleSeq;
				this.clientProgress = 0.0F;
				this.lastVisualOre = null;
				if(this.bucket > 0.0F) this.bucket = Math.max(0.0F, this.bucket - 0.08F);
				if(this.slider > 0.0F) this.slider = Math.max(0.0F, this.slider - 0.08F);
				this.animation = WasherAnimation.LOWERING;
			}
		}
	}

	private void stepRotors(float rate) {
		float speedMult = Math.max(1.0F, Math.min(3.5F, rate * 120.0F));
		// 13°/t（避开 12 齿 30° 的频闪锁相），保证 20 TPS 与录屏下刀辊均清晰可见连续旋转
		this.blades += 13.0F * speedMult;
		this.fan += 35.0F * speedMult;

		if(blades >= 360F) {
			blades -= 360F;
			prevBlades -= 360F;
		}
		if(fan >= 360F) {
			fan -= 360F;
			prevFan -= 360F;
		}
	}

	/**
	 * 紧凑流畅的五段式动作映射（消除多余死区与 0 速停滞，首尾均为 slider=0, bucket=0，无缝衔接）：
	 * - [0.00, 0.17) 下探进入酸洗釜
	 * - [0.17, 0.21) 底部短暂酸洗浸泡
	 * - [0.21, 0.38) 抓起矿岩提升出液面
	 * - [0.38, 0.58) 门架沿导轨平滑移至双刀粉碎槽上方（无缝衔接无空等）
	 * - [0.58, 0.78) 抵达即开始倾倒粉碎并喷出矿岩碎屑粒子
	 * - [0.78, 1.00] 门架空载平滑回位，恰好在 p=1.00 归零停稳
	 */
	private void applyPoseFromProgress(float p, boolean active) {
		if(!active) {
			this.animation = WasherAnimation.LOWERING;
			this.slider = 0.0F;
			this.bucket = 0.0F;
			return;
		}
		if(p < 0.21F) {
			this.animation = WasherAnimation.LOWERING;
			this.slider = 0.0F;
			this.bucket = (p < 0.17F) ? softEase(p / 0.17F) : 1.0F;
		} else if(p < 0.38F) {
			this.animation = WasherAnimation.LIFTING;
			this.slider = 0.0F;
			this.bucket = 1.0F - softEase((p - 0.21F) / 0.17F);
		} else if(p < 0.58F) {
			this.animation = WasherAnimation.MOVE_SHREDDER;
			this.bucket = 0.0F;
			this.slider = softEase((p - 0.38F) / 0.20F);
		} else if(p < 0.78F) {
			this.animation = WasherAnimation.DUMPING;
			this.bucket = 0.0F;
			this.slider = 1.0F;
		} else {
			this.animation = WasherAnimation.MOVE_BUCKET;
			this.bucket = 0.0F;
			this.slider = 1.0F - softEase((p - 0.78F) / 0.22F);
		}
	}

	private void spawnActiveClientParticles(ForgeDirection dir, float p) {
		ItemStack ore = getDisplayOreStack();
		// 倾倒粉碎阶段（p ∈ [0.59, 0.77)）按当前矿岩方块喷出对应材质碎屑粒子
		if(p >= 0.59F && p < 0.77F
				&& MainRegistry.proxy.me() != null
				&& MainRegistry.proxy.me().getDistance(xCoord + 0.5, yCoord + 4, zCoord + 0.5) <= 50) {
			Block dustBlock = Blocks.stone;
			int dustMeta = 0;
			if(ore != null && ore.getItem() != null) {
				Block b = Block.getBlockFromItem(ore.getItem());
				if(b != null && b != Blocks.air) {
					dustBlock = b;
					dustMeta = ore.getItemDamage();
				}
			}
			NBTTagCompound data = new NBTTagCompound();
			data.setString("type", "vanillaExt");
			data.setString("mode", "blockdust");
			data.setInteger("block", Block.getIdFromBlock(dustBlock));
			data.setInteger("meta", dustMeta);
			data.setDouble("posX", xCoord + 0.5 + dir.offsetX + worldObj.rand.nextGaussian() * 0.25);
			data.setDouble("posY", yCoord + 4.05);
			data.setDouble("posZ", zCoord + 0.5 + dir.offsetZ + worldObj.rand.nextGaussian() * 0.25);
			data.setDouble("mY", -0.22D);
			MainRegistry.proxy.effectNT(data);
		}

		// 酸洗浸泡阶段（p ∈ [0.06, 0.32)）在酸洗釜上方偶发冒出气泡/酸雾粒子
		if(p >= 0.06F && p < 0.32F
				&& worldObj.rand.nextInt(4) == 0
				&& MainRegistry.proxy.me() != null
				&& MainRegistry.proxy.me().getDistance(xCoord + 0.5, yCoord + 3, zCoord + 0.5) <= 40) {
			double px = xCoord + 0.5 - dir.offsetX * 2.0 + (worldObj.rand.nextDouble() - 0.5) * 1.1;
			double py = yCoord + 2.75;
			double pz = zCoord + 0.5 - dir.offsetZ * 2.0 + (worldObj.rand.nextDouble() - 0.5) * 1.1;
			worldObj.spawnParticle("smoke", px, py, pz, 0.0D, 0.04D, 0.0D);
		}
	}

	/** 供渲染器与 GUI 读取的统一平滑进度（客户端走平滑推演值，保证 3D 动作与 GUI 进度条 100% 同步）。 */
	public float getDisplayProgress() {
		if(worldObj != null && worldObj.isRemote && this.clientAnimInitialized) {
			return this.clientProgress;
		}
		return this.progress;
	}

	public boolean isVisuallyActive() {
		if(worldObj != null && worldObj.isRemote && this.clientAnimInitialized) {
			return this.clientVisuallyActive || this.processing;
		}
		return this.processing;
	}

	public ItemStack getDisplayOreStack() {
		return this.syncInputStack != null ? this.syncInputStack : this.lastVisualOre;
	}

	/** 柔和缓动（50% 线性 + 50% smoothstep）：保留启停柔顺感且端点速度不为 0，彻底消除阶段间卡顿停顿。 */
	private static float softEase(float t) {
		if(t <= 0.0F) return 0.0F;
		if(t >= 1.0F) return 1.0F;
		float s = t * t * (3.0F - 2.0F * t);
		return 0.5F * t + 0.5F * s;
	}

	public boolean canProcess(WasherRecipe recipe) {
		if(recipe == null) return false;
		if(com.makentmgreatagain.corebound.CoreboundMode.isServerSaveActive()
				&& com.makentmgreatagain.corebound.CoreboundThermalEngine.isMachineOverheatPaused(this)) {
			return false;
		}
		if(this.power < this.consumption) return false;
		if(this.tanks[0].getFill() < recipe.fluidInput.fill) return false;

		if(recipe.fluidOutput != null && recipe.fluidOutput.type != Fluids.NONE && recipe.fluidOutput.fill > 0) {
			if(this.tanks[1].getTankType() != recipe.fluidOutput.type && this.tanks[1].getFill() > 0) return false;
			if(this.tanks[1].getFill() + recipe.fluidOutput.fill > this.tanks[1].getMaxFill()) return false;
		}

		return canFitMaxOutputs(recipe);
	}

	/** 模拟放满本轮最坏情况的全部最大产出，确保输出槽满时暂停而不是吞掉物品。 */
	private boolean canFitMaxOutputs(WasherRecipe recipe) {
		ItemStack[] sim = new ItemStack[6];
		for(int i = 0; i < 6; i++) {
			sim[i] = (slots[3 + i] != null) ? slots[3 + i].copy() : null;
		}
		for(int o = 0; o < recipe.outputs.size(); o++) {
			WasherOutput out = recipe.outputs.get(o);
			ItemStack need = out.stack.copy();
			need.stackSize = out.maxCount;
			if(!insertSimulated(sim, need)) return false;
		}
		return true;
	}

	private static boolean insertSimulated(ItemStack[] inv, ItemStack stack) {
		int rem = stack.stackSize;
		int max = stack.getMaxStackSize();
		for(int i = 0; i < inv.length && rem > 0; i++) {
			if(inv[i] != null && inv[i].getItem() == stack.getItem()
					&& inv[i].getItemDamage() == stack.getItemDamage()
					&& ItemStack.areItemStackTagsEqual(inv[i], stack)
					&& inv[i].stackSize < max) {
				int add = Math.min(rem, max - inv[i].stackSize);
				inv[i].stackSize += add;
				rem -= add;
			}
		}
		for(int i = 0; i < inv.length && rem > 0; i++) {
			if(inv[i] == null) {
				int add = Math.min(rem, max);
				inv[i] = stack.copy();
				inv[i].stackSize = add;
				rem -= add;
			}
		}
		return rem <= 0;
	}

	private void completeCycle(WasherRecipe recipe, int effectLevel) {
		// 1. 扣除固体与洗涤流体
		this.decrStackSize(2, Math.max(1, recipe.solidInput.stacksize));
		this.tanks[0].setFill(this.tanks[0].getFill() - recipe.fluidInput.fill);

		// 2. 写入副产流体（如氯气）
		if(recipe.fluidOutput != null && recipe.fluidOutput.type != Fluids.NONE && recipe.fluidOutput.fill > 0) {
			if(this.tanks[1].getTankType() != recipe.fluidOutput.type) {
				this.tanks[1].setTankType(recipe.fluidOutput.type);
			}
			this.tanks[1].setFill(Math.min(this.tanks[1].getMaxFill(), this.tanks[1].getFill() + recipe.fluidOutput.fill));
		}

		// 3. 逐项掷概率并落位 6 个独立输出槽（效能升级每级 +10% 概率倍率）
		float chanceMult = 1.0F + effectLevel * 0.10F;
		List<ItemStack> rolled = new ArrayList<ItemStack>(recipe.outputs.size());
		for(int i = 0; i < recipe.outputs.size(); i++) {
			ItemStack drop = recipe.outputs.get(i).roll(this.worldObj.rand, chanceMult);
			if(drop != null && drop.stackSize > 0) {
				rolled.add(drop);
			}
		}
		for(int i = 0; i < rolled.size(); i++) {
			insertOutputSlot(rolled.get(i));
		}
	}

	private void insertOutputSlot(ItemStack stack) {
		int rem = stack.stackSize;
		int max = stack.getMaxStackSize();
		for(int i = 3; i <= 8 && rem > 0; i++) {
			if(slots[i] != null && slots[i].getItem() == stack.getItem()
					&& slots[i].getItemDamage() == stack.getItemDamage()
					&& ItemStack.areItemStackTagsEqual(slots[i], stack)
					&& slots[i].stackSize < max) {
				int add = Math.min(rem, max - slots[i].stackSize);
				slots[i].stackSize += add;
				rem -= add;
			}
		}
		for(int i = 3; i <= 8 && rem > 0; i++) {
			if(slots[i] == null) {
				int add = Math.min(rem, max);
				slots[i] = stack.copy();
				slots[i].stackSize = add;
				rem -= add;
			}
		}
	}

	@Override
	public boolean isItemValidForSlot(int slot, ItemStack stack) {
		return slot == 2 && AcidOreWasherRecipes.isValidSolidInput(stack);
	}

	@Override
	public boolean canExtractItem(int slot, ItemStack stack, int side) {
		return slot >= 3 && slot <= 8;
	}

	private static final int[] SLOT_ACCESS = new int[] { 2, 3, 4, 5, 6, 7, 8 };

	@Override
	public int[] getAccessibleSlotsFromSide(int side) {
		return SLOT_ACCESS;
	}

	@Override
	public void serialize(ByteBuf buf) {
		super.serialize(buf);
		buf.writeLong(power);
		buf.writeLong(consumption);
		buf.writeFloat(progress);
		buf.writeBoolean(processing);
		tanks[0].serialize(buf);
		tanks[1].serialize(buf);

		// 同步当前输入槽矿石给客户端抓斗实时渲染
		ItemStack cur = slots[2];
		if(cur != null && cur.getItem() != null) {
			buf.writeInt(Item.getIdFromItem(cur.getItem()));
			buf.writeShort(cur.getItemDamage());
		} else {
			buf.writeInt(-1);
		}
		buf.writeFloat(stepRate);
		buf.writeInt(cycleSeq);
	}

	@Override
	public void deserialize(ByteBuf buf) {
		super.deserialize(buf);
		this.power = buf.readLong();
		this.consumption = buf.readLong();
		this.progress = buf.readFloat();
		this.processing = buf.readBoolean();
		tanks[0].deserialize(buf);
		tanks[1].deserialize(buf);

		int itemId = buf.readInt();
		if(itemId != -1) {
			int meta = buf.readShort();
			Item it = Item.getItemById(itemId);
			this.syncInputStack = (it != null) ? new ItemStack(it, 1, meta) : null;
		} else {
			this.syncInputStack = null;
		}
		if(buf.readableBytes() >= 8) {
			this.stepRate = buf.readFloat();
			this.cycleSeq = buf.readInt();
		} else {
			this.stepRate = this.processing ? (1.0F / 120.0F) : 0.0F;
		}
	}

	@Override
	public void readFromNBT(NBTTagCompound nbt) {
		super.readFromNBT(nbt);
		this.power = nbt.getLong("power");
		this.progress = nbt.getFloat("progress");
		tanks[0].readFromNBT(nbt, "acid_in");
		tanks[1].readFromNBT(nbt, "gas_out");
	}

	@Override
	public void writeToNBT(NBTTagCompound nbt) {
		super.writeToNBT(nbt);
		nbt.setLong("power", power);
		nbt.setFloat("progress", progress);
		tanks[0].writeToNBT(nbt, "acid_in");
		tanks[1].writeToNBT(nbt, "gas_out");
	}

	@Override public long getPower() { return power; }
	@Override public void setPower(long power) { this.power = power; }
	@Override public long getMaxPower() { return maxPower; }

	@Override public FluidTank[] getAllTanks() { return tanks; }
	@Override public FluidTank[] getSendingTanks() { return new FluidTank[] { tanks[1] }; }
	@Override public FluidTank[] getReceivingTanks() { return new FluidTank[] { tanks[0] }; }

	private AxisAlignedBB bb = null;

	@Override
	public AxisAlignedBB getRenderBoundingBox() {
		if(bb == null) {
			bb = AxisAlignedBB.getBoundingBox(
					xCoord - 3, yCoord, zCoord - 3,
					xCoord + 4, yCoord + 7, zCoord + 4);
		}
		return bb;
	}

	@Override
	@SideOnly(Side.CLIENT)
	public double getMaxRenderDistanceSquared() {
		return 65536.0D;
	}

	@Override
	public boolean canProvideInfo(UpgradeType type, int level, boolean extendedInfo) {
		return type == UpgradeType.SPEED || type == UpgradeType.EFFECT;
	}

	@Override
	public void provideInfo(UpgradeType type, int level, List<String> info, boolean extendedInfo) {
		info.add(IUpgradeInfoProvider.getStandardLabel(ModBlocks.machine_acid_ore_washer));
		if(type == UpgradeType.SPEED) {
			info.add(EnumChatFormatting.GREEN + I18nUtil.resolveKey(this.KEY_DELAY, "-" + (level * 25) + "%"));
			info.add(EnumChatFormatting.RED + I18nUtil.resolveKey(this.KEY_CONSUMPTION, "+" + (level * 50) + "%"));
		}
		if(type == UpgradeType.EFFECT) {
			info.add(EnumChatFormatting.GREEN + I18nUtil.resolveKey(this.KEY_EFFICIENCY, "+" + (level * 10) + "%"));
			info.add(EnumChatFormatting.RED + I18nUtil.resolveKey(this.KEY_CONSUMPTION, "+" + (level * 100) + "%"));
		}
	}

	@Override
	public HashMap<UpgradeType, Integer> getValidUpgrades() {
		HashMap<UpgradeType, Integer> upgrades = new HashMap<UpgradeType, Integer>();
		upgrades.put(UpgradeType.SPEED, 3);
		upgrades.put(UpgradeType.EFFECT, 3);
		return upgrades;
	}

	public int getComparatorValue() {
		if(this.progress > 0.0F) {
			return AddonRedstoneHelper.calcComparator(this.progress);
		}
		return AddonRedstoneHelper.calcComparator(this.power, maxPower);
	}

	@Override
	public String[] getFunctionInfo() {
		return new String[] {
			PREFIX_VALUE + "active",
			PREFIX_VALUE + "progress",
			PREFIX_VALUE + "power",
			PREFIX_VALUE + "in",
			PREFIX_VALUE + "out",
			PREFIX_VALUE + "redstone"
		};
	}

	@Override
	public String provideRORValue(String name) {
		if((PREFIX_VALUE + "active").equals(name)) return this.processing ? "1" : "0";
		if((PREFIX_VALUE + "progress").equals(name)) return Integer.toString((int) Math.round(this.progress * 100.0F));
		if((PREFIX_VALUE + "power").equals(name)) return Long.toString(this.power);
		if((PREFIX_VALUE + "in").equals(name)) return Integer.toString(tanks[0].getFill());
		if((PREFIX_VALUE + "out").equals(name)) return Integer.toString(tanks[1].getFill());
		if((PREFIX_VALUE + "redstone").equals(name)) return this.rsPowered ? "1" : "0";
		return null;
	}
}
