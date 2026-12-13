package dev.disconnected.mod;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.storage.LevelData;

final class SpawnCompat {
    private SpawnCompat() {
    }

    static void setSpawn(ServerLevel level, BlockPos pos) {
        level.getServer().setRespawnData(LevelData.RespawnData.of(Level.OVERWORLD, pos, 0.0f, 0.0f));
    }
}
