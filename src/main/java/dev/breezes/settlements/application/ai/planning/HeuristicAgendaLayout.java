package dev.breezes.settlements.application.ai.planning;

import dev.breezes.settlements.domain.ai.planning.DaySleepSchedule;
import dev.breezes.settlements.domain.ai.planning.PlanningBundle;
import dev.breezes.settlements.domain.ai.schedule.BackgroundActivityRhythm;
import dev.breezes.settlements.domain.time.GameTicks;
import lombok.AccessLevel;
import lombok.Builder;
import lombok.NoArgsConstructor;
import org.apache.commons.lang3.Validate;

import java.util.ArrayList;
import java.util.List;
import java.util.TreeSet;

/**
 * Lays out nominal agenda anchors and their nonempty portions within the exact waking window.
 */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
final class HeuristicAgendaLayout {

    private static final int MIN_BLOCK_SPAN_TICKS = GameTicks.minutes(30).getTicksAsInt();
    private static final int MAX_BLOCK_SPAN_TICKS = GameTicks.minutes(120).getTicksAsInt();

    /**
     * Places the ordered fixed anchors and waking and work boundaries, with room for additional blocks in long spans.
     * Fixed anchors must be within the nominal waking window.
     */
    static List<BlockWindow> build(DaySleepSchedule sleepSchedule,
                                   BackgroundActivityRhythm rhythm,
                                   List<Integer> fixedAnchors) {
        int nominalWake = sleepSchedule.nominalWake().getCivilTick();
        int nominalBedtime = sleepSchedule.nominalBedtime().getCivilTick();
        int workStart = snapBoundary(rhythm.idleEndCivil(), fixedAnchors);
        int workEnd = snapBoundary(rhythm.meetStartCivil(), fixedAnchors);
        boolean hasWorkStretch = rhythm.idleEndCivil() < rhythm.meetStartCivil() && workStart < workEnd;

        TreeSet<Integer> anchorSet = new TreeSet<>(fixedAnchors);
        anchorSet.add(snapBoundary(nominalWake, fixedAnchors));
        if (hasWorkStretch) {
            anchorSet.add(workStart);
            anchorSet.add(workEnd);
        }
        anchorSet.removeIf(anchor -> anchor >= nominalBedtime);
        List<Integer> anchors = subdivide(new ArrayList<>(anchorSet), nominalBedtime);

        // Preserve the civil anchors for coordinated activity while sizing each block against actual waking time.
        int exactWake = sleepSchedule.wake().civilTick();
        int exactBedtime = sleepSchedule.bedtime().civilTick();
        List<BlockWindow> windows = new ArrayList<>(anchors.size());
        for (int index = 0; index < anchors.size(); index++) {
            int anchor = anchors.get(index);
            int nextAnchor = index + 1 < anchors.size() ? anchors.get(index + 1) : exactBedtime;
            int usableStart = Math.max(anchor, exactWake);
            int usableEnd = Math.min(nextAnchor, exactBedtime);
            if (usableStart < usableEnd) {
                windows.add(BlockWindow.builder()
                        .anchorTick(anchor)
                        .usableStartTick(usableStart)
                        .usableEndTick(usableEnd)
                        .workBlock(hasWorkStretch && anchor >= workStart && anchor < workEnd)
                        .build());
            }
        }
        return windows;
    }

    private static int snapBoundary(int boundary, List<Integer> fixedAnchors) {
        // Give the fixed action and the boundary one block when the gap between them would be too short.
        for (int fixedAnchor : fixedAnchors) {
            if (Math.abs(boundary - fixedAnchor) < MIN_BLOCK_SPAN_TICKS) {
                return fixedAnchor;
            }
        }
        return boundary;
    }

    private static List<Integer> subdivide(List<Integer> anchors, int nominalBedtime) {
        Validate.isTrue(anchors.size() <= PlanningBundle.MAX_AGENDA_BLOCK_COUNT,
                "Agenda has %d required anchors, at most %d are allowed", anchors.size(), PlanningBundle.MAX_AGENDA_BLOCK_COUNT);
        List<Integer> blocks = new ArrayList<>(anchors.size());
        // Reserve space for every required anchor before spending any capacity on subdivisions.
        int splitBudget = PlanningBundle.MAX_AGENDA_BLOCK_COUNT - anchors.size();
        for (int index = 0; index < anchors.size(); index++) {
            int start = anchors.get(index);
            blocks.add(start);

            int span = (index + 1 < anchors.size() ? anchors.get(index + 1) : nominalBedtime) - start;
            int parts = Math.ceilDiv(span, MAX_BLOCK_SPAN_TICKS);
            int extraBlocks = parts - 1;
            if (extraBlocks > 0 && extraBlocks <= splitBudget) {
                for (int part = 1; part < parts; part++) {
                    blocks.add(start + span * part / parts);
                }
                splitBudget -= extraBlocks;
            }
        }
        return blocks;
    }

    @Builder
    record BlockWindow(int anchorTick, int usableStartTick, int usableEndTick, boolean workBlock) {

        int usableSpanTicks() {
            return this.usableEndTick - this.usableStartTick;
        }

    }

}
