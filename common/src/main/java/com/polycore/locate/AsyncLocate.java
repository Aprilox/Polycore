package com.polycore.locate;

import com.polycore.Polycore;
import com.polycore.config.PolyConfig;
import com.polycore.optim.Optimization;
import com.polycore.util.Conflicts;
import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicLong;
import java.util.function.BiConsumer;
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
    /** One thread: searches queue up instead of competing with the server thread for the cores. */
    private static final ExecutorService EXECUTOR = Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "Polycore Locate");
        t.setDaemon(true);
        return t;
    });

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
            SEARCHES.incrementAndGet();
            Duration took = Duration.ofNanos(System.nanoTime() - t0);
            server.execute(() -> done.accept(result, took));
        });
    }
}
