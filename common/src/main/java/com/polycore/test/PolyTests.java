package com.polycore.test;

import com.polycore.Polycore;
import com.polycore.config.PolyConfig;
import com.polycore.gen.StepProfiler;
import com.polycore.gen.WorldgenHooks;
import com.polycore.guard.TpsGuard;
import com.polycore.lag.LagCapture;
import com.polycore.menu.VanillaMenu;
import com.polycore.optim.Optimization;
import com.polycore.pregen.PregenManager;
import com.polycore.pregen.PregenTask;
import com.polycore.settings.Settings;
import com.polycore.util.Permissions;
import com.polycore.util.StatsSnapshot;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.TextComponent;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.animal.Pig;
import net.minecraft.world.entity.npc.Villager;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.entity.animal.Dolphin;
import net.minecraft.world.entity.projectile.EyeOfEnder;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.storage.loot.LootContext;
import net.minecraft.world.level.storage.loot.parameters.LootContextParamSets;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;

/**
 * Bodies of the automated server-side tests (each loader registers them as game tests), run with {@code gradlew runGameTestServer} (or tools/test/gametests.bat).
 * Only registered when game tests are enabled for the "polycore" namespace, so they never run in normal play.
 *
 * <p>Batches run one after another; tests inside a batch run at the same time.</p>
 */
public final class PolyTests {
    // 1.19.2: GameTestHelper has no assertTrue(boolean, String) yet
    private static void assertTrue(GameTestHelper helper, boolean condition, String message) {
        if (!condition) throw new net.minecraft.gametest.framework.GameTestAssertException(message);
    }
    private PolyTests() {}

    // ------------------------------------------------------------------ settings

    public static void settingsRejectOutOfRange(GameTestHelper helper) {
        int before = PolyConfig.get().worldgenPoolThreads;
        String tooMany = Settings.set(Settings.POOL_THREADS, Integer.toString(PolyConfig.cores() + 1));
        assertTrue(helper, tooMany != null, "More threads than logical cores must be refused");
        assertTrue(helper, PolyConfig.get().worldgenPoolThreads == before, "A refused value must not be stored");
        assertTrue(helper, Settings.set(Settings.POOL_THREADS, "abc") != null, "Text must be refused for a number");
        assertTrue(helper, Settings.set(Settings.PREGEN_KEEP_TPS, "maybe") != null, "Invalid boolean must be refused");
        assertTrue(helper, Settings.set("does.not.exist", "1") != null, "Unknown key must be refused");
        helper.succeed();
    }

    public static void settingsApplyAndCapThreads(GameTestHelper helper) {
        int before = PolyConfig.get().worldgenPoolThreads;
        try {
            assertTrue(helper, Settings.set(Settings.POOL_THREADS, "1") == null, "1 thread must be accepted");
            assertTrue(helper, PolyConfig.poolThreads() == 1, "Pool size must follow the setting");
            PolyConfig.get().worldgenPoolThreads = 10_000; // e.g. a hand-edited file
            assertTrue(helper, PolyConfig.poolThreads() <= PolyConfig.cores(), "Pool size must never exceed the cores");
            // Fewer cores than the threshold: pool and parallel stages off with the reason, fast aquifers untouched
            assertTrue(helper, Settings.set(Settings.PARALLEL_MIN_CORES, Integer.toString(PolyConfig.cores() + 1)) == null,
                    "The core threshold must be accepted");
            String r = Optimization.WORLDGEN_POOL.blockReason();
            assertTrue(helper, r != null && r.contains("parallel generation off (below parallelMinCores = " + (PolyConfig.cores() + 1) + ")"), "Pool must be off below the threshold: " + r);
            assertTrue(helper, !Optimization.PARALLEL_STAGES.isActive() && !WorldgenHooks.usePool(), "Parallel generation must be off");
            assertTrue(helper, Optimization.FAST_AQUIFER.blockReason() == null, "The other optimizations stay on");
            assertTrue(helper, Settings.set(Settings.PARALLEL_MIN_CORES, "1") == null && PolyConfig.fewCoresReason() == null,
                    "1 = always on");
        } finally {
            PolyConfig.get().parallelMinCores = 2;
            PolyConfig.get().worldgenPoolThreads = before;
            PolyConfig.save();
        }
        helper.succeed();
    }

    public static void optimizationTogglePersists(GameTestHelper helper) {
        boolean before = Optimization.PARALLEL_STAGES.isEnabled();
        try {
            assertTrue(helper, Optimization.PARALLEL_STAGES.setEnabled(!before) == null, "Toggle must succeed");
            assertTrue(helper, Optimization.PARALLEL_STAGES.isEnabled() == !before, "Toggle must change the state");
            PolyConfig.load();
            assertTrue(helper, Optimization.PARALLEL_STAGES.isEnabled() == !before, "Toggle must survive a config reload");
        } finally {
            Optimization.PARALLEL_STAGES.setEnabled(before);
        }
        helper.succeed();
    }

    // ------------------------------------------------------------------ permissions, snapshot, vanilla menu

    /**
     * Named rather than anonymous: javac copies the super constructor's parameter names into an anonymous class, and
     * the recompiled Forge 1.20.1 jar of the CI names them all "o" (duplicate variable).
     */
    private static final class MockPlayer extends ServerPlayer {
        MockPlayer(MinecraftServer server, ServerLevel level, com.mojang.authlib.GameProfile profile) {
            super(server, level, profile);
        }

        @Override
        public boolean isSpectator() {
            return false;
        }

        @Override
        public boolean isCreative() {
            return true;
        }
    }

    /**
     * A mock player with a network connection (GameTestHelper.makeMockServerPlayerInLevel arrived with 1.20.2).
     */
    private static ServerPlayer mockPlayer(GameTestHelper helper) {
        return joinedMockPlayer(helper); // never placed in the level, so nothing to remove
    }

    /** A mock player that stays until the test removes it. */
    private static ServerPlayer joinedMockPlayer(GameTestHelper helper) {
        net.minecraft.server.level.ServerLevel level = helper.getLevel();
        ServerPlayer player = new MockPlayer(level.getServer(), level,
                new com.mojang.authlib.GameProfile(java.util.UUID.randomUUID(), "test-mock-player"));
        net.minecraft.network.Connection connection = new net.minecraft.network.Connection(net.minecraft.network.protocol.PacketFlow.SERVERBOUND);
        new io.netty.channel.embedded.EmbeddedChannel(connection);
        // 1.19.4: placeNewPlayer reads the profile cache, null on the game test server; the player only needs a
        // connection (menus), it never enters the level, so no later test sees it as near.
        new net.minecraft.server.network.ServerGamePacketListenerImpl(level.getServer(), connection, player);
        return player;
    }

    public static void snapshotForRegularPlayer(GameTestHelper helper) {
        ServerPlayer player = mockPlayer(helper);
        assertFalse(helper, Permissions.canEdit(player), "A regular player must not be able to edit");
        CompoundTag s = StatsSnapshot.build(player);
        assertTrue(helper, s.getBoolean("canView") == PolyConfig.get().allowNonOpView, "canView must follow the config");
        if (s.getBoolean("canView")) {
            assertTrue(helper, s.contains("opts") && s.contains("settings") && s.contains("history"), "Snapshot must contain the menu data");
            assertTrue(helper, s.getInt("poolMax") == PolyConfig.cores(), "Pool maximum must be the logical cores");
        }
        helper.succeed();
    }

    public static void vanillaMenuIsReadOnly(GameTestHelper helper) {
        ServerPlayer player = mockPlayer(helper);
        if (!PolyConfig.get().allowNonOpView) {
            helper.succeed();
            return;
        }
        VanillaMenu.open(player);
        assertTrue(helper, player.containerMenu instanceof VanillaMenu, "The chest menu must open for a vanilla client");
        boolean before = Optimization.WORLDGEN_POOL.isEnabled();
        // Slot 19 = worldgen pool toggle; a regular player must not change it.
        player.containerMenu.clicked(19, 0, net.minecraft.world.inventory.ClickType.PICKUP, player);
        assertTrue(helper, Optimization.WORLDGEN_POOL.isEnabled() == before, "A regular player must not toggle optimizations");
        assertTrue(helper, player.containerMenu.getCarried().isEmpty(), "Items must never be taken out of the menu");
        player.closeContainer();
        helper.succeed();
    }

    public static void hudStateIsSmall(GameTestHelper helper) {
        ServerPlayer player = mockPlayer(helper);
        CompoundTag hud = StatsSnapshot.buildHud(player);
        CompoundTag full = StatsSnapshot.build(player);
        int hudBytes = wireBytes(hud), fullBytes = wireBytes(full);
        Polycore.LOGGER.info("[Polycore] State sizes sent over the network: HUD {} bytes, menu {} bytes", hudBytes, fullBytes);
        assertTrue(helper, hud.getBoolean("hudOnly"), "The HUD state must be marked so it never replaces the menu's data");
        if (hud.getBoolean("canView")) {
            assertTrue(helper, hud.contains("tps") && hud.contains("cps1") && hud.contains("mspt"), "The HUD state must hold the HUD values");
            assertTrue(helper, hudBytes * 5 < fullBytes, "The HUD state must be much smaller than the menu's");
        }
        helper.succeed();
    }

    // ------------------------------------------------------------------ generation end to end

    public static void pregenGeneratesAndUsesParallelStages(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        long before = StepProfiler.totalChunks();
        // Far and random: the test world is kept between runs, already generated chunks would be skipped.
        int cx = java.util.concurrent.ThreadLocalRandom.current().nextInt(100_000, 1_000_000);
        boolean started = PregenManager.startPregen(level, cx, cx, 3, 64, false, null,
                level.getServer().createCommandSourceStack());
        assertTrue(helper, started, "Pre-generation must start");
        helper.succeedWhen(() -> {
            PregenTask t = PregenManager.current();
            assertTrue(helper, t != null && t.state() == PregenTask.State.DONE, "Pre-generation still running");
            assertTrue(helper, t.ok() == 49, "Expected 49 generated chunks, got " + t.ok() + " (" + t.errors() + " errors)");
            assertTrue(helper, StepProfiler.totalChunks() > before, "The profiler must have seen new chunks");
            assertTrue(helper, com.polycore.pregen.ParityHash.terrain(level.dimension(), net.minecraft.world.level.ChunkPos.asLong(cx, cx)) != null,
                    "The terrain fingerprint of a new chunk must be recorded after its carvers stage");
            if (Optimization.PARALLEL_STAGES.blockReason() == null) {
                assertTrue(helper, Optimization.PARALLEL_STAGES.isHookSeen(), "The parallel-stage hook must have run");
            }
        });
    }

    // ------------------------------------------------------------------ lag analyzer

    public static void lagAnalysisSeesEntitiesAndBlockEntities(GameTestHelper helper) {
        // The 1.20.1 test world keeps the mobs of the pre-generated chunks: they would push the hopper out of the top 10 types.
        ServerLevel level = helper.getLevel();
        GameRules.BooleanValue spawning = level.getGameRules().getRule(GameRules.RULE_DOMOBSPAWNING);
        boolean spawned = spawning.get();
        spawning.set(false, level.getServer());
        java.util.List<net.minecraft.world.entity.Entity> others = new java.util.ArrayList<>();
        level.getAllEntities().forEach(e -> { if (!(e instanceof ServerPlayer)) others.add(e); });
        others.forEach(net.minecraft.world.entity.Entity::discard);
        helper.setBlock(new BlockPos(1, 1, 1), Blocks.HOPPER);
        // 11 pigs, each costlier than the hopper: they used to fill the 10 costliest sources and hide every block entity
        java.util.List<net.minecraft.world.entity.Entity> pigs = new java.util.ArrayList<>();
        for (int i = 0; i < 11; i++) pigs.add(helper.spawn(EntityType.PIG, new BlockPos(2, 1, 2)));
        suggestionPicksTheRightException(helper);
        LagCapture.reset(); // a slow world generation tick may have started a 30 s automatic analysis
        boolean started = LagCapture.start(1, null, false);
        assertTrue(helper, started, "The analysis must start");
        // Another mod's ticker may have no position: finishing the analysis used to crash the server (NPE in finish).
        LagCapture.blockEntity(helper.getLevel(), new net.minecraft.world.level.block.entity.TickingBlockEntity() {
            public void tick() {}
            public boolean isRemoved() { return false; }
            public BlockPos getPos() { return null; }
            public String getType() { return "polycore:no_position"; }
        }, 1_000_000L);
        helper.succeedWhen(() -> {
            // 5 ms per tick on the pig (the test server runs ticks back to back): the analysis suggests excluding it from the Guard
            if (LagCapture.running()) for (net.minecraft.world.entity.Entity pig : pigs) LagCapture.entity(pig, 5_000_000L);
            // The test's own analysis: an automatic one may start right after it and replace last() 30 s later.
            CompoundTag last = LagCapture.last();
            assertTrue(helper, last != null && last.contains("auto") && !last.getBoolean("auto"), "Analysis still running");
            assertTrue(helper, last.getInt("ticks") > 0, "The analysis must have measured ticks");
            String types = last.getList("types", 10).toString();
            assertTrue(helper, types.contains("minecraft:pig"), "Entity hook missing, types: " + types);
            assertTrue(helper, types.contains("minecraft:hopper"), "Block entity hook missing, types: " + types);
            assertTrue(helper, last.getList("top", 10).toString().contains("minecraft:hopper"), "Entities hid the hopper, top: " + last.get("top"));
            // One hopper, one source: a second hook on the same block entity (the old Level loop wrap) would list it twice.
            // Counted at its own position: the kept test world may still hold the hoppers of earlier runs.
            BlockPos hp = helper.absolutePos(new BlockPos(1, 1, 1));
            long hoppers = last.getList("top", 10).stream().map(t -> (CompoundTag) t).filter(t -> t.getString("type").equals("minecraft:hopper")
                    && t.getInt("x") == hp.getX() && t.getInt("y") == hp.getY() && t.getInt("z") == hp.getZ()).count();
            assertTrue(helper, hoppers == 1, "The hopper must be listed once, top: " + last.get("top"));
            assertTrue(helper, sectionMs(last, "Entities") > 0, "Entity tick time not measured (ServerLevelMixin)");
            assertTrue(helper, sectionMs(last, "Block entities") > 0, "Block entity tick time not measured (ServerLevelMixin)");
            assertTrue(helper, sectionMs(last, "Chunk loading & saving") > 0, "Chunk tick time not measured (ServerLevelMixin)");
            assertTrue(helper, com.polycore.lag.LagMonitor.tps() > 0, "TPS must be measured");
            String command = last.getCompound("suggest").getString("command");
            assertTrue(helper, command.equals("/polycore exception guard add minecraft:pig"), "Wrong suggestion: " + last.get("suggest") + " types " + last.get("types"));
            assertFalse(helper, PolyConfig.get().guardExclusions.contains("minecraft:pig"), "A suggestion must never be applied by itself");
            spawning.set(spawned, level.getServer());
        });
    }

    private static void suggestionPicksTheRightException(GameTestHelper helper) {
        java.util.Map<String, long[]> types = java.util.Map.of("E|othermod:golem", new long[] {80_000_000L, 1}, "B|minecraft:hopper", new long[] {20_000_000L, 1});
        double perTick = 20e6; // 20 ticks
        // Even when othermod also turns an optimization off: only the Guard exception, never "conflicts add".
        String[] t = LagCapture.suggestion(types, 100_000_000L, perTick, java.util.List.of());
        assertTrue(helper, t != null && t[0].equals("/polycore exception guard add othermod:golem"), "Entity type: " + (t == null ? null : t[0]));
        t = LagCapture.suggestion(types, 100_000_000L, perTick, java.util.List.of("othermod"));
        assertTrue(helper, t == null, "Already excluded: " + (t == null ? null : t[0]));
        // Block entities only: the Guard cannot help, no suggestion
        t = LagCapture.suggestion(java.util.Map.of("B|othermod:pipe", new long[] {80_000_000L, 1}), 100_000_000L, perTick, java.util.List.of());
        assertTrue(helper, t == null, "Block entities: " + (t == null ? null : t[0]));
        // Under 2 ms per tick: not worth an exception
        t = LagCapture.suggestion(types, 1_000_000L, perTick * 50, java.util.List.of());
        assertTrue(helper, t == null, "Too small: " + (t == null ? null : t[0]));
    }

    // ------------------------------------------------------------------ TPS Guard

    public static void guardStepsUpAndBackDown(GameTestHelper helper) {
        PolyConfig.Data c = PolyConfig.get();
        boolean enabled = c.guardEnabled, items = c.guardItemMerge, ai = c.guardMobAi, spawn = c.guardSpawnLimit, sim = c.guardSimDistance;
        int threshold = c.guardThresholdMs;
        MinecraftServer server = helper.getLevel().getServer();
        try {
            c.guardEnabled = c.guardItemMerge = c.guardMobAi = c.guardSpawnLimit = true;
            c.guardSimDistance = false;
            c.guardThresholdMs = 45;
            TpsGuard.reset(server);
            int normalCap = MobCategory.MONSTER.getMaxInstancesPerChunk();
            long t = 1_000_000L;
            TpsGuard.update(server, 10, t);
            assertTrue(helper, TpsGuard.level() == 0, "The Guard must stay idle while the server is fine");
            TpsGuard.update(server, 60, t += 1000);
            assertTrue(helper, TpsGuard.level() == 1 && TpsGuard.itemMergeActive() && !TpsGuard.mobAiActive(),
                    "Lag must turn on the least visible measure only");
            TpsGuard.update(server, 60, t += 5000);
            assertTrue(helper, TpsGuard.level() == 1, "One more measure every 10 s, not sooner");
            TpsGuard.update(server, 60, t += 5000);
            assertTrue(helper, TpsGuard.level() == 2 && TpsGuard.mobAiActive(), "Still lagging after 10 s: the next measure");
            TpsGuard.update(server, 60, t += 10000);
            assertTrue(helper, MobCategory.MONSTER.getMaxInstancesPerChunk() == Math.max(1, normalCap * c.guardSpawnPercent / 100),
                    "The spawn limit must lower the mob caps");
            c.guardMobAi = false;
            TpsGuard.refresh();
            assertFalse(helper, TpsGuard.mobAiActive(), "A measure switched off must stop at once");
            TpsGuard.update(server, 10, t += 1000);
            TpsGuard.update(server, 10, t += 30000);
            assertTrue(helper, TpsGuard.level() == 1, "After 30 s of calm, one measure less");
            TpsGuard.update(server, 10, t += 30000);
            assertTrue(helper, TpsGuard.level() == 0 && !TpsGuard.itemMergeActive(), "Back to normal");
            assertTrue(helper, MobCategory.MONSTER.getMaxInstancesPerChunk() == normalCap, "Mob caps must be restored");
        } finally {
            c.guardEnabled = enabled;
            c.guardItemMerge = items;
            c.guardMobAi = ai;
            c.guardSpawnLimit = spawn;
            c.guardSimDistance = sim;
            c.guardThresholdMs = threshold;
            TpsGuard.reset(server);
        }
        helper.succeed();
    }

    public static void guardNeverSlowsProtectedMobs(GameTestHelper helper) {
        Pig pig = helper.spawn(EntityType.PIG, new BlockPos(1, 1, 1));
        Pig named = helper.spawn(EntityType.PIG, new BlockPos(2, 1, 2));
        named.setCustomName(new TextComponent("Bob"));
        Villager villager = helper.spawn(EntityType.VILLAGER, new BlockPos(3, 1, 3));
        assertTrue(helper, pig instanceof com.polycore.guard.GuardedMob, "The mob AI mixin must be applied");
        // No player on the game test server: every mob counts as far.
        assertTrue(helper, TpsGuard.aiInterval(pig) > 1, "A far pig must be slowed (players " + pig.getLevel().players().size() + ", hurt " + pig.hurtTime + ", target " + pig.getTarget() + ", passenger " + pig.isPassenger() + ", leashed " + pig.isLeashed() + ")");
        assertTrue(helper, TpsGuard.aiInterval(named) == 1, "Named mobs are never slowed");
        assertTrue(helper, TpsGuard.aiInterval(villager) == 1, "Villagers are never slowed");
        helper.succeed();
    }

    /** guardExclusions under a forced Guard: listed mobs keep their full AI, listed items keep vanilla merging. */
    public static void guardExclusionsLeaveListedAlone(GameTestHelper helper) {
        assertTrue(helper, TpsGuard.matches(new net.minecraft.resources.ResourceLocation("create:belt"), java.util.List.of("create")), "A mod ID matches all its IDs");
        assertFalse(helper, TpsGuard.matches(new net.minecraft.resources.ResourceLocation("minecraft:zombie_villager"), java.util.List.of("minecraft:zombie")),
                "A full ID matches that ID only");
        PolyConfig.Data c = PolyConfig.get();
        boolean enabled = c.guardEnabled, items = c.guardItemMerge, ai = c.guardMobAi, spawn = c.guardSpawnLimit, sim = c.guardSimDistance;
        int threshold = c.guardThresholdMs, aiDistance = c.guardMobAiDistance;
        java.util.List<String> keep = c.guardExclusions;
        MinecraftServer server = helper.getLevel().getServer();
        Runnable restore = () -> {
            c.guardEnabled = enabled;
            c.guardItemMerge = items;
            c.guardMobAi = ai;
            c.guardSpawnLimit = spawn;
            c.guardSimDistance = sim;
            c.guardThresholdMs = threshold;
            c.guardMobAiDistance = aiDistance;
            c.guardExclusions = keep;
            TpsGuard.reset(server);
        };
        java.util.List<net.minecraft.world.entity.item.ItemEntity> drops = new java.util.ArrayList<>();
        try {
            c.guardEnabled = c.guardItemMerge = c.guardMobAi = true;
            c.guardSpawnLimit = c.guardSimDistance = false;
            c.guardThresholdMs = 45;
            // Mock players of other tests stay in the level and may stand near this structure: "far" = over 1 block.
            c.guardMobAiDistance = 1;
            c.guardExclusions = java.util.List.of();
            TpsGuard.reset(server);
            TpsGuard.update(server, 60, 1_000_000L);
            TpsGuard.update(server, 60, 1_010_000L);
            assertTrue(helper, TpsGuard.itemMergeActive() && TpsGuard.mobAiActive(), "Guard forced: item merging and far mob AI");
            net.minecraft.world.entity.monster.Zombie zombie = helper.spawn(EntityType.ZOMBIE, new BlockPos(1, 1, 1));
            Pig pig = helper.spawn(EntityType.PIG, new BlockPos(3, 1, 1));
            assertTrue(helper, TpsGuard.aiInterval(zombie) > 1, "Without exceptions a far zombie is slowed");
            c.guardExclusions = PolyConfig.cleanList(java.util.List.of("Minecraft:Zombie", "minecraft:stone"), false);
            assertTrue(helper, TpsGuard.aiInterval(zombie) == 1, "A zombie excluded by minecraft:zombie keeps its full AI");
            assertTrue(helper, TpsGuard.aiInterval(pig) > 1, "A pig not excluded is still slowed");
            // The zombie keeps its full AI and could pick up the items: the mobs were only needed above.
            zombie.discard();
            pig.discard();
            // 1.5 blocks apart: vanilla never merges them, the Guard's 2 blocks does unless the item is excluded.
            // Inside the 3-block structure: outside it they can fall or be cleared by a neighbouring test.
            drops.add(helper.spawnItem(net.minecraft.world.item.Items.STONE, 0.5f, 1f, 2.5f));
            drops.add(helper.spawnItem(net.minecraft.world.item.Items.STONE, 2.0f, 1f, 2.5f));
            // Not z 0: this test framework's structure block under (0, 0) would leave the two items at two heights.
            drops.add(helper.spawnItem(net.minecraft.world.item.Items.DIRT, 0.5f, 1f, 1.5f));
            drops.add(helper.spawnItem(net.minecraft.world.item.Items.DIRT, 2.0f, 1f, 1.5f));
        } catch (RuntimeException e) {
            restore.run();
            throw e;
        }
        helper.succeedWhen(() -> {
            // Kept by reference: the test structure is only 3 blocks wide.
            int stones = 0, dirts = 0;
            for (net.minecraft.world.entity.item.ItemEntity it : drops) {
                if (it.isRemoved()) continue;
                if (it.getItem().is(net.minecraft.world.item.Items.STONE)) stones++;
                if (it.getItem().is(net.minecraft.world.item.Items.DIRT) && it.getItem().getCount() == 2) dirts++;
            }
            assertTrue(helper, TpsGuard.itemMergeActive(), "The Guard must still merge items");
            assertTrue(helper, dirts == 1, "Two dirt items 1.5 blocks apart merge under the Guard " + drops.stream()
                    .filter(d -> d.getItem().is(net.minecraft.world.item.Items.DIRT) || d.isRemoved())
                    .map(d -> (d.isRemoved() ? "removed " : "") + d.getItem().getCount() + "@" + helper.relativePos(d.blockPosition()) + " age " + d.getAge())
                    .toList());
            assertTrue(helper, stones == 2, "Two excluded stone items must not merge (" + stones + " left)");
            restore.run();
        });
    }

    // ------------------------------------------------------------------ background structure search

    /**
     * /locate searches run off the server thread, give vanilla's result (structure and biome) and hand it back on the
     * server thread; the command goes through the hook. Rule 2: a single background thread.
     */
    public static void locateSearchesOffThread(GameTestHelper helper) {
        var level = helper.getLevel();
        var server = level.getServer();
        withStructures(server);
        net.minecraft.core.BlockPos from = FAR;
        var structures = level.registryAccess().registryOrThrow(net.minecraft.core.Registry.CONFIGURED_STRUCTURE_FEATURE_REGISTRY)
                .getTag(net.minecraft.tags.ConfiguredStructureTags.VILLAGE).orElseThrow();
        Thread serverThread = Thread.currentThread();
        // Vanilla, on the server thread, first.
        var vanilla = level.getChunkSource().getGenerator().findNearestMapFeature(level, structures, from, 100, false);
        var vanillaBiome = level.findNearestBiome(b -> true, from, 6400, 8);
        java.util.concurrent.atomic.AtomicReference<String> structure = new java.util.concurrent.atomic.AtomicReference<>();
        java.util.concurrent.atomic.AtomicReference<String> biome = new java.util.concurrent.atomic.AtomicReference<>();
        assertTrue(helper, vanilla != null, "The test world must have villages to compare against");
        assertTrue(helper, com.polycore.locate.AsyncLocate.active(com.polycore.util.Conflicts.Feature.LOCATE_COMMAND),
                "Background search must be on: " + Optimization.ASYNC_LOCATE.blockReason());
        java.util.concurrent.atomic.AtomicReference<Thread> searchedOn = new java.util.concurrent.atomic.AtomicReference<>();
        com.polycore.locate.AsyncLocate.run(server, () -> {
            searchedOn.set(Thread.currentThread());
            return level.getChunkSource().getGenerator().findNearestMapFeature(level, structures, from, 100, false);
        }, (found, took) -> structure.set(Thread.currentThread() != serverThread ? "callback off the server thread"
                : java.util.Objects.equals(pos(found), pos(vanilla)) ? "ok" : "found " + pos(found) + ", vanilla " + pos(vanilla)));
        com.polycore.locate.AsyncLocate.run(server, () -> level.findNearestBiome(b -> true, from, 6400, 8),
                (found, took) -> biome.set(java.util.Objects.equals(pos(found), pos(vanillaBiome)) ? "ok"
                        : "found " + pos(found) + ", vanilla " + pos(vanillaBiome)));
        try {
            int r = server.getCommands().getDispatcher().execute("locate #minecraft:village",
                    server.createCommandSourceStack().withSuppressedOutput().withPosition(net.minecraft.world.phys.Vec3.atCenterOf(from)));
            assertTrue(helper, r == 0, "The command must hand the search to the background (0), got " + r);
            // 1.18.2: biomes have their own command
            int rb = server.getCommands().getDispatcher().execute("locatebiome minecraft:plains",
                    server.createCommandSourceStack().withSuppressedOutput().withPosition(net.minecraft.world.phys.Vec3.atCenterOf(from)));
            assertTrue(helper, rb == 0, "/locatebiome must hand the search to the background (0), got " + rb);
        } catch (com.mojang.brigadier.exceptions.CommandSyntaxException e) {
            throw new IllegalStateException(e);
        }
        Polycore.LOGGER.info("[Polycore] Background search test: vanilla village {}, biome {}", pos(vanilla), pos(vanillaBiome));
        helper.succeedWhen(() -> {
            assertTrue(helper, structure.get() != null && biome.get() != null, "still searching");
            assertTrue(helper, searchedOn.get() != serverThread, "The search ran on the server thread");
            assertTrue(helper, "ok".equals(structure.get()), "Structure: " + structure.get());
            assertTrue(helper, "ok".equals(biome.get()), "Biome: " + biome.get());
        });
    }

    /**
     * A search still running when its server stops may wait forever for a chunk nobody serves: it is abandoned, the next
     * search runs, the abandoned one looks no further, hands nothing back, and no map target is kept. Runs alone in its
     * batch, as it stops the search thread the other tests use.
     */
    public static void locateSearchesStopWithServer(GameTestHelper helper) {
        var level = helper.getLevel();
        var server = level.getServer();
        var structure = level.registryAccess().registryOrThrow(net.minecraft.core.Registry.CONFIGURED_STRUCTURE_FEATURE_REGISTRY).iterator().next();
        // Stands for that chunk request.
        var chunk = new java.util.concurrent.CompletableFuture<String>();
        var stuck = new java.util.concurrent.atomic.AtomicReference<Thread>();
        var ended = new java.util.concurrent.atomic.AtomicBoolean();
        var late = new java.util.concurrent.atomic.AtomicBoolean();
        var undone = new java.util.concurrent.atomic.AtomicInteger();
        var next = new java.util.concurrent.atomic.AtomicBoolean();
        int id = Integer.MAX_VALUE; // no real map has it
        ItemStack original = new ItemStack(Items.FILLED_MAP);
        original.getOrCreateTag().putInt("map", id);
        net.minecraft.world.level.saveddata.maps.MapItemSavedData.addTargetDecoration(original, BlockPos.ZERO, "+",
                net.minecraft.world.level.saveddata.maps.MapDecoration.Type.RED_X);
        com.polycore.locate.AsyncLocate.filled(original);
        com.polycore.locate.AsyncLocate.run(server, () -> {
            stuck.set(Thread.currentThread());
            String found = chunk.join();
            try {
                level.structureFeatureManager().checkStructurePresence(net.minecraft.world.level.ChunkPos.ZERO, structure, false);
            } catch (java.util.concurrent.CancellationException e) {
                ended.set(true);
            }
            return found;
        }, (found, took) -> late.set(true), undone::incrementAndGet);
        helper.startSequence()
                .thenWaitUntil(() -> assertTrue(helper, stuck.get() != null, "The first search has not started"))
                .thenExecute(() -> {
                    assertTrue(helper, com.polycore.locate.AsyncLocate.hasTarget(carriedMap(id)), "A copy must get its target");
                    com.polycore.locate.AsyncLocate.stop();
                    assertTrue(helper, undone.get() == 1, "The dropped search was not undone");
                    assertFalse(helper, com.polycore.locate.AsyncLocate.hasTarget(carriedMap(id)), "A map target was kept");
                    com.polycore.locate.AsyncLocate.run(server, () -> "found", (found, took) -> next.set(true),
                            () -> undone.addAndGet(10));
                })
                .thenWaitUntil(() -> assertTrue(helper, next.get(), "The next search waits behind the abandoned one"))
                .thenExecute(() -> chunk.complete("too late"))
                .thenWaitUntil(() -> assertFalse(helper, stuck.get().isAlive(), "The abandoned search has not ended"))
                // Its thread is gone, so anything it handed to the server is queued: a few ticks run it.
                .thenExecuteAfter(10, () -> {
                    assertTrue(helper, ended.get(), "The abandoned search went on looking");
                    assertFalse(helper, late.get(), "The abandoned search handed back its result");
                    com.polycore.locate.AsyncLocate.stop();
                    assertTrue(helper, undone.get() == 1, "A search was undone twice, or after its result");
                    droppedMapGoesAway(helper);
                })
                .thenSucceed();
    }

    /** A treasure map still searched when the server stops goes away, as when nothing is found: no map stays blank for good. */
    private static void droppedMapGoesAway(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        var function = net.minecraft.world.level.storage.loot.functions.ExplorationMapFunction.makeExplorationMap()
                .setDestination(net.minecraft.tags.ConfiguredStructureTags.VILLAGE).setSkipKnownStructures(false).build();
        var chest = new LootContext.Builder(level).withParameter(LootContextParams.ORIGIN, net.minecraft.world.phys.Vec3.atCenterOf(FAR))
                .create(LootContextParamSets.CHEST);
        ItemStack map = function.apply(new ItemStack(Items.MAP), chest);
        assertTrue(helper, net.minecraft.world.item.MapItem.getMapId(map) != null, "The map must get its id at once");
        Villager trader = EntityType.VILLAGER.create(level);
        trader.setPos(net.minecraft.world.phys.Vec3.atCenterOf(FAR));
        ItemStack sold = villageTreasureTrade().getOffer(trader, level.getRandom()).getResult();
        com.polycore.locate.AsyncLocate.stop();
        assertTrue(helper, map.isEmpty() && sold.isEmpty(), "A map whose search was dropped stays blank");
    }

    /** A map with this id and no target, once carried. */
    private static ItemStack carriedMap(int id) {
        ItemStack map = new ItemStack(Items.FILLED_MAP);
        map.getOrCreateTag().putInt("map", id);
        com.polycore.locate.AsyncLocate.patchCopy(map);
        return map;
    }

    /**
     * A background search and the server thread write to the same structure check at once: every entry must be kept.
     * On vanilla's plain tables, entries get lost or the server thread loops forever.
     */
    public static void structureCheckSharedByTwoThreads(GameTestHelper helper) {
        var level = helper.getLevel();
        var manager = level.structureFeatureManager();
        var structure = level.registryAccess().registryOrThrow(net.minecraft.core.Registry.CONFIGURED_STRUCTURE_FEATURE_REGISTRY).iterator().next();
        var pieces = new net.minecraft.world.level.levelgen.structure.pieces.PiecesContainer(java.util.List.of(
                new net.minecraft.world.level.levelgen.structure.DesertPyramidPiece(new java.util.Random(0), 0, 0)));
        int chunks = 100_000;
        int far = 1_000_000; // chunks no other test reaches
        java.util.function.IntConsumer fill = z -> {
            for (int x = 0; x < chunks; x++) {
                manager.addReference(new net.minecraft.world.level.levelgen.structure.StructureStart(structure,
                        new net.minecraft.world.level.ChunkPos(far + x, z), 0, pieces));
            }
        };
        var background = java.util.concurrent.CompletableFuture.runAsync(() -> fill.accept(1));
        fill.accept(0);
        background.orTimeout(30, java.util.concurrent.TimeUnit.SECONDS).join();
        for (int z = 0; z < 2; z++) {
            for (int x = 0; x < chunks; x++) {
                var found = manager.checkStructurePresence(new net.minecraft.world.level.ChunkPos(far + x, z), structure, false);
                assertTrue(helper, found == net.minecraft.world.level.levelgen.structure.StructureCheckResult.START_PRESENT,
                        "Structure lost at chunk " + x + " of thread " + z + ": " + found);
            }
        }
        helper.succeed();
    }

    private static Object pos(com.mojang.datafixers.util.Pair<net.minecraft.core.BlockPos, ?> p) {
        return p == null ? null : p.getFirst();
    }

    /** Far from the test grid: the structures found there never reach a test area. */
    private static final BlockPos FAR = new BlockPos(40_000, 64, 40_000);

    /**
     * The game test world (classic flat: plains, villages and strongholds) is made without structures, so every search
     * finds nothing. i_locate, the last batch, turns them on to compare real villages and strongholds, and leaves them on.
     */
    private static void withStructures(MinecraftServer server) {
        var data = server.getWorldData();
        if (!data.worldGenSettings().generateFeatures()) ((com.polycore.mixin.PrimaryLevelDataAccessor) (Object) data)
                .polycore$setWorldGenSettings(data.worldGenSettings().withFeaturesToggled());
    }

    /** A vanilla reference: the background search off for this call (the setting is read live). */
    private static <T> T vanilla(java.util.function.Supplier<T> call) {
        boolean before = PolyConfig.get().asyncLocateEnabled;
        PolyConfig.get().asyncLocateEnabled = false;
        try {
            return call.get();
        } finally {
            PolyConfig.get().asyncLocateEnabled = before;
        }
    }

    /**
     * Treasure maps of chests and of cartographers get their id at once and their content after the background search:
     * then the very map vanilla makes (center, scale, biome preview, target decoration).
     */
    public static void explorationMapsMatchVanilla(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        withStructures(level.getServer());
        var function = net.minecraft.world.level.storage.loot.functions.ExplorationMapFunction.makeExplorationMap()
                .setDestination(net.minecraft.tags.ConfiguredStructureTags.VILLAGE)
                .setMapDecoration(net.minecraft.world.level.saveddata.maps.MapDecoration.Type.RED_X).setZoom((byte) 1)
                .setSkipKnownStructures(false).build();
        var chest = new LootContext.Builder(level).withParameter(LootContextParams.ORIGIN, net.minecraft.world.phys.Vec3.atCenterOf(FAR))
                .create(LootContextParamSets.CHEST);
        ItemStack reference = vanilla(() -> function.apply(new ItemStack(Items.MAP), chest));
        assertTrue(helper, com.polycore.locate.AsyncLocate.hasTarget(reference), "The test world must have villages for the map to point to");
        ItemStack fromChest = function.apply(new ItemStack(Items.MAP), chest);
        // Cartographer: vanilla's trade (VillagerTrades.TreasureMapForEmeralds) aimed at villages, as the flat
        // test world has no monument nor mansion. It skips known structures, so its reference is vanilla's chest function
        // with the trade's zoom and radius, run before it without skipping (that marks nothing). The test world is kept
        // between runs and the trade marks its village as known: a new place each run, far from the earlier ones.
        var tradeAt = net.minecraft.world.phys.Vec3.atCenterOf(FAR.offset(level.getRandom().nextInt(1_000_000), 0, level.getRandom().nextInt(1_000_000)));
        Villager trader = EntityType.VILLAGER.create(level); // never added to the world: getOffer only reads its place
        trader.setPos(tradeAt);
        var tradeFunction = net.minecraft.world.level.storage.loot.functions.ExplorationMapFunction.makeExplorationMap()
                .setDestination(net.minecraft.tags.ConfiguredStructureTags.VILLAGE)
                .setMapDecoration(net.minecraft.world.level.saveddata.maps.MapDecoration.Type.RED_X).setZoom((byte) 2)
                .setSearchRadius(100).setSkipKnownStructures(false).build();
        var atTrader = new LootContext.Builder(level).withParameter(LootContextParams.ORIGIN, tradeAt)
                .create(LootContextParamSets.CHEST);
        ItemStack tradeReference = vanilla(() -> tradeFunction.apply(new ItemStack(Items.MAP), atTrader));
        assertTrue(helper, com.polycore.locate.AsyncLocate.hasTarget(tradeReference), "No village near the cartographer test place " + tradeAt);
        var offer = villageTreasureTrade().getOffer(trader, level.getRandom());
        assertTrue(helper, offer != null, "The cartographer must offer its map at once");
        ItemStack fromTrade = offer.getResult();
        for (ItemStack map : new ItemStack[] {fromChest, fromTrade}) {
            assertTrue(helper, net.minecraft.world.item.MapItem.getMapId(map) != null && !com.polycore.locate.AsyncLocate.hasTarget(map),
                    "The map must get its id at once and its target only after the background search");
        }
        helper.succeedWhen(() -> {
            assertTrue(helper, com.polycore.locate.AsyncLocate.hasTarget(fromChest) && com.polycore.locate.AsyncLocate.hasTarget(fromTrade), "still searching");
            assertTrue(helper, sameMap(level, reference, fromChest), "The chest map differs from vanilla's");
            assertTrue(helper, sameMap(level, tradeReference, fromTrade), "The cartographer map differs from vanilla's");
            assertTrue(helper, fromTrade.getHoverName().equals(new net.minecraft.network.chat.TranslatableComponent("filled_map.monument")), "The cartographer map lost its name");
        });
    }

    /** Vanilla's cartographer treasure map trade, aimed at villages (its class is package-private). */
    private static net.minecraft.world.entity.npc.VillagerTrades.ItemListing villageTreasureTrade() {
        var monument = net.minecraft.world.entity.npc.VillagerTrades.TRADES
                .get(net.minecraft.world.entity.npc.VillagerProfession.CARTOGRAPHER).get(2)[1];
        try {
            var make = monument.getClass().getDeclaredConstructor(int.class, net.minecraft.tags.TagKey.class, String.class,
                    net.minecraft.world.level.saveddata.maps.MapDecoration.Type.class, int.class, int.class);
            make.setAccessible(true);
            return (net.minecraft.world.entity.npc.VillagerTrades.ItemListing) make.newInstance(13, net.minecraft.tags.ConfiguredStructureTags.VILLAGE,
                    "filled_map.monument", net.minecraft.world.level.saveddata.maps.MapDecoration.Type.RED_X, 12, 5);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException("Cartographer treasure map trade not found", e);
        }
    }

    private static boolean sameMap(ServerLevel level, ItemStack a, ItemStack b) {
        var da = net.minecraft.world.item.MapItem.getSavedData(a, level);
        var db = net.minecraft.world.item.MapItem.getSavedData(b, level);
        return da != null && db != null && da.x == db.x && da.z == db.z && da.scale == db.scale
                && da.dimension == db.dimension && java.util.Arrays.equals(da.colors, db.colors)
                && java.util.Objects.equals(a.getTag().get("Decorations"), b.getTag().get("Decorations"))
                && a.getTag().getCompound("display").getInt("MapColor") == b.getTag().getCompound("display").getInt("MapColor");
    }

    /** An eye of ender flies only once its background search ends, from where it was thrown, to vanilla's stronghold. */
    public static void enderEyeMatchesVanilla(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        withStructures(level.getServer());
        ServerPlayer player = joinedMockPlayer(helper); // no makeMockServerPlayerInLevel in 1.18.2
        // Placed at the world spawn, whose chunks may unload: an eye saved and loaded again loses its target.
        player.moveTo(helper.absoluteVec(new net.minecraft.world.phys.Vec3(1.5, 1, 1.5)));
        player.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, new ItemStack(Items.ENDER_EYE, 4));
        BlockPos found = level.findNearestMapFeature(net.minecraft.tags.ConfiguredStructureTags.EYE_OF_ENDER_LOCATED, player.blockPosition(), 100, false);
        assertTrue(helper, found != null, "The test world must have strongholds");
        EyeOfEnder expected = new EyeOfEnder(level, player.getX(), player.getY(0.5), player.getZ());
        expected.signalTo(found);
        var target = eyeTarget(expected);
        var around = player.getBoundingBox().inflate(32);
        Items.ENDER_EYE.use(level, player, net.minecraft.world.InteractionHand.MAIN_HAND);
        assertTrue(helper, level.getEntitiesOfClass(EyeOfEnder.class, around).isEmpty(), "The eye must fly only once its search ends");
        helper.succeedWhen(() -> {
            var eyes = level.getEntitiesOfClass(EyeOfEnder.class, around);
            assertTrue(helper, !eyes.isEmpty(), "still searching");
            var flies = eyeTarget(eyes.get(0));
            assertTrue(helper, target.equals(flies), "The eye flies to " + flies + ", vanilla's to " + target);
            // The next batch may reuse this place: a player left here would count as near its mobs (guardneverslowsprotectedmobs).
            level.getServer().getPlayerList().remove(player);
        });
    }

    private static net.minecraft.world.phys.Vec3 eyeTarget(EyeOfEnder eye) {
        var a = (com.polycore.mixin.EyeOfEnderAccessor) eye;
        return new net.minecraft.world.phys.Vec3(a.polycore$tx(), a.polycore$ty(), a.polycore$tz());
    }

    /**
     * A dolphin fed a fish searches in the background and ends as vanilla's: the same treasure, or (no ocean in the
     * flat test world, so no ruin nor wreck) it gives up.
     */
    public static void dolphinSearchMatchesVanilla(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        withStructures(level.getServer());
        Dolphin dolphin = helper.spawn(EntityType.DOLPHIN, new BlockPos(1, 1, 1));
        BlockPos found = level.findNearestMapFeature(net.minecraft.tags.ConfiguredStructureTags.DOLPHIN_LOCATED, dolphin.blockPosition(), 50, false);
        long before = com.polycore.locate.AsyncLocate.backgroundSearches();
        // The self-test mod takes this path (conflictsseeothermodsonly): set it aside here to test Polycore's search.
        PolyConfig.Data cfg = PolyConfig.get();
        java.util.List<String> keepIgnored = cfg.conflictIgnoredMods;
        cfg.conflictIgnoredMods = java.util.List.of("polycore-selftest");
        com.polycore.util.Conflicts.rescan();
        dolphin.setGotFish(true);
        helper.succeedWhen(() -> {
            BlockPos treasure = dolphin.getTreasurePos(); // BlockPos.ZERO until a treasure is found
            assertTrue(helper, found != null ? found.equals(treasure) : !dolphin.gotFish(), "still searching");
            assertTrue(helper, found != null || treasure.equals(BlockPos.ZERO), "The dolphin swims to " + treasure + ", vanilla's to nothing");
            assertTrue(helper, com.polycore.locate.AsyncLocate.backgroundSearches() > before, "The dolphin searched on the server thread");
            cfg.conflictIgnoredMods = keepIgnored;
            com.polycore.util.Conflicts.rescan();
        });
    }

    // ------------------------------------------------------------------ fast aquifers

    /** Overworld terrain with and without the fast aquifers must be identical, blocks and scheduled fluids. */
    public static void fastAquifersMatchVanilla(GameTestHelper helper) {
        java.util.concurrent.atomic.AtomicReference<String> result = new java.util.concurrent.atomic.AtomicReference<>();
        boolean before = PolyConfig.get().fastAquiferEnabled;
        // Off the server thread: the generator asks the server thread for structure data.
        Thread worker = new Thread(() -> {
            try {
                NoiseHarness harness = new NoiseHarness(helper.getLevel(), 8675309L);
                int base = java.util.concurrent.ThreadLocalRandom.current().nextInt(-200_000, 200_000);
                long vanillaNs = 0, fastNs = 0, hashNs = 0;
                int differ = 0;
                for (int n = 0; n < 24; n++) {
                    int cx = base + n * 3, cz = base - n * 7;
                    PolyConfig.get().fastAquiferEnabled = false;
                    long t0 = noiseNanos();
                    long vanilla = NoiseHarness.hash(harness.fill(cx, cz));
                    long t1 = noiseNanos();
                    PolyConfig.get().fastAquiferEnabled = true;
                    net.minecraft.world.level.chunk.ProtoChunk fastChunk = harness.fill(cx, cz);
                    long fast = NoiseHarness.hash(fastChunk);
                    long t2 = noiseNanos();
                    long h0 = System.nanoTime();
                    com.polycore.pregen.ParityHash.hashChunk(fastChunk);
                    hashNs += System.nanoTime() - h0;
                    vanillaNs += t1 - t0;
                    fastNs += t2 - t1;
                    if (vanilla != fast) differ++;
                }
                Polycore.LOGGER.info(String.format(java.util.Locale.ROOT,
                        "[Polycore] Fast aquifers: noise stage %.2f ms -> %.2f ms per chunk (24 chunks, %d differ); terrain fingerprint %.2f ms per chunk",
                        vanillaNs / 24e6, fastNs / 24e6, differ, hashNs / 24e6));
                result.set(differ == 0 ? "ok" : differ + " of 24 chunks differ from vanilla");
            } catch (Throwable t) {
                result.set("error: " + t);
            } finally {
                PolyConfig.get().fastAquiferEnabled = before;
            }
        }, "polycore-aquifer-parity");
        worker.start();
        helper.succeedWhen(() -> {
            String r = result.get();
            assertTrue(helper, r != null, "still generating");
            assertTrue(helper, r.equals("ok"), r);
            assertTrue(helper, Optimization.FAST_AQUIFER.isHookSeen(), "The fast aquifer mixin must be applied");
        });
    }

    private static double sectionMs(CompoundTag analysis, String name) {
        net.minecraft.nbt.ListTag list = analysis.getList("sections", 10);
        for (int i = 0; i < list.size(); i++) if (list.getCompound(i).getString("name").equals(name)) return list.getCompound(i).getDouble("ms");
        return -1;
    }

    private static int wireBytes(CompoundTag tag) {
        try {
            java.io.ByteArrayOutputStream out = new java.io.ByteArrayOutputStream();
            net.minecraft.nbt.NbtIo.write(tag, new java.io.DataOutputStream(out));
            return out.size();
        } catch (java.io.IOException e) {
            return -1;
        }
    }

    private static long noiseNanos() {
        StepProfiler.Stat s = StepProfiler.raw().get("calc:noise");
        return s == null ? 0 : s.totalNanos.sum();
    }

    // ------------------------------------------------------------------ conflicts with other mods

    /** Another mod's change composes with a feature that keeps the original code, unless it replaces it too. */
    private static void compatibleOrBlocking(GameTestHelper helper) {
        // Only the kinds a self-test mixin plays next to a Polycore hook compose (mixin/selftest).
        for (String kind : java.util.List.of("Inject", "WrapOperation", "ModifyExpressionValue", "ModifyReturnValue")) {
            assertFalse(helper, com.polycore.util.Conflicts.blocks(com.polycore.util.Conflicts.Feature.XP_MERGE, kind), kind + " composes");
            assertTrue(helper, com.polycore.util.Conflicts.blocks(com.polycore.util.Conflicts.Feature.FAST_AQUIFER, kind),
                    kind + " on a replaced method still blocks");
        }
        for (String kind : java.util.List.of("Overwrite", "Redirect", "ModifyConstant", "SomethingNew", "Inject(cancellable)", "ModifyArg", "WrapWithCondition")) {
            assertTrue(helper, com.polycore.util.Conflicts.blocks(com.polycore.util.Conflicts.Feature.ITEM_MERGE, kind), kind + " blocks");
        }
        // Another wrap of the supplyAsync call the worldgen pool hands its executor to: blocking, elsewhere in the method not.
        String supply = "Ljava/util/concurrent/CompletableFuture;supplyAsync(Ljava/util/function/Supplier;Ljava/util/concurrent/Executor;)"
                + "Ljava/util/concurrent/CompletableFuture;";
        var pool = com.polycore.util.Conflicts.Feature.WORLDGEN_POOL;
        assertTrue(helper, com.polycore.util.Conflicts.blocks(pool, new com.polycore.util.Conflicts.Hit("buildTerrain", "WrapOperation", supply)),
                "A wrap of the pool's supplyAsync call blocks");
        assertFalse(helper, com.polycore.util.Conflicts.blocks(pool, new com.polycore.util.Conflicts.Hit("buildTerrain", "WrapOperation", "Lx/Y;z()V")),
                "A wrap of another call composes");
        // A synthetic mixin: @Inject, @Redirect, then a cancellable @Inject at a call, each read with its kind and point.
        org.objectweb.asm.tree.ClassNode mixin = new org.objectweb.asm.tree.ClassNode();
        mixin.methods = new java.util.ArrayList<>();
        for (String desc : java.util.List.of("Lorg/spongepowered/asm/mixin/injection/Inject;", "Lorg/spongepowered/asm/mixin/injection/Redirect;",
                "Lorg/spongepowered/asm/mixin/injection/Inject;")) {
            org.objectweb.asm.tree.MethodNode m = new org.objectweb.asm.tree.MethodNode(0, "h" + mixin.methods.size(), "()V", null, null);
            org.objectweb.asm.tree.AnnotationNode a = new org.objectweb.asm.tree.AnnotationNode(desc);
            a.values = new java.util.ArrayList<>(java.util.List.of("method", java.util.List.of("scanForEntities()V")));
            if (mixin.methods.size() == 2) {
                org.objectweb.asm.tree.AnnotationNode at = new org.objectweb.asm.tree.AnnotationNode("Lorg/spongepowered/asm/mixin/injection/At;");
                at.values = new java.util.ArrayList<>(java.util.List.of("value", "INVOKE", "target", supply));
                a.values.addAll(java.util.List.of("at", at, "cancellable", Boolean.TRUE));
            }
            m.visibleAnnotations = new java.util.ArrayList<>(java.util.List.of(a));
            mixin.methods.add(m);
        }
        var hits = com.polycore.util.Conflicts.touched(mixin, "net/minecraft/world/entity/ExperienceOrb", new String[] {"scanForEntities"},
                java.util.function.UnaryOperator.identity());
        assertTrue(helper, hits.equals(java.util.List.of(new com.polycore.util.Conflicts.Hit("scanForEntities", "Inject"),
                new com.polycore.util.Conflicts.Hit("scanForEntities", "Redirect"),
                new com.polycore.util.Conflicts.Hit("scanForEntities", "Inject(cancellable)", supply))), "Each change read with its kind: " + hits);
        assertTrue(helper, com.polycore.util.Conflicts.blocks(com.polycore.util.Conflicts.Feature.XP_MERGE, hits.get(2)),
                "A cancellable @Inject may skip Polycore's hook: blocking");
        assertTrue(helper, com.polycore.util.Conflicts.keepOnHint(com.polycore.util.Conflicts.Feature.FAST_AQUIFER,
                "OtherMod also changes Aquifer.computeSubstance (mixin X, @Inject)").contains("/polycore exception conflicts add othermod (only if you know it is compatible; risky"),
                "The console line says what to type, and that it is risky on replaced code");
    }

    /** Polycore's own mixins never count; the self-test mixin (test runs only) plays another mod. */
    public static void conflictsSeeOtherModsOnly(GameTestHelper helper) {
        assertTrue(helper, com.polycore.util.Conflicts.targetName("computeSubstance").equals("computeSubstance"), "plain name");
        assertTrue(helper, com.polycore.util.Conflicts.targetName("computeSubstance(Lnet/minecraft/world/level/levelgen/DensityFunction$FunctionContext;D)"
                + "Lnet/minecraft/world/level/block/state/BlockState;").equals("computeSubstance"), "name with descriptor");
        assertTrue(helper, com.polycore.util.Conflicts.targetName("Lnet/minecraft/world/entity/Mob;serverAiStep()V").equals("serverAiStep"), "owner-qualified");
        assertTrue(helper, com.polycore.util.Conflicts.modName("clumps.mixins.json").equals("clumps"), "config name");
        assertTrue(helper, com.polycore.util.Conflicts.modName("mixins.other.json").equals("other"), "config name, prefix form");
        // Fabric and Forge 1.20.1 jars bundle the Mojang -> intermediary/SRG table of a production game (polycore-spots.json).
        String mob = com.polycore.util.Conflicts.translated("net/minecraft/world/entity/Mob", "serverAiStep");
        assertTrue(helper, mob != null && mob.matches("net/minecraft/(class_\\d+\\.method_\\d+|world/entity/Mob\\.m_\\d+_)"),
                "The jar must bundle polycore-spots.json with intermediary or SRG names of Mob.serverAiStep, got " + mob);

        // An injection that found nothing leaves its handler uncalled (util/Hooks); every Polycore hook must be in place here.
        org.objectweb.asm.tree.ClassNode t = new org.objectweb.asm.tree.ClassNode();
        t.name = "T";
        org.objectweb.asm.tree.MethodNode m = new org.objectweb.asm.tree.MethodNode(0, "a", "()V", null, null);
        m.instructions.add(new org.objectweb.asm.tree.MethodInsnNode(org.objectweb.asm.Opcodes.INVOKESTATIC, "T", "wrapOperation$zza000$polycore$onX", "()V"));
        t.methods.add(m);
        assertTrue(helper, com.polycore.util.Hooks.uncalled(t, java.util.List.of("onX", "onY")).equals(java.util.List.of("onY")),
                "Only the uncalled handler is reported");
        compatibleOrBlocking(helper);
        com.polycore.util.Conflicts.reasons();
        assertTrue(helper, com.polycore.util.Hooks.missing().isEmpty(), "Every Polycore hook must apply: " + com.polycore.util.Hooks.missing());

        java.util.Map<com.polycore.util.Conflicts.Feature, String> found = com.polycore.util.Conflicts.reasons();
        boolean selfTest = Boolean.getBoolean("polycore.selftest");
        for (com.polycore.util.Conflicts.Feature f : com.polycore.util.Conflicts.Feature.values()) {
            if (selfTest && (f == com.polycore.util.Conflicts.Feature.SIM_DISTANCE || f == com.polycore.util.Conflicts.Feature.DOLPHIN_TREASURE)) continue;
            assertFalse(helper, found.containsKey(f), "Polycore's own mixins must not count as a conflict: " + f + " " + found.get(f));
        }
        if (selfTest) {
            String why = found.get(com.polycore.util.Conflicts.Feature.SIM_DISTANCE);
            assertTrue(helper, why != null && why.contains("polycore-selftest") && why.contains("setSimulationDistance")
                            && why.contains("PlayerListSelfTestMixin"),
                    "Another mod changing PlayerList.setSimulationDistance must be found, got: " + why + "; Mixin reports: "
                            + com.polycore.util.Conflicts.applied("net/minecraft/server/players/PlayerList")
                            + "; ServerLevel: " + com.polycore.util.Conflicts.applied("net/minecraft/server/level/ServerLevel"));
            assertTrue(helper, TpsGuard.Measure.SIM_DISTANCE.blockReason() != null, "The simulation distance measure must be off");
            // A mod changing one search path keeps that path; the other paths and the setting stay Polycore's.
            String dolphin = found.get(com.polycore.util.Conflicts.Feature.DOLPHIN_TREASURE);
            assertTrue(helper, dolphin != null && dolphin.contains("polycore-selftest") && dolphin.contains("DolphinSelfTestMixin"),
                    "Another mod changing the dolphins' treasure search must be found, got: " + dolphin);
            assertFalse(helper, com.polycore.locate.AsyncLocate.active(com.polycore.util.Conflicts.Feature.DOLPHIN_TREASURE),
                    "The dolphins' search is left to the other mod");
            for (var f : java.util.List.of(com.polycore.util.Conflicts.Feature.LOCATE_COMMAND, com.polycore.util.Conflicts.Feature.TREASURE_MAP,
                    com.polycore.util.Conflicts.Feature.TRADE_MAP, com.polycore.util.Conflicts.Feature.ENDER_EYE)) {
                assertTrue(helper, com.polycore.locate.AsyncLocate.active(f), f + " must stay in the background: " + com.polycore.util.Conflicts.reason(f));
            }
            assertTrue(helper, com.polycore.optim.Optimization.ASYNC_LOCATE.blockReason() == null,
                    "One path taken by another mod leaves the setting on: " + com.polycore.optim.Optimization.ASYNC_LOCATE.blockReason());
            java.util.List<String> text = new java.util.ArrayList<>();
            var server = helper.getLevel().getServer();
            var src = server.createCommandSourceStack().withSuppressedOutput();
            text.addAll(com.polycore.util.Conflicts.textSummary());
            try {
                assertTrue(helper, server.getCommands().getDispatcher().execute("polycore conflicts", src) == 1, "/polycore conflicts runs");
            } catch (com.mojang.brigadier.exceptions.CommandSyntaxException e) {
                throw new IllegalStateException(e);
            }
            assertTrue(helper, text.stream().anyMatch(l -> l.contains("Background search: dolphins") && l.contains("polycore-selftest")
                            && l.contains("/polycore exception conflicts add polycore-selftest")),
                    "/polycore conflicts names the mod that took the dolphins' path: " + text);
            assertTrue(helper, TpsGuard.Measure.ITEM_MERGE.blockReason() == null,
                    "A '*' mixin whose injection point is not in the item merging code must not block it: "
                            + TpsGuard.Measure.ITEM_MERGE.blockReason());
            assertTrue(helper, com.polycore.util.Conflicts.applied("net/minecraft/world/entity/item/ItemEntity").contains("ItemEntitySelfTestMixin"),
                    "The '*' self-test mixin must be applied for this check to mean something");
            assertTrue(helper, com.polycore.util.Conflicts.applied("net/minecraft/world/entity/ExperienceOrb").contains("ExperienceOrbSelfTestMixin"),
                    "The compatible self-test mixin must be applied for XP merging staying on to mean something");
            assertTrue(helper, !com.polycore.util.Conflicts.blocked(com.polycore.util.Conflicts.Feature.XP_MERGE),
                    "An @Inject next to Polycore's wrap of ExperienceOrb.scanForEntities must leave XP merging on");
        }
        conflictExceptions(helper, selfTest);
        exceptionCommand(helper);
        if (!selfTest) {
            helper.succeed();
            return;
        }
        // The compatible self-test mixins must really run next to Polycore's hooks (whose handlers are all called:
        // Hooks.missing() above), with item and XP merging and the spawn limit still on.
        net.minecraft.world.entity.MobCategory.MONSTER.getMaxInstancesPerChunk();
        helper.spawnItem(net.minecraft.world.item.Items.STONE, 0.5f, 1f, 0.5f);
        helper.spawnItem(net.minecraft.world.item.Items.STONE, 0.6f, 1f, 0.5f);
        net.minecraft.world.phys.Vec3 at = helper.absoluteVec(new net.minecraft.world.phys.Vec3(0.5, 1, 0.5));
        helper.getLevel().addFreshEntity(new net.minecraft.world.entity.ExperienceOrb(helper.getLevel(), at.x, at.y, at.z, 1));
        helper.succeedWhen(() -> {
            for (String kind : java.util.List.of("Inject", "WrapOperation", "ModifyExpressionValue", "ModifyReturnValue")) {
                assertTrue(helper, com.polycore.util.Hooks.SELF_TEST_RAN.contains(kind), "The @" + kind + " self-test mixin has not run yet");
            }
            for (var f : java.util.List.of(com.polycore.util.Conflicts.Feature.ITEM_MERGE, com.polycore.util.Conflicts.Feature.XP_MERGE,
                    com.polycore.util.Conflicts.Feature.SPAWN_LIMIT)) {
                assertFalse(helper, com.polycore.util.Conflicts.blocked(f), f + " must stay on next to a compatible change: " + com.polycore.util.Conflicts.reason(f));
            }
        });
    }

    /** conflictIgnoredMods / conflictForcedOff in polycore.json, applied again by Conflicts.rescan() (/polycore reload). */
    private static void conflictExceptions(GameTestHelper helper, boolean selfTest) {
        assertTrue(helper, PolyConfig.cleanList(java.util.Arrays.asList(" Create", "create", null, "", "C2ME"), false)
                .equals(java.util.List.of("create", "c2me")), "Mod list cleaned: trimmed, lower case, no blank, no duplicate");
        assertTrue(helper, PolyConfig.cleanList(null, true).isEmpty(), "A missing list reads as empty");
        assertTrue(helper, PolyConfig.cleanList(java.util.List.of("fast_aquifer"), true).equals(java.util.List.of("FAST_AQUIFER")),
                "Feature names read in upper case");
        PolyConfig.Data cfg = PolyConfig.get();
        java.util.List<String> keepIgnored = cfg.conflictIgnoredMods, keepOff = cfg.conflictForcedOff;
        try {
            cfg.conflictIgnoredMods = java.util.List.of("polycore-selftest");
            cfg.conflictForcedOff = java.util.List.of("FAST_AQUIFER");
            java.util.Map<com.polycore.util.Conflicts.Feature, String> now = com.polycore.util.Conflicts.rescan();
            String aquifer = com.polycore.optim.Optimization.FAST_AQUIFER.blockReason();
            assertTrue(helper, aquifer != null && aquifer.contains("off by config"), "conflictForcedOff turns fast aquifers off, got " + aquifer);
            assertTrue(helper, com.polycore.util.Conflicts.aquiferBlocked() && !com.polycore.gen.WorldgenHooks.fastAquifer(),
                    "The aquifer hot path follows the rescan at once");
            if (selfTest) assertTrue(helper, !now.containsKey(com.polycore.util.Conflicts.Feature.SIM_DISTANCE),
                    "An ignored mod no longer turns the simulation distance off: " + now);
            cfg.conflictIgnoredMods = java.util.List.of();
            cfg.conflictForcedOff = java.util.List.of();
            now = com.polycore.util.Conflicts.rescan();
            assertTrue(helper, com.polycore.optim.Optimization.FAST_AQUIFER.blockReason() == null, "Fast aquifers back on once the list is empty");
            assertTrue(helper, !com.polycore.util.Conflicts.aquiferBlocked(), "The aquifer hot path is free again after the rescan");
            if (selfTest) assertTrue(helper, now.containsKey(com.polycore.util.Conflicts.Feature.SIM_DISTANCE),
                    "Without the exception the self-test mod turns the simulation distance off again");
        } finally {
            cfg.conflictIgnoredMods = keepIgnored;
            cfg.conflictForcedOff = keepOff;
            com.polycore.util.Conflicts.rescan();
        }
    }

    /** /polycore exception: add, list then remove, from the console, saved to polycore.json and applied at once. */
    private static void exceptionCommand(GameTestHelper helper) {
        var server = helper.getLevel().getServer();
        var src = server.createCommandSourceStack().withSuppressedOutput();
        var dispatcher = server.getCommands().getDispatcher();
        PolyConfig.Data cfg = PolyConfig.get();
        java.util.List<String> keepOff = cfg.conflictForcedOff, keepGuard = cfg.guardExclusions;
        java.util.function.ToIntFunction<String> run = cmd -> {
            try {
                return dispatcher.execute(cmd, src);
            } catch (com.mojang.brigadier.exceptions.CommandSyntaxException e) {
                throw new IllegalStateException(cmd + ": " + e.getMessage(), e);
            }
        };
        try {
            cfg.conflictForcedOff = java.util.List.of();
            cfg.guardExclusions = java.util.List.of();
            int before = run.applyAsInt("polycore exception forceoff list");
            assertTrue(helper, before == 0, "Empty forceoff list must list 0, got " + before);
            assertTrue(helper, run.applyAsInt("polycore exception forceoff add fast_aquifer") == 1, "forceoff add must succeed");
            assertTrue(helper, run.applyAsInt("polycore exception forceoff list") == 1, "forceoff list must show the added value");
            String aquifer = com.polycore.optim.Optimization.FAST_AQUIFER.blockReason();
            assertTrue(helper, aquifer != null && aquifer.contains("off by config"), "Added by command, applied at once: " + aquifer);
            String saved;
            try {
                saved = java.nio.file.Files.readString(PolyConfig.file());
            } catch (java.io.IOException e) {
                throw new IllegalStateException(e);
            }
            assertTrue(helper, saved.contains("\"FAST_AQUIFER\""), "The command saved polycore.json");
            assertTrue(helper, run.applyAsInt("polycore exception forceoff add FAST_AQUIFER") == 0, "Adding twice must be refused");
            assertTrue(helper, run.applyAsInt("polycore exception forceoff add NOT_A_FEATURE") == 0, "Unknown optimization must be refused");
            assertTrue(helper, run.applyAsInt("polycore exception forceoff remove FAST_AQUIFER") == 1, "forceoff remove must succeed");
            assertTrue(helper, run.applyAsInt("polycore exception forceoff list") == 0, "forceoff list empty after remove");
            assertTrue(helper, com.polycore.optim.Optimization.FAST_AQUIFER.blockReason() == null, "Removed by command, back on at once");
            assertTrue(helper, run.applyAsInt("polycore exception guard add minecraft:villager") == 1, "guard add with an ID must succeed");
            assertTrue(helper, run.applyAsInt("polycore exception guard add Not Valid") == 0, "A guard rule with spaces must be refused");
            assertTrue(helper, run.applyAsInt("polycore exception guard list") == 1, "guard list must show the added ID");
            assertTrue(helper, run.applyAsInt("polycore exception guard remove minecraft:villager") == 1, "guard remove must succeed");
            assertTrue(helper, run.applyAsInt("polycore exception conflicts add some-mod") == 1, "conflicts add must succeed");
            assertTrue(helper, PolyConfig.get().conflictIgnoredMods.contains("some-mod"), "conflicts add stored the mod");
            assertTrue(helper, run.applyAsInt("polycore exception conflicts remove some-mod") == 1, "conflicts remove must succeed");
            // An unreadable polycore.json: never overwritten, settings kept, a copy aside, /polycore reload says so.
            String good = java.nio.file.Files.readString(PolyConfig.file());
            String bad = "{\"conflictForcedOff\": \"FAST_AQUIFER\"";
            PolyConfig.Data inUse = PolyConfig.get();
            java.nio.file.Files.writeString(PolyConfig.file(), bad);
            try {
                assertTrue(helper, run.applyAsInt("polycore reload") == 0, "Reloading an unreadable file must fail");
                assertTrue(helper, PolyConfig.get() == inUse, "The settings in use are kept");
                assertTrue(helper, java.nio.file.Files.readString(PolyConfig.file()).equals(bad), "The unreadable file is left as is");
                assertTrue(helper, java.nio.file.Files.readString(PolyConfig.file().resolveSibling("polycore.json.broken")).equals(bad),
                        "A copy is kept in polycore.json.broken");
            } finally {
                java.nio.file.Files.writeString(PolyConfig.file(), good);
            }
        } catch (java.io.IOException e) {
            throw new IllegalStateException(e);
        } finally {
            PolyConfig.get().conflictForcedOff = keepOff;
            PolyConfig.get().guardExclusions = keepGuard;
            PolyConfig.save();
            com.polycore.util.Conflicts.rescan();
        }
    }

    /** GameTestHelper.assertFalse arrived with Minecraft 1.20. */
    private static void assertFalse(GameTestHelper helper, boolean condition, String message) {
        assertTrue(helper, !condition, message);
    }
}
