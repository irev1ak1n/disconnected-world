# Configuration

`config/disconnectedworld.json` is created on first start. An invalid file stops the server with the reason; it is never rewritten.

| Key | Default | Reloadable | Meaning |
| --- | --- | --- | --- |
| `preset` | `varied` | no | `varied` (28 island families plus micro islands), `classic_3d`, `compact`, `extreme`, `massive`, `rectangular`, `disconnected_chunks`, `custom` |
| `customSeed` | `0` | no | Non-zero replaces the world seed for the island layout only |
| `island.*` | varied values | no | Used with `preset: custom`: see the island settings below |
| `progressionProtection` | `true` | yes | Keeps stronghold portal rooms, fortress blaze-spawner rooms, Bastion remnants, End cities and the End arena whole |
| `endArenaRadius` | `112` | yes | Blocks around 0,0 in the End that are never cut |
| `spawnSafety` | `true` | yes (takes effect for new worlds/players) | Picks the world spawn on a surface island |
| `fluidMode` | `controlled` | yes | `natural` (vanilla flow), `contained` (removes fluid blocks that touch void), `controlled` (caps fluid ticks, overflow is deferred one tick) |
| `fluidBudget` | `300` | yes | Fluid ticks per level per game tick in `controlled` mode (16-100000) |

Layout settings (everything marked "no") are written to `disconnectedworld-layout.txt` in the world folder the first time the world starts. Later edits are ignored for that world with a warning, so existing terrain never shifts. Use a new world for a new layout.

Setting a minimum equal to its maximum gives a fixed value.

## New worlds only

The island layout is frozen per world. The first time a world starts, the layout is written to
`disconnectedworld-layout.txt` in the world folder, and that file is used from then on. Editing the config (by hand or
with `/disconnectedworld config set`) only changes **new** worlds. Chunks that already exist never change, and an edit
to the config of an existing world is ignored with a warning in the log.

Old layouts (`classic_3d`, `compact`, `extreme`, `massive`, `rectangular`, `disconnected_chunks`) behave exactly as
before. This includes one long-standing quirk: they never generate an island whose bottom is below y=0. It is kept so
old worlds do not change. The `varied` layout does not have this quirk.

## Island families (the `varied` layout, layout version 3)

`varied` is the default for new worlds. Every island is one of ten families, picked by weight. Sizes are width and
length; depth is the rock below the local surface.

| Family | Weight | Size | Depth | Headroom | Look |
| --- | --- | --- | --- | --- | --- |
| `organic` | 20 | 48-128 | 18-38 | 40 | Asymmetric landmass with hills, forests and an irregular rim |
| `massive` | 15 | 128-320 | 40-72 | 64 | Whole landscapes: several mountains, valleys, plains, caves, many hanging rock masses |
| `fractured` | 15 | 160-400 | 30-56 | 54 | Broad plateaus split by void ravines into related plates |
| `rugged` | 12 | 80-180 | 34-64 | 68 | Tall ridged peaks, deep valleys, cliffs, spires |
| `cavern` | 9 | 80-200 | 40-70 | 44 | Thick rock with carved chambers and tunnels, some open to the void |
| `arch` | 7 | 80-180 | 28-48 | 42 | Landmass with a rounded natural arch through its underside |
| `crescent` | 5 | 100-220 | 22-40 | 44 | Curved or horseshoe landmass with a wide opening |
| `cluster` | 7 | 140-260 (whole group) | 16-34 | 40 | One substantial island with 4-7 satellites at other heights |
| `plateau` | 7 | 100-240 | 16-30 | 36 | Broad, terraced, gently rolling land |
| `fragment` | 3 | 24-64 | 12-24 | 26 | Small broken-off pieces |

Headroom is reserved above the reference surface for mountains and tree crowns and is not configurable. The weights are
how often a family is *selected*, not how much space it fills; because the large families are much bigger, they cover
most of the visible area. Weights do not need to add up to 100.

Some dimensions adjust the weights: in the Nether `massive` x1.4, `rugged` x1.3, `cavern` x1.3, `arch` x1.2; in the
End `massive` x1.3, `cluster` x1.2, `arch` and `crescent` x1.3, `fragment` x0.6, `plateau` x0.6. `clusterFrequency`
multiplies the weight of `cluster` everywhere.

Layout version 3 uses `regionHeight` 192. Worlds created earlier keep their stored layout (version 1 or 2, five
families, old sizes) and generate exactly as before; the five new families are off in them.

## Added families (layout version 4)

New worlds use layout version 4: the ten families above (with wider default size ranges) plus eighteen that only
appear in their own dimension. Worlds created with version 3 or earlier keep their stored layout; the eighteen are
off in them.

| Family | Dimension | Weight | Size (width) | Depth | Geometry |
| --- | --- | --- | --- | --- | --- |
| `sky_caldera` | Overworld | 14 | 160-560 | 40-70 | Warped ring of mountains around a hole that goes through the island, optional gaps, caves under the outer rim |
| `twin_rift` | Overworld | 14 | 200-560 | 30-60 | One massif split by a meandering canyon, plates at different heights, islets in the canyon |
| `stone_arch` | Overworld | 14 | 120-320 | 44-72 | Mountain with one to three bent tunnels through it and a ridge above each |
| `terraced_highlands` | Overworld | 16 | 120-380 | 36-64 | Two to five offset tiers, cliffs with caves between them, water pools on flat tiers |
| `hanging_gardens` | Overworld | 16 | 90-300 | 36-70 | Forested body with deep overhangs, outlying platforms, rock bridges, cave mouths, extra hanging vines |
| `shattered_continent` | Overworld | 10 | 300-740 | 44-72 | Large mountainous landmass with a rift, ringed by 5-15 satellites at other heights |
| `basalt_organ` | Nether | 16 | 100-300 | 40-70 | Slab with a field of flat-topped pillars rising and hanging, small caves in the slab |
| `magma_caldera` | Nether | 12 | 110-320 | 40-66 | Volcano with a rim, a lowered basin holding lava pools, caverns underneath |
| `crimson_labyrinth` | Nether | 16 | 140-360 | 34-60 | Branching landmass cut by four to six chasms with natural rock bridges |
| `inverted_fangs` | Nether | 14 | 100-300 | 50-80 | Thin volcanic slab with 9-16 tapered downward fangs of different size and direction |
| `ash_cavern` | Nether | 12 | 110-300 | 50-80 | Thick shell with large linked chambers, floor ledges, support columns, openings in several sides |
| `warped_shelves` | Nether | 14 | 120-340 | 30-56 | Three to five overlapping shelves at different heights, caves under the upper ones |
| `broken_halo` | End | 12 | 160-520 | 26-50 | Ring broken into three to five tapering crescents, each at its own height, with loose fragments |
| `cathedral_arches` | End | 12 | 100-300 | 50-80 | Branching ridges pierced by tall vertical or diagonal arches, with pillars between them |
| `hollow_geode` | End | 12 | 100-280 | 56-84 | Thick dome around a large irregular chamber with ledges, columns and several entrances |
| `needle_forest` | End | 18 | 120-360 | 56-90 | Field of tall tapering spires, some broad with flat tops, some tied by ridges |
| `forked_mesa` | End | 14 | 140-380 | 36-64 | Central mass with three to five curved arms that fork, caves along the arms |
| `celestial_chain` | End | 14 | 260-700 | 24-46 | Four to ten islands along a curved path at different heights, some joined by narrow bridges |

Size classes: in layout version 4 each island first picks a class and then a size inside it, relative to its family's
range: small 20%, medium 35%, large 30%, massive 12%, legendary 3%. The legendary class sits at the top 7% of a
family's range, so the very largest islands only exist for families whose maximum is large.

Density: roughly 50% more of the space is covered than in version 3. Each cell and vertical region also rolls its own
density (45% to 155% of the average), so some regions are crowded and others open, and half of them favour one family
(weight x3.5), which makes regions dominated by one kind of landform.

All eighteen can be switched off or retuned with `types.<family>.<key>` like any other family.

## Micro islands, stepping stones and archipelago regions (layout version 5)

New worlds use layout version 5. The 28 families above still decide the large islands; version 5 adds a second pass
that fills the space around them. Worlds with a stored version 4 or older layout do not get it.

| Island category | Width | Edge-to-edge gap to its neighbour (at `traversalSpacing` 1.0) | How it is made |
| --- | --- | --- | --- |
| Micro | 6-15 | 2-6 | `micro` family, lumpy outline over a tapered underside, flat top |
| Small | 16-40 | 5-12 | `micro` family |
| Medium | 40-100 | 10-25 | `organic` family |
| Large, massive | 100+ | 8-24 (the old gap settings) | the 28 families |

- **Satellites.** Every island at least 28 blocks wide gets micro, small and sometimes medium islands around it,
  roughly one per 36 blocks of its size (at most about eight, more in busy regions), at nearly the same surface height
  (usually within 3 blocks, sometimes 5-14 higher or lower). About four in ten of them get one or two neighbours of their
  own, which makes short trails. Gaps are measured from the terrain a shape really keeps, not from its bounding box.
- **Chains.** After the satellites, each large island is linked to its two or three nearest neighbours (more in chain
  regions). The closest pair of terrain edges is found, and stepping stones are laid between them along a gently bent
  path, never more than 3 blocks higher or lower than the previous stone. A height difference of 20 blocks needs about
  nine stones, so such a chain bends to get enough length. If the stones do not fit, the chain is tried on the other side
  and then dropped, so there are no half-built chains. A fifth of the stones get a second stone beside them.
- **Clearance.** A micro island is never placed under another island's overhang (36 blocks of clearance), never inside
  a neighbour's footprint, and keeps its gap to every large island.
- **Regions.** Each layout cell and vertical region rolls one pattern: archipelago (many small and medium islands),
  central mountain (one massive island ringed by fragments), chain region (longer links, bigger height differences),
  broken range (splintered families dominate), open sky (fewer, sparser) or normal. About 70% of regions have a
  pattern at `regionalClustering` 1.0.
- **Spawn.** Near the world origin in the Overworld satellites are 70% more numerous and every island gets one more
  link. The spawn island must be at least 56 blocks wide.
- **Surfaces.** Micro islands copy real terrain (soil, stone, ores underneath) but their ground is held within -1 to +2
  blocks of the planned height. Trees are never kept on ground less than 8 blocks from an island's edge, and leaves
  with no possible trunk are removed, so micro islands have grass, flowers, bushes and ores but no cut trees.
  The Nether picks wastes, basalt, crimson, warped or soul sand per micro island.

New settings (island block of the config, `/disconnectedworld set <name> <value>`):

| Setting | Default | Range | Meaning |
| --- | --- | --- | --- |
| `microFrequency` | 1.0 | 0-4 | Multiplies the number of satellites; 0 turns the pass off. Also off when `types.micro.enabled` is false |
| `traversalSpacing` | 1.0 | 0.5-3 | Multiplies the gaps of the table above and between chain stones |
| `regionalClustering` | 1.0 | 0-3 | How many regions get a pattern; 0 makes every region normal |
| `density` | 1.0 | up to 4 | As before: scales the large islands |
| `types.micro.*` | 6-40 wide, 6-20 thick | | Size limits of micro and small islands; the weight is not used |

## Custom layouts

Set `"preset": "custom"` and fill in the `island` block. Keys that are left out use the default of the layout (varied
when a `types` block is present, classic otherwise).

| Key | Default | Meaning |
| --- | --- | --- |
| `island.types.<type>.enabled` | `true` | `false` stops this type from generating |
| `island.types.<type>.weight` | see table | Chance of selection relative to the other types, 0-1000 |
| `island.types.<type>.minWidth`, `maxWidth` | see table | Size along x, at least 4 |
| `island.types.<type>.minLength`, `maxLength` | see table | Size along z, at least 4 |
| `island.types.<type>.minThickness`, `maxThickness` | see table | Height of the island, at least 4 |
| `island.density` | `1.0` | Island count multiplier, above 0 up to 4 (`varied`; old layouts allow up to 1) |
| `island.clusterFrequency` | `1.0` | Multiplier for the `cluster` weight, 0-10 |
| `island.minHGap`, `maxHGap` | `4`, `16` | Horizontal gap between islands in different cells |
| `island.minVGap`, `maxVGap` | `6`, `24` | Vertical gap between islands in one stack |
| `island.minWidth` ... `maxThickness` | `6`-`96`, `6`-`64` | Overall limits; each type's sizes must stay inside them |
| `island.regionHeight` | `128` | Height of one region; must fit the thickest enabled island plus the minimum vertical gap |

At least one type must be enabled with a weight above zero. A minimum cannot be above its maximum. An invalid file
stops the server with the reason.

### Example: no massive or cluster islands

    {
      "preset": "custom",
      "island": {
        "types": {
          "massive": {"enabled": false},
          "cluster": {"enabled": false}
        }
      }
    }

### Example: more rugged and organic islands

    {
      "preset": "custom",
      "island": {
        "types": {
          "organic": {"weight": 50},
          "rugged": {"weight": 40},
          "fragment": {"weight": 10}
        }
      }
    }

### Example: a denser world

    {
      "preset": "custom",
      "island": {
        "density": 2.0,
        "clusterFrequency": 0.5
      }
    }

## Changing settings with commands

These commands need permission level 2 and edit `config/disconnectedworld.json` for **new** worlds only.

| Command | Effect |
| --- | --- |
| `/disconnectedworld types` | Shows the island types, weights and sizes in use |
| `/disconnectedworld config show` | Prints the config file |
| `/disconnectedworld config set <setting> <value>` | Sets one value, for example `types.organic.weight 40` or `density 2`. The preset becomes `custom`. The result is checked first and rejected if it is invalid |
| `/disconnectedworld config reset` | Back to the default `varied` layout; other settings are kept |

Settings can be written as `types.<type>.<key>`, `island.<key>`, an island key, or one of the top-level keys
(`progressionProtection`, `endArenaRadius`, `spawnSafety`, `fluidMode`, `fluidBudget`, `customSeed`).
