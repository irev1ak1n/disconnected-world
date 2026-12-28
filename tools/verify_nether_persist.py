"""Real-server check: Nether islands match the layout, and player-built blocks survive a restart."""
import subprocess
import sys
import time
from collections import Counter
from pathlib import Path

sys.path.insert(0, str(Path(__file__).parent))
import anvil
from mcserver import Server

VERSION = sys.argv[1] if len(sys.argv) > 1 else "1.21.11"
SEED = sys.argv[2] if len(sys.argv) > 2 else "8675309"
R = 5
JAVA = r"C:\Users\illia\.jdks\jbr-21.0.11\bin\java.exe"

server = Server(f"verify-{VERSION}-nether-{SEED}", VERSION, port=25630, properties={"level-seed": SEED}).setup()
try:
    server.start()
    server.forceload(-R, -R, R - 1, R - 1, "minecraft:the_nether")
    server.forceload(0, 0, 1, 1)
    # a bridge of bricks across what is probably void, plus a chest with an item
    server.command("execute in minecraft:overworld run fill 0 300 0 12 300 0 minecraft:bricks")
    server.command("execute in minecraft:overworld run setblock 0 301 0 minecraft:chest")
    server.command("execute in minecraft:overworld run data modify block 0 301 0 Items set value " +
                   ("[{Slot:0b,id:\"minecraft:diamond\",Count:3b}]" if VERSION == "1.20.1" else
                    "[{Slot:0b,id:\"minecraft:diamond\",count:3}]"))
    server.command("save-all flush", 300)
    server.stop()
    server.start()
    bridge = "Test passed" in server.text("execute in minecraft:overworld if block 12 300 0 minecraft:bricks")
    chest = server.text("execute in minecraft:overworld run data get block 0 301 0 Items")
    server.command("save-all flush", 300)
finally:
    server.stop()
print("bridge persisted:", bridge, "| chest:", chest.strip()[:80])

noise = ("Perflib", "oshi.", "com.sun.jna")
errors = [l for l in server.lines if ("ERROR" in l or "Exception" in l) and not any(n in l for n in noise)]
chunks = anvil.read_world(server.dir / "world", "minecraft:the_nether")
solid = {}
for chunk in chunks.values():
    for pos, name in chunk.blocks():
        if name not in ("minecraft:air", "minecraft:cave_air", "minecraft:void_air"):
            solid[pos] = name
classes = str(Path(__file__).resolve().parent.parent / "core" / "build" / "classes" / "java" / "main")
dump = subprocess.run([JAVA, "-cp", classes, "dev.disconnected.core.IslandDump", SEED, "minecraft:the_nether", "0",
                       "256", str(-R * 16 - 64), str(-R * 16 - 64), str(R * 16 + 64), str(R * 16 + 64)],
                      capture_output=True, text=True, check=True).stdout.split("\n")
islands = [tuple(map(int, l.split()[1:8])) for l in dump if l.strip()]
lo, hi = -R * 16 - 16, R * 16 + 16
inner = {p: n for p, n in solid.items() if lo <= p[0] < hi and lo <= p[2] < hi}

def owned(p):
    return any(i[0] <= p[0] < i[3] and i[1] <= p[1] < i[4] and i[2] <= p[2] < i[5] for i in islands)

outside = Counter(n for p, n in inner.items() if not owned(p))
bad = {n: c for n, c in outside.items() if "lava" not in n and "water" not in n and "gravel" not in n}
print("nether chunks", len(chunks), "solid", len(inner), "outside island boxes:", dict(outside))
print("nether blocks by island count:", len({i for p in inner for i in [next((i for i in islands if i[0] <= p[0] < i[3] and i[1] <= p[1] < i[4] and i[2] <= p[2] < i[5]), None)] if i}))
print("server errors", len(errors))
for line in errors[:6]:
    print(line)
ok = bridge and "diamond" in chest and not bad and len(inner) > 1000 and not errors
print("RESULT", "PASS" if ok else "FAIL")
sys.exit(0 if ok else 1)
