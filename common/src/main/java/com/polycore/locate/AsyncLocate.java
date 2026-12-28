package com.polycore.locate;

import com.polycore.Polycore;
import com.polycore.config.PolyConfig;
import com.polycore.optim.Optimization;
import com.polycore.util.Conflicts;
import java.time.Duration;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CancellationException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicLong;
import java.util.function.BiConsumer;
import java.util.function.BooleanSupplier;
import java.util.function.Supplier;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.MapItem;

/**
 * Runs structure and biome searches on one background thread instead of the server thread. The search itself is
 * vanilla's: the chunks it needs are still loaded by the server thread (ServerChunkCache hands off-thread requests to
 * it), so the result and the world are the same, but the server keeps ticking while the search goes on.
 */
public final class AsyncLocate {
    /**
     * One thread per server: searches queue up instead of competing with the server thread for the cores. Server thread
     * only; null until a server's first search.
     */
    private static ExecutorService executor;
    /** On a search thread: whether the server of the running search is stopping. */
    private static final ThreadLocal<BooleanSupplier> ABANDONED = new ThreadLocal<>();

    /** What a search not handed back yet leaves to undo if the server stops. Server thread only. */
    private static final List<Runnable> UNDO = new ArrayList<>();

    private AsyncLocate() {}

    /** Searches finished on the background thread (game tests check the search left the server thread). */
    private static final AtomicLong SEARCHES = new AtomicLong();
    private static final Conflicts.Feature[] PATHS = {Conflicts.Feature.LOCATE_COMMAND, Conflicts.Feature.TREASURE_MAP,
            Conflicts.Feature.TRADE_MAP, Conflicts.Feature.ENDER_EYE, Conflicts.Feature.DOLPHIN_TREASURE};
    /**
     * Tags (target decoration, map color) of treasure maps filled in the background, by map id: a copy of the map taken
     * before its search ended (bought, taken from the chest) gets its decoration when carried. Server thread only.
     */
    private static final Map<Integer, CompoundTag> FILLED = new LinkedHashMap<>(16, 0.75f, false) {
        @Override
        protected boolean removeEldestEntry(Map.Entry<Integer, CompoundTag> eldest) {
            return size() > 256; // shortcut: copies of older maps are not patched; a copy older than 256 maps is unlikely
        }
    };

    /** Whether this path searches in the background (setting on, a spare core, no other mod changing that path). */
    public static boolean active(Conflicts.Feature path) {
        return Optimization.ASYNC_LOCATE.isActive() && !Conflicts.blocked(path);
    }

    /** Why the whole feature is off: every path is changed by another mod. Null when one path is left. */
    public static String allPathsBlocked() {
        for (Conflicts.Feature f : PATHS) if (!Conflicts.blocked(f)) return null;
        return Conflicts.reason(Conflicts.Feature.LOCATE_COMMAND);
    }

    public static long backgroundSearches() {
        return SEARCHES.get();
    }

    /** Remembers the target decoration of a map filled in the background, for its copies. */
    public static void filled(ItemStack map) {
        Integer id = MapItem.getMapId(map);
        if (id != null && map.getTag() != null) FILLED.put(id, map.getTag().copy());
    }

    /** Whether the map shows a target decoration (its NBT "Decorations" list). */
    public static boolean hasTarget(ItemStack map) {
        return map.getTag() != null && !map.getTag().getList("Decorations", 10).isEmpty();
    }

    /** Gives a copy taken before its search ended the decoration its original got (MapItem.inventoryTick). */
    public static void patchCopy(ItemStack map) {
        if (FILLED.isEmpty() || hasTarget(map)) return;
        Integer id = MapItem.getMapId(map);
        CompoundTag filled = id == null ? null : FILLED.get(id);
        if (filled == null) return;
        map.addTagElement("Decorations", filled.getList("Decorations", 10).copy());
        CompoundTag display = filled.getCompound("display");
        if (display.contains("MapColor", 99)) map.getOrCreateTagElement("display").putInt("MapColor", display.getInt("MapColor"));
    }

    /**
     * The server is stopping, not saved yet: its searches are dropped and undone, the next server gets its own thread
     * and no map target is kept (map ids start over in each world). Never shutdownNow(): an interrupt can close the jar
     * a search is reading.
     * shortcut: a chunk request already waiting when the levels close is never answered, its thread then keeps the old
     * world in memory; ending it would take a hook in ServerChunkCache.getChunk.
     */
    public static void stop() {
        if (executor != null) executor.shutdown();
        executor = null;
        FILLED.clear();
        List<Runnable> undo = List.copyOf(UNDO);
        UNDO.clear();
        undo.forEach(Runnable::run);
    }

    /** Ends a search whose server is stopping, before it asks for a chunk nobody will load (StructureCheckMixin). */
    public static void endIfAbandoned() {
        BooleanSupplier abandoned = ABANDONED.get();
        if (abandoned != null && abandoned.getAsBoolean()) throw new CancellationException("server stopping");
    }

    /** Why there is no core to spare for it, or null. */
    public static String fewCoresReason() {
        return PolyConfig.cores() < 2 ? "single core: no spare core for background searches" : null;
    }

    /**
     * Runs the search in the background, then hands its result (null = nothing found) and its duration to done on the
     * server thread. If the search throws there, it is logged and run again the vanilla way on the server thread.
     * Once the server is stopping, nothing is searched nor handed back.
     */
    public static <R> void run(MinecraftServer server, Supplier<R> search, BiConsumer<R, Duration> done) {
        run(server, search, done, () -> {});
    }

    /** Same, with what to do on the server thread instead of done if the server stops first. */
    public static <R> void run(MinecraftServer server, Supplier<R> search, BiConsumer<R, Duration> done, Runnable onStop) {
        Optimization.ASYNC_LOCATE.markHookSeen();
        if (!server.isRunning()) return;
        if (executor == null) {
            executor = Executors.newSingleThreadExecutor(r -> {
                Thread t = new Thread(r, "Polycore Locate");
                t.setDaemon(true);
                return t;
            });
        }
        ExecutorService thread = executor;
        UNDO.add(onStop);
        thread.execute(() -> {
            if (abandoned(server, thread)) return;
            ABANDONED.set(() -> abandoned(server, thread));
            long t0 = System.nanoTime();
            R result;
            try {
                result = search.get();
            } catch (Throwable t) {
                if (abandoned(server, thread)) return; // cut short by the server stopping
                Polycore.LOGGER.warn("[Polycore] Background search failed, running it on the server thread instead", t);
                handBack(server, thread, onStop, () -> {
                    long t1 = System.nanoTime();
                    R r = search.get();
                    done.accept(r, Duration.ofNanos(System.nanoTime() - t1));
                });
                return;
            }
            SEARCHES.incrementAndGet();
            Duration took = Duration.ofNanos(System.nanoTime() - t0);
            handBack(server, thread, onStop, () -> done.accept(result, took));
        });
    }

    /** isStopped: a server that crashes is still "running" while it saves, and NeoForge then sends no stopping event. */
    private static boolean abandoned(MinecraftServer server, ExecutorService thread) {
        return thread.isShutdown() || !server.isRunning() || server.isStopped();
    }

    /** Checked inside the task: a stopped server runs execute() at once, on the calling thread. */
    private static void handBack(MinecraftServer server, ExecutorService thread, Runnable onStop, Runnable task) {
        server.execute(() -> {
            if (abandoned(server, thread)) return;
            UNDO.remove(onStop);
            task.run();
        });
    }
}
