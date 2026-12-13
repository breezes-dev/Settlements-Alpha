package dev.breezes.settlements.application.ui.sync;

import dev.breezes.settlements.infrastructure.network.features.ui.sync.UiChannel;
import lombok.Builder;
import lombok.Getter;
import lombok.Singular;
import org.apache.commons.lang3.Validate;

import java.util.List;
import java.util.Set;

/**
 * Server configuration for a UI channel with a nonempty, immutable list of distinct snapshot publishers in insertion
 * order.
 */
@Getter
public class UiServerChannelDefinition {

    private final UiChannel channel;
    private final String defaultUnavailableReasonKey;
    private final UiSessionValidator validator;
    private final List<UiSnapshotPublisher> snapshotPublishers;

    /**
     * @throws IllegalArgumentException if the publishers are empty, hold a null, or name one publisher more than once
     */
    @Builder
    private UiServerChannelDefinition(UiChannel channel,
                                      String defaultUnavailableReasonKey,
                                      UiSessionValidator validator,
                                      @Singular List<UiSnapshotPublisher> snapshotPublishers) {
        Validate.notEmpty(snapshotPublishers, "UI channel %s needs at least one snapshot publisher", channel);
        Validate.noNullElements(snapshotPublishers, "UI channel %s must not list a null snapshot publisher", channel);
        // A publisher listed twice would send its opening snapshots twice and tick twice per session
        Validate.isTrue(Set.copyOf(snapshotPublishers).size() == snapshotPublishers.size(),
                "UI channel %s must list each snapshot publisher once", channel);
        this.channel = channel;
        this.defaultUnavailableReasonKey = defaultUnavailableReasonKey;
        this.validator = validator;
        this.snapshotPublishers = snapshotPublishers;
    }

}
