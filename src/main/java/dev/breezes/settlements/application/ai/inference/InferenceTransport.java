package dev.breezes.settlements.application.ai.inference;

import java.time.Duration;
import java.util.UUID;
import java.util.function.Consumer;

/**
 * Capability-agnostic transport seam for the external inference backend.
 */
public interface InferenceTransport extends AutoCloseable {

    /**
     * Sends a streaming request that invokes {@code onLine} for each NDJSON line as it arrives,
     * rather than waiting for the full body.
     * <p>
     * The returned handle lets the caller cancel the in-flight exchange (aborting the HTTP
     * connection so the backend sees the disconnect and can free resources) and observe
     * stream completion via a future that never completes exceptionally.
     * <p>
     * Lines are delivered before the deadline expires and before cancel takes effect; the caller
     * must guard at the install site to handle stragglers from a canceled stream.
     * <p>
     * Never throws for a request it cannot build, such as one to an endpoint or with an API key the transport refuses.
     * It logs the failure and returns a handle that is already complete. Not to be called after {@link #close()}.
     *
     * @param capability capability discriminator that selects the backend endpoint
     * @param requestId  the id the envelope carries, chosen by the caller so it is known before the first line arrives
     * @param payload    request body serialized as the capability's expected shape
     * @param deadline   wall-clock budget for the whole exchange, from sending to the last line; on expiry the exchange
     *                   is aborted and the stream ends
     * @param onLine     invoked on the HTTP client's executor thread for each non-blank line
     * @return a handle for cancellation and completion observation
     */
    InferenceStreamHandle postStreaming(InferenceCapability capability, UUID requestId, Object payload, Duration deadline, Consumer<String> onLine);

    /**
     * Renders the exact wire request body that {@link #postStreaming} would send, without transmitting it.
     * <p>
     * Exposes the full envelope shape — protocol version, the given request id, locale, capability, and
     * deadline fields — so dev tools can capture byte-faithful payloads for offline prompt iteration
     * and gateway-test fixtures, without duplicating the envelope construction logic.
     */
    String renderEnvelope(InferenceCapability capability, UUID requestId, Object payload, Duration deadline);

    /**
     * Aborts open exchanges and releases transport resources.
     */
    @Override
    void close();

}
