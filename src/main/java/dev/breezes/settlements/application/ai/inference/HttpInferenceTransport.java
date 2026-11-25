package dev.breezes.settlements.application.ai.inference;

import com.google.gson.Gson;
import jakarta.inject.Inject;
import lombok.CustomLog;

import javax.annotation.Nonnull;
import javax.annotation.Nullable;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CancellationException;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import java.util.concurrent.CompletionStage;
import java.util.concurrent.Flow;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.ScheduledThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import java.util.function.Consumer;
import java.util.function.Function;

/**
 * Java HTTP transport for inference capability requests
 */
@CustomLog(topic = "inference")
public final class HttpInferenceTransport implements InferenceTransport {

    private static final String CONTENT_TYPE_JSON = "application/json";
    private static final String PROTOCOL_HEADER = "X-Settlements-Inference-Protocol";
    private static final String BUILD_HEADER = "X-Settlements-Inference-Build";
    private static final Gson GSON = new Gson();

    private final InferenceConfig config;
    private final HttpClient httpClient;
    private final ScheduledExecutorService deadlineTimer;

    @Inject
    public HttpInferenceTransport(@Nonnull InferenceConfig config) {
        this(config, createDeadlineTimer());
    }

    HttpInferenceTransport(InferenceConfig config, ScheduledExecutorService deadlineTimer) {
        this.config = config;
        this.deadlineTimer = deadlineTimer;
        this.httpClient = HttpClient.newBuilder()
                .version(HttpClient.Version.HTTP_1_1)
                .connectTimeout(Duration.ofSeconds(10))
                .build();
    }

    /**
     * Ends the exchange without reading the body; the body stage is complete from the start.
     */
    private static final class CancellingBodySubscriber implements HttpResponse.BodySubscriber<Void> {

        @Override
        public CompletionStage<Void> getBody() {
            return CompletableFuture.completedFuture(null);
        }

        @Override
        public void onSubscribe(Flow.Subscription subscription) {
            // SIS stops its in-flight work when the client disconnects, so unread lines must not keep it working
            subscription.cancel();
        }

        @Override
        public void onNext(List<ByteBuffer> item) {
            // Never reached: the subscription is canceled before any demand
        }

        @Override
        public void onError(Throwable throwable) {
            // The body is discarded, so a late error changes nothing
        }

        @Override
        public void onComplete() {
            // The body stage is already complete
        }

    }

    private static String describeHeader(@Nullable String headerValue) {
        return headerValue == null ? "absent" : headerValue;
    }

    private static ScheduledExecutorService createDeadlineTimer() {
        ScheduledThreadPoolExecutor timer = new ScheduledThreadPoolExecutor(1, runnable -> {
            Thread thread = new Thread(runnable, "settlements-sis-deadline");
            thread.setDaemon(true);
            return thread;
        });
        // A finished stream's abort task must not stay queued until its deadline
        timer.setRemoveOnCancelPolicy(true);
        return timer;
    }

    @Override
    public InferenceStreamHandle postStreaming(@Nonnull InferenceCapability capability,
                                               @Nonnull UUID requestId,
                                               @Nonnull Object payload,
                                               @Nonnull Duration deadline,
                                               @Nonnull Consumer<String> onLine) {
        if (!this.config.hasEndpoint()) {
            return InferenceStreamHandle.noOp();
        }

        // Branch inside the BodyHandler so a response that is not an accepted one is discarded (no lines delivered),
        // while an accepted 2xx response is forwarded line-by-line as it arrives. A discarded response completes the
        // exchange normally, so every capability treats it as a miss through its one existing path.
        HttpResponse.BodyHandler<Void> bodyHandler = responseInfo -> {
            String advertisedProtocol = responseInfo.headers().firstValue(PROTOCOL_HEADER).orElse(null);
            String advertisedBuild = responseInfo.headers().firstValue(BUILD_HEADER).orElse(null);
            if (responseInfo.statusCode() < 200 || responseInfo.statusCode() >= 300) {
                log.error("SIS returned HTTP {} for {} (request: {}, SIS protocol: {}, SIS build: {})",
                        responseInfo.statusCode(), capability, requestId,
                        describeHeader(advertisedProtocol), describeHeader(advertisedBuild));
                return HttpResponse.BodySubscribers.replacing(null);
            }

            // Lines framed for another protocol version cannot be trusted to mean what this mod's decoders expect
            if (!Integer.toString(InferenceProtocol.VERSION).equals(advertisedProtocol)) {
                log.error("SIS accepted the {} request under protocol {} but answered with protocol {}, so the response "
                                + "is discarded (request: {}, SIS build: {}). Update the mod or SIS so their protocol "
                                + "versions match",
                        capability, InferenceProtocol.VERSION, describeHeader(advertisedProtocol), requestId,
                        describeHeader(advertisedBuild));
                return new CancellingBodySubscriber();
            }
            return buildLineBodySubscriber(onLine);
        };

        // Holding the source future directly is the only way cancel() can reach the actual
        // HTTP exchange — cancelling a derived thenApply/thenCompose stage does NOT propagate
        // upstream and leaves the connection open, wasting backend GPU.
        HttpRequest request;
        try {
            request = this.buildRequest(capability, requestId, payload, deadline);
        } catch (RuntimeException exception) {
            // An endpoint or API key the HTTP client refuses ends this stream rather than the caller's tick. The
            // exception is not logged: its message can quote the rejected header, which holds the API key.
            log.error("Failed to build the SIS request for {} (request: {}, cause: {}). Check endpoint_base_url and "
                    + "api_key in inference.toml", capability, requestId, exception.getClass().getName());
            return InferenceStreamHandle.noOp();
        }

        CompletableFuture<HttpResponse<Void>> sourceFuture = this.httpClient.sendAsync(request, bodyHandler);
        ScheduledFuture<?> deadlineAbort = this.deadlineTimer.schedule(() -> {
            if (!sourceFuture.isDone()) {
                log.warn("SIS request for {} ran past its deadline (request: {})", capability, requestId);
                sourceFuture.cancel(true);
            }
        }, deadline.toMillis(), TimeUnit.MILLISECONDS);
        sourceFuture.whenComplete((response, throwable) -> deadlineAbort.cancel(false));

        // Absorb all errors so the completion future never fails exceptionally — callers can
        // safely attach thenRun cleanup without wrapping in exceptionally.
        CompletableFuture<Void> completion = sourceFuture.handle((response, throwable) -> {
            Throwable failure = throwable instanceof CompletionException && throwable.getCause() != null
                    ? throwable.getCause()
                    : throwable;
            // cancel() aborts the exchange on purpose, which is not a failure
            if (failure != null && !(failure instanceof CancellationException)) {
                log.error("SIS request for {} ended with an error (request: {})", capability, requestId, failure);
            }
            return null;
        });

        return new InferenceStreamHandle() {
            @Override
            public void cancel() {
                // Cancel the source future so the underlying HTTP connection is aborted.
                // The backend sees the disconnect and can free its KV-cache slots.
                sourceFuture.cancel(true);
            }

            @Override
            public CompletableFuture<Void> completion() {
                return completion;
            }
        };
    }

    // No request timeout: the HTTP client's timeout ends at the response headers, so a stalled body would never end
    private HttpRequest buildRequest(InferenceCapability capability, UUID requestId, Object payload, Duration deadline) {
        HttpRequest.Builder requestBuilder = HttpRequest.newBuilder()
                .uri(URI.create(this.config.normalizedBaseUrl() + capability.getPath()))
                .header("Content-Type", CONTENT_TYPE_JSON)
                .header(PROTOCOL_HEADER, Integer.toString(InferenceProtocol.VERSION))
                .POST(HttpRequest.BodyPublishers.ofString(this.renderEnvelope(capability, requestId, payload, deadline)));

        if (this.config.hasApiKey()) {
            requestBuilder.header("Authorization", "Bearer " + this.config.apiKey());
        }
        return requestBuilder.build();
    }

    /**
     * Builds a body subscriber that forwards each complete line to {@code onLine}.
     * Blank lines are silently skipped; per-line errors are absorbed (the stream continues).
     */
    private static HttpResponse.BodySubscriber<Void> buildLineBodySubscriber(Consumer<String> onLine) {
        Flow.Subscriber<String> lineSubscriber = new Flow.Subscriber<>() {
            @Override
            public void onSubscribe(Flow.Subscription subscription) {
                // Unbounded demand — we process lines as fast as they arrive from the backend.
                subscription.request(Long.MAX_VALUE);
            }

            @Override
            public void onNext(String line) {
                if (!line.isBlank()) {
                    onLine.accept(line);
                }
            }

            @Override
            public void onError(Throwable throwable) {
                // Errors surface at the sourceFuture level; nothing to do per-line.
            }

            @Override
            public void onComplete() {
                // Completion is signaled via the sourceFuture, not here.
            }
        };

        // The explicit type witness forces T=Void so the return type is BodySubscriber<Void>.
        // The finisher returns null (the only valid Void value) after the subscriber finishes.
        Function<Flow.Subscriber<String>, Void> finisher = ignored -> null;
        return HttpResponse.BodySubscribers.fromLineSubscriber(lineSubscriber, finisher, StandardCharsets.UTF_8, "\n");
    }

    /**
     * Builds the compact wire JSON for the given capability, payload, and deadline without sending it.
     * Centralizes envelope construction so {@link #postStreaming} and dev-tool dump commands share one code path.
     */
    @Override
    public String renderEnvelope(@Nonnull InferenceCapability capability,
                                 @Nonnull UUID requestId,
                                 @Nonnull Object payload,
                                 @Nonnull Duration deadline) {
        InferenceRequestEnvelope envelope = InferenceRequestEnvelope.builder()
                .protocolVersion(InferenceProtocol.VERSION)
                .requestId(requestId)
                .locale(this.config.locale())
                .capability(capability)
                .deadlineMillis(deadline.toMillis())
                .payload(payload)
                .build();
        return GSON.toJson(envelope);
    }

    @Override
    public void close() {
        try {
            // An unfinished response body could otherwise block graceful shutdown.
            this.httpClient.shutdownNow();
            this.httpClient.close();
        } finally {
            this.deadlineTimer.shutdownNow();
        }
    }

}
