package dev.disconnected.mod;

import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

/** The grass tuft block was called GRASS before Minecraft 1.20.3. */
final class GrassCompat {
    private GrassCompat() {
    }

    static BlockState tuft() {
        return Blocks.SHORT_GRASS.defaultBlockState();
    }
}
