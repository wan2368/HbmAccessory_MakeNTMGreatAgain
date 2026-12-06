package com.makentmgreatagain.items;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Locale;

import org.lwjgl.input.Keyboard;

import com.hbm.extprop.HbmLivingProps;
import com.makentmgreatagain.MakeNTMGreatAgain;
import com.makentmgreatagain.ModCreativeTabs;
import com.makentmgreatagain.brew.BrewData;
import com.makentmgreatagain.brew.BrewData.BrewEffect;
import com.makentmgreatagain.brew.BrewLocalization;
import com.makentmgreatagain.init.ModBlocks;
import com.makentmgreatagain.tileentity.TileEntityDisplayBottle;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import net.minecraft.block.Block;
import net.minecraft.block.IGrowable;
import net.minecraft.client.renderer.texture.IIconRegister;
import net.minecraft.client.resources.I18n;
import net.minecraft.creativetab.CreativeTabs;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.item.EntityItem;
import net.minecraft.entity.item.EntityXPOrb;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.EnumAction;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.potion.Potion;
import net.minecraft.potion.PotionEffect;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.AxisAlignedBB;
import net.minecraft.util.ChatComponentTranslation;
import net.minecraft.util.EnumChatFormatting;
import net.minecraft.util.IIcon;
import net.minecraft.util.MathHelper;
import net.minecraft.util.Vec3;
import net.minecraft.world.World;

/**
 * 专属工业酒瓶（meta 0 = 空瓶；meta 1 + NBT {@link BrewData} = 成品特调酒瓶）。
 *
 * <ul>
 *   <li>三层动态贴图：玻璃瓶身 + 随配方染色的酒液 + 随评级/切伦科夫发光染色的封蜡酒标；</li>
 *   <li>完整酒标 Tooltip：品酒评分、评级、酒精度、年份/辐照方式、风味词条、药效与酿造师落款；</li>
 *   <li>右键饮用（饮尽返还空酒瓶），Shift+右键方块顶面可摆放为 3D 桌面展示摆件。</li>
 * </ul>
 */
public class ItemIndustrialBottle extends Item {

	public static final int META_EMPTY = 0;
	public static final int META_FILLED = 1;

	@SideOnly(Side.CLIENT)
	private IIcon iconBase;
	@SideOnly(Side.CLIENT)
	private IIcon iconLiquid;
	@SideOnly(Side.CLIENT)
	private IIcon iconLabel;

	public ItemIndustrialBottle() {
		setHasSubtypes(true);
		setMaxDamage(0);
		setMaxStackSize(16);
		setCreativeTab(ModCreativeTabs.TAB_FOOD);
		setUnlocalizedName("industrial_bottle");
	}

	public static ItemStack createEmpty(int count) {
		return new ItemStack(com.makentmgreatagain.init.ModItems.industrial_bottle, count, META_EMPTY);
	}

	public static ItemStack createFilled(BrewData data) {
		ItemStack stack = new ItemStack(com.makentmgreatagain.init.ModItems.industrial_bottle, 1, META_FILLED);
		if(data != null) data.writeToStack(stack);
		return stack;
	}

	public static boolean isFilled(ItemStack stack) {
		return stack != null && stack.getItem() instanceof ItemIndustrialBottle && stack.getItemDamage() == META_FILLED;
	}

	@Override
	public int getItemStackLimit(ItemStack stack) {
		return isFilled(stack) ? 4 : 16;
	}

	@Override
	public boolean hasContainerItem(ItemStack stack) {
		return isFilled(stack);
	}

	@Override
	public ItemStack getContainerItem(ItemStack stack) {
		return isFilled(stack) ? createEmpty(1) : null;
	}

	@Override
	@SideOnly(Side.CLIENT)
	public void registerIcons(IIconRegister reg) {
		iconBase = reg.registerIcon(MakeNTMGreatAgain.MODID + ":industrial_bottle_base");
		iconLiquid = reg.registerIcon(MakeNTMGreatAgain.MODID + ":industrial_bottle_liquid");
		iconLabel = reg.registerIcon(MakeNTMGreatAgain.MODID + ":industrial_bottle_label");
		this.itemIcon = iconBase;
	}

	@Override
	@SideOnly(Side.CLIENT)
	public boolean requiresMultipleRenderPasses() {
		return true;
	}

	@Override
	public int getRenderPasses(int metadata) {
		return metadata == META_FILLED ? 3 : 1;
	}

	@Override
	@SideOnly(Side.CLIENT)
	public IIcon getIconFromDamageForRenderPass(int meta, int pass) {
		if(meta != META_FILLED) return iconBase;
		if(pass == 1) return iconLiquid;
		if(pass == 2) return iconLabel;
		return iconBase;
	}

	@Override
	@SideOnly(Side.CLIENT)
	public int getColorFromItemStack(ItemStack stack, int pass) {
		if(!isFilled(stack) || pass == 0) return 0xFFFFFF;
		BrewData data = BrewData.fromStack(stack);
		if(data == null) return pass == 1 ? 0xD99A3B : 0xC8A24A;
		if(pass == 1) return data.color;
		return data.sealColor;
	}

	@Override
	@SideOnly(Side.CLIENT)
	public boolean hasEffect(ItemStack stack, int pass) {
		if(!isFilled(stack) || pass != 0) return false;
		BrewData data = BrewData.fromStack(stack);
		return data != null && (data.score >= 88.0F || data.cherenkovGlow);
	}

	@Override
	public String getUnlocalizedName(ItemStack stack) {
		return isFilled(stack) ? "item.industrial_bottle_filled" : "item.industrial_bottle";
	}

	@Override
	public String getItemStackDisplayName(ItemStack stack) {
		if(isFilled(stack)) {
			BrewData data = BrewData.fromStack(stack);
			if(data != null) {
				// 若玩家在铁砧自行重命名，尊重玩家的自定义名称并保留评级颜色
				if(stack.hasDisplayName()) {
					return data.getGradeColor() + stack.getDisplayName();
				}
				return data.getGradeColor() + data.getDisplayName();
			}
		}
		return super.getItemStackDisplayName(stack);
	}

	@Override
	@SideOnly(Side.CLIENT)
	@SuppressWarnings({ "rawtypes", "unchecked" })
	public void getSubItems(Item item, CreativeTabs tab, List list) {
		list.add(new ItemStack(item, 1, META_EMPTY));
	}

	@Override
	@SideOnly(Side.CLIENT)
	@SuppressWarnings({ "rawtypes", "unchecked" })
	public void addInformation(ItemStack stack, EntityPlayer player, List list, boolean adv) {
		boolean shift = Keyboard.isKeyDown(Keyboard.KEY_LSHIFT) || Keyboard.isKeyDown(Keyboard.KEY_RSHIFT);
		if(!isFilled(stack)) {
			list.add(EnumChatFormatting.GRAY + I18n.format("mnga.brew.bottle.empty_hint"));
			if(shift) {
				list.add(EnumChatFormatting.DARK_AQUA + I18n.format("mnga.brew.bottle.place_hint"));
			} else {
				list.add(EnumChatFormatting.DARK_GRAY + I18n.format("mnga.brew.shift_hint"));
			}
			return;
		}
		BrewData d = BrewData.fromStack(stack);
		if(d == null) return;

		String gradeTitle = I18n.format(d.getGradeLangKey());
		list.add(d.getGradeColor() + "[" + d.getGradeCode() + " · " + gradeTitle + "] "
				+ EnumChatFormatting.WHITE + String.format(Locale.ROOT, "%.1f", d.score) + " / 100");

		String routeStr = I18n.format(BrewData.getRouteLangKey(d.routeId));
		String agingStr = I18n.format(BrewData.getAgingLangKey(d.agingMode));
		String yearSuffix = d.agingYears > 0 ? (" " + I18n.format("mnga.brew.years", d.agingYears)) : "";
		list.add(EnumChatFormatting.GOLD + String.format(Locale.ROOT, "%.1f%% vol", d.abv)
				+ EnumChatFormatting.DARK_GRAY + " | " + EnumChatFormatting.YELLOW + routeStr
				+ EnumChatFormatting.DARK_GRAY + " | "
				+ (d.cherenkovGlow ? EnumChatFormatting.AQUA : EnumChatFormatting.GRAY) + agingStr + yearSuffix);

		if(!d.flavorTags.isEmpty()) {
			StringBuilder sb = new StringBuilder();
			for(int i = 0; i < d.flavorTags.size(); i++) {
				if(i > 0) sb.append(" · ");
				sb.append(BrewLocalization.localizeTag(d.flavorTags.get(i)));
			}
			list.add(EnumChatFormatting.AQUA + I18n.format("mnga.brew.label.flavors", sb.toString()));
		}

		// 全部效果（药效 + 辐射/治疗/净化/饱食/灭火/护肝/特性/经验/可燃）统一计入默认 5 条上限，超出按住 Shift 展开
		appendEffectTooltipLines(list, d, shift);

		if(shift) {
			if(d.blendDepth > 0) {
				String depthKey = d.blendDepth >= 3 ? "mnga.brew.label.depth_abyss"
						: (d.blendDepth == 2 ? "mnga.brew.label.depth_dark" : "mnga.brew.label.depth_blend");
				list.add((d.blendDepth >= 2 ? EnumChatFormatting.DARK_PURPLE : EnumChatFormatting.GOLD)
						+ I18n.format(depthKey, d.blendDepth));
			}
			if(!d.brewedItems.isEmpty()) {
				addWrappedHistory(list, d.brewedItems);
			}
			list.add(EnumChatFormatting.GRAY + I18n.format("mnga.brew.label.radar",
					d.sweet, d.sour, d.bitter, d.spicy));
			list.add(EnumChatFormatting.DARK_GRAY + I18n.format("mnga.brew.label.signature",
					BrewLocalization.localizeBrewer(d.brewerName), Long.valueOf(d.brewDay), String.format(Locale.ROOT, "%02d", d.batchNumber)));
			list.add(EnumChatFormatting.DARK_AQUA + I18n.format("mnga.brew.bottle.place_hint"));
		} else {
			list.add(EnumChatFormatting.DARK_GRAY + I18n.format("mnga.brew.shift_hint"));
		}
	}

	/**
	 * 汇总酒液的全部效果（药效、辐射增减、疗伤、净化、饱食、灭火、护肝、饮用特性、经验加成、烈性可燃）：
	 * 默认最多显示 5 项，超出部分折叠为「... 另有 N 项效果」，按住 Shift 完整展开。
	 */
	@SideOnly(Side.CLIENT)
	@SuppressWarnings({ "rawtypes", "unchecked" })
	public static void appendEffectTooltipLines(List out, BrewData d, boolean shift) {
		if(out == null || d == null) return;
		List<String> allEffects = new ArrayList<String>();
		for(int i = 0; i < d.effects.size(); i++) {
			BrewEffect e = d.effects.get(i);
			if(e.potionId < 0 || e.potionId >= Potion.potionTypes.length) continue;
			Potion pot = Potion.potionTypes[e.potionId];
			if(pot == null) continue;
			String pName = I18n.format(pot.getName());
			if(e.amplifier > 0) pName += " " + roman(e.amplifier + 1);
			int secs = e.durationTicks / 20;
			String timeStr = String.format(Locale.ROOT, "%d:%02d", secs / 60, secs % 60);
			EnumChatFormatting clr = pot.isBadEffect() ? EnumChatFormatting.RED : EnumChatFormatting.GREEN;
			allEffects.add(clr + " + " + pName + " (" + timeStr + ")");
		}
		if(d.cleanseRad > 0.05F) {
			allEffects.add(EnumChatFormatting.GREEN + I18n.format("mnga.brew.label.cleanse_rad",
					String.format(Locale.ROOT, "%.1f", d.cleanseRad)));
		}
		if(d.residualRad > 0.05F) {
			EnumChatFormatting rClr = d.residualRad >= 10.0F ? EnumChatFormatting.RED : EnumChatFormatting.YELLOW;
			allEffects.add(rClr + I18n.format("mnga.brew.label.residual_rad",
					String.format(Locale.ROOT, "%.1f", d.residualRad)));
		}
		if(d.instantHeal > 0.1F) {
			allEffects.add(EnumChatFormatting.LIGHT_PURPLE + I18n.format("mnga.brew.label.instant_heal",
					String.format(Locale.ROOT, "%.1f", d.instantHeal)));
		}
		if(d.cureDebuffs) {
			allEffects.add(EnumChatFormatting.AQUA + I18n.format("mnga.brew.label.cure_debuffs"));
		}
		if(d.restoreFood > 0) {
			allEffects.add(EnumChatFormatting.GOLD + I18n.format("mnga.brew.label.restore_food", d.restoreFood));
		}
		if(d.extinguishFire) {
			allEffects.add(EnumChatFormatting.AQUA + I18n.format("mnga.brew.label.extinguish_fire"));
		}
		if(d.antiDizzy) {
			allEffects.add(EnumChatFormatting.GREEN + I18n.format("mnga.brew.label.anti_dizzy"));
		}
		String traitKey = BrewData.getSpecialTraitLangKey(d.specialTrait);
		if(traitKey != null) {
			allEffects.add(EnumChatFormatting.GOLD + I18n.format(traitKey));
		}
		if(d.xpBonus > 0) {
			allEffects.add(EnumChatFormatting.GREEN + I18n.format("mnga.brew.label.xp", d.xpBonus));
		}
		if(d.abv >= 75.0F) {
			allEffects.add(EnumChatFormatting.GOLD + I18n.format("mnga.brew.label.fuel_grade"));
		}

		final int defaultCap = 5;
		int limit = shift ? allEffects.size() : Math.min(defaultCap, allEffects.size());
		for(int i = 0; i < limit; i++) {
			out.add(allEffects.get(i));
		}
		if(!shift && allEffects.size() > defaultCap) {
			out.add(EnumChatFormatting.DARK_GRAY + I18n.format("mnga.brew.more_effects", allEffects.size() - defaultCap));
		}
	}

	@SuppressWarnings({ "rawtypes", "unchecked" })
	private static void addWrappedHistory(List list, List<String> items) {
		String prefix = I18n.format("mnga.brew.label.history_prefix");
		String listSep = I18n.format("mnga.brew.list_sep");
		int maxChars = BrewLocalization.isChinese() ? 22 : 38;
		StringBuilder cur = new StringBuilder(prefix);
		int lineChars = prefix.length();
		for(int i = 0; i < items.size(); i++) {
			String token = items.get(i);
			if(token == null || token.length() == 0) continue;
			String sep = (cur.length() == prefix.length() || (cur.length() == 2 && cur.charAt(0) == ' ')) ? "" : listSep;
			if(lineChars > prefix.length() && lineChars + sep.length() + token.length() > maxChars) {
				list.add(EnumChatFormatting.YELLOW + cur.toString());
				cur = new StringBuilder("  ").append(token);
				lineChars = 2 + token.length();
			} else {
				cur.append(sep).append(token);
				lineChars += sep.length() + token.length();
			}
		}
		if(cur.length() > prefix.length() || (cur.length() > 2 && cur.charAt(0) == ' ')) {
			list.add(EnumChatFormatting.YELLOW + cur.toString());
		}
	}

	private static String roman(int n) {
		switch(n) {
		case 2: return "II";
		case 3: return "III";
		case 4: return "IV";
		case 5: return "V";
		default: return Integer.toString(n);
		}
	}

	/** Shift+右键：对着已有展示酒瓶继续往同格添瓶（最多 4 瓶）；对着方块顶面新建 3D 展示酒瓶，完整保留 NBT。 */
	@Override
	public boolean onItemUse(ItemStack stack, EntityPlayer player, World world,
			int x, int y, int z, int side, float hitX, float hitY, float hitZ) {
		if(player == null || !player.isSneaking()) return false;
		if(ModBlocks.display_bottle == null) return false;

		// 对已有展示酒瓶格继续添瓶（同格最多 4 瓶）
		if(world.getBlock(x, y, z) == ModBlocks.display_bottle) {
			TileEntity existing = world.getTileEntity(x, y, z);
			if(existing instanceof TileEntityDisplayBottle) {
				TileEntityDisplayBottle bottleTe = (TileEntityDisplayBottle) existing;
				if(bottleTe.getCount() < TileEntityDisplayBottle.MAX_BOTTLES) {
					if(!world.isRemote) {
						float yaw = ((player.rotationYaw + 180.0F) % 360.0F + 360.0F) % 360.0F;
						if(bottleTe.tryAddBottle(stack, yaw, hitX, hitZ)) {
							world.playSoundEffect(x + 0.5D, y + 0.3D, z + 0.5D,
									Block.soundTypeGlass.getStepResourcePath(), 0.7F, 1.12F + bottleTe.getCount() * 0.05F);
							if(!player.capabilities.isCreativeMode) {
								stack.stackSize--;
								if(stack.stackSize <= 0) player.destroyCurrentEquippedItem();
								player.inventory.markDirty();
								player.inventoryContainer.detectAndSendChanges();
							}
						}
					}
					return true;
				}
			}
			return false;
		}

		if(side != 1) return false;
		int px = x;
		int py = y + 1;
		int pz = z;
		if(!world.isSideSolid(x, y, z, net.minecraftforge.common.util.ForgeDirection.UP)) return false;
		Block target = world.getBlock(px, py, pz);
		if(!world.isAirBlock(px, py, pz) && !target.isReplaceable(world, px, py, pz)) return false;
		if(!player.canPlayerEdit(px, py, pz, side, stack)) return false;

		if(!world.isRemote) {
			world.setBlock(px, py, pz, ModBlocks.display_bottle, 0, 3);
			TileEntity te = world.getTileEntity(px, py, pz);
			if(te instanceof TileEntityDisplayBottle) {
				float yaw = ((player.rotationYaw + 180.0F) % 360.0F + 360.0F) % 360.0F;
				((TileEntityDisplayBottle) te).tryAddBottle(stack, yaw, hitX, hitZ);
			}
			world.playSoundEffect(px + 0.5D, py + 0.3D, pz + 0.5D,
					Block.soundTypeGlass.getStepResourcePath(), 0.7F, 1.15F);
			if(!player.capabilities.isCreativeMode) {
				stack.stackSize--;
				if(stack.stackSize <= 0) player.destroyCurrentEquippedItem();
				player.inventory.markDirty();
				player.inventoryContainer.detectAndSendChanges();
			}
		}
		return true;
	}

	@Override
	public int getMaxItemUseDuration(ItemStack stack) {
		return 32;
	}

	@Override
	public EnumAction getItemUseAction(ItemStack stack) {
		return isFilled(stack) ? EnumAction.drink : EnumAction.none;
	}

	@Override
	public ItemStack onItemRightClick(ItemStack stack, World world, EntityPlayer player) {
		if(isFilled(stack)) {
			player.setItemInUse(stack, getMaxItemUseDuration(stack));
		}
		return stack;
	}

	@Override
	public ItemStack onEaten(ItemStack stack, World world, EntityPlayer player) {
		if(!isFilled(stack)) return stack;
		BrewData d = BrewData.fromStack(stack);

		if(!world.isRemote && d != null) {
			// 1) 净化负面状态（先净化，再施加本瓶正面效果，确保不会误清刚加上的 Buff）
			if(d.cureDebuffs) {
				@SuppressWarnings("unchecked")
				Collection<PotionEffect> active = new ArrayList<PotionEffect>(player.getActivePotionEffects());
				for(PotionEffect pe : active) {
					int pid = pe.getPotionID();
					if(pid >= 0 && pid < Potion.potionTypes.length && Potion.potionTypes[pid] != null
							&& Potion.potionTypes[pid].isBadEffect()) {
						player.removePotionEffect(pid);
					}
				}
			}

			for(int i = 0; i < d.effects.size(); i++) {
				BrewEffect e = d.effects.get(i);
				if(e.potionId >= 0 && e.potionId < Potion.potionTypes.length && Potion.potionTypes[e.potionId] != null) {
					player.addPotionEffect(new PotionEffect(e.potionId, e.durationTicks, e.amplifier));
				}
			}

			// 2) 瞬间疗伤、液体饱食、极寒灭火、清醒护肝（免高度醉酒反胃）
			if(d.instantHeal > 0.1F) {
				player.heal(d.instantHeal);
			}
			if(d.restoreFood > 0) {
				player.getFoodStats().addStats(d.restoreFood, 0.7F);
			}
			if(d.extinguishFire) {
				player.extinguish();
			}

			// 高度烈酒触发微醺/醉酒反应（带清醒护肝或钢铁护胃属性时免疫醉酒反胃）
			if(d.abv >= 45.0F && !d.antiDizzy && d.specialTrait != BrewData.TRAIT_IRON_STOMACH) {
				int dizzyTicks = (int) Math.min(20 * 45, 100 + (d.abv - 45.0F) * 8.0F);
				player.addPotionEffect(new PotionEffect(Potion.confusion.id, dizzyTicks, 0));
			}

			// 3) 清除辐射与残留辐射结算
			if(d.cleanseRad > 0.05F) {
				float cur = HbmLivingProps.getRadiation(player);
				HbmLivingProps.setRadiation(player, Math.max(0.0F, cur - d.cleanseRad));
			}
			if(d.residualRad > 0.05F) {
				HbmLivingProps.incrementRadiation(player, d.residualRad);
			}
			if(d.xpBonus > 0) {
				player.addExperience(d.xpBonus);
			}

			// 4) 特有主动饮用机制（非固定药水玩法）
			applySpecialDrinkTrait(world, player, d.specialTrait);

			// 饮用不同奇遇/翻车批次时触发专属风味台词与音效
			if(d.flavorTags.contains("发酵翻车") || d.flavorTags.contains("工业垃圾")) {
				int quip = world.rand.nextInt(3);
				player.addChatMessage(new ChatComponentTranslation("mnga.brew.drink.trash." + quip));
				world.playSoundAtEntity(player, "random.burp", 0.75F, 0.45F + world.rand.nextFloat() * 0.15F);
			} else if(d.flavorTags.contains("无心插柳")) {
				int quip = world.rand.nextInt(3);
				player.addChatMessage(new ChatComponentTranslation("mnga.brew.drink.serendipity." + quip));
				world.playSoundAtEntity(player, "random.levelup", 0.65F, 1.15F);
			} else if(d.flavorTags.contains("醉翁之意")) {
				int quip = world.rand.nextInt(3);
				player.addChatMessage(new ChatComponentTranslation("mnga.brew.drink.poetic." + quip));
				world.playSoundAtEntity(player, "random.orb", 0.75F, 1.05F);
			} else if(d.blendDepth >= 2 || d.score < 45.0F) {
				int quip = world.rand.nextInt(5);
				player.addChatMessage(new ChatComponentTranslation("mnga.brew.drink.dark." + quip));
				world.playSoundAtEntity(player, "random.burp", 0.7F, 0.55F + world.rand.nextFloat() * 0.2F);
			} else {
				world.playSoundAtEntity(player, "random.burp", 0.5F, world.rand.nextFloat() * 0.1F + 0.9F);
			}
		} else if(world.isRemote && d != null) {
			if(d.blendDepth >= 2 || d.score < 45.0F) {
				for(int i = 0; i < 14; i++) {
					world.spawnParticle(i % 2 == 0 ? "slime" : "mobSpell",
							player.posX + (world.rand.nextDouble() - 0.5D) * 0.8D,
							player.posY + 0.6D + world.rand.nextDouble() * 1.1D,
							player.posZ + (world.rand.nextDouble() - 0.5D) * 0.8D,
							0.25D, 0.65D, 0.20D);
				}
			}
			if(d.igniteBurp) {
				for(int i = 0; i < 10; i++) {
					world.spawnParticle("flame",
							player.posX + (world.rand.nextDouble() - 0.5D) * 0.5D,
							player.posY + player.getEyeHeight() - 0.2D,
							player.posZ + (world.rand.nextDouble() - 0.5D) * 0.5D,
							(world.rand.nextDouble() - 0.5D) * 0.08D, 0.04D, (world.rand.nextDouble() - 0.5D) * 0.08D);
				}
			}
			if(d.cherenkovGlow) {
				for(int i = 0; i < 12; i++) {
					world.spawnParticle("magicCrit",
							player.posX + (world.rand.nextDouble() - 0.5D) * 0.7D,
							player.posY + 0.8D + world.rand.nextDouble() * 0.8D,
							player.posZ + (world.rand.nextDouble() - 0.5D) * 0.7D,
							0.0D, 0.05D, 0.0D);
				}
			}
		}

		if(!player.capabilities.isCreativeMode) {
			stack.stackSize--;
			ItemStack empty = createEmpty(1);
			if(stack.stackSize <= 0) {
				return empty;
			}
			if(!player.inventory.addItemStackToInventory(empty)) {
				player.dropPlayerItemWithRandomChoice(empty, false);
			}
		}
		return stack;
	}

	@SuppressWarnings("unchecked")
	private static void applySpecialDrinkTrait(World world, EntityPlayer player, int trait) {
		switch(trait) {
		case BrewData.TRAIT_PHASE_BLINK: {
			// 向准星前方安全闪烁 3~7 格
			Vec3 look = player.getLookVec();
			double bestX = player.posX, bestY = player.posY, bestZ = player.posZ;
			boolean moved = false;
			for(int step = 2; step <= 7; step++) {
				double tx = player.posX + look.xCoord * step;
				double ty = player.posY + look.yCoord * step;
				double tz = player.posZ + look.zCoord * step;
				int bx = MathHelper.floor_double(tx);
				int by = MathHelper.floor_double(ty);
				int bz = MathHelper.floor_double(tz);
				if(by > 1 && by < 250 && world.isAirBlock(bx, by, bz) && world.isAirBlock(bx, by + 1, bz)) {
					bestX = tx; bestY = ty; bestZ = tz;
					moved = true;
				}
			}
			if(moved) {
				player.setPositionAndUpdate(bestX, bestY, bestZ);
				player.fallDistance = 0.0F;
				world.playSoundAtEntity(player, "mob.endermen.portal", 0.9F, 1.1F);
			}
			break;
		}
		case BrewData.TRAIT_THERMAL_SHOCK: {
			// 烈焰冲击波：点燃并击退周围 4.5 格内非玩家生物
			AxisAlignedBB box = player.boundingBox.expand(4.5D, 2.5D, 4.5D);
			List<EntityLivingBase> mobs = world.getEntitiesWithinAABB(EntityLivingBase.class, box);
			for(EntityLivingBase mob : mobs) {
				if(mob == player) continue;
				mob.setFire(6);
				double dx = mob.posX - player.posX;
				double dz = mob.posZ - player.posZ;
				double len = Math.max(0.2D, Math.sqrt(dx * dx + dz * dz));
				mob.addVelocity((dx / len) * 0.65D, 0.30D, (dz / len) * 0.65D);
			}
			world.playSoundAtEntity(player, "mob.ghast.fireball", 0.7F, 1.1F);
			break;
		}
		case BrewData.TRAIT_RAD_PULSE: {
			// 切伦科夫脉冲：削弱并迟缓周围 6 格敌对生物
			AxisAlignedBB box = player.boundingBox.expand(6.0D, 3.0D, 6.0D);
			List<EntityLivingBase> mobs = world.getEntitiesWithinAABB(EntityLivingBase.class, box);
			for(EntityLivingBase mob : mobs) {
				if(mob == player) continue;
				mob.addPotionEffect(new PotionEffect(Potion.weakness.id, 20 * 10, 1));
				mob.addPotionEffect(new PotionEffect(Potion.moveSlowdown.id, 20 * 8, 1));
			}
			world.playSoundAtEntity(player, "random.fizz", 0.7F, 1.5F);
			break;
		}
		case BrewData.TRAIT_IRON_STOMACH: {
			player.addPotionEffect(new PotionEffect(Potion.field_76444_x.id, 20 * 120, 1));
			break;
		}
		case BrewData.TRAIT_LUCKY_SURGE: {
			int bonusXp = 30 + world.rand.nextInt(61);
			player.addExperience(bonusXp);
			int[] surprisePool = new int[] {
					Potion.moveSpeed.id, Potion.digSpeed.id, Potion.damageBoost.id,
					Potion.jump.id, Potion.regeneration.id, Potion.resistance.id
			};
			int pid = surprisePool[world.rand.nextInt(surprisePool.length)];
			player.addPotionEffect(new PotionEffect(pid, 20 * 120, 1));
			player.addChatMessage(new ChatComponentTranslation("mnga.brew.drink.lucky_surge", Integer.valueOf(bonusXp)));
			break;
		}
		case BrewData.TRAIT_BOTANICAL_AURA: {
			int px = MathHelper.floor_double(player.posX);
			int py = MathHelper.floor_double(player.posY);
			int pz = MathHelper.floor_double(player.posZ);
			for(int dx = -2; dx <= 2; dx++) {
				for(int dz = -2; dz <= 2; dz++) {
					for(int dy = -1; dy <= 1; dy++) {
						Block b = world.getBlock(px + dx, py + dy, pz + dz);
						if(b instanceof IGrowable) {
							IGrowable g = (IGrowable) b;
							if(g.func_149851_a(world, px + dx, py + dy, pz + dz, false)) {
								g.func_149853_b(world, world.rand, px + dx, py + dy, pz + dz);
							}
						}
					}
				}
			}
			player.heal(3.0F);
			break;
		}
		case BrewData.TRAIT_MAGNET_SIPHON: {
			// 磁力虹吸：将周围 12 格内的掉落物与经验球直接拉到脚边
			AxisAlignedBB box = player.boundingBox.expand(12.0D, 6.0D, 12.0D);
			List<EntityItem> items = world.getEntitiesWithinAABB(EntityItem.class, box);
			for(EntityItem item : items) {
				if(!item.isDead) {
					item.delayBeforeCanPickup = 0;
					item.setPosition(player.posX, player.posY + 0.25D, player.posZ);
				}
			}
			List<EntityXPOrb> orbs = world.getEntitiesWithinAABB(EntityXPOrb.class, box);
			for(EntityXPOrb orb : orbs) {
				if(!orb.isDead) {
					orb.setPosition(player.posX, player.posY + 0.25D, player.posZ);
				}
			}
			world.playSoundAtEntity(player, "random.orb", 0.7F, 1.35F);
			break;
		}
		case BrewData.TRAIT_CRYO_NOVA: {
			// 极寒霜环：熄灭自身火焰并重度冻结迟缓周围 6 格敌怪
			player.extinguish();
			AxisAlignedBB box = player.boundingBox.expand(6.0D, 3.0D, 6.0D);
			List<EntityLivingBase> mobs = world.getEntitiesWithinAABB(EntityLivingBase.class, box);
			for(EntityLivingBase mob : mobs) {
				if(mob == player) continue;
				mob.extinguish();
				mob.addPotionEffect(new PotionEffect(Potion.moveSlowdown.id, 20 * 12, 3));
				mob.addPotionEffect(new PotionEffect(Potion.digSlowdown.id, 20 * 12, 1));
			}
			world.playSoundAtEntity(player, "random.glass", 0.7F, 1.4F);
			break;
		}
		case BrewData.TRAIT_BERSERK_RUSH: {
			// 狂暴沸血：血量充裕时微损 2 点生命换取短时爆发级三阶力量与加速
			if(player.getHealth() > 6.0F) {
				player.setHealth(player.getHealth() - 2.0F);
			}
			player.addPotionEffect(new PotionEffect(Potion.damageBoost.id, 20 * 45, 2));
			player.addPotionEffect(new PotionEffect(Potion.moveSpeed.id, 20 * 45, 1));
			player.addPotionEffect(new PotionEffect(Potion.digSpeed.id, 20 * 45, 1));
			world.playSoundAtEntity(player, "mob.enderdragon.growl", 0.45F, 1.35F);
			break;
		}
		case BrewData.TRAIT_PHANTOM_STEP: {
			// 幽影潜行：短时隐身 + 迅捷 + 跳跃，便于快速脱战或潜入
			player.addPotionEffect(new PotionEffect(Potion.invisibility.id, 20 * 35, 0));
			player.addPotionEffect(new PotionEffect(Potion.moveSpeed.id, 20 * 35, 1));
			player.addPotionEffect(new PotionEffect(Potion.jump.id, 20 * 35, 1));
			world.playSoundAtEntity(player, "mob.endermen.portal", 0.55F, 1.45F);
			break;
		}
		default:
			break;
		}
	}
}
