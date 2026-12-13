package dev.disconnected.mod;

import dev.disconnected.core.IslandField;
import it.unimi.dsi.fastutil.longs.LongSet;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.StructurePiece;
import net.minecraft.world.level.levelgen.structure.StructureStart;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Decides where each structure goes. A structure moves as one unit by the lift of the island that hosts its
 * anchor, so all its pieces keep their relative heights. Pieces only appear where an island exists, except
 * progression-critical pieces, which are always placed. A structure with no host island is removed.
 */
final class StructureMoves {
    // Whole structures that are always placed: loot rooms and Elytra ships must stay complete.
    private static final Set<String> KEEP_WHOLE = Set.of("minecraft:bastion_remnant", "minecraft:end_city");
    // Structures whose existence the game's progression depends on, even without a host island.
    private static final Set<String> CRITICAL = Set.of("minecraft:stronghold", "minecraft:fortress",
            "minecraft:bastion_remnant", "minecraft:end_city");

    /** One piece box to relocate. drop means the piece is cut away without being placed anywhere. */
    record Moved(BoundingBox box, int lift, boolean forced, boolean drop) {
    }

    /** Where a structure ends up; used by both chunk processing and start cleanup. */
    record Plan(int lift, boolean drop, boolean wholeKept) {
    }

    private StructureMoves() {
    }

    static String idOf(ServerLevel level, Structure structure) {
        var id = ChunkCompat.structures(level.registryAccess()).getKey(structure);
        return id == null ? "" : id.toString();
    }

    static Plan plan(String id, StructureStart start, IslandField field) {
        List<StructurePiece> pieces = start.getPieces();
        if (pieces.isEmpty()) {
            return new Plan(0, true, false);
        }
        BlockPos anchor = pieces.get(0).getBoundingBox().getCenter();
        Integer host = field.hostLift(anchor.getX(), anchor.getY(), anchor.getZ());
        boolean whole = Protection.enabled() && KEEP_WHOLE.contains(id);
        if (host != null) {
            return new Plan(host, false, whole);
        }
        if (Protection.enabled() && CRITICAL.contains(id)) {
            return new Plan(0, false, whole);
        }
        return new Plan(0, true, false);
    }

    /** Pieces from every structure that reaches the chunk, with their destination lift. */
    static List<Moved> collect(ServerLevel level, ChunkAccess chunk, Protection.StartChunks starts,
                               IslandField field) {
        List<Moved> out = new ArrayList<>();
        int cx = PosCompat.x(chunk.getPos());
        int cz = PosCompat.z(chunk.getPos());
        BoundingBox column = new BoundingBox(cx << 4, Integer.MIN_VALUE / 2, cz << 4, (cx << 4) + 15,
                Integer.MAX_VALUE / 2, (cz << 4) + 15);
        for (Map.Entry<Structure, LongSet> entry : chunk.getAllReferences().entrySet()) {
            for (long packed : entry.getValue()) {
                int sx = net.minecraft.world.level.ChunkPos.getX(packed);
                int sz = net.minecraft.world.level.ChunkPos.getZ(packed);
                ChunkAccess source = sx == cx && sz == cz ? chunk : starts.get(sx, sz);
                if (source == null) {
                    continue;
                }
                StructureStart start = source.getStartForStructure(entry.getKey());
                if (start == null || !start.isValid()) {
                    continue;
                }
                String id = idOf(level, entry.getKey());
                Plan plan = plan(id, start, field);
                for (StructurePiece piece : start.getPieces()) {
                    BoundingBox box = piece.getBoundingBox();
                    if (box.intersects(column)) {
                        boolean forced = plan.wholeKept() || Protection.isCritical(piece);
                        out.add(new Moved(box, plan.lift(), forced && !plan.drop(), plan.drop()));
                    }
                }
            }
        }
        return out;
    }
}
