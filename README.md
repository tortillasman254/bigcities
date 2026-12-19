# Big Cities (Forge 1.20.1 / 47.x)

Génère de très grandes **villes** dans le style des villages vanilla : ~255 blocs de diamètre, 100 à 130 maisons plus des
immeubles, une quinzaine de types de bâtiments remarquables (« landmarks »), un rempart avec tours et portes, une ceinture
agricole, et une population progressive de centaines de villageois (lits, métiers, golems).

* **Côté serveur uniquement** : aucun bloc, item ni entité n'est ajouté (seuls des registres vanilla : StructureType,
  StructurePieceType, StructurePlacementType). Un client vanilla peut se connecter (`displayTest=IGNORE_SERVER_VERSION`).
* **Aucune dépendance de compilation** sur un autre mod. Les mods tiers ne sont référencés que par `ResourceLocation`
  dans des datapacks optionnels ; leur absence ne fait rien planter.
* Se **superpose** aux villages (vanilla, CTOV, Epic Villages…) sans les remplacer, ou les remplace par config.

## Installation

1. Mettre `bigcities-1.0.0.jar` dans `mods/` du serveur (Forge 1.20.1 ≥ 47.1). Rien à installer côté client.
2. Optionnel : Lithostitched (permet à des datapacks tiers d'ajouter des éléments à nos pools).
3. Les compat packs sont **dans le jar** et s'activent seuls (voir « Compat »).

Compiler : `JAVA_HOME=<jdk17> ./gradlew build` → `build/libs/bigcities-1.0.0.jar`.

## Fonctionnement (et limites réelles vérifiées dans les sources 1.20.1)

| Point | Constat |
|---|---|
| Structure jigsaw | `size` ∈ [0,7], `max_distance_from_center` ∈ [1,128] (terrain adaptation compris) : trop court pour une ville → structure **custom** |
| Portée d'une structure | `ChunkGenerator.createReferences` ne rattache une structure qu'aux chunks à ≤ 8 chunks du chunk de départ : **plafond dur ≈ 270 blocs** quelle que soit la technique. Les villes font R = 126-134 (config), soit 252-268 de diamètre |
| Tag de structure | `data/<ns>/tags/worldgen/structure/` (confirmé par CTOV). Nos structures sont ajoutées à `#minecraft:village` ; `/locate structure #minecraft:village` les trouve |
| Villageois d'un village vanilla | entités `minecraft:villager` dans les templates `village/<biome>/villagers/*.nbt`, posés via les pools jigsaw `.../villagers` |
| `/locate` | ne comprend que `random_spread` et `concentric_rings` : notre placement **étend** `RandomSpreadStructurePlacement` |

Architecture :

* `CityStructure` (StructureType) → `CityPlanner` : calcule en code la grille (places, rues E-O/N-S, rangées de lots,
  quartiers : centre, auberges, artisans, résidentiel, périphérie), choisit les bâtiments dans des **template pools**
  et les oriente pour que leur jigsaw `minecraft:building_entrance` regarde la rue.
* Routes, place (fontaine, étals, cloche), pads de terrassement, murs, tours, portes, champs, enclos : `CityPiece`
  (un seul type de pièce sérialisable, blocs posés par programme, pas de NBT).
* Terrain : échantillonnage 8 blocs, lissage + limitation de pente, rejet des sites > 22 % d'eau ou trop accidentés
  (rejet précoce en 1 phase grossière pour ne pas ralentir `/locate`), lots refusés dans l'eau / sur falaise.
* Population : `PopulationManager` (voir plus bas). **Aucun métier n'est jamais fixé par le mod.**

### Catalogue de landmarks (15 types × 2 variantes × 5 biomes)

`tavern`, `kitchen` (restaurant), `bakery`, `butcher`, `fishmonger`, `covered_market`, `forge`, `library`, `church`, `town_hall`,
`stables`, `mill`, `warehouse`, `well_fountain`, `tenement` (immeuble, 12-16 lits) + la **place du marché** générée en code
(fontaine, 8 étals, bancs, cloche). Chaque landmark de métier contient la vraie workstation vanilla (fumoir, baril, lutrin,
haut-fourneau, meule, table de cartographie, alambic…). Les NBT sont **générés** par `tools/gen_landmarks.py` (blocs vanilla
uniquement, palette par biome plains / desert / savanna / taiga / snowy). Variantes de biome : mêmes pools vanilla
(`minecraft:village/<biome>/houses` etc. recopiés dans `bigcities:city/<biome>/…`).

### Champs et zones agricoles (13 types)

classique (canaux d'eau, clôtures, épouvantails), potager, citrouilles/pastèques, canne à sucre, bambou, buissons de baies,
verger, vignoble (pergola + baies lumineuses), serre, enclos d'animaux, ruches, étang avec ponton, rizière.
Ceinture autour des remparts + enclaves dans la ville. Les cultures viennent des **tags de blocs**
`#bigcities:farm_crops_<classic|garden|pumpkin|cane|bamboo|berry|greenhouse|paddy>` et `#bigcities:orchard_leaves_<biome>` (valeurs
vanilla par défaut). Une culture n'est posée que si la règle de sol du bloc l'accepte (`BushBlock#mayPlaceOn`, surchargée par les
cultures modées) ; sinon retombée sur du blé. (`BlockState#canSurvive` est inutilisable pendant la génération : il exige de la
lumière du ciel qui n'existe pas encore, toute culture échouerait.)


## Capitales (villes de plusieurs centaines de blocs)

Une structure ne peut pas dépasser ~270 blocs (le moteur ne la relie qu'aux chunks à moins de 8 chunks de son départ ; relever les bornes
du jigsaw n'y change rien). Plutôt que de patcher le moteur (mixin sur `createReferences` et les portées de `ChunkStatus`, ce qui toucherait
tout le worldgen de tous les mods), une **capitale** est un carré de N × N **tuiles** de 256 × 256 : chaque tuile est une structure normale,
et les tuiles d'une même capitale sont placées de façon déterministe à 16 chunks les unes des autres (`CapitalGrid`, `CapitalPlacement`).

* `capitals.tiles` = 3 (défaut) → 769 × 769 blocs, 9 quartiers ; 5 → ~1280 blocs. **Vérifié** : capitale naturelle trouvée par `/locate`,
  grille de rues continue d'une tuile à l'autre, ~425 lits sur la partie chargée.
* **Existence déterministe** : une capitale existe ou non selon le seed seul (tirage de rareté `chance` + test de site par le bruit climatique :
  9 points à l'intérieur des terres, ni montagnes ni côte). Toutes les tuiles s'accordent donc, aucune tuile n'échoue seule ; le terrain ne fait que
  façonner la capitale (lots sur l'eau ou pente > 6 blocs ignorés, la rivière coupe les rues).
* **Les capitales remplacent les villages** de leur empreinte (`capitals.replaceVillages`, défaut true) : les ensembles de structures « village » sont
  enveloppés au démarrage (`GuardedPlacement`) pour ne plus placer de départ de village dans l'empreinte + 10 chunks. C'est nécessaire : un point de
  placement de village existe dans chaque cellule de 34 chunks sans tenir compte du biome, donc une empreinte de 49 × 49 chunks n'en est jamais
  exempte (première version : aucune capitale ne se générait). Avec `replaceVillages=false`, les capitales évitent les villages et deviennent
  extrêmement rares. Les villes simples, elles, évitent toujours villages ET capitales.
* **Ponts** : toute route (de ville ou de capitale) qui croise une rivière ou un lac devient un pont (tablier en planches du biome, garde-corps,
  lampadaires, piles en bois posées sur le fond). Au-delà de 44 blocs d'eau d'affilée (baie, océan) la route s'arrête : pas de pont dans le vide.
* **Quartiers à personnalité** (`Archetype`) : le centre de la capitale reste la ville classique ; les 8 autres tuiles reçoivent chacune, dans un
  ordre mélangé par capitale, un style : marché, artisans, résidentiel, jardins, auberges, temple, savants, garnison. Chacun change le mélange
  de bâtiments (ex. 9 églises dans le temple, 13 forges chez les artisans, 11 cuisines dans les auberges), la proportion d'enclos et d'ateliers,
  le décalage des rues, et la **place centrale** (marché, parc avec étang, monument, terrain de parade, bazar, pelouse avec kiosque, jardin de brasserie).
* La saveur (plains/desert/…) vient du biome du centre (à défaut : de la température) pour toute la capitale.
* Les limites entre tuiles sont de larges avenues ; seul le **pourtour extérieur** a rempart, tours, portes et ceinture de champs. Chaque tuile a sa
  place de marché ; l'hôtel de ville n'existe que dans la tuile centrale ; un seul waystone (porte nord, colonne centrale).
* `/locate structure #bigcities:capital` et `/bigcity locate capital` (rayon 5 cellules). `/bigcity spawn <biome> true 3` génère une capitale 3×3 autour
  de vous (2 401 chunks : plusieurs minutes de gel du serveur).
* Config `[capitals]` : `enabled`, `tiles`, `spacingChunks` (192), `separationChunks` (130), `chance` (0.8), `replaceVillages`, `villageExclusionChunks`
  (seulement si `replaceVillages=false`).
* Limite connue : les hauteurs de route aux jonctions de tuiles sont lissées séparément (marge de 16 blocs) ; décalage de 1-2 blocs possible. Le premier
  chargement d'une capitale génère ses 2 401 chunks de proche en proche (coût réparti, mais un joueur qui s'en approche vite sent la charge).


## Gardes et vol

Ouvrir un coffre, un tonneau, un shulker… **dans une ville** (`TheftWatch`) alors qu'un villageois ou un golem a une **ligne de vue** sur vous (rayon 20)
est un délit : les témoins perdent confiance (réputation vanilla : prix plus chers), tous les golems dans 48 blocs deviennent hostiles ~30 s et
chassent le joueur, et des renforts arrivent (jusqu'à 2 gardes au total, hors plafond de golems). Personne ne regarde (mur, distance) = rien.
Créatif/spectateur et « Héros du village » ne sont jamais signalés ; délai de 20 s entre deux alertes. Config `[theft]` ; `modGuardEntities`
(ex. `guardvillagers:guard`) remplace les golems par ces gardes si le mod est présent : **non testé** sans le mod.
`/bigcity thieftest` simule un vol à votre position (joueur factice). Limites : un coffre que vous avez vous-même posé dans une maison de la ville
compte aussi ; seul l'accès aux conteneurs est surveillé (pas casser les cultures, ni voler dans un enclos).


**Équilibrage (capitales)** (un « jackpot » = `bigcities:chests/city/windfall` : 2 à 4 piles de valeur d'un coup, diamants, émeraudes, lingots, matériel enchanté, parfois pomme d'or enchantée ou débris de netherite) : une capitale compte des centaines de conteneurs, donc le loot est volontairement pauvre. Les coffres des bâtiments utilisent
`bigcities:chests/city/{household,provisions,stock,civic}` (nourriture, planches, ficelle, papier ; ~2 % d'une émeraude par tirage, beaucoup de tirages
vides ; chaque conteneur contient toujours au moins un objet banal) au lieu des tables de village vanilla (fer, or, diamants). Un datapack peut redéfinir ces
quatre fichiers. **Niveau de recherche** : un vol répété dans les 5 minutes (`wantedMemoryTicks`) monte le niveau (max 5) : +2 gardes (plafond `maxGuards`),
rayon d'alerte +25 % et colère des golems plus longue par niveau. Non traité : le commerce avec 500 villageois (émeraudes) reste du vanilla.

## Config (`config/bigcities-common.toml`)

`enabled`, `mode` (ADD_TO_VILLAGES / REPLACE_VILLAGES), `spacingChunks`/`separationChunks`/`spawnChance` (rareté),
`villageExclusionChunks` (distance mini à tout ce qui est dans `#minecraft:village`, CTOV/Epic Villages inclus), `minRadius`/`maxRadius`
(≤ 134), `maxWaterFraction`, `maxHeightRange`, `enable_<biome>`, `extraHousePools_<biome>`, `walls`, `towers`,
`landmarks.overrides` (`"tavern=10,3,12"` = poids,min,max), `themeWeights`, `fields`, `animalsPerPen`, plafonds de population
(`maxVillagersPerCity`, `maxActiveVillagers`, `activeRadius`, `spawnIntervalTicks`, `spawnPerCycle`, `babyChance`,
`initialVillagerFraction`, `maxGolemsPerCity`), `enableCompatPacks`, `guaranteeWaystone`.

Poids / min / max / distance minimale des landmarks et districts autorisés : JSON `data/bigcities/bigcities_landmarks/*.json`
(modifiables par datapack). Thèmes de ville (marchande, agricole, artisanale, équilibrée) : multiplicateurs `theme_weights`.

Mode REPLACE : au démarrage du serveur, les structures du tag `#bigcities:replaced_villages` (par défaut les 5 villages vanilla)
sont retirées de tous les structure sets (redémarrage requis).

## Commandes (OP niveau 2)

* `/bigcity locate` — ville la plus proche (rayon 100 chunks). `/locate structure bigcities:city_plains` et `#bigcities:city` marchent aussi.
* `/bigcity spawn <plains|desert|savanna|taiga|snowy> [force]` — génère une ville autour de vous (le serveur se fige quelques secondes :
  289 chunks sont générés). `force` ignore le rejet eau/relief.
* `/bigcity info` — dimensions, nombre de pièces, POI (lits, métiers, cloches, par type), villageois/golems, compteurs du gestionnaire.
* `/bigcity populate` — force un cycle de population (utile en test, chunks chargés requis).
* `/bigcity map` — écrit un PNG vue de dessus dans `bigcities_maps/`.
* `/bigcity scan` — recensement des blocs modés dans la ville (vérifier les compat packs).

## Population progressive

Rien n'est créé en masse à la génération (seulement `initialVillagerFraction` des maisons reçoivent un villageois via le pool vanilla
`villagers`). Toutes les `spawnIntervalTicks`, autour de chaque joueur dans une ville, le gestionnaire place des villageois sur de
vrais **POI de lit** (`PoiTypes.HOME` via `PoiManager` : les lits modés comptent), jusqu'à `maxActiveVillagers` autour du joueur et
`maxVillagersPerCity` au total ; golems limités à `maxGolemsPerCity` près des cloches (`PoiTypes.MEETING`), et les golems
« invoqués » par les villageois au-delà du plafond sont annulés. Les métiers sont attribués par l'IA vanilla via les job sites, les
workstations modées incluses (tag `minecraft:point_of_interest_type/acquirable_job_site`).

## Compat

Packs (dans `compat/`, embarqués dans le jar sous `compat/<pack>/`) activés automatiquement (`AddPackFindersEvent`, `PackType.SERVER_DATA`,
pack requis `BUILT_IN`, détection `ModList.isLoaded`) uniquement si un des mods ciblés est chargé :

| Pack | Mod(s) | Contenu | Statut |
|---|---|---|---|
| `bigcities_compat_croptopia` | croptopia | ~70 cultures dans les tags de champs, feuilles de fruitiers (`*_crop` = LeafCropBlock) dans les vergers par biome | **vérifié en jeu** (recensement des blocs) |
| `bigcities_compat_kaleidoscope` | kaleidoscope_cookery, kaleidoscope_tavern | variante *cuisine* (poêles `stove` = job site du villageois **chef**, pots, marmites, planches, tables/chaises) ; variante *bar* (comptoirs, tonneaux, robinet, buffet Tavern) ; cultures tomate/laitue/piment/riz | blocs **vérifiés en jeu**, POI `stove` enregistrés ; voir limite métiers |
| `bigcities_compat_waystones` | waystones | un Waystone à la porte nord (templates `waystones:village/*/waystone`) | **vérifié** (`waystones:waystone` présent) |
| `bigcities_compat_farmersdelight` | farmersdelight | cultures chou/oignon/tomate/riz | **NON VÉRIFIÉ** : le jar n'était pas disponible, ids écrits de mémoire, entrées optionnelles (ids faux = ignorés) |

Non testés faute de jar : Epic Villages, Guard Villagers, VillagersPlus, Chef's Delight. CTOV est présent et testé (voir ci-dessous).

### Ajouter un compat pack
1. Créer `compat/<pack>/pack.mcmeta` (`pack_format` 15) et `data/bigcities/...`.
2. Cultures : `data/bigcities/tags/blocks/farm_crops_<type>.json` avec `{"id":"mod:bloc","required":false}`.
3. Variante de landmark : un pool `bigcities:city/<biome>/…` + une entrée `data/bigcities/bigcities_landmarks/<nom>.json`
   `{"group":"tavern","variant_only":true,"variant_weight":3,"required_mods":["modid"],"pools":{"plains":"…"}}`.
4. Déclarer le pack dans `CompatPacks.PACKS` (dossier → modids). `tools/gen_compat.py` génère les packs fournis.

Règle : **jamais de bloc modé dans les NBT du pack de base** (vérifié par script : 0 bloc non-`minecraft:`).

### Ajouter les bâtiments d'un autre mod à une ville
* Sans code : `extraHousePools_<biome> = ["ctov:village/plains/house"]` dans la config (pools absents ignorés ; les éléments doivent
  contenir un jigsaw `minecraft:building_entrance`, sinon orientation aléatoire).
* Avec Lithostitched : un datapack `data/<ns>/lithostitched/worldgen_modifier/x.json`
  `{"type":"lithostitched:add_template_pool_elements","template_pools":"bigcities:city/plains/houses","elements":[…]}`
  (même format que ceux de CTOV). Pools : `houses`, `workshops`, `farmsteads`, `stables`, `temples`, `libraries`, `meetings`, `villagers`,
  `landmark/<type>`.

### Cohabitation avec les villages
* Aucun départ de ville à moins de `villageExclusionChunks` de **tout** structure set contenant une structure du tag `#minecraft:village`
  (calculé dynamiquement, donc CTOV, Epic Villages… sans liste en dur). La zone d'exclusion native de `structure_set` (un seul set, ≤ 16
  chunks) n'est volontairement pas utilisée.
* Les villes sont dans `#minecraft:village` (Waystones, Guard Villagers… qui lisent ce tag les verront ; seul `locate` a été vérifié).

## Outils de développement (`tools/`)
`gen_data.py` (pools/tags/structure set depuis les pools vanilla), `gen_landmarks.py`, `gen_compat.py`, `validate.py`, `rcon.py`,
`try_spawn.py`, `restart_test.sh` (serveur de test isolé dans `testserver/`).
