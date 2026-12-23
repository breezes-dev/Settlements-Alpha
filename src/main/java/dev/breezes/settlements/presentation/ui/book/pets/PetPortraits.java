package dev.breezes.settlements.presentation.ui.book.pets;

import dev.breezes.settlements.application.ui.book.pets.VillagerListedPet;
import dev.breezes.settlements.application.ui.book.pets.VillagerListedPetState;
import dev.breezes.settlements.shared.annotations.functional.ClientSide;
import lombok.CustomLog;
import lombok.RequiredArgsConstructor;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;

import javax.annotation.Nonnull;
import javax.annotation.Nullable;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * The portraits of one villager's listed pets, by pet id. A portrait is made when it is first asked for, and again only
 * once the pet's kind or display tag has changed. A pet that has no portrait, or whose portrait failed, goes without
 * one for as long as it stays in the list.
 *
 * @param <P> the type of a portrait
 */
@ClientSide
@CustomLog
@RequiredArgsConstructor
public final class PetPortraits<P> {

    /**
     * Makes a pet's portrait, or returns null for a pet that has none.
     */
    private final Function<VillagerListedPet, P> portraitMaker;

    private final Map<UUID, MadePortrait<P>> madePortraits = new HashMap<>();

    /**
     * The pet's portrait, made now if there is none for the pet's present kind and display tag. Null when the pet goes
     * without one. Allocates only when it makes one.
     */
    @Nullable
    public P portraitOf(@Nonnull VillagerListedPet pet) {
        MadePortrait<P> made = this.madePortraits.get(pet.petId());
        if (made != null && (made.portrait() == null || made.shows(pet))) {
            return made.portrait();
        }

        try {
            P portrait = this.portraitMaker.apply(pet);
            this.madePortraits.put(pet.petId(), new MadePortrait<>(pet.petTypeId(), displayTagOf(pet), portrait));
            return portrait;
        } catch (RuntimeException exception) {
            this.giveUpOn(pet, exception);
            return null;
        }
    }

    /**
     * Logs why the pet's portrait could not be made or drawn, and leaves the pet without one.
     */
    public void giveUpOn(@Nonnull VillagerListedPet pet, @Nonnull RuntimeException exception) {
        log.warn("The book can't show the portrait of the {} {}", pet.petTypeId(), pet.petId(), exception);
        this.madePortraits.put(pet.petId(), new MadePortrait<>(pet.petTypeId(), displayTagOf(pet), null));
    }

    /**
     * Lets go of the portrait of every pet missing from the list.
     */
    public void keepOnly(@Nonnull List<VillagerListedPet> pets) {
        Set<UUID> petIds = pets.stream().map(VillagerListedPet::petId).collect(Collectors.toSet());
        this.madePortraits.keySet().retainAll(petIds);
    }

    /**
     * Lets go of every portrait.
     */
    public void release() {
        this.madePortraits.clear();
    }

    @Nullable
    private static CompoundTag displayTagOf(VillagerListedPet pet) {
        VillagerListedPetState state = pet.state();
        if (state == null) {
            return null;
        }

        return state.displayTag();
    }

    /**
     * @param petTypeId  the kind the portrait was made for
     * @param displayTag the display tag the portrait was made with, or null when the pet had none
     * @param portrait   the portrait, or null when the pet goes without one
     */
    private record MadePortrait<P>(ResourceLocation petTypeId,
                                   @Nullable CompoundTag displayTag,
                                   @Nullable P portrait) {

        private boolean shows(VillagerListedPet pet) {
            return this.petTypeId.equals(pet.petTypeId()) && Objects.equals(this.displayTag, displayTagOf(pet));
        }

    }

}
