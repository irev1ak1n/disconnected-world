package dev.disconnected.core;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Layout version 5: fills the space around the large islands of one layout cell and vertical region with
 * micro islands, small islands and stepping-stone chains. Everything is a pure function of the cell's hash.
 *
 * Distances are measured between real terrain edges: each large island gets a coarse raster of the columns
 * its shape actually keeps, and every new island must keep its gap to that raster, not to the bounding box.
 */
final class Archipelago {
    private static final int RES = 6;

    /** How one region is organised: how crowded, how small, how far chains reach. */
    record Plan(String name, double main, double smallBias, double sat, int k, int reach, int maxDy,
                boolean broken, boolean central) {
        static Plan of(long rh, double clustering) {
            double c = Math.max(0, Math.min(3, clustering));
            double archipelago = 0.22 * c;
            double central = 0.12 * c;
            double chain = 0.14 * c;
            double broken = 0.10 * c;
            double open = 0.12;
            double total = archipelago + central + chain + broken + open;
            double scale = total > 0.92 ? 0.92 / total : 1.0;
            double r = Hashing.unit(Hashing.combine(rh, 6));
            r -= archipelago * scale;
            if (r < 0) {
                return new Plan("archipelago", 1.05, 1.2, 1.7, 3, 160, 36, false, false);
            }
            r -= central * scale;
            if (r < 0) {
                return new Plan("central", 0.65, 0.0, 2.3, 2, 140, 40, false, true);
            }
            r -= chain * scale;
            if (r < 0) {
                return new Plan("chain", 0.85, 0.3, 1.1, 3, 260, 60, false, false);
            }
            r -= broken * scale;
            if (r < 0) {
                return new Plan("broken", 0.95, 0.4, 1.5, 2, 150, 36, true, false);
            }
            r -= open * scale;
            if (r < 0) {
                return new Plan("open", 0.8, 0.0, 0.7, 2, 120, 30, false, false);
            }
            return new Plan("normal", 1.0, 0.25, 1.0, 2, 150, 36, false, false);
        }
    }

    private record Rect(int x0, int z0, int x1, int z1) {
        Rect grow(int g) {
            return new Rect(x0 - g, z0 - g, x1 + g, z1 + g);
        }

        boolean hits(Rect o) {
            return x0 < o.x1 && o.x0 < x1 && z0 < o.z1 && o.z0 < z1;
        }

        double gap(Rect o) {
            double dx = Math.max(0, Math.max(o.x0 - x1, x0 - o.x1));
            double dz = Math.max(0, Math.max(o.z0 - z1, z0 - o.z1));
            return Math.sqrt(dx * dx + dz * dz);
        }
    }

    /** A large island with a raster of the columns it really occupies. */
    private final class Foot {
        final Island island;
        final Rect box;
        final int lowY;
        final int highY;
        final int nx;
        final int nz;
        final boolean[] solid;
        int[] edge;

        Foot(Island island) {
            this.island = island;
            this.box = new Rect(island.minX(), island.minZ(), island.maxX(), island.maxZ());
            this.lowY = island.minY();
            this.highY = island.top();
            this.nx = (island.width() + RES - 1) / RES;
            this.nz = (island.length() + RES - 1) / RES;
            this.solid = new boolean[nx * nz];
            int[] r = new int[4];
            int[][] probe = {{3, 3}, {1, 4}, {5, 2}};
            for (int j = 0; j < nz; j++) {
                for (int i = 0; i < nx; i++) {
                    for (int[] p : probe) {
                        int x = Math.min(island.maxX() - 1, island.minX() + i * RES + p[0]);
                        int z = Math.min(island.maxZ() - 1, island.minZ() + j * RES + p[1]);
                        if (field.ranges(island, x, z, r) > 0) {
                            solid[j * nx + i] = true;
                            break;
                        }
                    }
                }
            }
        }

        boolean hits(Rect q) {
            int i0 = Math.max(0, Math.floorDiv(q.x0 - box.x0, RES));
            int i1 = Math.min(nx - 1, Math.floorDiv(q.x1 - 1 - box.x0, RES));
            int j0 = Math.max(0, Math.floorDiv(q.z0 - box.z0, RES));
            int j1 = Math.min(nz - 1, Math.floorDiv(q.z1 - 1 - box.z0, RES));
            for (int j = j0; j <= j1; j++) {
                for (int i = i0; i <= i1; i++) {
                    if (solid[j * nx + i]) {
                        return true;
                    }
                }
            }
            return false;
        }

        /** Boundary cells as x, z pairs of block coordinates (cell centres). */
        int[] edge() {
            if (edge == null) {
                List<int[]> cells = new ArrayList<>();
                for (int j = 0; j < nz; j++) {
                    for (int i = 0; i < nx; i++) {
                        if (!solid[j * nx + i]) {
                            continue;
                        }
                        boolean open = i == 0 || j == 0 || i == nx - 1 || j == nz - 1
                                || !solid[j * nx + i - 1] || !solid[j * nx + i + 1]
                                || !solid[(j - 1) * nx + i] || !solid[(j + 1) * nx + i];
                        if (open) {
                            cells.add(new int[]{box.x0 + i * RES + RES / 2, box.z0 + j * RES + RES / 2});
                        }
                    }
                }
                int step = Math.max(1, cells.size() / 260);
                int n = (cells.size() + step - 1) / step;
                edge = new int[n * 2];
                for (int k = 0; k < n; k++) {
                    edge[2 * k] = cells.get(k * step)[0];
                    edge[2 * k + 1] = cells.get(k * step)[1];
                }
            }
            return edge;
        }
    }

    /** A micro, small or medium island placed by this pass; its footprint is its box pulled in a little. */
    private record Sat(Island island, Rect rect, int lowY, int highY) {
    }

    private final IslandField field;
    private final IslandConfig cfg;
    private final Mix mix;
    private final String dimension;
    private final IslandField.Box area;
    private final int cellX;
    private final int cellZ;
    private final int region;
    private final long rh;
    private final Plan plan;
    private final List<Island> out;
    private final List<Foot> mains = new ArrayList<>();
    private final List<Sat> sats = new ArrayList<>();
    private final double micro;
    private final double spacing;
    private int serial;

    Archipelago(IslandField field, IslandConfig cfg, String dimension, IslandField.Box area, int cellX, int cellZ,
                int region, long rh, Plan plan, List<Island> out, int serial) {
        this.field = field;
        this.cfg = cfg;
        this.mix = cfg.mix();
        this.dimension = dimension;
        this.area = area;
        this.cellX = cellX;
        this.cellZ = cellZ;
        this.region = region;
        this.rh = rh;
        this.plan = plan;
        this.out = out;
        this.serial = serial;
        TypeSettings m = mix.of(IslandType.MICRO);
        this.micro = m.enabled() ? mix.microFrequency() : 0;
        this.spacing = mix.traversalSpacing();
    }

    /** Adds satellites and chains around the islands out[firstMain..]; returns the next free serial. */
    int run(int firstMain) {
        if (micro <= 0) {
            return serial;
        }
        for (int i = firstMain; i < out.size(); i++) {
            mains.add(new Foot(out.get(i)));
        }
        if (mains.isEmpty()) {
            return serial;
        }
        satellites();
        chains();
        return serial;
    }

    // Satellites

    private static double clamp(double v, double lo, double hi) {
        return Math.max(lo, Math.min(hi, v));
    }

    private double unit(long h, int salt) {
        return Hashing.unit(Hashing.combine(h, salt));
    }

    private boolean nearOrigin(Island island) {
        long cx = (island.minX() + island.maxX()) / 2;
        long cz = (island.minZ() + island.maxZ()) / 2;
        return dimension.equals("minecraft:overworld") && cx * cx + cz * cz < 650L * 650L;
    }

    private void satellites() {
        for (int m = 0; m < mains.size(); m++) {
            Foot parent = mains.get(m);
            Island is = parent.island;
            double size = Math.sqrt((double) is.width() * is.length());
            if (size < 28) {
                continue;
            }
            long ph = Hashing.of(rh, 3100, m, 0, 0);
            double want = clamp(size / 36.0, 0.8, 8) * plan.sat() * micro * (0.7 + 0.6 * unit(ph, 1));
            if (nearOrigin(is)) {
                want *= 1.7;
            }
            int n = (int) want + (unit(ph, 2) < want - (int) want ? 1 : 0);
            int firstSat = sats.size();
            for (int k = 0; k < n; k++) {
                long sh = Hashing.of(ph, 10, k, 0, 0);
                double roll = unit(sh, 1);
                int cls = roll < 0.50 ? 0 : roll < 0.84 ? 1 : 2;
                if (cls == 2 && size < 110) {
                    cls = 1;
                }
                around(parent, null, cls, sh);
            }
            // Second generation: a few satellites get their own neighbours, which makes short trails.
            int end = sats.size();
            for (int s = firstSat; s < end; s++) {
                Sat child = sats.get(s);
                long gh = Hashing.of(ph, 20, s, 0, 0);
                if (unit(gh, 1) < 0.42 * Math.min(1.5, micro)) {
                    int extra = 1 + (unit(gh, 2) < 0.35 ? 1 : 0);
                    for (int k = 0; k < extra; k++) {
                        around(null, child, unit(gh, 3 + k) < 0.7 ? 0 : 1, Hashing.of(gh, 30, k, 0, 0));
                    }
                }
            }
        }
    }

    private int[] gapRange(int cls) {
        double lo = cls == 0 ? 2 : cls == 1 ? 5 : 10;
        double hi = cls == 0 ? 6 : cls == 1 ? 12 : 25;
        return new int[]{(int) Math.max(2, Math.round(lo * spacing)), (int) Math.max(3, Math.round(hi * spacing))};
    }

    /** Width and length in blocks for a size class, clamped to the micro settings. */
    private int[] sizeFor(int cls, long h) {
        TypeSettings t = mix.of(cls == 2 ? IslandType.ORGANIC : IslandType.MICRO);
        int lo;
        int hi;
        if (cls == 0) {
            lo = Math.max(6, t.minWidth());
            hi = Math.min(15, t.maxWidth());
        } else if (cls == 1) {
            lo = Math.max(16, t.minWidth());
            hi = Math.min(40, t.maxWidth());
        } else {
            lo = Math.max(40, t.minWidth());
            hi = Math.min(100, t.maxWidth());
        }
        if (hi < lo) {
            hi = lo;
        }
        double q = Math.pow(unit(h, 41), 1.25);
        int w = lo + (int) Math.round((hi - lo) * q);
        double ratio = 0.72 + 0.56 * unit(h, 42);
        int l = (int) clamp(Math.round(w * ratio), Math.max(5, lo * 0.8), Math.max(hi * 1.15, lo));
        if (unit(h, 43) < 0.5) {
            return new int[]{w, l};
        }
        return new int[]{l, w};
    }

    private int thicknessFor(int cls, int w, int l, long h) {
        if (cls == 2) {
            TypeSettings t = mix.of(IslandType.ORGANIC);
            return (int) (t.minThickness() + (t.maxThickness() - t.minThickness()) * Math.pow(unit(h, 51), 1.6));
        }
        TypeSettings t = mix.of(IslandType.MICRO);
        int th = (int) Math.round(4 + 0.45 * Math.min(w, l) + 3 * unit(h, 52));
        return Math.max(t.minThickness(), Math.min(t.maxThickness(), th));
    }

    private int headFor(int cls) {
        return cls == 2 ? IslandType.ORGANIC.head(true) : IslandType.MICRO.head(true);
    }

    private Rect footprint(int cx, int cz, int w, int l) {
        return new Rect(cx - w / 2, cz - l / 2, cx - w / 2 + w, cz - l / 2 + l);
    }

    /** The part of a box a small island really covers. */
    private static Rect inner(Rect r) {
        int dx = Math.max(1, (r.x1 - r.x0) / 10);
        int dz = Math.max(1, (r.z1 - r.z0) / 10);
        return new Rect(r.x0 + dx, r.z0 + dz, r.x1 - dx, r.z1 - dz);
    }

    private static boolean vertOk(int y0, int y1, int otherLow, int otherHigh) {
        // Well above the other island, or far enough below that nobody stands under its overhang.
        return y0 >= otherHigh + 6 || y1 + 36 <= otherLow;
    }

    private boolean placeable(Rect r, int y0, int y1, int gmin) {
        if (r.x0 < area.x0() || r.z0 < area.z0() || r.x1 > area.x1() || r.z1 > area.z1() || y0 < area.y0()
                || y1 > area.y1()) {
            return false;
        }
        Rect g = r.grow(gmin);
        for (Foot m : mains) {
            if (m.box.hits(g) && !vertOk(y0, y1, m.lowY, m.highY) && m.hits(g)) {
                return false;
            }
        }
        Rect core = inner(r).grow(gmin);
        for (Sat s : sats) {
            if (s.rect.hits(core) && !vertOk(y0, y1, s.lowY, s.highY)) {
                return false;
            }
        }
        return true;
    }

    private int surfaceDelta(long h) {
        double r = unit(h, 61);
        if (r < 0.10) {
            int mag = 5 + (int) (unit(h, 62) * 10);
            return unit(h, 63) < 0.5 ? -mag : mag;
        }
        return (int) Math.round((unit(h, 64) + unit(h, 65) - 1.0) * 4.0);
    }

    private Sat add(long sh, int cls, Rect r, int surface, int th) {
        int head = headFor(cls);
        IslandType type = cls == 2 ? IslandType.ORGANIC : IslandType.MICRO;
        int y0 = surface - th;
        IslandField.Box box = new IslandField.Box(r.x0, y0, r.z0, r.x1, surface + head, r.z1);
        Island island = field.island(sh, type, 0, cellX, cellZ, region, serial++, box, head);
        out.add(island);
        Sat sat = new Sat(island, inner(r), y0, surface + head);
        sats.add(sat);
        return sat;
    }

    /** Tries to place one island of the class next to a large parent or next to another satellite. */
    private Sat around(Foot parent, Sat parentSat, int cls, long sh) {
        if (cls == 2 && !mix.of(IslandType.ORGANIC).enabled()) {
            cls = 1;
        }
        int[] gaps = gapRange(cls);
        int parentSurface = parent != null ? parent.island.maxY() : parentSat.island.maxY();
        Rect pbox = parent != null ? parent.box : parentSat.rect;
        for (int attempt = 0; attempt < 30; attempt++) {
            long ah = Hashing.combine(sh, attempt);
            int[] size = sizeFor(cls, ah);
            int w = size[0];
            int l = size[1];
            int th = thicknessFor(cls, w, l, ah);
            int cx;
            int cz;
            int reach = gaps[1] + Math.max(w, l);
            if (parent != null && unit(ah, 1) < 0.6) {
                // Walk along the box outline and step in or out; the footprint sits a little inside the box.
                int pw = pbox.x1 - pbox.x0;
                int pl = pbox.z1 - pbox.z0;
                double t = unit(ah, 2) * 2 * (pw + pl);
                double inset = (unit(ah, 3) * 0.28 - 0.05) * Math.min(pw, pl) * 0.5;
                if (t < pw) {
                    cx = (int) (pbox.x0 + t);
                    cz = (int) (pbox.z0 + inset - (unit(ah, 4) * reach));
                } else if (t < pw + pl) {
                    cx = (int) (pbox.x1 - inset + (unit(ah, 4) * reach));
                    cz = (int) (pbox.z0 + (t - pw));
                } else if (t < 2 * pw + pl) {
                    cx = (int) (pbox.x1 - (t - pw - pl));
                    cz = (int) (pbox.z1 - inset + (unit(ah, 4) * reach));
                } else {
                    cx = (int) (pbox.x0 + inset - (unit(ah, 4) * reach));
                    cz = (int) (pbox.z1 - (t - 2 * pw - pl));
                }
            } else {
                int m = gaps[1] + Math.max(w, l);
                cx = pbox.x0 - m + (int) (unit(ah, 5) * (pbox.x1 - pbox.x0 + 2 * m));
                cz = pbox.z0 - m + (int) (unit(ah, 6) * (pbox.z1 - pbox.z0 + 2 * m));
            }
            Rect r = footprint(cx, cz, w, l);
            boolean near = parent != null ? parent.hits(r.grow(gaps[1] + RES))
                    : inner(r).gap(parentSat.rect) <= gaps[1] + 2;
            if (!near) {
                continue;
            }
            int head = headFor(cls);
            int surface = parentSurface + surfaceDelta(ah);
            if (!placeable(r, surface - th, surface + head, gaps[0])) {
                continue;
            }
            if (parentSat != null && inner(r).gap(parentSat.rect) < gaps[0]) {
                continue;
            }
            return add(Hashing.of(rh, 900, serial, 0, 0), cls, r, surface, th);
        }
        return null;
    }

    // Chains

    private void chains() {
        Set<Long> done = new HashSet<>();
        for (int i = 0; i < mains.size(); i++) {
            Foot a = mains.get(i);
            long ah = Hashing.of(rh, 4100, i, 0, 0);
            int k = plan.k() + (unit(ah, 1) < 0.35 ? 1 : 0);
            if (nearOrigin(a.island)) {
                k++;
            }
            List<int[]> order = new ArrayList<>();
            for (int j = 0; j < mains.size(); j++) {
                if (j == i) {
                    continue;
                }
                Foot b = mains.get(j);
                double gap = a.box.gap(b.box);
                if (gap <= plan.reach() && Math.abs(a.island.maxY() - b.island.maxY()) <= plan.maxDy()) {
                    order.add(new int[]{j, (int) gap});
                }
            }
            order.sort((p, q) -> Integer.compare(p[1], q[1]));
            int made = 0;
            for (int n = 0; n < order.size() && made < k && n < k + 3; n++) {
                int j = order.get(n)[0];
                long key = (long) Math.min(i, j) * 100000L + Math.max(i, j);
                if (!done.add(key)) {
                    continue;
                }
                if (chain(a, mains.get(j), Hashing.of(rh, 4200, (int) key, 0, 0))) {
                    made++;
                }
            }
        }
    }

    /** Closest pair of boundary cells: ax, az, bx, bz, distance. */
    private double[] closest(Foot a, Foot b) {
        int[] ea = a.edge();
        int[] eb = b.edge();
        double best = Double.MAX_VALUE;
        double[] r = null;
        for (int i = 0; i < ea.length; i += 2) {
            for (int j = 0; j < eb.length; j += 2) {
                double dx = eb[j] - ea[i];
                double dz = eb[j + 1] - ea[i + 1];
                double d = dx * dx + dz * dz;
                if (d < best) {
                    best = d;
                    r = new double[]{ea[i], ea[i + 1], eb[j], eb[j + 1], 0};
                }
            }
        }
        if (r != null) {
            r[4] = Math.sqrt(best);
        }
        return r;
    }

    private boolean chain(Foot a, Foot b, long h) {
        double[] c = closest(a, b);
        if (c == null) {
            return false;
        }
        // The cells are about half a cell inside each edge.
        double dist = c[4] - RES;
        int dy = b.island.maxY() - a.island.maxY();
        if (dist < 3 || (dist <= 7 && Math.abs(dy) <= 3)) {
            return false;
        }
        double gapAvg = clamp(4.3 * spacing, 2.5, 8);
        int byDistance = (int) Math.max(0, Math.round((dist - gapAvg) / (10 + gapAvg)));
        int byHeight = Math.max(0, (int) Math.ceil(Math.abs(dy) / 2.2) - 1);
        int n = Math.max(byDistance, byHeight);
        if (n == 0 && dist > 7.5) {
            n = 1;
        }
        if (n == 0) {
            return false;
        }
        if (n > 18) {
            return false;
        }
        int sizeStart = sats.size();
        int outStart = out.size();
        int serialStart = serial;
        for (int side = 0; side < 2; side++) {
            if (stones(a, b, c, dist, dy, n, h, side == 0 ? 1 : -1, gapAvg)) {
                return true;
            }
            while (sats.size() > sizeStart) {
                sats.remove(sats.size() - 1);
            }
            while (out.size() > outStart) {
                out.remove(out.size() - 1);
            }
            serial = serialStart;
        }
        return false;
    }

    private boolean stones(Foot a, Foot b, double[] c, double dist, int dy, int n, long h, int sign, double gapAvg) {
        double dx = c[2] - c[0];
        double dz = c[3] - c[1];
        double len = Math.sqrt(dx * dx + dz * dz);
        if (len < 1) {
            return false;
        }
        double ux = dx / len;
        double uz = dz / len;
        double nx = -uz * sign;
        double nz = ux * sign;
        double proj = (Math.abs(ux) + Math.abs(uz)) * 0.9;
        int[] sx = new int[n];
        int[] sz = new int[n];
        double sum = 0;
        for (int i = 0; i < n; i++) {
            long sh = Hashing.of(h, 70, i, 0, 0);
            int w = 7 + (int) (unit(sh, 1) * 8);
            if (unit(sh, 2) < 0.14) {
                w += 6 + (int) (unit(sh, 3) * 6);
            }
            sx[i] = w;
            sz[i] = Math.max(6, w + (int) Math.round((unit(sh, 4) - 0.5) * 6));
            sum += w * proj;
        }
        // Fit the stones to the distance; when there is not enough room the path bends to get longer.
        double need = sum + (n + 1) * gapAvg;
        double bulge = 0;
        double pathLen = dist;
        if (need > dist) {
            bulge = dist * Math.sqrt(0.375 * (need / dist - 1));
            if (bulge > 0.65 * dist) {
                return false;
            }
            pathLen = need;
        } else if (sum + (n + 1) * 7.0 < dist) {
            double grow = (dist - (n + 1) * gapAvg) / Math.max(1, sum);
            grow = Math.min(grow, 1.7);
            for (int i = 0; i < n; i++) {
                sx[i] = (int) Math.round(sx[i] * grow);
                sz[i] = (int) Math.round(sz[i] * grow);
            }
            sum *= grow;
        }
        double wiggle = (unit(h, 80) - 0.5) * 0.18 * dist;
        double free = pathLen - sum;
        double gap = free / (n + 1);
        if (gap < 2.2) {
            return false;
        }
        double[] cum = new double[n];
        double s = 0;
        for (int i = 0; i < n; i++) {
            double ext = sx[i] * proj;
            cum[i] = s + gap + ext / 2;
            s += gap + ext;
        }
        // Arc length of the bent path, so stones are evenly spaced along it.
        double[] table = new double[65];
        double px = 0;
        double pz = 0;
        for (int i = 1; i <= 64; i++) {
            double t = i / 64.0;
            double off = 4 * bulge * t * (1 - t);
            double qx = t * dist;
            double qz = off;
            table[i] = table[i - 1] + Math.hypot(qx - px, qz - pz);
            px = qx;
            pz = qz;
        }
        double total = table[64];
        int prevSurface = a.island.maxY();
        for (int i = 0; i < n; i++) {
            double target = cum[i] / pathLen * total;
            int idx = 1;
            while (idx < 64 && table[idx] < target) {
                idx++;
            }
            double span = Math.max(1e-6, table[idx] - table[idx - 1]);
            double t = (idx - 1 + (target - table[idx - 1]) / span) / 64.0;
            double along = t * dist;
            double lateral = 4 * bulge * t * (1 - t) + wiggle * Math.sin(Math.PI * t);
            int cx = (int) Math.round(c[0] + ux * along + nx * lateral);
            int cz = (int) Math.round(c[1] + uz * along + nz * lateral);
            double frac = (double) (i + 1) / (n + 1);
            long sh = Hashing.of(h, 90, i, 0, 0);
            int surface = a.island.maxY() + (int) Math.round(dy * frac);
            if (Math.abs(dy) < 5 && unit(sh, 1) < 0.35) {
                surface += unit(sh, 2) < 0.5 ? -1 : 1;
            }
            surface = Math.max(prevSurface - 3, Math.min(prevSurface + 3, surface));
            prevSurface = surface;
            int cls = sx[i] > 15 ? 1 : 0;
            int th = thicknessFor(cls, sx[i], sz[i], sh);
            int head = headFor(cls);
            boolean placed = false;
            int[][] shifts = {{0, 0}, {2, 0}, {-2, 0}, {0, 2}, {0, -2}, {4, 4}, {-4, -4}};
            for (int[] shift : shifts) {
                Rect r = footprint(cx + shift[0], cz + shift[1], sx[i], sz[i]);
                if (placeable(r, surface - th, surface + head, (int) Math.max(2, Math.round(2 * spacing)))) {
                    add(Hashing.of(rh, 900, serial, 0, 0), cls, r, surface, th);
                    placed = true;
                    break;
                }
            }
            if (!placed) {
                return false;
            }
            // Sometimes a second stone beside the path gives a second way across.
            if (unit(sh, 7) < 0.22 * Math.min(1.5, micro)) {
                int off = (sx[i] + 9 + (int) (unit(sh, 8) * 5)) * (unit(sh, 9) < 0.5 ? 1 : -1);
                int w2 = 7 + (int) (unit(sh, 10) * 6);
                Rect r2 = footprint((int) Math.round(cx + nx * off), (int) Math.round(cz + nz * off), w2, w2 + 1);
                int s2 = surface + (unit(sh, 11) < 0.5 ? -1 : 0);
                int th2 = thicknessFor(0, w2, w2, sh);
                if (placeable(r2, s2 - th2, s2 + headFor(0), 3)) {
                    add(Hashing.of(rh, 900, serial, 0, 0), 0, r2, s2, th2);
                }
            }
        }
        return true;
    }
}
