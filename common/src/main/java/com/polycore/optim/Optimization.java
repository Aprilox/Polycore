package com.polycore.optim;

import com.polycore.config.PolyConfig;
import com.polycore.settings.Setting;
import com.polycore.settings.Settings;
import com.polycore.util.Conflicts;

/**
 * Every optimization and tool shown in the menu, with its state.
 */
public enum Optimization {
    WORLDGEN_POOL(
            "worldgen_pool", "Dedicated worldgen pool", Category.GENERATION, Kind.ACTIVE, Settings.WORLDGEN_POOL,
            "Terrain noise and biome computation run on a reserved thread pool instead of Minecraft's shared "
                    + "background pool. That shared pool also runs the generation queue and lighting, so they no "
                    + "longer wait behind noise computation."),
    PARALLEL_STAGES(
            "parallel_stages", "Parallel surface & carvers", Category.GENERATION, Kind.ACTIVE, Settings.PARALLEL_STAGES,
            "In vanilla, every stage except noise and biomes runs on a single queue, one chunk at a time. Surface and "
                    + "carvers only touch their own chunk, so Polycore runs them in parallel on its pool."),
    FAST_AQUIFER(
            "fast_aquifer", "Fast aquifers", Category.GENERATION, Kind.ACTIVE, Settings.FAST_AQUIFER,
            "Underground water and lava (aquifers) are decided for every air block. Polycore reuses the work shared by "
                    + "neighbouring blocks instead of redoing it: that part runs about twice as fast, with exactly the "
                    + "same world."),
    PARALLEL_PREGEN(
            "parallel_pregen", "Parallel pre-generation", Category.GENERATION, Kind.TOOL, null,
            "Pre-generates an area with every core busy (cores x 8 chunks in flight versus 32 for /neoforge generate). "
                    + "The 'Keep TPS stable' mode slows down automatically when the server starts to lag."),
    TPS_GUARD(
            "tps_guard", "TPS Guard", Category.TICK, Kind.ACTIVE, Settings.GUARD_ENABLED,
            "Only while the server lags: merges items and XP orbs, slows the AI of mobs far from every player, lowers "
                    + "mob caps and, if allowed, the simulation distance. One measure at a time, from the least visible, "
                    + "and back to normal by itself. Each measure can be switched off on the TPS Guard page."),
    ASYNC_LOCATE(
            "async_locate", "Background structure search", Category.TICK, Kind.ACTIVE, Settings.ASYNC_LOCATE,
            "/locate structure and /locate biome, treasure maps of chests and cartographers, eyes of ender and dolphins "
                    + "search on a background thread: the server keeps ticking instead of freezing until the search ends. "
                    + "Same search as vanilla, so the same place is found and the world stays the same. A path another mod "
                    + "changes stays that mod's."),
    STEP_PROFILER(
            "step_profiler", "Stage profiler", Category.TOOL, Kind.ACTIVE, Settings.PROFILER,
            "Measures each generation stage (structures, biomes, noise, surface, carvers, features, light) to show "
                    + "where time goes. Very low overhead.");

    public enum Category { GENERATION, TICK, TOOL }

    /** ACTIVE = can be switched on/off, TOOL = always available, PLANNED = not implemented yet. */
    public enum Kind { ACTIVE, TOOL, PLANNED }

    public final String id;
    public final String displayName;
    public final Category category;
    public final Kind kind;
    public final String settingKey;
    public final String description;

    /** True once the mixin hook ran at least once (proves the injection is in place). */
    private volatile boolean hookSeen = false;

    Optimization(String id, String displayName, Category category, Kind kind, String settingKey, String description) {
        this.id = id;
        this.displayName = displayName;
        this.category = category;
        this.kind = kind;
        this.settingKey = settingKey;
        this.description = description;
    }

    public boolean isEnabled() {
        if (kind == Kind.TOOL) return true;
        if (kind == Kind.PLANNED) return false;
        Setting s = Settings.get(settingKey);
        return s == null || s.getBool();
    }

    /** Persists the new state to the config file. Returns an error or null. */
    public String setEnabled(boolean enabled) {
        if (!isToggleable()) return displayName + " cannot be toggled.";
        return Settings.set(settingKey, Boolean.toString(enabled));
    }

    public boolean isHookSeen() {
        return hookSeen;
    }

    public void markHookSeen() {
        if (!hookSeen) hookSeen = true;
    }

    public boolean isToggleable() {
        return kind == Kind.ACTIVE && settingKey != null && blockReason() == null;
    }

    /** Why it cannot run (another mod changes the same code, or its hook did not apply on this Minecraft version; see util/Conflicts), or null. */
    public String blockReason() {
        return switch (this) {
            case WORLDGEN_POOL -> or(PolyConfig.fewCoresReason(), Conflicts.reason(Conflicts.Feature.WORLDGEN_POOL));
            case PARALLEL_STAGES -> or(PolyConfig.fewCoresReason(), Conflicts.reason(Conflicts.Feature.PARALLEL_STAGES));
            case FAST_AQUIFER -> Conflicts.reason(Conflicts.Feature.FAST_AQUIFER);
            case ASYNC_LOCATE -> or(com.polycore.locate.AsyncLocate.fewCoresReason(), com.polycore.locate.AsyncLocate.allPathsBlocked());
            default -> null;
        };
    }

    private static String or(String a, String b) {
        return a != null ? a : b;
    }

    public boolean isActive() {
        return kind != Kind.PLANNED && isEnabled() && blockReason() == null;
    }

    /** Short status for menus: ACTIVE, OFF, BLOCKED, PLANNED, READY. */
    public String status() {
        if (kind == Kind.PLANNED) return "PLANNED";
        if (blockReason() != null) return "BLOCKED";
        if (kind == Kind.TOOL) return "READY";
        return isEnabled() ? "ACTIVE" : "OFF";
    }

    public static Optimization byId(String id) {
        for (Optimization o : values()) {
            if (o.id.equalsIgnoreCase(id)) return o;
        }
        return null;
    }
}
