package com.makentmgreatagain.client;

import com.makentmgreatagain.europa.entity.EntityEuropaFish;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import net.minecraft.client.model.ModelBase;
import net.minecraft.client.model.ModelRenderer;
import net.minecraft.entity.Entity;
import net.minecraft.util.MathHelper;

/**
 * 「硫囊蝠鲼」(Sulfur-Sac Ray) 原版幻翼/蝠鲼方块风 3D 模型（64×64）：
 * 所有部位严格父子绑定（含腹下三枚琥珀浮力油囊），关节处全重叠，扇翼流畅无缝。
 */
@SideOnly(Side.CLIENT)
public class ModelSulfurRay extends ModelBase {

	private final ModelRenderer coreBody;
	private final ModelRenderer snout;
	private final ModelRenderer lobeLeft;
	private final ModelRenderer lobeRight;
	private final ModelRenderer dorsalRidge;
	private final ModelRenderer wingInnerLeft;
	private final ModelRenderer wingOuterLeft;
	private final ModelRenderer wingInnerRight;
	private final ModelRenderer wingOuterRight;
	private final ModelRenderer sacCenter;
	private final ModelRenderer sacLeft;
	private final ModelRenderer sacRight;
	private final ModelRenderer tail1;
	private final ModelRenderer tail2;
	private final ModelRenderer tail3;
	private float interpPhase;

	public ModelSulfurRay() {
		this.textureWidth = 64;
		this.textureHeight = 64;

		// 中央宽厚躯盘
		this.coreBody = new ModelRenderer(this, 0, 0);
		this.coreBody.addBox(-5.0F, -2.0F, -6.0F, 10, 4, 12);
		this.coreBody.setRotationPoint(0.0F, 20.0F, 0.0F);

		// 吻端 + 左右头鳍（无缝重叠）
		this.snout = new ModelRenderer(this, 0, 16);
		this.snout.addBox(-4.0F, -1.5F, -3.5F, 8, 3, 4);
		this.snout.setRotationPoint(0.0F, 0.2F, -5.5F);
		this.coreBody.addChild(this.snout);

		this.lobeLeft = new ModelRenderer(this, 24, 16);
		this.lobeLeft.addBox(-1.0F, -1.0F, -3.5F, 2, 2, 4);
		this.lobeLeft.setRotationPoint(3.2F, 0.3F, -2.5F);
		this.lobeLeft.rotateAngleY = -0.15F;
		this.snout.addChild(this.lobeLeft);

		this.lobeRight = new ModelRenderer(this, 24, 16);
		this.lobeRight.mirror = true;
		this.lobeRight.addBox(-1.0F, -1.0F, -3.5F, 2, 2, 4);
		this.lobeRight.setRotationPoint(-3.2F, 0.3F, -2.5F);
		this.lobeRight.rotateAngleY = 0.15F;
		this.snout.addChild(this.lobeRight);

		// 背部骨脊
		this.dorsalRidge = new ModelRenderer(this, 36, 16);
		this.dorsalRidge.addBox(-1.0F, -1.8F, -4.0F, 2, 2, 9);
		this.dorsalRidge.setRotationPoint(0.0F, -1.6F, 0.0F);
		this.coreBody.addChild(this.dorsalRidge);

		// 腹下中央琥珀油囊（作为 coreBody 子节点，永不脱节！）
		this.sacCenter = new ModelRenderer(this, 0, 46);
		this.sacCenter.addBox(-3.0F, 0.0F, -3.5F, 6, 3, 7);
		this.sacCenter.setRotationPoint(0.0F, 1.6F, 0.0F);
		this.coreBody.addChild(this.sacCenter);

		// 左翼内段 + 外段（厚 2px 且向内重叠 0.6px，零裂缝！）
		this.wingInnerLeft = new ModelRenderer(this, 0, 24);
		this.wingInnerLeft.addBox(-0.6F, -1.0F, -5.0F, 9, 2, 10);
		this.wingInnerLeft.setRotationPoint(4.8F, -0.2F, 0.0F);
		this.coreBody.addChild(this.wingInnerLeft);

		this.sacLeft = new ModelRenderer(this, 26, 46);
		this.sacLeft.addBox(-2.0F, 0.0F, -2.5F, 4, 2, 5);
		this.sacLeft.setRotationPoint(3.0F, 0.8F, 0.5F);
		this.wingInnerLeft.addChild(this.sacLeft);

		this.wingOuterLeft = new ModelRenderer(this, 0, 36);
		this.wingOuterLeft.addBox(-0.6F, -1.0F, -3.5F, 8, 2, 7);
		this.wingOuterLeft.setRotationPoint(8.0F, 0.0F, 0.6F);
		this.wingInnerLeft.addChild(this.wingOuterLeft);

		// 右翼内段 + 外段
		this.wingInnerRight = new ModelRenderer(this, 0, 24);
		this.wingInnerRight.mirror = true;
		this.wingInnerRight.addBox(-8.4F, -1.0F, -5.0F, 9, 2, 10);
		this.wingInnerRight.setRotationPoint(-4.8F, -0.2F, 0.0F);
		this.coreBody.addChild(this.wingInnerRight);

		this.sacRight = new ModelRenderer(this, 26, 46);
		this.sacRight.mirror = true;
		this.sacRight.addBox(-2.0F, 0.0F, -2.5F, 4, 2, 5);
		this.sacRight.setRotationPoint(-3.0F, 0.8F, 0.5F);
		this.wingInnerRight.addChild(this.sacRight);

		this.wingOuterRight = new ModelRenderer(this, 0, 36);
		this.wingOuterRight.mirror = true;
		this.wingOuterRight.addBox(-7.4F, -1.0F, -3.5F, 8, 2, 7);
		this.wingOuterRight.setRotationPoint(-8.0F, 0.0F, 0.6F);
		this.wingInnerRight.addChild(this.wingOuterRight);

		// 三节无缝长鞭尾
		this.tail1 = new ModelRenderer(this, 38, 28);
		this.tail1.addBox(-2.0F, -1.5F, 0.0F, 4, 3, 6);
		this.tail1.setRotationPoint(0.0F, 0.0F, 5.2F);
		this.coreBody.addChild(this.tail1);

		this.tail2 = new ModelRenderer(this, 38, 37);
		this.tail2.addBox(-1.0F, -1.0F, 0.0F, 2, 2, 7);
		this.tail2.setRotationPoint(0.0F, 0.0F, 5.4F);
		this.tail1.addChild(this.tail2);

		this.tail3 = new ModelRenderer(this, 44, 0);
		this.tail3.addBox(-0.5F, -0.5F, 0.0F, 1, 1, 6);
		this.tail3.setRotationPoint(0.0F, 0.0F, 6.4F);
		this.tail2.addChild(this.tail3);
	}

	@Override
	public void render(Entity entity, float limbSwing, float limbSwingAmount, float ageInTicks, float netHeadYaw, float headPitch, float scale) {
		setRotationAngles(limbSwing, limbSwingAmount, ageInTicks, netHeadYaw, headPitch, scale, entity);
		this.coreBody.render(scale);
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
		boolean strike = false;
		if(entity instanceof EntityEuropaFish) {
			EntityEuropaFish fish = (EntityEuropaFish) entity;
			strike = fish.isBitingVisual();
		}

		// 幻翼式柔和波浪扇翼
		float innerWave = MathHelper.sin(phase) * 0.24F;
		float outerWave = MathHelper.sin(phase - 0.85F) * 0.30F;
		this.wingInnerLeft.rotateAngleZ = innerWave;
		this.wingOuterLeft.rotateAngleZ = outerWave;
		this.wingInnerRight.rotateAngleZ = -innerWave;
		this.wingOuterRight.rotateAngleZ = -outerWave;

		// 鞭尾自然随波摆动，反击时大力横扫
		float tailAmp = strike ? 0.50F : 0.12F;
		float tailFreq = strike ? (ageInTicks * 0.9F) : phase;
		this.tail1.rotateAngleY = MathHelper.sin(tailFreq - 0.6F) * tailAmp;
		this.tail2.rotateAngleY = MathHelper.sin(tailFreq - 1.4F) * (tailAmp * 1.35F);
		this.tail3.rotateAngleY = MathHelper.sin(tailFreq - 2.2F) * (tailAmp * 1.7F);
	}
}
