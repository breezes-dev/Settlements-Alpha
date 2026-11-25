package dev.breezes.settlements.di.modules.server;

import dagger.Module;
import dagger.Provides;
import dagger.multibindings.IntoSet;
import dev.breezes.settlements.di.ServerScope;
import dev.breezes.settlements.di.SettlementFoundingExecutor;
import dev.breezes.settlements.di.WorldScanExecutor;
import lombok.CustomLog;

import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.ThreadFactory;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Dagger module that binds each server-scoped worker pool under a distinct qualifier and contributes the same
 * instance to the {@code Set<ExecutorService>} for server shutdown.
 */
@Module
@CustomLog
public final class ConcurrencyModule {

    @Provides
    @ServerScope
    @WorldScanExecutor
    static ExecutorService worldScanExecutor() {
        // Throughput knob is the main-thread snapshot budget, not pool size
        return fixedDaemonPool("settlements-world-scan", 3);
    }

    @Provides
    @ServerScope
    @SettlementFoundingExecutor
    static ExecutorService settlementFoundingExecutor() {
        // A founding's terrain survey takes seconds and foundings are rare, so one thread runs them in turn: a burst of
        // them queues here instead of holding the other pools' threads or competing with world-gen for cores
        return fixedDaemonPool("settlements-founding", 1);
    }

    @Provides
    @IntoSet
    static ExecutorService worldScanManagedExecutor(@WorldScanExecutor ExecutorService executor) {
        return executor;
    }

    @Provides
    @IntoSet
    static ExecutorService settlementFoundingManagedExecutor(@SettlementFoundingExecutor ExecutorService executor) {
        return executor;
    }

    /**
     * Creates a fixed-size pool of daemon threads and logs failures that escape a worker thread.
     *
     * @param threadNamePrefix prefix used in each worker thread name
     * @param threads          maximum number of tasks the pool can run concurrently
     * @throws IllegalArgumentException if threads is zero or negative
     */
    private static ExecutorService fixedDaemonPool(String threadNamePrefix, int threads) {
        AtomicInteger threadId = new AtomicInteger(1);
        ThreadFactory threadFactory = runnable -> {
            // Use pool-specific names to identify workers in thread dumps
            Thread thread = new Thread(runnable, threadNamePrefix + "-" + threadId.getAndIncrement());
            // Daemon workers allow the JVM to exit if executor shutdown is skipped
            thread.setDaemon(true);
            thread.setUncaughtExceptionHandler((failedThread, throwable) -> log.error("Uncaught error on thread {}", failedThread.getName(), throwable));
            return thread;
        };

        return Executors.newFixedThreadPool(threads, threadFactory);
    }

}
