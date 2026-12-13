package dev.breezes.settlements.presentation.ui.book.day;

import com.google.gson.JsonObject;
import dev.breezes.settlements.application.ui.book.day.VillagerDayFixtures;
import dev.breezes.settlements.application.ui.book.day.VillagerDayIdleActivity;
import dev.breezes.settlements.domain.ai.catalog.BehaviorDisplayMetadata;
import dev.breezes.settlements.domain.ai.planning.AgendaGapFillingMode;
import dev.breezes.settlements.domain.world.CivilDateTime;
import net.minecraft.network.chat.Component;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.ValueSource;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

import static dev.breezes.settlements.presentation.ui.book.day.DayTestLanguage.translationKeysOf;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class DayNowTextTest {

    private static final String PREFIX = "ui.settlements.book.day.";
    private static final CivilDateTime TIME = VillagerDayFixtures.at(7_500);
    private static final BehaviorDisplayMetadata FISHING = VillagerDayFixtures.behavior("fishing").display();
    private static final BehaviorDisplayMetadata WALK_DOG = VillagerDayFixtures.behavior("walk_dog").display();

    private static final DayNow.Header RUNNING_HEADER = new DayNow.Header(new DayNow.Action.Running(FISHING),
            new DayNow.StatusLine.Since(TIME));

    @Test
    void action_aRunIsNamedByItsDisplayKey() {
        // Act
        Component text = DayNowText.actionText(new DayNow.Action.Running(FISHING));

        // Assert
        assertEquals(List.of(FISHING.displayNameKey()), translationKeysOf(text));
    }

    @ParameterizedTest
    @EnumSource(VillagerDayIdleActivity.class)
    void action_anIdleActivityIsNamedByItsOwnKey(VillagerDayIdleActivity activity) {
        // Act
        Component text = DayNowText.actionText(new DayNow.Action.Idle(activity));

        // Assert
        assertEquals(List.of(PREFIX + "activity." + activity.name().toLowerCase()), translationKeysOf(text));
    }

    @Test
    void status_eachKindIsNamedByItsOwnKeyAndAnUnknownStartHasNoWords() {
        assertEquals(List.of(PREFIX + "now.since"),
                translationKeysOf(DayNowText.statusText(new DayNow.StatusLine.Since(TIME))));
        assertEquals(List.of(PREFIX + "now.until"),
                translationKeysOf(DayNowText.statusText(new DayNow.StatusLine.Until(TIME))));
        assertEquals(List.of(PREFIX + "now.between_tasks"),
                translationKeysOf(DayNowText.statusText(new DayNow.StatusLine.BetweenTasks())));
        assertEquals(List.of(), translationKeysOf(DayNowText.statusText(new DayNow.StatusLine.Unknown())));
    }

    @Test
    void narration_namesTheActionStatusRecipientAndReasonInOrderBetweenSeparators() {
        // Arrange
        Component recipient = DayNowText.recipientText("Bram");

        // Act
        Component narration = DayNowText.narrationOf(RUNNING_HEADER, recipient, "The wool is ready");

        // Assert
        assertEquals(List.of(PREFIX + "narration.now", FISHING.displayNameKey(), PREFIX + "narration.separator",
                        PREFIX + "now.since", PREFIX + "narration.separator", PREFIX + "now.with_recipient",
                        PREFIX + "narration.separator"),
                translationKeysOf(narration));
        assertEquals(3, separatorCountOf(narration));
    }

    @Test
    void narration_leavesOutWhatIsNotDrawn() {
        // Arrange
        DayNow.Header unknownStart = new DayNow.Header(new DayNow.Action.Idle(VillagerDayIdleActivity.ASLEEP),
                new DayNow.StatusLine.Unknown());

        // Act
        Component narration = DayNowText.narrationOf(unknownStart, null, "");

        // Assert
        assertEquals(List.of(PREFIX + "narration.now", PREFIX + "activity.asleep"), translationKeysOf(narration));
    }

    @Test
    void spareTimeSentence_weighted_joinsEachChoiceWithOr() {
        // Arrange
        DayNow.SpareTime spareTime = new DayNow.SpareTime(List.of(FISHING), AgendaGapFillingMode.WEIGHTED_RANDOM,
                List.of(new DayNow.Choice.OfBehavior(FISHING), new DayNow.Choice.OfBreak(false)));

        // Act
        Component sentence = DayNowText.spareTimeSentence(spareTime);

        // Assert
        assertEquals(List.of(PREFIX + "spare_time.sentence", FISHING.displayNameKey(), PREFIX + "spare_time.or",
                PREFIX + "spare_time.break"), translationKeysOf(sentence));
    }

    @Test
    void spareTimeSentence_repeated_joinsEntriesWithThenAndSaysInTurn() {
        // Arrange
        DayNow.SpareTime spareTime = new DayNow.SpareTime(List.of(WALK_DOG), AgendaGapFillingMode.REPEAT_SEQUENCE,
                List.of(new DayNow.Choice.OfBehavior(WALK_DOG), new DayNow.Choice.OfBreak(true)));

        // Act
        Component sentence = DayNowText.spareTimeSentence(spareTime);

        // Assert
        assertEquals(List.of(PREFIX + "spare_time.sentence", PREFIX + "spare_time.in_turn", WALK_DOG.displayNameKey(),
                PREFIX + "spare_time.then", PREFIX + "spare_time.rest"), translationKeysOf(sentence));
    }

    @ParameterizedTest
    @EnumSource(DayNow.ChanceSection.Note.Kind.class)
    void chanceNote_eachKindIsNamedByItsOwnKey(DayNow.ChanceSection.Note.Kind kind) {
        // Act
        Component text = DayNowText.chanceNoteText(kind);

        // Assert
        assertEquals(List.of(PREFIX + switch (kind) {
            case NOTHING_IN_PARTICULAR -> "chance.none";
            case CLOSED_ASLEEP -> "chance.closed.asleep";
            case CLOSED_REST -> "chance.closed.rest";
            case CLOSED_NOT_NOW -> "chance.closed.not_now";
        }), translationKeysOf(text));
    }

    @ParameterizedTest
    @ValueSource(strings = {"en_us", "zh_cn"})
    void everyKeyTheNowPageUses_isDeclaredInEachLanguageFile(String languageCode) throws IOException {
        // Arrange
        JsonObject lang = DayTestLanguage.languageFile(languageCode);
        List<String> keys = new ArrayList<>();
        for (VillagerDayIdleActivity activity : VillagerDayIdleActivity.values()) {
            keys.addAll(translationKeysOf(DayNowText.actionText(new DayNow.Action.Idle(activity))));
        }
        for (DayNow.StatusLine status : List.of(new DayNow.StatusLine.Since(TIME), new DayNow.StatusLine.Until(TIME),
                new DayNow.StatusLine.BetweenTasks())) {
            keys.addAll(translationKeysOf(DayNowText.statusText(status)));
        }
        keys.addAll(translationKeysOf(DayNowText.recipientText("Bram")));
        keys.addAll(translationKeysOf(DayNowText.narrationOf(RUNNING_HEADER, DayNowText.recipientText("Bram"), "r")));
        keys.addAll(translationKeysOf(DayNowText.spareTimeLabel()));
        keys.addAll(translationKeysOf(DayNowText.chanceHeading()));
        for (DayNow.ChanceSection.Note.Kind kind : DayNow.ChanceSection.Note.Kind.values()) {
            keys.addAll(translationKeysOf(DayNowText.chanceNoteText(kind)));
        }
        for (AgendaGapFillingMode mode : List.of(AgendaGapFillingMode.WEIGHTED_RANDOM,
                AgendaGapFillingMode.REPEAT_SEQUENCE)) {
            keys.addAll(translationKeysOf(DayNowText.spareTimeSentence(new DayNow.SpareTime(List.of(FISHING), mode,
                    List.of(new DayNow.Choice.OfBehavior(FISHING), new DayNow.Choice.OfBreak(false),
                            new DayNow.Choice.OfBreak(true))))));
        }

        // Act & Assert
        for (String key : keys) {
            if (key.startsWith(PREFIX)) {
                assertTrue(lang.has(key), languageCode + ".json lacks " + key);
            }
        }
    }

    private static long separatorCountOf(Component narration) {
        return translationKeysOf(narration).stream().filter((PREFIX + "narration.separator")::equals).count();
    }

}
