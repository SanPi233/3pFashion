package sanpi.fashion.modern.mixin;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.entity.player.PlayerRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import sanpi.fashion.modern.FashionForge;

/** Apply a viewer-local delta inside the renderer's own push/pop, before vanilla's 180 - yaw. */
@Mixin(PlayerRenderer.class)
abstract class NpcBodyMixin {
    @Inject(method={
            "setupRotations(Lnet/minecraft/client/player/AbstractClientPlayer;Lcom/mojang/blaze3d/vertex/PoseStack;FFF)V",
            "m_7523_(Lnet/minecraft/client/player/AbstractClientPlayer;Lcom/mojang/blaze3d/vertex/PoseStack;FFF)V"
    }, at=@At("HEAD"),remap=false)
    private void threep$body(AbstractClientPlayer actor, PoseStack pose, float age, float body, float partial, CallbackInfo ci) {
        var aim = FashionForge.aim(actor,partial,body,0,0);
        if (aim!=null) pose.mulPose(Axis.YP.rotationDegrees(body-aim.body()));
    }
}
