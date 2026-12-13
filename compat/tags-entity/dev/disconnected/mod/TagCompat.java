package dev.disconnected.mod;

import net.minecraft.server.level.ServerPlayer;

final class TagCompat {
    private TagCompat() {
    }

    static boolean seen(ServerPlayer player) {
        return player.entityTags().contains("dw_seen");
    }
}
