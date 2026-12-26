package sanpi.fashion.model;

import com.google.gson.*;
import java.io.IOException;
import java.util.*;

/** Blockbench 4.x free meshes. Shared by the library validator and the client decoder.
 * XYZ is in model space before node transforms. UV is per face corner, in texture units.
 * No game, image, or GL dependency is needed to check the geometry.
 */
public final class BbMesh {
    public static final int STRIDE = 5; // x,y,z,u,v
    private static final int MAX_MESHES=1024, MAX_VERTICES=120000, MAX_TRIANGLES=160000, MAX_BATCHES=4096;
    public final float[] origin,rotation;
    public final Map<Integer,float[]> batches;

    // Optional source indices survive quad reordering and UV seams for vertex skinning.
    public final Map<Integer,int[]> indices;
    private BbMesh(float[] origin,float[] rotation,Map<Integer,float[]> batches,Map<Integer,int[]> indices) {
        this.indices=Collections.unmodifiableMap(indices);
        this.origin=origin;
        this.rotation=rotation;
        this.batches=Collections.unmodifiableMap(batches);
    }

    private static IOException invalid(String detail){return new IOException("BBModel mesh: "+detail);}
    private static boolean visible(JsonObject o){
        return !o.has("visibility")||o.get("visibility").isJsonNull()||o.get("visibility").getAsBoolean();
    }
    private static final class Budget { int vertices,triangles,batches; }

    public static Map<String,BbMesh> readModel(JsonObject file) throws IOException {
        Map<String,JsonObject> sources=new LinkedHashMap<>();
        for(JsonElement e:file.getAsJsonArray("elements")){
            JsonObject o=e.getAsJsonObject();
            if(!o.has("type")||o.get("type").isJsonNull()||!"mesh".equals(o.get("type").getAsString())||!visible(o))continue;
            String id=o.has("uuid")?o.get("uuid").getAsString():"";
            if(id.isEmpty()||sources.put(id,o)!=null)throw invalid("missing or duplicate mesh UUID");
            if(sources.size()>MAX_MESHES)throw invalid("mesh limit");
        }
        if(sources.isEmpty())return Collections.emptyMap();
        for(JsonElement element:file.getAsJsonArray("elements")){
            JsonObject o=element.getAsJsonObject();
            if(!o.has("uuid")||o.get("uuid").isJsonNull())continue;
            JsonObject mesh=sources.get(o.get("uuid").getAsString());
            if(mesh!=null&&mesh!=o)throw invalid("duplicate element UUID");
        }
        Set<String> active=new LinkedHashSet<>();
        Set<String> seen=new HashSet<>();
        trace(file.getAsJsonArray("outliner"),sources,seen,active,0,true);
        if(!seen.containsAll(sources.keySet()))throw invalid("mesh missing from outliner");
        if(active.isEmpty())return Collections.emptyMap();
        int count=file.has("textures")?file.getAsJsonArray("textures").size():0;
        Budget budget=new Budget();
        Map<String,BbMesh> result=new LinkedHashMap<>();
        for(String id:active){
            try{result.put(id,decode(sources.get(id),count,budget));}
            catch(IOException e){throw invalid(id+" / "+e.getMessage());}
        }
        return result;
    }

    private static void trace(JsonArray nodes,Map<String,JsonObject> sources,Set<String> seen,
                              Set<String> active,int depth,boolean show) throws IOException {
        if(depth>128)throw invalid("group depth limit");
        for(JsonElement e:nodes){
            if(e.isJsonPrimitive()){
                String id=e.getAsString();
                if(!sources.containsKey(id))continue;
                if(!seen.add(id))throw invalid("duplicate mesh in outliner");
                if(show)active.add(id);
            }else{
                JsonObject node=e.getAsJsonObject();
                if(node.has("children"))trace(node.getAsJsonArray("children"),sources,seen,active,depth+1,show&&visible(node));
            }
        }
    }

    private static float[] vector(JsonElement e,int size) throws IOException {
        if(e==null||!e.isJsonArray()||e.getAsJsonArray().size()!=size)throw invalid("expected "+size+" coordinates");
        float[] result=new float[size];
        for(int i=0;i<size;i++){
            JsonElement n=e.getAsJsonArray().get(i);
            if(!n.isJsonPrimitive()||!n.getAsJsonPrimitive().isNumber())throw invalid("non-numeric coordinate");
            float value=n.getAsFloat();
            if(!Float.isFinite(value)||Math.abs(value)>1e6f)throw invalid("coordinate out of range");
            result[i]=value;
        }
        return result;
    }

    private static BbMesh decode(JsonObject mesh,int textureCount,Budget usage) throws IOException {
        if(mesh.has("toonMaterial")&&!mesh.get("toonMaterial").isJsonPrimitive())throw invalid("invalid material");
        if(mesh.has("toonOutline")&&(!mesh.get("toonOutline").isJsonPrimitive()||
           !mesh.get("toonOutline").getAsJsonPrimitive().isNumber()||!Float.isFinite(mesh.get("toonOutline").getAsFloat())))
            throw invalid("invalid outline width");
        float[] origin=mesh.has("origin")?vector(mesh.get("origin"),3):new float[3];
        float[] rotation=mesh.has("rotation")?vector(mesh.get("rotation"),3):new float[3];
        if(!mesh.has("vertices")||!mesh.has("faces"))throw invalid("missing vertices or faces");
        boolean skin=mesh.has("skin");
        Map<String,float[]> points=new HashMap<>();
        for(Map.Entry<String,JsonElement> entry:mesh.getAsJsonObject("vertices").entrySet()){
            if(++usage.vertices>MAX_VERTICES)throw invalid("vertex limit");
            float[] p=vector(entry.getValue(),3);
            for(int i=0;i<3;i++)p[i]+=origin[i];
            points.put(entry.getKey(),skin?new float[]{p[0],p[1],p[2],points.size()}:p);
        }
        Map<Integer,Builder> builders=new LinkedHashMap<>();
        for(Map.Entry<String,JsonElement> entry:mesh.getAsJsonObject("faces").entrySet()){
            JsonObject face=entry.getValue().getAsJsonObject();
            if(!face.has("vertices"))throw invalid("missing face corners");
            JsonArray ids=face.getAsJsonArray("vertices");
            if(ids.size()<3)continue; // Blockbench exports loose edges too.
            if(ids.size()>4)throw invalid("triangulate polygons before export");
            JsonElement texture=face.get("texture");
            if(texture==null||texture.isJsonNull()||texture.isJsonPrimitive()&&texture.getAsJsonPrimitive().isBoolean()&&!texture.getAsBoolean())continue;
            if(!texture.isJsonPrimitive()||texture.getAsJsonPrimitive().isBoolean())throw invalid("invalid texture");
            double number=texture.getAsDouble();
            int index=(int)number;
            if(number!=index||index<0||index>=textureCount)throw invalid("texture index out of range");
            JsonObject uv=face.getAsJsonObject("uv");
            if(uv==null)throw invalid("missing UV");
            float[][] corners=new float[ids.size()][];
            for(int i=0;i<ids.size();i++){
                String key=ids.get(i).getAsString();
                float[] p=points.get(key);
                if(p==null)throw invalid("unknown vertex "+key);
                float[] tex=vector(uv.get(key),2);
                corners[i]=new float[]{p[0],p[1],p[2],tex[0],tex[1],skin?p[3]:0};
            }
            if(corners.length==4)sortQuad(corners);
            Builder batch=builders.get(index);
            if(batch==null){
                if(++usage.batches>MAX_BATCHES)throw invalid("batch limit");
                batch=new Builder(skin);
                builders.put(index,batch);
            }
            for(int i=1;i<corners.length-1;i++){
                if(++usage.triangles>MAX_TRIANGLES)throw invalid("triangle limit");
                if(areaSquared(corners[0],corners[i],corners[i+1])>0)
                    batch.add(corners[0],corners[i],corners[i+1]);
            }
        }
        Map<Integer,float[]> batches=new LinkedHashMap<>();
        Map<Integer,int[]> indices=new LinkedHashMap<>();
        for(Map.Entry<Integer,Builder> entry:builders.entrySet()){
            Builder b=entry.getValue();
            if(b.used>0){
                batches.put(entry.getKey(),Arrays.copyOf(b.data,b.used));
                if(skin)indices.put(entry.getKey(),Arrays.copyOf(b.ids,b.used/STRIDE));
            }
        }
        if(batches.isEmpty())throw invalid("no textured triangles");
        return new BbMesh(origin,rotation,batches,indices);
    }

    private static double areaSquared(float[] a,float[] b,float[] c){
        double x=b[0]-a[0], y=b[1]-a[1], z=b[2]-a[2];
        double u=c[0]-a[0], v=c[1]-a[1], w=c[2]-a[2];
        double nx=y*w-z*v,ny=z*u-x*w,nz=x*v-y*u;
        return nx*nx+ny*ny+nz*nz;
    }

    // As in Blockbench MeshFace.getSortedVertices: the first four keys need not follow the perimeter.
    private static void sortQuad(float[][] p) {
        float[] a=p[0],b=p[1],c=p[2],d=p[3];
        if(opposite(b,c,a,d)){p[0]=c;p[1]=a;p[2]=b;}
        else if(opposite(a,b,c,d)){p[1]=c;p[2]=b;}
    }
    private static boolean opposite(float[] a,float[] b,float[] c,float[] d){
        double bb=0,bc=0,bd=0,cd=0;
        for(int i=0;i<3;i++){
            double x=b[i]-a[i],y=c[i]-a[i],z=d[i]-a[i];
            bb+=x*x;bc+=x*y;bd+=x*z;cd+=y*z;
        }
        return cd*bb<bc*bd;
    }

    private static final class Builder {
        float[] data=new float[STRIDE*3*4];
        int used;
        int[] ids;
        Builder(boolean skin){if(skin)ids=new int[data.length/STRIDE];}
        void add(float[] a,float[] b,float[] c){
            if(used+STRIDE*3>data.length)data=Arrays.copyOf(data,data.length*2);
            if(ids!=null){
                int p=used/STRIDE;
                if(p+3>ids.length)ids=Arrays.copyOf(ids,data.length/STRIDE);
                ids[p]=(int)a[STRIDE];ids[p+1]=(int)b[STRIDE];ids[p+2]=(int)c[STRIDE];
            }
            System.arraycopy(a,0,data,used,STRIDE);
            System.arraycopy(b,0,data,used+STRIDE,STRIDE);
            System.arraycopy(c,0,data,used+2*STRIDE,STRIDE);
            used+=STRIDE*3;
        }
    }
}
