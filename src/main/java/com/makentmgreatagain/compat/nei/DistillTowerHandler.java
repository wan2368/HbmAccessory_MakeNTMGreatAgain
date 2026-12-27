package com.makentmgreatagain.compat.nei;

import static codechicken.lib.gui.GuiDraw.drawTexturedModalRect;

import java.awt.Rectangle;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;

import com.hbm.inventory.FluidStack;
import com.hbm.inventory.fluid.FluidType;
import com.hbm.inventory.fluid.Fluids;
import com.hbm.items.machine.ItemFluidIcon;
import com.hbm.lib.RefStrings;
import com.makentmgreatagain.client.BrewTooltipHelper;
import com.makentmgreatagain.init.ModBlocks;
import com.makentmgreatagain.recipes.DistillTowerRecipes;
import com.makentmgreatagain.recipes.DistillTowerRecipes.ChemicalRecipe;

import codechicken.nei.NEIServerUtils;
import codechicken.nei.PositionedStack;
import codechicken.nei.recipe.GuiRecipe;
import codechicken.nei.recipe.TemplateRecipeHandler;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.FontRenderer;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.util.EnumChatFormatting;
import net.minecraft.util.StatCollector;

/**
 * 模块化精馏塔化工流程 (CD 模式) 的 NEI 配方展示页。
 *
 * <p>输出严格限制为最多 3 列（避免遮挡 NEI 右上角收藏按钮），1~6 项产物用 3×2 居中排布，
 * 7 项产物用 3×3 紧凑排布；底部完整展示工况与各项内部构件门槛，不显示耗电数值。</p>
 */
public class DistillTowerHandler extends TemplateRecipeHandler {

	public static final String KEY = "makentmgreatagain.distill_tower";

	/** 1~3 项输出：单行垂直居中，与左侧进料/控制器 (y=23) 精确对齐 */
	private static final int[][] OUT_SLOTS_1ROW = new int[][] {
		{ 84, 23 }, { 102, 23 }, { 120, 23 }
	};

	/** 4~6 项输出：3 列 × 2 行，右侧留足空隙避开 NEI 右上角按钮 */
	private static final int[][] OUT_SLOTS_2ROW = new int[][] {
		{ 84, 14 }, { 102, 14 }, { 120, 14 },
		{ 84, 32 }, { 102, 32 }, { 120, 32 }
	};

	/** 7 项输出：3 列 × 3 行紧凑排布（顶部 y=1，底部 y=54，上方与下方文本均不重叠） */
	private static final int[][] OUT_SLOTS_3ROW = new int[][] {
		{ 84,  1 }, { 102,  1 }, { 120,  1 },
		{ 84, 19 }, { 102, 19 }, { 120, 19 },
		{ 84, 37 }, { 102, 37 }, { 120, 37 }
	};

	public class DistillCachedRecipe extends CachedRecipe {

		public final ChemicalRecipe recipe;
		public final PositionedStack machine;
		public final PositionedStack[] inputs;
		public final PositionedStack[] outputs;

		public DistillCachedRecipe(ChemicalRecipe recipe) {
			this.recipe = recipe;
			this.machine = new PositionedStack(new ItemStack(ModBlocks.distill_controller), 48, 23);

			if(recipe.inputSolid != null) {
				this.inputs = new PositionedStack[] {
						new PositionedStack(fluidIcon(recipe.inputFluid), 14, 14),
						new PositionedStack(recipe.inputSolid.copy(), 14, 32)
				};
			} else {
				this.inputs = new PositionedStack[] {
						new PositionedStack(fluidIcon(recipe.inputFluid), 14, 23)
				};
			}

			List<ItemStack> outStacks = new ArrayList<ItemStack>(7);
			for(int i = 0; i < recipe.outputFluids.length; i++) {
				ItemStack fi = fluidIcon(recipe.outputFluids[i]);
				if(fi != null) outStacks.add(fi);
			}
			for(int i = 0; i < recipe.outputSolids.length; i++) {
				if(recipe.outputSolids[i] != null) outStacks.add(recipe.outputSolids[i].copy());
			}

			int[][] slotLayout = outStacks.size() <= 3 ? OUT_SLOTS_1ROW
					: (outStacks.size() > 6 ? OUT_SLOTS_3ROW : OUT_SLOTS_2ROW);
			int n = Math.min(slotLayout.length, outStacks.size());
			this.outputs = new PositionedStack[n];
			for(int i = 0; i < n; i++) {
				this.outputs[i] = new PositionedStack(outStacks.get(i), slotLayout[i][0], slotLayout[i][1]);
			}
		}

		@Override
		public List<PositionedStack> getIngredients() {
			List<PositionedStack> list = new ArrayList<PositionedStack>(this.inputs.length + 1);
			list.add(this.machine);
			list.addAll(Arrays.asList(this.inputs));
			return list;
		}

		@Override
		public PositionedStack getResult() {
			return this.outputs.length > 0 ? this.outputs[0] : null;
		}

		@Override
		public List<PositionedStack> getOtherStacks() {
			if(this.outputs.length <= 1) return java.util.Collections.emptyList();
			List<PositionedStack> rest = new ArrayList<PositionedStack>(this.outputs.length - 1);
			for(int i = 1; i < this.outputs.length; i++) {
				rest.add(this.outputs[i]);
			}
			return rest;
		}
	}

	protected String getHandlerKey() {
		return KEY;
	}

	protected List<ChemicalRecipe> getRecipeList() {
		return DistillTowerRecipes.getAll();
	}

	@Override
	public void loadTransferRects() {
		transferRects.add(new RecipeTransferRect(new Rectangle(40, 15, 32, 32), getHandlerKey()));
		transferRects.add(new RecipeTransferRect(new Rectangle(147, 1, 18, 18), getHandlerKey()));
	}

	@Override
	public String getRecipeName() {
		return StatCollector.translateToLocal("mnga.distill.nei.title");
	}

	@Override
	public String getGuiTexture() {
		return RefStrings.MODID + ":textures/gui/nei/gui_nei.png";
	}

	@Override
	public int recipiesPerPage() {
		return 2;
	}

	@Override
	public void loadCraftingRecipes(String outputId, Object... results) {
		if(getHandlerKey().equals(outputId)) {
			loadAll();
		} else if(results != null && results.length > 0 && results[0] instanceof ItemStack) {
			loadCraftingRecipes((ItemStack) results[0]);
		} else {
			super.loadCraftingRecipes(outputId, results);
		}
	}

	@Override
	public void loadCraftingRecipes(ItemStack result) {
		arecipes.clear();
		if(result == null) return;
		// 注意：不要在此拦截 isDistillPart(result)，否则对精馏塔组件按 R 查合成配方时会误跳到塔内流体配方页；
		// 仅在按 U (loadUsageRecipes) 查看控制器/组件用途时展示塔内精馏配方。
		for(ChemicalRecipe r : getRecipeList()) {
			if(produces(r, result)) {
				arecipes.add(new DistillCachedRecipe(r));
			}
		}
	}

	@Override
	public void loadUsageRecipes(String inputId, Object... ingredients) {
		if(getHandlerKey().equals(inputId)) {
			loadAll();
		} else if(ingredients != null && ingredients.length > 0 && ingredients[0] instanceof ItemStack) {
			loadUsageRecipes((ItemStack) ingredients[0]);
		} else {
			super.loadUsageRecipes(inputId, ingredients);
		}
	}

	@Override
	public void loadUsageRecipes(ItemStack ingredient) {
		arecipes.clear();
		if(ingredient == null) return;
		if(isDistillPart(ingredient)) {
			loadAll();
			return;
		}
		for(ChemicalRecipe r : getRecipeList()) {
			if(consumes(r, ingredient)) {
				arecipes.add(new DistillCachedRecipe(r));
			}
		}
	}

	private void loadAll() {
		arecipes.clear();
		for(ChemicalRecipe r : getRecipeList()) {
			arecipes.add(new DistillCachedRecipe(r));
		}
	}

	@Override
	public void drawBackground(int recipe) {
		super.drawBackground(recipe);
		DistillCachedRecipe rec = (DistillCachedRecipe) this.arecipes.get(recipe);

		for(PositionedStack in : rec.inputs) drawSlot(in.relx, in.rely);
		drawSlot(rec.machine.relx, rec.machine.rely);
		for(PositionedStack out : rec.outputs) drawSlot(out.relx, out.rely);
	}

	private static void drawSlot(int x, int y) {
		drawTexturedModalRect(x - 1, y - 1, 5, 87, 18, 18);
	}

	@Override
	public void drawExtras(int recipe) {
		DistillCachedRecipe rec = (DistillCachedRecipe) this.arecipes.get(recipe);
		ChemicalRecipe r = rec.recipe;
		FontRenderer font = Minecraft.getMinecraft().fontRenderer;

		// 底部整行清晰展示工况、温度与内部构件门槛（不显示耗电）
		StringBuilder sb = new StringBuilder();
		sb.append(tr(r.vacuumRequired ? "mnga.distill.nei.vac" : "mnga.distill.nei.atm"));
		sb.append(" ").append(Math.round(r.targetTempC)).append("\u00b0C");
		sb.append(" | ").append(trf("mnga.distill.nei.req_stages_short", fmt1(r.minStages)));
		if(r.minCopper > 0.01F) {
			sb.append(" ").append(trf("mnga.distill.nei.req_copper_short", fmt1(r.minCopper)));
		}
		if(r.minLead > 0.01F) {
			sb.append(" ").append(trf("mnga.distill.nei.req_lead_short", fmt1(r.minLead)));
		}
		font.drawString(sb.toString(), 6, 56, 0x404040);
	}

	@Override
	public List<String> handleItemTooltip(GuiRecipe gui, ItemStack stack, List<String> currenttip, int recipe) {
		if(recipe >= 0 && recipe < this.arecipes.size() && stack != null) {
			DistillCachedRecipe rec = (DistillCachedRecipe) this.arecipes.get(recipe);
			if(stack.getItem() == Item.getItemFromBlock(ModBlocks.distill_controller)) {
				ChemicalRecipe r = rec.recipe;
				currenttip.add(EnumChatFormatting.GOLD + tr(r.titleKey));
				currenttip.add((r.vacuumRequired ? EnumChatFormatting.AQUA : EnumChatFormatting.YELLOW)
						+ trf("mnga.distill.nei.tip.mode",
								tr(r.vacuumRequired ? "mnga.distill.nei.vac_full" : "mnga.distill.nei.atm_full"),
								String.format(Locale.ROOT, "%.0f", r.targetTempC)));
				currenttip.add(EnumChatFormatting.GRAY + trf("mnga.distill.nei.tip.stages", fmt1(r.minStages)));
				if(r.minCopper > 0.01F) {
					currenttip.add(EnumChatFormatting.GOLD + trf("mnga.distill.nei.tip.copper", fmt1(r.minCopper)));
				}
				if(r.minLead > 0.01F) {
					currenttip.add(EnumChatFormatting.AQUA + trf("mnga.distill.nei.tip.lead", fmt1(r.minLead)));
				}
				currenttip.add(EnumChatFormatting.DARK_GRAY + trf("mnga.distill.nei.tip.cycle",
						com.makentmgreatagain.tileentity.TileEntityDistillTower.BASE_INPUT_MB_PER_TICK,
						com.makentmgreatagain.tileentity.TileEntityDistillTower.MAX_INPUT_MB_PER_TICK));
				BrewTooltipHelper.formatTooltip(currenttip, "nei_distill:" + r.id + ":" + recipe, 1, BrewTooltipHelper.DEFAULT_MAX_WIDTH_PX);
			}
		}
		return currenttip;
	}

	private static boolean isDistillPart(ItemStack stack) {
		if(stack == null || stack.getItem() == null) return false;
		Item it = stack.getItem();
		return it == Item.getItemFromBlock(ModBlocks.distill_controller)
				|| it == Item.getItemFromBlock(ModBlocks.distill_casing)
				|| it == Item.getItemFromBlock(ModBlocks.distill_glass)
				|| it == Item.getItemFromBlock(ModBlocks.distill_port)
				|| it == Item.getItemFromBlock(ModBlocks.distill_reboiler)
				|| it == Item.getItemFromBlock(ModBlocks.distill_tray)
				|| it == Item.getItemFromBlock(ModBlocks.distill_packing_copper)
				|| it == Item.getItemFromBlock(ModBlocks.distill_packing_lead)
				|| it == Item.getItemFromBlock(ModBlocks.distill_condenser)
				|| it == Item.getItemFromBlock(ModBlocks.distill_vacuum);
	}

	private static boolean consumes(ChemicalRecipe r, ItemStack query) {
		if(matchesFluid(r.inputFluid, query)) return true;
		if(r.inputSolid != null && NEIServerUtils.areStacksSameTypeCrafting(r.inputSolid, query)) return true;
		return false;
	}

	private static boolean produces(ChemicalRecipe r, ItemStack query) {
		for(int i = 0; i < r.outputFluids.length; i++) {
			if(matchesFluid(r.outputFluids[i], query)) return true;
		}
		for(int i = 0; i < r.outputSolids.length; i++) {
			if(r.outputSolids[i] != null && NEIServerUtils.areStacksSameTypeCrafting(r.outputSolids[i], query)) {
				return true;
			}
		}
		return false;
	}

	private static boolean matchesFluid(FluidStack fs, ItemStack query) {
		if(fs == null || fs.type == null || fs.type == Fluids.NONE || query == null) return false;
		if(query.getItem() instanceof ItemFluidIcon) {
			FluidType ft = Fluids.fromID(query.getItemDamage());
			return ft == fs.type;
		}
		return false;
	}

	private static ItemStack fluidIcon(FluidStack fs) {
		if(fs == null || fs.type == null || fs.type == Fluids.NONE || fs.fill <= 0) return null;
		return ItemFluidIcon.make(fs);
	}

	private static String fmt1(float v) {
		if(Math.abs(v - Math.round(v)) < 0.05F) {
			return Integer.toString(Math.round(v));
		}
		return String.format(Locale.ROOT, "%.1f", v);
	}

	private static String tr(String key) {
		return StatCollector.translateToLocal(key);
	}

	private static String trf(String key, Object... args) {
		return StatCollector.translateToLocalFormatted(key, args);
	}
}
