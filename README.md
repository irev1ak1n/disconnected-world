# Disconnected World

Fabric mod (server side; unmodified clients can join) that turns the generated Minecraft world into floating
islands stacked in three dimensions. Supports Minecraft 1.21.11 and 26.3, single-player and dedicated servers.

## Install

1. Install Fabric Loader 0.17+ and the matching Fabric API (0.141.7+1.21.11 or 0.169.0+26.3).
2. Put `disconnected-world-mc<version>-0.1.0.jar` in `mods/`. Jars are built into `dist/` (see `dist/SHA256SUMS`).
3. Create a **new** world. The island layout is frozen per world when it is first created.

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
- Spawn search picks a surface island with soil, headroom and nearby wood. New players over the void are moved there.

Settings and commands: see [CONFIGURATION.md](CONFIGURATION.md). Commands (permission level 2):
`/disconnectedworld help|status|inspect|stats|preset|reload|locate`.

## Build and test

    ./gw.ps1 :core:test -Pmc=1.21.11,26.3
    ./gw.ps1 :mc1.21.11:build :mc26.3:build -Pmc=1.21.11,26.3

Real-server checks (set `ACCEPT_MINECRAFT_EULA=true`, `DW_MEMORY=1500M`; they run on localhost):
`tools/verify_islands.py`, `verify_progression.py`, `verify_spawn.py`, `verify_commands.py`,
`verify_nether_persist.py`, `verify_structures.py`, `verify_multiplayer.py`, `verify_endgame.py`,
`perf.py`, `perf_gen.py`. The multiplayer and endgame scripts use scripted bots (Mineflayer on 1.21.11, MCProtocolLib on
26.3): this is automated client testing, not human gameplay. See [MANUAL_TEST.md](MANUAL_TEST.md) for the gameplay checklist.

## Measured (automated; scripted clients, not human play)

Rebuilt JARs are in `dist/` (git-ignored; SHA-256 in `dist/SHA256SUMS`).

| Check | 1.21.11 | 26.3 |
| --- | --- | --- |
| Island layout vs computed boxes (`verify_islands`, seeds 8675309, 424242, -77) | pass | pass (8675309, 424242) |
| Structures: block entities on matching blocks, loot tables kept, 0 errors (`verify_structures`, seed 8675309) | pass, 40 BEs, 17 loot | pass, 46 BEs, 17 loot |
| 3 bots: join on the spawn island, explore, bridge, break, reconnect, restart (`verify_multiplayer`) | 18/18 | 18/18 |
| Stronghold, 12 Eyes, End, dragon, exit portal, gateway to outer islands (`verify_endgame`) | 14/14 | 14/14 |
| Nether islands match layout, bridge and chest survive restart | pass | pass |
| Spawn safety | 6 seeds | 3 seeds |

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
