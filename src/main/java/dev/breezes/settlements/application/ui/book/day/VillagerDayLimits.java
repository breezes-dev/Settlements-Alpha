package dev.breezes.settlements.application.ui.book.day;

import dev.breezes.settlements.domain.ai.catalog.BehaviorDisplayMetadata;
import dev.breezes.settlements.domain.ai.catalog.BehaviorKey;
import dev.breezes.settlements.domain.ai.execution.ActionRecipient;
import dev.breezes.settlements.domain.ai.execution.VillagerDayRecord;
import dev.breezes.settlements.domain.ai.planning.AgendaGapFilling.RepeatSequenceFilling;
import dev.breezes.settlements.domain.ai.planning.AgendaGapFilling.WeightedRandomFilling;
import dev.breezes.settlements.domain.ai.planning.PlanningBundle;
import dev.breezes.settlements.domain.ai.planning.invocation.AgendaInvocation;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import net.minecraft.world.inventory.AnvilMenu;
import org.apache.commons.lang3.Validate;

/**
 * The wire limits for Day snapshots, each derived from the domain limit of the value it carries, and the checks of
 * shared values against them.
 */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class VillagerDayLimits {

    /**
     * The wire limit for display name keys, item ids, and entity type ids, in chars.
     */
    public static final int MAX_KEY_LENGTH = 128;

    /**
     * The wire limit for behavior keys, in chars.
     */
    public static final int MAX_BEHAVIOR_KEY_LENGTH = BehaviorKey.MAX_ID_LENGTH;

    /**
     * Maximum reason length in UTF-16 code units. Two units per code point let every valid reason fit.
     */
    public static final int MAX_REASON_LENGTH = AgendaInvocation.MAX_REASON_CODE_POINTS * 2;

    /**
     * Maximum length of a recipient name's text in code points.
     */
    public static final int MAX_RECIPIENT_NAME_CODE_POINTS = AnvilMenu.MAX_NAME_LENGTH;

    /**
     * Maximum length of a recipient name's text in UTF-16 code units.
     * Two units per code point let every valid text fit.
     */
    public static final int MAX_RECIPIENT_NAME_LENGTH = MAX_RECIPIENT_NAME_CODE_POINTS * 2;

    public static final int MAX_BLOCKS = PlanningBundle.MAX_AGENDA_BLOCK_COUNT;

    public static final int MAX_CHANCES = PlanningBundle.MAX_SITUATIONAL_INTENTION_COUNT;

    /**
     * Most entries one block's filler holds: the larger of the two filler kinds' limits.
     */
    public static final int MAX_FILLER_ENTRIES =
            Math.max(RepeatSequenceFilling.MAX_SEQUENCE_LENGTH, WeightedRandomFilling.MAX_CHOICE_COUNT);

    public static final int MAX_RECORD_ENTRIES = VillagerDayRecord.MAX_ENTRIES;

    /**
     * Enough space in the plan's behavior table for every block action, filler entry, and chance to name a
     * different behavior.
     */
    public static final int MAX_PLAN_BEHAVIORS = MAX_BLOCKS * (1 + MAX_FILLER_ENTRIES) + MAX_CHANCES;

    /**
     * Most behaviors a record's table holds, enough for every entry to be a deed naming a different behavior.
     */
    public static final int MAX_RECORD_BEHAVIORS = MAX_RECORD_ENTRIES;

    /**
     * Checks the recipient's entity type id and the text of its optional name against their limits.
     *
     * @param recipient the non-null recipient to check
     * @param holder    the label to include in a failure message
     * @throws IllegalArgumentException if the type id or the text of a present name exceeds its limit
     */
    public static void requireRecipientWithinLimits(ActionRecipient recipient, String holder) {
        Validate.isTrue(recipient.entityTypeId().length() <= MAX_KEY_LENGTH,
                "%s recipient entity type id must be at most %d chars", holder, MAX_KEY_LENGTH);
        Validate.isTrue(recipient.name() == null || recipient.name().text().length() <= MAX_RECIPIENT_NAME_LENGTH,
                "%s recipient name must be at most %d chars", holder, MAX_RECIPIENT_NAME_LENGTH);
    }

    /**
     * Checks the display name key and the icon item id's text form against their wire limit.
     *
     * @param display the non-null display metadata to check
     * @param holder  the label to include in a failure message
     * @throws IllegalArgumentException if the display name key or the icon item id's text form exceeds the wire limit
     */
    public static void requireDisplayWithinLimits(BehaviorDisplayMetadata display, String holder) {
        Validate.isTrue(display.displayNameKey().length() <= MAX_KEY_LENGTH,
                "%s display name key must be at most %d chars", holder, MAX_KEY_LENGTH);
        Validate.isTrue(display.iconItemId().toString().length() <= MAX_KEY_LENGTH,
                "%s display icon item id must be at most %d chars", holder, MAX_KEY_LENGTH);
    }

}
