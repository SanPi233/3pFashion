package sanpi.fashion.modern.mixin;

import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import sanpi.fashion.modern.FashionForge;

/** Vanilla computes fresh head angles for every draw. Never write to the underlying NPC. */
@Mixin(PlayerModel.class)
abstract class NpcHeadMixin {
    @Inject(method={
            "setupAnim(Lnet/minecraft/world/entity/LivingEntity;FFFFF)V",
            "m_6973_(Lnet/minecraft/world/entity/LivingEntity;FFFFF)V"
    }, at=@At("TAIL"),remap=false)
    private void threep$look(LivingEntity entity, float step, float speed, float age, float yaw, float pitch, CallbackInfo ci) {
        if (!(entity instanceof AbstractClientPlayer actor)) return;
        float partial = Mth.clamp(age-actor.tickCount,0,1);
        float body = Mth.rotLerp(partial,actor.yBodyRotO,actor.yBodyRot);
        var model = (PlayerModel<?>)(Object)this;
        var aim = FashionForge.aim(actor,partial,body,(float)Math.toDegrees(model.head.yRot),
                (float)Math.toDegrees(model.head.xRot));
        if (aim==null) return;
        model.head.yRot = (float)Math.toRadians(aim.head());
        model.head.xRot = (float)Math.toRadians(aim.pitch());
        model.hat.copyFrom(model.head);
    }
}
