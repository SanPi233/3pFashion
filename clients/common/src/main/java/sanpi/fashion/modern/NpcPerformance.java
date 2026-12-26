package sanpi.fashion.modern;

import java.util.Locale;

/** One playback per observed NPC, independent of the shared geometry and all other viewers. */
public final class NpcPerformance {
    private final String hash, clip;
    private final int queued;
    private final boolean face;
    private int started;
    private float length;

    NpcPerformance(String hash, String clip, boolean face, int tick) {
        this.hash = hash;
        this.clip = clip.toLowerCase(Locale.ROOT);
        this.face = face;
        queued = tick;
    }

    String hash() { return hash; }

    // Only the client tick starts the clock. Slow initial downloads never skip the greeting.
    boolean advance(Outfit model, int tick) {
        if (length == 0) {
            if (tick - queued > 200) return false;
            if (model == null) return true;
            length = model.durations.getOrDefault(clip, 0F);
            if (length <= 0) return false;
            started = tick;
        }
        return model != null && tick - started < length * 20F;
    }

    Frame frame(int tick, float partial) {
        if (length == 0 || !Float.isFinite(partial)) return null;
        float time = (tick - started + Math.max(0F, Math.min(1F,partial))) / 20F;
        if (time < 0 || time >= length) return null;
        float edge = Math.min(time, length-time);
        float weight = ease(edge / Math.min(.23F, length*.35F));
        float turn = face ? ease(edge / Math.min(.36F, length*.45F)) : 0;
        return new Frame(hash, clip, time, weight, turn);
    }

    static float wrap(float degrees) {
        degrees %= 360;
        return degrees >= 180 ? degrees - 360 : degrees < -180 ? degrees + 360 : degrees;
    }
    private static float ease(float x) {
        x = Math.min(1,Math.max(0,x));
        return x*x*(3-2*x);
    }

    /** Body yaw, head yaw relative to body, and pitch, all in degrees. */
    public record Aim(float body, float head, float pitch) {}
    public record Frame(String hash, String clip, float time, float weight, float turn) {
        public Frame forSkin(String other) { return hash.equals(other) ? this : null; }

        /** Compute a render-only pose from eye-to-eye deltas. Never rotate an entity on the server. */
        public Aim aim(double dx, double dy, double dz, float body, float head, float pitch) {
            if (turn == 0 || !Double.isFinite(dx+dy+dz) || dx*dx+dz*dz < .001)
                return new Aim(body,head,pitch);
            float delta = wrap((float)Math.toDegrees(Math.atan2(-dx,dz)) - body);
            float neck = Math.max(-12F,Math.min(12F,delta));
            float tilt = Math.max(-6F,Math.min(6F,(float)-Math.toDegrees(Math.atan2(dy,Math.hypot(dx,dz)))));
            return new Aim(body + (delta-neck)*turn, head + wrap(neck-head)*turn, pitch + (tilt-pitch)*turn);
        }
    }
}
