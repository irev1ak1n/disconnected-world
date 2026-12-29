package dev.disconnected.core;

import java.util.ArrayList;
import java.util.List;

/** The five island types with their settings, plus how often clusters are picked. */
public record Mix(List<TypeSettings> types, double clusterFrequency, int version) {

    /** Version 1 islands are plain slices of terrain; version 2 follows the real surface. Old worlds keep 1. */
    public static final int CURRENT = 2;

    public Mix(List<TypeSettings> types, double clusterFrequency) {
        this(types, clusterFrequency, CURRENT);
    }


    public static Mix defaults() {
        List<TypeSettings> t = new ArrayList<>();
        t.add(new TypeSettings(true, 35, 48, 112, 48, 112, 14, 34));
        t.add(new TypeSettings(true, 20, 120, 256, 120, 256, 36, 64));
        t.add(new TypeSettings(true, 10, 24, 64, 24, 64, 10, 22));
        t.add(new TypeSettings(true, 20, 64, 144, 64, 144, 30, 56));
        t.add(new TypeSettings(true, 15, 110, 200, 110, 200, 14, 30));
        return new Mix(List.copyOf(t), 1.0);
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
        return w;
    }

    public String encode() {
        StringBuilder sb = new StringBuilder();
        for (TypeSettings t : types) {
            sb.append(t.encode()).append('/');
        }
        sb.append(clusterFrequency);
        return version >= 2 ? sb.append("/v").append(version).toString() : sb.toString();
    }

    public static Mix decode(String text) {
        String[] p = text.split("/");
        List<TypeSettings> t = new ArrayList<>();
        for (int i = 0; i < IslandType.COUNT; i++) {
            t.add(TypeSettings.decode(p[i]));
        }
        int version = p.length > IslandType.COUNT + 1 ? Integer.parseInt(p[IslandType.COUNT + 1].substring(1)) : 1;
        return new Mix(List.copyOf(t), Double.parseDouble(p[IslandType.COUNT]), version);
    }
}
