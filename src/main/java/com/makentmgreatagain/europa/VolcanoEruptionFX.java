package com.makentmgreatagain.europa;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.Random;

import com.hbm.particle.ParticleAshes;
import com.hbm.particle.ParticleCoolingTower;
import com.hbm.particle.ParticleDebris;
import com.hbm.particle.ParticleExSmoke;
import com.hbm.particle.ParticleMukeWave;
import com.hbm.particle.ParticleRocketFlame;
import com.hbm.wiaj.WorldInAJar;
import com.makentmgreatagain.init.ModBlocks;
import com.makentmgreatagain.render.ClientScreenShake;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import net.minecraft.block.Block;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.TextureManager;
import net.minecraft.init.Blocks;
import net.minecraft.util.Vec3;
import net.minecraft.world.World;

/**
 * 欧罗巴火山口满凝大喷发 & 玄武岩热液喷口客户端 HBM 原生像素风体积粒子特效控制器：
 * <ul>
 *   <li>全面统一采用 HBM 现代爆炸体系的方块像素风体积粒子（{@link ParticleRocketFlame}、{@link ParticleCoolingTower}、
 *       {@link ParticleExSmoke}、{@link ParticleMukeWave}、{@link ParticleDebris}、{@link ParticleAshes}），
 *       不使用写实模糊贴图的 {@code ParticleMukeCloud/ParticleMukeFlash}，画面与 MC/HBM 画风高度统一；</li>
 *   <li>火山大喷发包含完整的四幕（4 秒地震蓄压 → 冲击波环 + 巨型像素炽焰爆团 + 飞溅火山弹主爆 → 持续 12 秒、冲天高度超火山本身近百格的烈焰与火山灰巨型蘑菇云 → 炽热凝晶矿飞砸内外岩壁与漫天火山灰沉降）。</li>
 * </ul>
 */
@SideOnly(Side.CLIENT)
public final class VolcanoEruptionFX {

	private static final class ActivePre {
		final double cx, cy, cz;
		int age;
		final int maxAge = 80;

		ActivePre(double cx, double cy, double cz) {
			this.cx = cx;
			this.cy = cy;
			this.cz = cz;
		}
	}

	private static final class ActivePlume {
		final double cx, cy, cz;
		int age;
		final int maxAge = 240; // 12 秒完整大喷发与余韵

		ActivePlume(double cx, double cy, double cz) {
			this.cx = cx;
			this.cy = cy;
			this.cz = cz;
		}
	}

	private static final class BallisticChunk {
		final double sx, sy, sz;
		final double tx, ty, tz;
		final double apexBoost;
		final int flightTicks;
		int age;

		BallisticChunk(int sx, int sy, int sz, int tx, int ty, int tz, int flightTicks) {
			this.sx = sx + 0.5D;
			this.sy = sy + 0.8D;
			this.sz = sz + 0.5D;
			this.tx = tx + 0.5D;
			this.ty = ty + 0.5D;
			this.tz = tz + 0.5D;
			this.flightTicks = Math.max(8, flightTicks);
			double horiz = Math.sqrt((tx - sx) * (tx - sx) + (tz - sz) * (tz - sz));
			// 飞向外壁的远距矿块高高越过火山口缘（高抛物线），飞向内壁的弧线略紧凑但同样富有冲击感
			this.apexBoost = (horiz > 14.5D)
					? (30.0D + Math.min(22.0D, horiz * 0.65D))
					: (13.0D + Math.min(16.0D, Math.abs(ty - sy) * 0.45D + 4.0D));
		}
	}

	private static final List<ActivePre> PRE_LIST = new ArrayList<ActivePre>();
	private static final List<ActivePlume> PLUME_LIST = new ArrayList<ActivePlume>();
	private static final List<BallisticChunk> CHUNK_LIST = new ArrayList<BallisticChunk>();

	private VolcanoEruptionFX() {}

	public static void clearAll() {
		PRE_LIST.clear();
		PLUME_LIST.clear();
		CHUNK_LIST.clear();
	}

	/** 检查视角 220 格范围内是否存在正在进行的火山蓄压或大喷发，用于在雾效中确保炽焰喷柱穿透雾霾可见。 */
	public static boolean hasActiveEruptionNear(net.minecraft.entity.EntityLivingBase view) {
		if(view == null || (PRE_LIST.isEmpty() && PLUME_LIST.isEmpty())) return false;
		double maxSq = 220.0D * 220.0D;
		for(int i = 0; i < PLUME_LIST.size(); i++) {
			ActivePlume p = PLUME_LIST.get(i);
			double dx = p.cx - view.posX, dy = p.cy - view.posY, dz = p.cz - view.posZ;
			if(dx * dx + dy * dy + dz * dz <= maxSq) return true;
		}
		for(int i = 0; i < PRE_LIST.size(); i++) {
			ActivePre p = PRE_LIST.get(i);
			double dx = p.cx - view.posX, dy = p.cy - view.posY, dz = p.cz - view.posZ;
			if(dx * dx + dy * dy + dz * dz <= maxSq) return true;
		}
		return false;
	}

	// =========================================================================
	// 热液喷口客户端平滑体积粒子（替代原版 cloud / reddust 解决渲染瑕疵，高度 4~11 格）
	// =========================================================================

	public static void tickVentWarning(World world, int x, int y, int z, boolean firstTick) {
		Minecraft mc = Minecraft.getMinecraft();
		if(mc == null || mc.thePlayer == null || mc.effectRenderer == null) return;
		double cx = x + 0.5D, cy = y + 1.05D, cz = z + 0.5D;
		if(mc.thePlayer.getDistanceSq(cx, cy, cz) > 96.0D * 96.0D) return;

		if(firstTick) {
			world.playSound(cx, cy, cz, "liquid.lavapop", 0.65F, 0.85F, false);
		}
		if((world.getTotalWorldTime() & 1L) == 0L) {
			ParticleCoolingTower steam = new ParticleCoolingTower(mc.renderEngine, world, cx, cy, cz);
			steam.setBaseScale(0.32F);
			steam.setMaxScale(1.15F);
			steam.setLift(0.24F);
			steam.setLife(20);
			steam.setStrafe(0.03F);
			steam.noWind();
			steam.alphaMod(0.32F);
			mc.effectRenderer.addEffect(steam);
		}
	}

	public static void tickVentJet(World world, int x, int y, int z, int cycleTick, int jetHeight) {
		Minecraft mc = Minecraft.getMinecraft();
		if(mc == null || mc.thePlayer == null || mc.effectRenderer == null) return;
		double cx = x + 0.5D, baseY = y + 1.0D, cz = z + 0.5D;
		if(mc.thePlayer.getDistanceSq(cx, baseY, cz) > 112.0D * 112.0D) return;

		Random rand = world.rand;
		if(cycleTick == 0 || cycleTick == 20 || cycleTick == 38) {
			world.playSound(cx, baseY + 1.5D, cz, "random.fizz", 0.78F, 0.68F + rand.nextFloat() * 0.22F, false);
		}

		// 根据本轮随机高度 (4..11) 精确标定上升初速度，让平滑高温射流柱刚好冲到目标高度并自然散开
		// ParticleRocketFlame 每 tick 衰减 0.91 -> 总上升距离 ≈ v0 / 0.09
		double targetSpeed = (jetHeight * 0.092D) * (0.92D + rand.nextDouble() * 0.16D);
		int flameLife = Math.max(14, Math.min(30, 10 + jetHeight * 2));

		TextureManager tm = mc.renderEngine;
		// 核心炽热流体焰柱（HBM ParticleRocketFlame：炽橙渐变为蒸汽烟，无锯齿白块）
		if((cycleTick & 1) == 0) {
			ParticleRocketFlame jet = new ParticleRocketFlame(tm, world,
					cx + (rand.nextDouble() - 0.5D) * 0.14D,
					baseY + 0.05D,
					cz + (rand.nextDouble() - 0.5D) * 0.14D);
			jet.setScale(0.28F + rand.nextFloat() * 0.12F);
			jet.setMaxAge(flameLife);
			jet.motionX = (rand.nextDouble() - 0.5D) * 0.025D;
			jet.motionY = targetSpeed;
			jet.motionZ = (rand.nextDouble() - 0.5D) * 0.025D;
			mc.effectRenderer.addEffect(jet);
		}

		// 柔和半透明高温蒸汽壳（HBM ParticleCoolingTower，平滑透明雾感）
		if((cycleTick % 3) == 0) {
			ParticleCoolingTower steam = new ParticleCoolingTower(tm, world,
					cx + (rand.nextDouble() - 0.5D) * 0.18D,
					baseY + 0.2D,
					cz + (rand.nextDouble() - 0.5D) * 0.18D);
			steam.setBaseScale(0.28F);
			steam.setMaxScale(1.15F + jetHeight * 0.08F);
			steam.setLift((float) (targetSpeed * 0.52D));
			steam.setLife(flameLife + 8);
			steam.setStrafe(0.035F);
			steam.noWind();
			steam.alphaMod(0.28F);
			steam.motionY = targetSpeed * 0.72D;
			mc.effectRenderer.addEffect(steam);
		}

		// 少量炽热岩浆火星（原生 lava 粒子无锯齿且很有热液感）
		if((cycleTick % 4) == 0) {
			world.spawnParticle("lava", cx, baseY + 0.15D, cz, 0.0D, 0.35D + jetHeight * 0.03D, 0.0D);
		}
	}

	// =========================================================================
	// 火山口满凝大喷发（4 秒地震蓄压 + 12 秒超百格冲天火山喷柱与冲击波）
	// =========================================================================

	public static void startPreEruption(int cx, int cy, int cz) {
		Minecraft mc = Minecraft.getMinecraft();
		if(mc == null || mc.theWorld == null || mc.thePlayer == null) return;

		double x = cx + 0.5D;
		double y = cy + 1.0D;
		double z = cz + 0.5D;
		double dist = mc.thePlayer.getDistance(x, y, z);

		if(dist < 180.0D) {
			float falloff = (float) Math.max(0.18D, 1.0D - dist / 180.0D);
			ClientScreenShake.start(80, 2.2F * falloff);
			mc.theWorld.playSound(x, y, z, "ambient.weather.thunder", 4.5F * falloff, 0.40F, false);
			mc.theWorld.playSound(x, y, z, "mob.enderdragon.growl", 4.0F * falloff, 0.36F, false);
			mc.theWorld.playSound(x, y, z, "random.fizz", 2.2F * falloff, 0.50F, false);
		}
		PRE_LIST.add(new ActivePre(x, y, z));
	}

	public static void startMainEruption(int cx, int cy, int cz, int[] arcs) {
		Minecraft mc = Minecraft.getMinecraft();
		if(mc == null || mc.theWorld == null || mc.thePlayer == null || mc.effectRenderer == null) return;

		World world = mc.theWorld;
		TextureManager tm = mc.renderEngine;
		double x = cx + 0.5D;
		double y = cy + 1.0D;
		double z = cz + 0.5D;
		double dist = mc.thePlayer.getDistance(x, y, z);

		// 1. 极具冲击力的多层重型音爆（220 格内震撼可闻）
		if(dist < 220.0D) {
			float shakeFalloff = (float) Math.max(0.0D, 1.0D - dist / 170.0D);
			if(shakeFalloff > 0.02F) {
				ClientScreenShake.start(105, 7.8F * shakeFalloff);
			}
			if(dist < 90.0D) {
				world.playSound(x, y + 6.0D, z, "hbm:weapon.explosionLargeNear", 8.0F, 0.58F, false);
				world.playSound(x, y + 6.0D, z, "hbm:block.rbmk_explosion", 6.5F, 0.66F, false);
				world.playSound(x, y + 10.0D, z, "hbm:weapon.mukeExplosion", 5.5F, 0.72F, false);
				world.playSound(x, y + 8.0D, z, "ambient.weather.thunder", 6.5F, 0.42F, false);
			} else {
				world.playSound(x, y + 10.0D, z, "hbm:weapon.explosionLargeFar", 7.5F, 0.62F, false);
				world.playSound(x, y + 12.0D, z, "ambient.weather.thunder", 6.0F, 0.42F, false);
			}
		}

		// 2. 双层 HBM 冲击波光环（沿火山口缘水平轰然扩散，无违和写实贴图）
		ParticleMukeWave waveInner = new ParticleMukeWave(tm, world, x, y + 14.0D, z);
		waveInner.setup(55.0F, 30);
		mc.effectRenderer.addEffect(waveInner);

		ParticleMukeWave waveOuter = new ParticleMukeWave(tm, world, x, y + 24.0D, z);
		waveOuter.setup(115.0F, 52);
		mc.effectRenderer.addEffect(waveOuter);

		// 3. 纯 HBM 现代爆炸风格（参照 ExplosionCreator）：巨型像素风炽焰喷爆 + 冲天核心火柱 + 3D 飞溅火山弹
		Random rand = world.rand;
		for(int i = 0; i < 36; i++) {
			double a = (Math.PI * 2.0D * i) / 36.0D + rand.nextDouble() * 0.14D;
			double radSpd = 0.85D + rand.nextDouble() * 1.15D;
			double upSpd = 1.8D + rand.nextDouble() * 3.0D;
			ParticleRocketFlame burst = new ParticleRocketFlame(tm, world,
					x + Math.cos(a) * 2.2D, y + 1.8D + rand.nextDouble() * 2.5D, z + Math.sin(a) * 2.2D);
			burst.setScale(3.6F + rand.nextFloat() * 2.4F);
			burst.setMaxAge(90 + rand.nextInt(55));
			burst.noClip = true;
			burst.motionX = Math.cos(a) * radSpd;
			burst.motionY = upSpd;
			burst.motionZ = Math.sin(a) * radSpd;
			mc.effectRenderer.addEffect(burst);
		}
		for(int i = 0; i < 24; i++) {
			ParticleRocketFlame core = new ParticleRocketFlame(tm, world,
					x + (rand.nextDouble() - 0.5D) * 5.0D,
					y + 1.5D + rand.nextDouble() * 4.5D,
					z + (rand.nextDouble() - 0.5D) * 5.0D);
			core.setScale(3.2F + rand.nextFloat() * 2.4F);
			core.setMaxAge(140 + rand.nextInt(70));
			core.noClip = true;
			core.motionX = (rand.nextDouble() - 0.5D) * 0.42D;
			core.motionY = 3.6D + rand.nextDouble() * 4.2D; // 冲天 60~110+ 格！
			core.motionZ = (rand.nextDouble() - 0.5D) * 0.42D;
			mc.effectRenderer.addEffect(core);
		}
		// 喷射 14 块真实 3D 翻滚火山玄武岩/凝晶矿碎块（ParticleDebris，自带尾烟）
		spawnVolcanicDebris(world, rand, x, y + 3.0D, z, 14, 1.35F);

		PLUME_LIST.add(new ActivePlume(x, y, z));

		// 4. 注册全部凝晶矿抛射弹道（70% 内壁 + 30% 飞越口缘砸向外壁）
		if(arcs != null && arcs.length >= 7) {
			int count = arcs.length / 7;
			for(int i = 0; i < count; i++) {
				int base = i * 7;
				CHUNK_LIST.add(new BallisticChunk(
						arcs[base], arcs[base + 1], arcs[base + 2],
						arcs[base + 3], arcs[base + 4], arcs[base + 5],
						arcs[base + 6]));
			}
		}
	}

	/** 抛出若干块真实 3D 翻滚火山玄武岩/凝晶矿碎块（沿用 HBM ExplosionCreator 的 ParticleDebris 体系）。 */
	private static void spawnVolcanicDebris(World world, Random rand, double x, double y, double z, int count, float velocity) {
		Minecraft mc = Minecraft.getMinecraft();
		if(mc == null || mc.effectRenderer == null) return;
		Block basalt = (com.hbm.blocks.ModBlocks.basalt != null) ? com.hbm.blocks.ModBlocks.basalt : Blocks.obsidian;
		Block sinter = (ModBlocks.ore_volcanic_sinter != null) ? ModBlocks.ore_volcanic_sinter : basalt;
		Block basaltSmooth = (com.hbm.blocks.ModBlocks.basalt_smooth != null) ? com.hbm.blocks.ModBlocks.basalt_smooth : basalt;

		for(int c = 0; c < count; c++) {
			Vec3 motion = Vec3.createVectorHelper(velocity * (0.75D + rand.nextDouble() * 0.55D), 0.0D, 0.0D);
			motion.rotateAroundZ((float) -Math.toRadians(52.0D + rand.nextFloat() * 28.0D));
			motion.rotateAroundY((float) (rand.nextDouble() * Math.PI * 2.0D));

			ParticleDebris debris = new ParticleDebris(world,
					x + (rand.nextDouble() - 0.5D) * 4.0D,
					y + rand.nextDouble() * 2.0D,
					z + (rand.nextDouble() - 0.5D) * 4.0D,
					motion.xCoord, motion.yCoord, motion.zCoord);
			WorldInAJar wiaj = new WorldInAJar(3, 3, 3);
			// 拼出不规则的 2~4 格火山岩炸裂碎块
			wiaj.setBlock(1, 1, 1, (rand.nextInt(3) == 0) ? sinter : basalt, 0);
			if(rand.nextBoolean()) wiaj.setBlock(1, 2, 1, basaltSmooth, 0);
			if(rand.nextBoolean()) wiaj.setBlock(2, 1, 1, basalt, 0);
			if(rand.nextInt(3) == 0) wiaj.setBlock(1, 1, 2, (rand.nextBoolean() ? sinter : basaltSmooth), 0);
			debris.world = wiaj;
			mc.effectRenderer.addEffect(debris);
		}
	}

	public static void tick(World world) {
		Minecraft mc = Minecraft.getMinecraft();
		if(world == null || mc == null || mc.effectRenderer == null) return;
		TextureManager tm = mc.renderEngine;
		Random rand = world.rand;

		// 1) 4 秒蓄压前震（HBM 平滑烟团 + 炽焰裂隙脉冲 + 递进地底轰鸣）
		if(!PRE_LIST.isEmpty()) {
			Iterator<ActivePre> it = PRE_LIST.iterator();
			while(it.hasNext()) {
				ActivePre pre = it.next();
				pre.age++;
				if(pre.age > pre.maxAge) {
					it.remove();
					continue;
				}
				double prog = (double) pre.age / (double) pre.maxAge;
				if((pre.age & 1) == 0) {
					int n = 1 + (int) (prog * 3.0D);
					for(int i = 0; i < n; i++) {
						double rx = (rand.nextDouble() - 0.5D) * 8.0D;
						double rz = (rand.nextDouble() - 0.5D) * 8.0D;
						ParticleRocketFlame vent = new ParticleRocketFlame(tm, world,
								pre.cx + rx, pre.cy + 0.3D, pre.cz + rz);
						vent.setScale((float) (0.7F + prog * 1.1F));
						vent.setMaxAge(45 + rand.nextInt(25));
						vent.motionX = rx * 0.03D;
						vent.motionY = 0.65D + prog * 1.45D;
						vent.motionZ = rz * 0.03D;
						mc.effectRenderer.addEffect(vent);
					}
				}
				if((pre.age % 3) == 0) {
					ParticleCoolingTower ash = new ParticleCoolingTower(tm, world,
							pre.cx + (rand.nextDouble() - 0.5D) * 7.0D,
							pre.cy + 1.0D,
							pre.cz + (rand.nextDouble() - 0.5D) * 7.0D);
					ash.setBaseScale(1.6F);
					ash.setMaxScale(6.0F);
					ash.setLift(0.55F);
					ash.setLife(70);
					ash.setStrafe(0.10F);
					ash.noWind();
					ash.alphaMod(0.52F);
					ash.setRBGColorF(0.22F, 0.20F, 0.19F);
					mc.effectRenderer.addEffect(ash);
				}
				if(pre.age == 32 || pre.age == 60) {
					world.playSound(pre.cx, pre.cy + 2.0D, pre.cz, "mob.enderdragon.growl", 3.8F, 0.34F, false);
					world.playSound(pre.cx, pre.cy + 2.0D, pre.cz, "ambient.weather.thunder", 3.5F, 0.45F, false);
				}
			}
		}

		// 2) 12 秒完整大喷发：冲天高度远超火山自身（+90~130 格至 Y=210+）的炽焰立柱 + 巨型暗黑火山灰伞云
		if(!PLUME_LIST.isEmpty()) {
			Iterator<ActivePlume> it = PLUME_LIST.iterator();
			while(it.hasNext()) {
				ActivePlume p = it.next();
				p.age++;
				if(p.age > p.maxAge) {
					it.remove();
					continue;
				}
				double progress = (double) p.age / (double) p.maxAge;
				double intensity = Math.max(0.0D, 1.0D - progress);

				// a) 前 130 tick（6.5 秒）持续向高空猛喷巨型烈焰柱（粒子从火山口一路轰上 +100 格高空！）
				if(p.age <= 130) {
					int flameBurst = (p.age < 55) ? 4 : 2;
					for(int i = 0; i < flameBurst; i++) {
						double a = rand.nextDouble() * Math.PI * 2.0D;
						double rad = rand.nextDouble() * 4.2D;
						ParticleRocketFlame stem = new ParticleRocketFlame(tm, world,
								p.cx + Math.cos(a) * rad,
								p.cy + 1.5D + rand.nextDouble() * 6.0D,
								p.cz + Math.sin(a) * rad);
						stem.setScale((float) (2.2D + intensity * 2.8D));
						stem.setMaxAge(130 + rand.nextInt(70));
						stem.motionX = Math.cos(a) * (0.12D + rand.nextDouble() * 0.22D);
						// 高初速喷射：在 0.91 阻力下，v0 = 5.5..9.5 可飙升 60~105 格高空，远超火山山峰！
						stem.motionY = 4.2D + intensity * 5.2D + rand.nextDouble() * 1.8D;
						stem.motionZ = Math.sin(a) * (0.12D + rand.nextDouble() * 0.22D);
						mc.effectRenderer.addEffect(stem);
					}
				}

				// b) 前 170 tick（8.5 秒）持续翻涌高耸暗灰火山灰立柱 + 高空巨型蘑菇伞云
				if(p.age <= 170 && (p.age & 1) == 0) {
					// 中段直冲云霄的浓厚黑灰火山烟柱
					double colH = Math.min(95.0D, 12.0D + p.age * 1.35D);
					ParticleCoolingTower colAsh = new ParticleCoolingTower(tm, world,
							p.cx + (rand.nextDouble() - 0.5D) * 7.5D,
							p.cy + 6.0D + rand.nextDouble() * Math.min(35.0D, colH),
							p.cz + (rand.nextDouble() - 0.5D) * 7.5D);
					colAsh.setBaseScale(3.5F);
					colAsh.setMaxScale(14.5F);
					colAsh.setLift(1.35F);
					colAsh.setLife(140 + rand.nextInt(50));
					colAsh.setStrafe(0.18F);
					colAsh.noWind();
					colAsh.alphaMod((float) (0.68D * Math.min(1.0D, intensity * 1.4D)));
					float shade = 0.14F + rand.nextFloat() * 0.10F;
					colAsh.setRBGColorF(shade + 0.03F, shade, shade);
					colAsh.motionY = 2.6D + intensity * 2.2D;
					mc.effectRenderer.addEffect(colAsh);

					// 远超火山顶（+75 ~ +115 格）向四周铺开的巨型火山灰蘑菇伞帽
					if(p.age >= 18) {
						double capY = p.cy + Math.min(108.0D, 30.0D + p.age * 1.15D);
						for(int k = 0; k < 2; k++) {
							double a = rand.nextDouble() * Math.PI * 2.0D;
							double r = 4.0D + rand.nextDouble() * (12.0D + p.age * 0.24D);
							ParticleCoolingTower cap = new ParticleCoolingTower(tm, world,
									p.cx + Math.cos(a) * r,
									capY + (rand.nextDouble() - 0.5D) * 8.0D,
									p.cz + Math.sin(a) * r);
							cap.setBaseScale(5.5F);
							cap.setMaxScale(19.0F);
							cap.setLift(0.28F);
							cap.setLife(160 + rand.nextInt(60));
							cap.setStrafe(0.28F);
							cap.noWind();
							cap.alphaMod((float) (0.62D * Math.min(1.0D, intensity * 1.5D)));
							float cShade = 0.12F + rand.nextFloat() * 0.10F;
							cap.setRBGColorF(cShade + 0.02F, cShade, cShade);
							cap.motionX = Math.cos(a) * (0.45D + rand.nextDouble() * 0.45D);
							cap.motionZ = Math.sin(a) * (0.45D + rand.nextDouble() * 0.45D);
							mc.effectRenderer.addEffect(cap);
						}
					}
				}

				// c) 间歇高爆脉动（第 16、36、62 tick 追加三轮像素风烈焰喷爆 + 火山弹 + 二次冲击波回响）
				if(p.age == 16 || p.age == 36 || p.age == 62) {
					double boostH = (p.age == 16) ? 18.0D : (p.age == 36 ? 34.0D : 52.0D);
					for(int i = 0; i < 16; i++) {
						double a = (Math.PI * 2.0D * i) / 16.0D + rand.nextDouble() * 0.2D;
						ParticleRocketFlame sub = new ParticleRocketFlame(tm, world,
								p.cx + Math.cos(a) * 3.0D, p.cy + boostH, p.cz + Math.sin(a) * 3.0D);
						sub.setScale(3.4F + rand.nextFloat() * 1.8F);
						sub.setMaxAge(95 + rand.nextInt(45));
						sub.noClip = true;
						sub.motionX = Math.cos(a) * (0.75D + rand.nextDouble() * 0.45D);
						sub.motionY = 1.8D + rand.nextDouble() * 1.8D;
						sub.motionZ = Math.sin(a) * (0.75D + rand.nextDouble() * 0.45D);
						mc.effectRenderer.addEffect(sub);
					}
					if(p.age == 16) {
						spawnVolcanicDebris(world, rand, p.cx, p.cy + 6.0D, p.cz, 6, 1.2F);
					} else if(p.age == 36) {
						ParticleMukeWave wave2 = new ParticleMukeWave(tm, world, p.cx, p.cy + 30.0D, p.cz);
						wave2.setup(95.0F, 44);
						mc.effectRenderer.addEffect(wave2);
						world.playSound(p.cx, p.cy + 14.0D, p.cz, "hbm:weapon.explosionMedium", 6.0F, 0.60F, false);
					} else if(p.age == 62) {
						world.playSound(p.cx, p.cy + 20.0D, p.cz, "ambient.weather.thunder", 5.5F, 0.46F, false);
					}
				}

				// d) 后段余韵（70..240 tick）：漫天坠落火星与飘落的黑曜火山灰烬（ParticleAshes）
				if(p.age > 70 && (p.age % 3) == 0) {
					for(int i = 0; i < 3; i++) {
						double a = rand.nextDouble() * Math.PI * 2.0D;
						double r = 3.0D + rand.nextDouble() * 26.0D;
						world.spawnParticle("lava",
								p.cx + Math.cos(a) * r,
								p.cy + 24.0D + rand.nextDouble() * 28.0D,
								p.cz + Math.sin(a) * r,
								0.0D, -0.25D, 0.0D);
					}
					for(int i = 0; i < 2; i++) {
						double a = rand.nextDouble() * Math.PI * 2.0D;
						double r = 4.0D + rand.nextDouble() * 34.0D;
						ParticleAshes ash = new ParticleAshes(world,
								p.cx + Math.cos(a) * r,
								p.cy + 42.0D + rand.nextDouble() * 36.0D,
								p.cz + Math.sin(a) * r,
								0.32F + rand.nextFloat() * 0.25F);
						ash.motionX = Math.cos(a) * 0.14D;
						ash.motionY = -0.06D - rand.nextDouble() * 0.06D;
						ash.motionZ = Math.sin(a) * 0.14D;
						mc.effectRenderer.addEffect(ash);
					}
				}
			}
		}

		// 3) 凝晶矿抛射弹道（HBM ParticleRocketFlame 炽热熔岩尾焰 + 撞击岩壁爆花）
		if(!CHUNK_LIST.isEmpty()) {
			Iterator<BallisticChunk> it = CHUNK_LIST.iterator();
			while(it.hasNext()) {
				BallisticChunk c = it.next();
				c.age++;
				double t = Math.min(1.0D, (double) c.age / (double) c.flightTicks);
				double x = c.sx + (c.tx - c.sx) * t;
				double z = c.sz + (c.tz - c.sz) * t;
				double y = c.sy + (c.ty - c.sy) * t + 4.0D * c.apexBoost * t * (1.0D - t);

				// HBM 平滑炽热熔岩矿团尾焰（无锯齿白点）
				if((c.age & 1) == 0 || c.age <= 2) {
					ParticleRocketFlame trail = new ParticleRocketFlame(tm, world, x, y, z);
					trail.setScale(0.55F);
					trail.setMaxAge(28 + rand.nextInt(14));
					trail.motionX = (rand.nextDouble() - 0.5D) * 0.04D;
					trail.motionY = 0.06D;
					trail.motionZ = (rand.nextDouble() - 0.5D) * 0.04D;
					mc.effectRenderer.addEffect(trail);
				}
				world.spawnParticle("lava", x, y, z, 0.0D, 0.04D, 0.0D);

				// 砸中内壁或外壁瞬间：HBM 爆炸烟球 + 火星四溅 + 岩壁撞击声
				if(c.age >= c.flightTicks) {
					ParticleExSmoke hitSmoke = new ParticleExSmoke(tm, world, c.tx, c.ty, c.tz);
					hitSmoke.maxAge = 45 + rand.nextInt(20);
					hitSmoke.motionY = 0.12D;
					mc.effectRenderer.addEffect(hitSmoke);

					ParticleRocketFlame hitFlame = new ParticleRocketFlame(tm, world, c.tx, c.ty, c.tz);
					hitFlame.setScale(0.95F);
					hitFlame.setMaxAge(32);
					hitFlame.motionY = 0.18D;
					mc.effectRenderer.addEffect(hitFlame);

					for(int s = 0; s < 4; s++) {
						world.spawnParticle("lava", c.tx, c.ty, c.tz,
								(rand.nextDouble() - 0.5D) * 0.45D,
								0.18D + rand.nextDouble() * 0.35D,
								(rand.nextDouble() - 0.5D) * 0.45D);
					}
					if(rand.nextInt(3) == 0) {
						world.playSound(c.tx, c.ty, c.tz, "hbm:weapon.explosionSmallNear", 1.25F, 0.85F + rand.nextFloat() * 0.3F, false);
					}
					it.remove();
				}
			}
		}
	}
}
