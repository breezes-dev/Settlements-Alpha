package dev.breezes.settlements.bootstrap.event;

import dev.breezes.settlements.application.ai.inference.InferenceCapability;
import dev.breezes.settlements.application.ai.inference.InferenceConfig;
import dev.breezes.settlements.application.ai.inference.InferenceGate;
import dev.breezes.settlements.application.ai.inference.InferenceGate.MasterSwitchState;
import dev.breezes.settlements.application.ai.inference.InferenceTransport;
import dev.breezes.settlements.di.ServerComponent;
import dev.breezes.settlements.di.SettlementsDagger;
import dev.breezes.settlements.shared.logging.LogCategory;
import lombok.CustomLog;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.server.ServerAboutToStartEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;

import java.util.StringJoiner;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.function.Consumer;

@EventBusSubscriber
@CustomLog
public final class ServerLifecycleEvents {

    @SubscribeEvent
    public static void onServerAboutToStart(ServerAboutToStartEvent event) {
        log.debug("Initializing server subcomponent");
        ServerComponent serverComponent = SettlementsDagger.component().serverComponentFactory().create();
        // Resolve the binding before publishing the graph so an invalid planning menu fails startup.
        serverComponent.situationalIntentionRules();
        SettlementsDagger.initializeServer(serverComponent);

        InferenceGate inferenceGate = serverComponent.inferenceGate();
        logInferenceState(inferenceGate, serverComponent.inferenceConfig());

        log.debug("Registering events");
        NeoForge.EVENT_BUS.register(serverComponent.playerSettlementTracker());
        NeoForge.EVENT_BUS.register(serverComponent.settlementArrivalAnnouncer());
        NeoForge.EVENT_BUS.register(serverComponent.executionFeedbackRecorder());
        NeoForge.EVENT_BUS.register(serverComponent.dayRecordRecorder());
        NeoForge.EVENT_BUS.register(serverComponent.generatedSettlementRecordServerEvents());
        NeoForge.EVENT_BUS.register(serverComponent.uiSyncServerEvents());
        NeoForge.EVENT_BUS.register(serverComponent.courtshipSessionReaperServerEvents());
        NeoForge.EVENT_BUS.register(serverComponent.resourceIndexRefresherServerEvents());
        NeoForge.EVENT_BUS.register(serverComponent.unfinishedTeardownServerEvents());
        NeoForge.EVENT_BUS.register(serverComponent.settlementFoundingTicketServerEvents());
        NeoForge.EVENT_BUS.register(serverComponent.settlementHealthServerEvents());
        NeoForge.EVENT_BUS.register(serverComponent.settlementClaimSyncServerEvents());
        NeoForge.EVENT_BUS.register(serverComponent.settlementDirectorySyncServerEvents());
        NeoForge.EVENT_BUS.register(serverComponent.tradeSessionReaperServerEvents());
        NeoForge.EVENT_BUS.register(serverComponent.raidWaveMarkServerEvents());
        NeoForge.EVENT_BUS.register(serverComponent.villagerConversionServerEvents());
        NeoForge.EVENT_BUS.register(serverComponent.villageAnimalSpawnerServerEvents());
        NeoForge.EVENT_BUS.register(serverComponent.worldgenVillagerReplacementServerEvents());
        NeoForge.EVENT_BUS.register(serverComponent.cultivationSeedSyncServerEvents());
        NeoForge.EVENT_BUS.register(serverComponent.villageDayTypeSyncServerEvents());

        // Gossips fire even when inference is off, so the session reaper must run regardless
        NeoForge.EVENT_BUS.register(serverComponent.gossipSessionReaperServerEvents());

        forEachCapabilityHandler(serverComponent, NeoForge.EVENT_BUS::register);
    }

    @SubscribeEvent
    public static void onServerStopped(ServerStoppedEvent event) {
        log.debug("De-registering events");
        ServerComponent serverComponent = SettlementsDagger.serverOrNull();
        if (serverComponent != null) {
            InferenceGate inferenceGate = serverComponent.inferenceGate();

            serverComponent.managedExecutors().forEach(ServerLifecycleEvents::shutdownExecutor);

            // Cancel every in-flight inference exchange BEFORE closing the transport
            if (inferenceGate.isEnabled(InferenceCapability.PLAN)) {
                serverComponent.planRequestService().cancelAll();
            }
            if (inferenceGate.isEnabled(InferenceCapability.PERSONA)) {
                serverComponent.personaGenerationService().shutdown();
            }
            if (inferenceGate.isEnabled(InferenceCapability.MONOLOGUE)) {
                serverComponent.dialogueProvider().cancelInflightSweep();
            }
            if (inferenceGate.isAnyCapabilityEnabled()) {
                closeInferenceTransport(serverComponent.inferenceTransport());
            }

            // Each handler is @ServerScope, so its accessor returns the instance registered at start
            // An unscoped handler's accessor would build a new instance, and unregistering that would do nothing
            NeoForge.EVENT_BUS.unregister(serverComponent.playerSettlementTracker());
            NeoForge.EVENT_BUS.unregister(serverComponent.settlementArrivalAnnouncer());
            NeoForge.EVENT_BUS.unregister(serverComponent.executionFeedbackRecorder());
            NeoForge.EVENT_BUS.unregister(serverComponent.dayRecordRecorder());
            NeoForge.EVENT_BUS.unregister(serverComponent.generatedSettlementRecordServerEvents());
            NeoForge.EVENT_BUS.unregister(serverComponent.uiSyncServerEvents());
            NeoForge.EVENT_BUS.unregister(serverComponent.courtshipSessionReaperServerEvents());
            NeoForge.EVENT_BUS.unregister(serverComponent.resourceIndexRefresherServerEvents());
            NeoForge.EVENT_BUS.unregister(serverComponent.unfinishedTeardownServerEvents());
            NeoForge.EVENT_BUS.unregister(serverComponent.settlementFoundingTicketServerEvents());
            NeoForge.EVENT_BUS.unregister(serverComponent.settlementHealthServerEvents());
            NeoForge.EVENT_BUS.unregister(serverComponent.settlementClaimSyncServerEvents());
            NeoForge.EVENT_BUS.unregister(serverComponent.settlementDirectorySyncServerEvents());
            NeoForge.EVENT_BUS.unregister(serverComponent.tradeSessionReaperServerEvents());
            NeoForge.EVENT_BUS.unregister(serverComponent.raidWaveMarkServerEvents());
            NeoForge.EVENT_BUS.unregister(serverComponent.villagerConversionServerEvents());
            NeoForge.EVENT_BUS.unregister(serverComponent.villageAnimalSpawnerServerEvents());
            NeoForge.EVENT_BUS.unregister(serverComponent.worldgenVillagerReplacementServerEvents());
            NeoForge.EVENT_BUS.unregister(serverComponent.cultivationSeedSyncServerEvents());
            NeoForge.EVENT_BUS.unregister(serverComponent.villageDayTypeSyncServerEvents());
            NeoForge.EVENT_BUS.unregister(serverComponent.gossipSessionReaperServerEvents());

            forEachCapabilityHandler(serverComponent, NeoForge.EVENT_BUS::unregister);
        }

        log.debug("Clearing server subcomponent");
        SettlementsDagger.clearServer();
    }

    /**
     * Applies the action to the event handlers of each enabled capability. Start and stop both go through here, so a
     * handler registered at start is the one unregistered at stop.
     */
    private static void forEachCapabilityHandler(ServerComponent serverComponent, Consumer<Object> action) {
        InferenceGate inferenceGate = serverComponent.inferenceGate();
        if (inferenceGate.isEnabled(InferenceCapability.MONOLOGUE)) {
            action.accept(serverComponent.worldEventBusReaperServerEvents());
            action.accept(serverComponent.eveningDialoguePackSweepServerEvents());
        }
        if (inferenceGate.isEnabled(InferenceCapability.PLAN)) {
            action.accept(serverComponent.planRequestPumpServerEvents());
        }
        if (inferenceGate.isEnabled(InferenceCapability.PERSONA)) {
            action.accept(serverComponent.personaSweepServerEvents());
        }
    }

    /**
     * Logs each capability's effective state once per server start. The two cases where the master switch is on but
     * nothing can run get a warning, since both leave SIS silently unused, and so does a locale SIS would refuse.
     */
    private static void logInferenceState(InferenceGate inferenceGate, InferenceConfig inferenceConfig) {
        StringJoiner capabilityStates = new StringJoiner(", ");
        for (InferenceCapability capability : InferenceCapability.values()) {
            capabilityStates.add(capability + " " + (inferenceGate.isEnabled(capability) ? "ON" : "OFF"));
        }
        log.as(LogCategory.INFERENCE).info("SIS capabilities: {}", capabilityStates);

        MasterSwitchState masterSwitchState = inferenceGate.getMasterSwitchState();
        if (masterSwitchState == MasterSwitchState.MISSING_ENDPOINT) {
            log.as(LogCategory.INFERENCE).warn("SIS is enabled but no endpoint is set, so every capability stays off. "
                    + "Set endpoint_base_url in inference.toml.");
        } else if (masterSwitchState == MasterSwitchState.ENDPOINT_CONFIGURED && !inferenceGate.isAnyCapabilityEnabled()) {
            log.as(LogCategory.INFERENCE).warn("SIS is enabled with an endpoint, but every capability is off, so nothing "
                    + "is sent to SIS. Set enabled = true in a [capability_monologue], [capability_plan], or "
                    + "[capability_persona] section of inference.toml.");
        }

        if (inferenceGate.isAnyCapabilityEnabled() && !inferenceConfig.hasAcceptedLocaleShape()) {
            log.as(LogCategory.INFERENCE).warn("The locale '{}' in inference.toml is not 1 to 16 lowercase letters, digits, or "
                            + "underscores starting with a letter, so SIS refuses every request. Set it to a language code such as en_us.",
                    inferenceConfig.locale());
        }
    }

    private static void shutdownExecutor(ExecutorService executor) {
        executor.shutdown();
        try {
            if (!executor.awaitTermination(5, TimeUnit.SECONDS)) {
                executor.shutdownNow();
            }
        } catch (InterruptedException exception) {
            executor.shutdownNow();
            Thread.currentThread().interrupt();
        }
    }

    private static void closeInferenceTransport(InferenceTransport transport) {
        try {
            transport.close();
        } catch (RuntimeException exception) {
            log.as(LogCategory.INFERENCE).error("Failed to close inference transport", exception);
        }
    }

}
