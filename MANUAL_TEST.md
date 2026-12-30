# Manual gameplay checklist

Run with a real client on every jar you intend to release (1.20.1, 1.20.2, 1.20.4, 1.20.6, 1.21.1, 1.21.4, 1.21.8, 1.21.10,
1.21.11, 26.3; new world per version, default settings). Only 26.3 has been played so far. Start with 1.20.2, which has
never been run. `/disconnectedworld status` must say `landscape v5`.

**Start**
1. You spawn on a grass island with trees nearby, standing on solid ground and not in a plant; try a few seeds, including
   an ocean-heavy one (for example -77), and a second player joining.
2. Islands differ in size; several sit above and below each other; there are visible gaps in every direction.

**Survival**
3. Punch a tree, craft, bridge between islands, build upward; reload the world and check the blocks persist.
4. Mine a deep island: stone, deepslate, ores, lava pockets.
5. Villages, mineshafts, temples: chests keep loot, villagers stand on ground, structures are not cut in half.
6. Fluid mode `controlled`: open a large lava or water body and watch `/tick query`.

**Progression**
7. Build a Nether portal, bridge in the Nether, find a fortress and its blaze spawner, then a bastion with chests.
8. `/locate structure minecraft:stronghold`, throw Eyes of Ender, reach the portal room: 12 frames, spawner.
9. Enter the End: central island, towers, dragon fight, exit portal; outer End islands and an End city.

**Multiplayer and commands**
10. Two players explore apart, bridge, reconnect, restart the server; a vanilla client can join.
11. `/disconnectedworld help`, `status`, `inspect`, `stats`, `locate`, `preset`, `reload`.

Note anything that differs between versions.

## Layout version 5 checklist (28 families, micro islands, stepping stones)

Use a fresh world and the matching Fabric API.

1. `/disconnectedworld status` starts with `generator: landscape v5`. `/disconnectedworld types` lists the 28 families and micro.
2. Overworld: `/disconnectedworld locate <family>` for sky_caldera, twin_rift, stone_arch, terraced_highlands,
   hanging_gardens and shattered_continent; the shape should match its name. Water pools sit in terraces, no floating water.
3. Nether: the six Nether families, lava only inside basins, fungi and vines on crimson and warped, no floating lava.
4. End: the six End families, the central island and dragon fight untouched, chorus plants whole.
5. Survival from spawn: spawn island is large with trees, small islands and stepping stones lead away from it, you can reach
   a large island with short bridges or jumps, no Elytra needed. Note any gap that cannot be crossed in the first area.
6. Micro islands: no cut trees, no floating canopies, solid ground to stand on, some ores underneath.
7. Look at and under islands: report flat bare stone or deepslate slabs (a known limitation), floating leaves or vines, half trees at the edges.
8. `config set microFrequency 0` then `config reset`: only affects new worlds; reload keeps the existing world unchanged.
9. Quit and reload: islands stay the same. Two players on a server both join and see the same islands.
10. Nether portal, fortress, bastion, stronghold and End portal are reachable as in the progression list above.
11. Note chunk generation speed when flying fast across new cells; the first load of a cell is heavier.
