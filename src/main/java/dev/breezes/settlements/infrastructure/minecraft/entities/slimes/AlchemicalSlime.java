package dev.breezes.settlements.infrastructure.minecraft.entities.slimes;

import dev.breezes.settlements.bootstrap.registry.entities.EntityRegistry;
import dev.breezes.settlements.bootstrap.registry.particles.ParticleTypeRegistry;
import dev.breezes.settlements.domain.animal.PetSquish;
import dev.breezes.settlements.domain.time.ClockTicks;
import dev.breezes.settlements.infrastructure.minecraft.entities.pet.PetOwnerLookup;
import dev.breezes.settlements.infrastructure.minecraft.entities.pet.PetReaction;
import dev.breezes.settlements.infrastructure.minecraft.entities.pet.Pettable;
import dev.breezes.settlements.infrastructure.minecraft.entities.villager.BaseVillager;
import dev.breezes.settlements.infrastructure.minecraft.persistence.PetOwnershipSavedData;
import dev.breezes.settlements.shared.util.RandomUtil;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.AgeableMob;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.TamableAnimal;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.navigation.PathNavigation;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

import javax.annotation.Nonnull;
import javax.annotation.Nullable;
import java.util.List;
import java.util.UUID;

/**
 * A small pet slime that follows its villager owner, hopping or blinking toward its destination and leaving purple
 * slime bits where it lands. It teleports to its owner when it falls far behind or cannot close in, with the same
 * look as a blink. It squishes when petted and then blinks a short way off. It never splits, breeds, drops items or
 * experience, takes a leash, or counts as an {@link net.minecraft.world.entity.monster.Enemy}. Only an untamed slime,
 * one with no owner, despawns.
 * <p>
 * Its owner and tame flag are saved as vanilla saves them. Nothing about its motion is saved. Its bond to its owner is
 * kept in {@link PetOwnershipSavedData} and dropped when the slime dies or is removed for good. The slime forgets its
 * owner when the owner dies, and when it is added to a level with an owner it has no bond to.
 */
public class AlchemicalSlime extends TamableAnimal implements Pettable {

    private static final double MAX_HEALTH = 8.0D;
    // The progress the navigation's stuck check demands grows with the square of this speed, so a much higher value
    // stops paths early
    private static final double MOVEMENT_SPEED = 0.2D;
    private static final double STROLL_SPEED_MODIFIER = 1.0D;
    // About one second of idling on average between strolls
    private static final ClockTicks STROLL_INTERVAL = ClockTicks.of(20);
    private static final double FOLLOW_SPEED_MODIFIER = 1.0D;
    private static final float FOLLOW_START_DISTANCE = 10.0F;
    private static final float FOLLOW_STOP_DISTANCE = 3.0F;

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
    // Keep this ID distinct from inherited and mod entity events so they dispatch separately
    private static final byte BLINK_EVENT_ID = 66;
    // Allow for network delay before giving up on the blink position update
    private static final ClockTicks BLINK_PENDING_TIMEOUT = ClockTicks.of(20);
    // Under the shortest blink and over any hop's lerp target, so a distant position update means a blink
    private static final double BLINK_SNAP_DISTANCE_SQUARED = 1.5D * 1.5D;

    // Lets the petting squish finish before the slime blinks away
    private static final ClockTicks PET_BLINK_DELAY = ClockTicks.of(10);

    private static final int LANDING_PARTICLE_COUNT = 4;
    // The slime's 0.52-block width, so the bits ring the body instead of spawning inside it
    private static final double LANDING_PARTICLE_RING_RADIUS = 0.52D;
    private static final double LANDING_PARTICLE_MIN_RADIUS_FRACTION = 0.5D;

    private static final float STRETCH_ON_LANDING = -0.5F;
    private static final float STRETCH_ON_TAKEOFF = 1.0F;
    private static final float STRETCH_CATCH_UP_PER_TICK = 0.5F;
    private static final float STRETCH_TARGET_DECAY_PER_TICK = 0.6F;

    private final AlchemicalSlimeHopMoveControl hopMoveControl;

    private final PetReaction petReaction = PetReaction.builder()
            .cooldown(ClockTicks.seconds(1))
            .sound(SoundEvents.SLIME_SQUISH_SMALL)
            .build();

    /**
     * Whether the slime stood on the ground at the end of the previous tick. Starts true so a slime that loads or
     * spawns standing does not register as landing. A client takes it from the first movement packet instead.
     */
    private boolean wasOnGroundLastTick = true;

    /**
     * Client side only. Whether a movement packet has told the client the slime's ground state; until one does, the
     * client's ground state is a default that says nothing about the slime.
     */
    private boolean clientGroundStateReceived;

    /**
     * The current body stretch. Updated only on the client.
     */
    private float bodyStretch;
    private float previousBodyStretch;
    private float bodyStretchTarget;

    /**
     * Client ticks left to receive the blink position update. Zero when no blink is pending.
     */
    private int blinkPendingTicksRemaining;

    /**
     * Server ticks left before the slime blinks away from a pet that landed. Zero when none is waiting. Not saved.
     */
    private int petBlinkDelayTicksRemaining;

    public AlchemicalSlime(@Nonnull EntityType<? extends AlchemicalSlime> entityType, @Nonnull Level level) {
        super(entityType, level);
        this.hopMoveControl = new AlchemicalSlimeHopMoveControl(this);
        this.moveControl = this.hopMoveControl;
    }

    public static AttributeSupplier.Builder createAttributes() {
        return Mob.createMobAttributes()
                .add(Attributes.MAX_HEALTH, MAX_HEALTH)
                .add(Attributes.MOVEMENT_SPEED, MOVEMENT_SPEED);
    }

    @Override
    protected void registerGoals() {
        this.goalSelector.addGoal(0, new FloatGoal(this));
        this.goalSelector.addGoal(1, new AlchemicalSlimeFollowOwnerGoal(this, () -> false, FOLLOW_SPEED_MODIFIER,
                FOLLOW_START_DISTANCE, FOLLOW_STOP_DISTANCE));
        AlchemicalSlimeStrollGoal strollGoal = new AlchemicalSlimeStrollGoal(this, STROLL_SPEED_MODIFIER);
        strollGoal.setInterval(STROLL_INTERVAL.getTicksAsInt());
        this.goalSelector.addGoal(2, strollGoal);
    }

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
     * Lets the slime despawn far from players only while it is untamed.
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
     * Makes the villager this slime's owner, tames the slime, and records the bond. Meaningful only on the server.
     */
    public void bindToVillagerOwner(@Nonnull BaseVillager owner) {
        this.setOwnerUUID(owner.getUUID());
        this.setTame(true, false);

        if (this.level() instanceof ServerLevel serverLevel) {
            PetOwnershipSavedData.get(serverLevel).bond(this.getUUID(), owner.getUUID(), this.getType());
        }
    }

    /**
     * Clears the owner and the tame flag, so the slime behaves as one with no owner. The recorded bond is not
     * changed. Meaningful only on the server.
     */
    public void forgetOwner() {
        this.setOwnerUUID(null);
        this.setTame(false, false);
    }

    /**
     * Makes every loaded slime the ownership record lists for the villager, and whose owner is still that villager,
     * forget its owner. Listed slimes that are not loaded are skipped. The record is not changed. Meaningful only on
     * the server.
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
     * Forgets the owner when the slime enters a server level with an owner it has no recorded bond to, such as a
     * slime that was unloaded when its owner died.
     */
    @Override
    public void onAddedToLevel() {
        super.onAddedToLevel();

        if (!(this.level() instanceof ServerLevel serverLevel) || this.getOwnerUUID() == null) {
            return;
        }
        if (!PetOwnershipSavedData.get(serverLevel).isBonded(this.getUUID())) {
            this.forgetOwner();
        }
    }

    /**
     * Drops the slime's recorded bond when it really dies. A death that another mod cancels keeps the bond.
     */
    @Override
    public void die(@Nonnull DamageSource damageSource) {
        super.die(damageSource);

        // Vanilla sets dead only once the cancelable death event has passed
        if (this.dead && this.level() instanceof ServerLevel serverLevel) {
            PetOwnershipSavedData.get(serverLevel).release(this.getUUID());
        }
    }

    /**
     * Drops the slime's recorded bond when it is removed for good. A chunk unload or dimension change keeps it.
     */
    @Override
    public void remove(@Nonnull RemovalReason reason) {
        if (reason.shouldDestroy() && this.level() instanceof ServerLevel serverLevel) {
            PetOwnershipSavedData.get(serverLevel).release(this.getUUID());
        }

        super.remove(reason);
    }

    /**
     * Plays the slime's takeoff sound for nearby players unless the slime is silent. Meaningful only on the server.
     */
    public void playHopSound() {
        this.playSound(SoundEvents.SLIME_JUMP_SMALL, JUMP_SOUND_VOLUME, this.randomizedPitch(JUMP_SOUND_BASE_PITCH));
    }

    /**
     * Moves the slime to the landing, preserves its rotation, navigation path, and momentum, and resets its fall
     * distance. Bursts portal particles at both ends, and plays a teleport sound at both unless the slime is silent.
     * Clients hide the slime until its new position arrives, then show it there without sliding. Meaningful only on
     * the server.
     *
     * @param landing the position for the slime's feet
     */
    public void blinkTo(@Nonnull Vec3 landing) {
        Vec3 departure = this.position();
        this.moveTo(landing.x, landing.y, landing.z, this.getYRot(), this.getXRot());
        this.applyBlinkEffects(departure);
    }

    /**
     * Teleports as vanilla does, to a spot near the owner, and stops navigating. A teleport that moves the slime
     * has the same effects as a blink. Meaningful only on the server.
     */
    @Override
    public void tryToTeleportToOwner() {
        Vec3 departure = this.position();
        super.tryToTeleportToOwner();
        if (!this.position().equals(departure)) {
            this.applyBlinkEffects(departure);
        }
    }

    /**
     * Whether the client is waiting for the blink position update.
     */
    public boolean isBlinkPending() {
        return this.blinkPendingTicksRemaining > 0;
    }

    @Override
    public void handleEntityEvent(byte id) {
        if (id == BLINK_EVENT_ID) {
            this.blinkPendingTicksRemaining = BLINK_PENDING_TIMEOUT.getTicksAsInt();
            return;
        }
        if (this.petReaction.onEntityEvent(id, this.tickCount)) {
            return;
        }
        super.handleEntityEvent(id);
    }

    /**
     * Pets the slime when a player right-clicks it with an empty main hand. Any other interaction goes to vanilla.
     */
    @Override
    public InteractionResult mobInteract(@Nonnull Player player, @Nonnull InteractionHand hand) {
        if (hand == InteractionHand.MAIN_HAND && player.getItemInHand(hand).isEmpty()) {
            this.pet(player);
            return InteractionResult.sidedSuccess(this.level().isClientSide());
        }
        return super.mobInteract(player, hand);
    }

    /**
     * Plays the petting reaction: a squish, a squelch, hearts, and regeneration. A short delay later the slime blinks
     * away from the pet unless it is riding or has no valid arrival. Meaningful only on the server.
     *
     * @return whether the reaction played; false on the client and while the reaction is on cooldown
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
     * The petting squish for this frame, or {@link PetSquish#IDENTITY} when the slime is not being petted. Client side.
     *
     * @param partialTick the fraction from the previous client tick to the current one, from zero to one
     */
    public PetSquish.Factors getPetSquishFactors(float partialTick) {
        return this.petReaction.squishFactors(this.tickCount, partialTick);
    }

    /**
     * Snaps to a position beyond the blink snap threshold while a blink is pending. Interpolates other updates.
     */
    @Override
    public void lerpTo(double x, double y, double z, float yRot, float xRot, int steps) {
        if (!this.isBlinkPending() || this.distanceToSqr(x, y, z) <= BLINK_SNAP_DISTANCE_SQUARED) {
            super.lerpTo(x, y, z, yRot, xRot, steps);
            return;
        }
        // Set the previous position too so the next frame cannot interpolate across the blink
        this.moveTo(x, y, z, yRot, xRot);
        this.lerpSteps = 0;
        this.blinkPendingTicksRemaining = 0;
    }

    /**
     * The body stretch interpolated between the last two client ticks. Negative values flatten the body, positive
     * values make it taller, and zero is the resting shape.
     *
     * @param partialTick the fraction from the previous tick's stretch to the current tick's stretch, from zero to one
     */
    public float getBodyStretch(float partialTick) {
        return Mth.lerp(partialTick, this.previousBodyStretch, this.bodyStretch);
    }

    @Override
    public void setOnGround(boolean onGround) {
        super.setOnGround(onGround);
        // A client learns the ground state only from movement packets, so the first one sets the baseline instead of
        // counting as a takeoff or landing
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
        boolean tookOff = groundStateKnown && !this.onGround() && this.wasOnGroundLastTick;
        this.wasOnGroundLastTick = this.onGround();
        if (this.blinkPendingTicksRemaining > 0) {
            this.blinkPendingTicksRemaining--;
        }

        if (!this.level().isClientSide()) {
            if (this.petBlinkDelayTicksRemaining > 0) {
                this.petBlinkDelayTicksRemaining--;
                if (this.petBlinkDelayTicksRemaining == 0) {
                    this.hopMoveControl.tryBlinkAwayFromPetting();
                }
            }
            if (landed) {
                float squishPitch = this.randomizedPitch(SQUISH_SOUND_BASE_PITCH);
                this.playSound(SoundEvents.SLIME_SQUISH_SMALL, SQUISH_SOUND_VOLUME, squishPitch);
            }
            return;
        }

        if (landed) {
            this.spawnLandingParticles();
            this.bodyStretchTarget = STRETCH_ON_LANDING;
        } else if (tookOff) {
            this.bodyStretchTarget = STRETCH_ON_TAKEOFF;
        }
        this.previousBodyStretch = this.bodyStretch;
        this.bodyStretch += (this.bodyStretchTarget - this.bodyStretch) * STRETCH_CATCH_UP_PER_TICK;
        // Decay the stretch target so the body returns to its resting shape after each hop
        this.bodyStretchTarget *= STRETCH_TARGET_DECAY_PER_TICK;
    }

    private float randomizedPitch(float basePitch) {
        float variation = (RandomUtil.RANDOM.nextFloat() - RandomUtil.RANDOM.nextFloat()) * SOUND_PITCH_VARIATION;
        return (1.0F + variation) * basePitch;
    }

    /**
     * Shows a blink that has already moved the slime from the departure point to where it now stands.
     */
    private void applyBlinkEffects(Vec3 departure) {
        // The event goes out at once, while the move goes out on the next tick's tracker pass, which runs before
        // entities tick, so a client still hears of the blink first
        this.level().broadcastEntityEvent(this, BLINK_EVENT_ID);
        this.burstBlinkParticles(departure.x, departure.y + this.getBbHeight() * 0.5D, departure.z);
        this.playBlinkSound(departure.x, departure.y, departure.z);
        this.resetFallDistance();
        // Sends the landing on the tracker's next pass, even into a chunk that is not ticking, instead of waiting out
        // its update interval
        this.hasImpulse = true;
        this.burstBlinkParticles(this.getX(), this.getY(0.5D), this.getZ());
        this.playBlinkSound(this.getX(), this.getY(), this.getZ());
    }

    private void playBlinkSound(double x, double y, double z) {
        if (this.isSilent()) {
            return;
        }
        this.level().playSound(null, x, y, z, SoundEvents.ENDERMAN_TELEPORT, this.getSoundSource(),
                BLINK_SOUND_VOLUME, this.randomizedPitch(BLINK_SOUND_BASE_PITCH));
    }

    private void burstBlinkParticles(double x, double y, double z) {
        if (this.level() instanceof ServerLevel serverLevel) {
            serverLevel.sendParticles(ParticleTypes.PORTAL, x, y, z,
                    BLINK_PARTICLE_COUNT, BLINK_PARTICLE_SPREAD, BLINK_PARTICLE_SPREAD, BLINK_PARTICLE_SPREAD,
                    BLINK_PARTICLE_SPEED);
        }
    }

    private void spawnLandingParticles() {
        for (int i = 0; i < LANDING_PARTICLE_COUNT; i++) {
            double angle = RandomUtil.RANDOM.nextDouble() * (Math.PI * 2.0D);
            double radius = LANDING_PARTICLE_RING_RADIUS * (LANDING_PARTICLE_MIN_RADIUS_FRACTION
                    + RandomUtil.RANDOM.nextDouble() * (1.0D - LANDING_PARTICLE_MIN_RADIUS_FRACTION));
            this.level().addParticle(ParticleTypeRegistry.ALCHEMICAL_SLIME_SQUISH.get(),
                    this.getX() + Math.sin(angle) * radius, this.getY(), this.getZ() + Math.cos(angle) * radius,
                    0.0D, 0.0D, 0.0D);
        }
    }

}
