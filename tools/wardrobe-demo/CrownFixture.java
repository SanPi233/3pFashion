import java.io.*;
import java.nio.file.*;
import java.util.*;

/** Original AW v12 pixel crown for a self-contained wardrobe trial. Java 8, no dependencies. */
public final class CrownFixture {
    private static final int EDGE = 0xA25422, GOLD = 0xF5B93B, LIT = 0xFFE991,
            TEAL = 0x0D898F, GEM = 0x43F1EE;
    private static final Map<Integer, Integer> blocks = new LinkedHashMap<>();

    private static void cube(int x, int y, int z, int rgb) {
        blocks.put((x & 255) << 16 | (y & 255) << 8 | (z & 255), rgb);
    }
    public static void main(String[] args) throws IOException {
        if (args.length != 1) throw new IllegalArgumentException("Provide an output directory");
        Path dir = Files.createDirectories(Paths.get(args[0]));
        blocks.clear();
        for (int i = -5; i <= 4; i++) {
            boolean corner = i == -5 || i == 4;
            boolean center = i == -1 || i == 0;
            for (int side : new int[]{-5, 4}) {
                for (int y = -8; y <= -7; y++) {
                    int color = y == -7 ? EDGE : (corner ? LIT : GOLD);
                    cube(i, y, side, color);
                    cube(side, y, i, color);
                }
                if (corner || center) {
                    cube(i, -9, side, GOLD);
                    cube(side, -9, i, GOLD);
                    cube(i, -10, side, LIT);
                    cube(side, -10, i, LIT);
                }
                if (i == -2 || i == 1 || i == -4 || i == 3) {
                    cube(i, -9, side, GOLD);
                    cube(side, -9, i, GOLD);
                }
            }
        }
        for (int side : new int[]{-6, 5}) {
            for (int dx = -1; dx <= 0; dx++) {
                cube(dx, -8, side, TEAL);
                cube(dx, -9, side, GEM);
                cube(dx, -10, side, TEAL);
                cube(dx, -11, side > 0 ? 4 : -5, LIT);
            }
        }
        Path path = dir.resolve("AuroraCrown.armour");
        try (DataOutputStream out = new DataOutputStream(Files.newOutputStream(path))) {
            out.writeInt(12);
            out.writeInt(0);
            out.writeUTF("armourers:head");
            out.writeBoolean(false);
            out.writeByte(1);
            out.writeUTF("armourers:head.base");
            out.writeInt(blocks.size());
            for (Map.Entry<Integer,Integer> entry : blocks.entrySet()) {
                int pos = entry.getKey(), color = entry.getValue();
                out.writeByte(0);
                out.writeByte(pos >> 16);
                out.writeByte(pos >> 8);
                out.writeByte(pos);
                for (int face = 0; face < 6; face++) {
                    out.writeByte(color >> 16);
                    out.writeByte(color >> 8);
                    out.writeByte(color);
                    out.writeByte(0);
                }
            }
            out.writeInt(0);
        }
        System.out.println("AuroraCrown " + blocks.size() + " voxels");
    }
}
