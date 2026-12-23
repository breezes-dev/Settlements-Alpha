package dev.breezes.settlements.domain.animal;

import lombok.Builder;
import lombok.Getter;

import javax.annotation.Nonnull;
import java.util.Collection;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Stream;

/**
 * The bonds between owners and the pets they own, with content-change tracking.
 * <p>
 * A pet has at most one owner. The owner-to-pets index always matches the bonds, and an owner with no pets has no
 * index entry.
 */
public final class PetOwnershipTable {

    /**
     * One pet's bond to its owner. The pet type is the pet's entity type id, such as settlements:alchemical_slime.
     */
    @Builder
    public record Bond(UUID petId, UUID ownerId, String petTypeId) {
    }

    private final Map<UUID, Bond> bondsByPetId = new LinkedHashMap<>();
    private final Map<UUID, Set<UUID>> petIdsByOwnerId = new HashMap<>();

    /**
     * Whether a change has been made since the last {@link #clearDirty()}.
     */
    @Getter
    private boolean dirty;

    public PetOwnershipTable() {
    }

    /**
     * Builds a table holding the given bonds. A later bond of a pet replaces an earlier one. The table starts clean.
     */
    public PetOwnershipTable(@Nonnull Collection<Bond> initialBonds) {
        initialBonds.forEach(this::bond);
        this.dirty = false;
    }

    /**
     * Bonds the pet to the owner. A pet that already has a bond to another owner or of another type is rebonded, and a
     * bond identical to the existing one changes nothing.
     */
    public void bond(@Nonnull UUID petId, @Nonnull UUID ownerId, @Nonnull String petTypeId) {
        this.bond(Bond.builder().petId(petId).ownerId(ownerId).petTypeId(petTypeId).build());
    }

    /**
     * Drops the pet's bond.
     *
     * @return whether the pet had one
     */
    public boolean release(@Nonnull UUID petId) {
        Bond released = this.bondsByPetId.remove(petId);
        if (released == null) {
            return false;
        }

        this.removeFromOwnerIndex(released);
        this.dirty = true;
        return true;
    }

    /**
     * Drops every bond of the owner.
     *
     * @return whether the owner had any
     */
    public boolean releaseAllOf(@Nonnull UUID ownerId) {
        Set<UUID> petIds = this.petIdsByOwnerId.remove(ownerId);
        if (petIds == null) {
            return false;
        }

        petIds.forEach(this.bondsByPetId::remove);
        this.dirty = true;
        return true;
    }

    /**
     * The ids of the owner's pets of every type, in the order they were bonded.
     */
    public List<UUID> petIdsOf(@Nonnull UUID ownerId) {
        return List.copyOf(this.petIdsByOwnerId.getOrDefault(ownerId, Set.of()));
    }

    /**
     * The ids of the owner's pets of one type, in the order they were bonded.
     */
    public List<UUID> petIdsOf(@Nonnull UUID ownerId, @Nonnull String petTypeId) {
        return this.petIdsByOwnerId.getOrDefault(ownerId, Set.of()).stream()
                .filter(petId -> this.bondsByPetId.get(petId).petTypeId().equals(petTypeId))
                .toList();
    }

    /**
     * The owner's bonds in the order they were made, read lazily. The stream must be consumed before the table changes.
     */
    public Stream<Bond> bondsOf(@Nonnull UUID ownerId) {
        return this.petIdsByOwnerId.getOrDefault(ownerId, Set.of()).stream().map(this.bondsByPetId::get);
    }

    /**
     * How many pets of every type the owner has.
     */
    public int countOf(@Nonnull UUID ownerId) {
        return this.petIdsByOwnerId.getOrDefault(ownerId, Set.of()).size();
    }

    public int countOf(@Nonnull UUID ownerId, @Nonnull String petTypeId) {
        return (int) this.petIdsByOwnerId.getOrDefault(ownerId, Set.of()).stream()
                .filter(petId -> this.bondsByPetId.get(petId).petTypeId().equals(petTypeId))
                .count();
    }

    public boolean isBonded(@Nonnull UUID petId) {
        return this.bondsByPetId.containsKey(petId);
    }

    public void clearDirty() {
        this.dirty = false;
    }

    /**
     * A snapshot of every bond, in the order they were made. A table built from it keeps that order.
     */
    public List<Bond> bondsView() {
        return List.copyOf(this.bondsByPetId.values());
    }

    private void bond(Bond bond) {
        Bond previous = this.bondsByPetId.get(bond.petId());
        if (bond.equals(previous)) {
            return;
        }

        if (previous != null) {
            // Replacing it in place would keep the old bond's place in the order
            this.bondsByPetId.remove(bond.petId());
            this.removeFromOwnerIndex(previous);
        }
        this.bondsByPetId.put(bond.petId(), bond);
        this.petIdsByOwnerId.computeIfAbsent(bond.ownerId(), ownerId -> new LinkedHashSet<>()).add(bond.petId());
        this.dirty = true;
    }

    private void removeFromOwnerIndex(Bond bond) {
        Set<UUID> petIds = this.petIdsByOwnerId.get(bond.ownerId());
        petIds.remove(bond.petId());
        if (petIds.isEmpty()) {
            this.petIdsByOwnerId.remove(bond.ownerId());
        }
    }

}
