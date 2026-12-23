package dev.breezes.settlements.infrastructure.minecraft.entities.wolves;

import dev.breezes.settlements.application.ai.behavior.usecases.wolf.walkdog.WolfWalkBehavior;
import dev.breezes.settlements.application.ai.behavior.usecases.wolf.walkdog.WolfWalkConfig;
import dev.breezes.settlements.application.ai.brain.DefaultBrain;
import dev.breezes.settlements.bootstrap.registry.entities.EntityRegistry;
import dev.breezes.settlements.bootstrap.registry.particles.ParticleTypeRegistry;
import dev.breezes.settlements.di.SettlementsDagger;
import dev.breezes.settlements.domain.ai.behavior.contracts.IBehavior;
import dev.breezes.settlements.domain.ai.behavior.model.BehaviorStatus;
import dev.breezes.settlements.domain.ai.brain.IBrain;
import dev.breezes.settlements.domain.ai.brain.ISettlementsBrainEntity;
import dev.breezes.settlements.domain.ai.navigation.INavigationManager;
import dev.breezes.settlements.domain.animal.PetSquish;
import dev.breezes.settlements.domain.exceptions.SpawnFailedException;
import dev.breezes.settlements.domain.time.ClockTicks;
import dev.breezes.settlements.domain.time.ITickable;
import dev.breezes.settlements.domain.time.Tickable;
import dev.breezes.settlements.domain.world.location.Location;
import dev.breezes.settlements.infrastructure.minecraft.entities.pet.PetCombatTargeting;
import dev.breezes.settlements.infrastructure.minecraft.entities.pet.PetFollowOwnerGoal;
import dev.breezes.settlements.infrastructure.minecraft.entities.pet.PetOwnerLookup;
import dev.breezes.settlements.infrastructure.minecraft.entities.pet.PetReaction;
import dev.breezes.settlements.infrastructure.minecraft.entities.pet.PetVillageBoundStrollGoal;
import dev.breezes.settlements.infrastructure.minecraft.entities.pet.Pettable;
import dev.breezes.settlements.infrastructure.minecraft.entities.pet.VillagerPet;
import dev.breezes.settlements.infrastructure.minecraft.entities.pet.VillagerPetBonds;
import dev.breezes.settlements.infrastructure.minecraft.entities.villager.BaseVillager;
import dev.breezes.settlements.infrastructure.minecraft.entities.wolves.goals.WolfSitWhenOrderedToGoal;
import dev.breezes.settlements.infrastructure.minecraft.mixins.WolfMixin;
import dev.breezes.settlements.infrastructure.minecraft.navigation.VanillaBasicNavigationManager;
import dev.breezes.settlements.shared.util.RandomUtil;
import lombok.Getter;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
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
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.FollowOwnerGoal;
import net.minecraft.world.entity.ai.goal.SitWhenOrderedToGoal;
import net.minecraft.world.entity.ai.goal.WaterAvoidingRandomStrollGoal;
import net.minecraft.world.entity.ai.goal.target.NearestAttackableTargetGoal;
import net.minecraft.world.entity.ai.goal.target.NonTameRandomTargetGoal;
import net.minecraft.world.entity.animal.Wolf;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.event.EventHooks;

import javax.annotation.Nonnull;
import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;

public class SettlementsWolf extends Wolf implements ISettlementsBrainEntity, Pettable, VillagerPet {

    private static final EntityDataAccessor<Boolean> DATA_DIRTY = SynchedEntityData.defineId(SettlementsWolf.class,
            EntityDataSerializers.BOOLEAN);
    private static final String DIRTY_NBT_KEY = "Dirty";
    private static final String DISPLAY_COAT_TAG = "coat";
    private static final String DISPLAY_COLLAR_TAG = "collar";
    private static final String DISPLAY_BABY_TAG = "baby";
    private static final String DISPLAY_MUDDY_TAG = "muddy";
    private static final ClockTicks UNTAMED_LIFETIME = ClockTicks.minutes(30);
    private static final ClockTicks DIRTY_ROLL_INTERVAL = ClockTicks.minutes(1);
    private static final double DIRTY_CHANCE = 0.05D;
    private static final int POOF_PARTICLE_COUNT = 12;
    private static final double POOF_PARTICLE_OFFSET = 0.25D;
    private static final double POOF_PARTICLE_SPEED = 0.02D;
    private static final float BLOCKS_BETWEEN_MUDDY_FOOTSTEPS = 0.45F;

    private final IBrain settlementsBrain;
    @Getter
    private final INavigationManager<SettlementsWolf> navigationManager;
    private final List<IBehavior<SettlementsWolf>> wolfBehaviors;
    private final ITickable untamedLifetime;
    private final ITickable dirtyRollTimer;

    private final Set<Class<?>> followOwnerLocks;

    // Advanced only on the client
    private float distanceSinceMuddyFootstep;
    private boolean nextMuddyFootstepOnLeft;

    private final PetReaction petReaction = PetReaction.builder()
            .cooldown(ClockTicks.seconds(1))
            .sound(SoundEvents.WOLF_AMBIENT)
            .build();

    public SettlementsWolf(EntityType<? extends Wolf> entityType, Level level) {
        super(entityType, level);

        this.settlementsBrain = DefaultBrain.builder()
                .build(); // TODO: implement
        this.navigationManager = new VanillaBasicNavigationManager<>(this);
        this.wolfBehaviors = new ArrayList<>();
        this.untamedLifetime = UNTAMED_LIFETIME.asTickable();
        this.dirtyRollTimer = Tickable.staggered(DIRTY_ROLL_INTERVAL);
        this.followOwnerLocks = new HashSet<>();

        if (!level.isClientSide()) {
            // Goals run only on the server
            this.initGoals();
        }
    }

    @Override
    protected void defineSynchedData(@Nonnull SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(DATA_DIRTY, false);
    }

    public boolean isDirty() {
        return this.entityData.get(DATA_DIRTY);
    }

    public void setDirty(boolean dirty) {
        this.entityData.set(DATA_DIRTY, dirty);
    }

    public void lockFollowOwner(@Nonnull Class<?> owner) {
        this.followOwnerLocks.add(owner);
    }

    public void unlockFollowOwner(@Nonnull Class<?> owner) {
        this.followOwnerLocks.remove(owner);
    }

    public boolean isFollowOwnerLocked() {
        return !this.followOwnerLocks.isEmpty();
    }

    public boolean isFollowOwnerLockedBy(@Nonnull Class<?> owner) {
        return this.followOwnerLocks.contains(owner);
    }

    @Override
    public void addAdditionalSaveData(@Nonnull CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        tag.putBoolean(DIRTY_NBT_KEY, this.isDirty());
    }

    @Override
    public void readAdditionalSaveData(@Nonnull CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        this.setDirty(tag.getBoolean(DIRTY_NBT_KEY));
    }

    @Override
    public void tick() {
        super.tick();

        if (this.level().isClientSide()) {
            this.tickMuddyFootsteps();
        }
    }

    @Override
    protected void customServerAiStep() {
        super.customServerAiStep();

        if (!this.isTame() && this.untamedLifetime.tickAndCheck(1)) {
            this.spawnPoof();
            this.discard();
            return;
        }

        this.rollForDirtyState();

        // Initiate behaviors lazily here than at construction time
        // Taming and loading both set the owner after construction, and building reaches the server graph
        if (this.wolfBehaviors.isEmpty() && this.getOwnerUUID() != null) {
            WolfWalkConfig wolfWalkConfig = SettlementsDagger.serverOrThrow().wolfWalkConfig();
            this.wolfBehaviors.add(new WolfWalkBehavior(wolfWalkConfig));
        }

        for (IBehavior<SettlementsWolf> behavior : this.wolfBehaviors) {
            if (behavior.getStatus() == BehaviorStatus.RUNNING) {
                behavior.tick(1, this.level(), this);
                break;
            }
            if (behavior.checkPreconditions(this.level(), this)) {
                behavior.start(this.level(), this);
                break;
            }
        }
    }

    public static SettlementsWolf spawn(@Nonnull Location location) {
        ServerLevel serverLevel = location.getLevel()
                .filter(level -> level instanceof ServerLevel)
                .map(level -> (ServerLevel) level)
                .orElseThrow(() -> new SpawnFailedException("Failed to spawn SettlementsWolf at %s: level is not server level".formatted(location.toString())));

        SettlementsWolf wolf = Optional.ofNullable(EntityRegistry.SETTLEMENTS_WOLF.get().create(serverLevel))
                .orElseThrow(() -> new SpawnFailedException("Failed to spawn SettlementsWolf at %s".formatted(location.toString())));
        location.teleportEntityHere(wolf);
        wolf.finalizeSpawn(serverLevel, serverLevel.getCurrentDifficultyAt(location.toBlockPos()), MobSpawnType.REINFORCEMENT, null);
        wolf.setHealth(wolf.getMaxHealth());
        serverLevel.addFreshEntityWithPassengers(wolf);

        return wolf;
    }

    public static AttributeSupplier.Builder createAttributes() {
        return Wolf.createAttributes()
                .add(Attributes.MAX_HEALTH, 20)
                .add(Attributes.ATTACK_DAMAGE, 8.0);
    }

    @Override
    public InteractionResult mobInteract(@Nonnull Player player, @Nonnull InteractionHand hand) {
        // Empty main hand right-click pets; everything else we yield to vanilla
        if (hand == InteractionHand.MAIN_HAND && player.getItemInHand(hand).isEmpty()) {
            this.pet(player);
            return InteractionResult.sidedSuccess(this.level().isClientSide());
        }

        // If the wolf is tame by a villager, don't let the player re-tame by deferring to vanilla
        if (this.isTame()) {
            return super.mobInteract(player, hand);
        }

        // An untamed Settlements wolf can be claimed by a player with bones, but the act converts it back
        // into an ordinary vanilla wolf: the Settlements variety remains exclusive to villagers.
        ItemStack heldItem = player.getItemInHand(hand);
        if (heldItem.is(Items.BONE) && !this.isAngry()) {
            if (!this.level().isClientSide()) {
                if (!player.getAbilities().instabuild) {
                    heldItem.shrink(1);
                }

                // Mirror vanilla wolf taming odds (1-in-3 per bone); honor the tame event so other mods can veto.
                if (this.random.nextInt(3) == 0 && !EventHooks.onAnimalTame(this, player)) {
                    this.convertToVanillaWolf(player);
                } else {
                    this.level().broadcastEntityEvent(this, (byte) 6); // smoke: taming attempt failed
                }
            }
            return InteractionResult.sidedSuccess(this.level().isClientSide());
        }

        // No other player interaction does anything to an untamed Settlements wolf.
        return InteractionResult.PASS;
    }

    /**
     * Reacts to being petted with a short squish, a bark, and a couple of hearts.
     * <p>
     * Takes the acting {@link LivingEntity} rather than a {@link Player} so a future villager behavior can
     * pet a wolf through this exact path — the player is just the first caller. Mirrors the cat's petting.
     *
     * @return whether the pet actually landed (false while on cooldown, or when called client-side)
     */
    @Override
    public boolean pet(@Nonnull LivingEntity actor) {
        return this.petReaction.trigger(this);
    }

    @Override
    public SoundEvent getPettingSound() {
        return this.petReaction.getSound();
    }

    @Override
    public SoundEvent getAnnoyedSound() {
        return SoundEvents.WOLF_GROWL;
    }

    @Override
    public void handleEntityEvent(byte id) {
        if (this.petReaction.onEntityEvent(id, this.tickCount)) {
            return;
        }
        super.handleEntityEvent(id);
    }

    /**
     * Client render hook: the per-axis squish scale for the current frame, or {@link PetSquish#IDENTITY}
     * when no petting reaction is playing.
     */
    public PetSquish.Factors getPetSquishFactors(float partialTick) {
        return this.petReaction.squishFactors(this.tickCount, partialTick);
    }

    /**
     * Swaps this Settlements wolf for a vanilla wolf tamed by the given player, keeping its custom name and coat
     * variant. We replace the entity rather than tame in place because Settlements wolves are village-only;
     * a player's pet must be a plain vanilla wolf.
     */
    private void convertToVanillaWolf(@Nonnull Player player) {
        if (!(this.level() instanceof ServerLevel serverLevel)) {
            return;
        }

        // The conversion carries the custom name but not the coat variant
        Wolf vanillaWolf = this.convertTo(EntityType.WOLF, true);
        if (vanillaWolf == null) {
            return;
        }

        vanillaWolf.setVariant(this.getVariant());
        vanillaWolf.tame(player);
        vanillaWolf.setOrderedToSit(true);
        serverLevel.broadcastEntityEvent(vanillaWolf, (byte) 7); // hearts: taming succeeded
    }

    private void spawnPoof() {
        if (!(this.level() instanceof ServerLevel serverLevel)) {
            return;
        }

        serverLevel.sendParticles(ParticleTypes.CLOUD,
                this.getX(), this.getY() + this.getBbHeight() * 0.5D, this.getZ(),
                POOF_PARTICLE_COUNT,
                POOF_PARTICLE_OFFSET, POOF_PARTICLE_OFFSET, POOF_PARTICLE_OFFSET,
                POOF_PARTICLE_SPEED);
    }

    private void rollForDirtyState() {
        if (this.isDirty() || !this.dirtyRollTimer.tickCheckAndReset(1)) {
            return;
        }

        if (RandomUtil.chance(DIRTY_CHANCE)) {
            this.setDirty(true);
        }
    }

    private void tickMuddyFootsteps() {
        if (!this.isDirty() || !this.onGround() || this.isInWater()) {
            return;
        }

        // Vanilla's step hook runs only on the server for a mob, so the client measures the walk itself
        this.distanceSinceMuddyFootstep += (float) Mth.length(this.getX() - this.xo, this.getZ() - this.zo);
        if (this.distanceSinceMuddyFootstep < BLOCKS_BETWEEN_MUDDY_FOOTSTEPS * this.getAgeScale()) {
            return;
        }

        this.distanceSinceMuddyFootstep = 0.0F;
        this.leaveMuddyFootstep();
    }

    private void leaveMuddyFootstep() {
        Vec3 heading = Vec3.directionFromRotation(0.0F, this.yBodyRot);
        float scale = this.getAgeScale();
        double sideOffset = (this.nextMuddyFootstepOnLeft ? -0.1D : 0.1D) * scale;
        this.nextMuddyFootstepOnLeft = !this.nextMuddyFootstepOnLeft;

        double x = this.getX() - heading.z * sideOffset;
        double z = this.getZ() + heading.x * sideOffset;

        // Past a ledge, the smudge would float
        BlockPos groundPosition = BlockPos.containing(x, this.getY() - 0.001D, z);
        if (this.level().getBlockState(groundPosition).getCollisionShape(this.level(), groundPosition).isEmpty()) {
            return;
        }

        this.level().addParticle(ParticleTypeRegistry.MUD_SMUDGE.get(), x, this.getY(), z, scale, 0.0D, 0.0D);
    }

    private void initGoals() {
        // Replace default standby, follow & stroll goals
        this.goalSelector.removeAllGoals((goal -> goal instanceof SitWhenOrderedToGoal
                || goal instanceof FollowOwnerGoal
                || goal instanceof WaterAvoidingRandomStrollGoal));
        this.goalSelector.addGoal(2, new WolfSitWhenOrderedToGoal(this));
        this.goalSelector.addGoal(6, new PetFollowOwnerGoal(this, this::isFollowOwnerLocked, 1.0D, 10.0F, 2.0F));
        this.goalSelector.addGoal(8, new PetVillageBoundStrollGoal(this, 1.0D));

        // Strip vanilla prey-hunting goals: wolves hunt sheep/rabbits/turtles when untamed by default,
        // but Settlements wolves coexist peacefully with passive animals in village environments.
        this.targetSelector.removeAllGoals(goal -> goal instanceof NonTameRandomTargetGoal<?>);

        // Add target to all mobs that are hostile to villagers
        this.targetSelector.addGoal(1, new NearestAttackableTargetGoal<>(this, LivingEntity.class, true,
                PetCombatTargeting::isVillagerEnemy));
    }

    /**
     * Drops the pet's recorded bond when it really dies. A death that another mod cancels keeps the bond.
     */
    @Override
    public void die(@Nonnull DamageSource damageSource) {
        super.die(damageSource);

        // Vanilla sets dead only once the cancelable death event has passed
        if (this.dead) {
            VillagerPetBonds.releaseBondOf(this);
        }
    }

    /**
     * Drops the pet's recorded bond when it is removed for good, such as when it is replaced by another entity. A
     * chunk unload or dimension change keeps it.
     */
    @Override
    public void remove(@Nonnull RemovalReason reason) {
        if (reason.shouldDestroy()) {
            VillagerPetBonds.releaseBondOf(this);
        }

        super.remove(reason);
    }

    /**
     * Forgets the saved owner on the server if the wolf has no recorded bond, and saves its state with the bond if it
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

    @Override
    @Nullable
    public BaseVillager getOwner() {
        return PetOwnerLookup.findLoadedVillagerOwner(this);
    }

    /**
     * Binds the wolf and puts on the lime collar of a villager's wolf.
     */
    @Override
    public void bindToVillagerOwner(@Nonnull BaseVillager owner) {
        VillagerPetBonds.bindToVillagerOwner(this, owner);
        this.applyCollarColor(DyeColor.LIME);
    }

    /**
     * Clears the owner UUID and the tame flag. The wolf's untamed lifetime resumes, and a player can claim it
     * with bones while it isn't angry.
     */
    @Override
    public void forgetVillagerOwner() {
        this.setOwnerUUID(null);
        this.setTame(false, false);
    }

    /**
     * Holds the coat, the collar's color, whether the wolf is a baby, and whether it is muddy.
     */
    @Override
    public CompoundTag snapshotDisplayTag() {
        CompoundTag displayTag = new CompoundTag();
        this.getVariant().unwrapKey()
                .ifPresent(coat -> displayTag.putString(DISPLAY_COAT_TAG, coat.location().toString()));
        displayTag.putString(DISPLAY_COLLAR_TAG, this.getCollarColor().getSerializedName());
        displayTag.putBoolean(DISPLAY_BABY_TAG, this.isBaby());
        displayTag.putBoolean(DISPLAY_MUDDY_TAG, this.isDirty());
        return displayTag;
    }

    @Override
    public void loadDisplayTag(@Nonnull CompoundTag displayTag) {
        ResourceLocation coatId = ResourceLocation.tryParse(displayTag.getString(DISPLAY_COAT_TAG));
        if (coatId != null) {
            // Coats come from datapacks, so the one written may be gone
            this.registryAccess().registry(Registries.WOLF_VARIANT)
                    .flatMap(coats -> coats.getHolder(coatId))
                    .ifPresent(this::setVariant);
        }
        this.applyCollarColor(DyeColor.byName(displayTag.getString(DISPLAY_COLLAR_TAG), this.getCollarColor()));
        this.setBaby(displayTag.getBoolean(DISPLAY_BABY_TAG));
        this.setDirty(displayTag.getBoolean(DISPLAY_MUDDY_TAG));
    }

    /**
     * Sets the collar color via the {@link WolfMixin} invoker.
     * <p>
     * Deliberately NOT named {@code setCollarColor}: that signature would override vanilla's virtual
     * {@code Wolf#setCollarColor}, and the invoker re-dispatches virtually (not via {@code super}), so an
     * override would call straight back into itself — infinite recursion / {@link StackOverflowError}.
     */
    public void applyCollarColor(@Nonnull DyeColor color) {
        ((WolfMixin) this).invokeSetCollarColor(color);
    }

    @Override
    public IBrain getSettlementsBrain() {
        return this.settlementsBrain;
    }

    @Override
    public Entity getMinecraftEntity() {
        return this;
    }

    @Override
    public int getNetworkingId() {
        return this.getId();
    }

    @Override
    public void lookAt(@Nonnull Location target) {
        // No plan orchestration on wolves, so drive the look control directly to win the per-tick race.
        this.getLookControl().setLookAt(target.toVec3());
    }

    @Override
    public void dropLeash(boolean sendPacket, boolean dropItem) {
        // Never drop leash item to prevent giving players free leads
        super.dropLeash(sendPacket, false);
    }

}
