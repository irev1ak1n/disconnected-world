package dev.disconnected.mod;

import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.storage.LevelData;
import java.util.Set;

final class SpawnCompat {
    private SpawnCompat() {
    }

    static void setSpawn(ServerLevel level, BlockPos pos) {
        level.getServer().setRespawnData(LevelData.RespawnData.of(Level.OVERWORLD, pos, 0.0f, 0.0f));
    }

    static BlockPos spawn(MinecraftServer server) {
        return server.getRespawnData().pos();
    }

    static void teleport(ServerPlayer player, ServerLevel level, BlockPos pos) {
        player.teleportTo(level, pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5, Set.of(), player.getYRot(),
                player.getXRot(), true);
    }
}
