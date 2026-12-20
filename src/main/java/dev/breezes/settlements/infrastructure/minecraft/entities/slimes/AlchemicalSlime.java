package dev.breezes.settlements.infrastructure.minecraft.entities.slimes;

import dev.breezes.settlements.bootstrap.registry.entities.EntityRegistry;
import dev.breezes.settlements.bootstrap.registry.particles.ParticleTypeRegistry;
import dev.breezes.settlements.bootstrap.registry.sounds.SoundRegistry;
import dev.breezes.settlements.domain.animal.PetSquish;
import dev.breezes.settlements.domain.tags.SettlementsEntityTypeTags;
import dev.breezes.settlements.domain.time.ClockTicks;
import dev.breezes.settlements.domain.world.location.Location;
import dev.breezes.settlements.infrastructure.minecraft.entities.pet.PetOwnerLookup;
import dev.breezes.settlements.infrastructure.minecraft.entities.pet.PetReaction;
import dev.breezes.settlements.infrastructure.minecraft.entities.pet.Pettable;
import dev.breezes.settlements.infrastructure.minecraft.entities.villager.BaseVillager;
import dev.breezes.settlements.infrastructure.minecraft.persistence.PetOwnershipSavedData;
import dev.breezes.settlements.shared.util.RandomUtil;
import dev.breezes.settlements.shared.util.ResourceLocationUtil;
import lombok.AccessLevel;
import lombok.Getter;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.entity.AgeableMob;
import net.minecraft.world.entity.AnimationState;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.TamableAnimal;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.target.HurtByTargetGoal;
import net.minecraft.world.entity.ai.goal.target.NearestAttackableTargetGoal;
import net.minecraft.world.entity.ai.goal.target.OwnerHurtByTargetGoal;
import net.minecraft.world.entity.ai.navigation.PathNavigation;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import javax.annotation.Nonnull;
import javax.annotation.Nullable;
import java.util.List;
import java.util.UUID;

/**
 * A tamable villager pet that hops or blinks to follow its owner and attacks with landing slams.
 * <p>
 * The villager bond persists across saves. Hop, blink, and slam state is transient.
 */
public class AlchemicalSlime extends TamableAnimal implements Pettable {

    /**
     * The puff shown on the body, by {@link PuffState} ordinal. One state keeps a slam puff and an eating puff from
     * both being set.
     */
    private static final EntityDataAccessor<Integer> DATA_PUFF_STATE = SynchedEntityData.defineId(
            AlchemicalSlime.class, EntityDataSerializers.INT);
    private static final PuffState[] PUFF_STATES = PuffState.values();

    private static final double SUMMONED_MAX_HEALTH = 4.0D;
    private static final double MAX_HEALTH_PER_SLIME_BALL = 2.0D;
    private static final double MAX_HEALTH_CAP = 20.0D;
    private static final ResourceLocation SLIME_BALL_GROWTH_MODIFIER_ID = ResourceLocationUtil.mod("slime_ball_growth");
    private static final ClockTicks SLIME_BALL_EATING_PUFF_DURATION = ClockTicks.of(15);
    private static final double ATTACK_DAMAGE = 3.0D;
    // At hop speeds, the minimum progress required by navigation grows with the square of the speed. A higher speed
    // can make ordinary hop pauses count as stalls.
    private static final double MOVEMENT_SPEED = 0.2D;
    private static final double STROLL_SPEED_MODIFIER = 1.0D;
    private static final ClockTicks STROLL_INTERVAL = ClockTicks.of(20);
    private static final double FOLLOW_SPEED_MODIFIER = 1.0D;
    private static final float FOLLOW_START_DISTANCE = 10.0F;
    private static final float FOLLOW_STOP_DISTANCE = 3.0F;

    private static final float PUFF_SCALE = 3.0F;
    private static final float PUFF_SCALE_CHANGE_PER_TICK = 0.5F;
    private static final float EATING_PUFF_SCALE = 1.55F;
    private static final float EATING_PUFF_SCALE_CHANGE_PER_TICK = 0.1F;
    private static final ClockTicks PUFF_HOLD_AFTER_LANDING = ClockTicks.of(6);
    private static final ClockTicks PUFF_SAFETY_TIMEOUT = ClockTicks.of(40);
    private static final float PUFF_SOUND_VOLUME = 0.4F;
    private static final float PUFF_SOUND_BASE_PITCH = 1.7F;
    private static final float SLAM_SOUND_VOLUME = 0.6F;
    private static final float SLAM_SOUND_PITCH = 1.3F;
    private static final int SLAM_LANDING_PARTICLE_COUNT = 16;
    private static final double SLAM_LANDING_PARTICLE_RING_RADIUS = 1.1D;

    private static final float JUMP_SOUND_VOLUME = 0.4F;
    private static final float JUMP_SOUND_BASE_PITCH = 1.4F;
    private static final float SQUISH_SOUND_VOLUME = 0.4F;
    private static final float SQUISH_SOUND_BASE_PITCH = 1.25F;
    private static final float SOUND_PITCH_VARIATION = 0.2F;

    private static final float BLINK_SOUND_VOLUME = 0.3F;
    private static final float BLINK_SOUND_BASE_PITCH = 1.6F;
    private static final int BLINK_PARTICLE_COUNT = 14;
    private static final double BLINK_PARTICLE_SPREAD = 0.3D;
    private static final double BLINK_PARTICLE_SPEED = 0.5D;
    // Keep this ID distinct from inherited entity events and the petting event so each reaches its own handler.
    private static final byte BLINK_EVENT_ID = 66;
    // Allow time for the destination packet while limiting how long a missing update holds the blink.
    private static final ClockTicks BLINK_DESTINATION_TIMEOUT = ClockTicks.of(20);
    // Match the length of the blink_depart animation.
    private static final ClockTicks BLINK_DEPARTURE_DURATION = ClockTicks.of(5);
    // Match the length of the blink_arrive animation.
    private static final ClockTicks BLINK_ARRIVAL_DURATION = ClockTicks.of(7);
    // Keep this threshold above ordinary hop corrections and below the intended minimum blink displacement.
    private static final double BLINK_SNAP_DISTANCE_SQUARED = 1.5D * 1.5D;

    // Give the petting squish time to finish before attempting the blink.
    private static final ClockTicks PET_BLINK_DELAY = ClockTicks.of(10);

    private static final int LANDING_PARTICLE_COUNT = 4;
    private static final double LANDING_PARTICLE_RING_RADIUS = 0.52D;
    // Start the ring near the body's edge so the particles surround the slime's base.
    private static final double LANDING_PARTICLE_MIN_RADIUS_FRACTION = 0.5D;

    // Keep each minimum interval longer than its animation so a one-shot can finish before it plays again.
    private static final ClockTicks GLANCE_MIN_INTERVAL = ClockTicks.seconds(8);
    private static final ClockTicks GLANCE_MAX_INTERVAL = ClockTicks.seconds(20);
    private static final ClockTicks LOOK_MIN_INTERVAL = ClockTicks.seconds(15);
    private static final ClockTicks LOOK_MAX_INTERVAL = ClockTicks.seconds(45);

    private enum PuffState {
        RESTING,
        EATING,
        SLAM
    }

    @Getter(AccessLevel.PACKAGE)
    private final AlchemicalSlimeHopMoveControl hopMoveControl;

    private final PetReaction petReaction = PetReaction.builder()
            .cooldown(ClockTicks.seconds(1))
            .sound(SoundEvents.SLIME_SQUISH_SMALL)
            .build();

    // Assume the slime starts grounded to suppress a false landing when it spawns or loads on the ground.
    private boolean wasOnGroundLastTick = true;

    /**
     * Whether the client has received an authoritative ground state.
     */
    private boolean clientGroundStateReceived;

    /**
     * Continuous wobble that begins on the first client tick.
     */
    public final AnimationState idleWobbleAnimationState = new AnimationState();
    public final AnimationState idleGlanceAnimationState = new AnimationState();
    public final AnimationState hopLandAnimationState = new AnimationState();
    public final AnimationState blinkDepartAnimationState = new AnimationState();
    public final AnimationState blinkArriveAnimationState = new AnimationState();
    public final AnimationState lookLeftEyeWideAnimationState = new AnimationState();
    public final AnimationState lookRightEyeWideAnimationState = new AnimationState();
    public final AnimationState lookGooglyEyesAnimationState = new AnimationState();

    private int ticksUntilNextGlance = randomTicksBetween(GLANCE_MIN_INTERVAL, GLANCE_MAX_INTERVAL);
    private int ticksUntilNextLook = randomTicksBetween(LOOK_MIN_INTERVAL, LOOK_MAX_INTERVAL);

    /**
     * Whether a slam is awaiting its landing on the server.
     */
    private boolean slamArmed;

    /**
     * Server ticks until the slam puff deflates, or zero when it is not puffed for a slam.
     */
    private int puffTicksRemaining;

    /**
     * Server ticks until the eating puff deflates, or zero when it is not puffed for eating.
     */
    private int eatingPuffTicksRemaining;

    /**
     * Current client-side body scale from the puff.
     */
    private float puffScale = 1.0F;
    private float previousPuffScale = 1.0F;

    /**
     * Whether the client is holding the slime at its departure point for a blink.
     */
    private boolean blinkHolding;

    /**
     * Client ticks until the departure animation has played, or zero when it has.
     */
    private int blinkDepartureTicksRemaining;

    /**
     * Client ticks until the hold gives up waiting for a destination and arrives in place.
     */
    private int blinkHoldTimeoutTicksRemaining;

    /**
     * Client ticks until the arrival animation has played, or zero when it has or no arrival is playing.
     */
    private int blinkArrivalTicksRemaining;

    /**
     * The latest blink destination received during the hold, or null if none has arrived. Its rotation is saved
     * beside it.
     */
    @Nullable
    private Vec3 blinkDestination;
    private float blinkDestinationYRot;
    private float blinkDestinationXRot;

    /**
     * Server ticks until the blink attempt after petting, or zero when no attempt is pending.
     */
    private int petBlinkDelayTicksRemaining;

    public AlchemicalSlime(@Nonnull EntityType<? extends AlchemicalSlime> entityType, @Nonnull Level level) {
        super(entityType, level);
        this.hopMoveControl = new AlchemicalSlimeHopMoveControl(this);
        this.moveControl = this.hopMoveControl;
    }

    public static AttributeSupplier.Builder createAttributes() {
        return Mob.createMobAttributes()
                .add(Attributes.MAX_HEALTH, SUMMONED_MAX_HEALTH)
                .add(Attributes.MOVEMENT_SPEED, MOVEMENT_SPEED)
                .add(Attributes.ATTACK_DAMAGE, ATTACK_DAMAGE);
    }

    @Override
    protected void defineSynchedData(@Nonnull SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(DATA_PUFF_STATE, PuffState.RESTING.ordinal());
    }

    @Override
    protected void registerGoals() {
        this.goalSelector.addGoal(0, new FloatGoal(this));
        // Give slams priority over following so an active pursuit can continue even if the owner moves away.
        this.goalSelector.addGoal(1, new AlchemicalSlimeSlamGoal(this));
        this.goalSelector.addGoal(2, new AlchemicalSlimeFollowOwnerGoal(this, () -> false, FOLLOW_SPEED_MODIFIER,
                FOLLOW_START_DISTANCE, FOLLOW_STOP_DISTANCE));
        AlchemicalSlimeStrollGoal strollGoal = new AlchemicalSlimeStrollGoal(this, STROLL_SPEED_MODIFIER);
        strollGoal.setInterval(STROLL_INTERVAL.getTicksAsInt());
        this.goalSelector.addGoal(3, new AlchemicalSlimeBerryStealingGoal(this));
        this.goalSelector.addGoal(4, strollGoal);

        this.targetSelector.addGoal(1, new OwnerHurtByTargetGoal(this));
        this.targetSelector.addGoal(2, new HurtByTargetGoal(this));
        this.targetSelector.addGoal(3, new NearestAttackableTargetGoal<>(this, LivingEntity.class, true,
                target -> target.getType().is(SettlementsEntityTypeTags.VILLAGER_ENEMIES)));
    }

    /**
     * Immune to sweet berry bush damage, so blinking in and out of a bush never hurts.
     */
    @Override
    public boolean isInvulnerableTo(@Nonnull DamageSource source) {
        return source.is(DamageTypes.SWEET_BERRY_BUSH) || super.isInvulnerableTo(source);
    }

    /**
     * Returns false for the owner, creepers, and entities tagged as villager allies. Other targets follow the
     * inherited attack rules.
     */
    @Override
    public boolean canAttack(@Nonnull LivingEntity target) {
        EntityType<?> targetType = target.getType();
        if (targetType.is(SettlementsEntityTypeTags.VILLAGER_ALLIES) || targetType == EntityType.CREEPER) {
            return false;
        }

        return super.canAttack(target);
    }

    /**
     * Returns the villager owner loaded in this level, or null if the owner cannot be resolved here.
     */
    @Nullable
    @Override
    public BaseVillager getOwner() {
        return PetOwnerLookup.findLoadedVillagerOwner(this);
    }

    @Override
    protected PathNavigation createNavigation(@Nonnull Level level) {
        return new StraightLineNavigation(this, level);
    }

    @Override
    public boolean isFood(@Nonnull ItemStack stack) {
        return false;
    }

    @Override
    public boolean canFallInLove() {
        return false;
    }

    @Nullable
    @Override
    public AgeableMob getBreedOffspring(@Nonnull ServerLevel level, @Nonnull AgeableMob otherParent) {
        return null;
    }

    @Override
    public boolean canBeLeashed() {
        return false;
    }

    @Override
    protected boolean shouldDropLoot() {
        return false;
    }

    @Override
    public boolean shouldDropExperience() {
        return false;
    }

    /**
     * Allows distance-based despawning only while the slime is untamed.
     */
    @Override
    public boolean removeWhenFarAway(double distanceToClosestPlayer) {
        return !this.isTame();
    }

    @Nullable
    @Override
    protected SoundEvent getHurtSound(@Nonnull DamageSource damageSource) {
        return SoundEvents.SLIME_HURT_SMALL;
    }

    @Nullable
    @Override
    protected SoundEvent getDeathSound() {
        return SoundEvents.SLIME_DEATH_SMALL;
    }

    /**
     * Call on the server to assign the villager as the owner, tame the slime, and record the ownership bond.
     */
    public void bindToVillagerOwner(@Nonnull BaseVillager owner) {
        this.setOwnerUUID(owner.getUUID());
        this.setTame(true, false);

        if (this.level() instanceof ServerLevel serverLevel) {
            PetOwnershipSavedData.get(serverLevel).bond(this.getUUID(), owner.getUUID(), this.getType());
        }
    }

    /**
     * Call on the server to clear the owner UUID and tame flag. Leaves the saved bond intact.
     */
    public void forgetOwner() {
        this.setOwnerUUID(null);
        this.setTame(false, false);
    }

    /**
     * Clears ownership for slimes loaded in the given level whose saved bond and current owner both identify the
     * villager. Leaves the saved bonds intact.
     */
    public static void forgetOwnerOnLoadedSlimesOf(@Nonnull BaseVillager owner, @Nonnull ServerLevel level) {
        List<UUID> slimeIds = PetOwnershipSavedData.get(level)
                .petIdsOf(owner.getUUID(), EntityRegistry.ALCHEMICAL_SLIME.get());
        for (UUID slimeId : slimeIds) {
            if (!(level.getEntity(slimeId) instanceof AlchemicalSlime slime)) {
                continue;
            }
            if (owner.getUUID().equals(slime.getOwnerUUID())) {
                slime.forgetOwner();
            }
        }
    }

    /**
     * Clears ownership when the slime enters a server level with an owner UUID and a missing bond record.
     */
    @Override
    public void onAddedToLevel() {
        super.onAddedToLevel();

        if (!(this.level() instanceof ServerLevel serverLevel) || this.getOwnerUUID() == null) {
            return;
        }
        // A slime that was unloaded when its owner died can still have the owner's UUID in its saved data.
        if (!PetOwnershipSavedData.get(serverLevel).isBonded(this.getUUID())) {
            this.forgetOwner();
        }
    }

    /**
     * Releases the server-side ownership bond and clears the puff on death.
     */
    @Override
    public void die(@Nonnull DamageSource damageSource) {
        super.die(damageSource);

        // Check the dead flag after the superclass call because the death event can be canceled.
        if (this.dead && this.level() instanceof ServerLevel serverLevel) {
            PetOwnershipSavedData.get(serverLevel).release(this.getUUID());
            // Let the body shrink toward its resting size during the death animation.
            this.clearPuff();
        }
    }

    /**
     * Releases the server-side ownership bond when the removal reason destroys the slime. Chunk unloads and dimension
     * changes preserve the bond.
     */
    @Override
    public void remove(@Nonnull RemovalReason reason) {
        if (reason.shouldDestroy() && this.level() instanceof ServerLevel serverLevel) {
            PetOwnershipSavedData.get(serverLevel).release(this.getUUID());
        }

        super.remove(reason);
    }

    /**
     * Returns whether the slime should appear puffed for a slam. An eating puff returns false. The state is
     * synchronized to clients.
     */
    public boolean isPuffed() {
        return this.getPuffState() == PuffState.SLAM;
    }

    private PuffState getPuffState() {
        return PUFF_STATES[this.entityData.get(DATA_PUFF_STATE)];
    }

    private void setPuffState(PuffState state) {
        this.entityData.set(DATA_PUFF_STATE, state.ordinal());
    }

    /**
     * Call on the server to puff the slime slightly for eating, without a sound, and deflate it after the duration.
     * Calling again restarts the duration. A slam puff in progress takes precedence and is left unchanged.
     */
    public void puffForEating(@Nonnull ClockTicks duration) {
        if (this.isPuffed()) {
            return;
        }
        this.setPuffState(PuffState.EATING);
        this.eatingPuffTicksRemaining = duration.getTicksAsInt();
    }

    /**
     * Call on the server to puff the slime and arm a slam for its next landing. The charge expires if no landing
     * occurs before the safety timeout.
     */
    public void armSlam() {
        this.slamArmed = true;
        this.puffTicksRemaining = PUFF_SAFETY_TIMEOUT.getTicksAsInt();
        // A slam replaces an eating puff, which then has nothing left to deflate
        this.eatingPuffTicksRemaining = 0;
        if (!this.isPuffed()) {
            this.setPuffState(PuffState.SLAM);
            this.playSound(SoundEvents.PUFFER_FISH_BLOW_UP, PUFF_SOUND_VOLUME, this.randomizedPitch(PUFF_SOUND_BASE_PITCH));
        }
    }

    /**
     * Call on the server to cancel a pending slam and clear its puff. A puffed slime plays its deflation sound unless
     * it is silent. An eating puff is left as it is.
     */
    public void cancelSlam() {
        boolean wasPuffed = this.isPuffed();
        this.slamArmed = false;
        this.puffTicksRemaining = 0;
        if (wasPuffed) {
            this.setPuffState(PuffState.RESTING);
            this.playSound(SoundEvents.PUFFER_FISH_BLOW_OUT, PUFF_SOUND_VOLUME, this.randomizedPitch(PUFF_SOUND_BASE_PITCH));
        }
    }

    /**
     * Returns the interpolated client-side body scale from the slam or eating puff, with 1 representing the resting
     * size.
     *
     * @param partialTick the fraction of a tick elapsed since the previous scale sample, from zero to one
     */
    public float getPuffScale(float partialTick) {
        return Mth.lerp(partialTick, this.previousPuffScale, this.puffScale);
    }

    /**
     * Call on the server to play the takeoff sound for nearby players unless the slime is silent.
     */
    public void playHopSound() {
        this.playSound(SoundEvents.SLIME_JUMP_SMALL, JUMP_SOUND_VOLUME, this.randomizedPitch(JUMP_SOUND_BASE_PITCH));
    }

    /**
     * Blinks the slime to the landing while preserving its rotation, navigation path, and velocity. Resets its fall
     * distance and broadcasts the blink to clients, which draw the departure and arrival. Call on the server.
     *
     * @param landing a collision-free world position for the slime's feet on arrival
     */
    public void blinkTo(@Nonnull Vec3 landing) {
        this.moveTo(landing.x, landing.y, landing.z, this.getYRot(), this.getXRot());
        this.applyBlinkEffects();
    }

    /**
     * Attempts to teleport to a valid position near the loaded owner. A successful teleport stops navigation and
     * broadcasts the blink to clients if the position changed. Call on the server.
     */
    @Override
    public void tryToTeleportToOwner() {
        Vec3 departure = this.position();
        super.tryToTeleportToOwner();
        if (!this.position().equals(departure)) {
            this.applyBlinkEffects();
        }
    }

    /**
     * Returns whether the client has finished the departure and is hiding the slime until its blink destination
     * arrives.
     */
    public boolean isHiddenWaitingForBlinkDestination() {
        return this.blinkHolding && this.blinkDepartureTicksRemaining == 0 && this.blinkDestination == null;
    }

    /**
     * Starts a blink departure on the client for the blink event; a repeat during a hold only extends the wait for a
     * destination. Other events go to the petting reaction, then vanilla.
     */
    @Override
    public void handleEntityEvent(byte id) {
        if (id == BLINK_EVENT_ID) {
            this.beginBlinkDeparture();
            return;
        }
        if (this.petReaction.onEntityEvent(id, this.tickCount)) {
            return;
        }
        super.handleEntityEvent(id);
    }

    /**
     * Feeds a slime ball from the given hand, or refuses it at full growth. Otherwise consumes an empty main-hand
     * interaction as a petting attempt, even during the reaction cooldown.
     */
    @Override
    public InteractionResult mobInteract(@Nonnull Player player, @Nonnull InteractionHand hand) {
        ItemStack heldStack = player.getItemInHand(hand);
        if (heldStack.is(Items.SLIME_BALL)) {
            return this.feedSlimeBallFromPlayer(player, heldStack);
        }
        if (hand == InteractionHand.MAIN_HAND && heldStack.isEmpty()) {
            this.pet(player);
            return InteractionResult.sidedSuccess(this.level().isClientSide());
        }
        return super.mobInteract(player, hand);
    }

    private InteractionResult feedSlimeBallFromPlayer(Player player, ItemStack slimeBall) {
        boolean clientSide = this.level().isClientSide();
        if (!this.canGrowMaxHealth()) {
            if (!clientSide) {
                SoundRegistry.INTERACTION_FAIL.playGlobally(Location.fromEntity(this, false), this.getSoundSource());
            }
            // Consume rather than fail: a failed mobInteract becomes a pass, and the off-hand attempt would refuse again
            return InteractionResult.CONSUME;
        }
        if (!clientSide && this.tryEatSlimeBall()) {
            slimeBall.consume(1, player);
        }
        return InteractionResult.sidedSuccess(clientSide);
    }

    /**
     * Returns whether eating another slime ball would still raise this slime's max health.
     */
    public boolean canGrowMaxHealth() {
        return this.getMaxHealth() < MAX_HEALTH_CAP;
    }

    /**
     * Call on the server to eat one slime ball: raises max health by the step, or by what remains to the cap when
     * less, heals by the same amount, puffs, and squishes. Does nothing when the slime cannot grow. The caller owns the
     * ball and any refusal feedback.
     *
     * @return true if the ball was eaten, or false if the slime was already at the cap
     */
    public boolean tryEatSlimeBall() {
        if (!this.canGrowMaxHealth()) {
            return false;
        }

        double growth = Math.min(MAX_HEALTH_PER_SLIME_BALL, MAX_HEALTH_CAP - this.getMaxHealth());
        AttributeInstance maxHealth = this.getAttribute(Attributes.MAX_HEALTH);
        double totalGrowth = this.getSlimeBallGrowth(maxHealth) + growth;
        maxHealth.addOrReplacePermanentModifier(new AttributeModifier(SLIME_BALL_GROWTH_MODIFIER_ID, totalGrowth,
                AttributeModifier.Operation.ADD_VALUE));
        this.heal((float) growth);
        this.puffForEating(SLIME_BALL_EATING_PUFF_DURATION);
        this.playSound(SoundEvents.SLIME_SQUISH_SMALL, SQUISH_SOUND_VOLUME, this.randomizedPitch(SQUISH_SOUND_BASE_PITCH));
        return true;
    }

    private double getSlimeBallGrowth(AttributeInstance maxHealth) {
        AttributeModifier growth = maxHealth.getModifier(SLIME_BALL_GROWTH_MODIFIER_ID);
        if (growth == null) {
            return 0.0D;
        }
        return growth.amount();
    }

    /**
     * Triggers the petting reaction and schedules a blink attempt after the squish.
     *
     * @return true if the reaction played, or false on the client or during the cooldown
     */
    @Override
    public boolean pet(@Nonnull LivingEntity actor) {
        boolean reacted = this.petReaction.trigger(this);
        if (reacted) {
            this.petBlinkDelayTicksRemaining = PET_BLINK_DELAY.getTicksAsInt();
        }
        return reacted;
    }

    /**
     * Returns the client-side petting scale for this frame, or {@link PetSquish#IDENTITY} outside the reaction window.
     *
     * @param partialTick the fraction from the previous client tick to the current one, from zero to one
     */
    public PetSquish.Factors getPetSquishFactors(float partialTick) {
        return this.petReaction.squishFactors(this.tickCount, partialTick);
    }

    /**
     * During a blink hold, saves the first update beyond the blink distance threshold, and every update after it, as
     * the destination instead of moving. Interpolates other updates normally.
     */
    @Override
    public void lerpTo(double x, double y, double z, float yRot, float xRot, int steps) {
        if (!this.blinkHolding || (this.blinkDestination == null
                && this.distanceToSqr(x, y, z) <= BLINK_SNAP_DISTANCE_SQUARED)) {
            super.lerpTo(x, y, z, yRot, xRot, steps);
            return;
        }
        // The latest update wins because a blink that lands above the floor is followed by updates of its fall.
        this.blinkDestination = new Vec3(x, y, z);
        this.blinkDestinationYRot = yRot;
        this.blinkDestinationXRot = xRot;
    }

    // A saved blink destination is the lerp target, so an update that keeps the current target keeps the destination
    // instead of the held position.
    @Override
    public double lerpTargetX() {
        return this.blinkDestination != null ? this.blinkDestination.x : super.lerpTargetX();
    }

    @Override
    public double lerpTargetY() {
        return this.blinkDestination != null ? this.blinkDestination.y : super.lerpTargetY();
    }

    @Override
    public double lerpTargetZ() {
        return this.blinkDestination != null ? this.blinkDestination.z : super.lerpTargetZ();
    }

    @Override
    public float lerpTargetYRot() {
        return this.blinkDestination != null ? this.blinkDestinationYRot : super.lerpTargetYRot();
    }

    @Override
    public float lerpTargetXRot() {
        return this.blinkDestination != null ? this.blinkDestinationXRot : super.lerpTargetXRot();
    }

    @Override
    public void setOnGround(boolean onGround) {
        super.setOnGround(onGround);
        // Use the first server-reported ground state as the baseline to suppress a false takeoff or landing.
        if (this.level().isClientSide() && !this.clientGroundStateReceived) {
            this.clientGroundStateReceived = true;
            this.wasOnGroundLastTick = onGround;
        }
    }

    @Override
    public void tick() {
        super.tick();

        boolean groundStateKnown = !this.level().isClientSide() || this.clientGroundStateReceived;
        boolean landed = groundStateKnown && this.onGround() && !this.wasOnGroundLastTick;
        this.wasOnGroundLastTick = this.onGround();

        if (!this.level().isClientSide()) {
            if (this.petBlinkDelayTicksRemaining > 0) {
                this.petBlinkDelayTicksRemaining--;
                if (this.petBlinkDelayTicksRemaining == 0) {
                    this.hopMoveControl.tryBlinkInRandomDirection();
                }
            }
            if (landed) {
                float squishPitch = this.randomizedPitch(SQUISH_SOUND_BASE_PITCH);
                this.playSound(SoundEvents.SLIME_SQUISH_SMALL, SQUISH_SOUND_VOLUME, squishPitch);
            }
            if (landed && this.slamArmed) {
                this.resolveSlamOnLanding();
            }
            if (this.puffTicksRemaining > 0 && --this.puffTicksRemaining == 0) {
                this.cancelSlam();
            }
            if (this.eatingPuffTicksRemaining > 0 && --this.eatingPuffTicksRemaining == 0
                    && this.getPuffState() == PuffState.EATING) {
                this.setPuffState(PuffState.RESTING);
            }
            return;
        }

        if (this.blinkArrivalTicksRemaining > 0) {
            this.blinkArrivalTicksRemaining--;
        }
        this.tickBlinkHold();

        // Hop and blink animations on the same bones would add their offsets, so a landing during a hold or an arrival
        // starts no hop animation. A held slime is not where it landed, so it spawns no landing particles either.
        if (landed && !this.blinkHolding) {
            this.spawnLandingParticles();
            if (this.blinkArrivalTicksRemaining == 0) {
                this.hopLandAnimationState.start(this.tickCount);
            }
        }
        this.idleWobbleAnimationState.startIfStopped(this.tickCount);
        this.startIdleGlanceAndLookAtRandomTimes();
        this.previousPuffScale = this.puffScale;
        PuffState puffState = this.getPuffState();
        float targetPuffScale = switch (puffState) {
            case SLAM -> PUFF_SCALE;
            case EATING -> EATING_PUFF_SCALE;
            case RESTING -> 1.0F;
        };
        // A body larger than the eating puff is a slam puff on its way down, which deflates at the slam's pace
        float puffScaleChange = puffState == PuffState.SLAM || this.puffScale > EATING_PUFF_SCALE
                ? PUFF_SCALE_CHANGE_PER_TICK : EATING_PUFF_SCALE_CHANGE_PER_TICK;
        this.puffScale = Mth.approach(this.puffScale, targetPuffScale, puffScaleChange);
    }

    private void startIdleGlanceAndLookAtRandomTimes() {
        if (--this.ticksUntilNextGlance <= 0) {
            this.idleGlanceAnimationState.start(this.tickCount);
            this.ticksUntilNextGlance = randomTicksBetween(GLANCE_MIN_INTERVAL, GLANCE_MAX_INTERVAL);
        }
        if (--this.ticksUntilNextLook <= 0) {
            this.lookLeftEyeWideAnimationState.stop();
            this.lookRightEyeWideAnimationState.stop();
            this.lookGooglyEyesAnimationState.stop();
            AnimationState chosenLook = switch (RandomUtil.RANDOM.nextInt(3)) {
                case 0 -> this.lookLeftEyeWideAnimationState;
                case 1 -> this.lookRightEyeWideAnimationState;
                default -> this.lookGooglyEyesAnimationState;
            };
            chosenLook.start(this.tickCount);
            this.ticksUntilNextLook = randomTicksBetween(LOOK_MIN_INTERVAL, LOOK_MAX_INTERVAL);
        }
    }

    private static int randomTicksBetween(ClockTicks minimum, ClockTicks maximum) {
        return RandomUtil.randomInt(minimum.getTicksAsInt(), maximum.getTicksAsInt(), true);
    }

    private void resolveSlamOnLanding() {
        this.slamArmed = false;
        // Keep the slime visibly puffed through the landing even if the slam misses.
        this.puffTicksRemaining = PUFF_HOLD_AFTER_LANDING.getTicksAsInt();

        LivingEntity target = this.getTarget();
        if (target == null || !target.isAlive() || !this.isWithinMeleeAttackRange(target)
                || !this.getSensing().hasLineOfSight(target)) {
            return;
        }
        this.doHurtTarget(target);
        this.playSound(SoundEvents.SLIME_ATTACK, SLAM_SOUND_VOLUME, this.randomizedPitch(SLAM_SOUND_PITCH));
    }

    private void clearPuff() {
        this.slamArmed = false;
        this.puffTicksRemaining = 0;
        this.eatingPuffTicksRemaining = 0;
        if (this.getPuffState() != PuffState.RESTING) {
            this.setPuffState(PuffState.RESTING);
        }
    }

    private float randomizedPitch(float basePitch) {
        float variation = (RandomUtil.RANDOM.nextFloat() - RandomUtil.RANDOM.nextFloat()) * SOUND_PITCH_VARIATION;
        return (1.0F + variation) * basePitch;
    }

    /**
     * Finishes a blink on the server from the slime's current position.
     */
    private void applyBlinkEffects() {
        // The client needs the blink event before the tracker sends the destination so it can hold at the departure.
        this.level().broadcastEntityEvent(this, BLINK_EVENT_ID);
        this.resetFallDistance();
        // Bypass the normal movement update interval on the next tracker pass. A section change gets a pass even if
        // the destination chunk is outside entity ticking range.
        this.hasImpulse = true;
    }

    /**
     * Starts the departure on the client unless a hold is already running, which only restarts its timeout.
     */
    private void beginBlinkDeparture() {
        this.blinkHoldTimeoutTicksRemaining = BLINK_DESTINATION_TIMEOUT.getTicksAsInt();
        if (this.blinkHolding) {
            return;
        }
        this.blinkHolding = true;
        this.blinkDepartureTicksRemaining = BLINK_DEPARTURE_DURATION.getTicksAsInt();
        this.blinkArrivalTicksRemaining = 0;
        this.blinkDestination = null;
        this.hopLandAnimationState.stop();
        this.blinkArriveAnimationState.stop();
        this.blinkDepartAnimationState.start(this.tickCount);
        // Anchor the burst at the slime's feet so the portal particles descend through its body.
        this.burstBlinkParticles(this.getX(), this.getY(), this.getZ());
        this.playBlinkSound(this.getX(), this.getY(), this.getZ());
    }

    /**
     * Advances the hold and arrives once the departure has played and a destination is saved or the wait has timed
     * out.
     */
    private void tickBlinkHold() {
        if (!this.blinkHolding) {
            return;
        }
        if (this.blinkDepartureTicksRemaining > 0) {
            this.blinkDepartureTicksRemaining--;
        }
        this.blinkHoldTimeoutTicksRemaining--;
        if (this.blinkDepartureTicksRemaining > 0
                || (this.blinkDestination == null && this.blinkHoldTimeoutTicksRemaining > 0)) {
            return;
        }

        if (this.blinkDestination != null) {
            // Reset both the previous position and active interpolation so the next frame starts at the destination.
            this.moveTo(this.blinkDestination.x, this.blinkDestination.y, this.blinkDestination.z,
                    this.blinkDestinationYRot, this.blinkDestinationXRot);
            this.lerpSteps = 0;
            this.blinkDestination = null;
        }
        this.blinkHolding = false;
        this.blinkArrivalTicksRemaining = BLINK_ARRIVAL_DURATION.getTicksAsInt();
        this.blinkDepartAnimationState.stop();
        this.blinkArriveAnimationState.start(this.tickCount);
        // Anchor the burst to the landing surface because a hop can blink while airborne.
        this.burstBlinkParticles(this.getX(), this.findFloorBelow(), this.getZ());
    }

    /**
     * Returns the Y coordinate of the first block collision or fluid surface along a short downward ray from just
     * above the slime's feet, or the feet's Y coordinate if the ray misses.
     */
    private double findFloorBelow() {
        // Start above foot level so the ray can hit the surface the slime is already standing on.
        Vec3 from = this.position().add(0.0D, 0.1D, 0.0D);
        Vec3 to = this.position().add(0.0D, -2.0D, 0.0D);
        BlockHitResult floor = this.level().clip(new ClipContext(from, to, ClipContext.Block.COLLIDER,
                ClipContext.Fluid.ANY, this));
        return floor.getType() == HitResult.Type.MISS ? this.getY() : floor.getLocation().y;
    }

    private void playBlinkSound(double x, double y, double z) {
        if (this.isSilent()) {
            return;
        }
        this.level().playLocalSound(x, y, z, SoundEvents.ENDERMAN_TELEPORT, this.getSoundSource(),
                BLINK_SOUND_VOLUME, this.randomizedPitch(BLINK_SOUND_BASE_PITCH), false);
    }

    private void burstBlinkParticles(double x, double y, double z) {
        for (int i = 0; i < BLINK_PARTICLE_COUNT; i++) {
            this.level().addParticle(ParticleTypes.PORTAL,
                    x + RandomUtil.RANDOM.nextGaussian() * BLINK_PARTICLE_SPREAD,
                    y + RandomUtil.RANDOM.nextGaussian() * BLINK_PARTICLE_SPREAD,
                    z + RandomUtil.RANDOM.nextGaussian() * BLINK_PARTICLE_SPREAD,
                    RandomUtil.RANDOM.nextGaussian() * BLINK_PARTICLE_SPEED,
                    RandomUtil.RANDOM.nextGaussian() * BLINK_PARTICLE_SPEED,
                    RandomUtil.RANDOM.nextGaussian() * BLINK_PARTICLE_SPEED);
        }
    }

    private void spawnLandingParticles() {
        boolean puffed = this.isPuffed();
        int particleCount = puffed ? SLAM_LANDING_PARTICLE_COUNT : LANDING_PARTICLE_COUNT;
        double ringRadius = puffed ? SLAM_LANDING_PARTICLE_RING_RADIUS : LANDING_PARTICLE_RING_RADIUS;
        for (int i = 0; i < particleCount; i++) {
            double angle = RandomUtil.RANDOM.nextDouble() * (Math.PI * 2.0D);
            double radius = ringRadius * (LANDING_PARTICLE_MIN_RADIUS_FRACTION
                    + RandomUtil.RANDOM.nextDouble() * (1.0D - LANDING_PARTICLE_MIN_RADIUS_FRACTION));
            this.level().addParticle(ParticleTypeRegistry.ALCHEMICAL_SLIME_SQUISH.get(),
                    this.getX() + Math.sin(angle) * radius, this.getY(), this.getZ() + Math.cos(angle) * radius,
                    0.0D, 0.0D, 0.0D);
        }
    }

}
