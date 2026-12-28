package dev.disconnected.core;

import java.awt.image.BufferedImage;
import java.io.File;
import java.io.IOException;
import javax.imageio.ImageIO;

/** Draws a top view and a side view of the layout to PNG files, for checking island shapes without the game. */
public final class IslandPreview {
    private static final int[] COLORS = {0x4caf50, 0xe53935, 0xffb300, 0x8e24aa, 0x1e88e5};

    private IslandPreview() {
    }

    public static void main(String[] args) throws IOException {
        long seed = Long.parseLong(args[0]);
        int cx = Integer.parseInt(args[1]);
        int cz = Integer.parseInt(args[2]);
        int size = Integer.parseInt(args[3]);
        String out = args[4];
        IslandField f = new IslandField(IslandConfig.varied(), seed, "minecraft:overworld", -64, 320);
        int scale = 3;
        BufferedImage top = new BufferedImage(size * scale, size * scale, BufferedImage.TYPE_INT_RGB);
        int[] best = new int[size * size];
        int x0 = cx - size / 2;
        int z0 = cz - size / 2;
        for (Island i : f.inArea(x0, z0, x0 + size, z0 + size)) {
            for (int x = Math.max(x0, i.minX()); x < Math.min(x0 + size, i.maxX()); x++) {
                for (int z = Math.max(z0, i.minZ()); z < Math.min(z0 + size, i.maxZ()); z++) {
                    int bottom = f.columnBottom(i, x, z);
                    if (bottom == IslandField.CUT) {
                        continue;
                    }
                    int idx = (z - z0) * size + (x - x0);
                    if (i.maxY() > (best[idx] >> 8)) {
                        int shade = 90 + Math.min(165, (i.maxY() + 64) * 165 / 400);
                        best[idx] = i.maxY() << 8 | (i.type().ordinal() & 0xff);
                        int c = COLORS[i.type().ordinal() % 5];
                        int rr = (c >> 16 & 255) * shade / 255;
                        int gg = (c >> 8 & 255) * shade / 255;
                        int bb = (c & 255) * shade / 255;
                        for (int dx = 0; dx < scale; dx++) {
                            for (int dz = 0; dz < scale; dz++) {
                                top.setRGB((x - x0) * scale + dx, (z - z0) * scale + dz, rr << 16 | gg << 8 | bb);
                            }
                        }
                    }
                }
            }
        }
        ImageIO.write(top, "png", new File(out + "-top.png"));

        int h = 384;
        BufferedImage side = new BufferedImage(size * scale, h * 2, BufferedImage.TYPE_INT_RGB);
        for (int x = x0; x < x0 + size; x++) {
            for (int y = -64; y < 320; y++) {
                Island i = f.islandAt(x, y, cz);
                if (i == null) {
                    continue;
                }
                int c = COLORS[i.type().ordinal() % 5];
                int py = (h - 1 - (y + 64)) * 2;
                for (int dx = 0; dx < scale; dx++) {
                    for (int dy = 0; dy < 2; dy++) {
                        side.setRGB((x - x0) * scale + dx, py + dy, c);
                    }
                }
            }
        }
        ImageIO.write(side, "png", new File(out + "-side.png"));
    }
}
