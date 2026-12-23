package dev.breezes.settlements.domain.animal.naming;

import dev.breezes.settlements.domain.common.TranslatableName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.util.List;
import java.util.Optional;
import java.util.Random;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PetNamePoolTest {

    private static final TranslatableName EVERYDAY = TranslatableName.untranslated("Biscuit");
    private static final TranslatableName RARE = TranslatableName.untranslated("Sir Biscuit");

    @Test
    void pickName_picksARareName_atTheGivenChance() {
        // Arrange
        PetNamePool pool = pool(List.of(EVERYDAY), List.of(RARE));
        Random random = new Random(7L);
        int picks = 10_000;
        double rareNameChance = 0.25;

        // Act
        long rarePicks = 0;
        for (int pick = 0; pick < picks; pick++) {
            if (pool.pickName(rareNameChance, random).orElseThrow().equals(RARE)) {
                rarePicks++;
            }
        }

        // Assert
        assertEquals(rareNameChance, (double) rarePicks / picks, 0.02);
    }

    @Test
    void pickName_neverPicksARareName_whenTheChanceIsZero() {
        // Arrange
        PetNamePool pool = pool(List.of(EVERYDAY), List.of(RARE));
        Random random = new Random(7L);

        for (int pick = 0; pick < 100; pick++) {
            // Act
            Optional<TranslatableName> name = pool.pickName(0.0, random);

            // Assert
            assertEquals(Optional.of(EVERYDAY), name);
        }
    }

    @ParameterizedTest
    @ValueSource(doubles = {0.0, 1.0})
    void pickName_picksFromTheOtherList_whenOneIsEmpty(double rareNameChance) {
        // Act
        Optional<TranslatableName> fromEveryday = pool(List.of(EVERYDAY), List.of())
                .pickName(rareNameChance, new Random(7L));
        Optional<TranslatableName> fromRare = pool(List.of(), List.of(RARE)).pickName(rareNameChance, new Random(7L));

        // Assert
        assertEquals(Optional.of(EVERYDAY), fromEveryday);
        assertEquals(Optional.of(RARE), fromRare);
    }

    @Test
    void pickName_isEmpty_whenThePoolIs() {
        // Act
        Optional<TranslatableName> name = PetNamePool.EMPTY.pickName(0.5, new Random(7L));

        // Assert
        assertTrue(name.isEmpty());
    }

    private static PetNamePool pool(List<TranslatableName> everydayNames, List<TranslatableName> rareNames) {
        return PetNamePool.builder()
                .everydayNames(everydayNames)
                .rareNames(rareNames)
                .build();
    }

}
