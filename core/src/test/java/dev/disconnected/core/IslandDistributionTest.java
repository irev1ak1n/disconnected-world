package dev.disconnected.core;

import static org.junit.jupiter.api.Assertions.*;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

/** Statistical checks that the generated layout follows the configured ranges. */
class IslandDistributionTest {
    private static final IslandConfig CFG = IslandConfig.classic();

    private static List<Island> sample(long seed) {
        return new IslandField(CFG, seed, "minecraft:overworld", -64, 320).inArea(-3000, -3000, 3000, 3000);
    }

    private static double chiSquare(int[] counts, int from, int to) {
        double total = 0;
        for (int v = from; v <= to; v++) {
            total += counts[v];
        }
        double expected = total / (to - from + 1);
        double chi = 0;
        for (int v = from; v <= to; v++) {
            chi += Math.pow(counts[v] - expected, 2) / expected;
        }
        return chi;
    }

    @Test
    void widthAndLengthAreUniformOverTheirRange() {
        for (long seed : new long[]{7, 8675309}) {
            int[] widths = new int[64];
            int[] lengths = new int[64];
            List<Island> islands = sample(seed);
            assertTrue(islands.size() > 50_000);
            for (Island i : islands) {
                widths[i.width()]++;
                lengths[i.length()]++;
            }
            // 25 values means 24 degrees of freedom; 55 is a chance of about 0.0004 for a fair generator.
            assertTrue(chiSquare(widths, 8, 32) < 55, "width chi-square " + chiSquare(widths, 8, 32));
            assertTrue(chiSquare(lengths, 8, 32) < 55, "length chi-square " + chiSquare(lengths, 8, 32));
        }
    }

    @Test
    void thicknessCoversTheWholeRangeWithAMildBiasTowardThinIslands() {
        int[] thickness = new int[64];
        List<Island> islands = sample(7);
        double sum = 0;
        for (Island i : islands) {
            thickness[i.thickness()]++;
            sum += i.thickness();
        }
        // Thick islands are the ones most often dropped when a region is full, so the mean sits a little under 24.
        double mean = sum / islands.size();
        assertTrue(mean > 21.5 && mean < 24.0, "mean thickness " + mean);
        double average = islands.size() / 33.0;
        for (int v = 8; v <= 40; v++) {
            assertTrue(thickness[v] > average * 0.8 && thickness[v] < average * 1.2, "thickness " + v);
        }
        assertEquals(0, thickness[7] + thickness[41]);
    }

    @Test
    void regionsHoldTheRequestedNumberOfIslandsExceptWhenTheyDoNotFit() {
        Map<String, Integer> perRegion = new HashMap<>();
        for (Island i : sample(7)) {
            perRegion.merge(i.cellX() + ":" + i.cellZ() + ":" + i.region(), 1, Integer::sum);
        }
        int[] histogram = new int[12];
        for (int count : perRegion.values()) {
            histogram[count]++;
        }
        double regions = perRegion.size();
        assertEquals(0, histogram[0]);
        assertTrue(histogram[1] / regions < 0.02, "regions with one island: " + histogram[1] / regions);
        for (int count = 6; count < histogram.length; count++) {
            assertEquals(0, histogram[count], "no region may hold " + count + " islands");
        }
        assertTrue(histogram[2] / regions > 0.3 && histogram[3] / regions > 0.3);
    }
}
