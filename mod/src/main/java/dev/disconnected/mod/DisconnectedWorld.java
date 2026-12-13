package dev.disconnected.mod;

import dev.disconnected.core.ConfigFile;
import dev.disconnected.core.IslandConfig;
import dev.disconnected.core.IslandField;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.storage.LevelResource;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.concurrent.ConcurrentHashMap;

public final class DisconnectedWorld implements ModInitializer {
    public static final String MOD_ID = "disconnectedworld";
    public static final Logger LOGGER = LoggerFactory.getLogger("DisconnectedWorld");

    /** What the running world uses: a layout frozen per world plus reloadable gameplay switches. */
    public record Settings(IslandConfig layout, long customSeed, boolean protection, int endRadius,
                           boolean spawnSafety, String fluidMode, int fluidBudget) {
    }

    private static final ConcurrentHashMap<String, IslandField> FIELDS = new ConcurrentHashMap<>();
    private static volatile Settings settings = new Settings(IslandConfig.classic(), 0, true, 112, true, "controlled", 300);

    @Override
    public void onInitialize() {
        if (!Pipeline.isOrdered()) {
            throw new IllegalStateException("Disconnected World could not order its generation step; "
                    + "another mod probably replaces the chunk generation pipeline");
        }
        ServerLifecycleEvents.SERVER_STARTING.register(server -> {
            FIELDS.clear();
            settings = load(server.getWorldPath(LevelResource.ROOT));
        });
        ServerLifecycleEvents.SERVER_STARTED.register(SpawnSafety::apply);
        ServerPlayConnectionEvents.JOIN.register((handler, sender, server) -> SpawnSafety.onJoin(handler.getPlayer()));
        CommandRegistrationCallback.EVENT.register((dispatcher, registries, environment) ->
                Commands.register(dispatcher));
        LOGGER.info("Disconnected World loaded");
    }

    static void apply(Settings next) {
        settings = next;
    }

    public static Settings settings() {
        return settings;
    }

    // The layout is written next to the world on first start; later config edits cannot move terrain.
    static Settings load(Path worldDir) {
        Path file = FabricLoader.getInstance().getConfigDir().resolve("disconnectedworld.json");
        try {
            if (!Files.exists(file)) {
                Files.writeString(file, ConfigFile.DEFAULT_TEXT, StandardCharsets.UTF_8);
            }
            ConfigFile.Loaded loaded = ConfigFile.parse(Files.readString(file, StandardCharsets.UTF_8));
            if (!loaded.ok()) {
                throw new IllegalStateException("invalid " + file + ": " + String.join("; ", loaded.errors())
                        + ". The file was not changed; fix it and start again.");
            }
            Path lock = worldDir.resolve("disconnectedworld-layout.txt");
            IslandConfig layout = loaded.layout();
            long seed = loaded.customSeed();
            if (Files.exists(lock)) {
                String[] parts = Files.readString(lock, StandardCharsets.UTF_8).trim().split("\\|");
                IslandConfig stored = IslandConfig.decode(parts[0]);
                long storedSeed = Long.parseLong(parts[1]);
                if (!stored.equals(layout) || storedSeed != seed) {
                    LOGGER.warn("Island layout settings in the config differ from this world's stored layout; "
                            + "keeping the stored layout. Create a new world to use the new settings.");
                }
                layout = stored;
                seed = storedSeed;
            } else {
                Files.writeString(lock, layout.encode() + "|" + seed + "\n", StandardCharsets.UTF_8);
            }
            return new Settings(layout, seed, loaded.protection(), loaded.endRadius(), loaded.spawnSafety(), loaded.fluidMode(), loaded.fluidBudget());
        } catch (IOException e) {
            throw new IllegalStateException("could not read Disconnected World settings", e);
        }
    }

    /** One field per dimension and world seed; the layout is a pure function of both. */
    public static IslandField field(ServerLevel level, int minY, int maxY) {
        String dim = level.dimension().identifier().toString();
        Settings s = settings;
        long seed = s.customSeed() != 0 ? s.customSeed() : level.getSeed();
        return FIELDS.computeIfAbsent(dim + "@" + seed, k -> new IslandField(s.layout(), seed, dim, minY, maxY));
    }
}
