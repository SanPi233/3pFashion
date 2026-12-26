package sanpi.fashion.client;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.OpenGlHelper;
import org.lwjgl.opengl.GL11;
import java.nio.FloatBuffer;

/** Restores both raw GL state and Minecraft's cached state after offscreen/GUI rendering. */
final class RenderState implements AutoCloseable {
    final boolean texture,lighting,blend,cull,depth,alpha,depthWrite;
    final int bound,active,src,dst,srcAlpha,dstAlpha,alphaFunc;
    final float alphaRef,lx=OpenGlHelper.lastBrightnessX,ly=OpenGlHelper.lastBrightnessY;
    final FloatBuffer color=org.lwjgl.BufferUtils.createFloatBuffer(16);
    RenderState(){
        active=GL11.glGetInteger(0x84E0);GlStateManager.setActiveTexture(OpenGlHelper.defaultTexUnit);
        texture=GL11.glIsEnabled(GL11.GL_TEXTURE_2D);bound=GL11.glGetInteger(GL11.GL_TEXTURE_BINDING_2D);
        lighting=GL11.glIsEnabled(GL11.GL_LIGHTING);blend=GL11.glIsEnabled(GL11.GL_BLEND);cull=GL11.glIsEnabled(GL11.GL_CULL_FACE);depth=GL11.glIsEnabled(GL11.GL_DEPTH_TEST);alpha=GL11.glIsEnabled(GL11.GL_ALPHA_TEST);depthWrite=GL11.glGetBoolean(GL11.GL_DEPTH_WRITEMASK);
        src=GL11.glGetInteger(0x80C9);dst=GL11.glGetInteger(0x80C8);srcAlpha=GL11.glGetInteger(0x80CB);dstAlpha=GL11.glGetInteger(0x80CA);alphaFunc=GL11.glGetInteger(GL11.GL_ALPHA_TEST_FUNC);alphaRef=GL11.glGetFloat(GL11.GL_ALPHA_TEST_REF);GL11.glGetFloat(GL11.GL_CURRENT_COLOR,color);
        GL11.glPushAttrib(GL11.GL_ALL_ATTRIB_BITS);
    }
    public void close(){
        GL11.glPopAttrib();GlStateManager.setActiveTexture(OpenGlHelper.defaultTexUnit);
        if(texture)GlStateManager.enableTexture2D();else GlStateManager.disableTexture2D();
        if(lighting)GlStateManager.enableLighting();else GlStateManager.disableLighting();
        if(blend)GlStateManager.enableBlend();else GlStateManager.disableBlend();
        if(cull)GlStateManager.enableCull();else GlStateManager.disableCull();
        if(depth)GlStateManager.enableDepth();else GlStateManager.disableDepth();
        if(alpha)GlStateManager.enableAlpha();else GlStateManager.disableAlpha();
        GlStateManager.depthMask(depthWrite);GlStateManager.alphaFunc(alphaFunc,alphaRef);GlStateManager.bindTexture(bound);GlStateManager.tryBlendFuncSeparate(src,dst,srcAlpha,dstAlpha);GlStateManager.color(color.get(0),color.get(1),color.get(2),color.get(3));
        OpenGlHelper.setLightmapTextureCoords(OpenGlHelper.lightmapTexUnit,lx,ly);GlStateManager.setActiveTexture(active);
    }
}
