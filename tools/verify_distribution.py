"""Compares island terrain with the vanilla world of the same seed, block by block and ore by ore.

An island copies terrain from (x, y - lift, z), so its blocks should equal vanilla's there, and ore
frequencies inside islands should match vanilla's frequencies in the same source boxes.
"""
import subprocess
import sys
from collections import Counter
from pathlib import Path

sys.path.insert(0, str(Path(__file__).parent))
import anvil
from mcserver import Server, ROOT

VERSION = sys.argv[1] if len(sys.argv) > 1 else "1.21.11"
SEED = sys.argv[2] if len(sys.argv) > 2 else "8675309"
R = int(sys.argv[3]) if len(sys.argv) > 3 else 8
AIR = {"minecraft:air", "minecraft:cave_air", "minecraft:void_air"}


def generate(name, mod):
    server = Server(f"verify-{VERSION}-dist-{name}", VERSION, port=25640, mod=mod,
                    properties={"level-seed": SEED}).setup()
    try:
        server.start()
        server.forceload(-R, -R, R - 1, R - 1)
        server.command("save-all flush", 300)
    finally:
        server.stop()
    blocks = {}
    for chunk in anvil.read_world(server.dir / "world").values():
        for pos, block in chunk.blocks():
            if block not in AIR:
                blocks[pos] = block
    return blocks


vanilla = generate("vanilla", False)
mod = generate("mod", True)
java = None
for home in (Path.home() / ".jdks").glob("*"):
    if (home / "bin" / "java.exe").exists():
        java = str(home / "bin" / "java.exe")
classes = str(ROOT / "core" / "build" / "classes" / "java" / "main")
dump = subprocess.run([java, "-cp", classes, "dev.disconnected.core.IslandDump", SEED, "minecraft:overworld", "-64",
                       "320", str(-R * 16 - 64), str(-R * 16 - 64), str(R * 16 + 64), str(R * 16 + 64)],
                      capture_output=True, text=True, check=True).stdout.split("\n")
islands = [tuple(map(int, line.split()[1:8])) for line in dump if line.strip()]
# only islands whose columns lie fully inside the generated area, away from the unloaded border
inside = [i for i in islands if i[0] >= -R * 16 + 16 and i[3] <= R * 16 - 16 and i[2] >= -R * 16 + 16 and i[5] <= R * 16 - 16]
print("islands used", len(inside), "of", len(islands))

by_box = {}
for pos, block in mod.items():
    for i in inside:
        if i[0] <= pos[0] < i[3] and i[1] <= pos[1] < i[4] and i[2] <= pos[2] < i[5]:
            by_box.setdefault(i, []).append((pos, block))
            break

compared = same = 0
mod_count = Counter()
source_count = Counter()
differences = Counter()
for i, entries in by_box.items():
    lift = i[6]
    for (x, y, z), block in entries:
        # the vanilla block that this island block was copied from
        source = vanilla.get((x, y - lift, z), "minecraft:air")
        compared += 1
        mod_count[block] += 1
        source_count[source] += 1
        if source == block:
            same += 1
        else:
            differences[(source.split(":")[1], block.split(":")[1])] += 1
print("blocks compared", compared, "identical to the vanilla source", same, f"({same / compared:.4f})")
print("top differences (vanilla -> island):", differences.most_common(8))

# On exactly the positions the island keeps, ore counts must equal the vanilla counts at their source.
ores = sorted(b for b in set(mod_count) | set(source_count) if b.endswith("_ore") or b == "minecraft:ancient_debris")
failures = []
for ore in ores:
    m, v = mod_count[ore], source_count[ore]
    if max(m, v) < 40:
        continue
    delta = (m - v) / max(v, 1)
    print(f"{ore:36} island {m:6} vanilla at the same positions {v:6} difference {delta:+.3f}")
    # water or lava can replace a few ore blocks (5 percent or 10 blocks), and features cut by an edge may not move; nothing should be invented
    if abs(m - v) > max(0.05 * v, 10):
        failures.append(ore)
total = sum(mod_count.values())
print("ore blocks per 10000:", round(sum(mod_count[o] for o in ores) / total * 10000, 1), "island vs",
      round(sum(source_count[o] for o in ores) / total * 10000, 1), "vanilla")
ok = same / compared >= 0.96 and not failures
print("RESULT", "PASS" if ok else "FAIL", "failures", failures)
sys.exit(0 if ok else 1)
