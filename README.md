# Disconnected World

Fabric mod (server side; unmodified clients can join) that turns the generated Minecraft world into floating
islands stacked in three dimensions. Supports 19 Minecraft versions (1.20.2 not supported) from 1.20 to 26.3 with 9 jars, single-player and dedicated servers (see
[COMPATIBILITY.md](COMPATIBILITY.md)).

## Install

1. Install Fabric Loader 0.17+ and the Fabric API for your Minecraft version. Java 17 for 1.20-1.20.4, 21 for
   1.20.5-1.21.11, 25 for 26.3.
2. Put the matching `disconnected-world-mc<jar>-0.1.0.jar` in `mods/`. COMPATIBILITY.md lists which jar fits which
   Minecraft version. Jars are collected in `dist/` by `python tools/make_dist.py` (see `dist/SHA256SUMS`).
3. Create a **new** world. The island layout is frozen per world when it is first created.

## Island types

The default `varied` layout mixes five island types in one world:

| Type | Share of islands | Width | Look |
| --- | --- | --- | --- |
| organic | 35% | 48-112 | Irregular outlines, hills, forests, rocky undersides. The base of the world |
| massive | 20% | 120-256 | Whole landscapes with mountains, valleys, forests and caves |
| fragment | 10% | 24-64 | Smaller broken-off pieces of land |
| rugged | 20% | 64-144 | Cliffs, pillars, arches, caves and overhangs, big height changes |
| cluster | 15% | 110-200 (whole group) | A big central island ringed by smaller ones at other heights |

The shares are how often a type is picked, not how much volume it fills. In the Nether massive is picked 1.4 times and
rugged 1.3 times as often; in the End massive 1.3 times, cluster 1.2 times and fragment 0.6 times as often.

### How surface islands are built

Worlds made with this version use layout version 2. The island outline and underside come from the layout, but the top
is the real vanilla terrain of that spot, so hills, forests, rivers and biomes stay recognisable:

1. The ground height of every column is found (trees, leaves and plants are not ground).
2. The island keeps everything from the underside up to the top of the trees, so trees are always whole. The underside
   depth is measured from the local surface, with bowls, lobes, wedges, terraces, arches and caves from the shape.
3. Tall mountains are compressed above a limit instead of being cut flat.
4. Trees too close to the outline are removed, and leaves without a trunk nearby go with them.
5. Water is kept only in shallow ponds well inside the island whose banks hold it. Oceans and rivers become land of the
   same seabed material, moving water is removed, and any fluid that borders open air is removed.
6. In the End, columns with no vanilla ground get end stone terrain from the island's own relief. The Nether uses the
   cavern floor as ground and ignores the roof.

Layouts made before this change keep their old behaviour (they are stored as version 1 in the world).

Types can be turned off, re-weighted and resized
(see [CONFIGURATION.md](CONFIGURATION.md)). Old presets such as `classic_3d` still work and generate exactly as before.

## How it works

- `core/IslandField` lays islands out deterministically from world seed, dimension and algorithm version. Space is cut
  into horizontal cells independent of chunks; each cell holds a stack of islands per 128-block region. Islands in
  different cells stay at least the minimum horizontal gap apart, islands in one stack at least the minimum vertical gap.
- `mod/ChunkProcessor` runs after features and before lighting. It rebuilds each column from the island mask: blocks are
  copied from the island's source height (Overworld islands above the ground borrow surface, underground or deep terrain),
  everything else becomes air. Biomes, block entities and structure starts move with the terrain.
- Structures move as a unit: every piece of one structure shifts by the lift of the island hosting its first piece, so
  pieces stay aligned. A structure with no host island is removed (its start too, so `/locate` and Eyes of Ender only
  point at structures that exist). Block entities, loot containers and generated entities (villagers, item frames) move
  with their blocks. Pieces only appear where the island mask keeps them.
- Protection places stronghold portal rooms, fortress throne rooms, Bastion remnants and End cities whole, and leaves the
  End arena (with the obsidian towers, exit portal and gateways) untouched.
- The Nether and the outer End islands use terrain lifting too: higher slots borrow bands of the original 0-127 Nether
  or End terrain.
- Fluid modes: `natural`, `contained`, and `controlled` (default), which caps fluid ticks per level and game tick.
- Spawn search picks a surface island over dry land (not an ocean or river biome) with soil, headroom, a free landing
  spot and nearby wood, widening from 512 to 2048 blocks on ocean-heavy seeds. New players over the void are moved there.

Settings and commands: see [CONFIGURATION.md](CONFIGURATION.md). Commands (permission level 2):
`/disconnectedworld help|status|inspect|stats|preset|reload|types|config|locate`.

- `types` shows the island types, weights and sizes in use.
- `config show`, `config set <setting> <value>` and `config reset` edit the config for new worlds only; existing worlds
  keep their frozen layout.
- `locate [surface|underground|deep|organic|massive|fragment|rugged|cluster] [radius]` finds the nearest island of a
  kind or a type.

Release: see [CURSEFORGE.md](CURSEFORGE.md) for the upload steps (done by the project owner).

## Build and test

    ./gw.ps1 :core:test -Pmc=1.20.1,1.21.1,1.21.11,26.3
    ./gw.ps1 :mc1.20.1:build :mc1.21.1:build :mc1.21.11:build :mc26.3:build -Pmc=1.20.1,1.21.1,1.21.11,26.3
    python tools/make_dist.py

The nine jars are built from the versions in `versions.json` (1.20.1, 1.20.4, 1.20.6, 1.21.1, 1.21.4, 1.21.8, 1.21.10,
1.21.11, 26.3). `tools/make_dist.py` copies them to `dist/`, writes `dist/SHA256SUMS` and prints which Minecraft
versions each jar covers. `tools/smoke.py` starts a server per version for a quick check.

Real-server checks (set `ACCEPT_MINECRAFT_EULA=true`, `DW_MEMORY=1500M`; they run on localhost):
`tools/verify_islands.py`, `verify_progression.py`, `verify_spawn.py`, `verify_commands.py`,
`verify_nether_persist.py`, `verify_structures.py`, `verify_critical.py`, `verify_distribution.py`, `verify_multiplayer.py`,
`verify_endgame.py`, `perf.py`, `perf_gen.py`. `verify_spawn.py <version> gen:100` tests 100 random seeds. The multiplayer and endgame scripts use scripted bots (Mineflayer on 1.20.1, 1.21.1 and 1.21.11,
MCProtocolLib on 26.3): this is automated client testing, not human gameplay. See [MANUAL_TEST.md](MANUAL_TEST.md) for the gameplay checklist.

## Measured (automated; scripted clients, not human play)

Rebuilt JARs are in `dist/` (git-ignored; SHA-256 in `dist/SHA256SUMS`).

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

## Known limitations

- Layout: width and length are uniform, but thickness leans slightly toward thin islands (thick ones are dropped more often
  when a 128-block region is full), and about 0.6 percent of regions hold one island instead of two.
- Spawn: on seeds whose nearby land is all ocean the spawn can be up to about 800 blocks from the origin.

- Structure start and bounding-box Y values keep their original height (they are shared objects and are not edited), so
  `/locate` Y is not meaningful and mob spawning that depends on a structure's bounding box can miss relocated pieces.
- A structure whose host island is smaller than the structure loses the pieces that fall outside the island mask,
  except critical ones, which are always placed.
- Tall terrain above an island's source band is clipped.
- Generation costs more CPU than vanilla (lighting complex geometry plus the extra neighbour requirement); see the timing
  numbers in the release notes below.
- The scripted clients cannot walk, fight or respawn. Portal activation, block placement, breaking, reconnection and
  restart are exercised with real packets; entering portals, the dragon kill and the credits are driven by server
  commands. A human playthrough is still listed in MANUAL_TEST.md.

## Micro islands and traversal (layout version 5)

After the large islands of a layout cell are placed, a second pass (`Archipelago`) rasters the columns each island really
keeps, places micro, small and medium islands around them at the configured gaps, and links neighbouring islands with
chains of stepping stones. It runs inside the same per-cell, per-region build, so results are cached with the cell and
agree between chunks. Chains never cross a layout cell or a vertical region (192 blocks), so islands on either side of
such a border are not linked. Heights are planned from each island's reference surface; the real ground of large
islands also has hills, so a hop can be a block or two off.

## Added families (layout version 4)

New worlds also get eighteen families that only appear in their own dimension (see `CONFIGURATION.md`). They use the same
pipeline; each adds its own outline and underside recipe to the shape engine (`Forms4`): rings with a through hole, a
meandering fault, bent tunnels, stacked offset tiers, overhang lobes and bridges, satellite fields, pillar fields,
rim-and-basin craters, chasm networks, tapered fangs, large linked chambers, offset shelves, broken rings, ridge arches,
dome geodes, spire grids, forked arms and island chains. Rooms and tunnels are carved after the rock is placed, never
closer than 8 blocks to the ground.

Not implemented for these families: slopes or ramps between shelves, bridges between chain islands that are not part of
the same island, leaning spires, glowstone in the End, waterfalls. Pools are small and per chunk, not single large lakes.

## How landscapes are built (layout version 3)

1. **Planning.** The layout is a pure function of the seed, so chunks agree without talking to each other. Space is cut
   into large cells, each with several vertical regions. A family is picked by weight and placed with irregular size,
   gaps and height, keeping a clear gap to every neighbour. Islands are not aligned to chunks.
2. **Outline and underside.** One shape engine per island: a domain-warped footprint, a family-specific cut (crescent
   opening, fracture ravines, arch tunnel, boxy plateau), and an underside of lobes, cliffs and terraces measured down
   from the local surface.
3. **Surface.** After vanilla finishes terrain and features, each island column is rebuilt from the real ground of its
   source columns, so biome, soil and vegetation stay natural. Relief generated by the mod is added to the vanilla
   height. Tall ground is compressed instead of sliced.
4. **Rock.** Cavern chambers and tunnels are carved from the finished column, at least 8 blocks below the ground.
5. **Trees.** Vanilla trees move with their ground. Trunks near the rim or on steep ground are removed with their
   leaves; nothing is cut at the island edge.
6. **Water and lava.** Oceans and rivers become land; shallow ponds stay only inside the island and only where banks hold
   them; moving fluid and anything next to open air is removed.
7. **Structures.** They move with the island's lift. Relief fades out around surface structures to keep their ground flat.

Added on the final surface: trees on former ocean floors, lush cave and underside vines, Nether island themes with
fungi, basalt spires and lava pools, End chorus plants.

Not implemented: trees generated after the geometry everywhere (most trees are vanilla trees that move with their
ground), waterfalls, a from-scratch density surface, dripstone, glowstone clusters, villages sized to every island.
