package dev.breezes.settlements.domain.animal.golem;

import dev.breezes.settlements.domain.animal.golem.TuffieCarvingSiteRanking.Site;
import net.minecraft.core.Direction;
import org.junit.jupiter.api.Test;

import java.util.EnumSet;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class TuffieCarvingSiteRankingTest {

    @Test
    void nearerSites_rankFirst() {
        // Act
        List<Site> ranked = TuffieCarvingSiteRanking.sitesBestFirst();

        // Assert
        for (int index = 1; index < ranked.size(); index++) {
            assertTrue(squaredDistance(ranked.get(index - 1)) <= squaredDistance(ranked.get(index)),
                    "a farther site ranked before a nearer one at " + index + ": " + ranked.get(index - 1) + " then "
                            + ranked.get(index));
        }
    }

    @Test
    void siteNearerTheJobSitesLevel_ranksFirst_amongEquallyNearSites() {
        // Act
        List<Site> ranked = TuffieCarvingSiteRanking.sitesBestFirst();

        // Assert
        for (int index = 1; index < ranked.size(); index++) {
            Site previous = ranked.get(index - 1);
            Site current = ranked.get(index);
            if (squaredDistance(previous) == squaredDistance(current)) {
                assertTrue(Math.abs(previous.y()) <= Math.abs(current.y()),
                        "a site farther off the job site's level ranked first at " + index + ": " + previous + " then "
                                + current);
            }
        }
    }

    @Test
    void bestSite_isLevelWithTheJobSite() {
        // Act
        Site best = TuffieCarvingSiteRanking.sitesBestFirst().getFirst();

        // Assert
        assertEquals(0, best.y(), "expected the best site at the job site's level, got " + best);
    }

    @Test
    void noSite_isTheJobSiteOrOneOfItsSides() {
        // Act
        List<Site> ranked = TuffieCarvingSiteRanking.sitesBestFirst();

        // Assert
        assertFalse(ranked.isEmpty());
        for (Site site : ranked) {
            assertTrue(Math.abs(site.x()) + Math.abs(site.z()) > 1,
                    "a site lies in the job site's column or on one of its sides: " + site);
        }
    }

    @Test
    void everySite_offersEachHorizontalSideOnce() {
        // Act
        List<Site> ranked = TuffieCarvingSiteRanking.sitesBestFirst();

        // Assert
        Set<Direction> horizontal = EnumSet.copyOf(Direction.Plane.HORIZONTAL.stream().toList());
        for (Site site : ranked) {
            assertEquals(horizontal.size(), site.workSidesBestFirst().size(), "duplicate work sides: " + site);
            assertEquals(horizontal, EnumSet.copyOf(site.workSidesBestFirst()), "wrong work sides: " + site);
        }
    }

    @Test
    void sideFacingTheJobSite_ranksFirst() {
        // Act
        List<Site> ranked = TuffieCarvingSiteRanking.sitesBestFirst();

        // Assert
        for (Site site : ranked) {
            int bestAlignment = towardJobSite(site, site.workSidesBestFirst().getFirst());
            for (Direction side : site.workSidesBestFirst()) {
                assertTrue(bestAlignment >= towardJobSite(site, side),
                        "side " + side + " faces the job site more directly than the first side of " + site);
            }
        }
    }

    @Test
    void siteStraightEastOfTheJobSite_isWorkedFromItsWestSide() {
        // Arrange
        Site eastOfJobSite = TuffieCarvingSiteRanking.sitesBestFirst().stream()
                .filter(site -> site.x() > 0 && site.y() == 0 && site.z() == 0)
                .findFirst()
                .orElseThrow();

        // Act
        Direction firstSide = eastOfJobSite.workSidesBestFirst().getFirst();

        // Assert
        assertEquals(Direction.WEST, firstSide);
    }

    private static int squaredDistance(Site site) {
        return site.x() * site.x() + site.y() * site.y() + site.z() * site.z();
    }

    /**
     * The side's alignment with the direction to the job site. Higher values indicate closer alignment.
     */
    private static int towardJobSite(Site site, Direction side) {
        return -(side.getStepX() * site.x() + side.getStepZ() * site.z());
    }

}
