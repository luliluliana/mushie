package com.mushie;

import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.EquipmentSlot;
import net.minecraft.entity.ItemEntity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.attribute.DefaultAttributeContainer;
import net.minecraft.entity.attribute.EntityAttributes;
import net.minecraft.entity.damage.DamageSource;
import net.minecraft.entity.data.DataTracker;
import net.minecraft.entity.data.TrackedData;
import net.minecraft.entity.data.TrackedDataHandlerRegistry;
import net.minecraft.entity.mob.MobEntity;
import net.minecraft.entity.passive.PassiveEntity;
import net.minecraft.entity.passive.TameableEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundEvents;
import net.minecraft.util.ActionResult;
import net.minecraft.util.Hand;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.World;
import net.minecraft.world.chunk.Chunk;
import net.minecraft.world.chunk.ChunkStatus;

/**
 * Mushie: cubo-hongo que salta como slime.
 * - Mira siempre al bloque de hongo mas cercano y se esconde pegado a el (10-30 s),
 *   luego espera 20-120 s. Escondido es solido (se puede saltar encima).
 * - Con petalos rosas (pink petals) se adopta y te sigue.
 * - Con el Stemcap puesto no se esconde mas.
 */
public class MushieEntity extends TameableEntity {
	private static final TrackedData<Boolean> HIDDEN =
			DataTracker.registerData(MushieEntity.class, TrackedDataHandlerRegistry.BOOLEAN);

	private static final int SCAN_RADIUS = 12;
	private static final int SCAN_HEIGHT = 6;
	private static final double OWNER_LEAVE_DIST_SQ = 15.0 * 15.0;
	private static final double OWNER_HIDE_DIST_SQ = 14.0 * 14.0;

	private final World mushieWorld;

	// --- estado (solo servidor) ---
	private int hiddenTicks;
	private int cooldown;
	private int hopDelay = 20;
	private int scanTimer;
	private int approachTicks;
	private int wanderTicks;
	private float lastHealth;
	private BlockPos nearestMushroom;
	private BlockPos hideBlock;
	private BlockPos hideCell;
	private Vec3d wanderTarget;

	// --- animacion de squash & stretch (cliente y servidor) ---
	public float squish;
	public float prevSquish;
	private float targetSquish;
	private boolean wasOnGround;

	public MushieEntity(EntityType<? extends TameableEntity> type, World world) {
		super(type, world);
		this.mushieWorld = world;
		this.lastHealth = this.getHealth();
	}

	public static DefaultAttributeContainer.Builder createMushieAttributes() {
		return MobEntity.createMobAttributes()
				.add(EntityAttributes.MAX_HEALTH, 8.0)
				.add(EntityAttributes.MOVEMENT_SPEED, 0.3);
	}

	@Override
	protected void initDataTracker(DataTracker.Builder builder) {
		super.initDataTracker(builder);
		builder.add(HIDDEN, false);
	}

	public boolean isHidden() {
		return this.dataTracker.get(HIDDEN);
	}

	private void setHidden(boolean value) {
		this.dataTracker.set(HIDDEN, value);
	}

	public boolean hasHat() {
		return !this.getEquippedStack(EquipmentSlot.HEAD).isEmpty();
	}

	@Override
	public PassiveEntity createChild(ServerWorld world, PassiveEntity other) {
		return null; // no se reproducen
	}

	
	@Override
	public boolean isBreedingItem(ItemStack stack) {
		return false; // no se reproducen
	}

	@Override
	public boolean canImmediatelyDespawn(double distanceSquared) {
		return false;
	}

	/** Escondido = bloque solido: se puede caminar y saltar encima. */
	@Override
	public boolean isCollidable(Entity other) {
		return this.isHidden();
	}

	@Override
	public boolean isPushable() {
		return !this.isHidden() && super.isPushable();
	}

	@Override
	public void tick() {
		super.tick();
		updateSquish();
		if (!mushieWorld.isClient()) {
			serverTick();
		}
	}

	private void updateSquish() {
		prevSquish = squish;
		boolean ground = this.isOnGround();
		if (ground && !wasOnGround) {
			targetSquish = -0.5f;
		} else if (!ground && wasOnGround) {
			targetSquish = 1.0f;
		}
		wasOnGround = ground;
		targetSquish *= 0.8f;
		squish += (targetSquish - squish) * 0.5f;
	}

	// ------------------------------------------------------------ interaccion

	@Override
	public ActionResult interactMob(PlayerEntity player, Hand hand) {
		ItemStack stack = player.getStackInHand(hand);
		boolean petals = stack.isOf(Items.PINK_PETALS) && !this.isTamed();
		boolean cap = stack.isOf(MushieMod.STEMCAP);
		boolean handled = this.isHidden() || this.hasHat() || petals || cap;
		if (!handled) {
			return super.interactMob(player, hand);
		}
		if (mushieWorld.isClient()) {
			return ActionResult.SUCCESS;
		}

		if (this.isHidden()) { // clickearlo lo saca del escondite
			unhide(400 + this.random.nextInt(2001));
		}

		if (petals) {
			stack.decrementUnlessCreative(1, player);
			if (this.random.nextInt(3) == 0) {
				this.setTamedBy(player);
				this.setHealth(this.getMaxHealth());
				mushieWorld.sendEntityStatus(this, (byte) 7); // corazones
			} else {
				mushieWorld.sendEntityStatus(this, (byte) 6); // humo
			}
			return ActionResult.SUCCESS;
		}
		if (this.hasHat()) { // click derecho = sacarle el gorro
			dropHat();
			this.playSound(SoundEvents.ENTITY_SLIME_JUMP, 0.5f, 0.8f);
			return ActionResult.SUCCESS;
		}
		if (cap) { // ponerle el gorro
			this.equipStack(EquipmentSlot.HEAD, stack.copyWithCount(1));
			stack.decrementUnlessCreative(1, player);
			this.playSound(SoundEvents.ENTITY_SLIME_JUMP, 0.5f, 1.6f);
			return ActionResult.SUCCESS;
		}
		return ActionResult.SUCCESS;
	}

	private void dropHat() {
		ItemStack hat = this.getEquippedStack(EquipmentSlot.HEAD).copy();
		this.equipStack(EquipmentSlot.HEAD, ItemStack.EMPTY);
		if (!hat.isEmpty()) {
			ItemEntity item = new ItemEntity(mushieWorld, this.getX(), this.getY() + 0.6, this.getZ(), hat);
			item.setToDefaultPickupDelay();
			mushieWorld.spawnEntity(item);
		}
	}

	@Override
	public void onDeath(DamageSource source) {
		if (!mushieWorld.isClient() && this.hasHat()) {
			dropHat();
		}
		super.onDeath(source);
	}

	// ------------------------------------------------------------------ IA

	private void serverTick() {
		float hp = this.getHealth();
		boolean hurt = hp < lastHealth;
		lastHealth = hp;

		if (scanTimer-- <= 0) {
			scanTimer = 20;
			nearestMushroom = findNearestMushroom();
		}

		LivingEntity owner = this.isTamed() ? this.getOwner() : null;

		if (this.isHidden()) {
			tickHidden(hurt, owner);
			return;
		}

		if (this.hasNoGravity()) {
			this.setNoGravity(false); // por si se guardo el mundo estando escondido
		}
		if (cooldown > 0) {
			cooldown--;
		}

		// la cara siempre mira al bloque de hongo mas cercano
		if (nearestMushroom != null) {
			faceBlock(nearestMushroom);
		}

		// nadar como slime
		if (this.isTouchingWater()) {
			Vec3d v = this.getVelocity();
			if (v.y < 0.1) {
				this.setVelocity(v.x, v.y + 0.04, v.z);
			}
		}

		// Con gorro no se esconde. Si tiene dueno, solo se esconde si el dueno esta cerca del bloque.
		boolean canHide = !this.hasHat() && cooldown <= 0 && nearestMushroom != null;
		if (canHide && owner != null) {
			canHide = owner.squaredDistanceTo(nearestMushroom.getX() + 0.5, nearestMushroom.getY() + 0.5,
					nearestMushroom.getZ() + 0.5) <= OWNER_HIDE_DIST_SQ;
		}
		if (canHide && tryHide()) {
			return;
		}
		approachTicks = 0;

		if (owner != null) {
			follow(owner);
		} else {
			wander();
		}
	}

	private void follow(LivingEntity owner) {
		double d2 = this.squaredDistanceTo(owner);
		if (d2 > 144.0) {
			this.tryTeleportToOwner();
			return;
		}
		if (d2 > 9.0 && this.isOnGround() && --hopDelay <= 0) {
			double dx = owner.getX() - this.getX();
			double dz = owner.getZ() - this.getZ();
			double dist = Math.sqrt(dx * dx + dz * dz);
			hop(dx, dz, dist, MathHelper.clamp(dist / 5.0, 0.12, 0.3));
		}
	}

	private boolean tryHide() {
		BlockPos block = nearestMushroom;
		BlockPos cell = bestCell(block);
		if (cell == null) {
			return false;
		}
		double dx = cell.getX() + 0.5 - this.getX();
		double dz = cell.getZ() + 0.5 - this.getZ();
		double dist = Math.sqrt(dx * dx + dz * dz);
		double dy = this.getY() - cell.getY();

		if (dist <= 0.75 && dy > -0.6 && dy < 1.1) {
			attach(cell, block);
			return true;
		}
		if (++approachTicks > 400) { // no llega: se rinde un rato
			approachTicks = 0;
			cooldown = 100 + this.random.nextInt(200);
			return false;
		}
		if (this.isOnGround() && --hopDelay <= 0) {
			hop(dx, dz, dist, MathHelper.clamp(dist / 5.0, 0.1, 0.28));
		}
		return true;
	}

	private void wander() {
		if (!this.isOnGround() || --hopDelay > 0) {
			return;
		}
		boolean need = wanderTarget == null || wanderTicks-- <= 0
				|| wanderTarget.squaredDistanceTo(this.getX(), wanderTarget.y, this.getZ()) < 1.0;
		if (need) {
			if (this.random.nextInt(4) == 0) { // a veces se queda quieto un ratito
				wanderTarget = null;
				hopDelay = 20 + this.random.nextInt(40);
				return;
			}
			wanderTarget = new Vec3d(this.getX() + (this.random.nextDouble() - 0.5) * 16, this.getY(),
					this.getZ() + (this.random.nextDouble() - 0.5) * 16);
			wanderTicks = 8;
		}
		double dx = wanderTarget.x - this.getX();
		double dz = wanderTarget.z - this.getZ();
		hop(dx, dz, Math.sqrt(dx * dx + dz * dz), 0.26);
	}

	private void hop(double dx, double dz, double dist, double speed) {
		if (dist < 1.0E-4) {
			dist = 1.0E-4;
		}
		this.setVelocity(dx / dist * speed, 0.42, dz / dist * speed);
		this.playSound(SoundEvents.ENTITY_SLIME_JUMP, 0.5f, 1.3f);
		hopDelay = 8 + this.random.nextInt(12);
	}

	private void attach(BlockPos cell, BlockPos block) {
		setHidden(true);
		hiddenTicks = 200 + this.random.nextInt(401); // 10-30 s
		hideCell = cell;
		hideBlock = block;
		approachTicks = 0;
		this.setNoGravity(true);
		this.setVelocity(Vec3d.ZERO);
		this.setPosition(cell.getX() + 0.5, cell.getY(), cell.getZ() + 0.5);
		faceBlock(block);
	}

	private void tickHidden(boolean hurt, LivingEntity owner) {
		this.setVelocity(Vec3d.ZERO);
		this.setPosition(hideCell.getX() + 0.5, hideCell.getY(), hideCell.getZ() + 0.5);
		faceBlock(hideBlock);
		hiddenTicks--;

		if (this.hasHat() || !isMushroom(mushieWorld.getBlockState(hideBlock))) {
			unhide(400 + this.random.nextInt(2001));
		} else if (owner != null && this.squaredDistanceTo(owner) > OWNER_LEAVE_DIST_SQ) {
			unhide(100); // el dueno se alejo mas de 15 bloques: sale a seguirlo
		} else if (hurt || hiddenTicks <= 0) {
			unhide(400 + this.random.nextInt(2001)); // 20-120 s
		}
	}

	private void unhide(int newCooldown) {
		setHidden(false);
		this.setNoGravity(false);
		cooldown = newCooldown;
		hopDelay = 10;
		hideCell = null;
		hideBlock = null;
		wanderTarget = null;
	}

	/** Celda libre pegada a un lado del bloque, la mas cercana a Mushie. */
	private BlockPos bestCell(BlockPos block) {
		BlockPos best = null;
		double bestD = Double.MAX_VALUE;
		for (Direction d : Direction.values()) {
			if (!d.getAxis().isHorizontal()) {
				continue;
			}
			BlockPos c = block.offset(d);
			BlockState s = mushieWorld.getBlockState(c);
			if (!s.getCollisionShape(mushieWorld, c).isEmpty() || !s.getFluidState().isEmpty()) {
				continue;
			}
			double dd = c.toCenterPos().squaredDistanceTo(this.getX(), this.getY() + 0.5, this.getZ());
			if (dd < bestD) {
				bestD = dd;
				best = c;
			}
		}
		return best;
	}

	private void faceBlock(BlockPos b) {
		double dx = b.getX() + 0.5 - this.getX();
		double dz = b.getZ() + 0.5 - this.getZ();
		float yaw = (float) (MathHelper.atan2(dz, dx) * 57.2957763671875) - 90.0f;
		this.setYaw(yaw);
		this.setBodyYaw(yaw);
		this.setHeadYaw(yaw);
		this.setPitch(0.0f);
	}

	private static boolean isMushroom(BlockState s) {
		return s.isOf(Blocks.RED_MUSHROOM_BLOCK) || s.isOf(Blocks.BROWN_MUSHROOM_BLOCK)
				|| s.isOf(Blocks.MUSHROOM_STEM);
	}

	/** Busca el bloque de hongo mas cercano sin forzar la carga de chunks. */
	private BlockPos findNearestMushroom() {
		int ox = this.getBlockX();
		int oy = this.getBlockY();
		int oz = this.getBlockZ();
		int minY = Math.max(mushieWorld.getBottomY(), oy - SCAN_HEIGHT);
		int maxY = Math.min(mushieWorld.getBottomY() + mushieWorld.getHeight() - 1, oy + SCAN_HEIGHT);

		BlockPos best = null;
		double bestD = Double.MAX_VALUE;
		BlockPos.Mutable m = new BlockPos.Mutable();
		int lastCx = Integer.MIN_VALUE;
		int lastCz = Integer.MIN_VALUE;
		Chunk chunk = null;

		for (int x = ox - SCAN_RADIUS; x <= ox + SCAN_RADIUS; x++) {
			for (int z = oz - SCAN_RADIUS; z <= oz + SCAN_RADIUS; z++) {
				int cx = x >> 4;
				int cz = z >> 4;
				if (chunk == null || cx != lastCx || cz != lastCz) {
					lastCx = cx;
					lastCz = cz;
					chunk = mushieWorld.getChunk(cx, cz, ChunkStatus.FULL, false);
				}
				if (chunk == null) {
					continue;
				}
				for (int y = minY; y <= maxY; y++) {
					m.set(x, y, z);
					if (isMushroom(chunk.getBlockState(m))) {
						double dx = x + 0.5 - this.getX();
						double dy = y + 0.5 - this.getY();
						double dz = z + 0.5 - this.getZ();
						double d = dx * dx + dy * dy + dz * dz;
						if (d < bestD) {
							bestD = d;
							best = m.toImmutable();
						}
					}
				}
			}
		}
		return best;
	}
}
