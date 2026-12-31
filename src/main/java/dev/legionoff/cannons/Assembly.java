package dev.legionoff.cannons;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.AttachFace;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;

/**
 * Turns a finished block structure into a cannon entity, like building a design of the plugin.
 *
 * classic: stone button - 3 black wool - stone button, torch on top of the rear wool
 * iron:    stone button - 2 iron blocks - stone button, torch on top of the rear iron block
 * mortar:  2 iron blocks stacked, heavy weighted pressure plate on top, stone button on the gunner's side
 */
public final class Assembly {
	private record Pending(ServerLevel level, BlockPos pos, Player player) {}

	private static final List<Pending> PENDING = new ArrayList<>();

	private Assembly() {}

	public static InteractionResult onUseBlock(Player player, Level level, InteractionHand hand, BlockHitResult hit) {
		if (hand != InteractionHand.MAIN_HAND || !(level instanceof ServerLevel server) || player.isSpectator())
			return InteractionResult.PASS;
		Item item = player.getMainHandItem().getItem();
		boolean buildingItem = item == Items.TORCH || item == Items.STONE_BUTTON || item == Items.IRON_BLOCK
				|| item == Vanilla.item("black_wool") || item == Items.HEAVY_WEIGHTED_PRESSURE_PLATE || item == Items.STICK;
		// Look one tick later, when the placed block exists.
		if (buildingItem) PENDING.add(new Pending(server, hit.getBlockPos().immutable(), player));
		return InteractionResult.PASS;
	}

	public static void clear() {
		PENDING.clear();
	}

	public static void tick() {
		if (PENDING.isEmpty()) return;
		List<Pending> todo = new ArrayList<>(PENDING);
		PENDING.clear();
		for (Pending p : todo) scan(p.level, p.pos, p.player);
	}

	private static void scan(ServerLevel level, BlockPos center, Player player) {
		for (BlockPos pos : BlockPos.betweenClosed(center.offset(-3, -3, -3), center.offset(3, 3, 3))) {
			BlockState state = level.getBlockState(pos);
			if (state.is(Blocks.TORCH)) {
				if (tryBarrel(level, pos.immutable(), CannonType.IRON, Blocks.IRON_BLOCK, player)) return;
				if (tryBarrel(level, pos.immutable(), CannonType.CLASSIC, Vanilla.block("black_wool"), player)) return;
			} else if (state.is(Blocks.HEAVY_WEIGHTED_PRESSURE_PLATE)) {
				if (tryMortar(level, pos.immutable(), player)) return;
			}
		}
	}

	private static boolean button(ServerLevel level, BlockPos pos, Direction facing) {
		BlockState s = level.getBlockState(pos);
		return s.is(Blocks.STONE_BUTTON)
				&& s.getValue(BlockStateProperties.ATTACH_FACE) == AttachFace.WALL
				&& s.getValue(BlockStateProperties.HORIZONTAL_FACING) == facing;
	}

	/** A straight barrel: the torch sits on the rearmost barrel block, the muzzle button on the front face. */
	private static boolean tryBarrel(ServerLevel level, BlockPos torch, CannonType type, Block barrel, Player player) {
		BlockPos rear = torch.below();
		for (Direction d : Direction.Plane.HORIZONTAL) {
			boolean ok = button(level, rear.relative(d.getOpposite()), d.getOpposite())
					&& button(level, rear.relative(d, type.blocks), d);
			for (int i = 0; ok && i < type.blocks; i++) ok = level.getBlockState(rear.relative(d, i)).is(barrel);
			if (!ok) continue;
			List<BlockPos> remove = new ArrayList<>();
			remove.add(torch);
			remove.add(rear.relative(d.getOpposite()));
			remove.add(rear.relative(d, type.blocks));
			for (int i = 0; i < type.blocks; i++) remove.add(rear.relative(d, i));
			Vec3 a = Vec3.atBottomCenterOf(rear);
			Vec3 b = Vec3.atBottomCenterOf(rear.relative(d, type.blocks - 1));
			assemble(level, type, a.add(b).scale(0.5), d.toYRot(), remove, player);
			return true;
		}
		return false;
	}

	private static boolean tryMortar(ServerLevel level, BlockPos plate, Player player) {
		BlockPos top = plate.below();
		BlockPos bottom = top.below();
		if (!level.getBlockState(top).is(Blocks.IRON_BLOCK) || !level.getBlockState(bottom).is(Blocks.IRON_BLOCK)) return false;
		for (Direction d : Direction.Plane.HORIZONTAL) {
			// the button is on the gunner's side, so the mortar fires away from it
			BlockPos back = bottom.relative(d.getOpposite());
			if (!button(level, back, d.getOpposite())) continue;
			assemble(level, CannonType.MORTAR, Vec3.atBottomCenterOf(bottom), d.toYRot(), List.of(plate, back, top, bottom), player);
			return true;
		}
		return false;
	}

	private static void assemble(ServerLevel level, CannonType type, Vec3 pos, float yaw, List<BlockPos> remove, Player player) {
		// attached blocks come first in the list, so nothing pops off as an item
		for (BlockPos p : remove) level.setBlock(p, Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
		for (BlockPos p : remove) level.updateNeighborsAt(p, Blocks.AIR);
		CannonEntity cannon = new CannonEntity(CannonsMod.CANNON, level);
		cannon.setup(type, pos, yaw);
		level.addFreshEntity(cannon);
		level.sendParticles(ParticleTypes.POOF, pos.x, pos.y + 0.8, pos.z, 40, 0.8, 0.6, 0.8, 0.02);
		level.playSound(null, pos.x, pos.y, pos.z, SoundEvents.ANVIL_LAND, SoundSource.BLOCKS, 1f, 0.5f);
		Msg.send(player, "built", net.minecraft.network.chat.Component.translatable("cannons.type." + type.id));
	}
}
