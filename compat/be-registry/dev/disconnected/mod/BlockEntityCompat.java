package dev.disconnected.mod;

import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.chunk.ProtoChunk;

final class BlockEntityCompat {
    private BlockEntityCompat() {
    }

    static CompoundTag save(ProtoChunk proto, BlockPos pos, ServerLevel level) {
        return proto.getBlockEntityNbtForSaving(pos, level.registryAccess());
    }
}
