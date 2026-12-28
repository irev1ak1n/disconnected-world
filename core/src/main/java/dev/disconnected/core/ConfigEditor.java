package dev.disconnected.core;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.google.gson.JsonPrimitive;

import java.util.List;

/** Edits config text for the /disconnectedworld config commands; nothing is returned unless the result is valid. */
public final class ConfigEditor {
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();

    private ConfigEditor() {
    }

    /** Sets one value, e.g. "types.organic.weight" = "40" or "density" = "0.8"; returns the new file text. */
    public static String set(String text, String path, String value) {
        JsonObject root = JsonParser.parseString(text).getAsJsonObject();
        JsonObject island = customIsland(text, root);
        String[] parts = path.split("\\.");
        JsonObject target;
        String key;
        if (parts.length == 3 && parts[0].equals("types")) {
            if (IslandType.byKey(parts[1]) == null) {
                throw new IllegalArgumentException("unknown island type '" + parts[1] + "'");
            }
            target = island.getAsJsonObject("types").getAsJsonObject(parts[1]);
            key = parts[2];
        } else if (parts.length == 2 && parts[0].equals("island")) {
            target = island;
            key = parts[1];
        } else if (parts.length == 1 && (island.has(parts[0]))) {
            target = island;
            key = parts[0];
        } else if (parts.length == 1 && List.of("progressionProtection", "endArenaRadius", "spawnSafety",
                "fluidMode", "fluidBudget", "customSeed").contains(parts[0])) {
            target = root;
            key = parts[0];
        } else {
            throw new IllegalArgumentException("unknown setting '" + path + "'");
        }
        if (!target.has(key)) {
            throw new IllegalArgumentException("unknown setting '" + path + "'");
        }
        target.add(key, parse(value, target.get(key)));
        return validated(root);
    }

    /** Switches the layout back to the default varied preset and keeps the other settings. */
    public static String resetLayout(String text) {
        JsonObject root = JsonParser.parseString(text).getAsJsonObject();
        root.addProperty("preset", "varied");
        root.remove("customSeed");
        root.addProperty("customSeed", 0);
        JsonObject island = JsonParser.parseString(ConfigFile.DEFAULT_TEXT).getAsJsonObject().getAsJsonObject("island");
        root.add("island", island);
        return validated(root);
    }

    private static JsonObject customIsland(String text, JsonObject root) {
        ConfigFile.Loaded loaded = ConfigFile.parse(text);
        if (!loaded.errors().isEmpty() && !loaded.preset().equals("custom")) {
            throw new IllegalArgumentException("the current config is invalid: " + String.join("; ", loaded.errors()));
        }
        if (!loaded.preset().equals("custom")) {
            root.addProperty("preset", "custom");
            root.add("island", ConfigFile.islandJson(loaded.layout()));
        }
        return root.getAsJsonObject("island");
    }

    private static JsonElement parse(String value, JsonElement old) {
        if (old.isJsonPrimitive() && old.getAsJsonPrimitive().isBoolean()) {
            if (!value.equals("true") && !value.equals("false")) {
                throw new IllegalArgumentException("expected true or false");
            }
            return new JsonPrimitive(Boolean.parseBoolean(value));
        }
        if (old.isJsonPrimitive() && old.getAsJsonPrimitive().isNumber()) {
            try {
                return new JsonPrimitive(value.contains(".") ? (Number) Double.valueOf(value) : (Number) Long.valueOf(value));
            } catch (NumberFormatException e) {
                throw new IllegalArgumentException("expected a number");
            }
        }
        return new JsonPrimitive(value);
    }

    private static String validated(JsonObject root) {
        String out = GSON.toJson(root) + "\n";
        ConfigFile.Loaded loaded = ConfigFile.parse(out);
        if (!loaded.ok()) {
            throw new IllegalArgumentException(String.join("; ", loaded.errors()));
        }
        return out;
    }
}
