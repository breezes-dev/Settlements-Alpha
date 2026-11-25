package dev.breezes.settlements.application.ai.inference;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Verifies that the serialize seam on {@link HttpInferenceTransport} renders the full
 * envelope shape — protocol version, capability, deadline fields, and nested payload —
 * so dump commands and future gateway-test fixtures are byte-faithful to what a streaming
 * post would actually send.
 * <p>
 * deadlineSlackMillis must never appear on the wire — SIS uses extra="forbid" and rejects
 * unknown fields.
 */
class InferenceTransportSerializeSeamTest {

    private static final UUID REQUEST_ID = new UUID(0L, 1L);

    private HttpInferenceTransport transport;

    @AfterEach
    void tearDown() {
        if (this.transport != null) {
            this.transport.close();
        }
    }

    @Test
    void renderEnvelope_includesProtocolVersionAndCapability() {
        // Arrange
        this.transport = newTransport("http://localhost:9999", "");

        // Act
        String json = this.transport.renderEnvelope(
                InferenceCapability.MONOLOGUE,
                REQUEST_ID,
                new SamplePayload("hello"),
                Duration.ofSeconds(30));

        // Assert – envelope fields must be present regardless of payload content
        assertTrue(json.contains("\"protocolVersion\":" + InferenceProtocol.VERSION),
                "Must include protocolVersion");
        assertTrue(json.contains("\"capability\":\"MONOLOGUE\""),
                "Must include capability discriminator");
    }

    @Test
    void renderEnvelope_includesDeadlineMillisAndOmitsSlack() {
        // Arrange
        this.transport = newTransport("http://localhost:9999", "");

        // Act
        String json = this.transport.renderEnvelope(
                InferenceCapability.MONOLOGUE,
                REQUEST_ID,
                new SamplePayload("payload"),
                Duration.ofMillis(5000));

        // Assert
        assertTrue(json.contains("\"deadlineMillis\":5000"),
                "deadlineMillis must reflect the supplied duration");
        assertFalse(json.contains("deadlineSlackMillis"),
                "deadlineSlackMillis must not appear — SIS extra=forbid rejects it");
    }

    @Test
    void renderEnvelope_includesNestedPayload() {
        // Arrange
        this.transport = newTransport("http://localhost:9999", "");

        // Act
        String json = this.transport.renderEnvelope(
                InferenceCapability.MONOLOGUE,
                REQUEST_ID,
                new SamplePayload("grounding seed"),
                Duration.ofSeconds(10));

        // Assert – the payload object is nested, not flattened into the envelope
        assertTrue(json.contains("\"payload\""), "Payload must be nested under 'payload' key");
        assertTrue(json.contains("\"message\":\"grounding seed\""),
                "Payload content must appear inside the envelope JSON");
    }

    @Test
    void renderEnvelope_includesRequestId() {
        // Arrange
        this.transport = newTransport("http://localhost:9999", "");

        // Act
        String json = this.transport.renderEnvelope(
                InferenceCapability.MONOLOGUE,
                REQUEST_ID,
                new SamplePayload("test"),
                Duration.ofSeconds(1));

        // Assert – the supplied request id is the one on the wire
        assertTrue(json.contains("\"requestId\":\"" + REQUEST_ID + "\""), "requestId must be the one supplied");
    }

    private HttpInferenceTransport newTransport(String endpoint, String apiKey) {
        InferenceConfig config = new InferenceConfig(true, endpoint, apiKey, "en_us");
        return new HttpInferenceTransport(config);
    }

    private record SamplePayload(String message) {
    }

}
