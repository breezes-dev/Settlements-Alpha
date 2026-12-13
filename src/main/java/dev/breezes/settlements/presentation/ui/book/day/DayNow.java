package dev.breezes.settlements.presentation.ui.book.day;

import dev.breezes.settlements.application.ui.book.day.VillagerDayIdleActivity;
import dev.breezes.settlements.domain.ai.catalog.BehaviorDisplayMetadata;
import dev.breezes.settlements.domain.ai.execution.ActionRecipient;
import dev.breezes.settlements.domain.ai.planning.AgendaGapFillingMode;
import dev.breezes.settlements.domain.world.CivilDateTime;
import dev.breezes.settlements.shared.annotations.functional.ClientSide;
import org.apache.commons.lang3.Validate;

import javax.annotation.Nullable;
import java.util.List;

/**
 * What Today's Now page says, as values that name no text or sprite.
 *
 * @param header    the header, or null when the villager's current doing is unknown
 * @param recipient whom the running action is for, or null when it is for no one or nothing runs
 * @param reason    the reason to draw beneath the header, empty when none is drawn
 * @param spareTime the spare-time strip, or null when none is drawn
 * @param chances   the chance section, or null when none is drawn
 */
@ClientSide
public record DayNow(
        @Nullable Header header,
        @Nullable ActionRecipient recipient,
        String reason,
        @Nullable SpareTime spareTime,
        @Nullable ChanceSection chances
) {

    public DayNow {
        Validate.notNull(reason, "Now reason must not be null");
    }

    /**
     * The two-line header: what the villager is doing, and since or until when.
     */
    public record Header(Action action, StatusLine status) {

    }

    /**
     * What holds the villager.
     */
    public sealed interface Action {

        /**
         * A running action, whether a catalog behavior or another action such as combat.
         */
        record Running(BehaviorDisplayMetadata display) implements Action {

        }

        /**
         * No action runs, and the villager is in this activity.
         */
        record Idle(VillagerDayIdleActivity activity) implements Action {

        }

    }

    /**
     * The header's second line.
     */
    public sealed interface StatusLine {

        /**
         * A state that began at the time.
         */
        record Since(CivilDateTime time) implements StatusLine {

        }

        /**
         * A state that lasts until the time.
         */
        record Until(CivilDateTime time) implements StatusLine {

        }

        /**
         * Nothing runs, in a current block that has an action.
         */
        record BetweenTasks() implements StatusLine {

        }

        /**
         * A state whose start is unknown.
         */
        record Unknown() implements StatusLine {

        }

    }

    /**
     * The current block's spare time.
     *
     * @param behaviorsToShow the distinct behaviors in filler order, shown as icons
     * @param mode            how the filler picks: only {@link AgendaGapFillingMode#WEIGHTED_RANDOM} or
     *                        {@link AgendaGapFillingMode#REPEAT_SEQUENCE}
     * @param choices         the choices the sentence names, in order: each distinct choice once when weighted, every
     *                        entry when repeated
     */
    public record SpareTime(List<BehaviorDisplayMetadata> behaviorsToShow, AgendaGapFillingMode mode,
                            List<Choice> choices) {

        public SpareTime {
            Validate.isTrue(mode != AgendaGapFillingMode.AMBIENT, "Spare time has no ambient mode");
            Validate.isTrue(!behaviorsToShow.isEmpty(), "Spare time shows at least one behavior");
            behaviorsToShow = List.copyOf(behaviorsToShow);
            choices = List.copyOf(choices);
        }

    }

    /**
     * One thing spare time may be filled with.
     */
    public sealed interface Choice {

        /**
         * A behavior the filler may pick.
         */
        record OfBehavior(BehaviorDisplayMetadata display) implements Choice {

        }

        /**
         * A period with no action, named by whether the block's intention is rest.
         */
        record OfBreak(boolean restful) implements Choice {

        }

    }

    /**
     * What the chance section shows beneath its banner.
     */
    public sealed interface ChanceSection {

        /**
         * Progress has not arrived, so nothing is claimed.
         */
        record Pending() implements ChanceSection {

        }

        /**
         * The chances open now, in plan order.
         */
        record Open(List<OpenChance> chances) implements ChanceSection {

            public Open {
                Validate.isTrue(!chances.isEmpty(), "An open chance section has at least one chance");
                chances = List.copyOf(chances);
            }

        }

        /**
         * One note says why no chance is shown.
         */
        record Note(Kind kind) implements ChanceSection {

            public enum Kind {
                NOTHING_IN_PARTICULAR,
                CLOSED_ASLEEP,
                CLOSED_REST,
                CLOSED_NOT_NOW
            }

        }

    }

    /**
     * An open chance.
     *
     * @param planIndex the chance's index in the plan
     * @param reason    why the villager intends it, empty when none was given
     */
    public record OpenChance(int planIndex, BehaviorDisplayMetadata display, String reason) {

    }

}
