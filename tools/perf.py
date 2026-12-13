"""Measures chunk generation and tick time on a fluid-heavy seed: vanilla vs natural vs contained fluids."""
import json
import re
import sys
import time
from pathlib import Path

sys.path.insert(0, str(Path(__file__).parent))
from mcserver import Server, ROOT

VERSION = sys.argv[1] if len(sys.argv) > 1 else "1.21.11"
SEED = sys.argv[2] if len(sys.argv) > 2 else "-77"
R = 8
PRESET = sys.argv[3] if len(sys.argv) > 3 else "classic_3d"
base = json.loads((ROOT / "core/src/main/java/dev/disconnected/core/ConfigFile.java").read_text()
                  .split('DEFAULT_TEXT = """')[1].split('"""')[0])
rows = []
for name, mod, fluid in (("vanilla", False, None), ("natural", True, "natural"), ("contained", True, "contained"),
                         ("controlled", True, "controlled")):
    config = None
    if fluid:
        base["fluidMode"] = fluid
        base["preset"] = PRESET
        config = json.dumps(base)
    server = Server(f"perf-{VERSION}-{name}", VERSION, port=25640, mod=mod, properties={"level-seed": SEED}).setup(config=config)
    try:
        server.start()
        begin = time.time()
        server.forceload(-R, -R, R - 1, R - 1)
        generate = time.time() - begin
        server.command("tick rate 20")
        time.sleep(30)
        tick = server.text("tick query")
        stats = server.text("disconnectedworld stats") if mod else ""
        match = re.search(r"Average time per tick: ([\d.]+)ms", tick)
        rows.append((name, round(generate, 1), match[1] if match else tick.strip()[:80], stats.strip()))
    finally:
        server.stop()
for row in rows:
    print(row)
