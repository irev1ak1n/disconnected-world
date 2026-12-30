package dev.disconnected.core;

/**
 * Geometry of the eighteen families added in layout version 4. Every family is a different recipe for one
 * column query: how far the column is from the outline, how deep the underside reaches, how high the
 * structural relief stands, and whether it sits in a basin. Carved rooms and tunnels are described by a few
 * capsules with an elliptical cross-section. All values depend only on the island id and the column, so
 * neighbouring chunks always agree and no mutable state is shared between threads.
 */
final class Forms4 {
    private static final int Q = 0;
    private static final int F = 1;
    private static final int H = 2;
    private static final int POOL = 3;
    private static final int AUX = 4;
    private static final int DX = 5;
    private static final int DZ = 6;
    private static final int MU = 7;
    private static final int MV = 8;
    private static final int U = 9;
    private static final int V = 10;
    private static final int RHO = 11;
    private static final int TH = 12;
    private static final int SLOTS = 13;
    private static final int MAX_CARVERS = 24;

    private final IslandType type;
    private final long id;
    private final int minX;
    private final int minZ;
    private final int maxX;
    private final int maxZ;
    private final int minY;
    private final int maxY;
    private final int t;
    private final int keep;
    private final int span;
    private final double cx;
    private final double cz;
    private final double a;
    private final double b;
    private final double cosA;
    private final double sinA;
    private final double warpAmp;
    private final int warpScale;
    private final int edgeScale;
    private final int fineScale;
    private final int reliefScale;
    private final double p1;
    private final double p2;
    private final double p3;

    private double base = 0.88;
    private double k1;
    private double k2;
    private double k3;
    private double edgeAmp = 0.26;
    private double hillAmp = 8;
    private double peakAmp = 16;
    private double peakShare = 0.25;
    private int terrace;

    // Ring families (sky caldera, broken halo).
    private double ringMid;
    private double ringHalf;
    private int gaps;
    private final double[] gapAng = new double[6];
    private final double[] gapHalf = new double[6];
    private final double[] segLift = new double[7];

    // Faults (twin rift, shattered continent) and chasms (crimson labyrinth).
    private int faults;
    private final double[] fCos = new double[8];
    private final double[] fSin = new double[8];
    private final double[] fOff = new double[8];
    private final double[] fHalf = new double[8];
    private final double[] fWob = new double[8];
    private final double[] fStep = new double[8];
    private final double[] fLen = new double[8];
    private final double[] fAlong = new double[8];
    private int armM;

    // Terraces.
    private int tiers;
    private double tierH;
    private final double[] tOu = new double[6];
    private final double[] tOv = new double[6];
    private final double[] tSx = new double[6];
    private final double[] tSy = new double[6];

    // Lobes and satellites: normalised centre, two radii, rotation, elevation, thickness shift.
    private int lobes;
    private final double[] lU = new double[16];
    private final double[] lV = new double[16];
    private final double[] lRu = new double[16];
    private final double[] lRv = new double[16];
    private final double[] lCos = new double[16];
    private final double[] lSin = new double[16];
    private final double[] lEv = new double[16];
    private final boolean[] lLink = new boolean[16];
    private double lobeScale;

    // Spikes of inverted fangs.
    private int spikes;
    private final double[] sU = new double[18];
    private final double[] sV = new double[18];
    private final double[] sRu = new double[18];
    private final double[] sRv = new double[18];
    private final double[] sCos = new double[18];
    private final double[] sSin = new double[18];
    private final double[] sLen = new double[18];

    // Pillar and spire grids.
    private int cell;

    // Ridges of cathedral arches and limbs of forked mesas: polylines in world offsets from the centre.
    private int limbs;
    private final double[][] limbX = new double[12][6];
    private final double[][] limbZ = new double[12][6];
    private final double[] limbW0 = new double[12];
    private final double[] limbW1 = new double[12];
    private final double[] limbEv = new double[12];
    private double coreA;
    private double coreB;

    // Carved rooms and tunnels.
    private int carvers;
    private final double[] cAx = new double[MAX_CARVERS];
    private final double[] cAy = new double[MAX_CARVERS];
    private final double[] cAz = new double[MAX_CARVERS];
    private final double[] cBx = new double[MAX_CARVERS];
    private final double[] cBy = new double[MAX_CARVERS];
    private final double[] cBz = new double[MAX_CARVERS];
    private final double[] cRh = new double[MAX_CARVERS];
    private final double[] cRv = new double[MAX_CARVERS];
    private final boolean[] cFloor = new boolean[MAX_CARVERS];
    private final double[] cMin = new double[MAX_CARVERS * 3];
    private final double[] cMax = new double[MAX_CARVERS * 3];
    private boolean pillars;
    private boolean lushTop;
    private boolean microLobe;
    private double microU;
    private double microV;
    private double microR;

    Forms4(Island island) {
        this.type = island.type();
        this.id = island.id();
        this.minX = island.minX();
        this.minZ = island.minZ();
        this.maxX = island.maxX();
        this.maxZ = island.maxZ();
        this.minY = island.minY();
        this.maxY = island.maxY();
        this.t = island.thickness();
        this.keep = Math.max(3, Math.min(6, t / 3));
        this.span = Math.max(0, t - keep);
        double w = island.width() / 2.0;
        double l = island.length() / 2.0;
        cx = (minX + maxX) / 2.0;
        cz = (minZ + maxZ) / 2.0;
        boolean alongX = w >= l;
        double jitter = (u(1) - 0.5) * 0.9;
        double ang = alongX ? jitter : Math.PI / 2 + jitter;
        double c = Math.cos(ang);
        double s = Math.sin(ang);
        double la = Math.max(w, l);
        double lb = Math.min(w, l);
        double ex = Math.sqrt(la * la * c * c + lb * lb * s * s);
        double ez = Math.sqrt(la * la * s * s + lb * lb * c * c);
        double fit = Math.min(w / ex, l / ez);
        double wf = switch (type) {
            case NEEDLE_FOREST, CELESTIAL_CHAIN, FORKED_MESA, CATHEDRAL_ARCHES -> 0.04;
            case SKY_CALDERA, BROKEN_HALO -> 0.07;
            default -> 0.10;
        };
        a = la * fit * (1 - wf);
        b = lb * fit * (1 - wf);
        warpAmp = wf * lb * fit;
        warpScale = (int) Math.max(18, Math.min(64, la / 3.5));
        cosA = c;
        sinA = s;
        p1 = u(2) * Math.PI * 2;
        p2 = u(3) * Math.PI * 2;
        p3 = u(4) * Math.PI * 2;
        edgeScale = (int) Math.max(10, Math.min(46, la / 4.5));
        fineScale = 5;
        reliefScale = (int) Math.max(36, Math.min(96, la / 2.0));
        double hm = 1.0 + Math.min(1.2, la / 90.0);
        k1 = 0.07 * hm;
        k2 = 0.06 * hm;
        k3 = 0.05 * hm;
        switch (type) {
            case SKY_CALDERA -> initCaldera();
            case TWIN_RIFT -> initRift();
            case STONE_ARCH -> initStoneArch();
            case TERRACED_HIGHLANDS -> initTerraces();
            case HANGING_GARDENS -> initGardens();
            case SHATTERED_CONTINENT -> initShattered();
            case BASALT_ORGAN -> initBasalt();
            case MAGMA_CALDERA -> initMagma();
            case CRIMSON_LABYRINTH -> initLabyrinth();
            case INVERTED_FANGS -> initFangs();
            case ASH_CAVERN -> initAsh();
            case WARPED_SHELVES -> initShelves();
            case BROKEN_HALO -> initHalo();
            case CATHEDRAL_ARCHES -> initCathedral();
            case HOLLOW_GEODE -> initGeode();
            case NEEDLE_FOREST -> initNeedles();
            case FORKED_MESA -> initMesa();
            case CELESTIAL_CHAIN -> initChain();
            case MICRO -> initMicro();
            default -> {
            }
        }
        for (int k = 0; k < carvers; k++) {
            double rr = Math.max(cRh[k], cRv[k]);
            cMin[k * 3] = Math.min(cAx[k], cBx[k]) - cRh[k] * 1.6 - 2;
            cMin[k * 3 + 1] = Math.min(cAy[k], cBy[k]) - cRv[k] * 1.6 - 2;
            cMin[k * 3 + 2] = Math.min(cAz[k], cBz[k]) - cRh[k] * 1.6 - 2;
            cMax[k * 3] = Math.max(cAx[k], cBx[k]) + cRh[k] * 1.6 + 2;
            cMax[k * 3 + 1] = Math.max(cAy[k], cBy[k]) + cRv[k] * 1.6 + 2;
            cMax[k * 3 + 2] = Math.max(cAz[k], cBz[k]) + cRh[k] * 1.6 + 2;
            if (rr <= 0) {
                cRh[k] = 1;
                cRv[k] = 1;
            }
        }
    }

    // Setup helpers

    private double u(int k) {
        return Hashing.unit(Hashing.combine(id, 12000 + k));
    }

    private double ext(double phi) {
        double c = Math.cos(phi);
        double s = Math.sin(phi);
        return a * b / Math.sqrt(b * b * c * c + a * a * s * s);
    }

    private double fx(double mu, double mv) {
        return cx + mu * cosA - mv * sinA;
    }

    private double fz(double mu, double mv) {
        return cz + mu * sinA + mv * cosA;
    }

    private void addCarver(double mu0, double y0, double mv0, double mu1, double y1, double mv1, double rh, double rv,
                           boolean floor) {
        if (carvers >= MAX_CARVERS) {
            return;
        }
        int k = carvers++;
        cAx[k] = fx(mu0, mv0);
        cAz[k] = fz(mu0, mv0);
        cBx[k] = fx(mu1, mv1);
        cBz[k] = fz(mu1, mv1);
        cAy[k] = y0;
        cBy[k] = y1;
        cRh[k] = rh;
        cRv[k] = rv;
        cFloor[k] = floor;
    }

    private void addRoom(double mu, double y, double mv, double rh, double rv, boolean floor) {
        addCarver(mu, y, mv, mu, y, mv, rh, rv, floor);
    }

    private void initMicro() {
        base = 0.80 + 0.08 * u(10);
        edgeAmp = 0.36;
        k1 = 0.10 + 0.08 * u(11);
        k2 = 0.07 + 0.07 * u(12);
        k3 = 0.05 + 0.05 * u(13);
        hillAmp = 1.6;
        peakAmp = 0;
        // Some micro islands are two merged lumps, so they are not plain ovals.
        microLobe = u(14) < 0.42;
        double ang = u(15) * Math.PI * 2;
        double dist = 0.50 + 0.28 * u(16);
        microU = Math.cos(ang) * dist;
        microV = Math.sin(ang) * dist;
        microR = 0.36 + 0.18 * u(17);
    }

    private void initCaldera() {
        base = 0.9;
        ringMid = 0.60 + 0.07 * u(10);
        ringHalf = 0.20 + 0.07 * u(11);
        gaps = u(12) < 0.58 ? (u(13) < 0.3 ? 2 : 1) : 0;
        for (int k = 0; k < gaps; k++) {
            gapAng[k] = (u(14 + k) * 2 - 1) * Math.PI;
            gapHalf[k] = 0.15 + 0.17 * u(16 + k);
        }
        hillAmp = 10;
        peakAmp = 40;
        peakShare = 0.5;
        int rooms = 3 + (int) (u(18) * 2.99);
        for (int k = 0; k < rooms; k++) {
            double ph = u(20 + k) * Math.PI * 2;
            double r = ringMid + ringHalf * (0.35 + 0.3 * u(24 + k));
            addRoom(Math.cos(ph) * r * a, minY + t * (0.30 + 0.12 * u(28 + k)), Math.sin(ph) * r * b,
                    Math.max(9, 0.075 * a * (0.8 + 0.5 * u(32 + k))), Math.max(6, t * (0.15 + 0.07 * u(36 + k))), false);
        }
    }

    private void initRift() {
        base = 0.9;
        faults = u(10) < 0.38 ? 2 : 1;
        double dir = u(11) * Math.PI;
        double la = Math.max(a, b);
        for (int k = 0; k < faults; k++) {
            double ang = dir + k * (0.8 + 0.8 * u(12 + k)) + (u(14 + k) - 0.5) * 0.3;
            fCos[k] = Math.cos(ang);
            fSin[k] = Math.sin(ang);
            fOff[k] = (k == 0 ? (u(16) - 0.5) * 0.30 : (k % 2 == 0 ? -1 : 1) * (0.28 + 0.2 * u(17))) * la;
            fHalf[k] = 12 + 16 * u(18 + k);
            fWob[k] = (0.16 + 0.16 * u(20 + k)) * la;
            fStep[k] = 3.5 + 7 * u(22 + k);
        }
        hillAmp = 9;
        peakAmp = 36;
        peakShare = 0.35;
    }

    private void initStoneArch() {
        base = 0.9;
        edgeAmp = 0.22;
        hillAmp = 8;
        peakAmp = 30;
        peakShare = 0.35;
        int tunnels = 1 + (u(10) < 0.62 ? 1 : 0) + (a > 130 && u(11) < 0.4 ? 1 : 0);
        double rh = Math.max(8, Math.min(16, 0.2 * b));
        double rv = Math.max(9, Math.min(15, 0.24 * t));
        for (int k = 0; k < tunnels; k++) {
            // Tunnels cross the short way, spaced along the long axis, so each one stays a passage and not a pipe.
            double mu0 = (k - (tunnels - 1) / 2.0) * 0.5 * a + (u(12 + k) - 0.5) * 0.12 * a;
            double bend = (u(15 + k) - 0.5) * 0.35 * a * 0.5;
            double mid = (u(18 + k) - 0.5) * 0.3 * b;
            double y = minY + t * (0.44 + 0.12 * u(21 + k));
            double y2 = y + (u(24 + k) - 0.5) * 6;
            addCarver(mu0, y, -1.2 * b, mu0 + bend, y2, mid, rh, rv, false);
            addCarver(mu0 + bend, y2, mid, mu0, y, 1.2 * b, rh, rv, false);
            fLen[k] = mu0;
            fWob[k] = bend;
            fAlong[k] = mid;
            fHalf[k] = rh;
        }
        faults = tunnels;
        int smalls = 2 + (int) (u(27) * 2.99);
        for (int k = 0; k < smalls; k++) {
            double mu = (u(28 + k) - 0.5) * 1.5 * a;
            double mv = (u(32 + k) - 0.5) * 1.3 * b;
            addRoom(mu, minY + t * (0.40 + 0.2 * u(36 + k)), mv, 4 + 3 * u(40 + k), 3.5 + 2 * u(44 + k), false);
        }
    }

    private void initTerraces() {
        base = 0.9;
        tiers = 2 + (int) (u(10) * 3.99);
        tierH = 8 + 4 * u(11);
        for (int i = 1; i < tiers; i++) {
            double sc = (0.80 - 0.13 * (i - 1)) * (0.9 + 0.2 * u(12 + i));
            tSx[i] = sc * (0.9 + 0.2 * u(18 + i));
            tSy[i] = sc * (0.9 + 0.2 * u(24 + i));
            tOu[i] = (u(30 + i) - 0.5) * 0.4;
            tOv[i] = (u(36 + i) - 0.5) * 0.4;
        }
        hillAmp = 5;
        peakAmp = 26;
        peakShare = 0.4;
        for (int i = 1; i < tiers; i++) {
            double lowTop = tierH * (i - 1) - tierH * (tiers - 1) * 0.45;
            double ph = u(42 + i) * Math.PI * 2;
            double ru = Math.cos(ph) * tSx[i] * 0.92 + tOu[i];
            double rv = Math.sin(ph) * tSy[i] * 0.92 + tOv[i];
            addCarver((ru - Math.cos(ph) * 0.07) * a, maxY + lowTop - 1, (rv - Math.sin(ph) * 0.07) * b,
                    (ru - Math.cos(ph) * 0.22) * a, maxY + lowTop, (rv - Math.sin(ph) * 0.22) * b,
                    6 + 3 * u(48 + i), 4 + 2 * u(52 + i), false);
        }
    }

    private void initGardens() {
        base = 0.74;
        k1 = 0.06;
        k2 = 0.06;
        k3 = 0.05;
        edgeAmp = 0.30;
        hillAmp = 5;
        peakAmp = 14;
        peakShare = 0.25;
        lobes = 5 + (int) (u(10) * 4.99);
        lobeScale = Math.max(8, a / 3.2);
        lushTop = true;
        for (int k = 0; k < lobes; k++) {
            double ph = (k + 0.5 * u(11 + k)) / lobes * Math.PI * 2 + u(21) * Math.PI;
            double rr = 0.15 + 0.08 * u(30 + k);
            double dist = Math.min(0.80 + 0.22 * u(40 + k), 0.965 - rr);
            lU[k] = Math.cos(ph) * dist;
            lV[k] = Math.sin(ph) * dist;
            lRu[k] = rr;
            lRv[k] = rr * (a / b);
            lLink[k] = k % 3 == 0;
        }
        int rooms = 3;
        for (int k = 0; k < rooms; k++) {
            double ph = u(50 + k) * Math.PI * 2;
            double r = 0.46 + 0.2 * u(54 + k);
            addRoom(Math.cos(ph) * r * a, minY + t * (0.30 + 0.1 * u(58 + k)), Math.sin(ph) * r * b,
                    Math.max(9, 0.10 * a), Math.max(6, t * 0.17), false);
        }
    }

    private void initShattered() {
        base = 0.56;
        k1 = 0.07;
        k2 = 0.06;
        k3 = 0.05;
        edgeAmp = 0.34;
        hillAmp = 10;
        peakAmp = 44;
        peakShare = 0.45;
        faults = 1;
        fCos[0] = Math.cos(u(10) * Math.PI);
        fSin[0] = Math.sin(u(10) * Math.PI);
        fOff[0] = (u(11) - 0.5) * 0.25 * a;
        fHalf[0] = 5 + 5 * u(12);
        fWob[0] = 0.2 * a;
        fStep[0] = 0;
        lobes = 5 + (int) (u(13) * 10.99);
        for (int k = 0; k < lobes; k++) {
            double ph = (k + u(14 + k)) / lobes * Math.PI * 2;
            double coast = base + k1 * Math.cos(ph - p1) + k2 * Math.cos(2 * ph - p2) + k3 * Math.cos(3 * ph - p3);
            double rr = 0.035 + 0.085 * Math.pow(u(30 + k), 1.5);
            double dist = coast * 1.04 + 0.05 + rr * (0.9 + 0.5 * u(46 + k));
            if (dist + rr > 0.965) {
                rr = Math.max(0.025, 0.965 - dist);
            }
            lU[k] = Math.cos(ph) * dist;
            lV[k] = Math.sin(ph) * dist;
            lRu[k] = rr * (1.0 + 0.5 * u(62 + k));
            lRv[k] = rr * (0.55 + 0.4 * u(78 + k)) * (a / b);
            double psi = u(94 + k) * Math.PI;
            lCos[k] = Math.cos(psi);
            lSin[k] = Math.sin(psi);
            lEv[k] = (u(110 + k) - 0.5) * 2 * 30;
        }
    }

    private void initBasalt() {
        base = 0.88;
        edgeAmp = 0.24;
        hillAmp = 3;
        peakAmp = 0;
        peakShare = 0;
        terrace = 3;
        cell = 11 + (int) (u(10) * 8.99);
        int rooms = 3 + (int) (u(11) * 2.99);
        double slabTop = maxY - 12;
        for (int k = 0; k < rooms; k++) {
            addRoom((u(12 + k) - 0.5) * 1.1 * a, slabTop, (u(18 + k) - 0.5) * 1.1 * b, 6 + 4 * u(24 + k),
                    4 + 2 * u(30 + k), false);
        }
        for (int k = 1; k < Math.min(rooms, 3); k++) {
            addCarver((u(11 + k) - 0.5) * 1.1 * a, slabTop, (u(17 + k) - 0.5) * 1.1 * b,
                    (u(12 + k) - 0.5) * 1.1 * a, slabTop, (u(18 + k) - 0.5) * 1.1 * b, 3.0, 2.8, false);
        }
    }

    private void initMagma() {
        base = 0.9;
        edgeAmp = 0.22;
        hillAmp = 4;
        peakAmp = 14;
        peakShare = 0.3;
        int rooms = 3;
        for (int k = 0; k < rooms; k++) {
            double ph = u(10 + k) * Math.PI * 2;
            addRoom(Math.cos(ph) * 0.62 * a, minY + t * (0.30 + 0.1 * u(14 + k)), Math.sin(ph) * 0.62 * b,
                    Math.max(9, 0.11 * a), Math.max(6, t * 0.17), false);
        }
    }

    private void initLabyrinth() {
        armM = 4 + (int) (u(10) * 2.99);
        edgeAmp = 0.28;
        hillAmp = 7;
        peakAmp = 18;
        peakShare = 0.2;
        faults = 4 + (int) (u(11) * 2.99);
        double m = Math.min(a, b);
        for (int k = 0; k < faults; k++) {
            double ang = u(12 + k) * Math.PI;
            fCos[k] = Math.cos(ang);
            fSin[k] = Math.sin(ang);
            fOff[k] = (u(20 + k) - 0.5) * 0.9 * m;
            fHalf[k] = 3.2 + 3.8 * u(28 + k);
            fWob[k] = (0.04 + 0.06 * u(36 + k)) * m;
            fLen[k] = (0.4 + 0.45 * u(44 + k)) * Math.max(a, b);
            fAlong[k] = (u(52 + k) - 0.5) * 0.5 * Math.max(a, b);
        }
    }

    private void initFangs() {
        base = 0.9;
        edgeAmp = 0.26;
        hillAmp = 8;
        peakAmp = 24;
        peakShare = 0.3;
        terrace = 3;
        spikes = 9 + (int) (u(10) * 7.99);
        for (int k = 0; k < spikes; k++) {
            double r = 0.80 * Math.sqrt(u(12 + k));
            double ph = u(32 + k) * Math.PI * 2;
            sU[k] = Math.cos(ph) * r;
            sV[k] = Math.sin(ph) * r;
            sRu[k] = 0.045 + 0.14 * Math.pow(u(52 + k), 1.6);
            sRv[k] = sRu[k] * (0.55 + 0.6 * u(72 + k)) * (a / b);
            double psi = u(92 + k) * Math.PI;
            sCos[k] = Math.cos(psi);
            sSin[k] = Math.sin(psi);
            sLen[k] = 0.3 + 0.7 * Math.pow(u(112 + k), 0.8);
        }
    }

    private void initAsh() {
        base = 0.9;
        edgeAmp = 0.24;
        hillAmp = 6;
        peakAmp = 16;
        peakShare = 0.2;
        pillars = true;
        int rooms = 5 + (int) (u(10) * 2.99);
        double[] ru = new double[rooms];
        double[] rvv = new double[rooms];
        double[] ym = new double[rooms];
        for (int k = 0; k < rooms; k++) {
            double ph = k < 3 ? (k + u(11 + k) * 0.5) / 3 * Math.PI * 2 + u(20) * Math.PI
                    : u(14 + k) * Math.PI * 2;
            double r = k < 3 ? 0.70 : 0.12 + 0.35 * u(24 + k);
            double rx = (0.17 + 0.12 * u(30 + k));
            ru[k] = Math.cos(ph) * r;
            rvv[k] = Math.sin(ph) * r;
            ym[k] = minY + t * (0.50 + 0.1 * u(36 + k));
            addRoom(ru[k] * a, ym[k], rvv[k] * b, Math.max(10, rx * Math.min(a, b)),
                    Math.max(7, Math.min(18, t * (0.22 + 0.1 * u(42 + k)))), true);
        }
        for (int k = 1; k < rooms; k++) {
            addCarver(ru[k - 1] * a, ym[k - 1] - 3, rvv[k - 1] * b, ru[k] * a, ym[k] - 3, rvv[k] * b,
                    6 + 3 * u(48 + k), 5 + 2 * u(54 + k), true);
        }
    }

    private void initShelves() {
        base = 0.9;
        hillAmp = 5;
        peakAmp = 12;
        peakShare = 0.25;
        lobes = 3 + (int) (u(10) * 2.99);
        double levels = 12 + 6 * u(11);
        int[] order = new int[lobes];
        for (int k = 0; k < lobes; k++) {
            order[k] = k;
        }
        for (int k = lobes - 1; k > 0; k--) {
            int j = (int) (u(12 + k) * (k + 1));
            int tmp = order[k];
            order[k] = order[j];
            order[j] = tmp;
        }
        for (int k = 0; k < lobes; k++) {
            double ph = (k + u(20 + k) * 0.6) / lobes * Math.PI * 2 + u(26) * Math.PI;
            double r = 0.22 + 0.30 * u(30 + k);
            lU[k] = Math.cos(ph) * r;
            lV[k] = Math.sin(ph) * r;
            lRu[k] = 0.30 + 0.20 * u(40 + k);
            lRv[k] = (0.26 + 0.18 * u(50 + k)) * (a / b);
            double psi = u(60 + k) * Math.PI;
            lCos[k] = Math.cos(psi);
            lSin[k] = Math.sin(psi);
            lEv[k] = (order[k] - (lobes - 1) / 2.0) * levels;
        }
        for (int k = 0; k < lobes; k++) {
            double dirU = lU[k] == 0 ? 1 : Math.signum(lU[k]);
            addRoom((lU[k] + 0.55 * lRu[k] * dirU) * a, maxY + lEv[k] - 0.4 * t, (lV[k] + 0.2 * lRv[k]) * b,
                    Math.max(8, 0.09 * a), Math.max(5, t * 0.17), false);
        }
    }

    private void initHalo() {
        base = 0.9;
        ringMid = 0.58 + 0.08 * u(10);
        ringHalf = 0.17 + 0.05 * u(11);
        gaps = 3 + (int) (u(12) * 2.99);
        double[] tmp = new double[gaps];
        double start = u(13) * Math.PI * 2 - Math.PI;
        for (int k = 0; k < gaps; k++) {
            tmp[k] = start + (k + (u(14 + k) - 0.5) * 0.5) / gaps * Math.PI * 2;
            while (tmp[k] > Math.PI) {
                tmp[k] -= Math.PI * 2;
            }
            gapHalf[k] = 0.10 + 0.12 * u(20 + k);
        }
        java.util.Arrays.sort(tmp);
        for (int k = 0; k < gaps; k++) {
            gapAng[k] = tmp[k];
        }
        for (int k = 0; k <= gaps; k++) {
            segLift[k] = (u(30 + k) - 0.5) * 2 * 14;
        }
        segLift[gaps] = segLift[0];
        hillAmp = 7;
        peakAmp = 22;
        peakShare = 0.3;
        lobes = 6 + (int) (u(40) * 4.99);
        for (int k = 0; k < lobes; k++) {
            double ph = u(41 + k) * Math.PI * 2;
            double r = k % 3 == 0 ? 0.12 + 0.22 * u(55 + k) : ringMid + (u(65 + k) < 0.5 ? -1 : 1) * (ringHalf + 0.08 + 0.2 * u(70 + k));
            r = Math.max(0.06, Math.min(0.93, r));
            double rr = 0.025 + 0.045 * u(75 + k);
            lU[k] = Math.cos(ph) * r;
            lV[k] = Math.sin(ph) * r;
            lRu[k] = rr;
            lRv[k] = rr * (a / b);
            lEv[k] = (u(85 + k) - 0.5) * 2 * 20;
        }
        for (int k = 0; k < Math.min(gaps, 3); k++) {
            addRoom(Math.cos(gapAng[k] + 0.4) * ringMid * a, minY + t * 0.45, Math.sin(gapAng[k] + 0.4) * ringMid * b,
                    8, 5, false);
        }
    }

    private void initCathedral() {
        base = 0.34;
        edgeAmp = 0.24;
        hillAmp = 6;
        peakAmp = 18;
        peakShare = 0.25;
        limbs = 3 + (int) (u(10) * 2.99);
        coreA = 0.30 * a;
        coreB = 0.30 * b;
        double scale = Math.max(0.8, Math.min(1.6, Math.sqrt(a * b) / 90.0));
        for (int k = 0; k < limbs; k++) {
            double phi = u(11) * Math.PI * 2 + k * Math.PI * 2 / limbs + (u(12 + k) - 0.5) * 0.6;
            double len = ext(phi) * (0.60 + 0.30 * u(20 + k));
            double bend = (u(28 + k) - 0.5) * 0.6;
            double px = 0;
            double pz = 0;
            for (int j = 0; j < 6; j++) {
                limbX[k][j] = fx(px, pz) - cx;
                limbZ[k][j] = fz(px, pz) - cz;
                double heading = phi + bend * j / 5.0;
                px += Math.cos(heading) * len / 5;
                pz += Math.sin(heading) * len / 5;
            }
            limbW0[k] = (15 + 14 * u(36 + k)) * scale;
            limbW1[k] = limbW0[k] * 0.55;
            limbEv[k] = 8 + 24 * u(44 + k);
            double y = minY + t * 0.50;
            double rh = Math.max(6, Math.min(12, limbW0[k] * 0.45));
            double rv = Math.max(13, Math.min(22, t * (0.27 + 0.05 * u(52 + k))));
            int arches = 1 + (u(60 + k) < 0.55 ? 1 : 0);
            for (int j = 0; j < arches; j++) {
                double tt = 0.30 + 0.34 * j + 0.1 * u(68 + k * 2 + j);
                double mu = Math.cos(phi) * len * tt;
                double mv = Math.sin(phi) * len * tt;
                double nx = -Math.sin(phi);
                double nz = Math.cos(phi);
                double half = limbW0[k] * 1.25;
                double tilt = u(76 + k * 2 + j) < 0.5 ? 0 : (u(84 + k * 2 + j) - 0.5) * 0.3 * t;
                addCarver(mu - nx * half, y - tilt, mv - nz * half, mu + nx * half, y + tilt, mv + nz * half, rh, rv,
                        false);
                double tt2 = tt + 0.17;
                addCarver(Math.cos(phi) * len * tt2 - nx * half * 0.8, y - 2, Math.sin(phi) * len * tt2 - nz * half * 0.8,
                        Math.cos(phi) * len * tt2 + nx * half * 0.8, y - 2, Math.sin(phi) * len * tt2 + nz * half * 0.8,
                        rh * 0.45, rv * 0.45, false);
            }
        }
    }

    private void initGeode() {
        base = 0.9;
        edgeAmp = 0.2;
        hillAmp = 4;
        peakAmp = 8;
        peakShare = 0.2;
        pillars = true;
        double yc = minY + t * 0.56;
        double ry = Math.max(10, Math.min(24, t * 0.34));
        double rx = Math.max(24, 0.52 * a);
        double rz = Math.max(24, 0.52 * b);
        addCarver(0, yc, 0, 0, yc, 0, Math.max(rx, rz), ry, true);
        int extra = 3;
        for (int k = 0; k < extra; k++) {
            double ph = u(10 + k) * Math.PI * 2;
            addRoom(Math.cos(ph) * 0.5 * a * 0.9, yc + (u(14 + k) - 0.5) * 6, Math.sin(ph) * 0.5 * b * 0.9,
                    0.26 * a + 6, ry * 0.8, true);
        }
        int doors = 3 + (int) (u(20) * 2.99);
        for (int k = 0; k < doors; k++) {
            double ph = (k + 0.4 * u(21 + k)) / doors * Math.PI * 2 + u(28) * Math.PI;
            double rh = 6 + 5 * u(30 + k);
            addCarver(Math.cos(ph) * 0.3 * a, yc - 0.28 * ry, Math.sin(ph) * 0.3 * b,
                    Math.cos(ph) * 1.15 * a, yc - 0.28 * ry + (u(36 + k) - 0.5) * 6, Math.sin(ph) * 1.15 * b, rh,
                    rh * 0.95, false);
        }
    }

    private void initNeedles() {
        base = 0.96;
        edgeAmp = 0.2;
        hillAmp = 2;
        peakAmp = 0;
        peakShare = 0;
        cell = 24 + (int) (u(10) * 14.99);
    }

    private void initMesa() {
        edgeAmp = 0.28;
        hillAmp = 7;
        peakAmp = 20;
        peakShare = 0.25;
        coreA = 0.32 * a * (0.9 + 0.2 * u(10));
        coreB = 0.32 * b * (0.9 + 0.2 * u(11));
        int arms = 3 + (u(12) < 0.5 ? 1 : 0) + (u(13) < 0.2 ? 1 : 0);
        double theta0 = u(14) * Math.PI * 2;
        int n = 0;
        for (int k = 0; k < arms && n < 11; k++) {
            double phi = theta0 + k * Math.PI * 2 / arms + (u(15 + k) - 0.5) * 0.7;
            double len = ext(phi) * (0.72 + 0.24 * u(22 + k));
            double bend = (u(29 + k) - 0.5) * 1.1;
            double w0 = len * (0.13 + 0.07 * u(36 + k));
            double px = 0;
            double pz = 0;
            double[] pu = new double[6];
            double[] pv = new double[6];
            for (int j = 0; j < 6; j++) {
                pu[j] = px;
                pv[j] = pz;
                double heading = phi + bend * j / 5.0;
                px += Math.cos(heading) * len / 5;
                pz += Math.sin(heading) * len / 5;
                limbX[n][j] = fx(pu[j], pv[j]) - cx;
                limbZ[n][j] = fz(pu[j], pv[j]) - cz;
            }
            limbW0[n] = w0;
            limbW1[n] = w0 * 0.45;
            limbEv[n] = (u(43 + k) - 0.5) * 2 * 16;
            int parent = n;
            n++;
            if (len > 60 && u(50 + k) < 0.75 && n < 11) {
                int from = u(57 + k) < 0.5 ? 3 : 4;
                int branches = u(64 + k) < 0.4 ? 2 : 1;
                for (int br = 0; br < branches && n < 12; br++) {
                    double sign = br == 0 ? 1 : -1;
                    double heading0 = phi + bend * from / 5.0 + sign * (0.55 + 0.3 * u(71 + k + br));
                    double bl = len * (0.36 + 0.14 * u(78 + k + br));
                    double bx = pu[from];
                    double bz = pv[from];
                    for (int j = 0; j < 6; j++) {
                        limbX[n][j] = fx(bx, bz) - cx;
                        limbZ[n][j] = fz(bx, bz) - cz;
                        double hd = heading0 + sign * 0.25 * j / 5.0;
                        bx += Math.cos(hd) * bl / 5;
                        bz += Math.sin(hd) * bl / 5;
                    }
                    limbW0[n] = limbW1[parent] * 1.15;
                    limbW1[n] = limbW0[n] * 0.5;
                    limbEv[n] = limbEv[parent] + (u(85 + k + br) - 0.5) * 10;
                    n++;
                }
            }
        }
        limbs = n;
        for (int k = 0; k < Math.min(3, arms); k++) {
            double phi = theta0 + k * Math.PI * 2 / arms;
            addRoom(Math.cos(phi) * 0.4 * a, minY + t * 0.42, Math.sin(phi) * 0.4 * b, Math.max(8, 0.08 * a),
                    Math.max(5, t * 0.16), false);
        }
    }

    private void initChain() {
        edgeAmp = 0.3;
        hillAmp = 6;
        peakAmp = 14;
        peakShare = 0.25;
        lobes = 4 + (int) (u(10) * 6.99);
        double cyc = 0.5 + 0.5 * u(11);
        double ph = u(12) * Math.PI * 2;
        double minR = Math.min(b, 40);
        for (int k = 0; k < lobes; k++) {
            double tt = (k + 0.5 + (u(13 + k) - 0.5) * 0.4) / lobes;
            double mu = (tt - 0.5) * 1.66 * a;
            double mv = 0.52 * b * Math.sin(Math.PI * 2 * cyc * tt + ph);
            double rr = Math.max(minR * 0.55, b * (0.28 + 0.30 * u(24 + k)));
            lU[k] = mu;
            lV[k] = mv;
            lRu[k] = rr * (0.9 + 0.35 * u(34 + k));
            lRv[k] = rr * (0.75 + 0.35 * u(44 + k));
            lEv[k] = 20 * Math.sin(Math.PI * 2 * (0.5 * tt + u(54))) + (u(55 + k) - 0.5) * 14;
            lLink[k] = u(65 + k) < 0.55;
        }
        for (int k = lobes; k < Math.min(16, lobes + 6); k++) {
            double tt = u(75 + k);
            lU[k] = (tt - 0.5) * 1.8 * a;
            lV[k] = (u(85 + k) - 0.5) * 1.5 * b;
            lRu[k] = 4 + 8 * u(95 + k);
            lRv[k] = lRu[k] * (0.7 + 0.5 * u(105 + k));
            lEv[k] = (u(115 + k) - 0.5) * 2 * 24;
        }
        fHalf[0] = 3.2 + 2.6 * u(125);
    }

    // Column query

    private double edge(int x, int z) {
        return 0.65 * IslandShape.noise(id ^ 0x2545F4914F6CDD1DL, x, z, edgeScale)
                + 0.35 * IslandShape.noise(id ^ 0x2545F4914F6CDD1DL ^ 0x9E3779B97F4A7C15L, x, z, fineScale) - 0.5;
    }

    private double under(int x, int z) {
        return (IslandShape.noise(id ^ 0x5bd1e995L, x, z, edgeScale) - 0.5) * 0.30
                + (IslandShape.noise(id ^ 0x1b873593L, x, z, fineScale) - 0.5) * 0.14;
    }

    private static double smooth(double v) {
        double c = Math.max(0, Math.min(1, v));
        return c * c * (3 - 2 * c);
    }

    private static double clamp(double v, double lo, double hi) {
        return Math.max(lo, Math.min(hi, v));
    }

    private double starQ(double[] s, double edge) {
        double th = s[TH];
        double r = base + k1 * Math.cos(th - p1) + k2 * Math.cos(2 * th - p2) + k3 * Math.cos(3 * th - p3)
                + edgeAmp * edge;
        r = clamp(r, 0.2, 0.98);
        return s[RHO] / r;
    }

    private static double segDist(double px, double pz, double ax, double az, double bx, double bz, double[] tOut) {
        double vx = bx - ax;
        double vz = bz - az;
        double len2 = vx * vx + vz * vz;
        double tt = len2 == 0 ? 0 : clamp(((px - ax) * vx + (pz - az) * vz) / len2, 0, 1);
        tOut[0] = tt;
        double ex = px - (ax + vx * tt);
        double ez = pz - (az + vz * tt);
        return Math.sqrt(ex * ex + ez * ez);
    }

    private static double wrap(double ang) {
        double r = ang;
        while (r > Math.PI) {
            r -= Math.PI * 2;
        }
        while (r < -Math.PI) {
            r += Math.PI * 2;
        }
        return r;
    }

    /** Fills s; returns false when the column is cut away. */
    private boolean sample(int x, int z, double[] s) {
        if (x < minX || x >= maxX || z < minZ || z >= maxZ) {
            return false;
        }
        double px = x + 0.5;
        double pz = z + 0.5;
        if (warpAmp > 0) {
            px += (IslandShape.noise(id ^ 0x1f83d9abL, x, z, warpScale) - 0.5) * 2 * warpAmp;
            pz += (IslandShape.noise(id ^ 0x5be0cd19L, x, z, warpScale) - 0.5) * 2 * warpAmp;
        }
        double dx = px - cx;
        double dz = pz - cz;
        double mu = dx * cosA + dz * sinA;
        double mv = -dx * sinA + dz * cosA;
        double uu = mu / a;
        double vv = mv / b;
        s[Q] = 2;
        s[F] = 0.5;
        s[H] = 0;
        s[POOL] = 0;
        s[AUX] = 0;
        s[DX] = dx;
        s[DZ] = dz;
        s[MU] = mu;
        s[MV] = mv;
        s[U] = uu;
        s[V] = vv;
        s[RHO] = Math.sqrt(uu * uu + vv * vv);
        s[TH] = Math.atan2(vv, uu);
        if (s[RHO] > 1.4) {
            return false;
        }
        boolean in = switch (type) {
            case SKY_CALDERA -> ring(x, z, s, false);
            case BROKEN_HALO -> ring(x, z, s, true);
            case TWIN_RIFT -> rift(x, z, s);
            case STONE_ARCH -> stoneArch(x, z, s);
            case TERRACED_HIGHLANDS -> terraced(x, z, s);
            case HANGING_GARDENS -> gardens(x, z, s);
            case SHATTERED_CONTINENT -> shattered(x, z, s);
            case BASALT_ORGAN -> basalt(x, z, s);
            case MAGMA_CALDERA -> magma(x, z, s);
            case CRIMSON_LABYRINTH -> labyrinth(x, z, s);
            case INVERTED_FANGS -> fangs(x, z, s);
            case ASH_CAVERN, HOLLOW_GEODE -> shell(x, z, s);
            case WARPED_SHELVES -> shelves(x, z, s);
            case CATHEDRAL_ARCHES -> cathedral(x, z, s);
            case NEEDLE_FOREST -> needles(x, z, s);
            case FORKED_MESA -> mesa(x, z, s);
            case CELESTIAL_CHAIN -> chain(x, z, s);
            case MICRO -> micro(x, z, s);
            default -> false;
        };
        if (in) {
            // Anything that reaches the edge of the island's box rounds off into a rim instead of a straight cut.
            s[Q] = Math.max(s[Q], (s[RHO] - 0.90) / 0.08);
        }
        return in && s[Q] < 1;
    }

    // Micro islands: a lumpy outline over a tapered underside, like a piece broken off a larger island.
    private boolean micro(int x, int z, double[] s) {
        double edge = edge(x, z);
        double q = starQ(s, edge);
        if (microLobe) {
            double du = (s[U] - microU) / microR;
            double dv = (s[V] - microV) / (microR * 0.85);
            q = Math.min(q, Math.sqrt(du * du + dv * dv) + 0.30 * edge);
        }
        if (q >= 1) {
            return false;
        }
        s[Q] = q;
        s[F] = clamp(0.05 + 0.88 * Math.pow(q, 1.2) + under(x, z) * 0.7, 0, 0.97);
        s[H] = 1.5 * (1 - q * q);
        return true;
    }

    // Overworld and shared ring family

    private boolean ring(int x, int z, double[] s, boolean halo) {
        double rho = s[RHO];
        double th = s[TH];
        double edge = edge(x, z);
        double mid = ringMid + 0.06 * Math.cos(2 * th - p2) + 0.045 * Math.cos(3 * th - p3);
        double hw = ringHalf * (0.70 + 0.35 * (0.5 + 0.5 * Math.cos(th - p1)) + 0.25 * (0.5 + 0.5 * Math.cos(2 * th - p3)));
        boolean cut = false;
        int seg = 0;
        if (halo) {
            double nearest = Math.PI;
            for (int k = 0; k < gaps; k++) {
                double d = Math.abs(wrap(th - gapAng[k]));
                nearest = Math.min(nearest, d);
                if (d < gapHalf[k] * (1 + 0.25 * edge)) {
                    cut = true;
                }
                if (th >= gapAng[k]) {
                    seg = k + 1;
                }
            }
            hw *= 0.42 + 0.58 * smooth((nearest - 0.10) / 0.60);
        } else {
            for (int k = 0; k < gaps; k++) {
                if (Math.cos(th - gapAng[k]) > Math.cos(gapHalf[k]) + 0.05 * edge) {
                    return false;
                }
            }
        }
        hw = Math.min(hw, Math.min(0.955 - mid, mid - 0.17));
        if (hw < 0.04) {
            return halo && fragment(x, z, s, edge);
        }
        double q = cut ? 2 : Math.max(0, Math.abs(rho - mid) / hw + (rho < mid ? 0.34 : 0.24) * edge);
        if (q >= 1) {
            return halo && fragment(x, z, s, edge);
        }
        double ridge = 1 - Math.abs(2 * IslandShape.noise(id ^ 0x7f4a7c15L, x, z, Math.max(5, edgeScale)) - 1);
        double f = 0.10 + 0.62 * Math.pow(q, 1.5) + under(x, z);
        if (rho > mid) {
            f -= 0.22 * Math.pow(ridge, 2.2);
        }
        double lift = 0;
        if (halo) {
            lift = segLift[Math.min(seg, gaps) % (gaps + 1)];
            f += lift / Math.max(1, span);
        }
        s[Q] = q;
        s[F] = f;
        s[H] = lift + 14 * (1 - q * q) * (rho < mid ? 1.0 : 0.7);
        return true;
    }

    private boolean fragment(int x, int z, double[] s, double edge) {
        double best = 2;
        int pick = -1;
        for (int k = 0; k < lobes; k++) {
            double du = (s[U] - lU[k]) / lRu[k];
            double dv = (s[V] - lV[k]) / lRv[k];
            double q = Math.sqrt(du * du + dv * dv) + 0.25 * edge;
            if (q < best) {
                best = q;
                pick = k;
            }
        }
        if (best >= 1) {
            return false;
        }
        s[Q] = best;
        s[F] = clamp(0.50 + 0.40 * best + lEv[pick] / Math.max(1, span), 0, 0.97);
        s[H] = lEv[pick] * 0.6;
        return true;
    }

    private boolean rift(int x, int z, double[] s) {
        double edge = edge(x, z);
        double q = starQ(s, edge);
        if (q >= 1) {
            return false;
        }
        double side = 0;
        double sideF = 0;
        boolean isle = false;
        for (int k = 0; k < faults; k++) {
            double proj = s[DX] * fCos[k] + s[DZ] * fSin[k];
            double along = -s[DX] * fSin[k] + s[DZ] * fCos[k];
            int al = (int) Math.floor(along);
            double wob = (IslandShape.noise(id ^ (0x6a09e667L + k), al, 977 * k, 56) - 0.5) * 2 * fWob[k];
            double hw = fHalf[k] * (0.62 + 0.76 * IslandShape.noise(id ^ (0x3c6ef372L + k), al, 311 * k + 5, 34));
            double sd = proj - fOff[k] - wob;
            double dist = Math.abs(sd);
            if (dist < hw) {
                if (dist < hw * 0.75 && IslandShape.noise(id ^ 0x7137449123ef65cdL, x, z, 9) > 0.82) {
                    isle = true;
                } else {
                    return false;
                }
            } else {
                q = Math.max(q, 1 - Math.min(1, (dist - hw) / 16));
            }
            double sg = sd >= 0 ? 1 : -1;
            side += sg * fStep[k];
            sideF += sg * 0.04 * (k + 1);
        }
        if (isle) {
            s[Q] = 0.9;
            s[F] = 0.88;
            s[H] = -2;
            return true;
        }
        s[Q] = q;
        s[F] = 0.16 + 0.58 * Math.pow(Math.max(0, q), 1.5) + under(x, z) + sideF;
        s[H] = side;
        return true;
    }

    private boolean stoneArch(int x, int z, double[] s) {
        double edge = edge(x, z);
        double q = starQ(s, edge);
        if (q >= 1) {
            return false;
        }
        s[Q] = q;
        s[F] = clamp(0.08 + 0.50 * Math.pow(q, 1.8) + under(x, z), 0, 0.85);
        double boost = 0;
        double[] tt = new double[1];
        for (int k = 0; k < faults; k++) {
            double d1 = segDist(s[MU], s[MV], fLen[k], -1.2 * b, fLen[k] + fWob[k], fAlong[k], tt);
            double d2 = segDist(s[MU], s[MV], fLen[k] + fWob[k], fAlong[k], fLen[k], 1.2 * b, tt);
            double d = Math.min(d1, d2);
            boost = Math.max(boost, 16 * (1 - Math.min(1, d / (fHalf[k] * 2.2))));
        }
        s[H] = boost * (1 - 0.5 * q);
        return true;
    }

    private boolean terraced(int x, int z, double[] s) {
        double edge = edge(x, z);
        double q = starQ(s, edge);
        if (q >= 1) {
            return false;
        }
        double lift = 0;
        for (int i = 1; i < tiers; i++) {
            double du = (s[U] - tOu[i]) / tSx[i];
            double dv = (s[V] - tOv[i]) / tSy[i];
            double qi = Math.sqrt(du * du + dv * dv) + 0.30 * (IslandShape.noise(id ^ (0x9b05688cL + i), x, z, edgeScale) - 0.5);
            lift += smooth((1 - qi) / 0.09);
        }
        double frac = lift - Math.floor(lift + 1e-6);
        boolean flat = lift >= 0.999 && (frac < 0.02 || frac > 0.98);
        s[Q] = q;
        s[F] = clamp(0.14 + 0.62 * Math.pow(q, 1.4) + under(x, z), 0, 0.9);
        s[H] = tierH * lift - tierH * (tiers - 1) * 0.45;
        s[AUX] = lift / Math.max(1, tiers - 1);
        if (flat && q < 0.85) {
            s[POOL] = smooth((IslandShape.noise(id ^ 0xc2b2ae35L, x, z, 34) - 0.74) / 0.08);
        }
        return true;
    }

    private boolean gardens(int x, int z, double[] s) {
        double edge = edge(x, z);
        double q0 = starQ(s, edge);
        double q = q0;
        int part = 0;
        for (int k = 0; k < lobes; k++) {
            double du = (s[U] - lU[k]) / lRu[k];
            double dv = (s[V] - lV[k]) / lRv[k];
            double ql = Math.sqrt(du * du + dv * dv) + 0.24 * edge;
            if (ql < q) {
                q = ql;
                part = 1;
            }
            if (lLink[k]) {
                double[] tt = new double[1];
                double d = segDist(s[MU], s[MV], lU[k] * 0.55 * a, lV[k] * 0.55 * b, lU[k] * a, lV[k] * b, tt);
                double hwB = 3.2 + 2.6 * Hashing.unit(Hashing.combine(id, 777 + k));
                double qb = d / hwB + 0.22 * edge;
                if (qb < q) {
                    q = qb;
                    part = 2;
                }
            }
        }
        if (q >= 1) {
            return false;
        }
        s[Q] = q;
        if (part == 0) {
            double ln = 0.62 * IslandShape.noise(id ^ 0x3c6ef372L, x, z, (int) lobeScale)
                    + 0.38 * IslandShape.noise(id ^ 0x71374491L, x, z, Math.max(6, (int) lobeScale / 2));
            ln = smooth(ln);
            s[F] = clamp(0.10 + 0.68 * (1 - ln) + 0.28 * q * q, 0, 0.9);
            s[H] = 3 * (1 - q);
        } else {
            s[F] = clamp(0.58 + 0.28 * q + under(x, z) * 0.5, 0, 0.95);
            s[H] = part == 1 ? -3 : -4;
        }
        return true;
    }

    private boolean shattered(int x, int z, double[] s) {
        double edge = edge(x, z);
        double q = starQ(s, edge);
        double f;
        double h;
        if (q < 1) {
            for (int k = 0; k < faults; k++) {
                double proj = s[DX] * fCos[k] + s[DZ] * fSin[k];
                double along = -s[DX] * fSin[k] + s[DZ] * fCos[k];
                double wob = (IslandShape.noise(id ^ (0x6a09e667L + k), (int) Math.floor(along), 977 * k, 56) - 0.5)
                        * 2 * fWob[k];
                double dist = Math.abs(proj - fOff[k] - wob);
                if (dist < fHalf[k]) {
                    return false;
                }
                q = Math.max(q, 1 - Math.min(1, (dist - fHalf[k]) / 10));
            }
            s[Q] = q;
            s[F] = clamp(0.12 + 0.60 * Math.pow(Math.max(0, q), 1.5) + under(x, z), 0, 0.9);
            s[H] = 0;
            return true;
        }
        double best = 2;
        int pick = -1;
        for (int k = 0; k < lobes; k++) {
            double du = s[U] - lU[k];
            double dv = s[V] - lV[k];
            double ru = (du * lCos[k] + dv * lSin[k]) / lRu[k];
            double rv = (-du * lSin[k] + dv * lCos[k]) / lRv[k];
            double qk = Math.sqrt(ru * ru + rv * rv) + 0.30 * edge;
            if (qk < best) {
                best = qk;
                pick = k;
            }
        }
        if (best >= 1) {
            return false;
        }
        s[Q] = best;
        f = 0.22 + 0.62 * Math.pow(Math.max(0, best), 1.3) + under(x, z) * 0.8 + lEv[pick] / Math.max(1, span);
        h = lEv[pick] + 4 * (1 - best * best);
        s[F] = clamp(f, 0, 0.95);
        s[H] = h;
        return true;
    }

    // Nether

    private boolean basalt(int x, int z, double[] s) {
        double edge = edge(x, z);
        double q = starQ(s, edge);
        if (q >= 1) {
            return false;
        }
        s[Q] = q;
        double fb = clamp(0.52 + 0.30 * Math.pow(q, 1.3) + under(x, z) * 0.8, 0.4, 0.95);
        s[F] = fb;
        s[H] = 0;
        int ci = Math.floorDiv((int) Math.floor(s[MU]), cell);
        int cj = Math.floorDiv((int) Math.floor(s[MV]), cell);
        double bestE = 2;
        long bestH = 0;
        for (int di = -1; di <= 1; di++) {
            for (int dj = -1; dj <= 1; dj++) {
                long h = Hashing.of(id ^ 0x71c0a1L, ci + di, cj + dj, 0, 3);
                if (Hashing.unit(h) > 0.78) {
                    continue;
                }
                double pxc = (ci + di + 0.5 + (Hashing.unit(Hashing.combine(h, 1)) - 0.5) * 0.6) * cell;
                double pzc = (cj + dj + 0.5 + (Hashing.unit(Hashing.combine(h, 2)) - 0.5) * 0.6) * cell;
                double r = 2.0 + 4.4 * Math.pow(Hashing.unit(Hashing.combine(h, 3)), 1.1);
                double e = Math.hypot(s[MU] - pxc, s[MV] - pzc) / (r * (1 + 0.5 * edge));
                if (e < bestE) {
                    bestE = e;
                    bestH = h;
                }
            }
        }
        if (bestE < 1 && q < 0.93) {
            double up = 5 + 42 * Math.pow(Hashing.unit(Hashing.combine(bestH, 4)), 2.0);
            up = Math.round(up / 2.0) * 2.0;
            double down = (4 + 34 * Math.pow(Hashing.unit(Hashing.combine(bestH, 5)), 1.6)) / Math.max(1, span);
            s[H] = up * (1 - 0.12 * bestE * bestE);
            s[F] = Math.max(0, fb - down * (1 - bestE * bestE));
            s[AUX] = 1;
        }
        return true;
    }

    private boolean magma(int x, int z, double[] s) {
        double edge = edge(x, z);
        double q = starQ(s, edge);
        if (q >= 1) {
            return false;
        }
        double rho = s[RHO];
        double th = s[TH];
        double rimR = 0.58 + 0.05 * Math.cos(2 * th - p2) + 0.04 * Math.cos(3 * th - p3)
                + 0.06 * (IslandShape.noise(id ^ 0xa54ff53aL, x, z, 28) - 0.5);
        double rimH = (18 + 10 * u(70)) * (0.72 + 0.56 * IslandShape.noise(id ^ 0x510e527fL, x, z, 36));
        double ridge = rimH * Math.exp(-Math.pow((rho - rimR) / 0.15, 2));
        double basin = smooth((rimR * 0.80 - rho) / 0.20);
        s[Q] = q;
        s[F] = clamp(0.12 + 0.56 * Math.pow(q, 1.5) + under(x, z), 0, 0.9);
        s[H] = ridge - (10 + 6 * u(71)) * basin + 4 * (1 - q);
        s[AUX] = basin;
        s[POOL] = smooth((rimR * 0.70 - rho) / 0.10);
        double small = smooth((IslandShape.noise(id ^ 0x9216d5d9L, x, z, 24) - 0.86) / 0.04);
        if (rho > rimR + 0.12 && small * 0.9 > s[POOL]) {
            s[POOL] = small * 0.9;
        }
        return true;
    }

    private boolean labyrinth(int x, int z, double[] s) {
        double edge = edge(x, z);
        double th = s[TH];
        double arms = 0.5 + 0.5 * Math.cos(armM * th - p1);
        arms *= 0.65 + 0.35 * Math.cos(2 * th - p2);
        double r = clamp(0.46 + 0.42 * arms + 0.04 * Math.cos(3 * th - p3) + 0.28 * edge, 0.25, 0.97);
        double q = s[RHO] / r;
        if (q >= 1) {
            return false;
        }
        for (int k = 0; k < faults; k++) {
            double proj = s[DX] * fCos[k] + s[DZ] * fSin[k] - fOff[k];
            double along = -s[DX] * fSin[k] + s[DZ] * fCos[k] - fAlong[k];
            if (Math.abs(along) >= fLen[k]) {
                continue;
            }
            int al = (int) Math.floor(along);
            double wob = (IslandShape.noise(id ^ (0xab1c5ed5L + k), al, 53 * k, 40) - 0.5) * 2 * fWob[k];
            double taper = 1 - smooth((Math.abs(along) / fLen[k] - 0.65) / 0.35);
            double hw = fHalf[k] * (0.75 + 0.5 * IslandShape.noise(id ^ (0x59f111f1L + k), al, 71 * k, 24)) * taper;
            boolean bridge = IslandShape.noise(id ^ (0x923f82a4L + k), al, 131 * k, 18) > 0.72;
            double dist = Math.abs(proj - wob);
            if (!bridge) {
                if (dist < hw) {
                    return false;
                }
                q = Math.max(q, 1 - Math.min(1, (dist - hw) / 8));
            }
        }
        s[Q] = q;
        s[F] = clamp(0.16 + 0.55 * Math.pow(Math.max(0, q), 1.5) + under(x, z), 0, 0.9);
        s[H] = 0;
        return true;
    }

    private boolean fangs(int x, int z, double[] s) {
        double edge = edge(x, z);
        double q = starQ(s, edge);
        if (q >= 1) {
            return false;
        }
        double fb = clamp(0.62 + 0.26 * Math.pow(q, 1.4) + under(x, z) * 0.8, 0.5, 0.95);
        double f = fb;
        if (q > 0.7) {
            double ridge = 1 - Math.abs(2 * IslandShape.noise(id ^ 0x7f4a7c15L, x, z, Math.max(5, edgeScale)) - 1);
            f -= 0.20 * Math.pow(ridge, 3) * smooth((q - 0.7) / 0.3);
        }
        for (int k = 0; k < spikes; k++) {
            double du = s[U] - sU[k];
            double dv = s[V] - sV[k];
            double rmax = Math.max(sRu[k], sRv[k]) * 1.25;
            if (Math.abs(du) > rmax || Math.abs(dv) > rmax) {
                continue;
            }
            double ru = (du * sCos[k] + dv * sSin[k]) / sRu[k];
            double rv = (-du * sSin[k] + dv * sCos[k]) / sRv[k];
            double e = Math.sqrt(ru * ru + rv * rv) + 0.18 * edge;
            if (e < 1) {
                double axis = 0.60 * (1 - sLen[k]);
                double fk = axis + (fb - axis) * Math.pow(Math.max(0, e), 0.9);
                if (fk < f) {
                    f = fk;
                }
            }
        }
        s[Q] = q;
        s[F] = clamp(f, 0, 0.97);
        s[H] = 0;
        return true;
    }

    private boolean shell(int x, int z, double[] s) {
        double edge = edge(x, z);
        double q = starQ(s, edge);
        if (q >= 1) {
            return false;
        }
        s[Q] = q;
        if (type == IslandType.HOLLOW_GEODE) {
            s[F] = clamp(0.06 + 0.60 * Math.pow(q, 1.8) + under(x, z) * 0.7, 0, 0.9);
            s[H] = 16 * Math.pow(Math.max(0, 1 - s[RHO] * s[RHO]), 0.8);
        } else {
            s[F] = clamp(0.10 + 0.52 * Math.pow(q, 2.0) + under(x, z) * 0.8, 0, 0.9);
            s[H] = 10 * Math.max(0, 1 - s[RHO] * s[RHO]);
        }
        return true;
    }

    private boolean shelves(int x, int z, double[] s) {
        double edge = edge(x, z);
        double best = 2;
        double top = -1000;
        double lowF = 2;
        for (int k = 0; k < lobes; k++) {
            double du = s[U] - lU[k];
            double dv = s[V] - lV[k];
            double ru = (du * lCos[k] + dv * lSin[k]) / lRu[k];
            double rv = (-du * lSin[k] + dv * lCos[k]) / lRv[k];
            double q = Math.sqrt(ru * ru + rv * rv) + 0.28 * edge;
            if (q >= 1) {
                continue;
            }
            best = Math.min(best, q);
            top = Math.max(top, lEv[k] + 6 * (1 - q) * (1 - q));
            double fk = 0.16 + 0.55 * Math.pow(Math.max(0, q), 1.6) + under(x, z) + lEv[k] / Math.max(1, span);
            lowF = Math.min(lowF, fk);
        }
        if (best >= 1) {
            return false;
        }
        s[Q] = best;
        s[F] = clamp(lowF, 0, 0.95);
        s[H] = top;
        return true;
    }

    // End

    private boolean cathedral(int x, int z, double[] s) {
        double edge = edge(x, z);
        double qc = Math.sqrt(s[MU] * s[MU] / (coreA * coreA) + s[MV] * s[MV] / (coreB * coreB)) + 0.28 * edge;
        double q = qc;
        double h = qc < 1 ? 12 * (1 - qc * qc) : 0;
        double[] tt = new double[1];
        for (int k = 0; k < limbs; k++) {
            for (int j = 0; j < 5; j++) {
                double d = segDist(s[DX], s[DZ], limbX[k][j], limbZ[k][j], limbX[k][j + 1], limbZ[k][j + 1], tt);
                double along = (j + tt[0]) / 5.0;
                double w = limbW0[k] + (limbW1[k] - limbW0[k]) * along;
                double qk = d / w + 0.28 * edge;
                if (qk < q) {
                    q = qk;
                    h = limbEv[k] * (1 - 0.4 * along) + 8 * (1 - Math.min(1, qk) * Math.min(1, qk));
                }
            }
        }
        if (q >= 1) {
            return false;
        }
        s[Q] = q;
        s[F] = clamp(0.08 + 0.50 * Math.pow(Math.max(0, q), 1.6) + under(x, z), 0, 0.9);
        s[H] = h;
        return true;
    }

    private long spireHash(int i, int j) {
        return Hashing.of(id ^ 0x2f8a1dL, i, j, 0, 5);
    }

    /** Fills sp with present flag, centre, radius, height and kind of the spire in grid cell (i, j). */
    private void spire(int i, int j, double[] sp) {
        long h = spireHash(i, j);
        double roll = Hashing.unit(Hashing.combine(h, 1));
        sp[0] = roll < 0.74 ? 1 : 0;
        sp[1] = (i + 0.5 + (Hashing.unit(Hashing.combine(h, 2)) - 0.5) * 0.7) * cell;
        sp[2] = (j + 0.5 + (Hashing.unit(Hashing.combine(h, 3)) - 0.5) * 0.7) * cell;
        double kind = Hashing.unit(Hashing.combine(h, 4));
        double r = 4 + 9 * Math.pow(Hashing.unit(Hashing.combine(h, 5)), 1.3);
        double ht = 14 + 46 * Math.pow(Hashing.unit(Hashing.combine(h, 6)), 1.2);
        sp[4] = 0;
        if (kind < 0.14) {
            r *= 1.9;
            ht = 10 + 14 * Hashing.unit(Hashing.combine(h, 7));
            sp[4] = 1;
        } else if (kind > 0.80) {
            r = 2.2 + 1.4 * Hashing.unit(Hashing.combine(h, 8));
            ht = 5 + 6 * Hashing.unit(Hashing.combine(h, 9));
            sp[4] = 2;
        }
        sp[3] = r;
        sp[5] = ht;
    }

    private boolean needles(int x, int z, double[] s) {
        if (s[RHO] > 0.97) {
            return false;
        }
        double edge = edge(x, z);
        int ci = Math.floorDiv((int) Math.floor(s[MU]), cell);
        int cj = Math.floorDiv((int) Math.floor(s[MV]), cell);
        double[] sp = new double[6];
        double bestE = 2;
        double bestH = 0;
        int bestKind = 0;
        for (int di = -1; di <= 1; di++) {
            for (int dj = -1; dj <= 1; dj++) {
                spire(ci + di, cj + dj, sp);
                if (sp[0] == 0) {
                    continue;
                }
                double e = Math.hypot(s[MU] - sp[1], s[MV] - sp[2]) / (sp[3] * (1 + 0.5 * edge));
                if (e < bestE) {
                    bestE = e;
                    bestH = sp[5];
                    bestKind = (int) sp[4];
                }
            }
        }
        if (bestE < 1) {
            s[Q] = bestE;
            s[F] = clamp(Math.pow(bestE, 1.6) * 0.92 + under(x, z) * 0.4, 0, 0.97);
            double shape = bestKind == 1 ? (bestE < 0.85 ? 1.0 : 1 - (bestE - 0.85) / 0.15 * 0.6)
                    : 1 - Math.pow(bestE, 2.2);
            s[H] = bestH * shape;
            return true;
        }
        // Rocky ridges that tie a broad spire to a neighbour.
        double[] other = new double[6];
        double[] tt = new double[1];
        for (int di = -1; di <= 1; di++) {
            for (int dj = -1; dj <= 1; dj++) {
                spire(ci + di, cj + dj, sp);
                if (sp[0] == 0 || sp[4] != 1) {
                    continue;
                }
                for (int n = 0; n < 2; n++) {
                    int ni = ci + di + (n == 0 ? 1 : 0);
                    int nj = cj + dj + (n == 1 ? 1 : 0);
                    spire(ni, nj, other);
                    if (other[0] == 0 || Hashing.unit(Hashing.of(id, ci + di, cj + dj, n, 77)) > 0.5) {
                        continue;
                    }
                    double d = segDist(s[MU], s[MV], sp[1], sp[2], other[1], other[2], tt);
                    double qb = d / (3.4 + 1.4 * edge);
                    if (qb < 1) {
                        s[Q] = qb;
                        s[F] = clamp(0.40 + 0.45 * qb, 0, 0.95);
                        s[H] = (sp[5] + other[5]) * 0.3;
                        return true;
                    }
                }
            }
        }
        return false;
    }

    private boolean mesa(int x, int z, double[] s) {
        double edge = edge(x, z);
        double qc = Math.sqrt(s[MU] * s[MU] / (coreA * coreA) + s[MV] * s[MV] / (coreB * coreB)) + 0.28 * edge;
        double q = qc;
        double f = 0.06 + 0.55 * Math.pow(Math.max(0, Math.min(1, qc)), 1.6);
        double h = qc < 1 ? 14 * (1 - qc * qc) : 0;
        double[] tt = new double[1];
        for (int k = 0; k < limbs; k++) {
            for (int j = 0; j < 5; j++) {
                double d = segDist(s[DX], s[DZ], limbX[k][j], limbZ[k][j], limbX[k][j + 1], limbZ[k][j + 1], tt);
                double along = (j + tt[0]) / 5.0;
                double w = limbW0[k] + (limbW1[k] - limbW0[k]) * along;
                double qk = d / w + 0.30 * edge;
                if (qk < q) {
                    q = qk;
                    f = 0.18 + 0.52 * Math.pow(Math.max(0, Math.min(1, qk)), 1.4) + 0.30 * along;
                    h = limbEv[k] * (0.55 + 0.45 * (1 - along)) + 6 * (1 - Math.min(1, qk) * Math.min(1, qk));
                }
            }
        }
        if (q >= 1) {
            return false;
        }
        s[Q] = q;
        s[F] = clamp(f + under(x, z), 0, 0.95);
        s[H] = h;
        return true;
    }

    private boolean chain(int x, int z, double[] s) {
        double edge = edge(x, z);
        double best = 2;
        double f = 0.5;
        double h = 0;
        double[] tt = new double[1];
        for (int k = 0; k < Math.min(16, lobes + 6); k++) {
            double du = (s[MU] - lU[k]) / lRu[k];
            double dv = (s[MV] - lV[k]) / lRv[k];
            double q = Math.sqrt(du * du + dv * dv) + 0.30 * edge;
            if (q < best) {
                best = q;
                boolean frag = k >= lobes;
                f = (frag ? 0.45 : 0.10) + (frag ? 0.45 : 0.58) * Math.pow(Math.max(0, Math.min(1, q)), 1.3)
                        + lEv[k] / Math.max(1, span);
                h = lEv[k] + (frag ? 2 : 5) * (1 - Math.min(1, q) * Math.min(1, q));
            }
            if (k < lobes - 1 && lLink[k]) {
                double d = segDist(s[MU], s[MV], lU[k], lV[k], lU[k + 1], lV[k + 1], tt);
                double qb = d / fHalf[0] + 0.2 * edge;
                if (qb < best) {
                    best = qb;
                    f = 0.50 + 0.30 * Math.min(1, qb) + (lEv[k] + (lEv[k + 1] - lEv[k]) * tt[0]) / Math.max(1, span);
                    h = lEv[k] + (lEv[k + 1] - lEv[k]) * tt[0] - 2;
                }
            }
        }
        if (best >= 1) {
            return false;
        }
        s[Q] = best;
        s[F] = clamp(f + under(x, z) * 0.5, 0, 0.97);
        s[H] = h;
        return true;
    }

    // Public surface used by IslandShape

    int ranges(int x, int z, int[] out) {
        double[] s = new double[SLOTS];
        if (!sample(x, z, s)) {
            return 0;
        }
        int depth = (int) Math.round(clamp(s[F], 0, 1) * span);
        out[0] = minY + depth;
        out[1] = maxY;
        return 1;
    }

    int relief(int x, int z) {
        double[] s = new double[SLOTS];
        if (!sample(x, z, s)) {
            return 0;
        }
        double q = clamp(s[Q], 0, 1);
        double fade = 0.35 + 0.65 * smooth((1 - q) / 0.45);
        int s1 = reliefScale;
        double hills = 0.6 * IslandShape.noise(id ^ 0x63d83595L, x, z, s1)
                + 0.4 * IslandShape.noise(id ^ 0x2f1c9a77L, x, z, Math.max(14, s1 / 3)) - 0.5;
        double rough = hills * 2 * hillAmp;
        if (peakAmp > 0) {
            double m = smooth((IslandShape.noise(id ^ 0x517cc1b7L, x, z, (int) (s1 * 1.3)) - (1 - peakShare - 0.18)) / 0.22);
            if (type == IslandType.TERRACED_HIGHLANDS) {
                m *= s[AUX] * s[AUX];
            } else if (type == IslandType.MAGMA_CALDERA) {
                m *= 1 - s[AUX];
            }
            double ridge = 1 - Math.abs(2 * IslandShape.noise(id ^ 0x7f4a7c15L, x, z, Math.max(20, (int) (s1 * 0.7))) - 1);
            double detail = IslandShape.noise(id ^ 0x3c6ef372L, x, z, 7) - 0.5;
            rough += m * (Math.pow(ridge, 1.3) * peakAmp + detail * 5);
        }
        rough += (IslandShape.noise(id ^ 0x1b873593L, x, z, 6) - 0.5) * 2.0;
        rough *= fade;
        if (type == IslandType.MAGMA_CALDERA) {
            rough *= 1 - 0.8 * s[AUX];
        }
        if (s[POOL] > 0.5) {
            rough *= 0.3;
        }
        if (terrace > 0) {
            double snapped = Math.round(rough / terrace) * (double) terrace;
            rough += (snapped - rough) * 0.8;
        }
        return (int) Math.round(s[H] + rough);
    }

    boolean steep(int x, int z) {
        return Math.abs(relief(x + 3, z) - relief(x - 3, z)) > 4 || Math.abs(relief(x, z + 3) - relief(x, z - 3)) > 4;
    }

    /** 0 outside any basin, 1 for a water basin and 2 for a lava basin. */
    int pool(int x, int z) {
        if (type != IslandType.TERRACED_HIGHLANDS && type != IslandType.MAGMA_CALDERA) {
            return 0;
        }
        double[] s = new double[SLOTS];
        if (!sample(x, z, s) || s[POOL] <= 0.6) {
            return 0;
        }
        return type == IslandType.MAGMA_CALDERA ? 2 : 1;
    }

    boolean lush() {
        return lushTop;
    }

    boolean carves() {
        return carvers > 0;
    }

    int flavor() {
        double r = u(90);
        return switch (type) {
            case BASALT_ORGAN -> 3;
            case MAGMA_CALDERA -> r < 0.6 ? 3 : 0;
            case CRIMSON_LABYRINTH -> 1;
            case INVERTED_FANGS -> r < 0.7 ? 3 : 4;
            case ASH_CAVERN -> r < 0.6 ? 4 : 0;
            case WARPED_SHELVES -> 2;
            case MICRO -> r < 0.34 ? 0 : r < 0.56 ? 3 : r < 0.74 ? 1 : r < 0.90 ? 2 : 4;
            default -> 0;
        };
    }

    private boolean pillarAt(int x, int z) {
        int size = 18;
        int ci = Math.floorDiv(x, size);
        int cj = Math.floorDiv(z, size);
        for (int di = -1; di <= 1; di++) {
            for (int dj = -1; dj <= 1; dj++) {
                long h = Hashing.of(id ^ 0x4cb2f3L, ci + di, cj + dj, 0, 9);
                if (Hashing.unit(h) > 0.6) {
                    continue;
                }
                double pxc = (ci + di + 0.25 + 0.5 * Hashing.unit(Hashing.combine(h, 1))) * size;
                double pzc = (cj + dj + 0.25 + 0.5 * Hashing.unit(Hashing.combine(h, 2))) * size;
                double r = 2.5 + 2.2 * Hashing.unit(Hashing.combine(h, 3));
                if (Math.hypot(x + 0.5 - pxc, z + 0.5 - pzc) < r) {
                    return true;
                }
            }
        }
        return false;
    }

    /** True where a room or tunnel removes rock; y is the absolute destination height. */
    boolean hollow(int x, int y, int z) {
        double px = x + 0.5;
        double py = y + 0.5;
        double pz = z + 0.5;
        double wob = Double.NaN;
        for (int k = 0; k < carvers; k++) {
            if (px < cMin[k * 3] || px > cMax[k * 3] || py < cMin[k * 3 + 1] || py > cMax[k * 3 + 1]
                    || pz < cMin[k * 3 + 2] || pz > cMax[k * 3 + 2]) {
                continue;
            }
            double vx = cBx[k] - cAx[k];
            double vy = cBy[k] - cAy[k];
            double vz = cBz[k] - cAz[k];
            double len2 = vx * vx + vy * vy + vz * vz;
            double wx = px - cAx[k];
            double wy = py - cAy[k];
            double wz = pz - cAz[k];
            double tt = len2 == 0 ? 0 : clamp((wx * vx + wy * vy + wz * vz) / len2, 0, 1);
            double ex = wx - vx * tt;
            double ey = wy - vy * tt;
            double ez = wz - vz * tt;
            double hd = Math.sqrt(ex * ex + ez * ez) / cRh[k];
            double vd = ey / cRv[k];
            double m = hd * hd + vd * vd;
            if (m >= 1.7) {
                continue;
            }
            if (Double.isNaN(wob)) {
                wob = IslandShape.noise3(id ^ 0x428a2f98L, x, y, z, 7) - 0.5;
            }
            if (m < 1.0 + wob * 0.9) {
                if (cFloor[k]) {
                    double n2 = IslandShape.noise(id ^ 0x6c44198cL, x, z, 13);
                    double floor = cAy[k] - cRv[k] * (0.50 + 0.30 * n2);
                    floor = Math.floor(floor / 3.0) * 3.0;
                    if (py < floor) {
                        continue;
                    }
                }
                if (pillars && pillarAt(x, z)) {
                    return false;
                }
                return true;
            }
        }
        return false;
    }
}
