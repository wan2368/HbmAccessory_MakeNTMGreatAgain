package com.makentmgreatagain.hazard;

import java.util.List;

import com.hbm.hazard.HazardEntry;
import com.hbm.hazard.HazardRegistry;
import com.hbm.hazard.HazardSystem;
import com.hbm.hazard.transformer.HazardTransformerBase;
import com.makentmgreatagain.brew.BrewData;
import com.makentmgreatagain.items.ItemIndustrialBottle;

import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraftforge.common.util.Constants;

/**
 * 工业酿造机成品酒瓶原生 HBM 危害词条注入器：
 *
 * <p>将酿造时以 75% 概率优先保留的 8 类 HBM 危害属性（放射性、迪伽马辐射、自燃/高温、
 * 致盲、石棉、煤尘、与水反应、易燃易爆）直接注入 {@link HazardSystem}，使其：</p>
 * <ul>
 *   <li>在物品栏 Tooltip 上自动按当前语言渲染原版彩色词条（如 {@code [放射性]}、{@code [迪伽马辐射]}、{@code [自燃/高温]}、{@code [致盲]}、{@code [与水反应]}、{@code [石棉]} 等）；</li>
 *   <li>随身携带与丢入水中/火焰时触发与 HBM 原料一致的真实物理/生理效果（且兼容复合材料储罐拦截）；</li>
 *   <li>成品酒再次投入酿造机复酿时自动被扫描并按 75% 概率继续向下代传递。</li>
 * </ul>
 */
public class HazardTransformerBrewBottle extends HazardTransformerBase {

	private static boolean installed = false;

	public static void install() {
		if(installed) return;
		for(int i = 0; i < HazardSystem.trafos.size(); i++) {
			if(HazardSystem.trafos.get(i) instanceof HazardTransformerBrewBottle) {
				installed = true;
				return;
			}
		}
		HazardSystem.trafos.add(new HazardTransformerBrewBottle());
		installed = true;
	}

	@Override
	public void transformPre(ItemStack stack, List<HazardEntry> entries) { }

	@Override
	public void transformPost(ItemStack stack, List<HazardEntry> entries) {
		if(stack == null || !ItemIndustrialBottle.isFilled(stack) || !stack.hasTagCompound()) return;
		NBTTagCompound root = stack.getTagCompound();
		if(!root.hasKey(BrewData.NBT_ROOT, Constants.NBT.TAG_COMPOUND)) return;
		NBTTagCompound bd = root.getCompoundTag(BrewData.NBT_ROOT);
		// 用纸挡住的无标盲盒瓶在被喝下之前必须完全隐藏，禁止产生任何高温/致盲/辐射等随身效果或词条提示
		if(bd.getBoolean("blindLabel")) return;

		float rad = bd.getFloat(BrewData.NBT_HAZ_RAD);
		if(rad > 0.0F) {
			entries.add(new HazardEntry(HazardRegistry.RADIATION, rad));
		}
		float digamma = bd.getFloat(BrewData.NBT_HAZ_DIGAMMA);
		if(digamma > 0.0F) {
			entries.add(new HazardEntry(HazardRegistry.DIGAMMA, digamma));
		}
		float hot = bd.getFloat(BrewData.NBT_HAZ_HOT);
		if(hot > 0.0F) {
			entries.add(new HazardEntry(CompositeTankHazardGuard.GUARDED_HOT, hot));
		}
		float blinding = bd.getFloat(BrewData.NBT_HAZ_BLINDING);
		if(blinding > 0.0F) {
			entries.add(new HazardEntry(CompositeTankHazardGuard.GUARDED_BLINDING, blinding));
		}
		float asbestos = bd.getFloat(BrewData.NBT_HAZ_ASBESTOS);
		if(asbestos > 0.0F) {
			entries.add(new HazardEntry(HazardRegistry.ASBESTOS, asbestos));
		}
		float coal = bd.getFloat(BrewData.NBT_HAZ_COAL);
		if(coal > 0.0F) {
			entries.add(new HazardEntry(HazardRegistry.COAL, coal));
		}
		float hydro = bd.getFloat(BrewData.NBT_HAZ_HYDRO);
		if(hydro > 0.0F) {
			entries.add(new HazardEntry(CompositeTankHazardGuard.GUARDED_HYDROACTIVE, Math.min(40.0F, hydro)));
		}
		float explosive = bd.getFloat(BrewData.NBT_HAZ_EXPLOSIVE);
		if(explosive > 0.0F) {
			entries.add(new HazardEntry(CompositeTankHazardGuard.GUARDED_EXPLOSIVE, Math.min(40.0F, explosive)));
		}
	}
}
