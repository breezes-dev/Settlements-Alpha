package dev.breezes.settlements.presentation.ui.book.day;

import com.google.gson.JsonObject;
import dev.breezes.settlements.application.ui.book.day.VillagerDayFixtures;
import dev.breezes.settlements.application.ui.book.day.VillagerDayOutcome;
import dev.breezes.settlements.application.ui.book.day.VillagerDayPlan;
import dev.breezes.settlements.domain.ai.execution.ExecutionOrigin;
import dev.breezes.settlements.domain.ai.planning.BackgroundActivity;
import dev.breezes.settlements.domain.ai.planning.PlanAuthor;
import dev.breezes.settlements.domain.ai.schedule.PlanDayType;
import dev.breezes.settlements.domain.world.CivilDateTime;
import dev.breezes.settlements.presentation.ui.pages.PageRuleGlyph;
import dev.breezes.settlements.presentation.ui.pages.PageStatusMark;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

import java.io.IOException;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

import static dev.breezes.settlements.presentation.ui.book.day.DayTestLanguage.translationKeysOf;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class DayAgendaTextTest {

    private static final String PREFIX = "ui.settlements.book.day.";
    private static final CivilDateTime TIME = VillagerDayFixtures.at(7500);

    private static final Map<VillagerDayOutcome, String> PLAN_ROW_HOVER_KEYS = new EnumMap<>(Map.of(
            VillagerDayOutcome.FINISHED, "hover.ended_at",
            VillagerDayOutcome.CUT_SHORT, "hover.cut_short",
            VillagerDayOutcome.INTERRUPTED, "hover.interrupted",
            VillagerDayOutcome.STOPPED, "hover.stopped",
            VillagerDayOutcome.NO_TIME, "hover.no_time",
            VillagerDayOutcome.OFF_HOURS, "hover.off_hours",
            VillagerDayOutcome.SKIPPED, "hover.skipped",
            VillagerDayOutcome.COULD_NOT, "hover.could_not"));

    private static final Map<VillagerDayOutcome, String> RUN_ROW_HOVER_KEYS = new EnumMap<>(Map.of(
            VillagerDayOutcome.FINISHED, "hover.ended_at",
            VillagerDayOutcome.CUT_SHORT, "hover.cut_short_at",
            VillagerDayOutcome.INTERRUPTED, "hover.interrupted_at",
            VillagerDayOutcome.STOPPED, "hover.stopped_at",
            VillagerDayOutcome.NO_TIME, "hover.not_started_by",
            VillagerDayOutcome.OFF_HOURS, "hover.outside_waking_hours",
            VillagerDayOutcome.SKIPPED, "hover.skipped_at",
            VillagerDayOutcome.COULD_NOT, "hover.could_not_at"));

    @Test
    void heading_withNoPlan_isTheAgendaAlone() {
        // Act
        List<String> keys = translationKeysOf(DayAgendaText.headingText(null));

        // Assert
        assertEquals(List.of(PREFIX + "agenda.heading"), keys);
    }

    @ParameterizedTest
    @EnumSource(PlanAuthor.class)
    void heading_namesThePlanDaysTypeWhoeverWroteThePlan(PlanAuthor author) {
        // Arrange
        VillagerDayPlan workDay = VillagerDayFixtures.planBuilder().author(author).dayType(PlanDayType.WORK_DAY)
                .build();
        VillagerDayPlan restDay = VillagerDayFixtures.planBuilder().author(author).dayType(PlanDayType.REST_DAY)
                .build();

        // Act
        List<String> workDayKeys = translationKeysOf(DayAgendaText.headingText(workDay));
        List<String> restDayKeys = translationKeysOf(DayAgendaText.headingText(restDay));

        // Assert
        assertEquals(List.of(PREFIX + "agenda.heading_with_day_type", PREFIX + "day_type.work"), workDayKeys);
        assertEquals(List.of(PREFIX + "agenda.heading_with_day_type", PREFIX + "day_type.rest"), restDayKeys);
    }

    @ParameterizedTest
    @EnumSource(VillagerDayOutcome.class)
    void planRowHover_namesThePlannedTimeThenTheOutcomesWords(VillagerDayOutcome outcome) {
        // Arrange
        DayAgendaRow.PlanRow row = planRowWith(new DayAgendaPlanRowStatusWords.PlanRowEnding(outcome,
                outcome == VillagerDayOutcome.FINISHED ? TIME : null));

        // Act
        Component hover = DayAgendaText.planRowHoverText(row);

        // Assert
        assertEquals(List.of(PREFIX + "hover.planned_for", PREFIX + PLAN_ROW_HOVER_KEYS.get(outcome)),
                translationKeysOf(hover));
    }

    @Test
    void planRowHover_withNoStatusClaim_holdsOnlyThePlannedTime() {
        // Arrange
        DayAgendaRow.PlanRow row = DayAgendaRow.PlanRow.builder()
                .key(new DayAgendaRowKey.Block(0))
                .display(VillagerDayFixtures.behavior("shear_sheep").display())
                .plannedFor(TIME)
                .reason("")
                .build();

        // Act
        Component hover = DayAgendaText.planRowHoverText(row);

        // Assert
        assertEquals(List.of(PREFIX + "hover.planned_for"), translationKeysOf(hover));
    }

    @Test
    void planRowHover_forStandingsThatHaveNoOutcome_namesTheStanding() {
        assertEquals(List.of(PREFIX + "hover.planned_for", PREFIX + "hover.coming_up"),
                translationKeysOf(DayAgendaText.planRowHoverText(
                        planRowWith(new DayAgendaPlanRowStatusWords.ComingUp()))));
        assertEquals(List.of(PREFIX + "hover.planned_for", PREFIX + "hover.waiting"),
                translationKeysOf(DayAgendaText.planRowHoverText(
                        planRowWith(new DayAgendaPlanRowStatusWords.Waiting()))));
        assertEquals(List.of(PREFIX + "hover.planned_for", PREFIX + "hover.running_since"),
                translationKeysOf(DayAgendaText.planRowHoverText(
                        planRowWith(new DayAgendaRunningSince(TIME)))));
    }

    @ParameterizedTest
    @EnumSource(VillagerDayOutcome.class)
    void runRowHover_namesTheOutcomesOwnWords(VillagerDayOutcome outcome) {
        // Arrange
        DayAgendaRow.RunRow row = runRowWith(new DayAgendaRunRowStatusWords.RunRowEnding(outcome,
                outcome == VillagerDayOutcome.OFF_HOURS ? null : TIME));

        // Act
        Component hover = DayAgendaText.runRowHoverText(row);

        // Assert
        assertEquals(List.of(PREFIX + RUN_ROW_HOVER_KEYS.get(outcome)), translationKeysOf(hover));
    }

    @Test
    void runRowHover_whileRunning_namesWhenItStarted() {
        // Act
        Component hover = DayAgendaText.runRowHoverText(runRowWith(new DayAgendaRunningSince(TIME)));

        // Assert
        assertEquals(List.of(PREFIX + "hover.running_since"), translationKeysOf(hover));
    }

    @ParameterizedTest
    @EnumSource(BackgroundActivity.class)
    void blockRuleLabel_isNamedByTheIntention(BackgroundActivity intention) {
        // Act
        Component label = DayAgendaText.ruleLabel(ruleOf(DayAgendaRow.Rule.Kind.BLOCK, intention));

        // Assert
        assertEquals(List.of(PREFIX + "rule", PREFIX + "rule." + switch (intention) {
            case WORK -> "work";
            case MEET -> "meet";
            case IDLE -> "idle";
            case REST -> "rest";
        }), translationKeysOf(label));
    }

    @Test
    void ruleLabel_forEveryOtherKind_isNamedByTheKind() {
        assertEquals(List.of(PREFIX + "rule", PREFIX + "rule.spare"),
                translationKeysOf(DayAgendaText.ruleLabel(ruleOf(DayAgendaRow.Rule.Kind.BLOCK, null))));
        assertEquals(List.of(PREFIX + "rule", PREFIX + "rule.up"),
                translationKeysOf(DayAgendaText.ruleLabel(ruleOf(DayAgendaRow.Rule.Kind.UP, null))));
        assertEquals(List.of(PREFIX + "rule", PREFIX + "rule.bed"),
                translationKeysOf(DayAgendaText.ruleLabel(ruleOf(DayAgendaRow.Rule.Kind.BED, null))));
        assertEquals(List.of(PREFIX + "rule", PREFIX + "rule.new_plan"),
                translationKeysOf(DayAgendaText.ruleLabel(ruleOf(DayAgendaRow.Rule.Kind.NEW_PLAN, null))));
    }

    @ParameterizedTest
    @EnumSource(ExecutionOrigin.class)
    void origin_withAndWithoutARecipient_sayTheSameThingInTheirOwnKeys(ExecutionOrigin origin) {
        // Act
        List<String> withoutRecipient = translationKeysOf(DayAgendaText.originText(origin));
        List<String> withRecipient = translationKeysOf(DayAgendaText.originWithRecipientText(origin, "Bram"));

        // Assert
        assertEquals(1, withoutRecipient.size());
        assertEquals(1, withRecipient.size());
        assertEquals(withoutRecipient.get(0).substring((PREFIX + "origin.").length()),
                withRecipient.get(0).substring((PREFIX + "origin_with_recipient.").length()));
    }

    @Test
    void notes_nameTheirKindAndOnlyTheCoverageNoteTakesATime() {
        for (DayAgendaRow.Note.Kind kind : DayAgendaRow.Note.Kind.values()) {
            // Arrange
            DayAgendaRow.Note note = DayAgendaRow.Note.builder()
                    .key(DayAgendaRowKey.Fixed.NO_PLAN)
                    .kind(kind)
                    .time(kind == DayAgendaRow.Note.Kind.RECORDING_BEGAN ? TIME : null)
                    .build();

            // Act
            List<String> keys = translationKeysOf(DayAgendaText.noteText(note));

            // Assert
            assertEquals(1, keys.size());
            assertEquals(kind == DayAgendaRow.Note.Kind.RECORDING_BEGAN ? 1 : 0, argumentCountOf(
                    DayAgendaText.noteText(note)));
        }
    }

    @Test
    void everyKeyTheAgendaWordsUse_isDeclaredInTheBaselineLanguageFile() throws IOException {
        // Arrange
        JsonObject lang = DayTestLanguage.languageFile("en_us");
        List<String> keys = new ArrayList<>(translationKeysOf(DayAgendaText.headingText(null)));
        for (PlanDayType dayType : PlanDayType.values()) {
            keys.addAll(translationKeysOf(DayAgendaText.headingText(
                    VillagerDayFixtures.planBuilder().dayType(dayType).build())));
        }
        for (VillagerDayOutcome outcome : VillagerDayOutcome.values()) {
            keys.addAll(translationKeysOf(DayAgendaText.planRowHoverText(planRowWith(
                    new DayAgendaPlanRowStatusWords.PlanRowEnding(outcome,
                            outcome == VillagerDayOutcome.FINISHED ? TIME : null)))));
            keys.addAll(translationKeysOf(DayAgendaText.runRowHoverText(runRowWith(
                    new DayAgendaRunRowStatusWords.RunRowEnding(outcome,
                            outcome == VillagerDayOutcome.OFF_HOURS ? null : TIME)))));
        }
        keys.addAll(translationKeysOf(DayAgendaText.planRowHoverText(
                planRowWith(new DayAgendaPlanRowStatusWords.ComingUp()))));
        keys.addAll(translationKeysOf(DayAgendaText.planRowHoverText(
                planRowWith(new DayAgendaPlanRowStatusWords.Waiting()))));
        keys.addAll(translationKeysOf(DayAgendaText.runRowHoverText(runRowWith(new DayAgendaRunningSince(TIME)))));
        for (DayAgendaRow.Rule.Kind kind : DayAgendaRow.Rule.Kind.values()) {
            keys.addAll(translationKeysOf(DayAgendaText.ruleLabel(ruleOf(kind, null))));
        }
        for (BackgroundActivity intention : BackgroundActivity.values()) {
            keys.addAll(translationKeysOf(DayAgendaText.ruleLabel(ruleOf(DayAgendaRow.Rule.Kind.BLOCK, intention))));
        }
        for (ExecutionOrigin origin : ExecutionOrigin.values()) {
            keys.addAll(translationKeysOf(DayAgendaText.originText(origin)));
            keys.addAll(translationKeysOf(DayAgendaText.originWithRecipientText(origin, "Bram")));
        }
        for (DayAgendaRow.Note.Kind kind : DayAgendaRow.Note.Kind.values()) {
            keys.addAll(translationKeysOf(DayAgendaText.noteText(DayAgendaRow.Note.builder()
                    .key(DayAgendaRowKey.Fixed.NO_PLAN)
                    .kind(kind)
                    .time(kind == DayAgendaRow.Note.Kind.RECORDING_BEGAN ? TIME : null)
                    .build())));
        }

        // Act & Assert
        for (String key : keys) {
            assertTrue(lang.has(key), "The baseline language file lacks " + key);
        }
    }

    private static DayAgendaRow.PlanRow planRowWith(DayAgendaPlanRowStatusWords words) {
        return DayAgendaRow.PlanRow.builder()
                .key(new DayAgendaRowKey.Block(0))
                .display(VillagerDayFixtures.behavior("shear_sheep").display())
                .plannedFor(TIME)
                .mark(PageStatusMark.FINISHED)
                .statusWords(words)
                .reason("")
                .build();
    }

    private static DayAgendaRow.RunRow runRowWith(DayAgendaRunRowStatusWords words) {
        return DayAgendaRow.RunRow.builder()
                .key(DayAgendaRowKey.Fixed.RUNNING_RUN)
                .display(VillagerDayFixtures.behavior("fishing").display())
                .time(TIME)
                .mark(PageStatusMark.FINISHED)
                .statusWords(words)
                .secondText(new DayAgendaRunSecondText.HowItCameAbout(ExecutionOrigin.SITUATIONAL, null))
                .build();
    }

    private static DayAgendaRow.Rule ruleOf(DayAgendaRow.Rule.Kind kind, BackgroundActivity intention) {
        return DayAgendaRow.Rule.builder()
                .key(DayAgendaRowKey.Fixed.UP)
                .kind(kind)
                .intention(intention)
                .glyph(PageRuleGlyph.SUN)
                .time(TIME)
                .build();
    }

    private static int argumentCountOf(Component component) {
        return ((TranslatableContents) component.getContents()).getArgs().length;
    }

}
