package com.makentmgreatagain.tileentity;

import java.util.ArrayList;
import java.util.List;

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
 * 桌面 3D 展示酒瓶 TileEntity：同一格桌面支持最多错落摆放 4 瓶酒，每瓶完整保留酒标 NBT 与独立朝向。
 */
public class TileEntityDisplayBottle extends TileEntity {

	public static final int MAX_BOTTLES = 4;
	private static final float MAX_OFFSET = 0.295F;
	/** 放大后酒瓶直径约 0.392 格；最小中心距 0.405 格确保瓶壁之间留出缝隙、绝不重叠穿模 */
	private static final float MIN_SEPARATION = 0.405F;

	private final ItemStack[] bottles = new ItemStack[MAX_BOTTLES];
	private final float[] yaws = new float[MAX_BOTTLES];
	private final float[] offX = new float[MAX_BOTTLES];
	private final float[] offZ = new float[MAX_BOTTLES];
	private int count = 0;
	private boolean broken = false;

	/** 纯展示方块无需每 tick 更新，零服务器性能占用。 */
	@Override
	public boolean canUpdate() {
		return false;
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

	/** 严格占位判定：检查候选落点是否与同格已有酒瓶发生半径重叠。 */
	private boolean isSpotFree(float ox, float oz) {
		float minSq = MIN_SEPARATION * MIN_SEPARATION;
		for(int i = 0; i < count; i++) {
			float dx = ox - offX[i];
			float dz = oz - offZ[i];
			if(dx * dx + dz * dz < minSq) return false;
		}
		return true;
	}

	/** 按玩家点击落点自由摆放酒瓶，带严格占位防重叠判定（若位置放不下则拒绝放置，绝不穿模）。 */
	public boolean tryAddBottle(ItemStack stack, float yaw, float hitX, float hitZ) {
		if(count >= MAX_BOTTLES || stack == null) return false;

		float ox = clampOffset(hitX - 0.5F);
		float oz = clampOffset(hitZ - 0.5F);
		float finalYaw = yaw;
		if(worldObj != null) {
			float jx = clampOffset(ox + (worldObj.rand.nextFloat() - 0.5F) * 0.05F);
			float jz = clampOffset(oz + (worldObj.rand.nextFloat() - 0.5F) * 0.05F);
			if(isSpotFree(jx, jz)) {
				ox = jx;
				oz = jz;
			}
			finalYaw = ((yaw + (worldObj.rand.nextFloat() - 0.5F) * 18.0F) % 360.0F + 360.0F) % 360.0F;
		}

		// 若点击点略微擦到已有酒瓶边缘，允许小幅自然让位（最多 6 步推离）；仍不满足最小间距则判定占位失败
		if(!isSpotFree(ox, oz)) {
			for(int iter = 0; iter < 6; iter++) {
				boolean pushed = false;
				for(int i = 0; i < count; i++) {
					float dx = ox - offX[i];
					float dz = oz - offZ[i];
					float distSq = dx * dx + dz * dz;
					if(distSq < MIN_SEPARATION * MIN_SEPARATION) {
						float dist = (float) Math.sqrt(distSq);
						if(dist < 0.001F) {
							double angle = (count * 2.1D) + (worldObj != null ? worldObj.rand.nextDouble() * 1.2D : 0.0D);
							dx = (float) Math.cos(angle);
							dz = (float) Math.sin(angle);
							dist = 1.0F;
						}
						float push = (MIN_SEPARATION - dist) + 0.01F;
						ox = clampOffset(ox + (dx / dist) * push);
						oz = clampOffset(oz + (dz / dist) * push);
						pushed = true;
					}
				}
				if(!pushed) break;
			}
			if(!isSpotFree(ox, oz)) {
				return false;
			}
		}

		ItemStack single = stack.copy();
		single.stackSize = 1;
		bottles[count] = single;
		yaws[count] = finalYaw;
		offX[count] = ox;
		offZ[count] = oz;
		count++;
		broken = false;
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
		}
		count--;
		bottles[count] = null;
		yaws[count] = 0.0F;
		offX[count] = 0.0F;
		offZ[count] = 0.0F;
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
			if(d != null && d.cherenkovGlow) c++;
		}
		return c;
	}

	private void syncChange() {
		markDirty();
		if(worldObj != null) {
			worldObj.markBlockForUpdate(xCoord, yCoord, zCoord);
			worldObj.func_147451_t(xCoord, yCoord, zCoord);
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
			NBTTagCompound itemTag = new NBTTagCompound();
			bottles[i].writeToNBT(itemTag);
			entry.setTag("item", itemTag);
			list.appendTag(entry);
		}
		nbt.setTag("bottles", list);
	}

	@Override
	public void readFromNBT(NBTTagCompound nbt) {
		super.readFromNBT(nbt);
		for(int i = 0; i < MAX_BOTTLES; i++) {
			bottles[i] = null;
			yaws[i] = 0.0F;
			offX[i] = 0.0F;
			offZ[i] = 0.0F;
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
					if(entry.hasKey("ox") && entry.hasKey("oz")) {
						offX[count] = clampOffset(entry.getFloat("ox"));
						offZ[count] = clampOffset(entry.getFloat("oz"));
					} else {
						// 兼容旧版未保存偏移的存档
						float angle = count * 1.57F;
						offX[count] = count == 0 ? 0.0F : (float) Math.cos(angle) * 0.22F;
						offZ[count] = count == 0 ? 0.0F : (float) Math.sin(angle) * 0.22F;
					}
					count++;
				}
			}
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
