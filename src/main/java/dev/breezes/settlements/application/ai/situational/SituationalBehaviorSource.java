package dev.breezes.settlements.application.ai.situational;

import dev.breezes.settlements.application.ai.agenda.AgendaExecutionState;
import dev.breezes.settlements.application.ai.brain.IVillagerBrain;
import dev.breezes.settlements.application.ai.execution.BehaviorCadenceFacts;
import dev.breezes.settlements.application.ai.execution.ForegroundActionProposal;
import dev.breezes.settlements.application.ai.execution.InstalledForegroundRun;
import dev.breezes.settlements.di.ServerScope;
import dev.breezes.settlements.domain.ai.catalog.BehaviorPlanningMetadata;
import dev.breezes.settlements.domain.ai.catalog.IBehaviorCatalog;
import dev.breezes.settlements.domain.ai.planning.invocation.BehaviorInvocation;
import dev.breezes.settlements.domain.ai.planning.invocation.InvocationArguments;
import dev.breezes.settlements.domain.ai.situational.ForegroundActionArbitrationRules;
import dev.breezes.settlements.domain.ai.situational.SituationalTier;
import dev.breezes.settlements.infrastructure.minecraft.entities.villager.BaseVillager;
import jakarta.inject.Inject;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.schedule.Activity;
import org.apache.commons.lang3.Validate;

import javax.annotation.Nonnull;
import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.OptionalInt;

/**
 * Selects a situational proposal in tier order, with code-owned rules ahead of adopted intentions within a tier.
 */
@ServerScope
public final class SituationalBehaviorSource {

    private static final SituationalTier[] TIERS_HIGHEST_FIRST = SituationalTier.values();

    private final Map<SituationalTier, List<CodeOwnedSituationalRule>> codeOwnedRulesByTier;
    private final List<SituationalRule> allRules;
    private final IBehaviorCatalog catalog;

    /**
     * @throws IllegalArgumentException if a code-owned rule is ranked behind one of a lower tier
     */
    @Inject
    SituationalBehaviorSource(@Nonnull List<CodeOwnedSituationalRule> rankedCodeOwnedRules,
                              @Nonnull SituationalIntentionRules intentionRules,
                              @Nonnull IBehaviorCatalog catalog) {
        List<SituationalTier> rankedTiers = rankedCodeOwnedRules.stream().map(SituationalRule::tier).toList();
        OptionalInt outOfOrder = ForegroundActionArbitrationRules.firstOutOfTierOrder(rankedTiers);
        Validate.isTrue(outOfOrder.isEmpty(), "Situational rule at index %d is ranked behind a lower tier; ranked tiers: %s",
                outOfOrder.orElse(-1), rankedTiers);

        Map<SituationalTier, List<CodeOwnedSituationalRule>> byTier = new EnumMap<>(SituationalTier.class);
        for (CodeOwnedSituationalRule rule : rankedCodeOwnedRules) {
            byTier.computeIfAbsent(rule.tier(), ignored -> new ArrayList<>()).add(rule);
        }
        byTier.replaceAll((tier, rules) -> List.copyOf(rules));
        this.codeOwnedRulesByTier = Map.copyOf(byTier);

        List<SituationalRule> allRules = new ArrayList<>(rankedCodeOwnedRules);
        allRules.addAll(intentionRules.registeredRules());
        this.allRules = List.copyOf(allRules);
        this.catalog = catalog;
    }

    /**
     * Advances the villager's probe clocks by one simulation tick. Call once per server tick.
     */
    public void advanceProbeClocks(@Nonnull BaseVillager villager) {
        this.advanceProbeClocks(villager.getSettlementsBrain().situationalProbeClocks());
    }

    void advanceProbeClocks(SituationalProbeClocks clocks) {
        clocks.advanceOneTick(this.allRules);
    }

    /**
     * Returns the first proposal that passes the gates. Skipped rules retain their clocks. The first evaluation of
     * each rule restarts its clock even if it yields no proposal. Later invocations of the same rule can still
     * evaluate on that tick. In steady state, ranking and gating allocate nothing when no request is produced.
     *
     * @param activity         the villager's active non-core activity, or null when none is active
     * @param activityReactive whether the activity responds to danger, a raid, or a bell
     * @param installedRun     the villager's installed run; null when the villager is free
     * @param blockActionDue   whether the current agenda block has an unstarted action that is due while the
     *                         activity admits planned work
     * @param gameTime         current simulation time, in ticks, against which waits are checked
     * @param dayTime          current civil time, in world day-time ticks, against which the fit gate is checked
     * @return the proposal, or null when no rule requests an action
     */
    @Nullable
    public ForegroundActionProposal.SituationalProposal propose(@Nonnull ServerLevel level,
                                                                @Nonnull BaseVillager villager,
                                                                @Nullable Activity activity,
                                                                boolean activityReactive,
                                                                @Nullable InstalledForegroundRun installedRun,
                                                                boolean blockActionDue,
                                                                long gameTime,
                                                                long dayTime) {
        IVillagerBrain brain = villager.getSettlementsBrain();
        return this.propose(level, villager, activity, activityReactive, installedRun, blockActionDue, gameTime, dayTime,
                brain.situationalIntentions(), brain.situationalProbeClocks(), brain.cadenceFacts(), brain.agendaExecution());
    }

    @Nullable
    ForegroundActionProposal.SituationalProposal propose(ServerLevel level,
                                                         BaseVillager villager,
                                                         @Nullable Activity activity,
                                                         boolean activityReactive,
                                                         @Nullable InstalledForegroundRun installedRun,
                                                         boolean blockActionDue,
                                                         long gameTime,
                                                         long dayTime,
                                                         SituationalIntentionState intentions,
                                                         SituationalProbeClocks clocks,
                                                         BehaviorCadenceFacts cadenceFacts,
                                                         AgendaExecutionState agenda) {
        for (SituationalTier tier : TIERS_HIGHEST_FIRST) {
            List<CodeOwnedSituationalRule> codeOwned = this.codeOwnedRulesByTier.getOrDefault(tier, List.of());
            List<SituationalIntentionState.CompiledIntention> adopted = intentions.intentionsInTier(tier);
            int codeOwnedCount = codeOwned.size();

            // Indexed reads keep the empty scan allocation-free and leave the gates common to both rule kinds.
            for (int rank = 0; rank < codeOwnedCount + adopted.size(); rank++) {
                SituationalIntentionState.CompiledIntention intention =
                        rank < codeOwnedCount ? null : adopted.get(rank - codeOwnedCount);
                SituationalRule rule = intention == null ? codeOwned.get(rank) : intention.rule();
                if (!isConsiderable(rule, activity, activityReactive, installedRun, blockActionDue)
                        || !clocks.tryStartProbe(rule, cadenceFacts, gameTime)) {
                    continue;
                }

                SituationalRequest request = intention == null
                        ? codeOwned.get(rank).evaluate(level, villager)
                        : intention.rule().evaluate(level, villager, intention.invocation());
                if (request == null) {
                    continue;
                }
                if (intention != null && request instanceof SituationalRequest.CatalogBehavior catalogBehavior) {
                    Validate.validState(intention.invocation().behaviorKey().equals(catalogBehavior.behaviorKey()),
                            "Intention rule for %s requested %s", intention.invocation().behaviorKey(), catalogBehavior.behaviorKey());
                }
                if (!passesFitGate(rule, request, this.catalog, agenda, dayTime)) {
                    continue;
                }

                return switch (request) {
                    case SituationalRequest.CatalogBehavior catalogBehavior ->
                            new ForegroundActionProposal.SituationalCatalog(rule,
                                    intention == null
                                            ? new BehaviorInvocation(catalogBehavior.behaviorKey(), "", InvocationArguments.NONE)
                                            : intention.invocation(),
                                    catalogBehavior.selectedTarget());
                    case SituationalRequest.PreparedAction prepared ->
                            new ForegroundActionProposal.SituationalPrepared(rule, prepared.action(), prepared.runCeiling());
                };
            }
        }

        return null;
    }

    /**
     * Returns whether the rule may start or stay installed during the activity: both its tier's admission rule and
     * the rule itself must admit the activity.
     */
    public static boolean isAdmissibleDuring(@Nonnull SituationalRule rule, @Nullable Activity activity, boolean activityReactive) {
        return ForegroundActionArbitrationRules.isAdmittedDuringActivity(rule.tier(), activityReactive)
                && rule.isAdmissibleDuring(activity);
    }

    /**
     * Returns whether the request passes the free-time fit gate. For a rule subject to free-time gates, a catalog
     * behavior with known metadata must have an estimated duration that fits within the agenda's next limit.
     * Prepared actions, behaviors without metadata, and rules exempt from free-time gates pass without a fit check.
     */
    static boolean passesFitGate(SituationalRule rule,
                                 SituationalRequest request,
                                 IBehaviorCatalog catalog,
                                 AgendaExecutionState agenda,
                                 long dayTime) {
        if (!(request instanceof SituationalRequest.CatalogBehavior catalogBehavior)
                || !ForegroundActionArbitrationRules.isSubjectToFreeTimeGates(rule.tier(), rule.admissionMode())) {
            return true;
        }

        Optional<BehaviorPlanningMetadata> descriptor = catalog.getDescriptor(catalogBehavior.behaviorKey());
        // Catalog availability is not a fit constraint; missing metadata cannot justify a duration-based rejection.
        return descriptor.isEmpty()
                || agenda.fitsBeforeNextLimit(dayTime, descriptor.get().getEstimatedDuration().getTicksAsInt());
    }

    static boolean isConsiderable(SituationalRule rule,
                                  @Nullable Activity activity,
                                  boolean activityReactive,
                                  @Nullable InstalledForegroundRun installedRun,
                                  boolean blockActionDue) {
        if (!isAdmissibleDuring(rule, activity, activityReactive)) {
            return false;
        }

        // Check before restarting the probe clock so an action due in the agenda delays probing without consuming it.
        if (blockActionDue
                && ForegroundActionArbitrationRules.isSubjectToFreeTimeGates(rule.tier(), rule.admissionMode())) {
            return false;
        }

        if (installedRun == null) {
            return true;
        }

        if (installedRun.getProposal() instanceof ForegroundActionProposal.SituationalProposal situational) {
            return ForegroundActionArbitrationRules.mayDisplaceSituationalRun(rule.tier(), rule.admissionMode(), situational.situationalTier());
        }

        return ForegroundActionArbitrationRules.mayDisplacePlannedRun(rule.tier(), rule.admissionMode(),
                installedRun.isInterruptible());
    }

}
