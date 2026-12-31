package dev.legionoff.cannons.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import dev.legionoff.cannons.CannonEntity;
import dev.legionoff.cannons.CannonType;
import dev.legionoff.cannons.CannonsMod;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;

import java.util.EnumMap;
import java.util.Map;

public class CannonRenderer extends EntityRenderer<CannonEntity, CannonRenderState> {
	private static final Identifier TEXTURE = CannonsMod.id("textures/entity/cannon.png");

	private final Map<CannonType, CannonModel> models = new EnumMap<>(CannonType.class);

	public CannonRenderer(EntityRendererProvider.Context context) {
		super(context);
		shadowRadius = 0.9f;
		for (CannonType type : CannonType.values())
			models.put(type, new CannonModel(context.bakeLayer(CannonsClient.layer(type))));
	}

	@Override
	public CannonRenderState createRenderState() {
		return new CannonRenderState();
	}

	@Override
	public void extractRenderState(CannonEntity cannon, CannonRenderState state, float partialTick) {
		super.extractRenderState(cannon, state, partialTick);
		state.type = cannon.type();
		state.heading = Mth.rotLerp(partialTick, cannon.prevHeading, cannon.heading);
		state.elevation = Mth.lerp(partialTick, cannon.prevPitchAnim, cannon.pitchAnim);
		state.wheelLeft = Mth.lerp(partialTick, cannon.prevWheelLeft, cannon.wheelLeft);
		state.wheelRight = Mth.lerp(partialTick, cannon.prevWheelRight, cannon.wheelRight);
		state.recoil = cannon.recoilOffset(partialTick);
	}

	@Override
	public void submit(CannonRenderState state, PoseStack pose, SubmitNodeCollector collector, CameraRenderState camera) {
		pose.pushPose();
		// the model faces +Z with +Y up; Minecraft yaw turns clockwise seen from above
		pose.mulPose(Axis.YP.rotationDegrees(-state.heading));
		pose.translate(0, 0, -state.recoil);
		collector.submitModel(models.get(state.type), state, pose, TEXTURE, state.lightCoords, OverlayTexture.NO_OVERLAY, state.outlineColor);
		pose.popPose();
		super.submit(state, pose, collector, camera);
	}
}
