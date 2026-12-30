package dev.legionoff.cannons;

import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.fabricmc.fabric.api.event.player.UseItemCallback;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public class CannonsMod implements ModInitializer {
	public static final String MOD_ID = "cannons";
	public static final Logger LOGGER = LoggerFactory.getLogger(MOD_ID);

	public static EntityType<CannonEntity> CANNON;
	public static EntityType<CannonballEntity> CANNONBALL;

	public static Identifier id(String path) {
		return Identifier.fromNamespaceAndPath(MOD_ID, path);
	}

	@Override
	public void onInitialize() {
		ResourceKey<EntityType<?>> cannon = ResourceKey.create(Registries.ENTITY_TYPE, id("cannon"));
		CANNON = Registry.register(BuiltInRegistries.ENTITY_TYPE, cannon,
				EntityType.Builder.<CannonEntity>of(CannonEntity::new, MobCategory.MISC)
						.sized(1.6f, 1.4f).clientTrackingRange(8).updateInterval(2).build(cannon));
		ResourceKey<EntityType<?>> ball = ResourceKey.create(Registries.ENTITY_TYPE, id("cannonball"));
		CANNONBALL = Registry.register(BuiltInRegistries.ENTITY_TYPE, ball,
				EntityType.Builder.<CannonballEntity>of(CannonballEntity::new, MobCategory.MISC)
						.sized(0.3f, 0.3f).clientTrackingRange(10).updateInterval(1).noSave().build(ball));

		PayloadTypeRegistry.serverboundPlay().register(FirePayload.TYPE, FirePayload.CODEC);
		ServerPlayNetworking.registerGlobalReceiver(FirePayload.TYPE, (payload, context) -> Aiming.fire(context.player()));

		UseBlockCallback.EVENT.register(Assembly::onUseBlock);
		UseItemCallback.EVENT.register(Aiming::onUseItem);
		ServerTickEvents.END_SERVER_TICK.register(server -> {
			Assembly.tick();
			Aiming.tick(server);
		});
		ServerPlayConnectionEvents.DISCONNECT.register((handler, server) -> Aiming.stop(handler.getPlayer(), false));
		ServerLifecycleEvents.SERVER_STOPPED.register(server -> {
			Assembly.clear();
			Aiming.clear();
		});

		LOGGER.info("Fabric Cannons loaded");
	}
}
