package sanpi.fashion.client;

import java.util.*;
import net.minecraft.client.Minecraft;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.util.math.MathHelper;
import sanpi.fashion.client.BbRenderable.Animation;

/** State belongs to a wearing entry. A cached Renderable can be shared by many NPCs. */
final class NpcAction {
    private final String name;
    private final boolean face;
    private final int queued;
    private int started;
    private Animation clip;
    float time,weight;

    NpcAction(String name, boolean face, int tick) {
        this.name=name;this.face=face;this.queued=tick;
    }
    boolean expired(int tick){
        return clip==null ? tick-queued>200 : tick-started>clip.length*20+1;
    }
    boolean advance(BbRenderable model,int tick,float partial){
        if(expired(tick))return false;
        if(clip==null){
            clip=model.findClip(name);
            if(clip==null)return false;
            started=tick;
        }
        time=Math.max(0,(tick-started+partial)*.05f);
        if(time>=clip.length)return false;
        weight=ease(Math.min(time,clip.length-time)/Math.min(.23f,clip.length*.35f));
        return true;
    }
    private static float ease(float x){
        x=Math.min(1,Math.max(0,x));
        return x*x*(3-2*x);
    }
    boolean applies(String id){
        return clip!=null && clip.channels.containsKey(id);
    }
    float[] mix(String id,String channel,float def,float[] base){
        if(weight<=0 || !applies(id) || !clip.channels.get(id).containsKey(channel))return base;
        float[] override=BbRenderable.sample(clip,id,channel,time,def);
        for(int i=0;i<3;i++){
            float d=override[i]-base[i];
            if(channel.equals("rotation"))d=MathHelper.wrapDegrees(d);
            base[i]+=weight*d;
        }
        return base;
    }
    static final class Aim {
        final float yaw,head,pitch;
        Aim(float yaw,float head,float pitch){this.yaw=yaw;this.head=head;this.pitch=pitch;}
    }
    Aim aim(double dx,double dy,double dz,float yaw,float head,float pitch){
        if(!face||dx*dx+dz*dz<.001)return new Aim(yaw,head,pitch);
        float w=ease(Math.min(time,clip.length-time)/Math.min(.36f,clip.length*.45f));
        float target=(float)Math.toDegrees(Math.atan2(-dx,dz));
        float delta=MathHelper.wrapDegrees(target-yaw);
        float neck=MathHelper.clamp(delta,-12,12);
        float tilt=MathHelper.clamp((float)-Math.toDegrees(Math.atan2(dy,Math.hypot(dx,dz))),-6,6);
        return new Aim(yaw+(delta-neck)*w,head+(neck*.017453293f-head)*w,pitch+(tilt*.017453293f-pitch)*w);
    }
    Aim aim(EntityLivingBase e,float partial,float yaw,float head,float pitch){
        EntityLivingBase p=Minecraft.getMinecraft().player;
        if(p==null||p==e)return new Aim(yaw,head,pitch);
        double f=1-partial;
        return aim((p.posX-e.posX)*partial+(p.prevPosX-e.prevPosX)*f,
            (p.posY-e.posY)*partial+(p.prevPosY-e.prevPosY)*f+p.getEyeHeight()-e.getEyeHeight(),
            (p.posZ-e.posZ)*partial+(p.prevPosZ-e.prevPosZ)*f,yaw,head,pitch);
    }
}
