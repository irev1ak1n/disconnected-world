"""Where does generation time go? Times forceloading the same chunks under several configurations."""
import json
import os
import sys
import time
from pathlib import Path

sys.path.insert(0, str(Path(__file__).parent))
from mcserver import Server, ROOT

VERSION = sys.argv[1] if len(sys.argv) > 1 else "1.21.11"
SEED = sys.argv[2] if len(sys.argv) > 2 else "-77"
R = int(sys.argv[3]) if len(sys.argv) > 3 else 8
base = json.loads((ROOT / "core/src/main/java/dev/disconnected/core/ConfigFile.java").read_text()
                  .split('DEFAULT_TEXT = """')[1].split('"""')[0])
import ctypes
from ctypes import wintypes


def cpu_seconds(pid):
    """User plus kernel CPU time of a process; wall time alone is useless on a shared machine."""
    handle = ctypes.windll.kernel32.OpenProcess(0x1000, False, pid)
    times = [wintypes.FILETIME() for _ in range(4)]
    ctypes.windll.kernel32.GetProcessTimes(handle, *[ctypes.byref(t) for t in times])
    ctypes.windll.kernel32.CloseHandle(handle)
    return sum((t.dwHighDateTime << 32 | t.dwLowDateTime) for t in times[2:]) / 1e7


ROUNDS = int(os.environ.get("DW_ROUNDS", "1"))
cases = [("vanilla", False, {}, []),
         ("pipeline-only", True, {"spawnSafety": False}, ["-Ddisconnectedworld.noprocess=true"]),
         ("full-no-spawn", True, {"spawnSafety": False}, []),
         ("full-with-spawn", True, {}, [])]
if len(sys.argv) > 4:
    cases = [c for c in cases if c[0] in sys.argv[4].split(",")]
rows = []
for name, mod, overrides, jvm in cases * ROUNDS:
    cfg = dict(base, **overrides)
    server = Server(f"perfgen-{VERSION}-{name}", VERSION, port=25660, mod=mod, jvm_args=jvm,
                    properties={"level-seed": SEED}).setup(config=json.dumps(cfg) if mod else None)
    try:
        begin = time.time()
        server.start()
        started = time.time() - begin
        if mod and overrides.get("spawnSafety", True):
            try:
                server.wait_for(r"world spawn set|no safe spawn", 240)
            except TimeoutError:
                pass
        ready = time.time() - begin
        t0 = time.time()
        c0 = cpu_seconds(server.process.pid)
        server.forceload(-R, -R, R - 1, R - 1, timeout=900)
        rows.append((name, round(time.time() - t0, 1), round(cpu_seconds(server.process.pid) - c0, 1)))
        print(rows[-1], flush=True)
    finally:
        server.stop()
print("name, forceload wall s, forceload CPU s")
for r in rows:
    print(r)
