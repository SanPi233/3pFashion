package sanpi.fashion.client;
import com.google.gson.*;
import sanpi.fashion.model.BbMesh;
import sanpi.fashion.model.SkinRig;
import net.minecraft.client.Minecraft;
import net.minecraft.client.entity.AbstractClientPlayer;
import net.minecraft.client.model.ModelBiped;
import net.minecraft.client.model.ModelRenderer;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.client.renderer.entity.RenderPlayer;
import net.minecraft.util.ResourceLocation;
import org.lwjgl.opengl.GL11;
import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;

/** BBModel cubes, free meshes, bone animation and item locators. */
final class BbRenderable implements Renderable {
    private final List<Node> roots=new ArrayList<>();
    private final Map<String,Cube> cubes=new HashMap<>();
    private final Map<String,BbMeshBuffer> meshes=new HashMap<>();
    interface TextureBinder { void bind(Texture texture); }
    private final TextureBinder binder;
    private ToonPass toon;
    private boolean shaded,deforming;
    static boolean skinning=true;
    private SkinPose pose;
    private NpcAction action;
    Animation findClip(String name){
        for(Animation a:animations)if(a.name.equalsIgnoreCase(name))return a;
        String suffix="."+name.toLowerCase(Locale.ROOT);
        for(Animation a:animations)if(a.name.toLowerCase(Locale.ROOT).endsWith(suffix))return a;
        return null;
    }
    private BbRenderable(TextureBinder binder){this.binder=binder;}
    private final Map<String,Locator> locators=new HashMap<>();
    private net.minecraft.entity.EntityLivingBase attachmentEntity;
    private final List<Texture> textures=new ArrayList<>();
    private final List<Animation> animations=new ArrayList<>();
    private int unsupported;
    private final Set<String> hidden=new HashSet<>();
    private final Set<String> covered=new HashSet<>();
    public Set<String> coveredParts(){return Collections.unmodifiableSet(covered);}
    private final Set<String> hiddenItems=new HashSet<>();
    public Set<String> hiddenItems(){return hiddenItems;}
    private final PreviewBounds bounds=new PreviewBounds();
    private final net.minecraft.client.model.ModelPlayer neutral=new net.minecraft.client.model.ModelPlayer(0,false);
    public PreviewBounds previewBounds(){return bounds;}
    public void dispose(){if(pose!=null)pose.motion.clear();if(toon!=null)toon.dispose();for(BbMeshBuffer mesh:meshes.values())mesh.dispose();for(Texture texture:textures)if(texture.location!=null){Minecraft.getMinecraft().getTextureManager().deleteTexture(texture.location);texture.location=null;}}
    public void renderPreview(){net.minecraft.entity.EntityLivingBase previous=attachmentEntity;attachmentEntity=null;try{renderParts(neutral,null,0);}finally{attachmentEntity=previous;}}
    public Set<String> hiddenParts(){return hidden;}
    static final class Texture {
        BufferedImage image;
        int width,height;
        ResourceLocation location;
        boolean smooth;
        // Opt in per atlas. Legacy UV islands have only one texel of padding.
        // Do not generate global mip levels that would mix unrelated neighboring faces.
        void filterBoundAtlas(){
            if(!smooth)return;
            int target=GL11.GL_TEXTURE_2D;
            GL11.glTexParameteri(target,GL11.GL_TEXTURE_MAG_FILTER,GL11.GL_LINEAR);
            GL11.glTexParameteri(target,GL11.GL_TEXTURE_MIN_FILTER,GL11.GL_LINEAR);
        }
    }
    static final class Cube {float[] from,to,origin,rotation;float inflate;Face[] faces=new Face[6];}
    static final class Face {int texture;float[] uv;int rotation;}
    static final class Locator{String name;float[] position,rotation;}
    static final class Node {String id,name;float[] origin,rotation;Cube cube;BbMeshBuffer mesh;Locator locator;List<Node> children=new ArrayList<>();}
    static final class Key {float time;float[] value;boolean step,catmull;}
    static final class Animation {String name;float length;boolean loop;Map<String,Map<String,List<Key>>> channels=new HashMap<>();}
    static BbRenderable read(byte[] bytes)throws Exception {
        return read(bytes,BbRenderable::bindTexture);
    }
    private static void bindTexture(Texture t){
        boolean first=t.location==null;
        if(first)t.location=Minecraft.getMinecraft().getTextureManager().getDynamicTextureLocation("3pfashion",new DynamicTexture(t.image));
        Minecraft.getMinecraft().getTextureManager().bindTexture(t.location);
        if(first)t.filterBoundAtlas();
    }
    static BbRenderable read(byte[] bytes,TextureBinder binder)throws Exception {
        BbRenderable model=new BbRenderable(binder);JsonObject j=new JsonParser().parse(new String(bytes,StandardCharsets.UTF_8)).getAsJsonObject();
        String[][] masks={{"hideHead","head"},{"hideChest","body"},{"hideLeftArm","leftArm"},{"hideRightArm","rightArm"},{"hideLeftLeg","leftLeg"},{"hideRightLeg","rightLeg"},{"hideHeadLayer","headWear"},{"hideChestLayer","bodyWear"},{"hideLegsLayer","leftLegWear"},{"hideLegsLayer","rightLegWear"}};
        for(String[] mask:masks)if(bool(j,mask[0],false))model.hidden.add(mask[1]);
        if(bool(j,"hideRightItem",false))model.hiddenItems.add("right");if(bool(j,"hideLeftItem",false))model.hiddenItems.add("left");
        if(j.has("setting")){
            JsonObject setting=j.getAsJsonObject("setting");String[][] legacy={{"hideHead","head"},{"hideChest","body"},{"hideArmLeft","leftArm"},{"hideArmRight","rightArm"},{"hideLegLeft","leftLeg"},{"hideLegRight","rightLeg"}};
            for(String[] mask:legacy)if(bool(setting,mask[0],false)){model.hidden.add(mask[1]);model.hidden.add(mask[1]+"Wear");}
            if(bool(setting,"hideRightItem",false))model.hiddenItems.add("right");if(bool(setting,"hideLeftItem",false))model.hiddenItems.add("left");
        }
        int defaultW=16,defaultH=16;if(j.has("resolution")){defaultW=integer(j.getAsJsonObject("resolution"),"width",16);defaultH=integer(j.getAsJsonObject("resolution"),"height",16);}
        if(j.has("textures"))for(JsonElement e:j.getAsJsonArray("textures")){
            JsonObject t=e.getAsJsonObject();Texture texture=new Texture();String source=string(t,"source","");
            if(!source.startsWith("data:image/")||!source.contains(";base64,"))throw new IOException("BBModel texture is not embedded");
            byte[] image=Base64.getDecoder().decode(source.substring(source.indexOf(',')+1));if(image.length>16*1024*1024)throw new IOException("Texture too large");
            try(javax.imageio.stream.ImageInputStream imageInput=ImageIO.createImageInputStream(new ByteArrayInputStream(image))){
                Iterator<javax.imageio.ImageReader> readers=ImageIO.getImageReaders(imageInput);if(!readers.hasNext())throw new IOException("Unknown texture format");
                javax.imageio.ImageReader reader=readers.next();try{reader.setInput(imageInput);int w=reader.getWidth(0),h=reader.getHeight(0);if(w>4096||h>4096||w<1||h<1)throw new IOException("Texture dimensions exceed 4096");texture.image=reader.read(0);}finally{reader.dispose();}}
            texture.width=Math.max(1,integer(t,"uv_width",defaultW));texture.height=Math.max(1,integer(t,"uv_height",defaultH));model.textures.add(texture);
        }
        Map<String,BbMesh> decoded=BbMesh.readModel(j);
        SkinRig rig=SkinRig.read(j,decoded);
        if(!decoded.isEmpty()&&j.has("setting")&&bool(j.getAsJsonObject("setting"),"meshToon",false))model.toon=new ToonPass();
        if(!decoded.isEmpty()&&j.has("setting")&&bool(j.getAsJsonObject("setting"),"meshFilter",false))
            for(Texture t:model.textures)t.smooth=true;
        for(JsonElement element:j.getAsJsonArray("elements")){
            JsonObject o=element.getAsJsonObject();
            if(!"mesh".equals(string(o,"type","cube"))||!bool(o,"visibility",true))continue;
            String id=string(o,"uuid","");
            BbMesh mesh=decoded.get(id);
            if(mesh!=null)model.meshes.put(id,new BbMeshBuffer(mesh,model.textures,model.toon!=null,o,rig==null?null:rig.skins.get(id)));
        }
        String[] sides={"down","up","north","south","west","east"};
        for(JsonElement e:j.getAsJsonArray("elements")){
            JsonObject c=e.getAsJsonObject();String kind=string(c,"type","cube");if(!bool(c,"visibility",true))continue;
            if(kind.equals("mesh"))continue;
            if(kind.equals("locator")){
                Locator locator=new Locator();locator.name=string(c,"name","").toLowerCase(Locale.ROOT).replace("_","");locator.position=vec(c.get("position"),0);locator.rotation=vec(c.get("rotation"),0);
                if(locator.name.startsWith("leftitemlocator")||locator.name.startsWith("rightitemlocator")){model.locators.put(string(c,"uuid",""),locator);model.hiddenItems.add(locator.name.startsWith("left")?"left":"right");}else model.unsupported++;continue;
            }
            if(!kind.equals("cube")){model.unsupported++;continue;}
            Cube cube=new Cube();cube.from=vec(c.get("from"),0);cube.to=vec(c.get("to"),0);cube.origin=vec(c.get("origin"),0);cube.rotation=vec(c.get("rotation"),0);cube.inflate=number(c,"inflate",0);
            if(c.has("faces"))for(int f=0;f<6;f++){JsonObject faces=c.getAsJsonObject("faces");if(!faces.has(sides[f]))continue;JsonObject face=faces.getAsJsonObject(sides[f]);if(!face.has("texture")||face.get("texture").isJsonNull())continue;
                Face target=new Face();target.texture=face.get("texture").getAsInt();target.rotation=integer(face,"rotation",0);target.uv=new float[]{0,0,0,0};if(face.has("uv")){JsonArray uv=face.getAsJsonArray("uv");for(int k=0;k<Math.min(4,uv.size());k++)target.uv[k]=uv.get(k).getAsFloat();}cube.faces[f]=target;
            }
            model.cubes.put(string(c,"uuid",""),cube);
        }
        for(JsonElement e:j.getAsJsonArray("outliner")){Node n=model.node(e,0);if(n!=null)model.roots.add(n);}
        if(j.has("animations"))for(JsonElement e:j.getAsJsonArray("animations")){
            JsonObject a=e.getAsJsonObject();Animation animation=new Animation();animation.name=string(a,"name","");animation.length=Math.max(0.05F,number(a,"length",1));animation.loop=string(a,"loop","loop").equals("loop");
            if(a.has("animators"))for(Map.Entry<String,JsonElement> bone:a.getAsJsonObject("animators").entrySet()){
                JsonObject animator=bone.getValue().getAsJsonObject();if(!animator.has("keyframes"))continue;Map<String,List<Key>> channels=new HashMap<>();
                for(JsonElement k:animator.getAsJsonArray("keyframes")){
                    JsonObject key=k.getAsJsonObject();String channel=string(key,"channel","");if(!Arrays.asList("rotation","position","scale").contains(channel))continue;
                    Key frame=new Key();frame.time=number(key,"time",0);frame.step=string(key,"interpolation","").equals("step");frame.catmull=string(key,"interpolation","").equals("catmullrom");float defaultValue=channel.equals("scale")?1:0;
                    JsonArray data=key.getAsJsonArray("data_points");frame.value=new float[]{defaultValue,defaultValue,defaultValue};
                    if(data!=null&&data.size()>0){JsonObject point=data.get(0).getAsJsonObject();String[] axes={"x","y","z"};for(int axis=0;axis<3;axis++){try{frame.value[axis]=number(point,axes[axis],defaultValue);}catch(Exception ex){model.unsupported++;}}}
                    channels.computeIfAbsent(channel,ignored->new ArrayList<>()).add(frame);
                }
                for(List<Key> frames:channels.values())frames.sort(Comparator.comparingDouble(f->f.time));animation.channels.put(bone.getKey(),channels);
            }model.animations.add(animation);
        }
        for(Node root:model.roots){model.measure(root,new org.lwjgl.util.vector.Matrix4f());model.coverage(root,null);}model.bounds.finish();
        if(rig!=null)model.pose=new SkinPose(rig,model.roots);
        if(model.unsupported>0)FashionClient.LOG.warn("BBModel has {} unsupported elements/attachment locators/expressions",model.unsupported);
        return model;
    }
    private Node node(JsonElement e,int depth)throws IOException {
        if(depth>128)throw new IOException("BBModel group depth limit");Node n=new Node();n.origin=new float[3];n.rotation=new float[3];
        if(e.isJsonPrimitive()){
            n.id=e.getAsString();n.mesh=meshes.get(n.id);
            if(n.mesh!=null){
                n.name="mesh";n.origin=n.mesh.origin;n.rotation=n.mesh.rotation;
                return n;
            }
            n.name="cube";n.cube=cubes.get(n.id);n.locator=locators.get(n.id);
            return n.cube==null&&n.locator==null?null:n;
        }
        JsonObject o=e.getAsJsonObject();if(!bool(o,"visibility",true))return null;n.id=string(o,"uuid","");n.name=string(o,"name","");n.origin=vec(o.get("origin"),0);n.rotation=vec(o.get("rotation"),0);
        if(o.has("children"))for(JsonElement child:o.getAsJsonArray("children")){Node c=node(child,depth+1);if(c!=null)n.children.add(c);}return n;
    }
    private void coverage(Node node,String inherited){
        String bone=sanpi.fashion.model.BodyCoverage.bbBone(node.name);if(bone==null)bone=inherited;
        if(node.mesh!=null&&bone!=null)covered.add(bone);
        if(node.cube!=null&&bone!=null)for(Face face:node.cube.faces)if(face!=null){covered.add(bone);break;}
        for(Node child:node.children)coverage(child,bone);
    }
    public void render(ModelBiped biped,net.minecraft.entity.EntityLivingBase player,FashionClient.Attachment source,float partial){
        Animation animation=selectAnimation(player);float time=animation==null?0:(player.ticksExisted+partial)/20F;
        if(animation!=null)time=animation.loop?time%animation.length:Math.min(time,animation.length);
        attachmentEntity=player;
        try{renderAction(biped,animation,time,pose==null?null:HairMotion.Input.from(player,partial),source==null?null:source.action);}
        finally{attachmentEntity=null;}
    }
    void renderAction(ModelBiped biped,Animation animation,float time,HairMotion.Input input,NpcAction overlay){
        action=overlay;
        if(pose!=null)pose.action=overlay;
        try{renderPose(biped,animation,time,input);}
        finally{action=null;if(pose!=null)pose.action=null;}
    }
    private void renderParts(ModelBiped biped,Animation animation,float time){
        renderPose(biped,animation,time,null);
    }
    void renderPose(ModelBiped biped,Animation animation,float time,HairMotion.Input input){
        boolean animate=skinning&&pose!=null&&(animation!=null||input!=null);
        if(animate)pose.update(biped,animation,time,input);
        else if(pose!=null&&!skinning)pose.motion.clear();
        GlStateManager.enableTexture2D();GlStateManager.disableLighting();GlStateManager.color(1,1,1,1);
        shaded=toon!=null&&toon.ready();
        deforming=animate;
        if(toon!=null||deforming)GL11.glPushAttrib(GL11.GL_CURRENT_BIT);
        try{for(Node root:roots){GlStateManager.pushMatrix();try{
            ModelRenderer bone=bone(biped,root.name);if(bone!=null){bone.postRender(1F/16F);float[] anchor=anchor(root.name);GlStateManager.scale(-1F/16F,-1F/16F,1F/16F);GlStateManager.translate(-anchor[0],-anchor[1],-anchor[2]);}
            else {GlStateManager.scale(-1F/16F,-1F/16F,1F/16F);GlStateManager.translate(0,-24,0);}
            renderNode(root,animation,time);
        }finally{GlStateManager.popMatrix();}}
            if(deforming)SkinStream.render(pose,binder,shaded?toon:null);
        }finally{
            if(toon!=null||deforming)GL11.glPopAttrib();
            shaded=false;deforming=false;GlStateManager.enableLighting();GlStateManager.color(1,1,1,1);
        }
    }
    private void measure(Node node,org.lwjgl.util.vector.Matrix4f parent){
        org.lwjgl.util.vector.Matrix4f transform=new org.lwjgl.util.vector.Matrix4f(parent);transformAround(transform,node.origin,node.rotation);
        if(node.mesh!=null)node.mesh.measure(transform,bounds);
        if(node.cube!=null){Cube c=node.cube;org.lwjgl.util.vector.Matrix4f cube=new org.lwjgl.util.vector.Matrix4f(transform);transformAround(cube,c.origin,c.rotation);
            for(int bits=0;bits<8;bits++){float x=(bits&1)==0?c.from[0]-c.inflate:c.to[0]+c.inflate,y=(bits&2)==0?c.from[1]-c.inflate:c.to[1]+c.inflate,z=(bits&4)==0?c.from[2]-c.inflate:c.to[2]+c.inflate;
                org.lwjgl.util.vector.Vector4f v=org.lwjgl.util.vector.Matrix4f.transform(cube,new org.lwjgl.util.vector.Vector4f(x,y,z,1),null);bounds.add(-v.x/16,(24-v.y)/16,v.z/16);}}
        for(Node child:node.children)measure(child,transform);
    }
    static void transformAround(org.lwjgl.util.vector.Matrix4f m,float[] o,float[] r){
        m.translate(new org.lwjgl.util.vector.Vector3f(o[0],o[1],o[2]));float rad=(float)Math.PI/180;
        m.rotate(r[2]*rad,new org.lwjgl.util.vector.Vector3f(0,0,1));m.rotate(r[1]*rad,new org.lwjgl.util.vector.Vector3f(0,1,0));m.rotate(r[0]*rad,new org.lwjgl.util.vector.Vector3f(1,0,0));m.translate(new org.lwjgl.util.vector.Vector3f(-o[0],-o[1],-o[2]));
    }
    private Animation selectAnimation(net.minecraft.entity.EntityLivingBase player){
        String wanted=player.isSneaking()?"sneak":player.limbSwingAmount>0.08?(player.isSprinting()?"run":"walk"):"idle";
        for(Animation a:animations)if(a.name.equalsIgnoreCase(wanted)||a.name.toLowerCase(Locale.ROOT).endsWith("."+wanted))return a;
        for(Animation a:animations)if(a.name.equalsIgnoreCase("idle")||a.name.toLowerCase(Locale.ROOT).endsWith(".idle"))return a;return animations.isEmpty()?null:animations.get(0);
    }
    private float[] channel(Animation a,String id,String channel,float time,float def){
        if(deforming)return pose.channel(a,id,channel,time,def);
        float[] value=sample(a,id,channel,time,def);
        return action==null?value:action.mix(id,channel,def,value);
    }
    private void renderNode(Node n,Animation a,float time){
        if(deforming&&n.mesh!=null&&n.mesh.weighted&&n.children.isEmpty())return;
        GlStateManager.pushMatrix();try{
            float[] position=channel(a,n.id,"position",time,0),rotation=channel(a,n.id,"rotation",time,0),scale=channel(a,n.id,"scale",time,1);
            GlStateManager.translate(position[0],position[1],position[2]);
            GlStateManager.translate(n.origin[0],n.origin[1],n.origin[2]);
            rotate(n.rotation[0]+rotation[0],n.rotation[1]+rotation[1],n.rotation[2]+rotation[2]);GlStateManager.scale(scale[0],scale[1],scale[2]);GlStateManager.translate(-n.origin[0],-n.origin[1],-n.origin[2]);
            if(n.mesh!=null&&!(deforming&&n.mesh.weighted))n.mesh.render(binder,shaded?toon:null,false);
            if(n.cube!=null)draw(n.cube);if(n.locator!=null&&attachmentEntity!=null)drawLocator(n.locator);for(Node child:n.children)renderNode(child,a,time);
        }finally{GlStateManager.popMatrix();}
    }
    private void drawLocator(Locator locator){
        boolean left=locator.name.startsWith("left"),rightMain=attachmentEntity.getPrimaryHand()==net.minecraft.util.EnumHandSide.RIGHT;
        net.minecraft.item.ItemStack item=(left==rightMain)?attachmentEntity.getHeldItemOffhand():attachmentEntity.getHeldItemMainhand();if(item.isEmpty())return;
        GlStateManager.pushMatrix();try{GlStateManager.translate(locator.position[0],locator.position[1],locator.position[2]);rotate(locator.rotation[0],locator.rotation[1],locator.rotation[2]);GlStateManager.scale(-16,-16,16);
            Minecraft.getMinecraft().getItemRenderer().renderItemSide(attachmentEntity,item,left?net.minecraft.client.renderer.block.model.ItemCameraTransforms.TransformType.THIRD_PERSON_LEFT_HAND:net.minecraft.client.renderer.block.model.ItemCameraTransforms.TransformType.THIRD_PERSON_RIGHT_HAND,left);
        }finally{GlStateManager.popMatrix();}
    }
    private void draw(Cube c){GlStateManager.pushMatrix();try{
        GlStateManager.translate(c.origin[0],c.origin[1],c.origin[2]);rotate(c.rotation[0],c.rotation[1],c.rotation[2]);GlStateManager.translate(-c.origin[0],-c.origin[1],-c.origin[2]);
        for(int f=0;f<6;f++){Face face=c.faces[f];if(face==null||face.texture<0||face.texture>=textures.size())continue;Texture t=textures.get(face.texture);
            binder.bind(t);
            GL11.glBegin(GL11.GL_QUADS);for(int k=0;k<4;k++){
                int uv=(k+((face.rotation/90)%4)+4)%4;float u=(uv==0||uv==3)?face.uv[0]:face.uv[2],v=uv<2?face.uv[3]:face.uv[1];GL11.glTexCoord2f(u/t.width,v/t.height);
                int[] p=AwRenderable.FACE[f][k];GL11.glVertex3f(p[0]==0?c.from[0]-c.inflate:c.to[0]+c.inflate,p[1]==0?c.from[1]-c.inflate:c.to[1]+c.inflate,p[2]==0?c.from[2]-c.inflate:c.to[2]+c.inflate);
            }GL11.glEnd();
        }
    }finally{GlStateManager.popMatrix();}}
    static float[] sample(Animation a,String id,String channel,float time,float def){
        float[] result={def,def,def};if(a==null)return result;Map<String,List<Key>> channels=a.channels.get(id);if(channels==null)return result;List<Key> frames=channels.get(channel);if(frames==null||frames.isEmpty())return result;
        Key left=frames.get(0),right=left;for(Key k:frames){if(k.time<=time)left=k;else{right=k;break;}right=left;}
        float alpha=right.time>left.time&&!left.step?Math.max(0,Math.min(1,(time-left.time)/(right.time-left.time))):0;
        for(int i=0;i<3;i++){
            if(left.catmull&&right!=left){int l=frames.indexOf(left),r=frames.indexOf(right);float p0=frames.get(Math.max(0,l-1)).value[i],p1=left.value[i],p2=right.value[i],p3=frames.get(Math.min(frames.size()-1,r+1)).value[i],t=alpha;
                result[i]=.5F*((2*p1)+(-p0+p2)*t+(2*p0-5*p1+4*p2-p3)*t*t+(-p0+3*p1-3*p2+p3)*t*t*t);
            }else result[i]=left.value[i]+(right.value[i]-left.value[i])*alpha;
        }return result;
    }
    static ModelRenderer bone(ModelBiped m,String name){String n=name.toLowerCase(Locale.ROOT).replace("_","").replace(" ","");
        if(n.equals("head"))return m.bipedHead;if(n.equals("body")||n.equals("chest"))return m.bipedBody;
        if(n.equals("leftarm")||n.equals("leftforearm"))return m.bipedLeftArm;if(n.equals("rightarm")||n.equals("rightforearm"))return m.bipedRightArm;
        if(n.equals("leftleg")||n.equals("leftforeleg"))return m.bipedLeftLeg;if(n.equals("rightleg")||n.equals("rightforeleg"))return m.bipedRightLeg;return null;
    }
    static float[] anchor(String name){String n=name.toLowerCase(Locale.ROOT).replace("_","").replace(" ","");
        if(n.contains("arm"))return new float[]{n.startsWith("right")?5:-5,22,0};
        if(n.contains("leg"))return new float[]{n.startsWith("right")?2:-2,12,0};
        return new float[]{0,24,0};
    }
    private static void rotate(float x,float y,float z){GlStateManager.rotate(z,0,0,1);GlStateManager.rotate(y,0,1,0);GlStateManager.rotate(x,1,0,0);}
    private static float[] vec(JsonElement e,float def){float[] result={def,def,def};if(e!=null&&e.isJsonArray()){JsonArray a=e.getAsJsonArray();for(int i=0;i<Math.min(3,a.size());i++)result[i]=a.get(i).getAsFloat();}return result;}
    private static String string(JsonObject o,String k,String def){return !o.has(k)||o.get(k).isJsonNull()?def:o.get(k).getAsString();}
    private static boolean bool(JsonObject o,String k,boolean def){return !o.has(k)||o.get(k).isJsonNull()?def:o.get(k).getAsBoolean();}
    private static int integer(JsonObject o,String k,int def){return !o.has(k)||o.get(k).isJsonNull()?def:o.get(k).getAsInt();}
    private static float number(JsonObject o,String k,float def){return !o.has(k)||o.get(k).isJsonNull()?def:o.get(k).getAsFloat();}
}
