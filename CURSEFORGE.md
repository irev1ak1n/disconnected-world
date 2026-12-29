# CurseForge upload instructions

**For the project owner.** Nothing is uploaded or published by the build or by any script in this repository. These are
the steps to do it by hand.

## 1. Prepare the files

1. Build the nine jars (see the build commands in README.md).
2. Run `python tools/make_dist.py`. It copies the jars to `dist/`, writes `dist/SHA256SUMS` and prints which Minecraft
   versions each jar covers.
3. Check that every Status in [COMPATIBILITY.md](COMPATIBILITY.md) is filled in and nothing is marked `fail`.
4. Optionally verify a jar: `sha256sum -c dist/SHA256SUMS` (or compare with `Get-FileHash` on Windows).

## 2. Project page (first time only)

| Field | Value |
| --- | --- |
| Project name | Disconnected World |
| Category | World Gen (and Mods > Server Utility if you want a second tag) |
| Summary | Server-side Fabric mod that turns the world into floating islands in three dimensions. Five island types, no client mod needed. |
| Description | Use the text of README.md: the island types table, install steps and commands. Say that it is server side and that a new world is required. |
| Source / issues link | The repository URL |
| License | As in the LICENSE file |
| Main file download | The 1.21.x jar you prefer as the default (see step 3) |

## 3. Upload one file per jar

Upload each of the nine jars as a separate file. For each file set:

- **Game versions**: every Minecraft version the jar covers. The table below is the list.
- **Mod loader**: Fabric.
- **Java version**: the Java version in the table.
- **Release type**: Release (or Beta while the Status in COMPATIBILITY.md is still `smoke` for a version).
- **Required dependency**: Fabric API.
- **Changelog**: paste the text from step 4.
- **Display name**: for example `Disconnected World 0.1.0 (Minecraft 1.21.2 - 1.21.4)`.

| Jar file | Game versions | Java |
| --- | --- | --- |
| `disconnected-world-mc1.20.1-0.1.0.jar` | 1.20, 1.20.1 | Java 17 |
| `disconnected-world-mc1.20.4-0.1.0.jar` | 1.20.2, 1.20.3, 1.20.4 | Java 17 |
| `disconnected-world-mc1.20.6-0.1.0.jar` | 1.20.5, 1.20.6 | Java 21 |
| `disconnected-world-mc1.21.1-0.1.0.jar` | 1.21, 1.21.1 | Java 21 |
| `disconnected-world-mc1.21.4-0.1.0.jar` | 1.21.2, 1.21.3, 1.21.4 | Java 21 |
| `disconnected-world-mc1.21.8-0.1.0.jar` | 1.21.5, 1.21.6, 1.21.7, 1.21.8 | Java 21 |
| `disconnected-world-mc1.21.10-0.1.0.jar` | 1.21.9, 1.21.10 | Java 21 |
| `disconnected-world-mc1.21.11-0.1.0.jar` | 1.21.11 | Java 21 |
| `disconnected-world-mc26.3-0.1.0.jar` | 26.3 | Java 25 |

Do not select a game version that is not in a jar's row: the jar's `fabric.mod.json` would refuse to load there.
If a version is marked `fail` or still `TBD` in COMPATIBILITY.md, leave it out of that file's game versions.

## 4. Changelog text

    Disconnected World 0.1.0

    - New default layout "varied" with five island types: organic, massive, fragment, rugged and cluster.
    - Natural island shapes with curved undersides, cliffs, arches, caves and joined lobes.
    - Per type settings: enable, weight and size ranges, plus density and cluster frequency.
    - New commands: /disconnectedworld types, config show, config set, config reset. locate accepts a type name.
    - The layout is frozen per world. Config changes only apply to new worlds.
    - Server side: clients do not need the mod. Create a new world.

## 5. Checksums

Put the contents of `dist/SHA256SUMS` in the project description or the file notes so players can compare them
with the downloaded files. Re-run `python tools/make_dist.py` after any rebuild, because the checksums change.

## 6. After the upload

- CurseForge reviews new files before they appear. Check the project page once the file is approved.
- Download one jar from the page and compare its SHA-256 with `dist/SHA256SUMS`.
