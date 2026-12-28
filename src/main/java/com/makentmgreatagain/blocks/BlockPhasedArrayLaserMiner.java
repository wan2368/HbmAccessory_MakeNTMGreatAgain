package com.makentmgreatagain.blocks;

import java.util.ArrayList;
import java.util.List;

import com.hbm.blocks.BlockDummyable;
import com.hbm.blocks.ILookOverlay;
import com.hbm.blocks.ITooltipProvider;
import com.hbm.tileentity.TileEntityProxyCombo;
import com.hbm.util.BobMathUtil;
import com.hbm.util.i18n.I18nUtil;
import com.makentmgreatagain.MakeNTMGreatAgain;
import com.makentmgreatagain.tileentity.TileEntityPhasedArrayLaserMiner;

import cpw.mods.fml.common.network.internal.FMLNetworkHandler;
import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import net.minecraft.block.material.Material;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemStack;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.AxisAlignedBB;
import net.minecraft.util.EnumChatFormatting;
import net.minecraft.world.World;
import net.minecraftforge.client.event.RenderGameOverlayEvent.Pre;
import net.minecraftforge.common.util.ForgeDirection;

/**
 * 相控阵激光采矿机（Phased Array Laser Miner，7×4×7 多方块机器）。
 *
 * <p>尺寸 {@code {3, 0, 3, 3, 3, 3}}、核心偏移 {@code 3}：长 7 格、宽 7 格、高 4 格。</p>
 * <p>基准坐标系（{@code dir == WEST, rot == NORTH}，与 OBJ 原始坐标一致）下共 5 个外沿 1×1×1 接口（{@code y = 0}）：</p>
 * <ul>
 *   <li>{@code (0, 0, -3)} 朝 {@code NORTH}</li>
 *   <li>{@code (3, 0, 0)} 朝 {@code EAST}</li>
 *   <li>{@code (-3, 0, 0)} 朝 {@code WEST}</li>
 *   <li>{@code (-2, 0, 3)} 朝 {@code SOUTH}</li>
 *   <li>{@code (2, 0, 3)} 朝 {@code SOUTH}</li>
 * </ul>
 */
public class BlockPhasedArrayLaserMiner extends BlockDummyable implements ITooltipProvider, ILookOverlay {

	/** 基准坐标系（dir == WEST, rot == NORTH）下的 5 个外沿端口：{dx, dy, dz, ForgeDirection ordinal} */
	private static final int[][] BASE_PORTS = new int[][] {
		{  0, 0, -3, ForgeDirection.NORTH.ordinal() },
		{  3, 0,  0, ForgeDirection.EAST.ordinal() },
		{ -3, 0,  0, ForgeDirection.WEST.ordinal() },
		{ -2, 0,  3, ForgeDirection.SOUTH.ordinal() },
		{  2, 0,  3, ForgeDirection.SOUTH.ordinal() }
	};

	public BlockPhasedArrayLaserMiner() {
		super(Material.iron);
		setHardness(5.0F);
		setResistance(20.0F);
		setStepSound(soundTypeMetal);

		// ==================== 精细碰撞箱（基准坐标系：与 OBJ 原始坐标一致，dir == WEST, rot == NORTH） ====================
		// 1. 底座主体（按 Frame_Monocoque 真实轮廓拆块，完整让出南侧阶梯状草地敞口通道）
		this.bounding.add(AxisAlignedBB.getBoundingBox(-3.25D, 0.00D, -3.25D,  3.25D, 0.25D,  1.688D)); // 后段与井口主底盘
		this.bounding.add(AxisAlignedBB.getBoundingBox(-3.25D, 0.00D,  1.688D, -0.938D, 0.25D, 2.750D)); // 左前翼中段
		this.bounding.add(AxisAlignedBB.getBoundingBox( 0.938D, 0.00D,  1.688D,  3.25D, 0.25D, 2.750D)); // 右前翼中段
		this.bounding.add(AxisAlignedBB.getBoundingBox(-3.25D, 0.00D,  2.750D, -1.500D, 0.25D, 3.25D)); // 左前翼外段
		this.bounding.add(AxisAlignedBB.getBoundingBox( 1.500D, 0.00D,  2.750D,  3.25D, 0.25D, 3.25D)); // 右前翼外段

		// 2. 5 个外沿 1×1×1 端口方块（与 BASE_PORTS 完全重合）
		this.bounding.add(AxisAlignedBB.getBoundingBox(-0.50D, 0.00D, -3.50D,  0.50D, 1.00D, -2.50D)); // NORTH (0, 0, -3)
		this.bounding.add(AxisAlignedBB.getBoundingBox( 2.50D, 0.00D, -0.50D,  3.50D, 1.00D,  0.50D)); // EAST  (3, 0, 0)
		this.bounding.add(AxisAlignedBB.getBoundingBox(-3.50D, 0.00D, -0.50D, -2.50D, 1.00D,  0.50D)); // WEST  (-3, 0, 0)
		this.bounding.add(AxisAlignedBB.getBoundingBox(-2.50D, 0.00D,  2.50D, -1.50D, 1.00D,  3.50D)); // SOUTH (-2, 0, 3)
		this.bounding.add(AxisAlignedBB.getBoundingBox( 1.50D, 0.00D,  2.50D,  2.50D, 1.00D,  3.50D)); // SOUTH (2, 0, 3)

		// 3. 左侧桅杆（B_mast_K07）
		this.bounding.add(AxisAlignedBB.getBoundingBox(-3.03D, 0.25D, -1.13D, -1.34D, 3.50D,  1.13D));

		// 4. 左前电气柜（B_electrical）
		this.bounding.add(AxisAlignedBB.getBoundingBox(-3.16D, 0.25D,  0.66D, -0.97D, 2.38D,  2.78D));

		// 5. 左后脉冲电容组（Pulse_Capacitors）
		this.bounding.add(AxisAlignedBB.getBoundingBox(-3.07D, 0.25D, -2.55D, -0.54D, 2.78D, -1.28D));

		// 6. 右侧立柱框架、顶梁与通风口（R_01_Posts / R_04_Beam / R_06_Vent）
		this.bounding.add(AxisAlignedBB.getBoundingBox( 1.40D, 0.25D, -1.07D,  2.97D, 3.44D,  1.13D));
		this.bounding.add(AxisAlignedBB.getBoundingBox( 0.94D, 2.88D, -0.97D,  3.11D, 3.63D,  0.97D));
		this.bounding.add(AxisAlignedBB.getBoundingBox( 1.53D, 3.63D, -0.84D,  2.84D, 4.00D,  0.84D));

		// 7. 右前高电源支腿（B_FairedPowerLeg 前段）与右后矮服务箱（B_FairedPowerLeg 后段）
		this.bounding.add(AxisAlignedBB.getBoundingBox( 1.52D, 0.25D,  1.17D,  2.96D, 3.12D,  2.75D));
		this.bounding.add(AxisAlignedBB.getBoundingBox( 1.52D, 0.25D, -2.00D,  2.94D, 1.11D, -1.13D));

		// 8. 右后充电变压器（Charging_Transformer）与后侧低矮服务管箱（Rear_Service）
		this.bounding.add(AxisAlignedBB.getBoundingBox( 0.27D, 0.25D, -1.99D,  1.56D, 1.67D, -1.23D));
		this.bounding.add(AxisAlignedBB.getBoundingBox(-0.54D, 0.25D, -2.86D,  2.57D, 1.00D, -1.24D));

		// 9. 顶部悬臂吊架与绞盘（B_derrick_jib / Jib_Reinforcement / B_Winch_*）
		this.bounding.add(AxisAlignedBB.getBoundingBox(-3.31D, 2.16D, -1.04D,  1.54D, 3.63D,  1.04D));
		this.bounding.add(AxisAlignedBB.getBoundingBox(-0.94D, 3.63D, -0.44D,  0.69D, 4.00D,  0.25D));

		// 10. 中心光学井
		this.bounding.add(AxisAlignedBB.getBoundingBox(-0.50D, 0.25D, -0.50D,  0.50D, 2.81D,  0.50D));
	}

	@Override
	public boolean useDetailedHitbox() {
		return true;
	}

	@Override
	public TileEntity createNewTileEntity(World world, int meta) {
		if(meta >= 12) return new TileEntityPhasedArrayLaserMiner();
		if(meta >= 6) return new TileEntityProxyCombo().inventory().power().fluid();
		return null;
	}

	/** {上, 下, 朝向+, 朝向-, 左, 右} → 7×4×7 */
	@Override
	public int[] getDimensions() {
		return new int[] { 3, 0, 3, 3, 3, 3 };
	}

	@Override
	public int getOffset() {
		return 3;
	}

	/**
	 * 返回相对核心的 5 个外沿端口偏移：{dx, dy, dz, ForgeDirection ordinal}。
	 * 旋转规律与 {@link BlockDummyable#getAABBRotationOffset} 及渲染器完全一致。
	 */
	public static List<int[]> getPortOffsets(ForgeDirection dir) {
		ForgeDirection rot = dir.getRotation(ForgeDirection.UP);
		List<int[]> ports = new ArrayList<int[]>(BASE_PORTS.length);

		for(int[] base : BASE_PORTS) {
			int bx = base[0];
			int by = base[1];
			int bz = base[2];
			ForgeDirection bdir = ForgeDirection.getOrientation(base[3]);

			int dx = bx;
			int dz = bz;
			ForgeDirection outDir = bdir;

			if(rot == ForgeDirection.EAST) {
				// dir == NORTH: (x, z) -> (-z, x)
				dx = -bz;
				dz = bx;
				outDir = rotateDirCW(bdir);
			} else if(rot == ForgeDirection.SOUTH) {
				// dir == EAST: (x, z) -> (-x, -z)
				dx = -bx;
				dz = -bz;
				outDir = bdir.getOpposite();
			} else if(rot == ForgeDirection.WEST) {
				// dir == SOUTH: (x, z) -> (z, -x)
				dx = bz;
				dz = -bx;
				outDir = rotateDirCCW(bdir);
			}

			ports.add(new int[] { dx, by, dz, outDir.ordinal() });
		}

		return ports;
	}

	private static ForgeDirection rotateDirCW(ForgeDirection d) {
		switch(d) {
		case NORTH: return ForgeDirection.EAST;
		case EAST:  return ForgeDirection.SOUTH;
		case SOUTH: return ForgeDirection.WEST;
		case WEST:  return ForgeDirection.NORTH;
		default:    return d;
		}
	}

	private static ForgeDirection rotateDirCCW(ForgeDirection d) {
		switch(d) {
		case NORTH: return ForgeDirection.WEST;
		case WEST:  return ForgeDirection.SOUTH;
		case SOUTH: return ForgeDirection.EAST;
		case EAST:  return ForgeDirection.NORTH;
		default:    return d;
		}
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
		if(player != null && player.isSneaking()) {
			return false;
		}
		if(world.isRemote) {
			return true;
		}
		int[] pos = this.findCore(world, x, y, z);
		if(pos == null) return false;
		FMLNetworkHandler.openGui(player, MakeNTMGreatAgain.instance, MakeNTMGreatAgain.GUI_PHASED_ARRAY_LASER_MINER, world, pos[0], pos[1], pos[2]);
		return true;
	}

	@Override
	@SuppressWarnings("rawtypes")
	public void addInformation(ItemStack stack, EntityPlayer player, List list, boolean ext) {
		this.addStandardInfo(stack, player, list, ext);
	}

	@Override
	@SideOnly(Side.CLIENT)
	public void printHook(Pre event, World world, int x, int y, int z) {
		int[] pos = this.findCore(world, x, y, z);
		if(pos == null) return;
		TileEntity te = world.getTileEntity(pos[0], pos[1], pos[2]);
		if(!(te instanceof TileEntityPhasedArrayLaserMiner)) return;
		TileEntityPhasedArrayLaserMiner miner = (TileEntityPhasedArrayLaserMiner) te;

		List<String> text = new ArrayList<String>();
		text.add(EnumChatFormatting.AQUA + I18nUtil.resolveKey(miner.getStatusLangKey())
				+ EnumChatFormatting.GRAY + " | Y=" + miner.currentY + " | R=" + miner.getMaxRadius());
		text.add(EnumChatFormatting.GREEN + BobMathUtil.getShortNumber(miner.power)
				+ " / " + BobMathUtil.getShortNumber(miner.getMaxPower()) + " HE");
		text.add(EnumChatFormatting.BLUE + I18nUtil.resolveKey(miner.tanks[0].getTankType().getUnlocalizedName())
				+ ": " + miner.tanks[0].getFill() + "/" + miner.tanks[0].getMaxFill() + " mB");
		text.add(EnumChatFormatting.WHITE + I18nUtil.resolveKey(miner.tanks[1].getTankType().getUnlocalizedName())
				+ ": " + miner.tanks[1].getFill() + "/" + miner.tanks[1].getMaxFill() + " mB");
		ILookOverlay.printGeneric(event, I18nUtil.resolveKey(this.getUnlocalizedName() + ".name"), 0xFFFF00, 0x404000, text);
	}
}
