package com.polycore.config;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.polycore.Polycore;
import com.polycore.platform.Services;
import java.io.IOException;
import java.io.Reader;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;

/**
 * Server-side configuration, stored in config/polycore.json.
 *
 * <p>Loader-independent on purpose (plain JSON through Gson, which ships with Minecraft), so the same code
 * works on NeoForge, Fabric and Forge. Edited live from the menu or /polycore set; /polycore reload re-reads
 * the file after a manual edit.</p>
 */
public final class PolyConfig {
    /** All values with their defaults. Field names are the JSON keys. */
    public static final class Data {
        public boolean worldgenPoolEnabled = true;
        /** 0 = automatic (cores - 2). Always capped to the machine's logical cores. */
        public int worldgenPoolThreads = 0;
        public int worldgenPoolPriority = 5;

        public boolean parallelStagesEnabled = true;
        /** Below this many logical cores the pool and parallel stages stay off: no gain measured on 1 core (PERF-0.6.md). 1 = always on. */
        public int parallelMinCores = 2;
        public boolean fastAquiferEnabled = true;
        /** /locate searches run on a background thread (locate/AsyncLocate). */
        public boolean asyncLocateEnabled = true;
        /** Hash each new chunk after its carvers stage so /polycore hash can compare terrain across worlds. */
        public boolean parityRecordTerrain = true;
        public boolean profilerEnabled = true;

        /** 0 = automatic (cores x 8, between 32 and 512). */
        public int pregenConcurrency = 0;
        public boolean pregenKeepTps = true;
        public int pregenTargetMspt = 40;
        public int pregenSaveEvery = 2000;
        public int pregenTimeoutSeconds = 120;

        public int benchDefaultRadius = 10;
        public int benchBaselineConcurrency = 32;

        public boolean allowNonOpView = true;

        /** A tick longer than this is a lag spike; a 5 s average above it triggers alerts and auto analysis. */
        public int lagThresholdMs = 50;
        public boolean lagAutoCapture = true;
        public int lagCaptureSeconds = 30;
        /** UUIDs of the operators who asked for lag alerts. */
        public java.util.List<String> lagAlertPlayers = new java.util.ArrayList<>();

        /** TPS Guard: acts only while ticks stay above guardThresholdMs. */
        public boolean guardEnabled = true;
        public int guardThresholdMs = 45;
        public boolean guardItemMerge = true;
        public boolean guardMobAi = true;
        public int guardMobAiDistance = 64;
        public boolean guardSpawnLimit = true;
        public int guardSpawnPercent = 50;
        public boolean guardSimDistance = false;
        public int guardSimDistanceMin = 6;
        /** Entity, item or mod IDs ("create", "minecraft:villager") the TPS Guard never slows or merges. */
        public java.util.List<String> guardExclusions = new java.util.ArrayList<>();

        /** Mods (as named in the console's conflict lines) whose mixins never turn an optimization off. */
        public java.util.List<String> conflictIgnoredMods = new java.util.ArrayList<>();
        /** Conflicts.Feature names (e.g. FAST_AQUIFER) kept off whatever the conflict check finds. */
        public java.util.List<String> conflictForcedOff = new java.util.ArrayList<>();
    }

    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static volatile Data data = new Data();

    private PolyConfig() {}

    public static Data get() {
        return data;
    }

    public static Path file() {
        return Services.PLATFORM.configDir().resolve("polycore.json");
    }

    /**
     * Loads the file (creating it with defaults if missing). Never throws. An unreadable file is never overwritten: it
     * is copied to polycore.json.broken and the settings in memory stay (the defaults at startup). Returns that error,
     * or null once loaded.
     */
    @javax.annotation.Nullable
    public static synchronized String load() {
        Path f = file();
        Data loaded = null;
        if (Files.exists(f)) {
            try (Reader r = Files.newBufferedReader(f, StandardCharsets.UTF_8)) {
                loaded = GSON.fromJson(r, Data.class);
            } catch (Exception e) {
                String why = f.getFileName() + " cannot be read (" + e.getMessage() + "): nothing changed, "
                        + "the settings in use are kept (the defaults at startup), file left as is";
                try {
                    Files.copy(f, f.resolveSibling("polycore.json.broken"), StandardCopyOption.REPLACE_EXISTING);
                    why += " (copy in polycore.json.broken)";
                } catch (IOException ignored) {
                    // the original stays untouched anyway
                }
                Polycore.LOGGER.error("[Polycore] {}", why, e);
                return why;
            }
        }
        data = loaded != null ? loaded : new Data();
        sanitize(data);
        save();
        return null;
    }

    /** Writes the file atomically. */
    public static synchronized void save() {
        Path f = file();
        try {
            Files.createDirectories(f.getParent());
            Path tmp = f.resolveSibling("polycore.json.tmp");
            try (Writer w = Files.newBufferedWriter(tmp, StandardCharsets.UTF_8)) {
                GSON.toJson(data, w);
            }
            Files.move(tmp, f, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
        } catch (IOException e) {
            try {
                Files.writeString(f, GSON.toJson(data), StandardCharsets.UTF_8);
            } catch (IOException e2) {
                Polycore.LOGGER.error("[Polycore] Could not save {}", f, e2);
            }
        }
    }

    private static void sanitize(Data d) {
        int cores = cores();
        d.worldgenPoolThreads = clamp(d.worldgenPoolThreads, 0, cores);
        d.worldgenPoolPriority = clamp(d.worldgenPoolPriority, 1, 10);
        d.pregenConcurrency = clamp(d.pregenConcurrency, 0, 4096);
        d.pregenTargetMspt = clamp(d.pregenTargetMspt, 10, 50);
        d.pregenSaveEvery = clamp(d.pregenSaveEvery, 0, 1_000_000);
        d.pregenTimeoutSeconds = clamp(d.pregenTimeoutSeconds, 10, 3600);
        d.benchDefaultRadius = clamp(d.benchDefaultRadius, 2, 64);
        d.parallelMinCores = clamp(d.parallelMinCores, 1, 64);
        d.benchBaselineConcurrency = clamp(d.benchBaselineConcurrency, 1, 4096);
        d.lagThresholdMs = clamp(d.lagThresholdMs, 20, 1000);
        d.lagCaptureSeconds = clamp(d.lagCaptureSeconds, 5, 300);
        if (d.lagAlertPlayers == null) d.lagAlertPlayers = new java.util.ArrayList<>();
        d.guardThresholdMs = clamp(d.guardThresholdMs, 20, 200);
        d.guardMobAiDistance = clamp(d.guardMobAiDistance, 32, 256);
        d.guardSpawnPercent = clamp(d.guardSpawnPercent, 10, 90);
        d.guardSimDistanceMin = clamp(d.guardSimDistanceMin, 2, 32);
        d.conflictIgnoredMods = cleanList(d.conflictIgnoredMods, false);
        d.conflictForcedOff = cleanList(d.conflictForcedOff, true);
        d.guardExclusions = cleanList(d.guardExclusions, false);
    }

    /** Trimmed, lower case (upper for feature names), no blank entry, no duplicate; null becomes an empty list. */
    public static java.util.List<String> cleanList(@javax.annotation.Nullable java.util.List<String> in, boolean upper) {
        java.util.LinkedHashSet<String> out = new java.util.LinkedHashSet<>();
        if (in != null) for (String v : in) {
            if (v == null || v.isBlank()) continue;
            String t = v.strip();
            out.add(upper ? t.toUpperCase(java.util.Locale.ROOT) : t.toLowerCase(java.util.Locale.ROOT));
        }
        return new java.util.ArrayList<>(out);
    }

    public static int clamp(int v, int min, int max) {
        return Math.max(min, Math.min(max, v));
    }

    public static int cores() {
        return Runtime.getRuntime().availableProcessors();
    }

    public static int autoPoolThreads() {
        return Math.max(1, cores() - 2);
    }

    /** Pool size actually used: never more threads than this machine has logical cores. */
    public static int poolThreads() {
        int v = data.worldgenPoolThreads;
        return v <= 0 ? autoPoolThreads() : clamp(v, 1, cores());
    }

    /** Why parallel generation is off on this machine (too few cores), or null. */
    public static String fewCoresReason() {
        int c = cores();
        if (c >= data.parallelMinCores) return null;
        return c == 1 ? "single core: parallel generation off, no gain" : c + " cores: parallel generation off (below parallelMinCores = " + data.parallelMinCores + ")";
    }

    public static int autoPregenConcurrency() {
        return clamp(cores() * 8, 32, 512);
    }

    public static int pregenConcurrency() {
        int v = data.pregenConcurrency;
        return v > 0 ? v : autoPregenConcurrency();
    }
}
