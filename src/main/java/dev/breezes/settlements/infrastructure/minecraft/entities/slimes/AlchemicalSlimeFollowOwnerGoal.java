package dev.breezes.settlements.infrastructure.minecraft.entities.slimes;

import dev.breezes.settlements.domain.time.ClockTicks;
import dev.breezes.settlements.infrastructure.minecraft.entities.pet.PetFollowOwnerGoal;
import net.minecraft.world.entity.LivingEntity;

import javax.annotation.Nonnull;
import java.util.function.BooleanSupplier;

/**
 * Follows the owner, and teleports to it after a while without closing in, such as behind a wall the slime cannot hop
 * or blink past.
 */
public class AlchemicalSlimeFollowOwnerGoal extends PetFollowOwnerGoal {

    private static final double MINIMUM_PROGRESS_BLOCKS = 1.0D;
    private static final ClockTicks STUCK_TELEPORT_DELAY = ClockTicks.seconds(5);

    private final AlchemicalSlime slime;

    private double closestOwnerDistance;
    private int goalTicksWithoutProgress;

    public AlchemicalSlimeFollowOwnerGoal(@Nonnull AlchemicalSlime slime,
                                          @Nonnull BooleanSupplier followOwnerLocked,
                                          double speedModifier,
                                          float startDistance,
                                          float stopDistance) {
        super(slime, followOwnerLocked, speedModifier, startDistance, stopDistance);
        this.slime = slime;
    }

    @Override
    public void start() {
        super.start();
        this.resetProgress();
    }

    @Override
    public void tick() {
        super.tick();

        LivingEntity owner = this.slime.getOwner();
        if (owner == null) {
            return;
        }

        double ownerDistance = Math.sqrt(this.slime.distanceToSqr(owner));
        if (ownerDistance <= this.closestOwnerDistance - MINIMUM_PROGRESS_BLOCKS) {
            this.closestOwnerDistance = ownerDistance;
            this.goalTicksWithoutProgress = 0;
            return;
        }

        this.goalTicksWithoutProgress++;
        // The goal ticks every other game tick, so the delay is converted to goal ticks
        if (this.goalTicksWithoutProgress >= this.adjustedTickDelay(STUCK_TELEPORT_DELAY.getTicksAsInt())) {
            this.slime.tryToTeleportToOwner();
            this.resetProgress();
        }
    }

    private void resetProgress() {
        LivingEntity owner = this.slime.getOwner();
        this.closestOwnerDistance = owner == null ? Double.MAX_VALUE : Math.sqrt(this.slime.distanceToSqr(owner));
        this.goalTicksWithoutProgress = 0;
    }

}
