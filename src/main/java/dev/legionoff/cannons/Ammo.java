package dev.legionoff.cannons;

import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;

/** Projectiles and their numbers, taken from the plugin's projectiles/*.yml. */
public enum Ammo {
	//         velocity power directDamage bullets spread penetration
	COBBLESTONE(3.0, 2.0f, 30f, 1, 1.0, 1),
	DIAMOND(3.0, 3.0f, 50f, 1, 1.0, 3),
	CANISTER(3.0, 0f, 6f, 20, 4.0, 0),
	ENDERPEARL(4.0, 0f, 10f, 1, 1.0, 0),
	TNT(3.0, 2.0f, 30f, 1, 1.0, 1),
	FIREWORK(3.0, 0f, 6f, 1, 1.0, 0),
	/** Child rocket of FIREWORK, cannot be loaded. */
	FIREWORK_SPARK(1.0, 0f, 4f, 1, 1.0, 0);

	public final double velocity;
	public final float power;
	public final float damage;
	public final int bullets;
	public final double spread;
	public final int penetration;

	Ammo(double velocity, float power, float damage, int bullets, double spread, int penetration) {
		this.velocity = velocity;
		this.power = power;
		this.damage = damage;
		this.bullets = bullets;
		this.spread = spread;
		this.penetration = penetration;
	}

	public Item item() {
		return switch (this) {
			case COBBLESTONE -> Items.COBBLESTONE;
			case DIAMOND -> Items.DIAMOND;
			case CANISTER -> Items.MELON_SEEDS;
			case ENDERPEARL -> Items.ENDER_PEARL;
			case TNT -> Items.TNT;
			case FIREWORK, FIREWORK_SPARK -> Items.FIREWORK_ROCKET;
		};
	}

	public static Ammo of(Item item) {
		for (Ammo a : values()) if (a != FIREWORK_SPARK && a.item() == item) return a;
		return null;
	}

	public static Ammo byIndex(int i) {
		return i < 0 || i >= values().length ? null : values()[i];
	}
}
