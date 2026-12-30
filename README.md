# Disconnected World

Fabric mod that turns the Minecraft world into floating islands stacked in three dimensions: Overworld, Nether and End.
It is server side, so unmodified clients can join, and it works in single player and on dedicated servers. One release
covers 20 Minecraft versions from 1.20 to 26.3 with 10 jars (see [COMPATIBILITY.md](COMPATIBILITY.md)).

**Status:** every jar compiles and its metadata was inspected. Nothing of layout version 5 (the current generation) has
been run on any version by the build process; gameplay was checked by hand on Minecraft 26.3 only.

## Install

1. Install Fabric Loader 0.17.0 or newer and the Fabric API for your Minecraft version. Java 17 for 1.20-1.20.4, Java 21
   for 1.20.5-1.21.11, Java 25 for 26.3.
2. Put the jar for your Minecraft version in `mods/`. [COMPATIBILITY.md](COMPATIBILITY.md) says which jar fits which
   version; the files are in `dist/` with `SHA256SUMS`.
3. Create a **new** world. The island layout is fixed per world when it is created. Old worlds keep the layout they were
   made with (layout versions 1 to 4 still generate as before).
4. `/disconnectedworld status` on a new world starts with `generator: landscape v5`.

Multiplayer: install the mod and Fabric API on the server only. Clients need nothing. The world spawn is a surface island at least 56 blocks wide with soil, headroom and wood nearby; new
players who would appear over the void are moved there once.

## What is generated (layout version 5)

Vanilla generates the terrain first; the mod then cuts it into islands and rebuilds every column, so biomes, soil,
vegetation, ores, caves and structures stay recognisable. Every island is a different 3D shape from its own recipe. All
placement depends only on the world seed, dimension and layout version.

**28 island families** (details and sizes in [CONFIGURATION.md](CONFIGURATION.md)):

- *All dimensions (10):* organic, massive, fractured, rugged, cavern, arch, crescent, cluster, plateau, fragment.
- *Overworld only (6):* sky caldera, twin rift, stone arch, terraced highlands, hanging gardens, shattered continent.
- *Nether only (6):* basalt organ, magma caldera, crimson labyrinth, inverted fangs, ash cavern, warped shelves.
- *End only (6):* broken halo, cathedral arches, hollow geode, needle forest, forked mesa, celestial chain.

**Micro islands and survival traversal.** Around every island of 28 blocks or more the generator adds micro (6-15 blocks),
small (16-40) and medium (40-100) islands at similar heights with edge-to-edge gaps of 2-6, 5-12 and 10-25 blocks, measured
between real terrain edges. Neighbouring large islands are linked by chains of stepping stones that bend to climb or
descend (at most 3 blocks between stones), with branching routes. Each region rolls a pattern: archipelago, central mountain
ringed by fragments, chain region, broken range, open sky or normal. So a player can reach nearby islands by short bridges,
jumps and small staircases without an Elytra. Not every island is reachable on purpose, and chains never cross the borders of
a layout cell (about 750 blocks) or of a 192-block vertical region.

**Surfaces and features.** Ocean floors become grass, steep ground shows rock, tall peaks get snow. Trees on former ocean
floors are planted whole; trees are never kept close to an island edge. Lush caves, hanging vines under grassy islands,
sealed water pools on terraces and lava pools in calderas. Nether islands get themes (wastes, crimson, warped, basalt, soul)
with huge fungi, basalt spires, lava pools, twisting vines and glowstone in caves. End islands grow complete chorus plants.
Water and lava are kept only where banks or rock hold them; no floating fluid.

**Dimensions.** The Overworld uses real surface terrain. The Nether uses the cavern floor and keeps lava, fortresses and
bastions; the End keeps the central island, towers, exit portal and gateways untouched (arena radius configurable) and adds
islands around it. Stronghold portal rooms, fortress throne rooms, bastions and End cities are placed whole.

**Structures** move as a unit with the island that hosts them; one with no host island is removed together with its start.

## Commands and configuration

Commands (permission level 2): `/disconnectedworld help|status|inspect|stats|preset|reload|types|config|locate`.

- `status` shows the generator and the layout of this world; `types` lists the families, weights and sizes.
- `config show`, `config set <setting> <value>` and `config reset` edit the config for **new** worlds only.
- `locate [surface|underground|deep|<family>|micro] [radius]` finds the nearest island of a category or family.

Settings are in `config/disconnectedworld.json`, see [CONFIGURATION.md](CONFIGURATION.md): presets, island size limits,
gaps, `density`, `clusterFrequency`, `microFrequency`, `traversalSpacing`, `regionalClustering`, per family
`enabled`, `weight` and size ranges, progression protection, End arena radius, spawn safety and fluid mode (`natural`,
`contained`, `controlled`; controlled is the default and caps fluid ticks).

## How it works

- `core/IslandField` lays islands out per layout cell and vertical region. `Archipelago` then fills each cell with micro
  islands and stepping-stone chains. `Forms4` and `IslandShape` give each island its outline, underside and carved caves.
- `mod/ChunkProcessor` runs after features and before lighting and rebuilds each column from the island mask. `SurfacePass`
  shapes the surface; `Flora` adds trees, fungi, chorus, vines and pools; `SpawnSafety` picks the spawn.
- Version differences are small layers under `compat/` chosen per version in `versions.json`.

## Build

    ./gw.ps1 assemble
    python tools/make_dist.py

`assemble` builds all ten jars (never use `build`, which runs the tests). `make_dist.py` inspects each jar's metadata,
copies the jars to `dist/`, writes `dist/SHA256SUMS`, `dist/COMPATIBILITY.md` and `dist/INSTALL.txt`, and moves anything else
out of `dist/`. Nothing is published by any script. Real-server check scripts live in `tools/` (see MANUAL_TEST.md for the
checklist a person should run).

## Known limitations

- **Not run:** layout version 5 and the 28 families have no automated or runtime result on any version. Nine jars have never
  been started with the final generation; 1.20.2 has never been started at all (its earlier crash was fixed by building a
  jar against 1.20.2 itself).
- Chains and satellites never cross a layout cell or a vertical region, so some neighbouring islands are not linked.
- Planned hop heights can be a block or two off where large islands have hills.
- Some large, flat, mostly bare stone islands can still generate in the Overworld (islands that copy underground bands or
  rocky source terrain). A refinement was considered and deliberately left out of this release.
- Most trees are vanilla trees that move with their ground; only former ocean floors get planted trees.
- Pools are small, per chunk, not large lakes. No waterfalls, no ramps between shelves, no leaning spires.
- Structure start and bounding-box Y values keep their original height, so `/locate` Y is not meaningful. A structure on a
  small island loses pieces that fall outside it, except critical ones.
- Generation costs more CPU than vanilla. First load of a layout cell is heavier because every large island is sampled
  for the satellite pass; this has not been measured.
- The old unit tests in `core/src/test` no longer match the current signatures and were not run.

## Automated results from earlier layouts (not repeated for layout version 5)

These were measured with scripted clients on layout versions 1 and 2, before the landscape redesign, the 18 added families and
micro islands. They say nothing about layout version 5 and are kept as a record only.

| Check | 1.20.1 | 1.21.1 | 1.21.11 | 26.3 |
| --- | --- | --- | --- | --- |
| Core unit tests | pass | pass | pass | pass |
| Island layout vs computed boxes, no terrain outside boxes (`verify_islands`, seed 424242) | pass | pass | pass | pass |
| Structures: block entities on matching blocks, loot kept, 0 errors (`verify_structures`, seed 8675309) | pass, 29 BEs | pass, 42 BEs | pass | pass |
| 3 bots: join on the spawn island, explore, bridge, break, reconnect, restart, fresh client after restart (`verify_multiplayer`) | 19/19 | 19/19 | 19/19 | 20/20 |
| Stronghold, 12 Eyes, End, dragon, exit portal, gateway to outer islands (`verify_endgame`) | 14/14 | 14/14 | 14/14 | 14/14 |
| Nether islands match layout, bridge and chest survive restart | pass | pass | pass | pass |
| Progression (`verify_progression`) | pass | pass | pass | pass |
| Spawn safety, 100 random seeds each, surface island required (`verify_spawn gen:100`) | 100/100 | 100/100 | 98/100, 100/100 after the fix (b) | 99/100, 100/100 after the fix (b) |
| Critical structures on 2 seeds: portal room 12 frames, blaze spawners, bastion and End city chests (`verify_critical`) | pass | pass | pass (c) | pass |
| Island blocks equal vanilla source blocks, ores match at the same positions (`verify_distribution`) | 98.9 percent, pass | 97.8 percent, pass | 97.0 percent, pass | 96.7 percent, pass |
| Layout distribution (width, length uniform; 2-5 islands per region) | pass | pass | pass | pass |
| Admin commands and layout lock (`verify_commands`) | pass | pass | pass | pass |

(b) Three runs landed with a flower at the feet block. The spawn now requires an air or replaceable feet and head block;
the three seeds and the default seeds pass on the final jars (the other seeds picked the same spots before and after, as
they passed the same check).
(c) 1.21.11 ran with fortress chests still required; the fortress's blaze spawners and bricks were present, and chests
are an optional fortress piece, so the check no longer requires them.
Multiplayer: the Mineflayer 1.21.1 client may log a packet parse error for a fresh client after a restart (it also does
on a plain Fabric server). The final runs saw the persisted blocks anyway; the test keeps a skip only for that case.

On an idle machine, 1.20.1, seed -77, 256 forceloaded chunks, one round (wall s / CPU s): vanilla 28.0 / 125, chunk
pipeline changes only 28.7 / 124, full mod without spawn search 38.9 / 141. So the pipeline hook itself is free there; the
cost is the per-chunk rebuild and relighting. Extended benchmarks were skipped for this release.

Generation timing, seed -77, 144 forceloaded chunks, one round on a loaded machine (wall s / CPU s): 1.21.1 vanilla
27.4 / 107, mod 30.8-35.8 / 108-135; 1.20.1 vanilla 21.2 / 89, mod 33.0-48.1 / 119-170. Timings on this machine vary by
20 percent or more, so treat them as rough.

Timing, 144 forceloaded chunks, seed -77, three rounds each: vanilla 19-23 s wall and 101-113 s CPU; mod with spawn
search off 28-38 s wall and 110-144 s CPU. The mod's own chunk pass averages about 4 ms per chunk, so most of the
extra cost is light and neighbour work on the sparse geometry. Wall time on this shared machine varies by 20 percent
between rounds. Fluid modes, seed -77, 256 chunks, one run on a heavily loaded machine (other programs were using most of the
memory, so absolute times are inflated): average tick vanilla 4.1 ms, natural 8.9 ms, contained 5.5 ms, controlled
5.6 ms (125979 fluid ticks deferred by the budget). Generation 33 s vanilla, 54-60 s with the mod. `controlled` is the
default because it keeps the natural edge flow while cutting the tick cost by about 37 percent against natural.
Compact preset, seed 424242, 256 chunks, 1.21.11, one run: generation 28 s vanilla, 71 s natural, 63 s contained, 62 s controlled
(65152 fluid ticks deferred); average tick 7.0, 3.0, 2.4 and 4.4 ms. The mod's chunk pass averaged 15-17 ms per chunk here.
