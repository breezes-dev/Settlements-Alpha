package dev.breezes.settlements.application.ai.situational;

import dev.breezes.settlements.domain.ai.catalog.BehaviorKey;
import dev.breezes.settlements.domain.ai.planning.invocation.BehaviorInvocation;
import dev.breezes.settlements.domain.ai.situational.SituationalTier;
import lombok.AccessLevel;
import lombok.AllArgsConstructor;
import org.apache.commons.lang3.Validate;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

/**
 * One villager's adopted situational intentions. Replacing them swaps one immutable snapshot on the server thread.
 */
public final class SituationalIntentionState {

    private Map<SituationalTier, List<CompiledIntention>> intentionsByTier = Map.of();

    /**
     * Resolves the supplied invocations to an immutable snapshot, preserving their original zero-based ranks.
     *
     * @throws IllegalStateException if an invocation's behavior has no intention rule
     */
    public static CompiledIntentions compile(List<BehaviorInvocation> invocations, SituationalIntentionRules rules) {
        Map<SituationalTier, List<CompiledIntention>> compiled = new EnumMap<>(SituationalTier.class);
        for (int rank = 0; rank < invocations.size(); rank++) {
            BehaviorInvocation invocation = invocations.get(rank);
            BehaviorKey behaviorKey = invocation.behaviorKey();
            IntentionSituationalRule rule = rules.ruleFor(behaviorKey);
            Validate.validState(rule != null, "No situational intention rule for %s", behaviorKey);
            compiled.computeIfAbsent(rule.tier(), ignored -> new ArrayList<>())
                    .add(new CompiledIntention(rule, invocation, rank));
        }

        compiled.replaceAll((tier, entries) -> List.copyOf(entries));
        return new CompiledIntentions(Map.copyOf(compiled));
    }

    /**
     * Replaces the adopted intentions with the compiled snapshot.
     */
    public void install(CompiledIntentions compiled) {
        this.intentionsByTier = compiled.intentionsByTier;
    }

    /**
     * Removes all adopted situational intentions.
     */
    public void clear() {
        this.intentionsByTier = Map.of();
    }

    /**
     * Returns an immutable list in invocation rank order. Reading it allocates nothing.
     */
    List<CompiledIntention> intentionsInTier(SituationalTier tier) {
        return this.intentionsByTier.getOrDefault(tier, List.of());
    }

    /**
     * An immutable snapshot of resolved intentions.
     */
    @AllArgsConstructor(access = AccessLevel.PRIVATE)
    public static final class CompiledIntentions {

        private final Map<SituationalTier, List<CompiledIntention>> intentionsByTier;

    }

    record CompiledIntention(IntentionSituationalRule rule, BehaviorInvocation invocation, int rank) {
    }

}
