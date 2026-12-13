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
- Protection keeps stronghold portal rooms, Nether fortress throne rooms and the End arena whole.
- Spawn search picks a surface island with soil, headroom and nearby wood. New players over the void are moved there.

Settings and commands: see [CONFIGURATION.md](CONFIGURATION.md). Commands (permission level 2):
`/disconnectedworld help|status|inspect|stats|preset|reload|locate`.

## Build and test

    ./gw.ps1 :core:test -Pmc=1.21.11,26.3
    ./gw.ps1 :mc1.21.11:build :mc26.3:build -Pmc=1.21.11,26.3

Real-server checks (set `ACCEPT_MINECRAFT_EULA=true`, `DW_MEMORY=1500M`; they run on localhost):
`tools/verify_islands.py`, `verify_progression.py`, `verify_spawn.py`, `verify_commands.py`,
`verify_nether_persist.py`, `perf.py`. See [MANUAL_TEST.md](MANUAL_TEST.md) for the gameplay checklist.

## Measured so far (automated, dedicated server, no real client)

- 1.21.11, seeds 8675309 and 424242: every solid block lies inside the computed island boxes (fluids and falling
  blocks excepted); 257 of 301 loaded islands hold terrain; up to 10 populated islands stack in one cell; minimum
  vertical gap 6; widths 8-32 and thicknesses 8-40 all appear.
- 26.3, seed 8675309: same checks pass.
- Stronghold: all 12 portal frames present and `/locate` works (both versions).
- Spawn: safe spawn on a surface island for 6 seeds on 1.21.11.
- Nether islands match the layout; bridge blocks and chest contents survive a restart (1.21.11).
- Timing, 256 forceloaded chunks on an ocean-heavy seed: vanilla 30 s, mod 54 s; mod pass averages 3.8 ms per chunk;
  average tick 1.8 ms vanilla, 5.2 ms natural fluids, 2.7 ms contained fluids (single run each).

## Known limitations

- Lifting and the stack-height distribution apply to the Overworld only; the Nether and End carve in place.
- Structures whose pieces sit on islands with different lifts keep their blocks but may be split or misaligned in height.
  Structure start coordinates keep their original Y, so `/locate` Y is not meaningful.
- Tall terrain above an island's source band is clipped.
- Bastion treasure rooms, End gateways and End cities have no dedicated protection yet.
- Fluids at island edges flow into the gaps; there is no per-tick budget (the `controlled` mode is not implemented).
- Not tested yet: a real game client, multiplayer with several players, Eyes of Ender chain to the End portal,
  the dragon fight, long-distance exploration, benchmarks beyond the single run above.
- Server-side Nether and End checks on 26.3 are limited to what is listed above.
