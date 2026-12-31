package dev.legionoff.cannons;

import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/** Clock aiming mode: the cannon follows the view of its gunner. */
public final class Aiming {
	/** The plugin's autoaimRange is 4 blocks from the trigger; measured here from the cannon's centre. */
	public static final double RANGE = 5.0;

	private static final Map<UUID, CannonEntity> GUNNERS = new HashMap<>();

	private Aiming() {}

	public static CannonEntity of(Player player) {
		return GUNNERS.get(player.getUUID());
	}

	public static void toggle(ServerPlayer player, CannonEntity cannon) {
		CannonEntity current = of(player);
		if (current != null) {
			stop(player, true);
			if (current == cannon) return;
		}
		if (GUNNERS.containsValue(cannon)) {
			Msg.send(player, "aim_busy");
			return;
		}
		GUNNERS.put(player.getUUID(), cannon);
		Msg.send(player, "aim_on");
	}

	public static void stop(Player player, boolean message) {
		if (GUNNERS.remove(player.getUUID()) != null && message) Msg.send(player, "aim_off");
	}

	public static void clear() {
		GUNNERS.clear();
	}

	/** Right click into the air with the clock ends aiming. */
	public static InteractionResult onUseItem(Player player, Level level, InteractionHand hand) {
		if (!level.isClientSide() && player.getItemInHand(hand).is(Items.CLOCK) && of(player) != null) {
			stop(player, true);
			return InteractionResult.SUCCESS;
		}
		return InteractionResult.PASS;
	}

	public static void fire(ServerPlayer player) {
		CannonEntity cannon = of(player);
		if (cannon != null && player.getMainHandItem().is(Items.CLOCK)) cannon.fire(player);
	}

	public static void tick(MinecraftServer server) {
		for (var it = GUNNERS.entrySet().iterator(); it.hasNext(); ) {
			var entry = it.next();
			ServerPlayer player = server.getPlayerList().getPlayer(entry.getKey());
			CannonEntity cannon = entry.getValue();
			if (player == null || cannon.isRemoved() || !player.isAlive() || player.level() != cannon.level()) {
				it.remove();
				continue;
			}
			if (player.distanceTo(cannon) > RANGE) {
				Msg.send(player, "aim_far");
				it.remove();
				continue;
			}
			// holding the clock keeps the cannon tracking; with another item it rests
			if (!player.getMainHandItem().is(Items.CLOCK)) continue;
			cannon.turnTowards(player.getYRot(), -player.getXRot());
			if (server.getTickCount() % 4 == 0) {
				Preview.show(player, cannon);
				Msg.send(player, "angles", CannonEntity.format(cannon.traverse()), CannonEntity.format(cannon.elevation()));
			}
		}
	}
}
