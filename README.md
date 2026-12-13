# Disconnected World

Fabric mod (server side, vanilla clients can join) that turns the generated world into floating islands
stacked in three dimensions. Status: Phase 1 proof of concept.

## How it works

- `core/IslandField` lays out islands deterministically from world seed, dimension and algorithm version.
  Horizontal cells are independent of chunks; each cell holds a stack of islands per 128-block vertical region.
  Islands keep at least the minimum horizontal gap to other cells and the minimum vertical gap inside a stack.
- `mod/ChunkProcessor` runs after features and before lighting (same hook as Random Chunk World) and clears
  every block outside the island mask. Terrain, biomes, caves, ores and structures are vanilla, just cut.

## Known limitations (so far)

- Carving cannot create islands above the vanilla terrain, so most high slots are empty. Lifting source terrain
  into those slots is the next design step.
- Only the Classic 3D defaults are wired in; no config, presets, commands, Nether/End handling, structure or
  spawn protection yet.
- Fluids at island edges flow into the gaps once loaded; budgets are not implemented.

## Build and test

    ./gw.ps1 :core:test -Pmc=1.21.11
    ./gw.ps1 :mc1.21.11:build -Pmc=1.21.11
    python tools/verify_islands.py 1.21.11 8675309 6   (needs ACCEPT_MINECRAFT_EULA=true, DW_MEMORY)
