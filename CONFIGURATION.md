# Configuration

`config/disconnectedworld.json` is created on first start. An invalid file stops the server with the reason; it is never rewritten.

| Key | Default | Reloadable | Meaning |
| --- | --- | --- | --- |
| `preset` | `varied` | no | `varied` (ten island families), `classic_3d`, `compact`, `extreme`, `massive`, `rectangular`, `disconnected_chunks`, `custom` |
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
