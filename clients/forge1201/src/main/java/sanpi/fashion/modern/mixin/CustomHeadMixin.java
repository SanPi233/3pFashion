package sanpi.fashion.modern.mixin;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.layers.CustomHeadLayer;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import sanpi.fashion.modern.FashionForge;
import sanpi.fashion.modern.Outfit;

@Mixin(CustomHeadLayer.class)
abstract class CustomHeadMixin {
    // Official name for dev and the 1.20.1 SRG name for a packaged Forge installation.
    @Inject(method={"render(Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;ILnet/minecraft/world/entity/LivingEntity;FFFFFF)V",
            "m_6494_(Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;ILnet/minecraft/world/entity/LivingEntity;FFFFFF)V"}, at=@At("HEAD"), cancellable=true, remap=false)
    private void threep$hide(PoseStack pose, MultiBufferSource buffers, int light, LivingEntity player,
                             float swing, float speed, float partial, float age, float yaw, float pitch, CallbackInfo ci) {
        if ((FashionForge.mask(player) & Outfit.HIDE_HEAD_ARMOR)!=0) ci.cancel();
    }
}
