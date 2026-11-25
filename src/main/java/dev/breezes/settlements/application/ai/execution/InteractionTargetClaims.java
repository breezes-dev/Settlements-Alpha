package dev.breezes.settlements.application.ai.execution;

import dev.breezes.settlements.di.ServerScope;
import dev.breezes.settlements.domain.ai.execution.ForegroundRunDeadline;
import dev.breezes.settlements.domain.ai.execution.ForegroundRunId;
import dev.breezes.settlements.domain.world.CivilDateTime;
import jakarta.inject.Inject;
import org.apache.commons.lang3.Validate;

import javax.annotation.Nonnull;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;
import java.util.UUID;

/**
 * Keeps several villagers from approaching one target in one {@link InteractionCategory} before the first finishes.
 * A claim belongs to one installed run, holds one target, and expires at the run's effective deadline as of acquire.
 * <p>
 * Claims are transient and never saved. A run that is dropped without ending, such as by a chunk unload, frees its
 * target when that deadline is reached.
 * <p>
 * Server thread only.
 */
@ServerScope
public final class InteractionTargetClaims {

    private final Map<InteractionCategory, Map<UUID, Claim>> claimsByCategoryAndTarget = new EnumMap<>(InteractionCategory.class);
    private final Map<ForegroundRunId, Claim> claimsByOwnerRun = new HashMap<>();

    @Inject
    public InteractionTargetClaims() {
        for (InteractionCategory category : InteractionCategory.values()) {
            this.claimsByCategoryAndTarget.put(category, new HashMap<>());
        }
    }

    /**
     * Returns whether a live claim holds the target in the category. A claim whose copied deadline has been reached
     * counts as released. Allocates nothing.
     *
     * @param gameTime current simulation time, in ticks
     * @param now      current civil time
     */
    public boolean isHeld(@Nonnull UUID targetId,
                          @Nonnull InteractionCategory category,
                          long gameTime,
                          @Nonnull CivilDateTime now) {
        Claim claim = this.claimsByCategoryAndTarget.get(category).get(targetId);
        return claim != null && !isExpired(claim, gameTime, now);
    }

    /**
     * Takes the target in the category for the run, after removing every expired claim.
     *
     * @throws IllegalStateException if a live claim already holds the target in the category, which means the selecting
     *                               rule did not skip it, or if the run already holds a claim
     */
    void acquire(@Nonnull InstalledForegroundRun owner,
                 @Nonnull UUID targetId,
                 @Nonnull InteractionCategory category,
                 long gameTime,
                 @Nonnull CivilDateTime now) {
        this.removeExpired(gameTime, now);

        Map<UUID, Claim> claimsByTarget = this.claimsByCategoryAndTarget.get(category);
        Claim conflicting = claimsByTarget.get(targetId);
        Validate.validState(conflicting == null,
                "Target %s is already claimed in %s by run %s; the selecting rule must skip claimed targets",
                targetId, category, conflicting == null ? null : conflicting.ownerRunId());
        Validate.validState(!this.claimsByOwnerRun.containsKey(owner.getId()),
                "Run %s already holds a claim", owner.getId());

        Claim claim = new Claim(owner.getId(), owner.getEffectiveDeadline(), targetId, category);
        claimsByTarget.put(targetId, claim);
        this.claimsByOwnerRun.put(owner.getId(), claim);
    }

    /**
     * Releases the claim the run holds. Does nothing when the run holds none, including when its claim already expired
     * and was removed. A run releases only its own claim.
     */
    void release(@Nonnull ForegroundRunId runId) {
        Claim claim = this.claimsByOwnerRun.remove(runId);
        if (claim != null) {
            this.claimsByCategoryAndTarget.get(claim.category()).remove(claim.targetId());
        }
    }

    private void removeExpired(long gameTime, CivilDateTime now) {
        Iterator<Claim> claims = this.claimsByOwnerRun.values().iterator();
        while (claims.hasNext()) {
            Claim claim = claims.next();
            if (isExpired(claim, gameTime, now)) {
                claims.remove();
                this.claimsByCategoryAndTarget.get(claim.category()).remove(claim.targetId());
            }
        }
    }

    private static boolean isExpired(Claim claim, long gameTime, CivilDateTime now) {
        return claim.ownerDeadline().reachedLimitAt(gameTime, now) != null;
    }

    /**
     * Keeps the owner's id and its deadline as of acquire rather than the run, so a claim never keeps the run's villager
     * reachable.
     */
    private record Claim(ForegroundRunId ownerRunId,
                         ForegroundRunDeadline ownerDeadline,
                         UUID targetId,
                         InteractionCategory category) {
    }

}
