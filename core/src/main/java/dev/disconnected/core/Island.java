package dev.disconnected.core;

/** Axis-aligned bounding box plus identity; max values are exclusive. Cluster members share a group id. */
public record Island(long id, int cellX, int cellZ, int region, int index,
                     int minX, int minY, int minZ, int maxX, int maxY, int maxZ,
                     int lift, IslandType type, long group) {
    /** Terrain at (x, y, z) is copied from (x, y - lift, z) of the original world. */


    public int width() {
        return maxX - minX;
    }

    public int length() {
        return maxZ - minZ;
    }

    public int thickness() {
        return maxY - minY;
    }

    public boolean intersectsColumns(int x0, int z0, int x1, int z1) {
        return minX <= x1 && maxX > x0 && minZ <= z1 && maxZ > z0;
    }
}
