package dev.disconnected.mod;

import dev.disconnected.core.IslandField;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.ImposterProtoChunk;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.level.chunk.ProtoChunk;
import net.minecraft.world.level.levelgen.Heightmap;

import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;

/**
 * Runs after the chunk and its neighbours have finished features and before lighting.
 * Everything outside the island mask is replaced with air, so later stages cannot refill the gaps.
 */
public final class ChunkProcessor {
    private static final BlockState AIR = Blocks.AIR.defaultBlockState();

    private ChunkProcessor() {
    }

    public static void process(ServerLevel level, ChunkAccess chunk) {
        if (!(chunk instanceof ProtoChunk proto) || chunk instanceof ImposterProtoChunk
                || Pipeline.isPastGeneration(chunk)) {
            return;
        }
        int minY = ChunkCompat.minY(chunk);
        int maxY = minY + chunk.getHeight();
        IslandField field = DisconnectedWorld.field(level, minY, maxY);
        int chunkX = PosCompat.x(chunk.getPos());
        int chunkZ = PosCompat.z(chunk.getPos());
        IslandField.ColumnRanges mask = field.columns(chunkX, chunkZ);

        LevelChunkSection[] sections = chunk.getSections();
        int minSection = ChunkCompat.minSectionY(chunk);
        List<BlockPos> cleared = new ArrayList<>();
        try {
            for (int s = 0; s < sections.length; s++) {
                LevelChunkSection section = sections[s];
                if (section.hasOnlyAir()) {
                    continue;
                }
                int baseY = (minSection + s) << 4;
                section.acquire();
                try {
                    for (int lz = 0; lz < 16; lz++) {
                        for (int lx = 0; lx < 16; lx++) {
                            int column = lz << 4 | lx;
                            for (int ly = 0; ly < 16; ly++) {
                                BlockState old = section.getBlockState(lx, ly, lz);
                                if (old.isAir() || mask.keeps(column, baseY + ly)) {
                                    continue;
                                }
                                section.setBlockState(lx, ly, lz, AIR, false);
                                if (old.hasBlockEntity()) {
                                    cleared.add(new BlockPos((chunkX << 4) + lx, baseY + ly, (chunkZ << 4) + lz));
                                }
                            }
                        }
                    }
                } finally {
                    section.release();
                }
            }
        } finally {
            for (BlockPos pos : cleared) {
                proto.removeBlockEntity(pos);
            }
            Heightmap.primeHeightmaps(chunk, EnumSet.of(Heightmap.Types.MOTION_BLOCKING,
                    Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, Heightmap.Types.OCEAN_FLOOR,
                    Heightmap.Types.WORLD_SURFACE));
            ChunkCompat.markUnsaved(chunk);
        }
    }
}
