package dev.breezes.settlements.presentation.ui.book.pets;

import dev.breezes.settlements.infrastructure.minecraft.entities.golems.Tuffie;
import dev.breezes.settlements.infrastructure.minecraft.entities.slimes.AlchemicalSlime;
import dev.breezes.settlements.shared.annotations.functional.ClientSide;
import lombok.AccessLevel;
import lombok.AllArgsConstructor;
import lombok.Getter;
import net.minecraft.world.entity.TamableAnimal;
import net.minecraft.world.entity.animal.Cat;
import net.minecraft.world.entity.animal.Wolf;

import javax.annotation.Nonnull;
import javax.annotation.Nullable;

/**
 * How large a pet is drawn in its portrait and where its feet stand, in page px from the portrait's top-left corner.
 * Each keeps the pet's outline at least one px inside the portrait.
 */
@ClientSide
@Getter(AccessLevel.PACKAGE)
@AllArgsConstructor(access = AccessLevel.PRIVATE)
enum PetPortraitFraming {

    WOLF(18.1F, 10.9F, 21.1F),
    WOLF_BABY(24.0F, 13.5F, 21.7F),
    CAT(20.0F, 10.0F, 21.2F),
    CAT_BABY(31.0F, 10.8F, 21.8F),
    ALCHEMICAL_SLIME(31.5F, 12.0F, 19.6F),
    TUFFIE(24.4F, 12.1F, 21.6F);

    private final float pixelsPerBlock;
    private final float feetX;
    private final float feetY;

    /**
     * The framing for the pet's kind and age, or null for a kind that has none.
     */
    @Nullable
    static PetPortraitFraming of(@Nonnull TamableAnimal pet) {
        return switch (pet) {
            case Wolf wolf -> wolf.isBaby() ? WOLF_BABY : WOLF;
            case Cat cat -> cat.isBaby() ? CAT_BABY : CAT;
            case AlchemicalSlime ignored -> ALCHEMICAL_SLIME;
            case Tuffie ignored -> TUFFIE;
            default -> null;
        };
    }

}
