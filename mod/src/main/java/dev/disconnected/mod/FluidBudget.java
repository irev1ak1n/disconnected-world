package dev.disconnected.mod;

import java.util.concurrent.atomic.AtomicLong;

/** Per-tick fluid update budget used by the controlled fluid mode. */
public final class FluidBudget {
    private static final AtomicLong DEFERRED = new AtomicLong();

    private FluidBudget() {
    }

    /** Fluid ticks allowed per level and game tick, or 0 when the mode is not controlled. */
    public static int perTick() {
        DisconnectedWorld.Settings s = DisconnectedWorld.settings();
        return s.fluidMode().equals("controlled") ? s.fluidBudget() : 0;
    }

    public static void deferred() {
        DEFERRED.incrementAndGet();
    }

    public static long deferredCount() {
        return DEFERRED.get();
    }
}
