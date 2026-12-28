# Polycore : feuille de route

Objectif : **ne jamais descendre sous 20 TPS** (un tick ≤ 50 ms), sans dégrader le jeu, pour remplacer
Adaptive Performance Tweaks (APT) sur le serveur « ALLER LA PITIE ».

## Constat

Ce qui consomme les 50 ms d'un tick sur un pack comme ALLER LA PITIE :

| Source | Couvert par Polycore aujourd'hui ? |
|---|---|
| Génération et chargement des chunks (exploration) | ✅ Oui : pool worldgen, surface/carvers en parallèle, pré-génération. Mesuré : MSPT 30 → 10 ms pendant la génération. |
| Machines Create, contraptions, physique (Create Aeronautics, Sable) | ❌ Non |
| Entités : mobs, IA, items au sol, apparitions | ❌ Non |
| Redstone, fermes | ❌ Non |

**APT** gagne des TPS en **faisant moins** : distance de vue et de simulation réduites, IA des mobs lointains
ralentie, apparitions limitées, chargement des chunks freiné (1 tick sur 2/4/8 sous charge). Efficace, mais
visible en jeu, et son frein sur les chunks va à l'encontre de Polycore.

**Polycore** gagne des TPS en **faisant la même chose plus vite** sur plusieurs cœurs.

Limite honnête : Minecraft fait tourner le monde (entités, machines) sur un seul thread. Paralléliser ça avec
Create corrompt les mondes (cf. MCMT). Aucun mod ne peut *garantir* 20 TPS dans tous les cas ; le but est de
s'en approcher au maximum et de réagir proprement quand ça ne suffit pas.

## Étape 1 : Analyseur de lag (priorité)

Mesurer avant d'optimiser. Le pack n'a même pas spark.

- Temps par tick décomposé : entités (par type), blocs actifs / block entities (par mod et par type),
  chunks (génération, chargement, sauvegarde), éclairage, réseau, reste.
- Classement « top 10 » des coupables, avec coordonnées (ex. : « contraption Create en 120, 64, -340 : 8 ms »).
- Historique : pics de lag horodatés, pour savoir ce qui s'est passé pendant une chute de TPS.
- Nouvelle page dans le menu (Serveur → Analyseur de lag), lisible par les non-op, rapport exportable.
- Coût de mesure minimal (échantillonnage), désactivable.

## Étape 2 : Sortir du thread principal ce qui peut l'être sans risque

- ~~Éclairage en parallèle~~ : abandonné (≈ 4 % du temps de génération, hors du tick, réécriture du moteur de lumière trop risquée).
- Sauvegarde / sérialisation des chunks hors du tick.
- Préparation des paquets de chunks envoyés aux joueurs.
- ~~Bruit SIMD~~ : abandonné, mesuré 3,5 à 4× plus lent que vanilla en Java 21. À la place : aquifères accélérés (0.5.0, ~10 % sur l'étape noise, monde identique).
- Chaque optimisation : activable/désactivable dans le menu, vérifiée par le hash de parité et un benchmark.

## Étape 3 : TPS Guard (remplaçant doux d'APT)

S'active seulement quand le tick dépasse un seuil (ex. 45 ms), et revient à la normale tout seul.
Agit du moins visible au plus visible :

1. Ralentir la pré-génération et la génération de fond (déjà fait : mode « Keep TPS stable »).
2. Réduire la fréquence de l'IA des mobs **loin de tous les joueurs** (jamais à proximité).
3. Limiter les apparitions de mobs sous forte charge.
4. Fusionner items et orbes d'XP au sol.
5. Distance de simulation : **désactivé par défaut**, seulement si l'admin l'active.

**Ne touche jamais à la distance de vue** (ce qui gênait avec APT), sauf choix explicite de l'admin.
Tout ce que fait le Guard est affiché en direct dans le menu (quelle mesure est active, pourquoi, depuis quand).

## Étape 4 : Retirer APT

1. Mesurer le serveur avec l'analyseur (avec APT).
2. Retirer APT du client **et du serveur dédié** (APT agit côté serveur).
3. Activer le TPS Guard, re-mesurer dans les mêmes conditions, comparer les rapports.

## Étape 5 : Polycore 0.6.0 (publiée le 2026-12-09)

Une version majeure pour toutes les versions de Minecraft et tous les loaders (1.18.2 → 26.3) :

1. **Exceptions dans `config/polycore.json`**, modifiables par `/polycore exception` et visibles dans le menu :
   - `conflictIgnoredMods` : mods dont les changements ne coupent plus aucune optimisation (l'admin sait qu'ils sont compatibles) ;
   - `conflictForcedOff` : optimisations coupées d'office ;
   - `guardExclusions` : `modid` ou `modid:id`, entités et items que le TPS Guard ne touche jamais (IA, fusion).
2. **Moins de conflits** : une optimisation n'est coupée que si l'autre mod remplace le même code
   (`@Overwrite`, `@Redirect`, ou un code que Polycore remplace lui-même), plus quand son changement compose avec celui de Polycore.
3. **Plus rapide** : mesurer d'abord (bench, MSPT, profil, coût propre de Polycore), puis optimiser les points chauds,
   chaque gain mesuré avant/après, monde identique (hash de parité).

Les fichiers 0.5.0 et 0.5.1 restent en ligne : la 0.6.0 s'ajoute (les modpacks gardent leur fichier).

## Étape 6 : Polycore 0.6.1 (publiée le 2026-12-13)

Publiée en une seule passe (47 jars, NeoForge, Fabric et Forge, Minecraft 1.18.2 → 26.4) :

1. **Analyse de lag à deux listes** : les 10 entités et les 10 block entities les plus coûteuses, chacune avec sa position.
2. **Recherche de structures sans gel** : `/locate structure`, `/locate biome`, cartes au trésor et des cartographes,
   œil de l'Ender et dauphins cherchent sur un fil en arrière-plan (réglage `asyncLocate.enabled`) ; un mod qui touche
   un de ces chemins (Async Locator…) le garde, `/polycore conflicts` dit lequel et pourquoi.
3. **Minecraft 26.4** sur `main` (26.3 garde son jar, branche `mc/26.3`).
4. **Licence** : modpacks et server packs autorisés sans demander, avec un crédit et un lien vers le GitHub.

Les fichiers 0.5.0, 0.5.1 et 0.6.0 restent en ligne.

## Étape 7 : Polycore 0.6.2 (publiée le 18 décembre 2026)

Une seule passe (47 jars, NeoForge, Fabric et Forge, Minecraft 1.18.2 → 26.4.1) :

1. **Block entities de nouveau mesurées partout** : chaque block entity est chronométrée dans son propre ticker
   (`LevelChunk$BoundTickingBlockEntity`) et plus dans la boucle du monde, qu'un autre mod peut remplacer.
   La liste « Costliest block entities » se remplit quels que soient les autres mods.
2. **Minecraft 26.4.1** sur `main` (NeoForge, Fabric et Forge) : le jar de 26.4 couvre désormais 26.4 – 26.4.1
   (testé sur les deux versions).

Les fichiers 0.5.0 à 0.6.1 restent en ligne.

## Étape 8 : Polycore 0.6.3 (publiée le 28 décembre 2026)

Une seule passe (47 jars, NeoForge, Fabric et Forge, Minecraft 1.18.2 → 26.4.1), correctif pour toutes les versions :

1. **Gel définitif du serveur pendant une recherche de structure** : la recherche en arrière-plan et le thread
   serveur écrivaient en même temps dans les mêmes tables de Minecraft (`StructureCheck`), qui n'est pas prévu pour
   ça. Ces tables acceptent maintenant les deux. Avec une 0.6.1 ou une 0.6.2 : `"asyncLocateEnabled": false` dans
   `config/polycore.json` évite le gel.
2. **Quitter un monde pendant une recherche** ne bloque plus les recherches suivantes : chaque monde a son propre
   thread de recherche. Une carte au trésor encore cherchée à la fermeture disparaît, avec l'offre du cartographe qui
   la vend ; une copie déjà prise ou achetée, ou une carte dont le coffre ou le cartographe est déjà déchargé, reste
   vierge.

Les fichiers 0.5.0 à 0.6.2 restent en ligne.

## Plus tard

- Publication CurseForge / Modrinth automatique depuis les releases GitHub.
