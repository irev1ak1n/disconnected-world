package dev.disconnected.mod;

import dev.disconnected.core.IslandField;
import dev.disconnected.core.Landform;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.DoubleTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.FallingBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.ImposterProtoChunk;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.level.chunk.PalettedContainer;
import net.minecraft.world.level.chunk.ProtoChunk;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.StructureStart;

import java.util.ArrayList;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicLong;

/**
 * Runs after the chunk and its neighbours have finished features and before lighting.
 * For every column it builds a map from destination height to source height out of the island mask and the
 * relocated structure pieces, then rebuilds blocks, block entities, entities and biomes from it. The map is a
 * pure function of position and structure starts, so neighbouring chunks always agree.
 */
public final class ChunkProcessor {
    static final AtomicLong CHUNKS = new AtomicLong();
    static final AtomicLong NANOS = new AtomicLong();
    static final AtomicLong SLOWEST = new AtomicLong();

    private static final BlockState AIR = Blocks.AIR.defaultBlockState();
    private static final BlockState END_STONE = Blocks.END_STONE.defaultBlockState();
    private static final boolean DISABLED = Boolean.getBoolean("disconnectedworld.noprocess");

    private ChunkProcessor() {
    }

    public static void process(ServerLevel level, ChunkAccess chunk, Protection.StartChunks starts) {
        if (DISABLED || !(chunk instanceof ProtoChunk proto) || chunk instanceof ImposterProtoChunk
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
        List<StructureMoves.Moved> moves = StructureMoves.collect(level, chunk, starts, field);
        boolean arenaProtected = Protection.enabled();
        String fluidMode = DisconnectedWorld.settings().fluidMode();

        LevelChunkSection[] sections = chunk.getSections();
        int minSection = ChunkCompat.minSectionY(chunk);
        Map<BlockPos, CompoundTag> blockEntities = collectBlockEntities(level, proto);
        int[] from = new int[256 * height];
        java.util.Arrays.fill(from, -1);
        boolean[] touched = new boolean[256];

        for (LevelChunkSection section : sections) {
            section.acquire();
        }
        try {
            BlockState[] source = new BlockState[height];
            BlockState[] result = new BlockState[height];
            BlockState[] out = new BlockState[256 * height];
            boolean[] present = new boolean[256];
            boolean[] skip = new boolean[256];
            if (arenaProtected) {
                for (int c = 0; c < 256; c++) {
                    skip[c] = Protection.insideEndArena(level, (chunkX << 4) + (c & 15), (chunkZ << 4) + (c >> 4));
                }
            }
            String dimension = field.dimension();
            SurfacePass surface = new SurfacePass(height, minY, mask.slots(), dimension.equals("minecraft:the_nether"),
                    dimension.equals("minecraft:the_end"));
            surface.run(field, mask, chunkX, chunkZ, sections, minSection, skip,
                    hasSurface(mask) ? Flats.collect(level, chunk, starts) : java.util.List.of());
            for (int lz = 0; lz < 16; lz++) {
                for (int lx = 0; lx < 16; lx++) {
                    int column = lz << 4 | lx;
                    int base = column * height;
                    int wx = (chunkX << 4) + lx;
                    int wz = (chunkZ << 4) + lz;
                    boolean any = false;
                    for (int i = 0; i < height; i++) {
                        int y = minY + i;
                        BlockState state = sections[(y >> 4) - minSection].getBlockState(lx, y & 15, lz);
                        source[i] = state;
                        any |= !state.isAir();
                    }
                    boolean synthetic = false;
                    for (int r = 0; r < mask.count(column); r++) {
                        synthetic |= mask.lift(column, r) == SurfacePass.SYNTH;
                    }
                    if (!any && !synthetic) {
                        continue;
                    }
                    touched[column] = true;
                    if (arenaProtected && Protection.insideEndArena(level, wx, wz)) {
                        for (int i = 0; i < height; i++) {
                            from[base + i] = i;
                        }
                        continue;
                    }
                    for (int r = 0; r < mask.count(column); r++) {
                        int lift = mask.lift(column, r);
                        for (int y = mask.lo(column, r); y < mask.hi(column, r); y++) {
                            if (lift == SurfacePass.SYNTH) {
                                if (y >= minY && y - minY < height) {
                                    from[base + y - minY] = -2;
                                }
                                continue;
                            }
                            int s = y - lift - minY;
                            if (y >= minY && y - minY < height && s >= 0 && s < height) {
                                from[base + y - minY] = s;
                            }
                        }
                        int slot = column * mask.slots() + r;
                        if (surface.fillSrc[slot] >= 0) {
                            for (int d = surface.fillLo[slot]; d < surface.fillHi[slot]; d++) {
                                from[base + d] = surface.fillSrc[slot];
                            }
                        }
                    }
                    applyMoves(moves, mask, column, wx, wz, minY, height, from, base);
                    for (int i = 0; i < height; i++) {
                        int f = from[base + i];
                        result[i] = f >= 0 ? source[f] : f == -2 ? END_STONE : AIR;
                    }
                    if (surface.anyActive && surface.groundDest[column] != Integer.MIN_VALUE
                            && !nearMoved(moves, wx, wz)) {
                        carve(mask, surface.groundDest[column] - 8, column, wx, wz, minY, result);
                    }
                    stabilize(result, height);
                    if (fluidMode.equals("contained")) {
                        containFluids(result, from, base, mask, column, lx, lz, minY, height);
                    }
                    System.arraycopy(result, 0, out, base, height);
                    present[column] = true;
                }
            }
            if (surface.anyActive) {
                surface.trimTrees(out, present);
                surface.dryFluids(out, present);
                surface.paint(out, present, chunkX, chunkZ);
                new Flora(surface, height, minY, dimension.equals("minecraft:the_nether"),
                        dimension.equals("minecraft:the_end")).run(out, present, chunkX, chunkZ);
            }
            for (int column = 0; column < 256; column++) {
                if (!present[column]) {
                    continue;
                }
                int lx = column & 15;
                int lz = column >> 4;
                for (int i = 0; i < height; i++) {
                    int y = minY + i;
                    LevelChunkSection section = sections[(y >> 4) - minSection];
                    if (out[column * height + i] != section.getBlockState(lx, y & 15, lz)) {
                        section.setBlockState(lx, y & 15, lz, out[column * height + i], false);
                    }
                }
            }
            shiftBiomes(sections, from, touched, minY, height, minSection);
        } finally {
            for (LevelChunkSection section : sections) {
                section.release();
            }
            moveBlockEntities(proto, blockEntities, from, sections, minY, height, minSection);
            moveEntities(proto, from, touched, minY, height);
            Heightmap.primeHeightmaps(chunk, EnumSet.of(Heightmap.Types.MOTION_BLOCKING,
                    Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, Heightmap.Types.OCEAN_FLOOR,
                    Heightmap.Types.WORLD_SURFACE));
            ChunkCompat.markUnsaved(chunk);
        }
        dropVanishedStructures(level, chunk, field);
        long elapsed = System.nanoTime() - started;
        CHUNKS.incrementAndGet();
        NANOS.addAndGet(elapsed);
        SLOWEST.accumulateAndGet(elapsed, Math::max);
    }

    private static boolean hasSurface(IslandField.ColumnRanges mask) {
        for (int c = 0; c < 256; c++) {
            for (int r = 0; r < mask.count(c); r++) {
                if ((mask.flag(c, r) & 1) != 0) {
                    return true;
                }
            }
        }
        return false;
    }

    // Cavern chambers are carved from the finished column, never closer than 8 blocks to the ground.
    private static void carve(IslandField.ColumnRanges mask, int limit, int column, int wx, int wz, int minY,
                              BlockState[] result) {
        for (int r = 0; r < mask.count(column); r++) {
            Landform form = mask.owner(column, r);
            if (form == null || !form.carves()) {
                continue;
            }
            int top = Math.min(mask.hi(column, r), limit);
            for (int y = Math.max(mask.lo(column, r), minY); y < top; y++) {
                if (form.hollow(wx, y, wz)) {
                    result[y - minY] = AIR;
                }
            }
        }
    }

    private static boolean nearMoved(List<StructureMoves.Moved> moves, int wx, int wz) {
        for (StructureMoves.Moved m : moves) {
            if (wx >= m.box().minX() - 3 && wx <= m.box().maxX() + 3 && wz >= m.box().minZ() - 3
                    && wz <= m.box().maxZ() + 3) {
                return true;
            }
        }
        return false;
    }

    // Cuts every moved piece out of the island copies first, then places the pieces at their destination.
    private static void applyMoves(List<StructureMoves.Moved> moves, IslandField.ColumnRanges mask, int column,
                                   int wx, int wz, int minY, int height, int[] from, int base) {
        if (moves.isEmpty()) {
            return;
        }
        for (StructureMoves.Moved m : moves) {
            if (wx < m.box().minX() || wx > m.box().maxX() || wz < m.box().minZ() || wz > m.box().maxZ()) {
                continue;
            }
            int lo = m.box().minY() - minY;
            int hi = m.box().maxY() - minY;
            for (int d = 0; d < height; d++) {
                int s = from[base + d];
                if (s >= lo && s <= hi) {
                    from[base + d] = -1;
                }
            }
        }
        for (StructureMoves.Moved m : moves) {
            if (m.drop() || wx < m.box().minX() || wx > m.box().maxX() || wz < m.box().minZ()
                    || wz > m.box().maxZ()) {
                continue;
            }
            for (int y = Math.max(m.box().minY(), minY); y <= m.box().maxY() && y - minY < height; y++) {
                int d = y + m.lift() - minY;
                if (d >= 0 && d < height && (m.forced() || mask.keeps(column, d + minY))) {
                    from[base + d] = y - minY;
                }
            }
        }
    }

    // Falling blocks with nothing under them would drop into the void the moment they update.
    private static void stabilize(BlockState[] result, int height) {
        for (int i = 0; i < height; i++) {
            BlockState state = result[i];
            if (!(state.getBlock() instanceof FallingBlock) || (i > 0 && !result[i - 1].isAir())) {
                continue;
            }
            Block block = state.getBlock();
            if (block == Blocks.SAND) {
                result[i] = Blocks.SANDSTONE.defaultBlockState();
            } else if (block == Blocks.RED_SAND) {
                result[i] = Blocks.RED_SANDSTONE.defaultBlockState();
            } else if (block == Blocks.GRAVEL) {
                result[i] = Blocks.STONE.defaultBlockState();
            }
        }
    }

    // Fluid blocks that touch void would start flowing the moment the chunk goes live.
    private static void containFluids(BlockState[] result, int[] from, int base, IslandField.ColumnRanges mask,
                                      int column, int lx, int lz, int minY, int height) {
        for (int i = 1; i < height; i++) {
            if (result[i].getFluidState().isEmpty()) {
                continue;
            }
            boolean exposed = from[base + i - 1] < 0;
            for (int d = 0; d < 4 && !exposed; d++) {
                int nx = lx + (d == 0 ? 1 : d == 1 ? -1 : 0);
                int nz = lz + (d == 2 ? 1 : d == 3 ? -1 : 0);
                // Columns outside this chunk are not checked; the neighbour chunk handles its own side.
                exposed = nx >= 0 && nx < 16 && nz >= 0 && nz < 16 && mask.find(nz << 4 | nx, minY + i) < 0
                        && from[(nz << 4 | nx) * height + i] < 0;
            }
            if (exposed) {
                result[i] = AIR;
            }
        }
    }

    private static Map<BlockPos, CompoundTag> collectBlockEntities(ServerLevel level, ProtoChunk proto) {
        Map<BlockPos, CompoundTag> out = new HashMap<>();
        for (Map.Entry<BlockPos, CompoundTag> pending : proto.getBlockEntityNbts().entrySet()) {
            out.put(pending.getKey(), pending.getValue().copy());
        }
        for (BlockPos pos : new ArrayList<>(proto.getBlockEntities().keySet())) {
            CompoundTag tag = BlockEntityCompat.save(proto, pos, level);
            if (tag != null) {
                out.put(pos, tag);
            }
        }
        return out;
    }

    // Block entities travel with their blocks: data is rewritten to every destination of the source block.
    private static void moveBlockEntities(ProtoChunk proto, Map<BlockPos, CompoundTag> sources, int[] from,
                                          LevelChunkSection[] sections, int minY, int height, int minSection) {
        Map<BlockPos, CompoundTag> placements = new HashMap<>();
        for (Map.Entry<BlockPos, CompoundTag> entry : sources.entrySet()) {
            BlockPos pos = entry.getKey();
            int column = (pos.getZ() & 15) << 4 | (pos.getX() & 15);
            int src = pos.getY() - minY;
            boolean stays = false;
            for (int d = 0; d < height; d++) {
                if (from[column * height + d] != src) {
                    continue;
                }
                int y = minY + d;
                BlockState state = sections[(y >> 4) - minSection].getBlockState(pos.getX() & 15, y & 15,
                        pos.getZ() & 15);
                if (!state.hasBlockEntity()) {
                    continue;
                }
                if (d == src) {
                    stays = true;
                } else {
                    CompoundTag moved = entry.getValue().copy();
                    moved.putInt("x", pos.getX());
                    moved.putInt("y", y);
                    moved.putInt("z", pos.getZ());
                    placements.put(new BlockPos(pos.getX(), y, pos.getZ()), moved);
                }
            }
            if (!stays) {
                proto.removeBlockEntity(pos);
            }
        }
        for (CompoundTag tag : placements.values()) {
            proto.setBlockEntityNbt(tag);
        }
    }

    // Generated entities (villagers, guardians) follow the block they stand in; strays are removed.
    private static void moveEntities(ProtoChunk proto, int[] from, boolean[] touched, int minY, int height) {
        Iterator<CompoundTag> it = proto.getEntities().iterator();
        List<CompoundTag> extra = new ArrayList<>();
        while (it.hasNext()) {
            CompoundTag tag = it.next();
            ListTag pos = NbtCompat.list(tag, "Pos");
            if (pos.size() < 3) {
                continue;
            }
            double y = NbtCompat.number(pos, 1);
            int column = ((int) Math.floor(NbtCompat.number(pos, 2)) & 15) << 4 | ((int) Math.floor(NbtCompat.number(pos, 0)) & 15);
            if (!touched[column]) {
                continue;
            }
            int src = (int) Math.floor(y) - minY;
            int dest = -1;
            for (int d = 0; d < height; d++) {
                if (from[column * height + d] == src && (dest < 0 || d == src)) {
                    dest = d;
                }
            }
            if (dest < 0) {
                it.remove();
            } else if (dest != src) {
                int shift = dest - src;
                pos.set(1, DoubleTag.valueOf(y + shift));
                // Item frames, paintings and leashes also store the block they hang on.
                int[] p = NbtCompat.ints(tag, "block_pos");
                if (p != null && p.length == 3) {
                    tag.putIntArray("block_pos", new int[]{p[0], p[1] + shift, p[2]});
                }
                Integer tileY = NbtCompat.intOrNull(tag, "TileY");
                if (tileY != null) {
                    tag.putInt("TileY", tileY + shift);
                }
            }
        }
        for (CompoundTag tag : extra) {
            proto.getEntities().add(tag);
        }
    }

    // Biomes are stored per 4x4x4 cell; moved terrain keeps the biome it came from.
    @SuppressWarnings("unchecked")
    private static void shiftBiomes(LevelChunkSection[] sections, int[] from, boolean[] touched, int minY,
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
                    if (!touched[column]) {
                        continue;
                    }
                    int src = from[column * height + cy * 4 + 2];
                    if (src < 0 || src == cy * 4 + 2) {
                        continue;
                    }
                    int cell = src >> 2;
                    biomes.set(cx, (y >> 2) & 3, cz, source[(cell << 4) | (cz << 2) | cx]);
                }
            }
        }
    }

    // A start with no host island would only mislead /locate and Eyes of Ender.
    private static void dropVanishedStructures(ServerLevel level, ChunkAccess chunk, IslandField field) {
        Map<Structure, StructureStart> starts = chunk.getAllStarts();
        if (starts.isEmpty()) {
            return;
        }
        Map<Structure, StructureStart> kept = new HashMap<>(starts);
        boolean changed = false;
        for (Map.Entry<Structure, StructureStart> entry : starts.entrySet()) {
            if (entry.getValue().isValid() && StructureMoves.plan(StructureMoves.idOf(level, entry.getKey()),
                    entry.getValue(), field).drop()) {
                kept.remove(entry.getKey());
                changed = true;
            }
        }
        if (changed) {
            chunk.setAllStarts(kept);
        }
    }
}
