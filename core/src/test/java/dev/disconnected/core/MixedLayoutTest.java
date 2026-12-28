package dev.disconnected.core;

import static org.junit.jupiter.api.Assertions.*;

import java.util.*;
import org.junit.jupiter.api.Test;

class MixedLayoutTest {
    private final IslandConfig cfg = IslandConfig.varied();

    private IslandField field(long seed, String dim) {
        return new IslandField(cfg, seed, dim, -64, 320);
    }

    private List<Island> area(IslandField f, int r) {
        return f.inArea(-r, -r, r, r);
    }

    @Test
    void deterministicAndOrderIndependent() {
        IslandField a = field(42, "minecraft:overworld");
        IslandField b = field(42, "minecraft:overworld");
        List<Island> first = area(a, 700);
        for (int x = 680; x > -700; x -= 53) {
            b.inArea(x, -x, x + 20, -x + 20);
        }
        assertEquals(new HashSet<>(first), new HashSet<>(area(b, 700)));
        assertNotEquals(new HashSet<>(first), new HashSet<>(area(field(43, "minecraft:overworld"), 700)));
    }

    @Test
    void islandsKeepGapsAndSizeLimits() {
        for (long seed : new long[]{1, 77, 8675309}) {
            List<Island> all = area(field(seed, "minecraft:overworld"), 600);
            assertTrue(all.size() > 300, "enough islands: " + all.size());
            for (int i = 0; i < all.size(); i++) {
                Island a = all.get(i);
                TypeSettings t = cfg.mix().of(a.type());
                assertTrue(a.minY() >= -64 && a.maxY() <= 320);
                assertTrue(a.thickness() >= 4 && a.thickness() <= t.maxThickness(), a.toString());
                for (int j = i + 1; j < all.size(); j++) {
                    Island b = all.get(j);
                    int gx = Math.max(a.minX() - b.maxX(), b.minX() - a.maxX());
                    int gz = Math.max(a.minZ() - b.maxZ(), b.minZ() - a.maxZ());
                    int gy = Math.max(a.minY() - b.maxY(), b.minY() - a.maxY());
                    boolean ok = gx >= cfg.minHGap() || gz >= cfg.minHGap() || gy >= cfg.minVGap();
                    assertTrue(ok, a + " vs " + b);
                }
            }
        }
    }

    @Test
    void selectionShareMatchesWeights() {
        int[] counts = new int[IslandType.COUNT];
        Set<Long> groups = new HashSet<>();
        int total = 0;
        for (long seed : new long[]{3, 9, 21, 555}) {
            for (Island i : area(field(seed, "minecraft:overworld"), 1400)) {
                if (i.type() == IslandType.CLUSTER) {
                    if (!groups.add(i.group())) {
                        continue;
                    }
                }
                counts[i.type().ordinal()]++;
                total++;
            }
        }
        double[] want = {35, 10, 20, 20, 15};
        for (int i = 0; i < IslandType.COUNT; i++) {
            double share = 100.0 * counts[i] / total;
            assertEquals(want[i], share, 4.0, IslandType.values()[i] + " share " + share);
        }
    }

    @Test
    void sizesFollowEachType() {
        Map<IslandType, List<Island>> by = new EnumMap<>(IslandType.class);
        for (Island i : area(field(5, "minecraft:overworld"), 1500)) {
            by.computeIfAbsent(i.type(), k -> new ArrayList<>()).add(i);
        }
        double massive = by.get(IslandType.MASSIVE).stream().mapToInt(Island::width).average().orElse(0);
        double organic = by.get(IslandType.ORGANIC).stream().mapToInt(Island::width).average().orElse(0);
        assertTrue(massive > organic * 1.8, "massive " + massive + " organic " + organic);
        for (Island f : by.get(IslandType.FRAGMENT)) {
            assertTrue(f.thickness() <= 20);
        }
        long elongated = by.get(IslandType.FRAGMENT).stream()
                .filter(f -> Math.max(f.width(), f.length()) >= 1.6 * Math.min(f.width(), f.length())).count();
        assertTrue(elongated > by.get(IslandType.FRAGMENT).size() / 2, "fragments are mostly elongated");
        Map<Long, List<Island>> clusters = new HashMap<>();
        for (Island i : by.get(IslandType.CLUSTER)) {
            clusters.computeIfAbsent(i.group(), k -> new ArrayList<>()).add(i);
        }
        assertTrue(clusters.values().stream().filter(c -> c.size() >= 3).count() > clusters.size() / 2);
        for (List<Island> members : clusters.values()) {
            if (members.stream().anyMatch(m -> Math.abs(m.minX()) > 1300 || Math.abs(m.minZ()) > 1300)) {
                continue;
            }
            int biggest = members.stream().mapToInt(m -> m.width() * m.length()).max().orElse(0);
            Island first = members.stream().min(Comparator.comparingInt(Island::index)).get();
            assertEquals(biggest, first.width() * first.length(), "centre island comes first");
        }
    }

    @Test
    void everyTypeShapesColumnsAndMasksAgree() {
        IslandField f = field(11, "minecraft:overworld");
        for (int cx = -4; cx <= 4; cx++) {
            for (int cz = -4; cz <= 4; cz++) {
                IslandField.ColumnRanges r = f.columns(cx, cz);
                for (int lx = 0; lx < 16; lx += 3) {
                    for (int lz = 0; lz < 16; lz += 3) {
                        for (int y = -64; y < 320; y += 5) {
                            assertEquals(f.solid((cx << 4) + lx, y, (cz << 4) + lz), r.keeps(lz << 4 | lx, y));
                        }
                    }
                }
            }
        }
    }

    @Test
    void shapesAreNotBoxesOrCones() {
        IslandField f = field(31, "minecraft:overworld");
        int checked = 0;
        double totalCut = 0;
        for (Island i : area(f, 800)) {
            if (i.width() < 14 || i.length() < 14) {
                continue;
            }
            int cut = 0;
            int cells = 0;
            Set<Integer> bottoms = new HashSet<>();
            int[] r = new int[4];
            for (int x = i.minX(); x < i.maxX(); x++) {
                for (int z = i.minZ(); z < i.maxZ(); z++) {
                    cells++;
                    int b = f.columnBottom(i, x, z);
                    if (b == IslandField.CUT) {
                        cut++;
                    } else {
                        bottoms.add(b);
                    }
                }
            }
            double outline = (double) cut / cells;
            assertTrue(outline > 0.05 && outline < 0.9, i.type() + " outline cut " + outline);
            totalCut += outline;
            assertTrue(bottoms.size() >= Math.min(4, i.thickness() / 3), i.type() + " underside varies " + bottoms.size());
            checked++;
        }
        assertTrue(checked > 100);
        double average = totalCut / checked;
        assertTrue(average > 0.2 && average < 0.6, "average outline cut " + average);
    }

    @Test
    void disabledTypesNeverAppearAndWeightsAreHonoured() {
        Mix none = Mix.defaults();
        none = none.with(IslandType.MASSIVE, none.of(IslandType.MASSIVE).withEnabled(false));
        none = none.with(IslandType.CLUSTER, none.of(IslandType.CLUSTER).withWeight(0));
        IslandConfig c = new IslandConfig(6, 96, 6, 96, 6, 64, 4, 16, 6, 24, 2, 5, -12, 12, 128, 1.0,
                IslandConfig.Shape.NATURAL, none);
        assertNull(c.validate());
        IslandField f = new IslandField(c, 8, "minecraft:overworld", -64, 320);
        Set<IslandType> seen = new HashSet<>();
        for (Island i : f.inArea(-800, -800, 800, 800)) {
            seen.add(i.type());
        }
        assertFalse(seen.contains(IslandType.MASSIVE));
        assertFalse(seen.contains(IslandType.CLUSTER));
        assertTrue(seen.containsAll(List.of(IslandType.ORGANIC, IslandType.FRAGMENT, IslandType.RUGGED)));
    }

    @Test
    void densityAndClusterFrequencyScaleTheLayout() {
        int base = area(field(2, "minecraft:overworld"), 800).size();
        IslandConfig sparse = new IslandConfig(6, 96, 6, 96, 6, 64, 4, 16, 6, 24, 2, 5, -12, 12, 128, 0.5,
                IslandConfig.Shape.NATURAL, Mix.defaults());
        int fewer = new IslandField(sparse, 2, "minecraft:overworld", -64, 320).inArea(-800, -800, 800, 800).size();
        assertTrue(fewer < base * 0.75, base + " vs " + fewer);
        IslandConfig clustery = new IslandConfig(6, 96, 6, 96, 6, 64, 4, 16, 6, 24, 2, 5, -12, 12, 128, 1.0,
                IslandConfig.Shape.NATURAL, Mix.defaults().withClusterFrequency(3.0));
        long groups = new IslandField(clustery, 2, "minecraft:overworld", -64, 320).inArea(-800, -800, 800, 800)
                .stream().filter(i -> i.type() == IslandType.CLUSTER).map(Island::group).distinct().count();
        long baseGroups = area(field(2, "minecraft:overworld"), 800).stream()
                .filter(i -> i.type() == IslandType.CLUSTER).map(Island::group).distinct().count();
        assertTrue(groups > baseGroups * 1.6, baseGroups + " vs " + groups);
    }

    @Test
    void encodingRoundTripsAndValidates() {
        assertEquals(cfg, IslandConfig.decode(cfg.encode()));
        assertEquals(IslandConfig.classic(), IslandConfig.decode(IslandConfig.classic().encode()));
        Mix bad = Mix.defaults().with(IslandType.ORGANIC, new TypeSettings(true, 35, 50, 40, 14, 40, 12, 36));
        assertNotNull(new IslandConfig(6, 96, 6, 96, 6, 64, 4, 16, 6, 24, 2, 5, -12, 12, 128, 1.0,
                IslandConfig.Shape.NATURAL, bad).validate());
        Mix off = Mix.defaults();
        for (IslandType t : IslandType.values()) {
            if (t != IslandType.LEGACY) {
                off = off.with(t, off.of(t).withEnabled(false));
            }
        }
        assertNotNull(new IslandConfig(6, 96, 6, 96, 6, 64, 4, 16, 6, 24, 2, 5, -12, 12, 128, 1.0,
                IslandConfig.Shape.NATURAL, off).validate());
    }

    @Test
    void netherAndEndStayInsideTheirTerrainBands() {
        for (String dim : new String[]{"minecraft:the_nether", "minecraft:the_end"}) {
            IslandField f = new IslandField(cfg, 6, dim, 0, dim.endsWith("nether") ? 256 : 256);
            for (Island i : f.inArea(-500, -500, 500, 500)) {
                assertTrue(i.minY() - i.lift() >= 0 && i.maxY() - i.lift() <= 256, dim + " " + i);
            }
        }
    }
}
