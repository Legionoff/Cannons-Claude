package dev.legionoff.cannons;

/** The three buildable designs, after classic / ironCannon / mortar of the Cannons plugin. */
public enum CannonType {
	//      id        blocks powder vel   spread minP  maxP  startP yaw   width height muzzle pivotY
	CLASSIC("classic", 3, 3, 0.85, 1.0, -15f, 35f, 0f, 45f, 1.4f, 1.1f, 1.75, 0.75, 0.375),
	IRON("iron", 2, 3, 1.0, 0.7, -20f, 45f, 0f, 45f, 1.6f, 1.4f, 1.75, 1.0, 0),
	MORTAR("mortar", 2, 3, 0.75, 1.2, 40f, 80f, 60f, 45f, 1.3f, 1.1f, 0.9, 0.7, 0);

	public final String id;
	public final int blocks;
	public final int maxPowder;
	public final double velocity;
	public final double spread;
	public final float minPitch;
	public final float maxPitch;
	public final float startPitch;
	public final float maxYaw;
	public final float width;
	public final float height;
	/** Distance from the trunnion to the mouth of the barrel. */
	public final double muzzle;
	/** Height of the trunnion above the ground. */
	public final double pivotY;

	/** How far in front of the entity's centre the trunnion sits. */
	public final double pivotZ;

	CannonType(String id, int blocks, int maxPowder, double velocity, double spread, float minPitch, float maxPitch,
			float startPitch, float maxYaw, float width, float height, double muzzle, double pivotY, double pivotZ) {
		this.id = id;
		this.blocks = blocks;
		this.maxPowder = maxPowder;
		this.velocity = velocity;
		this.spread = spread;
		this.minPitch = minPitch;
		this.maxPitch = maxPitch;
		this.startPitch = startPitch;
		this.maxYaw = maxYaw;
		this.width = width;
		this.height = height;
		this.muzzle = muzzle;
		this.pivotY = pivotY;
		this.pivotZ = pivotZ;
	}

	public static CannonType byIndex(int i) {
		CannonType[] v = values();
		return v[Math.floorMod(i, v.length)];
	}
}
