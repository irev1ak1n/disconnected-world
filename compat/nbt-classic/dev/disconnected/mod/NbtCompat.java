package dev.disconnected.mod;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;

final class NbtCompat {
    private NbtCompat() {
    }

    static ListTag list(CompoundTag tag, String key) {
        return tag.getList(key, Tag.TAG_DOUBLE);
    }

    static double number(ListTag list, int index) {
        return list.getDouble(index);
    }

    static int[] ints(CompoundTag tag, String key) {
        return tag.contains(key, Tag.TAG_INT_ARRAY) ? tag.getIntArray(key) : null;
    }

    static Integer intOrNull(CompoundTag tag, String key) {
        return tag.contains(key, Tag.TAG_ANY_NUMERIC) ? tag.getInt(key) : null;
    }
}
