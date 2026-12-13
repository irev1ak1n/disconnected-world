package dev.disconnected.mod;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.builder.RequiredArgumentBuilder;
import dev.disconnected.core.ConfigFile;
import dev.disconnected.core.Island;
import dev.disconnected.core.IslandField;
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
                "/disconnectedworld locate [surface|underground|deep] [radius] - nearest island"))));
        root.then(literal("status").executes(c -> status(c.getSource())));
        root.then(literal("inspect").executes(c -> inspect(c.getSource())));
        root.then(literal("stats").executes(c -> stats(c.getSource())));
        root.then(literal("preset").executes(c -> reply(c.getSource(), "Presets: "
                + String.join(", ", Presets.names()) + ", custom. In use: "
                + DisconnectedWorld.settings().layout().encode())));
        root.then(literal("reload").executes(c -> reload(c.getSource())));
        root.then(literal("locate")
                .executes(c -> locate(c.getSource(), "any", 256))
                .then(RequiredArgumentBuilder.<CommandSourceStack, String>argument("kind", StringArgumentType.word())
                        .suggests((ctx, b) -> {
                            for (String k : List.of("surface", "underground", "deep")) {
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

    private static LiteralArgumentBuilder<CommandSourceStack> literal(String name) {
        return LiteralArgumentBuilder.literal(name);
    }

    private static int reply(CommandSourceStack source, String text) {
        source.sendSuccess(() -> Component.literal(text), false);
        return 1;
    }

    private static IslandField field(ServerLevel level) {
        return DisconnectedWorld.field(level, level.getMinY(), level.getMinY() + level.getHeight());
    }

    // Original terrain band the island copies: surface near sea level, underground above 0, deep below.
    static String category(Island island) {
        int top = island.maxY() - island.lift();
        int bottom = island.minY() - island.lift();
        if (top > 62 && bottom > -8) {
            return "surface";
        }
        return bottom < -4 && top < 8 ? "deep" : "underground";
    }

    private static int status(CommandSourceStack source) {
        DisconnectedWorld.Settings s = DisconnectedWorld.settings();
        return reply(source, "Layout " + s.layout().encode() + ", custom seed " + s.customSeed()
                + ", progression protection " + s.protection() + ", End arena radius " + s.endRadius()
                + ", fluids " + s.fluidMode() + " (budget " + s.fluidBudget() + "/tick)");
    }

    private static int inspect(CommandSourceStack source) {
        ServerLevel level = source.getLevel();
        Vec3 p = source.getPosition();
        BlockPos pos = BlockPos.containing(p);
        IslandField field = field(level);
        Island island = field.islandAt(pos.getX(), pos.getY(), pos.getZ());
        int cellX = Math.floorDiv(pos.getX(), field.config().maxWidth() + field.config().maxHGap());
        int cellZ = Math.floorDiv(pos.getZ(), field.config().maxLength() + field.config().maxHGap());
        if (island == null) {
            return reply(source, "Void region (cell " + cellX + ", " + cellZ + "). Nearest islands: /disconnectedworld locate");
        }
        return reply(source, String.format(
                "Island %x in cell %d,%d region %d: x %d..%d, y %d..%d, z %d..%d (%dx%dx%d), category %s, "
                        + "terrain copied from y %d..%d (lift %d), shape %s, biome %s, protection %s",
                island.id(), island.cellX(), island.cellZ(), island.region(), island.minX(), island.maxX() - 1,
                island.minY(), island.maxY() - 1, island.minZ(), island.maxZ() - 1, island.width(), island.thickness(),
                island.length(), category(island), island.minY() - island.lift(), island.maxY() - island.lift() - 1,
                island.lift(), field.config().shape(),
                level.getBiome(pos).unwrapKey().map(k -> k.identifier().toString()).orElse("unknown"),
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
        if (!List.of("any", "surface", "underground", "deep").contains(kind)) {
            return reply(source, "Unknown kind " + kind);
        }
        BlockPos at = BlockPos.containing(source.getPosition());
        IslandField field = field(source.getLevel());
        Island best = null;
        double bestDistance = Double.MAX_VALUE;
        for (Island island : field.inArea(at.getX() - radius, at.getZ() - radius, at.getX() + radius,
                at.getZ() + radius)) {
            if (!kind.equals("any") && !category(island).equals(kind)) {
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
        return reply(source, String.format("Nearest %s island: center %d, %d, %d (%dx%dx%d), %d blocks away",
                category(best), (best.minX() + best.maxX()) / 2, (best.minY() + best.maxY()) / 2,
                (best.minZ() + best.maxZ()) / 2, best.width(), best.thickness(), best.length(),
                Math.round(Math.sqrt(bestDistance))));
    }
}
