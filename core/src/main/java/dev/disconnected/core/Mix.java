package dev.disconnected.core;

import java.util.ArrayList;
import java.util.List;

/** The five island types with their settings, plus how often clusters are picked. */
public record Mix(List<TypeSettings> types, double clusterFrequency) {

    public static Mix defaults() {
        List<TypeSettings> t = new ArrayList<>();
        t.add(new TypeSettings(true, 35, 14, 40, 14, 40, 12, 36));
        t.add(new TypeSettings(true, 10, 48, 84, 48, 84, 32, 60));
        t.add(new TypeSettings(true, 20, 6, 48, 6, 48, 6, 20));
        t.add(new TypeSettings(true, 20, 22, 52, 22, 52, 26, 50));
        t.add(new TypeSettings(true, 15, 56, 92, 56, 92, 8, 24));
        return new Mix(List.copyOf(t), 1.0);
    }

    public TypeSettings of(IslandType type) {
        return types.get(type.ordinal());
    }

    public Mix with(IslandType type, TypeSettings settings) {
        List<TypeSettings> t = new ArrayList<>(types);
        t.set(type.ordinal(), settings);
        return new Mix(List.copyOf(t), clusterFrequency);
    }

    public Mix withClusterFrequency(double value) {
        return new Mix(types, value);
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
                    w *= 1.5;
                }
            }
            case "minecraft:the_end" -> {
                if (type == IslandType.MASSIVE) {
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
        return sb.append(clusterFrequency).toString();
    }

    public static Mix decode(String text) {
        String[] p = text.split("/");
        List<TypeSettings> t = new ArrayList<>();
        for (int i = 0; i < IslandType.COUNT; i++) {
            t.add(TypeSettings.decode(p[i]));
        }
        return new Mix(List.copyOf(t), Double.parseDouble(p[IslandType.COUNT]));
    }
}
