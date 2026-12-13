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

    public String encode() {
        return String.join(",", String.valueOf(minWidth), String.valueOf(maxWidth), String.valueOf(minLength),
                String.valueOf(maxLength), String.valueOf(minThickness), String.valueOf(maxThickness),
                String.valueOf(minHGap), String.valueOf(maxHGap), String.valueOf(minVGap), String.valueOf(maxVGap),
                String.valueOf(minCount), String.valueOf(maxCount), String.valueOf(minOffset),
                String.valueOf(maxOffset), String.valueOf(regionHeight), String.valueOf(density), shape.name());
    }

    public static IslandConfig decode(String text) {
        String[] p = text.trim().split(",");
        int[] v = new int[15];
        for (int i = 0; i < 15; i++) {
            v[i] = Integer.parseInt(p[i]);
        }
        return new IslandConfig(v[0], v[1], v[2], v[3], v[4], v[5], v[6], v[7], v[8], v[9], v[10], v[11], v[12],
                v[13], v[14], Double.parseDouble(p[15]), Shape.valueOf(p[16]));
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
