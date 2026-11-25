package dev.breezes.settlements.application.ai.persona;

import dev.breezes.settlements.application.ai.inference.persona.PersonaLineDecoding;
import dev.breezes.settlements.application.ai.inference.persona.PersonaResponseDecoder;
import lombok.CustomLog;

import javax.annotation.Nonnull;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Consumer;

/**
 * The responses to one batch of PERSONA requests, turned into one arrival per villager and a closing
 * batch end.
 * <p>
 * A villager is held until the first line that names it, the end of the stream, or cancellation, whichever comes
 * first, and the call that releases it delivers its single arrival. The first line for a villager therefore wins, and
 * a villager receives at most one arrival from an exchange. The batch end is enqueued after every villager arrival
 * and at most once, and a canceled exchange enqueues nothing.
 * <p>
 * Thread-safe: lines, the end of the stream, and cancellation may arrive on any thread, including while another of
 * them is in progress.
 */
@CustomLog(topic = "inference")
final class PersonaBatchExchange {

    private final UUID requestId;
    // The decoder reads it outside the arrival lock
    private final Set<UUID> waitingVillagerIds = ConcurrentHashMap.newKeySet();
    private final Consumer<PersonaArrival> arrivals;

    /**
     * Held from releasing a villager to enqueueing its arrival, and while the batch ends or is canceled, so neither
     * can pass a villager that a line has released but not yet answered. Guards the delivered count and the batch-end
     * flag.
     */
    private final Object arrivalLock = new Object();
    private int deliveredCount;
    private boolean batchEnded;
    private volatile boolean cancelled;

    /**
     * Opens an exchange that answers each of the villagers.
     *
     * @param requestId   the id the batch was sent under, which the exchange's log lines name
     * @param villagerIds the villagers of the batch
     * @param arrivals    called once per villager that is answered and once at the end of the batch, on the thread
     *                    that answers it; it must return promptly, since lines, the end of the stream, and
     *                    cancellation wait for it
     */
    PersonaBatchExchange(@Nonnull UUID requestId, @Nonnull Set<UUID> villagerIds, @Nonnull Consumer<PersonaArrival> arrivals) {
        this.requestId = requestId;
        this.waitingVillagerIds.addAll(villagerIds);
        this.arrivals = arrivals;
    }

    /**
     * Decodes one response line and answers the villager it names: a delivered persona for an accepted line, or a
     * failed arrival for a failure line or a rejected line. A line that names no villager still waiting, including a
     * repeated line, answers nobody. A line the decoder fails on is logged and answers nobody, so the villager it
     * names is answered at the end of the stream, and later lines are unaffected.
     */
    void onLine(@Nonnull String line) {
        if (this.cancelled) {
            return;
        }

        PersonaLineDecoding decoding;
        try {
            decoding = PersonaResponseDecoder.decodeLine(line, this.waitingVillagerIds);
        } catch (RuntimeException exception) {
            log.error("Failed to decode a PERSONA response line (request: {})", this.requestId, exception);
            return;
        }

        switch (decoding) {
            case PersonaLineDecoding.Ignored ignored ->
                    log.debug("Ignored a PERSONA response line (request: {}): {}", this.requestId, ignored.detail());
            case PersonaLineDecoding.Accepted accepted -> {
                synchronized (this.arrivalLock) {
                    if (this.waitingVillagerIds.remove(accepted.villagerId())) {
                        this.deliveredCount++;
                        this.arrivals.accept(new PersonaArrival.Delivered(accepted.villagerId(), accepted.personality()));
                    }
                }
            }
            case PersonaLineDecoding.Rejected rejected -> {
                if (this.answerWithFailure(rejected.villagerId())) {
                    log.warn("Rejected PERSONA response for {} (request: {}, at: {}): {}", rejected.villagerId(),
                            this.requestId, rejected.jsonPointer(), rejected.detail());
                }
            }
            case PersonaLineDecoding.Failed failed -> {
                if (this.answerWithFailure(failed.villagerId())) {
                    log.debug("SIS reported no persona for {} (request: {}, reason: {})", failed.villagerId(),
                            this.requestId, failed.reasonCode());
                }
            }
        }
    }

    /**
     * Ends the stream, answering every villager still waiting with a failed arrival, then enqueues the batch end.
     * A refused request, a missed deadline, or a lost connection all end the stream this way. Later calls do nothing.
     */
    void onComplete() {
        int unanswered = 0;
        synchronized (this.arrivalLock) {
            if (this.cancelled || this.batchEnded) {
                return;
            }
            this.batchEnded = true;

            for (UUID villagerId : this.waitingVillagerIds) {
                if (this.answerWithFailure(villagerId)) {
                    unanswered++;
                }
            }
            this.arrivals.accept(new PersonaArrival.BatchEnded(this.requestId, this.deliveredCount));
        }
        if (unanswered > 0) {
            log.warn("PERSONA stream ended without a response for {} villager(s) (request: {})", unanswered, this.requestId);
        }
    }

    /**
     * Stops waiting for every villager. Once this returns, later lines and the end of the stream enqueue nothing.
     */
    void cancel() {
        synchronized (this.arrivalLock) {
            this.cancelled = true;
            this.waitingVillagerIds.clear();
        }
    }

    /**
     * Answers the villager with a failed arrival.
     *
     * @return whether this call released the villager, and so answered
     */
    private boolean answerWithFailure(UUID villagerId) {
        synchronized (this.arrivalLock) {
            if (!this.waitingVillagerIds.remove(villagerId)) {
                return false;
            }

            this.arrivals.accept(new PersonaArrival.Failed(villagerId));
            return true;
        }
    }

}
