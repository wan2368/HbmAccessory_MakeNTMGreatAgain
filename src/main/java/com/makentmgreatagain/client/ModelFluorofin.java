package com.makentmgreatagain.client;

import com.makentmgreatagain.europa.entity.EntityEuropaFish;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import net.minecraft.client.model.ModelBase;
import net.minecraft.client.model.ModelRenderer;
import net.minecraft.entity.Entity;
import net.minecraft.util.MathHelper;

/**
 * 「氟膜灯鳉」(Fluorofin) 原版方块风紧凑小鱼模型（64×32）：
 * 紧凑饱满的鱼身、无缝重叠关节、双叶尾鳍、背鳍与双胸鳍，贴合 MC 原版生物轮廓。
 */
@SideOnly(Side.CLIENT)
public class ModelFluorofin extends ModelBase {

	private final ModelRenderer body;
	private final ModelRenderer head;
	private final ModelRenderer tailSeg;
	private final ModelRenderer tailWeb;
	private final ModelRenderer tailUpper;
	private final ModelRenderer tailLower;
	private final ModelRenderer dorsalFin;
	private final ModelRenderer ventralFin;
	private final ModelRenderer pecLeft;
	private final ModelRenderer pecRight;
	private float interpPhase;

	public ModelFluorofin() {
		this.textureWidth = 64;
		this.textureHeight = 32;

		// 主躯干（饱满方块风鱼身）
		this.body = new ModelRenderer(this, 0, 0);
		this.body.addBox(-2.0F, -2.5F, -4.0F, 4, 5, 8);
		this.body.setRotationPoint(0.0F, 20.5F, 0.0F);

		// 吻部（向内重叠 0.5px，零缝隙）
		this.head = new ModelRenderer(this, 24, 0);
		this.head.addBox(-1.5F, -2.0F, -3.5F, 3, 4, 4);
		this.head.setRotationPoint(0.0F, 0.0F, -3.5F);
		this.body.addChild(this.head);

		// 后段尾柄（向内重叠 0.8px，摆尾不露缝）
		this.tailSeg = new ModelRenderer(this, 0, 13);
		this.tailSeg.addBox(-1.5F, -2.0F, 0.0F, 3, 4, 5);
		this.tailSeg.setRotationPoint(0.0F, 0.0F, 3.2F);
		this.body.addChild(this.tailSeg);

		// 立体分叉尾鳍（中蹼 + 上下两叶，无纸片穿帮）
		this.tailWeb = new ModelRenderer(this, 16, 13);
		this.tailWeb.addBox(-0.5F, -2.0F, 0.0F, 1, 4, 2);
		this.tailWeb.setRotationPoint(0.0F, 0.0F, 4.2F);
		this.tailSeg.addChild(this.tailWeb);

		this.tailUpper = new ModelRenderer(this, 22, 13);
		this.tailUpper.addBox(-0.5F, -2.5F, 0.0F, 1, 3, 4);
		this.tailUpper.setRotationPoint(0.0F, -1.2F, 1.2F);
		this.tailUpper.rotateAngleX = 0.25F;
		this.tailWeb.addChild(this.tailUpper);

		this.tailLower = new ModelRenderer(this, 22, 20);
		this.tailLower.addBox(-0.5F, -0.5F, 0.0F, 1, 3, 4);
		this.tailLower.setRotationPoint(0.0F, 1.2F, 1.2F);
		this.tailLower.rotateAngleX = -0.25F;
		this.tailWeb.addChild(this.tailLower);

		// 紧凑荧光背鳍与腹鳍
		this.dorsalFin = new ModelRenderer(this, 34, 13);
		this.dorsalFin.addBox(-0.5F, -3.0F, 0.0F, 1, 3, 7);
		this.dorsalFin.setRotationPoint(0.0F, -2.2F, -2.2F);
		this.dorsalFin.rotateAngleX = -0.10F;
		this.body.addChild(this.dorsalFin);

		this.ventralFin = new ModelRenderer(this, 34, 23);
		this.ventralFin.addBox(-0.5F, 0.0F, 0.0F, 1, 2, 4);
		this.ventralFin.setRotationPoint(0.0F, 2.2F, -0.5F);
		this.body.addChild(this.ventralFin);

		// 紧凑双胸鳍
		this.pecLeft = new ModelRenderer(this, 40, 0);
		this.pecLeft.addBox(0.0F, -0.5F, 0.0F, 4, 1, 3);
		this.pecLeft.setRotationPoint(1.8F, 0.8F, -1.5F);
		this.pecLeft.rotateAngleY = -0.45F;
		this.pecLeft.rotateAngleZ = 0.22F;
		this.body.addChild(this.pecLeft);

		this.pecRight = new ModelRenderer(this, 40, 0);
		this.pecRight.mirror = true;
		this.pecRight.addBox(-4.0F, -0.5F, 0.0F, 4, 1, 3);
		this.pecRight.setRotationPoint(-1.8F, 0.8F, -1.5F);
		this.pecRight.rotateAngleY = 0.45F;
		this.pecRight.rotateAngleZ = -0.22F;
		this.body.addChild(this.pecRight);
	}

	@Override
	public void render(Entity entity, float limbSwing, float limbSwingAmount, float ageInTicks, float netHeadYaw, float headPitch, float scale) {
		setRotationAngles(limbSwing, limbSwingAmount, ageInTicks, netHeadYaw, headPitch, scale, entity);
		this.body.render(scale);
	}

	@Override
	public void setLivingAnimations(net.minecraft.entity.EntityLivingBase entity, float limbSwing, float limbSwingAmount, float partialTicks) {
		if(entity instanceof EntityEuropaFish) {
			EntityEuropaFish fish = (EntityEuropaFish) entity;
			this.interpPhase = fish.prevSwimPhase + (fish.swimPhase - fish.prevSwimPhase) * partialTicks;
		}
	}

	@Override
	public void setRotationAngles(float limbSwing, float limbSwingAmount, float ageInTicks, float netHeadYaw, float headPitch, float scale, Entity entity) {
		float phase = this.interpPhase;
		float amp = 1.0F;
		if(entity instanceof EntityEuropaFish) {
			EntityEuropaFish fish = (EntityEuropaFish) entity;
			if(fish.isAlertOrHostile()) amp = 1.55F;
		}

		this.body.rotateAngleY = MathHelper.sin(phase) * 0.08F * amp;
		this.tailSeg.rotateAngleY = MathHelper.sin(phase - 0.9F) * 0.25F * amp;
		this.tailWeb.rotateAngleY = MathHelper.sin(phase - 1.8F) * 0.34F * amp;

		float finWave = MathHelper.sin(phase * 0.8F) * 0.20F;
		this.pecLeft.rotateAngleZ = 0.22F + finWave;
		this.pecRight.rotateAngleZ = -0.22F - finWave;
	}
}
