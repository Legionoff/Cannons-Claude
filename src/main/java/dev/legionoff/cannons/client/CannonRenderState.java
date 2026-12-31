package dev.legionoff.cannons.client;

import dev.legionoff.cannons.CannonType;
import net.minecraft.client.renderer.entity.state.EntityRenderState;

public class CannonRenderState extends EntityRenderState {
	public CannonType type = CannonType.IRON;
	public float heading;
	public float elevation;
	public float wheelLeft;
	public float wheelRight;
	public float recoil;
}
