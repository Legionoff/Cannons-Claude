package dev.legionoff.cannons;

import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.item.PrimedTnt;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.throwableitemprojectile.ThrowableItemProjectile;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/** A fired projectile. Flies like a snowball, so it matches {@link Preview}. */
public class CannonballEntity extends ThrowableItemProjectile {
	private Ammo ammo = Ammo.COBBLESTONE;
	private Entity source;

	public CannonballEntity(EntityType<? extends CannonballEntity> type, Level level) {
		super(type, level);
	}

	public void launch(Ammo ammo, Vec3 pos, Vec3 velocity, Player owner, Entity cannon) {
		this.ammo = ammo;
		this.source = cannon;
		setItem(new ItemStack(ammo == Ammo.COBBLESTONE ? Vanilla.item("black_concrete") : ammo.item()));
		setPos(pos.x, pos.y, pos.z);
		setDeltaMovement(velocity);
		if (owner != null) setOwner(owner);
	}

	@Override
	protected Item getDefaultItem() {
		return Vanilla.item("black_concrete");
	}

	@Override
	protected double getDefaultGravity() {
		return Ballistics.GRAVITY;
	}

	@Override
	protected boolean canHitEntity(Entity entity) {
		return entity != source && !(entity instanceof CannonballEntity) && super.canHitEntity(entity);
	}

	@Override
	public void tick() {
		Vec3 from = position();
		super.tick();
		if (!(level() instanceof ServerLevel level) || isRemoved()) return;
		trail(level, from, position());
		if (ammo == Ammo.FIREWORK && tickCount >= 20) {
			split(level);
		} else if (tickCount > 600 || getY() < level.getMinY() - 16) {
			discard();
		}
	}

	/** Dense grey smoke behind the shot; clearly different from the yellow aiming dots. */
	private void trail(ServerLevel level, Vec3 from, Vec3 to) {
		int steps = Math.max(1, (int) (to.distanceTo(from) * (ammo.bullets > 1 ? 0.7 : 2)));
		for (int i = 0; i < steps; i++) {
			Vec3 p = from.lerp(to, i / (double) steps);
			if (ammo.bullets > 1) level.sendParticles(ParticleTypes.SMOKE, p.x, p.y, p.z, 1, 0, 0, 0, 0);
			else {
				level.sendParticles(ParticleTypes.LARGE_SMOKE, p.x, p.y, p.z, 1, 0.02, 0.02, 0.02, 0.002);
				if (i % 4 == 0) level.sendParticles(ParticleTypes.CAMPFIRE_COSY_SMOKE, p.x, p.y, p.z, 0, 0, 1, 0, 0.005);
			}
		}
		if (ammo == Ammo.FIREWORK || ammo == Ammo.FIREWORK_SPARK)
			level.sendParticles(ParticleTypes.FIREWORK, to.x, to.y, to.z, 4, 0.1, 0.1, 0.1, 0.03);
		if (ammo == Ammo.ENDERPEARL)
			level.sendParticles(ParticleTypes.PORTAL, to.x, to.y, to.z, 8, 0.1, 0.1, 0.1, 0.1);
	}

	private void split(ServerLevel level) {
		for (int i = 0; i < 6; i++) {
			CannonballEntity spark = new CannonballEntity(CannonsMod.CANNONBALL, level);
			Vec3 v = getDeltaMovement().scale(0.4).add(random.nextGaussian() * 0.3, random.nextGaussian() * 0.3, random.nextGaussian() * 0.3);
			spark.launch(Ammo.FIREWORK_SPARK, position(), v, getOwner() instanceof Player p ? p : null, source);
			level.addFreshEntity(spark);
		}
		burstEffect(level);
		discard();
	}

	private void burstEffect(ServerLevel level) {
		level.sendParticles(ParticleTypes.FIREWORK, getX(), getY(), getZ(), 80, 0.2, 0.2, 0.2, 0.25);
		level.playSound(null, getX(), getY(), getZ(), SoundEvents.FIREWORK_ROCKET_BLAST, SoundSource.BLOCKS, 4f, 1f);
	}

	@Override
	protected void onHitEntity(EntityHitResult hit) {
		super.onHitEntity(hit);
		if (!(level() instanceof ServerLevel level)) return;
		Entity target = hit.getEntity();
		if (ammo.bullets > 1) target.setInvulnerableTime(0);
		target.hurtServer(level, damageSources().thrown(this, getOwner()), ammo.damage);
		if (ammo.power > 0 && target instanceof LivingEntity living) {
			living.addEffect(new MobEffectInstance(MobEffects.SLOWNESS, 140, 1));
		}
	}

	@Override
	protected void onHit(HitResult result) {
		super.onHit(result);
		if (!(level() instanceof ServerLevel level) || isRemoved()) return;
		Vec3 at = result.getLocation();
		switch (ammo) {
			case ENDERPEARL -> teleportOwner(level, result);
			case FIREWORK, FIREWORK_SPARK -> burstEffect(level);
			case CANISTER -> level.sendParticles(ParticleTypes.CRIT, at.x, at.y, at.z, 6, 0.1, 0.1, 0.1, 0.1);
			default -> {
				at = penetrate(level, result);
				level.explode(this, at.x, at.y, at.z, ammo.power, ammo != Ammo.TNT, Level.ExplosionInteraction.TNT);
				if (ammo == Ammo.TNT) spawnTnt(level, at);
			}
		}
		discard();
	}

	/** Smashes through soft blocks before detonating. A diamond ball also breaks obsidian. */
	private Vec3 penetrate(ServerLevel level, HitResult result) {
		Vec3 at = result.getLocation();
		if (!(result instanceof BlockHitResult)) return at;
		Vec3 dir = getDeltaMovement().normalize();
		Vec3 p = at.add(dir.scale(0.1));
		for (int i = 0; i < ammo.penetration; i++) {
			BlockPos pos = BlockPos.containing(p);
			BlockState state = level.getBlockState(pos);
			float hardness = state.getDestroySpeed(level, pos);
			boolean breakable = hardness >= 0 && (ammo == Ammo.DIAMOND ? !state.is(Blocks.BEDROCK) : state.getBlock().getExplosionResistance() <= 9);
			if (state.isAir() || !breakable) break;
			level.destroyBlock(pos, true);
			at = p;
			p = p.add(dir);
		}
		return at;
	}

	private void spawnTnt(ServerLevel level, Vec3 at) {
		int n = 1 + random.nextInt(3);
		LivingEntity owner = getOwner() instanceof LivingEntity l ? l : null;
		for (int i = 0; i < n; i++) {
			PrimedTnt tnt = new PrimedTnt(level, at.x, at.y + 0.5, at.z, owner);
			tnt.setDeltaMovement(random.nextGaussian() * 0.25, 0.35, random.nextGaussian() * 0.25);
			tnt.setFuse(40 + random.nextInt(40));
			level.addFreshEntity(tnt);
		}
	}

	private void teleportOwner(ServerLevel level, HitResult result) {
		Entity owner = getOwner();
		if (owner == null || owner.level() != level) return;
		Vec3 at = result.getLocation();
		if (result instanceof BlockHitResult block) at = Vec3.atBottomCenterOf(block.getBlockPos().relative(block.getDirection()));
		owner.teleportTo(at.x, at.y, at.z);
		owner.resetFallDistance();
		level.playSound(null, at.x, at.y, at.z, SoundEvents.PLAYER_TELEPORT, SoundSource.PLAYERS, 1f, 1f);
	}
}
