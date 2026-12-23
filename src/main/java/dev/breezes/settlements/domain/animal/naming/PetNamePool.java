package dev.breezes.settlements.domain.animal.naming;

import dev.breezes.settlements.domain.common.TranslatableName;
import lombok.Builder;

import javax.annotation.Nonnull;
import java.util.List;
import java.util.Optional;
import java.util.Random;
import java.util.stream.Stream;

/**
 * The names a villager can give a pet. Neither list repeats a name, and the first of a repeated name keeps its place.
 *
 * @param everydayNames possibly empty
 * @param rareNames     possibly empty
 */
@Builder
public record PetNamePool(List<TranslatableName> everydayNames, List<TranslatableName> rareNames) {

    public static final PetNamePool EMPTY = PetNamePool.builder()
            .everydayNames(List.of())
            .rareNames(List.of())
            .build();

    public PetNamePool {
        everydayNames = everydayNames.stream().distinct().toList();
        rareNames = rareNames.stream().distinct().toList();
    }

    public boolean isEmpty() {
        return this.everydayNames.isEmpty() && this.rareNames.isEmpty();
    }

    /**
     * Picks a rare name at the given chance and an everyday one otherwise. When the list it would pick from is empty,
     * the name comes from the other.
     *
     * @param rareNameChance from 0 to 1
     * @return empty only when the pool is
     */
    public Optional<TranslatableName> pickName(double rareNameChance, @Nonnull Random random) {
        if (this.isEmpty()) {
            return Optional.empty();
        }

        boolean picksRareName = this.everydayNames.isEmpty()
                || (!this.rareNames.isEmpty() && random.nextDouble() < rareNameChance);
        List<TranslatableName> names = picksRareName ? this.rareNames : this.everydayNames;
        return Optional.of(names.get(random.nextInt(names.size())));
    }

    /**
     * Returns a pool of this pool's names followed by the other's.
     */
    public PetNamePool followedBy(@Nonnull PetNamePool other) {
        return PetNamePool.builder()
                .everydayNames(Stream.concat(this.everydayNames.stream(), other.everydayNames.stream()).toList())
                .rareNames(Stream.concat(this.rareNames.stream(), other.rareNames.stream()).toList())
                .build();
    }

}
