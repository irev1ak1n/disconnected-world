package dev.disconnected.core;

/**
 * Cuts one island out of its bounding box. A shape is built once per island and answers for single columns:
 * the footprint outline, the underside (cliffs, protrusions, arches) and, for rugged islands, a cavity.
 * Every value depends only on the island id and the column, so chunks always agree on the result.
 */
final class IslandShape implements Landform {
    private final Island island;
    private final Forms4 forms;
    private final boolean v3;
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

    private final double warpAmp;
    private final int warpScale;
    private final double holeU;
    private final double holeV;
    private final double holeR;
    private final int ravines;
    private final double[] ravCos = new double[2];
    private final double[] ravSin = new double[2];
    private final double[] ravOff = new double[2];
    private final double[] ravHalf = new double[2];
    private final double wobAmp;
    private final double archBand;
    private final int chambers;
    private final double[] chX = new double[6];
    private final double[] chY = new double[6];
    private final double[] chZ = new double[6];
    private final double[] chRx = new double[6];
    private final double[] chRy = new double[6];
    private final double[] chRz = new double[6];
    private final double hillAmp;
    private final double peakAmp;
    private final double peakShare;
    private final int terrace;
    private final int reliefScale;

    private final boolean cave;
    private final double cavX;
    private final double cavZ;
    private final double cavRx;
    private final double cavRz;
    private final double cavRy;
    private final double cavY;

    IslandShape(Island island, boolean v3) {
        this.island = island;
        this.forms = island.type().sculpted() ? new Forms4(island) : null;
        this.v3 = v3;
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
        double wf = v3 ? 0.13 : 0.0;
        a = la * fit * (1 - wf);
        b = lb * fit * (1 - wf);
        warpAmp = wf * lb * fit;
        warpScale = (int) Math.max(18, Math.min(60, la / 3.5));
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
            case FRACTURED -> {
                base = 0.90; k1 = 0.08 * hm; k2 = 0.07 * hm; k3 = 0.05 * hm; edgeNoise = 0.30; es = 20; fs = 8;
                expo = 1.7; bias = 0.15 + 0.2 * u(6); amp1 = 0.50; amp2 = 0.25; tilt = 0.15; cliff = 0.25;
                spikes = 0.20;
            }
            case CAVERN -> {
                base = 0.86; k1 = 0.09 * hm; k2 = 0.08 * hm; k3 = 0.05 * hm; edgeNoise = 0.24; es = 14; fs = 6;
                expo = 1.1; bias = 0.2 + 0.1 * u(6); amp1 = 0.45; amp2 = 0.25; tilt = 0.18; cliff = 0.20;
                spikes = 0.35;
            }
            case ARCH -> {
                base = 0.88; k1 = 0.09 * hm; k2 = 0.06 * hm; k3 = 0.05 * hm; edgeNoise = 0.22; es = 12; fs = 5;
                expo = 1.4; bias = 0.15 + 0.15 * u(6); amp1 = 0.45; amp2 = 0.25; tilt = 0.20; cliff = 0.20;
                spikes = 0.25;
            }
            case CRESCENT -> {
                base = 0.90; k1 = 0.05 * hm; k2 = 0.05 * hm; k3 = 0.04 * hm; edgeNoise = 0.20; es = 14; fs = 6;
                expo = 1.3; bias = 0.2 + 0.15 * u(6); amp1 = 0.45; amp2 = 0.25; tilt = 0.20; cliff = 0.22;
                spikes = 0.25;
            }
            case PLATEAU -> {
                base = 0.92; k1 = 0.06 * hm; k2 = 0.05 * hm; k3 = 0.04 * hm; edgeNoise = 0.20; es = 18; fs = 7;
                expo = 2.2; bias = 0.15; amp1 = 0.35; amp2 = 0.20; tilt = 0.10; cliff = 0.30; spikes = 0.12;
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
        lobeScale = (int) Math.max(8, v3 && type == IslandType.MASSIVE ? a / 3.6 : a / 2.2);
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

        // Crescent: a bite taken out of the footprint that opens through the rim.
        double holeAngle = u(21) * Math.PI * 2;
        double off = 0.42 + 0.12 * u(22);
        holeR = type == IslandType.CRESCENT ? 0.58 + 0.12 * u(23) : 0;
        holeU = Math.cos(holeAngle) * off;
        holeV = Math.sin(holeAngle) * off;
        // Fractured: void ravines that split one landmass into related plates.
        ravines = type == IslandType.FRACTURED ? (u(24) < 0.55 ? 2 : 1) : 0;
        double ravBase = u(25) * Math.PI;
        for (int k = 0; k < 2; k++) {
            double ra = ravBase + k * (0.7 + 0.9 * u(26 + k));
            ravCos[k] = Math.cos(ra);
            ravSin[k] = Math.sin(ra);
            ravOff[k] = (k == 0 ? -1 : 1) * (0.12 + 0.28 * u(28 + k)) * la * fit;
            ravHalf[k] = 7 + 11 * u(30 + k);
        }
        wobAmp = 0.20 * la * fit;
        archBand = type == IslandType.ARCH ? Math.max(9, Math.min(0.34 * lb * fit, 12 + 12 * u(32))) : 0;
        // Cavern chambers, in island coordinates relative to the reference top.
        chambers = type == IslandType.CAVERN ? 3 + (int) (u(33) * 3.99) : 0;
        for (int k = 0; k < 6; k++) {
            double cu = (u(40 + k) - 0.5) * 1.1 * base;
            double cv = (u(46 + k) - 0.5) * 1.1 * base;
            if (k == 0) {
                // The first chamber sits near the rim so it opens onto the cliff face.
                double ao = u(80) * Math.PI * 2;
                cu = Math.cos(ao) * 0.74 * base;
                cv = Math.sin(ao) * 0.74 * base;
            }
            chX[k] = cx + (cu * cosA - cv * sinA) * a;
            chZ[k] = cz + (cu * sinA + cv * cosA) * b;
            chRx[k] = Math.max(7, (0.10 + 0.10 * u(52 + k)) * a * (k == 0 ? 1.3 : 1.0));
            chRz[k] = Math.max(7, (0.10 + 0.10 * u(58 + k)) * b * (k == 0 ? 1.3 : 1.0));
            chRy[k] = Math.max(4.5, Math.min(14, island.thickness() * (0.14 + 0.08 * u(64 + k))));
            chY[k] = island.minY() + t * (0.30 + 0.25 * u(70 + k));
        }
        // Surface relief profile.
        switch (type) {
            case MASSIVE -> { hillAmp = 10; peakAmp = 38; peakShare = 0.30; terrace = 0; }
            case FRACTURED -> { hillAmp = 8; peakAmp = 24; peakShare = 0.25; terrace = 0; }
            case RUGGED -> { hillAmp = 9; peakAmp = 52; peakShare = 0.45; terrace = 0; }
            case CAVERN -> { hillAmp = 7; peakAmp = 18; peakShare = 0.22; terrace = 0; }
            case ARCH -> { hillAmp = 6; peakAmp = 14; peakShare = 0.2; terrace = 0; }
            case CRESCENT -> { hillAmp = 8; peakAmp = 24; peakShare = 0.30; terrace = 0; }
            case CLUSTER -> { hillAmp = 6; peakAmp = 14; peakShare = 0.2; terrace = 0; }
            case PLATEAU -> { hillAmp = 6; peakAmp = 0; peakShare = 0; terrace = 4; }
            case FRAGMENT -> { hillAmp = 4; peakAmp = 8; peakShare = 0.2; terrace = 0; }
            default -> { hillAmp = 8; peakAmp = 16; peakShare = 0.25; terrace = 0; }
        }
        reliefScale = (int) Math.max(36, Math.min(96, la / 2.0));
    }

    // 0 bowl, 1 plate with cliffs, 2 hanging lobes, 3 one-sided wedge, 4 terraced.
    private int pickMode() {
        double r = u(20);
        return switch (type) {
            case MASSIVE -> r < 0.35 ? 2 : r < 0.55 ? 1 : r < 0.85 ? 4 : 0;
            case FRAGMENT -> r < 0.5 ? 3 : r < 0.7 ? 1 : 0;
            case RUGGED -> r < 0.4 ? 2 : r < 0.7 ? 0 : 3;
            case CLUSTER -> r < 0.3 ? 0 : r < 0.6 ? 1 : 2;
            case FRACTURED -> r < 0.45 ? 1 : r < 0.75 ? 4 : 2;
            case CAVERN -> r < 0.4 ? 0 : r < 0.7 ? 2 : 1;
            case ARCH -> r < 0.5 ? 2 : 0;
            case CRESCENT -> r < 0.5 ? 0 : 2;
            case PLATEAU -> r < 0.6 ? 1 : 4;
            default -> r < 0.25 ? 0 : r < 0.5 ? 1 : r < 0.8 ? 2 : 4;
        };
    }

    private int t0() {
        return island.thickness();
    }

    private double u(int k) {
        return Hashing.unit(Hashing.combine(id, 9000 + k));
    }

    /** Fills out[] with up to two [lo, hi) pairs and returns how many; zero means the column is cut away. */
    int ranges(int x, int z, int[] out) {
        if (forms != null) {
            return forms.ranges(x, z, out);
        }
        if (x < island.minX() || x >= island.maxX() || z < island.minZ() || z >= island.maxZ()) {
            return 0;
        }
        double px = x + 0.5;
        double pz = z + 0.5;
        if (v3) {
            px += (noise(id ^ 0x1f83d9abL, x, z, warpScale) - 0.5) * 2 * warpAmp;
            pz += (noise(id ^ 0x5be0cd19L, x, z, warpScale) - 0.5) * 2 * warpAmp;
        }
        double dx = px - cx;
        double dz = pz - cz;
        double u = (dx * cosA + dz * sinA) / a;
        double v = (-dx * sinA + dz * cosA) / b;
        double rho = Math.sqrt(u * u + v * v);
        if (type == IslandType.PLATEAU) {
            rho = Math.pow(Math.pow(Math.abs(u), 3) + Math.pow(Math.abs(v), 3), 1.0 / 3);
        }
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
        if (v3 && type == IslandType.CRESCENT) {
            double hu = (u - holeU) / holeR;
            double hv = (v - holeV) / holeR;
            double hr = Math.sqrt(hu * hu + hv * hv);
            if (hr < 1.0 + 0.25 * edge) {
                return 0;
            }
            q = Math.max(q, 1 - Math.min(1, (hr - 1) / 0.35));
        }
        for (int k = 0; k < ravines; k++) {
            double proj = dx * ravCos[k] + dz * ravSin[k];
            double wob = (noise(id ^ (0x6a09e667L + k), x, z, 64) - 0.5) * 2 * wobAmp;
            double dist = Math.abs(proj - ravOff[k] - wob);
            if (dist < ravHalf[k]) {
                return 0;
            }
            q = Math.max(q, 1 - Math.min(1, (dist - ravHalf[k]) / 12));
        }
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
                if (v3) {
                    lobe = 0.62 * lobe + 0.38 * IslandShape.noise(id ^ 0x71374491L, x, z, Math.max(6, lobeScale / 2));
                }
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
        if (archBand > 0) {
            double across = Math.abs(-dx * archSin + dz * archCos);
            double bw = archBand * (0.75 + 0.5 * noise(id ^ 0x3c6ef372L, x, z, 40));
            if (across < bw) {
                double roof = Math.max(8, 0.30 * t0());
                double top = Math.max(0, (t0() - roof) / Math.max(1, span));
                double round = Math.sqrt(Math.max(0, 1 - (across / bw) * (across / bw)));
                f = Math.max(f, Math.min(0.97, top * Math.pow(round, 0.8)));
            }
        }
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

    /** Height offset of the ground above or below the island's reference top. */
    @Override
    public int relief(int x, int z) {
        if (forms != null) {
            return forms.relief(x, z);
        }
        if (!v3) {
            return legacyRelief(x, z);
        }
        double dx = x + 0.5 - cx;
        double dz = z + 0.5 - cz;
        double u = (dx * cosA + dz * sinA) / a;
        double v = (-dx * sinA + dz * cosA) / b;
        double rho = Math.min(1.2, Math.sqrt(u * u + v * v));
        double fade = 0.40 + 0.60 * smooth((0.95 - rho) / 0.5);
        int s1 = reliefScale;
        double hills = (0.6 * noise(id ^ 0x63d83595L, x, z, s1) + 0.4 * noise(id ^ 0x2f1c9a77L, x, z, Math.max(14, s1 / 3))) - 0.5;
        double h = hills * 2 * hillAmp;
        if (peakAmp > 0) {
            double m = smooth((noise(id ^ 0x517cc1b7L, x, z, (int) (s1 * 1.3)) - (1 - peakShare - 0.18)) / 0.22);
            double ridge = 1 - Math.abs(2 * noise(id ^ 0x7f4a7c15L, x, z, Math.max(20, (int) (s1 * 0.7))) - 1);
            double detail = noise(id ^ 0x3c6ef372L, x, z, 7) - 0.5;
            h += m * (Math.pow(ridge, 1.3) * peakAmp + detail * 5);
        }
        h += (noise(id ^ 0x1b873593L, x, z, 6) - 0.5) * 2.0;
        if (type == IslandType.RUGGED || type == IslandType.CRESCENT || type == IslandType.ARCH
                || type == IslandType.CAVERN) {
            // Narrow rock towers rising from the ground.
            double tower = smooth((noise(id ^ 0x2b3c5d7fL, x, z, 9) - 0.80) / 0.12);
            h += tower * (type == IslandType.RUGGED ? 24 : 14);
        }
        if (ravines > 0) {
            // Each plate of a fractured island sits at its own height.
            double wx = x + 0.5 - cx;
            double wz = z + 0.5 - cz;
            for (int k = 0; k < ravines; k++) {
                double proj = wx * ravCos[k] + wz * ravSin[k] - ravOff[k];
                h += (proj >= 0 ? 1 : -1) * (3 + 6 * u(34 + k));
            }
        }
        h *= fade;
        if (terrace > 0) {
            double snapped = Math.round(h / terrace) * (double) terrace;
            h += (snapped - h) * 0.8;
        }
        return (int) Math.round(h);
    }

    /** True where the relief climbs or falls too fast for a vanilla tree to keep its shape. */
    boolean steepAt(int x, int z) {
        if (forms != null) {
            return forms.steep(x, z);
        }
        if (!v3) {
            return false;
        }
        return Math.abs(relief(x + 3, z) - relief(x - 3, z)) > 4 || Math.abs(relief(x, z + 3) - relief(x, z - 3)) > 4;
    }

    @Override
    public boolean steep(int x, int z) {
        return steepAt(x, z);
    }

    private static double smooth(double t) {
        double c = Math.max(0, Math.min(1, t));
        return c * c * (3 - 2 * c);
    }

    @Override
    public boolean sculpts() {
        return v3;
    }

    @Override
    public boolean carves() {
        return forms != null ? forms.carves() : v3 && chambers > 0;
    }

    @Override
    public int pool(int x, int z) {
        return forms == null ? 0 : forms.pool(x, z);
    }

    @Override
    public boolean lush() {
        return forms != null && forms.lush();
    }

    @Override
    public int flavor() {
        if (forms != null) {
            return forms.flavor();
        }
        double r = u(90);
        return r < 0.22 ? 0 : r < 0.52 ? 1 : r < 0.77 ? 2 : r < 0.91 ? 3 : 4;
    }

    @Override
    public IslandType kind() {
        return type;
    }

    /** True where a cavern chamber or tunnel removes rock; y is the absolute destination height. */
    @Override
    public boolean hollow(int x, int y, int z) {
        if (forms != null) {
            return forms.hollow(x, y, z);
        }
        if (chambers == 0) {
            return false;
        }
        double wob = noise3(id ^ 0x428a2f98L, x, y, z, 7) - 0.5;
        for (int k = 0; k < chambers; k++) {
            double ex = (x + 0.5 - chX[k]) / chRx[k];
            double ey = (y + 0.5 - chY[k]) / chRy[k];
            double ez = (z + 0.5 - chZ[k]) / chRz[k];
            if (ex * ex + ey * ey + ez * ez < 1.0 + wob * 0.9) {
                return true;
            }
            if (k > 0) {
                double d = capsule(x + 0.5, y + 0.5, z + 0.5, chX[k - 1], chY[k - 1], chZ[k - 1], chX[k], chY[k], chZ[k]);
                if (d < 3.6 + wob * 3.0) {
                    return true;
                }
            }
        }
        return false;
    }

    private static double capsule(double x, double y, double z, double ax, double ay, double az, double bx,
                                  double by, double bz) {
        double vx = bx - ax;
        double vy = by - ay;
        double vz = bz - az;
        double wx = x - ax;
        double wy = y - ay;
        double wz = z - az;
        double len2 = vx * vx + vy * vy + vz * vz;
        double t = len2 == 0 ? 0 : Math.max(0, Math.min(1, (wx * vx + wy * vy + wz * vz) / len2));
        double ex = wx - vx * t;
        double ey = wy - vy * t;
        double ez = wz - vz * t;
        return Math.sqrt(ex * ex + ey * ey + ez * ez);
    }

    static double noise3(long salt, int x, int y, int z, int scale) {
        int gx = Math.floorDiv(x, scale);
        int gy = Math.floorDiv(y, scale);
        int gz = Math.floorDiv(z, scale);
        double fx = (double) Math.floorMod(x, scale) / scale;
        double fy = (double) Math.floorMod(y, scale) / scale;
        double fz = (double) Math.floorMod(z, scale) / scale;
        fx = fx * fx * (3 - 2 * fx);
        fy = fy * fy * (3 - 2 * fy);
        fz = fz * fz * (3 - 2 * fz);
        double c00 = lerp(h3(salt, gx, gy, gz), h3(salt, gx + 1, gy, gz), fx);
        double c10 = lerp(h3(salt, gx, gy + 1, gz), h3(salt, gx + 1, gy + 1, gz), fx);
        double c01 = lerp(h3(salt, gx, gy, gz + 1), h3(salt, gx + 1, gy, gz + 1), fx);
        double c11 = lerp(h3(salt, gx, gy + 1, gz + 1), h3(salt, gx + 1, gy + 1, gz + 1), fx);
        return lerp(lerp(c00, c10, fy), lerp(c01, c11, fy), fz);
    }

    private static double h3(long salt, int x, int y, int z) {
        return Hashing.unit(Hashing.of(salt, x, y, z, 3));
    }

    private static double lerp(double a, double b, double t) {
        return a + (b - a) * t;
    }

    private int legacyRelief(int x, int z) {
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
