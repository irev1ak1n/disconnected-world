package dev.disconnected.mod;

import dev.disconnected.core.IslandField;
import dev.disconnected.core.IslandType;
import dev.disconnected.core.Landform;
import net.minecraft.core.BlockPos;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.EmptyBlockGetter;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LiquidBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.level.levelgen.structure.BoundingBox;

import java.util.List;

import java.util.Arrays;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Terrain-aware part of island building. For islands of the surface layouts it reads each source column,
 * finds the real ground, the top of the trees on it and any water over it, and then rewrites the kept range
 * so the island follows the ground: complete trees on top, an underside measured from the surface, flat
 * water turned into land, and ponds only where banks hold them. End islands without source ground get
 * end stone from the island's own relief.
 */
final class SurfacePass {
    /** Lift marker for ranges that are filled with end stone instead of copied. */
    static final int SYNTH = 0x3fffffff;
    static final int MARGIN = 10;

    static final byte AIR = 0;
    static final byte GROUND = 1;
    static final byte TRUNK = 2;
    static final byte CANOPY = 3;
    static final byte FLUID = 4;
    static final byte OTHER = 5;

    private static final ConcurrentHashMap<BlockState, Byte> KINDS = new ConcurrentHashMap<>();

    static byte kind(BlockState s) {
        Byte k = KINDS.get(s);
        if (k == null) {
            k = classify(s);
            KINDS.put(s, k);
        }
        return k;
    }

    private static byte classify(BlockState s) {
        if (s.isAir()) {
            return AIR;
        }
        if (!s.getFluidState().isEmpty()) {
            return FLUID;
        }
        if (s.is(BlockTags.LOGS) || s.is(Blocks.CRIMSON_STEM) || s.is(Blocks.WARPED_STEM)
                || s.is(Blocks.CRIMSON_HYPHAE) || s.is(Blocks.WARPED_HYPHAE)
                || s.is(Blocks.MUSHROOM_STEM)) {
            return TRUNK;
        }
        if (s.is(BlockTags.LEAVES) || s.is(Blocks.NETHER_WART_BLOCK) || s.is(Blocks.WARPED_WART_BLOCK)
                || s.is(Blocks.SHROOMLIGHT) || s.is(Blocks.RED_MUSHROOM_BLOCK) || s.is(Blocks.BROWN_MUSHROOM_BLOCK)) {
            return CANOPY;
        }
        if (s.is(Blocks.CHORUS_PLANT) || s.is(Blocks.CHORUS_FLOWER)) {
            return OTHER;
        }
        return s.getCollisionShape(EmptyBlockGetter.INSTANCE, BlockPos.ZERO).isEmpty() ? OTHER : GROUND;
    }

    private final int height;
    private final int minY;
    private final boolean nether;
    private final boolean end;
    private final int slots;

    final boolean[] active = new boolean[256];
    final int[] ground = new int[256];
    final int[] canopy = new int[256];
    final int[] water = new int[256];
    final int[] anchor = new int[256];
    final int[] depth = new int[256];
    final boolean[] pond = new boolean[256];
    final boolean[] steep = new boolean[256];
    final boolean[] steepNear = new boolean[256];
    final int[] groundDest = new int[256];
    final int[] relOf = new int[256];
    final int[] flavor = new int[256];
    final byte[] family = new byte[256];
    final byte[] poolOf = new byte[256];
    final boolean[] lush = new boolean[256];
    final boolean[] filled = new boolean[256];
    final int[] fillSrc;
    final int[] fillLo;
    final int[] fillHi;
    boolean anyActive;

    private List<BoundingBox> flats = List.of();
    private final byte[] kinds;
    private boolean[] footprint;

    SurfacePass(int height, int minY, int slots, boolean nether, boolean end) {
        this.height = height;
        this.minY = minY;
        this.slots = slots;
        this.nether = nether;
        this.end = end;
        this.kinds = new byte[256 * height];
        this.fillSrc = new int[256 * slots];
        this.fillLo = new int[256 * slots];
        this.fillHi = new int[256 * slots];
        Arrays.fill(fillSrc, -1);
        Arrays.fill(ground, -1);
        Arrays.fill(water, -1);
        Arrays.fill(groundDest, Integer.MIN_VALUE);
        Arrays.fill(flavor, -1);
    }

    boolean[] footprint() {
        return footprint;
    }

    /** Reads every column that holds a surface range and rewrites those ranges to follow the ground. */
    void run(IslandField field, IslandField.ColumnRanges mask, int chunkX, int chunkZ, LevelChunkSection[] sections,
             int minSection, boolean[] skip, List<BoundingBox> flats) {
        this.flats = flats;
        for (int c = 0; c < 256; c++) {
            if (skip[c] || topEntry(mask, c) < 0) {
                continue;
            }
            active[c] = true;
            anyActive = true;
            scan(c, sections, minSection);
        }
        if (!anyActive) {
            return;
        }
        footprint = field.footprintGrid(chunkX, chunkZ, MARGIN);
        computeDepth();
        for (int c = 0; c < 256; c++) {
            if (active[c]) {
                int r = topEntry(mask, c);
                anchor[c] = mask.hi(c, r) - mask.lift(c, r) - minY;
            }
        }
        findPonds(mask);
        for (int c = 0; c < 256; c++) {
            if (!active[c]) {
                continue;
            }
            for (int r = 0; r < mask.count(c); r++) {
                if ((mask.flag(c, r) & 1) != 0) {
                    rewrite(field, mask, chunkX, chunkZ, c, r);
                }
            }
        }
        for (int c = 0; c < 256; c++) {
            if (!steep[c]) {
                continue;
            }
            for (int dz = -4; dz <= 4; dz++) {
                for (int dx = -4; dx <= 4; dx++) {
                    int x = (c & 15) + dx;
                    int z = (c >> 4) + dz;
                    if (x >= 0 && x < 16 && z >= 0 && z < 16) {
                        steepNear[z << 4 | x] = true;
                    }
                }
            }
        }
    }

    private static int topEntry(IslandField.ColumnRanges mask, int c) {
        for (int r = 0; r < mask.count(c); r++) {
            if ((mask.flag(c, r) & 1) != 0) {
                return r;
            }
        }
        return -1;
    }

    private void scan(int c, LevelChunkSection[] sections, int minSection) {
        int lx = c & 15;
        int lz = c >> 4;
        int base = c * height;
        for (int i = 0; i < height; i++) {
            int y = minY + i;
            kinds[base + i] = kind(sections[(y >> 4) - minSection].getBlockState(lx, y & 15, lz));
        }
        int start = height - 1;
        if (nether) {
            // The roof of the Nether is not ground to build on.
            start = Math.min(start, 116 - minY);
        }
        int s = -1;
        for (int i = start; i >= 0; i--) {
            if (kinds[base + i] != GROUND) {
                continue;
            }
            if (!nether || clearAbove(base, i)) {
                s = i;
                break;
            }
        }
        ground[c] = s;
        if (s < 0) {
            return;
        }
        int top = s;
        int gap = 0;
        for (int i = s + 1; i < height && gap < 8; i++) {
            byte k = kinds[base + i];
            if (k == GROUND) {
                break;
            }
            if (k == AIR) {
                gap++;
            } else {
                gap = 0;
                top = i;
            }
        }
        canopy[c] = top;
        int f = -1;
        for (int i = s + 1; i < height && kinds[base + i] == FLUID; i++) {
            f = i;
        }
        water[c] = f;
    }

    private boolean clearAbove(int base, int i) {
        for (int j = i + 1; j <= Math.min(height - 1, i + 10); j++) {
            if (kinds[base + j] == GROUND) {
                return false;
            }
        }
        return true;
    }

    // Columns closer than this many blocks to the outline are what the tree rules look at.
    private void computeDepth() {
        int size = 16 + 2 * MARGIN;
        int[] d = new int[size * size];
        int far = MARGIN + 1;
        for (int i = 0; i < d.length; i++) {
            d[i] = footprint[i] ? far : 0;
        }
        for (int z = 0; z < size; z++) {
            for (int x = 0; x < size; x++) {
                int v = d[z * size + x];
                if (v == 0) {
                    continue;
                }
                if (x > 0) {
                    v = Math.min(v, d[z * size + x - 1] + 1);
                }
                if (z > 0) {
                    v = Math.min(v, d[(z - 1) * size + x] + 1);
                    if (x > 0) {
                        v = Math.min(v, d[(z - 1) * size + x - 1] + 1);
                    }
                    if (x < size - 1) {
                        v = Math.min(v, d[(z - 1) * size + x + 1] + 1);
                    }
                }
                d[z * size + x] = v;
            }
        }
        for (int z = size - 1; z >= 0; z--) {
            for (int x = size - 1; x >= 0; x--) {
                int v = d[z * size + x];
                if (v == 0) {
                    continue;
                }
                if (x < size - 1) {
                    v = Math.min(v, d[z * size + x + 1] + 1);
                }
                if (z < size - 1) {
                    v = Math.min(v, d[(z + 1) * size + x] + 1);
                    if (x < size - 1) {
                        v = Math.min(v, d[(z + 1) * size + x + 1] + 1);
                    }
                    if (x > 0) {
                        v = Math.min(v, d[(z + 1) * size + x - 1] + 1);
                    }
                }
                d[z * size + x] = v;
            }
        }
        for (int c = 0; c < 256; c++) {
            depth[c] = d[((c >> 4) + MARGIN) * size + (c & 15) + MARGIN];
        }
        depthWindow = d;
    }

    private int[] depthWindow;

    // True when a trunk could stand within leaf reach: some column near c, even in a neighbour chunk, is deep enough.
    private boolean deepNear(int c) {
        int size = 16 + 2 * MARGIN;
        int cx = (c & 15) + MARGIN;
        int cz = (c >> 4) + MARGIN;
        for (int dz = -6; dz <= 6; dz++) {
            for (int dx = -6; dx <= 6; dx++) {
                if (depthWindow[(cz + dz) * size + cx + dx] >= MARGIN - 2) {
                    return true;
                }
            }
        }
        return false;
    }

    // A pond is shallow water well inside the island whose banks reach the water line.
    private void findPonds(IslandField.ColumnRanges mask) {
        for (int c = 0; c < 256; c++) {
            if (!active[c] || ground[c] < 0 || water[c] < 0) {
                continue;
            }
            int depthOfWater = water[c] - ground[c];
            int cap = (mask.flag(c, topEntry(mask, c)) >> 8) * 2 / 5;
            pond[c] = depthOfWater <= 4 && depth[c] >= 4 && water[c] - anchor[c] <= cap;
        }
        for (int pass = 0; pass < 8; pass++) {
            boolean changed = false;
            for (int c = 0; c < 256; c++) {
                if (!pond[c]) {
                    continue;
                }
                for (int d = 0; d < 4; d++) {
                    int nx = (c & 15) + (d == 0 ? 1 : d == 1 ? -1 : 0);
                    int nz = (c >> 4) + (d == 2 ? 1 : d == 3 ? -1 : 0);
                    if (nx < 0 || nx > 15 || nz < 0 || nz > 15) {
                        continue;
                    }
                    int n = nz << 4 | nx;
                    boolean held = active[n] && ground[n] >= water[c] || pond[n] && water[n] == water[c];
                    if (!held) {
                        pond[c] = false;
                        changed = true;
                        break;
                    }
                }
            }
            if (!changed) {
                break;
            }
        }
    }

    private void rewrite(IslandField field, IslandField.ColumnRanges mask, int chunkX, int chunkZ, int c, int r) {
        int head = mask.flag(c, r) >> 8;
        int refTop = mask.hi(c, r);
        int lo0 = mask.lo(c, r);
        int lift = mask.lift(c, r);
        int below = Math.max(3, refTop - lo0);
        int ref = refTop - lift - minY;
        int s = ground[c];
        int slot = c * slots + r;
        if (s < 0) {
            if (end) {
                int x = (chunkX << 4) + (c & 15);
                int z = (chunkZ << 4) + (c >> 4);
                int top = refTop + field.reliefAt(x, z, refTop - 1);
                int lo = Math.max(lo0 - 8, top - below);
                mask.set(c, r, lo, Math.max(lo, top), SYNTH);
                Landform made = mask.owner(c, r);
                if (made != null && made.sculpts()) {
                    family[c] = (byte) (made.kind().ordinal() + 1);
                    flavor[c] = made.flavor();
                    steep[c] = made.steep(x, z);
                    groundDest[c] = Math.max(lo, top) - 1;
                }
            }
            return;
        }
        int surface = s;
        int f = water[c];
        if (f >= 0 && !pond[c]) {
            surface = f;
            fillSrc[slot] = s;
        }
        int wx = (chunkX << 4) + (c & 15);
        int wz = (chunkZ << 4) + (c >> 4);
        Landform form = mask.owner(c, r);
        boolean sculpt = form != null && form.sculpts();
        int rel = sculpt ? flatten(form.relief(wx, wz), wx, wz, s) : 0;
        steep[c] = sculpt && form.steep(wx, wz);
        relOf[c] = rel;
        flavor[c] = sculpt ? form.flavor() : -1;
        family[c] = sculpt ? (byte) (form.kind().ordinal() + 1) : 0;
        poolOf[c] = sculpt ? (byte) form.pool(wx, wz) : 0;
        lush[c] = sculpt && form.lush();
        filled[c] = sculpt && fillSrc[slot] >= 0;
        int shift = lift + rel;
        int cap = sculpt ? Math.max(8, head - 18) : head * 2 / 5;
        int over = surface - ref + rel - cap;
        if (sculpt && form.kind() == IslandType.MICRO) {
            // Stepping stones stay close to their planned height instead of copying a vanilla hillside.
            int dv = Math.max(-1, Math.min(2, surface - ref));
            shift += dv - (surface - ref);
            over = 0;
        }
        if (over > 0) {
            shift -= (int) Math.round(over * 0.6);
        }
        if (fillSrc[slot] >= 0) {
            fillLo[slot] = Math.max(0, s + 1 + shift);
            fillHi[slot] = Math.min(height, f + 1 + shift);
        }
        int surfaceY = surface + minY + shift;
        int lo = Math.max(lo0 - 8, surfaceY - below + 1);
        if (sculpt) {
            // The underside follows only part of the relief, so mountains sit on extra rock and valleys stay solid.
            lo = Math.max(lo0 - 8, surfaceY - rel - below + 1 + (int) Math.round(rel * 0.35));
            lo = Math.min(lo, surfaceY - 3);
        }
        int hi = Math.min(canopy[c] + minY + shift + 1, minY + height);
        groundDest[c] = surfaceY;
        mask.set(c, r, lo, Math.max(lo, hi), shift);
    }

    private static boolean isSeabed(BlockState b) {
        return b.is(Blocks.SAND) || b.is(Blocks.RED_SAND) || b.is(Blocks.GRAVEL) || b.is(Blocks.CLAY)
                || b.is(Blocks.DIRT) || b.is(Blocks.MUD);
    }

    private static boolean isSoil(BlockState b) {
        return b.is(Blocks.GRASS_BLOCK) || b.is(Blocks.DIRT) || b.is(Blocks.PODZOL) || b.is(Blocks.COARSE_DIRT)
                || b.is(Blocks.MYCELIUM) || b.is(Blocks.ROOTED_DIRT) || b.is(Blocks.DIRT_PATH);
    }

    // Ocean floors become grassland; steep ground shows rock; high peaks get snow.
    void paint(BlockState[] out, boolean[] present, int chunkX, int chunkZ) {
        BlockState air = Blocks.AIR.defaultBlockState();
        BlockState grass = Blocks.GRASS_BLOCK.defaultBlockState();
        BlockState dirt = Blocks.DIRT.defaultBlockState();
        BlockState stone = Blocks.STONE.defaultBlockState();
        BlockState snow = Blocks.SNOW_BLOCK.defaultBlockState();
        for (int c = 0; c < 256; c++) {
            if (!active[c] || !present[c] || groundDest[c] == Integer.MIN_VALUE) {
                continue;
            }
            int i = groundDest[c] - minY;
            if (i < 3 || i >= height - 2) {
                continue;
            }
            int base = c * height;
            BlockState top = out[base + i];
            if (top == null || kind(top) != GROUND) {
                continue;
            }
            int wx = (chunkX << 4) + (c & 15);
            int wz = (chunkZ << 4) + (c >> 4);
            if (filled[c] && !nether && !end && isSeabed(top)) {
                out[base + i] = grass;
                for (int d = 1; d <= 3; d++) {
                    if (out[base + i - d] != null && isSeabed(out[base + i - d])) {
                        out[base + i - d] = dirt;
                    }
                }
                top = grass;
            }
            if (nether || end || !isSoil(top) && !top.is(Blocks.STONE) && !top.is(Blocks.GRAVEL)) {
                continue;
            }
            BlockState above = out[base + i + 1];
            if (above != null && kind(above) == TRUNK) {
                continue;
            }
            boolean peak = relOf[c] >= 22;
            boolean cliff = steep[c] && relOf[c] >= 4 && ((wx * 73856093 ^ wz * 19349663) & 7) != 0;
            if (!peak && !cliff) {
                continue;
            }
            out[base + i] = peak ? snow : stone;
            for (int d = 1; d <= 2; d++) {
                BlockState below = out[base + i - d];
                if (below != null && isSoil(below)) {
                    out[base + i - d] = stone;
                }
            }
            for (int d = 1; d <= 2; d++) {
                BlockState plant = out[base + i + d];
                if (plant != null && kind(plant) == OTHER && plant.getFluidState().isEmpty()) {
                    out[base + i + d] = air;
                }
            }
        }
    }

    // Relief fades out within FADE blocks of a surface structure that reaches the local ground.
    private int flatten(int rel, int wx, int wz, int ground) {
        if (rel == 0 || flats.isEmpty()) {
            return rel;
        }
        double nearest = Flats.FADE;
        for (BoundingBox box : flats) {
            if (box.maxY() - minY < ground - 3) {
                continue;
            }
            int dx = Math.max(Math.max(box.minX() - wx, wx - box.maxX()), 0);
            int dz = Math.max(Math.max(box.minZ() - wz, wz - box.maxZ()), 0);
            nearest = Math.min(nearest, Math.sqrt((double) dx * dx + (double) dz * dz));
        }
        double t = Math.min(1.0, nearest / Flats.FADE);
        return (int) Math.round(rel * t * t * (3 - 2 * t));
    }

    // Trunks near the outline are removed and leaves with no trunk close by go with them, so no tree is cut.
    void trimTrees(BlockState[] out, boolean[] present) {
        for (int c = 0; c < 256; c++) {
            if (!active[c] || !present[c] || depth[c] >= MARGIN && !steepNear[c]) {
                continue;
            }
            int base = c * height;
            int lx = c & 15;
            int lz = c >> 4;
            boolean nearEdge = lx < 6 || lx > 9 || lz < 6 || lz > 9;
            for (int i = 0; i < height; i++) {
                BlockState state = out[base + i];
                if (state == null) {
                    continue;
                }
                byte k = kind(state);
                if (k == TRUNK && (depth[c] < MARGIN - 2 || steep[c])) {
                    out[base + i] = Blocks.AIR.defaultBlockState();
                } else if (k == CANOPY && (!nearEdge && !trunkNear(out, present, lx, lz, i) || !deepNear(c))) {
                    out[base + i] = Blocks.AIR.defaultBlockState();
                }
            }
        }
        // A second look: leaves whose trunk was just removed by the first loop.
        for (int c = 0; c < 256; c++) {
            if (!active[c] || !present[c] || depth[c] >= MARGIN && !steepNear[c]) {
                continue;
            }
            int base = c * height;
            int lx = c & 15;
            int lz = c >> 4;
            boolean nearEdge = lx < 6 || lx > 9 || lz < 6 || lz > 9;
            for (int i = 0; i < height; i++) {
                BlockState state = out[base + i];
                if (state != null && kind(state) == CANOPY
                        && (!nearEdge && !trunkNear(out, present, lx, lz, i) || !deepNear(c))) {
                    out[base + i] = Blocks.AIR.defaultBlockState();
                }
            }
        }
    }

    private boolean trunkNear(BlockState[] out, boolean[] present, int lx, int lz, int i) {
        for (int dz = -6; dz <= 6; dz++) {
            for (int dx = -6; dx <= 6; dx++) {
                int x = lx + dx;
                int z = lz + dz;
                if (x < 0 || x > 15 || z < 0 || z > 15 || !present[z << 4 | x]) {
                    continue;
                }
                int base = (z << 4 | x) * height;
                for (int j = Math.max(0, i - 9); j <= Math.min(height - 1, i + 9); j++) {
                    BlockState state = out[base + j];
                    if (state != null && kind(state) == TRUNK) {
                        return true;
                    }
                }
            }
        }
        return false;
    }

    // Moving water or lava is removed, and any fluid that borders open space goes too, a few rounds deep.
    void dryFluids(BlockState[] out, boolean[] present) {
        BlockState air = Blocks.AIR.defaultBlockState();
        int size = 16 + 2 * MARGIN;
        for (int pass = 0; pass < 4; pass++) {
            boolean changed = false;
            for (int c = 0; c < 256; c++) {
                if (!active[c] || !present[c]) {
                    continue;
                }
                int base = c * height;
                int lx = c & 15;
                int lz = c >> 4;
                for (int i = 0; i < height; i++) {
                    BlockState state = out[base + i];
                    if (state == null || !(state.getBlock() instanceof LiquidBlock)) {
                        continue;
                    }
                    boolean remove = !state.getFluidState().isSource();
                    if (!remove && i > 0 && (out[base + i - 1] == null || out[base + i - 1].isAir())) {
                        remove = true;
                    }
                    for (int d = 0; d < 4 && !remove; d++) {
                        int nx = lx + (d == 0 ? 1 : d == 1 ? -1 : 0);
                        int nz = lz + (d == 2 ? 1 : d == 3 ? -1 : 0);
                        if (nx < 0 || nx > 15 || nz < 0 || nz > 15) {
                            remove = !footprint[(nz + MARGIN) * size + nx + MARGIN];
                        } else {
                            BlockState n = present[nz << 4 | nx] ? out[(nz << 4 | nx) * height + i] : null;
                            remove = n == null || n.isAir();
                        }
                    }
                    if (remove) {
                        out[base + i] = air;
                        changed = true;
                    }
                }
            }
            if (!changed) {
                break;
            }
        }
    }
}
