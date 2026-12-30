package dev.disconnected.core;

import java.util.ArrayList;
import java.util.List;

/** The five island types with their settings, plus how often clusters are picked. */
public record Mix(List<TypeSettings> types, double clusterFrequency, int version, double microFrequency,
                  double traversalSpacing, double regionalClustering) {

    /**
     * Version 1 islands are plain slices; 2 follows the real surface; 3 adds ten families, synthetic relief and
     * caves; 4 adds eighteen dimension-specific families, size classes and regional density; 5 adds micro islands,
     * stepping-stone chains between neighbours and regional archipelago patterns.
     */
    public static final int CURRENT = 5;

    public Mix(List<TypeSettings> types, double clusterFrequency) {
        this(types, clusterFrequency, CURRENT);
    }

    public Mix(List<TypeSettings> types, double clusterFrequency, int version) {
        this(types, clusterFrequency, version, 1.0, 1.0, 1.0);
    }


    private static TypeSettings[] fresh() {
        return new TypeSettings[]{
                new TypeSettings(true, 20, 32, 140, 32, 140, 18, 38),
                new TypeSettings(true, 15, 128, 420, 128, 420, 40, 72),
                new TypeSettings(true, 3, 20, 64, 20, 64, 12, 24),
                new TypeSettings(true, 12, 80, 220, 80, 220, 34, 64),
                new TypeSettings(true, 7, 140, 300, 140, 300, 16, 34),
                new TypeSettings(true, 15, 160, 520, 160, 520, 30, 56),
                new TypeSettings(true, 9, 80, 220, 80, 220, 40, 70),
                new TypeSettings(true, 7, 80, 200, 80, 200, 28, 48),
                new TypeSettings(true, 5, 100, 240, 100, 240, 22, 40),
                new TypeSettings(true, 7, 100, 260, 100, 260, 16, 30),
                // Overworld
                new TypeSettings(true, 14, 160, 560, 160, 560, 40, 70),
                new TypeSettings(true, 14, 200, 560, 160, 420, 30, 60),
                new TypeSettings(true, 14, 120, 320, 90, 240, 44, 72),
                new TypeSettings(true, 16, 120, 380, 120, 380, 36, 64),
                new TypeSettings(true, 16, 90, 300, 90, 300, 36, 70),
                new TypeSettings(true, 10, 300, 740, 300, 740, 44, 72),
                // Nether
                new TypeSettings(true, 16, 100, 300, 100, 300, 40, 70),
                new TypeSettings(true, 12, 110, 320, 110, 320, 40, 66),
                new TypeSettings(true, 16, 140, 360, 140, 360, 34, 60),
                new TypeSettings(true, 14, 100, 300, 100, 300, 50, 80),
                new TypeSettings(true, 12, 110, 300, 110, 300, 50, 80),
                new TypeSettings(true, 14, 120, 340, 120, 340, 30, 56),
                // End
                new TypeSettings(true, 12, 160, 520, 160, 520, 26, 50),
                new TypeSettings(true, 12, 100, 300, 100, 300, 50, 80),
                new TypeSettings(true, 12, 100, 280, 100, 280, 56, 84),
                new TypeSettings(true, 18, 120, 360, 120, 360, 56, 90),
                new TypeSettings(true, 14, 140, 380, 140, 380, 36, 64),
                new TypeSettings(true, 14, 260, 700, 120, 320, 24, 46),
                // Micro islands and small stepping stones; the weight is not used, see microFrequency.
                new TypeSettings(true, 10, 6, 40, 6, 40, 6, 20)};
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
        return new Mix(List.copyOf(t), clusterFrequency, version, microFrequency, traversalSpacing, regionalClustering);
    }

    public Mix withClusterFrequency(double value) {
        return new Mix(types, value, version, microFrequency, traversalSpacing, regionalClustering);
    }

    public Mix withMicroFrequency(double value) {
        return new Mix(types, clusterFrequency, version, value, traversalSpacing, regionalClustering);
    }

    public Mix withTraversalSpacing(double value) {
        return new Mix(types, clusterFrequency, version, microFrequency, value, regionalClustering);
    }

    public Mix withRegionalClustering(double value) {
        return new Mix(types, clusterFrequency, version, microFrequency, traversalSpacing, value);
    }

    /** Weight used when picking, after the enable switch, cluster frequency and the dimension adjustment. */
    public double effectiveWeight(IslandType type, String dimension) {
        TypeSettings s = of(type);
        if (!s.enabled() || s.weight() <= 0) {
            return 0;
        }
        if (type == IslandType.MICRO) {
            // Micro islands are placed around other islands, never picked from the weighted list.
            return 0;
        }
        if (type.added()) {
            // The eighteen added families only appear in their own dimension.
            if (version < 4 || !dimension.equals(type.home())) {
                return 0;
            }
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
        int count = version >= 5 ? IslandType.COUNT : version >= 4 ? IslandType.COUNT_V4 : version >= 3 ? IslandType.COUNT_V3 : 5;
        for (int i = 0; i < count; i++) {
            sb.append(types.get(i).encode()).append('/');
        }
        sb.append(clusterFrequency);
        if (version >= 5) {
            sb.append("/a").append(microFrequency).append(':').append(traversalSpacing).append(':')
                    .append(regionalClustering);
        }
        return version >= 2 ? sb.append("/v").append(version).toString() : sb.toString();
    }

    public static Mix decode(String text) {
        String[] p = text.split("/");
        boolean versioned = p[p.length - 1].startsWith("v");
        int tail = p.length - (versioned ? 2 : 1);
        double[] tuning = {1.0, 1.0, 1.0};
        if (tail >= 1 && p[tail].startsWith("a")) {
            String[] q = p[tail].substring(1).split(":");
            for (int i = 0; i < 3 && i < q.length; i++) {
                tuning[i] = Double.parseDouble(q[i]);
            }
            tail--;
        }
        int count = tail;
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
        return new Mix(List.copyOf(t), Double.parseDouble(p[count]), version, tuning[0], tuning[1], tuning[2]);
    }
}
