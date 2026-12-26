package sanpi.fashion.model;

import java.io.*;
import java.util.*;
import java.util.zip.GZIPInputStream;

/** Independent reader for the documented AW cube file structure. No original plugin code. */
public final class ArmourModel {
    public final Map<String,Object> properties = new LinkedHashMap<>();
    public final List<Part> parts = new ArrayList<>();
    public int version;
    public String type;
    public static final class Part {
        public String name;
        public final List<Cube> cubes = new ArrayList<>();
    }
    public static final class Cube {
        public int kind, x, y, z;
        // six faces in MC EnumFacing order; paint byte is not opacity.
        public final int[] colors = new int[6];
        public final int[] paints = new int[6];
    }
    public static ArmourModel read(byte[] raw) throws IOException {
        if (raw.length > 16 * 1024 * 1024) throw new IOException("Model file exceeds 16 MiB");
        InputStream input = new ByteArrayInputStream(raw);
        if (raw.length > 2 && (raw[0] & 255) == 31 && (raw[1] & 255) == 139) input = new GZIPInputStream(input);
        try (DataInputStream in = new DataInputStream(new LimitedInput(input, 64L * 1024 * 1024))) {
            ArmourModel model = new ArmourModel();
            model.version = in.readInt();
            if (model.version != 12 && model.version != 13 && model.version != -1) throw new IOException("Unsupported AW version " + model.version);
            boolean tagged=model.version!=12;
            if(tagged){expect(in, "AW-SKIN-START"); expect(in, "PROPS-START");}
            int props = count(in.readInt(), 4096, "properties");
            for (int i=0;i<props;i++) {
                String key = in.readUTF(); int kind = in.readUnsignedByte();
                Object value;
                switch(kind) {
                    case 0: value=in.readUTF(); break;
                    case 1: value=in.readInt(); break;
                    case 2: value=in.readDouble(); break;
                    case 3: value=in.readBoolean(); break;
                    default: throw new IOException("Unsupported property type " + kind);
                }
                model.properties.put(key, value);
            }
            if(tagged){expect(in,"PROPS-END"); expect(in,"TYPE-START");}
            model.type=in.readUTF(); if(tagged){expect(in,"TYPE-END"); expect(in,"PAINT-START");}
            if(in.readBoolean()) { for(int i=0;i<2048;i++)in.readInt(); } if(tagged)expect(in,"PAINT-END");
            int parts=in.readUnsignedByte(), total=0;
            for(int p=0;p<parts;p++) {
                if(tagged)expect(in,"PART-START"); Part part=new Part();part.name=in.readUTF();
                int cubes=count(in.readInt(),250000,"cubes");total+=cubes;
                if(total>500000)throw new IOException("Too many cubes");
                for(int c=0;c<cubes;c++) {
                    Cube cube=new Cube();cube.kind=in.readUnsignedByte();cube.x=in.readByte();cube.y=in.readByte();cube.z=in.readByte();
                    if(cube.kind>3)throw new IOException("Unsupported cube type "+cube.kind);
                    for(int face=0;face<6;face++) {
                        cube.colors[face]=(in.readUnsignedByte()<<16)|(in.readUnsignedByte()<<8)|in.readUnsignedByte();
                        cube.paints[face]=in.readUnsignedByte();
                    }
                    part.cubes.add(cube);
                }
                int markers=count(in.readInt(),65536,"markers");for(int i=0;i<markers;i++)in.readInt();
                if(tagged)expect(in,"PART-END"); model.parts.add(part);
            }
            if(tagged)expect(in,"AW-SKIN-END");
            if(in.read()!=-1)throw new IOException("Unrecognized data after AW footer");
            return model;
        }
    }
    private static int count(int n,int max,String label)throws IOException {if(n<0||n>max)throw new IOException("Invalid "+label+" count "+n);return n;}
    private static void expect(DataInputStream in,String expected)throws IOException {String got=in.readUTF();if(!expected.equals(got))throw new IOException("Expected "+expected+", got "+got.substring(0,Math.min(60,got.length())));}
    private static final class LimitedInput extends FilterInputStream {
        private long remaining;
        LimitedInput(InputStream in,long limit){super(in);remaining=limit;}
        private void use(int n)throws IOException{remaining-=n;if(remaining<0)throw new IOException("Inflated model too large");}
        public int read()throws IOException{int n=super.read();if(n>=0)use(1);return n;}
        public int read(byte[] b,int off,int len)throws IOException{int n=in.read(b,off,len);if(n>0)use(n);return n;}
    }
}
