package com.polycore.locate;

import com.polycore.Polycore;
import com.polycore.config.PolyConfig;
import com.polycore.optim.Optimization;
import java.time.Duration;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.function.BiConsumer;
import java.util.function.Supplier;
import net.minecraft.server.MinecraftServer;

/**
 * Runs structure and biome searches on one background thread instead of the server thread. The search itself is
 * vanilla's: the chunks it needs are still loaded by the server thread (ServerChunkCache hands off-thread requests to
 * it), so the result and the world are the same, but the server keeps ticking while the search goes on.
 */
public final class AsyncLocate {
    /** One thread: searches queue up instead of competing with the server thread for the cores. */
    private static final ExecutorService EXECUTOR = Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "Polycore Locate");
        t.setDaemon(true);
        return t;
    });

    private AsyncLocate() {}

    /** Whether searches go to the background (setting on, no other mod changing these paths, a spare core). */
    public static boolean active() {
        return Optimization.ASYNC_LOCATE.isActive();
    }

    /** Why there is no core to spare for it, or null. */
    public static String fewCoresReason() {
        return PolyConfig.cores() < 2 ? "single core: no spare core for background searches" : null;
    }

    /**
     * Runs the search in the background, then hands its result (null = nothing found) and its duration to done on the
     * server thread. If the search throws there, it is logged and run again the vanilla way on the server thread.
     */
    public static <R> void run(MinecraftServer server, Supplier<R> search, BiConsumer<R, Duration> done) {
        Optimization.ASYNC_LOCATE.markHookSeen();
        EXECUTOR.execute(() -> {
            long t0 = System.nanoTime();
            R result;
            try {
                result = search.get();
            } catch (Throwable t) {
                Polycore.LOGGER.warn("[Polycore] Background search failed, running it on the server thread instead", t);
                server.execute(() -> {
                    long t1 = System.nanoTime();
                    R r = search.get();
                    done.accept(r, Duration.ofNanos(System.nanoTime() - t1));
                });
                return;
            }
            Duration took = Duration.ofNanos(System.nanoTime() - t0);
            server.execute(() -> done.accept(result, took));
        });
    }
}
