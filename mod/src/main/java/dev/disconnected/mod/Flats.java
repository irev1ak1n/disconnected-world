package dev.disconnected.mod;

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
 * Surface structures near a chunk. Sculpted relief fades out around them, so a village or temple keeps the
 * flat ground it was generated on and still lines up with its island's lift.
 */
final class Flats {
    private static final Set<String> SURFACE = Set.of("minecraft:village_plains", "minecraft:village_desert",
            "minecraft:village_savanna", "minecraft:village_snowy", "minecraft:village_taiga",
            "minecraft:pillager_outpost", "minecraft:desert_pyramid", "minecraft:jungle_pyramid",
            "minecraft:igloo", "minecraft:swamp_hut", "minecraft:mansion", "minecraft:ruined_portal",
            "minecraft:ruined_portal_desert", "minecraft:ruined_portal_jungle", "minecraft:ruined_portal_swamp",
            "minecraft:ruined_portal_mountain", "minecraft:trail_ruins", "minecraft:shipwreck_beached");

    /** Fade distance in blocks. */
    static final int FADE = 18;

    private Flats() {
    }

    static List<BoundingBox> collect(net.minecraft.server.level.ServerLevel level, ChunkAccess chunk,
                                     Protection.StartChunks starts) {
        List<BoundingBox> out = new ArrayList<>();
        int cx = PosCompat.x(chunk.getPos());
        int cz = PosCompat.z(chunk.getPos());
        int x0 = (cx << 4) - FADE;
        int x1 = (cx << 4) + 15 + FADE;
        int z0 = (cz << 4) - FADE;
        int z1 = (cz << 4) + 15 + FADE;
        for (int dz = -8; dz <= 8; dz++) {
            for (int dx = -8; dx <= 8; dx++) {
                ChunkAccess other = dx == 0 && dz == 0 ? chunk : starts.get(cx + dx, cz + dz);
                if (other == null) {
                    continue;
                }
                for (Map.Entry<Structure, StructureStart> entry : other.getAllStarts().entrySet()) {
                    if (!entry.getValue().isValid() || !SURFACE.contains(StructureMoves.idOf(level, entry.getKey()))) {
                        continue;
                    }
                    for (StructurePiece piece : entry.getValue().getPieces()) {
                        BoundingBox box = piece.getBoundingBox();
                        if (box.maxX() >= x0 && box.minX() <= x1 && box.maxZ() >= z0 && box.minZ() <= z1) {
                            out.add(box);
                        }
                    }
                }
            }
        }
        return out;
    }
}
