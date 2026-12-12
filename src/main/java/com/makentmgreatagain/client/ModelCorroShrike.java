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
 * 「蚀甲酸鸦」(Corro-Shrike) HBM 异虫(Glyphid)风几丁质重喙掠食飞兽 3D 模型（64×64）：
 * <ul>
 *   <li>仿照 HBM 异虫风格的分段背甲脊板、三瓣式裂合口器（上凿喙 + 左右外张钳颌）、骨翅肋膜翼与紧实 1×1 穿行轮廓；</li>
 *   <li>采用 {@code partialTicks} 全帧率插值驱动振翅、机身反相起伏与啄墙猛凿动作。</li>
 * </ul>
 */
@SideOnly(Side.CLIENT)
public class ModelCorroShrike extends ModelBase {

	private final ModelRenderer thorax;
	private final ModelRenderer dorsalArmor;
	private final ModelRenderer abdomen;
	private final ModelRenderer tailSpike;
	private final ModelRenderer head;
	private final ModelRenderer beakUpper;
	private final ModelRenderer beakHook;
	private final ModelRenderer mandibleLeft;
	private final ModelRenderer mandibleRight;
	private final ModelRenderer wingSparLeft;
	private final ModelRenderer wingMembraneLeft;
	private final ModelRenderer wingOuterLeft;
	private final ModelRenderer wingSparRight;
	private final ModelRenderer wingMembraneRight;
	private final ModelRenderer wingOuterRight;
	private final ModelRenderer clawLeft;
	private final ModelRenderer clawRight;

	private float interpPhase;
	private float interpGlide;
	private boolean isPecking;

	public ModelCorroShrike() {
		this.textureWidth = 64;
		this.textureHeight = 64;

		// 紧凑几丁质胸甲主体（适配 1×1 洞口穿行）
		this.thorax = new ModelRenderer(this, 0, 0);
		this.thorax.addBox(-2.5F, -2.5F, -4.0F, 5, 5, 8);
		this.thorax.setRotationPoint(0.0F, 18.2F, 0.0F);

		// 异虫风叠层背甲脊板
		this.dorsalArmor = new ModelRenderer(this, 0, 13);
		this.dorsalArmor.addBox(-3.0F, -3.4F, -3.5F, 6, 2, 7);
		this.dorsalArmor.setRotationPoint(0.0F, 0.0F, 0.0F);
		this.dorsalArmor.rotateAngleX = 0.08F;
		this.thorax.addChild(this.dorsalArmor);

		// 分段锥形腹部 + 骨刺尾针
		this.abdomen = new ModelRenderer(this, 26, 0);
		this.abdomen.addBox(-2.0F, -1.8F, 0.0F, 4, 3, 6);
		this.abdomen.setRotationPoint(0.0F, 0.2F, 3.4F);
		this.abdomen.rotateAngleX = -0.12F;
		this.thorax.addChild(this.abdomen);

		this.tailSpike = new ModelRenderer(this, 46, 0);
		this.tailSpike.addBox(-1.0F, -1.0F, 0.0F, 2, 2, 5);
		this.tailSpike.setRotationPoint(0.0F, -0.2F, 5.4F);
		this.tailSpike.rotateAngleX = -0.08F;
		this.abdomen.addChild(this.tailSpike);

		// 棱角掠食头甲
		this.head = new ModelRenderer(this, 26, 10);
		this.head.addBox(-2.5F, -2.5F, -4.0F, 5, 4, 5);
		this.head.setRotationPoint(0.0F, -0.8F, -3.4F);
		this.thorax.addChild(this.head);

		// HBM 异虫式三瓣破墙重喙：上凿骨喙 + 下弯钢尖 + 左右开合钳颌
		this.beakUpper = new ModelRenderer(this, 46, 10);
		this.beakUpper.addBox(-1.0F, -1.5F, -4.5F, 2, 2, 5);
		this.beakUpper.setRotationPoint(0.0F, -0.6F, -3.6F);
		this.head.addChild(this.beakUpper);

		this.beakHook = new ModelRenderer(this, 46, 18);
		this.beakHook.addBox(-1.0F, -0.5F, -1.5F, 2, 2, 2);
		this.beakHook.setRotationPoint(0.0F, 0.4F, -4.2F);
		this.beakUpper.addChild(this.beakHook);

		this.mandibleLeft = new ModelRenderer(this, 26, 20);
		this.mandibleLeft.addBox(-0.5F, -1.0F, -3.8F, 1, 2, 4);
		this.mandibleLeft.setRotationPoint(1.5F, 0.8F, -3.2F);
		this.head.addChild(this.mandibleLeft);

		this.mandibleRight = new ModelRenderer(this, 26, 20);
		this.mandibleRight.mirror = true;
		this.mandibleRight.addBox(-0.5F, -1.0F, -3.8F, 1, 2, 4);
		this.mandibleRight.setRotationPoint(-1.5F, 0.8F, -3.2F);
		this.head.addChild(this.mandibleRight);

		// 几丁质骨梁 + 褶皱翼膜（双段重叠零缝隙）
		this.wingSparLeft = new ModelRenderer(this, 0, 24);
		this.wingSparLeft.addBox(-0.5F, -1.0F, -1.0F, 8, 2, 2);
		this.wingSparLeft.setRotationPoint(2.2F, -1.4F, -2.0F);
		this.thorax.addChild(this.wingSparLeft);

		this.wingMembraneLeft = new ModelRenderer(this, 0, 29);
		this.wingMembraneLeft.addBox(-0.5F, -0.5F, 0.5F, 8, 1, 5);
		this.wingMembraneLeft.setRotationPoint(0.0F, 0.2F, 0.0F);
		this.wingSparLeft.addChild(this.wingMembraneLeft);

		this.wingOuterLeft = new ModelRenderer(this, 0, 36);
		this.wingOuterLeft.addBox(-0.6F, -0.5F, -0.8F, 8, 1, 5);
		this.wingOuterLeft.setRotationPoint(7.2F, 0.0F, 0.2F);
		this.wingSparLeft.addChild(this.wingOuterLeft);

		this.wingSparRight = new ModelRenderer(this, 0, 24);
		this.wingSparRight.mirror = true;
		this.wingSparRight.addBox(-7.5F, -1.0F, -1.0F, 8, 2, 2);
		this.wingSparRight.setRotationPoint(-2.2F, -1.4F, -2.0F);
		this.thorax.addChild(this.wingSparRight);

		this.wingMembraneRight = new ModelRenderer(this, 0, 29);
		this.wingMembraneRight.mirror = true;
		this.wingMembraneRight.addBox(-7.5F, -0.5F, 0.5F, 8, 1, 5);
		this.wingMembraneRight.setRotationPoint(0.0F, 0.2F, 0.0F);
		this.wingSparRight.addChild(this.wingMembraneRight);

		this.wingOuterRight = new ModelRenderer(this, 0, 36);
		this.wingOuterRight.mirror = true;
		this.wingOuterRight.addBox(-7.4F, -0.5F, -0.8F, 8, 1, 5);
		this.wingOuterRight.setRotationPoint(-7.2F, 0.0F, 0.2F);
		this.wingSparRight.addChild(this.wingOuterRight);

		// 节肢倒钩攀墙爪
		this.clawLeft = new ModelRenderer(this, 36, 20);
		this.clawLeft.addBox(-0.8F, 0.0F, -1.0F, 2, 3, 2);
		this.clawLeft.setRotationPoint(1.8F, 2.2F, 0.0F);
		this.clawLeft.rotateAngleX = 0.55F;
		this.thorax.addChild(this.clawLeft);

		this.clawRight = new ModelRenderer(this, 36, 20);
		this.clawRight.mirror = true;
		this.clawRight.addBox(-1.2F, 0.0F, -1.0F, 2, 3, 2);
		this.clawRight.setRotationPoint(-1.8F, 2.2F, 0.0F);
		this.clawRight.rotateAngleX = 0.55F;
		this.thorax.addChild(this.clawRight);
	}

	@Override
	public void setLivingAnimations(EntityLivingBase entity, float limbSwing, float limbSwingAmount, float partialTicks) {
		if(entity instanceof EntityEuropaFlier) {
			EntityEuropaFlier bird = (EntityEuropaFlier) entity;
			this.interpPhase = bird.prevWingPhase + (bird.wingPhase - bird.prevWingPhase) * partialTicks;
			this.interpGlide = bird.prevGlideBlend + (bird.glideBlend - bird.prevGlideBlend) * partialTicks;
			this.isPecking = bird.isPeckingVisual();
		} else {
			this.interpPhase = 0.0F;
			this.interpGlide = 0.0F;
			this.isPecking = false;
		}
	}

	@Override
	public void render(Entity entity, float limbSwing, float limbSwingAmount, float ageInTicks, float netHeadYaw, float headPitch, float scale) {
		setRotationAngles(limbSwing, limbSwingAmount, ageInTicks, netHeadYaw, headPitch, scale, entity);
		this.thorax.render(scale);
	}

	@Override
	public void setRotationAngles(float limbSwing, float limbSwingAmount, float ageInTicks, float netHeadYaw, float headPitch, float scale, Entity entity) {
		float phase = this.interpPhase;
		float g = this.interpGlide;

		// 强有力异虫膜翼高频扑击 + 机身反相上下震荡
		float amp = this.isPecking ? 0.80F : 0.64F;
		float flapInnerZ = MathHelper.sin(phase) * amp - 0.06F;
		float flapOuterZ = MathHelper.sin(phase - 0.85F) * (amp * 0.85F) + 0.14F;
		float glideInnerZ = -0.14F;
		float glideOuterZ = 0.24F;

		float innerZ = flapInnerZ + (glideInnerZ - flapInnerZ) * g;
		float outerZ = flapOuterZ + (glideOuterZ - flapOuterZ) * g;

		this.wingSparLeft.rotateAngleY = -0.22F;
		this.wingSparLeft.rotateAngleZ = innerZ;
		this.wingOuterLeft.rotateAngleY = -0.14F;
		this.wingOuterLeft.rotateAngleZ = outerZ;

		this.wingSparRight.rotateAngleY = 0.22F;
		this.wingSparRight.rotateAngleZ = -innerZ;
		this.wingOuterRight.rotateAngleY = 0.14F;
		this.wingOuterRight.rotateAngleZ = -outerZ;

		this.thorax.rotationPointY = 18.2F + (1.0F - g) * (-MathHelper.sin(phase) * 0.55F);

		// 啄墙 / 扑击：头部猛前砸 + 异虫式双侧钳颌张合！
		if(this.isPecking) {
			float snap = MathHelper.sin(ageInTicks * 1.8F);
			this.head.rotateAngleX = 0.36F + snap * 0.28F;
			this.mandibleLeft.rotateAngleY = -0.28F - Math.abs(snap) * 0.25F;
			this.mandibleRight.rotateAngleY = 0.28F + Math.abs(snap) * 0.25F;
			this.mandibleLeft.rotateAngleX = 0.20F;
			this.mandibleRight.rotateAngleX = 0.20F;
			this.thorax.rotateAngleX = 0.16F;
		} else {
			this.head.rotateAngleX = 0.06F;
			float idleJaw = 0.06F + MathHelper.sin(ageInTicks * 0.18F) * 0.04F;
			this.mandibleLeft.rotateAngleY = -idleJaw;
			this.mandibleRight.rotateAngleY = idleJaw;
			this.mandibleLeft.rotateAngleX = 0.05F;
			this.mandibleRight.rotateAngleX = 0.05F;
			this.thorax.rotateAngleX = 0.0F;
		}

		this.abdomen.rotateAngleX = -0.12F + MathHelper.sin(phase - 0.6F) * 0.08F;
	}
}
