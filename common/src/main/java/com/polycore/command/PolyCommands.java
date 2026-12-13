package com.polycore.command;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.BoolArgumentType;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.tree.LiteralCommandNode;
import com.polycore.config.PolyConfig;
import com.polycore.gen.StepProfiler;
import com.polycore.gen.WorldgenPool;
import com.polycore.lag.LagCapture;
import com.polycore.lag.LagMonitor;
import com.polycore.menu.VanillaMenu;
import com.polycore.network.PolyNetwork;
import com.polycore.optim.Optimization;
import com.polycore.platform.Services;
import com.polycore.pregen.PregenManager;
import com.polycore.pregen.PregenTask;
import com.polycore.settings.Setting;
import com.polycore.settings.Settings;
import com.polycore.util.Notifier;
import com.polycore.util.Permissions;
import com.polycore.util.ServerMetrics;
import java.util.Arrays;
import java.util.List;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.TextComponent;
import net.minecraft.server.level.ServerPlayer;

/**
 * /polycore (alias /pc).
 *
 * <ul>
 *   <li>Players with Polycore on their client: the command opens the Polycore menu (the client also handles a bare
 *       "/polycore" locally, exactly like the K key).</li>
 *   <li>Players without it: a chest-style menu built from vanilla items.</li>
 *   <li>Console: text output, so servers can be managed from the console too.</li>
 * </ul>
 * Changing anything requires operator level 2 or being the singleplayer host. Feedback never uses the chat
 * for players (toasts or the action bar instead).
 */
public final class PolyCommands {
    private PolyCommands() {}

    public static void register(CommandDispatcher<CommandSourceStack> d) {
        LiteralCommandNode<CommandSourceStack> root = d.register(Commands.literal("polycore")
                .requires(Permissions::canView)
                .executes(c -> openMenu(c, "server.dashboard"))
                .then(Commands.literal("menu").executes(c -> openMenu(c, "server.dashboard")))
                .then(Commands.literal("status").executes(c -> openMenu(c, "server.optimizations")))
                .then(Commands.literal("stats").executes(c -> openMenu(c, "server.dashboard")))
                .then(Commands.literal("conflicts").executes(c -> {
                    for (String l : com.polycore.util.Conflicts.textSummary()) c.getSource().sendSuccess(new TextComponent(l), false);
                    return 1;
                }))
                .then(Commands.literal("profiler")
                        .executes(c -> openMenu(c, "server.profiler"))
                        .then(Commands.literal("reset").requires(Permissions::canEdit).executes(PolyCommands::profilerReset)))
                .then(Commands.literal("report").executes(c -> openMenu(c, "server.reports")))
                .then(Commands.literal("guard").executes(c -> openMenu(c, "server.guard")))
                .then(Commands.literal("lag")
                        .executes(c -> openMenu(c, "server.lag"))
                        .then(Commands.literal("analyze").requires(Permissions::canEdit)
                                .executes(c -> lagAnalyze(c, PolyConfig.get().lagCaptureSeconds))
                                .then(Commands.argument("seconds", IntegerArgumentType.integer(5, 300))
                                        .executes(c -> lagAnalyze(c, IntegerArgumentType.getInteger(c, "seconds")))))
                        .then(Commands.literal("alerts").requires(Permissions::canEdit)
                                .then(Commands.argument("enabled", BoolArgumentType.bool())
                                        .executes(PolyCommands::lagAlerts))))
                .then(Commands.literal("toggle").requires(Permissions::canEdit)
                        .then(Commands.argument("id", StringArgumentType.word())
                                .suggests((c, b) -> SharedSuggestionProvider.suggest(
                                        Arrays.stream(Optimization.values()).filter(o -> o.kind == Optimization.Kind.ACTIVE).map(o -> o.id), b))
                                .executes(c -> toggle(c, null))
                                .then(Commands.argument("enabled", BoolArgumentType.bool())
                                        .executes(c -> toggle(c, BoolArgumentType.getBool(c, "enabled"))))))
                .then(Commands.literal("set").requires(Permissions::canEdit)
                        .then(Commands.argument("key", StringArgumentType.string())
                                .suggests((c, b) -> SharedSuggestionProvider.suggest(Settings.all().stream().map(s -> s.key), b))
                                .then(Commands.argument("value", StringArgumentType.word())
                                        .executes(PolyCommands::set))))
                .then(Commands.literal("threads").requires(Permissions::canEdit)
                        .then(Commands.argument("count", IntegerArgumentType.integer(0, WorldgenPool.maxThreads()))
                                .executes(c -> setValue(c, Settings.POOL_THREADS, Integer.toString(IntegerArgumentType.getInteger(c, "count"))))))
                .then(exceptionNode())
                .then(Commands.literal("reload").requires(Permissions::canEdit).executes(PolyCommands::reload))
                .then(Commands.literal("pregen").requires(Permissions::canEdit)
                        .then(Commands.literal("start")
                                .then(Commands.argument("radius", IntegerArgumentType.integer(1, 5000))
                                        .executes(c -> pregenStart(c, 0))
                                        .then(Commands.argument("concurrency", IntegerArgumentType.integer(1, 4096))
                                                .executes(c -> pregenStart(c, IntegerArgumentType.getInteger(c, "concurrency"))))))
                        .then(Commands.literal("stop").executes(c -> {
                            PregenManager.stop(c.getSource());
                            return 1;
                        }))
                        .then(Commands.literal("status").executes(PolyCommands::pregenStatus)))
                .then(Commands.literal("bench").requires(Permissions::canEdit)
                        .executes(c -> bench(c, PolyConfig.get().benchDefaultRadius))
                        .then(Commands.argument("radius", IntegerArgumentType.integer(2, 64))
                                .executes(c -> bench(c, IntegerArgumentType.getInteger(c, "radius")))))
                .then(Commands.literal("hash").requires(Permissions::canEdit)
                        .executes(c -> hash(c, 4))
                        .then(Commands.argument("radius", IntegerArgumentType.integer(0, 8))
                                .executes(c -> hash(c, IntegerArgumentType.getInteger(c, "radius"))))));

        d.register(Commands.literal("pc").requires(Permissions::canView)
                .executes(c -> openMenu(c, "server.dashboard"))
                .redirect(root));
    }

    // ------------------------------------------------------------------ menu

    private static int openMenu(CommandContext<CommandSourceStack> c, String page) {
        CommandSourceStack s = c.getSource();
        ServerPlayer p = Permissions.player(s);
        if (p == null) {
            if (page.equals("server.lag")) {
                for (String l : LagMonitor.textSummary()) s.sendSuccess(new TextComponent(l), false);
            } else if (page.equals("server.exceptions")) {
                for (String which : EXCEPTION_LISTS) printExceptions(s, which);
            } else if (page.equals("server.guard")) {
                for (String l : com.polycore.guard.TpsGuard.textSummary()) s.sendSuccess(new TextComponent(l), false);
            } else {
                printConsoleSummary(s);
            }
            return 1;
        }
        if (Notifier.hasClientMod(p)) {
            Services.PLATFORM.sendToPlayer(p, new PolyNetwork.OpenMenu(page));
            PolyNetwork.sendState(p);
        } else {
            VanillaMenu.open(p);
        }
        return 1;
    }

    /** Console only: a compact text summary. */
    private static void printConsoleSummary(CommandSourceStack s) {
        List<String> lines = new java.util.ArrayList<>();
        lines.add("=== Polycore " + Services.PLATFORM.modVersion() + " ===");
        lines.add(String.format("Server: %.1f ms/tick (max %.1f), %.1f TPS, CPU %s of %d cores, memory %d / %d MB",
                ServerMetrics.mspt(), ServerMetrics.maxMspt(), ServerMetrics.tps(),
                ServerMetrics.processCpu() < 0 ? "?" : String.format("%.0f%%", ServerMetrics.processCpu() * 100),
                ServerMetrics.cores(), ServerMetrics.usedMemoryMb(), ServerMetrics.maxMemoryMb()));
        lines.add(String.format("Generation: %.1f chunks/s, %d generated, pool %d/%d threads",
                StepProfiler.chunksPerSecond(10), StepProfiler.totalChunks(), WorldgenPool.size(), WorldgenPool.maxThreads()));
        for (Optimization o : Optimization.values()) lines.add(" - " + o.displayName + " [" + o.id + "]: " + o.status());
        PregenTask t = PregenManager.current();
        if (t != null && t.state() == PregenTask.State.RUNNING) lines.add(t.label + ": " + t.progressLine());
        lines.add("Settings: /polycore set <key> <value> - keys: " + String.join(", ", Settings.all().stream().map(x -> x.key).toList()));
        for (String l : lines) s.sendSuccess(new TextComponent(l), false);
    }

    // ------------------------------------------------------------------ edits

    private static int toggle(CommandContext<CommandSourceStack> c, Boolean value) {
        CommandSourceStack s = c.getSource();
        String id = StringArgumentType.getString(c, "id");
        Optimization o = Optimization.byId(id);
        if (o == null) {
            Notifier.send(s, Notifier.Level.ERROR, "Unknown optimization", id);
            return 0;
        }
        boolean v = value != null ? value : !o.isEnabled();
        String err = o.setEnabled(v);
        if (err != null) {
            Notifier.send(s, Notifier.Level.ERROR, "Not changed", err);
            return 0;
        }
        Notifier.send(s, Notifier.Level.SUCCESS, o.displayName, v ? "Enabled (saved)" : "Disabled (saved)");
        return 1;
    }

    private static int set(CommandContext<CommandSourceStack> c) {
        return setValue(c, StringArgumentType.getString(c, "key"), StringArgumentType.getString(c, "value"));
    }

    private static int setValue(CommandContext<CommandSourceStack> c, String key, String value) {
        CommandSourceStack s = c.getSource();
        String err = Settings.set(key, value);
        if (err != null) {
            Notifier.send(s, Notifier.Level.ERROR, "Setting not saved", err);
            return 0;
        }
        Setting setting = Settings.get(key);
        Notifier.send(s, Notifier.Level.SUCCESS, setting.label, setting.displayValue() + " (saved)");
        return 1;
    }

    private static int reload(CommandContext<CommandSourceStack> c) {
        String err = PolyConfig.load();
        if (err != null) {
            Notifier.send(c.getSource(), Notifier.Level.ERROR, "Config not reloaded", err);
            return 0;
        }
        com.polycore.util.Conflicts.rescan();
        Settings.applyRuntime();
        Notifier.send(c.getSource(), Notifier.Level.SUCCESS, "Config reloaded", PolyConfig.file().getFileName().toString());
        return 1;
    }

    // ------------------------------------------------------------------ exceptions (polycore.json lists)

    /** Command name of each list: conflictIgnoredMods, conflictForcedOff, guardExclusions. */
    private static final List<String> EXCEPTION_LISTS = List.of("conflicts", "forceoff", "guard");
    private static final java.util.regex.Pattern GUARD_RULE = java.util.regex.Pattern.compile("[a-z0-9_.\\-]+(:[a-z0-9_./\\-]+)?");

    /** /polycore exception [conflicts|forceoff|guard] [list|add|remove] [value]. */
    private static com.mojang.brigadier.builder.LiteralArgumentBuilder<CommandSourceStack> exceptionNode() {
        var node = Commands.literal("exception").executes(c -> openMenu(c, "server.exceptions"));
        for (String which : EXCEPTION_LISTS) {
            node.then(Commands.literal(which)
                    .executes(c -> exceptionList(c, which))
                    .then(Commands.literal("list").executes(c -> exceptionList(c, which)))
                    .then(Commands.literal("add").requires(Permissions::canEdit)
                            .then(Commands.argument("value", StringArgumentType.greedyString())
                                    .suggests((c, b) -> SharedSuggestionProvider.suggest(exceptionCandidates(which), b))
                                    .executes(c -> exceptionEdit(c, which, true))))
                    .then(Commands.literal("remove").requires(Permissions::canEdit)
                            .then(Commands.argument("value", StringArgumentType.greedyString())
                                    .suggests((c, b) -> SharedSuggestionProvider.suggest(exceptions(which), b))
                                    .executes(c -> exceptionEdit(c, which, false)))));
        }
        return node;
    }

    public static List<String> exceptions(String which) {
        PolyConfig.Data d = PolyConfig.get();
        return switch (which) {
            case "conflicts" -> d.conflictIgnoredMods;
            case "forceoff" -> d.conflictForcedOff;
            default -> d.guardExclusions;
        };
    }

    /** Loaded mods (as the conflict lines name them), optimization names, or entity IDs and their mods. */
    private static java.util.stream.Stream<String> exceptionCandidates(String which) {
        return switch (which) {
            case "conflicts" -> org.spongepowered.asm.mixin.Mixins.getConfigs().stream()
                    .map(cfg -> com.polycore.util.Conflicts.modName(cfg.getName()).toLowerCase(java.util.Locale.ROOT))
                    .filter(m -> !m.startsWith("polycore")).distinct().sorted();
            case "forceoff" -> Arrays.stream(com.polycore.util.Conflicts.Feature.values()).map(Enum::name);
            default -> net.minecraft.core.Registry.ENTITY_TYPE.keySet().stream()
                    .flatMap(id -> java.util.stream.Stream.of(id.getNamespace(), id.toString())).distinct().sorted();
        };
    }

    /** Players with the client mod see the Exceptions page; the console and vanilla clients get text. Returns the count. */
    private static int exceptionList(CommandContext<CommandSourceStack> c, String which) {
        ServerPlayer p = Permissions.player(c.getSource());
        if (p != null && Notifier.hasClientMod(p)) openMenu(c, "server.exceptions");
        else printExceptions(c.getSource(), which);
        return exceptions(which).size();
    }

    private static void printExceptions(CommandSourceStack s, String which) {
        List<String> l = exceptions(which);
        String line = "/polycore exception " + which + ": " + (l.isEmpty() ? "none" : String.join(", ", l))
                + (which.equals("forceoff") && !l.isEmpty() ? " (off by config)" : "");
        s.sendSuccess(new TextComponent(line), false);
    }

    /** Adds or removes one value, saves polycore.json and applies it at once (conflict check rerun, Guard cache reset). */
    private static int exceptionEdit(CommandContext<CommandSourceStack> c, String which, boolean add) {
        CommandSourceStack s = c.getSource();
        boolean upper = which.equals("forceoff");
        String raw = StringArgumentType.getString(c, "value").strip();
        String v = upper ? raw.toUpperCase(java.util.Locale.ROOT) : raw.toLowerCase(java.util.Locale.ROOT);
        String err = null;
        if (add && upper && Arrays.stream(com.polycore.util.Conflicts.Feature.values()).noneMatch(f -> f.name().equals(v))) {
            err = "Unknown optimization \"" + raw + "\" (known: " + String.join(", ",
                    Arrays.stream(com.polycore.util.Conflicts.Feature.values()).map(Enum::name).toList()) + ")";
        } else if (add && which.equals("guard") && !GUARD_RULE.matcher(v).matches()) {
            err = "Use a mod ID (create) or an entity or item ID (minecraft:villager)";
        } else if (add && (v.isEmpty() || v.chars().anyMatch(Character::isWhitespace))) {
            err = "Use the mod's name as the console's conflict line shows it, without spaces";
        }
        List<String> list = new java.util.ArrayList<>(exceptions(which));
        if (err == null && !(add ? !list.contains(v) && list.add(v) : list.remove(v))) {
            err = add ? v + " is already listed" : v + " is not in the list";
        }
        if (err != null) {
            Notifier.send(s, Notifier.Level.ERROR, "Exception not changed", err);
            return 0;
        }
        PolyConfig.Data d = PolyConfig.get();
        List<String> fresh = PolyConfig.cleanList(list, upper); // a new list object: TpsGuard drops its cache
        switch (which) {
            case "conflicts" -> d.conflictIgnoredMods = fresh;
            case "forceoff" -> d.conflictForcedOff = fresh;
            default -> d.guardExclusions = fresh;
        }
        PolyConfig.save();
        String changed = "";
        if (!which.equals("guard")) {
            var before = com.polycore.util.Conflicts.reasons();
            var after = com.polycore.util.Conflicts.rescan();
            List<String> on = new java.util.ArrayList<>(), off = new java.util.ArrayList<>();
            for (var f : com.polycore.util.Conflicts.Feature.values()) {
                if (before.containsKey(f) && !after.containsKey(f)) on.add(f.label + (f.replaces() ? " (risky: Polycore replaces this code)" : ""));
                if (!before.containsKey(f) && after.containsKey(f)) off.add(f.label);
            }
            if (!on.isEmpty()) changed += "; back on: " + String.join(", ", on);
            if (!off.isEmpty()) changed += "; now off: " + String.join(", ", off);
            if (on.isEmpty() && off.isEmpty()) changed += "; no optimization changed";
        }
        Notifier.send(s, Notifier.Level.SUCCESS, "Exceptions", (add ? "Added " : "Removed ") + v + " (" + which + ", saved)" + changed);
        ServerPlayer p = Permissions.player(s);
        if (p != null && Notifier.hasClientMod(p)) PolyNetwork.sendState(p);
        return 1;
    }

    private static int profilerReset(CommandContext<CommandSourceStack> c) {
        StepProfiler.reset();
        Notifier.send(c.getSource(), Notifier.Level.INFO, "Profiler", "Reset");
        return 1;
    }

    // ------------------------------------------------------------------ lag analyzer

    private static int lagAnalyze(CommandContext<CommandSourceStack> c, int seconds) {
        return LagCapture.start(seconds, c.getSource(), false) ? 1 : 0;
    }

    private static int lagAlerts(CommandContext<CommandSourceStack> c) {
        ServerPlayer p = Permissions.player(c.getSource());
        if (p == null) {
            Notifier.send(c.getSource(), Notifier.Level.ERROR, "Lag alerts", "Only players receive alerts; the console always gets them.");
            return 0;
        }
        boolean on = BoolArgumentType.getBool(c, "enabled");
        LagMonitor.setAlerts(p, on);
        Notifier.send(p, Notifier.Level.SUCCESS, "Lag alerts", on ? "On: you will be told when the server lags" : "Off");
        return 1;
    }

    // ------------------------------------------------------------------ tools

    private static int pregenStart(CommandContext<CommandSourceStack> c, int concurrency) {
        CommandSourceStack s = c.getSource();
        int radius = IntegerArgumentType.getInteger(c, "radius");
        BlockPos pos = new BlockPos(s.getPosition()); // 1.19.3: Vec3 constructor (floors), no BlockPos.containing
        PregenManager.startPregen(s.getLevel(), pos.getX() >> 4, pos.getZ() >> 4, radius, concurrency,
                PolyConfig.get().pregenKeepTps, Permissions.player(s), s);
        return 1;
    }

    private static int pregenStatus(CommandContext<CommandSourceStack> c) {
        CommandSourceStack s = c.getSource();
        PregenTask t = PregenManager.current();
        if (Permissions.player(s) != null) return openMenu(c, "server.tools");
        s.sendSuccess(new TextComponent(t == null ? "No pre-generation has been started."
                : t.label + " (" + t.state() + "): " + t.progressLine()), false);
        return 1;
    }

    private static int bench(CommandContext<CommandSourceStack> c, int radius) {
        CommandSourceStack s = c.getSource();
        PregenManager.startBench(s.getLevel(), radius, Permissions.player(s), s);
        return 1;
    }

    private static int hash(CommandContext<CommandSourceStack> c, int radius) {
        CommandSourceStack s = c.getSource();
        BlockPos pos = new BlockPos(s.getPosition()); // 1.19.3: Vec3 constructor (floors), no BlockPos.containing
        PregenManager.hash(s.getLevel(), pos.getX() >> 4, pos.getZ() >> 4, radius, s);
        return 1;
    }
}
