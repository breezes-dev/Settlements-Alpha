package dev.breezes.settlements.application.ai.planning;

import dev.breezes.settlements.application.ai.inference.plan.PlanningLineDecoding;
import dev.breezes.settlements.application.ai.inference.plan.PlanningRequestCapture;
import dev.breezes.settlements.application.ai.inference.plan.PlanningResponseDecoder;
import dev.breezes.settlements.domain.ai.planning.PlanAuthor;
import dev.breezes.settlements.domain.ai.planning.PlanningArrival;
import lombok.CustomLog;
import org.apache.commons.lang3.Validate;

import javax.annotation.Nonnull;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * The responses to one batch of PLAN requests, turned into arrivals in each villager's planning mailbox.
 * <p>
 * Each villager's capture is held until the first line that names the villager, the end of the stream, or
 * cancellation, whichever comes first, and the call that removes it delivers the villager's single arrival. A villager
 * therefore receives at most one arrival from an exchange, and a capture is never shared with another exchange.
 * <p>
 * Thread-safe: lines, completion, and {@link #cancel()} may arrive on any thread, including while another of them is in
 * progress.
 */
@CustomLog(topic = "planning")
final class PlanBatchExchange {

    private final UUID requestId;
    private final Map<UUID, PlanningRequestCapture> heldCapturesByVillagerId;
    private final Map<UUID, DailyPlanningState> planningByVillagerId;

    /**
     * Held from releasing a villager's capture to delivering its arrival, and while the stream completes or is canceled,
     * so neither can pass a villager that a line has released but not yet answered.
     */
    private final Object arrivalLock = new Object();
    private volatile boolean cancelled;

    /**
     * Opens an exchange that answers each captured request into the same villager's planning state.
     *
     * @param requestId the id the batch was sent under, which the exchange's log lines name
     * @throws IllegalArgumentException if the two maps do not hold the same villagers
     */
    PlanBatchExchange(@Nonnull UUID requestId,
                      @Nonnull Map<UUID, PlanningRequestCapture> capturesByVillagerId,
                      @Nonnull Map<UUID, DailyPlanningState> planningByVillagerId) {
        Validate.isTrue(capturesByVillagerId.keySet().equals(planningByVillagerId.keySet()),
                "Every captured villager needs a planning state, and no other villager may have one");
        this.requestId = requestId;
        this.heldCapturesByVillagerId = new ConcurrentHashMap<>(capturesByVillagerId);
        this.planningByVillagerId = Map.copyOf(planningByVillagerId);
    }

    /**
     * Decodes one response line and answers the villager it names: a delivered bundle for an accepted plan, or a
     * failed arrival for a failure line or a rejected plan. A line that names no villager still held, including a
     * repeated line, answers nobody. A line the decoder fails on is logged and answers nobody, so the villager it
     * names is answered at the end of the stream, and later lines are unaffected.
     */
    void onLine(@Nonnull String line) {
        if (this.cancelled) {
            return;
        }

        PlanningLineDecoding decoding;
        try {
            decoding = PlanningResponseDecoder.decodeLine(line, this.heldCapturesByVillagerId);
        } catch (RuntimeException exception) {
            log.error("Failed to decode a PLAN response line (request: {})", this.requestId, exception);
            return;
        }

        switch (decoding) {
            case PlanningLineDecoding.Ignored ignored ->
                    log.debug("Ignored a PLAN response line (request: {}): {}", this.requestId, ignored.detail());
            case PlanningLineDecoding.Accepted accepted -> {
                boolean answered = false;
                synchronized (this.arrivalLock) {
                    if (this.heldCapturesByVillagerId.remove(accepted.villagerId()) != null) {
                        this.planningByVillagerId.get(accepted.villagerId()).deliver(new PlanningArrival.Delivered(accepted.bundle()));
                        answered = true;
                    }
                }
                if (answered) {
                    accepted.recoveries().forEach(recovery -> log.debug("Recovered PLAN response for {} (request: {}, kind: {}, at: {}): {}",
                            accepted.villagerId(), this.requestId, recovery.kind(), recovery.jsonPointer(), recovery.detail()));
                }
            }
            case PlanningLineDecoding.Rejected rejected -> {
                if (this.answerWithFailure(rejected.villagerId())) {
                    log.warn("Rejected PLAN response for {} (request: {}, reason: {}, at: {}): {}", rejected.villagerId(),
                            this.requestId, rejected.rejection().reason(), rejected.rejection().jsonPointer(),
                            rejected.rejection().detail());
                }
            }
            case PlanningLineDecoding.Failed failed -> {
                if (this.answerWithFailure(failed.villagerId())) {
                    log.debug("SIS reported no plan for {} (request: {}, reason: {})", failed.villagerId(),
                            this.requestId, failed.reasonCode());
                }
            }
        }
    }

    /**
     * Ends the stream, answering every villager still held with a failed arrival. A refused request, a missed
     * deadline, or a lost connection all end the stream this way.
     */
    void onComplete() {
        int unanswered = this.answerHeldVillagersWithFailure();
        if (unanswered > 0) {
            log.warn("PLAN stream ended without a response for {} villager(s) (request: {})", unanswered, this.requestId);
        }
    }

    /**
     * Drops every capture still held. Once this returns, nothing more is delivered: a line already delivering finishes
     * first, and later lines and the end of the stream answer nobody.
     */
    void cancel() {
        synchronized (this.arrivalLock) {
            this.cancelled = true;
            this.heldCapturesByVillagerId.clear();
        }
    }

    /**
     * Answers the villager with a failed arrival for its held capture.
     *
     * @return whether this call took the capture, and so answered
     */
    private boolean answerWithFailure(UUID villagerId) {
        synchronized (this.arrivalLock) {
            PlanningRequestCapture capture = this.heldCapturesByVillagerId.remove(villagerId);
            if (capture == null) {
                return false;
            }

            this.planningByVillagerId.get(villagerId)
                    .deliver(new PlanningArrival.Failed(capture.generation(), capture.calendarDay(), PlanAuthor.SIS));
            return true;
        }
    }

    private int answerHeldVillagersWithFailure() {
        int answered = 0;
        synchronized (this.arrivalLock) {
            for (UUID villagerId : this.heldCapturesByVillagerId.keySet()) {
                if (this.answerWithFailure(villagerId)) {
                    answered++;
                }
            }
        }
        return answered;
    }

}
