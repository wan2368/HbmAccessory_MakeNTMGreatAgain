package com.makentmgreatagain.hook;

import com.hbm.tileentity.machine.TileEntityMachineShredder;
import com.makentmgreatagain.init.ModItems;
import com.makentmgreatagain.tileentity.TileEntityAlloyShredder;

import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import cpw.mods.fml.common.gameevent.TickEvent;
import cpw.mods.fml.common.gameevent.TickEvent.Phase;
import net.minecraft.item.ItemStack;
import net.minecraft.server.MinecraftServer;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.world.World;

/**
 * 高级合金刀片磨损耗尽后自动变为"损坏刀片"（scrap_blades_alloy_reborn）。
 *
 * <p>方案 A：不改 HBM 任何代码，用服务端 tick 轮询。</p>
 *
 * <p>HBM 粉碎机原生只做 setItemDamage(+1)，磨完仍留在槽里显示为损坏状态，
 * 没有"自动变成另一个物品"的钩子。这里每服务器 tick 扫一遍所有粉碎机：
 * 若刀片槽(27/28)里是高级合金刀片且耐久已归零（damage >= maxDamage），
 * 就用 setInventorySlotContents 把它替换成 scrap_blades_alloy_reborn，
 * 该物品没有耐久、是普通物品（粉碎机不再把它当刀片），玩家取出后可直接熔炼回锭。</p>
 *
 * <p>性能：每 {@link #SCAN_INTERVAL} tick 遍历一次世界已加载的 TileEntity 并 instanceof 判断，
 * 命中才做物品比对。</p>
 */
public class ShredderBladeHandler {

	/** 扫描间隔（tick）：loadedTileEntityList 在大工厂世界动辄上万 TE，每 tick 全扫不值得 */
	private static final int SCAN_INTERVAL = 40;

	private int tickCounter;

	@SubscribeEvent
	public void onServerTick(TickEvent.ServerTickEvent event) {
		if (event.phase != Phase.END) return;
		if (ModItems.blades_alloy_reborn == null || ModItems.scrap_blades_alloy_reborn == null) return;

		// 降频扫描：刀片磨完晚换 2 秒没有游戏性影响，全量扫 TE 列表的代价却是每 tick 的
		if (++tickCounter % SCAN_INTERVAL != 0) return;

		MinecraftServer server = MinecraftServer.getServer();
		if (server == null) return;

		for (World world : server.worldServers) {
			if (world == null) continue;
			checkWorld(world);
		}
	}

	private void checkWorld(World world) {
		// 优先按在线玩家周围 ±6 区块的 chunkTileEntityMap 扫描（零全图 toArray 拷贝）；每 5 轮（200 tick）兜底索引扫一次区块加载区
		boolean fullSweep = (tickCounter % (SCAN_INTERVAL * 5)) == 0;
		if(!fullSweep) {
			if(world.playerEntities == null || world.playerEntities.isEmpty()) return;
			java.util.HashSet<Long> visited = new java.util.HashSet<Long>();
			for(int p = 0; p < world.playerEntities.size(); p++) {
				Object po = world.playerEntities.get(p);
				if(!(po instanceof net.minecraft.entity.player.EntityPlayer)) continue;
				net.minecraft.entity.player.EntityPlayer pl = (net.minecraft.entity.player.EntityPlayer) po;
				int pcx = ((int) Math.floor(pl.posX)) >> 4;
				int pcz = ((int) Math.floor(pl.posZ)) >> 4;
				for(int dx = -6; dx <= 6; dx++) {
					for(int dz = -6; dz <= 6; dz++) {
						int cx = pcx + dx;
						int cz = pcz + dz;
						long key = (((long) cx) << 32) | (cz & 0xFFFFFFFFL);
						if(!visited.add(key)) continue;
						if(!world.blockExists(cx << 4, 64, cz << 4)) continue;
						net.minecraft.world.chunk.Chunk ch = world.getChunkFromChunkCoords(cx, cz);
						if(ch == null || ch.chunkTileEntityMap == null || ch.chunkTileEntityMap.isEmpty()) continue;
						for(Object o : ch.chunkTileEntityMap.values()) {
							checkSingleTile(o);
						}
					}
				}
			}
			return;
		}
		java.util.List list = world.loadedTileEntityList;
		if(list == null || list.isEmpty()) return;
		for(int i = 0; i < list.size(); i++) {
			checkSingleTile(list.get(i));
		}
	}

	private void checkSingleTile(Object o) {
		if (!(o instanceof TileEntity)) return;
		TileEntity te = (TileEntity) o;
		if (te.isInvalid()) return;

		// 原版 HBM 粉碎机：槽 27~28
		if (te instanceof TileEntityMachineShredder) {
			TileEntityMachineShredder shredder = (TileEntityMachineShredder) te;
			for (int slot = 27; slot <= 28; slot++) {
				convertIfBroken(shredder, slot);
			}
		}
		// 附属高级粉碎机：槽 15~18
		else if (te instanceof TileEntityAlloyShredder) {
			TileEntityAlloyShredder shredder = (TileEntityAlloyShredder) te;
			for (int slot = TileEntityAlloyShredder.SLOT_BLADE_START; slot <= TileEntityAlloyShredder.SLOT_BLADE_END; slot++) {
				convertIfBroken(shredder, slot);
			}
		}
	}

	/** 槽里是完好高级合金刀片且耐久耗尽 -> 原地替换为损坏刀片 */
	private void convertIfBroken(net.minecraft.inventory.IInventory inv, int slot) {
		ItemStack stack = inv.getStackInSlot(slot);
		if (stack == null) return;
		if (stack.getItem() != ModItems.blades_alloy_reborn) return;
		if (stack.getItemDamage() >= stack.getMaxDamage()) {
			inv.setInventorySlotContents(slot, new ItemStack(ModItems.scrap_blades_alloy_reborn, 1));
			if (inv instanceof TileEntity) ((TileEntity) inv).markDirty();
		}
	}
}
