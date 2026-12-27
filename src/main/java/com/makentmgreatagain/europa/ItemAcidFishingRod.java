package com.makentmgreatagain.europa;

import java.util.List;

import com.makentmgreatagain.MakeNTMGreatAgain;
import com.makentmgreatagain.ModCreativeTabs;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import net.minecraft.client.renderer.texture.IIconRegister;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.projectile.EntityFishHook;
import net.minecraft.item.ItemFishingRod;
import net.minecraft.item.ItemStack;
import net.minecraft.util.EnumChatFormatting;
import net.minecraft.util.IIcon;
import net.minecraft.util.StatCollector;
import net.minecraft.world.World;
import net.minecraft.world.WorldServer;

/**
 * 欧罗巴专属「耐酸钓竿」(Acid-Proof Fishing Rod)：
 * <ul>
 *   <li>在普通水体中与原版钓竿完全一致（原版物理与战利品表）；</li>
 *   <li>在「酸腐核海水」中可正常垂钓，自动识别快捷栏 0~8 号槽位的定向鱼饵，享受暴风与酸雨协同增益；</li>
 *   <li>继承 {@link ItemFishingRod}，原生支持海之眷顾、饵钓、耐久附魔，并可用聚合物锭/橡胶锭在铁砧修复。</li>
 * </ul>
 */
public class ItemAcidFishingRod extends ItemFishingRod {

	public static final int MAX_DURABILITY = 256;

	/** 客户端第三人称渲染期间标记：规避原版 RenderPlayer 把抛竿状态强制替换成木棍，并保持抛竿贴图与握持朝向。 */
	public static boolean renderingCastThirdPerson;

	@SideOnly(Side.CLIENT)
	private IIcon iconUncast;
	@SideOnly(Side.CLIENT)
	private IIcon iconCast;

	public ItemAcidFishingRod() {
		super();
		this.setMaxDamage(MAX_DURABILITY);
		this.setMaxStackSize(1);
		this.setUnlocalizedName("acid_fishing_rod");
		this.setTextureName(MakeNTMGreatAgain.MODID + ":acid_fishing_rod");
		this.setCreativeTab(ModCreativeTabs.TAB_GEAR);
	}

	@Override
	public int getItemEnchantability() {
		return 4;
	}

	@Override
	public boolean getIsRepairable(ItemStack toRepair, ItemStack repair) {
		if(repair == null || repair.getItem() == null) return false;
		if(com.hbm.items.ModItems.ingot_polymer != null && repair.getItem() == com.hbm.items.ModItems.ingot_polymer) {
			return true;
		}
		if(com.hbm.items.ModItems.ingot_bakelite != null && repair.getItem() == com.hbm.items.ModItems.ingot_bakelite) {
			return true;
		}
		if(com.hbm.items.ModItems.ingot_rubber != null && repair.getItem() == com.hbm.items.ModItems.ingot_rubber) {
			return true;
		}
		return super.getIsRepairable(toRepair, repair);
	}

	@Override
	public ItemStack onItemRightClick(ItemStack stack, World world, EntityPlayer player) {
		if(player.fishEntity != null && player.fishEntity.isDead) {
			player.fishEntity = null;
		}
		if(player.fishEntity != null) {
			int dmg = player.fishEntity.func_146034_e();
			if(dmg > 0) {
				stack.damageItem(dmg, player);
			}
			player.swingItem();
		} else {
			world.playSoundAtEntity(player, "random.bow", 0.5F, 0.4F / (itemRand.nextFloat() * 0.4F + 0.8F));
			if(!world.isRemote) {
				world.spawnEntityInWorld(new EntityAcidFishHook(world, player));
			}
			player.swingItem();
		}
		return stack;
	}

	@Override
	@SideOnly(Side.CLIENT)
	public void registerIcons(IIconRegister reg) {
		this.iconUncast = reg.registerIcon(this.getIconString() + "_uncast");
		this.iconCast = reg.registerIcon(this.getIconString() + "_cast");
		this.itemIcon = this.iconUncast;
	}

	@Override
	@SideOnly(Side.CLIENT)
	public IIcon func_94597_g() {
		return this.iconCast != null ? this.iconCast : this.itemIcon;
	}

	@Override
	@SideOnly(Side.CLIENT)
	public boolean shouldRotateAroundWhenRendering() {
		return !renderingCastThirdPerson;
	}

	@Override
	@SideOnly(Side.CLIENT)
	public IIcon getIcon(ItemStack stack, int renderPass, EntityPlayer player, ItemStack usingItem, int useRemaining) {
		if(renderingCastThirdPerson || (player != null && player.fishEntity != null && !player.fishEntity.isDead)) {
			return this.iconCast != null ? this.iconCast : this.itemIcon;
		}
		return this.iconUncast != null ? this.iconUncast : this.itemIcon;
	}

	@Override
	@SideOnly(Side.CLIENT)
	public IIcon getIconIndex(ItemStack stack) {
		return this.iconUncast != null ? this.iconUncast : this.itemIcon;
	}

	@Override
	@SideOnly(Side.CLIENT)
	@SuppressWarnings({ "rawtypes", "unchecked" })
	public void addInformation(ItemStack stack, EntityPlayer player, List list, boolean adv) {
		list.add(EnumChatFormatting.GRAY + StatCollector.translateToLocal("item.acid_fishing_rod.desc2"));
	}

	/**
	 * 非耐酸钓竿的鱼漂接触「酸腐核海水」时的统一服务端熔断处理（跨任意维度生效）：
	 * <ul>
	 *   <li>立刻销毁并收回鱼漂；</li>
	 *   <li>扣除玩家手持非耐酸钓竿 1 点耐久（创造模式豁免）；</li>
	 *   <li>在落水点播放酸蚀“滋啦”声并喷出白烟/黑烟粒子，不发任何聊天栏提示。</li>
	 * </ul>
	 */
	public static void handleVanillaHookAcidCorrode(World world, EntityFishHook hook) {
		if(world == null || world.isRemote || hook == null || hook.isDead) return;
		if(hook instanceof EntityAcidFishHook) return;

		double hx = hook.posX;
		double hy = hook.posY;
		double hz = hook.posZ;
		EntityPlayer angler = hook.field_146042_b;

		hook.setDead();
		if(angler != null) {
			if(angler.fishEntity == hook) {
				angler.fishEntity = null;
			}
			if(!angler.capabilities.isCreativeMode) {
				ItemStack held = angler.getCurrentEquippedItem();
				if(held != null && held.getItem() instanceof ItemFishingRod
						&& !(held.getItem() instanceof ItemAcidFishingRod)) {
					held.damageItem(1, angler);
					if(held.stackSize <= 0) {
						angler.destroyCurrentEquippedItem();
					}
					if(angler.inventoryContainer != null) {
						angler.inventoryContainer.detectAndSendChanges();
					}
				}
			}
		}

		world.playSoundEffect(hx, hy, hz, "random.fizz", 0.85F, 1.35F + world.rand.nextFloat() * 0.35F);
		if(world instanceof WorldServer) {
			WorldServer ws = (WorldServer) world;
			ws.func_147487_a("smoke", hx, hy + 0.15D, hz, 10, 0.18D, 0.12D, 0.18D, 0.02D);
			ws.func_147487_a("largesmoke", hx, hy + 0.20D, hz, 3, 0.12D, 0.08D, 0.12D, 0.015D);
		}
	}
}
