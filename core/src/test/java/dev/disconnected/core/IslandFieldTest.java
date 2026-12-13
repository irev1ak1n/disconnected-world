package dev.disconnected.core;

import static org.junit.jupiter.api.Assertions.*;

import java.util.*;
import java.util.concurrent.*;
import org.junit.jupiter.api.Test;

class IslandFieldTest {
    private final IslandConfig cfg = IslandConfig.classic();

    private IslandField field(long seed) {
        return new IslandField(cfg, seed, "minecraft:overworld", -64, 320);
    }

    private List<Island> area(IslandField f, int r) {
        return f.inArea(-r, -r, r, r);
    }

    @Test
    void sameSeedSameLayoutAnyOrder() {
        IslandField a = field(42);
        IslandField b = field(42);
        List<Island> first = area(a, 500);
        // Query b in a different order first, then compare.
        for (int x = 480; x > -500; x -= 37) {
            b.inArea(x, x, x + 16, x + 16);
        }
        assertEquals(first, area(b, 500));
        assertNotEquals(first, area(field(43), 500));
    }

    @Test
    void concurrentQueriesAgree() throws Exception {
        IslandField f = field(7);
        List<Island> expected = area(field(7), 400);
        ExecutorService pool = Executors.newFixedThreadPool(8);
        List<Future<List<Island>>> futures = new ArrayList<>();
        for (int i = 0; i < 8; i++) {
            futures.add(pool.submit(() -> area(f, 400)));
        }
        for (Future<List<Island>> future : futures) {
            assertEquals(new HashSet<>(expected), new HashSet<>(future.get()));
        }
        pool.shutdown();
    }

    @Test
    void islandsNeverOverlapOrTouchAndKeepMinimumGaps() {
        IslandField f = field(1234);
        List<Island> all = area(f, 600);
        assertTrue(all.size() > 500);
        for (int i = 0; i < all.size(); i++) {
            Island a = all.get(i);
            assertTrue(a.minY() >= -64 && a.maxY() <= 320);
            assertTrue(a.width() >= 8 && a.width() <= 32 && a.length() >= 8 && a.length() <= 32);
            assertTrue(a.thickness() >= 8 && a.thickness() <= 40);
            for (int j = i + 1; j < all.size(); j++) {
                Island b = all.get(j);
                int gx = Math.max(a.minX() - b.maxX(), b.minX() - a.maxX());
                int gz = Math.max(a.minZ() - b.maxZ(), b.minZ() - a.maxZ());
                int gy = Math.max(a.minY() - b.maxY(), b.minY() - a.maxY());
                // Separated on at least one axis by at least the matching minimum gap.
                boolean ok = gx >= cfg.minHGap() || gz >= cfg.minHGap() || gy >= cfg.minVGap();
                assertTrue(ok, a + " vs " + b);
            }
        }
    }

    @Test
    void stacksAndVariety() {
        IslandField f = field(99);
        Map<Long, Integer> stacks = new HashMap<>();
        Set<Integer> widths = new HashSet<>();
        Set<Integer> thick = new HashSet<>();
        for (Island i : area(f, 400)) {
            stacks.merge(((long) i.cellX() << 32) ^ (i.cellZ() & 0xFFFFFFFFL), 1, Integer::sum);
            widths.add(i.width());
            thick.add(i.thickness());
        }
        assertTrue(stacks.values().stream().allMatch(c -> c >= 2), "every cell stacks several islands");
        assertTrue(Collections.max(stacks.values()) >= 6);
        assertTrue(widths.size() > 15 && thick.size() > 20);
    }

    @Test
    void chunkMasksAgreeAcrossBoundariesAndNegatives() {
        IslandField f = field(5);
        for (int cx = -3; cx <= 3; cx++) {
            for (int cz = -3; cz <= 3; cz++) {
                IslandField.ColumnRanges r = f.columns(cx, cz);
                for (int lx = 0; lx < 16; lx++) {
                    for (int lz = 0; lz < 16; lz++) {
                        for (int y = -64; y < 320; y += 3) {
                            assertEquals(f.solid((cx << 4) + lx, y, (cz << 4) + lz), r.keeps(lz << 4 | lx, y));
                        }
                    }
                }
            }
        }
    }

    @Test
    void fixedRangesGiveFixedValues() {
        IslandConfig fixed = new IslandConfig(16, 16, 16, 16, 20, 20, 8, 8, 10, 10, 3, 3, 0, 0, 128, 1.0,
                IslandConfig.Shape.RECTANGULAR);
        IslandField f = new IslandField(fixed, 1, "minecraft:overworld", -64, 320);
        for (Island i : f.inArea(-200, -200, 200, 200)) {
            assertEquals(16, i.width());
            assertEquals(20, i.thickness());
        }
    }

    @Test
    void largeCoordinatesWork() {
        IslandField f = field(3);
        assertFalse(f.inArea(29_999_900, 29_999_900, 29_999_999, 29_999_999).isEmpty());
        assertFalse(f.inArea(-29_999_999, -29_999_999, -29_999_900, -29_999_900).isEmpty());
    }

    @Test
    void invalidConfigRejected() {
        assertThrows(IllegalArgumentException.class, () -> new IslandField(
                new IslandConfig(9, 8, 8, 8, 8, 8, 4, 4, 6, 6, 2, 2, 0, 0, 128, 1, IslandConfig.Shape.NATURAL),
                1, "x", 0, 128));
    }

    @Test
    void liftedSourceBandStaysInsideTheWorldAndHighSlotsBorrowTerrain() {
        IslandField f = field(11);
        int lifted = 0;
        int high = 0;
        for (Island i : area(f, 500)) {
            assertTrue(i.minY() - i.lift() >= -64 && i.maxY() - i.lift() <= 320, i.toString());
            if (i.minY() >= 100) {
                high++;
                // High slots must borrow terrain from at or below the surface band.
                assertTrue(i.maxY() - i.lift() <= 140, i.toString());
            }
            if (i.lift() != 0) {
                lifted++;
            }
            if (i.maxY() <= 56) {
                assertEquals(0, i.lift());
            }
        }
        assertTrue(high > 100 && lifted > 100);
    }

    @Test
    void netherAndEndBorrowTerrainInsideTheirSourceRanges() {
        IslandField nether = new IslandField(cfg, 3, "minecraft:the_nether", 0, 256);
        IslandField end = new IslandField(cfg, 3, "minecraft:the_end", 0, 256);
        int lifted = 0;
        for (Island i : nether.inArea(-400, -400, 400, 400)) {
            assertTrue(i.minY() - i.lift() >= 0 && i.maxY() - i.lift() <= 128, i.toString());
            if (i.minY() >= 128) {
                assertTrue(i.lift() > 0);
                lifted++;
            }
        }
        assertTrue(lifted > 50);
        for (Island i : end.inArea(-400, -400, 400, 400)) {
            assertTrue(i.minY() - i.lift() >= 0 && i.maxY() - i.lift() <= 80 + 40, i.toString());
        }
    }

    @Test
    void hostLiftMatchesAnIslandThatContainsTheSourceHeight() {
        IslandField f = field(21);
        int hits = 0;
        for (int x = -200; x < 200; x += 7) {
            for (int z = -200; z < 200; z += 7) {
                Integer lift = f.hostLift(x, 64, z);
                if (lift != null) {
                    hits++;
                    Island host = null;
                    for (Island i : f.inArea(x, z, x, z)) {
                        if (i.lift() == lift && i.minY() - lift <= 64 && 64 < i.maxY() - lift) {
                            host = i;
                        }
                    }
                    assertNotNull(host);
                }
            }
        }
        assertTrue(hits > 100);
    }
}
