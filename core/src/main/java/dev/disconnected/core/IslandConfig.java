package dev.disconnected.core;

/** Geometry settings; changing any of them changes the world layout, so they are fixed per world. */
public record IslandConfig(
        int minWidth, int maxWidth,
        int minLength, int maxLength,
        int minThickness, int maxThickness,
        int minHGap, int maxHGap,
        int minVGap, int maxVGap,
        int minCount, int maxCount,
        int minOffset, int maxOffset,
        int regionHeight,
        double density,
        Shape shape) {

    public enum Shape { NATURAL, RECTANGULAR }

    public static final int ALGORITHM_VERSION = 1;

    public static IslandConfig classic() {
        return new IslandConfig(8, 32, 8, 32, 8, 40, 4, 16, 6, 24, 2, 5, -12, 12, 128, 1.0, Shape.NATURAL);
    }

    /** Returns the first problem found, or null. */
    public String validate() {
        if (minWidth < 1 || minLength < 1 || minThickness < 1) {
            return "island sizes must be positive";
        }
        if (minWidth > maxWidth || minLength > maxLength || minThickness > maxThickness
                || minHGap > maxHGap || minVGap > maxVGap || minCount > maxCount || minOffset > maxOffset) {
            return "a minimum is greater than its maximum";
        }
        if (minHGap < 0 || minVGap < 0 || minCount < 1) {
            return "gaps cannot be negative and at least one island is required";
        }
        if (regionHeight < maxThickness + minVGap) {
            return "region height is too small for one maximum-thickness island";
        }
        if (density <= 0 || density > 1) {
            return "density must be in (0, 1]";
        }
        return null;
    }

    int cellX() {
        return maxWidth + maxHGap;
    }

    int cellZ() {
        return maxLength + maxHGap;
    }
}
