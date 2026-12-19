# Changelog

## 1.1.1

### Fixed
- Raiders left over from a city raid (server restarted mid-raid, or raiders in unloaded chunks when the raid ended) no longer stay in the city: they are removed when they load. `/bigcity event stop` and server shutdown also remove the raiders of running raids.
- Today's city event roll is now saved with the world (per dimension): a restart no longer re-rolls or replays the day's event, and switching worlds in single player no longer carries events over.

### Changed
- Errors that were silently ignored during city generation, population and village replacement are now logged (invalid `extraHousePools` ids are reported once as a warning, the rest at debug level).

## 1.1.0

### Added
- **City names and colours.** Every city gets a name built from its biome (Ashford, Qaesh, Ulfheim, Frostgard...) and a colour.
  All quarters of a capital share them. Walking in shows the name as a title; inside a capital, the quarter name shows when you
  cross into another quarter.
- **City events**, at most one per city and per in-game day, only where a player is:
  - *Market day* (morning): a wandering trader and his llamas set up on the main square.
  - *Festival night* (dusk): 90 seconds of fireworks over the square in the city colour.
  - *Raider attack*: pillagers and vindicators march from a gate to the square, with a raid horn and a boss bar. Beat them for
    Hero of the Village and a few emeralds. Survivors retreat after 5 minutes. Never on Peaceful, no Bad Omen.
- **Visuals:** city banners on top of the towers and under the gates; tree-lined avenues in capitals; smoking chimneys
  (lit campfires) on the custom houses; snowy cities now look different from taiga cities (pale stripped spruce walls, dark oak
  roofs and doors).
- Config section `[events]` (all chances, raid size and duration, entry titles on/off).
- Commands: `/bigcity event [market|festival|raid|stop]`, `/bigcity darkspots`.

### Changed
- Capitals in snowy plains and snowy taiga now get the snowy style (they used to become plains or taiga capitals). This only
  affects capitals generated from now on.

### Notes
- Banners, avenue trees, chimneys and the new snowy style only appear in newly generated chunks. Names, titles and events work
  in existing cities too.

## 1.0.1

### Added
- **10 new house types**, 2 variants each, in all 5 biomes (100 new buildings, about 40-50 % of the houses in a city):
  townhouse (3 storeys, jettied upper floors), shop house (open shopfront with a striped awning), villa (veranda and balcony),
  courtyard house, tower house, L-shaped cottage with a front garden, longhouse, manor, half-timbered house, terrace house
  with a roof garden.
- Every new house has a street-facing door, beds, a loot chest, a kitchen corner and villager spots.
  All beds and chests are reachable on foot from the front door.
- The debug log (`debugLog = true`) now lists how many houses of each type were placed.

### Fixed
- Window panes, fences and low walls on all landmark buildings (taverns, kitchens, forges, libraries, churches...) were
  placed as isolated posts because the game does not recompute their connections for pooled structures.
  Their connections are now stored in the templates (also for the Kaleidoscope variants).

### Technical
- Version bumped to 1.0.1.

## 1.0.0

- Initial release: vanilla-style cities (~250 blocks wide) and 3x3 capitals (~770 blocks wide) with districts, walls, towers, gates,
  bridges, farmland, 15 landmark types, progressive villager population, theft detection with guards and wanted levels,
  loot tables with rare windfalls, compat packs (Croptopia, Kaleidoscope, Waystones, Farmer's Delight), commands and config.

---

### Short version for the CurseForge "Changelog" field

```
1.1.1
* Fixed raiders from a city raid staying in the city after a server restart
* Today's city event is now saved with the world (no re-roll or replay after a restart)
* Errors during city generation are now logged
```

```
1.1.0
+ City names and colours, shown as a title when you walk in (and quarter names inside capitals)
+ City events: market days (wandering trader on the square), festival nights (fireworks), raider attacks (boss bar, Hero of the Village reward)
+ City banners on towers and gates, tree-lined capital avenues, smoking chimneys, a distinct snowy style
+ New config section [events], commands /bigcity event and /bigcity darkspots
* Snowy-biome capitals now use the snowy style
```

```
1.0.1
+ 10 new house types (2 variants each, all biomes): townhouse, shop house, villa, courtyard house, tower house, cottage, longhouse, manor, half-timbered house, terrace house
+ Houses have beds, loot chests, kitchens and villager spots
+ Debug log shows which house types were placed
* Fixed window panes, fences and walls on landmark buildings showing up as lone posts
```
