package dev.disconnected.mod;

import net.minecraft.server.level.ServerPlayer;

final class TagCompat {
    private TagCompat() {
    }

    static boolean seen(ServerPlayer player) {
        return player.getTags().contains("dw_seen");
    }
}
