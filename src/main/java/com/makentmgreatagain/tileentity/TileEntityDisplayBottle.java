package com.makentmgreatagain.tileentity;

import java.util.ArrayList;
import java.util.List;

import com.hbm.handler.radiation.ChunkRadiationManager;
import com.makentmgreatagain.brew.BrewData;
import com.makentmgreatagain.items.ItemIndustrialBottle;

import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;
import net.minecraft.network.NetworkManager;
import net.minecraft.network.Packet;
import net.minecraft.network.play.server.S35PacketUpdateTileEntity;
import net.minecraft.tileentity.TileEntity;
import net.minecraftforge.common.util.Constants;

/**
 * 桌面 3D 展示酒瓶 TileEntity：同一格支持对称居中摆放 1~5 瓶酒（「9号套餐」因瓶身硕大独占整格，单格仅限 1 瓶）。
 */
public class TileEntityDisplayBottle extends TileEntity {

	public static final int MAX_BOTTLES = 5;
	private static final float MAX_OFFSET = 0.30F;

	private final ItemStack[] bottles = new ItemStack[MAX_BOTTLES];
	private final float[] yaws = new float[MAX_BOTTLES];
	private final float[] offX = new float[MAX_BOTTLES];
	private final float[] offZ = new float[MAX_BOTTLES];
	/** 每瓶在暗窖中自然陈化的累计刻数（兼容旧存档保留字段） */
	private final int[] cellarTicks = new int[MAX_BOTTLES];
	/** 服务端同步到客户端的环境辐射值 */
	private float syncedEnvRad = 0.0F;
	private int count = 0;
	private boolean broken = false;

	/** 判断给定酒瓶是否为「9号套餐」大烟哥超大瓶（单格独占，仅限 1 瓶）。 */
	public static boolean isBigSmokeStack(ItemStack stack) {
		if(!ItemIndustrialBottle.isFilled(stack)) return false;
		BrewData d = BrewData.fromStack(stack);
		return d != null && "9号套餐".equals(d.autoName);
	}

	public boolean hasBigSmoke() {
		for(int i = 0; i < count; i++) {
			if(isBigSmokeStack(bottles[i])) return true;
		}
		return false;
	}

	public boolean isBigSmokeAt(int idx) {
		return idx >= 0 && idx < count && isBigSmokeStack(bottles[idx]);
	}

	@Override
	public boolean shouldRenderInPass(int pass) {
		return pass == 0 || pass == 1;
	}

	/** 启用轻量级错峰更新（每 200 tick 才结算一次地下暗窖自然陈化，几乎零性能开销）。 */
	@Override
	public boolean canUpdate() {
		return true;
	}

	@Override
	public void updateEntity() {
		if(worldObj == null || worldObj.isRemote || count <= 0) return;
		long worldTime = worldObj.getTotalWorldTime();
		long hash = Math.abs((xCoord * 31L) ^ (zCoord * 17L));

		// 每 20 tick（1 秒）将桌面摆放的非盲盒放射性酒瓶向 HBM 环境辐射系统释放辐射（自然发酵/陈化已完全移至酒桶，地上酒瓶不再陈化）
		if((worldTime % 20L) == (hash % 20L)) {
			float emitRad = 0.0F;
			for(int i = 0; i < count; i++) {
				BrewData bd = getBrewDataAt(i);
				if(bd == null || bd.blindLabel) continue;
				if(bd.hazRadiation > 0.05F) {
					emitRad += bd.hazRadiation * 0.25F;
				} else if(bd.residualRad >= 5.0F) {
					emitRad += bd.residualRad * 0.04F;
				}
			}
			if(emitRad > 0.05F) {
				try {
					ChunkRadiationManager.proxy.incrementRad(worldObj, xCoord, yCoord, zCoord, Math.min(5000.0F, emitRad));
				} catch(Throwable ignored) {}
			}
		}
	}

	public int getCellarTicksAt(int idx) {
		if(idx < 0 || idx >= count) return 0;
		return cellarTicks[idx];
	}

	public float getSyncedEnvRad() {
		return syncedEnvRad;
	}

	public int getCount() {
		return count;
	}

	public ItemStack getBottleAt(int idx) {
		if(idx < 0 || idx >= count) return null;
		return bottles[idx];
	}

	public float getYawAt(int idx) {
		if(idx < 0 || idx >= count) return 0.0F;
		return yaws[idx];
	}

	public float getOffsetX(int idx) {
		if(idx < 0 || idx >= count) return 0.0F;
		return offX[idx];
	}

	public float getOffsetZ(int idx) {
		if(idx < 0 || idx >= count) return 0.0F;
		return offZ[idx];
	}

	public BrewData getBrewDataAt(int idx) {
		ItemStack st = getBottleAt(idx);
		if(!ItemIndustrialBottle.isFilled(st)) return null;
		return BrewData.fromStack(st);
	}

	public boolean tryAddBottle(ItemStack stack, float yaw) {
		return tryAddBottle(stack, yaw, 0.5F, 0.5F);
	}

	/**
	 * 按当前瓶数重新计算严格居中、对称的摆放偏移（按首瓶朝向对齐至正东南西北）：
	 * <ul>
	 *   <li>1 瓶：正中央 (0, 0)；</li>
	 *   <li>2 瓶：左右居中对称；</li>
	 *   <li>3 瓶：居中正三角形；</li>
	 *   <li>4 瓶：居中 2×2 正方形；</li>
	 *   <li>5 瓶：正中央 1 瓶 + 四角对称 4 瓶（梅花五点，互不穿模）。</li>
	 * </ul>
	 */
	private void recomputeSymmetricOffsets() {
		if(count <= 0) return;
		int q = ((Math.round(yaws[0] / 90.0F) % 4) + 4) % 4;

		float[][] local;
		switch(count) {
		case 1:
			local = new float[][] { { 0.0F, 0.0F } };
			break;
		case 2:
			local = new float[][] {
					{ -0.22F, 0.0F },
					{  0.22F, 0.0F }
			};
			break;
		case 3:
			local = new float[][] {
					{ -0.23F,  0.135F },
					{  0.23F,  0.135F },
					{  0.00F, -0.245F }
			};
			break;
		case 4:
			local = new float[][] {
					{ -0.225F, -0.225F },
					{  0.225F, -0.225F },
					{ -0.225F,  0.225F },
					{  0.225F,  0.225F }
			};
			break;
		default:
			local = new float[][] {
					{  0.000F,  0.000F },
					{ -0.285F, -0.285F },
					{  0.285F, -0.285F },
					{ -0.285F,  0.285F },
					{  0.285F,  0.285F }
			};
			break;
		}

		for(int i = 0; i < count && i < local.length; i++) {
			float lx = local[i][0];
			float lz = local[i][1];
			float rx, rz;
			switch(q) {
			case 1:  rx = -lz; rz =  lx; break;
			case 2:  rx = -lx; rz = -lz; break;
			case 3:  rx =  lz; rz = -lx; break;
			default: rx =  lx; rz =  lz; break;
			}
			offX[i] = clampOffset(rx);
			offZ[i] = clampOffset(rz);
		}
	}

	/** 摆放酒瓶：常规酒最多 5 瓶自动居中对称排布；「9号套餐」独占整格，仅可放 1 瓶。 */
	public boolean tryAddBottle(ItemStack stack, float yaw, float hitX, float hitZ) {
		if(count >= MAX_BOTTLES || stack == null) return false;
		if(hasBigSmoke()) return false;
		if(isBigSmokeStack(stack) && count > 0) return false;

		ItemStack single = stack.copy();
		single.stackSize = 1;
		bottles[count] = single;
		yaws[count] = ((yaw % 360.0F) + 360.0F) % 360.0F;
		cellarTicks[count] = 0;
		count++;
		recomputeSymmetricOffsets();
		broken = false;
		if(worldObj != null && !worldObj.isRemote) {
			try {
				syncedEnvRad = ChunkRadiationManager.proxy.getRadiation(worldObj, xCoord, yCoord, zCoord);
			} catch(Throwable ignored) {}
		}
		syncChange();
		return true;
	}

	/** 优先将最靠近右键点击位置的那一瓶未贴纸的成品酒包上空白纸套（变为无标盲盒瓶）。 */
	public boolean tryBlindBottleNear(float hitX, float hitZ) {
		if(count <= 0) return false;
		float tx = hitX - 0.5F;
		float tz = hitZ - 0.5F;
		int bestIdx = -1;
		float bestDistSq = Float.MAX_VALUE;
		BrewData bestData = null;
		for(int i = 0; i < count; i++) {
			ItemStack st = bottles[i];
			if(!ItemIndustrialBottle.isFilled(st)) continue;
			BrewData d = BrewData.fromStack(st);
			if(d == null || d.blindLabel) continue;
			float dx = offX[i] - tx;
			float dz = offZ[i] - tz;
			float d2 = dx * dx + dz * dz;
			if(d2 < bestDistSq) {
				bestDistSq = d2;
				bestIdx = i;
				bestData = d;
			}
		}
		if(bestIdx < 0 || bestData == null) return false;
		ItemStack target = bottles[bestIdx];
		bestData.blindLabel = true;
		bestData.writeToStack(target);
		// 抹去铁砧自定义命名，避免拾回后斜体标题泄露身份
		if(target.hasTagCompound() && target.stackTagCompound.hasKey("display", 10)) {
			target.stackTagCompound.getCompoundTag("display").removeTag("Name");
		}
		syncChange();
		return true;
	}

	/** 优先取下最靠近右键点击位置的那一瓶酒。 */
	public ItemStack popBottleNear(float hitX, float hitZ) {
		if(count <= 0) return null;
		float tx = hitX - 0.5F;
		float tz = hitZ - 0.5F;
		int bestIdx = count - 1;
		float bestDistSq = Float.MAX_VALUE;
		for(int i = 0; i < count; i++) {
			float dx = offX[i] - tx;
			float dz = offZ[i] - tz;
			float d2 = dx * dx + dz * dz;
			if(d2 < bestDistSq) {
				bestDistSq = d2;
				bestIdx = i;
			}
		}
		ItemStack out = bottles[bestIdx];
		for(int i = bestIdx; i < count - 1; i++) {
			bottles[i] = bottles[i + 1];
			yaws[i] = yaws[i + 1];
			offX[i] = offX[i + 1];
			offZ[i] = offZ[i + 1];
			cellarTicks[i] = cellarTicks[i + 1];
		}
		count--;
		bottles[count] = null;
		yaws[count] = 0.0F;
		offX[count] = 0.0F;
		offZ[count] = 0.0F;
		cellarTicks[count] = 0;
		recomputeSymmetricOffsets();
		syncChange();
		return out != null ? out.copy() : ItemIndustrialBottle.createEmpty(1);
	}

	public ItemStack popLastBottle() {
		return popBottleNear(0.5F, 0.5F);
	}

	private static float clampOffset(float v) {
		return v < -MAX_OFFSET ? -MAX_OFFSET : (v > MAX_OFFSET ? MAX_OFFSET : v);
	}

	public List<ItemStack> extractAllForBreak() {
		List<ItemStack> list = new ArrayList<ItemStack>(count);
		if(broken) return list;
		broken = true;
		for(int i = 0; i < count; i++) {
			if(bottles[i] != null) list.add(bottles[i].copy());
			bottles[i] = null;
		}
		count = 0;
		return list;
	}

	public int getCherenkovCount() {
		int c = 0;
		for(int i = 0; i < count; i++) {
			BrewData d = getBrewDataAt(i);
			if(d != null && d.cherenkovGlow && !d.blindLabel) c++;
		}
		return c;
	}

	private void syncChange() {
		markDirty();
		if(worldObj != null) {
			worldObj.markBlockForUpdate(xCoord, yCoord, zCoord);
			worldObj.func_147451_t(xCoord, yCoord, zCoord);
			worldObj.func_147453_f(xCoord, yCoord, zCoord, getBlockType());
		}
	}

	@Override
	public void writeToNBT(NBTTagCompound nbt) {
		super.writeToNBT(nbt);
		NBTTagList list = new NBTTagList();
		for(int i = 0; i < count; i++) {
			if(bottles[i] == null) continue;
			NBTTagCompound entry = new NBTTagCompound();
			entry.setFloat("yaw", yaws[i]);
			entry.setFloat("ox", offX[i]);
			entry.setFloat("oz", offZ[i]);
			if(cellarTicks[i] > 0) entry.setInteger("cprog", cellarTicks[i]);
			NBTTagCompound itemTag = new NBTTagCompound();
			bottles[i].writeToNBT(itemTag);
			entry.setTag("item", itemTag);
			list.appendTag(entry);
		}
		nbt.setTag("bottles", list);
		if(syncedEnvRad > 0.01F) nbt.setFloat("cEnvRad", syncedEnvRad);
	}

	@Override
	public void readFromNBT(NBTTagCompound nbt) {
		super.readFromNBT(nbt);
		syncedEnvRad = Math.max(0.0F, nbt.getFloat("cEnvRad"));
		for(int i = 0; i < MAX_BOTTLES; i++) {
			bottles[i] = null;
			yaws[i] = 0.0F;
			offX[i] = 0.0F;
			offZ[i] = 0.0F;
			cellarTicks[i] = 0;
		}
		count = 0;
		if(nbt.hasKey("bottles", Constants.NBT.TAG_LIST)) {
			NBTTagList list = nbt.getTagList("bottles", Constants.NBT.TAG_COMPOUND);
			for(int i = 0; i < list.tagCount() && count < MAX_BOTTLES; i++) {
				NBTTagCompound entry = list.getCompoundTagAt(i);
				ItemStack st = ItemStack.loadItemStackFromNBT(entry.getCompoundTag("item"));
				if(st != null) {
					bottles[count] = st;
					yaws[count] = entry.getFloat("yaw");
					cellarTicks[count] = Math.max(0, entry.getInteger("cprog"));
					count++;
				}
			}
			recomputeSymmetricOffsets();
		} else if(nbt.hasKey("bottle")) {
			// 兼容旧版单瓶存档
			ItemStack st = ItemStack.loadItemStackFromNBT(nbt.getCompoundTag("bottle"));
			if(st != null) {
				bottles[0] = st;
				yaws[0] = nbt.getFloat("facingYaw");
				offX[0] = 0.0F;
				offZ[0] = 0.0F;
				count = 1;
			}
		}
	}

	@Override
	public Packet getDescriptionPacket() {
		NBTTagCompound nbt = new NBTTagCompound();
		writeToNBT(nbt);
		return new S35PacketUpdateTileEntity(xCoord, yCoord, zCoord, 0, nbt);
	}

	@Override
	public void onDataPacket(NetworkManager net, S35PacketUpdateTileEntity packet) {
		readFromNBT(packet.func_148857_g());
		if(worldObj != null) {
			worldObj.func_147451_t(xCoord, yCoord, zCoord);
		}
	}
}
