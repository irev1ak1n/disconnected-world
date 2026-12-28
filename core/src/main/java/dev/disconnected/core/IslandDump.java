package dev.disconnected.core;

/** Prints the islands of an area, one per line, for external verification of generated worlds. */
public final class IslandDump {
    private IslandDump() {
    }

    public static void main(String[] args) {
        long seed = Long.parseLong(args[0]);
        String dim = args[1];
        int minY = Integer.parseInt(args[2]);
        int maxY = Integer.parseInt(args[3]);
        int x0 = Integer.parseInt(args[4]);
        int z0 = Integer.parseInt(args[5]);
        int x1 = Integer.parseInt(args[6]);
        int z1 = Integer.parseInt(args[7]);
        IslandConfig config = args.length > 8 ? Presets.get(args[8]) : IslandConfig.varied();
        IslandField field = new IslandField(config, seed, dim, minY, maxY);
        for (Island i : field.inArea(x0, z0, x1, z1)) {
            System.out.println(i.id() + " " + i.minX() + " " + i.minY() + " " + i.minZ() + " " + i.maxX() + " "
                    + i.maxY() + " " + i.maxZ() + " " + i.lift() + " " + i.type().key());
        }
    }
}
