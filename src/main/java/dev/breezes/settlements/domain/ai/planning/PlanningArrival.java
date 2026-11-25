package dev.breezes.settlements.domain.ai.planning;

import org.apache.commons.lang3.Validate;

/**
 * One producer's answer to a planning generation: a result or a failure.
 */
public sealed interface PlanningArrival {

    /**
     * Returns the planning request this arrival answers.
     */
    PlanningGeneration generation();

    /**
     * Returns the calendar day the answered request plans.
     */
    long calendarDay();

    /**
     * Returns the producer that sent this arrival.
     */
    PlanAuthor author();

    /**
     * The producer's result; its generation, calendar day, and author are the bundle's.
     */
    record Delivered(PlanningBundle bundle) implements PlanningArrival {

        public Delivered {
            Validate.notNull(bundle, "Delivered planning arrival bundle must not be null");
        }

        @Override
        public PlanningGeneration generation() {
            return this.bundle.generation();
        }

        @Override
        public long calendarDay() {
            return this.bundle.calendarDay();
        }

        @Override
        public PlanAuthor author() {
            return this.bundle.author();
        }

    }

    /**
     * The producer has no result for the generation.
     *
     * @param generation  the planning request left unanswered
     * @param calendarDay the calendar day that request plans
     * @param author      the producer that has no result
     */
    record Failed(PlanningGeneration generation, long calendarDay, PlanAuthor author) implements PlanningArrival {

        public Failed {
            Validate.notNull(generation, "Failed planning arrival generation must not be null");
            Validate.notNull(author, "Failed planning arrival author must not be null for day %d", calendarDay);
        }

    }

}
