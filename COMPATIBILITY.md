# Compatibility

One source tree builds one JAR per Minecraft version. Shared code lives in `core/` (island layout, no Minecraft
dependency) and `mod/` (generation, commands, protection). Differences between Minecraft releases sit in small
per-version layers under `compat/`, chosen per version in [versions.json](versions.json).

## Supported versions

20 Minecraft versions are supported with 9 jars. One jar covers several versions when the game code it uses did not
change between them. Each jar's `fabric.mod.json` declares a `minecraft` range, taken from the `range` field in
[versions.json](versions.json), so Fabric Loader only loads a jar on the versions it was built for. The jar for each
target is listed in [targets.json](targets.json).

The Status column is filled in from the smoke test results; edit the last column of the table to update it.
Values: `TBD` (not tested yet), `smoke` (server starts, world generates, join works), `full` (deeper checks passed),
`fail` (known problem, see notes).

| Minecraft | Java | Fabric API (tested) | Jar built for | Status |
| --- | --- | --- | --- | --- |
| 1.20 | 17 | 0.83.0+1.20 | `1.20.1` | smoke (old layout) |
| 1.20.1 | 17 | 0.92.13+1.20.1 | `1.20.1` | smoke (old layout) |
| 1.20.2 | 17 | 0.91.6+1.20.2 | none | not supported: the 1.20.4 jar crashed on it, no other jar tried |
| 1.20.3 | 17 | 0.91.1+1.20.3 | `1.20.4` | compiled only |
| 1.20.4 | 17 | 0.97.3+1.20.4 | `1.20.4` | compiled only |
| 1.20.5 | 21 | 0.97.8+1.20.5 | `1.20.6` | compiled only |
| 1.20.6 | 21 | 0.100.8+1.20.6 | `1.20.6` | compiled only |
| 1.21 | 21 | 0.102.0+1.21 | `1.21.1` | smoke (old layout) |
| 1.21.1 | 21 | 0.116.19+1.21.1 | `1.21.1` | smoke (old layout) |
| 1.21.2 | 21 | 0.106.1+1.21.2 | `1.21.4` | smoke (old layout) |
| 1.21.3 | 21 | 0.114.1+1.21.3 | `1.21.4` | smoke (old layout) |
| 1.21.4 | 21 | 0.119.4+1.21.4 | `1.21.4` | compiled only |
| 1.21.5 | 21 | 0.128.2+1.21.5 | `1.21.8` | compiled only |
| 1.21.6 | 21 | 0.128.2+1.21.6 | `1.21.8` | compiled only |
| 1.21.7 | 21 | 0.129.0+1.21.7 | `1.21.8` | smoke (old layout) |
| 1.21.8 | 21 | 0.136.1+1.21.8 | `1.21.8` | smoke (old layout) |
| 1.21.9 | 21 | 0.134.1+1.21.9 | `1.21.10` | smoke (old layout) |
| 1.21.10 | 21 | 0.138.4+1.21.10 | `1.21.10` | smoke (old layout) |
| 1.21.11 | 21 | 0.141.7+1.21.11 | `1.21.11` | smoke (old layout) |
| 26.3 | 25 | 0.169.0+26.3 | `26.3` | smoke (old layout) |

Jar file names are `disconnected-world-mc<jar>-0.1.0.jar`, for example `disconnected-world-mc1.21.4-0.1.0.jar`.

### Jars and the versions they cover

| Jar | Java | `minecraft` range in fabric.mod.json |
| --- | --- | --- |
| `1.20.1` | 17 | `>=1.20 <=1.20.1` |
| `1.20.4` | 17 | `>=1.20.3 <=1.20.4` |
| `1.20.6` | 21 | `>=1.20.5 <=1.20.6` |
| `1.21.1` | 21 | `>=1.21 <=1.21.1` |
| `1.21.4` | 21 | `>=1.21.2 <=1.21.4` |
| `1.21.8` | 21 | `>=1.21.5 <=1.21.8` |
| `1.21.10` | 21 | `>=1.21.9 <=1.21.10` |
| `1.21.11` | 21 | `1.21.11` |
| `26.3` | 25 | `26.3` |

Run `python tools/make_dist.py` to copy the jars to `dist/`, write `dist/SHA256SUMS` and print this coverage table.

Mappings are Mojang official on every version except 26.3, which is unobfuscated. Bot tests use Mineflayer, and
MCProtocolLib on 26.3.

Fabric Loader 0.17 or newer is required (tests ran on 0.20.1). The mod is server side: install it on the server, or in
the integrated server of a single-player game. Clients do not need it.

## What differs per version

| Layer | What it hides |
| --- | --- |
| `names-legacy`, `names-modern`, `names-identifier` | `ResourceLocation` construction (1.20.1 constructor, 1.21.1 factory) versus `Identifier` (1.21.11 and later), the permission check for commands |
| `chunk-classic`, `chunk-modern` | `getMinBuildHeight` versus `getMinY`, `setUnsaved` versus `markUnsaved`, registry lookup names |
| `nbt-classic`, `nbt-optional` | Plain getters (1.20.1, 1.21.1) versus the `Optional` NBT getters (1.21.11 and later) |
| `be-plain`, `be-registry` | Block entity saving with or without the registry access argument |
| `spawn-legacy`, `spawn-default` | World spawn and player teleport calls |
| `pipeline-classic` | 1.20.1 chunk status table: a mixin adds the feature ring and runs the pass at the light step |
| `pipeline-pyramid` | 1.21.1 and later chunk pyramid: one injection before lighting |
| `tags-get`, `tags-entity` | Entity tag accessors |
| `fluid-budget` | The per-tick fluid cap (`tickFluid` injection) |

The island layout is a pure function of seed, dimension and algorithm version, so the same seed gives the same island
boxes on every supported version. The terrain copied into those boxes comes from each version's own world generator, so
biomes, ores and structures differ between versions as they do in vanilla.

## Version notes

- 1.20.1 has no trial chambers, no `Optional` NBT API and uses the `Count` item tag; the tests handle the difference.
- Generated entities and structure block entities are moved the same way on every version.
- Worlds are not portable between versions: create a new world per version.

## Known limitations by version

- The Mineflayer client used for 1.21.1 bot tests fails to parse one packet when a fresh client joins after a server
  restart, with or without this mod, so that one check is skipped there. It is a test client issue, not a server one.
- 1.20.1 uses more heap while lighting a large forceloaded area; the structure test needed 2.5 GB there where the other
  versions run in 1.5 GB.
- Bot tests are automated clients, not human play. Use [MANUAL_TEST.md](MANUAL_TEST.md) on every version before release.

## Status summary (2026-12-28)

- **smoke** = headless dedicated server started with the jar, five island types generated from saved chunks, bot joined. Done with seed 8675309.
- **compiled only** = the jar builds and its metadata covers the version, but the server was not started: 1.20.3, 1.20.4, 1.20.5, 1.20.6, 1.21.4, 1.21.5, 1.21.6.
- **not supported** = 1.20.2. Fabric will refuse to load the mod there.
- Deeper checks (structures, progression, multiplayer) were done on the earlier layout for 1.21.11 and 26.3 only. They were not repeated for the new island layouts.
- Manual graphical play has not been done by us.

## Status after the terrain-aware redesign

All nine jars were rebuilt with the new generation and **compile only**. Nothing was started or tested at runtime after
the redesign. The "smoke" results above were measured on the previous layout and do not cover the new generation.

## Status after micro islands and stepping stones (layout version 5)

- Minecraft 26.3: jar compiled with `assemble`. Nothing was run, so layout version 5 has no runtime result, including
  its generation time and island counts.
- The other eight jars in `dist/` are older builds and are not rebuilt.

## Status after the added families (layout version 4)

- Minecraft 26.3: jar compiled with `assemble`. No test, server or client was run, so nothing of layout version 4 has
  a runtime result.
- The eight other jars in `dist/` are still older builds (version 2). They are not rebuilt until the 26.3 result is
  approved.

## Status after the landscape redesign (layout version 3)

- Minecraft 26.3: jar compiled. Nothing was run, so the new generation has no runtime test result at all.
- All other jars in `dist/` were built before layout version 3 and are version 2 builds. They are not rebuilt until the
  26.3 result is approved.
