package dev.disconnected.core;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Deterministic 3D island layout.
 *
 * Space is cut into horizontal cells independent of Minecraft chunks. Each cell holds one stack of
 * islands per vertical region. An island is placed inside its cell with a margin of half the minimum
 * horizontal gap on every side, so islands of neighbouring cells are always at least that gap apart.
 * Islands inside one stack are separated vertically by at least the minimum vertical gap, and stacks
 * keep the same margin at their region edges. Every island is a pure function of
 * (seed, dimension, cell, region), so no neighbour search or generation order is involved.
 */
public final class IslandField {
    private static final int CACHE_LIMIT = 8192;

    private final IslandConfig cfg;
    private final long seed;
    private final int minY;
    private final int maxY;
    private final String dimension;
    private final ConcurrentHashMap<Long, Island[]> cache = new ConcurrentHashMap<>();

    public IslandField(IslandConfig cfg, long worldSeed, String dimension, int minY, int maxY) {
        String problem = cfg.validate();
        if (problem != null) {
            throw new IllegalArgumentException(problem);
        }
        this.cfg = cfg;
        this.seed = Hashing.combine(Hashing.combine(worldSeed, stringHash(dimension)), IslandConfig.ALGORITHM_VERSION);
        this.minY = minY;
        this.maxY = maxY;
        this.dimension = dimension;
    }

    private static long stringHash(String s) {
        long h = 1125899906842597L;
        for (int i = 0; i < s.length(); i++) {
            h = 31 * h + s.charAt(i);
        }
        return h;
    }

    public IslandConfig config() {
        return cfg;
    }

    public int maxIslandsPerColumn() {
        int regions = (maxY - minY + cfg.regionHeight() - 1) / cfg.regionHeight();
        return regions * cfg.maxCount();
    }

    public Island[] cell(int cellX, int cellZ) {
        long key = ((long) cellX << 32) ^ (cellZ & 0xFFFFFFFFL);
        Island[] cached = cache.get(key);
        if (cached == null) {
            if (cache.size() > CACHE_LIMIT) {
                cache.clear();
            }
            cached = build(cellX, cellZ);
            cache.put(key, cached);
        }
        return cached;
    }

    private Island[] build(int cellX, int cellZ) {
        List<Island> out = new ArrayList<>();
        int regions = (maxY - minY + cfg.regionHeight() - 1) / cfg.regionHeight();
        int padV = (cfg.minVGap() + 1) / 2;
        int padH = (cfg.minHGap() + 1) / 2;
        for (int region = 0; region < regions; region++) {
            long rh = Hashing.of(seed, cellX, cellZ, region, 0);
            int lo = minY + region * cfg.regionHeight() + padV;
            int hi = Math.min(minY + (region + 1) * cfg.regionHeight(), maxY) - padV;
            int count = Hashing.range(Hashing.combine(rh, 1), cfg.minCount(), cfg.maxCount());
            int[] thick = new int[count];
            int[] gap = new int[count];
            int total = 0;
            int fit = 0;
            for (int i = 0; i < count; i++) {
                thick[i] = Hashing.range(Hashing.combine(rh, 100 + i), cfg.minThickness(), cfg.maxThickness());
                gap[i] = i == 0 ? 0 : Hashing.range(Hashing.combine(rh, 200 + i), cfg.minVGap(), cfg.maxVGap());
                if (total + gap[i] + thick[i] > hi - lo) {
                    break;
                }
                total += gap[i] + thick[i];
                fit++;
            }
            int slack = hi - lo - total;
            int y = lo + (slack > 0 ? Hashing.range(Hashing.combine(rh, 2), 0, slack) : 0);
            int prevTop = Integer.MIN_VALUE;
            for (int i = 0; i < fit; i++) {
                int base = y + gap[i];
                int offset = Hashing.range(Hashing.combine(rh, 300 + i), cfg.minOffset(), cfg.maxOffset());
                int bottom = base + offset;
                if (prevTop != Integer.MIN_VALUE) {
                    bottom = Math.max(bottom, prevTop + cfg.minVGap());
                }
                bottom = Math.max(bottom, lo);
                int top = bottom + thick[i];
                if (top > hi) {
                    bottom = hi - thick[i];
                    top = hi;
                    if (bottom < lo || (prevTop != Integer.MIN_VALUE && bottom < prevTop + cfg.minVGap())) {
                        break;
                    }
                }
                y = top;
                prevTop = top;
                long ih = Hashing.of(seed, cellX, cellZ, region, i + 1000);
                if (cfg.density() < 1 && Hashing.unit(Hashing.combine(ih, 7)) >= cfg.density()) {
                    continue;
                }
                int w = Hashing.range(Hashing.combine(ih, 1), cfg.minWidth(), cfg.maxWidth());
                int l = Hashing.range(Hashing.combine(ih, 2), cfg.minLength(), cfg.maxLength());
                int spanX = cfg.cellX() - w - 2 * padH;
                int spanZ = cfg.cellZ() - l - 2 * padH;
                int x0 = cellX * cfg.cellX() + padH + Hashing.range(Hashing.combine(ih, 3), 0, spanX);
                int z0 = cellZ * cfg.cellZ() + padH + Hashing.range(Hashing.combine(ih, 4), 0, spanZ);
                out.add(new Island(Hashing.mix(ih), cellX, cellZ, region, i, x0, bottom, z0, x0 + w, top, z0 + l,
                        liftFor(ih, bottom, thick[i])));
            }
        }
        return out.toArray(new Island[0]);
    }

    /**
     * Picks which original terrain fills an island. Slots inside the dimension's natural terrain stay in
     * place; higher slots borrow a band of original terrain so every elevation can hold real terrain.
     * Returns destination minus source Y.
     */
    private int liftFor(long ih, int bottom, int thickness) {
        long h = Hashing.combine(ih, 77);
        double kind = Hashing.unit(h);
        int src;
        switch (dimension) {
            case "minecraft:overworld" -> {
                if (bottom + thickness <= 56) {
                    return 0;
                }
                if (kind < 0.5) {
                    int anchor = Hashing.range(Hashing.combine(h, 1), 60, 76);
                    src = anchor - Math.round(thickness * 0.6f);
                } else if (kind < 0.8) {
                    src = Hashing.range(Hashing.combine(h, 2), 0, Math.max(0, 56 - thickness));
                } else {
                    src = Hashing.range(Hashing.combine(h, 3), minY, Math.max(minY, -8 - thickness));
                }
            }
            case "minecraft:the_nether" -> {
                // Terrain lives between the bedrock layers at y 0..127.
                if (bottom + thickness <= 128) {
                    return 0;
                }
                src = Hashing.range(Hashing.combine(h, 4), 4, Math.max(4, 124 - thickness));
            }
            case "minecraft:the_end" -> {
                if (bottom + thickness <= 80) {
                    return 0;
                }
                src = Hashing.range(Hashing.combine(h, 5), 0, Math.max(0, 72 - thickness));
            }
            default -> {
                return 0;
            }
        }
        src = Math.max(minY, Math.min(src, maxY - thickness));
        return bottom - src;
    }

    /**
     * Lift of the lowest island over column (x, z) whose source band contains the original height y,
     * or null when no island can host it. Structures move by this amount so their pieces stay aligned.
     */
    public Integer hostLift(int x, int y, int z) {
        Island best = null;
        for (Island island : inArea(x, z, x, z)) {
            if (island.minY() - island.lift() <= y && y < island.maxY() - island.lift()
                    && (best == null || island.minY() < best.minY())) {
                best = island;
            }
        }
        return best == null ? null : best.lift();
    }

    /** Islands whose columns touch the given block rectangle (inclusive). */
    public List<Island> inArea(int x0, int z0, int x1, int z1) {
        List<Island> out = new ArrayList<>();
        int cx0 = Math.floorDiv(x0, cfg.cellX());
        int cx1 = Math.floorDiv(x1, cfg.cellX());
        int cz0 = Math.floorDiv(z0, cfg.cellZ());
        int cz1 = Math.floorDiv(z1, cfg.cellZ());
        for (int cx = cx0; cx <= cx1; cx++) {
            for (int cz = cz0; cz <= cz1; cz++) {
                for (Island island : cell(cx, cz)) {
                    if (island.intersectsColumns(x0, z0, x1, z1)) {
                        out.add(island);
                    }
                }
            }
        }
        return out;
    }

    /**
     * True when some island could still hold part of the given original-world box (inclusive).
     * Conservative: it ignores island shaping, so it may keep a structure whose blocks were all cut.
     */
    public boolean survives(int x0, int y0, int z0, int x1, int y1, int z1) {
        for (Island island : inArea(x0, z0, x1, z1)) {
            if (island.minY() - island.lift() <= y1 && island.maxY() - island.lift() > y0) {
                return true;
            }
        }
        return false;
    }

    public Island islandAt(int x, int y, int z) {
        for (Island island : inArea(x, z, x, z)) {
            int lo = columnBottom(island, x, z);
            if (lo >= 0 && y >= lo && y < island.maxY()) {
                return island;
            }
        }
        return null;
    }

    public boolean solid(int x, int y, int z) {
        return islandAt(x, y, z) != null;
    }

    /**
     * Lowest kept Y of the island in column (x, z), or -1 when the column is cut away.
     * The top always stays at the island's maximum so the original surface is preserved.
     */
    public int columnBottom(Island island, int x, int z) {
        if (x < island.minX() || x >= island.maxX() || z < island.minZ() || z >= island.maxZ()) {
            return -1;
        }
        if (cfg.shape() == IslandConfig.Shape.RECTANGULAR) {
            return island.minY();
        }
        double nx = (x + 0.5 - (island.minX() + island.maxX()) * 0.5) / (island.width() * 0.5);
        double nz = (z + 0.5 - (island.minZ() + island.maxZ()) * 0.5) / (island.length() * 0.5);
        double r4 = Math.pow(nx * nx, 2) + Math.pow(nz * nz, 2);
        double edge = noise(island.id(), x, z, 5) - 0.5;
        // Rounded-rectangle footprint with a ragged rim.
        if (r4 > 0.95 + 0.5 * edge) {
            return -1;
        }
        double d = Math.sqrt(Math.sqrt(r4));
        double bump = noise(island.id() ^ 0x5bd1e995L, x, z, 7) - 0.5;
        int t = island.thickness();
        double cut = t * (0.85 * d * d + 0.35 * bump);
        int keepMin = Math.min(t, 3);
        int depth = (int) Math.max(0, Math.min(t - keepMin, Math.round(cut)));
        return island.minY() + depth;
    }

    private static double noise(long salt, int x, int z, int scale) {
        int gx = Math.floorDiv(x, scale);
        int gz = Math.floorDiv(z, scale);
        double fx = (double) Math.floorMod(x, scale) / scale;
        double fz = (double) Math.floorMod(z, scale) / scale;
        double a = Hashing.unit(Hashing.of(salt, gx, gz, 0, 0));
        double b = Hashing.unit(Hashing.of(salt, gx + 1, gz, 0, 0));
        double c = Hashing.unit(Hashing.of(salt, gx, gz + 1, 0, 0));
        double e = Hashing.unit(Hashing.of(salt, gx + 1, gz + 1, 0, 0));
        double sx = fx * fx * (3 - 2 * fx);
        double sz = fz * fz * (3 - 2 * fz);
        return (a + (b - a) * sx) * (1 - sz) + (c + (e - c) * sx) * sz;
    }

    /** Per-column kept ranges for one chunk: pairs of [lo, hi) sorted by Y. */
    public static final class ColumnRanges {
        public final int[] counts = new int[256];
        public final int[] data;
        private final int stride;

        public ColumnRanges(int maxPerColumn) {
            this.stride = maxPerColumn * 3;
            this.data = new int[256 * stride];
        }

        public int count(int column) {
            return counts[column];
        }

        public int lo(int column, int i) {
            return data[column * stride + i * 3];
        }

        public int hi(int column, int i) {
            return data[column * stride + i * 3 + 1];
        }

        public int lift(int column, int i) {
            return data[column * stride + i * 3 + 2];
        }

        /** Index of the range containing y, or -1. */
        public int find(int column, int y) {
            for (int i = 0; i < counts[column]; i++) {
                if (y >= lo(column, i) && y < hi(column, i)) {
                    return i;
                }
            }
            return -1;
        }

        public boolean keeps(int column, int y) {
            return find(column, y) >= 0;
        }

        void add(int column, int lo, int hi, int lift) {
            int n = counts[column]++;
            int base = column * stride + n * 3;
            data[base] = lo;
            data[base + 1] = hi;
            data[base + 2] = lift;
        }
    }

    public ColumnRanges columns(int chunkX, int chunkZ) {
        ColumnRanges out = new ColumnRanges(maxIslandsPerColumn());
        int bx = chunkX << 4;
        int bz = chunkZ << 4;
        for (Island island : inArea(bx, bz, bx + 15, bz + 15)) {
            for (int lx = 0; lx < 16; lx++) {
                for (int lz = 0; lz < 16; lz++) {
                    int lo = columnBottom(island, bx + lx, bz + lz);
                    if (lo >= 0) {
                        out.add(lz << 4 | lx, lo, island.maxY(), island.lift());
                    }
                }
            }
        }
        return out;
    }
}
