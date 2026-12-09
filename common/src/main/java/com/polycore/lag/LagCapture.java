package com.polycore.lag;

import com.polycore.Polycore;
import com.polycore.config.PolyConfig;
import com.polycore.guard.TpsGuard;
import com.polycore.pregen.Reports;
import com.polycore.util.Conflicts;
import com.polycore.util.Notifier;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import javax.annotation.Nullable;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.TickingBlockEntity;

/**
 * Detailed analysis on demand: times every entity and ticking block entity for a few seconds, then reports the
 * costliest types, mods, sources (with coordinates) and chunks. Server thread only.
 */
public final class LagCapture {
    /** One measured thing: an entity or a ticking block entity. */
    private static final class Source {
        final String type;
        final boolean entity;
        final ResourceKey<Level> dim;
        @Nullable final Entity ref; // entities: read the live position at the end
        @Nullable final BlockPos pos; // block entities
        long nanos;

        Source(String type, boolean entity, ResourceKey<Level> dim, @Nullable Entity ref, @Nullable BlockPos pos) {
            this.type = type;
            this.entity = entity;
            this.dim = dim;
            this.ref = ref;
            this.pos = pos;
        }

        BlockPos where() {
            return ref != null ? ref.blockPosition() : pos;
        }
    }

    private static final DateTimeFormatter FILE_TIME = DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss");
    private static final DateTimeFormatter SHOW_TIME = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm");

    private static volatile boolean running = false;
    private static Thread owner = null;
    private static final Map<Object, Source> SOURCES = new IdentityHashMap<>();
    private static final long[] sections = new long[LagMonitor.N];
    private static long startNanos, durationNanos, totalNanos, worstNanos;
    private static int ticks, seconds;
    private static boolean auto;
    @Nullable
    private static CommandSourceStack requester;

    @Nullable
    private static CompoundTag last = null;
    private static final List<Source> lastTop = new ArrayList<>();

    /** Where each operator was before teleporting to a source (kept across several teleports). */
    private record Back(ResourceKey<Level> dim, double x, double y, double z, float yRot, float xRot) {}

    private static final Map<UUID, Back> BACK = new HashMap<>();

    private LagCapture() {}

    /** Read by the mixins on every entity and block entity tick: keep it a single volatile read. */
    public static boolean running() {
        return running;
    }

    @Nullable
    public static CompoundTag last() {
        return last;
    }

    /** Starts an analysis. Returns false if one is already running. */
    public static boolean start(int secs, @Nullable CommandSourceStack source, boolean automatic) {
        if (running) {
            if (source != null) Notifier.send(source, Notifier.Level.WARN, "Lag analysis", "An analysis is already running.");
            return false;
        }
        SOURCES.clear();
        Arrays.fill(sections, 0);
        totalNanos = worstNanos = 0;
        ticks = 0;
        seconds = PolyConfig.clamp(secs, 1, 300);
        durationNanos = seconds * 1_000_000_000L;
        startNanos = System.nanoTime();
        auto = automatic;
        requester = source;
        owner = Thread.currentThread();
        running = true;
        if (source != null) {
            Notifier.send(source, Notifier.Level.INFO, "Lag analysis started",
                    "Measuring every entity and block entity for " + seconds + " s.");
        } else {
            Polycore.LOGGER.info("[Polycore] Lag analysis started ({} s){}", seconds, automatic ? ", the server is lagging" : "");
        }
        return true;
    }

    public static void entity(Entity e, long nanos) {
        if (Thread.currentThread() != owner) return;
        Source s = SOURCES.get(e);
        if (s == null) {
            s = new Source(EntityType.getKey(e.getType()).toString(), true, e.level().dimension(), e, null);
            SOURCES.put(e, s);
        }
        s.nanos += nanos;
    }

    public static void blockEntity(Level level, TickingBlockEntity be, long nanos) {
        // Also skips client levels in singleplayer, which tick on the client thread.
        if (Thread.currentThread() != owner) return;
        Source s = SOURCES.get(be);
        if (s == null) {
            // Other mods' tickers may have no position: skip them (their time stays in the Block entities section).
            BlockPos pos = be.getPos();
            if (pos == null) return;
            s = new Source(typeOf(be), false, level.dimension(), null, pos);
            SOURCES.put(be, s);
        }
        s.nanos += nanos;
    }

    private static String typeOf(TickingBlockEntity be) {
        try {
            String t = be.getType();
            return t == null ? "unknown" : t;
        } catch (Throwable t) { // vanilla builds the name from the registry; an unregistered type throws
            return "unknown";
        }
    }

    static void onTick(long[] tick, long total, MinecraftServer server) {
        if (!running) return;
        ticks++;
        for (int i = 0; i < tick.length; i++) sections[i] += tick[i];
        totalNanos += total;
        worstNanos = Math.max(worstNanos, total);
        if (System.nanoTime() - startNanos >= durationNanos) finish(server);
    }

    // ------------------------------------------------------------------ results

    private static void finish(MinecraftServer server) {
        running = false;
        double elapsed = (System.nanoTime() - startNanos) / 1e9;
        double perTick = Math.max(1, ticks) * 1e6; // nanos -> ms per tick
        List<Source> all = new ArrayList<>(SOURCES.values());
        SOURCES.clear();
        all.sort(Comparator.comparingLong((Source s) -> s.nanos).reversed());

        Map<String, long[]> types = new HashMap<>(); // "E|type" -> nanos, count
        Map<String, long[]> mods = new HashMap<>(); // namespace -> nanos
        Map<String, long[]> chunks = new HashMap<>(); // "dim|cx|cz" -> nanos, entities, block entities
        for (Source s : all) {
            long[] t = types.computeIfAbsent((s.entity ? "E|" : "B|") + s.type, k -> new long[2]);
            t[0] += s.nanos;
            t[1]++;
            mods.computeIfAbsent(namespace(s.type), k -> new long[1])[0] += s.nanos;
            BlockPos p = s.where();
            long[] c = chunks.computeIfAbsent(s.dim.identifier() + "|" + (p.getX() >> 4) + "|" + (p.getZ() >> 4), k -> new long[3]);
            c[0] += s.nanos;
            c[s.entity ? 1 : 2]++;
        }

        CompoundTag sum = new CompoundTag();
        String date = LocalDateTime.now().format(SHOW_TIME);
        double mspt = totalNanos / perTick;
        double tps = Math.min(server.tickRateManager().tickrate(), ticks / Math.max(0.001, elapsed));
        sum.putString("date", date);
        sum.putInt("seconds", seconds);
        sum.putInt("ticks", ticks);
        sum.putDouble("mspt", mspt);
        sum.putDouble("tps", tps);
        sum.putDouble("worst", worstNanos / 1e6);
        sum.putBoolean("auto", auto);

        Integer[] order = new Integer[LagMonitor.N];
        for (int i = 0; i < order.length; i++) order[i] = i;
        Arrays.sort(order, (a, b) -> Long.compare(sections[b], sections[a]));
        ListTag secList = new ListTag();
        for (int i : order) {
            CompoundTag e = new CompoundTag();
            e.putString("name", LagMonitor.SECTIONS[i].label);
            e.putDouble("ms", sections[i] / perTick);
            secList.add(e);
        }
        sum.put("sections", secList);

        lastTop.clear();
        ListTag top = new ListTag();
        for (Source s : all) {
            if (top.size() >= 10) break;
            lastTop.add(s);
            BlockPos p = s.where();
            CompoundTag e = new CompoundTag();
            e.putString("type", s.type);
            e.putBoolean("entity", s.entity);
            e.putString("dim", s.dim.identifier().toString());
            e.putInt("x", p.getX());
            e.putInt("y", p.getY());
            e.putInt("z", p.getZ());
            e.putDouble("ms", s.nanos / perTick);
            top.add(e);
        }
        sum.put("top", top);

        ListTag typeList = new ListTag();
        for (Map.Entry<String, long[]> en : sorted(types, 10)) {
            CompoundTag e = new CompoundTag();
            e.putString("type", en.getKey().substring(2));
            e.putBoolean("entity", en.getKey().startsWith("E|"));
            e.putLong("count", en.getValue()[1]);
            e.putDouble("ms", en.getValue()[0] / perTick);
            typeList.add(e);
        }
        sum.put("types", typeList);

        ListTag modList = new ListTag();
        for (Map.Entry<String, long[]> en : sorted(mods, 8)) {
            CompoundTag e = new CompoundTag();
            e.putString("mod", en.getKey());
            e.putDouble("ms", en.getValue()[0] / perTick);
            modList.add(e);
        }
        sum.put("mods", modList);

        ListTag chunkList = new ListTag();
        for (Map.Entry<String, long[]> en : sorted(chunks, 5)) {
            String[] k = en.getKey().split("\\|");
            CompoundTag e = new CompoundTag();
            e.putString("dim", k[0]);
            e.putInt("x", Integer.parseInt(k[1]));
            e.putInt("z", Integer.parseInt(k[2]));
            e.putLong("entities", en.getValue()[1]);
            e.putLong("blocks", en.getValue()[2]);
            e.putDouble("ms", en.getValue()[0] / perTick);
            chunkList.add(e);
        }
        sum.put("chunks", chunkList);

        long measured = 0;
        for (Source s : all) measured += s.nanos;
        String[] tip = suggestion(types, mods, measured, perTick, PolyConfig.get().guardExclusions, Conflicts.reasons());
        if (tip != null) {
            CompoundTag t = new CompoundTag();
            t.putString("command", tip[0]);
            t.putString("why", tip[1]);
            sum.put("suggest", t);
            Polycore.LOGGER.info("[Polycore] Lag analysis suggestion (not applied): {} {}", tip[1], tip[0]);
        }

        String result = resultLine(sum);
        sum.putString("result", result);
        Path file = Reports.write("lag-" + LocalDateTime.now().format(FILE_TIME) + ".txt", reportLines(sum, all.size()));
        if (file != null) sum.putString("file", file.getFileName().toString());
        last = sum;

        if (requester != null) Notifier.send(requester, Notifier.Level.SUCCESS, "Lag analysis ready", result);
        if (requester != null && tip != null) Notifier.send(requester, Notifier.Level.INFO, "Suggested exception (not applied)", tip[1] + " " + tip[0]);
        if (auto) LagMonitor.alertReady(server, result);
        requester = null;
    }

    /** Below this a source is not worth an exception, even if it is the only one measured. */
    private static final double SUGGEST_MIN_MS = 2.0;

    /**
     * The exception an operator may add when one mod or one entity type takes most (half or more) of the measured
     * time: {command, why}, or null. Only shown, never applied: the operator decides.
     */
    @Nullable
    public static String[] suggestion(Map<String, long[]> types, Map<String, long[]> mods, long measured, double perTick,
            List<String> guardExclusions, Map<Conflicts.Feature, String> conflicts) {
        long floor = Math.max((measured + 1) / 2, (long) (SUGGEST_MIN_MS * perTick));
        List<Map.Entry<String, long[]>> topMod = sorted(mods, 1);
        String mod = topMod.isEmpty() || topMod.get(0).getValue()[0] < floor ? null : topMod.get(0).getKey();
        if ("minecraft".equals(mod)) mod = null;
        if (mod != null) {
            int pct = (int) Math.round(100.0 * topMod.get(0).getValue()[0] / measured);
            for (Map.Entry<Conflicts.Feature, String> c : conflicts.entrySet()) {
                if (!c.getValue().toLowerCase(Locale.ROOT).startsWith(mod + " also changes")) continue;
                return new String[] {"/polycore exception conflicts add " + mod, String.format(Locale.ROOT,
                        "%s takes %d%% of the measured time and turns %s off. Only if you know %s is compatible:", mod, pct, c.getKey().label, mod)};
            }
        }
        // The Guard only slows mobs and merges items: only entity time counts here, by type, else by mod.
        Map<String, long[]> entities = new HashMap<>(), entityMods = new HashMap<>();
        types.forEach((k, v) -> {
            if (!k.startsWith("E|")) return;
            entities.put(k.substring(2), v);
            entityMods.computeIfAbsent(namespace(k.substring(2)), x -> new long[1])[0] += v[0];
        });
        entityMods.remove("minecraft");
        Map.Entry<String, long[]> top = null;
        for (Map<String, long[]> m : List.of(entities, entityMods)) {
            List<Map.Entry<String, long[]>> best = sorted(m, 1);
            if (!best.isEmpty() && best.get(0).getValue()[0] >= floor) {
                top = best.get(0);
                break;
            }
        }
        if (top == null) return null;
        String id = top.getKey();
        if (id.indexOf(':') < 0 ? guardExclusions.contains(id) : TpsGuard.matches(Identifier.tryParse(id), guardExclusions)) return null;
        long nanos = top.getValue()[0];
        return new String[] {"/polycore exception guard add " + id, String.format(Locale.ROOT,
                "%s takes %d%% of the measured time. If the TPS Guard must never slow or merge it (a machine or farm that breaks when slowed):",
                id, Math.round(100.0 * nanos / measured))};
    }

    private static List<Map.Entry<String, long[]>> sorted(Map<String, long[]> map, int max) {
        return map.entrySet().stream()
                .sorted((a, b) -> Long.compare(b.getValue()[0], a.getValue()[0]))
                .limit(max)
                .toList();
    }

    private static String namespace(String type) {
        int i = type.indexOf(':');
        return i < 0 ? "minecraft" : type.substring(0, i);
    }

    private static String shortDim(String dim) {
        return dim.startsWith("minecraft:") ? dim.substring(10) : dim;
    }

    private static String where(CompoundTag e) {
        return shortDim(e.getStringOr("dim", "")) + " " + e.getIntOr("x", 0) + " " + e.getIntOr("y", 0) + " " + e.getIntOr("z", 0);
    }

    private static String resultLine(CompoundTag sum) {
        CompoundTag main = sum.getListOrEmpty("sections").getCompoundOrEmpty(0);
        String s = String.format(Locale.ROOT, "%.1f ms per tick (%.1f TPS). Main cause: %s (%.1f ms)",
                sum.getDoubleOr("mspt", 0), sum.getDoubleOr("tps", 0), main.getStringOr("name", ""), main.getDoubleOr("ms", 0));
        ListTag top = sum.getListOrEmpty("top");
        if (!top.isEmpty()) {
            CompoundTag t = top.getCompoundOrEmpty(0);
            s += String.format(Locale.ROOT, ". Top source: %s at %s (%.2f ms)", t.getStringOr("type", ""), where(t), t.getDoubleOr("ms", 0));
        }
        return s;
    }

    private static List<String> reportLines(CompoundTag sum, int sources) {
        List<String> l = new ArrayList<>();
        l.add("Polycore lag analysis - " + sum.getStringOr("date", "") + (sum.getBooleanOr("auto", false) ? " (automatic, the server was lagging)" : ""));
        l.add(String.format(Locale.ROOT, "%d s, %d ticks, %d entities and block entities measured. Worst tick %.1f ms.",
                sum.getIntOr("seconds", 0), sum.getIntOr("ticks", 0), sources, sum.getDoubleOr("worst", 0)));
        l.add("RESULT: " + sum.getStringOr("result", ""));
        CompoundTag tip = sum.getCompoundOrEmpty("suggest");
        if (!tip.isEmpty()) l.add("SUGGESTION (not applied): " + tip.getStringOr("why", "") + " " + tip.getStringOr("command", ""));
        l.add("");
        l.add("=== Where the tick time goes (average ms per tick; 50 ms = 20 TPS)");
        for (CompoundTag e : tags(sum, "sections")) l.add(String.format(Locale.ROOT, "  %-30s %8.2f ms", e.getStringOr("name", ""), e.getDoubleOr("ms", 0)));
        l.add("");
        l.add("=== Costliest sources");
        int i = 1;
        for (CompoundTag e : tags(sum, "top")) {
            l.add(String.format(Locale.ROOT, "  %2d. %7.3f ms  %-13s %s", i++, e.getDoubleOr("ms", 0), e.getBooleanOr("entity", false) ? "entity" : "block entity", e.getStringOr("type", "")));
            l.add("    at " + where(e));
        }
        l.add("");
        l.add("=== By type");
        for (CompoundTag e : tags(sum, "types")) {
            l.add(String.format(Locale.ROOT, "  %7.3f ms  %5d x %s (%s)", e.getDoubleOr("ms", 0), e.getLongOr("count", 0L), e.getStringOr("type", ""),
                    e.getBooleanOr("entity", false) ? "entity" : "block entity"));
        }
        l.add("");
        l.add("=== By mod");
        for (CompoundTag e : tags(sum, "mods")) l.add(String.format(Locale.ROOT, "  %7.3f ms  %s", e.getDoubleOr("ms", 0), e.getStringOr("mod", "")));
        l.add("");
        l.add("=== Busiest chunks");
        for (CompoundTag e : tags(sum, "chunks")) {
            l.add(String.format(Locale.ROOT, "  %7.3f ms  %s chunk %d, %d (blocks %d, %d): %d entities, %d block entities", e.getDoubleOr("ms", 0),
                    shortDim(e.getStringOr("dim", "")), e.getIntOr("x", 0), e.getIntOr("z", 0), e.getIntOr("x", 0) * 16 + 8, e.getIntOr("z", 0) * 16 + 8,
                    e.getLongOr("entities", 0L), e.getLongOr("blocks", 0L)));
        }
        l.add("");
        l.add("Times are averages per tick over the analysis. Entities include their passengers.");
        return l;
    }

    private static List<CompoundTag> tags(CompoundTag parent, String key) {
        ListTag list = parent.getListOrEmpty(key);
        List<CompoundTag> out = new ArrayList<>();
        for (int i = 0; i < list.size(); i++) out.add(list.getCompoundOrEmpty(i));
        return out;
    }

    // ------------------------------------------------------------------ menu, teleport, console

    static CompoundTag toTag() {
        CompoundTag t = new CompoundTag();
        t.putBoolean("running", running);
        t.putInt("seconds", running ? seconds : PolyConfig.get().lagCaptureSeconds);
        if (running) t.putInt("remaining", (int) Math.ceil(Math.max(0, durationNanos - (System.nanoTime() - startNanos)) / 1e9));
        t.putBoolean("auto", PolyConfig.get().lagAutoCapture);
        if (last != null) t.put("last", last);
        return t;
    }

    /** Teleports an operator to a source of the last analysis (index in its top list). */
    public static void teleport(ServerPlayer p, int index) {
        if (index < 0 || index >= lastTop.size()) {
            Notifier.send(p, Notifier.Level.ERROR, "Lag analysis", "This source is not in the last analysis anymore.");
            return;
        }
        Source s = lastTop.get(index);
        boolean alive = s.ref != null && !s.ref.isRemoved();
        ServerLevel level = p.level().getServer().getLevel(alive ? s.ref.level().dimension() : s.dim);
        if (level == null) {
            Notifier.send(p, Notifier.Level.ERROR, "Lag analysis", "Dimension " + s.dim.identifier() + " is not loaded.");
            return;
        }
        BlockPos pos = s.where();
        BACK.putIfAbsent(p.getUUID(), new Back(p.level().dimension(), p.getX(), p.getY(), p.getZ(), p.getYRot(), p.getXRot()));
        // Block entities: stand on top of the block. Entities: at their current position.
        p.teleportTo(level, pos.getX() + 0.5, s.entity ? pos.getY() : pos.getY() + 1, pos.getZ() + 0.5, Set.of(), p.getYRot(), p.getXRot(), true);
        Notifier.send(p, Notifier.Level.INFO, "Teleported", s.type + " at " + pos.getX() + " " + pos.getY() + " " + pos.getZ());
    }

    /** Takes an operator back to where they were before their first teleport (go = false just forgets it). */
    public static void back(ServerPlayer p, boolean go) {
        Back b = BACK.remove(p.getUUID());
        if (!go || b == null) return;
        ServerLevel level = p.level().getServer().getLevel(b.dim());
        if (level == null) {
            Notifier.send(p, Notifier.Level.ERROR, "Lag analysis", "Dimension " + b.dim().identifier() + " is not loaded.");
            return;
        }
        p.teleportTo(level, b.x(), b.y(), b.z(), Set.of(), b.yRot(), b.xRot(), true);
        Notifier.send(p, Notifier.Level.INFO, "Back", "You are back where you were.");
    }

    static void putBack(CompoundTag t, ServerPlayer viewer) {
        Back b = BACK.get(viewer.getUUID());
        if (b == null) return;
        CompoundTag e = new CompoundTag();
        e.putString("dim", b.dim().identifier().toString());
        e.putInt("x", (int) Math.floor(b.x()));
        e.putInt("y", (int) Math.floor(b.y()));
        e.putInt("z", (int) Math.floor(b.z()));
        t.put("back", e);
    }

    static List<String> textSummary() {
        List<String> l = new ArrayList<>();
        if (running) l.add("  Analysis running...");
        if (last == null) {
            l.add("  No detailed analysis yet: /polycore lag analyze [seconds]");
            return l;
        }
        l.add("  Last analysis (" + last.getStringOr("date", "") + "): " + last.getStringOr("result", ""));
        int i = 1;
        for (CompoundTag e : tags(last, "top")) {
            if (i > 5) break;
            l.add(String.format(Locale.ROOT, "   %d. %.3f ms  %s at %s", i++, e.getDoubleOr("ms", 0), e.getStringOr("type", ""), where(e)));
        }
        CompoundTag tip = last.getCompoundOrEmpty("suggest");
        if (!tip.isEmpty()) l.add("  Suggestion (not applied): " + tip.getStringOr("why", "") + " " + tip.getStringOr("command", ""));
        if (last.contains("file")) l.add("  Full report: polycore-reports/" + last.getStringOr("file", ""));
        return l;
    }

    public static void reset() {
        running = false;
        SOURCES.clear();
        lastTop.clear();
        last = null;
        requester = null;
        BACK.clear();
    }
}
