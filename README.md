<p align="center">
  <img src="branding/logo_400.png" alt="Big Cities logo" width="200">
</p>

<h1 align="center">Big Cities</h1>

<p align="center">
  <a href="https://www.curseforge.com/projects/1798310"><img src="https://img.shields.io/curseforge/dt/1798310?logo=curseforge&label=CurseForge&color=F16436" alt="CurseForge downloads"></a>
  <a href="https://github.com/tortillasman254/bigcities/releases/latest"><img src="https://img.shields.io/github/v/release/tortillasman254/bigcities?label=release" alt="Latest release"></a>
  <img src="https://img.shields.io/badge/Minecraft-1.20.1-62B47A" alt="Minecraft 1.20.1">
  <img src="https://img.shields.io/badge/Forge-47.x-1E2D3B" alt="Forge 47.x">
  <a href="https://github.com/tortillasman254/bigcities/actions/workflows/build.yml"><img src="https://github.com/tortillasman254/bigcities/actions/workflows/build.yml/badge.svg" alt="Build"></a>
  <a href="LICENSE"><img src="https://img.shields.io/github/license/tortillasman254/bigcities" alt="MIT license"></a>
</p>

<p align="center">
  <b>Villages are cute. Cities are epic.</b><br>
  A server-side Forge mod that adds huge vanilla-style cities and 770-block capitals,<br>
  with walls, districts, farms and hundreds of villagers. No new blocks or items.
</p>

<p align="center">
  <a href="https://www.curseforge.com/projects/1798310">Download on CurseForge</a> ·
  <a href="https://github.com/tortillasman254/bigcities/releases">GitHub releases</a> ·
  <a href="CHANGELOG.md">Changelog</a> ·
  <a href="docs/TECHNICAL.md">Technical notes</a>
</p>

---

![Capitals: a 3x3 metropolis about 770 blocks across, seen from above](branding/gallery/1_capital.png)

## Features

### 🏙️ Cities, ~250 blocks wide
* **90 to 130 houses** plus apartment buildings, in the local biome style (plains, desert, savanna, taiga, snowy).
* **Real districts**: market centre, inns, craftsmen, residential streets, outskirts, around a market square with a fountain, stalls and a bell.
* **15 kinds of landmarks**, two designs each: tavern, kitchen, bakery, butcher, fishmonger, covered market, forge, library, church,
  town hall, stables, mill, warehouse, well fountain, tenement. Each profession building has the real vanilla workstation.
* **10 custom house types**: townhouse, shop house, villa, courtyard house, tower house, cottage, longhouse, manor, half-timbered house, terrace house.
* **A rampart** with towers and gates, and a **ring of farms**: 13 kinds of fields, from wheat and vineyards to orchards, greenhouses, pens, beehives and rice paddies.
* **Bridges** wherever a road crosses a river or a lake.

![Cities: about 250 blocks across, with streets, a market square, walls, towers and farmland](branding/gallery/2_city.png)

### 🏰 Capitals, ~770 blocks wide
* A rare 3×3 metropolis (configurable up to 5×5, ~1,280 blocks) whose **nine quarters each have a personality**:
  market, craftsmen, inns, temple, scholars, garrison, gardens, residential and the grand centre.
* Broad tree-lined avenues between quarters, walls and farms on the outside only.
* Capitals replace the villages in their footprint. Bring a bed and a map.

### 🎉 City life
* Every city has a **name and a colour**, shown as a title when you walk in, and on banners on its towers and gates.
* **Events**, at most one per city per day: market days (a wandering trader on the square), festival nights (fireworks)
  and **raider attacks** (boss bar, Hero of the Village reward).
* **Villagers arrive progressively** near the players, on real beds, up to hundreds per city. Professions come from the vanilla AI.

### 🛡️ Guards and theft
Open a chest in sight of a villager or golem and the city turns on you: golems turn hostile, guards come running, prices go up.
Repeat offenders raise their **wanted level**. City loot is deliberately modest, with rare jackpots.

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

1. Download the jar from [CurseForge](https://www.curseforge.com/projects/1798310) or the [Releases](https://github.com/tortillasman254/bigcities/releases) page.
2. Put it in the server's `mods/` folder (Minecraft 1.20.1, Forge ≥ 47.1).
3. That's it. **Nothing to install on the client**: vanilla clients can join, and every resource pack keeps working.

Optional: Lithostitched lets third-party datapacks add buildings to the cities.

Cities coexist with villages (vanilla, CTOV, Epic Villages…), or can replace them via the config.
New cities only appear in newly generated chunks.

## Commands (OP level 2)

| Command | What it does |
|---|---|
| `/bigcity locate [capital]` | Nearest city or capital. `/locate structure #bigcities:city` and `#bigcities:capital` also work. |
| `/bigcity spawn <biome> [force] [tiles]` | Generates a city (or a capital with `tiles` = 3) around you. The server freezes while it generates. |
| `/bigcity info` | Size, buildings, beds, workstations, villagers and golems of the city you are in. |
| `/bigcity event [market\|festival\|raid\|stop]` | Shows today's event, or starts / stops one right away. |
| `/bigcity map` | Writes a top-down PNG of the city to `bigcities_maps/`. |
| `/bigcity populate` | Forces a villager population cycle. |
| `/bigcity scan` | Lists modded blocks found in the city (to check compat packs). |
| `/bigcity darkspots` | Shows dark outdoor spots where monsters could spawn at night. |
| `/bigcity thieftest` | Simulates a theft at your position. |

## Configuration

Everything is in `config/bigcities-common.toml`:

* **Rarity and size**: `spacingChunks`, `separationChunks`, `spawnChance`, `minRadius`/`maxRadius`, `villageExclusionChunks`.
* **Mode**: `ADD_TO_VILLAGES` (default) or `REPLACE_VILLAGES`.
* **Biomes and look**: `enable_<biome>`, `walls`, `towers`, `fields`, `animalsPerPen`, `themeWeights`, `landmarks.overrides`
  (e.g. `"tavern=10,3,12"` = weight, min, max), `extraHousePools_<biome>` to add other mods' houses.
* **Population**: `maxVillagersPerCity`, `maxActiveVillagers`, `activeRadius`, `spawnIntervalTicks`, `spawnPerCycle`, `babyChance`,
  `initialVillagerFraction`, `maxGolemsPerCity`.
* **`[capitals]`**: `enabled`, `tiles` (3), `spacingChunks`, `separationChunks`, `chance`, `replaceVillages`.
* **`[theft]`**: alert radius, guards, wanted level, `modGuardEntities` (e.g. `guardvillagers:guard`).
* **`[events]`**: `enabled`, `entryTitles`, `marketChance`, `festivalChance`, `raidChance`, `raidSize`, `raidDurationTicks`.
* `enableCompatPacks`, `guaranteeWaystone`.

Landmarks and loot tables can also be changed by datapack: see the [technical notes](docs/TECHNICAL.md).

## Mod compatibility

Compat packs are built into the jar and turn on by themselves when the matching mod is installed.

| Mod | What you get | Status |
|---|---|---|
| Croptopia | ~70 crops in the fields, fruit trees in the orchards | ✅ tested |
| Kaleidoscope Cookery / Tavern | Kitchen and bar variants of the landmarks, extra crops | ✅ tested (the *chef* profession is not picked up yet) |
| Waystones | A waystone at the north gate | ✅ tested |
| Farmer's Delight | Cabbage, onion, tomato and rice fields | ⚠️ untested |
| ChoiceTheorem's Overhauled Village (CTOV) | Cities keep their distance from CTOV villages; its houses can be added via config | ✅ tested |

Want to add support for another mod? See [Adding a compat pack](docs/TECHNICAL.md#adding-a-compat-pack).

## Building from source

```sh
./gradlew build
```

Requires JDK 17. The jar ends up in `build/libs/`. Every push is built by GitHub Actions, and pushing a `v*` tag publishes a release with the jar attached.

## License

Released under the [MIT License](LICENSE).
