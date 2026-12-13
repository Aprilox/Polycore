# Galerie CurseForge et Modrinth — Polycore 0.6.1

Toutes les captures sont dans `branding/screenshots/` : 1920×1080, sans métadonnées, prises par un vrai client
NeoForge 26.3 de production (serveur dédié, joueur opérateur) le 2026-12-13, en-tête « v0.6.1 ». CurseForge n'a pas
d'API pour la galerie et Modrinth la laisse au propriétaire du projet : le remplacement se fait à la main, dans
l'onglet *Images* de CurseForge et l'onglet *Gallery* de Modrinth.

## Ce qui a changé dans le menu

- **Depuis la 0.6.0** (galerie Modrinth actuelle : 13 images du 2026-12-11, en-tête « v0.6.0 ») :
  - *Lag analyzer* : deux listes séparées, « Costliest entities » puis « Costliest block entities » (avec bouton TP),
    pour que les entités ne cachent plus les blocs ; nouvelle capture `06-menu-lag-analyzer-lists.png` qui montre les deux.
  - *About* : la licence affichée est la « Polycore License (all rights reserved) ».
  - *Optimizations*, *Dashboard*, *Settings* : nouvelle optimisation « Background structure search » (/locate, cartes
    au trésor, yeux de l'Ender, dauphins cherchés en arrière-plan), réglage dans *Settings › Tick*.
  - toutes les pages : en-tête « v0.6.1 ».
- **Depuis la 0.5** (si la galerie CurseForge a encore ces images) : pages renommées (« Lag » → *Lag analyzer*,
  « Guard » → *TPS Guard*, côté client *Overview* et *Preferences*), nouvelle page *Exceptions*, et tout ce qui précède.

## Liste des captures (dans cet ordre)

| # | Titre (anglais) | Légende (anglais) | Fichier | Remplace | Pourquoi |
|---|---|---|---|---|---|
| 1 | HUD Enable | The small always-on HUD: TPS, generation speed, tick time and CPU. | `01-hud-enable.png` | HUD Enable (0.5 : `hud-in-game.png`) | v0.6.1 |
| 2 | Menu Overview | This game: FPS, memory, cores and the Polycore version on both sides. | `02-menu-overview.png` | Menu Overview (0.5 : `menu-client-overview.png`) | v0.6.1 |
| 3 | Menu Preferences | Client preferences: notifications, HUD overlay and refresh rate. | `03-menu-preferences.png` | Menu Preferences (0.5 : `menu-client-settings.png`) | v0.6.1 |
| 4 | Menu Dashboard | Live chunks/s, tick time, CPU and memory, last A/B benchmark and the state of every optimization. | `04-menu-dashboard.png` | Menu Dashboard (0.5 : `menu-server-dashboard.png`) | v0.6.1, structure search dans la liste |
| 5 | Menu Lag analyzer | Where the tick time goes, the 30-second detailed analysis and a suggested exception. | `05-menu-lag-analyzer.png` | Menu Lag analyzer (0.5 : `menu-server-lag.png`) | analyse à deux listes |
| 6 | Menu Lag analyzer lists | **Nouvelle.** The costliest entities and the costliest block entities, in two separate lists, each with its position and a TP button. | `06-menu-lag-analyzer-lists.png` | — (à ajouter) | montre les block entities (demande du joueur) |
| 7 | Menu TPS Guard | Steps that only act while the server lags, from the least visible to the most visible. | `07-menu-tps-guard.png` | Menu TPS Guard (0.5 : `menu-server-guard.png`) | v0.6.1 |
| 8 | Menu Optimizations | Every optimization with its state, what it does and a switch to turn it off. | `08-menu-optimizations.png` | Menu Optimizations (0.5 : `menu-server-optimizations.png`) | Background structure search |
| 9 | Menu Exceptions | Exception lists: mods that never turn an optimization off, optimizations kept off and what the TPS Guard leaves alone. | `09-menu-exceptions.png` | Menu Exceptions (absente en 0.5) | page nouvelle depuis la 0.5 |
| 10 | Menu Profiler | Time spent in each world generation stage, to find the bottleneck. | `10-menu-profiler.png` | Menu Profiler (0.5 : `menu-server-profiler.png`) | v0.6.1 |
| 11 | Menu Tools | Pre-generation, A/B benchmark and parity fingerprint. | `11-menu-tools.png` | Menu Tools (0.5 : `menu-server-tools.png`) | v0.6.1 |
| 12 | Menu Reports | Saved lag analyses, benchmarks and parity hashes. | `12-menu-reports.png` | Menu Reports (0.5 : `menu-server-reports.png`) | v0.6.1 |
| 13 | Menu Settings | Server settings: worldgen pool, threads, priority and the background structure search. | `13-menu-settings.png` | Menu Settings (0.5 : `menu-server-settings.png`) | réglage Tick › structure search |
| 14 | Menu About | Version, author, license and credits. | `14-menu-about.png` | Menu About (0.5 : `menu-about.png`) | nouvelle licence |

Image mise en avant (*featured*) : aujourd'hui *Menu TPS Guard* sur Modrinth. Pour la 0.6.1, *Menu Lag analyzer
lists* montre le mieux la nouveauté ; à toi de choisir.

## Marche à suivre

- **Modrinth** : page du projet › *Gallery* › pour chaque ligne, supprimer l'ancienne image puis *Upload an image*
  avec le fichier, le titre et la légende ci-dessus (champ *Order* = #) ; ajouter la n° 6.
- **CurseForge** : *Manage project* › *Images* › même chose (titre et légende), ancienne image supprimée, n° 6 ajoutée.
- La description CurseForge (`docs/curseforge-description.md`) affiche les captures depuis GitHub. Depuis la
  numérotation des fichiers (`01-…` à `14-…`), les liens ont changé : recoller cette description sur CurseForge et
  Modrinth, sinon leurs images ne s'affichent plus.

## Réponse au joueur CurseForge (Forge 1.20.1, pack Create)

À envoyer une fois la 0.6.1 en ligne sur CurseForge (publication en une seule passe, à la fin).

> Thanks a lot for the report, it helped. You were right: the lag analyzer did measure block entities, but entities
> filled the whole "costliest" list, so blocks never showed up. Polycore 0.6.1 now shows two separate lists in
> *Lag analyzer*: the costliest entities and the costliest block entities, each with its position and a TP button,
> so a laggy Create contraption, hopper chain or spawner can be found right away. It is out for every supported
> Minecraft version and loader, 1.20.1 Forge included.
>
> About the crash when clicking "Compute": the stack trace points to Collections of Optimizations, which is not
> compatible with your version of FTB Chunks. It does not come from Polycore, so the fix has to come from that mod
> (or from removing one of the two). Polycore itself has nothing to change there.
