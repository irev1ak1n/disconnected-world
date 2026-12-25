"""Real-server check across seeds: the structures that progression depends on survive and stay usable.

Stronghold portal room (12 frames and its spawner), Nether fortress (blaze spawner, bricks, chests),
Bastion remnant (loot chests) and End city (purpur, chests) must exist whole where /locate says they are.
"""
import re
import sys
from collections import Counter
from pathlib import Path

sys.path.insert(0, str(Path(__file__).parent))
import anvil
from mcserver import Server

VERSION = sys.argv[1] if len(sys.argv) > 1 else "1.21.11"
SEEDS = sys.argv[2].split(",") if len(sys.argv) > 2 else ["8675309", "1", "-77"]
TARGETS = [("minecraft:overworld", "minecraft:stronghold", 4),
           ("minecraft:the_nether", "minecraft:fortress", 4),
           ("minecraft:the_nether", "minecraft:bastion_remnant", 4),
           ("minecraft:the_end", "minecraft:end_city", 3)]
WANT = {"minecraft:stronghold": {"minecraft:end_portal_frame": 12, "minecraft:spawner": 1},
        "minecraft:fortress": {"minecraft:nether_bricks": 150, "minecraft:spawner": 1, "minecraft:chest": 1},
        "minecraft:bastion_remnant": {"minecraft:blackstone": 100, "minecraft:chest": 2},
        "minecraft:end_city": {"minecraft:purpur_block": 100, "minecraft:chest": 1}}
failures = []
for seed in SEEDS:
    server = Server(f"verify-{VERSION}-critical", VERSION, port=25635, properties={"level-seed": seed}).setup()
    located = {}
    try:
        server.start()
        try:
            server.wait_for(r"world spawn set|no safe spawn", 180)
        except TimeoutError:
            pass
        if "Test passed" not in server.text("execute in minecraft:the_end run forceload add 0 0"):
            pass
        for dimension, kind, radius in TARGETS:
            out = server.text(f"execute in {dimension} run locate structure {kind}", 300)
            match = re.search(r"\[(-?\d+), (~|-?\d+), (-?\d+)\]", out)
            if not match:
                located[kind] = None
                continue
            cx, cz = int(match[1]) >> 4, int(match[3]) >> 4
            located[kind] = (dimension, cx, cz, radius)
            server.forceload(cx - radius, cz - radius, cx + radius, cz + radius, dimension, timeout=400)
        server.command("save-all flush", 300)
    finally:
        server.stop()
    worlds = {}
    for kind, where in located.items():
        if where is None:
            failures.append((seed, kind, "not located"))
            print(seed, kind, "NOT LOCATED")
            continue
        dimension, cx, cz, radius = where
        if dimension not in worlds:
            worlds[dimension] = anvil.read_world(server.dir / "world", dimension)
        counts = Counter()
        for x in range(cx - radius, cx + radius + 1):
            for z in range(cz - radius, cz + radius + 1):
                chunk = worlds[dimension].get((x, z))
                if chunk is None:
                    continue
                for _, name in chunk.blocks():
                    if name in WANT[kind]:
                        counts[name] += 1
        missing = {b: (counts[b], need) for b, need in WANT[kind].items() if counts[b] < need}
        print(seed, kind, dict(counts), "OK" if not missing else f"MISSING {missing}")
        if missing:
            failures.append((seed, kind, missing))
print("RESULT", "PASS" if not failures else "FAIL", failures)
sys.exit(1 if failures else 0)
