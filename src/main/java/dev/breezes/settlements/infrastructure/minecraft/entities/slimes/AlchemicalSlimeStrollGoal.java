package dev.breezes.settlements.infrastructure.minecraft.entities.slimes;

import dev.breezes.settlements.infrastructure.minecraft.entities.pet.PetVillageBoundStrollGoal;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.phys.Vec3;

import javax.annotation.Nonnull;
import javax.annotation.Nullable;

/**
 * The village-bound pet stroll, except that a slime in water with no stroll destination in reach swims toward a point
 * 4 to 10 blocks away in a random direction, at its own height, so it never floats in place.
 */
public class AlchemicalSlimeStrollGoal extends PetVillageBoundStrollGoal {

    private static final double MIN_SWIM_DISTANCE = 4.0D;
    private static final double MAX_SWIM_DISTANCE = 10.0D;

    public AlchemicalSlimeStrollGoal(@Nonnull AlchemicalSlime slime, double speedModifier) {
        super(slime, speedModifier);
    }

    @Nullable
    @Override
    protected Vec3 getPosition() {
        Vec3 strollDestination = super.getPosition();
        if (strollDestination != null || !this.mob.isInWater()) {
            return strollDestination;
        }

        // Far from shore no stroll destination exists, and without one the slime would float in place
        RandomSource random = this.mob.getRandom();
        float swimYawRadians = random.nextFloat() * Mth.TWO_PI;
        double swimDistance = Mth.nextDouble(random, MIN_SWIM_DISTANCE, MAX_SWIM_DISTANCE);
        return new Vec3(this.mob.getX() - Mth.sin(swimYawRadians) * swimDistance, this.mob.getY(),
                this.mob.getZ() + Mth.cos(swimYawRadians) * swimDistance);
    }

}
