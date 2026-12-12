package com.makentmgreatagain.client;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import net.minecraft.client.model.ModelBase;
import net.minecraft.client.model.ModelRenderer;
import net.minecraft.util.MathHelper;

/**
 * 「渊底酸蜈」(Abyssal Acid Centipede) HBM 异虫风无裂缝多体节 3D 模型（128×64）：
 * <ul>
 *   <li>头节 14px、中节核心 15px / 背甲 14px、尾节 14px（全部略大于 0.84 格体节中心距），
 *       即使 90° 垂直爬墙弯折也能严丝合缝咬合，彻底消除断节缝隙；</li>
 *   <li>宽 1 格扁宽几丁质骨脊背甲、毒颚钳、感化触须、分叉尾钳与行波双段节肢步足。</li>
 * </ul>
 */
@SideOnly(Side.CLIENT)
public class ModelSeabedCentipede extends ModelBase {

	private final ModelRenderer headPlate;
	private final ModelRenderer mandibleLeft;
	private final ModelRenderer mandibleRight;
	private final ModelRenderer antennaLeft;
	private final ModelRenderer antennaRight;

	private final ModelRenderer bodyCore;
	private final ModelRenderer bodyCarapace;
	private final ModelRenderer spineLeft;
	private final ModelRenderer spineRight;

	private final ModelRenderer tailCore;
	private final ModelRenderer cerciLeft;
	private final ModelRenderer cerciRight;

	private final ModelRenderer legUpperLeft;
	private final ModelRenderer legLowerLeft;
	private final ModelRenderer legUpperRight;
	private final ModelRenderer legLowerRight;

	public ModelSeabedCentipede() {
		this.textureWidth = 128;
		this.textureHeight = 64;

		// --- 头部（长 14px：z=-6..+8，向后延伸无缝衔接第 1 节） ---
		this.headPlate = new ModelRenderer(this, 0, 0);
		this.headPlate.addBox(-6.0F, -3.0F, -6.0F, 12, 6, 14);
		this.headPlate.setRotationPoint(0.0F, 0.0F, 0.0F);

		this.mandibleLeft = new ModelRenderer(this, 54, 0);
		this.mandibleLeft.addBox(-1.0F, -1.0F, -6.0F, 2, 3, 6);
		this.mandibleLeft.setRotationPoint(3.6F, 1.0F, -5.2F);
		this.headPlate.addChild(this.mandibleLeft);

		this.mandibleRight = new ModelRenderer(this, 54, 0);
		this.mandibleRight.mirror = true;
		this.mandibleRight.addBox(-1.0F, -1.0F, -6.0F, 2, 3, 6);
		this.mandibleRight.setRotationPoint(-3.6F, 1.0F, -5.2F);
		this.headPlate.addChild(this.mandibleRight);

		this.antennaLeft = new ModelRenderer(this, 54, 10);
		this.antennaLeft.addBox(-0.5F, -0.5F, -7.0F, 1, 1, 7);
		this.antennaLeft.setRotationPoint(3.2F, -2.0F, -5.5F);
		this.headPlate.addChild(this.antennaLeft);

		this.antennaRight = new ModelRenderer(this, 54, 10);
		this.antennaRight.mirror = true;
		this.antennaRight.addBox(-0.5F, -0.5F, -7.0F, 1, 1, 7);
		this.antennaRight.setRotationPoint(-3.2F, -2.0F, -5.5F);
		this.headPlate.addChild(this.antennaRight);

		// --- 中段体节（核心 15px + 叠瓦背甲 14px，与 0.84 格间距完美咬合） ---
		this.bodyCore = new ModelRenderer(this, 0, 20);
		this.bodyCore.addBox(-6.0F, -2.5F, -7.5F, 12, 6, 15);
		this.bodyCore.setRotationPoint(0.0F, 0.0F, 0.0F);

		this.bodyCarapace = new ModelRenderer(this, 0, 42);
		this.bodyCarapace.addBox(-7.0F, -4.0F, -7.0F, 14, 3, 14);
		this.bodyCarapace.setRotationPoint(0.0F, 0.0F, 0.0F);
		this.bodyCore.addChild(this.bodyCarapace);

		this.spineLeft = new ModelRenderer(this, 88, 32);
		this.spineLeft.addBox(0.0F, -1.0F, -1.5F, 3, 2, 3);
		this.spineLeft.setRotationPoint(6.2F, -2.4F, 0.0F);
		this.spineLeft.rotateAngleY = -0.30F;
		this.bodyCore.addChild(this.spineLeft);

		this.spineRight = new ModelRenderer(this, 88, 32);
		this.spineRight.mirror = true;
		this.spineRight.addBox(-3.0F, -1.0F, -1.5F, 3, 2, 3);
		this.spineRight.setRotationPoint(-6.2F, -2.4F, 0.0F);
		this.spineRight.rotateAngleY = 0.30F;
		this.bodyCore.addChild(this.spineRight);

		// --- 尾部（长 14px：z=-8..+6，向前深嵌前节零缝隙！） ---
		this.tailCore = new ModelRenderer(this, 72, 0);
		this.tailCore.addBox(-5.0F, -2.2F, -8.0F, 10, 5, 14);
		this.tailCore.setRotationPoint(0.0F, 0.0F, 0.0F);

		this.cerciLeft = new ModelRenderer(this, 72, 20);
		this.cerciLeft.addBox(-1.0F, -1.0F, 0.0F, 2, 2, 8);
		this.cerciLeft.setRotationPoint(2.6F, -0.5F, 5.2F);
		this.cerciLeft.rotateAngleY = 0.28F;
		this.cerciLeft.rotateAngleX = 0.14F;
		this.tailCore.addChild(this.cerciLeft);

		this.cerciRight = new ModelRenderer(this, 72, 20);
		this.cerciRight.mirror = true;
		this.cerciRight.addBox(-1.0F, -1.0F, 0.0F, 2, 2, 8);
		this.cerciRight.setRotationPoint(-2.6F, -0.5F, 5.2F);
		this.cerciRight.rotateAngleY = -0.28F;
		this.cerciRight.rotateAngleX = 0.14F;
		this.tailCore.addChild(this.cerciRight);

		// --- 分段节肢步足 ---
		this.legUpperLeft = new ModelRenderer(this, 72, 32);
		this.legUpperLeft.addBox(0.0F, -1.0F, -1.0F, 5, 2, 2);
		this.legUpperLeft.setRotationPoint(5.2F, 1.5F, 0.0F);

		this.legLowerLeft = new ModelRenderer(this, 72, 38);
		this.legLowerLeft.addBox(-1.0F, 0.0F, -1.0F, 2, 5, 2);
		this.legLowerLeft.setRotationPoint(4.5F, 0.2F, 0.0F);
		this.legLowerLeft.rotateAngleZ = 0.25F;
		this.legUpperLeft.addChild(this.legLowerLeft);

		this.legUpperRight = new ModelRenderer(this, 72, 32);
		this.legUpperRight.mirror = true;
		this.legUpperRight.addBox(-5.0F, -1.0F, -1.0F, 5, 2, 2);
		this.legUpperRight.setRotationPoint(-5.2F, 1.5F, 0.0F);

		this.legLowerRight = new ModelRenderer(this, 72, 38);
		this.legLowerRight.mirror = true;
		this.legLowerRight.addBox(-1.0F, 0.0F, -1.0F, 2, 5, 2);
		this.legLowerRight.setRotationPoint(-4.5F, 0.2F, 0.0F);
		this.legLowerRight.rotateAngleZ = -0.25F;
		this.legUpperRight.addChild(this.legLowerRight);
	}

	public void renderHead(float scale, float walkPhase, boolean biting, float ageInTicks) {
		float jaw = biting ? (0.48F + MathHelper.sin(ageInTicks * 1.8F) * 0.22F)
				: (0.14F + MathHelper.sin(ageInTicks * 0.16F) * 0.06F);
		this.mandibleLeft.rotateAngleY = -jaw;
		this.mandibleRight.rotateAngleY = jaw;

		float antWave = MathHelper.sin(ageInTicks * 0.26F) * 0.14F;
		this.antennaLeft.rotateAngleY = -0.35F + antWave;
		this.antennaLeft.rotateAngleX = -0.18F + MathHelper.cos(ageInTicks * 0.22F) * 0.08F;
		this.antennaRight.rotateAngleY = 0.35F - antWave;
		this.antennaRight.rotateAngleX = -0.18F - MathHelper.cos(ageInTicks * 0.22F) * 0.08F;

		this.headPlate.render(scale);
		renderLegPair(scale, walkPhase, 0);
	}

	public void renderBodySegment(float scale, float walkPhase, int segIndex) {
		this.bodyCore.render(scale);
		renderLegPair(scale, walkPhase, segIndex);
	}

	public void renderTail(float scale, float walkPhase, int segIndex, float ageInTicks) {
		float wiggle = MathHelper.sin(ageInTicks * 0.14F) * 0.08F;
		this.cerciLeft.rotateAngleY = 0.26F + wiggle;
		this.cerciRight.rotateAngleY = -0.26F - wiggle;
		this.tailCore.render(scale);
		renderLegPair(scale, walkPhase, segIndex);
	}

	private void renderLegPair(float scale, float walkPhase, int segIndex) {
		float phL = walkPhase - segIndex * 0.95F;
		float phR = phL + (float) Math.PI;

		this.legUpperLeft.rotateAngleY = MathHelper.sin(phL) * 0.45F;
		this.legUpperLeft.rotateAngleZ = 0.28F + Math.max(0.0F, MathHelper.cos(phL)) * -0.32F;
		this.legLowerLeft.rotateAngleZ = 0.28F + Math.max(0.0F, MathHelper.cos(phL)) * 0.22F;

		this.legUpperRight.rotateAngleY = -MathHelper.sin(phR) * 0.45F;
		this.legUpperRight.rotateAngleZ = -0.28F - Math.max(0.0F, MathHelper.cos(phR)) * -0.32F;
		this.legLowerRight.rotateAngleZ = -0.28F - Math.max(0.0F, MathHelper.cos(phR)) * 0.22F;

		this.legUpperLeft.render(scale);
		this.legUpperRight.render(scale);
	}
}
