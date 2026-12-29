"""Collect the built jars into dist/, write dist/SHA256SUMS and print which Minecraft versions each jar covers.

Usage: python tools/make_dist.py
Run the Gradle builds first. Nothing is uploaded or published.
"""
import hashlib
import json
import shutil
import sys
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
DIST = ROOT / "dist"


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


def main():
    builds = load("versions.json")
    targets = load("targets.json")

    jars = {v: find_jar(v) for v in builds}
    missing = [v for v, j in jars.items() if j is None]
    if missing:
        print("Missing built jars for: " + ", ".join(missing))
        print("Build them first (see README.md), then run this again.")
        return 1

    DIST.mkdir(exist_ok=True)
    for old in DIST.glob("disconnected-world-*.jar"):
        old.unlink()

    lines = []
    for version, jar in jars.items():
        target = DIST / jar.name
        shutil.copy2(jar, target)
        lines.append((target.name, sha256(target)))
    lines.sort()

    with open(DIST / "SHA256SUMS", "w", encoding="utf-8", newline="\n") as f:
        for name, digest in lines:
            f.write(f"{digest}  {name}\n")

    print(f"Copied {len(lines)} jars to {DIST}")
    print()
    print(f"{'Jar':<44} {'Java':<5} {'minecraft range':<18} Covers")
    for version, jar in jars.items():
        covers = [mc for mc, t in targets.items() if t["jar"] == version]
        print(f"{jar.name:<44} {builds[version]['java']:<5} {builds[version]['range']:<18} {', '.join(covers)}")

    unused = [mc for mc, t in targets.items() if t["jar"] not in builds]
    if unused:
        print()
        print("Targets with no jar: " + ", ".join(unused))
        return 1
    print()
    print(f"{len(targets)} Minecraft versions covered by {len(jars)} jars. Checksums: {DIST / 'SHA256SUMS'}")
    return 0


if __name__ == "__main__":
    sys.exit(main())
