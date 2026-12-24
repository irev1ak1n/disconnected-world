package dev.disconnected.mod;

import net.minecraft.core.Registry;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.level.LevelHeightAccessor;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.levelgen.structure.Structure;

final class ChunkCompat {
    private ChunkCompat() {
    }

    static int minY(LevelHeightAccessor chunk) {
        return chunk.getMinBuildHeight();
    }

    static int minSectionY(ChunkAccess chunk) {
        return chunk.getMinSection();
    }

    static void markUnsaved(ChunkAccess chunk) {
        chunk.setUnsaved(true);
    }

    static Registry<Structure> structures(RegistryAccess access) {
        return access.registryOrThrow(Registries.STRUCTURE);
    }
}
