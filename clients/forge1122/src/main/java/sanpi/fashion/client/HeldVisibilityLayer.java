package sanpi.fashion.client;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.ModelBiped;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.block.model.ItemCameraTransforms.TransformType;
import net.minecraft.client.renderer.entity.RenderLivingBase;
import net.minecraft.client.renderer.entity.layers.*;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.item.ItemStack;
import net.minecraft.util.EnumHandSide;

/** Suppresses only the requested hand; does not edit player inventory or third-party layer classes. */
final class HeldVisibilityLayer implements LayerRenderer<EntityLivingBase> {
    private final FashionRenderer fashion;
    private final RenderLivingBase<?> renderer;
    private final LayerHeldItem original;
    HeldVisibilityLayer(FashionRenderer f,RenderLivingBase<?> renderer,LayerHeldItem original){fashion=f;this.renderer=renderer;this.original=original;}
    public boolean shouldCombineTextures(){return original.shouldCombineTextures();}
    public void doRenderLayer(EntityLivingBase entity,float limb,float swing,float partial,float age,float yaw,float pitch,float scale){
        boolean left=fashion.hideItem(entity,"left"),right=fashion.hideItem(entity,"right");
        if(!left&&!right){original.doRenderLayer(entity,limb,swing,partial,age,yaw,pitch,scale);return;}
        boolean rightMain=entity.getPrimaryHand()==EnumHandSide.RIGHT;
        ItemStack leftItem=rightMain?entity.getHeldItemOffhand():entity.getHeldItemMainhand(),rightItem=rightMain?entity.getHeldItemMainhand():entity.getHeldItemOffhand();
        GlStateManager.pushMatrix();try{
            if(renderer.getMainModel().isChild){GlStateManager.translate(0,.75,0);GlStateManager.scale(.5,.5,.5);}
            if(!left)draw(entity,leftItem,true);if(!right)draw(entity,rightItem,false);
        }finally{GlStateManager.popMatrix();}
    }
    private void draw(EntityLivingBase entity,ItemStack item,boolean left){if(item.isEmpty())return;GlStateManager.pushMatrix();try{
        ModelBiped model=(ModelBiped)renderer.getMainModel();ModelRendererScope.attach(model,left);
        GlStateManager.rotate(-90,1,0,0);GlStateManager.rotate(180,0,1,0);if(entity.isSneaking())GlStateManager.translate(0,.2,0);
        GlStateManager.translate((left?-1:1)/16F,.125,-.625);Minecraft.getMinecraft().getItemRenderer().renderItemSide(entity,item,left?TransformType.THIRD_PERSON_LEFT_HAND:TransformType.THIRD_PERSON_RIGHT_HAND,left);
    }finally{GlStateManager.popMatrix();}}
    private static final class ModelRendererScope{
        static void attach(ModelBiped model,boolean left){net.minecraft.client.model.ModelRenderer arm=left?model.bipedLeftArm:model.bipedRightArm;boolean hidden=arm.isHidden;try{arm.isHidden=false;arm.postRender(.0625F);}finally{arm.isHidden=hidden;}}
    }
}
