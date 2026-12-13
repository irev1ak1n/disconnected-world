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
errors = [l for l in server.lines if "ERROR" in l or "Exception" in l]

chunks = anvil.read_world(server.dir / "world")
solid = set()
for chunk in chunks.values():
    for pos, name in chunk.blocks():
        if name != "minecraft:air" and name != "minecraft:cave_air" and name != "minecraft:void_air":
            solid.add(pos)
print("chunks", len(chunks), "solid blocks", len(solid))

lo = -R * 16 + 2
hi = R * 16 - 2
seen = set()
comps = []
for start in solid:
    if start in seen:
        continue
    seen.add(start)
    queue = deque([start])
    cells = 0
    mn = list(start)
    mx = list(start)
    touches_edge = False
    while queue:
        x, y, z = queue.popleft()
        cells += 1
        mn = [min(mn[0], x), min(mn[1], y), min(mn[2], z)]
        mx = [max(mx[0], x), max(mx[1], y), max(mx[2], z)]
        if x <= lo or x >= hi or z <= lo or z >= hi:
            touches_edge = True
        for d in ((1, 0, 0), (-1, 0, 0), (0, 1, 0), (0, -1, 0), (0, 0, 1), (0, 0, -1)):
            n = (x + d[0], y + d[1], z + d[2])
            if n in solid and n not in seen:
                seen.add(n)
                queue.append(n)
    comps.append((cells, mn, mx, touches_edge))

inner = [c for c in comps if not c[3]]
print("components", len(comps), "fully inside", len(inner))
bad = 0
dims = {"w": [], "l": [], "t": []}
for cells, mn, mx, _ in inner:
    w, t, l = mx[0] - mn[0] + 1, mx[1] - mn[1] + 1, mx[2] - mn[2] + 1
    dims["w"].append(w); dims["l"].append(l); dims["t"].append(t)
    # trees and vegetation may stick out above the island box, so only width and length are strict
    if w > 32 + 8 or l > 32 + 8:
        bad += 1
for key, values in dims.items():
    if values:
        print(key, "min", min(values), "max", max(values), "distinct", len(set(values)))
print("oversized components", bad)

# stacking: columns with several separate solid runs
stacked = {}
columns = {}
for x, y, z in solid:
    columns.setdefault((x, z), []).append(y)
multi = 0
gaps = set()
for ys in columns.values():
    ys.sort()
    runs = 1
    for a, b in zip(ys, ys[1:]):
        if b - a > 1:
            runs += 1
            gaps.add(b - a - 1)
    if runs >= 2:
        multi += 1
    stacked[runs] = stacked.get(runs, 0) + 1
print("columns", len(columns), "with 2+ runs", multi, "run-count histogram", dict(sorted(stacked.items())))
print("distinct vertical gap sizes", len(gaps), "min gap", min(gaps) if gaps else None)
print("server errors", len(errors))
for line in errors[:10]:
    print(line)
ok = len(inner) > 20 and multi > 0 and bad == 0 and not errors and (min(gaps) >= 6 if gaps else False)
print("RESULT", "PASS" if ok else "FAIL")
sys.exit(0 if ok else 1)
