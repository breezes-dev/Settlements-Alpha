package dev.breezes.settlements.infrastructure.rendering.highlight;

import org.junit.jupiter.api.Test;

import javax.annotation.Nonnull;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;

class EntityHighlightRendererTest {

    @Test
    void orderedByPrecedence_higherPriorityProviderSortsFirst() {
        // Arrange
        FakeProvider lowPriority = new FakeProvider(10);
        FakeProvider highPriority = new FakeProvider(100);

        // Act
        List<EntityHighlightProvider> ordered = EntityHighlightRenderer.orderedByPrecedence(List.of(lowPriority, highPriority));

        // Assert — Set iteration order does not reliably place either provider first, so this depends
        // on the sort here rather than on incidental collection order.
        assertEquals(List.of(highPriority, lowPriority), ordered);
    }

    @Test
    void orderedByPrecedence_equalPriorityBreaksTieByClassName() {
        // Arrange
        FakeProvider zProvider = new ZTieProvider(50);
        FakeProvider aProvider = new ATieProvider(50);

        // Act
        List<EntityHighlightProvider> ordered = EntityHighlightRenderer.orderedByPrecedence(List.of(zProvider, aProvider));

        // Assert — sorting on priority alone leaves this pair's order undefined.
        assertEquals(List.of(aProvider, zProvider), ordered);
    }

    @Test
    void byAimThenPriorityThenProximity_keepsAFarHighPriorityTarget_overNearerLowPriorityOnes() {
        // Arrange
        Map<String, Integer> priorities = Map.of("aimed", 0, "far asked for", 1, "near", 0, "nearer", 0);
        Map<String, Double> distances = Map.of("aimed", 50.0, "far asked for", 9_000.0, "near", 4.0, "nearer", 1.0);
        List<String> highlighted = new ArrayList<>(List.of("near", "far asked for", "nearer", "aimed"));

        // Act
        highlighted.sort(EntityHighlightRenderer.byAimThenPriorityThenProximity("aimed", priorities::get,
                distances::get));

        // Assert
        assertEquals(List.of("aimed", "far asked for", "nearer", "near"), highlighted);
    }

    private static class FakeProvider implements EntityHighlightProvider {

        private final int priority;

        private FakeProvider(int priority) {
            this.priority = priority;
        }

        @Override
        public int priority() {
            return this.priority;
        }

        @Override
        public void contribute(@Nonnull EntityHighlightSink sink, @Nonnull EntityHighlightFrame frame) {
        }

    }

    private static final class ATieProvider extends FakeProvider {
        private ATieProvider(int priority) {
            super(priority);
        }
    }

    private static final class ZTieProvider extends FakeProvider {
        private ZTieProvider(int priority) {
            super(priority);
        }
    }

}
