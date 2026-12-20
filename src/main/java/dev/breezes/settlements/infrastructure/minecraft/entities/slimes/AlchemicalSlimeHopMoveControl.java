package dev.breezes.settlements.infrastructure.minecraft.entities.slimes;

import dev.breezes.settlements.domain.time.ClockTicks;
import dev.breezes.settlements.shared.util.RandomUtil;
import net.minecraft.core.BlockPos;
import net.minecraft.tags.FluidTags;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.control.MoveControl;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.pathfinder.PathType;
import net.minecraft.world.level.pathfinder.WalkNodeEvaluator;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import javax.annotation.Nonnull;
import javax.annotation.Nullable;

/**
 * Moves an {@link AlchemicalSlime} toward its wanted position with hops and short-range blinks. Blinks preserve the
 * navigation path. The slime's movement speed attribute sets its pace independently of the requested speed modifier.
 * On request, the next hop arms the slime's slam, at takeoff or by blinking beside the target at the top of the hop.
 */
public class AlchemicalSlimeHopMoveControl extends MoveControl {

    private static final float MAX_HOP_FORWARD_INPUT = 0.45F;
    // Retune with the movement speed attribute because the same forward input covers more ground at higher speeds.
    private static final float HOP_FORWARD_INPUT_PER_BLOCK = 0.43F;
    private static final double SETTLE_DISTANCE = 0.3D;
    private static final double SETTLE_DISTANCE_SQUARED = SETTLE_DISTANCE * SETTLE_DISTANCE;
    private static final float MAX_YAW_ERROR_TO_HOP_DEGREES = 15.0F;
    private static final ClockTicks MIN_PAUSE_BETWEEN_HOPS = ClockTicks.of(10);
    private static final ClockTicks PAUSE_SPREAD = ClockTicks.of(20);

    private static final double BLINK_CHANCE_PER_HOP = 0.25D;
    private static final double BLINK_CHANCE_PER_TRY_IN_WATER = 0.5D;
    private static final double MIN_BLINK_DISTANCE = 2.0D;
    private static final double MAX_BLINK_DISTANCE = 5.0D;
    // The random-direction blink's minimum stays the ordinary blink minimum because the client takes a shorter move
    // for a hop
    private static final double MAX_RANDOM_DIRECTION_BLINK_DISTANCE = 3.0D;
    private static final int RANDOM_BLINK_DIRECTION_ATTEMPTS = 4;
    private static final int BLINK_LEVELS_ABOVE_FEET = 1;
    private static final int BLINK_LEVELS_BELOW_FEET = 2;
    private static final double MIN_PROGRESS_FOR_UNBLOCKED_HOP = 0.25D;
    private static final double OBSTACLE_BLINK_START_SPREAD = 0.5D;
    private static final double OBSTACLE_BLINK_DISTANCE_STEP = 0.5D;
    // The blink slam lands this far from the target's center: outside its hitbox, and inside melee reach of it
    private static final double SLAM_ARRIVAL_MIN_GAP = 0.6D;
    private static final double SLAM_ARRIVAL_MAX_GAP = 1.0D;
    private static final double SLAM_ARRIVAL_DISTANCE_STEP = 0.2D;

    private final AlchemicalSlime slime;

    /**
     * The slam approach requested for this tick. Set by {@link #requestSlamApproach} and cleared by every tick.
     */
    private SlamApproach requestedSlamApproach = SlamApproach.NONE;

    /**
     * Forward input for the current hop, as a fraction of full input.
     */
    private float hopForwardInput;

    /**
     * Ticks remaining before a hop or swimming blink attempt. Counts down on the ground and in water, even without
     * a move request.
     */
    private int pauseTicksBeforeNextHopOrWaterBlinkTry;

    /**
     * Blink to attempt when the current hop stops rising.
     */
    private PlannedBlink plannedBlink = PlannedBlink.NONE;

    /**
     * Horizontal distance to the wanted position at takeoff. Zero indicates that no hop is being tracked for progress.
     */
    private double hopTakeoffDistanceToWanted;

    /**
     * Whether the last tracked hop made too little progress after starting at least the minimum blink distance from
     * the wanted position. Cleared at the next launch or on a tick without a move request.
     */
    private boolean lastHopBlocked;

    /**
     * World Y of the slime's feet at its most recent takeoff.
     */
    private double hopTakeoffY;

    private enum PlannedBlink {
        NONE,
        ORDINARY,
        PAST_OBSTACLE,
        ONTO_SLAM_TARGET
    }

    /**
     * How the next hop is to slam the target. The wanted position is the target.
     */
    public enum SlamApproach {
        NONE,
        /**
         * The slime arms the slam as it takes off, and may hop in place.
         */
        HOP,
        /**
         * The slime arms the slam as it blinks beside the target at the top of the hop. With no valid arrival the hop
         * stays an ordinary hop that never arms.
         */
        BLINK
    }

    public AlchemicalSlimeHopMoveControl(@Nonnull AlchemicalSlime slime) {
        super(slime);
        this.slime = slime;
    }

    /**
     * Makes the next hop launched this tick a slam of the given approach. Call before the move control's tick, every
     * tick the slam should stay requested; a tick without a request clears it.
     */
    public void requestSlamApproach(@Nonnull SlamApproach approach) {
        this.requestedSlamApproach = approach;
    }

    /**
     * Advances movement by one tick. Each move request lasts one tick. The slime applies forward input only with an
     * active request and outside the horizontal stopping distance, except that a requested slam hop launches at any
     * distance. Existing momentum can carry the slime farther.
     */
    @Override
    public void tick() {
        SlamApproach slamApproach = this.requestedSlamApproach;
        this.requestedSlamApproach = SlamApproach.NONE;

        if (this.mob.onGround()) {
            this.hopForwardInput = 0.0F;
            this.plannedBlink = PlannedBlink.NONE;
            if (this.hopTakeoffDistanceToWanted > 0.0D) {
                // Judge progress at landing so a hop can still succeed after bumping into a step on the way up.
                this.lastHopBlocked = this.hopTakeoffDistanceToWanted >= MIN_BLINK_DISTANCE
                        && this.hopTakeoffDistanceToWanted - this.horizontalDistanceToWanted()
                        < MIN_PROGRESS_FOR_UNBLOCKED_HOP;
                this.hopTakeoffDistanceToWanted = 0.0D;
            }
        }
        if ((this.mob.onGround() || this.mob.isInWater()) && this.pauseTicksBeforeNextHopOrWaterBlinkTry > 0) {
            this.pauseTicksBeforeNextHopOrWaterBlinkTry--;
        }
        if (this.operation != Operation.MOVE_TO) {
            this.hopForwardInput = 0.0F;
            this.plannedBlink = PlannedBlink.NONE;
            this.hopTakeoffDistanceToWanted = 0.0D;
            this.lastHopBlocked = false;
            this.mob.setSpeed(0.0F);
            return;
        }
        this.operation = Operation.WAIT;

        // Use scalar coordinates for steering to avoid creating a vector on every tick.
        double deltaX = this.wantedX - this.mob.getX();
        double deltaZ = this.wantedZ - this.mob.getZ();
        double horizontalDistanceSquared = deltaX * deltaX + deltaZ * deltaZ;
        boolean outsideSettleDistance = horizontalDistanceSquared > SETTLE_DISTANCE_SQUARED;

        // Keep navigation speed set during hop pauses so stuck detection can still time out a blocked path.
        this.mob.setSpeed((float) this.mob.getAttributeValue(Attributes.MOVEMENT_SPEED));

        float yawToTarget = this.mob.getYRot();
        if (outsideSettleDistance) {
            yawToTarget = (float) (Mth.atan2(deltaZ, deltaX) * (180.0D / Math.PI)) - 90.0F;
            float turnedYaw = this.rotlerp(this.mob.getYRot(), yawToTarget, MAX_TURN);
            this.mob.setYRot(turnedYaw);
            this.mob.yHeadRot = turnedYaw;
            this.mob.yBodyRot = turnedYaw;
        }

        if (!this.mob.onGround()) {
            if (this.mob.isInWater() && this.pauseTicksBeforeNextHopOrWaterBlinkTry <= 0
                    && this.tryBlinkWhileSwimming(deltaX, deltaZ, Math.sqrt(horizontalDistanceSquared))) {
                this.hopForwardInput = 0.0F;
                this.hopTakeoffDistanceToWanted = 0.0D;
                this.mob.setZza(0.0F);
                return;
            }
            if (this.plannedBlink != PlannedBlink.NONE && this.mob.getDeltaMovement().y <= 0.0D) {
                PlannedBlink blinkToAttempt = this.plannedBlink;
                // Consume the plan even on failure to avoid searching on every tick of the descent.
                this.plannedBlink = PlannedBlink.NONE;
                double horizontalDistanceToWanted = Math.sqrt(horizontalDistanceSquared);
                boolean blinked = blinkToAttempt == PlannedBlink.ONTO_SLAM_TARGET
                        ? this.tryBlinkOntoSlamTarget(deltaX, deltaZ, horizontalDistanceToWanted)
                        : this.tryBlinkAtTopOfHop(deltaX, deltaZ, horizontalDistanceToWanted,
                        blinkToAttempt == PlannedBlink.PAST_OBSTACLE);
                if (blinked) {
                    this.hopForwardInput = 0.0F;
                    this.hopTakeoffDistanceToWanted = 0.0D;
                    this.mob.setZza(0.0F);
                    return;
                }
            }
            // Apply forward input in liquid even when the slime has no ground to launch a hop from.
            float forwardInputOffGround = this.mob.isInLiquid() ? MAX_HOP_FORWARD_INPUT : this.hopForwardInput;
            this.mob.setZza(outsideSettleDistance ? forwardInputOffGround : 0.0F);
            return;
        }

        this.mob.setZza(0.0F);
        boolean slamHopRequested = slamApproach == SlamApproach.HOP;
        if (!(outsideSettleDistance || slamHopRequested) || this.pauseTicksBeforeNextHopOrWaterBlinkTry > 0) {
            return;
        }
        if (Math.abs(Mth.wrapDegrees(yawToTarget - this.mob.getYRot())) > MAX_YAW_ERROR_TO_HOP_DEGREES) {
            return;
        }

        // Reduce forward input near the destination to limit overshoot.
        double horizontalDistance = Math.sqrt(horizontalDistanceSquared);
        float forwardInputForDistance = (float) horizontalDistance * HOP_FORWARD_INPUT_PER_BLOCK;
        this.hopForwardInput = Math.min(MAX_HOP_FORWARD_INPUT, forwardInputForDistance);
        this.mob.setZza(this.hopForwardInput);
        this.mob.getJumpControl().jump();
        this.slime.playHopSound();
        this.hopTakeoffY = this.mob.getY();
        this.hopTakeoffDistanceToWanted = horizontalDistance;
        boolean mayBlink = horizontalDistance >= MIN_BLINK_DISTANCE && !this.mob.isInLiquid()
                && !this.mob.isPassenger();
        if (slamHopRequested) {
            this.slime.armSlam();
        } else if (mayBlink && slamApproach == SlamApproach.BLINK) {
            this.plannedBlink = PlannedBlink.ONTO_SLAM_TARGET;
        } else if (mayBlink && this.lastHopBlocked) {
            // Give a blocked slime a recovery attempt on this hop regardless of the ordinary blink chance.
            this.plannedBlink = PlannedBlink.PAST_OBSTACLE;
        } else if (mayBlink && RandomUtil.chance(BLINK_CHANCE_PER_HOP)) {
            this.plannedBlink = PlannedBlink.ORDINARY;
        }
        this.lastHopBlocked = false;
        this.startPauseBeforeNextHopOrWaterBlinkTry();
    }

    /**
     * Blinks the slime a short distance in a random horizontal direction, onto the floor at its current level, in clear
     * sight. In water it may arrive at the water's surface. The slime stays put when it is riding, is in lava, or has
     * no valid arrival in any of a few random directions. A blink clears horizontal velocity, any planned blink, and
     * the current hop's progress tracking, so the teleport neither triggers a second blink nor counts as a blocked hop.
     *
     * @return whether the slime blinked
     */
    public boolean tryBlinkInRandomDirection() {
        if (this.mob.isPassenger() || this.mob.isInLava()) {
            return false;
        }
        Vec3 arrival = null;
        // A wall or ledge beside the slime blocks some directions, so try a few before staying put
        for (int attempt = 0; attempt < RANDOM_BLINK_DIRECTION_ATTEMPTS && arrival == null; attempt++) {
            double direction = RandomUtil.RANDOM.nextDouble() * (Math.PI * 2.0D);
            double blinkDistance = MIN_BLINK_DISTANCE
                    + RandomUtil.RANDOM.nextDouble() * (MAX_RANDOM_DIRECTION_BLINK_DISTANCE - MIN_BLINK_DISTANCE);
            arrival = this.findBlinkArrivalAtDistance(blinkDistance, Math.cos(direction), Math.sin(direction), 1.0D,
                    Mth.floor(this.mob.getY()), 0.0D, this.mob.isInWater(), true, this.mob.getY());
        }
        if (arrival == null) {
            return false;
        }
        this.blinkToAndResetHopTracking(arrival);
        return true;
    }

    /**
     * Blinks the slime to the floor center of the given block, whether or not the block is standable, such as a
     * block with no collision that hurts what walks through it. The block must be horizontally between the minimum and
     * maximum blink distance, in clear sight, with room for the slime. The slime stays put when it is riding or in
     * liquid. A successful blink clears the same movement state as {@link #tryBlinkInRandomDirection}.
     *
     * @return whether the slime blinked
     */
    public boolean tryBlinkIntoBlock(@Nonnull BlockPos block) {
        if (this.mob.isPassenger() || this.mob.isInLiquid()) {
            return false;
        }
        Vec3 arrival = Vec3.atBottomCenterOf(block);
        double deltaX = arrival.x - this.mob.getX();
        double deltaZ = arrival.z - this.mob.getZ();
        double horizontalDistanceSquared = deltaX * deltaX + deltaZ * deltaZ;
        if (horizontalDistanceSquared < MIN_BLINK_DISTANCE * MIN_BLINK_DISTANCE
                || horizontalDistanceSquared > MAX_BLINK_DISTANCE * MAX_BLINK_DISTANCE) {
            return false;
        }
        if (!this.mob.level().hasChunksAt(block, block) || !this.hasRoomToDrop(arrival, arrival.y)
                || !this.hasClearSightTo(arrival)) {
            return false;
        }
        this.blinkToAndResetHopTracking(arrival);
        return true;
    }

    private void blinkToAndResetHopTracking(Vec3 arrival) {
        this.slime.blinkTo(arrival);
        // Keep a falling slime's descent, but do not launch a rising one off its new floor
        this.mob.setDeltaMovement(0.0D, Math.min(0.0D, this.mob.getDeltaMovement().y), 0.0D);
        this.mob.setZza(0.0F);
        this.hopForwardInput = 0.0F;
        this.plannedBlink = PlannedBlink.NONE;
        // The teleport is not progress toward the wanted position, so the hop in flight is no longer judged
        this.hopTakeoffDistanceToWanted = 0.0D;
        this.lastHopBlocked = false;
    }

    private double horizontalDistanceToWanted() {
        double deltaX = this.wantedX - this.mob.getX();
        double deltaZ = this.wantedZ - this.mob.getZ();
        return Math.sqrt(deltaX * deltaX + deltaZ * deltaZ);
    }

    private void startPauseBeforeNextHopOrWaterBlinkTry() {
        this.pauseTicksBeforeNextHopOrWaterBlinkTry = MIN_PAUSE_BETWEEN_HOPS.getTicksAsInt()
                + RandomUtil.randomInt(0, PAUSE_SPREAD.getTicksAsInt(), false);
    }

    /**
     * Attempts a blink during a hop. A successful blink clears horizontal velocity and keeps vertical velocity so the
     * slime drops onto the arrival floor.
     *
     * @param mayPassObstacles whether the arrival may lie beyond an obstacle
     * @return whether the slime blinked
     */
    private boolean tryBlinkAtTopOfHop(double deltaX, double deltaZ, double horizontalDistance,
                                       boolean mayPassObstacles) {
        if (horizontalDistance < MIN_BLINK_DISTANCE || this.mob.isInLiquid() || this.mob.isPassenger()) {
            return false;
        }
        // Measure the hop's rise from takeoff so the arrival clears its own floor by the same amount.
        int takeoffBlockY = Mth.floor(this.hopTakeoffY);
        double heightAboveFloor = Math.max(0.0D, this.mob.getY() - this.hopTakeoffY);
        Vec3 arrival = mayPassObstacles
                ? this.findBlinkArrivalPastObstacle(deltaX, deltaZ, horizontalDistance, takeoffBlockY, heightAboveFloor)
                : this.findBlinkArrivalInSight(deltaX, deltaZ, horizontalDistance, takeoffBlockY, heightAboveFloor,
                false);
        if (arrival == null) {
            return false;
        }
        this.slime.blinkTo(arrival);
        this.mob.setDeltaMovement(0.0D, this.mob.getDeltaMovement().y, 0.0D);
        return true;
    }

    /**
     * Attempts a blink during a hop onto a spot beside the wanted position, which is the slam target. The arrival is as
     * close to the target as the search allows, on land and in clear sight. A successful blink clears horizontal
     * velocity, keeps vertical velocity so the slime drops onto the arrival floor, and arms the slam.
     *
     * @return whether the slime blinked
     */
    private boolean tryBlinkOntoSlamTarget(double deltaX, double deltaZ, double horizontalDistance) {
        if (horizontalDistance < MIN_BLINK_DISTANCE || this.mob.isInLiquid() || this.mob.isPassenger()) {
            return false;
        }
        int takeoffBlockY = Mth.floor(this.hopTakeoffY);
        double heightAboveFloor = Math.max(0.0D, this.mob.getY() - this.hopTakeoffY);
        double farthestBlinkDistance = Math.min(MAX_BLINK_DISTANCE, horizontalDistance - SLAM_ARRIVAL_MIN_GAP);
        double nearestBlinkDistance = Math.max(MIN_BLINK_DISTANCE, horizontalDistance - SLAM_ARRIVAL_MAX_GAP);
        if (farthestBlinkDistance < nearestBlinkDistance) {
            return false;
        }
        // Count whole steps so float drift cannot skip the nearest distance
        int stepCount = (int) ((farthestBlinkDistance - nearestBlinkDistance) / SLAM_ARRIVAL_DISTANCE_STEP);
        for (int step = 0; step <= stepCount; step++) {
            double blinkDistance = farthestBlinkDistance - step * SLAM_ARRIVAL_DISTANCE_STEP;
            Vec3 arrival = this.findBlinkArrivalAtDistance(blinkDistance, deltaX, deltaZ, horizontalDistance,
                    takeoffBlockY, heightAboveFloor, false, true, this.wantedY);
            if (arrival == null) {
                continue;
            }
            this.slime.blinkTo(arrival);
            // After the blink, so the puff sounds where the slime reappears
            this.slime.armSlam();
            this.mob.setDeltaMovement(0.0D, this.mob.getDeltaMovement().y, 0.0D);
            return true;
        }
        return false;
    }

    /**
     * Attempts a swimming blink after the pause has elapsed. An attempt restarts the pause, even if it fails, except
     * when the slime is riding or the wanted position is closer than the minimum blink distance. A successful blink
     * clears horizontal velocity and can arrive on land or at the water's surface.
     *
     * @return whether the slime blinked
     */
    private boolean tryBlinkWhileSwimming(double deltaX, double deltaZ, double horizontalDistance) {
        if (horizontalDistance < MIN_BLINK_DISTANCE || this.mob.isPassenger()) {
            return false;
        }
        this.startPauseBeforeNextHopOrWaterBlinkTry();
        if (!RandomUtil.chance(BLINK_CHANCE_PER_TRY_IN_WATER)) {
            return false;
        }
        int currentBlockY = Mth.floor(this.mob.getY());
        Vec3 arrival = this.findBlinkArrivalInSight(deltaX, deltaZ, horizontalDistance, currentBlockY, 0.0D, true);
        if (arrival == null) {
            return false;
        }
        this.slime.blinkTo(arrival);
        this.mob.setDeltaMovement(0.0D, this.mob.getDeltaMovement().y, 0.0D);
        return true;
    }

    /**
     * Returns an arrival in clear sight at one randomly sampled distance toward the wanted position, or null if that
     * sample has no valid arrival. The sample stays within blink range and ends at or before the wanted position.
     *
     * @param searchCenterBlockY the block level the vertical search window surrounds
     * @param heightAboveFloor   how far above a standable floor the slime arrives
     * @param mayArriveOnWater   whether the slime may arrive at the water's surface
     */
    @Nullable
    private Vec3 findBlinkArrivalInSight(double deltaX, double deltaZ, double horizontalDistance,
                                         int searchCenterBlockY, double heightAboveFloor, boolean mayArriveOnWater) {
        double maxBlinkDistance = Math.min(MAX_BLINK_DISTANCE, horizontalDistance);
        double sampledBlinkDistance = MIN_BLINK_DISTANCE
                + RandomUtil.RANDOM.nextDouble() * (maxBlinkDistance - MIN_BLINK_DISTANCE);
        return this.findBlinkArrivalAtDistance(sampledBlinkDistance, deltaX, deltaZ, horizontalDistance,
                searchCenterBlockY, heightAboveFloor, mayArriveOnWater, true, this.wantedY);
    }

    /**
     * Returns a valid land arrival at the nearest sampled horizontal distance toward the wanted position, or null if
     * every sample fails. The arrival may lie beyond an obstacle. Samples stay within blink range and end at or before
     * the wanted position.
     *
     * @param searchCenterBlockY the block level the vertical search window surrounds
     * @param heightAboveFloor   how far above a standable floor the slime arrives
     */
    @Nullable
    private Vec3 findBlinkArrivalPastObstacle(double deltaX, double deltaZ, double horizontalDistance,
                                              int searchCenterBlockY, double heightAboveFloor) {
        double maxBlinkDistance = Math.min(MAX_BLINK_DISTANCE, horizontalDistance);
        // Vary the sample positions across attempts. Clamp the start to leave a candidate near the minimum blink range.
        double firstBlinkDistance = Math.min(maxBlinkDistance,
                MIN_BLINK_DISTANCE + RandomUtil.RANDOM.nextDouble() * OBSTACLE_BLINK_START_SPREAD);
        for (double blinkDistance = firstBlinkDistance; blinkDistance <= maxBlinkDistance;
             blinkDistance += OBSTACLE_BLINK_DISTANCE_STEP) {
            Vec3 arrival = this.findBlinkArrivalAtDistance(blinkDistance, deltaX, deltaZ, horizontalDistance,
                    searchCenterBlockY, heightAboveFloor, false, false, this.wantedY);
            if (arrival != null) {
                return arrival;
            }
        }
        return null;
    }

    /**
     * Returns the arrival at the given horizontal distance toward the wanted position, or null if no candidate is
     * valid. Chooses the valid feet block closest to the preferred Y, favoring the higher block on ties. An arrival
     * must have room for the slime from the landing surface up to its arrival height and fit within the world border.
     *
     * @param horizontalDistance the positive length in blocks of the horizontal offset (deltaX, deltaZ)
     * @param searchCenterBlockY the block level the vertical search window surrounds
     * @param heightAboveFloor   how far above a standable floor the slime arrives
     * @param mayArriveOnWater   whether the slime may arrive at the water's surface
     * @param requireClearSight  whether the ray between the current and arrival eye positions must be clear
     * @param preferredY         the height the chosen feet block should be closest to
     */
    @Nullable
    private Vec3 findBlinkArrivalAtDistance(double blinkDistance, double deltaX, double deltaZ,
                                            double horizontalDistance, int searchCenterBlockY, double heightAboveFloor,
                                            boolean mayArriveOnWater, boolean requireClearSight,
                                            double preferredY) {
        double arrivalX = this.mob.getX() + deltaX / horizontalDistance * blinkDistance;
        double arrivalZ = this.mob.getZ() + deltaZ / horizontalDistance * blinkDistance;
        BlockPos column = BlockPos.containing(arrivalX, this.mob.getY(), arrivalZ);
        Level level = this.mob.level();

        // Require loaded chunks along the sight ray and around the arrival, where path types depend on nearby blocks.
        BlockPos current = this.mob.blockPosition();
        if (!level.hasChunksAt(Math.min(current.getX(), column.getX()) - 1, Math.min(current.getZ(), column.getZ()) - 1,
                Math.max(current.getX(), column.getX()) + 1, Math.max(current.getZ(), column.getZ()) + 1)) {
            return null;
        }

        Vec3 arrival = null;
        double nearestHeightError = Double.MAX_VALUE;
        int highestBlockY = searchCenterBlockY + BLINK_LEVELS_ABOVE_FEET;
        int lowestBlockY = searchCenterBlockY - BLINK_LEVELS_BELOW_FEET;
        for (int y = highestBlockY; y >= lowestBlockY; y--) {
            double heightError = Math.abs(y - preferredY);
            if (heightError >= nearestHeightError) {
                continue;
            }
            BlockPos feetBlock = new BlockPos(column.getX(), y, column.getZ());
            double floorFeetY;
            double arrivalHeightAboveFloor = heightAboveFloor;
            if (this.canStandAt(feetBlock)) {
                // Use lower surfaces, such as bottom slabs, to avoid a gap below the feet. Shapes that protrude into
                // the feet block stay in the clearance check so they can block an arrival.
                floorFeetY = Math.min(y, WalkNodeEvaluator.getFloorLevel(level, feetBlock));
            } else if (mayArriveOnWater && this.isWaterSurface(feetBlock)) {
                // Put the slime's feet at the surface to match the height it swims up to.
                floorFeetY = y + level.getFluidState(feetBlock).getHeight(level, feetBlock);
                arrivalHeightAboveFloor = 0.0D;
            } else {
                continue;
            }
            Vec3 candidate = new Vec3(arrivalX, floorFeetY + arrivalHeightAboveFloor, arrivalZ);
            if (this.hasRoomToDrop(candidate, floorFeetY) && (!requireClearSight || this.hasClearSightTo(candidate))) {
                arrival = candidate;
                nearestHeightError = heightError;
            }
        }
        return arrival;
    }

    private boolean canStandAt(BlockPos feetBlock) {
        if (WalkNodeEvaluator.getPathTypeStatic(this.mob, feetBlock) != PathType.WALKABLE) {
            return false;
        }
        return !(this.mob.level().getBlockState(feetBlock.below()).getBlock() instanceof LeavesBlock);
    }

    private boolean isWaterSurface(BlockPos feetBlock) {
        Level level = this.mob.level();
        // Exclude bubble columns to avoid a forced vertical current at the arrival.
        return level.getFluidState(feetBlock).is(FluidTags.WATER)
                && !level.getBlockState(feetBlock).is(Blocks.BUBBLE_COLUMN)
                && !level.getFluidState(feetBlock.above()).is(FluidTags.WATER);
    }

    private boolean hasRoomToDrop(Vec3 arrival, double floorFeetY) {
        Vec3 shiftToFloor = new Vec3(arrival.x - this.mob.getX(), floorFeetY - this.mob.getY(),
                arrival.z - this.mob.getZ());
        double dropHeight = arrival.y - floorFeetY;
        // Check the full descent so an open arrival above an obstruction is rejected.
        AABB droppedBox = this.mob.getBoundingBox().move(shiftToFloor).expandTowards(0.0D, dropHeight, 0.0D);
        // Check the swept box against the border explicitly because vanilla tests proximity at the current position.
        return this.mob.level().getWorldBorder().isWithinBounds(droppedBox)
                && this.mob.level().noCollision(this.mob, droppedBox);
    }

    private boolean hasClearSightTo(Vec3 arrival) {
        Vec3 eyes = this.mob.getEyePosition();
        Vec3 arrivalEyes = eyes.add(arrival.subtract(this.mob.position()));
        ClipContext context = new ClipContext(eyes, arrivalEyes, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE,
                this.mob);
        return this.mob.level().clip(context).getType() == HitResult.Type.MISS;
    }

}
