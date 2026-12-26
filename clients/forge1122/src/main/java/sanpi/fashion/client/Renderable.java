package sanpi.fashion.client;
import net.minecraft.client.entity.AbstractClientPlayer;
import net.minecraft.client.renderer.entity.RenderPlayer;
interface Renderable {
    void render(net.minecraft.client.model.ModelBiped biped,net.minecraft.entity.EntityLivingBase entity,FashionClient.Attachment source,float partialTicks);
    void renderPreview();
    PreviewBounds previewBounds();
    default void dispose(){}
    default java.util.Set<String> hiddenParts(){return java.util.Collections.emptySet();}
    default java.util.Set<String> coveredParts(){return java.util.Collections.emptySet();}
    default java.util.Set<String> hiddenItems(){return java.util.Collections.emptySet();}
}
