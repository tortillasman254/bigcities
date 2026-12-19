<p align="center">
  <img src="branding/logo_400.png" alt="Big Cities logo" width="200">
</p>

# Big Cities (Forge 1.20.1 / 47.x)

Generates very large **cities** in the style of vanilla villages: ~255 blocks in diameter, 100 to 130 houses plus apartment
buildings, around fifteen types of notable buildings ("landmarks"), a rampart with towers and gates, a farming belt, and a
gradually growing population of hundreds of villagers (beds, professions, golems).

* **Server-side only**: no blocks, items or entities are added (only vanilla registries: StructureType,
  StructurePieceType, StructurePlacementType). A vanilla client can connect (`displayTest=IGNORE_SERVER_VERSION`).
* **No compile-time dependency** on any other mod. Third-party mods are only referenced by `ResourceLocation`
  in optional datapacks; if they are missing, nothing crashes.
* **Coexists** with villages (vanilla, CTOV, Epic Villages…) without replacing them, or replaces them via config.

## Gallery

![Capitals: a 3x3 metropolis about 770 blocks across, seen from above](branding/gallery/1_capital.png)

![Cities: about 250 blocks across, with streets, a market square, walls, towers and farmland](branding/gallery/2_city.png)

<table>
  <tr>
    <td><img src="branding/gallery/3_landmarks.png" alt="15 kinds of landmarks"></td>
    <td><img src="branding/gallery/4_houses.png" alt="10 house types, 2 variants each"></td>
  </tr>
  <tr>
    <td align="center">15 kinds of landmarks</td>
    <td align="center">10 custom house types</td>
  </tr>
</table>

![Five biome styles: plains, desert, savanna, taiga and snowy](branding/gallery/5_biomes.png)

## Installation

1. Download the jar from the [Releases](https://github.com/tortillasman254/bigcities/releases) page and put it in the server's `mods/` folder (Forge 1.20.1 ≥ 47.1). Nothing to install on the client.
2. Optional: Lithostitched (lets third-party datapacks add elements to our pools).
3. The compat packs are **inside the jar** and enable themselves (see "Compat").

Build: `JAVA_HOME=<jdk17> ./gradlew build` → `build/libs/bigcities-1.1.0.jar`. See [CHANGELOG.md](CHANGELOG.md) for version history.

## How it works (and actual limits, checked against the 1.20.1 sources)

| Topic | Finding |
|---|---|
| Jigsaw structure | `size` ∈ [0,7], `max_distance_from_center` ∈ [1,128] (including terrain adaptation): too small for a city → **custom** structure |
| Structure reach | `ChunkGenerator.createReferences` only attaches a structure to chunks within ≤ 8 chunks of the start chunk: **hard cap ≈ 270 blocks** whatever the technique. Cities have R = 126-134 (config), i.e. 252-268 in diameter |
| Structure tag | `data/<ns>/tags/worldgen/structure/` (confirmed by CTOV). Our structures are added to `#minecraft:village`; `/locate structure #minecraft:village` finds them |
| Villagers of a vanilla village | `minecraft:villager` entities in the `village/<biome>/villagers/*.nbt` templates, placed through the `.../villagers` jigsaw pools |
| `/locate` | only understands `random_spread` and `concentric_rings`: our placement **extends** `RandomSpreadStructurePlacement` |

Architecture:

* `CityStructure` (StructureType) → `CityPlanner`: computes the layout in code (squares, E-W/N-S streets, rows of lots,
  districts: center, inns, craftsmen, residential, outskirts), picks buildings from **template pools**
  and orients them so their `minecraft:building_entrance` jigsaw faces the street.
* Roads, square (fountain, stalls, bell), terracing pads, walls, towers, gates, fields, pens: `CityPiece`
  (a single serializable piece type, blocks placed programmatically, no NBT).
* Terrain: 8-block sampling, smoothing + slope limiting, rejection of sites with > 22% water or too rugged
  (early rejection in a single coarse pass so `/locate` stays fast), lots refused in water / on cliffs.
* Population: `PopulationManager` (see below). **The mod never assigns a profession itself.**

### Landmark catalogue (15 types × 2 variants × 5 biomes)

`tavern`, `kitchen` (restaurant), `bakery`, `butcher`, `fishmonger`, `covered_market`, `forge`, `library`, `church`, `town_hall`,
`stables`, `mill`, `warehouse`, `well_fountain`, `tenement` (apartment building, 12-16 beds) + the **market square** generated in code
(fountain, 8 stalls, benches, bell). Every profession landmark contains the real vanilla workstation (smoker, barrel, lectern,
blast furnace, grindstone, cartography table, brewing stand…). The NBTs are **generated** by `tools/gen_landmarks.py` (vanilla blocks
only, palette per biome: plains / desert / savanna / taiga / snowy). Biome variants: same vanilla pools
(`minecraft:village/<biome>/houses` etc. copied into `bigcities:city/<biome>/…`).

### Fields and farming areas (13 types)

classic (water channels, fences, scarecrows), vegetable garden, pumpkins/melons, sugar cane, bamboo, berry bushes,
orchard, vineyard (pergola + glow berries), greenhouse, animal pen, beehives, pond with jetty, rice paddy.
A belt around the ramparts + enclaves inside the city. Crops come from the **block tags**
`#bigcities:farm_crops_<classic|garden|pumpkin|cane|bamboo|berry|greenhouse|paddy>` and `#bigcities:orchard_leaves_<biome>` (vanilla
values by default). A crop is only placed if the block's soil rule accepts it (`BushBlock#mayPlaceOn`, overridden by modded
crops); otherwise it falls back to wheat. (`BlockState#canSurvive` cannot be used during generation: it requires sky
light, which does not exist yet, so every crop would fail.)

### Houses (custom catalogue)
Besides the vanilla houses, the `bigcities:city/<biome>/houses` pools contain **10 house types × 2 variants × 5 biomes** (about 40% of the houses placed):
3-storey townhouse with jettied upper floors, shop house with an awning, villa with veranda and balcony, courtyard house, tower house, L-shaped cottage with a garden,
longhouse, manor, half-timbered house, terrace house. Each one has a street-facing door, beds, a chest ("household" loot), a kitchen and villagers;
every bed and chest is reachable on foot (checked by script). Sources: `tools/house_builders.py`, `tools/house_lib.py`; regenerate with
`python tools/gen_houses.py --install && python tools/gen_data.py <vanilla_data>`. `tools/gen_houses.py` also writes isometric previews to `houses_wip/`.
Window panes, fences and low walls store their connections in the template (the game does not recompute them for pooled structures): this is also applied
to the landmarks.


## Capitals (cities several hundred blocks wide)

A structure cannot exceed ~270 blocks (the engine only links it to chunks within 8 chunks of its start; raising the jigsaw limits
changes nothing). Rather than patching the engine (a mixin on `createReferences` and the `ChunkStatus` ranges, which would affect
all worldgen from every mod), a **capital** is an N × N square of 256 × 256 **tiles**: each tile is a normal structure,
and the tiles of one capital are placed deterministically 16 chunks apart (`CapitalGrid`, `CapitalPlacement`).

* `capitals.tiles` = 3 (default) → 769 × 769 blocks, 9 districts; 5 → ~1280 blocks. **Verified**: natural capital found by `/locate`,
  street grid continuous from one tile to the next, ~425 beds in the loaded area.
* **Deterministic existence**: whether a capital exists depends on the seed alone (rarity roll `chance` + site test using climate noise:
  9 points inland, no mountains or coast). All tiles therefore agree and no tile fails on its own; the terrain only
  shapes the capital (lots on water or with slope > 6 blocks are skipped, rivers cut through streets).
* **Capitals replace the villages** in their footprint (`capitals.replaceVillages`, default true): the "village" structure sets are
  wrapped at startup (`GuardedPlacement`) so they no longer place a village start within the footprint + 10 chunks. This is required: a
  village placement point exists in every 34-chunk cell regardless of biome, so a 49 × 49 chunk footprint is never free of them
  (first version: no capital ever generated). With `replaceVillages=false`, capitals avoid villages and become
  extremely rare. Regular cities always avoid both villages AND capitals.
* **Bridges**: any road (city or capital) that crosses a river or lake becomes a bridge (deck made of the biome's planks, railings,
  lamp posts, wooden piles resting on the bottom). Beyond 44 blocks of water in a row (bay, ocean) the road stops: no bridge into the void.
* **Districts with personality** (`Archetype`): the capital's center remains the classic city; the other 8 tiles each receive, in an
  order shuffled per capital, a style: market, craftsmen, residential, gardens, inns, temple, scholars, garrison. Each one changes the mix
  of buildings (e.g. 9 churches in the temple district, 13 forges in the craftsmen district, 11 kitchens in the inns district), the share of pens and workshops,
  the street offset, and the **central square** (market, park with pond, monument, parade ground, bazaar, lawn with bandstand, beer garden).
* The flavor (plains/desert/…) comes from the center's biome (failing that: from temperature) for the whole capital.
* Tile boundaries are wide avenues; only the **outer edge** has the rampart, towers, gates and farm belt. Each tile has its own
  market square; the town hall only exists in the central tile; a single waystone (north gate, central column).
* `/locate structure #bigcities:capital` and `/bigcity locate capital` (radius of 5 cells). `/bigcity spawn <biome> true 3` generates a 3×3 capital around
  you (2,401 chunks: the server freezes for several minutes).
* `[capitals]` config: `enabled`, `tiles`, `spacingChunks` (192), `separationChunks` (130), `chance` (0.8), `replaceVillages`, `villageExclusionChunks`
  (only if `replaceVillages=false`).
* Known limitation: road heights at tile junctions are smoothed separately (16-block margin); a 1-2 block offset is possible. The first
  load of a capital generates its 2,401 chunks progressively (cost is spread out, but a player approaching quickly will feel the load).


## Guards and theft

Opening a chest, barrel, shulker box… **inside a city** (`TheftWatch`) while a villager or golem has **line of sight** to you (radius 20)
is a crime: witnesses lose trust (vanilla reputation: higher prices), every golem within 48 blocks turns hostile for ~30 s and
chases the player, and reinforcements arrive (up to 2 guards in total, outside the golem cap). Nobody watching (wall, distance) = nothing happens.
Creative/spectator players and "Hero of the Village" are never reported; 20 s cooldown between two alerts. `[theft]` config; `modGuardEntities`
(e.g. `guardvillagers:guard`) replaces golems with those guards if the mod is present: **untested** without the mod.
`/bigcity thieftest` simulates a theft at your position (fake player). Limitations: a chest you placed yourself in a city house
also counts; only container access is monitored (not breaking crops, nor stealing from a pen).


**Balancing (capitals)** (a "jackpot" = `bigcities:chests/city/windfall`: 2 to 4 valuable stacks at once, diamonds, emeralds, ingots, enchanted gear, sometimes an enchanted golden apple or netherite scrap): a capital has hundreds of containers, so the loot is deliberately poor. Building chests use
`bigcities:chests/city/{household,provisions,stock,civic}` (food, planks, string, paper; ~2% chance of an emerald per roll, many empty
rolls; every container always holds at least one mundane item) instead of the vanilla village tables (iron, gold, diamonds). A datapack can redefine these
four files. **Wanted level**: repeated theft within 5 minutes (`wantedMemoryTicks`) raises the level (max 5): +2 guards (cap `maxGuards`),
+25% alert radius and longer golem anger per level. Not addressed: trading with 500 villagers (emeralds) remains vanilla.

## City life (1.1.0)

* **Name and colour**: every city gets a name derived from the seed and its position (biome-specific syllables: *Ashford*, *Qaesh*, *Ulfheim*, *Frostgard*…)
  and a colour. All tiles of a capital share the same name and colour. On entering, the player sees a title
  (coloured name + "City" or "Capital - Market Quarter"); when moving from one capital quarter to another, the quarter name is shown
  above the hotbar. No new title until you have been outside the city for 30 s (no spam when walking along the rampart).
* **Events**: once per in-game day and per city where a player is present, a roll picks at most one event:
  * *market day* (`marketChance` 0.35, in the morning): a wandering trader and two llamas set up on the square (they leave at the end of the day);
  * *festival night* (`festivalChance` 0.2, at dusk): 90 s of fireworks over the square in the city colours, happy villagers;
  * *raider attack* (`raidChance` 0.08, never on Peaceful): `raidSize` (4) pillagers and vindicators (+50% for a capital, +1 per
    extra player) come out in front of a gate and march to the square, with a raid horn and a boss bar. Golems fight them. Victory:
    *Hero of the Village* (1 in-game day) and a few emeralds for the players present. After `raidDurationTicks` (5 min) the survivors
    leave. The last raiders glow (Glowing effect). No banner bearer: killing a raider does not give *Bad Omen*.
  Everything is in memory: a restart forgets the day's rolls, nothing else. `[events]` config.
* **Visuals**: banners in the city colours on top of the towers and under the gates; a row of trees down the middle of capital
  avenues (not in deserts); house chimneys topped with a lit campfire (visible smoke, lit roof); snowy cities
  distinct from taiga (pale stripped spruce walls, dark oak roofs and doors). Cities generated before 1.1.0 keep their look
  (only new chunks get the new visuals; names, titles and events work everywhere).
* Commands: `/bigcity event` (name, colour, today's event), `/bigcity event market|festival|raid` (starts it right away, even with no
  player in the city), `/bigcity event stop`, `/bigcity darkspots` (dark outdoor columns where a monster could spawn at night).

## Config (`config/bigcities-common.toml`)

`enabled`, `mode` (ADD_TO_VILLAGES / REPLACE_VILLAGES), `spacingChunks`/`separationChunks`/`spawnChance` (rarity),
`villageExclusionChunks` (minimum distance to anything in `#minecraft:village`, CTOV/Epic Villages included), `minRadius`/`maxRadius`
(≤ 134), `maxWaterFraction`, `maxHeightRange`, `enable_<biome>`, `extraHousePools_<biome>`, `walls`, `towers`,
`landmarks.overrides` (`"tavern=10,3,12"` = weight,min,max), `themeWeights`, `fields`, `animalsPerPen`, population caps
(`maxVillagersPerCity`, `maxActiveVillagers`, `activeRadius`, `spawnIntervalTicks`, `spawnPerCycle`, `babyChance`,
`initialVillagerFraction`, `maxGolemsPerCity`), `[events]` (`enabled`, `entryTitles`, `marketChance`, `festivalChance`, `raidChance`, `raidSize`,
`raidDurationTicks`), `enableCompatPacks`, `guaranteeWaystone`.

Landmark weight / min / max / minimum distance and allowed districts: JSON `data/bigcities/bigcities_landmarks/*.json`
(can be changed by datapack). City themes (merchant, farming, crafting, balanced): `theme_weights` multipliers.

REPLACE mode: at server startup, the structures in the `#bigcities:replaced_villages` tag (by default the 5 vanilla villages)
are removed from all structure sets (restart required).

## Commands (OP level 2)

* `/bigcity locate` — nearest city (radius 100 chunks). `/locate structure bigcities:city_plains` and `#bigcities:city` also work.
* `/bigcity spawn <plains|desert|savanna|taiga|snowy> [force]` — generates a city around you (the server freezes for a few seconds:
  289 chunks are generated). `force` ignores the water/terrain rejection.
* `/bigcity info` — dimensions, number of pieces, POIs (beds, workstations, bells, by type), villagers/golems, manager counters.
* `/bigcity populate` — forces a population cycle (useful for testing, chunks must be loaded).
* `/bigcity map` — writes a top-down PNG into `bigcities_maps/`.
* `/bigcity scan` — census of modded blocks in the city (to check the compat packs).

## Progressive population

Nothing is created in bulk at generation time (only `initialVillagerFraction` of houses get a villager through the vanilla
`villagers` pool). Every `spawnIntervalTicks`, around each player inside a city, the manager places villagers on real
**bed POIs** (`PoiTypes.HOME` via `PoiManager`: modded beds count), up to `maxActiveVillagers` around the player and
`maxVillagersPerCity` in total; golems are capped at `maxGolemsPerCity` near the bells (`PoiTypes.MEETING`), and golems
"summoned" by villagers beyond the cap are cancelled. Professions are assigned by the vanilla AI via job sites,
modded workstations included (tag `minecraft:point_of_interest_type/acquirable_job_site`).

## Compat

Packs (in `compat/`, embedded in the jar under `compat/<pack>/`) are enabled automatically (`AddPackFindersEvent`, `PackType.SERVER_DATA`,
required pack `BUILT_IN`, detection via `ModList.isLoaded`) only if one of the targeted mods is loaded:

| Pack | Mod(s) | Content | Status |
|---|---|---|---|
| `bigcities_compat_croptopia` | croptopia | ~70 crops in the field tags, fruit tree leaves (`*_crop` = LeafCropBlock) in orchards per biome | **verified in game** (block census) |
| `bigcities_compat_kaleidoscope` | kaleidoscope_cookery, kaleidoscope_tavern | *kitchen* variant (`stove` = job site of the **chef** villager, pots, stockpots, cutting boards, tables/chairs); *bar* variant (counters, barrels, tap, Tavern sideboard); tomato/lettuce/chili/rice crops | blocks **verified in game**, `stove` POIs registered; see profession limitation |
| `bigcities_compat_waystones` | waystones | a Waystone at the north gate (`waystones:village/*/waystone` templates) | **verified** (`waystones:waystone` present) |
| `bigcities_compat_farmersdelight` | farmersdelight | cabbage/onion/tomato/rice crops | **NOT VERIFIED**: the jar was not available, ids written from memory, optional entries (wrong ids = ignored) |

Untested for lack of a jar: Epic Villages, Guard Villagers, VillagersPlus, Chef's Delight. CTOV is present and tested (see below).

### Adding a compat pack
1. Create `compat/<pack>/pack.mcmeta` (`pack_format` 15) and `data/bigcities/...`.
2. Crops: `data/bigcities/tags/blocks/farm_crops_<type>.json` with `{"id":"mod:block","required":false}`.
3. Landmark variant: a `bigcities:city/<biome>/…` pool + an entry `data/bigcities/bigcities_landmarks/<name>.json`
   `{"group":"tavern","variant_only":true,"variant_weight":3,"required_mods":["modid"],"pools":{"plains":"…"}}`.
4. Register the pack in `CompatPacks.PACKS` (folder → modids). `tools/gen_compat.py` generates the bundled packs.

Rule: **never any modded block in the base pack's NBTs** (checked by script: 0 non-`minecraft:` blocks).

### Adding another mod's buildings to a city
* Without code: `extraHousePools_<biome> = ["ctov:village/plains/house"]` in the config (missing pools are ignored; elements must
  contain a `minecraft:building_entrance` jigsaw, otherwise orientation is random).
* With Lithostitched: a datapack `data/<ns>/lithostitched/worldgen_modifier/x.json`
  `{"type":"lithostitched:add_template_pool_elements","template_pools":"bigcities:city/plains/houses","elements":[…]}`
  (same format as CTOV's). Pools: `houses`, `workshops`, `farmsteads`, `stables`, `temples`, `libraries`, `meetings`, `villagers`,
  `landmark/<type>`.

### Coexisting with villages
* No city start within `villageExclusionChunks` of **any** structure set containing a structure from the `#minecraft:village` tag
  (computed dynamically, so CTOV, Epic Villages… work without a hardcoded list). The native `structure_set` exclusion zone (a single set, ≤ 16
  chunks) is deliberately not used.
* Cities are in `#minecraft:village` (Waystones, Guard Villagers… which read this tag will see them; only `locate` has been verified).

## Development tools (`tools/`)
`gen_data.py` (pools/tags/structure set from the vanilla pools), `gen_landmarks.py`, `gen_compat.py`, `validate.py`, `rcon.py`,
`try_spawn.py`, `restart_test.sh` (isolated test server in `testserver/`).

## License

Released under the [MIT License](LICENSE).
