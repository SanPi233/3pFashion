package sanpi.fashion.modern.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.fabricmc.fabric.api.client.rendering.v1.FabricRenderState;
import net.minecraft.client.model.Model;
import net.minecraft.client.model.player.PlayerModel;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.client.renderer.feature.ModelFeatureRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import sanpi.fashion.modern.BodyMask;
import sanpi.fashion.modern.FashionFabric;

/** The 26.x renderer defers drawing. Use the submitted state, then restore this shared model. */
@Mixin(ModelFeatureRenderer.class)
abstract class PlayerModelMixin {
    @WrapOperation(method="prepareModel", at=@At(value="INVOKE",
            target="Lnet/minecraft/client/model/Model;renderToBuffer(Lcom/mojang/blaze3d/vertex/PoseStack;Lcom/mojang/blaze3d/vertex/VertexConsumer;III)V"))
    private void threep$render(Model<?> model, PoseStack pose, VertexConsumer consumer, int light, int overlay, int tint,
                               Operation<Void> original, ModelFeatureRenderer.Submit<?> submit) {
        if (model instanceof PlayerModel m && submit.state() instanceof AvatarRenderState state) {
            int mask=((FabricRenderState)(Object)state).getDataOrDefault(FashionFabric.MASK,0);
            if ((mask & 4095)!=0) {
                int changed=BodyMask.change(mask,true,m.head,m.body,m.leftArm,m.rightArm,m.leftLeg,m.rightLeg,
                        m.hat,m.jacket,m.leftSleeve,m.rightSleeve,m.leftPants,m.rightPants);
                try { original.call(model,pose,consumer,light,overlay,tint); }
                finally {
                    BodyMask.change(changed,false,m.head,m.body,m.leftArm,m.rightArm,m.leftLeg,m.rightLeg,
                            m.hat,m.jacket,m.leftSleeve,m.rightSleeve,m.leftPants,m.rightPants);
                }
                return;
            }
        }
        original.call(model,pose,consumer,light,overlay,tint);
    }
}
