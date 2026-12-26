package sanpi.fashion.model;

import com.google.gson.*;
import java.io.IOException;
import java.util.*;

/** Optional 3pFashion extensions. A mesh remains a valid rigid free mesh for 0.5 readers. */
public final class SkinRig {
    public static final class Skin {
        public final String[] bones;
        public final float[] weights; // dense by original vertex index, not by UV corner
        Skin(String[] bones,int count){this.bones=bones;weights=new float[bones.length*count];}
    }
    public enum Kind { HAIR, ELBOW, KNEE, HEM }
    public static final class Driver {
        public final Kind kind;
        public final int stage,side;
        public final float strength;
        Driver(Kind kind,int stage,int side,float strength){
            this.kind=kind;this.stage=stage;this.side=side;this.strength=strength;
        }
    }
    public final Map<String,Skin> skins=new HashMap<>();
    public final Map<String,Driver> drivers=new HashMap<>();
    private SkinRig(){}
    private static IOException error(String message){return new IOException("BBModel skin: "+message);}
    private static float number(JsonElement e,float low,float high)throws IOException{
        if(e==null||!e.isJsonPrimitive()||!e.getAsJsonPrimitive().isNumber())throw error("number required");
        float n=e.getAsFloat();
        if(!Float.isFinite(n)||n<low||n>high)throw error("value out of range");
        return n;
    }
    private static int integer(JsonObject o,String key,int low,int high,int fallback)throws IOException{
        if(!o.has(key))return fallback;
        float value=number(o.get(key),low,high);
        if((int)value!=value)throw error(key+" must be integral");
        return (int)value;
    }
    private static void groups(JsonArray nodes,Set<String> ids,int depth)throws IOException{
        if(depth>128)throw error("group depth");
        for(JsonElement e:nodes)if(e.isJsonObject()){
            JsonObject o=e.getAsJsonObject();
            if(o.has("visibility")&&!o.get("visibility").isJsonNull()&&!o.get("visibility").getAsBoolean())continue;
            if(o.has("uuid")){
                String id=o.get("uuid").getAsString();
                if(id.isEmpty()||!ids.add(id)||ids.size()>4096)throw error("invalid or duplicate group");
            }
            if(o.has("children"))groups(o.getAsJsonArray("children"),ids,depth+1);
        }
    }
    public static SkinRig read(JsonObject file,Map<String,BbMesh> meshes)throws IOException{
        if(meshes.isEmpty())return null;
        Map<String,JsonObject> weighted=new LinkedHashMap<>();
        for(JsonElement element:file.getAsJsonArray("elements")){
            JsonObject o=element.getAsJsonObject();
            if(o.has("skin")&&o.has("uuid")&&o.has("type")&&"mesh".equals(o.get("type").getAsString())){
                String id=o.get("uuid").getAsString();
                if(meshes.containsKey(id))weighted.put(id,o);
            }
        }
        if(weighted.isEmpty())return null;
        SkinRig result=new SkinRig();
        Set<String> groups=new HashSet<>();
        groups(file.getAsJsonArray("outliner"),groups,0);
        for(String id:meshes.keySet())if(groups.contains(id))throw error("mesh aliases a group");
        JsonObject settings=file.has("setting")?file.getAsJsonObject("setting"):null;
        if(settings!=null&&settings.has("meshRig")){
            JsonObject rig=settings.getAsJsonObject("meshRig");
            integer(rig,"version",1,1,1);
            if(rig.has("drivers"))for(Map.Entry<String,JsonElement> entry:rig.getAsJsonObject("drivers").entrySet()){
                String id=entry.getKey();
                if(!groups.contains(id)||result.drivers.size()>=128)throw error("unknown or excess driver "+id);
                JsonObject o=entry.getValue().getAsJsonObject();
                Kind kind;
                try{kind=Kind.valueOf(o.get("type").getAsString().toUpperCase(Locale.ROOT));}
                catch(RuntimeException ex){throw error("unknown driver type");}
                int side=integer(o,"side",-1,1,0),stage=integer(o,"stage",0,2,0);
                if(kind!=Kind.HAIR&&side==0)throw error("driver side must be -1 or 1");
                float strength=o.has("strength")?number(o.get("strength"),0,2):1;
                result.drivers.put(id,new Driver(kind,stage,side,strength));
            }
        }
        for(Map.Entry<String,JsonObject> entry:weighted.entrySet()){
            JsonObject element=entry.getValue();
            if(!element.get("skin").isJsonObject())throw error("missing skin table");
            JsonObject data=element.getAsJsonObject("skin");
            if(!data.has("bones")||!data.get("bones").isJsonArray()||!data.has("weights")||!data.get("weights").isJsonObject())
                throw error("expected bones and weights");
            JsonArray bones=data.getAsJsonArray("bones");
            if(bones.size()<1||bones.size()>4)throw error("expected one to four bones");
            String[] keys=new String[bones.size()];
            Set<String> used=new HashSet<>();
            for(int i=0;i<keys.length;i++){
                keys[i]=bones.get(i).getAsString();
                if(!groups.contains(keys[i])||!used.add(keys[i]))throw error("missing or duplicate bone "+keys[i]);
            }
            JsonObject weights=data.getAsJsonObject("weights"),vertices=element.getAsJsonObject("vertices");
            if(weights.entrySet().size()!=vertices.entrySet().size())throw error("weights do not match vertices");
            Skin skin=new Skin(keys,vertices.entrySet().size());
            int offset=0;
            for(Map.Entry<String,JsonElement> point:vertices.entrySet()){
                JsonElement row=weights.get(point.getKey());
                if(row==null||!row.isJsonArray()||row.getAsJsonArray().size()!=keys.length)
                    throw error("missing or mismatched weights for "+point.getKey());
                float sum=0;
                for(int j=0;j<keys.length;j++){
                    float value=number(row.getAsJsonArray().get(j),0,1);
                    skin.weights[offset+j]=value;sum+=value;
                }
                if(Math.abs(sum-1)>0.002f)throw error("weights must sum to 1");
                for(int j=0;j<keys.length;j++)skin.weights[offset+j]/=sum;
                offset+=keys.length;
            }
            result.skins.put(entry.getKey(),skin);
        }
        return result;
    }
}
