package sanpi.fashion.client;
import net.minecraft.client.model.*;
import net.minecraft.client.renderer.entity.RenderLivingBase;
import net.minecraft.client.renderer.entity.layers.LayerArmorBase;
import net.minecraft.entity.*;
import net.minecraft.inventory.EntityEquipmentSlot;
import net.minecraft.item.ItemStack;
import net.minecraft.util.ResourceLocation;
import net.minecraftforge.fml.common.ObfuscationReflectionHelper;
import java.lang.reflect.*;
import java.util.*;

/** Apply the armor-only mask AFTER Forge/Mo' Bends have selected the real draw model. */
final class ArmorVisibilityLayer extends LayerArmorBase<ModelBase> {
    private final FashionRenderer fashion;
    private final LayerArmorBase<?> original;
    private final Method slotVisible,modelHook;
    private final Map<ModelRenderer,Boolean> saved=new IdentityHashMap<>();
    private Set<String> mask=Collections.emptySet();
    ArmorVisibilityLayer(FashionRenderer fashion,RenderLivingBase<?> renderer,LayerArmorBase<?> original)throws ReflectiveOperationException{
        super(renderer);this.fashion=fashion;this.original=original;
        slotVisible=ObfuscationReflectionHelper.findMethod(LayerArmorBase.class,"func_188359_a",void.class,ModelBase.class,EntityEquipmentSlot.class);
        modelHook=LayerArmorBase.class.getDeclaredMethod("getArmorModelHook",EntityLivingBase.class,ItemStack.class,EntityEquipmentSlot.class,ModelBase.class);modelHook.setAccessible(true);
    }
    protected void initArmor(){} // Original layer owns both its models and its initialization.
    public boolean shouldCombineTextures(){return original.shouldCombineTextures();}
    public void doRenderLayer(EntityLivingBase entity,float limb,float swing,float partial,float age,float yaw,float pitch,float scale){
        Set<String> keys=fashion.armorParts(entity);
        if(keys.isEmpty()){original.doRenderLayer(entity,limb,swing,partial,age,yaw,pitch,scale);return;}
        mask=keys;modelLeggings=original.getModelFromSlot(EntityEquipmentSlot.LEGS);modelArmor=original.getModelFromSlot(EntityEquipmentSlot.CHEST);
        try{super.doRenderLayer(entity,limb,swing,partial,age,yaw,pitch,scale);}
        finally{saved.forEach((part,value)->part.isHidden=value);saved.clear();mask=Collections.emptySet();}
    }
    protected ModelBase getArmorModelHook(EntityLivingBase entity,ItemStack item,EntityEquipmentSlot slot,ModelBase model){return (ModelBase)invoke(modelHook,entity,item,slot,model);}
    protected void setModelSlotVisible(ModelBase model,EntityEquipmentSlot slot){
        invoke(slotVisible,model,slot);
        if(!(model instanceof ModelBiped))return;
        ModelBiped m=(ModelBiped)model;
        if(mask.contains("head")){hide(m.bipedHead);hide(m.bipedHeadwear);}
        if(mask.contains("body"))hide(m.bipedBody);
        if(mask.contains("leftArm"))hide(m.bipedLeftArm);if(mask.contains("rightArm"))hide(m.bipedRightArm);
        if(mask.contains("leftLeg"))hide(m.bipedLeftLeg);if(mask.contains("rightLeg"))hide(m.bipedRightLeg);
    }
    public ResourceLocation getArmorResource(Entity entity,ItemStack item,EntityEquipmentSlot slot,String type){return original.getArmorResource(entity,item,slot,type);}
    private void hide(ModelRenderer part){if(!saved.containsKey(part))saved.put(part,part.isHidden);part.isHidden=true;}
    private Object invoke(Method method,Object... args){
        try{return method.invoke(original,args);}catch(ReflectiveOperationException e){Throwable cause=e instanceof InvocationTargetException?((InvocationTargetException)e).getCause():e;throw new IllegalStateException("Armor layer compatibility failed: "+original.getClass().getName(),cause);}
    }
}
