package sanpi.fashion.client;
import net.minecraft.client.model.*;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.util.math.MathHelper;
import net.minecraftforge.client.event.*;
import net.minecraftforge.fml.common.eventhandler.*;
import java.util.*;

final class FashionRenderer {
    private final FashionClient client;
    private final Map<ModelRenderer,Boolean> hidden=new IdentityHashMap<>();
    private final ModelPlayer neutral=new ModelPlayer(0,false);
    private boolean armorWarned;
    FashionRenderer(FashionClient client){this.client=client;}
    private void restore(){hidden.forEach((part,value)->part.isHidden=value);hidden.clear();}
    @SubscribeEvent(priority=EventPriority.LOWEST) public void before(RenderLivingEvent.Pre<?> event){
        restore();EntityLivingBase entity=event.getEntity();List<FashionClient.Attachment> list=client.attachmentsFor(entity);if(list==null||list.isEmpty()||entity.isInvisible())return;
        if(!(event.getRenderer().getMainModel() instanceof ModelBiped)){
            boolean ready=false;for(FashionClient.Attachment a:list){FashionClient.Attachment metadata=client.catalog.get(a.name);if(client.models.containsKey(a.hash)&&metadata!=null&&"body".equals(metadata.category))ready=true;}
            if(ready){neutral.isSneak=entity.isSneaking();neutral.setRotationAngles(entity.limbSwing,entity.limbSwingAmount,entity.ticksExisted,entity.rotationYawHead-entity.renderYawOffset,entity.rotationPitch,.0625F,entity);
                draw(entity,list,neutral,event.getX(),event.getY(),event.getZ(),event.getPartialRenderTick());event.setCanceled(true);}return;
        }
        ModelBiped m=(ModelBiped)event.getRenderer().getMainModel();Set<String> keys=new HashSet<>();for(FashionClient.Attachment a:list){Renderable r=client.models.get(a.hash);if(r!=null)keys.addAll(r.hiddenParts());}
        mask(m,keys);
        try{
            java.lang.reflect.Field field=net.minecraftforge.fml.common.ObfuscationReflectionHelper.findField(net.minecraft.client.renderer.entity.RenderLivingBase.class,"field_177097_h");
            @SuppressWarnings("unchecked") List<Object> layers=(List<Object>)field.get(event.getRenderer());
            for(int i=0;i<layers.size();i++){Object layer=layers.get(i);
                if(layer.getClass()==net.minecraft.client.renderer.entity.layers.LayerHeldItem.class)layers.set(i,new HeldVisibilityLayer(this,event.getRenderer(),(net.minecraft.client.renderer.entity.layers.LayerHeldItem)layer));
                if(layer instanceof net.minecraft.client.renderer.entity.layers.LayerArmorBase){
                    if(!(layer instanceof ArmorVisibilityLayer))layers.set(i,new ArmorVisibilityLayer(this,event.getRenderer(),(net.minecraft.client.renderer.entity.layers.LayerArmorBase<?>)layer));
                }
            }
        }catch(Exception e){if(!armorWarned){armorWarned=true;FashionClient.LOG.warn("Unable to install per-part armor visibility layer",e);}}
    }
    Set<String> armorParts(EntityLivingBase entity){
        Set<String> result=new HashSet<>();List<FashionClient.Attachment> list=client.attachmentsFor(entity);
        if(list!=null)for(FashionClient.Attachment a:list){Renderable r=client.models.get(a.hash);if(r==null)continue;
            result.addAll(r.hiddenParts());FashionClient.Attachment meta=client.catalog.get(a.name);
            if(meta!=null&&!Arrays.asList("weapon","back","effect").contains(meta.category))result.addAll(r.coveredParts());
        }
        return result;
    }
    boolean hideItem(EntityLivingBase entity,String side){List<FashionClient.Attachment> list=client.attachmentsFor(entity);if(list!=null)for(FashionClient.Attachment a:list){Renderable r=client.models.get(a.hash);if(r!=null&&r.hiddenItems().contains(side))return true;}return false;}
    @SubscribeEvent public void hand(RenderSpecificHandEvent event){
        net.minecraft.client.entity.EntityPlayerSP player=net.minecraft.client.Minecraft.getMinecraft().player;if(player==null)return;
        boolean main=event.getHand()==net.minecraft.util.EnumHand.MAIN_HAND,right=player.getPrimaryHand()==net.minecraft.util.EnumHandSide.RIGHT;if(!main)right=!right;
        if(hideItem(player,right?"right":"left"))event.setCanceled(true);
    }
    private void mask(ModelBiped m,Set<String> keys){
        String[] names={"head","body","leftArm","rightArm","leftLeg","rightLeg","headWear"};ModelRenderer[] parts={m.bipedHead,m.bipedBody,m.bipedLeftArm,m.bipedRightArm,m.bipedLeftLeg,m.bipedRightLeg,m.bipedHeadwear};
        for(int i=0;i<names.length;i++)if(keys.contains(names[i]))hide(parts[i]);
        if(m instanceof ModelPlayer){ModelPlayer p=(ModelPlayer)m;String[] more={"bodyWear","leftArmWear","rightArmWear","leftLegWear","rightLegWear"};ModelRenderer[] extra={p.bipedBodyWear,p.bipedLeftArmwear,p.bipedRightArmwear,p.bipedLeftLegwear,p.bipedRightLegwear};for(int i=0;i<more.length;i++)if(keys.contains(more[i]))hide(extra[i]);}
    }
    private void hide(ModelRenderer part){if(!hidden.containsKey(part))hidden.put(part,part.isHidden);part.isHidden=true;}
    @SubscribeEvent(priority=EventPriority.HIGHEST) public void after(RenderLivingEvent.Post<?> event){
        restore();EntityLivingBase entity=event.getEntity();List<FashionClient.Attachment> list=client.attachmentsFor(entity);if(entity.isInvisible()||list==null||list.isEmpty())return;
        ModelBiped biped=event.getRenderer().getMainModel() instanceof ModelBiped?(ModelBiped)event.getRenderer().getMainModel():neutral;
        if(biped==neutral){neutral.isSneak=entity.isSneaking();neutral.setRotationAngles(entity.limbSwing,entity.limbSwingAmount,entity.ticksExisted,entity.rotationYawHead-entity.renderYawOffset,entity.rotationPitch,.0625F,entity);}
        draw(entity,list,biped,event.getX(),event.getY(),event.getZ(),event.getPartialRenderTick());
    }
    private void draw(EntityLivingBase entity,List<FashionClient.Attachment> list,ModelBiped biped,double x,double y,double z,float partial){
        float savedYaw=biped.bipedHead.rotateAngleY,savedPitch=biped.bipedHead.rotateAngleX;
        try(RenderState state=new RenderState()){
            GlStateManager.pushMatrix();try{
                GlStateManager.translate(x,y,z);float yaw=entity.prevRenderYawOffset+MathHelper.wrapDegrees(entity.renderYawOffset-entity.prevRenderYawOffset)*partial;
                NpcAction active=client.advance(list,partial);
                if(active!=null){
                    NpcAction.Aim aim=active.aim(entity,partial,yaw,savedYaw,savedPitch);
                    yaw=aim.yaw;biped.bipedHead.rotateAngleY=aim.head;biped.bipedHead.rotateAngleX=aim.pitch;
                }
                GlStateManager.rotate(180-yaw,0,1,0);GlStateManager.scale(-1,-1,1);GlStateManager.translate(0,-1.501,0);if(entity.isSneaking())GlStateManager.translate(0,.2,0);
                GlStateManager.enableBlend();GlStateManager.tryBlendFuncSeparate(770,771,1,0);GlStateManager.disableCull();
                for(FashionClient.Attachment a:list){Renderable r=client.models.get(a.hash);if(r==null)continue;GlStateManager.pushMatrix();try{r.render(biped,entity,a,partial);client.rendered++;}catch(Exception e){FashionClient.LOG.warn("Fashion render error: "+a.name,e);client.models.remove(a.hash);r.dispose();}finally{GlStateManager.popMatrix();}}
            }finally{GlStateManager.popMatrix();}
        }finally{
            biped.bipedHead.rotateAngleY=savedYaw;biped.bipedHead.rotateAngleX=savedPitch;
        }
    }
}
