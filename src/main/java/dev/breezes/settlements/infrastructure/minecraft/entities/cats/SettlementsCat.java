package dev.breezes.settlements.infrastructure.minecraft.entities.cats;

import dev.breezes.settlements.application.ai.brain.DefaultBrain;
import dev.breezes.settlements.bootstrap.registry.entities.EntityRegistry;
import dev.breezes.settlements.domain.ai.brain.IBrain;
import dev.breezes.settlements.domain.ai.brain.ISettlementsBrainEntity;
import dev.breezes.settlements.domain.ai.navigation.INavigationManager;
import dev.breezes.settlements.domain.animal.PetSquish;
import dev.breezes.settlements.domain.exceptions.SpawnFailedException;
import dev.breezes.settlements.domain.time.ClockTicks;
import dev.breezes.settlements.domain.world.location.Location;
import dev.breezes.settlements.infrastructure.minecraft.entities.cats.goals.CatRunAwayWhenAnnoyedGoal;
import dev.breezes.settlements.infrastructure.minecraft.entities.cats.goals.CatSitWhenOrderedToGoal;
import dev.breezes.settlements.infrastructure.minecraft.entities.pet.PetFollowOwnerGoal;
import dev.breezes.settlements.infrastructure.minecraft.entities.pet.PetOwnerLookup;
import dev.breezes.settlements.infrastructure.minecraft.entities.pet.PetReaction;
import dev.breezes.settlements.infrastructure.minecraft.entities.pet.PetVillageBoundStrollGoal;
import dev.breezes.settlements.infrastructure.minecraft.entities.pet.Pettable;
import dev.breezes.settlements.infrastructure.minecraft.entities.pet.VillagerPet;
import dev.breezes.settlements.infrastructure.minecraft.entities.pet.VillagerPetBonds;
import dev.breezes.settlements.infrastructure.minecraft.entities.villager.BaseVillager;
import dev.breezes.settlements.infrastructure.minecraft.mixins.CatMixin;
import dev.breezes.settlements.infrastructure.minecraft.navigation.VanillaBasicNavigationManager;
import lombok.Getter;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.ai.goal.FollowOwnerGoal;
import net.minecraft.world.entity.ai.goal.SitWhenOrderedToGoal;
import net.minecraft.world.entity.ai.goal.WaterAvoidingRandomStrollGoal;
import net.minecraft.world.entity.animal.Cat;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.level.Level;

import javax.annotation.Nonnull;
import javax.annotation.Nullable;
import java.util.HashSet;
import java.util.Optional;
import java.util.Set;

@Getter
public class SettlementsCat extends Cat implements ISettlementsBrainEntity, Pettable, VillagerPet {

    private static final String DISPLAY_COAT_TAG = "coat";
    private static final String DISPLAY_COLLAR_TAG = "collar";
    private static final String DISPLAY_BABY_TAG = "baby";

    /**
     * How many pets in a row the cat enjoys. The next one annoys it.
     */
    private static final int MAX_PETS_IN_A_ROW = 5;

    /**
     * How long the cat must go without being petted to forget the pets so far, and to calm down once annoyed.
     */
    private static final ClockTicks CALM_DOWN_DURATION = ClockTicks.seconds(10);

    private final IBrain settlementsBrain;
    private final INavigationManager<SettlementsCat> navigationManager;

    private final Set<Class<?>> followOwnerLocks;

    @Getter
    private final PetReaction petReaction = PetReaction.builder()
            .cooldown(ClockTicks.seconds(1))
            .sound(SoundEvents.CAT_AMBIENT)
            .build();

    private int petsInARow;
    private long calmAtGameTime;

    /**
     * The entity whose pet last annoyed the cat, kept as an id so the cat never holds on to an entity that has left.
     */
    private int annoyedByEntityId;

    public SettlementsCat(EntityType<? extends Cat> entityType, Level level) {
        super(entityType, level);

        this.settlementsBrain = DefaultBrain.builder().build();
        this.navigationManager = new VanillaBasicNavigationManager<>(this);
        this.followOwnerLocks = new HashSet<>();

        if (!level.isClientSide()) {
            // Goals only run on the server
            this.initGoals();

            // Without a saved owner, the cat has no saved tame flag but must still look tame. These server defaults
            // allow a saved owner and collar to take precedence and keep the client's appearance in sync.
            this.setTame(true, true);
            this.applyCollarColor(DyeColor.WHITE);
        }
    }

    public static SettlementsCat spawn(@Nonnull Location location) {
        ServerLevel serverLevel = location.getLevel()
                .filter(level -> level instanceof ServerLevel)
                .map(level -> (ServerLevel) level)
                .orElseThrow(() -> new SpawnFailedException("Failed to spawn SettlementsCat at %s: level is not server level".formatted(location.toString())));

        SettlementsCat cat = Optional.ofNullable(EntityRegistry.SETTLEMENTS_CAT.get().create(serverLevel))
                .orElseThrow(() -> new SpawnFailedException("Failed to spawn SettlementsCat at %s".formatted(location.toString())));
        location.teleportEntityHere(cat);
        cat.finalizeSpawn(serverLevel, serverLevel.getCurrentDifficultyAt(location.toBlockPos()), MobSpawnType.REINFORCEMENT, null);
        serverLevel.addFreshEntityWithPassengers(cat);

        return cat;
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

    private void initGoals() {
        this.goalSelector.removeAllGoals(goal -> goal instanceof SitWhenOrderedToGoal
                || goal instanceof FollowOwnerGoal
                || goal instanceof WaterAvoidingRandomStrollGoal);
        this.goalSelector.addGoal(1, new CatSitWhenOrderedToGoal(this));
        this.goalSelector.addGoal(2, new CatRunAwayWhenAnnoyedGoal(this));
        // TODO: let cats roam further from their owner than vanilla does, without raising the follow start distance past
        //  vanilla's teleport distance, which turns every follow into a teleport
        this.goalSelector.addGoal(6, new PetFollowOwnerGoal(this, this::isFollowOwnerLocked, 1.0D, 10.0F, 5.0F));
        this.goalSelector.addGoal(11, new PetVillageBoundStrollGoal(this, 0.8D));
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
     * Forgets the saved owner on the server if the cat has no recorded bond, and saves its state with the bond if it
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
     * Binds the cat and puts on the lime collar of a villager's cat.
     */
    @Override
    public void bindToVillagerOwner(@Nonnull BaseVillager owner) {
        VillagerPetBonds.bindToVillagerOwner(this, owner);
        this.applyCollarColor(DyeColor.LIME);
    }

    /**
     * Clears the owner UUID and puts the white collar of an unowned cat back on. The cat stays tame.
     */
    @Override
    public void forgetVillagerOwner() {
        this.setOwnerUUID(null);
        this.applyCollarColor(DyeColor.WHITE);
    }

    /**
     * Holds the coat, the collar's color, and whether the cat is a baby.
     */
    @Override
    public CompoundTag snapshotDisplayTag() {
        CompoundTag displayTag = new CompoundTag();
        this.getVariant().unwrapKey()
                .ifPresent(coat -> displayTag.putString(DISPLAY_COAT_TAG, coat.location().toString()));
        displayTag.putString(DISPLAY_COLLAR_TAG, this.getCollarColor().getSerializedName());
        displayTag.putBoolean(DISPLAY_BABY_TAG, this.isBaby());
        return displayTag;
    }

    @Override
    public void loadDisplayTag(@Nonnull CompoundTag displayTag) {
        ResourceLocation coatId = ResourceLocation.tryParse(displayTag.getString(DISPLAY_COAT_TAG));
        if (coatId != null) {
            // The mod that added the coat may be gone
            this.registryAccess().registry(Registries.CAT_VARIANT)
                    .flatMap(coats -> coats.getHolder(coatId))
                    .ifPresent(this::setVariant);
        }
        this.applyCollarColor(DyeColor.byName(displayTag.getString(DISPLAY_COLLAR_TAG), this.getCollarColor()));
        this.setBaby(displayTag.getBoolean(DISPLAY_BABY_TAG));
    }

    /**
     * Sets the collar color via the {@link CatMixin} invoker.
     * <p>
     * Deliberately NOT named {@code setCollarColor}: that signature would override vanilla's virtual
     * {@code Cat#setCollarColor}, and the invoker re-dispatches virtually (not via {@code super}), so an
     * override would call straight back into itself — infinite recursion / {@link StackOverflowError}.
     */
    public void applyCollarColor(@Nonnull DyeColor color) {
        ((CatMixin) this).invokeSetCollarColor(color);
    }

    @Override
    public InteractionResult mobInteract(@Nonnull Player player, @Nonnull InteractionHand hand) {
        // Empty main hand right-click pets; everything else we yield to vanilla
        if (hand == InteractionHand.MAIN_HAND && player.getItemInHand(hand).isEmpty()) {
            this.pet(player);
            return InteractionResult.sidedSuccess(this.level().isClientSide());
        }

        return super.mobInteract(player, hand);
    }

    /**
     * Reacts to being petted with a short squish, a meow, and a couple of hearts.
     * After too many pets in a row, whoever they came from, the cat hisses and runs away from the actor instead.
     * Petting an annoyed cat keeps it annoyed.
     *
     * @return whether the pet landed (false while on cooldown, when the cat hissed, or when called client-side)
     */
    @Override
    public boolean pet(@Nonnull LivingEntity actor) {
        long gameTime = this.level().getGameTime();
        int petsInARowWithThisOne = gameTime < this.calmAtGameTime ? this.petsInARow + 1 : 1;
        boolean enjoyed = petsInARowWithThisOne <= MAX_PETS_IN_A_ROW;

        boolean reacted = enjoyed
                ? this.petReaction.trigger(this)
                : this.petReaction.triggerRefusal(this, this.getAnnoyedSound());
        // Count only what the cat reacted to, so clicking faster than the cooldown doesn't annoy it sooner
        if (!reacted) {
            return false;
        }

        this.petsInARow = petsInARowWithThisOne;
        this.calmAtGameTime = gameTime + CALM_DOWN_DURATION.getTicks();
        if (!enjoyed) {
            this.annoyedByEntityId = actor.getId();
        }
        return enjoyed;
    }

    @Override
    public boolean isAnnoyedByPetting() {
        return this.petsInARow > MAX_PETS_IN_A_ROW && this.level().getGameTime() < this.calmAtGameTime;
    }

    @Override
    public SoundEvent getPettingSound() {
        return this.petReaction.getSound();
    }

    @Override
    public SoundEvent getAnnoyedSound() {
        return SoundEvents.CAT_HISS;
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
        // No plan orchestration on cats, so drive the look control directly to win the per-tick race.
        this.getLookControl().setLookAt(target.toVec3());
    }
}
