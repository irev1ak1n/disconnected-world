package dev.disconnected.mod;

import dev.disconnected.core.Island;
import dev.disconnected.core.IslandField;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BiomeTags;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.LevelResource;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/** Picks the world spawn once, on a surface island with solid ground, headroom and nearby wood. */
final class SpawnSafety {
    private static final int SEARCH_RADIUS = 512;
    private static final int FAR_RADIUS = 2048;
    private static final int MAX_ISLANDS = 1200;
    private static final long TIME_BUDGET_NANOS = 30_000_000_000L;

    private SpawnSafety() {
    }

    static void apply(MinecraftServer server) {
        if (!DisconnectedWorld.settings().spawnSafety()) {
            return;
        }
        Path marker = server.getWorldPath(LevelResource.ROOT).resolve("disconnectedworld-spawn.txt");
        if (Files.exists(marker)) {
            return;
        }
        ServerLevel level = server.overworld();
        BlockPos spawn = find(level);
        if (spawn == null) {
            DisconnectedWorld.LOGGER.warn("no safe spawn island found within {} blocks; keeping vanilla spawn",
                    SEARCH_RADIUS);
            return;
        }
        SpawnCompat.setSpawn(level, spawn);
        // The random spread around spawn could land players in the void.
        for (String rule : new String[]{"gamerule spawnRadius 0", "gamerule spawn_radius 0"}) {
            server.getCommands().performPrefixedCommand(
                    server.createCommandSourceStack().withSuppressedOutput(), rule);
        }
        try {
            Files.writeString(marker, spawn.getX() + " " + spawn.getY() + " " + spawn.getZ() + "\n",
                    StandardCharsets.UTF_8);
        } catch (IOException e) {
            DisconnectedWorld.LOGGER.warn("could not record the spawn position", e);
        }
        DisconnectedWorld.LOGGER.info("world spawn set to {}", spawn);
    }

    // A new player who appears over the void is moved to the world spawn once; veterans are left alone.
    static void onJoin(net.minecraft.server.level.ServerPlayer player) {
        if (!DisconnectedWorld.settings().spawnSafety() || TagCompat.seen(player)) {
            return;
        }
        player.addTag("dw_seen");
        ServerLevel level = player.level() instanceof ServerLevel l ? l : null;
        if (level == null) {
            return;
        }
        MinecraftServer server = level.getServer();
        BlockPos spawn = SpawnCompat.spawn(server);
        // Vanilla drops new players on the topmost island over the spawn column, which may be unsafe.
        if (player.blockPosition().distSqr(spawn) < 9) {
            return;
        }
        DisconnectedWorld.LOGGER.info("new player {} at {} goes to the spawn", player.getName().getString(),
                player.blockPosition().toShortString());
        // The player is not fully in the world while the join event runs, so wait for the next server task.
        ServerLevel overworld = server.overworld();
        server.execute(() -> SpawnCompat.teleport(player, overworld, spawn));
    }

    static BlockPos find(ServerLevel level) {
        IslandField field = DisconnectedWorld.field(level, ChunkCompat.minY(level), ChunkCompat.minY(level) + level.getHeight());
        // Dry surface islands near the origin first, then the same kind further out, then anything safe nearby.
        BlockPos found = locate(level, field, SEARCH_RADIUS, 0, true);
        if (found == null) {
            found = locate(level, field, FAR_RADIUS, 0, false);
        }
        if (found == null) {
            found = locate(level, field, SEARCH_RADIUS, 2, false);
        }
        if (found == null) {
            DisconnectedWorld.LOGGER.info("spawn search rejections: {}", REASONS);
        }
        return found;
    }

    // Tier 0 is a surface island over dry land, 1 a surface island over water, 2 anything else.
    private static int tier(ServerLevel level, Island island) {
        if (!Commands.category(island).equals("surface")) {
            return 2;
        }
        BlockPos middle = new BlockPos((island.minX() + island.maxX()) / 2, level.getSeaLevel() + 1,
                (island.minZ() + island.maxZ()) / 2);
        var biome = level.getBiome(middle);
        return biome.is(BiomeTags.IS_OCEAN) || biome.is(BiomeTags.IS_RIVER) ? 1 : 0;
    }

    private static BlockPos locate(ServerLevel level, IslandField field, int radius, int maxTier,
                                   boolean loadedFirst) {
        record Candidate(Island island, int tier) {
        }
        List<Candidate> candidates = new ArrayList<>();
        for (Island island : field.inArea(-radius, -radius, radius, radius)) {
            int least = field.layoutVersion() >= 5 ? 56 : 10;
            if (island.width() >= least && island.length() >= least) {
                int tier = tier(level, island);
                if (tier <= maxTier) {
                    candidates.add(new Candidate(island, tier));
                }
            }
        }
        candidates.sort(Comparator.comparingInt(Candidate::tier).thenComparingDouble(
                c -> sq((c.island().minX() + c.island().maxX()) / 2.0)
                        + sq((c.island().minZ() + c.island().maxZ()) / 2.0)));
        List<Island> islands = candidates.stream().map(Candidate::island).toList();
        DisconnectedWorld.LOGGER.info("spawn search: {} candidate islands within {} blocks (tier <= {})",
                islands.size(), radius, maxTier);
        BlockPos found = null;
        if (loadedFirst) {
            // First look only at chunks that are already loaded around the origin.
            found = search(level, field, islands, false, System.nanoTime() + 5_000_000_000L);
        }
        // A water-heavy start can use up one slice of candidates, so keep going with the next slice.
        for (int from = 0; found == null && from < islands.size(); from += MAX_ISLANDS) {
            List<Island> slice = islands.subList(from, Math.min(islands.size(), from + MAX_ISLANDS));
            found = search(level, field, slice, true, System.nanoTime() + TIME_BUDGET_NANOS);
        }
        return found;
    }

    private static BlockPos search(ServerLevel level, IslandField field, List<Island> islands, boolean load,
                                   long deadline) {
        BlockPos fallback = null;
        int fallbackAt = 0;
        for (int n = 0; n < Math.min(MAX_ISLANDS, islands.size()); n++) {
            if (System.nanoTime() > deadline || (fallback != null && n - fallbackAt > 100)) {
                break;
            }
            Island island = islands.get(n);
            BlockPos best = null;
            for (int dx = -2; dx <= 2 && best == null; dx++) {
                for (int dz = -2; dz <= 2 && best == null; dz++) {
                    best = standable(level, field, island, (island.minX() + island.maxX()) / 2 + dx * 2,
                            (island.minZ() + island.maxZ()) / 2 + dz * 2, load);
                }
            }
            if (best == null) {
                continue;
            }
            if (hasWood(level, island, load)) {
                return best;
            }
            if (fallback == null) {
                fallback = best;
                fallbackAt = n;
            }
        }
        return fallback;
    }

    private static int rejected;

    private static final java.util.Map<String, Integer> REASONS = new java.util.TreeMap<>();

    private static void reject(String reason) {
        REASONS.merge(reason, 1, Integer::sum);
    }

    private static double sq(double v) {
        return v * v;
    }

    private static BlockPos standable(ServerLevel level, IslandField field, Island island, int x, int z,
                                      boolean load) {
        if (!load && !level.hasChunk(x >> 4, z >> 4)) {
            return null;
        }
        level.getChunk(x >> 4, z >> 4);
        int bottom = field.columnBottom(island, x, z);
        if (bottom == IslandField.CUT) {
            reject("cut column");
            return null;
        }
        // The column heightmap belongs to the topmost island, so look for this island's own ground.
        BlockPos ground = null;
        for (int y = island.top() - 1; y >= bottom; y--) {
            BlockPos pos = new BlockPos(x, y, z);
            BlockState state = level.getBlockState(pos);
            if (!state.getCollisionShape(level, pos).isEmpty() || !state.getFluidState().isEmpty()) {
                ground = pos;
                break;
            }
        }
        if (ground == null) {
            reject("no ground");
            return null;
        }
        BlockState below = level.getBlockState(ground);
        boolean falling = below.is(Blocks.SAND) || below.is(Blocks.GRAVEL) || below.is(Blocks.RED_SAND);
        BlockState support = level.getBlockState(ground.below());
        if (!below.isSolid() || !below.getFluidState().isEmpty() || below.is(BlockTags.LEAVES)
                || below.is(Blocks.MAGMA_BLOCK) || below.is(Blocks.CACTUS)
                || (falling && !support.isSolid())) {
            reject("ground " + below.getBlock().getDescriptionId());
            return null;
        }
        BlockPos feet = ground.above();
        for (int i = 0; i < 2; i++) {
            BlockState state = level.getBlockState(feet.above(i));
            // Flowers, berry bushes and webs have no collision, but players should not start inside them.
            if (!state.getCollisionShape(level, feet.above(i)).isEmpty() || !state.getFluidState().isEmpty()
                    || !(state.isAir() || state.canBeReplaced())) {
                reject("headroom");
                return null;
            }
        }
        // No lava next to the landing spot.
        for (BlockPos near : BlockPos.betweenClosed(feet.offset(-2, -1, -2), feet.offset(2, 1, 2))) {
            if (level.getBlockState(near).is(Blocks.LAVA) || level.getBlockState(near).is(Blocks.FIRE)) {
                reject("hazard");
                return null;
            }
        }
        return feet;
    }

    private static boolean hasWood(ServerLevel level, Island island, boolean load) {
        int step = Math.max(2, Math.min(island.width(), island.length()) / 24);
        for (int x = island.minX(); x < island.maxX(); x += step) {
            for (int z = island.minZ(); z < island.maxZ(); z += step) {
                if (!load && !level.hasChunk(x >> 4, z >> 4)) {
                    continue;
                }
                level.getChunk(x >> 4, z >> 4);
                for (int y = island.top() - 1; y >= Math.max(island.minY(), island.top() - 48); y--) {
                    if (level.getBlockState(new BlockPos(x, y, z)).is(BlockTags.LOGS)) {
                        return true;
                    }
                }
            }
        }
        return false;
    }
}
