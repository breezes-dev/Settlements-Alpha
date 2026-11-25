package dev.breezes.settlements.application.ai.behavior.workflow.state;

/**
 * The committed effect and failed attempt a behavior has reported, each held until it is taken. Repeating a report
 * before it is taken changes nothing.
 * <p>
 * Reports are raised only through {@link BehaviorContext}.
 * <p>
 * Not thread-safe; use only on the server thread.
 */
public final class BehaviorCadenceReports {

    private boolean effectCommitted;
    private boolean attemptFailed;

    void reportEffectCommitted() {
        this.effectCommitted = true;
    }

    void reportAttemptFailed() {
        this.attemptFailed = true;
    }

    /**
     * Returns whether an effect was reported since the previous call, and forgets the report.
     */
    public boolean takeEffectCommitted() {
        boolean reported = this.effectCommitted;
        this.effectCommitted = false;
        return reported;
    }

    /**
     * Returns whether a failed attempt was reported since the previous call, and forgets the report.
     */
    public boolean takeAttemptFailed() {
        boolean reported = this.attemptFailed;
        this.attemptFailed = false;
        return reported;
    }

}
