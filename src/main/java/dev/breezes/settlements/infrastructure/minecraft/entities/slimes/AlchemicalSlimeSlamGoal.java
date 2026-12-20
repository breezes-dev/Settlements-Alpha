package dev.breezes.settlements.infrastructure.minecraft.entities.slimes;

import dev.breezes.settlements.domain.time.ClockTicks;
import dev.breezes.settlements.infrastructure.minecraft.entities.slimes.AlchemicalSlimeHopMoveControl.SlamApproach;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.goal.Goal;

import javax.annotation.Nonnull;
import java.util.EnumSet;

/**
 * Chases the slime's target, then slams onto it. A slam hop starts within hop range. A blink slam starts from farther
 * out, up to blink range. A slam needs the target in sight and the slime on dry ground, and waits out a cooldown that
 * begins when the slime deflates. In water the slime only chases. The goal deflates the slime when it stops.
 */
public class AlchemicalSlimeSlamGoal extends Goal {

    private static final double CHASE_SPEED_MODIFIER = 1.0D;
    private static final ClockTicks CHASE_REPATH_INTERVAL = ClockTicks.of(10);
    private static final float LOOK_SPEED_DEGREES_PER_TICK = 30.0F;
    private static final ClockTicks SLAM_COOLDOWN = ClockTicks.of(20);
    private static final double HOP_SLAM_RANGE = 2.0D;
    private static final double HOP_SLAM_RANGE_SQUARED = HOP_SLAM_RANGE * HOP_SLAM_RANGE;
    private static final double BLINK_SLAM_RANGE = 5.0D;
    private static final double BLINK_SLAM_RANGE_SQUARED = BLINK_SLAM_RANGE * BLINK_SLAM_RANGE;

    private final AlchemicalSlime slime;

    private int slamCooldownTicksRemaining;
    private int ticksUntilChaseRepath;

    /**
     * Whether the slime was puffed on the previous tick, to notice the moment it deflates.
     */
    private boolean wasPuffed;

    public AlchemicalSlimeSlamGoal(@Nonnull AlchemicalSlime slime) {
        this.slime = slime;
        this.setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK));
    }

    @Override
    public boolean canUse() {
        LivingEntity target = this.slime.getTarget();
        return target != null && target.isAlive();
    }

    /**
     * Ticks every game tick so the wanted position and the slam request, which last one tick, never lapse.
     */
    @Override
    public boolean requiresUpdateEveryTick() {
        return true;
    }

    @Override
    public void start() {
        this.ticksUntilChaseRepath = 0;
        this.wasPuffed = false;
    }

    @Override
    public void stop() {
        this.slime.cancelSlam();
        this.slime.getNavigation().stop();
    }

    @Override
    public void tick() {
        LivingEntity target = this.slime.getTarget();
        if (target == null) {
            return;
        }

        this.slime.getLookControl().setLookAt(target, LOOK_SPEED_DEGREES_PER_TICK, LOOK_SPEED_DEGREES_PER_TICK);
        this.updateCooldown();

        // A slam in flight keeps its aim on the target until it lands and deflates
        if (this.slime.isPuffed()) {
            this.aimAt(target);
            return;
        }

        boolean mayStartSlam = this.slamCooldownTicksRemaining == 0 && this.slime.onGround()
                && !this.slime.isInWater() && this.slime.getSensing().hasLineOfSight(target);
        if (mayStartSlam) {
            double distanceSquared = this.slime.distanceToSqr(target);
            if (distanceSquared <= HOP_SLAM_RANGE_SQUARED) {
                this.requestSlam(target, SlamApproach.HOP);
                return;
            }
            if (distanceSquared <= BLINK_SLAM_RANGE_SQUARED) {
                this.requestSlam(target, SlamApproach.BLINK);
                return;
            }
        }
        this.chase(target);
    }

    private void updateCooldown() {
        boolean puffed = this.slime.isPuffed();
        if (this.wasPuffed && !puffed) {
            this.slamCooldownTicksRemaining = SLAM_COOLDOWN.getTicksAsInt();
        } else if (this.slamCooldownTicksRemaining > 0) {
            this.slamCooldownTicksRemaining--;
        }
        this.wasPuffed = puffed;
    }

    /**
     * Drives the move control at the target's position, bypassing the navigation, whose path would overwrite the
     * wanted position with the target's block center.
     */
    private void requestSlam(LivingEntity target, SlamApproach approach) {
        this.slime.getNavigation().stop();
        this.aimAt(target);
        this.slime.getHopMoveControl().requestSlamApproach(approach);
    }

    private void chase(LivingEntity target) {
        // A chase hop keeps the path it took off on; a slam hop has none, so it keeps aiming at the target itself
        if (!this.slime.onGround() && !this.slime.isInLiquid()) {
            if (this.slime.getNavigation().isDone()) {
                this.aimAt(target);
            }
            return;
        }

        // Close in, keep hopping at the target while the slam recovers, without allocating a path every tick
        if (this.slime.distanceToSqr(target) <= HOP_SLAM_RANGE_SQUARED) {
            this.slime.getNavigation().stop();
            this.aimAt(target);
            return;
        }

        if (this.slime.getNavigation().isDone() || --this.ticksUntilChaseRepath <= 0) {
            this.ticksUntilChaseRepath = CHASE_REPATH_INTERVAL.getTicksAsInt();
            this.slime.getNavigation().moveTo(target, CHASE_SPEED_MODIFIER);
        }
    }

    private void aimAt(LivingEntity target) {
        this.slime.getHopMoveControl().setWantedPosition(target.getX(), target.getY(), target.getZ(),
                CHASE_SPEED_MODIFIER);
    }

}
