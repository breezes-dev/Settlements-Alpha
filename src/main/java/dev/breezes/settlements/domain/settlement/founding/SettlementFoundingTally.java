package dev.breezes.settlements.domain.settlement.founding;

import dev.breezes.settlements.domain.generation.model.geometry.BlockPosition;
import dev.breezes.settlements.domain.settlement.founding.SettlementFoundingStatus.Stage;
import dev.breezes.settlements.domain.time.ClockTicks;
import org.apache.commons.lang3.Validate;

import javax.annotation.Nullable;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Predicate;
import java.util.stream.Collectors;

/**
 * A single level's tally of founding tickets and reports from members of other settlements.
 * All times must use that level's game time and must never decrease between calls.
 */
public final class SettlementFoundingTally {

    /**
     * How often each villager reports where it lives, and how long a bell waits once it has enough founding tickets.
     * A full interval gives each ticking villager time to report again while newcomers take beds, workstations, and
     * a meeting bell.
     */
    public static final ClockTicks REPORT_INTERVAL = ClockTicks.seconds(20);

    /**
     * How long a report counts after it is made. Spans several report intervals, so a missed report does not cost a
     * villager its place at the bell.
     */
    static final ClockTicks REPORT_LIFETIME = ClockTicks.seconds(60);

    /**
     * How long a bell is left alone after a refusal that is unlikely to change soon.
     */
    static final ClockTicks RETRY_DELAY = ClockTicks.minutes(2);

    private final int minimumResidents;

    /**
     * The latest report per villager, so each villager counts once at a single bell.
     * Only founding tickets count toward the minimum.
     */
    private final Map<UUID, VillagerReport> reportsByVillager = new HashMap<>();

    /**
     * The earliest game time for each bell's next founding attempt. Includes only bells that had enough founding
     * tickets at the last refresh and have not since been dropped.
     */
    private final Map<BlockPosition, Long> dueTimeByBell = new HashMap<>();

    /**
     * The refusal each bell shows. Holds only bells that are in dueTimeByBell.
     */
    private final Map<BlockPosition, Stage> refusalStageByBell = new HashMap<>();

    /**
     * @param minimumResidents the positive number of distinct villagers needed to start a bell's wait
     * @throws IllegalArgumentException if minimumResidents is not positive
     */
    public SettlementFoundingTally(int minimumResidents) {
        Validate.isTrue(minimumResidents > 0, "Minimum residents must be positive: %d", minimumResidents);
        this.minimumResidents = minimumResidents;
    }

    /**
     * Files the villager's founding ticket for the bell, replacing its last report, whichever bell that was for.
     */
    public void fileFoundingTicket(UUID villagerId, BlockPosition bell, long gameTime) {
        this.reportsByVillager.put(villagerId, new VillagerReport(bell, gameTime, null));
    }

    /**
     * Counts a member of another settlement at the bell without filing a founding ticket. Replaces the villager's
     * previous report even if it was for a different bell.
     */
    public void countMemberOfOtherSettlement(UUID villagerId, BlockPosition bell, UUID settlementId, long gameTime) {
        this.reportsByVillager.put(villagerId, new VillagerReport(bell, gameTime, settlementId));
    }

    /**
     * Drops the villager's report, if it has one.
     */
    public void withdrawReport(UUID villagerId) {
        this.reportsByVillager.remove(villagerId);
    }

    /**
     * An unmodifiable snapshot of the bells with at least one report.
     */
    public Set<BlockPosition> bellsWithReports() {
        return this.reportsByVillager.values().stream()
                .map(VillagerReport::bell)
                .collect(Collectors.toUnmodifiableSet());
    }

    /**
     * Returns whether no villager has a report.
     */
    public boolean isEmpty() {
        return this.reportsByVillager.isEmpty();
    }

    /**
     * An unmodifiable snapshot of the founding status of each bell with reports. Expired reports still count until
     * the next refresh. Falling below the minimum hides a refusal immediately, but only a refresh forgets it for
     * lack of tickets.
     */
    public Map<BlockPosition, SettlementFoundingStatus> statusesByBell() {
        return this.reportsByVillager.values().stream()
                .collect(Collectors.groupingBy(VillagerReport::bell))
                .entrySet().stream()
                .collect(Collectors.toUnmodifiableMap(Map.Entry::getKey,
                        reports -> this.statusOf(reports.getKey(), reports.getValue())));
    }

    /**
     * Removes reports at least {@link #REPORT_LIFETIME} old and returns an unmodifiable snapshot of the bells due
     * for founding.
     * <p>
     * The first refresh with enough founding tickets starts a wait of one {@link #REPORT_INTERVAL}. A bell stays due
     * until postponed or dropped. Too few tickets cancel both the wait and any refusal, so reaching the minimum again
     * starts a fresh wait.
     *
     * @param isAreaReady whether all potential founders at a bell can be counted. A failed check restarts the full
     *                    wait, even for a bell already due
     */
    public List<BlockPosition> refreshDueBells(long gameTime, Predicate<BlockPosition> isAreaReady) {
        this.reportsByVillager.values()
                .removeIf(report -> gameTime - report.reportedAt() >= REPORT_LIFETIME.getTicks());

        Map<BlockPosition, Integer> ticketCounts = new HashMap<>();
        this.reportsByVillager.values().stream()
                .filter(VillagerReport::isFoundingTicket)
                .forEach(ticket -> ticketCounts.merge(ticket.bell(), 1, Integer::sum));
        ticketCounts.values().removeIf(count -> count < this.minimumResidents);

        long fullWaitFromNow = gameTime + REPORT_INTERVAL.getTicks();
        this.dueTimeByBell.keySet().retainAll(ticketCounts.keySet());
        this.refusalStageByBell.keySet().retainAll(ticketCounts.keySet());
        // Missing villagers cannot take beds, workstations, or a bell, so they need a full wait once they can
        // A readiness check cannot postpone a bell that still has at least a full wait left
        this.dueTimeByBell.replaceAll((bell, dueTime) ->
                dueTime < fullWaitFromNow && !isAreaReady.test(bell) ? fullWaitFromNow : dueTime);
        ticketCounts.keySet().forEach(bell -> this.dueTimeByBell.putIfAbsent(bell, fullWaitFromNow));

        return this.dueTimeByBell.entrySet().stream()
                .filter(dueTime -> dueTime.getValue() <= gameTime)
                .map(Map.Entry::getKey)
                .toList();
    }

    /**
     * Applies the retry or removal policy for a refused or failed founding. A late refusal cannot restart a wait or
     * record a refusal for a bell that lost its due time at the last refresh.
     */
    public void applyRefusal(BlockPosition bell, FoundingRefusalAction refusalAction, long gameTime) {
        switch (refusalAction) {
            case RETRY_LATER_SHORT_OF_LAND -> this.retryLater(bell, Stage.TOO_LITTLE_FREE_LAND, gameTime);
            case RETRY_LATER_AFTER_FAILURE -> this.retryLater(bell, Stage.FAILED, gameTime);
            case WAIT_AGAIN -> this.postpone(bell, gameTime + REPORT_INTERVAL.getTicks());
            // Keeping the original due time allows another attempt at the next refresh
            case STAY_DUE -> this.clearRefusalForStartedFounding(bell);
            case DROP -> this.dropBell(bell);
        }
    }

    /**
     * Clears the displayed refusal once another founding attempt is under way.
     */
    public void clearRefusalForStartedFounding(BlockPosition bell) {
        this.refusalStageByBell.remove(bell);
    }

    /**
     * Removes all reports, the due time, and any refusal for the bell.
     */
    public void dropBell(BlockPosition bell) {
        this.reportsByVillager.values().removeIf(report -> report.bell().equals(bell));
        this.dueTimeByBell.remove(bell);
        this.refusalStageByBell.remove(bell);
    }

    private SettlementFoundingStatus statusOf(BlockPosition bell, List<VillagerReport> reports) {
        List<UUID> memberSettlementIds = reports.stream()
                .filter(report -> !report.isFoundingTicket())
                .map(VillagerReport::memberOfSettlementId)
                .toList();
        int unassigned = reports.size() - memberSettlementIds.size();
        boolean shareOneSettlement = memberSettlementIds.stream().distinct().count() == 1;
        Stage stage = unassigned < this.minimumResidents
                ? Stage.GATHERING
                : this.refusalStageByBell.getOrDefault(bell, Stage.BEING_FOUNDED);
        return SettlementFoundingStatus.builder()
                .unassignedVillagers(unassigned)
                .stage(stage)
                .membersOfOtherSettlements(memberSettlementIds.size())
                .sharedOtherSettlementId(shareOneSettlement ? memberSettlementIds.getFirst() : null)
                .build();
    }

    private void retryLater(BlockPosition bell, Stage shownRefusal, long gameTime) {
        this.postpone(bell, gameTime + RETRY_DELAY.getTicks());
        if (this.dueTimeByBell.containsKey(bell)) {
            this.refusalStageByBell.put(bell, shownRefusal);
        }
    }

    private void postpone(BlockPosition bell, long dueTime) {
        // A survey can outlast its founding tickets, leaving no wait to postpone
        this.dueTimeByBell.computeIfPresent(bell, (postponed, previousDueTime) -> dueTime);
    }

    /**
     * How a refusal or failure affects the bell's next founding attempt.
     */
    public enum FoundingRefusalAction {

        /**
         * Keeps its tickets, shows that there is too little free land, and is due again after {@link #RETRY_DELAY}.
         */
        RETRY_LATER_SHORT_OF_LAND,

        /**
         * Keeps its tickets, shows that the founding failed, and is due again after {@link #RETRY_DELAY}.
         */
        RETRY_LATER_AFTER_FAILURE,

        /**
         * Keeps the founding tickets and any displayed refusal, and restarts the full wait.
         */
        WAIT_AGAIN,

        /**
         * Clears any displayed refusal because a founding is already under way. Leaves the due time unchanged.
         */
        STAY_DUE,

        /**
         * Is dropped with every report made for it.
         */
        DROP

    }

    /**
     * A villager's most recent report at a bell. A founding ticket reserves no point of interest.
     *
     * @param memberOfSettlementId the villager's settlement, or null for an unassigned villager's founding ticket
     */
    private record VillagerReport(BlockPosition bell, long reportedAt, @Nullable UUID memberOfSettlementId) {

        private boolean isFoundingTicket() {
            return this.memberOfSettlementId == null;
        }

    }

}
