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
