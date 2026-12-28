![Polycore](branding/banner/polycore-banner.png)

# Polycore

**Multicore optimization for Minecraft.**

Minecraft leaves most CPU cores idle. Polycore spreads the game's work across all of them, without changing the game:
same seed, same world, same gameplay. It also ships with the tools to measure the gain on your own machine.

Chunk generation is optimized first. Other parts of the game follow, as long as they can run in parallel safely.

| | |
|---|---|
| **Minecraft** | 26.4 – 26.4.1 on this branch; other versions: see [Versions and branches](#versions-and-branches) |
| **Loader** | NeoForge 26.4.0.25-beta or later (built with 26.4.1.1-beta), Fabric Loader 0.16.0+ with Fabric API, or Forge 67.0.4 or later (built with 68.0.0) |
| **Java** | 25 |
| **Side** | Server side is enough for every optimization; on the client it adds the menu and HUD (see below). |
| **Status** | Alpha, in active development |

## Server and client

- **Server** (a dedicated server, or your own game in singleplayer): this is where Polycore does its work. Faster
  chunk generation, fast aquifers, the lag analyzer and the TPS Guard all run there. **Installing it on the server
  alone gives you every optimization.**
- **Client** (each player's game): adds the full Polycore menu (key K), toasts, the HUD and one-click actions
  (teleport to a lag source, copy a report). It makes running and watching a server much easier, especially for
  operators. It does not change your FPS: Polycore optimizes the server side.
- **Mixing is fine**: players without Polycore can join a Polycore server (operators then get a chest menu with
  `/polycore`), and players with Polycore can join servers that do not have it.
- **Singleplayer**: your game runs its own server, so installing Polycore once gives you everything.

## Optimizations

| Optimization | What it does |
|---|---|
| **Dedicated worldgen pool** | Terrain noise and biomes are computed on Polycore's own threads instead of Minecraft's shared background pool, which also runs the generation queue and lighting. |
| **Parallel surface and carvers** | Vanilla runs every generation stage except noise and biomes on a single queue, one chunk at a time. Surface and carvers only touch their own chunk, so Polycore runs them in parallel (the same stages Paper and Moonrise treat as parallel-safe). |
| **Fast aquifers** | Underground water and lava are decided for every air block. Polycore reuses the work shared by neighbouring blocks: aquifers about 25% faster, noise stage about 10% faster, same world. |
| **Background structure search** | `/locate structure`, `/locate biome`, the explorer maps of loot chests and cartographers, eyes of ender and dolphins look for their structure on one background thread: the server keeps ticking instead of freezing until the search ends (a far `/locate biome` froze a 104-mod pack for 5.8 s, a cartographer's first map 1.1 to 1.4 s). Same search as vanilla: same place found, same map, same world. Off with `/polycore set asyncLocate.enabled false`, and below 2 cores. |
| **Parallel pre-generation** | Pre-generates an area with every core busy (cores × 8 chunks in flight, versus 32 for `/neoforge generate`). The "Keep TPS stable" mode slows down by itself when the server starts to lag. |

Polycore never uses more threads than the machine has logical cores. On a single-core machine, parallel generation
gains nothing and makes tick spikes higher, so the worldgen pool and the parallel stages stay off below 2 cores
(`parallelMinCores` in `polycore.json`, or `/polycore set parallelGeneration.minCores`, 1 to 64; the menu and the
console say why). Fast aquifers stay on. On 2 cores parallel generation still gained in our runs, so it stays on.

Measured on a 20-thread CPU, dedicated NeoForge 26.3 server, built-in A/B benchmark (`/polycore bench 16`, twelve
runs of 0.5.1 and 0.6.0, which perform the same): **100 → 150 chunks/s (+50%)**, with about ±10% from one run to the
next. Polycore's own cost stays under 1% of the server tick, and the world is identical
([parity fingerprint](#checking-vanilla-parity)). Your gain depends on your CPU: run the benchmark on your own machine.

## TPS Guard

When the server starts to fall behind (ticks above 45 ms by default, before the TPS drops), the TPS Guard turns on
measures one at a time, from the least visible, and turns them off again once the server is fine. Nothing changes
while the server runs normally, and the view distance is never touched.

| Measure | While active |
|---|---|
| **Item & XP merging** | Items and experience orbs on the ground merge within 2 blocks: fewer entities. |
| **Far mob AI** | Mobs far from every player choose what to do less often but keep moving normally. Villagers, tamed, named or leashed mobs, bosses and fighting mobs are never slowed. |
| **Mob spawn limit** | Natural mob caps are lowered (50% by default). |
| **Simulation distance** | Off by default. Lowers the simulation distance; farms far from players pause. |

Each measure and its setting can be switched from the menu (Server > TPS Guard) and applies at once, without a restart.

## Tools

- **Stage profiler**: time spent in each generation stage (structures, biomes, noise, surface, carvers, features,
  light), so the bottleneck is visible.
- **A/B benchmark**: generates fresh areas with Polycore off, then on, and reports chunks/s and tick time.
- **Parity fingerprint**: hashes the generated blocks around you, to prove the terrain is identical to vanilla.
- **Lag analyzer**: where each tick's time goes (chunks, mob spawning, redstone, entities, block entities, network,
  autosave, other mods), the real TPS and a log of lag spikes. A detailed analysis times every entity and block
  entity and lists the costliest entities and the costliest block entities with their coordinates; operators can teleport to them. It can start by
  itself when the server lags, and operators can opt in to lag alerts. When one mod or one entity type takes at
  least half of the measured time (2 ms per tick or more), the analysis suggests the matching
  [exception](#exceptions): `/polycore exception conflicts add <mod>` if that mod also turns a Polycore optimization
  off, otherwise `/polycore exception guard add <mod:entity>` (or `<mod>`) for when the TPS Guard must leave it
  alone. The suggestion shows in the menu (with a Copy button), the console and the report; it is never applied
  by itself.
- **Reports**: every benchmark, fingerprint and lag analysis is saved in `polycore-reports/`.

## In-game menu

Press **K**, or type `/polycore` (alias `/pc`).

- **This game**: FPS, memory, connection, and your own preferences (toasts, HUD overlay, refresh rate). Always
  editable.
- **Server**: live dashboard, optimizations, exceptions, profiler, tools, reports and server settings.

| Situation | What you get |
|---|---|
| Polycore on the client and the server | The full menu. |
| Singleplayer | The full menu, everything editable (no cheats needed). |
| Polycore on the client only | Client pages work; server pages explain that the server does not have Polycore. |
| Polycore on the server only | `/polycore` opens a chest menu made of vanilla items. |
| Player who is not an operator | Read-only: stats, profiler and reports are visible, nothing can be changed. Servers can turn this off (`permissions.allowNonOpView`). |

Feedback appears as toasts (or in the action bar for players without the client mod), never in the chat.

## Screenshots

Captured in a real game at 1920×1080 (NeoForge 26.4.1, dedicated server, after an A/B benchmark).
The benchmark figure on the Dashboard is a single short run on a busy PC, not an average: short runs vary a lot, even
below the baseline. Run it several times on your own machine.

**Dashboard**: live chunk speed, tick time, CPU and memory, last benchmark, thread pool and recent activity.
![Dashboard](branding/screenshots/04-menu-dashboard.png)

**Lag analyzer**: where every tick goes, detailed analysis and the log of lag spikes.
![Lag analyzer](branding/screenshots/05-menu-lag-analyzer.png)
![Lag analyzer: costliest entities and block entities](branding/screenshots/06-menu-lag-analyzer-lists.png)

**Worldgen profiler**: time spent in each chunk generation stage.
![Worldgen profiler](branding/screenshots/10-menu-profiler.png)

**Tools**: pre-generation, A/B benchmark and parity fingerprint.
![Tools](branding/screenshots/11-menu-tools.png)

**Optimizations**: every optimization with its live state and an on/off switch.
![Optimizations](branding/screenshots/08-menu-optimizations.png)

**TPS Guard**: the measures it takes while the server falls behind.
![TPS Guard](branding/screenshots/07-menu-tps-guard.png)

**HUD overlay** (top left): TPS, chunk speed and tick time while you play.
![HUD overlay](branding/screenshots/01-hud-enable.png)

More pages: [this game](branding/screenshots/02-menu-overview.png), [preferences](branding/screenshots/03-menu-preferences.png),
[reports](branding/screenshots/12-menu-reports.png), [server settings](branding/screenshots/13-menu-settings.png), [about](branding/screenshots/14-menu-about.png).

## Commands

| Command | Who | Effect |
|---|---|---|
| `/polycore` | everyone (configurable) | Opens the menu (text summary in the server console) |
| `/polycore status` · `stats` · `profiler` · `report` · `lag` · `guard` | everyone | Opens the matching page (`lag` and `guard` print a summary in the console) |
| `/polycore conflicts` | everyone | Which optimizations (and which structure search paths) are left to another mod, and why |
| `/polycore lag analyze [seconds]` | operators | Detailed lag analysis (5 to 300 s, default 30) |
| `/polycore lag alerts <true\|false>` | operators | Lag alerts for yourself |
| `/polycore toggle <id> [true\|false]` | operators | Turns an optimization on or off (saved) |
| `/polycore set <key> <value>` | operators | Changes a setting (saved) |
| `/polycore threads <n>` | operators | Pool size (0 = automatic, at most the logical cores) |
| `/polycore pregen start <radius> [concurrency]` · `stop` · `status` | operators | Pre-generation around you |
| `/polycore bench [radius]` | operators | A/B benchmark in fresh areas (use a test world) |
| `/polycore hash [radius]` | operators | Parity fingerprint of the blocks around you |
| `/polycore exception <conflicts\|forceoff\|guard> list` | everyone | Shows an exception list (Exceptions page, or text in the console) |
| `/polycore exception <conflicts\|forceoff\|guard> <add\|remove> <value>` | operators | Edits an exception list (saved, applied at once) |
| `/polycore reload` | operators | Reloads `config/polycore.json` |

## Configuration

- Server: `config/polycore.json`. Edit it from the menu, with `/polycore set`, or by hand followed by
  `/polycore reload`.
- Client: `config/polycore-client.json` (toasts, HUD, refresh rate).

### Exceptions

Three lists of `config/polycore.json` let you decide what Polycore leaves alone. The menu's **Exceptions** page
shows them; operators change them with `/polycore exception` (saved and applied at once, no restart) or by
editing the file followed by `/polycore reload`.

| Key | Command | Effect |
|---|---|---|
| `conflictIgnoredMods` | `/polycore exception conflicts add <mod>` | That mod's changes never turn an optimization off (use the name the console's conflict line shows). Only for a mod you know is compatible. |
| `conflictForcedOff` | `/polycore exception forceoff add <optimization>` | Keeps an optimization off whatever the check finds (`WORLDGEN_POOL`, `PARALLEL_STAGES`, `FAST_AQUIFER`, `ITEM_MERGE`, `XP_MERGE`, `MOB_AI`, `SPAWN_LIMIT`, `SIM_DISTANCE`); the menu and the console say "off by config". |
| `guardExclusions` | `/polycore exception guard add <id>` | The TPS Guard never slows the AI of these mobs nor merges these items: a mod ID (`create`, all of its entities and items) or one entity or item ID (`minecraft:villager`). Mob caps and simulation distance, when the Guard lowers them, still apply to everything. |

Example (other keys left out):

```json
{
  "guardEnabled": true,
  "guardExclusions": ["create", "minecraft:villager"],
  "conflictIgnoredMods": ["somemod"],
  "conflictForcedOff": ["FAST_AQUIFER"]
}
```

## Conflicts with other mods

Polycore never overwrites a Minecraft method (it hooks into them), and checks at every start which game methods
other mods change. When another mod changes the same code as one of its optimizations in a way that cannot run
together with it, that optimization stays off, the menu (Optimizations, TPS Guard) and the console say which mod and which method, and operators get a toast when
they join. Remove that mod and the optimization comes back by itself at the next start. No mod is checked by name:
any mod that changes the same code is seen. A change that simply runs alongside Polycore's (for example an extra
`@Inject` next to the item or XP merging, the worldgen pool or the spawn limit) keeps the optimization on and is only
noted in the console ("compatible"); a mod that replaces the same code, or any change where Polycore itself replaces
it (fast aquifers, far mob AI, parallel stages, simulation distance, the background structure search), still turns it off.
The background structure search is checked path by path (`/locate`, chest maps, cartographer maps, eyes of ender,
dolphins): a mod that changes one of them, Async Locator for example, keeps that path, and Polycore keeps the others.
`/polycore conflicts` lists, in the chat or the console, which mod took over which optimization or path, and why. The tools (analyzer, pre-generation, benchmark) always work. To keep an
optimization on next to a mod you know is compatible, or to keep one off, see [Exceptions](#exceptions).

**Tested in modpacks (0.6.0).** Dedicated server and production client, with no mixin error or crash and the same
terrain with and without the optimizations:

| Pack | Loader | What Polycore turned off, and why |
|---|---|---|
| A private 109-mod Create 6 pack (Create Aeronautics, Big Cannons, FTB, KubeJS, Clumps...) | NeoForge 1.21.1 | XP orb merging (Clumps does it) |
| [Asphalt](https://modrinth.com/modpack/asphalt) 2.0.0 (C2ME, Lithium, VMP, ModernFix...) | Fabric 26.3 | worldgen pool, fast aquifers, simulation distance (C2ME); item merging (Lithium); mob spawn limit (VMP) |
| [Create Live 5](https://modrinth.com/modpack/create-live-5) 1.3.2.1 (Create 0.5.1 and about 18 add-ons, KubeJS, Clumps...) | Forge 1.20.1 | XP orb merging (Clumps does it) |

Next to C2ME, generation is C2ME's own and Polycore adds no speed-up to it. Other packs are not tested; the
conflict check above applies to them the same way.

## Building from source

Ready-made jars are attached to each [GitHub release](https://github.com/Aprilox/Polycore/releases) (and published on
CurseForge and Modrinth). To build them yourself you need a JDK 25.

```
./gradlew build          Linux / macOS
gradlew.bat build        Windows
```

The mods are written to `neoforge/build/libs/polycore-neoforge-26.4-26.4.1-<version>.jar`, `fabric/build/libs/polycore-fabric-26.4-26.4.1-<version>.jar` and `forge/build/libs/polycore-forge-26.4-26.4.1-<version>.jar`, named after the range of Minecraft versions they
support (Fabric needs Fabric API). Put the one for your loader in the `mods` folder of a 26.4 or 26.4.1 server (and client,
for the menu). If the build complains about `JAVA_HOME`, point it to a JDK 25 or clear it.

Development runs: `:neoforge:runClient`, `:neoforge:runServer`, `:fabric:runClient`, `:fabric:runServer`,
`:forge:runClient`, `:forge:runServer`; automated tests: `:neoforge:runGameTestServer`, `:fabric:runGametest` and
`:forge:runGameTestServer`.
A production client started with `-Dpolycore.selftest.client=true` checks itself and quits: menu key, menu at the
title screen (screenshot copied to `-Dpolycore.selftest.shot=<file>`), then each server of
`-Dpolycore.selftest.servers=polycore@host:port;vanilla@host:port` (stays connected, HUD, right server section).
Results are log lines starting with `[Polycore selftest]`.

## Checking vanilla parity

1. Create a world with a fixed seed, run `/tp @s 5000 120 5000`, wait for the terrain to load, then
   `/polycore hash 4`.
2. Create the same world again, turn the optimizations off first (`/polycore toggle worldgen_pool false`,
   `/polycore toggle parallel_stages false`, `/polycore toggle fast_aquifer false`), go to the same place and run
   `/polycore hash 4`.
3. Both **terrain** fingerprints must match.

The report lists two fingerprints per chunk. *Terrain* is taken right after the carvers stage (relief, caves,
aquifers) and only depends on the seed. *Full* is the finished chunk: decorations such as trees spill into
neighbouring chunks, so it also depends on the order chunks were generated in, in vanilla too. Compare the terrain
one.

## Roadmap

1. **More work off the main thread**: chunk saving and chunk packets.
2. **Every Minecraft version from 1.18.2 to the latest**, on NeoForge, Fabric and Forge (see
   [Versions and branches](#versions-and-branches)).

See [CHANGELOG.md](CHANGELOG.md) for what changed in each version and [docs/architecture.md](docs/architecture.md)
for how the code is organized.

## Versions and branches

Polycore ships as few jars as possible: one jar per loader covers a whole **range** of Minecraft versions, and each
range has its own branch, named after its newest version (`mc/<version>`; `main` holds the newest range). A jar is
named after its range, `polycore-<loader>-<first>-<last>-<version>.jar` (`polycore-<loader>-<mc>-<version>.jar` for a
single version), and declares exactly the versions where a real server was tested and the world generation matched
vanilla (`/polycore hash`, optimizations on and off). New features are made on `main` first, then carried to the
range branches. Every published jar is the same Polycore version (0.6.3, from Minecraft 1.18.2 to 26.4.1); only the
Minecraft range and the loader differ.

**Available** means published, **in progress** built and tested but not published yet, **planned** not ported yet.

| Minecraft range | NeoForge | Fabric | Forge | Java | Branch | Download |
|---|---|---|---|---|---|---|
| 26.4 – 26.4.1 | **available** | **available** | **available** | 25 | `main` | [CurseForge](https://www.curseforge.com/minecraft/mc-mods/polycore/files), [Modrinth](https://modrinth.com/mod/polycore/versions) |
| 26.3 | **available** | **available** | **available** | 25 | `mc/26.3` | [CurseForge](https://www.curseforge.com/minecraft/mc-mods/polycore/files), [Modrinth](https://modrinth.com/mod/polycore/versions) |
| 26.2 | **available** | **available** | **available** | 25 | `mc/26.2` | [CurseForge](https://www.curseforge.com/minecraft/mc-mods/polycore/files), [Modrinth](https://modrinth.com/mod/polycore/versions) |
| 26.1 – 26.1.2 | **available** | **available** | **available** | 25 | `mc/26.1.2` | [CurseForge](https://www.curseforge.com/minecraft/mc-mods/polycore/files), [Modrinth](https://modrinth.com/mod/polycore/versions) |
| 1.21.11 | **available** | **available** | **available** | 21 | `mc/1.21.11` | [CurseForge](https://www.curseforge.com/minecraft/mc-mods/polycore/files), [Modrinth](https://modrinth.com/mod/polycore/versions) |
| 1.21.9 – 1.21.10 | **available** | **available** | **available** | 21 | `mc/1.21.10` | [CurseForge](https://www.curseforge.com/minecraft/mc-mods/polycore/files), [Modrinth](https://modrinth.com/mod/polycore/versions) |
| 1.21.6 – 1.21.8 | **available** | **available** | **available** | 21 | `mc/1.21.8` | [CurseForge](https://www.curseforge.com/minecraft/mc-mods/polycore/files), [Modrinth](https://modrinth.com/mod/polycore/versions) |
| 1.21.5 | **available** | **available** | **available** | 21 | `mc/1.21.5` | [CurseForge](https://www.curseforge.com/minecraft/mc-mods/polycore/files), [Modrinth](https://modrinth.com/mod/polycore/versions) |
| 1.21.2 – 1.21.4 | **available** | **available** | **available** (1.21.3 – 1.21.4) | 21 | `mc/1.21.4` | [CurseForge](https://www.curseforge.com/minecraft/mc-mods/polycore/files), [Modrinth](https://modrinth.com/mod/polycore/versions) |
| 1.21 – 1.21.1 | **available** | **available** | **available** | 21 | `mc/1.21.1` | [CurseForge](https://www.curseforge.com/minecraft/mc-mods/polycore/files), [Modrinth](https://modrinth.com/mod/polycore/versions) |
| 1.20.5 – 1.20.6 | **available** | **available** | **available** (1.20.6) | 21 | `mc/1.20.6` | [CurseForge](https://www.curseforge.com/minecraft/mc-mods/polycore/files), [Modrinth](https://modrinth.com/mod/polycore/versions) |
| 1.20 – 1.20.4 | **available** (1.20.2 – 1.20.4) | **available** | **available** | 17 | `mc/1.20.1`, then `mc/1.20.4` | [CurseForge](https://www.curseforge.com/minecraft/mc-mods/polycore/files), [Modrinth](https://modrinth.com/mod/polycore/versions) |
| 1.19.4 | | **available** | **available** | 17 | `mc/1.19.4` | [CurseForge](https://www.curseforge.com/minecraft/mc-mods/polycore/files), [Modrinth](https://modrinth.com/mod/polycore/versions) |
| 1.19.3 | | **available** | **available** | 17 | `mc/1.19.3` | [CurseForge](https://www.curseforge.com/minecraft/mc-mods/polycore/files), [Modrinth](https://modrinth.com/mod/polycore/versions) |
| 1.19 – 1.19.2 | | **available** | **available** | 17 | `mc/1.19.2` | [CurseForge](https://www.curseforge.com/minecraft/mc-mods/polycore/files), [Modrinth](https://modrinth.com/mod/polycore/versions) |
| 1.18.2 | | **available** | **available** | 17 | `mc/1.18.2` | [CurseForge](https://www.curseforge.com/minecraft/mc-mods/polycore/files), [Modrinth](https://modrinth.com/mod/polycore/versions) |

A version in brackets is what the published jar covers; the other versions of that row are not supported by that loader (reasons below). Forge has no 1.20.5 or 1.21.2
release, so neither is targeted. NeoForge starts at 1.20.2; NeoForge 1.20.2 – 1.20.3 use an older mod format and network API than NeoForge 1.20.4, so they get a NeoForge jar of their own. 1.20.5 – 1.20.6 predate the 1.21 world generation pipeline Polycore hooks, so
they need their own jar. Minecraft 26.4 changed the `/locate` command and the command permission checks, so 26.4 and 26.3 get a jar each. Minecraft 26.3 rebuilt terrain generation into a single step, so the 26.3 jar does not load on 26.1 – 26.2, which get their own jar. 26.1 – 26.1.2 lack the screen API of the 26.2 client, so the 26.2 jar starts their servers but not their clients: they get a jar of their own too. Minecraft 1.21.11 moved and renamed classes Polycore uses (animals, command permissions), so the 1.21.11 jar does not load on 1.21.5 – 1.21.10, which get their own jar. The 1.21.9 – 1.21.10 jar does not load on 1.21.8 and older (terrain generation code Polycore hooks changed in 1.21.9). 1.21.5 predates the GUI rendering changes of 1.21.6, so it gets its own jar. The 1.19.4 jar does not load on 1.19.3 (a block position helper Polycore uses appeared in 1.19.4), so 1.19.3 gets its own jar. Forge 1.19.3 runs on Java 17 only. Minecraft 1.19.3 reorganised the game registries, so 1.19 – 1.19.2 get their own jar. 1.18 and 1.18.1 are not supported (Forge before 40 cannot load the library Polycore nests in its jar, and Fabric API for 1.18 – 1.18.1 uses an older mod id): Polycore starts at 1.18.2. An empty cell means that
loader does not exist, or is not targeted, for those Minecraft versions.

## AI assistance

Polycore is developed with the help of Claude (Anthropic): code, build setup, and porting to the different Minecraft
versions and loaders. The author directs the project, reviews every change and tests the result in game.

## Feedback

Bug reports and benchmark results are welcome in the issues. Please include your CPU, your mod list and, for
performance, the report from `polycore-reports/`.

## License

Copyright (c) 2026 Aprilox. All rights reserved.

You are free to use Polycore, on any computer or server. **Modpacks and server packs may include it without
asking**, as long as the pack credits Polycore and links to https://github.com/Aprilox/Polycore. Any other
sharing (a re-upload, a modified version) requires notifying the author first. See [LICENSE](LICENSE) for the
full terms.

## Credits

The parallel stages follow the thread-safety analysis of Paper and Moonrise (Spottedleaf). The ticket-based
pre-generation is inspired by NeoForge's `/neoforge generate` and fabric-chunkpregenerator. Polycore's code is
original.
