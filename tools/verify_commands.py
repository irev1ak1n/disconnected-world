"""Real-server smoke test of the admin commands and the config lock."""
import sys
from pathlib import Path

sys.path.insert(0, str(Path(__file__).parent))
from mcserver import Server

VERSION = sys.argv[1] if len(sys.argv) > 1 else "1.21.11"
server = Server(f"verify-{VERSION}-commands", VERSION, port=25613).setup()
try:
    server.start()
    outputs = {}
    for command in ("help", "status", "stats", "preset", "reload", "locate", "locate deep 400",
                    "locate bogus", "inspect", "types", "locate rugged 700",
                    "config set types.organic.weight 50", "config set types.organic.weight abc",
                    "config set bogus 1", "config show", "config reset"):
        outputs[command] = server.text(f"execute in minecraft:overworld positioned 0 100 0 run disconnectedworld {command}")
        print(f"> {command}\n{outputs[command]}")
    lock = (server.dir / "world" / "disconnectedworld-layout.txt").exists()
finally:
    server.stop()
noise = ("Perflib", "oshi.", "com.sun.jna")
errors = [l for l in server.lines if ("ERROR" in l or "Exception" in l) and not any(n in l for n in noise)]
types_ok = all(t in outputs["types"] for t in ("organic", "massive", "fragment", "rugged", "cluster"))
config_ok = ("Saved" in outputs["config set types.organic.weight 50"]
             and "Not changed" in outputs["config set types.organic.weight abc"]
             and "Not changed" in outputs["config set bogus 1"] and "Layout settings reset" in outputs["config reset"])
rugged_ok = "rugged" in outputs["locate rugged 700"]
print("types", types_ok, "config", config_ok, "locate rugged", rugged_ok)
ok = (types_ok and config_ok and rugged_ok and lock and "Nearest" in outputs["locate"] and "Layout" in outputs["status"]
      and "Unknown kind" in outputs["locate bogus"] and not errors)
print("layout lock written:", lock, "errors:", len(errors))
print("RESULT", "PASS" if ok else "FAIL")
sys.exit(0 if ok else 1)
