package dev.disconnected.core;

/** Per-type switches: whether the type spawns, its selection weight and its size ranges. */
public record TypeSettings(boolean enabled, int weight,
                           int minWidth, int maxWidth,
                           int minLength, int maxLength,
                           int minThickness, int maxThickness) {

    public String encode() {
        return (enabled ? 1 : 0) + ":" + weight + ":" + minWidth + ":" + maxWidth + ":" + minLength + ":"
                + maxLength + ":" + minThickness + ":" + maxThickness;
    }

    public static TypeSettings decode(String text) {
        String[] p = text.split(":");
        return new TypeSettings(p[0].equals("1"), Integer.parseInt(p[1]), Integer.parseInt(p[2]),
                Integer.parseInt(p[3]), Integer.parseInt(p[4]), Integer.parseInt(p[5]), Integer.parseInt(p[6]),
                Integer.parseInt(p[7]));
    }

    public TypeSettings withEnabled(boolean value) {
        return new TypeSettings(value, weight, minWidth, maxWidth, minLength, maxLength, minThickness, maxThickness);
    }

    public TypeSettings withWeight(int value) {
        return new TypeSettings(enabled, value, minWidth, maxWidth, minLength, maxLength, minThickness, maxThickness);
    }
}
