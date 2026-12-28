"""Draws generated terrain from the region files: a top-down map and an oblique view of one island per type.

Usage: render_world.py <world dir> <seed> <out prefix> [preset] [chunk radius]
Reads only the saved world, so it shows what the mod really generated (not the layout function).
"""
import subprocess
import sys
import zlib
from pathlib import Path

from PIL import Image, ImageDraw

sys.path.insert(0, str(Path(__file__).parent))
import anvil

ROOT = Path(__file__).resolve().parent.parent
JAVA = r"C:\Users\illia\.jdks\jbr-21.0.11\bin\java.exe"

PALETTE = {
    "grass_block": (98, 160, 62), "dirt": (121, 85, 58), "coarse_dirt": (110, 78, 52), "podzol": (92, 64, 36),
    "stone": (125, 125, 125), "andesite": (135, 135, 130), "diorite": (190, 190, 190), "granite": (150, 105, 90),
    "deepslate": (70, 70, 76), "tuff": (100, 100, 90), "water": (52, 96, 210), "sand": (221, 210, 150),
    "red_sand": (190, 100, 50), "sandstone": (214, 200, 140), "gravel": (135, 130, 128), "snow": (245, 250, 250),
    "snow_block": (245, 250, 250), "powder_snow": (245, 250, 250), "ice": (150, 190, 240),
    "packed_ice": (140, 180, 235), "mycelium": (110, 90, 105), "netherrack": (110, 40, 40),
    "end_stone": (222, 224, 160), "basalt": (80, 80, 85), "soul_sand": (80, 62, 50), "lava": (230, 100, 20),
    "terracotta": (155, 95, 70), "bedrock": (40, 40, 40), "clay": (150, 155, 170), "moss_block": (85, 120, 45),
    "cobblestone": (110, 110, 110), "mud": (60, 50, 55), "blackstone": (45, 40, 48), "magma_block": (150, 60, 20),
    "warped_nylium": (30, 120, 120), "crimson_nylium": (140, 30, 50), "obsidian": (30, 20, 50),
}


def color(name):
    base = name.split(":")[-1]
    if base in PALETTE:
        return PALETTE[base]
    if "leaves" in base or "azalea" in base:
        return (55, 110, 40)
    if "log" in base or "wood" in base or "stem" in base:
        return (100, 75, 45)
    if "planks" in base:
        return (160, 125, 75)
    if "terracotta" in base:
        return (160, 100, 75)
    if "ore" in base:
        return (140, 140, 135)
    if "grass" in base or "fern" in base or "flower" in base or "bush" in base or "vine" in base:
        return (70, 140, 50)
    if "water" in base or "kelp" in base or "seagrass" in base:
        return (52, 96, 210)
    if "deepslate" in base:
        return (70, 70, 76)
    if "stone" in base:
        return (125, 125, 125)
    h = zlib.crc32(base.encode())
    return (80 + h % 120, 80 + (h >> 8) % 120, 80 + (h >> 16) % 120)


AIR = ("minecraft:air", "minecraft:cave_air", "minecraft:void_air")


def load(world):
    blocks = {}
    for chunk in anvil.read_world(world).values():
        for pos, name in chunk.blocks():
            if name not in AIR:
                blocks[pos] = name
    return blocks


def top_map(blocks, x0, z0, x1, z1, out, scale=3):
    top = {}
    for (x, y, z), name in blocks.items():
        if x0 <= x < x1 and z0 <= z < z1 and (x, z) not in top or (x0 <= x < x1 and z0 <= z < z1 and y > top[(x, z)][0]):
            top[(x, z)] = (y, name)
    img = Image.new("RGB", ((x1 - x0) * scale, (z1 - z0) * scale), (14, 16, 24))
    px = img.load()
    for (x, z), (y, name) in top.items():
        r, g, b = color(name)
        shade = 0.55 + 0.45 * min(1.0, max(0.0, (y + 64) / 384))
        c = (int(r * shade), int(g * shade), int(b * shade))
        for dx in range(scale):
            for dz in range(scale):
                px[(x - x0) * scale + dx, (z - z0) * scale + dz] = c
    img.save(out)


def oblique(blocks, box, out, size=9):
    """Isometric view of the blocks inside box = (x0, y0, z0, x1, y1, z1); only visible faces are drawn."""
    x0, y0, z0, x1, y1, z1 = box
    inside = {p: n for p, n in blocks.items() if x0 <= p[0] < x1 and y0 <= p[1] < y1 and z0 <= p[2] < z1}
    w = x1 - x0
    d = z1 - z0
    h = y1 - y0
    half = size / 2
    img = Image.new("RGB", (int((w + d) * half) + 40, int((w + d) * half / 2 + h * size * 0.8) + 40), (116, 168, 232))
    draw = ImageDraw.Draw(img)
    ox = d * half + 20
    oy = h * size * 0.8 + 20

    def project(x, y, z):
        return ox + (x - z) * half, oy + (x + z) * half / 2 - y * size * 0.8

    for (x, y, z) in sorted(inside, key=lambda p: (p[0] + p[2], p[1])):
        rx, ry, rz = x - x0, y - y0, z - z0
        r, g, b = color(inside[(x, y, z)])
        if (x, y + 1, z) not in inside:
            pts = [project(rx, ry + 1, rz), project(rx + 1, ry + 1, rz), project(rx + 1, ry + 1, rz + 1),
                   project(rx, ry + 1, rz + 1)]
            draw.polygon(pts, fill=(r, g, b))
        if (x, y, z + 1) not in inside:
            pts = [project(rx, ry, rz + 1), project(rx + 1, ry, rz + 1), project(rx + 1, ry + 1, rz + 1),
                   project(rx, ry + 1, rz + 1)]
            draw.polygon(pts, fill=(int(r * .72), int(g * .72), int(b * .72)))
        if (x + 1, y, z) not in inside:
            pts = [project(rx + 1, ry, rz), project(rx + 1, ry, rz + 1), project(rx + 1, ry + 1, rz + 1),
                   project(rx + 1, ry + 1, rz)]
            draw.polygon(pts, fill=(int(r * .52), int(g * .52), int(b * .52)))
    img.save(out)


def islands(seed, preset, radius):
    cmd = [JAVA, "-cp", str(ROOT / "core" / "build" / "classes" / "java" / "main"), "dev.disconnected.core.IslandDump",
           str(seed), "minecraft:overworld", "-64", "320", str(-radius), str(-radius), str(radius), str(radius)]
    if preset:
        cmd.append(preset)
    rows = subprocess.run(cmd, capture_output=True, text=True, check=True).stdout.split("\n")
    out = []
    for line in rows:
        if line.strip():
            p = line.split()
            out.append((p[8], tuple(map(int, p[1:8]))))
    return out


if __name__ == "__main__":
    world, seed, prefix = sys.argv[1], sys.argv[2], sys.argv[3]
    preset = sys.argv[4] if len(sys.argv) > 4 and sys.argv[4] != "-" else None
    chunks = int(sys.argv[5]) if len(sys.argv) > 5 else 12
    blocks = load(world)
    print("blocks", len(blocks))
    r = chunks * 16
    top_map(blocks, -r, -r, r, r, prefix + "-map.png")
    seen = {}
    for kind, (ax, ay, az, bx, by, bz, lift) in islands(seed, preset, r):
        if min(ax, az) < -r + 8 or max(bx, bz) > r - 8:
            continue
        size = (bx - ax) * (bz - az) * (by - ay)
        if kind not in seen or size > seen[kind][0] * (1.0 if kind in ("cluster", "fragment") else 1.0) and size < 90000:
            seen[kind] = (size, (ax, ay, az, bx, by, bz))
    for kind, (size, box) in seen.items():
        oblique(blocks, box, f"{prefix}-{kind}.png")
        print(kind, box)
