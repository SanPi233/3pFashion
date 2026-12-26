package sanpi.fashion.client;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.OpenGlHelper;
import net.minecraft.client.shader.Framebuffer;
import org.lwjgl.opengl.GL11;
import java.nio.IntBuffer;
import java.util.*;

final class PreviewRenderer {
    private final LinkedHashMap<String,Framebuffer> icons=new LinkedHashMap<>(32,.75F,true);
    private Framebuffer rotating;
    int iconRenders,tooltipRenders;
    int icon(String hash,Renderable model){
        Framebuffer f=icons.get(hash);if(f!=null)return f.framebufferTexture;
        f=render(null,model,0,0,256,256);icons.put(hash,f);iconRenders++;
        if(icons.size()>48){Iterator<Framebuffer> it=icons.values().iterator();Framebuffer old=it.next();it.remove();old.deleteFramebuffer();}
        return f.framebufferTexture;
    }
    int turntable(Renderable model,int width,int height){
        float angle=(System.nanoTime()%5_000_000_000L)/5_000_000_000F*360F;
        int renderHeight=Math.max(64,Math.min(1024,Math.round(256F*height/width)));
        if(rotating!=null&&rotating.framebufferHeight!=renderHeight){rotating.deleteFramebuffer();rotating=null;}
        rotating=render(rotating,model,30,angle,256,renderHeight);tooltipRenders++;return rotating.framebufferTexture;
    }
    void clear(){for(Framebuffer f:icons.values())f.deleteFramebuffer();icons.clear();if(rotating!=null){rotating.deleteFramebuffer();rotating=null;}}
    void evict(String hash){Framebuffer icon=icons.remove(hash);if(icon!=null)icon.deleteFramebuffer();}
    private Framebuffer render(Framebuffer destination,Renderable model,float elevation,float yaw,int width,int height){
        int oldFbo=GL11.glGetInteger(0x8CA6),matrixMode=GL11.glGetInteger(GL11.GL_MATRIX_MODE);
        IntBuffer viewport=org.lwjgl.BufferUtils.createIntBuffer(16);GL11.glGetInteger(GL11.GL_VIEWPORT,viewport);
        try(RenderState state=new RenderState()){
            if(destination==null){destination=new Framebuffer(width,height,true);destination.setFramebufferColor(0,0,0,0);destination.setFramebufferFilter(GL11.GL_LINEAR);}
            destination.framebufferClear();destination.bindFramebuffer(true);
            GlStateManager.matrixMode(GL11.GL_PROJECTION);GlStateManager.pushMatrix();GlStateManager.loadIdentity();
            PreviewBounds b=model.previewBounds();float aspect=(float)height/width;double span=elevation==0?b.frontSpan():b.rotatingWidth(aspect,elevation);
            GlStateManager.ortho(-span/2,span/2,-span*aspect/2,span*aspect/2,-100,100);
            GlStateManager.matrixMode(GL11.GL_MODELVIEW);GlStateManager.pushMatrix();GlStateManager.loadIdentity();
            try{
                GlStateManager.enableDepth();GlStateManager.depthMask(true);GlStateManager.disableCull();GlStateManager.disableLighting();GlStateManager.enableAlpha();GlStateManager.alphaFunc(GL11.GL_GREATER,.005F);
                GlStateManager.enableBlend();GlStateManager.tryBlendFuncSeparate(770,771,1,771);GlStateManager.color(1,1,1,1);OpenGlHelper.setLightmapTextureCoords(OpenGlHelper.lightmapTexUnit,240,240);
                GlStateManager.rotate(elevation,1,0,0);GlStateManager.rotate(180+yaw,0,1,0);GlStateManager.scale(-1,-1,1);GlStateManager.translate(-b.x(),-b.y(),-b.z());model.renderPreview();
            }finally{GlStateManager.popMatrix();GlStateManager.matrixMode(GL11.GL_PROJECTION);GlStateManager.popMatrix();GlStateManager.matrixMode(matrixMode);}
        }finally{OpenGlHelper.glBindFramebuffer(OpenGlHelper.GL_FRAMEBUFFER,oldFbo);GlStateManager.viewport(viewport.get(0),viewport.get(1),viewport.get(2),viewport.get(3));}
        return destination;
    }
    static void quad(int texture,float left,float bottom,float width,float height,float z){
        GlStateManager.enableTexture2D();GlStateManager.bindTexture(texture);GlStateManager.color(1,1,1,1);
        GL11.glBegin(GL11.GL_QUADS);GL11.glTexCoord2f(0,0);GL11.glVertex3f(left,bottom,z);GL11.glTexCoord2f(1,0);GL11.glVertex3f(left+width,bottom,z);GL11.glTexCoord2f(1,1);GL11.glVertex3f(left+width,bottom+height,z);GL11.glTexCoord2f(0,1);GL11.glVertex3f(left,bottom+height,z);GL11.glEnd();
    }
}
