package dev.breezes.settlements.application.ai.execution;

import dev.breezes.settlements.domain.ai.execution.ExecutionOutcome;
import lombok.Builder;
import org.apache.commons.lang3.Validate;

import javax.annotation.Nullable;

/**
 * The result of trying to install a proposal as the foreground run.
 *
 * @param status   whether the proposal was installed; if not, why
 * @param actionId the diagnostic identifier of the action the attempt used; the proposal's catalog key when the
 *                 catalog had no action for it
 * @param outcome  the outcome the attempt produced; null when the proposal was installed, and also null for a failed
 *                 situational probe or an action that is not a catalog behavior
 * @param failure  the exception that made the attempt fail; present exactly when the status is PRECONDITIONS_THREW or
 *                 START_THREW
 */
@Builder
public record ForegroundActionInstallResult(ForegroundActionInstallStatus status,
                                            String actionId,
                                            @Nullable ExecutionOutcome outcome,
                                            @Nullable RuntimeException failure) {

    public ForegroundActionInstallResult {
        Validate.notNull(status, "Foreground install status must not be null");
        Validate.notNull(actionId, "Foreground install action id must not be null for status %s", status);
        Validate.isTrue(status != ForegroundActionInstallStatus.INSTALLED || outcome == null,
                "An installed proposal for %s must not have an outcome", actionId);
        boolean threw = status == ForegroundActionInstallStatus.PRECONDITIONS_THREW
                || status == ForegroundActionInstallStatus.START_THREW;
        Validate.isTrue(threw == (failure != null),
                "Foreground install result for %s must have a failure exactly when its status %s is one that threw",
                actionId, status);
    }

    /**
     * Returns whether the proposal is now the installed run.
     */
    public boolean wasInstalled() {
        return this.status == ForegroundActionInstallStatus.INSTALLED;
    }

}
