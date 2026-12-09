# Polycore 0.6.0 — livraison

Ce dossier contient les **44 jars Polycore 0.6.0** publiés sur CurseForge et Modrinth : un jar par loader et par plage
de versions de Minecraft, de 1.18.2 à 26.3. Ce sont les fichiers téléchargés depuis Modrinth, octet pour octet
(sha1 contrôlé par l'API, liste dans `SHA1SUMS.txt`). Les jars ne sont pas suivis par git : on les retrouve sur
<https://modrinth.com/mod/polycore/versions> et <https://www.curseforge.com/minecraft/mc-mods/polycore/files>.

**Nouveau en 0.6.0** (détail : section 0.6.0 du `CHANGELOG.md`) :
- **Exceptions dans la config** : trois listes de `config/polycore.json` — `conflictIgnoredMods` (les changements de ce
  mod ne coupent jamais une optimisation), `conflictForcedOff` (garde une optimisation coupée ; le menu et la console
  affichent « off by config ») et `guardExclusions` (mod ou entité que le TPS Guard ne ralentit ni ne fusionne jamais).
  Modifiables en jeu par `/polycore exception <conflicts|forceoff|guard> <add|remove|list> [valeur]`, appliquées tout
  de suite, sans redémarrage. Nouvelle page **Exceptions** dans le menu (touche K).
- **Moins de conflits avec les autres mods** : un mod qui ajoute seulement du code à côté de celui de Polycore
  (`@Inject`) ne coupe plus l'optimisation (noté « compatible » dans la console) ; seul un mod qui remplace le même code
  la coupe encore, avec le type de changement dans la raison.
- **L'analyseur de lag propose l'exception** quand un mod ou un type d'entité prend au moins la moitié du temps mesuré
  (commande exacte dans le menu avec un bouton Copier, la console, le chat et le rapport ; jamais appliquée seule).
- **Petites machines** : sous 2 cœurs, la génération parallèle est coupée par défaut (aucun gain mesuré à 1 cœur ;
  réglable par `parallelMinCores`), le reste reste actif.
- **Pré-génération sur un serveur vide** (1.21.2 et plus) : le serveur ne se met plus en pause pendant qu'elle tourne.
- **Performance** : pas de nouveau gain de vitesse ; la génération de chunks reste environ 50 % plus rapide que vanilla,
  comme en 0.5.1, et le coût propre de Polycore est sous 1 % du tick. Testée sans erreur dans trois modpacks (Create
  109 mods NeoForge 1.21.1, Asphalt Fabric 26.3 avec C2ME, Create Live 5 Forge 1.20.1).

Les 0.5.0 et 0.5.1 restent en ligne sur les deux sites pour les modpacks qui les utilisent.

Installation : copier **le seul** jar qui correspond au loader et à la version de Minecraft dans le dossier `mods/`
du serveur (toutes les optimisations) et, si l'on veut le menu (touche K) et le HUD, dans celui du client. Fabric
demande aussi **Fabric API**. Tester à la main : voir `../TEST_GUIDE.md`.

| Minecraft | NeoForge | Fabric (+ Fabric API) | Forge | Java |
|---|---|---|---|---|
| 26.3 | `polycore-neoforge-26.3-0.6.0.jar` | `polycore-fabric-26.3-0.6.0.jar` | `polycore-forge-26.3-0.6.0.jar` | 25 |
| 26.2 | `polycore-neoforge-26.2-0.6.0.jar` | `polycore-fabric-26.2-0.6.0.jar` | `polycore-forge-26.2-0.6.0.jar` | 25 |
| 26.1 – 26.1.2 | `polycore-neoforge-26.1-26.1.2-0.6.0.jar` | `polycore-fabric-26.1-26.1.2-0.6.0.jar` | `polycore-forge-26.1-26.1.2-0.6.0.jar` | 25 |
| 1.21.11 | `polycore-neoforge-1.21.11-0.6.0.jar` | `polycore-fabric-1.21.11-0.6.0.jar` | `polycore-forge-1.21.11-0.6.0.jar` | 21 |
| 1.21.9 – 1.21.10 | `polycore-neoforge-1.21.9-1.21.10-0.6.0.jar` | `polycore-fabric-1.21.9-1.21.10-0.6.0.jar` | `polycore-forge-1.21.9-1.21.10-0.6.0.jar` | 21 |
| 1.21.6 – 1.21.8 | `polycore-neoforge-1.21.6-1.21.8-0.6.0.jar` | `polycore-fabric-1.21.6-1.21.8-0.6.0.jar` | `polycore-forge-1.21.6-1.21.8-0.6.0.jar` | 21 |
| 1.21.5 | `polycore-neoforge-1.21.5-0.6.0.jar` | `polycore-fabric-1.21.5-0.6.0.jar` | `polycore-forge-1.21.5-0.6.0.jar` | 21 |
| 1.21.2 – 1.21.4 | `polycore-neoforge-1.21.2-1.21.4-0.6.0.jar` | `polycore-fabric-1.21.2-1.21.4-0.6.0.jar` | `polycore-forge-1.21.3-1.21.4-0.6.0.jar` | 21 |
| 1.21 – 1.21.1 | `polycore-neoforge-1.21-1.21.1-0.6.0.jar` | `polycore-fabric-1.21-1.21.1-0.6.0.jar` | `polycore-forge-1.21-1.21.1-0.6.0.jar` | 21 |
| 1.20.5 – 1.20.6 | `polycore-neoforge-1.20.5-1.20.6-0.6.0.jar` | `polycore-fabric-1.20.5-1.20.6-0.6.0.jar` | `polycore-forge-1.20.6-0.6.0.jar` (1.20.6) | 21 |
| 1.20.2 – 1.20.4 | `polycore-neoforge-1.20.4-0.6.0.jar` (1.20.4), `polycore-neoforge-1.20.2-1.20.3-0.6.0.jar` (1.20.2 – 1.20.3) | `polycore-fabric-1.20.2-1.20.4-0.6.0.jar` | `polycore-forge-1.20.2-1.20.4-0.6.0.jar` | 17 |
| 1.20 – 1.20.1 | — | `polycore-fabric-1.20-1.20.1-0.6.0.jar` | `polycore-forge-1.20-1.20.1-0.6.0.jar` | 17 |
| 1.19.4 | — | `polycore-fabric-1.19.4-0.6.0.jar` | `polycore-forge-1.19.4-0.6.0.jar` | 17 |
| 1.19.3 | — | `polycore-fabric-1.19.3-0.6.0.jar` | `polycore-forge-1.19.3-0.6.0.jar` | 17 |
| 1.19 – 1.19.2 | — | `polycore-fabric-1.19-1.19.2-0.6.0.jar` | `polycore-forge-1.19-1.19.2-0.6.0.jar` | 17 |
| 1.18.2 | — | `polycore-fabric-1.18.2-0.6.0.jar` | `polycore-forge-1.18.2-0.6.0.jar` | 17 |

Une version entre parenthèses est la partie de la ligne couverte par ce jar ; « — » : NeoForge n'existe pas pour ces
versions. Les versions absentes (1.18 et 1.18.1 hors gamme ; Forge 1.20.5 et 1.21.2, pour lesquelles aucune build Forge n'existe) et leur raison sont dans la
section *Versions and branches* du `README.md` principal. Fabric Loader minimum : 0.14.21 jusqu'à 1.20.4, 0.16.0
ensuite.

Contrôler les fichiers (Git Bash ou Linux) : `cd deliverable && sha1sum -c SHA1SUMS.txt`.
