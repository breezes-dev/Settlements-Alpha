package dev.breezes.settlements.presentation.ui.book;

import dev.breezes.settlements.application.ai.agenda.AgendaBlockPosition;
import dev.breezes.settlements.application.ui.book.VillagerLiveFactsSnapshot;
import dev.breezes.settlements.application.ui.book.VillagerNatureSnapshot;
import dev.breezes.settlements.application.ui.book.day.VillagerDayBlockStanding;
import dev.breezes.settlements.application.ui.book.day.VillagerDayPlan;
import dev.breezes.settlements.application.ui.book.day.VillagerDayPlanBlock;
import dev.breezes.settlements.application.ui.book.day.VillagerDayPlanDay;
import dev.breezes.settlements.application.ui.book.day.VillagerDayPlanSnapshot;
import dev.breezes.settlements.application.ui.book.day.VillagerDayProgressSnapshot;
import dev.breezes.settlements.application.ui.book.day.VillagerDayRecordSnapshot;
import dev.breezes.settlements.application.ui.book.goods.VillagerBelongingsSnapshot;
import dev.breezes.settlements.application.ui.book.goods.VillagerSupplyDemandSnapshot;
import dev.breezes.settlements.application.ui.book.pets.VillagerPetsSnapshot;
import dev.breezes.settlements.shared.annotations.functional.ClientSide;
import lombok.Builder;
import lombok.CustomLog;
import org.apache.commons.lang3.Validate;

import javax.annotation.Nonnull;
import javax.annotation.Nullable;
import java.util.List;
import java.util.Objects;
import java.util.Set;

/**
 * The book's villager facts grouped by what they describe. A null group represents missing data.
 * <p>
 * Each plan group holds only snapshots for its own day, and Day progress and record require a snapshot for today
 * with the same serial.
 */
@ClientSide
@CustomLog
@Builder(toBuilder = true)
public record VillagerBookFacts(
        @Nullable VillagerSyncedFacts syncedFacts,
        @Nullable VillagerLiveFactsSnapshot liveFacts,
        @Nullable VillagerNatureSnapshot nature,
        @Nullable VillagerDayPlanSnapshot todayPlan,
        @Nullable VillagerDayPlanSnapshot tomorrowPlan,
        @Nullable VillagerDayProgressSnapshot dayProgress,
        @Nullable VillagerDayRecordSnapshot dayRecord,
        @Nullable VillagerBelongingsSnapshot belongings,
        @Nullable VillagerSupplyDemandSnapshot supplyDemand,
        @Nullable VillagerPetsSnapshot pets,
        @Nullable VillagerFindablePets findablePets
) {

    public static final VillagerBookFacts NONE = VillagerBookFacts.builder().build();

    public VillagerBookFacts {
        Validate.isTrue(todayPlan == null || todayPlan.day() == VillagerDayPlanDay.TODAY,
                "todayPlan must describe today");
        Validate.isTrue(tomorrowPlan == null || tomorrowPlan.day() == VillagerDayPlanDay.TOMORROW,
                "tomorrowPlan must describe tomorrow");
        Validate.isTrue(dayProgress == null || isPlanWithSerial(todayPlan, dayProgress.planSerial()),
                "dayProgress requires a todayPlan with its plan serial");
        Validate.isTrue(dayRecord == null || isPlanWithSerial(todayPlan, dayRecord.planSerial()),
                "dayRecord requires a todayPlan with its plan serial");
    }

    public VillagerBookFacts withSyncedFacts(@Nonnull VillagerSyncedFacts syncedFacts) {
        return this.toBuilder().syncedFacts(syncedFacts).build();
    }

    public VillagerBookFacts withLiveFacts(@Nonnull VillagerLiveFactsSnapshot liveFacts) {
        return this.toBuilder().liveFacts(liveFacts).build();
    }

    public VillagerBookFacts withNature(@Nonnull VillagerNatureSnapshot nature) {
        return this.toBuilder().nature(nature).build();
    }

    /**
     * Returns facts with the snapshot stored for its day. A snapshot reporting no plan is distinct from missing data.
     * A snapshot for today preserves Day progress and record only if it has the same positive serial as the held
     * snapshot for today; serial 0 names no installation, so a snapshot reporting no plan always clears them.
     * A snapshot for tomorrow updates only that day's plan group.
     */
    public VillagerBookFacts withDayPlan(@Nonnull VillagerDayPlanSnapshot plan) {
        if (plan.day() == VillagerDayPlanDay.TOMORROW) {
            return this.toBuilder().tomorrowPlan(plan).build();
        }
        if (plan.planSerial() > 0 && isPlanWithSerial(this.todayPlan, plan.planSerial())) {
            return this.toBuilder().todayPlan(plan).build();
        }
        return this.toBuilder().todayPlan(plan).dayProgress(null).dayRecord(null).build();
    }

    /**
     * Returns facts with the supplied progress when its serial matches today's snapshot and its data agree with the
     * plan. Returns these facts unchanged when today's snapshot is missing or has a different serial. Logs a warning
     * and clears the held progress when the serial matches but the progress disagrees with the plan.
     */
    public VillagerBookFacts withDayProgress(@Nonnull VillagerDayProgressSnapshot progress) {
        if (!isPlanWithSerial(this.todayPlan, progress.planSerial())) {
            return this;
        }
        String inconsistency = findInconsistency(this.todayPlan.plan(), progress);
        if (inconsistency != null) {
            log.warn("Dropping Day progress for plan serial {}: {}", progress.planSerial(), inconsistency);
            // Retaining older progress would make it appear current
            return this.toBuilder().dayProgress(null).build();
        }
        return this.toBuilder().dayProgress(progress).build();
    }

    /**
     * Returns facts with the supplied record when its serial matches today's snapshot. Returns these facts unchanged
     * when today's snapshot is missing or has a different serial.
     */
    public VillagerBookFacts withDayRecord(@Nonnull VillagerDayRecordSnapshot record) {
        if (!isPlanWithSerial(this.todayPlan, record.planSerial())) {
            return this;
        }
        return this.toBuilder().dayRecord(record).build();
    }

    public VillagerBookFacts withBelongings(@Nonnull VillagerBelongingsSnapshot belongings) {
        return this.toBuilder().belongings(belongings).build();
    }

    /**
     * Returns facts with the belongings cleared.
     */
    public VillagerBookFacts withoutBelongings() {
        return this.toBuilder().belongings(null).build();
    }

    public VillagerBookFacts withSupplyDemand(@Nonnull VillagerSupplyDemandSnapshot supplyDemand) {
        return this.toBuilder().supplyDemand(supplyDemand).build();
    }

    /**
     * Returns facts with the supply and demand cleared.
     */
    public VillagerBookFacts withoutSupplyDemand() {
        return this.toBuilder().supplyDemand(null).build();
    }

    public VillagerBookFacts withPets(@Nonnull VillagerPetsSnapshot pets) {
        return this.toBuilder().pets(pets).build();
    }

    /**
     * Returns facts with which of the listed pets can be found.
     */
    public VillagerBookFacts withFindablePets(@Nonnull VillagerFindablePets findablePets) {
        return this.toBuilder().findablePets(findablePets).build();
    }

    /**
     * Returns facts with the pets, and which of them can be found, cleared.
     */
    public VillagerBookFacts withoutPets() {
        return this.toBuilder().pets(null).findablePets(null).build();
    }

    /**
     * Returns facts with all Day data cleared.
     */
    public VillagerBookFacts withoutDayFacts() {
        return this.toBuilder().todayPlan(null).tomorrowPlan(null).dayProgress(null).dayRecord(null).build();
    }

    /**
     * Returns whether the two sets of facts have equal values in every selected group. Returns true for an empty
     * selection. Two missing values in a selected group compare equal.
     */
    public boolean equalsInGroups(@Nonnull VillagerBookFacts other, @Nonnull Set<Group> groups) {
        return (!groups.contains(Group.SYNCED_FACTS) || Objects.equals(this.syncedFacts, other.syncedFacts))
                && (!groups.contains(Group.LIVE_FACTS) || Objects.equals(this.liveFacts, other.liveFacts))
                && (!groups.contains(Group.NATURE) || Objects.equals(this.nature, other.nature))
                && (!groups.contains(Group.TODAY_PLAN) || Objects.equals(this.todayPlan, other.todayPlan))
                && (!groups.contains(Group.TOMORROW_PLAN) || Objects.equals(this.tomorrowPlan, other.tomorrowPlan))
                && (!groups.contains(Group.DAY_PROGRESS) || Objects.equals(this.dayProgress, other.dayProgress))
                && (!groups.contains(Group.DAY_RECORD) || Objects.equals(this.dayRecord, other.dayRecord))
                && (!groups.contains(Group.BELONGINGS) || Objects.equals(this.belongings, other.belongings))
                && (!groups.contains(Group.SUPPLY_DEMAND) || Objects.equals(this.supplyDemand, other.supplyDemand))
                && (!groups.contains(Group.PETS) || Objects.equals(this.pets, other.pets))
                && (!groups.contains(Group.FINDABLE_PETS) || Objects.equals(this.findablePets, other.findablePets));
    }

    private static boolean isPlanWithSerial(@Nullable VillagerDayPlanSnapshot plan, int planSerial) {
        return plan != null && plan.planSerial() == planSerial;
    }

    /**
     * The first mismatch between progress and the plan, or null when they agree. A null plan has no blocks or chances.
     */
    @Nullable
    private static String findInconsistency(@Nullable VillagerDayPlan plan, VillagerDayProgressSnapshot progress) {
        List<VillagerDayPlanBlock> blocks = plan == null ? List.of() : plan.blocks();
        int chanceCount = plan == null ? 0 : plan.chances().size();
        List<VillagerDayBlockStanding> standings = progress.standings();
        if (standings.size() != blocks.size()) {
            return "standings count %d differs from block count %d".formatted(standings.size(), blocks.size());
        }
        int currentCount = 0;
        for (int blockIndex = 0; blockIndex < blocks.size(); blockIndex++) {
            VillagerDayBlockStanding standing = standings.get(blockIndex);
            if ((standing.actionStanding() != null) != (blocks.get(blockIndex).action() != null)) {
                return "action standing does not match the action of block %d".formatted(blockIndex);
            }
            if (standing.position() == AgendaBlockPosition.CURRENT) {
                currentCount++;
            }
        }
        if (currentCount > 1) {
            return "%d blocks are current".formatted(currentCount);
        }
        if (progress.openChances().size() != chanceCount) {
            return "open chance flags count %d differs from chance count %d"
                    .formatted(progress.openChances().size(), chanceCount);
        }
        return null;
    }

    public enum Group {
        SYNCED_FACTS,
        LIVE_FACTS,
        NATURE,
        TODAY_PLAN,
        TOMORROW_PLAN,
        DAY_PROGRESS,
        DAY_RECORD,
        BELONGINGS,
        SUPPLY_DEMAND,
        PETS,
        FINDABLE_PETS
    }

}
