package dev.breezes.settlements.application.ai.situational;

import dev.breezes.settlements.domain.ai.catalog.BehaviorKey;
import dev.breezes.settlements.domain.ai.planning.invocation.BehaviorInvocation;
import dev.breezes.settlements.infrastructure.minecraft.entities.villager.BaseVillager;
import net.minecraft.server.level.ServerLevel;

import javax.annotation.Nonnull;
import javax.annotation.Nullable;

/**
 * A situational rule considered for each adopted invocation of its behavior.
 */
public interface IntentionSituationalRule extends SituationalRule {

    /**
     * Returns the fixed behavior key this rule evaluates.
     */
    BehaviorKey behaviorKey();

    /**
     * Returns a request for the supplied invocation's behavior, or null if it has no opportunity.
     * Returning no request allocates no result.
     */
    @Nullable
    SituationalRequest.CatalogBehavior evaluate(@Nonnull ServerLevel level,
                                                @Nonnull BaseVillager villager,
                                                @Nonnull BehaviorInvocation invocation);

}
