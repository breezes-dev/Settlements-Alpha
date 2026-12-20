package dev.breezes.settlements.infrastructure.minecraft.entities.slimes;

import dev.breezes.settlements.domain.time.ClockTicks;
import dev.breezes.settlements.domain.world.blocks.BlockMatchers;
import net.minecraft.core.BlockPos;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.ai.goal.MoveToBlockGoal;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.SweetBerryBushBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.gameevent.GameEvent;
import net.neoforged.neoforge.event.EventHooks;

import javax.annotation.Nonnull;

/**
 * Finds a ripe sweet berry bush on vanilla's slow, randomly spaced block search, blinks into it when in blink range
 * and clear sight (otherwise hops in), and takes its berries after a pause. Eating sets the bush to age 1, where
 * picking leaves it, and drops nothing. The slime puffs slightly, then heals and blinks out, still puffed, and
 * deflates after a moment. The goal does not start where mob griefing is disallowed, while the
 * slime is puffed, riding, or in liquid, or within a cooldown after a theft. The cooldown is not saved.
 */
public class AlchemicalSlimeBerryStealingGoal extends MoveToBlockGoal {

    private static final double SPEED_MODIFIER = 1.0D;
    private static final int SEARCH_RANGE = 8;
    private static final int VERTICAL_SEARCH_RANGE = 1;
    private static final ClockTicks PAUSE_BEFORE_EATING = ClockTicks.seconds(1);
    private static final ClockTicks THEFT_COOLDOWN = ClockTicks.minutes(3);
    private static final int BLINK_OUT_ATTEMPT_LIMIT = 10;
    private static final ClockTicks PUFF_HOLD_BEFORE_HEALING = ClockTicks.of(10);
    private static final ClockTicks PUFF_HOLD_AFTER_BLINK = ClockTicks.of(15);
    // Outlasts the pause, the blink-out attempts, and the hold, so a goal stopped midway still deflates the slime
    private static final ClockTicks EATING_PUFF_SAFETY_TIMEOUT = ClockTicks.seconds(2);
    private static final float HEAL_FRACTION_OF_MAX_HEALTH = 0.5F;

    private final AlchemicalSlime slime;

    /**
     * Game time before which the goal does not start.
     */
    private long nextTheftGameTime;

    private int ticksPausedInBush;
    private boolean hasEaten;
    private boolean hasBlinkedOut;
    private int blinkOutAttemptsRemaining;
    private int ticksSinceBerriesTaken;

    public AlchemicalSlimeBerryStealingGoal(@Nonnull AlchemicalSlime slime) {
        super(slime, SPEED_MODIFIER, SEARCH_RANGE, VERTICAL_SEARCH_RANGE);
        this.slime = slime;
    }

    @Override
    public boolean canUse() {
        Level level = this.slime.level();
        if (!this.isFreeToSteal() || level.getGameTime() < this.nextTheftGameTime
                || !EventHooks.canEntityGrief(level, this.slime)) {
            return false;
        }
        return super.canUse();
    }

    /**
     * Keeps running after the bush is eaten, when the bush stops being a valid target, until the slime has blinked out
     * or run out of attempts.
     */
    @Override
    public boolean canContinueToUse() {
        if (!this.isFreeToSteal()) {
            return false;
        }
        if (this.hasEaten) {
            return !this.hasBlinkedOut && this.blinkOutAttemptsRemaining > 0;
        }
        return super.canContinueToUse();
    }

    @Override
    public void start() {
        super.start();
        this.ticksPausedInBush = 0;
        this.hasEaten = false;
        this.hasBlinkedOut = false;
        this.ticksSinceBerriesTaken = 0;
        this.blinkOutAttemptsRemaining = BLINK_OUT_ATTEMPT_LIMIT;
    }

    @Override
    public void stop() {
        this.slime.getNavigation().stop();
    }

    @Override
    public void tick() {
        if (this.hasEaten) {
            this.finishMeal();
            return;
        }

        // Closer than the minimum blink distance the blink refuses, and the slime hops in
        if (!this.isReachedTarget() && this.slime.onGround()
                && this.slime.getHopMoveControl().tryBlinkIntoBlock(this.blockPos)) {
            this.slime.getNavigation().stop();
        }
        super.tick();

        if (this.isReachedTarget()) {
            this.slime.getNavigation().stop();
            if (++this.ticksPausedInBush >= PAUSE_BEFORE_EATING.getTicksAsInt()) {
                this.eatBerries();
            }
        }
    }

    /**
     * The slime stands in the bush's own block, which has no collision, so the path ends there and not above it.
     */
    @Override
    protected void moveMobToBlock() {
        this.slime.getNavigation().moveTo(this.blockPos.getX() + 0.5D, this.blockPos.getY(),
                this.blockPos.getZ() + 0.5D, SPEED_MODIFIER);
    }

    @Override
    protected BlockPos getMoveToTarget() {
        return this.blockPos;
    }

    @Override
    protected boolean isReachedTarget() {
        return this.slime.blockPosition().equals(this.blockPos);
    }

    @Override
    public boolean shouldRecalculatePath() {
        return !this.isReachedTarget() && super.shouldRecalculatePath();
    }

    @Override
    protected boolean isValidTarget(@Nonnull LevelReader level, @Nonnull BlockPos pos) {
        return BlockMatchers.RIPE_SWEET_BERRY_BUSH.matches(level.getBlockState(pos));
    }

    private boolean isFreeToSteal() {
        return !this.slime.isPuffed() && !this.slime.isPassenger() && !this.slime.isInLiquid();
    }

    private void eatBerries() {
        Level level = this.slime.level();
        BlockState bush = level.getBlockState(this.blockPos);
        if (!this.isValidTarget(level, this.blockPos) || !EventHooks.canEntityGrief(level, this.slime)) {
            return;
        }

        this.slime.playSound(SoundEvents.SWEET_BERRY_BUSH_PICK_BERRIES, 1.0F, 1.0F);
        level.setBlock(this.blockPos, bush.setValue(SweetBerryBushBlock.AGE, 1), Block.UPDATE_CLIENTS);
        level.gameEvent(GameEvent.BLOCK_CHANGE, this.blockPos, GameEvent.Context.of(this.slime));
        this.nextTheftGameTime = level.getGameTime() + THEFT_COOLDOWN.getTicksAsInt();
        this.slime.puffForEating(EATING_PUFF_SAFETY_TIMEOUT);
        this.hasEaten = true;
    }

    private void finishMeal() {
        this.ticksSinceBerriesTaken++;
        int holdTicks = PUFF_HOLD_BEFORE_HEALING.getTicksAsInt();
        if (this.ticksSinceBerriesTaken < holdTicks) {
            return;
        }
        if (this.ticksSinceBerriesTaken == holdTicks) {
            this.slime.heal(this.slime.getMaxHealth() * HEAL_FRACTION_OF_MAX_HEALTH);
            return;
        }
        this.blinkOut();
    }

    private void blinkOut() {
        if (this.slime.getHopMoveControl().tryBlinkInRandomDirection()) {
            this.hasBlinkedOut = true;
        } else {
            this.blinkOutAttemptsRemaining--;
        }
        if (this.hasBlinkedOut || this.blinkOutAttemptsRemaining == 0) {
            this.slime.puffForEating(PUFF_HOLD_AFTER_BLINK);
        }
    }

}
