# Polycore architecture

Polycore is written so that most of the code does not depend on a mod loader. Supporting Fabric or Forge (and other
Minecraft versions) means adding a thin loader layer, not rewriting the mod.

## Layers

The project has one Gradle module per side: `common/` holds every package below except the loader glue
(compiled alone against vanilla Minecraft, so no loader API can leak in), `neoforge/` holds `com.polycore.neoforge`,
`fabric/` holds `com.polycore.fabric` and `forge/` holds `com.polycore.forge`; each builds `common`'s sources into its
own jar.

```
com.polycore
├── Polycore.java            Loader-independent entry point (init, server ticks, commands)
├── platform/                Platform interface + ServiceLoader lookup (the only loader abstraction)
├── config/                  config/polycore.json, plain Gson (works on every loader)
├── settings/                Editable settings exposed to the menu, chest menu and /polycore set
├── optim/                   Optimization registry (status, toggles)
├── gen/                     Worldgen pool, parallel stages, profiler, mixin logic
├── lag/                     Lag analyzer: tick breakdown, spikes, detailed analysis, alerts
├── guard/                   TPS Guard: measures turned on one at a time while the server lags
├── pregen/                  Pre-generation, benchmark, parity hash, reports
├── network/                 Payload records + handling (vanilla CustomPacketPayload / StreamCodec)
├── command/                 Brigadier command tree (vanilla)
├── menu/                    Chest menu for players without the client mod (vanilla)
├── client/                  Client logic, menu screen, toasts, HUD (vanilla client classes)
├── mixin/                   Mixins (Mojang mappings, MixinExtras)
├── test/                    Game test bodies (PolyTests), registered by each loader
├── selftest/                Client self-test, idle unless -Dpolycore.selftest.client=true
│                            (also captures branding/screenshots/ with -Dpolycore.selftest.gallery)
└── neoforge/                NeoForge-only glue  <-- the only package that imports net.neoforged.*
    ├── PolycoreNeoForge         @Mod entry, forwards events to Polycore
    ├── NeoForgePlatform         Platform implementation
    ├── NeoForgeNetwork          Payload registration
    └── client/                  Key mapping, HUD layer, client command, client ticks
└── fabric/                  Fabric-only glue  <-- the only package that imports net.fabricmc.*
    ├── PolycoreFabric           ModInitializer, forwards Fabric API events to Polycore
    ├── FabricPlatform           Platform implementation
    ├── FabricNetwork            Payload types and server receivers
    └── client/                  Key binding, HUD callback, client command, client receivers
└── forge/                   Forge-only glue  <-- the only package that imports net.minecraftforge.*
    ├── PolycoreForge            @Mod entry, forwards Forge events to Polycore
    ├── ForgePlatform            Platform implementation
    ├── ForgeNetwork             One optional payload channel (vanilla peers may join)
    └── client/                  Key mapping, HUD overlay, client command, client ticks
```

Rule: **nothing outside `com.polycore.neoforge` imports `net.neoforged`**, and the same for `net.fabricmc` /
`com.polycore.fabric` and `net.minecraftforge` / `com.polycore.forge`. Check with:

```
grep -rl "net.neoforged" common neoforge fabric forge --include=*.java | grep -v /com/polycore/neoforge/
grep -rl "net.fabricmc" common neoforge fabric forge --include=*.java | grep -v /com/polycore/fabric/
grep -rl "net.minecraftforge" common neoforge fabric forge --include=*.java | grep -v /com/polycore/forge/
```

### Names at run time (Fabric)

A production Fabric game runs with intermediary names (`class_1308.method_6023`), not Mojang's. The mixins are
remapped by Loom in the jar; `util/Conflicts`, which compares names by itself, reads `polycore-spots.json`: the task
`:fabric:generatePolycoreSpots` writes it from Loom's mappings for every class and method listed in the `Spot` table
(an inherited method takes the names of the class declaring it). Other mods' mixin targets go through their refmap.

### Forge specifics

On this branch (Forge 1.20.2 – 1.20.4) `forge/` is a separate Gradle build (`forge/settings.gradle`, its own wrapper)
with ForgeGradle 6, like the Forge 49 MDK: the production jar runs on SRG names, so the build writes a mixin refmap,
reobfuscates the jar (`reobfJarJar`), declares the mixin configs in the MANIFEST (`MixinConfigs`) and ships
`polycore-spots.json` in SRG names for `util/Conflicts`. ForgeGradle's jarJar nests MixinExtras (not shipped by
Forge 48 – 49). Build it with `cd forge && ./gradlew build`; `gradle/publish.gradle` finds the branch folder from it.
Forge's dev launcher turns each classpath folder into a module, so classes and resources are built into one folder.

## Conflicts with other mods

`util/Conflicts` reads, at start and on `/polycore reload`, the mixins every other mod applied to the classes an
optimization touches (`Conflicts.Feature`: one or more class + methods). Each Feature says whether Polycore's change
always runs the original code (`replaces = false`: worldgen pool, item and XP merging, spawn limit wrap a call or
modify a return value) or not (`replaces = true`: fast aquifers cancel the original, far mob AI skips ticks, parallel
stages run the original on several threads at once, the simulation distance is set by Polycore itself). Another mod's
change to one of those methods, read from its mixin class (`IMixinInfo.getClassNode`), is then:

- compatible when the Feature keeps the original and the change composes (`@Inject`, `@WrapOperation`, `@WrapMethod`,
  `@WrapWithCondition`, `@ModifyExpressionValue`, `@ModifyReturnValue`, `@ModifyReceiver`, `@ModifyArg(s)`,
  `@ModifyVariable`): the optimization stays on, the console logs "stays on: … compatible";
- blocking otherwise (`@Overwrite`, `@Redirect`, `@ModifyConstant`, an unknown annotation, or any change to a Feature
  that replaces the code): the optimization is off with the mod, method, mixin and annotation as its reason.

`conflictIgnoredMods` and `conflictForcedOff` (config) apply on top. The self-test mixins (`mixin/selftest`, game test
runs only) play one blocking mod (`@Inject` on `PlayerList.setSimulationDistance`) and one compatible mod (`@Inject` on
the `ExperienceOrb.scanForMerges` Polycore wraps).

## Adding a loader

1. Add the loader project next to `common/`, `neoforge/`, `fabric/` and `forge/` and include `common`'s sources.
2. In the new loader project, write:
   - an entry point that calls `Polycore.init()`, forwards server start/tick/stop events and registers the commands
     with `Polycore.registerCommands(...)`;
   - a `Platform` implementation (mod list, paths, sending payloads, channel checks) declared in
     `META-INF/services/com.polycore.platform.Platform`;
   - payload registration that forwards to the `PolyNetwork.on...` handlers;
   - client glue: key mapping, HUD render callback (`HudOverlay.render`), client ticks
     (`PolycoreClient.onClientTick`), client command (`PolycoreClient.registerClientCommands`).
3. The mixins, config, menu and tools are shared as-is.

## Other Minecraft versions

Polycore ships one jar per loader and per **range** of Minecraft versions, as few jars as possible. Each range has
its own branch, named after its newest version (`mc/1.21.1`, `mc/1.20.1`, ...; `main` holds the newest range): the
code compiles against that newest version and the mixin targets are re-checked against its sources. The range declared
in the metadata and on CurseForge and Modrinth (`<loader>_publish_versions` in `gradle.properties`) only lists the
versions where a real dedicated server starts with the jar and the vanilla parity hash (`/polycore hash`,
optimizations on and off) matches; a version that fails is cut out of the range, into its own branch. The jar is named
after the range: `polycore-<loader>-<first>-<last>-<version>.jar` (`gradle/publish.gradle`).

When a mixin cannot apply on a version of the range, the optimization it carries is turned off rather than crashing:
the reason is logged and shown in the menu (`Hooks`, `Conflicts`).

## Continuous integration and releases

- `.github/workflows/build.yml` builds every loader (`./gradlew build`, JDK 17 and 21 installed, each branch picks
  its own) on each push and pull request and keeps the jars as a workflow artifact; a push to `main` or a manual run
  builds every range branch (matrix).
- `.github/workflows/release.yml` runs on a tag `v<mod_version>` (`main`) or `v<mod_version>+<minecraft>` (an
  `mc/<version>` branch). It refuses a tag that does not match `mod_version` in `gradle.properties`, builds, and
  attaches the loader jars to a GitHub Release whose notes are the matching `## <version>` section of `CHANGELOG.md`.
  It only uses the built-in GitHub token; CurseForge and Modrinth uploads are done separately, never from a workflow.

## Threading rules

- Tickets, chunk access and menus: server thread only.
- Structure and biome searches (locate/AsyncLocate) run on one background thread; the chunks they need are still loaded by the server thread, which ServerChunkCache hands off-thread requests to.
- Worldgen pool: noise, biomes, surface and carvers (the stages Paper/Moonrise also run in parallel).
- FEATURES and LIGHT stay on vanilla's serial queues (they write to neighbouring chunks).
- The pool never has more threads than the machine's logical cores.
