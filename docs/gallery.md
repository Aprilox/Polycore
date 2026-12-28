# Galerie CurseForge et Modrinth — Polycore 0.6.3

Toutes les captures sont dans `branding/screenshots/` : 1920×1080, sans métadonnées, prises par un vrai client
NeoForge 26.4.1 de production avec le jar 0.6.3 publié (serveur dédié, joueur opérateur) le 2026-12-28, en-tête
« v0.6.3 ». CurseForge n'a pas d'API pour la galerie et Modrinth la laisse au propriétaire du projet : le remplacement
se fait à la main, dans l'onglet *Images* de CurseForge et l'onglet *Gallery* de Modrinth.

## Ce qui change par rapport aux images 0.6.1

- Images propres : aucun message de progrès ni notification, tchat masqué, rien dans la main (ni bras, ni barre
  d'objets, ni cœurs : joueur en mode spectateur), en plein jour.
- En-tête « v0.6.3 » sur toutes les pages. Les pages, leurs titres, leurs légendes et leur ordre sont les mêmes : la même
  liste vaut pour CurseForge et pour Modrinth, chaque image remplace celle du même titre, aucune à ajouter ni à retirer. Seule la légende
  du *Dashboard* change : elle précise que le benchmark affiché est une seule mesure.

Le « +71 % » du *Dashboard* (64,8 → 111,1 chunks/s) n'est pas un gain à annoncer : c'est une mesure courte (rayon 10,
441 chunks par phase), prise serveur seul sur un PC occupé, et la troisième prise de photos. La première affichait −2 %
(rayon 3). Trois autres mesures du même jar, la même nuit, ont donné +110 %, −10 % et −17 %.

## Liste des captures (dans cet ordre)

| # | Titre (anglais) | Légende (anglais) | Nouveau fichier | Remplace (en ligne) |
|---|---|---|---|---|
| 1 | HUD Enable | The small always-on HUD: TPS, generation speed, tick time and CPU. | `01-hud-enable.png` | HUD Enable (0.6.1) |
| 2 | Menu Overview | This game: FPS, memory, cores and the Polycore version on both sides. | `02-menu-overview.png` | Menu Overview (0.6.1) |
| 3 | Menu Preferences | Client preferences: notifications, HUD overlay and refresh rate. | `03-menu-preferences.png` | Menu Preferences (0.6.1) |
| 4 | Menu Dashboard | Live chunks/s, tick time, CPU and memory, last A/B benchmark (a single run, results vary) and the state of every optimization. | `04-menu-dashboard.png` | Menu Dashboard (0.6.1) |
| 5 | Menu Lag analyzer | Where the tick time goes, the 30-second detailed analysis and a suggested exception. | `05-menu-lag-analyzer.png` | Menu Lag analyzer (0.6.1) |
| 6 | Menu Lag analyzer lists | The costliest entities and the costliest block entities, in two separate lists, each with its position and a TP button. | `06-menu-lag-analyzer-lists.png` | Menu Lag analyzer lists (0.6.1) |
| 7 | Menu TPS Guard | Steps that only act while the server lags, from the least visible to the most visible. | `07-menu-tps-guard.png` | Menu TPS Guard (0.6.1) |
| 8 | Menu Optimizations | Every optimization with its state, what it does and a switch to turn it off. | `08-menu-optimizations.png` | Menu Optimizations (0.6.1) |
| 9 | Menu Exceptions | Exception lists: mods that never turn an optimization off, optimizations kept off and what the TPS Guard leaves alone. | `09-menu-exceptions.png` | Menu Exceptions (0.6.1) |
| 10 | Menu Profiler | Time spent in each world generation stage, to find the bottleneck. | `10-menu-profiler.png` | Menu Profiler (0.6.1) |
| 11 | Menu Tools | Pre-generation, A/B benchmark and parity fingerprint. | `11-menu-tools.png` | Menu Tools (0.6.1) |
| 12 | Menu Reports | Saved lag analyses, benchmarks and parity hashes. | `12-menu-reports.png` | Menu Reports (0.6.1) |
| 13 | Menu Settings | Server settings: worldgen pool, threads, priority and the background structure search. | `13-menu-settings.png` | Menu Settings (0.6.1) |
| 14 | Menu About | Version, author, license and credits. | `14-menu-about.png` | Menu About (0.6.1) |

Image mise en avant (*featured*) : *Menu Dashboard*, comme aujourd'hui sur Modrinth.

## Marche à suivre

- **Modrinth** : page du projet › *Gallery* › pour chaque ligne, supprimer l'ancienne image puis *Upload an image*
  avec le fichier, le titre et la légende ci-dessus (champ *Order* = #).
- **CurseForge** : *Manage project* › *Images* › même chose (titre et légende), ancienne image supprimée.
- La description CurseForge (`docs/curseforge-description.md`) affiche les captures depuis GitHub, aux mêmes adresses :
  rien à recoller, elles se mettent à jour seules.

## Réponse au joueur CurseForge (Forge 1.20.1, pack Create)

La 0.6.1 et les suivantes sont en ligne : ce texte peut partir tel quel s'il n'a pas encore été envoyé.

> Thanks a lot for the report, it helped. You were right: the lag analyzer did measure block entities, but entities
> filled the whole "costliest" list, so blocks never showed up. Polycore 0.6.1 now shows two separate lists in
> *Lag analyzer*: the costliest entities and the costliest block entities, each with its position and a TP button,
> so a laggy Create contraption, hopper chain or spawner can be found right away. It is out for every supported
> Minecraft version and loader, 1.20.1 Forge included.
>
> About the crash when clicking "Compute": the stack trace points to Collections of Optimizations, which is not
> compatible with your version of FTB Chunks. It does not come from Polycore, so the fix has to come from that mod
> (or from removing one of the two). Polycore itself has nothing to change there.
