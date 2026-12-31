package dev.legionoff.cannons;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/** Client -> server: the attack button was pressed while holding a clock (fire while aiming). */
public record FirePayload() implements CustomPacketPayload {
	public static final Type<FirePayload> TYPE = new Type<>(CannonsMod.id("fire"));
	public static final StreamCodec<RegistryFriendlyByteBuf, FirePayload> CODEC = StreamCodec.unit(new FirePayload());

	@Override
	public Type<? extends CustomPacketPayload> type() {
		return TYPE;
	}
}
