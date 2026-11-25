package dev.breezes.settlements.application.ai.planning;

import dev.breezes.settlements.application.ai.inference.grounding.PersonaBundleAssembler;
import dev.breezes.settlements.application.ai.inference.grounding.SnapshotAssembler;
import dev.breezes.settlements.application.ai.inference.plan.DemandDTO;
import dev.breezes.settlements.application.ai.inference.plan.PlanningRequestCapture;
import dev.breezes.settlements.application.ai.inference.plan.PlanningVillagerRequest;
import dev.breezes.settlements.application.ai.inference.plan.SurplusDTO;
import dev.breezes.settlements.application.economy.demand.ActiveDemand;
import dev.breezes.settlements.application.economy.demand.DemandEvaluator;
import dev.breezes.settlements.application.economy.supply.ActiveSupply;
import dev.breezes.settlements.application.economy.supply.SupplyEvaluator;
import dev.breezes.settlements.di.ServerScope;
import dev.breezes.settlements.domain.ai.catalog.BehaviorKey;
import dev.breezes.settlements.domain.ai.catalog.BehaviorPlanningMetadata;
import dev.breezes.settlements.domain.ai.catalog.IBehaviorCatalog;
import dev.breezes.settlements.domain.ai.planning.Chronotype;
import dev.breezes.settlements.domain.ai.planning.invocation.BehaviorOption;
import dev.breezes.settlements.domain.ai.schedule.IWeekCycleProvider;
import dev.breezes.settlements.domain.economy.catalog.ItemMatch;
import dev.breezes.settlements.domain.economy.catalog.OfferEntry;
import dev.breezes.settlements.domain.economy.catalog.TradeCatalogRegistry;
import dev.breezes.settlements.domain.time.GameTicks;
import dev.breezes.settlements.domain.world.CivilDateTime;
import dev.breezes.settlements.infrastructure.minecraft.entities.villager.BaseVillager;
import jakarta.inject.Inject;
import lombok.AccessLevel;
import lombok.AllArgsConstructor;

import javax.annotation.Nonnull;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Assembles a villager's PLAN request from live state, and maps the villager's demands and surplus to their PLAN wire
 * forms.
 * <p>
 * Runs on the server thread: the economy evaluators and the villager's state are not safe off it.
 */
@ServerScope
@AllArgsConstructor(access = AccessLevel.PACKAGE, onConstructor_ = @Inject)
public final class PlanRequestAssembler {

    private final DemandEvaluator demandEvaluator;
    private final SupplyEvaluator supplyEvaluator;
    private final TradeCatalogRegistry tradeCatalogRegistry;
    private final PlanningMenuService planningMenuService;
    private final IBehaviorCatalog catalog;
    private final IWeekCycleProvider weekCycle;
    private final PersonaBundleAssembler personaBundleAssembler;
    private final SnapshotAssembler snapshotAssembler;

    /**
     * Returns the villager's request for the due day, ready to queue. The villager is described as of {@code dayTime},
     * which is also the moment the request's recent outcomes are read up to.
     *
     * @param planning the state the request's response answers into
     * @param dayTime  current absolute world day time, in ticks
     * @throws IllegalArgumentException if a behavior on the villager's menu has no planning metadata in the catalog
     */
    PendingPlanRequest assemble(@Nonnull BaseVillager villager,
                                @Nonnull DailyPlanningState planning,
                                @Nonnull DuePlanRequest due,
                                long dayTime) {
        UUID villagerId = villager.getUUID();
        // The request is built from the capture, so the menu SIS is offered is the menu its response is checked against
        PlanningRequestCapture capture = PlanningRequestCapture.builder()
                .generation(due.generation())
                .calendarDay(due.calendarDay())
                .nominalWake(due.nominalWake())
                .wakeSleepOffset(GameTicks.of(Chronotype.forVillager(villagerId).wakeSleepOffsetTicks()))
                .menu(this.planningMenuService.buildMenu(villager.getProfession(), villager.level().registryAccess()))
                .build();

        // The cutoff and the outcome window share one moment, so no outcome ends after the cutoff
        CivilDateTime now = new CivilDateTime(dayTime);
        PlanningVillagerRequest request = PlanningVillagerRequest.fromDomain()
                .villagerId(villagerId)
                .capture(capture)
                .menuMetadata(this.menuMetadata(capture))
                .persona(this.personaBundleAssembler.assemble(villager))
                .snapshot(this.snapshotAssembler.assemble(villager))
                .dayType(this.weekCycle.getDayType(due.calendarDay()))
                .observationCutoff(now)
                .recentOutcomes(villager.getSettlementsBrain().executionFeedback().snapshotOutcomes(now))
                .demands(this.buildDemands(villager))
                .surplus(this.buildSurplus(villager))
                .build();
        return new PendingPlanRequest(planning, capture, request);
    }

    List<DemandDTO> buildDemands(BaseVillager villager) {
        List<DemandDTO> demands = new ArrayList<>();
        for (ActiveDemand demand : this.demandEvaluator.resolve(villager)) {
            demands.add(DemandDTO.builder()
                    .token(matchToken(demand.match()))
                    .shortfall(demand.desiredCount())
                    .priority(demand.priority())
                    .build());
        }
        return demands;
    }

    /**
     * Merges the dumpable side (from {@link SupplyEvaluator}) and the sellable side (derived from
     * the villager's own trade catalog offers) into one {@link SurplusDTO} per token, so SIS sees
     * a single economic picture per item rather than two independently-sourced lists that might
     * both mention the same token.
     */
    List<SurplusDTO> buildSurplus(BaseVillager villager) {
        Map<String, Integer> dumpableByToken = new LinkedHashMap<>();
        for (ActiveSupply supply : this.supplyEvaluator.resolve(villager)) {
            dumpableByToken.merge(matchToken(supply.match()), supply.dumpableCount(), Integer::sum);
        }

        Map<String, Integer> sellableByToken = new LinkedHashMap<>();
        for (OfferEntry offer : this.tradeCatalogRegistry.offersFor(villager.getProfession())) {
            int held = villager.getSettlementsInventory().countMatching(offer.match());
            int sellable = Math.max(held - offer.surplusThreshold(), 0);
            sellableByToken.merge(matchToken(offer.match()), sellable, Integer::sum);
        }

        Set<String> tokens = new LinkedHashSet<>(dumpableByToken.keySet());
        tokens.addAll(sellableByToken.keySet());

        List<SurplusDTO> surplus = new ArrayList<>();
        for (String token : tokens) {
            int dumpable = dumpableByToken.getOrDefault(token, 0);
            int sellable = sellableByToken.getOrDefault(token, 0);
            // Drop all-zero entries: a token can reach this map via one side (e.g. a trade offer
            // whose current stock is still under its surplus threshold) without carrying anything
            // actionable to report.
            if (sellable > 0 || dumpable > 0) {
                surplus.add(SurplusDTO.builder().token(token).sellable(sellable).dumpable(dumpable).build());
            }
        }
        return surplus;
    }

    /**
     * Renders an {@link ItemMatch} to its wire token form. Deliberately NOT
     * {@link ItemMatch#asDebugString()}, which prepends {@code #} to a tag's location — the PLAN
     * wire contract carries tag tokens bare (e.g. {@code c:foods}, not {@code #c:foods}).
     */
    static String matchToken(ItemMatch match) {
        return switch (match) {
            case ItemMatch.ItemRef itemRef -> itemRef.id().toString();
            case ItemMatch.TagRef tagRef -> tagRef.tag().location().toString();
        };
    }

    private Map<BehaviorKey, BehaviorPlanningMetadata> menuMetadata(PlanningRequestCapture capture) {
        Map<BehaviorKey, BehaviorPlanningMetadata> metadataByKey = new HashMap<>();
        for (BehaviorOption option : capture.menu().values()) {
            // A key the catalog does not know is left out, and the request refuses it with the key named
            this.catalog.getDescriptor(option.behaviorKey()).ifPresent(metadata -> metadataByKey.put(option.behaviorKey(), metadata));
        }
        return metadataByKey;
    }

}
