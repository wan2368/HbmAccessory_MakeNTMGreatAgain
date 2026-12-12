package com.makentmgreatagain.europa;

import java.util.List;

import com.makentmgreatagain.MakeNTMGreatAgain;
import com.makentmgreatagain.ModCreativeTabs;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import net.minecraft.block.Block;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.util.EnumChatFormatting;
import net.minecraft.util.MathHelper;
import net.minecraft.util.MovingObjectPosition;
import net.minecraft.util.StatCollector;
import net.minecraft.util.Vec3;
import net.minecraft.world.World;

/**
 * 「耐酸气垫船」物品：右键酸腐核海水、普通水面或陆地甲板即可部署 {@link EntityAcidHoverboat}。
 */
public class ItemAcidHoverboat extends Item {

	public ItemAcidHoverboat() {
		setUnlocalizedName("acid_hoverboat");
		setTextureName(MakeNTMGreatAgain.MODID + ":acid_hoverboat");
		setCreativeTab(ModCreativeTabs.TAB_GEAR);
		setMaxStackSize(1);
	}

	@Override
	public ItemStack onItemRightClick(ItemStack stack, World world, EntityPlayer player) {
		float pitch = player.prevRotationPitch + (player.rotationPitch - player.prevRotationPitch);
		float yaw = player.prevRotationYaw + (player.rotationYaw - player.prevRotationYaw);
		double px = player.prevPosX + (player.posX - player.prevPosX);
		double py = player.prevPosY + (player.posY - player.prevPosY) + 1.62D - (double) player.yOffset;
		double pz = player.prevPosZ + (player.posZ - player.prevPosZ);
		Vec3 start = Vec3.createVectorHelper(px, py, pz);

		float cosYaw = MathHelper.cos(-yaw * 0.017453292F - (float) Math.PI);
		float sinYaw = MathHelper.sin(-yaw * 0.017453292F - (float) Math.PI);
		float cosPitch = -MathHelper.cos(-pitch * 0.017453292F);
		float sinPitch = MathHelper.sin(-pitch * 0.017453292F);
		Vec3 end = start.addVector((double) (sinYaw * cosPitch) * 5.0D, (double) sinPitch * 5.0D, (double) (cosYaw * cosPitch) * 5.0D);

		// 最后一个参数 true：允许射线直接命中酸腐核海水与水面方块
		MovingObjectPosition hit = world.rayTraceBlocks(start, end, true);
		if(hit == null || hit.typeOfHit != MovingObjectPosition.MovingObjectType.BLOCK) {
			return stack;
		}

		int bx = hit.blockX;
		int by = hit.blockY;
		int bz = hit.blockZ;
		Block hitBlock = world.getBlock(bx, by, bz);
		double spawnY = (hitBlock != null && hitBlock.getMaterial() != null && hitBlock.getMaterial().isLiquid())
				? (by + 1.15D)
				: (by + 1.05D);

		if(!world.isRemote) {
			EntityAcidHoverboat boat = new EntityAcidHoverboat(world, bx + 0.5D, spawnY, bz + 0.5D);
			boat.rotationYaw = ((MathHelper.floor_double((double) (player.rotationYaw * 4.0F / 360.0F) + 0.5D) & 3) - 1) * 90.0F;
			boat.rotationYaw = player.rotationYaw;
			if(world.getCollidingBoundingBoxes(boat, boat.boundingBox.expand(-0.1D, -0.1D, -0.1D)).isEmpty()) {
				world.spawnEntityInWorld(boat);
				world.playSoundAtEntity(boat, "random.pop", 0.8F, 0.85F);
				if(!player.capabilities.isCreativeMode) {
					stack.stackSize--;
				}
			}
		}
		return stack;
	}

	@Override
	@SideOnly(Side.CLIENT)
	@SuppressWarnings({ "rawtypes", "unchecked" })
	public void addInformation(ItemStack stack, EntityPlayer player, List list, boolean ext) {
		list.add(EnumChatFormatting.GRAY + StatCollector.translateToLocal("item.acid_hoverboat.desc1"));
	}
}
