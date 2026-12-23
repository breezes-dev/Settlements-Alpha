package dev.breezes.settlements.infrastructure.minecraft.persistence;

import dev.breezes.settlements.domain.animal.PetOwnershipTable;
import dev.breezes.settlements.domain.animal.PetOwnershipTable.Bond;
import dev.breezes.settlements.infrastructure.minecraft.entities.pet.PetState;
import lombok.CustomLog;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.Tag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.saveddata.SavedData;

import javax.annotation.Nonnull;
import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import java.util.stream.Stream;

/**
 * Persists which villager owns which pets, for every pet type, with the last state saved for each pet and its owner's
 * decision whether to name it, and marks itself for saving when any of them changes. A bond lasts until its pet is
 * released or its owner's pets are, whether either is loaded. A state and a decision are dropped when their pet's bond
 * is dropped or replaced.
 */
@CustomLog
public final class PetOwnershipSavedData extends SavedData {

    private static final String DATA_NAME = "settlements_pet_ownership";
    private static final String BONDS_TAG = "bonds";
    private static final String PET_UUID_TAG = "pet";
    private static final String OWNER_UUID_TAG = "owner";
    private static final String PET_TYPE_TAG = "type";
    private static final String PET_STATE_TAG = "state";
    private static final String NAMING_DECISION_TAG = "owner_wants_name";

    private final PetOwnershipTable table;
    private final Map<UUID, PetState> statesByPetId = new HashMap<>();
    private final Map<UUID, Boolean> namingDecisionsByPetId = new HashMap<>();

    public PetOwnershipSavedData() {
        this(new PetOwnershipTable());
    }

    private PetOwnershipSavedData(@Nonnull PetOwnershipTable table) {
        this.table = table;
    }

    /**
     * The server's one record, kept in the overworld's storage.
     */
    public static PetOwnershipSavedData get(@Nonnull MinecraftServer server) {
        return server.overworld().getDataStorage().computeIfAbsent(
                new SavedData.Factory<>(PetOwnershipSavedData::new, PetOwnershipSavedData::load),
                DATA_NAME
        );
    }

    /**
     * The server's one record, whichever dimension the level is, so a pet and its owner in different dimensions share
     * it.
     */
    public static PetOwnershipSavedData get(@Nonnull ServerLevel level) {
        return get(level.getServer());
    }

    public static PetOwnershipSavedData load(@Nonnull CompoundTag tag,
                                             @Nonnull HolderLookup.Provider registries) {
        List<Bond> bonds = new ArrayList<>();
        ListTag entries = tag.getList(BONDS_TAG, Tag.TAG_COMPOUND);
        Map<UUID, PetState> states = new HashMap<>();
        Map<UUID, Boolean> namingDecisions = new HashMap<>();

        for (Tag rawEntry : entries) {
            // A malformed entry is skipped, which leaves its pet without an owner on record
            if (!(rawEntry instanceof CompoundTag entry) || !entry.hasUUID(PET_UUID_TAG)
                    || !entry.hasUUID(OWNER_UUID_TAG)) {
                continue;
            }

            String petTypeId = entry.getString(PET_TYPE_TAG);
            if (petTypeId.isBlank()) {
                continue;
            }

            bonds.add(Bond.builder()
                    .petId(entry.getUUID(PET_UUID_TAG))
                    .ownerId(entry.getUUID(OWNER_UUID_TAG))
                    .petTypeId(petTypeId)
                    .build());

            Tag stateTag = entry.get(PET_STATE_TAG);
            if (stateTag != null) {
                PetState.CODEC.parse(NbtOps.INSTANCE, stateTag)
                        .ifError(error -> log.warn("Ignoring malformed saved state of pet {}: {}",
                                entry.getUUID(PET_UUID_TAG), error.message()))
                        .result()
                        .ifPresent(state -> states.put(entry.getUUID(PET_UUID_TAG), state));
            }

            if (entry.contains(NAMING_DECISION_TAG, Tag.TAG_BYTE)) {
                namingDecisions.put(entry.getUUID(PET_UUID_TAG), entry.getBoolean(NAMING_DECISION_TAG));
            }
        }

        PetOwnershipSavedData data = new PetOwnershipSavedData(new PetOwnershipTable(bonds));
        data.statesByPetId.putAll(states);
        data.namingDecisionsByPetId.putAll(namingDecisions);
        return data;
    }

    /**
     * Bonds the pet to the owner, replacing any other owner the pet had.
     */
    public void bond(@Nonnull UUID petId, @Nonnull UUID ownerId, @Nonnull EntityType<?> petType) {
        this.bond(petId, ownerId, typeIdOf(petType));
    }

    void bond(UUID petId, UUID ownerId, String petTypeId) {
        this.table.bond(petId, ownerId, petTypeId);
        // A state saved under a replaced bond may no longer describe the pet, and a new owner decides for itself
        if (this.table.isDirty()) {
            this.dropStateAndNamingDecisionOf(petId);
        }
        this.saveIfChanged();
    }

    /**
     * Drops the pet's bond, if it has one.
     */
    public void release(@Nonnull UUID petId) {
        this.table.release(petId);
        this.dropStateAndNamingDecisionOf(petId);
        this.saveIfChanged();
    }

    /**
     * Drops every bond of the owner.
     */
    public void releaseAllOf(@Nonnull UUID ownerId) {
        this.table.petIdsOf(ownerId).forEach(this::dropStateAndNamingDecisionOf);
        this.table.releaseAllOf(ownerId);
        this.saveIfChanged();
    }

    /**
     * Replaces the state saved for the pet. Does nothing for a pet without a bond.
     */
    public void saveState(@Nonnull UUID petId, @Nonnull PetState state) {
        if (!this.table.isBonded(petId)) {
            return;
        }

        if (!state.equals(this.statesByPetId.put(petId, state))) {
            this.setDirty();
        }
    }

    /**
     * The state last saved for the pet, or null if the record holds none.
     */
    @Nullable
    public PetState savedStateOf(@Nonnull UUID petId) {
        return this.statesByPetId.get(petId);
    }

    /**
     * Saves whether the pet's owner wants to name it, replacing any earlier decision. Does nothing for a pet without a
     * bond.
     */
    public void saveNamingDecision(@Nonnull UUID petId, boolean ownerWantsToName) {
        if (!this.table.isBonded(petId)) {
            return;
        }

        if (!Objects.equals(ownerWantsToName, this.namingDecisionsByPetId.put(petId, ownerWantsToName))) {
            this.setDirty();
        }
    }

    /**
     * Whether the pet's owner wants to name it, or null if the owner has not decided.
     */
    @Nullable
    public Boolean namingDecisionOf(@Nonnull UUID petId) {
        return this.namingDecisionsByPetId.get(petId);
    }

    /**
     * The ids of the owner's pets of every type, loaded or not, in the order they were bonded.
     */
    public List<UUID> petIdsOf(@Nonnull UUID ownerId) {
        return this.table.petIdsOf(ownerId);
    }

    /**
     * The ids of the owner's pets of one type, loaded or not, in the order they were bonded.
     */
    public List<UUID> petIdsOf(@Nonnull UUID ownerId, @Nonnull EntityType<?> petType) {
        return this.table.petIdsOf(ownerId, typeIdOf(petType));
    }

    /**
     * The owner's bonds of every type, loaded or not, in the order they were made, read lazily. The stream must be
     * consumed before the record changes.
     */
    public Stream<Bond> bondsOf(@Nonnull UUID ownerId) {
        return this.table.bondsOf(ownerId);
    }

    /**
     * How many pets of every type the owner has, loaded or not.
     */
    public int countOf(@Nonnull UUID ownerId) {
        return this.table.countOf(ownerId);
    }

    /**
     * How many pets of one type the owner has, loaded or not.
     */
    public int countOf(@Nonnull UUID ownerId, @Nonnull EntityType<?> petType) {
        return this.table.countOf(ownerId, typeIdOf(petType));
    }

    public boolean isBonded(@Nonnull UUID petId) {
        return this.table.isBonded(petId);
    }

    @Override
    public CompoundTag save(@Nonnull CompoundTag tag,
                            @Nonnull HolderLookup.Provider registries) {
        ListTag entries = new ListTag();
        for (Bond bond : this.table.bondsView()) {
            CompoundTag entryTag = new CompoundTag();
            entryTag.putUUID(PET_UUID_TAG, bond.petId());
            entryTag.putUUID(OWNER_UUID_TAG, bond.ownerId());
            entryTag.putString(PET_TYPE_TAG, bond.petTypeId());
            PetState state = this.statesByPetId.get(bond.petId());
            if (state != null) {
                entryTag.put(PET_STATE_TAG, PetState.CODEC.encodeStart(NbtOps.INSTANCE, state).getOrThrow());
            }
            Boolean ownerWantsToName = this.namingDecisionsByPetId.get(bond.petId());
            if (ownerWantsToName != null) {
                entryTag.putBoolean(NAMING_DECISION_TAG, ownerWantsToName);
            }
            entries.add(entryTag);
        }

        tag.put(BONDS_TAG, entries);
        return tag;
    }

    private static String typeIdOf(EntityType<?> petType) {
        return BuiltInRegistries.ENTITY_TYPE.getKey(petType).toString();
    }

    private void dropStateAndNamingDecisionOf(UUID petId) {
        this.statesByPetId.remove(petId);
        this.namingDecisionsByPetId.remove(petId);
    }

    private void saveIfChanged() {
        if (this.table.isDirty()) {
            this.setDirty();
            this.table.clearDirty();
        }
    }

}
