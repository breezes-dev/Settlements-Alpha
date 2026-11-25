package dev.breezes.settlements.domain.ai.situational;

import lombok.AccessLevel;
import lombok.NoArgsConstructor;

import javax.annotation.Nonnull;
import java.util.List;
import java.util.OptionalInt;

/**
 * Admission rules that decide which situational tiers may run in the foreground, and ranking validation for
 * situational rules.
 */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class ForegroundActionArbitrationRules {

    /**
     * Returns whether the candidate tier passes the planned work's interruption protection: interruptible planned work
     * admits every tier, and protected planned work admits only {@link SituationalTier#EMERGENCY}.
     */
    public static boolean isAdmittedDespiteProtectedPlan(SituationalTier tier, boolean planInterruptible) {
        return planInterruptible || tier == SituationalTier.EMERGENCY;
    }

    /**
     * Returns whether a rule with the given tier and mode may displace a running planned action: it must be allowed to
     * interrupt, and its tier must pass the planned work's protection.
     */
    public static boolean mayDisplacePlannedRun(@Nonnull SituationalTier tier,
                                                @Nonnull SituationalAdmissionMode mode,
                                                boolean plannedRunInterruptible) {
        return mode == SituationalAdmissionMode.MAY_INTERRUPT
                && isAdmittedDespiteProtectedPlan(tier, plannedRunInterruptible);
    }

    /**
     * Returns whether a rule with the given tier and mode may displace a running situational action: it must be allowed
     * to interrupt, and its tier must be strictly above the running one. Rules of the same tier never displace each
     * other.
     */
    public static boolean mayDisplaceSituationalRun(@Nonnull SituationalTier tier,
                                                    @Nonnull SituationalAdmissionMode mode,
                                                    @Nonnull SituationalTier runningTier) {
        return mode == SituationalAdmissionMode.MAY_INTERRUPT && tier.isAbove(runningTier);
    }

    /**
     * Returns whether the candidate tier may run during an activity: a reactive activity admits only
     * {@link SituationalTier#DUTY} and above, and any other activity admits every tier.
     */
    public static boolean isAdmittedDuringActivity(SituationalTier tier, boolean activityReactive) {
        return !activityReactive || isDutyOrAbove(tier);
    }

    /**
     * Returns whether a run in the tier may continue past an agenda block boundary's cap, which only DUTY and
     * EMERGENCY runs may.
     */
    public static boolean isExemptFromBlockBoundaryCap(@Nonnull SituationalTier tier) {
        return isDutyOrAbove(tier);
    }

    /**
     * Returns whether a rule with the given tier and mode is held to the free-time gates: only a rule that waits for
     * free time and sits below DUTY.
     */
    public static boolean isSubjectToFreeTimeGates(@Nonnull SituationalTier tier, @Nonnull SituationalAdmissionMode mode) {
        return mode == SituationalAdmissionMode.WHEN_FREE && !isExemptFromBlockBoundaryCap(tier);
    }

    /**
     * Returns the index of the first tier ranked behind a lower one, or empty if the tiers are ranked highest first.
     */
    public static OptionalInt firstOutOfTierOrder(List<SituationalTier> rankedTiers) {
        for (int i = 1; i < rankedTiers.size(); i++) {
            if (rankedTiers.get(i).isAbove(rankedTiers.get(i - 1))) {
                return OptionalInt.of(i);
            }
        }
        return OptionalInt.empty();
    }

    private static boolean isDutyOrAbove(@Nonnull SituationalTier tier) {
        return tier == SituationalTier.DUTY || tier.isAbove(SituationalTier.DUTY);
    }

}
