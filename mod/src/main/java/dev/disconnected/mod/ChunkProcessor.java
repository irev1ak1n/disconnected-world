package dev.disconnected.mod;

import dev.disconnected.core.IslandField;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.nbt.CompoundTag;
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

import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.StructurePiece;
import net.minecraft.world.level.levelgen.structure.StructureStart;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Map;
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

    static final java.util.concurrent.atomic.AtomicLong CHUNKS = new java.util.concurrent.atomic.AtomicLong();
    static final java.util.concurrent.atomic.AtomicLong NANOS = new java.util.concurrent.atomic.AtomicLong();
    static final java.util.concurrent.atomic.AtomicLong SLOWEST = new java.util.concurrent.atomic.AtomicLong();

    private ChunkProcessor() {
    }

    public static void process(ServerLevel level, ChunkAccess chunk, Protection.StartChunks starts) {
        if (!(chunk instanceof ProtoChunk proto) || chunk instanceof ImposterProtoChunk
                || Pipeline.isPastGeneration(chunk)) {
            return;
        }
        long started = System.nanoTime();
        int minY = ChunkCompat.minY(chunk);
        int height = chunk.getHeight();
        IslandField field = DisconnectedWorld.field(level, minY, minY + height);
        int chunkX = PosCompat.x(chunk.getPos());
        int chunkZ = PosCompat.z(chunk.getPos());
        IslandField.ColumnRanges mask = field.columns(chunkX, chunkZ);

        List<BoundingBox> keep = Protection.volumes(chunk, starts);
        boolean endArena = Protection.enabled();
        boolean contained = DisconnectedWorld.settings().fluidMode().equals("contained");
        LevelChunkSection[] sections = chunk.getSections();
        int minSection = ChunkCompat.minSectionY(chunk);
        Map<BlockPos, CompoundTag> blockEntities = collectBlockEntities(level, proto);

        for (LevelChunkSection section : sections) {
            section.acquire();
        }
        try {
            BlockState[] source = new BlockState[height];
            BlockState[] result = new BlockState[height];
            for (int lz = 0; lz < 16; lz++) {
                for (int lx = 0; lx < 16; lx++) {
                    int column = lz << 4 | lx;
                    if (endArena && Protection.insideEndArena(level, (chunkX << 4) + lx, (chunkZ << 4) + lz)) {
                        continue;
                    }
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
                    if (contained) {
                        containFluids(source, result, mask, column, lx, lz, minY, height);
                    }
                    for (BoundingBox box : keep) {
                        int wx = (chunkX << 4) + lx;
                        int wz = (chunkZ << 4) + lz;
                        if (wx >= box.minX() && wx <= box.maxX() && wz >= box.minZ() && wz <= box.maxZ()) {
                            for (int y = Math.max(box.minY(), minY); y <= Math.min(box.maxY(), minY + height - 1); y++) {
                                result[y - minY] = source[y - minY];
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
            moveBlockEntities(proto, blockEntities, mask, sections, minSection, keep);
            Heightmap.primeHeightmaps(chunk, EnumSet.of(Heightmap.Types.MOTION_BLOCKING,
                    Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, Heightmap.Types.OCEAN_FLOOR,
                    Heightmap.Types.WORLD_SURFACE));
            ChunkCompat.markUnsaved(chunk);
        }
        dropVanishedStructures(chunk, field);
        long elapsed = System.nanoTime() - started;
        CHUNKS.incrementAndGet();
        NANOS.addAndGet(elapsed);
        SLOWEST.accumulateAndGet(elapsed, Math::max);
    }

    private static Map<BlockPos, CompoundTag> collectBlockEntities(ServerLevel level, ProtoChunk proto) {
        Map<BlockPos, CompoundTag> out = new HashMap<>();
        for (Map.Entry<BlockPos, CompoundTag> pending : proto.getBlockEntityNbts().entrySet()) {
            out.put(pending.getKey(), pending.getValue().copy());
        }
        for (BlockPos pos : new ArrayList<>(proto.getBlockEntities().keySet())) {
            CompoundTag tag = proto.getBlockEntityNbtForSaving(pos, level.registryAccess());
            if (tag != null) {
                out.put(pos, tag);
            }
        }
        return out;
    }

    // Block entities travel with their blocks: data is rewritten to the destination position.
    private static void moveBlockEntities(ProtoChunk proto, Map<BlockPos, CompoundTag> sources,
                                          IslandField.ColumnRanges mask, LevelChunkSection[] sections,
                                          int minSection, List<BoundingBox> keep) {
        for (BlockPos pos : sources.keySet()) {
            int column = (pos.getZ() & 15) << 4 | (pos.getX() & 15);
            int range = mask.find(column, pos.getY());
            BlockState now = sections[(pos.getY() >> 4) - minSection]
                    .getBlockState(pos.getX() & 15, pos.getY() & 15, pos.getZ() & 15);
            // Only an unlifted block that is still a block-entity block keeps its entity in place.
            if (!inside(keep, pos.getX(), pos.getY(), pos.getZ())
                    && (range < 0 || mask.lift(column, range) != 0 || !now.hasBlockEntity())) {
                proto.removeBlockEntity(pos);
            }
        }
        for (Map.Entry<BlockPos, CompoundTag> entry : sources.entrySet()) {
            BlockPos pos = entry.getKey();
            int column = (pos.getZ() & 15) << 4 | (pos.getX() & 15);
            for (int r = 0; r < mask.count(column); r++) {
                int lift = mask.lift(column, r);
                int y = pos.getY() + lift;
                if (lift == 0 || y < mask.lo(column, r) || y >= mask.hi(column, r)
                        || inside(keep, pos.getX(), y, pos.getZ())) {
                    continue;
                }
                BlockState state = sections[(y >> 4) - minSection].getBlockState(pos.getX() & 15, y & 15,
                        pos.getZ() & 15);
                if (state.hasBlockEntity()) {
                    CompoundTag moved = entry.getValue().copy();
                    moved.putInt("x", pos.getX());
                    moved.putInt("y", y);
                    moved.putInt("z", pos.getZ());
                    proto.setBlockEntityNbt(moved);
                }
            }
        }
    }

    // Fluid blocks that touch void would start flowing the moment the chunk goes live.
    private static void containFluids(BlockState[] source, BlockState[] result, IslandField.ColumnRanges mask,
                                      int column, int lx, int lz, int minY, int height) {
        for (int i = 1; i < height; i++) {
            if (result[i].getFluidState().isEmpty()) {
                continue;
            }
            int y = minY + i;
            boolean exposed = mask.find(column, y - 1) < 0;
            for (int d = 0; d < 4 && !exposed; d++) {
                int nx = lx + (d == 0 ? 1 : d == 1 ? -1 : 0);
                int nz = lz + (d == 2 ? 1 : d == 3 ? -1 : 0);
                // Columns outside this chunk are not checked; the neighbour chunk handles its own side.
                exposed = nx >= 0 && nx < 16 && nz >= 0 && nz < 16 && mask.find(nz << 4 | nx, y) < 0;
            }
            if (exposed) {
                result[i] = AIR;
            }
        }
    }

    private static boolean inside(List<BoundingBox> boxes, int x, int y, int z) {
        for (BoundingBox box : boxes) {
            if (box.isInside(x, y, z)) {
                return true;
            }
        }
        return false;
    }

    // A start with no piece over surviving terrain would only mislead /locate and Eyes of Ender.
    private static void dropVanishedStructures(ChunkAccess chunk, IslandField field) {
        Map<Structure, StructureStart> starts = chunk.getAllStarts();
        if (starts.isEmpty()) {
            return;
        }
        Map<Structure, StructureStart> kept = new HashMap<>(starts);
        boolean changed = false;
        for (Map.Entry<Structure, StructureStart> entry : starts.entrySet()) {
            boolean alive = !entry.getValue().isValid();
            for (StructurePiece piece : entry.getValue().getPieces()) {
                if (Protection.enabled() && Protection.isCritical(piece)) {
                    alive = true;
                    break;
                }
                var box = piece.getBoundingBox();
                if (field.survives(box.minX(), box.minY(), box.minZ(), box.maxX(), box.maxY(), box.maxZ())) {
                    alive = true;
                    break;
                }
            }
            if (!alive) {
                kept.remove(entry.getKey());
                changed = true;
            }
        }
        if (changed) {
            chunk.setAllStarts(kept);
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
