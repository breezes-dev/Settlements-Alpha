package dev.breezes.settlements.application.ai.inference;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.sun.net.httpserver.Headers;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpHandler;
import com.sun.net.httpserver.HttpServer;
import dev.breezes.settlements.shared.logging.CapturedLog4jEvents;
import org.apache.logging.log4j.core.LogEvent;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import javax.annotation.Nullable;
import java.io.IOException;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.Semaphore;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

class HttpInferenceTransportTest {

    private static final UUID REQUEST_ID = new UUID(0L, 1L);
    private static final String LOCALE = "fr_fr";
    // Bounds a streaming server's writes, so a client that never disconnects ends the handler instead of hanging it
    private static final int MAX_STREAMED_CHUNKS = 600;

    private final List<HttpInferenceTransport> transports = new ArrayList<>();
    private HttpServer server;
    private ExecutorService serverExecutor;

    @AfterEach
    void tearDown() {
        for (HttpInferenceTransport transport : this.transports) {
            transport.close();
        }

        if (this.server != null) {
            this.server.stop(0);
        }

        if (this.serverExecutor != null) {
            this.serverExecutor.shutdownNow();
        }
    }

    @Test
    void postStreaming_sendsProtocolEnvelopeWithoutAuthorizationWhenApiKeyIsBlank() throws Exception {
        // Arrange
        CapturedRequest capturedRequest = startServer(200, "{\"ok\":true}");
        HttpInferenceTransport transport = newTransport(config(baseUrl(), ""));

        // Act
        transport.postStreaming(InferenceCapability.MONOLOGUE, REQUEST_ID, TestPayload.of("hello"),
                Duration.ofMillis(750), line -> {
                }).completion().get(5, TimeUnit.SECONDS);

        // Assert
        assertTrue(capturedRequest.awaitRequest());
        assertEquals("/v1/monologue", capturedRequest.path());
        assertEquals(Integer.toString(InferenceProtocol.VERSION), capturedRequest.header("X-Settlements-Inference-Protocol"));
        assertEquals("application/json", capturedRequest.header("Content-Type"));
        assertTrue(capturedRequest.headers("Authorization").isEmpty());
        JsonObject envelope = JsonParser.parseString(capturedRequest.body()).getAsJsonObject();
        assertEquals(InferenceProtocol.VERSION, envelope.get("protocolVersion").getAsInt());
        assertEquals("MONOLOGUE", envelope.get("capability").getAsString());
        assertEquals(REQUEST_ID.toString(), envelope.get("requestId").getAsString());
        assertEquals(LOCALE, envelope.get("locale").getAsString());
        assertEquals(750, envelope.get("deadlineMillis").getAsLong());
        assertFalse(envelope.has("deadlineSlackMillis"), "deadlineSlackMillis must not appear — SIS extra=forbid rejects it");
        assertEquals("hello", envelope.getAsJsonObject("payload").get("message").getAsString());
    }

    @Test
    void postStreaming_sendsBearerAuthorizationWhenApiKeyIsConfigured() throws Exception {
        // Arrange
        CapturedRequest capturedRequest = startServer(200, "{\"ok\":true}");
        HttpInferenceTransport transport = newTransport(config(baseUrl(), "secret-token"));

        // Act
        transport.postStreaming(InferenceCapability.MONOLOGUE, REQUEST_ID, TestPayload.of("hello"),
                Duration.ofSeconds(1), line -> {
                }).completion().get(5, TimeUnit.SECONDS);

        // Assert
        assertTrue(capturedRequest.awaitRequest());
        assertEquals("Bearer secret-token", capturedRequest.header("Authorization"));
    }

    @Test
    void postStreaming_deliversEachNonBlankLineInOrder() throws Exception {
        // Arrange — three NDJSON lines with a blank line that must be skipped
        String body = "{\"a\":1}\n{\"b\":2}\n\n{\"c\":3}\n";
        startServer(exchange -> respondFixed(exchange, 200, body));
        HttpInferenceTransport transport = newTransport(config(baseUrl(), ""));
        List<String> received = Collections.synchronizedList(new ArrayList<>());

        // Act
        InferenceStreamHandle handle = transport.postStreaming(
                InferenceCapability.MONOLOGUE, REQUEST_ID, TestPayload.of("hello"), Duration.ofSeconds(5), received::add);
        handle.completion().get(5, TimeUnit.SECONDS);

        // Assert — blank line dropped, order preserved
        assertEquals(List.of("{\"a\":1}", "{\"b\":2}", "{\"c\":3}"), received);
    }

    @Test
    void postStreaming_nonSuccessStatus_deliversNoLinesAndCompletes() throws Exception {
        // Arrange — backend errors out; its error body must never surface as lines
        startServer(exchange -> respondFixed(exchange, 503, "{\"error\":\"unavailable\"}\n"));
        HttpInferenceTransport transport = newTransport(config(baseUrl(), ""));
        List<String> received = Collections.synchronizedList(new ArrayList<>());

        // Act
        InferenceStreamHandle handle = transport.postStreaming(
                InferenceCapability.MONOLOGUE, REQUEST_ID, TestPayload.of("hello"), Duration.ofSeconds(5), received::add);
        handle.completion().get(5, TimeUnit.SECONDS);

        // Assert
        assertTrue(received.isEmpty(), "non-2xx body must be discarded, not delivered as lines");
    }

    @Test
    void postStreaming_acceptedResponseEchoingTheSentProtocol_deliversItsLines() throws Exception {
        // Arrange
        startServer(exchange -> respondFixed(exchange, 200, "{\"a\":1}\n", Integer.toString(InferenceProtocol.VERSION)));
        HttpInferenceTransport transport = newTransport(config(baseUrl(), ""));
        List<String> received = Collections.synchronizedList(new ArrayList<>());

        // Act
        transport.postStreaming(InferenceCapability.MONOLOGUE, REQUEST_ID, TestPayload.of("hello"),
                Duration.ofSeconds(5), received::add).completion().get(5, TimeUnit.SECONDS);

        // Assert
        assertEquals(List.of("{\"a\":1}"), received);
    }

    @Test
    void postStreaming_acceptedResponseWithoutProtocolHeader_isAMissWithNoLines() throws Exception {
        // Arrange — a service that does not speak the protocol must not have its lines trusted
        startServer(exchange -> respondFixed(exchange, 200, "{\"a\":1}\n", null));
        HttpInferenceTransport transport = newTransport(config(baseUrl(), ""));
        List<String> received = Collections.synchronizedList(new ArrayList<>());

        // Act
        transport.postStreaming(InferenceCapability.MONOLOGUE, REQUEST_ID, TestPayload.of("hello"),
                Duration.ofSeconds(5), received::add).completion().get(5, TimeUnit.SECONDS);

        // Assert
        assertTrue(received.isEmpty(), "a response without the protocol header must be discarded");
    }

    @Test
    void postStreaming_acceptedResponseNamingAnotherProtocol_isAMissWithNoLines() throws Exception {
        // Arrange
        String otherVersion = Integer.toString(InferenceProtocol.VERSION + 1);
        startServer(exchange -> respondFixed(exchange, 200, "{\"a\":1}\n", otherVersion));
        HttpInferenceTransport transport = newTransport(config(baseUrl(), ""));
        List<String> received = Collections.synchronizedList(new ArrayList<>());

        // Act
        transport.postStreaming(InferenceCapability.MONOLOGUE, REQUEST_ID, TestPayload.of("hello"),
                Duration.ofSeconds(5), received::add).completion().get(5, TimeUnit.SECONDS);

        // Assert
        assertTrue(received.isEmpty(), "a response naming another protocol version must be discarded");
    }

    @Test
    void postStreaming_acceptedResponseWithNonNumericProtocolHeader_isAMissWithNoLines() throws Exception {
        // Arrange
        startServer(exchange -> respondFixed(exchange, 200, "{\"a\":1}\n", "four"));
        HttpInferenceTransport transport = newTransport(config(baseUrl(), ""));
        List<String> received = Collections.synchronizedList(new ArrayList<>());

        // Act
        transport.postStreaming(InferenceCapability.MONOLOGUE, REQUEST_ID, TestPayload.of("hello"),
                Duration.ofSeconds(5), received::add).completion().get(5, TimeUnit.SECONDS);

        // Assert
        assertTrue(received.isEmpty(), "an unreadable protocol header must be discarded");
    }

    @Test
    void postStreaming_protocolMismatchOnAStillStreamingResponse_disconnectsInsteadOfReadingOn() throws Exception {
        // Arrange — the server keeps writing after the headers for as long as the test grants it chunks; only a client
        // disconnect makes a write fail
        CountDownLatch serverWriteFailed = new CountDownLatch(1);
        Semaphore chunkPermits = new Semaphore(0);
        startServer(exchange -> {
            try {
                exchange.getResponseHeaders().set("X-Settlements-Inference-Protocol",
                        Integer.toString(InferenceProtocol.VERSION + 1));
                exchange.sendResponseHeaders(200, 0);
                OutputStream body = exchange.getResponseBody();
                byte[] filler = ("x".repeat(8192) + "\n").getBytes(StandardCharsets.UTF_8);
                for (int i = 0; i < MAX_STREAMED_CHUNKS; i++) {
                    body.write(filler);
                    body.flush();
                    chunkPermits.acquire();
                }
            } catch (IOException e) {
                serverWriteFailed.countDown();
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            } finally {
                exchange.close();
            }
        });
        HttpInferenceTransport transport = newTransport(config(baseUrl(), ""));
        List<String> received = Collections.synchronizedList(new ArrayList<>());

        // Act
        InferenceStreamHandle handle = transport.postStreaming(
                InferenceCapability.MONOLOGUE, REQUEST_ID, TestPayload.of("hello"), Duration.ofSeconds(30), received::add);

        // Assert — the miss ends the stream, and the chunks the server then writes meet a dropped connection
        handle.completion().get(5, TimeUnit.SECONDS);
        chunkPermits.release(MAX_STREAMED_CHUNKS);
        assertTrue(received.isEmpty());
        assertTrue(serverWriteFailed.await(5, TimeUnit.SECONDS),
                "a discarded response must disconnect so SIS stops its in-flight work");
    }

    @Test
    void postStreaming_protocolMismatch_logsTheRequestAndBothVersionsWithoutTheApiKey() throws Exception {
        // Arrange
        String apiKey = "sentinel-api-key";
        String otherVersion = Integer.toString(InferenceProtocol.VERSION + 1);
        startServer(exchange -> {
            exchange.getResponseHeaders().set("X-Settlements-Inference-Build", "build-under-test");
            respondFixed(exchange, 200, "{\"a\":1}\n", otherVersion);
        });
        HttpInferenceTransport transport = newTransport(config(baseUrl(), apiKey));

        try (CapturedLog4jEvents captured = CapturedLog4jEvents.forLogger(HttpInferenceTransport.class.getCanonicalName())) {
            // Act
            transport.postStreaming(InferenceCapability.MONOLOGUE, REQUEST_ID, TestPayload.of("hello"),
                    Duration.ofSeconds(5), line -> {
                    }).completion().get(5, TimeUnit.SECONDS);

            // Assert — an operator can tell which request, which versions, and which SIS build
            String message = captured.single().getMessage().getFormattedMessage();
            assertTrue(message.contains(REQUEST_ID.toString()));
            assertTrue(message.contains(otherVersion));
            assertTrue(message.contains(Integer.toString(InferenceProtocol.VERSION)));
            assertTrue(message.contains("build-under-test"));
            assertFalse(message.contains(apiKey));
        }
    }

    @Test
    void postStreaming_refusal_logsTheProtocolAndBuildSisAdvertised() throws Exception {
        // Arrange
        String highestSupported = Integer.toString(InferenceProtocol.VERSION + 1);
        startServer(exchange -> {
            exchange.getResponseHeaders().set("X-Settlements-Inference-Build", "build-under-test");
            respondFixed(exchange, 400, "{\"reasonCode\":\"PROTOCOL_VERSION_UNSUPPORTED\"}\n", highestSupported);
        });
        HttpInferenceTransport transport = newTransport(config(baseUrl(), ""));

        try (CapturedLog4jEvents captured = CapturedLog4jEvents.forLogger(HttpInferenceTransport.class.getCanonicalName())) {
            // Act
            transport.postStreaming(InferenceCapability.MONOLOGUE, REQUEST_ID, TestPayload.of("hello"),
                    Duration.ofSeconds(5), line -> {
                    }).completion().get(5, TimeUnit.SECONDS);

            // Assert
            String message = captured.single().getMessage().getFormattedMessage();
            assertTrue(message.contains(highestSupported));
            assertTrue(message.contains("build-under-test"));
        }
    }

    @Test
    void postStreaming_missingEndpoint_returnsCompletedNoOp() {
        // Arrange — no endpoint configured
        HttpInferenceTransport transport = newTransport(config("", ""));
        List<String> received = Collections.synchronizedList(new ArrayList<>());

        // Act
        InferenceStreamHandle handle = transport.postStreaming(
                InferenceCapability.MONOLOGUE, REQUEST_ID, TestPayload.of("hello"), Duration.ofSeconds(1), received::add);

        // Assert — already-complete handle, no lines, cancel is safe
        assertTrue(handle.completion().isDone());
        assertTrue(received.isEmpty());
        handle.cancel();
    }

    @Test
    void postStreaming_endpointTheHttpClientRefuses_returnsACompletedHandleInsteadOfThrowing() {
        // Arrange — the HTTP client sends only http and https
        HttpInferenceTransport transport = newTransport(config("ftp://127.0.0.1:1", ""));
        List<String> received = Collections.synchronizedList(new ArrayList<>());

        // Act
        InferenceStreamHandle handle = transport.postStreaming(
                InferenceCapability.MONOLOGUE, REQUEST_ID, TestPayload.of("hello"), Duration.ofSeconds(1), received::add);

        // Assert
        assertTrue(handle.completion().isDone());
        assertTrue(received.isEmpty());
    }

    @Test
    void postStreaming_apiKeyTheHttpClientRefuses_completesAndKeepsTheKeyOutOfLogs() {
        // Arrange — a newline is not a legal header character
        String keyPrefix = "sentinel-key-prefix";
        String keySuffix = "sentinel-key-suffix";
        HttpInferenceTransport transport = newTransport(config("http://127.0.0.1:1", keyPrefix + "\n" + keySuffix));
        List<String> received = Collections.synchronizedList(new ArrayList<>());

        try (CapturedLog4jEvents captured = CapturedLog4jEvents.forLogger(HttpInferenceTransport.class.getCanonicalName())) {
            // Act
            InferenceStreamHandle handle = transport.postStreaming(
                    InferenceCapability.MONOLOGUE, REQUEST_ID, TestPayload.of("hello"), Duration.ofSeconds(1), received::add);

            // Assert
            assertTrue(handle.completion().isDone());
            assertTrue(received.isEmpty());
            LogEvent diagnostic = captured.single();
            String message = diagnostic.getMessage().getFormattedMessage();
            assertFalse(message.contains(keyPrefix));
            assertFalse(message.contains(keySuffix));
            assertNull(diagnostic.getThrown());
        }
    }

    @Test
    void postStreaming_streamThatStallsAfterHeaders_isAbortedAtTheDeadline() throws Exception {
        // Arrange - only the test can fire the deadline or release the stalled response body
        CountDownLatch serverMayFinish = startStalledResponse();
        ScheduledExecutorService deadlineTimer = manualDeadlineTimer();
        HttpInferenceTransport transport = newTransport(config(baseUrl(), ""), deadlineTimer);
        Duration deadline = Duration.ofMillis(750);
        CountDownLatch clientGotFirstLine = new CountDownLatch(1);
        List<String> received = Collections.synchronizedList(new ArrayList<>());

        try {
            InferenceStreamHandle handle = transport.postStreaming(
                    InferenceCapability.MONOLOGUE, REQUEST_ID, TestPayload.of("hello"), deadline, line -> {
                        received.add(line);
                        clientGotFirstLine.countDown();
                    });
            assertTrue(clientGotFirstLine.await(5, TimeUnit.SECONDS), "first line should arrive before the deadline");
            assertFalse(handle.completion().isDone(), "stream must still be open before the deadline");
            ArgumentCaptor<Runnable> abort = ArgumentCaptor.forClass(Runnable.class);
            verify(deadlineTimer).schedule(abort.capture(), eq(deadline.toMillis()), eq(TimeUnit.MILLISECONDS));

            // Act
            abort.getValue().run();

            // Assert - the stream ends while the server is still holding its response open
            handle.completion().get(5, TimeUnit.SECONDS);
            assertEquals(List.of("line-1"), received);
        } finally {
            serverMayFinish.countDown();
        }
    }

    @Test
    void close_abortsAnOutstandingStreamWithoutWaitingForItsDeadline() throws Exception {
        // Arrange - neither the server nor the deadline can finish the stream
        CountDownLatch serverMayFinish = startStalledResponse();
        HttpInferenceTransport transport = newTransport(config(baseUrl(), ""), manualDeadlineTimer());
        CountDownLatch clientGotFirstLine = new CountDownLatch(1);

        try {
            InferenceStreamHandle handle = transport.postStreaming(
                    InferenceCapability.MONOLOGUE, REQUEST_ID, TestPayload.of("hello"), Duration.ofSeconds(30),
                    line -> clientGotFirstLine.countDown());
            assertTrue(clientGotFirstLine.await(5, TimeUnit.SECONDS), "first line should arrive before closing");
            assertFalse(handle.completion().isDone(), "stream must still be open before closing");

            // Act
            CompletableFuture.runAsync(transport::close).get(5, TimeUnit.SECONDS);

            // Assert
            handle.completion().get(5, TimeUnit.SECONDS);
        } finally {
            serverMayFinish.countDown();
        }
    }

    @Test
    void postStreaming_cancelWhileStreaming_stopsDeliveryAndCompletes() throws Exception {
        // Arrange — server sends one line then holds the stream open until released
        CountDownLatch clientGotFirstLine = new CountDownLatch(1);
        CountDownLatch serverMayFinish = new CountDownLatch(1);
        startServer(exchange -> {
            try {
                echoProtocol(exchange);
                exchange.sendResponseHeaders(200, 0); // 0 => chunked, arbitrary length
                OutputStream body = exchange.getResponseBody();
                body.write("line-1\n".getBytes(StandardCharsets.UTF_8));
                body.flush();
                // Hold the response open so the stream can only end via the client's cancel.
                serverMayFinish.await(5, TimeUnit.SECONDS);
            } catch (IOException | InterruptedException e) {
                Thread.currentThread().interrupt();
            } finally {
                exchange.close();
            }
        });
        HttpInferenceTransport transport = newTransport(config(baseUrl(), ""));
        List<String> received = Collections.synchronizedList(new ArrayList<>());

        // Act — consume the first line, then cancel mid-stream
        InferenceStreamHandle handle = transport.postStreaming(
                InferenceCapability.MONOLOGUE, REQUEST_ID, TestPayload.of("hello"), Duration.ofSeconds(30),
                line -> {
                    received.add(line);
                    clientGotFirstLine.countDown();
                });
        assertTrue(clientGotFirstLine.await(5, TimeUnit.SECONDS), "first line should arrive before cancel");
        assertFalse(handle.completion().isDone(), "stream must still be open before cancel");
        handle.cancel();

        // Assert — completion resolves (never exceptionally) and no further lines were delivered
        handle.completion().get(5, TimeUnit.SECONDS);
        assertEquals(List.of("line-1"), received);
        serverMayFinish.countDown(); // release the server handler thread
    }

    @Test
    void postStreaming_cancelAbortsConnection_serverObservesDisconnect() throws Exception {
        // Arrange — the server streams chunks for as long as the test grants them; once the client cancels, a write must
        // fail, proving the HTTP connection was aborted so SIS stops its in-flight work.
        CountDownLatch clientGotFirstLine = new CountDownLatch(1);
        CountDownLatch serverWriteFailed = new CountDownLatch(1);
        Semaphore chunkPermits = new Semaphore(0);
        startServer(exchange -> {
            try {
                echoProtocol(exchange);
                exchange.sendResponseHeaders(200, 0); // chunked
                OutputStream body = exchange.getResponseBody();
                body.write("line-1\n".getBytes(StandardCharsets.UTF_8));
                body.flush();
                byte[] filler = ("x".repeat(8192) + "\n").getBytes(StandardCharsets.UTF_8);
                for (int i = 0; i < MAX_STREAMED_CHUNKS; i++) {
                    body.write(filler);
                    body.flush();
                    chunkPermits.acquire();
                }
            } catch (IOException e) {
                serverWriteFailed.countDown(); // client aborted the exchange
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            } finally {
                exchange.close();
            }
        });
        HttpInferenceTransport transport = newTransport(config(baseUrl(), ""));

        InferenceStreamHandle handle = transport.postStreaming(
                InferenceCapability.MONOLOGUE, REQUEST_ID, TestPayload.of("hello"), Duration.ofSeconds(30),
                line -> clientGotFirstLine.countDown());
        assertTrue(clientGotFirstLine.await(5, TimeUnit.SECONDS), "first line should arrive before cancel");

        // Act
        handle.cancel();
        chunkPermits.release(MAX_STREAMED_CHUNKS);

        // Assert — the server's ongoing writes fail once the connection is aborted
        assertTrue(serverWriteFailed.await(6, TimeUnit.SECONDS),
                "cancel must abort the HTTP connection so the backend sees the disconnect");
    }

    private HttpInferenceTransport newTransport(InferenceConfig config) {
        HttpInferenceTransport transport = new HttpInferenceTransport(config);
        this.transports.add(transport);
        return transport;
    }

    private HttpInferenceTransport newTransport(InferenceConfig config, ScheduledExecutorService deadlineTimer) {
        HttpInferenceTransport transport = new HttpInferenceTransport(config, deadlineTimer);
        this.transports.add(transport);
        return transport;
    }

    private static ScheduledExecutorService manualDeadlineTimer() {
        ScheduledExecutorService timer = mock(ScheduledExecutorService.class);
        doReturn(mock(ScheduledFuture.class)).when(timer).schedule(any(Runnable.class), anyLong(), any(TimeUnit.class));
        return timer;
    }

    private static InferenceConfig config(String endpointBaseUrl, String apiKey) {
        return new InferenceConfig(true, endpointBaseUrl, apiKey, LOCALE);
    }

    private CapturedRequest startServer(int statusCode, String responseBody) throws IOException {
        CapturedRequest capturedRequest = new CapturedRequest();
        startServer(exchange -> handle(exchange, statusCode, responseBody, capturedRequest));
        return capturedRequest;
    }

    private void startServer(HttpHandler handler) throws IOException {
        this.server = HttpServer.create(new InetSocketAddress(0), 0);
        this.server.createContext(InferenceCapability.MONOLOGUE.getPath(), handler);
        this.serverExecutor = Executors.newSingleThreadExecutor();
        this.server.setExecutor(this.serverExecutor);
        this.server.start();
    }

    private CountDownLatch startStalledResponse() throws IOException {
        CountDownLatch serverMayFinish = new CountDownLatch(1);
        startServer(exchange -> {
            try {
                echoProtocol(exchange);
                exchange.sendResponseHeaders(200, 0);
                OutputStream body = exchange.getResponseBody();
                body.write("line-1\n".getBytes(StandardCharsets.UTF_8));
                body.flush();
                serverMayFinish.await();
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            } finally {
                exchange.close();
            }
        });
        return serverMayFinish;
    }

    private String baseUrl() {
        return "http://localhost:" + this.server.getAddress().getPort();
    }

    private static void handle(HttpExchange exchange,
                               int statusCode,
                               String responseBody,
                               CapturedRequest capturedRequest) throws IOException {
        capturedRequest.capture(exchange);
        respondFixed(exchange, statusCode, responseBody);
    }

    private static void echoProtocol(HttpExchange exchange) {
        exchange.getResponseHeaders().set("X-Settlements-Inference-Protocol", Integer.toString(InferenceProtocol.VERSION));
    }

    private static void respondFixed(HttpExchange exchange, int statusCode, String responseBody) throws IOException {
        respondFixed(exchange, statusCode, responseBody, Integer.toString(InferenceProtocol.VERSION));
    }

    /**
     * Answers with the given protocol header value; a null value sends no header.
     */
    private static void respondFixed(HttpExchange exchange,
                                     int statusCode,
                                     String responseBody,
                                     @Nullable String protocolHeaderValue) throws IOException {
        if (protocolHeaderValue != null) {
            exchange.getResponseHeaders().set("X-Settlements-Inference-Protocol", protocolHeaderValue);
        }
        byte[] responseBytes = responseBody.getBytes(StandardCharsets.UTF_8);
        exchange.sendResponseHeaders(statusCode, responseBytes.length);
        exchange.getResponseBody().write(responseBytes);
        exchange.close();
    }

    private record TestPayload(String message) {

        static TestPayload of(String message) {
            return new TestPayload(message);
        }

    }

    private static final class CapturedRequest {

        private String path;
        private Headers headers;
        private String body;

        void capture(HttpExchange exchange) throws IOException {
            this.path = exchange.getRequestURI().getPath();
            this.headers = exchange.getRequestHeaders();
            this.body = new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8);
        }

        boolean awaitRequest() {
            long deadlineNanos = System.nanoTime() + TimeUnit.SECONDS.toNanos(1);
            while (System.nanoTime() < deadlineNanos) {
                if (this.body != null) {
                    return true;
                }
                Thread.onSpinWait();
            }

            return false;
        }

        String path() {
            return this.path;
        }

        String header(String name) {
            return this.headers.getFirst(name);
        }

        List<String> headers(String name) {
            return this.headers.getOrDefault(name, List.of());
        }

        String body() {
            return this.body;
        }

    }

}
