# Compatibility

One source tree builds one jar per group of Minecraft versions. Shared code lives in `core/` (island layout, no Minecraft
dependency) and `mod/` (generation, commands, protection). Differences between Minecraft releases sit in small layers under
`compat/`, chosen per version in [versions.json](versions.json). Mappings are Mojang official on every version except 26.3,
which is unobfuscated.

## Status in one paragraph

**20 Minecraft versions, 10 jars, all 10 compiled** with the final generation (layout version 5). Each jar's metadata was
inspected by `tools/make_dist.py`. **No jar was started** by the build: no server, client, bot or test was run for this
release, so nothing is runtime-verified here. Only Minecraft 26.3 has been tried by hand (by the project owner). Earlier
automated smoke runs exist for older layouts (below) and do not cover this generation.

## Every Minecraft version

| Minecraft | Java | Fabric API (built against) | Jar | Status |
| --- | --- | --- | --- | --- |
| 1.20 | 17 | 0.83.0+1.20 | `1.20.1` | compiled, not run |
| 1.20.1 | 17 | 0.92.13+1.20.1 | `1.20.1` | compiled, not run |
| 1.20.2 | 17 | 0.91.6+1.20.2 | `1.20.2` | compiled, not run (own jar, see below) |
| 1.20.3 | 17 | 0.91.1+1.20.3 | `1.20.4` | compiled, not run |
| 1.20.4 | 17 | 0.97.3+1.20.4 | `1.20.4` | compiled, not run |
| 1.20.5 | 21 | 0.97.8+1.20.5 | `1.20.6` | compiled, not run |
| 1.20.6 | 21 | 0.100.8+1.20.6 | `1.20.6` | compiled, not run |
| 1.21 | 21 | 0.102.0+1.21 | `1.21.1` | compiled, not run |
| 1.21.1 | 21 | 0.116.19+1.21.1 | `1.21.1` | compiled, not run |
| 1.21.2 | 21 | 0.106.1+1.21.2 | `1.21.4` | compiled, not run |
| 1.21.3 | 21 | 0.114.1+1.21.3 | `1.21.4` | compiled, not run |
| 1.21.4 | 21 | 0.119.4+1.21.4 | `1.21.4` | compiled, not run |
| 1.21.5 | 21 | 0.128.2+1.21.5 | `1.21.8` | compiled, not run |
| 1.21.6 | 21 | 0.128.2+1.21.6 | `1.21.8` | compiled, not run |
| 1.21.7 | 21 | 0.129.0+1.21.7 | `1.21.8` | compiled, not run |
| 1.21.8 | 21 | 0.136.1+1.21.8 | `1.21.8` | compiled, not run |
| 1.21.9 | 21 | 0.134.1+1.21.9 | `1.21.10` | compiled, not run |
| 1.21.10 | 21 | 0.138.4+1.21.10 | `1.21.10` | compiled, not run |
| 1.21.11 | 21 | 0.141.7+1.21.11 | `1.21.11` | compiled, not run |
| 26.3 | 25 | 0.169.0+26.3 | `26.3` | compiled; tried by hand by the owner |

Only the Fabric API version in the middle column was compiled against; any Fabric API for the same Minecraft version should
work (`fabric-api: *`). Fabric Loader 0.17.0 or newer on all versions.

## Jars and the versions they cover

Jar names are `disconnected-world-mc<jar>-0.1.0.jar`.

| Jar | Java | `minecraft` range in fabric.mod.json | Covers |
| --- | --- | --- | --- |
| `1.20.1` | 17 | `>=1.20 <=1.20.1` | 1.20, 1.20.1 |
| `1.20.2` | 17 | `1.20.2` | 1.20.2 |
| `1.20.4` | 17 | `>=1.20.3 <=1.20.4` | 1.20.3, 1.20.4 |
| `1.20.6` | 21 | `>=1.20.5 <=1.20.6` | 1.20.5, 1.20.6 |
| `1.21.1` | 21 | `>=1.21 <=1.21.1` | 1.21, 1.21.1 |
| `1.21.4` | 21 | `>=1.21.2 <=1.21.4` | 1.21.2, 1.21.3, 1.21.4 |
| `1.21.8` | 21 | `>=1.21.5 <=1.21.8` | 1.21.5, 1.21.6, 1.21.7, 1.21.8 |
| `1.21.10` | 21 | `>=1.21.9 <=1.21.10` | 1.21.9, 1.21.10 |
| `1.21.11` | 21 | `1.21.11` | 1.21.11 |
| `26.3` | 25 | `26.3` | 26.3 |

Fabric Loader refuses to load a jar on a Minecraft version outside its range, so a wrong jar fails at startup instead of
failing during generation.

## Minecraft 1.20.2

Earlier, the 1.20.4 jar crashed on 1.20.2 and 1.20.2 was left unsupported. A jar built directly against 1.20.2 now exists
(`versions.json` row `1.20.2`, Fabric API 0.91.6+1.20.2, same compatibility layers as 1.20.4). It compiles, which removes
any mismatch between the code and the 1.20.2 game classes, but it has **not been started**. Treat 1.20.2 as unverified until
someone runs it; if it fails at startup, the cause is not yet known.

## Shared code and the version layers

Version layers in `compat/` cover game name changes, spawn handling, tags, chunk APIs, block entities, the chunk pipeline
hook, fluid budgeting, and (new in this release) the grass tuft block, which was called `GRASS` before 1.20.3
(`compat/grass-old`, `compat/grass-short`). All generation code, including the 28 families, micro islands and stepping
stones, is shared and identical on every version.

## Earlier automated results (older layouts only)

Smoke tests (headless server, world generated from saved chunks, bot joined) and deeper checks (structures, progression,
End, multiplayer) passed on 1.20.1, 1.21.1, 1.21.11 and 26.3 for layout versions 1 and 2, and smoke on several other
versions. They are described in README.md and were **not repeated** for layout versions 3, 4 or 5. Manual gameplay has been
done by the project owner on 26.3 only.

## History

- Layout version 5: micro islands, stepping-stone chains and region patterns. Compiled on all ten jars.
- Layout version 4: 18 dimension-specific families. Compiled on 26.3 only at the time.
- Layout version 3: landscape redesign, ten families. Compiled on 26.3 only at the time.
