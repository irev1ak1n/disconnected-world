# Changelog

## 0.1.0 (release candidate, not published)

### Terrain-aware islands (layout version 2)
- Islands follow the real surface: complete trees, hills and biomes on top, underside measured from the surface.
- New default sizes and shares: organic 35% (48-112), massive 20% (120-256), fragment 10% (24-64), rugged 20%
  (64-144), cluster 15% (central island plus satellites).
- No more floating oceans or lava seas: oceans and rivers become land, ponds stay only where banks hold them, moving
  fluids and fluids next to open air are removed.
- Trees near the outline are removed instead of cut. Tall mountains are compressed, not sliced.
- End islands without vanilla ground get end stone terrain; the Nether builds on the cavern floor.
- Not runtime-tested yet. Waterfalls, hanging vegetation and special Nether biome islands are not implemented.
- Worlds with a stored version 1 layout keep generating the old way.

### Island overhaul
- New default layout `varied` with five island types: organic, massive, fragment, rugged and cluster. Weights are
  35, 10, 20, 20 and 15 percent of selections (selections, not volume). In the Nether rugged counts x1.5; in the End
  massive counts x0.5 and cluster x1.5.
- Natural shapes: rounded and uneven outlines, curved undersides, cliffs, arches and caves on rugged islands, joined
  lobes on clusters.
- Custom layouts: per type `enabled`, `weight` and size ranges, plus `density` (0-4), `clusterFrequency` and the gap
  settings. See CONFIGURATION.md.
- New commands: `/disconnectedworld types`, `config show`, `config set <setting> <value>`, `config reset`. `locate`
  accepts an island type name. Config edits only apply to new worlds.
- The layout stays frozen per world in `disconnectedworld-layout.txt`. Old presets (`classic_3d` and the others) behave
  exactly as before, including that they never place an island whose bottom is below y=0. `varied` has no such limit.

### Spawn
- The world spawn now prefers a surface island over dry land: the biome at the island centre must not be an ocean or
  river. If none exists within 512 blocks the search widens to 2048 blocks before it falls back to any safe island.
- The landing spot must have air or a replaceable block at feet and head level, so players no longer start inside
  flowers, berry bushes or cobwebs.
- Checked on 100 random seeds per version (400 runs). Every run landed on a surface island with headroom; the median
  distance from the origin is about 30-45 blocks and the farthest was 761 blocks (ocean-heavy seeds).

### Versions
- Added Minecraft 1.20.1 and 1.21.1 next to 1.21.11 and 26.3, with feature parity (see COMPATIBILITY.md).
- 19 Minecraft versions (1.20.2 not supported) from 1.20 to 26.3 are targeted with 9 jars. Each jar declares the versions it runs on.

### Tests and tools
- `IslandDistributionTest`: width and length are uniform over their range (chi-square), thickness covers its range with
  a mild bias to thin islands, regions hold 2-5 islands except when they do not fit.
- `tools/verify_distribution.py`: island blocks equal the vanilla blocks at their source position (96.7-98.9 percent;
  the rest is fluid, leaves and cave-water differences) and ore counts match vanilla at the same positions.
- `tools/verify_critical.py`: stronghold portal room (12 frames, spawner), fortress (blaze spawners), bastion and End city
  chests exist where `/locate` says, on every version.
- `tools/verify_spawn.py` takes `gen:N` for N reproducible random seeds and requires a surface island.
- Mineflayer 1.21.1 reconnection after a restart works with mineflayer 4.39.1 and minecraft-data 3.120.0; the earlier
  skip in `verify_multiplayer.py` is gone.
