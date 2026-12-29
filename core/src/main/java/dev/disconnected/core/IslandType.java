package dev.disconnected.core;

/** The five island kinds of the varied layout; LEGACY marks islands of the old single-shape layouts. */
public enum IslandType {
    ORGANIC("organic"),
    MASSIVE("massive"),
    FRAGMENT("fragment"),
    RUGGED("rugged"),
    CLUSTER("cluster"),
    LEGACY("legacy");

    public static final int COUNT = 5;

    private final String key;

    IslandType(String key) {
        this.key = key;
    }

    /** Blocks reserved above the reference surface for hills, mountains and tree crowns (varied layout v2). */
    public int head() {
        return switch (this) {
            case ORGANIC -> 24;
            case MASSIVE -> 44;
            case FRAGMENT -> 18;
            case RUGGED -> 40;
            case CLUSTER -> 26;
            default -> 0;
        };
    }

    public String key() {
        return key;
    }

    public static IslandType byKey(String key) {
        for (IslandType t : values()) {
            if (t != LEGACY && t.key.equals(key)) {
                return t;
            }
        }
        return null;
    }
}
