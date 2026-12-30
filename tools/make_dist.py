"""Collect the built jars into dist/, check their metadata and write the checksums and the compatibility matrix.

Usage: python tools/make_dist.py
Run the Gradle builds first. Nothing is uploaded or published, and no jar is run.

dist/ ends up holding only the release files: the jars, SHA256SUMS, COMPATIBILITY.md and INSTALL.txt. Anything else
that was in dist/ (old logs, older jars) is moved to build/dist-archive/ instead of being deleted.
"""
import hashlib
import json
import shutil
import sys
import zipfile
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
DIST = ROOT / "dist"
ARCHIVE = ROOT / "build" / "dist-archive"
VERSION = "0.1.0"


def load(name):
    with open(ROOT / name, encoding="utf-8") as f:
        return json.load(f)


def sha256(path):
    h = hashlib.sha256()
    with open(path, "rb") as f:
        for block in iter(lambda: f.read(1 << 20), b""):
            h.update(block)
    return h.hexdigest()


def find_jar(version):
    libs = ROOT / "versions" / "build" / version / "build" / "libs"
    jars = sorted(j for j in libs.glob("disconnected-world-mc*.jar")
                  if not j.name.endswith(("-sources.jar", "-dev.jar", "-javadoc.jar")))
    return jars[-1] if jars else None


def inspect(jar, version, row):
    """Static checks of one jar's metadata; returns a list of problems."""
    problems = []
    with zipfile.ZipFile(jar) as z:
        names = set(z.namelist())
        meta = json.loads(z.read("fabric.mod.json"))
        deps = meta.get("depends", {})
        if meta.get("id") != "disconnectedworld":
            problems.append("mod id")
        if meta.get("version") != VERSION:
            problems.append(f"version {meta.get('version')}")
        if deps.get("minecraft") != row["range"]:
            problems.append(f"minecraft range {deps.get('minecraft')}")
        if deps.get("java") != f">={row['java']}":
            problems.append(f"java {deps.get('java')}")
        if "fabric-api" not in deps:
            problems.append("fabric-api dependency")
        mixins = json.loads(z.read("disconnectedworld.mixins.json"))
        pkg = mixins["package"].replace(".", "/")
        for name in mixins.get("mixins", []) + mixins.get("server", []) + mixins.get("client", []):
            if f"{pkg}/{name.replace('.', '/')}.class" not in names:
                problems.append(f"missing mixin class {name}")
        for need in ("dev/disconnected/core/Archipelago.class", "dev/disconnected/core/Forms4.class",
                     "dev/disconnected/mod/DisconnectedWorld.class", "LICENSE"):
            if need not in names:
                problems.append(f"missing {need}")
    return problems


def main():
    builds = load("versions.json")
    targets = load("targets.json")

    jars = {v: find_jar(v) for v in builds}
    missing = [v for v, j in jars.items() if j is None]
    if missing:
        print("Missing built jars for: " + ", ".join(missing))
        print("Build them first (see README.md), then run this again.")
        return 1

    failed = False
    for version, jar in jars.items():
        for problem in inspect(jar, version, builds[version]):
            print(f"METADATA PROBLEM {jar.name}: {problem}")
            failed = True
    unused = [mc for mc, t in targets.items() if t["jar"] not in builds]
    if unused:
        print("Targets with no jar: " + ", ".join(unused))
        failed = True
    if failed:
        return 1

    DIST.mkdir(exist_ok=True)
    ARCHIVE.mkdir(parents=True, exist_ok=True)
    for old in list(DIST.iterdir()):
        if old.is_file():
            shutil.move(str(old), str(ARCHIVE / old.name))

    lines = []
    for version, jar in jars.items():
        target = DIST / jar.name
        shutil.copy2(jar, target)
        lines.append((target.name, sha256(target)))
    lines.sort()
    with open(DIST / "SHA256SUMS", "w", encoding="utf-8", newline="\n") as f:
        for name, digest in lines:
            f.write(f"{digest}  {name}\n")

    covers = {v: [mc for mc, t in targets.items() if t["jar"] == v] for v in builds}
    out = [f"# Disconnected World {VERSION}: compatibility matrix", "",
           "Every jar was compiled and its metadata inspected. None was started: no Minecraft client or server was run on",
           "any version, so runtime status is **not verified** everywhere. Layout version 5 has never been run.", "",
           "## Jars", "",
           "| Jar | Minecraft versions | `minecraft` range | Java | Fabric API compiled against | Status |",
           "| --- | --- | --- | --- | --- | --- |"]
    for version, jar in jars.items():
        row = builds[version]
        out.append(f"| `{jar.name}` | {', '.join(covers[version])} | `{row['range']}` | {row['java']}+ | "
                   f"{row['fabricApi']} | compiled, not run |")
    out += ["", "## Every Minecraft version", "",
            "| Minecraft | Jar | Java | Fabric API tested against |", "| --- | --- | --- | --- |"]
    for mc, t in targets.items():
        out.append(f"| {mc} | `disconnected-world-mc{t['jar']}-{VERSION}.jar` | {t['java']}+ | {t['fabricApi']} |")
    out += ["", "Requirements on every version: Fabric Loader 0.17.0 or newer, and Fabric API for the Minecraft version.",
            "The mod is server side; clients need nothing. Create a new world, the island layout is fixed per world.", ""]
    (DIST / "COMPATIBILITY.md").write_text("\n".join(out), encoding="utf-8", newline="\n")

    install = f"""Disconnected World {VERSION}

1. Install Fabric Loader 0.17.0 or newer and the Fabric API for your Minecraft version.
2. Pick the jar whose row in COMPATIBILITY.md lists your Minecraft version and put it in mods/.
   Java 17 for 1.20 to 1.20.4, Java 21 for 1.20.5 to 1.21.11, Java 25 for 26.3.
3. Create a NEW world. The island layout is fixed when a world is first created.
4. Check with /disconnectedworld status: a new world should start with "generator: landscape v5".

Check downloads with SHA256SUMS (sha256sum -c SHA256SUMS, or Get-FileHash on Windows).
"""
    (DIST / "INSTALL.txt").write_text(install, encoding="utf-8", newline="\n")

    print(f"Copied {len(lines)} jars to {DIST}; metadata checks passed")
    print()
    print(f"{'Jar':<44} {'Java':<5} {'minecraft range':<18} Covers")
    for version, jar in jars.items():
        print(f"{jar.name:<44} {builds[version]['java']:<5} {builds[version]['range']:<18} {', '.join(covers[version])}")
    print()
    print(f"{len(targets)} Minecraft versions covered by {len(jars)} jars. Checksums: {DIST / 'SHA256SUMS'}")
    return 0


if __name__ == "__main__":
    sys.exit(main())
