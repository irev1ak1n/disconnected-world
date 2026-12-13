package dev.disconnected.mod;

import it.unimi.dsi.fastutil.longs.LongSet;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.StructurePiece;
import net.minecraft.world.level.levelgen.structure.StructureStart;
import net.minecraft.world.level.levelgen.structure.pieces.StructurePieceType;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/** Volumes that keep their original blocks in place so the game stays completable. */
public final class Protection {

    /** Looks up a chunk that has at least reached structure starts, or null when it is not available. */
    public interface StartChunks {
        ChunkAccess get(int x, int z);
    }

    private Protection() {
    }

    static boolean enabled() {
        return DisconnectedWorld.settings().protection();
    }

    static boolean isCritical(StructurePiece piece) {
        StructurePieceType type = piece.getType();
        return type == StructurePieceType.STRONGHOLD_PORTAL_ROOM
                || type == StructurePieceType.NETHER_FORTRESS_MONSTER_THRONE;
    }

    static boolean insideEndArena(ServerLevel level, int x, int z) {
        return level.dimension().identifier().toString().equals("minecraft:the_end")
                && (long) x * x + (long) z * z <= (long) DisconnectedWorld.settings().endRadius() * DisconnectedWorld.settings().endRadius();
    }

    /** Bounding boxes of critical pieces from every structure that reaches this chunk. */
    static List<BoundingBox> volumes(ChunkAccess chunk, StartChunks starts) {
        List<BoundingBox> out = new ArrayList<>();
        if (!enabled()) {
            return out;
        }
        for (Map.Entry<Structure, LongSet> entry : chunk.getAllReferences().entrySet()) {
            for (long packed : entry.getValue()) {
                int sx = ChunkPos.getX(packed);
                int sz = ChunkPos.getZ(packed);
                ChunkAccess source = sx == PosCompat.x(chunk.getPos()) && sz == PosCompat.z(chunk.getPos())
                        ? chunk : starts.get(sx, sz);
                if (source == null) {
                    continue;
                }
                StructureStart start = source.getStartForStructure(entry.getKey());
                if (start == null) {
                    continue;
                }
                for (StructurePiece piece : start.getPieces()) {
                    if (isCritical(piece)) {
                        out.add(piece.getBoundingBox());
                    }
                }
            }
        }
        return out;
    }
}
