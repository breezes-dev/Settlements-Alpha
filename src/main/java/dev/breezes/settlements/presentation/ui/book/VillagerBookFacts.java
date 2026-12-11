package dev.breezes.settlements.presentation.ui.book;

import dev.breezes.settlements.application.ui.book.VillagerLiveFactsSnapshot;
import dev.breezes.settlements.application.ui.book.VillagerNatureSnapshot;
import dev.breezes.settlements.shared.annotations.functional.ClientSide;

import javax.annotation.Nonnull;
import javax.annotation.Nullable;
import java.util.Objects;
import java.util.Set;

/**
 * The book's villager facts in independently updated groups. A null group represents missing data.
 */
@ClientSide
public record VillagerBookFacts(
        @Nullable VillagerSyncedFacts syncedFacts,
        @Nullable VillagerLiveFactsSnapshot liveFacts,
        @Nullable VillagerNatureSnapshot nature
) {

    public static final VillagerBookFacts NONE = new VillagerBookFacts(null, null, null);

    public VillagerBookFacts withSyncedFacts(@Nonnull VillagerSyncedFacts syncedFacts) {
        return new VillagerBookFacts(syncedFacts, this.liveFacts, this.nature);
    }

    public VillagerBookFacts withLiveFacts(@Nonnull VillagerLiveFactsSnapshot liveFacts) {
        return new VillagerBookFacts(this.syncedFacts, liveFacts, this.nature);
    }

    public VillagerBookFacts withNature(@Nonnull VillagerNatureSnapshot nature) {
        return new VillagerBookFacts(this.syncedFacts, this.liveFacts, nature);
    }

    /**
     * Returns whether the two sets of facts have equal values in every selected group. Returns true for an empty
     * selection. Two missing values in a selected group compare equal.
     */
    public boolean equalsInGroups(@Nonnull VillagerBookFacts other, @Nonnull Set<Group> groups) {
        return (!groups.contains(Group.SYNCED_FACTS) || Objects.equals(this.syncedFacts, other.syncedFacts))
                && (!groups.contains(Group.LIVE_FACTS) || Objects.equals(this.liveFacts, other.liveFacts))
                && (!groups.contains(Group.NATURE) || Objects.equals(this.nature, other.nature));
    }

    public enum Group {
        SYNCED_FACTS,
        LIVE_FACTS,
        NATURE
    }

}
