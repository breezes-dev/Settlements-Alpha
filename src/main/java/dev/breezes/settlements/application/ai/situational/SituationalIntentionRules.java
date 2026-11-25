package dev.breezes.settlements.application.ai.situational;

import dev.breezes.settlements.di.ServerScope;
import dev.breezes.settlements.domain.ai.catalog.BehaviorKey;
import dev.breezes.settlements.domain.ai.catalog.BehaviorPlanningMetadata;
import dev.breezes.settlements.domain.ai.catalog.IBehaviorCatalog;
import dev.breezes.settlements.domain.ai.planning.invocation.InvocationUse;
import jakarta.inject.Inject;
import org.apache.commons.lang3.Validate;

import javax.annotation.Nullable;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * The server's intention rules, indexed by behavior key and validated against the catalog's situational menu.
 */
@ServerScope
public final class SituationalIntentionRules {

    private final Map<BehaviorKey, IntentionSituationalRule> rulesByBehavior;

    /**
     * @throws IllegalArgumentException if a behavior has duplicate rules, or if rule membership and catalog use differ
     */
    @Inject
    public SituationalIntentionRules(Set<IntentionSituationalRule> rules, IBehaviorCatalog catalog) {
        Map<BehaviorKey, IntentionSituationalRule> byBehavior = new HashMap<>();
        for (IntentionSituationalRule rule : rules) {
            BehaviorKey key = rule.behaviorKey();
            Validate.isTrue(byBehavior.putIfAbsent(key, rule) == null,
                    "Duplicate situational intention rule for %s", key);
            Validate.isTrue(catalog.getDescriptor(key).filter(SituationalIntentionRules::allowsSituationalUse).isPresent(),
                    "Situational intention rule for %s requires a catalog descriptor with SITUATIONAL use", key);
        }
        for (BehaviorPlanningMetadata descriptor : catalog.getAllDescriptors()) {
            Validate.isTrue(!allowsSituationalUse(descriptor) || byBehavior.containsKey(descriptor.getKey()),
                    "SITUATIONAL catalog descriptor for %s requires a situational intention rule", descriptor.getKey());
        }
        this.rulesByBehavior = Map.copyOf(byBehavior);
    }

    @Nullable
    IntentionSituationalRule ruleFor(BehaviorKey key) {
        return this.rulesByBehavior.get(key);
    }

    List<IntentionSituationalRule> registeredRules() {
        return List.copyOf(this.rulesByBehavior.values());
    }

    private static boolean allowsSituationalUse(BehaviorPlanningMetadata descriptor) {
        return descriptor.getPlanUses().contains(InvocationUse.SITUATIONAL);
    }

}
