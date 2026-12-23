package dev.breezes.settlements.infrastructure.rendering.bubbles;

import dev.breezes.settlements.application.ui.bubble.BubbleEntrySnapshot;
import dev.breezes.settlements.infrastructure.rendering.bubbles.canvas.SpeechBubble;
import dev.breezes.settlements.infrastructure.rendering.bubbles.registry.SegmentComposedSpeechBubble;
import dev.breezes.settlements.shared.annotations.functional.ClientSide;
import lombok.Builder;
import lombok.CustomLog;
import lombok.Getter;

import javax.annotation.Nonnull;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

@Getter
@CustomLog
@ClientSide
public class BubbleManager {

    private static final double STACKED_BUBBLE_GAP = 0.025D;
    private static final int DEFAULT_VISIBILITY_BLOCKS = 32;
    private static final Comparator<BubbleViewEntry> RENDER_ORDER = Comparator
            .comparingInt(BubbleViewEntry::channelOrder)
            .thenComparing(Comparator.comparingInt(BubbleViewEntry::priority).reversed())
            .thenComparingLong(BubbleViewEntry::createdGameTime)
            .thenComparingLong(BubbleViewEntry::sequenceNumber);

    private final Map<UUID, BubbleViewEntry> bubblesById;

    public BubbleManager() {
        this.bubblesById = new LinkedHashMap<>();
    }

    public Optional<SpeechBubble> getActiveBubble() {
        return this.bubblesById.values().stream()
                .min(RENDER_ORDER)
                .map(BubbleViewEntry::bubble);
    }

    /**
     * Drops the bubbles whose expiry time has come.
     *
     * @param gameTime the current game time of the level the villager is in
     */
    public void removeExpiredBubbles(long gameTime) {
        this.bubblesById.values().removeIf(entry -> entry.expireGameTime() <= gameTime);
    }

    public void render(@Nonnull RenderParameter parameter) {
        List<BubbleViewEntry> orderedEntries = this.getOrderedEntries();
        double raisedBy = 0.0D;
        for (int i = 0; i < orderedEntries.size(); i++) {
            SpeechBubble bubble = orderedEntries.get(i).bubble();
            if (i > 0) {
                SpeechBubble bubbleBelow = orderedEntries.get(i - 1).bubble();
                raisedBy += bubbleBelow.getTop() + STACKED_BUBBLE_GAP - bubble.getBottom();
            }
            bubble.render(parameter, raisedBy);
        }
    }

    public void removeAllBubbles() {
        this.bubblesById.clear();
    }

    public void applySnapshot(@Nonnull List<BubbleEntrySnapshot> entries) {
        Map<UUID, BubbleEntrySnapshot> incomingById = new LinkedHashMap<>();
        for (BubbleEntrySnapshot entry : entries) {
            incomingById.put(entry.bubbleId(), entry);
        }

        this.bubblesById.keySet().retainAll(incomingById.keySet());

        for (Map.Entry<UUID, BubbleEntrySnapshot> incomingEntry : incomingById.entrySet()) {
            BubbleEntrySnapshot snapshot = incomingEntry.getValue();
            BubbleViewEntry existing = this.bubblesById.get(snapshot.bubbleId());

            if (existing != null) {
                // Rebuild when contentVersion mismatch, aka the server changed the bubble's content
                // Otherwise preserve the existing instance to avoid resetting per-bubble state
                boolean contentChanged = existing.contentVersion() != snapshot.contentVersion();
                Optional<SpeechBubble> bubble = contentChanged
                        ? this.createBubble(snapshot)
                        : Optional.of(existing.bubble());
                if (bubble.isEmpty()) {
                    // Keeping the old instance would pair superseded segments with the new contentVersion, so no
                    // later snapshot would retry the rebuild. Dropping the entry matches a failed first build: the
                    // bubble stays absent until a later snapshot builds it successfully.
                    this.bubblesById.remove(snapshot.bubbleId());
                    continue;
                }

                this.bubblesById.put(snapshot.bubbleId(), BubbleViewEntry.builder()
                        .bubble(bubble.get())
                        .contentVersion(snapshot.contentVersion())
                        .channelOrder(snapshot.channel().ordinal())
                        .priority(snapshot.priority())
                        .createdGameTime(snapshot.createdGameTime())
                        .expireGameTime(snapshot.expireGameTime())
                        .sequenceNumber(snapshot.sequenceNumber())
                        .build());
                continue;
            }

            this.createBubble(snapshot)
                    .ifPresent(bubble -> this.bubblesById.put(snapshot.bubbleId(), BubbleViewEntry.builder()
                            .bubble(bubble)
                            .contentVersion(snapshot.contentVersion())
                            .channelOrder(snapshot.channel().ordinal())
                            .priority(snapshot.priority())
                            .createdGameTime(snapshot.createdGameTime())
                            .expireGameTime(snapshot.expireGameTime())
                            .sequenceNumber(snapshot.sequenceNumber())
                            .build()));
        }
    }

    protected Optional<SpeechBubble> createBubble(@Nonnull BubbleEntrySnapshot entry) {
        try {
            return Optional.of(new SegmentComposedSpeechBubble(entry.segments(), DEFAULT_VISIBILITY_BLOCKS));
        } catch (Exception e) {
            log.error("Failed to generate bubble from snapshot: {}", entry, e);
            return Optional.empty();
        }
    }

    private List<BubbleViewEntry> getOrderedEntries() {
        List<BubbleViewEntry> entries = new ArrayList<>(this.bubblesById.values());
        entries.sort(RENDER_ORDER);
        return entries;
    }

    @Builder
    private record BubbleViewEntry(SpeechBubble bubble,
                                   int channelOrder,
                                   int priority,
                                   long createdGameTime,
                                   long expireGameTime,
                                   long sequenceNumber,
                                   int contentVersion) {
    }

}
