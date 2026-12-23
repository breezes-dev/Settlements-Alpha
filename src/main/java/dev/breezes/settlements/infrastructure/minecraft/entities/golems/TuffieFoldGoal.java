package dev.breezes.settlements.infrastructure.minecraft.entities.golems;

import dev.breezes.settlements.domain.animal.golem.TuffieBodyState;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.BooleanOp;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

import javax.annotation.Nonnull;
import javax.annotation.Nullable;
import java.util.EnumSet;

/**
 * A goal that folds a settled tuffie at night and keeps it folded past dawn.
 */
class TuffieFoldGoal extends Goal {

    private final Tuffie tuffie;

    /**
     * The center chosen for a new fold, or null if no center has been found. Unused when resuming a saved fold.
     */
    @Nullable
    private Vec3 foldPosition;

    TuffieFoldGoal(@Nonnull Tuffie tuffie) {
        this.tuffie = tuffie;
        // Holds movement, looking, and jumping so higher-priority work can interrupt the fold
        this.setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK, Flag.JUMP));
    }

    /**
     * Returns whether a non-riding tuffie can resume a saved fold or start a new one. A new fold requires night,
     * no target, and a settled position with room to center on the block.
     */
    @Override
    public boolean canUse() {
        TuffieBodyState bodyState = this.tuffie.getBodyState();
        // A tuffie loads folded with no goal holding its fold yet
        if (bodyState == TuffieBodyState.FOLDED) {
            return this.canContinueToUse();
        }

        // Fixed-time dimensions have no night, so a tuffie there never starts a fold
        if (bodyState != TuffieBodyState.ACTIVE
                || this.tuffie.getTarget() != null
                || this.tuffie.isPassenger()
                || !this.tuffie.level().isNight()
                || !this.isSettled()) {
            return false;
        }

        // On stairs or a ledge the tuffie stays upright, until a stroll ends on a block it can center on
        this.foldPosition = this.findFoldPosition();
        return this.foldPosition != null;
    }

    @Override
    public boolean canContinueToUse() {
        TuffieBodyState bodyState = this.tuffie.getBodyState();
        return (bodyState == TuffieBodyState.FOLDING || bodyState == TuffieBodyState.FOLDED)
                && !this.tuffie.isPassenger();
    }

    /**
     * Holds the tuffie's fold. A new fold first squares the tuffie's facing with the block grid and centers it on its
     * block.
     */
    @Override
    public void start() {
        this.tuffie.setFoldHeld(true);
        if (this.tuffie.getBodyState() == TuffieBodyState.FOLDED) {
            return;
        }

        this.tuffie.getNavigation().stop();
        // Round the visible body's yaw, so the snap turns the tuffie by at most an eighth of a turn
        float squareYaw = Math.round(this.tuffie.yBodyRot / 90.0F) * 90.0F;
        this.tuffie.moveTo(this.foldPosition.x, this.foldPosition.y, this.foldPosition.z, squareYaw,
                this.tuffie.getXRot());
        this.tuffie.setBodyState(TuffieBodyState.FOLDING);
    }

    @Override
    public void stop() {
        this.tuffie.setFoldHeld(false);
    }

    /**
     * Returns whether the tuffie is on the ground, out of water and lava, and done navigating.
     */
    private boolean isSettled() {
        return this.tuffie.onGround() && this.tuffie.getNavigation().isDone() && !this.tuffie.isInLiquid();
    }

    /**
     * The block center at the tuffie's current height, or null if its box doesn't fit there or lacks support.
     */
    @Nullable
    private Vec3 findFoldPosition() {
        Vec3 position = this.tuffie.position();
        BlockPos block = this.tuffie.blockPosition();
        Vec3 blockCenter = new Vec3(block.getX() + 0.5D, position.y, block.getZ() + 0.5D);
        AABB centeredBox = this.tuffie.getBoundingBox().move(blockCenter.subtract(position));

        // Centering must neither push the tuffie into a wall or a solid entity nor leave it hanging over an edge
        if (!this.tuffie.level().noCollision(this.tuffie, centeredBox) || !this.isFullySupported(centeredBox)) {
            return null;
        }
        return blockCenter;
    }

    /**
     * Returns whether the block under the centered box holds up its whole underside, as a stair or a fence doesn't.
     */
    private boolean isFullySupported(AABB centeredBox) {
        // Check just below the feet, which still meets a dirt path when the tuffie stands half on the taller grass
        AABB layerBelow = new AABB(centeredBox.minX, centeredBox.minY - 0.1D, centeredBox.minZ,
                centeredBox.maxX, centeredBox.minY - 0.09D, centeredBox.maxZ);
        BlockPos floorPosition = BlockPos.containing(layerBelow.getCenter());
        Level level = this.tuffie.level();
        VoxelShape floor = level.getBlockState(floorPosition)
                .getCollisionShape(level, floorPosition, CollisionContext.of(this.tuffie))
                .move(floorPosition.getX(), floorPosition.getY(), floorPosition.getZ());
        return !Shapes.joinIsNotEmpty(Shapes.create(layerBelow), floor, BooleanOp.ONLY_FIRST);
    }

}
