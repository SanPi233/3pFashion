package sanpi.fashion.model;

import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;

/** The protocol-3 request originally ended after the version. A missing flag byte means legacy. */
public final class FashionCapabilities {
    private FashionCapabilities() {}
    public static final int PROTOCOL = 3;
    public static final int BB_MESH = 1;
    public static final int NPC_ACTION = 2;
    /** An opt-in result for the exact downloaded bytes. Legacy hello() does not promise this. */
    public static final int DECODE_STATUS = 4;
    public static final int SUPPORTED = BB_MESH | NPC_ACTION;

    public static void hello(DataOutputStream out) throws IOException {
        out.writeByte(0);
        out.writeInt(PROTOCOL);
        out.writeByte(SUPPORTED);
    }

    // Called on a single plugin message backed by a ByteArrayInputStream, after reading the version.
    public static int readFlags(DataInputStream in) throws IOException {
        return in.available() == 0 ? 0 : in.readUnsignedByte() & (SUPPORTED | DECODE_STATUS);
    }
}
