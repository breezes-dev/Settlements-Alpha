package dev.breezes.settlements.application.ai.situational;

import dev.breezes.settlements.application.ai.execution.BehaviorCadenceFacts;
import dev.breezes.settlements.domain.time.ITickable;
import dev.breezes.settlements.domain.time.Tickable;

import javax.annotation.Nonnull;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/**
 * One villager's probe clock for each situational rule. A clock measures simulation time since its rule's trigger was
 * last evaluated for this villager, so a clock that comes due stays due until the trigger is evaluated.
 * <p>
 * Each clock first comes due on a random tick within the rule's first probe interval, so villagers created together
 * do not probe together.
 * <p>
 * Not thread-safe; use only on the server thread.
 */
public final class SituationalProbeClocks {

    private final List<RuleClock> clocks = new ArrayList<>();
    private final Random staggerRandom;

    /**
     * @param staggerRandom the source each clock's first due tick is drawn from
     */
    public SituationalProbeClocks(@Nonnull Random staggerRandom) {
        this.staggerRandom = staggerRandom;
    }

    /**
     * Advances every given rule's clock by one simulation tick. Call once per server tick.
     */
    public void advanceOneTick(@Nonnull List<? extends SituationalRule> rules) {
        // Registering only while a rule lacks a clock keeps the steady state to one tick per clock
        if (this.clocks.size() < rules.size()) {
            for (int i = 0; i < rules.size(); i++) {
                this.clockOf(rules.get(i));
            }
        }

        for (int i = 0; i < this.clocks.size(); i++) {
            RuleClock ruleClock = this.clocks.get(i);
            ruleClock.clock.tick(1);
            ruleClock.probedThisTick = false;
        }
    }

    /**
     * Returns whether the rule's probe interval has elapsed since its trigger was last evaluated.
     */
    public boolean isDue(@Nonnull SituationalRule rule) {
        return this.clockOf(rule).clock.isComplete();
    }

    /**
     * Admits a due probe or another invocation of the same intention rule on this tick when no cadence wait applies.
     * Only the first admitted probe restarts the clock.
     */
    boolean tryStartProbe(@Nonnull SituationalRule rule, @Nonnull BehaviorCadenceFacts cadenceFacts, long gameTime) {
        RuleClock ruleClock = this.clockOf(rule);
        boolean alreadyProbed = rule instanceof IntentionSituationalRule && ruleClock.probedThisTick;
        if ((!alreadyProbed && !ruleClock.clock.isComplete()) || rule.cadence().isWaiting(cadenceFacts, gameTime)) {
            return false;
        }

        if (!alreadyProbed) {
            ruleClock.clock.reset();
            ruleClock.probedThisTick = true;
        }
        return true;
    }

    private RuleClock clockOf(SituationalRule rule) {
        // At most one clock per rule and a handful of rules, so scanning beats a map's hashing and boxing.
        for (int i = 0; i < this.clocks.size(); i++) {
            RuleClock candidate = this.clocks.get(i);
            if (candidate.rule == rule) {
                return candidate;
            }
        }

        RuleClock created = new RuleClock(rule, Tickable.staggered(rule.probeInterval(), this.staggerRandom));
        this.clocks.add(created);
        return created;
    }

    private static final class RuleClock {

        private final SituationalRule rule;
        private final ITickable clock;
        private boolean probedThisTick;

        private RuleClock(SituationalRule rule, ITickable clock) {
            this.rule = rule;
            this.clock = clock;
        }

    }

}
