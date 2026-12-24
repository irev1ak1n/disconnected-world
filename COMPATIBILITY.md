# Compatibility

One source tree builds one JAR per Minecraft version. Shared code lives in `core/` (island layout, no Minecraft
dependency) and `mod/` (generation, commands, protection). Differences between Minecraft releases sit in small
per-version layers under `compat/`, chosen per version in [versions.json](versions.json).

| Minecraft | Java | Fabric API (tested) | Mappings | Client used for bot tests |
| --- | --- | --- | --- | --- |
| 1.20.1 | 17 | 0.92.13+1.20.1 | Mojang official | Mineflayer |
| 1.21.1 | 21 | 0.116.19+1.21.1 | Mojang official | Mineflayer |
| 1.21.11 | 21 | 0.141.7+1.21.11 | Mojang official | Mineflayer |
| 26.3 | 25 | 0.169.0+26.3 | none (unobfuscated) | MCProtocolLib |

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
