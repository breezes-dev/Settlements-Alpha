package dev.breezes.settlements.application.ai.situational;

import dev.breezes.settlements.application.ai.execution.InteractionCategory;
import dev.breezes.settlements.domain.ai.situational.SituationalAdmissionMode;
import dev.breezes.settlements.domain.ai.situational.SituationalTier;
import dev.breezes.settlements.domain.time.ClockTicks;
import net.minecraft.world.entity.schedule.Activity;

import javax.annotation.Nullable;
import java.util.Optional;

/**
 * Declares when a situational action is warranted, how it competes with the villager's other work, and which
 * activities permit it to run.
 * <p>
 * Implementations hold no mutable state, since one instance serves every villager. Ranking only compares
 * observations: evaluating a rule never consumes its trigger, constructs a behavior, rescans the world, searches
 * paths, or writes demand for the sake of ranking an opportunity. It may change state the rule owns, such as clearing a
 * disproven target memory or posting or withdrawing the rule's own demand. A rule's waits are declared by
 * {@link #cadence()}, not checked in its trigger.
 */
public interface SituationalRule {

    /**
     * This rule's fixed tier.
     */
    SituationalTier tier();

    /**
     * Whether this rule is considered only while the villager has free time, or may also displace work in progress.
     */
    SituationalAdmissionMode admissionMode();

    /**
     * The shortest time between ticks that evaluate this rule's trigger for one villager.
     */
    ClockTicks probeInterval();

    /**
     * The waits this rule imposes on itself after the behavior it requests has had an effect, run, or failed attempt.
     * A rule that imposes none returns {@link SituationalCadence#NONE}.
     */
    SituationalCadence cadence();

    /**
     * The interaction category in which a run this rule admits holds its selected target exclusively, or empty when the
     * rule's runs take no claim. A rule that declares a category must skip targets another run holds in it.
     */
    default Optional<InteractionCategory> claimCategory() {
        return Optional.empty();
    }

    /**
     * Whether this rule permits its action to start or remain active during the given activity.
     *
     * @param activity active non-core activity, or null when none is active
     */
    boolean isAdmissibleDuring(@Nullable Activity activity);

}
