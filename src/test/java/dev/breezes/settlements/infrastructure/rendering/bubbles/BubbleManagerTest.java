package dev.breezes.settlements.infrastructure.rendering.bubbles;

import dev.breezes.settlements.application.ui.bubble.BubbleChannel;
import dev.breezes.settlements.application.ui.bubble.BubbleEntrySnapshot;
import dev.breezes.settlements.application.ui.bubble.BubbleSegment;
import dev.breezes.settlements.infrastructure.rendering.bubbles.canvas.SpeechBubble;
import lombok.RequiredArgsConstructor;
import net.minecraft.resources.ResourceLocation;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import javax.annotation.Nonnull;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

class BubbleManagerTest {

    @Test
    void applySnapshot_preservesIncomingServerOrderForStoredEntries() {
        BubbleManager manager = new TestBubbleManager();

        BubbleEntrySnapshot first = createSnapshot(BubbleChannel.SYSTEM, 1, 300, 3);
        BubbleEntrySnapshot second = createSnapshot(BubbleChannel.BEHAVIOR, 99, 100, 1);
        BubbleEntrySnapshot third = createSnapshot(BubbleChannel.CHAT, 50, 200, 2);

        manager.applySnapshot(List.of(first, second, third));

        List<UUID> storedOrder = new ArrayList<>(manager.getBubblesById().keySet());
        Assertions.assertEquals(List.of(first.bubbleId(), second.bubbleId(), third.bubbleId()), storedOrder);
    }

    @Test
    void getActiveBubble_usesRenderComparatorOrderingNotInsertionOrder() {
        BubbleManager manager = new TestBubbleManager();

        BubbleEntrySnapshot lowerPriorityChat = createSnapshot(BubbleChannel.CHAT, 1, 300, 3);
        BubbleEntrySnapshot higherPriorityBehavior = createSnapshot(BubbleChannel.BEHAVIOR, 100, 100, 1);

        manager.applySnapshot(List.of(lowerPriorityChat, higherPriorityBehavior));

        TestSpeechBubble active = (TestSpeechBubble) manager.getActiveBubble().orElseThrow();
        Assertions.assertEquals(higherPriorityBehavior.bubbleId(), active.bubbleId());
    }

    @Test
    void applySnapshot_retainedBubbleIdPreservesObjectIdentity() {
        TestBubbleManager manager = new TestBubbleManager();
        UUID retainedBubbleId = UUID.randomUUID();

        BubbleEntrySnapshot first = createSnapshot(retainedBubbleId, BubbleChannel.CHAT, 10, 100, 1);
        manager.applySnapshot(List.of(first));
        SpeechBubble firstBubbleRef = manager.getActiveBubble().orElseThrow();

        BubbleEntrySnapshot second = createSnapshot(retainedBubbleId, BubbleChannel.SYSTEM, 50, 200, 2);
        manager.applySnapshot(List.of(second));
        SpeechBubble secondBubbleRef = manager.getActiveBubble().orElseThrow();

        Assertions.assertSame(firstBubbleRef, secondBubbleRef);
        Assertions.assertEquals(1, manager.getCreateCount(retainedBubbleId));
    }

    @Test
    void applySnapshot_removedBubbleIdsArePruned() {
        TestBubbleManager manager = new TestBubbleManager();
        UUID keepId = UUID.randomUUID();
        UUID removeId = UUID.randomUUID();

        BubbleEntrySnapshot keep = createSnapshot(keepId, BubbleChannel.CHAT, 1, 100, 1);
        BubbleEntrySnapshot remove = createSnapshot(removeId, BubbleChannel.CHAT, 2, 101, 2);
        manager.applySnapshot(List.of(keep, remove));

        manager.applySnapshot(List.of(keep));

        Assertions.assertTrue(manager.getBubblesById().containsKey(keepId));
        Assertions.assertFalse(manager.getBubblesById().containsKey(removeId));
    }

    @Test
    void removeExpiredBubbles_keepsABubbleUntilItsExpiryTime_howeverOftenItIsCalled() {
        // Arrange
        BubbleManager manager = new TestBubbleManager();
        BubbleEntrySnapshot snapshot = createSnapshot(BubbleChannel.BEHAVIOR, 10, 100, 1);
        manager.applySnapshot(List.of(snapshot));

        // Act
        for (int frame = 0; frame < 1_000; frame++) {
            manager.removeExpiredBubbles(snapshot.expireGameTime() - 1);
        }
        boolean shownBeforeExpiry = manager.getBubblesById().containsKey(snapshot.bubbleId());
        manager.removeExpiredBubbles(snapshot.expireGameTime());

        // Assert
        Assertions.assertTrue(shownBeforeExpiry);
        Assertions.assertFalse(manager.getBubblesById().containsKey(snapshot.bubbleId()));
    }

    @Test
    void removeExpiredBubbles_usesTheLatestExpiryTime_whenTheContentIsUnchanged() {
        // Arrange
        BubbleManager manager = new TestBubbleManager();
        UUID bubbleId = new UUID(0L, 1L);
        BubbleEntrySnapshot initial = createSnapshot(bubbleId, BubbleChannel.BEHAVIOR, 10, 100, 1);
        BubbleEntrySnapshot refreshed = createSnapshot(bubbleId, BubbleChannel.BEHAVIOR, 10, 200, 1);
        manager.applySnapshot(List.of(initial));
        manager.applySnapshot(List.of(refreshed));

        // Act
        manager.removeExpiredBubbles(initial.expireGameTime());

        // Assert
        Assertions.assertTrue(manager.getBubblesById().containsKey(bubbleId));
    }

    @Test
    void applySnapshot_newBubbleIdsCreateNewInstances() {
        TestBubbleManager manager = new TestBubbleManager();
        UUID firstId = UUID.randomUUID();
        UUID secondId = UUID.randomUUID();

        BubbleEntrySnapshot first = createSnapshot(firstId, BubbleChannel.CHAT, 1, 100, 1);
        BubbleEntrySnapshot second = createSnapshot(secondId, BubbleChannel.CHAT, 1, 101, 2);

        manager.applySnapshot(List.of(first));
        manager.applySnapshot(List.of(first, second));

        Assertions.assertEquals(1, manager.getCreateCount(firstId));
        Assertions.assertEquals(1, manager.getCreateCount(secondId));
        Assertions.assertTrue(manager.getBubblesById().containsKey(secondId));
    }

    @Test
    void getActiveBubble_usesComparatorOrderingAfterReconciliation() {
        TestBubbleManager manager = new TestBubbleManager();
        UUID firstId = UUID.randomUUID();
        UUID secondId = UUID.randomUUID();

        BubbleEntrySnapshot first = createSnapshot(firstId, BubbleChannel.CHAT, 100, 100, 1);
        BubbleEntrySnapshot second = createSnapshot(secondId, BubbleChannel.CHAT, 50, 101, 2);
        manager.applySnapshot(List.of(first, second));

        TestSpeechBubble initialActive = (TestSpeechBubble) manager.getActiveBubble().orElseThrow();
        Assertions.assertEquals(firstId, initialActive.bubbleId());

        BubbleEntrySnapshot firstUpdated = createSnapshot(firstId, BubbleChannel.CHAT, 10, 200, 3);
        BubbleEntrySnapshot secondUpdated = createSnapshot(secondId, BubbleChannel.CHAT, 99, 201, 4);
        manager.applySnapshot(List.of(firstUpdated, secondUpdated));

        TestSpeechBubble reconciledActive = (TestSpeechBubble) manager.getActiveBubble().orElseThrow();
        Assertions.assertEquals(secondId, reconciledActive.bubbleId());
        Assertions.assertEquals(1, manager.getCreateCount(firstId));
        Assertions.assertEquals(1, manager.getCreateCount(secondId));
    }

    private static BubbleEntrySnapshot createSnapshot(BubbleChannel channel,
                                                      int priority,
                                                      long createdGameTime,
                                                      long sequenceNumber) {
        return createSnapshot(UUID.randomUUID(), channel, priority, createdGameTime, sequenceNumber, 0);
    }

    private static BubbleEntrySnapshot createSnapshot(UUID bubbleId,
                                                      BubbleChannel channel,
                                                      int priority,
                                                      long createdGameTime,
                                                      long sequenceNumber) {
        return createSnapshot(bubbleId, channel, priority, createdGameTime, sequenceNumber, 0);
    }

    private static BubbleEntrySnapshot createSnapshot(UUID bubbleId,
                                                      BubbleChannel channel,
                                                      int priority,
                                                      long createdGameTime,
                                                      long sequenceNumber,
                                                      int contentVersion) {
        return BubbleEntrySnapshot.builder()
                .bubbleId(bubbleId)
                .channel(channel)
                .ownerKey(null)
                .priority(priority)
                .expireGameTime(createdGameTime + 200)
                .createdGameTime(createdGameTime)
                .sequenceNumber(sequenceNumber)
                .contentVersion(contentVersion)
                .sourceType("test")
                .segments(List.of(BubbleSegment.Item.iconOnly(ResourceLocation.withDefaultNamespace("wheat"))))
                .build();
    }

    @Test
    void applySnapshot_bumpedContentVersion_rebuildsBubbleInstance() {
        // Arrange
        TestBubbleManager manager = new TestBubbleManager();
        UUID bubbleId = UUID.randomUUID();
        BubbleEntrySnapshot initial = createSnapshot(bubbleId, BubbleChannel.BEHAVIOR, 10, 100, 1, 0);
        manager.applySnapshot(List.of(initial));
        SpeechBubble firstBubble = manager.getActiveBubble().orElseThrow();

        // Act — same UUID, bumped contentVersion signals segment change
        BubbleEntrySnapshot updated = createSnapshot(bubbleId, BubbleChannel.BEHAVIOR, 10, 100, 1, 1);
        manager.applySnapshot(List.of(updated));

        // Assert — stale rendering instance must be discarded and a fresh one created
        SpeechBubble secondBubble = manager.getActiveBubble().orElseThrow();
        Assertions.assertNotSame(firstBubble, secondBubble);
        Assertions.assertEquals(2, manager.getCreateCount(bubbleId));
    }

    @Test
    void applySnapshot_unchangedContentVersion_preservesBubbleInstance() {
        // Arrange
        TestBubbleManager manager = new TestBubbleManager();
        UUID bubbleId = UUID.randomUUID();
        BubbleEntrySnapshot initial = createSnapshot(bubbleId, BubbleChannel.BEHAVIOR, 10, 100, 1, 0);
        manager.applySnapshot(List.of(initial));
        SpeechBubble firstBubble = manager.getActiveBubble().orElseThrow();

        // Act — same UUID, same contentVersion (metadata-only refresh, e.g. priority change)
        BubbleEntrySnapshot refreshed = createSnapshot(bubbleId, BubbleChannel.BEHAVIOR, 99, 200, 2, 0);
        manager.applySnapshot(List.of(refreshed));

        // Assert — same instance preserved so animation state (e.g. sprite frame clocks) is not reset
        SpeechBubble secondBubble = manager.getActiveBubble().orElseThrow();
        Assertions.assertSame(firstBubble, secondBubble);
        Assertions.assertEquals(1, manager.getCreateCount(bubbleId));
    }

    @Test
    void applySnapshot_failedRebuild_dropsSupersededBubble() {
        // Arrange
        TestBubbleManager manager = new TestBubbleManager();
        UUID bubbleId = new UUID(0L, 1L);
        manager.applySnapshot(List.of(createSnapshot(bubbleId, BubbleChannel.BEHAVIOR, 10, 100, 1, 0)));
        manager.failCreatesFor(bubbleId);

        // Act — bumped contentVersion whose rebuild fails
        manager.applySnapshot(List.of(createSnapshot(bubbleId, BubbleChannel.BEHAVIOR, 10, 100, 1, 1)));

        // Assert — the superseded segments must not stay on screen under the new contentVersion
        Assertions.assertFalse(manager.getBubblesById().containsKey(bubbleId));
    }

    @Test
    void render_drawsALoneBubbleAtItsUsualPlace() {
        // Arrange
        TestBubbleManager manager = new TestBubbleManager();
        UUID bubbleId = new UUID(0L, 1L);
        manager.applySnapshot(List.of(createSnapshot(bubbleId, BubbleChannel.BEHAVIOR, 10, 100, 1, 0)));

        // Act
        manager.render(RenderParameter.builder().build());

        // Assert
        Assertions.assertEquals(0.0D, manager.getDrawnBubble(bubbleId).raisedBy);
    }

    @ParameterizedTest
    @CsvSource({
            "1.0, 1.0, 1.0",
            "1.0, 4.0, 1.0",
            "4.0, 1.0, 4.0",
    })
    void render_stacksBubblesWithoutOverlap_whateverTheirHeights(double first, double second, double third) {
        // Arrange — a bubble with a higher priority is drawn lower
        TestBubbleManager manager = new TestBubbleManager();
        UUID lowest = new UUID(0L, 1L);
        UUID middle = new UUID(0L, 2L);
        UUID highest = new UUID(0L, 3L);
        manager.setHeight(lowest, first);
        manager.setHeight(middle, second);
        manager.setHeight(highest, third);
        manager.applySnapshot(List.of(
                createSnapshot(lowest, BubbleChannel.BEHAVIOR, 30, 100, 1, 0),
                createSnapshot(middle, BubbleChannel.BEHAVIOR, 20, 100, 2, 0),
                createSnapshot(highest, BubbleChannel.BEHAVIOR, 10, 100, 3, 0)));

        // Act
        manager.render(RenderParameter.builder().build());

        // Assert
        Assertions.assertTrue(manager.getDrawnBubble(middle).drawnBottom() >= manager.getDrawnBubble(lowest).drawnTop());
        Assertions.assertTrue(manager.getDrawnBubble(highest).drawnBottom() >= manager.getDrawnBubble(middle).drawnTop());
    }

    private static final class TestBubbleManager extends BubbleManager {

        private final Map<UUID, Double> heights = new HashMap<>();
        private final Map<UUID, TestSpeechBubble> createdBubbles = new HashMap<>();
        private final Map<UUID, Integer> createCounts = new HashMap<>();
        private final Set<UUID> failingCreates = new HashSet<>();

        @Override
        protected Optional<SpeechBubble> createBubble(BubbleEntrySnapshot entry) {
            this.createCounts.merge(entry.bubbleId(), 1, Integer::sum);
            if (this.failingCreates.contains(entry.bubbleId())) {
                return Optional.empty();
            }
            TestSpeechBubble bubble = new TestSpeechBubble(entry.bubbleId(), this.heights.getOrDefault(entry.bubbleId(), 1.0D));
            this.createdBubbles.put(entry.bubbleId(), bubble);
            return Optional.of(bubble);
        }

        private void setHeight(UUID bubbleId, double height) {
            this.heights.put(bubbleId, height);
        }

        private TestSpeechBubble getDrawnBubble(UUID bubbleId) {
            return this.createdBubbles.get(bubbleId);
        }

        private int getCreateCount(UUID bubbleId) {
            return this.createCounts.getOrDefault(bubbleId, 0);
        }

        private void failCreatesFor(UUID bubbleId) {
            this.failingCreates.add(bubbleId);
        }

    }

    /**
     * A bubble centered on its anchor that remembers where it was last drawn.
     */
    @RequiredArgsConstructor
    private static final class TestSpeechBubble implements SpeechBubble {

        private final UUID bubbleId;
        private final double height;
        private double raisedBy = Double.NaN;

        @Override
        public void render(@Nonnull RenderParameter parameter, double raisedBy) {
            this.raisedBy = raisedBy;
        }

        @Override
        public double getTop() {
            return this.height / 2.0D;
        }

        @Override
        public double getBottom() {
            return -this.height / 2.0D;
        }

        private UUID bubbleId() {
            return this.bubbleId;
        }

        private double drawnTop() {
            return this.raisedBy + this.getTop();
        }

        private double drawnBottom() {
            return this.raisedBy + this.getBottom();
        }

    }

}
