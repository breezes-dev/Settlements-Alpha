package dev.breezes.settlements.application.ai.dialogue;

import dagger.Lazy;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Unit tests for {@link DialogueProviderFactory} provider choice and fallback wiring.
 */
@ExtendWith(MockitoExtension.class)
class DialogueProviderFactoryTest {

    @Mock
    private MonologueRequestService monologueRequestService;

    @Test
    void create_monologueOff_returnsScriptedProviderAndNeverResolvesTheMonologueService() {
        // Arrange — a Lazy that fails on use stands in for the gateway and transport chain
        Lazy<MonologueRequestService> lazyMonologue = () -> {
            throw new AssertionError("The monologue service must not be resolved while MONOLOGUE is off");
        };

        // Act
        DialogueProvider provider = DialogueProviderFactory.create(
                new DialogueConfig(true, 120), new DialogueLineIndex(), lazyMonologue, false);

        // Assert
        assertInstanceOf(ScriptedDialogueProvider.class, provider);
        assertTrue(provider.isEnabled());
    }

    @Test
    void create_monologueOn_returnsRehearsedProviderThatSupportsTheEveningSweep() {
        // Arrange
        Lazy<MonologueRequestService> lazyMonologue = () -> this.monologueRequestService;

        // Act
        DialogueProvider provider = DialogueProviderFactory.create(
                new DialogueConfig(true, 120), new DialogueLineIndex(), lazyMonologue, true);

        // Assert — the scripted floor is the fallback rung, so the provider stays enabled
        assertInstanceOf(RehearsedDialogueProvider.class, provider);
        assertTrue(provider.isEnabled());
        assertTrue(provider.supportsRehearsedDialogSweep());
    }

}
