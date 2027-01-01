package com.makentmgreatagain.tileentity;

import java.util.ArrayDeque;
import java.util.HashSet;
import java.util.List;
import java.util.Queue;
import java.util.Set;

import com.hbm.tileentity.IBufPacketReceiver;
import com.hbm.tileentity.TileEntityLoadedBase;
import com.hbm.tileentity.TilePort.PortDef;
import com.hbm.util.fauxpointtwelve.BlockPos;
import com.makentmgreatagain.blocks.BlockElectricFence;
import com.makentmgreatagain.init.ModBlocks;

import api.hbm.energymk2.IEnergyReceiverMK2;
import io.netty.buffer.ByteBuf;
import net.minecraft.block.Block;
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.AxisAlignedBB;
import net.minecraft.util.MathHelper;
import net.minecraft.world.World;
import net.minecraftforge.common.util.ForgeDirection;

/**
 * 高压电网供电柱 TileEntity：
 * <ul>
 *   <li>底部接入 HBM 电力网，支持 1~10 级电力档位（螺丝刀调节，同网全部供电柱联动同步）；</li>
 *   <li>每一级拥有不同的待机耗电、放电耗电、内部电容与直接生命值扣血伤害；</li>
 *   <li>单柱最多驱动 {@code 256} 格连通的高压电铁丝网（六向扩散，支持任意高度堆叠）；</li>
 *   <li>多柱共网时只要任意一根供电柱有电，整张电网稳定通电不闪烁；接入红石信号可单柱断电。</li>
 * </ul>
 */
public class TileEntityElectricFencePost extends TileEntityLoadedBase implements IEnergyReceiverMK2, IBufPacketReceiver {

	public static final int MIN_LEVEL = 1;
	public static final int MAX_LEVEL = 10;
	public static final int MAX_FENCE_NODES = 256;

	/** 1~10 级每 tick 待机耗电 (HE/t) */
	public static final long[] STANDBY_COSTS = {
		100L, 250L, 500L, 1_000L, 2_500L, 5_000L, 10_000L, 25_000L, 50_000L, 100_000L
	};
	/** 1~10 级每次电击放电耗电 (HE/次) */
	public static final long[] SHOCK_COSTS = {
		1_000L, 2_500L, 5_000L, 10_000L, 25_000L, 50_000L, 100_000L, 250_000L, 500_000L, 1_000_000L
	};
	/** 1~10 级内部电量上限 (HE) */
	public static final long[] MAX_POWERS = {
		100_000L, 250_000L, 500_000L, 1_000_000L, 2_500_000L, 5_000_000L, 10_000_000L, 25_000_000L, 50_000_000L, 100_000_000L
	};
	/** 1~10 级直接伤害（无视护甲与一切防御，直接扣除生命值 HP） */
	public static final float[] DIRECT_DAMAGES = {
		4.0F, 8.0F, 14.0F, 20.0F, 35.0F, 50.0F, 80.0F, 120.0F, 200.0F, 500.0F
	};

	public static int clampLevel(int level) {
		if(level < MIN_LEVEL) return MIN_LEVEL;
		if(level > MAX_LEVEL) return MAX_LEVEL;
		return level;
	}

	public static long getStandbyCost(int level) {
		return STANDBY_COSTS[clampLevel(level) - 1];
	}

	public static long getShockCost(int level) {
		return SHOCK_COSTS[clampLevel(level) - 1];
	}

	public static long getMaxPowerForLevel(int level) {
		return MAX_POWERS[clampLevel(level) - 1];
	}

	public static float getDirectDamage(int level) {
		return DIRECT_DAMAGES[clampLevel(level) - 1];
	}

	public long power = 0L;
	public int powerLevel = MIN_LEVEL;
	private boolean energized = false;
	private boolean redstoneOff = false;
	private boolean networkDirty = true;
	private int scanCooldown = 0;

	private final Set<BlockPos> linkedFences = new HashSet<BlockPos>();
	private AxisAlignedBB networkBounds = null;
	private PortDef[] powerPorts;

	private PortDef[] getPowerPorts() {
		if(powerPorts == null) {
			// 同坐标上下双方向合并进单个 PortDef，防止 DOWN 遮蔽 UP 导致顶部供电口失效
			powerPorts = new PortDef[] {
				PortDef.make(xCoord, yCoord, zCoord, ForgeDirection.DOWN, ForgeDirection.UP)
			};
		}
		return powerPorts;
	}

	@Override
	public void updateEntity() {
		if(worldObj.isRemote) return;

		this.setupPowerPorts(getPowerPorts());
		this.updatePortPIFIFO();

		long standbyCost = getStandbyCost(powerLevel);
		redstoneOff = worldObj.isBlockIndirectlyGettingPowered(xCoord, yCoord, zCoord);
		boolean nowEnergized = false;
		if(!redstoneOff && power >= standbyCost) {
			power -= standbyCost;
			nowEnergized = true;
		}

		boolean stateChanged = (nowEnergized != energized);
		energized = nowEnergized;

		int wantMeta = energized ? 1 : 0;
		if(worldObj.getBlockMetadata(xCoord, yCoord, zCoord) != wantMeta) {
			worldObj.setBlockMetadataWithNotify(xCoord, yCoord, zCoord, wantMeta, 3);
		}

		if(stateChanged) {
			networkDirty = true;
		}

		scanCooldown++;
		if(networkDirty || scanCooldown >= 40) {
			networkDirty = false;
			scanCooldown = 0;
			refreshConnectedFences();
		}

		if(energized && networkBounds != null) {
			checkEntitiesStandingOnTop();
		}

		networkPackNT(25);
	}

	/**
	 * 检测位于通电铁丝网（含 1.5 格高防翻越顶面）或通电供电柱上方的任意实体：
	 * 不走其他判定，直接抹除目标（玩家则单次致死不刷屏）。
	 */
	@SuppressWarnings("unchecked")
	private void checkEntitiesStandingOnTop() {
		List<Entity> list = worldObj.getEntitiesWithinAABB(Entity.class, networkBounds);
		if(list == null || list.isEmpty()) return;

		for(Entity entity : list) {
			if(entity == null || entity.isDead) continue;
			if(entity instanceof EntityPlayer) {
				EntityPlayer player = (EntityPlayer) entity;
				if(player.capabilities.isCreativeMode || player.deathTime > 0 || player.getHealth() <= 0.0F) continue;
			}
			if(entity.boundingBox == null) continue;

			double minY = entity.boundingBox.minY;
			int minBx = MathHelper.floor_double(entity.boundingBox.minX + 0.01D);
			int maxBx = MathHelper.floor_double(entity.boundingBox.maxX - 0.01D);
			int minBz = MathHelper.floor_double(entity.boundingBox.minZ + 0.01D);
			int maxBz = MathHelper.floor_double(entity.boundingBox.maxZ - 0.01D);

			int byPost = MathHelper.floor_double(minY - 0.05D);
			int byFenceTop = MathHelper.floor_double(minY - 0.55D);

			boolean standingOnTop = false;
			outer:
			for(int bx = minBx; bx <= maxBx; bx++) {
				for(int bz = minBz; bz <= maxBz; bz++) {
					// 1) 位于 1.0 格高的通电供电柱或通电铁丝网上方
					if(worldObj.blockExists(bx, byPost, bz)) {
						Block b1 = worldObj.getBlock(bx, byPost, bz);
						if((b1 == ModBlocks.electric_fence || b1 == ModBlocks.electric_fence_post)
								&& worldObj.getBlockMetadata(bx, byPost, bz) > 0
								&& minY >= byPost + 0.9D && minY <= byPost + 1.15D) {
							standingOnTop = true;
							break outer;
						}
					}
					// 2) 位于 1.5 格高顶层通电铁丝网上方
					if(worldObj.blockExists(bx, byFenceTop, bz)) {
						Block b2 = worldObj.getBlock(bx, byFenceTop, bz);
						if(b2 == ModBlocks.electric_fence
								&& worldObj.getBlockMetadata(bx, byFenceTop, bz) > 0
								&& minY >= byFenceTop + 1.4D && minY <= byFenceTop + 1.65D) {
							standingOnTop = true;
							break outer;
						}
					}
				}
			}

			if(standingOnTop) {
				BlockElectricFence.instantEliminate(entity, true);
			}
		}
	}

	private void refreshConnectedFences() {
		Set<BlockPos> fresh = new HashSet<BlockPos>();
		Set<TileEntityElectricFencePost> connectedPosts = new HashSet<TileEntityElectricFencePost>();
		Queue<BlockPos> queue = new ArrayDeque<BlockPos>();
		Set<BlockPos> visited = new HashSet<BlockPos>();

		BlockPos self = new BlockPos(xCoord, yCoord, zCoord);
		queue.add(self);
		visited.add(self);
		connectedPosts.add(this);

		while(!queue.isEmpty() && fresh.size() < MAX_FENCE_NODES) {
			BlockPos cur = queue.poll();
			for(ForgeDirection dir : ForgeDirection.VALID_DIRECTIONS) {
				int nx = cur.getX() + dir.offsetX;
				int ny = cur.getY() + dir.offsetY;
				int nz = cur.getZ() + dir.offsetZ;
				if(!worldObj.blockExists(nx, ny, nz)) continue;
				BlockPos np = new BlockPos(nx, ny, nz);
				if(!visited.add(np)) continue;

				Block b = worldObj.getBlock(nx, ny, nz);
				if(b == ModBlocks.electric_fence) {
					fresh.add(np);
					queue.add(np);
				} else if(b == ModBlocks.electric_fence_post) {
					TileEntity te = worldObj.getTileEntity(nx, ny, nz);
					if(te instanceof TileEntityElectricFencePost) {
						connectedPosts.add((TileEntityElectricFencePost) te);
					}
					queue.add(np);
				}
			}
		}

		// 旧集合中已脱离连通的网片：仅在确实不再连通任何通电柱时才断电，避免切分时闪烁
		for(BlockPos oldPos : linkedFences) {
			if(!fresh.contains(oldPos) && worldObj.blockExists(oldPos.getX(), oldPos.getY(), oldPos.getZ())) {
				if(worldObj.getBlock(oldPos.getX(), oldPos.getY(), oldPos.getZ()) == ModBlocks.electric_fence) {
					if(worldObj.getBlockMetadata(oldPos.getX(), oldPos.getY(), oldPos.getZ()) != 0
							&& !hasEnergizedPostNear(worldObj, oldPos.getX(), oldPos.getY(), oldPos.getZ(), null)) {
						worldObj.setBlockMetadataWithNotify(oldPos.getX(), oldPos.getY(), oldPos.getZ(), 0, 3);
					}
				}
			}
		}

		linkedFences.clear();
		linkedFences.addAll(fresh);

		// 更新整张连通电网的合并包围盒，供每 tick 顶面即死判定使用
		int minX = xCoord, maxX = xCoord;
		int minY = yCoord, maxY = yCoord;
		int minZ = zCoord, maxZ = zCoord;
		for(BlockPos fp : linkedFences) {
			if(fp.getX() < minX) minX = fp.getX();
			if(fp.getX() > maxX) maxX = fp.getX();
			if(fp.getY() < minY) minY = fp.getY();
			if(fp.getY() > maxY) maxY = fp.getY();
			if(fp.getZ() < minZ) minZ = fp.getZ();
			if(fp.getZ() > maxZ) maxZ = fp.getZ();
		}
		networkBounds = AxisAlignedBB.getBoundingBox(minX, minY + 0.85D, minZ, maxX + 1.0D, maxY + 2.0D, maxZ + 1.0D);

		// 只要连通网络中任意一根供电柱处于通电状态，整张电网就稳定保持通电（meta = 1..10），未接电柱不再把它拉灭
		int activeLevel = 0;
		for(TileEntityElectricFencePost p : connectedPosts) {
			if(p.energized) {
				activeLevel = Math.max(activeLevel, clampLevel(p.powerLevel));
			}
		}

		for(BlockPos fp : linkedFences) {
			if(!worldObj.blockExists(fp.getX(), fp.getY(), fp.getZ())) continue;
			if(worldObj.getBlock(fp.getX(), fp.getY(), fp.getZ()) != ModBlocks.electric_fence) continue;
			int curMeta = worldObj.getBlockMetadata(fp.getX(), fp.getY(), fp.getZ());
			if(curMeta != activeLevel) {
				worldObj.setBlockMetadataWithNotify(fp.getX(), fp.getY(), fp.getZ(), activeLevel, 3);
			}
		}
	}

	/** 螺丝刀调整电力等级：自动同步整张连通电网上的所有供电柱 */
	public int propagatePowerLevel(int newLevel) {
		int clamped = clampLevel(newLevel);
		Queue<BlockPos> queue = new ArrayDeque<BlockPos>();
		Set<BlockPos> visited = new HashSet<BlockPos>();
		BlockPos start = new BlockPos(xCoord, yCoord, zCoord);
		queue.add(start);
		visited.add(start);

		int updatedPosts = 0;
		int steps = 0;
		while(!queue.isEmpty() && steps < MAX_FENCE_NODES * 4) {
			BlockPos cur = queue.poll();
			steps++;
			if(worldObj.getBlock(cur.getX(), cur.getY(), cur.getZ()) == ModBlocks.electric_fence_post) {
				TileEntity te = worldObj.getTileEntity(cur.getX(), cur.getY(), cur.getZ());
				if(te instanceof TileEntityElectricFencePost) {
					TileEntityElectricFencePost p = (TileEntityElectricFencePost) te;
					p.applyPowerLevelLocal(clamped);
					updatedPosts++;
				}
			}
			for(ForgeDirection dir : ForgeDirection.VALID_DIRECTIONS) {
				int nx = cur.getX() + dir.offsetX;
				int ny = cur.getY() + dir.offsetY;
				int nz = cur.getZ() + dir.offsetZ;
				if(!worldObj.blockExists(nx, ny, nz)) continue;
				BlockPos np = new BlockPos(nx, ny, nz);
				if(!visited.add(np)) continue;

				Block b = worldObj.getBlock(nx, ny, nz);
				if(b == ModBlocks.electric_fence || b == ModBlocks.electric_fence_post) {
					queue.add(np);
				}
			}
		}
		return updatedPosts;
	}

	private void applyPowerLevelLocal(int level) {
		this.powerLevel = clampLevel(level);
		long cap = getMaxPowerForLevel(this.powerLevel);
		if(this.power > cap) {
			this.power = cap;
		}
		this.networkDirty = true;
		this.markDirty();
	}

	/** 新放置供电柱时，若已连通现有电网则自动继承其电力等级 */
	public void syncLevelFromNetwork() {
		Queue<BlockPos> queue = new ArrayDeque<BlockPos>();
		Set<BlockPos> visited = new HashSet<BlockPos>();
		BlockPos start = new BlockPos(xCoord, yCoord, zCoord);
		queue.add(start);
		visited.add(start);

		int steps = 0;
		while(!queue.isEmpty() && steps < MAX_FENCE_NODES + 32) {
			BlockPos cur = queue.poll();
			steps++;
			for(ForgeDirection dir : ForgeDirection.VALID_DIRECTIONS) {
				int nx = cur.getX() + dir.offsetX;
				int ny = cur.getY() + dir.offsetY;
				int nz = cur.getZ() + dir.offsetZ;
				if(!worldObj.blockExists(nx, ny, nz)) continue;
				BlockPos np = new BlockPos(nx, ny, nz);
				if(!visited.add(np)) continue;

				Block b = worldObj.getBlock(nx, ny, nz);
				if(b == ModBlocks.electric_fence) {
					queue.add(np);
				} else if(b == ModBlocks.electric_fence_post) {
					TileEntity te = worldObj.getTileEntity(nx, ny, nz);
					if(te instanceof TileEntityElectricFencePost && te != this) {
						applyPowerLevelLocal(((TileEntityElectricFencePost) te).powerLevel);
						return;
					}
					queue.add(np);
				}
			}
		}
	}

	/** 柱子被破坏时：若连通网中仍有其他通电柱则仅通知刷新，否则复位网片为未通电 */
	public void deenergizeOwned() {
		BlockPos self = new BlockPos(xCoord, yCoord, zCoord);
		boolean anotherPowered = hasEnergizedPostNear(worldObj, xCoord, yCoord, zCoord, self);
		if(anotherPowered) {
			notifyNetworkDirty(worldObj, xCoord, yCoord, zCoord);
		} else {
			for(BlockPos fp : linkedFences) {
				if(!worldObj.blockExists(fp.getX(), fp.getY(), fp.getZ())) continue;
				if(worldObj.getBlock(fp.getX(), fp.getY(), fp.getZ()) == ModBlocks.electric_fence) {
					worldObj.setBlockMetadataWithNotify(fp.getX(), fp.getY(), fp.getZ(), 0, 3);
				}
			}
		}
		linkedFences.clear();
	}

	private static boolean hasEnergizedPostNear(World world, int sx, int sy, int sz, BlockPos exclude) {
		Queue<BlockPos> queue = new ArrayDeque<BlockPos>();
		Set<BlockPos> visited = new HashSet<BlockPos>();
		BlockPos start = new BlockPos(sx, sy, sz);
		queue.add(start);
		visited.add(start);

		int steps = 0;
		while(!queue.isEmpty() && steps < MAX_FENCE_NODES + 32) {
			BlockPos cur = queue.poll();
			steps++;
			for(ForgeDirection dir : ForgeDirection.VALID_DIRECTIONS) {
				int nx = cur.getX() + dir.offsetX;
				int ny = cur.getY() + dir.offsetY;
				int nz = cur.getZ() + dir.offsetZ;
				if(!world.blockExists(nx, ny, nz)) continue;
				BlockPos np = new BlockPos(nx, ny, nz);
				if(!visited.add(np)) continue;

				Block b = world.getBlock(nx, ny, nz);
				if(b == ModBlocks.electric_fence) {
					queue.add(np);
				} else if(b == ModBlocks.electric_fence_post) {
					if(exclude == null || !exclude.equals(np)) {
						TileEntity te = world.getTileEntity(nx, ny, nz);
						if(te instanceof TileEntityElectricFencePost && ((TileEntityElectricFencePost) te).energized) {
							return true;
						}
					}
					queue.add(np);
				}
			}
		}
		return false;
	}

	/** 网片被放置或破坏时通知连通范围内所有供电柱立即重算 */
	public static void notifyNetworkDirty(World world, int sx, int sy, int sz) {
		Queue<BlockPos> queue = new ArrayDeque<BlockPos>();
		Set<BlockPos> visited = new HashSet<BlockPos>();
		BlockPos start = new BlockPos(sx, sy, sz);
		queue.add(start);
		visited.add(start);

		int steps = 0;
		while(!queue.isEmpty() && steps < MAX_FENCE_NODES + 32) {
			BlockPos cur = queue.poll();
			steps++;
			for(ForgeDirection dir : ForgeDirection.VALID_DIRECTIONS) {
				int nx = cur.getX() + dir.offsetX;
				int ny = cur.getY() + dir.offsetY;
				int nz = cur.getZ() + dir.offsetZ;
				if(!world.blockExists(nx, ny, nz)) continue;
				BlockPos np = new BlockPos(nx, ny, nz);
				if(!visited.add(np)) continue;

				Block b = world.getBlock(nx, ny, nz);
				if(b == ModBlocks.electric_fence) {
					queue.add(np);
				} else if(b == ModBlocks.electric_fence_post) {
					TileEntity te = world.getTileEntity(nx, ny, nz);
					if(te instanceof TileEntityElectricFencePost) {
						((TileEntityElectricFencePost) te).networkDirty = true;
					}
					queue.add(np);
				}
			}
		}
	}

	/** 生物触碰通电网片时，寻找连通的一根带电供电柱扣除对应等级的放电耗电 */
	public static boolean consumeShockPowerNear(World world, int sx, int sy, int sz, int level) {
		long shockCost = getShockCost(level);
		Queue<BlockPos> queue = new ArrayDeque<BlockPos>();
		Set<BlockPos> visited = new HashSet<BlockPos>();
		BlockPos start = new BlockPos(sx, sy, sz);
		queue.add(start);
		visited.add(start);

		int steps = 0;
		while(!queue.isEmpty() && steps < MAX_FENCE_NODES + 32) {
			BlockPos cur = queue.poll();
			steps++;
			for(ForgeDirection dir : ForgeDirection.VALID_DIRECTIONS) {
				int nx = cur.getX() + dir.offsetX;
				int ny = cur.getY() + dir.offsetY;
				int nz = cur.getZ() + dir.offsetZ;
				if(!world.blockExists(nx, ny, nz)) continue;
				BlockPos np = new BlockPos(nx, ny, nz);
				if(!visited.add(np)) continue;

				Block b = world.getBlock(nx, ny, nz);
				if(b == ModBlocks.electric_fence) {
					queue.add(np);
				} else if(b == ModBlocks.electric_fence_post) {
					TileEntity te = world.getTileEntity(nx, ny, nz);
					if(te instanceof TileEntityElectricFencePost) {
						TileEntityElectricFencePost post = (TileEntityElectricFencePost) te;
						if(post.energized && post.power >= shockCost) {
							post.power -= shockCost;
							post.markDirty();
							return true;
						}
					}
					queue.add(np);
				}
			}
		}
		return false;
	}

	public boolean isEnergized() { return energized; }
	public boolean isRedstoneDisabled() { return redstoneOff; }
	public int getConnectedFenceCount() { return linkedFences.size(); }
	public int getPowerLevel() { return clampLevel(powerLevel); }

	@Override public boolean canConnect(ForgeDirection dir) { return dir == ForgeDirection.DOWN || dir == ForgeDirection.UP; }
	@Override public long getPower() { return power; }
	@Override public void setPower(long power) { this.power = Math.max(0L, Math.min(getMaxPower(), power)); }
	@Override public long getMaxPower() { return getMaxPowerForLevel(powerLevel); }

	@Override
	public void serialize(ByteBuf buf) {
		buf.writeLong(this.power);
		buf.writeByte(clampLevel(this.powerLevel));
	}

	@Override
	public void deserialize(ByteBuf buf) {
		this.power = buf.readLong();
		this.powerLevel = clampLevel(buf.readByte());
	}

	@Override
	public void readFromNBT(NBTTagCompound nbt) {
		super.readFromNBT(nbt);
		powerLevel = nbt.hasKey("powerLevel") ? clampLevel(nbt.getInteger("powerLevel")) : MIN_LEVEL;
		power = Math.max(0L, Math.min(getMaxPower(), nbt.getLong("power")));
		energized = nbt.getBoolean("energized");
		networkDirty = true;
	}

	@Override
	public void writeToNBT(NBTTagCompound nbt) {
		super.writeToNBT(nbt);
		nbt.setInteger("powerLevel", clampLevel(powerLevel));
		nbt.setLong("power", power);
		nbt.setBoolean("energized", energized);
	}
}
