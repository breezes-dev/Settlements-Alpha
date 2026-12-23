package dev.breezes.settlements.infrastructure.minecraft.entities.golems;

import dev.breezes.settlements.domain.animal.PetSquish;
import dev.breezes.settlements.domain.animal.golem.TuffieBodyState;
import dev.breezes.settlements.domain.animal.golem.TuffieHeat;
import dev.breezes.settlements.domain.tags.SettlementsDamageTypeTags;
import dev.breezes.settlements.domain.time.ClockTicks;
import dev.breezes.settlements.infrastructure.minecraft.entities.pet.PetCombatTargeting;
import dev.breezes.settlements.infrastructure.minecraft.entities.pet.PetOwnerLookup;
import dev.breezes.settlements.infrastructure.minecraft.entities.pet.PetReaction;
import dev.breezes.settlements.infrastructure.minecraft.entities.pet.PetVillageBoundStrollGoal;
import dev.breezes.settlements.infrastructure.minecraft.entities.pet.Pettable;
import dev.breezes.settlements.infrastructure.minecraft.entities.pet.VillagerPet;
import dev.breezes.settlements.infrastructure.minecraft.entities.pet.VillagerPetBonds;
import dev.breezes.settlements.infrastructure.minecraft.entities.villager.BaseVillager;
import dev.breezes.settlements.shared.util.RandomUtil;
import lombok.AccessLevel;
import lombok.Setter;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.AgeableMob;
import net.minecraft.world.entity.AnimationState;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityDimensions;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.TamableAnimal;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.FollowOwnerGoal;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Explosion;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.damagesource.DamageContainer;
import net.neoforged.neoforge.fluids.FluidType;

import javax.annotation.Nonnull;
import javax.annotation.Nullable;

/**
 * A mason's small, slow, heavy pet golem carved from tuff.
 */
public class Tuffie extends TamableAnimal implements Pettable, VillagerPet {

    private static final EntityDataAccessor<Byte> DATA_BODY_STATE = SynchedEntityData.defineId(Tuffie.class,
            EntityDataSerializers.BYTE);
    // The game time the tuffie stays hot until. It isn't saved, so a loaded tuffie is cold
    private static final EntityDataAccessor<Long> DATA_HOT_UNTIL = SynchedEntityData.defineId(Tuffie.class,
            EntityDataSerializers.LONG);
    private static final String BODY_STATE_TAG = "BodyState";
    private static final String DISPLAY_HOT_TAG = "hot";

    /**
     * The client event for the headbutt clip. Its ID must stay distinct from inherited entity events.
     */
    static final byte HEADBUTT_EVENT_ID = 67;

    // The limb swing below which the tuffie counts as standing, so the walk's smoothed decay doesn't delay the idle
    private static final float STANDING_LIMB_SWING_SPEED = 0.02F;

    // The minimum stays longer than the idle_look clip, so one look finishes before the next starts
    private static final ClockTicks IDLE_LOOK_MIN_INTERVAL = ClockTicks.seconds(6);
    private static final ClockTicks IDLE_LOOK_MAX_INTERVAL = ClockTicks.seconds(16);

    // Timed to the lurches of burrow_dig and the heaves and landing of burrow_emerge, which share one beat
    private static final ClockTicks BURROW_BEAT = ClockTicks.seconds(0.25);
    private static final ClockTicks DIG_FIRST_LURCH = ClockTicks.seconds(0.42);
    private static final ClockTicks EMERGE_FIRST_HEAVE = ClockTicks.seconds(0.30);
    private static final ClockTicks EMERGE_LANDING = ClockTicks.seconds(1.12);
    // Timed to the head's landing in topple_fall and the feet's landing in topple_getup
    private static final ClockTicks TOPPLE_HEAD_LANDING = ClockTicks.seconds(0.48);
    private static final ClockTicks GETUP_FEET_LANDING = ClockTicks.seconds(1.32);
    // Timed to the shiver in the awaken clip
    private static final ClockTicks AWAKEN_SHIVER_START = ClockTicks.seconds(0.6);
    private static final ClockTicks AWAKEN_SHIVER_END = ClockTicks.seconds(1.2);
    // About the body's half width, so the debris rings its base
    private static final double BURROW_PARTICLE_SPREAD = 0.35D;

    public final AnimationState idleAnimationState = new AnimationState();
    public final AnimationState idleLookAnimationState = new AnimationState();
    public final AnimationState burrowDigAnimationState = new AnimationState();
    public final AnimationState burrowEmergeAnimationState = new AnimationState();
    public final AnimationState foldToBlockAnimationState = new AnimationState();
    public final AnimationState blockFormAnimationState = new AnimationState();
    public final AnimationState unfoldFromBlockAnimationState = new AnimationState();
    public final AnimationState attackHeadbuttAnimationState = new AnimationState();
    public final AnimationState toppleFallAnimationState = new AnimationState();
    public final AnimationState toppleStruggleAnimationState = new AnimationState();
    public final AnimationState toppleGetupAnimationState = new AnimationState();
    public final AnimationState awakenAnimationState = new AnimationState();

    private final PetReaction petReaction = PetReaction.builder()
            .cooldown(ClockTicks.seconds(1))
            .sound(SoundEvents.TUFF_BRICKS_PLACE)
            .build();

    private int ticksUntilNextIdleLook = randomTicksBetween(IDLE_LOOK_MIN_INTERVAL, IDLE_LOOK_MAX_INTERVAL);

    /**
     * Ticks since the body state last changed, on either side.
     */
    private int ticksInBodyState;

    /**
     * Whether a goal holds the fold on the server.
     */
    @Setter(AccessLevel.PACKAGE)
    private boolean foldHeld;

    /**
     * The exact game time the tuffie stays hot until, kept on the server. The synced copy follows it in steps.
     */
    private long hotUntil;

    /**
     * Whether a heat source tried to hurt the tuffie this tick, on the server.
     */
    private boolean touchedHeatSourceThisTick;

    /**
     * The client's running clip for the current body state, or null when the state plays none.
     */
    @Nullable
    private AnimationState bodyStateAnimationState;

    /**
     * Client ticks left in the running headbutt clip, or zero while none plays.
     */
    private int headbuttTicksRemaining;

    public Tuffie(@Nonnull EntityType<? extends Tuffie> entityType, @Nonnull Level level) {
        super(entityType, level);
    }

    public static AttributeSupplier.Builder createAttributes() {
        return Mob.createMobAttributes()
                .add(Attributes.MAX_HEALTH, 20.0D)
                .add(Attributes.ARMOR, 20.0D)
                .add(Attributes.ARMOR_TOUGHNESS, 8.0D)
                .add(Attributes.KNOCKBACK_RESISTANCE, 0.9D)
                .add(Attributes.STEP_HEIGHT, 1.0D)
                .add(Attributes.MOVEMENT_SPEED, 0.13D)
                .add(Attributes.ATTACK_DAMAGE, 5.0D)
                .add(Attributes.ATTACK_KNOCKBACK, 1.5D);
    }

    @Override
    protected void defineSynchedData(@Nonnull SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(DATA_BODY_STATE, TuffieBodyState.ACTIVE.toNetworkByte());
        builder.define(DATA_HOT_UNTIL, 0L);
    }

    @Override
    protected void registerGoals() {
        // Outranks every goal that moves it, so a toppled tuffie does nothing but lie there and get back up
        this.goalSelector.addGoal(0, new TuffieHoldWhileDownGoal(this));
        // Without a float goal the tuffie sinks and walks along the bottom
        this.goalSelector.addGoal(1, new TuffieHeadbuttGoal(this, 1.5D));
        this.goalSelector.addGoal(2, new TuffieBurrowGoal(this));
        this.goalSelector.addGoal(3, new FollowOwnerGoal(this, 1.0D, 10.0F, 3.0F));
        // Work must wake a resting tuffie, but a stroll must never interrupt its fold
        this.goalSelector.addGoal(4, new TuffieFoldGoal(this));
        this.goalSelector.addGoal(5, new PetVillageBoundStrollGoal(this, 1.0D));

        PetCombatTargeting.registerTargetGoals(this);
    }

    /**
     * Returns whether the target passes the inherited attack rules and is neither a villager ally nor a creeper.
     */
    @Override
    public boolean canAttack(@Nonnull LivingEntity target) {
        if (PetCombatTargeting.isRefusedTarget(target)) {
            return false;
        }

        return super.canAttack(target);
    }

    /**
     * Starts the headbutt or petting animation for the corresponding client event and delegates other events to
     * vanilla.
     */
    @Override
    public void handleEntityEvent(byte id) {
        if (id == HEADBUTT_EVENT_ID) {
            this.attackHeadbuttAnimationState.start(this.tickCount);
            this.headbuttTicksRemaining = TuffieHeadbuttGoal.HEADBUTT_DURATION.getTicksAsInt();
            return;
        }
        if (this.petReaction.onEntityEvent(id, this.tickCount)) {
            return;
        }
        super.handleEntityEvent(id);
    }

    /**
     * Returns whether the headbutt clip is playing on the client.
     */
    public boolean isHeadbuttPlaying() {
        return this.headbuttTicksRemaining > 0;
    }

    /**
     * Plays the stone hit sound when a headbutt lands.
     */
    @Override
    protected void playAttackSound() {
        this.playSound(SoundEvents.TUFF_BRICKS_BREAK, 1.0F, 0.8F);
    }

    public TuffieBodyState getBodyState() {
        return TuffieBodyState.fromNetworkByte(this.entityData.get(DATA_BODY_STATE));
    }

    /**
     * Returns whether the tuffie is hot. Heat doesn't depend on the body state.
     */
    public boolean isHot() {
        return TuffieHeat.isHot(this.entityData.get(DATA_HOT_UNTIL), this.level().getGameTime());
    }

    /**
     * Returns the heat the tuffie has left, from 0 when cold to 1 at full heat.
     */
    public float getHeatLeft(float partialTick) {
        double gameTimeWithPartialTick = this.level().getGameTime() + (double) partialTick;
        return TuffieHeat.heatLeft(this.entityData.get(DATA_HOT_UNTIL), gameTimeWithPartialTick);
    }

    /**
     * Returns whether the tuffie is hurt badly enough to show its cracks: 30% of its max health or less.
     */
    public boolean isCracked() {
        return this.getHealth() <= this.getMaxHealth() * 0.3F;
    }

    /**
     * Changes the body state on the server. Setting the current state does nothing.
     */
    void setBodyState(@Nonnull TuffieBodyState bodyState) {
        this.entityData.set(DATA_BODY_STATE, bodyState.toNetworkByte());
    }

    /**
     * Positions a newborn tuffie and starts its awakening. Use only on the server before adding it to the level.
     *
     * @param feet the world position of the tuffie's feet
     * @param yaw  the initial facing of both body and head, in degrees
     */
    public void startAwakeningAt(@Nonnull Vec3 feet, float yaw) {
        this.moveTo(feet.x, feet.y, feet.z, yaw, 0.0F);
        this.setYBodyRot(yaw);
        this.setYHeadRot(yaw);
        this.setBodyState(TuffieBodyState.AWAKENING);
    }

    /**
     * Resets the timer and refreshes the hitbox when the body state changes. On the client, it also
     * switches to the new state's clip.
     */
    @Override
    public void onSyncedDataUpdated(@Nonnull EntityDataAccessor<?> key) {
        super.onSyncedDataUpdated(key);
        if (!DATA_BODY_STATE.equals(key)) {
            return;
        }

        this.ticksInBodyState = 0;
        this.refreshDimensions();
        if (!this.level().isClientSide()) {
            return;
        }

        if (this.getBodyState().isDown()) {
            // The clips pose the same bones as the headbutt, which a topple cuts short
            this.attackHeadbuttAnimationState.stop();
            this.headbuttTicksRemaining = 0;
        }
        if (this.getBodyState().holdsFacing()) {
            // The square yaw can arrive just before the fold, so use it now to avoid turning from the last walking yaw
            this.setYRot(this.lerpTargetYRot());
        }
        this.playBodyStateAnimation();
    }

    /**
     * Saves the owner's UUID, if present, and the settled body state. A folded tuffie stays folded, and all other
     * states load upright.
     */
    @Override
    public void addAdditionalSaveData(@Nonnull CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        tag.putString(BODY_STATE_TAG, this.getBodyState().toSaveName());
    }

    @Override
    public void readAdditionalSaveData(@Nonnull CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        this.setBodyState(TuffieBodyState.fromSaveName(tag.getString(BODY_STATE_TAG)));
    }

    /**
     * The inherited dimensions, or a cube of the same width while folded.
     */
    @Override
    protected EntityDimensions getDefaultDimensions(@Nonnull Pose pose) {
        // Construction events can request dimensions before the tuffie's own fields are ready, so use synced data
        EntityDimensions standingDimensions = super.getDefaultDimensions(pose);
        if (!this.getBodyState().hasCubeHitbox()) {
            return standingDimensions;
        }

        return EntityDimensions.scalable(standingDimensions.width(), standingDimensions.width());
    }

    /**
     * Returns whether the tuffie is immune to this damage. An invulnerable body state adds protection against all
     * damage except damage that bypasses invulnerability.
     */
    @Override
    public boolean isInvulnerableTo(@Nonnull DamageSource source) {
        if (this.getBodyState().isInvulnerable() && !source.is(DamageTypeTags.BYPASSES_INVULNERABILITY)) {
            return true;
        }

        return super.isInvulnerableTo(source);
    }

    /**
     * Returns whether to ignore the explosion, including its knockback. An invulnerable body state ignores every
     * explosion.
     */
    @Override
    public boolean ignoreExplosion(@Nonnull Explosion explosion) {
        return this.getBodyState().isInvulnerable() || super.ignoreExplosion(explosion);
    }

    /**
     * Marks the tick as one in a heat source when the damage is of a type that marks one, before the tuffie's fire
     * immunity refuses it.
     */
    @Override
    public boolean hurt(@Nonnull DamageSource source, float amount) {
        if (!this.level().isClientSide() && source.is(SettlementsDamageTypeTags.HEATS_TUFFIE)) {
            this.touchedHeatSourceThisTick = true;
        }

        return super.hurt(source, amount);
    }

    /**
     * Sets the target of a hit that lands on fire while the tuffie is hot.
     */
    @Override
    public boolean doHurtTarget(@Nonnull Entity target) {
        boolean hurt = super.doHurtTarget(target);
        if (hurt && this.isHot()) {
            // Fire Aspect I's duration
            target.igniteForSeconds(4.0F);
        }

        return hurt;
    }

    /**
     * Topples a standing tuffie that a hit took enough health from. A hit that kills it doesn't topple it.
     */
    @Override
    public void onDamageTaken(@Nonnull DamageContainer damageContainer) {
        super.onDamageTaken(damageContainer);
        if (this.level().isClientSide() || this.isDeadOrDying()) {
            return;
        }

        this.setBodyState(this.getBodyState().afterDamageTaken(damageContainer.getNewDamage(), this.getRandom().nextFloat()));
    }

    /**
     * Does nothing while the tuffie is down. The hit that toppled it lands before its knockback, so the flip
     * replaces that knockback.
     */
    @Override
    public void knockback(double strength, double x, double z) {
        if (this.getBodyState().isDown()) {
            return;
        }

        super.knockback(strength, x, z);
    }

    /**
     * Returns whether the tuffie is visible and otherwise pickable. Underground it cannot be targeted with the
     * crosshair or hit by a projectile.
     */
    @Override
    public boolean isPickable() {
        return this.getBodyState().isVisible() && super.isPickable();
    }

    /**
     * Returns whether other entities may push the tuffie, which they can't while it's underground. A push doesn't
     * move a tuffie that its body state holds in place.
     */
    @Override
    public boolean isPushable() {
        return this.getBodyState().isVisible() && super.isPushable();
    }

    /**
     * Does nothing while the tuffie is underground, so nothing unseen shoves others aside.
     */
    @Override
    protected void pushEntities() {
        if (this.getBodyState().isVisible()) {
            super.pushEntities();
        }
    }

    /**
     * Returns whether this fluid may push the tuffie. Currents cannot carry it while its body state holds it in place.
     */
    @Override
    public boolean isPushedByFluid(@Nonnull FluidType type) {
        return this.getBodyState().allowsMovement() && super.isPushedByFluid(type);
    }

    /**
     * Drops the horizontal movement while the body state holds the tuffie in place. Gravity still applies.
     */
    @Override
    public void travel(@Nonnull Vec3 travelVector) {
        if (this.getBodyState().allowsMovement()) {
            super.travel(travelVector);
            return;
        }

        this.setDeltaMovement(this.getDeltaMovement().multiply(0.0D, 1.0D, 0.0D));
        super.travel(travelVector.multiply(0.0D, 1.0D, 0.0D));
    }

    /**
     * Takes a position update at once while the tuffie isn't visible, and interpolates it otherwise.
     */
    @Override
    public void lerpTo(double x, double y, double z, float yRot, float xRot, int steps) {
        if (this.getBodyState().isVisible()) {
            super.lerpTo(x, y, z, yRot, xRot, steps);
            return;
        }

        // An interpolated jump made while hidden would still be sliding into place once the tuffie is visible again
        this.moveTo(x, y, z, yRot, xRot);
        this.lerpSteps = 0;
    }

    /**
     * Zero, because the tuffie's face is on its body, so the body must turn wherever it looks.
     */
    @Override
    public int getMaxHeadYRot() {
        return 0;
    }

    /**
     * The unchanged air supply, so the tuffie never drowns.
     */
    @Override
    protected int decreaseAirSupply(int air) {
        return air;
    }

    @Nullable
    @Override
    public BaseVillager getOwner() {
        return PetOwnerLookup.findLoadedVillagerOwner(this);
    }

    /**
     * Returns whether following may trigger a teleport. Always false so the tuffie follows on foot and catches up
     * by burrowing.
     */
    @Override
    public boolean shouldTryTeleportToOwner() {
        return false;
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
     * Returns whether the tuffie is untamed and therefore eligible for distance-based despawning.
     */
    @Override
    public boolean removeWhenFarAway(double distanceToClosestPlayer) {
        return !this.isTame();
    }

    @Override
    protected void playStepSound(@Nonnull BlockPos pos, @Nonnull BlockState state) {
        this.playSound(SoundEvents.TUFF_BRICKS_STEP, 0.5F, 1.0F);
    }

    @Nullable
    @Override
    protected SoundEvent getHurtSound(@Nonnull DamageSource damageSource) {
        return SoundEvents.TUFF_BRICKS_HIT;
    }

    @Nullable
    @Override
    protected SoundEvent getDeathSound() {
        return SoundEvents.TUFF_BRICKS_BREAK;
    }

    @Override
    public void bindToVillagerOwner(@Nonnull BaseVillager owner) {
        VillagerPetBonds.bindToVillagerOwner(this, owner);
    }

    /**
     * Clears the owner UUID and the tame flag, so the tuffie can despawn like an ownerless one.
     */
    @Override
    public void forgetVillagerOwner() {
        this.setOwnerUUID(null);
        this.setTame(false, false);
    }

    /**
     * Holds only whether the tuffie is hot, so it is displayed standing whatever its body state.
     */
    @Override
    public CompoundTag snapshotDisplayTag() {
        CompoundTag displayTag = new CompoundTag();
        displayTag.putBoolean(DISPLAY_HOT_TAG, this.isHot());
        return displayTag;
    }

    /**
     * An empty tag, which displays a cold tuffie, since a save holds no heat.
     */
    @Override
    public CompoundTag snapshotDisplayTagAfterReload() {
        return new CompoundTag();
    }

    @Override
    public void loadDisplayTag(@Nonnull CompoundTag displayTag) {
        // So far ahead that the heat never fades
        this.entityData.set(DATA_HOT_UNTIL, displayTag.getBoolean(DISPLAY_HOT_TAG) ? Long.MAX_VALUE : 0L);
    }

    /**
     * Forgets the saved owner on the server if the tuffie has no recorded bond, and saves its state with the bond if it
     * has one.
     */
    @Override
    public void onAddedToLevel() {
        super.onAddedToLevel();
        VillagerPetBonds.forgetOwnerIfUnbonded(this);
        VillagerPetBonds.saveStateIfBonded(this);
    }

    @Override
    public void onRemovedFromLevel() {
        super.onRemovedFromLevel();
        VillagerPetBonds.saveStateIfBonded(this);
    }

    /**
     * Releases the server-side ownership bond on death.
     */
    @Override
    public void die(@Nonnull DamageSource damageSource) {
        super.die(damageSource);

        // Check the dead flag after the superclass call because the death event can be canceled
        if (this.dead && !this.level().isClientSide()) {
            VillagerPetBonds.releaseBondOf(this);
        }
    }

    /**
     * Releases the server-side ownership bond when the removal reason destroys the tuffie. Chunk unloads and dimension
     * changes preserve the bond.
     */
    @Override
    public void remove(@Nonnull RemovalReason reason) {
        if (reason.shouldDestroy()) {
            VillagerPetBonds.releaseBondOf(this);
        }

        super.remove(reason);
    }

    /**
     * Triggers the petting reaction while the tuffie is visible and not down. Petting a folded tuffie doesn't wake it.
     * Petting a struggling tuffie helps it up instead, with no reaction.
     *
     * @return true if the reaction played or the tuffie was helped up, or false on the client, during the cooldown,
     * while the tuffie isn't visible, or while it is down but not struggling
     */
    @Override
    public boolean pet(@Nonnull LivingEntity actor) {
        TuffieBodyState bodyState = this.getBodyState();
        if (!bodyState.isDown()) {
            return bodyState.isVisible() && this.petReaction.trigger(this);
        }

        TuffieBodyState helpedState = bodyState.afterHelped();
        if (this.level().isClientSide() || helpedState == bodyState) {
            return false;
        }

        this.setBodyState(helpedState);
        return true;
    }

    @Override
    public SoundEvent getPettingSound() {
        return this.petReaction.getSound();
    }

    @Override
    public SoundEvent getAnnoyedSound() {
        return SoundEvents.GRINDSTONE_USE;
    }

    /**
     * The client-side petting scale for this frame, or {@link PetSquish#IDENTITY} outside the reaction window.
     *
     * @param partialTick the fraction from the previous client tick to the current one, from zero to one
     */
    public PetSquish.Factors getPetSquishFactors(float partialTick) {
        return this.petReaction.squishFactors(this.tickCount, partialTick);
    }

    /**
     * Consumes an empty main-hand interaction as a petting attempt, even during the reaction cooldown or while the
     * tuffie is down.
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
     * Holds the tuffie's facing on both sides during folding and rest. The server advances timed states even
     * without AI and releases an unheld fold only when AI is enabled.
     */
    @Override
    public void tick() {
        // Count before the goals tick, so a state set by a goal and one set below both last their full time
        this.ticksInBodyState++;
        super.tick();

        if (this.getBodyState().holdsFacing()) {
            // Both sides turn the body and head by themselves during the tick, so put them back on the yaw after it
            this.setYBodyRot(this.getYRot());
            this.setYHeadRot(this.getYRot());
        }

        if (this.level().isClientSide()) {
            this.tickClientAnimations();
            this.tickClientBurrowEffects();
            this.tickClientToppleEffects();
            this.tickClientAwakeningEffects();
            this.tickClientHeatEffects();
            return;
        }

        this.tickHeat();

        TuffieBodyState nextBodyState = this.getBodyState().afterTicksInState(this.ticksInBodyState);
        // With AI disabled no goal can reclaim a saved fold, so an unclaimed fold must survive
        if (!this.foldHeld && !this.isNoAi()) {
            nextBodyState = nextBodyState.afterFoldReleased();
        }
        this.setBodyState(nextBodyState);
    }

    /**
     * Ends the headbutt clip when its time runs out and manages the standing idle and glance animations.
     */
    private void tickClientAnimations() {
        if (this.headbuttTicksRemaining > 0 && --this.headbuttTicksRemaining == 0) {
            this.attackHeadbuttAnimationState.stop();
        }

        // Both idle clips would add their poses to the same bones as the walk, body animations, and headbutt
        if (!this.getBodyState().allowsMovement() || this.isHeadbuttPlaying()
                || this.walkAnimation.speed() > STANDING_LIMB_SWING_SPEED) {
            this.idleAnimationState.stop();
            this.idleLookAnimationState.stop();
            return;
        }

        this.idleAnimationState.startIfStopped(this.tickCount);
        if (--this.ticksUntilNextIdleLook <= 0) {
            this.idleLookAnimationState.start(this.tickCount);
            this.ticksUntilNextIdleLook = randomTicksBetween(IDLE_LOOK_MIN_INTERVAL, IDLE_LOOK_MAX_INTERVAL);
        }
    }

    /**
     * Stops the previous body state's clip and starts the current one's, since body clips pose the same bones.
     */
    private void playBodyStateAnimation() {
        if (this.bodyStateAnimationState != null) {
            this.bodyStateAnimationState.stop();
        }

        this.bodyStateAnimationState = this.animationStateOf(this.getBodyState());
        if (this.bodyStateAnimationState != null) {
            this.bodyStateAnimationState.start(this.tickCount);
            if (this.getBodyState() == TuffieBodyState.HELPED_UP) {
                // Skips the get-up's warm-up rocks, so the clip starts at its flip
                this.bodyStateAnimationState.fastForward(TuffieBodyState.GETUP_FLIP_OFFSET.getTicksAsInt(), 1.0F);
            }
        }
    }

    /**
     * The animation for this body state, or null for ACTIVE and UNDERGROUND.
     */
    @Nullable
    private AnimationState animationStateOf(TuffieBodyState bodyState) {
        return switch (bodyState) {
            case ACTIVE, UNDERGROUND -> null;
            case BURROWING -> this.burrowDigAnimationState;
            case EMERGING -> this.burrowEmergeAnimationState;
            case FOLDING -> this.foldToBlockAnimationState;
            case FOLDED -> this.blockFormAnimationState;
            case UNFOLDING -> this.unfoldFromBlockAnimationState;
            case TOPPLING -> this.toppleFallAnimationState;
            case TOPPLED -> this.toppleStruggleAnimationState;
            case GETTING_UP, HELPED_UP -> this.toppleGetupAnimationState;
            case AWAKENING -> this.awakenAnimationState;
        };
    }

    /**
     * Throws up debris from the ground under the tuffie, with the ground's hit sound, on each lurch of the dig and each
     * heave of the climb. The landing throws more debris, with the ground's break sound. Both sounds play at the
     * loudness of mining the ground block.
     */
    private void tickClientBurrowEffects() {
        TuffieBodyState bodyState = this.getBodyState();
        boolean digLurch = bodyState == TuffieBodyState.BURROWING
                && isOnBurrowBeat(this.ticksInBodyState, DIG_FIRST_LURCH);
        // The climb ends in a hop out rather than a heave, so the last heave comes a full beat before the landing
        boolean emergeHeave = bodyState == TuffieBodyState.EMERGING
                && isOnBurrowBeat(this.ticksInBodyState, EMERGE_FIRST_HEAVE)
                && this.ticksInBodyState + BURROW_BEAT.getTicksAsInt() <= EMERGE_LANDING.getTicksAsInt();
        boolean emergeLanding = bodyState == TuffieBodyState.EMERGING
                && this.ticksInBodyState == EMERGE_LANDING.getTicksAsInt();
        if (!digLurch && !emergeHeave && !emergeLanding) {
            return;
        }

        BlockPos groundPosition = this.getOnPos();
        BlockState ground = this.level().getBlockState(groundPosition);
        this.throwGroundDebris(ground, emergeLanding ? 20 : 8);
        if (this.isSilent()) {
            return;
        }

        SoundType groundSound = ground.getSoundType(this.level(), groundPosition, this);
        if (emergeLanding) {
            this.level().playLocalSound(this.getX(), this.getY(), this.getZ(), groundSound.getBreakSound(),
                    this.getSoundSource(), (groundSound.getVolume() + 1.0F) / 2.0F, groundSound.getPitch() * 0.8F,
                    false);
            return;
        }
        this.level().playLocalSound(this.getX(), this.getY(), this.getZ(), groundSound.getHitSound(),
                this.getSoundSource(), (groundSound.getVolume() + 1.0F) / 8.0F, groundSound.getPitch() * 0.5F,
                false);
    }

    /**
     * Plays a heavy thud as the tuffie lands on its head and as it lands back on its feet.
     */
    private void tickClientToppleEffects() {
        TuffieBodyState bodyState = this.getBodyState();
        boolean headLanding = bodyState == TuffieBodyState.TOPPLING
                && this.ticksInBodyState == TOPPLE_HEAD_LANDING.getTicksAsInt();
        // A helped tuffie's clip started at the flip, so it is that much further along
        int ticksIntoGetup = bodyState == TuffieBodyState.HELPED_UP
                ? this.ticksInBodyState + TuffieBodyState.GETUP_FLIP_OFFSET.getTicksAsInt()
                : this.ticksInBodyState;
        boolean feetLanding = (bodyState == TuffieBodyState.GETTING_UP || bodyState == TuffieBodyState.HELPED_UP)
                && ticksIntoGetup == GETUP_FEET_LANDING.getTicksAsInt();
        if ((!headLanding && !feetLanding) || this.isSilent()) {
            return;
        }

        this.level().playLocalSound(this.getX(), this.getY(), this.getZ(), SoundEvents.TUFF_FALL,
                this.getSoundSource(), 1.5F, 0.5F, false);
    }

    /**
     * Shakes stone dust off the sides of a newborn tuffie while it shivers awake.
     */
    private void tickClientAwakeningEffects() {
        if (this.getBodyState() != TuffieBodyState.AWAKENING
                || this.ticksInBodyState < AWAKEN_SHIVER_START.getTicksAsInt()
                || this.ticksInBodyState > AWAKEN_SHIVER_END.getTicksAsInt()
                || this.ticksInBodyState % 2 != 0) {
            return;
        }

        BlockParticleOption dust = new BlockParticleOption(ParticleTypes.BLOCK, Blocks.TUFF.defaultBlockState());
        double halfWidth = this.getBbWidth() / 2.0D;
        for (int i = 0; i < 3; i++) {
            // Start dust on the sides of the hitbox to keep it from disappearing inside the model
            double outward = RandomUtil.chance(0.5D) ? halfWidth : -halfWidth;
            double along = RandomUtil.randomDouble(-halfWidth, halfWidth);
            boolean onXFace = RandomUtil.chance(0.5D);
            this.level().addParticle(dust,
                    this.getX() + (onXFace ? outward : along),
                    this.getY() + RandomUtil.randomDouble(0.0D, this.getBbHeight()),
                    this.getZ() + (onXFace ? along : outward),
                    0.0D, 0.0D, 0.0D);
        }
    }

    /**
     * Lets a few wisps of smoke rise from the top of a visible hot tuffie, more often the hotter it is.
     */
    private void tickClientHeatEffects() {
        if (!this.getBodyState().isVisible() || !this.isHot()) {
            return;
        }

        if (!RandomUtil.chance(this.getHeatLeft(0.0F) * 0.25D)) {
            return;
        }

        double spread = this.getBbWidth() / 2.0D;
        this.level().addParticle(ParticleTypes.SMOKE,
                this.getX() + RandomUtil.randomDouble(-spread, spread),
                this.getY() + this.getBbHeight(),
                this.getZ() + RandomUtil.randomDouble(-spread, spread),
                0.0D, 0.02D, 0.0D);
    }

    /**
     * Quenches the tuffie in water, or heats it by one tick in a source: lava, which never hurts a fire-immune mob, or
     * one that tried to hurt it this tick. Water wins over a source. Then syncs the heat when it has moved far enough.
     */
    private void tickHeat() {
        boolean inHeatSource = this.touchedHeatSourceThisTick || this.isInLava();
        this.touchedHeatSourceThisTick = false;
        long gameTime = this.level().getGameTime();
        boolean heated = !this.isInWater() && inHeatSource;
        if (heated) {
            this.hotUntil = TuffieHeat.hotUntilAfterTickInSource(this.hotUntil, gameTime);
        } else if (this.isInWater()) {
            this.quench(gameTime);
        }

        if (TuffieHeat.needsSync(this.entityData.get(DATA_HOT_UNTIL), this.hotUntil, heated)) {
            this.entityData.set(DATA_HOT_UNTIL, this.hotUntil);
        }
    }

    /**
     * Cools a hot tuffie at once with a hiss and a puff of steam for everyone nearby. A cold tuffie does nothing.
     */
    private void quench(long gameTime) {
        if (!TuffieHeat.isHot(this.hotUntil, gameTime)) {
            return;
        }

        this.hotUntil = gameTime;
        this.playSound(SoundEvents.GENERIC_EXTINGUISH_FIRE, 0.7F, (float) RandomUtil.randomDouble(1.4D, 1.8D));
        if (this.level() instanceof ServerLevel serverLevel) {
            serverLevel.sendParticles(ParticleTypes.CLOUD, this.getX(), this.getY() + this.getBbHeight() / 2.0D,
                    this.getZ(), 12, this.getBbWidth() / 3.0D, this.getBbHeight() / 3.0D, this.getBbWidth() / 3.0D,
                    0.02D);
        }
    }

    private static boolean isOnBurrowBeat(int ticksInBodyState, ClockTicks firstBeat) {
        int ticksSinceFirstBeat = ticksInBodyState - firstBeat.getTicksAsInt();
        return ticksSinceFirstBeat >= 0 && ticksSinceFirstBeat % BURROW_BEAT.getTicksAsInt() == 0;
    }

    /**
     * Spawns particles from the ground block around the tuffie's feet. Invisible blocks such as air emit none.
     */
    private void throwGroundDebris(BlockState ground, int particleCount) {
        if (ground.getRenderShape() == RenderShape.INVISIBLE) {
            return;
        }

        BlockParticleOption debris = new BlockParticleOption(ParticleTypes.BLOCK, ground);
        for (int i = 0; i < particleCount; i++) {
            this.level().addParticle(debris,
                    this.getX() + RandomUtil.randomDouble(-BURROW_PARTICLE_SPREAD, BURROW_PARTICLE_SPREAD),
                    this.getY(),
                    this.getZ() + RandomUtil.randomDouble(-BURROW_PARTICLE_SPREAD, BURROW_PARTICLE_SPREAD),
                    0.0D, 0.0D, 0.0D);
        }
    }

    private static int randomTicksBetween(ClockTicks minimum, ClockTicks maximum) {
        return RandomUtil.randomInt(minimum.getTicksAsInt(), maximum.getTicksAsInt(), true);
    }

}
