package dev.breezes.settlements.infrastructure.minecraft.persistence;

import dev.breezes.settlements.domain.animal.PetOwnershipTable;
import dev.breezes.settlements.domain.animal.PetOwnershipTable.Bond;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.saveddata.SavedData;

import javax.annotation.Nonnull;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * Persists which villager owns which pets, for every pet type, and marks itself for saving when a bond changes.
 * A bond lasts until its pet is released or its owner's pets are, whether or not either is loaded.
 */
public final class PetOwnershipSavedData extends SavedData {

    private static final String DATA_NAME = "settlements_pet_ownership";
    private static final String BONDS_TAG = "bonds";
    private static final String PET_UUID_TAG = "pet";
    private static final String OWNER_UUID_TAG = "owner";
    private static final String PET_TYPE_TAG = "type";

    private final PetOwnershipTable table;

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
        }

        return new PetOwnershipSavedData(new PetOwnershipTable(bonds));
    }

    /**
     * Bonds the pet to the owner, replacing any other owner the pet had.
     */
    public void bond(@Nonnull UUID petId, @Nonnull UUID ownerId, @Nonnull EntityType<?> petType) {
        this.table.bond(petId, ownerId, typeIdOf(petType));
        this.saveIfChanged();
    }

    /**
     * Drops the pet's bond, if it has one.
     */
    public void release(@Nonnull UUID petId) {
        this.table.release(petId);
        this.saveIfChanged();
    }

    /**
     * Drops every bond of the owner.
     */
    public void releaseAllOf(@Nonnull UUID ownerId) {
        this.table.releaseAllOf(ownerId);
        this.saveIfChanged();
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
            entries.add(entryTag);
        }

        tag.put(BONDS_TAG, entries);
        return tag;
    }

    private static String typeIdOf(EntityType<?> petType) {
        return BuiltInRegistries.ENTITY_TYPE.getKey(petType).toString();
    }

    private void saveIfChanged() {
        if (this.table.isDirty()) {
            this.setDirty();
            this.table.clearDirty();
        }
    }

}
