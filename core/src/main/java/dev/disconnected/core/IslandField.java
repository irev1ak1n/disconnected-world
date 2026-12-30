package dev.disconnected.core;

import java.util.ArrayList;
import java.util.Comparator;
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
    /** Returned by columnBottom for a column the island does not keep. */
    public static final int CUT = Integer.MIN_VALUE;
    private static final int CACHE_LIMIT = 4096;

    private final IslandConfig cfg;
    private final long seed;
    private final int minY;
    private final int maxY;
    private final String dimension;
    private final ConcurrentHashMap<Long, Island[]> cache = new ConcurrentHashMap<>();
    private final ConcurrentHashMap<Long, IslandShape> shapes = new ConcurrentHashMap<>();

    public IslandField(IslandConfig cfg, long worldSeed, String dimension, int minY, int maxY) {
        String problem = cfg.validate();
        if (problem != null) {
            throw new IllegalArgumentException(problem);
        }
        this.cfg = cfg;
        this.seed = Hashing.combine(Hashing.combine(worldSeed, stringHash(dimension)),
                cfg.mixed() ? (cfg.mix().version() >= 5 ? 0x56415235L : cfg.mix().version() >= 4 ? 0x56415234L : cfg.mix().version() >= 3 ? 0x56415233L : cfg.mix().version() >= 2 ? 0x56415232L : 0x56415249L)
                        : IslandConfig.ALGORITHM_VERSION);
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

    private boolean v2() {
        return cfg.mixed() && cfg.mix().version() >= 2;
    }

    private boolean v3() {
        return cfg.mixed() && cfg.mix().version() >= 3;
    }

    /** Layout version of this field: 0 for the old single-shape layouts, otherwise the mix version. */
    public int layoutVersion() {
        return cfg.mixed() ? cfg.mix().version() : 0;
    }

    private boolean v4() {
        return cfg.mixed() && cfg.mix().version() >= 4;
    }

    private boolean v5() {
        return cfg.mixed() && cfg.mix().version() >= 5;
    }

    private IslandType[] order() {
        return v4() ? PLACE_ORDER_V4 : v3() ? PLACE_ORDER_V3 : PLACE_ORDER;
    }

    public String dimension() {
        return dimension;
    }

    /** Ground height offset for terrain built from scratch in column (x, z) of the island that holds y. */
    public int reliefAt(int x, int z, int y) {
        Island island = islandAt(x, y, z);
        return island == null || island.type() == IslandType.LEGACY ? 0 : shape(island).relief(x, z);
    }

    public IslandConfig config() {
        return cfg;
    }

    public int maxIslandsPerColumn() {
        int regions = (maxY - minY + cfg.regionHeight() - 1) / cfg.regionHeight();
        if (cfg.mixed()) {
            int thinnest = Integer.MAX_VALUE;
            for (IslandType type : IslandType.values()) {
                if (type != IslandType.LEGACY) {
                    thinnest = Math.min(thinnest, cfg.mix().of(type).minThickness());
                }
            }
            return regions * ((cfg.regionHeight() / (thinnest + cfg.minVGap()) + 1) * 2);
        }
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
        if (cfg.mixed()) {
            return buildMixed(cellX, cellZ);
        }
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
                        liftFor(ih, bottom, thick[i], 0.6f, 0.5), IslandType.LEGACY, 0));
            }
        }
        return out.toArray(new Island[0]);
    }


    record Box(int x0, int y0, int z0, int x1, int y1, int z1) {
        boolean conflicts(Box o, int gh, int gv) {
            return x0 < o.x1 + gh && o.x0 < x1 + gh && z0 < o.z1 + gh && o.z0 < z1 + gh
                    && y0 < o.y1 + gv && o.y0 < y1 + gv;
        }
    }

    private static final IslandType[] PLACE_ORDER = {IslandType.MASSIVE, IslandType.CLUSTER, IslandType.RUGGED,
            IslandType.ORGANIC, IslandType.FRAGMENT};

    private static final IslandType[] PLACE_ORDER_V3 = {IslandType.FRACTURED, IslandType.MASSIVE, IslandType.CLUSTER,
            IslandType.CRESCENT, IslandType.RUGGED, IslandType.CAVERN, IslandType.ARCH, IslandType.PLATEAU,
            IslandType.ORGANIC, IslandType.FRAGMENT};

    private static final IslandType[] PLACE_ORDER_V4 = {IslandType.SHATTERED_CONTINENT, IslandType.FRACTURED,
            IslandType.SKY_CALDERA, IslandType.TWIN_RIFT, IslandType.BROKEN_HALO, IslandType.CELESTIAL_CHAIN,
            IslandType.MASSIVE, IslandType.FORKED_MESA, IslandType.CLUSTER, IslandType.CRESCENT,
            IslandType.TERRACED_HIGHLANDS, IslandType.CRIMSON_LABYRINTH, IslandType.WARPED_SHELVES,
            IslandType.NEEDLE_FOREST, IslandType.RUGGED, IslandType.CAVERN, IslandType.ARCH,
            IslandType.STONE_ARCH, IslandType.CATHEDRAL_ARCHES, IslandType.HOLLOW_GEODE, IslandType.ASH_CAVERN,
            IslandType.BASALT_ORGAN, IslandType.MAGMA_CALDERA, IslandType.INVERTED_FANGS,
            IslandType.HANGING_GARDENS, IslandType.PLATEAU, IslandType.ORGANIC, IslandType.FRAGMENT};

    /** Large types are sometimes dropped when a cell is crowded; picking them a bit more often evens that out. */
    private static final double[] PLACEMENT_LOSS = {1.0, 1.12, 1.0, 1.0, 1.25, 1.2, 1.05, 1.05, 1.1, 1.05,
            1.12, 1.1, 1.05, 1.05, 1.05, 1.25, 1.05, 1.05, 1.1, 1.05, 1.05, 1.05,
            1.12, 1.05, 1.05, 1.05, 1.1, 1.25};

    /** Cumulative shares of the size classes small, medium, large, massive and legendary. */
    private static final double[] CLASS_EDGE = {0.20, 0.55, 0.85, 0.97, 1.0};

    /** Layout version 5 picks small and medium sizes more often, since micro islands fill the space between. */
    private static final double[] CLASS_EDGE_V5 = {0.26, 0.62, 0.89, 0.985, 1.0};

    /** Where each size class starts and ends inside a family's size range. */
    private static final double[] CLASS_FROM = {0.0, 0.18, 0.45, 0.76, 0.93};
    private static final double[] CLASS_TO = {0.18, 0.45, 0.76, 0.93, 1.0};

    /** How many selections one layout cell makes per vertical region at density 1. */
    private static final int BASE_SELECTIONS = 12;

    private Island[] buildMixed(int cellX, int cellZ) {
        List<Island> out = new ArrayList<>();
        int macro = cfg.cellX();
        int regions = (maxY - minY + cfg.regionHeight() - 1) / cfg.regionHeight();
        int padH = (cfg.minHGap() + 1) / 2;
        int padV = (cfg.minVGap() + 1) / 2;
        double[] weight = new double[IslandType.COUNT];
        double total = 0;
        for (IslandType type : order()) {
            weight[type.ordinal()] = cfg.mix().effectiveWeight(type, dimension) * PLACEMENT_LOSS[type.ordinal()];
            total += weight[type.ordinal()];
        }
        double[] baseWeight = weight.clone();
        for (int region = 0; region < regions; region++) {
            long rh = Hashing.of(seed, cellX, cellZ, region, 0);
            double regional = 1.0;
            if (v4()) {
                // Some regions are crowded, some open, and some favour one family.
                regional = 0.45 + 1.1 * Hashing.unit(Hashing.combine(rh, 3));
                weight = baseWeight.clone();
                if (Hashing.unit(Hashing.combine(rh, 4)) < 0.5) {
                    double pick = Hashing.unit(Hashing.combine(rh, 5)) * total;
                    for (IslandType type : order()) {
                        pick -= baseWeight[type.ordinal()];
                        if (pick < 0) {
                            weight[type.ordinal()] *= 3.5;
                            break;
                        }
                    }
                }
            }
            Archipelago.Plan plan = v5() ? Archipelago.Plan.of(rh, cfg.mix().regionalClustering()) : null;
            if (plan != null && plan.broken()) {
                // Broken mountain ranges: the splintered families dominate the region.
                for (IslandType type : new IslandType[]{IslandType.FRACTURED, IslandType.RUGGED,
                        IslandType.SHATTERED_CONTINENT, IslandType.TWIN_RIFT, IslandType.CRIMSON_LABYRINTH,
                        IslandType.FORKED_MESA}) {
                    weight[type.ordinal()] *= 3.0;
                }
            }
            double regionTotal = 0;
            for (double w : weight) {
                regionTotal += w;
            }
            Box area = new Box(cellX * macro + padH, minY + region * cfg.regionHeight() + padV,
                    cellZ * macro + padH, (cellX + 1) * macro - padH,
                    Math.min(minY + (region + 1) * cfg.regionHeight(), maxY) - padV, (cellZ + 1) * macro - padH);
            int n;
            if (v2()) {
                // Aim for roughly a third of the area covered, whatever the configured sizes are.
                double bias = plan == null ? 0 : plan.smallBias();
                double scale = plan == null ? 1.0 : (0.78 - 0.1 * Math.min(bias, 1.5)) / plan.main();
                double want = (v5() ? 0.66 * regional : v4() ? 0.62 * regional : 0.42) * cfg.density() * (double) macro
                        * macro / (meanArea(weight) * scale);
                n = (int) want + (Hashing.unit(Hashing.combine(rh, 1)) < want - (int) want ? 1 : 0);
            } else {
                double scale = (double) macro * macro / (160.0 * 160.0);
                n = (int) Math.round(BASE_SELECTIONS * scale * cfg.density());
                n += Hashing.range(Hashing.combine(rh, 1), -3, 3);
            }
            int[] counts = new int[IslandType.COUNT];
            for (int i = 0; i < (v2() ? n : Math.max(1, n)); i++) {
                double roll = Hashing.unit(Hashing.combine(rh, 10 + i)) * regionTotal;
                for (IslandType type : order()) {
                    roll -= weight[type.ordinal()];
                    if (roll < 0) {
                        counts[type.ordinal()]++;
                        break;
                    }
                }
            }
            List<Box> placed = new ArrayList<>();
            int serial = 0;
            int firstMain = out.size();
            double bias = plan == null ? 0 : plan.smallBias();
            if (plan != null && plan.central()) {
                // A massive central mountain; the satellite pass then rings it with fragments.
                List<IslandType> big = new ArrayList<>();
                for (IslandType type : order()) {
                    if (weight[type.ordinal()] > 0 && type != IslandType.CLUSTER
                            && cfg.mix().of(type).maxWidth() >= 300) {
                        big.add(type);
                    }
                }
                if (!big.isEmpty()) {
                    IslandType type = big.get((int) (Hashing.unit(Hashing.combine(rh, 7)) * big.size()));
                    serial = placeSingle(type, Hashing.of(rh, 99, type.ordinal(), 0, 0), area, placed, out, cellX,
                            cellZ, region, serial, 0, 3);
                }
            }
            for (IslandType type : order()) {
                for (int k = 0; k < counts[type.ordinal()]; k++) {
                    long sh = Hashing.of(rh, 100, type.ordinal(), k, 0);
                    serial = type == IslandType.CLUSTER
                            ? placeCluster(sh, area, placed, out, cellX, cellZ, region, serial)
                            : placeSingle(type, sh, area, placed, out, cellX, cellZ, region, serial, bias, -1);
                }
            }
            if (plan != null) {
                serial = new Archipelago(this, cfg, dimension, area, cellX, cellZ, region, rh, plan, out, serial)
                        .run(firstMain);
            }
        }
        out.sort(Comparator.comparingInt(Island::index));
        return out.toArray(new Island[0]);
    }

    /** Average footprint of one selection under the given weights, used to size the number of selections. */
    private double meanArea(double[] weight) {
        double sum = 0;
        double total = 0;
        for (IslandType type : order()) {
            double w = weight[type.ordinal()];
            if (w <= 0) {
                continue;
            }
            TypeSettings t = cfg.mix().of(type);
            double wd = (t.minWidth() + t.maxWidth()) / 2.0;
            double ln = (t.minLength() + t.maxLength()) / 2.0;
            double fill = type == IslandType.CLUSTER ? 0.38 : type == IslandType.FRAGMENT ? 0.6
                    : type == IslandType.CRESCENT ? 0.45 : type == IslandType.FRACTURED ? 0.55
                    : type == IslandType.SKY_CALDERA || type == IslandType.BROKEN_HALO ? 0.34
                    : type == IslandType.CELESTIAL_CHAIN ? 0.26 : type == IslandType.NEEDLE_FOREST ? 0.36
                    : type == IslandType.SHATTERED_CONTINENT ? 0.46 : type == IslandType.FORKED_MESA ? 0.40
                    : type == IslandType.TWIN_RIFT ? 0.50 : 0.62;
            sum += w * wd * ln * fill;
            total += w;
        }
        return total <= 0 ? 1 : sum / total;
    }

    private int skewed(long h, int lo, int hi, double skew) {
        if (hi <= lo) {
            return lo;
        }
        return lo + (int) Math.round((hi - lo) * Math.pow(Hashing.unit(h), skew));
    }

    private int placeSingle(IslandType type, long sh, Box area, List<Box> placed, List<Island> out, int cellX,
                            int cellZ, int region, int serial, double bias, int forceClass) {
        TypeSettings t = cfg.mix().of(type);
        double shrink = 1.0;
        for (int attempt = 0; attempt < 36; attempt++) {
            long ah = Hashing.combine(sh, attempt);
            if (attempt > 0 && attempt % 12 == 0) {
                shrink *= 0.85;
            }
            int w;
            int l;
            if (type == IslandType.FRAGMENT) {
                int longMin = Math.max(t.minWidth(), t.minLength());
                int longMax = Math.max(t.maxWidth(), t.maxLength());
                int shortMax = Math.max(Math.min(t.minWidth(), t.minLength()),
                        Math.min(t.minWidth(), t.minLength()) + (longMax - longMin) / 3);
                int longSide = Math.max(longMin, (int) (skewed(Hashing.combine(ah, 1), (longMin + longMax) / 2, longMax, 1.0) * shrink));
                int shortSide = Math.min(longSide, skewed(Hashing.combine(ah, 2), Math.min(t.minWidth(), t.minLength()), shortMax, 1.0));
                boolean swap = (Hashing.combine(ah, 3) & 1) == 0;
                w = swap ? longSide : shortSide;
                l = swap ? shortSide : longSide;
                w = Math.max(t.minWidth(), Math.min(t.maxWidth(), w));
                l = Math.max(t.minLength(), Math.min(t.maxLength(), l));
            } else if (v4()) {
                double roll = Hashing.unit(Hashing.combine(ah, 11));
                if (v5()) {
                    roll = Math.pow(roll, 1.0 + bias);
                }
                double[] edges = v5() ? CLASS_EDGE_V5 : CLASS_EDGE;
                int cls = 0;
                while (cls < 4 && roll >= edges[cls]) {
                    cls++;
                }
                if (forceClass >= 0) {
                    cls = forceClass;
                }
                double q = CLASS_FROM[cls] + (CLASS_TO[cls] - CLASS_FROM[cls]) * Hashing.unit(Hashing.combine(ah, 12));
                double q2 = Math.max(0, Math.min(1, q + (Hashing.unit(Hashing.combine(ah, 13)) - 0.5) * 0.3));
                w = Math.max(t.minWidth(), (int) ((t.minWidth() + (t.maxWidth() - t.minWidth()) * q) * shrink));
                l = Math.max(t.minLength(), (int) ((t.minLength() + (t.maxLength() - t.minLength()) * q2) * shrink));
                if (rounded(type)) {
                    double ratio = 0.88 + 0.24 * Hashing.unit(Hashing.combine(ah, 14));
                    l = Math.max(t.minLength(), Math.min(t.maxLength(), (int) (w * ratio)));
                }
            } else {
                double skew = type == IslandType.ORGANIC ? 1.6 : type == IslandType.RUGGED ? 1.3 : 1.0;
                w = Math.max(t.minWidth(), (int) (skewed(Hashing.combine(ah, 1), t.minWidth(), t.maxWidth(), skew) * shrink));
                l = Math.max(t.minLength(), (int) (skewed(Hashing.combine(ah, 2), t.minLength(), t.maxLength(), skew) * shrink));
            }
            int head = v2() ? type.head(v3()) : 0;
            int th = skewed(Hashing.combine(ah, 4), t.minThickness(), t.maxThickness(), 1.0);
            th = Math.min(th, area.y1() - area.y0() - head);
            w = Math.min(w, area.x1() - area.x0());
            l = Math.min(l, area.z1() - area.z0());
            if (th < 4) {
                return serial;
            }
            int x0 = area.x0() + Hashing.range(Hashing.combine(ah, 5), 0, area.x1() - area.x0() - w);
            int z0 = area.z0() + Hashing.range(Hashing.combine(ah, 6), 0, area.z1() - area.z0() - l);
            int y0 = area.y0() + Hashing.range(Hashing.combine(ah, 7), 0, area.y1() - area.y0() - th - head);
            Box box = new Box(x0, y0, z0, x0 + w, y0 + th + head, z0 + l);
            int gh = attempt < 18 ? Hashing.range(Hashing.combine(ah, 8), cfg.minHGap(), cfg.maxHGap()) : cfg.minHGap();
            int gv = attempt < 18 ? Hashing.range(Hashing.combine(ah, 9), cfg.minVGap(), cfg.maxVGap()) : cfg.minVGap();
            if (free(box, placed, gh, gv)) {
                placed.add(box);
                out.add(island(sh, type, 0, cellX, cellZ, region, serial, box, head));
                return serial + 1;
            }
        }
        return serial;
    }

    /** Families built around a ring, a bowl or a round mass get a nearly square box. */
    private static boolean rounded(IslandType type) {
        return switch (type) {
            case SKY_CALDERA, BROKEN_HALO, MAGMA_CALDERA, HOLLOW_GEODE, SHATTERED_CONTINENT, TERRACED_HIGHLANDS,
                 BASALT_ORGAN -> true;
            default -> false;
        };
    }

    private boolean free(Box box, List<Box> placed, int gh, int gv) {
        for (Box other : placed) {
            if (box.conflicts(other, gh, gv)) {
                return false;
            }
        }
        return true;
    }

    Island island(long sh, IslandType type, long group, int cellX, int cellZ, int region, int serial, Box b,
                          int head) {
        long ih = Hashing.combine(sh, 5000 + serial);
        if (head > 0) {
            return surfaceIsland(ih, type, group, cellX, cellZ, region, serial, b, head);
        }
        float below = switch (type) {
            case MASSIVE -> 0.5f;
            case ORGANIC, CLUSTER -> 0.55f;
            default -> 0.6f;
        };
        // Share of islands that copy surface terrain; rugged and fragment islands lean towards stone.
        double surface = switch (type) {
            case MASSIVE -> 0.85;
            case ORGANIC -> 0.75;
            case CLUSTER -> 0.7;
            case FRAGMENT -> 0.5;
            default -> 0.4;
        };
        return new Island(Hashing.mix(ih), cellX, cellZ, region, serial, b.x0(), b.y0(), b.z0(), b.x1(), b.y1(), b.z1(),
                liftFor(ih, b.y0(), b.y1() - b.y0(), below, surface), type, group);
    }

    /** One substantial central island ringed by smaller ones at different heights and uneven distances. */
    private int placeClusterV2(long sh, Box area, List<Box> placed, List<Island> out, int cellX, int cellZ,
                               int region, int serial, TypeSettings t) {
        int head = IslandType.CLUSTER.head(v3());
        int spread = 14;
        for (int attempt = 0; attempt < 60; attempt++) {
            long ah = Hashing.combine(sh, attempt);
            double shrink = 1.0 - 0.35 * attempt / 60.0;
            int ew = Math.min(area.x1() - area.x0(), (int) (Hashing.range(Hashing.combine(ah, 1), t.minWidth(), t.maxWidth()) * shrink));
            int el = Math.min(area.z1() - area.z0(), (int) (Hashing.range(Hashing.combine(ah, 2), t.minLength(), t.maxLength()) * shrink));
            int ox = area.x0() + Hashing.range(Hashing.combine(ah, 3), 0, area.x1() - area.x0() - ew);
            int oz = area.z0() + Hashing.range(Hashing.combine(ah, 4), 0, area.z1() - area.z0() - el);
            int centreDepth = Hashing.range(Hashing.combine(ah, 5), (t.minThickness() + t.maxThickness()) / 2, t.maxThickness());
            int room = area.y1() - area.y0() - centreDepth - head - 2 * spread;
            if (room < 0) {
                continue;
            }
            int oy = area.y0() + spread + Hashing.range(Hashing.combine(ah, 6), 0, room);
            int cw = Math.max(32, (int) (ew * (0.40 + 0.15 * Hashing.unit(Hashing.combine(ah, 7)))));
            int cl = Math.max(32, (int) (el * (0.40 + 0.15 * Hashing.unit(Hashing.combine(ah, 8)))));
            int cx0 = ox + (ew - cw) / 2 + Hashing.range(Hashing.combine(ah, 9), -ew / 12, ew / 12);
            int cz0 = oz + (el - cl) / 2 + Hashing.range(Hashing.combine(ah, 10), -el / 12, el / 12);
            List<Box> members = new ArrayList<>();
            List<Integer> depths = new ArrayList<>();
            members.add(new Box(cx0, oy, cz0, cx0 + cw, oy + centreDepth + head, cz0 + cl));
            depths.add(centreDepth);
            int satellites = Hashing.range(Hashing.combine(ah, 11), 4, 7);
            for (int s = 0; s < satellites; s++) {
                for (int tries = 0; tries < 16; tries++) {
                    long th = Hashing.of(ah, 20, s, tries, 0);
                    int smin = v3() ? 24 : 18;
                    int smax = v3() ? 56 : 44;
                    int sw = Hashing.range(Hashing.combine(th, 1), smin, Math.max(smin + 2, Math.min(smax, cw * 3 / 4)));
                    int sl = Hashing.range(Hashing.combine(th, 2), smin, Math.max(smin + 2, Math.min(smax, cl * 3 / 4)));
                    int sdepth = Hashing.range(Hashing.combine(th, 3), Math.max(8, t.minThickness() * 2 / 3),
                            Math.max(10, t.maxThickness() * 3 / 4));
                    int sx = ox + Hashing.range(Hashing.combine(th, 4), 0, Math.max(0, ew - sw));
                    int sz = oz + Hashing.range(Hashing.combine(th, 5), 0, Math.max(0, el - sl));
                    int sy = oy + Hashing.range(Hashing.combine(th, 6), -spread, spread);
                    sy = Math.max(area.y0(), Math.min(sy, area.y1() - sdepth - head));
                    Box box = new Box(sx, sy, sz, sx + sw, sy + sdepth + head, sz + sl);
                    int gh = cfg.minHGap() + Hashing.range(Hashing.combine(th, 7), 0, 8);
                    if (free(box, members, gh, cfg.minVGap())) {
                        members.add(box);
                        depths.add(sdepth);
                        break;
                    }
                }
            }
            if (members.size() < 3) {
                continue;
            }
            Box bounds = members.get(0);
            for (Box m : members) {
                bounds = new Box(Math.min(bounds.x0(), m.x0()), Math.min(bounds.y0(), m.y0()),
                        Math.min(bounds.z0(), m.z0()), Math.max(bounds.x1(), m.x1()),
                        Math.max(bounds.y1(), m.y1()), Math.max(bounds.z1(), m.z1()));
            }
            if (bounds.x0() < area.x0() || bounds.z0() < area.z0() || bounds.x1() > area.x1()
                    || bounds.z1() > area.z1() || bounds.y0() < area.y0() || bounds.y1() > area.y1()) {
                continue;
            }
            int gh = attempt < 25 ? Hashing.range(Hashing.combine(ah, 12), cfg.minHGap(), cfg.maxHGap()) : cfg.minHGap();
            int gv = attempt < 25 ? Hashing.range(Hashing.combine(ah, 13), cfg.minVGap(), cfg.maxVGap()) : cfg.minVGap();
            if (!free(bounds, placed, gh, gv)) {
                continue;
            }
            long group = Hashing.mix(ah);
            for (Box m : members) {
                out.add(island(Hashing.combine(sh, serial), IslandType.CLUSTER, group, cellX, cellZ, region, serial,
                        m, head));
                serial++;
            }
            placed.add(bounds);
            return serial;
        }
        return serial;
    }

    /** Islands of the v2 layout copy the real surface; the lift puts a typical vanilla surface at the island's top. */
    private Island surfaceIsland(long ih, IslandType type, long group, int cellX, int cellZ, int region, int serial,
                                 Box b, int head) {
        int top = b.y1() - head;
        long h = Hashing.combine(ih, 77);
        boolean surface = true;
        int anchor;
        switch (dimension) {
            case "minecraft:overworld" -> {
                surface = Hashing.unit(h) < 0.97;
                anchor = Hashing.range(Hashing.combine(h, 1), 62, 72);
            }
            case "minecraft:the_nether" -> anchor = Hashing.range(Hashing.combine(h, 2), 50, 78);
            default -> anchor = Hashing.range(Hashing.combine(h, 3), 56, 72);
        }
        int lift = surface ? top - anchor : liftFor(ih, b.y0(), top - b.y0(), 0.55f, 0.0);
        return new Island(Hashing.mix(ih), cellX, cellZ, region, serial, b.x0(), b.y0(), b.z0(), b.x1(), top, b.z1(),
                lift, type, group, surface, surface ? head : 0);
    }

    /** A central island with smaller satellites around it, at slightly different heights. */
    private int placeCluster(long sh, Box area, List<Box> placed, List<Island> out, int cellX, int cellZ,
                             int region, int serial) {
        TypeSettings t = cfg.mix().of(IslandType.CLUSTER);
        if (v2()) {
            return placeClusterV2(sh, area, placed, out, cellX, cellZ, region, serial, t);
        }
        for (int attempt = 0; attempt < 70; attempt++) {
            long ah = Hashing.combine(sh, attempt);
            double shrink = 1.0 - 0.3 * attempt / 70.0;
            int ew = Math.min(area.x1() - area.x0(), (int) (Hashing.range(Hashing.combine(ah, 1), t.minWidth(), t.maxWidth()) * shrink));
            int el = Math.min(area.z1() - area.z0(), (int) (Hashing.range(Hashing.combine(ah, 2), t.minLength(), t.maxLength()) * shrink));
            int ox = area.x0() + Hashing.range(Hashing.combine(ah, 3), 0, area.x1() - area.x0() - ew);
            int oz = area.z0() + Hashing.range(Hashing.combine(ah, 4), 0, area.z1() - area.z0() - el);
            int spread = 14;
            int centreThick = Math.min(t.maxThickness(), Hashing.range(Hashing.combine(ah, 5),
                    (t.minThickness() + t.maxThickness()) / 2, t.maxThickness()));
            int oy = area.y0() + spread + Hashing.range(Hashing.combine(ah, 6), 0,
                    Math.max(0, area.y1() - area.y0() - centreThick - 2 * spread));
            List<Box> members = new ArrayList<>();
            int cw = Math.max(t.minWidth() / 3, Math.min(ew / 2, Hashing.range(Hashing.combine(ah, 7), 18, 32)));
            int cl = Math.max(t.minLength() / 3, Math.min(el / 2, Hashing.range(Hashing.combine(ah, 8), 18, 32)));
            int cx0 = ox + (ew - cw) / 2 + Hashing.range(Hashing.combine(ah, 9), -ew / 8, ew / 8);
            int cz0 = oz + (el - cl) / 2 + Hashing.range(Hashing.combine(ah, 10), -el / 8, el / 8);
            members.add(new Box(cx0, oy, cz0, cx0 + cw, oy + centreThick, cz0 + cl));
            int satellites = Hashing.range(Hashing.combine(ah, 11), 3, 6);
            for (int s = 0; s < satellites; s++) {
                for (int tries = 0; tries < 14; tries++) {
                    long th = Hashing.of(ah, 20, s, tries, 0);
                    int sw = Hashing.range(Hashing.combine(th, 1), 6, 18);
                    int sl = Hashing.range(Hashing.combine(th, 2), 6, 18);
                    int sthick = Hashing.range(Hashing.combine(th, 3), t.minThickness(),
                            Math.max(t.minThickness(), t.maxThickness() * 3 / 4));
                    int sx = ox + Hashing.range(Hashing.combine(th, 4), 0, Math.max(0, ew - sw));
                    int sz = oz + Hashing.range(Hashing.combine(th, 5), 0, Math.max(0, el - sl));
                    int sy = oy + Hashing.range(Hashing.combine(th, 6), -spread, spread);
                    sy = Math.max(area.y0(), Math.min(sy, area.y1() - sthick));
                    Box box = new Box(sx, sy, sz, sx + sw, sy + sthick, sz + sl);
                    int gh = cfg.minHGap() + Hashing.range(Hashing.combine(th, 7), 0, 4);
                    if (free(box, members, gh, cfg.minVGap())) {
                        members.add(box);
                        break;
                    }
                }
            }
            Box bounds = members.get(0);
            for (Box m : members) {
                bounds = new Box(Math.min(bounds.x0(), m.x0()), Math.min(bounds.y0(), m.y0()),
                        Math.min(bounds.z0(), m.z0()), Math.max(bounds.x1(), m.x1()),
                        Math.max(bounds.y1(), m.y1()), Math.max(bounds.z1(), m.z1()));
            }
            if (bounds.x0() < area.x0() || bounds.z0() < area.z0() || bounds.x1() > area.x1()
                    || bounds.z1() > area.z1() || bounds.y0() < area.y0() || bounds.y1() > area.y1()) {
                continue;
            }
            int gh = attempt < 25 ? Hashing.range(Hashing.combine(ah, 12), cfg.minHGap(), cfg.maxHGap()) : cfg.minHGap();
            int gv = attempt < 25 ? Hashing.range(Hashing.combine(ah, 13), cfg.minVGap(), cfg.maxVGap()) : cfg.minVGap();
            if (!free(bounds, placed, gh, gv)) {
                continue;
            }
            long group = Hashing.mix(ah);
            for (Box m : members) {
                out.add(island(Hashing.combine(sh, serial), IslandType.CLUSTER, group, cellX, cellZ, region, serial, m,
                        v2() ? IslandType.CLUSTER.head(v3()) : 0));
                serial++;
            }
            placed.add(bounds);
            return serial;
        }
        return serial;
    }

    /**
     * Picks which original terrain fills an island. Slots inside the dimension's natural terrain stay in
     * place; higher slots borrow a band of original terrain so every elevation can hold real terrain.
     * Returns destination minus source Y.
     */
    private int liftFor(long ih, int bottom, int thickness, float below, double surface) {
        long h = Hashing.combine(ih, 77);
        double kind = Hashing.unit(h);
        int src;
        switch (dimension) {
            case "minecraft:overworld" -> {
                if (bottom + thickness <= 56) {
                    return 0;
                }
                if (kind < surface) {
                    int anchor = Hashing.range(Hashing.combine(h, 1), 60, 76);
                    src = anchor - Math.round(thickness * below);
                } else if (kind < surface + (1 - surface) * 0.6) {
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
            if (island.minY() - island.lift() <= y && y < island.top() - island.lift()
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
            if (island.minY() - island.lift() <= y1 && island.top() - island.lift() > y0) {
                return true;
            }
        }
        return false;
    }

    public Island islandAt(int x, int y, int z) {
        int[] r = new int[4];
        for (Island island : inArea(x, z, x, z)) {
            int n = ranges(island, x, z, r);
            for (int i = 0; i < n; i++) {
                if (y >= r[2 * i] && y < r[2 * i + 1]) {
                    return island;
                }
            }
        }
        return null;
    }

    private IslandShape shape(Island island) {
        IslandShape s = shapes.get(island.id());
        if (s == null) {
            if (shapes.size() > CACHE_LIMIT) {
                shapes.clear();
            }
            s = new IslandShape(island, v3());
            shapes.put(island.id(), s);
        }
        return s;
    }

    /** Kept [lo, hi) pairs of one island in column (x, z), written to out; returns the pair count. */
    int ranges(Island island, int x, int z, int[] out) {
        if (island.type() != IslandType.LEGACY) {
            return shape(island).ranges(x, z, out);
        }
        // Old layouts have always dropped islands whose bottom is below y 0; kept so existing worlds stay identical.
        int lo = legacyBottom(island, x, z);
        if (lo < 0) {
            return 0;
        }
        out[0] = lo;
        out[1] = island.maxY();
        return 1;
    }

    public boolean solid(int x, int y, int z) {
        return islandAt(x, y, z) != null;
    }

    /**
     * Lowest kept Y of the island in column (x, z), or CUT when the column is cut away.
     * The top always stays at the island's maximum so the original surface is preserved.
     */
    public int columnBottom(Island island, int x, int z) {
        int[] r = new int[4];
        return ranges(island, x, z, r) == 0 ? CUT : r[0];
    }

    private int legacyBottom(Island island, int x, int z) {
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
        return IslandShape.noise(salt, x, z, scale);
    }

    /** True when some island keeps at least a block in column (x, z). */
    public boolean footprint(int x, int z) {
        int[] r = new int[4];
        for (Island island : inArea(x, z, x, z)) {
            if (ranges(island, x, z, r) > 0) {
                return true;
            }
        }
        return false;
    }

    /** Footprint of the chunk plus a border of margin columns, row by row, (16 + 2 * margin) wide. */
    public boolean[] footprintGrid(int chunkX, int chunkZ, int margin) {
        int size = 16 + 2 * margin;
        boolean[] out = new boolean[size * size];
        int x0 = (chunkX << 4) - margin;
        int z0 = (chunkZ << 4) - margin;
        int[] r = new int[4];
        for (Island island : inArea(x0, z0, x0 + size - 1, z0 + size - 1)) {
            for (int gz = 0; gz < size; gz++) {
                for (int gx = 0; gx < size; gx++) {
                    if (!out[gz * size + gx] && ranges(island, x0 + gx, z0 + gz, r) > 0) {
                        out[gz * size + gx] = true;
                    }
                }
            }
        }
        return out;
    }

    /** Per-column kept ranges for one chunk: pairs of [lo, hi) sorted by Y. */
    public static final class ColumnRanges {
        public final int[] counts = new int[256];
        public final int[] data;
        private final int stride;
        private final Landform[] owners;

        public ColumnRanges(int maxPerColumn) {
            this.stride = maxPerColumn * 4;
            this.data = new int[256 * stride];
            this.owners = new Landform[256 * maxPerColumn];
        }

        /** Surface shape of the island that owns range i of the column; null for plain bands. */
        public Landform owner(int column, int i) {
            return owners[column * (stride / 4) + i];
        }

        /** Most ranges one column can hold. */
        public int slots() {
            return stride / 4;
        }

        public int count(int column) {
            return counts[column];
        }

        public int lo(int column, int i) {
            return data[column * stride + i * 4];
        }

        public int hi(int column, int i) {
            return data[column * stride + i * 4 + 1];
        }

        public int lift(int column, int i) {
            return data[column * stride + i * 4 + 2];
        }

        /** Zero for plain bands; otherwise bit 0 marks the top range of a surface island and bits 8 and up hold its headroom. */
        public int flag(int column, int i) {
            return data[column * stride + i * 4 + 3];
        }

        public void set(int column, int i, int lo, int hi, int lift) {
            int base = column * stride + i * 4;
            data[base] = lo;
            data[base + 1] = hi;
            data[base + 2] = lift;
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

        void add(int column, int lo, int hi, int lift, int flag, Landform owner) {
            int n = counts[column]++;
            owners[column * (stride / 4) + n] = owner;
            int base = column * stride + n * 4;
            data[base] = lo;
            data[base + 1] = hi;
            data[base + 2] = lift;
            data[base + 3] = flag;
        }
    }

    public ColumnRanges columns(int chunkX, int chunkZ) {
        ColumnRanges out = new ColumnRanges(maxIslandsPerColumn());
        int bx = chunkX << 4;
        int bz = chunkZ << 4;
        int[] r = new int[4];
        for (Island island : inArea(bx, bz, bx + 15, bz + 15)) {
            for (int lx = 0; lx < 16; lx++) {
                for (int lz = 0; lz < 16; lz++) {
                    int n = ranges(island, bx + lx, bz + lz, r);
                    for (int i = 0; i < n; i++) {
                        int flag = island.head() > 0 ? island.head() << 8 | (i == n - 1 ? 1 : 0) : 0;
                        out.add(lz << 4 | lx, r[2 * i], r[2 * i + 1], island.lift(), flag,
                                island.type() == IslandType.LEGACY ? null : shape(island));
                    }
                }
            }
        }
        return out;
    }
}
