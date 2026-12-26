package sanpi.fashion.client;
import sanpi.fashion.model.ArmourModel;
import net.minecraft.client.entity.AbstractClientPlayer;
import net.minecraft.client.model.ModelBiped;
import net.minecraft.client.model.ModelRenderer;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.OpenGlHelper;
import net.minecraft.client.renderer.entity.RenderPlayer;
import org.lwjgl.opengl.GL11;
import java.util.*;

final class AwRenderable implements Renderable {
    private final ArmourModel model;
    private final Map<String,int[]> compiled=new HashMap<>();
    private final PreviewBounds bounds=new PreviewBounds();
    private final net.minecraft.client.model.ModelPlayer neutral=new net.minecraft.client.model.ModelPlayer(0,false);
    private AwRenderable(ArmourModel m){model=m;for(ArmourModel.Part part:m.parts){float[] offset=offset(part.name);for(ArmourModel.Cube c:part.cubes){bounds.add((c.x+offset[0])/16,(c.y+offset[1])/16,c.z/16F);bounds.add((c.x+1+offset[0])/16,(c.y+1+offset[1])/16,(c.z+1)/16F);}}bounds.finish();}
    public PreviewBounds previewBounds(){return bounds;}
    public Set<String> coveredParts(){return sanpi.fashion.model.BodyCoverage.aw(model);}
    public void dispose(){for(int[] lists:compiled.values())org.lwjgl.opengl.GL11.glDeleteLists(lists[0],2);compiled.clear();}
    public void renderPreview(){renderParts(neutral,"main-hand",null);}
    static AwRenderable read(byte[] bytes)throws java.io.IOException{return new AwRenderable(ArmourModel.read(bytes));}
    public Set<String> hiddenParts(){Set<String> result=new HashSet<>();
        String[][] keys={{"overrideModelHead","head"},{"overrideModelChest","body"},{"overrideModelArmLeft","leftArm"},{"overrideModelArmRight","rightArm"},{"overrideModelLegLeft","leftLeg"},{"overrideModelLegRight","rightLeg"},{"hideOverlayHead","headWear"},{"hideOverlayChest","bodyWear"},{"hideOverlayArmLeft","leftArmWear"},{"hideOverlayArmRight","rightArmWear"},{"hideOverlayLegLeft","leftLegWear"},{"hideOverlayLegRight","rightLegWear"}};
        for(String[] key:keys)if(Boolean.TRUE.equals(model.properties.get(key[0])))result.add(key[1]);return result;
    }
    public Set<String> hiddenItems(){Set<String> result=new HashSet<>();if(Boolean.TRUE.equals(model.properties.get("hideRightItem")))result.add("right");if(Boolean.TRUE.equals(model.properties.get("hideLeftItem")))result.add("left");return result;}
    public void render(ModelBiped biped,net.minecraft.entity.EntityLivingBase player,FashionClient.Attachment source,float partial){
        renderParts(biped,source.slot,player);
    }
    private void renderParts(ModelBiped biped,String slot,net.minecraft.entity.EntityLivingBase entity){
        int bowFrame=1;if(entity!=null&&entity.isHandActive()&&entity.getActiveItemStack().getItemUseAction()==net.minecraft.item.EnumAction.BOW){int use=entity.getItemInUseMaxCount();bowFrame=use>=14?3:use>=8?2:1;}
        for(ArmourModel.Part part:model.parts){if(part.name.contains("bow.frame")&&!part.name.endsWith("frame"+bowFrame))continue;GlStateManager.pushMatrix();try{
            attach(biped,part.name,slot);
            GlStateManager.scale(1F/16F,1F/16F,1F/16F);
            int[] lists=compiled.get(part.name);if(lists==null){lists=compile(part);compiled.put(part.name,lists);}
            GlStateManager.disableTexture2D();GlStateManager.disableLighting();
            GlStateManager.color(1,1,1,1);GL11.glCallList(lists[0]);
            float lx=OpenGlHelper.lastBrightnessX,ly=OpenGlHelper.lastBrightnessY;
            OpenGlHelper.setLightmapTextureCoords(OpenGlHelper.lightmapTexUnit,240,240);
            GL11.glCallList(lists[1]);OpenGlHelper.setLightmapTextureCoords(OpenGlHelper.lightmapTexUnit,lx,ly);
        }finally{GlStateManager.enableTexture2D();GlStateManager.enableLighting();GlStateManager.popMatrix();}}
    }
    private static float[] offset(String part){
        if(part.contains("leftArm"))return new float[]{5,2,0};if(part.contains("rightArm"))return new float[]{-5,2,0};
        if(part.contains("leftLeg")||part.contains("leftFoot"))return new float[]{1.9F,12,0};if(part.contains("rightLeg")||part.contains("rightFoot"))return new float[]{-1.9F,12,0};
        if(part.contains("legs.skirt"))return new float[]{0,12,0};
        if(part.matches(".*(sword|bow|shield|pickaxe|axe|hoe|shovel|item\\.).*"))return new float[]{-5,12,0};return new float[3];
    }
    private static void attach(ModelBiped m,String part,String slot){
        ModelRenderer bone;
        if(part.contains("head"))bone=m.bipedHead;
        else if(part.contains("leftArm"))bone=m.bipedLeftArm;
        else if(part.contains("rightArm"))bone=m.bipedRightArm;
        else if(part.contains("legs.skirt")){m.bipedBody.postRender(1F/16F);GlStateManager.translate(0,12F/16F,0);return;}
        else if(part.contains("leftLeg")||part.contains("leftFoot"))bone=m.bipedLeftLeg;
        else if(part.contains("rightLeg")||part.contains("rightFoot"))bone=m.bipedRightLeg;
        else if(part.contains("sword")||part.contains("bow")||part.contains("shield")||part.contains("pickaxe")||part.contains("axe")||part.contains("hoe")||part.contains("shovel")||part.contains("item.")){
            bone=slot.equals("off-hand")?m.bipedLeftArm:m.bipedRightArm;bone.postRender(1F/16F);GlStateManager.translate(0,0.625,0);return;
        }else bone=m.bipedBody;
        bone.postRender(1F/16F);
    }
    private static int[] compile(ArmourModel.Part part){
        int base=GL11.glGenLists(2);int[] lists={base,base+1};Set<Long> opaque=new HashSet<>();
        for(ArmourModel.Cube c:part.cubes)if(c.kind<2)opaque.add(key(c.x,c.y,c.z));
        int[][] dirs={{0,-1,0},{0,1,0},{0,0,-1},{0,0,1},{-1,0,0},{1,0,0}};
        for(int glow=0;glow<2;glow++){GL11.glNewList(lists[glow],GL11.GL_COMPILE);GL11.glBegin(GL11.GL_QUADS);
            for(ArmourModel.Cube c:part.cubes){if((c.kind&1)!=glow)continue;
                // Paint 255 means no dye override; it still renders the stored RGB color.
                for(int f=0;f<6;f++){if(opaque.contains(key(c.x+dirs[f][0],c.y+dirs[f][1],c.z+dirs[f][2])))continue;
                    int rgb=c.colors[f];GL11.glColor4f(((rgb>>16)&255)/255F,((rgb>>8)&255)/255F,(rgb&255)/255F,c.kind>=2?0.55F:1F);
                    face(c.x,c.y,c.z,f);
                }
            }GL11.glEnd();GL11.glEndList();
        }return lists;
    }
    private static long key(int x,int y,int z){return ((long)(x+512)<<20)|((long)(y+512)<<10)|(z+512);}
    static final int[][][] FACE={{{0,0,1},{0,0,0},{1,0,0},{1,0,1}},{{0,1,0},{0,1,1},{1,1,1},{1,1,0}},{{1,0,0},{0,0,0},{0,1,0},{1,1,0}},{{0,0,1},{1,0,1},{1,1,1},{0,1,1}},{{0,0,0},{0,0,1},{0,1,1},{0,1,0}},{{1,0,1},{1,0,0},{1,1,0},{1,1,1}}};
    private static void face(int x,int y,int z,int face){for(int[] p:FACE[face])GL11.glVertex3f(x+p[0],y+p[1],z+p[2]);}
}
