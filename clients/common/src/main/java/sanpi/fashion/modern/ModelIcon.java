package sanpi.fashion.modern;

import java.awt.image.BufferedImage;
import java.io.*;
import java.util.Arrays;
import javax.imageio.ImageIO;
import javax.imageio.stream.MemoryCacheImageInputStream;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import static sanpi.fashion.modern.Outfit.*;

/**
 * Small fixed orthographic view of the actual geometry for vanilla chest screens.
 * Generated once on the decoder worker. Never reads back from the game framebuffer.
 */
final class ModelIcon {
    static final int SIZE = 144;
    private final int size;
    private final float time;
    private final float[] depth;
    private final int[] pixels;
    private final Vector3f lower = new Vector3f(Float.POSITIVE_INFINITY);
    private final Vector3f upper = new Vector3f(Float.NEGATIVE_INFINITY);
    private final Vector3f[] v = {new Vector3f(),new Vector3f(),new Vector3f(),new Vector3f()};
    private int work = 8_000_000;

    private ModelIcon(int size,float time) {
        this.size=size;
        this.time=time;
        depth=new float[size*size];
        pixels=new int[size*size];
    }
    static byte[] make(Outfit outfit) throws IOException {
        ModelIcon main=new ModelIcon(SIZE,0);
        byte[] icon=main.bake(outfit);
        if (icon!=null) return icon;
        // Some idle clips start completely collapsed. Bound the retry for high overdraw models.
        return new ModelIcon(main.work<=0?SIZE/3:SIZE,.25F).bake(outfit);
    }

    private Matrix4f view(Batch batch) {
        return new Matrix4f().rotateX(.46F).rotateY(-.54F).mul(HandPose.assembled(batch,time));
    }

    private byte[] bake(Outfit outfit) throws IOException {
        Arrays.fill(depth, Float.POSITIVE_INFINITY);
        for (Batch b : outfit.batches) {
            if (b.bowFrame()>1) continue;
            Matrix4f m=view(b);
            float[] a=b.vertices();
            for (int i=0; i<a.length; i+=STRIDE) {
                Vector3f p=m.transformPosition(a[i],a[i+1],a[i+2],v[0]);
                lower.min(p);
                upper.max(p);
            }
        }
        float scale=(size*.92F)/Math.max(upper.x-lower.x,upper.y-lower.y);
        if (!Float.isFinite(scale) || !lower.isFinite() || !upper.isFinite()) return null;
        float dx=size*.5F-(upper.x+lower.x)*scale*.5F, dy=size*.5F-(upper.y+lower.y)*scale*.5F;
        BufferedImage[] images=new BufferedImage[outfit.textures.size()];
        for (Batch b : outfit.batches) {
            if (b.bowFrame()>1) continue;
            Matrix4f m=view(b);
            float[] a=b.vertices();
            int id=b.texture();
            if (images[id]==null) {
                try (var input=new MemoryCacheImageInputStream(new ByteArrayInputStream(outfit.textures.get(id).png()))) {
                    var reader = ImageIO.getImageReadersByFormatName("png").next();
                    try { reader.setInput(input); images[id]=reader.read(0); }
                    finally { reader.dispose(); }
                }
            }
            if (images[id]==null) continue;
            for (int i=0; i<a.length; i+=4*STRIDE) {
                for (int k=0;k<4;++k) {
                    int j=i+k*STRIDE;
                    Vector3f p=m.transformPosition(a[j],a[j+1],a[j+2],v[k]);
                    p.x=p.x*scale+dx;
                    p.y=p.y*scale+dy;
                }
                float shade=a[i+9]!=0 ? 1F : Math.min(1F,.83F-a[i+6]*.18F-a[i+7]*.09F+a[i+5]*.05F);
                triangle(images[id],a,i,0,1,2,shade);
                triangle(images[id],a,i,0,2,3,shade);
                if (work<=0) return null;
            }
        }
        boolean any=false;
        for (int pixel : pixels) if ((pixel>>>24)!=0) {any=true;break;}
        if (!any) return null;
        BufferedImage out=new BufferedImage(size,size,BufferedImage.TYPE_INT_ARGB);
        out.setRGB(0,0,size,size,pixels,0,size);
        var buffer = new ByteArrayOutputStream();
        ImageIO.write(out,"png",buffer);
        return buffer.toByteArray();
    }
    private void triangle(BufferedImage image,float[] data,int base,int i,int j,int k,float shade) {
        Vector3f a=v[i], b=v[j], c=v[k];
        float dx=b.x-a.x, dy=b.y-a.y, ex=c.x-a.x, ey=c.y-a.y;
        float det=dx*ey-dy*ex;
        if (Math.abs(det)<1e-7F) return;
        int x1=Math.max(0,(int)Math.min(a.x,Math.min(b.x,c.x)));
        int y1=Math.max(0,(int)Math.min(a.y,Math.min(b.y,c.y)));
        int x2=Math.min(size-1,(int)Math.max(a.x,Math.max(b.x,c.x)));
        int y2=Math.min(size-1,(int)Math.max(a.y,Math.max(b.y,c.y)));
        work-=(x2-x1+1)*(y2-y1+1);
        if (work<=0) return;
        int ai=base+i*STRIDE, bi=base+j*STRIDE, ci=base+k*STRIDE;
        int argb=Float.floatToRawIntBits(data[ai+8]);
        for (int y=y1; y<=y2; ++y) for (int x=x1; x<=x2; ++x) {
            float px=x+.5F-a.x, py=y+.5F-a.y;
            float s=(px*ey-py*ex)/det, t=(dx*py-dy*px)/det, u=1-s-t;
            if (u < -.0001F || s < -.0001F || t < -.0001F) continue;
            int p=y*size+x;
            float z=u*a.z+s*b.z+t*c.z;
            if (z>=depth[p]) continue;
            int tx=coord(u*data[ai+3]+s*data[bi+3]+t*data[ci+3],image.getWidth());
            int ty=coord(u*data[ai+4]+s*data[bi+4]+t*data[ci+4],image.getHeight());
            int color=image.getRGB(tx,ty), alpha=(color>>>24)*(argb>>>24)/255;
            if (alpha<10) continue;
            int r=(int)(((color>>16)&255)*((argb>>16)&255)*shade/255);
            int g=(int)(((color>>8)&255)*((argb>>8)&255)*shade/255);
            int blue=(int)((color&255)*(argb&255)*shade/255);
            pixels[p]=(alpha<<24)|(r<<16)|(g<<8)|blue;
            depth[p]=z;
        }
    }
    private static int coord(float v,int size) { return Math.max(0,Math.min(size-1,(int)(v*size))); }
}
