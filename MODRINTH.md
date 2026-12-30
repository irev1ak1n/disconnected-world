# Modrinth upload instructions

**For the project owner.** Nothing is uploaded or published by the build or by any script. These are the steps to do it
by hand. Do the checks in [COMPATIBILITY.md](COMPATIBILITY.md) first: every jar is compiled and inspected, none is
runtime-verified by the build.

## 1. Files

1. `./gw.ps1 assemble`, then `python tools/make_dist.py`.
2. Upload from `dist/`. Compare each file with `dist/SHA256SUMS` after upload.

## 2. Project page (first time only)

| Field | Value |
| --- | --- |
| Name | Disconnected World |
| Summary | Floating-island worlds in the Overworld, Nether and End: 28 island families, micro islands and stepping-stone routes. Server side. |
| Categories | World generation |
| Loaders | Fabric |
| Environment | Server side required, client optional (clients need nothing) |
| License | MIT (see LICENSE) |
| Dependency | Fabric API (required) |

## 3. Description text

Disconnected World turns the Overworld, the Nether and the End into floating islands stacked in three dimensions. The
mod is server side: unmodified clients can join. It works in single player and on dedicated servers.

- 28 island families, each with its own 3D shape: ten shared families, six Overworld (sky caldera, twin rift, stone arch,
  terraced highlands, hanging gardens, shattered continent), six Nether (basalt organ, magma caldera, crimson labyrinth,
  inverted fangs, ash cavern, warped shelves) and six End (broken halo, cathedral arches, hollow geode, needle forest,
  forked mesa, celestial chain).
- Micro, small and medium islands around every large island and chains of stepping stones between neighbours, so you can
  jump, bridge and build short stairs instead of crossing huge voids. Some islands are deliberately hard to reach.
- Real terrain on the islands: biomes, soil, trees, caves, ores, lush caves with vines, Nether fungi and basalt, End chorus.
- Progression is kept: spawn on a large surface island, strongholds, fortresses, bastions, End cities and the dragon fight.
- Commands `/disconnectedworld status|types|locate|config|inspect|stats|preset|reload` and settings for density, micro
  islands, traversal spacing and regional clustering.

Create a new world: the island layout is fixed when a world is created. Old worlds keep their layout.

**Status:** all jars are compiled and their metadata inspected, but most versions have not been started in game yet. Only
Minecraft 26.3 has been played. Minecraft 1.20.2 has its own jar that has never been run. Report problems with the exact
Minecraft version, the jar name and `/disconnectedworld status`.

## 4. Versions

Create one version per jar. Loader: Fabric. Required dependency: Fabric API. Use "beta" until the jar has been played.

| Jar file | Game versions | Java |
| --- | --- | --- |
| `disconnected-world-mc1.20.1-0.1.0.jar` | 1.20, 1.20.1 | 17 |
| `disconnected-world-mc1.20.2-0.1.0.jar` | 1.20.2 | 17 |
| `disconnected-world-mc1.20.4-0.1.0.jar` | 1.20.3, 1.20.4 | 17 |
| `disconnected-world-mc1.20.6-0.1.0.jar` | 1.20.5, 1.20.6 | 21 |
| `disconnected-world-mc1.21.1-0.1.0.jar` | 1.21, 1.21.1 | 21 |
| `disconnected-world-mc1.21.4-0.1.0.jar` | 1.21.2, 1.21.3, 1.21.4 | 21 |
| `disconnected-world-mc1.21.8-0.1.0.jar` | 1.21.5, 1.21.6, 1.21.7, 1.21.8 | 21 |
| `disconnected-world-mc1.21.10-0.1.0.jar` | 1.21.9, 1.21.10 | 21 |
| `disconnected-world-mc1.21.11-0.1.0.jar` | 1.21.11 | 21 |
| `disconnected-world-mc26.3-0.1.0.jar` | 26.3 | 25 |

Do not select a game version outside a jar's row.

## 5. Version changelog

Same text as step 4 of CURSEFORGE.md.
