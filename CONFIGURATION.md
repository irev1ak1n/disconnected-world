# Configuration

`config/disconnectedworld.json` is created on first start. An invalid file stops the server with the reason; it is never rewritten.

| Key | Default | Reloadable | Meaning |
| --- | --- | --- | --- |
| `preset` | `varied` | no | `varied` (five island types), `classic_3d`, `compact`, `extreme`, `massive`, `rectangular`, `disconnected_chunks`, `custom` |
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

## Island types (the `varied` layout)

`varied` is the default. Every island is one of five types, picked by weight:

| Type | Default weight | Size (width/length) | Depth below the surface | Look |
| --- | --- | --- | --- | --- |
| `organic` | 35 | 48-112 | 14-34 | Irregular natural islands with hills and forests |
| `massive` | 20 | 120-256 | 36-64 | Large landscapes with mountains and caves |
| `fragment` | 10 | 24-64 | 10-22 | Smaller broken-off pieces |
| `rugged` | 20 | 64-144 | 30-56 | Cliffs, arches, overhangs and caves |
| `cluster` | 15 | 110-200 (whole group) | 14-30 | A central island with smaller islands around it |

Thickness is the depth of rock below the local surface. Room above it for hills and tree crowns is reserved
automatically (24 blocks for organic, 44 massive, 18 fragment, 40 rugged, 26 cluster). The weights are how often a type
is *selected*, not how much volume it fills. Weights do not need to add up to 100.

Some dimensions adjust the weights: in the Nether `massive` counts x1.4 and `rugged` x1.3; in the End `massive` counts
x1.3, `cluster` x1.2 and `fragment` x0.6. The `clusterFrequency` setting multiplies the weight of `cluster` everywhere.
Worlds created before this change keep their stored version 1 layout and its old numbers.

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
