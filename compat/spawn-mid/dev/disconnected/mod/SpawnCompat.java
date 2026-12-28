package dev.disconnected.mod;

import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;

final class SpawnCompat {
    private SpawnCompat() {
    }

    static void setSpawn(ServerLevel level, BlockPos pos) {
        level.setDefaultSpawnPos(pos, 0.0f);
    }

    static BlockPos spawn(MinecraftServer server) {
        return server.overworld().getSharedSpawnPos();
    }

    static void teleport(ServerPlayer player, ServerLevel level, BlockPos pos) {
        player.teleportTo(level, pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5, java.util.Set.of(), player.getYRot(), player.getXRot(), true);
    }
}
