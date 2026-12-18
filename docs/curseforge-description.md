![Polycore](https://raw.githubusercontent.com/Aprilox/Polycore/main/branding/banner/polycore-banner.png)

# Polycore: multicore optimization for Minecraft

Minecraft leaves most of your CPU cores idle. **Polycore** spreads the work across all of them, finds what slows your server down, and steps in when it lags. Same seed, same world: nothing about gameplay changes.

## Faster world generation

- **Dedicated worldgen pool**: terrain noise and biomes are computed on Polycore's own threads, never more than your CPU has.
- **Parallel surface and carvers**: vanilla runs these stages one chunk at a time; Polycore runs them in parallel (the same stages Paper and Moonrise treat as parallel-safe).
- **Fast aquifers**: underground water and lava are decided for every air block; Polycore reuses the work shared by neighbouring blocks (noise stage about 10% faster).
- **Parallel pre-generation**: `/polycore pregen start <radius>` keeps every core busy, skips existing chunks, and slows down by itself when the server lags.
- **Background structure search**: `/locate`, the explorer maps of chests and cartographers, eyes of ender and dolphins look for their structure on a background thread, so the server keeps ticking instead of freezing (a far `/locate biome` froze a 104-mod pack for 5.8 s). Same search as vanilla, same place found; a path another mod changes (Async Locator...) stays that mod's.

Measured on a 20-thread CPU, dedicated NeoForge 26.3 server: **100 → 150 chunks/s (+50%)** in the built-in A/B benchmark, with Polycore's own cost under 1% of the server tick. Your gain depends on your CPU: the benchmark measures it on your own machine. On a single-core machine parallel generation gains nothing, so it stays off there by itself.

## Find what lags your server

The **lag analyzer** shows where every tick goes: entities, block entities, chunk loading and saving, mob spawning, redstone, network, other mods. A detailed analysis times every entity and block entity for 30 s and lists the costliest entities and the costliest block entities (machines, hoppers, furnaces...), in two lists, **with their coordinates** (operators can teleport to them in one click), plus the cost per type, per mod and per chunk. Each block entity is timed in its own ticker, so modded machines show up even when another mod replaces the world's block entity loop. It also starts by itself when the server lags, and keeps a log of lag spikes.

On a real 110+ mod Create server, it found that two decorative mobs from an animal mod were eating a third of every tick. Removing them took ticks from 47 ms down to 38 ms.

## TPS Guard

Only while the server falls behind, the TPS Guard turns on gentle measures one at a time, least visible first, and turns them off again once the server is fine:

- items and XP orbs merge from further away;
- mobs far from every player think less often (they still move normally; villagers, pets, named mobs and bosses are never touched);
- natural mob caps are lowered;
- optional: lower simulation distance.

It **never** touches the view distance. Every measure can be switched on or off from the menu, instantly, without a restart.

## In-game menu

Press **K** (or `/polycore`): live dashboard, lag analyzer, TPS Guard, optimizations, exceptions, profiler, tools, reports and settings. Operators can change everything; other players get a read-only view. Players without the client mod get a chest menu. Feedback goes through toasts, never the chat. Optional compact HUD with TPS and tick time.

## Plays nice with other mods

Polycore never overwrites Minecraft's methods, it hooks into them. At every start it checks which game methods other mods change. A change that simply runs alongside Polycore's keeps the optimization on; a mod that replaces the same code, or changes code Polycore itself takes over (fast aquifers, far mob AI, parallel stages), turns it off, and the menu says which mod, which method and why. Remove that mod and it comes back by itself.

**Exceptions** (new in 0.6.0): in `config/polycore.json`, from the menu's Exceptions page or with `/polycore exception`, applied at once without a restart:

- ignore a mod you know is compatible, so it never turns an optimization off;
- keep an optimization off whatever the check finds;
- keep the TPS Guard's AI slowing and item merging away from a mod or an entity type (`create`, `minecraft:villager`).

When a lag analysis finds that one mod or one entity type takes at least half of the measured time, it suggests the exact command.

Proof that the world is unchanged: `/polycore hash` fingerprints the terrain. Same seed and place, with or without Polycore, must give the same value.

## Server and client

- **Server** (a dedicated server, or your own game in singleplayer): this is where Polycore does its work. Faster chunk generation, fast aquifers, the lag analyzer and the TPS Guard all run there. **Installing it on the server alone gives you every optimization.**
- **Client** (each player's game): adds the full Polycore menu (key K), toasts, the HUD and one-click actions (teleport to a lag source, copy a report). It makes running and watching a server much easier, especially for operators. It does not change your FPS: Polycore optimizes the server side.
- **Mixing is fine**: players without Polycore can join a Polycore server (operators then get a chest menu with `/polycore`), and players with Polycore can join servers that do not have it.
- **Singleplayer**: your game runs its own server, so installing Polycore once gives you everything.

## Screenshots

![Dashboard](https://raw.githubusercontent.com/Aprilox/Polycore/main/branding/screenshots/04-menu-dashboard.png)
![Lag analyzer](https://raw.githubusercontent.com/Aprilox/Polycore/main/branding/screenshots/05-menu-lag-analyzer.png)
![Lag analyzer: costliest entities and block entities](https://raw.githubusercontent.com/Aprilox/Polycore/main/branding/screenshots/06-menu-lag-analyzer-lists.png)
![Worldgen profiler](https://raw.githubusercontent.com/Aprilox/Polycore/main/branding/screenshots/10-menu-profiler.png)
![Tools: pre-generation, A/B benchmark, parity fingerprint](https://raw.githubusercontent.com/Aprilox/Polycore/main/branding/screenshots/11-menu-tools.png)
![TPS Guard](https://raw.githubusercontent.com/Aprilox/Polycore/main/branding/screenshots/07-menu-tps-guard.png)
![HUD overlay](https://raw.githubusercontent.com/Aprilox/Polycore/main/branding/screenshots/01-hud-enable.png)

## Requirements

Polycore runs on Minecraft **1.18.2 to 26.4.1**, with NeoForge, Fabric or Forge. Each file is for one loader and one range of Minecraft versions, both written in its name (`polycore-<loader>-<minecraft versions>-<version>.jar`): pick the one that matches your game.

| Minecraft | NeoForge | Fabric | Forge | Java |
|---|---|---|---|---|
| 26.4 – 26.4.1 | yes | yes | yes | 25 |
| 26.3 | yes | yes | yes | 25 |
| 26.2 | yes | yes | yes | 25 |
| 26.1 – 26.1.2 | yes | yes | yes | 25 |
| 1.21.11 | yes | yes | yes | 21 |
| 1.21.9 – 1.21.10 | yes | yes | yes | 21 |
| 1.21.6 – 1.21.8 | yes | yes | yes | 21 |
| 1.21.5 | yes | yes | yes | 21 |
| 1.21.2 – 1.21.4 | yes | yes | 1.21.3 and 1.21.4 | 21 |
| 1.21 – 1.21.1 | yes | yes | yes | 21 |
| 1.20.5 – 1.20.6 | yes | yes | 1.20.6 | 21 |
| 1.20.2 – 1.20.4 | yes | yes | yes | 17 |
| 1.20 – 1.20.1 | — | yes | yes | 17 |
| 1.19.4 | — | yes | yes | 17 |
| 1.19.3 | — | yes | yes | 17 |
| 1.19 – 1.19.2 | — | yes | yes | 17 |
| 1.18.2 | — | yes | yes | 17 |

- **Fabric**: [Fabric API](https://modrinth.com/mod/fabric-api) is required (install it next to Polycore).
- **NeoForge and Forge**: nothing else to install.
- **Server side is enough** for every optimization; install it on the client too for the menu (key K) and the HUD. Players without Polycore can join a Polycore server.
- Not supported: Minecraft 1.18 and 1.18.1 (their loaders cannot load the library Polycore embeds), and the loader/version pairs marked — or missing above ([details](https://github.com/Aprilox/Polycore#versions-and-branches)).

## Feedback and modpacks

Bug reports and benchmark results are welcome in the comments or on [GitHub](https://github.com/Aprilox/Polycore). Please include your CPU, your mod list and, for performance, the report from `polycore-reports/`.

You're welcome to use Polycore in modpacks and server packs, no need to ask: just credit Polycore and link to https://github.com/Aprilox/Polycore in the pack's description or credits.

*Made by Aprilox · All rights reserved: free to use; modpacks allowed with credit and a link to the GitHub; any other sharing requires notifying the author ([license](https://github.com/Aprilox/Polycore/blob/main/LICENSE)).*
