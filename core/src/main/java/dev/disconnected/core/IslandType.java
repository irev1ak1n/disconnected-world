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
    SKY_CALDERA("sky_caldera"),
    TWIN_RIFT("twin_rift"),
    STONE_ARCH("stone_arch"),
    TERRACED_HIGHLANDS("terraced_highlands"),
    HANGING_GARDENS("hanging_gardens"),
    SHATTERED_CONTINENT("shattered_continent"),
    BASALT_ORGAN("basalt_organ"),
    MAGMA_CALDERA("magma_caldera"),
    CRIMSON_LABYRINTH("crimson_labyrinth"),
    INVERTED_FANGS("inverted_fangs"),
    ASH_CAVERN("ash_cavern"),
    WARPED_SHELVES("warped_shelves"),
    BROKEN_HALO("broken_halo"),
    CATHEDRAL_ARCHES("cathedral_arches"),
    HOLLOW_GEODE("hollow_geode"),
    NEEDLE_FOREST("needle_forest"),
    FORKED_MESA("forked_mesa"),
    CELESTIAL_CHAIN("celestial_chain"),
    MICRO("micro"),
    LEGACY("legacy");

    /** Families of the current layout; stored version 3 layouts use the first ten, older ones the first five. */
    public static final int COUNT = 29;

    /** Families up to and including the eighteen of layout version 4; micro islands came with version 5. */
    public static final int COUNT_V4 = 28;

    /** Families that existed before layout version 4. */
    public static final int COUNT_V3 = 10;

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
            case SKY_CALDERA -> 64;
            case TWIN_RIFT -> 56;
            case STONE_ARCH -> 56;
            case TERRACED_HIGHLANDS -> 66;
            case HANGING_GARDENS -> 44;
            case SHATTERED_CONTINENT -> 64;
            case BASALT_ORGAN -> 60;
            case MAGMA_CALDERA -> 50;
            case CRIMSON_LABYRINTH -> 46;
            case INVERTED_FANGS -> 50;
            case ASH_CAVERN -> 40;
            case WARPED_SHELVES -> 44;
            case BROKEN_HALO -> 44;
            case CATHEDRAL_ARCHES -> 56;
            case HOLLOW_GEODE -> 44;
            case NEEDLE_FOREST -> 56;
            case FORKED_MESA -> 48;
            case CELESTIAL_CHAIN -> 40;
            case MICRO -> 16;
            default -> 0;
        };
    }

    /** True for the eighteen families added in layout version 4. */
    public boolean added() {
        return ordinal() >= COUNT_V3 && ordinal() < COUNT_V4;
    }

    /** Dimension a version 4 family belongs to, or null for families that appear everywhere. */
    public String home() {
        if (!added()) {
            return null;
        }
        int i = ordinal() - COUNT_V3;
        return i < 6 ? "minecraft:overworld" : i < 12 ? "minecraft:the_nether" : "minecraft:the_end";
    }

    /** True for the families whose geometry comes from {@link Forms4}. */
    public boolean sculpted() {
        return added() || this == MICRO;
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
