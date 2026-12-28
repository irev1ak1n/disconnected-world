package dev.disconnected.core;

import java.util.LinkedHashMap;
import java.util.Map;

public final class Presets {
    private static final Map<String, IslandConfig> ALL = new LinkedHashMap<>();

    static {
        IslandConfig.Shape n = IslandConfig.Shape.NATURAL;
        ALL.put("varied", IslandConfig.varied());
        ALL.put("classic_3d", IslandConfig.classic());
        ALL.put("compact", new IslandConfig(16, 40, 16, 40, 12, 40, 3, 8, 4, 12, 2, 5, -12, 12, 128, 1.0, n));
        ALL.put("extreme", new IslandConfig(6, 24, 6, 24, 6, 32, 12, 32, 12, 40, 2, 4, -12, 12, 128, 0.7, n));
        ALL.put("massive", new IslandConfig(32, 64, 32, 64, 24, 64, 8, 24, 8, 32, 2, 4, -12, 12, 160, 1.0, n));
        ALL.put("rectangular", new IslandConfig(8, 32, 8, 32, 8, 40, 4, 16, 6, 24, 2, 5, -12, 12, 128, 1.0,
                IslandConfig.Shape.RECTANGULAR));
        // One 16x16 island per column, full depth is approximated by a single maximum-thickness slab.
        ALL.put("disconnected_chunks", new IslandConfig(16, 16, 16, 16, 40, 40, 8, 8, 6, 6, 1, 1, 0, 0, 384, 1.0,
                IslandConfig.Shape.RECTANGULAR));
    }

    private Presets() {
    }

    public static IslandConfig get(String name) {
        return ALL.get(name);
    }

    public static Iterable<String> names() {
        return ALL.keySet();
    }
}
