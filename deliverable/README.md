# Polycore 0.6.3 — livraison

Ce dossier contient les **47 jars Polycore 0.6.3** envoyés sur CurseForge et Modrinth : un jar par loader et par plage
de versions de Minecraft, de 1.18.2 à 26.4.1. Ils sont identiques, octet pour octet, aux fichiers envoyés (sha1
contrôlé sur les deux sites, liste dans `SHA1SUMS.txt`). Les jars ne sont pas suivis par git : on les retrouve sur
<https://www.curseforge.com/minecraft/mc-mods/polycore/files> et, une fois la page approuvée par Modrinth, sur
<https://modrinth.com/mod/polycore/versions>.

**Nouveau en 0.6.3** (détail : section 0.6.3 du `CHANGELOG.md`) — mise à jour conseillée à tous :
- **Correctif : le serveur pouvait geler pour de bon pendant une recherche de structure.** La recherche en arrière-plan
  (`asyncLocateEnabled`, active par défaut depuis la 0.6.1) et le serveur écrivaient en même temps dans les mêmes tables
  de Minecraft. Toutes les versions de Minecraft étaient touchées.
- **Correctif : quitter un monde pendant une recherche pouvait bloquer toutes les recherches suivantes** jusqu'au
  redémarrage du jeu. Chaque monde a maintenant son propre fil de recherche.

Rappel de la 0.6.2 : block entities chronométrées dans leur propre ticker (la liste « Costliest block entities » se
remplit même quand un autre mod remplace la boucle du monde) ; Minecraft 26.4.1 sur les trois loaders.

Rappel de la 0.6.1 : analyse de lag à deux listes dans le menu (« Costliest entities », « Costliest block entities »,
le rapport de `polycore-reports/` les liste ensemble, chaque ligne marquée `entity` ou `block entity`), recherche de
structures sans gel (`asyncLocate.enabled`), licence qui autorise les modpacks et server packs avec un crédit et un
lien vers <https://github.com/Aprilox/Polycore>.

Les 0.5.0, 0.5.1, 0.6.0, 0.6.1 et 0.6.2 restent en ligne sur les deux sites pour les modpacks qui les utilisent.

Installation : copier **le seul** jar qui correspond au loader et à la version de Minecraft dans le dossier `mods/`
du serveur (toutes les optimisations) et, si l'on veut le menu (touche K) et le HUD, dans celui du client. Fabric
demande aussi **Fabric API**. Tester à la main : voir `../TEST_GUIDE.md`.

| Minecraft | NeoForge | Fabric (+ Fabric API) | Forge | Java |
|---|---|---|---|---|
| 26.4 – 26.4.1 | `polycore-neoforge-26.4-26.4.1-0.6.3.jar` | `polycore-fabric-26.4-26.4.1-0.6.3.jar` | `polycore-forge-26.4-26.4.1-0.6.3.jar` | 25 |
| 26.3 | `polycore-neoforge-26.3-0.6.3.jar` | `polycore-fabric-26.3-0.6.3.jar` | `polycore-forge-26.3-0.6.3.jar` | 25 |
| 26.2 | `polycore-neoforge-26.2-0.6.3.jar` | `polycore-fabric-26.2-0.6.3.jar` | `polycore-forge-26.2-0.6.3.jar` | 25 |
| 26.1 – 26.1.2 | `polycore-neoforge-26.1-26.1.2-0.6.3.jar` | `polycore-fabric-26.1-26.1.2-0.6.3.jar` | `polycore-forge-26.1-26.1.2-0.6.3.jar` | 25 |
| 1.21.11 | `polycore-neoforge-1.21.11-0.6.3.jar` | `polycore-fabric-1.21.11-0.6.3.jar` | `polycore-forge-1.21.11-0.6.3.jar` | 21 |
| 1.21.9 – 1.21.10 | `polycore-neoforge-1.21.9-1.21.10-0.6.3.jar` | `polycore-fabric-1.21.9-1.21.10-0.6.3.jar` | `polycore-forge-1.21.9-1.21.10-0.6.3.jar` | 21 |
| 1.21.6 – 1.21.8 | `polycore-neoforge-1.21.6-1.21.8-0.6.3.jar` | `polycore-fabric-1.21.6-1.21.8-0.6.3.jar` | `polycore-forge-1.21.6-1.21.8-0.6.3.jar` | 21 |
| 1.21.5 | `polycore-neoforge-1.21.5-0.6.3.jar` | `polycore-fabric-1.21.5-0.6.3.jar` | `polycore-forge-1.21.5-0.6.3.jar` | 21 |
| 1.21.2 – 1.21.4 | `polycore-neoforge-1.21.2-1.21.4-0.6.3.jar` | `polycore-fabric-1.21.2-1.21.4-0.6.3.jar` | `polycore-forge-1.21.3-1.21.4-0.6.3.jar` (1.21.3 – 1.21.4) | 21 |
| 1.21 – 1.21.1 | `polycore-neoforge-1.21-1.21.1-0.6.3.jar` | `polycore-fabric-1.21-1.21.1-0.6.3.jar` | `polycore-forge-1.21-1.21.1-0.6.3.jar` | 21 |
| 1.20.5 – 1.20.6 | `polycore-neoforge-1.20.5-1.20.6-0.6.3.jar` | `polycore-fabric-1.20.5-1.20.6-0.6.3.jar` | `polycore-forge-1.20.6-0.6.3.jar` (1.20.6) | 21 |
| 1.20.2 – 1.20.4 | `polycore-neoforge-1.20.4-0.6.3.jar` (1.20.4), `polycore-neoforge-1.20.2-1.20.3-0.6.3.jar` (1.20.2 – 1.20.3) | `polycore-fabric-1.20.2-1.20.4-0.6.3.jar` | `polycore-forge-1.20.2-1.20.4-0.6.3.jar` | 17 |
| 1.20 – 1.20.1 | — | `polycore-fabric-1.20-1.20.1-0.6.3.jar` | `polycore-forge-1.20-1.20.1-0.6.3.jar` | 17 |
| 1.19.4 | — | `polycore-fabric-1.19.4-0.6.3.jar` | `polycore-forge-1.19.4-0.6.3.jar` | 17 |
| 1.19.3 | — | `polycore-fabric-1.19.3-0.6.3.jar` | `polycore-forge-1.19.3-0.6.3.jar` | 17 |
| 1.19 – 1.19.2 | — | `polycore-fabric-1.19-1.19.2-0.6.3.jar` | `polycore-forge-1.19-1.19.2-0.6.3.jar` | 17 |
| 1.18.2 | — | `polycore-fabric-1.18.2-0.6.3.jar` | `polycore-forge-1.18.2-0.6.3.jar` | 17 |

Une version entre parenthèses est la partie de la ligne couverte par ce jar ; « — » : NeoForge n'existe pas pour ces
versions. Les versions absentes (1.18 et 1.18.1 hors gamme ; Forge 1.20.5 et 1.21.2, pour lesquelles aucune build Forge n'existe) et leur raison sont dans la
section *Versions and branches* du `README.md` principal. Fabric Loader minimum : 0.14.21 jusqu'à 1.20.4, 0.16.0
ensuite.

Contrôler les fichiers (Git Bash ou Linux) : `cd deliverable && sha1sum -c SHA1SUMS.txt`.
