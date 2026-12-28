# Guide de test — Polycore 0.6.3

Polycore 0.6.3 existe pour Minecraft 1.18.2 → 26.4.1, sur NeoForge, Fabric et Forge : 47 jars, un par loader et par
plage de versions. Le tableau jar → versions est dans `deliverable/README.md`, les jars eux-mêmes dans
`deliverable/` (ou sur CurseForge / Modrinth).

## Lancer

1. Installer Minecraft et le loader voulu pour la version testée (NeoForge, Forge, ou Fabric Loader + **Fabric API**).
   Java : 17 jusqu'à 1.20.4, 21 de 1.20.5 à 1.21.11, 25 pour 26.x.
2. Copier le jar Polycore de cette version dans `mods/` :
   - du **serveur** (serveur dédié, ou rien de plus en solo) : toutes les optimisations ;
   - du **client** : menu (touche **K**), HUD et notifications en plus.
3. Démarrer. Le journal du serveur ne montre aucune exception Polycore (la plupart des jars écrivent aussi une ligne
   `Hooks applied: N`, le nombre de points du jeu où Polycore s'est accroché).

## Commandes et touches

| Touche / commande | Effet |
|---|---|
| **K** | Ouvre le menu Polycore (client avec le mod) |
| `/polycore` (`/pc`) | Menu ; menu en coffre si le client n'a pas le mod ; résumé texte dans la console |
| `/polycore bench 8` | Banc A/B : chunks/s sans puis avec Polycore (monde de test) |
| `/polycore hash 4` | Empreinte de parité des blocs autour du joueur |
| `/polycore pregen start 32` · `stop` · `status` | Prégénération autour du joueur |
| `/polycore lag analyze 30` | Analyse détaillée du lag |
| `/polycore toggle <id> false` · `/polycore reload` | Coupe une optimisation ; relit `config/polycore.json` |
| `/polycore exception <conflicts\|forceoff\|guard> <add\|remove\|list> [valeur]` | Exceptions (0.6.0) : mod ignoré par la détection de conflits, optimisation forcée à off, mod ou entité exclu du TPS Guard |
| `/polycore conflicts` | Ce qu'un autre mod garde (optimisation ou chemin de recherche de structures), quel mod et pourquoi (0.6.1) |

Liste complète : section *Commands* du `README.md`.

## À tester à la main

Cocher pour chaque loader au moins une version (idéalement la plus ancienne et la plus récente de chaque jar).

- [ ] **Serveur seul** : le serveur démarre et s'arrête (`/stop`) sans erreur ; `/polycore` dans la console affiche le
      résumé ; un joueur **sans** Polycore se connecte, et `/polycore` (opérateur) ouvre le menu en coffre.
- [ ] **Client + serveur** : la touche K ouvre le menu ; pages *This game* et *Server* (tableau de bord, Optimizations,
      TPS Guard, Lag analyzer, Tools, Reports, Settings, Exceptions, About) lisibles en 1920×1080 **et** dans une petite fenêtre ; un réglage changé dans
      le menu est gardé après redémarrage.
- [ ] **HUD** : activé dans les préférences, il affiche TPS, chunks/s et temps de tick en haut à gauche.
- [ ] **Client Polycore sur un serveur sans Polycore** : connexion normale, les pages serveur expliquent que le serveur
      n'a pas le mod.
- [ ] **Solo** : nouveau monde, menu complet modifiable sans triches.
- [ ] **Parité vanilla** (procédure *Checking vanilla parity* du README) : même graine, optimisations allumées puis
      éteintes, `/polycore hash 4` au même endroit → les empreintes *terrain* sont identiques.
- [ ] **Banc** : `/polycore bench 8` dans un monde de test → rapport dans `polycore-reports/`, gain affiché.
- [ ] **Prégénération** : `/polycore pregen start 32` va au bout ; le mode « Keep TPS stable » ralentit quand le
      serveur rame.
- [ ] **Analyseur de lag et TPS Guard** : beaucoup d'entités (ex. 500 poulets) → l'analyse détaillée les liste avec
      leurs coordonnées, la téléportation fonctionne ; le TPS Guard active ses mesures puis les retire quand ça va mieux.
- [ ] **Exceptions (0.6.0)** : en opérateur, `/polycore exception forceoff add` (Tab propose les optimisations) puis
      une optimisation, ex. `ITEM_MERGE` (fusion d'items) → elle passe à « off by config » dans la console et sur la page *Optimizations*
      du menu, sans redémarrage ; `/polycore exception guard add minecraft:villager` puis beaucoup de villageois → le
      TPS Guard ne les ralentit ni ne les fusionne ; `/polycore exception conflicts add <mod>` (Tab propose les mods
      chargés). La page **Exceptions** du menu montre les trois listes ; `config/polycore.json` les contient après
      redémarrage ; `remove` et `list` font ce qu'ils disent. Un `polycore.json` de la 0.5.1 est relu sans perte.
- [ ] **Conflits compatibles (0.6.0)** : avec un mod qui ajoute seulement du code à côté d'une optimisation (ex.
      Clumps pour la fusion d'items : il remplace la fusion d'XP), l'optimisation non remplacée reste allumée et la
      console écrit « compatible » ; l'optimisation réellement remplacée est coupée avec la raison (type de changement
      et nom du mod). Avec C2ME (Fabric), le pool de génération, les aquifères rapides et la distance de simulation se
      coupent, chacun avec sa raison.
- [ ] **Exception proposée par l'analyseur (0.6.0)** : un seul mod ou type d'entité qui prend la moitié du temps (ex.
      500 poulets) → `/polycore lag analyze 30` affiche la commande `/polycore exception guard add minecraft:chicken`,
      avec un bouton Copier dans le menu ; rien n'est appliqué tant qu'on ne la lance pas.
- [ ] **Petite machine (0.6.0)** : serveur lancé avec `-XX:ActiveProcessorCount=1` → la console et le menu affichent
      « single core: parallel generation off, no gain », le monde se génère normalement ; avec 2 cœurs, la génération
      parallèle reste allumée.
- [ ] **Gains (0.6.0 = 0.5.1)** : `/polycore bench 8` montre la génération plus rapide que sans Polycore (environ 50 %
      sur une machine à plusieurs cœurs) ; pas de gain supplémentaire à attendre par rapport à la 0.5.1.
- [ ] **Pré-génération sur un serveur vide** (1.21.2 et plus, 0.6.0) : `polycore pregen start 32` lancé depuis la
      console sans joueur connecté va au bout à vitesse normale, puis le serveur se remet en pause.
- [ ] **Analyse de lag avec un mod à tickers sans position** (correctif 0.5.1, rapport CurseForge du 2026-12-07) :
      serveur dédié NeoForge 26.3 (puis une version de chaque loader) avec un mod technique qui ajoute des blocs à
      ticker (machines, tuyaux…) ; poser plusieurs de ces blocs, lancer `/polycore lag analyze 30` → le serveur ne
      plante plus (plus de `NullPointerException` dans `LagCapture.finish`), le rapport s'affiche, les blocs à
      position connue y sont listés avec leurs coordonnées et le temps des autres reste compté dans la section
      *Block entities*. Avec la 0.5.0, le même essai pouvait faire planter le serveur.
- [ ] **Analyse de lag à deux listes (0.6.1, rapport CurseForge du 2026-12-12)** : serveur Forge 1.20.1 (la version
      du joueur), puis une version de chaque loader ; poser une vingtaine d'entonnoirs chargés **et** beaucoup de mobs
      (ex. 300 cochons), lancer l'analyse détaillée (menu *Lag analyzer* › Compute, ou `/polycore lag analyze 30`) →
      la page montre deux listes, « Costliest entities » et « Costliest block entities » : les entonnoirs sont dans
      la seconde même quand les cochons coûtent bien plus ; chaque ligne a sa position et un bouton de téléportation
      (opérateur) ; le rapport de `polycore-reports/` (section *Costliest sources*) liste les deux, chaque ligne
      marquée `entity` ou `block entity`.
- [ ] **Block entities moddées dans l'analyse de lag (0.6.2)** : pack Forge 1.20.1 avec Create (ou un autre mod à
      machines), quelques machines **en marche** (ex. ventilateurs Create alimentés par un moteur) à côté d'entonnoirs,
      Analyze now → « Costliest block entities » liste les machines moddées (`create:encased_fan`…) avec les entonnoirs,
      chacune une seule fois à sa position. Les machines à l'arrêt coûtent presque rien et peuvent rester hors du top 10.
- [ ] **Recherche de structures sans gel (0.6.1)** : dans un monde normal (idéalement un pack moddé avec des structures
      moddées), `/locate structure minecraft:village_plains`, puis `/locate biome` d'un biome lointain ou absent, une
      carte achetée à un cartographe, un œil de l'Ender lancé, un dauphin nourri → le serveur ne gèle pas pendant la
      recherche (les autres joueurs bougent, le TPS ne tombe pas), et le résultat est le même qu'avec
      `asyncLocate.enabled` coupé (menu, page Tick) : même coordonnées, même carte une fois remplie.
- [ ] **Le serveur ne gèle plus pendant une recherche (0.6.3, rapport CurseForge du 2026-12-27)** : NeoForge 26.1.2 (la
      version du joueur), puis une version de chaque loader, en opérateur, avec `"asyncLocateEnabled": true` dans
      `config/polycore.json` (défaut) ; lancer `/polycore pregen start 64` et, pendant que le monde se génère, une
      trentaine de `/locate structure` de suite (`minecraft:village_plains`, `minecraft:stronghold`,
      `minecraft:mansion`… ; en 1.18.2 : `/locate minecraft:village_plains`) → chaque commande répond, les chunks
      continuent d'arriver, `/polycore pregen status` avance, `/stop` s'arrête proprement. Le gel d'origine était rare :
      un essai réussi avec la 0.6.2 est possible et ne veut pas dire qu'elle était saine.
- [ ] **Changer de monde pendant une recherche (0.6.3)** : en solo, triches activées dans les deux mondes, lancer
      `/locate biome` d'un biome lointain (en 1.18.2 : `/locatebiome`), quitter aussitôt vers le menu, ouvrir un autre monde, puis `/locate structure minecraft:village_plains` → la réponse
      arrive. Avec la 0.6.2, plus aucune recherche ne répondait avant le redémarrage du jeu. Une carte au trésor encore
      en recherche à la fermeture disparaît (coffre ou offre du cartographe) au lieu de rester vierge ; une carte déjà
      prise ou achetée reste vierge.
- [ ] **Compatibilité de la recherche (0.6.1)** : avec **Async Locator** (ou Async Locator Refined) installé, la console
      écrit que les chemins qu'il change lui sont laissés ; `/polycore conflicts` liste chaque chemin, le mod qui le
      garde et la commande pour forcer ; les chemins qu'il ne touche pas restent à Polycore ; aucun double résultat,
      aucun crash. Même essai avec un mod qui change `/locate` ou le placement des structures.
- [ ] **Licence (0.6.1)** : page *About* du menu → la licence Polycore (modpacks et server packs autorisés avec crédit
      et lien vers le GitHub), et non plus « MIT ».
- [ ] **Minecraft 26.4 et 26.4.1 (0.6.1, 0.6.2)** : serveur et client NeoForge, Fabric et Forge 26.4 **et** 26.4.1
      avec le même jar `-26.4-26.4.1-` : démarrage, menu K, `/polycore hash`, analyse de lag (trémies dans « Costliest
      block entities »). En solo sans triches, `/polycore` marche tant que le monde n'est pas ouvert au LAN.
- [ ] **Jars élargis le 2026-11-10** (versions ajoutées par un contournement de loader, à essayer en priorité) :
      Forge 1.19 (MixinExtras fusionné, jar 1.19–1.19.2), Forge 1.20.3 (jar 1.20.2–1.20.4), Forge 1.21 (jar 1.21–1.21.1),
      Forge 1.21.6 et 1.21.7 (HUD dans la couche du chat, jar 1.21.6–1.21.8), Forge 1.21.9 (`/stop` s'arrête bien, jar
      1.21.9–1.21.10), NeoForge 1.21.6 (réseau du menu, jar 1.21.6–1.21.8), NeoForge 1.20.2 et 1.20.3 (nouveau jar
      `polycore-neoforge-1.20.2-1.20.3-0.6.3.jar`) : serveur, menu K, HUD et réseau comme ci-dessus.
- [ ] **Mauvaise version** : un jar posé sur une version hors de sa plage est refusé proprement par le loader
      (message clair, pas de crash au milieu du jeu).
- [ ] **Fabric sans Fabric API** : le loader refuse de démarrer et nomme la dépendance manquante.
- [ ] **Autre mod d'optimisation** (ex. un mod de génération de chunks) : l'optimisation concernée reste éteinte et
      le menu nomme le mod et la méthode en conflit.
- [ ] **Pages CurseForge et Modrinth** : chaque fichier affiche le bon loader, les bonnes versions et le type Release.

## Point connu

Sur **Forge 1.18.2**, un client *vanilla* lancé directement sur l'adresse du serveur (`--server`, connexion pendant le
chargement des modèles) peut planter : c'est un bug du client vanilla 1.18.2, reproduit sans Polycore. Se connecter
depuis le menu Multijoueur l'évite.

Sur **NeoForge 26.4** (build 26.4.0.25-beta), un client vanilla est parfois refusé à la connexion ; une nouvelle
tentative passe. C'est un bug de la build bêta de NeoForge, sans lien avec Polycore (vu aussi sans échange réseau du
mod).

## Tests automatiques (développeurs)

Dans le dossier d'une branche : `./gradlew build` puis les game tests (`:neoforge:runGameTestServer`,
`:forge:runGameTestServer`, `:fabric:runGametest`) : au moins 11 tests doivent passer sur chaque loader. La CI GitHub
(`.github/workflows/build.yml`) construit chaque loader à chaque push.
