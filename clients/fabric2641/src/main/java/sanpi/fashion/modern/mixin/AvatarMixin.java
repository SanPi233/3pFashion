package sanpi.fashion.modern.mixin;

import net.fabricmc.fabric.api.client.rendering.v1.FabricRenderState;
import net.minecraft.client.renderer.entity.player.AvatarRenderer;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.world.entity.Avatar;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import sanpi.fashion.modern.FashionFabric;
import static sanpi.fashion.modern.Outfit.*;

/** Apply cosmetic visibility to the extracted frame only. Never touch a player's inventory. */
@Mixin(AvatarRenderer.class)
abstract class AvatarMixin {
    @Inject(method="extractRenderState(Lnet/minecraft/world/entity/Avatar;Lnet/minecraft/client/renderer/entity/state/AvatarRenderState;F)V", at=@At("TAIL"))
    private void threep$extract(Avatar player, AvatarRenderState state, float delta, CallbackInfo ci) {
        int mask = FashionFabric.extract(player,state,delta);
        ((FabricRenderState)(Object)state).setData(FashionFabric.MASK,mask);
        if (mask==0) return;
        if ((mask & HIDE_LEFT)!=0) state.leftHandItemState.clear();
        if ((mask & HIDE_RIGHT)!=0) state.rightHandItemState.clear();
        if ((mask & HIDE_CAPE)!=0) state.showCape=false;
        if ((mask & HIDE_HEAD_ARMOR)!=0) {
            state.headEquipment=ItemStack.EMPTY;
            state.headItem.clear();
            state.wornHeadType=null;
            state.wornHeadProfile=null;
        }
        int chest=state.chestEquipment.is(Items.ELYTRA) ? HIDE_ELYTRA : HIDE_CHEST_ARMOR;
        if ((mask & chest)!=0) state.chestEquipment=ItemStack.EMPTY;
        if ((mask & HIDE_LEGS_ARMOR)!=0) state.legsEquipment=ItemStack.EMPTY;
        if ((mask & HIDE_FEET_ARMOR)!=0) state.feetEquipment=ItemStack.EMPTY;
    }
}
