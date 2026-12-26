package sanpi.fashion.client;

import net.minecraft.entity.EntityLivingBase;
import java.util.*;
import sanpi.fashion.client.BbRenderable.Animation;

/** Local angular response of three linked hair sections, with one history per model and wearer.
 * World coordinates are in blocks and time is measured in game seconds, including partial ticks.
 */
final class HairMotion {
    static boolean enabled=true;
    static final int MAX_TRACKED=128;
    private final Map<UUID,State> tracks=new LinkedHashMap<UUID,State>(16,.75f,true){
        @Override protected boolean removeEldestEntry(Map.Entry<UUID,State> eldest){return size()>MAX_TRACKED;}
    };

    static final class Input {
        final UUID id;
        final int instance,dimension;
        final double time,x,y,z;
        final float yaw,head,pitch,activity;
        Input(UUID id,int instance,int dimension,double time,double x,double y,double z,float yaw,float head,float pitch){
            this(id,instance,dimension,time,x,y,z,yaw,head,pitch,-1);
        }
        Input(UUID id,int instance,int dimension,double time,double x,double y,double z,float yaw,float head,float pitch,float activity){
            this.id=id;this.instance=instance;this.dimension=dimension;this.time=time;
            this.activity=activity;
            this.x=x;this.y=y;this.z=z;this.yaw=yaw;this.head=head;this.pitch=pitch;
        }
        static Input from(EntityLivingBase e,float partial){
            double p=Math.max(0,Math.min(1,partial));
            float body=angle(e.prevRenderYawOffset,e.renderYawOffset,p);
            float look=angle(e.prevRotationYawHead,e.rotationYawHead,p);
            return new Input(e.getUniqueID(),e.getEntityId(),e.dimension,(e.ticksExisted+p)/20.0,
                e.lastTickPosX+(e.posX-e.lastTickPosX)*p,e.lastTickPosY+(e.posY-e.lastTickPosY)*p,
                e.lastTickPosZ+(e.posZ-e.lastTickPosZ)*p,body,wrap(look-body),
                angle(e.prevRotationPitch,e.rotationPitch,p),
                Math.max(0,Math.min(1,e.prevLimbSwingAmount+(e.limbSwingAmount-e.prevLimbSwingAmount)*(float)p)));
        }
        private static float angle(float a,float b,double p){return a+wrap(b-a)*(float)p;}
        private boolean valid(){
            return id!=null&&Double.isFinite(time)&&Double.isFinite(x)&&Double.isFinite(y)&&Double.isFinite(z)
                &&Float.isFinite(yaw)&&Float.isFinite(head)&&Float.isFinite(pitch)&&Float.isFinite(activity);
        }
    }

    static final class State {
        private Input last;
        // Front/back (pitch), side-to-side (roll), then twist. Each joint stores degrees.
        final float[] bend=new float[3],sway=new float[3],twist=new float[3];
        private final float[] bx=new float[3],bz=new float[3],by=new float[3];
        private float forward,lateral,vertical;
        private final boolean physics=enabled;
        private Animation current;
        Animation previous;
        private double switchedAt;
        float mix=1,previousTime;
        private State(Input in){last=in;}
        // Rigid and weighted parts share a transition. Continue interrupted reversals
        // from their current blend to avoid a pop when a player taps sprint.
        void animate(Animation clip,double now){
            if(clip!=current){
                if(clip!=null&&clip==previous&&now-switchedAt<.2){
                    switchedAt=now-(.2-Math.max(0,now-switchedAt));
                    previous=current;
                }else{
                    if(mix>=.5f||now-switchedAt>=.2)previous=current;
                    switchedAt=now;
                }
                current=clip;
                if(clip==null)previous=null;
            }
            mix=1;
            if(previous==null)return;
            float t=(float)Math.max(0,(now-switchedAt)/.2);
            if(t>=1){previous=null;return;}
            mix=t*t*(3-2*t);
            previousTime=previous.loop?(float)now%previous.length:Math.min((float)now,previous.length);
        }
        private void advance(Input now,double dt){
            double a=Math.toRadians(last.yaw+wrap(now.yaw-last.yaw)*.5);
            double dx=(now.x-last.x)/dt,dz=(now.z-last.z)/dt;
            float f=limit((float)(dz*Math.cos(a)-dx*Math.sin(a)),9);
            float l=limit((float)(-dx*Math.cos(a)-dz*Math.sin(a)),9);
            float v=limit((float)((now.y-last.y)/dt),12);
            float turn=limit((float)((wrap(now.yaw-last.yaw)+wrap(now.head-last.head)*.87)/dt),480);
            float nod=limit((float)(wrap(now.pitch-last.pitch)/dt),280);
            int steps=Math.max(1,(int)Math.ceil(dt*120-1e-7));
            float h=(float)(dt/steps);
            for(int step=0;step<steps;step++){
                // Filter velocities before deriving bounded acceleration. Braking reverses the load.
                float k=1-(float)Math.exp(-17*h);
                float df=(f-forward)*k,dl=(l-lateral)*k,dv=(v-vertical)*k;
                forward+=df;lateral+=dl;vertical+=dv;
                float pitchLoad=limit(-forward*1.16f-.105f*df/h-.034f*dv/h+.014f*nod,14);
                float rollLoad=limit(turn*.044f-lateral*1.38f-.14f*dl/h,17);
                float yawLoad=limit(turn*.042f,15);
                for(int i=0;i<3;i++){
                    float w=i==0?19:i==1?15:12;
                    float drag=i==0?.68f:i==1?.62f:.59f;
                    float x=i==0?pitchLoad*.51f:bend[i-1]*.81f+pitchLoad*.11f;
                    float z=i==0?rollLoad*.58f:sway[i-1]*.81f+rollLoad*.06f;
                    float y=i==0?yawLoad*.49f:twist[i-1]*.73f;
                    // Keep forward rebound smaller near the shoulders than at the ends.
                    spring(bend,bx,i,x,w,drag,h,-10,i==0?2.6f:i==1?4.2f:7);
                    spring(sway,bz,i,z,w,drag,h,-11,11);
                    spring(twist,by,i,y,w,drag,h,-9,9);
                }
            }
            last=now;
        }
    }

    State update(Input in){
        if(in==null||!in.valid())return null;
        State state=tracks.get(in.id);
        if(state!=null&&state.physics==enabled){
            Input p=state.last;
            double dt=in.time-p.time,dx=in.x-p.x,dy=in.y-p.y,dz=in.z-p.z;
            if(p.instance==in.instance&&p.dimension==in.dimension&&dt>=0&&dt<=.30&&dx*dx+dy*dy+dz*dz<=6.25){
                // Multiple passes (including an item/GUI preview) must not integrate twice.
                if(dt>1e-6){
                    if(enabled)state.advance(in,dt);else state.last=in;
                }
                return state;
            }
        }
        state=new State(in);tracks.put(in.id,state);
        return state;
    }
    void clear(){tracks.clear();}
    int size(){return tracks.size();}
    private static float wrap(float n){n%=360;return n>=180?n-360:n< -180?n+360:n;}
    private static float limit(float n,float r){return Math.max(-r,Math.min(r,n));}
    private static void spring(float[] q,float[] v,int i,float target,float w,float damping,float h,float min,float max){
        v[i]+=h*(w*w*(target-q[i])-2*damping*w*v[i]);
        float next=q[i]+h*v[i];
        if(next>max||next<min)v[i]=0;
        q[i]=Math.max(min,Math.min(max,next));
    }
}
