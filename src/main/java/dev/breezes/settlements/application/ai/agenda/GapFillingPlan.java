package dev.breezes.settlements.application.ai.agenda;

import dev.breezes.settlements.domain.ai.catalog.IBehaviorCatalog;
import dev.breezes.settlements.domain.ai.planning.AgendaGapFilling;
import dev.breezes.settlements.domain.ai.planning.AgendaGapFillingMode;
import dev.breezes.settlements.domain.ai.planning.invocation.AgendaInvocation;
import dev.breezes.settlements.domain.ai.planning.invocation.AmbientInvocation;
import dev.breezes.settlements.domain.ai.planning.invocation.BehaviorInvocation;
import lombok.AccessLevel;
import lombok.AllArgsConstructor;

import javax.annotation.Nonnull;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * One block's gap filling with each entry's fit requirement and weight resolved to primitives, so evaluating filler
 * never consults the catalog. Immutable.
 */
@AllArgsConstructor(access = AccessLevel.PRIVATE)
final class GapFillingPlan {

    /**
     * Fit requirement of an entry whose behavior has no catalog descriptor: none, so the entry is still offered and its
     * failed start is reported like any other.
     */
    private static final long NO_FIT_REQUIREMENT_TICKS = 0;

    private static final GapFillingPlan AMBIENT_ONLY =
            new GapFillingPlan(AgendaGapFillingMode.AMBIENT, new AgendaInvocation[0], new long[0], new int[0]);

    private final AgendaGapFillingMode mode;
    private final AgendaInvocation[] entries;
    private final long[] fitRequirementTicks;
    private final int[] weights;

    /**
     * Resolves the filling's entries against the catalog once, at install.
     */
    static GapFillingPlan resolve(@Nonnull AgendaGapFilling gapFilling, @Nonnull IBehaviorCatalog catalog) {
        return switch (gapFilling) {
            case AgendaGapFilling.AmbientFilling ignored -> AMBIENT_ONLY;
            case AgendaGapFilling.RepeatSequenceFilling repeat -> {
                int[] equalWeights = new int[repeat.sequence().size()];
                Arrays.fill(equalWeights, 1);
                yield resolveEntries(repeat.mode(), repeat.sequence(), equalWeights, catalog);
            }
            case AgendaGapFilling.WeightedRandomFilling weighted -> {
                List<AgendaGapFilling.WeightedFillingChoice> choices = weighted.choices();
                int[] choiceWeights = new int[choices.size()];
                List<AgendaInvocation> invocations = new ArrayList<>(choices.size());
                for (int index = 0; index < choiceWeights.length; index++) {
                    choiceWeights[index] = choices.get(index).weight();
                    invocations.add(choices.get(index).invocation());
                }
                yield resolveEntries(weighted.mode(), invocations, choiceWeights, catalog);
            }
        };
    }

    AgendaGapFillingMode mode() {
        return this.mode;
    }

    int entryCount() {
        return this.entries.length;
    }

    AgendaInvocation entry(int entryIndex) {
        return this.entries[entryIndex];
    }

    /**
     * Returns the simulation ticks an ambient entry lasts, or the estimated ticks a behavior entry needs, which
     * compare directly against remaining civil ticks. A behavior without a catalog descriptor requires none.
     */
    long fitRequirementTicks(int entryIndex) {
        return this.fitRequirementTicks[entryIndex];
    }

    int weight(int entryIndex) {
        return this.weights[entryIndex];
    }

    private static GapFillingPlan resolveEntries(AgendaGapFillingMode mode,
                                                 List<AgendaInvocation> invocations,
                                                 int[] weights,
                                                 IBehaviorCatalog catalog) {
        AgendaInvocation[] entries = invocations.toArray(new AgendaInvocation[0]);
        long[] fitRequirementTicks = new long[entries.length];
        for (int index = 0; index < entries.length; index++) {
            fitRequirementTicks[index] = switch (entries[index]) {
                case AmbientInvocation ambient -> ambient.minimumDuration().getTicks();
                case BehaviorInvocation behavior -> catalog.getDescriptor(behavior.behaviorKey())
                        .map(descriptor -> (long) descriptor.getEstimatedDuration().getTicksAsInt())
                        .orElse(NO_FIT_REQUIREMENT_TICKS);
            };
        }

        return new GapFillingPlan(mode, entries, fitRequirementTicks, weights);
    }

}
