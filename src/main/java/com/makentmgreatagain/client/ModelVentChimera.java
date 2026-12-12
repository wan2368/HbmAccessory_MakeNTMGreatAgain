package com.makentmgreatagain.client;

import com.makentmgreatagain.europa.entity.EntityEuropaFish;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import net.minecraft.client.model.ModelBase;
import net.minecraft.client.model.ModelRenderer;
import net.minecraft.entity.Entity;
import net.minecraft.util.MathHelper;

/**
 * 「熔壳热液鱼」(Vent-Scale Chimera) 原版守卫者/盾皮鱼方块风 3D 模型（64×64）：
 * 紧凑厚重的铁硫重甲头盾与叠瓦背甲、无缝重叠尾柄与厚实尾鳍、暗金属黄铁矿质感配熔橘热缝。
 */
@SideOnly(Side.CLIENT)
public class ModelVentChimera extends ModelBase {

	private final ModelRenderer bodyCore;
	private final ModelRenderer headShield;
	private final ModelRenderer snoutPlate;
	private final ModelRenderer carapacePlate1;
	private final ModelRenderer carapacePlate2;
	private final ModelRenderer tailTrunk;
	private final ModelRenderer dorsalSpike;
	private final ModelRenderer tailFin;
	private final ModelRenderer pecArmorLeft;
	private final ModelRenderer pecArmorRight;
	private float interpPhase;

	public ModelVentChimera() {
		this.textureWidth = 64;
		this.textureHeight = 64;

		// 厚实中心躯干
		this.bodyCore = new ModelRenderer(this, 0, 15);
		this.bodyCore.addBox(-4.0F, -3.5F, -2.0F, 8, 7, 10);
		this.bodyCore.setRotationPoint(0.0F, 19.0F, 0.0F);

		// 盾皮重甲头盾（重叠 1px）
		this.headShield = new ModelRenderer(this, 0, 0);
		this.headShield.addBox(-4.5F, -3.8F, -6.5F, 9, 7, 7);
		this.headShield.setRotationPoint(0.0F, 0.0F, -1.0F);
		this.bodyCore.addChild(this.headShield);

		// 无眼感热斜楔撞击吻甲
		this.snoutPlate = new ModelRenderer(this, 32, 0);
		this.snoutPlate.addBox(-3.5F, -2.2F, -3.5F, 7, 5, 4);
		this.snoutPlate.setRotationPoint(0.0F, 0.4F, -6.0F);
		this.snoutPlate.rotateAngleX = 0.12F;
		this.headShield.addChild(this.snoutPlate);

		// 双层叠瓦铁硫背甲
		this.carapacePlate1 = new ModelRenderer(this, 0, 32);
		this.carapacePlate1.addBox(-4.5F, -2.2F, -2.5F, 9, 3, 6);
		this.carapacePlate1.setRotationPoint(0.0F, -2.6F, 0.0F);
		this.carapacePlate1.rotateAngleX = 0.08F;
		this.bodyCore.addChild(this.carapacePlate1);

		this.carapacePlate2 = new ModelRenderer(this, 0, 41);
		this.carapacePlate2.addBox(-4.0F, -2.0F, 0.0F, 8, 3, 6);
		this.carapacePlate2.setRotationPoint(0.0F, -2.2F, 2.8F);
		this.carapacePlate2.rotateAngleX = 0.06F;
		this.bodyCore.addChild(this.carapacePlate2);

		// 粗壮铁甲胸鳍
		this.pecArmorLeft = new ModelRenderer(this, 30, 40);
		this.pecArmorLeft.addBox(0.0F, -1.0F, 0.0F, 5, 2, 5);
		this.pecArmorLeft.setRotationPoint(3.6F, 1.5F, -0.5F);
		this.pecArmorLeft.rotateAngleY = -0.35F;
		this.pecArmorLeft.rotateAngleZ = 0.28F;
		this.bodyCore.addChild(this.pecArmorLeft);

		this.pecArmorRight = new ModelRenderer(this, 30, 40);
		this.pecArmorRight.mirror = true;
		this.pecArmorRight.addBox(-5.0F, -1.0F, 0.0F, 5, 2, 5);
		this.pecArmorRight.setRotationPoint(-3.6F, 1.5F, -0.5F);
		this.pecArmorRight.rotateAngleY = 0.35F;
		this.pecArmorRight.rotateAngleZ = -0.28F;
		this.bodyCore.addChild(this.pecArmorRight);

		// 无缝粗壮尾柄 + 背棘 + 厚实尾鳍
		this.tailTrunk = new ModelRenderer(this, 36, 15);
		this.tailTrunk.addBox(-2.5F, -2.5F, 0.0F, 5, 5, 6);
		this.tailTrunk.setRotationPoint(0.0F, 0.2F, 7.2F);
		this.bodyCore.addChild(this.tailTrunk);

		this.dorsalSpike = new ModelRenderer(this, 0, 50);
		this.dorsalSpike.addBox(-1.0F, -3.5F, 0.0F, 2, 4, 4);
		this.dorsalSpike.setRotationPoint(0.0F, -2.0F, 0.5F);
		this.dorsalSpike.rotateAngleX = -0.20F;
		this.tailTrunk.addChild(this.dorsalSpike);

		this.tailFin = new ModelRenderer(this, 36, 26);
		this.tailFin.addBox(-1.0F, -3.5F, 0.0F, 2, 7, 6);
		this.tailFin.setRotationPoint(0.0F, 0.0F, 5.2F);
		this.tailTrunk.addChild(this.tailFin);
	}

	@Override
	public void render(Entity entity, float limbSwing, float limbSwingAmount, float ageInTicks, float netHeadYaw, float headPitch, float scale) {
		setRotationAngles(limbSwing, limbSwingAmount, ageInTicks, netHeadYaw, headPitch, scale, entity);
		this.bodyCore.render(scale);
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
		boolean charging = false;
		if(entity instanceof EntityEuropaFish) {
			EntityEuropaFish fish = (EntityEuropaFish) entity;
			charging = fish.isAlertOrHostile();
		}

		float amp = charging ? 1.50F : 1.0F;
		this.bodyCore.rotateAngleY = MathHelper.sin(phase) * 0.06F * amp;
		this.tailTrunk.rotateAngleY = MathHelper.sin(phase - 0.85F) * 0.24F * amp;
		this.tailFin.rotateAngleY = MathHelper.sin(phase - 1.65F) * 0.34F * amp;

		this.headShield.rotateAngleX = charging ? 0.14F : 0.0F;

		float pecWave = MathHelper.sin(phase * 0.7F) * 0.14F;
		this.pecArmorLeft.rotateAngleZ = 0.28F + pecWave;
		this.pecArmorRight.rotateAngleZ = -0.28F - pecWave;
	}
}
