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
              "preset": "varied",
              "customSeed": 0,
              "progressionProtection": true,
              "endArenaRadius": 112,
              "spawnSafety": true,
              "fluidMode": "controlled",
              "fluidBudget": 300,
              "island": {
                "_comment": "Only used when preset is custom. Layout changes need a new world. Add a types block for the ten island families.",
                "minWidth": 6, "maxWidth": 400,
                "minLength": 6, "maxLength": 400,
                "minThickness": 6, "maxThickness": 96,
                "minHGap": 8, "maxHGap": 24,
                "minVGap": 6, "maxVGap": 20,
                "regionHeight": 192,
                "density": 1.0,
                "clusterFrequency": 1.0,
                "types": {
                  "organic":   {"enabled": true, "weight": 20, "minWidth": 48, "maxWidth": 128, "minLength": 48, "maxLength": 128, "minThickness": 18, "maxThickness": 38},
                  "massive":   {"enabled": true, "weight": 15, "minWidth": 128, "maxWidth": 320, "minLength": 128, "maxLength": 320, "minThickness": 40, "maxThickness": 72},
                  "fractured": {"enabled": true, "weight": 15, "minWidth": 160, "maxWidth": 400, "minLength": 160, "maxLength": 400, "minThickness": 30, "maxThickness": 56},
                  "rugged":    {"enabled": true, "weight": 12, "minWidth": 80, "maxWidth": 180, "minLength": 80, "maxLength": 180, "minThickness": 34, "maxThickness": 64},
                  "cavern":    {"enabled": true, "weight": 9, "minWidth": 80, "maxWidth": 200, "minLength": 80, "maxLength": 200, "minThickness": 40, "maxThickness": 70},
                  "arch":      {"enabled": true, "weight": 7, "minWidth": 80, "maxWidth": 180, "minLength": 80, "maxLength": 180, "minThickness": 28, "maxThickness": 48},
                  "crescent":  {"enabled": true, "weight": 5, "minWidth": 100, "maxWidth": 220, "minLength": 100, "maxLength": 220, "minThickness": 22, "maxThickness": 40},
                  "cluster":   {"enabled": true, "weight": 7, "minWidth": 140, "maxWidth": 260, "minLength": 140, "maxLength": 260, "minThickness": 16, "maxThickness": 34},
                  "plateau":   {"enabled": true, "weight": 7, "minWidth": 100, "maxWidth": 240, "minLength": 100, "maxLength": 240, "minThickness": 16, "maxThickness": 30},
                  "fragment":  {"enabled": true, "weight": 3, "minWidth": 24, "maxWidth": 64, "minLength": 24, "maxLength": 64, "minThickness": 12, "maxThickness": 24}
                }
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
        IslandConfig layout = IslandConfig.varied();
        String preset = "varied";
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
        IslandConfig d = o != null && o.has("types") ? IslandConfig.varied() : IslandConfig.classic();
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
                o.has("density") ? o.get("density").getAsDouble() : d.density(), shape, mixOf(o, d.mix()));
    }

    private static Mix mixOf(JsonObject o, Mix fallback) {
        if (fallback == null) {
            return null;
        }
        Mix mix = fallback;
        if (o.has("clusterFrequency")) {
            mix = mix.withClusterFrequency(o.get("clusterFrequency").getAsDouble());
        }
        if (o.has("types")) {
            JsonObject types = o.getAsJsonObject("types");
            for (String key : types.keySet()) {
                IslandType type = IslandType.byKey(key);
                if (type == null) {
                    throw new IllegalArgumentException("unknown island type '" + key + "'");
                }
                JsonObject t = types.getAsJsonObject(key);
                TypeSettings d = mix.of(type);
                mix = mix.with(type, new TypeSettings(
                        !t.has("enabled") || t.get("enabled").getAsBoolean(),
                        num(t, "weight", d.weight()),
                        num(t, "minWidth", d.minWidth()), num(t, "maxWidth", d.maxWidth()),
                        num(t, "minLength", d.minLength()), num(t, "maxLength", d.maxLength()),
                        num(t, "minThickness", d.minThickness()), num(t, "maxThickness", d.maxThickness())));
            }
        }
        return mix;
    }

    /** The island block of a config file that reproduces a layout exactly. */
    public static JsonObject islandJson(IslandConfig c) {
        JsonObject o = new JsonObject();
        o.addProperty("minWidth", c.minWidth());
        o.addProperty("maxWidth", c.maxWidth());
        o.addProperty("minLength", c.minLength());
        o.addProperty("maxLength", c.maxLength());
        o.addProperty("minThickness", c.minThickness());
        o.addProperty("maxThickness", c.maxThickness());
        o.addProperty("minHGap", c.minHGap());
        o.addProperty("maxHGap", c.maxHGap());
        o.addProperty("minVGap", c.minVGap());
        o.addProperty("maxVGap", c.maxVGap());
        o.addProperty("regionHeight", c.regionHeight());
        o.addProperty("density", c.density());
        o.addProperty("shape", c.shape().name().toLowerCase());
        if (c.mixed()) {
            o.addProperty("clusterFrequency", c.mix().clusterFrequency());
            JsonObject types = new JsonObject();
            for (IslandType type : IslandType.values()) {
                if (type == IslandType.LEGACY) {
                    continue;
                }
                TypeSettings t = c.mix().of(type);
                JsonObject e = new JsonObject();
                e.addProperty("enabled", t.enabled());
                e.addProperty("weight", t.weight());
                e.addProperty("minWidth", t.minWidth());
                e.addProperty("maxWidth", t.maxWidth());
                e.addProperty("minLength", t.minLength());
                e.addProperty("maxLength", t.maxLength());
                e.addProperty("minThickness", t.minThickness());
                e.addProperty("maxThickness", t.maxThickness());
                types.add(type.key(), e);
            }
            o.add("types", types);
        } else {
            o.addProperty("minCount", c.minCount());
            o.addProperty("maxCount", c.maxCount());
            o.addProperty("minOffset", c.minOffset());
            o.addProperty("maxOffset", c.maxOffset());
        }
        return o;
    }

    private static int num(JsonObject o, String key, int fallback) {
        return o.has(key) ? o.get(key).getAsInt() : fallback;
    }

    /** Layout lock text stored in the world folder. */
    public static String lockText(IslandConfig c, long seedOverride) {
        return c + "|seed=" + seedOverride + "|v" + IslandConfig.ALGORITHM_VERSION;
    }
}
