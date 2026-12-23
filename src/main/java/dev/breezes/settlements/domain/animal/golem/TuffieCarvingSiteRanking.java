package dev.breezes.settlements.domain.animal.golem;

import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import net.minecraft.core.Direction;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/**
 * A deterministic ranking of potential Tuffie carving sites and work sides relative to a mason's job site.
 */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class TuffieCarvingSiteRanking {

    // Leave the sides of the workstation clear so the mason can reach it
    private static final int MIN_HORIZONTAL_DISTANCE = 2;
    // Keep the carving close enough to look like part of the workshop
    private static final int MAX_HORIZONTAL_DISTANCE = 5;
    // Reaches a terrace or a hollow beside the workshop
    private static final int MAX_VERTICAL_OFFSET = 2;

    private static final Comparator<Site> BEST_FIRST = Comparator.comparingInt(Site::squaredDistance)
            .thenComparingInt(site -> Math.abs(site.y()))
            // Break remaining ties by position so the result is independent of iteration order
            .thenComparingInt(Site::y)
            .thenComparingInt(Site::x)
            .thenComparingInt(Site::z);

    private static final List<Site> SITES_BEST_FIRST = rankSites();

    /**
     * Candidate sites in order of increasing three-dimensional distance from the job site. Ties favor smaller
     * changes in elevation. The job site's column and the four columns beside it are excluded.
     */
    public static List<Site> sitesBestFirst() {
        return SITES_BEST_FIRST;
    }

    private static List<Site> rankSites() {
        List<Site> sites = new ArrayList<>();
        for (int x = -MAX_HORIZONTAL_DISTANCE; x <= MAX_HORIZONTAL_DISTANCE; x++) {
            for (int z = -MAX_HORIZONTAL_DISTANCE; z <= MAX_HORIZONTAL_DISTANCE; z++) {
                int squaredHorizontalDistance = x * x + z * z;
                if (squaredHorizontalDistance < MIN_HORIZONTAL_DISTANCE * MIN_HORIZONTAL_DISTANCE
                        || squaredHorizontalDistance > MAX_HORIZONTAL_DISTANCE * MAX_HORIZONTAL_DISTANCE) {
                    continue;
                }

                List<Direction> workSides = rankWorkSides(x, z);
                for (int y = -MAX_VERTICAL_OFFSET; y <= MAX_VERTICAL_OFFSET; y++) {
                    sites.add(new Site(x, y, z, workSides));
                }
            }
        }
        sites.sort(BEST_FIRST);
        return List.copyOf(sites);
    }

    /**
     * The four horizontal work sides in order of how directly they face the job site, closest alignment first.
     */
    private static List<Direction> rankWorkSides(int x, int z) {
        List<Direction> sides = new ArrayList<>(Direction.Plane.HORIZONTAL.stream().toList());
        // The offset points away from the job site, so favor the smallest dot product and keep ties in plane order
        sides.sort(Comparator.comparingInt(side -> side.getStepX() * x + side.getStepZ() * z));
        return List.copyOf(sides);
    }

    /**
     * A spot for a carving, as an offset from the job site's block.
     *
     * @param workSidesBestFirst all four horizontal sides, ordered from most to least aligned toward the job site
     */
    public record Site(int x, int y, int z, List<Direction> workSidesBestFirst) {

        private int squaredDistance() {
            return this.x * this.x + this.y * this.y + this.z * this.z;
        }

    }

}
