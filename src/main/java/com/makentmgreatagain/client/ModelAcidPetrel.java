package com.makentmgreatagain.client;

import com.makentmgreatagain.europa.entity.EntityEuropaFlier;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import net.minecraft.client.model.ModelBase;
import net.minecraft.client.model.ModelRenderer;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.util.MathHelper;

/**
 * 「氟羽酸鸥」(Acid Petrel) 写实掠海信天翁风 3D 模型（64×32）：
 * <ul>
 *   <li>高帧率 {@code partialTicks} 插值驱动顺滑扑翼、滑翔拱翼与收翅过渡；</li>
 *   <li>停栖收翅采用向后贴背折拢（绕 Y 轴后收 + 轻微下倾），双翼全程保持在地面上方 4px 以上，彻底杜绝穿模到下方方块。</li>
 * </ul>
 */
@SideOnly(Side.CLIENT)
public class ModelAcidPetrel extends ModelBase {

	private final ModelRenderer body;
	private final ModelRenderer breastKeel;
	private final ModelRenderer neckHead;
	private final ModelRenderer beak;
	private final ModelRenderer tail;
	private final ModelRenderer wingInnerLeft;
	private final ModelRenderer wingOuterLeft;
	private final ModelRenderer wingInnerRight;
	private final ModelRenderer wingOuterRight;
	private final ModelRenderer legLeft;
	private final ModelRenderer footLeft;
	private final ModelRenderer legRight;
	private final ModelRenderer footRight;

	private float interpPhase;
	private float interpPerch;
	private float interpGlide;

	public ModelAcidPetrel() {
		this.textureWidth = 64;
		this.textureHeight = 32;

		// 流线狭长海鸟躯干（更贴近信天翁/掠海鸥，去卡通感）
		this.body = new ModelRenderer(this, 0, 0);
		this.body.addBox(-2.0F, -2.0F, -4.5F, 4, 4, 9);
		this.body.setRotationPoint(0.0F, 18.8F, 0.0F);

		// 胸骨龙骨突（增强掠海鸟立体轮廓）
		this.breastKeel = new ModelRenderer(this, 26, 0);
		this.breastKeel.addBox(-1.5F, 1.2F, -3.5F, 3, 2, 6);
		this.breastKeel.setRotationPoint(0.0F, 0.0F, 0.0F);
		this.body.addChild(this.breastKeel);

		// 狭长头部与钩状海鸟喙
		this.neckHead = new ModelRenderer(this, 0, 13);
		this.neckHead.addBox(-1.5F, -2.5F, -4.0F, 3, 3, 4);
		this.neckHead.setRotationPoint(0.0F, -1.0F, -3.8F);
		this.body.addChild(this.neckHead);

		this.beak = new ModelRenderer(this, 14, 13);
		this.beak.addBox(-0.8F, -0.8F, -3.5F, 2, 1, 4);
		this.beak.setRotationPoint(-0.2F, -0.6F, -3.5F);
		this.beak.rotateAngleX = 0.12F;
		this.neckHead.addChild(this.beak);

		// 狭长楔形尾羽
		this.tail = new ModelRenderer(this, 26, 8);
		this.tail.addBox(-2.0F, -0.5F, 0.0F, 4, 1, 6);
		this.tail.setRotationPoint(0.0F, -0.5F, 4.0F);
		this.body.addChild(this.tail);

		// 双段修长后掠鸥翼（左/右，关节重叠 0.6px 零裂缝）
		this.wingInnerLeft = new ModelRenderer(this, 0, 20);
		this.wingInnerLeft.addBox(-0.6F, -0.5F, -1.5F, 8, 1, 5);
		this.wingInnerLeft.setRotationPoint(1.8F, -1.2F, -1.5F);
		this.body.addChild(this.wingInnerLeft);

		this.wingOuterLeft = new ModelRenderer(this, 26, 20);
		this.wingOuterLeft.addBox(-0.6F, -0.5F, -1.0F, 8, 1, 4);
		this.wingOuterLeft.setRotationPoint(7.0F, 0.0F, 0.2F);
		this.wingInnerLeft.addChild(this.wingOuterLeft);

		this.wingInnerRight = new ModelRenderer(this, 0, 20);
		this.wingInnerRight.mirror = true;
		this.wingInnerRight.addBox(-7.4F, -0.5F, -1.5F, 8, 1, 5);
		this.wingInnerRight.setRotationPoint(-1.8F, -1.2F, -1.5F);
		this.body.addChild(this.wingInnerRight);

		this.wingOuterRight = new ModelRenderer(this, 26, 20);
		this.wingOuterRight.mirror = true;
		this.wingOuterRight.addBox(-7.4F, -0.5F, -1.0F, 8, 1, 4);
		this.wingOuterRight.setRotationPoint(-7.0F, 0.0F, 0.2F);
		this.wingInnerRight.addChild(this.wingOuterRight);

		// 细腿 + 蹼足（稳稳落在 Y=24 地面）
		this.legLeft = new ModelRenderer(this, 46, 0);
		this.legLeft.addBox(-0.5F, 0.0F, -0.5F, 1, 3, 1);
		this.legLeft.setRotationPoint(1.2F, 2.2F, 0.2F);
		this.body.addChild(this.legLeft);

		this.footLeft = new ModelRenderer(this, 50, 0);
		this.footLeft.addBox(-1.0F, 0.0F, -2.0F, 2, 1, 3);
		this.footLeft.setRotationPoint(0.0F, 2.4F, 0.0F);
		this.legLeft.addChild(this.footLeft);

		this.legRight = new ModelRenderer(this, 46, 0);
		this.legRight.addBox(-0.5F, 0.0F, -0.5F, 1, 3, 1);
		this.legRight.setRotationPoint(-1.2F, 2.2F, 0.2F);
		this.body.addChild(this.legRight);

		this.footRight = new ModelRenderer(this, 50, 0);
		this.footRight.addBox(-1.0F, 0.0F, -2.0F, 2, 1, 3);
		this.footRight.setRotationPoint(0.0F, 2.4F, 0.0F);
		this.legRight.addChild(this.footRight);
	}

	@Override
	public void setLivingAnimations(EntityLivingBase entity, float limbSwing, float limbSwingAmount, float partialTicks) {
		if(entity instanceof EntityEuropaFlier) {
			EntityEuropaFlier bird = (EntityEuropaFlier) entity;
			this.interpPhase = bird.prevWingPhase + (bird.wingPhase - bird.prevWingPhase) * partialTicks;
			this.interpPerch = bird.prevPerchBlend + (bird.perchBlend - bird.prevPerchBlend) * partialTicks;
			this.interpGlide = bird.prevGlideBlend + (bird.glideBlend - bird.prevGlideBlend) * partialTicks;
		} else {
			this.interpPhase = 0.0F;
			this.interpPerch = 0.0F;
			this.interpGlide = 0.0F;
		}
	}

	@Override
	public void render(Entity entity, float limbSwing, float limbSwingAmount, float ageInTicks, float netHeadYaw, float headPitch, float scale) {
		setRotationAngles(limbSwing, limbSwingAmount, ageInTicks, netHeadYaw, headPitch, scale, entity);
		this.body.render(scale);
	}

	@Override
	public void setRotationAngles(float limbSwing, float limbSwingAmount, float ageInTicks, float netHeadYaw, float headPitch, float scale, Entity entity) {
		float p = this.interpPerch;   // 0=飞行, 1=停栖
		float g = this.interpGlide;   // 0=扑翼, 1=滑翔
		float phase = this.interpPhase;

		// 1. 飞行态翅膀角度（扑翼 ↔ 滑翔平滑插值，带自然下扑机身微升）
		float flapInnerZ = MathHelper.sin(phase) * 0.62F - 0.06F;
		float flapOuterZ = MathHelper.sin(phase - 0.85F) * 0.56F + 0.08F;
		float glideInnerZ = -0.10F + MathHelper.sin(ageInTicks * 0.07F) * 0.04F;
		float glideOuterZ = 0.16F + MathHelper.sin(ageInTicks * 0.07F) * 0.03F;

		float flyInnerZ = flapInnerZ + (glideInnerZ - flapInnerZ) * g;
		float flyOuterZ = flapOuterZ + (glideOuterZ - flapOuterZ) * g;
		float flyInnerY = -0.16F;
		float flyOuterY = -0.10F;

		// 2. 停栖态收翅角度：绕 Y 轴沿躯干向后折拢（而非向下垂穿地板！），翼尖高度稳稳高于地面 4px+
		float perchInnerY = -1.36F;
		float perchInnerZ = 0.20F;
		float perchOuterY = -0.18F;
		float perchOuterZ = 0.04F;

		float innerY = flyInnerY + (perchInnerY - flyInnerY) * p;
		float innerZ = flyInnerZ + (perchInnerZ - flyInnerZ) * p;
		float outerY = flyOuterY + (perchOuterY - flyOuterY) * p;
		float outerZ = flyOuterZ + (perchOuterZ - flyOuterZ) * p;

		this.wingInnerLeft.rotateAngleY = innerY;
		this.wingInnerLeft.rotateAngleZ = innerZ;
		this.wingOuterLeft.rotateAngleY = outerY;
		this.wingOuterLeft.rotateAngleZ = outerZ;

		this.wingInnerRight.rotateAngleY = -innerY;
		this.wingInnerRight.rotateAngleZ = -innerZ;
		this.wingOuterRight.rotateAngleY = -outerY;
		this.wingOuterRight.rotateAngleZ = -outerZ;

		// 3. 躯干上下微动（扑翼时与翅膀反相起伏，停栖时平稳站立）
		float heave = (1.0F - p) * (1.0F - g) * (-MathHelper.sin(phase) * 0.45F);
		this.body.rotationPointY = 18.8F + heave;
		this.body.rotateAngleX = -0.18F * p;
		this.neckHead.rotateAngleX = 0.16F * p + 0.04F * (1.0F - p);
		this.neckHead.rotateAngleY = MathHelper.clamp_float(netHeadYaw, -55.0F, 55.0F) * (float) (Math.PI / 180.0D);

		// 4. 双足：飞行后收，停栖垂直落地
		float legAngle = 1.28F * (1.0F - p) + 0.18F * p;
		this.legLeft.rotateAngleX = legAngle;
		this.legRight.rotateAngleX = legAngle;
		this.tail.rotateAngleX = -0.10F * p + (1.0F - p) * (0.04F + MathHelper.sin(phase * 0.5F) * 0.05F);
	}
}
