package dev.disconnected.core;

import java.util.ArrayList;
import java.util.List;

/** The five island types with their settings, plus how often clusters are picked. */
public record Mix(List<TypeSettings> types, double clusterFrequency, int version) {

    /** Version 1 islands are plain slices; 2 follows the real surface; 3 adds ten families, synthetic relief and caves. */
    public static final int CURRENT = 3;

    public Mix(List<TypeSettings> types, double clusterFrequency) {
        this(types, clusterFrequency, CURRENT);
    }


    private static TypeSettings[] fresh() {
        return new TypeSettings[]{
                new TypeSettings(true, 20, 48, 128, 48, 128, 18, 38),
                new TypeSettings(true, 15, 128, 320, 128, 320, 40, 72),
                new TypeSettings(true, 3, 24, 64, 24, 64, 12, 24),
                new TypeSettings(true, 12, 80, 180, 80, 180, 34, 64),
                new TypeSettings(true, 7, 140, 260, 140, 260, 16, 34),
                new TypeSettings(true, 15, 160, 400, 160, 400, 30, 56),
                new TypeSettings(true, 9, 80, 200, 80, 200, 40, 70),
                new TypeSettings(true, 7, 80, 180, 80, 180, 28, 48),
                new TypeSettings(true, 5, 100, 220, 100, 220, 22, 40),
                new TypeSettings(true, 7, 100, 240, 100, 240, 16, 30)};
    }

    public static Mix defaults() {
        return new Mix(List.of(fresh()), 1.0, CURRENT);
    }

    public TypeSettings of(IslandType type) {
        return types.get(type.ordinal());
    }

    public Mix with(IslandType type, TypeSettings settings) {
        List<TypeSettings> t = new ArrayList<>(types);
        t.set(type.ordinal(), settings);
        return new Mix(List.copyOf(t), clusterFrequency, version);
    }

    public Mix withClusterFrequency(double value) {
        return new Mix(types, value, version);
    }

    /** Weight used when picking, after the enable switch, cluster frequency and the dimension adjustment. */
    public double effectiveWeight(IslandType type, String dimension) {
        TypeSettings s = of(type);
        if (!s.enabled() || s.weight() <= 0) {
            return 0;
        }
        double w = s.weight();
        if (type == IslandType.CLUSTER) {
            w *= clusterFrequency;
        }
        switch (dimension) {
            case "minecraft:the_nether" -> {
                if (type == IslandType.RUGGED) {
                    w *= version >= 2 ? 1.3 : 1.5;
                } else if (type == IslandType.MASSIVE && version >= 2) {
                    w *= 1.4;
                }
            }
            case "minecraft:the_end" -> {
                if (version >= 2) {
                    if (type == IslandType.MASSIVE) {
                        w *= 1.3;
                    } else if (type == IslandType.CLUSTER) {
                        w *= 1.2;
                    } else if (type == IslandType.FRAGMENT) {
                        w *= 0.6;
                    }
                } else if (type == IslandType.MASSIVE) {
                    w *= 0.5;
                } else if (type == IslandType.CLUSTER) {
                    w *= 1.5;
                }
            }
            default -> {
            }
        }
        if (version >= 3) {
            switch (dimension) {
                case "minecraft:the_nether" -> {
                    if (type == IslandType.CAVERN) {
                        w *= 1.3;
                    } else if (type == IslandType.ARCH) {
                        w *= 1.2;
                    }
                }
                case "minecraft:the_end" -> {
                    if (type == IslandType.ARCH || type == IslandType.CRESCENT) {
                        w *= 1.3;
                    } else if (type == IslandType.PLATEAU) {
                        w *= 0.6;
                    }
                }
                default -> {
                }
            }
        }
        return w;
    }

    public String encode() {
        StringBuilder sb = new StringBuilder();
        int count = version >= 3 ? IslandType.COUNT : 5;
        for (int i = 0; i < count; i++) {
            sb.append(types.get(i).encode()).append('/');
        }
        sb.append(clusterFrequency);
        return version >= 2 ? sb.append("/v").append(version).toString() : sb.toString();
    }

    public static Mix decode(String text) {
        String[] p = text.split("/");
        boolean versioned = p[p.length - 1].startsWith("v");
        int count = p.length - (versioned ? 2 : 1);
        List<TypeSettings> t = new ArrayList<>();
        for (int i = 0; i < IslandType.COUNT; i++) {
            if (i < count) {
                t.add(TypeSettings.decode(p[i]));
            } else {
                // Families added in version 3 are off in stored older layouts.
                t.add(fresh()[i].withEnabled(false));
            }
        }
        int version = versioned ? Integer.parseInt(p[p.length - 1].substring(1)) : 1;
        return new Mix(List.copyOf(t), Double.parseDouble(p[count]), version);
    }
}
