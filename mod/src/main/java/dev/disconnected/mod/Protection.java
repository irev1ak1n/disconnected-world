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
}
