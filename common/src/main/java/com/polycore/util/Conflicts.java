package com.polycore.util;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.polycore.Polycore;
import com.polycore.config.PolyConfig;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.UnaryOperator;
import javax.annotation.Nullable;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import org.objectweb.asm.tree.AnnotationNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.MethodNode;
import org.spongepowered.asm.mixin.extensibility.IMixinInfo;
import org.spongepowered.asm.mixin.refmap.IReferenceMapper;
import org.spongepowered.asm.mixin.transformer.ClassInfo;

/**
 * Finds other mods that change, through Mixin, the same Minecraft methods as a Polycore optimization. No mod is known
 * by name: Polycore reads the mixins every other mod applied to those classes and looks at the methods they target.
 * A touched feature stays off with the reason shown in the menu and the console; the check runs at every start, so
 * the feature comes back by itself once the other mod is gone.
 */
public final class Conflicts {
    /** Methods of one class (internal name) that another mod must not change. "*" = any method of the class. */
    private record Spot(String owner, String... methods) {}

    /** A spot under the names the running game uses, with the way back to Mojang names for the messages. */
    private record Live(Spot mojang, String owner, String[] methods, Map<String, String> toMojang) {}

    public enum Feature {
        WORLDGEN_POOL("Dedicated worldgen pool", false,
                new Spot("net/minecraft/world/level/levelgen/NoiseBasedChunkGenerator", "buildTerrain"),
                new Spot("net/minecraft/world/level/chunk/ChunkGenerator", "createNoiseBiomes", "createBiomes")),
        // Calls the original, but on other threads at the same time: another mod's code there may not expect it.
        PARALLEL_STAGES("Parallel surface & carvers", true,
                new Spot("net/minecraft/world/level/chunk/status/ChunkStep", "apply"),
                new Spot("net/minecraft/server/level/GenerationChunkHolder", "applyStep", "scheduleChunkGenerationTask"),
                new Spot("net/minecraft/server/level/ChunkMap", "applyStep"),
                new Spot("net/minecraft/server/level/ChunkGenerationTask", "*")),
        FAST_AQUIFER("Fast aquifers", true, // cancels the original computation
                new Spot("net/minecraft/world/level/levelgen/Aquifer$NoiseBasedAquifer", "computeSubstance")),
        // Cancels the command and runs the search on another thread: another mod's change there would be skipped or run off-thread.
        // One feature per path, each with the search spots they share: another mod keeps the paths it changes.
        LOCATE_COMMAND("Background structure search", true, search(
                new Spot("net/minecraft/server/commands/LocateCommand", "locateStructure", "locateBiome"),
                new Spot("net/minecraft/server/level/ServerLevel", "findClosestBiome3d"),
                new Spot("net/minecraft/world/level/biome/BiomeSource", "findClosestBiome3d"))),
        TREASURE_MAP("Background search: chest treasure maps", true, search(
                new Spot("net/minecraft/world/level/storage/loot/functions/ExplorationMapFunction", "run", "claimStructureAt"))),
        TRADE_MAP("Background search: cartographer maps", true, search(
                new Spot("net/minecraft/world/level/storage/loot/functions/ExplorationMapFunction", "run", "claimStructureAt"),
                new Spot("net/minecraft/world/item/trading/VillagerTrade", "getOffer"))),
        ENDER_EYE("Background search: eyes of ender", true, search(
                new Spot("net/minecraft/world/item/EnderEyeItem", "use"))),
        DOLPHIN_TREASURE("Background search: dolphins", true, search(
                new Spot("net/minecraft/world/entity/animal/dolphin/Dolphin$DolphinSwimToTreasureGoal", "start", "canContinueToUse", "tick"))),
        ITEM_MERGE("Item merging", false,
                new Spot("net/minecraft/world/entity/item/ItemEntity", "mergeWithNeighbours", "tryToMerge", "isMergable", "areMergable", "merge")),
        XP_MERGE("XP orb merging", false,
                new Spot("net/minecraft/world/entity/ExperienceOrb", "scanForMerges", "canMerge", "merge", "tryMergeToExisting")),
        MOB_AI("Far mob AI", true, // skips the AI ticks, so another mod's change there is skipped too
                new Spot("net/minecraft/world/entity/Mob", "serverAiStep"),
                new Spot("net/minecraft/world/entity/ai/Brain", "tick")),
        SPAWN_LIMIT("Mob spawn limit", false,
                new Spot("net/minecraft/world/entity/MobCategory", "getMaxInstancesPerChunk"),
                new Spot("net/minecraft/world/level/NaturalSpawner$SpawnState", "canSpawnForCategoryGlobal", "canSpawnForCategoryLocal"),
                new Spot("net/minecraft/world/level/LocalMobCapCalculator$MobCounts", "canSpawn")),
        // No hook: Polycore sets the distance itself, so another mod changing it would fight over the value.
        SIM_DISTANCE("Simulation distance", true,
                new Spot("net/minecraft/server/players/PlayerList", "setSimulationDistance"),
                new Spot("net/minecraft/server/level/ServerChunkCache", "setSimulationDistance"),
                new Spot("net/minecraft/server/level/DistanceManager", "updateSimulationDistance"));

        public final String label;
        /** True when Polycore's change does not always run the original code: any change by another mod blocks it. */
        final boolean replaces;
        private final Spot[] spots;

        Feature(String label, boolean replaces, Spot... spots) {
            this.label = label;
            this.replaces = replaces;
            this.spots = spots;
        }

        public boolean replaces() {
            return replaces;
        }

        /** A background search path: its own spots plus the structure search they all run. */
        private static Spot[] search(Spot... own) {
            Spot[] all = Arrays.copyOf(own, own.length + 2);
            all[own.length] = new Spot("net/minecraft/world/level/chunk/ChunkGenerator", "findNearestMapStructure", "getNearestGeneratedStructure");
            all[own.length + 1] = new Spot("net/minecraft/server/level/ServerLevel", "findNearestMapStructure");
            return all;
        }
    }

    /**
     * Injectors that run alongside Polycore's on the same method, each one played by a self-test mixin next to a
     * Polycore hook (mixin/selftest). Any other kind, a cancellable @Inject included, turns the feature off.
     */
    private static final Set<String> COMPOSES = Set.of("Inject", "WrapOperation", "ModifyExpressionValue", "ModifyReturnValue");

    /**
     * Whether another mod's change of the given kind (annotation simple name) turns the feature off: always when
     * Polycore replaces the code; otherwise every kind but the self-tested ones above.
     */
    public static boolean blocks(Feature f, String kind) {
        return f.replaces || !COMPOSES.contains(kind);
    }

    /** Same, with where the change injects: on the supplyAsync call the pool hands its executor to, it always blocks. */
    public static boolean blocks(Feature f, Hit hit) {
        // Another wrap of that call would see (or set) an executor Polycore then replaces.
        return blocks(f, hit.kind()) || f == Feature.WORLDGEN_POOL && hit.at().contains("CompletableFuture;supplyAsync");
    }

    private static final String OWN_CONFIG = "polycore.mixins.json";
    /**
     * Mixin keeps, for each target class, the mixins of every mod that target it, but only in a private field
     * (ClassInfo.getAppliedMixins() is filled on the mixin's own ClassInfo, not the target's). The self-test game test
     * fails if a Mixin update renames it.
     */
    @Nullable
    private static final java.lang.reflect.Field TARGETING_MIXINS = findTargetingField();
    private static volatile Map<Feature, String> reasons;
    /** FAST_AQUIFER's decision, set with each scan; null until the first one. Read directly for every air block. */
    private static volatile Boolean aquiferBlocked;

    @Nullable
    private static java.lang.reflect.Field findTargetingField() {
        try {
            java.lang.reflect.Field f = ClassInfo.class.getDeclaredField("mixins");
            f.setAccessible(true);
            return f;
        } catch (Throwable t) {
            Polycore.LOGGER.warn("[Polycore] Cannot read which mods change Minecraft's code (Mixin internals differ): "
                    + "conflicts with other mods will not be detected", t);
            return null;
        }
    }

    /** Mixins of every mod that target this class. */
    private static List<IMixinInfo> targeting(ClassInfo info) throws IllegalAccessException {
        List<IMixinInfo> out = new ArrayList<>();
        if (TARGETING_MIXINS == null) return out;
        if (TARGETING_MIXINS.get(info) instanceof java.util.Collection<?> set) {
            for (Object o : set) if (o instanceof IMixinInfo m) out.add(m);
        }
        return out;
    }

    private Conflicts() {}

    /** Why a feature is off because another mod changes the same code, or null. */
    @Nullable
    public static String reason(Feature f) {
        return reasons().get(f);
    }

    /** FAST_AQUIFER's decision for every air block: one volatile read once scanned, a full scan before. */
    public static boolean aquiferBlocked() {
        Boolean b = aquiferBlocked;
        return b != null ? b : blocked(Feature.FAST_AQUIFER);
    }

    /** One volatile read and an array lookup once scanned (the aquifers read {@link #aquiferBlocked()} instead). */
    public static boolean blocked(Feature f) {
        return reasons().containsKey(f);
    }

    public static Map<Feature, String> reasons() {
        Map<Feature, String> r = reasons;
        return r != null ? r : scan();
    }

    private static synchronized Map<Feature, String> scan() {
        if (reasons == null) publish(compute());
        return reasons;
    }

    /** Checks again with the current config (/polycore reload): ignored mods and forced-off features apply at once. */
    public static synchronized Map<Feature, String> rescan() {
        publish(compute());
        return reasons;
    }

    private static void publish(Map<Feature, String> r) {
        reasons = r;
        aquiferBlocked = r.containsKey(Feature.FAST_AQUIFER);
    }

    private static Map<Feature, String> compute() {
        Map<Feature, String> found = new EnumMap<>(Feature.class);
        PolyConfig.Data cfg = PolyConfig.get();
        Set<String> ignored = new HashSet<>(cfg.conflictIgnoredMods);
        JsonObject names = runtimeTable();
        Map<Feature, List<Live>> lives = new EnumMap<>(Feature.class);
        for (Feature f : Feature.values()) {
            for (Spot spot : f.spots) {
                Live l = live(spot, names);
                lives.computeIfAbsent(f, k -> new ArrayList<>()).add(l);
                String hit = otherModTouching(l, ignored, f); // also loads the class, so its Polycore mixins are applied
                if (hit != null && !found.containsKey(f)) found.put(f, hit);
            }
        }
        if (found.isEmpty()) {
            Polycore.LOGGER.info("[Polycore] No other mod changes the code Polycore optimizes: every optimization can run.");
        } else {
            found.forEach((f, why) -> Polycore.LOGGER.warn("[Polycore] {} is off: {}. It turns back on by itself once that "
                    + "mod is removed.{}", f.label, why, keepOnHint(f, why)));
        }
        // Polycore's own injections that found nothing on this Minecraft version (the method moved): the feature is off.
        Map<String, List<String>> missing = Hooks.missing();
        if (missing.isEmpty()) Polycore.LOGGER.info("[Polycore] Hooks applied: {}, none missing", Hooks.count());
        missing.forEach((owner, hooks) -> Polycore.LOGGER.warn("[Polycore] Hook not applied on this Minecraft version: {} in {}",
                String.join(", ", hooks), owner));
        for (Feature f : Feature.values()) {
            if (found.containsKey(f)) continue;
            for (Live l : lives.get(f)) {
                if (!missing.containsKey(l.owner())) continue;
                String mojang = l.mojang().owner();
                String why = "Polycore's change to " + mojang.substring(mojang.lastIndexOf('/') + 1).replace('$', '.')
                        + " did not apply on this Minecraft version (" + String.join(", ", missing.get(l.owner())) + ")";
                found.put(f, why);
                Polycore.LOGGER.warn("[Polycore] {} is off: {}.", f.label, why);
                break;
            }
        }
        for (String id : cfg.conflictForcedOff) {
            Feature f = Arrays.stream(Feature.values()).filter(x -> x.name().equals(id)).findFirst().orElse(null);
            if (f == null) Polycore.LOGGER.warn("[Polycore] conflictForcedOff: unknown optimization \"{}\" (known: {})", id,
                    Arrays.toString(Feature.values()));
            else {
                found.put(f, "off by config (conflictForcedOff)");
                Polycore.LOGGER.warn("[Polycore] {} is off by config (conflictForcedOff).", f.label);
            }
        }
        return Collections.unmodifiableMap(found);
    }

    /** " To keep it on anyway: /polycore exception conflicts add <mod> (...)" for a reason naming another mod. */
    public static String keepOnHint(Feature f, String why) {
        int i = why.indexOf(" also changes ");
        if (i <= 0) return "";
        return " To keep it on anyway: /polycore exception conflicts add " + why.substring(0, i).toLowerCase(java.util.Locale.ROOT)
                + " (only if you know it is compatible" + (f.replaces ? "; risky: Polycore replaces this code, so that mod's "
                + "change may not run" : "") + ").";
    }

    private static final String TABLE = "polycore-spots.json";

    /**
     * Mojang name -> names of the running game, written at build time by the loaders whose production game does not
     * use Mojang's names (Fabric: intermediary); null when the jar has none.
     */
    @Nullable
    private static JsonObject bundledTable() {
        try (InputStream in = Conflicts.class.getClassLoader().getResourceAsStream(TABLE)) {
            return in == null ? null : JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8)).getAsJsonObject();
        } catch (Exception e) {
            Polycore.LOGGER.warn("[Polycore] Cannot read {}: conflicts with other mods may not be detected", TABLE, e);
            return null;
        }
    }

    /** The bundled table when the game runs under its names (a production Fabric game), null under Mojang names. */
    @Nullable
    private static JsonObject runtimeTable() {
        // A resource lookup, not Class.forName: nothing is loaded. A development game has Mojang-named classes.
        if (Conflicts.class.getClassLoader().getResource("net/minecraft/server/level/ChunkMap.class") != null) return null;
        return bundledTable();
    }

    private static Live live(Spot s, @Nullable JsonObject table) {
        JsonObject c = table == null ? null : table.getAsJsonObject(s.owner());
        if (c == null) return new Live(s, s.owner(), s.methods(), Map.of());
        JsonObject ms = c.getAsJsonObject("methods");
        List<String> names = new ArrayList<>();
        Map<String, String> back = new HashMap<>();
        for (String m : s.methods()) {
            if (!ms.has(m)) { // "*"
                names.add(m);
                continue;
            }
            for (JsonElement e : ms.getAsJsonArray(m)) {
                names.add(e.getAsString());
                back.put(e.getAsString(), m);
            }
        }
        return new Live(s, c.get("name").getAsString(), names.toArray(String[]::new), back);
    }

    /** Self-test: "owner.method" in the names of the bundled table (whatever the game runs with), or null without one. */
    @Nullable
    public static String translated(String owner, String method) {
        JsonObject table = bundledTable();
        if (table == null) return null;
        Live l = live(new Spot(owner, method), table);
        return l.owner() + "." + String.join("|", l.methods());
    }

    /** Maps a target of another mod's mixin to the running game's names through that mod's refmap (unchanged without). */
    private static UnaryOperator<String> refmap(IMixinInfo mixin) {
        try {
            // MixinConfig (not public) has it; the IMixinConfig interface does not.
            java.lang.reflect.Method get = mixin.getConfig().getClass().getMethod("getReferenceMapper");
            get.setAccessible(true);
            if (get.invoke(mixin.getConfig()) instanceof IReferenceMapper r && !r.isDefault()) {
                return t -> {
                    String out = r.remap(mixin.getClassRef(), t);
                    return out != null ? out : t;
                };
            }
        } catch (Throwable ignored) {
            // no readable refmap: the targets are compared as written
        }
        return UnaryOperator.identity();
    }

    /** "modid also changes Class.method" for the first other, not ignored, mod changing one of the spot's methods, or null. */
    @Nullable
    private static String otherModTouching(Live spot, Set<String> ignored, Feature feature) {
        try {
            // Loading the class (without running it) applies every mod's mixins and fills Mixin's metadata.
            Class.forName(spot.owner().replace('/', '.'), false, Conflicts.class.getClassLoader());
            ClassInfo info = ClassInfo.forName(spot.owner());
            if (info == null) return null;
            for (IMixinInfo mixin : targeting(info)) {
                String config = mixin.getConfig() != null ? mixin.getConfig().getName() : "unknown";
                if (OWN_CONFIG.equals(config)) continue;
                for (Hit hit : touched(mixin.getClassNode(0), spot.owner(), spot.methods(), refmap(mixin))) {
                    String mojang = spot.mojang().owner();
                    String mixinClass = mixin.getClassName().substring(mixin.getClassName().lastIndexOf('.') + 1);
                    String why = modName(config) + " also changes " + mojang.substring(mojang.lastIndexOf('/') + 1)
                            .replace('$', '.') + "." + spot.toMojang().getOrDefault(hit.method(), hit.method())
                            + " (mixin " + mixinClass + ", @" + hit.kind() + ")";
                    if (ignored.contains(modName(config).toLowerCase(java.util.Locale.ROOT))) {
                        if (feature.replaces) Polycore.LOGGER.warn("[Polycore] {} stays on: {}, ignored by config "
                                + "(conflictIgnoredMods). Risky: Polycore replaces this code, so that mod's change may not run.", feature.label, why);
                        else Polycore.LOGGER.info("[Polycore] {} stays on: {}, ignored by config (conflictIgnoredMods)", feature.label, why);
                    } else if (!blocks(feature, hit)) {
                        Polycore.LOGGER.info("[Polycore] {} stays on: {}, compatible (both changes run)", feature.label, why);
                    } else {
                        return why;
                    }
                }
            }
        } catch (Throwable t) {
            Polycore.LOGGER.debug("[Polycore] Could not check {} for other mods' changes", spot.mojang().owner(), t);
        }
        return null;
    }

    /**
     * One of our methods another mod's mixin changes, with the annotation's simple name (Inject, Overwrite...;
     * "Inject(cancellable)" for an @Inject that may cancel) and its injection points' targets, space-separated.
     */
    public record Hit(String method, String kind, String at) {
        public Hit(String method, String kind) {
            this(method, kind, "");
        }
    }

    /**
     * Our methods targeted by an injector (any annotation with a "method" value) or an @Overwrite. An injector on
     * every method ("*") only counts where its injection point really is: at the start or end of every method, or
     * inside one of ours (checked against Minecraft's own bytecode).
     */
    public static List<Hit> touched(@Nullable ClassNode mixin, String owner, String[] ours, UnaryOperator<String> remap) {
        List<Hit> out = new ArrayList<>();
        if (mixin == null || mixin.methods == null) return out;
        for (MethodNode m : mixin.methods) {
            for (List<AnnotationNode> list : Arrays.asList(m.visibleAnnotations, m.invisibleAnnotations)) {
                if (list == null) continue;
                for (AnnotationNode a : list) {
                    String kind = a.desc.substring(a.desc.lastIndexOf('/') + 1, a.desc.length() - 1);
                    // It may skip the rest of the method, Polycore's hook included.
                    if (kind.equals("Inject") && Boolean.TRUE.equals(first(a, "cancellable"))) kind = "Inject(cancellable)";
                    if ("Lorg/spongepowered/asm/mixin/Overwrite;".equals(a.desc)) {
                        String hit = match(m.name, ours);
                        if (hit != null) out.add(new Hit(hit, kind));
                    }
                    StringBuilder at = new StringBuilder();
                    for (AnnotationNode p : ats(a)) if (first(p, "target") instanceof String t) at.append(remap.apply(t)).append(' ');
                    for (String target : methodValues(a)) {
                        String name = targetName(remap.apply(target));
                        String hit = name.equals("*") ? wildcardHit(a, owner, ours, remap) : match(name, ours);
                        if (hit != null) out.add(new Hit(hit, kind, at.toString().strip()));
                    }
                }
            }
        }
        return out;
    }

    /** For a "*" injector: the first of our methods that holds its injection point, or null. */
    @Nullable
    private static String wildcardHit(AnnotationNode injector, String owner, String[] ours, UnaryOperator<String> remap) {
        List<AnnotationNode> ats = ats(injector);
        if (ats.isEmpty()) return ours[0]; // no injection point we can read: assume it touches everything
        ClassNode vanilla = null;
        for (AnnotationNode at : ats) {
            String value = String.valueOf(first(at, "value"));
            Object targetValue = first(at, "target");
            if (!(targetValue instanceof String target) || target.isEmpty()) {
                // HEAD, RETURN, TAIL...: every method of the class, ours included. Unknown kinds: be careful too.
                if (!value.equals("CONSTANT") && !value.equals("LOAD") && !value.equals("STORE")) return ours[0];
                continue;
            }
            try {
                if (vanilla == null) vanilla = org.spongepowered.asm.service.MixinService.getService().getBytecodeProvider().getClassNode(owner);
            } catch (Throwable t) {
                return ours[0];
            }
            String hit = methodCalling(vanilla, ours, remap.apply(target));
            if (hit != null) return hit;
        }
        return null;
    }

    /** First of our methods whose vanilla code calls or reads the target ("Lowner;name(desc)" or "Lowner;name:type"). */
    @Nullable
    private static String methodCalling(ClassNode vanilla, String[] ours, String target) {
        String t = target.strip();
        int semi = t.indexOf(';');
        if (!t.startsWith("L") || semi < 0) return ours[0];
        String tOwner = t.substring(1, semi);
        String rest = t.substring(semi + 1);
        int end = rest.indexOf('(');
        if (end < 0) end = rest.indexOf(':');
        String tName = end < 0 ? rest : rest.substring(0, end);
        for (org.objectweb.asm.tree.MethodNode m : vanilla.methods) {
            String hit = match(m.name, ours);
            if (hit == null) continue;
            for (org.objectweb.asm.tree.AbstractInsnNode insn : m.instructions) {
                if (insn instanceof org.objectweb.asm.tree.MethodInsnNode mi && mi.owner.equals(tOwner) && mi.name.equals(tName)) return m.name;
                if (insn instanceof org.objectweb.asm.tree.FieldInsnNode fi && fi.owner.equals(tOwner) && fi.name.equals(tName)) return m.name;
            }
        }
        return null;
    }

    /** The injector's @At values (one or a list). */
    private static List<AnnotationNode> ats(AnnotationNode injector) {
        List<AnnotationNode> ats = new ArrayList<>();
        for (Object v : values(injector, "at")) {
            if (v instanceof AnnotationNode at) ats.add(at);
            else if (v instanceof List<?> l) for (Object o : l) if (o instanceof AnnotationNode at) ats.add(at);
        }
        return ats;
    }

    private static List<Object> values(AnnotationNode a, String key) {
        List<Object> out = new ArrayList<>();
        if (a.values == null) return out;
        for (int i = 0; i + 1 < a.values.size(); i += 2) if (key.equals(a.values.get(i))) out.add(a.values.get(i + 1));
        return out;
    }

    @Nullable
    private static Object first(AnnotationNode a, String key) {
        List<Object> v = values(a, key);
        return v.isEmpty() ? null : v.get(0);
    }

    private static List<String> methodValues(AnnotationNode a) {
        List<String> out = new ArrayList<>();
        if (a.values == null) return out;
        for (int i = 0; i + 1 < a.values.size(); i += 2) {
            if (!"method".equals(a.values.get(i))) continue;
            Object v = a.values.get(i + 1);
            if (v instanceof String s) out.add(s);
            else if (v instanceof List<?> l) for (Object o : l) if (o instanceof String s) out.add(s);
        }
        return out;
    }

    /** "Lowner;name(desc)ret", "name(desc)ret" or "name" -> "name". */
    public static String targetName(String target) {
        String s = target.strip();
        int semi = s.indexOf(';'), paren = s.indexOf('(');
        if (s.startsWith("L") && semi > 0 && (paren < 0 || semi < paren)) s = s.substring(semi + 1);
        paren = s.indexOf('(');
        return paren >= 0 ? s.substring(0, paren) : s;
    }

    @Nullable
    private static String match(String name, String[] ours) {
        if (name.equals("<init>") || name.equals("<clinit>")) return null;
        for (String o : ours) {
            if (o.equals("*") || name.equals("*") || o.equals(name)) return name.equals("*") ? o : name;
        }
        return null;
    }

    /** "clumps.mixins.json" or "mixins.clumps.json" -> "clumps". */
    public static String modName(String config) {
        String s = config;
        if (s.endsWith(".json")) s = s.substring(0, s.length() - 5);
        if (s.startsWith("mixins.")) s = s.substring(7);
        if (s.endsWith(".mixins")) s = s.substring(0, s.length() - 7);
        return s;
    }

    /** Diagnostic: the mixins Mixin reports as applied to a class, with their config. */
    public static String applied(String owner) {
        try {
            Class.forName(owner.replace('/', '.'), false, Conflicts.class.getClassLoader());
            ClassInfo info = ClassInfo.forName(owner);
            if (info == null) return "no ClassInfo";
            StringBuilder sb = new StringBuilder();
            for (IMixinInfo m : targeting(info)) {
                sb.append(m.getClassName()).append(" (").append(m.getConfig() == null ? "?" : m.getConfig().getName()).append(") ");
            }
            return sb.length() == 0 ? "none" : sb.toString();
        } catch (Throwable t) {
            return "error: " + t;
        }
    }

    /** /polycore conflicts: which other mod took over which optimization (each search path apart), and why. */
    public static List<String> textSummary() {
        Map<Feature, String> r = reasons();
        if (r.isEmpty()) return List.of("No other mod changes the code Polycore optimizes: every optimization can run.");
        List<String> out = new ArrayList<>();
        out.add("Left to other mods (back on by itself once that mod is removed):");
        r.forEach((f, why) -> out.add(" - " + f.label + ": " + why + "." + keepOnHint(f, why)));
        return out;
    }

    public static ListTag toTag() {
        ListTag list = new ListTag();
        reasons().forEach((f, why) -> {
            CompoundTag t = new CompoundTag();
            t.putString("feature", f.label);
            t.putString("reason", why);
            list.add(t);
        });
        return list;
    }
}
