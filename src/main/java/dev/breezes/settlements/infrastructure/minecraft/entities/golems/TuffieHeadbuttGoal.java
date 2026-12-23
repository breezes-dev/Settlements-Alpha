package dev.breezes.settlements.infrastructure.minecraft.entities.golems;

import dev.breezes.settlements.domain.time.ClockTicks;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.goal.Goal;

import javax.annotation.Nonnull;
import java.util.EnumSet;

/**
 * A goal that chases the tuffie's target and attacks with a headbutt. Losing the target during the wind-up or
 * recovery does not cancel the headbutt or its cooldown.
 */
class TuffieHeadbuttGoal extends Goal {

    // Measure both the strike and the end of recovery from the start of the attack_headbutt clip
    static final ClockTicks STRIKE_DELAY = ClockTicks.seconds(0.55);
    static final ClockTicks HEADBUTT_DURATION = ClockTicks.seconds(1.1);

    private static final ClockTicks COOLDOWN = ClockTicks.seconds(1);
    private static final ClockTicks CHASE_REPATH_INTERVAL = ClockTicks.of(10);

    private final Tuffie tuffie;
    private final double chaseSpeedModifier;

    private boolean headbutting;

    /**
     * The game time the running headbutt started, meaningful only while headbutting.
     */
    private long headbuttStartGameTime;

    /**
     * The game time before which the tuffie doesn't start another headbutt.
     */
    private long nextHeadbuttGameTime;

    private int ticksUntilChaseRepath;

    TuffieHeadbuttGoal(@Nonnull Tuffie tuffie, double chaseSpeedModifier) {
        this.tuffie = tuffie;
        this.chaseSpeedModifier = chaseSpeedModifier;
        this.setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK));
    }

    /**
     * Returns whether the tuffie has a live target, regardless of its body state.
     */
    @Override
    public boolean canUse() {
        return this.hasLiveTarget();
    }

    @Override
    public boolean canContinueToUse() {
        return this.headbutting || this.hasLiveTarget();
    }

    /**
     * Returns true so the strike can land even on a tick between full goal updates.
     */
    @Override
    public boolean requiresUpdateEveryTick() {
        return true;
    }

    @Override
    public void start() {
        this.ticksUntilChaseRepath = 0;
    }

    @Override
    public void stop() {
        if (this.headbutting) {
            this.nextHeadbuttGameTime = this.tuffie.level().getGameTime() + COOLDOWN.getTicks();
        }
        this.headbutting = false;
        this.tuffie.getNavigation().stop();
    }

    /**
     * Tracks the target and advances any headbutt in progress. The tuffie can look at the target in any body state,
     * but can chase, start a headbutt, or strike only while free to move. The wind-up requires melee reach and a
     * clear line of sight. The strike lands only if the target is still alive, in reach, and in sight.
     */
    @Override
    public void tick() {
        LivingEntity target = this.tuffie.getTarget();
        if (target != null) {
            this.tuffie.getLookControl().setLookAt(target, 30.0F, 30.0F);
        }

        long gameTime = this.tuffie.level().getGameTime();
        if (this.headbutting) {
            if (target != null) {
                // The strike knocks the target along this yaw, which looking alone doesn't turn while standing still
                this.tuffie.lookAt(target, 30.0F, 30.0F);
            }
            this.tickHeadbutt(target, gameTime - this.headbuttStartGameTime, gameTime);
            return;
        }

        if (target == null) {
            return;
        }
        if (!this.tuffie.getBodyState().allowsMovement()) {
            this.stopChasing();
            return;
        }

        boolean inReach = this.tuffie.isWithinMeleeAttackRange(target)
                && this.tuffie.getSensing().hasLineOfSight(target);
        if (inReach && gameTime >= this.nextHeadbuttGameTime) {
            this.startHeadbutt(gameTime);
            return;
        }
        this.chase(target, inReach);
    }

    private void startHeadbutt(long gameTime) {
        this.stopChasing();
        this.headbutting = true;
        this.headbuttStartGameTime = gameTime;
        this.tuffie.level().broadcastEntityEvent(this.tuffie, Tuffie.HEADBUTT_EVENT_ID);
    }

    private void tickHeadbutt(LivingEntity target, long ticksSinceStart, long gameTime) {
        if (ticksSinceStart == STRIKE_DELAY.getTicks()) {
            this.strike(target);
        }
        if (ticksSinceStart >= HEADBUTT_DURATION.getTicks()) {
            this.headbutting = false;
            this.nextHeadbuttGameTime = gameTime + COOLDOWN.getTicks();
        }
    }

    private void strike(LivingEntity target) {
        if (target == null || !target.isAlive() || !this.tuffie.getBodyState().allowsMovement()) {
            return;
        }

        if (this.tuffie.isWithinMeleeAttackRange(target) && this.tuffie.getSensing().hasLineOfSight(target)) {
            this.tuffie.doHurtTarget(target);
        }
    }

    /**
     * Walks toward the target, repathing on an interval. Holds still while in reach during the cooldown.
     */
    private void chase(LivingEntity target, boolean inReach) {
        if (inReach) {
            this.stopChasing();
            return;
        }

        // Keep to the interval even with no path left, or an unreachable target would cost a path search every tick
        if (--this.ticksUntilChaseRepath <= 0) {
            this.ticksUntilChaseRepath = CHASE_REPATH_INTERVAL.getTicksAsInt();
            this.tuffie.getNavigation().moveTo(target, this.chaseSpeedModifier);
        }
    }

    /**
     * Stops walking, and lets the next chase find its path at once.
     */
    private void stopChasing() {
        this.tuffie.getNavigation().stop();
        this.ticksUntilChaseRepath = 0;
    }

    private boolean hasLiveTarget() {
        LivingEntity target = this.tuffie.getTarget();
        return target != null && target.isAlive();
    }

}
