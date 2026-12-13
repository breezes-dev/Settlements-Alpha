package dev.breezes.settlements.application.ui.sync;

import dev.breezes.settlements.infrastructure.network.features.ui.sync.UiChannel;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.mock;

class UiServerChannelDefinitionTest {

    @Test
    void build_withNoPublisher_isRejected() {
        // Arrange
        UiServerChannelDefinition.UiServerChannelDefinitionBuilder builder = definitionBuilder();

        // Act and Assert
        assertThrows(IllegalArgumentException.class, builder::build);
    }

    @Test
    void build_withNullPublisher_isRejected() {
        // Arrange
        UiServerChannelDefinition.UiServerChannelDefinitionBuilder builder = definitionBuilder()
                .snapshotPublisher(mock(UiSnapshotPublisher.class))
                .snapshotPublisher(null);

        // Act and Assert
        assertThrows(IllegalArgumentException.class, builder::build);
    }

    @Test
    void build_withOnePublisherListedTwice_isRejected() {
        // Arrange
        UiSnapshotPublisher publisher = mock(UiSnapshotPublisher.class);
        UiServerChannelDefinition.UiServerChannelDefinitionBuilder builder = definitionBuilder()
                .snapshotPublisher(publisher)
                .snapshotPublisher(mock(UiSnapshotPublisher.class))
                .snapshotPublisher(publisher);

        // Act and Assert
        assertThrows(IllegalArgumentException.class, builder::build);
    }

    private static UiServerChannelDefinition.UiServerChannelDefinitionBuilder definitionBuilder() {
        return UiServerChannelDefinition.builder()
                .channel(UiChannel.VILLAGER_BOOK)
                .defaultUnavailableReasonKey("ui.settlements.book.unavailable")
                .validator(UiSessionValidator.ALWAYS_VALID);
    }

}
