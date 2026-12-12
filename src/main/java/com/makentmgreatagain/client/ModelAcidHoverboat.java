package com.makentmgreatagain.client;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import net.minecraft.client.model.ModelBase;
import net.minecraft.client.model.ModelRenderer;
import net.minecraft.entity.Entity;

/**
 * 欧罗巴「耐酸钛铅气垫船」HBM × Minecraft 工业风格 3D 模型（256×128 像素贴图图集）：
 * <ul>
 *   <li>底层分段防酸黑胶充气围裙 + 侧向气囊防撞包边；</li>
 *   <li>铆接钛铅装甲主船体、嵌入式防滑钢格栅驾驶舱底板与船艏防浪鼻/黄黑防撞杠；</li>
 *   <li>双侧黄黑警示条浮筒、防滚架与警示信标灯、双联卤素探照灯；</li>
 *   <li>开放式驾驶舱：防酸座椅、带 CRT 示波器与指针表的斜置仪表台、联动转向操纵杆与钢框装甲挡风玻璃；</li>
 *   <li>尾部动力舱（散热百叶+铜质散热鳍+双排气管）与双导管推进风机（对转桨叶+转向联动双尾舵）。</li>
 * </ul>
 */
@SideOnly(Side.CLIENT)
public class ModelAcidHoverboat extends ModelBase {

	private final ModelRenderer hullRoot;
	private final ModelRenderer fanRotorLeft;
	private final ModelRenderer fanRotorRight;
	private final ModelRenderer rudderLeft;
	private final ModelRenderer rudderRight;
	private final ModelRenderer yokePivot;

	private final ModelRenderer windscreenGlassRoot;

	public ModelAcidHoverboat() {
		this.textureWidth = 256;
		this.textureHeight = 128;

		this.hullRoot = new ModelRenderer(this, 0, 0);
		this.hullRoot.setRotationPoint(0.0F, 0.0F, 0.0F);

		// ---- 1. 底层黑胶耐酸充气气垫围裙（Y: 21..24，贴地/贴液面） ----
		addChildBox(this.hullRoot, 0, 0, -13.0F, 21.0F, -18.0F, 26, 3, 36, false);
		addChildBox(this.hullRoot, 64, 82, 13.0F, 21.0F, -15.0F, 1, 3, 30, false);
		addChildBox(this.hullRoot, 64, 82, -14.0F, 21.0F, -15.0F, 1, 3, 30, true);
		addChildBox(this.hullRoot, 128, 16, -11.0F, 21.0F, 18.0F, 22, 3, 4, false);
		addChildBox(this.hullRoot, 128, 24, -8.0F, 22.0F, 22.0F, 16, 2, 2, false);
		addChildBox(this.hullRoot, 182, 16, -11.0F, 21.0F, -21.0F, 22, 3, 3, false);

		// ---- 2. 主钛铅复合装甲船体甲板（Y: 18..21） ----
		addChildBox(this.hullRoot, 0, 40, -12.0F, 18.0F, -19.0F, 24, 3, 37, false);
		addChildBox(this.hullRoot, 190, 0, -10.0F, 18.0F, 18.0F, 20, 3, 4, false);
		addChildBox(this.hullRoot, 190, 8, -7.0F, 19.0F, 22.0F, 14, 2, 3, false);

		// ---- 3. 装甲舷墙（Z: -8..+14，与引擎舱/船艏盖齐平零重叠）、黄黑警示浮筒、船艏检修盖与防撞杠 ----
		addChildBox(this.hullRoot, 0, 82, 9.0F, 14.0F, -8.0F, 3, 4, 22, false);
		addChildBox(this.hullRoot, 0, 82, -12.0F, 14.0F, -8.0F, 3, 4, 22, true);
		addChildBox(this.hullRoot, 128, 35, 12.0F, 16.0F, -11.0F, 2, 3, 22, false);
		addChildBox(this.hullRoot, 128, 35, -14.0F, 16.0F, -11.0F, 2, 3, 22, true);
		addChildBox(this.hullRoot, 166, 24, -9.0F, 15.0F, 14.0F, 18, 3, 7, false);
		addChildBox(this.hullRoot, 218, 24, -8.0F, 16.0F, 21.0F, 16, 2, 2, false);

		// 船艏双联装甲卤素探照灯
		addChildBox(this.hullRoot, 198, 62, 5.0F, 13.0F, 18.0F, 3, 2, 3, false);
		addChildBox(this.hullRoot, 198, 62, -8.0F, 13.0F, 18.0F, 3, 2, 3, true);

		// ---- 4. 尾部动力舱、双排气管（立于引擎舱顶部，与涵道和防滚架完全错开）与防滚架/警示灯 ----
		addChildBox(this.hullRoot, 128, 0, -10.0F, 13.0F, -18.0F, 20, 5, 10, false);
		addChildBox(this.hullRoot, 188, 62, 8.0F, 9.0F, -11.0F, 2, 4, 2, false);
		addChildBox(this.hullRoot, 188, 62, -10.0F, 9.0F, -11.0F, 2, 4, 2, true);

		addChildBox(this.hullRoot, 178, 62, 9.0F, 8.0F, -8.0F, 2, 6, 2, false);
		addChildBox(this.hullRoot, 178, 62, -11.0F, 8.0F, -8.0F, 2, 6, 2, true);
		addChildBox(this.hullRoot, 128, 62, -11.0F, 6.0F, -8.0F, 22, 2, 2, false);
		addChildBox(this.hullRoot, 212, 62, 9.0F, 5.0F, -8.0F, 2, 1, 2, false);
		addChildBox(this.hullRoot, 212, 62, -11.0F, 5.0F, -8.0F, 2, 1, 2, false);

		// ---- 5. 驾驶舱座椅、控制台、斜置 CRT 仪表屏、转向操纵杆与挡风框架 ----
		addChildBox(this.hullRoot, 178, 46, -5.0F, 17.0F, -6.0F, 10, 1, 8, false);
		addChildBox(this.hullRoot, 216, 46, -5.0F, 10.0F, -7.0F, 10, 7, 2, false);
		addChildBox(this.hullRoot, 178, 35, -8.0F, 12.0F, 10.0F, 16, 6, 4, false);

		// 斜置 CRT 示波器仪表屏（立于控制台顶面，零穿模）
		ModelRenderer consoleScreen = new ModelRenderer(this, 220, 35);
		consoleScreen.addBox(-6.0F, -3.0F, -1.0F, 12, 3, 2);
		consoleScreen.setRotationPoint(0.0F, 12.0F, 11.2F);
		consoleScreen.rotateAngleX = -0.36F;
		this.hullRoot.addChild(consoleScreen);

		// 联动转向操纵杆（位于 CRT 仪表屏下方立面，绝不遮挡屏幕）
		this.yokePivot = new ModelRenderer(this, 190, 86);
		this.yokePivot.setRotationPoint(0.0F, 13.8F, 9.4F);
		this.yokePivot.addBox(-4.0F, -0.5F, -0.5F, 8, 1, 1);
		addChildBox(this.yokePivot, 210, 86, 3.0F, -1.5F, -0.5F, 1, 2, 1, false);
		addChildBox(this.yokePivot, 210, 86, -4.0F, -1.5F, -0.5F, 1, 2, 1, true);
		this.hullRoot.addChild(this.yokePivot);

		// 后掠钢制挡风框
		ModelRenderer windscreenFrame = new ModelRenderer(this, 190, 82);
		windscreenFrame.setRotationPoint(0.0F, 12.0F, 13.5F);
		windscreenFrame.rotateAngleX = 0.26F;
		windscreenFrame.addBox(-7.0F, -6.0F, -0.5F, 14, 1, 1);
		addChildBox(windscreenFrame, 222, 82, 6.0F, -5.0F, -0.5F, 1, 5, 1, false);
		addChildBox(windscreenFrame, 222, 82, -7.0F, -5.0F, -0.5F, 1, 5, 1, true);
		this.hullRoot.addChild(windscreenFrame);

		// 半透明防酸石英挡风玻璃（独立透明通道渲染，不进入发光层）
		this.windscreenGlassRoot = new ModelRenderer(this, 128, 96);
		this.windscreenGlassRoot.setRotationPoint(0.0F, 12.0F, 13.5F);
		this.windscreenGlassRoot.rotateAngleX = 0.26F;
		this.windscreenGlassRoot.addBox(-6.0F, -5.0F, -0.5F, 12, 5, 1);

		// ---- 6. 尾部双导管工业推进风机（含八角削角风罩、电机舱、旋转桨叶、联动尾舵） ----
		FanAssembly leftFan = buildFanAssembly(6.0F, 8.0F, -15.0F);
		FanAssembly rightFan = buildFanAssembly(-6.0F, 8.0F, -15.0F);
		this.fanRotorLeft = leftFan.rotor;
		this.rudderLeft = leftFan.rudder;
		this.fanRotorRight = rightFan.rotor;
		this.rudderRight = rightFan.rudder;
	}

	private FanAssembly buildFanAssembly(float cx, float cy, float cz) {
		ModelRenderer duct = new ModelRenderer(this, 128, 72);
		duct.setRotationPoint(cx, cy, cz);

		// 上下左右装甲导风罩
		addChildBox(duct, 128, 72, -5.0F, -5.0F, -3.0F, 10, 1, 6, false);
		addChildBox(duct, 128, 72, -5.0F, 4.0F, -3.0F, 10, 1, 6, false);
		addChildBox(duct, 162, 72, 4.0F, -4.0F, -3.0F, 1, 8, 6, false);
		addChildBox(duct, 162, 72, -5.0F, -4.0F, -3.0F, 1, 8, 6, true);

		// 内四角斜切加强角撑（纯方块拼出工业八角涵道质感）
		addChildBox(duct, 178, 72, 3.0F, -4.0F, -3.0F, 1, 1, 6, false);
		addChildBox(duct, 178, 72, -4.0F, -4.0F, -3.0F, 1, 1, 6, false);
		addChildBox(duct, 178, 72, 3.0F, 3.0F, -3.0F, 1, 1, 6, false);
		addChildBox(duct, 178, 72, -4.0F, 3.0F, -3.0F, 1, 1, 6, false);

		// 进气十字支架与中心铸铁电机舱（支架缩于电机舱内部，杜绝共面 Z-fighting）
		addChildBox(duct, 194, 72, -4.0F, -0.5F, 1.3F, 8, 1, 1, false);
		addChildBox(duct, 214, 72, -0.5F, -4.0F, 1.3F, 1, 8, 1, false);
		addChildBox(duct, 128, 82, -1.5F, -1.5F, -2.5F, 3, 3, 5, false);

		// 旋转四叶金属推进桨（黄漆警示桨尖）
		ModelRenderer rotor = new ModelRenderer(this, 128, 104);
		rotor.setRotationPoint(0.0F, 0.0F, 0.0F);
		rotor.addBox(-4.0F, -0.5F, -0.5F, 8, 1, 1);
		addChildBox(rotor, 148, 104, -0.5F, -4.0F, -0.5F, 1, 8, 1, false);
		duct.addChild(rotor);

		// 尾部可动方向舵片（随 A/D 转向实时偏转）
		ModelRenderer rudder = new ModelRenderer(this, 178, 82);
		rudder.setRotationPoint(0.0F, 0.0F, -3.1F);
		rudder.addBox(-0.5F, -4.0F, -3.0F, 1, 8, 3);
		duct.addChild(rudder);

		this.hullRoot.addChild(duct);
		return new FanAssembly(rotor, rudder);
	}

	private void addChildBox(ModelRenderer parent, int u, int v, float x, float y, float z, int w, int h, int d, boolean mirror) {
		ModelRenderer box = new ModelRenderer(this, u, v);
		box.mirror = mirror;
		box.addBox(x, y, z, w, h, d);
		parent.addChild(box);
	}

	public void applyPose(float fanDegrees, float steerNorm) {
		float fanRad = fanDegrees * (float) (Math.PI / 180.0D);
		this.fanRotorLeft.rotateAngleZ = fanRad;
		this.fanRotorRight.rotateAngleZ = -fanRad;

		float rudderYaw = -steerNorm * 0.48F;
		this.rudderLeft.rotateAngleY = rudderYaw;
		this.rudderRight.rotateAngleY = rudderYaw;
		this.yokePivot.rotateAngleZ = steerNorm * 0.42F;
	}

	public void renderOpaque(float scale) {
		this.hullRoot.render(scale);
	}

	public void renderGlass(float scale) {
		this.windscreenGlassRoot.render(scale);
	}

	@Override
	public void render(Entity entity, float limbSwing, float limbSwingAmount, float ageInTicks, float netHeadYaw, float headPitch, float scale) {
		renderOpaque(scale);
	}

	private static final class FanAssembly {
		final ModelRenderer rotor;
		final ModelRenderer rudder;

		FanAssembly(ModelRenderer rotor, ModelRenderer rudder) {
			this.rotor = rotor;
			this.rudder = rudder;
		}
	}
}
