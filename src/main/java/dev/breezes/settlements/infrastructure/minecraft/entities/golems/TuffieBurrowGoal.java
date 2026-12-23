package dev.breezes.settlements.infrastructure.minecraft.entities.golems;

import dev.breezes.settlements.domain.animal.golem.BurrowArrivalRanking;
import dev.breezes.settlements.domain.animal.golem.TuffieBodyState;
import dev.breezes.settlements.domain.time.ClockTicks;
import dev.breezes.settlements.infrastructure.minecraft.entities.villager.BaseVillager;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.vehicle.DismountHelper;
import net.minecraft.world.phys.Vec3;

import javax.annotation.Nonnull;
import javax.annotation.Nullable;
import java.util.EnumSet;

/**
 * A goal that takes a tuffie underground to catch up with a distant villager when the tuffie has no target.
 * While running, it keeps other goals from taking over movement, looking, or jumping until the tuffie is active again.
 */
class TuffieBurrowGoal extends Goal {

    // Past this distance from its villager, the tuffie stops walking after it and burrows instead
    private static final double BURROW_DISTANCE = 24.0D;
    private static final ClockTicks RETRY_DELAY = ClockTicks.seconds(3);

    private final Tuffie tuffie;

    /**
     * Whether the tuffie is at its exit, including when that is where it dug.
     */
    private boolean movedToExit;

    /**
     * The game time before which the tuffie doesn't try to burrow again.
     */
    private long nextAttemptGameTime;

    TuffieBurrowGoal(@Nonnull Tuffie tuffie) {
        this.tuffie = tuffie;
        this.setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK, Flag.JUMP));
    }

    /**
     * Returns whether the tuffie should start burrowing. Finding no free spot near the villager starts the retry delay.
     */
    @Override
    public boolean canUse() {
        if (this.tuffie.getBodyState() != TuffieBodyState.ACTIVE
                || !this.tuffie.onGround()
                || this.tuffie.getTarget() != null
                || this.tuffie.unableToMoveToOwner()
                || this.tuffie.level().getGameTime() < this.nextAttemptGameTime) {
            return false;
        }

        BaseVillager owner = this.tuffie.getOwner();
        if (owner == null || this.tuffie.distanceToSqr(owner) <= BURROW_DISTANCE * BURROW_DISTANCE) {
            return false;
        }

        if (this.findExitNear(owner) == null) {
            this.nextAttemptGameTime = this.tuffie.level().getGameTime() + RETRY_DELAY.getTicks();
            return false;
        }
        return true;
    }

    @Override
    public boolean canContinueToUse() {
        // Not just any non-active state, or a topple right after the burrow would keep this goal running through it
        TuffieBodyState bodyState = this.tuffie.getBodyState();
        return bodyState == TuffieBodyState.BURROWING
                || bodyState == TuffieBodyState.UNDERGROUND
                || bodyState == TuffieBodyState.EMERGING;
    }

    @Override
    public boolean isInterruptable() {
        return false;
    }

    @Override
    public boolean requiresUpdateEveryTick() {
        return true;
    }

    @Override
    public void start() {
        this.tuffie.getNavigation().stop();
        this.tuffie.setBodyState(TuffieBodyState.BURROWING);
    }

    /**
     * Moves the tuffie to its exit on the first goal tick underground.
     */
    @Override
    public void tick() {
        if (this.movedToExit || this.tuffie.getBodyState() != TuffieBodyState.UNDERGROUND) {
            return;
        }

        // Waiting until the first tick underground lets the hidden state reach clients before the position jumps
        Vec3 exit = this.chooseExit();
        this.tuffie.moveTo(exit.x, exit.y, exit.z, this.tuffie.getYRot(), this.tuffie.getXRot());
        // Send the new position on this tick's tracker pass rather than waiting for the next interval
        this.tuffie.hasImpulse = true;
        this.movedToExit = true;
    }

    /**
     * Clears the burrow and starts the retry delay, so a tuffie that came up where it dug, still far from its villager,
     * doesn't dig again at once.
     */
    @Override
    public void stop() {
        this.movedToExit = false;
        this.nextAttemptGameTime = this.tuffie.level().getGameTime() + RETRY_DELAY.getTicks();
    }

    /**
     * The best exit near the tuffie's villager now, or where it dug if there is none, the villager is gone, or a fight
     * has started.
     */
    private Vec3 chooseExit() {
        // The villager and the fight can both change during the dig, so nothing decided before it holds here
        BaseVillager owner = this.tuffie.getOwner();
        if (owner != null && this.tuffie.getTarget() == null) {
            Vec3 exit = this.findExitNear(owner);
            if (exit != null) {
                return exit;
            }
        }

        // The tuffie blocks ordinary placement where it dug, though a piston or falling block can still bury it
        return this.tuffie.position();
    }

    /**
     * The feet position at the best-ranked spot near the villager where the tuffie can stand, or null if the villager
     * is riding a vehicle or no spot has safe footing.
     */
    @Nullable
    private Vec3 findExitNear(BaseVillager owner) {
        // A vehicle carries the villager off, so no spot beside it stays near it
        if (owner.isPassenger()) {
            return null;
        }

        Vec3 ownerFacing = Vec3.directionFromRotation(0.0F, owner.getVisualRotationYInDegrees());
        BlockPos ownerPosition = owner.blockPosition();
        for (BurrowArrivalRanking.Offset offset : BurrowArrivalRanking.rankOffsets(ownerFacing.x, ownerFacing.z)) {
            Vec3 exit = this.findStandingPositionIn(ownerPosition.offset(offset.x(), offset.y(), offset.z()));
            if (exit != null) {
                return exit;
            }
        }
        return null;
    }

    /**
     * The tuffie's feet position on a floor in or below the block, or null if the floor is missing, the position
     * is outside the world border, the block is unsafe for this entity type, a block or solid entity obstructs it, or
     * entities don't tick there.
     */
    @Nullable
    private Vec3 findStandingPositionIn(BlockPos position) {
        ServerLevel level = (ServerLevel) this.tuffie.level();
        // Check before reading a block, which would load a missing chunk. In a loaded chunk that doesn't tick, the
        // tuffie would stay hidden underground.
        if (!level.isPositionEntityTicking(position)) {
            return null;
        }

        Vec3 feet = DismountHelper.findSafeDismountLocation(this.tuffie.getType(), level, position, true);
        if (feet == null) {
            return null;
        }

        // Clear terrain alone doesn't rule out a solid entity such as a boat
        if (!level.noCollision(this.tuffie, this.tuffie.getType().getDimensions().makeBoundingBox(feet))) {
            return null;
        }
        return feet;
    }

}
