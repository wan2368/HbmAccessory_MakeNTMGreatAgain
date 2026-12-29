package com.makentmgreatagain.corebound;

import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.world.World;
import net.minecraft.world.WorldSavedData;

/**
 * 「落日七号（Corebound）」存档级持久化元数据（记录初始母舰是否已生成，确保绝不重复重建）。
 */
public class CoreboundWorldData extends WorldSavedData {

	private static final String DATA_NAME = "mnga_corebound_world";

	public boolean sunset7Built = false;

	public CoreboundWorldData() {
		super(DATA_NAME);
	}

	public CoreboundWorldData(String name) {
		super(name);
	}

	public static CoreboundWorldData get(World world) {
		if(world == null || world.mapStorage == null) return null;
		CoreboundWorldData data = (CoreboundWorldData) world.mapStorage.loadData(CoreboundWorldData.class, DATA_NAME);
		if(data == null) {
			data = new CoreboundWorldData();
			world.mapStorage.setData(DATA_NAME, data);
		}
		return data;
	}

	@Override
	public void readFromNBT(NBTTagCompound nbt) {
		this.sunset7Built = nbt.getBoolean("sunset7Built");
	}

	@Override
	public void writeToNBT(NBTTagCompound nbt) {
		nbt.setBoolean("sunset7Built", this.sunset7Built);
	}
}
