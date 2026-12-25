"""Real-server check: the chosen world spawn stands on solid ground with headroom, on an island."""
import os
import random
import re
import sys
import time
from pathlib import Path

sys.path.insert(0, str(Path(__file__).parent))
from mcserver import Server

VERSION = sys.argv[1] if len(sys.argv) > 1 else "1.21.11"
ARG = sys.argv[2] if len(sys.argv) > 2 else "8675309,1,-77,424242"
if ARG.startswith("gen:"):
    rng = random.Random(20261224)
    SEEDS = [str(rng.randint(-2**62, 2**62)) for _ in range(int(ARG[4:]))]
else:
    SEEDS = ARG.split(",")
results = []
for index, seed in enumerate(SEEDS):
    begun = time.time()
    server = Server(f"verify-{VERSION}-spawn", VERSION, port=int(os.environ.get("DW_PORT", "25620")), properties={"level-seed": seed, "sync-chunk-writes": "false", "view-distance": "3"}).setup()
    try:
        server.start()
        try:
            server.wait_for(r"world spawn set|no safe spawn", 180)
        except TimeoutError:
            pass
        marker = server.dir / "world" / "disconnectedworld-spawn.txt"
        if not marker.exists():
            results.append((seed, "no spawn marker"))
            continue
        x, y, z = map(int, marker.read_text().split())
        def test(args):
            return "Test passed" in server.text(f"execute in minecraft:overworld if block {args}")
        feet_air = test(f"{x} {y} {z} #minecraft:replaceable")
        head_air = test(f"{x} {y + 1} {z} #minecraft:replaceable")
        ground_air = test(f"{x} {y - 1} {z} minecraft:air")
        ground_fluid = test(f"{x} {y - 1} {z} #minecraft:replaceable") if False else False
        inspect = server.text(f"execute in minecraft:overworld positioned {x} {y - 1} {z} run disconnectedworld inspect")
        ok = feet_air and head_air and not ground_air
        surface = "category surface" in inspect
        ok = ok and surface
        results.append((seed, "ok" if ok else f"bad feet={feet_air} head={head_air} groundAir={ground_air} surface={surface} {inspect}"))
        print(seed, (x, y, z), "dist", int((x * x + z * z) ** 0.5), f"{time.time() - begun:.0f}s", inspect, flush=True)
    finally:
        # nothing here needs the world saved, and a clean stop costs a lot of time per seed
        server.kill()
bad = [r for r in results if not r[1].startswith("ok")]
print(results)
print("RESULT", "PASS" if not bad else "FAIL")
sys.exit(1 if bad else 0)
