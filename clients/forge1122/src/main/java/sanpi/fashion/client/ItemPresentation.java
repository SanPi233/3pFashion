package sanpi.fashion.client;
import net.minecraft.block.state.IBlockState;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.block.model.*;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.renderer.tileentity.TileEntityItemStackRenderer;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.item.*;
import net.minecraft.util.EnumFacing;
import net.minecraft.world.World;
import net.minecraftforge.client.event.ModelBakeEvent;
import net.minecraftforge.client.event.RenderTooltipEvent;
import net.minecraftforge.fml.common.eventhandler.EventPriority;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import java.util.*;

final class ItemPresentation {
    private final FashionClient client;
    final PreviewRenderer preview=new PreviewRenderer();
    private IBakedModel paper;
    private ItemCameraTransforms.TransformType itemContext=ItemCameraTransforms.TransformType.GUI;
    int handRenders,groundRenders;
    ItemPresentation(FashionClient c){client=c;}
    @SubscribeEvent(priority=EventPriority.LOWEST) public void bake(ModelBakeEvent event){
        preview.clear();paper=event.getModelRegistry().getObject(new ModelResourceLocation("minecraft:paper","inventory"));
        for(ModelResourceLocation key:new ArrayList<>(event.getModelRegistry().getKeys())){
            IBakedModel model=event.getModelRegistry().getObject(key);if(model!=null&&!(model instanceof Wrapped))event.getModelRegistry().putObject(key,new Wrapped(model));
        }
        FashionClient.LOG.info("Fashion item model wrappers installed");
    }
    void installItemRenderers(){for(Item item:Item.REGISTRY){TileEntityItemStackRenderer original=item.getTileEntityItemStackRenderer();if(!(original instanceof ItemRenderer))item.setTileEntityItemStackRenderer(new ItemRenderer(original));}}
    private class Wrapped implements IBakedModel {
        final IBakedModel original;final ItemOverrideList overrides;
        Wrapped(IBakedModel original){this.original=original;overrides=new ItemOverrideList(Collections.emptyList()){
            @Override public IBakedModel handleItemState(IBakedModel base,ItemStack stack,World world,EntityLivingBase entity){
                FashionClient.Attachment a=client.forItem(stack);if(a!=null&&client.models.containsKey(a.hash))return new IconModel(paper==null?original:paper,original,stack);
                return original.getOverrides().handleItemState(original,stack,world,entity);
            }
        };}
        public List<BakedQuad> getQuads(IBlockState s,EnumFacing f,long seed){return original.getQuads(s,f,seed);}
        public boolean isAmbientOcclusion(){return original.isAmbientOcclusion();}public boolean isGui3d(){return original.isGui3d();}public boolean isBuiltInRenderer(){return original.isBuiltInRenderer();}
        public TextureAtlasSprite getParticleTexture(){return original.getParticleTexture();}public ItemCameraTransforms getItemCameraTransforms(){return original.getItemCameraTransforms();}public ItemOverrideList getOverrides(){return overrides;}
        public org.apache.commons.lang3.tuple.Pair<? extends IBakedModel,javax.vecmath.Matrix4f> handlePerspective(ItemCameraTransforms.TransformType type){org.apache.commons.lang3.tuple.Pair<? extends IBakedModel,javax.vecmath.Matrix4f> perspective=original.handlePerspective(type);return org.apache.commons.lang3.tuple.Pair.of(this,perspective.getRight());}
    }
    private final class IconModel implements IBakedModel {
        final IBakedModel base,original;final ItemStack stack;IconModel(IBakedModel b,IBakedModel original,ItemStack stack){base=b;this.original=original;this.stack=stack;}
        public List<BakedQuad> getQuads(IBlockState state,EnumFacing f,long seed){return Collections.emptyList();}
        public boolean isAmbientOcclusion(){return false;}public boolean isGui3d(){return true;}public boolean isBuiltInRenderer(){return true;}
        public TextureAtlasSprite getParticleTexture(){return base.getParticleTexture();}public ItemCameraTransforms getItemCameraTransforms(){return base.getItemCameraTransforms();}public ItemOverrideList getOverrides(){return ItemOverrideList.NONE;}
        public org.apache.commons.lang3.tuple.Pair<? extends IBakedModel,javax.vecmath.Matrix4f> handlePerspective(ItemCameraTransforms.TransformType type){
            itemContext=type;boolean gui=type==ItemCameraTransforms.TransformType.GUI;
            boolean dropped=type==ItemCameraTransforms.TransformType.GROUND;
            boolean enabled=gui?client.options.icons:dropped?client.options.ground:client.options.held;
            if(!enabled){IBakedModel resolved=original.getOverrides().handleItemState(original,stack,Minecraft.getMinecraft().world,Minecraft.getMinecraft().player);return resolved.handlePerspective(type);}
            if(gui)return org.apache.commons.lang3.tuple.Pair.of(this,base.handlePerspective(type).getRight());
            return org.apache.commons.lang3.tuple.Pair.of(this,null);
        }
    }
    private final class ItemRenderer extends TileEntityItemStackRenderer {
        final TileEntityItemStackRenderer original;ItemRenderer(TileEntityItemStackRenderer r){original=r;}
        @Override public void renderByItem(ItemStack stack){draw(stack,0);}
        @Override public void renderByItem(ItemStack stack,float partial){draw(stack,partial);}
        void draw(ItemStack stack,float partial){
            FashionClient.Attachment a=client.forItem(stack);Renderable model=a==null?null:client.models.get(a.hash);
            if(model==null){original.renderByItem(stack);return;}
            try(RenderState state=new RenderState()){
                GlStateManager.disableLighting();GlStateManager.disableCull();GlStateManager.enableBlend();GlStateManager.tryBlendFuncSeparate(770,771,1,0);GlStateManager.enableAlpha();GlStateManager.alphaFunc(516,.005F);
                if(itemContext==ItemCameraTransforms.TransformType.GUI){int texture=preview.icon(a.hash,model);PreviewRenderer.quad(texture,0,0,1,1,.5F);}
                else {String context=itemContext==ItemCameraTransforms.TransformType.GROUND?"ground":"hand";if(context.equals("ground"))groundRenders++;else handRenders++;PreviewBounds bounds=model.previewBounds();float span=bounds.rotationSpan();float scale=client.options.value(a.name,context,"scale",context.equals("hand")?.45F:.5F)/span;
                    boolean left=itemContext==ItemCameraTransforms.TransformType.FIRST_PERSON_LEFT_HAND||itemContext==ItemCameraTransforms.TransformType.THIRD_PERSON_LEFT_HAND;
                    GlStateManager.pushMatrix();try{
                        GlStateManager.translate(.5+client.options.value(a.name,context,"x",0),.5+client.options.value(a.name,context,"y",context.equals("hand")?.2F:0),.5+client.options.value(a.name,context,"z",0));
                        GlStateManager.rotate(client.options.value(a.name,context,"roll",0),0,0,1);GlStateManager.rotate(client.options.value(a.name,context,"pitch",0),1,0,0);GlStateManager.rotate(180+(left?-1:1)*client.options.value(a.name,context,"yaw",context.equals("hand")?25:0),0,1,0);
                        GlStateManager.scale(-scale,-scale,scale);GlStateManager.translate(-bounds.x(),-bounds.y(),-bounds.z());model.renderPreview();
                    }finally{GlStateManager.popMatrix();}
                }
            }
        }
    }
    private static int width(int screen){return Math.min(112,Math.max(60,screen/4));}
    @SubscribeEvent(priority=EventPriority.LOWEST) public void position(RenderTooltipEvent.Pre event){
        if(!client.options.tooltip)return;
        client.prioritize(event.getStack());
        if(client.itemModel(event.getStack())==null)return;
        int panel=width(event.getScreenWidth()),max=Math.max(40,event.getScreenWidth()-panel-28),text=0;
        for(String line:event.getLines())text=Math.max(text,event.getFontRenderer().getStringWidth(line));text=Math.min(text,max);
        event.setMaxWidth(event.getMaxWidth()>0?Math.min(event.getMaxWidth(),max):max);
        int x=event.getX()+12;if(x+text>event.getScreenWidth()-4)x=event.getX()-16-text;
        x=Math.max(panel+12,Math.min(x,event.getScreenWidth()-text-6));event.setX(x-12);
    }
    @SubscribeEvent public void tooltip(RenderTooltipEvent.PostText event){
        if(!client.options.tooltip)return;
        Renderable model=client.itemModel(event.getStack());if(model==null)return;
        net.minecraft.client.gui.ScaledResolution screen=new net.minecraft.client.gui.ScaledResolution(Minecraft.getMinecraft());
        int w=width(screen.getScaledWidth()),h=Math.min(148,screen.getScaledHeight()-8),left=event.getX()-w-9,top=Math.max(4,Math.min(event.getY()-4,screen.getScaledHeight()-h-4));
        try(RenderState state=new RenderState()){
            GlStateManager.pushMatrix();try{GlStateManager.translate(0,0,450);GlStateManager.disableDepth();GlStateManager.disableLighting();GlStateManager.enableBlend();GlStateManager.tryBlendFuncSeparate(770,771,1,0);
                Gui.drawRect(left-1,top-1,left+w+1,top+h+1,0xF020102C);Gui.drawRect(left,top,left+w,top+h,0xF0100010);
                int texture=preview.turntable(model,w,h);GlStateManager.disableDepth();GlStateManager.enableBlend();PreviewRenderer.quad(texture,left,top+h,w,-h,0);
            }finally{GlStateManager.popMatrix();}
        }
    }
}
