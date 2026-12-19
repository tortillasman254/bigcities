# Big Cities — technical notes

Implementation details, engine limits and extension points. For the player-facing overview, see the [README](../README.md).

## Engine limits (checked against the 1.20.1 sources)

| Topic | Finding |
|---|---|
| Jigsaw structure | `size` ∈ [0,7], `max_distance_from_center` ∈ [1,128] (including terrain adaptation): too small for a city → **custom** structure |
| Structure reach | `ChunkGenerator.createReferences` only attaches a structure to chunks within ≤ 8 chunks of the start chunk: **hard cap ≈ 270 blocks** whatever the technique. Cities have R = 126-134 (config), i.e. 252-268 in diameter |
| Structure tag | `data/<ns>/tags/worldgen/structure/` (confirmed by CTOV). Our structures are added to `#minecraft:village`; `/locate structure #minecraft:village` finds them |
| Villagers of a vanilla village | `minecraft:villager` entities in the `village/<biome>/villagers/*.nbt` templates, placed through the `.../villagers` jigsaw pools |
| `/locate` | only understands `random_spread` and `concentric_rings`: our placement **extends** `RandomSpreadStructurePlacement` |

## Architecture

* **Server-side only**: only vanilla registries are used (StructureType, StructurePieceType, StructurePlacementType).
  A vanilla client can connect (`displayTest=IGNORE_SERVER_VERSION`).
* **No compile-time dependency** on any other mod. Third-party mods are only referenced by `ResourceLocation`
  in optional datapacks; if they are missing, nothing crashes.
* `CityStructure` (StructureType) → `CityPlanner`: computes the layout in code (squares, E-W/N-S streets, rows of lots,
  districts: center, inns, craftsmen, residential, outskirts), picks buildings from **template pools**
  and orients them so their `minecraft:building_entrance` jigsaw faces the street.
* Roads, square (fountain, stalls, bell), terracing pads, walls, towers, gates, fields, pens: `CityPiece`
  (a single serializable piece type, blocks placed programmatically, no NBT).
* Terrain: 8-block sampling, smoothing + slope limiting, rejection of sites with > 22% water or too rugged
  (early rejection in a single coarse pass so `/locate` stays fast), lots refused in water / on cliffs.
* Population: `PopulationManager` (see below). **The mod never assigns a profession itself.**

### Landmarks

`tavern`, `kitchen` (restaurant), `bakery`, `butcher`, `fishmonger`, `covered_market`, `forge`, `library`, `church`, `town_hall`,
`stables`, `mill`, `warehouse`, `well_fountain`, `tenement` (apartment building, 12-16 beds) + the **market square** generated in code
(fountain, 8 stalls, benches, bell). Every profession landmark contains the real vanilla workstation (smoker, barrel, lectern,
blast furnace, grindstone, cartography table, brewing stand…). The NBTs are **generated** by `tools/gen_landmarks.py` (vanilla blocks
only, palette per biome: plains / desert / savanna / taiga / snowy). Biome variants: same vanilla pools
(`minecraft:village/<biome>/houses` etc. copied into `bigcities:city/<biome>/…`).

Landmark weight / min / max / minimum distance and allowed districts: JSON `data/bigcities/bigcities_landmarks/*.json`
(can be changed by datapack). City themes (merchant, farming, crafting, balanced): `theme_weights` multipliers.

### Fields

Crops come from the **block tags** `#bigcities:farm_crops_<classic|garden|pumpkin|cane|bamboo|berry|greenhouse|paddy>` and
`#bigcities:orchard_leaves_<biome>` (vanilla values by default). A crop is only placed if the block's soil rule accepts it
(`BushBlock#mayPlaceOn`, overridden by modded crops); otherwise it falls back to wheat. (`BlockState#canSurvive` cannot be used
during generation: it requires sky light, which does not exist yet, so every crop would fail.)

### Houses

The `bigcities:city/<biome>/houses` pools contain the vanilla houses plus **10 house types × 2 variants × 5 biomes** (about 40% of
the houses placed). Every bed and chest is reachable on foot (checked by script). Sources: `tools/house_builders.py`,
`tools/house_lib.py`; regenerate with `python tools/gen_houses.py --install && python tools/gen_data.py <vanilla_data>`.
`tools/gen_houses.py` also writes isometric previews to `houses_wip/`.
Window panes, fences and low walls store their connections in the template (the game does not recompute them for pooled
structures): this is also applied to the landmarks.

## Capitals

A structure cannot exceed ~270 blocks (the engine only links it to chunks within 8 chunks of its start; raising the jigsaw limits
changes nothing). Rather than patching the engine (a mixin on `createReferences` and the `ChunkStatus` ranges, which would affect
all worldgen from every mod), a **capital** is an N × N square of 256 × 256 **tiles**: each tile is a normal structure,
and the tiles of one capital are placed deterministically 16 chunks apart (`CapitalGrid`, `CapitalPlacement`).

* **Deterministic existence**: whether a capital exists depends on the seed alone (rarity roll `chance` + site test using climate noise:
  9 points inland, no mountains or coast). All tiles therefore agree and no tile fails on its own; the terrain only
  shapes the capital (lots on water or with slope > 6 blocks are skipped, rivers cut through streets).
* **Village replacement** (`capitals.replaceVillages`, default true): the "village" structure sets are wrapped at startup
  (`GuardedPlacement`) so they no longer place a village start within the footprint + 10 chunks. This is required: a
  village placement point exists in every 34-chunk cell regardless of biome, so a 49 × 49 chunk footprint is never free of them
  (first version: no capital ever generated). With `replaceVillages=false`, capitals avoid villages and become
  extremely rare. Regular cities always avoid both villages AND capitals.
* **Bridges**: `RoadPainter.bridge`, `HeightGrid.followBridged` (capped at 44 blocks of water in a row).
* **Districts** (`Archetype`): each one changes the building mix, the share of pens and workshops, the street offset and the
  central square style (`PlazaPainter`).
* The flavor (plains/desert/…) comes from the center's biome (failing that: from temperature) for the whole capital.
* `/locate` radius for capitals is in placement **cells**, not chunks.

## Guards, theft and loot

* `TheftWatch` checks container access inside a city against line of sight from villagers/golems (radius 20).
* Golems within 48 blocks turn hostile for ~30 s; up to 2 guards spawn as reinforcements (outside the golem cap).
* **Wanted level**: repeated theft within `wantedMemoryTicks` (5 min) raises the level (max 5): +2 guards (cap `maxGuards`),
  +25% alert radius and longer golem anger per level.
* Loot tables: `bigcities:chests/city/{household,provisions,stock,civic}` (food, planks, string, paper; ~2% chance of an emerald per
  roll, many empty rolls; every container always holds at least one mundane item) instead of the vanilla village tables.
  Rare jackpot: `bigcities:chests/city/windfall` (2 to 4 valuable stacks). A datapack can redefine all of these.

## City life (1.1.0)

* Names and colours: `worldgen/CityNames.java` (derived from seed + city key). The identity is packed in the PLAZA piece
  parameter (`CityPlanner#identityMeta`); banner colour in the tower/gate piece parameter.
* Events: `events/CityEvents.java`. Today's roll per city is saved per dimension (`events/EventSavedData.java`, `data/bigcities_events.dat`). Running events are not resumed after a restart; raiders carry the `bigcities_raider` tag and are rejected on load when no running raid tracks them.

## Progressive population

Nothing is created in bulk at generation time (only `initialVillagerFraction` of houses get a villager through the vanilla
`villagers` pool). Every `spawnIntervalTicks`, around each player inside a city, the manager places villagers on real
**bed POIs** (`PoiTypes.HOME` via `PoiManager`: modded beds count), up to `maxActiveVillagers` around the player and
`maxVillagersPerCity` in total; golems are capped at `maxGolemsPerCity` near the bells (`PoiTypes.MEETING`), and golems
"summoned" by villagers beyond the cap are cancelled. Professions are assigned by the vanilla AI via job sites,
modded workstations included (tag `minecraft:point_of_interest_type/acquirable_job_site`).

## Compat packs

Packs (in `compat/`, embedded in the jar under `compat/<pack>/`) are enabled automatically (`AddPackFindersEvent`, `PackType.SERVER_DATA`,
required pack `BUILT_IN`, detection via `ModList.isLoaded`) only if one of the targeted mods is loaded.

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
* REPLACE mode: at server startup, the structures in the `#bigcities:replaced_villages` tag (by default the 5 vanilla villages)
  are removed from all structure sets (restart required).

## Known limitations

* Capital road heights at tile junctions are smoothed separately (16-block margin); a 1-2 block offset is possible.
* The first load of a capital generates its 2,401 chunks progressively; a player approaching quickly will feel the load.
* Kaleidoscope: `stove` POIs are registered, but villagers have not been observed claiming the **chef** profession.
* Farmer's Delight compat is unverified (block ids written without the jar; wrong ids are ignored).
* Theft detection only covers container access (not breaking crops, nor stealing from a pen); a chest you placed yourself in a
  city house also counts.
* `modGuardEntities` (e.g. `guardvillagers:guard`) is untested without the mod installed.

## Development tools (`tools/`)

`gen_data.py` (pools/tags/structure set from the vanilla pools), `gen_landmarks.py`, `gen_houses.py`, `gen_compat.py`, `validate.py`,
`walk_check.py`, `render_preview.py`, `rcon.py`, `try_spawn.py`, `restart_test.sh` (isolated test server in `testserver/`).

Build: `JAVA_HOME=<jdk17> ./gradlew build` → `build/libs/bigcities-<version>.jar`.
