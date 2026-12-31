package dev.legionoff.cannons;

import net.minecraft.world.phys.Vec3;

/** Pure math shared by firing, aiming preview and the model. Physics equals a thrown snowball. */
public final class Ballistics {
	public static final double GRAVITY = 0.03;
	public static final double DRAG = 0.99;

	private Ballistics() {}

	/** Muzzle velocity; same curve as the plugin: v * multiplier * (1 - 2^(-4 * powder / max)). */
	public static double speed(CannonType type, Ammo ammo, int powder) {
		return ammo.velocity * type.velocity * (1 - Math.pow(2, -4.0 * powder / type.maxPowder));
	}

	/** Unit vector for a yaw in Minecraft degrees and an elevation (positive = up). */
	public static Vec3 direction(float yaw, float elevation) {
		double y = Math.toRadians(yaw);
		double p = Math.toRadians(elevation);
		return new Vec3(-Math.sin(y) * Math.cos(p), Math.sin(p), Math.cos(y) * Math.cos(p));
	}

	/** One tick of flight, in the same order as vanilla throwables: gravity, drag, move. */
	public static Vec3 step(Vec3 velocity) {
		return new Vec3(velocity.x * DRAG, (velocity.y - GRAVITY) * DRAG, velocity.z * DRAG);
	}
}
