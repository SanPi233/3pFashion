package sanpi.fashion.modern.mixin;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.layers.HumanoidArmorLayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.client.model.HumanoidModel;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import sanpi.fashion.modern.FashionForge;
import sanpi.fashion.modern.Outfit;

@Mixin(HumanoidArmorLayer.class)
abstract class ArmorMixin {
    // Official name for dev and the 1.20.1 SRG name for a packaged Forge installation.
    @Inject(method={"renderArmorPiece","m_117118_"}, at=@At("HEAD"), cancellable=true, remap=false)
    private void threep$hide(PoseStack pose, MultiBufferSource buffers, LivingEntity player, EquipmentSlot slot,
                             int light, HumanoidModel<?> model, CallbackInfo ci) {
        int bit=switch(slot) {
            case HEAD -> Outfit.HIDE_HEAD_ARMOR;
            case CHEST -> Outfit.HIDE_CHEST_ARMOR;
            case LEGS -> Outfit.HIDE_LEGS_ARMOR;
            case FEET -> Outfit.HIDE_FEET_ARMOR;
            default -> 0;
        };
        if ((FashionForge.mask(player) & bit)!=0) ci.cancel();
    }
}
