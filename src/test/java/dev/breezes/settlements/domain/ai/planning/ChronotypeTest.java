package dev.breezes.settlements.domain.ai.planning;

import dev.breezes.settlements.domain.time.GameTicks;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ChronotypeTest {

    private static final int WAKE_SLEEP_RANGE = GameTicks.minutes(40).getTicksAsInt();
    private static final int MEAL_RANGE = GameTicks.minutes(12).getTicksAsInt();

    @ParameterizedTest
    @ValueSource(longs = {0L, 1L, 42L, -99L, Long.MAX_VALUE, Long.MIN_VALUE})
    void forVillager_sameSeedProducesIdenticalOffsets(long seed) {
        // Arrange + Act
        Chronotype first = Chronotype.forVillager(new UUID(seed, 0L));
        Chronotype second = Chronotype.forVillager(new UUID(seed, 0L));

        // Assert — determinism is load-bearing; the wake is recomputed on every scheduling call
        assertEquals(first.wakeSleepOffsetTicks(), second.wakeSleepOffsetTicks());
        assertEquals(first.mealOffsetTicks(), second.mealOffsetTicks());
    }

    @Test
    void forVillager_mixesBothHalvesOfTheIdIntoOneSeed_soSavedVillagersKeepTheirOffsets() {
        // Arrange — the seed is the most significant half xor the least significant half
        UUID split = new UUID(5L, 3L);
        UUID folded = new UUID(6L, 0L);

        // Act
        Chronotype fromSplit = Chronotype.forVillager(split);
        Chronotype fromFolded = Chronotype.forVillager(folded);

        // Assert
        assertEquals(fromFolded.wakeSleepOffsetTicks(), fromSplit.wakeSleepOffsetTicks());
        assertEquals(fromFolded.mealOffsetTicks(), fromSplit.mealOffsetTicks());
    }

    @ParameterizedTest
    @ValueSource(longs = {0L, 1L, 42L, 99L, 1000L, Long.MAX_VALUE})
    void forVillager_wakeSleepOffsetWithinBounds(long seed) {
        // Arrange + Act
        int offset = Chronotype.forVillager(new UUID(seed, 0L)).wakeSleepOffsetTicks();

        // Assert
        assertTrue(offset >= -WAKE_SLEEP_RANGE && offset <= WAKE_SLEEP_RANGE,
                "Wake/sleep offset " + offset + " out of bounds ±" + WAKE_SLEEP_RANGE + " for seed=" + seed);
    }

    @ParameterizedTest
    @ValueSource(longs = {0L, 1L, 42L, 99L, 1000L, Long.MAX_VALUE})
    void forVillager_mealOffsetWithinBounds(long seed) {
        // Arrange + Act
        int offset = Chronotype.forVillager(new UUID(seed, 0L)).mealOffsetTicks();

        // Assert
        assertTrue(offset >= -MEAL_RANGE && offset <= MEAL_RANGE,
                "Meal offset " + offset + " out of bounds ±" + MEAL_RANGE + " for seed=" + seed);
    }

    @Test
    void forVillager_differentSeedsGenerallyProduceDifferentOffsets() {
        // Arrange — use two clearly distinct seeds
        long seedA = 12345L;
        long seedB = 98765L;

        // Act
        Chronotype a = Chronotype.forVillager(new UUID(seedA, 0L));
        Chronotype b = Chronotype.forVillager(new UUID(seedB, 0L));

        // Assert — with high probability distinct seeds produce at least one differing offset
        boolean differ = a.wakeSleepOffsetTicks() != b.wakeSleepOffsetTicks()
                || a.mealOffsetTicks() != b.mealOffsetTicks();
        assertTrue(differ, "Two distinct seeds produced identical chronotypes — check seeding.");
    }

    @Test
    void forVillager_spreadAcrossManySeedsCoversMultipleValues() {
        // Arrange — sample a wide range of seeds and verify the wake/sleep offsets aren't all the same
        int minSeen = Integer.MAX_VALUE;
        int maxSeen = Integer.MIN_VALUE;

        // Act
        for (long seed = 0; seed < 200; seed++) {
            int offset = Chronotype.forVillager(new UUID(seed, 0L)).wakeSleepOffsetTicks();
            if (offset < minSeen) {
                minSeen = offset;
            }
            if (offset > maxSeen) {
                maxSeen = offset;
            }
        }

        // Assert — 200 samples should cover more than a trivial range
        assertTrue(maxSeen - minSeen > WAKE_SLEEP_RANGE,
                "Expected spread > RANGE but min=" + minSeen + ", max=" + maxSeen);
    }

}
