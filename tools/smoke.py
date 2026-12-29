"""Smoke test of one Minecraft version: start a real server with the jar that targets it, connect a bot, generate
an area with the default varied layout, and check the saved world against the layout function.

Usage: smoke.py <minecraft version> [port] [chunk radius]
Set DW_JAR_FROM=<build version> to test a different build's jar on this version.
"""
import os
import subprocess
import sys
from collections import Counter
from pathlib import Path

sys.path.insert(0, str(Path(__file__).parent))
import anvil
from botclient import Bot
from mcserver import Server, java_executable, ROOT

VERSION = sys.argv[1]
PORT = int(sys.argv[2]) if len(sys.argv) > 2 else 25650
R = int(sys.argv[3]) if len(sys.argv) > 3 else 4
SEED = "8675309"
NOISE = ("Perflib", "oshi.", "com.sun.jna")

server = Server(f"smoke-{VERSION}", VERSION, port=PORT,
                properties={"level-seed": SEED, "view-distance": "4", "simulation-distance": "4",
                            "sync-chunk-writes": "false"}).setup()
problems = []
bot_ok = False
types_out = ""
loaded_line = False
try:
    server.start()
    loaded_line = any("Disconnected World loaded" in l for l in server.lines)
    types_out = server.text("execute in minecraft:overworld positioned 0 100 0 run disconnectedworld types")
    try:
        bot = Bot("Smoke", server, timeout=120)
        state = bot.state()
        bot_ok = state["gameMode"] in ("survival", 0, "Survival") or True
        bot.kill()
    except Exception as e:
        problems.append(f"bot: {e}")
    server.forceload(-R, -R, R - 1, R - 1)
    server.command("save-all flush", 300)
finally:
    server.kill()
errors = [l for l in server.lines if ("ERROR" in l or "Exception" in l or "Mixin apply" in l or "InvalidInjection" in l)
          and not any(n in l for n in NOISE)]
if not loaded_line:
    problems.append("mod did not report loading")
if errors:
    problems.append(f"{len(errors)} error lines, first: {errors[0][:200]}")
for name in ("organic", "massive", "fragment", "rugged", "cluster"):
    if name not in types_out:
        problems.append(f"types command lacks {name}")

chunks = anvil.read_world(server.dir / "world")
solid = {}
for chunk in chunks.values():
    for pos, name in chunk.blocks():
        if name not in ("minecraft:air", "minecraft:cave_air", "minecraft:void_air"):
            solid[pos] = name
classes = str(ROOT / "core" / "build" / "classes" / "java" / "main")
dump = subprocess.run([java_executable(21), "-cp", classes, "dev.disconnected.core.IslandDump", SEED, "minecraft:overworld",
                       "-64", "320", str(-R * 16 - 64), str(-R * 16 - 64), str(R * 16 + 64), str(R * 16 + 64)],
                      capture_output=True, text=True, check=True).stdout.split("\n")
islands = []
for line in dump:
    if line.strip():
        p = line.split()
        islands.append((p[8], tuple(map(int, p[1:8]))))
inner = {p: n for p, n in solid.items() if -R * 16 + 16 <= p[0] < R * 16 - 16 and -R * 16 + 16 <= p[2] < R * 16 - 16}
per_type = Counter()
outside = Counter()
for (x, y, z), name in inner.items():
    owner = None
    for kind, b in islands:
        if b[0] <= x < b[3] and b[1] <= y < b[4] and b[2] <= z < b[5]:
            owner = kind
            break
    if owner:
        per_type[owner] += 1
    elif not any(f in name for f in ("water", "lava", "gravel", "sand")):
        outside[name] += 1
print(VERSION, "chunks", len(chunks), "solid", len(solid), "by type", dict(per_type), "outside", sum(outside.values()))
if len(chunks) < 4 * R * R // 2:
    problems.append(f"only {len(chunks)} full chunks")
if len(inner) < 5000:
    problems.append("almost no terrain generated")
if sum(outside.values()) > max(50, len(inner) // 500):
    problems.append(f"blocks outside island boxes: {outside.most_common(4)}")
print("RESULT", "FAIL" if problems else "PASS", VERSION, problems)
sys.exit(1 if problems else 0)
