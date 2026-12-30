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
        Shape shape,
        Mix mix) {

    public enum Shape { NATURAL, RECTANGULAR }

    public static final int ALGORITHM_VERSION = 1;

    /** Legacy layouts have no island types; a layout with a mix places the five varied types. */
    public IslandConfig(int minWidth, int maxWidth, int minLength, int maxLength, int minThickness,
                        int maxThickness, int minHGap, int maxHGap, int minVGap, int maxVGap, int minCount,
                        int maxCount, int minOffset, int maxOffset, int regionHeight, double density, Shape shape) {
        this(minWidth, maxWidth, minLength, maxLength, minThickness, maxThickness, minHGap, maxHGap, minVGap,
                maxVGap, minCount, maxCount, minOffset, maxOffset, regionHeight, density, shape, null);
    }

    /** The default layout: all five island types, sized by the type settings. */
    public static IslandConfig varied() {
        return new IslandConfig(6, 760, 6, 760, 6, 96, 8, 24, 6, 20, 2, 5, -12, 12, 192, 1.0, Shape.NATURAL,
                Mix.defaults());
    }

    public boolean mixed() {
        return mix != null;
    }

    public static IslandConfig classic() {
        return new IslandConfig(8, 32, 8, 32, 8, 40, 4, 16, 6, 24, 2, 5, -12, 12, 128, 1.0, Shape.NATURAL);
    }

    public String encode() {
        return String.join(",", String.valueOf(minWidth), String.valueOf(maxWidth), String.valueOf(minLength),
                String.valueOf(maxLength), String.valueOf(minThickness), String.valueOf(maxThickness),
                String.valueOf(minHGap), String.valueOf(maxHGap), String.valueOf(minVGap), String.valueOf(maxVGap),
                String.valueOf(minCount), String.valueOf(maxCount), String.valueOf(minOffset),
                String.valueOf(maxOffset), String.valueOf(regionHeight), String.valueOf(density), shape.name())
                + (mix == null ? "" : ";mix=" + mix.encode());
    }

    public static IslandConfig decode(String text) {
        String[] halves = text.trim().split(";mix=");
        Mix mix = halves.length > 1 ? Mix.decode(halves[1]) : null;
        String[] p = halves[0].split(",");
        int[] v = new int[15];
        for (int i = 0; i < 15; i++) {
            v[i] = Integer.parseInt(p[i]);
        }
        return new IslandConfig(v[0], v[1], v[2], v[3], v[4], v[5], v[6], v[7], v[8], v[9], v[10], v[11], v[12],
                v[13], v[14], Double.parseDouble(p[15]), Shape.valueOf(p[16]), mix);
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
        if (mix != null) {
            return validateMix();
        }
        if (density <= 0 || density > 1) {
            return "density must be in (0, 1]";
        }
        return null;
    }

    private String validateMix() {
        if (density <= 0 || density > 4) {
            return "density must be in (0, 4]";
        }
        if (!(mix.clusterFrequency() >= 0 && mix.clusterFrequency() <= 10)) {
            return "clusterFrequency must be between 0 and 10";
        }
        if (!(mix.microFrequency() >= 0 && mix.microFrequency() <= 4)) {
            return "microFrequency must be between 0 and 4";
        }
        if (!(mix.traversalSpacing() >= 0.5 && mix.traversalSpacing() <= 3)) {
            return "traversalSpacing must be between 0.5 and 3";
        }
        if (!(mix.regionalClustering() >= 0 && mix.regionalClustering() <= 3)) {
            return "regionalClustering must be between 0 and 3";
        }
        boolean any = false;
        for (IslandType type : IslandType.values()) {
            if (type == IslandType.LEGACY) {
                continue;
            }
            TypeSettings t = mix.of(type);
            String name = type.key();
            if (t.weight() < 0 || t.weight() > 1000) {
                return name + " weight must be between 0 and 1000";
            }
            if (!t.enabled()) {
                continue;
            }
            if (t.minWidth() > t.maxWidth() || t.minLength() > t.maxLength() || t.minThickness() > t.maxThickness()) {
                return name + ": a minimum is greater than its maximum";
            }
            if (t.minWidth() < minWidth || t.maxWidth() > maxWidth || t.minLength() < minLength
                    || t.maxLength() > maxLength || t.minThickness() < minThickness
                    || t.maxThickness() > maxThickness) {
                return name + ": sizes must stay inside the overall island size limits";
            }
            if (t.minWidth() < 4 || t.minLength() < 4 || t.minThickness() < 4) {
                return name + ": islands must be at least 4 blocks in every direction";
            }
            if (t.enabled() && t.weight() > 0) {
                any = true;
                if (t.maxThickness() + (mix.version() >= 2 ? type.head(mix.version() >= 3) : 0) + minVGap > regionHeight) {
                    return name + ": region height is too small for its maximum thickness";
                }
            }
        }
        return any ? null : "at least one island type must be enabled with a weight above zero";
    }

    /** Horizontal size of the block of space one layout cell covers. */
    int cellX() {
        return mix == null ? maxWidth + maxHGap : macroSize();
    }

    int cellZ() {
        return mix == null ? maxLength + maxHGap : macroSize();
    }

    private int macroSize() {
        int biggest = 0;
        for (IslandType type : IslandType.values()) {
            if (type == IslandType.LEGACY) {
                continue;
            }
            TypeSettings t = mix.of(type);
            if (t.enabled() && t.weight() > 0) {
                biggest = Math.max(biggest, Math.max(t.maxWidth(), t.maxLength()));
            }
        }
        int size = biggest + 2 * ((minHGap + 1) / 2) + 24;
        return Math.max(128, (size + 15) / 16 * 16);
    }
}
