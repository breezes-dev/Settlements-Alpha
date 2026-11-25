package dev.breezes.settlements.domain.ai.worldevent;

import dev.breezes.settlements.di.ServerScope;
import dev.breezes.settlements.domain.time.ClockTicks;
import jakarta.inject.Inject;
import lombok.CustomLog;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicLong;
import java.util.function.Consumer;

/**
 * Server-wide event log with sequence-based cursors and age-based retention.
 * <p>
 * Events can be evicted before consumers visit them; this log does not guarantee delivery.
 * <p>
 * Not thread-safe; access it on the server thread.
 */
@ServerScope
@CustomLog
public final class WorldEventBus {

    /**
     * Event retention window, in simulation ticks.
     */
    public static final long TTL_TICKS = ClockTicks.seconds(5).getTicks();

    // Start above zero so a consumer with a reset cursor can see the first event
    private final AtomicLong sequenceCounter = new AtomicLong(1L);

    @Inject
    public WorldEventBus() {
    }

    /**
     * Events currently retained, in sequence order.
     */
    private final List<WorldEvent> eventLog = new ArrayList<>();

    // TODO: Connect semantic event producers so the log can supply world observations.

    /**
     * Appends an event with the next sequence and the supplied game tick, then returns it.
     * Values for those fields on the builder are replaced.
     *
     * @param builder  event data for one semantic occurrence
     * @param gameTick simulation time of emission, in ticks
     */
    public WorldEvent emit(WorldEvent.WorldEventBuilder builder, long gameTick) {
        long seq = this.sequenceCounter.getAndIncrement();
        WorldEvent event = builder.sequence(seq)
                .gameTick(gameTick)
                .build();
        this.eventLog.add(event);
        log.debug("WorldEventBus: emitted {} seq={} actor={}", event.getType(), seq, event.getActorId());
        return event;
    }

    /**
     * Visits retained events with a sequence greater than lastSeenSeq, in sequence order.
     *
     * @param lastSeenSeq cursor after the last event already handled
     * @param visitor     action to run for each matching event
     * @return the highest sequence visited, or lastSeenSeq when no retained event is newer
     * @throws RuntimeException if the visitor throws
     */
    public long visitDelta(long lastSeenSeq, Consumer<WorldEvent> visitor) {
        if (this.eventLog.isEmpty()) {
            return lastSeenSeq;
        }

        int firstNew = this.findFirstNewIndex(lastSeenSeq);
        if (firstNew >= this.eventLog.size()) {
            return lastSeenSeq;
        }

        long highestSeq = lastSeenSeq;
        for (int i = firstNew; i < this.eventLog.size(); i++) {
            WorldEvent event = this.eventLog.get(i);
            visitor.accept(event);
            highestSeq = event.getSequence();
        }
        return highestSeq;
    }

    /**
     * Returns the highest sequence currently retained, or zero when no events are retained.
     */
    public long currentSeq() {
        if (this.eventLog.isEmpty()) {
            return 0L;
        }
        return this.eventLog.getLast().getSequence();
    }

    /**
     * Removes retained events older than the retention window at the current game tick.
     *
     * @param currentGameTick current simulation time, in ticks
     */
    public void evict(long currentGameTick) {
        long threshold = currentGameTick - TTL_TICKS;

        int firstRetained = 0;
        while (firstRetained < this.eventLog.size()
                && this.eventLog.get(firstRetained).getGameTick() < threshold) {
            firstRetained++;
        }

        if (firstRetained > 0) {
            this.eventLog.subList(0, firstRetained).clear();
        }
    }

    /**
     * Returns an unmodifiable snapshot of the retained event list, in sequence order.
     */
    public List<WorldEvent> snapshotLog() {
        return List.copyOf(this.eventLog);
    }

    /**
     * Returns the number of retained events.
     */
    public int logSize() {
        return this.eventLog.size();
    }

    private int findFirstNewIndex(long lastSeenSeq) {
        int firstNew = this.eventLog.size();
        // Scanning backward avoids revisiting older events when the cursor is near the end of the log
        for (int i = this.eventLog.size() - 1; i >= 0; i--) {
            if (this.eventLog.get(i).getSequence() <= lastSeenSeq) {
                break;
            }
            firstNew = i;
        }
        return firstNew;
    }

}
