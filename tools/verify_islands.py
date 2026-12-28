"""Starts a real dedicated server, generates a block of chunks and checks the island geometry on disk."""
import sys
from collections import deque
from pathlib import Path

sys.path.insert(0, str(Path(__file__).parent))
import anvil
from mcserver import Server

VERSION = sys.argv[1] if len(sys.argv) > 1 else "1.21.11"
SEED = sys.argv[2] if len(sys.argv) > 2 else "8675309"
R = int(sys.argv[3]) if len(sys.argv) > 3 else 6

server = Server(f"verify-{VERSION}-islands-{SEED}", VERSION, port=25611,
                properties={"level-seed": SEED}).setup()
try:
    server.start()
    server.forceload(-R, -R, R - 1, R - 1)
    server.command("save-all flush", 300)
finally:
    server.stop()
log = server.log_text()
# 26.3 logs Windows performance-counter noise from its own system-info code
NOISE = ("Perflib", "oshi.", "com.sun.jna")
errors = [l for l in server.lines if ("ERROR" in l or "Exception" in l) and not any(n in l for n in NOISE)]

chunks = anvil.read_world(server.dir / "world")
solid = set()
names = {}
for chunk in chunks.values():
    for pos, name in chunk.blocks():
        if name != "minecraft:air" and name != "minecraft:cave_air" and name != "minecraft:void_air":
            solid.add(pos)
            names[pos] = name
print("chunks", len(chunks), "solid blocks", len(solid))

import subprocess, glob
JAVA = r"C:\Users\illia\.jdks\jbr-21.0.11\bin\java.exe"
classes = str(Path(__file__).resolve().parent.parent / "core" / "build" / "classes" / "java" / "main")
dump = subprocess.run([JAVA, "-cp", classes, "dev.disconnected.core.IslandDump", SEED, "minecraft:overworld",
                       "-64", "320", str(-R * 16 - 64), str(-R * 16 - 64), str(R * 16 + 64), str(R * 16 + 64)],
                      capture_output=True, text=True, check=True).stdout.split("\n")
islands = [tuple(map(int, l.split()[1:8])) for l in dump if l.strip()]
print("expected islands in area", len(islands))

solid = {p for p in solid if -R * 16 - 32 <= p[0] < R * 16 + 32 and -R * 16 - 32 <= p[2] < R * 16 + 32}

def owner(x, y, z):
    for i in islands:
        if i[0] <= x < i[3] and i[1] <= y < i[4] and i[2] <= z < i[5]:
            return i
    return None

outside = [p for p in solid if owner(*p) is None]
from collections import Counter
print("solid blocks outside every island box:", len(outside), Counter(names[p] for p in outside).most_common(8))
# fluids and falling blocks may legitimately move into the gaps; anything else outside is a defect
defects = [p for p in outside if not any(f in names[p] for f in ("water", "lava", "gravel", "sand"))]
print("non-fluid blocks outside:", len(defects), Counter(names[p] for p in defects).most_common(8), defects[:5])
outside = defects

# islands fully inside the loaded area must contain terrain
loaded = lambda i: i[0] >= -R * 16 + 1 and i[3] <= R * 16 - 1 and i[2] >= -R * 16 + 1 and i[5] <= R * 16 - 1
inner_islands = [i for i in islands if loaded(i)]
counts = {}
for p in solid:
    o = owner(*p)
    if o:
        counts[o] = counts.get(o, 0) + 1
populated = [i for i in inner_islands if counts.get(i, 0) > 0]
print("islands fully loaded", len(inner_islands), "with terrain", len(populated))

# columns of an area holding several populated islands at different elevations
cols = {}
for i in populated:
    for x in range(i[0], i[3]):
        for z in range(i[2], i[5]):
            cols.setdefault((x // 48, z // 48), set()).add(i)
stack_sizes = sorted(len(v) for v in cols.values())
print("populated islands per cell column (sorted):", stack_sizes)

# vertical gaps between stacked populated islands in the same cell
gap_min = 10**9
for v in cols.values():
    v = sorted(v, key=lambda i: i[1])
    for a, b in zip(v, v[1:]):
        gap_min = min(gap_min, b[1] - a[4])
print("min vertical gap between stacked islands", gap_min)
print("widths", sorted({i[3] - i[0] for i in populated}))
print("thicknesses", sorted({i[4] - i[1] for i in populated}))
# what kind of terrain each populated island holds, by elevation
def kind(i):
    return i
surface_blocks = {"minecraft:grass_block", "minecraft:sand", "minecraft:snow_block", "minecraft:podzol", "minecraft:red_sand"}
by_island = {}
for p in solid:
    o = owner(*p)
    if o:
        d = by_island.setdefault(o, Counter())
        d[names[p]] += 1
high = [i for i in populated if i[1] >= 100]
print("populated islands above Y=100:", len(high), "of", len([i for i in inner_islands if i[1] >= 100]))
print("high islands with surface blocks:", sum(1 for i in high if any(by_island[i][b] for b in surface_blocks)))
print("islands with deepslate:", sum(1 for i in populated if by_island[i]["minecraft:deepslate"]),
      "with ores:", sum(1 for i in populated if any(n.endswith("_ore") for n in by_island[i])))
# block entities must sit on a block of their own kind and keep their loot
be_total = be_misplaced = be_loot = 0
starts = Counter()
for chunk in chunks.values():
    for be in chunk.nbt.get("block_entities", []):
        be_total += 1
        pos = (be["x"], be["y"], be["z"])
        block = names.get(pos, "minecraft:air")
        if be["id"] == "minecraft:brushable_block" and block.startswith("minecraft:suspicious_"):
            pass
        elif block == "minecraft:air" or be["id"].split(":")[1] not in block.split(":")[1] and block.split(":")[1] not in be["id"]:
            be_misplaced += 1
        if "LootTable" in be:
            be_loot += 1
    for key, start in chunk.nbt.get("structures", {}).get("starts", {}).items():
        if start.get("id") != "INVALID":
            starts[key] += 1
print("block entities", be_total, "misplaced", be_misplaced, "with loot tables", be_loot)
print("structure starts kept", dict(starts))
print("server errors", len(errors))
for line in errors[:10]:
    print(line)
ok = (be_misplaced == 0 and not outside and len(populated) >= 60 and max(stack_sizes) >= 3 and not errors and gap_min >= 6)
print("RESULT", "PASS" if ok else "FAIL")
sys.exit(0 if ok else 1)
