package sanpi.fashion.modern;

import org.joml.Matrix4f;
import org.joml.Vector3f;
import static sanpi.fashion.modern.Outfit.*;

/** Model-space grip shared by both modern clients. No camera, item, or player state is modified. */
public final class HandPose {
    private final float x, y, z, span, diagonal;

    private HandPose(Vector3f lo, Vector3f hi, float span) {
        x = (lo.x + hi.x) * .5F;
        y = (lo.y + hi.y) * .5F;
        z = (lo.z + hi.z) * .5F;
        this.span = span;
        this.diagonal = lo.distance(hi);
    }

    @FunctionalInterface interface SleeveRenderer {
        boolean draw(Outfit model, String hash, Batch batch, Matrix4f local);
    }

    /** Called at vanilla's arm pivot, including the two-handed map pose. */
    static boolean sleeve(FashionSession session, java.util.UUID owner, boolean left, boolean slim, float time,
                          SleeveRenderer renderer) {
        Bone arm = left ? Bone.LEFT_ARM : Bone.RIGHT_ARM;
        boolean replace = false;
        for (var worn : session.worn(owner)) {
            Outfit model = session.get(worn.skin());
            if (model==null || session.weapon(worn)) continue;
            boolean drew = false;
            for (Batch b : model.batches) {
                if (b.bone()!=arm) continue;
                var m = new Matrix4f().translate(left ? 5/16F : -5/16F, (slim ? 2.5F : 2F)/16F, 0)
                        .rotateZ(left ? -.1F : .1F).scale(1/16F);
                if (b.transform()!=null) m.mul(b.transform().pose(time,false));
                if (valid(m)) drew |= renderer.draw(model,worn.skin().hash(),b,m);
            }
            if (drew && model.hide.contains(arm)) replace = true;
        }
        return replace;
    }

    static Matrix4f assembled(Batch b, float time) {
        Matrix4f m = new Matrix4f();
        switch (b.bone()) {
            case LEFT_ARM -> m.translate(5,2,0);
            case RIGHT_ARM, HAND -> m.translate(-5,2,0);
            case LEFT_LEG -> m.translate(1.9F,12,0);
            case RIGHT_LEG -> m.translate(-1.9F,12,0);
            default -> {}
        }
        if (b.transform()!=null) m.mul(b.transform().pose(time,false));
        return m;
    }

    /** Exactly once per decode, including all bow stages so drawing the string cannot resize the bow. */
    static HandPose measure(Outfit model) {
        Vector3f lo = new Vector3f(Float.POSITIVE_INFINITY);
        Vector3f hi = new Vector3f(Float.NEGATIVE_INFINITY);
        Vector3f tmp = new Vector3f();
        for (Batch b : model.batches) {
            Matrix4f m = assembled(b,0);
            if (!valid(m)) m = assembled(b,.25F);
            if (!valid(m)) continue;
            float[] a = b.vertices();
            for (int i=0; i<a.length; i+=STRIDE) {
                m.transformPosition(a[i],a[i+1],a[i+2],tmp);
                lo.min(tmp);
                hi.max(tmp);
            }
        }
        float span = Math.max(hi.x-lo.x, Math.max(hi.y-lo.y,hi.z-lo.z));
        return !Float.isFinite(span) || span<1e-4F ? null : new HandPose(lo,hi,span);
    }

    static boolean valid(Matrix4f m) {
        return m.isFinite() && Math.abs(m.determinant())>1e-12F;
    }

    static int bowFrame(int useTicks) { return useTicks>=14 ? 3 : useTicks>=8 ? 2 : 1; }
    static String motion(boolean sneaking, boolean sprinting, boolean moving) {
        return sneaking ? "sneak" : moving ? (sprinting ? "run" : "walk") : "idle";
    }
    private static float unit(float value) {
        return Float.isFinite(value) ? Math.max(0F,Math.min(1F,value)) : 0;
    }

    /** Camera space, -Z forward. Swing rotates around the lower third of the item. */
    Matrix4f first(boolean left, float swing, float equip, int useTicks, boolean block) {
        float side = left ? -1F : 1F;
        float phase = (float)Math.sqrt(unit(swing));
        float arc = (float)Math.sin(Math.PI*phase);
        float lift = (float)Math.sin(2*Math.PI*phase);
        float draw = unit(useTicks / 20F);
        float guard = block ? 1F : 0F;
        // A diagonal blade can span all three axes. Fit its entire sweep without clipping the hilt.
        float scale = Math.min(.63F/span, .76F/diagonal);
        return new Matrix4f()
                .translate(side*(.445F-.19F*arc-.12F*draw-.15F*guard),
                        -.225F-.60F*unit(equip)+.07F*lift+.065F*draw+.105F*guard,
                        -.76F-.115F*arc-.105F*draw)
                .translate(0,-.18F,0)
                .rotateZ(side*(.41F+.54F*arc-.3F*draw+.52F*guard))
                .rotateX(.47F-.82F*arc-.34F*draw-.28F*guard)
                .translate(0,.18F,0)
                .rotateY(side*(.63F-.22F*draw-.25F*guard))
                .scale(-side*scale,-scale,scale)
                .translate(-x,-y,-z);
    }

    /** BBModel weapons are often authored around a root instead of a humanoid arm. */
    Matrix4f onArm(boolean left) {
        float scale = 19F/span;
        return new Matrix4f().translate(left ? 1 : -1,9,-6)
                .rotateX(1.10F).scale(left ? -scale : scale,scale,scale)
                .translate(-x,-y,-z);
    }
}
