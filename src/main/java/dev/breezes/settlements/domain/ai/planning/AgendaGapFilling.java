package dev.breezes.settlements.domain.ai.planning;

import dev.breezes.settlements.domain.ai.planning.invocation.AgendaInvocation;
import org.apache.commons.lang3.Validate;

import java.util.List;

/**
 * Policy for filling an agenda block's remaining time after its action, or all block time when it has no action.
 */
public sealed interface AgendaGapFilling permits
        AgendaGapFilling.AmbientFilling,
        AgendaGapFilling.RepeatSequenceFilling,
        AgendaGapFilling.WeightedRandomFilling {

    /**
     * The enum value that identifies this filling strategy.
     */
    AgendaGapFillingMode mode();

    /**
     * Leaves the remaining time to ambient activity and situational opportunities.
     */
    record AmbientFilling() implements AgendaGapFilling {

        @Override
        public AgendaGapFillingMode mode() {
            return AgendaGapFillingMode.AMBIENT;
        }

    }

    /**
     * Repeats invocations in their specified order, preserving duplicate occurrences.
     *
     * @param sequence invocations to repeat, stored as an immutable copy containing 1 through MAX_SEQUENCE_LENGTH
     *                 non-null entries
     */
    record RepeatSequenceFilling(List<AgendaInvocation> sequence) implements AgendaGapFilling {

        /**
         * Maximum number of entries in a repeated sequence.
         */
        public static final int MAX_SEQUENCE_LENGTH = 8;

        public RepeatSequenceFilling {
            Validate.notNull(sequence, "Repeat-sequence filling sequence must not be null");
            Validate.noNullElements(sequence, "Repeat-sequence filling sequence must not contain null");
            sequence = List.copyOf(sequence);
            Validate.isTrue(isSequenceLengthWithinBounds(sequence.size()),
                    "Repeat-sequence filling must have between 1 and %d actions, not %d",
                    MAX_SEQUENCE_LENGTH, sequence.size());
        }

        /**
         * Returns whether the entry count is between 1 and MAX_SEQUENCE_LENGTH inclusive.
         */
        public static boolean isSequenceLengthWithinBounds(int suppliedEntryCount) {
            return suppliedEntryCount > 0 && suppliedEntryCount <= MAX_SEQUENCE_LENGTH;
        }

        @Override
        public AgendaGapFillingMode mode() {
            return AgendaGapFillingMode.REPEAT_SEQUENCE;
        }

    }

    /**
     * Selects each invocation by relative weight. Weights describe selection probabilities, not shares of elapsed time.
     *
     * @param choices weighted choices, stored as an immutable copy containing 1 through MAX_CHOICE_COUNT non-null entries
     */
    record WeightedRandomFilling(List<WeightedFillingChoice> choices) implements AgendaGapFilling {

        /**
         * Maximum number of weighted choices.
         */
        public static final int MAX_CHOICE_COUNT = 8;

        public WeightedRandomFilling {
            Validate.notNull(choices, "Weighted-random filling choices must not be null");
            Validate.noNullElements(choices, "Weighted-random filling choices must not contain null");
            choices = List.copyOf(choices);
            Validate.isTrue(isChoiceCountWithinBounds(choices.size()),
                    "Weighted-random filling must have between 1 and %d choices, not %d",
                    MAX_CHOICE_COUNT, choices.size());
        }

        /**
         * Returns whether the choice count is between 1 and MAX_CHOICE_COUNT inclusive.
         */
        public static boolean isChoiceCountWithinBounds(int suppliedChoiceCount) {
            return suppliedChoiceCount > 0 && suppliedChoiceCount <= MAX_CHOICE_COUNT;
        }

        @Override
        public AgendaGapFillingMode mode() {
            return AgendaGapFillingMode.WEIGHTED_RANDOM;
        }

    }

    /**
     * One invocation available for weighted selection.
     *
     * @param weight     relative selection weight, from 1 through MAX_WEIGHT
     * @param invocation invocation to attempt when selected
     */
    record WeightedFillingChoice(int weight, AgendaInvocation invocation) {

        /**
         * Maximum accepted selection weight.
         */
        public static final int MAX_WEIGHT = 100;

        public WeightedFillingChoice {
            Validate.isTrue(isWeightWithinBounds(weight),
                    "Weighted filling choice weight must be between 1 and %d, not %d", MAX_WEIGHT, weight);
            Validate.notNull(invocation, "Weighted filling choice invocation must not be null");
        }

        /**
         * Returns whether the weight is between 1 and MAX_WEIGHT inclusive.
         */
        public static boolean isWeightWithinBounds(int weight) {
            return weight > 0 && weight <= MAX_WEIGHT;
        }

    }

}
