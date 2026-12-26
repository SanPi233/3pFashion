import java.awt.image.BufferedImage;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;
import javax.imageio.ImageIO;

/** Two original, small demo models for a clean trial install. No external artwork. */
public final class ShopFixtures {
    private static final int[] INK={0x16324d,0x265876,0x138f9c,0x22c6c9,0x84f5ed,0xe4ffff,0xf5ad36,0xffe694,0x9c531d};
    private static final List<String> elements=new ArrayList<>();
    private static final String[] faces={"north","south","east","west","up","down"};
    private static String id(String name) {
        return UUID.nameUUIDFromBytes(("threepfashion:"+name).getBytes(StandardCharsets.UTF_8)).toString();
    }
    private static String quote(String raw){return "\""+raw+"\"";}
    private static String wing(String group,int side) {
        // Each column describes a feather from its lower rim to its illuminated edge.
        int[] high={19,20,21,23,24,25,25,26,26,27,28,29,30,30,31,32,34,35,36};
        int[] low= {16,15,14,14,13,13,14,14,15,16,17,18,19,21,22,24,26,29,33};
        List<String> parts=new ArrayList<>();
        for(int i=0;i<high.length;i++) {
            int x=side>0?i+1:-i-2;
            for(int y=low[i];y<=high[i];y++) {
                int a=high[i]-y,b=y-low[i];
                if (a>2 && i>9 && (y==i+8 || y==i+9 && i>13))continue;
                int color=a==0?5:a==1?4:b==0?0:b==1?1:a<4?3:2;
                if(i<5&&a<=2)color=a==0?7:6;
                if(i>5 && i<14 && a>3 && (y-i+15)%4==0)color=4;
                parts.add(voxel(x,y,3+i/6,color));
            }
            if (i>=3&&i<=12) {
                int length=Math.min(i-1,13-i);
                for(int k=0;k<length;k++) {
                    int sy=low[i]-2-k;
                    parts.add(voxel(x,sy,3+i/6,k==length-1?1:3));
                }
            }
        }
        return "{\"name\":"+quote(group)+",\"uuid\":"+quote(id(group))+",\"origin\":["+side+",19,3],\"children\":["+String.join(",",parts)+"]}";
    }
    private static String voxel(int x,int y,int z,int color) {
        String key=quote(id("box"+elements.size()));
        StringBuilder b=new StringBuilder("{\"type\":\"cube\",\"name\":\"plume\",\"uuid\":"+key+
                ",\"from\":["+x+","+y+","+z+"],\"to\":["+(x+1)+","+(y+1)+","+(z+1)+"],\"origin\":[0,0,0],\"faces\":{");
        for(int j=0;j<6;j++){
            if(j!=0)b.append(',');
            b.append(quote(faces[j])).append(":{\"texture\":0,\"uv\":[").append(color+.125).append(",0.125,").append(color+.875).append(",0.875]}");
        }
        elements.add(b.append("}}").toString());
        return key;
    }
    private static String animator(String group,int side) {
        List<String> keys=new ArrayList<>();
        for (int i=0;i<=4;i++){
            int angle=side*(i==2?20:(i%2==1?12:4));
            keys.add("{\"channel\":\"rotation\",\"time\":"+(i*.6)+",\"interpolation\":\"linear\",\"data_points\":[{\"x\":0,\"y\":"+angle+",\"z\":0}]}");
        }
        return quote(id(group))+":{\"name\":"+quote(group)+",\"type\":\"bone\",\"keyframes\":["+String.join(",",keys)+"]}";
    }
    private static void wings(Path dir)throws IOException{
        elements.clear();
        String wings=wing("R",1)+","+wing("L",-1);
        BufferedImage image=new BufferedImage(16,16,BufferedImage.TYPE_INT_ARGB);
        for(int x=0;x<16;x++)for(int y=0;y<16;y++)image.setRGB(x,y,0xff000000|INK[x%INK.length]);
        ByteArrayOutputStream png=new ByteArrayOutputStream();
        ImageIO.write(image,"png",png);
        String source=Base64.getEncoder().encodeToString(png.toByteArray());
        String doc="{\"meta\":{\"format_version\":\"4.10\",\"model_format\":\"free\"},\"name\":\"TideWings\",\"setting\":{\"type\":\"wings\"},"+
                "\"resolution\":{\"width\":16,\"height\":16},\"textures\":[{\"name\":\"Tide.png\",\"id\":\"0\",\"uuid\":"+quote(id("tide"))+",\"source\":\"data:image/png;base64,"+source+"\"}],"+
                "\"elements\":["+String.join(",",elements)+"],\"outliner\":[{\"name\":\"body\",\"uuid\":"+quote(id("body"))+",\"origin\":[0,24,0],\"children\":["+wings+"]}],"+
                "\"animations\":[{\"name\":\"idle\",\"uuid\":"+quote(id("idle"))+",\"loop\":\"loop\",\"length\":2.4,\"animators\":{"+animator("R",1)+","+animator("L",-1)+"}}]}";
        Files.write(dir.resolve("TideWings.bbmodel"),doc.getBytes(StandardCharsets.UTF_8));
        System.out.println("TideWings "+elements.size()+" cubes");
    }
    private static void sword(Path dir)throws IOException{
        List<int[]> cubes=new ArrayList<>();
        // Point out of the hand at an angle. Both the legacy front view and isometric icons
        // should show the cutting edge, hilt and guard, even at sixteen pixels.
        for (int x=-14; x<=5; x++) for (int y=-14; y<=5; y++) for (int z=-14; z<=5; z++) {
            double along=-(x+y+z)/Math.sqrt(3);
            double side=(x-y)/Math.sqrt(2), width=Math.abs(side);
            double depth=Math.abs((x+y-2*z)/Math.sqrt(6));
            int ink;
            if (along < -4.5 || along > 19.2) continue;
            if (along < -2.6) {
                if (width>1.5 || depth>1.15) continue;
                ink=width<.8&&along<-3.3 ? 4 : 6;
            } else if (along < 3) {
                if (width>.92 || depth>.85) continue;
                ink=(x+y+z)%3==0 ? 8 : 0;
            } else if (along < 5.6) {
                if (width>4.4 || depth>(width<1.45?1.42:.84)) continue;
                if ((along<3.8 && width>2.95) || (along>4.8 && width>1.8 && width<3.6)) continue;
                ink=width<1.4 ? (depth>.5?4:2) : along<3.85?8:width>2.5?7:6;
            } else {
                double taper=along<14.5?1.8:Math.max(.25,(19.2-along)*.47);
                if (width>taper || depth>(width<.9?1.05:.53)) continue;
                ink=along>17?5:side>1?1:side<-1?5:width<.2?4:3;
            }
            cubes.add(new int[]{x,y-1,z,ink});
        }
        try(DataOutputStream out=new DataOutputStream(Files.newOutputStream(dir.resolve("CometBlade.dragonarmourers")))){
            out.writeInt(-1);out.writeUTF("AW-SKIN-START");out.writeUTF("PROPS-START");out.writeInt(0);out.writeUTF("PROPS-END");
            out.writeUTF("TYPE-START");out.writeUTF("armourers:sword");out.writeUTF("TYPE-END");
            out.writeUTF("PAINT-START");out.writeBoolean(false);out.writeUTF("PAINT-END");
            out.writeByte(1);out.writeUTF("PART-START");out.writeUTF("armourers:sword.base");out.writeInt(cubes.size());
            for(int[] c:cubes){
                int color=INK[c[3]];
                out.writeByte(c[3]==4?1:0);out.writeByte(c[0]);out.writeByte(c[1]);out.writeByte(c[2]);
                for(int i=0;i<6;i++){out.writeByte(color>>16);out.writeByte(color>>8);out.writeByte(color);out.writeByte(0);}
            }
            out.writeInt(0);out.writeUTF("PART-END");out.writeUTF("AW-SKIN-END");
        }
        System.out.println("CometBlade "+cubes.size()+" voxels");
    }
    public static void main(String[] args)throws Exception{
        Path dir=Files.createDirectories(Paths.get(args[0]));
        CrownFixture.main(args);
        wings(dir);sword(dir);
    }
}
