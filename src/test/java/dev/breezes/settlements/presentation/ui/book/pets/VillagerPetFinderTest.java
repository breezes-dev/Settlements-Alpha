package dev.breezes.settlements.presentation.ui.book.pets;

import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class VillagerPetFinderTest {

    private static final double TOLERANCE = 1.0e-9;
    private static final double FARTHEST = 5.0;
    private static final Vec3 EARS = new Vec3(100.0, 64.0, -200.0);

    @Test
    void positionToward_aFarTarget_isInItsDirectionAtTheFarthestDistance() {
        // Arrange: a 3-4-5 triangle, ten times over
        Vec3 target = EARS.add(-30.0, 0.0, 40.0);

        // Act
        Vec3 position = VillagerPetFinder.positionToward(target, EARS, FARTHEST);

        // Assert
        assertEquals(0.0, position.distanceTo(EARS.add(-3.0, 0.0, 4.0)), TOLERANCE);
    }

    @Test
    void positionToward_aTargetAboveOrBelow_keepsTheVerticalDirection() {
        // Act
        Vec3 position = VillagerPetFinder.positionToward(EARS.add(0.0, -90.0, 0.0), EARS, FARTHEST);

        // Assert
        assertEquals(0.0, position.distanceTo(EARS.add(0.0, -FARTHEST, 0.0)), TOLERANCE);
    }

    @Test
    void positionToward_aTargetWithinTheFarthestDistance_isTheTarget() {
        // Arrange
        Vec3 target = EARS.add(0.0, -1.5, 2.0);

        // Act and assert
        assertEquals(target, VillagerPetFinder.positionToward(target, EARS, FARTHEST));
    }

    @Test
    void positionToward_aTargetAtTheOrigin_isThatPoint() {
        // Counterexample: scaling a zero-length offset to a fixed distance gives no number at all
        assertEquals(EARS, VillagerPetFinder.positionToward(EARS, EARS, FARTHEST));
    }

}
