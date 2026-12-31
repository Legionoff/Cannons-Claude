package dev.legionoff.cannons;

import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/** Predicted trajectory, drawn only for the gunner: small yellow dots and a red ring at the impact. */
public final class Preview {
	private static final DustParticleOptions PATH = new DustParticleOptions(0xFFD23F, 0.7f);
	private static final DustParticleOptions IMPACT = new DustParticleOptions(0xFF2A2A, 1.3f);

	private Preview() {}

	public static void show(ServerPlayer player, CannonEntity cannon) {
		ServerLevel level = (ServerLevel) cannon.level();
		Ammo ammo = cannon.ammo() == null ? Ammo.COBBLESTONE : cannon.ammo();
		int powder = cannon.powder() > 0 ? cannon.powder() : cannon.type().maxPowder;
		Vec3 pos = cannon.muzzlePos();
		Vec3 vel = cannon.barrelDirection().scale(Ballistics.speed(cannon.type(), ammo, powder));
		double nextDot = 1.0;
		double travelled = 0;
		for (int tick = 0; tick < 300 && travelled < 250; tick++) {
			vel = Ballistics.step(vel);
			Vec3 next = pos.add(vel);
			if (!level.hasChunkAt(net.minecraft.core.BlockPos.containing(next))) return;
			BlockHitResult hit = level.clip(new ClipContext(pos, next, ClipContext.Block.COLLIDER, ClipContext.Fluid.ANY, cannon));
			Vec3 end = hit.getType() == HitResult.Type.MISS ? next : hit.getLocation();
			double length = end.distanceTo(pos);
			while (nextDot <= travelled + length) {
				Vec3 p = pos.lerp(end, (nextDot - travelled) / length);
				level.sendParticles(player, PATH, true, true, p.x, p.y, p.z, 1, 0, 0, 0, 0);
				nextDot += 1.5;
			}
			travelled += length;
			if (hit.getType() != HitResult.Type.MISS) {
				for (int i = 0; i < 16; i++) {
					double a = i * Math.PI / 8;
					level.sendParticles(player, IMPACT, true, true, end.x + Math.cos(a) * 0.9, end.y + 0.15, end.z + Math.sin(a) * 0.9, 1, 0, 0, 0, 0);
				}
				level.sendParticles(player, ParticleTypes.END_ROD, true, true, end.x, end.y + 0.3, end.z, 2, 0.05, 0.2, 0.05, 0.0);
				return;
			}
			pos = next;
		}
	}
}
