package sanpi.fashion.modern.mixin;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.layers.PlayerItemInHandLayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ItemDisplayContext;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import sanpi.fashion.modern.FashionForge;
import sanpi.fashion.modern.Outfit;

@Mixin(PlayerItemInHandLayer.class)
abstract class HandMixin {
    // Official name for dev and the 1.20.1 SRG name for a packaged Forge installation.
    @Inject(method={"renderArmWithItem","m_117184_"}, at=@At("HEAD"), cancellable=true, remap=false)
    private void threep$hide(LivingEntity player, ItemStack stack, ItemDisplayContext context, HumanoidArm arm,
                             PoseStack pose, MultiBufferSource buffers, int light, CallbackInfo ci) {
        int bit=arm==HumanoidArm.LEFT ? Outfit.HIDE_LEFT : Outfit.HIDE_RIGHT;
        if ((FashionForge.mask(player) & bit)!=0) ci.cancel();
    }
}
