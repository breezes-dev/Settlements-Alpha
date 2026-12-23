package dev.breezes.settlements.domain.animal.golem;

import dev.breezes.settlements.domain.animal.golem.BurrowArrivalRanking.Offset;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class BurrowArrivalRankingTest {

    // Facing south, so behind the villager is toward negative z
    private static final double SOUTH_X = 0.0D;
    private static final double SOUTH_Z = 1.0D;

    @ParameterizedTest
    @CsvSource({"0, 1", "0, -1", "1, 0", "-1, 0", "1, 1", "-0.3, 0.8"})
    void bestOffset_liesBehindTheVillager(double facingX, double facingZ) {
        // Act
        Offset best = BurrowArrivalRanking.rankOffsets(facingX, facingZ).getFirst();

        // Assert
        assertTrue(alongFacing(best, facingX, facingZ) < 0.0D, "expected an offset behind the villager, got " + best);
    }

    @ParameterizedTest
    @CsvSource({"0, 1", "1, 0", "1, 1", "-0.3, 0.8"})
    void everyOffsetBehind_ranksBeforeEveryOffsetInFront(double facingX, double facingZ) {
        // Arrange
        List<Offset> ranked = BurrowArrivalRanking.rankOffsets(facingX, facingZ);
        int lastBehindIndex = -1;
        int firstInFrontIndex = ranked.size();

        // Act
        for (int index = 0; index < ranked.size(); index++) {
            double along = alongFacing(ranked.get(index), facingX, facingZ);
            if (along < 0.0D) {
                lastBehindIndex = index;
            } else if (along > 0.0D && firstInFrontIndex == ranked.size()) {
                firstInFrontIndex = index;
            }
        }

        // Assert
        assertTrue(lastBehindIndex < firstInFrontIndex, "an offset in front ranked at " + firstInFrontIndex
                + ", before an offset behind at " + lastBehindIndex);
    }

    @Test
    void nearerOffset_ranksFirst_inTheSameDirection() {
        // Act
        List<Offset> ranked = BurrowArrivalRanking.rankOffsets(SOUTH_X, SOUTH_Z);

        // Assert
        int twoBehind = ranked.indexOf(new Offset(0, 0, -2));
        int threeBehind = ranked.indexOf(new Offset(0, 0, -3));
        int fourBehind = ranked.indexOf(new Offset(0, 0, -4));
        assertTrue(twoBehind >= 0 && twoBehind < threeBehind && threeBehind < fourBehind,
                "expected 2, 3, then 4 blocks behind, got " + twoBehind + ", " + threeBehind + ", " + fourBehind);
    }

    @Test
    void villagersLevel_ranksBeforeOtherLevels_atTheSameSpot() {
        // Act
        List<Offset> ranked = BurrowArrivalRanking.rankOffsets(SOUTH_X, SOUTH_Z);

        // Assert
        int sameLevel = ranked.indexOf(new Offset(0, 0, -2));
        int oneBelow = ranked.indexOf(new Offset(0, -1, -2));
        int oneAbove = ranked.indexOf(new Offset(0, 1, -2));
        int twoBelow = ranked.indexOf(new Offset(0, -2, -2));
        assertTrue(sameLevel >= 0 && sameLevel < oneBelow && sameLevel < oneAbove,
                "expected the villager's level first, got indexes " + sameLevel + ", " + oneBelow + ", " + oneAbove);
        assertTrue(oneBelow < twoBelow && oneAbove < twoBelow,
                "expected one level off before two, got indexes " + oneBelow + ", " + oneAbove + ", " + twoBelow);
    }

    @Test
    void villagersLevel_ranksBeforeOtherLevels_atTheSameDistance() {
        // Act
        List<Offset> ranked = BurrowArrivalRanking.rankOffsets(SOUTH_X, SOUTH_Z);

        // Assert
        // All three lie 3 blocks away in the sector directly behind the villager
        int sameLevel = ranked.indexOf(new Offset(0, 0, -3));
        int twoBelow = ranked.indexOf(new Offset(1, -2, -2));
        int twoAbove = ranked.indexOf(new Offset(1, 2, -2));
        assertTrue(sameLevel >= 0 && sameLevel < twoBelow && sameLevel < twoAbove,
                "expected the villager's level first, got indexes " + sameLevel + ", " + twoBelow + ", " + twoAbove);
    }

    @Test
    void villagersOwnColumn_isNeverOffered() {
        // Act
        List<Offset> ranked = BurrowArrivalRanking.rankOffsets(SOUTH_X, SOUTH_Z);

        // Assert
        assertTrue(ranked.stream().noneMatch(offset -> offset.x() == 0 && offset.z() == 0),
                "an offset lies in the villager's own column");
    }

    @Test
    void facingLength_doesNotChangeTheRanking() {
        // Act
        List<Offset> unitFacing = BurrowArrivalRanking.rankOffsets(0.6D, 0.8D);
        List<Offset> longFacing = BurrowArrivalRanking.rankOffsets(6.0D, 8.0D);

        // Assert
        assertEquals(unitFacing, longFacing);
    }

    @Test
    void zeroFacing_isRejected() {
        // Act, Assert
        assertThrows(IllegalArgumentException.class, () -> BurrowArrivalRanking.rankOffsets(0.0D, 0.0D));
    }

    private static double alongFacing(Offset offset, double facingX, double facingZ) {
        return offset.x() * facingX + offset.z() * facingZ;
    }

}
