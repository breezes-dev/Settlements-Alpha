package dev.breezes.settlements.presentation.ui.book.day;

import dev.breezes.settlements.shared.annotations.functional.ClientSide;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;

import javax.annotation.Nonnull;
import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * The words of the Now page: translatable text for the header, the recipient, the spare-time strip, the chance
 * section, and the header's narration. Times are 24-hour clock readings in every language.
 */
@ClientSide
@NoArgsConstructor(access = AccessLevel.PRIVATE)
final class DayNowText {

    private static final String KEY_PREFIX = "ui.settlements.book.day.";

    static Component actionText(@Nonnull DayNow.Action action) {
        return switch (action) {
            case DayNow.Action.Running running -> Component.translatable(running.display().displayNameKey());
            case DayNow.Action.Idle idle ->
                    Component.translatable(KEY_PREFIX + "activity." + idle.activity().name().toLowerCase(Locale.ROOT));
        };
    }

    /**
     * The header's second line, empty when the state's start is unknown.
     */
    static Component statusText(@Nonnull DayNow.StatusLine status) {
        return switch (status) {
            case DayNow.StatusLine.Since since ->
                    Component.translatable(KEY_PREFIX + "now.since", DayAgendaText.clockText(since.time()));
            case DayNow.StatusLine.Until until ->
                    Component.translatable(KEY_PREFIX + "now.until", DayAgendaText.clockText(until.time()));
            case DayNow.StatusLine.BetweenTasks ignored -> Component.translatable(KEY_PREFIX + "now.between_tasks");
            case DayNow.StatusLine.Unknown ignored -> Component.empty();
        };
    }

    static Component recipientText(@Nonnull String recipientName) {
        return Component.translatable(KEY_PREFIX + "now.with_recipient", recipientName);
    }

    /**
     * What the header says to the narrator: the action, then the status when it has words, the recipient, and the
     * reason, each present part after the separator.
     *
     * @param recipientText the recipient's text, or null when none is drawn
     * @param reason        the reason drawn, empty when none is
     */
    static Component narrationOf(@Nonnull DayNow.Header header, @Nullable Component recipientText,
                                 @Nonnull String reason) {
        List<Component> parts = new ArrayList<>();
        parts.add(actionText(header.action()));
        if (!(header.status() instanceof DayNow.StatusLine.Unknown)) {
            parts.add(statusText(header.status()));
        }
        if (recipientText != null) {
            parts.add(recipientText);
        }
        if (!reason.isEmpty()) {
            parts.add(Component.literal(reason));
        }
        return Component.translatable(KEY_PREFIX + "narration.now", joined(parts, "narration.separator"));
    }

    static Component spareTimeLabel() {
        return Component.translatable(KEY_PREFIX + "spare_time.label");
    }

    /**
     * The spare time's filler as a sentence. A weighted filler's choices are joined by "or". A repeated filler's are
     * joined by "then" and said to come in turn.
     */
    static Component spareTimeSentence(@Nonnull DayNow.SpareTime spareTime) {
        List<Component> choices = spareTime.choices().stream().map(DayNowText::choiceText).toList();
        return switch (spareTime.mode()) {
            case WEIGHTED_RANDOM -> Component.translatable(KEY_PREFIX + "spare_time.sentence",
                    joined(choices, "spare_time.or"));
            case REPEAT_SEQUENCE -> Component.translatable(KEY_PREFIX + "spare_time.sentence",
                    Component.translatable(KEY_PREFIX + "spare_time.in_turn", joined(choices, "spare_time.then")));
            case AMBIENT -> throw new IllegalStateException("Spare time has no ambient mode");
        };
    }

    static Component chanceHeading() {
        return Component.translatable(KEY_PREFIX + "chance.heading");
    }

    static Component chanceNoteText(@Nonnull DayNow.ChanceSection.Note.Kind kind) {
        return Component.translatable(KEY_PREFIX + switch (kind) {
            case NOTHING_IN_PARTICULAR -> "chance.none";
            case CLOSED_ASLEEP -> "chance.closed.asleep";
            case CLOSED_REST -> "chance.closed.rest";
            case CLOSED_NOT_NOW -> "chance.closed.not_now";
        });
    }

    private static Component choiceText(DayNow.Choice choice) {
        return switch (choice) {
            case DayNow.Choice.OfBehavior behavior -> Component.translatable(behavior.display().displayNameKey());
            case DayNow.Choice.OfBreak ofBreak ->
                    Component.translatable(KEY_PREFIX + (ofBreak.restful() ? "spare_time.rest" : "spare_time.break"));
        };
    }

    /**
     * The parts in order, each after the first preceded by the translated separator.
     */
    private static Component joined(List<Component> parts, String separatorKeySuffix) {
        MutableComponent joined = Component.empty();
        for (int index = 0; index < parts.size(); index++) {
            if (index > 0) {
                joined.append(Component.translatable(KEY_PREFIX + separatorKeySuffix));
            }
            joined.append(parts.get(index));
        }
        return joined;
    }

}
