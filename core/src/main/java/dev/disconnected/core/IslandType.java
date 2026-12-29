package dev.disconnected.core;

/** The five island kinds of the varied layout; LEGACY marks islands of the old single-shape layouts. */
public enum IslandType {
    ORGANIC("organic"),
    MASSIVE("massive"),
    FRAGMENT("fragment"),
    RUGGED("rugged"),
    CLUSTER("cluster"),
    FRACTURED("fractured"),
    CAVERN("cavern"),
    ARCH("arch"),
    CRESCENT("crescent"),
    PLATEAU("plateau"),
    LEGACY("legacy");

    /** Families of the current layout; older stored layouts only use the first five. */
    public static final int COUNT = 10;

    private final String key;

    IslandType(String key) {
        this.key = key;
    }

    /** Blocks reserved above the reference surface for hills, mountains and tree crowns (varied layout v2). */
    public int head() {
        return head(false);
    }

    /** Headroom for layout version 3, which has taller mountains than version 2. */
    public int head(boolean v3) {
        if (!v3) {
            return switch (this) {
                case ORGANIC -> 24;
                case MASSIVE -> 44;
                case FRAGMENT -> 18;
                case RUGGED -> 40;
                case CLUSTER -> 26;
                default -> 0;
            };
        }
        return switch (this) {
            case ORGANIC -> 40;
            case MASSIVE -> 64;
            case FRAGMENT -> 26;
            case RUGGED -> 68;
            case CLUSTER -> 40;
            case FRACTURED -> 54;
            case CAVERN -> 44;
            case ARCH -> 42;
            case CRESCENT -> 44;
            case PLATEAU -> 36;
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
