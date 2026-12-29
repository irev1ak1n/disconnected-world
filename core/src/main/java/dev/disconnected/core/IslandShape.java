package dev.disconnected.core;

/**
 * Cuts one island out of its bounding box. A shape is built once per island and answers for single columns:
 * the footprint outline, the underside (cliffs, protrusions, arches) and, for rugged islands, a cavity.
 * Every value depends only on the island id and the column, so chunks always agree on the result.
 */
final class IslandShape {
    private final Island island;
    private final IslandType type;
    private final long id;
    private final double cx;
    private final double cz;
    private final double a;
    private final double b;
    private final double cosA;
    private final double sinA;
    private final double p1;
    private final double p2;
    private final double p3;
    private final double base;
    private final double k1;
    private final double k2;
    private final double k3;
    private final double edgeNoise;
    private final int edgeScale;
    private final int fineScale;
    private final double expo;
    private final double bias;
    private final double amp1;
    private final double amp2;
    private final double tilt;
    private final double tiltCos;
    private final double tiltSin;
    private final double cliff;
    private final double spikes;
    private final int mode;
    private final int lobeScale;
    private final int keep;
    private final int span;

    private final boolean arch;
    private final double archCos;
    private final double archSin;
    private final double archHalf;
    private final double archLimit;

    private final boolean cave;
    private final double cavX;
    private final double cavZ;
    private final double cavRx;
    private final double cavRz;
    private final double cavRy;
    private final double cavY;

    IslandShape(Island island) {
        this.island = island;
        this.type = island.type();
        this.id = island.id();
        double w = island.width() / 2.0;
        double l = island.length() / 2.0;
        cx = (island.minX() + island.maxX()) / 2.0;
        cz = (island.minZ() + island.maxZ()) / 2.0;
        boolean alongX = w >= l;
        double jitter = (u(1) - 0.5) * switch (type) {
            case FRAGMENT -> 1.2;
            case CLUSTER -> 1.1;
            default -> 0.9;
        };
        double ang = alongX ? jitter : Math.PI / 2 + jitter;
        double c = Math.cos(ang);
        double s = Math.sin(ang);
        double la = Math.max(w, l);
        double lb = Math.min(w, l);
        double ex = Math.sqrt(la * la * c * c + lb * lb * s * s);
        double ez = Math.sqrt(la * la * s * s + lb * lb * c * c);
        double fit = Math.min(w / ex, l / ez);
        a = la * fit;
        b = lb * fit;
        cosA = c;
        sinA = s;
        p1 = u(2) * Math.PI * 2;
        p2 = u(3) * Math.PI * 2;
        p3 = u(4) * Math.PI * 2;
        double tiltAngle = u(5) * Math.PI * 2;
        tiltCos = Math.cos(tiltAngle);
        tiltSin = Math.sin(tiltAngle);
        int t = island.thickness();
        keep = Math.max(3, Math.min(6, t / 3));
        span = Math.max(0, t - keep);
        // Bigger islands get lower-frequency outlines with stronger swings.
        double hm = 1.0 + Math.min(1.2, la / 90.0);
        int es;
        int fs;
        switch (type) {
            case MASSIVE -> {
                base = 0.86; k1 = 0.09 * hm; k2 = 0.08 * hm; k3 = 0.06 * hm; edgeNoise = 0.26; es = 16; fs = 7;
                expo = 1.25; bias = 0.25 + 0.2 * u(6); amp1 = 0.55; amp2 = 0.30; tilt = 0.18; cliff = 0.20;
                spikes = 0.25;
            }
            case FRAGMENT -> {
                base = 0.80; k1 = 0.08 * hm; k2 = 0.12 * hm; k3 = 0.10 * hm; edgeNoise = 0.38; es = 6; fs = 3;
                expo = 0.9; bias = 0.25 * u(6); amp1 = 0.35; amp2 = 0.20; tilt = 0.50; cliff = 0.15;
                spikes = 0.15;
            }
            case RUGGED -> {
                base = 0.84; k1 = 0.08 * hm; k2 = 0.10 * hm; k3 = 0.10 * hm; edgeNoise = 0.30; es = 8; fs = 4;
                expo = 1.1; bias = 0.2 + 0.15 * u(6); amp1 = 0.50; amp2 = 0.30; tilt = 0.30; cliff = 0.20;
                spikes = 0.75;
            }
            case CLUSTER -> {
                base = 0.86; k1 = 0.07 * hm; k2 = 0.05 * hm; k3 = 0.04 * hm; edgeNoise = 0.18; es = 6; fs = 3;
                expo = 1.35; bias = 0.1 + 0.2 * u(6); amp1 = 0.45; amp2 = 0.25; tilt = 0.30; cliff = 0.15;
                spikes = 0.20;
            }
            default -> {
                base = 0.86; k1 = 0.10 * hm; k2 = 0.07 * hm; k3 = 0.05 * hm; edgeNoise = 0.22; es = 9; fs = 4;
                expo = 1.5; bias = 0.10 + 0.2 * u(6); amp1 = 0.50; amp2 = 0.25; tilt = 0.22; cliff = 0.20;
                spikes = 0.20;
            }
        }
        edgeScale = (int) Math.max(es, Math.min(44, la / 4.5));
        fineScale = fs;
        mode = pickMode();
        lobeScale = (int) Math.max(8, a / 2.2);
        arch = type == IslandType.RUGGED && span >= 14 && u(7) < 0.55;
        double archAngle = ang + (u(8) - 0.5) * 0.8;
        archCos = Math.cos(archAngle);
        archSin = Math.sin(archAngle);
        archHalf = 2.2 + u(9) * 2.2;
        archLimit = span <= 0 ? 0 : Math.max(0, (t - Math.max(5, 0.4 * t)) / span);
        cave = type == IslandType.RUGGED && t >= 20 && u(10) < 0.65;
        cavRx = 3.5 + u(11) * 4.0;
        cavRz = 3.5 + u(12) * 4.0;
        cavRy = 2.5 + u(13) * 2.0;
        cavX = cx + (u(14) - 0.5) * a * 0.9;
        cavZ = cz + (u(15) - 0.5) * b * 0.9;
        double wantY = island.minY() + t * (0.38 + 0.2 * u(16));
        cavY = Math.min(wantY, island.maxY() - 5 - cavRy);
    }

    // 0 bowl, 1 plate with cliffs, 2 hanging lobes, 3 one-sided wedge, 4 terraced.
    private int pickMode() {
        double r = u(20);
        return switch (type) {
            case MASSIVE -> r < 0.35 ? 2 : r < 0.55 ? 1 : r < 0.85 ? 4 : 0;
            case FRAGMENT -> r < 0.5 ? 3 : r < 0.7 ? 1 : 0;
            case RUGGED -> r < 0.4 ? 2 : r < 0.7 ? 0 : 3;
            case CLUSTER -> r < 0.3 ? 0 : r < 0.6 ? 1 : 2;
            default -> r < 0.25 ? 0 : r < 0.5 ? 1 : r < 0.8 ? 2 : 4;
        };
    }

    private double u(int k) {
        return Hashing.unit(Hashing.combine(id, 9000 + k));
    }

    /** Fills out[] with up to two [lo, hi) pairs and returns how many; zero means the column is cut away. */
    int ranges(int x, int z, int[] out) {
        if (x < island.minX() || x >= island.maxX() || z < island.minZ() || z >= island.maxZ()) {
            return 0;
        }
        double dx = x + 0.5 - cx;
        double dz = z + 0.5 - cz;
        double u = (dx * cosA + dz * sinA) / a;
        double v = (-dx * sinA + dz * cosA) / b;
        double rho = Math.sqrt(u * u + v * v);
        if (rho > 1.3) {
            return 0;
        }
        double th = Math.atan2(v, u);
        double edge = fbm(id ^ 0x2545F4914F6CDD1DL, x, z, edgeScale, fineScale) - 0.5;
        double r = base + k1 * Math.cos(th - p1) + k2 * Math.cos(2 * th - p2) + k3 * Math.cos(3 * th - p3)
                + edgeNoise * edge;
        r = Math.min(r, 0.98);
        if (rho >= r) {
            return 0;
        }
        double q = rho / r;
        double cone = Math.pow(q, expo);
        double n1 = IslandShape.noise(id ^ 0x5bd1e995L, x, z, edgeScale);
        double n2 = IslandShape.noise(id ^ 0x1b873593L, x, z, fineScale);
        double lean = u * tiltCos + v * tiltSin;
        double f = bias + (1 - bias) * 0.85 * cone + (n1 - 0.5) * amp1 + (n2 - 0.5) * amp2 + tilt * lean;
        switch (mode) {
            case 1 -> f = bias * 0.6 + 0.25 * q * q * q + (n1 - 0.5) * amp1 * 1.1 + (n2 - 0.5) * amp2
                    + tilt * 0.5 * lean;
            case 2 -> {
                double lobe = IslandShape.noise(id ^ 0x3c6ef372L, x, z, lobeScale);
                lobe = lobe * lobe * (3 - 2 * lobe);
                f = 0.12 + 0.75 * (1 - lobe) + 0.3 * q * q + (n2 - 0.5) * amp2;
            }
            case 3 -> f = 0.05 + 0.35 * Math.pow(q, 1.2) + tilt * 1.8 * lean + (n1 - 0.5) * amp1 * 0.8;
            case 4 -> {
                double step = Math.max(3.0, span / 4.0);
                double snapped = Math.round(f * span / step) * step / span;
                f = f + (snapped - f) * 0.8;
            }
            default -> {
            }
        }
        if (q > 0.8) {
            double e = (q - 0.8) / 0.2;
            f += cliff * e * e * (3 - 2 * e);
        }
        double ridge = 1 - Math.abs(2 * IslandShape.noise(id ^ 0x7f4a7c15L, x, z, Math.max(5, edgeScale)) - 1);
        f -= spikes * Math.pow(ridge, 2.5) * (1 - 0.4 * q);
        if (arch && q < 0.97) {
            double across = Math.abs(-dx * archSin + dz * archCos);
            if (across < archHalf) {
                double af = archLimit * (1 - 0.3 * (across / archHalf) * (across / archHalf));
                f = Math.max(f, af);
            }
        }
        f = Math.max(0, Math.min(1, f));
        int depth = (int) Math.round(f * span);
        int lo = island.minY() + depth;
        int top = island.maxY();
        if (cave) {
            double ex = (x + 0.5 - cavX) / cavRx;
            double ez = (z + 0.5 - cavZ) / cavRz;
            double d2 = ex * ex + ez * ez;
            if (d2 < 1) {
                double h = cavRy * Math.sqrt(1 - d2);
                int c0 = (int) Math.floor(cavY - h);
                int c1 = (int) Math.ceil(cavY + h);
                if (c1 - c0 >= 2 && c1 < top - 2) {
                    if (c0 - lo >= 2) {
                        out[0] = lo;
                        out[1] = c0;
                        out[2] = c1;
                        out[3] = top;
                        return 2;
                    }
                    lo = Math.max(lo, c1);
                }
            }
        }
        out[0] = lo;
        out[1] = top;
        return 1;
    }

    /** Height offset of the ground above or below the island's reference top, for terrain made from scratch. */
    int relief(int x, int z) {
        double amp = switch (type) {
            case MASSIVE -> 15;
            case RUGGED -> 17;
            case ORGANIC -> 9;
            case CLUSTER -> 10;
            default -> 5;
        };
        double hills = noise(id ^ 0x63d83595L, x, z, Math.max(18, (int) (a / 3.0)));
        double bumps = noise(id ^ 0x2f1c9a77L, x, z, 9);
        double ridge = 1 - Math.abs(2 * noise(id ^ 0x517cc1b7L, x, z, Math.max(14, (int) (a / 4.0))) - 1);
        double h = (hills - 0.5) * 2 * amp + (bumps - 0.5) * 3.0;
        if (type == IslandType.RUGGED || type == IslandType.MASSIVE) {
            h += ridge * ridge * amp * 0.7;
        }
        return (int) Math.round(h);
    }

    private static double fbm(long salt, int x, int z, int coarse, int fine) {
        return 0.65 * noise(salt, x, z, coarse) + 0.35 * noise(salt ^ 0x9E3779B97F4A7C15L, x, z, fine);
    }

    static double noise(long salt, int x, int z, int scale) {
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
}
