# Manual gameplay checklist

Run with a real client on each of 1.20.1, 1.21.1, 1.21.11 and 26.3 (new world per version, default settings).
The automated scripts use scripted bots and cannot cover these.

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

## Island overhaul checklist (new default layout "varied")

Jars are in `D:\disconnected-world\dist`. Use a fresh world and Fabric API.

1. Create a world, `/disconnectedworld types` lists organic, massive, fragment, rugged and cluster.
2. `/disconnectedworld locate <type>` for each type, fly there, check the look: organic irregular, massive large with mountains and caves, fragment thin and long, rugged arches and cavities, cluster with satellites.
3. Spawn is safe, no falling at join. Check the Nether and the End look different and have no grass or trees.
4. Find a stronghold, then the End portal frames. Visit a fortress and a bastion.
5. `/disconnectedworld config set types.organic.weight 50` then `config reset`. Existing chunks must not change.
6. Quit and reload the world, islands stay the same. Two players on a server both join.
7. Note any water or lava flooding, lag when exploring fast, or islands touching.
