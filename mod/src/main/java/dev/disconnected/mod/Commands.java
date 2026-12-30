package dev.disconnected.mod;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.builder.RequiredArgumentBuilder;
import dev.disconnected.core.ConfigEditor;
import dev.disconnected.core.ConfigFile;
import dev.disconnected.core.Island;
import dev.disconnected.core.IslandField;
import dev.disconnected.core.IslandType;
import dev.disconnected.core.Mix;
import dev.disconnected.core.TypeSettings;
import dev.disconnected.core.Presets;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.phys.Vec3;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.List;

final class Commands {
    private static final int MAX_LOCATE_RADIUS = 1024;

    private Commands() {
    }

    static void register(CommandDispatcher<CommandSourceStack> dispatcher) {
        LiteralArgumentBuilder<CommandSourceStack> root = literal("disconnectedworld")
                .requires(Compat.requires(() -> 2));
        root.then(literal("help").executes(c -> reply(c.getSource(), String.join("\n",
                "/disconnectedworld status - settings in use",
                "/disconnectedworld inspect - island at your position",
                "/disconnectedworld stats - generation counters",
                "/disconnectedworld preset - available presets (a new world is needed to change the layout)",
                "/disconnectedworld reload - re-read the reloadable settings",
                "/disconnectedworld types - island types, weights and sizes in use",
                "/disconnectedworld config show - the config file",
                "/disconnectedworld config set <setting> <value> - edit the config for NEW worlds, e.g. types.organic.weight 40",
                "/disconnectedworld config reset - default layout for new worlds",
                "/disconnectedworld locate [surface|underground|deep|organic|massive|fragment|rugged|cluster] [radius] - nearest island"))));
        root.then(literal("status").executes(c -> status(c.getSource())));
        root.then(literal("inspect").executes(c -> inspect(c.getSource())));
        root.then(literal("stats").executes(c -> stats(c.getSource())));
        root.then(literal("preset").executes(c -> reply(c.getSource(), "Presets: "
                + String.join(", ", Presets.names()) + ", custom. In use: "
                + DisconnectedWorld.settings().layout().encode())));
        root.then(literal("reload").executes(c -> reload(c.getSource())));
        root.then(literal("types").executes(c -> types(c.getSource())));
        root.then(literal("config")
                .then(literal("show").executes(c -> configShow(c.getSource())))
                .then(literal("reset").executes(c -> configReset(c.getSource())))
                .then(literal("set")
                        .then(RequiredArgumentBuilder.<CommandSourceStack, String>argument("setting",
                                        StringArgumentType.word())
                                .suggests((ctx, b) -> {
                                    for (String k : SETTINGS) {
                                        b.suggest(k);
                                    }
                                    return b.buildFuture();
                                })
                                .then(RequiredArgumentBuilder.<CommandSourceStack, String>argument("value",
                                                StringArgumentType.word())
                                        .executes(c -> configSet(c.getSource(), StringArgumentType.getString(c, "setting"),
                                                StringArgumentType.getString(c, "value")))))));
        root.then(literal("locate")
                .executes(c -> locate(c.getSource(), "any", 256))
                .then(RequiredArgumentBuilder.<CommandSourceStack, String>argument("kind", StringArgumentType.word())
                        .suggests((ctx, b) -> {
                            for (String k : List.of("surface", "underground", "deep", "organic", "massive", "fragment", "rugged",
                                    "cluster", "fractured", "cavern", "arch", "crescent", "plateau")) {
                                b.suggest(k);
                            }
                            return b.buildFuture();
                        })
                        .executes(c -> locate(c.getSource(), StringArgumentType.getString(c, "kind"), 256))
                        .then(RequiredArgumentBuilder.<CommandSourceStack, Integer>argument("radius",
                                        IntegerArgumentType.integer(16, MAX_LOCATE_RADIUS))
                                .executes(c -> locate(c.getSource(), StringArgumentType.getString(c, "kind"),
                                        IntegerArgumentType.getInteger(c, "radius"))))));
        dispatcher.register(root);
    }

    private static final List<String> SETTINGS = buildSettings();

    private static List<String> buildSettings() {
        List<String> out = new java.util.ArrayList<>();
        for (IslandType t : IslandType.values()) {
            if (t != IslandType.LEGACY) {
                for (String f : List.of("enabled", "weight", "minWidth", "maxWidth", "minLength", "maxLength",
                        "minThickness", "maxThickness")) {
                    out.add("types." + t.key() + "." + f);
                }
            }
        }
        out.addAll(List.of("density", "clusterFrequency", "microFrequency", "traversalSpacing", "regionalClustering", "minHGap", "maxHGap", "minVGap", "maxVGap",
                "progressionProtection", "spawnSafety", "fluidMode", "fluidBudget", "endArenaRadius"));
        return List.copyOf(out);
    }

    private static java.nio.file.Path configFile() {
        return net.fabricmc.loader.api.FabricLoader.getInstance().getConfigDir().resolve("disconnectedworld.json");
    }

    private static int types(CommandSourceStack source) {
        Mix mix = DisconnectedWorld.settings().layout().mix();
        if (mix == null) {
            return reply(source, "This world uses an older single-shape layout; island types need the varied layout.");
        }
        String dim = Compat.dimensionId(source.getLevel());
        double total = 0;
        for (IslandType t : IslandType.values()) {
            if (t != IslandType.LEGACY) {
                total += mix.effectiveWeight(t, dim);
            }
        }
        StringBuilder sb = new StringBuilder("Island types in this world (this dimension):");
        for (IslandType t : IslandType.values()) {
            if (t == IslandType.LEGACY) {
                continue;
            }
            TypeSettings s = mix.of(t);
            sb.append(String.format("%n%s: %s, weight %d (%.0f%% of selections), width %d-%d, length %d-%d, thickness %d-%d",
                    t.key(), s.enabled() ? "on" : "off", s.weight(),
                    total == 0 ? 0 : 100 * mix.effectiveWeight(t, dim) / total, s.minWidth(), s.maxWidth(),
                    s.minLength(), s.maxLength(), s.minThickness(), s.maxThickness()));
        }
        sb.append(String.format("%ncluster frequency %.2f, density %.2f, micro frequency %.2f, traversal spacing %.2f, "
                + "regional clustering %.2f", mix.clusterFrequency(), DisconnectedWorld.settings().layout().density(),
                mix.microFrequency(), mix.traversalSpacing(), mix.regionalClustering()));
        return reply(source, sb.toString());
    }

    private static int configShow(CommandSourceStack source) {
        try {
            return reply(source, Files.readString(configFile(), StandardCharsets.UTF_8));
        } catch (IOException e) {
            return reply(source, "Could not read the config file: " + e.getMessage());
        }
    }

    // Edits only the file; the running world keeps its stored layout, so no generated chunk can change.
    private static int configSet(CommandSourceStack source, String setting, String value) {
        try {
            String next = ConfigEditor.set(Files.readString(configFile(), StandardCharsets.UTF_8), setting, value);
            Files.writeString(configFile(), next, StandardCharsets.UTF_8);
            return reply(source, "Saved " + setting + " = " + value + ". Layout settings apply to NEW worlds only; "
                    + "this world keeps its stored layout. Use /disconnectedworld reload for the reloadable ones.");
        } catch (IllegalArgumentException e) {
            return reply(source, "Not changed: " + e.getMessage());
        } catch (IOException e) {
            return reply(source, "Could not write the config file: " + e.getMessage());
        }
    }

    private static int configReset(CommandSourceStack source) {
        try {
            String next = ConfigEditor.resetLayout(Files.readString(configFile(), StandardCharsets.UTF_8));
            Files.writeString(configFile(), next, StandardCharsets.UTF_8);
            return reply(source, "Layout settings reset to the default varied layout for NEW worlds. "
                    + "This world keeps its stored layout.");
        } catch (IllegalArgumentException e) {
            return reply(source, "Not changed: " + e.getMessage());
        } catch (IOException e) {
            return reply(source, "Could not write the config file: " + e.getMessage());
        }
    }

    private static LiteralArgumentBuilder<CommandSourceStack> literal(String name) {
        return LiteralArgumentBuilder.literal(name);
    }

    private static int reply(CommandSourceStack source, String text) {
        source.sendSuccess(() -> Component.literal(text), false);
        return 1;
    }

    private static IslandField field(ServerLevel level) {
        return DisconnectedWorld.field(level, ChunkCompat.minY(level), ChunkCompat.minY(level) + level.getHeight());
    }

    // Original terrain band the island copies: surface near sea level, underground above 0, deep below.
    static String category(Island island) {
        if (island.surface()) {
            return "surface";
        }
        int top = island.maxY() - island.lift();
        int bottom = island.minY() - island.lift();
        if (top > 62 && bottom > -8) {
            return "surface";
        }
        return bottom < -4 && top < 8 ? "deep" : "underground";
    }

    private static int status(CommandSourceStack source) {
        DisconnectedWorld.Settings s = DisconnectedWorld.settings();
        int version = s.layout().mixed() ? s.layout().mix().version() : 0;
        String generator = switch (version) {
            case 5 -> "generator: landscape v5 (micro islands, stepping-stone chains, archipelago regions, 28 families)";
            case 4 -> "generator: landscape v4 (28 island families, size classes, regional density, carved caverns)";
            case 3 -> "generator: landscape v3 (ten island families, sculpted relief, carved caverns)";
            case 2 -> "generator: terrain-aware v2 (stored layout of an older world)";
            case 1 -> "generator: sliced terrain v1 (stored layout of an older world)";
            default -> "generator: legacy single-shape layout";
        };
        return reply(source, generator + "; layout " + s.layout().encode() + ", custom seed " + s.customSeed()
                + ", progression protection " + s.protection() + ", End arena radius " + s.endRadius()
                + ", fluids " + s.fluidMode() + " (budget " + s.fluidBudget() + "/tick)");
    }

    private static int inspect(CommandSourceStack source) {
        ServerLevel level = source.getLevel();
        Vec3 p = source.getPosition();
        BlockPos pos = BlockPos.containing(p);
        IslandField field = field(level);
        Island island = field.islandAt(pos.getX(), pos.getY(), pos.getZ());
        if (island == null) {
            return reply(source, "Void here. Nearest islands: /disconnectedworld locate");
        }
        return reply(source, String.format(
                "Island %x in cell %d,%d region %d: x %d..%d, y %d..%d, z %d..%d (%dx%dx%d), category %s, "
                        + "terrain copied from y %d..%d (lift %d), type %s, biome %s, protection %s",
                island.id(), island.cellX(), island.cellZ(), island.region(), island.minX(), island.maxX() - 1,
                island.minY(), island.maxY() - 1, island.minZ(), island.maxZ() - 1, island.width(), island.thickness(),
                island.length(), category(island), island.minY() - island.lift(), island.maxY() - island.lift() - 1,
                island.lift(), island.type().key(),
                level.getBiome(pos).unwrapKey().map(Compat::keyId).orElse("unknown"),
                DisconnectedWorld.settings().protection() ? "on" : "off"));
    }

    private static int stats(CommandSourceStack source) {
        long n = ChunkProcessor.CHUNKS.get();
        return reply(source, "Chunks processed " + n + ", average "
                + (n == 0 ? 0 : ChunkProcessor.NANOS.get() / n / 1000) + " us, slowest "
                + ChunkProcessor.SLOWEST.get() / 1000 + " us, fluid ticks deferred " + FluidBudget.deferredCount());
    }

    private static int reload(CommandSourceStack source) {
        try {
            var file = net.fabricmc.loader.api.FabricLoader.getInstance().getConfigDir().resolve("disconnectedworld.json");
            ConfigFile.Loaded loaded = ConfigFile.parse(Files.readString(file, StandardCharsets.UTF_8));
            if (!loaded.ok()) {
                return reply(source, "Config not applied: " + String.join("; ", loaded.errors()));
            }
            DisconnectedWorld.Settings old = DisconnectedWorld.settings();
            DisconnectedWorld.apply(new DisconnectedWorld.Settings(old.layout(), old.customSeed(),
                    loaded.protection(), loaded.endRadius(), loaded.spawnSafety(), loaded.fluidMode(), loaded.fluidBudget()));
            return reply(source, "Reloaded protection settings. Layout changes need a new world.");
        } catch (IOException e) {
            return reply(source, "Could not read the config file: " + e.getMessage());
        }
    }

    // Reads only the layout function; no chunk is generated.
    private static int locate(CommandSourceStack source, String kind, int radius) {
        if (!List.of("any", "surface", "underground", "deep", "organic", "massive", "fragment", "rugged", "cluster")
                .contains(kind)) {
            return reply(source, "Unknown kind " + kind);
        }
        BlockPos at = BlockPos.containing(source.getPosition());
        IslandField field = field(source.getLevel());
        Island best = null;
        double bestDistance = Double.MAX_VALUE;
        for (Island island : field.inArea(at.getX() - radius, at.getZ() - radius, at.getX() + radius,
                at.getZ() + radius)) {
            if (!kind.equals("any") && !category(island).equals(kind) && !island.type().key().equals(kind)) {
                continue;
            }
            double dx = (island.minX() + island.maxX()) / 2.0 - at.getX();
            double dy = (island.minY() + island.maxY()) / 2.0 - at.getY();
            double dz = (island.minZ() + island.maxZ()) / 2.0 - at.getZ();
            double d = dx * dx + dy * dy + dz * dz;
            if (d < bestDistance) {
                bestDistance = d;
                best = island;
            }
        }
        if (best == null) {
            return reply(source, "No " + kind + " island within " + radius + " blocks");
        }
        return reply(source, String.format("Nearest %s %s island: center %d, %d, %d (%dx%dx%d), %d blocks away",
                best.type().key(), category(best), (best.minX() + best.maxX()) / 2, (best.minY() + best.maxY()) / 2,
                (best.minZ() + best.maxZ()) / 2, best.width(), best.thickness(), best.length(),
                Math.round(Math.sqrt(bestDistance))));
    }
}
