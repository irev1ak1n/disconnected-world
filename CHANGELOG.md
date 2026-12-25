# Changelog

## 0.1.0 (release candidate, not published)

### Spawn
- The world spawn now prefers a surface island over dry land: the biome at the island centre must not be an ocean or
  river. If none exists within 512 blocks the search widens to 2048 blocks before it falls back to any safe island.
- The landing spot must have air or a replaceable block at feet and head level, so players no longer start inside
  flowers, berry bushes or cobwebs.
- Checked on 100 random seeds per version (400 runs). Every run landed on a surface island with headroom; the median
  distance from the origin is about 30-45 blocks and the farthest was 761 blocks (ocean-heavy seeds).

### Versions
- Added Minecraft 1.20.1 and 1.21.1 next to 1.21.11 and 26.3, with feature parity (see COMPATIBILITY.md).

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
