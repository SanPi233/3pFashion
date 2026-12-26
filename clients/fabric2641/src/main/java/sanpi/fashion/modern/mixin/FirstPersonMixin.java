package sanpi.fashion.modern.mixin;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.FirstPersonHandsAndItemsRenderer;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.state.level.FirstPersonHandsAndItemsRenderState;
import net.minecraft.client.renderer.state.level.PlayerRenderState;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import sanpi.fashion.modern.FashionFabric;

@Mixin(FirstPersonHandsAndItemsRenderer.class)
abstract class FirstPersonMixin {
    @Inject(method="submitPlayerHand",at=@At("HEAD"),cancellable=true)
    private void threep$sleeve(PoseStack pose, SubmitNodeCollector collector, int light,
            net.minecraft.world.entity.HumanoidArm arm, PlayerRenderState player, CallbackInfo ci) {
        if (FashionFabric.sleeve(player,arm,pose,collector,light)) ci.cancel();
    }

    @Inject(method="submitArmWithItem",at=@At("HEAD"),cancellable=true)
    private void threep$present(PlayerRenderState player, FirstPersonHandsAndItemsRenderState hands,
            float partial, float pitch, InteractionHand hand, float swing, ItemStack stack, float equip,
            PoseStack pose, SubmitNodeCollector collector, int light, CallbackInfo ci) {
        if (FashionFabric.firstPerson(player,hands,hand,swing,stack,equip,pose,collector,light)) ci.cancel();
    }
}
