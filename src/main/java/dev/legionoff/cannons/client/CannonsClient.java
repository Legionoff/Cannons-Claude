package dev.legionoff.cannons.client;

import dev.legionoff.cannons.CannonType;
import dev.legionoff.cannons.CannonsMod;
import dev.legionoff.cannons.FirePayload;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.rendering.v1.EntityRendererRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.ModelLayerRegistry;
import net.fabricmc.fabric.api.event.client.player.ClientPreAttackCallback;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.renderer.entity.ThrownItemRenderer;
import net.minecraft.world.item.Items;

public class CannonsClient implements ClientModInitializer {
	public static ModelLayerLocation layer(CannonType type) {
		return new ModelLayerLocation(CannonsMod.id("cannon_" + type.id), "main");
	}

	@Override
	public void onInitializeClient() {
		for (CannonType type : CannonType.values())
			ModelLayerRegistry.registerModelLayer(layer(type), () -> CannonModel.create(type));
		EntityRendererRegistry.register(CannonsMod.CANNON, CannonRenderer::new);
		EntityRendererRegistry.register(CannonsMod.CANNONBALL, ThrownItemRenderer::new);

		ClientPreAttackCallback.EVENT.register((client, player, clicks) -> {
			if (clicks != 0 && player.getMainHandItem().is(Items.CLOCK) && ClientPlayNetworking.canSend(FirePayload.TYPE))
				ClientPlayNetworking.send(new FirePayload());
			return false;
		});
	}
}
