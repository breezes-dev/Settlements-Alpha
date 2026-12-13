package dev.breezes.settlements.presentation.ui.book.day;

import dev.breezes.settlements.domain.ai.execution.ActionRecipient;
import dev.breezes.settlements.domain.ai.execution.ExecutionOrigin;
import dev.breezes.settlements.shared.annotations.functional.ClientSide;
import org.apache.commons.lang3.Validate;

import javax.annotation.Nullable;

/**
 * The details for a run row's second text.
 */
@ClientSide
public sealed interface DayAgendaRunSecondText {

    /**
     * The nonempty reason for a replaced plan's block action.
     */
    record ReplacedPlanReason(String reason) implements DayAgendaRunSecondText {

        public ReplacedPlanReason {
            Validate.notEmpty(reason, "A replaced plan's reason must not be empty");
        }

    }

    /**
     * How the run came about.
     *
     * @param recipient whom the run was for, or null when it has none
     */
    record HowItCameAbout(ExecutionOrigin origin, @Nullable ActionRecipient recipient)
            implements DayAgendaRunSecondText {

    }

}
