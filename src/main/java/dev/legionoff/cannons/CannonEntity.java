package dev.legionoff.cannons;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.Container;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.Vec3;

/**
 * The cannon. Loading order as in the plugin: clean with the ramrod (stick), gunpowder, projectile,
 * push it in with the ramrod, light the fuse.
 */
public class CannonEntity extends Entity {
	private static final EntityDataAccessor<Integer> TYPE = SynchedEntityData.defineId(CannonEntity.class, EntityDataSerializers.INT);
	private static final EntityDataAccessor<Float> BASE_YAW = SynchedEntityData.defineId(CannonEntity.class, EntityDataSerializers.FLOAT);
	private static final EntityDataAccessor<Float> TRAVERSE = SynchedEntityData.defineId(CannonEntity.class, EntityDataSerializers.FLOAT);
	private static final EntityDataAccessor<Float> ELEVATION = SynchedEntityData.defineId(CannonEntity.class, EntityDataSerializers.FLOAT);
	private static final EntityDataAccessor<Integer> SHOTS = SynchedEntityData.defineId(CannonEntity.class, EntityDataSerializers.INT);
	private static final EntityDataAccessor<Boolean> FUSE = SynchedEntityData.defineId(CannonEntity.class, EntityDataSerializers.BOOLEAN);

	/** Degrees per tick while following the gunner. */
	private static final float TURN_SPEED = 2.0f;
	private static final float SOOT_PER_POWDER = 0.35f;
	private static final int PUSHES = 2;
	private static final float HEAT_PER_POWDER = 10f;
	private static final float WARNING_HEAT = 60f;
	private static final float CRITICAL_HEAT = 150f;
	private static final float MAX_HEAT = 300f;

	private int powder;
	private Ammo ammo;
	private int pushed;
	private float soot = 1f; // a freshly built cannon has to be cleaned once
	private float heat;
	private int fuse = -1;
	private java.util.UUID shooter;
	private boolean redstoneWasOn;
	private long lastStepSound;

	// client animation state
	public float wheelLeft, wheelRight, prevWheelLeft, prevWheelRight;
	public float prevHeading, heading, prevPitchAnim, pitchAnim;
	public int recoil;
	private int seenShots = -1;
	private boolean animationStarted;

	public CannonEntity(EntityType<? extends CannonEntity> entityType, Level level) {
		super(entityType, level);
	}

	public void setup(CannonType type, Vec3 pos, float yaw) {
		entityData.set(TYPE, type.ordinal());
		entityData.set(BASE_YAW, yaw);
		entityData.set(ELEVATION, type.startPitch);
		setPos(pos.x, pos.y, pos.z);
		setYRot(yaw);
		refreshDimensions();
	}

	@Override
	protected void defineSynchedData(SynchedEntityData.Builder builder) {
		builder.define(TYPE, 0);
		builder.define(BASE_YAW, 0f);
		builder.define(TRAVERSE, 0f);
		builder.define(ELEVATION, 0f);
		builder.define(SHOTS, 0);
		builder.define(FUSE, false);
	}

	public CannonType type() {
		return CannonType.byIndex(entityData.get(TYPE));
	}

	public float traverse() {
		return entityData.get(TRAVERSE);
	}

	public float elevation() {
		return entityData.get(ELEVATION);
	}

	/** Direction of the barrel in Minecraft yaw degrees. */
	public float heading() {
		return entityData.get(BASE_YAW) + traverse();
	}

	public boolean fuseBurning() {
		return entityData.get(FUSE);
	}

	public int powder() {
		return powder;
	}

	public Ammo ammo() {
		return ammo;
	}

	public Vec3 barrelDirection() {
		return Ballistics.direction(heading(), elevation());
	}

	public Vec3 muzzlePos() {
		Vec3 trunnion = position().add(0, type().pivotY, 0).add(Ballistics.direction(heading(), 0).scale(type().pivotZ));
		return trunnion.add(barrelDirection().scale(type().muzzle));
	}

	public static String format(float angle) {
		return String.format(java.util.Locale.ROOT, "%.1f", angle);
	}

	// ---------------------------------------------------------------- aiming

	/** Turns at limited speed towards a world yaw and elevation, inside the design's limits. */
	public void turnTowards(float yaw, float pitch) {
		CannonType t = type();
		float wantTraverse = Mth.clamp(Mth.wrapDegrees(yaw - entityData.get(BASE_YAW)), -t.maxYaw, t.maxYaw);
		float wantPitch = Mth.clamp(pitch, t.minPitch, t.maxPitch);
		float dt = Mth.clamp(wantTraverse - traverse(), -TURN_SPEED, TURN_SPEED);
		float dp = Mth.clamp(wantPitch - elevation(), -TURN_SPEED, TURN_SPEED);
		turn(dt, dp);
	}

	private void turn(float dTraverse, float dPitch) {
		CannonType t = type();
		float traverse = Mth.clamp(traverse() + dTraverse, -t.maxYaw, t.maxYaw);
		float pitch = Mth.clamp(elevation() + dPitch, t.minPitch, t.maxPitch);
		boolean moved = Math.abs(traverse - traverse()) > 0.05f || Math.abs(pitch - elevation()) > 0.05f;
		entityData.set(TRAVERSE, traverse);
		entityData.set(ELEVATION, pitch);
		setYRot(heading());
		if (moved && level().getGameTime() - lastStepSound >= 6) {
			lastStepSound = level().getGameTime();
			sound(SoundEvents.IRON_GOLEM_STEP, 0.6f, 0.6f);
		}
	}

	// ---------------------------------------------------------------- interaction

	@Override
	public boolean isPickable() {
		return !isRemoved();
	}

	@Override
	public boolean canBeCollidedWith(Entity other) {
		return true;
	}

	@Override
	public InteractionResult interact(Player player, InteractionHand hand, Vec3 location) {
		if (hand != InteractionHand.MAIN_HAND) return InteractionResult.PASS;
		ItemStack stack = player.getItemInHand(hand);
		Item item = stack.getItem();
		if (!(player instanceof ServerPlayer p)) return handles(stack) ? InteractionResult.SUCCESS : InteractionResult.PASS;
		if (heat > WARNING_HEAT && !isCoolant(item)) p.addEffect(new MobEffectInstance(MobEffects.SLOWNESS, 200, 0));

		if (item == Items.CLOCK) Aiming.toggle(p, this);
		else if (item == Items.STICK) ramrod(p);
		else if (item == Items.GUNPOWDER) loadPowder(p, stack);
		else if (item == Items.FLINT_AND_STEEL || item == Items.TORCH) fire(p);
		else if (item == Items.GOLD_NUGGET) Msg.send(p, "temp", Math.round(heat), powder,
				ammo == null ? net.minecraft.network.chat.Component.translatable("cannons.msg.none") : new ItemStack(ammo.item()).getHoverName(),
				format(elevation()));
		else if (isCoolant(item)) cool(p, stack);
		else if (Ammo.of(item) != null) loadAmmo(p, stack, Ammo.of(item));
		else if (stack.isEmpty()) adjust(p, location);
		else return InteractionResult.PASS;
		return InteractionResult.SUCCESS_SERVER;
	}

	private static boolean handles(ItemStack stack) {
		Item item = stack.getItem();
		return stack.isEmpty() || item == Items.CLOCK || item == Items.STICK || item == Items.GUNPOWDER || item == Items.FLINT_AND_STEEL
				|| item == Items.TORCH || item == Items.GOLD_NUGGET || isCoolant(item) || Ammo.of(item) != null;
	}

	private static boolean isCoolant(Item item) {
		return item == Items.WATER_BUCKET || item == Items.ICE || item == Items.SNOW_BLOCK;
	}

	/** Empty hand: push the barrel by hand, away from the clicked side. Sneak for larger steps. */
	private void adjust(ServerPlayer player, Vec3 hit) {
		if (fuseBurning()) return;
		// the hit location is relative to the entity position
		Vec3 forward = Ballistics.direction(heading(), 0);
		Vec3 right = new Vec3(-forward.z, 0, forward.x);
		double side = hit.x * right.x + hit.z * right.z;
		double up = hit.y - type().pivotY;
		float step = player.isShiftKeyDown() ? 2.0f : 0.5f;
		if (Math.abs(side) > 0.3) turn(side > 0 ? -step : step, 0);
		else turn(0, up >= 0 ? -step : step);
		Msg.send(player, "angles", format(traverse()), format(elevation()));
		Preview.show(player, this);
	}

	private void ramrod(ServerPlayer player) {
		if (fuseBurning()) {
			Msg.send(player, "firing");
		} else if (soot > 0) {
			soot = Math.max(0, soot - 0.5f);
			sound(SoundEvents.SNOW_HIT, 1f, soot > 0 ? 0.6f : 1.2f);
			if (soot > 0) Msg.send(player, "cleaning", Mth.ceil(soot / 0.5f));
			else Msg.send(player, "cleaned");
		} else if (ammo == null) {
			Msg.send(player, powder > 0 ? "no_projectile" : "cleaned");
		} else if (pushed < PUSHES) {
			pushed++;
			sound(pushed < PUSHES ? SoundEvents.STONE_HIT : SoundEvents.ANVIL_LAND, 0.6f, 0.6f);
			if (pushed < PUSHES) Msg.send(player, "pushing", PUSHES - pushed);
			else Msg.send(player, "ready");
		} else {
			Msg.send(player, "ready");
		}
	}

	private void loadPowder(ServerPlayer player, ItemStack stack) {
		CannonType t = type();
		if (fuseBurning()) Msg.send(player, "firing");
		else if (soot > 0) Msg.send(player, "dirty");
		else if (ammo != null) Msg.send(player, "has_projectile");
		else if (powder >= t.maxPowder + 1) Msg.send(player, "powder_full");
		else {
			// sneaking fills up to the safe maximum at once; overloading takes single clicks
			int amount = player.isShiftKeyDown() ? Math.max(1, Math.min(stack.getCount(), t.maxPowder - powder)) : 1;
			powder += amount;
			consume(player, stack, amount);
			sound(SoundEvents.SAND_HIT, 1f, 1.5f);
			Msg.send(player, powder > t.maxPowder ? "powder_over" : "powder", powder, t.maxPowder);
		}
	}

	private void loadAmmo(ServerPlayer player, ItemStack stack, Ammo loaded) {
		if (fuseBurning()) Msg.send(player, "firing");
		else if (soot > 0) Msg.send(player, "dirty");
		else if (powder == 0) Msg.send(player, "no_powder");
		else if (ammo != null) Msg.send(player, "has_projectile");
		else {
			Msg.send(player, "loaded", stack.getHoverName());
			ammo = loaded;
			pushed = 0;
			consume(player, stack, 1);
			sound(SoundEvents.IRON_GOLEM_ATTACK, 1f, 0.5f);
		}
	}

	private static void consume(Player player, ItemStack stack, int amount) {
		if (!player.getAbilities().instabuild) stack.shrink(amount);
	}

	private void cool(ServerPlayer player, ItemStack stack) {
		if (heat <= WARNING_HEAT) {
			Msg.send(player, "cooled", Math.round(heat));
			return;
		}
		heat -= 50;
		if (!player.getAbilities().instabuild) {
			if (stack.is(Items.WATER_BUCKET)) player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.BUCKET));
			else stack.shrink(1);
		}
		sound(SoundEvents.FIRE_EXTINGUISH, 1f, 1f);
		((ServerLevel) level()).sendParticles(ParticleTypes.CLOUD, getX(), getY() + type().pivotY, getZ(), 20, 0.4, 0.3, 0.4, 0.02);
		Msg.send(player, "cooled", Math.round(heat));
	}

	// ---------------------------------------------------------------- firing

	/** Lights the fuse. A sneaking player (or redstone) first reloads from a chest next to the cannon. */
	public void fire(ServerPlayer player) {
		if (fuseBurning()) {
			Msg.send(player, "firing");
			return;
		}
		if (ammo == null && player != null && player.isShiftKeyDown()) {
			Msg.send(player, reloadFromChest() ? "ready" : "no_chest");
			return; // next click fires, as in the plugin
		}
		String problem = soot > 0 ? "dirty" : powder == 0 ? "no_powder" : ammo == null ? "no_projectile"
				: pushed < PUSHES ? "not_pushed" : heat + powder * HEAT_PER_POWDER > CRITICAL_HEAT ? "hot" : null;
		if (problem != null) {
			Msg.send(player, problem);
			return;
		}
		shooter = player == null ? null : player.getUUID();
		fuse = 20 + random.nextInt(11);
		entityData.set(FUSE, true);
		sound(SoundEvents.TNT_PRIMED, 2f, 1f);
		Msg.send(player, "lit");
	}

	private boolean reloadFromChest() {
		for (BlockPos pos : BlockPos.betweenClosed(blockPosition().offset(-2, -1, -2), blockPosition().offset(2, 1, 2))) {
			BlockEntity be = level().getBlockEntity(pos);
			if (!(be instanceof Container chest)) continue;
			Ammo found = null;
			int powderAvailable = 0;
			for (int i = 0; i < chest.getContainerSize(); i++) {
				ItemStack s = chest.getItem(i);
				if (s.is(Items.GUNPOWDER)) powderAvailable += s.getCount();
				else if (found == null && !s.isEmpty()) found = Ammo.of(s.getItem());
			}
			int need = Math.max(0, type().maxPowder - powder);
			if (found == null || powderAvailable < need) continue;
			take(chest, Items.GUNPOWDER, need);
			take(chest, found.item(), 1);
			powder += need;
			ammo = found;
			pushed = PUSHES;
			soot = 0;
			sound(SoundEvents.IRON_GOLEM_ATTACK, 1f, 0.5f);
			return true;
		}
		return false;
	}

	private static void take(Container chest, Item item, int amount) {
		for (int i = 0; i < chest.getContainerSize() && amount > 0; i++) {
			ItemStack s = chest.getItem(i);
			if (!s.is(item)) continue;
			int n = Math.min(amount, s.getCount());
			s.shrink(n);
			amount -= n;
		}
		chest.setChanged();
	}

	private void shoot(ServerLevel level) {
		CannonType t = type();
		Vec3 muzzle = muzzlePos();
		Vec3 aim = barrelDirection();

		// overloading can burst the barrel: (overload * 0.1)^2 in the plugin, raised here so it is felt
		int over = powder - t.maxPowder;
		double hot = Math.max(0, (heat - CRITICAL_HEAT) / (MAX_HEAT - CRITICAL_HEAT));
		if ((over > 0 && random.nextDouble() < 0.15 * over) || random.nextDouble() < hot * hot * hot) {
			burst(level);
			return;
		}

		double speed = Ballistics.speed(t, ammo, powder);
		double spread = Math.toRadians(t.spread * ammo.spread);
		Player owner = shooter == null ? null : level.getPlayerByUUID(shooter);
		for (int i = 0; i < ammo.bullets; i++) {
			Vec3 dir = aim.add(random.nextGaussian() * spread, random.nextGaussian() * spread, random.nextGaussian() * spread).normalize();
			CannonballEntity ball = new CannonballEntity(CannonsMod.CANNONBALL, level);
			ball.launch(ammo, muzzle, dir.scale(speed), owner, this);
			level.addFreshEntity(ball);
		}

		level.sendParticles(ParticleTypes.EXPLOSION, muzzle.x, muzzle.y, muzzle.z, 2, 0.1, 0.1, 0.1, 0);
		for (int i = 1; i <= 25; i++) {
			Vec3 p = muzzle.add(aim.scale(i * 0.12));
			level.sendParticles(ParticleTypes.LARGE_SMOKE, p.x, p.y, p.z, 4, i * 0.015, i * 0.015, i * 0.015, 0.02);
			if (i < 9) level.sendParticles(ParticleTypes.FLAME, p.x, p.y, p.z, 4, 0.08, 0.08, 0.08, 0.03);
		}
		level.sendParticles(ParticleTypes.CAMPFIRE_COSY_SMOKE, muzzle.x, muzzle.y, muzzle.z, 10, 0.3, 0.2, 0.3, 0.01);
		sound(SoundEvents.GENERIC_EXPLODE.value(), 6f, 1.3f);

		// blast confusion for bystanders without a helmet
		for (LivingEntity e : level.getEntitiesOfClass(LivingEntity.class, getBoundingBox().inflate(3))) {
			if (e.getItemBySlot(net.minecraft.world.entity.EquipmentSlot.HEAD).isEmpty())
				e.addEffect(new MobEffectInstance(MobEffects.NAUSEA, 100, 0));
		}

		heat += powder * HEAT_PER_POWDER;
		soot = Math.min(1.5f, soot + powder * SOOT_PER_POWDER);
		powder = 0;
		ammo = null;
		pushed = 0;
		entityData.set(SHOTS, entityData.get(SHOTS) + 1);
	}

	private void burst(ServerLevel level) {
		Vec3 c = position().add(0, type().pivotY, 0);
		discard();
		level.explode(null, c.x, c.y, c.z, 2.0f + powder * 0.4f, Level.ExplosionInteraction.TNT);
	}

	@Override
	public void tick() {
		super.tick();
		if (level() instanceof ServerLevel level) serverTick(level);
		else clientTick();
	}

	private void serverTick(ServerLevel level) {
		fall();
		if (heat > 0) heat = Math.max(0, heat - (0.02f + heat * 0.0005f));
		if (heat > CRITICAL_HEAT && tickCount % 5 == 0)
			level.sendParticles(ParticleTypes.SMOKE, getX(), getY() + type().pivotY, getZ(), 6, 0.3, 0.2, 0.3, 0.01);

		boolean redstone = level.hasNeighborSignal(blockPosition()) || level.hasNeighborSignal(blockPosition().below());
		if (redstone && !redstoneWasOn && !fuseBurning()) {
			if (ammo == null) reloadFromChest();
			if (ammo != null) fire(null);
		}
		redstoneWasOn = redstone;

		if (fuse >= 0) {
			Vec3 vent = position().add(0, type().pivotY + 0.45, 0).add(Ballistics.direction(heading(), 0).scale(type().pivotZ - (type() == CannonType.CLASSIC ? 0.6 : 0.4)));
			level.sendParticles(ParticleTypes.SMOKE, vent.x, vent.y, vent.z, 2, 0.03, 0.05, 0.03, 0.01);
			level.sendParticles(ParticleTypes.SMALL_FLAME, vent.x, vent.y, vent.z, 1, 0.02, 0.02, 0.02, 0.005);
			if (fuse-- == 0) {
				entityData.set(FUSE, false);
				shoot(level);
			}
		}
	}

	/** The carriage rests on the ground and drops if it is dug away. */
	private void fall() {
		if (onGround() && tickCount % 10 != 0) return;
		setDeltaMovement(0, Math.max(-1.5, getDeltaMovement().y - 0.04), 0);
		move(net.minecraft.world.entity.MoverType.SELF, getDeltaMovement());
	}

	private void clientTick() {
		float newHeading = heading();
		if (!animationStarted) {
			animationStarted = true;
			heading = prevHeading = newHeading;
			pitchAnim = prevPitchAnim = elevation();
			seenShots = entityData.get(SHOTS);
		}
		prevHeading = heading;
		prevPitchAnim = pitchAnim;
		prevWheelLeft = wheelLeft;
		prevWheelRight = wheelRight;
		float turned = Mth.clamp(Mth.wrapDegrees(newHeading - heading) * 0.5f, -TURN_SPEED, TURN_SPEED);
		heading += turned;
		pitchAnim += (elevation() - pitchAnim) * 0.5f;
		// pivoting on the spot: the wheels roll in opposite directions (half track 0.7, wheel radius 0.45)
		float roll = turned * Mth.DEG_TO_RAD * 0.7f / 0.45f * 1.5f;
		wheelLeft += roll;
		wheelRight -= roll;
		if (entityData.get(SHOTS) != seenShots) {
			seenShots = entityData.get(SHOTS);
			recoil = 16;
		}
		if (recoil > 0) {
			// jump back, then get pushed forward again
			float back = recoil > 11 ? 0.45f : -0.45f * 5 / 11f;
			wheelLeft -= back;
			wheelRight -= back;
			recoil--;
		}
	}

	/** Carriage displacement from recoil in blocks, for the renderer. */
	public float recoilOffset(float partialTick) {
		if (recoil <= 0) return 0;
		float age = 16 - recoil - 1 + partialTick;
		return age < 4 ? 0.4f * Math.max(0, age) / 4 : 0.4f * Math.max(0, 16 - age) / 12;
	}

	// ---------------------------------------------------------------- damage, dismantling, saving

	@Override
	public boolean skipAttackInteraction(Entity attacker) {
		if (attacker instanceof ServerPlayer p && p.getMainHandItem().isEmpty() && p.isShiftKeyDown() && !fuseBurning()) {
			dismantle((ServerLevel) level());
		}
		return true;
	}

	/** Gives the building blocks and the charge back. */
	private void dismantle(ServerLevel level) {
		CannonType t = type();
		switch (t) {
			case CLASSIC -> {
				drop(level, Vanilla.item("black_wool"), 3);
				drop(level, Items.STONE_BUTTON, 2);
				drop(level, Items.TORCH, 1);
			}
			case IRON -> {
				drop(level, Items.IRON_BLOCK, 2);
				drop(level, Items.STONE_BUTTON, 2);
				drop(level, Items.TORCH, 1);
			}
			case MORTAR -> {
				drop(level, Items.IRON_BLOCK, 2);
				drop(level, Items.STONE_BUTTON, 1);
				drop(level, Items.HEAVY_WEIGHTED_PRESSURE_PLATE, 1);
			}
		}
		if (powder > 0) drop(level, Items.GUNPOWDER, powder);
		if (ammo != null) drop(level, ammo.item(), 1);
		sound(SoundEvents.ANVIL_USE, 1f, 0.5f);
		discard();
	}

	private void drop(ServerLevel level, Item item, int count) {
		spawnAtLocation(level, new ItemStack(item, count));
	}

	/** Only explosions can wreck a cannon; a loaded one then blows up as well. */
	@Override
	public boolean hurtServer(ServerLevel level, DamageSource source, float amount) {
		if (isRemoved() || !source.is(net.minecraft.tags.DamageTypeTags.IS_EXPLOSION) || amount < 12) return false;
		if (powder > 0) burst(level);
		else {
			sound(SoundEvents.ZOMBIE_ATTACK_IRON_DOOR, 1f, 0.5f);
			discard();
		}
		return true;
	}

	private void sound(SoundEvent event, float volume, float pitch) {
		level().playSound(null, getX(), getY(), getZ(), event, SoundSource.BLOCKS, volume, pitch);
	}

	@Override
	protected void addAdditionalSaveData(ValueOutput out) {
		out.putInt("Design", type().ordinal());
		out.putFloat("BaseYaw", entityData.get(BASE_YAW));
		out.putFloat("Traverse", traverse());
		out.putFloat("Elevation", elevation());
		out.putInt("Powder", powder);
		out.putInt("Ammo", ammo == null ? -1 : ammo.ordinal());
		out.putInt("Pushed", pushed);
		out.putFloat("Soot", soot);
		out.putFloat("Heat", heat);
	}

	@Override
	protected void readAdditionalSaveData(ValueInput in) {
		entityData.set(TYPE, in.getIntOr("Design", 0));
		entityData.set(BASE_YAW, in.getFloatOr("BaseYaw", 0));
		entityData.set(TRAVERSE, in.getFloatOr("Traverse", 0));
		entityData.set(ELEVATION, in.getFloatOr("Elevation", 0));
		powder = in.getIntOr("Powder", 0);
		ammo = Ammo.byIndex(in.getIntOr("Ammo", -1));
		pushed = in.getIntOr("Pushed", 0);
		soot = in.getFloatOr("Soot", 0);
		heat = in.getFloatOr("Heat", 0);
		refreshDimensions();
	}

	@Override
	public net.minecraft.world.entity.EntityDimensions getDimensions(net.minecraft.world.entity.Pose pose) {
		CannonType t = type();
		return net.minecraft.world.entity.EntityDimensions.scalable(t.width, t.height);
	}

	@Override
	public void onSyncedDataUpdated(EntityDataAccessor<?> accessor) {
		super.onSyncedDataUpdated(accessor);
		if (TYPE.equals(accessor)) refreshDimensions();
	}
}
