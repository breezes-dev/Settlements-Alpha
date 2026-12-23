package dev.breezes.settlements.domain.animal.golem;

import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import org.apache.commons.lang3.Validate;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/**
 * A deterministic ranking of possible burrow exits around a villager. It favors positions behind the villager
 * over those to the sides or in front.
 */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class BurrowArrivalRanking {

    // Far enough that the tuffie doesn't come up underfoot, near enough that it reads as arriving at its villager
    private static final int MIN_HORIZONTAL_DISTANCE = 2;
    private static final int MAX_HORIZONTAL_DISTANCE = 4;
    // Reaches the floor of a slope or a short stair beside the villager
    private static final int MAX_VERTICAL_OFFSET = 2;
    // Within a sector, a shorter trip outweighs a closer match to the direction directly behind the villager
    private static final double DIRECTION_SECTOR_DEGREES = 45.0D;

    private static final Comparator<RankedOffset> BEST_FIRST = Comparator.comparingInt(RankedOffset::directionSector)
            .thenComparingInt(RankedOffset::squaredDistance)
            .thenComparingInt(ranked -> Math.abs(ranked.offset().y()))
            // The rest only makes the order total, so the ranking never depends on iteration order
            .thenComparingInt(ranked -> ranked.offset().y())
            .thenComparingInt(ranked -> ranked.offset().x())
            .thenComparingInt(ranked -> ranked.offset().z());

    /**
     * Candidate offsets from the villager's block, best first, excluding the villager's own column. Within each
     * sector, closer offsets rank first by three-dimensional distance. Ties favor smaller changes in elevation.
     *
     * @param facingX the x component of the villager's horizontal facing, of any length
     * @param facingZ the z component of the villager's horizontal facing, of any length
     * @throws IllegalArgumentException if both facing components are zero
     */
    public static List<Offset> rankOffsets(double facingX, double facingZ) {
        Validate.isTrue(facingX != 0.0D || facingZ != 0.0D, "The villager's facing must have a horizontal direction");

        double facingLength = Math.sqrt(facingX * facingX + facingZ * facingZ);
        double behindX = -facingX / facingLength;
        double behindZ = -facingZ / facingLength;

        List<RankedOffset> rankedOffsets = new ArrayList<>();
        for (int x = -MAX_HORIZONTAL_DISTANCE; x <= MAX_HORIZONTAL_DISTANCE; x++) {
            for (int z = -MAX_HORIZONTAL_DISTANCE; z <= MAX_HORIZONTAL_DISTANCE; z++) {
                int squaredHorizontalDistance = x * x + z * z;
                if (squaredHorizontalDistance < MIN_HORIZONTAL_DISTANCE * MIN_HORIZONTAL_DISTANCE
                        || squaredHorizontalDistance > MAX_HORIZONTAL_DISTANCE * MAX_HORIZONTAL_DISTANCE) {
                    continue;
                }

                int directionSector = directionSector(x, z, Math.sqrt(squaredHorizontalDistance), behindX, behindZ);
                for (int y = -MAX_VERTICAL_OFFSET; y <= MAX_VERTICAL_OFFSET; y++) {
                    rankedOffsets.add(new RankedOffset(new Offset(x, y, z), directionSector,
                            squaredHorizontalDistance + y * y));
                }
            }
        }
        rankedOffsets.sort(BEST_FIRST);

        List<Offset> offsets = new ArrayList<>(rankedOffsets.size());
        for (RankedOffset rankedOffset : rankedOffsets) {
            offsets.add(rankedOffset.offset());
        }
        return offsets;
    }

    /**
     * The horizontal offset's sector, numbered from zero directly behind the villager.
     */
    private static int directionSector(int x, int z, double horizontalDistance, double behindX, double behindZ) {
        // Clamp so rounding can't push the cosine outside acos's domain
        double cosineFromBehind = Math.clamp((x * behindX + z * behindZ) / horizontalDistance, -1.0D, 1.0D);
        double degreesFromBehind = Math.toDegrees(Math.acos(cosineFromBehind));
        return (int) (degreesFromBehind / DIRECTION_SECTOR_DEGREES);
    }

    /**
     * A block offset from the villager's block.
     */
    public record Offset(int x, int y, int z) {
    }

    private record RankedOffset(Offset offset, int directionSector, int squaredDistance) {
    }

}
