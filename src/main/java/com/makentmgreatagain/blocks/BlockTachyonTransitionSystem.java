package com.makentmgreatagain.blocks;

import java.util.ArrayList;
import java.util.List;

import com.hbm.blocks.BlockDummyable;
import com.hbm.blocks.ITooltipProvider;
import com.hbm.tileentity.TileEntityProxyCombo;
import com.makentmgreatagain.MakeNTMGreatAgain;
import com.makentmgreatagain.tileentity.TileEntityTachyonTransitionSystem;

import cpw.mods.fml.common.network.internal.FMLNetworkHandler;
import net.minecraft.block.material.Material;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemStack;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.world.World;
import net.minecraftforge.common.util.ForgeDirection;

/**
 * 快子诱导核跃迁系统（Tachyon-Induced Nuclear Transition System，7×5×7 大型多方块机器）。
 *
 * <p>尺寸 {@code {6, 0, 2, 2, 3, 3}}、核心偏移 {@code 2}：长 7 格（左右各 3）、宽 5 格（前后各 2）、高 7 格。</p>
 * <p>全部 10 个接口均位于 {@code y = 0} 原版催化重整风格 1 格高底座四周，与地面/底座齐平不向外凸出，
 * 可直接接入 HBM 电力、流体管道与物品物流（本阶段仅完成结构、模型、渲染与接口骨架，不含 GUI 与运行逻辑）。</p>
 */
public class BlockTachyonTransitionSystem extends BlockDummyable implements ITooltipProvider {

	public BlockTachyonTransitionSystem() {
		super(Material.iron);
		setHardness(6.0F);
		setResistance(20.0F);
		setStepSound(soundTypeMetal);
	}

	@Override
	public TileEntity createNewTileEntity(World world, int meta) {
		if(meta >= 12) return new TileEntityTachyonTransitionSystem();
		if(meta >= 6) return new TileEntityProxyCombo().inventory().power().fluid();
		return null;
	}

	/** {上, 下, 朝向+, 朝向-, 左, 右} → 长7 × 宽5 × 高7 */
	@Override
	public int[] getDimensions() {
		return new int[] { 6, 0, 2, 2, 3, 3 };
	}

	@Override
	public int getOffset() {
		return 2;
	}

	/**
	 * 返回相对核心的 10 个齐平地面接口偏移：{dx, dy, dz, 连接方向 ordinal}。
	 * 全部位于 y=0 底座外沿（前/后各 3 个在 X=-2,0,+2；左/右各 2 个在 Z=-1,+1），不突出于 7×5 足迹。
	 */
	public static List<int[]> getPortOffsets(ForgeDirection dir) {
		ForgeDirection rot = dir.getRotation(ForgeDirection.DOWN);
		List<int[]> ports = new ArrayList<int[]>();

		// 前后两面（dir- / dir+）：各 3 个齐平接口（X = -2, 0, +2；Z = ±2；y = 0）
		for(int sideX : new int[] { -2, 0, 2 }) {
			int sx = rot.offsetX * sideX;
			int sz = rot.offsetZ * sideX;
			ports.add(new int[] { sx - dir.offsetX * 2, 0, sz - dir.offsetZ * 2, dir.getOpposite().ordinal() });
			ports.add(new int[] { sx + dir.offsetX * 2, 0, sz + dir.offsetZ * 2, dir.ordinal() });
		}

		// 左右两端面（rot+ / rot-）：各 2 个齐平接口（X = ±3；Z = ±1；y = 0）
		for(int sideZ : new int[] { -1, 1 }) {
			int fx = dir.offsetX * sideZ;
			int fz = dir.offsetZ * sideZ;
			ports.add(new int[] { rot.offsetX * 3 + fx, 0, rot.offsetZ * 3 + fz, rot.ordinal() });
			ports.add(new int[] { -rot.offsetX * 3 + fx, 0, -rot.offsetZ * 3 + fz, rot.getOpposite().ordinal() });
		}

		return ports;
	}

	@Override
	public int[][] getAllPorts(ForgeDirection dir) {
		List<int[]> offsets = getPortOffsets(dir);
		int[][] ports = new int[offsets.size()][4];
		for(int i = 0; i < offsets.size(); i++) {
			int[] p = offsets.get(i);
			ports[i][0] = p[0] - dir.offsetX * getOffset();
			ports[i][1] = p[1];
			ports[i][2] = p[2] - dir.offsetZ * getOffset();
			ports[i][3] = p[3];
		}
		return ports;
	}

	@Override
	public void fillSpace(World world, int x, int y, int z, ForgeDirection dir, int o) {
		super.fillSpace(world, x, y, z, dir, o);
		for(int[] port : getAllPorts(dir)) {
			this.makeExtra(world, x + port[0], y + port[1], z + port[2]);
		}
	}

	@Override
	public boolean onBlockActivated(World world, int x, int y, int z, EntityPlayer player, int side, float hitX, float hitY, float hitZ) {
		if(world.isRemote) return true;
		if(player.isSneaking()) return false;

		int[] pos = this.findCore(world, x, y, z);
		if(pos == null) return false;
		if(!(world.getTileEntity(pos[0], pos[1], pos[2]) instanceof TileEntityTachyonTransitionSystem)) return false;

		FMLNetworkHandler.openGui(player, MakeNTMGreatAgain.instance,
				MakeNTMGreatAgain.GUI_TACHYON_TRANSITION_SYSTEM, world, pos[0], pos[1], pos[2]);
		return true;
	}

	@Override
	@SuppressWarnings("rawtypes")
	public void addInformation(ItemStack stack, EntityPlayer player, List list, boolean ext) {
		this.addStandardInfo(stack, player, list, ext);
	}
}
