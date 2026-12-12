package com.makentmgreatagain.client;

import com.makentmgreatagain.europa.entity.EntityEuropaFish;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import net.minecraft.client.model.ModelBase;
import net.minecraft.client.model.ModelRenderer;
import net.minecraft.entity.Entity;
import net.minecraft.util.MathHelper;

/**
 * 「裂渊硝鳗」(Nitrosyl Eel) 厚实无缝深渊掠食鳗模型（64×64）：
 * 相邻躯段各重叠 1px 消除任何弯曲缝隙，配活动下颌、硅晶尖牙与前伸幽蓝灯笼诱饵。
 */
@SideOnly(Side.CLIENT)
public class ModelNitrosylEel extends ModelBase {

	private final ModelRenderer head;
	private final ModelRenderer jaw;
	private final ModelRenderer fangUL;
	private final ModelRenderer fangUR;
	private final ModelRenderer lureBase;
	private final ModelRenderer lureArm;
	private final ModelRenderer lureBulb;
	private final ModelRenderer seg1;
	private final ModelRenderer seg2;
	private final ModelRenderer seg3;
	private final ModelRenderer seg4;
	private final ModelRenderer tailFin;
	private final ModelRenderer dorsal1;
	private final ModelRenderer dorsal2;
	private final ModelRenderer dorsal3;
	private float interpPhase;

	public ModelNitrosylEel() {
		this.textureWidth = 64;
		this.textureHeight = 64;

		// 紧凑厚实深海怪鳗头骨
		this.head = new ModelRenderer(this, 0, 0);
		this.head.addBox(-3.0F, -2.5F, -6.0F, 6, 5, 7);
		this.head.setRotationPoint(0.0F, 20.0F, -7.0F);

		// 上颌双硅晶尖牙
		this.fangUL = new ModelRenderer(this, 48, 0);
		this.fangUL.addBox(-0.5F, 0.0F, -0.5F, 1, 2, 1);
		this.fangUL.setRotationPoint(1.8F, 2.0F, -5.2F);
		this.head.addChild(this.fangUL);

		this.fangUR = new ModelRenderer(this, 48, 0);
		this.fangUR.addBox(-0.5F, 0.0F, -0.5F, 1, 2, 1);
		this.fangUR.setRotationPoint(-1.8F, 2.0F, -5.2F);
		this.head.addChild(this.fangUR);

		// 活动下颌
		this.jaw = new ModelRenderer(this, 26, 0);
		this.jaw.addBox(-2.5F, 0.0F, -5.5F, 5, 2, 6);
		this.jaw.setRotationPoint(0.0F, 1.5F, -0.5F);
		this.head.addChild(this.jaw);

		// 幽蓝诱饵灯笼触须（紧贴额头前弯，协调不突兀）
		this.lureBase = new ModelRenderer(this, 52, 0);
		this.lureBase.addBox(-0.5F, -4.0F, -0.5F, 1, 4, 1);
		this.lureBase.setRotationPoint(0.0F, -2.2F, -3.5F);
		this.lureBase.rotateAngleX = 0.40F;
		this.head.addChild(this.lureBase);

		this.lureArm = new ModelRenderer(this, 48, 6);
		this.lureArm.addBox(-0.5F, -0.5F, -5.0F, 1, 1, 5);
		this.lureArm.setRotationPoint(0.0F, -3.8F, 0.0F);
		this.lureArm.rotateAngleX = 0.25F;
		this.lureBase.addChild(this.lureArm);

		this.lureBulb = new ModelRenderer(this, 48, 13);
		this.lureBulb.addBox(-1.0F, -1.0F, -1.0F, 2, 2, 2);
		this.lureBulb.setRotationPoint(0.0F, 0.3F, -5.0F);
		this.lureArm.addChild(this.lureBulb);

		// 4 段紧密重叠躯干 + 尾鳍（每段重叠 1.0px，绝不漏缝！）
		this.seg1 = new ModelRenderer(this, 0, 12);
		this.seg1.addBox(-3.0F, -2.5F, 0.0F, 6, 5, 7);
		this.seg1.setRotationPoint(0.0F, 0.0F, 0.0F);
		this.head.addChild(this.seg1);

		this.dorsal1 = new ModelRenderer(this, 26, 12);
		this.dorsal1.addBox(-0.5F, -2.2F, 0.5F, 1, 2, 6);
		this.dorsal1.setRotationPoint(0.0F, -2.3F, 0.0F);
		this.seg1.addChild(this.dorsal1);

		this.seg2 = new ModelRenderer(this, 0, 24);
		this.seg2.addBox(-2.5F, -2.5F, 0.0F, 5, 5, 7);
		this.seg2.setRotationPoint(0.0F, 0.0F, 6.0F);
		this.seg1.addChild(this.seg2);

		this.dorsal2 = new ModelRenderer(this, 26, 12);
		this.dorsal2.addBox(-0.5F, -2.0F, 0.5F, 1, 2, 6);
		this.dorsal2.setRotationPoint(0.0F, -2.3F, 0.0F);
		this.seg2.addChild(this.dorsal2);

		this.seg3 = new ModelRenderer(this, 0, 36);
		this.seg3.addBox(-2.0F, -2.0F, 0.0F, 4, 4, 7);
		this.seg3.setRotationPoint(0.0F, 0.0F, 6.0F);
		this.seg2.addChild(this.seg3);

		this.dorsal3 = new ModelRenderer(this, 26, 12);
		this.dorsal3.addBox(-0.5F, -1.8F, 0.5F, 1, 2, 6);
		this.dorsal3.setRotationPoint(0.0F, -1.8F, 0.0F);
		this.seg3.addChild(this.dorsal3);

		this.seg4 = new ModelRenderer(this, 0, 47);
		this.seg4.addBox(-1.5F, -2.0F, 0.0F, 3, 4, 7);
		this.seg4.setRotationPoint(0.0F, 0.0F, 6.0F);
		this.seg3.addChild(this.seg4);

		this.tailFin = new ModelRenderer(this, 24, 24);
		this.tailFin.addBox(-0.5F, -2.5F, 0.0F, 1, 5, 7);
		this.tailFin.setRotationPoint(0.0F, 0.0F, 6.0F);
		this.seg4.addChild(this.tailFin);
	}

	@Override
	public void render(Entity entity, float limbSwing, float limbSwingAmount, float ageInTicks, float netHeadYaw, float headPitch, float scale) {
		setRotationAngles(limbSwing, limbSwingAmount, ageInTicks, netHeadYaw, headPitch, scale, entity);
		this.head.render(scale);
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
		boolean hostile = false;
		boolean biting = false;
		if(entity instanceof EntityEuropaFish) {
			EntityEuropaFish fish = (EntityEuropaFish) entity;
			hostile = fish.isAlertOrHostile();
			biting = fish.isBitingVisual();
		}

		float amp = hostile ? 0.28F : 0.17F;
		this.head.rotateAngleY = MathHelper.sin(phase) * (amp * 0.4F);
		this.seg1.rotateAngleY = MathHelper.sin(phase - 0.8F) * amp;
		this.seg2.rotateAngleY = MathHelper.sin(phase - 1.6F) * (amp * 1.15F);
		this.seg3.rotateAngleY = MathHelper.sin(phase - 2.4F) * (amp * 1.25F);
		this.seg4.rotateAngleY = MathHelper.sin(phase - 3.2F) * (amp * 1.35F);
		this.tailFin.rotateAngleY = MathHelper.sin(phase - 4.0F) * (amp * 1.45F);

		if(biting) {
			this.jaw.rotateAngleX = 0.48F + MathHelper.sin(ageInTicks * 1.4F) * 0.22F;
		} else if(hostile) {
			this.jaw.rotateAngleX = 0.30F + MathHelper.sin(phase * 0.7F) * 0.07F;
		} else {
			this.jaw.rotateAngleX = 0.08F + MathHelper.sin(ageInTicks * 0.12F) * 0.04F;
		}

		this.lureBase.rotateAngleX = 0.40F + MathHelper.sin(ageInTicks * 0.14F) * 0.08F;
		this.lureArm.rotateAngleY = MathHelper.sin(ageInTicks * 0.10F) * 0.10F;
	}
}
