package com.makentmgreatagain.brew;

import java.lang.reflect.Field;
import java.util.Collections;

import org.lwjgl.opengl.GL11;

import com.makentmgreatagain.MakeNTMGreatAgain;

import cpw.mods.fml.relauncher.ReflectionHelper;
import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.Tessellator;
import net.minecraft.item.ItemStack;
import net.minecraft.potion.Potion;
import net.minecraft.potion.PotionEffect;
import net.minecraft.util.ResourceLocation;

/**
 * 暗窖自然陈化独有状态效果（Minecraft 原生 {@link Potion} 注册表）：
 * <ul>
 *   <li>在 {@code postInit} 阶段动态从 ID 127 向下至 32 扫描完全空置槽位，自动避开原版、HBM 与一切第三方模组；</li>
 *   <li>严格优先使用 32..127（有符号 byte 安全区间），彻底避免 1.7.10 原生 {@code S1DPacketEntityEffect} 字节溢出崩溃；</li>
 *   <li>自带原版物品栏左侧图标、双语名称、实时倒计时、双端自动同步与离线暂停计时。</li>
 * </ul>
 */
public final class BrewPotions {

	private BrewPotions() {}

	private static boolean initialized = false;

	/** 12 种 HBM 隐藏地窖独有效果（下标与 BrewData.SECRET_BIT_* 一一对应） */
	public static final BrewPotion[] SECRET_POTIONS = new BrewPotion[BrewData.SECRET_COUNT];

	/** 2 种带持续时间的陈年异变效果 */
	public static BrewPotion FAST_EAT;
	public static BrewPotion STAGGER_HEAL;

	public static void init() {
		if(initialized) return;
		initialized = true;

		ensurePotionArrayCapacity(128);

		SECRET_POTIONS[BrewData.SECRET_BIT_DEEP_SEA]    = allocate("potion.mnga_deep_sea",    0x1E90D6);
		SECRET_POTIONS[BrewData.SECRET_BIT_BEDROCK]     = allocate("potion.mnga_bedrock",     0x6E35B8);
		SECRET_POTIONS[BrewData.SECRET_BIT_END_VOID]    = allocate("potion.mnga_end_void",    0xA855F7);
		SECRET_POTIONS[BrewData.SECRET_BIT_GILDED]      = allocate("potion.mnga_gilded",      0xF5C542);
		SECRET_POTIONS[BrewData.SECRET_BIT_MYCELIUM]    = allocate("potion.mnga_mycelium",    0x7A5C99);
		SECRET_POTIONS[BrewData.SECRET_BIT_CRYO_RAD]    = allocate("potion.mnga_cryo_rad",    0x2CE6FF);
		SECRET_POTIONS[BrewData.SECRET_BIT_FURNACE]     = allocate("potion.mnga_furnace",     0xE86424);
		SECRET_POTIONS[BrewData.SECRET_BIT_REDSTONE]    = allocate("potion.mnga_redstone",    0xE63946);
		SECRET_POTIONS[BrewData.SECRET_BIT_LEAD_SHIELD] = allocate("potion.mnga_lead_shield", 0x628099);
		SECRET_POTIONS[BrewData.SECRET_BIT_WORKSHOP]    = allocate("potion.mnga_workshop",    0xA8B0B8);
		SECRET_POTIONS[BrewData.SECRET_BIT_SKY_LOFT]    = allocate("potion.mnga_sky_loft",    0x8FD8FF);
		SECRET_POTIONS[BrewData.SECRET_BIT_ORDNANCE]    = allocate("potion.mnga_ordnance",    0xC44A2D);

		FAST_EAT     = allocate("potion.mnga_fast_eat",     0xF2B705);
		STAGGER_HEAL = allocate("potion.mnga_stagger_heal", 0xE85DA8);

		StringBuilder sb = new StringBuilder("[BrewPotions] Allocated collision-free Potion IDs:");
		for(int i = 0; i < SECRET_POTIONS.length; i++) {
			if(SECRET_POTIONS[i] != null) sb.append(' ').append(SECRET_POTIONS[i].getName()).append('=').append(SECRET_POTIONS[i].id);
		}
		if(FAST_EAT != null) sb.append(" fast_eat=").append(FAST_EAT.id);
		if(STAGGER_HEAL != null) sb.append(" stagger_heal=").append(STAGGER_HEAL.id);
		MakeNTMGreatAgain.LOG.info(sb.toString());
	}

	public static BrewPotion getBySyncBit(int syncBit) {
		if(syncBit >= 0 && syncBit < SECRET_POTIONS.length) {
			return SECRET_POTIONS[syncBit];
		}
		if(syncBit == BrewDrunkHandler.SYNC_BIT_FAST_EAT) return FAST_EAT;
		if(syncBit == BrewDrunkHandler.SYNC_BIT_STAGGER_HEAL) return STAGGER_HEAL;
		return null;
	}

	/** 创建暗窖原生 PotionEffect（允许被原版牛奶正常清除）。 */
	public static PotionEffect createEffect(BrewPotion potion, int durationTicks, int amplifier) {
		return new PotionEffect(potion.id, Math.max(20, durationTicks), Math.max(0, amplifier));
	}

	private static void ensurePotionArrayCapacity(int minSize) {
		if(Potion.potionTypes.length >= minSize) return;
		try {
			int target = Math.max(256, minSize);
			Potion[] expanded = new Potion[target];
			System.arraycopy(Potion.potionTypes, 0, expanded, 0, Potion.potionTypes.length);
			Field field = ReflectionHelper.findField(Potion.class, new String[] { "field_76425_a", "potionTypes" });
			field.setAccessible(true);
			Field modField = Field.class.getDeclaredField("modifiers");
			modField.setAccessible(true);
			modField.setInt(field, field.getModifiers() & ~java.lang.reflect.Modifier.FINAL);
			field.set(null, expanded);
		} catch(Throwable t) {
			MakeNTMGreatAgain.LOG.warn("[BrewPotions] Could not expand Potion.potionTypes; will allocate from existing slots", t);
		}
	}

	/** 优先从 127 向下至 32 寻找空位（完全避开原版与主流模组并兼容原版 byte 网络包）；若已满再尝试高位。 */
	private static int findFreePotionId() {
		Potion[] arr = Potion.potionTypes;
		int highSafe = Math.min(127, arr.length - 1);
		for(int id = highSafe; id >= 32; id--) {
			if(arr[id] == null) return id;
		}
		for(int id = 128; id < arr.length; id++) {
			if(arr[id] == null) return id;
		}
		return -1;
	}

	private static BrewPotion allocate(String langKey, int liquidColor) {
		int id = findFreePotionId();
		if(id < 0) {
			MakeNTMGreatAgain.LOG.warn("[BrewPotions] No free Potion ID left for " + langKey + "; falling back to NBT timer.");
			return null;
		}
		BrewPotion p = new BrewPotion(id, liquidColor);
		p.setPotionName(langKey);
		return p;
	}

	/** 暗窖专属原生药水类：在物品栏状态栏中绘制染色迷你工业酒瓶图标，零外部贴图依赖。 */
	public static class BrewPotion extends Potion {

		private static final ResourceLocation TEX_BASE = new ResourceLocation(MakeNTMGreatAgain.MODID, "textures/items/industrial_bottle_base.png");
		private static final ResourceLocation TEX_LIQUID = new ResourceLocation(MakeNTMGreatAgain.MODID, "textures/items/industrial_bottle_liquid.png");

		private final int tintColor;

		public BrewPotion(int id, int color) {
			super(id, false, color);
			this.tintColor = color;
		}

		@Override
		@SideOnly(Side.CLIENT)
		public boolean hasStatusIcon() {
			return false;
		}

		@Override
		@SideOnly(Side.CLIENT)
		public void renderInventoryEffect(int x, int y, PotionEffect effect, Minecraft mc) {
			if(mc == null || mc.renderEngine == null) return;
			int ix = x + 7;
			int iy = y + 7;
			GL11.glPushMatrix();
			GL11.glEnable(GL11.GL_BLEND);
			GL11.glBlendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA);

			// 1) 玻璃瓶身
			GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
			mc.renderEngine.bindTexture(TEX_BASE);
			drawFullQuad(ix, iy, 16, 16);

			// 2) 主题染色酒液
			float r = ((tintColor >> 16) & 0xFF) / 255.0F;
			float g = ((tintColor >> 8) & 0xFF) / 255.0F;
			float b = (tintColor & 0xFF) / 255.0F;
			GL11.glColor4f(r, g, b, 1.0F);
			mc.renderEngine.bindTexture(TEX_LIQUID);
			drawFullQuad(ix, iy, 16, 16);

			GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
			GL11.glPopMatrix();
		}

		@SideOnly(Side.CLIENT)
		private static void drawFullQuad(int x, int y, int w, int h) {
			Tessellator tess = Tessellator.instance;
			tess.startDrawingQuads();
			tess.addVertexWithUV(x,     y + h, 0.0D, 0.0D, 1.0D);
			tess.addVertexWithUV(x + w, y + h, 0.0D, 1.0D, 1.0D);
			tess.addVertexWithUV(x + w, y,     0.0D, 1.0D, 0.0D);
			tess.addVertexWithUV(x,     y,     0.0D, 0.0D, 0.0D);
			tess.draw();
		}
	}
}
