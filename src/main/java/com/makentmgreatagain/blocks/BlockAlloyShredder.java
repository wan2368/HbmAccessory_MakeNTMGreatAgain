package com.makentmgreatagain.blocks;

import java.util.List;

import com.makentmgreatagain.util.AddonRedstoneHelper;

import com.hbm.blocks.BlockDummyable;
import com.hbm.tileentity.TileEntityProxyCombo;
import com.makentmgreatagain.MakeNTMGreatAgain;
import com.makentmgreatagain.render.IconSub;
import com.makentmgreatagain.tileentity.TileEntityAlloyShredder;

import cpw.mods.fml.common.network.internal.FMLNetworkHandler;
import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import net.minecraft.block.Block;
import net.minecraft.block.material.Material;
import net.minecraft.client.renderer.texture.IIconRegister;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.item.EntityItem;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.AxisAlignedBB;
import net.minecraft.util.IIcon;
import net.minecraft.world.IBlockAccess;
import net.minecraft.world.World;
import net.minecraftforge.common.util.ForgeDirection;

public class BlockAlloyShredder extends BlockDummyable {

	@SideOnly(Side.CLIENT)
	private IIcon iconTop;
	@SideOnly(Side.CLIENT)
	private IIcon iconTopSlow;     // 运转动画（基础转速 frametime=3）
	@SideOnly(Side.CLIENT)
	private IIcon iconTopFast;     // 运转动画（1/2 级速度升级 frametime=2）
	@SideOnly(Side.CLIENT)
	private IIcon iconTopTurbo;    // 运转动画（3 级速度升级 frametime=1）
	@SideOnly(Side.CLIENT)
	private IIcon iconBottom;
	@SideOnly(Side.CLIENT)
	private IIcon iconSideUpper;   // 所有侧面上半
	@SideOnly(Side.CLIENT)
	private IIcon iconLowerA;      // 前/后 下半（side_down）
	@SideOnly(Side.CLIENT)
	private IIcon iconLowerB;      // 左/右 下半（side2_down）
	/** 顶/底 32×32 大图切成的 2×2 个 16×16 子块：[row][col]，row0=上排（必须在 registerBlockIcons 中初始化，避免服务端构造器触发 NoSuchFieldError） */
	@SideOnly(Side.CLIENT)
	private IIcon[] iconTopSub;
	@SideOnly(Side.CLIENT)
	private IIcon[] iconTopSlowSub;
	@SideOnly(Side.CLIENT)
	private IIcon[] iconTopFastSub;
	@SideOnly(Side.CLIENT)
	private IIcon[] iconTopTurboSub;
	@SideOnly(Side.CLIENT)
	private IIcon[] iconBottomSub;

	public BlockAlloyShredder() {
		super(Material.iron);
	}

	@Override
	public TileEntity createNewTileEntity(World world, int meta) {
		// 照搬电池座：核心 >=12；端口格(6~11)挂三重代理
		if(meta >= 12) return new TileEntityAlloyShredder();
		if(meta >= 6) return new TileEntityProxyCombo().inventory().power().conductor();
		return null;
	}
	@Override
	public int[] getDimensions() {
		return new int[] {1, 0, 1, 0, 1, 0};
	}

	@Override
	public int getOffset() {
		return 0;
	}
	
	@Override
	public int[][] getAllPorts(ForgeDirection dir) {
		return rotatePorts(new int[][] {
			{1, 0, 0, ForgeDirection.SOUTH.ordinal()},
			{0, 0, 0, ForgeDirection.SOUTH.ordinal()},
			{0, 0, -1, ForgeDirection.NORTH.ordinal()},
			{1, 0, -1, ForgeDirection.NORTH.ordinal()},
			{1, 0, 0, ForgeDirection.EAST.ordinal()},
			{1, 0, -1, ForgeDirection.EAST.ordinal()},
			{0, 0, 0, ForgeDirection.WEST.ordinal()},
			{0, 0, -1, ForgeDirection.WEST.ordinal()}
		}, dir);
	}

	@Override
	protected void fillSpace(World world, int x, int y, int z, ForgeDirection dir, int o) {
		super.fillSpace(world, x, y, z, dir, o);

		for(int[] offset : getAllPorts(dir)) {
			this.makeExtra(world, x + offset[0], y + offset[1], z + offset[2]);
		}
	}
	@Override
	public int getRenderType() { return 0; }
	@Override
	public boolean isOpaqueCube() { return true; }
	@Override
	public boolean renderAsNormalBlock() { return true; }
	/** 禁止 EntityPlayerSP.pushOutOfBlocks 在玩家下陷进上层刀槽 >0.5 格时把玩家横向暴力弹出 */
	@Override
	public boolean isNormalCube() { return false; }
	@Override
	public boolean isNormalCube(IBlockAccess world, int x, int y, int z) { return false; }

	/**
	 * 动态凹槽碰撞箱（服务端/客户端基于同步的 {@code clientIntakeReady} 与双端一致的 {@code entity.height} 严格对齐）：
	 * <ul>
	 *   <li>注意：1.7.10 客户端 {@code EntityClientPlayerMP.getEyeHeight()} 返回 0.12F 而非 1.62F，
	 *       因此必须使用双端完全一致的 {@code entity.height} 计算下陷深度，避免客户端几乎不下陷；</li>
	 *   <li>玩家/人形怪（height≈1.8）可一路平缓下陷 1.28 格至胸口/下巴高度（眼睛仍高出顶面 0.34 格，零卡墙黑屏窒息），
	 *       矮小生物按身高自动收浅；四周 0.1875 格红色金属边框全高封堵，外面走过不穿模、陷进去后逃不出。</li>
	 * </ul>
	 */
	@Override
	@SuppressWarnings({ "rawtypes", "unchecked" })
	public void addCollisionBoxesToList(World world, int x, int y, int z, AxisAlignedBB mask, List list, Entity entity) {
		if(entity instanceof EntityLivingBase
				&& !entity.isDead
				&& ((EntityLivingBase) entity).getHealth() > 0.0F
				&& !(entity instanceof EntityPlayer && ((EntityPlayer) entity).capabilities.isCreativeMode)) {
			int[] core = this.findCore(world, x, y, z);
			if(core != null && (y == core[1] || y == core[1] + 1)) {
				TileEntity te = world.getTileEntity(core[0], core[1], core[2]);
				if(te instanceof TileEntityAlloyShredder && ((TileEntityAlloyShredder) te).clientIntakeReady) {
					int coreMeta = world.getBlockMetadata(core[0], core[1], core[2]);
					if(coreMeta >= 12) {
						ForgeDirection dir = ForgeDirection.getOrientation(coreMeta - 10);
						ForgeDirection rot = dir.getRotation(ForgeDirection.UP);
						int x2 = core[0] - dir.offsetX, z2 = core[2] - dir.offsetZ;
						int x3 = core[0] + rot.offsetX, z3 = core[2] + rot.offsetZ;
						int x4 = x2 + rot.offsetX,     z4 = z2 + rot.offsetZ;
						int minX = Math.min(Math.min(core[0], x2), Math.min(x3, x4));
						int minZ = Math.min(Math.min(core[2], z2), Math.min(z3, z4));
						int dx = x - minX;
						int dz = z - minZ;
						if(dx >= 0 && dx <= 1 && dz >= 0 && dz <= 1) {
							// 严格用双端一致的 entity.height：玩家(1.8) -> 1.28 格（眼高仍高出顶面 0.34 格），蜘蛛(0.9) -> 0.515 格
							double maxSink = Math.max(0.15D, Math.min(1.28D, (double) entity.height * 0.85D - 0.25D));
							double floorY = (core[1] + 2.0D) - maxSink;

							// 若当前层完全在底板以下（例如矮怪仅陷上层，本层是下层），保持整块实心
							if(floorY >= y + 1.0D) {
								super.addCollisionBoxesToList(world, x, y, z, mask, list, entity);
								return;
							}
							// 当前层包含底板时，铺设下沉底板
							if(floorY > y) {
								addBoxIfIntersects(AxisAlignedBB.getBoundingBox(x, y, z, x + 1.0D, floorY, z + 1.0D), mask, list);
							}
							// 四周 0.1875 格红色外框全高挡墙（外部走过严密实体，槽内防横向逃逸）
							double rim = 0.1875D;
							if(dx == 0) addBoxIfIntersects(AxisAlignedBB.getBoundingBox(x, y, z, x + rim, y + 1.0D, z + 1.0D), mask, list);
							if(dx == 1) addBoxIfIntersects(AxisAlignedBB.getBoundingBox(x + 1.0D - rim, y, z, x + 1.0D, y + 1.0D, z + 1.0D), mask, list);
							if(dz == 0) addBoxIfIntersects(AxisAlignedBB.getBoundingBox(x, y, z, x + 1.0D, y + 1.0D, z + rim), mask, list);
							if(dz == 1) addBoxIfIntersects(AxisAlignedBB.getBoundingBox(x, y, z + 1.0D - rim, x + 1.0D, y + 1.0D, z + 1.0D), mask, list);
							return;
						}
					}
				}
			}
		}
		super.addCollisionBoxesToList(world, x, y, z, mask, list, entity);
	}

	@SuppressWarnings({ "rawtypes", "unchecked" })
	private static void addBoxIfIntersects(AxisAlignedBB box, AxisAlignedBB mask, List list) {
		if(mask == null || mask.intersectsWith(box)) {
			list.add(box);
		}
	}

	@Override
	@SideOnly(Side.CLIENT)
	public void registerBlockIcons(IIconRegister reg) {
		this.iconTop = reg.registerIcon("makentmgreatagain:machines/machine_advanced_shredder_top_alt");
		this.iconTopSlow = reg.registerIcon("makentmgreatagain:machines/machine_advanced_shredder_top_alt_an");
		this.iconTopFast = reg.registerIcon("makentmgreatagain:machines/machine_advanced_shredder_top_alt_an_fast");
		this.iconTopTurbo = reg.registerIcon("makentmgreatagain:machines/machine_advanced_shredder_top_alt_an_turbo");
		this.iconBottom = reg.registerIcon("makentmgreatagain:machines/machine_advanced_shredder_bottom");
		this.iconSideUpper = reg.registerIcon("makentmgreatagain:machines/machine_advanced_shredder_side_top");
		this.iconLowerA = reg.registerIcon("makentmgreatagain:machines/machine_advanced_shredder_side_down");
		this.iconLowerB = reg.registerIcon("makentmgreatagain:machines/machine_advanced_shredder_side2_down");
		
		this.iconTopSub = new IIcon[4];
		this.iconTopSlowSub = new IIcon[4];
		this.iconTopFastSub = new IIcon[4];
		this.iconTopTurboSub = new IIcon[4];
		this.iconBottomSub = new IIcon[4];
		for(int i = 0; i < 4; i++) {
			this.iconTopSub[i]      = new IconSub(this.iconTop,      i % 2, i / 2, TOP_FLIP_U[i], TOP_FLIP_V[i]);
			this.iconTopSlowSub[i]  = new IconSub(this.iconTopSlow,  i % 2, i / 2, TOP_FLIP_U[i], TOP_FLIP_V[i]);
			this.iconTopFastSub[i]  = new IconSub(this.iconTopFast,  i % 2, i / 2, TOP_FLIP_U[i], TOP_FLIP_V[i]);
			this.iconTopTurboSub[i] = new IconSub(this.iconTopTurbo, i % 2, i / 2, TOP_FLIP_U[i], TOP_FLIP_V[i]);
			this.iconBottomSub[i]   = new IconSub(this.iconBottom,   i % 2, i / 2, BOT_FLIP_U[i], BOT_FLIP_V[i]);
		}
	}
	
	private static final boolean[] TOP_FLIP_U = {false, false, false, false};
	private static final boolean[] TOP_FLIP_V = {false, false, false, false};
	private static final boolean[] BOT_FLIP_U = {false, false, false, false};
	private static final boolean[] BOT_FLIP_V = {false, false, false, false};

	/** 物品/无世界上下文时的兜底 */
	@Override
	@SideOnly(Side.CLIENT)
	public IIcon getIcon(int side, int meta) {
		if(side == 0) return this.iconBottom;
		if(side == 1) return this.iconTop;
		return this.iconSideUpper;
	}

	@Override
	@SideOnly(Side.CLIENT)
	public IIcon getIcon(IBlockAccess world, int x, int y, int z, int side) {

		int[] core = this.findCore(world, x, y, z);
		if(core == null) return this.iconSideUpper;

		int coreMeta = world.getBlockMetadata(core[0], core[1], core[2]);
		if(coreMeta < 12) return this.iconSideUpper;

		ForgeDirection dir = ForgeDirection.getOrientation(coreMeta - 10);   // 核心朝向（侧面分区用）
		ForgeDirection rot = dir.getRotation(ForgeDirection.UP);              // 机器局部"右"

		int fx = x - core[0];
		int fz = z - core[2];
		boolean upper = (y > core[1]);

		// ==== 顶/底：世界轴向定象限，图案固定 ====
		// 2×2 占地四角的 x/z 最小值 = 西北角；cellX∈{0,1} 向东，cellZ∈{0,1} 向南
		int x2 = core[0] - dir.offsetX, z2 = core[2] - dir.offsetZ;   // 核心"后"侧格
		int x3 = core[0] + rot.offsetX, z3 = core[2] + rot.offsetZ;   // 核心"右"侧格
		int x4 = x2 + rot.offsetX,     z4 = z2 + rot.offsetZ;         // 对角格
		int minX = Math.min(Math.min(core[0], x2), Math.min(x3, x4));
		int minZ = Math.min(Math.min(core[2], z2), Math.min(z3, z4));
		int dx = x - minX;
		int dz = z - minZ;
		byte speedMode = 0;
		if(side == 1) {
			TileEntity coreTe = world.getTileEntity(core[0], core[1], core[2]);
			if(coreTe instanceof TileEntityAlloyShredder) {
				speedMode = ((TileEntityAlloyShredder) coreTe).clientSpeedMode;
			}
		}

		// 本世界可能存在旧版结构残留（占地角点集不同），象限越界时回退整图，防崩溃
		if(dx < 0 || dz < 0 || dx > 1 || dz > 1) {
			if(side == 1) {
				switch(speedMode) {
					case 1: return this.iconTopSlow;
					case 2: return this.iconTopFast;
					case 3: return this.iconTopTurbo;
					default: return this.iconTop;
				}
			}
			if(side == 0) return this.iconBottom;
		} else {
			int cell = dz * 2 + dx;   // 0=西北 1=东北 2=西南 3=东南（世界轴向，固定）
			if(side == 1) {
				switch(speedMode) {
					case 1: return this.iconTopSlowSub[cell];
					case 2: return this.iconTopFastSub[cell];
					case 3: return this.iconTopTurboSub[cell];
					default: return this.iconTopSub[cell];
				}
			}
			if(side == 0) return this.iconBottomSub[cell];
		}

		// ==== 侧面：机器局部系 ====
		ForgeDirection s = ForgeDirection.getOrientation(side);
		int sf = s.offsetX * dir.offsetX + s.offsetZ * dir.offsetZ;   // 面朝向：±1=前/后
		int sr = s.offsetX * rot.offsetX + s.offsetZ * rot.offsetZ;   // 面朝向：±1=左/右

		if(upper) return this.iconSideUpper;
		if(sf != 0) return this.iconLowerA;   // 前/后 下半
		if(sr != 0) return this.iconLowerB;   // 左/右 下半
		return this.iconLowerB;
	}

	@Override
	public boolean onBlockActivated(World world, int x, int y, int z, EntityPlayer player, int side, float hitX, float hitY, float hitZ) {
		if(world.isRemote) {
			return true;
		} else if(!player.isSneaking()) {
			int[] pos = this.findCore(world, x, y, z);
			if(pos == null) return false;
			FMLNetworkHandler.openGui(player, MakeNTMGreatAgain.instance, MakeNTMGreatAgain.GUI_ALLOY_SHREDDER, world, pos[0], pos[1], pos[2]);
			return true;
		} else {
			return true;
		}
	}
	@Override
	public void breakBlock(World world, int x, int y, int z, Block b, int meta) {

		if(!world.isRemote) {
			int[] core = findCore(world, x, y, z);
			if(core != null) {
				TileEntity te = world.getTileEntity(core[0], core[1], core[2]);
				if(te instanceof TileEntityAlloyShredder) {
					TileEntityAlloyShredder shredder = (TileEntityAlloyShredder) te;
					for(int i = 0; i < shredder.getSizeInventory(); i++) {
						ItemStack stack = shredder.getStackInSlot(i);
						if(stack != null) {
							dropStack(world, core[0], core[1], core[2], stack);
							shredder.setInventorySlotContents(i, null);
						}
					}
				}
			}
		}

		super.breakBlock(world, x, y, z, b, meta);
	}
	private void dropStack(World world, int x, int y, int z, ItemStack stack) {
		float f = world.rand.nextFloat() * 0.8F + 0.1F;
		float f1 = world.rand.nextFloat() * 0.8F + 0.1F;
		float f2 = world.rand.nextFloat() * 0.8F + 0.1F;

		while(stack.stackSize > 0) {
			int j1 = world.rand.nextInt(21) + 10;
			if(j1 > stack.stackSize) j1 = stack.stackSize;

			stack.stackSize -= j1;
			EntityItem ent = new EntityItem(world, x + f, y + f1, z + f2, new ItemStack(stack.getItem(), j1, stack.getItemDamage()));
			if(stack.hasTagCompound()) {
				ent.getEntityItem().setTagCompound((NBTTagCompound) stack.getTagCompound().copy());
			}
			ent.motionX = world.rand.nextGaussian() * 0.05;
			ent.motionY = world.rand.nextGaussian() * 0.05 + 0.2;
			ent.motionZ = world.rand.nextGaussian() * 0.05;
			world.spawnEntityInWorld(ent);
		}
	}

	@Override
	public boolean hasComparatorInputOverride() {
		return true;
	}

	@Override
	public int getComparatorInputOverride(World world, int x, int y, int z, int side) {
		return AddonRedstoneHelper.readDummyableComparator(world, x, y, z, TileEntityAlloyShredder.class, new AddonRedstoneHelper.ComparatorReader() {
			@Override
			public int read(TileEntity core) {
				return ((TileEntityAlloyShredder) core).getComparatorValue();
			}
		});
	}
}
