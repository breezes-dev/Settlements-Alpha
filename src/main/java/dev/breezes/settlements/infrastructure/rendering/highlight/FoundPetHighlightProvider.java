package dev.breezes.settlements.infrastructure.rendering.highlight;

import dev.breezes.settlements.di.ClientScope;
import dev.breezes.settlements.di.ClientSessionResettable;
import dev.breezes.settlements.domain.time.ClockTicks;
import dev.breezes.settlements.shared.annotations.functional.ClientSide;
import dev.breezes.settlements.shared.util.ClientMonotonicClock;
import jakarta.inject.Inject;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import net.minecraft.world.entity.Entity;

import javax.annotation.Nonnull;

/**
 * Highlights the pet the reader last asked to find, for a short time. The highlight ends early, and doesn't come back,
 * once the pet dies, leaves the client, or is no longer in the player's level, and when the session ends.
 */
@ClientSide
@ClientScope
@NoArgsConstructor(access = AccessLevel.PACKAGE, onConstructor_ = @Inject)
public final class FoundPetHighlightProvider implements EntityHighlightProvider, ClientSessionResettable {

    /**
     * Above the outlines that come with a held item, because the player asked for this one.
     */
    private static final int PRIORITY = 100;

    private static final int COLOR = 0xFFFFE9A8;
    private static final ClockTicks DURATION = ClockTicks.seconds(10);

    private final TimedHighlight<Entity> highlight = new TimedHighlight<>(ClientMonotonicClock.millisIn(DURATION));

    /**
     * Highlights the pet from now, in place of any other.
     */
    public void highlight(@Nonnull Entity pet) {
        this.highlight.start(pet, ClientMonotonicClock.nowMillis());
    }

    @Override
    public int priority() {
        return PRIORITY;
    }

    @Override
    public void contribute(@Nonnull EntityHighlightSink sink, @Nonnull EntityHighlightFrame frame) {
        Entity pet = this.highlight.targetAt(ClientMonotonicClock.nowMillis());
        if (pet == null) {
            return;
        }
        // An entity that leaves the client is removed from its level, so it no longer counts as alive
        if (!pet.isAlive() || pet.level() != frame.localPlayer().level()) {
            this.highlight.end();
            return;
        }

        sink.highlight(pet, COLOR);
    }

    @Override
    public void onClientSessionEnded() {
        this.highlight.end();
    }

}
