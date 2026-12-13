"""Real-server check: the stronghold portal room keeps its 12 frames and the End arena stays whole."""
import re
import sys
from pathlib import Path

sys.path.insert(0, str(Path(__file__).parent))
import anvil
from mcserver import Server

VERSION = sys.argv[1] if len(sys.argv) > 1 else "1.21.11"
SEED = sys.argv[2] if len(sys.argv) > 2 else "8675309"

server = Server(f"verify-{VERSION}-progression-{SEED}", VERSION, port=25612,
                properties={"level-seed": SEED}).setup()
try:
    server.start()
    located = server.text("locate structure minecraft:stronghold", 300)
    print("locate:", located)
    match = re.search(r"\[(-?\d+), (~|-?\d+), (-?\d+)\]", located)
    if not match:
        raise SystemExit("FAIL: /locate found no stronghold")
    sx, sz = int(match[1]), int(match[3])
    cx, cz = sx >> 4, sz >> 4
    server.forceload(cx - 7, cz - 7, cx + 7, cz + 7)
    server.command("execute in minecraft:the_end run forceload add -96 -96 96 96", 300)
    server.text("execute in minecraft:the_end if loaded 0 60 0", 300)
    import time
    for _ in range(120):
        if "Test passed" in server.text("execute in minecraft:the_end if loaded 90 60 90"):
            break
        time.sleep(1)
    server.command("save-all flush", 300)
finally:
    server.stop()

noise = ("Perflib", "oshi.", "com.sun.jna")
errors = [l for l in server.lines if ("ERROR" in l or "Exception" in l) and not any(n in l for n in noise)]

ow = anvil.read_world(server.dir / "world")
frames = []
for chunk in ow.values():
    for pos, name in chunk.blocks():
        if name == "minecraft:end_portal_frame":
            frames.append(pos)
print("end portal frames in overworld:", len(frames), frames[:3])

end = anvil.read_world(server.dir / "world", "minecraft:the_end")
columns = {}
for chunk in end.values():
    for (x, y, z), name in chunk.blocks():
        if name != "minecraft:air":
            columns[(x, z)] = columns.get((x, z), 0) + 1
inside = [(x, z) for x in range(-60, 61) for z in range(-60, 61) if x * x + z * z <= 60 * 60]
covered = sum(1 for c in inside if columns.get(c, 0) > 0)
print("end arena columns with terrain within radius 60:", covered, "of", len(inside))
print("server errors", len(errors))
for line in errors[:8]:
    print(line)
ok = len(frames) == 12 and covered >= 0.7 * len(inside) and not errors
print("RESULT", "PASS" if ok else "FAIL")
sys.exit(0 if ok else 1)
