package dev.breezes.settlements.presentation.ui.book.day;

import dev.breezes.settlements.application.ai.agenda.AgendaBlockPosition;
import dev.breezes.settlements.application.ui.book.day.VillagerDayFiller;
import dev.breezes.settlements.application.ui.book.day.VillagerDayFillerEntry;
import dev.breezes.settlements.application.ui.book.day.VillagerDayIdleActivity;
import dev.breezes.settlements.application.ui.book.day.VillagerDayIntendedBehavior;
import dev.breezes.settlements.application.ui.book.day.VillagerDayNoChanceReason;
import dev.breezes.settlements.application.ui.book.day.VillagerDayNow;
import dev.breezes.settlements.application.ui.book.day.VillagerDayNowIdle;
import dev.breezes.settlements.application.ui.book.day.VillagerDayNowRun;
import dev.breezes.settlements.application.ui.book.day.VillagerDayPlan;
import dev.breezes.settlements.application.ui.book.day.VillagerDayPlanBlock;
import dev.breezes.settlements.application.ui.book.day.VillagerDayPlanSnapshot;
import dev.breezes.settlements.application.ui.book.day.VillagerDayProgressSnapshot;
import dev.breezes.settlements.domain.ai.catalog.BehaviorDisplayMetadata;
import dev.breezes.settlements.domain.ai.execution.ExecutionOrigin;
import dev.breezes.settlements.domain.ai.planning.AgendaGapFillingMode;
import dev.breezes.settlements.domain.ai.planning.BackgroundActivity;
import dev.breezes.settlements.domain.world.CivilDateTime;
import dev.breezes.settlements.shared.annotations.functional.ClientSide;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import org.apache.commons.lang3.Validate;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * Assembles Today's Now page from the plan and progress snapshots. What it says depends only on snapshot data.
 */
@ClientSide
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class DayNowAssembly {

    /**
     * Assembles the page for the facts held so far.
     *
     * @param todayPlan the snapshot for today, including when it holds no plan, or null while loading
     * @param progress  progress for the snapshot's plan serial, or null while pending
     * @throws IllegalArgumentException if progress describes another plan serial than the snapshot
     */
    public static DayNow forToday(@Nullable VillagerDayPlanSnapshot todayPlan,
                                  @Nullable VillagerDayProgressSnapshot progress) {
        if (todayPlan == null) {
            return new DayNow(null, null, "", null, null);
        }
        Validate.isTrue(progress == null || progress.planSerial() == todayPlan.planSerial(),
                "Progress must describe the plan the snapshot holds");

        VillagerDayPlan plan = todayPlan.plan();
        VillagerDayNow now = progress == null ? null : progress.now();
        DayNow.Header header = now == null ? null : headerOf(now, plan, progress);
        VillagerDayNowRun run = now instanceof VillagerDayNowRun runningNow ? runningNow : null;

        return new DayNow(
                header,
                run == null ? null : run.recipient(),
                run == null ? "" : reasonToDraw(run),
                plan == null || progress == null ? null : spareTimeOf(plan, progress),
                chanceSectionOf(plan, progress));
    }

    /**
     * A spare-time pick's reason stays off the page, though the plan contract lets it carry one.
     */
    private static String reasonToDraw(VillagerDayNowRun run) {
        return run.origin() == ExecutionOrigin.PLANNED_GAP_FILLING ? "" : run.reason();
    }

    private static DayNow.Header headerOf(VillagerDayNow now,
                                          @Nullable VillagerDayPlan plan,
                                          VillagerDayProgressSnapshot progress) {
        return switch (now) {
            case VillagerDayNowRun run -> new DayNow.Header(new DayNow.Action.Running(run.display()),
                    new DayNow.StatusLine.Since(run.startedAt()));
            case VillagerDayNowIdle idle -> new DayNow.Header(new DayNow.Action.Idle(idle.activity()),
                    idleStatusOf(idle, plan, progress));
        };
    }

    /**
     * The status of an idle state. Work, mingling, free time, and rest are the activities the plan's blocks describe,
     * so they read against the current block. Every other activity, and a day with nothing to read against, says when
     * the state began.
     */
    private static DayNow.StatusLine idleStatusOf(VillagerDayNowIdle idle,
                                                  @Nullable VillagerDayPlan plan,
                                                  VillagerDayProgressSnapshot progress) {
        if (plan != null && describedByBlocks(idle.activity())) {
            int currentIndex = indexOfCurrentBlock(progress);
            if (currentIndex >= 0 && plan.blocks().get(currentIndex).action() != null) {
                return new DayNow.StatusLine.BetweenTasks();
            }
            CivilDateTime until = nextAnchorOrBedtime(plan, progress, currentIndex);
            if (until != null) {
                return new DayNow.StatusLine.Until(until);
            }
        }
        if (idle.since() == null) {
            return new DayNow.StatusLine.Unknown();
        }
        return new DayNow.StatusLine.Since(idle.since());
    }

    private static boolean describedByBlocks(VillagerDayIdleActivity activity) {
        return switch (activity) {
            case WORK, MEET, IDLE, REST -> true;
            case ASLEEP, COMBAT, PANIC, HIDE, PRE_RAID, RAID_HIDE, RAID_CELEBRATE, OTHER -> false;
        };
    }

    /**
     * The anchor of the block after the current one, or the bedtime when none follows. With no current block, the
     * anchor of the first block still ahead. Null when no current block exists and none is ahead.
     */
    @Nullable
    private static CivilDateTime nextAnchorOrBedtime(VillagerDayPlan plan,
                                                     VillagerDayProgressSnapshot progress,
                                                     int currentIndex) {
        List<VillagerDayPlanBlock> blocks = plan.blocks();
        if (currentIndex >= 0) {
            return currentIndex + 1 < blocks.size() ? blocks.get(currentIndex + 1).anchor() : plan.bedtime();
        }
        for (int index = 0; index < blocks.size(); index++) {
            if (progress.standings().get(index).position() == AgendaBlockPosition.AHEAD) {
                return blocks.get(index).anchor();
            }
        }
        return null;
    }

    /**
     * The index of the current block, or -1 when no block is current.
     */
    private static int indexOfCurrentBlock(VillagerDayProgressSnapshot progress) {
        for (int index = 0; index < progress.standings().size(); index++) {
            if (progress.standings().get(index).position() == AgendaBlockPosition.CURRENT) {
                return index;
            }
        }
        return -1;
    }

    /**
     * The strip for the current block's spare time, or null unless that block has no action and its filler names a
     * behavior. A filler of breaks alone has nothing to show.
     */
    @Nullable
    private static DayNow.SpareTime spareTimeOf(VillagerDayPlan plan, VillagerDayProgressSnapshot progress) {
        int currentIndex = indexOfCurrentBlock(progress);
        if (currentIndex < 0) {
            return null;
        }
        VillagerDayPlanBlock block = plan.blocks().get(currentIndex);
        VillagerDayFiller filler = block.filler();
        if (block.action() != null || filler.entries().stream().allMatch(VillagerDayFillerEntry::isBreak)) {
            return null;
        }

        Set<Integer> shownBehaviorIndices = new LinkedHashSet<>();
        for (VillagerDayFillerEntry entry : filler.entries()) {
            if (!entry.isBreak()) {
                shownBehaviorIndices.add(entry.behaviorIndex());
            }
        }
        List<BehaviorDisplayMetadata> behaviorsToShow = new ArrayList<>();
        for (int behaviorIndex : shownBehaviorIndices) {
            behaviorsToShow.add(plan.behaviors().get(behaviorIndex).display());
        }

        boolean restful = block.intention() == BackgroundActivity.REST;
        boolean eachChoiceOnce = filler.mode() == AgendaGapFillingMode.WEIGHTED_RANDOM;
        List<DayNow.Choice> choices = new ArrayList<>();
        Set<VillagerDayFillerEntry> entriesNamed = new LinkedHashSet<>();
        for (VillagerDayFillerEntry entry : filler.entries()) {
            if (eachChoiceOnce && !entriesNamed.add(entry)) {
                continue;
            }
            choices.add(entry.isBreak()
                    ? new DayNow.Choice.OfBreak(restful)
                    : new DayNow.Choice.OfBehavior(plan.behaviors().get(entry.behaviorIndex()).display()));
        }
        return new DayNow.SpareTime(behaviorsToShow, filler.mode(), choices);
    }

    /**
     * The chance section. No plan, or a plan with no chances, says there is nothing in particular, which the plan
     * alone settles, so it holds while progress is pending. Otherwise pending progress claims nothing about which
     * chances are open.
     */
    private static DayNow.ChanceSection chanceSectionOf(@Nullable VillagerDayPlan plan,
                                                        @Nullable VillagerDayProgressSnapshot progress) {
        if (plan == null || plan.chances().isEmpty()) {
            return new DayNow.ChanceSection.Note(DayNow.ChanceSection.Note.Kind.NOTHING_IN_PARTICULAR);
        }
        if (progress == null) {
            return new DayNow.ChanceSection.Pending();
        }

        List<DayNow.OpenChance> openChances = new ArrayList<>();
        for (int index = 0; index < plan.chances().size(); index++) {
            if (progress.openChances().get(index)) {
                VillagerDayIntendedBehavior chance = plan.chances().get(index);
                openChances.add(new DayNow.OpenChance(index, plan.behaviors().get(chance.behaviorIndex()).display(),
                        chance.reason()));
            }
        }
        if (!openChances.isEmpty()) {
            return new DayNow.ChanceSection.Open(openChances);
        }

        VillagerDayNoChanceReason noChanceReason = progress.noChanceReason();
        Validate.validState(noChanceReason != null, "Progress with chances and none open gives a reason");
        return new DayNow.ChanceSection.Note(switch (noChanceReason) {
            case ASLEEP -> DayNow.ChanceSection.Note.Kind.CLOSED_ASLEEP;
            case REST -> DayNow.ChanceSection.Note.Kind.CLOSED_REST;
            case NOT_NOW -> DayNow.ChanceSection.Note.Kind.CLOSED_NOT_NOW;
        });
    }

}
