package sanpi.fashion.modern;

import net.minecraft.client.model.geom.ModelPart;

/** Only clear bits this renderer changed. The same model draws many different players. */
public final class BodyMask {
    private BodyMask() {}
    public static int change(int mask, boolean hide, ModelPart... parts) {
        int changed=0;
        for (int i=0; i<parts.length; ++i) {
            if ((mask & (1<<i))!=0 && parts[i].skipDraw!=hide) {
                parts[i].skipDraw=hide;
                changed |= 1<<i;
            }
        }
        return changed;
    }
}
