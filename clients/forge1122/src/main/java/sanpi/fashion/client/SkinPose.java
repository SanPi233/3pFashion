package sanpi.fashion.client;

import net.minecraft.client.model.ModelBiped;
import net.minecraft.client.model.ModelRenderer;
import org.lwjgl.util.vector.Matrix4f;
import org.lwjgl.util.vector.Vector3f;
import sanpi.fashion.model.SkinRig;
import sanpi.fashion.client.BbRenderable.*;
import java.util.*;

/** Builds model-space skin matrices in Blockbench units. Bind matrices exclude the live biped. */
final class SkinPose {
    private static final Vector3f X=new Vector3f(1,0,0),Y=new Vector3f(0,1,0),Z=new Vector3f(0,0,1);
    private static final float RAD=(float)Math.PI/180;
    final HairMotion motion=new HairMotion();
    final List<Joint> joints=new ArrayList<>();
    final List<Surface> surfaces=new ArrayList<>();
    final Map<String,Joint> byId=new HashMap<>();
    private final Vector3f temp=new Vector3f();
    private final SkinRig rig;
    private static final class Joint{
        final Node node;
        final Joint parent;
        final Matrix4f bind=new Matrix4f(),inverse=new Matrix4f(),world=new Matrix4f(),delta=new Matrix4f();
        final SkinRig.Driver driver;
        final float[] anchor;
        Joint(Node node,Joint parent,SkinRig.Driver driver){
            this.node=node;this.parent=parent;this.driver=driver;
            anchor=parent==null?BbRenderable.anchor(node.name):null;
        }
    }
    static final class Surface {
        final BbMeshBuffer mesh;
        final Matrix4f bind;
        final Matrix4f[] matrices;
        final Joint[] joints;
        Surface(Joint owner,SkinRig.Skin skin,Map<String,Joint> byId){
            mesh=owner.node.mesh;
            bind=owner.bind;
            joints=new Joint[skin.bones.length];matrices=new Matrix4f[joints.length];
            for(int i=0;i<joints.length;i++){
                joints[i]=byId.get(skin.bones[i]);
                if(joints[i]==null)throw new IllegalArgumentException("Missing skin joint "+skin.bones[i]);
                matrices[i]=new Matrix4f();
            }
        }
        void update(){
            for(int i=0;i<matrices.length;i++)Matrix4f.mul(joints[i].delta,bind,matrices[i]);
            for(BbMeshBuffer.Batch b:mesh.batches)b.stream.update(matrices);
        }
    }
    SkinPose(SkinRig rig,List<Node> roots){
        this.rig=rig;
        for(Node n:roots)collect(n,null);
        for(Joint joint:joints)if(joint.node.mesh!=null&&rig.skins.containsKey(joint.node.id))
            surfaces.add(new Surface(joint,rig.skins.get(joint.node.id),byId));
    }
    private void collect(Node n,Joint parent){
        if(n.cube!=null||n.locator!=null)return;
        Joint joint=new Joint(n,parent,rig.drivers.get(n.id));
        if(parent!=null)joint.bind.load(parent.bind);
        BbRenderable.transformAround(joint.bind,n.origin,n.rotation);
        if(Matrix4f.invert(joint.bind,joint.inverse)==null)throw new IllegalArgumentException("Invalid bind matrix");
        joints.add(joint);
        if(!n.id.isEmpty())byId.put(n.id,joint);
        for(Node child:n.children)collect(child,joint);
    }
    private void root(Joint joint,ModelBiped biped){
        // Conjugate ModelRenderer.postRender by the (-X,-Y,+Z) Blockbench basis change.
        Matrix4f m=joint.world;
        m.setIdentity();
        ModelRenderer b=BbRenderable.bone(biped,joint.node.name);
        if(b==null)return;
        float[] anchor=joint.anchor;
        temp.set(-b.rotationPointX,24-b.rotationPointY,b.rotationPointZ);m.translate(temp);
        if(b.rotateAngleZ!=0)m.rotate(b.rotateAngleZ,Z);
        if(b.rotateAngleY!=0)m.rotate(-b.rotateAngleY,Y);
        if(b.rotateAngleX!=0)m.rotate(-b.rotateAngleX,X);
        temp.set(-anchor[0],-anchor[1],-anchor[2]);m.translate(temp);
    }
    private HairMotion.State state;
    NpcAction action;
    private static float run(Animation clip){
        return clip!=null&&clip.name.toLowerCase(Locale.ROOT).endsWith("run")?1:0;
    }
    float[] channel(Animation clip,String id,String channel,float time,float def){
        float[] value=BbRenderable.sample(clip,id,channel,time,def);
        if(state!=null&&state.previous!=null){
            float[] from=BbRenderable.sample(state.previous,id,channel,state.previousTime,def);
            for(int i=0;i<3;i++){
                float delta=value[i]-from[i];
                if("rotation".equals(channel))delta-=360*Math.round(delta/360);
                value[i]=from[i]+delta*state.mix;
            }
        }
        return action==null?value:action.mix(id,channel,def,value);
    }
    void update(ModelBiped biped,Animation animation,float time,HairMotion.Input sample){
        HairMotion.State hair=state=motion.update(sample);
        if(state!=null)state.animate(animation,sample.time);
        // Leg angles pass through zero twice per cycle even at a full sprint.
        float stride=state!=null&&sample.activity>=0?Math.min(1,sample.activity):
            Math.min(1,Math.abs(biped.bipedRightLeg.rotateAngleX-biped.bipedLeftLeg.rotateAngleX)*.76f);
        float running=run(animation);
        if(state!=null&&state.previous!=null)running=run(state.previous)*(1-state.mix)+running*state.mix;
        for(Joint joint:joints){
            Node n=joint.node;
            Matrix4f m=joint.world;
            if(joint.parent==null)root(joint,biped);else m.load(joint.parent.world);
            float x=n.rotation[0],y=n.rotation[1],z=n.rotation[2];
            float[] scale=null;
            if((action!=null&&action.applies(n.id))||(animation!=null&&animation.channels.containsKey(n.id))||
               (state!=null&&state.previous!=null&&state.previous.channels.containsKey(n.id))){
                float[] p=channel(animation,n.id,"position",time,0);
                temp.set(p[0],p[1],p[2]);m.translate(temp);
                float[] r=channel(animation,n.id,"rotation",time,0);
                x+=r[0];y+=r[1];z+=r[2];
                scale=channel(animation,n.id,"scale",time,1);
            }
            SkinRig.Driver driver=joint.driver;
            if(driver!=null){
                float gain=driver.strength;
                boolean right=driver.side>0;
                float leg=(right?biped.bipedRightLeg:biped.bipedLeftLeg).rotateAngleX;
                switch(driver.kind){
                    case HAIR:
                        if(hair!=null){
                            int i=driver.stage;
                            x+=gain*hair.bend[i];
                            y+=gain*hair.twist[i];
                            z+=gain*(hair.sway[i]-driver.side*hair.bend[i]*.11f);
                        }
                        break;
                    case ELBOW:
                        float arm=(right?biped.bipedRightArm:biped.bipedLeftArm).rotateAngleX;
                        x+=gain*(stride*(8+running*13)+Math.min(1,Math.max(0,-arm))*(11+running*7)+(biped.isSneak?10:0));
                        break;
                    case KNEE:
                        float trailing=Math.max(0,Math.min(1,leg*1.45f));
                        x-=gain*(stride*(3+running*4)+trailing*(12+running*10)+(biped.isSneak?10:0));
                        break;
                    case HEM:
                        x-=gain*Math.max(-8,Math.min(8,leg*10.5f));
                        z+=gain*driver.side*stride*2.6f;
                        break;
                }
            }
            if(x!=0||y!=0||z!=0||scale!=null){
                float[] o=n.origin;
                temp.set(o[0],o[1],o[2]);m.translate(temp);
                if(z!=0)m.rotate(z*RAD,Z);
                if(y!=0)m.rotate(y*RAD,Y);
                if(x!=0)m.rotate(x*RAD,X);
                if(scale!=null){temp.set(scale[0],scale[1],scale[2]);m.scale(temp);}
                temp.set(-o[0],-o[1],-o[2]);m.translate(temp);
            }
            Matrix4f.mul(m,joint.inverse,joint.delta);
        }
        for(Surface part:surfaces)part.update();
    }
    void render(BbRenderable.TextureBinder binder,ToonPass pass){
        for(Surface surface:surfaces)surface.mesh.render(binder,pass,true);
    }
}
