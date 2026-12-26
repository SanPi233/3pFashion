package sanpi.fashion.modern;

import com.mojang.blaze3d.vertex.PoseStack;
import java.util.*;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.rendering.v1.LivingEntityRenderLayerRegistrationCallback;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.GuiPipeline;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.ContainerScreen;
import net.minecraft.core.component.DataComponents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.player.PlayerModel;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.entity.player.AvatarRenderer;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.texture.Base64TextureProvider2d;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;
import net.fabricmc.fabric.api.client.rendering.v1.FabricRenderState;
import net.fabricmc.fabric.api.client.rendering.v1.RenderStateDataKey;
import net.minecraft.client.renderer.state.level.FirstPersonHandsAndItemsRenderState;
import net.minecraft.client.renderer.state.level.PlayerRenderState;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Avatar;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ItemUseAnimation;

public final class FashionFabric implements ClientModInitializer {
    private static final Identifier CHANNEL = Identifier.fromNamespaceAndPath("threep","fashion");
    private static final Map<String,Map<Integer,Identifier>> textures = new HashMap<>();
    static final FashionSession session = new FashionSession(FashionFabric::send, FashionFabric::release);
    public static final net.fabricmc.fabric.api.client.rendering.v1.RenderStateDataKey<Integer> MASK =
            net.fabricmc.fabric.api.client.rendering.v1.RenderStateDataKey.create(() -> "threepfashion:mask");
    private record Actor(List<FashionSession.Worn> clothes, NpcPerformance.Frame action, String motion,
                         int useTicks) {}
    private static final RenderStateDataKey<Actor> ACTOR = RenderStateDataKey.create(() -> "threepfashion:actor");

    /** Capture a coherent actor frame on extraction, including a local-only turn towards this viewer. */
    public static int extract(Avatar who, AvatarRenderState state, float partial) {
        FabricRenderState data = (FabricRenderState)(Object)state;
        if (state.isInvisible || state.isSpectator || session.worn(who.getUUID()).isEmpty()) {
            data.setData(ACTOR,null);
            return 0;
        }
        var action = session.action(who.getUUID(),partial);
        if (action!=null && action.turn()>0) {
            var viewer = Minecraft.getInstance().player;
            if (viewer!=null && viewer!=who) {
                var offset = viewer.getEyePosition(partial).subtract(who.getEyePosition(partial));
                var aim = action.aim(offset.x,offset.y,offset.z,state.bodyRot,state.yRot,state.xRot);
                state.bodyRot = aim.body();
                state.yRot = aim.head();
                state.xRot = aim.pitch();
            }
        }
        String motion = HandPose.motion(state.isCrouching,who.isSprinting(),state.walkAnimationSpeed>.08F);
        data.setData(ACTOR,new Actor(session.worn(who.getUUID()),action,motion,who.getTicksUsingItem()));
        return session.visualMask(who.getUUID(),state.mainArm==HumanoidArm.LEFT);
    }

    public static boolean sleeve(PlayerRenderState owner, HumanoidArm arm, PoseStack pose, SubmitNodeCollector collector, int light) {
        var state = owner.avatarRenderState;
        var player = Minecraft.getInstance().player;
        if (!session.ready() || state==null || player==null || state.isInvisible || state.isSpectator) return false;
        boolean slim = state.skin.model()==net.minecraft.world.entity.player.PlayerModelType.SLIM;
        return HandPose.sleeve(session,player.getUUID(),arm==HumanoidArm.LEFT,slim,state.ageInTicks/20F,
                (model,hash,part,local)->draw(pose,collector,light,model,hash,part,local));
    }

    public static boolean firstPerson(PlayerRenderState owner, FirstPersonHandsAndItemsRenderState hands,
            InteractionHand hand, float swing, ItemStack stack, float equip,
            PoseStack matrices, SubmitNodeCollector collector, int light) {
        var state = owner.avatarRenderState;
        var player = Minecraft.getInstance().player;
        if (!session.ready() || player==null || state==null || state.isSpectator || hands.isScoping
                || hands.hasMainHandMapData || stack.is(Items.FILLED_MAP)) return false;
        boolean off = hand==InteractionHand.OFF_HAND;
        boolean left = off != (state.mainArm==HumanoidArm.LEFT);
        UUID id = player.getUUID();
        var tag = stack.get(DataComponents.CUSTOM_DATA);
        var skin = session.held(id,off,tag==null ? "" : tag.copyTag().getStringOr("skin",""),!stack.isEmpty());
        if (session.hideItem(id,left,skin)) return !stack.isEmpty();
        Outfit model = session.get(skin);
        if (model==null || model.grip==null) return false;
        boolean active = state.isUsingItem && hand==state.useItemHand;
        boolean block = active && stack.getUseAnimation()==ItemUseAnimation.BLOCK;
        int ticks = active && (stack.getUseAnimation()==ItemUseAnimation.BOW || stack.getUseAnimation()==ItemUseAnimation.CROSSBOW)
                ? Math.max(0,(off ? hands.offHandUseDuration : hands.mainHandUseDuration)-hands.useItemRemainingTicks) : 0;
        var view = model.grip.first(left,swing,equip,ticks,block);
        boolean drew = false;
        for (var part : model.batches) {
            if (part.bowFrame()!=0 && part.bowFrame()!=HandPose.bowFrame(ticks)) continue;
            var local = new org.joml.Matrix4f(view).mul(HandPose.assembled(part,state.ageInTicks/20F));
            drew |= draw(matrices,collector,light,model,skin.hash(),part,local);
        }
        return drew;
    }

    private static boolean draw(PoseStack matrices, SubmitNodeCollector collector, int light, Outfit model,
                                String hash, Outfit.Batch part, org.joml.Matrix4f local) {
        if (local!=null && !HandPose.valid(local)) return false;
        Identifier image = texture(hash,model,part.texture());
        matrices.pushPose();
        try {
            if (local!=null) matrices.mulPose(local);
            float[] data = part.vertices();
            collector.submitCustomGeometry(matrices,RenderTypes.entityTranslucent(image),(pose,consumer)->{
                for (int n=0; n<data.length; n+=Outfit.STRIDE) {
                    consumer.addVertex(pose,data[n],data[n+1],data[n+2])
                            .setColor(Float.floatToRawIntBits(data[n+8])).setUv(data[n+3],data[n+4])
                            .setOverlay(OverlayTexture.NO_OVERLAY).setLight(data[n+9]==0 ? light : 0xf000f0)
                            .setNormal(pose,data[n+5],data[n+6],data[n+7]);
                }
            });
            return true;
        } finally { matrices.popPose(); }
    }

    private record Packet(byte[] bytes) implements CustomPacketPayload {
        static final Type<Packet> TYPE = new Type<>(CHANNEL);
        static final StreamCodec<RegistryFriendlyByteBuf,Packet> CODEC = StreamCodec.of(
                (buffer,packet) -> buffer.writeBytes(packet.bytes),
                buffer -> {
                    int size = buffer.readableBytes();
                    if (size > 32767) {
                        buffer.skipBytes(size);
                        return new Packet(new byte[0]);
                    }
                    byte[] bytes = new byte[size];
                    buffer.readBytes(bytes);
                    return new Packet(bytes);
                });
        public Type<Packet> type() { return TYPE; }
    }

    public void onInitializeClient() {
        PayloadTypeRegistry.clientboundPlay().register(Packet.TYPE,Packet.CODEC);
        PayloadTypeRegistry.serverboundPlay().register(Packet.TYPE,Packet.CODEC);
        ClientPlayNetworking.registerGlobalReceiver(Packet.TYPE,(packet,context) -> session.accept(packet.bytes));
        ClientTickEvents.END_CLIENT_TICK.register(FashionFabric::tick);
        ScreenEvents.AFTER_INIT.register((mc,screen,width,height) -> {
            if (screen instanceof ContainerScreen) ScreenEvents.afterForeground(screen).register(FashionFabric::chest);
        });
        LivingEntityRenderLayerRegistrationCallback.EVENT.register((type,renderer,helper,context) -> {
            if (renderer instanceof AvatarRenderer<?> avatar) helper.register(new FashionLayer(avatar));
        });
    }

    private static void chest(Screen screen,GuiGraphicsExtractor g) {
        if (!session.ready() || !(screen instanceof ContainerScreen container)) return;
        var menu = container.getMenu();
        int height=114+18*menu.getRowCount(), left=(screen.width-176)/2, top=(screen.height-height)/2;
        var icons = new ChestIcons(new ChestIcons.View() {
            public void fill(int x1,int y1,int x2,int y2,int color) { g.fill(x1+left,y1+top,x2+left,y2+top,color); }
            public void draw(FashionSession.Skin skin,Outfit model,int x,int y,int size) {
                Identifier id=texture(skin.hash(),model,-1);
                g.blit(GuiPipeline.TEXTURED,id,x+left,y+top,0F,0F,size,size,size,size);
            }
        },session,g.mouseX()-left,g.mouseY()-top,left,height);
        for (var slot : menu.slots) {
            var stack = slot.getItem();
            var tag = stack.get(DataComponents.CUSTOM_DATA);
            if (!stack.isEmpty() && tag!=null)
                icons.slot(slot.x,slot.y,tag.copyTag().getStringOr("skin",""),stack.getCount());
        }
        icons.tooltip();
    }

    private static void tick(Minecraft mc) {
        session.tick(mc.player == null ? null : mc.getConnection());
    }
    private static void send(byte[] bytes) {
        if (Minecraft.getInstance().getConnection() != null && ClientPlayNetworking.canSend(CHANNEL))
            ClientPlayNetworking.send(new Packet(bytes));
    }

    private static void release(String hash) {
        var old = textures.remove(hash);
        if (old != null) for (Identifier name : old.values()) Minecraft.getInstance().getTextureManager().release(name);
    }
    static Identifier texture(String hash, Outfit model, int layer) {
        return textures.computeIfAbsent(hash,k->new HashMap<>()).computeIfAbsent(layer,k->{
            Identifier id = Identifier.fromNamespaceAndPath("threepfashion","models/"+hash+"/"+layer);
            String encoded = Base64.getEncoder().encodeToString(model.image(layer));
            Minecraft.getInstance().getTextureManager().registerProvider(id,new Base64TextureProvider2d(encoded));
            return id;
        });
    }

    static final class FashionLayer extends RenderLayer<AvatarRenderState,PlayerModel> {
        FashionLayer(AvatarRenderer<?> parent) { super(parent); }
        @Override public void submit(PoseStack matrices,SubmitNodeCollector collector,int light,
                                     AvatarRenderState state,float yaw,float pitch) {
            var actor = ((FabricRenderState)(Object)state).getData(ACTOR);
            if (state.isInvisible || state.isSpectator || actor==null) return;
            float time = state.ageInTicks/20F;
            var m = getParentModel();
            for (var worn : actor.clothes()) {
                Outfit model = session.get(worn.skin());
                if (model == null) continue;
                boolean off = worn.slot().equals("off-hand");
                boolean left = off != (state.mainArm==HumanoidArm.LEFT);
                boolean weapon = session.weapon(worn) && model.grip!=null;
                int bow = HandPose.bowFrame(state.isUsingItem && off==(state.useItemHand==InteractionHand.OFF_HAND)
                        ? actor.useTicks() : 0);
                var overlay = actor.action()==null ? null : actor.action().forSkin(worn.skin().hash());
                for (var part : model.batches) {
                    if (part.bowFrame()!=0 && part.bowFrame()!=bow) continue;
                    boolean onArm = weapon && part.transform()!=null;
                    var bone = switch (onArm ? Outfit.Bone.HAND : part.bone()) {
                        case HEAD -> m.head;
                        case BODY -> m.body;
                        case LEFT_ARM -> m.leftArm;
                        case RIGHT_ARM -> m.rightArm;
                        case LEFT_LEG -> m.leftLeg;
                        case RIGHT_LEG -> m.rightLeg;
                        case HAND -> left ? m.leftArm : m.rightArm;
                        case ROOT -> null;
                    };
                    matrices.pushPose();
                    try {
                        if (bone!=null) bone.translateAndRotate(matrices);
                        matrices.scale(.0625F,.0625F,.0625F);
                        var local = part.transform()==null ? null : onArm
                                ? model.grip.onArm(left).mul(HandPose.assembled(part,time))
                                : part.transform().pose(time,actor.motion(),overlay);
                        draw(matrices,collector,light,model,worn.skin().hash(),part,local);
                    } finally { matrices.popPose(); }
                }
            }
        }
    }
}
