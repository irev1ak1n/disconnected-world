package dev.disconnected.mod;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;

final class NbtCompat {
    private NbtCompat() {
    }

    static ListTag list(CompoundTag tag, String key) {
        return tag.getListOrEmpty(key);
    }

    static double number(ListTag list, int index) {
        return list.getDoubleOr(index, 0);
    }

    static int[] ints(CompoundTag tag, String key) {
        return tag.getIntArray(key).orElse(null);
    }

    static Integer intOrNull(CompoundTag tag, String key) {
        return tag.getInt(key).orElse(null);
    }
}
