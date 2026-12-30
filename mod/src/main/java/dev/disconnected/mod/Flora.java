package dev.disconnected.mod;

import dev.disconnected.core.Hashing;
import dev.disconnected.core.IslandType;
import net.minecraft.core.Direction;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.ChorusFlowerBlock;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;

/**
 * Vegetation and theming that is placed on the final island surface, after the ground is settled. Every tree,
 * fungus or chorus plant is built whole inside one chunk (roots at least 2 to 4 blocks from the chunk edge), so
 * no plant is ever split at a chunk border. Everything is a pure function of position.
 */
final class Flora {
    private static final BlockState AIR = Blocks.AIR.defaultBlockState();

    private final SurfacePass sp;
    private final int height;
    private final int minY;
    private final boolean nether;
    private final boolean end;

    private BlockState[] out;
    private boolean[] present;
    private int chunkX;
    private int chunkZ;

    Flora(SurfacePass sp, int height, int minY, boolean nether, boolean end) {
        this.sp = sp;
        this.height = height;
        this.minY = minY;
        this.nether = nether;
        this.end = end;
    }

    private static long hash(int x, int z, int salt) {
        return Hashing.of(0x51ED270BL, x, z, salt, 7);
    }

    private static double unit(int x, int z, int salt) {
        return Hashing.unit(hash(x, z, salt));
    }

    private static double vnoise(int salt, int x, int z, int scale) {
        int gx = Math.floorDiv(x, scale);
        int gz = Math.floorDiv(z, scale);
        double fx = (double) Math.floorMod(x, scale) / scale;
        double fz = (double) Math.floorMod(z, scale) / scale;
        double a = unit(gx, gz, salt);
        double b = unit(gx + 1, gz, salt);
        double c = unit(gx, gz + 1, salt);
        double d = unit(gx + 1, gz + 1, salt);
        double sx = fx * fx * (3 - 2 * fx);
        double sz = fz * fz * (3 - 2 * fz);
        return (a + (b - a) * sx) * (1 - sz) + (c + (d - c) * sx) * sz;
    }

    private BlockState at(int c, int i) {
        if (i < 0 || i >= height) {
            return null;
        }
        return out[c * height + i];
    }

    private void put(int c, int i, BlockState state) {
        if (i >= 0 && i < height) {
            out[c * height + i] = state;
        }
    }

    private boolean free(int c, int i) {
        BlockState s = at(c, i);
        if (s == null || !present[c]) {
            return false;
        }
        return s.isAir() || SurfacePass.kind(s) == SurfacePass.OTHER && s.getFluidState().isEmpty();
    }

    private int ground(int c) {
        return sp.groundDest[c] - minY;
    }

    private boolean usable(int c) {
        int g = ground(c);
        return sp.active[c] && present[c] && sp.groundDest[c] != Integer.MIN_VALUE && g >= 4 && g < height - 36;
    }

    void run(BlockState[] out, boolean[] present, int chunkX, int chunkZ) {
        this.out = out;
        this.present = present;
        this.chunkX = chunkX;
        this.chunkZ = chunkZ;
        for (int c = 0; c < 256; c++) {
            if (!usable(c) || sp.flavor[c] < 0) {
                continue;
            }
            int wx = (chunkX << 4) + (c & 15);
            int wz = (chunkZ << 4) + (c >> 4);
            if (nether) {
                netherColumn(c, wx, wz);
            } else if (!end) {
                overworldColumn(c, wx, wz);
            }
        }
        pools();
        if (nether) {
            caveGlow();
            fungi();
        } else if (end) {
            chorus();
        } else {
            trees();
        }
    }

    private static final IslandType[] TYPES = IslandType.values();

    private IslandType family(int c) {
        int k = sp.family[c] - 1;
        return k >= 0 && k < TYPES.length ? TYPES[k] : null;
    }

    // Basins

    private boolean solidCell(int c, int i) {
        BlockState s = at(c, i);
        return s != null && SurfacePass.kind(s) == SurfacePass.GROUND;
    }

    // A pool of water or lava dug into a basin and sealed by its own rim, built whole inside one chunk.
    private void pools() {
        int lc = 7 + (int) (unit(chunkX, chunkZ, 91) * 2);
        int lz = 7 + (int) (unit(chunkX, chunkZ, 92) * 2);
        int centre = lz << 4 | lc;
        int kind = sp.poolOf[centre];
        if (kind == 0 || (kind == 2) != nether) {
            return;
        }
        double radius = (kind == 2 ? 4.6 : 3.8) * (0.78 + 0.22 * unit(chunkX, chunkZ, 93));
        double phase = unit(chunkX, chunkZ, 94) * 6.28;
        int[] disc = new int[256];
        int[] ring = new int[256];
        int nd = 0;
        int nr = 0;
        int lo = Integer.MAX_VALUE;
        int hiGround = Integer.MIN_VALUE;
        int ringLo = Integer.MAX_VALUE;
        int ringHi = Integer.MIN_VALUE;
        for (int z = 0; z < 16; z++) {
            for (int x = 0; x < 16; x++) {
                double dx = x - lc;
                double dz = z - lz;
                double d = Math.sqrt(dx * dx + dz * dz);
                double r = radius * (0.92 + 0.16 * Math.sin(3 * Math.atan2(dz, dx) + phase));
                int c = z << 4 | x;
                if (d <= r) {
                    if (!usable(c) || sp.poolOf[c] != kind || sp.steep[c]) {
                        return;
                    }
                    disc[nd++] = c;
                    hiGround = Math.max(hiGround, ground(c));
                } else if (d <= r + 1.7) {
                    if (!usable(c) || sp.steep[c]) {
                        return;
                    }
                    ring[nr++] = c;
                    ringLo = Math.min(ringLo, ground(c));
                    ringHi = Math.max(ringHi, ground(c));
                }
            }
        }
        if (nd < 6 || nr == 0 || ringHi - ringLo > 4) {
            return;
        }
        int level = ringLo - 1;
        if (level < 8 || hiGround - level > 7) {
            return;
        }
        for (int k = 0; k < nr; k++) {
            int c = ring[k];
            if (!solidCell(c, level) || !solidCell(c, level - 1) || !solidCell(c, level - 2)) {
                return;
            }
        }
        for (int k = 0; k < nd; k++) {
            int c = disc[k];
            BlockState above = at(c, ground(c) + 1);
            if (above != null && SurfacePass.kind(above) == SurfacePass.TRUNK) {
                return;
            }
        }
        BlockState liquid = (kind == 2 ? Blocks.LAVA : Blocks.WATER).defaultBlockState();
        BlockState bed = (kind == 2 ? Blocks.BASALT : Blocks.CLAY).defaultBlockState();
        BlockState hot = Blocks.MAGMA_BLOCK.defaultBlockState();
        for (int k = 0; k < nd; k++) {
            int c = disc[k];
            int g = ground(c);
            for (int y = level + 1; y <= Math.max(g, level) + 6; y++) {
                if (at(c, y) != null) {
                    put(c, y, AIR);
                }
            }
            put(c, level, liquid);
            put(c, level - 1, liquid);
            int wx = (chunkX << 4) + (c & 15);
            int wz = (chunkZ << 4) + (c >> 4);
            put(c, level - 2, kind == 2 && unit(wx, wz, 95) < 0.22 ? hot : bed);
            for (int y = level - 3; y >= Math.max(1, level - 6); y--) {
                BlockState below = at(c, y);
                if (below != null && !below.isAir() && SurfacePass.kind(below) != SurfacePass.OTHER) {
                    break;
                }
                put(c, y, bed);
            }
        }
    }

    // Glowstone clusters hang from the ceilings of caverns, and quartz shows in the walls.
    private void caveGlow() {
        for (int c = 0; c < 256; c++) {
            IslandType f = family(c);
            if ((f != IslandType.ASH_CAVERN && f != IslandType.INVERTED_FANGS && f != IslandType.BASALT_ORGAN)
                    || !usable(c)) {
                continue;
            }
            int wx = (chunkX << 4) + (c & 15);
            int wz = (chunkZ << 4) + (c >> 4);
            int g = ground(c);
            int start = 0;
            while (start < g && (at(c, start) == null || at(c, start).isAir())) {
                start++;
            }
            for (int i = Math.max(4, start); i < g - 7; i++) {
                BlockState here = at(c, i);
                if (here == null || !here.isAir() || !hasFloor(c, i)) {
                    continue;
                }
                BlockState above = at(c, i + 1);
                BlockState below = at(c, i - 1);
                if (above != null && netherSolid(above)) {
                    double r = unit(wx, wz + i * 131, 101);
                    if (r < 0.020) {
                        put(c, i + 1, Blocks.GLOWSTONE.defaultBlockState());
                        int n = (int) (unit(wx, wz + i * 131, 102) * 3);
                        for (int k = 0; k < n && free(c, i - k); k++) {
                            put(c, i - k, Blocks.GLOWSTONE.defaultBlockState());
                        }
                    } else if (r < 0.045) {
                        put(c, i + 1, Blocks.NETHER_QUARTZ_ORE.defaultBlockState());
                    }
                }
                if (below != null && netherSolid(below) && unit(wx, wz + i * 131, 103) < 0.03) {
                    put(c, i - 1, Blocks.NETHER_QUARTZ_ORE.defaultBlockState());
                }
            }
        }
    }

    // Overworld

    private void overworldColumn(int c, int wx, int wz) {
        int g = ground(c);
        BlockState top = at(c, g);
        if (top == null) {
            return;
        }
        boolean lush = top.is(Blocks.GRASS_BLOCK) || top.is(Blocks.PODZOL) || top.is(Blocks.MOSS_BLOCK);
        if (lush) {
            lushCave(c, wx, wz, g);
        }
        underside(c, wx, wz, g, top);
        if (sp.filled[c] && top.is(Blocks.GRASS_BLOCK) && free(c, g + 1) && !sp.steep[c]) {
            double r = unit(wx, wz, 11);
            if (r < 0.16) {
                put(c, g + 1, Blocks.SHORT_GRASS.defaultBlockState());
            } else if (r < 0.185) {
                put(c, g + 1, Blocks.DANDELION.defaultBlockState());
            } else if (r < 0.21) {
                put(c, g + 1, Blocks.POPPY.defaultBlockState());
            }
        }
    }

    // Moss, carpets, hanging vines and dripstone in cave air under the ground.
    private void lushCave(int c, int wx, int wz, int g) {
        int start = 0;
        while (start < g && (at(c, start) == null || at(c, start).isAir())) {
            start++;
        }
        for (int i = Math.max(3, start); i < g - 7; i++) {
            BlockState here = at(c, i);
            if (here == null || !here.isAir() || !hasFloor(c, i)) {
                continue;
            }
            BlockState below = at(c, i - 1);
            BlockState above = at(c, i + 1);
            if (below != null && stoneLike(below)) {
                double r = unit(wx, wz + i * 131, 21);
                if (r < 0.60) {
                    put(c, i - 1, Blocks.MOSS_BLOCK.defaultBlockState());
                    double q = unit(wx, wz + i * 131, 22);
                    if (q < 0.45) {
                        put(c, i, Blocks.MOSS_CARPET.defaultBlockState());
                    } else if (q < 0.60) {
                        put(c, i, Blocks.SHORT_GRASS.defaultBlockState());
                    }
                }
            }
            if (above != null && stoneLike(above)) {
                double r = unit(wx, wz + i * 131, 23);
                if (r < 0.17) {
                    hang(c, i, 1 + (int) (unit(wx, wz + i * 131, 24) * 5), true);
                }
            }
        }
    }

    // Cave air has rock somewhere below it; the void under an island does not.
    private boolean hasFloor(int c, int i) {
        for (int k = 1; k <= 14 && i - k >= 0; k++) {
            BlockState s = at(c, i - k);
            if (s != null && SurfacePass.kind(s) == SurfacePass.GROUND) {
                return true;
            }
        }
        return false;
    }

    // Glowing vines drop from the rim of the underside on grassy islands.
    private void underside(int c, int wx, int wz, int g, BlockState top) {
        boolean lushy = sp.lush[c];
        if (sp.depth[c] >= (lushy ? 30 : 16) || !top.is(Blocks.GRASS_BLOCK)
                || unit(wx, wz, 31) >= (lushy ? 0.30 : 0.09)) {
            return;
        }
        int b = 0;
        while (b < g && (at(c, b) == null || at(c, b).isAir())) {
            b++;
        }
        if (b < 3 || b >= g - 4) {
            return;
        }
        BlockState bottom = at(c, b);
        if (!stoneLike(bottom)) {
            return;
        }
        put(c, b, Blocks.MOSS_BLOCK.defaultBlockState());
        hang(c, b - 1, 3 + (int) (unit(wx, wz, 32) * (lushy ? 12 : 7)), true);
    }

    private static boolean stoneLike(BlockState s) {
        return s.is(BlockTags.BASE_STONE_OVERWORLD) || s.is(Blocks.DIRT) || s.is(Blocks.TUFF)
                || s.is(Blocks.MOSS_BLOCK) || s.is(Blocks.COARSE_DIRT) || s.is(Blocks.GRAVEL);
    }

    // A chain of cave vines hanging from cell i downwards while the cells are free air.
    private void hang(int c, int i, int length, boolean berries) {
        int n = 0;
        while (n < length && i - n > 1) {
            BlockState s = at(c, i - n);
            if (s == null || !s.isAir()) {
                break;
            }
            n++;
        }
        for (int k = 0; k < n; k++) {
            boolean last = k == n - 1;
            BlockState vine = last ? Blocks.CAVE_VINES.defaultBlockState() : Blocks.CAVE_VINES_PLANT.defaultBlockState();
            if (berries && (k + c) % 3 == 0) {
                vine = vine.setValue(BlockStateProperties.BERRIES, true);
            }
            put(c, i - k, vine);
        }
    }

    // Whole trees on ground that vanilla left bare, such as former ocean floors.
    private void trees() {
        for (int gx = 0; gx < 3; gx++) {
            for (int gz = 0; gz < 3; gz++) {
                int wxCell = (chunkX << 4) + gx;
                int wzCell = (chunkZ << 4) + gz;
                int lx = 2 + gx * 4 + (int) (unit(wxCell, wzCell, 41) * 4);
                int lz = 2 + gz * 4 + (int) (unit(wxCell, wzCell, 42) * 4);
                int c = lz << 4 | lx;
                if (!usable(c) || !sp.filled[c] || sp.steep[c] || sp.depth[c] < 7 || unit(wxCell, wzCell, 43) > 0.34) {
                    continue;
                }
                int g = ground(c);
                BlockState top = at(c, g);
                if (top == null || !top.is(Blocks.GRASS_BLOCK) || !free(c, g + 1)) {
                    continue;
                }
                int wx = (chunkX << 4) + lx;
                int wz = (chunkZ << 4) + lz;
                boolean birch = unit(wx, wz, 44) < 0.28;
                int h = 4 + (int) (unit(wx, wz, 45) * 3);
                buildOak(c, lx, lz, g, h, birch);
            }
        }
    }

    private void buildOak(int c, int lx, int lz, int g, int h, boolean birch) {
        BlockState log = (birch ? Blocks.BIRCH_LOG : Blocks.OAK_LOG).defaultBlockState();
        BlockState leaves = (birch ? Blocks.BIRCH_LEAVES : Blocks.OAK_LEAVES).defaultBlockState()
                .setValue(LeavesBlock.PERSISTENT, true);
        for (int y = 1; y <= h + 1; y++) {
            for (int dz = -2; dz <= 2; dz++) {
                for (int dx = -2; dx <= 2; dx++) {
                    int r = Math.max(Math.abs(dx), Math.abs(dz));
                    int layer = y - (h - 2);
                    boolean leaf = layer >= 0 && layer <= 3
                            && (layer < 2 ? r <= 2 && !(r == 2 && Math.abs(dx) == 2 && Math.abs(dz) == 2)
                            : layer == 2 ? r <= 1 : Math.abs(dx) + Math.abs(dz) <= 1);
                    boolean trunk = dx == 0 && dz == 0 && y <= h;
                    if (!leaf && !trunk) {
                        continue;
                    }
                    int x = lx + dx;
                    int z = lz + dz;
                    if (x < 0 || x > 15 || z < 0 || z > 15) {
                        return;
                    }
                    if (!free(z << 4 | x, g + y)) {
                        return;
                    }
                }
            }
        }
        for (int y = 1; y <= h + 1; y++) {
            for (int dz = -2; dz <= 2; dz++) {
                for (int dx = -2; dx <= 2; dx++) {
                    int r = Math.max(Math.abs(dx), Math.abs(dz));
                    int layer = y - (h - 2);
                    boolean leaf = layer >= 0 && layer <= 3
                            && (layer < 2 ? r <= 2 && !(r == 2 && Math.abs(dx) == 2 && Math.abs(dz) == 2)
                            : layer == 2 ? r <= 1 : Math.abs(dx) + Math.abs(dz) <= 1);
                    int cc = (lz + dz) << 4 | (lx + dx);
                    if (dx == 0 && dz == 0 && y <= h) {
                        put(cc, g + y, log);
                    } else if (leaf) {
                        put(cc, g + y, leaves);
                    }
                }
            }
        }
    }

    // Nether

    private static boolean netherSolid(BlockState s) {
        return s.is(BlockTags.BASE_STONE_NETHER) || s.is(Blocks.CRIMSON_NYLIUM) || s.is(Blocks.WARPED_NYLIUM)
                || s.is(Blocks.SOUL_SAND) || s.is(Blocks.SOUL_SOIL) || s.is(Blocks.BASALT)
                || s.is(Blocks.SMOOTH_BASALT) || s.is(Blocks.BLACKSTONE) || s.is(Blocks.GRAVEL);
    }

    private void clearAbove(int c, int g) {
        for (int i = g + 1; i < Math.min(height, g + 26); i++) {
            BlockState s = at(c, i);
            if (s == null) {
                break;
            }
            byte k = SurfacePass.kind(s);
            if (k == SurfacePass.TRUNK || k == SurfacePass.CANOPY
                    || k == SurfacePass.OTHER && s.getFluidState().isEmpty() && !s.isAir()) {
                put(c, i, AIR);
            }
        }
    }

    // Surface theme per island, lava pools and basalt spires.
    private void netherColumn(int c, int wx, int wz) {
        int g = ground(c);
        BlockState top = at(c, g);
        if (top == null || !netherSolid(top)) {
            return;
        }
        int flavor = sp.flavor[c];
        clearAbove(c, g);
        double r = unit(wx, wz, 51);
        BlockState rock = Blocks.NETHERRACK.defaultBlockState();
        switch (flavor) {
            case 1 -> {
                put(c, g, Blocks.CRIMSON_NYLIUM.defaultBlockState());
                if (r < 0.20) {
                    put(c, g + 1, Blocks.CRIMSON_ROOTS.defaultBlockState());
                }
            }
            case 2 -> {
                put(c, g, Blocks.WARPED_NYLIUM.defaultBlockState());
                if (r < 0.18) {
                    put(c, g + 1, Blocks.WARPED_ROOTS.defaultBlockState());
                } else if (r < 0.26) {
                    put(c, g + 1, Blocks.NETHER_SPROUTS.defaultBlockState());
                } else if (r < 0.30 && family(c) == IslandType.WARPED_SHELVES && !sp.steep[c]) {
                    int len = 1 + (int) (unit(wx, wz, 54) * 4);
                    int n = 0;
                    while (n < len && free(c, g + 1 + n)) {
                        n++;
                    }
                    for (int k = 0; k < n; k++) {
                        put(c, g + 1 + k, k == n - 1 ? Blocks.TWISTING_VINES.defaultBlockState()
                                : Blocks.TWISTING_VINES_PLANT.defaultBlockState());
                    }
                }
            }
            case 3 -> {
                double q = unit(wx, wz, 52);
                BlockState b = q < 0.30 ? Blocks.BLACKSTONE.defaultBlockState()
                        : q < 0.42 ? Blocks.SMOOTH_BASALT.defaultBlockState() : Blocks.BASALT.defaultBlockState();
                put(c, g, b);
                put(c, g - 1, Blocks.BASALT.defaultBlockState());
            }
            case 4 -> {
                put(c, g, (r < 0.45 ? Blocks.SOUL_SOIL : Blocks.SOUL_SAND).defaultBlockState());
                put(c, g - 1, Blocks.SOUL_SOIL.defaultBlockState());
            }
            default -> put(c, g, rock);
        }
        boolean pool = false;
        if (!sp.steep[c] && sp.depth[c] >= 8 && vnoise(61, wx, wz, 26) > 0.80) {
            BlockState under = at(c, g - 2);
            if (under != null && SurfacePass.kind(under) == SurfacePass.GROUND) {
                put(c, g, AIR);
                put(c, g - 1, Blocks.LAVA.defaultBlockState());
                put(c, g + 1, AIR);
                pool = true;
            }
        }
        double n = vnoise(62, wx, wz, 5);
        double threshold = flavor == 3 ? 0.76 : flavor == 0 || flavor == 4 ? 0.90 : 1.1;
        if (!pool && n > threshold && !sp.steep[c] && sp.depth[c] >= 4) {
            int spire = 2 + (int) ((n - threshold) / (1 - threshold) * 14);
            BlockState b = unit(wx, wz, 53) < 0.18 ? Blocks.BLACKSTONE.defaultBlockState()
                    : Blocks.BASALT.defaultBlockState();
            for (int k = 1; k <= spire; k++) {
                if (!free(c, g + k)) {
                    break;
                }
                put(c, g + k, b);
            }
        }
    }

    // Crimson and warped fungi: a stem and a layered cap of wart blocks, with shroomlight and weeping vines.
    private void fungi() {
        for (int gx = 0; gx < 3; gx++) {
            for (int gz = 0; gz < 3; gz++) {
                int wxCell = (chunkX << 4) + gx;
                int wzCell = (chunkZ << 4) + gz;
                int lx = 3 + gx * 3 + (int) (unit(wxCell, wzCell, 71) * 3);
                int lz = 3 + gz * 3 + (int) (unit(wxCell, wzCell, 72) * 3);
                int c = lz << 4 | lx;
                if (!usable(c) || sp.steep[c] || sp.depth[c] < 8) {
                    continue;
                }
                int flavor = sp.flavor[c];
                boolean forest = family(c) == IslandType.CRIMSON_LABYRINTH || family(c) == IslandType.WARPED_SHELVES;
                if ((flavor != 1 && flavor != 2) || unit(wxCell, wzCell, 73) > (forest ? 0.74 : 0.42)) {
                    continue;
                }
                int g = ground(c);
                BlockState top = at(c, g);
                if (top == null || !(top.is(Blocks.CRIMSON_NYLIUM) || top.is(Blocks.WARPED_NYLIUM))) {
                    continue;
                }
                int wx = (chunkX << 4) + lx;
                int wz = (chunkZ << 4) + lz;
                buildFungus(c, lx, lz, g, 5 + (int) (unit(wx, wz, 74) * 6), flavor == 1);
            }
        }
    }

    private boolean capCell(int dx, int dz, int layer) {
        int d2 = dx * dx + dz * dz;
        return switch (layer) {
            case 0, 1 -> d2 <= 10;
            case 2 -> d2 <= 5;
            default -> d2 <= 1;
        };
    }

    private void buildFungus(int c, int lx, int lz, int g, int h, boolean crimson) {
        BlockState stem = (crimson ? Blocks.CRIMSON_STEM : Blocks.WARPED_STEM).defaultBlockState();
        BlockState wart = (crimson ? Blocks.NETHER_WART_BLOCK : Blocks.WARPED_WART_BLOCK).defaultBlockState();
        BlockState lamp = Blocks.SHROOMLIGHT.defaultBlockState();
        for (int y = 1; y <= h + 1; y++) {
            for (int dz = -3; dz <= 3; dz++) {
                for (int dx = -3; dx <= 3; dx++) {
                    int layer = y - (h - 2);
                    boolean cap = layer >= 0 && layer <= 3 && capCell(dx, dz, layer);
                    boolean trunk = dx == 0 && dz == 0 && y <= h;
                    if (!cap && !trunk) {
                        continue;
                    }
                    int x = lx + dx;
                    int z = lz + dz;
                    if (x < 0 || x > 15 || z < 0 || z > 15 || !free(z << 4 | x, g + y)
                            || !sp.active[z << 4 | x]) {
                        return;
                    }
                }
            }
        }
        int wxRoot = (chunkX << 4) + lx;
        int wzRoot = (chunkZ << 4) + lz;
        for (int y = 1; y <= h + 1; y++) {
            for (int dz = -3; dz <= 3; dz++) {
                for (int dx = -3; dx <= 3; dx++) {
                    int layer = y - (h - 2);
                    int cc = (lz + dz) << 4 | (lx + dx);
                    if (dx == 0 && dz == 0 && y <= h) {
                        put(cc, g + y, stem);
                    } else if (layer >= 0 && layer <= 3 && capCell(dx, dz, layer)) {
                        boolean light = layer == 0 && unit(wxRoot + dx, wzRoot + dz, 75) < 0.22;
                        put(cc, g + y, light ? lamp : wart);
                    }
                }
            }
        }
        if (crimson) {
            for (int dz = -3; dz <= 3; dz++) {
                for (int dx = -3; dx <= 3; dx++) {
                    if (dx * dx + dz * dz < 6 || dx * dx + dz * dz > 10 || unit(wxRoot + dx, wzRoot + dz, 76) > 0.35) {
                        continue;
                    }
                    int cc = (lz + dz) << 4 | (lx + dx);
                    int len = 2 + (int) (unit(wxRoot + dx, wzRoot + dz, 77) * 5);
                    int n = 0;
                    while (n < len && free(cc, g + h - 3 - n) && g + h - 3 - n > g + 1) {
                        n++;
                    }
                    for (int k = 0; k < n; k++) {
                        put(cc, g + h - 3 - k, k == n - 1 ? Blocks.WEEPING_VINES.defaultBlockState()
                                : Blocks.WEEPING_VINES_PLANT.defaultBlockState());
                    }
                }
            }
        }
    }

    // End

    private BlockState plant(boolean up, boolean down, Direction side) {
        BlockState s = Blocks.CHORUS_PLANT.defaultBlockState().setValue(BlockStateProperties.UP, up)
                .setValue(BlockStateProperties.DOWN, down);
        if (side != null) {
            s = s.setValue(sideProperty(side), true);
        }
        return s;
    }

    private static net.minecraft.world.level.block.state.properties.BooleanProperty sideProperty(Direction d) {
        return switch (d) {
            case NORTH -> BlockStateProperties.NORTH;
            case SOUTH -> BlockStateProperties.SOUTH;
            case EAST -> BlockStateProperties.EAST;
            default -> BlockStateProperties.WEST;
        };
    }

    private void chorus() {
        BlockState flower = Blocks.CHORUS_FLOWER.defaultBlockState().setValue(ChorusFlowerBlock.AGE, 5);
        Direction[] dirs = {Direction.NORTH, Direction.SOUTH, Direction.EAST, Direction.WEST};
        for (int gx = 0; gx < 3; gx++) {
            for (int gz = 0; gz < 3; gz++) {
                int wxCell = (chunkX << 4) + gx;
                int wzCell = (chunkZ << 4) + gz;
                int lx = 3 + gx * 3 + (int) (unit(wxCell, wzCell, 81) * 3);
                int lz = 3 + gz * 3 + (int) (unit(wxCell, wzCell, 82) * 3);
                int c = lz << 4 | lx;
                if (!usable(c) || sp.steep[c] || sp.depth[c] < 5
                        || unit(wxCell, wzCell, 83) > (family(c) != null && family(c).added() ? 0.52 : 0.30)) {
                    continue;
                }
                int g = ground(c);
                BlockState top = at(c, g);
                if (top == null || !top.is(Blocks.END_STONE)) {
                    continue;
                }
                int wx = (chunkX << 4) + lx;
                int wz = (chunkZ << 4) + lz;
                int h = 3 + (int) (unit(wx, wz, 84) * 4);
                boolean branch = unit(wx, wz, 85) < 0.55 && h >= 4;
                Direction d = dirs[(int) (unit(wx, wz, 86) * 4) & 3];
                int bx = lx + d.getStepX();
                int bz = lz + d.getStepZ();
                int bc = bz << 4 | bx;
                int by = 2 + (int) (unit(wx, wz, 87) * (h - 2));
                boolean ok = true;
                for (int y = 1; y <= h + 1 && ok; y++) {
                    ok = free(c, g + y);
                }
                if (branch) {
                    ok = ok && bx > 0 && bx < 15 && bz > 0 && bz < 15 && free(bc, g + by) && free(bc, g + by + 1)
                            && free(bc, g + by + 2) && sp.active[bc];
                }
                if (!ok) {
                    continue;
                }
                for (int y = 1; y <= h; y++) {
                    boolean side = branch && y == by;
                    put(c, g + y, plant(true, true, side ? d : null));
                }
                put(c, g + h + 1, flower);
                if (branch) {
                    put(bc, g + by, plant(true, false, d.getOpposite()));
                    put(bc, g + by + 1, plant(true, true, null));
                    put(bc, g + by + 2, flower);
                }
            }
        }
    }
}
