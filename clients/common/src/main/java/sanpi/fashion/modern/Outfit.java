package sanpi.fashion.modern;

import sanpi.fashion.model.ArmourModel;
import java.awt.image.BufferedImage;
import java.io.*;
import java.util.*;
import javax.imageio.ImageIO;
import org.joml.Matrix4f;

/** Game-independent mesh. One packed array per part and texture, no per-vertex objects in a frame. */
public final class Outfit {
    public enum Bone { HEAD, BODY, LEFT_ARM, RIGHT_ARM, LEFT_LEG, RIGHT_LEG, HAND, ROOT }
    public record Texture(byte[] png, int width, int height) {}
    public record Batch(Bone bone, int texture, int bowFrame, float[] vertices, Transform transform) {}
    public interface Transform {
        Matrix4f pose(float seconds, String motion, NpcPerformance.Frame overlay);
        default Matrix4f pose(float seconds, boolean moving) {
            return pose(seconds, moving ? "walk" : "idle", null);
        }
    }
    final Map<String,Float> durations = new HashMap<>();
    public final List<Texture> textures = new ArrayList<>();
    public final List<Batch> batches = new ArrayList<>();
    public final EnumSet<Bone> hide = EnumSet.noneOf(Bone.class);
    public final EnumSet<Bone> hideOverlay = EnumSet.noneOf(Bone.class);
    // First six bits are base body parts, next six are the matching outer layers.
    public static final int HIDE_LEFT = 1<<12, HIDE_RIGHT = 1<<13, HIDE_CAPE = 1<<14, HIDE_ELYTRA = 1<<15;
    public static final int HIDE_HEAD_ARMOR = 1<<16, HIDE_CHEST_ARMOR = 1<<17, HIDE_LEGS_ARMOR = 1<<18, HIDE_FEET_ARMOR = 1<<19;
    int mask;
    HandPose grip;
    public static final int STRIDE = 10;
    byte[] icon;
    byte[] image(int index) { return index<0 ? icon : textures.get(index).png(); }
    int bytes;
    private int points;
    static final int[][][] FACE = {{{0,0,1},{0,0,0},{1,0,0},{1,0,1}},{{0,1,0},{0,1,1},{1,1,1},{1,1,0}},{{1,0,0},{0,0,0},{0,1,0},{1,1,0}},{{0,0,1},{1,0,1},{1,1,1},{0,1,1}},{{0,0,0},{0,0,1},{0,1,1},{0,1,0}},{{1,0,1},{1,0,0},{1,1,0},{1,1,1}}};
    private static final int[][] DIR = {{0,-1,0},{0,1,0},{0,0,-1},{0,0,1},{-1,0,0},{1,0,0}};
    private static final Texture WHITE = white();

    private static Texture white() {
        BufferedImage pixel = new BufferedImage(1,1,BufferedImage.TYPE_INT_ARGB);
        pixel.setRGB(0,0,0xffffffff);
        ByteArrayOutputStream buffer = new ByteArrayOutputStream();
        try { ImageIO.write(pixel, "png", buffer); }
        catch (IOException impossible) { throw new IllegalStateException(impossible); }
        return new Texture(buffer.toByteArray(), 1, 1);
    }

    public static Outfit decode(String extension, byte[] raw) throws IOException {
        Outfit out = new Outfit();
        if ("bbmodel".equals(extension)) new Blockbench(out, raw);
        else out.voxels(ArmourModel.read(raw));
        if (out.batches.isEmpty()) throw new IOException("No visible faces");
        out.grip = HandPose.measure(out);
        for (Bone part : out.hide) out.mask |= 1<<part.ordinal();
        for (Bone part : out.hideOverlay) out.mask |= 1<<(part.ordinal()+6);
        try {
            out.icon = ModelIcon.make(out);
            if (out.icon != null) out.charge(out.icon.length + ModelIcon.SIZE*ModelIcon.SIZE*4);
        } catch (IOException | RuntimeException ignored) { out.icon = null; }
        return out;
    }

    void charge(int amount) throws IOException {
        if (amount < 0 || amount > (80 << 20) - bytes) throw new IOException("Model exceeds render budget");
        bytes += amount;
    }

    final class Buffer {
        float[] data = new float[320];
        int used;

        void put(float x, float y, float z, float u, float v, float nx, float ny, float nz, int color, boolean glow)
                throws IOException {
            if (++points > 800000) throw new IOException("Too many visible faces");
            if (!Float.isFinite(x+y+z+u+v+nx+ny+nz) || Math.max(Math.abs(x),Math.max(Math.abs(y),Math.abs(z))) > 16384)
                throw new IOException("Invalid model vertex");
            if (used == data.length) data = Arrays.copyOf(data, used * 2);
            data[used++] = x;
            data[used++] = y;
            data[used++] = z;
            data[used++] = u;
            data[used++] = v;
            data[used++] = nx;
            data[used++] = ny;
            data[used++] = nz;
            data[used++] = Float.intBitsToFloat(color);
            data[used++] = glow ? 1 : 0;
        }
        void finish(Bone bone, int texture, int bowFrame, Transform transform) throws IOException {
            if (used == 0) return;
            if (batches.size() >= 8192) throw new IOException("Too many draw groups");
            charge(used * Float.BYTES + 128);
            batches.add(new Batch(bone, texture, bowFrame, Arrays.copyOf(data,used), transform));
        }
    }

    private static Bone part(String name) {
        if (name.contains("head")) return Bone.HEAD;
        if (name.contains("leftArm")) return Bone.LEFT_ARM;
        if (name.contains("rightArm")) return Bone.RIGHT_ARM;
        if (name.contains("leftLeg") || name.contains("leftFoot")) return Bone.LEFT_LEG;
        if (name.contains("rightLeg") || name.contains("rightFoot")) return Bone.RIGHT_LEG;
        if (name.matches(".*(sword|bow|shield|pickaxe|axe|hoe|shovel|item\\.).*")) return Bone.HAND;
        return Bone.BODY;
    }
    private static int key(int x, int y, int z) { return (x+256)<<20 | (y+256)<<10 | z+256; }

    private void voxels(ArmourModel model) throws IOException {
        textures.add(WHITE);
        if (Boolean.TRUE.equals(model.properties.get("hideLeftItem"))) mask |= HIDE_LEFT;
        if (Boolean.TRUE.equals(model.properties.get("hideRightItem"))) mask |= HIDE_RIGHT;
        String[] names = {"Head","Chest","ArmLeft","ArmRight","LegLeft","LegRight"};
        for (int i=0; i<names.length; ++i) {
            if (Boolean.TRUE.equals(model.properties.get("overrideModel"+names[i]))) hide.add(Bone.values()[i]);
            if (Boolean.TRUE.equals(model.properties.get("hideOverlay"+names[i]))) hideOverlay.add(Bone.values()[i]);
        }
        for (ArmourModel.Part part : model.parts) {
            Bone bone = part(part.name);
            int frame = part.name.contains("bow.frame") ? (part.name.endsWith("3") ? 3 : part.name.endsWith("2") ? 2 : 1) : 0;
            float offset = part.name.contains("legs.skirt") ? 12 : bone == Bone.HAND ? 10 : 0;
            Buffer buffer = new Buffer();
            Set<Integer> occupied = new HashSet<>();
            for (ArmourModel.Cube c : part.cubes) if (c.kind < 2) occupied.add(key(c.x,c.y,c.z));
            for (ArmourModel.Cube c : part.cubes) {
                for (int f=0; f<6; f++) {
                    int[] n = DIR[f];
                    if (occupied.contains(key(c.x+n[0],c.y+n[1],c.z+n[2]))) continue;
                    int color = (c.kind >= 2 ? 0x8c000000 : 0xff000000) | c.colors[f] & 0xffffff;
                    for (int[] p : FACE[f]) buffer.put(c.x+p[0],c.y+p[1]+offset,c.z+p[2],.5F,.5F,
                            n[0],n[1],n[2],color,(c.kind&1)!=0);
                }
            }
            buffer.finish(bone, 0, frame, null);
        }
    }
}
