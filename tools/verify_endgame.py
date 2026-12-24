"""Scripted progression run: stronghold portal, End, dragon, gateway to the outer islands, and back.

Bots do the portal activation with real use-item packets. Dimension changes, the dragon kill and gateway entry
use server commands as stand-ins for walking, because the scripted clients cannot walk or fight. This is automated
testing, not human gameplay.
"""
import math
import os
import re
import sys
import time
from pathlib import Path

sys.path.insert(0, str(Path(__file__).parent))
os.environ.setdefault("NODE_PATH", "D:/random-chunk-world/tools/bot/node_modules")
import anvil
from botclient import Bot
from mcserver import Server

VERSION = sys.argv[1] if len(sys.argv) > 1 else "1.21.11"
SEED = sys.argv[2] if len(sys.argv) > 2 else "8675309"
checks = []


def check(name, ok, detail=""):
    checks.append((name, bool(ok), detail))
    print(("PASS " if ok else "FAIL ") + name, detail, flush=True)


def test(server, args):
    return "Test passed" in server.text(args)


def count(server, selector):
    out = server.text(f"execute if entity {selector}")
    match = re.search(r"count: (\d+)", out, re.I)
    return int(match[1]) if match else 0


def dimension(server, name):
    return server.text(f"data get entity {name} Dimension")


server = Server(f"verify-{VERSION}-endgame-{SEED}", VERSION, port=25680,
                properties={"level-seed": SEED, "gamemode": "survival"}).setup()
alice = None
try:
    server.start()
    server.wait_for(r"world spawn set|no safe spawn", 240)
    spawn = tuple(map(int, (server.dir / "world" / "disconnectedworld-spawn.txt").read_text().split()))
    out = server.text("locate structure minecraft:stronghold", 120)
    m = re.search(r"\[(-?\d+), (~|-?\d+), (-?\d+)\]", out)
    check("/locate finds a stronghold", m, out.strip())
    sx, sz = int(m[1]), int(m[3])
    server.forceload((sx >> 4) - 7, (sz >> 4) - 7, (sx >> 4) + 7, (sz >> 4) + 7, timeout=600)
    server.command("save-all flush", 300)
    frames = []
    for chunk in anvil.read_world(server.dir / "world").values():
        for pos, name in chunk.blocks():
            if name == "minecraft:end_portal_frame":
                frames.append(pos)
    check("stronghold portal room has 12 frames", len(frames) == 12, len(frames))
    cx = sum(f[0] for f in frames) // 12
    cz = sum(f[2] for f in frames) // 12
    fy = frames[0][1]
    alice = Bot("Alice", server, timeout=180)
    time.sleep(5)
    server.command("gamemode survival Alice")
    server.command("effect give Alice minecraft:fire_resistance 999 0 true")
    server.command("effect give Alice minecraft:resistance 999 4 true")
    server.command(f"tp Alice {cx + 3} {fy + 1} {cz}")
    server.command("give Alice minecraft:ender_eye 12")
    for _ in range(10):
        time.sleep(3)
        if "ender_eye" in alice.state()["items"]:
            break
        server.command("give Alice minecraft:ender_eye 12")
    print("items", alice.state()["items"])
    alice.call("equip", item="ender_eye")
    for attempt in range(4):
        for f in frames:
            if test(server, f"execute if block {f[0]} {f[1]} {f[2]} minecraft:end_portal_frame[eye=true]"):
                continue
            try:
                if "ender_eye" not in alice.state()["items"]:
                    server.command("give Alice minecraft:ender_eye 12")
                    time.sleep(3)
                server.command(f"tp Alice {f[0] + 0.5} {f[1] + 1} {f[2] + 0.5}")
                time.sleep(0.5)
                alice.call("equip", item="ender_eye")
                alice.call("activate", pos=list(f))
            except Exception as e:
                print("activate error", e)
            time.sleep(2.0)
    time.sleep(4)
    filled = sum(test(server, f"execute if block {f[0]} {f[1]} {f[2]} minecraft:end_portal_frame[eye=true]") for f in frames)
    check("bot filled all 12 frames with Eyes of Ender", filled == 12, filled)
    portal = test(server, f"execute if block {cx} {fy} {cz} minecraft:end_portal")
    check("the End portal activated", portal)

    # stand-in for stepping into the portal: arrive on the vanilla platform position
    server.command("gamemode creative Alice")
    server.command("execute in minecraft:the_end run forceload add -96 -96 96 96")
    time.sleep(15)
    server.command("execute in minecraft:the_end run fill 98 48 -2 102 48 2 minecraft:obsidian")
    server.command("execute in minecraft:the_end run tp Alice 100 49 0")
    time.sleep(40)
    for _ in range(18):
        if count(server, "@e[type=minecraft:ender_dragon]") == 1 and count(server, "@e[type=minecraft:end_crystal]") >= 10:
            break
        time.sleep(10)
    check("Alice is in the End", "the_end" in dimension(server, "Alice"), dimension(server, "Alice"))
    dragons = count(server, "@e[type=minecraft:ender_dragon]")
    crystals = count(server, "@e[type=minecraft:end_crystal]")
    check("the Ender Dragon is alive", dragons == 1, dragons)
    check("end crystals are intact", crystals >= 10, crystals)
    obsidian = sum(test(server, f"execute in minecraft:the_end if block {int(42 * math.cos(a * math.pi / 5))} 80 {int(42 * math.sin(a * math.pi / 5))} minecraft:obsidian")
                   or False for a in range(10))
    server.command("execute in minecraft:the_end run kill @e[type=minecraft:ender_dragon]")
    time.sleep(45)
    server.command("save-all flush", 300)
    end_blocks = {}
    for chunk in anvil.read_world(server.dir / "world", "minecraft:the_end").values():
        for pos, name in chunk.blocks():
            if name in ("minecraft:end_portal", "minecraft:end_gateway", "minecraft:dragon_egg", "minecraft:bedrock"):
                end_blocks.setdefault(name, []).append(pos)
    portal_blocks = [p for p in end_blocks.get("minecraft:end_portal", []) if abs(p[0]) <= 2 and abs(p[2]) <= 2]
    check("the exit portal appeared after the dragon died", len(portal_blocks) >= 9, len(portal_blocks))
    check("the dragon egg appeared", bool(end_blocks.get("minecraft:dragon_egg")))
    gateways = end_blocks.get("minecraft:end_gateway", [])
    check("an End gateway spawned", bool(gateways), len(gateways))
    if gateways:
        gx, gy, gz = gateways[0]
        server.command(f"execute in minecraft:the_end run forceload add {gx - 16} {gz - 16} {gx + 16} {gz + 16}")
        server.command(f"execute in minecraft:the_end run tp Alice {gx} {gy} {gz}")
        time.sleep(25)
        pos = server.text("data get entity Alice Pos")
        nums = list(map(float, re.findall(r"(-?\d+\.\d+)d", pos)))
        far = len(nums) == 3 and math.hypot(nums[0], nums[2]) > 500
        check("the gateway carried Alice to the outer islands", far, nums)
        if len(nums) == 3:
            x, y, z = map(math.floor, nums)
            below = server.text(f"execute in minecraft:the_end run data get entity Alice OnGround")
            check("Alice landed on solid ground on the outer islands", "1b" in below, (below.strip(), nums))
    # return through the exit portal
    if portal_blocks:
        px, py, pz = portal_blocks[0]
        server.command(f"execute in minecraft:the_end run tp Alice {px + 0.5} {py + 0.2} {pz + 0.5}")
        time.sleep(25)
        # Leaving the End after the first kill shows the credits and waits for the client to respawn, which
        # the scripted clients cannot do. The server flag shows the exit portal accepted the player.
        credits = server.text("data get entity Alice seenCredits")
        check("the exit portal accepted Alice and started the credits", "1b" in credits, credits.strip())
        server.command("execute in minecraft:overworld run tp Alice 0 100 0")
finally:
    if alice:
        try:
            alice.quit()
        except Exception:
            pass
    server.stop()

noise = ("Perflib", "oshi.", "com.sun.jna")
errors = [l for l in server.lines if ("ERROR" in l or "Exception" in l) and not any(n in l for n in noise)]
check("no server errors", not errors, errors[:3])
failed = [c for c in checks if not c[1]]
print("RESULT", "PASS" if not failed else "FAIL", f"{len(checks) - len(failed)}/{len(checks)} checks")
sys.exit(1 if failed else 0)
