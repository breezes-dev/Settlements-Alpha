package dev.breezes.settlements.application.ai.planning;

import dev.breezes.settlements.application.ai.agenda.AgendaConfig;
import dev.breezes.settlements.application.ai.agenda.FixedDurationBehaviorCatalog;
import dev.breezes.settlements.application.ai.catalog.BehaviorPoolResolver;
import dev.breezes.settlements.domain.ai.catalog.BehaviorCategory;
import dev.breezes.settlements.domain.ai.catalog.BehaviorKey;
import dev.breezes.settlements.domain.ai.catalog.BehaviorPlanningMetadata;
import dev.breezes.settlements.domain.ai.catalog.PoolEntry;
import dev.breezes.settlements.domain.ai.catalog.ProfessionBehaviorPool;
import dev.breezes.settlements.domain.ai.catalog.WorkIntensity;
import dev.breezes.settlements.domain.ai.planning.invocation.InvocationUse;
import dev.breezes.settlements.domain.ai.schedule.IWeekCycleProvider;
import dev.breezes.settlements.domain.ai.schedule.ScheduleProfile;
import dev.breezes.settlements.domain.time.GameTicks;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * A small menu of real descriptors and one shared profession pool, for tests that need the heuristic planner to find
 * something to author.
 */
final class HeuristicPlannerFixtures {

    static final int MINIMUM_BREAK_SECONDS = 10;

    static final BehaviorKey LONG_WALK = BehaviorKey.of("long_walk");
    static final BehaviorKey HEAVY_SITUATIONAL_WORK = BehaviorKey.of("heavy_situational_work");

    /**
     * Fixture descriptors for a menu with several situational choices, whose estimates keep agenda fit predictable.
     */
    static final List<BehaviorPlanningMetadata> DESCRIPTORS = List.of(
            descriptor(BehaviorKey.HARVEST_RIPE_CROPS, BehaviorCategory.WORK, WorkIntensity.LIGHT, 40, InvocationUse.AGENDA),
            descriptor(BehaviorKey.CULTIVATE_PLOT, BehaviorCategory.WORK, WorkIntensity.LIGHT, 25, InvocationUse.AGENDA),
            descriptor(BehaviorKey.SURVEY_LANDSCAPE, BehaviorCategory.WORK, WorkIntensity.LIGHT, 30, InvocationUse.AGENDA),
            descriptor(LONG_WALK, BehaviorCategory.LEISURE, WorkIntensity.NONE, 100, InvocationUse.AGENDA),
            descriptor(BehaviorKey.COURTSHIP_INITIATE, BehaviorCategory.SOCIAL, WorkIntensity.NONE, 20, InvocationUse.AGENDA),
            descriptor(BehaviorKey.EAT_FOOD, BehaviorCategory.LEISURE, WorkIntensity.NONE, 10, InvocationUse.AGENDA),
            descriptor(BehaviorKey.WALK_DOG, BehaviorCategory.LEISURE, WorkIntensity.NONE, 30, InvocationUse.AGENDA),
            descriptor(HEAVY_SITUATIONAL_WORK, BehaviorCategory.WORK, WorkIntensity.HEAVY, 20, InvocationUse.SITUATIONAL),
            descriptor(BehaviorKey.DONATE_EMERALDS, BehaviorCategory.SOCIAL, WorkIntensity.NONE, 10, InvocationUse.SITUATIONAL),
            descriptor(BehaviorKey.PET_ANIMAL, BehaviorCategory.LEISURE, WorkIntensity.NONE, 10, InvocationUse.SITUATIONAL),
            descriptor(BehaviorKey.THROW_POTIONS, BehaviorCategory.WORK, WorkIntensity.LIGHT, 10, InvocationUse.SITUATIONAL)
    );

    private static final List<PoolEntry> PROFESSION_POOL_ENTRIES = List.of(
            PoolEntry.of(BehaviorKey.HARVEST_RIPE_CROPS, 6),
            PoolEntry.of(BehaviorKey.CULTIVATE_PLOT, 2),
            PoolEntry.of(BehaviorKey.SURVEY_LANDSCAPE, 3),
            PoolEntry.of(LONG_WALK, 20),
            PoolEntry.of(BehaviorKey.COURTSHIP_INITIATE, 2),
            PoolEntry.of(BehaviorKey.EAT_FOOD, 40),
            PoolEntry.of(BehaviorKey.WALK_DOG, 1),
            PoolEntry.of(HEAVY_SITUATIONAL_WORK, 4),
            PoolEntry.of(BehaviorKey.THROW_POTIONS, 5)
    );

    private HeuristicPlannerFixtures() {
    }

    static BehaviorPlanningMetadata descriptor(BehaviorKey key,
                                               BehaviorCategory category,
                                               WorkIntensity intensity,
                                               int estimatedMinutes,
                                               InvocationUse... uses) {
        BehaviorPlanningMetadata.BehaviorPlanningMetadataBuilder builder = BehaviorPlanningMetadata.builder()
                .key(key)
                .category(category)
                .intensity(intensity)
                .estimatedDuration(GameTicks.minutes(estimatedMinutes));
        for (InvocationUse use : uses) {
            builder.planUse(use);
        }

        return builder.build();
    }

    static FixedDurationBehaviorCatalog catalogOf(List<BehaviorPlanningMetadata> descriptors) {
        FixedDurationBehaviorCatalog catalog = new FixedDurationBehaviorCatalog();
        descriptors.forEach(catalog::describing);
        return catalog;
    }

    static HeuristicDayPlanner planner(IWeekCycleProvider weekCycle) {
        return planner(weekCycle, DESCRIPTORS);
    }

    /**
     * Returns a planner whose every profession draws the same pool from the given descriptors.
     */
    static HeuristicDayPlanner planner(IWeekCycleProvider weekCycle, List<BehaviorPlanningMetadata> descriptors) {
        Set<ProfessionBehaviorPool> pools = new HashSet<>();
        for (ScheduleProfile profile : ScheduleProfile.defaultProfiles()) {
            ProfessionBehaviorPool.ProfessionBehaviorPoolBuilder pool = ProfessionBehaviorPool.builder().profession(profile.profession());
            PROFESSION_POOL_ENTRIES.forEach(pool::entry);
            pools.add(pool.build());
        }

        BehaviorPoolResolver resolver = new BehaviorPoolResolver(catalogOf(descriptors), pools);
        return new HeuristicDayPlanner(new PlanningMenuService(resolver), resolver, weekCycle,
                new AgendaConfig(MINIMUM_BREAK_SECONDS));
    }

    static List<BehaviorPlanningMetadata> without(BehaviorKey omitted) {
        List<BehaviorPlanningMetadata> remaining = new ArrayList<>(DESCRIPTORS);
        remaining.removeIf(descriptor -> descriptor.getKey().equals(omitted));
        return remaining;
    }

}
