package dev.disconnected.mod.mixin;

import dev.disconnected.mod.FluidBudget;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.material.Fluid;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Caps how many fluid ticks a level runs per game tick; the rest are pushed to the next tick. */
@Mixin(ServerLevel.class)
public abstract class ServerLevelFluidMixin {
    @Unique
    private long disconnectedworld$stamp = Long.MIN_VALUE;
    @Unique
    private int disconnectedworld$used;

    @Inject(method = "tickFluid", at = @At("HEAD"), cancellable = true)
    private void disconnectedworld$budget(BlockPos pos, Fluid fluid, CallbackInfo info) {
        int budget = FluidBudget.perTick();
        if (budget <= 0) {
            return;
        }
        ServerLevel self = (ServerLevel) (Object) this;
        long now = self.getGameTime();
        if (now != disconnectedworld$stamp) {
            disconnectedworld$stamp = now;
            disconnectedworld$used = 0;
        }
        if (++disconnectedworld$used > budget) {
            FluidBudget.deferred();
            self.scheduleTick(pos, fluid, 1);
            info.cancel();
        }
    }
}
