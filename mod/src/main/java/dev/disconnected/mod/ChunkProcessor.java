package dev.disconnected.mod;

import dev.disconnected.core.IslandField;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.ImposterProtoChunk;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.level.chunk.PalettedContainer;
import net.minecraft.world.level.chunk.ProtoChunk;
import net.minecraft.world.level.levelgen.Heightmap;

import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;

/**
 * Runs after the chunk and its neighbours have finished features and before lighting.
 * The finished vanilla column is rebuilt from the island mask: every kept block is copied from its
 * source height (destination minus lift) and everything else becomes air, so later stages cannot
 * refill the gaps. The mask is a pure function of position, so neighbouring chunks always agree.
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
        int height = chunk.getHeight();
        IslandField field = DisconnectedWorld.field(level, minY, minY + height);
        int chunkX = PosCompat.x(chunk.getPos());
        int chunkZ = PosCompat.z(chunk.getPos());
        IslandField.ColumnRanges mask = field.columns(chunkX, chunkZ);

        LevelChunkSection[] sections = chunk.getSections();
        int minSection = ChunkCompat.minSectionY(chunk);
        List<BlockPos> blockEntities = new ArrayList<>(proto.getBlockEntities().keySet());
        blockEntities.addAll(proto.getBlockEntityNbts().keySet());

        for (LevelChunkSection section : sections) {
            section.acquire();
        }
        try {
            BlockState[] source = new BlockState[height];
            BlockState[] result = new BlockState[height];
            for (int lz = 0; lz < 16; lz++) {
                for (int lx = 0; lx < 16; lx++) {
                    int column = lz << 4 | lx;
                    boolean any = false;
                    for (int i = 0; i < height; i++) {
                        int y = minY + i;
                        BlockState state = sections[(y >> 4) - minSection].getBlockState(lx, y & 15, lz);
                        source[i] = state;
                        any |= !state.isAir();
                        result[i] = AIR;
                    }
                    if (!any) {
                        continue;
                    }
                    for (int r = 0; r < mask.count(column); r++) {
                        int lift = mask.lift(column, r);
                        for (int y = mask.lo(column, r); y < mask.hi(column, r); y++) {
                            int from = y - lift - minY;
                            if (from >= 0 && from < height && y >= minY && y - minY < height) {
                                result[y - minY] = source[from];
                            }
                        }
                    }
                    for (int i = 0; i < height; i++) {
                        if (result[i] != source[i]) {
                            int y = minY + i;
                            sections[(y >> 4) - minSection].setBlockState(lx, y & 15, lz, result[i], false);
                        }
                    }
                }
            }
            shiftBiomes(sections, mask, minY, height, minSection);
        } finally {
            for (LevelChunkSection section : sections) {
                section.release();
            }
            // Block entities of moved or removed blocks no longer match their block.
            for (BlockPos pos : blockEntities) {
                int column = (pos.getZ() & 15) << 4 | (pos.getX() & 15);
                BlockState now = sections[(pos.getY() >> 4) - minSection]
                        .getBlockState(pos.getX() & 15, pos.getY() & 15, pos.getZ() & 15);
                if (!now.hasBlockEntity() || mask.find(column, pos.getY()) < 0 || mask.lift(column,
                        mask.find(column, pos.getY())) != 0) {
                    proto.removeBlockEntity(pos);
                }
            }
            Heightmap.primeHeightmaps(chunk, EnumSet.of(Heightmap.Types.MOTION_BLOCKING,
                    Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, Heightmap.Types.OCEAN_FLOOR,
                    Heightmap.Types.WORLD_SURFACE));
            ChunkCompat.markUnsaved(chunk);
        }
    }

    // Biomes are stored per 4x4x4 cell; lifted terrain keeps the biome it came from.
    @SuppressWarnings("unchecked")
    private static void shiftBiomes(LevelChunkSection[] sections, IslandField.ColumnRanges mask, int minY,
                                    int height, int minSection) {
        int cells = height >> 2;
        Holder<Biome>[] source = new Holder[cells * 16];
        for (int cy = 0; cy < cells; cy++) {
            int y = minY + cy * 4;
            LevelChunkSection section = sections[(y >> 4) - minSection];
            for (int cz = 0; cz < 4; cz++) {
                for (int cx = 0; cx < 4; cx++) {
                    source[(cy << 4) | (cz << 2) | cx] = section.getNoiseBiome(cx, (y >> 2) & 3, cz);
                }
            }
        }
        for (int cy = 0; cy < cells; cy++) {
            int y = minY + cy * 4;
            PalettedContainer<Holder<Biome>> biomes =
                    (PalettedContainer<Holder<Biome>>) sections[(y >> 4) - minSection].getBiomes();
            for (int cz = 0; cz < 4; cz++) {
                for (int cx = 0; cx < 4; cx++) {
                    int column = ((cz << 2) + 2) << 4 | ((cx << 2) + 2);
                    int range = mask.find(column, y + 2);
                    if (range < 0 || mask.lift(column, range) == 0) {
                        continue;
                    }
                    int from = Math.floorDiv(y + 2 - mask.lift(column, range) - minY, 4);
                    if (from >= 0 && from < cells) {
                        biomes.set(cx, (y >> 2) & 3, cz, source[(from << 4) | (cz << 2) | cx]);
                    }
                }
            }
        }
    }
}
