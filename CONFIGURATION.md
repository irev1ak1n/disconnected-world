# Configuration

`config/disconnectedworld.json` is created on first start. An invalid file stops the server with the reason; it is never rewritten.

| Key | Default | Reloadable | Meaning |
| --- | --- | --- | --- |
| `preset` | `classic_3d` | no | `classic_3d`, `compact`, `extreme`, `massive`, `rectangular`, `disconnected_chunks`, `custom` |
| `customSeed` | `0` | no | Non-zero replaces the world seed for the island layout only |
| `island.*` | classic values | no | Used with `preset: custom`: min/max for width, length, thickness, `HGap`, `VGap`, `Count`, `Offset`, plus `regionHeight`, `density`, `shape` (`natural` or `rectangular`) |
| `progressionProtection` | `true` | yes | Keeps stronghold portal rooms, fortress blaze-spawner rooms, Bastion remnants, End cities and the End arena whole |
| `endArenaRadius` | `112` | yes | Blocks around 0,0 in the End that are never cut |
| `spawnSafety` | `true` | yes (takes effect for new worlds/players) | Picks the world spawn on a surface island |
| `fluidMode` | `controlled` | yes | `natural` (vanilla flow), `contained` (removes fluid blocks that touch void), `controlled` (caps fluid ticks, overflow is deferred one tick) |
| `fluidBudget` | `300` | yes | Fluid ticks per level per game tick in `controlled` mode (16-100000) |

Layout settings (everything marked "no") are written to `disconnectedworld-layout.txt` in the world folder the first time the world starts. Later edits are ignored for that world with a warning, so existing terrain never shifts. Use a new world for a new layout.

Setting a minimum equal to its maximum gives a fixed value.
