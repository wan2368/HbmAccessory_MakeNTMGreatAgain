package com.makentmgreatagain.tileentity;

import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.Vec3;
import net.minecraft.world.World;
import net.minecraft.world.WorldSavedData;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;

/**
 * 维度级持久化投送中继节点拓扑表（存储于 perWorldStorage）：
 * - 仅记录中继节点的静态坐标、光学核心坐标与单跳半径（32 / 128 格）；
 * - 中间中继节点所在区块卸载时保留记录，使发送端与接收端在各自强加载时可直接穿越未加载中继区正常传输，绝不强制加载任何中间区块；
 * - 节点被破坏（breakBlock）或所在区块重载后核验不存在时自动剔除。
 */
public class DeliveryRelaySavedData extends WorldSavedData {

	public static final String DATA_NAME = "mnga_delivery_relays";

	public static final class RelayRecord {
		public final int x, y, z;
		public final double coreX, coreY, coreZ;
		public final double hopRange;

		public RelayRecord(int x, int y, int z, double coreX, double coreY, double coreZ, double hopRange) {
			this.x = x;
			this.y = y;
			this.z = z;
			this.coreX = coreX;
			this.coreY = coreY;
			this.coreZ = coreZ;
			this.hopRange = hopRange;
		}

		public Vec3 getCoreVec() {
			return Vec3.createVectorHelper(coreX, coreY, coreZ);
		}
	}

	private final Map<String, RelayRecord> records = new HashMap<String, RelayRecord>();

	public DeliveryRelaySavedData() {
		super(DATA_NAME);
	}

	public DeliveryRelaySavedData(String name) {
		super(name);
	}

	public static DeliveryRelaySavedData get(World world) {
		if(world == null || world.isRemote || world.perWorldStorage == null) return null;
		DeliveryRelaySavedData data = (DeliveryRelaySavedData) world.perWorldStorage.loadData(DeliveryRelaySavedData.class, DATA_NAME);
		if(data == null) {
			data = new DeliveryRelaySavedData(DATA_NAME);
			world.perWorldStorage.setData(DATA_NAME, data);
		}
		return data;
	}

	private static String keyOf(int x, int y, int z) {
		return x + "," + y + "," + z;
	}

	public boolean putRelay(TileEntityDeliveryRelay relay) {
		if(relay == null) return false;
		Vec3 core = relay.getCoreWorldPos();
		double range = relay.getHopRange();
		String key = keyOf(relay.xCoord, relay.yCoord, relay.zCoord);
		RelayRecord old = records.get(key);
		if(old != null
				&& Math.abs(old.coreX - core.xCoord) < 1e-4
				&& Math.abs(old.coreY - core.yCoord) < 1e-4
				&& Math.abs(old.coreZ - core.zCoord) < 1e-4
				&& Math.abs(old.hopRange - range) < 1e-4) {
			return false;
		}
		records.put(key, new RelayRecord(relay.xCoord, relay.yCoord, relay.zCoord, core.xCoord, core.yCoord, core.zCoord, range));
		markDirty();
		return true;
	}

	public boolean removeRelay(int x, int y, int z) {
		if(records.remove(keyOf(x, y, z)) != null) {
			markDirty();
			return true;
		}
		return false;
	}

	/** 区块重新加载时核验该区块内已记录的中继是否仍然存在，自动清理被爆炸/指令清除的陈旧记录。 */
	public boolean reconcileChunk(World world, int chunkX, int chunkZ) {
		boolean changed = false;
		Iterator<Map.Entry<String, RelayRecord>> it = records.entrySet().iterator();
		while(it.hasNext()) {
			RelayRecord r = it.next().getValue();
			if((r.x >> 4) == chunkX && (r.z >> 4) == chunkZ) {
				TileEntity te = world.getTileEntity(r.x, r.y, r.z);
				if(!(te instanceof TileEntityDeliveryRelay) || te.isInvalid()) {
					it.remove();
					changed = true;
				}
			}
		}
		if(changed) markDirty();
		return changed;
	}

	public List<RelayRecord> getAllRecords() {
		return new ArrayList<RelayRecord>(records.values());
	}

	@Override
	public void readFromNBT(NBTTagCompound nbt) {
		records.clear();
		NBTTagList list = nbt.getTagList("relays", 10);
		for(int i = 0; i < list.tagCount(); i++) {
			NBTTagCompound c = list.getCompoundTagAt(i);
			int x = c.getInteger("x");
			int y = c.getInteger("y");
			int z = c.getInteger("z");
			double cx = c.getDouble("cx");
			double cy = c.getDouble("cy");
			double cz = c.getDouble("cz");
			double range = c.hasKey("r") ? c.getDouble("r") : DeliveryRelayNetwork.HOP_RANGE;
			records.put(keyOf(x, y, z), new RelayRecord(x, y, z, cx, cy, cz, range));
		}
	}

	@Override
	public void writeToNBT(NBTTagCompound nbt) {
		NBTTagList list = new NBTTagList();
		for(RelayRecord r : records.values()) {
			NBTTagCompound c = new NBTTagCompound();
			c.setInteger("x", r.x);
			c.setInteger("y", r.y);
			c.setInteger("z", r.z);
			c.setDouble("cx", r.coreX);
			c.setDouble("cy", r.coreY);
			c.setDouble("cz", r.coreZ);
			c.setDouble("r", r.hopRange);
			list.appendTag(c);
		}
		nbt.setTag("relays", list);
	}
}
