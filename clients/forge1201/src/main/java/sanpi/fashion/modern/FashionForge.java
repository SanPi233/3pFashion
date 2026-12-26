package sanpi.fashion.modern;

import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.vertex.PoseStack;
import io.netty.buffer.Unpooled;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.*;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.entity.player.PlayerRenderer;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.protocol.game.ServerboundCustomPayloadPacket;
import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.EntityRenderersEvent;
import net.minecraftforge.client.event.ContainerScreenEvent;
import net.minecraftforge.client.event.RenderLivingEvent;
import net.minecraftforge.client.event.RenderHandEvent;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.UseAnim;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.javafmlmod.FMLJavaModLoadingContext;
import net.minecraftforge.fml.loading.FMLEnvironment;
import net.minecraftforge.network.NetworkDirection;
import net.minecraftforge.network.NetworkEvent;
import net.minecraftforge.network.NetworkRegistry;

@Mod("threepfashion")
public final class FashionForge {
    public FashionForge() {
        if (FMLEnvironment.dist==Dist.CLIENT) Client.install();
    }
    public static int mask(net.minecraft.world.entity.LivingEntity who) {
        return who instanceof AbstractClientPlayer && !who.isSpectator() && !who.isInvisible()
                ? Client.session.visualMask(who.getUUID(),who.getMainArm()==HumanoidArm.LEFT) : 0;
    }
    public static NpcPerformance.Aim aim(AbstractClientPlayer who, float partial, float body, float head, float pitch) {
        var viewer = Minecraft.getInstance().player;
        if (viewer==null || viewer==who || who.isInvisible() || who.isSpectator()) return null;
        NpcPerformance.Frame action = Client.session.action(who.getUUID(),partial);
        if (action==null || action.turn()==0) return null;
        var offset = viewer.getEyePosition(partial).subtract(who.getEyePosition(partial));
        return action.aim(offset.x, offset.y, offset.z, body, head, pitch);
    }

    private static void sleeve(net.minecraftforge.client.event.RenderArmEvent event) {
        var player = event.getPlayer();
        if (!Client.session.ready() || player.isSpectator() || player.isInvisible()) return;
        float time = (player.tickCount + Minecraft.getInstance().getFrameTime())/20F;
        if (HandPose.sleeve(Client.session,player.getUUID(),event.getArm()==HumanoidArm.LEFT,
                "slim".equals(player.getModelName()),time,(model,hash,part,local) ->
                draw(event.getPoseStack(),event.getMultiBufferSource(),event.getPackedLight(),model,hash,part,local)))
            event.setCanceled(true);
    }

    private static void firstPerson(RenderHandEvent event) {
        var player = Minecraft.getInstance().player;
        if (!Client.session.ready() || player==null || player.isSpectator() || player.isScoping()) return;
        var stack = event.getItemStack();
        if (stack.is(Items.FILLED_MAP) || player.getMainHandItem().is(Items.FILLED_MAP)) return;
        boolean off = event.getHand()==InteractionHand.OFF_HAND;
        boolean left = off != (player.getMainArm()==HumanoidArm.LEFT);
        var tag = stack.getTag();
        var skin = Client.session.held(player.getUUID(),off,tag==null ? "" : tag.getString("skin"),!stack.isEmpty());
        if (Client.session.hideItem(player.getUUID(),left,skin)) {
            if (!stack.isEmpty()) event.setCanceled(true);
            return;
        }
        Outfit model = Client.session.get(skin);
        if (model==null || model.grip==null) return;
        boolean active = player.isUsingItem() && event.getHand()==player.getUsedItemHand();
        boolean block = active && stack.getUseAnimation()==UseAnim.BLOCK;
        int ticks = active && (stack.getUseAnimation()==UseAnim.BOW || stack.getUseAnimation()==UseAnim.CROSSBOW)
                ? player.getTicksUsingItem() : 0;
        var view = model.grip.first(left,event.getSwingProgress(),event.getEquipProgress(),ticks,block);
        float time = (player.tickCount+event.getPartialTick())/20F;
        boolean drew = false;
        for (var part : model.batches) {
            if (part.bowFrame()!=0 && part.bowFrame()!=HandPose.bowFrame(ticks)) continue;
            var local = new org.joml.Matrix4f(view).mul(HandPose.assembled(part,time));
            drew |= draw(event.getPoseStack(),event.getMultiBufferSource(),event.getPackedLight(),
                    model,skin.hash(),part,local);
        }
        if (drew) event.setCanceled(true);
    }

    private static boolean draw(PoseStack matrices, MultiBufferSource buffers, int light, Outfit model,
                                String hash, Outfit.Batch part, org.joml.Matrix4f local) {
        if (local!=null && !HandPose.valid(local)) return false;
        ResourceLocation id = Client.texture(hash,model,part.texture());
        if (id==null) return false;
        matrices.pushPose();
        try {
            if (local!=null) {
                matrices.mulPoseMatrix(local);
                float scale = (float)Math.cbrt(Math.abs(local.determinant3x3()));
                matrices.last().normal().mul(local.normal(new org.joml.Matrix3f()).scale(scale));
            }
            var pose = matrices.last();
            var consumer = buffers.getBuffer(RenderType.entityTranslucent(id));
            float[] data = part.vertices();
            for (int n=0; n<data.length; n+=Outfit.STRIDE) {
                int c = Float.floatToRawIntBits(data[n+8]);
                consumer.vertex(pose.pose(),data[n],data[n+1],data[n+2])
                        .color((c>>16)&255,(c>>8)&255,c&255,c>>>24).uv(data[n+3],data[n+4])
                        .overlayCoords(OverlayTexture.NO_OVERLAY).uv2(data[n+9]==0 ? light : 0xf000f0)
                        .normal(pose.normal(),data[n+5],data[n+6],data[n+7]).endVertex();
            }
            return true;
        } finally { matrices.popPose(); }
    }

    static final class Client {
        private static final ResourceLocation CHANNEL = new ResourceLocation("threep","fashion");
        private static final Map<String,Map<Integer,ResourceLocation>> textures = new HashMap<>();
        static final FashionSession session = new FashionSession(Client::send, Client::release);

        static void install() {
            NetworkRegistry.newEventChannel(CHANNEL,()->"3",version->true,version->true).addListener(Client::packet);
            MinecraftForge.EVENT_BUS.addListener(Client::tick);
            MinecraftForge.EVENT_BUS.addListener(Client::chest);
            MinecraftForge.EVENT_BUS.addListener(EventPriority.LOWEST,FashionForge::firstPerson);
            MinecraftForge.EVENT_BUS.addListener(EventPriority.LOWEST,FashionForge::sleeve);
            MinecraftForge.EVENT_BUS.addListener(EventPriority.LOWEST,Client::beforeModel);
            MinecraftForge.EVENT_BUS.addListener(EventPriority.HIGHEST,Client::afterModel);
            FMLJavaModLoadingContext.get().getModEventBus().addListener(Client::layers);
        }
        private static final Map<PlayerModel<?>,Integer> hidden = new IdentityHashMap<>();
        private static void restore(PlayerModel<?> model) {
            Integer mask=hidden.remove(model);
            if (mask!=null) change(model,mask,false);
        }
        private static void beforeModel(RenderLivingEvent.Pre<?,?> event) {
            if (!(event.getRenderer().getModel() instanceof PlayerModel<?> model)) return;
            restore(model);
            int mask=FashionForge.mask(event.getEntity());
            if ((mask&4095)!=0) hidden.put(model,change(model,mask,true));
        }
        private static void afterModel(RenderLivingEvent.Post<?,?> event) {
            if (event.getRenderer().getModel() instanceof PlayerModel<?> model) restore(model);
        }
        private static int change(PlayerModel<?> m, int mask, boolean hide) {
            return BodyMask.change(mask,hide,m.head,m.body,m.leftArm,m.rightArm,m.leftLeg,m.rightLeg,
                    m.hat,m.jacket,m.leftSleeve,m.rightSleeve,m.leftPants,m.rightPants);
        }
        private static void chest(ContainerScreenEvent.Render.Foreground event) {
            var screen = event.getContainerScreen();
            if (!session.ready() || !(screen.getMenu() instanceof ChestMenu menu)) return;
            int height=114+18*menu.getRowCount(), left=(screen.width-176)/2, top=(screen.height-height)/2;
            var g = event.getGuiGraphics();
            var icons = new ChestIcons(new ChestIcons.View() {
                public void fill(int x1,int y1,int x2,int y2,int color) { g.fill(x1,y1,x2,y2,color); }
                public void draw(FashionSession.Skin skin,Outfit model,int x,int y,int size) {
                    ResourceLocation id=texture(skin.hash(),model,-1);
                    if (id!=null) g.blit(id,x,y,0F,0F,size,size,size,size);
                }
            },session,event.getMouseX()-left,event.getMouseY()-top,left,height);
            g.pose().pushPose();
            try {
                g.flush();
                g.pose().translate(0,0,320);
                for (var slot : menu.slots) {
                    var stack = slot.getItem();
                    var tag = stack.getTag();
                    if (!stack.isEmpty() && tag!=null) icons.slot(slot.x,slot.y,tag.getString("skin"),stack.getCount());
                }
                icons.tooltip();
            } finally { g.pose().popPose(); }
        }
        private static void layers(EntityRenderersEvent.AddLayers event) {
            for (String name : event.getSkins()) {
                PlayerRenderer renderer = event.getSkin(name);
                if (renderer != null) renderer.addLayer(new FashionLayer(renderer));
            }
        }
        private static void tick(TickEvent.ClientTickEvent event) {
            if (event.phase!=TickEvent.Phase.END) return;
            Minecraft mc = Minecraft.getInstance();
            session.tick(mc.player == null ? null : mc.getConnection());
        }
        private static void packet(NetworkEvent event) {
            FriendlyByteBuf payload = event.getPayload();
            if (payload == null) return;
            NetworkEvent.Context context = event.getSource().get();
            if (context.getDirection()!=NetworkDirection.PLAY_TO_CLIENT) return;
            context.setPacketHandled(true);
            if (payload.readableBytes() > 32767) return;
            byte[] bytes = new byte[payload.readableBytes()];
            payload.readBytes(bytes);
            context.enqueueWork(()->session.accept(bytes));
        }
        private static void send(byte[] bytes) {
            var connection = Minecraft.getInstance().getConnection();
            if (connection==null) return;
            if (bytes[0]==0) {
                byte[] name = CHANNEL.toString().getBytes(StandardCharsets.UTF_8);
                connection.send(new ServerboundCustomPayloadPacket(new ResourceLocation("minecraft","register"),
                        new FriendlyByteBuf(Unpooled.wrappedBuffer(name))));
            }
            connection.send(new ServerboundCustomPayloadPacket(CHANNEL,new FriendlyByteBuf(Unpooled.wrappedBuffer(bytes))));
        }
        private static void release(String hash) {
            var old = textures.remove(hash);
            if (old != null) for (ResourceLocation name : old.values()) Minecraft.getInstance().getTextureManager().release(name);
        }
        static ResourceLocation texture(String hash, Outfit model, int layer) {
            return textures.computeIfAbsent(hash,k->new HashMap<>()).computeIfAbsent(layer,k->{
                ResourceLocation id = new ResourceLocation("threepfashion","models/"+hash+"/"+layer);
                try {
                    var texture = new DynamicTexture(NativeImage.read(model.image(layer)));
                    Minecraft.getInstance().getTextureManager().register(id,texture);
                    return id;
                } catch (IOException ex) { return null; }
            });
        }
    }

    static final class FashionLayer extends RenderLayer<AbstractClientPlayer,PlayerModel<AbstractClientPlayer>> {
        FashionLayer(PlayerRenderer parent) { super(parent); }
        @Override public void render(PoseStack matrices,MultiBufferSource buffers,int light,AbstractClientPlayer who,
                                     float swing,float speed,float partial,float ticks,float yaw,float pitch) {
            if (who.isInvisible() || who.isSpectator()) return;
            var m = getParentModel();
            var action = Client.session.action(who.getUUID(),partial);
            String motion = HandPose.motion(who.isShiftKeyDown(),who.isSprinting(),speed>.08F);
            float time = ticks/20F;
            for (var worn : Client.session.worn(who.getUUID())) {
                Outfit model = Client.session.get(worn.skin());
                if (model == null) continue;
                boolean off = worn.slot().equals("off-hand");
                boolean left = off != (who.getMainArm()==HumanoidArm.LEFT);
                boolean weapon = Client.session.weapon(worn) && model.grip!=null;
                int use = who.isUsingItem() && off==(who.getUsedItemHand()==InteractionHand.OFF_HAND)
                        ? who.getTicksUsingItem() : 0;
                int bow = HandPose.bowFrame(use);
                var overlay = action==null ? null : action.forSkin(worn.skin().hash());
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
                                : part.transform().pose(time,motion,overlay);
                        draw(matrices,buffers,light,model,worn.skin().hash(),part,local);
                    } finally { matrices.popPose(); }
                }
            }
        }
    }
}
