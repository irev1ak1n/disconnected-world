package dev.disconnected.mod;

import net.minecraft.commands.CommandSourceStack;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.resources.ResourceKey;
import java.util.function.IntSupplier;
import java.util.function.Predicate;

final class Compat {
    private Compat() {
    }

    static ResourceLocation id(String path) {
        return ResourceLocation.fromNamespaceAndPath(DisconnectedWorld.MOD_ID, path);
    }

    static String dimensionId(ServerLevel level) {
        return level.dimension().location().toString();
    }

    static String keyId(ResourceKey<?> key) {
        return key.location().toString();
    }

    static Predicate<CommandSourceStack> requires(IntSupplier level) {
        return source -> source.hasPermission(level.getAsInt());
    }
}
