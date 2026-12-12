package com.makentmgreatagain.client;

import org.lwjgl.opengl.GL11;

import com.makentmgreatagain.europa.entity.EntityAcidPetrel;
import com.makentmgreatagain.europa.entity.EntityEuropaFlier;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import net.minecraft.client.model.ModelBase;
import net.minecraft.client.model.ModelRenderer;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.util.MathHelper;

/**
 * 「酸海鸥」(Acid Gull) 多形态 3D 模型（64×32）：
 * <ul>
 *   <li>支持 8 种差异化形态特征：普通掠海、高冠羽、宽翼信天翁（延展翼尖）、猛禽钩喙眉骨、燕尾长翎、领翎绒颈、双羽角、稀有王冠长翎；</li>
 *   <li>携带攻击性喙爪的个体显示加长下弯猛禽喙钩与锋利前伸爪刺，俯冲攻击时利爪向前张开；</li>
 *   <li>停栖与停肩时双翼沿躯干后折贴背，零穿模。</li>
 * </ul>
 */
@SideOnly(Side.CLIENT)
public class ModelAcidPetrel extends ModelBase {

	private final ModelRenderer body;
	private final ModelRenderer breastKeel;
	private final ModelRenderer neckRuff;
	private final ModelRenderer neckHead;
	private final ModelRenderer beak;
	private final ModelRenderer beakHook;
	private final ModelRenderer crestFront;
	private final ModelRenderer crestRear;
	private final ModelRenderer royalCrown;
	private final ModelRenderer hornLeft;
	private final ModelRenderer hornRight;
	private final ModelRenderer browLeft;
	private final ModelRenderer browRight;
	private final ModelRenderer tail;
	private final ModelRenderer tailForkLeft;
	private final ModelRenderer tailForkRight;
	private final ModelRenderer wingInnerLeft;
	private final ModelRenderer wingOuterLeft;
	private final ModelRenderer wingTipLeft;
	private final ModelRenderer wingInnerRight;
	private final ModelRenderer wingOuterRight;
	private final ModelRenderer wingTipRight;
	private final ModelRenderer legLeft;
	private final ModelRenderer footLeft;
	private final ModelRenderer talonLeft;
	private final ModelRenderer legRight;
	private final ModelRenderer footRight;
	private final ModelRenderer talonRight;

	private float interpPhase;
	private float interpPerch;
	private float interpGlide;

	public ModelAcidPetrel() {
		this.textureWidth = 64;
		this.textureHeight = 32;

		// 流线狭长海鸟躯干
		this.body = new ModelRenderer(this, 0, 0);
		this.body.addBox(-2.0F, -2.0F, -4.5F, 4, 4, 9);
		this.body.setRotationPoint(0.0F, 18.8F, 0.0F);

		this.breastKeel = new ModelRenderer(this, 26, 0);
		this.breastKeel.addBox(-1.5F, 1.2F, -3.5F, 3, 2, 6);
		this.breastKeel.setRotationPoint(0.0F, 0.0F, 0.0F);
		this.body.addChild(this.breastKeel);

		// 领翎型 / 王冠型：厚实蓬松颈胸绒领
		this.neckRuff = new ModelRenderer(this, 46, 12);
		this.neckRuff.addBox(-2.5F, -1.0F, -1.5F, 5, 2, 3);
		this.neckRuff.setRotationPoint(0.0F, -0.4F, -3.6F);
		this.body.addChild(this.neckRuff);

		// 头部 + 冠羽 + 双角 + 猛禽眉骨 + 喙 + 猛禽弯钩喙尖
		this.neckHead = new ModelRenderer(this, 0, 13);
		this.neckHead.addBox(-1.5F, -2.5F, -4.0F, 3, 3, 4);
		this.neckHead.setRotationPoint(0.0F, -1.0F, -3.8F);
		this.body.addChild(this.neckHead);

		this.beak = new ModelRenderer(this, 14, 13);
		this.beak.addBox(-0.8F, -0.8F, -3.5F, 2, 1, 4);
		this.beak.setRotationPoint(-0.2F, -0.6F, -3.5F);
		this.beak.rotateAngleX = 0.12F;
		this.neckHead.addChild(this.beak);

		// 攻击性弯钩猛禽喙尖（仅携带攻击性喙爪的个体显示）
		this.beakHook = new ModelRenderer(this, 14, 13);
		this.beakHook.addBox(-0.5F, -0.2F, -1.6F, 1, 2, 2);
		this.beakHook.setRotationPoint(0.2F, -0.2F, -3.1F);
		this.beakHook.rotateAngleX = 0.52F;
		this.beak.addChild(this.beakHook);

		// 冠羽（冠羽型 / 猛禽型 / 王冠型显示）
		this.crestFront = new ModelRenderer(this, 46, 6);
		this.crestFront.addBox(-0.5F, -2.4F, -0.5F, 1, 3, 2);
		this.crestFront.setRotationPoint(0.0F, -2.2F, -2.6F);
		this.crestFront.rotateAngleX = -0.48F;
		this.neckHead.addChild(this.crestFront);

		this.crestRear = new ModelRenderer(this, 46, 6);
		this.crestRear.addBox(-0.5F, -2.8F, -0.5F, 1, 3, 2);
		this.crestRear.setRotationPoint(0.0F, -2.2F, -1.1F);
		this.crestRear.rotateAngleX = -0.72F;
		this.neckHead.addChild(this.crestRear);

		// 王冠型：高耸中央王冠羽翎
		this.royalCrown = new ModelRenderer(this, 40, 26);
		this.royalCrown.addBox(-0.5F, -3.8F, -0.5F, 1, 4, 2);
		this.royalCrown.setRotationPoint(0.0F, -2.4F, -1.9F);
		this.royalCrown.rotateAngleX = -0.32F;
		this.neckHead.addChild(this.royalCrown);

		// 双角型：两侧后掠耳羽角
		this.hornLeft = new ModelRenderer(this, 53, 6);
		this.hornLeft.addBox(-0.5F, -2.8F, -0.5F, 1, 3, 1);
		this.hornLeft.setRotationPoint(1.25F, -2.2F, -1.6F);
		this.hornLeft.rotateAngleX = -0.46F;
		this.hornLeft.rotateAngleZ = 0.48F;
		this.neckHead.addChild(this.hornLeft);

		this.hornRight = new ModelRenderer(this, 53, 6);
		this.hornRight.mirror = true;
		this.hornRight.addBox(-0.5F, -2.8F, -0.5F, 1, 3, 1);
		this.hornRight.setRotationPoint(-1.25F, -2.2F, -1.6F);
		this.hornRight.rotateAngleX = -0.46F;
		this.hornRight.rotateAngleZ = -0.48F;
		this.neckHead.addChild(this.hornRight);

		// 猛禽型：凌厉眉骨饰羽
		this.browLeft = new ModelRenderer(this, 30, 26);
		this.browLeft.addBox(-0.4F, -0.5F, -1.5F, 1, 1, 3);
		this.browLeft.setRotationPoint(1.3F, -2.1F, -2.4F);
		this.browLeft.rotateAngleZ = -0.18F;
		this.neckHead.addChild(this.browLeft);

		this.browRight = new ModelRenderer(this, 30, 26);
		this.browRight.mirror = true;
		this.browRight.addBox(-0.6F, -0.5F, -1.5F, 1, 1, 3);
		this.browRight.setRotationPoint(-1.3F, -2.1F, -2.4F);
		this.browRight.rotateAngleZ = 0.18F;
		this.neckHead.addChild(this.browRight);

		// 楔形尾羽 + 燕尾/王冠 V 形长尾翎
		this.tail = new ModelRenderer(this, 26, 8);
		this.tail.addBox(-2.0F, -0.5F, 0.0F, 4, 1, 6);
		this.tail.setRotationPoint(0.0F, -0.5F, 4.0F);
		this.body.addChild(this.tail);

		this.tailForkLeft = new ModelRenderer(this, 0, 26);
		this.tailForkLeft.addBox(-0.5F, -0.5F, 0.0F, 1, 1, 5);
		this.tailForkLeft.setRotationPoint(1.2F, 0.0F, 5.2F);
		this.tailForkLeft.rotateAngleY = 0.28F;
		this.tailForkLeft.rotateAngleX = 0.06F;
		this.tail.addChild(this.tailForkLeft);

		this.tailForkRight = new ModelRenderer(this, 0, 26);
		this.tailForkRight.mirror = true;
		this.tailForkRight.addBox(-0.5F, -0.5F, 0.0F, 1, 1, 5);
		this.tailForkRight.setRotationPoint(-1.2F, 0.0F, 5.2F);
		this.tailForkRight.rotateAngleY = -0.28F;
		this.tailForkRight.rotateAngleX = 0.06F;
		this.tail.addChild(this.tailForkRight);

		// 双段后掠翼 + 宽翼型延展信天翁主羽翼尖
		this.wingInnerLeft = new ModelRenderer(this, 0, 20);
		this.wingInnerLeft.addBox(-0.6F, -0.5F, -1.5F, 8, 1, 5);
		this.wingInnerLeft.setRotationPoint(1.8F, -1.2F, -1.5F);
		this.body.addChild(this.wingInnerLeft);

		this.wingOuterLeft = new ModelRenderer(this, 26, 20);
		this.wingOuterLeft.addBox(-0.6F, -0.5F, -1.0F, 8, 1, 4);
		this.wingOuterLeft.setRotationPoint(7.0F, 0.0F, 0.2F);
		this.wingInnerLeft.addChild(this.wingOuterLeft);

		this.wingTipLeft = new ModelRenderer(this, 14, 26);
		this.wingTipLeft.addBox(-0.4F, -0.5F, -1.0F, 4, 1, 3);
		this.wingTipLeft.setRotationPoint(7.2F, 0.0F, 0.5F);
		this.wingOuterLeft.addChild(this.wingTipLeft);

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

		this.wingTipRight = new ModelRenderer(this, 14, 26);
		this.wingTipRight.mirror = true;
		this.wingTipRight.addBox(-3.6F, -0.5F, -1.0F, 4, 1, 3);
		this.wingTipRight.setRotationPoint(-7.2F, 0.0F, 0.5F);
		this.wingOuterRight.addChild(this.wingTipRight);

		// 细腿 + 蹼足 + 猛禽攻击利爪（停栖时脚底与爪尖齐平于 Y=23.9，绝不扎进肩膀或地面）
		this.legLeft = new ModelRenderer(this, 46, 0);
		this.legLeft.addBox(-0.5F, 0.0F, -0.5F, 1, 3, 1);
		this.legLeft.setRotationPoint(1.2F, 1.8F, 0.2F);
		this.body.addChild(this.legLeft);

		this.footLeft = new ModelRenderer(this, 50, 0);
		this.footLeft.addBox(-1.0F, 0.0F, -2.0F, 2, 1, 3);
		this.footLeft.setRotationPoint(0.0F, 2.2F, 0.0F);
		this.legLeft.addChild(this.footLeft);

		this.talonLeft = new ModelRenderer(this, 46, 0);
		this.talonLeft.addBox(-0.5F, 0.0F, -2.0F, 1, 1, 2);
		this.talonLeft.setRotationPoint(0.0F, 0.0F, -1.6F);
		this.footLeft.addChild(this.talonLeft);

		this.legRight = new ModelRenderer(this, 46, 0);
		this.legRight.addBox(-0.5F, 0.0F, -0.5F, 1, 3, 1);
		this.legRight.setRotationPoint(-1.2F, 1.8F, 0.2F);
		this.body.addChild(this.legRight);

		this.footRight = new ModelRenderer(this, 50, 0);
		this.footRight.addBox(-1.0F, 0.0F, -2.0F, 2, 1, 3);
		this.footRight.setRotationPoint(0.0F, 2.2F, 0.0F);
		this.legRight.addChild(this.footRight);

		this.talonRight = new ModelRenderer(this, 46, 0);
		this.talonRight.mirror = true;
		this.talonRight.addBox(-0.5F, 0.0F, -2.0F, 1, 1, 2);
		this.talonRight.setRotationPoint(0.0F, 0.0F, -1.6F);
		this.footRight.addChild(this.talonRight);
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

		boolean broadWing = false;
		if(entity instanceof EntityAcidPetrel) {
			EntityAcidPetrel gull = (EntityAcidPetrel) entity;
			int morph = gull.getMorphType();
			boolean combat = gull.hasCombatBeakTalons();
			boolean hasCrest = (morph == EntityAcidPetrel.MORPH_CRESTED
					|| morph == EntityAcidPetrel.MORPH_RAPTOR
					|| morph == EntityAcidPetrel.MORPH_ROYAL);
			boolean isRoyal = (morph == EntityAcidPetrel.MORPH_ROYAL);
			boolean isHorned = (morph == EntityAcidPetrel.MORPH_HORNED);
			boolean isRaptor = (morph == EntityAcidPetrel.MORPH_RAPTOR);
			boolean hasRuff = (morph == EntityAcidPetrel.MORPH_RUFFED || isRoyal);
			boolean hasFork = (morph == EntityAcidPetrel.MORPH_FORKTAIL || isRoyal);
			broadWing = (morph == EntityAcidPetrel.MORPH_BROADWING);

			this.crestFront.showModel = hasCrest;
			this.crestRear.showModel = hasCrest;
			this.royalCrown.showModel = isRoyal;
			this.hornLeft.showModel = isHorned;
			this.hornRight.showModel = isHorned;
			this.browLeft.showModel = isRaptor;
			this.browRight.showModel = isRaptor;
			this.neckRuff.showModel = hasRuff;
			this.tailForkLeft.showModel = hasFork;
			this.tailForkRight.showModel = hasFork;
			this.wingTipLeft.showModel = broadWing && this.interpPerch < 0.65F;
			this.wingTipRight.showModel = broadWing && this.interpPerch < 0.65F;
			this.beakHook.showModel = combat;
			this.talonLeft.showModel = combat;
			this.talonRight.showModel = combat;
		} else {
			this.crestFront.showModel = false;
			this.crestRear.showModel = false;
			this.royalCrown.showModel = false;
			this.hornLeft.showModel = false;
			this.hornRight.showModel = false;
			this.browLeft.showModel = false;
			this.browRight.showModel = false;
			this.neckRuff.showModel = false;
			this.tailForkLeft.showModel = false;
			this.tailForkRight.showModel = false;
			this.wingTipLeft.showModel = false;
			this.wingTipRight.showModel = false;
			this.beakHook.showModel = false;
			this.talonLeft.showModel = false;
			this.talonRight.showModel = false;
		}

		if(broadWing && this.interpPerch < 0.5F) {
			GL11.glPushMatrix();
			GL11.glScalef(1.12F, 1.0F, 1.04F);
			this.body.render(scale);
			GL11.glPopMatrix();
		} else {
			this.body.render(scale);
		}
	}

	@Override
	public void setRotationAngles(float limbSwing, float limbSwingAmount, float ageInTicks, float netHeadYaw, float headPitch, float scale, Entity entity) {
		float p = this.interpPerch;
		float g = this.interpGlide;
		float phase = this.interpPhase;
		boolean attacking = (entity instanceof EntityEuropaFlier) && ((EntityEuropaFlier) entity).isPeckingVisual();
		boolean shoulder = (entity instanceof EntityAcidPetrel) && ((EntityAcidPetrel) entity).isShoulderPerched();
		int shoulderSide = (entity instanceof EntityAcidPetrel) ? ((EntityAcidPetrel) entity).getShoulderSide() : 0;
		boolean happy = (entity instanceof EntityAcidPetrel) && ((EntityAcidPetrel) entity).happyAnimTicks > 0;
		boolean carrying = (entity instanceof EntityAcidPetrel) && ((EntityAcidPetrel) entity).getCarriedDisplayStack() != null;

		float flapInnerZ = MathHelper.sin(phase) * 0.62F - 0.06F;
		float flapOuterZ = MathHelper.sin(phase - 0.85F) * 0.56F + 0.08F;
		float glideInnerZ = -0.10F + MathHelper.sin(ageInTicks * 0.07F) * 0.04F;
		float glideOuterZ = 0.16F + MathHelper.sin(ageInTicks * 0.07F) * 0.03F;

		float flyInnerZ = flapInnerZ + (glideInnerZ - flapInnerZ) * g;
		float flyOuterZ = flapOuterZ + (glideOuterZ - flapOuterZ) * g;
		float flyInnerY = -0.16F;
		float flyOuterY = -0.10F;

		float perchInnerY = -1.36F;
		float perchInnerZ = 0.20F;
		float perchOuterY = -0.18F;
		float perchOuterZ = 0.04F;

		// 开心互动（喂食/口哨应答/归还战利品）：即使在停肩或停栖时也会俏皮轻扑双翼
		if(happy && p > 0.5F) {
			float flutter = MathHelper.sin(ageInTicks * 1.15F);
			perchInnerY = -0.92F + flutter * 0.18F;
			perchInnerZ = -0.12F + flutter * 0.34F;
			perchOuterZ = 0.16F - flutter * 0.18F;
		}

		float innerY = flyInnerY + (perchInnerY - flyInnerY) * p;
		float innerZ = flyInnerZ + (perchInnerZ - flyInnerZ) * p;
		float outerY = flyOuterY + (perchOuterY - flyOuterY) * p;
		float outerZ = flyOuterZ + (perchOuterZ - flyOuterZ) * p;

		// 贴身俯冲啄抓时双翼后掠收拢呈猛禽扑击姿态
		if(attacking && p < 0.5F) {
			innerY -= 0.42F;
			outerY -= 0.22F;
			innerZ = -0.18F + MathHelper.sin(ageInTicks * 1.1F) * 0.14F;
			outerZ = 0.12F;
		}

		this.wingInnerLeft.rotateAngleY = innerY;
		this.wingInnerLeft.rotateAngleZ = innerZ;
		this.wingOuterLeft.rotateAngleY = outerY;
		this.wingOuterLeft.rotateAngleZ = outerZ;

		this.wingInnerRight.rotateAngleY = -innerY;
		this.wingInnerRight.rotateAngleZ = -innerZ;
		this.wingOuterRight.rotateAngleY = -outerY;
		this.wingOuterRight.rotateAngleZ = -outerZ;

		float heave = (1.0F - p) * (1.0F - g) * (-MathHelper.sin(phase) * 0.45F);
		float jab = attacking ? (MathHelper.sin(ageInTicks * 1.45F) * 0.22F) : 0.0F;
		float happyBob = happy ? (Math.abs(MathHelper.sin(ageInTicks * 0.9F)) * -0.45F) : 0.0F;
		this.body.rotationPointY = 18.8F + heave + happyBob;
		this.body.rotateAngleX = -0.18F * p + (attacking ? (0.34F + jab * 0.5F) : 0.0F);

		// 鲜活的鸟类头部动态：左顾右盼（快转+凝视停顿）、好奇歪头、轻点点头；停肩时主动避开玩家头部防穿脸
		float headYawRad;
		float headPitchRad;
		float headRollRad;
		if(attacking) {
			headYawRad = 0.0F;
			headPitchRad = 0.36F + jab;
			headRollRad = 0.0F;
		} else {
			int eid = (entity != null) ? entity.getEntityId() : 1;
			float cycle = (ageInTicks + (eid * 17.3F)) * (p > 0.5F ? 0.026F : 0.020F);
			int step = MathHelper.floor_float(cycle);
			float frac = cycle - step;
			// 鸟类特征：前 18% 时间利落转头，随后 82% 专注停顿凝视
			float t = MathHelper.clamp_float(frac * 5.5F, 0.0F, 1.0F);
			float ease = t * t * (3.0F - 2.0F * t);

			float y0 = gullHashSigned(eid, step, 1);
			float y1 = gullHashSigned(eid, step + 1, 1);
			float p0 = gullHashSigned(eid, step, 2);
			float p1 = gullHashSigned(eid, step + 1, 2);
			float r0 = gullHashSigned(eid, step, 3);
			float r1 = gullHashSigned(eid, step + 1, 3);

			float scanYaw = y0 + (y1 - y0) * ease;
			float scanPitch = p0 + (p1 - p0) * ease;
			float scanRoll = r0 + (r1 - r0) * ease;

			if(shoulder) {
				// 停在左肩(1)偏向正前~左外侧，右肩(2)偏向正前~右外侧，偶尔好奇歪头瞄一眼但不穿进玩家脑袋
				float rawYaw = (shoulderSide == 1)
						? (0.14F + scanYaw * 0.42F)
						: (-0.14F + scanYaw * 0.42F);
				headYawRad = (shoulderSide == 1)
						? MathHelper.clamp_float(rawYaw, -0.14F, 0.62F)
						: MathHelper.clamp_float(rawYaw, -0.62F, 0.14F);
				headPitchRad = 0.12F + scanPitch * 0.18F + MathHelper.sin(ageInTicks * 0.12F + eid) * 0.04F;
				headRollRad = scanRoll * 0.24F;
			} else if(p > 0.5F) {
				// 地面停栖：灵动四处张望 + 好奇歪头
				float baseYaw = MathHelper.clamp_float(netHeadYaw, -45.0F, 45.0F) * (float) (Math.PI / 180.0D);
				headYawRad = MathHelper.clamp_float(baseYaw * 0.45F + scanYaw * 0.56F, -0.78F, 0.78F);
				headPitchRad = 0.14F + scanPitch * 0.22F;
				headRollRad = scanRoll * 0.22F;
			} else {
				// 空中飞行/盘旋：自然左右巡视 + 轻微低头搜寻猎物/落点
				float baseYaw = MathHelper.clamp_float(netHeadYaw, -40.0F, 40.0F) * (float) (Math.PI / 180.0D);
				headYawRad = MathHelper.clamp_float(baseYaw * 0.55F + scanYaw * 0.30F, -0.58F, 0.58F);
				headPitchRad = (carrying ? -0.08F : 0.08F) + scanPitch * 0.12F;
				headRollRad = scanRoll * 0.10F;
			}

			if(happy) {
				headPitchRad += MathHelper.sin(ageInTicks * 0.95F) * 0.22F - 0.10F;
				headRollRad += MathHelper.sin(ageInTicks * 0.55F) * 0.18F;
			}
		}

		this.neckHead.rotateAngleX = headPitchRad;
		this.neckHead.rotateAngleY = headYawRad;
		this.neckHead.rotateAngleZ = headRollRad;

		// 俯冲掠击时猛禽利爪猛烈前探抓挠；停栖/停肩时利爪水平放平贴合接触面，绝不穿进肩部或地板
		float legAngle = attacking ? (-0.95F + jab * 0.4F) : (1.28F * (1.0F - p) + 0.14F * p);
		this.legLeft.rotateAngleX = legAngle;
		this.legRight.rotateAngleX = legAngle;
		float talonCurl = attacking ? 0.65F : ((1.0F - p) * 0.44F);
		this.talonLeft.rotateAngleX = talonCurl;
		this.talonRight.rotateAngleX = talonCurl;
		this.tail.rotateAngleX = -0.10F * p + (1.0F - p) * (0.04F + MathHelper.sin(phase * 0.5F) * 0.05F)
				+ (happy ? MathHelper.sin(ageInTicks * 1.1F) * 0.14F : 0.0F);
	}

	private static float gullHashSigned(int entityId, int step, int channel) {
		int h = entityId * 73856093 ^ step * 19349663 ^ channel * 83492791;
		h = (h ^ (h >>> 13)) * 1274126177;
		h = (h ^ (h >>> 16)) & 0xFFFF;
		return (h / 32767.5F) - 1.0F;
	}

	public ModelRenderer getBodyRenderer() {
		return this.body;
	}

	public ModelRenderer getHeadRenderer() {
		return this.neckHead;
	}
}
