package com.makentmgreatagain.client;

import com.makentmgreatagain.corebound.CoreboundBlocks;
import com.makentmgreatagain.corebound.CoreboundMode;

import cpw.mods.fml.common.eventhandler.EventPriority;
import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import net.minecraft.block.Block;
import net.minecraft.block.material.Material;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.ActiveRenderInfo;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.potion.Potion;
import net.minecraft.world.World;
import net.minecraftforge.client.event.EntityViewRenderEvent.FogColors;
import net.minecraftforge.client.event.EntityViewRenderEvent.FogDensity;
import net.minecraftforge.client.event.RenderBlockOverlayEvent;

@SideOnly(Side.CLIENT)
public final class NeutrinoLavaVision {

	private static boolean isActive(EntityLivingBase view) {
		Minecraft mc = Minecraft.getMinecraft();
		return mc.thePlayer != null && view == mc.thePlayer && view == mc.renderViewEntity
				&& mc.gameSettings.thirdPersonView == 0 && NeutrinoNightVision.isActive(mc.thePlayer);
	}

	/** 落日七号熔融铁镍海（含旧档落日七号岩浆海）高密度金属屏蔽视线，中微子眼镜不可透视。 */
	private static boolean isBlockedIronNickelSea(World world, Block block) {
		if(block == null) return false;
		if(CoreboundBlocks.iron_nickel_fluid != null && block == CoreboundBlocks.iron_nickel_fluid) {
			return true;
		}
		return world != null && CoreboundMode.isCoreboundWorld(world) && block.getMaterial() == Material.lava;
	}

	@SubscribeEvent(priority = EventPriority.LOWEST, receiveCanceled = true)
	public void onFogDensity(FogDensity event) {
		if(event.block == null || event.block.getMaterial() != Material.lava || !isActive(event.entity)
				|| event.entity.isPotionActive(Potion.blindness)) return;
		if(isBlockedIronNickelSea(event.entity.worldObj, event.block)) return;

		// Forge skips vanilla's density branch when canceled. Set the mode explicitly
		// so the result does not depend on the previous frame or HBM's soot fog.
		ClientFogCompat.setLinearFog(12F, 48F);
		event.density = 0.02F;
		event.setCanceled(true);
	}

	@SubscribeEvent(priority = EventPriority.LOWEST)
	public void onFogColors(FogColors event) {
		if(event.block == null || event.block.getMaterial() != Material.lava || !isActive(event.entity)
				|| event.entity.isPotionActive(Potion.blindness)) return;
		if(isBlockedIronNickelSea(event.entity.worldObj, event.block)) return;

		event.red = 0.65F;
		event.green = 0.32F;
		event.blue = 0.16F;
	}

	@SubscribeEvent
	public void onFireOverlay(RenderBlockOverlayEvent event) {
		if(event.overlayType != RenderBlockOverlayEvent.OverlayType.FIRE || !isActive(event.player)) return;

		// Use the same camera/flowing liquid check as vanilla fog. Only remove the
		// first-person overlay while submerged; the player still burns and takes damage.
		Block viewBlock = ActiveRenderInfo.getBlockAtEntityViewpoint(event.player.worldObj, event.player,
				event.renderPartialTicks);
		if(viewBlock != null && viewBlock.getMaterial() == Material.lava
				&& !isBlockedIronNickelSea(event.player.worldObj, viewBlock)) {
			event.setCanceled(true);
		}
	}
}
