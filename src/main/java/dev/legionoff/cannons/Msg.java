package dev.legionoff.cannons;

import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;

/** Action bar messages. Translated on the client; the mod is needed on both sides anyway. */
public final class Msg {
	private Msg() {}

	public static void send(Player player, String key, Object... args) {
		if (player instanceof ServerPlayer p) p.sendOverlayMessage(Component.translatable("cannons.msg." + key, args));
	}
}
