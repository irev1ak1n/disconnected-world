package dev.disconnected.mod;

import dev.disconnected.core.IslandConfig;
import dev.disconnected.core.IslandField;
import net.fabricmc.api.ModInitializer;
import net.minecraft.server.level.ServerLevel;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.concurrent.ConcurrentHashMap;

public final class DisconnectedWorld implements ModInitializer {
    public static final String MOD_ID = "disconnectedworld";
    public static final Logger LOGGER = LoggerFactory.getLogger("DisconnectedWorld");

    private static final ConcurrentHashMap<String, IslandField> FIELDS = new ConcurrentHashMap<>();

    @Override
    public void onInitialize() {
        if (!Pipeline.isOrdered()) {
            throw new IllegalStateException("Disconnected World could not order its generation step; "
                    + "another mod probably replaces the chunk generation pipeline");
        }
        LOGGER.info("Disconnected World loaded");
    }

    /** One field per dimension and world seed; the layout is a pure function of both. */
    public static IslandField field(ServerLevel level, int minY, int maxY) {
        String dim = level.dimension().identifier().toString();
        String key = dim + "@" + level.getSeed();
        return FIELDS.computeIfAbsent(key, k -> new IslandField(IslandConfig.classic(), level.getSeed(), dim, minY, maxY));
    }
}
