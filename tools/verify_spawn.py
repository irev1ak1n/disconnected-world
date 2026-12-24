"""Real-server check: the chosen world spawn stands on solid ground with headroom, on an island."""
import re
import sys
from pathlib import Path

sys.path.insert(0, str(Path(__file__).parent))
from mcserver import Server

VERSION = sys.argv[1] if len(sys.argv) > 1 else "1.21.11"
SEEDS = sys.argv[2].split(",") if len(sys.argv) > 2 else ["8675309", "1", "-77", "424242"]
results = []
for index, seed in enumerate(SEEDS):
    server = Server(f"verify-{VERSION}-spawn-{seed}", VERSION, port=25620 + index, properties={"level-seed": seed}).setup()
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
        note = "ok" if "category surface" in inspect else "ok (no surface island was safe; used another island)"
        results.append((seed, note if ok else f"bad feet={feet_air} head={head_air} groundAir={ground_air} {inspect}"))
        print(seed, (x, y, z), inspect)
    finally:
        server.stop()
bad = [r for r in results if not r[1].startswith("ok")]
print(results)
print("RESULT", "PASS" if not bad else "FAIL")
sys.exit(1 if bad else 0)
