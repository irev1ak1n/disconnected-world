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
                    "locate bogus", "inspect"):
        outputs[command] = server.text(f"execute in minecraft:overworld positioned 0 100 0 run disconnectedworld {command}")
        print(f"> {command}\n{outputs[command]}")
    lock = (server.dir / "world" / "disconnectedworld-layout.txt").exists()
finally:
    server.stop()
noise = ("Perflib", "oshi.", "com.sun.jna")
errors = [l for l in server.lines if ("ERROR" in l or "Exception" in l) and not any(n in l for n in noise)]
ok = (lock and "Nearest" in outputs["locate"] and "Layout" in outputs["status"]
      and "Unknown kind" in outputs["locate bogus"] and not errors)
print("layout lock written:", lock, "errors:", len(errors))
print("RESULT", "PASS" if ok else "FAIL")
sys.exit(0 if ok else 1)
