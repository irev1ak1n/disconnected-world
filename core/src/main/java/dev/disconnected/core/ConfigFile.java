package dev.disconnected.core;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.util.ArrayList;
import java.util.List;

/**
 * Reads config/disconnectedworld.json. Layout fields (everything in "island") decide where terrain goes, so
 * they are frozen per world the first time it generates; the rest can be reloaded.
 */
public final class ConfigFile {
    public static final String DEFAULT_TEXT = """
            {
              "preset": "classic_3d",
              "customSeed": 0,
              "progressionProtection": true,
              "endArenaRadius": 112,
              "spawnSafety": true,
              "fluidMode": "controlled",
              "fluidBudget": 300,
              "island": {
                "_comment": "Only used when preset is custom. Layout changes need a new world.",
                "minWidth": 8, "maxWidth": 32,
                "minLength": 8, "maxLength": 32,
                "minThickness": 8, "maxThickness": 40,
                "minHGap": 4, "maxHGap": 16,
                "minVGap": 6, "maxVGap": 24,
                "minCount": 2, "maxCount": 5,
                "minOffset": -12, "maxOffset": 12,
                "regionHeight": 128,
                "density": 1.0,
                "shape": "natural"
              }
            }
            """;

    public record Loaded(IslandConfig layout, String preset, long customSeed, boolean protection, int endRadius,
                         boolean spawnSafety, String fluidMode, int fluidBudget,
                         List<String> errors) {
        public boolean ok() {
            return errors.isEmpty();
        }
    }

    private ConfigFile() {
    }

    public static Loaded parse(String text) {
        List<String> errors = new ArrayList<>();
        IslandConfig layout = IslandConfig.classic();
        String preset = "classic_3d";
        long seed = 0;
        boolean protection = true;
        int radius = 112;
        boolean spawn = true;
        String fluid = "controlled";
        int budget = 300;
        try {
            JsonObject root = JsonParser.parseString(text).getAsJsonObject();
            preset = str(root, "preset", preset);
            seed = root.has("customSeed") ? root.get("customSeed").getAsLong() : 0;
            protection = !root.has("progressionProtection") || root.get("progressionProtection").getAsBoolean();
            radius = root.has("endArenaRadius") ? root.get("endArenaRadius").getAsInt() : radius;
            spawn = !root.has("spawnSafety") || root.get("spawnSafety").getAsBoolean();
            fluid = str(root, "fluidMode", fluid);
            budget = root.has("fluidBudget") ? root.get("fluidBudget").getAsInt() : budget;
            if (!fluid.equals("natural") && !fluid.equals("contained") && !fluid.equals("controlled")) {
                errors.add("fluidMode must be natural, controlled or contained");
            }
            if (budget < 16 || budget > 100000) {
                errors.add("fluidBudget must be between 16 and 100000");
            }
            if (radius < 0 || radius > 1000) {
                errors.add("endArenaRadius must be between 0 and 1000");
            }
            if (preset.equals("custom")) {
                layout = custom(root.getAsJsonObject("island"));
            } else if (Presets.get(preset) != null) {
                layout = Presets.get(preset);
            } else {
                errors.add("unknown preset '" + preset + "'");
            }
            String problem = layout.validate();
            if (problem != null) {
                errors.add(problem);
            }
        } catch (RuntimeException e) {
            errors.add("could not read config: " + e.getMessage());
        }
        return new Loaded(layout, preset, seed, protection, radius, spawn, fluid, budget, errors);
    }

    private static String str(JsonObject o, String key, String fallback) {
        return o.has(key) ? o.get(key).getAsString() : fallback;
    }

    private static IslandConfig custom(JsonObject o) {
        IslandConfig d = IslandConfig.classic();
        if (o == null) {
            return d;
        }
        IslandConfig.Shape shape;
        try {
            shape = IslandConfig.Shape.valueOf(str(o, "shape", "natural").toUpperCase());
        } catch (IllegalArgumentException e) {
            throw new IllegalArgumentException("shape must be natural or rectangular");
        }
        return new IslandConfig(
                num(o, "minWidth", d.minWidth()), num(o, "maxWidth", d.maxWidth()),
                num(o, "minLength", d.minLength()), num(o, "maxLength", d.maxLength()),
                num(o, "minThickness", d.minThickness()), num(o, "maxThickness", d.maxThickness()),
                num(o, "minHGap", d.minHGap()), num(o, "maxHGap", d.maxHGap()),
                num(o, "minVGap", d.minVGap()), num(o, "maxVGap", d.maxVGap()),
                num(o, "minCount", d.minCount()), num(o, "maxCount", d.maxCount()),
                num(o, "minOffset", d.minOffset()), num(o, "maxOffset", d.maxOffset()),
                num(o, "regionHeight", d.regionHeight()),
                o.has("density") ? o.get("density").getAsDouble() : d.density(), shape);
    }

    private static int num(JsonObject o, String key, int fallback) {
        return o.has(key) ? o.get(key).getAsInt() : fallback;
    }

    /** Layout lock text stored in the world folder. */
    public static String lockText(IslandConfig c, long seedOverride) {
        return c + "|seed=" + seedOverride + "|v" + IslandConfig.ALGORITHM_VERSION;
    }
}
