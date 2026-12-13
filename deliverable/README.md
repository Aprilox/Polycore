# Polycore 0.6.1 — livraison

Ce dossier contient les **47 jars Polycore 0.6.1** publiés sur CurseForge et Modrinth : un jar par loader et par plage
de versions de Minecraft, de 1.18.2 à 26.4. Ce sont les fichiers téléchargés depuis Modrinth, octet pour octet
(sha1 contrôlé par l'API, liste dans `SHA1SUMS.txt`). Les jars ne sont pas suivis par git : on les retrouve sur
<https://modrinth.com/mod/polycore/versions> et <https://www.curseforge.com/minecraft/mc-mods/polycore/files>.

**Nouveau en 0.6.1** (détail : section 0.6.1 du `CHANGELOG.md`) :
- **Analyse de lag à deux listes** : l'analyse détaillée garde les 10 entités et les 10 block entities les plus
  coûteuses ; le menu les montre dans deux listes (« Costliest entities », « Costliest block entities »), chacune avec
  sa position et un bouton de téléportation pour les opérateurs. Les block entities (entonnoirs, machines Create…) ne
  sont plus cachées par les mobs. Le rapport liste les deux.
- **Recherche de structures sans gel** : `/locate structure`, `/locate biome`, les cartes des coffres et des
  cartographes, l'œil de l'Ender et les dauphins cherchent sur un fil en arrière-plan au lieu de geler le serveur
  (mesuré dans un pack NeoForge de 104 mods : jusqu'à 5,8 s de gel évitées). Même résultat que vanilla. Réglage
  `asyncLocate.enabled` (menu, page Tick ; actif par défaut, coupé sous 2 cœurs). Un mod qui change un de ces chemins
  (Async Locator, un mod de `/locate`…) le garde ; Polycore garde les autres. `/polycore conflicts` dit qui garde quoi.
- **Minecraft 26.4** sur NeoForge, Fabric et Forge (Java 25) ; la 26.3 garde son propre jar.
- **Licence** : les modpacks et server packs peuvent inclure Polycore sans demander, avec un crédit et un lien vers
  <https://github.com/Aprilox/Polycore> ; la page About du menu affiche la bonne licence.

Les 0.5.0, 0.5.1 et 0.6.0 restent en ligne sur les deux sites pour les modpacks qui les utilisent.

Installation : copier **le seul** jar qui correspond au loader et à la version de Minecraft dans le dossier `mods/`
du serveur (toutes les optimisations) et, si l'on veut le menu (touche K) et le HUD, dans celui du client. Fabric
demande aussi **Fabric API**. Tester à la main : voir `../TEST_GUIDE.md`.

| Minecraft | NeoForge | Fabric (+ Fabric API) | Forge | Java |
|---|---|---|---|---|
| 26.4 | `polycore-neoforge-26.4-0.6.1.jar` | `polycore-fabric-26.4-0.6.1.jar` | `polycore-forge-26.4-0.6.1.jar` | 25 |
| 26.3 | `polycore-neoforge-26.3-0.6.1.jar` | `polycore-fabric-26.3-0.6.1.jar` | `polycore-forge-26.3-0.6.1.jar` | 25 |
| 26.2 | `polycore-neoforge-26.2-0.6.1.jar` | `polycore-fabric-26.2-0.6.1.jar` | `polycore-forge-26.2-0.6.1.jar` | 25 |
| 26.1 – 26.1.2 | `polycore-neoforge-26.1-26.1.2-0.6.1.jar` | `polycore-fabric-26.1-26.1.2-0.6.1.jar` | `polycore-forge-26.1-26.1.2-0.6.1.jar` | 25 |
| 1.21.11 | `polycore-neoforge-1.21.11-0.6.1.jar` | `polycore-fabric-1.21.11-0.6.1.jar` | `polycore-forge-1.21.11-0.6.1.jar` | 21 |
| 1.21.9 – 1.21.10 | `polycore-neoforge-1.21.9-1.21.10-0.6.1.jar` | `polycore-fabric-1.21.9-1.21.10-0.6.1.jar` | `polycore-forge-1.21.9-1.21.10-0.6.1.jar` | 21 |
| 1.21.6 – 1.21.8 | `polycore-neoforge-1.21.6-1.21.8-0.6.1.jar` | `polycore-fabric-1.21.6-1.21.8-0.6.1.jar` | `polycore-forge-1.21.6-1.21.8-0.6.1.jar` | 21 |
| 1.21.5 | `polycore-neoforge-1.21.5-0.6.1.jar` | `polycore-fabric-1.21.5-0.6.1.jar` | `polycore-forge-1.21.5-0.6.1.jar` | 21 |
| 1.21.2 – 1.21.4 | `polycore-neoforge-1.21.2-1.21.4-0.6.1.jar` | `polycore-fabric-1.21.2-1.21.4-0.6.1.jar` | `polycore-forge-1.21.3-1.21.4-0.6.1.jar` | 21 |
| 1.21 – 1.21.1 | `polycore-neoforge-1.21-1.21.1-0.6.1.jar` | `polycore-fabric-1.21-1.21.1-0.6.1.jar` | `polycore-forge-1.21-1.21.1-0.6.1.jar` | 21 |
| 1.20.5 – 1.20.6 | `polycore-neoforge-1.20.5-1.20.6-0.6.1.jar` | `polycore-fabric-1.20.5-1.20.6-0.6.1.jar` | `polycore-forge-1.20.6-0.6.1.jar` (1.20.6) | 21 |
| 1.20.2 – 1.20.4 | `polycore-neoforge-1.20.4-0.6.1.jar` (1.20.4), `polycore-neoforge-1.20.2-1.20.3-0.6.1.jar` (1.20.2 – 1.20.3) | `polycore-fabric-1.20.2-1.20.4-0.6.1.jar` | `polycore-forge-1.20.2-1.20.4-0.6.1.jar` | 17 |
| 1.20 – 1.20.1 | — | `polycore-fabric-1.20-1.20.1-0.6.1.jar` | `polycore-forge-1.20-1.20.1-0.6.1.jar` | 17 |
| 1.19.4 | — | `polycore-fabric-1.19.4-0.6.1.jar` | `polycore-forge-1.19.4-0.6.1.jar` | 17 |
| 1.19.3 | — | `polycore-fabric-1.19.3-0.6.1.jar` | `polycore-forge-1.19.3-0.6.1.jar` | 17 |
| 1.19 – 1.19.2 | — | `polycore-fabric-1.19-1.19.2-0.6.1.jar` | `polycore-forge-1.19-1.19.2-0.6.1.jar` | 17 |
| 1.18.2 | — | `polycore-fabric-1.18.2-0.6.1.jar` | `polycore-forge-1.18.2-0.6.1.jar` | 17 |

Une version entre parenthèses est la partie de la ligne couverte par ce jar ; « — » : NeoForge n'existe pas pour ces
versions. Les versions absentes (1.18 et 1.18.1 hors gamme ; Forge 1.20.5 et 1.21.2, pour lesquelles aucune build Forge n'existe) et leur raison sont dans la
section *Versions and branches* du `README.md` principal. Fabric Loader minimum : 0.14.21 jusqu'à 1.20.4, 0.16.0
ensuite.

Contrôler les fichiers (Git Bash ou Linux) : `cd deliverable && sha1sum -c SHA1SUMS.txt`.
