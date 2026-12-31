package dev.legionoff.cannons.test;

import dev.legionoff.cannons.CannonEntity;
import dev.legionoff.cannons.CannonType;
import dev.legionoff.cannons.CannonsMod;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.fabricmc.fabric.api.client.gametest.v1.world.TestWorldSave;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

/** Plays through building, loading, aiming and firing in a real client and takes screenshots. */
public class CannonClientTest implements FabricClientGameTest {
	private static final int Y = -60; // ground level of the flat test world

	@Override
	public void runTest(ClientGameTestContext context) {
		TestWorldSave save;
		try (TestSingleplayerContext game = context.worldBuilder().create()) {
			save = game.getWorldSave();
			TestServerContext server = game.getServer();
			context.waitTicks(60);
			server.runCommand("gamemode creative @a");
			server.runCommand("time set noon");
			server.runCommand("fill -30 " + Y + " -10 30 " + (Y + 20) + " 90 air");
			server.runCommand("fill -30 " + (Y - 1) + " -10 30 " + (Y - 1) + " 90 grass_block");

			for (CannonType type : CannonType.values()) {
				int x = type.ordinal() * 8 - 8;
				build(server, type, x);
				context.waitTicks(10);
				server.runOnServer(s -> check(find(s, x) != null, type + " was not assembled"));
			}
			server.runCommand("tp @a 0 " + (Y + 2) + " 11 180 14");
			context.waitTicks(40);
			context.takeScreenshot("1_designs");

			for (int x : new int[] {-8, 0, 8}) {
				server.runCommand("tp @a " + x + " " + Y + " -2 0 20");
				context.waitTicks(5);
				server.runOnServer(s -> load(s, x));
			}

			// close-up of the field gun
			server.runCommand("tp @a 3.2 " + Y + " 3.2 135 18");
			context.waitTicks(30);
			context.takeScreenshot("2_iron_close");
			server.runCommand("tp @a -5.0 " + Y + " 3.2 135 18");
			context.waitTicks(20);
			context.takeScreenshot("3_classic_close");
			// side view of the naval carriage
			server.runCommand("tp @a -4.4 " + Y + " 2.3 90 24");
			context.waitTicks(20);
			context.takeScreenshot("3b_classic_side");

			// aiming: stand behind the field gun and look aside and up
			server.runCommand("tp @a 0.5 " + Y + " -3 0 0");
			server.runCommand("item replace entity @a weapon.mainhand with clock");
			context.waitTicks(10);
			server.runOnServer(s -> use(s, find(s, 0), Items.CLOCK));
			server.runCommand("tp @a 0.5 " + Y + " -3 10 -4");
			context.waitTicks(60);
			server.runOnServer(s -> {
				CannonEntity c = find(s, 0);
				check(Math.abs(c.traverse() - 10) < 1, "traverse " + c.traverse());
				check(Math.abs(c.elevation() - 4) < 1, "elevation " + c.elevation());
			});
			context.takeScreenshot("4_aiming");

			// left click fires while aiming
			context.getInput().pressKey(options -> options.keyAttack);
			context.waitTicks(10);
			server.runOnServer(s -> check(find(s, 0).fuseBurning(), "left click did not light the fuse"));
			context.waitFor(client -> true);
			server.waitFor(s -> !find(s, 0).fuseBurning(), 100);
			context.waitTicks(3);
			context.takeScreenshot("5_shot");
			context.waitTicks(12);
			context.takeScreenshot("6_trail");
			context.waitTicks(100);
			server.runOnServer(s -> check(find(s, 0).powder() == 0 && find(s, 0).ammo() == null, "charge not removed"));
			server.runOnServer(s -> {
				// the shot must have left a crater somewhere down range
				int holes = 0;
				for (BlockPos p : BlockPos.betweenClosed(-30, Y - 1, 8, 30, Y - 1, 90))
					if (s.overworld().getBlockState(p).isAir()) holes++;
				CannonsMod.LOGGER.info("TEST crater blocks: {}", holes);
				check(holes > 0, "no crater");
			});
			extras(context, server);
		}
		try (TestSingleplayerContext game = save.open()) {
			context.waitTicks(80);
			game.getServer().runOnServer(s -> {
				CannonEntity iron = find(s, 0);
				CannonEntity mortar = find(s, 8);
				check(iron != null && mortar != null, "cannons lost after reload");
				check(mortar.type() == CannonType.MORTAR && mortar.powder() == 3 && mortar.ammo() != null, "state lost after reload");
			});
			// a redstone signal under the loaded mortar fires it
			game.getServer().runCommand("setblock 8 " + (Y - 1) + " 1 redstone_block");
			context.waitTicks(5);
			game.getServer().runOnServer(s -> check(find(s, 8).fuseBurning(), "redstone did not light the fuse"));
		}
		CannonsMod.LOGGER.info("TEST PASSED");
	}

	private void extras(ClientGameTestContext context, TestServerContext server) {
		// empty hand on the side of the barrel turns it by half a degree
		server.runOnServer(s -> {
			dev.legionoff.cannons.Aiming.stop(player(s), false);
			player(s).getInventory().clearContent();
		});
		server.runCommand("tp @a 2.6 " + Y + " 1.5 90 25");
		context.waitTicks(10);
		float before = server.computeOnServer(s -> find(s, 0).traverse());
		context.getInput().pressKey(options -> options.keyUse);
		context.waitTicks(10);
		float after = server.computeOnServer(s -> find(s, 0).traverse());
		CannonsMod.LOGGER.info("TEST hand traverse {} -> {}", before, after);
		check(Math.abs(after - before - 0.5f) < 0.01f, "hand adjust: " + before + " -> " + after);

		// every projectile once, with a small charge
		for (dev.legionoff.cannons.Ammo ammo : dev.legionoff.cannons.Ammo.values()) {
			if (ammo == dev.legionoff.cannons.Ammo.FIREWORK_SPARK) continue;
			server.runOnServer(s -> {
				CannonEntity c = find(s, 0);
				for (int i = 0; i < 3; i++) use(s, c, Items.STICK); // a full charge leaves more soot
				use(s, c, Items.GUNPOWDER);
				use(s, c, ammo.item());
				use(s, c, Items.STICK);
				use(s, c, Items.STICK);
				use(s, c, Items.FLINT_AND_STEEL);
				check(c.fuseBurning(), ammo + " did not fire");
			});
			server.waitFor(s -> !find(s, 0).fuseBurning(), 100);
			context.waitTicks(100);
			CannonsMod.LOGGER.info("TEST fired {}", ammo);
		}

		// mortar: close-up, then a shot
		server.runCommand("tp @a 11 " + Y + " 4 135 22");
		context.waitTicks(30);
		context.takeScreenshot("7_mortar");
		server.runCommand("tp @a 8 " + Y + " -2 0 20");
		context.waitTicks(5);
		server.runOnServer(s -> use(s, find(s, 8), Items.FLINT_AND_STEEL));
		server.waitFor(s -> !find(s, 8).fuseBurning(), 100);
		context.waitTicks(12);
		context.takeScreenshot("8_mortar_shot");
		context.waitTicks(120);

		// sneaking with flint and steel reloads from a chest
		server.runCommand("setblock 10 " + Y + " 1 chest{Items:[{Slot:0b,id:\"minecraft:gunpowder\",count:8},{Slot:1b,id:\"minecraft:cobblestone\",count:2}]}");
		server.runOnServer(s -> {
			ServerPlayer player = player(s);
			player.setShiftKeyDown(true);
			CannonEntity c = find(s, 8);
			use(s, c, Items.FLINT_AND_STEEL);
			player.setShiftKeyDown(false);
			check(c.powder() == 3 && c.ammo() != null, "chest reload failed");
		});

		// sneak + left click with an empty hand takes the cannon apart
		server.runOnServer(s -> player(s).getInventory().clearContent());
		server.runCommand("tp @a -8 " + Y + " 0.2 0 35");
		context.waitTicks(10);
		context.getInput().holdKey(options -> options.keyShift);
		context.waitTicks(5);
		context.getInput().pressKey(options -> options.keyAttack);
		context.waitTicks(10);
		context.getInput().releaseKey(options -> options.keyShift);
		server.runOnServer(s -> check(find(s, -8) == null, "not dismantled"));
	}

	private static void build(TestServerContext server, CannonType type, int x) {
		String at = x + " ";
		if (type == CannonType.MORTAR) {
			server.runCommand("setblock " + at + Y + " 1 iron_block");
			server.runCommand("setblock " + at + (Y + 1) + " 1 iron_block");
			server.runCommand("setblock " + at + Y + " 0 stone_button[face=wall,facing=north]");
		} else {
			String block = type == CannonType.IRON ? "iron_block" : "black_wool";
			for (int i = 0; i < type.blocks; i++) server.runCommand("setblock " + at + Y + " " + (1 + i) + " " + block);
			server.runCommand("setblock " + at + Y + " 0 stone_button[face=wall,facing=north]");
			server.runCommand("setblock " + at + Y + " " + (1 + type.blocks) + " stone_button[face=wall,facing=south]");
		}
		// the last part is placed by the player, like in normal play
		server.runCommand("tp @a " + x + ".5 " + (Y + 2) + " -1 0 40");
		server.runOnServer(s -> {
			ServerPlayer player = player(s);
			Item last = type == CannonType.MORTAR ? Items.HEAVY_WEIGHTED_PRESSURE_PLATE : Items.TORCH;
			player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(last));
			BlockPos under = new BlockPos(x, type == CannonType.MORTAR ? Y + 1 : Y, 1);
			BlockHitResult hit = new BlockHitResult(Vec3.atCenterOf(under).add(0, 0.5, 0), Direction.UP, under, false);
			player.gameMode.useItemOn(player, player.level(), player.getMainHandItem(), InteractionHand.MAIN_HAND, hit);
		});
	}

	private static void load(MinecraftServer s, int x) {
		CannonEntity c = find(s, x);
		use(s, c, Items.STICK);
		use(s, c, Items.STICK);
		use(s, c, Items.STICK);
		for (int i = 0; i < 3; i++) use(s, c, Items.GUNPOWDER);
		use(s, c, Items.COBBLESTONE);
		use(s, c, Items.STICK);
		use(s, c, Items.STICK);
		check(c.powder() == 3 && c.ammo() != null, "not loaded: powder " + c.powder() + " ammo " + c.ammo());
	}

	private static void use(MinecraftServer s, CannonEntity cannon, Item item) {
		ServerPlayer player = player(s);
		player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(item, 16));
		cannon.interact(player, InteractionHand.MAIN_HAND, new Vec3(0, 1, 0));
	}

	private static ServerPlayer player(MinecraftServer s) {
		return s.getPlayerList().getPlayers().get(0);
	}

	private static CannonEntity find(MinecraftServer s, int x) {
		ServerLevel level = s.overworld();
		var list = level.getEntitiesOfClass(CannonEntity.class, new AABB(x - 2, Y - 2, -2, x + 3, Y + 4, 6));
		return list.isEmpty() ? null : list.get(0);
	}

	private static void check(boolean ok, String message) {
		if (!ok) throw new AssertionError(message);
	}
}
