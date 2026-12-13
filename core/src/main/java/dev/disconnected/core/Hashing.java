package dev.disconnected.core;

/** Stateless hashing so every decision depends only on its inputs, never on generation order. */
public final class Hashing {
    private static final long GOLDEN = 0x9E3779B97F4A7C15L;

    private Hashing() {
    }

    public static long mix(long z) {
        z = (z ^ (z >>> 30)) * 0xBF58476D1CE4E5B9L;
        z = (z ^ (z >>> 27)) * 0x94D049BB133111EBL;
        return z ^ (z >>> 31);
    }

    public static long combine(long state, long value) {
        return mix(state + GOLDEN + mix(value + GOLDEN));
    }

    public static long of(long seed, long a, long b, long c, long d) {
        return combine(combine(combine(combine(seed, a), b), c), d);
    }

    /** Uniform in [lo, hi] inclusive; lo == hi gives a fixed value. */
    public static int range(long hash, int lo, int hi) {
        if (hi <= lo) {
            return lo;
        }
        long span = (long) hi - lo + 1;
        return lo + (int) Math.floorMod(hash, span);
    }

    public static double unit(long hash) {
        return (hash >>> 11) * 0x1.0p-53;
    }
}
