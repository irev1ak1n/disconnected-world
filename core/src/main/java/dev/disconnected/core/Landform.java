package dev.disconnected.core;

/** What the chunk pass needs to know about one island's surface and caves. */
public interface Landform {
    /** Ground height of column (x, z) relative to the island's reference top. */
    int relief(int x, int z);

    /** True for layout version 3 islands, whose relief replaces the vanilla hills; older layouts keep vanilla ones. */
    boolean sculpts();

    /** True where the relief is too steep for a vanilla tree to stay whole. */
    boolean steep(int x, int z);

    /** True when the island has chambers to carve. */
    boolean carves();

    /** True when block (x, y, z) is carved out of the rock. */
    boolean hollow(int x, int y, int z);

    IslandType kind();

    /** Per-island theme 0..4; in the Nether: wastes, crimson, warped, basalt, soul valley. */
    int flavor();
}
