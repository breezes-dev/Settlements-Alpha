package dev.breezes.settlements.application.ai.dialogue;

import dagger.Lazy;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;

import javax.annotation.Nonnull;

/**
 * Creates the {@link DialogueProvider} for the MONOLOGUE capability's state.
 */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class DialogueProviderFactory {

    /**
     * Creates the scripted provider while MONOLOGUE is off, and the rehearsed provider once it is on.
     * <p>
     * The rehearsed provider wraps the scripted floor as its fallback, so villagers still speak when no pre-generated
     * pack is available. The monologue request service is resolved only when MONOLOGUE is on, so a scripted setup
     * never constructs the monologue gateway and HTTP transport chain.
     *
     * @param config                  the always-available dialogue configuration snapshot
     * @param lineIndex               scripted line catalog used by the scripted floor
     * @param monologueRequestService handles SIS round-trips for the evening sweep, lazily resolved
     * @param monologueEnabled        whether the MONOLOGUE capability is on
     */
    public static DialogueProvider create(@Nonnull DialogueConfig config,
                                          @Nonnull DialogueLineIndex lineIndex,
                                          @Nonnull Lazy<MonologueRequestService> monologueRequestService,
                                          boolean monologueEnabled) {
        DialogueProvider scriptedProvider = new ScriptedDialogueProvider(lineIndex, config);
        if (!monologueEnabled) {
            return scriptedProvider;
        }
        return new RehearsedDialogueProvider(scriptedProvider, monologueRequestService.get());
    }

}
