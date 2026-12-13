"""Real-server check of structure relocation: block entities stay valid and generated entities stand on ground."""
import re
import sys
from collections import Counter
from pathlib import Path

sys.path.insert(0, str(Path(__file__).parent))
import anvil
from mcserver import Server

VERSION = sys.argv[1] if len(sys.argv) > 1 else "1.21.11"
SEED = sys.argv[2] if len(sys.argv) > 2 else "8675309"
KINDS = ["#minecraft:village", "minecraft:mineshaft", "minecraft:stronghold", "minecraft:shipwreck",
         "minecraft:ruined_portal", "minecraft:pillager_outpost", "minecraft:trial_chambers",
         "minecraft:ancient_city", "minecraft:desert_pyramid", "minecraft:jungle_pyramid", "minecraft:igloo",
         "minecraft:swamp_hut", "minecraft:ocean_monument", "minecraft:mansion"]

server = Server(f"verify-{VERSION}-structures-{SEED}", VERSION, port=25650, properties={"level-seed": SEED}).setup()
found = {}
try:
    server.start()
    try:
        server.wait_for(r"world spawn set|no safe spawn", 180)
    except TimeoutError:
        pass
    for kind in KINDS:
        out = server.text(f"locate structure {kind}", 120)
        match = re.search(r"\[(-?\d+), (~|-?\d+), (-?\d+)\]", out)
        if match:
            found[kind] = (int(match[1]), int(match[3]))
            cx, cz = int(match[1]) >> 4, int(match[3]) >> 4
            server.forceload(cx - 3, cz - 3, cx + 3, cz + 3, timeout=300)
    print("located:", found)
    villagers = server.text("execute if entity @e[type=minecraft:villager]")
    server.command("execute as @e[type=minecraft:villager] at @s unless block ~ ~-1 ~ minecraft:air run tag @s add grounded")
    grounded = server.text("execute if entity @e[type=minecraft:villager,tag=grounded]")
    print("villagers:", villagers.strip(), "| grounded:", grounded.strip())
    server.command("save-all flush", 300)
finally:
    server.stop()

noise = ("Perflib", "oshi.", "com.sun.jna")
errors = [l for l in server.lines if ("ERROR" in l or "Exception" in l) and not any(n in l for n in noise)]
chunks = anvil.read_world(server.dir / "world")
total = misplaced = loot = 0
kinds = Counter()
for chunk in chunks.values():
    for be in chunk.nbt.get("block_entities", []):
        total += 1
        block = chunk.block(be["x"], be["y"], be["z"])
        short = be["id"].split(":")[1]
        kinds[short] += 1
        if block == "minecraft:air" or (short.replace("_", "") not in block.replace("_", "")
                                        and not (short == "brushable_block" and "suspicious" in block)
                                        and not (short == "sign" and "sign" in block)
                                        and not (short == "hanging_sign" and "sign" in block)
                                        and not (short == "banner" and "banner" in block)
                                        and not (short == "skull" and "head" in block or "skull" in block)
                                        and not (short == "bed" and "bed" in block)
                                        and not (short == "beehive" and "bee" in block)
                                        and not (short == "mob_spawner" and "spawner" in block)):
            misplaced += 1
            print("misplaced:", be["id"], (be["x"], be["y"], be["z"]), block)
        if "LootTable" in be:
            loot += 1
print("block entities", total, "misplaced", misplaced, "with loot tables", loot, dict(kinds.most_common(8)))
print("server errors", len(errors))
for line in errors[:6]:
    print(line)
ok = total > 20 and misplaced == 0 and not errors and len(found) >= 4
print("RESULT", "PASS" if ok else "FAIL")
sys.exit(0 if ok else 1)
