package dev.breezes.settlements.application.ai.execution;

import dev.breezes.settlements.domain.ai.catalog.BehaviorKey;
import dev.breezes.settlements.domain.ai.execution.CadenceFactKind;
import dev.breezes.settlements.domain.ai.execution.CadenceMark;

import javax.annotation.Nonnull;
import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/**
 * A record of when each catalog behavior last had an effect committed, had a started run end, and had an attempt fail.
 * <p>
 * For each behavior it keeps only the latest mark of each kind, and a mark of one kind never changes another kind's
 * mark. Planned and situational runs of the same behavior share its marks. The record is transient and is not saved.
 * <p>
 * Not thread-safe; use only on the server thread.
 */
public final class BehaviorCadenceFacts {

    private static final int FACT_KIND_COUNT = CadenceFactKind.values().length;

    private final List<BehaviorMarks> behaviors = new ArrayList<>();
    private final Random variationRandom;

    /**
     * @param variationRandom the source each mark's variation is drawn from
     */
    public BehaviorCadenceFacts(@Nonnull Random variationRandom) {
        this.variationRandom = variationRandom;
    }

    /**
     * Returns the latest mark of the kind for the behavior, or null when none was recorded.
     */
    @Nullable
    public CadenceMark latest(@Nonnull BehaviorKey behaviorKey, @Nonnull CadenceFactKind kind) {
        // Indexed rather than iterated, since this runs every tick of every villager
        for (int i = 0; i < this.behaviors.size(); i++) {
            BehaviorMarks candidate = this.behaviors.get(i);
            if (candidate.behaviorKey.equals(behaviorKey)) {
                return candidate.marks[kind.ordinal()];
            }
        }

        return null;
    }

    /**
     * Records that the fact happened at the given time, replacing the behavior's earlier mark of the same kind.
     *
     * @param gameTime simulation time of the call during which the fact happened, in ticks
     */
    void record(@Nonnull BehaviorKey behaviorKey, @Nonnull CadenceFactKind kind, long gameTime) {
        this.marksOf(behaviorKey).marks[kind.ordinal()] = new CadenceMark(gameTime, this.variationRandom.nextDouble());
    }

    private BehaviorMarks marksOf(BehaviorKey behaviorKey) {
        for (int i = 0; i < this.behaviors.size(); i++) {
            BehaviorMarks candidate = this.behaviors.get(i);
            if (candidate.behaviorKey.equals(behaviorKey)) {
                return candidate;
            }
        }

        BehaviorMarks created = new BehaviorMarks(behaviorKey);
        this.behaviors.add(created);
        return created;
    }

    private static final class BehaviorMarks {

        private final BehaviorKey behaviorKey;
        private final CadenceMark[] marks = new CadenceMark[FACT_KIND_COUNT];

        private BehaviorMarks(BehaviorKey behaviorKey) {
            this.behaviorKey = behaviorKey;
        }

    }

}
