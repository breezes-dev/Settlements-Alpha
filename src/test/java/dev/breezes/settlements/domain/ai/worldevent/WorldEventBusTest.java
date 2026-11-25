package dev.breezes.settlements.domain.ai.worldevent;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class WorldEventBusTest {

    private WorldEventBus bus;

    @BeforeEach
    void setUp() {
        this.bus = new WorldEventBus();
    }

    @Test
    void emit_assignsMonotonicSeq() {
        // Arrange
        UUID actor = UUID.randomUUID();

        // Act
        WorldEvent first = bus.emit(buildBuilder(actor, WorldEventType.ITEM_COLLECTED), 100L);
        WorldEvent second = bus.emit(buildBuilder(actor, WorldEventType.CHEST_MANAGED), 101L);

        // Assert
        assertTrue(first.getSequence() < second.getSequence());
    }

    @Test
    void visitDelta_visitsOnlyEventsAfterCursor() {
        // Arrange
        UUID actor = UUID.randomUUID();
        WorldEvent e1 = bus.emit(buildBuilder(actor, WorldEventType.ITEM_COLLECTED), 100L);
        WorldEvent e2 = bus.emit(buildBuilder(actor, WorldEventType.SHEEP_SHEARED), 101L);
        WorldEvent e3 = bus.emit(buildBuilder(actor, WorldEventType.RESOURCE_HARVESTED), 102L);
        List<WorldEvent> visited = new ArrayList<>();

        // Act — cursor set past e1, should return e2 and e3
        bus.visitDelta(e1.getSequence(), visited::add);

        // Assert
        assertEquals(List.of(e2.getSequence(), e3.getSequence()), visited.stream().map(WorldEvent::getSequence).toList());
    }

    @Test
    void visitDelta_visitsAllEventsWhenCursorIsZero() {
        // Arrange
        UUID actor = UUID.randomUUID();
        bus.emit(buildBuilder(actor, WorldEventType.ITEM_COLLECTED), 100L);
        bus.emit(buildBuilder(actor, WorldEventType.CHEST_MANAGED), 101L);
        List<WorldEvent> visited = new ArrayList<>();

        // Act
        bus.visitDelta(0L, visited::add);

        // Assert
        assertEquals(2, visited.size());
    }

    @Test
    void visitDelta_visitsNothing_whenNothingNew() {
        // Arrange
        UUID actor = UUID.randomUUID();
        WorldEvent event = bus.emit(buildBuilder(actor, WorldEventType.ITEM_COLLECTED), 100L);
        List<WorldEvent> visited = new ArrayList<>();

        // Act
        bus.visitDelta(event.getSequence(), visited::add);

        // Assert
        assertTrue(visited.isEmpty());
    }

    @Test
    void visitDelta_visitsNothingForFreshBus() {
        // Arrange
        List<WorldEvent> visited = new ArrayList<>();

        // Act
        bus.visitDelta(0L, visited::add);

        // Assert
        assertTrue(visited.isEmpty());
    }

    @Test
    void visitDelta_visitsOnlyEventsAfterCursorAndReturnsHighestSeq() {
        // Arrange
        UUID actor = UUID.randomUUID();
        WorldEvent e1 = bus.emit(buildBuilder(actor, WorldEventType.ITEM_COLLECTED), 100L);
        WorldEvent e2 = bus.emit(buildBuilder(actor, WorldEventType.SHEEP_SHEARED), 101L);
        WorldEvent e3 = bus.emit(buildBuilder(actor, WorldEventType.RESOURCE_HARVESTED), 102L);
        List<WorldEvent> visited = new ArrayList<>();

        // Act
        long highestSeq = bus.visitDelta(e1.getSequence(), visited::add);

        // Assert
        assertEquals(e3.getSequence(), highestSeq);
        assertEquals(List.of(e2, e3), visited);
    }

    @Test
    void visitDelta_returnsCursorWhenNothingNew() {
        // Arrange
        UUID actor = UUID.randomUUID();
        WorldEvent event = bus.emit(buildBuilder(actor, WorldEventType.ITEM_COLLECTED), 100L);
        List<WorldEvent> visited = new ArrayList<>();

        // Act
        long highestSeq = bus.visitDelta(event.getSequence(), visited::add);

        // Assert
        assertEquals(event.getSequence(), highestSeq);
        assertTrue(visited.isEmpty());
    }

    @Test
    void evict_removesOldEvents_retainsRecent() {
        // Arrange
        UUID actor = UUID.randomUUID();
        long oldTick = 10L;
        long now = oldTick + WorldEventBus.TTL_TICKS + 5L;
        long recentTick = now - 1L;
        bus.emit(buildBuilder(actor, WorldEventType.ITEM_COLLECTED), oldTick);
        bus.emit(buildBuilder(actor, WorldEventType.CHEST_MANAGED), recentTick);

        // Act
        bus.evict(now);

        // Assert
        List<WorldEvent> remaining = bus.snapshotLog();
        assertEquals(1, remaining.size());
        assertEquals(recentTick, remaining.getFirst().getGameTick());
    }

    @Test
    void evict_retainsAllWhenAllRecent() {
        // Arrange
        UUID actor = UUID.randomUUID();
        long now = 1_000L;
        bus.emit(buildBuilder(actor, WorldEventType.ITEM_COLLECTED), now - 2L);
        bus.emit(buildBuilder(actor, WorldEventType.CHEST_MANAGED), now - 1L);

        // Act
        bus.evict(now);

        // Assert
        assertEquals(2, bus.logSize());
    }

    @Test
    void evict_retainsAnEventExactlyAtTheRetentionBoundaryAndDropsOneTickOlder() {
        // Arrange
        UUID actor = UUID.randomUUID();
        long now = 1_000L;
        long boundaryTick = now - WorldEventBus.TTL_TICKS;
        bus.emit(buildBuilder(actor, WorldEventType.ITEM_COLLECTED), boundaryTick - 1L);
        bus.emit(buildBuilder(actor, WorldEventType.CHEST_MANAGED), boundaryTick);

        // Act
        bus.evict(now);

        // Assert
        List<WorldEvent> remaining = bus.snapshotLog();
        assertEquals(1, remaining.size());
        assertEquals(boundaryTick, remaining.getFirst().getGameTick());
    }

    @Test
    void currentSeq_returnsZeroForEmptyBus() {
        assertEquals(0L, bus.currentSeq());
    }

    @Test
    void currentSeq_returnsLastEmittedSeq() {
        // Arrange
        UUID actor = UUID.randomUUID();
        WorldEvent event = bus.emit(buildBuilder(actor, WorldEventType.ITEM_COLLECTED), 100L);

        // Act & Assert
        assertEquals(event.getSequence(), bus.currentSeq());
    }

    private static WorldEvent.WorldEventBuilder buildBuilder(UUID actorId, WorldEventType type) {
        return WorldEvent.fromPos(0, 64, 0)
                .type(type)
                .actorId(actorId);
    }

}
