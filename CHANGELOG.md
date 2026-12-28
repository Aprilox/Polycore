# Changelog

## 0.6.3

- **Fixed: the server could freeze for good during a structure search.** With the background structure search on
  (`asyncLocateEnabled`, the default since 0.6.1), the search and the server thread wrote to the same vanilla tables
  (`StructureCheck`) at once, which could corrupt them and leave the server thread in an endless loop. These tables now
  accept both threads. Every Minecraft version was affected; updating is recommended.
- **Fixed: quitting a world during a search could stop all later searches.** Leaving a singleplayer world while a
  background search was running could leave the search thread waiting forever for the closed world: in the next world,
  `/locate`, treasure maps, eyes of ender and dolphins got no answer until the game was restarted. Each world now has
  its own search thread and nothing is handed to a world that is closing. A treasure map still being searched is then
  removed, as when no structure is found, and so is the cartographer's offer that sells it. A copy already taken from
  its chest or bought stays blank, and so does a map whose chest or cartographer was already unloaded. Map targets
  also no longer carry over to another world, where the same map numbers are used.

## 0.6.2

- **Minecraft 26.4.1** (Java 25): the 26.4 jar now covers 26.4 – 26.4.1, on NeoForge (26.4.0.25-beta or later;
  26.4.1.1-beta tested on 26.4.1), Fabric (requires Fabric API) and Forge (67.0.4 or later; 68.0.0 tested on 26.4.1).
- **Fixed: block entities missing from the lag analysis on some servers.** Polycore timed each block entity in the
  world's block entity loop; when another mod replaces that loop, no block entity was ever measured. Each block entity
  is now timed in its own ticker, so the "Costliest block entities" list fills whatever the other mods change.

## 0.6.1

- **Minecraft 26.4** (Java 25): NeoForge (26.4.0.25-beta or later), Fabric (requires Fabric API) and Forge
  (67.0.4 or later). Minecraft 26.3 keeps its own jar. On 26.4, command permissions only see the permission level, not
  the player: in singleplayer without cheats, the host can use `/polycore` while the world is not open to LAN (the
  menu, key K, works as before).
- **Modpacks welcome.** The license now lets modpacks and server packs include Polycore without asking, as long
  as the pack credits Polycore and links to https://github.com/Aprilox/Polycore. Any other sharing (a re-upload,
  a modified version) still requires notifying the author.
- **Fixed: block entities hidden in the lag analysis.** The detailed analysis listed the 10 costliest sources, entities and block
  entities mixed: on a server with many entities (mobs, items, Create contraptions) they filled the list and no
  block entity ever showed. It now keeps the 10 costliest entities and the 10 costliest block entities, and the
  menu shows them in two lists ("Costliest entities", "Costliest block entities"), each with its position and a
  teleport button for operators. The report lists both.
- **Added: background structure search.** `/locate structure`, `/locate biome`, the explorer maps of loot chests
  and cartographers, eyes of ender and dolphins now look for their structure on one background thread instead of
  freezing the server until the search ends (measured in a 104-mod NeoForge pack: a far `/locate biome` froze it
  for 5.8 s, a cartographer's first map 1.1 to 1.4 s). Same search as vanilla: the same structure is found, the
  map is the same once filled and the world does not change. Setting `asyncLocate.enabled` (menu, Tick; on by
  default), off below 2 cores. Each path is checked for other mods on its own: a mod that changes one of them
  (Async Locator, a mod that changes `/locate` or the structure search) keeps it, and Polycore keeps the others.
- **Added: `/polycore conflicts`.** Lists in the chat or the console which optimization, or which structure search
  path, is left to another mod, which mod and why, with the command to keep it on anyway.
- **Fixed:** the About page of the menu said "License: MIT". Polycore is under its own license (all rights
  reserved, free to use; see `LICENSE`), and the page now says so.

## 0.6.0

- **Exceptions in the config.** Three lists of `config/polycore.json` decide what Polycore leaves alone:
  `conflictIgnoredMods` (that mod's changes never turn an optimization off), `conflictForcedOff` (keeps an
  optimization off whatever the check finds; the menu and the console say "off by config") and `guardExclusions`
  (a mod ID such as `create`, or one entity or item ID such as `minecraft:villager`: the TPS Guard never slows or
  merges them). Operators edit them with `/polycore exception <conflicts|forceoff|guard> <add|remove|list> [value]`
  (suggestions for loaded mods, optimizations and entity types), saved and applied at once, without a restart. A
  new **Exceptions** page of the menu shows the three lists.
- **Fewer conflicts with other mods.** Polycore now decides from the kind of change another mod makes to the same
  code, instead of turning the optimization off for any change. A change that simply runs alongside Polycore's hook (for example an `@Inject` next to item
  or XP merging, the worldgen pool or the spawn limit) keeps the optimization on and is only noted in the console
  ("compatible"). A mod that replaces the same code (`@Overwrite`, `@Redirect`, `@ModifyConstant`...), or a change
  to code Polycore itself replaces (fast aquifers, far mob AI, parallel stages, simulation distance), still turns
  it off, and the reason now names the kind of change.
- **The lag analyzer suggests the fix.** When one mod or one entity type takes at least half of the measured time
  (2 ms per tick or more), the analysis shows the exact command: `/polycore exception conflicts add <mod>` if that
  mod also turns a Polycore optimization off, otherwise `/polycore exception guard add <id>`. It shows in the menu
  (with a Copy button), the console, the chat of whoever asked and the report; it is never applied by itself.
- **Small machines.** Measured on 1 and 2 cores: on a single core, parallel generation gains nothing and makes tick
  spikes higher, so the worldgen pool and the parallel stages are now off by default below 2 cores (`parallelMinCores`
  in `polycore.json`, or `/polycore set parallelGeneration.minCores`, 1 to 64; the menu and the console say "single core: parallel generation off, no
  gain"). Fast aquifers and everything else stay on. On 2 cores parallel generation still wins and stays on.
- **Performance: measured, no speed change to expect.** Profiled on a dedicated NeoForge 26.3 server (20 threads):
  Polycore's own cost is under 1% of the server tick, and chunk generation stays about 50% faster than vanilla in
  the A/B benchmark, as in 0.5.1. The only cost found inside Polycore is gone: the fast aquifers no longer look up
  the conflict check for every air block (1.6% of the generation threads' time, too small to show in the benchmark);
  the answer is cached and updated by `/polycore reload` and `/polycore exception`. Same world as before, checked by
  the parity fingerprint.
- **Tested in a modpack.** On a dedicated NeoForge 1.21.1 server running a 109-mod Create pack (Create 6, Create
  Aeronautics, Create Big Cannons, FTB Chunks, KubeJS, Clumps...) and its production client: no mixin error or crash,
  the same terrain with and without the optimizations, and the only optimization turned off is XP orb merging, because
  Clumps already does it. In one run each, 256 forced chunks were generated in 10 s with Polycore and 21 s without, with
  a worst tick of 81 ms instead of 179 ms.
  On a dedicated Fabric 26.3 server running the public Asphalt pack (41 mods, C2ME, Lithium, VMP, ModernFix...) and its
  production client: no mixin error or crash, the same terrain with and without the optimizations; the worldgen pool,
  fast aquifers and simulation distance turn off because of C2ME, item merging because of Lithium and the mob spawn
  limit because of VMP, each with its reason in the log. Generation there is C2ME's, so Polycore adds no speed-up to it.
  On a dedicated Forge 1.20.1 server running the public Create Live 5 pack (92 mods, Create 0.5.1 and about 18 Create
  add-ons, KubeJS, Clumps...) and its production client: no mixin error or crash, the same terrain with and without the
  optimizations, and only XP orb merging turns off, because of Clumps. In two runs, 256 forced chunks took 12 s and
  19 s with Polycore, against 25 s and 23 s without.
- **Pre-generation on an empty server.** Since Minecraft 1.21.2 an empty dedicated server pauses after
  `pause-when-empty-seconds`; a pre-generation started from the console then crawled at a few chunks per second.
  The server now keeps running while a pre-generation runs, and pauses again once it ends.

## 0.5.1

- **Fixed:** a dedicated server could crash at the end of a lag analysis (`NullPointerException` in
  `LagCapture.finish`) when another mod adds ticking block entities without a position. Such tickers are now
  left out of the source list; their time still counts in the Block entities section.

## 0.5.0

- **Minecraft 26.3** (Java 25): NeoForge (26.3.0.101 or later), Fabric (requires Fabric API) and Forge (66.1.5 or later).
- **Fast aquifers** (on by default): underground water and lava are decided for every air block during terrain
  generation; Polycore now reuses the work shared by neighbouring blocks. Aquifers are about 25% faster and the
  noise stage about 10% faster, with exactly the same world (checked chunk by chunk, blocks and scheduled fluids,
  by an automated test). Switch: Optimizations page, or `/polycore toggle fast_aquifer`.
- **Compatibility with other mods**, checked at every start without knowing any mod by name: Polycore reads which
  Minecraft methods other mods change. An optimization whose code another mod also changes stays off; the menu
  (Optimizations, TPS Guard), the chest menu and the console say which mod and which method, and operators get a
  toast when they join, naming the mod, the method and its mixin class. It comes back by itself once that mod is
  removed. Item and XP orb merging are checked apart: with a mod that manages XP orbs, items still merge. The simulation distance measure also
  steps aside when something else changes the simulation distance. Polycore no longer replaces any method (the
  fast aquifers now add to vanilla's code), so other mods' changes to the same code keep working.
- HUD: asks the server only for the values it shows (about 0.2 KB instead of about 19 KB per refresh).
- TPS Guard, far mob AI: only the choice of goals and the brain sensors are slowed; running goals and behaviors
  tick exactly as in vanilla, so far mobs no longer stutter. Item merging keeps vanilla height.
- Menu: the "This server does not have Polycore" card grows with its text instead of letting the last line
  overflow in small windows.
- Menu: fits small windows (1280x720 at GUI scale 2): button labels are clipped, report lines wrap at words,
  tables shrink their columns instead of overflowing.
- Parity fingerprint: `/polycore hash` now reports a **terrain** fingerprint (relief, caves, aquifers, taken
  right after the carvers stage) next to the full one. Decorations spill into neighbouring chunks, so finished
  chunks depend on the order they were generated in; the terrain does not. Same seed and place always give the
  same terrain fingerprint, which is what proves an optimization changes nothing. Recording is on by default
  (setting `parity.recordTerrain`, measured at about 0.5 ms per new chunk on the generation threads, never on the
  server tick; off during benchmarks; the measured cost is written in each fingerprint report).
- Reports page: a Copy button puts the open report in the clipboard. Fixed the Copy and Profiler Reset buttons
  being drawn just outside the visible area (they never showed).
- Removed the planned SIMD terrain noise: measured in Java 21, it was 3.5 to 4 times slower than vanilla (the noise
  table lookups do not vectorize), and vanilla's noise code is already well optimized by the JVM.

## 0.4.0

- **TPS Guard** (menu: Server > TPS Guard, or `/polycore guard`): only while ticks stay above a threshold
  (45 ms by default, before the TPS drops), turns on measures one at a time, from the least visible, and turns them
  off again once the server is fine. Nothing changes while the server runs normally; the view distance never
  changes.
  - Item & XP merging: items and experience orbs merge within 2 blocks.
  - Far mob AI: mobs far from every player (64 blocks by default) choose what to do less often but keep moving
    normally. Villagers, tamed, named or leashed mobs, bosses and fighting mobs are never slowed; Create
    contraptions are not mobs.
  - Mob spawn limit: natural mob caps lowered (50% by default).
  - Simulation distance (off by default): lowered while the server lags.
- Removed the planned parallel lighting: lighting is about 4% of generation time and runs outside the server tick,
  so a new light engine is not worth the risk.
- Every measure, the threshold and each measure's setting can be changed from the menu and apply at once, with no
  restart. The page shows what the Guard is doing live and its recent activations. Chest menu: TPS Guard item.

## 0.3.0

- New voxel logo and banner with a transparent background: banner in the mods list, logo in the Polycore menu.
- **Lag analyzer** (menu: Server > Lag analyzer, or `/polycore lag`): shows where each tick's time goes (chunk
  loading and saving, mob spawning, redstone, entities, block entities, network, autosave, datapacks, other mods),
  the real TPS, and a log of lag spikes with their main cause. Always on, near-zero cost.
- **Detailed analysis** (button, `/polycore lag analyze [seconds]` or the chest menu): times every entity and block
  entity for 30 s and lists the costliest sources with their coordinates, plus the costliest types, mods and chunks.
  Operators can teleport to a source after a confirmation that shows its coordinates; reopening the menu then
  offers to go back to where they were. The report is saved in `polycore-reports/`.
- The detailed analysis starts by itself when the server lags (setting `lag.autoCapture`). Operators can turn on
  lag alerts (toast, or action bar without the client mod); they are off by default. Lag is detected within
  seconds, even when single ticks take several seconds.
- The K key now also closes the Polycore menu.
- TPS is now measured from the real time between ticks instead of being estimated from the tick duration.
- Fixed a server freeze of about 100 ms every second on Windows, caused by reading the CPU usage.
- New license: Polycore is now all rights reserved. It stays free to use; sharing it, modified or not,
  requires notifying the author first (see LICENSE).
- Fixed the benchmark numbers on the dashboard being drawn over a full bar.
- HUD: smaller (3 lines, reduced on large GUI scales with sharp text), shows the TPS in its corner (green, amber or red), says whether chunks are
  generated by Polycore or by vanilla Minecraft, and the number of chunks generated. Chunks are now counted even
  when the stage profiler is off.

## 0.2.1

- Fixed a crash ("Ticking screen") when opening menu pages with editable toggles.
- Automated game tests (settings, permissions, pre-generation) run with `runGameTestServer`.
- Test helper scripts and an `installTestInstance` Gradle task for a continuous test loop.
- GitHub Actions workflows: build on every push, GitHub Release with the jar for every version tag.

## 0.2.0

- Surface and carver generation stages now run in parallel (same stages Paper/Moonrise parallelize).
- New Polycore menu: "This game" and "Server" sections, live graphs, profiler, tools, reports, settings.
- Non-operators can view server stats but not change anything; client settings are always editable.
- Chest-style menu for players without the client mod; feedback through toasts or the action bar, never chat.
- Number fields accept typed values. Thread counts can never exceed the machine's logical cores.
- Fixed the memory display. Code split into a loader-independent core and a NeoForge layer.

## 0.1.0

- First release: dedicated worldgen pool, parallel pre-generation, benchmark, step profiler, parity hash,
  status menu.
